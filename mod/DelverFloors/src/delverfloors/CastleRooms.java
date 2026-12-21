package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.generator.GenTile;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The game's own hand-made rooms in the castle, in the places its plan keeps for them (CastlePlan.HANDMADE): read from the
 * game being played, as the maze's are (MazePieces; nothing of them is kept here). Such a room is 17 squares a side and shut
 * in by its own outer ring but for a way in at the middle of some sides, so in the castle that ring is the wall it shares
 * with its neighbours, one square thick, with one of the castle's doors where a way in was.
 */
final class CastleRooms {
    private static final int WIDE = Maze.PIECE_WIDE, AROUND = WIDE + 2;
    /** A room with less ground than this to walk on from its door is not worth a third of the way across a floor. */
    private static final int LEAST = 45;

    /** One of the game's rooms in its place: its squares as made, 17 a side, its ring with them, and where that starts. */
    static final class Placed {
        final int id, x0, y0;
        final String name;
        /** While the floor is made: the room on a level of its own, a square of nothing round it. */
        Level alone;
        final Tile[] tiles = new Tile[WIDE * WIDE];

        Placed(int id, int x0, int y0, String name) {
            this.id = id;
            this.x0 = x0;
            this.y0 = y0;
            this.name = name;
        }

        Tile at(int x, int y) {
            int a = x - x0, b = y - y0;
            return a < 0 || b < 0 || a >= WIDE || b >= WIDE ? null : tiles[a + b * WIDE];
        }
    }

    private final Castle c;
    /** The game's rooms by folder: {name, file, whether it is more room than passage}. */
    private final Map<String, List<Object[]>> lists = new HashMap<String, List<Object[]>>();
    /** How often each room has been used: the ones used least come first. */
    private final Map<String, Integer> used = new HashMap<String, Integer>();
    int refused, empty;

    CastleRooms(Castle c) {
        this.c = c;
    }

    /** A room for each of floor k's places, by the plan's room; a place none fits is left out, and furnished as one of the castle's own. */
    Map<Integer, Placed> of(int k) throws Exception {
        Map<Integer, Placed> out = new HashMap<Integer, Placed>();
        CastlePlan.Floor f = c.plan.floor[k];
        for (CastlePlan.Room q : f.rooms) {
            if (q.what != CastlePlan.HANDMADE || q.far < 0) continue;
            Placed p = choose(k, f, q);
            if (p != null) out.put(q.id, p);
            else {
                empty++;
                Main.log("the castle: no room of the game's fits the place at " + q.x0 + "," + q.y0 + " on floor " + Layout.name(k));
            }
        }
        return out;
    }

    /**
     * One of the game's rooms of the floor's theme with a way in on each side that has a door, turned to them: the kind with
     * the fewest ways to spare first, then the others, each kind's in a random order, until one is found whose doors all
     * join on foot, both ways, as the game's monsters walk. Those that are only bends and lengths of passage come last, as a
     * castle has no passages; one seen already comes before them.
     */
    private Placed choose(int k, CastlePlan.Floor f, CastlePlan.Room q) throws Exception {
        boolean[] door = new boolean[4];
        List<int[]> doors = new ArrayList<int[]>();   // squares of the ring, 0 to 16
        for (CastlePlan.Door d : f.doors) {
            if (d.a != q.id && d.b != q.id) continue;
            for (int t = 0; t < (d.what == CastlePlan.ARCH ? 2 : 1); t++) {
                int x = d.x + t * Math.abs(d.dy) - (q.x0 - 1), y = d.y + t * Math.abs(d.dx) - (q.y0 - 1);
                doors.add(new int[] {x, y});
                door[y == 0 ? 0 : x == WIDE - 1 ? 1 : y == WIDE - 1 ? 2 : 3] = true;
            }
        }
        Random r = new Random(Dungeon.mix(c.plan.seed, 1310 + k, q.id));
        List<List<GenTile>> kinds = new ArrayList<List<GenTile>>();
        for (int i = 0; i < 4; i++) kinds.add(new ArrayList<GenTile>());
        for (GenTile.TileTypes type : GenTile.TileTypes.values()) {
            if (MazePieces.folder(type) == null) continue;
            for (int turn = 0; turn < 4; turn++) {
                GenTile g = new GenTile(type, turn, 0);
                boolean[] exits = {g.exitTop, g.exitRight, g.exitBottom, g.exitLeft};
                int spare = 0;
                boolean ok = true;
                for (int s = 0; s < 4; s++) {
                    ok &= exits[s] || !door[s];
                    if (exits[s] && !door[s]) spare++;
                }
                if (ok) kinds.get(spare).add(g);
            }
        }
        String theme = DungeonGenerator.GetThemeDir(c.themeOf(k));
        int most = 0;
        for (int n : used.values()) most = Math.max(most, n);
        for (int turn = 0; turn < 2 * (most + 1); turn++) {
            boolean roomy = turn <= most;
            int times = turn % (most + 1);
            for (List<GenTile> of : kinds) {
                List<Object[]> all = new ArrayList<Object[]>();   // {the kind and its turn, the folder, the name, the file}
                for (GenTile g : of) {
                    String folder = theme + MazePieces.folder(g.type);
                    List<Object[]> here = lists.get(folder);
                    if (here == null) lists.put(folder, here = read(folder));
                    for (Object[] a : here) if ((Boolean) a[2] == roomy && times(folder + a[0]) == times) all.add(new Object[] {g, folder, a[0], a[1]});
                }
                Collections.shuffle(all, r);
                for (int i = 0; i < Math.min(16, all.size()); i++) {
                    Object[] one = all.get(i);
                    Placed p = fit(k, q, (GenTile) one[0], (String) one[2], (FileHandle) one[3], doors, door);
                    if (p == null) {
                        refused++;
                        continue;
                    }
                    used.put((String) one[1] + one[2], times + 1);
                    return p;
                }
            }
        }
        return null;
    }

    private int times(String room) {
        Integer n = used.get(room);
        return n == null ? 0 : n;
    }

    private static List<Object[]> read(String folder) throws Exception {
        List<Object[]> out = new ArrayList<Object[]>();
        for (Object[] a : MazePieces.read(folder)) out.add(new Object[] {a[0], a[1], roomy(Pit.read((FileHandle) a[1]))});
        return out;
    }

    /** Whether one of the game's rooms is a room, and not a bend or a length of passage (three wide): open in some place four squares by four, or as open as a pillared hall. */
    private static boolean roomy(Level piece) {
        boolean[] open = new boolean[WIDE * WIDE], in = new boolean[WIDE * WIDE];
        int all = 0, broad = 0;
        for (int i = 0; i < open.length; i++) {
            Tile t = piece.getTileOrNull(i % WIDE, i / WIDE);
            open[i] = t != null && !t.blockMotion && !t.renderSolid;
            if (open[i]) all++;
        }
        for (int y = 1; y + 4 < WIDE; y++) {
            for (int x = 1; x + 4 < WIDE; x++) {
                boolean clear = true;
                for (int q = 0; q < 16; q++) clear &= open[x + q % 4 + (y + q / 4) * WIDE];
                for (int q = 0; q < 16 && clear; q++) in[x + q % 4 + (y + q / 4) * WIDE] = true;
            }
        }
        for (boolean b : in) if (b) broad++;
        return broad >= 25 || all >= 100;
    }

    /** A room turned, raised to its floor and kept to its band, shut in but for its doors, with a way in from each; null if its doors don't join on foot. */
    private Placed fit(int k, CastlePlan.Room q, GenTile g, String name, FileHandle file, List<int[]> doors, boolean[] door) {
        Level piece = Pit.read(file);
        if (piece == null) return null;
        piece.makeEntityIdsUnique("c" + k + "_" + q.id);
        for (int turn = 0; turn < g.rot; turn++) piece.rotate90();
        float walk = CastlePlan.walk(k), low = walk - 0.6f;
        float[] before = MazeLayersBuild.floors(piece, walk + 0.5f);
        MazePieces.fit(piece, walk + 0.5f, low, walk + MazeShape.TOP);
        MazeLayersBuild.shallow(piece, before, low);
        before = MazeLayersBuild.floors(piece, 0f);
        MazeLayersBuild.stepped(piece);
        float high = c.plan.grid ? 1f : Maze.DOORWAY;   // as the plan's doorways are
        if (c.plan.grid) for (int[] d : doors) sill(piece, before, walk, d);
        Level t = Finishing.blank(AROUND, AROUND);
        t.paste(piece, 1, 1);
        // Its ring is wall, but for the doors; each door goes through to a square of ground outside.
        for (int i = 0; i < WIDE; i++) {
            shut(t, i, 0);
            shut(t, i, WIDE - 1);
            shut(t, 0, i);
            shut(t, WIDE - 1, i);
        }
        for (int[] d : doors) {
            t.setTile(d[0] + 1, d[1] + 1, c.ground(k, t.getTileOrNull(d[0] + 1, d[1] + 1), high));
            int ox = d[0] == 0 ? -1 : d[0] == WIDE - 1 ? 1 : 0, oy = d[1] == 0 ? -1 : d[1] == WIDE - 1 ? 1 : 0;
            t.setTile(d[0] + 1 + ox, d[1] + 1 + oy, c.ground(k, null, Maze.PASSAGE));
        }
        for (int[] d : doors) wayIn(k, t, d[0] + 1, d[1] + 1);
        Maze.Piece p = new Maze.Piece();
        p.x = p.y = 1;
        System.arraycopy(door, 0, p.used, 0, 4);
        MazePieces.unstick(AROUND, p, t);
        if (!MazePieces.joins(AROUND, p, t)) return null;
        if (c.plan.grid) for (int[] d : doors) if (!headroom(t, d, walk + high)) return null;
        int walked = 0;
        for (int s = 0; s < 4 && walked == 0; s++) if (door[s]) for (boolean b : MazePieces.walkFrom(AROUND, t, p, s, true)) if (b) walked++;
        if (walked < LEAST) return null;
        // What stood in the ring (a door of the room's own, a torch on the line) would stand in the wall, or in our doorway.
        for (int i = t.entities.size - 1; i >= 0; i--) {
            Entity e = t.entities.get(i);
            if (e == null) continue;
            int x = (int) Math.floor(e.x) - 1, y = (int) Math.floor(e.y) - 1;
            if (x > 0 && y > 0 && x < WIDE - 1 && y < WIDE - 1) continue;
            boolean inDoor = false;
            for (int[] d : doors) inDoor |= d[0] == x && d[1] == y;
            if (inDoor || e.isSolid) t.entities.removeIndex(i);
        }
        Placed out = new Placed(q.id, q.x0 - 1, q.y0 - 1, g.type + ":" + name);
        out.alone = t;
        for (int y = 0; y < WIDE; y++) for (int x = 0; x < WIDE; x++) out.tiles[x + y * WIDE] = t.getTileOrNull(x + 1, y + 1);
        return out;
    }

    /** The square just inside a door (in the room's own squares). */
    private static int[] inside(int[] d) {
        return new int[] {d[0] == 0 ? 1 : d[0] == WIDE - 1 ? WIDE - 2 : d[0], d[1] == 0 ? 1 : d[1] == WIDE - 1 ? WIDE - 2 : d[1]};
    }

    /** Ground just inside a door that was raised to a step (under a statue's plinth beside it, say) put back, or the way in would be a sill under a low lintel. */
    private static void sill(Level piece, float[] before, float walk, int[] d) {
        int[] in = inside(d);
        Tile a = piece.getTileOrNull(in[0], in[1]);
        float was = before[in[0] + in[1] * WIDE];
        if (!PitTests.stand(a) || a.floorHeight <= walk + 0.1f || was >= a.floorHeight || was < walk - 0.3f) return;
        for (Entity e : piece.entities) {
            if (e != null && (int) Math.floor(e.x) == in[0] && (int) Math.floor(e.y) == in[1] && e.z - 0.5f < a.floorHeight + 0.6f) e.z -= a.floorHeight - was;
        }
        a.floorHeight = was;
    }

    /** Whether the tallest of the game's monsters (0.8) gets under a doorway's lintel from the ground just inside it. */
    private static boolean headroom(Level t, int[] d, float lintel) {
        int[] in = inside(d);
        float[] e = new float[3];
        return PitTests.edge(t.getTileOrNull(d[0] + 1, d[1] + 1), d[0] + 1, d[1] + 1, t.getTileOrNull(in[0] + 1, in[1] + 1), in[0] + 1, in[1] + 1, e) && lintel - Math.max(e[0], e[1]) >= 0.79f;
    }

    /** A square of the ring made wall, with the pictures it had. */
    private static void shut(Level t, int x, int y) {
        Tile old = t.getTileOrNull(x + 1, y + 1);
        if (old != null && old.blockMotion && old.renderSolid) return;
        Tile wall = Tile.NewSolidTile();
        if (old != null) {
            wall.wallTex = old.wallTex;
            wall.wallTexAtlas = old.wallTexAtlas;
        }
        t.setTile(x + 1, y + 1, wall);
    }

    /** Where rock stands before a door: the shortest way cut through it to ground, in the room's own stone. */
    private void wayIn(int k, Level t, int dx, int dy) {
        int[] from = new int[AROUND * AROUND];
        Arrays.fill(from, -2);
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        from[dx + dy * AROUND] = -1;
        todo.add(dx + dy * AROUND);
        while (!todo.isEmpty()) {
            int at = todo.poll(), x = at % AROUND, y = at / AROUND;
            boolean start = from[at] == -1;
            if (!start && PitTests.stand(t.getTileOrNull(x, y))) {
                for (int b = from[at]; from[b] != -1; b = from[b]) t.setTile(b % AROUND, b / AROUND, c.ground(k, t.getTileOrNull(b % AROUND, b / AROUND), Maze.PASSAGE + 0.5f));
                return;
            }
            for (int[] d : Maze.DIRS) {
                int bx = x + d[0], by = y + d[1], j = bx + by * AROUND;
                if (bx < 2 || by < 2 || bx > WIDE - 1 || by > WIDE - 1 || from[j] != -2) continue;   // inside the ring
                from[j] = at;
                todo.add(j);
            }
        }
    }
}
