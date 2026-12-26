package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The doors at the land's cave mouths. A mouth's hall used to end in a black hole in the rock that was a wall to look at,
 * and walking into it went in. Now a frame of our own stands across the back of the hall (tools/town/buildings.py, mouths),
 * by what lies behind: a cellar's timbers, a shaft's braced head, a maze's rough stones, the dressed stone of the deep
 * halls. In it hangs one of the game's own doors, opened with the game's Use as any other is, and behind it steps go down
 * into the dark, where the warp is (OverworldLand.warp). A torch burns beside it, as at the mouth, once the way is open.
 *
 * The door and its frame are put in with the land, behind the fallen rock where a mouth is shut, and stay when the rock goes.
 */
final class OverworldDoors {
    static final String DOOR = "dfo-door-", TORCH = "dfo-mouth-torch-";
    /** Where our own shapes are. */
    private static final String SHAPES = "meshes/dfo/";
    /** How far the floor behind the door goes down, from the hall's: the steps' shape is made for it. */
    static final float DROP = 0.51f;
    /** By kind: the frame's shape, the door's (the game's own, or one of ours the game hangs: its stone ones look like the wall), its picture. */
    private static final String[][] LOOKS = {
        {"game", "mouth_cellar", "meshes/door_0.obj", "door.png"},
        {Settings.MAZE, "mouth_maze", "meshes/door_1.obj", "door.png"},
        {Settings.PIT, "mouth_mine", SHAPES + "leaf_mine.obj", "dfo_town.png"},
        {Settings.DUNGEON, "mouth_halls", SHAPES + "leaf_halls.obj", "dfo_town.png"},
    };

    private OverworldDoors() {
    }

    /** The hall's floor, which the door stands on. */
    static float floor(Overworld.Entrance e) {
        return e.ground - 0.22f;
    }

    /** With the land: the frame, the door shut in it and the steps behind it. */
    static void put(OverworldLand l, Overworld.Entrance e) {
        String[] look = LOOKS[0];
        for (String[] k : LOOKS) if (k[0].equals(e.kind)) look = k;
        float x = e.x + 0.5f, y = e.y + 1f, z = floor(e) + 0.5f;
        l.level.static_entities.add(shape(look[1] + ".obj", x, y, z, 0f, false));
        l.level.static_entities.add(shape("mouth_steps.obj", x, y - 0.5f, z, 0f, false));
        l.level.static_entities.add(shape("mouth_steps_day.obj", x, y - 0.5f, z, 0f, true));
        l.level.entities.add(door(DOOR + e.key, look[2], look[3], x, y - 0.06f, z));
        l.props += 4;
    }

    /** A door shut across the end of a way north, opening inwards by the game's Use: it neither sticks nor breaks. z is its floor and a half. */
    private static Door door(String id, String shape, String picture, float x, float y, float z) {
        Door d = new Door();
        d.id = id;
        d.doorMesh = shape;
        d.doorTexture = picture;
        d.doorDirection = Door.DoorDirection.WEST;
        d.doorInvertOpen = true;
        d.collision.set(0.5f, 0.1f, 1f);
        d.stuckChance = 0f;
        d.getsStuckOpen = false;
        d.breakable = false;
        d.x = x;
        d.y = y;
        d.z = z;
        return d;
    }

    /** The castle's gate: a door in the front of the doorway at the back of its arch, a square deep from y, with the dark behind it. */
    static void gate(Level level, String id, float x, float y, float ground) {
        Model dark = shape("mouth_steps_day.obj", x, y - 0.35f, ground + 0.5f, 0f, true);
        dark.updateDrawable();
        dark.init(level, Level.Source.SPAWNED);
        level.SpawnStaticEntity(dark);   // one that stands still is drawn with its piece of the map, and only from this list
        level.SpawnEntity(door(id, SHAPES + "leaf_halls.obj", "dfo_town.png", x, y - 0.06f, ground + 0.5f));
    }

    /** One of our own shapes, standing by itself; turned, in degrees, the way the game turns things. */
    static Model shape(String file, float x, float y, float z, float turn, boolean painted) {
        Model m = new Model(SHAPES + file, painted ? "dfo_town_night.png" : "dfo_town.png");
        m.x = x;
        m.y = y;
        m.z = z;
        m.rotation.z = turn;
        m.isSolid = false;
        m.isDynamic = false;
        m.receiveDecals = false;
        m.fullbrite = painted;
        return m;
    }

    /** Whether a thing is a shape of ours, not the land's rock (which an opening takes away). */
    static boolean ours(Entity e) {
        return e instanceof Model && ((Model) e).meshFile != null && ((Model) e).meshFile.startsWith(SHAPES);
    }

    /** A rock that fills a sealed mouth. */
    static boolean rock(Overworld.Entrance e, Entity x) {
        return x instanceof Model && !ours(x) && OverworldLand.inSeal(e, x.x, x.y);
    }

    /** The torches of an open mouth: one on the rock at each side of it, and one in the hall by the door. */
    static List<Entity> torches(Overworld.Entrance e) {
        Color warm = new Color(1f, 0.62f, 0.3f, 1f);
        List<Entity> out = new ArrayList<Entity>();
        out.add(Pit.torch(e.x - 1.5f, e.y + 3.06f, e.ground + 1.25f, warm));
        out.add(Pit.torch(e.x + 2.5f, e.y + 3.06f, e.ground + 1.25f, warm));
        out.add(Pit.torch(e.x + 1.73f, e.y + 1.09f, floor(e) + 0.95f, warm));
        for (Entity t : out) t.id = TORCH + e.key;
        return out;
    }

    /** /mouthdoors outdoors: each mouth's door, and the castle's once it has risen, how it stands, and whether its frame, its steps and the warp behind it are there. */
    static String info(Level level) {
        StringBuilder out = new StringBuilder("[");
        int n = 0;
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (!(e instanceof Door) || e.id == null || !e.id.startsWith(DOOR) && !e.id.equals(OverworldCastle.LEAF)) continue;
            int shapes = 0;
            for (Array<Entity> l2 : Dungeon.lists(level)) for (int j = 0; j < l2.size; j++) if (ours(l2.get(j)) && Math.abs(l2.get(j).x - e.x) < 0.1f && Math.abs(l2.get(j).y - e.y) < 0.7f) shapes++;
            boolean warp = false;
            for (com.interrupt.dungeoneer.entities.triggers.TriggeredWarp w : Overworld.warps(level)) warp |= Math.abs(w.x - e.x) < 0.1f && w.y < e.y && w.y > e.y - 2f;
            Tile t = level.getTileOrNull((int) Math.floor(e.x), (int) Math.floor(e.y + 0.5f));
            out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"key\":%s,\"at\":[%.2f,%.2f,%.2f],\"state\":\"%s\",\"solid\":%b,\"shapes\":%d,\"warp\":%b,\"offFloor\":%.3f}", DevServer.quote(e.id.startsWith(DOOR) ? e.id.substring(DOOR.length()) : e.id), e.x, e.y, e.z - 0.5f,
                    ((Door) e).doorState, e.isSolid, shapes, warp, t == null ? 99f : e.z - 0.5f - t.getFloorHeight(e.x, e.y + 0.5f)));
        }
        return out.append(']').toString();
    }
}
