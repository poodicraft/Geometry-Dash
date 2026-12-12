package com.pulsevector.android;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Process;
import android.util.Log;

import com.pulsevector.core.audio.Mixer;

/** Streams the software mixer to an AudioTrack on a dedicated high-priority thread. */
public final class AudioOut implements Runnable {
    private final Mixer mixer;
    private Thread thread;
    private volatile boolean running;

    public AudioOut(Mixer mixer) { this.mixer = mixer; }

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(this, "PulseVectorAudio");
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        if (thread != null) {
            try { thread.join(500); } catch (InterruptedException ignored) { }
            thread = null;
        }
    }

    @Override
    public void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        int rate = mixer.rate;
        int minBytes = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBytes <= 0) minBytes = 4096;
        int chunkFrames = 512;
        int bufBytes = Math.max(minBytes, chunkFrames * 2 * 2);
        AudioTrack track;
        try {
            track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, bufBytes, AudioTrack.MODE_STREAM);
        } catch (Exception e) {
            Log.e("PulseVector", "audio init", e);
            running = false;
            return;
        }
        if (track.getState() != AudioTrack.STATE_INITIALIZED) {
            track.release();
            running = false;
            return;
        }
        // audio we render now is heard after the device buffer drains
        mixer.latency = (bufBytes / 2f) / rate + 0.02f;
        short[] buf = new short[chunkFrames];
        track.play();
        while (running) {
            mixer.render(buf, chunkFrames);
            int off = 0;
            while (off < chunkFrames && running) {
                int w = track.write(buf, off, chunkFrames - off);
                if (w <= 0) break;
                off += w;
            }
        }
        try {
            track.pause();
            track.flush();
            track.stop();
        } catch (Exception ignored) { }
        track.release();
    }
}
