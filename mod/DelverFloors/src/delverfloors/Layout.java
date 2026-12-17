package delverfloors;

/**
 * Where each floor is: its part of the map (the floors lie side by side there) and its heights (they look stacked).
 * Whoever builds the level makes one and sets Layout.now. Drawing, crossing and the dev server ask only this, so a
 * level built another way (more floors, other sizes, a generated dungeon) only has to fill one in.
 *
 * Floor 0 is the top. Floor k's part of the map is the rectangle width[k] by depth[k] squares from
 * (originX[k], originY[k]). A local place (lx, ly) on floor k is the map's (originX[k] + lx, originY[k] + ly), and
 * the same local place on every floor is one spot above another. Each origin must be a multiple of 17 squares, the
 * size of the game's pieces of the map, so that every piece belongs to one floor.
 *
 * It is plain numbers, so it can be written out with a saved game and read back.
 */
final class Layout {
    /** The layout of the level being played, or null when it isn't one of ours. */
    static Layout now;

    final int floors;
    final int[] originX, originY, width, depth;
    /** split[k], for every floor but the last: a height in the slab under floor k. Floor k is drawn above it, floor k + 1 below. */
    final float[] split;
    /** cross[k], for every floor but the last: the height of the feet at which a body moves between floor k and floor k + 1. */
    final float[] cross;

    Layout(int[] originX, int[] originY, int[] width, int[] depth, float[] split, float[] cross) {
        floors = originX.length;
        if (originY.length != floors || width.length != floors || depth.length != floors || split.length != floors - 1 || cross.length != floors - 1) {
            throw new IllegalArgumentException("a layout of " + floors + " floors needs that many places and one fewer heights");
        }
        this.originX = originX;
        this.originY = originY;
        this.width = width;
        this.depth = depth;
        this.split = split;
        this.cross = cross;
    }

    /** Floors of one size in a row along x, each starting where the last ended. */
    static Layout row(int floors, int width, int depth, float[] split, float[] cross) {
        int[] x = new int[floors], y = new int[floors], w = new int[floors], d = new int[floors];
        for (int k = 0; k < floors; k++) {
            x[k] = k * width;
            w[k] = width;
            d[k] = depth;
        }
        return new Layout(x, y, w, d, split, cross);
    }

    /** For floorAt: which floor's part each of the game's 17-square pieces of the map is in (-1: none), made on first use. */
    private int[] pieceFloor;
    private int piecesX, piecesY;

    /** Which floor's part of the map a place is in; the nearest one's, for a place in none. */
    int floorAt(float x, float y) {
        // Asked for every piece of the map every frame, so first the piece's floor (with many floors a search
        // through them all costs a fifth of a millisecond a frame), then the search.
        if (pieceFloor == null) {
            for (int k = 0; k < floors; k++) {
                piecesX = Math.max(piecesX, (originX[k] + width[k] + 16) / 17);
                piecesY = Math.max(piecesY, (originY[k] + depth[k] + 16) / 17);
            }
            int[] pieces = new int[piecesX * piecesY];
            java.util.Arrays.fill(pieces, -1);
            for (int k = 0; k < floors; k++) {
                for (int py = originY[k] / 17; py < (originY[k] + depth[k] + 16) / 17; py++) {
                    for (int px = originX[k] / 17; px < (originX[k] + width[k] + 16) / 17; px++) pieces[px + py * piecesX] = k;
                }
            }
            pieceFloor = pieces;
        }
        if (x >= 0f && y >= 0f) {
            int px = (int) (x / 17f), py = (int) (y / 17f);
            if (px < piecesX && py < piecesY) {
                int k = pieceFloor[px + py * piecesX];
                if (k >= 0 && x >= originX[k] && x < originX[k] + width[k] && y >= originY[k] && y < originY[k] + depth[k]) return k;
            }
        }
        int nearest = 0;
        float least = Float.MAX_VALUE;
        for (int k = 0; k < floors; k++) {
            float dx = x < originX[k] ? originX[k] - x : x >= originX[k] + width[k] ? x - (originX[k] + width[k]) : 0f;
            float dy = y < originY[k] ? originY[k] - y : y >= originY[k] + depth[k] ? y - (originY[k] + depth[k]) : 0f;
            if (dx == 0f && dy == 0f) return k;
            if (dx + dy < least) {
                least = dx + dy;
                nearest = k;
            }
        }
        return nearest;
    }

    /**
     * The floor a body should be moved to, or -1 to leave it where it is: with its feet below the crossing height
     * under its floor, the floor below; above the one over its floor, the floor above. This is the one rule for
     * crossing, for the player and for anything else that moves between floors.
     */
    int crossTo(float x, float y, float feet) {
        int from = floorAt(x, y);
        float lx = x - originX[from], ly = y - originY[from];
        if (from < floors - 1 && feet < cross[from] && mayCross(from, lx, ly)) return from + 1;
        if (from > 0 && feet > cross[from - 1] && mayCross(from - 1, lx, ly)) return from - 1;
        return -1;
    }

    /**
     * The links between floors, for a level whose floors have places a body can be below the crossing height
     * other than its holes (a generated dungeon's pits, water and low rooms). Link i joins floor linkFloor[i] and
     * the floor below it over the local squares linkX[i] to linkX[i] + linkW[i] - 1 by linkY[i] to
     * linkY[i] + linkD[i] - 1, the same squares on both floors. With no links (the tower), a body crosses anywhere.
     */
    int[] linkFloor = new int[0], linkX = new int[0], linkY = new int[0], linkW = new int[0], linkD = new int[0];

    /** Sets the links (see linkFloor); returns this layout. */
    Layout withLinks(int[] floor, int[] x, int[] y, int[] w, int[] d) {
        if (x.length != floor.length || y.length != floor.length || w.length != floor.length || d.length != floor.length) {
            throw new IllegalArgumentException("each link needs a floor, a place and a size");
        }
        linkFloor = floor;
        linkX = x;
        linkY = y;
        linkW = w;
        linkD = d;
        return this;
    }

    /** Whether a body at a local place may cross between floor upper and the one below: anywhere, or only in a link. */
    boolean mayCross(int upper, float lx, float ly) {
        if (linkFloor.length == 0) return true;
        for (int i = 0; i < linkFloor.length; i++) {
            if (linkFloor[i] == upper && lx >= linkX[i] && lx < linkX[i] + linkW[i] && ly >= linkY[i] && ly < linkY[i] + linkD[i]) return true;
        }
        return false;
    }

    /**
     * For drawing: with this on and links set, another floor's piece is drawn only within NEAR_LINK squares of the
     * link that leads from it towards the player's floor (the only place it can be seen from there). A setting,
     * not part of the level.
     */
    static boolean nearLinksOnly = true;
    static final int NEAR_LINK = 12;

    /**
     * For drawing too, and also only with nearLinksOnly: which of each floor's 17-square pieces can be seen from
     * another floor at all, as bits (px + py * pieces across its part, px and py counted in its part), or null for
     * every piece. The pit (Pit) sets it: from another floor only the middle and the rooms that open onto it can be
     * seen. Saved beside the level with the rest of the layout (ThingsSave).
     */
    long[] shownPieces;

    /**
     * The light everywhere in this level before any lamp or torch (red, green, blue), or null to leave the game's
     * (none). The game keeps it in one place for every level (Level.ambientColor), so Main sets it while this level
     * is played and puts the game's back when it is left. Saved beside the level.
     */
    float[] ambient;

    /** What made the level ("tower", "dungeon", "pit", "maze") and its seed, so a loaded one can be described again. */
    String kind = "";
    long seed;
    /** What it was made with, and what there is to do in it (null for the tower). Both saved beside the level. */
    Settings settings;
    Goal goal;

    /** Whether to draw a piece of floor `floor` (the map's squares x0 to x0 + size, y0 to y0 + size) seen from floor own. */
    boolean mayShow(int floor, int own, float x0, float y0, float size) {
        if (!nearLinksOnly || linkFloor.length == 0 || floor == own) return true;
        int upper = floor > own ? floor - 1 : floor;
        float lx = x0 - originX[floor], ly = y0 - originY[floor];
        if (shownPieces != null && floor < shownPieces.length) {
            int px = (int) Math.floor(lx / 17f), py = (int) Math.floor(ly / 17f), across = (width[floor] + 16) / 17;
            int bit = px + py * across;
            if (px >= 0 && py >= 0 && px < across && bit < 64 && (shownPieces[floor] & (1L << bit)) == 0) return false;
        }
        for (int i = 0; i < linkFloor.length; i++) {
            if (linkFloor[i] != upper) continue;
            float dx = Math.max(0f, Math.max(linkX[i] - (lx + size), lx - (linkX[i] + linkW[i])));
            float dy = Math.max(0f, Math.max(linkY[i] - (ly + size), ly - (linkY[i] + linkD[i])));
            if (dx <= NEAR_LINK && dy <= NEAR_LINK) return true;
        }
        return false;
    }

    /** The lowest height drawn of floor k. */
    float bandLow(int k) {
        return k >= floors - 1 ? -1e9f : split[k];
    }

    /** The highest height drawn of floor k. */
    float bandHigh(int k) {
        return k <= 0 ? 1e9f : split[k - 1];
    }

    /** How far along x something on floor from must move to be at the same local place on floor to. */
    float shiftX(int from, int to) {
        return originX[to] - originX[from];
    }

    /** The same along y. */
    float shiftY(int from, int to) {
        return originY[to] - originY[from];
    }

    /** A floor's name: A is the top, then B, C...; past Z, its number. */
    static String name(int k) {
        return k < 26 ? String.valueOf((char) ('A' + k)) : String.valueOf(k);
    }
}
