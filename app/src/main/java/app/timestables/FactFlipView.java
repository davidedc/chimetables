package app.timestables;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

/**
 * How a new division fact is introduced: "7 × 8 = 56" turns into "56 ÷ 8 = 7". The 56 swings over
 * the top to the front, the 7 under the bottom to the end, × becomes ÷; the 8 and = stay put. A
 * times table worked backwards, which is how division facts are best thought of.
 */
final class FactFlipView extends View {
    private static final long HOLD_MS = 900;
    private static final long SWAP_MS = 900;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint newSign = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String quotient = "", divisor = "", product = "", divide = "÷";
    private float progress;
    private ValueAnimator animator;

    FactFlipView(Context c) {
        super(c);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        newSign.set(paint);
        newSign.setColor(Ui.ORANGE);
    }

    /** Shows "q × d = n", then after a moment turns it into "n ÷ d = q" (with the language's sign). */
    void play(int quotient, int divisor, String divide) {
        this.quotient = String.valueOf(quotient);
        this.divisor = String.valueOf(divisor);
        this.product = String.valueOf(quotient * divisor);
        this.divide = divide;
        if (animator != null) animator.cancel();
        progress = 0;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setStartDelay(HOLD_MS);
        animator.setDuration(SWAP_MS);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
        invalidate();
    }

    void stop() {
        if (animator != null) animator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (product.isEmpty()) return;
        float w = getWidth(), h = getHeight();
        // As big as fits: the five pieces with a space between each, like the question text.
        float size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 80, getResources().getDisplayMetrics());
        paint.setTextSize(size);
        String line = product + " " + divide + " " + divisor + " = " + quotient;
        float width = Math.max(paint.measureText(line), paint.measureText(quotient + " × " + divisor + " = " + product));
        if (width > w * 0.94f) size *= w * 0.94f / width;
        paint.setTextSize(size);
        paint.setColor(Ui.INK);
        newSign.setTextSize(size);

        float gap = paint.measureText(" ");
        // Slots, left to right, for the start ("q × d = n") and end ("n ÷ d = q") lines.
        float[] start = slots(new String[] {quotient, "×", divisor, "=", product}, gap, w);
        float[] end = slots(new String[] {product, divide, divisor, "=", quotient}, gap, w);
        float baseline = h / 2 - (paint.descent() + paint.ascent()) / 2;
        float lift = size * 0.9f;
        float arc = (float) Math.sin(Math.PI * progress);

        // the product travels from the last slot to the first, over the top
        canvas.drawText(product, lerp(start[4], end[0], progress), baseline - lift * arc, paint);
        // the quotient from the first slot to the last, underneath
        canvas.drawText(quotient, lerp(start[0], end[4], progress), baseline + lift * arc, paint);
        canvas.drawText(divisor, lerp(start[2], end[2], progress), baseline, paint);
        canvas.drawText("=", lerp(start[3], end[3], progress), baseline, paint);
        // × fades out as the new sign fades in
        paint.setAlpha(Math.round(255 * (1 - progress)));
        canvas.drawText("×", lerp(start[1], end[1], progress), baseline, paint);
        paint.setAlpha(255);
        newSign.setAlpha(Math.round(255 * progress));
        canvas.drawText(divide, lerp(start[1], end[1], progress), baseline, newSign);
    }

    /** Centre x of each piece when the pieces are laid out in a centred line. */
    private float[] slots(String[] pieces, float gap, float w) {
        float total = gap * (pieces.length - 1);
        for (String p : pieces) total += paint.measureText(p);
        float x = (w - total) / 2;
        float[] centres = new float[pieces.length];
        for (int i = 0; i < pieces.length; i++) {
            float pw = paint.measureText(pieces[i]);
            centres[i] = x + pw / 2;
            x += pw + gap;
        }
        return centres;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
