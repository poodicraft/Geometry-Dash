package com.pulsevector.core.game;

/** Player physics state. All units are blocks and seconds. */
public final class Player {
    // ---- physics constants ----
    public static final float CUBE_GRAVITY = 86f, CUBE_JUMP = 19.6f, CUBE_TERMINAL = 26f;
    public static final float MINI_JUMP_FACTOR = 0.8f;
    public static final float SHIP_UP = 58f, SHIP_DOWN = 50f, SHIP_MAX = 10.5f;
    public static final float BALL_GRAVITY = 66f, BALL_FLIP_V = 5f, BALL_TERMINAL = 22f;
    public static final float UFO_GRAVITY = 52f, UFO_JUMP = 13f, UFO_TERMINAL = 16f;
    public static final float ROBOT_JUMP = 10.5f, ROBOT_BOOST_TIME = 0.24f;
    public static final float SWING_GRAVITY = 46f, SWING_MAX = 11f;
    public static final float ORB_JUMP = 19.6f, PAD_JUMP = 27f;

    public float x, y, vx, vy;
    public float px, py;              // previous tick position (render interpolation)
    public float prot;
    public int mode;
    public boolean flipped;
    public boolean mini;
    public int speed = 1;
    public int dir = 1;
    public boolean grounded, wasGrounded;
    public int groundObj = -1;
    public float rot;                 // visual rotation, degrees clockwise
    public float groundAngle;         // slope angle when grounded on a slope
    public boolean dead;
    public boolean holding, buffered;
    public boolean robotBoosting;
    public float robotBoostT;
    public boolean dashing;
    public float dashVy;
    public float moveInput;           // platformer: -1, 0, 1
    public boolean facingLeft;
    public boolean isSecond;
    public float animT;               // walking animation time (robot/spider)
    public float airTime;

    public Player copy() {
        Player p = new Player();
        p.x = x; p.y = y; p.vx = vx; p.vy = vy; p.px = px; p.py = py; p.prot = prot; p.mode = mode; p.flipped = flipped;
        p.mini = mini; p.speed = speed; p.dir = dir; p.grounded = grounded; p.wasGrounded = wasGrounded;
        p.groundObj = groundObj; p.rot = rot; p.groundAngle = groundAngle; p.dead = dead; p.holding = holding;
        p.buffered = buffered; p.robotBoosting = robotBoosting; p.robotBoostT = robotBoostT; p.dashing = dashing;
        p.dashVy = dashVy; p.moveInput = moveInput; p.facingLeft = facingLeft; p.isSecond = isSecond; p.animT = animT;
        p.airTime = airTime;
        return p;
    }

    public float size() { return mini ? 0.6f : 1f; }

    /** Collision box half size. Wave has a reduced box. */
    public float half() {
        float s = size();
        if (mode == Objs.WAVE) return s * 0.22f;
        if (mode == Objs.SHIP || mode == Objs.SWING) return s * 0.42f;
        return s * 0.5f;
    }

    /** Inner (lethal) box half size used against solids. */
    public float innerHalf() {
        if (mode == Objs.WAVE) return half();
        return size() * 0.17f;
    }

    public float up() { return flipped ? -1f : 1f; }

    public float hSpeed() { return Objs.SPEEDS[speed]; }

    public boolean canTouchCeiling() {
        return mode != Objs.CUBE && mode != Objs.ROBOT;
    }

    public static boolean boundedMode(int mode) {
        return mode == Objs.SHIP || mode == Objs.UFO || mode == Objs.WAVE || mode == Objs.SWING || mode == Objs.BALL || mode == Objs.SPIDER;
    }

    public static float boundHeight(int mode) {
        return (mode == Objs.BALL || mode == Objs.SPIDER) ? 8f : 10f;
    }

    /** Velocity multiplier for jump orbs/pads in each mode (0 = no effect). */
    public float orbFactor() {
        switch (mode) {
            case Objs.SHIP: return 0.48f;
            case Objs.BALL: return 0.72f;
            case Objs.UFO: return 0.66f;
            case Objs.WAVE: return 0f;
            case Objs.ROBOT: return 0.92f;
            case Objs.SWING: return 0.62f;
            default: return 1f;
        }
    }

    public float jumpVelocity() {
        float j;
        switch (mode) {
            case Objs.UFO: j = UFO_JUMP; break;
            case Objs.ROBOT: j = ROBOT_JUMP; break;
            default: j = CUBE_JUMP; break;
        }
        return mini ? j * MINI_JUMP_FACTOR : j;
    }

    public float gravity() {
        float g;
        switch (mode) {
            case Objs.SHIP: g = SHIP_DOWN; break;
            case Objs.BALL: g = BALL_GRAVITY; break;
            case Objs.UFO: g = UFO_GRAVITY; break;
            case Objs.SWING: g = SWING_GRAVITY; break;
            case Objs.WAVE: g = 0; break;
            default: g = CUBE_GRAVITY; break;
        }
        return g;
    }

    public float terminal() {
        float t;
        switch (mode) {
            case Objs.SHIP: t = SHIP_MAX * (mini ? 1.2f : 1f); break;
            case Objs.BALL: t = BALL_TERMINAL; break;
            case Objs.UFO: t = UFO_TERMINAL; break;
            case Objs.SWING: t = SWING_MAX * (mini ? 1.15f : 1f); break;
            default: t = CUBE_TERMINAL; break;
        }
        return t;
    }
}
