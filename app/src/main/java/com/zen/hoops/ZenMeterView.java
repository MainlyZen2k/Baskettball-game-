package com.zen.hoops;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * ZEN shot meter. Same green window as the 2K20 ZEN mod: 59.4% - 68.8%.
 * Fill moves at one constant speed - no ramp, no delay.
 */
public class ZenMeterView extends View {

    public static final float GREEN_START = 0.594f;
    public static final float GREEN_END = 0.688f;

    private volatile float fill;
    private volatile boolean active;
    private volatile boolean hot;

    private final Paint bgPaint = new Paint();
    private final Paint framePaint = new Paint();
    private final Paint greenPaint = new Paint();
    private final Paint fillPaint = new Paint();

    public ZenMeterView(Context context) {
        super(context);
        bgPaint.setColor(0xD9000000);
        bgPaint.setStyle(Paint.Style.FILL);
        framePaint.setColor(0xFFFFFFFF);
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(2f);
        greenPaint.setColor(0xF000E676);
        greenPaint.setStyle(Paint.Style.FILL);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void update(float f, boolean a, boolean h) {
        this.fill = Math.max(0f, Math.min(1f, f));
        this.active = a;
        this.hot = h;
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        canvas.drawRect(0f, 0f, w, h, bgPaint);
        canvas.drawRect(w * GREEN_START, 0f, w * GREEN_END, h, greenPaint);
        fillPaint.setColor(hot ? 0xFF00E676 : 0xE6EEEEEE);
        canvas.drawRect(0f, 0f, w * fill, h, fillPaint);
        canvas.drawRect(0f, 0f, w, h, framePaint);
    }
}
