package com.pulsevector.core.audio;

/**
 * Mixes the real-time music synthesizer and sound effects. The platform audio thread calls
 * {@link #render(short[], int)}; game code calls the control methods from the game thread.
 */
public final class Mixer {
    public final int rate;
    public final Sfx sfx;
    private SongPlayer song;
    private long songPos;              // next sample index (song time) to render
    private boolean playing;
    private boolean loop = true;
    private float fade = 1f, fadeTarget = 1f, fadeRate = 0f;
    public volatile float musicVolume = 0.8f, sfxVolume = 0.8f;
    /** Seconds between rendering a sample and hearing it (buffer latency). */
    public volatile float latency = 0.08f;
    public volatile float userOffset = 0f;

    private static final int VOICES = 12;
    private final float[][] vData = new float[VOICES][];
    private final float[] vPos = new float[VOICES];
    private final float[] vVol = new float[VOICES];
    private final float[] vPitch = new float[VOICES];
    private float[] mix = new float[2048];
    private final SongPlayer[] cache = new SongPlayer[Songs.ALL.length];

    public Mixer(int rate) {
        this.rate = rate;
        sfx = new Sfx(rate);
    }

    public SongPlayer player(int songId) {
        if (songId < 0 || songId >= cache.length) songId = 1;
        synchronized (cache) {
            if (cache[songId] == null) cache[songId] = new SongPlayer(Songs.get(songId));
            return cache[songId];
        }
    }

    /** Starts a song so that the listener hears song time {@code t} right now. */
    public void playSong(int songId, float t, boolean loop) {
        SongPlayer p = player(songId);
        synchronized (this) {
            song = p;
            float renderT = t + latency + userOffset;
            songPos = (long) (renderT * rate);
            playing = true;
            this.loop = loop;
            fade = t > 0.05f ? 0f : 1f;
            fadeTarget = 1f;
            fadeRate = 1f / (0.08f * rate);
        }
    }

    public synchronized void stopMusic(float fadeSeconds) {
        if (!playing) return;
        if (fadeSeconds <= 0) {
            playing = false;
            return;
        }
        fadeTarget = 0f;
        fadeRate = 1f / (fadeSeconds * rate);
    }

    public synchronized boolean isPlaying(int songId) {
        return playing && song != null && song.def.id == songId && fadeTarget > 0;
    }

    /** Song time currently being heard. */
    public synchronized float musicTime() {
        if (song == null) return 0;
        return songPos / (float) rate - latency - userOffset;
    }

    public synchronized SongPlayer current() { return song; }

    public void play(int id) { play(id, 1f, 1f); }

    public synchronized void play(int id, float vol, float pitch) {
        if (id < 0 || id >= Sfx.COUNT) return;
        int best = 0;
        float bestPos = -1;
        for (int i = 0; i < VOICES; i++) {
            if (vData[i] == null) { best = i; bestPos = Float.MAX_VALUE; break; }
            if (vPos[i] > bestPos) { bestPos = vPos[i]; best = i; }
        }
        vData[best] = sfx.data[id];
        vPos[best] = 0;
        vVol[best] = vol;
        vPitch[best] = pitch;
    }

    public synchronized void render(short[] out, int frames) {
        if (mix.length < frames) mix = new float[frames];
        java.util.Arrays.fill(mix, 0, frames, 0f);
        if (playing && song != null) {
            float vol = musicVolume;
            if (fade != fadeTarget || fade < 1f) {
                // apply fade per-sample by rendering into mix then scaling
                song.render(mix, 0, frames, songPos, rate, vol);
                for (int i = 0; i < frames; i++) {
                    if (fade < fadeTarget) fade = Math.min(fadeTarget, fade + fadeRate);
                    else if (fade > fadeTarget) fade = Math.max(fadeTarget, fade - fadeRate);
                    mix[i] *= fade;
                }
                if (fade <= 0f && fadeTarget <= 0f) playing = false;
            } else {
                song.render(mix, 0, frames, songPos, rate, vol);
            }
            songPos += frames;
            if (!loop && songPos > song.lengthSeconds() * rate) playing = false;
        }
        float sv = sfxVolume;
        for (int v = 0; v < VOICES; v++) {
            float[] d = vData[v];
            if (d == null) continue;
            float p = vPos[v], pitch = vPitch[v], vol = vVol[v] * sv;
            for (int i = 0; i < frames; i++) {
                int ip = (int) p;
                if (ip >= d.length - 1) { d = null; break; }
                float f = p - ip;
                mix[i] += (d[ip] + (d[ip + 1] - d[ip]) * f) * vol;
                p += pitch;
            }
            vPos[v] = p;
            if (d == null) vData[v] = null;
        }
        for (int i = 0; i < frames; i++) {
            float s = mix[i];
            if (s > 1f) s = 1f;
            else if (s < -1f) s = -1f;
            out[i] = (short) (s * 32000f);
        }
    }
}
