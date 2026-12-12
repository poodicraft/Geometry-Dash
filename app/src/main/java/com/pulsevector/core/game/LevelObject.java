package com.pulsevector.core.game;

/** An object placed in a level (editor / file data). */
public final class LevelObject {
    public int id;
    public float x, y;          // center, in blocks
    public float rot;           // degrees, clockwise
    public boolean flipX, flipY;
    public float scale = 1f;
    public int ch, ch2;         // 0 = definition default
    public int z;               // draw order offset
    public int[] groups = EMPTY;

    // trigger / special properties
    public int tg;              // target group
    public int cg;              // center group (rotate)
    public float dx, dy;        // move (blocks)
    public float dur = 0.5f;    // duration seconds
    public int ease;            // easing type
    public float opacity = 1f;
    public boolean on = true;   // toggle on/off
    public float delay;         // spawn delay
    public float deg;           // rotate degrees
    public int color = 0xffffffff;
    public float fadeIn = 0.05f, hold = 0.1f, fadeOut = 0.4f;
    public boolean pulseGroup;  // pulse targets a group instead of a channel
    public int tch = Channels.BG;  // target channel (color/pulse)
    public boolean touch;       // touch-activated
    public boolean spawn;       // spawn-activated only
    public float strength = 0.5f; // shake
    public int mode, speed = 1;  // start position
    public boolean grav, mini, dual;
    public String text = "";

    public static final int[] EMPTY = new int[0];

    public ObjDef def() { return Objs.get(id); }

    public LevelObject() {}

    public LevelObject(int id, float x, float y) {
        this.id = id;
        this.x = x;
        this.y = y;
    }

    public LevelObject copy() {
        LevelObject o = new LevelObject();
        o.id = id; o.x = x; o.y = y; o.rot = rot; o.flipX = flipX; o.flipY = flipY; o.scale = scale;
        o.ch = ch; o.ch2 = ch2; o.z = z; o.groups = groups.clone();
        o.tg = tg; o.cg = cg; o.dx = dx; o.dy = dy; o.dur = dur; o.ease = ease; o.opacity = opacity; o.on = on;
        o.delay = delay; o.deg = deg; o.color = color; o.fadeIn = fadeIn; o.hold = hold; o.fadeOut = fadeOut;
        o.pulseGroup = pulseGroup; o.tch = tch; o.touch = touch; o.spawn = spawn; o.strength = strength;
        o.mode = mode; o.speed = speed; o.grav = grav; o.mini = mini; o.dual = dual; o.text = text;
        return o;
    }

    public boolean hasGroup(int g) {
        for (int x : groups) if (x == g) return true;
        return false;
    }

    public void addGroup(int g) {
        if (g <= 0 || hasGroup(g) || groups.length >= 10) return;
        int[] n = new int[groups.length + 1];
        System.arraycopy(groups, 0, n, 0, groups.length);
        n[groups.length] = g;
        groups = n;
    }

    public void removeGroup(int g) {
        if (!hasGroup(g)) return;
        int[] n = new int[groups.length - 1];
        int k = 0;
        for (int x : groups) if (x != g) n[k++] = x;
        groups = n;
    }

    public int mainChannel() {
        if (ch > 0) return ch;
        ObjDef d = def();
        return d == null ? Channels.BLOCK : d.defCh;
    }

    public int secondChannel() {
        if (ch2 > 0) return ch2;
        ObjDef d = def();
        return d == null ? Channels.DECO : d.defCh2;
    }
}
