package com.pulsevector.desktop;

import com.pulsevector.core.audio.SongDef;
import com.pulsevector.core.audio.Songs;
import com.pulsevector.core.game.Channels;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.LevelIO;
import com.pulsevector.core.game.LevelObject;
import com.pulsevector.core.game.Objs;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Random;

/**
 * Builds the official levels. Each level is a hand-written list of sections (mode, length,
 * difficulty, speed, special rules). Sections are filled with beat-aligned obstacle patterns;
 * every level is then proven completable (with all three coins) by {@link Solver}. A segment
 * that the solver cannot get through is regenerated with a new seed, then made easier.
 */
public final class LevelGen {

    // ------------------------------------------------------------------ section spec
    static final class Sec {
        int mode;          // Objs mode, or -1 for a hand-built special section
        int beats;
        int diff;
        int speed = -1;    // -1 keep
        boolean mini, dual, twoP, gravFlips, mirror, reverseBit, teleport, moving, toggles;
        int bg = 0, ground = 0; // section colors (0 = keep)
        String text;
        Sec(int mode, int beats, int diff) { this.mode = mode; this.beats = beats; this.diff = diff; }
        Sec speed(int s) { speed = s; return this; }
        Sec mini() { mini = true; return this; }
        Sec dual() { dual = true; return this; }
        Sec twoP() { twoP = true; dual = true; return this; }
        Sec grav() { gravFlips = true; return this; }
        Sec mirror() { mirror = true; return this; }
        Sec moving() { moving = true; return this; }
        Sec toggles() { toggles = true; return this; }
        Sec colors(int bg, int ground) { this.bg = bg; this.ground = ground; return this; }
        Sec text(String t) { text = t; return this; }
    }

    static final class LevelSpec {
        String key, name, desc;
        int song, diff, stars, bgStyle, groundStyle, blockId, blockId2;
        int bg, groundCol, blockCol, decoCol;
        boolean platformer, twoP;
        long seed;
        ArrayList<Sec> secs = new ArrayList<Sec>();
        LevelSpec add(Sec s) { secs.add(s); return this; }
    }

    // ------------------------------------------------------------------ builder state
    static final class Seg {
        float x0, x1;
        int sec, index;
    }

    LevelSpec spec;
    Level l;
    Random r;
    float x;              // cursor (blocks)
    int speed = 1;
    float beatSec;
    int mode = Objs.CUBE;
    boolean dual, mini;
    int nextGroup = 1;
    ArrayList<Seg> segs = new ArrayList<Seg>();
    int[] segAttempts = new int[4096];
    int[] segEase = new int[4096];
    int[] coinSegs = new int[3];
    int coinShift;
    int segCounter;
    int blockId = 1, blockId2 = 2;

    float beatLen() { return Objs.SPEEDS[speed] * beatSec; }

    LevelObject o(int id, float cx, float cy) {
        LevelObject ob = new LevelObject(id, cx, cy);
        l.objects.add(ob);
        return ob;
    }

    LevelObject blk(int cx, int cy) { return o(blockId, cx + .5f, cy + .5f); }
    LevelObject blk2(int cx, int cy) { return o(blockId2, cx + .5f, cy + .5f); }

    void column(int cx, int y0, int y1) { for (int y = y0; y < y1; y++) blk(cx, y); }

    LevelObject spike(int cx, int cy) { return o(Objs.SPIKE, cx + .5f, cy + .5f); }

    LevelObject spikeDown(int cx, int cy) {
        LevelObject s = o(Objs.SPIKE, cx + .5f, cy + .5f);
        s.rot = 180;
        return s;
    }

    LevelObject portal(int id, float cx, float cy) { return o(id, cx, cy); }

    void portalWall(int id, float cx, float lo, float hi) {
        for (float y = lo + 1.5f; y < hi + 1.4f; y += 3f) portal(id, cx, Math.min(y, hi - 1.5f));
    }

    int group() { return nextGroup++; }

    // ------------------------------------------------------------------ level assembly
    Level build(LevelSpec s) {
        spec = s;
        l = new Level();
        l.key = s.key;
        l.name = s.name;
        l.author = "Pulse Vector";
        l.description = s.desc;
        l.song = s.song;
        l.difficulty = s.diff;
        l.stars = s.stars;
        l.bgStyle = s.bgStyle;
        l.groundStyle = s.groundStyle;
        l.platformer = s.platformer;
        l.twoPlayer = s.twoP;
        l.colors[Channels.BG] = s.bg;
        l.colors[Channels.GROUND] = s.groundCol;
        l.colors[Channels.BLOCK] = s.blockCol;
        l.colors[Channels.DECO] = s.decoCol;
        l.colors[Channels.LINE] = 0xffffffff;
        blockId = s.blockId;
        blockId2 = s.blockId2;
        SongDef song = Songs.get(s.song);
        beatSec = 60f / song.bpm;
        nextGroup = 1;
        segs.clear();
        segCounter = 0;
        x = 0;
        speed = 1;
        mode = Objs.CUBE;
        dual = false;
        mini = false;
        Sec first = s.secs.get(0);
        if (first.speed >= 0) speed = first.speed;
        l.startSpeed = speed;
        // intro: a calm bar on the ground
        x = beatLen() * 4;
        int coinIdx = 0;
        int totalBeats = 0;
        for (Sec sec : s.secs) totalBeats += sec.beats;
        int beatsSoFar = 0;
        for (int si = 0; si < s.secs.size(); si++) {
            Sec sec = s.secs.get(si);
            enterSection(si, sec);
            float end = x + sec.beats * beatLen();
            int segIndexInSec = 0;
            while (x < end - beatLen() * 1.5f) {
                Seg sg = new Seg();
                sg.x0 = x;
                sg.sec = si;
                sg.index = segCounter++;
                long seed = s.seed * 1000003L + sg.index * 7919L + segAttempts[sg.index] * 104729L;
                r = new Random(seed);
                int d = Math.max(0, sec.diff - segEase[sg.index]);
                boolean wantCoin = false;
                for (int c = 0; c < 3; c++) if (coinSegs[c] == sg.index) wantCoin = true;
                segment(sec, d, wantCoin, segIndexInSec);
                sg.x1 = x;
                segs.add(sg);
                segIndexInSec++;
            }
            if (x < end) x = end;
            beatsSoFar += sec.beats;
        }
        // outro
        decorStretch(x, x + beatLen() * 4);
        x += beatLen() * 3;
        exitToCube(true);
        x += beatLen() * 2;
        LevelObject endMark = o(97, x + 6.5f, 0.5f); // grass tuft marks the final stretch
        endMark.z = -1;
        // scatter background decoration
        sky();
        return l;
    }

    /** Default coin segment choice: spread at ~20%, 50%, 80% of the segments. */
    void chooseCoinSegs(int total) {
        int[] pct = {22, 51, 79};
        for (int c = 0; c < 3; c++) coinSegs[c] = Math.max(1, Math.min(total - 2, total * pct[c] / 100 + coinShift * (c + 1)));
    }

    void enterSection(int si, Sec sec) {
        if (sec.text != null) {
            LevelObject t = o(Objs.TEXT, x + 3, 5.5f);
            t.text = sec.text;
            t.scale = 0.9f;
        }
        if (sec.bg != 0) colorTrigger(x, Channels.BG, sec.bg, 1.2f);
        if (sec.ground != 0) colorTrigger(x, Channels.GROUND, sec.ground, 1.2f);
        // speed
        if (sec.speed >= 0 && sec.speed != speed && si > 0) {
            float py = Objs.SHIP == mode || bounded(mode) || dual ? 5f : 1.5f;
            if (bounded(mode) || dual) portalWall(75 + sec.speed, x + 0.5f, floorFor(mode), ceilFor(mode));
            else portal(75 + sec.speed, x + 0.5f, py);
            speed = sec.speed;
            x += 2;
        }
        int target = sec.mode;
        boolean wantDual = sec.dual;
        boolean modeChange = target != mode || wantDual != dual;
        if (modeChange) {
            if (bounded(mode) || dual) funnelExit();
            if (dual && !wantDual) {
                portalWall(66, x + 0.5f, 0, 10);
                dual = false;
                x += 3;
            }
            if (target != mode) {
                // land on the ground before the portal (bounded modes are entered from the ground)
                float py = 1.5f;
                if (bounded(mode)) py = 2.5f;
                portalWall(50 + target, x + 0.5f, 0, bounded(mode) ? 10 : 3);
                mode = target;
                x += 2;
            }
            if (wantDual && !dual) {
                portalWall(65, x + 0.5f, 0, bounded(mode) ? ceilFor(mode) : 3);
                dual = true;
                x += 3;
            }
        }
        if (sec.mini != mini) {
            float lo = bounded(mode) || dual ? floorFor(mode) : 0, hi = bounded(mode) || dual ? ceilFor(mode) : 3;
            portalWall(sec.mini ? 63 : 64, x + 0.5f, lo, hi);
            mini = sec.mini;
            x += 2;
        }
        if (sec.mirror) {
            portalWall(67, x + .5f, 0, bounded(mode) || dual ? ceilFor(mode) : 3);
            x += 2;
        }
        // gentle lead-in so a new mode is never entered straight into an obstacle
        x += beatLen();
    }

    void exitToCube(boolean end) {
        if (bounded(mode) || dual) funnelExit();
        if (dual) {
            portalWall(66, x + 0.5f, 0, 10);
            dual = false;
            x += 3;
        }
        if (mode != Objs.CUBE) {
            portalWall(50, x + 0.5f, 0, bounded(mode) ? 10 : 3);
            mode = Objs.CUBE;
            x += 3;
        }
        if (mini) {
            portalWall(64, x + 0.5f, 0, 3);
            mini = false;
            x += 2;
        }
    }

    /** Ends a bounded section: closes the corridor down to a low gap so the next portal can be hit. */
    void funnelExit() {
        int cx = (int) x + 1;
        if (bounded(mode) && !dual) {
            float ceil = ceilFor(mode);
            for (int i = 0; i < 3; i++) column(cx + i, 5, (int) ceil);
            x = cx + 3;
        } else x = cx + 1;
    }

    static boolean bounded(int m) { return m == Objs.SHIP || m == Objs.UFO || m == Objs.WAVE || m == Objs.SWING || m == Objs.BALL || m == Objs.SPIDER; }
    float floorFor(int m) { return 0; }
    float ceilFor(int m) { return dual ? 10 : ((m == Objs.BALL || m == Objs.SPIDER) ? 8 : (bounded(m) ? 10 : 3)); }

    // ------------------------------------------------------------------ triggers
    void colorTrigger(float tx, int ch, int color, float dur) {
        LevelObject t = o(Objs.TRIGGER_BASE + Objs.T_COLOR, tx, 7.5f);
        t.tch = ch;
        t.color = color;
        t.dur = dur;
    }

    void pulse(float tx, int ch, int color) {
        LevelObject t = o(Objs.TRIGGER_BASE + Objs.T_PULSE, tx, 8.5f);
        t.tch = ch;
        t.color = color;
        t.fadeIn = 0.03f;
        t.hold = 0.05f;
        t.fadeOut = 0.35f;
    }

    // ------------------------------------------------------------------ segments
    void segment(Sec sec, int d, boolean coin, int idx) {
        if (sec.twoP) { twoPlayerSeg(d, coin); return; }
        if (dual) { dualSeg(d, coin); return; }
        switch (mode) {
            case Objs.CUBE: cubeSeg(d, coin, sec); break;
            case Objs.ROBOT: robotSeg(d, coin, sec); break;
            case Objs.SHIP: corridorSeg(d, coin, sec, 4.6f, 0.55f); break;
            case Objs.SWING: corridorSeg(d, coin, sec, 4.4f, 0.5f); break;
            case Objs.UFO: corridorSeg(d, coin, sec, 4.8f, 0.45f); break;
            case Objs.WAVE: waveSeg(d, coin, sec); break;
            case Objs.BALL: ballSeg(d, coin, sec, false); break;
            case Objs.SPIDER: ballSeg(d, coin, sec, true); break;
            default: x += beatLen(); break;
        }
        if (r.nextInt(4) == 0) pulse(x, Channels.GLOW, 0xffffffff);
    }

    /** Advances the cursor so the next segment starts on a beat boundary at least len cells later. */
    void advance(float len) {
        float bl = beatLen();
        float beats = (float) Math.ceil(len / bl - 0.05f);
        x += Math.max(1, beats) * bl;
    }

    void coinAt(float cx, float cy) {
        o(Objs.COIN, cx, cy);
    }

    // ---- cube ----
    void cubeSeg(int d, boolean coin, Sec sec) {
        int X = (int) Math.ceil(x);
        float sm = mini ? 0.8f : 1f;
        int pick = r.nextInt(d <= 0 ? 4 : (d == 1 ? 7 : 10));
        if (coin) pick = 7 + r.nextInt(2) * 0; // coin patterns: high reward platform
        switch (pick) {
            case 0: case 1: { // spikes
                int n = 1 + r.nextInt(Math.min(3, 1 + Math.max(1, d)));
                if (d <= 0) n = Math.min(n, 2);
                for (int i = 0; i < n; i++) spike(X + 2 + i, 0);
                deco(X + 2, n);
                advance(n + 5);
                break;
            }
            case 2: { // block hop
                int w = 1 + r.nextInt(3);
                int h = d >= 2 && r.nextBoolean() ? 2 : 1;
                for (int i = 0; i < w; i++) column(X + 2 + i, 0, h);
                if (d >= 1 && w >= 2 && r.nextBoolean()) spike(X + 2 + w + 2, 0);
                advance(w + (h == 2 ? 7 : 6));
                break;
            }
            case 3: { // stairs
                int steps = d >= 2 ? 3 : 2;
                if (mini) steps = 2;
                int cx = X + 2;
                for (int s = 1; s <= steps; s++) {
                    int w = 3 + r.nextInt(2);
                    for (int i = 0; i < w; i++) column(cx + i, 0, s);
                    cx += w;
                }
                if (d >= 2) for (int i = 0; i < 2; i++) spike(cx + 1 + i, 0);
                advance(cx - X + 4);
                break;
            }
            case 4: { // floating platforms over spikes
                int n = 2 + r.nextInt(2);
                int cx = X + 2;
                int start = cx;
                for (int k = 0; k < n; k++) {
                    int w = 3;
                    int hy = k == 0 ? 0 : 1;
                    if (hy == 0) for (int i = 0; i < w; i++) blk(cx + i, 0);
                    else for (int i = 0; i < w; i++) o(10, cx + i + .5f, 1.5f);
                    cx += w;
                    int gap = 2 + (d >= 3 ? 1 : 0);
                    for (int i = 0; i < gap; i++) spike(cx + i, 0);
                    // spikes under the platform too
                    if (hy == 1) for (int i = 0; i < w; i++) o(21, cx - w + i + .5f, .5f);
                    cx += gap;
                }
                advance(cx - X + 3);
                break;
            }
            case 5: { // jump orb over a spike pit
                int w = 5 + Math.min(2, d);
                for (int i = 0; i < w; i++) spike(X + 3 + i, 0);
                o(Objs.ORB_BASE + Objs.O_JUMP, X + 4.5f + (w - 5) * 0.5f, 2.7f);
                advance(w + 7);
                break;
            }
            case 6: { // pink pad: small boost over a wide spike set
                o(Objs.PAD_BASE + Objs.PAD_LIGHT, X + 2.5f, .5f);
                for (int i = 0; i < 4; i++) spike(X + 4 + i, 0);
                advance(11);
                break;
            }
            case 7: case 8: { // yellow pad to a high platform (coin on top when asked)
                o(Objs.PAD_BASE + Objs.PAD_JUMP, X + 2.5f, .5f);
                int pw = 7;
                for (int i = 0; i < pw; i++) blk(X + 6 + i, 2);
                for (int i = 0; i < pw + 2; i++) o(22, X + 4 + i + .5f, .5f);
                if (d >= 3) spike(X + 9, 3);
                if (coin) coinAt(X + 11.5f, 4.6f);
                beam(X + 6, 2);
                beam(X + 12, 2);
                advance(pw + 11);
                break;
            }
            default: { // spike on top of a block
                int w = 3;
                for (int i = 0; i < w; i++) blk(X + 2 + i, 0);
                spike(X + 3 + (d >= 4 ? 1 : 0), 1);
                spike(X + 2 + w + 1, 0);
                advance(w + 7);
                break;
            }
        }
    }

    void robotSeg(int d, boolean coin, Sec sec) {
        int X = (int) Math.ceil(x);
        int pick = coin ? 3 : r.nextInt(4);
        switch (pick) {
            case 0: { // long spike field (needs a boosted jump)
                int n = 2 + r.nextInt(Math.min(3, 1 + d));
                for (int i = 0; i < n; i++) spike(X + 2 + i, 0);
                advance(n + 6);
                break;
            }
            case 1: { // tall pillar
                int h = 2 + (d >= 3 ? 1 : 0);
                column(X + 3, 0, h);
                column(X + 4, 0, h);
                advance(9);
                break;
            }
            case 2: { // steps with gaps
                column(X + 2, 0, 1);
                column(X + 3, 0, 1);
                for (int i = 0; i < 3; i++) spike(X + 4 + i, 0);
                column(X + 7, 0, 2);
                column(X + 8, 0, 2);
                advance(12);
                break;
            }
            default: { // coin above a spike pair, reachable with a full boost
                spike(X + 3, 0);
                spike(X + 4, 0);
                if (coin) coinAt(X + 4f, 3.4f);
                advance(9);
                break;
            }
        }
    }

    // ---- corridor modes (ship / swing / ufo) ----
    float corridorGap = 5f;  // last gap center

    void corridorSeg(int d, boolean coin, Sec sec, float baseGap, float slope) {
        float ceil = 10;
        float gap = Math.max(2.6f, baseGap - d * 0.35f) * (mini ? 0.85f : 1f);
        int X = (int) Math.ceil(x);
        float space = beatLen();
        float maxShift = Math.max(1, space * slope);
        float c = corridorGap + (r.nextFloat() * 2 - 1) * maxShift;
        c = Math.max(gap / 2 + 1, Math.min(ceil - gap / 2 - 1, c));
        if (sec.gravFlips && r.nextInt(5) == 0) {
            portalWall(r.nextBoolean() ? 61 : 60, X + .5f, 0, 10);
            X += 2;
        }
        int lo = (int) Math.floor(c - gap / 2), hi = (int) Math.ceil(c + gap / 2);
        int w = r.nextInt(3) == 0 ? 2 : 1;
        boolean tips = d >= 2;
        if (tips) { lo = Math.max(1, lo); }
        for (int i = 0; i < w; i++) {
            column(X + 2 + i, 0, lo);
            column(X + 2 + i, hi, (int) ceil);
            if (tips && lo >= 1) {
                LevelObject s = spike(X + 2 + i, lo);
                s.id = 21;
            }
            if (tips && hi <= 9) {
                LevelObject s = spikeDown(X + 2 + i, hi - 1);
                s.id = 21;
            }
        }
        if (sec.moving && r.nextInt(3) == 0) {
            // a saw drifting in the middle of the next stretch
            int g = group();
            LevelObject saw = o(24, X + 2 + w + space / 2, c);
            saw.groups = new int[]{g};
            LevelObject t = o(Objs.TRIGGER_BASE + Objs.T_MOVE, X - 4, 8.5f);
            t.tg = g;
            t.dy = (c > 5 ? -1 : 1) * 1.5f;
            t.dur = beatSec * 2;
            t.ease = 1;
        }
        if (coin) coinAt(X + 2 + w + space * 0.5f, c > 5 ? c - gap / 2 + 0.2f : c + gap / 2 - 0.2f);
        corridorGap = (lo + hi) / 2f;
        advance(w + space);
    }

    void waveSeg(int d, boolean coin, Sec sec) {
        float gap = Math.max(2.4f, 4.2f - d * 0.35f) * (mini ? 0.8f : 1f);
        int X = (int) Math.ceil(x);
        float space = beatLen();
        float maxShift = space * 0.75f;
        float c = corridorGap + (r.nextFloat() * 2 - 1) * maxShift;
        c = Math.max(gap / 2 + 1, Math.min(9 - gap / 2, c));
        int lo = (int) Math.floor(c - gap / 2), hi = (int) Math.ceil(c + gap / 2);
        // slanted walls look like a wave track: slopes on the corners
        column(X + 2, 0, lo);
        column(X + 2, hi, 10);
        if (lo > 0 && d >= 1) {
            LevelObject s = o(11, X + 1.5f, lo - 0.5f);
            column(X + 1, 0, lo - 1);
        }
        if (hi < 10 && d >= 1) {
            LevelObject s = o(11, X + 3.5f, hi + 0.5f);
            s.flipY = true;
            s.flipX = true;
            column(X + 3, hi + 1, 10);
        }
        if (coin) coinAt(X + 2.5f + space * 0.5f, c);
        corridorGap = (lo + hi) / 2f;
        advance(3 + space);
    }

    // ---- ball / spider: alternate floor and ceiling hazards ----
    boolean ballSide; // false: hazard on floor next

    void ballSeg(int d, boolean coin, Sec sec, boolean spider) {
        int X = (int) Math.ceil(x);
        int ceil = 8;
        int n = 1 + r.nextInt(Math.min(3, 1 + d));
        boolean floor = !ballSide;
        for (int i = 0; i < n; i++) {
            if (floor) spike(X + 2 + i, 0);
            else spikeDown(X + 2 + i, ceil - 1);
        }
        if (d >= 2 && r.nextInt(3) == 0) {
            // block in the middle the player must pass on the correct side
            int mid = 4;
            blk(X + 2 + n + 1, floor ? ceil - 1 : 0);
        }
        if (coin) coinAt(X + 2.5f, floor ? ceil - 0.6f : 0.6f);
        ballSide = !ballSide;
        float need = spider ? n + 4 : n + 6;
        advance(Math.max(need, beatLen() * (spider ? 1 : 2)));
    }

    // ---- dual (single player, mirrored) ----
    void dualSeg(int d, boolean coin) {
        int X = (int) Math.ceil(x);
        if (mode == Objs.CUBE || mode == Objs.ROBOT) {
            int n = 1 + r.nextInt(Math.min(3, 1 + d));
            for (int i = 0; i < n; i++) {
                spike(X + 2 + i, 0);
                spikeDown(X + 2 + i, 9);
            }
            if (coin) coinAt(X + 3f, 2.6f);
            advance(n + 5);
        } else if (mode == Objs.SHIP || mode == Objs.UFO || mode == Objs.SWING) {
            float gap = Math.max(2.6f, 3.6f - d * 0.2f);
            float space = beatLen();
            float c = corridorGap + (r.nextFloat() * 2 - 1) * Math.max(1, space * 0.4f);
            c = Math.max(gap / 2 + 0.6f, Math.min(5 - gap / 2 - 0.4f, c));
            int lo = (int) Math.floor(c - gap / 2), hi = (int) Math.ceil(c + gap / 2);
            column(X + 2, 0, lo);
            column(X + 2, hi, 10 - hi);
            column(X + 2, 10 - lo, 10);
            if (coin) coinAt(X + 2.5f + space / 2, c);
            corridorGap = (lo + hi) / 2f;
            advance(1 + space);
        } else {
            // ball/spider/wave dual: mirrored hazards
            int n = 1 + r.nextInt(2);
            for (int i = 0; i < n; i++) {
                if (ballSide) { spike(X + 2 + i, 0); spikeDown(X + 2 + i, 9); }
                else { spike(X + 2 + i, 4); spikeDown(X + 2 + i, 5); }
            }
            ballSide = !ballSide;
            advance(n + 7);
        }
    }

    // ---- two-player: independent lanes ----
    void twoPlayerSeg(int d, boolean coin) {
        int X = (int) Math.ceil(x);
        if (mode == Objs.CUBE) {
            int n1 = 1 + r.nextInt(Math.min(3, 1 + d)), n2 = 1 + r.nextInt(Math.min(3, 1 + d));
            int off = r.nextInt(4);
            for (int i = 0; i < n1; i++) spike(X + 2 + i, 0);
            for (int i = 0; i < n2; i++) spikeDown(X + 2 + off + i, 9);
            if (coin) coinAt(X + 2.5f, 2.5f);
            advance(Math.max(n1, off + n2) + 6);
        } else {
            // ship lanes: lower lane 0..5 for player 1, upper 5..10 for player 2
            float space = beatLen();
            float gap = 2.8f;
            float c1 = 1.2f + gap / 2 + r.nextFloat() * (2.6f - gap / 2);
            float c2 = 10 - (1.2f + gap / 2 + r.nextFloat() * (2.6f - gap / 2));
            int lo1 = (int) Math.floor(c1 - gap / 2), hi1 = (int) Math.ceil(c1 + gap / 2);
            int lo2 = (int) Math.floor(c2 - gap / 2), hi2 = (int) Math.ceil(c2 + gap / 2);
            column(X + 2, 0, lo1);
            column(X + 2, hi1, lo2);
            column(X + 2, hi2, 10);
            if (coin) coinAt(X + 2.5f + space / 2, c2);
            advance(1 + space * 1.5f);
        }
    }

    // ------------------------------------------------------------------ decoration
    void deco(int cx, int n) {
        if (r.nextInt(3) == 0) {
            LevelObject g = o(85, cx + n / 2f, 0.6f);
            g.scale = 1.5f;
        }
    }

    void beam(int cx, int top) {
        LevelObject b = o(96, cx + .5f, top - 1.5f);
        b.flipY = true;
        b.z = -3;
    }

    void decorStretch(float a, float b) {
        for (float xx = a; xx < b; xx += 4) {
            LevelObject g = o(97, xx, 0.5f);
            g.z = -1;
        }
    }

    void sky() {
        Random rr = new Random(spec.seed ^ 0x5eed);
        float end = l.endX();
        int[] ids = {99, 91, 92, 88, 98, 89};
        int g = group();
        int rot = group();
        for (float xx = 8; xx < end; xx += 9 + rr.nextInt(10)) {
            int id = ids[rr.nextInt(ids.length)];
            LevelObject o = o(id, xx, 13 + rr.nextFloat() * 4);
            o.scale = 0.6f + rr.nextFloat() * 0.9f;
            o.z = -5;
            o.groups = new int[]{g};
        }
        // slow fade-in of the sky decoration and a gentle bob, driven by triggers
        LevelObject a0 = o(Objs.TRIGGER_BASE + Objs.T_ALPHA, -1, 9);
        a0.tg = g;
        a0.opacity = 0.0f;
        a0.dur = 0;
        LevelObject a1 = o(Objs.TRIGGER_BASE + Objs.T_ALPHA, 6, 9);
        a1.tg = g;
        a1.opacity = 0.7f;
        a1.dur = 3f;
        for (float xx = 20; xx < end; xx += 40) {
            LevelObject m = o(Objs.TRIGGER_BASE + Objs.T_MOVE, xx, 9.5f);
            m.tg = g;
            m.dy = ((int) (xx / 40) % 2 == 0) ? -1.5f : 1.5f;
            m.dur = 3.5f;
            m.ease = 1;
        }
    }

    // ------------------------------------------------------------------ level list
    static int hex(String s) { return (int) Long.parseLong("ff" + s, 16); }

    static ArrayList<LevelSpec> specs() {
        ArrayList<LevelSpec> out = new ArrayList<LevelSpec>();
        LevelSpec s;

        s = spec("b1", "First Light", "Your first run. Tap to jump, hold to fly.", 1, 1, 1, 0, 0, 1, 7,
                "2a1450", "40207a", "3affc8", "b090ff", 11);
        s.add(new Sec(Objs.CUBE, 32, 0).text("Tap to jump"));
        s.add(new Sec(Objs.CUBE, 24, 1).colors(hex("2a1a6e"), hex("3a1ca8")));
        s.add(new Sec(Objs.SHIP, 24, 0).text("Hold to fly").colors(hex("4a1a5e"), hex("6a1c88")));
        s.add(new Sec(Objs.CUBE, 32, 1).colors(hex("2a1450"), hex("40207a")));
        out.add(s);

        s = spec("b2", "Neon Steps", "Pads, orbs and a taste of speed.", 2, 1, 2, 1, 1, 2, 4,
                "0a2a2a", "0f4a44", "ffd23a", "9affe0", 22);
        s.add(new Sec(Objs.CUBE, 32, 1));
        s.add(new Sec(Objs.SHIP, 24, 1).colors(hex("1d1550"), hex("2b1f7a")));
        s.add(new Sec(Objs.CUBE, 24, 2).speed(2).colors(hex("0a2a2a"), hex("0f4a44")));
        s.add(new Sec(Objs.SHIP, 24, 1));
        s.add(new Sec(Objs.CUBE, 24, 2));
        out.add(s);

        s = spec("b3", "Gravity Bloom", "Balls, saucers and flipping gravity.", 3, 2, 3, 2, 2, 5, 3,
                "3a1450", "5a1a6e", "ff5ad7", "ffa0e8", 33);
        s.add(new Sec(Objs.CUBE, 24, 2));
        s.add(new Sec(Objs.BALL, 32, 1).text("Tap to flip").colors(hex("4a1840"), hex("7a1f5a")));
        s.add(new Sec(Objs.UFO, 24, 1).colors(hex("2a1a5e"), hex("3a2a8a")));
        s.add(new Sec(Objs.CUBE, 24, 2));
        s.add(new Sec(Objs.BALL, 24, 2));
        s.add(new Sec(Objs.SHIP, 16, 2).grav());
        out.add(s);

        s = spec("b4", "Ion Drift", "Ride the wave. Mind the slopes.", 4, 3, 4, 4, 0, 4, 2,
                "071e2e", "0a3550", "3ae8ff", "60c8ff", 44);
        s.add(new Sec(Objs.CUBE, 24, 2));
        s.add(new Sec(Objs.WAVE, 24, 1).text("Hold to rise").colors(hex("0a1a3a"), hex("10305a")));
        s.add(new Sec(Objs.CUBE, 16, 3).speed(2));
        s.add(new Sec(Objs.WAVE, 24, 2).mini().colors(hex("1a0a3a"), hex("2a105a")));
        s.add(new Sec(Objs.SHIP, 24, 2).moving());
        s.add(new Sec(Objs.CUBE, 24, 3));
        out.add(s);

        s = spec("b5", "Chrome Stride", "Robots stride, spiders snap.", 5, 3, 5, 5, 1, 3, 6,
                "2e1a0a", "4a2a10", "ffa23a", "ffd08a", 55);
        s.add(new Sec(Objs.ROBOT, 32, 2).text("Hold for a higher jump"));
        s.add(new Sec(Objs.SPIDER, 32, 2).text("Tap to teleport").colors(hex("2a0a2e"), hex("4a1050")));
        s.add(new Sec(Objs.CUBE, 24, 3).colors(hex("2e1a0a"), hex("4a2a10")));
        s.add(new Sec(Objs.UFO, 24, 2));
        s.add(new Sec(Objs.ROBOT, 24, 3));
        out.add(s);

        s = spec("b6", "Twin Circuit", "Two icons, one touch.", 6, 4, 6, 1, 2, 8, 4,
                "0a2e1a", "0f4a2a", "3aff7a", "a0ffc0", 66);
        s.add(new Sec(Objs.CUBE, 24, 3));
        s.add(new Sec(Objs.CUBE, 24, 2).dual().text("Dual: both move together").colors(hex("0a1a2e"), hex("0f2a4a")));
        s.add(new Sec(Objs.SHIP, 24, 2).dual());
        s.add(new Sec(Objs.BALL, 24, 3).colors(hex("0a2e1a"), hex("0f4a2a")));
        s.add(new Sec(Objs.SHIP, 24, 3).speed(2));
        s.add(new Sec(Objs.CUBE, 24, 3));
        out.add(s);

        s = spec("b7", "Mirror Shift", "The world turns around. Swing through it.", 7, 4, 7, 3, 3, 6, 1,
                "2e0a1a", "4a0f2a", "ff5a7a", "ffa0b0", 77);
        s.add(new Sec(Objs.CUBE, 24, 3));
        s.add(new Sec(Objs.SWING, 32, 2).text("Hold to swing gravity").colors(hex("1a0a2e"), hex("2a0f4a")));
        s.add(new Sec(Objs.CUBE, 24, 3).mirror());
        s.add(new Sec(Objs.WAVE, 24, 3).colors(hex("2e0a1a"), hex("4a0f2a")));
        s.add(new Sec(Objs.SWING, 24, 3).speed(2));
        s.add(new Sec(Objs.CUBE, 16, 3));
        out.add(s);

        s = spec("b8", "Overclock", "Every mode. Every speed. No mercy.", 8, 5, 10, 2, 1, 4, 8,
                "1a0505", "3a0a0a", "ff3b3b", "ff9a9a", 88);
        s.add(new Sec(Objs.CUBE, 24, 4).speed(2));
        s.add(new Sec(Objs.SHIP, 24, 3).grav().colors(hex("2a0a1a"), hex("4a102a")));
        s.add(new Sec(Objs.WAVE, 24, 3).speed(3));
        s.add(new Sec(Objs.BALL, 16, 3).speed(2));
        s.add(new Sec(Objs.UFO, 16, 3).colors(hex("1a0505"), hex("3a0a0a")));
        s.add(new Sec(Objs.ROBOT, 16, 3));
        s.add(new Sec(Objs.SPIDER, 16, 3).speed(3));
        s.add(new Sec(Objs.SWING, 16, 3).speed(2));
        s.add(new Sec(Objs.CUBE, 24, 4));
        out.add(s);

        s = spec("b10", "Static Bloom", "A long, bright storm through every mode.", 10, 6, 12, 4, 2, 6, 5,
                "05051a", "0a0a3a", "b07bff", "d0b0ff", 1010);
        s.add(new Sec(Objs.CUBE, 24, 4).speed(2));
        s.add(new Sec(Objs.WAVE, 24, 4).mini());
        s.add(new Sec(Objs.SHIP, 24, 4).grav().moving().colors(hex("1a0530"), hex("2a0a50")));
        s.add(new Sec(Objs.SPIDER, 24, 4).speed(3));
        s.add(new Sec(Objs.CUBE, 16, 4).dual());
        s.add(new Sec(Objs.SWING, 24, 4).speed(2).colors(hex("05051a"), hex("0a0a3a")));
        s.add(new Sec(Objs.UFO, 16, 4));
        s.add(new Sec(Objs.CUBE, 24, 5).speed(3));
        out.add(s);

        s = spec("b11", "Duet Circuit", "Two players: left half of the screen controls the top icon.", 11, 3, 4, 1, 0, 1, 7,
                "102040", "183060", "ffd23a", "fff0a0", 1111);
        s.twoP = true;
        s.add(new Sec(Objs.CUBE, 32, 2).twoP().text("2 players: split the screen"));
        s.add(new Sec(Objs.SHIP, 24, 1).twoP().colors(hex("201040"), hex("301860")));
        s.add(new Sec(Objs.CUBE, 32, 2).twoP().colors(hex("102040"), hex("183060")));
        out.add(s);
        return out;
    }

    static LevelSpec spec(String key, String name, String desc, int song, int diff, int stars, int bg, int ground,
                          int block, int block2, String bgc, String gc, String bc, String dc, long seed) {
        LevelSpec s = new LevelSpec();
        s.key = key; s.name = name; s.desc = desc; s.song = song; s.diff = diff; s.stars = stars;
        s.bgStyle = bg; s.groundStyle = ground; s.blockId = block; s.blockId2 = block2;
        s.bg = hex(bgc); s.groundCol = hex(gc); s.blockCol = hex(bc); s.decoCol = hex(dc);
        s.seed = seed;
        return s;
    }

    // ------------------------------------------------------------------ main: build + verify
    public static void main(String[] args) throws Exception {
        String outDir = args.length > 0 ? args[0] : "app/src/main/assets/levels";
        String only = args.length > 1 ? args[1] : null;
        new File(outDir).mkdirs();
        ArrayList<LevelSpec> all = specs();
        ArrayList<String> index = new ArrayList<String>();
        for (LevelSpec s : all) {
            String file = s.key + ".pvl";
            if (only != null && !only.equals(s.key)) {
                index.add(file);
                continue;
            }
            Level lv = generate(s);
            FileWriter w = new FileWriter(new File(outDir, file));
            w.write(LevelIO.write(lv));
            w.close();
            index.add(file);
        }
        // platformer level is hand built
        if (only == null || only.equals("b9")) {
            Level p = PlatformerLevel.build();
            Solver sv = new Solver();
            sv.stepTicks = 12;
            sv.cap = 400;
            Solver.Result res = sv.solve(p);
            System.out.println("b9 " + p.name + ": " + res + " replay=" + (res.ok && Solver.replay(p, res)));
            FileWriter w = new FileWriter(new File(outDir, "b9.pvl"));
            w.write(LevelIO.write(p));
            w.close();
        }
        // order: by star difficulty, platformer after the normal levels
        String[] order = {"b1.pvl", "b2.pvl", "b3.pvl", "b9.pvl", "b4.pvl", "b5.pvl", "b11.pvl", "b6.pvl", "b7.pvl", "b8.pvl", "b10.pvl"};
        StringBuilder ib = new StringBuilder();
        for (String f : order) ib.append(f).append('\n');
        FileWriter w = new FileWriter(new File(outDir, "index.txt"));
        w.write(ib.toString());
        w.close();
    }

    static Level generate(LevelSpec s) {
        LevelGen g = new LevelGen();
        // first pass to count segments for coin placement
        g.coinSegs = new int[]{-1, -1, -1};
        g.build(s);
        g.chooseCoinSegs(g.segs.size());
        long t0 = System.currentTimeMillis();
        for (int iter = 0; iter < 400; iter++) {
            Level lv = g.build(s);
            Solver sv = new Solver();
            // Coarser decision grids for easier levels: the level must be beatable with inputs
            // quantized to 100 ms (Easy) down to ~42 ms (Extreme), which keeps timing windows human.
            int[] steps = {24, 24, 20, 16, 14, 12, 10};
            sv.stepTicks = steps[Math.max(0, Math.min(6, s.diff))];
            Solver.Result res = sv.solve(lv);
            if (res.ok && Integer.bitCount(res.coins) >= 3 && Solver.replay(lv, res)) {
                System.out.println(s.key + " " + s.name + ": " + res + " objects=" + lv.objects.size() + " endX=" + lv.endX()
                        + " iters=" + iter + " (" + (System.currentTimeMillis() - t0) / 1000 + "s)");
                return lv;
            }
            if (res.ok && Integer.bitCount(res.coins) < 3) {
                // move the coins that were not collectable
                for (int c = 0; c < 3; c++) {
                    g.segAttempts[g.coinSegs[c]]++;
                }
                if (iter % 3 == 2) {
                    g.coinShift++;
                    g.chooseCoinSegs(g.segs.size());
                }
                continue;
            }
            if (res.ok) {
                System.out.println("  replay mismatch on " + s.key + " (nondeterminism)");
                continue;
            }
            // find the failing segment
            int fail = -1;
            for (Seg sg : g.segs) if (res.maxX >= sg.x0 - 2 && res.maxX < sg.x1 + 2) fail = sg.index;
            if (fail < 0) {
                // transition / outro: ease the last segment before the failure
                for (Seg sg : g.segs) if (sg.x1 <= res.maxX + 4) fail = sg.index;
            }
            if (fail < 0) fail = 0;
            g.segAttempts[fail]++;
            if (fail > 0 && g.segAttempts[fail] % 2 == 0) g.segAttempts[fail - 1]++;
            if (g.segAttempts[fail] > 4) g.segEase[fail] = Math.min(6, g.segEase[fail] + 1);
            if (iter % 10 == 9) System.out.println("  " + s.key + " iter " + iter + " fail@" + res.maxX + " seg " + fail);
        }
        throw new RuntimeException("could not make " + s.key + " completable");
    }
}
