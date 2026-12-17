package delverfloors;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.GenTheme;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.dungeoneer.tiles.TileMaterials;

import java.lang.reflect.Method;
import java.util.Random;

/**
 * Finishing one floor of a stack (the pit's or the dungeon's) in a level the size of the whole stack: the one place
 * where the floor's made tiles and things become a level the game can set going. The game's own steps are called
 * where one does the job (surprises, prefabs, decoration, the editor's markers); the rest is the mod's own rule.
 */
final class Finishing {
    private Finishing() {
    }

    /** An empty level of a size, ready for floors to be pasted in. */
    static Level blank(int w, int h) {
        Level level = new Level();
        level.width = w;
        level.height = h;
        level.tiles = new Tile[w * h];
        level.tileMaterials = new TileMaterials[w * h];
        level.entities = new Array<Entity>();
        level.non_collidable_entities = new Array<Entity>();
        level.static_entities = new Array<Entity>();
        level.editorMarkers = new Array<EditorMarker>();
        level.isLoaded = true;
        return level;
    }

    /** Makes w an empty level the size of the stack, keeping its theme and settings, with made pasted at (x, y). */
    static void paste(Level w, Level made, int bigW, int bigH, int x, int y, GenTheme theme) {
        w.width = bigW;
        w.height = bigH;
        w.tiles = new Tile[bigW * bigH];
        w.tileMaterials = new TileMaterials[bigW * bigH];
        w.entities = new Array<Entity>();
        w.non_collidable_entities = new Array<Entity>();
        w.static_entities = new Array<Entity>();
        w.editorMarkers = new Array<EditorMarker>();
        w.generated = true;
        w.isLoaded = true;
        w.genTheme = theme;
        w.paste(made, x, y);
    }

    /**
     * The things the pieces brought, kept or not and put where the game looks for them. A thing marked as only
     * sometimes there is kept when the floor's own dice say so; a thing that never moves is kept with the level's
     * still things, so the game need not look at it each frame; one that moves but that nothing bumps into is kept
     * with the things not looked at for bumping; everything else moves with the level's things.
     */
    static void keepThings(Level w, Random dice) {
        Array<Entity> brought = new Array<Entity>(w.entities);
        w.entities.clear();
        for (Entity e : brought) {
            if (e == null || !e.checkDetailLevel()) continue;
            if (dice.nextFloat() >= e.spawnChance) continue;
            // Still things apart; of those that move, the ones nothing bumps into in a list of their own (not
            // looked at for bumping each frame), as the game files a level's things; buttons with the rest.
            if (!e.isDynamic) w.static_entities.add(e);
            else if (!e.isSolid && !(e instanceof com.interrupt.dungeoneer.entities.triggers.ButtonDecal)) w.non_collidable_entities.add(e);
            else w.entities.add(e);
        }
    }

    /** What the markers left to do: places to keep clear of traps, the stair places, and the squares a trap may have. */
    static final class Steps {
        final Array<Vector2> keepClear = new Array<Vector2>(), stairs = new Array<Vector2>();
        Boolean[] trapAllowed;
    }

    /**
     * The game's own finishing steps on the floor's level: its surprises, prefabs and decoration, then the things its
     * editor's markers stand for. The markers also say which places to keep clear (ways out, starts and the like),
     * where the stairs could go, and which squares must never have a trap (under loot and keys, for one).
     */
    static Steps gameSteps(Level w) throws Exception {
        return gameSteps(w, null);
    }

    /** The same, with something to do once the level's own prefabs are made and before the game decorates round them. */
    static Steps gameSteps(Level w, Runnable afterPrefabs) throws Exception {
        Method surprises = Level.class.getDeclaredMethod("loadSurprises", GenTheme.class);
        surprises.setAccessible(true);
        surprises.invoke(w, w.genTheme);
        w.initPrefabs(Level.Source.LEVEL_START);
        if (afterPrefabs != null) afterPrefabs.run();
        w.decorateLevel();
        Steps steps = new Steps();
        steps.trapAllowed = new Boolean[w.width * w.height];
        java.util.Arrays.fill(steps.trapAllowed, Boolean.TRUE);
        Method markers = Level.class.getDeclaredMethod("addEntitiesFromMarkers", Array.class, Array.class, Boolean[].class, Array.class,
                GenTheme.class, int.class, int.class);
        markers.setAccessible(true);
        markers.invoke(w, w.editorMarkers, steps.keepClear, steps.trapAllowed, steps.stairs, w.genTheme, 0, 0);
        steps.keepClear.addAll(steps.stairs);
        return steps;
    }

    /**
     * A stair place the level does not use for its way down holds something worth finding instead, as the game does
     * when it loads a generated level: by the floor's dice, a piece of armour, a weapon, a wand, a potion or a bow,
     * of about the player's level. Returns how many.
     */
    static int stairItems(Level w, Array<Vector2> stairs, Vector2 wayDown, Random dice) {
        int made = 0;
        for (Vector2 v : stairs) {
            if (wayDown != null && v.dst(wayDown) < 1.5f) continue;
            com.interrupt.managers.ItemManager items = Game.GetItemManager();
            int level = (Game.instance != null && Game.instance.player != null ? Game.instance.player.level : 1) + dice.nextInt(2);
            com.interrupt.dungeoneer.entities.Item item;
            switch (dice.nextInt(5)) {
                case 0: item = items.GetRandomWeapon(level); break;
                case 1: item = items.GetRandomPotion(); break;
                case 2: item = items.GetRandomArmor(level); break;
                case 3: item = items.GetRandomRangedWeapon(level); break;
                default: item = items.GetRandomWand(); break;
            }
            if (item == null) continue;
            Tile t = w.getTileOrNull((int) v.x, (int) v.y);
            item.x = v.x + 0.5f;
            item.y = v.y + 0.5f;
            item.z = (t != null ? t.getFloorHeight(item.x, item.y) : 0f) + 0.5f;
            w.entities.add(item);
            made++;
        }
        return made;
    }

    /** Which squares may not have a trap (besides closed ones and those near a place to keep clear). */
    interface Skip {
        boolean skip(int x, int y);
    }

    /**
     * Traps, as often as the game makes them: any square of the area the markers allow a trap on, open, flat and fit
     * to put a thing on, and not skipped, takes one at a chance of 1.2 in a hundred, unless a place to keep clear lies
     * within 6 squares each way, or a thing is already there. Returns how many were put in.
     */
    static int traps(Level w, int x0, int y0, int width, int depth, Steps steps, Skip skip, Random dice) {
        if (w.traps == null || w.traps.length == 0) return 0;
        int made = 0;
        for (int y = y0; y < y0 + depth; y++) {
            for (int x = x0; x < x0 + width; x++) {
                int i = x + y * w.width;
                if (i < 0 || i >= steps.trapAllowed.length || !Boolean.TRUE.equals(steps.trapAllowed[i])) continue;
                if (skip != null && skip.skip(x, y)) continue;
                Tile t = w.getTileOrNull(x, y);
                if (t == null || t.blockMotion || !t.CanSpawnHere() || !t.isFlat()) continue;
                if (dice.nextFloat() > 0.012f) continue;
                boolean near = false;
                for (Vector2 v : steps.keepClear) if (Math.abs(x - v.x) < 6f && Math.abs(y - v.y) < 6f) near = true;
                if (near) continue;
                Prefab trap = new Prefab("Traps", w.traps[dice.nextInt(w.traps.length)]);
                trap.x = x + 0.5f;
                trap.y = y + 0.5f;
                trap.z = t.getFloorHeight(trap.x, trap.y) + 0.5f;
                trap.collision.set(0.49f, 0.49f, 0.5f);
                if (w.checkEntityCollision(trap.x, trap.y, trap.z, trap.collision, null) != null) continue;
                w.entities.add(trap);
                made++;
            }
        }
        return made;
    }

    /**
     * Makes the game's copying of things quick again. It keeps a list of what it has copied, which grows to hold a whole
     * level when one is saved and never shrinks, and is wiped from end to end for each thing copied after: a pit made
     * after another was saved took 11 s, not 2. So it is given a new, small one before a level is made.
     */
    static void quickCopies() {
        try {
            java.lang.reflect.Field of = com.interrupt.dungeoneer.serializers.v2.LevelSerializer.class.getDeclaredField("kryo");
            of.setAccessible(true);
            synchronized (com.interrupt.dungeoneer.serializers.KryoSerializer.class) {   // the game copies and saves under this lock
                ((com.esotericsoftware.kryo.Kryo) of.get(null)).setReferenceResolver(new com.esotericsoftware.kryo.util.MapReferenceResolver());
            }
        } catch (Throwable problem) {
            Main.log("copies may be slow: " + problem);
        }
    }
}
