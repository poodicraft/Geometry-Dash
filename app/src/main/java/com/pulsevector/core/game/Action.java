package com.pulsevector.core.game;

/** A running trigger effect. Mutable, copyable for checkpoints. */
public final class Action {
    public static final int MOVE = 0, ROTATE = 1, ALPHA = 2, COLOR = 3, PULSE = 4, SPAWN = 5, SHAKE = 6;

    public int type;
    public int group, centerGroup, channel;
    public float dx, dy, deg;
    public float from, to;
    public int colorFrom, colorTo;
    public float dur, t, done; // done = eased progress already applied
    public int ease;
    public float fadeIn, hold, fadeOut;
    public boolean pulseGroup;
    public boolean finished;

    public Action copy() {
        Action a = new Action();
        a.type = type; a.group = group; a.centerGroup = centerGroup; a.channel = channel;
        a.dx = dx; a.dy = dy; a.deg = deg; a.from = from; a.to = to; a.colorFrom = colorFrom; a.colorTo = colorTo;
        a.dur = dur; a.t = t; a.done = done; a.ease = ease; a.fadeIn = fadeIn; a.hold = hold; a.fadeOut = fadeOut;
        a.pulseGroup = pulseGroup; a.finished = finished;
        return a;
    }

    /** Pulse intensity in [0,1] at current time. */
    public float pulseAmount() {
        if (t < fadeIn) return fadeIn <= 0 ? 1 : t / fadeIn;
        if (t < fadeIn + hold) return 1;
        float o = t - fadeIn - hold;
        if (fadeOut <= 0) return 0;
        return Math.max(0, 1 - o / fadeOut);
    }
}
