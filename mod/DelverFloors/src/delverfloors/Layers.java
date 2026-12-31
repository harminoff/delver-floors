package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.List;

/**
 * A test of thin layers (DELVERFLOORS_LEVEL=layers; docs/CROSSOVER.md): a stack of layers (DELVERFLOORS_FLOORS of them, 6
 * when not set, 1 to MOST), each one passage high, a body crossing between any two neighbours anywhere by its height,
 * as in the tower. There are no floors joined by stairs: a way goes up or down a layer wherever it climbs, so passages
 * lie over passages over passages, and a way can climb a layer, go on, climb another and come down again. To Layout
 * every layer is a floor (layer 0, A, on top), with no links.
 *
 * As in the weave test, the level is first laid out as columns: every local square has the open spaces in it, from
 * bottom to top. Then each layer's part takes, square by square, the one space that reaches into its band (slice). A
 * space that reaches more than one band (a ramp, the atrium) is in each of those parts; more than one space in a band
 * at one square can't be made, and stops the build.
 *
 * Layer n walks at g(n) = G - PITCH n. A passage is PASSAGE high and the slab between it and the passage above is
 * PITCH - PASSAGE thick. In local squares:
 *
 *   atrium   x 20..29, y 12..21, open from the bottom layer's floor to ROOF over the top layer: a well through them all
 *   gallery  x 18..31, y 10..23 round the atrium, 2 wide, on every layer; its inner side open to the atrium
 *   bridges  across the atrium on every layer but the bottom: east-west (y 16..17) on an even layer, north-south
 *            (x 24..25) on an odd one, each crossing over the one below; a slab PITCH - PASSAGE thick under each
 *   lanes    east (x 34..35) and west (x 14..15) of the gallery, y 10..19: the ramp down from layer n to n + 1 is in the
 *            east lane when n is even, the west when odd. Its head (y 10..11) at layer n, joined to the gallery by a
 *            stub (x 32..33 or 16..17, y 10..11); then RAMP steps down going south (y 12..17); its foot (y 18..19) at
 *            layer n + 1, joined by a stub to that layer's gallery. The ramps in one lane are two layers apart.
 *
 * So the way down goes half round a gallery, down a ramp, half round the next gallery and down the other lane's ramp.
 *
 * The lights: each lamp is put in every layer's part whose band it reaches, with a margin, and none casts shadows
 * (the game traces shadows across the map only, through solid squares, which differ from layer to layer). The game
 * dims a light by its distance in height too, so a lamp in a far layer's part lights nothing there; a square in more
 * than one part is lit the same in each, which a crossing needs.
 */
final class Layers {
    /** Whether this run's level is this one. */
    static final boolean ON = "layers".equalsIgnoreCase(System.getenv("DELVERFLOORS_LEVEL"));
    static final String NAME = "Delver Floors layers test";

    /** Layers: DELVERFLOORS_FLOORS, 6 when not set, 1 to MOST. */
    static final int MOST = 64;
    static final int LAYERS = Math.max(1, Math.min(MOST, Main.number(System.getenv("DELVERFLOORS_FLOORS"), 6)));

    static final int WIDTH = 51, DEPTH = 34;
    /** Parts to a row of the map, and how far apart the rows are. */
    static final int PER_ROW = 16, ROW_PITCH = 51;
    /** The top layer's walk, how far apart layers are, a passage's height, and the atrium's roof over the top layer. */
    static final float G = -0.5f, PITCH = 1.7f, PASSAGE = 1.2f, ROOF = 3.0f;
    /** A ramp's steps, each STEP: the last step is onto the next layer's floor. */
    static final int RAMP = 6;
    static final float STEP = PITCH / (RAMP + 1);
    /** Between layer n and n + 1: their split, SPLIT over layer n + 1's walk (above its passages' roof, below layer n's
     *  floor), and where a body crosses, CROSS over it (halfway up a ramp, between its third and fourth steps). */
    static final float SPLIT = PITCH - 0.25f, CROSS = 0.85f;
    static final int AX0 = 20, AX1 = 29, AY0 = 12, AY1 = 21;
    static final int EAST_LANE = 34, WEST_LANE = 14, LANE_TOP = 10, LANE_FOOT = 18;
    /** Where the player starts: the top layer's gallery, at the west end of its bridge. */
    static final float START_X = 18.5f, START_Y = 17f;

    /** The warm lights' colour in each layer, so a picture shows which layer it is of. */
    private static final Color[] WARM = {
            new Color(1.0f, 0.78f, 0.5f, 1f), new Color(0.75f, 0.85f, 1.0f, 1f), new Color(0.8f, 1.0f, 0.65f, 1f), new Color(1.0f, 0.7f, 0.7f, 1f),
    };

    /** An open space in a column: its floor and ceiling, and its floor's picture (null: the game's own). */
    private static final class Space {
        float floor, ceiling;
        String atlas;
        int tex;

        Space(float floor, float ceiling) {
            this.floor = floor;
            this.ceiling = ceiling;
        }
    }

    /** A light: a local place, its height (the map's), colour and reach. */
    private static final class Lamp {
        final float x, y, z, range;
        final Color colour;

        Lamp(float x, float y, float z, Color colour, float range) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.colour = new Color(colour);
            this.range = range;
        }
    }

    private static final List<List<Space>> columns = new ArrayList<List<Space>>();
    private static final List<Lamp> lamps = new ArrayList<Lamp>();

    private Layers() {
    }

    static float walk(int n) {
        return G - PITCH * n;
    }

    static int originX(int k) {
        return (k % PER_ROW) * WIDTH;
    }

    static int originY(int k) {
        return (k / PER_ROW) * ROW_PITCH;
    }

    /** The lane of the ramp down from layer n. */
    static int lane(int n) {
        return n % 2 == 0 ? EAST_LANE : WEST_LANE;
    }

    /** The stub between the gallery and a lane: its first x. */
    static int stub(int lane) {
        return lane == EAST_LANE ? 32 : 16;
    }

    static Layout layout() {
        float[] split = new float[Math.max(0, LAYERS - 1)], cross = new float[Math.max(0, LAYERS - 1)];
        for (int k = 0; k < LAYERS - 1; k++) {
            split[k] = walk(k + 1) + SPLIT;
            cross[k] = walk(k + 1) + CROSS;
        }
        int[] x = new int[LAYERS], y = new int[LAYERS], w = new int[LAYERS], d = new int[LAYERS];
        for (int k = 0; k < LAYERS; k++) {
            x[k] = originX(k);
            y[k] = originY(k);
            w[k] = WIDTH;
            d[k] = DEPTH;
        }
        Layout layout = new Layout(x, y, w, d, split, cross);   // no links: a body crosses anywhere, as in the tower
        layout.thinLayers = true;
        return layout;
    }

    static Level build() {
        long began = System.nanoTime();
        plan();
        int rows = (LAYERS + PER_ROW - 1) / PER_ROW;
        Level level = new Level(WIDTH * Math.min(LAYERS, PER_ROW), DEPTH + (rows - 1) * ROW_PITCH);
        Layout layout = layout();
        int lights = 0, tiles = 0;
        for (int k = 0; k < LAYERS; k++) {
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
                    tiles++;
                }
            }
            // Every lamp that reaches the part's band, with a margin for the walls' corners just outside it.
            float lo = Float.isInfinite(low) ? -1e9f : low - 1.25f, hi = Float.isInfinite(high) ? 1e9f : high + 1.25f;
            for (Lamp l : lamps) {
                float dz = Math.max(0f, Math.max(lo - l.z, l.z - hi));
                if (dz >= l.range) continue;
                level.entities.add(new Light(l.x + layout.originX[k], l.y + layout.originY[k], l.z, new Color(l.colour), l.range, false, false));
                lights++;
            }
        }
        level.levelName = NAME;
        level.fogColor.set(0f, 0f, 0f, 1f);
        level.fogStart = 8f;
        level.fogEnd = 30f;
        level.viewDistance = 32f;
        Main.log(String.format(java.util.Locale.ROOT, "the layers: %d layers, %d open squares, %d lamps, %d lights in the parts; planned and cut in %.0f ms",
                LAYERS, tiles, lamps.size(), lights, (System.nanoTime() - began) / 1e6));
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
        float bottom = walk(LAYERS - 1), top = walk(0) + ROOF;
        // The atrium, open through every layer, then the bridges' slabs cut out of it.
        open(AX0, AX1, AY0, AY1, bottom, top);
        for (int n = 0; n < LAYERS - 1; n++) {
            float g = walk(n);
            if (n % 2 == 0) solid(AX0, AX1, 16, 17, g - (PITCH - PASSAGE), g);
            else solid(24, 25, AY0, AY1, g - (PITCH - PASSAGE), g);
        }
        for (int n = 0; n < LAYERS; n++) layer(n);
        for (int n = 0; n < LAYERS - 1; n++) ramp(n);
        // The bridges' decks, laid with planks.
        for (int n = 0; n < LAYERS - 1; n++) {
            if (n % 2 == 0) planks(AX0, AX1, 16, 17, walk(n));
            else planks(24, 25, AY0, AY1, walk(n));
        }
    }

    /** Layer n's gallery and lights. */
    private static void layer(int n) {
        float g = walk(n), pass = g + PASSAGE;
        open(18, 31, 10, 11, g, pass);
        open(18, 31, 22, 23, g, pass);
        open(18, 19, 12, 21, g, pass);
        open(30, 31, 12, 21, g, pass);
        Color warm = WARM[n % WARM.length], cool = new Color(0.55f, 0.72f, 1.0f, 1f);
        lamp(n, 19f, 11f, 0.8f, warm, 3.5f);
        lamp(n, 31f, 11f, 0.8f, warm, 3.5f);
        lamp(n, 19f, 23f, 0.8f, warm, 3.5f);
        lamp(n, 31f, 23f, 0.8f, warm, 3.5f);
        lamp(n, 19f, 17f, 0.8f, warm, 3f);
        lamp(n, 31f, 17f, 0.8f, warm, 3f);
        // The atrium, hung at every layer away from the bridges.
        lamp(n, 22f, 14f, 1.2f, cool, 4f);
        lamp(n, 28f, 20f, 1.2f, cool, 4f);
    }

    /** The ramp down from layer n to n + 1, in its lane, and the stubs joining it to the two galleries. */
    private static void ramp(int n) {
        int lane = lane(n), stub = stub(lane);
        float g = walk(n), below = walk(n + 1);
        open(stub, stub + 1, LANE_TOP, LANE_TOP + 1, g, g + PASSAGE);
        open(lane, lane + 1, LANE_TOP, LANE_TOP + 1, g, g + PASSAGE);
        for (int i = 1; i <= RAMP; i++) {
            float floor = g - STEP * i;
            open(lane, lane + 1, LANE_TOP + 1 + i, LANE_TOP + 1 + i, floor, floor + PASSAGE);
        }
        open(lane, lane + 1, LANE_FOOT, LANE_FOOT + 1, below, below + PASSAGE);
        open(stub, stub + 1, LANE_FOOT, LANE_FOOT + 1, below, below + PASSAGE);
        Color plain = new Color(0.9f, 0.88f, 0.8f, 1f);
        lamp(n, lane + 1f, LANE_TOP + 1f, 0.8f, plain, 3f);
        lamp(n, lane + 1f, 15f, 0.8f - PITCH / 2f, plain, 3f);
        lamp(n + 1, lane + 1f, LANE_FOOT + 1f, 0.8f, plain, 3f);
    }

    private static List<Space> col(int x, int y) {
        return columns.get(x + y * WIDTH);
    }

    /** Opens floor to ceiling in every square of the box, joining any space it touches. */
    private static void open(int x0, int x1, int y0, int y1, float floor, float ceiling) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                List<Space> c = col(x, y);
                Space s = new Space(floor, ceiling);
                for (int i = c.size() - 1; i >= 0; i--) {
                    Space o = c.get(i);
                    if (o.floor > s.ceiling || o.ceiling < s.floor) continue;
                    s.floor = Math.min(s.floor, o.floor);
                    s.ceiling = Math.max(s.ceiling, o.ceiling);
                    c.remove(i);
                }
                c.add(s);
            }
        }
    }

    /** Fills floor to ceiling with rock in every square of the box, cutting any space it meets. */
    private static void solid(int x0, int x1, int y0, int y1, float floor, float ceiling) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                List<Space> c = col(x, y), out = new ArrayList<Space>();
                for (Space o : c) {
                    if (o.ceiling <= floor || o.floor >= ceiling) {
                        out.add(o);
                        continue;
                    }
                    if (o.floor < floor) out.add(new Space(o.floor, floor));
                    if (o.ceiling > ceiling) out.add(new Space(ceiling, o.ceiling));
                }
                c.clear();
                c.addAll(out);
            }
        }
    }

    /** The planks on a bridge's deck: the space whose floor is at height. */
    private static void planks(int x0, int x1, int y0, int y1, float height) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                for (Space s : col(x, y)) {
                    if (Math.abs(s.floor - height) > 1e-3f) continue;
                    s.atlas = "sewer";
                    s.tex = 2;
                }
            }
        }
    }

    /** A light of layer n, its height above the layer's walk; an entity stands 0.5 above the height it is given. */
    private static void lamp(int n, float x, float y, float height, Color c, float range) {
        lamps.add(new Lamp(x, y, walk(n) + height + 0.5f, c, range));
    }

    /** For the dev server: the plan's numbers. */
    static String describe() {
        return String.format(java.util.Locale.ROOT,
                "{\"layers\":%d,\"pitch\":%.3f,\"passage\":%.3f,\"step\":%.4f,\"split\":%.3f,\"cross\":%.3f,\"top\":%.3f,\"atrium\":[%d,%d,%d,%d],\"lanes\":[%d,%d],\"laneTop\":%d,\"laneFoot\":%d,\"start\":[%.1f,%.1f]}",
                LAYERS, PITCH, PASSAGE, STEP, SPLIT, CROSS, G, AX0, AY0, AX1, AY1, EAST_LANE, WEST_LANE, LANE_TOP, LANE_FOOT, START_X, START_Y);
    }
}
