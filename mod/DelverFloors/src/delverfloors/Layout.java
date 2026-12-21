package delverfloors;

import java.util.List;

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

    /**
     * For floors that share a storey (CROSSOVER.md: a floor and its gallery layer above it): storey[k] is the storey
     * floor k is part of, the same for the gallery layer and the floor under it. Null when every floor is a storey of
     * its own. Saved beside the level (ThingsSave).
     */
    int[] storey;

    /**
     * anywhere[k], for floors k and k + 1: whether a body crosses between them wherever its feet pass the height, even
     * in a level with links (a floor and its gallery layer: up a ramp, off a deck). Null for none. Saved beside the level.
     */
    boolean[] anywhere;

    /** The storey floor k is part of: storey[k], or k itself. */
    int storeyOf(int k) {
        return storey != null && k >= 0 && k < storey.length ? storey[k] : k;
    }

    /** The lowest floor of a storey, where its ground is (the storey itself when every floor is one). */
    int bottomOf(int s) {
        if (storey == null) return s;
        int last = -1;
        for (int k = 0; k < floors; k++) if (storey[k] == s) last = k;
        return last < 0 ? s : last;
    }

    /** The highest floor of a storey. */
    int topOf(int s) {
        if (storey == null) return s;
        for (int k = 0; k < floors; k++) if (storey[k] == s) return k;
        return s;
    }

    /** Set by the layers test, which has no kind of its own: its floors are thin layers. */
    boolean thinLayers;

    /**
     * Whether this is a level of thin layers (the layers test, a maze in layers, Settings.maze 6): floors a passage high,
     * none sharing a storey, so a tall space is cut into a part on each layer it reaches. A loaded maze says so by its
     * settings, which are saved with it.
     */
    boolean thin() {
        return thinLayers || Settings.MAZE.equals(kind) && settings != null && settings.maze >= 6;
    }

    /** How many storeys. */
    int storeys() {
        return storey == null ? floors : storey[floors - 1] + 1;
    }

    /** Sets which floors share a storey: k and k + 1 do where same[k]; those cross anywhere. Returns this layout. */
    Layout withStoreys(boolean[] same) {
        if (same.length != floors - 1) throw new IllegalArgumentException("a layout of " + floors + " floors has " + (floors - 1) + " pairs");
        anywhere = same;
        storey = new int[floors];
        for (int k = 1; k < floors; k++) storey[k] = storey[k - 1] + (same[k - 1] ? 0 : 1);
        return this;
    }

    /** Whether floors upper and upper + 1 cross only in links (with links set and the pair not crossing anywhere). */
    private boolean linked(int upper) {
        return linkFloor.length > 0 && !(anywhere != null && upper >= 0 && upper < anywhere.length && anywhere[upper]);
    }

    /**
     * Whether a body at a local place may cross between floor upper and the one below: anywhere, or only in a link. In
     * one storey, not in a piece of the lower floor drawn whole between heights of its own (pieceBands: a maze's cavern,
     * which the floor above it in the storey leaves out), however high its feet: it stays where the cavern is.
     */
    boolean mayCross(int upper, float lx, float ly) {
        if (anywhere != null && upper >= 0 && upper < anywhere.length && anywhere[upper] && pieceBands.length > 0
                && pieceBand(upper + 1, originX[upper + 1] + lx, originY[upper + 1] + ly) >= 0) return false;
        if (!linked(upper)) return true;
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

    /**
     * Whether to draw a piece of floor `floor` (the map's squares x0 to x0 + size, y0 to y0 + size) seen from floor own.
     * The player's own storey is always drawn whole (a gallery layer holds the top of every room in it). Another is drawn
     * near the links it is seen through: those of the first pair from it towards the player's floor that crosses only in
     * links (a pair that crosses anywhere, a floor and its gallery layer, is passed over: what is seen through it is seen
     * through the next).
     */
    boolean mayShow(int floor, int own, float x0, float y0, float size) {
        if (!nearLinksOnly || linkFloor.length == 0 || floor == own || storeyOf(floor) == storeyOf(own)) return true;
        int upper = floor > own ? floor - 1 : floor;
        while (!linked(upper)) {
            upper += floor > own ? -1 : 1;
            if (upper < 0 || upper >= floors - 1 || (floor > own ? upper < own : upper >= own)) return true;
        }
        float lx = x0 - originX[floor], ly = y0 - originY[floor];
        if (shownPieces != null && floor < shownPieces.length) {
            int px = (int) Math.floor(lx / 17f), py = (int) Math.floor(ly / 17f), across = (width[floor] + 16) / 17;
            int bit = px + py * across;
            if (px >= 0 && py >= 0 && px < across && bit < 64 && (shownPieces[floor] & (1L << bit)) == 0) return false;
        }
        if (CastleSight.squares(this, floor) != null) return !CastleSight.hidden(this, floor, (int) x0, (int) y0);
        boolean[] seen = Ways.seenNow(this, own, floor);
        if (seen != null) {   // a castle: only pieces with a room in them that can be seen from there
            for (int y = Math.max(0, (int) ly); y < Math.min(depth[floor], (int) (ly + size)); y++)
                for (int x = Math.max(0, (int) lx); x < Math.min(width[floor], (int) (lx + size)); x++) if (seen[x + y * width[floor]]) return true;
            return false;
        }
        for (int i = 0; i < linkFloor.length; i++) {
            if (linkFloor[i] != upper) continue;
            float dx = Math.max(0f, Math.max(linkX[i] - (lx + size), lx - (linkX[i] + linkW[i])));
            float dy = Math.max(0f, Math.max(linkY[i] - (ly + size), ly - (linkY[i] + linkD[i])));
            if (dx <= NEAR_LINK && dy <= NEAR_LINK) return true;
        }
        return false;
    }

    /**
     * Pieces drawn between heights of their own, wider than their floor's band: a room that reaches into the floor
     * below or above (a deep chasm, a tall cavern), whose space there that floor gives up. Each entry is four
     * numbers: the floor, the piece (px + py * pieces across its part, as shownPieces), and the lowest and highest
     * heights drawn. Empty for most levels. Saved beside the level (ThingsSave).
     */
    float[] pieceBands = new float[0];

    /**
     * pieceBands for rooms that reach past their floor's band (each: the floor, its first local square x and y, its size
     * in squares, its lowest and highest heights): every piece of the map a room is in, with the heights of all the rooms
     * in it.
     */
    float[] bandsOf(List<float[]> rooms) {
        List<float[]> bands = new java.util.ArrayList<float[]>();
        for (float[] q : rooms) {
            int k = (int) q[0], x = (int) q[1], y = (int) q[2], size = (int) q[3], across = (width[k] + 16) / 17;
            for (int py = y / 17; py <= (y + size - 1) / 17; py++) {
                for (int px = x / 17; px <= (x + size - 1) / 17; px++) {
                    float bit = px + py * across;
                    float[] had = null;
                    for (float[] b : bands) if (b[0] == k && b[1] == bit) had = b;
                    if (had == null) bands.add(new float[] {k, bit, q[4] - 0.05f, q[5] + 0.05f});
                    else {
                        had[2] = Math.min(had[2], q[4] - 0.05f);
                        had[3] = Math.max(had[3], q[5] + 0.05f);
                    }
                }
            }
        }
        float[] out = new float[bands.size() * 4];
        for (int i = 0; i < bands.size(); i++) System.arraycopy(bands.get(i), 0, out, i * 4, 4);
        return out;
    }

    /** Index of floor k's piece at the map's square (x, y) in pieceBands (its first number), or -1 when it has none. */
    int pieceBand(int k, float x, float y) {
        if (pieceBands.length == 0 || k < 0 || k >= floors) return -1;
        int px = (int) Math.floor((x - originX[k]) / 17f), py = (int) Math.floor((y - originY[k]) / 17f);
        int bit = px + py * ((width[k] + 16) / 17);
        for (int i = 0; i + 3 < pieceBands.length; i += 4) {
            if ((int) pieceBands[i] == k && (int) pieceBands[i + 1] == bit) return i;
        }
        return -1;
    }

    /** The lowest height drawn of floor k's piece of the map that starts at the map's square (x0, y0). */
    float bandLow(int k, float x0, float y0) {
        int i = pieceBand(k, x0 + 0.5f, y0 + 0.5f);
        return i < 0 ? bandLow(k) : Math.min(bandLow(k), pieceBands[i + 2]);
    }

    /** The highest height drawn of that piece. */
    float bandHigh(int k, float x0, float y0) {
        int i = pieceBand(k, x0 + 0.5f, y0 + 0.5f);
        return i < 0 ? bandHigh(k) : Math.max(bandHigh(k), pieceBands[i + 3]);
    }

    /** The lowest height drawn of any floor of floor k's storey (Layout.withStoreys), for what stands across its split. */
    float storeyLow(int k) {
        int j = k;
        while (j + 1 < floors && storeyOf(j + 1) == storeyOf(k)) j++;
        return bandLow(j);
    }

    /** The highest height drawn of any floor of floor k's storey. */
    float storeyHigh(int k) {
        int j = k;
        while (j > 0 && storeyOf(j - 1) == storeyOf(k)) j--;
        return bandHigh(j);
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
