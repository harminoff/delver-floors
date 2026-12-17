package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.EntityManager;

/**
 * The test's own water, lava, torches and drips, put into the tower when DELVERFLOORS_WATER is set (they would change
 * the pictures of the other proofs, so they are left out otherwise). They are the game's own: its water and lava
 * tiles (the floor textures t1:3, t1:24 and sewer:6, which the game's tile data makes water and lava) and its
 * prefabs (Lights/Torch, Particles/Water Drip, Sewer Drip and Lava Motes), made at run time the way the game makes
 * them (EntityManager), each named by its id.
 *
 * Places are local to a floor and fit the three-floor tower (see Tower and ThingsTest): the room at x 2..13, y 2..13;
 * A's hole 4 by 4 round 10, 10 (x 8..11), B's 2 by 2 (x 9..10); B's east room at x 24..31, at the foot of the A-B
 * stairwell (y 7..8). Nothing is put where the proofs walk, fall or stand (the stairwells, the holes, x 10 y 10).
 *
 *   B: a pool of water (x 5..7, y 9..10) fed by a square of water half a square higher (x 4), so there are
 *      waterfalls, and lava (x 12..13, y 9..10), both seen from A down A's hole and from C up B's; a torch on the
 *      room's west wall and a drip over the pool; lava motes over the lava; a torch and a drip in the east room, seen
 *      from the top of the stairwell on A.
 *   C: water (x 7..9, y 8..11) and lava (x 11..12, y 8..11) either side of the spot under the holes, seen from A
 *      through both holes and from B down B's; a torch by the hole and a drip.
 */
final class WaterTest {
    static final boolean WANTED = System.getenv("DELVERFLOORS_WATER") != null;

    private WaterTest() {
    }

    /** Puts the test's water and particles in, if asked for. Called once the tower is the level, before it is first drawn. */
    static void populate(Level level) {
        if (!WANTED || Goal.now() != null) return;
        Layout layout = Layout.now;
        if (layout == null || layout.floors < 3) {
            Main.log("no test water: it needs three floors or more");
            return;
        }
        int b = 1, c = 2;
        float bFloor = Tower.floorOf(b), cFloor = Tower.floorOf(c), bCeiling = Tower.ceilingOf(b), cCeiling = Tower.ceilingOf(c);
        int squares = 0;
        squares += tiles(level, b, 5, 7, 9, 10, "t1", 3, 0f);
        squares += tiles(level, b, 4, 4, 9, 10, "t1", 3, 0.5f);
        squares += tiles(level, b, 12, 13, 9, 10, "t1", 24, 0f);
        squares += tiles(level, c, 7, 9, 8, 11, "sewer", 6, 0f);
        squares += tiles(level, c, 11, 12, 8, 11, "t1", 24, 0f);
        int things = 0;
        things += put(level, "Lights", "Torch", "b-torch", b, 2.2f, 9.5f, bFloor + 1.3f);
        things += put(level, "Particles", "Water Drip", "b-drip", b, 6.0f, 9.5f, bCeiling + 0.45f);
        things += put(level, "Particles", "Lava Motes", "b-motes", b, 12.5f, 9.5f, bFloor + 1.0f);
        things += put(level, "Lights", "Torch", "b-east-torch", b, 26.0f, 9.0f, bFloor + 1.3f);
        things += put(level, "Particles", "Water Drip", "b-east-drip", b, 25.5f, 6.0f, bCeiling + 0.45f);
        things += put(level, "Lights", "Torch", "c-torch", c, 10.5f, 7.2f, cFloor + 1.3f);
        things += put(level, "Particles", "Sewer Drip", "c-drip", c, 8.0f, 7.5f, cCeiling + 0.45f);
        Main.log("test water put in: " + squares + " squares of water and lava, " + things + " torches and emitters");
    }

    /** Makes a floor's local squares x0..x1 by y0..y1 water or lava (a floor texture), raised by rise. */
    private static int tiles(Level level, int floor, int x0, int x1, int y0, int y1, String atlas, int texture, float rise) {
        Layout layout = Layout.now;
        int made = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                Tile tile = level.getTileOrNull(layout.originX[floor] + x, layout.originY[floor] + y);
                if (tile == null || tile.IsSolid()) continue;
                tile.floorTexAtlas = atlas;
                tile.floorTex = (byte) texture;
                tile.floorHeight += rise;
                tile.init(Level.Source.LEVEL_LOAD);   // the tile's kind (water, lava) is read from its floor texture
                made++;
            }
        }
        return made;
    }

    /** One of the game's prefabs at a local place on a floor, at a height (the thing's z), set going as the game sets a level's things going. */
    private static int put(Level level, String category, String name, String id, int floor, float lx, float ly, float z) {
        Entity e = EntityManager.instance == null ? null : EntityManager.instance.getEntity(category, name);
        if (e == null) {
            Main.log("no " + category + "/" + name + " for " + id);
            return 0;
        }
        Layout layout = Layout.now;
        e.id = id;
        e.x = layout.originX[floor] + lx;
        e.y = layout.originY[floor] + ly;
        e.z = z;
        e.spawnChance = 1f;
        level.addEntity(e);   // sets it going as at a level's start: a torch puts its emitter and its sound in the level
        return 1;
    }
}
