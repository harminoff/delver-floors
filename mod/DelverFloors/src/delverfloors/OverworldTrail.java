package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The trail to the hermit's camp: a way of its own from one of the town's gates, the one on the camp's side, to the fire.
 * (The first one left a road wherever the way to the camp last left one, which could be a long way from the town and the
 * wrong side of the camp.) It keeps off the roads, and nobody but the hermit has walked it for years: worn earth showing
 * through the grass, a patch to each square or two, planks where it crosses water, nothing growing on it. A signpost
 * stands where it begins, outside the gate. The elder, the notices, the signpost and the hermit all speak of what is
 * there: their words are made from the trail's record.
 *
 * Its record is a hidden trigger of its own (TRAIL), saved with the outdoor level:
 *
 *   trail 1|x|y|gate|squares      the signpost's square, the gate it begins at (north, east, south, west), how long
 *   x,y x,y ...                   every square of it, from the signpost to the fire
 */
final class OverworldTrail {
    static final String TRAIL = "dfo-trail", POST = "dfo-signpost";

    private OverworldTrail() {
    }

    static final class Record {
        int x, y;
        String gate = "";
        final List<int[]> squares = new ArrayList<int[]>();
    }

    /** The town's gates: what each is called, and which way it lies from the middle of the square. */
    private static final String[] GATES = {"north", "east", "south", "west"};
    private static final int[][] OUT = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /** The way to a place from the town's gate that has the shortest one, square by square; the gate written in the record, if one is given. */
    static List<Integer> way(OverworldLand l, int cx, int cy, Record r) {
        int n = l.N, far = OverworldTown.STREET + 1;
        // A square on a road or within two of one: the trail keeps off them.
        boolean[] byRoad = new boolean[n * n];
        for (int y = 2; y < n - 2; y++) for (int x = 2; x < n - 2; x++) {
            byte b = l.biome[l.sq(x, y)];
            if (b == OverworldLand.ROAD || b == OverworldLand.TOWN) for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) byRoad[l.sq(x + dx, y + dy)] = true;
        }
        List<Integer> path = new ArrayList<Integer>();
        for (int k = 0; k < 4; k++) {
            List<Integer> way = l.route(l.townX + OUT[k][0] * far, l.townY + OUT[k][1] * far, cx, cy, false, byRoad);
            if (way.size() <= 2 || path.size() > 2 && way.size() >= path.size()) continue;
            path = way;
            if (r != null) r.gate = GATES[k];
        }
        return path;
    }

    /** With the land, after the camp's ground has been laid: the trail to the camp's middle square. How long it is; 0 where no way was found. */
    static int make(OverworldLand l, int cx, int cy) {
        int n = l.N;
        Record r = new Record();
        List<Integer> path = way(l, cx, cy, r);
        if (path.size() <= 2) {
            Main.log("the hermit's trail: no way to the camp");
            return 0;
        }
        // It begins where it leaves the street, or the road that goes out by the same gate.
        int from = 0;
        while (from + 3 < path.size() && (l.biome[path.get(from)] == OverworldLand.ROAD || l.biome[path.get(from)] == OverworldLand.TOWN)) from++;
        if (from > 0) from--;
        l.bridge(path.subList(from, path.size()));
        for (int k = from + 1; k < path.size(); k++) {
            int i = path.get(k), p = path.get(k - 1), x = i % n, y = i / n, px = p % n, py = p / n;
            // Corner to corner it would look broken: the square beside filled in, the one nearer in height.
            if (x != px && y != py) {
                float h = l.mean(px, py);
                boolean one = Math.abs(l.mean(x, py) - h) <= Math.abs(l.mean(px, y) - h);
                pave(l, r, one ? x : px, one ? py : y);
            }
            pave(l, r, x, y);
        }
        for (int k = 0; k < r.squares.size(); k++) wear(l, r, k);
        for (int[] s : r.squares) if (!road(l.biome[l.sq(s[0], s[1])])) l.track[l.sq(s[0], s[1])] = true;
        int at = path.get(from), next = path.get(from + 1), to = path.get(Math.min(path.size() - 1, from + 5));
        int[] p = post(l, at % n, at / n, next % n, next / n, to % n, to / n);
        if (p != null) {
            r.x = p[0];
            r.y = p[1];
        } else Main.log("the hermit's trail: no room for its signpost");
        Trigger t = new Trigger();
        t.id = TRAIL;
        t.triggersId = null;
        t.hidden = true;
        t.isSolid = false;
        t.collision.set(0.01f, 0.01f, 0.01f);
        t.x = l.townX + 0.5f;
        t.y = l.townY + 0.5f;
        t.z = l.townGround - 50f;
        StringBuilder out = new StringBuilder("trail 1|").append(r.x).append('|').append(r.y).append('|').append(r.gate).append('|').append(r.squares.size()).append('\n');
        for (int[] s : r.squares) out.append(s[0]).append(',').append(s[1]).append(' ');
        t.triggerValue = out.toString().trim();
        l.level.entities.add(t);
        Main.log(String.format(Locale.ROOT, "the hermit's trail: %d squares from the %s gate, leaving it at (%d, %d)", r.squares.size(), r.gate, at % n, at / n));
        return r.squares.size();
    }

    private static void pave(OverworldLand l, Record r, int x, int y) {
        int i = l.sq(x, y);
        byte b = l.biome[i];
        r.squares.add(new int[] {x, y});
        if (road(b)) return;   // where it crosses a road, or goes over the river by a road's bridge, the road is the trail
        l.clean[i] = true;
        l.blocked[i] = true;   // nothing is put on it after
        if (b != OverworldLand.WATER) l.trackSquares++;
    }

    private static boolean road(byte b) {
        return b == OverworldLand.ROAD || b == OverworldLand.TOWN || b == OverworldLand.BUILT;
    }

    /** The game's pictures of grass with bare earth at its corner, from most earth to least, and of bare earth. */
    private static final int[] WORN = {41, 45, 49};
    private static final int EARTH = 48, STONY = 1;

    /** One square of the trail as it looks: grass worn through at one corner, here and there bare, and on rock or sand earth on every other square. */
    private static void wear(OverworldLand l, Record r, int k) {
        int x = r.squares.get(k)[0], y = r.squares.get(k)[1], i = l.sq(x, y);
        byte b = l.biome[i];
        Tile t = l.level.tiles[i];
        // Over water it is planks (OverworldLand.bridge); a road is as it is, but the town's own grass is worn like any other.
        if (b == OverworldLand.WATER || road(b) && t.floorTex != 27 && t.floorTex != 40 && t.floorTex != 44) return;
        float roll = l.roll(x, y, 420);
        if (b == OverworldLand.HIGH || b == OverworldLand.SHORE || b == OverworldLand.ASH) {
            if (k % 2 == 0 || roll < 0.25f) t.floorTex = (byte) (b == OverworldLand.ASH ? STONY : EARTH);
            return;
        }
        if (roll < 0.09f) {
            t.floorTex = (byte) EARTH;
            return;
        }
        t.floorTex = (byte) WORN[roll < 0.42f ? 0 : roll < 0.75f ? 1 : 2];
        t.floorTexRot = (byte) (l.roll(x, y, 421) * 4f);
    }

    /** A signpost beside the first square of the trail, its board pointing along it. Its square; null with nowhere for it. */
    private static int[] post(OverworldLand l, int rx, int ry, int x, int y, int tx, int ty) {
        int[] best = null;
        double least = Double.MAX_VALUE;
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int px = x + dx, py = y + dy;
            if (!l.inside(px, py, 2)) continue;
            int i = l.sq(px, py);
            byte b = l.biome[i];
            if (l.blocked[i] || l.track[i] || l.wet(px, py) || b == OverworldLand.ROAD || b == OverworldLand.TOWN || b == OverworldLand.BUILT || b == OverworldLand.WATER || !l.sameStep(i, l.sq(x, y))) continue;
            // Near both the road and the trail, and not off up a bank.
            double score = Math.hypot(px - x, py - y) + Math.hypot(px - rx, py - ry) + 3 * Math.abs(l.mean(px, py) - l.mean(rx, ry));
            // Not before a cave's mouth if there is anywhere else: it would seem to be the cave it names.
            for (Overworld.Entrance e : l.o.entrances) if (Math.abs(px - e.x) <= 3 && py >= e.y && py <= e.y + 8) score += 8;
            if (score >= least) continue;
            least = score;
            best = new int[] {px, py};
        }
        if (best == null) return null;
        float mx = best[0] + 0.5f, my = best[1] + 0.5f, g = l.level.tiles[l.sq(best[0], best[1])].getFloorHeight(mx, my);
        Model m = OverworldDoors.shape("signpost.obj", mx, my, g + 0.46f, (float) Math.toDegrees(Math.atan2(-(ty - best[1]), tx - best[0])), false);
        m.isSolid = true;
        m.canStepUpOn = false;
        m.collision.set(0.08f, 0.08f, 1.3f);
        l.level.static_entities.add(m);
        Trigger read = new Trigger();
        read.id = POST;
        read.triggerType = Trigger.TriggerType.USE;
        read.useVerb = "Read the signpost";
        read.triggersId = null;
        read.triggerResets = true;
        read.triggerResetTime = 0.4f;
        read.hidden = true;
        read.isSolid = false;
        read.collision.set(0.35f, 0.35f, 1.3f);
        read.x = mx;
        read.y = my;
        read.z = g + 0.5f;
        l.level.entities.add(read);
        l.blocked[l.sq(best[0], best[1])] = true;
        l.clean[l.sq(best[0], best[1])] = true;
        l.props++;
        return best;
    }

    // ---- in the level

    private static Level readIn;
    private static Record read;

    static Record record(Level level) {
        if (readIn == level) return read;
        readIn = level;
        read = null;
        if (level != null) for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!(e instanceof Trigger) || !TRAIL.equals(e.id)) continue;
            String[] lines = String.valueOf(((Trigger) e).triggerValue).split("\n");
            String[] p = lines[0].split("\\|");
            Record r = new Record();
            r.x = Main.number(p[1], 0);
            r.y = Main.number(p[2], 0);
            r.gate = p[3];
            if (lines.length > 1) for (String s : lines[1].trim().split(" ")) {
                String[] c = s.split(",");
                if (c.length == 2) r.squares.add(new int[] {Main.number(c[0], 0), Main.number(c[1], 0)});
            }
            read = r;
        }
        return read;
    }

    /**
     * How to go to the hermit, in words of what is there: "There is a signpost outside the north gate, and a path from it,
     * or what is left of one."; with no trail, that there is none.
     */
    static String directions(Level level, float townX, float townY) {
        Record r = record(level);
        if (r == null || r.x == 0) return "No path goes there, so keep to that heading and look for smoke.";
        return "There is a signpost outside the " + r.gate + " gate, and a path from it, or what is left of one. You will hardly see it. Look for bare earth in the grass, and where you lose it, go on the way it was going.";
    }

    /** What the signpost says. */
    static List<String> sign(Game g) {
        List<String> said = new ArrayList<String>();
        OverworldBoard.Record b = OverworldBoard.record(g.level);
        Record r = record(g.level);
        said.add("An old board, the letters cut deep: THE HERMIT.");
        if (r != null && b != null && b.hermit != null) said.add("The trail goes off to the " + OverworldQuests.way(Main.number(b.hermit[0], 0) + 0.5f - g.player.x, Main.number(b.hermit[1], 0) + 0.5f - g.player.y) + ". Under it somebody has scratched: knock first.");
        return said;
    }

    /**
     * For the tasks on screen, while a parcel is carried to the hermit: how far off the signpost is until it is come to,
     * then whether the player is on the path, or how far off it they have strayed: it is easily lost.
     */
    static String hint(Game g) {
        Record r = record(g.level);
        if (r == null || r.x == 0) return "";
        int[] near = null;
        double least = Double.MAX_VALUE;
        for (int[] s : r.squares) {
            double d = Math.hypot(s[0] + 0.5f - g.player.x, s[1] + 0.5f - g.player.y);
            if (d >= least) continue;
            least = d;
            near = s;
        }
        if (least < 2.2) return " You are on the path to the hermit.";
        double d = Math.hypot(r.x + 0.5f - g.player.x, r.y + 0.5f - g.player.y);
        if (d <= least + 6 && d <= 45) return " The signpost is " + OverworldFinish.off(g.player, r.x + 0.5f, r.y + 0.5f) + ".";
        return near == null || least > 30 ? "" : " The path is " + OverworldFinish.off(g.player, near[0] + 0.5f, near[1] + 0.5f) + ".";
    }

    /** Whether a square of the trail is seen as one: worn, bare, or planked over water. */
    private static boolean shown(Tile t) {
        if (t == null) return false;
        for (int w : WORN) if (t.floorTex == w) return true;
        return t.floorTex == EARTH || t.floorTex == STONY || t.floorTex == 3;
    }

    private static boolean paved(Level level, int x, int y) {
        Tile t = level.getTileOrNull(x, y);
        return t != null && (t.floorTex == 48 || t.floorTex == 2 || t.floorTex == 22 || t.floorTex == 3);
    }

    /** Whether the trail is whole: each square beside the last, walked to from the town, and to be seen, if barely (or planks over water). What is wrong, or "". */
    static String wrong(Level level, OverworldReach walk) {
        Record r = record(level);
        if (r == null) return "no trail";
        if (r.x == 0) return "no signpost";
        String where = "", bare = "";
        int gaps = 0, lost = 0, hidden = 0, unseen = 0;
        for (int k = 0; k < r.squares.size(); k++) {
            int[] s = r.squares.get(k), p = r.squares.get(Math.max(0, k - 1));
            if (Math.abs(s[0] - p[0]) + Math.abs(s[1] - p[1]) > 1) {
                gaps++;
                where += " (" + p[0] + ", " + p[1] + ") to (" + s[0] + ", " + s[1] + ")";
            }
            Tile t = level.getTileOrNull(s[0], s[1]);
            // A square of it here and there shows nothing, never three together: it would be lost there.
            unseen = shown(t) || paved(level, s[0], s[1]) ? 0 : unseen + 1;
            if (unseen > 2) {
                hidden++;
                bare += " (" + s[0] + ", " + s[1] + ": " + (t == null ? "rock" : t.floorTex) + ")";
            }
            if (t != null && !walk.near(s[0] + 0.5f, s[1] + 0.5f, t.getFloorHeight(s[0] + 0.5f, s[1] + 0.5f), 0.9f)) lost++;
        }
        return gaps + lost + hidden == 0 ? "" : gaps + " gaps" + where + ", " + lost + " squares not walked to, " + hidden + " not shown" + bare;
    }
}
