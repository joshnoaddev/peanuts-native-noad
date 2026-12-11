package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The launcher's own crashes, told to the player: the game's process has its exit record (ExitWatch), the launcher had nothing, and a crash ended in
 * Android's "keeps stopping" with no cause to report. The uncaught exception's stack is kept in the app's own files (launcher-crash.txt: the app's version,
 * the thread, the stack, nothing else) and shown once when the app comes back, with Copy, so it can be sent. Only the launcher's process (ThemeStart's own)
 */
final class CrashNote {
    private CrashNote() {}

    private static File file(Context c) { return new File(c.getFilesDir(), "launcher-crash.txt"); }

    /** ThemeStart, the launcher's process: the handler before Android's, and the note shown on the next screen that comes up */
    static void start(Application app) {
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter w = new StringWriter();
                e.printStackTrace(new PrintWriter(w));
                String text = "Peanuts " + dev.nxnative.android.BuildConfig.VERSION_NAME + "\nthread: " + t.getName() + "\n\n" + w;
                try (FileOutputStream o = new FileOutputStream(file(app))) { o.write(text.getBytes(StandardCharsets.UTF_8)); }
            } catch (Throwable ignored) {
                // nothing written: Android's dialog as before
            } finally {
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity a) { show(a); }
            @Override public void onActivityCreated(Activity a, Bundle saved) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    private static void show(Activity a) {
        File f = file(a);
        if (!f.isFile()) return;
        String text;
        try { text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }
        catch (Exception e) { text = null; }
        f.delete();   // once
        if (text == null || text.isEmpty()) return;
        String note = text;
        TextView body = new TextView(a);
        body.setText(note);
        body.setTextIsSelectable(true);
        body.setTextSize(12);
        body.setTypeface(android.graphics.Typeface.MONOSPACE);
        int p = PUi.dp(a, 20);
        body.setPadding(p, PUi.dp(a, 8), p, PUi.dp(a, 8));
        ScrollView scroll = new ScrollView(a);
        scroll.addView(body);
        a.getWindow().getDecorView().post(() -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            new AlertDialog.Builder(a)
                    .setTitle("The app stopped last time")
                    .setView(scroll)
                    .setPositiveButton("OK", null)
                    .setNeutralButton("Copy", (d, w) -> {
                        ClipboardManager cm = a.getSystemService(ClipboardManager.class);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Peanuts crash", note));
                    })
                    .show();
        });
    }
}
