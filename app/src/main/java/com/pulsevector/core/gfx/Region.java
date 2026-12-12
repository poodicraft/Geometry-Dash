package com.pulsevector.core.gfx;

/** A rectangular sub-image of an atlas page. */
public final class Region {
    public final String name;
    public final int page;
    public final float u0, v0, u1, v1;
    public final int w, h;

    public Region(String name, int page, float u0, float v0, float u1, float v1, int w, int h) {
        this.name = name; this.page = page;
        this.u0 = u0; this.v0 = v0; this.u1 = u1; this.v1 = v1;
        this.w = w; this.h = h;
    }
}
