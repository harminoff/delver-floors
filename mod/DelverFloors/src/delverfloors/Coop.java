package delverfloors;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Pathfinding;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * What Delver Multiplayer asks of a level of floors, so several players can share one. A new co-op run is made one of
 * floors when the last new game the host began from the menu was a Custom Game, made as its window says (DELVERFLOORS_COOP=0
 * switches that off). Delver Multiplayer finds this class by name (its Floors.java), so nothing
 * here may be renamed without it, and neither mod needs the other to run.
 *
 * The host's game runs the world and sends the level; with it goes the layout, as text (layout), which a joiner's game
 * takes up (take) before it sets the level going. Each player's game moves its own player between floors, and the host's
 * game alone moves the monsters and the items lying about.
 *
 * Delver Multiplayer also says where every other player stands, whether each is down and whether each carries the orb
 * (others), so the host's chase goes for the one carrying it (Escape), and whose floor a player who is out of the game is
 * watching (watching). It holds the way out for the party itself.
 */
public final class Coop {
    /** Whether a co-op run may be a custom game (off with DELVERFLOORS_COOP=0), and Delver Multiplayer's slot for the run this PC hosts. */
    static final boolean TRIAL = !"0".equals(System.getenv("DELVERFLOORS_COOP"));
    static final int RUN_SLOT = 20;

    /** Set by Delver Multiplayer: whether it gives this thing its turn this frame, so it gets none here. */
    private static Predicate<Object> partnerRuns;
    /** Whether the level being played is the other game's, sent here: what lies and walks in it is moved by that game. */
    private static Level joined;
    /** The other players' names, over their heads: the only writing drawn on other floors. */
    private static Entity[] nameTags = new Entity[0];

    private Coop() {
    }

    // ---- for Delver Multiplayer ----

    /** Whether this level is the level of floors being played. */
    public static boolean on(Level level) {
        return level != null && Layout.now != null && Main.instance != null && Main.instance.tower == level;
    }

    /** The layout of the level being played, to send with it; null when it isn't a level of floors. */
    public static String layout(Level level) {
        return on(level) ? ThingsSave.write(Layout.now, level) : null;
    }

    /** Joiner: makes the level just taken from the host one of floors. Called before it is set going. */
    public static boolean take(Level level, String text) {
        Layout layout = ThingsSave.read(text, level);
        if (layout == null) {
            Main.log("co-op: the host's layout doesn't fit its level");
            return false;
        }
        Layout.now = layout;
        joined = level;
        Main.instance.joined(level);
        Main.log("co-op: took the host's " + layout.floors + " floors (" + layout.kind + " " + layout.seed + ")");
        return true;
    }

    /** Sets up a path finding of another mod's own for a level of floors, quickly; false if that can't be done. */
    public static boolean paths(Pathfinding into, Level level) {
        if (!Loading.ours(level)) return false;
        try {
            FloorsPaths quick = new FloorsPaths();
            quick.quickly(level);
            for (Field f : Pathfinding.class.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers()) || f.getName().equals("t_runnable")
                        || f.getName().equals("PathfindingLock")) continue;
                f.setAccessible(true);
                f.set(into, f.get(quick));
            }
            return true;
        } catch (Exception problem) {
            Main.log("co-op: paths set up the game's slow way: " + problem);
            return false;
        }
    }

    /** A saved or sent level leaves the game's copying slow: put right after one is packed or read. */
    public static void quickCopies() {
        Finishing.quickCopies();
    }

    /** Set while other players share this game's level (null when none do): whether that mod gives a thing its turn, or places it. */
    public static void partner(Predicate<Object> runs) {
        partnerRuns = runs;
        if (runs == null) {
            nameTags = new Entity[0];
            watching = false;
            others(null, null, null);
        }
    }

    /** The other players' name tags as they are this frame (none: an empty list). */
    public static void nameTags(Entity[] tags) {
        nameTags = tags == null ? new Entity[0] : tags;
    }

    /** How far along the map something at (fromX, fromY) is moved to stand on (toX, toY)'s floor, at the same stacked spot. */
    public static void shift(float fromX, float fromY, float toX, float toY, float[] by) {
        Layout layout = Layout.now;
        int from = layout.floorAt(fromX, fromY), to = layout.floorAt(toX, toY);
        by[0] = layout.shiftX(from, to);
        by[1] = layout.shiftY(from, to);
    }

    /**
     * Host: a monster's turn against another player, who sits in the game's player seat, already moved to the spot on
     * the monster's floor stacked with where they really are (realX, realY). What the monster sees through is checked,
     * and what it sounds like is heard from where the host's own player is.
     */
    public static void turn(Monster monster, Player other, float realX, float realY, Player mine, float delta) {
        Layout layout = Layout.now;
        Level level = Game.instance.level;
        int floor = layout.floorAt(monster.x, monster.y), theirs = layout.floorAt(realX, realY), own = layout.floorAt(mine.x, mine.y);
        float sx = layout.shiftX(own, floor), sy = layout.shiftY(own, floor), x = other.x, y = other.y;
        boolean wasInvisible = other.invisible;
        PerspectiveCamera camera = GameManager.renderer == null ? null : GameManager.renderer.camera;
        if (camera != null) {
            camera.position.x += sx;
            camera.position.z += sy;
        }
        try {
            if (floor != theirs && Math.abs(x - monster.x) <= 17f && Math.abs(y - monster.y) <= 17f) {
                Things.Sight sight = Things.sight(layout, level, monster.x, monster.y, monster.z, floor, x, y, other.z, theirs);
                if (!sight.sees) other.invisible = true;
                else if (sight.leaves && !level.canSee(monster.x, monster.y, x, y)) {
                    other.x = sight.leaveX;
                    other.y = sight.leaveY;
                }
                Things.sights.put(monster, sight);
            }
            // A chaser led past this player, as in Things.takeStackedTurn.
            if (Escape.leads(monster)) {
                Things.standOff(other, monster);
                other.invisible = true;
            }
            monster.tick(level, delta);
        } finally {
            other.invisible = wasInvisible;
            other.x = x;
            other.y = y;
            if (camera != null) {
                camera.position.x -= sx;
                camera.position.z -= sy;
            }
        }
    }

    /** Whether a monster's experience is only held off for the frame (Things), not gone. */
    public static boolean experienceHeld(Monster monster) {
        return Things.held(monster);
    }

    /** The other player's kill: its experience is theirs, and is not given back here. */
    public static void partnersKill(Monster monster) {
        Things.letGo(monster);
    }

    /** Which floor a place is on, how many there are, and the floor with the way out (-1: none). */
    public static int floor(float x, float y) {
        return Layout.now.floorAt(x, y);
    }

    public static int floors() {
        return Layout.now.floors;
    }

    public static int exitFloor() {
        Goal goal = Goal.now();
        return goal == null ? -1 : goal.exitFloor;
    }

    /** This player is out and their eyes are by the other player, at (x, y), not by their body; on false: by the body again. */
    public static void watching(boolean on, float x, float y) {
        watching = on;
        watchX = x;
        watchY = y;
    }

    /**
     * Host: every other player in this level as they stand now (null or empty: none), whether each is down (knocked down
     * or out: monsters leave them alone) and whether each carries the orb. The lists are the same length, and are kept as
     * given until the next call.
     */
    public static void others(Player[] at, boolean[] down, boolean[] carries) {
        int n = at == null ? 0 : at.length;
        if (down == null || down.length < n || carries == null || carries.length < n) n = 0;
        others = n == 0 ? new Player[0] : at;
        othersDown = n == 0 ? new boolean[0] : down;
        othersCarry = n == 0 ? new boolean[0] : carries;
    }

    // ---- for this mod ----

    private static boolean watching;
    private static float watchX, watchY;
    private static Player[] others = new Player[0];
    private static boolean[] othersDown = new boolean[0], othersCarry = new boolean[0];

    /** The floor the player's eyes are on: their own, or the floor of the player they watch while out. */
    static int viewFloor(Layout layout, Player player) {
        return watching ? layout.floorAt(watchX, watchY) : layout.floorAt(player.x, player.y);
    }

    /** Whether one of the other players' name tags is this piece of writing. */
    static boolean nameTag(Object drawable) {
        for (Entity tag : nameTags) if (tag != null && tag.drawable == drawable) return true;
        return false;
    }

    private static boolean carries(Player player) {
        for (int i = 0; player != null && i < player.inventory.size; i++) if (player.inventory.get(i) instanceof QuestItem) return true;
        return false;
    }

    /**
     * The player the chase is after: whoever carries the orb, while they stand. When the one carrying it is down (a player
     * who is out keeps it in their pack) or nobody carries it, this game's player if they stand, else the first other who does.
     */
    static Player chased(Player mine) {
        if (others.length == 0) return mine;
        if (!mine.isDead && carries(mine)) return mine;
        for (int i = 0; i < others.length; i++) if (othersCarry[i] && !othersDown[i]) return others[i];
        if (!mine.isDead) return mine;
        for (int i = 0; i < others.length; i++) if (!othersDown[i]) return others[i];
        return mine;
    }

    /** The players standing whom the chase is not after: this game's and the others (none when nobody else is here). */
    private static List<Player> bystanders() {
        List<Player> out = new ArrayList<Player>();
        if (others.length == 0 || Game.instance == null) return out;
        Player mine = Game.instance.player;
        Player chased = chased(mine);
        if (mine != null && !mine.isDead && mine != chased) out.add(mine);
        for (int i = 0; i < others.length; i++) if (!othersDown[i] && others[i] != chased) out.add(others[i]);
        return out;
    }

    /** Whether a chaser on floor k is at a player who isn't chased, and so fights them rather than being led past. */
    static boolean fightsOther(Layout layout, Level level, Monster m, int k) {
        for (Player by : bystanders()) {
            if (layout.floorAt(by.x, by.y) == k && Math.hypot(by.x - m.x, by.y - m.y) < 8f && level.canSee(m.x, m.y, by.x, by.y)) return true;
        }
        return false;
    }

    /** Whether a player who isn't chased stands on floor k. */
    static boolean otherOn(Layout layout, int k) {
        for (Player by : bystanders()) if (layout.floorAt(by.x, by.y) == k) return true;
        return false;
    }

    /** Whether a place on floor k is too near a player who isn't chased, or in their sight, for a chaser to come there. */
    static boolean nearOther(Layout layout, Level level, int k, float x, float y, float near, float seen) {
        for (Player by : bystanders()) {
            int own = layout.floorAt(by.x, by.y);
            double far = Math.hypot(by.x + layout.shiftX(own, k) - x, by.y + layout.shiftY(own, k) - y);
            if (far < near || (own == k && far < seen && level.canSee(x, y, by.x, by.y))) return true;
        }
        return false;
    }

    static boolean partnerRuns(Entity e) {
        return partnerRuns != null && partnerRuns.test(e);
    }

    /** Whether this game plays in the other's level. */
    static boolean joined() {
        return joined != null && Game.instance != null && Game.instance.level == joined;
    }

    /** Whether where this thing is comes from the other game: it is not moved between floors here. */
    static boolean placedByPartner(Entity e) {
        return joined() && partnerRuns(e);
    }
}
