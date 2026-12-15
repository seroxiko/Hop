package dev.hop.gps;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

/** Persists and applies an optional in-app language override across Activities and Services. */
enum AppLocale {
    SYSTEM("", null),
    EN("en", "English"),
    RU("ru", "Русский"),
    DE("de", "Deutsch"),
    ES("es", "Español"),
    FR("fr", "Français"),
    ZH("zh-CN", "简体中文");

    private static final String KEY = "app_lang";
    final String tag;
    final String nativeName;

    AppLocale(String tag, String nativeName) {
        this.tag = tag;
        this.nativeName = nativeName;
    }

    String label(Context c) {
        return nativeName != null ? nativeName : c.getString(R.string.lang_system);
    }

    static AppLocale read(SharedPreferences prefs) {
        if (prefs == null) return SYSTEM;
        String raw = prefs.getString(KEY, "");
        for (AppLocale l : values()) {
            if (l.tag.equals(raw)) return l;
        }
        return SYSTEM;
    }

    void save(SharedPreferences prefs) {
        if (prefs != null) prefs.edit().putString(KEY, tag).apply();
    }

    static Context wrap(Context base) {
        if (base == null) return null;
        SharedPreferences prefs = base.getSharedPreferences("hop", 0);
        AppLocale selected = read(prefs);
        if (selected == SYSTEM) return base;
        Locale locale = Locale.forLanguageTag(selected.tag);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }
}
