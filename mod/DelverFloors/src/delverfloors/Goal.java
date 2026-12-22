package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.ExitTile;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What there is to do in a level of floors, whatever its style: the orb and its boss on the bottom floor, and the game's
 * exit door, with where the player starts and how deep in the game's dungeon each floor is (for the chase's monsters).
 * Plain numbers, kept in the Layout and saved beside the level with it. Places are local squares.
 */
final class Goal {
    int orbFloor, orbX = -1, orbY = -1;
    int exitFloor, exitX = -1, exitY = -1, standX = -1, standY = -1;
    /** From the square before the door to the door, in degrees. */
    float exitBearing;
    /** Where going about the level is worked out from (Ways): the start, or, where floors can't be climbed back, the last landing. */
    int fromFloor;
    float fromX, fromY;
    /** Each floor's depth in the game's dungeon. */
    int[] depths;

    /** The goal of the level being played, or null. */
    static Goal now() {
        Layout layout = Layout.now;
        if (layout == null) return null;
        if (layout.goal == null && Settings.PIT.equals(layout.kind)) {
            // A pit saved before goals were: as the pit described again says.
            Pit pit = PitTests.pit();
            if (pit != null) layout.goal = pit.goal();
        }
        return layout.goal;
    }

    String write() {
        StringBuilder out = new StringBuilder();
        out.append(orbFloor).append(' ').append(orbX).append(' ').append(orbY).append(' ').append(exitFloor).append(' ').append(exitX).append(' ').append(exitY)
                .append(' ').append(standX).append(' ').append(standY).append(' ').append(exitBearing).append(' ').append(fromFloor).append(' ').append(fromX).append(' ').append(fromY);
        for (int d : depths) out.append(' ').append(d);
        return out.toString();
    }

    static Goal read(String text, int floors) {
        String[] p = text.trim().split("\\s+");
        if (p.length != 12 + floors) return null;
        Goal g = new Goal();
        g.orbFloor = Integer.parseInt(p[0]);
        g.orbX = Integer.parseInt(p[1]);
        g.orbY = Integer.parseInt(p[2]);
        g.exitFloor = Integer.parseInt(p[3]);
        g.exitX = Integer.parseInt(p[4]);
        g.exitY = Integer.parseInt(p[5]);
        g.standX = Integer.parseInt(p[6]);
        g.standY = Integer.parseInt(p[7]);
        g.exitBearing = Float.parseFloat(p[8]);
        g.fromFloor = Integer.parseInt(p[9]);
        g.fromX = Float.parseFloat(p[10]);
        g.fromY = Float.parseFloat(p[11]);
        g.depths = new int[floors];
        for (int k = 0; k < floors; k++) g.depths[k] = Integer.parseInt(p[12 + k]);
        return g;
    }

    public String toString() {
        return String.format(Locale.ROOT, "the orb and its boss on floor %s at (%d, %d); the way out on floor %s at (%d, %d), stood at from (%d, %d)",
                Layout.name(orbFloor), orbX, orbY, Layout.name(exitFloor), exitX, exitY, standX, standY);
    }

    // ------------------------------------------------------------------------------------------------ finding places

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Walking steps (both ways: a step up or down at most, room to stand) from a local square of a part, at most `most`; -1: none. */
    static int[] steps(Level w, int ox, int oy, int wide, int deep, int sx, int sy, int most) {
        int[] steps = new int[wide * deep];
        java.util.Arrays.fill(steps, -1);
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        steps[sx + sy * wide] = 0;
        todo.add(sx + sy * wide);
        float[] e = new float[3];
        while (!todo.isEmpty()) {
            int c = todo.poll(), cx = c % wide, cy = c / wide;
            if (steps[c] >= most) continue;
            for (int[] d : DIRS) {
                int x = cx + d[0], y = cy + d[1];
                if (x < 0 || y < 0 || x >= wide || y >= deep || steps[x + y * wide] >= 0) continue;
                Tile a = w.getTileOrNull(ox + cx, oy + cy), b = w.getTileOrNull(ox + x, oy + y);
                if (!PitTests.stand(b) || !PitTests.edge(a, ox + cx, oy + cy, b, ox + x, oy + y, e)) continue;
                if (Math.abs(e[1] - e[0]) > PitTests.STEP || e[2] - Math.max(e[0], e[1]) < PitTests.ROOM) continue;
                steps[x + y * wide] = steps[c] + 1;
                todo.add(x + y * wide);
            }
        }
        return steps;
    }

    /** Squares a door may not be at. */
    interface Not {
        boolean at(int x, int y);
    }

    /**
     * The way out, near a place the player starts from: a square of rock beside a square the player walks to from there,
     * made the game's exit door (ExitTile, the door it has in its first level's wall). Using it does what the game's exit
     * does: with the orb in the pack the game is won (GameApplication.ShowGameOverScreen, which goes to the game's
     * ending), without it the game's message that the door is stuck. It is a game class, saved and loaded with the level
     * like any square. The door is a square of rock with one open side (so the door is drawn once), as near as can be,
     * behind the player as they start and in a room about a square high, where the door's picture fills the wall once;
     * a warm lamp hangs before it.
     * Made after the game's painters have chosen the walls' textures, which would paint it over. Returns how many
     * solid things were taken from before it, or -1 if there was no place.
     */
    int placeDoor(Level w, int floor, int ox, int oy, int wide, int deep, float startX, float startY, float startBearing, int most, Not not) {
        int[] steps = steps(w, ox, oy, wide, deep, (int) startX, (int) startY, most);
        double facing = Math.toRadians(startBearing);
        float fx = (float) Math.cos(facing), fy = (float) Math.sin(facing);
        float best = Float.MAX_VALUE;
        for (int s = 0; s < steps.length; s++) {
            if (steps[s] < 0) continue;
            int x = s % wide, y = s / wide;
            if (not != null && not.at(x, y)) continue;
            Tile stand = w.getTileOrNull(ox + x, oy + y);
            float high = stand.getMinOpenHeight();
            for (int[] d : DIRS) {
                int qx = x + d[0], qy = y + d[1];
                if (qx < 1 || qy < 1 || qx >= wide - 1 || qy >= deep - 1) continue;
                boolean apart = true;
                for (int b = -1; b <= 1 && not != null; b++) for (int a = -1; a <= 1; a++) if (not.at(qx + a, qy + b)) apart = false;
                if (!apart) continue;
                Tile q = w.getTileOrNull(ox + qx, oy + qy);
                if (q != null && !(q.renderSolid && q.blockMotion)) continue;
                // Rock on its other three sides, so only this side shows the door.
                int open = 0;
                for (int[] g : DIRS) {
                    Tile t = w.getTileOrNull(ox + qx + g[0], oy + qy + g[1]);
                    if (t != null && !t.renderSolid) open++;
                }
                if (open != 1) continue;
                float score = steps[s] + 2f * inFrontOfDoor(w, ox, oy, qx, qy, -d[0], -d[1], false);   // things in the way: rather not
                if (fx * (qx + 0.5f - startX) + fy * (qy + 0.5f - startY) > 0f) score += 3f;   // ahead of the player: behind is better
                if (high < 0.9f || high > 1.3f) score += 2f;   // the door's picture would be cut or repeated
                // The picture repeats every whole unit of height, from whole heights: on a floor between two, a cut
                // piece of a second door shows under the first.
                float ground = stand.getFloorHeight(ox + x + 0.5f, oy + y + 0.5f);
                if (Math.abs(ground - Math.round(ground)) > 0.1f) score += 2f;
                if (steps[s] == 0) score += 1f;
                if (score < best) {
                    best = score;
                    exitX = qx;
                    exitY = qy;
                    standX = x;
                    standY = y;
                    exitBearing = d[0] == 1 ? 0f : d[0] == -1 ? 180f : d[1] == 1 ? 90f : 270f;
                }
            }
        }
        if (exitX < 0) return -1;
        exitFloor = floor;
        // Solid things the room had standing before the door (shelves, chests, benches) go, so the door shows and can be
        // reached (seed 1: two bookshelves stood half across it).
        int cleared = inFrontOfDoor(w, ox, oy, exitX, exitY, standX - exitX, standY - exitY, true);
        makeDoor(w, ox, oy);
        return cleared;
    }

    /** Puts the door at the place set, and its lamp. */
    void makeDoor(Level w, int ox, int oy) {
        ExitTile door = Tile.NewExitTile();
        door.wallTex = Pit.EXIT_TEX;
        door.wallTexAtlas = Pit.EXIT_ATLAS;
        w.setTile(ox + exitX, oy + exitY, door);
        Tile stand = w.getTileOrNull(ox + standX, oy + standY);
        float ground = stand.getFloorHeight(ox + standX + 0.5f, oy + standY + 0.5f);
        float lx = standX + 0.5f + (exitX - standX) * 0.3f, ly = standY + 0.5f + (exitY - standY) * 0.3f;
        w.entities.add(new Light(ox + lx, oy + ly, Math.min(ground + 1.0f, stand.getMinOpenHeight() + ground - 0.1f), new Color(1.1f, 0.85f, 0.55f, 1f), 3.2f, false, false));
    }

    /**
     * Things before a door at local square (qx, qy) whose face looks along (nx, ny): within 1.4 of the face and a
     * square across it, not lights or monsters. Solid ones are counted; if asked, all of them are taken out (the
     * books of a shelf taken out with it would float).
     */
    static int inFrontOfDoor(Level w, int ox, int oy, int qx, int qy, int nx, int ny, boolean take) {
        float faceX = ox + qx + 0.5f + nx * 0.5f, faceY = oy + qy + 0.5f + ny * 0.5f;
        int count = 0;
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e instanceof Light || e instanceof Monster || e instanceof com.interrupt.dungeoneer.entities.Player) continue;
                float dx = e.x - faceX, dy = e.y - faceY;
                float ahead = dx * nx + dy * ny, across = Math.abs(dx * -ny + dy * nx);
                float half = e.collision == null ? 0.25f : e.collision.x;
                if (ahead < -0.1f || ahead > 1.4f + half || across > 0.5f + Math.max(half, 0.5f)) continue;
                if (e.isSolid) count++;
                if (take) list.removeIndex(i);
            }
        }
        return count;
    }

    /**
     * Sees that the orb and the way out are walked between, where they are on one floor (the dungeon's). The orb's place
     * is chosen by the ground, and the game's random decoration may then stand a solid thing in a narrow way: 1 of 5
     * starts of one dungeon. Then the way past the fewest such things is cleared of them. For a new level just set going.
     */
    void seeToWay(Level level, Layout layout) {
        if (orbX < 0 || exitX < 0 || orbFloor != exitFloor) return;
        try {
            int ox = layout.originX[orbFloor], oy = layout.originY[orbFloor], w = layout.width[orbFloor], d = layout.depth[orbFloor];
            boolean[] blocked = new boolean[level.width * level.height];
            PitTests.markBlocked(level, level.width, level.height, blocked);
            int start = standX + standY * w, end = orbX + orbY * w;
            final int[] cost = new int[w * d], from = new int[w * d];
            walks(level, blocked, ox, oy, w, d, start, cost, from);
            if (cost[end] == Integer.MAX_VALUE) {
                Main.log("NO way on foot between the orb and the way out");
                return;
            }
            if (cost[end] < 10000) return;
            StringBuilder taken = new StringBuilder();
            for (int c = end; c >= 0; c = from[c]) {
                int tx = ox + c % w, ty = oy + c / w;
                if (!blocked[tx + ty * level.width]) continue;
                take(level, tx, ty, ox, oy, taken);
            }
            level.updateStaticSpatialHash();
            Game.pathfinding.InitForLevel(level);
            Main.log("cleared from the only way between the orb and the way out: " + taken);
        } catch (Throwable problem) {
            Main.log("could not see to the way to the orb: " + problem);
            problem.printStackTrace();
        }
    }

    /** How far each square of a floor is on foot from one, a square with something solid in it counted far longer than any way round, and the square before it. */
    private static void walks(Level level, boolean[] blocked, int ox, int oy, int w, int d, int start, int[] cost, int[] from) {
        java.util.Arrays.fill(cost, Integer.MAX_VALUE);
        java.util.PriorityQueue<int[]> todo = new java.util.PriorityQueue<int[]>(64, new java.util.Comparator<int[]>() {
            public int compare(int[] a, int[] b) {
                return Integer.compare(a[0], b[0]);
            }
        });
        cost[start] = 0;
        from[start] = -1;
        todo.add(new int[] {0, start});
        float[] e = new float[3];
        while (!todo.isEmpty()) {
            int[] next = todo.poll();
            int c = next[1], cx = c % w, cy = c / w;
            if (next[0] > cost[c]) continue;
            for (int[] g : DIRS) {
                int x = cx + g[0], y = cy + g[1];
                if (x < 0 || y < 0 || x >= w || y >= d) continue;
                Tile a = level.getTileOrNull(ox + cx, oy + cy), b = level.getTileOrNull(ox + x, oy + y);
                if (!PitTests.stand(b) || !PitTests.edge(a, ox + cx, oy + cy, b, ox + x, oy + y, e)) continue;
                if (Math.abs(e[1] - e[0]) > PitTests.STEP || e[2] - Math.max(e[0], e[1]) < PitTests.ROOM) continue;
                int far = cost[c] + (blocked[ox + x + (oy + y) * level.width] ? 10000 : 1);
                if (far >= cost[x + y * w]) continue;
                cost[x + y * w] = far;
                from[x + y * w] = c;
                todo.add(new int[] {far, x + y * w});
            }
        }
    }

    /** Takes the solid things off a square: none that move, are picked up, broken, opened or climbed. */
    private static void take(Level level, int tx, int ty, int ox, int oy, StringBuilder taken) {
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity t = list.get(i);
                if (t == null || !t.isSolid || t instanceof Monster || t instanceof Item || t instanceof com.interrupt.dungeoneer.entities.Door
                        || t instanceof com.interrupt.dungeoneer.entities.Player) continue;
                if (t instanceof com.interrupt.dungeoneer.entities.Breakable || t instanceof com.interrupt.dungeoneer.entities.Mover || t instanceof com.interrupt.dungeoneer.entities.Ladder) continue;
                if ((int) Math.floor(t.x) != tx || (int) Math.floor(t.y) != ty) continue;
                taken.append(taken.length() > 0 ? ", " : "").append(t.getClass().getSimpleName()).append(" at ").append(tx - ox).append(',').append(ty - oy);
                list.removeIndex(i);
            }
        }
    }

    /**
     * Sees that every doorway of a castle is walked to from where the player comes onto its floor. A room is often the only
     * way on there, and what the game's own rooms and its decoration put in at the last can stand in the one way through:
     * the way past the fewest such things is cleared of them. For a new level just set going.
     */
    static void seeToDoorways(Level level, Layout layout, CastlePlan plan) {
        try {
            boolean[] blocked = new boolean[level.width * level.height];
            PitTests.markBlocked(level, level.width, level.height, blocked);
            boolean any = false;
            for (CastlePlan.Floor f : plan.floor) {
                int k = f.index, ox = layout.originX[k], oy = layout.originY[k], w = layout.width[k], d = layout.depth[k], start = plan.wayIn(f);
                int[] cost = new int[w * d], from = new int[w * d];
                walks(level, blocked, ox, oy, w, d, start, cost, from);
                StringBuilder taken = new StringBuilder();
                for (CastlePlan.Door q : f.doors) {
                    int at = q.x + q.y * w;
                    if (cost[at] == Integer.MAX_VALUE) Main.log("NO way on foot to the doorway at " + q.x + "," + q.y + " on floor " + Layout.name(k));
                    if (cost[at] < 10000 || cost[at] == Integer.MAX_VALUE) continue;
                    for (int c = at; c >= 0; c = from[c]) if (blocked[ox + c % w + (oy + c / w) * level.width]) take(level, ox + c % w, oy + c / w, ox, oy, taken);
                }
                if (taken.length() == 0) continue;
                any = true;
                Main.log("cleared from the only way through a room on floor " + Layout.name(k) + ": " + taken);
            }
            if (!any) return;
            level.updateStaticSpatialHash();
            Game.pathfinding.InitForLevel(level);
        } catch (Throwable problem) {
            Main.log("could not see to the castle's doorways: " + problem);
            problem.printStackTrace();
        }
    }

    /**
     * Sees that the orb has its boss. The game switches a boss off, without a word, where it doesn't fit (a thing of the
     * random decoration in the way, a roof too low), and the orb lay unguarded: 2 of 3 starts of one dungeon. Then another
     * is put on the nearest ground to the orb, walked to from it, where one fits. For a new level just set going.
     */
    void seeToBoss(Level level, Layout layout) {
        try {
            if (orbFloor < 0 || orbX < 0) return;
            MonsterManager monsters = Game.GetMonsterManager();
            Array<Monster> bosses = monsters == null || monsters.monsters == null ? null : monsters.monsters.get("BOSS");
            if (bosses == null || bosses.size == 0) return;
            Set<String> names = new HashSet<String>();
            for (Monster m : bosses) names.add(m.name);
            for (Entity e : level.entities) {
                if (e instanceof Monster && e.isActive && names.contains(((Monster) e).name)) return;
            }
            int ox = layout.originX[orbFloor], oy = layout.originY[orbFloor], w = layout.width[orbFloor], d = layout.depth[orbFloor];
            int[] steps = steps(level, ox, oy, w, d, (int) orbX, (int) orbY, 60);
            // Each kind of boss in turn, from one by the game's dice: a smaller one may fit where the first doesn't.
            int first = Game.rand.nextInt(bosses.size);
            for (int far = 0; far <= 60; far++) {   // the nearest that fits, further off only where none does by the orb
                for (int n = 0; n < bosses.size; n++) {
                    Monster kind = bosses.get((first + n) % bosses.size);
                    for (int i = 0; i < steps.length; i++) {
                        if (steps[i] != far) continue;
                        int tx = ox + i % w, ty = oy + i / w;
                        Tile t = level.getTileOrNull(tx, ty);
                        if (t == null) continue;
                        float x = tx + 0.5f, y = ty + 0.5f, z = t.getFloorHeight(x, y) + 0.5f;
                        if (!level.isFree(x, y, z, kind.collision, kind.stepHeight, kind.floating, null) || solidAt(level, x, y, z, kind)) continue;
                        Monster m = monsters.Copy(Monster.class, kind);
                        m.x = x;
                        m.y = y;
                        m.z = z;
                        m.Init(level, 20);
                        if (!m.isActive) continue;
                        level.SpawnEntity(m);
                        Main.log("the orb's boss did not fit where the game put it: a " + m.name + " put " + far + " steps from the orb");
                        return;
                    }
                }
            }
            Main.log("NO room for a boss by the orb");
        } catch (Throwable problem) {
            Main.log("could not see to the orb's boss: " + problem);
            problem.printStackTrace();
        }
    }

    /** Whether a solid thing other than the orb stands where a body would. */
    private static boolean solidAt(Level level, float x, float y, float z, Entity body) {
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e == null || !e.isActive || !e.isSolid || e instanceof Item) continue;
                if (Math.abs(e.x - x) < e.collision.x + body.collision.x && Math.abs(e.y - y) < e.collision.y + body.collision.y
                        && z < e.z + e.collision.z && z + body.collision.z > e.z) return true;
            }
        }
        return false;
    }
}
