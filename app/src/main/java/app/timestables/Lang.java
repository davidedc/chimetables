package app.timestables;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The app's language: {@code Settings.language} ("en", "nl"), or the device's when that is empty.
 * Texts are string resources (res/values is English, res/values-nl Dutch). What isn't a translation
 * but written for each language, the riddles and the stickers with their phrases, lives in a folder
 * per language under assets/: assets/nl/riddles.txt, and family-assets/nl/stickers/ bundled as
 * assets/nl/stickers/. Adding a language: res/values-xx/strings.xml, assets/xx/riddles.txt and xx
 * in {@link #SUPPORTED} (README "Languages").
 */
final class Lang {
    /** Codes, and each language's name in itself, for parent mode. */
    static final List<String> SUPPORTED = Arrays.asList("en", "nl");
    static final List<String> NAMES = Arrays.asList("English", "Nederlands");
    /** The region that goes with each language, for dates: "3 Nov", "3 nov.". */
    private static final List<String> REGIONS = Arrays.asList("GB", "NL");

    private Lang() {}

    /**
     * {@code base} in the chosen language, for attachBaseContext() and for texts built outside an
     * activity (the maintenance notification).
     */
    static Context apply(Context base) {
        String lang = Store.get(base).settings().language;
        int i = SUPPORTED.indexOf(lang);
        Configuration current = base.getResources().getConfiguration();
        if (i < 0 || current.getLocales().get(0).getLanguage().equals(lang)) return base;
        Configuration config = new Configuration(current);
        config.setLocale(new Locale(lang, REGIONS.get(i)));
        return base.createConfigurationContext(config);
    }

    /** The language the texts of {@code c} are in: "en" or "nl". */
    static String code(Context c) {
        return c.getString(R.string.lang);
    }

    /** For dates, day names and decimals in the texts' language. */
    static Locale locale(Context c) {
        return c.getResources().getConfiguration().getLocales().get(0);
    }

    /** "riddles.txt" -> "nl/riddles.txt": a file in the language's assets folder. */
    static String asset(Context c, String name) {
        return code(c) + "/" + name;
    }
}
