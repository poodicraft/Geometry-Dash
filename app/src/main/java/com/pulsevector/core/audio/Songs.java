package com.pulsevector.core.audio;

/** The original soundtrack (all procedurally composed). */
public final class Songs {
    private Songs() {}

    public static final SongDef[] ALL = {
            new SongDef(0, "Afterglow (Menu)", 104, 38, SongDef.DORIAN, new int[]{0, 5, 3, 4}, "i4k8d8k8", 11, 2, 2, 0.5f),
            new SongDef(1, "First Light", 124, 40, SongDef.MAJOR, new int[]{0, 4, 5, 3}, "i2b2d8k4d8b2d8o4", 101, 0, 0, 0.7f),
            new SongDef(2, "Neon Steps", 128, 41, SongDef.MINOR, new int[]{0, 5, 2, 6}, "i2b2d8k4d8b2d8o4", 202, 3, 0, 0.75f),
            new SongDef(3, "Gravity Bloom", 132, 43, SongDef.DORIAN, new int[]{0, 3, 6, 4}, "i2b2d8k4d8b2d8o4", 303, 1, 1, 0.8f),
            new SongDef(4, "Ion Drift", 140, 36, SongDef.MINOR, new int[]{0, 6, 5, 4}, "i2b2d8k2d8b2d10o4", 404, 0, 3, 0.85f),
            new SongDef(5, "Chrome Stride", 120, 45, SongDef.PHRYGIAN, new int[]{0, 1, 0, 6}, "i2b2d8k4d8b2d8o4", 505, 1, 2, 0.8f),
            new SongDef(6, "Twin Circuit", 136, 39, SongDef.MIXOLYDIAN, new int[]{0, 6, 3, 0}, "i2b2d8k4d8b2d8o4", 606, 3, 1, 0.85f),
            new SongDef(7, "Mirror Shift", 145, 42, SongDef.MINOR, new int[]{0, 2, 5, 4}, "i2b2d8k4d8b2d8o4", 707, 0, 3, 0.9f),
            new SongDef(8, "Overclock", 158, 37, SongDef.PHRYGIAN, new int[]{0, 1, 6, 5}, "i2b2d8k2d8b2d12o4", 808, 1, 3, 1.0f),
            new SongDef(9, "Skyline Ascent", 116, 44, SongDef.MAJOR, new int[]{0, 3, 4, 5}, "i4b4d8k8d8b4d8o4", 909, 2, 0, 0.7f),
            new SongDef(10, "Static Bloom", 150, 41, SongDef.DORIAN, new int[]{0, 4, 6, 3}, "i2b2d8k4d8b2d8o4", 1010, 3, 1, 0.9f),
            new SongDef(11, "Velvet Voltage", 110, 40, SongDef.MINOR, new int[]{0, 3, 4, 3}, "i4b2d8k4d8o4", 1111, 2, 2, 0.6f),
    };

    public static SongDef get(int id) {
        if (id < 0 || id >= ALL.length) return ALL[1];
        return ALL[id];
    }
}
