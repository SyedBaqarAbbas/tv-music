package dev.ytmusictv.nativeapp.ui;

import android.content.Context;
import android.content.SharedPreferences;
import dev.ytmusictv.nativeapp.InstallDefaults;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** TV-local palette library. Font and size are independent of the selected palette. */
final class ThemeStore {
    private static final String PREFIX = "custom.";
    private final SharedPreferences prefs;
    private final boolean sleekDefaults;

    ThemeStore(Context context) {
        sleekDefaults = InstallDefaults.useSleekDefaults(context);
        prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    List<TvTheme> themes() {
        List<TvTheme> saved = new ArrayList<>();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (!entry.getKey().startsWith(PREFIX) || !(entry.getValue() instanceof String)) continue;
            String name = entry.getKey().substring(PREFIX.length());
            String[] fields = ((String) entry.getValue()).split(",");
            if (fields.length != 5 || name.isEmpty()) continue;
            try {
                int[] colors = new int[5];
                for (int i = 0; i < colors.length; i++) colors[i] = TvTheme.parseHex(fields[i]);
                saved.add(TvTheme.custom(name, colors));
            } catch (IllegalArgumentException ignored) {
                // A damaged entry should never prevent the other palettes from loading.
            }
        }
        saved.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        saved.addAll(0, Arrays.asList(TvTheme.JADE, TvTheme.IRIS, TvTheme.EMBER));
        return saved;
    }

    TvTheme active() {
        // Dynamic is a mode. A saved custom palette may already have the same name.
        if (prefs.getBoolean("albumColors", sleekDefaults && !prefs.contains("palette"))) return TvTheme.DYNAMIC;
        String name = prefs.getString("palette", "");
        for (TvTheme theme : themes()) if (theme.name.equals(name)) return theme;
        return TvTheme.JADE;
    }

    TvTheme.Face face() {
        try { return TvTheme.Face.valueOf(prefs.getString("face", sleekDefaults ? "INTER" : "SPACE")); }
        catch (IllegalArgumentException e) { return TvTheme.Face.SPACE; }
    }

    boolean large() { return prefs.getBoolean("large", true); }

    boolean sleek() { return prefs.getBoolean("sleek", sleekDefaults); }

    boolean quietButtons() { return prefs.getBoolean("quietButtons", sleekDefaults); }

    void setQuietButtons(boolean enabled) { prefs.edit().putBoolean("quietButtons", enabled).apply(); }

    void setSleek(boolean enabled) { prefs.edit().putBoolean("sleek", enabled).apply(); }

    void select(TvTheme theme, TvTheme.Face face, boolean large) {
        selection(theme, face, large).apply();
    }

    private SharedPreferences.Editor selection(TvTheme theme, TvTheme.Face face, boolean large) {
        SharedPreferences.Editor edit = prefs.edit().putString("face", face.name()).putBoolean("large", large)
                .putBoolean("albumColors", theme == TvTheme.DYNAMIC);
        return theme == TvTheme.DYNAMIC ? edit.remove("palette") : edit.putString("palette", theme.name);
    }

    void save(String name, int[] roles, TvTheme.Face face, boolean large, TvTheme updating) {
        name = name.trim();
        if (name.isEmpty()) throw new IllegalArgumentException("Enter a name for your theme.");
        if (updating != null && (updating.builtIn() || !updating.name.equals(name))) {
            throw new IllegalArgumentException("Only the selected custom theme can be updated.");
        }
        if (updating == null) {
            for (TvTheme theme : themes()) {
                if (theme.name.equalsIgnoreCase(name)) throw new IllegalArgumentException("That name is taken. Choose another.");
            }
        }
        String[] fields = new String[roles.length];
        for (int i = 0; i < roles.length; i++) fields[i] = TvTheme.hex(roles[i]);
        selection(TvTheme.custom(name, roles), face, large).putString(PREFIX + name, String.join(",", fields)).apply();
    }

    void delete(TvTheme theme) {
        if (theme.builtIn()) return;
        SharedPreferences.Editor editor = prefs.edit().remove(PREFIX + theme.name);
        if (theme.name.equals(prefs.getString("palette", ""))) editor.remove("palette");
        editor.apply();
    }
}
