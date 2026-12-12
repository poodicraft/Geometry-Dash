package com.pulsevector.core.game;

import java.util.ArrayList;

/** Registry of all object types. */
public final class Objs {
    private Objs() {}

    public static final ObjDef[] BY_ID = new ObjDef[256];
    public static final ArrayList<ObjDef> ALL = new ArrayList<ObjDef>();

    // game modes
    public static final int CUBE = 0, SHIP = 1, BALL = 2, UFO = 3, WAVE = 4, ROBOT = 5, SPIDER = 6, SWING = 7;
    public static final String[] MODE_NAMES = {"Cube", "Ship", "Ball", "UFO", "Wave", "Robot", "Spider", "Swing"};
    public static final String[] MODE_KEYS = {"cube", "ship", "ball", "ufo", "wave", "robot", "spider", "swing"};
    public static final int[] MODE_COLORS = {0xff4cff6a, 0xffff5ad7, 0xffff6a3a, 0xffffa23a, 0xff3ae8ff, 0xffe0e4ff, 0xffb07bff, 0xffd8ff3a};

    // portal subtypes
    public static final int P_GRAV_DOWN = 10, P_GRAV_UP = 11, P_GRAV_TOGGLE = 12, P_MINI = 13, P_BIG = 14,
            P_DUAL = 15, P_SINGLE = 16, P_MIRROR = 17, P_UNMIRROR = 18, P_REVERSE = 19, P_FORWARD = 20,
            P_TELEPORT = 21, P_SPEED0 = 30;
    // orbs
    public static final int O_JUMP = 0, O_LIGHT = 1, O_POWER = 2, O_GRAVITY = 3, O_FLIPJUMP = 4, O_DROP = 5,
            O_DASH = 6, O_GRAVDASH = 7, O_SPIDER = 8, O_TRIGGER = 9;
    public static final int[] ORB_COLORS = {0xffffd23a, 0xffff6ad8, 0xffff3b3b, 0xff3ab8ff, 0xff3aff7a, 0xff2a2a2a,
            0xff8dff3a, 0xffe03aff, 0xffa06bff, 0xffeeeeee};
    // pads
    public static final int PAD_JUMP = 0, PAD_LIGHT = 1, PAD_POWER = 2, PAD_GRAVITY = 3, PAD_SPIDER = 4;
    public static final int[] PAD_COLORS = {0xffffd23a, 0xffff6ad8, 0xffff3b3b, 0xff3ab8ff, 0xffa06bff};
    // triggers
    public static final int T_MOVE = 0, T_PULSE = 1, T_ALPHA = 2, T_TOGGLE = 3, T_SPAWN = 4, T_ROTATE = 5,
            T_COLOR = 6, T_SHAKE = 7;
    public static final String[] TRIGGER_NAMES = {"Move", "Pulse", "Alpha", "Toggle", "Spawn", "Rotate", "Color", "Shake"};

    public static final float[] SPEEDS = {8.4f, 10.4f, 12.96f, 15.6f, 19.2f};
    public static final String[] SPEED_NAMES = {"0.5x", "1x", "2x", "3x", "4x"};
    public static final int[] SPEED_COLORS = {0xffffa23a, 0xff3ab8ff, 0xff3aff7a, 0xffff5ad7, 0xffff3b3b};

    // well known ids
    public static final int BLOCK = 1, SPIKE = 20, COIN = 80, CHECKPOINT = 81, STARTPOS = 82, ENDGATE = 83, TEXT = 84;
    public static final int ORB_BASE = 30, PAD_BASE = 40, PORTAL_MODE_BASE = 50, TRIGGER_BASE = 100;

    private static ObjDef add(ObjDef d) {
        BY_ID[d.id] = d;
        ALL.add(d);
        return d;
    }

    public static ObjDef get(int id) {
        if (id < 0 || id >= BY_ID.length) return null;
        return BY_ID[id];
    }

    private static ObjDef block(int id, String name, String spr) {
        return add(new ObjDef(id, name, ObjDef.SOLID, ObjDef.CAT_BLOCKS).rect(0, 0, 1, 1)
                .layer(spr + "_f", ObjDef.C_DARK, 0, false)
                .layer(spr + "_g", ObjDef.C_MAIN, 0, true)
                .layer(spr + "_o", ObjDef.C_MAIN, 0, false));
    }

    private static ObjDef portal(int id, String name, int sub, int color, String sym) {
        ObjDef d = add(new ObjDef(id, name, ObjDef.PORTAL, ObjDef.CAT_PORTALS).size(1.2f, 3f).rect(0, 0, 0.9f, 3f).sub(sub)
                .layer("portal_g", ObjDef.C_FIXED, color, true)
                .layer("portal_in", ObjDef.C_FIXED, color, true)
                .layer("portal_o", ObjDef.C_FIXED, color, false));
        if (sym != null) d.layer(sym, ObjDef.C_WHITE, 0, false);
        d.fixedColor();
        d.z(5);
        return d;
    }

    static {
        // ---------------- blocks ----------------
        block(1, "Block", "blk_basic");
        block(2, "Grid Block", "blk_grid");
        block(3, "Brick Block", "blk_brick");
        block(4, "Core Block", "blk_core");
        block(5, "Dot Block", "blk_dots");
        block(6, "Pillar Block", "blk_pillar");
        block(7, "Glow Block", "blk_glow");
        block(8, "Checker Block", "blk_check");
        add(new ObjDef(9, "Slab", ObjDef.SOLID, ObjDef.CAT_BLOCKS).rect(0, -0.25f, 1, 0.5f)
                .layer("blk_slab_f", ObjDef.C_DARK, 0, false).layer("blk_slab_g", ObjDef.C_MAIN, 0, true)
                .layer("blk_slab_o", ObjDef.C_MAIN, 0, false));
        add(new ObjDef(10, "Platform", ObjDef.SOLID, ObjDef.CAT_BLOCKS).rect(0, 0.35f, 1, 0.3f)
                .layer("blk_plat_f", ObjDef.C_DARK, 0, false).layer("blk_plat_g", ObjDef.C_MAIN, 0, true)
                .layer("blk_plat_o", ObjDef.C_MAIN, 0, false));
        add(new ObjDef(11, "Slope 45", ObjDef.SLOPE, ObjDef.CAT_BLOCKS).sub(0).rect(0, 0, 1, 1)
                .layer("slope45_f", ObjDef.C_DARK, 0, false).layer("slope45_g", ObjDef.C_MAIN, 0, true)
                .layer("slope45_o", ObjDef.C_MAIN, 0, false));
        add(new ObjDef(12, "Slope 22", ObjDef.SLOPE, ObjDef.CAT_BLOCKS).sub(1).size(2, 1).rect(0, 0, 2, 1)
                .layer("slope22_f", ObjDef.C_DARK, 0, false).layer("slope22_g", ObjDef.C_MAIN, 0, true)
                .layer("slope22_o", ObjDef.C_MAIN, 0, false));
        add(new ObjDef(13, "Thin Wall", ObjDef.SOLID, ObjDef.CAT_BLOCKS).rect(0, 0, 0.3f, 1)
                .layer("blk_wall_f", ObjDef.C_DARK, 0, false).layer("blk_wall_g", ObjDef.C_MAIN, 0, true)
                .layer("blk_wall_o", ObjDef.C_MAIN, 0, false));

        // ---------------- hazards ----------------
        add(new ObjDef(20, "Spike", ObjDef.HAZARD, ObjDef.CAT_HAZARDS).rect(0, -0.1f, 0.26f, 0.42f).ch(Channels.HAZARD, Channels.DECO)
                .layer("spike_f", ObjDef.C_DARK, 0, false).layer("spike_g", ObjDef.C_MAIN, 0, true)
                .layer("spike_o", ObjDef.C_MAIN, 0, false));
        add(new ObjDef(21, "Small Spike", ObjDef.HAZARD, ObjDef.CAT_HAZARDS).rect(0, -0.31f, 0.22f, 0.24f).ch(Channels.HAZARD, Channels.DECO)
                .layer("sspike_f", ObjDef.C_DARK, 0, false).layer("sspike_g", ObjDef.C_MAIN, 0, true)
                .layer("sspike_o", ObjDef.C_MAIN, 0, false));
        add(new ObjDef(22, "Thorn Row", ObjDef.HAZARD, ObjDef.CAT_HAZARDS).rect(0, -0.41f, 0.9f, 0.16f).ch(Channels.HAZARD, Channels.DECO)
                .layer("thorns_f", ObjDef.C_DARK, 0, false).layer("thorns_g", ObjDef.C_MAIN, 0, true)
                .layer("thorns_o", ObjDef.C_MAIN, 0, false));
        add(new ObjDef(23, "Saw", ObjDef.HAZARD, ObjDef.CAT_HAZARDS).size(2.8f, 2.8f).circle(1.0f).ch(Channels.HAZARD, Channels.DECO)
                .layer("saw_f", ObjDef.C_DARK, 0, false, true).layer("saw_g", ObjDef.C_MAIN, 0, true, true)
                .layer("saw_o", ObjDef.C_MAIN, 0, false, true));
        add(new ObjDef(24, "Small Saw", ObjDef.HAZARD, ObjDef.CAT_HAZARDS).size(1.6f, 1.6f).circle(0.55f).ch(Channels.HAZARD, Channels.DECO)
                .layer("saw_f", ObjDef.C_DARK, 0, false, true).layer("saw_g", ObjDef.C_MAIN, 0, true, true)
                .layer("saw_o", ObjDef.C_MAIN, 0, false, true));
        add(new ObjDef(25, "Spike Wall", ObjDef.HAZARD, ObjDef.CAT_HAZARDS).rect(0, 0, 0.5f, 0.9f).ch(Channels.HAZARD, Channels.DECO)
                .layer("spikeblk_f", ObjDef.C_DARK, 0, false).layer("spikeblk_g", ObjDef.C_MAIN, 0, true)
                .layer("spikeblk_o", ObjDef.C_MAIN, 0, false));

        // ---------------- orbs ----------------
        String[] orbNames = {"Jump Orb", "Light Orb", "Power Orb", "Gravity Orb", "Flip Jump Orb", "Drop Orb",
                "Dash Orb", "Gravity Dash Orb", "Spider Orb", "Trigger Orb"};
        for (int i = 0; i < 10; i++) {
            ObjDef d = new ObjDef(ORB_BASE + i, orbNames[i], ObjDef.ORB, ObjDef.CAT_ORBS).circle(0.62f).sub(i)
                    .layer("glow", ObjDef.C_FIXED, ORB_COLORS[i == O_DROP ? 0 : i] & 0x66ffffff | (i == O_DROP ? 0x66ffffff : 0), true)
                    .layer("orb_core", ObjDef.C_FIXED, ORB_COLORS[i], false);
            String ring = i == O_DASH || i == O_GRAVDASH ? "orb_dash" : (i == O_SPIDER ? "orb_spider" : (i == O_TRIGGER ? "orb_trig" : "orb_ring"));
            d.layer(ring, ObjDef.C_FIXED, i == O_DROP ? 0xffffffff : 0xffffffff, false, i != O_DASH && i != O_GRAVDASH);
            d.fixedColor();
            d.z(4);
            add(d);
        }
        // ---------------- pads ----------------
        String[] padNames = {"Jump Pad", "Light Pad", "Power Pad", "Gravity Pad", "Spider Pad"};
        for (int i = 0; i < 5; i++) {
            ObjDef d = new ObjDef(PAD_BASE + i, padNames[i], ObjDef.PAD, ObjDef.CAT_ORBS).rect(0, -0.36f, 0.9f, 0.3f).sub(i)
                    .layer("pad_g", ObjDef.C_FIXED, PAD_COLORS[i], true)
                    .layer("pad", ObjDef.C_FIXED, PAD_COLORS[i], false);
            d.fixedColor();
            d.z(4);
            add(d);
        }
        // ---------------- portals ----------------
        for (int m = 0; m < 8; m++) {
            portal(PORTAL_MODE_BASE + m, MODE_NAMES[m] + " Portal", m, MODE_COLORS[m], "sym_" + MODE_KEYS[m]);
        }
        portal(60, "Normal Gravity Portal", P_GRAV_DOWN, 0xff3ab8ff, "sym_down");
        portal(61, "Flip Gravity Portal", P_GRAV_UP, 0xffffd23a, "sym_up");
        portal(62, "Toggle Gravity Portal", P_GRAV_TOGGLE, 0xff3aff7a, "sym_updown");
        portal(63, "Mini Portal", P_MINI, 0xffff5ad7, "sym_mini");
        portal(64, "Normal Size Portal", P_BIG, 0xff3aff7a, "sym_big");
        portal(65, "Dual Portal", P_DUAL, 0xffffa23a, "sym_dual");
        portal(66, "Single Portal", P_SINGLE, 0xff3ab8ff, "sym_single");
        portal(67, "Mirror Portal", P_MIRROR, 0xffffa23a, "sym_mirror");
        portal(68, "Unmirror Portal", P_UNMIRROR, 0xff3ab8ff, "sym_mirror");
        portal(69, "Reverse Portal", P_REVERSE, 0xffc060ff, "sym_left");
        portal(70, "Forward Portal", P_FORWARD, 0xff60ffd0, "sym_right");
        portal(71, "Teleport Portal", P_TELEPORT, 0xff3ab8ff, "sym_tele");
        add(new ObjDef(72, "Teleport Exit", ObjDef.TELE_EXIT, ObjDef.CAT_PORTALS).size(1.2f, 3f).sub(0)
                .layer("portal_g", ObjDef.C_FIXED, 0xffffa23a, true).layer("portal_o", ObjDef.C_FIXED, 0xffffa23a, false)
                .layer("sym_tele", ObjDef.C_WHITE, 0, false).fixedColor().z(5));
        for (int s = 0; s < 5; s++) {
            ObjDef d = new ObjDef(75 + s, "Speed " + SPEED_NAMES[s], ObjDef.PORTAL, ObjDef.CAT_PORTALS).size(1.4f, 2f)
                    .rect(0, 0, 1.0f, 3f).sub(P_SPEED0 + s)
                    .layer("speed_g", ObjDef.C_FIXED, SPEED_COLORS[s], true)
                    .layer("speed_" + s, ObjDef.C_FIXED, SPEED_COLORS[s], false);
            d.fixedColor();
            d.z(5);
            add(d);
        }

        // ---------------- special ----------------
        add(new ObjDef(COIN, "Secret Coin", ObjDef.COIN, ObjDef.CAT_SPECIAL).size(1.3f, 1.3f).circle(0.7f)
                .layer("glow", ObjDef.C_FIXED, 0x88ffc83a, true).layer("coin", ObjDef.C_FIXED, 0xffffd65a, false)
                .fixedColor().z(6));
        add(new ObjDef(CHECKPOINT, "Checkpoint", ObjDef.CHECKPOINT, ObjDef.CAT_SPECIAL).size(1, 2).rect(0, 0.5f, 1, 2)
                .layer("flag_g", ObjDef.C_FIXED, 0xff3aff7a, true).layer("flag", ObjDef.C_FIXED, 0xff3aff7a, false).fixedColor().z(3));
        add(new ObjDef(STARTPOS, "Start Position", ObjDef.STARTPOS, ObjDef.CAT_SPECIAL).size(1, 1)
                .layer("startpos", ObjDef.C_FIXED, 0xff3ae8ff, false).fixedColor().label("START", 0xff3ae8ff));
        add(new ObjDef(ENDGATE, "End Gate", ObjDef.ENDGATE, ObjDef.CAT_SPECIAL).size(1.5f, 4f).rect(0, 0, 1.0f, 40f)
                .layer("portal_g", ObjDef.C_FIXED, 0xffffffff, true).layer("portal_o", ObjDef.C_FIXED, 0xffffffff, false)
                .layer("sym_flag", ObjDef.C_WHITE, 0, false).fixedColor().z(5));
        add(new ObjDef(TEXT, "Text", ObjDef.TEXT, ObjDef.CAT_SPECIAL).size(1, 1).ch(Channels.DECO, Channels.DECO).z(8));

        // ---------------- deco ----------------
        String[][] deco = {
                {"90", "Chain", "d_chain"}, {"91", "Ring", "d_ring"}, {"92", "Diamond", "d_diamond"},
                {"93", "Arrow", "d_arrow"}, {"94", "Cross", "d_cross"}, {"95", "Dots", "d_dots"},
                {"96", "Light Beam", "d_beam"}, {"97", "Grass", "d_grass"}, {"98", "Square", "d_square"},
                {"99", "Star", "d_star"}, {"89", "Triangle", "d_tri"}, {"88", "Circle", "d_circle"},
                {"87", "Wave Line", "d_wave"}, {"86", "Bars", "d_bars"}, {"85", "Glow Orb", "glow"}};
        for (String[] dd : deco) {
            ObjDef d = new ObjDef(Integer.parseInt(dd[0]), dd[1], ObjDef.DECO, ObjDef.CAT_DECO).ch(Channels.DECO, Channels.DECO).z(-2);
            if (dd[2].equals("glow")) d.layer("glow", ObjDef.C_MAIN, 0, true);
            else d.layer(dd[2] + "_g", ObjDef.C_MAIN, 0, true).layer(dd[2], ObjDef.C_MAIN, 0, false);
            if (dd[2].equals("d_beam")) d.size(1, 4);
            add(d);
        }

        // ---------------- triggers ----------------
        int[] tcol = {0xff3ab8ff, 0xffffd23a, 0xff9aa0ff, 0xffff5a5a, 0xff3aff7a, 0xffffa23a, 0xffff5ad7, 0xffcccccc};
        String[] tlab = {"MOVE", "PULSE", "ALPHA", "TOGGLE", "SPAWN", "ROTATE", "COLOR", "SHAKE"};
        for (int i = 0; i < 8; i++) {
            add(new ObjDef(TRIGGER_BASE + i, TRIGGER_NAMES[i] + " Trigger", ObjDef.TRIGGER, ObjDef.CAT_TRIGGERS).sub(i)
                    .label(tlab[i], tcol[i]).fixedColor().z(10));
        }
    }

    public static boolean exists(int id) { return get(id) != null; }
}
