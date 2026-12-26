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
 * The trail to the hermit's camp. The elder said to follow the road to the hermit, and no road went there. Now a trail does:
 * it leaves the road (or the town, where no road goes that way) at a signpost and runs unbroken to the fire, a square
 * wide, nothing growing on it, planks over the water it crosses. The elder, the notices, the signpost and the hermit all
 * speak of what is there: their words are made from the trail's record.
 *
 * Its record is a hidden trigger of its own (TRAIL), saved with the outdoor level:
 *
 *   trail 1|x|y|road|squares      the signpost's square, whether it stands by a road (1) or at the town's edge (0), how long
 *   x,y x,y ...                   every square of it, from the signpost to the fire
 */
final class OverworldTrail {
    static final String TRAIL = "dfo-trail", POST = "dfo-signpost";

    private OverworldTrail() {
    }

    static final class Record {
        int x, y;
        boolean road;
        final List<int[]> squares = new ArrayList<int[]>();
    }

    /** With the land, after the camp's ground has been laid: the trail to the camp's middle square. How long it is; 0 where no way was found. */
    static int make(OverworldLand l, int cx, int cy) {
        int n = l.N;
        List<Integer> path = l.route(l.townX, l.townY + 6, cx, cy, true);
        // Every road leads back to the town, so the trail begins where the way to the camp last leaves one.
        int from = -1;
        for (int k = 0; k < path.size(); k++) {
            byte b = l.biome[path.get(k)];
            if (b == OverworldLand.ROAD || b == OverworldLand.TOWN) from = k;
        }
        if (from < 0 || from + 2 >= path.size()) {
            Main.log("the hermit's trail: no way to the camp");
            return 0;
        }
        Record r = new Record();
        r.road = l.biome[path.get(from)] == OverworldLand.ROAD;
        l.bridge(path.subList(from, path.size()));
        List<Integer> posts = new ArrayList<Integer>();
        posts.add(from);
        for (int k = from + 1; k < path.size(); k++) {
            int i = path.get(k), p = path.get(k - 1), x = i % n, y = i / n, px = p % n, py = p / n;
            // It leaves an older track (the one up to the castle's hill): a signpost there too.
            if (k > from + 1 && l.track[p] && !l.track[i]) posts.add(k - 1);
            // Corner to corner it would look broken: the square beside filled in, the one nearer in height.
            if (x != px && y != py) {
                float h = l.mean(px, py);
                boolean one = Math.abs(l.mean(x, py) - h) <= Math.abs(l.mean(px, y) - h);
                pave(l, r, one ? x : px, one ? py : y);
            }
            pave(l, r, x, y);
        }
        for (int[] s : r.squares) l.track[l.sq(s[0], s[1])] = true;
        for (int k = 0; k < posts.size(); k++) {
            int at = posts.get(k), to = path.get(Math.min(path.size() - 1, at + 5));
            int[] p = post(l, path.get(at) % n, path.get(at) / n, path.get(at + 1) % n, path.get(at + 1) / n, to % n, to / n);
            if (p != null && k == 0) {
                r.x = p[0];
                r.y = p[1];
            }
            if (p == null && k == 0) Main.log("the hermit's trail: no room for its signpost");
        }
        Trigger t = new Trigger();
        t.id = TRAIL;
        t.triggersId = null;
        t.hidden = true;
        t.isSolid = false;
        t.collision.set(0.01f, 0.01f, 0.01f);
        t.x = l.townX + 0.5f;
        t.y = l.townY + 0.5f;
        t.z = l.townGround - 50f;
        StringBuilder out = new StringBuilder("trail 1|").append(r.x).append('|').append(r.y).append('|').append(r.road ? 1 : 0).append('|').append(r.squares.size()).append('\n');
        for (int[] s : r.squares) out.append(s[0]).append(',').append(s[1]).append(' ');
        t.triggerValue = out.toString().trim();
        l.level.entities.add(t);
        Main.log(String.format(Locale.ROOT, "the hermit's trail: %d squares from %s at (%d, %d), %d signposts, the way there %d squares in all", r.squares.size(), r.road ? "the road" : "the town's edge", path.get(from) % n, path.get(from) / n, posts.size(), path.size()));
        return r.squares.size();
    }

    private static void pave(OverworldLand l, Record r, int x, int y) {
        int i = l.sq(x, y);
        byte b = l.biome[i];
        if (b == OverworldLand.ROAD || b == OverworldLand.TOWN || b == OverworldLand.BUILT) return;
        r.squares.add(new int[] {x, y});
        l.clean[i] = true;
        l.blocked[i] = true;   // nothing is put on it after
        if (b == OverworldLand.WATER) return;   // planks (OverworldLand.bridge)
        l.level.tiles[i].floorTex = 48;
        l.trackSquares++;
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
            r.road = "1".equals(p[3]);
            if (lines.length > 1) for (String s : lines[1].trim().split(" ")) {
                String[] c = s.split(",");
                if (c.length == 2) r.squares.add(new int[] {Main.number(c[0], 0), Main.number(c[1], 0)});
            }
            read = r;
        }
        return read;
    }

    /**
     * How to go to the hermit, in words of what is there: "There is a signpost by the road, to the east of the town. Take the
     * trail there: it goes all the way to the fire."; with no trail, that there is none.
     */
    static String directions(Level level, float townX, float townY) {
        Record r = record(level);
        if (r == null || r.x == 0) return "No path goes there, so keep to that heading and look for the light of the fire.";
        String way = OverworldQuests.way(r.x + 0.5f - townX, r.y + 0.5f - townY);
        return (r.road ? "Look for the signpost by the road, to the " + way + " of the town" : "A signpost stands at the edge of the town, to the " + way) + ". A trail starts there, and goes all the way to the fire.";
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

    /** For the tasks on screen, while a parcel is carried to the hermit: whether the player is on the trail, or how far off its signpost is. */
    static String hint(Game g) {
        Record r = record(g.level);
        if (r == null || r.x == 0) return "";
        for (int[] s : r.squares) if (Math.abs(s[0] + 0.5f - g.player.x) < 1.6f && Math.abs(s[1] + 0.5f - g.player.y) < 1.6f) return " You are on the trail to the hermit.";
        double d = Math.hypot(r.x + 0.5f - g.player.x, r.y + 0.5f - g.player.y);
        return d > 45 ? "" : " The signpost is " + OverworldFinish.off(g.player, r.x + 0.5f, r.y + 0.5f) + ".";
    }

    private static boolean paved(Level level, int x, int y) {
        Tile t = level.getTileOrNull(x, y);
        return t != null && (t.floorTex == 48 || t.floorTex == 2 || t.floorTex == 22);
    }

    /** Whether the trail is whole: each square beside the last, walked to from the town, and shown as a trail (or planks over water). What is wrong, or "". */
    static String wrong(Level level, OverworldReach walk) {
        Record r = record(level);
        if (r == null) return "no trail";
        if (r.x == 0) return "no signpost";
        int gaps = 0, lost = 0, hidden = 0;
        for (int k = 0; k < r.squares.size(); k++) {
            int[] s = r.squares.get(k), p = r.squares.get(Math.max(0, k - 1));
            // (Where it brushes the corner of a road, the road is the trail there.)
            boolean corner = Math.abs(s[0] - p[0]) == 1 && Math.abs(s[1] - p[1]) == 1 && (paved(level, s[0], p[1]) || paved(level, p[0], s[1]));
            if (Math.abs(s[0] - p[0]) + Math.abs(s[1] - p[1]) > 1 && !corner) gaps++;
            Tile t = level.getTileOrNull(s[0], s[1]);
            if (t == null || t.floorTex != 48 && t.floorTex != 3) hidden++;
            if (t != null && !walk.near(s[0] + 0.5f, s[1] + 0.5f, t.getFloorHeight(s[0] + 0.5f, s[1] + 0.5f), 0.9f)) lost++;
        }
        return gaps + lost + hidden == 0 ? "" : gaps + " gaps, " + lost + " squares not walked to, " + hidden + " not shown";
    }
}
