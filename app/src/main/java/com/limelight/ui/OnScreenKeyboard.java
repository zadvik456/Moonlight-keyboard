package com.limelight.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.SparseArray;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A translucent on-screen keyboard drawn straight over the stream, so the host
 * desktop stays visible behind the keys (the system IME cannot be made
 * transparent, this view is app-drawn instead).
 *
 * The keys use their own neutral translucent palette (not the Material You
 * roles) so pressing a key never flashes an opaque accent color over the stream.
 * It uses the same key codes the physical keyboard path uses, so the host sees
 * normal Windows keys. When hidden it shrinks to a small keyboard button in the
 * top-left corner.
 */
public class OnScreenKeyboard extends View {
    public interface Listener {
        /** Sends one key transition to the host. Keys that cannot be mapped are ignored. */
        void onKey(int androidKeyCode, boolean down);
        /** True while the stream is connected and keys can be sent. */
        boolean canSendKeys();
        /** Called when the keyboard is shown or hidden. */
        void onVisibilityChanged(boolean visible);
    }

    private static final int MOD_SHIFT = 1;
    private static final int MOD_CTRL = 2;
    private static final int MOD_ALT = 4;

    private static class Key {
        final String label;
        final String shiftLabel;
        final int keyCode;
        final float weight;
        final int modifier;
        final RectF rect = new RectF();

        Key(String label, String shiftLabel, int keyCode, float weight) {
            this(label, shiftLabel, keyCode, weight, 0);
        }

        Key(String label, String shiftLabel, int keyCode, float weight, int modifier) {
            this.label = label;
            this.shiftLabel = shiftLabel;
            this.keyCode = keyCode;
            this.weight = weight;
            this.modifier = modifier;
        }
    }

    // Fixed neutral palette: black letters on the same see-through key fills as
    // before, so the stream stays fully visible behind the keyboard.
    private static final int COL_TEXT = 0xFFFFFFFF;
    private static final int COL_TEXT_PRESSED = 0xFFFFFFFF;
    private static final int COL_KEY_FILL = 0x24000000;
    private static final int COL_BACKDROP = 0x08000000;
    private static final int COL_BORDER = 0x2EFFFFFF;
    private static final int COL_PRESSED_FILL = 0x5C000000;
    private static final int COL_PRESSED_BORDER = 0xA6FFFFFF;
    private static final int COL_BUTTON_FILL = 0x99000000;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float density;
    private final Listener listener;

    private final List<Key> keys = new ArrayList<>();
    private final RectF toggleRect = new RectF();

    private boolean visible = false;
    private int latches = 0;

    /** Key held by each active finger, so multi-touch typing never drops a press. */
    private final SparseArray<Key> pointerKeys = new SparseArray<>();
    private final Set<Key> pressedKeys = new HashSet<>();
    private int heldKeys = 0;

    public OnScreenKeyboard(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        this.density = getResources().getDisplayMetrics().density;

        setClickable(true);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1f));
        borderPaint.setColor(COL_BORDER);

        textPaint.setColor(COL_TEXT);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setShadowLayer(dp(3), 0, dp(1), 0xB3000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        buildKeys();
    }

    private float dp(float value) {
        return value * density;
    }

    private void buildKeys() {
        // Row 1: number row
        addRow(new Key[]{
                key("1", "!", KeyEvent.KEYCODE_1), key("2", "@", KeyEvent.KEYCODE_2),
                key("3", "#", KeyEvent.KEYCODE_3), key("4", "$", KeyEvent.KEYCODE_4),
                key("5", "%", KeyEvent.KEYCODE_5), key("6", "^", KeyEvent.KEYCODE_6),
                key("7", "&", KeyEvent.KEYCODE_7), key("8", "*", KeyEvent.KEYCODE_8),
                key("9", "(", KeyEvent.KEYCODE_9), key("0", ")", KeyEvent.KEYCODE_0),
                key("-", "_", KeyEvent.KEYCODE_MINUS), key("=", "+", KeyEvent.KEYCODE_EQUALS),
        });

        // Row 2: QWERTY
        addRow(new Key[]{
                key("Q", null, KeyEvent.KEYCODE_Q), key("W", null, KeyEvent.KEYCODE_W),
                key("E", null, KeyEvent.KEYCODE_E), key("R", null, KeyEvent.KEYCODE_R),
                key("T", null, KeyEvent.KEYCODE_T), key("Y", null, KeyEvent.KEYCODE_Y),
                key("U", null, KeyEvent.KEYCODE_U), key("I", null, KeyEvent.KEYCODE_I),
                key("O", null, KeyEvent.KEYCODE_O), key("P", null, KeyEvent.KEYCODE_P),
                key("[", "{", KeyEvent.KEYCODE_LEFT_BRACKET), key("]", "}", KeyEvent.KEYCODE_RIGHT_BRACKET),
        });

        // Row 3: home row
        addRow(new Key[]{
                key("A", null, KeyEvent.KEYCODE_A), key("S", null, KeyEvent.KEYCODE_S),
                key("D", null, KeyEvent.KEYCODE_D), key("F", null, KeyEvent.KEYCODE_F),
                key("G", null, KeyEvent.KEYCODE_G), key("H", null, KeyEvent.KEYCODE_H),
                key("J", null, KeyEvent.KEYCODE_J), key("K", null, KeyEvent.KEYCODE_K),
                key("L", null, KeyEvent.KEYCODE_L), key(";", ":", KeyEvent.KEYCODE_SEMICOLON),
                key("'", "\"", KeyEvent.KEYCODE_APOSTROPHE),
                new Key("ENTER", null, KeyEvent.KEYCODE_ENTER, 1.6f),
        });

        // Row 4: bottom letters
        addRow(new Key[]{
                new Key("SHIFT", null, KeyEvent.KEYCODE_SHIFT_LEFT, 1.6f, MOD_SHIFT),
                key("Z", null, KeyEvent.KEYCODE_Z), key("X", null, KeyEvent.KEYCODE_X),
                key("C", null, KeyEvent.KEYCODE_C), key("V", null, KeyEvent.KEYCODE_V),
                key("B", null, KeyEvent.KEYCODE_B), key("N", null, KeyEvent.KEYCODE_N),
                key("M", null, KeyEvent.KEYCODE_M), key(",", "<", KeyEvent.KEYCODE_COMMA),
                key(".", ">", KeyEvent.KEYCODE_PERIOD), key("/", "?", KeyEvent.KEYCODE_SLASH),
                new Key("\u232B", null, KeyEvent.KEYCODE_DEL, 1.6f),
        });

        // Row 5: modifiers, space, arrows and the hide button
        addRow(new Key[]{
                new Key("CTRL", null, KeyEvent.KEYCODE_CTRL_LEFT, 1.3f, MOD_CTRL),
                new Key("ALT", null, KeyEvent.KEYCODE_ALT_LEFT, 1.3f, MOD_ALT),
                new Key("WIN", null, KeyEvent.KEYCODE_META_LEFT, 1.3f),
                new Key("TAB", null, KeyEvent.KEYCODE_TAB, 1.3f),
                new Key("ESC", null, KeyEvent.KEYCODE_ESCAPE, 1.3f),
                new Key("SPACE", null, KeyEvent.KEYCODE_SPACE, 5.8f),
                new Key("\u2190", null, KeyEvent.KEYCODE_DPAD_LEFT, 1f),
                new Key("\u2191", null, KeyEvent.KEYCODE_DPAD_UP, 1f),
                new Key("\u2193", null, KeyEvent.KEYCODE_DPAD_DOWN, 1f),
                new Key("\u2192", null, KeyEvent.KEYCODE_DPAD_RIGHT, 1f),
        });
    }

    private static Key key(String label, String shiftLabel, int keyCode) {
        return new Key(label, shiftLabel, keyCode, 1f);
    }

    private void addRow(Key[] row) {
        for (Key k : row) {
            keys.add(k);
        }
        keys.add(null); // row terminator
    }

    private List<List<Key>> buildActiveRows() {
        List<List<Key>> rows = new ArrayList<>();
        List<Key> current = new ArrayList<>();
        for (Key k : keys) {
            if (k == null) {
                rows.add(current);
                current = new ArrayList<>();
            } else {
                current.add(k);
            }
        }
        return rows;
    }

    private float keyboardHeight() {
        return Math.min(dp(215), getHeight() * 0.52f);
    }

    /** Height in pixels the keyboard occupies at the bottom of the screen. */
    public int getOverlayHeight() {
        return Math.round(keyboardHeight());
    }

    private void layoutKeys(int width, int height) {
        // The show/hide button sits at the top-left, above the keys
        float toggleSize = dp(44);
        toggleRect.set(dp(10), dp(10), dp(10) + toggleSize, dp(10) + toggleSize);

        List<List<Key>> rows = buildActiveRows();
        if (rows.isEmpty()) {
            return;
        }

        float kbHeight = keyboardHeight();
        float top = height - kbHeight;
        float rowHeight = kbHeight / rows.size();
        float gap = dp(3);
        float sidePadding = dp(8);

        for (int r = 0; r < rows.size(); r++) {
            List<Key> row = rows.get(r);
            float totalWeight = 0;
            for (Key k : row) {
                totalWeight += k.weight;
            }
            float available = width - sidePadding * 2 - gap * (row.size() - 1);
            float x = sidePadding;
            float y = top + r * rowHeight + gap / 2f;
            float h = rowHeight - gap;

            for (Key k : row) {
                float w = available * (k.weight / totalWeight);
                k.rect.set(x, y, x + w, y + h);
                x += w + gap;
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        layoutKeys(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        layoutKeys(getWidth(), getHeight());

        if (!visible) {
            // Small keyboard button used to show the keyboard
            fillPaint.setColor(COL_BUTTON_FILL);
            canvas.drawRoundRect(toggleRect, dp(14), dp(14), fillPaint);
            canvas.drawRoundRect(toggleRect, dp(14), dp(14), borderPaint);
            textPaint.setColor(COL_TEXT_PRESSED);
            textPaint.setTextSize(dp(20));
            canvas.drawText("\u2328", toggleRect.centerX(), toggleRect.centerY() + dp(7), textPaint);
            return;
        }

        // Translucent backdrop so the stream stays visible behind the keys
        fillPaint.setColor(COL_BACKDROP);
        canvas.drawRect(0, getHeight() - keyboardHeight(), getWidth(), getHeight(), fillPaint);

        float top = getHeight() - keyboardHeight();
        float rowHeight = keyboardHeight() / buildActiveRows().size();
        textPaint.setTextSize(Math.min(dp(15), rowHeight * 0.38f));

        for (Key k : keys) {
            if (k == null) {
                continue;
            }
            boolean latched = k.modifier != 0 && (latches & k.modifier) != 0;
            boolean pressed = pressedKeys.contains(k);

            fillPaint.setColor(latched || pressed ? COL_PRESSED_FILL : COL_KEY_FILL);
            borderPaint.setColor(latched || pressed ? COL_PRESSED_BORDER : COL_BORDER);
            canvas.drawRoundRect(k.rect, dp(8), dp(8), fillPaint);
            canvas.drawRoundRect(k.rect, dp(8), dp(8), borderPaint);

            textPaint.setColor(latched || pressed ? COL_TEXT_PRESSED : COL_TEXT);
            String label = k.shiftLabel != null && (latches & MOD_SHIFT) != 0 ? k.shiftLabel : k.label;
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baseline = k.rect.centerY() - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(label, k.rect.centerX(), baseline, textPaint);
        }

        drawToggle(canvas);
    }

    private void drawToggle(Canvas canvas) {
        fillPaint.setColor(COL_BUTTON_FILL);
        canvas.drawRoundRect(toggleRect, dp(14), dp(14), fillPaint);
        borderPaint.setColor(COL_BORDER);
        canvas.drawRoundRect(toggleRect, dp(14), dp(14), borderPaint);
        textPaint.setColor(COL_TEXT_PRESSED);
        textPaint.setTextSize(dp(20));
        canvas.drawText("\u2715", toggleRect.centerX(), toggleRect.centerY() + dp(7), textPaint);
    }

    /** Squared distance from a point to a key rectangle (0 when inside). */
    private float distanceTo(Key k, float x, float y) {
        float dx = Math.max(Math.max(k.rect.left - x, 0f), x - k.rect.right);
        float dy = Math.max(Math.max(k.rect.top - y, 0f), y - k.rect.bottom);
        return dx * dx + dy * dy;
    }

    /**
     * Nearest key to the touch, so taps that land in the thin gaps or padding
     * between keys still register instead of being silently dropped.
     */
    private Key keyAt(float x, float y) {
        Key best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Key k : keys) {
            if (k == null) {
                continue;
            }
            float d = distanceTo(k, x, y);
            if (d < bestDistance) {
                bestDistance = d;
                best = k;
            }
        }
        if (best == null) {
            return null;
        }
        // Accept anything inside the keyboard band (gaps are only a few dp).
        float tolerance = dp(10);
        return bestDistance <= tolerance * tolerance ? best : null;
    }

    private boolean canSend() {
        return listener != null && listener.canSendKeys();
    }

    private void sendModifiersDown() {
        if ((latches & MOD_CTRL) != 0) listener.onKey(KeyEvent.KEYCODE_CTRL_LEFT, true);
        if ((latches & MOD_ALT) != 0) listener.onKey(KeyEvent.KEYCODE_ALT_LEFT, true);
        if ((latches & MOD_SHIFT) != 0) listener.onKey(KeyEvent.KEYCODE_SHIFT_LEFT, true);
    }

    private void sendModifiersUp() {
        if ((latches & MOD_SHIFT) != 0) listener.onKey(KeyEvent.KEYCODE_SHIFT_LEFT, false);
        if ((latches & MOD_ALT) != 0) listener.onKey(KeyEvent.KEYCODE_ALT_LEFT, false);
        if ((latches & MOD_CTRL) != 0) listener.onKey(KeyEvent.KEYCODE_CTRL_LEFT, false);
    }

    private void pressKey(Key k, int pointerId) {
        if (k.modifier != 0) {
            latches ^= k.modifier;
            pointerKeys.put(pointerId, k);
            invalidate();
            return;
        }
        pointerKeys.put(pointerId, k);
        if (k.keyCode == KeyEvent.KEYCODE_UNKNOWN || !canSend()) {
            return;
        }
        if (heldKeys == 0) {
            sendModifiersDown();
        }
        heldKeys++;
        pressedKeys.add(k);
        listener.onKey(k.keyCode, true);
        invalidate();
    }

    private void releasePointer(int pointerId) {
        Key k = pointerKeys.get(pointerId);
        if (k == null) {
            return;
        }
        pointerKeys.delete(pointerId);
        if (k.modifier != 0) {
            latches &= ~k.modifier;
            invalidate();
            return;
        }
        pressedKeys.remove(k);
        if (k.keyCode != KeyEvent.KEYCODE_UNKNOWN && canSend()) {
            listener.onKey(k.keyCode, false);
        }
        heldKeys = Math.max(0, heldKeys - 1);
        if (heldKeys == 0) {
            sendModifiersUp();
            latches = 0;
        }
        invalidate();
    }

    private void releaseAllPointers() {
        for (int i = pointerKeys.size() - 1; i >= 0; i--) {
            releasePointer(pointerKeys.keyAt(i));
        }
        pointerKeys.clear();
        pressedKeys.clear();
        heldKeys = 0;
        latches = 0;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int index = event.getActionIndex();
                float x = event.getX(index);
                float y = event.getY(index);

                if (toggleRect.contains(x, y)) {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        setKeyboardVisible(!visible);
                    }
                    return true;
                }
                if (!visible) {
                    return false;
                }
                if (y < getHeight() - keyboardHeight()) {
                    // Touches above the keyboard belong to the stream
                    return event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
                    // Never let the container steal a key press mid-tap.
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                Key k = keyAt(x, y);
                if (k != null) {
                    pressKey(k, event.getPointerId(index));
                }
                return true;
            }

            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int id = event.getPointerId(i);
                    Key k = pointerKeys.get(id);
                    if (k == null) {
                        continue;
                    }
                    float tol = dp(14);
                    if (distanceTo(k, event.getX(i), event.getY(i)) > tol * tol) {
                        releasePointer(id);
                    }
                }
                return visible;
            }

            case MotionEvent.ACTION_POINTER_UP:
                releasePointer(event.getPointerId(event.getActionIndex()));
                return true;

            case MotionEvent.ACTION_UP:
                releasePointer(event.getPointerId(event.getActionIndex()));
                return visible;

            case MotionEvent.ACTION_CANCEL:
                releaseAllPointers();
                return visible;

            default:
                return visible;
        }
    }

    public boolean isVisible() {
        return visible;
    }

    private void setKeyboardVisible(boolean show) {
        releaseAllPointers();
        visible = show;
        latches = 0;
        invalidate();
        if (listener != null) {
            listener.onVisibilityChanged(show);
        }
    }
}
