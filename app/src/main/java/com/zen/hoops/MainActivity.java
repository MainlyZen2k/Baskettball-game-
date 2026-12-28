package com.zen.hoops;

import android.app.Activity;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

public class MainActivity extends Activity implements ZenRenderer.HudListener {

    private GLSurfaceView glView;
    private ZenRenderer renderer;
    private TextView scoreText;
    private TextView resultText;
    private ZenMeterView meterView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);

        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        renderer = new ZenRenderer();
        renderer.setHud(this);
        glView.setRenderer(renderer);
        glView.setClickable(true);

        glView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                final int action = event.getActionMasked();
                final float x = event.getX();
                final float y = event.getY();
                glView.queueEvent(new Runnable() {
                    @Override
                    public void run() {
                        renderer.onTouch(action, x, y);
                    }
                });
                return true;
            }
        });

        root.addView(glView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        scoreText = makeText(34f, 0xFFFFFFFF);
        FrameLayout.LayoutParams scoreLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scoreLp.topMargin = dp(14);
        root.addView(scoreText, scoreLp);
        scoreText.setText("SCORE 0");

        resultText = makeText(15f, 0xFFB9F6CA);
        FrameLayout.LayoutParams resultLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        resultLp.topMargin = dp(62);
        root.addView(resultText, resultLp);
        resultText.setText("ZEN HOOPS - HOLD TO SHOOT, RELEASE IN THE GREEN");

        meterView = new ZenMeterView(this);
        FrameLayout.LayoutParams meterLp = new FrameLayout.LayoutParams(
                dp(340), dp(20), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        meterLp.bottomMargin = dp(40);
        root.addView(meterView, meterLp);

        setContentView(root);
        hideSystemBars();
    }

    private TextView makeText(float sizeSp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(6f, 0f, 2f, 0xFF000000);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void hideSystemBars() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                0x10000000  // View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        }
    }

    @Override
    public void onResult(String text) {
        resultText.setText(text);
    }

    @Override
    public void onScore(int score) {
        scoreText.setText("SCORE " + score);
    }

    @Override
    public void onMeter(float fill, boolean active, boolean hot) {
        meterView.update(fill, active, hot);
    }
}
