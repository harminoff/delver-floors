package delverfloors;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The plan of the castle (Castle, CASTLE.md): a square keep sunk in the ground, got into at the top, its floors packed
 * with rooms that share their walls, with no passages between them. From the settings alone, with nothing of the game's in
 * it, so that the level, the chasers' ways, the map and a loaded save each make it again, and it can be swept outside the
 * game (main).
 *
 * 1. The keep is the same square on every floor, with a tower at each corner standing out of it. A stair winds down
 *    inside one of the towers from each floor to the next, never the tower the last one came down, most often the one
 *    across the keep from it. The other towers are rooms.
 * 2. Each floor is a storey of the castle with a use (STOREYS), in the order one would go down through them: the gatehouse,
 *    the great hall, the lord's chambers, the garrison, the cellars, the cisterns, the dungeons, the crypts.
 * 3. Halls two floors high: the same rectangle on two floors, the upper a gallery round a hole over the lower.
 * 4. Places for the game's own hand-made rooms (`pieces` of them a floor, HANDMADE), 17 squares a side with their walls.
 *    Which room goes in one is the builder's to choose (CastleRooms); the plan says only where, and which of its sides have
 *    a door, always at the middle, where those rooms have their ways in.
 * 5. A storey's suites are laid next (a kitchen with its pantry and buttery beside it), then more rooms of its kind
 *    until nothing more fits, each where it touches the most wall already there. Then rooms grow into what gaps are left,
 *    and the smallest gaps become closets, some of them behind a hidden door.
 * 6. Doors: a suite's own first, then as few as join every room, then some more for ways round. A room that only serves
 *    another (LEAVES) has one door and is never the way on.
 *
 * From Settings.castle 3 (`grid`) the keep is a square of places, each the size of one of the game's rooms, side by side
 * with the walls between them shared, and most of them have one of those rooms in (layPlaces). A place at a corner has a
 * stair's tower with a room bent round it; a hall two floors high fills one; the start's and what few are the castle's own
 * are filled with a suite as above.
 */
final class CastlePlan {
    /** Height from one floor to the next, and where the bands are split and a body crosses, below the floor above: as the maze. */
    static final float DROP = Maze.DROP, SPLIT_BELOW = Maze.SPLIT_BELOW, CROSS_BELOW = Maze.CROSS_BELOW;
    /** A tower is so many squares wide inside, and stands so far out of the keep. */
    static final int TOWER = 8;
    /** A tower's stair: this many rises from the floor above to the floor below, one to a square but at the corners. */
    static final int RISES = 15;
    static final float STEP = DROP / RISES;
    /** What a square is, while rooms are laid. */
    private static final byte FREE = 0, WALL = 1, ROOM = 2;
    /** What a room is for. */
    static final int PLAIN = 0, START = 1, ORB = 2, GALLERY = 3, HALL = 4, STAIR = 5, TURRET = 6, CLOSET = 7, HANDMADE = 8, LANDING = 9;
    /** One of the game's rooms is so wide inside its outer ring, which is the wall it shares with its neighbours; its ways in are so far along that ring. */
    static final int SHORTEST = 4;   // the fewest rooms from the way in to the way on, if it can be had
    static final int INSIDE = Maze.PIECE_WIDE - 2, WAY0 = 7, WAY1 = 9;
    /** From one place to the next: a room and the wall it shares. */
    static final int PLACE = INSIDE + 1;
    /** What a square is laid with, besides MazeShape's: two stones by turns, as a chequered floor. */
    static final byte CHEQUER = 7;
    /** What is in a doorway: nothing (a square wide, or two), a door, a hidden door. */
    static final int OPEN = 0, ARCH = 1, DOOR = 2, HIDDEN = 3;

    // ------------------------------------------------------------------------------------------------ what a castle has

    /** A room wanted: what it is, its sides inside (the shorter and the longer, at least and at most), and what goes beside it. */
    private static final class Want {
        final String set;
        final int a0, a1, b0, b1;
        final Want[] near;

        Want(String set, int a0, int a1, int b0, int b1, Want... near) {
            this.set = set;
            this.a0 = a0;
            this.a1 = a1;
            this.b0 = b0;
            this.b1 = b1;
            this.near = near;
        }
    }

    private static Want w(String set, int a0, int a1, int b0, int b1, Want... near) {
        return new Want(set, a0, a1, b0, b1, near);
    }

    /** A storey: its name, the game's theme it is made in, its hall two floors high, its towers' rooms, its suites, what fills the rest. */
    static final class Storey {
        final String name, theme, hall;
        final String[] towers;
        final Want[] suites, rest;

        Storey(String name, String theme, String hall, String[] towers, Want[] suites, Want[] rest) {
            this.name = name;
            this.theme = theme;
            this.hall = hall;
            this.towers = towers;
            this.suites = suites;
            this.rest = rest;
        }
    }

    private static final Want PRIVY = w("privy", 3, 3, 3, 3), PANTRY = w("pantry", 3, 4, 3, 4), WARDROBE = w("wardrobe", 3, 3, 3, 4), CELL = w("cell", 3, 3, 3, 4);

    static final Storey[] STOREYS = {
        new Storey("The Gatehouse", "dungeon", "greathall", new String[] {"guardroom", "armoury", "study"}, new Want[] {
            w("guardroom", 5, 6, 6, 7, w("armoury", 4, 5, 5, 6), CELL),
            w("barracks", 5, 6, 7, 9, PRIVY),
            w("workshop", 5, 6, 6, 8, w("store", 4, 4, 4, 6)),
            w("chapel", 5, 6, 7, 9),
            w("store", 5, 6, 7, 8),
            w("mess", 6, 7, 7, 9, PANTRY)},
            new Want[] {w("barracks", 5, 6, 6, 8), w("guardroom", 5, 6, 5, 6), w("store", 4, 5, 5, 6), w("study", 4, 5, 5, 6), w("workshop", 5, 5, 6, 7)}),
        new Storey("The Great Hall", "dungeon", "greathall", new String[] {"study", "shrine", "parlour"}, new Want[] {
            w("greathall", 9, 10, 13, 15),
            w("kitchen", 6, 7, 7, 8, PANTRY, w("cellar", 4, 5, 5, 6), w("store", 3, 4, 4, 5)),
            w("throne", 7, 8, 10, 12, w("treasury", 4, 4, 4, 5), WARDROBE),
            w("garden", 7, 8, 8, 9),
            w("parlour", 5, 6, 6, 7, w("study", 4, 5, 4, 5)),
            w("gallery", 4, 4, 9, 11)},
            new Want[] {w("parlour", 5, 6, 6, 7), w("guardroom", 5, 5, 5, 6), w("study", 4, 5, 5, 6), w("mess", 6, 6, 7, 8), w("chapel", 5, 5, 6, 7), w("store", 4, 4, 5, 6)}),
        new Storey("The Lord's Chambers", "dungeon", "library", new String[] {"study", "shrine", "bedchamber"}, new Want[] {
            w("solar", 7, 8, 8, 9, WARDROBE, PRIVY, w("chapel", 4, 4, 5, 6)),
            w("library", 7, 8, 9, 11, w("study", 4, 5, 5, 6)),
            w("bedchamber", 5, 6, 6, 7, PRIVY),
            w("bedchamber", 5, 6, 6, 7, WARDROBE),
            w("bath", 5, 6, 6, 7),
            w("gallery", 4, 4, 9, 11),
            w("parlour", 6, 6, 7, 8)},
            new Want[] {w("bedchamber", 5, 5, 5, 6), w("parlour", 5, 6, 6, 7), w("study", 4, 5, 5, 6), w("bedchamber", 5, 6, 6, 7), w("chapel", 4, 5, 6, 7), w("guardroom", 5, 5, 5, 6)}),
        new Storey("The Garrison", "dungeon", "training", new String[] {"armoury", "guardroom", "store"}, new Want[] {
            w("training", 9, 10, 10, 12),
            w("barracks", 5, 6, 8, 10, PRIVY, WARDROBE),
            w("armoury", 5, 6, 7, 8, w("store", 3, 4, 4, 5)),
            w("mess", 7, 8, 8, 10, w("kitchen", 5, 6, 6, 7, PANTRY)),
            w("workshop", 6, 6, 7, 8),
            w("barracks", 5, 6, 7, 9, PRIVY),
            w("guardroom", 5, 6, 6, 7, CELL, CELL)},
            new Want[] {w("barracks", 5, 6, 6, 8), w("guardroom", 5, 6, 5, 6), w("store", 4, 5, 5, 6), w("armoury", 4, 5, 5, 6), w("workshop", 5, 5, 6, 7)}),
        new Storey("The Cellars", "dungeon", "cellar", new String[] {"store", "cellar", "ruin"}, new Want[] {
            w("cellar", 7, 8, 9, 11, w("store", 3, 4, 4, 5)),
            w("kitchen", 6, 7, 7, 8, PANTRY, PANTRY),
            w("store", 6, 7, 7, 9, w("treasury", 4, 4, 4, 4)),
            w("workshop", 6, 6, 7, 8),
            w("den", 5, 6, 6, 7),
            w("cellar", 5, 6, 7, 9)},
            new Want[] {w("store", 5, 6, 5, 7), w("cellar", 4, 5, 6, 7), w("ruin", 5, 6, 6, 7), w("store", 4, 5, 5, 6), w("den", 5, 5, 5, 6)}),
        new Storey("The Cisterns", "sewer", "cistern", new String[] {"cistern", "den", "bones"}, new Want[] {
            w("cistern", 9, 10, 10, 12),
            w("pipes", 5, 5, 8, 10, w("store", 3, 4, 4, 5)),
            w("shrine", 7, 8, 7, 9, w("treasury", 4, 4, 4, 4)),
            w("den", 5, 6, 6, 7),
            w("cistern", 6, 7, 7, 8),
            w("dump", 5, 6, 6, 7)},
            new Want[] {w("pipes", 5, 6, 6, 7), w("dump", 5, 5, 5, 6), w("cellar", 4, 5, 6, 7), w("bones", 5, 5, 5, 6), w("cistern", 6, 6, 6, 7), w("ruin", 5, 5, 6, 7), w("store", 4, 4, 5, 6)}),
        new Storey("The Dungeons", "dungeon", "torture", new String[] {"guardroom", "bones", "torture"}, new Want[] {
            w("jail", 6, 7, 9, 11),
            w("guardroom", 5, 6, 7, 9, CELL, CELL, CELL),
            w("torture", 7, 8, 7, 9, CELL, w("bones", 4, 4, 4, 5)),
            w("jail", 6, 6, 8, 10),
            w("guardroom", 5, 6, 7, 8, CELL, CELL, w("armoury", 4, 5, 5, 5)),
            w("crypt", 6, 7, 7, 8)},
            new Want[] {w("jail", 5, 6, 6, 8), w("bones", 4, 5, 5, 6), w("guardroom", 5, 5, 5, 6), w("ruin", 5, 5, 6, 7), w("store", 4, 4, 5, 6), w("crypt", 5, 6, 6, 7)}),
        new Storey("The Crypts", "ruins", "temple", new String[] {"heads", "shrine", "tombs"}, new Want[] {
            w("temple", 9, 9, 9, 11, w("treasury", 4, 4, 4, 5)),
            w("tombs", 7, 8, 8, 10, w("bones", 4, 4, 4, 5)),
            w("heads", 5, 6, 7, 8),
            w("fires", 5, 6, 8, 9),
            w("tombs", 6, 7, 7, 9, w("treasury", 4, 4, 4, 4)),
            w("rubble", 6, 7, 7, 8)},
            new Want[] {w("tombs", 5, 6, 6, 8), w("rubble", 5, 5, 6, 7), w("heads", 5, 5, 5, 6), w("bones", 4, 5, 5, 6), w("fires", 5, 5, 6, 7), w("shrine", 5, 6, 6, 7)})};

    /** Rooms that serve another: one door, and never the way on. */
    private static final List<String> LEAVES = Arrays.asList("privy", "pantry", "wardrobe", "cell", "treasury", "closet");
    /** Rooms wide enough to be opened onto by an arch. */
    private static final List<String> GRAND = Arrays.asList("greathall", "throne", "training", "gallery", "galleryround", "temple", "cistern", "mess", "garden", "gatehouse", "orbhall", "handmade");

    static boolean leaf(String set) {
        return LEAVES.contains(set);
    }

    // ------------------------------------------------------------------------------------------------ what a plan is

    static final class Room {
        final int id, x0, y0;
        int x1, y1;
        final int what;
        final String set;
        /** The room it was laid beside to serve, or -1; and whether its one door is hidden. */
        int of = -1;
        boolean secret;
        int shape;
        float roof;
        /** For a room with doors: how many rooms are walked through from where the player comes onto the floor (-1: not got to). */
        int far = -1;
        /** The longest its sides may grow to. */
        int mostW, mostD;

        Room(int id, int x0, int y0, int w, int d, int what, String set) {
            this.id = id;
            this.x0 = x0;
            this.y0 = y0;
            x1 = x0 + w - 1;
            y1 = y0 + d - 1;
            this.what = what;
            this.set = set;
            mostW = w + 2;
            mostD = d + 2;
        }

        /** The same room before anything was laid round it. */
        Room(Room q) {
            this(q.id, q.x0, q.y0, q.w(), q.d(), q.what, q.set);
            of = q.of;
            mostW = q.mostW;
            mostD = q.mostD;
        }

        int w() {
            return x1 - x0 + 1;
        }

        int d() {
            return y1 - y0 + 1;
        }

        boolean leaf() {
            return what == CLOSET || CastlePlan.leaf(set);
        }
    }

    /** A way through the wall between two rooms: its square, the way from a to b, and what is in it. */
    static final class Door {
        final int x, y, dx, dy, a, b, what;

        Door(int x, int y, int dx, int dy, int a, int b, int what) {
            this.x = x;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
            this.a = a;
            this.b = b;
            this.what = what;
        }

        /** An arch is two squares wide: the second is one on, along the wall. */
        boolean at(int px, int py) {
            return px == x && py == y || what == ARCH && px == x + Math.abs(dy) && py == y + Math.abs(dx);
        }
    }

    static final class Floor {
        int index;
        Storey storey;
        final List<Room> rooms = new ArrayList<Room>();
        final List<Door> doors = new ArrayList<Door>();
        /** Each square's room, or -1; what it is (MazeShape's kinds), what it is laid with, its ground and roof over the floor's height. */
        int[] room;
        byte[] kind, look;
        float[] lift, roof;
        /** The room the player comes onto the floor in: the start's, or the tower's the stair comes down in. */
        int in;
        /** The tower's room its stair down is in, or -1 on the last floor. */
        int down = -1;
        int loops, share;

        int walkedTo() {
            int n = 0;
            for (Room q : rooms) if (q.far >= 0) n++;
            return n;
        }
    }

    /**
     * A stair winding down a tower, round a solid middle four squares wide: two squares wide, a landing at the top by the
     * keep's side, three flights of four treads with a turn at each corner, and a landing at the foot, also by the keep's
     * side, a wall between the two. Its squares are worked out in the north-west tower's own places (u, v), and turned
     * over for the others.
     */
    static final class Stair {
        final int upper, tower, x0, y0;
        private final boolean flipX, flipY;

        Stair(int upper, int tower, int x0, int y0) {
            this.upper = upper;
            this.tower = tower;
            this.x0 = x0;
            this.y0 = y0;
            flipX = tower % 2 == 1;
            flipY = tower / 2 == 1;
        }

        /** How many rises down from the floor above a local square is: 0 the top landing, RISES the foot's; -1 rock or not in the tower. */
        int level(int x, int y) {
            int u = x - x0, v = y - y0;
            if (u < 0 || v < 0 || u >= TOWER || v >= TOWER) return -1;
            if (flipX) u = TOWER - 1 - u;
            if (flipY) v = TOWER - 1 - v;
            if (u >= 6) return v <= 3 ? 0 : v == 4 ? -1 : RISES;
            if (v < 2) return u >= 2 ? 6 - u : 5;
            if (u < 2) return v <= 5 ? 4 + v : 10;
            return v >= 6 ? 9 + u : -1;
        }

        boolean tread(int x, int y) {
            int l = level(x, y);
            return l > 0 && l < RISES;
        }

        float height(int level) {
            return walk(upper) - STEP * level;
        }

        /** Its whole way down, from the middle of the top landing to the middle of the foot's. */
        static final float LONG = 20f;

        /** How far along the way down a local place is. */
        float along(float x, float y) {
            float u = x - x0, v = y - y0;
            if (flipX) u = TOWER - u;
            if (flipY) v = TOWER - v;
            if (u >= 6f && v < 4.5f) return v > 2f ? 3f - v : 2f + (7f - u);
            if (v < 2f) return u > 2f ? 2f + (7f - u) : 8f;
            if (u < 2f) return v < 6f ? 8f + (v - 1f) : 14f;
            return 14f + (u - 1f);
        }

        /** The local place in the middle of the stair so far along the way down. */
        void place(float along, float[] to) {
            float s = Math.max(0f, Math.min(LONG, along)), u, v;
            if (s < 2f) {
                u = 7f;
                v = 3f - s;
            } else if (s < 8f) {
                u = 7f - (s - 2f);
                v = 1f;
            } else if (s < 14f) {
                u = 1f;
                v = 1f + (s - 8f);
            } else {
                u = 1f + (s - 14f);
                v = 7f;
            }
            to[0] = x0 + (flipX ? TOWER - u : u);
            to[1] = y0 + (flipY ? TOWER - v : v);
        }
    }

    /** A hole in the gallery of floor upper, over the hall below: its first square and its size. */
    static final class Hole {
        final int upper, x, y, w, d, gallery, hall;

        Hole(int upper, int x, int y, int w, int d, int gallery, int hall) {
            this.upper = upper;
            this.x = x;
            this.y = y;
            this.w = w;
            this.d = d;
            this.gallery = gallery;
            this.hall = hall;
        }

        boolean at(int px, int py) {
            return px >= x && py >= y && px < x + w && py < y + d;
        }
    }

    final long seed;
    final int floors, part, lo, hi, tangle, wells;
    /** How many of the game's rooms a floor is to have (0 in a castle laid the first way). */
    final int pieces;
    /** Whether the keep is laid as places for the game's rooms, `side` of them a side; then `pieces` is 1 about half of them, 2 nearly all, 3 all there are. */
    final boolean grid;
    private final int side;
    /** How far a tower stands out of the keep, and how wide a gallery is round its hole. */
    final int out, rim;
    final Floor[] floor;
    final Stair[] stairs;
    final List<Hole> holes = new ArrayList<Hole>();
    /** The orb's room, on the last floor, and the start's, on the first. */
    int orbRoom = -1, startRoom = -1;
    /** Why tries failed, for the sweeps. */
    static final java.util.Map<String, Integer> why = new java.util.TreeMap<String, Integer>();

    static float walk(int k) {
        return -0.5f - DROP * k;
    }

    private CastlePlan(long seed, int floors, int size, int tangle, int wells, int pieces, boolean grid) {
        this.seed = seed;
        this.floors = floors;
        this.tangle = tangle;
        this.wells = wells;
        this.pieces = pieces;
        part = 17 * size;
        this.grid = grid;
        side = size;
        out = grid ? 1 : 2;
        rim = grid ? 3 : 2;
        int wide = PLACE * side - 1;
        lo = grid ? (part - wide) / 2 : 4 + 2 * (size - 3);
        hi = grid ? lo + wide - 1 : part - 1 - lo;
        floor = new Floor[floors];
        stairs = new Stair[Math.max(0, floors - 1)];
    }

    static CastlePlan plan(Settings s) {
        if (s.castle >= 3) return plan(s.seed, s.floors, s.size, s.tangle, s.wells, s.chambers + 1, true);
        return plan(s.seed, s.floors, s.size, s.tangle, s.wells, s.castle == 2 ? pieces(s.size, s.chambers) : 0, false);
    }

    /** How many of the game's rooms to a floor of a size, laid the second way: few, a third of the floor or so, or as many as go in. */
    static int pieces(int size, int many) {
        int normal = 2 * (size - 2);
        return many == 0 ? size - 2 : many == 1 ? normal : normal * 2;
    }

    static CastlePlan plan(long seed, int floors, int size, int tangle, int wells, int pieces, boolean grid) {
        for (int attempt = 0; attempt < 100; attempt++) {
            CastlePlan c = new CastlePlan(seed, floors, size, tangle, wells, pieces, grid);
            String wrong = c.lay(attempt);
            if (wrong == null) return c;
            Integer n = why.get(wrong);
            why.put(wrong, n == null ? 1 : n + 1);
        }
        throw new IllegalStateException("no castle could be laid in 100 tries");
    }

    int at(int x, int y) {
        return x + y * part;
    }

    /** Which storey of the castle floor k of so many is: the first and the last always, the rest spread between. */
    static Storey storeyOf(int k, int floors) {
        int n = STOREYS.length;
        return STOREYS[floors <= 1 ? n - 1 : floors >= n ? k * n / floors : Math.round(k * (n - 1) / (float) (floors - 1))];
    }

    /** Whether floor k has a hole at a local square. */
    boolean hole(int k, int x, int y) {
        for (Hole h : holes) if (h.upper == k && h.at(x, y)) return true;
        return false;
    }

    /** Whether a local square of floor k is in two floors' parts: in a stair's tower, a hole, or the ground under one. */
    boolean shared(int k, int x, int y) {
        for (int s = Math.max(0, k - 1); s <= k && s + 1 < floors; s++) if (stairs[s].level(x, y) >= 0) return true;
        return hole(k, x, y) || k > 0 && hole(k - 1, x, y);
    }

    /** How many doorways on from the room under (or over) an opening another floor may be seen: two, for a body falling into a hall, its eye already under the slab. */
    static final int SEEN_DOORS = 2;
    private boolean[][][] seen;

    /**
     * The squares of a floor that can be seen from another: the rooms the openings between them lead to, the rooms a doorway
     * or two on from those, and the walls round them. Further off than one floor, only through a room that can itself be
     * seen and has an opening of its own. The rooms of a castle are shut off from each other, so this is a small part of a
     * floor, and nothing of the rest need be drawn (Layout.mayShow, ThingsSeen).
     */
    boolean[] seen(int from, int k) {
        if (seen == null) seen = new boolean[floors][floors][];
        if (seen[from][k] != null) return seen[from][k];
        boolean[] rooms = null;
        int step = k > from ? 1 : -1;
        for (int f = from; f != k; f += step) {
            int upper = Math.min(f, f + step), next = f + step;
            boolean[] to = new boolean[floor[next].rooms.size()];
            for (Room q : floor[next].rooms) {
                // Its opening is in the same squares on both floors, so the room here is found by a square of it.
                Stair s = stairs[upper];
                for (int y = q.y0; y <= q.y1 && !to[q.id]; y++) {
                    for (int x = q.x0; x <= q.x1; x++) {
                        if (floor[next].room[at(x, y)] != q.id || s.level(x, y) < 0 && !hole(upper, x, y)) continue;
                        int here = floor[f].room[at(x, y)];
                        if (rooms == null || here >= 0 && rooms[here]) {
                            to[q.id] = true;
                            break;
                        }
                    }
                }
            }
            for (int i = 0; i < (f == from ? SEEN_DOORS : 1); i++) {
                boolean[] on = to.clone();
                for (Door d : floor[next].doors) if (to[d.a] || to[d.b]) on[d.a] = on[d.b] = true;
                to = on;
            }
            rooms = to;
        }
        boolean[] out = new boolean[part * part];
        for (int y = 0; y < part; y++) {
            for (int x = 0; x < part; x++) {
                int q = floor[k].room[at(x, y)];
                if (q < 0 || rooms != null && !rooms[q]) continue;
                for (int by = Math.max(0, y - 1); by <= Math.min(part - 1, y + 1); by++)
                    for (int bx = Math.max(0, x - 1); bx <= Math.min(part - 1, x + 1); bx++) out[at(bx, by)] = true;
            }
        }
        return seen[from][k] = out;
    }

    /** The stair whose tower a local square of floor k is in, or null. */
    Stair stairAt(int k, int x, int y) {
        for (int s = Math.max(0, k - 1); s <= k && s + 1 < floors; s++) {
            Stair t = stairs[s];
            if (x >= t.x0 && y >= t.y0 && x < t.x0 + TOWER && y < t.y0 + TOWER) return t;
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------------ laying it

    /** While a floor is laid: what each square is. */
    private byte[][] used;

    private String lay(int attempt) {
        Random r = new Random(Dungeon.mix(seed, 800, attempt));
        used = new byte[floors][];
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k] = new Floor();
            f.index = k;
            f.storey = storeyOf(k, floors);
            f.room = new int[part * part];
            Arrays.fill(f.room, -1);
            byte[] u = used[k] = new byte[part * part];
            Arrays.fill(u, WALL);
            if (grid) continue;
            for (int y = lo; y <= hi; y++) for (int x = lo; x <= hi; x++) u[at(x, y)] = FREE;
            for (int t = 0; t < 4; t++) {
                int tx = towerX(t), ty = towerY(t);
                for (int y = ty - 1; y <= ty + TOWER; y++) for (int x = tx - 1; x <= tx + TOWER; x++) u[at(x, y)] = WALL;
            }
        }
        // The way in is in the middle of the west side, so the first stair is in one of the east towers.
        int last = -1;
        int[] tower = new int[floors];
        Arrays.fill(tower, -1);
        for (int k = 0; k + 1 < floors; k++) {
            int t = last < 0 ? 1 + 2 * r.nextInt(2) : r.nextFloat() < 0.6f ? 3 - last : (last + (r.nextBoolean() ? 1 : 2)) % 4;
            if (t == last) t = 3 - last;
            tower[k] = last = t;
            stairs[k] = new Stair(k, t, towerX(t), towerY(t));
        }
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            List<String> sets = new ArrayList<String>(Arrays.asList(f.storey.towers));
            Collections.shuffle(sets, r);
            for (int t = 0; t < 4; t++) {
                boolean down = tower[k] == t, up = k > 0 && tower[k - 1] == t;
                if (grid && !down && !up) continue;
                if (grid) landing(f, t, sets.get(t % sets.size()));
                Room q = add(f, towerX(t), towerY(t), TOWER, TOWER, down || up ? STAIR : TURRET, down ? "stairsdown" : up ? "stairsup" : sets.get(t % sets.size()));
                if (down) f.down = q.id;
                if (up) f.in = q.id;
                if (!down && !up) continue;
                Stair s = stairs[down ? k : k - 1];
                for (int y = q.y0; y <= q.y1; y++) {
                    for (int x = q.x0; x <= q.x1; x++) {
                        if (s.level(x, y) >= 0) continue;
                        f.room[at(x, y)] = -1;
                        used[k][at(x, y)] = WALL;
                    }
                }
            }
        }
        int w = 7 + r.nextInt(2), d = 7 + r.nextInt(3), top = (lo + hi) / 2 - d / 2 + r.nextInt(5) - 2;
        if (grid) {
            // In the first of the places down the west side's middle, its door out of the keep in the wall; the rest of the place is the castle's own.
            int row = (side - 1) / 2 + (side % 2 == 0 ? r.nextInt(2) : 0);
            clear(floor[0], 0, row);
            top = lo + PLACE * row + 1 + r.nextInt(INSIDE - 1 - d);
        }
        Room start = add(floor[0], grid ? lo + 1 : lo, top, w, d, START, "gatehouse");
        startRoom = start.id;
        floor[0].in = start.id;
        if (!layHalls(r)) return "no place for a hall two floors high";
        if (orbRoom < 0) {
            Floor f = floor[floors - 1];
            Room in = f.rooms.get(f.in);
            float[] from = {(in.x0 + in.x1) / 2f, (in.y0 + in.y1) / 2f};
            Room orb = grid ? farthest(f, from, r) : put(f, "orbhall", ORB, 11, 11, null, from, r);
            if (orb == null) return "no place for the orb";
            orbRoom = orb.id;
        }
        for (Floor f : floor) {
            if (pieces > 0) {
                String wrong = withHandmade(f, attempt);
                if (wrong != null) return wrong;
                continue;
            }
            fill(f, new Random(Dungeon.mix(seed, 810 + attempt, f.index)));
            String wrong = shapeAndJoin(f, new Random(Dungeon.mix(seed, 1010 + attempt, f.index)));
            if (wrong != null) return wrong;
        }
        used = null;
        return null;
    }

    private int towerX(int t) {
        return t % 2 == 0 ? lo - out : hi + out - TOWER + 1;
    }

    private int towerY(int t) {
        return t / 2 == 0 ? lo - out : hi + out - TOWER + 1;
    }

    // ---- places, each the size of one of the game's rooms (Settings.castle 3)

    /** Whether nothing is in a place yet. */
    private boolean empty(int k, int i, int j) {
        byte[] u = used[k];
        for (int y = 0; y < INSIDE; y++) for (int x = 0; x < INSIDE; x++) if (u[at(lo + PLACE * i + x, lo + PLACE * j + y)] != WALL) return false;
        return true;
    }

    /** A place given to the castle's own rooms. */
    private void clear(Floor f, int i, int j) {
        for (int y = 0; y < INSIDE; y++) for (int x = 0; x < INSIDE; x++) used[f.index][at(lo + PLACE * i + x, lo + PLACE * j + y)] = FREE;
    }

    /** A room as big as its place. */
    private Room whole(Floor f, int i, int j, int what, String set) {
        Room q = add(f, lo + PLACE * i, lo + PLACE * j, INSIDE, INSIDE, what, set);
        q.mostW = q.mostD = 0;
        return q;
    }

    /** The room a stair's tower stands in the corner of, bent round it: what the stair opens onto. */
    private void landing(Floor f, int tower, String set) {
        if (set.equals("cistern") || set.equals("shrine")) set = "store";   // no pool before the stair's door, nor corners cut where it is
        Room q = whole(f, tower % 2 == 0 ? 0 : side - 1, tower / 2 == 0 ? 0 : side - 1, LANDING, set);
        for (int y = towerY(tower) - 1; y <= towerY(tower) + TOWER; y++)
            for (int x = towerX(tower) - 1; x <= towerX(tower) + TOWER; x++) if (f.room[at(x, y)] == q.id) f.room[at(x, y)] = -1;
    }

    /** The orb's room, in the empty place furthest from where the player comes onto the floor. */
    private Room farthest(Floor f, float[] from, Random r) {
        int best = -1;
        double most = -1;
        for (int p = 0; p < side * side; p++) {
            double far = Math.hypot(lo + PLACE * (p % side) + 7 - from[0], lo + PLACE * (p / side) + 7 - from[1]) + r.nextFloat() * 6f;
            if (!empty(f.index, p % side, p / side) || far <= most) continue;
            most = far;
            best = p;
        }
        return best < 0 ? null : whole(f, best % side, best / side, ORB, "orbhall");
    }

    /**
     * What is left of a floor's places: the game's rooms, but for a few of the castle's own (one a floor as a rule, about
     * half of them if few of the game's are wanted, none if as many as there can be; the start's place is one).
     */
    private void layPlaces(Floor f, Random r) {
        List<Integer> left = new ArrayList<Integer>();
        for (int p = 0; p < side * side; p++) if (empty(f.index, p % side, p / side)) left.add(p);
        Collections.shuffle(left, r);
        int own = (pieces == 1 ? left.size() / 2 : pieces == 2 && side > 3 ? 1 : 0) - (f.index == 0 ? 1 : 0);
        for (int n = 0; n < left.size(); n++) {
            int p = left.get(n);
            if (n < own) clear(f, p % side, p / side);
            else whole(f, p % side, p / side, HANDMADE, "handmade");
        }
    }

    /** Puts a room there: its squares, and wall round it. */
    private Room add(Floor f, int x0, int y0, int w, int d, int what, String set) {
        Room q = new Room(f.rooms.size(), x0, y0, w, d, what, set);
        f.rooms.add(q);
        claim(f, q);
        return q;
    }

    private void claim(Floor f, Room q) {
        byte[] u = used[f.index];
        for (int y = q.y0 - 1; y <= q.y1 + 1; y++) {
            for (int x = q.x0 - 1; x <= q.x1 + 1; x++) {
                boolean in = x >= q.x0 && x <= q.x1 && y >= q.y0 && y <= q.y1;
                u[at(x, y)] = in ? ROOM : WALL;
                if (in) f.room[at(x, y)] = q.id;
            }
        }
    }

    /**
     * The halls two floors high: a rectangle free on both floors, the upper floor's a gallery two squares wide round the
     * hole over the lower's hall. Few: from the first floor to the second (the great hall, looked down into from the
     * gatehouse), and every third floor from there; many: from every floor. The last one's hall, if it is on the last
     * floor, is the orb's.
     */
    private boolean layHalls(Random r) {
        if (wells == 0) return true;
        for (int k = 0; k + 1 < floors; k += wells == 1 ? 3 : 1) {
            boolean orb = k + 2 == floors;
            int w = 9 + r.nextInt(3), d = 11 + r.nextInt(3);
            if (orb) w = Math.max(w, 11);
            if (r.nextBoolean()) {
                int t = w;
                w = d;
                d = t;
            }
            if (grid) w = d = INSIDE;
            int bestX = -1, bestY = -1, step = grid ? PLACE : 1;
            float best = -1e9f;
            for (int y = lo; y + d - 1 <= hi; y += step) {
                for (int x = lo; x + w - 1 <= hi; x += step) {
                    if (grid ? !empty(k, (x - lo) / PLACE, (y - lo) / PLACE) || !empty(k + 1, (x - lo) / PLACE, (y - lo) / PLACE) : !fits(k, x, y, w, d) || !fits(k + 1, x, y, w, d)) continue;
                    // Away from where the player comes onto the upper floor, and not always against the wall.
                    Room in = floor[k].rooms.get(floor[k].in);
                    float far = (float) Math.hypot(x + w / 2f - (in.x0 + in.x1) / 2f, y + d / 2f - (in.y0 + in.y1) / 2f);
                    // The orb's hall is also far from where the last stair comes down, so that the last floor is crossed.
                    if (orb) {
                        in = floor[k + 1].rooms.get(floor[k + 1].in);
                        far = Math.min(far, (float) Math.hypot(x + w / 2f - (in.x0 + in.x1) / 2f, y + d / 2f - (in.y0 + in.y1) / 2f)) * 2f;
                    }
                    float score = Math.min(far, (hi - lo) * 0.6f) / (hi - lo) * 3f + 1.5f * (touching(k, x, y, w, d) + touching(k + 1, x, y, w, d)) - gaps(k, x, y, w, d) - gaps(k + 1, x, y, w, d) + r.nextFloat() * 2f;
                    if (score > best) {
                        best = score;
                        bestX = x;
                        bestY = y;
                    }
                }
            }
            if (bestX < 0) return false;
            Room gallery = add(floor[k], bestX, bestY, w, d, GALLERY, "galleryround");
            Room hall = add(floor[k + 1], bestX, bestY, w, d, orb ? ORB : HALL, orb ? "orbhall" : floor[k + 1].storey.hall);
            gallery.mostW = gallery.mostD = hall.mostW = hall.mostD = 0;   // the two stay the same
            if (orb) orbRoom = hall.id;
            holes.add(new Hole(k, bestX + rim, bestY + rim, w - 2 * rim, d - 2 * rim, gallery.id, hall.id));
        }
        return true;
    }

    /**
     * A floor with places for the game's rooms, laid until its rooms join: such big rooms, with a door only at the middle of
     * a side, shut a stair or another room in far oftener than the castle's own do, and a floor laid again costs less than a
     * castle. Tried often enough without luck, with one fewer of them.
     */
    private String withHandmade(Floor f, int attempt) {
        List<Room> rooms = new ArrayList<Room>();
        for (Room q : f.rooms) rooms.add(new Room(q));
        int[] room = f.room.clone();
        byte[] u = used[f.index].clone();
        String wrong = null;
        for (int again = 0; again < 60; again++) {
            if (again > 0) {
                f.rooms.clear();
                f.doors.clear();
                f.loops = 0;
                for (Room q : rooms) f.rooms.add(new Room(q));
                System.arraycopy(room, 0, f.room, 0, room.length);
                System.arraycopy(u, 0, used[f.index], 0, u.length);
            }
            long lot = Dungeon.mix(seed, 1210 + attempt, f.index + 100 * again);
            if (grid) layPlaces(f, new Random(lot));
            else layHandmade(f, Math.max(0, pieces - again / 12), new Random(lot));
            fill(f, new Random(Dungeon.mix(lot, 1, 0)));
            wrong = shapeAndJoin(f, new Random(Dungeon.mix(lot, 2, 0)));
            // Through two or three big rooms a floor could be crossed at once, so a way on that is too short is laid again too.
            if (wrong == null && (again >= 40 || f.rooms.get(f.down >= 0 ? f.down : orbRoom).far >= SHORTEST)) return null;
        }
        return wrong;
    }

    /**
     * The places for the game's own rooms: where at least two of their sides can have a door at the middle, else one, with
     * few gaps left round them and not always against the keep's wall. As many as fit, up to what was asked for.
     */
    private void layHandmade(Floor f, int pieces, Random r) {
        int k = f.index, n = INSIDE;
        for (int laid = 0; laid < pieces; laid++) {
            int bestX = -1, bestY = -1;
            float best = -1e9f;
            for (int y = lo; y + n - 1 <= hi; y++) {
                for (int x = lo; x + n - 1 <= hi; x++) {
                    if (used[k][at(x, y)] != FREE || !fits(k, x, y, n, n)) continue;
                    int ways = 0;
                    for (int side = 0; side < 4; side++) if (wayOn(f, x, y, side)) ways++;
                    if (ways == 0) continue;
                    float score = 1.5f * touching(k, x, y, n, n) - 3f * gaps(k, x, y, n, n) + 1.2f * Math.min(3, ways) + r.nextFloat() * 1.5f;
                    if (score <= best) continue;
                    best = score;
                    bestX = x;
                    bestY = y;
                }
            }
            if (bestX < 0) return;
            Room q = add(f, bestX, bestY, n, n, HANDMADE, "handmade");
            q.mostW = q.mostD = 0;
        }
    }

    /** Whether something could be got to from the middle of a side (0 north, 1 east, 2 south, 3 west) of one of the game's rooms: a room there already, or ground enough for one. */
    private boolean wayOn(Floor f, int x0, int y0, int side) {
        int dx = Maze.SIDES[side][0], dy = Maze.SIDES[side][1], n = INSIDE;
        for (int o = WAY0 - 1; o < WAY1; o++) {
            // The first square beyond the wall.
            int x = dx == 0 ? x0 + o : dx > 0 ? x0 + n + 1 : x0 - 2, y = dy == 0 ? y0 + o : dy > 0 ? y0 + n + 1 : y0 - 2;
            if (x < 1 || y < 1 || x >= part - 1 || y >= part - 1) return false;
            byte[] u = used[f.index];
            if (u[at(x, y)] == ROOM) {
                Room q = f.rooms.get(f.room[at(x, y)]);
                int along = dx == 0 ? x - q.x0 : y - q.y0;
                if (q.what == STAIR) {
                    Stair s = stairAt(f.index, x, y);
                    if (s.level(x, y) != (s.upper == f.index ? 0 : RISES)) continue;
                } else if (q.what == HANDMADE && (along < WAY0 - 1 || along >= WAY1)) continue;
                return true;
            }
            int deep = 0;
            while (deep < 4 && u[at(x + dx * deep, y + dy * deep)] == FREE) deep++;
            if (deep >= 4) return true;
        }
        return false;
    }

    /** Whether a room's inside would be free there, with no other room's inside against it. */
    private boolean fits(int k, int x0, int y0, int w, int d) {
        if (x0 < lo || y0 < lo || x0 + w - 1 > hi || y0 + d - 1 > hi) return false;
        byte[] u = used[k];
        for (int y = y0; y < y0 + d; y++) for (int x = x0; x < x0 + w; x++) if (u[at(x, y)] != FREE) return false;
        return true;   // a free square is never beside a room's: there is wall round every room
    }

    /** How much of the wall round a room there would be wall already, from 0 to 1. */
    private float touching(int k, int x0, int y0, int w, int d) {
        byte[] u = used[k];
        int n = 0;
        for (int x = x0; x < x0 + w; x++) {
            if (u[at(x, y0 - 1)] == WALL) n++;
            if (u[at(x, y0 + d)] == WALL) n++;
        }
        for (int y = y0; y < y0 + d; y++) {
            if (u[at(x0 - 1, y)] == WALL) n++;
            if (u[at(x0 + w, y)] == WALL) n++;
        }
        return n / (2f * (w + d));
    }

    /** How much of the ground beyond a room's walls there would be left too narrow for another room, from 0 to 1. */
    private float gaps(int k, int x0, int y0, int w, int d) {
        float n = 0f;
        for (int x = x0; x < x0 + w; x++) n += gap(k, x, y0 - 1, 0, -1) + gap(k, x, y0 + d, 0, 1);
        for (int y = y0; y < y0 + d; y++) n += gap(k, x0 - 1, y, -1, 0) + gap(k, x0 + w, y, 1, 0);
        return n / (2f * (w + d));
    }

    private float gap(int k, int x, int y, int dx, int dy) {
        byte[] u = used[k];
        if (u[at(x, y)] == WALL) return 0f;
        int n = 0;
        while (n < 5 && u[at(x + dx * (n + 1), y + dy * (n + 1))] == FREE) n++;
        return n == 0 ? 0.4f : n < 3 ? 1f : n < 4 ? 0.5f : 0f;
    }

    /** How many squares of wall a room there would share with another, a door's worth (not the corners). */
    private int sharing(Floor f, int x0, int y0, int w, int d, Room q) {
        int n = 0;
        for (int x = x0; x < x0 + w; x++) {
            if (y0 >= 2 && f.room[at(x, y0 - 2)] == q.id) n++;
            if (y0 + d + 1 < part && f.room[at(x, y0 + d + 1)] == q.id) n++;
        }
        for (int y = y0; y < y0 + d; y++) {
            if (x0 >= 2 && f.room[at(x0 - 2, y)] == q.id) n++;
            if (x0 + w + 1 < part && f.room[at(x0 + w + 1, y)] == q.id) n++;
        }
        return n;
    }

    /**
     * Puts a room of a size where it touches the most wall and leaves the fewest gaps: beside another, if one is given, or
     * as far as may be from a place. Null if there is none.
     */
    private Room put(Floor f, String set, int what, int w, int d, Room beside, float[] awayFrom, Random r) {
        int k = f.index, bx = -1, by = -1, bw = 0, bd = 0;
        float best = -1e9f;
        for (int turn = 0; turn < (w == d ? 1 : 2); turn++) {
            int ww = turn == 0 ? w : d, dd = turn == 0 ? d : w;
            for (int y = lo; y + dd - 1 <= hi; y++) {
                for (int x = lo; x + ww - 1 <= hi; x++) {
                    if (used[k][at(x, y)] != FREE || !fits(k, x, y, ww, dd)) continue;
                    if (beside != null && sharing(f, x, y, ww, dd, beside) < 2) continue;
                    float score = 4f * touching(k, x, y, ww, dd) - 3f * gaps(k, x, y, ww, dd) + r.nextFloat() * 0.9f;
                    if (awayFrom != null) score += 6f * (float) Math.hypot(x + ww / 2f - awayFrom[0], y + dd / 2f - awayFrom[1]) / (hi - lo);
                    if (score <= best) continue;
                    best = score;
                    bx = x;
                    by = y;
                    bw = ww;
                    bd = dd;
                }
            }
        }
        if (bx < 0) return null;
        Room q = add(f, bx, by, bw, bd, what, set);
        if (beside != null) q.of = beside.id;
        return q;
    }

    private static int between(int a, int b, Random r) {
        return a + r.nextInt(b - a + 1);
    }

    private Room want(Floor f, Want w, Room beside, Random r) {
        for (int tries = 0; tries < 3; tries++) {
            // As big as asked, then as small.
            int a = tries == 0 ? between(w.a0, w.a1, r) : w.a0, b = tries == 0 ? between(w.b0, w.b1, r) : tries == 1 ? w.b0 : Math.max(w.a0, w.b0 - 1);
            Room q = put(f, w.set, PLAIN, a, Math.max(a, b), beside, null, r);
            if (q == null) continue;
            for (Want n : w.near) want(f, n, q, r);
            return q;
        }
        return null;
    }

    /** A storey's suites, then more of its rooms until none fits, then its gaps. */
    private void fill(Floor f, Random r) {
        List<Want> suites = new ArrayList<Want>();
        for (Want w : f.storey.suites) {
            boolean had = false;
            for (Room q : f.rooms) had |= q.what == HALL && q.set.equals(w.set);   // its great hall is there already
            if (!had) suites.add(w);
        }
        // The biggest first, while there is room for them; the rest in any order.
        Collections.shuffle(suites, r);
        Collections.sort(suites, (a, b) -> (b.a0 * b.b0 >= 80 ? 1 : 0) - (a.a0 * a.b0 >= 80 ? 1 : 0));
        for (Want w : suites) want(f, w, null, r);
        List<Want> bag = new ArrayList<Want>();
        int[] extra = {0, 0, 1};   // now and then one of them has a room of its own to serve it
        for (int failed = 0; failed < f.storey.rest.length; ) {
            if (bag.isEmpty()) {
                bag.addAll(Arrays.asList(f.storey.rest));
                Collections.shuffle(bag, r);
            }
            Want w = bag.remove(bag.size() - 1);
            Room q = want(f, w, null, r);
            if (q == null) {
                failed++;
                continue;
            }
            failed = 0;
            if (extra[r.nextInt(extra.length)] == 1) want(f, servant(w.set), q, r);
        }
        grow(f, r);
        // What is left: small rooms, then closets.
        int[][] sizes = {{4, 5}, {4, 4}, {3, 5}, {3, 4}, {3, 3}, {2, 5}, {2, 4}, {2, 3}, {2, 2}};
        for (int[] s : sizes) {
            for (; ; ) {
                boolean small = s[0] * s[1] >= 15;
                Room q = put(f, small ? f.storey.rest[r.nextInt(f.storey.rest.length)].set : "closet", small ? PLAIN : CLOSET, s[0], s[1], null, null, r);
                if (q == null) break;
            }
        }
        grow(f, r);
    }

    private static Want servant(String set) {
        if (set.equals("barracks") || set.equals("bedchamber") || set.equals("parlour")) return PRIVY;
        if (set.equals("mess") || set.equals("kitchen") || set.equals("cellar")) return PANTRY;
        if (set.equals("guardroom") || set.equals("jail")) return CELL;
        return w("closet", 2, 3, 3, 3);
    }

    /** Rooms pushed out into the gaps beside them, a line of squares at a time. */
    private void grow(Floor f, Random r) {
        byte[] u = used[f.index];
        boolean grew = true;
        while (grew) {
            grew = false;
            List<Room> order = new ArrayList<Room>(f.rooms);
            Collections.shuffle(order, r);
            for (Room q : order) {
                if (q.what == STAIR || q.what == TURRET || q.what == GALLERY || q.what == HALL || q.what == START || q.what == HANDMADE || q.what == LANDING) continue;
                for (int side = 0; side < 4; side++) {
                    boolean across = side % 2 == 0;
                    if (across ? q.w() >= q.mostW : q.d() >= q.mostD) continue;
                    int line = side == 0 ? q.x1 + 1 : side == 2 ? q.x0 - 1 : side == 1 ? q.y1 + 1 : q.y0 - 1, on = side < 2 ? 1 : -1;
                    if (line < lo || line > hi || line + on < 0) continue;
                    boolean ok = true, any = false;
                    int from = across ? q.y0 : q.x0, to = across ? q.y1 : q.x1;
                    for (int s = from - 1; s <= to + 1 && ok; s++) {
                        int next = across ? at(line + on, s) : at(s, line + on);
                        ok = u[next] != ROOM;
                        any |= u[next] == FREE;
                    }
                    // Nor into a tower's wall, nor the keep's: the line itself must be ground of the keep's.
                    for (int s = from; s <= to && ok; s++) ok = !tower(across ? line : s, across ? s : line);
                    if (!ok || !any) continue;
                    if (side == 0) q.x1++;
                    else if (side == 1) q.y1++;
                    else {
                        // The first corner moves: the room is made again.
                        Room moved = new Room(q.id, across ? q.x0 - 1 : q.x0, across ? q.y0 : q.y0 - 1, q.w() + (across ? 1 : 0), q.d() + (across ? 0 : 1), q.what, q.set);
                        moved.of = q.of;
                        moved.mostW = q.mostW;
                        moved.mostD = q.mostD;
                        f.rooms.set(q.id, moved);
                        q = moved;
                    }
                    claim(f, q);
                    grew = true;
                }
            }
        }
    }

    private boolean tower(int x, int y) {
        for (int t = 0; t < 4; t++) if (x >= towerX(t) - 1 && y >= towerY(t) - 1 && x <= towerX(t) + TOWER && y <= towerY(t) + TOWER) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the squares, and the doors

    private String shapeAndJoin(Floor f, Random r) {
        int n = part * part;
        f.kind = new byte[n];
        f.look = new byte[n];
        f.lift = new float[n];
        f.roof = new float[n];
        for (Room q : f.rooms) shape(f, q, r);
        int open = 0;
        for (int y = lo; y <= hi; y++) for (int x = lo; x <= hi; x++) if (f.kind[at(x, y)] != MazeShape.ROCK) open++;
        f.share = 100 * open / ((hi - lo + 1) * (hi - lo + 1));
        return join(f, r);
    }

    private void shape(Floor f, Room q, Random r) {
        int w = q.w(), d = q.d(), little = Math.min(w, d);
        String set = q.set;
        q.shape = MazeShape.RECT;
        if (q.what == TURRET || set.equals("shrine") && little >= 6) q.shape = MazeShape.OCTAGON;
        else if (q.what == ORB) q.shape = MazeShape.DAIS;
        else if (set.equals("training") || set.equals("arena")) q.shape = MazeShape.SUNKEN;
        else if (set.equals("temple") && little >= 7) q.shape = MazeShape.DAIS;
        else if (little >= 5 && (set.equals("cistern") || set.equals("bath"))) q.shape = MazeShape.POOL;
        else if (little >= 7 && Math.max(w, d) >= 9 && (set.equals("greathall") || set.equals("cellar") || set.equals("tombs") || set.equals("crypt") || set.equals("mess") || set.equals("torture"))) q.shape = MazeShape.PILLARS;
        // A room as big as its place has a pillar every four squares, three in from its walls: down the middle of a landing bent round its tower.
        boolean posts = grid && (q.what == LANDING || q.what == START) && w == INSIDE && d == INSIDE && q.shape != MazeShape.SUNKEN && q.shape != MazeShape.DAIS;
        if (posts) q.shape = MazeShape.RECT;
        q.roof = q.what == STAIR || q.what == GALLERY || q.what == HALL || q.what == HANDMADE || q.what == LANDING ? 3.1f : little <= 3 ? 1.7f : little <= 5 ? 2.0f : little <= 7 ? 2.5f : 3.1f;
        int cut = q.shape == MazeShape.OCTAGON ? Math.max(1, little / 4) : 0;
        boolean longX = w >= d;
        for (int y = q.y0; y <= q.y1; y++) {
            for (int x = q.x0; x <= q.x1; x++) {
                int i = at(x, y);
                if (f.room[i] != q.id) continue;   // a stair's middle
                int a = x - q.x0, b = y - q.y0, ca = Math.min(a, w - 1 - a), cb = Math.min(b, d - 1 - b), e = Math.min(ca, cb);
                f.kind[i] = MazeShape.ROOM;
                f.roof[i] = q.roof;
                if (q.what == STAIR || q.what == HANDMADE) continue;
                // Pillars in two rows down the room, a square in from the walls by two, standing as far in from either end.
                boolean rock = ca + cb < cut;
                int al = longX ? a : b, ac = longX ? cb : ca, run = longX ? w : d;
                // In a hall two floors high they stand under the gallery's edge, which they hold up.
                if (q.shape == MazeShape.PILLARS) rock = ac == (q.what == HALL ? rim - 1 : 2) && Math.min(al, run - 1 - al) >= 2 && (Math.min(al, run - 1 - al) - 2) % 3 == 0;
                if (posts) rock = e == 3 && (ca == 3 || ca == 7) && (cb == 3 || cb == 7);
                if (rock) {
                    f.kind[i] = MazeShape.ROCK;
                    f.room[i] = -1;
                    continue;
                }
                if (q.shape == MazeShape.SUNKEN) f.lift[i] = -0.25f * Math.min(2, Math.max(0, e - 1));
                if (q.shape == MazeShape.DAIS) f.lift[i] = 0.25f * Math.min(2, Math.max(0, e - (little >= 11 ? 2 : 1)));
                if (f.lift[i] != 0f) f.look[i] = MazeShape.INLAY;
                if (q.shape == MazeShape.POOL && e >= 2) {
                    f.look[i] = MazeShape.WATER;
                    f.lift[i] = -0.1f;
                }
                int mid = longX ? cb : ca, wide = longX ? d : w;
                if (set.equals("greathall") || set.equals("throne") || set.equals("gatehouse") || set.equals("chapel")) f.look[i] = CHEQUER;
                // A carpet down the middle of a hall, all of a small fine room but its edge.
                boolean aisle = wide % 2 == 1 ? mid >= wide / 2 - 1 : mid >= wide / 2 - 1;
                if ((set.equals("throne") || set.equals("greathall") || set.equals("chapel")) && aisle) f.look[i] = MazeShape.CARPET;
                if ((set.equals("library") || set.equals("study") || set.equals("solar") || set.equals("bedchamber") || set.equals("parlour") || set.equals("shrine")) && e >= (little <= 5 ? 1 : 2)) f.look[i] = MazeShape.CARPET;
                if (set.equals("gallery") && e >= 1) f.look[i] = MazeShape.CARPET;
                if (set.equals("garden") && e >= 1 && r.nextFloat() < 0.9f) f.look[i] = MazeShape.GRASS;
            }
        }
        // The chair of state stands on a step at the end of its room.
        if (set.equals("throne")) {
            for (int y = q.y0; y <= q.y1; y++) {
                for (int x = q.x0; x <= q.x1; x++) if ((longX ? q.x1 - x : q.y1 - y) <= 1) f.lift[at(x, y)] = 0.25f;
            }
        }
    }

    boolean longX(Room q) {
        return q.w() >= q.d();
    }

    /** Whether a room can be got into at a square of its own: open ground at the floor's height, or a stair's landing there. */
    private boolean doorstep(Floor f, int x, int y) {
        int i = at(x, y);
        if (f.kind[i] != MazeShape.ROOM || f.room[i] < 0) return false;
        Room q = f.rooms.get(f.room[i]);
        if (q.what != STAIR) return Math.abs(f.lift[i]) < 0.3f && f.look[i] != MazeShape.WATER;
        Stair s = stairAt(f.index, x, y);
        return s.level(x, y) == (s.upper == f.index ? 0 : RISES);
    }

    /** A square to stand on in the room the player comes onto a floor in. */
    int wayIn(Floor f) {
        Room in = f.rooms.get(f.in);
        for (int y = in.y0; y <= in.y1; y++) for (int x = in.x0; x <= in.x1; x++) if (doorstep(f, x, y)) return at(x, y);
        return at((in.x0 + in.x1) / 2, (in.y0 + in.y1) / 2);
    }

    /** Whether a door in a wall between two rooms, at a square of it, is where the game's rooms have their ways in, if either is one. */
    private boolean atWay(Floor f, int x, int y, int dx, int a, int b) {
        for (int i = 0; i < 2; i++) {
            Room q = f.rooms.get(i == 0 ? a : b);
            if (q.what != HANDMADE) continue;
            int along = dx != 0 ? y - (q.y0 - 1) : x - (q.x0 - 1);
            if (along < WAY0 || along > WAY1) return false;
        }
        return true;
    }

    /** The doors: a suite's own, then the fewest that join every room, then ways round. */
    private String join(Floor f, Random r) {
        int rooms = f.rooms.size();
        // Every place in a wall a door could be: {x, y, dx, dy, room before, room after}.
        List<List<int[]>> pair = new ArrayList<List<int[]>>();
        int[] pairAt = new int[rooms * rooms];
        Arrays.fill(pairAt, -1);
        for (int y = lo - out; y <= hi + out; y++) {
            for (int x = lo - out; x <= hi + out; x++) {
                if (f.kind[at(x, y)] != MazeShape.ROCK) continue;
                for (int way = 0; way < 2; way++) {
                    int dx = 1 - way, dy = way;
                    if (!doorstep(f, x - dx, y - dy) || !doorstep(f, x + dx, y + dy)) continue;
                    int a = f.room[at(x - dx, y - dy)], b = f.room[at(x + dx, y + dy)];
                    if (a == b || f.kind[at(x - dy, y - dx)] != MazeShape.ROCK || f.kind[at(x + dy, y + dx)] != MazeShape.ROCK) continue;
                    if (!atWay(f, x, y, dx, a, b)) continue;
                    int key = Math.min(a, b) * rooms + Math.max(a, b);
                    if (pairAt[key] < 0) {
                        pairAt[key] = pair.size();
                        pair.add(new ArrayList<int[]>());
                    }
                    pair.get(pairAt[key]).add(new int[] {x, y, dx, dy, a, b});
                }
            }
        }
        int[] group = new int[rooms], doors = new int[rooms];
        for (int i = 0; i < rooms; i++) group[i] = i;
        // A suite's own.
        for (Room q : f.rooms) {
            if (q.of < 0 || q.leaf() && doors[q.id] > 0) continue;
            int p = pairAt[Math.min(q.of, q.id) * rooms + Math.max(q.of, q.id)];
            if (p >= 0 && open(f, pair.get(p), r, false)) link(group, doors, q.id, q.of);
        }
        // The rooms that are a way on, joined into one, in any order; a wall long enough for a good door first.
        List<int[]> order = new ArrayList<int[]>();
        for (int p = 0; p < pair.size(); p++) {
            int[] c = pair.get(p).get(0);
            order.add(new int[] {p, c[4], c[5]});
        }
        Collections.shuffle(order, r);
        for (int[] o : order) {
            if (f.rooms.get(o[1]).leaf() || f.rooms.get(o[2]).leaf() || root(group, o[1]) == root(group, o[2])) continue;
            if (open(f, pair.get(o[0]), r, true)) link(group, doors, o[1], o[2]);
        }
        // One that serves another and has no door yet: onto any room that is a way on; failing that, onto any joined.
        for (int pass = 0; pass < 3; pass++) {
            for (int[] o : order) {
                Room a = f.rooms.get(o[1]), b = f.rooms.get(o[2]);
                if (root(group, a.id) == root(group, b.id)) continue;
                boolean one = a.leaf() != b.leaf(), alone = doors[(a.leaf() ? a : b).id] == 0;
                if (pass == 0 && !(one && alone)) continue;
                Room little = a.leaf() ? a : b;
                boolean secret = pass == 0 && little.what == CLOSET && r.nextFloat() < 0.6f;
                if (secret) little.secret = true;
                if (open(f, pair.get(o[0]), r, true)) link(group, doors, a.id, b.id);
            }
        }
        // Ways round: more doors between rooms that are a long walk from each other.
        float share = tangle == 0 ? 0.1f : tangle == 1 ? 0.4f : 0.75f;
        int most = tangle == 0 ? 6 : tangle == 1 && !grid ? 4 : 3;
        for (int[] o : order) {
            Room a = f.rooms.get(o[1]), b = f.rooms.get(o[2]);
            if (a.leaf() || b.leaf() || pair.get(o[0]).size() < 2) continue;
            float s = a.what == HALL || b.what == HALL || a.what == GALLERY || b.what == GALLERY || a.what == ORB || b.what == ORB ? share * 2f : share;
            // The hall two floors high, and the stairs' towers, have two doors where they can.
            boolean few = (a.what == GALLERY || a.what == HALL) && doors[a.id] < 2 || (b.what == GALLERY || b.what == HALL) && doors[b.id] < 2;
            int[] far = walk(f, a.id);
            if (far[b.id] <= (few ? 1 : most - 1) || !few && r.nextFloat() >= s) continue;
            if (open(f, pair.get(o[0]), r, true)) {
                doors[a.id]++;
                doors[b.id]++;
                f.loops++;
            }
        }
        int[] far = walk(f, f.in);
        for (Room q : f.rooms) q.far = far[q.id];
        if (f.down >= 0 && far[f.down] < 0) return "the way down not got to";
        for (Room q : f.rooms) if (q.what != CLOSET && q.what != PLAIN && far[q.id] < 0) return "a room that matters not got to";
        // A room nothing opens onto is rock, and so is a doorway between two such.
        for (int i = f.doors.size() - 1; i >= 0; i--) {
            Door d = f.doors.get(i);
            if (far[d.a] >= 0) continue;
            for (int t = 0; t < (d.what == ARCH ? 2 : 1); t++) f.kind[at(d.x + t * d.dy, d.y + t * d.dx)] = MazeShape.ROCK;
            f.doors.remove(i);
        }
        for (Room q : f.rooms) {
            if (q.far >= 0) continue;
            for (int y = q.y0; y <= q.y1; y++) {
                for (int x = q.x0; x <= q.x1; x++) {
                    int i = at(x, y);
                    if (f.room[i] != q.id) continue;
                    f.room[i] = -1;
                    f.kind[i] = MazeShape.ROCK;
                }
            }
        }
        return null;
    }

    /** How many doors from one room each other is, -1 where there is no way. */
    int[] walk(Floor f, int from) {
        int[] far = new int[f.rooms.size()];
        Arrays.fill(far, -1);
        far[from] = 0;
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        todo.add(from);
        while (!todo.isEmpty()) {
            int c = todo.poll();
            for (Door d : f.doors) {
                int to = d.a == c ? d.b : d.b == c ? d.a : -1;
                if (to < 0 || far[to] >= 0) continue;
                far[to] = far[c] + 1;
                todo.add(to);
            }
        }
        return far;
    }

    private static int root(int[] group, int i) {
        while (group[i] != i) i = group[i] = group[group[i]];
        return i;
    }

    private static void link(int[] group, int[] doors, int a, int b) {
        group[root(group, a)] = root(group, b);
        doors[a]++;
        doors[b]++;
    }

    /** Cuts a door between two rooms at one of its places: clear of any other door, as near the middle of their wall as chance has it. */
    private boolean open(Floor f, List<int[]> places, Random r, boolean arches) {
        List<int[]> from = new ArrayList<int[]>();
        for (int[] c : places) {
            boolean clear = f.kind[at(c[0], c[1])] == MazeShape.ROCK;
            for (Door d : f.doors) clear &= Math.abs(d.x - c[0]) + Math.abs(d.y - c[1]) > (d.what == ARCH ? 3 : 2);
            if (clear) from.add(c);
        }
        if (from.isEmpty()) return false;
        int pick = (int) (from.size() * (0.5f + (r.nextFloat() - 0.5f) * (from.size() > 3 ? 0.7f : 1f)));
        int[] c = from.get(Math.max(0, Math.min(from.size() - 1, pick)));
        Room a = f.rooms.get(c[4]), b = f.rooms.get(c[5]);
        if (a.what == HANDMADE || b.what == HANDMADE) {   // as near the middle as can be, where one of the game's rooms is open before it
            for (int[] o : from) if (off(a, o) + off(b, o) < off(a, c) + off(b, c)) c = o;
        }
        int what = a.secret || b.secret ? HIDDEN : a.leaf() || b.leaf() ? DOOR : r.nextFloat() < 0.75f ? DOOR : OPEN;
        if (arches && what != HIDDEN && !a.leaf() && !b.leaf() && a.what != STAIR && b.what != STAIR && (GRAND.contains(a.set) || GRAND.contains(b.set)) && r.nextFloat() < (grid ? 0.3f : 0.5f)) {
            // An arch, where the next square along can be opened too.
            for (int[] o : from) if (o[2] == c[2] && o[0] == c[0] + c[3] && o[1] == c[1] + c[2]) what = ARCH;
        }
        Door d = new Door(c[0], c[1], c[2], c[3], c[4], c[5], what);
        f.doors.add(d);
        for (int t = 0; t < (what == ARCH ? 2 : 1); t++) {
            int i = at(c[0] + t * c[3], c[1] + t * c[2]);
            f.kind[i] = MazeShape.DOOR;
            // As high as a door, so that a shut one leaves no gap to see the next room through (CastleSight); the first castles' were a tenth higher.
            f.roof[i] = what == ARCH ? 1.6f : grid && what != OPEN ? 1f : Maze.DOORWAY;
        }
        return true;
    }

    /** How far a door's place is from the middle of a side, if the room is one of the game's. */
    private static int off(Room q, int[] c) {
        return q.what != HANDMADE ? 0 : Math.abs((c[2] != 0 ? c[1] - q.y0 : c[0] - q.x0) - INSIDE / 2);
    }

    Door doorAt(Floor f, int x, int y) {
        for (Door d : f.doors) if (d.at(x, y)) return d;
        return null;
    }

    // ------------------------------------------------------------------------------------------------ for the tests

    /**
     * A floor's plan in letters: # rock, a room's first letter (small; capital for the start's, the orb's and the halls' two
     * floors high), + a doorway, | a door, ? a hidden one, digits the stairs (the rises down, in tens and units by turns),
     * * a hole, ~ water, ^ raised ground, _ sunk ground.
     */
    String map(int k) {
        Floor f = floor[k];
        StringBuilder out = new StringBuilder();
        for (int y = 0; y < part; y++) {
            for (int x = 0; x < part; x++) {
                int i = at(x, y);
                char c = '#';
                if (f.kind[i] == MazeShape.DOOR) {
                    int w = doorAt(f, x, y).what;
                    c = w == HIDDEN ? '?' : w == DOOR ? '|' : '+';
                } else if (f.kind[i] == MazeShape.ROOM) {
                    Room q = f.rooms.get(f.room[i]);
                    Stair s = q.what == STAIR ? stairAt(k, x, y) : null;
                    if (s != null) c = Character.forDigit(s.level(x, y), 16);
                    else if (hole(k, x, y)) c = '*';
                    else if (f.look[i] == MazeShape.WATER) c = '~';
                    else if (f.lift[i] != 0f) c = f.lift[i] > 0f ? '^' : '_';
                    else {
                        c = q.set.charAt(0);
                        if (q.what == START || q.what == ORB || q.what == GALLERY || q.what == HALL || q.what == HANDMADE) c = Character.toUpperCase(c);
                    }
                }
                out.append(c);
            }
            out.append('\n');
        }
        return out.toString();
    }

    /** One line of figures a castle: what the sweeps read. */
    String describe() {
        StringBuilder rooms = new StringBuilder(), down = new StringBuilder(), share = new StringBuilder(), lost = new StringBuilder();
        int all = 0, secrets = 0, doors = 0, loops = 0, handmade = 0;
        int[] ways = new int[5];
        for (Floor f : floor) {
            String comma = f.index > 0 ? "," : "";
            rooms.append(comma).append(f.walkedTo());
            down.append(comma).append(f.down >= 0 ? f.rooms.get(f.down).far : f.rooms.get(orbRoom).far);
            share.append(comma).append(f.share);
            lost.append(comma).append(f.rooms.size() - f.walkedTo());
            all += f.walkedTo();
            doors += f.doors.size();
            loops += f.loops;
            for (Room q : f.rooms) {
                if (q.secret && q.far >= 0) secrets++;
                if (q.what != HANDMADE) continue;
                handmade++;
                int n = 0;
                for (Door d : f.doors) if (d.a == q.id || d.b == q.id) n++;
                ways[Math.min(4, n)]++;
            }
        }
        return String.format(Locale.ROOT, "{\"seed\":%d,\"floors\":%d,\"rooms\":[%s],\"doorsToTheWayDown\":[%s],\"openShare\":[%s],\"notJoined\":[%s],\"allRooms\":%d,\"doors\":%d,\"waysRound\":%d,\"secret\":%d,\"halls\":%d,\"handmade\":%d,\"handmadeDoors\":%s}",
                seed, floors, rooms, down, share, lost, all, doors, loops, secrets, holes.size(), handmade, Arrays.toString(ways));
    }

    /** For the tests (/castle): each stair (its way down in local places, where a body crosses) and each hole. */
    String places() {
        StringBuilder out = new StringBuilder("\"stairs\":[");
        float[] p = new float[2];
        for (Stair s : stairs) {
            out.append(s.upper > 0 ? "," : "").append("{\"upper\":").append(s.upper).append(",\"tower\":").append(s.tower).append(",\"way\":[");
            float[] at = {0f, 2f, 8f, 14f, LAST};
            for (int i = 0; i < at.length; i++) {
                s.place(at[i], p);
                out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "[%.2f,%.2f]", p[0], p[1]));
            }
            // Where the feet pass the crossing height: between two treads of the middle flight.
            int above = (int) Math.floor(CROSS_BELOW / STEP);
            s.place(8f + (above - 5) + 1f, p);
            out.append(String.format(Locale.ROOT, "],\"cross\":[%.2f,%.2f],\"crossHeight\":%.3f}", p[0], p[1], walk(s.upper) - CROSS_BELOW));
        }
        out.append("],\"holes\":[");
        for (int i = 0; i < holes.size(); i++) {
            Hole h = holes.get(i);
            out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"upper\":%d,\"x\":%d,\"y\":%d,\"w\":%d,\"d\":%d,\"hall\":\"%s\"}", h.upper, h.x, h.y, h.w, h.d, floor[h.upper + 1].rooms.get(h.hall).set));
        }
        out.append("],\"roomList\":[");
        boolean first = true;
        for (Floor f : floor) {
            for (Room q : f.rooms) {
                if (q.far < 0) continue;
                out.append(first ? "" : ",").append(String.format(Locale.ROOT, "{\"floor\":%d,\"set\":\"%s\",\"x\":%d,\"y\":%d,\"w\":%d,\"d\":%d,\"far\":%d,\"secret\":%b}", f.index, q.set, q.x0, q.y0, q.w(), q.d(), q.far, q.secret));
                first = false;
            }
        }
        out.append("],\"doorList\":[");
        first = true;
        for (Floor f : floor) {
            for (Door d : f.doors) {
                out.append(first ? "" : ",").append(String.format(Locale.ROOT, "[%d,%d,%d,%d,%d,%d]", f.index, d.x, d.y, d.dx, d.dy, d.what));
                first = false;
            }
        }
        return out.append("]").toString();
    }

    private static final float LAST = Stair.LONG;

    /** Whether every open square of a floor joins on foot, by the squares alone (rises and doors as laid), for the sweeps. */
    String wrong() {
        for (Floor f : floor) {
            int[] seen = new int[part * part];
            ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
            Room in = f.rooms.get(f.in);
            for (int y = in.y0; y <= in.y1 && todo.isEmpty(); y++) {
                for (int x = in.x0; x <= in.x1 && todo.isEmpty(); x++) {
                    if (!doorstep(f, x, y)) continue;
                    seen[at(x, y)] = 1;
                    todo.add(at(x, y));
                }
            }
            while (!todo.isEmpty()) {
                int c = todo.poll(), x = c % part, y = c / part;
                for (int[] d : Maze.DIRS) {
                    int nx = x + d[0], ny = y + d[1], i = at(nx, ny);
                    if (f.kind[i] == MazeShape.ROCK || seen[i] != 0) continue;
                    Stair s = stairAt(f.index, nx, ny), t = stairAt(f.index, x, y);
                    float a = t != null ? t.height(t.level(x, y)) - walk(f.index) : f.lift[c], b = s != null ? s.height(s.level(nx, ny)) - walk(f.index) : f.lift[i];
                    if (Math.abs(a - b) > 0.34f || hole(f.index, nx, ny)) continue;
                    seen[i] = 1;
                    todo.add(i);
                }
            }
            for (int i = 0; i < seen.length; i++) {
                if (f.kind[i] == MazeShape.ROCK || seen[i] != 0 || hole(f.index, i % part, i / part)) continue;
                return "floor " + f.index + " square " + i % part + "," + i / part + " (" + (f.room[i] < 0 ? "a doorway" : f.rooms.get(f.room[i]).set) + ") not walked to";
            }
            for (Hole h : holes) {
                if (h.upper != f.index) continue;
                for (int y = h.y; y < h.y + h.d; y++) {
                    for (int x = h.x; x < h.x + h.w; x++) if (f.kind[at(x, y)] != MazeShape.ROOM || floor[f.index + 1].kind[at(x, y)] != MazeShape.ROOM) return "floor " + f.index + " hole at " + x + "," + y + " over rock";
                }
            }
            for (int y = 0; y < part; y++) for (int x = 0; x < part; x++) if ((x < 1 || y < 1 || x >= part - 1 || y >= part - 1) && f.kind[at(x, y)] != MazeShape.ROCK) return "floor " + f.index + " open at its edge";
        }
        return "";
    }

    /** sweep FROM TO FLOORS SIZE [TANGLE WELLS PIECES], or map SEED FLOORS SIZE [TANGLE WELLS PIECES]: plans made outside the game. PIECES g1, g2 or g3 is a keep of places (`grid`). */
    public static void main(String[] a) {
        boolean sweep = a[0].equals("sweep");
        int base = sweep ? 3 : 2;
        int floors = Integer.parseInt(a[base]), size = Integer.parseInt(a[base + 1]), tangle = a.length > base + 2 ? Integer.parseInt(a[base + 2]) : 1, wells = a.length > base + 3 ? Integer.parseInt(a[base + 3]) : 1, pieces = a.length > base + 4 ? Integer.parseInt(a[base + 4].replace("g", "")) : 2;
        boolean grid = a.length <= base + 4 || a[base + 4].startsWith("g");
        if (!sweep) {
            CastlePlan c = plan(Long.parseLong(a[1]), floors, size, tangle, wells, pieces, grid);
            System.out.println(c.describe());
            for (int k = 0; k < floors; k++) System.out.println("floor " + k + ", " + c.floor[k].storey.name + "\n" + c.map(k));
            return;
        }
        long from = Long.parseLong(a[1]), to = Long.parseLong(a[2]), began = System.nanoTime();
        int failed = 0, bad = 0;
        for (long s = from; s <= to; s++) {
            try {
                CastlePlan c = plan(s, floors, size, tangle, wells, pieces, grid);
                String wrong = c.wrong();
                if (!wrong.isEmpty()) bad++;
                System.out.println(c.describe() + (wrong.isEmpty() ? "" : " WRONG: " + wrong));
            } catch (RuntimeException e) {
                failed++;
                System.out.println("{\"seed\":" + s + ",\"error\":\"" + e + "\"}");
            }
        }
        System.out.println("why plans failed: " + why);
        System.out.println(String.format(Locale.ROOT, "{\"seeds\":%d,\"failed\":%d,\"wrong\":%d,\"msEach\":%.1f}", to - from + 1, failed, bad, (System.nanoTime() - began) / 1e6 / (to - from + 1)));
    }
}
