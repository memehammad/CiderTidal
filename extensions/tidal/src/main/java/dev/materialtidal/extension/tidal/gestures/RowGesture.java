package dev.materialtidal.extension.tidal.gestures;

import dev.materialtidal.extension.tidal.theme.MaterialYouConfig;

/**
 * Decides when a sideways row may take the finger from the page it sits in.
 *
 * <p>Compose and RecyclerView let a row have the gesture as soon as the finger has drifted one touch
 * slop sideways, however far it has moved up or down. A thumb starts a downward swipe with such a
 * drift, so pages full of rows keep getting stuck. A row now needs about twice the distance, and the
 * finger has to move twice as far sideways as up or down. The page's own rule is unchanged, so it
 * wins every swipe that is not clearly meant for the row.
 */
@SuppressWarnings("unused")
public final class RowGesture {

    private static final float ROW_SLOP = 2.25f;
    private static final float ROW_DIRECTION = 2f;

    private RowGesture() {
    }

    static boolean isSideways(float dx, float dy) {
        return Math.abs(dx) >= Math.abs(dy) * ROW_DIRECTION;
    }

    private static boolean isRow(Object orientation) {
        return orientation instanceof Enum && "Horizontal".equals(((Enum<?>) orientation).name())
                && MaterialYouConfig.isCiderCalmRows();
    }

    /** Compose: the distance a detector of this orientation has to see before it takes the finger. */
    public static float composeSlop(Object orientation, float slop) {
        return isRow(orientation) ? slop * ROW_SLOP : slop;
    }

    /**
     * Compose: {@code passed} is the result of comparing the distance with the slop, negative for
     * "not yet". {@code total} is the packed offset since the finger came down.
     */
    public static int composePassed(int passed, Object orientation, long total) {
        if (passed < 0 || !isRow(orientation)) return passed;
        float dx = Float.intBitsToFloat((int) (total >> 32));
        float dy = Float.intBitsToFloat((int) total);
        return isSideways(dx, dy) ? passed : -1;
    }

    /** RecyclerView: the sideways slop for a finger that has moved this far in total. */
    public static int listSlop(int dx, int dy, int slop) {
        if (!MaterialYouConfig.isCiderCalmRows()) return slop;
        return isSideways(dx, dy) ? Math.round(slop * ROW_SLOP) : Integer.MAX_VALUE;
    }
}
