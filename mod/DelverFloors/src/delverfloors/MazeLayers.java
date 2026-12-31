package delverfloors;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The plan of a maze laid in thin layers (Settings.maze 6; docs/CROSSOVER.md, "A maze in thin layers"): no floors, but a stack
 * of layers each a passage high, PITCH apart, any two neighbours crossing anywhere by height, as the layers test is. Every
 * layer is a maze of its own on a grid of cells as the maze's floors are (a cell two squares wide, a square of wall
 * between), and a way goes up or down a layer wherever there is a ramp. This is the plan alone, made from the settings
 * and nothing else, with nothing of the game's in it, so it can be made again anywhere (the level, the chasers' ways, a
 * save) and swept over many seeds outside the game (main).
 *
 * What each thing takes, from the heights (a passage PASSAGE high, a slab PITCH - PASSAGE):
 *
 *   passage   its cell on its own layer only: any cell may have a passage over or under it
 *   ramp      a straight run of RUN cells from layer k down to k + 1, taken on both (nothing fits under its lower
 *             steps); its head a cell of layer k before the run, its foot a cell of k + 1 after it
 *   room      its cells on every layer it spans, from its floor's layer up (a room on the top layer rises above it
 *             freely). Entered at its floor from that layer's passages, and, with a gallery (a ledge along some of its
 *             walls on an inner layer, joined inside the room by a ramp down to the floor), from that layer's too
 *   well      rooms a layer high on layers running down, each with a hole in its floor into the next, the last a tall
 *             room: a way down that can't be climbed, and a way to see down
 *   hole      a passage cell's floor dropped into the passage below it, where that is a long walk round
 *
 * The plan, in order: the start (top layer, west edge) and the orb's room (a great room on the bottom layers, east, a
 * gallery round part of it); a well; slots for the game's rooms and our caverns; tall and low rooms; ramps between every
 * two layers, spread out; blocks of rock, so a layer is part maze, part rock; one growing tree over the cells of every
 * layer at once from the start, a ramp joining its head and foot and a room every layer it is entered from; ramps the
 * tree left out opened as ways round, or taken away; dead ends opened onto a far neighbour or filled in; holes. Then the
 * way from the start to the orb is judged (it must reach the bottom, climb a few times, and be neither too short nor too
 * long), and of TRIES plans the best is kept.
 */
final class MazeLayers {
    /**
     * How far apart layers are, a passage's height; where two layers' bands are split and a body crosses, over the lower
     * one's walk. Steps are a quarter apart (STEP), so no floor is at the split (in the slab, between the lower passage's
     * roof at 1.5 and the upper floor at 2) and none at the crossing (between the third and fourth steps of a ramp).
     */
    static final float PITCH = 2f, PASSAGE = 1.5f, SPLIT_OVER = 1.8f, CROSS_OVER = 1.125f;
    /** A ramp: a run of so many cells (8 squares), so many steps. */
    static final int RUN = 3, STEPS = 8;
    static final float STEP = PITCH / STEPS;
    /** The first cell's first square; a cell and its wall (as Maze). */
    static final int EDGE = 3, CELL = 3;
    /** Plans tried; the best kept. */
    static final int TRIES = 10;
    /** What a cell is on a layer. */
    static final byte ROCK = 0, PASS = 1, ROOM = 2, RAMP = 3, SOLID = 5;
    /** What a room is for. */
    static final int PLAIN = 0, START = 1, ORB = 2, WELL = 3, PIECE = 4, CAVERN = 5, LOW = 6, GONE = 7;
    /** Room.cavern: which of our caverns. */
    static final int SINKHOLE = 1, VAULT = 2;
    static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** Wall sides, as bits: north (j0), east, south, west. */
    static final int N = 1, E = 2, S = 4, W = 8;

    final long seed;
    final int layers, size, part, n, nn, tangle, chambers, wells;
    final byte[][] cell;
    final boolean[][] east, south;
    /** The room, ramp at each layer's cell (-1: none). */
    final int[][] roomAt, rampAt;
    final List<Room> rooms = new ArrayList<Room>();
    final List<Ramp> ramps = new ArrayList<Ramp>();
    final List<int[]> holes = new ArrayList<int[]>();
    final boolean[][] holeAt;
    int startRoom, orbRoom, start;
    /** The tree's place of each node (layer * nn + cell) when taken, and the judged route. */
    Route route;
    int attempt;
    /** Dead ends found, opened, filled; ramps taken out; cells made rock by blocks. */
    int rampsAdded, roomsGone, deadEnds, opened, filled, rampsDropped, blocked, shortcuts, routeBefore, upsBefore, backOuts, cutOff;
    /** The depth the spine was planned to go through, layer by layer. */
    String profile = "";

    static final class Room {
        int i, j, w, d, bottom, height, what;
        /** Its gallery's layer (-1: none) and the walls it runs along; a bridge across at that layer (-1 none, 0 east-west, 1 north-south). */
        int gallery = -1, sides, bridge = -1;
        /**
         * One of our caverns (PitCaverns), from the seed: a sinkhole (entered at its rim, on its top layer, by three sides; its
         * floor its bottom layer's) or a vault (entered on its floor by two sides next to each other). The sides it is
         * entered by: north 1, east 2, south 4, west 8. Chasms are not used: a body falls through thin layers.
         */
        int cavern, ways;
        boolean taken;

        int top() {
            return Math.max(0, bottom - height + 1);
        }

        boolean has(int i0, int j0) {
            return i0 >= i && j0 >= j && i0 < i + w && j0 < j + d;
        }

        boolean edge(int i0, int j0) {
            return has(i0, j0) && (i0 == i || j0 == j || i0 == i + w - 1 || j0 == j + d - 1);
        }

        /** Whether its cell at layer k is a place to come into it from outside: its floor's edge, or its gallery's walls and bridge ends. */
        boolean entered(int k, int i0, int j0) {
            if (!edge(i0, j0)) return false;
            // One of the game's rooms (MazeLayersBuild.piece) is come into as it was made: at the middle of a side, on its floor.
            if (what == PIECE || what == CAVERN) {
                boolean midI = i0 - i == 2 || i0 - i == 3, midJ = j0 - j == 2 || j0 - j == 3;
                int open = what == PIECE ? N | E | S | W : ways;
                return k == (cavern == SINKHOLE ? top() : bottom)
                        && (j0 == j && midI && (open & N) != 0 || j0 == j + d - 1 && midI && (open & S) != 0 || i0 == i && midJ && (open & W) != 0 || i0 == i + w - 1 && midJ && (open & E) != 0);
            }
            if (k == bottom) return true;
            if (k != gallery) return false;
            if ((sides & N) != 0 && j0 == j || (sides & S) != 0 && j0 == j + d - 1 || (sides & W) != 0 && i0 == i || (sides & E) != 0 && i0 == i + w - 1) return true;
            int mi = i + w / 2, mj = j + d / 2;
            return bridge == 0 && j0 == mj || bridge == 1 && i0 == mi;
        }

        /** Whether its cell at layer k is ledge to stand on (its gallery or bridge); its floor's layer is all floor. */
        boolean ledge(int k, int i0, int j0) {
            if (k != gallery || !has(i0, j0)) return false;
            if ((sides & N) != 0 && j0 == j || (sides & S) != 0 && j0 == j + d - 1 || (sides & W) != 0 && i0 == i || (sides & E) != 0 && i0 == i + w - 1) return true;
            int mi = i + w / 2, mj = j + d / 2;
            return bridge == 0 && j0 == mj || bridge == 1 && i0 == mi;
        }
    }

    static final class Ramp {
        /** Its upper layer, its head (a cell of layer k), which way it runs (DIRS), its run, its foot (a cell of k + 1). */
        int k, head, dir, foot;
        int[] run = new int[RUN];
        boolean open;
    }

    static final class Route {
        int length, ups, downs, deepest;
        String layers;
        boolean reached;
        double score;
    }

    private MazeLayers(long seed, int layers, int size, int tangle, int chambers, int wells) {
        this.seed = seed;
        this.layers = layers;
        this.size = size;
        this.tangle = tangle;
        this.chambers = chambers;
        this.wells = wells;
        part = 17 * size;
        n = (part - EDGE - 2) / CELL;
        nn = n * n;
        cell = new byte[layers][nn];
        east = new boolean[layers][nn];
        south = new boolean[layers][nn];
        roomAt = new int[layers][nn];
        rampAt = new int[layers][nn];
        holeAt = new boolean[layers][nn];
        for (int k = 0; k < layers; k++) {
            Arrays.fill(roomAt[k], -1);
            Arrays.fill(rampAt[k], -1);
        }
    }

    /** A layer's walking height. */
    static float walk(int k) {
        return -0.5f - PITCH * k;
    }

    static int square(int c) {
        return EDGE + c * CELL;
    }

    /** The last plan made, and what it was made from: the level, the chasers' ways and the map all ask for it. */
    private static MazeLayers last;
    private static String lastKey;

    /** The plan a maze's settings make: twice as many layers as floors chosen. */
    static synchronized MazeLayers plan(Settings s) {
        String key = s.seed + "/" + s.floors + "/" + s.size + "/" + s.tangle + "/" + s.chambers + "/" + s.wells;
        if (!key.equals(lastKey)) {
            last = plan(s.seed, 2 * s.floors, s.size, s.tangle, s.chambers, s.wells);
            lastKey = key;
        }
        return last;
    }

    /** The plan its settings make: the same settings always give the same one. Layers: twice the floors chosen. */
    static MazeLayers plan(long seed, int layers, int size, int tangle, int chambers, int wells) {
        MazeLayers best = null;
        int good = 0, wantUps = Math.max(1, layers / 5);
        for (int attempt = 0; attempt < TRIES * 4 && (best == null || attempt < TRIES) && good < 4; attempt++) {
            MazeLayers m = new MazeLayers(seed, layers, size, tangle, chambers, wells);
            m.attempt = attempt;
            if (!m.lay(new Random(Dungeon.mix(seed, 600, attempt)))) continue;
            // Good enough: climbs as wanted, its length within a fifth of the aim. Four such and the best is kept.
            if (m.route.ups >= wantUps && m.route.score > wantUps * 10 - 4) good++;
            if (best == null || m.route.score > best.route.score) best = m;
        }
        if (best == null) throw new IllegalStateException("no maze in layers could be laid in " + TRIES * 4 + " tries");
        return best;
    }

    int at(int i, int j) {
        return i + j * n;
    }

    boolean inside(int i, int j) {
        return i >= 0 && j >= 0 && i < n && j < n;
    }

    // ------------------------------------------------------------------------------------------------ laying

    private boolean lay(Random r) {
        // After many failed tries (small layers crowded with rooms), half the rooms and fewer climbs.
        boolean relax = attempt >= 2 * TRIES;
        float scale = nn / 441f * (relax ? 0.5f : 1f);
        // The start: on the top layer at the west edge, rising above it; the way out is in the rock beside it.
        int sy = 1 + r.nextInt(n - 4);
        startRoom = addRoom(0, sy, 3, 3, 0, 2, START);
        start = at(1, sy + 1);
        // The orb's room: a great room on the bottom layers, as far east as fits, its gallery on the layer above its floor.
        int[] best = null;
        Room probe = new Room();
        for (int tries = 0; tries < 80; tries++) {
            int i = n - 6 - r.nextInt(Math.max(1, n / 3)), j = r.nextInt(n - 5);
            if (i < 0 || !free(i, j, 5, 5, layers - 1, Math.min(3, layers))) continue;
            int far = i + Math.abs(j - sy);
            if (best == null || far > best[2]) best = new int[] {i, j, far};
        }
        if (best == null) return false;
        orbRoom = addRoom(best[0], best[1], 5, 5, layers - 1, Math.min(3, layers), ORB);
        if (layers >= 2) gallery(rooms.get(orbRoom), layers - 2, r);
        // A well: rooms a layer high down three or four layers, each with a hole into the next, ending in a tall room.
        for (int w = 0; w < wells && layers >= 5; w++) layWell(r);
        // Slots for the game's own rooms (17 squares, six cells) and our caverns, each two or three layers tall.
        int pieces = Math.round(layers * (chambers + 1) * scale * 0.35f), caverns = Math.round(layers * scale / 4f);
        for (int made = 0, tries = 0; made < pieces && tries < 60 * pieces; tries++) {
            int b = 1 + r.nextInt(layers - 1), i = r.nextInt(n - 5), j = r.nextInt(n - 5);
            if (!free(i, j, 6, 6, b, 2)) continue;
            addRoom(i, j, 6, 6, b, 2, PIECE);
            made++;
        }
        for (int made = 0, tries = 0; made < caverns && tries < 60 * caverns; tries++) {
            int b = 2 + r.nextInt(Math.max(1, layers - 2)), i = r.nextInt(n - 5), j = r.nextInt(n - 5);
            if (b >= layers || !free(i, j, 6, 6, b, 3)) continue;
            Room q = rooms.get(addRoom(i, j, 6, 6, b, 3, CAVERN));
            // Its kind and ways from the seed alone, so the dice of the rest of the plan are as they were.
            long h = Dungeon.mix(seed, 650, made);
            int side = (int) ((h >>> 8) & 3);
            q.cavern = ((h >>> 20) & 1) == 0 ? SINKHOLE : VAULT;
            q.ways = q.cavern == SINKHOLE ? (N | E | S | W) & ~(1 << side) : (1 << side) | (1 << ((side + 1) & 3));
            made++;
        }
        // Rooms of the maze's own: great ones (three layers, a gallery and sometimes a bridge), tall ones (two, half with
        // a gallery), and low ones (one).
        int many = chambers;
        int[][] kinds = {{5, 7, 4, 5, 3, Math.round(layers * (many + 1) * scale * 0.2f)}, {3, 5, 3, 4, 2, Math.round(layers * (many + 1) * scale * 0.5f)},
                {2, 3, 2, 2, 1, Math.round(layers * (many + 1) * scale * 0.5f)}};
        for (int[] q : kinds) {
            for (int made = 0, tries = 0; made < q[5] && tries < 80 * Math.max(1, q[5]); tries++) {
                int w = q[0] + r.nextInt(q[1] - q[0] + 1), d = q[2] + r.nextInt(q[3] - q[2] + 1);
                if (r.nextBoolean()) {
                    int t = w;
                    w = d;
                    d = t;
                }
                int h = Math.min(q[4], layers), b = h - 1 + r.nextInt(layers - h + 1), i = r.nextInt(n - w + 1), j = r.nextInt(n - d + 1);
                if (!free(i, j, w, d, b, h)) continue;
                Room room = rooms.get(addRoom(i, j, w, d, b, h, h == 1 ? LOW : PLAIN));
                if (h >= 3 || h == 2 && r.nextBoolean()) gallery(room, b - 1, r);
                // A bridge across, meeting the gallery: north to south from a gallery on the north or south wall.
                if (room.gallery >= 0 && w >= 4 && d >= 4 && r.nextFloat() < 0.5f) room.bridge = (room.sides & (N | S)) != 0 ? 1 : 0;
                made++;
            }
        }
        // Ramps between every two layers, spread out.
        int want = Math.max(3, Math.round(4 * scale));
        for (int k = 0; k + 1 < layers; k++) {
            int made = 0;
            for (int tries = 0; tries < 400 && made < want; tries++) if (layRamp(k, r, made)) made++;
            if (made == 0) return false;
        }
        boolean[] in = new boolean[layers * nn];
        List<Integer> live = new ArrayList<Integer>();
        if (!spine(r, in, live)) return false;
        block(r);
        carve(r, in, live);
        // A room the tree never came to is rock again.
        for (int q = 0; q < rooms.size(); q++) {
            Room room = rooms.get(q);
            if (room.taken) continue;
            if (room.what == START || room.what == ORB) return fail("start or orb not reached");
            for (int k = room.top(); k <= room.bottom; k++)
                for (int j = room.j; j < room.j + room.d; j++)
                    for (int i = room.i; i < room.i + room.w; i++) {
                        cell[k][at(i, j)] = ROCK;
                        roomAt[k][at(i, j)] = -1;
                    }
            room.what = GONE;
            roomsGone++;
        }
        // The route as the spine made it: ways round may shorten it a little, not cut it short.
        Route was = judge();
        routeBefore = was.length;
        upsBefore = was.ups;
        traceJudge = System.getProperty("trace") != null;
        if (traceJudge) judge();
        traceJudge = false;
        if (System.getProperty("trace") != null) System.out.println("attempt " + attempt + " spine " + profile + " | after carve " + was.ups + " ups: " + was.layers);
        // Ramps the tree left out: a way round where both ends were reached, else taken away.
        float loop = tangle == 0 ? 0.3f : tangle == 1 ? 0.6f : 0.9f;
        for (Ramp p : ramps) {
            if (p.open) continue;
            boolean both = cell[p.k][p.head] == PASS && cell[p.k + 1][p.foot] == PASS;
            if (both && r.nextFloat() < loop) {
                p.open = true;
                if (keepsRoute()) continue;
                p.open = false;
                shortcuts++;
            }
            dropRamp(p);
        }
        deadEnds(r);
        layHoles(r);
        route = judge();
        if (!route.reached) return false;
        if (!backOut()) return fail("a place with no way back");
        route = judge();
        return route.reached;
    }

    /**
     * Sees that every place got to has a way back to the start: a well's lower rooms are taken with its top, and what
     * grew from them may join the rest only by the fall (seed 9: a well's bottom room and a passage off it). Where a place
     * has none, a wall between it and a neighbour on its layer that has one is opened, if the way to the orb keeps its
     * climbs. Returns whether none is left without.
     */
    private boolean backOut() {
        for (int round = 0; round < 40; round++) {
            boolean[] back = returns();
            int[] far = distances(start);
            boolean any = false, opened = false;
            for (int v = 0; v < layers * nn && !opened; v++) {
                if (far[v] < 0 || back[v]) continue;
                any = true;
                int k = v / nn, c = v % nn;
                if (!joinable(k, c)) continue;
                for (int di = 0; di < 4 && !opened; di++) {
                    int i = c % n + DIRS[di][0], j = c / n + DIRS[di][1];
                    if (!inside(i, j) || joined(k, c, di)) continue;
                    int to = at(i, j);
                    if (!back[k * nn + to] || !joinable(k, to)) continue;
                    // Two cells of one room are one place already.
                    if (roomAt[k][c] >= 0 && roomAt[k][c] == roomAt[k][to]) continue;
                    join(k, c, to);
                    if (keepsRoute()) {
                        opened = true;
                        backOuts++;
                    } else {
                        unjoin(k, c, to);
                    }
                }
            }
            if (!any) {
                // What was got to only through what was cut off is cut off too.
                boolean more = false;
                for (int v = 0; v < layers * nn; v++) {
                    int k = v / nn, c = v % nn;
                    if (far[v] >= 0) continue;
                    boolean gone = cell[k][c] == PASS;
                    if (cell[k][c] == ROOM && roomAt[k][c] >= 0) {
                        gone = true;   // a room is got to where any of its places to come in by is
                        for (int e : entries(roomAt[k][c])) if (far[e] >= 0) gone = false;
                    }
                    if (gone) {
                        if (!cut(v)) return false;
                        more = true;
                    }
                }
                if (!more) return true;
                continue;
            }
            if (!opened) opened = dig(back, far);
            if (!opened) {
                // No way back can be made without a way round the climbs: what has none is taken out, its rooms rock
                // again, the ramps and holes into it shut. The orb or the start among it: no plan.
                for (int v = 0; v < layers * nn; v++) {
                    if (far[v] < 0 || back[v]) continue;
                    if (!cut(v)) return false;
                    opened = true;
                }
                Route now = judge();
                if (!now.reached || now.ups < upsBefore) return false;
            }
            if (!opened) {
                if (System.getProperty("backtrace") != null) {
                    int stuck = 0;
                    StringBuilder where = new StringBuilder();
                    for (int v = 0; v < layers * nn; v++) {
                        if (far[v] < 0 || back[v]) continue;
                        stuck++;
                        if (where.length() < 300) where.append(' ').append(v / nn).append(':').append(v % nn % n).append(',').append(v % nn / n).append(cell[v / nn][v % nn] == ROOM ? "r" + roomAt[v / nn][v % nn] + (rooms.get(roomAt[v / nn][v % nn]).what) : "p");
                    }
                    System.out.println("attempt " + attempt + " round " + round + " stuck " + stuck + ":" + where);
                }
                return false;
            }
        }
        return false;
    }

    /**
     * A passage dug through rock on one layer from a place with no way back to the nearest that has one, shortest first,
     * if the way to the orb keeps its climbs; taken away again if not. Returns whether one was dug.
     */
    private boolean dig(boolean[] back, int[] far) {
        for (int k = 0; k < layers; k++) {
            int[] from = new int[nn];
            Arrays.fill(from, -2);
            int[] queue = new int[nn];
            int head = 0, tail = 0;
            for (int c = 0; c < nn; c++) {
                int v = k * nn + c;
                if (far[v] >= 0 && !back[v] && joinable(k, c)) {
                    from[c] = -1;
                    queue[tail++] = c;
                }
            }
            if (tail == 0) continue;
            List<Integer> tried = new ArrayList<Integer>();
            while (head < tail) {
                int c = queue[head++];
                for (int di = 0; di < 4; di++) {
                    int i = c % n + DIRS[di][0], j = c / n + DIRS[di][1];
                    if (!inside(i, j)) continue;
                    int to = at(i, j);
                    if (from[to] != -2) continue;
                    // A way out found: a place that leads back, reached through rock (one step at least).
                    if (back[k * nn + to] && joinable(k, to) && cell[k][c] == ROCK) {
                        if (tunnel(k, from, c, to)) return true;
                        continue;
                    }
                    if (cell[k][to] != ROCK || rampAt[k][to] >= 0 || roomAt[k][to] >= 0) continue;
                    from[to] = c;
                    queue[tail++] = to;
                }
                if (tail - head > nn) break;
            }
        }
        return false;
    }

    /** The passage from where the search began, back along from[], through rock cell c to the cell beyond. */
    private boolean tunnel(int k, int[] from, int c, int beyond) {
        List<Integer> path = new ArrayList<Integer>();
        path.add(beyond);
        for (int x = c; x >= 0; x = from[x]) path.add(x);
        for (int x : path) if (cell[k][x] == ROCK) cell[k][x] = PASS;
        for (int a = 0; a + 1 < path.size(); a++) join(k, path.get(a), path.get(a + 1));
        if (keepsRoute()) {
            backOuts++;
            return true;
        }
        for (int a = 0; a + 1 < path.size(); a++) unjoin(k, path.get(a), path.get(a + 1));
        for (int a = 1; a + 1 < path.size(); a++) cell[k][path.get(a)] = ROCK;
        return false;
    }

    /** Takes a place out of the maze: a passage cell, or the whole room it is in. Returns false for the start's or orb's room. */
    private boolean cut(int v) {
        int k = v / nn, c = v % nn;
        int q = roomAt[k][c];
        if (cell[k][c] == ROOM && q >= 0) {
            Room room = rooms.get(q);
            if (room.what == START || room.what == ORB) return false;
            for (int a = room.top(); a <= room.bottom; a++)
                for (int j = room.j; j < room.j + room.d; j++)
                    for (int i = room.i; i < room.i + room.w; i++) shut(a, at(i, j));
            room.what = GONE;
            roomsGone++;
            return true;
        }
        if (k == 0 && c == start) return false;
        shut(k, c);
        return true;
    }

    /** A cell made rock: its joins, the ramp it ends and the holes into and out of it gone. */
    private void shut(int k, int c) {
        for (int di = 0; di < 4; di++) {
            int i = c % n + DIRS[di][0], j = c / n + DIRS[di][1];
            if (inside(i, j) && joined(k, c, di)) unjoin(k, c, at(i, j));
        }
        int p = rampAt[k][c];
        if (p >= 0 && cell[k][c] != RAMP) {
            Ramp q = ramps.get(p);
            if (q.k == k && q.head == c || q.k + 1 == k && q.foot == c) {
                q.open = false;
                if (q.run.length > 0) dropRamp(q);
            }
        }
        for (int a : new int[] {k, k - 1}) {
            if (a < 0 || !holeAt[a][c]) continue;
            holeAt[a][c] = false;
            for (int h = holes.size() - 1; h >= 0; h--) if (holes.get(h)[0] == a && holes.get(h)[1] == c) holes.remove(h);
        }
        cell[k][c] = ROCK;
        roomAt[k][c] = -1;
        cutOff++;
    }

    /** Whether a cell of a layer can be joined to a neighbour: a passage, or a room's place to come in by. */
    private boolean joinable(int k, int c) {
        return cell[k][c] == PASS && rampAt[k][c] < 0 || cell[k][c] == ROOM && rooms.get(roomAt[k][c]).entered(k, c % n, c / n);
    }

    /** Every place from which the start is got to: the walk of distances, every way turned round. */
    boolean[] returns() {
        int total = layers * nn;
        int[] from = new int[total * 4], to = new int[total * 4];
        int edges = 0;
        int[] out = new int[6];
        for (int v = 0; v < total; v++) {
            int k = v / nn, c = v % nn;
            if (cell[k][c] != PASS && cell[k][c] != ROOM) continue;
            int count = links(v, out);
            int room = roomAt[k][c];
            int[] more = room < 0 ? new int[0] : entries(room);
            int below = room < 0 ? -1 : wellBelow(room);
            int[] drops = below < 0 ? new int[0] : entries(below);
            int need = edges + count + more.length + drops.length;
            if (need > from.length) {
                from = Arrays.copyOf(from, need * 2);
                to = Arrays.copyOf(to, need * 2);
            }
            for (int e = 0; e < count; e++) {
                from[edges] = v;
                to[edges++] = out[e];
            }
            for (int e : more) {
                from[edges] = v;
                to[edges++] = e;
            }
            for (int e : drops) {
                if (e / nn != rooms.get(below).bottom) continue;
                from[edges] = v;
                to[edges++] = e;
            }
        }
        // Turned round: for each place, the places with a way into it.
        int[] start0 = new int[total + 1];
        for (int e = 0; e < edges; e++) start0[to[e] + 1]++;
        for (int v = 0; v < total; v++) start0[v + 1] += start0[v];
        int[] into = new int[edges], fill = Arrays.copyOf(start0, total);
        for (int e = 0; e < edges; e++) into[fill[to[e]]++] = from[e];
        boolean[] back = new boolean[total];
        int[] queue = new int[total];
        int head = 0, tail = 0;
        // The start is inside its room, where no way leads but to the room's places to come in by: those count as it.
        back[start] = true;
        queue[tail++] = start;
        if (roomAt[0][start] >= 0) {
            for (int e : entries(roomAt[0][start])) {
                if (back[e]) continue;
                back[e] = true;
                queue[tail++] = e;
            }
        }
        while (head < tail) {
            int v = queue[head++];
            for (int e = start0[v]; e < start0[v + 1]; e++) {
                int u = into[e];
                if (back[u]) continue;
                back[u] = true;
                queue[tail++] = u;
            }
        }
        return back;
    }

    /** Whether a room can go there: every cell on every layer it spans, and a cell round it on its floor's layer, rock. */
    private boolean free(int i0, int j0, int w, int d, int bottom, int height) {
        if (bottom < 0 || bottom >= layers || i0 < 0 || j0 < 0 || i0 + w > n || j0 + d > n) return false;
        for (int k = Math.max(0, bottom - height + 1); k <= bottom; k++) {
            int ring = k == bottom ? 1 : 0;
            for (int j = j0 - ring; j < j0 + d + ring; j++) {
                for (int i = i0 - ring; i < i0 + w + ring; i++) {
                    if (!inside(i, j)) continue;
                    if (cell[k][at(i, j)] != ROCK) return false;
                }
            }
        }
        return true;
    }

    private int addRoom(int i, int j, int w, int d, int bottom, int height, int what) {
        Room q = new Room();
        q.i = i;
        q.j = j;
        q.w = w;
        q.d = d;
        q.bottom = bottom;
        q.height = height;
        q.what = what;
        int index = rooms.size();
        rooms.add(q);
        for (int k = q.top(); k <= bottom; k++) {
            for (int jj = j; jj < j + d; jj++) {
                for (int ii = i; ii < i + w; ii++) {
                    cell[k][at(ii, jj)] = ROOM;
                    roomAt[k][at(ii, jj)] = index;
                }
            }
        }
        return index;
    }

    /** A gallery on layer k along one or two of a room's walls. */
    /**
     * A gallery on layer k (a layer above the room's floor) along one of a room's walls, with a stair down inside the room
     * from its end to the floor (built by MazeLayersBuild: RUN cells along the next column or row in, so the room must be
     * RUN + 1 cells deep across that wall). None in a room too small either way.
     */
    private void gallery(Room q, int k, Random r) {
        if (k < q.top() || k >= q.bottom || k != q.bottom - 1) return;
        List<Integer> can = new ArrayList<Integer>();
        if (q.d >= RUN + 1 && q.w >= 3) {
            can.add(N);
            can.add(S);
        }
        if (q.w >= RUN + 1 && q.d >= 3) {
            can.add(E);
            can.add(W);
        }
        if (can.isEmpty()) return;
        q.gallery = k;
        q.sides = can.get(r.nextInt(can.size()));
    }

    private void layWell(Random r) {
        int deep = 3 + r.nextInt(2);
        for (int tries = 0; tries < 80; tries++) {
            int t = 1 + r.nextInt(Math.max(1, layers - deep - 2)), i = 1 + r.nextInt(n - 6), j = 1 + r.nextInt(n - 6);
            int last = t + deep - 1;
            if (last + 1 >= layers) continue;
            boolean ok = true;
            for (int k = t; k <= last && ok; k++) ok = free(i, j, 4, 4, k, 1);
            if (!ok || !free(i, j, 4, 4, last + 1, 1)) continue;
            for (int k = t; k <= last; k++) addRoom(i, j, 4, 4, k, 1, WELL);
            // The tall room it ends in: its floor a layer below the last well room, under it.
            addRoom(i, j, 4, 4, last + 1, 1, WELL);
            return;
        }
    }

    /** A ramp from layer k down to k + 1: its run in rock on both, its head and foot rock, far from the pair's others. */
    private boolean layRamp(int k, Random r, int made) {
        return layRamp(k, r, made, false);
    }

    /** A ramp laid for the spine where it is stuck: anywhere it fits, however near the pair's others. */
    private boolean layRamp(int k, Random r, int made, boolean anywhere) {
        int d = r.nextInt(4);
        int[] dir = DIRS[d];
        int hi = r.nextInt(n), hj = r.nextInt(n);
        int fi = hi + dir[0] * (RUN + 1), fj = hj + dir[1] * (RUN + 1);
        if (!inside(hi, hj) || !inside(fi, fj)) return false;
        if (cell[k][at(hi, hj)] != ROCK || cell[k + 1][at(fi, fj)] != ROCK) return false;
        // A cell is the end of one ramp at most: it knows only one.
        if (rampAt[k][at(hi, hj)] >= 0 || rampAt[k + 1][at(fi, fj)] >= 0) return false;
        int[] run = new int[RUN];
        for (int s = 0; s < RUN; s++) {
            int i = hi + dir[0] * (s + 1), j = hj + dir[1] * (s + 1);
            run[s] = at(i, j);
            if (cell[k][run[s]] != ROCK || cell[k + 1][run[s]] != ROCK) return false;
            // Nor over another ramp's head or foot, rock until that ramp is opened.
            if (rampAt[k][run[s]] >= 0 || rampAt[k + 1][run[s]] >= 0) return false;
        }
        // Spread out: no two of a pair within a third of the layer, measured at their middles.
        int mi = hi + dir[0] * 2, mj = hj + dir[1] * 2;
        for (Ramp p : ramps) {
            if (anywhere || p.k != k || p.run.length == 0) continue;
            int pi = p.run[1] % n, pj = p.run[1] / n;
            if (Math.abs(pi - mi) + Math.abs(pj - mj) < Math.min(7, n / 3)) return false;
        }
        Ramp p = new Ramp();
        p.k = k;
        p.head = at(hi, hj);
        p.foot = at(fi, fj);
        p.dir = d;
        p.run = run;
        int index = ramps.size();
        ramps.add(p);
        for (int c : run) {
            cell[k][c] = RAMP;
            cell[k + 1][c] = RAMP;
            rampAt[k][c] = index;
            rampAt[k + 1][c] = index;
        }
        // Its head and foot are kept for it: marked, so blocks of rock leave them.
        rampAt[k][p.head] = index;
        rampAt[k + 1][p.foot] = index;
        return true;
    }

    private void dropRamp(Ramp p) {
        for (int c : p.run) {
            cell[p.k][c] = ROCK;
            cell[p.k + 1][c] = ROCK;
            rampAt[p.k][c] = -1;
            rampAt[p.k + 1][c] = -1;
        }
        if (rampAt[p.k][p.head] == ramps.indexOf(p)) rampAt[p.k][p.head] = -1;
        if (rampAt[p.k + 1][p.foot] == ramps.indexOf(p)) rampAt[p.k + 1][p.foot] = -1;
        p.run = new int[0];
        rampsDropped++;
    }

    /** Blocks of rock on every layer, so a layer is part maze, part rock: a third of its free cells. */
    private void block(Random r) {
        for (int k = 0; k < layers; k++) {
            int free = 0;
            for (int c = 0; c < nn; c++) if (cell[k][c] == ROCK) free++;
            int want = free / 3;
            for (int tries = 0; tries < 400 && want > 0; tries++) {
                int w = 2 + r.nextInt(3), d = 2 + r.nextInt(3), i0 = r.nextInt(n - w + 1), j0 = r.nextInt(n - d + 1);
                boolean ok = true;
                for (int j = j0 - 1; j <= j0 + d && ok; j++) {
                    for (int i = i0 - 1; i <= i0 + w && ok; i++) {
                        if (!inside(i, j)) continue;
                        int c = at(i, j);
                        boolean in = i >= i0 && j >= j0 && i < i0 + w && j < j0 + d;
                        // Its own cells rock and kept for nothing; the ring round it not a ramp's end or the start.
                        if (in && (cell[k][c] != ROCK || rampAt[k][c] >= 0)) ok = false;
                        if (!in && (rampAt[k][c] >= 0 && cell[k][c] == ROCK || k == 0 && c == start)) ok = false;
                    }
                }
                if (!ok) continue;
                for (int j = j0; j < j0 + d; j++) {
                    for (int i = i0; i < i0 + w; i++) {
                        cell[k][at(i, j)] = SOLID;
                        want--;
                        blocked++;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the spine

    /**
     * The way from the start to the orb, laid first so that it goes up and down as it should: a profile of depths (down a
     * layer or two at a time, and now and then up one or two, a fifth of the layers' count of climbs or more), then on
     * each layer a winding passage through rock from where the way came onto it to the next ramp of the profile, a far
     * one, and the ramp. The rest of the maze grows off it (carve), so this is the way, give or take the ways round.
     */
    private boolean spine(Random r, boolean[] in, List<Integer> live) {
        takeRoom(startRoom, in, live);
        Room home = rooms.get(startRoom), orb = rooms.get(orbRoom);
        // Out of the start's room east, into rock.
        int door = -1, first = -1;
        for (int t = 0; t < home.w + home.d && first < 0; t++) {
            // East side first, then south and north.
            int i = t < home.d ? home.i + home.w - 1 : home.i + (t - home.d) % home.w, j = t < home.d ? home.j + t : t - home.d < home.w ? home.j + home.d - 1 : home.j;
            int oi = t < home.d ? i + 1 : i, oj = t < home.d ? j : t - home.d < home.w ? j + 1 : j - 1;
            if (!inside(oi, oj) || cell[0][at(oi, oj)] != ROCK || rampAt[0][at(oi, oj)] >= 0) continue;
            door = at(i, j);
            first = at(oi, oj);
        }
        if (first < 0) return fail("start walled in");
        join(0, door, first);
        takeCell(first, in, live);
        int k = 0, at = first, ups = 0, downsSince = 2, wantUps = attempt >= 2 * TRIES ? Math.max(1, layers / 10) : Math.max(1, layers / 5) + r.nextInt(2);
        StringBuilder depths = new StringBuilder("0");
        boolean[] used = new boolean[ramps.size() + 4 * layers + 16];
        weights = new int[nn];
        for (int guard = 0; guard < layers * 6 && k < layers - 1; guard++) {
            // Up now and then once a few layers down, while climbs are wanted and there is depth left to make them up.
            // Spread down the layers: the chance is the climbs still wanted over the descents still to make, and never two
            // climbs without two descents between, so the way doesn't bob between two layers.
            float chance = 1.4f * (wantUps - ups) / Math.max(1f, layers - 1 - k);
            boolean up = k >= 1 && ups < wantUps && k < layers - 1 && downsSince >= 2 && r.nextFloat() < Math.min(0.8f, Math.max(0.08f, chance));
            int moves = up ? 1 + (r.nextFloat() < 0.3f ? 1 : 0) : 1 + (r.nextFloat() < 0.35f ? 1 : 0);
            int made = 0;
            for (int m = 0; m < moves && (up ? k > 0 : k < layers - 1); m++) {
                // Nothing is laid when a step fails, so a climb that can't be made is a descent instead.
                int next = stepSpine(r, in, live, k, at, up, used, m == 0);
                if (next < 0 && up && made == 0) {
                    up = false;
                    next = stepSpine(r, in, live, k, at, false, used, true);
                }
                if (next < 0 && made == 0) return fail("spine stuck " + (up ? "up" : "down"));
                if (next < 0) break;
                made++;
                k += up ? -1 : 1;
                at = next;
                depths.append(' ').append(k);
            }
            if (up) {
                ups++;
                downsSince = 0;
            } else downsSince += made;
        }
        if (k != layers - 1) return fail("spine 3");
        // Last, to the orb's room on the bottom layer.
        int best = -1;
        for (int j = orb.j - 1; j <= orb.j + orb.d; j++)
            for (int i = orb.i - 1; i <= orb.i + orb.w; i++) {
                if (!inside(i, j) || orb.has(i, j) || cell[k][at(i, j)] != ROCK) continue;
                // Beside a way in on its floor.
                int ii = Math.max(orb.i, Math.min(orb.i + orb.w - 1, i)), jj = Math.max(orb.j, Math.min(orb.j + orb.d - 1, j));
                if (Math.abs(ii - i) + Math.abs(jj - j) != 1) continue;
                if (best < 0 || r.nextBoolean()) best = at(i, j);
            }
        if (best < 0 || !walkTo(r, in, live, k, at, best)) return fail("spine 4");
        int bi = best % n, bj = best / n;
        int ii = Math.max(orb.i, Math.min(orb.i + orb.w - 1, bi)), jj = Math.max(orb.j, Math.min(orb.j + orb.d - 1, bj));
        join(k, best, at(ii, jj));
        takeRoom(orbRoom, in, live);
        profile = depths.toString();
        return true;
    }

    static final java.util.Map<String, Integer> why = new java.util.TreeMap<String, Integer>();

    private static boolean fail(String reason) {
        Integer c = why.get(reason);
        why.put(reason, c == null ? 1 : c + 1);
        return false;
    }

    /** Random costs of crossing each cell, made new for each passage of the spine, so it winds. */
    private int[] weights;

    /** From cell `at` of layer k, the spine's passage to a ramp up or down and over it; the cell it comes onto, or -1. */
    private int stepSpine(Random r, boolean[] in, List<Integer> live, int k, int at, boolean up, boolean[] used, boolean far) {
        int best = -1;
        for (int round = 0; round < 2 && best < 0; round++) {
            // Stuck: a fresh ramp or two for the pair, wherever they fit, and again.
            if (round == 1) {
                int added = 0;
                for (int tries = 0; tries < 600 && added < 2; tries++) if (ramps.size() < used.length && layRamp(up ? k - 1 : k, r, 0, true)) added++;
                if (added == 0) break;
                rampsAdded += added;
            }
            // The ramps of the pair, unused, both ends rock, best first: the one whose distance from here is nearest to most of
            // a layer across (or, between two ramps of one move, the nearest), each tried in turn.
            List<float[]> order = new ArrayList<float[]>();
            for (int p = 0; p < ramps.size(); p++) {
                Ramp q = ramps.get(p);
                if (used[p] || q.k != (up ? k - 1 : k)) continue;
                int end = up ? q.foot : q.head, other = up ? q.head : q.foot;
                if (cell[k][end] != ROCK || cell[up ? k - 1 : k + 1][other] != ROCK) continue;
                int d = Math.abs(end % n - at % n) + Math.abs(end / n - at / n);
                order.add(new float[] {(far ? Math.abs(d - 0.8f * n) : d) + r.nextFloat() * 3f, p});
            }
            Collections.sort(order, (x, y) -> Float.compare(x[0], y[0]));
            for (float[] o : order) {
                Ramp q = ramps.get((int) o[1]);
                if (walkTo(r, in, live, k, at, up ? q.foot : q.head)) {
                    best = (int) o[1];
                    break;
                }
            }
        }
        if (best < 0) {
            fail("no way " + (up ? "up" : "down"));
            return -1;
        }
        Ramp q = ramps.get(best);
        int other = up ? q.head : q.foot, onto = up ? k - 1 : k + 1;
        used[best] = true;
        q.open = true;
        takeCell(onto * nn + other, in, live);
        return other;
    }

    /** A winding passage on layer k from a cell of the spine to a rock cell, through rock only; false if there is none. */
    private boolean walkTo(Random r, boolean[] in, List<Integer> live, int k, int from, int to) {
        for (int c = 0; c < nn; c++) weights[c] = 1 + r.nextInt(6);
        int[] cost = new int[nn], back = new int[nn];
        Arrays.fill(cost, Integer.MAX_VALUE);
        java.util.PriorityQueue<long[]> q = new java.util.PriorityQueue<long[]>(64, (x, y) -> Long.compare(x[0], y[0]));
        cost[from] = 0;
        back[from] = -1;
        q.add(new long[] {0, from});
        while (!q.isEmpty()) {
            long[] e = q.poll();
            int c = (int) e[1];
            if (e[0] != cost[c]) continue;
            if (c == to) break;
            for (int[] d : DIRS) {
                int i = c % n + d[0], j = c / n + d[1];
                if (!inside(i, j)) continue;
                int nc = at(i, j);
                int step = nc == to ? 1 : passCost(k, c, nc, in);
                if (step < 0) continue;
                if (cost[c] + step >= cost[nc]) continue;
                cost[nc] = cost[c] + step;
                back[nc] = c;
                q.add(new long[] {cost[nc], nc});
            }
        }
        if (cost[to] == Integer.MAX_VALUE) return false;
        for (int c = to; c != from; c = back[c]) {
            int b = back[c], rc = roomAt[k][c], rb = roomAt[k][b];
            // Inside one room there is nothing to join: its floor is open.
            if (rc < 0 || rc != rb) join(k, c, b);
            if (in[k * nn + c]) continue;
            if (rc >= 0) takeRoom(rc, in, live);
            else takeCell(k * nn + c, in, live);
        }
        return true;
    }

    /**
     * What it costs the spine to go from cell a to its neighbour b on layer k (-1: it can't): rock, at a random cost; a
     * room's floor not yet on the way, entered at its edge (a room on the way); another ramp's end only if there is no
     * other way, as it is that ramp's. Never a passage or room the spine has already been through: coming back to one
     * would let the way skip the climbs between.
     */
    private int passCost(int k, int a, int b, boolean[] in) {
        byte cb = cell[k][b];
        int rb = roomAt[k][b], ra = roomAt[k][a];
        // Out of a room and into it only where it is come into (a game's room at the middle of a side).
        if (cb == ROCK) return in[k * nn + b] || ra >= 0 && cell[k][a] == ROOM && !rooms.get(ra).entered(k, a % n, a / n) ? -1 : weights[b] + (rampAt[k][b] >= 0 ? 40 : 0);
        if (cb != ROOM) return -1;
        Room q = rooms.get(rb);
        if (k != q.bottom || q.what == ORB || q.what == WELL) return -1;
        if (rb == ra) return 2;
        return !q.taken && q.entered(k, b % n, b / n) ? 8 : -1;
    }



    /** Whether the way from the start to the orb, as the maze now stands, keeps its climbs and most of its length. */
    private boolean keepsRoute() {
        Route now = judge();
        return now.reached && now.ups >= upsBefore && now.length >= routeBefore * 0.85f;
    }

    /** The walk from the start to the orb's floor as the maze stands, in cells (-1: none). */
    private int routeLength() {
        Room orb = rooms.get(orbRoom);
        int[] far = distances(start);
        int best = -1;
        for (int j = orb.j; j < orb.j + orb.d; j++)
            for (int i = orb.i; i < orb.i + orb.w; i++) {
                int v = orb.bottom * nn + at(i, j);
                if (orb.entered(orb.bottom, i, j) && far[v] >= 0 && (best < 0 || far[v] < best)) best = far[v];
            }
        return best;
    }

    // ------------------------------------------------------------------------------------------------ the tree

    /** One growing tree over every layer's cells from the start, going on from the newest or from any, as tangle says. */
    private void carve(Random r, boolean[] in, List<Integer> live) {
        float newest = tangle == 0 ? 0.97f : tangle == 1 ? 0.8f : 0.55f;
        List<int[]> next = new ArrayList<int[]>();
        while (!live.isEmpty()) {
            int pick = r.nextFloat() < newest ? live.size() - 1 : r.nextInt(live.size());
            int v = live.get(pick), k = v / nn, c = v % nn;
            next.clear();
            for (int di = 0; di < 4; di++) {
                int i = c % n + DIRS[di][0], j = c / n + DIRS[di][1];
                if (!inside(i, j)) continue;
                int to = at(i, j);
                if (in[k * nn + to] || !canJoin(k, c, to)) continue;
                next.add(new int[] {0, di});
            }
            int p = rampAt[k][c];
            if (p >= 0 && cell[k][c] == PASS) {
                Ramp q = ramps.get(p);
                int other = q.k == k && q.head == c ? (k + 1) * nn + q.foot : q.k + 1 == k && q.foot == c ? q.k * nn + q.head : -1;
                if (other >= 0 && !q.open && !in[other]) next.add(new int[] {1, p});
            }
            if (next.isEmpty()) {
                live.remove(pick);
                continue;
            }
            int[] go = next.get(r.nextInt(next.size()));
            if (go[0] == 1) {
                Ramp q = ramps.get(go[1]);
                q.open = true;
                int other = q.k == k ? (k + 1) * nn + q.foot : q.k * nn + q.head;
                takeCell(other, in, live);
                continue;
            }
            int to = at(c % n + DIRS[go[1]][0], c / n + DIRS[go[1]][1]);
            join(k, c, to);
            int room = roomAt[k][to];
            if (room >= 0) takeRoom(room, in, live);
            else takeCell(k * nn + to, in, live);
        }
    }

    /** Whether the tree may go from a cell of layer k to its neighbour: rock to rock, or through a room's way in. */
    private boolean canJoin(int k, int from, int to) {
        byte a = cell[k][from], b = cell[k][to];
        int ra = roomAt[k][from], rb = roomAt[k][to];
        if (b == ROCK) return a == PASS || a == ROOM && rooms.get(ra).entered(k, from % n, from / n);
        if (b == ROOM && rb != ra) {
            Room q = rooms.get(rb);
            // A well's lower rooms are come into only by falling: their doors lead out, never in.
            return !q.taken && a == PASS && q.entered(k, to % n, to / n) && !wellAbove(rb);
        }
        return false;
    }

    private void takeCell(int v, boolean[] in, List<Integer> live) {
        int k = v / nn, c = v % nn;
        in[v] = true;
        if (cell[k][c] == ROCK) cell[k][c] = PASS;
        live.add(v);
    }

    /** A room is one place: every cell it is entered from, on every layer, is in at once. A well's rooms below it are reached by falling, so they are in with it. */
    private void takeRoom(int index, boolean[] in, List<Integer> live) {
        Room q = rooms.get(index);
        q.taken = true;
        int below = wellBelow(index);
        if (below >= 0 && !rooms.get(below).taken) takeRoom(below, in, live);
        for (int k = q.top(); k <= q.bottom; k++) {
            for (int j = q.j; j < q.j + q.d; j++) {
                for (int i = q.i; i < q.i + q.w; i++) {
                    int v = k * nn + at(i, j);
                    in[v] = true;
                    if (q.entered(k, i, j)) live.add(v);
                }
            }
        }
    }

    private void join(int k, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        if (hi - lo == 1) east[k][lo] = true;
        else south[k][lo] = true;
    }

    private void unjoin(int k, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        if (hi - lo == 1) east[k][lo] = false;
        else south[k][lo] = false;
    }

    boolean joined(int k, int a, int di) {
        int i = a % n + DIRS[di][0], j = a / n + DIRS[di][1];
        if (!inside(i, j)) return false;
        int b = at(i, j), lo = Math.min(a, b);
        return DIRS[di][0] != 0 ? east[k][lo] : south[k][lo];
    }

    /** A node's ways on: its layer's neighbours joined to it, an open ramp at its end, and its room's other places. */
    private int links(int v, int[] out) {
        int k = v / nn, c = v % nn, count = 0;
        for (int di = 0; di < 4; di++) {
            if (!joined(k, c, di)) continue;
            out[count++] = k * nn + c + DIRS[di][0] + DIRS[di][1] * n;
        }
        int p = rampAt[k][c];
        if (p >= 0 && cell[k][c] == PASS) {
            Ramp q = ramps.get(p);
            if (q.open && q.k == k && q.head == c) out[count++] = (k + 1) * nn + q.foot;
            else if (q.open && q.k + 1 == k && q.foot == c) out[count++] = q.k * nn + q.head;
        }
        // A hole: a drop to the layer below, one way.
        if (holeAt[k][c]) out[count++] = (k + 1) * nn + c;
        return count;
    }

    // ------------------------------------------------------------------------------------------------ dead ends, holes

    /** Each layer's dead ends: some opened onto a neighbour a long walk away (a way round), most filled in back to where they left. */
    private void deadEnds(Random r) {
        float open = tangle == 0 ? 0.15f : tangle == 1 ? 0.35f : 0.6f, fill = tangle == 0 ? 0.4f : 0.6f;
        List<Integer> ends = new ArrayList<Integer>();
        int[] out = new int[6];
        for (int v = 0; v < layers * nn; v++) if (deadEnd(v, out)) ends.add(v);
        deadEnds = ends.size();
        Collections.shuffle(ends, r);
        // How far each place is from the start: two neighbours far apart by it are a long walk apart, and a way between
        // them a way round. Worked out again after every ten opened.
        int[] far = distances(start);
        int since = 0;
        for (int v : ends) {
            if (!deadEnd(v, out)) continue;
            int k = v / nn, c = v % nn;
            float pick = r.nextFloat();
            if (pick < open) {
                if (since >= 10) {
                    far = distances(start);
                    since = 0;
                }
                int best = -1, most = n;
                for (int di = 0; di < 4; di++) {
                    int i = c % n + DIRS[di][0], j = c / n + DIRS[di][1];
                    if (!inside(i, j) || joined(k, c, di)) continue;
                    int to = at(i, j);
                    boolean ok = cell[k][to] == PASS || cell[k][to] == ROOM && rooms.get(roomAt[k][to]).entered(k, i, j);
                    int apart = far[k * nn + to] < 0 || far[v] < 0 ? -1 : Math.abs(far[k * nn + to] - far[v]);
                    if (!ok || apart <= most) continue;
                    most = apart;
                    best = to;
                }
                if (best >= 0) {
                    join(k, c, best);
                    if (keepsRoute()) {
                        opened++;
                        since++;
                        continue;
                    }
                    unjoin(k, c, best);
                    shortcuts++;
                }
            }
            if (pick > open + (1f - open) * fill) continue;
            // Filled in, back along the passage to where it leaves another.
            int end = v;
            while (deadEnd(end, out)) {
                int ek = end / nn, ec = end % nn, back = out[0] % nn;
                if (out[0] / nn != ek) break;
                unjoin(ek, ec, back);
                cell[ek][ec] = ROCK;
                filled++;
                end = out[0];
            }
        }
    }

    /** A passage cell with one way on, that is no ramp's end. */
    /** Whether a node is a passage's dead end: one way on, and that a passage on its own layer (not a ramp's end, not the start). */
    boolean deadEnd(int v) {
        return deadEnd(v, new int[6]);
    }

    private boolean deadEnd(int v, int[] out) {
        int k = v / nn, c = v % nn;
        if (cell[k][c] != PASS || rampAt[k][c] >= 0 || k == 0 && c == start) return false;
        if (links(v, out) != 1) return false;
        // Its one way in a room's doorway: a cell before a room is kept.
        return out[0] / nn == k && cell[k][out[0] % nn] == PASS;
    }

    /** Walking steps (cells, a ramp or a climb inside a room counted as CLIMB) from a node to every other; -1 where not reached. Where each was reached from is left in parent. */
    int[] distances(int from) {
        int total = layers * nn;
        int[] far = new int[total];
        Arrays.fill(far, -1);
        parent = new int[total];
        // Steps are 1 or CLIMB: a bucket of nodes for each distance, kept round in CLIMB + 1 buckets.
        if (buckets == null) {
            buckets = new int[CLIMB + 1][64];
            bucketSize = new int[CLIMB + 1];
        }
        Arrays.fill(bucketSize, 0);
        far[from] = 0;
        parent[from] = -1;
        push(0, from);
        int pending = 1;
        int[] out = new int[6];
        for (int now = 0; pending > 0; now++) {
            int b = now % buckets.length;
            // Nodes pushed into this bucket while it is read are a step of 0: none are, as every step is 1 or more.
            int size = bucketSize[b];
            int[] q = buckets[b];
            bucketSize[b] = 0;
            for (int e0 = 0; e0 < size; e0++) {
                int v = q[e0];
                pending--;
                if (far[v] != now) continue;
                int count = links(v, out);
                for (int e = 0; e < count; e++) pending += reach(v, out[e], now + (out[e] / nn < v / nn || isRamp(v, out[e]) ? CLIMB : 1), far);
                int room = roomAt[v / nn][v % nn];
                if (room < 0) continue;
                for (int to : entries(room)) pending += reach(v, to, now + (to / nn != v / nn ? CLIMB : 1), far);
                // A well's room drops into the one below it.
                int below = wellBelow(room);
                if (below < 0) continue;
                for (int to : entries(below)) if (to / nn == rooms.get(below).bottom) pending += reach(v, to, now + 1, far);
            }
        }
        return far;
    }

    private int[][] buckets;
    private int[] bucketSize;
    private int[][] entryCache;

    private void push(int d, int v) {
        int b = d % buckets.length;
        if (bucketSize[b] == buckets[b].length) buckets[b] = Arrays.copyOf(buckets[b], buckets[b].length * 2);
        buckets[b][bucketSize[b]++] = v;
    }

    /** A room's places to come in by, as nodes: worked out once, as a room's shape doesn't change once laid. */
    int[] entries(int room) {
        if (entryCache == null || entryCache.length < rooms.size()) entryCache = entryCache == null ? new int[rooms.size()][] : Arrays.copyOf(entryCache, rooms.size());
        int[] e = entryCache[room];
        if (e != null) return e;
        Room r = rooms.get(room);
        int count = 0;
        int[] all = new int[r.w * r.d * r.height];
        for (int k = r.top(); k <= r.bottom; k++)
            for (int j = r.j; j < r.j + r.d; j++)
                for (int i = r.i; i < r.i + r.w; i++)
                    if (r.entered(k, i, j)) all[count++] = k * nn + at(i, j);
        return entryCache[room] = Arrays.copyOf(all, count);
    }

    boolean traceJudge;

    /** Where distances last reached each node from. */
    int[] parent;

    private boolean isRamp(int v, int to) {
        return v / nn != to / nn && !(holeAt[v / nn][v % nn] && to == v + nn);
    }

    /** Whether a well's room has another of the well above it. */
    boolean wellAbove(int room) {
        Room q = rooms.get(room);
        if (q.what != WELL || q.top() == 0) return false;
        int above = roomAt[q.top() - 1][at(q.i, q.j)];
        return above >= 0 && wellBelow(above) == room;
    }

    /**
     * How far a well's hole through a room's floor reaches from its middle: 9, 7, 5 or 3 squares across, each smaller than the
     * one above, or the room under two holes the same size is got to by nothing, not even a fall. The well's rooms are 11
     * squares across, so the top of a well 4 deep has a rim of 1.
     */
    int wellHalf(int room) {
        int below = 0;
        for (int b = wellBelow(room); b >= 0; b = wellBelow(b)) below++;
        return Math.max(3, Math.min(9, 1 + 2 * below)) / 2;
    }

    /** The well's room under a well's room, or -1. */
    int wellBelow(int room) {
        Room q = rooms.get(room);
        if (q.what != WELL || q.bottom + 1 >= layers) return -1;
        int below = roomAt[q.bottom + 1][at(q.i, q.j)];
        return below >= 0 && below != room && rooms.get(below).what == WELL ? below : -1;
    }

    /** A ramp's run and the step onto it: a climb of a layer, in cells walked. */
    static final int CLIMB = RUN + 1;

    private int reach(int from, int to, int d, int[] far) {
        if (far[to] >= 0 && far[to] <= d) return 0;
        far[to] = d;
        parent[to] = from;
        push(d, to);
        return 1;
    }

    /** Holes: on each layer one or two passage cells over a passage of the next, where the walk round is long. */
    private void layHoles(Random r) {
        for (int k = 0; k + 1 < layers; k++) {
            List<Integer> can = new ArrayList<Integer>();
            for (int c = 0; c < nn; c++) {
                if (cell[k][c] != PASS || cell[k + 1][c] != PASS || rampAt[k][c] >= 0 || rampAt[k + 1][c] >= 0) continue;
                // Only at a dead end, so nothing walks across it: a passage that ends in a drop.
                int ways = 0;
                for (int di = 0; di < 4; di++) if (joined(k, c, di)) ways++;
                if (ways != 1) continue;
                if (k == 0 && c == start) continue;
                can.add(c);
            }
            if (can.isEmpty()) continue;
            Collections.shuffle(can, r);
            int want = r.nextFloat() < 0.5f ? 1 : 2, made = 0;
            for (int t = 0; t < Math.min(5, can.size()) && made < want; t++) {
                int c = can.get(t);
                int[] far = distances(k * nn + c);
                if (far[(k + 1) * nn + c] < 3 * n) continue;
                // No two holes of a layer side by side.
                boolean near = false;
                for (int[] h : holes) near |= h[0] == k && Math.abs(h[1] % n - c % n) + Math.abs(h[1] / n - c / n) < 4;
                if (near) continue;
                // Never a drop that skips the way's climbs.
                holeAt[k][c] = true;
                if (!keepsRoute()) {
                    holeAt[k][c] = false;
                    shortcuts++;
                    continue;
                }
                holes.add(new int[] {k, c});
                made++;
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ judging

    /**
     * The way from the start to the orb's floor: how long, how often it climbs and drops a layer, the layers it goes
     * through. A plan is good when it climbs a few times (a fifth of the layers, at least one), and its length is near
     * three times the cells across for each layer (a walk round each layer, more or less).
     */
    private Route judge() {
        Route out = new Route();
        Room orb = rooms.get(orbRoom);
        int from = start, goal = -1;
        int[] far = distances(from);
        for (int j = orb.j; j < orb.j + orb.d; j++)
            for (int i = orb.i; i < orb.i + orb.w; i++) {
                int v = orb.bottom * nn + at(i, j);
                if (orb.entered(orb.bottom, i, j) && far[v] >= 0 && (goal < 0 || far[v] < far[goal])) goal = v;
            }
        if (goal < 0) return out;
        out.reached = true;
        out.length = far[goal];
        // Back from the orb along falling steps: the layers passed through, and each climb or drop.
        StringBuilder path = new StringBuilder();
        int v = goal, last = goal / nn;
        List<Integer> seen = new ArrayList<Integer>();
        seen.add(last);
        while (v != from) {
            int best = parent[v];
            if (best < 0) break;
            int k = best / nn;
            if (k != last && traceJudge) System.out.println("  layer " + last + " (" + v % nn % n + "," + v % nn / n + " room " + roomAt[last][v % nn] + " ramp " + rampAt[last][v % nn] + ") back to " + k + " (" + best % nn % n + "," + best % nn / n + " room " + roomAt[k][best % nn] + " ramp " + rampAt[k][best % nn] + ")");
            if (k != last) {
                // Walked backwards: a step from a deeper layer back to a shallower is a drop going forwards.
                if (k < last) out.downs++;
                else out.ups++;
                seen.add(k);
                last = k;
            }
            out.deepest = Math.max(out.deepest, k);
            v = best;
        }
        Collections.reverse(seen);
        for (int k : seen) path.append(path.length() > 0 ? " " : "").append(k);
        out.layers = path.toString();
        int wantUps = Math.max(1, layers / 5);
        double target = 3.0 * n * layers / 2.0;
        out.score = Math.min(out.ups, wantUps + 2) * 10.0 - Math.abs(out.length - target) / target * 20.0 - (out.ups < wantUps ? 40.0 : 0.0);
        return out;
    }

    // ------------------------------------------------------------------------------------------------ for the tests

    /**
     * A layer in letters, square by square: # rock, . passage, o a room's floor, space a room's open air (its floor below),
     * g a gallery or bridge, v a ramp going down from this layer, ^ one coming up onto it (its lower steps), * a hole or a
     * well's hole, @ the start, ! the way out, $ the orb.
     */
    String map(int k) {
        char[] g = new char[part * part];
        Arrays.fill(g, '#');
        for (int c = 0; c < nn; c++) {
            int i = c % n, j = c / n;
            char ch = look(k, c);
            if (ch == '#') continue;
            fill(g, square(i), square(j), 2, 2, ch);
            // The wall square east and south of it: open where joined, or inside one room or one ramp.
            for (int di : new int[] {0, 2}) {
                if (!inside(i + DIRS[di][0], j + DIRS[di][1])) continue;
                int to = at(i + DIRS[di][0], j + DIRS[di][1]);
                char wall = opening(k, c, to, di);
                if (wall == '#') continue;
                if (di == 0) fill(g, square(i) + 2, square(j), 1, 2, wall);
                else fill(g, square(i), square(j) + 2, 2, 1, wall);
            }
            // The square at a room's inner corner: the room's own.
            int ra = roomAt[k][c];
            if (ra >= 0 && inside(i + 1, j + 1) && roomAt[k][at(i + 1, j)] == ra && roomAt[k][at(i, j + 1)] == ra && roomAt[k][at(i + 1, j + 1)] == ra)
                fill(g, square(i) + 2, square(j) + 2, 1, 1, look(k, c) == 'g' ? ' ' : look(k, at(i + 1, j + 1)));
        }
        for (int[] h : holes) if (h[0] == k) g[(square(h[1] / n) * part) + square(h[1] % n)] = '*';
        for (Room q : rooms) {
            if (q.what == WELL && k == q.bottom && k + 1 < layers && roomAt[k + 1][at(q.i, q.j)] >= 0 && rooms.get(roomAt[k + 1][at(q.i, q.j)]).what == WELL)
                fill(g, square(q.i + 1), square(q.j + 1), 5, 5, '*');
        }
        if (k == 0) {
            g[square(start / n) * part + square(start % n)] = '@';
            g[(square(rooms.get(startRoom).j + 1)) * part + square(0) - 1] = '!';
        }
        Room orb = rooms.get(orbRoom);
        if (k == orb.bottom) g[square(orb.j + orb.d / 2) * part + square(orb.i + orb.w / 2)] = '$';
        StringBuilder out = new StringBuilder(part * (part + 1));
        for (int y = 0; y < part; y++) out.append(g, y * part, part).append('\n');
        return out.toString();
    }

    private char look(int k, int c) {
        byte b = cell[k][c];
        if (b == PASS) return '.';
        if (b == RAMP) {
            Ramp p = ramps.get(rampAt[k][c]);
            return p.k == k ? 'v' : '^';
        }
        if (b == ROOM) {
            Room q = rooms.get(roomAt[k][c]);
            if (k == q.bottom) return 'o';
            if (q.ledge(k, c % n, c / n)) return 'g';
            return ' ';
        }
        return '#';
    }

    private char opening(int k, int a, int b, int di) {
        if (joined(k, a, di)) {
            char x = look(k, a), y = look(k, b);
            return x == '.' ? y == '.' ? '.' : '+' : '+';
        }
        int ra = roomAt[k][a];
        if (ra >= 0 && ra == roomAt[k][b]) {
            char x = look(k, a), y = look(k, b);
            return x == 'g' && y == 'g' ? 'g' : x == ' ' || y == ' ' ? ' ' : x;
        }
        int pa = rampAt[k][a], pb = rampAt[k][b];
        if (pa >= 0 && pa == pb && ramps.get(pa).run.length > 0) {
            Ramp p = ramps.get(pa);
            if (cell[k][a] == RAMP && cell[k][b] == RAMP) return look(k, a);
            // Between the head and the run on the upper layer, the run and the foot on the lower.
            if (p.k == k && (a == p.head || b == p.head) && p.open) return 'v';
            if (p.k + 1 == k && (a == p.foot || b == p.foot) && p.open) return '^';
        }
        return '#';
    }

    private void fill(char[] g, int x, int y, int w, int h, char ch) {
        for (int yy = y; yy < y + h && yy < part; yy++) for (int xx = x; xx < x + w && xx < part; xx++) g[yy * part + xx] = ch;
    }

    /** Places meant to be reached that the walk from the start doesn't reach: passage cells, and rooms (counted once). */
    int[] unreached() {
        int[] far = distances(start);
        int cells = 0, roomsLeft = 0;
        for (int v = 0; v < layers * nn; v++) if (cell[v / nn][v % nn] == PASS && far[v] < 0) cells++;
        for (int q = 0; q < rooms.size(); q++) {
            Room r = rooms.get(q);
            if (r.what == GONE) continue;
            boolean any = false;
            for (int k = r.top(); k <= r.bottom && !any; k++)
                for (int j = r.j; j < r.j + r.d && !any; j++)
                    for (int i = r.i; i < r.i + r.w && !any; i++) any = far[k * nn + at(i, j)] >= 0 && r.entered(k, i, j);
            if (!any) roomsLeft++;
        }
        return new int[] {cells, roomsLeft};
    }

    /** Figures for the tests. */
    /**
     * Where things are, in local squares (a cell's middle is square(c) + 1), for a test to stand at: the start, the orb,
     * every open ramp (its upper layer, head and foot, and which way it runs), every well (its rooms' layers, top first,
     * and its middle), every gallery (its layer, the room's floor's layer, the room's corners, its walls) and every hole.
     */
    String places() {
        StringBuilder b = new StringBuilder("{");
        b.append("\"start\":[").append(square(start % n) + 1).append(',').append(square(start / n) + 1).append(']');
        Room orb = rooms.get(orbRoom);
        b.append(",\"orb\":[").append(orb.bottom).append(',').append(square(orb.i + orb.w / 2)).append(',').append(square(orb.j + orb.d / 2)).append(']');
        b.append(",\"ramps\":[");
        boolean first = true;
        for (Ramp p : ramps) {
            if (!p.open) continue;
            b.append(first ? "" : ",").append('[').append(p.k).append(',').append(square(p.head % n) + 1).append(',').append(square(p.head / n) + 1)
                    .append(',').append(square(p.foot % n) + 1).append(',').append(square(p.foot / n) + 1).append(',').append(DIRS[p.dir][0]).append(',').append(DIRS[p.dir][1]).append(']');
            first = false;
        }
        b.append("],\"wells\":[");
        first = true;
        for (int r = 0; r < rooms.size(); r++) {
            Room q = rooms.get(r);
            if (q.what != WELL || wellBelow(r) < 0) continue;
            boolean topmost = true;
            for (int a = 0; a < rooms.size(); a++) if (wellBelow(a) == r) topmost = false;
            if (!topmost) continue;
            StringBuilder ks = new StringBuilder().append(q.bottom);
            for (int x = wellBelow(r); x >= 0; x = wellBelow(x)) ks.append(',').append(rooms.get(x).bottom);
            b.append(first ? "" : ",").append("{\"layers\":[").append(ks).append("],\"middle\":[")
                    .append((square(q.i) + square(q.i + q.w - 1) + 1) / 2).append(',').append((square(q.j) + square(q.j + q.d - 1) + 1) / 2).append("]}");
            first = false;
        }
        b.append("],\"galleries\":[");
        first = true;
        for (Room q : rooms) {
            if (q.what == GONE || q.gallery < 0) continue;
            b.append(first ? "" : ",").append("{\"layer\":").append(q.gallery).append(",\"floor\":").append(q.bottom).append(",\"box\":[")
                    .append(square(q.i)).append(',').append(square(q.j)).append(',').append(square(q.i + q.w - 1) + 1).append(',').append(square(q.j + q.d - 1) + 1)
                    .append("],\"sides\":").append(q.sides).append(",\"bridge\":").append(q.bridge).append('}');
            first = false;
        }
        b.append("],\"holes\":[");
        first = true;
        for (int[] h : holes) {
            b.append(first ? "" : ",").append('[').append(h[0]).append(',').append(square(h[1] % n) + 1).append(',').append(square(h[1] / n) + 1).append(']');
            first = false;
        }
        return b.append("]}").toString();
    }

    String describe() {
        StringBuilder out = new StringBuilder();
        int[] left = unreached();
        out.append(String.format(Locale.ROOT, "{\"seed\":%d,\"layers\":%d,\"size\":%d,\"cells\":%d,\"attempt\":%d,\"route\":{\"length\":%d,\"ups\":%d,\"downs\":%d,\"score\":%.1f,\"layers\":\"%s\"}",
                seed, layers, size, n, attempt, route.length, route.ups, route.downs, route.score, route.layers));
        int[] kinds = new int[8];
        for (Room q : rooms) kinds[q.what]++;
        int galleries = 0, bridges = 0, sinkholes = 0, vaults = 0;
        for (Room q : rooms) {
            if (q.what == GONE) continue;
            if (q.what == CAVERN && q.cavern == SINKHOLE) sinkholes++;
            if (q.what == CAVERN && q.cavern == VAULT) vaults++;
            if (q.gallery >= 0) galleries++;
            if (q.bridge >= 0) bridges++;
        }
        int open = 0;
        for (Ramp p : ramps) if (p.open) open++;
        out.append(String.format(Locale.ROOT, ",\"rooms\":{\"plain\":%d,\"low\":%d,\"wells\":%d,\"pieces\":%d,\"caverns\":%d,\"sinkholes\":%d,\"vaults\":%d,\"galleries\":%d,\"bridges\":%d,\"gone\":%d},\"ramps\":%d,\"rampsDropped\":%d,\"holes\":%d,\"deadEnds\":%d,\"opened\":%d,\"filled\":%d,\"blocked\":%d,\"unreachedCells\":%d,\"unreachedRooms\":%d,\"shortcutsRefused\":%d,\"backOuts\":%d,\"cutOff\":%d,\"spine\":\"%s\",\"passages\":[",
                kinds[PLAIN], kinds[LOW], kinds[WELL], kinds[PIECE], kinds[CAVERN], sinkholes, vaults, galleries, bridges, roomsGone, open, rampsDropped, holes.size(), deadEnds, opened, filled, blocked, left[0], left[1], shortcuts, backOuts, cutOff, profile));
        for (int k = 0; k < layers; k++) {
            int pass = 0, room = 0;
            for (int c = 0; c < nn; c++) {
                if (cell[k][c] == PASS) pass++;
                else if (cell[k][c] == ROOM) room++;
            }
            out.append(k > 0 ? "," : "").append("[").append(pass).append(",").append(room).append("]");
        }
        return out.append("]}").toString();
    }

    /**
     * Outside the game, for sweeping many seeds: java -cp <classes>;<delver.jar.original> delverfloors.MazeLayers sweep
     * from to layers size [tangle chambers wells], or map seed layers size [tangle chambers wells].
     */
    public static void main(String[] a) {
        int layers = Integer.parseInt(a[a[0].equals("sweep") ? 3 : 2]), size = Integer.parseInt(a[a[0].equals("sweep") ? 4 : 3]);
        int base = a[0].equals("sweep") ? 5 : 4;
        int tangle = a.length > base ? Integer.parseInt(a[base]) : 1, chambers = a.length > base + 1 ? Integer.parseInt(a[base + 1]) : 1,
                wells = a.length > base + 2 ? Integer.parseInt(a[base + 2]) : 1;
        if (a[0].equals("map")) {
            MazeLayers m = plan(Long.parseLong(a[1]), layers, size, tangle, chambers, wells);
            System.out.println(m.describe());
            for (int k = 0; k < layers; k++) System.out.println("layer " + k + "\n" + m.map(k));
            return;
        }
        long from = Long.parseLong(a[1]), to = Long.parseLong(a[2]);
        int failed = 0;
        long began = System.nanoTime();
        for (long s = from; s <= to; s++) {
            try {
                System.out.println(plan(s, layers, size, tangle, chambers, wells).describe());
            } catch (RuntimeException e) {
                failed++;
                System.out.println("{\"seed\":" + s + ",\"error\":\"" + e.getMessage() + "\"}");
            }
        }
        System.out.println("why plans failed: " + why);
        System.out.println(String.format(Locale.ROOT, "{\"seeds\":%d,\"failed\":%d,\"msEach\":%.1f}", to - from + 1, failed, (System.nanoTime() - began) / 1e6 / (to - from + 1)));
    }
}
