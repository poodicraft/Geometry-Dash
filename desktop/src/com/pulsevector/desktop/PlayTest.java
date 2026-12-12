package com.pulsevector.desktop;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.World;
import com.pulsevector.core.screens.GameScreen;

import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * End-to-end playthrough: solves each official level, then plays it through the real
 * GameScreen by sending timestamped touch events (exactly as the Android activity does),
 * verifying the level completes and taking screenshots along the way.
 */
public final class PlayTest {
    static final long TICK_NS = 1_000_000_000L / 240;

    public static void main(String[] args) throws Exception {
        String out = args[0];
        String only = args.length > 1 ? args[1] : null;
        new java.io.File(out).mkdirs();
        Harness h = new Harness("app/src/main/assets", out + "/storage", 1600, 720);
        Game g = h.game;
        h.frames(30);
        int ok = 0, total = 0;
        for (int li = 0; li < g.library.official.size(); li++) {
            Level level = g.library.official.get(li);
            if (only != null && !only.equals(level.key)) continue;
            total++;
            Solver sv = new Solver();
            int[] steps = {24, 24, 20, 16, 14, 12, 10};
            sv.stepTicks = level.platformer ? 12 : steps[Math.max(0, Math.min(6, level.difficulty))];
            sv.cap = level.platformer ? 400 : 120;
            Solver.Result res = sv.solve(level);
            if (!res.ok) {
                System.out.println(level.key + ": solver failed " + res);
                continue;
            }
            GameScreen gs = new GameScreen(g, level, 0, false, -1, null);
            g.setScreenNow(gs);
            Field simF = GameScreen.class.getDeclaredField("simNanos");
            simF.setAccessible(true);
            Field stateF = GameScreen.class.getDeclaredField("state");
            stateF.setAccessible(true);
            long start = simF.getLong(gs);
            // build timestamped events from the decision list
            ArrayList<long[]> ev = new ArrayList<long[]>(); // time, pointer, action(0 down,1 up), x, y
            int prev = 0;
            float W = g.ui.W, s = g.ui.scale;
            for (int k = 0; k < res.inputs.length; k++) {
                int a = res.inputs[k];
                long t = start + (long) k * res.stepTicks * TICK_NS + 1;
                for (int pl = 0; pl < 2; pl++) {
                    boolean now = (a & (1 << pl)) != 0, was = (prev & (1 << pl)) != 0;
                    float px = pl == 0 ? W * 0.75f : W * 0.25f, py = 360;
                    if (now && !was) ev.add(new long[]{t, pl, 0, (long) (px * s), (long) (py * s)});
                    if (!now && was) ev.add(new long[]{t, pl, 1, (long) (px * s), (long) (py * s)});
                }
                int mv = (a >> 2) & 3, pmv = (prev >> 2) & 3;
                if (mv != pmv) {
                    if (pmv != 0) ev.add(new long[]{t, 2, 1, (long) ((pmv == 2 ? 90 : 270) * s), (long) (650 * s)});
                    if (mv != 0) ev.add(new long[]{t, 2, 0, (long) ((mv == 2 ? 90 : 270) * s), (long) (650 * s)});
                }
                prev = a;
            }
            h.backend.enabled = false;
            int ei = 0;
            int shot = 0;
            float[] shotsAt = {0.08f, 0.3f, 0.55f, 0.8f};
            int frames = 0;
            while (stateF.getInt(gs) == 0 && frames < 60 * 300) {
                long next = h.nanos + 16666667L;
                while (ei < ev.size() && ev.get(ei)[0] <= next) {
                    long[] e = ev.get(ei++);
                    g.touch(e[2] == 0 ? Screen.DOWN : Screen.UP, (int) e[1], e[3], e[4], e[0]);
                }
                World w = gs.world();
                boolean wantShot = shot < shotsAt.length && w.progress() >= shotsAt[shot];
                h.backend.enabled = wantShot;
                h.frame();
                if (wantShot) {
                    h.shot(out + "/" + level.key + "_" + shot + ".png");
                    shot++;
                }
                frames++;
            }
            int st = stateF.getInt(gs);
            World w = gs.world();
            boolean done = st == 2;
            if (done) ok++;
            System.out.println(level.key + " " + level.name + ": " + (done ? "COMPLETED" : "FAILED at " + String.format("%.0f%%", w.progress() * 100) + " x=" + w.p1.x)
                    + " solverCoins=" + Integer.bitCount(res.coins) + " coins=" + (w.coinCollected(0) ? 1 : 0) + (w.coinCollected(1) ? 1 : 0) + (w.coinCollected(2) ? 1 : 0));
            h.backend.enabled = true;
            h.frames(40);
            h.shot(out + "/" + level.key + "_end.png");
        }
        System.out.println("playthrough: " + ok + "/" + total + " completed through GameScreen touch input");
    }
}
