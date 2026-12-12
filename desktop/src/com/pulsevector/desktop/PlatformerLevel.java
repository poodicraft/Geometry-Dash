package com.pulsevector.desktop;

import com.pulsevector.core.game.Channels;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.LevelObject;
import com.pulsevector.core.game.Objs;

/** "Skyline Ascent": the hand-built platformer level (free movement, checkpoints, end gate). */
public final class PlatformerLevel {
    static Level l;

    static LevelObject o(int id, float x, float y) {
        LevelObject ob = new LevelObject(id, x, y);
        l.objects.add(ob);
        return ob;
    }

    static void blk(int x, int y) { o(3, x + .5f, y + .5f); }

    static void row(int x0, int x1, int y) { for (int x = x0; x < x1; x++) blk(x, y); }

    static void col(int x, int y0, int y1) { for (int y = y0; y < y1; y++) blk(x, y); }

    static void spikes(int x0, int x1, int y) { for (int x = x0; x < x1; x++) o(20, x + .5f, y + .5f); }

    static void thorns(int x0, int x1, int y) { for (int x = x0; x < x1; x++) o(22, x + .5f, y + .5f); }

    static LevelObject trig(int sub, float x, float y) { return o(Objs.TRIGGER_BASE + sub, x, y); }

    /** Builds a platform of width w at (x,y) that moves back and forth by (dx,dy) forever. */
    static void movingPlatform(int x, int y, int w, float dx, float dy, float dur, int gPlat, int gA, int gB, float startX) {
        for (int i = 0; i < w; i++) {
            LevelObject b = o(10, x + i + .5f, y + .5f);
            b.groups = new int[]{gPlat};
        }
        // group A: move forward, then spawn B after dur; group B: move back, spawn A after dur
        LevelObject ma = trig(Objs.T_MOVE, startX, 12);
        ma.tg = gPlat; ma.dx = dx; ma.dy = dy; ma.dur = dur; ma.ease = 1; ma.spawn = true; ma.groups = new int[]{gA};
        LevelObject sa = trig(Objs.T_SPAWN, startX, 13);
        sa.tg = gB; sa.delay = dur; sa.spawn = true; sa.groups = new int[]{gA};
        LevelObject mb = trig(Objs.T_MOVE, startX, 14);
        mb.tg = gPlat; mb.dx = -dx; mb.dy = -dy; mb.dur = dur; mb.ease = 1; mb.spawn = true; mb.groups = new int[]{gB};
        LevelObject sb = trig(Objs.T_SPAWN, startX, 15);
        sb.tg = gA; sb.delay = dur; sb.spawn = true; sb.groups = new int[]{gB};
        // kick off from the start of the level
        LevelObject k = trig(Objs.T_SPAWN, -2, 12);
        k.tg = gA;
    }

    public static Level build() {
        l = new Level();
        l.key = "b9";
        l.name = "Skyline Ascent";
        l.author = "Pulse Vector";
        l.description = "Platformer: move freely, climb the towers, reach the gate.";
        l.song = 9;
        l.platformer = true;
        l.difficulty = 2;
        l.stars = 3;
        l.bgStyle = 4;
        l.groundStyle = 1;
        l.colors[Channels.BG] = 0xff102a4a;
        l.colors[Channels.GROUND] = 0xff1a4a6a;
        l.colors[Channels.BLOCK] = 0xffffc83a;
        l.colors[Channels.DECO] = 0xffffe0a0;

        LevelObject t = o(Objs.TEXT, 4, 5);
        t.text = "Arrows to move - tap to jump";
        t.scale = 0.8f;

        // 1: small spike pit
        spikes(12, 15, 0);
        // 2: staircase of floating platforms with a coin on top
        row(19, 22, 1);
        row(24, 27, 2);
        row(29, 32, 3);
        row(34, 37, 4);
        o(Objs.COIN, 35.5f, 6.4f);
        thorns(19, 40, 0);
        o(Objs.CHECKPOINT, 42.5f, 1.5f);
        // 3: moving platform over a thorn field
        thorns(46, 62, 0);
        row(43, 46, 0);
        movingPlatform(47, 1, 3, 9f, 0f, 1.6f, 1, 2, 3, 0);
        row(62, 66, 0);
        o(Objs.CHECKPOINT, 64.5f, 1.5f);
        // 4: pad up to a ledge with a saw, coin under the ledge lip
        o(Objs.PAD_BASE + Objs.PAD_JUMP, 69.5f, .5f);
        row(71, 80, 3);
        LevelObject saw = o(24, 76.5f, 5.0f);
        saw.groups = new int[]{4};
        LevelObject rot = trig(Objs.T_ROTATE, -1, 16);
        rot.tg = 4; rot.cg = 4; rot.deg = 3600; rot.dur = 120;
        o(Objs.COIN, 79.5f, 5.0f);
        spikes(81, 84, 0);
        // 5: vertical moving lift and an orb climb
        movingPlatform(86, 1, 2, 0f, 5f, 1.8f, 6, 7, 8, 0);
        row(90, 94, 6);
        o(Objs.ORB_BASE + Objs.O_JUMP, 96.5f, 7.5f);
        row(99, 103, 8);
        o(Objs.COIN, 101.5f, 10f);
        thorns(88, 112, 0);
        o(Objs.CHECKPOINT, 101.5f, 9.5f);
        // 6: drop down a staircase to the gate
        row(106, 109, 5);
        row(111, 114, 3);
        row(112, 125, 0);
        spikes(117, 119, 1);
        row(116, 120, 0);
        o(Objs.ENDGATE, 124f, 2f);
        // decoration: beams under platforms and a pulsing glow
        int[] beams = {20, 25, 30, 35, 72, 78, 91, 100};
        for (int b : beams) {
            LevelObject d = o(96, b + .5f, -1f);
            d.z = -3;
        }
        for (int x = 6; x < 124; x += 11) {
            LevelObject g = o(85, x, 9 + (x % 3));
            g.scale = 2f;
            g.z = -4;
        }
        LevelObject p = trig(Objs.T_PULSE, 42, 12);
        p.tch = Channels.BG; p.color = 0xff2a5a8a; p.fadeIn = 0.1f; p.hold = 0.2f; p.fadeOut = 1f;
        LevelObject c = trig(Objs.T_COLOR, 66, 12);
        c.tch = Channels.BG; c.color = 0xff2a1a4a; c.dur = 2f;
        LevelObject c2 = trig(Objs.T_COLOR, 104, 12);
        c2.tch = Channels.BG; c2.color = 0xff4a2a1a; c2.dur = 2f;
        return l;
    }
}
