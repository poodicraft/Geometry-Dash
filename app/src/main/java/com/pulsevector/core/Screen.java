package com.pulsevector.core;

import com.pulsevector.core.ui.Ui;

/** Base class for all screens. */
public abstract class Screen {
    protected final Game g;
    protected final Ui ui;

    protected Screen(Game g) {
        this.g = g;
        this.ui = g.ui;
    }

    public void show() {}

    public void hide() {}

    /** Called every frame; draw and handle UI here. */
    public abstract void frame(float dt);

    /** Raw touch events (in UI units). Return true to stop default UI handling. */
    public boolean touch(int action, int pointer, float x, float y, long timeNanos) { return false; }

    public void back() {}

    public void pause() {}

    /** Whether the screen draws its own background (otherwise the menu background is drawn). */
    public boolean ownBackground() { return false; }

    public static final int DOWN = 0, MOVE = 1, UP = 2, CANCEL = 3;
}
