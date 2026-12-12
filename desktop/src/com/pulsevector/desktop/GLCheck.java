package com.pulsevector.desktop;

import com.pulsevector.core.Game;
import com.pulsevector.core.screens.GameScreen;

/** Renders a gameplay frame in software and records its draw calls for the WebGL comparison. */
public final class GLCheck {
    public static void main(String[] a) throws Exception {
        String out = a[0];
        Harness h = new Harness("app/src/main/assets", out + "/st", 1280, 720);
        Game g = h.game;
        g.setScreenNow(new GameScreen(g, g.library.official.get(1), 0, false, -1, null));
        h.frames(200);
        h.recorder.startRecording(out + "/frame.bin");
        h.frame();
        h.shot(out + "/frame_soft.png");
    }
}
