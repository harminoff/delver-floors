package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.Base64;
import java.util.BitSet;

/**
 * Which squares the player has walked, in a level of thin layers. The game's map knows only what has been seen, and
 * there much is seen and never walked: a room from its gallery, a passage from the one over it. FloorsMapPage washes the
 * walked ones in a colour of their own.
 *
 * Standing on a square counts it and the open ones round it on its level, so a walk down the middle of a passage counts
 * the whole of it. As with what is seen (FloorsMap.shares), a square of a space cut into several layers' parts counts in
 * each. Kept in the level in a hidden trigger of the game's, one bit a square, so it is saved with the level; in one saved
 * before this it begins empty.
 */
final class FloorsWalked {
    private FloorsWalked() {
    }

    static final String ID = "delverfloors-walked";
    /** How far over or under the player's feet a square beside theirs may be, to count as on the same ground. */
    private static final float NEAR = 0.6f;

    private static Level level;
    private static BitSet walked;
    private static Trigger kept;
    /** The square the player was on last, by its number in the level. */
    private static int last = -1;

    /** Called each frame in a level of floors. */
    static void everyFrame(Level now, Layout layout, Player player) {
        if (!layout.thin() || player == null) return;
        open(now);
        int x = (int) Math.floor(player.x), y = (int) Math.floor(player.y), at = x + y * level.width;
        if (at == last || !player.isOnFloor || layout.floorAt(player.x, player.y) < 0) return;
        Tile under = level.getTileOrNull(x, y);
        if (!FloorsMap.open(under)) return;
        last = at;
        int before = walked.cardinality();
        float feet = under.getFloorHeight(player.x, player.y);
        for (int b = -1; b <= 1; b++) {
            for (int a = -1; a <= 1; a++) {
                if (!level(x + a, y + b, feet) || a != 0 && b != 0 && !level(x + a, y, feet) && !level(x, y + b, feet)) continue;
                add(layout, x + a, y + b);
            }
        }
        if (walked.cardinality() != before) keep();
    }

    private static boolean level(int x, int y, float feet) {
        Tile t = level.getTileOrNull(x, y);
        return FloorsMap.open(t) && Math.abs(t.floorHeight - feet) <= NEAR;
    }

    private static void add(Layout layout, int x, int y) {
        walked.set(x + y * level.width);
        for (int[] q : FloorsMap.shares(level, layout, x, y)) walked.set(q[0] + q[1] * level.width);
    }

    /** Whether a square of the level has been walked. */
    static boolean at(Level now, int x, int y) {
        open(now);
        return x >= 0 && y >= 0 && x < level.width && y < level.height && walked.get(x + y * level.width);
    }

    /** Takes up a level's record: read from its trigger, or empty. */
    private static void open(Level now) {
        if (now == level) return;
        level = now;
        walked = new BitSet();
        kept = null;
        last = -1;
        for (int i = 0; i < now.entities.size; i++) {
            Entity e = now.entities.get(i);
            if (e instanceof Trigger && ID.equals(e.id)) kept = (Trigger) e;
        }
        if (kept == null || kept.triggerValue == null) return;
        try {
            walked = BitSet.valueOf(Base64.getDecoder().decode(kept.triggerValue));
        } catch (IllegalArgumentException unread) {
            Main.log("the squares walked can't be read, and begin again: " + unread);
        }
        Main.log("the map: " + walked.cardinality() + " squares walked, read from the level");
    }

    private static void keep() {
        if (kept == null) {
            Trigger t = new Trigger();
            t.id = ID;
            t.triggersId = null;
            t.hidden = true;
            t.isSolid = false;
            t.appearsDuringEndgame = true;   // or a game loaded with the orb carried would lose it
            t.collision.set(0.01f, 0.01f, 0.01f);
            t.x = t.y = 0.5f;
            t.z = -1000f;
            level.entities.add(t);
            kept = t;
        }
        kept.triggerValue = Base64.getEncoder().encodeToString(walked.toByteArray());
    }
}
