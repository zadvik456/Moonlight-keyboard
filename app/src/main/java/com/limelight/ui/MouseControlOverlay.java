package com.limelight.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import com.limelight.nvstream.input.MouseButtonPacket;

/**
 * A slide-out mouse control box in the style of edge tabs used by remote desktop apps.
 *
 * A small tab on the left edge collapses/expands a translucent Material You panel containing:
 *  - a mouse pad that sends relative mouse movement (tap = left click)
 *  - LC / RC buttons for left and right click
 *  - a scroll ball: drag the ball up to scroll up and down to scroll down
 *
 * The overlay only consumes touches inside its visible controls, so the rest of
 * the stream surface keeps receiving input normally.
 */
public class MouseControlOverlay extends View {
    public interface Listener {
        void onMouseMove(short deltaX, short deltaY);
        void onMouseButton(int button, boolean down);
        void onScroll(int amount);
    }

    /** One Windows wheel notch is 120 units of high-resolution scroll data. */
    private static final float WHEEL_DELTA = 120f;

    // Same neutral translucent palette as the on-screen keyboard, so the stream
    // stays visible behind the mouse box too (no opaque M3 surface fill).
    private static final int COL_TEXT = 0xFFFFFFFF;
    private static final int COL_PANEL_FILL = 0x24000000;
    private static final int COL_PAD_FILL = 0x1A000000;
    private static final int COL_BORDER = 0x2EFFFFFF;
    private static final int COL_PRESSED_FILL = 0x5C000000;
    private static final int COL_PRESSED_BORDER = 0xA6FFFFFF;
    private static final int COL_BALL_FILL = 0xCC000000;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF tabRect = new RectF();
    private final RectF panelRect = new RectF();
    private final RectF padRect = new RectF();
    private final RectF leftClickRect = new RectF();
    private final RectF rightClickRect = new RectF();
    private final RectF scrollTrackRect = new RectF();

    private final float density;
    private final Listener listener;

    private boolean expanded = false;

    /** Pixels to shift the whole mouse box up (e.g. while the keyboard covers the bottom). */
    private float liftPx = 0f;

    private boolean padActive = false;
    private float padLastX, padLastY, padDownX, padDownY;
    private boolean padMoved = false;

    private boolean scrollActive = false;
    private float scrollLastY;
    private float scrollRemainder = 0f;
    private float ballOffset = 0f;

    private boolean leftHeld = false;
    private boolean rightHeld = false;

    public MouseControlOverlay(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        this.density = getResources().getDisplayMetrics().density;

        setClickable(false);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.5f));
        borderPaint.setColor(COL_BORDER);

        textPaint.setColor(COL_TEXT);
        textPaint.setTextSize(dp(13));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setShadowLayer(dp(3), 0, dp(1), 0xB3000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    private float dp(float value) {
        return value * density;
    }

    /** Moves the mouse box up so the keyboard and the mouse can be used together. */
    public void setLift(float px) {
        liftPx = px;
        layoutRects(getWidth(), getHeight());
        invalidate();
    }

    private void layoutRects(int width, int height) {
        float usableHeight = Math.max(dp(160), height - liftPx);

        float tabW = dp(26);
        float tabH = dp(110);
        tabRect.set(0, usableHeight / 2f - tabH / 2f, tabW, usableHeight / 2f + tabH / 2f);

        float padSize = Math.min(dp(150), usableHeight - dp(40));
        float margin = dp(14);
        float buttonsWidth = dp(46);
        float trackWidth = dp(58);
        float gap = dp(8);

        float panelH = padSize + dp(20);
        float panelLeft = tabW;
        float panelTop = usableHeight / 2f - panelH / 2f;
        float panelRight = panelLeft + margin + padSize + gap + buttonsWidth + gap + trackWidth + margin;
        panelRect.set(panelLeft, panelTop, panelRight, panelTop + panelH);

        padRect.set(panelLeft + margin, panelTop + dp(10), panelLeft + margin + padSize, panelTop + dp(10) + padSize);

        float buttonsLeft = padRect.right + gap;
        float buttonsTop = panelTop + dp(10);
        leftClickRect.set(buttonsLeft, buttonsTop, buttonsLeft + buttonsWidth, buttonsTop + dp(46));
        rightClickRect.set(buttonsLeft, buttonsTop + dp(52), buttonsLeft + buttonsWidth, buttonsTop + dp(98));

        scrollTrackRect.set(buttonsLeft + buttonsWidth + gap, panelTop + dp(10),
                buttonsLeft + buttonsWidth + gap + trackWidth, panelTop + dp(10) + padSize);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        layoutRects(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        layoutRects(getWidth(), getHeight());

        // Edge tab
        fillPaint.setColor(COL_PANEL_FILL);
        borderPaint.setColor(COL_BORDER);
        canvas.drawRoundRect(tabRect, dp(10), dp(10), fillPaint);
        canvas.drawRoundRect(tabRect, dp(10), dp(10), borderPaint);
        canvas.drawText(expanded ? "\u2039" : "\u203A",
                tabRect.centerX(), tabRect.centerY() + dp(6), textPaint);

        if (!expanded) {
            return;
        }

        // Panel background
        canvas.drawRoundRect(panelRect, dp(18), dp(18), fillPaint);
        canvas.drawRoundRect(panelRect, dp(18), dp(18), borderPaint);

        // Mouse pad
        fillPaint.setColor(padActive ? COL_PRESSED_FILL : COL_PAD_FILL);
        borderPaint.setColor(padActive ? COL_PRESSED_BORDER : COL_BORDER);
        canvas.drawRoundRect(padRect, dp(14), dp(14), fillPaint);
        canvas.drawRoundRect(padRect, dp(14), dp(14), borderPaint);
        borderPaint.setColor(COL_BORDER);
        canvas.drawText("\u2195", padRect.centerX(), padRect.centerY() + dp(6), textPaint);

        // Mouse buttons
        drawButton(canvas, leftClickRect, "LC", leftHeld);
        drawButton(canvas, rightClickRect, "RC", rightHeld);

        // Scroll ball track
        fillPaint.setColor(COL_PAD_FILL);
        canvas.drawRoundRect(scrollTrackRect, dp(18), dp(18), fillPaint);
        canvas.drawRoundRect(scrollTrackRect, dp(18), dp(18), borderPaint);

        float ballRadius = Math.min(dp(24), scrollTrackRect.width() / 2f - dp(4));
        float ballCx = scrollTrackRect.centerX();
        float maxOffset = scrollTrackRect.height() / 2f - ballRadius - dp(5);
        float ballCy = scrollTrackRect.centerY() + Math.max(-maxOffset, Math.min(maxOffset, ballOffset));

        fillPaint.setColor(scrollActive ? COL_PRESSED_FILL : COL_BALL_FILL);
        canvas.drawCircle(ballCx, ballCy, ballRadius, fillPaint);
        borderPaint.setColor(scrollActive ? COL_PRESSED_BORDER : COL_BORDER);
        canvas.drawCircle(ballCx, ballCy, ballRadius, borderPaint);

        Paint ballText = textPaint;
        ballText.setColor(COL_TEXT);
        ballText.setTextSize(dp(10));
        canvas.drawText("\u25B2", ballCx, ballCy - dp(7), ballText);
        canvas.drawText("\u25BC", ballCx, ballCy + dp(14), ballText);
        ballText.setTextSize(dp(13));
    }

    private void drawButton(Canvas canvas, RectF rect, String label, boolean held) {
        fillPaint.setColor(held ? COL_PRESSED_FILL : COL_PAD_FILL);
        borderPaint.setColor(held ? COL_PRESSED_BORDER : COL_BORDER);
        canvas.drawRoundRect(rect, dp(14), dp(14), fillPaint);
        canvas.drawRoundRect(rect, dp(14), dp(14), borderPaint);
        borderPaint.setColor(COL_BORDER);
        textPaint.setColor(COL_TEXT);
        canvas.drawText(label, rect.centerX(), rect.centerY() + dp(5), textPaint);
    }

    private boolean inside(RectF rect, float x, float y) {
        return rect.contains(x, y);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (inside(tabRect, x, y)) {
                    expanded = !expanded;
                    invalidate();
                    return true;
                }
                if (!expanded) {
                    return false;
                }
                if (inside(padRect, x, y)) {
                    padActive = true;
                    padMoved = false;
                    padLastX = x;
                    padLastY = y;
                    padDownX = x;
                    padDownY = y;
                    invalidate();
                    return true;
                }
                if (inside(leftClickRect, x, y)) {
                    leftHeld = true;
                    sendButton(MouseButtonPacket.BUTTON_LEFT, true);
                    invalidate();
                    return true;
                }
                if (inside(rightClickRect, x, y)) {
                    rightHeld = true;
                    sendButton(MouseButtonPacket.BUTTON_RIGHT, true);
                    invalidate();
                    return true;
                }
                if (inside(scrollTrackRect, x, y)) {
                    scrollActive = true;
                    scrollLastY = y;
                    // Keep the leftover sub-notch amount so slow repeated drags keep scrolling
                    // instead of stopping once the finger is lifted.
                    ballOffset = y - scrollTrackRect.centerY();
                    invalidate();
                    return true;
                }
                return inside(panelRect, x, y);

            case MotionEvent.ACTION_MOVE:
                if (padActive) {
                    float dx = x - padLastX;
                    float dy = y - padLastY;
                    padLastX = x;
                    padLastY = y;
                    if (Math.abs(x - padDownX) > dp(6) || Math.abs(y - padDownY) > dp(6)) {
                        padMoved = true;
                    }
                    int moveX = Math.round(dx * 1.6f);
                    int moveY = Math.round(dy * 1.6f);
                    if ((moveX != 0 || moveY != 0) && listener != null) {
                        listener.onMouseMove((short) moveX, (short) moveY);
                    }
                    return true;
                }
                if (scrollActive) {
                    float dy = scrollLastY - y;
                    scrollLastY = y;

                    float radius = Math.min(dp(24), scrollTrackRect.width() / 2f - dp(4));
                    float maxOffset = scrollTrackRect.height() / 2f - radius - dp(5);
                    ballOffset = Math.max(-maxOffset, Math.min(maxOffset, y - scrollTrackRect.centerY()));

                    // Dragging the ball by ~1/5 of the track scrolls one line. Small partial
                    // amounts are sent straight away so short drags always scroll.
                    scrollRemainder += dy * (WHEEL_DELTA / dp(22));
                    int send = (int) scrollRemainder;
                    if (send != 0) {
                        sendScroll(send);
                        scrollRemainder -= send;
                    }
                    invalidate();
                    return true;
                }
                return expanded;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (padActive) {
                    padActive = false;
                    if (!padMoved && event.getActionMasked() == MotionEvent.ACTION_UP) {
                        // Tap on the pad acts as a left click
                        sendButton(MouseButtonPacket.BUTTON_LEFT, true);
                        sendButton(MouseButtonPacket.BUTTON_LEFT, false);
                    }
                }
                if (leftHeld) {
                    leftHeld = false;
                    sendButton(MouseButtonPacket.BUTTON_LEFT, false);
                }
                if (rightHeld) {
                    rightHeld = false;
                    sendButton(MouseButtonPacket.BUTTON_RIGHT, false);
                }
                if (scrollActive) {
                    scrollActive = false;
                    ballOffset = 0f;
                }
                invalidate();
                return expanded || inside(tabRect, x, y);

            default:
                return expanded;
        }
    }

    private void sendButton(int button, boolean down) {
        if (listener != null) {
            listener.onMouseButton(button, down);
        }
    }

    private void sendScroll(int amount) {
        if (listener != null) {
            listener.onScroll(amount);
        }
    }
}
