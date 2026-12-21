package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ArrayMap;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.generator.GenTile;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.dungeoneer.tiles.TileData;
import com.interrupt.managers.TileManager;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The game's own hand-made rooms, 17 squares a side, in the maze: read from the game being played (nothing of them is
 * kept here), turned so that their ways in meet the passages, and made to fit one floor of a stack: kept between the
 * floor above and the floor below, their bottomless pits filled, and no place in them that is got into and not out of.
 */
final class MazePieces {
    private MazePieces() {
    }

    /** The game's folder of a kind of room, or null for the kinds not used (the starts). */
    static String folder(GenTile.TileTypes type) {
        switch (type) {
            case corner: return "Corners/";
            case hall: return "Halls/";
            case tri_intersection: return "TriIntersections/";
            case intersection: return "Intersections/";
            case end: return "Ends/";
            default: return null;
        }
    }

    /** Puts a room into each of a floor's places for one; a place with none to put is filled with rock. Names used are not used again while there are others. */
    static void put(Maze m, Maze.Floor f, Level made, Set<String> used) throws Exception {
        Random r = new Random(Dungeon.mix(m.seed, 330, f.index));
        Map<String, List<Object[]>> lists = new HashMap<String, List<Object[]>>();
        for (int n = 0; n < f.pieces.size(); n++) {
            Maze.Piece p = f.pieces.get(n);
            if (p.ways == 0) continue;
            if (p.cavern != null) {
                cavern(m, f, p, made, n);
                continue;
            }
            String folder = DungeonGenerator.GetThemeDir(f.theme) + folder(p.type);
            List<Object[]> all = lists.get(folder);
            if (all == null) lists.put(folder, all = read(folder));
            List<Object[]> from = new ArrayList<Object[]>();
            for (Object[] a : all) if (!used.contains(folder + a[0])) from.add(a);
            if (from.isEmpty()) from = all;
            if (from.isEmpty()) {
                Main.log("the maze: no room of the game's for " + folder);
                for (int y = p.y; y < p.y + Maze.PIECE_WIDE; y++) for (int x = p.x; x < p.x + Maze.PIECE_WIDE; x++) made.setTile(x, y, Tile.NewSolidTile());
                continue;
            }
            Object[] one = from.get(r.nextInt(from.size()));
            p.name = (String) one[0];
            used.add(folder + p.name);
            Level piece = Pit.read((FileHandle) one[1]);
            piece.makeEntityIdsUnique("m" + f.index + "_" + n);
            for (int turn = 0; turn < p.turn; turn++) piece.rotate90();
            fit(m, f.index, piece);
            made.paste(piece, p.x, p.y);
            ways(m, f, p, made);
            unstick(m.part, p, made);
        }
    }

    /**
     * One of our caverns, made again from its name and the ways it was made with, at its floor's height and whole: it
     * reaches into the floors above and below, which gave its place up. A way it was made with that no passage meets
     * now ends in rock.
     */
    private static void cavern(Maze m, Maze.Floor f, Maze.Piece p, Level made, int n) {
        Level piece = Maze.cavern(p.cavern, p.tile(), f.band);
        if (piece == null) {
            Main.log("the maze: the cavern " + p.cavern + " could not be made again, so its place is rock");
            for (int y = p.y; y < p.y + Maze.PIECE_WIDE; y++) for (int x = p.x; x < p.x + Maze.PIECE_WIDE; x++) made.setTile(x, y, Tile.NewSolidTile());
            return;
        }
        p.name = p.cavern;
        piece.makeEntityIdsUnique("m" + f.index + "_" + n);
        float shift = Maze.walk(f.index) + 0.5f;
        for (int y = 0; y < Maze.PIECE_WIDE; y++) {
            for (int x = 0; x < Maze.PIECE_WIDE; x++) {
                Tile t = piece.getTileOrNull(x, y);
                if (t == null) {
                    piece.setTile(x, y, Tile.NewSolidTile());
                    continue;
                }
                t.floorHeight += shift;
                t.ceilHeight += shift;
            }
        }
        for (Entity e : piece.entities) if (e != null) e.z += shift;
        made.paste(piece, p.x, p.y);
        f.caverns++;
    }

    @SuppressWarnings("unchecked")
    static List<Object[]> read(String folder) throws Exception {
        Method files = DungeonGenerator.class.getDeclaredMethod("getLevelFilesInDir", String.class);
        files.setAccessible(true);
        ArrayMap<String, FileHandle> found = (ArrayMap<String, FileHandle>) files.invoke(null, folder);
        List<Object[]> out = new ArrayList<Object[]>();
        for (int i = 0; i < found.size; i++) {
            Level piece = Pit.read(found.getValueAt(i));
            if (piece != null && piece.width == Maze.PIECE_WIDE && piece.height == Maze.PIECE_WIDE) out.add(new Object[] {found.getKeyAt(i), found.getValueAt(i)});
        }
        // In order of name, so that the same seed takes the same rooms whatever order the files are listed in.
        java.util.Collections.sort(out, (a, b) -> ((String) a[0]).compareTo((String) b[0]));
        return out;
    }

    /**
     * For the tests (/gamerooms): each of the game's rooms of a theme: how much of it is open, the open squares of its outer
     * ring but for the ways in, its lowest floor and highest roof, and with map its squares (# rock, 0 to 9 the floor's
     * height in halves from 2 below, - lower, ~ water, X a pit that kills).
     */
    static String survey(String theme, boolean map) throws Exception {
        StringBuilder out = new StringBuilder("{\"rooms\":[");
        boolean first = true;
        for (GenTile.TileTypes type : GenTile.TileTypes.values()) {
            if (folder(type) == null) continue;
            for (Object[] a : read(DungeonGenerator.GetThemeDir(theme) + folder(type))) {
                Level piece = Pit.read((FileHandle) a[1]);
                int open = 0, ring = 0, pits = 0, n = Maze.PIECE_WIDE;
                float low = 99f, high = -99f;
                StringBuilder squares = new StringBuilder(), ways = new StringBuilder();
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        Tile t = piece.getTileOrNull(x, y);
                        char c = '#';
                        if (t != null && !t.blockMotion && !t.renderSolid) {
                            TileData data = TileManager.instance.getDataForTile(t);
                            boolean pit = data != null && data.darkenFloor, edge = x == 0 || y == 0 || x == n - 1 || y == n - 1;
                            open++;
                            if (pit) pits++;
                            else low = Math.min(low, t.floorHeight);
                            high = Math.max(high, t.ceilHeight);
                            boolean way = (x == 0 || x == n - 1) && y >= 7 && y <= 9 || (y == 0 || y == n - 1) && x >= 7 && x <= 9;
                            if (edge && !way) ring++;
                            if (way && (x == 8 || y == 8)) ways.append(y == 0 ? 'N' : x == n - 1 ? 'E' : y == n - 1 ? 'S' : 'W');
                            int h = Math.round((t.floorHeight + 0.5f) * 2f) + 4;
                            c = pit ? 'X' : data != null && data.isWater ? '~' : h < 0 ? '-' : h > 9 ? '+' : (char) ('0' + h);
                        }
                        squares.append(c);
                    }
                    squares.append(' ');
                }
                out.append(first ? "" : ",").append(String.format(java.util.Locale.ROOT, "{\"type\":\"%s\",\"name\":\"%s\",\"open\":%d,\"ring\":%d,\"pits\":%d,\"low\":%.2f,\"high\":%.2f,\"ways\":\"%s\",\"things\":%d%s}",
                        type, a[0], open, ring, pits, low + 0.5f, high + 0.5f, ways, piece.entities == null ? 0 : piece.entities.size, map ? ",\"map\":\"" + squares + "\"" : ""));
                first = false;
            }
        }
        return out.append("]}").toString();
    }

    /** Moves a room to its floor's height and keeps it between the floors above and below. */
    private static void fit(Maze m, int k, Level piece) {
        fit(piece, Maze.walk(k) + 0.5f, Maze.walk(k) - 0.6f, Maze.walk(k) + MazeShape.TOP);
    }

    /** Moves a room up by shift and keeps its floors over low and its roofs under high; its bottomless pits made shallow. */
    static void fit(Level piece, float shift, float low, float high) {
        int n = Maze.PIECE_WIDE;
        List<int[]> pits = new ArrayList<int[]>();
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                Tile t = piece.getTileOrNull(x, y);
                if (t == null) {
                    piece.setTile(x, y, Tile.NewSolidTile());
                    continue;
                }
                t.floorHeight += shift;
                t.ceilHeight += shift;
                if (t.blockMotion || t.renderSolid) continue;
                TileData data = TileManager.instance.getDataForTile(t);
                if (data != null && data.darkenFloor) {
                    pits.add(new int[] {x, y});
                    t.data = TileManager.DEFAULT_TILEDATA;
                    t.floorHeight = low;
                    t.slopeNE = t.slopeNW = t.slopeSE = t.slopeSW = 0f;
                }
                Pit.clampTile(t, data != null && data.isWater ? low + 0.45f : low, high);
                if (t.getMinOpenHeight() < 0.5f && t.ceilHeight > t.floorHeight + 0.01f) piece.setTile(x, y, Tile.NewSolidTile());
            }
        }
        // A bottomless pit is a shallow one here, paved as the ground beside it.
        for (int pass = 0; pass < n && !pits.isEmpty(); pass++) {
            List<int[]> left = new ArrayList<int[]>();
            for (int[] q : pits) {
                Tile t = piece.getTileOrNull(q[0], q[1]), like = null;
                for (int[] d : Maze.DIRS) {
                    Tile o = piece.getTileOrNull(q[0] + d[0], q[1] + d[1]);
                    if (o == null || o.blockMotion || o.renderSolid) continue;
                    TileData data = TileManager.instance.getDataForTile(o);
                    if (data == null || !data.darkenFloor && !data.isWater) like = o;
                }
                if (like == null) {
                    left.add(q);
                    continue;
                }
                t.floorTex = like.floorTex;
                t.floorTexAtlas = like.floorTexAtlas;
            }
            if (left.size() == pits.size()) break;
            pits = left;
        }
        for (int[] q : pits) piece.setTile(q[0], q[1], Tile.NewSolidTile());
        Pit.bankWater(piece, 0, 0, n, n);
        for (Entity e : piece.entities) if (e != null) e.z += shift;
    }

    /** Cuts in from each way in to the room's first open square, if rock stands between. */
    private static void ways(Maze m, Maze.Floor f, Maze.Piece p, Level made) {
        for (int s = 0; s < 4; s++) {
            if (!p.used[s]) continue;
            int dx = -Maze.SIDES[s][0], dy = -Maze.SIDES[s][1];
            boolean met = false;
            for (int o = 7; o <= 9; o++) met |= PitTests.stand(made.getTileOrNull(p.doorX(s, o) + dx, p.doorY(s, o) + dy));
            for (int step = 1; step < Maze.PIECE_WIDE && !met; step++) {
                int x = p.doorX(s, 8) + dx * step, y = p.doorY(s, 8) + dy * step;
                if (PitTests.stand(made.getTileOrNull(x, y))) break;
                made.setTile(x, y, m.cut(f.index, x, y));
            }
        }
    }

    /**
     * No place in the room that a body gets into and can't walk out of again: such a square is raised to a step under the
     * one it would climb to, again and again from the new edge, and what still can't be left is filled in.
     */
    static void unstick(int part, Maze.Piece p, Level made) {
        int n = part * part;
        boolean[] held = new boolean[n];
        PitTests.markBlocked(made, part, part, held);
        float[] e = new float[3];
        for (int pass = 0; pass < 80; pass++) {
            boolean last = pass == 79;
            boolean[] got = flood(part, p, made, held, true), back = flood(part, p, made, held, false);
            boolean changed = false, stuck = false;
            for (int y = p.y; y < p.y + Maze.PIECE_WIDE; y++) {
                for (int x = p.x; x < p.x + Maze.PIECE_WIDE; x++) {
                    int i = x + y * part;
                    if (!got[i] || back[i]) continue;
                    stuck = true;
                    Tile t = made.getTileOrNull(x, y);
                    float least = Float.MAX_VALUE;
                    for (int[] d : Maze.DIRS) {
                        int j = x + d[0] + (y + d[1]) * part;
                        if (!back[j] || !PitTests.edge(t, x, y, made.getTileOrNull(x + d[0], y + d[1]), x + d[0], y + d[1], e)) continue;
                        least = Math.min(least, e[1] - e[0]);
                    }
                    float lift = least - 0.3f;
                    if (!last && least < 40f && lift > 0.001f && t.getMinOpenHeight() - lift >= 0.9f) {
                        t.floorHeight += lift;
                        for (Entity thing : made.entities) {
                            if (thing != null && (int) Math.floor(thing.x) == x && (int) Math.floor(thing.y) == y && thing.z - 0.5f < t.floorHeight + 0.6f) thing.z += lift;
                        }
                        changed = true;
                    } else if (last) {
                        made.setTile(x, y, Tile.NewSolidTile());
                        for (int q = made.entities.size - 1; q >= 0; q--) {
                            Entity thing = made.entities.get(q);
                            if (thing != null && (int) Math.floor(thing.x) == x && (int) Math.floor(thing.y) == y) made.entities.removeIndex(q);
                        }
                    }
                }
            }
            if (!stuck) return;
            if (!changed) pass = Math.max(pass, 78);   // nothing more to raise: fill in what is left
        }
    }

    /** The room's squares got to from its ways in, jumping and dropping (or, the other way about, those walked back from). */
    private static boolean[] flood(int part, Maze.Piece p, Level made, boolean[] held, boolean out) {
        boolean[] seen = new boolean[part * part];
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        for (int s = 0; s < 4; s++) {
            for (int o = 7; o <= 9 && p.used[s]; o++) {
                int i = p.doorX(s, o) + p.doorY(s, o) * part;
                seen[i] = true;
                todo.add(i);
            }
        }
        float[] e = new float[3];
        while (!todo.isEmpty()) {
            int c = todo.poll(), x = c % part, y = c / part;
            for (int[] d : Maze.DIRS) {
                int bx = x + d[0], by = y + d[1], j = bx + by * part;
                if (bx < p.x || by < p.y || bx >= p.x + Maze.PIECE_WIDE || by >= p.y + Maze.PIECE_WIDE || seen[j] || held[j]) continue;
                Tile a = made.getTileOrNull(x, y), b = made.getTileOrNull(bx, by);
                if (!PitTests.stand(b) || !PitTests.edge(a, x, y, b, bx, by, e) || e[2] - Math.max(e[0], e[1]) < PitTests.ROOM) continue;
                float rise = out ? e[1] - e[0] : e[0] - e[1];
                if (rise > (out ? PitTests.STEP + PitTests.JUMP : PitTests.STEP)) continue;
                seen[j] = true;
                todo.add(j);
            }
        }
        return seen;
    }

    /**
     * Whether each way into a room made in t joins every other on foot, both ways, as the game's monsters walk (no jump,
     * no ladder) and with the room's solid things in the way: in thin layers a room can be the only way on.
     */
    static boolean joins(int part, Maze.Piece p, Level t) {
        int first = -1;
        for (int s = 0; s < 4 && first < 0; s++) if (p.used[s]) first = s;
        if (first < 0) return true;
        boolean[] out = walkFrom(part, t, p, first, true), back = walkFrom(part, t, p, first, false);
        for (int s = 0; s < 4; s++) {
            if (!p.used[s] || s == first) continue;
            boolean there = false, home = false;
            for (int o = 7; o <= 9; o++) {
                int i = p.doorX(s, o) + p.doorY(s, o) * part;
                there |= out[i];
                home |= back[i];
            }
            if (!there || !home) return false;
        }
        return true;
    }

    /** The squares of a room (and its doors) walked to from one side's door (out), or that walk back to it. */
    static boolean[] walkFrom(int part, Level t, Maze.Piece p, int side, boolean out) {
        boolean[] held = new boolean[part * part];
        PitTests.markBlocked(t, part, part, held);
        boolean[] seen = new boolean[part * part];
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        for (int o = 7; o <= 9; o++) {
            int i = p.doorX(side, o) + p.doorY(side, o) * part;
            seen[i] = true;
            todo.add(i);
        }
        float[] e = new float[3];
        int wide = Maze.PIECE_WIDE;
        while (!todo.isEmpty()) {
            int c = todo.poll(), x = c % part, y = c / part;
            for (int[] d : Maze.DIRS) {
                int bx = x + d[0], by = y + d[1], j = bx + by * part;
                if (bx < p.x - 1 || by < p.y - 1 || bx > p.x + wide || by > p.y + wide || bx < 0 || by < 0 || bx >= part || by >= part || seen[j] || held[j]) continue;
                Tile a = t.getTileOrNull(x, y), bt = t.getTileOrNull(bx, by);
                if (!PitTests.stand(bt) || !PitTests.edge(a, x, y, bt, bx, by, e) || e[2] - Math.max(e[0], e[1]) < PitTests.ROOM) continue;
                float rise = out ? e[1] - e[0] : e[0] - e[1];
                if (rise > PitTests.STEP) continue;
                seen[j] = true;
                todo.add(j);
            }
        }
        return seen;
    }
}
