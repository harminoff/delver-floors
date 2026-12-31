package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * A test of passages over and under each other (DELVERFLOORS_LEVEL=weave; docs/CROSSOVER.md): storeys one above the other
 * (DELVERFLOORS_FLOORS of them, 1 when not set, 1 to MOST), each a floor with a gallery layer. A storey is two parts of
 * the map that are one place. To Layout every part is a floor: storey s is floors 2s (its gallery layer, on top) and
 * 2s + 1 (its floor), so drawing, crossing and the dev server work as in the tower. Storey 0 is A and B.
 *
 * The level is first laid out as columns: every local square has the open spaces in it, from bottom to top (a passage
 * under a bridge has two, and every storey adds its own). Then each part takes, square by square, the one space that
 * reaches into its band (slice): a floor everything between its storey's split and the split above the storey below,
 * a gallery layer everything between the split above its storey's floor and the split under the storey above. A space
 * that reaches two bands (a ramp, the tall room, a stair, a hole) is in both, the way the tower's holes and stairwells
 * are; one in only one band (a passage, a deck) is in that part alone. More than one space in a band at one square
 * can't be made, and stops the build.
 *
 * Every storey has the same plan, DROP lower than the one above. In storey 0's heights:
 *
 *   the floor walks at G (-0.5); passages are PASSAGE high, so they stay below SPLIT and are in the floor's part only
 *   decks (bridges, raised passages) walk at DECK, their underside UNDER, SPLIT inside them; in the gallery layer only
 *   ramps rise from G to DECK in 6 squares of 0.243, then a last step onto the deck; in both
 *   the tall room is TALL high, under a deck in places; in both
 *
 *   R1      the start, x 3..9, y 2..7, and its way down to P1 (x 5..6, y 8..9)
 *   P1      a passage east-west, x 3..39, y 10..11: it goes under the weave crossing at x 14..15, roof UNDER there
 *   R2      x 10..17, y 2..3, from R1's north-east corner
 *   P2      the over passage, x 14..15: from R2 a ramp up (y 4..9), the deck over P1 (y 10..11), a ramp down (y 12..17),
 *           then level (y 18..19)
 *   P3      x 16..25, y 18..19, from P2's foot east to the tall room's door (x 24..25, y 20)
 *   T       the tall room, x 20..29, y 21..30, crossed east-west by the bridge (y 25..26), UNDER over the floor under it
 *   P4      x 10..11, y 12..26, from P1 south; then a ramp up east (x 12..17, y 25..26) onto the bridge
 *   bridge  x 18..31, y 25..26: through T's west wall, over T, through its east wall; then a ramp down east
 *           (x 32..37) and P5 (x 38..39, y 12..26) north back to P1
 *
 * And the ways between storeys, with more than one:
 *
 *   A       x 18..19, y 12..15, from P1 south to the stair's head
 *   stair   y 14..15, STAIR steps east down from x 20 to x 32, DROP in all, to B of the storey below
 *   B       x 33..37, y 14..15, east to P5: where the stair from the storey above comes out
 *   alcoves x 32..37 from P5 west, y 17..18 and y 20..21; at the end of one (y 17..18 in an even storey, 20..21 in an
 *           odd one), x 32..33, a hole to the end of the same alcove in the storey below, where that storey's other
 *           alcove holds its own hole
 *
 * With more than one storey the level has links (Layout.withLinks), as the maze has: between a storey's floor and the
 * gallery layer of the storey below a body crosses only on the stair or in the hole. Between a storey's two parts it
 * crosses anywhere (Layout.withStoreys), up a ramp or off a deck.
 *
 * The lights. Each storey's lights are in both its parts, at the same place: the two parts are one place, so each light
 * really is in both, and a square that is in both is then lit the same in each, which a crossing needs. Where a body
 * crosses from one storey to the next (the stair's middle, the hole), the parts on both sides must hold the same lights
 * too, so every light that reaches there is put in the parts of both storeys (shareAtCrossings).
 */
final class Weave {
    /** Whether this run's level is this one. */
    static final boolean ON = "weave".equalsIgnoreCase(System.getenv("DELVERFLOORS_LEVEL"));
    static final String NAME = "Delver Floors weave test";

    /** Storeys: DELVERFLOORS_FLOORS, 1 when not set (1 to MOST: two parts each, the tower's most parts). */
    static final int MOST = Tower.MOST / 2;
    static final int STOREYS = Math.max(1, Math.min(MOST, Main.number(System.getenv("DELVERFLOORS_FLOORS"), 1)));
    static final int PARTS = STOREYS * 2;

    static final int WIDTH = 51, DEPTH = 34;
    /** Parts to a row of the map, and how far apart the rows are (three pieces of the map, so no light reaches the next). */
    static final int PER_ROW = 16, ROW_PITCH = 51;
    /** The top storey's parts as Layout has them: the gallery layer on top. */
    static final int GALLERY = 0, FLOOR = 1;
    static final float G = -0.5f, PASSAGE = 1.5f, TALL = 3.2f;
    /** How far each storey is below the one above, as in the maze. */
    static final float DROP = 4f;
    /** The deck's walking height and underside, and between them where a storey's parts are cut apart. */
    static final float DECK = G + 1.7f, UNDER = DECK - 0.5f, SPLIT = G + 1.6f;
    /** Where the feet move a body between a storey's parts: halfway up a ramp, between its third and fourth steps. */
    static final float CROSS = G + 0.85f;
    /** Between a storey's floor and the gallery layer of the one below: their split, and where a body crosses (stair step 5 to 6). */
    static final float SPLIT_DOWN = G - 0.7f, CROSS_DOWN = G - 1.55f;
    static final int RAMP = 6;
    static final float STEP = (DECK - G) / (RAMP + 1);
    /** The stair down to the next storey: its steps, each RISE lower, and the head room over each (less than DROP - PASSAGE... so two storeys' steps never share a band). */
    static final int STAIR = 13, STAIR_X = 20, STAIR_Y = 14;
    static final float RISE = DROP / (STAIR + 1), STAIR_ROOM = 1.6f;
    /** The holes down to the next storey: x, and y in an even storey and an odd one. */
    static final int HOLE_X = 32, HOLE_Y_EVEN = 17, HOLE_Y_ODD = 20;
    /** Where the player starts: R1, in the top storey's floor. */
    static final float START_X = 6f, START_Y = 5f;

    /** The warm lights' colour in each storey, so a picture shows which storey it is of. */
    private static final Color[] WARM = {
            new Color(1.0f, 0.78f, 0.5f, 1f), new Color(0.75f, 0.85f, 1.0f, 1f), new Color(0.8f, 1.0f, 0.65f, 1f), new Color(1.0f, 0.7f, 0.7f, 1f),
    };

    /** An open space in a column: its floor and ceiling, and its floor's picture (null: the game's own). */
    private static final class Space {
        final float floor, ceiling;
        String atlas;
        int tex;

        Space(float floor, float ceiling) {
            this.floor = floor;
            this.ceiling = ceiling;
        }
    }

    /** A light: a local place, its height (the map's), colour and reach, and the storeys whose parts it is in (lo to hi). */
    private static final class Lamp {
        final float x, y, z, range;
        final Color colour;
        int lo, hi;

        Lamp(float x, float y, float z, Color colour, float range, int lo, int hi) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.colour = new Color(colour);
            this.range = range;
            this.lo = lo;
            this.hi = hi;
        }

        /** Whether it lights any of the box (local places and heights). */
        boolean reaches(float x0, float x1, float y0, float y1, float z0, float z1) {
            float dx = Math.max(0f, Math.max(x0 - x, x - x1)), dy = Math.max(0f, Math.max(y0 - y, y - y1)), dz = Math.max(0f, Math.max(z0 - z, z - z1));
            return dx * dx + dy * dy + dz * dz < range * range;
        }
    }

    private static final List<List<Space>> columns = new ArrayList<List<Space>>();
    private static final List<Lamp> lamps = new ArrayList<Lamp>();
    /** From the last build: lights put in a neighbouring storey's parts because they reach where bodies cross (shareAtCrossings). */
    static int shared;

    private Weave() {
    }

    /** Storey s's floor, gallery layer, and the height its floor walks at. */
    static int floorOf(int s) {
        return 2 * s + 1;
    }

    static int galleryOf(int s) {
        return 2 * s;
    }

    static float walk(int s) {
        return G - DROP * s;
    }

    static int originX(int k) {
        return (k % PER_ROW) * WIDTH;
    }

    static int originY(int k) {
        return (k / PER_ROW) * ROW_PITCH;
    }

    static int holeY(int s) {
        return s % 2 == 0 ? HOLE_Y_EVEN : HOLE_Y_ODD;
    }

    static Layout layout() {
        float[] split = new float[PARTS - 1], cross = new float[PARTS - 1];
        boolean[] same = new boolean[PARTS - 1];
        for (int k = 0; k < PARTS - 1; k++) {
            int s = k / 2;
            same[k] = k % 2 == 0;
            split[k] = walk(s) + (same[k] ? SPLIT - G : SPLIT_DOWN - G);
            cross[k] = walk(s) + (same[k] ? CROSS - G : CROSS_DOWN - G);
        }
        int[] x = new int[PARTS], y = new int[PARTS], w = new int[PARTS], d = new int[PARTS];
        for (int k = 0; k < PARTS; k++) {
            x[k] = originX(k);
            y[k] = originY(k);
            w[k] = WIDTH;
            d[k] = DEPTH;
        }
        Layout layout = new Layout(x, y, w, d, split, cross);
        if (STOREYS == 1) return layout;   // one storey: no links, a body crosses anywhere, as in the tower
        // The links: the stair and the hole between each storey's floor and the gallery layer of the one below.
        int n = STOREYS - 1;
        int[] lf = new int[2 * n], lx = new int[2 * n], ly = new int[2 * n], lw = new int[2 * n], ld = new int[2 * n];
        for (int s = 0; s < n; s++) {
            lf[2 * s] = floorOf(s);
            lx[2 * s] = STAIR_X;
            ly[2 * s] = STAIR_Y;
            lw[2 * s] = STAIR;
            ld[2 * s] = 2;
            lf[2 * s + 1] = floorOf(s);
            lx[2 * s + 1] = HOLE_X;
            ly[2 * s + 1] = holeY(s);
            lw[2 * s + 1] = 2;
            ld[2 * s + 1] = 2;
        }
        return layout.withLinks(lf, lx, ly, lw, ld).withStoreys(same);
    }

    static Level build() {
        long began = System.nanoTime();
        plan();
        int rows = (PARTS + PER_ROW - 1) / PER_ROW;
        Level level = new Level(WIDTH * Math.min(PARTS, PER_ROW), DEPTH + (rows - 1) * ROW_PITCH);
        Layout layout = layout();
        int lights = 0;
        for (int k = 0; k < PARTS; k++) {
            float low = layout.bandLow(k), high = layout.bandHigh(k);
            for (int y = 0; y < DEPTH; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    Space s = slice(x, y, low, high);
                    if (s == null) continue;   // a tile left out is solid
                    Tile t = new Tile();
                    t.floorHeight = s.floor;
                    t.ceilHeight = s.ceiling;
                    if (s.atlas != null) {
                        t.floorTexAtlas = s.atlas;
                        t.floorTex = (byte) s.tex;
                    }
                    level.setTile(x + layout.originX[k], y + layout.originY[k], t);
                }
            }
            int s = k / 2;
            for (Lamp l : lamps) {
                if (s < l.lo || s > l.hi) continue;
                level.entities.add(new Light(l.x + layout.originX[k], l.y + layout.originY[k], l.z, new Color(l.colour), l.range, false, true));
                lights++;
            }
        }
        level.levelName = NAME;
        level.fogColor.set(0f, 0f, 0f, 1f);
        level.fogStart = 8f;
        level.fogEnd = 30f;
        level.viewDistance = 32f;
        Main.log(String.format(java.util.Locale.ROOT, "the weave: %d storeys, %d parts, %d lights in them (%d lights shared with the next storey); planned and cut in %.0f ms",
                STOREYS, PARTS, lights, shared, (System.nanoTime() - began) / 1e6));
        return level;
    }

    /** The one space of a column that reaches between low and high, or null for rock. */
    private static Space slice(int x, int y, float low, float high) {
        Space found = null;
        for (Space s : columns.get(x + y * WIDTH)) {
            if (s.floor >= high || s.ceiling <= low) continue;
            if (found != null) throw new IllegalStateException("two spaces at (" + x + ", " + y + ") between " + low + " and " + high);
            found = s;
        }
        return found;
    }

    // ------------------------------------------------------------------------------------------------ the plan

    private static void plan() {
        columns.clear();
        lamps.clear();
        for (int i = 0; i < WIDTH * DEPTH; i++) columns.add(new ArrayList<Space>());
        for (int s = 0; s < STOREYS; s++) storey(s);
        // A storey's hole reaches down to the floor of the one below, where that storey has its alcove's end: the
        // same air, so the smaller space goes.
        Comparator<Space> up = new Comparator<Space>() {
            @Override
            public int compare(Space a, Space b) {
                return a.floor != b.floor ? Float.compare(a.floor, b.floor) : Float.compare(b.ceiling, a.ceiling);
            }
        };
        for (List<Space> column : columns) {
            if (column.size() < 2) continue;
            Collections.sort(column, up);
            for (int i = column.size() - 1; i > 0; i--) {
                Space inside = column.get(i), outside = column.get(i - 1);
                if (inside.floor >= outside.floor && inside.ceiling <= outside.ceiling) column.remove(i);
            }
        }
        shareAtCrossings();
    }

    /** Storey s's spaces and lights. */
    private static void storey(int s) {
        float g = walk(s), pass = g + PASSAGE, deck = g + DECK - G, under = g + UNDER - G;
        boolean below = s < STOREYS - 1;
        // R1, its way down to P1, R2.
        open(3, 9, 2, 7, g, pass);
        open(5, 6, 8, 9, g, pass);
        open(10, 17, 2, 3, g, pass);
        // P1, under the weave crossing at x 14..15.
        open(3, 13, 10, 11, g, pass);
        open(14, 15, 10, 11, g, under);
        open(16, 39, 10, 11, g, pass);
        // P2: up from R2, over P1, down, level.
        for (int i = 1; i <= RAMP; i++) {
            ramp(14, 15, 3 + i, 3 + i, g, i);
            ramp(14, 15, 18 - i, 18 - i, g, i);
        }
        deck(14, 15, 10, 11, deck);
        open(14, 15, 18, 19, g, pass);
        // P3 and the tall room's door.
        open(16, 25, 18, 19, g, pass);
        open(24, 25, 20, 20, g, pass);
        // T, and the bridge over it, in through its west wall and out through its east.
        open(20, 29, 21, 24, g, g + TALL);
        open(20, 29, 25, 26, g, under);
        open(20, 29, 27, 30, g, g + TALL);
        deck(18, 31, 25, 26, deck);
        // P4 from P1 down to the ramp up onto the bridge; the ramp down from it, and P5 back up to P1.
        open(10, 11, 12, 26, g, pass);
        for (int i = 1; i <= RAMP; i++) {
            ramp(11 + i, 11 + i, 25, 26, g, i);
            ramp(38 - i, 38 - i, 25, 26, g, i);
        }
        open(38, 39, 12, 26, g, pass);
        // The ways between storeys: A to the stair's head, the stair, B from the stair above, the alcoves and a hole.
        open(18, 19, 12, 15, g, pass);
        if (below) {
            for (int i = 1; i <= STAIR; i++) {
                float floor = g - RISE * i;
                open(STAIR_X - 1 + i, STAIR_X - 1 + i, STAIR_Y, STAIR_Y + 1, floor, floor + STAIR_ROOM);
            }
        }
        open(33, 37, 14, 15, g, pass);
        open(32, 37, HOLE_Y_EVEN, HOLE_Y_EVEN + 1, g, pass);
        open(32, 37, HOLE_Y_ODD, HOLE_Y_ODD + 1, g, pass);
        if (below) {
            int hy = holeY(s);
            for (int i = 0; i < 4; i++) {
                List<Space> c = col(HOLE_X + i % 2, hy + i / 2);
                c.remove(c.size() - 1);   // the alcove's end, just opened, goes: the hole takes its place
                c.add(new Space(walk(s + 1), pass));
            }
        }

        Color warm = WARM[s % WARM.length], cool = new Color(0.55f, 0.72f, 1.0f, 1f), plain = new Color(0.9f, 0.88f, 0.8f, 1f);
        lamp(s, 6f, 4.5f, 1.0f, warm, 6f);
        lamp(s, 8f, 10.5f, 1.0f, warm, 5f);
        lamp(s, 14.5f, 10.5f, 0.8f, warm, 2.5f);   // under the crossing
        lamp(s, 24f, 10.5f, 1.0f, warm, 4f);
        lamp(s, 34f, 10.5f, 1.0f, warm, 5f);
        lamp(s, 14.5f, 2.5f, 1.0f, warm, 3f);
        lamp(s, 14.5f, 6.5f, 1.6f, plain, 4f);   // P2's ramps and its deck
        lamp(s, 14.5f, 10.5f, DECK - G + 1.0f, plain, 3f);
        lamp(s, 14.5f, 14.5f, 1.6f, plain, 4f);
        lamp(s, 20f, 18.5f, 1.0f, warm, 4f);
        lamp(s, 10.5f, 18f, 1.0f, warm, 5f);
        lamp(s, 38.5f, 14f, 1.0f, warm, 5f);   // P5, B and the alcoves
        lamp(s, 38.5f, 22f, 1.0f, warm, 4f);
        lamp(s, 24.5f, 22.5f, 2.6f, cool, 6f);   // T, high up, and under the bridge
        lamp(s, 24.5f, 29f, 2.6f, cool, 6f);
        lamp(s, 24.5f, 25.5f, 0.5f, cool, 3.5f);
        lamp(s, 15f, 25.5f, 1.6f, plain, 4.5f);   // the bridge's ramps and its ends
        lamp(s, 18.8f, 25.5f, DECK - G + 1.0f, plain, 3f);
        lamp(s, 30.8f, 25.5f, DECK - G + 1.0f, plain, 3f);
        lamp(s, 35f, 25.5f, 1.6f, plain, 3f);
        lamp(s, 18.5f, 13.5f, 1.0f, warm, 4f);   // A
        if (below) {
            lamp(s, 22f, 14.5f, -0.4f, plain, 3f);   // down the stair: its head, middle and foot
            lamp(s, 26f, 14.5f, -1.4f, plain, 3f);
            lamp(s, HOLE_X + 1f, holeY(s) + 1f, -1.2f, plain, 2.5f);   // in the hole, as a body falls past the crossing
            // The stair's foot is in the storey below's parts (below the floor's band), so its light is put in those.
            lamps.add(new Lamp(30.5f, 14.5f, g - 2.6f + 0.5f, plain, 3f, s + 1, s + 1));
        }
    }

    /**
     * Where a body crosses between storey s's floor and the gallery layer of the storey below (the middle of the stair,
     * the hole), both parts must hold the same lights, or whatever the player holds changes colour as they cross. So
     * every light that reaches there from either storey is put in the parts of both, as often as needed until each
     * crossing has the same lights on both sides.
     */
    private static void shareAtCrossings() {
        shared = 0;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int s = 0; s < STOREYS - 1; s++) {
                float low = walk(s) + CROSS_DOWN - G - 0.2f, high = walk(s) + CROSS_DOWN - G + 1.1f;
                int hy = holeY(s);
                for (Lamp l : lamps) {
                    boolean upper = l.lo <= s && s <= l.hi, lower = l.lo <= s + 1 && s + 1 <= l.hi;
                    if (upper == lower) continue;
                    if (!l.reaches(STAIR_X + 3, STAIR_X + 7, STAIR_Y, STAIR_Y + 2, low, high)
                            && !l.reaches(HOLE_X - 0.5f, HOLE_X + 2.5f, hy - 0.5f, hy + 2.5f, low, high)) continue;
                    if (upper) l.hi = s + 1;
                    else l.lo = s;
                    shared++;
                    changed = true;
                }
            }
        }
    }

    private static List<Space> col(int x, int y) {
        return columns.get(x + y * WIDTH);
    }

    private static void open(int x0, int x1, int y0, int y1, float floor, float ceiling) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) col(x, y).add(new Space(floor, ceiling));
    }

    /** Step i of a ramp from storey floor g up to its deck (1 the lowest), a passage's height above its tread. */
    private static void ramp(int x0, int x1, int y0, int y1, float g, int i) {
        float floor = g + STEP * i;
        open(x0, x1, y0, y1, floor, floor + PASSAGE);
    }

    /** A deck: walked at its height, a passage's height under its roof, laid with planks. */
    private static void deck(int x0, int x1, int y0, int y1, float height) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                Space s = new Space(height, height + PASSAGE);
                s.atlas = "sewer";
                s.tex = 2;
                col(x, y).add(s);
            }
        }
    }

    /** A light of storey s, its height above the storey's floor; an entity stands 0.5 above the height it is given. */
    private static void lamp(int s, float x, float y, float height, Color c, float range) {
        lamps.add(new Lamp(x, y, walk(s) + height + 0.5f, c, range, s, s));
    }
}
