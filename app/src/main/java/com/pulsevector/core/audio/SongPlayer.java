package com.pulsevector.core.audio;

/**
 * Real-time synthesizer for a {@link SongDef}. Every voice is a pure function of song time,
 * so playback can start at any position instantly (practice checkpoints, editor preview).
 */
public final class SongPlayer {
    static final int KICK = 1, SNARE = 2, HAT = 4, BASS = 8, PAD = 16, ARP = 32, LEAD = 64, CRASH = 128, FILL = 256, RISER = 512, OHAT = 1024;

    private static final int TABLE = 4096;
    private static final float[] SIN = new float[TABLE + 1];
    private static final float TWO_PI = (float) (Math.PI * 2);

    static {
        for (int i = 0; i <= TABLE; i++) SIN[i] = (float) Math.sin(i * Math.PI * 2 / TABLE);
    }

    public final SongDef def;
    private final int bars, steps;
    private final float stepSec;
    private final int[] partsPerBar;
    private final int[] sectionStartBar;
    private final int[] sectionLen;
    private final int[] chordRoot;          // per bar, semitone offset from key root
    private final int[][] chordTones;       // per bar, 3 semitone offsets
    private final int[] leadNote, leadLen;  // per step (midi, -1)
    private final int[] bassNote, bassLen;
    private final int[] arpNote;
    private final boolean[] kick, snare, hat, ohat;
    private final float[] noteFreq = new float[128];

    public SongPlayer(SongDef d) {
        def = d;
        bars = d.bars();
        steps = bars * 16;
        stepSec = 60f / d.bpm / 4f;
        for (int i = 0; i < 128; i++) noteFreq[i] = (float) (440.0 * Math.pow(2, (i - 69) / 12.0));
        partsPerBar = new int[bars];
        sectionStartBar = new int[bars];
        sectionLen = new int[bars];
        // arrangement
        String a = d.arrangement;
        int bar = 0, i = 0;
        while (i < a.length()) {
            char c = a.charAt(i++);
            int j = i;
            while (j < a.length() && Character.isDigit(a.charAt(j))) j++;
            int len = Integer.parseInt(a.substring(i, j));
            i = j;
            int parts;
            switch (c) {
                case 'i': parts = PAD | ARP | HAT; break;
                case 'b': parts = KICK | HAT | BASS | ARP | PAD | RISER; break;
                case 'd': parts = KICK | SNARE | HAT | OHAT | BASS | LEAD | PAD | ARP; break;
                case 'k': parts = PAD | ARP | LEAD | HAT; break;
                case 'o': parts = PAD | KICK | ARP; break;
                default: parts = PAD; break;
            }
            for (int b = 0; b < len && bar < bars; b++, bar++) {
                int p = parts;
                if (b == 0 && (c == 'd' || c == 'b')) p |= CRASH;
                if (c == 'b' && b == len - 1) p |= FILL;
                if (c == 'd' && b == len - 1 && len >= 8) p |= FILL;
                partsPerBar[bar] = p;
                sectionStartBar[bar] = bar - b;
                sectionLen[bar] = len;
            }
        }
        // harmony
        chordRoot = new int[bars];
        chordTones = new int[bars][3];
        for (int b = 0; b < bars; b++) {
            int deg = d.prog[b % d.prog.length];
            chordRoot[b] = scaleNote(deg);
            chordTones[b][0] = scaleNote(deg);
            chordTones[b][1] = scaleNote(deg + 2);
            chordTones[b][2] = scaleNote(deg + 4);
        }
        // patterns
        leadNote = new int[steps]; leadLen = new int[steps];
        bassNote = new int[steps]; bassLen = new int[steps];
        arpNote = new int[steps];
        kick = new boolean[steps]; snare = new boolean[steps]; hat = new boolean[steps]; ohat = new boolean[steps];
        java.util.Arrays.fill(leadNote, -1);
        java.util.Arrays.fill(bassNote, -1);
        java.util.Arrays.fill(arpNote, -1);
        composeDrums();
        composeBass();
        composeArp();
        composeLead();
    }

    private int scaleNote(int degree) {
        int[] sc = def.scale;
        int idx = ((degree % 7) + 7) % 7;
        int oct = (degree - idx) / 7;
        return oct * 12 + sc[idx];
    }

    private int rnd(int a, int b) {
        int h = def.seed * 374761393 + a * 668265263 + b * 2147483629;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return h & 0x7fffffff;
    }

    private void composeDrums() {
        int style = def.drumStyle;
        for (int b = 0; b < bars; b++) {
            int p = partsPerBar[b];
            for (int s = 0; s < 16; s++) {
                int st = b * 16 + s;
                boolean k = false, sn = false, h = false, oh = false;
                switch (style) {
                    case 0: // four on the floor
                        k = s % 4 == 0;
                        sn = s == 4 || s == 12;
                        h = s % 2 == 0;
                        oh = s % 4 == 2;
                        break;
                    case 1: // breakbeat
                        k = s == 0 || s == 6 || s == 10 || (s == 14 && b % 2 == 1);
                        sn = s == 4 || s == 12 || (s == 15 && b % 4 == 3);
                        h = s % 2 == 0;
                        oh = s == 14;
                        break;
                    case 2: // half time
                        k = s == 0 || s == 10 || (s == 3 && b % 2 == 0);
                        sn = s == 8;
                        h = s % 2 == 0;
                        oh = s == 6 || s == 14;
                        break;
                    default: // drum & bass
                        k = s == 0 || s == 10;
                        sn = s == 4 || s == 12 || (s == 7 && b % 2 == 1);
                        h = true;
                        oh = s == 2 || s == 10;
                        break;
                }
                if ((p & FILL) != 0 && s >= 8) sn = (s % 2 == 0) || s >= 12;
                if ((p & RISER) != 0 && (p & SNARE) == 0) sn = (p & FILL) != 0 && s >= 8 && (s % 2 == 0 || s >= 12);
                kick[st] = k && (p & KICK) != 0;
                snare[st] = sn && ((p & SNARE) != 0 || (p & FILL) != 0);
                hat[st] = h && (p & HAT) != 0;
                ohat[st] = oh && (p & OHAT) != 0;
            }
        }
    }

    private void composeBass() {
        for (int b = 0; b < bars; b++) {
            if ((partsPerBar[b] & BASS) == 0) continue;
            int root = def.root + chordRoot[b];
            if (root - def.root > 7) root -= 12;
            int pat = rnd(77, b % 4 == 3 ? 3 : (b % 2)) % 4;
            for (int s = 0; s < 16; s++) {
                int st = b * 16 + s;
                boolean on;
                int note = root;
                switch (pat) {
                    case 0: on = s % 2 == 0 && s % 4 != 0; break;         // offbeat pump
                    case 1: on = s % 4 != 0 || s == 0; if (s % 8 == 6) note = root + 12; break;
                    case 2: on = s == 0 || s == 3 || s == 6 || s == 8 || s == 11 || s == 14; if (s == 14) note = root + chordTones[b][1] - chordTones[b][0]; break;
                    default: on = s % 2 == 0; if (s % 4 == 2) note = root + 12; break;
                }
                if (def.drumStyle == 2) on = s == 0 || s == 6 || s == 10 || s == 13;
                if (on) {
                    bassNote[st] = note;
                    bassLen[st] = def.drumStyle == 2 ? 3 : 1;
                }
            }
        }
    }

    private void composeArp() {
        for (int b = 0; b < bars; b++) {
            if ((partsPerBar[b] & ARP) == 0) continue;
            int[] ct = chordTones[b];
            int shape = rnd(55, b / 4) % 3;
            for (int s = 0; s < 16; s++) {
                if (s % 2 == 1 && (partsPerBar[b] & LEAD) != 0) continue;
                int idx;
                switch (shape) {
                    case 0: idx = s % 4; break;
                    case 1: idx = (s / 2) % 4; break;
                    default: idx = (s * 3) % 5; break;
                }
                int oct = idx >= 3 ? 12 : 0;
                arpNote[b * 16 + s] = def.root + 24 + ct[idx % 3] + oct;
            }
        }
    }

    private void composeLead() {
        // A 2-bar rhythmic motif per section, repeated with melodic variation.
        for (int b = 0; b < bars; b++) {
            if ((partsPerBar[b] & LEAD) == 0) continue;
            int sec = sectionStartBar[b];
            int motifSeed = rnd(sec, 999) % 6;
            int[][] rhythms = {
                    {0, 3, 6, 8, 10, 12, 14},
                    {0, 2, 4, 7, 10, 12},
                    {0, 3, 6, 10, 12},
                    {0, 4, 6, 8, 11, 14},
                    {0, 2, 3, 6, 8, 10, 11, 14},
                    {0, 6, 8, 12, 14}};
            int[] rh = rhythms[(motifSeed + (b - sec) % 2) % rhythms.length];
            int prevDeg = 7 + (rnd(sec, 5) % 3);
            for (int k = 0; k < rh.length; k++) {
                int s = rh[k];
                int st = b * 16 + s;
                int deg;
                boolean strong = s % 8 == 0;
                if (strong) {
                    int[] chordDegs = {0, 2, 4};
                    int base = def.prog[b % def.prog.length];
                    deg = base + chordDegs[rnd(b, s) % 3];
                    while (deg < 5) deg += 7;
                    while (deg > 12) deg -= 7;
                } else {
                    int step = (rnd(b * 31 + (b - sec) % 2, s) % 5) - 2;
                    if (step == 0) step = 1;
                    deg = prevDeg + step;
                    if (deg < 4) deg += 3;
                    if (deg > 13) deg -= 3;
                }
                prevDeg = deg;
                int next = k + 1 < rh.length ? rh[k + 1] : 16;
                leadNote[st] = def.root + 24 + scaleNote(deg);
                leadLen[st] = Math.max(1, next - s);
            }
        }
    }

    // ------------------------------------------------------------------ synthesis helpers

    private static float sin(float phase) {
        // phase in cycles
        float p = phase - (float) Math.floor(phase);
        float idx = p * TABLE;
        int i = (int) idx;
        float f = idx - i;
        return SIN[i] + (SIN[i + 1] - SIN[i]) * f;
    }

    /** Band-limited waveform built from a few harmonics. */
    private static float osc(int wave, float phase, int harmonics) {
        float v = 0;
        switch (wave) {
            case 0: // square
                for (int k = 1; k <= harmonics * 2; k += 2) v += sin(phase * k) / k;
                return v * 1.1f;
            case 1: // saw
                for (int k = 1; k <= harmonics; k++) v += sin(phase * k) / k;
                return v * 0.6f;
            case 2: // triangle
                v = sin(phase) - sin(phase * 3) / 9f + sin(phase * 5) / 25f;
                return v * 0.9f;
            default: // pulse 25%
                for (int k = 1; k <= harmonics; k++) v += sin(k * 0.25f) * sin(phase * k + 0.25f) / k;
                return v * 0.9f;
        }
    }

    private static float noise(long n) {
        long h = n * 6364136223846793005L + 1442695040888963407L;
        h ^= h >>> 29;
        h *= 0xbf58476d1ce4e5b9L;
        h ^= h >>> 32;
        return ((h & 0xffff) / 32768f) - 1f;
    }

    // ------------------------------------------------------------------ rendering

    /** Renders samples [start, start+count) at the given rate into out (mixed, multiplied by vol). */
    public void render(float[] out, int off, int count, long startSample, int rate, float vol) {
        float invRate = 1f / rate;
        double total = steps * (double) stepSec;
        for (int n = 0; n < count; n++) {
            long sampleIdx = startSample + n;
            double tAbs = sampleIdx * (double) invRate;
            double t = tAbs % total;
            if (t < 0) t += total;
            out[off + n] += sample((float) t, sampleIdx) * vol;
        }
    }

    private float lastKickT(int st, float into) {
        for (int k = 0; k < 8; k++) {
            int s = st - k;
            if (s < 0) break;
            if (kick[s]) return k * stepSec + into;
        }
        return 99f;
    }

    public float sample(float t, long idx) {
        int st = (int) (t / stepSec);
        if (st >= steps) st = steps - 1;
        float into = t - st * stepSec;
        int bar = st / 16;
        int parts = partsPerBar[bar];
        float e = def.energy;
        float out = 0;

        // ---- kick
        float tk = lastKickT(st, into);
        if (tk < 0.4f) {
            float ph = 45f * tk + 110f * 0.028f * (1f - (float) Math.exp(-tk / 0.028f));
            float env = (float) Math.exp(-tk / 0.16f);
            out += sin(ph) * env * 0.9f;
            if (tk < 0.004f) out += noise(idx) * 0.15f * (1 - tk / 0.004f);
        }
        float duck = tk < 0.3f ? 1f - 0.55f * (float) Math.exp(-tk / 0.09f) : 1f;

        // ---- snare
        float ts = lastHit(snare, st, into, 4);
        if (ts < 0.3f) {
            float env = (float) Math.exp(-ts / 0.09f);
            float fillBoost = (parts & FILL) != 0 ? 0.5f + 0.5f * ((st % 16) / 16f) : 1f;
            out += (noise(idx) * 0.5f + sin(185f * ts) * (float) Math.exp(-ts / 0.04f) * 0.45f) * env * 0.55f * fillBoost;
        }
        // ---- hats
        float th = lastHit(hat, st, into, 2);
        if (th < 0.08f) {
            float hn = noise(idx) - noise(idx - 1);
            out += hn * (float) Math.exp(-th / 0.018f) * 0.12f * (0.6f + 0.4f * e);
        }
        float to = lastHit(ohat, st, into, 2);
        if (to < 0.25f) {
            float hn = noise(idx + 7) - noise(idx + 6);
            out += hn * (float) Math.exp(-to / 0.07f) * 0.08f;
        }
        // ---- crash
        if ((parts & CRASH) != 0) {
            float tc = (st % 16) * stepSec + into;
            if (tc < 2.5f) {
                float hn = noise(idx + 13) - noise(idx + 12);
                out += hn * (float) Math.exp(-tc / 0.6f) * 0.16f;
            }
        }
        // ---- riser (build sections)
        if ((parts & RISER) != 0) {
            int secStart = sectionStartBar[bar];
            int len = sectionLen[bar];
            float prog = ((bar - secStart) * 16 + (st % 16) + into / stepSec) / (len * 16f);
            float nf = noise(idx + 99) * 0.5f + noise(idx + 98) * 0.5f;
            out += nf * prog * prog * 0.12f;
            out += sin(t * (200f + 900f * prog * prog)) * prog * 0.03f;
        }

        // ---- bass
        float bv = voice(bassNote, bassLen, st, into, 8);
        if (bv != 0) out += bv * duck * 0.42f;

        // ---- pad
        if ((parts & PAD) != 0) {
            int[] ct = chordTones[bar];
            float barT = (st % 16) * stepSec + into;
            float att = Math.min(1f, barT / 0.4f);
            float pv = 0;
            for (int k = 0; k < 3; k++) {
                float f = noteFreq[def.root + 24 + ct[k]];
                pv += osc(1, f * t, 4) + osc(1, f * 1.006f * t + 0.3f, 4);
            }
            out += pv * 0.035f * att * duck;
        }

        // ---- arp
        int as = -1;
        for (int k = 0; k < 2; k++) if (st - k >= 0 && arpNote[st - k] >= 0) { as = st - k; break; }
        if (as >= 0) {
            float ta = (st - as) * stepSec + into;
            float env = (float) Math.exp(-ta / 0.07f);
            float f = noteFreq[arpNote[as]];
            out += osc(3, f * ta, 5) * env * 0.11f;
        }

        // ---- lead (with an echo)
        float lv = leadAt(t);
        float echo = leadAt(t - stepSec * 3) * 0.35f + leadAt(t - stepSec * 6) * 0.15f;
        out += (lv + echo) * 0.2f;

        // soft clip
        out = out / (1f + Math.abs(out) * 0.3f);
        return out * 0.9f;
    }

    private float lastHit(boolean[] pat, int st, float into, int lookback) {
        for (int k = 0; k < lookback; k++) {
            int s = st - k;
            if (s < 0) break;
            if (pat[s]) return k * stepSec + into;
        }
        return 99f;
    }

    private float voice(int[] notes, int[] lens, int st, float into, int lookback) {
        for (int k = 0; k < lookback; k++) {
            int s = st - k;
            if (s < 0) break;
            if (notes[s] >= 0) {
                float tn = k * stepSec + into;
                float len = lens[s] * stepSec;
                if (tn > len + 0.05f) return 0;
                float env = Math.min(1f, tn / 0.005f) * (tn > len ? Math.max(0, 1 - (tn - len) / 0.05f) : 1f);
                env *= 0.75f + 0.25f * (float) Math.exp(-tn / 0.08f);
                float f = noteFreq[notes[s]];
                return (osc(1, f * tn, 6) * 0.8f + sin(f * 0.5f * tn) * 0.6f) * env;
            }
        }
        return 0;
    }

    private float leadAt(float t) {
        if (t < 0) return 0;
        int st = (int) (t / stepSec);
        if (st >= steps) return 0;
        float into = t - st * stepSec;
        for (int k = 0; k < 8; k++) {
            int s = st - k;
            if (s < 0) break;
            if (leadNote[s] >= 0) {
                float tn = k * stepSec + into;
                float len = leadLen[s] * stepSec * 0.9f;
                if (tn > len + 0.08f) return 0;
                float env = Math.min(1f, tn / 0.008f) * (tn > len ? Math.max(0, 1 - (tn - len) / 0.08f) : 1f);
                env *= 0.7f + 0.3f * (float) Math.exp(-tn / 0.15f);
                float f = noteFreq[leadNote[s]];
                float vib = tn > 0.2f ? 0.004f * sin(5.5f * tn) : 0;
                float ph = f * tn * (1 + vib);
                return (osc(def.leadWave, ph, 6) + osc(def.leadWave, ph * 1.005f + 0.2f, 4) * 0.5f) * env * 0.7f;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ visual sync

    public float lengthSeconds() { return steps * stepSec; }

    /** Kick envelope in [0,1] for music-synced visual pulses. */
    public float kickPulse(float t) {
        if (t < 0) return 0;
        t = t % lengthSeconds();
        int st = (int) (t / stepSec);
        if (st >= steps) return 0;
        float tk = lastKickT(st, t - st * stepSec);
        if (tk > 0.5f) {
            // sections without kicks still pulse gently on the beat
            float beat = t * def.bpm / 60f;
            float ph = beat - (float) Math.floor(beat);
            return 0.35f * (float) Math.exp(-ph * 4f);
        }
        return (float) Math.exp(-tk / 0.12f);
    }

    public float beat(float t) { return t * def.bpm / 60f; }

    /** Overall intensity of the section playing at time t (0..1). */
    public float intensity(float t) {
        if (t < 0) return 0;
        t = t % lengthSeconds();
        int bar = Math.min(bars - 1, (int) (t / (stepSec * 16)));
        int p = partsPerBar[bar];
        float v = 0.2f;
        if ((p & KICK) != 0) v += 0.3f;
        if ((p & LEAD) != 0) v += 0.3f;
        if ((p & SNARE) != 0) v += 0.2f;
        return Math.min(1, v);
    }
}
