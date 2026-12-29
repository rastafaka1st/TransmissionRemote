package net.yupol.transmissionremote.app.actionbar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;

import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.model.json.ServerSettings;
import net.yupol.transmissionremote.app.utils.MetricsUtils;
import net.yupol.transmissionremote.app.utils.TextUtils;

/**
 * Shows the speed limits that are currently in effect on the server, download above upload.
 * Shrinks the text when the bottom bar has little room left, so that it is never wrapped or cut.
 */
public class SpeedLimitsView extends View {

    private static final int TEXT_SIZE = 12; // sp
    private static final int ARROW_GAP = 4; // dp
    private static final int PADDING_HORIZONTAL = 6; // dp
    private static final String ARROW_DOWN = "↓";
    private static final String ARROW_UP = "↑";

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float textSize;
    private final float arrowGap;
    private final int downColor;
    private final int upColor;

    private String downText = "";
    private String upText = "";

    public SpeedLimitsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXT_SIZE, getResources().getDisplayMetrics());
        arrowGap = MetricsUtils.dp2px(context, ARROW_GAP);
        downColor = context.getColor(R.color.md_green_A700);
        upColor = context.getColor(R.color.md_red_A700);
        textPaint.setColor(context.getColor(R.color.text_primary_inverse));

        int padding = (int) MetricsUtils.dp2px(context, PADDING_HORIZONTAL);
        setPadding(padding, 0, padding, 0);
    }

    /**
     * @param settings last known server settings, or null to hide the limits
     * @param altLimitsEnabled whether the turtle mode is on; passed separately because it changes
     *                         as soon as the button is tapped, before the settings are reloaded
     */
    public void setLimits(@Nullable ServerSettings settings, boolean altLimitsEnabled) {
        if (settings == null) {
            setVisibility(GONE);
            return;
        }

        String down;
        String up;
        if (altLimitsEnabled) {
            down = TextUtils.speedLimitText(settings.getAltSpeedLimitDown());
            up = TextUtils.speedLimitText(settings.getAltSpeedLimitUp());
        } else {
            down = settings.isSpeedLimitDownEnabled() ? TextUtils.speedLimitText(settings.getSpeedLimitDown()) : "∞";
            up = settings.isSpeedLimitUpEnabled() ? TextUtils.speedLimitText(settings.getSpeedLimitUp()) : "∞";
        }

        setVisibility(VISIBLE);
        if (down.equals(downText) && up.equals(upText)) return;

        downText = down;
        upText = up;
        setContentDescription(getResources().getString(R.string.current_speed_limits, down, up));
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        applyTextSize(textSize);
        int width = (int) Math.ceil(contentWidth()) + getPaddingLeft() + getPaddingRight();
        int height = (int) Math.ceil(2 * textPaint.getFontSpacing()) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        applyTextSize(textSize);
        float availableWidth = getWidth() - getPaddingLeft() - getPaddingRight();
        float availableHeight = getHeight() - getPaddingTop() - getPaddingBottom();
        float scale = Math.min(availableWidth / contentWidth(), availableHeight / (2 * textPaint.getFontSpacing()));
        if (scale <= 0) return;
        if (scale < 1) applyTextSize(textSize * scale);

        float lineHeight = textPaint.getFontSpacing();
        float top = getPaddingTop() + (availableHeight - 2 * lineHeight) / 2;
        float baseline = top - textPaint.ascent();
        float textX = getPaddingLeft() + arrowWidth() + arrowGap * Math.min(scale, 1);

        arrowPaint.setColor(downColor);
        canvas.drawText(ARROW_DOWN, getPaddingLeft(), baseline, arrowPaint);
        canvas.drawText(downText, textX, baseline, textPaint);

        arrowPaint.setColor(upColor);
        canvas.drawText(ARROW_UP, getPaddingLeft(), baseline + lineHeight, arrowPaint);
        canvas.drawText(upText, textX, baseline + lineHeight, textPaint);
    }

    private void applyTextSize(float size) {
        textPaint.setTextSize(size);
        arrowPaint.setTextSize(size);
    }

    private float arrowWidth() {
        return Math.max(arrowPaint.measureText(ARROW_DOWN), arrowPaint.measureText(ARROW_UP));
    }

    private float contentWidth() {
        return arrowWidth() + arrowGap + Math.max(textPaint.measureText(downText), textPaint.measureText(upText));
    }
}
