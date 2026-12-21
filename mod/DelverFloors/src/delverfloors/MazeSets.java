package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.GenInfo;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * What the maze's rooms and passages are furnished as: a library, a barracks, a spider's nest, a cistern, a temple and so
 * on, each with its own props (the game's, named by their category and name in its own list), paving, walls and light. A
 * solid thing is put down only where the squares round it still join, so nothing is ever walled off by furniture.
 */
class MazeSets {
    /** The sets of each place, and whether each wants a room of some breadth ("3": 3 cells the short way, "L": long). */
    private static final String[] DUNGEON = {"library", "barracks", "mess3", "store", "shrine3", "crypt3", "jail3", "arena4", "galleryL", "study", "messL", "mess", "cellar", "chapel", "ruin", "crypt"},
            CAVE = {"crystals", "nest", "mine3", "camp3", "pool3", "grove3", "mineL", "nest3", "crystals3", "camp", "grove", "pool", "bones", "mine"},
            SEWER = {"cistern3", "pipes", "den", "store", "dump", "shrine3", "cistern4", "pipesL", "den3", "cistern", "cellar", "ruin", "bones"},
            RUINS = {"temple3", "tombs3", "heads", "rubble", "treasury", "arena4", "firesL", "tombs", "rubble3", "fires", "grove", "pool", "bones", "temple4"};

    /** Things a body can't pass, whatever they are put down as. */
    private static final List<String> HARD = Arrays.asList("Altar", "Bars", "Bookcase", "Crystal", "Headstone", "Large Column", "Log", "Mine Cart", "Obelisk", "Pilaster", "Rock Debris", "Shelf Filled",
            "Short Pipe", "Table", "Table Set", "Temple Altar", "Temple Brazier", "Temple Rock Debris", "Temple Small Head", "Tent", "Tree", "Upward Pipe", "Well", "Wood Beam Vertical", "Wood Post");

    private final Maze m;
    private final Maze.Floor f;
    private final MazeShape s;
    private final Level made;
    private final Random r;
    private final int part;
    /** Squares with something on them already, and those a body can't pass for it. */
    final boolean[] taken, blocked;
    private final List<int[]> lit = new ArrayList<int[]>();
    int props;

    /** For a maze laid otherwise (MazeLayersBuild): the grid's hooks below are given by a subclass. */
    MazeSets(Level made, Random r, int part) {
        m = null;
        f = null;
        s = null;
        this.made = made;
        this.r = r;
        this.part = part;
        taken = new boolean[part * part];
        blocked = new boolean[part * part];
    }

    MazeSets(Maze m, Maze.Floor f, Level made, Random r) {
        this.m = m;
        this.f = f;
        s = f.shape;
        this.made = made;
        this.r = r;
        part = m.part;
        taken = new boolean[part * part];
        blocked = new boolean[part * part];
    }

    // ------------------------------------------------------------------------------------------------ the plan's choices

    /** What a room of w by d cells is: one the floor doesn't have yet, while there is one that suits it. */
    static String pick(Maze.Floor f, List<String> had, int w, int d, Random r) {
        return pick(f.cave() ? CAVE : f.sewer() ? SEWER : f.ruins() ? RUINS : DUNGEON, had, w, d, r);
    }

    /** The same for a place of a theme given by its name (the game's: DUNGEON, CAVE, SEWER, TEMPLE...). */
    static String pick(String theme, List<String> had, int w, int d, Random r) {
        String t = theme == null ? "" : theme.toUpperCase(java.util.Locale.ROOT);
        return pick(t.contains("CAVE") ? CAVE : t.contains("SEWER") ? SEWER : ruinsTheme(t) ? RUINS : DUNGEON, had, w, d, r);
    }

    private static boolean ruinsTheme(String t) {
        return t.contains("UNDEAD") || t.contains("TEMPLE") || t.contains("RUIN");
    }

    private static String pick(String[] all, List<String> had, int w, int d, Random r) {
        List<String> fit = new ArrayList<String>(), fresh = new ArrayList<String>();
        int little = Math.min(w, d), big = Math.max(w, d);
        for (String one : all) {
            char want = one.charAt(one.length() - 1);
            if (want == 'L' && !(little == 2 && big >= 5) || Character.isDigit(want) && little < want - '0') continue;
            if (!Character.isDigit(want) && want != 'L' && little > 3) continue;   // a small room's furniture is lost in a great one
            String name = plain(one);
            fit.add(name);
            if (!had.contains(name)) fresh.add(name);
        }
        List<String> from = fresh.isEmpty() ? fit : fresh;
        String set = from.isEmpty() ? plain(all[0]) : from.get(r.nextInt(from.size()));
        had.add(set);
        return set;
    }

    private static String plain(String one) {
        char last = one.charAt(one.length() - 1);
        return last == 'L' || Character.isDigit(last) ? one.substring(0, one.length() - 1) : one;
    }

    static int shape(Maze.Floor f, String set, int w, int d, Random r) {
        int little = Math.min(w, d);
        if (little < 3 && is(set, "pool", "cistern")) return MazeShape.POOL;
        if (little < 3) return f.cave() ? MazeShape.CAVERN : MazeShape.RECT;
        if (is(set, "shrine", "temple")) return MazeShape.DAIS;
        if (is(set, "arena")) return MazeShape.SUNKEN;
        if (is(set, "pool", "cistern")) return MazeShape.POOL;
        if (f.cave()) return MazeShape.CAVERN;
        if (is(set, "library", "barracks", "store", "jail", "treasury", "study")) return MazeShape.RECT;
        if (little >= 4 && is(set, "mess", "crypt", "tombs", "cistern")) return MazeShape.PILLARS;   // a great room needs something to hold its roof up
        int[] any = {MazeShape.ROUND, MazeShape.OCTAGON, MazeShape.CROSS, MazeShape.PILLARS};
        return any[r.nextInt(any.length)];
    }

    private static boolean is(String set, String... any) {
        return Arrays.asList(any).contains(set);
    }

    // ------------------------------------------------------------------------------------------------ paving and walls

    /** The game's pictures for a floor's parts, as "atlas:picture,picture": passage wall, room wall, passage floor, room floor, inlay, roof, water. */
    private static final String[] OF_DUNGEON = {"dungeon:0,0,1,2,0", "dungeon:1,1,2", "dungeon:12,12,13", "dungeon:8,8,8,10", "dungeon:8", "t1:1", "t1:3"},
            OF_CAVE = {"cave:0", "cave:1,0", "cave:11,11,8", "cave:8,8,9,10", "cave:9,8", "cave:0", "t1:3"},
            OF_SEWER = {"sewer:0,0,0,1", "sewer:1,0", "sewer:8,8,9,10", "sewer:8,12,8", "dungeon:18", "sewer:0", "sewer:6"},
            OF_RUINS = {"temple:0,0,1,2", "temple:2,2,7,0", "temple:8,9,8,10", "temple:11,9", "temple:21,20", "temple:12", "t1:3"};

    static final int WALL = 0, ROOM_WALL = 1, FLOOR = 2, ROOM_FLOOR = 3, INLAY = 4, ROOF = 5, WATER = 6;

    static String skin(Maze.Floor f, int what) {
        return (f.cave() ? OF_CAVE : f.sewer() ? OF_SEWER : f.ruins() ? OF_RUINS : OF_DUNGEON)[what];
    }

    static String floorOf(Maze.Floor f, String set) {
        String own = floorOfSet(set, f.ruins());
        return own != null ? own : skin(f, ROOM_FLOOR);
    }

    /** A set's own floor, or null for its place's. */
    static String floorOfSet(String set, boolean ruins) {
        if (is(set, "library", "study", "gallery")) return "dungeon:16,16,24";
        if (is(set, "barracks", "mess", "cellar")) return "dungeon:24,16,25,26,16";
        if (is(set, "store", "jail")) return "dungeon:12,13";
        if (is(set, "crypt", "tombs")) return ruins ? "temple:17,11,16" : "dungeon:19";
        if (is(set, "treasury")) return "temple:20,21,22";
        if (is(set, "arena")) return ruins ? "temple:16,8" : "dungeon:14,13";
        return null;
    }

    static String wallOf(Maze.Floor f, String set) {
        String own = wallOfSet(set);
        return own != null ? own : skin(f, ROOM_WALL);
    }

    /** A set's own walls, or null for its place's. */
    static String wallOfSet(String set) {
        if (is(set, "library")) return "dungeon:28,28,1";
        if (is(set, "study", "gallery")) return "t1:15";
        if (is(set, "crystals")) return "cave:1,1,0,2";
        if (is(set, "treasury")) return "temple:3";
        if (is(set, "temple")) return "temple:2,2,5";
        return null;
    }

    /** The picture a place has of a list, always the same one there. */
    static byte one(String skin, int pick) {
        String[] of = skin.substring(skin.indexOf(':') + 1).split(",");
        return (byte) Integer.parseInt(of[pick % of.length]);
    }

    static String atlas(String skin) {
        return skin.substring(0, skin.indexOf(':'));
    }

    /** Carpets, rails and grass: laid before the squares are made. */
    void pave() {
        for (int n = 0; n < f.rooms.size(); n++) {
            String set = f.sets.get(n);
            int[] b = box(n);
            if (set == null || b == null) continue;
            boolean alongX = b[2] - b[0] >= b[3] - b[1];
            for (int y = b[1]; y <= b[3]; y++) {
                for (int x = b[0]; x <= b[2]; x++) {
                    int i = s.at(x, y);
                    if (s.room[i] != n || s.kind[i] != MazeShape.ROOM) continue;
                    int in = Math.min(Math.min(x - b[0], b[2] - x), Math.min(y - b[1], b[3] - y));
                    if (is(set, "library", "study", "shrine") && in >= 2) s.look[i] = MazeShape.CARPET;
                    if (is(set, "gallery") && in >= 1) s.look[i] = MazeShape.CARPET;
                    if (is(set, "grove") && in >= 1 && r.nextFloat() < 0.85f) s.look[i] = MazeShape.GRASS;
                    if (is(set, "mine") && (alongX ? y == (b[1] + b[3]) / 2 : x == (b[0] + b[2]) / 2)) s.look[i] = alongX ? MazeShape.RAIL_X : MazeShape.RAIL_Y;
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the grid

    /** What the rooms' furnishing asks of the place it is in: the maze's floor here, another maze's in a subclass. */
    int at(int x, int y) {
        return s.at(x, y);
    }

    int kindAt(int x, int y) {
        return s.kindAt(x, y);
    }

    byte lookAt(int x, int y) {
        return s.look[s.at(x, y)];
    }

    int roomAt(int x, int y) {
        return s.room[s.at(x, y)];
    }

    float walkZ() {
        return Maze.walk(f.index);
    }

    /** The roof's height over a square. */
    float roofZ(int x, int y) {
        return Maze.walk(f.index) + s.roof[s.at(x, y)];
    }

    /** How high a room's lamps hang. */
    float lampZ(int n) {
        return Maze.walk(f.index) + 1.9f;
    }

    boolean cave() {
        return f.cave();
    }

    boolean sewer() {
        return f.sewer();
    }

    boolean ruins() {
        return f.ruins();
    }

    String setOf(int n) {
        return f.sets.get(n);
    }

    /** What a room is for (Maze.PLAIN, START, ORB, PIECE, CLOSET...). */
    int whatOf(int n) {
        return f.rooms.get(n)[4];
    }

    /** Whether a square's cell is kept clear (a crossing's run). */
    boolean keptAt(int x, int y) {
        return m.kept(f, Math.max(0, m.cellAt(x, y))) && m.cellAt(x, y) >= 0;
    }

    /** Whether a square is a hole: open, but not walked on. */
    boolean holeAt(int x, int y) {
        return m.hole(f.index, x, y);
    }

    // ------------------------------------------------------------------------------------------------ finding places

    /** A room's first and last squares, or null if nothing of it is open. */
    int[] box(int n) {
        if (whatOf(n) == Maze.PIECE) return null;
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, -1, -1};
        for (int[] p : squares(n)) {
            b[0] = Math.min(b[0], p[0]);
            b[1] = Math.min(b[1], p[1]);
            b[2] = Math.max(b[2], p[0]);
            b[3] = Math.max(b[3], p[1]);
        }
        return b[2] < 0 ? null : b;
    }

    /** A room's open squares, none over a hole or under one. */
    List<int[]> squares(int n) {
        int[] q = f.rooms.get(n);
        List<int[]> out = new ArrayList<int[]>();
        for (int y = Maze.square(q[1]); y < Maze.square(q[1] + q[3]) - 1; y++) {
            for (int x = Maze.square(q[0]); x < Maze.square(q[0] + q[2]) - 1; x++) {
                if (kindAt(x, y) == MazeShape.ROOM && !off(x, y)) out.add(new int[] {x, y});
            }
        }
        return out;
    }

    private boolean byDoor(int x, int y) {
        for (int b = -1; b <= 1; b++) for (int a = -1; a <= 1; a++) if (kindAt(x + a, y + b) == MazeShape.DOOR) return true;
        return false;
    }

    /** Whether a solid thing may stand on a square: the open squares round it still join without it. */
    boolean mayBlock(int x, int y) {
        if (keptAt(x, y)) return false;
        if (kindAt(x, y) == MazeShape.DOOR) return false;
        // The eight squares round it, in order; odd ones share a side with it.
        int[][] ring = {{-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}};
        boolean[] pass = new boolean[8];
        int groups = 0;
        for (int q = 0; q < 8; q++) {
            int bx = x + ring[q][0], by = y + ring[q][1];
            if (q % 2 == 1 && kindAt(bx, by) == MazeShape.DOOR) return false;
            if (q % 2 == 1 && blocked[at(bx, by)] && !reached(bx, by, x, y)) return false;
            pass[q] = MazeShape.open(kindAt(bx, by)) && !blocked[at(bx, by)] && !holeAt(bx, by);
        }
        // Each run of open squares round it with a side in it is a way past; more than one means it would part them.
        for (int q = 0; q < 8; q++) {
            if (!pass[q] || pass[(q + 7) % 8]) continue;
            boolean side = false;
            for (int t = 0; t < 8 && pass[(q + t) % 8]; t++) side |= (q + t) % 2 == 1;
            if (side) groups++;
        }
        return groups <= 1;
    }

    /** Whether a square with something on it is still come to from a clear one, not counting the one given. */
    private boolean reached(int x, int y, int notX, int notY) {
        for (int[] d : Maze.DIRS) {
            int bx = x + d[0], by = y + d[1];
            if ((bx != notX || by != notY) && MazeShape.open(kindAt(bx, by)) && !blocked[at(bx, by)]) return true;
        }
        return false;
    }

    float ground(int x, int y) {
        return walkZ() + s.lift[at(x, y)];
    }

    /** Puts one of the game's things on a square; false if it may not stand there. */
    private boolean put(String category, String name, int x, int y, float ox, float oy, float up, float turn, boolean solid) {
        int i = at(x, y);
        solid |= HARD.contains(name);
        if (taken[i] || off(x, y) || solid && (byDoor(x, y) || !mayBlock(x, y))) return false;
        taken[i] = true;
        if (solid) {
            blocked[i] = true;
            int nx = (int) Math.floor(x + 0.5f + ox), ny = (int) Math.floor(y + 0.5f + oy);   // it may stand over the line
            if (MazeShape.open(kindAt(nx, ny))) blocked[at(nx, ny)] = true;
        }
        thing(category, name, x + 0.5f + ox, y + 0.5f + oy, ground(x, y) + 0.5f + up, turn);
        return true;
    }

    private void thing(String category, String name, float x, float y, float z, float turn) {
        Prefab p = new Prefab(category, name);
        p.x = x;
        p.y = y;
        p.z = z;
        p.rotation.z = turn;
        made.entities.add(p);
        props++;
    }

    /** Whether a square must be left bare: in two floors' parts (a tread, a hole), or in a crossing (Settings.maze 4). */
    boolean off(int x, int y) {
        return m.shared(f.index, x, y) || m.crossing(f.index, x, y, 0) != null;
    }

    /** A lamp with nothing to be seen of it. */
    private void lamp(float x, float y, float z, float red, float green, float blue, float range) {
        made.entities.add(new Light(x, y, z, new Color(red, green, blue, 1f), range, false, false));
    }

    /** Lamps spread over a room, as many as it needs. */
    private void lamps(int[] b, float z, float red, float green, float blue, float range) {
        int w = b[2] - b[0] + 1, d = b[3] - b[1] + 1, across = Math.max(1, Math.round(w / 7.5f)), down = Math.max(1, Math.round(d / 7.5f));
        for (int j = 0; j < down; j++) {
            for (int i = 0; i < across; i++) lamp(b[0] + w * (i + 0.5f) / across, b[1] + d * (j + 0.5f) / down, z, red, green, blue, across * down > 1 ? Math.max(5.5f, range) : range);
        }
    }

    private static float turnTo(int dx, int dy) {
        return dx < 0 ? 90f : dx > 0 ? 270f : dy > 0 ? 180f : 0f;
    }

    /** Along a room's walls, back to them: up to so many, each half so deep. */
    private int along(int n, String category, String name, int most, float depth, boolean solid) {
        List<int[]> all = squares(n);
        java.util.Collections.shuffle(all, r);
        int done = 0;
        for (int[] q : all) {
            if (done >= most) break;
            if (byDoor(q[0], q[1]) || lookAt(q[0], q[1]) == MazeShape.WATER) continue;
            for (int[] d : Maze.DIRS) {
                if (kindAt(q[0] + d[0], q[1] + d[1]) != MazeShape.ROCK) continue;
                float off = 0.49f - depth;
                if (put(category, name, q[0], q[1], d[0] * off, d[1] * off, 0f, turnTo(d[0], d[1]), solid)) done++;
                break;
            }
        }
        return done;
    }

    /** Here and there about a room. */
    private int scatter(int n, String category, String name, int most, boolean solid) {
        List<int[]> all = squares(n);
        java.util.Collections.shuffle(all, r);
        int done = 0;
        for (int[] q : all) {
            if (done >= most) break;
            if (lookAt(q[0], q[1]) == MazeShape.WATER) continue;
            float off = solid ? 0.1f : 0.25f;
            if (put(category, name, q[0], q[1], (r.nextFloat() - 0.5f) * 2 * off, (r.nextFloat() - 0.5f) * 2 * off, 0f, r.nextInt(4) * 90f, solid)) done++;
        }
        return done;
    }

    /** In rows down a room, so far apart, clear of the walls. */
    private int rows(int n, String category, String name, int apart, int most, float turn, boolean solid) {
        int[] b = box(n);
        int done = 0;
        for (int y = b[1] + 1 + (b[3] - b[1] - 2) % apart / 2; y < b[3]; y += apart) {
            for (int x = b[0] + 1 + (b[2] - b[0] - 2) % apart / 2; x < b[2] && done < most; x += apart) {
                if (roomAt(x, y) == n && kindAt(x, y) == MazeShape.ROOM && lookAt(x, y) != MazeShape.WATER && put(category, name, x, y, 0f, 0f, 0f, turn, solid)) done++;
            }
        }
        return done;
    }

    /** The open square nearest a room's middle. */
    private int[] middle(int n) {
        int[] b = box(n), best = null;
        double least = 1e9;
        for (int[] q : squares(n)) {
            double far = Math.hypot(q[0] - (b[0] + b[2]) / 2.0, q[1] - (b[1] + b[3]) / 2.0);
            if (taken[at(q[0], q[1])] || far >= least) continue;
            least = far;
            best = q;
        }
        return best == null ? new int[] {b[0], b[1]} : best;
    }

    /** Hung from the roof over a room or a passage. */
    private void hang(String category, String name, int x, int y, float down) {
        thing(category, name, x + 0.5f, y + 0.5f, roofZ(x, y) + 0.5f - down, 0f);
    }

    private void mark(GenInfo.Markers what, int x, int y) {
        taken[at(x, y)] = true;
        made.editorMarkers.add(new EditorMarker(what, x, y));
    }

    // ------------------------------------------------------------------------------------------------ furnishing

    /** Torches first, then the rooms, the halls' bays and the niches, the passages' clutter, and last what lives and lies there. */
    void furnish() {
        if (f.index == m.floors - 1) {
            int[] q = m.roomOf(f, Maze.ORB);
            for (int b = -2; b <= 2; b++) for (int a = -2; a <= 2; a++) taken[s.at(Maze.square(q[0] + 2) + a, Maze.square(q[1] + 2) + b)] = true;
        }
        if (f.index == 0) {
            int x = (int) m.startPlaceX(), y = (int) m.startPlaceY();
            for (int b = -1; b <= 1; b++) for (int a = -1; a <= 1; a++) taken[s.at(x + a, y + b)] = true;
            for (int b = -1; b <= 1; b++) taken[s.at(Maze.EDGE, y - 1 + b)] = true;   // before the way out
        }
        doors();
        torches();
        for (int n = 0; n < f.rooms.size(); n++) if (box(n) != null) room(n);
        bays();
        niches();
        passages();
        lives();
    }

    private void doors() {
        for (int c = 0; c < m.n * m.n; c++) {
            int x = Maze.square(c % m.n), y = Maze.square(c / m.n);
            if (f.far[c] < 0) continue;
            if (f.east[c] && f.eastDoor[c]) door(x + 2, y, f.wide[c] & 1);
            if (f.south[c] && f.southDoor[c]) door(x, y + 2, f.wide[c] & 2);
        }
    }

    private void door(int x, int y, int wide) {
        if (wide == 0 && s.kindAt(x, y) == MazeShape.DOOR && r.nextFloat() < 0.5f) made.editorMarkers.add(new EditorMarker(GenInfo.Markers.door, x, y));
    }

    /** Torches on the walls of rooms and passages, spaced so that the dark between them is short. */
    private void torches() {
        if (f.index > 0) torch(m.stairs[f.index - 1].foot);
        if (f.index + 1 < m.floors) torch(m.stairs[f.index].head);
        List<int[]> all = new ArrayList<int[]>();
        for (int y = 2; y < part - 2; y++) for (int x = 2; x < part - 2; x++) if (s.kind[s.at(x, y)] == MazeShape.ROOM || s.kind[s.at(x, y)] == MazeShape.PASSAGE) all.add(new int[] {x, y});
        java.util.Collections.shuffle(all, r);
        // Rooms first, closer together.
        for (int pass = 0; pass < 2; pass++) {
            for (int[] q : all) {
                int i = s.at(q[0], q[1]);
                boolean room = s.kind[i] == MazeShape.ROOM;
                if (room != (pass == 0) || taken[i] || s.lift[i] != 0f || byDoor(q[0], q[1]) || off(q[0], q[1])) continue;
                boolean wall = false;
                for (int[] d : Maze.DIRS) wall |= s.kindAt(q[0] + d[0], q[1] + d[1]) == MazeShape.ROCK;
                if (wall && !near(q[0], q[1], room ? 5.5f : 6.5f)) light(q[0], q[1]);
            }
        }
    }

    private boolean near(int x, int y, float reach) {
        for (int[] o : lit) if (Math.hypot(o[0] - x, o[1] - y) < reach && clear(o[0], o[1], x, y)) return true;
        return false;
    }

    /** Whether one square is seen from another: a torch behind rock lights nothing here. */
    private boolean clear(int x, int y, int bx, int by) {
        int steps = 3 * Math.max(Math.abs(bx - x), Math.abs(by - y));
        for (int t = 1; t < steps; t++) if (s.kindAt(Math.round(x + (bx - x) * t / (float) steps), Math.round(y + (by - y) * t / (float) steps)) == MazeShape.ROCK) return false;
        return true;
    }

    private void light(int x, int y) {
        lit.add(new int[] {x, y});
        mark(GenInfo.Markers.torch, x, y);
    }

    /** One in a cell, on whichever of its squares has a wall. */
    private void torch(int cell) {
        for (int q = 0; q < 4; q++) {
            int x = Maze.square(cell % m.n) + q % 2, y = Maze.square(cell / m.n) + q / 2;
            for (int[] d : Maze.DIRS) {
                if (s.kindAt(x + d[0], y + d[1]) != MazeShape.ROCK || m.onStairs(f.index, x + d[0], y + d[1])) continue;
                light(x, y);
                return;
            }
        }
    }

    void room(int n) {
        int[] b = box(n);
        int what = whatOf(n);
        String set = setOf(n);
        int size = squares(n).size(), walls = Math.max(2, (int) Math.sqrt(size));
        float up = lampZ(n);
        int[] mid = middle(n);
        if (what == Maze.CLOSET) {
            closet(n, mid);
            return;
        }
        if (set == null) {   // the start's room, the orb's, a well's
            if (what == Maze.START) {
                along(n, "Breakables", "Barrel", 2, 0.25f, false);
                scatter(n, "Clutter", "Bones_1", 1, false);
                lamps(b, up, 0.8f, 0.55f, 0.3f, 5f);
            } else if (what == Maze.ORB) {
                along(n, cave() ? "Cave Sets" : "Generator", cave() ? "Crystal" : "Temple Brazier", 6, 0.4f, !cave());
                scatter(n, "Clutter", "Bones_1", 3, false);
                scatter(n, "Clutter", "Skull", 4, false);
            } else {
                if (cave()) along(n, "Misc Meshes", "Log", 2, 0.3f, false);
                else if (!sewer()) along(n, ruins() ? "Misc Meshes" : "Dungeon Sets", ruins() ? "Obelisk" : "Pilaster", 6, ruins() ? 0.2f : 0.13f, false);
                lamps(b, up, 0.5f, 0.5f, 0.45f, 5.5f);
            }
            return;
        }
        if (is(set, "library", "study")) {
            put("Generator", "Table Set", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            if (size > 60) rows(n, "Dungeon Sets", "Book Stacks", 4, 4, 0f, false);
            along(n, "Dungeon Sets", "Bookcase", is(set, "library") ? walls * 2 : 3, 0.13f, false);
            along(n, "Dungeon Sets", "Book Stacks", 2, 0.2f, false);
            along(n, "Furniture", "Painting_1", 1, 0.01f, false);
            scatter(n, "Clutter", "Candle_1", 3, false);
            lamps(b, up, 0.9f, 0.6f, 0.3f, 5f);
        } else if (is(set, "barracks")) {
            put("Generator", "Table Set", mid[0], mid[1], 0f, 0f, 0f, 90f, true);
            along(n, "Furniture", "Bed", walls, 0.26f, false);
            along(n, "Breakables", "Crate", 3, 0.26f, false);
            along(n, "Dungeon Sets", "Shelf Filled", 2, 0.13f, false);
            lamps(b, up, 0.7f, 0.45f, 0.25f, 4.5f);
        } else if (is(set, "mess")) {
            rows(n, "Generator", "Table Set", 4, Math.max(2, size / 18), 0f, true);
            along(n, "Breakables", "Barrel Horizontal Stand", 3, 0.32f, false);
            along(n, "Breakables", "Barrel", 2, 0.26f, false);
            along(n, "Dungeon Sets", "Shelf Filled", 2, 0.13f, false);
            scatter(n, "Clutter", "Tankard", 3, false);
            lamps(b, up, 1.0f, 0.65f, 0.3f, 6f);
        } else if (is(set, "store")) {
            along(n, "Breakables", "Crate", walls, 0.28f, false);
            along(n, "Breakables", "Barrel", walls, 0.28f, false);
            along(n, "Dungeon Sets", "Shelf Filled", 3, 0.13f, false);
            along(n, "Breakables", "LootCrate", 1 + r.nextInt(2), 0.28f, false);
            lamps(b, up, 0.6f, 0.42f, 0.25f, 4.5f);
        } else if (is(set, "cellar")) {
            along(n, "Breakables", "Barrel Horizontal Stand", walls + 1, 0.32f, false);
            rows(n, "Breakables", "Barrel", 3, 4, 0f, false);
            scatter(n, "Clutter", "Tankard", 2, false);
            scatter(n, "Clutter", "Candle_2", 2, false);
            lamps(b, up, 0.75f, 0.5f, 0.25f, 4.5f);
        } else if (is(set, "chapel")) {
            along(n, "Misc Meshes", "Altar", 1, 0.45f, true);
            rows(n, "Dungeon Sets", "Bench", 2, 4, 0f, false);
            along(n, "Furniture", "Painting_1", 2, 0.01f, false);
            scatter(n, "Clutter", "Candle_1", 4, false);
            lamps(b, up, 0.5f, 0.6f, 1.0f, 4.5f);
        } else if (is(set, "ruin")) {
            scatter(n, "Misc Meshes", "Rock Debris", 2 + size / 15, false);
            scatter(n, "Dungeon Sets", "Dirt Pile", 2, false);
            along(n, "Dungeon Sets", "Wood Post", 2, 0.2f, false);
            scatter(n, "Clutter", "Skeleton", 1, false);
            scatter(n, "Groups", "Grass clump", 3, false);
            lamps(b, up + 0.6f, 0.5f, 0.6f, 0.65f, 4.5f);
        } else if (is(set, "bones")) {
            scatter(n, "Clutter", "Bones_1", 3 + size / 15, false);
            scatter(n, "Clutter", "Skull", 3 + size / 15, false);
            scatter(n, "Clutter", "Skeleton", 2, false);
            along(n, "Clutter", "Bones_2", 4, 0.2f, false);
            creature(n);
            lamps(b, up, 0.8f, 0.3f, 0.2f, 4.5f);
        } else if (is(set, "shrine")) {
            put("Misc Meshes", "Altar", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            around(n, mid, 2, "Clutter", "Candle_1", false);
            rows(n, "Dungeon Sets", "Bench", 3, Math.max(4, size / 14), 0f, false);
            along(n, "Furniture", "Painting_1", 2, 0.01f, false);
            lamp(mid[0] + 0.5f, mid[1] + 0.5f, up, 0.5f, 0.6f, 1.1f, 5f);
        } else if (is(set, "crypt", "tombs")) {
            rows(n, "Misc Meshes", "Headstone", 3, Math.max(4, size / 12), 0f, false);
            scatter(n, "Clutter", "Skeleton", 2, false);
            scatter(n, "Clutter", "Candle_2", 4, false);
            along(n, "Misc Meshes", ruins() ? "Obelisk" : "Well", ruins() ? 4 : 0, 0.2f, false);
            lamps(b, up, 0.35f, 0.75f, 0.6f, 5.5f);
        } else if (is(set, "jail")) {
            jail(n, b);
        } else if (is(set, "arena")) {
            around(n, mid, 4, ruins() ? "Generator" : "Dungeon Sets", ruins() ? "Temple Brazier" : "Wood Post", ruins());
            scatter(n, "Clutter", "Bones_1", 5, false);
            scatter(n, "Clutter", "Skull", 4, false);
            scatter(n, "Clutter", "Skeleton", 1, false);
            for (int k = 0; k < 3; k++) creature(n);
            lamps(b, up + 0.5f, 1.2f, 0.45f, 0.25f, 7f);
        } else if (is(set, "gallery")) {
            along(n, "Furniture", "Painting_1", walls, 0.01f, false);
            along(n, "Furniture", "Painting_0", walls / 2, 0.01f, false);
            along(n, "Dungeon Sets", "Bench", 3, 0.21f, false);
            along(n, "Dungeon Sets", "Pilaster", 4, 0.13f, false);
            lamps(b, up, 0.95f, 0.75f, 0.45f, 6f);
        } else if (is(set, "crystals")) {
            for (int k = 0; k < 2 + size / 25; k++) scatter(n, r.nextInt(3) == 0 ? "Lights" : "Cave Sets", "Crystal", 2, false);
            for (int k = 0; k < 2 + size / 30; k++) {
                int[] at = any(n);
                if (at != null) hang("Cave Sets", "Hanging_Crystal", at[0], at[1], 0f);
            }
            lamps(b, up, 0.2f, 0.95f, 0.6f, 6f);
        } else if (is(set, "nest")) {
            along(n, "Breakables", "Spider_Egg", walls, 0.25f, false);
            scatter(n, "Breakables", "Spider_Egg", 3 + size / 25, false);
            scatter(n, "Clutter", "Bones_1", 3, false);
            scatter(n, "Clutter", "Skeleton", 1, false);
            creature(n);
            creature(n);
            lamps(b, up, 0.45f, 0.75f, 0.2f, 4.5f);
        } else if (is(set, "mine")) {
            for (int[] at : squares(n)) {
                int i = at(at[0], at[1]);
                if ((lookAt(at[0], at[1]) == MazeShape.RAIL_X || lookAt(at[0], at[1]) == MazeShape.RAIL_Y) && !taken[i] && r.nextFloat() < 0.2f) {
                    if (put("Misc Meshes", "Mine Cart", at[0], at[1], 0f, 0f, 0f, lookAt(at[0], at[1]) == MazeShape.RAIL_X ? 0f : 90f, true)) break;
                }
            }
            along(n, "Dungeon Sets", "Wood Beam Vertical", walls / 2, 0.26f, false);
            along(n, "Breakables", "Crate", 3, 0.28f, false);
            scatter(n, "Clutter", "Lantern", 2, false);
            lamps(b, up, 0.95f, 0.6f, 0.25f, 5.5f);
        } else if (is(set, "camp")) {
            put("Generator", "Campfire", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            around(n, mid, 2, "Misc Meshes", "Log", false);
            along(n, "Misc Meshes", "Tent", 2, 0.45f, true);
            scatter(n, "Clutter", "Bowl", 2, false);
            along(n, "Breakables", "Crate", 2, 0.28f, false);
        } else if (is(set, "pool", "cistern")) {
            along(n, cave() ? "Cave Sets" : "Breakables", cave() ? "Crystal" : "Barrel", 4, 0.28f, false);
            if (sewer()) along(n, "Generator", "Upward Pipe", 3, 0.28f, true);
            else along(n, "Misc Meshes", "Log", 2, 0.3f, false);
            for (int k = 0; k < 3; k++) {
                int[] at = any(n);
                if (at != null) hang("Particles", "Water Drip", at[0], at[1], 0f);
            }
            lamps(b, up, 0.25f, 0.6f, 1.0f, 6.5f);
        } else if (is(set, "grove")) {
            put("Misc Meshes", "Tree", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            scatter(n, "Breakables", "Bush", 3 + size / 25, false);
            scatter(n, "Groups", "Grass clump", 4 + size / 12, false);
            scatter(n, "Groups", "Fireflies", 2, false);
            along(n, "Misc Meshes", "Log", 2, 0.3f, false);
            lamps(b, up + 0.6f, 0.75f, 1.0f, 0.5f, 7f);
        } else if (is(set, "pipes")) {
            along(n, "Generator", "Upward Pipe", walls, 0.28f, true);
            along(n, "Generator", "Short Pipe", walls, 0.28f, true);
            for (int k = 0; k < 3; k++) {
                int[] at = any(n);
                if (at != null) hang("Particles", "Sewer Drip", at[0], at[1], 0f);
            }
            lamps(b, up, 0.4f, 0.8f, 0.45f, 5f);
        } else if (is(set, "den")) {
            put("Generator", "Campfire", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            along(n, "Furniture", "Bed", 3, 0.26f, false);
            along(n, "Breakables", "Barrel", 3, 0.28f, false);
            scatter(n, "Furniture", "Stool", 2, false);
            scatter(n, "Clutter", "Bones_1", 3, false);
            creature(n);
        } else if (is(set, "dump")) {
            along(n, "Misc Meshes", "Rock Debris", 4, 0.2f, false);
            scatter(n, "Dungeon Sets", "Dirt Pile", 4, false);
            scatter(n, "Breakables", "Barrel", 3, false);
            scatter(n, "Clutter", "Bones_2", 4, false);
            scatter(n, "Clutter", "Skull", 2, false);
            scatter(n, "Groups", "Flies", 2, false);
            lamps(b, up, 0.45f, 0.6f, 0.25f, 4.5f);
        } else if (is(set, "temple")) {
            put("Misc Meshes", "Temple Altar", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            around(n, mid, 2, "Generator", "Temple Brazier", true);
            along(n, "Misc Meshes", "Obelisk", 6, 0.2f, false);
            along(n, "Generator", "Temple Small Head", 3, 0.34f, true);
            lamp(mid[0] + 0.5f, mid[1] + 0.5f, up + 0.4f, 1.0f, 0.45f, 1.1f, 6.5f);
        } else if (is(set, "heads")) {
            along(n, "Generator", "Temple Small Head", walls, 0.34f, true);
            put("Generator", "Temple Brazier", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            scatter(n, "Breakables", "Pot", 3, false);
        } else if (is(set, "rubble")) {
            scatter(n, "Misc Meshes", "Temple Rock Debris", 3 + size / 20, false);
            along(n, "Architecture Meshes", "Large Column", 4, 0.27f, true);
            scatter(n, "Clutter", "Skeleton", 1, false);
            scatter(n, "Breakables", "Pot", 2, false);
            lamps(b, up + 0.6f, 0.55f, 0.65f, 0.7f, 5f);
        } else if (is(set, "treasury")) {
            along(n, "Breakables", "Pot", walls, 0.25f, false);
            along(n, "Breakables", "LootCrate", 2, 0.28f, false);
            scatter(n, "Clutter", "Gold", 5, false);
            creature(n);
            lamps(b, up, 1.2f, 0.95f, 0.35f, 5f);
        } else if (is(set, "fires")) {
            along(n, "Generator", "Temple Brazier", 6, 0.4f, true);
            along(n, "Misc Meshes", "Obelisk", 4, 0.2f, false);
        }
    }

    /** At the corners and sides of a square so far from a place. */
    private void around(int n, int[] mid, int far, String category, String name, boolean solid) {
        for (int c = 0; c < 4; c++) {
            int x = mid[0] + (c % 2 == 0 ? -far : far), y = mid[1] + (c / 2 == 0 ? -far : far);
            if (kindAt(x, y) == MazeShape.ROOM && roomAt(x, y) == n) put(category, name, x, y, 0f, 0f, 0f, c % 2 * 90f, solid);
        }
    }

    private int[] any(int n) {
        List<int[]> all = squares(n);
        return all.isEmpty() ? null : all.get(r.nextInt(all.size()));
    }

    private void creature(int n) {
        for (int tries = 0; tries < 30; tries++) {
            int[] q = any(n);
            if (q == null || taken[at(q[0], q[1])] || lookAt(q[0], q[1]) == MazeShape.WATER || byDoor(q[0], q[1])) continue;
            mark(GenInfo.Markers.monster, q[0], q[1]);
            return;
        }
    }

    /** Cells along one long wall: a row of bars two squares out, a gap left in every third, and what is left of who was kept there. */
    private void jail(int n, int[] b) {
        boolean alongX = b[2] - b[0] >= b[3] - b[1];
        int from = alongX ? b[0] : b[1], to = alongX ? b[2] : b[3], wall = alongX ? b[1] : b[0];
        for (int a = from; a <= to; a++) {
            boolean gap = (a - from) % 3 == 1;
            int x = alongX ? a : wall + 2, y = alongX ? wall + 2 : a;
            if (!gap && kindAt(x, y) == MazeShape.ROOM) put("Misc Meshes", "Bars", x, y, 0f, 0f, 0f, alongX ? 0f : 90f, true);
            if (!gap) continue;
            x = alongX ? a : wall;
            y = alongX ? wall : a;
            if (kindAt(x, y) == MazeShape.ROOM && r.nextFloat() < 0.8f) put("Clutter", r.nextBoolean() ? "Skeleton" : "Bones_1", x, y, 0f, 0f, 0f, 0f, false);
        }
        along(n, "Furniture", "Bed", 2, 0.26f, false);
        put("Furniture", "Table", middle(n)[0], middle(n)[1], 0f, 0f, 0f, 0f, true);
        lamp((b[0] + b[2] + 1) / 2f, (b[1] + b[3] + 1) / 2f, lampZ(n), 0.6f, 0.4f, 0.25f, 4.5f);
        creature(n);
    }

    /** A small room at the end of a passage: worth the walk. */
    private void closet(int n, int[] mid) {
        mark(GenInfo.Markers.loot, mid[0], mid[1]);
        float pick = r.nextFloat();
        if (pick < 0.35f) {
            scatter(n, "Clutter", "Skeleton", 1, false);
            scatter(n, "Clutter", "Candle_1", 1, false);
        } else if (pick < 0.7f) along(n, "Breakables", ruins() ? "Pot" : cave() ? "Spider_Egg" : "Crate", 2, 0.28f, false);
        else along(n, cave() ? "Cave Sets" : "Dungeon Sets", cave() ? "Crystal" : "Shelf Filled", 1, 0.15f, false);
    }

    /** What stands in the halls' bays, the same down both sides of a hall so that it reads as one. */
    private void bays() {
        int turn = r.nextInt(2);
        for (int n = 0; n < s.bays.size(); n++) {
            int[] q = s.bays.get(n);
            float off = 0.2f;
            float cx = (q[4] - q[0]) * 0.5f, cy = (q[5] - q[1]) * 0.5f;   // between the bay's two squares
            if (s.kindAt(q[0], q[1]) != MazeShape.PASSAGE || taken[s.at(q[0], q[1])] || taken[s.at(q[4], q[5])]) continue;
            boolean lamp = (n + turn) % 2 == 0;
            if (f.ruins()) {
                if (lamp) put("Generator", "Temple Brazier", q[0], q[1], cx + q[2] * 0.05f, cy + q[3] * 0.05f, 0f, 0f, true);
                else put("Misc Meshes", "Obelisk", q[0], q[1], cx + q[2] * off, cy + q[3] * off, 0f, 0f, false);
            } else if (f.cave()) put(lamp ? "Lights" : "Cave Sets", "Crystal", q[0], q[1], cx + q[2] * off, cy + q[3] * off, 0f, 0f, false);
            else if (f.sewer()) put("Generator", lamp ? "Short Pipe" : "Upward Pipe", q[0], q[1], q[2] * off, q[3] * off, 0f, turnTo(q[2], q[3]), true);
            else if (lamp) put("Furniture", "Painting_1", q[0], q[1], cx + q[2] * 0.48f, cy + q[3] * 0.48f, 0f, turnTo(q[2], q[3]), false);
            else put("Dungeon Sets", "Bench", q[0], q[1], cx + q[2] * 0.25f, cy + q[3] * 0.25f, 0f, turnTo(q[2], q[3]), false);
            taken[s.at(q[4], q[5])] = true;
            if (lamp && !f.ruins()) lamp(q[0] + 0.5f + cx, q[1] + 0.5f + cy, Maze.walk(f.index) + 1.4f, 0.7f, 0.55f, 0.35f, 3.5f);
        }
    }

    private void niches() {
        String[][] of = f.cave() ? new String[][] {{"Cave Sets", "Crystal"}, {"Breakables", "Spider_Egg"}, {"Clutter", "Skeleton"}}
                : f.sewer() ? new String[][] {{"Generator", "Short Pipe"}, {"Breakables", "Barrel"}, {"Clutter", "Bones_1"}}
                : f.ruins() ? new String[][] {{"Generator", "Temple Small Head"}, {"Misc Meshes", "Obelisk"}, {"Breakables", "Pot"}}
                : new String[][] {{"Breakables", "Barrel"}, {"Dungeon Sets", "Bookcase"}, {"Clutter", "Skeleton"}, {"Dungeon Sets", "Shelf Filled"}};
        for (int[] q : s.niches) {
            if (taken[s.at(q[0], q[1])]) continue;
            if (r.nextFloat() < 0.2f) {
                mark(GenInfo.Markers.loot, q[0], q[1]);
                lamp(q[0] + 0.5f, q[1] + 0.5f, Maze.walk(f.index) + 1f, 0.8f, 0.7f, 0.4f, 2.2f);
                continue;
            }
            String[] one = of[r.nextInt(of.length)];
            boolean solid = one[1].equals("Short Pipe") || one[1].equals("Temple Small Head");
            float off = one[1].equals("Bookcase") || one[1].equals("Shelf Filled") ? 0.36f : 0.1f;
            put(one[0], one[1], q[0], q[1], q[2] * off, q[3] * off, 0f, turnTo(q[2], q[3]), solid);
        }
    }

    /** A little along the passages' walls, and something overhead where they meet. */
    private void passages() {
        List<int[]> all = new ArrayList<int[]>();
        for (int y = 3; y < part - 3; y++) for (int x = 3; x < part - 3; x++) if (s.kind[s.at(x, y)] == MazeShape.PASSAGE && s.look[s.at(x, y)] != MazeShape.WATER) all.add(new int[] {x, y});
        java.util.Collections.shuffle(all, r);
        String[][] of = f.cave() ? new String[][] {{"Clutter", "Bones_1"}, {"Breakables", "Spider_Egg"}, {"Cave Sets", "Crystal"}, {"Misc Meshes", "Log"}}
                : f.sewer() ? new String[][] {{"Clutter", "Bones_2"}, {"Breakables", "Barrel"}, {"Dungeon Sets", "Dirt Pile"}, {"Clutter", "Skull"}}
                : f.ruins() ? new String[][] {{"Breakables", "Pot"}, {"Clutter", "Bones_1"}, {"Misc Meshes", "Temple Rock Debris"}, {"Clutter", "Skeleton"}}
                : new String[][] {{"Breakables", "Crate"}, {"Breakables", "Barrel"}, {"Clutter", "Bones_1"}, {"Furniture", "Painting_0"}, {"Furniture", "Painting_1"}, {"Dungeon Sets", "Pilaster"}, {"Dungeon Sets", "Dirt Pile"}, {"Clutter", "Skeleton"}, {"Dungeon Sets", "Book Stacks"}};
        int want = all.size() / 16;
        for (int[] q : all) {
            if (want <= 0) break;
            if (byDoor(q[0], q[1]) || !mayBlock(q[0], q[1]) || m.kept(f, Math.max(0, m.cellAt(q[0], q[1])))) continue;
            for (int[] d : Maze.DIRS) {
                if (s.kindAt(q[0] + d[0], q[1] + d[1]) != MazeShape.ROCK) continue;
                String[] one = of[r.nextInt(of.length)];
                float off = one[1].startsWith("Painting") ? 0.485f : one[1].equals("Pilaster") ? 0.37f : 0.22f;
                if (put(one[0], one[1], q[0], q[1], d[0] * off, d[1] * off, 0f, turnTo(d[0], d[1]), false)) want--;
                break;
            }
        }
        for (int[] q : s.crossings) {
            if (r.nextFloat() < 0.5f) continue;
            int x = q[0] + r.nextInt(2), y = q[1] + r.nextInt(2);
            if (off(x, y)) continue;
            if (f.cave()) hang("Cave Sets", "Hanging_Crystal", x, y, 0f);
            else if (!f.ruins()) hang("Decorations", "Hanging_Chain_" + (1 + r.nextInt(4)), x, y, 0f);
        }
    }

    /**
     * For a maze laid otherwise (MazeLayersBuild), through the hooks: what its niches hold (x, y and the way to the rock
     * behind; a fifth of them loot, lit), clutter along its passages' walls (one square in every so many), and something
     * hung where passages meet (the first square of the cell). The downward maze's own are furnish's, unchanged.
     */
    void dress(List<int[]> nicheList, List<int[]> meets, int every) {
        String[][] inNiche = cave() ? new String[][] {{"Cave Sets", "Crystal"}, {"Breakables", "Spider_Egg"}, {"Clutter", "Skeleton"}}
                : sewer() ? new String[][] {{"Generator", "Short Pipe"}, {"Breakables", "Barrel"}, {"Clutter", "Bones_1"}}
                : ruins() ? new String[][] {{"Generator", "Temple Small Head"}, {"Misc Meshes", "Obelisk"}, {"Breakables", "Pot"}}
                : new String[][] {{"Breakables", "Barrel"}, {"Dungeon Sets", "Bookcase"}, {"Clutter", "Skeleton"}, {"Dungeon Sets", "Shelf Filled"}};
        for (int[] q : nicheList) {
            if (taken[at(q[0], q[1])] || off(q[0], q[1])) continue;
            if (r.nextFloat() < 0.2f) {
                mark(GenInfo.Markers.loot, q[0], q[1]);
                lamp(q[0] + 0.5f, q[1] + 0.5f, walkZ() + 0.9f, 0.8f, 0.7f, 0.4f, 2.2f);
                continue;
            }
            String[] one = inNiche[r.nextInt(inNiche.length)];
            boolean solid = one[1].equals("Short Pipe") || one[1].equals("Temple Small Head");
            float off = one[1].equals("Bookcase") || one[1].equals("Shelf Filled") ? 0.36f : 0.1f;
            put(one[0], one[1], q[0], q[1], q[2] * off, q[3] * off, 0f, turnTo(q[2], q[3]), solid);
        }
        List<int[]> all = new ArrayList<int[]>();
        for (int y = 3; y < part - 3; y++) {
            for (int x = 3; x < part - 3; x++) if (kindAt(x, y) == MazeShape.PASSAGE && !holeAt(x, y) && !off(x, y) && lookAt(x, y) != MazeShape.WATER) all.add(new int[] {x, y});
        }
        java.util.Collections.shuffle(all, r);
        String[][] of = cave() ? new String[][] {{"Clutter", "Bones_1"}, {"Breakables", "Spider_Egg"}, {"Cave Sets", "Crystal"}, {"Misc Meshes", "Log"}}
                : sewer() ? new String[][] {{"Clutter", "Bones_2"}, {"Breakables", "Barrel"}, {"Dungeon Sets", "Dirt Pile"}, {"Clutter", "Skull"}}
                : ruins() ? new String[][] {{"Breakables", "Pot"}, {"Clutter", "Bones_1"}, {"Misc Meshes", "Temple Rock Debris"}, {"Clutter", "Skeleton"}}
                : new String[][] {{"Breakables", "Crate"}, {"Breakables", "Barrel"}, {"Clutter", "Bones_1"}, {"Furniture", "Painting_0"}, {"Furniture", "Painting_1"}, {"Dungeon Sets", "Pilaster"}, {"Dungeon Sets", "Dirt Pile"}, {"Clutter", "Skeleton"}, {"Dungeon Sets", "Book Stacks"}};
        int want = all.size() / Math.max(1, every);
        for (int[] q : all) {
            if (want <= 0) break;
            if (byDoor(q[0], q[1]) || !mayBlock(q[0], q[1])) continue;
            for (int[] d : Maze.DIRS) {
                if (kindAt(q[0] + d[0], q[1] + d[1]) != MazeShape.ROCK) continue;
                String[] one = of[r.nextInt(of.length)];
                float off = one[1].startsWith("Painting") ? 0.485f : one[1].equals("Pilaster") ? 0.37f : 0.22f;
                if (put(one[0], one[1], q[0], q[1], d[0] * off, d[1] * off, 0f, turnTo(d[0], d[1]), false)) want--;
                break;
            }
        }
        for (int[] q : meets) {
            if (r.nextFloat() < 0.4f) continue;
            int x = q[0] + r.nextInt(2), y = q[1] + r.nextInt(2);
            if (off(x, y) || kindAt(x, y) != MazeShape.PASSAGE) continue;
            if (cave()) hang("Cave Sets", "Hanging_Crystal", x, y, 0f);
            else if (!ruins()) hang("Decorations", "Hanging_Chain_" + (1 + r.nextInt(4)), x, y, 0f);
        }
    }

    /** Monsters and things to find, on the ground left free; none where the player comes onto the floor. */
    private void lives() {
        int[] near = steps();
        List<int[]> all = new ArrayList<int[]>();
        for (int y = 3; y < part - 3; y++) {
            for (int x = 3; x < part - 3; x++) {
                int i = s.at(x, y);
                if ((s.kind[i] == MazeShape.ROOM || s.kind[i] == MazeShape.PASSAGE) && !taken[i] && s.look[i] != MazeShape.WATER && near[i] > 14 && !off(x, y) && !byDoor(x, y)) all.add(new int[] {x, y});
            }
        }
        java.util.Collections.shuffle(all, r);
        int monsters = Math.max(4, m.n * m.n / 48), loot = Math.max(2, m.n * m.n / 110), piles = monsters;
        for (int[] q : all) {
            int i = s.at(q[0], q[1]);
            int[] room = s.room[i] < 0 ? null : f.rooms.get(s.room[i]);
            if (taken[i] || room != null && (room[4] == Maze.ORB || room[4] == Maze.START || room[4] == Maze.CLOSET)) continue;
            if (f.index + 1 < m.floors && Math.abs(q[0] - m.stairs[f.index].midX()) + Math.abs(q[1] - m.stairs[f.index].midY()) < 6f) continue;
            if (monsters > 0 && (room != null || r.nextFloat() < 0.5f)) {
                mark(GenInfo.Markers.monster, q[0], q[1]);
                monsters--;
            } else if (loot > 0 && room != null) {
                mark(GenInfo.Markers.loot, q[0], q[1]);
                loot--;
            } else if (piles > 0) {
                mark(GenInfo.Markers.decorPile, q[0], q[1]);
                piles--;
            }
        }
        // The furthest closet holds the floor's secret thing as well.
        int[] best = null;
        int most = -1;
        for (int[] q : f.rooms) {
            int c = m.at(q[0], q[1]);
            if (q[4] != Maze.CLOSET || f.far[c] <= most) continue;
            most = f.far[c];
            best = q;
        }
        for (int q = 0; best != null && q < 4; q++) {
            int x = Maze.square(best[0]) + q % 2, y = Maze.square(best[1]) + q / 2;
            if (taken[s.at(x, y)]) continue;
            mark(GenInfo.Markers.secret, x, y);
            break;
        }
    }

    /** Squares walked from where the player comes onto the floor. */
    private int[] steps() {
        int[] out = new int[part * part];
        Arrays.fill(out, -1);
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        int start = s.at(Maze.square(f.in % m.n), Maze.square(f.in / m.n));
        out[start] = 0;
        todo.add(start);
        while (!todo.isEmpty()) {
            int c = todo.poll();
            for (int[] d : Maze.DIRS) {
                int x = c % part + d[0], y = c / part + d[1];
                if (!MazeShape.open(s.kindAt(x, y)) || out[s.at(x, y)] >= 0) continue;
                out[s.at(x, y)] = out[c] + 1;
                todo.add(s.at(x, y));
            }
        }
        return out;
    }
}
