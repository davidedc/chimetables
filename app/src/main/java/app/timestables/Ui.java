package app.timestables;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;

/** Small helpers for building the plain-View UI in code. */
final class Ui {
    static final int BG = Color.parseColor("#FFF8E7");
    static final int INK = Color.parseColor("#3A2E2A");
    static final int SOFT_INK = Color.parseColor("#8A7A70");
    static final int ORANGE = Color.parseColor("#FF8A3D");
    static final int GREEN = Color.parseColor("#43A047");
    static final int BLUE = Color.parseColor("#42A5F5");
    static final int GOLD = Color.parseColor("#FFB300");
    static final int FAINT = Color.parseColor("#E3D3C2");
    static final int NIGHT = Color.parseColor("#1D2340");
    static final int NIGHT_INK = Color.parseColor("#C9D1FF");
    static final int NIGHT_CHIP = Color.parseColor("#2C3461");
    // Riddle cards: midnight and gold on the front, old parchment on the back.
    static final int MYSTERY_TOP = Color.parseColor("#241A4F");
    static final int MYSTERY_BOTTOM = Color.parseColor("#120D2E");
    static final int MYSTERY_GOLD = Color.parseColor("#F0CB6B");
    static final int MYSTERY_INK = Color.parseColor("#F7F1E3");
    static final int PARCHMENT_TOP = Color.parseColor("#F8EBCD");
    static final int PARCHMENT_BOTTOM = Color.parseColor("#EAD2A0");
    static final int PARCHMENT_INK = Color.parseColor("#3D2A12");
    static final int PARCHMENT_EDGE = Color.parseColor("#8B6534");
    static final int BOOK_PURPLE = Color.parseColor("#6C5CE7");

    private static Typeface fancy;

    private Ui() {}

    /** The decorative capitals used on riddle cards (Cinzel Decorative, SIL Open Font License). */
    static Typeface fancy(Context c) {
        if (fancy == null) {
            try {
                fancy = Typeface.createFromAsset(c.getAssets(), "fonts/CinzelDecorative-Bold.ttf");
            } catch (RuntimeException e) {
                fancy = Typeface.create(Typeface.SERIF, Typeface.BOLD);
            }
        }
        return fancy;
    }

    /**
     * The app ignores Android's text size setting: the screens are laid out for one size, and the
     * player came set to "Largest" (1.3x), which wrapped labels and pushed buttons off the bottom.
     * Activities wrap their base context with this in attachBaseContext().
     */
    static Context fixedTextSize(Context base) {
        android.content.res.Configuration config = new android.content.res.Configuration(base.getResources().getConfiguration());
        if (config.fontScale == 1f) return base;
        config.fontScale = 1f;
        return base.createConfigurationContext(config);
    }

    static int dp(Context c, float dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, c.getResources().getDisplayMetrics()));
    }

    static TextView text(Context c, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        // Whole words only: no "nou-ghts" (lines break at spaces and hyphens that are in the text).
        t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        return t;
    }

    /**
     * Text that shrinks to fit its box, between {@code minSp} and {@code maxSp} (Android's uniform
     * autosize), but never grows so big that a word has to be split: autosize alone happily breaks
     * "Superster!" or "dobbelsteen" over two lines to make them bigger, and Dutch has long words. The
     * largest size is capped so the longest word fits the width. Android doesn't break lines at a
     * hyphen inside a word, so "noughts-and-crosses" counts as one word unless it carries a break
     * point (zero-width space) after each hyphen, as riddle texts do.
     */
    static void autoSize(TextView t, int minSp, int maxSp, int stepSp) {
        t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        WordFit fit = new WordFit(t, minSp, maxSp, stepSp);
        t.addOnLayoutChangeListener(fit);
        t.addTextChangedListener(fit);
        fit.apply(maxSp);
    }

    private static final class WordFit implements android.view.View.OnLayoutChangeListener, android.text.TextWatcher {
        private final TextView t;
        private final int min, max, step;
        private final android.text.TextPaint paint = new android.text.TextPaint();
        private int cap = -1;

        WordFit(TextView t, int min, int max, int step) {
            this.t = t;
            this.min = min;
            this.max = max;
            this.step = step;
        }

        /** The largest size (sp) at which every word of the text fits the width; {@link #max} if unknown. */
        private int largest() {
            int width = t.getWidth() - t.getTotalPaddingLeft() - t.getTotalPaddingRight();
            if (width <= 0) return max;
            paint.set(t.getPaint());
            paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, max, t.getResources().getDisplayMetrics()));
            float widest = 0;
            for (String word : t.getText().toString().split("[\\s\u200B]+")) widest = Math.max(widest, paint.measureText(word));
            if (widest <= width) return max;
            int sp = (int) Math.floor(max * width / widest) - 1;
            sp -= (sp - min) % step; // on the autosize steps
            return Math.max(min, sp);
        }

        void apply(int sp) {
            if (sp == cap) return;
            cap = sp;
            t.setAutoSizeTextTypeUniformWithConfiguration(min, Math.max(min, sp), step, TypedValue.COMPLEX_UNIT_SP);
        }

        @Override
        public void onLayoutChange(android.view.View v, int l, int top, int r, int b, int ol, int ot, int or, int ob) {
            if (r - l != or - ol) t.post(() -> apply(largest()));
        }

        @Override
        public void afterTextChanged(android.text.Editable e) {}

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            apply(largest());
        }
    }

    static Button button(Context c, String label, int color, float sp) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setStateListAnimator(null);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(c, 24));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape, null));
        // No vertical padding or font padding: otherwise a big label in a short button is taller
        // than the space inside it, and Android pins it to the top so it hangs low.
        b.setIncludeFontPadding(false);
        b.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        return b;
    }
}
