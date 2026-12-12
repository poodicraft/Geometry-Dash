package com.pulsevector.desktop;

import com.pulsevector.core.gfx.RenderBackend;

import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.BufferedOutputStream;

/** Wraps a backend and records one frame's draw calls (for replay in WebGL). */
public final class RecordBackend implements RenderBackend {
    private final RenderBackend inner;
    public boolean recording;
    private DataOutputStream out;

    public RecordBackend(RenderBackend inner) { this.inner = inner; }

    public void startRecording(String path) throws Exception {
        out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(path)));
        recording = true;
    }

    public void beginFrame(int w, int h, int clear) {
        inner.beginFrame(w, h, clear);
        if (recording) try { out.writeInt(0); out.writeInt(w); out.writeInt(h); out.writeInt(clear); } catch (Exception e) { throw new RuntimeException(e); }
    }

    public void drawQuads(int page, int blend, int[] v, int n) {
        inner.drawQuads(page, blend, v, n);
        if (recording) try {
            out.writeInt(1); out.writeInt(page); out.writeInt(blend); out.writeInt(n);
            for (int i = 0; i < n * INTS_PER_QUAD; i++) out.writeInt(Integer.reverseBytes(v[i]));
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public void setClip(int x, int y, int w, int h) {
        inner.setClip(x, y, w, h);
        if (recording) try { out.writeInt(2); out.writeInt(x); out.writeInt(y); out.writeInt(w); out.writeInt(h); } catch (Exception e) { throw new RuntimeException(e); }
    }

    public void endFrame() {
        inner.endFrame();
        if (recording) try { out.writeInt(3); out.close(); recording = false; } catch (Exception e) { throw new RuntimeException(e); }
    }
}
