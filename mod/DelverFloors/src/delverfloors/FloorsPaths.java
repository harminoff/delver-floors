package delverfloors;

import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.PathNode;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Pathfinding;
import com.interrupt.dungeoneer.partitioning.SpatialHash;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The game's path finding, set up quickly for a level of floors. The game keeps four places for a path on every square
 * of the map, and makes places at the same spot one by comparing each with every other: four times the wait for twice
 * the map (22 s of an 8-floor maze's 24, over seven minutes at 16 floors). Here they are looked up by their spot
 * instead, which gives the same places, joined the same way (/paths compares the two). Any other level is left to the
 * game's own way.
 */
final class FloorsPaths extends Pathfinding {
    /** Places along one side of a square. */
    private static final int PER_SQUARE = 2;
    private static final float STEP = 0.35f, FALL = 3f;

    private final Field nodes = field("nodes"), failed = field("failed_collision"), all = field("allNodes"), hash = field("pathfindingSpatialHash"),
            since = field("timeSinceLastPathUpdate"), last = field("lastPathfindingUpdateLoc");
    private final Method statics;

    FloorsPaths() throws Exception {
        statics = Pathfinding.class.getDeclaredMethod("addNodesForStaticEntities", Level.class, Entity.class);
        statics.setAccessible(true);
    }

    private static Field field(String name) {
        try {
            Field f = Pathfinding.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException gone) {
            throw new IllegalStateException(gone);
        }
    }

    private static boolean failedOnce;

    /** Puts this in the game's place for it, unless another mod has put its own there. */
    static void watch() {
        if (failedOnce || Game.pathfinding == null || Game.pathfinding.getClass() != Pathfinding.class) return;
        try {
            Game.pathfinding = new FloorsPaths();
        } catch (Throwable problem) {
            failedOnce = true;
            Main.log("the game's own path finding is kept (levels start slowly): " + problem);
        }
    }

    @Override
    public void InitForLevel(Level level) {
        if (!Loading.ours(level)) {
            super.InitForLevel(level);
            return;
        }
        long began = System.nanoTime();
        boolean alone = !Loading.active();   // a saved level, being loaded by the game
        if (alone) Loading.begin(level.levelName);
        Loading.part("Teaching the monsters the way", alone ? 0f : 0.7f, 0.8f);
        try {
            quickly(level);
            Main.log("paths set up in " + (System.nanoTime() - began) / 1000000L + " ms");
        } catch (Exception problem) {
            Main.log("paths set up the game's slow way: " + problem);
            super.InitForLevel(level);
        }
        if (alone) Loading.end();
    }

    @SuppressWarnings("unchecked")
    private void quickly(Level level) throws Exception {
        scale = PER_SQUARE;
        offset = 0.5f;
        width = level.width * PER_SQUARE;
        height = level.height * PER_SQUARE;
        since.setFloat(this, PathUpdateTime + 1f);   // due at once
        // Far from anywhere the player can be, by the game's dice, so what they roll next is as it would have been.
        Vector3 far = (Vector3) last.get(this);
        far.x = Game.rand.nextFloat() * 100000f;
        far.y = Game.rand.nextFloat() * 100000f;
        far.z = Game.rand.nextFloat() * 100000f;
        PathNode[] at = new PathNode[width * height];
        boolean[] blocked = new boolean[at.length];
        nodes.set(this, at);
        failed.set(this, blocked);
        Array<PathNode> every = (Array<PathNode>) all.get(this);
        SpatialHash near = (SpatialHash) hash.get(this);
        every.clear();
        near.Clear();

        Entity body = new Entity();
        body.collidesWith = Entity.CollidesWith.staticOnly;
        body.isSolid = true;
        body.floating = false;
        body.stepHeight = 0.3f;
        body.collision.set(0.26f, 0.26f, 0.65f);
        Vector3 wide = new Vector3(0.499f, 0.499f, 0.65f);

        // One place in the middle of each square a wide body fits on, shared by the square's four.
        for (int sx = 0; sx < level.width; sx++) {
            Loading.at(0.45f * sx / level.width);
            for (int sy = 0; sy < level.height; sy++) {
                int px = sx * PER_SQUARE, py = sy * PER_SQUARE, first = px + py * width;
                addNodeIfFree(level, px, py, sx + 0.5f, sy + 0.5f, body, wide, 0);
                // (The map's first row and column are left out, as the game does.)
                for (int x = Math.max(1, px); x < px + PER_SQUARE; x++) {
                    for (int y = Math.max(1, py); y < py + PER_SQUARE; y++) {
                        at[x + y * width] = at[first];
                        blocked[x + y * width] = blocked[first];
                    }
                }
            }
        }
        // Between them, where only a narrow body fits.
        for (int x = 0; x < width; x++) {
            Loading.at(0.45f + 0.4f * x / width);
            for (int y = 0; y < height; y++) {
                addNodeIfFree(level, x, y, x / (float) PER_SQUARE + offset, y / (float) PER_SQUARE + offset, body, body.collision, 1);
            }
        }
        // Those at the same spot are one: the first of them, in the map's order.
        Map<Vector3, PathNode> bySpot = new HashMap<Vector3, PathNode>(at.length / 2);
        for (int i = 0; i < at.length; i++) {
            if (at[i] == null) continue;
            PathNode first = bySpot.get(at[i].loc);
            if (first == null) bySpot.put(at[i].loc, at[i]);
            else at[i] = first;
        }
        // Joined to the four beside them: along a step, or down a drop.
        int[][] beside = {{1, 0}, {-1, 0}, {0, -1}, {0, 1}};
        for (int x = 0; x < width; x++) {
            Loading.at(0.85f + 0.15f * x / width);
            for (int y = 0; y < height; y++) {
                PathNode here = at[x + y * width];
                if (here == null) continue;
                every.add(here);
                near.AddEntity(here);
                for (int[] d : beside) {
                    int bx = x + d[0], by = y + d[1];
                    if (bx < 0 || by < 0 || bx >= width || by >= height) continue;
                    PathNode next = at[bx + by * width];
                    if (next != null && next != here) here.addConnectionIfPossible(next, STEP, FALL);
                }
            }
        }
        statics.invoke(this, level, body);
        failed.set(this, null);
    }

    /** /paths: sets the level being played up both ways, neither used, and says how long each took and what differs. */
    static String compare(Level level) throws Exception {
        long a = System.nanoTime();
        Pathfinding slow = new Pathfinding();
        slow.InitForLevel(level);
        long b = System.nanoTime();
        FloorsPaths quick = new FloorsPaths();
        quick.quickly(level);
        long c = System.nanoTime();
        Array<PathNode> one = slow.GetNodes(), two = quick.GetNodes();
        Map<PathNode, Integer> numberOne = numbers(one), numberTwo = numbers(two);
        int differing = one.size == two.size ? 0 : Math.abs(one.size - two.size), joins = 0, drops = 0;
        for (int i = 0; i < Math.min(one.size, two.size); i++) {
            PathNode p = one.get(i), q = two.get(i);
            joins += p.getConnections().size;
            drops += p.getJumps().size;
            if (!p.loc.equals(q.loc) || !numberOne.get(p).equals(numberTwo.get(q))
                    || !same(p.getConnections(), q.getConnections(), numberOne, numberTwo) || !same(p.getJumps(), q.getJumps(), numberOne, numberTwo)) differing++;
        }
        int slots = 0;
        PathNode[] gridOne = (PathNode[]) quick.nodes.get(slow), gridTwo = (PathNode[]) quick.nodes.get(quick);
        for (int i = 0; i < gridOne.length; i++) {
            Integer n = gridOne[i] == null ? null : numberOne.get(gridOne[i]), m = gridTwo[i] == null ? null : numberTwo.get(gridTwo[i]);
            if (n == null ? m != null : !n.equals(m)) slots++;
        }
        return "{\"places\":" + one.size + ",\"different\":" + numberOne.size() + ",\"joins\":" + joins + ",\"drops\":" + drops + ",\"differing\":" + differing
                + ",\"gridDiffering\":" + slots + ",\"gameMs\":" + (b - a) / 1000000L + ",\"quickMs\":" + (c - b) / 1000000L + "}";
    }

    private static Map<PathNode, Integer> numbers(Array<PathNode> list) {
        Map<PathNode, Integer> out = new IdentityHashMap<PathNode, Integer>();
        for (int i = 0; i < list.size; i++) if (!out.containsKey(list.get(i))) out.put(list.get(i), i);
        return out;
    }

    private static boolean same(Array<PathNode> one, Array<PathNode> two, Map<PathNode, Integer> numberOne, Map<PathNode, Integer> numberTwo) {
        if (one.size != two.size) return false;
        for (int i = 0; i < one.size; i++) {
            Integer n = numberOne.get(one.get(i));
            if (n == null || !n.equals(numberTwo.get(two.get(i)))) return false;
        }
        return true;
    }
}
