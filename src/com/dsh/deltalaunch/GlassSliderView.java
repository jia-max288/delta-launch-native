package com.dsh.deltalaunch;

import android.view.animation.PathInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;

/**
 * The glass slider from the previous native build, floating over the user's
 * Delta Force backdrop. The printed swatch panel is gone; the lens samples the
 * image behind it. Everything is native Canvas rendering.
 */
public class GlassSliderView extends View {

    public interface OnConfirmListener {
        void onConfirmed();
    }

    public interface OnServerChoiceListener {
        void onServerChosen(int index);

        void onServerChoiceCancelled();
    }

    private static final int SERVER_TARGET_NONE = -2;
    private static final int SERVER_TARGET_CANCEL = -1;
    private static final int SERVER_TARGET_INSIDE = -3;

    private static final int COLOR_INK = 0xFF1B1814;
    private static final int COLOR_LABEL = 0xFFF2EBDD;
    private static final int COLOR_LABEL_CONFIRMED = 0xFFFFFFFF;
    private static final int COLOR_LABEL_INACTIVE = 0x80F2EBDD;
    private static final int COLOR_LANG_SEPARATOR = 0x66F2EBDD;

    private static final int STATE_IDLE = 0;
    private static final int STATE_RELEASE = 1;
    private static final int STATE_CONFIRMED = 2;

    private static final float END = 0.96f;

    private static final float TRACK_H_DP = 80f;
    private static final float KNOB_DP = 64f;
    private static final float INSET_DP = 8f;
    private static final float TRACK_MAX_WIDTH_DP = 480f;
    private static final float TRACK_SIDE_MARGIN_DP = 20f;
    private static final float TRACK_CENTER_FROM_BOTTOM_DP = 80f;
    private static final float LANG_BUTTON_W_DP = 128f;
    private static final float LANG_BUTTON_H_DP = 44f;
    private static final float LANG_BUTTON_MARGIN_DP = 20f;
    private static final float LANG_BUTTON_STRENGTH = 0.35f;
    private static final float SERVER_PANEL_MAX_WIDTH_DP = 400f;
    private static final float SERVER_PANEL_RADIUS_DP = 24f;
    private static final float SERVER_ROW_HEIGHT_DP = 54f;
    private static final float SERVER_PADDING_TOP_DP = 24f;
    private static final float SERVER_TITLE_HEIGHT_DP = 28f;
    private static final float SERVER_TITLE_GAP_DP = 10f;
    private static final float SERVER_PADDING_BOTTOM_DP = 16f;
    private static final float SERVER_SIDE_INSET_DP = 16f;
    private static final float SERVER_CLOSE_SIZE_DP = 44f;
    private static final String LANGUAGE_PREFS = "deltalaunch";
    private static final String PREF_ENGLISH = "english";
    // Centre of the HAAVK symbol + wordmark in the supplied Earth image
    // (measured from the source: bbox x 382..1257, y 300..630 of 1502x928).
    private static final float LOGO_CENTER_X_FRAC = 0.5456f;
    private static final float LOGO_CENTER_Y_FRAC = 0.5011f;
    
    private static final float TRACK_STRENGTH = 0.45f;
    private static final float KNOB_STRENGTH = 0.75f;
    private static final float KNOB_SPREAD = 0.06f;

    private static final float LENS_WIDTH = 1.2f;
    private static final float LENS_BAND = 0.38f;
    private static final float LENS_DEPTH = 0.36f;
    private static final float LENS_LIP_BAND = 0.24f;
    private static final float LENS_LIP = 1.35f;
    private static final float LENS_LIP_POW = 4.5f;
    private static final float LENS_REACH = 1.1f;
    private static final float LENS_PEAK = computeLensPeak();

    private static final int KNOB_BUF_MAX = 208;

    private final float density;
    private final float trackH;
    private final float knobSize;
    private final float inset;
    private final float trackRadius;

    private int viewW;
    private int viewH;
    private int safeLeft;
    private int safeTop;
    private int safeBottom;
    private float travel;

    private Bitmap backgroundBitmap;
    private int[] backgroundPixels;
    private Bitmap sceneBitmap;
    private Bitmap backdropBitmap;
    private int[] backdropPixels;

    private int knobBuf;
    private Bitmap knobBitmap;
    private int[] knobPixels;
    private int[] offRX;
    private int[] offRY;
    private int[] offGX;
    private int[] offGY;
    private int[] offBX;
    private int[] offBY;
    private int[] cover;

    private RectF trackRect;
    private Path trackPath;
    private RectF languageButtonRect;
    private Path languageButtonPath;
    private Bitmap languageButtonBitmap;
    private RectF serverPanelRect;
    private Path serverPanelPath;
    private Bitmap serverPanelBitmap;
    private RectF[] serverRowRects;
    private RectF serverCloseRect;
    private String serverChooserTitle;
    private String[] serverChooserLabels;
    private RectF knobDstRect;
    private Rect knobSrcRect;

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint focusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Paint shadowPaint;
    private Paint veilPaint;
    private Paint borderPaint;
    private final Paint languageTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint languageTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint languageBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint serverTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint serverRowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint serverTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint serverBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint serverDividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path arrowPath = new Path();
    private final Path checkPath = new Path();
    private Path knobCirclePath;

    private float value = 0f;
    private boolean confirmed = false;
    private boolean dragging = false;
    private int activePointerId = -1;
    private float grabOffset = 0f;
    private boolean releaseBuzzed = false;

    private int state = STATE_IDLE;
    private float iconCheck = 0f;
    private float pressAmount = 0f;
    private boolean lensDirty = true;
    private boolean english;
    private boolean languagePressed;
    private int languagePointerId = -1;
    private boolean serverChooserVisible;
    private boolean serverTouchActive;
    private int serverDownTarget = SERVER_TARGET_NONE;
    private int serverPressedRow = -1;
    private OnServerChoiceListener serverChoiceListener;

    private ValueAnimator snapAnimator;
    private ValueAnimator pressAnimator;
    private ValueAnimator iconAnimator;
    private OnConfirmListener confirmListener;
    private boolean confirmNotified = false;

    public GlassSliderView(Context context) {
        this(context, null);
    }

    public GlassSliderView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        trackH = dp(TRACK_H_DP);
        knobSize = dp(KNOB_DP);
        inset = dp(INSET_DP);
        trackRadius = trackH / 2f;
        SharedPreferences prefs = context.getSharedPreferences(LANGUAGE_PREFS, Context.MODE_PRIVATE);
        english = prefs.getBoolean(PREF_ENGLISH, false);

        initPaths();
        initPaints();
        setFocusable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setDefaultFocusHighlightEnabled(false);
        }
        setContentDescription(labelForState(STATE_IDLE));
    }

    public void setOnConfirmListener(OnConfirmListener listener) {
        confirmListener = listener;
    }

    public boolean isEnglish() {
        return english;
    }

    public boolean isServerChooserVisible() {
        return serverChooserVisible;
    }

    public void showServerChooser(String title, String[] labels, OnServerChoiceListener listener) {
        if (labels == null || labels.length == 0) {
            if (listener != null) listener.onServerChoiceCancelled();
            return;
        }
        serverChooserTitle = title;
        serverChooserLabels = labels.clone();
        serverChoiceListener = listener;
        serverChooserVisible = true;
        serverTouchActive = false;
        serverDownTarget = SERVER_TARGET_NONE;
        serverPressedRow = -1;
        languagePressed = false;
        layoutServerChooser();
        buildServerPanel();
        invalidate();
    }

    public void cancelServerChooser() {
        if (!serverChooserVisible) return;
        OnServerChoiceListener listener = serverChoiceListener;
        hideServerChooser();
        if (listener != null) listener.onServerChoiceCancelled();
    }

    private void hideServerChooser() {
        serverChooserVisible = false;
        serverTouchActive = false;
        serverDownTarget = SERVER_TARGET_NONE;
        serverPressedRow = -1;
        serverChoiceListener = null;
        if (serverPanelBitmap != null) {
            serverPanelBitmap.recycle();
            serverPanelBitmap = null;
        }
        invalidate();
    }

    public void setSafeInsets(int left, int top, int right, int bottom) {
        if (left == safeLeft && top == safeTop && bottom == safeBottom) return;
        safeLeft = left;
        safeTop = top;
        safeBottom = bottom;
        if (viewW > 0 && viewH > 0) {
            buildBitmaps();
            lensDirty = true;
            invalidate();
        }
    }

    /** Returns to the idle state after the launched activity comes back. */
    public void resetForReturn() {
        confirmNotified = false;
        cancelSnap();
        dragging = false;
        activePointerId = -1;
        releaseBuzzed = false;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        animatePress(0f);
        confirmed = false;
        setState(STATE_IDLE);
        animateValue(0f);
        lensDirty = true;
        invalidate();
    }

    private void notifyConfirmed() {
        if (confirmNotified) return;
        confirmNotified = true;
        if (confirmListener != null) confirmListener.onConfirmed();
    }

    private float dp(float value) {
        return value * density;
    }

    private static float clamp(float value, float min, float max) {
        return Math.min(max, Math.max(min, value));
    }

    private static float lensProfile(float q) {
        float s = 1f - (1f - q) / LENS_WIDTH;
        float u = clamp((s - (1f - LENS_BAND)) / LENS_BAND, 0f, 1f);
        float v = clamp((s - (1f - LENS_LIP_BAND)) / LENS_LIP_BAND, 0f, 1f);
        float d = (LENS_DEPTH * u * u * (3f - 2f * u)
                + LENS_LIP * (float) Math.pow(v, LENS_LIP_POW)) * LENS_WIDTH;
        if (q <= 0.000001f || d <= 0f) return 0f;
        float cap = q * LENS_REACH;
        float x = d / cap;
        return (cap * x) / (float) Math.pow(1d + Math.pow(x, 4d), 0.25d);
    }

    private static float computeLensPeak() {
        float peak = 0.000001f;
        for (int i = 1; i <= 2000; i++) {
            peak = Math.max(peak, lensProfile(i / 2000f));
        }
        return peak;
    }

    private void initPaths() {
        float s = dp(18f) / 18f;
        arrowPath.moveTo((3.25f - 9f) * s, 0f);
        arrowPath.lineTo((13.75f - 9f) * s, 0f);
        arrowPath.moveTo((9.5f - 9f) * s, (4.75f - 9f) * s);
        arrowPath.lineTo((13.75f - 9f) * s, 0f);
        arrowPath.lineTo((9.5f - 9f) * s, (13.25f - 9f) * s);

        checkPath.moveTo((4.25f - 9f) * s, (9.25f - 9f) * s);
        checkPath.lineTo((7.5f - 9f) * s, (12.5f - 9f) * s);
        checkPath.lineTo((13.75f - 9f) * s, (5.75f - 9f) * s);

        knobCirclePath = new Path();
        knobCirclePath.addCircle(0f, 0f, knobSize / 2f, Path.Direction.CW);
    }

    private void initPaints() {
        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        labelPaint.setTextSize(dp(15f));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setColor(COLOR_LABEL);

        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeWidth(dp(1.5f));
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        iconPaint.setColor(COLOR_LABEL);
        iconPaint.setAlpha(255);

        focusPaint.setStyle(Paint.Style.STROKE);
        focusPaint.setStrokeWidth(dp(2f));
        focusPaint.setColor(COLOR_INK);

        float r = knobSize / 2f;

        shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setShader(new RadialGradient(
                0f, dp(4f), r * 1.9f,
                new int[]{0x5A1B1814, 0x331B1814, 0x001B1814},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));

        veilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        veilPaint.setColor(0x12FFFFFF);

        borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1f, dp(1f)));
        borderPaint.setColor(0x3BFFFFFF);

        languageTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        languageTextPaint.setTextSize(dp(14f));
        languageTextPaint.setTextAlign(Paint.Align.LEFT);
        languageTextPaint.setColor(COLOR_LABEL);

        languageTintPaint.setColor(0x1FFFFFFF);
        languageBorderPaint.setStyle(Paint.Style.STROKE);
        languageBorderPaint.setStrokeWidth(Math.max(1f, dp(1f)));
        languageBorderPaint.setColor(0x4DFFFFFF);

        serverTitlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        serverTitlePaint.setTextSize(dp(18f));
        serverTitlePaint.setTextAlign(Paint.Align.CENTER);
        serverTitlePaint.setColor(COLOR_LABEL);

        serverRowPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        serverRowPaint.setTextSize(dp(16f));
        serverRowPaint.setTextAlign(Paint.Align.LEFT);
        serverRowPaint.setColor(COLOR_LABEL);

        serverTintPaint.setColor(0x4D000000);
        serverBorderPaint.setStyle(Paint.Style.STROKE);
        serverBorderPaint.setStrokeWidth(Math.max(1f, dp(1f)));
        serverBorderPaint.setColor(0x4DFFFFFF);
        serverDividerPaint.setColor(0x2EFFFFFF);
        serverDividerPaint.setStrokeWidth(Math.max(1f, dp(1f)));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = w;
        viewH = h;
        buildBitmaps();
        lensDirty = true;
        invalidate();
    }

    private void releaseBitmaps() {
        if (backgroundBitmap != null) { backgroundBitmap.recycle(); backgroundBitmap = null; }
        if (sceneBitmap != null) { sceneBitmap.recycle(); sceneBitmap = null; }
        if (backdropBitmap != null) { backdropBitmap.recycle(); backdropBitmap = null; }
    }

    private void buildBitmaps() {
        if (viewW <= 0 || viewH <= 0) return;
        releaseBitmaps();
        updateGeometry();
        buildBackground();
        buildLanguageButton();
        buildScene();
        buildBackdrop();
        buildKnobMap();
        if (serverChooserVisible) {
            layoutServerChooser();
            buildServerPanel();
        }
    }

    private void updateGeometry() {
        float maxW = Math.min(dp(TRACK_MAX_WIDTH_DP),
                Math.max(1f, viewW - 2f * dp(TRACK_SIDE_MARGIN_DP)));
        int tw = Math.max(1, Math.round(maxW));
        int th = Math.max(1, Math.round(trackH));
        int centerY = Math.round(viewH - safeBottom - dp(TRACK_CENTER_FROM_BOTTOM_DP));
        int left = (viewW - tw) / 2;
        int top = centerY - th / 2;
        trackRect = new RectF(left, top, left + tw, top + th);
        travel = Math.max(0f, tw - 2f * inset - knobSize);
        trackPath = new Path();
        trackPath.addRoundRect(trackRect, trackRadius, trackRadius, Path.Direction.CW);

        float buttonLeft = safeLeft + dp(LANG_BUTTON_MARGIN_DP);
        float buttonTop = safeTop + dp(LANG_BUTTON_MARGIN_DP);
        float buttonW = dp(LANG_BUTTON_W_DP);
        float buttonH = dp(LANG_BUTTON_H_DP);
        languageButtonRect = new RectF(buttonLeft, buttonTop,
                buttonLeft + buttonW, buttonTop + buttonH);
        languageButtonPath = new Path();
        languageButtonPath.addRoundRect(languageButtonRect, buttonH / 2f, buttonH / 2f,
                Path.Direction.CW);
    }

    private void buildBackground() {
        backgroundBitmap = Bitmap.createBitmap(viewW, viewH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(backgroundBitmap);
        c.drawColor(Color.BLACK);

        Bitmap background = decodeBackground();
        if (background != null) {
            float bgW = background.getWidth();
            float bgH = background.getHeight();
            float logoX = bgW * LOGO_CENTER_X_FRAC;
            float logoY = bgH * LOGO_CENTER_Y_FRAC;
            // Smallest scale that both covers the screen and puts the HAAVK
            // logo at the exact screen centre.
            float scale = Math.max(
                    Math.max(viewW / (2f * logoX), viewW / (2f * (bgW - logoX))),
                    Math.max(viewH / (2f * logoY), viewH / (2f * (bgH - logoY))));
            float dw = bgW * scale;
            float dh = bgH * scale;
            float left = viewW / 2f - logoX * scale;
            float top = viewH / 2f - logoY * scale;
            RectF dst = new RectF(left, top, left + dw, top + dh);
            c.drawBitmap(background, null, dst, bitmapPaint);
            background.recycle();
        }

        Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);
        scrim.setShader(new LinearGradient(0f, viewH * 0.45f, 0f, viewH,
                new int[]{0x00000000, 0x7F000000, 0xC0000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0f, viewH * 0.45f, viewW, viewH, scrim);

        backgroundPixels = new int[viewW * viewH];
        backgroundBitmap.getPixels(backgroundPixels, 0, viewW, 0, 0, viewW, viewH);
    }

    private Bitmap decodeBackground() {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(getResources(), R.drawable.earth_bg, bounds);
            int sample = 1;
            while (bounds.outWidth > 0 && bounds.outHeight > 0
                    && bounds.outWidth / (sample * 2) >= viewW
                    && bounds.outHeight / (sample * 2) >= viewH) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeResource(getResources(), R.drawable.earth_bg, options);
        } catch (Exception e) {
            return null;
        }
    }

    private void buildLanguageButton() {
        if (languageButtonRect == null || backgroundPixels == null) return;
        if (languageButtonBitmap != null) {
            languageButtonBitmap.recycle();
            languageButtonBitmap = null;
        }
        int bw = Math.max(1, Math.round(languageButtonRect.width()));
        int bh = Math.max(1, Math.round(languageButtonRect.height()));
        int left = Math.round(languageButtonRect.left);
        int top = Math.round(languageButtonRect.top);
        int[] pixels = new int[bw * bh];
        float hw = bw / 2f;
        float hh = bh / 2f;
        float radius = hh;
        float ix = hw - radius;

        for (int y = 0; y < bh; y++) {
            float py = (y + 0.5f) - hh;
            float ay = Math.abs(py);
            for (int x = 0; x < bw; x++) {
                float px = (x + 0.5f) - hw;
                float ax = Math.abs(px);
                float qx = ax - ix;
                float qy = ay;
                float outside = (float) Math.sqrt(
                        Math.max(qx, 0f) * Math.max(qx, 0f)
                                + Math.max(qy, 0f) * Math.max(qy, 0f))
                        + Math.min(Math.max(qx, qy), 0f) - radius;
                float coverage = clamp(0.5f - outside, 0f, 1f);
                if (coverage <= 0f) {
                    pixels[y * bw + x] = 0;
                    continue;
                }
                float nx = 0f;
                float ny = 0f;
                if (ax > ix && ay > 0f) {
                    float dx = Math.signum(px) * ix - px;
                    float dy = -py;
                    float len = (float) Math.sqrt(dx * dx + dy * dy);
                    if (len > 0.0001f) {
                        nx = dx / len;
                        ny = dy / len;
                    }
                } else if (ay > 0f) {
                    ny = -Math.signum(py);
                } else if (ax > ix) {
                    nx = -Math.signum(px);
                }
                float q = clamp(1f + outside / radius, 0f, 1f);
                float disp = LANG_BUTTON_STRENGTH * radius
                        * (lensProfile(q) / LENS_PEAK);
                int sx = left + (int) Math.floor(x + 0.5f + nx * disp);
                int sy = top + (int) Math.floor(y + 0.5f + ny * disp);
                if (sx < 0) sx = 0;
                else if (sx >= viewW) sx = viewW - 1;
                if (sy < 0) sy = 0;
                else if (sy >= viewH) sy = viewH - 1;
                int color = backgroundPixels[sy * viewW + sx];
                int alpha = Math.round(coverage * 255f);
                pixels[y * bw + x] = (alpha << 24) | (color & 0x00FFFFFF);
            }
        }
        languageButtonBitmap = Bitmap.createBitmap(pixels, bw, bh, Bitmap.Config.ARGB_8888);
    }

    private void layoutServerChooser() {
        if (serverChooserLabels == null || viewW <= 0 || viewH <= 0) return;
        int n = serverChooserLabels.length;
        float panelW = Math.min(dp(SERVER_PANEL_MAX_WIDTH_DP),
                Math.max(dp(240f), viewW - dp(64f)));
        float rowH = dp(SERVER_ROW_HEIGHT_DP);
        float panelH = dp(SERVER_PADDING_TOP_DP) + dp(SERVER_TITLE_HEIGHT_DP)
                + dp(SERVER_TITLE_GAP_DP) + n * rowH + dp(SERVER_PADDING_BOTTOM_DP);
        float left = (viewW - panelW) / 2f;
        float top = (viewH - panelH) / 2f;
        serverPanelRect = new RectF(left, top, left + panelW, top + panelH);
        float radius = dp(SERVER_PANEL_RADIUS_DP);
        serverPanelPath = new Path();
        serverPanelPath.addRoundRect(serverPanelRect, radius, radius, Path.Direction.CW);

        float rowLeft = left + dp(SERVER_SIDE_INSET_DP);
        float rowRight = left + panelW - dp(SERVER_SIDE_INSET_DP);
        float y = top + dp(SERVER_PADDING_TOP_DP) + dp(SERVER_TITLE_HEIGHT_DP)
                + dp(SERVER_TITLE_GAP_DP);
        serverRowRects = new RectF[n];
        for (int i = 0; i < n; i++) {
            serverRowRects[i] = new RectF(rowLeft, y, rowRight, y + rowH);
            y += rowH;
        }

        float close = dp(SERVER_CLOSE_SIZE_DP);
        serverCloseRect = new RectF(left + panelW - dp(8f) - close, top + dp(4f),
                left + panelW - dp(8f), top + dp(4f) + close);
    }

    private void buildServerPanel() {
        if (serverPanelRect == null) return;
        if (serverPanelBitmap != null) {
            serverPanelBitmap.recycle();
            serverPanelBitmap = null;
        }
        int pw = Math.max(1, Math.round(serverPanelRect.width()));
        int ph = Math.max(1, Math.round(serverPanelRect.height()));
        int left = Math.round(serverPanelRect.left);
        int top = Math.round(serverPanelRect.top);
        int[] pixels = new int[pw * ph];
        float hw = pw / 2f;
        float hh = ph / 2f;
        float radius = Math.min(dp(SERVER_PANEL_RADIUS_DP), Math.min(hw, hh));
        float ix = hw - radius;
        float iy = hh - radius;

        for (int y = 0; y < ph; y++) {
            float py = (y + 0.5f) - hh;
            float ay = Math.abs(py);
            for (int x = 0; x < pw; x++) {
                float px = (x + 0.5f) - hw;
                float ax = Math.abs(px);
                float qx = ax - ix;
                float qy = ay - iy;
                float outside = (float) Math.sqrt(
                        Math.max(qx, 0f) * Math.max(qx, 0f)
                                + Math.max(qy, 0f) * Math.max(qy, 0f))
                        + Math.min(Math.max(qx, qy), 0f) - radius;
                float coverage = clamp(0.5f - outside, 0f, 1f);
                if (coverage <= 0f) {
                    pixels[y * pw + x] = 0;
                    continue;
                }
                float nx = 0f;
                float ny = 0f;
                if (ax > ix && ay > iy) {
                    float dx = Math.signum(px) * ix - px;
                    float dy = Math.signum(py) * iy - py;
                    float len = (float) Math.sqrt(dx * dx + dy * dy);
                    if (len > 0.0001f) {
                        nx = dx / len;
                        ny = dy / len;
                    }
                } else if (ay > iy) {
                    ny = -Math.signum(py);
                } else if (ax > ix) {
                    nx = -Math.signum(px);
                }
                float q = clamp(1f + outside / radius, 0f, 1f);
                float disp = 0.45f * radius * (lensProfile(q) / LENS_PEAK);
                int sx = left + (int) Math.floor(x + 0.5f + nx * disp);
                int sy = top + (int) Math.floor(y + 0.5f + ny * disp);
                if (sx < 0) sx = 0;
                else if (sx >= viewW) sx = viewW - 1;
                if (sy < 0) sy = 0;
                else if (sy >= viewH) sy = viewH - 1;
                int color = backgroundPixels[sy * viewW + sx];
                int red = (int) (((color >> 16) & 0xFF) * 0.65f);
                int green = (int) (((color >> 8) & 0xFF) * 0.65f);
                int blue = (int) ((color & 0xFF) * 0.65f);
                int alpha = Math.round(coverage * 255f);
                pixels[y * pw + x] = (alpha << 24) | (red << 16) | (green << 8) | blue;
            }
        }
        serverPanelBitmap = Bitmap.createBitmap(pixels, pw, ph, Bitmap.Config.ARGB_8888);
    }

    private void buildScene() {
        sceneBitmap = Bitmap.createBitmap(viewW, viewH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(sceneBitmap);
        c.drawBitmap(backgroundBitmap, 0f, 0f, null);

        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(0x101B1814);
        shadow.setShadowLayer(dp(12f), 0f, dp(4f), 0x331B1814);
        c.drawRoundRect(trackRect, trackRadius, trackRadius, shadow);

        int trackPixelW = Math.max(1, Math.round(trackRect.width()));
        int trackPixelH = Math.max(1, Math.round(trackRect.height()));
        int left = Math.round(trackRect.left);
        int top = Math.round(trackRect.top);
        int[] trackPixels = new int[trackPixelW * trackPixelH];
        float hw = trackPixelW / 2f;
        float hh = trackPixelH / 2f;
        float ix = hw - trackRadius;
        float iy = hh - trackRadius;

        for (int y = 0; y < trackPixelH; y++) {
            float py = (y + 0.5f) - hh;
            float ay = Math.abs(py);
            for (int x = 0; x < trackPixelW; x++) {
                float px = (x + 0.5f) - hw;
                float ax = Math.abs(px);

                float qx = ax - ix;
                float qy = ay - iy;
                float outside = (float) Math.sqrt(
                        Math.max(qx, 0f) * Math.max(qx, 0f)
                                + Math.max(qy, 0f) * Math.max(qy, 0f))
                        + Math.min(Math.max(qx, qy), 0f) - trackRadius;
                float coverage = clamp(0.5f - outside, 0f, 1f);
                if (coverage <= 0f) {
                    trackPixels[y * trackPixelW + x] = 0;
                    continue;
                }

                float nx = 0f;
                float ny = 0f;
                if (ax > ix && ay > iy) {
                    float dx = Math.signum(px) * ix - px;
                    float dy = Math.signum(py) * iy - py;
                    float len = (float) Math.sqrt(dx * dx + dy * dy);
                    if (len > 0.0001f) {
                        nx = dx / len;
                        ny = dy / len;
                    }
                } else if (ay > iy) {
                    ny = -Math.signum(py);
                } else if (ax > ix) {
                    nx = -Math.signum(px);
                }

                float q = clamp(1f + outside / trackRadius, 0f, 1f);
                float prof = lensProfile(q) / LENS_PEAK;
                float disp = TRACK_STRENGTH * trackRadius * prof;
                int sx = (int) Math.floor(x + 0.5f + nx * disp);
                int sy = (int) Math.floor(y + 0.5f + ny * disp);
                int fullX = left + sx;
                int fullY = top + sy;
                if (fullX < 0) fullX = 0; else if (fullX >= viewW) fullX = viewW - 1;
                if (fullY < 0) fullY = 0; else if (fullY >= viewH) fullY = viewH - 1;

                int color = backgroundPixels[fullY * viewW + fullX];
                int alpha = Math.round(coverage * 255f);
                trackPixels[y * trackPixelW + x] = (alpha << 24) | (color & 0x00FFFFFF);
            }
        }

        Bitmap trackBitmap = Bitmap.createBitmap(trackPixels, trackPixelW, trackPixelH, Bitmap.Config.ARGB_8888);
        c.drawBitmap(trackBitmap, trackRect.left, trackRect.top, null);
        trackBitmap.recycle();

        Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tint.setColor(0x0FFFFFFF);
        c.save();
        c.clipPath(trackPath);
        c.drawRect(trackRect, tint);
        c.restore();

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Math.max(1f, dp(1f)));
        border.setColor(0x3BFFFFFF);
        c.drawRoundRect(trackRect, trackRadius, trackRadius, border);
    }

    private void buildBackdrop() {
        if (sceneBitmap == null || viewW <= 0 || viewH <= 0) return;
        if (backdropBitmap == null) {
            backdropBitmap = Bitmap.createBitmap(viewW, viewH, Bitmap.Config.ARGB_8888);
            backdropPixels = new int[viewW * viewH];
        }
        Canvas c = new Canvas(backdropBitmap);
        c.drawBitmap(sceneBitmap, 0f, 0f, null);
        drawLabel(c);
        backdropBitmap.getPixels(backdropPixels, 0, viewW, 0, 0, viewW, viewH);
        lensDirty = true;
    }

    private String labelForState(int s) {
        if (english) {
            if (s == STATE_RELEASE || s == STATE_CONFIRMED) return "Preparing to launch…";
            return "Launch Delta Force";
        }
        if (s == STATE_RELEASE || s == STATE_CONFIRMED) return "准备启动…";
        return "启动三角洲";
    }

    private void drawLabel(Canvas c) {
        labelPaint.setColor(state == STATE_CONFIRMED ? COLOR_LABEL_CONFIRMED : COLOR_LABEL);
        Paint.FontMetrics fm = labelPaint.getFontMetrics();
        float baseline = trackRect.centerY() - (fm.ascent + fm.descent) / 2f;
        c.drawText(labelForState(state), trackRect.centerX(), baseline, labelPaint);
    }

    private void toggleLanguage() {
        english = !english;
        SharedPreferences prefs = getContext().getSharedPreferences(LANGUAGE_PREFS, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(PREF_ENGLISH, english).apply();
        if (sceneBitmap != null) {
            buildBackdrop();
        }
        setContentDescription(labelForState(state));
        lensDirty = true;
        invalidate();
    }

    private void buildKnobMap() {
        int n = Math.min(Math.round(knobSize), KNOB_BUF_MAX);
        if (n < 2) n = 2;
        if ((n & 1) == 1) n--;
        knobBuf = n;
        if (knobBitmap != null) knobBitmap.recycle();
        knobBitmap = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        knobPixels = new int[n * n];
        offRX = new int[n * n];
        offRY = new int[n * n];
        offGX = new int[n * n];
        offGY = new int[n * n];
        offBX = new int[n * n];
        offBY = new int[n * n];
        cover = new int[n * n];

        float fullR = knobSize / 2f;
        float strengthR = KNOB_STRENGTH * (1f - KNOB_SPREAD);
        float strengthG = KNOB_STRENGTH;
        float strengthB = KNOB_STRENGTH * (1f + KNOB_SPREAD);

        for (int j = 0; j < n; j++) {
            float ny = ((j + 0.5f) / n) * 2f - 1f;
            for (int i = 0; i < n; i++) {
                int idx = j * n + i;
                float nx = ((i + 0.5f) / n) * 2f - 1f;
                float r = (float) Math.sqrt(nx * nx + ny * ny);
                if (r > 1f) {
                    cover[idx] = 0;
                    continue;
                }
                cover[idx] = Math.round(clamp((1f - r) * (n / 2f) + 0.5f, 0f, 1f) * 255f);
                float q = Math.min(1f, r);
                float prof = lensProfile(q) / LENS_PEAK;
                float factorR = 1f;
                float factorG = 1f;
                float factorB = 1f;
                if (r > 0.00001f) {
                    factorR = 1f - strengthR * prof / r;
                    factorG = 1f - strengthG * prof / r;
                    factorB = 1f - strengthB * prof / r;
                }
                offRX[idx] = Math.round(nx * factorR * fullR);
                offRY[idx] = Math.round(ny * factorR * fullR);
                offGX[idx] = Math.round(nx * factorG * fullR);
                offGY[idx] = Math.round(ny * factorG * fullR);
                offBX[idx] = Math.round(nx * factorB * fullR);
                offBY[idx] = Math.round(ny * factorB * fullR);
            }
        }

        knobDstRect = new RectF(-fullR, -fullR, fullR, fullR);
        knobSrcRect = new Rect(0, 0, n, n);
    }

    private void updateKnobLens() {
        if (backdropPixels == null || cover == null) return;
        int n = knobBuf;
        int cx = Math.round(knobCenterX());
        int cy = Math.round(knobCenterY());
        int w = viewW;
        int h = viewH;
        int[] src = backdropPixels;

        for (int idx = 0; idx < n * n; idx++) {
            int cov = cover[idx];
            if (cov == 0) {
                knobPixels[idx] = 0;
                continue;
            }
            int xr = cx + offRX[idx];
            int yr = cy + offRY[idx];
            int xg = cx + offGX[idx];
            int yg = cy + offGY[idx];
            int xb = cx + offBX[idx];
            int yb = cy + offBY[idx];
            if (xr < 0) xr = 0; else if (xr >= w) xr = w - 1;
            if (yr < 0) yr = 0; else if (yr >= h) yr = h - 1;
            if (xg < 0) xg = 0; else if (xg >= w) xg = w - 1;
            if (yg < 0) yg = 0; else if (yg >= h) yg = h - 1;
            if (xb < 0) xb = 0; else if (xb >= w) xb = w - 1;
            if (yb < 0) yb = 0; else if (yb >= h) yb = h - 1;

            int pr = src[yr * w + xr];
            int pg = src[yg * w + xg];
            int pb = src[yb * w + xb];
            int red = (pr >> 16) & 0xFF;
            int green = (pg >> 8) & 0xFF;
            int blue = pb & 0xFF;
            knobPixels[idx] = (cov << 24) | (red << 16) | (green << 8) | blue;
        }
        knobBitmap.setPixels(knobPixels, 0, n, 0, 0, n, n);
    }

    private float knobCenterX() {
        return trackRect.left + inset + knobSize / 2f + value * travel;
    }

    private float knobCenterY() {
        return trackRect.centerY();
    }

    private void setState(int newState) {
        if (state == newState) return;
        state = newState;
        if (sceneBitmap != null) {
            buildBackdrop();
        }
        lensDirty = true;
        invalidate();
        animateIcon(newState == STATE_IDLE ? 0f : 1f);
        setContentDescription(labelForState(newState));
    }

    private void animateIcon(float target) {
        if (iconAnimator != null) iconAnimator.cancel();
        if (Math.abs(iconCheck - target) < 0.0001f) {
            iconCheck = target;
            return;
        }
        iconAnimator = ValueAnimator.ofFloat(iconCheck, target);
        iconAnimator.setDuration(160);
        iconAnimator.setInterpolator(new DecelerateInterpolator());
        iconAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                iconCheck = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        iconAnimator.start();
    }

    private void animatePress(float target) {
        if (pressAnimator != null) pressAnimator.cancel();
        if (Math.abs(pressAmount - target) < 0.0001f) {
            pressAmount = target;
            invalidate();
            return;
        }
        pressAnimator = ValueAnimator.ofFloat(pressAmount, target);
        pressAnimator.setDuration(140);
        pressAnimator.setInterpolator(new DecelerateInterpolator());
        pressAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                pressAmount = (Float) animation.getAnimatedValue();
                invalidate();
            }
        });
        pressAnimator.start();
    }

    private void animateValue(float target) {
        if (snapAnimator != null) snapAnimator.cancel();
        if (Math.abs(value - target) < 0.0005f) {
            value = target;
            lensDirty = true;
            invalidate();
            return;
        }
        snapAnimator = ValueAnimator.ofFloat(value, target);
        snapAnimator.setDuration(320);
        snapAnimator.setInterpolator(new PathInterpolator(0.22f, 0.9f, 0.24f, 1f));
        snapAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                value = (Float) animation.getAnimatedValue();
                lensDirty = true;
                invalidate();
            }
        });
        snapAnimator.start();
    }

    private void cancelSnap() {
        if (snapAnimator != null) {
            snapAnimator.cancel();
            snapAnimator = null;
        }
    }

    private void haptic(int constant) {
        performHapticFeedback(constant);
    }

    private void hapticConfirm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        } else {
            performHapticFeedback(HapticFeedbackConstants.GESTURE_END);
        }
    }

    private void updateDrag(float x) {
        if (travel <= 0f) return;
        value = clamp((x - grabOffset - inset - knobSize / 2f - trackRect.left) / travel, 0f, 1f);
        if (value < END) confirmed = false;
        int newState = confirmed
                ? STATE_CONFIRMED
                : (dragging && value >= END ? STATE_RELEASE : STATE_IDLE);
        if (newState == STATE_RELEASE && state != STATE_RELEASE && !releaseBuzzed) {
            releaseBuzzed = true;
            haptic(HapticFeedbackConstants.CLOCK_TICK);
        }
        setState(newState);
        lensDirty = true;
        invalidate();
    }

    private void finishDrag(boolean allowConfirm) {
        if (!dragging) return;
        dragging = false;
        activePointerId = -1;
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        animatePress(0f);
        if (allowConfirm && value >= END) {
            confirmed = true;
            setState(STATE_CONFIRMED);
            hapticConfirm();
            animateValue(1f);
            notifyConfirmed();
        } else {
            confirmed = false;
            setState(STATE_IDLE);
            animateValue(0f);
        }
        lensDirty = true;
        invalidate();
    }

    private void stepBy(float delta) {
        if (delta > 0f) {
            if (confirmed) return;
            float next = Math.min(1f, value + delta);
            if (next >= END) {
                confirmed = true;
                setState(STATE_CONFIRMED);
                animateValue(1f);
                notifyConfirmed();
            } else {
                confirmed = false;
                setState(STATE_IDLE);
                animateValue(next);
            }
        } else {
            confirmed = false;
            setState(STATE_IDLE);
            animateValue(Math.max(0f, value + delta));
        }
    }

    private void setConfirmed(boolean confirm) {
        if (confirm) {
            if (confirmed && value >= 0.999f) return;
            confirmed = true;
            setState(STATE_CONFIRMED);
            animateValue(1f);
            notifyConfirmed();
        } else {
            confirmed = false;
            setState(STATE_IDLE);
            animateValue(0f);
        }
    }

    private void toggleConfirmed() {
        setConfirmed(!(confirmed && value >= 0.999f));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (serverChooserVisible) {
            return handleServerTouch(event);
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float x = event.getX();
                float y = event.getY();
                if (!confirmNotified && languageButtonRect != null
                        && languageButtonRect.contains(x, y)) {
                    languagePressed = true;
                    languagePointerId = event.getPointerId(0);
                    invalidate();
                    return true;
                }
                float hit = knobSize / 2f + dp(8f);
                float dx = x - knobCenterX();
                float dy = y - knobCenterY();
                if (dx * dx + dy * dy > hit * hit) return false;
                activePointerId = event.getPointerId(0);
                dragging = true;
                releaseBuzzed = false;
                cancelSnap();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                animatePress(1f);
                grabOffset = x - knobCenterX();
                haptic(HapticFeedbackConstants.GESTURE_START);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (languagePressed) return true;
                if (!dragging) return false;
                int index = event.findPointerIndex(activePointerId);
                if (index < 0) return false;
                updateDrag(event.getX(index));
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (languagePressed) {
                    boolean inside = languageButtonRect != null
                            && languageButtonRect.contains(event.getX(), event.getY());
                    languagePressed = false;
                    languagePointerId = -1;
                    invalidate();
                    if (inside) {
                        toggleLanguage();
                        haptic(HapticFeedbackConstants.KEYBOARD_TAP);
                    }
                    return true;
                }
                if (!dragging) return false;
                int index = event.findPointerIndex(activePointerId);
                if (index >= 0) updateDrag(event.getX(index));
                finishDrag(true);
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                if (languagePressed) {
                    if (event.getPointerId(event.getActionIndex()) == languagePointerId) {
                        languagePressed = false;
                        languagePointerId = -1;
                        invalidate();
                    }
                    return true;
                }
                if (!dragging) return false;
                if (event.getPointerId(event.getActionIndex()) == activePointerId) {
                    finishDrag(true);
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                if (languagePressed) {
                    languagePressed = false;
                    languagePointerId = -1;
                    invalidate();
                    return true;
                }
                if (!dragging) return false;
                finishDrag(false);
                return true;
            }
            default:
                return false;
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
                stepBy(0.25f);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                stepBy(-0.25f);
                return true;
            case KeyEvent.KEYCODE_MOVE_HOME:
                setConfirmed(false);
                return true;
            case KeyEvent.KEYCODE_MOVE_END:
                setConfirmed(true);
                return true;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_SPACE:
                if (event.getRepeatCount() == 0) {
                    toggleConfirmed();
                }
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setScrollable(true);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_PERCENT,
                0f, 100f, value * 100f));
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        info.addAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
            stepBy(0.25f);
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            stepBy(-0.25f);
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_CLICK) {
            toggleConfirmed();
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (backdropBitmap == null) return;
        canvas.drawBitmap(backdropBitmap, 0f, 0f, null);
        drawLanguageButton(canvas);

        if (lensDirty) {
            updateKnobLens();
            lensDirty = false;
        }
        drawKnob(canvas);
        if (isFocused()) {
            float i = dp(4f);
            RectF r = new RectF(trackRect.left + i, trackRect.top + i,
                    trackRect.right - i, trackRect.bottom - i);
            canvas.drawRoundRect(r, trackRadius - i, trackRadius - i, focusPaint);
        }
        if (serverChooserVisible) {
            drawServerChooser(canvas);
        }
    }

    private int serverHitTarget(float x, float y) {
        if (serverCloseRect != null && serverCloseRect.contains(x, y)) {
            return SERVER_TARGET_CANCEL;
        }
        if (serverRowRects != null) {
            for (int i = 0; i < serverRowRects.length; i++) {
                if (serverRowRects[i].contains(x, y)) return i;
            }
        }
        if (serverPanelRect != null && serverPanelRect.contains(x, y)) {
            return SERVER_TARGET_INSIDE;
        }
        return SERVER_TARGET_CANCEL;
    }

    private boolean handleServerTouch(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                serverTouchActive = true;
                serverDownTarget = serverHitTarget(event.getX(), event.getY());
                serverPressedRow = serverDownTarget >= 0 ? serverDownTarget : -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                return true;
            case MotionEvent.ACTION_UP: {
                if (!serverTouchActive) return true;
                int upTarget = serverHitTarget(event.getX(), event.getY());
                int downTarget = serverDownTarget;
                serverTouchActive = false;
                serverDownTarget = SERVER_TARGET_NONE;
                serverPressedRow = -1;
                invalidate();
                if (downTarget >= 0 && upTarget == downTarget) {
                    haptic(HapticFeedbackConstants.KEYBOARD_TAP);
                    chooseServer(downTarget);
                } else if (downTarget == SERVER_TARGET_CANCEL
                        && upTarget == SERVER_TARGET_CANCEL) {
                    haptic(HapticFeedbackConstants.KEYBOARD_TAP);
                    cancelServerChooser();
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                serverTouchActive = false;
                serverDownTarget = SERVER_TARGET_NONE;
                serverPressedRow = -1;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void chooseServer(int index) {
        OnServerChoiceListener listener = serverChoiceListener;
        hideServerChooser();
        if (listener != null) listener.onServerChosen(index);
    }

    private void drawServerChooser(Canvas canvas) {
        if (serverPanelRect == null || serverChooserLabels == null) return;
        Paint dim = new Paint();
        dim.setColor(0xA0000000);
        canvas.drawRect(0f, 0f, viewW, viewH, dim);

        if (serverPanelBitmap != null) {
            canvas.drawBitmap(serverPanelBitmap, serverPanelRect.left,
                    serverPanelRect.top, null);
        }
        canvas.save();
        canvas.clipPath(serverPanelPath);
        canvas.drawRect(serverPanelRect, serverTintPaint);
        canvas.restore();

        if (serverPressedRow >= 0 && serverPressedRow < serverRowRects.length) {
            Paint pressed = new Paint(Paint.ANTI_ALIAS_FLAG);
            pressed.setColor(0x24FFFFFF);
            RectF row = serverRowRects[serverPressedRow];
            float rowRadius = dp(14f);
            canvas.drawRoundRect(row, rowRadius, rowRadius, pressed);
        }

        float radius = dp(SERVER_PANEL_RADIUS_DP);
        canvas.drawRoundRect(serverPanelRect, radius, radius, serverBorderPaint);

        float titleCenterY = serverPanelRect.top + dp(SERVER_PADDING_TOP_DP)
                + dp(SERVER_TITLE_HEIGHT_DP) / 2f;
        Paint.FontMetrics titleFm = serverTitlePaint.getFontMetrics();
        float titleBaseline = titleCenterY - (titleFm.ascent + titleFm.descent) / 2f;
        if (serverChooserTitle != null) {
            canvas.drawText(serverChooserTitle, serverPanelRect.centerX(),
                    titleBaseline, serverTitlePaint);
        }

        if (serverCloseRect != null) {
            float cx = serverCloseRect.centerX();
            float cy = serverCloseRect.centerY();
            float s = dp(7f);
            canvas.drawLine(cx - s, cy - s, cx + s, cy + s, iconPaint);
            canvas.drawLine(cx - s, cy + s, cx + s, cy - s, iconPaint);
        }

        Paint.FontMetrics rowFm = serverRowPaint.getFontMetrics();
        for (int i = 0; i < serverChooserLabels.length; i++) {
            RectF row = serverRowRects[i];
            if (i > 0) {
                canvas.drawLine(row.left + dp(8f), row.top,
                        row.right - dp(8f), row.top, serverDividerPaint);
            }
            float rowBaseline = row.centerY() - (rowFm.ascent + rowFm.descent) / 2f;
            canvas.drawText(serverChooserLabels[i], row.left + dp(12f),
                    rowBaseline, serverRowPaint);
        }
    }

    private void drawLanguageButton(Canvas canvas) {
        if (languageButtonBitmap == null || languageButtonRect == null) return;
        canvas.drawBitmap(languageButtonBitmap, languageButtonRect.left,
                languageButtonRect.top, null);

        int tint = languagePressed ? 0x33FFFFFF : 0x1FFFFFFF;
        languageTintPaint.setColor(tint);
        canvas.save();
        canvas.clipPath(languageButtonPath);
        canvas.drawRect(languageButtonRect, languageTintPaint);
        canvas.restore();

        float radius = languageButtonRect.height() / 2f;
        canvas.drawRoundRect(languageButtonRect, radius, radius, languageBorderPaint);
        drawLanguageLabels(canvas);
    }

    private void drawLanguageLabels(Canvas canvas) {
        Paint.FontMetrics fm = languageTextPaint.getFontMetrics();
        float baseline = languageButtonRect.centerY() - (fm.ascent + fm.descent) / 2f;
        String zh = "中文";
        String sep = " / ";
        String en = "EN";
        float wZh = languageTextPaint.measureText(zh);
        float wSep = languageTextPaint.measureText(sep);
        float wEn = languageTextPaint.measureText(en);
        float x = languageButtonRect.centerX() - (wZh + wSep + wEn) / 2f;

        languageTextPaint.setColor(english ? COLOR_LABEL_INACTIVE : COLOR_LABEL);
        canvas.drawText(zh, x, baseline, languageTextPaint);
        x += wZh;
        languageTextPaint.setColor(COLOR_LANG_SEPARATOR);
        canvas.drawText(sep, x, baseline, languageTextPaint);
        x += wSep;
        languageTextPaint.setColor(english ? COLOR_LABEL : COLOR_LABEL_INACTIVE);
        canvas.drawText(en, x, baseline, languageTextPaint);
    }

    private void drawKnob(Canvas canvas) {
        float r = knobSize / 2f;
        float cx = knobCenterX();
        float cy = knobCenterY();
        float scale = 1f + 0.04f * pressAmount;

        canvas.save();
        canvas.clipPath(trackPath);
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);

        canvas.drawCircle(0f, 0f, r * 1.9f, shadowPaint);
        canvas.drawBitmap(knobBitmap, knobSrcRect, knobDstRect, bitmapPaint);
        canvas.drawCircle(0f, 0f, r, veilPaint);
        canvas.drawCircle(0f, 0f, r, borderPaint);

        iconPaint.setAlpha(Math.round((1f - iconCheck) * 255f));
        canvas.drawPath(arrowPath, iconPaint);
        iconPaint.setAlpha(Math.round(iconCheck * 255f));
        canvas.drawPath(checkPath, iconPaint);
        iconPaint.setAlpha(255);
        canvas.restore();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (snapAnimator != null) snapAnimator.cancel();
        if (pressAnimator != null) pressAnimator.cancel();
        if (iconAnimator != null) iconAnimator.cancel();
        super.onDetachedFromWindow();
    }
}
