package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

/**
 * The test level: floors one above the other (three unless DELVERFLOORS_FLOORS says otherwise), laid side by side
 * in one ordinary map.
 *
 * Floor A is the first 51 squares of the map (x 0 to 50), floor B the next 51, floor C the next, and so on, 16 to a
 * row; floor Q starts a second row 34 squares further south, and so on. Each floor uses the same local places, so a
 * spot on floor B is the spot on floor A moved 51 squares east. Each floor is 3 squares below the one above it, with
 * a slab half a square thick between them.
 *
 *   every floor:    a room (local x 2..13, y 2..13)
 *   B, D, ...:      also a passage (x 14..23, y 2..4) and a room to the east (x 24..31, y 2..13)
 *   the holes:      every floor but the last has a square hole round the room's middle (x 9.5 to 10.5 at its
 *                   centre), in runs of three from the top: 6 by 6, then 4 by 4, then 2 by 2, then 6 by 6 again
 *                   (with fewer floors the run is shorter: 4 by 4 then 2 by 2 for three floors, 2 by 2 for two). So
 *                   looking down from a floor shows a ring of each floor below to the end of the run and through it
 *                   the next run, and the middle falls through them all
 *   the stairwells: ten steps of 0.3 from each floor down to the next, built the same in both floors' halves; from
 *                   A, B, ... alternately: A's room east down to B's east room (y 7..8), B's east room west down to
 *                   C's room (y 11..12), C's room east down to D's east room (y 7..8), ...
 *
 * Seen from its own part of the map, a floor's holes are open only COLUMN floors down and up: the rest is never
 * drawn (each floor is cut at its slabs) and never reached (the player crosses into the next floor's part first).
 * Open all the way, every floor's part would hold walls the height of the whole tower.
 *
 * What is drawn of floor k is only what is between the middles of its slabs (FloorsProgram): above splitUnder(k)
 * and below splitUnder(k - 1). Where the player is moved between floors is a different height, crossUnder(k),
 * halfway down the stairwell, where both floors' halves look the same. Both go into the Layout (layout()), which
 * is all that the drawing and the crossing know of the tower.
 */
final class Tower {
    /**
     * Each floor's half is 51 squares wide (three of the game's 17-square pieces), though only the first 32 are used:
     * the light of one floor's rooms must not reach another floor's half, and the game's lights shine through walls
     * further than their shadows stop (at 34 squares, floor C's room lights tinted floor B's east room green).
     */
    static final int REGION_WIDTH = 51, HEIGHT = 17, OFFSET = REGION_WIDTH;
    /**
     * Floors to a row of the map, and how far apart the rows are (two pieces of the map, so no room's light reaches
     * the next row). The game files its lights by square as x + 3000 * y, so a row must stay under 3000 squares.
     */
    static final int PER_ROW = 16, ROW_PITCH = 34;
    /** How many floors: DELVERFLOORS_FLOORS, 3 when not set (1 to MOST). */
    static final int MOST = 256;
    static final int FLOORS = Math.max(1, Math.min(MOST, Main.number(System.getenv("DELVERFLOORS_FLOORS"), 3)));
    /** Holes come in runs of this many floors, each hole 2 squares narrower than the one above (6, 4, 2 wide). */
    static final int RUN = 3;
    /** How many floors down and up a floor's own part of the map is open through the holes. */
    static final int COLUMN = 8;
    static final float TOP_FLOOR = -0.5f, TOP_CEILING = 1.0f, FLOOR_DROP = 3.0f, SLAB = 0.5f;
    static final float STEP = 0.3f;
    static final int STEPS = 10;

    /** How each floor looks: its textures (null: the game's own) and its light. */
    private static final String[] ATLAS = {null, "cold", "sewer", "cave", "temple", "dungeon"};
    private static final byte[] FLOOR_TEX = {0, 12, 2, 8, 8, 12}, WALL_TEX = {0, 2, 0, 0, 1, 0};
    private static final Color[] LIGHT = {
            new Color(1.0f, 0.78f, 0.5f, 1f),   // A: warm
            new Color(0.5f, 0.72f, 1.0f, 1f),   // B: cool blue
            new Color(0.55f, 1.0f, 0.45f, 1f),  // C: green
            new Color(1.0f, 0.5f, 0.45f, 1f),   // D: red
            new Color(0.8f, 0.55f, 1.0f, 1f),   // E: violet
            new Color(0.45f, 1.0f, 0.9f, 1f),   // F: sea green
    };
    private static final Color PLAIN = new Color(0.9f, 0.88f, 0.8f, 1f);

    private Tower() {
    }

    /** The height of floor k's floor (0 is A). */
    static float floorOf(int k) {
        return TOP_FLOOR - FLOOR_DROP * k;
    }

    /** The height of floor k's ceiling: the underside of the slab under the floor above. */
    static float ceilingOf(int k) {
        return k == 0 ? TOP_CEILING : floorOf(k - 1) - SLAB;
    }

    /** Within the slab under floor k: floor k is drawn above this height, floor k + 1 below it. */
    static float splitUnder(int k) {
        return floorOf(k) - 0.35f;
    }

    /** The height of the player's feet at which they move between floor k and k + 1 (between the 5th and 6th steps). */
    static float crossUnder(int k) {
        return floorOf(k) - 1.65f;
    }

    /** Where the tower's floors are in the map and in height, for the drawing and the crossing. */
    static Layout layout() {
        float[] split = new float[FLOORS - 1], cross = new float[FLOORS - 1];
        for (int k = 0; k < FLOORS - 1; k++) {
            split[k] = splitUnder(k);
            cross[k] = crossUnder(k);
        }
        int[] x = new int[FLOORS], y = new int[FLOORS], w = new int[FLOORS], d = new int[FLOORS];
        for (int k = 0; k < FLOORS; k++) {
            x[k] = originX(k);
            y[k] = originY(k);
            w[k] = REGION_WIDTH;
            d[k] = HEIGHT;
        }
        return new Layout(x, y, w, d, split, cross);
    }

    /** Where floor k's part of the map starts: 16 floors to a row, rows ROW_PITCH apart. */
    static int originX(int k) {
        return (k % PER_ROW) * OFFSET;
    }

    static int originY(int k) {
        return (k / PER_ROW) * ROW_PITCH;
    }

    /** How many squares out from the middle floor j's hole reaches: 3, 2, 1, 3, 2, 1... from the top (none for the last floor). */
    static int holeReach(int j) {
        if (j >= FLOORS - 1) return 0;
        int run = Math.min(RUN, FLOORS - 1);
        return run - j % run;
    }

    /** Whether floor j has a hole at a local square. */
    static boolean inHole(int j, int lx, int ly) {
        int reach = holeReach(j);
        return reach > 0 && lx >= 10 - reach && lx <= 9 + reach && ly >= 10 - reach && ly <= 9 + reach;
    }

    /** The floor under a square of floor k's room: floor k's own, or, through its hole and any lined up below, a lower one's (at most COLUMN floors down). */
    static float floorUnder(int k, int lx, int ly) {
        int m = k;
        while (m < FLOORS - 1 && m < k + COLUMN && inHole(m, lx, ly)) m++;
        return floorOf(m);
    }

    /** The ceiling over a square of floor k's room: floor k's own, or, through the holes above it, a higher one's (at most COLUMN floors up). */
    static float ceilingOver(int k, int lx, int ly) {
        int m = k;
        while (m > 0 && m > k - COLUMN && inHole(m - 1, lx, ly)) m--;
        return ceilingOf(m);
    }

    /** The local x of step i (1 to STEPS) of the stairwell from floor j down to floor j + 1. */
    static int stairX(int j, int i) {
        return j % 2 == 0 ? 13 + i : 24 - i;
    }

    /** The first of the two rows of the stairwell from floor j down to floor j + 1. */
    static int stairY(int j) {
        return j % 2 == 0 ? 7 : 11;
    }

    /** The tower's name as a level; a saved level with this name is the tower (remade). */
    static final String NAME = "Delver Floors test";

    static Level build() {
        lamps.clear();
        int rows = (FLOORS + PER_ROW - 1) / PER_ROW;
        Level level = new Level(REGION_WIDTH * Math.min(FLOORS, PER_ROW), HEIGHT + (rows - 1) * ROW_PITCH);
        for (int k = 0; k < FLOORS; k++) {
            for (int ly = 0; ly < HEIGHT; ly++) {
                for (int lx = 0; lx < REGION_WIDTH; lx++) {
                    Tile tile = tileFor(k, lx, ly);
                    if (tile != null) level.setTile(lx + originX(k), ly + originY(k), tile);   // a tile left out is solid
                }
            }
        }
        for (int k = 0; k < FLOORS; k++) {
            Color colour = LIGHT[k % LIGHT.length];
            float floor = floorOf(k);
            light(level, k, 4.5f, 4.5f, floor + 1.0f, colour, 7f);
            light(level, k, 4.5f, 11.5f, floor + 1.0f, colour, 6f);
            light(level, k, 12.0f, 12.5f, floor + 1.0f, colour, 5f);
            light(level, k, 10.0f, 10.0f, floor + 1.2f, colour, 6f);   // over the hole
            if (k % 2 == 1) {
                light(level, k, 19.0f, 3.5f, floor + 1.3f, colour, 5f);
                light(level, k, 28.0f, 8.0f, floor + 1.5f, colour, 7f);
                light(level, k, 27.0f, 12.5f, floor + 1.3f, colour, 5f);
            }
        }
        // The stairwells: lit in the colour of the floor above, the same in both floors' halves, so each looks the
        // same from either.
        for (int j = 0; j < FLOORS - 1; j++) {
            Color colour = new Color(LIGHT[j % LIGHT.length]).lerp(PLAIN, 0.4f);
            for (int r = j; r <= j + 1; r++) {
                for (int i : new int[] {2, 6, 9}) {
                    light(level, r, stairX(j, i) + 0.5f, stairY(j) + 1.0f, floorOf(j) - STEP * i + 1.0f, colour, 3.5f);
                }
            }
        }
        thingLights = lightsForThings();
        level.levelName = NAME;
        level.fogColor.set(0f, 0f, 0f, 1f);
        level.fogStart = 8f;
        level.fogEnd = 30f;
        level.viewDistance = 32f;
        return level;
    }

    private static Tile tileFor(int k, int lx, int ly) {
        // The stairwells to the floor above (j = k - 1) and the floor below (j = k).
        for (int j = k - 1; j <= k; j++) {
            if (j < 0 || j >= FLOORS - 1 || (ly != stairY(j) && ly != stairY(j) + 1)) continue;
            int i = j % 2 == 0 ? lx - 13 : 24 - lx;
            if (i < 1 || i > STEPS) continue;
            float floor = floorOf(j) - STEP * i;
            return tile(floor, Math.min(ceilingOf(j), floor + 1.9f));
        }
        boolean west = lx >= 2 && lx <= 13 && ly >= 2 && ly <= 13;
        boolean odd = k % 2 == 1;
        boolean passage = odd && lx >= 14 && lx <= 23 && ly >= 2 && ly <= 4;
        boolean east = odd && lx >= 24 && lx <= 31 && ly >= 2 && ly <= 13;
        if (!west && !passage && !east) return null;
        // In the room, the holes: open down through this floor's hole and up through the ones above, as far as they go.
        Tile tile = west ? tile(floorUnder(k, lx, ly), ceilingOver(k, lx, ly)) : tile(floorOf(k), ceilingOf(k));
        String atlas = ATLAS[k % ATLAS.length];
        if (atlas != null) {
            tile.floorTexAtlas = atlas;
            tile.floorTex = FLOOR_TEX[k % FLOOR_TEX.length];
            tile.wallTexAtlas = atlas;
            tile.wallTex = WALL_TEX[k % WALL_TEX.length];
        }
        return tile;
    }

    private static Tile tile(float floor, float ceiling) {
        Tile tile = new Tile();
        tile.floorHeight = floor;
        tile.ceilHeight = ceiling;
        return tile;
    }

    /** A light at a local place in floor k's half, at a height in the map's heights (an entity stands 0.5 above them). */
    private static void light(Level level, int k, float lx, float ly, float height, Color colour, float range) {
        level.entities.add(new Light(lx + originX(k), ly + originY(k), height + 0.5f, new Color(colour), range, false, true));
        lamps.add(new Lamp(k, lx, ly, height + 0.5f, colour, range));
    }

    /** A light of the tower, in a floor's part of the map, at a local place. */
    private static final class Lamp {
        final int k;
        final float lx, ly, z, range;
        final Color colour;

        Lamp(int k, float lx, float ly, float z, Color colour, float range) {
            this.k = k;
            this.lx = lx;
            this.ly = ly;
            this.z = z;
            this.colour = new Color(colour);
            this.range = range;
        }

        /** The same light at the same local place (in whichever part). */
        boolean same(Lamp other) {
            return lx == other.lx && ly == other.ly && z == other.z && range == other.range && colour.equals(other.colour);
        }

        /** Whether it lights any of the box (local places and heights). */
        boolean reaches(float x0, float x1, float y0, float y1, float z0, float z1) {
            float dx = Math.max(0f, Math.max(x0 - lx, lx - x1)), dy = Math.max(0f, Math.max(y0 - ly, ly - y1)), dz = Math.max(0f, Math.max(z0 - z, z - z1));
            return dx * dx + dy * dy + dz * dz < range * range;
        }
    }

    private static final java.util.List<Lamp> lamps = new java.util.ArrayList<Lamp>();
    /** Lights for things that move only (thingLights()); made by build(). */
    private static java.util.List<Light> thingLights = new java.util.ArrayList<Light>();

    /**
     * Whether a light reaches where the player crosses between floor j and j + 1: the hole (and half a square round
     * it), or the middle steps of the stairwell, from just below the crossing height to a little above the eye.
     */
    private static boolean reachesCrossing(Lamp lamp, int j) {
        float low = crossUnder(j) - 0.2f, high = crossUnder(j) + 1.1f;
        int r = holeReach(j);
        if (r > 0 && lamp.reaches(9.5f - r, 10.5f + r, 9.5f - r, 10.5f + r, low, high)) return true;
        int y = stairY(j);
        return lamp.reaches(17f, 21f, y, y + 2f, low, high);
    }

    /**
     * Where the player crosses between two floors, the light must be the same in both floors' parts of the map, or
     * whatever they hold changes colour as they cross. The stairwells have the same lights in both parts, and the
     * rooms' lights don't reach the middle steps. A hole can't be done the same way: the crossing is in the room
     * below, under the room above, in both floors' light, and the game's light passes through floors (its shadows
     * are only of walls), so a floor's lights copied into its neighbour's part would light that floor too.
     *
     * So the walls, floors and ceilings keep each floor's own lights, and things that move (the held item, and
     * anything else the game lights where it stands) are also given, in each part, every light of the neighbouring
     * parts that reaches a crossing, as often as needed until the parts at each crossing hold the same lights.
     * These go only into the game's index of lights, not into the level, once the pieces of the map are built (the
     * game works out the light of the walls, floors and ceilings only then): see addThingLights.
     */
    private static java.util.List<Light> lightsForThings() {
        java.util.List<java.util.List<Lamp>> parts = new java.util.ArrayList<java.util.List<Lamp>>();
        for (int k = 0; k < FLOORS; k++) parts.add(new java.util.ArrayList<Lamp>());
        for (Lamp lamp : lamps) parts.get(lamp.k).add(lamp);
        java.util.List<Light> extra = new java.util.ArrayList<Light>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int j = 0; j < FLOORS - 1; j++) {
                for (int side = 0; side < 2; side++) {
                    int from = side == 0 ? j : j + 1, to = side == 0 ? j + 1 : j;
                    java.util.List<Lamp> source = new java.util.ArrayList<Lamp>(parts.get(from));
                    for (Lamp lamp : source) {
                        // (One in a place that is rock in the other part, as the passage's is in a floor with no
                        // passage, is walled off from the crossing in its own part too.)
                        if (!reachesCrossing(lamp, j) || tileFor(to, (int) lamp.lx, (int) lamp.ly) == null) continue;
                        boolean there = false;
                        for (Lamp other : parts.get(to)) {
                            if (other.same(lamp)) {
                                there = true;
                                break;
                            }
                        }
                        if (there) continue;
                        parts.get(to).add(lamp);
                        extra.add(new Light(lamp.lx + originX(to), lamp.ly + originY(to), lamp.z, new Color(lamp.colour), lamp.range, false, true));
                        changed = true;
                    }
                }
            }
        }
        return extra;
    }

    /**
     * For a level loaded from a save: whether it is this tower. If so its lights for things that move, which are
     * not saved with it, are worked out again (by building the tower once more, only for its list of lights).
     */
    static boolean remade(Level level, Layout layout) {
        if (level == null || layout == null || !NAME.equals(level.levelName) || layout.floors != FLOORS) return false;
        build();
        return true;
    }

    /** Called once the game has built the tower's pieces: the lights for things that move, into the game's index of lights. */
    static int addThingLights(Level level) {
        for (Light light : thingLights) level.lightSpatialHash.AddLight(light);
        return thingLights.size();
    }
}
