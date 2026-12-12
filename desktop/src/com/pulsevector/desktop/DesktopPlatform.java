package com.pulsevector.desktop;

import com.pulsevector.core.Platform;

import java.io.File;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;

/** File-backed platform for the desktop harness. */
public final class DesktopPlatform implements Platform {
    private final File assets, storage;
    public String clipboard;
    public String nextText;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    public DesktopPlatform(String assetDir, String storageDir) {
        assets = new File(assetDir);
        storage = new File(storageDir);
        storage.mkdirs();
    }

    static String read(File f) {
        try {
            if (!f.exists()) return null;
            return new String(Files.readAllBytes(f.toPath()), UTF8);
        } catch (Exception e) {
            return null;
        }
    }

    public String readAsset(String path) { return read(new File(assets, path)); }

    public String readFile(String name) { return read(new File(storage, name)); }

    public boolean writeFile(String name, String content) {
        try {
            File tmp = new File(storage, name + ".tmp");
            Files.write(tmp.toPath(), content.getBytes(UTF8));
            File dst = new File(storage, name);
            if (dst.exists()) dst.delete();
            return tmp.renameTo(dst);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean deleteFile(String name) { return new File(storage, name).delete(); }

    public String[] listFiles(String prefix) {
        ArrayList<String> out = new ArrayList<String>();
        String[] all = storage.list();
        if (all != null) for (String s : all) if (s.startsWith(prefix) && !s.endsWith(".tmp")) out.add(s);
        return out.toArray(new String[0]);
    }

    public void requestText(String title, String initial, int maxLen, TextCallback cb) {
        cb.onText(nextText != null ? nextText : initial);
        nextText = null;
    }

    public void vibrate(int ms) { }

    public void exit() { System.out.println("[platform] exit requested"); }

    public void copyToClipboard(String text) { clipboard = text; }

    public String readClipboard() { return clipboard; }
}
