package com.pulsevector.core.audio;

/** Procedurally synthesized sound effects. */
public final class Sfx {
    public static final int DEATH = 0, COIN = 1, CLICK = 2, CHECKPOINT = 3, COMPLETE = 4, UNLOCK = 5, PORTAL = 6,
            ORB = 7, BACK = 8, PLACE = 9, DELETE = 10, ACHIEVE = 11, COUNT = 12;

    public final float[][] data = new float[COUNT][];
    private final int rate;

    public Sfx(int rate) {
        this.rate = rate;
        data[DEATH] = death();
        data[COIN] = arp(new float[]{988, 1319, 1976}, 0.06f, 0.25f, 0.5f);
        data[CLICK] = blip(880, 0.04f, 0.35f);
        data[CHECKPOINT] = arp(new float[]{660, 880}, 0.07f, 0.2f, 0.35f);
        data[COMPLETE] = arp(new float[]{523, 659, 784, 1047, 1319, 1568}, 0.09f, 0.6f, 0.45f);
        data[UNLOCK] = arp(new float[]{784, 1175, 1568, 2349}, 0.05f, 0.4f, 0.35f);
        data[PORTAL] = sweep(300, 900, 0.18f, 0.18f);
        data[ORB] = blip(1320, 0.05f, 0.12f);
        data[BACK] = blip(520, 0.05f, 0.3f);
        data[PLACE] = blip(1200, 0.03f, 0.25f);
        data[DELETE] = sweep(500, 200, 0.08f, 0.3f);
        data[ACHIEVE] = arp(new float[]{1047, 1319, 1568, 2093}, 0.07f, 0.5f, 0.4f);
    }

    private static float noise(int n) {
        int h = n * 374761393 + 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 32768f - 1f;
    }

    private float[] death() {
        int len = (int) (rate * 0.7f);
        float[] d = new float[len];
        float ph = 0, lp = 0;
        for (int i = 0; i < len; i++) {
            float t = i / (float) rate;
            float env = (float) Math.exp(-t / 0.18f);
            float f = 180f * (float) Math.exp(-t / 0.15f) + 40f;
            ph += f / rate;
            float n = noise(i);
            lp += (n - lp) * (0.35f * (float) Math.exp(-t / 0.2f) + 0.03f);
            d[i] = (lp * 0.9f + (float) Math.sin(ph * Math.PI * 2) * 0.6f) * env * 0.8f;
        }
        return d;
    }

    private float[] blip(float f, float dur, float vol) {
        int len = (int) (rate * dur);
        float[] d = new float[len];
        for (int i = 0; i < len; i++) {
            float t = i / (float) rate;
            float env = (1 - t / dur);
            env *= env;
            d[i] = (float) Math.sin(t * f * Math.PI * 2) * env * vol;
        }
        return d;
    }

    private float[] sweep(float f0, float f1, float dur, float vol) {
        int len = (int) (rate * dur);
        float[] d = new float[len];
        float ph = 0;
        for (int i = 0; i < len; i++) {
            float t = i / (float) rate;
            float f = f0 + (f1 - f0) * (t / dur);
            ph += f / rate;
            float env = (float) Math.sin(Math.PI * t / dur);
            d[i] = ((float) Math.sin(ph * Math.PI * 2) * 0.6f + noise(i) * 0.15f) * env * vol;
        }
        return d;
    }

    private float[] arp(float[] notes, float step, float tail, float vol) {
        int len = (int) (rate * (step * notes.length + tail));
        float[] d = new float[len];
        for (int k = 0; k < notes.length; k++) {
            int start = (int) (k * step * rate);
            for (int i = start; i < len; i++) {
                float t = (i - start) / (float) rate;
                float env = (float) Math.exp(-t / (tail * 0.5f)) * Math.min(1, t / 0.003f);
                float s = (float) Math.sin(t * notes[k] * Math.PI * 2);
                s += 0.3f * (float) Math.sin(t * notes[k] * 2 * Math.PI * 2);
                d[i] += s * env * vol * 0.6f;
            }
        }
        return d;
    }
}
