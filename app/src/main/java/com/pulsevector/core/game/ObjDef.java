package com.pulsevector.core.game;

/** Static definition of an object type. */
public final class ObjDef {
    // kinds
    public static final int SOLID = 0, HAZARD = 1, DECO = 2, ORB = 3, PAD = 4, PORTAL = 5, TRIGGER = 6,
            COIN = 7, STARTPOS = 8, SLOPE = 9, CHECKPOINT = 10, ENDGATE = 11, TELE_EXIT = 12, TEXT = 13;
    // editor categories
    public static final int CAT_BLOCKS = 0, CAT_HAZARDS = 1, CAT_ORBS = 2, CAT_PORTALS = 3, CAT_DECO = 4,
            CAT_TRIGGERS = 5, CAT_SPECIAL = 6;
    public static final String[] CAT_NAMES = {"Blocks", "Hazards", "Orbs/Pads", "Portals", "Deco", "Triggers", "Special"};

    // layer color sources
    public static final int C_MAIN = 0, C_DARK = 1, C_SEC = 2, C_FIXED = 3, C_WHITE = 4, C_BG_DARK = 5;

    // hitbox shapes
    public static final int HB_NONE = 0, HB_RECT = 1, HB_CIRCLE = 2;

    public final int id;
    public final String name;
    public final int kind, category;
    public float w = 1, h = 1;
    public int hbShape = HB_NONE;
    public float hbx, hby, hbw, hbh, radius;
    /** kind-specific subtype (orb type, portal type, ...). */
    public int sub;
    public int defCh = Channels.BLOCK, defCh2 = Channels.DECO;
    public int defZ = 0;
    public String[] layers = new String[0];
    public int[] layerColor = new int[0];
    public int[] layerFixed = new int[0];
    public boolean[] layerAdd = new boolean[0];
    public boolean[] layerSpin = new boolean[0];
    public String editorLabel;
    public int editorColor = 0xff888888;
    /** Whether this object reacts to its main color channel (shown in editor color tools). */
    public boolean colorable = true;

    public ObjDef(int id, String name, int kind, int category) {
        this.id = id;
        this.name = name;
        this.kind = kind;
        this.category = category;
    }

    public ObjDef size(float w, float h) { this.w = w; this.h = h; return this; }

    public ObjDef rect(float cx, float cy, float w, float h) {
        hbShape = HB_RECT; hbx = cx; hby = cy; hbw = w; hbh = h; return this;
    }

    public ObjDef circle(float r) { hbShape = HB_CIRCLE; radius = r; hbw = hbh = r * 2; return this; }

    public ObjDef sub(int s) { sub = s; return this; }

    public ObjDef ch(int c, int c2) { defCh = c; defCh2 = c2; return this; }

    public ObjDef z(int z) { defZ = z; return this; }

    public ObjDef layer(String region, int colorSrc, int fixed, boolean add) {
        return layer(region, colorSrc, fixed, add, false);
    }

    public ObjDef layer(String region, int colorSrc, int fixed, boolean add, boolean spin) {
        int n = layers.length;
        String[] l = new String[n + 1];
        int[] c = new int[n + 1], f = new int[n + 1];
        boolean[] a = new boolean[n + 1], s = new boolean[n + 1];
        System.arraycopy(layers, 0, l, 0, n);
        System.arraycopy(layerColor, 0, c, 0, n);
        System.arraycopy(layerFixed, 0, f, 0, n);
        System.arraycopy(layerAdd, 0, a, 0, n);
        System.arraycopy(layerSpin, 0, s, 0, n);
        l[n] = region; c[n] = colorSrc; f[n] = fixed; a[n] = add; s[n] = spin;
        layers = l; layerColor = c; layerFixed = f; layerAdd = a; layerSpin = s;
        return this;
    }

    public ObjDef label(String l, int color) { editorLabel = l; editorColor = color; return this; }

    public ObjDef fixedColor() { colorable = false; return this; }

    public boolean isTrigger() { return kind == TRIGGER; }

    public boolean collides() {
        return kind == SOLID || kind == HAZARD || kind == SLOPE;
    }

    /** Objects that the player interacts with (activates on touch). */
    public boolean interactive() {
        return kind == ORB || kind == PAD || kind == PORTAL || kind == COIN || kind == CHECKPOINT || kind == ENDGATE;
    }
}
