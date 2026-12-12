package com.pulsevector.core.gfx;

/**
 * Platform renderer. Receives batches of textured, colored quads in screen pixel
 * coordinates (origin bottom-left, y up). Vertex layout per vertex: x, y, u, v as raw
 * float bits, then a packed premultiplied color (A<<24|B<<16|G<<8|R).
 */
public interface RenderBackend {
    int BLEND_NORMAL = 0;
    int BLEND_ADD = 1;
    int INTS_PER_VERTEX = 5;
    int INTS_PER_QUAD = 20;

    void beginFrame(int width, int height, int clearArgb);

    void drawQuads(int page, int blend, int[] verts, int quadCount);

    /** Restricts drawing to a pixel rectangle (origin bottom-left); w < 0 disables clipping. */
    void setClip(int x, int y, int w, int h);

    void endFrame();
}
