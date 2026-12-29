package net.sevenstars.middleearth.features.boardgames.rules;

/**
 * Range checks for restoring a saved game. A game whose save fails any of them resets instead of loading, so a damaged
 * save can never put a value into play that the rules or the renderers would index with.
 */
final class SavedValues {
    private SavedValues() {
    }

    static boolean within(int value, int min, int max) {
        return value >= min && value <= max;
    }

    /** Whether {@code count} values from {@code from} all lie in {@code [min, max]}. */
    static boolean allWithin(int[] data, int from, int count, int min, int max) {
        for (int i = from; i < from + count; i++) {
            if (!within(data[i], min, max)) return false;
        }
        return true;
    }

    /** A cell index or {@link CellGame#NONE}. */
    static boolean cellOrNone(int cell, int cells) {
        return within(cell, CellGame.NONE, cells - 1);
    }

    /** {@link CellGame#NONE}, {@link CellGame#DRAW} or one of the two seats. */
    static boolean outcome(int winner) {
        return within(winner, CellGame.DRAW, 1);
    }
}
