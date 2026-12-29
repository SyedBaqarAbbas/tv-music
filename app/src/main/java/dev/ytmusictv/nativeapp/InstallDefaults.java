package dev.ytmusictv.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;

/** Remember which defaults applied before either the TV activity or the player saves anything. */
public final class InstallDefaults {
    private static final String KEY = "sleekDefaults";

    private InstallDefaults() {}

    public static synchronized boolean useSleekDefaults(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
        if (!prefs.contains(KEY)) {
            // Older installs can have a queue even when the appearance editor was never opened.
            boolean fresh = prefs.getAll().isEmpty() && !context
                    .getSharedPreferences("native_playback", Context.MODE_PRIVATE).contains("checkpoint");
            prefs.edit().putBoolean(KEY, fresh).apply();
        }
        return prefs.getBoolean(KEY, false);
    }
}
