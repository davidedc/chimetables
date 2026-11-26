package app.timestables;

import android.content.Context;

import app.timestables.core.Riddle;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The riddles in the app's language, in the order she gets them: assets/&lt;lang&gt;/riddles.txt, with any
 * of the family's own from the git-ignored family-assets/&lt;lang&gt;/riddles-family.txt mixed in (one
 * after every four). Riddles are written for each language, not translated: most play on words.
 */
final class RiddleBank {
    private static final Map<String, List<Riddle>> cached = new HashMap<>();

    private RiddleBank() {}

    static synchronized List<Riddle> get(Context context) {
        String lang = Lang.code(context);
        List<Riddle> bank = cached.get(lang);
        if (bank == null) {
            bank = Riddle.mix(read(context, Lang.asset(context, "riddles.txt")),
                    read(context, Lang.asset(context, "riddles-family.txt")), 4);
            cached.put(lang, bank);
        }
        return bank;
    }

    private static List<Riddle> read(Context context, String name) {
        try (InputStream in = context.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return Riddle.parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }
}
