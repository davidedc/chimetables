package app.timestables;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Rect;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Checks that every text fits, for checking each screen in each language (adb: AUDIT, see
 * {@link CommandReceiver}). Reports text clipped at the bottom or the side, ellipsized or past its
 * maxLines, a word split across two lines, text reaching past the screen edge, and any view sticking
 * out of the container it is laid out in (cut off there, even on a scrolling page). It looks at the
 * activity on screen and at the dialogs registered with {@link #track}; AUDIT_RIDDLES and
 * AUDIT_PHRASES also try every riddle on the riddle cards showing, and every sticker phrase and badge
 * line on a done screen. Only reads the views (the riddle cards are put back as they were).
 */
final class LayoutAudit {
    private static WeakReference<Activity> current = new WeakReference<>(null);
    private static final List<WeakReference<Dialog>> dialogs = new ArrayList<>();

    private LayoutAudit() {}

    /** From onResume(): the activity on screen. */
    static void resumed(Activity a) {
        current = new WeakReference<>(a);
    }

    static Activity current() {
        Activity a = current.get();
        return a == null || a.isFinishing() ? null : a;
    }

    /** Registers a dialog that has just been shown, and returns it. */
    static <D extends Dialog> D track(D dialog) {
        dialogs.add(new WeakReference<>(dialog));
        return dialog;
    }

    /** The screen showing now: the activity and any open dialogs. */
    static List<String> screen() {
        List<String> out = new ArrayList<>();
        Activity a = current();
        if (a != null) check(a.getWindow().getDecorView(), out);
        for (Iterator<WeakReference<Dialog>> it = dialogs.iterator(); it.hasNext(); ) {
            Dialog d = it.next().get();
            if (d == null || !d.isShowing()) {
                it.remove();
            } else {
                out.add("(dialog open)");
                check(d.getWindow().getDecorView(), out);
            }
        }
        return out;
    }

    /** Problems in the visible views under {@code root}, added to {@code out}. */
    static void check(View root, List<String> out) {
        walk(root, false, root.getRootView().getWidth(), out);
    }

    private static void walk(View v, boolean inScroll, int screenWidth, List<String> out) {
        if (v.getVisibility() != View.VISIBLE || v.getAlpha() == 0f) return;
        if (v instanceof TextView) text((TextView) v, inScroll, screenWidth, out);
        if (v instanceof SlideToStart && !((SlideToStart) v).labelFits()) {
            out.add("slider label too long: " + ((SlideToStart) v).label());
        }
        if (v instanceof ViewGroup) {
            boolean scrolls = v instanceof ScrollView || v instanceof AbsListView;
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View child = g.getChildAt(i);
                if (!scrolls && child.getVisibility() == View.VISIBLE && g.getClipChildren()) outside(child, g, out);
                walk(child, inScroll || scrolls, screenWidth, out);
            }
        }
    }

    /** A child laid out partly outside its parent gets cut off there. */
    private static void outside(View child, ViewGroup parent, List<String> out) {
        int over = Math.max(Math.max(-child.getTop(), -child.getLeft()),
                Math.max(child.getBottom() - parent.getHeight(), child.getRight() - parent.getWidth()));
        if (over <= 1) return;
        String what = child instanceof TextView ? "\"" + shorten(((TextView) child).getText()) + "\""
                : child.getClass().getSimpleName();
        out.add("sticks out of its container by " + over + "px: " + what);
    }

    private static void text(TextView t, boolean inScroll, int screenWidth, List<String> out) {
        CharSequence text = t.getText();
        Layout l = t.getLayout();
        if (text.length() == 0 || l == null || t.getWidth() == 0) return;
        String name = "\"" + shorten(text) + "\"";
        int width = t.getWidth() - t.getTotalPaddingLeft() - t.getTotalPaddingRight();
        int height = t.getHeight() - t.getTotalPaddingTop() - t.getTotalPaddingBottom();
        int lines = l.getLineCount();
        if (lines > t.getMaxLines()) {
            out.add("cut after " + t.getMaxLines() + " of " + lines + " lines: " + name);
        } else if (l.getHeight() > height + 1) {
            out.add("clipped at the bottom (" + l.getHeight() + "px in " + height + "px): " + name);
        }
        for (int i = 0; i < lines; i++) {
            if (l.getEllipsisCount(i) > 0) out.add("ellipsized: " + name);
            // Where the line is drawn, in the space inside the padding (centred lines start part-way in).
            // A text that scrolls sideways (single line) has a very wide layout: then only the line's own width counts.
            boolean scrolls = l.getWidth() > 4 * width;
            float left = scrolls ? 0 : l.getLineLeft(i), right = scrolls ? l.getLineWidth(i) : l.getLineRight(i);
            if (left < -1 || right > width + 1) {
                out.add("too wide (line " + Math.round(left) + ".." + Math.round(right) + "px, room 0.." + width
                        + "px, layout " + l.getWidth() + "px, " + Math.round(t.getTextSize()) + "px text): " + name);
            }
            int end = l.getLineEnd(i);
            if (i < lines - 1 && end > 0 && end < text.length()
                    && Character.isLetterOrDigit(text.charAt(end - 1)) && Character.isLetterOrDigit(text.charAt(end))) {
                out.add("word split across lines at \"" + text.subSequence(l.getLineStart(i), end) + "|\": " + name);
            }
        }
        int[] at = new int[2];
        t.getLocationOnScreen(at);
        if (at[0] < 0 || at[0] + t.getWidth() > screenWidth) out.add("past the side of the screen: " + name);
        if (!inScroll) {
            Rect r = new Rect();
            if (t.getGlobalVisibleRect(r) && (r.width() < t.getWidth() - 1 || r.height() < t.getHeight() - 1)) {
                out.add("partly hidden by its container: " + name);
            }
        }
    }

    /**
     * Every riddle of the bank on each riddle card on screen, front and (on full-size cards) back,
     * laid out at the card's size; then the cards go back to what they showed.
     */
    static List<String> riddles() {
        List<String> out = new ArrayList<>();
        Activity a = current();
        if (a == null) return out;
        List<RiddleCardView> cards = new ArrayList<>();
        find(a.getWindow().getDecorView(), cards);
        if (cards.isEmpty()) out.add("no riddle card on screen");
        List<app.timestables.core.Riddle> bank = RiddleBank.get(a);
        for (RiddleCardView card : cards) {
            for (int i = 0; i < bank.size(); i++) {
                app.timestables.core.Riddle r = bank.get(i);
                for (boolean back : card.isCompact() ? new boolean[] {false} : new boolean[] {false, true}) {
                    card.bind(r, bank.size(), true, false);
                    card.showSide(back);
                    relayout(card);
                    List<String> found = new ArrayList<>();
                    check(card, found);
                    for (String f : found) {
                        out.add("riddle " + (i + 1) + (back ? " back" : " front") + (card.isCompact() ? " (small card)" : "")
                                + ": " + f);
                    }
                }
            }
            card.rebind();
            relayout(card);
        }
        out.add(0, bank.size() + " riddles on " + cards.size() + " card(s)");
        return out;
    }

    /** Sets each text on {@code t} in turn and checks it at the view's present size; then puts it back. */
    static void tryTexts(TextView t, Iterable<? extends CharSequence> texts, String what, List<String> out) {
        CharSequence was = t.getText();
        for (CharSequence s : texts) {
            t.setText(s);
            relayout(t);
            List<String> found = new ArrayList<>();
            check(t, found);
            for (String f : found) out.add(what + ": " + f);
        }
        t.setText(was);
        relayout(t);
    }

    /** Lays {@code v} out again at its present size, so autosizing text picks a size for its new text. */
    private static void relayout(View v) {
        v.measure(View.MeasureSpec.makeMeasureSpec(v.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(v.getHeight(), View.MeasureSpec.EXACTLY));
        v.layout(v.getLeft(), v.getTop(), v.getRight(), v.getBottom());
    }

    private static void find(View v, List<RiddleCardView> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof RiddleCardView) out.add((RiddleCardView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) find(g.getChildAt(i), out);
        }
    }

    private static String shorten(CharSequence text) {
        String s = text.toString().replace('\n', ' ');
        return s.length() > 40 ? s.substring(0, 39) + "…" : s;
    }
}
