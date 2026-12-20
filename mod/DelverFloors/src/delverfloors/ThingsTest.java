package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.items.Food;
import com.interrupt.dungeoneer.entities.items.Potion;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.ItemManager;
import com.interrupt.managers.MonsterManager;

/**
 * The test's own monsters and items, put into the tower when DELVERFLOORS_THINGS is set (they would change the
 * pictures of tools\test-floors.ps1, so they are left out otherwise). They are the game's own monsters and items,
 * made the way the game makes them (MonsterManager, ItemManager), each named by its id for the dev server.
 *
 * Places are local to a floor (Layout), and fit the three-floor tower: the room at x 2..13, y 2..13; the hole
 * round 10, 10 (A's 4 by 4, B's 2 by 2); the A-B stairwell at y 7..8 going east into B's east room (x 24..31).
 */
final class ThingsTest {
    static final boolean WANTED = System.getenv("DELVERFLOORS_THINGS") != null;
    /** The monster the test uses: an undead skeleton, which walks and chases. */
    static final String THEME = "UNDEAD", MONSTER = "SKELETON";

    private ThingsTest() {
    }

    /** Puts the test's things in, if asked for. Called once the tower is the level. */
    static void populate(Level level) {
        if (!WANTED || Goal.now() != null) return;   // the test's places are the tower's
        if (Weave.ON) {
            populateWeave(level);
            return;
        }
        if (Layers.ON) {
            populateLayers(level);
            return;
        }
        Layout layout = Layout.now;
        if (layout == null || layout.floors < 2) {
            Main.log("no test things: they need two floors or more");
            return;
        }
        int a = 0, b = 1, c = Math.min(2, layout.floors - 1);
        // On B round the hole, seen from A through A's hole.
        monster(level, "b-hole-monster", b, 8.5f, 10.0f);
        item(level, "b-hole-item", b, 11.5f, 9.5f, false);
        // On B at the foot of the A-B stairwell, seen from its top.
        monster(level, "b-stairs-monster", b, 26.5f, 8.5f);
        item(level, "b-stairs-item", b, 25.3f, 7.4f, true);
        // On A at the top of the stairwell, seen from below.
        monster(level, "a-stairs-monster", a, 12.4f, 7.3f);
        item(level, "a-stairs-item", a, 13.4f, 8.6f, false);
        if (c != b) {
            // On C, seen from A through both holes.
            item(level, "c-hole-item", c, 9.6f, 10.4f, true);
            monster(level, "c-room-monster", c, 4.5f, 11.5f);
        }
        // Parked in A's room's corner until a test moves it: the chaser and things to drop through the hole.
        monster(level, "chaser", a, 3.0f, 3.0f);
        item(level, "faller", a, 3.0f, 12.8f, false);
        monster(level, "falling-monster", a, 5.0f, 12.8f);
        // They start held still, so they are where they were put when the proofs begin; the test lets them go.
        Things.frozen = true;
        Main.log("test things put in, held still: " + Things.all(level).size());
    }

    /**
     * The weave test's things (tools\test-weave-things.ps1): monsters m1 to m4 and items i1 and i2, parked along the top
     * storey's R1 (its floor, B) and held still. Each proof puts the ones it needs where it wants them.
     */
    private static void populateWeave(Level level) {
        int b = Weave.floorOf(0);
        for (int i = 1; i <= 4; i++) monster(level, "m" + i, b, 2.5f + 1.5f * i, 2.6f);
        item(level, "i1", b, 4f, 7.4f, true);
        item(level, "i2", b, 5.5f, 7.4f, false);
        Things.frozen = true;
        Main.log("weave test things put in, held still: " + Things.all(level).size());
    }

    /**
     * The layers test's things (tools\test-layers-things.ps1): monsters m1 to m4 and items i1 and i2, parked along the
     * top layer's gallery, its south side, and held still. Each proof puts the ones it needs where it wants them.
     */
    private static void populateLayers(Level level) {
        for (int i = 1; i <= 4; i++) monster(level, "m" + i, 0, 20.5f + 1.5f * i, 23f);
        item(level, "i1", 0, 28f, 22.6f, true);
        item(level, "i2", 0, 29.5f, 22.6f, false);
        Things.frozen = true;
        Main.log("layers test things put in, held still: " + Things.all(level).size());
    }

    private static Monster monster(Level level, String id, int floor, float lx, float ly) {
        MonsterManager monsters = Game.GetMonsterManager();
        Monster m = monsters.GetMonster(THEME, MONSTER);
        if (m == null) m = monsters.GetRandomMonster("DUNGEON");
        if (m == null) {
            Main.log("no monster for " + id);
            return null;
        }
        put(level, m, id, floor, lx, ly);
        m.Init(level, Math.max(1, Game.instance.player.level));
        level.entities.add(m);
        return m;
    }

    private static Item item(Level level, String id, int floor, float lx, float ly, boolean potion) {
        ItemManager items = Game.GetItemManager();
        Item it = null;
        if (potion && items.potions != null && items.potions.size > 0) it = ItemManager.Copy(Potion.class, items.potions.get(0));
        if (it == null && items.food != null && items.food.size > 0) it = ItemManager.Copy(Food.class, items.food.get(0));
        if (it == null) {
            Main.log("no item for " + id);
            return null;
        }
        put(level, it, id, floor, lx, ly);
        it.spawnChance = 1f;
        level.SpawnEntity(it);
        return it;
    }

    /** Stands a thing at a local place on a floor, on the floor there (or at that height, when feet is given). */
    static void put(Level level, Entity e, String id, int floor, float lx, float ly) {
        Layout layout = Layout.now;
        e.id = id;
        e.x = layout.originX[floor] + lx;
        e.y = layout.originY[floor] + ly;
        Tile tile = level.getTileOrNull((int) e.x, (int) e.y);
        e.z = (tile == null ? 0f : tile.getFloorHeight(e.x, e.y)) + 0.5f;
        e.xa = 0f;
        e.ya = 0f;
        e.za = 0f;
    }
}
