package com.pulsevector.android;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.util.Log;

import com.pulsevector.core.gfx.RenderBackend;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;

/** OpenGL ES 2.0 implementation of the engine's quad renderer (premultiplied alpha). */
public final class GLBackend implements RenderBackend {
    private static final String TAG = "PulseVector";
    private static final int MAX_QUADS = 8192;

    private static final String VS =
            "uniform vec2 uInvScreen;\n" +
            "attribute vec2 aPos;\n" +
            "attribute vec2 aUV;\n" +
            "attribute vec4 aCol;\n" +
            "varying vec2 vUV;\n" +
            "varying vec4 vCol;\n" +
            "void main() {\n" +
            "  vUV = aUV;\n" +
            "  vCol = aCol;\n" +
            "  gl_Position = vec4(aPos * uInvScreen * 2.0 - 1.0, 0.0, 1.0);\n" +
            "}\n";
    private static final String FS =
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "varying vec2 vUV;\n" +
            "varying vec4 vCol;\n" +
            "void main() {\n" +
            "  gl_FragColor = texture2D(uTex, vUV) * vCol;\n" +
            "}\n";

    private int program, uInvScreen, uTex, aPos, aUV, aCol;
    private int vbo, ibo;
    private int[] textures;
    private final IntBuffer vertBuf;
    private int width, height;
    private int curBlend = -1;
    private int curPage = -1;
    private boolean scissor;

    public GLBackend() {
        vertBuf = ByteBuffer.allocateDirect(MAX_QUADS * INTS_PER_QUAD * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
    }

    /** Creates GL objects; call from onSurfaceCreated (also after context loss). */
    public void create(AssetManager assets, String[] pageFiles) {
        program = link(compile(GLES20.GL_VERTEX_SHADER, VS), compile(GLES20.GL_FRAGMENT_SHADER, FS));
        uInvScreen = GLES20.glGetUniformLocation(program, "uInvScreen");
        uTex = GLES20.glGetUniformLocation(program, "uTex");
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aUV = GLES20.glGetAttribLocation(program, "aUV");
        aCol = GLES20.glGetAttribLocation(program, "aCol");
        int[] ids = new int[2];
        GLES20.glGenBuffers(2, ids, 0);
        vbo = ids[0];
        ibo = ids[1];
        ShortBuffer idx = ByteBuffer.allocateDirect(MAX_QUADS * 6 * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        for (int q = 0; q < MAX_QUADS; q++) {
            int v = q * 4;
            idx.put((short) v).put((short) (v + 1)).put((short) (v + 2));
            idx.put((short) v).put((short) (v + 2)).put((short) (v + 3));
        }
        idx.flip();
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, MAX_QUADS * 6 * 2, idx, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, MAX_QUADS * INTS_PER_QUAD * 4, null, GLES20.GL_STREAM_DRAW);

        textures = new int[pageFiles.length];
        GLES20.glGenTextures(pageFiles.length, textures, 0);
        for (int i = 0; i < pageFiles.length; i++) loadTexture(assets, pageFiles[i], textures[i]);

        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glDisable(GLES20.GL_DITHER);
        GLES20.glEnable(GLES20.GL_BLEND);
        curBlend = -1;
        curPage = -1;
    }

    private void loadTexture(AssetManager assets, String file, int tex) {
        Bitmap bmp = null;
        try {
            InputStream in = assets.open(file);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            o.inScaled = false;
            bmp = BitmapFactory.decodeStream(in, null, o);
            in.close();
        } catch (Exception e) {
            Log.e(TAG, "texture " + file, e);
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        if (bmp != null) {
            // Android bitmaps are premultiplied; GLUtils uploads them as-is, matching our blend modes.
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
            boolean pot = (bmp.getWidth() & (bmp.getWidth() - 1)) == 0 && (bmp.getHeight() & (bmp.getHeight() - 1)) == 0;
            if (pot) {
                GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR);
            } else {
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            }
            bmp.recycle();
        } else {
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        }
    }

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e(TAG, "shader: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }

    private static int link(int vs, int fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs);
        GLES20.glAttachShader(p, fs);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) Log.e(TAG, "link: " + GLES20.glGetProgramInfoLog(p));
        return p;
    }

    @Override
    public void beginFrame(int w, int h, int clear) {
        width = w;
        height = h;
        GLES20.glViewport(0, 0, w, h);
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
        scissor = false;
        float a = (clear >>> 24) / 255f;
        GLES20.glClearColor(((clear >> 16) & 255) / 255f * a, ((clear >> 8) & 255) / 255f * a, (clear & 255) / 255f * a, a);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glUniform2f(uInvScreen, 1f / w, 1f / h);
        GLES20.glUniform1i(uTex, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        int stride = INTS_PER_VERTEX * 4;
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glEnableVertexAttribArray(aUV);
        GLES20.glEnableVertexAttribArray(aCol);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, stride, 0);
        GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, stride, 8);
        GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_UNSIGNED_BYTE, true, stride, 16);
        curBlend = -1;
        curPage = -1;
    }

    @Override
    public void setClip(int x, int y, int w, int h) {
        if (w < 0) {
            if (scissor) GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
            scissor = false;
            return;
        }
        if (!scissor) GLES20.glEnable(GLES20.GL_SCISSOR_TEST);
        scissor = true;
        GLES20.glScissor(x, y, Math.max(0, w), Math.max(0, h));
    }

    @Override
    public void drawQuads(int page, int blend, int[] verts, int quadCount) {
        if (quadCount <= 0) return;
        if (page != curPage) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[Math.max(0, Math.min(textures.length - 1, page))]);
            curPage = page;
        }
        if (blend != curBlend) {
            if (blend == BLEND_ADD) GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
            else GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            curBlend = blend;
        }
        int n = quadCount * INTS_PER_QUAD;
        vertBuf.clear();
        vertBuf.put(verts, 0, n);
        vertBuf.flip();
        // orphan the buffer so the driver need not wait for the previous draw
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, MAX_QUADS * INTS_PER_QUAD * 4, null, GLES20.GL_STREAM_DRAW);
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, n * 4, vertBuf);
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, quadCount * 6, GLES20.GL_UNSIGNED_SHORT, 0);
    }

    @Override
    public void endFrame() { }
}
