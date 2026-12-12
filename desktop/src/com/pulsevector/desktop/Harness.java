package com.pulsevector.desktop;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.gfx.Atlas;
import com.pulsevector.core.gfx.Font;

/** Boots the real engine on the software backend. */
public final class Harness {
    public final DesktopPlatform platform;
    public final SoftBackend backend;
    public final RecordBackend recorder;
    public final Game game;
    public final Atlas atlas;
    public final short[] audio = new short[4096];
    public long nanos = 1000000000L;
    public final int width, height;

    public Harness(String assets, String storage, int w, int h) throws Exception {
        platform = new DesktopPlatform(assets, storage);
        atlas = new Atlas(platform.readAsset("atlas.txt"));
        Font font = new Font(platform.readAsset("font.txt"), atlas.pageW, atlas.pageH);
        backend = new SoftBackend(assets, atlas.pageFiles);
        recorder = new RecordBackend(backend);
        game = new Game(platform, 44100);
        width = w;
        height = h;
        game.resize(w, h);
        game.init(recorder, atlas, font);
        game.mixer.latency = 0;
        game.fixedClock = nanos;
    }

    public void frames(int n) {
        for (int i = 0; i < n; i++) frame();
    }

    public void frame() {
        nanos += 16666667L;
        game.fixedClock = nanos;
        game.mixer.render(audio, 735);
        game.frame(1 / 60f);
    }

    /** Taps at UI coordinates (720-high virtual space). */
    public void tap(float ux, float uy) {
        float s = game.ui.scale;
        game.touch(Screen.DOWN, 0, ux * s, uy * s, nanos);
        frame();
        game.touch(Screen.UP, 0, ux * s, uy * s, nanos);
        frame();
    }

    public void down(int ptr, float ux, float uy) {
        float s = game.ui.scale;
        game.touch(Screen.DOWN, ptr, ux * s, uy * s, nanos);
    }

    public void move(int ptr, float ux, float uy) {
        float s = game.ui.scale;
        game.touch(Screen.MOVE, ptr, ux * s, uy * s, nanos);
    }

    public void up(int ptr, float ux, float uy) {
        float s = game.ui.scale;
        game.touch(Screen.UP, ptr, ux * s, uy * s, nanos);
    }

    public void shot(String path) throws Exception {
        backend.save(path);
    }
}
