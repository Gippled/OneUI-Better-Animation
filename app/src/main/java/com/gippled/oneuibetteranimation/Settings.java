package com.gippled.oneuibetteranimation;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

final class Settings {
    static final String PREFS_NAME = "animation_settings";
    static final String KEY_STIFFNESS = "stiffness";
    static final String KEY_DAMPING = "damping_ratio";
    static final String KEY_BLUR = "blur_dp";
    static final String KEY_TRANSITION_LOGGING = "transition_logging";
    static final String KEY_CENTER_CARD_TRANSITION = "center_card_transition";
    static final String KEY_QS_EXPANSION_ANIMATION = "qs_expansion_animation";

    static final float DEFAULT_STIFFNESS = 200f;
    static final float DEFAULT_DAMPING = 0.60f;
    static final float DEFAULT_BLUR_DP = 28f;

    private Settings() {}

    static SharedPreferences open(Context context) {
        try {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (SecurityException exception) {
            Log.i("OneUIBetterAnimation",
                    "World-readable preferences are blocked; using the read-only settings provider",
                    exception);
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    static float stiffness(SharedPreferences prefs) {
        return clamp(prefs.getFloat(KEY_STIFFNESS, DEFAULT_STIFFNESS),
                DEFAULT_STIFFNESS, 80f, 500f);
    }

    static float damping(SharedPreferences prefs) {
        return clamp(prefs.getFloat(KEY_DAMPING, DEFAULT_DAMPING),
                DEFAULT_DAMPING, 0.35f, 1f);
    }

    static float blurDp(SharedPreferences prefs) {
        return clamp(prefs.getFloat(KEY_BLUR, DEFAULT_BLUR_DP), DEFAULT_BLUR_DP, 0f, 40f);
    }

    static boolean transitionLogging(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_TRANSITION_LOGGING, false);
    }

    static boolean centerCardTransition(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_CENTER_CARD_TRANSITION, true);
    }

    static boolean qsExpansionAnimation(SharedPreferences prefs) {
        return prefs.getBoolean(KEY_QS_EXPANSION_ANIMATION, true);
    }

    private static float clamp(float value, float fallback, float min, float max) {
        if (!Float.isFinite(value)) return fallback;
        return Math.max(min, Math.min(max, value));
    }
}
