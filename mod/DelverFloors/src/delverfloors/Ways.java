package delverfloors;

import com.interrupt.dungeoneer.game.Level;

import java.util.List;

/**
 * How a chaser gets about a level of floors, whatever its style (Escape): which squares of a floor are its way to the
 * next one, where to aim to get over the crossing, and which squares a chaser may not come at.
 */
abstract class Ways {
    final Layout layout;

    Ways(Layout layout) {
        this.layout = layout;
    }

    // ---- what Escape asks: the floors here are the level's floors (parts, Layout.floorAt), as the chase has them

    /**
     * A way a chaser takes towards the player: between storey upper and the one below it, gone up or down; which says
     * which of the ways between those two storeys it is (0 when there is one). Things worked out for a way
     * (Escape.toWay) are kept by its key.
     */
    static final class Way {
        final int upper, which;
        final boolean up;

        Way(int upper, int which, boolean up) {
            this.upper = upper;
            this.which = which;
            this.up = up;
        }

        String key() {
            return upper + (up ? "u" : "d") + which;
        }
    }

    /**
     * The next way for a chaser on floor k at local place (lx, ly) to take towards the player on floor own at local place
     * (olx, oly), or null if there is none (on the player's storey, or no way walked both up and down to the next one).
     * As it comes: the one way from the chaser's storey to the next one towards the player's, the floors between taken in
     * order.
     */
    Way next(int k, float lx, float ly, int own, float olx, float oly) {
        int ks = layout.storeyOf(k), os = layout.storeyOf(own);
        if (ks == os) return null;
        boolean up = ks > os;
        int upper = up ? ks - 1 : ks;
        return upper >= 0 && joined(upper) ? new Way(upper, 0, up) : null;
    }

    /** Whether a local square of floor k is on its part of a way (as it comes: onWay of k's storey). */
    boolean onWay(Way way, int k, int lx, int ly) {
        return onWay(layout.storeyOf(k), way.up, lx, ly);
    }

    /** From a local place at the end of floor k's part of a way: the local place to aim at, past the crossing. */
    void over(Way way, int k, float lx, float ly, float[] to) {
        over(layout.storeyOf(k), way.up, lx, ly, to);
    }

    /** How many ways apart floors k and own are, 0 on the same storey (as it comes: storeys apart). */
    int apart(int k, int own) {
        return Math.abs(layout.storeyOf(k) - layout.storeyOf(own));
    }

    /**
     * How many ways apart a chaser on floor k at local place (lx, ly) is from the player on floor own at (olx, oly): 0 when
     * the game's own chase can take it there (as it comes: apart(k, own)).
     */
    int apart(int k, float lx, float ly, int own, float olx, float oly) {
        return apart(k, own);
    }

    /** For a test: why there is no way on from a place (empty when there is one, or the level does not say). */
    String whyNot(int k, float lx, float ly, int own, float olx, float oly) {
        return "";
    }

    /** For a test: how far a chaser at a local place of floor k walks to the player, in the level's own steps (-1: not known). */
    int steps(int k, float lx, float ly, int own, float olx, float oly) {
        return -1;
    }

    /**
     * Whether a chaser on the player's floor but far off is led to them over the floor (the game moves no monster more
     * than 17 squares from the player). As it comes, no: chasers come in near the player, and one that came down a way
     * is at its foot, which is near.
     */
    boolean leadsOnFloor() {
        return false;
    }

    /** How many ways apart a chaser may be and still be led; one further off is out of the chase. */
    int lead() {
        return 2;
    }

    /** Whether floor k is above the player's floor own (a flying chaser there goes down to the player's height). */
    boolean above(int k, int own) {
        return layout.storeyOf(k) < layout.storeyOf(own);
    }

    /**
     * The floor a new chaser may be put on, the player on floor own, from a roll of the dice between 0 and 1. As it
     * comes: the ground (lowest part) of the player's storey half the time, of the one above about a third, of the one
     * two above the rest.
     */
    int chaserFloor(int own, float roll) {
        return layout.bottomOf(Math.max(0, layout.storeyOf(own) - (roll < 0.5f ? 0 : roll < 0.85f ? 1 : 2)));
    }

    /** Why no chaser may come at a local square of floor k that is ground (null: one may). */
    String refusalOn(int k, int lx, int ly) {
        return refusal(layout.storeyOf(k), lx, ly);
    }

    // ---- what each style says: the floors here are storeys (Layout.withStoreys, a floor and its upper part counted as
    // one); in a level with no storeys, its floors

    /** Whether there is a way walked both up and down between floor upper and the one below. */
    abstract boolean joined(int upper);

    /** Whether a local square of floor k is on its part of the way to the next floor up, or down. */
    abstract boolean onWay(int k, boolean up, int lx, int ly);

    /** From a local place at the end of floor k's part of the way: the local place to aim at, past the crossing. */
    abstract void over(int k, boolean up, float lx, float ly, float[] to);

    /** Why no chaser may come at a local square that is ground (null: one may). */
    abstract String refusal(int k, int lx, int ly);

    /** For the map: the local place of the top (on floor upper) or the foot (on the floor below) of the way between them. */
    boolean end(int upper, boolean top, float[] to) {
        return false;
    }

    /**
     * For the map, in a level of thin layers: the places to mark on layer k, each {kind (FloorsMap.DOWN, UP or HOLE), local
     * x, local y, the layer it leads to (-1 where that isn't said)}, whether seen or not. As it comes, none (the ways' ends and the links are marked by FloorsMap).
     */
    List<float[]> layerMarks(int k) {
        return java.util.Collections.emptyList();
    }

    /** For the map: the local squares of layer k a body falls through, x, y, x, y... (as it comes, none). */
    int[] dropSquares(int k) {
        return new int[0];
    }

    /** Getting about from where the goal says (Goal.fromX). */
    PitTests.Reach reach(Level level) {
        Goal g = Goal.now();
        return PitTests.reach(layout, g.fromFloor, g.fromX, g.fromY, level);
    }

    /**
     * The squares of a floor (local, x + y * its width) that can be seen from another, or null where that isn't known and
     * everything near an opening is drawn. The castle knows.
     */
    boolean[] seen(int from, int k) {
        return null;
    }

    /** The same for the level being played. */
    static boolean[] seenNow(Layout layout, int from, int k) {
        if (!Settings.CASTLE.equals(layout.kind) || layout != Layout.now) return null;
        boolean[] now = CastleSight.squares(layout, k);   // from where the eye is this frame, when it is known
        if (now != null) return now;
        Ways w = now();
        return w == null ? null : w.seen(from, k);
    }

    /** The castle's plan, if it is one. */
    CastlePlan castle() {
        return null;
    }

    private static Ways known;
    private static Layout triedFor;

    /** The ways of the level being played, or null if it has no goal (the tower) or can't be described. */
    static Ways now() {
        Layout l = Layout.now;
        if (l == null) return null;
        if (triedFor == l) return known;
        triedFor = l;
        known = null;
        if (Goal.now() == null) return null;
        if (Settings.PIT.equals(l.kind)) {
            Pit pit = PitTests.pit();
            if (pit != null) known = new OfPit(l, pit);
        } else if (Settings.MAZE.equals(l.kind)) {
            known = l.settings.maze >= 6 ? new OfLayers(l, MazeLayers.plan(l.settings)) : new OfMaze(l, Maze.plan(l.settings));
        } else if (Settings.CASTLE.equals(l.kind)) known = new OfCastle(l, CastlePlan.plan(l.settings));
        else if (Settings.DUNGEON.equals(l.kind)) known = new OfDungeon(l);
        return known;
    }

    /** The pit: the paths round the shaft's wall. */
    private static final class OfPit extends Ways {
        private final Pit pit;

        OfPit(Layout layout, Pit pit) {
            super(layout);
            this.pit = pit;
        }

        boolean joined(int upper) {
            return upper >= 0 && upper + 1 < pit.floors;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            if (!Pit.inMiddle(lx, ly)) return false;
            int i = Pit.at(lx, ly);
            return pit.floor[k].kind[i] == Pit.GROUND && pit.floor[k].what[i] == (up ? Pit.PATH_ABOVE : Pit.PATH_OWN);
        }

        void over(int k, boolean up, float px, float py, float[] to) {
            double a = pit.floor[up ? k - 1 : k].pathStart;
            float rm = Pit.RAMP_IN + Pit.RAMP_W * 0.5f;
            double u = Math.atan2(py - Pit.MID, px - Pit.MID) - a;
            u = ((u + 0.5) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI) - 0.5;   // along the way, from its head
            double t = up ? u - 1.2 / rm : u + 1.2 / rm;
            to[0] = Pit.MID + (float) Math.cos(a + t) * rm;
            to[1] = Pit.MID + (float) Math.sin(a + t) * rm;
        }

        boolean end(int upper, boolean top, float[] to) {
            if (!joined(upper)) return false;
            double a = pit.floor[upper].pathStart + (top ? 0f : Pit.SPAN);
            float rm = Pit.RAMP_IN + Pit.RAMP_W * 0.5f;
            to[0] = Pit.MID + (float) Math.cos(a) * rm;
            to[1] = Pit.MID + (float) Math.sin(a) * rm;
            return true;
        }

        String refusal(int k, int lx, int ly) {
            if (!Pit.inMiddle(lx, ly)) return null;
            int i = Pit.at(lx, ly);
            byte kind = pit.floor[k].kind[i], what = pit.floor[k].what[i];
            if (kind != Pit.GROUND) return "over the shaft";
            if (what == Pit.PATH_ABOVE || what == Pit.PATH_OWN || what == Pit.LIP_SQUARE) return "on a path";
            if (what != Pit.RIM && what != Pit.TUNNEL && what != Pit.EXIT && what != Pit.OPENING) return "on a feature of the rim";
            return null;
        }
    }

    /** The maze: its flights of stairs. */
    private static final class OfMaze extends Ways {
        private final Maze maze;

        OfMaze(Layout layout, Maze maze) {
            super(layout);
            this.maze = maze;
        }

        boolean joined(int upper) {
            return upper >= 0 && upper + 1 < maze.floors;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            Maze.Stair s = maze.stairs[up ? k - 1 : k];
            int i = s.tread(lx, ly);
            if (i < 0) return false;
            // To the first tread past the crossing, where the body is moved to the next floor.
            float h = s.height(i), cross = layout.cross[layout.bottomOf(up ? k - 1 : k)];   // into the next storey
            return up ? h <= cross + Maze.STEP + 0.01f : h >= cross - Maze.STEP - 0.01f;
        }

        void over(int k, boolean up, float px, float py, float[] to) {
            Maze.Stair s = maze.stairs[up ? k - 1 : k];
            float on = up ? -1.2f : 1.2f;
            to[0] = s.dx != 0 ? px + s.dx * on : s.midX();
            to[1] = s.dy != 0 ? py + s.dy * on : s.midY();
        }

        boolean end(int upper, boolean top, float[] to) {
            if (!joined(upper)) return false;
            Maze.Stair s = maze.stairs[upper];
            int tread = top ? 0 : Maze.TREADS - 1;
            to[0] = s.alongX(tread);
            to[1] = s.alongY(tread);
            return true;
        }

        String refusal(int k, int lx, int ly) {
            if (k > 0 && maze.stairs[k - 1].tread(lx, ly) >= 0 || k + 1 < maze.floors && maze.stairs[k].tread(lx, ly) >= 0) return "on the stairs";
            return maze.hole(k, lx, ly) ? "over a well" : null;
        }
    }

    /** The castle: the stairs winding down its towers. */
    private static final class OfCastle extends Ways {
        private final CastlePlan plan;

        OfCastle(Layout layout, CastlePlan plan) {
            super(layout);
            this.plan = plan;
        }

        boolean[] seen(int from, int k) {
            return plan.seen(from, k);
        }

        CastlePlan castle() {
            return plan;
        }

        boolean joined(int upper) {
            return upper >= 0 && upper + 1 < plan.floors;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            CastlePlan.Stair s = plan.stairs[up ? k - 1 : k];
            if (!s.tread(lx, ly)) return false;
            // To the first tread past the crossing, where the body is moved to the next floor.
            float h = s.height(s.level(lx, ly)), cross = layout.cross[up ? k - 1 : k];
            return up ? h <= cross + CastlePlan.STEP + 0.01f : h >= cross - CastlePlan.STEP - 0.01f;
        }

        void over(int k, boolean up, float px, float py, float[] to) {
            CastlePlan.Stair s = plan.stairs[up ? k - 1 : k];
            s.place(s.along(px, py) + (up ? -1.2f : 1.2f), to);
        }

        boolean end(int upper, boolean top, float[] to) {
            if (!joined(upper)) return false;
            plan.stairs[upper].place(top ? 0.5f : CastlePlan.Stair.LONG - 0.5f, to);
            return true;
        }

        String refusal(int k, int lx, int ly) {
            CastlePlan.Stair s = plan.stairAt(k, lx, ly);
            if (s != null) return "on the stairs";
            return plan.hole(k, lx, ly) ? "over a hall" : null;
        }
    }

    /**
     * The maze in thin layers (Settings.maze 6): a layer a part, no storeys. The way on is worked out over the plan's
     * cells, from the player's: along passages, ramps (head to foot) and rooms (any place to come in by to any other,
     * a gallery's to the floor's by its stair), never down a well or a hole, which no chaser could come back up. The
     * first ramp or gallery's stair on that route from the chaser's cell is its way; a chaser whose route stays on its
     * layer is left to the game's own chase. A way's squares on a layer are those of its steps whose space reaches
     * that layer's band, as built (MazeLayersBuild).
     */
    private static final class OfLayers extends Ways {
        private final MazeLayers m;
        private final int n, nn;
        /** Walking steps over the plan from the player's cell (-1: not walked to), and the cell it was worked out from. */
        private int[] dist;
        private int distFrom = -1;
        /** Per way (Way.which): its squares, local, top to bottom along it (two across at each step), and their floors. */
        private final java.util.Map<Integer, float[][]> profiles = new java.util.HashMap<Integer, float[][]>();
        /** Per layer: squares on a ramp or a stair (1) or over a hole or a well (2). */
        private byte[][] marks;
        /** A gallery's stair is way STAIR + its room's number; a ramp, its own number. */
        private static final int STAIR = 100000;

        OfLayers(Layout layout, MazeLayers m) {
            super(layout);
            this.m = m;
            n = m.n;
            nn = m.nn;
        }

        Way next(int k, float lx, float ly, int own, float olx, float oly) {
            if (Float.isNaN(olx) || k < 0 || own < 0) return null;
            int from = nodeAt(own, olx, oly), v = nodeAt(k, lx, ly);
            if (from < 0 || v < 0) return null;
            if (from != distFrom) {
                dist = walk(from);
                distFrom = from;
            }
            if (dist[v] < 0) return null;
            // Back along the walk towards the player, to the first step that changes layer.
            for (int guard = 0; guard < dist.length && dist[v] > 0; guard++) {
                int u = closer(v);
                if (u < 0) return null;
                int a = v / nn, b = u / nn;
                if (a != b) {
                    int which;
                    MazeLayers.Ramp p = ramp(v, u);
                    if (p != null) which = m.ramps.indexOf(p);
                    else which = STAIR + m.roomAt[a][v % nn];
                    return new Way(Math.min(a, b), which, b < a);
                }
                v = u;
            }
            return null;
        }

        /** A node next to v one step nearer the player, or -1. */
        private int closer(int v) {
            int k = v / nn, c = v % nn, want = dist[v] - 1;
            for (int di = 0; di < 4; di++) {
                if (!m.joined(k, c, di)) continue;
                int u = k * nn + c + MazeLayers.DIRS[di][0] + MazeLayers.DIRS[di][1] * n;
                if (dist[u] == want) return u;
            }
            int p = m.rampAt[k][c];
            if (p >= 0 && m.cell[k][c] == MazeLayers.PASS) {
                MazeLayers.Ramp q = m.ramps.get(p);
                int u = !q.open ? -1 : q.k == k && q.head == c ? (k + 1) * nn + q.foot : q.k + 1 == k && q.foot == c ? q.k * nn + q.head : -1;
                if (u >= 0 && dist[u] == want) return u;
            }
            int room = m.roomAt[k][c];
            if (room >= 0) for (int u : m.entries(room)) if (dist[u] == want) return u;
            return -1;
        }

        /** The ramp between two neighbouring nodes on two layers, or null (then they are in one room). */
        private MazeLayers.Ramp ramp(int v, int u) {
            int hi = Math.min(v, u) == v ? v : u, lo = hi == v ? u : v;
            int p = m.rampAt[hi / nn][hi % nn];
            if (p < 0) return null;
            MazeLayers.Ramp q = m.ramps.get(p);
            return q.open && q.head == hi % nn && q.foot == lo % nn && q.k == hi / nn ? q : null;
        }

        /** Walking steps over the plan from a node, both ways walked only (no falls). */
        private int[] walk(int from) {
            int[] d = new int[m.layers * nn];
            java.util.Arrays.fill(d, -1);
            boolean[] roomDone = new boolean[m.rooms.size()];
            int[] queue = new int[d.length];
            int head = 0, tail = 0;
            d[from] = 0;
            queue[tail++] = from;
            while (head < tail) {
                int v = queue[head++], k = v / nn, c = v % nn;
                for (int di = 0; di < 4; di++) {
                    if (!m.joined(k, c, di)) continue;
                    int u = k * nn + c + MazeLayers.DIRS[di][0] + MazeLayers.DIRS[di][1] * n;
                    if (d[u] < 0) {
                        d[u] = d[v] + 1;
                        queue[tail++] = u;
                    }
                }
                int p = m.rampAt[k][c];
                if (p >= 0 && m.cell[k][c] == MazeLayers.PASS) {
                    MazeLayers.Ramp q = m.ramps.get(p);
                    int u = !q.open ? -1 : q.k == k && q.head == c ? (k + 1) * nn + q.foot : q.k + 1 == k && q.foot == c ? q.k * nn + q.head : -1;
                    if (u >= 0 && d[u] < 0) {
                        d[u] = d[v] + 1;
                        queue[tail++] = u;
                    }
                }
                int room = m.roomAt[k][c];
                if (room >= 0 && !roomDone[room]) {
                    roomDone[room] = true;
                    // Every cell of it as far as the place it was come into by: a chaser stands anywhere inside.
                    MazeLayers.Room q = m.rooms.get(room);
                    java.util.Set<Integer> fresh = new java.util.HashSet<Integer>();
                    for (int kk = q.top(); kk <= q.bottom; kk++)
                        for (int jj = q.j; jj < q.j + q.d; jj++)
                            for (int ii = q.i; ii < q.i + q.w; ii++) {
                                int u = kk * nn + m.at(ii, jj);
                                if (m.roomAt[kk][u % nn] != room || d[u] >= 0) continue;
                                d[u] = d[v] + 1;
                                fresh.add(u);
                            }
                    for (int u : m.entries(room)) {
                        if (d[u] < 0) {   // (an entry outside the room's box, should there be one)
                            d[u] = d[v] + 1;
                            fresh.add(u);
                        }
                        if (fresh.remove(u)) queue[tail++] = u;
                    }
                }
            }
            return d;
        }

        /** The plan's node for a local place of layer k: its cell, a ramp's end for a ramp's steps, else a neighbour's; -1 if none. */
        private int nodeAt(int k, float lx, float ly) {
            int x = (int) Math.floor(lx) - MazeLayers.EDGE, y = (int) Math.floor(ly) - MazeLayers.EDGE;
            if (k < 0 || k >= m.layers || x < -1 || y < -1) return -1;
            int i = Math.max(0, x) / MazeLayers.CELL, j = Math.max(0, y) / MazeLayers.CELL;
            int v = node(k, i, j);
            if (v >= 0) return v;
            // A wall square between two cells: the cell past it; else any cell beside.
            if (x >= 0 && x % MazeLayers.CELL == 2 && (v = node(k, i + 1, j)) >= 0) return v;
            if (y >= 0 && y % MazeLayers.CELL == 2 && (v = node(k, i, j + 1)) >= 0) return v;
            for (int[] d : MazeLayers.DIRS) if ((v = node(k, i + d[0], j + d[1])) >= 0) return v;
            return -1;
        }

        private int node(int k, int i, int j) {
            if (!m.inside(i, j)) return -1;
            int c = m.at(i, j);
            byte kind = m.cell[k][c];
            if (kind == MazeLayers.PASS || kind == MazeLayers.ROOM && m.roomAt[k][c] >= 0) return k * nn + c;
            int p = m.rampAt[k][c];
            if (kind == MazeLayers.RAMP && p >= 0) {
                MazeLayers.Ramp q = m.ramps.get(p);
                if (q.open) return q.k == k ? k * nn + q.head : k * nn + q.foot;
            }
            return -1;
        }

        /**
         * A way's squares, top to bottom along it: a ramp's 10 (the wall square by its head at the upper walk, 8 steps,
         * the wall square by its foot at the lower), a gallery's stair from the ledge's edge to the room's floor; two
         * across each. As MazeLayersBuild lays them.
         */
        private float[][] profile(int which) {
            float[][] got = profiles.get(which);
            if (got != null) return got;
            int steps = MazeLayers.STEPS + 2;
            float[] xs = new float[steps * 2], ys = new float[steps * 2], floors = new float[steps * 2];
            if (which < STAIR) {
                MazeLayers.Ramp p = m.ramps.get(which);
                int[] d = MazeLayers.DIRS[p.dir];
                int hx = MazeLayers.square(p.head % n), hy = MazeLayers.square(p.head / n);
                for (int a = 0; a < steps; a++) {
                    float floor = a == 0 ? MazeLayers.walk(p.k) : a <= MazeLayers.STEPS ? MazeLayers.walk(p.k) - MazeLayers.STEP * a : MazeLayers.walk(p.k + 1);
                    for (int s = 0; s < 2; s++) {
                        xs[a * 2 + s] = d[0] != 0 ? (d[0] > 0 ? hx + 2 + a : hx - 1 - a) : hx + s;
                        ys[a * 2 + s] = d[1] != 0 ? (d[1] > 0 ? hy + 2 + a : hy - 1 - a) : hy + s;
                        floors[a * 2 + s] = floor;
                    }
                }
            } else {
                MazeLayers.Room q = m.rooms.get(which - STAIR);
                int x0 = MazeLayers.square(q.i), x1 = MazeLayers.square(q.i + q.w - 1) + 1, y0 = MazeLayers.square(q.j), y1 = MazeLayers.square(q.j + q.d - 1) + 1;
                boolean ns = (q.sides & (MazeLayers.N | MazeLayers.S)) != 0;
                int sx = MazeLayers.square(q.i + 1), sy = MazeLayers.square(q.j + 1);
                for (int a = 0; a < steps; a++) {
                    float floor = a == 0 ? MazeLayers.walk(q.gallery) : a < MazeLayers.STEPS ? MazeLayers.walk(q.gallery) - MazeLayers.STEP * a : MazeLayers.walk(q.bottom);
                    for (int s = 0; s < 2; s++) {
                        if (ns) {
                            xs[a * 2 + s] = sx + s;
                            ys[a * 2 + s] = (q.sides & MazeLayers.N) != 0 ? y0 + 1 + a : y1 - 1 - a;
                        } else {
                            xs[a * 2 + s] = (q.sides & MazeLayers.W) != 0 ? x0 + 1 + a : x1 - 1 - a;
                            ys[a * 2 + s] = sy + s;
                        }
                        floors[a * 2 + s] = floor;
                    }
                }
            }
            got = new float[][] {xs, ys, floors};
            profiles.put(which, got);
            return got;
        }

        /** Whether a step of a way, with a passage's height over it, reaches layer k's band. */
        private boolean reaches(int k, float floor) {
            return floor < layout.bandHigh(k) && floor + MazeLayers.PASSAGE > layout.bandLow(k);
        }

        boolean onWay(Way way, int k, int lx, int ly) {
            float[][] p = profile(way.which);
            for (int i = 0; i < p[0].length; i++) if ((int) p[0][i] == lx && (int) p[1][i] == ly && reaches(k, p[2][i])) return true;
            return false;
        }

        void over(Way way, int k, float lx, float ly, float[] to) {
            // Past the crossing: the second step from the bottom going down, the square by the top going up.
            float[][] p = profile(way.which);
            int a = way.up ? 0 : MazeLayers.STEPS;
            to[0] = (p[0][a * 2] + p[0][a * 2 + 1]) * 0.5f + 0.5f;
            to[1] = (p[1][a * 2] + p[1][a * 2 + 1]) * 0.5f + 0.5f;
        }

        int apart(int k, int own) {
            return Math.abs(k - own);
        }

        /** On the player's layer, still apart when the walk to them leaves it: a layer's passages need not join. */
        int apart(int k, float lx, float ly, int own, float olx, float oly) {
            if (k != own) return Math.abs(k - own);
            // On the layer with no way on: the game's own chase, but only where the walk to the player stays on it.
            if (next(k, lx, ly, own, olx, oly) != null) return 1;
            return whyNot(k, lx, ly, own, olx, oly).equals("the walk stays on the layer") ? 0 : 1;
        }

        String whyNot(int k, float lx, float ly, int own, float olx, float oly) {
            int from = nodeAt(own, olx, oly), v = nodeAt(k, lx, ly);
            if (from < 0) return "the player is on no cell of the plan";
            if (v < 0) return "on no cell of the plan";
            if (from != distFrom) {
                dist = walk(from);
                distFrom = from;
            }
            if (dist[v] < 0) return "cell " + v % nn % n + "," + v % nn / n + " of layer " + v / nn + " is not walked to from the player's " + from % nn % n + "," + from % nn / n;
            int c = v;
            for (int guard = 0; guard < dist.length && dist[c] > 0; guard++) {
                int u = closer(c);
                if (u < 0) return "no step nearer from cell " + c % nn % n + "," + c % nn / n + " of layer " + c / nn + " (" + dist[c] + " steps)";
                if (u / nn != c / nn) return "";
                c = u;
            }
            return "the walk stays on the layer";
        }

        /** The cells of the plan walked to the player (a cell is 3 squares). */
        int steps(int k, float lx, float ly, int own, float olx, float oly) {
            if (Float.isNaN(olx)) return -1;
            int from = nodeAt(own, olx, oly), v = nodeAt(k, lx, ly);
            if (from < 0 || v < 0) return -1;
            if (from != distFrom) {
                dist = walk(from);
                distFrom = from;
            }
            return dist[v];
        }

        /** Yes: a way on may come down onto the player's layer far from them. */
        boolean leadsOnFloor() {
            return true;
        }

        /** Six layers, as deep as three of the classic maze's floors: a way on may go down a few layers and up again. */
        int lead() {
            return 6;
        }

        boolean above(int k, int own) {
            return k < own;
        }

        int chaserFloor(int own, float roll) {
            return Math.max(0, own - (roll < 0.5f ? 0 : roll < 0.85f ? 1 : 2));
        }

        boolean joined(int upper) {
            return upper >= 0 && upper + 1 < m.layers;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            return false;   // asked by way (onWay(Way, ...)) only
        }

        void over(int k, boolean up, float lx, float ly, float[] to) {
            to[0] = lx;
            to[1] = ly;
        }

        String refusal(int k, int lx, int ly) {
            if (marks == null) marks = marks();
            int part = m.part;
            if (k < 0 || k >= m.layers || lx < 0 || ly < 0 || lx >= part || ly >= part) return null;
            byte b = marks[k][lx + ly * part];
            return b == 1 ? "on a ramp or a stair" : b == 2 ? "over a hole" : null;
        }

        List<float[]> layerMarks(int k) {
            List<float[]> out = new java.util.ArrayList<float[]>();
            if (k < 0 || k >= m.layers) return out;
            // A ramp's top on its upper layer, its foot on the lower; a gallery's stair the same, ledge and floor.
            for (int p = 0; p < m.ramps.size(); p++) {
                MazeLayers.Ramp q = m.ramps.get(p);
                if (!q.open || q.run.length == 0 || q.k != k && q.k + 1 != k) continue;
                end(p, q.k == k, k, out);
            }
            for (int r = 0; r < m.rooms.size(); r++) {
                MazeLayers.Room q = m.rooms.get(r);
                if (q.what == MazeLayers.GONE || q.gallery < 0 || q.gallery != k && q.bottom != k) continue;
                end(STAIR + r, q.gallery == k, k, out);
            }
            for (int[] h : m.holes) if (h[0] == k) out.add(new float[] {FloorsMap.HOLE, MazeLayers.square(h[1] % n) + 1f, MazeLayers.square(h[1] / n) + 1f, -1f});
            for (int r = 0; r < m.rooms.size(); r++) {
                MazeLayers.Room q = m.rooms.get(r);
                if (q.what == MazeLayers.GONE || q.bottom != k || m.wellBelow(r) < 0) continue;
                out.add(new float[] {FloorsMap.HOLE, (MazeLayers.square(q.i) + MazeLayers.square(q.i + q.w - 1) + 2) / 2f, (MazeLayers.square(q.j) + MazeLayers.square(q.j + q.d - 1) + 2) / 2f, -1f});
            }
            return out;
        }

        /** A way's top (on its upper layer, marked down) or its foot (on the lower, marked up), as layer k has it, between its two squares across. */
        private void end(int which, boolean top, int k, List<float[]> out) {
            float[][] p = profile(which);
            int a = top ? 0 : p[0].length / 2 - 1;
            out.add(new float[] {top ? FloorsMap.DOWN : FloorsMap.UP, (p[0][a * 2] + p[0][a * 2 + 1]) * 0.5f + 0.5f, (p[1][a * 2] + p[1][a * 2 + 1]) * 0.5f + 0.5f, top ? k + 1 : k - 1});
        }

        int[] dropSquares(int k) {
            if (marks == null) marks = marks();
            if (k < 0 || k >= m.layers) return new int[0];
            com.badlogic.gdx.utils.IntArray out = new com.badlogic.gdx.utils.IntArray();
            int part = m.part;
            for (int i = 0; i < part * part; i++) if (marks[k][i] == 2) out.addAll(i % part, i / part);
            return out.toArray();
        }

        private byte[][] marks() {
            int part = m.part;
            byte[][] out = new byte[m.layers][part * part];
            java.util.List<Integer> ways = new java.util.ArrayList<Integer>();
            for (int p = 0; p < m.ramps.size(); p++) if (m.ramps.get(p).open && m.ramps.get(p).run.length > 0) ways.add(p);
            for (int r = 0; r < m.rooms.size(); r++) if (m.rooms.get(r).what != MazeLayers.GONE && m.rooms.get(r).gallery >= 0) ways.add(STAIR + r);
            for (int w : ways) {
                float[][] p = profile(w);
                for (int i = 0; i < p[0].length; i++) {
                    int x = (int) p[0][i], y = (int) p[1][i];
                    if (x < 0 || y < 0 || x >= part || y >= part) continue;
                    for (int k = 0; k < m.layers; k++) if (reaches(k, p[2][i])) out[k][x + y * part] = 1;
                }
            }
            for (int[] h : m.holes) {
                int x = MazeLayers.square(h[1] % n), y = MazeLayers.square(h[1] / n);
                for (int b = 0; b < 2; b++) for (int a = 0; a < 2; a++) out[h[0]][x + a + (y + b) * part] = 2;
            }
            for (int r = 0; r < m.rooms.size(); r++) {
                if (m.rooms.get(r).what == MazeLayers.GONE || m.wellBelow(r) < 0) continue;
                MazeLayers.Room q = m.rooms.get(r);
                int half = m.wellHalf(r);
                int cx = (MazeLayers.square(q.i) + MazeLayers.square(q.i + q.w - 1) + 1) / 2, cy = (MazeLayers.square(q.j) + MazeLayers.square(q.j + q.d - 1) + 1) / 2;
                for (int y = cy - half - 1; y <= cy + half + 1; y++) for (int x = cx - half - 1; x <= cx + half + 1; x++) out[q.bottom][x + y * part] = 2;
            }
            return out;
        }
    }

    /** The dungeon: holes only, so no way up. Chasers come and follow on the bottom floor. */
    private static final class OfDungeon extends Ways {
        OfDungeon(Layout layout) {
            super(layout);
        }

        boolean joined(int upper) {
            return false;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            return false;
        }

        void over(int k, boolean up, float lx, float ly, float[] to) {
            to[0] = lx;
            to[1] = ly;
        }

        String refusal(int k, int lx, int ly) {
            return k < layout.floors - 1 && layout.mayCross(k, lx + 0.5f, ly + 0.5f) ? "over a hole" : null;
        }
    }
}
