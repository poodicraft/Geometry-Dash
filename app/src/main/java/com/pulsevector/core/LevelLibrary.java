package com.pulsevector.core;

import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.LevelIO;

import java.util.ArrayList;

/** Official levels (assets) and custom levels (private storage). */
public final class LevelLibrary {
    private final Platform platform;
    public final ArrayList<Level> official = new ArrayList<Level>();
    public final ArrayList<String> customKeys = new ArrayList<String>();

    public LevelLibrary(Platform platform) {
        this.platform = platform;
        String idx = platform.readAsset("levels/index.txt");
        if (idx != null) {
            for (String line : idx.split("\n")) {
                line = line.trim();
                if (line.length() == 0) continue;
                String txt = platform.readAsset("levels/" + line);
                if (txt == null) continue;
                Level l = LevelIO.read(txt);
                if (l.key.length() == 0) l.key = "b" + (official.size() + 1);
                official.add(l);
            }
        }
        refreshCustom();
    }

    public void refreshCustom() {
        customKeys.clear();
        String[] files = platform.listFiles("custom_");
        if (files == null) return;
        java.util.Arrays.sort(files);
        for (String f : files) {
            if (!f.endsWith(".pvl")) continue;
            customKeys.add(f.substring(0, f.length() - 4));
        }
        // newest first (keys contain increasing numbers)
        java.util.Collections.sort(customKeys, new java.util.Comparator<String>() {
            public int compare(String a, String b) { return Long.compare(num(b), num(a)); }
        });
    }

    private static long num(String k) {
        try { return Long.parseLong(k.substring(k.indexOf('_') + 1)); } catch (Exception e) { return 0; }
    }

    public Level loadCustom(String key) {
        String txt = platform.readFile(key + ".pvl");
        if (txt == null) return null;
        Level l = LevelIO.read(txt);
        l.key = key;
        return l;
    }

    public boolean saveCustom(Level l) {
        if (l.key == null || !l.key.startsWith("custom_")) l.key = newKey();
        boolean ok = platform.writeFile(l.key + ".pvl", LevelIO.write(l));
        if (!customKeys.contains(l.key)) refreshCustom();
        return ok;
    }

    public void deleteCustom(String key) {
        platform.deleteFile(key + ".pvl");
        refreshCustom();
    }

    public String newKey() {
        long n = System.currentTimeMillis();
        while (customKeys.contains("custom_" + n)) n++;
        return "custom_" + n;
    }

    /** Header-only info for lists (cheap enough for small numbers of levels). */
    public String customName(String key) {
        String txt = platform.readFile(key + ".pvl");
        if (txt == null) return "?";
        for (String line : txt.split("\n", 40)) {
            if (line.startsWith("name=")) return LevelIO.unesc(line.substring(5));
            if (line.startsWith("#objects")) break;
        }
        return "Untitled";
    }
}
