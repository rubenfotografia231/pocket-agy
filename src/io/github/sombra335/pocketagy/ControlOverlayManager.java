package io.github.sombra335.pocketagy;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Renders a per-display glowing control border (Phone OR Samsung DeX—never both at once)
 * with state-driven visuals:
 * - ACTING: Blue border with animated moving diagonal stripes while clicking/acting.
 * - THINKING: Calm amber/gold breathing border while idle or thinking.
 * - CAPTURE BLINK: Crisp cyan/white double-flash when taking screenshots or reading the UI tree.
 * Includes a floating Live Action + Emergency Stop pill on the controlled display.
 */
public class ControlOverlayManager {

    public enum OverlayState {
        ACTING,
        THINKING
    }

    public interface StopCallback {
        void onStopRequested();
    }

    private static final int DEFAULT_ACTING_COLOR = Color.parseColor("#3B82F6");
    private static final int DEFAULT_ACTING_STRIPE_COLOR = Color.parseColor("#93C5FD");
    private static final int DEFAULT_THINKING_COLOR = Color.parseColor("#F59E0B");
    private static final int CAPTURE_BLINK_COLOR = Color.parseColor("#E0F2FE");
    private static final int CAPTURE_BLINK_GLOW = Color.parseColor("#38BDF8");

    private final Context ctx;
    private final DisplayManager displayManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final StopCallback stopCallback;

    private WindowManager borderWindowManager;
    private BorderFrameView borderView;
    private int attachedDisplayId = -1;

    private WindowManager pillWindowManager;
    private LinearLayout pillView;
    private GradientDrawable pillBgDrawable;
    private TextView pillDotView;
    private TextView pillLabelView;
    private int pillDisplayId = -1;

    private ValueAnimator pulseAnimator;
    private ValueAnimator stripeAnimator;
    private ValueAnimator blinkAnimator;

    private int actingColor = DEFAULT_ACTING_COLOR;
    private int thinkingColor = DEFAULT_THINKING_COLOR;
    private int strokeDp = 5;
    private boolean showPill = true;
    private boolean showing = false;
    private int targetDisplayId = Display.DEFAULT_DISPLAY;
    private OverlayState currentState = OverlayState.THINKING;
    private String currentLabel = "Idle · Thinking";

    private float pulseAlpha = 1.0f;
    private float stripePhase = 0.0f;
    private float blinkIntensity = 0.0f;

    private final Runnable autoHideRunnable = this::hideImmediate;
    private final Runnable transitionToThinkingRunnable = () -> {
        if (showing && currentState == OverlayState.ACTING) {
            currentState = OverlayState.THINKING;
            currentLabel = "Thinking…";
            updatePillAppearance();
            invalidateBorder();
        }
    };

    public ControlOverlayManager(Context ctx, StopCallback stopCallback) {
        this.ctx = ctx.getApplicationContext();
        this.displayManager = (DisplayManager) this.ctx.getSystemService(Context.DISPLAY_SERVICE);
        this.stopCallback = stopCallback;
    }

    public boolean isShowing() {
        return showing;
    }

    public int getTargetDisplayId() {
        return targetDisplayId;
    }

    public void updateStyle(int actingColor, int thicknessDp, boolean showFloatingPill) {
        mainHandler.post(() -> {
            this.actingColor = actingColor;
            this.strokeDp = Math.max(2, Math.min(10, thicknessDp));
            this.showPill = showFloatingPill;
            invalidateBorder();
            if (showing) {
                if (this.showPill && pillView == null) {
                    attachPill(targetDisplayId);
                } else if (!this.showPill && pillView != null) {
                    detachPill();
                } else {
                    updatePillAppearance();
                }
            }
        });
    }

    public void show(final String label, final long autoHideMs) {
        showState(OverlayState.ACTING, label, Display.DEFAULT_DISPLAY, autoHideMs);
    }

    public void showState(final OverlayState state, final String label, final int displayId, final long autoHideMs) {
        mainHandler.post(() -> {
            if (!Settings.canDrawOverlays(ctx)) {
                return;
            }
            mainHandler.removeCallbacks(autoHideRunnable);
            mainHandler.removeCallbacks(transitionToThinkingRunnable);

            int resolvedDisplay = resolveTargetDisplayId(displayId);
            boolean displayChanged = (resolvedDisplay != attachedDisplayId);

            this.targetDisplayId = resolvedDisplay;
            this.currentState = (state != null) ? state : OverlayState.THINKING;
            this.currentLabel = cleanLabel(label, this.currentState == OverlayState.ACTING ? "Controlling screen" : "Thinking…");

            if (borderView == null || displayChanged) {
                detachBorder();
                attachBorder(resolvedDisplay);
            } else {
                invalidateBorder();
            }

            if (showPill) {
                if (pillView == null || pillDisplayId != resolvedDisplay) {
                    detachPill();
                    attachPill(resolvedDisplay);
                }
                updatePillAppearance();
            } else if (pillView != null) {
                detachPill();
            }

            startAnimators();
            showing = (borderView != null);

            if (this.currentState == OverlayState.ACTING) {
                // After an active click/swipe/input, smoothly transition back to THINKING
                mainHandler.postDelayed(transitionToThinkingRunnable, 2600L);
            }
            if (autoHideMs > 0) {
                mainHandler.postDelayed(autoHideRunnable, autoHideMs);
            }
        });
    }

    public void showCaptureFlash(final String label) {
        showCaptureFlash(label, targetDisplayId);
    }

    public void showCaptureFlash(final String label, final int displayId) {
        mainHandler.post(() -> {
            if (!Settings.canDrawOverlays(ctx)) {
                return;
            }
            final boolean wasShowing = showing;
            int resolvedDisplay = resolveTargetDisplayId(displayId);
            if (!wasShowing || borderView == null || resolvedDisplay != attachedDisplayId) {
                targetDisplayId = resolvedDisplay;
                detachBorder();
                attachBorder(resolvedDisplay);
                if (showPill) {
                    detachPill();
                    attachPill(resolvedDisplay);
                }
                startAnimators();
                showing = (borderView != null);
            }

            final String previousLabel = currentLabel;
            currentLabel = cleanLabel(label, "Capturing screen");
            updatePillAppearance();
            triggerBlinkAnimation(() -> {
                if (wasShowing) {
                    currentLabel = previousLabel;
                    updatePillAppearance();
                } else {
                    hideImmediate();
                }
            });
        });
    }

    public void hide() {
        mainHandler.post(this::hideImmediate);
    }

    private void hideImmediate() {
        mainHandler.removeCallbacks(autoHideRunnable);
        mainHandler.removeCallbacks(transitionToThinkingRunnable);
        stopAnimators();
        detachBorder();
        detachPill();
        showing = false;
    }

    private int resolveTargetDisplayId(int requestedDisplayId) {
        if (displayManager == null) {
            return Display.DEFAULT_DISPLAY;
        }
        Display d = displayManager.getDisplay(requestedDisplayId);
        if (d != null && d.getState() != Display.STATE_OFF) {
            if (d.getDisplayId() == Display.DEFAULT_DISPLAY || (d.getFlags() & Display.FLAG_PRIVATE) == 0) {
                return d.getDisplayId();
            }
        }
        return Display.DEFAULT_DISPLAY;
    }

    private Context contextForDisplay(int displayId) {
        if (displayManager != null && displayId != Display.DEFAULT_DISPLAY) {
            Display d = displayManager.getDisplay(displayId);
            if (d != null && d.getState() != Display.STATE_OFF) {
                try {
                    return ctx.createDisplayContext(d);
                } catch (Exception ignored) {}
            }
        }
        return ctx;
    }

    private void attachBorder(int displayId) {
        Context targetCtx = contextForDisplay(displayId);
        WindowManager wm = (WindowManager) targetCtx.getSystemService(Context.WINDOW_SERVICE);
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
        // Never override or trigger auto-rotate; defer strictly to the underlying window
        lp.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_BEHIND;
        if (Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        try {
            wm.addView(view, lp);
            borderWindowManager = wm;
            borderView = view;
            attachedDisplayId = displayId;
        } catch (Exception ignored) {
            borderWindowManager = null;
            borderView = null;
            attachedDisplayId = -1;
        }
    }

    private void detachBorder() {
        if (borderView != null && borderWindowManager != null) {
            try { borderWindowManager.removeView(borderView); } catch (Exception ignored) {}
        }
        borderView = null;
        borderWindowManager = null;
        attachedDisplayId = -1;
    }

    private void attachPill(int displayId) {
        if (pillView != null) return;
        Context pillCtx = contextForDisplay(displayId);
        pillWindowManager = (WindowManager) pillCtx.getSystemService(Context.WINDOW_SERVICE);
        if (pillWindowManager == null) return;

        LinearLayout pill = new LinearLayout(pillCtx);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(12), dp(6), dp(8), dp(6));

        pillBgDrawable = new GradientDrawable();
        pillBgDrawable.setColor(Color.argb(235, 17, 22, 31));
        pillBgDrawable.setStroke(dp(1), getStateColor());
        pillBgDrawable.setCornerRadius(dp(20));
        pill.setBackground(pillBgDrawable);

        pillDotView = new TextView(pillCtx);
        pillDotView.setText("● ");
        pillDotView.setTextColor(getStateColor());
        pillDotView.setTextSize(12f);
        pill.addView(pillDotView);

        pillLabelView = new TextView(pillCtx);
        pillLabelView.setText("Pocket AGY · " + currentLabel);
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
        lp.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_BEHIND;
        try {
            pillWindowManager.addView(pill, lp);
            pillView = pill;
            pillDisplayId = displayId;
        } catch (Exception ignored) {
            pillView = null;
            pillDisplayId = -1;
        }
    }

    private void detachPill() {
        if (pillView != null && pillWindowManager != null) {
            try { pillWindowManager.removeView(pillView); } catch (Exception ignored) {}
        }
        pillView = null;
        pillBgDrawable = null;
        pillDotView = null;
        pillLabelView = null;
        pillWindowManager = null;
        pillDisplayId = -1;
    }

    private void updatePillAppearance() {
        int color = (blinkIntensity > 0.25f) ? CAPTURE_BLINK_GLOW : getStateColor();
        if (pillBgDrawable != null) {
            pillBgDrawable.setStroke(dp(1), color);
        }
        if (pillDotView != null) {
            pillDotView.setTextColor(color);
        }
        if (pillLabelView != null) {
            String prefix = (targetDisplayId != Display.DEFAULT_DISPLAY) ? "DeX · " : "";
            pillLabelView.setText(prefix + "Pocket AGY · " + currentLabel);
        }
    }

    private int getStateColor() {
        return (currentState == OverlayState.ACTING) ? actingColor : thinkingColor;
    }

    private void invalidateBorder() {
        if (borderView != null) {
            borderView.invalidate();
        }
    }

    private void startAnimators() {
        if (pulseAnimator == null) {
            pulseAnimator = ValueAnimator.ofFloat(0.62f, 1.0f);
            pulseAnimator.setDuration(900);
            pulseAnimator.setRepeatMode(ValueAnimator.REVERSE);
            pulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            pulseAnimator.addUpdateListener(anim -> {
                pulseAlpha = (Float) anim.getAnimatedValue();
                invalidateBorder();
            });
            pulseAnimator.start();
        }
        if (stripeAnimator == null) {
            stripeAnimator = ValueAnimator.ofFloat(0f, 1f);
            stripeAnimator.setDuration(750);
            stripeAnimator.setInterpolator(new LinearInterpolator());
            stripeAnimator.setRepeatCount(ValueAnimator.INFINITE);
            stripeAnimator.addUpdateListener(anim -> {
                stripePhase = (Float) anim.getAnimatedValue();
                if (currentState == OverlayState.ACTING) {
                    invalidateBorder();
                }
            });
            stripeAnimator.start();
        }
    }

    private void stopAnimators() {
        if (pulseAnimator != null) {
            pulseAnimator.cancel();
            pulseAnimator = null;
        }
        if (stripeAnimator != null) {
            stripeAnimator.cancel();
            stripeAnimator = null;
        }
        if (blinkAnimator != null) {
            blinkAnimator.cancel();
            blinkAnimator = null;
        }
        blinkIntensity = 0f;
    }

    private void triggerBlinkAnimation(final Runnable onComplete) {
        if (blinkAnimator != null) {
            blinkAnimator.cancel();
        }
        // Double-flash strobe: 0 -> 1 -> 0 -> 1 -> 0 over ~520ms
        blinkAnimator = ValueAnimator.ofFloat(0f, 1f, 0f, 1f, 0f);
        blinkAnimator.setDuration(520);
        blinkAnimator.addUpdateListener(anim -> {
            blinkIntensity = (Float) anim.getAnimatedValue();
            invalidateBorder();
            updatePillAppearance();
            if (anim.getAnimatedFraction() >= 1.0f && onComplete != null) {
                blinkIntensity = 0f;
                onComplete.run();
            }
        });
        blinkAnimator.start();
    }

    private String cleanLabel(String label, String fallback) {
        if (label == null) return fallback;
        String trimmed = label.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    private class BorderFrameView extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint blinkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Matrix stripeMatrix = new Matrix();
        private LinearGradient stripeShader;
        private int lastShaderColor = 0;

        BorderFrameView(Context context) {
            super(context);
            glowPaint.setStyle(Paint.Style.STROKE);
            corePaint.setStyle(Paint.Style.STROKE);
            blinkPaint.setStyle(Paint.Style.STROKE);
        }

        private LinearGradient getStripeShader(int baseColor, float periodPx) {
            if (stripeShader == null || lastShaderColor != baseColor) {
                lastShaderColor = baseColor;
                int lightStripe = blendWithWhite(baseColor, 0.55f);
                int darkStripe = darkenColor(baseColor, 0.72f);
                stripeShader = new LinearGradient(
                    0f, 0f, periodPx, periodPx,
                    new int[] { darkStripe, lightStripe, darkStripe },
                    new float[] { 0f, 0.5f, 1f },
                    Shader.TileMode.REPEAT
                );
            }
            return stripeShader;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            float strokePx = dp(strokeDp);
            float glowPx = strokePx * 2.5f;
            float inset = strokePx / 2f;
            float radius = dp(18);
            rect.set(inset, inset, w - inset, h - inset);

            int baseColor = getStateColor();

            // Outer soft glow
            glowPaint.setShader(null);
            glowPaint.setColor(baseColor);
            glowPaint.setStrokeWidth(glowPx);
            glowPaint.setAlpha(Math.round(85 * pulseAlpha));
            canvas.drawRoundRect(rect, radius, radius, glowPaint);

            // Core border: animated moving stripes when ACTING, solid breathing glow when THINKING
            if (currentState == OverlayState.ACTING) {
                float periodPx = dp(24);
                LinearGradient shader = getStripeShader(baseColor, periodPx);
                float shift = stripePhase * periodPx;
                stripeMatrix.setTranslate(shift, shift);
                shader.setLocalMatrix(stripeMatrix);
                corePaint.setShader(shader);
                corePaint.setAlpha(245);
            } else {
                corePaint.setShader(null);
                corePaint.setColor(baseColor);
                corePaint.setAlpha(Math.round(220 * pulseAlpha));
            }
            corePaint.setStrokeWidth(strokePx);
            canvas.drawRoundRect(rect, radius, radius, corePaint);

            // Crisp blink overlay when taking a screenshot or reading UI hierarchy
            if (blinkIntensity > 0.01f) {
                blinkPaint.setColor(CAPTURE_BLINK_GLOW);
                blinkPaint.setStrokeWidth(strokePx * 3.0f);
                blinkPaint.setAlpha(Math.round(180 * blinkIntensity));
                canvas.drawRoundRect(rect, radius, radius, blinkPaint);

                blinkPaint.setColor(CAPTURE_BLINK_COLOR);
                blinkPaint.setStrokeWidth(strokePx * 1.35f);
                blinkPaint.setAlpha(Math.round(255 * blinkIntensity));
                canvas.drawRoundRect(rect, radius, radius, blinkPaint);
            }
        }
    }

    private static int blendWithWhite(int color, float ratio) {
        int r = Math.round(Color.red(color) + (255 - Color.red(color)) * ratio);
        int g = Math.round(Color.green(color) + (255 - Color.green(color)) * ratio);
        int b = Math.round(Color.blue(color) + (255 - Color.blue(color)) * ratio);
        return Color.argb(255, Math.min(255, r), Math.min(255, g), Math.min(255, b));
    }

    private static int darkenColor(int color, float factor) {
        int r = Math.round(Color.red(color) * factor);
        int g = Math.round(Color.green(color) * factor);
        int b = Math.round(Color.blue(color) * factor);
        return Color.argb(255, Math.max(0, r), Math.max(0, g), Math.max(0, b));
    }
}
