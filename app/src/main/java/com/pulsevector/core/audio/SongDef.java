package com.pulsevector.core.audio;

/**
 * Definition of an original procedurally composed song. The arrangement string lists
 * sections as a letter followed by a bar count, e.g. "i4b4d8k4d8o4".
 */
public final class SongDef {
    public final int id;
    public final String name;
    public final String artist;
    public final float bpm;
    public final int root;          // MIDI note of the key root (bass octave)
    public final int[] scale;
    public final int[] prog;        // chord degree (0-6) per bar, cycling
    public final String arrangement;
    public final int seed;
    public final int leadWave;      // 0 square, 1 saw, 2 triangle, 3 pulse
    public final int drumStyle;     // 0 four-on-floor, 1 breakbeat, 2 halftime, 3 drum&bass
    public final float energy;

    public static final int[] MINOR = {0, 2, 3, 5, 7, 8, 10};
    public static final int[] MAJOR = {0, 2, 4, 5, 7, 9, 11};
    public static final int[] DORIAN = {0, 2, 3, 5, 7, 9, 10};
    public static final int[] PHRYGIAN = {0, 1, 3, 5, 7, 8, 10};
    public static final int[] MIXOLYDIAN = {0, 2, 4, 5, 7, 9, 10};

    public SongDef(int id, String name, float bpm, int root, int[] scale, int[] prog, String arrangement, int seed,
                   int leadWave, int drumStyle, float energy) {
        this.id = id;
        this.name = name;
        this.artist = "Pulse Vector OST";
        this.bpm = bpm;
        this.root = root;
        this.scale = scale;
        this.prog = prog;
        this.arrangement = arrangement;
        this.seed = seed;
        this.leadWave = leadWave;
        this.drumStyle = drumStyle;
        this.energy = energy;
    }

    public float barSeconds() { return 240f / bpm; }

    public int bars() {
        int total = 0;
        int i = 0;
        String a = arrangement;
        while (i < a.length()) {
            i++;
            int j = i;
            while (j < a.length() && Character.isDigit(a.charAt(j))) j++;
            total += Integer.parseInt(a.substring(i, j));
            i = j;
        }
        return total;
    }

    public float lengthSeconds() { return bars() * barSeconds(); }
}
