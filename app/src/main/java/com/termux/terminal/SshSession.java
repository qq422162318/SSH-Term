package com.termux.terminal;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.schmizz.sshj.connection.channel.direct.Session;

/**
 * A terminal session backed by an SSH shell channel instead of a local PTY subprocess.
 * The SSH reader thread calls {@link #feed(byte[], int, int)} with server output; the
 * emulator writes user/control bytes back through {@link #write(byte[], int, int)}.
 */
public class SshSession extends TerminalOutput {
    private final TerminalEmulator mEmulator;
    private final Session.Shell mShell;
    private final SshSessionListener mListener;

    /**
     * All writes are serialized onto one background thread. sshj's
     * ChannelOutputStream buffers into a 256-byte DataBuffer and only transmits
     * on flush(); doing that from the Android main thread throws
     * NetworkOnMainThreadException (the flush performs a real socket write),
     * and concurrent writers corrupt the shared buffer (ArrayIndexOutOfBounds
     * with dstPos=-4). A single writer thread fixes both.
     */
    private final java.util.concurrent.ExecutorService mWriter =
        java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ssh-writer");
            t.setDaemon(true);
            return t;
        });

    public interface SshSessionListener {
        void onEmulatorChanged();
        void onClipboardCopy(String text);
        String onClipboardPaste();
        void onTitleChanged(String title);
        void onBell();
    }

    public SshSession(Session.Shell shell, int columns, int rows, int cellWidthPixels,
                      int cellHeightPixels, int transcriptRows,
                      TerminalSessionClient client, SshSessionListener listener) {
        mShell = shell;
        mListener = listener;
        mEmulator = new TerminalEmulator(this, columns, rows, cellWidthPixels,
                cellHeightPixels, transcriptRows, client);
    }

    /** Feed server output to the emulator and notify the view to redraw. */
    public void feed(byte[] data, int offset, int length) {
        mEmulator.append(Arrays.copyOfRange(data, offset, offset + length), length);
        if (mListener != null) mListener.onEmulatorChanged();
    }

    public TerminalEmulator getEmulator() { return mEmulator; }

    public void updateSize(int columns, int rows, int cellWidthPixels, int cellHeightPixels) {
        mEmulator.resize(columns, rows, cellWidthPixels, cellHeightPixels);
        if (mShell != null) {
            // window-change is a control packet (a network write); offload off
            // the main thread like every other channel write.
            final Session.Shell shell = mShell;
            mWriter.execute(() -> {
                try { shell.changeWindowDimensions(columns, rows, cellWidthPixels, cellHeightPixels); }
                catch (Exception e) { }
            });
        }
    }

    /** Stop accepting writes; call from the session's disconnect path. */
    public void shutdown() {
        mWriter.shutdown();
    }

    /** Send a Unicode code point (e.g. a key) to the shell. */
    public void writeCodePoint(boolean prependEscape, int codePoint) {
        byte[] enc = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8);
        if (prependEscape) { byte[] esc = {0x1b}; write(esc, 0, 1); }
        write(enc, 0, enc.length);
    }

    @Override public void write(byte[] data, int offset, int count) {
        // Copy the caller's array: the emulator reuses its buffer, and the
        // write now happens asynchronously on the writer thread.
        final byte[] copy = Arrays.copyOfRange(data, offset, offset + count);
        mWriter.execute(() -> {
            try {
                if (mShell != null) {
                    java.io.OutputStream out = mShell.getOutputStream();
                    out.write(copy);
                    out.flush();
                } else {
                    com.sshterm.util.CrashLogger.INSTANCE.log("sshterm-write.log", "write " + copy.length + " bytes -> shell is NULL\n");
                }
            } catch (Exception e) {
                com.sshterm.util.CrashLogger.INSTANCE.log("sshterm-write.log", "write " + copy.length + " bytes FAILED: " + e + "\n");
            }
        });
    }
    @Override public void titleChanged(String oldTitle, String newTitle) {
        if (mListener != null) mListener.onTitleChanged(newTitle);
    }
    @Override public void onCopyTextToClipboard(String text) {
        if (mListener != null) mListener.onClipboardCopy(text);
    }
    @Override public void onPasteTextFromClipboard() {
        if (mListener != null) {
            String t = mListener.onClipboardPaste();
            if (t != null) {
                byte[] b = t.getBytes(StandardCharsets.UTF_8);
                write(b, 0, b.length);
            }
        }
    }
    @Override public void onBell() { if (mListener != null) mListener.onBell(); }
    @Override public void onColorsChanged() { if (mListener != null) mListener.onEmulatorChanged(); }
}
