package io.github.sombra335.pocketagy;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Renders a Windows-MCP-style glowing border around the screen and an optional floating
 * status + Stop pill whenever Pocket AGY is actively controlling the device.
 */
public class ControlOverlayManager {

    public interface StopCallback {
        void onStopRequested();
    }

    private final Context ctx;
    private final WindowManager windowManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final StopCallback stopCallback;

    private BorderFrameView borderView;
    private LinearLayout pillView;
    private TextView pillLabelView;
    private ValueAnimator pulseAnimator;

    private int borderColor = Color.parseColor("#8AB4F8");
    private int strokeDp = 4;
    private boolean showPill = true;
    private boolean showing = false;
    private float pulseAlpha = 1.0f;

    private final Runnable autoHideRunnable = this::hideImmediate;

    public ControlOverlayManager(Context ctx, StopCallback stopCallback) {
        this.ctx = ctx.getApplicationContext();
        this.windowManager = (WindowManager) this.ctx.getSystemService(Context.WINDOW_SERVICE);
        this.stopCallback = stopCallback;
    }

    public boolean isShowing() {
        return showing;
    }

    public void updateStyle(int color, int thicknessDp, boolean showFloatingPill) {
        mainHandler.post(() -> {
            this.borderColor = color;
            this.strokeDp = Math.max(2, Math.min(10, thicknessDp));
            this.showPill = showFloatingPill;
            if (borderView != null) {
                borderView.invalidate();
            }
            if (showing) {
                if (this.showPill && pillView == null) {
                    attachPill();
                } else if (!this.showPill && pillView != null) {
                    detachPill();
                }
            }
        });
    }

    public void show(final String label, final long autoHideMs) {
        mainHandler.post(() -> {
            if (!Settings.canDrawOverlays(ctx) || windowManager == null) {
                return;
            }
            mainHandler.removeCallbacks(autoHideRunnable);

            if (borderView == null) {
                borderView = new BorderFrameView(ctx);
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                );
                lp.gravity = Gravity.TOP | Gravity.START;
                try {
                    windowManager.addView(borderView, lp);
                } catch (Exception e) {
                    borderView = null;
                    return;
                }
            } else {
                borderView.invalidate();
            }

            if (showPill) {
                if (pillView == null) attachPill();
                if (pillLabelView != null) {
                    String cleanLabel = (label != null && !label.trim().isEmpty()) ? label.trim() : "Controlling phone";
                    pillLabelView.setText("● Pocket AGY · " + cleanLabel);
                }
            } else if (pillView != null) {
                detachPill();
            }

            startPulse();
            showing = true;

            if (autoHideMs > 0) {
                mainHandler.postDelayed(autoHideRunnable, autoHideMs);
            }
        });
    }

    public void hide() {
        mainHandler.post(this::hideImmediate);
    }

    private void hideImmediate() {
        mainHandler.removeCallbacks(autoHideRunnable);
        stopPulse();
        if (borderView != null && windowManager != null) {
            try { windowManager.removeView(borderView); } catch (Exception ignored) {}
            borderView = null;
        }
        detachPill();
        showing = false;
    }

    private void attachPill() {
        if (windowManager == null || pillView != null) return;
        LinearLayout pill = new LinearLayout(ctx);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(12), dp(6), dp(8), dp(6));

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Color.argb(235, 17, 22, 31));
        pillBg.setStroke(dp(1), borderColor);
        pillBg.setCornerRadius(dp(20));
        pill.setBackground(pillBg);

        pillLabelView = new TextView(ctx);
        pillLabelView.setText("● Pocket AGY · Controlling phone");
        pillLabelView.setTextColor(Color.parseColor("#F8FAFC"));
        pillLabelView.setTextSize(12f);
        pillLabelView.setTypeface(null, Typeface.BOLD);
        pillLabelView.setPadding(0, 0, dp(10), 0);
        pill.addView(pillLabelView);

        TextView stopBtn = new TextView(ctx);
        stopBtn.setText("Stop");
        stopBtn.setTextColor(Color.parseColor("#FCA5A5"));
        stopBtn.setTextSize(11f);
        stopBtn.setTypeface(null, Typeface.BOLD);
        stopBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable stopBg = new GradientDrawable();
        stopBg.setColor(Color.parseColor("#451A1A"));
        stopBg.setStroke(dp(1), Color.parseColor("#EF4444"));
        stopBg.setCornerRadius(dp(14));
        stopBtn.setBackground(stopBg);
        stopBtn.setOnClickListener(v -> {
            hideImmediate();
            if (stopCallback != null) stopCallback.onStopRequested();
        });
        pill.addView(stopBtn);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = dp(42);
        try {
            windowManager.addView(pill, lp);
            pillView = pill;
        } catch (Exception ignored) {
            pillView = null;
        }
    }

    private void detachPill() {
        if (pillView != null && windowManager != null) {
            try { windowManager.removeView(pillView); } catch (Exception ignored) {}
            pillView = null;
            pillLabelView = null;
        }
    }

    private void startPulse() {
        if (pulseAnimator != null) return;
        pulseAnimator = ValueAnimator.ofFloat(0.60f, 1.0f);
        pulseAnimator.setDuration(900);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.addUpdateListener(anim -> {
            pulseAlpha = (Float) anim.getAnimatedValue();
            if (borderView != null) borderView.invalidate();
        });
        pulseAnimator.start();
    }

    private void stopPulse() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
    }

    private int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    private class BorderFrameView extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        BorderFrameView(Context context) {
            super(context);
            glowPaint.setStyle(Paint.Style.STROKE);
            corePaint.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float strokePx = dp(strokeDp);
            float glowPx = strokePx * 2.4f;
            float inset = strokePx / 2f;
            float radius = dp(18);

            glowPaint.setColor(borderColor);
            glowPaint.setStrokeWidth(glowPx);
            glowPaint.setAlpha(Math.round(75 * pulseAlpha));
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, radius, radius, glowPaint);

            corePaint.setColor(borderColor);
            corePaint.setStrokeWidth(strokePx);
            corePaint.setAlpha(Math.round(235 * pulseAlpha));
            canvas.drawRoundRect(rect, radius, radius, corePaint);
        }
    }
}
