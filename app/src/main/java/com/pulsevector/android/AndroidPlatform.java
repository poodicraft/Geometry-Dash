package com.pulsevector.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.opengl.GLSurfaceView;
import android.os.Vibrator;
import android.text.InputFilter;
import android.view.WindowManager;
import android.widget.EditText;

import com.pulsevector.core.Platform;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;

/** Android services: assets, private files, dialogs, vibration, clipboard. */
public final class AndroidPlatform implements Platform {
    private final Activity activity;
    private GLSurfaceView view;

    public AndroidPlatform(Activity activity) { this.activity = activity; }

    public void setView(GLSurfaceView v) { view = v; }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
        in.close();
        return new String(out.toByteArray(), "UTF-8");
    }

    @Override
    public String readAsset(String path) {
        try {
            return readAll(activity.getAssets().open(path));
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public String readFile(String name) {
        try {
            File f = new File(activity.getFilesDir(), name);
            if (!f.exists()) return null;
            return readAll(new FileInputStream(f));
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean writeFile(String name, String content) {
        try {
            File dir = activity.getFilesDir();
            File tmp = new File(dir, name + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(content.getBytes("UTF-8"));
            out.getFD().sync();
            out.close();
            File dst = new File(dir, name);
            return tmp.renameTo(dst);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean deleteFile(String name) {
        return new File(activity.getFilesDir(), name).delete();
    }

    @Override
    public String[] listFiles(String prefix) {
        ArrayList<String> out = new ArrayList<String>();
        String[] all = activity.getFilesDir().list();
        if (all != null) for (String s : all) if (s.startsWith(prefix) && !s.endsWith(".tmp")) out.add(s);
        return out.toArray(new String[out.size()]);
    }

    @Override
    public void requestText(final String title, final String initial, final int maxLen, final TextCallback cb) {
        activity.runOnUiThread(new Runnable() {
            public void run() {
                final EditText input = new EditText(activity);
                input.setSingleLine(maxLen <= 200);
                input.setText(initial == null ? "" : initial);
                input.setSelection(input.getText().length());
                if (maxLen > 0) input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
                AlertDialog d = new AlertDialog.Builder(activity)
                        .setTitle(title)
                        .setView(input)
                        .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dialog, int which) {
                                final String text = input.getText().toString();
                                post(new Runnable() { public void run() { cb.onText(text); } });
                                MainActivity.hideSystemUi(activity);
                            }
                        })
                        .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dialog, int which) {
                                MainActivity.hideSystemUi(activity);
                            }
                        })
                        .create();
                d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
                d.show();
            }
        });
    }

    private void post(Runnable r) {
        if (view != null) view.queueEvent(r);
    }

    @Override
    public void vibrate(int ms) {
        try {
            Vibrator v = (Vibrator) activity.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(ms);
        } catch (Exception ignored) { }
    }

    @Override
    public void exit() {
        activity.runOnUiThread(new Runnable() {
            public void run() { activity.finish(); }
        });
    }

    @Override
    public void copyToClipboard(final String text) {
        activity.runOnUiThread(new Runnable() {
            public void run() {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Pulse Vector level", text));
            }
        });
    }

    /** Clipboard is read on the UI thread and cached (game thread cannot touch it directly). */
    private volatile String clipCache;

    public void refreshClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(activity);
                clipCache = t == null ? null : t.toString();
            }
        } catch (Exception ignored) { }
    }

    @Override
    public String readClipboard() {
        return clipCache;
    }
}
