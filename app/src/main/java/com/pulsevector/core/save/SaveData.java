package com.pulsevector.core.save;

import com.pulsevector.core.Platform;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Persistent player progress, statistics and settings (simple key=value text file). */
public final class SaveData {
    private static final String FILE = "save.dat";
    private final Platform platform;
    private final TreeMap<String, String> kv = new TreeMap<String, String>();
    private boolean dirty;

    public SaveData(Platform platform) {
        this.platform = platform;
        load();
    }

    private void load() {
        String s = platform.readFile(FILE);
        if (s == null) s = platform.readFile(FILE + ".bak");
        if (s == null) return;
        for (String line : s.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            kv.put(line.substring(0, eq), line.substring(eq + 1).replace("\\n", "\n"));
        }
    }

    public void save() {
        if (!dirty) return;
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : kv.entrySet()) {
            b.append(e.getKey()).append('=').append(e.getValue().replace("\n", "\\n")).append('\n');
        }
        String data = b.toString();
        if (platform.writeFile(FILE, data)) {
            platform.writeFile(FILE + ".bak", data);
            dirty = false;
        }
    }

    public void forceSave() {
        dirty = true;
        save();
    }

    // ------------------------------------------------------------------ primitives
    public String getS(String k, String def) {
        String v = kv.get(k);
        return v == null ? def : v;
    }

    public void setS(String k, String v) {
        String old = kv.get(k);
        if (v.equals(old)) return;
        kv.put(k, v);
        dirty = true;
    }

    public int getI(String k, int def) {
        String v = kv.get(k);
        if (v == null) return def;
        try { return Integer.parseInt(v); } catch (NumberFormatException e) { return def; }
    }

    public void setI(String k, int v) { setS(k, Integer.toString(v)); }

    public void addI(String k, int d) { setI(k, getI(k, 0) + d); }

    public long getL(String k, long def) {
        String v = kv.get(k);
        if (v == null) return def;
        try { return Long.parseLong(v); } catch (NumberFormatException e) { return def; }
    }

    public void setL(String k, long v) { setS(k, Long.toString(v)); }

    public float getF(String k, float def) {
        String v = kv.get(k);
        if (v == null) return def;
        try { return Float.parseFloat(v); } catch (NumberFormatException e) { return def; }
    }

    public void setF(String k, float v) { setS(k, Float.toString(v)); }

    public boolean getB(String k, boolean def) {
        String v = kv.get(k);
        return v == null ? def : v.equals("1");
    }

    public void setB(String k, boolean v) { setS(k, v ? "1" : "0"); }

    public void remove(String k) {
        if (kv.remove(k) != null) dirty = true;
    }

    public void clearAll() {
        kv.clear();
        dirty = true;
        save();
    }

    public Map<String, String> snapshot() { return new HashMap<String, String>(kv); }

    // ------------------------------------------------------------------ settings
    public float musicVolume() { return getF("set.music", 0.8f); }
    public float sfxVolume() { return getF("set.sfx", 0.8f); }
    public boolean showPercent() { return getB("set.percent", true); }
    public boolean showFps() { return getB("set.fps", false); }
    public boolean vibration() { return getB("set.vibrate", true); }
    public boolean showHitboxes() { return getB("set.hitbox", false); }
    public int particleQuality() { return getI("set.particles", 2); }
    public boolean practiceMusic() { return getB("set.pmusic", true); }
    public boolean autoCheckpoints() { return getB("set.autocp", true); }
    public float audioOffset() { return getF("set.offset", 0f); }
    public boolean progressBar() { return getB("set.pbar", true); }
    public boolean screenShake() { return getB("set.shake", true); }
    public boolean flashOnDeath() { return getB("set.flash", true); }

    // ------------------------------------------------------------------ level progress
    public int best(String level) { return getI("lv." + level + ".best", 0); }
    public int practiceBest(String level) { return getI("lv." + level + ".pbest", 0); }
    public int attempts(String level) { return getI("lv." + level + ".att", 0); }
    public int jumps(String level) { return getI("lv." + level + ".jumps", 0); }
    public boolean completed(String level) { return getB("lv." + level + ".done", false); }
    public int coinsMask(String level) { return getI("lv." + level + ".coins", 0); }
    public float bestTime(String level) { return getF("lv." + level + ".time", 0f); }

    public static int bits(int mask) { return Integer.bitCount(mask); }
}
