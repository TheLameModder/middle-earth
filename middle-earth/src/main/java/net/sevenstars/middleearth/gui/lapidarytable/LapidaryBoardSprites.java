package net.sevenstars.middleearth.gui.lapidarytable;

/** Faceting screen sprite positions in lapidary_faceting.png, each {u, v, width, height, x, y} on the board. */
final class LapidaryBoardSprites {
    static final int TEXTURE_WIDTH = 512, TEXTURE_HEIGHT = 260;

    static final int[][] WHEEL = {{249, 0, 15, 94, 77, 24}, {265, 0, 15, 94, 77, 24}, {281, 0, 15, 94, 77, 24}};
    static final int[][] LENSES = {{297, 0, 126, 61, 17, 62}, {249, 95, 126, 61, 17, 62}, {376, 95, 126, 61, 17, 62}};
    static final int[][] LENS_PATCH = {{393, 157, 13, 29, 78, 89}, {407, 157, 13, 29, 78, 89}, {421, 157, 13, 29, 78, 89}, {435, 157, 13, 29, 78, 89}, {449, 157, 13, 29, 78, 89}, {463, 157, 13, 29, 78, 89}, {435, 157, 13, 29, 78, 89}, {449, 157, 13, 29, 78, 89}, {463, 157, 13, 29, 78, 89}};
    static final int[][] LAMP = {null, {249, 157, 71, 60, 7, 17}, {321, 157, 71, 60, 7, 17}};
    static final int[][] LAMP_PATCH = {null, null, null, null, null, null, null, null, null, {319, 218, 12, 11, 78, 64}, {319, 218, 12, 11, 78, 64}, {319, 218, 12, 11, 78, 64}, {332, 218, 12, 11, 78, 64}, {332, 218, 12, 11, 78, 64}, {332, 218, 12, 11, 78, 64}, {345, 218, 12, 11, 78, 64}, {345, 218, 12, 11, 78, 64}, {345, 218, 12, 11, 78, 64}, {358, 218, 12, 11, 78, 64}, {358, 218, 12, 11, 78, 64}, {358, 218, 12, 11, 78, 64}, {371, 218, 12, 11, 78, 64}, {371, 218, 12, 11, 78, 64}, {371, 218, 12, 11, 78, 64}, {384, 218, 12, 11, 78, 64}, {384, 218, 12, 11, 78, 64}, {384, 218, 12, 11, 78, 64}};

    private LapidaryBoardSprites() {
    }
}
