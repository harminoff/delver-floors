package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Sword;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;

import java.lang.reflect.Field;

/**
 * A blow that reaches over the line between two floors. The game looks for what a blade hits where the player really is,
 * so a monster a step away on the stairs, but past the line, could hit the player and not be hit. Here, once the game has
 * had the moment of a swing that lands and it met nothing on the player's floor, the same reach is looked along on the
 * floor above and below; if something is there with an open way to it, the game's own blow is struck again with the player
 * stood at the stacked spot on its floor. The damage, push, sounds and marks are all the game's.
 */
final class ThingsReach {
    /** The game's own timing of a swing (private in Sword): how far it is, how far it was, and when it lands. */
    private static Field attackTimer, lastTickTime, hitTime;
    private static boolean failed;
    private static Item held;
    private static float before;
    private static int floorThen = -1;

    /** For the dev server. */
    static boolean on = true;
    static int blows;
    static String last = "";

    private ThingsReach() {
    }

    /** Called each frame before the game's turn: whether the swing landed in the game's last turn. */
    static void everyFrame(Layout layout, Level level, Player player, int own) {
        Item now = player.GetHeldItem();
        if (failed || !(now instanceof Sword)) {
            held = null;
            return;
        }
        try {
            if (hitTime == null) {
                attackTimer = field("attackTimer");
                lastTickTime = field("lastTickTime");
                hitTime = field("hitTime");
            }
            float timer = attackTimer.getFloat(now), lands = hitTime.getFloat(now);
            boolean landed = now == held && before < lands && timer >= lands;
            int struckOn = floorThen < 0 ? own : floorThen;   // the player may have crossed since
            held = now;
            before = timer;
            floorThen = own;
            if (landed && on && !player.isDead) strike(layout, level, player, (Sword) now, own, struckOn, timer, lands);
        } catch (Exception unknown) {
            failed = true;
            Main.log("blows stay on the player's floor: the game's sword is not as expected: " + unknown);
        }
    }

    private static Field field(String name) throws Exception {
        Field field = Sword.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void strike(Layout layout, Level level, Player player, Sword sword, int own, int struckOn, float timer, float lands) throws Exception {
        // Where things are now: they have moved since the game last listed them.
        level.updateSpatialHash(player);
        if (struckOn >= 0 && along(layout, level, player, sword, own, struckOn) != null) return;   // the game's own blow met it
        int best = -1, step = Integer.MAX_VALUE;
        Entity met = null;
        for (int k = own - 1; k <= own + 1; k++) {
            if (k < 0 || k >= layout.floors || k == struckOn) continue;
            Entity e = along(layout, level, player, sword, own, k);
            if (e == null || steps >= step) continue;
            if (layout.floorAt(e.x, e.y) != k) continue;
            if (!Things.seesAcross(layout, player.x + layout.shiftX(own, k), player.y + layout.shiftY(own, k), player.z, k, e.x, e.y, e.z)) continue;
            best = k;
            step = steps;
            met = e;
        }
        if (met == null) return;
        blows++;
        last = Things.name(met) + " on " + Layout.name(best) + " from " + Layout.name(own) + " on frame " + com.badlogic.gdx.Gdx.graphics.getFrameId();
        float x = player.x, y = player.y;
        player.x += layout.shiftX(own, best);
        player.y += layout.shiftY(own, best);
        try {
            attackTimer.setFloat(sword, lands);
            lastTickTime.setFloat(sword, lands - 0.001f);
            sword.tickAttack(player, level, 0f);
        } finally {
            player.x = x;
            player.y = y;
            attackTimer.setFloat(sword, timer);
            lastTickTime.setFloat(sword, timer);
        }
        if (Main.TEST) Main.log("a blow across floors: " + last);
    }

    /** How many steps along the blade's reach the last thing found was. */
    private static int steps;

    /** What the blade meets on floor k, the player stood there at the stacked spot: the game's own steps along its reach. */
    private static Entity along(Layout layout, Level level, Player player, Sword sword, int own, int k) {
        float x = player.x + layout.shiftX(own, k), y = player.y + layout.shiftY(own, k);
        for (int i = 1; i < 10; i++) {
            float far = i / 6f * sword.reach;
            Entity e = level.checkEntityCollision(x + Game.camera.direction.x * far, y + Game.camera.direction.z * far,
                    player.z + Game.camera.direction.y * far + 0.4f, 0.2f, 0.2f, 0.2f, null, player);
            if (e != null) {
                steps = i;
                return e;
            }
        }
        return null;
    }
}
