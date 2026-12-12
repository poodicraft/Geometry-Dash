package com.pulsevector.core.game;

/** Color channel ids. */
public final class Channels {
    private Channels() {}

    public static final int BG = 1, GROUND = 2, LINE = 3, BLOCK = 4, HAZARD = 5, DECO = 6, GLOW = 7;
    public static final int CUSTOM_FIRST = 10, CUSTOM_COUNT = 20;
    public static final int COUNT = CUSTOM_FIRST + CUSTOM_COUNT;

    public static String name(int ch) {
        switch (ch) {
            case BG: return "BG";
            case GROUND: return "Ground";
            case LINE: return "Line";
            case BLOCK: return "Block";
            case HAZARD: return "Hazard";
            case DECO: return "Deco";
            case GLOW: return "Glow";
            default:
                if (ch >= CUSTOM_FIRST && ch < COUNT) return "C" + (ch - CUSTOM_FIRST + 1);
                return "?";
        }
    }

    /** Editor cycling order of channels. */
    public static final int[] ORDER = {BLOCK, HAZARD, DECO, GLOW, LINE, GROUND, BG,
            10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29};
}
