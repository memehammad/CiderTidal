package dev.materialtidal.extension.tidal.mediapages;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.materialtidal.extension.tidal.playlist.ExpressiveMediaStyleKit;

/**
 * Track length next to a row's menu button. TIDAL's phone rows leave it out, but the row model
 * behind them carries it.
 */
final class CiderRowDuration {

    private static final Pattern IN_MODEL = Pattern.compile("[(\\s]duration=([0-9]+(?::[0-9]{2})*)[,)]");
    private static final WeakHashMap<View, Label> LABELS = new WeakHashMap<>();
    private static final WeakHashMap<View, Integer> BASE_PADDING = new WeakHashMap<>();
    private static final float ROOM_DP = 40f;

    private CiderRowDuration() {
    }

    /** Length of the track at an adapter position, or "" when the model cannot be read. */
    static String read(RecyclerView rv, int pos) {
        if (rv == null || rv.getAdapter() == null || pos < 0) return "";
        try {
            List<?> items = findItems(rv.getAdapter(), rv.getAdapter().getItemCount(), 0);
            if (items == null) return "";
            Object item = items.get(pos);
            for (Class<?> c = item.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    f.setAccessible(true);
                    Object v = f.get(item);
                    if (v == null) continue;
                    String s = v.toString();
                    if (!s.startsWith("ViewState(")) continue;
                    Matcher m = IN_MODEL.matcher(s);
                    if (m.find()) return format(m.group(1));
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    static String format(String raw) {
        if (raw.indexOf(':') >= 0) return raw.length() == 5 && raw.charAt(0) == '0' ? raw.substring(1) : raw;
        int sec = Integer.parseInt(raw);
        if (sec <= 0) return "";
        return sec >= 3600
                ? String.format(java.util.Locale.US, "%d:%02d:%02d", sec / 3600, sec / 60 % 60, sec % 60)
                : String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60);
    }

    /** The adapter's item list: a List field of the right size, possibly inside a list differ. */
    private static List<?> findItems(Object holder, int count, int depth) throws IllegalAccessException {
        for (Class<?> c = holder.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                f.setAccessible(true);
                Object v = f.get(holder);
                if (v instanceof List && ((List<?>) v).size() == count) return (List<?>) v;
                if (v != null && depth == 0 && v.getClass().getName().contains("Differ")) {
                    List<?> inner = findItems(v, count, 1);
                    if (inner != null) return inner;
                }
            }
        }
        return null;
    }

    static void apply(View row, int idOptions, String text, float density) {
        View options = ExpressiveMediaStyleKit.findView(row, idOptions);
        if (options == null) return;
        Integer base = BASE_PADDING.get(options);
        if (base == null) {
            base = options.getPaddingStart();
            BASE_PADDING.put(options, base);
        }
        boolean show = text != null && !text.isEmpty();
        int start = base + (show ? Math.round(ROOM_DP * density) : 0);
        if (options.getPaddingStart() != start) {
            options.setPaddingRelative(start, options.getPaddingTop(), options.getPaddingEnd(), options.getPaddingBottom());
        }
        Label label = LABELS.get(options);
        if (label == null) {
            if (!show) return;
            label = new Label(density);
            LABELS.put(options, label);
            options.getOverlay().add(label);
            final Label l = label;
            options.addOnLayoutChangeListener((v, a, b, c, d, e, f, g, h) -> l.setBounds(0, 0, v.getWidth(), v.getHeight()));
        }
        label.text = show ? text : "";
        label.rtl = options.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        label.setBounds(0, 0, options.getWidth(), options.getHeight());
        label.right = ROOM_DP * density;
        options.invalidate();
    }

    private static final class Label extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        String text = "";
        float right;
        boolean rtl;

        Label(float density) {
            paint.setTextSize(13f * density);
            paint.setColor(0x99FFFFFF);
        }

        @Override
        public void draw(Canvas canvas) {
            if (text.isEmpty()) return;
            Paint.FontMetrics fm = paint.getFontMetrics();
            float base = getBounds().exactCenterY() - (fm.ascent + fm.descent) * 0.5f;
            paint.setTextAlign(rtl ? Paint.Align.LEFT : Paint.Align.RIGHT);
            canvas.drawText(text, rtl ? getBounds().right - right : right, base, paint);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
