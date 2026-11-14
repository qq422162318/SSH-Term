package com.sshterm.fido

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.yubico.yubikit.core.YubiKeyConnection
import com.yubico.yubikit.core.smartcard.SmartCardConnection
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Android glue that opens a physical security-key transport and prompts for a
 * PIN during a FIDO ceremony. MainActivity initialises it and delegates its NFC
 * [NfcAdapter.ReaderCallback] here.
 *
 * `openTransport()` blocks the calling (background) thread until a key is
 * available: it prefers a USB key that's already attached and permitted,
 * otherwise requests USB permission, otherwise falls back to NFC reader mode
 * and waits for a tap.
 */
object FidoBridge {

    private const val ACTION_USB_PERMISSION = "com.sshterm.fido.USB_PERMISSION"
    private const val OPEN_TIMEOUT_SECONDS = 60L
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE

    private var activity: FragmentActivity? = null
    private val nfcFuture = AtomicReference<CompletableFuture<SmartCardConnection>?>()
    private var usbPermissionReceiver: BroadcastReceiver? = null
    private var lastToastAt = 0L

    fun init(a: FragmentActivity) {
        activity = a
        registerUsbPermissionReceiver()
    }

    fun shutdown() {
        usbPermissionReceiver?.let { runCatching { activity?.unregisterReceiver(it) } }
        usbPermissionReceiver = null
        activity = null
    }

    // ---- Transport opening (blocks the caller) -----------------------------

    /** Open a USB or NFC connection to a security key. Caller closes it. */
    @Throws(FidoException::class)
    fun openTransport(): YubiKeyConnection {
        val act = activity ?: throw FidoException("FIDO 未初始化")
        val usbManager = act.getSystemService(Context.USB_SERVICE) as? UsbManager
        if (usbManager != null) {
            val device = UsbFidoConnection.findFidoDevice(usbManager)
            if (device != null) {
                return if (usbManager.hasPermission(device)) {
                    runCatching { UsbFidoConnection.open(usbManager, device) }
                        .getOrElse { throw FidoException("打开 USB 密钥失败: ${it.message}", it) }
                } else {
                    openUsbWithPermission(usbManager, device)
                }
            }
        }
        return openNfc()
    }

    private fun openUsbWithPermission(usbManager: UsbManager, device: UsbDevice): UsbFidoConnection {
        val act = activity ?: throw FidoException("FIDO 未初始化")
        val future = CompletableFuture<UsbFidoConnection>()
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(act.packageName)
        val pi = PendingIntent.getBroadcast(act, 0, intent, FLAGS)
        usbManager.requestPermission(device, pi)
        // The receiver (registered once) completes this future when the
        // permission result arrives; also poll in case the broadcast is missed.
        val deadline = System.currentTimeMillis() + OPEN_TIMEOUT_SECONDS * 1000
        while (System.currentTimeMillis() < deadline) {
            if (future.isDone) return future.join()
            if (usbManager.hasPermission(device)) {
                return runCatching { UsbFidoConnection.open(usbManager, device) }
                    .getOrElse { throw FidoException("打开 USB 密钥失败: ${it.message}", it) }
            }
            Thread.sleep(150)
        }
        throw FidoException("等待 USB 权限超时(请在弹窗中允许)")
    }

    private fun openNfc(): SmartCardConnection {
        val act = activity ?: throw FidoException("FIDO 未初始化")
        val adapter = NfcAdapter.getDefaultAdapter(act)
            ?: throw FidoException("此设备无 NFC,且未检测到 USB 安全密钥")
        val future = CompletableFuture<SmartCardConnection>()
        nfcFuture.set(future)
        act.runOnUiThread {
            runCatching {
                val callback = NfcAdapter.ReaderCallback { tag ->
                    completeNfcTag(adapter, tag)
                }
                val flags = NfcAdapter.FLAG_READER_NFC_A or
                    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or
                    NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
                adapter.enableReaderMode(act, callback, flags, android.os.Bundle())
            }.onFailure { future.completeExceptionally(FidoException("启用 NFC 读卡模式失败: ${it.message}", it)) }
        }
        try {
            return future.get(OPEN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: Exception) {
            if (e is java.util.concurrent.TimeoutException) {
                throw FidoException("等待 NFC 密钥超时,请将密钥贴近手机背面")
            }
            throw FidoException("NFC 读取失败: ${e.message}", e)
        } finally {
            act.runOnUiThread { runCatching { adapter.disableReaderMode(act) } }
            nfcFuture.set(null)
        }
    }

    private fun completeNfcTag(adapter: NfcAdapter, tag: Tag) {
        val future = nfcFuture.get() ?: return
        val isoDep = IsoDep.get(tag)
        if (isoDep == null) {
            future.completeExceptionally(FidoException("此标签不是 ISO-DEP(NFC-A)安全密钥"))
            return
        }
        runCatching { isoDep.connect() }
            .onSuccess { future.complete(NfcSmartCardConnection(isoDep)) }
            .onFailure { future.completeExceptionally(FidoException("连接 NFC 密钥失败: ${it.message}", it)) }
    }

    // ---- PIN prompt --------------------------------------------------------

    /** Show a PIN dialog (blocking). Returns null if cancelled. */
    fun promptPin(key: SkKey): CharArray? {
        val act = activity ?: return null
        val future = CompletableFuture<CharArray?>()
        act.runOnUiThread {
            val input = EditText(act).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                hint = "Security key PIN"
            }
            AlertDialog.Builder(act)
                .setTitle("安全密钥需要 PIN")
                .setMessage("请输入密钥“${key.application}”的 PIN")
                .setView(input)
                .setPositiveButton("确定") { _, _ ->
                    future.complete(input.text.toString().toCharArray())
                }
                .setNegativeButton("取消") { _, _ -> future.complete(null) }
                .setOnCancelListener { future.complete(null) }
                .create()
                .show()
        }
        return runCatching { future.get(OPEN_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
            .getOrNull()
    }

    /** Show a transient status message (rate-limited toast). */
    fun status(message: String) {
        val act = activity ?: return
        val now = System.currentTimeMillis()
        if (now - lastToastAt < 1500) return
        lastToastAt = now
        act.runOnUiThread {
            Toast.makeText(act, message, Toast.LENGTH_SHORT).show()
        }
    }

    // ---- USB permission receiver ------------------------------------------

    private fun registerUsbPermissionReceiver() {
        val act = activity ?: return
        if (usbPermissionReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != ACTION_USB_PERMISSION) return
                val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
                val device = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                // Nothing to do here directly: openUsbWithPermission polls
                // usbManager.hasPermission, which flips as soon as the user
                // grants it. Keep the receiver so the flow unblocks.
            }
        }
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                act.registerReceiver(receiver, IntentFilter(ACTION_USB_PERMISSION), Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                act.registerReceiver(receiver, IntentFilter(ACTION_USB_PERMISSION))
            }
            usbPermissionReceiver = receiver
        }
    }
}
