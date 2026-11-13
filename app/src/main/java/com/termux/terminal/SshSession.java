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
            try { mShell.changeWindowDimensions(columns, rows, cellWidthPixels, cellHeightPixels); }
            catch (Exception e) { }
        }
    }

    /** Send a Unicode code point (e.g. a key) to the shell. */
    public void writeCodePoint(boolean prependEscape, int codePoint) {
        byte[] enc = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8);
        if (prependEscape) { byte[] esc = {0x1b}; write(esc, 0, 1); }
        write(enc, 0, enc.length);
    }

    @Override public void write(byte[] data, int offset, int count) {
        try { if (mShell != null) mShell.getOutputStream().write(data, offset, count); }
        catch (Exception e) { }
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
