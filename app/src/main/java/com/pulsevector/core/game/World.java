package com.pulsevector.core.game;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Runtime simulation of a level. Deterministic fixed-step (240 Hz) physics, triggers,
 * interactions and checkpoint snapshots.
 */
public final class World {
    public static final float DT = 1f / 240f;
    public static final int MAX_GROUP = 1000;
    private static final float COLW = 4f;

    public interface Listener {
        void onJump(Player p);
        void onDeath(Player p);
        void onOrb(Player p, float x, float y, int color);
        void onPad(Player p, float x, float y, int color);
        void onPortal(Player p, float x, float y, int color, int sub);
        void onCoin(int coin, float x, float y);
        void onComplete();
        void onCheckpointObject(int index, float x, float y);
        void onSpiderTeleport(Player p, float x, float fromY, float toY);
    }

    public final Level level;
    public final int n;
    public final LevelObject[] obj;
    public final ObjDef[] def;
    public final float[] ox, oy, orot;
    public final byte[] used;           // bit0: p1, bit1: p2, bit2: generic (triggers/coins)
    public final float[] mvx, mvy;
    private final int[] movedList;
    private int movedCount;
    public final int[] coinNum;
    public final int coinTotal;

    public final int[][] groupMembers = new int[MAX_GROUP][];
    public final float[] gAlpha = new float[MAX_GROUP];
    public final boolean[] gOn = new boolean[MAX_GROUP];
    public final int[] gPulseColor = new int[MAX_GROUP];
    public final float[] gPulseAmt = new float[MAX_GROUP];
    public final int[] chCur = new int[Channels.COUNT];
    public final int[] chRender = new int[Channels.COUNT];

    public ArrayList<Action> actions = new ArrayList<Action>();
    public Player p1, p2;
    public boolean dual, mirror, bounded;
    public float floorY, ceilY = 1e9f;
    public float time;
    public final float endX;
    public boolean complete, dead;
    public float shake;
    public Listener listener;
    public int startIndex = -1;      // start position object used
    public boolean hasEndGate;

    // spatial
    private final int[][] cols;
    private final int colCount;
    private final int[] dynamicList;
    private final int[] stamp;
    private int curStamp = 1;
    private final int[] cand;
    public final int[] triggersByX;
    public final int[] drawOrder;
    public final float[] extent;

    public World(Level level) {
        this.level = level;
        n = level.objects.size();
        obj = level.objects.toArray(new LevelObject[n]);
        def = new ObjDef[n];
        ox = new float[n]; oy = new float[n]; orot = new float[n];
        used = new byte[n];
        mvx = new float[n]; mvy = new float[n];
        movedList = new int[n];
        coinNum = new int[n];
        extent = new float[n];
        stamp = new int[n];
        cand = new int[n];
        int coins = 0;
        float maxX = 0;
        for (int i = 0; i < n; i++) {
            def[i] = obj[i].def();
            ObjDef d = def[i];
            float s = Math.abs(obj[i].scale);
            float e = Math.max(Math.max(d.w, d.h), Math.max(d.hbw, d.hbh)) * 0.75f * s + 0.2f;
            if (d.hbShape == ObjDef.HB_RECT) e = Math.max(e, (Math.abs(d.hbx) + Math.abs(d.hby) + Math.max(d.hbw, d.hbh)) * s);
            extent[i] = e;
            if (d.kind == ObjDef.COIN) coinNum[i] = coins < 3 ? coins++ : -1;
            if (d.kind == ObjDef.ENDGATE) hasEndGate = true;
            maxX = Math.max(maxX, obj[i].x);
        }
        coinTotal = coins;
        endX = level.endX();
        // groups
        int[] counts = new int[MAX_GROUP];
        for (int i = 0; i < n; i++) for (int g : obj[i].groups) if (g > 0 && g < MAX_GROUP) counts[g]++;
        for (int g = 0; g < MAX_GROUP; g++) groupMembers[g] = new int[counts[g]];
        Arrays.fill(counts, 0);
        for (int i = 0; i < n; i++) for (int g : obj[i].groups) if (g > 0 && g < MAX_GROUP) groupMembers[g][counts[g]++] = i;
        // dynamic groups: targets of move / rotate triggers
        boolean[] dynGroup = new boolean[MAX_GROUP];
        for (int i = 0; i < n; i++) {
            ObjDef d = def[i];
            if (d.kind == ObjDef.TRIGGER && (d.sub == Objs.T_MOVE || d.sub == Objs.T_ROTATE)) {
                int g = obj[i].tg;
                if (g > 0 && g < MAX_GROUP) dynGroup[g] = true;
            }
        }
        boolean[] dyn = new boolean[n];
        int dynCount = 0;
        for (int i = 0; i < n; i++) {
            for (int g : obj[i].groups) if (g > 0 && g < MAX_GROUP && dynGroup[g]) dyn[i] = true;
            if (dyn[i] && relevantForCollision(def[i])) dynCount++;
        }
        dynamicList = new int[dynCount];
        int k = 0;
        for (int i = 0; i < n; i++) if (dyn[i] && relevantForCollision(def[i])) dynamicList[k++] = i;
        // columns (static objects relevant for collision)
        colCount = Math.max(1, (int) (Math.max(maxX, endX) / COLW) + 4);
        int[] cc = new int[colCount];
        for (int i = 0; i < n; i++) {
            if (dyn[i] || !relevantForCollision(def[i])) continue;
            int c0 = col(obj[i].x - extent[i]), c1 = col(obj[i].x + extent[i]);
            for (int c = c0; c <= c1; c++) cc[c]++;
        }
        cols = new int[colCount][];
        for (int c = 0; c < colCount; c++) cols[c] = new int[cc[c]];
        Arrays.fill(cc, 0);
        for (int i = 0; i < n; i++) {
            if (dyn[i] || !relevantForCollision(def[i])) continue;
            int c0 = col(obj[i].x - extent[i]), c1 = col(obj[i].x + extent[i]);
            for (int c = c0; c <= c1; c++) cols[c][cc[c]++] = i;
        }
        // triggers sorted by x
        int tcount = 0;
        for (int i = 0; i < n; i++) if (def[i].kind == ObjDef.TRIGGER) tcount++;
        Integer[] tl = new Integer[tcount];
        k = 0;
        for (int i = 0; i < n; i++) if (def[i].kind == ObjDef.TRIGGER) tl[k++] = i;
        Arrays.sort(tl, new java.util.Comparator<Integer>() {
            public int compare(Integer a, Integer b) { return Float.compare(obj[a].x, obj[b].x); }
        });
        triggersByX = new int[tcount];
        for (int i = 0; i < tcount; i++) triggersByX[i] = tl[i];
        // draw order by z
        Integer[] dl = new Integer[n];
        for (int i = 0; i < n; i++) dl[i] = i;
        Arrays.sort(dl, new java.util.Comparator<Integer>() {
            public int compare(Integer a, Integer b) {
                int za = obj[a].z + def[a].defZ, zb = obj[b].z + def[b].defZ;
                return za != zb ? (za < zb ? -1 : 1) : (a < b ? -1 : (a > b ? 1 : 0));
            }
        });
        drawOrder = new int[n];
        for (int i = 0; i < n; i++) drawOrder[i] = dl[i];
    }

    private static boolean relevantForCollision(ObjDef d) {
        return d.kind == ObjDef.SOLID || d.kind == ObjDef.HAZARD || d.kind == ObjDef.SLOPE || d.kind == ObjDef.ORB
                || d.kind == ObjDef.PAD || d.kind == ObjDef.PORTAL || d.kind == ObjDef.COIN || d.kind == ObjDef.CHECKPOINT
                || d.kind == ObjDef.ENDGATE || (d.kind == ObjDef.TRIGGER);
    }

    private int col(float x) {
        int c = (int) Math.floor(x / COLW);
        return c < 0 ? 0 : (c >= colCount ? colCount - 1 : c);
    }

    // ------------------------------------------------------------------ setup

    /** Resets to the level start (or start position object index >= 0). */
    public void reset(int startPosIndex) {
        startIndex = startPosIndex;
        for (int i = 0; i < n; i++) {
            ox[i] = obj[i].x; oy[i] = obj[i].y; orot[i] = obj[i].rot;
            used[i] = 0; mvx[i] = 0; mvy[i] = 0;
        }
        movedCount = 0;
        Arrays.fill(gAlpha, 1f);
        Arrays.fill(gOn, true);
        Arrays.fill(gPulseAmt, 0f);
        System.arraycopy(level.colors, 0, chCur, 0, chCur.length);
        actions.clear();
        time = 0;
        complete = dead = false;
        shake = 0;
        mirror = false;
        dual = false;
        p2 = null;
        in0 = in1 = false;
        p1 = new Player();
        int mode = level.startMode, speed = level.startSpeed;
        boolean grav = level.startGrav, mini = level.startMini, startDual = level.startDual;
        float sx = 0, sy = -1;
        if (startPosIndex >= 0 && startPosIndex < n) {
            LevelObject s = obj[startPosIndex];
            mode = s.mode; speed = s.speed; grav = s.grav; mini = s.mini; startDual = s.dual;
            sx = s.x; sy = s.y;
        }
        p1.mode = mode;
        p1.speed = Math.max(0, Math.min(4, speed));
        p1.flipped = grav;
        p1.mini = mini;
        p1.x = sx;
        floorY = 0; ceilY = 1e9f; bounded = false;
        float centerY = sy >= 0 ? sy : (Player.boundedMode(mode) ? Player.boundHeight(mode) / 2f : 5f);
        if (startDual) dual = true;
        updateBounds(centerY);
        if (sy >= 0) p1.y = sy;
        else p1.y = grav && bounded ? ceilY - p1.half() : floorY + p1.half();
        if (bounded) p1.y = Math.max(floorY + p1.half(), Math.min(ceilY - p1.half(), p1.y));
        p1.vx = level.platformer ? 0 : p1.hSpeed();
        p1.grounded = true;
        p1.px = p1.x; p1.py = p1.y;
        if (dual) makeSecond();
        // fire triggers that lie before the start
        for (int t : triggersByX) {
            if (obj[t].x > p1.x) break;
            if (obj[t].spawn || obj[t].touch) continue;
            fire(t, 0);
        }
        if (startPosIndex >= 0) {
            // fast-forward effects of triggers skipped by a start position
            for (int i = 0; i < 2400 && !actions.isEmpty(); i++) updateActions(DT * 4);
        }
        computeRenderColors();
    }

    /** Editor view: base positions and colors, no trigger effects. */
    public void resetForEditor() {
        for (int i = 0; i < n; i++) {
            ox[i] = obj[i].x; oy[i] = obj[i].y; orot[i] = obj[i].rot;
            used[i] = 0;
        }
        Arrays.fill(gAlpha, 1f);
        Arrays.fill(gOn, true);
        System.arraycopy(level.colors, 0, chCur, 0, chCur.length);
        actions.clear();
        p1 = new Player();
        p2 = null;
        dual = false;
        mirror = false;
        bounded = false;
        floorY = 0;
        ceilY = 1e9f;
        computeRenderColors();
    }

    private void makeSecond() {
        p2 = p1.copy();
        p2.isSecond = true;
        p2.flipped = !p1.flipped;
        if (bounded) p2.y = floorY + ceilY - p1.y;
        p2.px = p2.x; p2.py = p2.y;
        syncHolding();
    }

    // ------------------------------------------------------------------ input

    /** Hold state of the two input sources (right / left side of the screen in 2-player levels). */
    private boolean in0, in1;

    /**
     * Input for source 0/1. Outside 2-player levels both dual icons follow the same input. In
     * 2-player levels source 1 drives the second icon while dual, otherwise the only icon.
     */
    public void press(int player) {
        if (!level.twoPlayer) {
            in0 = true;
            pressP(p1);
            pressP(p2);
            return;
        }
        if (player == 1) in1 = true; else in0 = true;
        pressP(player == 1 && p2 != null && dual ? p2 : p1);
        syncHolding();
    }

    public void release(int player) {
        if (!level.twoPlayer) {
            in0 = false;
            if (p1 != null) p1.holding = false;
            if (p2 != null) p2.holding = false;
            return;
        }
        if (player == 1) in1 = false; else in0 = false;
        syncHolding();
    }

    private void syncHolding() {
        if (!level.twoPlayer) return;
        boolean sep = p2 != null && dual;
        if (p1 != null) p1.holding = sep ? in0 : (in0 || in1);
        if (p2 != null) p2.holding = in1;
    }

    private static void pressP(Player p) {
        if (p == null) return;
        p.holding = true;
        p.buffered = true;
    }

    public void setMove(float m) {
        if (p1 != null) p1.moveInput = m;
        if (p2 != null) p2.moveInput = m;
    }

    // ------------------------------------------------------------------ tick

    public void tick() {
        if (complete || dead) return;
        time += DT;
        p1.px = p1.x; p1.py = p1.y; p1.prot = p1.rot;
        if (p2 != null) { p2.px = p2.x; p2.py = p2.y; p2.prot = p2.rot; }
        float prevX = p1.x;
        updateActions(DT);
        carry(p1);
        if (p2 != null) carry(p2);
        step(p1);
        if (dual && p2 != null && !dead) step(p2);
        if (!dead) fireXTriggers(prevX, p1.x);
        if (!dead && !complete && !level.platformer && !hasEndGate && p1.x >= endX) {
            complete = true;
            if (listener != null) listener.onComplete();
        }
        if (!dead && !complete && level.platformer && !hasEndGate && p1.x >= endX) {
            complete = true;
            if (listener != null) listener.onComplete();
        }
        if (!p1.holding) p1.buffered = false;
        if (p2 != null && !p2.holding) p2.buffered = false;
    }

    private void carry(Player p) {
        if (p.grounded && p.groundObj >= 0) {
            int g = p.groundObj;
            if (mvy[g] != 0) p.y += mvy[g];
            if (level.platformer && mvx[g] != 0) p.x += mvx[g];
        }
    }

    private void step(Player p) {
        if (p.dead) return;
        float dt = DT;
        float up = p.up();
        p.wasGrounded = p.grounded;
        // horizontal
        if (level.platformer) {
            float target = p.moveInput * p.hSpeed();
            float acc = (p.moveInput != 0 ? 90f : 110f) * dt;
            if (p.vx < target) p.vx = Math.min(target, p.vx + acc);
            else if (p.vx > target) p.vx = Math.max(target, p.vx - acc);
            if (p.moveInput < 0) p.facingLeft = true;
            else if (p.moveInput > 0) p.facingLeft = false;
        } else {
            p.vx = p.dir * p.hSpeed();
            p.facingLeft = p.dir < 0;
        }
        // orbs (need a fresh press)
        if (p.buffered) checkOrbs(p);
        up = p.up();
        // vertical, by mode
        if (p.dashing) {
            if (!p.holding) p.dashing = false;
            else p.vy = p.dashVy;
        }
        if (!p.dashing) {
            switch (p.mode) {
                case Objs.CUBE:
                    if (p.grounded && p.holding) jump(p, p.jumpVelocity());
                    gravityStep(p, dt);
                    break;
                case Objs.SHIP: {
                    float a = p.holding ? Player.SHIP_UP : -Player.SHIP_DOWN;
                    if (p.mini) a *= 1.15f;
                    // stronger response when reversing direction
                    if (p.holding && p.vy * up < 0) a *= 1.25f;
                    p.vy += up * a * dt;
                    float t = p.terminal();
                    if (p.vy > t) p.vy = t;
                    if (p.vy < -t) p.vy = -t;
                    if (p.buffered && p.grounded) p.buffered = false;
                    break;
                }
                case Objs.BALL:
                    if (p.grounded && p.buffered) {
                        p.buffered = false;
                        p.flipped = !p.flipped;
                        up = p.up();
                        p.vy = -up * Player.BALL_FLIP_V;
                        p.grounded = false;
                        if (listener != null) listener.onJump(p);
                    }
                    gravityStep(p, dt);
                    break;
                case Objs.UFO:
                    if (p.buffered) {
                        p.buffered = false;
                        p.vy = up * p.jumpVelocity();
                        p.grounded = false;
                        if (listener != null) listener.onJump(p);
                    }
                    gravityStep(p, dt);
                    break;
                case Objs.WAVE: {
                    float k = p.mini ? 2f : 1f;
                    p.vy = (p.holding ? up : -up) * p.hSpeed() * k;
                    if (p.buffered) p.buffered = false;
                    break;
                }
                case Objs.ROBOT:
                    if (p.grounded && p.holding) {
                        p.robotBoosting = true;
                        p.robotBoostT = 0;
                        jump(p, p.jumpVelocity());
                    }
                    if (p.robotBoosting) {
                        if (p.holding && p.robotBoostT < Player.ROBOT_BOOST_TIME) {
                            p.robotBoostT += dt;
                            p.vy = up * p.jumpVelocity();
                        } else p.robotBoosting = false;
                    }
                    if (!p.robotBoosting) gravityStep(p, dt);
                    break;
                case Objs.SPIDER:
                    if (p.grounded && p.buffered) {
                        p.buffered = false;
                        spiderTeleport(p);
                        up = p.up();
                    }
                    gravityStep(p, dt);
                    break;
                case Objs.SWING:
                    if (p.buffered) {
                        p.buffered = false;
                        p.flipped = !p.flipped;
                        up = p.up();
                        p.grounded = false;
                        if (listener != null) listener.onJump(p);
                    }
                    gravityStep(p, dt);
                    break;
                default:
                    gravityStep(p, dt);
            }
        }
        // integrate & collide
        if (level.platformer) {
            p.x += p.vx * dt;
            collidePlatformerX(p);
            p.y += p.vy * dt;
            collideVertical(p);
        } else {
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            collideVertical(p);
        }
        if (p.dead) return;
        interact(p);
        updateVisual(p, dt);
    }

    /** Horizontal speed used by the wave slope: the nominal mode speed (also in platformer). */
    private void gravityStep(Player p, float dt) {
        float up = p.up();
        p.vy -= up * p.gravity() * dt;
        float t = p.terminal();
        if (p.vy * up < -t) p.vy = -up * t;
        if (p.mode == Objs.SWING || p.mode == Objs.UFO) {
            if (p.vy * up > t * 1.6f) p.vy = up * t * 1.6f;
        }
    }

    private void jump(Player p, float v) {
        p.vy = p.up() * v;
        p.grounded = false;
        p.buffered = false;
        if (listener != null) listener.onJump(p);
    }

    // ------------------------------------------------------------------ collision

    private int gather(float x0, float x1) {
        curStamp++;
        if (curStamp == Integer.MAX_VALUE) { Arrays.fill(stamp, 0); curStamp = 1; }
        int cnt = 0;
        int c0 = col(x0), c1 = col(x1);
        for (int c = c0; c <= c1; c++) {
            int[] l = cols[c];
            for (int j = 0; j < l.length; j++) {
                int i = l[j];
                if (stamp[i] != curStamp) { stamp[i] = curStamp; cand[cnt++] = i; }
            }
        }
        for (int i : dynamicList) {
            if (stamp[i] != curStamp && ox[i] + extent[i] >= x0 && ox[i] - extent[i] <= x1) {
                stamp[i] = curStamp;
                cand[cnt++] = i;
            }
        }
        return cnt;
    }

    public boolean enabled(int i) {
        int[] gs = obj[i].groups;
        for (int g : gs) if (g > 0 && g < MAX_GROUP && !gOn[g]) return false;
        return true;
    }

    public float alpha(int i) {
        float a = 1;
        int[] gs = obj[i].groups;
        for (int g : gs) if (g > 0 && g < MAX_GROUP) a *= gAlpha[g];
        return a;
    }

    // scratch AABB of object hitbox
    private float bl, br, bb, bt;

    /** Computes axis-aligned hitbox bounds (of the possibly rotated box) into bl/br/bb/bt. */
    private void aabb(int i) {
        ObjDef d = def[i];
        LevelObject o = obj[i];
        float s = o.scale;
        float hx = d.hbx * s, hy = d.hby * s;
        if (o.flipX) hx = -hx;
        if (o.flipY) hy = -hy;
        float w = d.hbw * s * .5f, h = d.hbh * s * .5f;
        float r = orot[i];
        float cx, cy, ex, ey;
        float rr = ((r % 360) + 360) % 360;
        if (rr == 0) { cx = hx; cy = hy; ex = w; ey = h; }
        else if (rr == 90) { cx = hy; cy = -hx; ex = h; ey = w; }
        else if (rr == 180) { cx = -hx; cy = -hy; ex = w; ey = h; }
        else if (rr == 270) { cx = -hy; cy = hx; ex = h; ey = w; }
        else {
            double rad = Math.toRadians(-r);
            float cs = (float) Math.cos(rad), sn = (float) Math.sin(rad);
            cx = hx * cs - hy * sn;
            cy = hx * sn + hy * cs;
            ex = Math.abs(w * cs) + Math.abs(h * sn);
            ey = Math.abs(w * sn) + Math.abs(h * cs);
        }
        bl = ox[i] + cx - ex; br = ox[i] + cx + ex;
        bb = oy[i] + cy - ey; bt = oy[i] + cy + ey;
    }

    private static boolean overlap(float l1, float r1, float b1, float t1, float l2, float r2, float b2, float t2) {
        return l1 < r2 && r1 > l2 && b1 < t2 && t1 > b2;
    }

    private void collideVertical(Player p) {
        float h = p.half(), s = p.size();
        float up = p.up();
        p.grounded = false;
        p.groundObj = -1;
        p.groundAngle = 0;
        // world floor
        if (p.y - h <= floorY) {
            p.y = floorY + h;
            if (p.vy < 0) p.vy = 0;
            if (up > 0) p.grounded = true;
        }
        if (bounded && p.y + h >= ceilY) {
            p.y = ceilY - h;
            if (p.vy > 0) p.vy = 0;
            if (up < 0) p.grounded = true;
        }
        if (!bounded && p.y > floorY + 40f) { kill(p); return; }

        int cnt = gather(p.x - 3f, p.x + 3f);
        float tol = 0.45f * s + Math.abs(p.vy) * DT;
        if (p.mode == Objs.WAVE) tol = h * 1.6f + Math.abs(p.vy) * DT;
        boolean plat = level.platformer;
        for (int k = 0; k < cnt; k++) {
            int i = cand[k];
            ObjDef d = def[i];
            if (d.kind != ObjDef.SOLID) continue;
            if (!enabled(i)) continue;
            aabb(i);
            if (!overlap(p.x - h, p.x + h, p.y - h, p.y + h, bl, br, bb, bt)) continue;
            float pTop = bt - (p.y - h);
            float pBot = (p.y + h) - bb;
            if (plat) {
                // platformer: always resolve vertically by the smaller penetration
                if (pTop < pBot) {
                    p.y = bt + h;
                    if (p.vy < 0) p.vy = 0;
                    if (up > 0) { p.grounded = true; p.groundObj = i; }
                } else {
                    p.y = bb - h;
                    if (p.vy > 0) p.vy = 0;
                    if (up < 0) { p.grounded = true; p.groundObj = i; }
                }
                continue;
            }
            if (up > 0 && p.vy <= 0.01f && pTop <= tol) {
                p.y = bt + h; p.vy = 0; p.grounded = true; p.groundObj = i; continue;
            }
            if (up < 0 && p.vy >= -0.01f && pBot <= tol) {
                p.y = bb - h; p.vy = 0; p.grounded = true; p.groundObj = i; continue;
            }
            if (p.canTouchCeiling()) {
                if (up > 0 && p.vy >= -0.01f && pBot <= tol) {
                    p.y = bb - h; if (p.vy > 0) p.vy = 0;
                    if (p.mode == Objs.WAVE) p.grounded = true;
                    continue;
                }
                if (up < 0 && p.vy <= 0.01f && pTop <= tol) {
                    p.y = bt + h; if (p.vy < 0) p.vy = 0;
                    if (p.mode == Objs.WAVE) p.grounded = true;
                    continue;
                }
            }
            float ih = p.innerHalf();
            if (overlap(p.x - ih, p.x + ih, p.y - ih, p.y + ih, bl, br, bb, bt)) { kill(p); return; }
        }
        // slopes
        for (int k = 0; k < cnt; k++) {
            int i = cand[k];
            if (def[i].kind != ObjDef.SLOPE || !enabled(i)) continue;
            if (slope(p, i)) { kill(p); return; }
        }
        // wave touching any surface slides; mark grounded for visuals
    }

    /** Slope interaction. Returns true if the player should die. */
    private boolean slope(Player p, int i) {
        ObjDef d = def[i];
        LevelObject o = obj[i];
        float s = o.scale;
        float hw = d.w * s * .5f, hh = d.h * s * .5f;
        float rr = ((orot[i] % 360) + 360) % 360;
        boolean r180 = Math.abs(rr - 180) < 1;
        if (!(rr < 1 || r180)) return false; // vertical slopes unsupported (decorative)
        boolean fx = o.flipX ^ r180, fy = o.flipY ^ r180;
        float cx = ox[i], cy = oy[i];
        float h = p.half();
        if (p.x + h < cx - hw || p.x - h > cx + hw) return false;
        if (p.y + h < cy - hh - 0.05f || p.y - h > cy + hh + 0.05f) return false;
        float px = Math.max(cx - hw, Math.min(cx + hw, p.x));
        float surf = cy + surfaceAt(px - cx, hw, hh, fx, fy);
        float angle = (float) Math.toDegrees(Math.atan2(hh * 2, hw * 2));
        // floor type (solid below surface) when !fy; ceiling type when fy
        float up = p.up();
        boolean floorType = !fy;
        float sgn = floorType ? 1 : -1;             // direction from solid to open space
        float pEdge = p.y - sgn * h;                 // player edge facing the slope
        float pen = (surf - pEdge) * sgn;            // >0 means penetrating
        float tol = 0.5f * p.size() + Math.abs(p.vx) * DT * (hh / hw) * 2 + Math.abs(p.vy) * DT;
        boolean inRange = p.x >= cx - hw && p.x <= cx + hw;
        boolean gravityToward = (up > 0) == floorType;
        if (inRange) {
            if (gravityToward) {
                boolean movingToward = p.vy * sgn <= 0.01f;
                if (pen > -0.02f && pen <= tol && movingToward) {
                    p.y = surf + sgn * h;
                    p.vy = 0;
                    p.grounded = true;
                    p.groundObj = i;
                    float a = fx ? angle : -angle;
                    p.groundAngle = floorType ? a : -a;
                    return false;
                }
                // stick to descending slopes
                if (p.wasGrounded && pen < 0 && pen > -(Math.abs(p.vx) * DT * (hh / hw) * 2 + 0.03f) && movingToward && !level.platformer) {
                    p.y = surf + sgn * h;
                    p.vy = 0;
                    p.grounded = true;
                    p.groundObj = i;
                    return false;
                }
            } else if (p.canTouchCeiling() || level.platformer) {
                if (pen > -0.02f && pen <= tol) {
                    p.y = surf + sgn * h;
                    if (p.vy * sgn < 0) p.vy = 0;
                    return false;
                }
            }
        }
        if (level.platformer) {
            if (pen > 0) { p.y = surf + sgn * h; if (p.vy * sgn < 0) p.vy = 0; if (gravityToward) p.grounded = true; }
            return false;
        }
        // lethal check with inner box against the triangle
        float ih = p.innerHalf();
        float x0 = Math.max(cx - hw, p.x - ih), x1 = Math.min(cx + hw, p.x + ih);
        if (x0 > x1) return false;
        float s0 = cy + surfaceAt(x0 - cx, hw, hh, fx, fy), s1 = cy + surfaceAt(x1 - cx, hw, hh, fx, fy);
        float inner = p.y - sgn * ih;
        if (floorType) return inner < Math.max(s0, s1) - 0.02f && p.y + ih > cy - hh;
        return inner > Math.min(s0, s1) + 0.02f && p.y - ih < cy + hh;
    }

    private static float surfaceAt(float lx, float hw, float hh, boolean fx, boolean fy) {
        float x = fx ? -lx : lx;
        float y = -hh + (x + hw) * (hh / hw);
        if (y > hh) y = hh;
        if (y < -hh) y = -hh;
        return fy ? -y : y;
    }

    private void collidePlatformerX(Player p) {
        float h = p.half();
        int cnt = gather(p.x - 3f, p.x + 3f);
        for (int k = 0; k < cnt; k++) {
            int i = cand[k];
            if (def[i].kind != ObjDef.SOLID || !enabled(i)) continue;
            aabb(i);
            if (!overlap(p.x - h, p.x + h, p.y - h + 0.02f, p.y + h - 0.02f, bl, br, bb, bt)) continue;
            // allow stepping over tiny ledges
            float pTop = bt - (p.y - h), pBot = (p.y + h) - bb;
            if ((p.up() > 0 && pTop <= 0.12f) || (p.up() < 0 && pBot <= 0.12f)) continue;
            float cxo = (bl + br) * .5f;
            if (p.x < cxo) p.x = bl - h; else p.x = br + h;
            p.vx = 0;
        }
        if (p.x < -8f) { p.x = -8f; p.vx = 0; }
    }

    // ------------------------------------------------------------------ interactions

    private void interact(Player p) {
        float h = p.half();
        float hh = p.size() * .5f; // interaction box uses full size
        int cnt = gather(p.x - 3f, p.x + 3f);
        int bit = p.isSecond ? 2 : 1;
        for (int k = 0; k < cnt; k++) {
            int i = cand[k];
            ObjDef d = def[i];
            int kind = d.kind;
            if (kind == ObjDef.SOLID || kind == ObjDef.SLOPE || kind == ObjDef.ORB) continue;
            if (!enabled(i)) continue;
            if (kind == ObjDef.HAZARD) {
                if (hitHazard(p, i, h)) { kill(p); return; }
                continue;
            }
            if (kind == ObjDef.TRIGGER) {
                if (obj[i].touch && !p.isSecond && (used[i] & 4) == 0) {
                    if (Math.abs(ox[i] - p.x) < 0.5f + hh && Math.abs(oy[i] - p.y) < 0.5f + hh) fire(i, 0);
                }
                continue;
            }
            if ((used[i] & bit) != 0) continue;
            if (!touches(p, i, hh)) continue;
            switch (kind) {
                case ObjDef.PAD: used[i] |= bit; pad(p, i); break;
                case ObjDef.PORTAL: used[i] |= bit; portal(p, i); break;
                case ObjDef.COIN:
                    if ((used[i] & 3) == 0) {
                        used[i] |= 3;
                        if (listener != null) listener.onCoin(coinNum[i], ox[i], oy[i]);
                    }
                    break;
                case ObjDef.CHECKPOINT:
                    used[i] |= 3;
                    if (listener != null) listener.onCheckpointObject(i, ox[i], oy[i]);
                    break;
                case ObjDef.ENDGATE:
                    used[i] |= 3;
                    if (!complete) {
                        complete = true;
                        if (listener != null) listener.onComplete();
                    }
                    break;
                default:
                    break;
            }
            if (p.dead || complete) return;
        }
    }

    private boolean touches(Player p, int i, float hh) {
        ObjDef d = def[i];
        if (d.hbShape == ObjDef.HB_CIRCLE) {
            float r = d.radius * Math.abs(obj[i].scale);
            return circleBox(ox[i], oy[i], r, p.x, p.y, hh);
        }
        aabb(i);
        return overlap(p.x - hh, p.x + hh, p.y - hh, p.y + hh, bl, br, bb, bt);
    }

    private static boolean circleBox(float cx, float cy, float r, float bx, float by, float bh) {
        float nx = Math.max(bx - bh, Math.min(cx, bx + bh));
        float ny = Math.max(by - bh, Math.min(cy, by + bh));
        float dx = cx - nx, dy = cy - ny;
        return dx * dx + dy * dy < r * r;
    }

    private boolean hitHazard(Player p, int i, float h) {
        ObjDef d = def[i];
        LevelObject o = obj[i];
        float s = Math.abs(o.scale);
        if (d.hbShape == ObjDef.HB_CIRCLE) return circleBox(ox[i], oy[i], d.radius * s, p.x, p.y, h);
        float r = ((orot[i] % 360) + 360) % 360;
        if (r % 90 == 0) {
            aabb(i);
            return overlap(p.x - h, p.x + h, p.y - h, p.y + h, bl, br, bb, bt);
        }
        // oriented box vs axis aligned box (separating axis test)
        float hx = d.hbx * o.scale, hy = d.hby * o.scale;
        if (o.flipX) hx = -hx;
        if (o.flipY) hy = -hy;
        double rad = Math.toRadians(-orot[i]);
        float cs = (float) Math.cos(rad), sn = (float) Math.sin(rad);
        float cx = ox[i] + hx * cs - hy * sn, cy = oy[i] + hx * sn + hy * cs;
        float ex = d.hbw * s * .5f, ey = d.hbh * s * .5f;
        float dx = cx - p.x, dy = cy - p.y;
        // axes: world x, world y, box u (cs,sn), box v (-sn,cs)
        float projBoxX = Math.abs(ex * cs) + Math.abs(ey * sn);
        if (Math.abs(dx) > h + projBoxX) return false;
        float projBoxY = Math.abs(ex * sn) + Math.abs(ey * cs);
        if (Math.abs(dy) > h + projBoxY) return false;
        float du = dx * cs + dy * sn;
        float projPU = h * (Math.abs(cs) + Math.abs(sn));
        if (Math.abs(du) > ex + projPU) return false;
        float dv = -dx * sn + dy * cs;
        return Math.abs(dv) <= ey + projPU;
    }

    private void checkOrbs(Player p) {
        float hh = p.size() * .5f;
        int bit = p.isSecond ? 2 : 1;
        int cnt = gather(p.x - 2f, p.x + 2f);
        for (int k = 0; k < cnt; k++) {
            int i = cand[k];
            if (def[i].kind != ObjDef.ORB || (used[i] & bit) != 0 || !enabled(i)) continue;
            if (!touches(p, i, hh)) continue;
            used[i] |= bit;
            orb(p, i);
            return;
        }
    }

    private void orb(Player p, int i) {
        int sub = def[i].sub;
        p.buffered = false;
        p.grounded = false;
        p.robotBoosting = false;
        float up = p.up();
        float f = p.orbFactor();
        float mini = p.mini ? 0.85f : 1f;
        switch (sub) {
            case Objs.O_JUMP: if (f > 0) p.vy = up * Player.ORB_JUMP * f * mini; break;
            case Objs.O_LIGHT: if (f > 0) p.vy = up * Player.ORB_JUMP * 0.72f * f * mini; break;
            case Objs.O_POWER: if (f > 0) p.vy = up * Player.ORB_JUMP * 1.38f * f * mini; break;
            case Objs.O_GRAVITY:
                p.flipped = !p.flipped;
                p.vy = up * Player.ORB_JUMP * 0.4f * (p.mode == Objs.WAVE ? 0 : 1);
                break;
            case Objs.O_FLIPJUMP:
                p.flipped = !p.flipped;
                if (f > 0) p.vy = -up * Player.ORB_JUMP * f * mini;
                break;
            case Objs.O_DROP:
                if (p.mode != Objs.WAVE) p.vy = -up * 28f;
                break;
            case Objs.O_DASH:
            case Objs.O_GRAVDASH: {
                if (sub == Objs.O_GRAVDASH) p.flipped = !p.flipped;
                float a = -orot[i];
                if (obj[i].flipX) a = 180 - a;
                a = Math.max(-70, Math.min(70, ((a + 180) % 360 + 360) % 360 - 180));
                p.dashing = true;
                p.dashVy = (float) Math.tan(Math.toRadians(a)) * p.hSpeed();
                p.vy = p.dashVy;
                break;
            }
            case Objs.O_SPIDER:
                spiderTeleport(p);
                break;
            case Objs.O_TRIGGER:
                spawnGroup(obj[i].tg, 0);
                break;
            default:
                break;
        }
        if (listener != null) listener.onOrb(p, ox[i], oy[i], Objs.ORB_COLORS[sub]);
    }

    private void pad(Player p, int i) {
        int sub = def[i].sub;
        float up = p.up();
        float f = p.orbFactor();
        float mini = p.mini ? 0.85f : 1f;
        p.grounded = false;
        p.robotBoosting = false;
        switch (sub) {
            case Objs.PAD_JUMP: if (f > 0) p.vy = up * Player.PAD_JUMP * f * mini; break;
            case Objs.PAD_LIGHT: if (f > 0) p.vy = up * Player.PAD_JUMP * 0.7f * f * mini; break;
            case Objs.PAD_POWER: if (f > 0) p.vy = up * Player.PAD_JUMP * 1.3f * f * mini; break;
            case Objs.PAD_GRAVITY:
                p.flipped = !p.flipped;
                p.vy = up * Player.ORB_JUMP * 0.5f;
                break;
            case Objs.PAD_SPIDER:
                spiderTeleport(p);
                break;
            default:
                break;
        }
        if (listener != null) listener.onPad(p, ox[i], oy[i], Objs.PAD_COLORS[sub]);
    }

    private void portal(Player p, int i) {
        int sub = def[i].sub;
        float py = oy[i];
        if (sub < 8) {
            if (p.mode != sub) {
                p.mode = sub;
                p.robotBoosting = false;
                p.dashing = false;
                if (sub == Objs.SHIP || sub == Objs.UFO || sub == Objs.SWING) p.vy *= 0.5f;
                if (sub == Objs.CUBE || sub == Objs.ROBOT || sub == Objs.SPIDER) p.rot = Math.round(p.rot / 90f) * 90f;
                if (sub == Objs.BALL) p.vy *= 0.5f;
            }
            if (!p.isSecond) updateBounds(py);
        } else if (sub == Objs.P_GRAV_DOWN || sub == Objs.P_GRAV_UP || sub == Objs.P_GRAV_TOGGLE) {
            boolean nf = sub == Objs.P_GRAV_UP || (sub == Objs.P_GRAV_TOGGLE && !p.flipped);
            if (nf != p.flipped) {
                p.flipped = nf;
                p.vy *= 0.5f;
                p.grounded = false;
            }
        } else if (sub == Objs.P_MINI) p.mini = true;
        else if (sub == Objs.P_BIG) p.mini = false;
        else if (sub == Objs.P_DUAL) {
            if (!dual && !p.isSecond) {
                dual = true;
                updateBounds(py);
                makeSecond();
            }
        } else if (sub == Objs.P_SINGLE) {
            if (dual) {
                dual = false;
                p2 = null;
                updateBounds(py);
                syncHolding();
            }
        } else if (sub == Objs.P_MIRROR) mirror = true;
        else if (sub == Objs.P_UNMIRROR) mirror = false;
        else if (sub == Objs.P_REVERSE || sub == Objs.P_FORWARD) {
            int d = sub == Objs.P_REVERSE ? -1 : 1;
            p1.dir = d;
            if (p2 != null) p2.dir = d;
        } else if (sub == Objs.P_TELEPORT) {
            int t = teleportTarget(obj[i].tg);
            if (t >= 0) {
                p.x = ox[t] + p.dir * 0.2f;
                p.y = oy[t];
                p.px = p.x; p.py = p.y;
                used[t] |= 3;
            }
        } else if (sub >= Objs.P_SPEED0 && sub < Objs.P_SPEED0 + 5) {
            p1.speed = sub - Objs.P_SPEED0;
            if (p2 != null) p2.speed = p1.speed;
        }
        int color = def[i].layerFixed.length > 0 ? def[i].layerFixed[0] : 0xffffffff;
        if (listener != null) listener.onPortal(p, ox[i], oy[i], color, sub);
    }

    private int teleportTarget(int g) {
        if (g <= 0 || g >= MAX_GROUP) return -1;
        int best = -1;
        for (int m : groupMembers[g]) {
            if (def[m].kind == ObjDef.TELE_EXIT) return m;
            if (best < 0) best = m;
        }
        return best;
    }

    private void updateBounds(float cy) {
        int m = p1.mode;
        if (level.platformer) {
            bounded = false;
            floorY = 0;
            ceilY = 1e9f;
            return;
        }
        if (dual || Player.boundedMode(m)) {
            float hgt = Player.boundedMode(m) ? Player.boundHeight(m) : 10f;
            floorY = Math.max(0, Math.round(cy - hgt / 2f));
            ceilY = floorY + hgt;
            bounded = true;
        } else {
            bounded = false;
            floorY = 0;
            ceilY = 1e9f;
        }
    }

    private void spiderTeleport(Player p) {
        float h = p.half();
        float up = p.up();
        float target;
        if (up > 0) target = bounded ? ceilY : Float.MAX_VALUE;
        else target = floorY;
        int cnt = gather(p.x - 2f, p.x + 2f);
        float w = h * 0.8f;
        for (int k = 0; k < cnt; k++) {
            int i = cand[k];
            if (def[i].kind != ObjDef.SOLID || !enabled(i)) continue;
            aabb(i);
            if (br <= p.x - w || bl >= p.x + w) continue;
            if (up > 0) {
                if (bb >= p.y + h - 0.05f && bb < target) target = bb;
            } else {
                if (bt <= p.y - h + 0.05f && bt > target) target = bt;
            }
        }
        float from = p.y;
        p.flipped = !p.flipped;
        p.grounded = false;
        if (target != Float.MAX_VALUE) {
            p.y = up > 0 ? target - h : target + h;
            p.vy = 0;
            p.grounded = true;
            p.py = p.y;
        } else {
            p.vy = up * 4f;
        }
        if (listener != null) {
            listener.onSpiderTeleport(p, p.x, from, p.y);
            listener.onJump(p);
        }
    }

    public void kill(Player p) {
        if (p.dead) return;
        p.dead = true;
        dead = true;
        if (listener != null) listener.onDeath(p);
    }

    // ------------------------------------------------------------------ visuals

    private void updateVisual(Player p, float dt) {
        float up = p.up();
        int dirSign = p.vx >= 0 ? 1 : -1;
        if (level.platformer && Math.abs(p.vx) < 0.01f) dirSign = p.facingLeft ? -1 : 1;
        p.animT += dt * Math.abs(p.vx) / 3f;
        if (p.grounded) p.airTime = 0; else p.airTime += dt;
        switch (p.mode) {
            case Objs.CUBE: {
                if (!p.grounded) {
                    p.rot += dirSign * up * 400f * dt * (p.mini ? 1.15f : 1f);
                } else {
                    float target = Math.round((p.rot - p.groundAngle) / 90f) * 90f + p.groundAngle;
                    p.rot += (target - p.rot) * Math.min(1, dt * 30f);
                }
                break;
            }
            case Objs.SHIP:
            case Objs.WAVE: {
                float vxa = Math.max(0.1f, Math.abs(p.vx));
                float target = (float) -Math.toDegrees(Math.atan2(p.vy, vxa)) * dirSign;
                if (p.mode == Objs.WAVE) {
                    if (p.grounded && Math.abs(p.vy) < 0.01f) target = 0;
                    p.rot = target;
                } else {
                    target *= 0.8f;
                    p.rot += (target - p.rot) * Math.min(1, dt * 20f);
                }
                break;
            }
            case Objs.BALL: {
                float circ = (float) Math.PI * p.size();
                p.rot += p.vx / circ * 360f * dt * up;
                break;
            }
            case Objs.UFO:
            case Objs.SWING: {
                float target = Math.max(-25, Math.min(25, -p.vy * 1.6f)) * dirSign;
                p.rot += (target - p.rot) * Math.min(1, dt * 12f);
                break;
            }
            default:
                p.rot += (p.groundAngle - p.rot) * Math.min(1, dt * 20f);
                break;
        }
        if (p.rot > 3600 || p.rot < -3600) p.rot = p.rot % 360f;
    }

    // ------------------------------------------------------------------ triggers

    private void fireXTriggers(float a, float b) {
        if (triggersByX.length == 0 || a == b) return;
        float lo = Math.min(a, b), hi = Math.max(a, b);
        int l = 0, r = triggersByX.length;
        while (l < r) {
            int m = (l + r) >>> 1;
            if (obj[triggersByX[m]].x <= lo) l = m + 1; else r = m;
        }
        for (int k = l; k < triggersByX.length; k++) {
            int i = triggersByX[k];
            if (obj[i].x > hi) break;
            if ((used[i] & 4) != 0 || obj[i].spawn || obj[i].touch) continue;
            fire(i, 0);
        }
    }

    public void fire(int i, int depth) {
        if (depth > 8) return;
        if (!enabled(i)) return;
        used[i] |= 4;
        LevelObject o = obj[i];
        int g = (o.tg > 0 && o.tg < MAX_GROUP) ? o.tg : 0;
        Action a;
        switch (def[i].sub) {
            case Objs.T_MOVE:
                if (g == 0) return;
                a = new Action();
                a.type = Action.MOVE; a.group = g; a.dx = o.dx; a.dy = o.dy; a.dur = o.dur; a.ease = o.ease;
                startAction(a);
                break;
            case Objs.T_ROTATE:
                if (g == 0) return;
                a = new Action();
                a.type = Action.ROTATE; a.group = g; a.centerGroup = o.cg; a.deg = o.deg; a.dur = o.dur; a.ease = o.ease;
                startAction(a);
                break;
            case Objs.T_ALPHA:
                if (g == 0) return;
                a = new Action();
                a.type = Action.ALPHA; a.group = g; a.from = gAlpha[g]; a.to = Math.max(0, Math.min(1, o.opacity)); a.dur = o.dur;
                startAction(a);
                break;
            case Objs.T_TOGGLE:
                if (g == 0) return;
                gOn[g] = o.on;
                break;
            case Objs.T_SPAWN:
                if (g == 0) return;
                if (o.delay <= 0) spawnGroup(g, depth + 1);
                else {
                    a = new Action();
                    a.type = Action.SPAWN; a.group = g; a.dur = o.delay;
                    actions.add(a);
                }
                break;
            case Objs.T_COLOR: {
                int ch = o.tch;
                if (ch <= 0 || ch >= Channels.COUNT) return;
                // replace running color action on the same channel
                for (int k = actions.size() - 1; k >= 0; k--) {
                    Action e = actions.get(k);
                    if (e.type == Action.COLOR && e.channel == ch) actions.remove(k);
                }
                a = new Action();
                a.type = Action.COLOR; a.channel = ch; a.colorFrom = chCur[ch]; a.colorTo = o.color; a.dur = o.dur;
                startAction(a);
                break;
            }
            case Objs.T_PULSE: {
                a = new Action();
                a.type = Action.PULSE; a.pulseGroup = o.pulseGroup; a.group = g; a.channel = o.tch;
                a.colorTo = o.color; a.fadeIn = o.fadeIn; a.hold = o.hold; a.fadeOut = o.fadeOut;
                a.dur = o.fadeIn + o.hold + o.fadeOut;
                if (a.pulseGroup ? g == 0 : (a.channel <= 0 || a.channel >= Channels.COUNT)) return;
                actions.add(a);
                break;
            }
            case Objs.T_SHAKE:
                a = new Action();
                a.type = Action.SHAKE; a.from = o.strength; a.dur = Math.max(0.05f, o.dur);
                actions.add(a);
                break;
            default:
                break;
        }
    }

    private void startAction(Action a) {
        if (a.dur <= 0) {
            a.dur = 0;
            applyAction(a, 0);
        } else actions.add(a);
    }

    public void spawnGroup(int g, int depth) {
        if (g <= 0 || g >= MAX_GROUP) return;
        for (int m : groupMembers[g]) if (def[m].kind == ObjDef.TRIGGER) fire(m, depth + 1);
    }

    private void updateActions(float dt) {
        for (int k = 0; k < movedCount; k++) {
            int i = movedList[k];
            mvx[i] = 0;
            mvy[i] = 0;
        }
        movedCount = 0;
        shake = 0;
        for (int k = 0; k < actions.size(); k++) {
            Action a = actions.get(k);
            applyAction(a, dt);
        }
        for (int k = actions.size() - 1; k >= 0; k--) if (actions.get(k).finished) actions.remove(k);
    }

    private void applyAction(Action a, float dt) {
        a.t += dt;
        float lin = a.dur <= 0 ? 1 : Math.min(1, a.t / a.dur);
        switch (a.type) {
            case Action.MOVE: {
                float p = Ease.apply(a.ease, lin);
                float d = p - a.done;
                a.done = p;
                if (d != 0) moveGroup(a.group, a.dx * d, a.dy * d);
                break;
            }
            case Action.ROTATE: {
                float p = Ease.apply(a.ease, lin);
                float d = p - a.done;
                a.done = p;
                if (d != 0) rotateGroup(a.group, a.centerGroup, a.deg * d);
                break;
            }
            case Action.ALPHA:
                gAlpha[a.group] = a.from + (a.to - a.from) * lin;
                break;
            case Action.COLOR:
                chCur[a.channel] = lerpColor(a.colorFrom, a.colorTo, lin);
                break;
            case Action.SPAWN:
                if (a.t >= a.dur) {
                    a.finished = true;
                    spawnGroup(a.group, 1);
                }
                return;
            case Action.SHAKE:
                shake = Math.max(shake, a.from * (1 - lin));
                break;
            case Action.PULSE:
                break;
            default:
                break;
        }
        if (a.t >= a.dur) a.finished = true;
    }

    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xff000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    private void markMoved(int i, float dx, float dy) {
        if (mvx[i] == 0 && mvy[i] == 0) movedList[movedCount++] = i;
        mvx[i] += dx;
        mvy[i] += dy;
        if (mvx[i] == 0 && mvy[i] == 0) mvx[i] = 1e-9f;
    }

    private void moveGroup(int g, float dx, float dy) {
        for (int i : groupMembers[g]) {
            ox[i] += dx;
            oy[i] += dy;
            markMoved(i, dx, dy);
        }
    }

    private void rotateGroup(int g, int cg, float deg) {
        float cx = 0, cy = 0;
        boolean center = false;
        if (cg > 0 && cg < MAX_GROUP && groupMembers[cg].length > 0) {
            int c = groupMembers[cg][0];
            cx = ox[c];
            cy = oy[c];
            center = true;
        }
        double rad = Math.toRadians(deg);
        float cs = (float) Math.cos(rad), sn = (float) Math.sin(rad);
        for (int i : groupMembers[g]) {
            if (center) {
                float rx = ox[i] - cx, ry = oy[i] - cy;
                // clockwise rotation in y-up space
                float nx = cx + rx * cs + ry * sn;
                float ny = cy - rx * sn + ry * cs;
                markMoved(i, nx - ox[i], ny - oy[i]);
                ox[i] = nx;
                oy[i] = ny;
            }
            orot[i] += deg;
        }
    }

    /** Computes channel colors including pulses for rendering, and group pulse overlays. */
    public void computeRenderColors() {
        System.arraycopy(chCur, 0, chRender, 0, chRender.length);
        for (int k = 0; k < actions.size(); k++) {
            Action a = actions.get(k);
            if (a.type != Action.PULSE) continue;
            float amt = a.pulseAmount();
            if (a.pulseGroup) {
                if (amt > gPulseAmt[a.group]) { gPulseAmt[a.group] = amt; gPulseColor[a.group] = a.colorTo; }
            } else {
                chRender[a.channel] = lerpColor(chRender[a.channel], a.colorTo, amt);
            }
        }
    }

    /** Must be called after drawing to reset per-frame group pulse amounts. */
    public void clearGroupPulses() {
        for (int k = 0; k < actions.size(); k++) {
            Action a = actions.get(k);
            if (a.type == Action.PULSE && a.pulseGroup) gPulseAmt[a.group] = 0;
        }
    }

    public float progress() {
        if (endX <= 0) return 0;
        return Math.max(0, Math.min(1, p1.x / endX));
    }

    public Player[] players() {
        return p2 != null && dual ? new Player[]{p1, p2} : new Player[]{p1};
    }

    // ------------------------------------------------------------------ snapshots

    public static final class Snapshot {
        float[] ox, oy, orot, gAlpha;
        byte[] used;
        boolean[] gOn;
        int[] chCur;
        ArrayList<Action> actions;
        Player p1, p2;
        boolean dual, mirror, bounded, in0, in1;
        float floorY, ceilY, time;
        public float x, y;
    }

    public Snapshot snapshot() {
        Snapshot s = new Snapshot();
        s.ox = ox.clone(); s.oy = oy.clone(); s.orot = orot.clone();
        s.used = used.clone();
        s.gAlpha = gAlpha.clone();
        s.gOn = gOn.clone();
        s.chCur = chCur.clone();
        s.actions = new ArrayList<Action>(actions.size());
        for (Action a : actions) s.actions.add(a.copy());
        s.p1 = p1.copy();
        s.p2 = p2 == null ? null : p2.copy();
        s.dual = dual; s.mirror = mirror; s.bounded = bounded; s.in0 = in0; s.in1 = in1;
        s.floorY = floorY; s.ceilY = ceilY; s.time = time;
        s.x = p1.x; s.y = p1.y;
        return s;
    }

    /** Restores a practice checkpoint; coins collected in this attempt are kept. */
    public void restore(Snapshot s) { restore(s, true); }

    /** keepCoins=false gives an exact restore (including input state), used by tooling. */
    public void restore(Snapshot s, boolean keepCoins) {
        System.arraycopy(s.ox, 0, ox, 0, n);
        System.arraycopy(s.oy, 0, oy, 0, n);
        System.arraycopy(s.orot, 0, orot, 0, n);
        for (int i = 0; i < n; i++) {
            if (keepCoins && def[i].kind == ObjDef.COIN) used[i] = (byte) (used[i] | s.used[i]);
            else used[i] = s.used[i];
        }
        System.arraycopy(s.gAlpha, 0, gAlpha, 0, gAlpha.length);
        System.arraycopy(s.gOn, 0, gOn, 0, gOn.length);
        System.arraycopy(s.chCur, 0, chCur, 0, chCur.length);
        actions = new ArrayList<Action>(s.actions.size());
        for (Action a : s.actions) actions.add(a.copy());
        p1 = s.p1.copy();
        p2 = s.p2 == null ? null : s.p2.copy();
        dual = s.dual; mirror = s.mirror; bounded = s.bounded;
        floorY = s.floorY; ceilY = s.ceilY; time = s.time;
        dead = false;
        complete = false;
        p1.dead = false;
        p1.px = p1.x; p1.py = p1.y;
        if (p2 != null) { p2.dead = false; p2.px = p2.x; p2.py = p2.y; }
        in0 = s.in0;
        in1 = s.in1;
        if (keepCoins) {
            // practice restore: input state starts fresh
            in0 = in1 = false;
            p1.holding = false;
            p1.buffered = false;
            if (p2 != null) { p2.holding = false; p2.buffered = false; }
        }
        for (int i = 0; i < n; i++) { mvx[i] = 0; mvy[i] = 0; }
        movedCount = 0;
    }

    public boolean coinCollected(int coin) {
        for (int i = 0; i < n; i++) if (def[i].kind == ObjDef.COIN && coinNum[i] == coin) return (used[i] & 3) != 0;
        return false;
    }
}
