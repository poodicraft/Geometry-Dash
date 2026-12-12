package com.pulsevector.core.game;

import java.util.ArrayList;

/** Level data: settings and objects. */
public final class Level {
    public String name = "Untitled";
    public String author = "Player";
    public String description = "";
    public int song = 0;
    public float songOffset = 0f;
    public int startMode = Objs.CUBE;
    public int startSpeed = 1;
    public boolean startMini, startGrav, startDual;
    public boolean platformer;
    public boolean twoPlayer;
    public int bgStyle = 0, groundStyle = 0;
    public int difficulty = 1;   // 0 auto .. 6 extreme
    public int stars = 1;
    public final int[] colors = new int[Channels.COUNT];
    public final ArrayList<LevelObject> objects = new ArrayList<LevelObject>();
    /** Unique id used for saves. builtin levels: "b1".. ; custom: "c<number>". */
    public String key = "";

    public static final String[] DIFF_NAMES = {"Auto", "Easy", "Normal", "Hard", "Harder", "Insane", "Extreme"};
    public static final int[] DIFF_COLORS = {0xffb0b0b0, 0xff4cff6a, 0xff3ae8ff, 0xffffc83a, 0xffff7a3a, 0xffff3ac8, 0xffb03aff};

    public Level() {
        setDefaultColors();
    }

    public void setDefaultColors() {
        for (int i = 0; i < colors.length; i++) colors[i] = 0xffffffff;
        colors[Channels.BG] = 0xff2a1450;
        colors[Channels.GROUND] = 0xff40207a;
        colors[Channels.LINE] = 0xffffffff;
        colors[Channels.BLOCK] = 0xff3ae8ff;
        colors[Channels.HAZARD] = 0xffffffff;
        colors[Channels.DECO] = 0xff7fa8ff;
        colors[Channels.GLOW] = 0xffffffff;
    }

    /** X of the end of the level. */
    public float endX() {
        float max = 0;
        boolean gate = false;
        float gateX = 0;
        for (LevelObject o : objects) {
            ObjDef d = o.def();
            if (d == null) continue;
            if (d.kind == ObjDef.ENDGATE) { gate = true; gateX = Math.max(gateX, o.x); }
            if (d.kind == ObjDef.TRIGGER || d.kind == ObjDef.STARTPOS) continue;
            max = Math.max(max, o.x);
        }
        if (gate) return gateX;
        return Math.max(40f, (float) Math.ceil(max) + 12f);
    }

    public Level copy() {
        Level l = new Level();
        l.name = name; l.author = author; l.description = description; l.song = song; l.songOffset = songOffset;
        l.startMode = startMode; l.startSpeed = startSpeed; l.startMini = startMini; l.startGrav = startGrav;
        l.startDual = startDual; l.platformer = platformer; l.twoPlayer = twoPlayer; l.bgStyle = bgStyle;
        l.groundStyle = groundStyle; l.difficulty = difficulty; l.stars = stars; l.key = key;
        System.arraycopy(colors, 0, l.colors, 0, colors.length);
        for (LevelObject o : objects) l.objects.add(o.copy());
        return l;
    }

    /** Replaces this level's content with another's (keeps the key). */
    public void assignFrom(Level o) {
        name = o.name; author = o.author; description = o.description; song = o.song; songOffset = o.songOffset;
        startMode = o.startMode; startSpeed = o.startSpeed; startMini = o.startMini; startGrav = o.startGrav;
        startDual = o.startDual; platformer = o.platformer; twoPlayer = o.twoPlayer; bgStyle = o.bgStyle;
        groundStyle = o.groundStyle; difficulty = o.difficulty; stars = o.stars;
        System.arraycopy(o.colors, 0, colors, 0, colors.length);
        objects.clear();
        objects.addAll(o.objects);
    }

    /** Level time (seconds) at which the player reaches x, following speed portals. */
    public float timeAtX(float x) {
        float[][] seg = speedSegments();
        float t = 0, cx = 0;
        int sp = startSpeed;
        for (float[] s : seg) {
            if (s[0] >= x) break;
            if (s[0] > cx) { t += (s[0] - cx) / Objs.SPEEDS[sp]; cx = s[0]; }
            sp = (int) s[1];
        }
        if (x > cx) t += (x - cx) / Objs.SPEEDS[sp];
        return t;
    }

    /** X position reached at level time t. */
    public float xAtTime(float time) {
        float[][] seg = speedSegments();
        float t = 0, cx = 0;
        int sp = startSpeed;
        for (float[] s : seg) {
            if (s[0] <= cx) { sp = (int) s[1]; continue; }
            float dt = (s[0] - cx) / Objs.SPEEDS[sp];
            if (t + dt >= time) return cx + (time - t) * Objs.SPEEDS[sp];
            t += dt;
            cx = s[0];
            sp = (int) s[1];
        }
        return cx + (time - t) * Objs.SPEEDS[sp];
    }

    private float[][] speedSegments() {
        java.util.ArrayList<float[]> l = new java.util.ArrayList<float[]>();
        for (LevelObject o : objects) {
            ObjDef d = o.def();
            if (d != null && d.kind == ObjDef.PORTAL && d.sub >= Objs.P_SPEED0 && d.sub < Objs.P_SPEED0 + 5)
                l.add(new float[]{o.x, d.sub - Objs.P_SPEED0});
        }
        java.util.Collections.sort(l, new java.util.Comparator<float[]>() {
            public int compare(float[] a, float[] b) { return Float.compare(a[0], b[0]); }
        });
        return l.toArray(new float[l.size()][]);
    }

    public int countCoins() {
        int n = 0;
        for (LevelObject o : objects) if (o.id == Objs.COIN) n++;
        return Math.min(n, 3);
    }
}
