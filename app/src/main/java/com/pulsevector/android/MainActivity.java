package com.pulsevector.android;

import android.app.Activity;
import android.content.Context;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.gfx.Atlas;
import com.pulsevector.core.gfx.Font;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** The single activity: a fullscreen landscape GL surface driving the engine. */
public final class MainActivity extends Activity {
    private GameView view;
    private Game game;
    private AndroidPlatform platform;
    private AudioOut audio;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        allowCutout(getWindow());
        platform = new AndroidPlatform(this);
        game = new Game(platform, 44100);
        audio = new AudioOut(game.mixer);
        view = new GameView(this);
        platform.setView(view);
        setContentView(view);
        hideSystemUi(this);
    }

    /** Draw behind display cutouts in landscape (API 28+, set reflectively to keep minSdk low). */
    private static void allowCutout(Window w) {
        if (Build.VERSION.SDK_INT < 28) return;
        try {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.getClass().getField("layoutInDisplayCutoutMode").setInt(lp, 1); // SHORT_EDGES
            w.setAttributes(lp);
        } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    static void hideSystemUi(Activity a) {
        View d = a.getWindow().getDecorView();
        d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUi(this);
            platform.refreshClipboard();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUi(this);
        view.onResume();
        audio.start();
        view.queueEvent(new Runnable() { public void run() { game.resume(); } });
    }

    @Override
    protected void onPause() {
        // pause the game (saves progress) before the GL thread stops
        final Object lock = new Object();
        final boolean[] done = {false};
        view.queueEvent(new Runnable() {
            public void run() {
                game.pause();
                synchronized (lock) { done[0] = true; lock.notifyAll(); }
            }
        });
        synchronized (lock) {
            long end = SystemClock.uptimeMillis() + 400;
            while (!done[0] && SystemClock.uptimeMillis() < end) {
                try { lock.wait(50); } catch (InterruptedException ignored) { }
            }
        }
        view.onPause();
        audio.stop();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        view.queueEvent(new Runnable() { public void run() { game.back(); } });
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (e.getRepeatCount() == 0) onBackPressed();
            return true;
        }
        final int k = keyCode(code);
        if (k >= 0) {
            if (e.getRepeatCount() == 0) view.queueEvent(new Runnable() { public void run() { game.key(true, k); } });
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        final int k = keyCode(code);
        if (k >= 0) {
            view.queueEvent(new Runnable() { public void run() { game.key(false, k); } });
            return true;
        }
        return super.onKeyUp(code, e);
    }

    private static int keyCode(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_A: return 1;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_D: return 2;
            case KeyEvent.KEYCODE_SPACE: case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_W:
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                return 0;
            default: return -1;
        }
    }

    /** GL surface + renderer. Touches are forwarded to the GL thread with their real timestamps. */
    final class GameView extends GLSurfaceView implements GLSurfaceView.Renderer {
        private long lastNanos;
        private GLBackend backend;

        GameView(Context c) {
            super(c);
            setEGLContextClientVersion(2);
            setEGLConfigChooser(8, 8, 8, 0, 0, 0);
            setPreserveEGLContextOnPause(true);
            setRenderer(this);
            setRenderMode(RENDERMODE_CONTINUOUSLY);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setKeepScreenOn(true);
        }

        @Override
        public void onSurfaceCreated(GL10 unused, EGLConfig config) {
            String idx = platform.readAsset("atlas.txt");
            Atlas atlas = new Atlas(idx);
            Font font = new Font(platform.readAsset("font.txt"), atlas.pageW, atlas.pageH);
            backend = new GLBackend();
            backend.create(getAssets(), atlas.pageFiles);
            game.init(backend, atlas, font);
            lastNanos = System.nanoTime();
        }

        @Override
        public void onSurfaceChanged(GL10 unused, int w, int h) {
            game.resize(w, h);
        }

        @Override
        public void onDrawFrame(GL10 unused) {
            long now = System.nanoTime();
            float dt = (now - lastNanos) / 1e9f;
            lastNanos = now;
            game.frame(dt);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            final int action = e.getActionMasked();
            // convert the event's uptime timestamp to the System.nanoTime clock used by the game
            final long nanos = System.nanoTime() - (SystemClock.uptimeMillis() - e.getEventTime()) * 1000000L;
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    int i = e.getActionIndex();
                    send(Screen.DOWN, e.getPointerId(i), e.getX(i), e.getY(i), nanos);
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP: {
                    int i = e.getActionIndex();
                    send(Screen.UP, e.getPointerId(i), e.getX(i), e.getY(i), nanos);
                    break;
                }
                case MotionEvent.ACTION_MOVE:
                    for (int i = 0; i < e.getPointerCount(); i++) send(Screen.MOVE, e.getPointerId(i), e.getX(i), e.getY(i), nanos);
                    break;
                case MotionEvent.ACTION_CANCEL:
                    for (int i = 0; i < e.getPointerCount(); i++) send(Screen.CANCEL, e.getPointerId(i), e.getX(i), e.getY(i), nanos);
                    break;
                default:
                    break;
            }
            return true;
        }

        private void send(final int a, final int id, final float x, final float y, final long t) {
            queueEvent(new Runnable() {
                public void run() { game.touch(a, id, x, y, t); }
            });
        }
    }
}
