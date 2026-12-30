package dev.materialtidal.extension.tidal.home;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.materialtidal.extension.tidal.theme.MaterialYouColorEngine;
import dev.materialtidal.extension.tidal.theme.MaterialYouConfig;

/**
 * Home like Cider: the mixes come first as tall cards, "Recently played" is a row of covers, and
 * titles sit on the pictures instead of below them.
 *
 * <p>TIDAL's Home is Compose. The Compose classes keep their names in the app, the function types
 * don't, so everything here goes through reflection, resolved once. If anything is missing, TIDAL's
 * own layout stays as it is.
 */
@SuppressWarnings("unused")
public final class CiderHome {

    private static final String TAG = "CiderHome";

    /** Added to a card's alpha to say what kind of card it is; taken off again before drawing. */
    private static final float MARK_TALL = 10f;
    /** Tall, with the mix's name already printed in its picture. */
    private static final float MARK_TALL_NAMED = 12f;
    /** Square, with the name printed in the picture: no text at all. */
    private static final float MARK_NAMED = 14f;
    private static final float MARK_PLAIN = 20f;

    private static final float TALL_W = 204f;
    private static final float TALL_H = 272f;
    private static final float CARD_W = 163f;
    private static final float SECTION_GAP = 10f;

    private CiderHome() {
    }

    // ---- Filled in by the patch ----

    static String listType() {
        return null;
    }

    static String rowType() {
        return null;
    }

    static String gridType() {
        return null;
    }

    static String contextRowType() {
        return null;
    }

    static String mixType() {
        return null;
    }

    // ---- Order of the sections ----

    /** Mixes first, then "Recently played", then the rest as TIDAL sends it. */
    public static Iterable<?> order(Object modules) {
        Iterable<?> in = (Iterable<?>) modules;
        try {
            if (!MaterialYouConfig.isCiderHomeOrder()) {
                return in;
            }
            List<Object> rest = new ArrayList<>();
            Object mixes = null;
            Object recent = null;
            for (Object m : in) {
                if (mixes == null && isMixRow(m)) {
                    mixes = m;
                } else if (recent == null && isType(m, listType())) {
                    recent = m;
                } else {
                    rest.add(m);
                }
            }
            if (mixes == null && recent == null) {
                return in;
            }
            List<Object> out = new ArrayList<>(rest.size() + 2);
            if (mixes != null) {
                out.add(mixes);
            }
            if (recent != null) {
                out.add(recent);
            }
            out.addAll(rest);
            return out;
        } catch (Throwable t) {
            Log.w(TAG, "order", t);
            return in;
        }
    }

    private static boolean isType(Object o, String name) {
        return o != null && name != null && name.equals(o.getClass().getName());
    }

    private static Object itemsOf(Object module) throws Exception {
        String name = isType(module, rowType()) ? "e"
                : isType(module, gridType()) || isType(module, listType()) ? "b" : null;
        return name != null ? field(module, name) : null;
    }

    private static boolean isMixRow(Object module) throws Exception {
        return !isType(module, listType()) && onlyMixes(itemsOf(module));
    }

    private static boolean onlyMixes(Object items) {
        boolean any = false;
        if (items instanceof Iterable) {
            for (Object item : (Iterable<?>) items) {
                if (!isType(item, mixType())) {
                    return false;
                }
                any = true;
            }
        }
        return any;
    }

    /** Mixes among other things ("Recently played") are as big as their neighbours. */
    private static final List<WeakReference<Object>> SQUARE_MIXES = new ArrayList<>();

    private static void findSquareMixes(Object module) {
        try {
            Object items = itemsOf(module);
            if (!(items instanceof Iterable) || isMixRow(module)) {
                return;
            }
            SQUARE_MIXES.removeIf(ref -> ref.get() == null);
            for (Object item : (Iterable<?>) items) {
                if (isType(item, mixType()) && !isSquareMix(item)) {
                    SQUARE_MIXES.add(new WeakReference<>(item));
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "mixes", t);
        }
    }

    private static boolean isSquareMix(Object item) {
        for (WeakReference<Object> ref : SQUARE_MIXES) {
            if (ref.get() == item) {
                return true;
            }
        }
        return false;
    }

    /** TIDAL prints the name into the pictures of a person's own mixes: "My Mix 1", "My Daily Discovery". */
    private static boolean isNamePrinted(Object title) {
        return title instanceof String
                && (((String) title).startsWith("My ") || ((String) title).startsWith("Mein "));
    }

    /** A blank line where the picture already says it. */
    public static String mixTitle(String title) {
        return cards() && isNamePrinted(title) ? " " : title;
    }

    // ---- Lists and two-column sections as rows of covers ----

    private static final int KEEP = 40;
    private static final Object[] FROM = new Object[KEEP];
    private static final Object[] TO = new Object[KEEP];
    private static int nextSlot;

    /** What is drawn for a section: TIDAL's lists and two-column grids become a row of covers. */
    public static Object show(Object module) {
        boolean grid = isType(module, gridType());
        boolean list = isType(module, listType());
        if (!grid && !list && !isType(module, rowType()) || !MaterialYouConfig.isCiderHomeTitles()) {
            return module;
        }
        for (int i = 0; i < KEEP; i++) {
            if (FROM[i] == module) {
                return TO[i];
            }
        }
        findSquareMixes(module);
        Object row = module;
        try {
            row = grid ? gridToRow(module) : list ? listToRow(module) : module;
        } catch (Throwable t) {
            Log.w(TAG, "show", t);
        }
        FROM[nextSlot] = module;
        TO[nextSlot] = row;
        nextSlot = (nextSlot + 1) % KEEP;
        return row;
    }

    private static final String GRID_EVENT = "com.tidal.android.dynamicpages.ui.modules.gridcard.a$";

    /** The row's event as the one the grid's own handler knows; same three values, other class. */
    private static Object gridEvent(ClassLoader loader, Object event) throws Exception {
        String text = event.toString();
        String kind = text.startsWith("ContextMenu") ? "ContextMenu"
                : text.startsWith("ViewItem") ? "ViewItem" : "ItemClicked";
        for (String part : new String[]{"a", "b", "c"}) {
            Object own = Class.forName(GRID_EVENT + part, true, loader)
                    .getConstructor(String.class, String.class, String.class)
                    .newInstance(field(event, "a"), field(event, "b"), field(event, "c"));
            if (own.toString().startsWith(kind)) {
                return own;
            }
        }
        throw new ClassNotFoundException(kind);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object gridToRow(Object grid) throws Exception {
        final ClassLoader loader = grid.getClass().getClassLoader();
        final Object handler = field(grid, "f");
        Object header = field(grid, "e");
        // A section with a picture and a line above its title ("Because you like ...") keeps both
        for (Constructor<?> c : Class.forName(header != null ? contextRowType() : rowType(), false, loader)
                .getConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != (header != null ? 7 : 9)) {
                continue;
            }
            Object events = Proxy.newProxyInstance(loader, new Class<?>[]{p[header != null ? 2 : 7]},
                    new Calls() {
                        @Override
                        Object call(Object[] a) throws Throwable {
                            return callFunction(handler, gridEvent(loader, a[0]), a[1]);
                        }
                    });
            if (header != null) {
                return c.newInstance(header, field(grid, "g"), events, field(grid, "b"),
                        field(grid, "a"), field(grid, "d"), field(grid, "c"));
            }
            return c.newInstance(field(grid, "a"), field(grid, "d"), null,
                    Enum.valueOf((Class) p[3], "MEDIUM"), field(grid, "b"), field(grid, "c"),
                    false, events, field(grid, "g"));
        }
        return grid;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object listToRow(Object list) throws Exception {
        Class<?> row = Class.forName(rowType(), false, list.getClass().getClassLoader());
        for (Constructor<?> c : row.getConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != 9 || !p[3].isEnum()) {
                continue;
            }
            final Object click = field(list, "f");
            final Object menu = field(list, "g");
            final Object seen = field(list, "h");
            Object events = Proxy.newProxyInstance(row.getClassLoader(), new Class<?>[]{p[7]},
                    new Calls() {
                        @Override
                        Object call(Object[] a) throws Throwable {
                            Object event = a[0];
                            String kind = event.toString();
                            Object target = kind.startsWith("ContextMenu") ? menu
                                    : kind.startsWith("ViewItem") ? seen : click;
                            return callFunction(target,
                                    field(event, "a"), field(event, "b"), field(event, "c"), a[1]);
                        }
                    });
            return c.newInstance(field(list, "a"), field(list, "d"), field(list, "e"),
                    Enum.valueOf((Class) p[3], "MEDIUM"), field(list, "b"), field(list, "c"),
                    false, events, field(list, "i"));
        }
        return list;
    }

    private static Object callFunction(Object function, Object... args) throws Throwable {
        for (Class<?> c = function.getClass(); c != null; c = c.getSuperclass()) {
            for (Class<?> face : c.getInterfaces()) {
                for (Method m : face.getMethods()) {
                    if ("invoke".equals(m.getName()) && m.getParameterTypes().length == args.length) {
                        return call(m, function, args);
                    }
                }
            }
        }
        throw new NoSuchMethodException("invoke/" + args.length);
    }

    // ---- Sizes ----

    private static boolean tallCard;
    private static boolean namedCard;

    /** Called with the item right before its width is asked for, and before its card is drawn. */
    public static void cardFor(Object item) {
        boolean mix = isType(item, mixType());
        tallCard = mix && !isSquareMix(item);
        try {
            namedCard = mix && isNamePrinted(field(item, "b"));
        } catch (Exception e) {
            namedCard = false;
        }
    }

    /** TIDAL's phone cards are 136dp wide, videos and tablets have wider ones. */
    public static float cardWidth(float dp) {
        return cards() ? Math.max(dp, tallCard ? TALL_W : CARD_W) : dp;
    }

    public static float rowMinHeight(float dp) {
        return cards() ? 0f : dp;
    }

    public static float sectionGap(float dp) {
        return MaterialYouConfig.isCiderLook() ? Math.min(dp, SECTION_GAP) : dp;
    }

    // ---- Cards ----

    /** For a mix, right after cardFor. */
    public static float markMix(float alpha) {
        return alpha + (tallCard ? (namedCard ? MARK_TALL_NAMED : MARK_TALL) : (namedCard ? MARK_NAMED : 0f));
    }

    public static float plainMark() {
        return MARK_PLAIN + 1f;
    }

    private static float realAlpha(float marked) {
        return marked >= MARK_PLAIN ? marked - MARK_PLAIN
                : marked >= MARK_NAMED ? marked - MARK_NAMED
                : marked >= MARK_TALL_NAMED ? marked - MARK_TALL_NAMED
                : marked >= MARK_TALL ? marked - MARK_TALL : marked;
    }

    private static boolean cards() {
        return MaterialYouConfig.isCiderHomeTitles() && compose() != null;
    }

    /** Stands in for Compose's own alpha(), because the alpha carries the mark. */
    public static Object alpha(Object modifier, float marked) {
        try {
            Compose c = compose();
            if (c != null) {
                return c.alpha.invoke(null, modifier, realAlpha(marked));
            }
        } catch (Throwable t) {
            Log.w(TAG, "alpha", t);
        }
        return modifier;
    }

    /** Puts the text on the picture; TIDAL puts it below. */
    public static Object policy(Object original, float marked) {
        if (marked >= MARK_PLAIN || !cards()) {
            return original;
        }
        final Compose c = compose();
        final boolean tall = marked >= MARK_TALL && marked < MARK_NAMED;
        return Proxy.newProxyInstance(CiderHome.class.getClassLoader(),
                new Class<?>[]{c.measurePolicy}, new CardPolicy(c, original, tall, marked >= MARK_NAMED));
    }

    /** The gap between picture and text turns into the shade behind the text. */
    public static Object shade(Object modifier, float marked) {
        if (marked >= MARK_PLAIN || !cards()) {
            return modifier;
        }
        Compose c = compose();
        try {
            return c.drawWithContent.invoke(null, modifier,
                    marked >= MARK_NAMED ? c.edge : marked >= MARK_TALL_NAMED ? c.lowShade : c.shade);
        } catch (Throwable t) {
            Log.w(TAG, "shade", t);
            return modifier;
        }
    }

    /** In a tall card the square picture stays whole at the top and runs out below. */
    public static Object artwork(Object modifier) {
        if (!cards()) {
            return modifier;
        }
        Compose c = compose();
        try {
            return c.layout.invoke(null, c.drawWithContent.invoke(null, modifier, c.runOut), c.squareTop);
        } catch (Throwable t) {
            Log.w(TAG, "artwork", t);
            return modifier;
        }
    }

    private static boolean isTall(float w, float h) {
        return h > w * 1.05f;
    }

    /** Two of the same kind are equal, so an unchanged card isn't measured again. */
    private static final class CardPolicy extends Calls {
        final Compose c;
        final Object original;
        final boolean tall;
        final boolean noText;

        CardPolicy(Compose c, Object original, boolean tall, boolean noText) {
            this.c = c;
            this.original = original;
            this.tall = tall;
            this.noText = noText;
        }

        @Override
        boolean same(Object other) {
            return other instanceof CardPolicy && ((CardPolicy) other).tall == tall
                    && ((CardPolicy) other).noText == noText;
        }

        @Override
        int hash() {
            return tall ? 1 : noText ? 3 : 2;
        }

        @Override
        Object callNamed(Object proxy, Method method, Object[] a) throws Throwable {
            if (!method.getName().startsWith("measure") || ((List<?>) a[1]).size() < 3) {
                return CiderHome.call(method, original, a);
            }
            List<?> parts = (List<?>) a[1];
            long limits = (Long) a[2];
            float d = (Float) c.density.invoke(a[0]);
            int maxW = (Integer) c.maxWidth.invoke(null, limits);
            boolean bounded = maxW != Integer.MAX_VALUE;

            Object picture;
            if (tall) {
                int w = Math.round(TALL_W * d);
                if (bounded) {
                    int minW = (Integer) c.minWidth.invoke(null, limits);
                    w = minW == maxW ? maxW : Math.min(w, maxW);
                }
                picture = c.measure(parts.get(0), c.fixed(w, Math.round(w * TALL_H / TALL_W)));
            } else {
                picture = c.measure(parts.get(0), (Long) c.loose.invoke(null, limits));
            }
            final int w = c.width(picture);
            final int h = c.height(picture);
            final int pad = Math.round((tall ? 14f : 10f) * d);

            final Object[] placed = new Object[parts.size()];
            final int[] y = new int[placed.length];
            placed[0] = picture;
            placed[1] = c.measure(parts.get(1), c.fixed(w, h));
            long textLimits = c.fixedWidth(Math.max(0, w - 2 * pad));
            int textH = 0;
            for (int i = 2; i < placed.length; i++) {
                placed[i] = c.measure(parts.get(i), textLimits);
                textH += c.height(placed[i]);
            }
            int top = h - Math.round((tall ? 12f : 9f) * d) - textH;
            for (int i = 2; i < placed.length; i++) {
                y[i] = top;
                top += c.height(placed[i]);
            }
            return c.result(w, h, () -> {
                for (int i = 0; i < (noText ? 2 : placed.length); i++) {
                    c.place(placed[i], i < 2 ? 0 : pad, y[i]);
                }
            });
        }
    }

    // ---- Drawing ----

    private static final Paint SHADE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint EDGE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static LinearGradient shadeShader;
    private static int shadeKey;

    private static final int SHADE_NORMAL = 0;
    private static final int SHADE_LOW = 1;
    private static final int SHADE_NONE = 2;

    private static void drawShade(Canvas canvas, float w, float h, float d, int kind) {
        boolean light = MaterialYouColorEngine.isLightMode();
        int base = light ? 0xFFFFFF : 0x000000;
        int key = ((Math.round(w) * 31 + Math.round(h)) * 2 + (light ? 1 : 0)) * 3 + kind;
        if (kind != SHADE_NONE && (shadeShader == null || key != shadeKey)) {
            shadeKey = key;
            shadeShader = kind == SHADE_LOW
                    // The printed name ends just above the picture's lower edge and stays clear
                    ? new LinearGradient(0f, w * 0.96f, 0f, h,
                    new int[]{base, base | 0x8C000000, base | 0xC8000000}, new float[]{0f, 0.35f, 1f},
                    Shader.TileMode.CLAMP)
                    : isTall(w, h)
                    ? new LinearGradient(0f, w * 0.62f, 0f, h,
                    new int[]{base, base | 0x73000000, base | 0xC8000000}, new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP)
                    : new LinearGradient(0f, h * 0.38f, 0f, h,
                    new int[]{base, base | 0x80000000, base | 0xD0000000}, new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP);
        }
        float r = MaterialYouConfig.getHomeCoverCornerRadiusDp() * d;
        if (kind != SHADE_NONE) {
            SHADE.setShader(shadeShader);
            canvas.drawRoundRect(0f, 0f, w, h, r, r, SHADE);
        }
        EDGE.setStyle(Paint.Style.STROKE);
        EDGE.setStrokeWidth(d);
        EDGE.setColor(light ? 0x1F000000 : 0x26FFFFFF);
        float half = d * 0.5f;
        canvas.drawRoundRect(half, half, w - half, h - half, r - half, r - half, EDGE);
    }

    private interface Content {
        void draw() throws Throwable;
    }

    /** Below the picture its lowest rows are stretched down to the end of the card. */
    private static void drawRunOut(Canvas canvas, float w, float h, Content content) throws Throwable {
        content.draw();
        if (!isTall(w, h)) {
            return;
        }
        float band = w * 0.02f;
        int save = canvas.save();
        try {
            canvas.clipRect(0f, w - 1f, w, h);
            canvas.translate(0f, w - 1f);
            canvas.scale(1f, (h - w + 1f) / band);
            canvas.translate(0f, -(w - band - 1f));
            content.draw();
        } finally {
            canvas.restoreToCount(save);
        }
    }

    // ---- Compose ----

    private static boolean composeTried;
    private static Compose composeRef;

    private static Compose compose() {
        if (!composeTried) {
            composeTried = true;
            try {
                composeRef = new Compose(CiderHome.class.getClassLoader());
            } catch (Throwable t) {
                Log.w(TAG, "Compose not usable, Home keeps TIDAL's cards", t);
            }
        }
        return composeRef;
    }

    private static final class Compose {
        final ClassLoader loader;
        final Class<?> measurePolicy;
        final Class<?> measureResult;
        final Method alpha;
        final Method drawWithContent;
        final Method layout;
        final Method density;
        final Method minWidth;
        final Method maxWidth;
        final Method minHeight;
        final Method maxHeight;
        final Method loose;
        final Method unbox;
        final Object companion;
        final Method fixed;
        final Method fixedWidth;
        final Method measure;
        final Method width;
        final Method height;
        final Method place;
        final Method drawContent;
        final Method size;
        final Method drawContext;
        final Method canvas;
        final Method nativeCanvas;
        final Object shade;
        final Object lowShade;
        final Object edge;
        final Object runOut;
        final Object squareTop;

        Compose(ClassLoader l) throws Exception {
            loader = l;
            measurePolicy = find("ui.layout.MeasurePolicy");
            measureResult = find("ui.layout.MeasureResult");
            alpha = method(find("ui.draw.AlphaKt"), "alpha", 2);
            drawWithContent = method(find("ui.draw.DrawModifierKt"), "drawWithContent", 2);
            layout = method(find("ui.layout.LayoutModifierKt"), "layout", 2);
            density = method(find("ui.unit.Density"), "getDensity", 0);

            Class<?> constraints = find("ui.unit.Constraints");
            minWidth = method(constraints, "getMinWidth-impl", 1);
            maxWidth = method(constraints, "getMaxWidth-impl", 1);
            minHeight = method(constraints, "getMinHeight-impl", 1);
            maxHeight = method(constraints, "getMaxHeight-impl", 1);
            loose = method(constraints, "copyMaxDimensions-msEJaDk", 1);
            unbox = method(constraints, "unbox-impl", 0);
            Field f = constraints.getDeclaredField("Companion");
            f.setAccessible(true);
            companion = f.get(null);
            fixed = method(companion.getClass(), "fixed-JhjzzOo", 2);
            fixedWidth = method(companion.getClass(), "fixedWidth-OenEA2s", 1);

            Class<?> placeable = find("ui.layout.Placeable");
            measure = method(find("ui.layout.Measurable"), "measure-BRTryo0", 1);
            width = method(placeable, "getWidth", 0);
            height = method(placeable, "getHeight", 0);
            Method found = null;
            for (Method m : placeable.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().equals("placeAt-f8xVGno") && p.length == 3 && p[2].isInterface()) {
                    found = m;
                }
            }
            if (found == null) {
                throw new NoSuchMethodException("placeAt");
            }
            found.setAccessible(true);
            place = found;

            Class<?> drawScope = find("ui.graphics.drawscope.DrawScope");
            drawContent = method(find("ui.graphics.drawscope.ContentDrawScope"), "drawContent", 0);
            size = method(drawScope, "getSize-NH-jbRc", 0);
            drawContext = method(drawScope, "getDrawContext", 0);
            canvas = method(find("ui.graphics.drawscope.DrawContext"), "getCanvas", 0);
            nativeCanvas = method(find("ui.graphics.AndroidCanvas_androidKt"), "getNativeCanvas", 1);

            Class<?> onDraw = drawWithContent.getParameterTypes()[1];
            shade = shadeOf(onDraw, SHADE_NORMAL);
            lowShade = shadeOf(onDraw, SHADE_LOW);
            edge = shadeOf(onDraw, SHADE_NONE);
            runOut = function(onDraw, a -> {
                long s = (Long) size.invoke(a[0]);
                drawRunOut(canvasOf(a[0]), Float.intBitsToFloat((int) (s >>> 32)),
                        Float.intBitsToFloat((int) s), () -> CiderHome.call(drawContent, a[0]));
                return null;
            });
            squareTop = function(layout.getParameterTypes()[1], a -> {
                long limits = a[2] instanceof Long ? (Long) a[2] : (Long) unbox.invoke(a[2]);
                int w = (Integer) maxWidth.invoke(null, limits);
                int h = (Integer) maxHeight.invoke(null, limits);
                boolean tall = h != Integer.MAX_VALUE && isTall(w, h)
                        && w == (Integer) minWidth.invoke(null, limits)
                        && h == (Integer) minHeight.invoke(null, limits);
                Object image = measure(a[1], tall ? fixed(w, w) : limits);
                return result(width(image), tall ? h : height(image), () -> place(image, 0, 0));
            });
        }

        private Object shadeOf(Class<?> onDraw, final int kind) {
            return function(onDraw, a -> {
                long s = (Long) size.invoke(a[0]);
                drawShade(canvasOf(a[0]), Float.intBitsToFloat((int) (s >>> 32)),
                        Float.intBitsToFloat((int) s), (Float) density.invoke(a[0]), kind);
                return null;
            });
        }

        private Class<?> find(String name) throws ClassNotFoundException {
            return Class.forName("androidx.compose." + name, false, loader);
        }

        private Canvas canvasOf(Object scope) throws Throwable {
            return (Canvas) nativeCanvas.invoke(null, canvas.invoke(drawContext.invoke(scope)));
        }

        private Object function(Class<?> type, final Body body) {
            return Proxy.newProxyInstance(loader, new Class<?>[]{type}, new Calls() {
                @Override
                Object call(Object[] a) throws Throwable {
                    return body.run(a);
                }
            });
        }

        long fixed(int w, int h) throws Throwable {
            return (Long) CiderHome.call(fixed, companion, w, h);
        }

        long fixedWidth(int w) throws Throwable {
            return (Long) CiderHome.call(fixedWidth, companion, w);
        }

        Object measure(Object part, long limits) throws Throwable {
            return CiderHome.call(measure, part, limits);
        }

        int width(Object placeable) throws Throwable {
            return (Integer) width.invoke(placeable);
        }

        int height(Object placeable) throws Throwable {
            return (Integer) height.invoke(placeable);
        }

        void place(Object placeable, int x, int y) throws Throwable {
            CiderHome.call(place, placeable, ((long) x << 32) | (y & 0xFFFFFFFFL), 0f, null);
        }

        Object result(final int w, final int h, final Content placing) {
            return Proxy.newProxyInstance(loader, new Class<?>[]{measureResult}, new Calls() {
                @Override
                Object callNamed(Object proxy, Method method, Object[] a) throws Throwable {
                    switch (method.getName()) {
                        case "getWidth":
                            return w;
                        case "getHeight":
                            return h;
                        case "getAlignmentLines":
                            return Collections.emptyMap();
                        case "placeChildren":
                            placing.draw();
                            return null;
                        default:
                            return null;
                    }
                }
            });
        }
    }

    // ---- Reflection helpers ----

    private interface Body {
        Object run(Object[] args) throws Throwable;
    }

    /** Handler that answers equals, hashCode and toString itself. */
    private abstract static class Calls implements InvocationHandler {
        Object call(Object[] args) throws Throwable {
            return null;
        }

        Object callNamed(Object proxy, Method method, Object[] args) throws Throwable {
            return call(args);
        }

        boolean same(Object other) {
            return other == this;
        }

        int hash() {
            return System.identityHashCode(this);
        }

        @Override
        public final Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "equals":
                        return args[0] != null && Proxy.isProxyClass(args[0].getClass())
                                && same(Proxy.getInvocationHandler(args[0]));
                    case "hashCode":
                        return hash();
                    default:
                        return getClass().getName();
                }
            }
            return callNamed(proxy, method, args);
        }
    }

    private static Object call(Method m, Object target, Object... args) throws Throwable {
        try {
            return m.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() != null ? e.getCause() : e;
        }
    }

    private static Method method(Class<?> c, String name, int params) throws NoSuchMethodException {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == params) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        throw new NoSuchMethodException(c.getName() + "." + name);
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }
}
