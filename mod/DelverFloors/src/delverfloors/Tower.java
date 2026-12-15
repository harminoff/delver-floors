package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

/**
 * The test level: floors one above the other (three unless DELVERFLOORS_FLOORS says otherwise), laid side by side
 * in one ordinary map.
 *
 * Floor A is the first 51 squares of the map (x 0 to 50), floor B the next 51, floor C the next, and so on. Each
 * floor uses the same local places, so a spot on floor B is the spot on floor A moved 51 squares east. Each floor
 * is 3 squares below the one above it, with a slab half a square thick between them.
 *
 *   every floor:    a room (local x 2..13, y 2..13)
 *   B, D, ...:      also a passage (x 14..23, y 2..4) and a room to the east (x 24..31, y 2..13)
 *   the holes:      every floor but the last has a square hole round the room's middle (x 9.5 to 10.5 at its
 *                   centre): the last floor but one a 2 by 2 hole, each floor above it a hole 2 squares wider, so
 *                   looking down from a floor shows a ring of each floor below, and the middle falls through them all
 *   the stairwells: ten steps of 0.3 from each floor down to the next, built the same in both floors' halves; from
 *                   A, B, ... alternately: A's room east down to B's east room (y 7..8), B's east room west down to
 *                   C's room (y 11..12), C's room east down to D's east room (y 7..8), ...
 *
 * What is drawn of floor k is only what is between the middles of its slabs (FloorsProgram): above splitUnder(k)
 * and below splitUnder(k - 1). Where the player is moved between floors is a different height, crossUnder(k),
 * halfway down the stairwell, where both floors' halves look the same.
 */
final class Tower {
    /**
     * Each floor's half is 51 squares wide (three of the game's 17-square pieces), though only the first 32 are used:
     * the light of one floor's rooms must not reach another floor's half, and the game's lights shine through walls
     * further than their shadows stop (at 34 squares, floor C's room lights tinted floor B's east room green).
     */
    static final int REGION_WIDTH = 51, HEIGHT = 17, OFFSET = REGION_WIDTH;
    /** How many floors: DELVERFLOORS_FLOORS, 3 when not set (1 to 4: the top floor's hole must fit in its room). */
    static final int FLOORS = Math.max(1, Math.min(4, Main.number(System.getenv("DELVERFLOORS_FLOORS"), 3)));
    static final float TOP_FLOOR = -0.5f, TOP_CEILING = 1.0f, FLOOR_DROP = 3.0f, SLAB = 0.5f;
    static final float STEP = 0.3f;
    static final int STEPS = 10;

    /** How each floor looks: its textures (null: the game's own) and its light. */
    private static final String[] ATLAS = {null, "cold", "sewer"};
    private static final byte[] FLOOR_TEX = {0, 12, 2}, WALL_TEX = {0, 2, 0};
    private static final Color[] LIGHT = {
            new Color(1.0f, 0.78f, 0.5f, 1f),   // A: warm
            new Color(0.5f, 0.72f, 1.0f, 1f),   // B: cool blue
            new Color(0.55f, 1.0f, 0.45f, 1f),  // C: green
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

    /** The lowest height drawn of floor k. */
    static float bandLow(int k) {
        return k >= FLOORS - 1 ? -1e9f : splitUnder(k);
    }

    /** The highest height drawn of floor k. */
    static float bandHigh(int k) {
        return k <= 0 ? 1e9f : splitUnder(k - 1);
    }

    /** Which floor's half of the map a place (in the map's own x) is in. */
    static int regionOf(float x) {
        int r = (int) Math.floor(x / OFFSET);
        return r < 0 ? 0 : r >= FLOORS ? FLOORS - 1 : r;
    }

    static char letter(int k) {
        return (char) ('A' + k);
    }

    /** Whether floor j has a hole at a local square: 2 squares wide for the last floor but one, 2 wider each floor up. */
    static boolean inHole(int j, int lx, int ly) {
        int reach = FLOORS - 1 - j;   // squares out from the middle (none for the last floor)
        return reach > 0 && lx >= 10 - reach && lx <= 9 + reach && ly >= 10 - reach && ly <= 9 + reach;
    }

    /** The floor under a square of floor k's room: floor k's own, or, through its hole and any lined up below, a lower one's. */
    static float floorUnder(int k, int lx, int ly) {
        int m = k;
        while (m < FLOORS - 1 && inHole(m, lx, ly)) m++;
        return floorOf(m);
    }

    /** The ceiling over a square of floor k's room: floor k's own, or, through the holes above it, a higher one's. */
    static float ceilingOver(int k, int lx, int ly) {
        int m = k;
        while (m > 0 && inHole(m - 1, lx, ly)) m--;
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

    static Level build() {
        Level level = new Level(REGION_WIDTH * FLOORS, HEIGHT);
        for (int k = 0; k < FLOORS; k++) {
            for (int ly = 0; ly < HEIGHT; ly++) {
                for (int lx = 0; lx < REGION_WIDTH; lx++) {
                    Tile tile = tileFor(k, lx, ly);
                    if (tile != null) level.setTile(lx + k * OFFSET, ly, tile);   // a tile left out is solid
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
        level.levelName = "Delver Floors test";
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
        level.entities.add(new Light(lx + k * OFFSET, ly, height + 0.5f, new Color(colour), range, false, true));
    }

    /** The floor's height at a local place in floor k's half, as built. */
    static float floorAt(Level level, int k, float lx, float ly) {
        Tile tile = level.getTileOrNull((int) (lx + k * OFFSET), (int) ly);
        return tile == null ? floorOf(k) : tile.floorHeight;
    }
}
