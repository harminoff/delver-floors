package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Breakable;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.ParticleEmitter;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.Torch;
import com.interrupt.dungeoneer.entities.items.FusedBomb;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.entities.projectiles.Missile;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Which of a castle's rooms can be seen from the eye, worked out each frame as it is drawn. The game asks only whether a
 * thing is in the view and near enough, not whether a wall stands before it, and a castle is all walls: most of what it drew
 * was in rooms next door. The plan (CastlePlan) knows each room and each doorway, so:
 *
 *   - on the player's floor a room is seen if a straight line from the eye goes into it, through one doorway after another
 *     none of which has a shut door in it (a solid door that fills its doorway is as good as a wall until it starts to open;
 *     one with a barred window is not, nor one in the first castles, whose doorways are a little higher than their doors);
 *   - on another floor, the rooms the stair or hole of a room that is seen opens into, and those a doorway or two on.
 *
 * Only those rooms' pieces of the map and things are drawn (FloorsProgram, ThingsSeen, Layout.mayShow). Things that lie still
 * more than a doorway beyond them take no turns either (rests): a room next door goes on as ever, so nothing changes as its
 * door opens. /cut?on=0 draws and turns everything, to compare.
 */
final class CastleSight {
    /** Through how many doorways on the player's floor sight is followed: further than the castle's fog lets one see. */
    private static final int DEEPEST = 8;
    /** An angle given to either side of a doorway, for a door's frame seen edge on. */
    private static final double SPARE = 0.02;

    /** The game's doors with nothing to see through: its plain wooden one and its hidden one of stone. */
    private static final List<String> SOLID = Arrays.asList("meshes/door_0.obj", "meshes/door_2.obj");

    private static Layout of;
    private static Level in;
    private static CastlePlan plan;
    /** By floor: the doorways of each room; the door hung in each doorway, or null; the rooms joined by an opening with the floor below ({above, below}). */
    private static List<List<List<Integer>>> ways;
    private static Door[][] hung;
    /** Whether that door, shut, hides what is behind it. */
    private static boolean[][] solid;
    private static List<List<int[]>> openings;

    /** By floor and room: seen now, and seen or a doorway from one that is. */
    private static boolean[][] seen, near;
    private static boolean[][] seenBefore, nearBefore;
    /** By floor: the squares of the rooms seen, with the walls and doorways round them; the squares that are near; the 17-square pieces with any seen. */
    private static boolean[][] squares, nearSquares, pieces;
    private static boolean known;
    /** For the dev server: rooms seen and things resting last frame. */
    static int roomsSeen, resting;

    private CastleSight() {
    }

    private static boolean ready(Layout layout) {
        return known && of == layout && layout == Layout.now && Layout.nearLinksOnly;
    }

    /** The squares of a floor to draw (x + y * its width), or null for all of them. */
    static boolean[] squares(Layout layout, int k) {
        return ready(layout) ? squares[k] : null;
    }

    /** Whether nothing in a 17-square piece of the map (its corner, in the whole map) is seen. */
    static boolean hidden(Layout layout, int k, int x0, int y0) {
        if (!ready(layout) || k < 0) return false;
        int px = (x0 - layout.originX[k]) / 17, py = (y0 - layout.originY[k]) / 17, across = across();
        return px >= 0 && py >= 0 && px < across && py < across && !pieces[k][px + py * across];
    }

    private static int across() {
        return (plan.part + 16) / 17;
    }

    /** Whether a thing lies still where nobody is near enough to see it, and can miss its turn: furniture, items, barrels, torches and their flames. */
    static boolean rests(Layout layout, Entity e) {
        if (!ready(layout)) return false;
        boolean flame = e instanceof Torch || e instanceof ParticleEmitter, item = e instanceof Item, barrel = e instanceof Breakable;
        if (!flame && !item && !barrel) return false;
        int k = layout.floorAt(e.x, e.y);
        if (k < 0) return false;
        int x = (int) e.x - layout.originX[k], y = (int) e.y - layout.originY[k];
        if (x < 0 || y < 0 || x >= plan.part || y >= plan.part || nearSquares[k][plan.at(x, y)]) return false;
        if (!flame) {
            if (!e.isOnFloor && !e.isOnEntity || Math.abs(e.xa) > 1e-4f || Math.abs(e.ya) > 1e-4f || Math.abs(e.za) > 1e-4f) return false;
            if (item && (e instanceof FusedBomb || e instanceof QuestItem || e instanceof Missile)) return false;
            if (barrel && (((Breakable) e).hp <= 0 || ((Breakable) e).shakeTimer > 0f)) return false;
            Array<Entity> with = e.getAttached();
            if (with != null) for (int i = 0; i < with.size; i++) if (with.get(i) instanceof com.interrupt.dungeoneer.entities.Fire) return false;
        }
        resting++;
        return true;
    }

    /** Works it out for the eye (in the whole map) on floor own, and the player's own room besides (they may be watching another player). */
    static void look(Layout layout, Level level, Player player, int own, float eyeX, float eyeY) {
        known = false;
        if (!Settings.CASTLE.equals(layout.kind) || own < 0) return;
        if (of != layout || in != level) {
            of = null;
            Ways w = Ways.now();
            plan = w == null ? null : w.castle();
            if (plan == null) return;
            read(layout, level);
            of = layout;
            in = level;
        }
        for (int k = 0; k < plan.floors; k++) {
            Arrays.fill(seen[k], false);
            Arrays.fill(near[k], false);
        }
        float x = eyeX - layout.originX[own], y = eyeY - layout.originY[own];
        List<Integer> from = at(own, x, y);
        if (from.isEmpty()) return;   // in a wall: everything
        for (int q : from) follow(own, q, -1, x, y, 0, 0, Double.NaN);
        for (int step = -1; step <= 1; step += 2) {
            for (int k = own; k + step >= 0 && k + step < plan.floors; k += step) {
                boolean any = false;
                for (int[] o : openings.get(Math.min(k, k + step))) {
                    int here = step > 0 ? o[0] : o[1], there = step > 0 ? o[1] : o[0];
                    if (!seen[k][here]) continue;
                    seen[k + step][there] = any = true;
                }
                if (!any) break;
                for (int i = 0; i < (k == own ? CastlePlan.SEEN_DOORS : 1); i++) spread(k + step, seen[k + step], seen[k + step].clone(), false);
            }
        }
        roomsSeen = 0;
        for (int k = 0; k < plan.floors; k++) {
            for (boolean b : seen[k]) if (b) roomsSeen++;
            System.arraycopy(seen[k], 0, near[k], 0, near[k].length);
        }
        int k = layout.floorAt(player.x, player.y);
        if (k >= 0) for (int q : at(k, player.x - layout.originX[k], player.y - layout.originY[k])) near[k][q] = true;
        for (k = 0; k < plan.floors; k++) {
            spread(k, near[k], near[k].clone(), true);
            if (!Arrays.equals(seen[k], seenBefore[k])) {
                paint(k, seen[k], squares[k]);
                System.arraycopy(seen[k], 0, seenBefore[k], 0, seen[k].length);
                Arrays.fill(pieces[k], false);
                for (int i = 0; i < squares[k].length; i++) if (squares[k][i]) pieces[k][i % plan.part / 17 + i / plan.part / 17 * across()] = true;
            }
            if (!Arrays.equals(near[k], nearBefore[k])) {
                paint(k, near[k], nearSquares[k]);
                System.arraycopy(near[k], 0, nearBefore[k], 0, near[k].length);
            }
        }
        known = true;
    }

    /** The level's doors by the plan's doorways, and which rooms open into the floor below. */
    private static void read(Layout layout, Level level) {
        int n = plan.floors;
        ways = new ArrayList<List<List<Integer>>>();
        openings = new ArrayList<List<int[]>>();
        hung = new Door[n][];
        solid = new boolean[n][];
        seen = new boolean[n][];
        near = new boolean[n][];
        seenBefore = new boolean[n][];
        nearBefore = new boolean[n][];
        squares = new boolean[n][plan.part * plan.part];
        nearSquares = new boolean[n][plan.part * plan.part];
        pieces = new boolean[n][across() * across()];
        for (CastlePlan.Floor f : plan.floor) {
            int k = f.index, rooms = f.rooms.size();
            seen[k] = new boolean[rooms];
            near[k] = new boolean[rooms];
            seenBefore[k] = new boolean[rooms];
            nearBefore[k] = new boolean[rooms];
            hung[k] = new Door[f.doors.size()];
            solid[k] = new boolean[f.doors.size()];
            List<List<Integer>> of = new ArrayList<List<Integer>>();
            for (int i = 0; i < rooms; i++) of.add(new ArrayList<Integer>());
            for (int i = 0; i < f.doors.size(); i++) {
                of.get(f.doors.get(i).a).add(i);
                of.get(f.doors.get(i).b).add(i);
            }
            ways.add(of);
            List<int[]> open = new ArrayList<int[]>();
            for (int i = 0; k + 1 < n && i < f.room.length; i++) {
                int x = i % plan.part, y = i / plan.part, a = f.room[i], b = plan.floor[k + 1].room[i];
                if (a < 0 || b < 0 || plan.stairs[k].level(x, y) < 0 && !plan.hole(k, x, y)) continue;
                boolean had = false;
                for (int[] o : open) had |= o[0] == a && o[1] == b;
                if (!had) open.add(new int[] {a, b});
            }
            openings.add(open);
        }
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!(e instanceof Door)) continue;
            Door d = (Door) e;
            float x = d.startLoc == null ? d.x : d.startLoc.x, y = d.startLoc == null ? d.y : d.startLoc.y;   // one that slid open stands to the side
            int k = layout.floorAt(x, y);
            if (k < 0) continue;
            List<CastlePlan.Door> doors = plan.floor[k].doors;
            for (int j = 0; j < doors.size(); j++) {
                if (doors.get(j).what == CastlePlan.ARCH || !doors.get(j).at((int) x - layout.originX[k], (int) y - layout.originY[k])) continue;
                hung[k][j] = d;
                Tile t = level.getTileOrNull((int) x, (int) y);
                solid[k][j] = SOLID.contains(d.doorMesh) && t != null && t.ceilHeight - t.floorHeight < 1.02f;
            }
        }
    }

    private static boolean shut(int k, int way) {
        Door d = hung[k][way];
        return d != null && solid[k][way] && d.isActive && !d.hidden && (d.doorState == Door.DoorState.CLOSED || d.doorState == Door.DoorState.STUCK);
    }

    /** The room at a local place, or the two a doorway there joins, or those beside a wall there. */
    private static List<Integer> at(int k, float px, float py) {
        List<Integer> out = new ArrayList<Integer>(2);
        int x = (int) Math.floor(px), y = (int) Math.floor(py);
        if (x < 1 || y < 1 || x >= plan.part - 1 || y >= plan.part - 1) return out;
        CastlePlan.Floor f = plan.floor[k];
        if (f.room[plan.at(x, y)] >= 0) {
            out.add(f.room[plan.at(x, y)]);
            return out;
        }
        CastlePlan.Door d = plan.doorAt(f, x, y);
        if (d != null) {
            out.add(d.a);
            out.add(d.b);
            return out;
        }
        for (int b = -1; b <= 1; b++) {
            for (int a = -1; a <= 1; a++) {
                int q = f.room[plan.at(x + a, y + b)];
                if (q >= 0 && !out.contains(q)) out.add(q);
            }
        }
        return out;
    }

    /** Rooms joined by a doorway to those in `from` put in `to`; through shut doors as well, or not. */
    private static void spread(int k, boolean[] to, boolean[] from, boolean shutToo) {
        List<CastlePlan.Door> doors = plan.floor[k].doors;
        for (int i = 0; i < doors.size(); i++) {
            CastlePlan.Door d = doors.get(i);
            if (from[d.a] != from[d.b] && (shutToo || !shut(k, i))) to[d.a] = to[d.b] = true;
        }
    }

    /**
     * A room seen from (x, y) through all angles within `half` of `mid` (all round if mid is not a number), and what is
     * seen on through its doorways, but not the one it is seen through (came).
     */
    private static void follow(int k, int room, int came, float x, float y, int deep, double half, double mid) {
        seen[k][room] = true;
        if (deep >= DEEPEST) return;
        CastlePlan.Floor f = plan.floor[k];
        for (int i : ways.get(k).get(room)) {
            if (i == came || shut(k, i)) continue;
            CastlePlan.Door d = f.doors.get(i);
            int to = d.a == room ? d.b : d.a;
            int wide = d.what == CastlePlan.ARCH ? 2 : 1;
            float x1 = d.x + (d.dy != 0 ? wide : 1), y1 = d.y + (d.dx != 0 ? wide : 1);
            if (x >= d.x - 0.3f && y >= d.y - 0.3f && x <= x1 + 0.3f && y <= y1 + 0.3f) {   // stood in it, or at its edge
                if (deep == 0) follow(k, to, i, x, y, 1, 0, Double.NaN);
                continue;
            }
            // Through both of its faces, the nearer and the further.
            double lo = Double.isNaN(mid) ? -Math.PI : -half, hi = -lo, about = Double.isNaN(mid) ? Math.atan2((d.y + y1) / 2 - y, (d.x + x1) / 2 - x) : mid;
            for (int face = 0; face < 2 && lo < hi; face++) {
                double a = d.dx != 0 ? Math.atan2(d.y - y, (face == 0 ? d.x : x1) - x) : Math.atan2((face == 0 ? d.y : y1) - y, d.x - x);
                double b = d.dx != 0 ? Math.atan2(y1 - y, (face == 0 ? d.x : x1) - x) : Math.atan2((face == 0 ? d.y : y1) - y, x1 - x);
                double wideAs = turn(b - a), centre = turn(a + wideAs / 2 - about);
                lo = Math.max(lo, centre - Math.abs(wideAs) / 2 - SPARE);
                hi = Math.min(hi, centre + Math.abs(wideAs) / 2 + SPARE);
            }
            if (lo < hi) follow(k, to, i, x, y, deep + 1, (hi - lo) / 2, about + (lo + hi) / 2);
        }
    }

    /** An angle from -half a turn to half a turn. */
    private static double turn(double a) {
        return a - 2 * Math.PI * Math.floor((a + Math.PI) / (2 * Math.PI));
    }

    /** The squares of the rooms chosen, and of the walls and doorways round them. */
    private static void paint(int k, boolean[] rooms, boolean[] out) {
        Arrays.fill(out, false);
        CastlePlan.Floor f = plan.floor[k];
        for (CastlePlan.Room q : f.rooms) {
            if (!rooms[q.id]) continue;
            for (int y = q.y0 - 1; y <= q.y1 + 1; y++) for (int x = q.x0 - 1; x <= q.x1 + 1; x++) if (x >= 0 && y >= 0 && x < plan.part && y < plan.part) out[plan.at(x, y)] = true;
        }
    }
}
