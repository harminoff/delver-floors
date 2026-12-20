package delverfloors;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * One floor of the maze, square by square, made from its plan of cells (Maze): what each square is, how high its ground
 * and its roof stand, and what it is laid with. The cells alone give passages all two squares wide under one roof and
 * rooms that are plain boxes; here rooms get their shapes, and straight runs of passage become grand halls with bays, low
 * squeezes, humps and dips, ribbed vaults or rough caves. Niches are cut into deep rock, and slits through thin walls
 * show one passage from the next.
 *
 * Made from the settings' seed alone, with no level, so the plan can always be made again.
 */
final class MazeShape {
    /** What a square is. A slit is seen through, not walked through. */
    static final byte ROCK = 0, PASSAGE = 1, ROOM = 2, DOOR = 3, PIECE = 4, NICHE = 5, SLIT = 6;
    /** What a square is laid with. */
    static final byte PLAIN = 0, INLAY = 1, WATER = 2, CARPET = 3, RAIL_X = 4, RAIL_Y = 5, GRASS = 6;
    /** Rooms' shapes. */
    static final int RECT = 0, ROUND = 1, OCTAGON = 2, CROSS = 3, PILLARS = 4, CAVERN = 5, SUNKEN = 6, DAIS = 7, POOL = 8;
    /** The highest a roof may be over its floor's walking height (the floor above is cut off there). */
    static final float TOP = 3.2f;

    private final Maze m;
    private final Maze.Floor f;
    private final int part;
    final byte[] kind, look;
    final float[] lift, roof;
    /** Which of the floor's rooms a square is in, or -1. */
    final int[] room;
    /** Niches (x, y, the way to the rock behind) and the bays of grand halls (the same, and the bay's second square). */
    final List<int[]> niches = new ArrayList<int[]>(), bays = new ArrayList<int[]>();
    /** Where three passages or more meet: the first square of the cell. */
    final List<int[]> crossings = new ArrayList<int[]>();
    int halls, squeezes, humps, dips, ribbed, slits, closed;

    MazeShape(Maze m, Maze.Floor f) {
        this.m = m;
        this.f = f;
        part = m.part;
        int n = part * part;
        kind = new byte[n];
        look = new byte[n];
        lift = new float[n];
        roof = new float[n];
        room = new int[n];
        java.util.Arrays.fill(room, -1);
        for (int y = 0; y < part; y++) {
            for (int x = 0; x < part; x++) {
                int i = at(x, y);
                kind[i] = (byte) m.base(f, x, y);
                roof[i] = kind[i] == ROOM ? Maze.ROOM : kind[i] == DOOR ? Maze.DOORWAY : Maze.PASSAGE;
                int c = m.cellAt(x, y);
                if (kind[i] == ROOM && c >= 0) room[i] = f.room[c];
            }
        }
        // A cavern's place on another floor: rock that nothing is cut into (as the game's rooms' squares are kept).
        for (int[] q : f.given) {
            for (int y = q[1]; y < q[1] + Maze.PIECE_WIDE; y++) for (int x = q[0]; x < q[0] + Maze.PIECE_WIDE; x++) kind[at(x, y)] = PIECE;
        }
    }

    int at(int x, int y) {
        return x + y * part;
    }

    private boolean in(int x, int y) {
        return x >= 1 && y >= 1 && x < part - 1 && y < part - 1;
    }

    byte kindAt(int x, int y) {
        return x < 0 || y < 0 || x >= part || y >= part ? ROCK : kind[at(x, y)];
    }

    /** Open ground of the maze's own: a passage, a room, a way in or a niche. */
    static boolean open(int kind) {
        return kind != ROCK && kind != SLIT && kind != PIECE;
    }

    // ------------------------------------------------------------------------------------------------ shaping

    /** Shapes the floor; false if something that matters is cut off. */
    boolean make(Random r) {
        for (int i = 0; i < f.rooms.size(); i++) shapeRoom(i, r);
        waysIn();
        passages(r);
        if (f.cave()) roughen(r);
        meetings();
        nichesAndSlits(r);
        pieceDoors();
        crossovers();
        return close();
    }

    /**
     * The crossings' squares (Settings.maze 4), last, over whatever was made of them: the ramps a step a square, a weave
     * crossing's lower passage low under the deck and high either side of it (into the cells beside), the deck's ends and
     * the rock along the ramps outside a room solid. A room with a bridge or a gallery (Settings.maze 5) is made as high as
     * the floor allows; under the deck its ground is never raised and its roof is the deck's underside, and a gallery's
     * ramp down inside it is the room's own ground stepped up. The deck itself is in the floor's upper part only (Maze.make).
     */
    private void crossovers() {
        for (Maze.Crossover o : f.overs) {
            if (o.room >= 0) tall(o.room);
            for (int b = -3; b <= 4; b++) {
                for (int a = o.lo(); a <= o.hi(); a++) {
                    int x = o.x(a, b), y = o.y(a, b);
                    if (x < 0 || y < 0 || x >= part || y >= part) continue;
                    int i = at(x, y);
                    boolean in = o.inRoom(a);
                    if (o.ramp(a, b) && in) {
                        kind[i] = ROOM;
                        room[i] = o.room;
                        look[i] = PLAIN;
                        lift[i] = Maze.STEP * o.step(a);
                    } else if (o.ramp(a, b)) {
                        set(i, PASSAGE, Maze.STEP * o.step(a));
                        roof[i] = Math.min(lift[i] + Maze.PASSAGE, TOP - 0.05f);
                    } else if (o.lower(a, b)) {
                        set(i, PASSAGE, 0f);
                        roof[i] = b == 0 || b == 1 ? Maze.UNDER : TOP - 0.05f;
                    } else if (o.deck(a, b) && in) {
                        if (kind[i] == ROCK) continue;
                        lift[i] = Math.min(lift[i], 0f);
                        roof[i] = Maze.UNDER;
                    } else if (!in && (o.upper(a, b) || b == -1 || b == 2)) {
                        kind[i] = ROCK;
                        room[i] = -1;
                    } else if (o.gap(a, b) && kind[i] == PASSAGE) roof[i] = Math.max(roof[i], TOP - 0.05f);
                }
            }
        }
    }

    /** A room's open ground (inside its walls) under a roof as high as the floor allows. */
    private void tall(int index) {
        int[] q = f.rooms.get(index);
        int x0 = Maze.square(q[0]), y0 = Maze.square(q[1]), w = q[2] * Maze.PITCH - 1, d = q[3] * Maze.PITCH - 1;
        for (int y = y0; y < y0 + d; y++) {
            for (int x = x0; x < x0 + w; x++) {
                int i = at(x, y);
                if (kind[i] == ROOM && room[i] == index) roof[i] = TOP - 0.05f;
            }
        }
    }

    private void set(int i, byte k, float raised) {
        kind[i] = k;
        look[i] = PLAIN;
        lift[i] = raised;
        room[i] = -1;
    }

    private void shapeRoom(int index, Random r) {
        int[] q = f.rooms.get(index);
        int x0 = Maze.square(q[0]), y0 = Maze.square(q[1]), w = q[2] * Maze.PITCH - 1, d = q[3] * Maze.PITCH - 1, shape = q[5];
        if (q[4] == Maze.PIECE) {
            for (int y = y0; y < y0 + d; y++) {
                for (int x = x0; x < x0 + w; x++) {
                    kind[at(x, y)] = PIECE;
                    room[at(x, y)] = index;
                }
            }
            return;
        }
        if (f.far[m.at(q[0], q[1])] < 0) return;
        float high = Math.min(TOP - 0.05f, 1.9f + 0.1f * Math.min(w, d));
        int cut = Math.max(1, Math.min(w, d) / 4);
        for (int y = y0; y < y0 + d; y++) {
            for (int x = x0; x < x0 + w; x++) {
                int a = x - x0, b = y - y0, ca = Math.min(a, w - 1 - a), cb = Math.min(b, d - 1 - b), e = Math.min(ca, cb), i = at(x, y);
                double u = (a + 0.5) / w * 2 - 1, v = (b + 0.5) / d * 2 - 1;
                boolean rock = false;
                if (shape == ROUND) rock = u * u + v * v > 1.06;
                else if (shape == OCTAGON || shape == SUNKEN) rock = ca + cb < cut;
                else if (shape == CROSS) rock = ca < w / 4 + 1 && cb < d / 4 + 1;
                else if (shape == PILLARS || shape == POOL && q[2] >= 4 && q[3] >= 4) rock = a % 3 == 2 && b % 3 == 2 && e >= (shape == POOL ? 3 : 2);
                else if (shape == CAVERN) rock = ca + cb < 1 + r.nextInt(3) || e == 0 && r.nextFloat() < 0.35f || e >= 2 && r.nextFloat() < 0.04f;
                if (rock) {
                    kind[i] = ROCK;
                    continue;
                }
                // A vault: higher by steps away from the walls.
                roof[i] = Math.max(1.6f, high - 0.35f * Math.max(0, 2 - e));
                if (shape == CAVERN) roof[i] = Math.min(TOP - 0.05f, roof[i] - 0.3f + 0.5f * r.nextFloat());
                if (shape == SUNKEN) lift[i] = -0.25f * Math.min(2, Math.max(0, e - 1));
                if (shape == DAIS) lift[i] = 0.25f * Math.min(2, Math.max(0, e - (Math.min(w, d) >= 11 ? 2 : 1)));
                if (shape == POOL && e >= 2) {
                    look[i] = WATER;
                    lift[i] = -0.1f;
                }
                if ((shape == DAIS || shape == SUNKEN) && lift[i] != 0f) look[i] = INLAY;
            }
        }
    }

    /** Some ways into rooms two squares wide under a higher arch, and every way in joined to the room's open ground. */
    private void waysIn() {
        for (int c = 0; c < m.n * m.n; c++) {
            if (f.far[c] < 0) continue;
            int x = Maze.square(c % m.n), y = Maze.square(c / m.n);
            if (f.east[c] && f.eastDoor[c]) wayIn(x + 2, y, 1, 0, (f.wide[c] & 1) != 0);
            if (f.south[c] && f.southDoor[c]) wayIn(x, y + 2, 0, 1, (f.wide[c] & 2) != 0);
        }
    }

    private void wayIn(int x, int y, int dx, int dy, boolean wide) {
        if (kind[at(x, y)] != DOOR) return;
        for (int t = 0; t < (wide ? 2 : 1); t++) {
            int px = x + t * dy, py = y + t * dx;
            kind[at(px, py)] = DOOR;
            roof[at(px, py)] = wide ? 1.6f : Maze.DOORWAY;
            for (int s = -1; s <= 1; s += 2) {
                for (int step = 1; step < 12; step++) {
                    int bx = px + s * step * dx, by = py + s * step * dy, i = at(bx, by);
                    int c = m.cellAt(bx, by);
                    if (kind[i] != ROCK || c < 0 || f.room[c] < 0) break;   // open ground, or the room's far side
                    kind[i] = ROOM;
                    roof[i] = 1.6f;
                    room[i] = f.room[c];
                }
            }
        }
    }

    /** A straight run of passage cells. */
    private final class Run {
        final int i, j, dx, dy;
        int length = 1;

        Run(int i, int j, int dx, int dy) {
            this.i = i;
            this.j = j;
            this.dx = dx;
            this.dy = dy;
        }

        int cell(int step) {
            return m.at(i + dx * step, j + dy * step);
        }

        /** The square so far along it and across it (0 and 1 are the passage, -1 and 2 its walls). */
        int x(int along, int across) {
            return Maze.square(i) + dx * along + dy * across;
        }

        int y(int along, int across) {
            return Maze.square(j) + dy * along + dx * across;
        }

        int at(int along, int across) {
            return MazeShape.this.at(x(along, across), y(along, across));
        }

        /** Its squares between its two end cells: the first, the last. */
        int from() {
            return Maze.PITCH;
        }

        int to() {
            return (length - 1) * Maze.PITCH - 2;
        }

        /** Whether every cell between its ends only goes on along it, with nothing that needs it as it is. */
        boolean plain() {
            for (int s = 1; s + 1 < length; s++) if (m.ways(f, cell(s)) != 2 || m.kept(f, cell(s))) return false;
            for (int s = from(); s <= to(); s++) {
                for (int t = 0; t < 2; t++) if (kind[at(s, t)] != PASSAGE || lift[at(s, t)] != 0f || look[at(s, t)] != PLAIN) return false;
            }
            return true;
        }
    }

    private boolean passage(int c) {
        return f.cell[c] == 1 && f.far[c] >= 0;
    }

    private List<Run> runs() {
        List<Run> all = new ArrayList<Run>();
        for (int c = 0; c < m.n * m.n; c++) {
            if (!passage(c)) continue;
            for (int way = 0; way < 2; way++) {
                int dx = 1 - way, dy = way, next = dx + dy * m.n;
                int[] on = {dx, dy}, back = {-dx, -dy};
                if (m.joined(f, c, back) && passage(c - next)) continue;
                Run q = new Run(c % m.n, c / m.n, dx, dy);
                while (m.joined(f, q.cell(q.length - 1), on) && passage(q.cell(q.length - 1) + next)) q.length++;
                if (q.length >= 3) all.add(q);
            }
        }
        return all;
    }

    private void passages(Random r) {
        List<Run> all = runs();
        java.util.Collections.shuffle(all, r);
        // The longest choose first, so that the grand halls are among them.
        java.util.Collections.sort(all, (a, b) -> b.length - a.length);
        int grand = 1 + m.n / 12;
        for (Run q : all) {
            float pick = r.nextFloat();
            int lane = r.nextInt(2);
            boolean plain = q.plain();
            if (q.length >= 4 && grand > 0 && pick < 0.8f) {
                hall(q);
                grand--;
            } else if (plain && q.length <= 5 && pick < 0.35f) squeeze(q, lane);
            else if (plain && q.length >= 4 && pick < 0.6f) hump(q, r.nextBoolean());
            else if (pick < 0.8f) ribs(q);
        }
    }

    /** A high hall, its walls cut into bays wherever the rock behind is deep enough. */
    private void hall(Run q) {
        halls++;
        int last = q.length * Maze.PITCH - 2;
        for (int s = 0; s <= last; s++) {
            for (int t = 0; t < 2; t++) {
                int i = q.at(s, t);
                if (kind[i] != PASSAGE || lift[i] != 0f) continue;
                roof[i] = s % 3 == 2 ? 1.9f : 2.5f;
                look[i] = INLAY;
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            int t = side < 0 ? -1 : 2, dx = q.dy * side, dy = q.dx * side;
            for (int s = 0; s + 1 <= last; s += 3) {
                if (!deep(q.x(s, t), q.y(s, t), dx, dy) || !deep(q.x(s + 1, t), q.y(s + 1, t), dx, dy)) continue;
                for (int u = 0; u < 2; u++) {
                    kind[q.at(s + u, t)] = PASSAGE;
                    roof[q.at(s + u, t)] = 1.8f;
                }
                bays.add(new int[] {q.x(s, t), q.y(s, t), dx, dy, q.x(s + 1, t), q.y(s + 1, t)});
            }
        }
    }

    /** Narrowed to one square under a low roof between its end cells. */
    private void squeeze(Run q, int lane) {
        squeezes++;
        for (int s = q.from(); s <= q.to(); s++) {
            kind[q.at(s, 1 - lane)] = ROCK;
            roof[q.at(s, lane)] = 1.1f;
        }
    }

    /** Up over a hump, or down into a dip: a wet one in the caves and sewers. */
    private void hump(Run q, boolean down) {
        boolean wet = down && (f.cave() || f.sewer());
        if (down) dips++;
        else humps++;
        for (int s = q.from(); s <= q.to(); s++) {
            for (int t = 0; t < 2; t++) {
                int i = q.at(s, t);
                if (wet) {
                    look[i] = WATER;
                    lift[i] = -0.1f;
                    continue;
                }
                lift[i] = (down ? -0.25f : 0.25f) * Math.min(Math.min(s - q.from() + 1, q.to() - s + 1), down ? 2 : 3);
                roof[i] = Math.max(roof[i], 1.5f + lift[i]);
            }
        }
    }

    /** A rib across the roof at every cell's edge. */
    private void ribs(Run q) {
        ribbed++;
        for (int s = 0; s <= q.length * Maze.PITCH - 2; s++) {
            for (int t = 0; t < 2; t++) {
                int i = q.at(s, t);
                if (kind[i] == PASSAGE && lift[i] == 0f && roof[i] == Maze.PASSAGE) roof[i] = s % 3 == 2 ? 1.2f : 1.75f;
            }
        }
    }

    /** Whether a square of rock can be opened away from the passage beside it: rock behind it and to both sides of that. */
    private boolean deep(int x, int y, int dx, int dy) {
        if (!in(x, y) || kindAt(x, y) != ROCK || x + dx < 3 || y + dy < 1 || x + dx >= part - 1 || y + dy >= part - 1 || m.onStairs(f.index, x, y)
                || m.crossing(f.index, x, y, 1) != null) return false;
        for (int s = -1; s <= 1; s++) {
            int bx = x + dx + s * dy, by = y + dy + s * dx;
            if (kindAt(bx, by) != ROCK || m.onStairs(f.index, bx, by)) return false;
        }
        return true;
    }

    /** The caves' passages: rock worn away here and there, and an uneven roof. */
    private void roughen(Random r) {
        List<int[]> worn = new ArrayList<int[]>();
        for (int y = 3; y < part - 3; y++) {
            for (int x = 3; x < part - 3; x++) {
                int i = at(x, y);
                if (kind[i] == PASSAGE) roof[i] = Math.max(lift[i] + 1.1f, roof[i] + 0.45f * (r.nextFloat() - 0.4f));
                if (kind[i] != ROCK) continue;
                for (int[] d : Maze.DIRS) {
                    if (kindAt(x - d[0], y - d[1]) == PASSAGE && lift[at(x - d[0], y - d[1])] == 0f && deep(x, y, d[0], d[1]) && r.nextFloat() < 0.4f) worn.add(new int[] {x, y});
                }
            }
        }
        for (int[] q : worn) {
            kind[at(q[0], q[1])] = PASSAGE;
            roof[at(q[0], q[1])] = 1.1f + 0.4f * r.nextFloat();
        }
    }

    /** Where three passages or more meet: a higher roof and other paving, to know the place by. */
    private void meetings() {
        for (int c = 0; c < m.n * m.n; c++) {
            if (!passage(c) || m.ways(f, c) < 3 || m.kept(f, c)) continue;
            int x = Maze.square(c % m.n), y = Maze.square(c / m.n);
            for (int b = 0; b < 2; b++) {
                for (int a = 0; a < 2; a++) {
                    int i = at(x + a, y + b);
                    roof[i] = Math.max(roof[i], 2.3f);
                    if (look[i] == PLAIN) look[i] = INLAY;
                }
            }
            crossings.add(new int[] {x, y});
        }
    }

    private void nichesAndSlits(Random r) {
        List<int[]> places = new ArrayList<int[]>();
        for (int y = 3; y < part - 3; y++) for (int x = 3; x < part - 3; x++) if (kind[at(x, y)] == ROCK) places.add(new int[] {x, y});
        java.util.Collections.shuffle(places, r);
        int want = m.n * m.n / 26, wantSlits = m.n * m.n / 60;
        for (int[] q : places) {
            int x = q[0], y = q[1], i = at(x, y);
            if (nearShared(x, y)) continue;
            for (int[] d : Maze.DIRS) {
                int front = kindAt(x - d[0], y - d[1]), behind = kindAt(x + d[0], y + d[1]), fi = at(x - d[0], y - d[1]);
                boolean sides = kindAt(x + d[1], y + d[0]) == ROCK && kindAt(x - d[1], y - d[0]) == ROCK;
                if (!sides || front != PASSAGE && front != ROOM || Math.abs(lift[fi]) > 0.01f || look[fi] == WATER || inBay(x - d[0], y - d[1])) continue;
                if (want > 0 && deep(x, y, d[0], d[1])) {
                    boolean apart = true;
                    for (int[] o : niches) if (Math.abs(o[0] - x) + Math.abs(o[1] - y) < 5) apart = false;
                    if (!apart) continue;
                    kind[i] = NICHE;
                    roof[i] = 1.3f;
                    niches.add(new int[] {x, y, d[0], d[1]});
                    want--;
                    break;
                }
                if (wantSlits > 0 && (behind == PASSAGE || behind == ROOM) && !(front == ROOM && behind == ROOM)) {
                    kind[i] = SLIT;
                    lift[i] = 0.55f;
                    roof[i] = 1.1f;
                    slits++;
                    wantSlits--;
                    break;
                }
            }
        }
    }

    /** A bay has something standing in it, so nothing can be got to behind it. */
    private boolean inBay(int x, int y) {
        for (int[] q : bays) if (q[0] == x && q[1] == y || q[4] == x && q[5] == y) return true;
        return false;
    }

    /** Whether a tread, a hole or the ground under one is within two squares. */
    private boolean nearShared(int x, int y) {
        for (int b = -2; b <= 2; b++) for (int a = -2; a <= 2; a++) if (m.shared(f.index, x + a, y + b)) return true;
        return m.crossing(f.index, x, y, 2) != null;
    }

    /** The ways into the game's own rooms: three squares wide at the middle of a side, as the game joins them. */
    private void pieceDoors() {
        for (Maze.Piece p : f.pieces) {
            for (int s = 0; s < 4; s++) {
                for (int o = 7; o <= 9 && p.used[s]; o++) {
                    int i = at(p.doorX(s, o), p.doorY(s, o));
                    kind[i] = DOOR;
                    roof[i] = 1.6f;
                    lift[i] = 0f;
                }
            }
        }
    }

    /**
     * Walks the floor from where the player comes onto it, not through the game's own rooms, and fills in what can't be
     * got to and back. False if that is something that matters.
     */
    private boolean close() {
        boolean[] seen = new boolean[part * part];
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        int start = first(f.in);
        seen[start] = true;
        todo.add(start);
        while (!todo.isEmpty()) {
            int c = todo.poll(), x = c % part, y = c / part;
            for (int[] d : Maze.DIRS) {
                int bx = x + d[0], by = y + d[1];
                if (!open(kindAt(bx, by)) || seen[at(bx, by)] || m.hole(f.index, bx, by)) continue;
                int i = at(bx, by);
                if (Math.abs(lift[i] - lift[c]) > PitTests.STEP - 0.04f || Math.min(roof[i], roof[c]) - Math.max(lift[i], lift[c]) < 0.95f) continue;
                seen[i] = true;
                todo.add(i);
            }
            // Over a crossing's deck, from the top of one ramp to the top of the other.
            int[] over = f.overs.isEmpty() ? null : m.acrossDeck(f, x, y);
            if (over != null && !seen[at(over[0], over[1])]) {
                seen[at(over[0], over[1])] = true;
                todo.add(at(over[0], over[1]));
            }
        }
        for (int i = 0; i < kind.length; i++) {
            if (!open(kind[i]) || seen[i] || m.hole(f.index, i % part, i / part)) continue;
            kind[i] = ROCK;
            room[i] = -1;
            closed++;
        }
        for (Iterator<int[]> it = niches.iterator(); it.hasNext(); ) {
            int[] q = it.next();
            if (kind[at(q[0], q[1])] != NICHE) it.remove();
        }
        // A slit with rock on one side now would look onto nothing.
        for (int i = 0; i < kind.length; i++) {
            if (kind[i] != SLIT) continue;
            int x = i % part, y = i / part;
            if (!(open(kindAt(x - 1, y)) && open(kindAt(x + 1, y)) || open(kindAt(x, y - 1)) && open(kindAt(x, y + 1)))) kind[i] = ROCK;
        }
        for (Maze.Piece p : f.pieces) {
            p.ways = 0;
            for (int s = 0; s < 4; s++) {
                if (p.used[s] && kind[at(p.doorX(s, 8), p.doorY(s, 8))] != DOOR) p.used[s] = false;
                if (p.used[s]) p.ways++;
            }
            if (p.ways > 0) continue;
            for (int y = p.y; y < p.y + Maze.PIECE_WIDE; y++) for (int x = p.x; x < p.x + Maze.PIECE_WIDE; x++) kind[at(x, y)] = ROCK;
        }
        for (int[] q : f.rooms) {
            if (q[4] == Maze.WELL && !seen[first(m.at(q[0], q[1]))]) return false;
            if ((q[4] == Maze.START || q[4] == Maze.ORB) && !seen[first(m.at(q[0] + q[2] / 2, q[1] + q[3] / 2))]) return false;
        }
        return f.index + 1 >= m.floors || seen[first(m.stairs[f.index].head)];
    }

    /** A cell's first square. */
    private int first(int c) {
        return at(Maze.square(c % m.n), Maze.square(c / m.n));
    }
}
