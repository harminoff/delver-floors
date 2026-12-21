package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.ExitTile;
import com.interrupt.dungeoneer.tiles.Tile;
import com.badlogic.gdx.utils.Array;

import java.util.ArrayList;
import java.util.List;

/**
 * The checks any level with a goal must pass, whatever its style (/goal): by the same walk as the pit's checks
 * (PitTests.reach), that the orb and the way out are walked to and back, that every floor is got to and left, and that
 * the squares two floors share (stairs, wells) are the same in both floors' parts.
 */
final class GoalTests {
    private GoalTests() {
    }

    static String check(Game game) {
        return check(game, -1);
    }

    /** With only, the squares not walked are listed on that floor alone (-1: any). */
    static String check(Game game, int only) {
        Goal g = Goal.now();
        if (g == null) return "{\"error\":\"the level has no goal\"}";
        Layout l = Layout.now;
        Level level = game.level;
        int floors = l.floors, W = level.width;
        Maze maze = Settings.MAZE.equals(l.kind) && l.settings.maze < 6 ? Maze.plan(l.settings) : null;
        int inPieces = 0, inWells = 0;
        MazeLayers layers = Settings.MAZE.equals(l.kind) && l.settings.maze >= 6 ? MazeLayers.plan(l.settings) : null;
        CastlePlan castle = Settings.CASTLE.equals(l.kind) ? CastlePlan.plan(l.settings) : null;
        PitTests.Reach r = PitTests.reach(l, g.fromFloor, g.fromX, g.fromY, level);
        if (r.start < 0) return "{\"error\":\"where the goal is got to from is not a square to stand on\"}";
        int k = l.floorAt(game.player.x, game.player.y);
        PitTests.Reach p = PitTests.reach(l, k, game.player.x - l.originX[k], game.player.y - l.originY[k], level);
        int[] nodes = new int[floors], walked = new int[floors], got = new int[floors], stuck = new int[floors], items = new int[floors], itemsShut = new int[floors];
        List<String> stuckAt = new ArrayList<String>(), shutAt = new ArrayList<String>(), notWalkedAt = new ArrayList<String>();
        for (int i = 0; i < r.n; i++) {
            if (!r.isNode[i]) continue;
            int f = l.floorAt(i % W + 0.5f, i / W + 0.5f);
            nodes[f]++;
            if (r.walkReach[i] && r.walkBack[i]) walked[f]++;
            else if (inPiece(maze, layers, castle, l, f, i % W, i / W)) inPieces++;   // a ledge or a pool of the game's own rooms, as it made them
            else if (inWell(layers, l, f, i % W, i / W)) inWells++;   // a well's room under its top: fallen into, never walked up from
            // And what is got to only by falling, a well's or a hole's, and is not a trap: a dead end off a well's room's door.
            else if (layers != null && r.reach[i] && r.back[i] && !r.walkReach[i]) inWells++;
            else if (notWalkedAt.size() < (only < 0 ? 20 : 60) && (only < 0 || only == f)) notWalkedAt.add(at(l, f, i % W, i / W));
            if (p.start >= 0 && p.reach[i]) {
                got[f]++;
                // Got to, with no way on to the way out.
                if (!r.backJumping[i]) {
                    stuck[f]++;
                    if (stuckAt.size() < 20) stuckAt.add(at(l, f, i % W, i / W));
                }
            }
        }
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (!(e instanceof Item) || !e.isActive) continue;
                int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
                if (x < 0 || y < 0 || x >= W || y >= level.height) continue;
                int f = l.floorAt(e.x, e.y);
                items[f]++;
                // In reach: on a square got to, or beside one (a thing on a shelf or a table).
                boolean near = false;
                for (int b = -1; b <= 1; b++) for (int a = -1; a <= 1; a++) {
                    int c = r.at(x + a + 0.5f, y + b + 0.5f);
                    near |= c >= 0 && p.start >= 0 && p.reachJumping[c];
                }
                if (!near && !inPiece(maze, layers, castle, l, f, x, y)) {
                    itemsShut[f]++;
                    if (shutAt.size() < 20) shutAt.add(at(l, f, x, y) + " " + e.getClass().getSimpleName());
                }
            }
        }
        // The squares floors share: the same heights on both sides of a crossing, at every square of every link.
        // A floor and its upper part (Maze, Settings.maze 4): the same squares but for the decks (over the lower part's
        // ground, or its rock) and the caverns (drawn whole from the lower part).
        int shared = 0, differ = 0, storeySquares = 0, storeyDiffer = 0;
        boolean layered = Settings.MAZE.equals(l.kind) && l.settings.maze >= 6;
        List<String> differAt = new ArrayList<String>();
        for (int u = 0; u + 1 < floors; u++) {
            boolean storey = l.anywhere != null && u < l.anywhere.length && l.anywhere[u];
            for (int y = 0; y < Math.min(l.depth[u], l.depth[u + 1]); y++) {
                for (int x = 0; x < Math.min(l.width[u], l.width[u + 1]); x++) {
                    Tile a = level.getTileOrNull(l.originX[u] + x, l.originY[u] + y), b = level.getTileOrNull(l.originX[u + 1] + x, l.originY[u + 1] + y);
                    if (storey) {
                        if (a == null || b == null || a.floorHeight > b.ceilHeight - 0.01f || b.renderSolid && !a.renderSolid) continue;
                        storeySquares++;
                        if (a.renderSolid != b.renderSolid || Math.abs(a.floorHeight - b.floorHeight) > 0.01f || Math.abs(a.ceilHeight - b.ceilHeight) > 0.01f
                                || a.floorTex != b.floorTex || a.ceilTex != b.ceilTex || a.wallTex != b.wallTex) {
                            storeyDiffer++;
                            if (differAt.size() < 20) differAt.add(at(l, u, l.originX[u] + x, l.originY[u] + y) + " (upper part)");
                        }
                        continue;
                    }
                    if (!l.mayCross(u, x + 0.5f, y + 0.5f)) continue;
                    // A maze in thin layers (Settings.maze 6) crosses anywhere: a square is shared where both parts have
                    // it open and their spaces meet (one space, cut to two bands); a passage over another is not.
                    if (layered && (a == null || b == null || a.renderSolid || b.renderSolid || a.floorHeight >= b.ceilHeight || b.floorHeight >= a.ceilHeight)) continue;
                    shared++;
                    boolean same = a != null && b != null && a.renderSolid == b.renderSolid && Math.abs(a.floorHeight - b.floorHeight) < 0.01f && Math.abs(a.ceilHeight - b.ceilHeight) < 0.01f
                            && a.floorTex == b.floorTex && a.ceilTex == b.ceilTex;
                    if (!same) {
                        differ++;
                        if (differAt.size() < 20) differAt.add(at(l, u, l.originX[u] + x, l.originY[u] + y));
                    }
                }
            }
        }
        Tile door = level.getTileOrNull(l.originX[g.exitFloor] + g.exitX, l.originY[g.exitFloor] + g.exitY);
        float ox = l.originX[g.orbFloor] + g.orbX + 0.5f, oy = l.originY[g.orbFloor] + g.orbY + 0.5f;
        float ex = l.originX[g.exitFloor] + g.standX + 0.5f, ey = l.originY[g.exitFloor] + g.standY + 0.5f;
        int orb = r.at(ox, oy);
        return "{\"kind\":" + DevServer.quote(l.kind) + ",\"floors\":" + floors + ",\"seed\":" + l.seed + ",\"size\":\"" + level.width + "x" + level.height + "\""
                + ",\"orb\":" + DevServer.quote(Layout.name(g.orbFloor) + " " + g.orbX + "," + g.orbY)
                + ",\"orbGotToFromPlayer\":" + (g.orbX >= 0 && orb >= 0 && p.start >= 0 && p.reach[orb]) + ",\"orbWalkedBothWays\":" + (g.orbX >= 0 && r.walkedBothWays(ox, oy))
                + ",\"exit\":" + DevServer.quote(Layout.name(g.exitFloor) + " " + g.exitX + "," + g.exitY) + ",\"exitIsDoor\":" + (door instanceof ExitTile)
                + ",\"exitWalkedBothWays\":" + (g.standX >= 0 && r.walkedBothWays(ex, ey))
                + ",\"squares\":" + ints(nodes) + ",\"walkedBothWays\":" + ints(walked) + ",\"notWalkedInTheGamesRooms\":" + inPieces + ",\"notWalkedInWells\":" + inWells + ",\"notWalkedAt\":" + strings(notWalkedAt)
                + ",\"gotToFromPlayer\":" + ints(got) + ",\"stuck\":" + ints(stuck) + ",\"stuckAt\":" + strings(stuckAt)
                + ",\"items\":" + ints(items) + ",\"itemsOutOfReach\":" + ints(itemsShut) + ",\"itemsOutOfReachAt\":" + strings(shutAt)
                + ",\"sharedSquares\":" + shared + ",\"sharedDiffer\":" + differ + ",\"storeySquares\":" + storeySquares + ",\"storeyDiffer\":" + storeyDiffer
                + ",\"sharedDifferAt\":" + strings(differAt) + "}";
    }

    /** Whether a square of a maze in layers is in a well's room with another of the well above it. */
    private static boolean inWell(MazeLayers m, Layout l, int f, int x, int y) {
        if (m == null) return false;
        int i = (x - l.originX[f] - MazeLayers.EDGE) / MazeLayers.CELL, j = (y - l.originY[f] - MazeLayers.EDGE) / MazeLayers.CELL;
        if (x - l.originX[f] < MazeLayers.EDGE || y - l.originY[f] < MazeLayers.EDGE || i >= m.n || j >= m.n) return false;
        int room = m.roomAt[f][j * m.n + i];
        return room >= 0 && m.wellAbove(room);
    }

    private static boolean inPiece(Maze maze, MazeLayers m, CastlePlan castle, Layout l, int f, int x, int y) {
        if (m != null) {
            // A maze in layers: a slot for one of the game's rooms or our caverns, on any of its layers.
            int i = (x - l.originX[f] - MazeLayers.EDGE) / MazeLayers.CELL, j = (y - l.originY[f] - MazeLayers.EDGE) / MazeLayers.CELL;
            if (x - l.originX[f] < MazeLayers.EDGE || y - l.originY[f] < MazeLayers.EDGE || i >= m.n || j >= m.n) return false;
            int room = m.roomAt[f][j * m.n + i];
            return room >= 0 && (m.rooms.get(room).what == MazeLayers.PIECE || m.rooms.get(room).what == MazeLayers.CAVERN);
        }
        if (castle != null) {
            int room = castle.floor[f].room[castle.at(x - l.originX[f], y - l.originY[f])];
            return room >= 0 && castle.floor[f].rooms.get(room).what == CastlePlan.HANDMADE;
        }
        int k = l.storeyOf(f);   // a maze laid the fourth way has two parts a floor
        return maze != null && maze.floor[k].shape != null && maze.floor[k].shape.kindAt(x - l.originX[f], y - l.originY[f]) == MazeShape.PIECE;
    }

    private static String at(Layout l, int f, int x, int y) {
        return Layout.name(f) + " " + (x - l.originX[f]) + "," + (y - l.originY[f]);
    }

    private static String ints(int[] v) {
        return java.util.Arrays.toString(v).replace(" ", "");
    }

    private static String strings(List<String> v) {
        StringBuilder out = new StringBuilder("[");
        for (String s : v) out.append(out.length() > 1 ? "," : "").append(DevServer.quote(s));
        return out.append(']').toString();
    }
}
