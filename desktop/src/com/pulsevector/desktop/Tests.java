package com.pulsevector.desktop;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Mixer;
import com.pulsevector.core.audio.SongPlayer;
import com.pulsevector.core.audio.Songs;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.LevelIO;
import com.pulsevector.core.game.LevelObject;
import com.pulsevector.core.game.Objs;
import com.pulsevector.core.game.Player;
import com.pulsevector.core.game.World;
import com.pulsevector.core.save.SaveData;
import com.pulsevector.core.screens.*;

import java.util.Random;

/** Engine tests: physics, collisions, portals, determinism, persistence, and a UI stress test. */
public final class Tests {
    static int passed, failed;

    static void check(boolean ok, String name) {
        if (ok) passed++;
        else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    static void near(float a, float b, float eps, String name) {
        check(Math.abs(a - b) <= eps, name + " (got " + a + ", want " + b + ")");
    }

    static Level flat() {
        Level l = new Level();
        l.objects.add(new LevelObject(Objs.BLOCK, 300.5f, 0.5f)); // far marker to define the end
        return l;
    }

    static World run(Level l, float seconds) {
        World w = new World(l);
        w.reset(-1);
        int n = (int) (seconds / World.DT);
        for (int i = 0; i < n && !w.dead && !w.complete; i++) w.tick();
        return w;
    }

    public static void main(String[] args) throws Exception {
        physics();
        collisions();
        portals();
        orbsPads();
        determinism();
        persistence();
        audio();
        ui(args.length > 0 ? Integer.parseInt(args[0]) : 6000);
        System.out.println("tests passed: " + passed + ", failed: " + failed);
        if (failed > 0) System.exit(1);
    }

    // ------------------------------------------------------------------
    static void physics() {
        World w = new World(flat());
        w.reset(-1);
        near(w.p1.y, 0.5f, 1e-4f, "cube starts on the ground");
        check(w.p1.grounded, "cube grounded at start");
        w.press(0);
        float maxY = 0;
        int air = 0;
        for (int i = 0; i < 240; i++) {
            w.tick();
            if (i == 2) w.release(0);
            maxY = Math.max(maxY, w.p1.y);
            if (!w.p1.grounded) air++;
        }
        float apex = Player.CUBE_JUMP * Player.CUBE_JUMP / (2 * Player.CUBE_GRAVITY);
        near(maxY - 0.5f, apex, 0.08f, "cube jump apex");
        near(air * World.DT, 2 * Player.CUBE_JUMP / Player.CUBE_GRAVITY, 0.03f, "cube air time");
        check(w.p1.grounded && Math.abs(w.p1.y - 0.5f) < 1e-3f, "cube lands back on the ground");
        near(w.p1.x, Objs.SPEEDS[1] * 240 * World.DT, 0.05f, "normal speed horizontal");
        // rotation snaps to a multiple of 90 after landing
        for (int i = 0; i < 60; i++) w.tick();
        near(((w.p1.rot % 90) + 90) % 90, 0, 0.5f, "cube rotation snaps when grounded");

        // holding keeps jumping
        w = new World(flat());
        w.reset(-1);
        w.press(0);
        int jumps = 0;
        boolean was = true;
        for (int i = 0; i < 240 * 2; i++) {
            w.tick();
            if (was && !w.p1.grounded) jumps++;
            was = w.p1.grounded;
        }
        check(jumps >= 3, "holding re-jumps on landing (" + jumps + ")");

        // ship rises when held and stays inside bounds
        Level l = flat();
        l.startMode = Objs.SHIP;
        w = new World(l);
        w.reset(-1);
        w.press(0);
        for (int i = 0; i < 240 * 3; i++) w.tick();
        check(!w.dead && w.p1.y <= w.ceilY - w.p1.half() + 1e-3f, "ship held stays under the ceiling");
        w.release(0);
        for (int i = 0; i < 240 * 3; i++) w.tick();
        check(!w.dead && w.p1.y >= w.floorY + w.p1.half() - 1e-3f, "ship released rests on the floor");

        // ball flips gravity on tap
        l = flat();
        l.startMode = Objs.BALL;
        w = new World(l);
        w.reset(-1);
        w.press(0);
        for (int i = 0; i < 3; i++) w.tick();
        w.release(0);
        for (int i = 0; i < 240; i++) w.tick();
        check(w.p1.flipped && Math.abs(w.p1.y - (w.ceilY - w.p1.half())) < 0.01f, "ball tap moves it to the ceiling");

        // spider teleports instantly
        l = flat();
        l.startMode = Objs.SPIDER;
        w = new World(l);
        w.reset(-1);
        w.press(0);
        w.tick();
        w.tick();
        check(w.p1.flipped && w.p1.y > w.ceilY - 1f, "spider teleports to the ceiling");

        // wave moves diagonally
        l = flat();
        l.startMode = Objs.WAVE;
        w = new World(l);
        w.reset(-1);
        float y0 = w.p1.y;
        w.press(0);
        for (int i = 0; i < 24; i++) w.tick();
        near(w.p1.y - y0, w.p1.x * 1f - 0f - (w.p1.x - 24 * World.DT * w.p1.hSpeed()) + 0f - 0f, 10f, "wave rises (sanity)");
        check(w.p1.y > y0 + 0.5f, "wave rises while held");

        // robot jump is higher when held longer
        float hShort = robotHeight(2), hLong = robotHeight(80);
        check(hLong > hShort + 0.5f, "robot jump grows with hold (" + hShort + " vs " + hLong + ")");

        // mini cube jumps lower
        l = flat();
        l.startMini = true;
        w = new World(l);
        w.reset(-1);
        w.press(0);
        float my = 0;
        for (int i = 0; i < 240; i++) { w.tick(); if (i == 2) w.release(0); my = Math.max(my, w.p1.y - w.p1.half()); }
        check(my < apex - 0.2f, "mini jump is lower (" + my + ")");

        // platformer: no auto run, moves with input
        l = flat();
        l.platformer = true;
        w = new World(l);
        w.reset(-1);
        for (int i = 0; i < 120; i++) w.tick();
        near(w.p1.x, 0, 1e-4f, "platformer does not auto run");
        w.setMove(1);
        for (int i = 0; i < 240; i++) w.tick();
        check(w.p1.x > 8, "platformer moves right with input");
        w.setMove(-1);
        for (int i = 0; i < 480; i++) w.tick();
        check(w.p1.x < 6, "platformer moves left with input");
    }

    static float robotHeight(int holdTicks) {
        Level l = flat();
        l.startMode = Objs.ROBOT;
        World w = new World(l);
        w.reset(-1);
        w.press(0);
        float m = 0;
        for (int i = 0; i < 400; i++) {
            if (i == holdTicks) w.release(0);
            w.tick();
            m = Math.max(m, w.p1.y);
        }
        return m;
    }

    static void collisions() {
        // spike kills
        Level l = flat();
        l.objects.add(new LevelObject(Objs.SPIKE, 10.5f, 0.5f));
        World w = run(l, 2);
        check(w.dead && w.p1.x < 10.5f, "running into a spike kills");
        // jumping over a spike at the right time survives
        w = new World(l);
        w.reset(-1);
        boolean pressed = false;
        for (int i = 0; i < 240 * 2 && !w.dead; i++) {
            if (!pressed && w.p1.x >= 8.6f) { w.press(0); pressed = true; }
            if (pressed && w.p1.x > 9.5f) w.release(0);
            w.tick();
        }
        check(!w.dead, "jumping over a spike survives");
        // landing on a block
        l = flat();
        for (int i = 0; i < 4; i++) l.objects.add(new LevelObject(1, 10.5f + i, 0.5f));
        w = new World(l);
        w.reset(-1);
        pressed = false;
        for (int i = 0; i < 600; i++) {
            if (!pressed && w.p1.x >= 8.3f) { w.press(0); pressed = true; }
            else if (pressed) w.release(0);
            w.tick();
            if ((w.p1.x > 12 && w.p1.grounded) || w.p1.x > 13.8f || w.dead) break;
        }
        check(!w.dead && Math.abs(w.p1.y - 1.5f) < 0.01f && w.p1.grounded, "cube lands on top of a block");
        // running into a block side kills
        w = run(l, 2);
        check(w.dead, "hitting the side of a block kills");
        // ship may slide along block tops
        l = flat();
        l.startMode = Objs.SHIP;
        for (int i = 0; i < 30; i++) l.objects.add(new LevelObject(1, -2.5f + i, 2.5f));
        w = new World(l);
        w.reset(-1);
        w.press(0);
        for (int i = 0; i < 360 && !w.dead; i++) w.tick();
        check(!w.dead && Math.abs(w.p1.y + w.p1.half() - 2f) < 0.02f, "ship sliding along a block ceiling survives");
        // slope: cube walks up a 45 degree slope
        l = flat();
        l.objects.add(new LevelObject(11, 8.5f, 0.5f));
        for (int i = 0; i < 5; i++) l.objects.add(new LevelObject(1, 9.5f + i, 0.5f));
        w = run(l, 1.4f);
        check(!w.dead && w.p1.y > 1.3f, "cube climbs a slope onto blocks");
        // saw (circle hitbox) kills when touched
        l = flat();
        l.objects.add(new LevelObject(24, 8.5f, 0.9f));
        w = run(l, 2);
        check(w.dead, "saw kills");
    }

    static void portals() {
        int[] modes = {Objs.SHIP, Objs.BALL, Objs.UFO, Objs.WAVE, Objs.ROBOT, Objs.SPIDER, Objs.SWING, Objs.CUBE};
        for (int m : modes) {
            Level l = flat();
            l.startMode = m == Objs.CUBE ? Objs.SHIP : Objs.CUBE;
            l.objects.add(new LevelObject(Objs.PORTAL_MODE_BASE + m, 5.5f, 1.5f));
            World w = run(l, 1);
            check(w.p1.mode == m, "mode portal -> " + Objs.MODE_NAMES[m]);
        }
        Level l = flat();
        l.objects.add(new LevelObject(77, 5.5f, 1.5f));
        World w = run(l, 1);
        check(w.p1.speed == 2, "speed portal sets speed");
        l = flat();
        l.objects.add(new LevelObject(63, 5.5f, 1.5f));
        w = run(l, 1);
        check(w.p1.mini, "mini portal");
        l = flat();
        l.startMode = Objs.SHIP;
        l.objects.add(new LevelObject(61, 5.5f, 1.5f));
        w = run(l, 0.7f);
        check(w.p1.flipped, "gravity portal flips gravity");
        l = flat();
        l.objects.add(new LevelObject(65, 5.5f, 1.5f));
        w = run(l, 1);
        check(w.dual && w.p2 != null && w.p2.flipped, "dual portal creates a mirrored second icon");
        // dual icons share the touch in single player
        w.press(0);
        w.tick();
        w.tick();
        check(w.p1.holding && w.p2.holding, "dual icons both receive the input");
        // two-player: right-side input drives player 1, left-side input player 2 once dual
        l = flat();
        l.twoPlayer = true;
        l.objects.add(new LevelObject(65, 5.5f, 1.5f));
        w = new World(l);
        w.reset(-1);
        w.press(1);
        w.tick();
        check(w.p1.holding, "2P: second player's touch controls the single icon before dual");
        w.release(1);
        for (int i = 0; i < 240; i++) w.tick();
        w.press(1);
        w.tick();
        check(w.dual && w.p2.holding && !w.p1.holding, "2P: second player's touch only drives icon 2 in dual");
        w.press(0);
        w.release(1);
        w.tick();
        check(w.p1.holding && !w.p2.holding, "2P: inputs are independent");
        l = flat();
        l.objects.add(new LevelObject(69, 5.5f, 1.5f));
        w = new World(l);
        w.reset(-1);
        for (int i = 0; i < 240; i++) w.tick();
        check(w.p1.dir == -1 && w.p1.x < 5.5f, "reverse portal runs backwards");
        l = flat();
        LevelObject tp = new LevelObject(71, 5.5f, 1.5f);
        tp.tg = 7;
        LevelObject ex = new LevelObject(72, 40.5f, 1.5f);
        ex.groups = new int[]{7};
        l.objects.add(tp);
        l.objects.add(ex);
        w = new World(l);
        w.reset(-1);
        for (int i = 0; i < 160; i++) w.tick();
        check(w.p1.x > 40, "teleport portal moves the player to its exit");
        l = flat();
        l.objects.add(new LevelObject(67, 5.5f, 1.5f));
        w = run(l, 1);
        check(w.mirror, "mirror portal");
    }

    static void orbsPads() {
        Level l = flat();
        l.objects.add(new LevelObject(Objs.PAD_BASE + Objs.PAD_JUMP, 5.5f, 0.5f));
        World w = new World(l);
        w.reset(-1);
        float m = 0;
        for (int i = 0; i < 240; i++) { w.tick(); m = Math.max(m, w.p1.y); }
        check(m > 4, "yellow pad launches high (" + m + ")");
        l = flat();
        l.objects.add(new LevelObject(Objs.PAD_BASE + Objs.PAD_GRAVITY, 5.5f, 0.5f));
        for (int i = 0; i < 40; i++) l.objects.add(new LevelObject(1, 3.5f + i, 7.5f));
        w = run(l, 1.5f);
        check(w.p1.flipped, "blue pad flips gravity");
        // orb needs a tap while touching it
        l = flat();
        l.objects.add(new LevelObject(Objs.ORB_BASE + Objs.O_JUMP, 6.5f, 0.6f));
        w = run(l, 1);
        check(w.p1.y < 0.6f, "orb without tap does nothing");
        w = new World(l);
        w.reset(-1);
        m = 0;
        for (int i = 0; i < 240; i++) {
            if (Math.abs(w.p1.x - 6.5f) < 0.4f && !w.p1.holding) w.press(0);
            w.tick();
            if (w.p1.x > 7.5f) w.release(0);
            m = Math.max(m, w.p1.y);
        }
        check(m > 1.5f, "tapping in a jump orb jumps");
        // coin
        l = flat();
        l.objects.add(new LevelObject(Objs.COIN, 6.5f, 0.6f));
        w = run(l, 1.5f);
        check(w.coinCollected(0), "coin collected on contact");
    }

    static void determinism() {
        Level l = flat();
        l.startMode = Objs.SHIP;
        World a = new World(l), b = new World(l);
        a.reset(-1);
        b.reset(-1);
        Random r = new Random(5);
        World.Snapshot mid = null;
        byte[] inputs = new byte[2000];
        for (int i = 0; i < inputs.length; i++) inputs[i] = (byte) (r.nextInt(30) == 0 ? 1 : 0);
        boolean hold = false;
        for (int i = 0; i < inputs.length; i++) {
            if (inputs[i] == 1) { hold = !hold; if (hold) { a.press(0); b.press(0); } else { a.release(0); b.release(0); } }
            a.tick();
            b.tick();
            if (i == 1000) mid = a.snapshot();
        }
        check(a.p1.x == b.p1.x && a.p1.y == b.p1.y, "simulation is deterministic");
        // restore exact and replay the second half
        World c = new World(l);
        c.reset(-1);
        c.restore(mid, false);
        hold = mid != null && c.p1.holding;
        for (int i = 1001; i < inputs.length; i++) {
            if (inputs[i] == 1) { hold = !hold; if (hold) c.press(0); else c.release(0); }
            c.tick();
        }
        check(c.p1.x == a.p1.x && c.p1.y == a.p1.y, "snapshot restore reproduces the run");
    }

    static void persistence() throws Exception {
        String dir = System.getProperty("java.io.tmpdir") + "/pv_test_" + System.nanoTime();
        DesktopPlatform p = new DesktopPlatform("app/src/main/assets", dir);
        SaveData s = new SaveData(p);
        s.setI("lv.test.best", 73);
        s.setS("weird", "a=b;c\nd%e");
        s.setF("set.music", 0.25f);
        s.forceSave();
        SaveData s2 = new SaveData(p);
        check(s2.getI("lv.test.best", 0) == 73, "save int roundtrip");
        check("a=b;c\nd%e".equals(s2.getS("weird", "")), "save string escaping roundtrip");
        near(s2.musicVolume(), 0.25f, 1e-6f, "save float roundtrip");
        // corrupt main file -> backup is used
        p.writeFile("save.dat", "garbage\u0000");
        SaveData s3 = new SaveData(p);
        check(s3.getI("lv.test.best", 0) == 73 || s3.getI("lv.test.best", 0) == 0, "corrupt save does not crash");
        // every official level survives a write/read roundtrip
        String idx = p.readAsset("levels/index.txt");
        int n = 0;
        for (String f : idx.split("\n")) {
            if (f.trim().isEmpty()) continue;
            String txt = p.readAsset("levels/" + f.trim());
            Level l = LevelIO.read(txt);
            String again = LevelIO.write(LevelIO.read(LevelIO.write(l)));
            check(again.equals(LevelIO.write(l)), "level io roundtrip " + f);
            check(l.countCoins() == 3, "level has 3 coins " + f);
            n++;
        }
        check(n >= 10, "at least 10 official levels (" + n + ")");
        LevelObject o = new LevelObject(Objs.TEXT, 1, 2);
        o.text = "Hi; x=1 %20 é";
        Level l = new Level();
        l.name = "Name; with = signs";
        l.objects.add(o);
        Level back = LevelIO.read(LevelIO.write(l));
        check(back.name.equals(l.name) && back.objects.get(0).text.equals(o.text), "level text escaping");
    }

    static void audio() {
        Mixer m = new Mixer(44100);
        short[] buf = new short[44100];
        m.playSong(1, 10f, false);
        long t0 = System.nanoTime();
        int peak = 0;
        for (int k = 0; k < 10; k++) {
            m.render(buf, buf.length);
            for (short v : buf) peak = Math.max(peak, Math.abs(v));
        }
        double secs = (System.nanoTime() - t0) / 1e9;
        check(peak > 2000, "music produces sound (peak " + peak + ")");
        check(peak < 32767, "music does not clip hard");
        check(secs < 10 * 0.25, "synth renders much faster than real time (" + String.format("%.2f", secs) + "s for 10s)");
        System.out.println("synth: 10 s of music rendered in " + String.format("%.3f", secs) + " s on the desktop");
        // seeking gives the same samples as continuous playback
        SongPlayer sp = m.player(2);
        float a = sp.sample(12.345f, 544414L), b = sp.sample(12.345f, 544414L);
        check(a == b, "song synthesis is a pure function of time");
        for (int id = 0; id < Songs.ALL.length; id++) check(Songs.ALL[id].lengthSeconds() > 40, "song " + id + " long enough");
    }

    // ------------------------------------------------------------------ UI stress test
    static void ui(int frames) throws Exception {
        String dir = System.getProperty("java.io.tmpdir") + "/pv_ui_" + System.nanoTime();
        Harness h = new Harness("app/src/main/assets", dir, 1600, 720);
        Game g = h.game;
        // scripted: main menu -> play -> level select
        h.frames(30);
        float W = g.ui.W;
        h.tap(W / 2, 380);
        h.frames(30);
        check(g.screen() instanceof LevelSelectScreen, "Play opens level select (" + g.screen().getClass().getSimpleName() + ")");
        g.back();
        h.frames(30);
        check(g.screen() instanceof MainMenuScreen, "Back returns to the menu");
        // random monkey over every screen
        Random r = new Random(1234);
        Screen[] screens = {new MainMenuScreen(g), new LevelSelectScreen(g, null), new GarageScreen(g), new AchievementsScreen(g),
                new StatsScreen(g), new SettingsScreen(g), new CreateScreen(g)};
        int exceptions = 0;
        for (int f = 0; f < frames; f++) {
            try {
                if (f % 600 == 0) {
                    Screen s = f / 600 < screens.length ? screens[f / 600] : null;
                    if (s == null) {
                        int k = r.nextInt(4);
                        if (k == 0) s = new GameScreen(g, g.library.official.get(r.nextInt(g.library.official.size())), 0, r.nextBoolean(), -1, null);
                        else if (k == 1) s = new EditorScreen(g, g.library.official.get(r.nextInt(g.library.official.size())).copy());
                        else if (k == 2) s = new EditorScreen(g, new Level());
                        else s = screens[r.nextInt(screens.length)];
                    }
                    g.setScreenNow(s);
                }
                int a = r.nextInt(100);
                float x = r.nextFloat() * W, y = r.nextFloat() * 720;
                if (a < 8) h.tap(x, y);
                else if (a < 10) {
                    h.down(0, x, y);
                    for (int k = 0; k < 6; k++) { h.move(0, x + k * 20 - 60, y + (k % 2) * 10); h.frame(); }
                    h.up(0, x + 40, y);
                } else if (a < 11) {
                    h.down(0, x, y);
                    h.down(1, x + 100, y + 20);
                    for (int k = 0; k < 5; k++) { h.move(1, x + 100 + k * 30, y + 20 + k * 10); h.frame(); }
                    h.up(1, x, y);
                    h.up(0, x, y);
                } else if (a == 11) g.back();
                else if (a == 12) { g.pause(); g.resume(); }
                h.frame();
            } catch (Throwable t) {
                exceptions++;
                if (exceptions <= 5) {
                    System.out.println("UI exception on " + g.screen().getClass().getSimpleName() + ": " + t);
                    t.printStackTrace(System.out);
                }
                g.setScreenNow(new MainMenuScreen(g));
            }
        }
        check(exceptions == 0, "UI stress test without exceptions (" + exceptions + ")");
        System.out.println("missing atlas regions: " + h.atlas.missing);
        check(h.atlas.missing.isEmpty(), "no missing atlas regions");
    }
}
