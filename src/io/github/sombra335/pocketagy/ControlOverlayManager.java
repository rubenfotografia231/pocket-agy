package io.github.sombra335.pocketagy;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders a Windows-MCP-style glowing border around all active displays (Phone + Samsung DeX)
 * and an optional floating status + Stop pill, plus a dedicated shutter-flash frame on screenshots.
 */
public class ControlOverlayManager {

    public interface StopCallback {
        void onStopRequested();
    }

    private static class AttachedOverlay {
        final WindowManager wm;
        final BorderFrameView borderView;
        AttachedOverlay(WindowManager wm, BorderFrameView borderView) {
            this.wm = wm;
            this.borderView = borderView;
        }
    }

    private final Context ctx;
    private final DisplayManager displayManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final StopCallback stopCallback;

    private final List<AttachedOverlay> attachedBorders = new ArrayList<>();
    private WindowManager pillWindowManager;
    private LinearLayout pillView;
    private TextView pillLabelView;
    private ValueAnimator pulseAnimator;

    private int borderColor = Color.parseColor("#8AB4F8");
    private int activeColor = Color.parseColor("#8AB4F8");
    private int strokeDp = 4;
    private boolean showPill = true;
    private boolean showing = false;
    private float pulseAlpha = 1.0f;

    private final Runnable autoHideRunnable = this::hideImmediate;

    public ControlOverlayManager(Context ctx, StopCallback stopCallback) {
        this.ctx = ctx.getApplicationContext();
        this.displayManager = (DisplayManager) this.ctx.getSystemService(Context.DISPLAY_SERVICE);
        this.stopCallback = stopCallback;
    }

    public boolean isShowing() {
        return showing;
    }

    public void updateStyle(int color, int thicknessDp, boolean showFloatingPill) {
        mainHandler.post(() -> {
            this.borderColor = color;
            this.activeColor = color;
            this.strokeDp = Math.max(2, Math.min(10, thicknessDp));
            this.showPill = showFloatingPill;
            for (AttachedOverlay ov : attachedBorders) {
                ov.borderView.invalidate();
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
        showWithColor(label, borderColor, autoHideMs);
    }

    public void showCaptureFlash(final String label) {
        showWithColor(
            (label != null && !label.isEmpty()) ? label : "Capturing screen",
            Color.parseColor("#38BDF8"),
            1300L
        );
    }

    private void showWithColor(final String label, final int colorToUse, final long autoHideMs) {
        mainHandler.post(() -> {
            if (!Settings.canDrawOverlays(ctx)) {
                return;
            }
            mainHandler.removeCallbacks(autoHideRunnable);
            this.activeColor = colorToUse;

            if (attachedBorders.isEmpty()) {
                attachBordersToActiveDisplays();
            } else {
                for (AttachedOverlay ov : attachedBorders) {
                    ov.borderView.invalidate();
                }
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
            showing = !attachedBorders.isEmpty();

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
        for (AttachedOverlay ov : attachedBorders) {
            try { ov.wm.removeView(ov.borderView); } catch (Exception ignored) {}
        }
        attachedBorders.clear();
        detachPill();
        this.activeColor = this.borderColor;
        showing = false;
    }

    private void attachBordersToActiveDisplays() {
        Display[] displays = displayManager != null ? displayManager.getDisplays() : null;
        if (displays == null || displays.length == 0) {
            WindowManager fallbackWm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            attachSingleBorder(ctx, fallbackWm);
            return;
        }

        for (Display d : displays) {
            if (d.getState() == Display.STATE_OFF) continue;
            // Skip virtual/private presentation displays unless default or external HDMI/DeX
            int flags = d.getFlags();
            boolean isPrivate = (flags & Display.FLAG_PRIVATE) != 0;
            if (isPrivate && d.getDisplayId() != Display.DEFAULT_DISPLAY) continue;

            try {
                Context dCtx = (d.getDisplayId() == Display.DEFAULT_DISPLAY) ? ctx : ctx.createDisplayContext(d);
                WindowManager dWm = (WindowManager) dCtx.getSystemService(Context.WINDOW_SERVICE);
                attachSingleBorder(dCtx, dWm);
            } catch (Exception ignored) {}
        }

        if (attachedBorders.isEmpty()) {
            WindowManager fallbackWm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            attachSingleBorder(ctx, fallbackWm);
        }
    }

    private void attachSingleBorder(Context targetCtx, WindowManager wm) {
        if (wm == null) return;
        BorderFrameView view = new BorderFrameView(targetCtx);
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
            wm.addView(view, lp);
            attachedBorders.add(new AttachedOverlay(wm, view));
        } catch (Exception ignored) {}
    }

    private void attachPill() {
        if (pillView != null) return;
        // Prefer external/DeX display if active, otherwise default display
        Context pillCtx = ctx;
        if (displayManager != null) {
            for (Display d : displayManager.getDisplays()) {
                if (d.getDisplayId() != Display.DEFAULT_DISPLAY
                        && d.getState() != Display.STATE_OFF
                        && (d.getFlags() & Display.FLAG_PRIVATE) == 0) {
                    try {
                        pillCtx = ctx.createDisplayContext(d);
                        break;
                    } catch (Exception ignored) {}
                }
            }
        }
        pillWindowManager = (WindowManager) pillCtx.getSystemService(Context.WINDOW_SERVICE);
        if (pillWindowManager == null) return;

        LinearLayout pill = new LinearLayout(pillCtx);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(12), dp(6), dp(8), dp(6));

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Color.argb(235, 17, 22, 31));
        pillBg.setStroke(dp(1), activeColor);
        pillBg.setCornerRadius(dp(20));
        pill.setBackground(pillBg);

        pillLabelView = new TextView(pillCtx);
        pillLabelView.setText("● Pocket AGY · Controlling phone");
        pillLabelView.setTextColor(Color.parseColor("#F8FAFC"));
        pillLabelView.setTextSize(12f);
        pillLabelView.setTypeface(null, Typeface.BOLD);
        pillLabelView.setPadding(0, 0, dp(10), 0);
        pill.addView(pillLabelView);

        TextView stopBtn = new TextView(pillCtx);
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
            pillWindowManager.addView(pill, lp);
            pillView = pill;
        } catch (Exception ignored) {
            pillView = null;
        }
    }

    private void detachPill() {
        if (pillView != null && pillWindowManager != null) {
            try { pillWindowManager.removeView(pillView); } catch (Exception ignored) {}
            pillView = null;
            pillLabelView = null;
            pillWindowManager = null;
        }
    }

    private void startPulse() {
        if (pulseAnimator != null) return;
        pulseAnimator = ValueAnimator.ofFloat(0.60f, 1.0f);
        pulseAnimator.setDuration(850);
        pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
        pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnimator.addUpdateListener(anim -> {
            pulseAlpha = (Float) anim.getAnimatedValue();
            for (AttachedOverlay ov : attachedBorders) {
                ov.borderView.invalidate();
            }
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

            glowPaint.setColor(activeColor);
            glowPaint.setStrokeWidth(glowPx);
            glowPaint.setAlpha(Math.round(80 * pulseAlpha));
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, radius, radius, glowPaint);

            corePaint.setColor(activeColor);
            corePaint.setStrokeWidth(strokePx);
            corePaint.setAlpha(Math.round(240 * pulseAlpha));
            canvas.drawRoundRect(rect, radius, radius, corePaint);
        }
    }
}
