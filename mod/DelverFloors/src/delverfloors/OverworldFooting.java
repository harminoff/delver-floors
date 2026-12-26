package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Npc;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.Locale;

/**
 * That whoever stands outdoors stands on the ground. The game's people (its Npc) never fall and are never pushed up out of
 * the ground: they stay at the height they were put at. The hermit was put at the height of the middle of his camp, which
 * lay on a mountainside, and stood in it to his chin. So a person is put on the highest ground under their body (stand), and
 * once each time an outdoor level is come to, anyone found below it is lifted out (lift).
 */
final class OverworldFooting {
    /** Half the breadth of someone standing, as far as the ground under them shows. */
    private static final float HALF = 0.2f;
    /** Deeper than this in the ground is seen. */
    private static final float SUNK = 0.03f;

    private OverworldFooting() {
    }

    /** The highest ground under somebody standing at a place. */
    static float ground(Level level, float x, float y) {
        float top = -Float.MAX_VALUE;
        for (int k = 0; k < 5; k++) {
            float px = x + (k == 0 ? 0f : k < 3 ? HALF : -HALF), py = y + (k == 0 ? 0f : k % 2 == 0 ? HALF : -HALF);
            Tile t = level.getTileOrNull((int) Math.floor(px), (int) Math.floor(py));
            if (t == null || t.renderSolid || t.blockMotion) continue;
            // The top of a cliff beside them is a wall to them, not what they stand on.
            float g = t.getFloorHeight(px, py);
            if (k > 0 && g > top + 0.5f) continue;
            top = Math.max(top, g);
        }
        return top;
    }

    /** Stands somebody on the ground at the place they are at. */
    static void stand(Level level, Entity e) {
        float g = ground(level, e.x, e.y);
        if (g > -Float.MAX_VALUE) e.z = g + 0.5f;
    }

    private static boolean person(Entity e) {
        return e != null && e.isActive && (e instanceof Npc || e instanceof OverworldFolk.Person || OverworldBoard.HERMIT.equals(e.id));
    }

    private static Level looked;

    /** Once in each outdoor level come to: anyone who stands in the ground lifted out of it. */
    static void everyFrame(Level level) {
        if (looked == level) return;
        looked = level;
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (!person(e)) continue;
            float g = ground(level, e.x, e.y);
            if (g == -Float.MAX_VALUE || e.z - 0.5f >= g - SUNK) continue;
            Main.log(String.format(Locale.ROOT, "outdoors: %s stood %.2f in the ground at (%.1f, %.1f), and is lifted out of it", e.id == null ? e.getClass().getSimpleName() : e.id, g - e.z + 0.5f, e.x, e.y));
            e.z = g + 0.5f;
        }
    }

    /** /standing[?sink=1]: everyone outdoors, how far their feet are over the ground, and how many are in it; sink=1 puts the hermit half in the ground first (a test's). */
    static String info(Level level, boolean sink) {
        StringBuilder out = new StringBuilder();
        int n = 0, sunk = 0, over = 0;
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (!person(e)) continue;
            if (sink && e.id != null && e.id.startsWith(OverworldBoard.HERMIT)) {
                e.z -= 0.45f;
                looked = null;
            }
            float g = ground(level, e.x, e.y), feet = e.z - 0.5f - g;
            if (e instanceof OverworldFolk.Person && ((OverworldFolk.Person) e).lift < 0f) feet -= ((OverworldFolk.Person) e).lift;   // sat on a bench, their feet are out in front
            if (feet < -SUNK) sunk++;
            if (feet > 0.6f) over++;
            out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"who\":%s,\"at\":[%.2f,%.2f],\"feet\":%.3f}", DevServer.quote(e.id == null ? e.getClass().getSimpleName() : e.id), e.x, e.y, feet));
        }
        return "{\"people\":" + n + ",\"sunk\":" + sunk + ",\"floating\":" + over + ",\"all\":[" + out + "]}";
    }
}
