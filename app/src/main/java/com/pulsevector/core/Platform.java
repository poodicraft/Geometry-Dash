package com.pulsevector.core;

/** Services provided by the host platform (Android, or the desktop test harness). */
public interface Platform {
    /** Reads a bundled asset as text, or null. */
    String readAsset(String path);

    /** Reads a file from private storage, or null if missing. */
    String readFile(String name);

    /** Atomically writes a file to private storage. */
    boolean writeFile(String name, String content);

    boolean deleteFile(String name);

    String[] listFiles(String prefix);

    interface TextCallback {
        void onText(String text);
    }

    /** Shows a text input dialog; the callback runs on the game thread. */
    void requestText(String title, String initial, int maxLen, TextCallback cb);

    void vibrate(int ms);

    void exit();

    /** Copies text to the clipboard (level sharing). */
    void copyToClipboard(String text);

    /** Reads clipboard text, or null. */
    String readClipboard();
}
