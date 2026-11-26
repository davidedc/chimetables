package app.timestables;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.util.TypedValue;
import android.view.View;

/**
 * The battery level for the sleeping screen's top-right corner, like a phone's status bar (which the
 * kiosk hides): "82%" and a small battery, faint so it doesn't compete with the riddle. At
 * {@link #LOW_PERCENT} or below, unplugged, it turns coral and full strength, so it gets noticed and
 * the player gets charged; a bolt shows while it charges.
 */
final class BatteryView extends View {
    static final int LOW_PERCENT = 20;
    private static final int LOW = Color.parseColor("#FF8A65");
    private static final float FAINT = 0.6f;

    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bolt = new Path();
    private final float d;
    private int percent = -1;
    private boolean charging;

    BatteryView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13, c.getResources().getDisplayMetrics()));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(1.4f * d);
        // A lightning bolt in a 6 x 10 box.
        bolt.moveTo(3.6f, 0);
        bolt.lineTo(0, 5.6f);
        bolt.lineTo(2.6f, 5.6f);
        bolt.lineTo(2.2f, 10);
        bolt.lineTo(6, 4.2f);
        bolt.lineTo(3.4f, 4.2f);
        bolt.close();
    }

    /** From an ACTION_BATTERY_CHANGED intent (null: nothing shown). */
    void update(Intent battery) {
        int level = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int p = level < 0 || scale <= 0 ? -1 : Math.round(level * 100f / scale);
        boolean plugged = battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        if (p == percent && plugged == charging) return;
        percent = p;
        charging = plugged;
        requestLayout();
        invalidate();
    }

    boolean low() {
        return percent >= 0 && percent <= LOW_PERCENT && !charging;
    }

    private String label() {
        return percent < 0 ? "" : percent + "%";
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        float w = percent < 0 ? 0 : (charging ? 9 * d : 0) + text.measureText(label()) + 5 * d + 24 * d;
        setMeasuredDimension((int) Math.ceil(w), Math.round(18 * d));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (percent < 0) return;
        boolean low = low();
        int color = low ? LOW : Ui.NIGHT_INK;
        int alpha = low ? 255 : Math.round(255 * FAINT);
        float h = getHeight(), x = 0, mid = h / 2;

        fill.setColor(color);
        fill.setAlpha(alpha);
        if (charging) {
            canvas.save();
            canvas.translate(0, mid - 5.5f * d);
            canvas.scale(1.1f * d, 1.1f * d);
            canvas.drawPath(bolt, fill);
            canvas.restore();
            x += 9 * d;
        }
        text.setColor(color);
        text.setAlpha(alpha);
        canvas.drawText(label(), x, mid - (text.descent() + text.ascent()) / 2, text);
        x += text.measureText(label()) + 5 * d;

        // The battery: a rounded body with a nub on the right, filled to the level.
        float bodyW = 21 * d, bodyH = 11 * d, top = mid - bodyH / 2;
        outline.setColor(color);
        outline.setAlpha(alpha);
        RectF body = new RectF(x, top, x + bodyW, top + bodyH);
        canvas.drawRoundRect(body, 2.5f * d, 2.5f * d, outline);
        canvas.drawRoundRect(new RectF(body.right + 0.8f * d, mid - 2.2f * d, body.right + 2.6f * d, mid + 2.2f * d),
                1 * d, 1 * d, fill);
        float inset = 2.4f * d;
        float full = bodyW - 2 * inset;
        float level = Math.max(1.5f * d, full * Math.min(100, percent) / 100f);
        canvas.drawRoundRect(new RectF(x + inset, top + inset, x + inset + level, top + bodyH - inset),
                1 * d, 1 * d, fill);
    }
}
