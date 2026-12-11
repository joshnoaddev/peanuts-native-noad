package dev.peanuts.ui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;

import dev.nxnative.android.R;

/**
 * The shell cracking in Console mode's intro (ConsoleIntro): a short clip of two cracks (res/raw/peanut_crack, the small one at {@link #FIRST_MS}, the big
 * one as the shell opens about a quarter of a second later). Loaded as the intro begins, played once, let go after. Like a console's start-up sound it
 * plays at the media volume, and never when the phone is set to silent or vibrate. Main thread only.
 */
final class CrackSound {
    private CrackSound() {}

    /** Where the first crack falls in the clip, ms: the intro starts it this much before its own crack */
    static final int FIRST_MS = 46;

    private static SoundPool pool;
    private static int id;
    private static boolean loaded;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final Runnable RELEASE = CrackSound::release;

    /** Loads the clip ahead of its moment (the intro's start); false when nothing will play (silent, vibrate, no sound) */
    static boolean prepare(Context c) {
        release();
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am == null || am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return false;
        try {
            pool = new SoundPool.Builder().setMaxStreams(1)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .build();
            pool.setOnLoadCompleteListener((p, sample, status) -> loaded = status == 0 && p == pool);
            id = pool.load(c.getApplicationContext(), R.raw.peanut_crack, 1);
        } catch (RuntimeException e) {
            release();
            return false;
        }
        UI.postDelayed(RELEASE, 6000);   // never left holding it (the intro cut short)
        return true;
    }

    /** The cracks now; false when the clip was not ready (the intro's haptics play their own tones then) */
    static boolean play() {
        if (pool == null || !loaded) return false;
        boolean ok = pool.play(id, 1f, 1f, 1, 0, 1f) != 0;
        UI.removeCallbacks(RELEASE);
        UI.postDelayed(RELEASE, 1500);   // the clip is 0.65 s
        return ok;
    }

    static void release() {
        UI.removeCallbacks(RELEASE);
        if (pool != null) { try { pool.release(); } catch (RuntimeException ignored) { /* already gone */ } }
        pool = null;
        loaded = false;
    }
}
