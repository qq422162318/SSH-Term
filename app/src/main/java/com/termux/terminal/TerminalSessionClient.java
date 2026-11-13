package com.termux.terminal;

/**
 * Minimal client interface used by the vendored TerminalEmulator. Only the methods
 * actually called by the terminal-emulator code are declared (the Termux original
 * couples this to TerminalSession, which we replace with our SSH-backed session).
 */
public interface TerminalSessionClient {
    Integer getTerminalCursorStyle();
    void onTerminalCursorStateChange(boolean state);
    void logError(String tag, String message);
    void logWarn(String tag, String message);
    void logInfo(String tag, String message);
    void logDebug(String tag, String message);
    void logVerbose(String tag, String message);
}
