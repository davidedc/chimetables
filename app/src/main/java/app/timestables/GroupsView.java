package app.timestables;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * A division with a remainder as dots: 45 ÷ 7 drops in as rows of 7, counting up the side (7, 14,
 * … 42), and the 3 that don't make another row light up orange: the remainder. It shows why what is
 * left over must be fewer than 7, and links back to the times fact (6 rows of 7 = 42).
 */
final class GroupsView extends View {
    private static final long ROW_MS = 260;

    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int total, size;
    /** Rows shown so far, fractional while one drops in. */
    private float shown;
    private ValueAnimator animator;

    GroupsView(Context c) {
        super(c);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextAlign(Paint.Align.LEFT);
    }

    /** Animates {@code total} dots into rows of {@code size}. */
    void play(int total, int size) {
        this.total = total;
        this.size = size;
        if (animator != null) animator.cancel();
        int rows = (total + size - 1) / size;
        animator = ValueAnimator.ofFloat(0f, rows);
        animator.setStartDelay(300);
        animator.setDuration(ROW_MS * rows);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            invalidate();
        });
        shown = 0;
        animator.start();
    }

    void stop() {
        if (animator != null) animator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (size <= 0) return;
        int rows = (total + size - 1) / size;
        int full = total / size;
        float w = getWidth(), h = getHeight();
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15, getResources().getDisplayMetrics()));
        float labelWidth = label.measureText("000");
        // Square cells, as big as fit both ways; the count goes to the right of each row.
        float cell = Math.min((w - labelWidth * 1.4f) / size, h / Math.max(rows, 1));
        cell = Math.min(cell, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 36, getResources().getDisplayMetrics()));
        float gridW = cell * size + labelWidth * 1.4f;
        float left = (w - gridW) / 2, top = (h - cell * rows) / 2;
        float r = cell * 0.36f;
        label.setTextSize(Math.min(label.getTextSize(), cell * 0.8f));
        for (int row = 0; row < rows; row++) {
            float appear = Math.max(0f, Math.min(1f, shown - row));
            if (appear <= 0) break;
            boolean leftover = row >= full;
            int count = leftover ? total - full * size : size;
            dot.setColor(leftover ? Ui.ORANGE : Ui.BLUE);
            dot.setAlpha(Math.round(255 * appear));
            float y = top + cell * row + cell / 2 - (1 - appear) * cell;
            for (int i = 0; i < count; i++) canvas.drawCircle(left + cell * i + cell / 2, y, r, dot);
            label.setColor(leftover ? Ui.ORANGE : Ui.SOFT_INK);
            label.setAlpha(Math.round(255 * appear));
            String text = leftover ? "+" + count : String.valueOf(size * (row + 1));
            canvas.drawText(text, left + cell * size + labelWidth * 0.3f, y - (label.descent() + label.ascent()) / 2, label);
        }
    }
}
