package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.entities.Breakable;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Stairs;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.generator.GenInfo;
import com.interrupt.dungeoneer.generator.GenTile;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The fourth kind of level (DELVERFLOORS_LEVEL=maze): a maze that goes down. Every floor is a maze of passages with
 * rooms in it, its own (furnished by MazeSets) and the game's (MazePieces), shaped square by square by MazeShape; one flight of stairs leads from each floor to the next, walked up and down; and wells
 * (holes in a room's floor, over a room on the floor below) let the player see and drop a floor or two. The way in and
 * out is on the top floor, the orb and its boss on the bottom one.
 *
 * It is planned first, from its settings alone (plan), then built (build). The plan is a grid of cells on every floor,
 * a cell two squares wide with a square of wall between it and the next:
 *
 * 1. Wells: a room of 4 by 4 cells at one place on three floors running (two at the bottom), with a hole 5 squares wide
 *    in the first floor's and 3 wide in the next one's, inside it, so that all three are seen from the top.
 * 2. Stairs: a straight run of 5 cells, taken out of the maze on both the floors it joins, its treads a short step
 *    apart. Its head is a cell of the floor above, its foot a cell of the floor below. Of a few places tried, the one
 *    whose head is furthest from where the player comes onto the floor.
 * 3. Rooms, the start's and the orb's among them.
 * 4. The maze: cells joined one to the next from the way in, going on from the newest (long winding passages) or from
 *    any (short branches), as Settings.tangle says; a room counts as one place. Then some dead ends are opened onto a
 *    neighbour, so there are ways round.
 *
 * The stairs' squares and the wells' are the same squares, with the same heights, in both floors' parts of the map.
 *
 * Laid the fourth way (Settings.maze 4), passages cross over others (CROSSOVER.md): a straight run of 5 cells, taken out
 * of the maze as a flight is, climbs from the cell before it to a deck over its middle cell and down again to the cell
 * after it, while the cells either side of the middle are joined under the deck. Each floor is then two parts of the map
 * (Layout.withStoreys): the lower holds the floor as before, the upper is a copy of it with the decks, so a square has
 * one height in each. The upper parts are laid below the lower ones in the map, which may be no wider than it is.
 */
final class Maze {
    /** Height from one floor to the next, and where the bands are split and the body crosses, below the floor above. */
    static final float DROP = 4f, SPLIT_BELOW = 0.7f, CROSS_BELOW = 2.3f;
    /** A flight: 5 cells, which is 14 squares, so this much a tread. */
    static final int RUN = 5, TREADS = RUN * 3 - 1;
    static final float STEP = DROP / (TREADS + 1);
    /** The first cell's first square; a cell and its wall. */
    static final int EDGE = 3, PITCH = 3;
    /** The heights of passages, rooms and doorways. */
    static final float PASSAGE = 1.5f, ROOM = 2.5f, DOORWAY = 1.1f;
    static final String NAME = "Custom Game: Maze";
    /** What a room is for. */
    static final int PLAIN = 0, WELL = 1, START = 2, ORB = 3, PIECE = 4, CLOSET = 5;
    /** One of the game's own rooms: so many cells, which is exactly its 17 squares. */
    static final int PIECE_CELLS = 6, PIECE_WIDE = PIECE_CELLS * PITCH - 1;
    /**
     * Laid the fourth way: where a floor's two parts are cut apart and the body crosses between them, above its walking
     * height (between the third and fourth steps of a ramp, and of the flight down to it); and where it crosses from a
     * floor's lower part to the upper part of the floor below (between the flight's fifth and sixth treads). Every height
     * a body stands at on a ramp or a flight is a whole number of steps, so none is near a crossing.
     */
    static final float SPLIT_UP = 1.72f, CROSS_UP = STEP * 3.5f, CROSS_DOWN = STEP * 5.5f;
    /** A deck is walked this many steps up, its underside half a square below; a ramp has a step a square. */
    static final int DECK_STEPS = 7;
    static final float DECK = STEP * DECK_STEPS, UNDER = DECK - 0.5f;
    /** A cell of a crossing's run (Floor.cell). */
    static final byte CROSSING = 6;

    final Settings settings;
    final long seed;
    final int floors, part, n;
    final Floor[] floor;
    /** stairs[k] leads from floor k down to k + 1. */
    final Stair[] stairs;
    final List<Well> wells = new ArrayList<Well>();
    /** The start's room: its first cell, on the top floor at the west edge; the way out is in the rock beside it. */
    int startX, startY;
    Level level;
    Layout layout;

    /** One floor's plan. Cells are numbered i + j * n. */
    static final class Floor {
        int index;
        /**
         * What a cell is: 0 rock (or not yet joined), 1 passage, 2 in a room, 3 taken by stairs, 4 in one of the game's rooms
         * or our caverns, 5 given up to a cavern on another floor, 6 in a crossing's run (CROSSING).
         */
        byte[] cell;
        /** Whether a cell is joined to the next one east, south; and whether by a doorway (one square, a room's way in). */
        boolean[] east, south, eastDoor, southDoor;
        int[] room;
        /** First cell across and down, cells wide and deep, what for, its shape (MazeShape). */
        final List<int[]> rooms = new ArrayList<int[]>();
        /** What each room is furnished as (MazeSets), by its number; null for nothing in particular. */
        final List<String> sets = new ArrayList<String>();
        final List<Piece> pieces = new ArrayList<Piece>();
        /** Which of a cell's ways into a room are two squares wide: 1 the one east, 2 the one south. */
        byte[] wide;
        /** Its squares; null for a maze laid the first way (Settings.maze). */
        MazeShape shape;
        /** Where the player comes onto the floor (the start, or the foot of the stairs), a cell. */
        int in;
        int deadEnds, opened;
        /** Walking distance in cells from `in`; -1: not reached. */
        int[] far;
        String theme;
        Level template;
        Pit.Band band;
        int monsters, items, lights, props, pruned, closets, caverns;
        /** Places given up to a cavern on another floor (Settings.maze 3): the first square of each, rock 17 squares a side. */
        final List<int[]> given = new ArrayList<int[]>();
        /** Its passages over others (Settings.maze 4). */
        final List<Crossover> overs = new ArrayList<Crossover>();

        boolean cave() {
            return themed("CAVE");
        }

        boolean sewer() {
            return themed("SEWER");
        }

        boolean ruins() {
            return themed("UNDEAD") || themed("TEMPLE") || themed("RUIN");
        }

        private boolean themed(String name) {
            return theme != null && theme.toUpperCase(Locale.ROOT).contains(name);
        }
    }

    /** A place for one of the game's own hand-made rooms (MazePieces): its first square, and the sides it is got in by. */
    static final class Piece {
        int i, j, x, y, turn, ways;
        GenTile.TileTypes type;
        /** North, east, south, west. */
        final boolean[] used = new boolean[4];
        String name;
        /** One of our caverns (PitCaverns) instead of the game's room: its name, its ways as made, its lowest and highest heights. */
        String cavern;
        final boolean[] exits = new boolean[4];
        float low, high;

        /** The game's tile with this cavern's ways, as it was made with. */
        GenTile tile() {
            GenTile g = new GenTile(GenTile.TileTypes.intersection, 0, 0);
            g.exitTop = exits[0];
            g.exitRight = exits[1];
            g.exitBottom = exits[2];
            g.exitLeft = exits[3];
            return g;
        }

        /** The square in the wall so far along a side. */
        int doorX(int side, int along) {
            return side == 1 ? x + PIECE_WIDE : side == 3 ? x - 1 : x + along;
        }

        int doorY(int side, int along) {
            return side == 0 ? y - 1 : side == 2 ? y + PIECE_WIDE : y + along;
        }
    }

    /** The ways out of a piece's sides: north, east, south, west. */
    static final int[][] SIDES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /** A flight of stairs: its first cell and the way it goes down, in cells. */
    static final class Stair {
        int i, j, dx, dy, upper;
        /** The cells it comes from on the floor above and to on the floor below. */
        int head, foot;

        /** Which tread a local square is (0 the top one), or -1. */
        int tread(int x, int y) {
            int ax = square(i), ay = square(j);
            int along = dx != 0 ? (dx > 0 ? x - ax : ax + 1 - x) : (dy > 0 ? y - ay : ay + 1 - y);
            int across = dx != 0 ? y - ay : x - ax;
            return along >= 0 && along < TREADS && (across == 0 || across == 1) ? along : -1;
        }

        float height(int tread) {
            return walk(upper) - STEP * (tread + 1);
        }

        /** The middle of its width (along x if it runs along y, and the other way about). */
        float midX() {
            return square(i) + 1f;
        }

        float midY() {
            return square(j) + 1f;
        }

        /** The middle of a tread, along the flight. */
        float alongX(int tread) {
            return dx == 0 ? midX() : dx > 0 ? square(i) + tread + 0.5f : square(i) + 1.5f - tread;
        }

        float alongY(int tread) {
            return dy == 0 ? midY() : dy > 0 ? square(j) + tread + 0.5f : square(j) + 1.5f - tread;
        }

        /** The flight's rectangle of squares: x, y, width, depth. */
        int[] squares() {
            int x = square(i), y = square(j);
            return new int[] {dx < 0 ? x + 2 - TREADS : x, dy < 0 ? y + 2 - TREADS : y, dx != 0 ? TREADS : 2, dy != 0 ? TREADS : 2};
        }
    }

    /**
     * A passage over something (Settings.maze 4), all one shape: a ramp of six steps up, a deck, a ramp of six steps down,
     * running east or south. From its middle cell (i, j) cells are counted t along; in squares, from that cell's first one,
     * `a` along and `b` across (Crossover.x, y). Its upper passage is b 0 to 1, its deck from deckLo to deckHi along with a
     * ramp of a step a square each side (rampLo, rampHi).
     *
     * - A weave crossing (WEAVE, Settings.maze 4) goes over one passage cell: cells -2 to 2 are its run, taken out of the
     *   maze; the upper passage joins the landings at -3 and 3 over it, the lower passage the cells either side of the
     *   middle under it (a 0 to 1, b -1 to 2), its roof the deck's underside under the deck and high either side, as far as
     *   into the cells beside, so the deck is a bridge over a gap. The deck is a -1 to 2.
     * - A bridge (BRIDGE, Settings.maze 5) crosses a room wall to wall: its middle is the room's span cells along one of its
     *   inner rows, its deck from wall to wall (a -1 to 3 span - 1), its ramps in the cells before and after, so its landings
     *   are at -3 and span + 2. The room under it is as high as the floor allows, and open either side of the deck.
     * - A gallery (GALLERY, Settings.maze 5) runs along a room's wall, in its first or last row, the wall on side wallSide
     *   (-1: b -1, 1: b 2): up a ramp inside the room to a deck along the wall, which either goes out through the room's end
     *   wall to a ramp down to a landing outside (start: before the room; end: after it), or ends at the wall with a cache.
     */
    static final class Crossover {
        static final int WEAVE = 0, BRIDGE = 1, GALLERY = 2;
        int floor, i, j, dx, dy;
        int kind = WEAVE;
        /** Cells in its middle: the passage cell a weave crossing goes over, or the room's cells along the way it runs. */
        int span = 1;
        /** The room it is over or in (Floor.rooms), or -1. */
        int room = -1;
        /** Its deck's first and last squares along, and whether a ramp leads up to it before and after. */
        int deckLo = -1, deckHi = 2;
        boolean rampLo = true, rampHi = true;
        /** Whether a landing joins it to the maze before its first ramp (at t -3) and after its last (span + 2). */
        boolean start = true, end = true;
        /** A gallery's wall: -1 the side at b -1, 1 the side at b 2; 0 none. */
        int wallSide;
        /** Whether the upper passage and the lower one are walked (all are, once the floor is laid). */
        boolean over, under;

        /** The cell t along from the middle. */
        int ci(int t) {
            return i + t * dx;
        }

        int cj(int t) {
            return j + t * dy;
        }

        /** The cell beside the middle, s -1 or 1. */
        int si(int s) {
            return i + s * dy;
        }

        int sj(int s) {
            return j + s * dx;
        }

        /** A local square's place along and across, from the middle cell's first square. */
        int along(int x, int y) {
            return dx != 0 ? x - square(i) : y - square(j);
        }

        int across(int x, int y) {
            return dx != 0 ? y - square(j) : x - square(i);
        }

        /** The local square so far along and across. */
        int x(int a, int b) {
            return square(i) + a * dx + b * dy;
        }

        int y(int a, int b) {
            return square(j) + a * dy + b * dx;
        }

        /** Its upper passage's first and last squares along. */
        int lo() {
            return rampLo ? deckLo - 6 : deckLo;
        }

        int hi() {
            return rampHi ? deckHi + 6 : deckHi;
        }

        boolean upper(int a, int b) {
            return a >= lo() && a <= hi() && (b == 0 || b == 1);
        }

        boolean deck(int a, int b) {
            return a >= deckLo && a <= deckHi && (b == 0 || b == 1);
        }

        boolean ramp(int a, int b) {
            return upper(a, b) && !deck(a, b);
        }

        /** A weave crossing's lower passage: under the deck (b 0 to 1) and through the walls either side of it. */
        boolean lower(int a, int b) {
            return kind == WEAVE && (a == 0 || a == 1) && b >= -1 && b <= 2;
        }

        /** The high roof either side of a weave crossing's deck, in the lower passage and the cells beside. */
        boolean gap(int a, int b) {
            return kind == WEAVE && (a == 0 || a == 1) && (b >= -3 && b <= -1 || b >= 2 && b <= 4);
        }

        /** How many steps up a square of the upper passage is. */
        int step(int a) {
            return a < deckLo ? DECK_STEPS - (deckLo - a) : a > deckHi ? DECK_STEPS - (a - deckHi) : DECK_STEPS;
        }

        /** Whether a place along is in its room, between the room's walls. */
        boolean inRoom(int a) {
            return room >= 0 && a >= 0 && a <= 3 * span - 2;
        }

        /** Where along (t) the cells its way over joins are: its landings, or a gallery's landing and the room's cell by it. */
        int fromT() {
            return start ? -3 : span - 1;
        }

        int toT() {
            return end ? span + 2 : 0;
        }

        /** Whether it is a way through for the maze: a gallery that ends at its wall is not. */
        boolean through() {
            return start || end;
        }

        /** How many cells' walk its way over is, for the maze's distances. */
        int walk() {
            return kind == WEAVE ? 6 : Math.max(2, (hi() - lo() + 1) / 3);
        }

        /** Whether a local square is within r squares of anything of it: its passages, the rock along them, the gap. */
        boolean near(int x, int y, int r) {
            int a = along(x, y), b = across(x, y);
            return a >= lo() - r && a <= hi() + r && b >= -1 - r && b <= 2 + r || kind == WEAVE && a >= -r && a <= 1 + r && b >= -3 - r && b <= 4 + r;
        }

        /** Whether a cell is within r cells of any of its own (its run, its landings, the cells beside). */
        boolean nearCell(int ci, int cj, int r) {
            int a = dx != 0 ? ci - i : cj - j, b = dx != 0 ? cj - j : ci - i;
            return a >= -3 - r && a <= span + 2 + r && Math.abs(b) <= r || kind == WEAVE && Math.abs(a) <= r && Math.abs(b) <= 1 + r;
        }

        /** A dead-end gallery's cache: the deck's square at its wall, by the room's side wall; null for any other. */
        int[] cache() {
            if (kind != GALLERY || start || end) return null;
            int a = rampLo ? deckHi : deckLo, b = wallSide < 0 ? 0 : 1;
            return new int[] {x(a, b), y(a, b)};
        }

        String name() {
            return kind == WEAVE ? "a passage over another" : kind == BRIDGE ? "a bridge across a room" : through() ? "a gallery with a way out" : "a gallery with a cache";
        }
    }

    /** A hole in floor upper: its middle square and how many squares it reaches from it. */
    static final class Well {
        int upper, x, y, reach;
    }

    static int square(int cell) {
        return EDGE + cell * PITCH;
    }

    static float walk(int k) {
        return -0.5f - DROP * k;
    }

    private Maze(Settings settings) {
        this.settings = settings;
        seed = settings.seed;
        floors = settings.floors;
        part = 17 * settings.size;
        n = (part - EDGE - 2) / PITCH;
        floor = new Floor[floors];
        stairs = new Stair[Math.max(0, floors - 1)];
    }

    // ------------------------------------------------------------------------------------------------ the plan

    /** The maze its settings make, without its level: the same settings always give the same one. */
    static Maze plan(Settings settings) {
        String[] themes = new String[settings.floors];
        if (settings.maze >= 2) {
            List<Level> of = settings.templates(false);
            for (int k = 0; k < themes.length; k++) themes[k] = of.get(k).theme;
        }
        for (int attempt = 0; attempt < 200; attempt++) {
            Maze m = new Maze(settings);
            m.themes = themes;
            if (m.lay(new Random(Dungeon.mix(settings.seed, 300, attempt)))) return m;
        }
        throw new IllegalStateException("no maze could be laid in 200 tries");
    }

    private String[] themes;
    /** The game's rooms put in so far. */
    private final java.util.Set<String> piecesUsed = new java.util.HashSet<String>();

    int at(int i, int j) {
        return i + j * n;
    }

    private boolean inside(int i, int j) {
        return i >= 0 && j >= 0 && i < n && j < n;
    }

    private boolean lay(Random r) {
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k] = new Floor();
            f.index = k;
            f.theme = themes[k];
            f.wide = new byte[n * n];
            f.cell = new byte[n * n];
            f.room = new int[n * n];
            java.util.Arrays.fill(f.room, -1);
            f.east = new boolean[n * n];
            f.south = new boolean[n * n];
            f.eastDoor = new boolean[n * n];
            f.southDoor = new boolean[n * n];
        }
        startX = 0;
        startY = 1 + r.nextInt(n - 4);
        addRoom(floor[0], startX, startY, 3, 3, START);
        floor[0].in = at(startX + 1, startY + 1);
        layWells(r);
        for (int k = 0; k + 1 < floors; k++) if (!layStair(k, r)) return false;
        // The orb's room, as far from the way onto the bottom floor as there is a place for it.
        Floor last = floor[floors - 1];
        int[] best = null;
        for (int tries = 0; tries < 60; tries++) {
            int i = r.nextInt(n - 4), j = r.nextInt(n - 4);
            if (!free(last, i, j, 5, 5)) continue;
            int d = Math.abs(i + 2 - last.in % n) + Math.abs(j + 2 - last.in / n);
            if (best == null || d > best[2]) best = new int[] {i, j, d};
        }
        if (best == null) return false;
        addRoom(last, best[0], best[1], 5, 5, ORB);
        if (settings.maze >= 2) return layRooms(r);
        for (Floor f : floor) {
            int want = (settings.tangle == 0 ? 2 : settings.tangle == 1 ? 4 : 7) * n * n / 441 + 1;
            for (int tries = 0; tries < 80 && want > 0; tries++) {
                int w = 2 + r.nextInt(3), d = 2 + r.nextInt(3);
                int i = r.nextInt(n - w + 1), j = r.nextInt(n - d + 1);
                if (w + d < 5 || !free(f, i, j, w, d)) continue;
                addRoom(f, i, j, w, d, PLAIN);
                want--;
            }
            carve(f, r);
            // Everything that matters is reached: each room with a purpose, and the way down.
            for (int[] q : f.rooms) if (q[4] != PLAIN && f.far[at(q[0], q[1])] < 0) return false;
            if (f.index + 1 < floors && f.far[stairs[f.index].head] < 0) return false;
        }
        return true;
    }

    /**
     * The way a floor is laid now (the first, of plain passages and boxes, is kept for games saved with it). The big
     * things first, then the maze round them:
     *
     * 1. Places for the game's own rooms, and for the maze's: a great room, long galleries, middling and small ones, each
     *    with a shape and furnished as something (MazeSets), no two alike on a floor while there are others left.
     * 2. The maze between, as before.
     * 3. Its dead ends: some are opened onto a neighbour that is a long walk away (a way round worth having); many are
     *    filled in, back to where they left, so there is rock to cut halls and niches into and fewer empty walks; the
     *    rest end in a closet with something in it.
     * 4. The game's rooms joined on every side there is a passage, last of all, so none is ever the only way on.
     * 5. The squares (MazeShape).
     */
    private boolean layRooms(Random r) {
        float scale = n * n / 441f;
        int many = settings.chambers;
        if (settings.maze >= 3) layCaverns(new Random(Dungeon.mix(seed, 360, 0)));
        for (Floor f : floor) {
            for (int[] q : f.rooms) {
                q[5] = q[4] == ORB ? MazeShape.OCTAGON : MazeShape.RECT;
                f.sets.add(null);
            }
            layPieces(f, Math.max(1, Math.round((many + 1) * scale)), r);
            List<String> bag = new ArrayList<String>();
            // Cells the long way, at least and at most; the short way; and how many.
            int[][] kinds = {{5, 6, 4, 5, Math.round(many * scale)}, {5, 7, 2, 2, Math.max(1, Math.round((many == 2 ? 2 : 1) * scale))},
                    {3, 4, 3, 4, Math.round((many == 0 ? 1 : many + 2) * scale)}, {2, 3, 2, 2, Math.round((many == 0 ? 3 : 2 + 2 * many) * scale)}};
            for (int[] q : kinds) {
                for (int made = 0, tries = 0; made < q[4] && tries < 150; tries++) {
                    int w = q[0] + r.nextInt(q[1] - q[0] + 1), d = q[2] + r.nextInt(q[3] - q[2] + 1);
                    if (r.nextBoolean()) {
                        int t = w;
                        w = d;
                        d = t;
                    }
                    int i = r.nextInt(n - w + 1), j = r.nextInt(n - d + 1);
                    if (!free(f, i, j, w, d)) continue;
                    String set = MazeSets.pick(f, bag, w, d, r);
                    addRoom(f, i, j, w, d, PLAIN);
                    f.rooms.get(f.rooms.size() - 1)[5] = MazeSets.shape(f, set, w, d, r);
                    f.sets.add(set);
                    made++;
                }
            }
            if (settings.maze >= 5) layRoomCrossings(f, new Random(Dungeon.mix(seed, 371, f.index)));
            if (settings.maze >= 4) layCrossovers(f, new Random(Dungeon.mix(seed, 370, f.index)));
            carve(f, r);
            for (Crossover x : f.overs) x.over = x.under = true;   // a way the carving didn't take is a way round
            deadEnds(f, r);
            measure(f);
            for (int[] q : f.rooms) if ((q[4] == WELL || q[4] == START || q[4] == ORB) && f.far[at(q[0], q[1])] < 0) return false;
            if (f.index + 1 < floors && f.far[stairs[f.index].head] < 0) return false;
            joinPieces(f);
            measure(f);
            for (int c = 0; c < n * n; c++) f.wide[c] = (byte) ((r.nextFloat() < 0.4f ? 1 : 0) + (r.nextFloat() < 0.4f ? 2 : 0));
            f.shape = new MazeShape(this, f);
            if (!f.shape.make(new Random(Dungeon.mix(seed, 320, f.index)))) return false;
        }
        return true;
    }

    /**
     * A floor's passages over others (Settings.maze 4), one for each 220 cells or so, laid after its rooms and before its
     * passages: each where its run, its landings and the cells beside its middle are all rock, in no room, at no stairs'
     * end and not where the player comes on, a cell clear of any other crossing.
     */
    private void layCrossovers(Floor f, Random r) {
        // Counted apart from the floor's bridges and galleries (Settings.maze 5), laid before them: for maze 4 the same.
        int want = Math.max(1, Math.round(n * n / 220f)) + f.overs.size();
        for (int tries = 0; tries < 400 && f.overs.size() < want; tries++) {
            Crossover x = new Crossover();
            x.floor = f.index;
            boolean east = r.nextBoolean();
            x.dx = east ? 1 : 0;
            x.dy = east ? 0 : 1;
            x.i = r.nextInt(n);
            x.j = r.nextInt(n);
            boolean ok = true;
            for (int t = -3; t <= 3 && ok; t++) ok = clearForCrossing(f, x.ci(t), x.cj(t));
            for (int s = -1; s <= 1 && ok; s += 2) ok = clearForCrossing(f, x.si(s), x.sj(s));
            if (!ok || inCavernPiece(f, x)) continue;
            for (int t = -2; t <= 2; t++) f.cell[at(x.ci(t), x.cj(t))] = CROSSING;
            f.overs.add(x);
        }
    }

    /**
     * Bridges across rooms and galleries along their walls (Settings.maze 5), laid after the rooms and before the weave
     * crossings: as many bridges as there is a bridge for each 400 cells or so, at least one, and galleries the same for
     * each 300, one to a room. A bridge needs a room of 3 cells or more each way, crossed along one of its inner rows, with
     * rock for its ramps and landings before and after. A gallery needs a room 4 cells or more along a wall: it goes out
     * through the room's end wall to a ramp outside where there is rock for one, and otherwise ends at the wall with a cache.
     */
    private void layRoomCrossings(Floor f, Random r) {
        int bridges = Math.max(1, Math.round(n * n / 400f)), galleries = Math.max(1, Math.round(n * n / 300f));
        List<Integer> order = new ArrayList<Integer>();
        for (int k = 0; k < f.rooms.size(); k++) order.add(k);
        java.util.Collections.shuffle(order, r);
        for (int k : order) {
            int[] q = f.rooms.get(k);
            String set = f.sets.get(k);
            if (q[4] != PLAIN || set == null) continue;
            int shape = q[5];
            if (bridges > 0 && shape != MazeShape.DAIS && layBridge(f, k, r)) bridges--;
            else if (galleries > 0 && (shape == MazeShape.RECT || shape == MazeShape.PILLARS || shape == MazeShape.POOL || shape == MazeShape.DAIS) && layGallery(f, k, r)) galleries--;
        }
    }

    /** A bridge across room k, along a row or a column of its inside: true if one was laid. */
    private boolean layBridge(Floor f, int k, Random r) {
        int[] q = f.rooms.get(k);
        List<Crossover> ways = new ArrayList<Crossover>();
        for (int east = 0; east < 2; east++) {
            int along = east == 1 ? q[2] : q[3], width = east == 1 ? q[3] : q[2];
            if (along < 3 || width < 3) continue;
            for (int row = 1; row + 1 < width; row++) {
                Crossover x = new Crossover();
                x.kind = Crossover.BRIDGE;
                x.floor = f.index;
                x.room = k;
                x.dx = east;
                x.dy = 1 - east;
                x.i = east == 1 ? q[0] : q[0] + row;
                x.j = east == 1 ? q[1] + row : q[1];
                x.span = along;
                x.deckLo = -1;
                x.deckHi = 3 * along - 1;
                ways.add(x);
            }
        }
        java.util.Collections.shuffle(ways, r);
        for (Crossover x : ways) if (lay(f, x, new int[] {-3, -2, -1, x.span, x.span + 1, x.span + 2}, new int[] {-2, -1, x.span, x.span + 1})) return true;
        return false;
    }

    /** A gallery along a wall of room k: true if one was laid. */
    private boolean layGallery(Floor f, int k, Random r) {
        int[] q = f.rooms.get(k);
        List<Crossover> ways = new ArrayList<Crossover>();
        for (int east = 0; east < 2; east++) {
            int along = east == 1 ? q[2] : q[3], width = east == 1 ? q[3] : q[2];
            if (along < 4 || width < 2) continue;
            for (int side = -1; side <= 1; side += 2) {
                int row = side < 0 ? 0 : width - 1;
                for (int how = 0; how < 4; how++) {
                    Crossover x = new Crossover();
                    x.kind = Crossover.GALLERY;
                    x.floor = f.index;
                    x.room = k;
                    x.dx = east;
                    x.dy = 1 - east;
                    x.i = east == 1 ? q[0] : q[0] + row;
                    x.j = east == 1 ? q[1] + row : q[1];
                    x.span = along;
                    x.wallSide = side;
                    int inside = 3 * along - 9;   // the deck's last square in the room when it starts at the room's first wall
                    // 0, 1: out through the first wall or the last; 2, 3: a cache at the first wall or the last.
                    x.start = how == 0;
                    x.end = how == 1;
                    boolean first = how == 0 || how == 2;
                    x.rampLo = how != 2;
                    x.rampHi = how != 3;
                    x.deckLo = first ? (how == 0 ? -1 : 0) : 3 * along - 2 - inside;
                    x.deckHi = first ? inside : (how == 1 ? 3 * along - 1 : 3 * along - 2);
                    ways.add(x);
                }
            }
        }
        java.util.Collections.shuffle(ways, r);
        // Those with a way out first, then those with a cache.
        java.util.Collections.sort(ways, (a, b) -> (a.through() ? 0 : 1) - (b.through() ? 0 : 1));
        for (Crossover x : ways) {
            int[] clear = x.start ? new int[] {-3, -2, -1} : x.end ? new int[] {x.span, x.span + 1, x.span + 2} : new int[0];
            int[] run = x.start ? new int[] {-2, -1} : x.end ? new int[] {x.span, x.span + 1} : new int[0];
            if (lay(f, x, clear, run)) return true;
        }
        return false;
    }

    /**
     * Lays a bridge or a gallery if the cells it needs (along, t) are clear, it is clear of every other crossing, and none
     * of its squares is in a cavern's piece of the map: its run cells are taken out of the maze.
     */
    private boolean lay(Floor f, Crossover x, int[] clear, int[] run) {
        for (int t : clear) if (!clearForCrossing(f, x.ci(t), x.cj(t))) return false;
        for (Crossover o : f.overs) if (o.room == x.room) return false;   // one to a room; the cells' own check keeps the rest apart
        if (inCavernPiece(f, x)) return false;
        for (int t : run) f.cell[at(x.ci(t), x.cj(t))] = CROSSING;
        f.overs.add(x);
        return true;
    }

    /**
     * Whether the maze may not join cell c to the next one d: across a gallery's wall where its ramp inside the room is,
     * since a way in there would come out on the side of the ramp, too high to step onto.
     */
    private boolean barred(Floor f, int c, int[] d) {
        int to = at(c % n + d[0], c / n + d[1]);
        for (Crossover x : f.overs) {
            if (x.kind != Crossover.GALLERY) continue;
            for (int t = 0; t < x.span; t++) {
                int a0 = 3 * t, a1 = 3 * t + 1;
                boolean ramp = x.ramp(a0, 0) && x.inRoom(a0) || x.ramp(a1, 0) && x.inRoom(a1);
                if (!ramp) continue;
                int in = at(x.ci(t), x.cj(t)), out = at(x.ci(t) + x.wallSide * x.dy, x.cj(t) + x.wallSide * x.dx);
                if (c == in && to == out || c == out && to == in) return true;
            }
        }
        return false;
    }

    /**
     * Whether any square of a crossing's upper part (its ramps and deck, and the gap beside the deck that a body falls
     * through) is in a 17-square piece of the map that one of the floor's caverns touches: such a piece is drawn whole
     * from the floor's own part and left out of its upper part (upperParts), so the square would be missing there.
     */
    private boolean inCavernPiece(Floor f, Crossover x) {
        for (Piece p : f.pieces) {
            if (p.cavern == null) continue;
            int x0 = Math.floorDiv(p.x, 17), x1 = Math.floorDiv(p.x + PIECE_WIDE - 1, 17);
            int y0 = Math.floorDiv(p.y, 17), y1 = Math.floorDiv(p.y + PIECE_WIDE - 1, 17);
            for (int a = x.lo(); a <= x.hi(); a++) {
                for (int b = -3; b <= 4; b++) {
                    if ((b < 0 || b > 1) && !x.gap(a, b) && !(x.kind != Crossover.WEAVE && x.inRoom(a) && b >= -1 && b <= 2)) continue;
                    int sx = Math.floorDiv(x.x(a, b), 17), sy = Math.floorDiv(x.y(a, b), 17);
                    if (sx >= x0 && sx <= x1 && sy >= y0 && sy <= y1) return true;
                }
            }
        }
        return false;
    }

    private boolean clearForCrossing(Floor f, int i, int j) {
        if (!inside(i, j)) return false;
        int c = at(i, j);
        if (f.cell[c] != 0 || f.room[c] >= 0 || stairEnd(f, c) || c == f.in) return false;
        for (Crossover o : f.overs) if (o.nearCell(i, j, 1)) return false;
        return true;
    }

    /** The cell reached from cell c going d through a crossing (over its run, or under its deck), or -1. */
    int through(Floor f, int c, int[] d) {
        int i = c % n, j = c / n;
        for (Crossover x : f.overs) {
            int p = x.fromT(), q = x.toT();
            if (x.through() && d[0] == x.dx && d[1] == x.dy && i == x.ci(p) && j == x.cj(p)) return at(x.ci(q), x.cj(q));
            if (x.through() && d[0] == -x.dx && d[1] == -x.dy && i == x.ci(q) && j == x.cj(q)) return at(x.ci(p), x.cj(p));
            if (x.kind != Crossover.WEAVE) continue;
            if (d[0] == x.dy && d[1] == x.dx && i == x.si(-1) && j == x.sj(-1)) return at(x.si(1), x.sj(1));
            if (d[0] == -x.dy && d[1] == -x.dx && i == x.si(1) && j == x.sj(1)) return at(x.si(-1), x.sj(-1));
        }
        return -1;
    }

    /** Opens the way through a crossing from cell c going d. */
    private void openThrough(Floor f, int c, int[] d) {
        int i = c % n, j = c / n;
        for (Crossover x : f.overs) {
            int p = x.fromT(), q = x.toT();
            if (x.through() && d[0] * x.dx + d[1] * x.dy != 0 && (i == x.ci(p) && j == x.cj(p) || i == x.ci(q) && j == x.cj(q))) x.over = true;
            if (x.kind == Crossover.WEAVE && d[0] * x.dy + d[1] * x.dx != 0 && (i == x.si(-1) && j == x.sj(-1) || i == x.si(1) && j == x.sj(1))) x.under = true;
        }
    }

    /** How many open ways through crossings a cell has. */
    private int throughs(Floor f, int c) {
        int w = 0;
        for (Crossover x : f.overs) {
            if (x.over && x.through() && (c == at(x.ci(x.fromT()), x.cj(x.fromT())) || c == at(x.ci(x.toT()), x.cj(x.toT())))) w++;
            if (x.under && x.kind == Crossover.WEAVE && (c == at(x.si(-1), x.sj(-1)) || c == at(x.si(1), x.sj(1)))) w++;
        }
        return w;
    }

    /** The floor's crossing at a local square, within r squares of it, or null. */
    Crossover crossing(int k, int x, int y, int r) {
        if (k < 0 || k >= floors || floor[k] == null) return null;
        for (Crossover o : floor[k].overs) if (o.near(x, y, r)) return o;
        return null;
    }

    /** From the top of a crossing's ramp, the top of the other one over its deck (local square), or null. */
    int[] acrossDeck(Floor f, int x, int y) {
        for (Crossover o : f.overs) {
            int a = o.along(x, y), b = o.across(x, y);
            if (!o.rampLo || !o.rampHi || b != 0 && b != 1 || a != o.deckLo - 1 && a != o.deckHi + 1) continue;
            int to = a == o.deckLo - 1 ? o.deckHi + 1 : o.deckLo - 1;
            return new int[] {o.x(to, b), o.y(to, b)};
        }
        return null;
    }

    /** Floor k's part of the map: the lower one when each floor is two (Settings.maze 4). */
    int partOf(int k) {
        return settings.maze >= 4 ? 2 * k + 1 : k;
    }

    /** Floor k's upper part (Settings.maze 4). */
    static int upperOf(int k) {
        return 2 * k;
    }

    /** How often a floor has one of our caverns, and, on a maze of 4 pieces a side or more, a second. */
    static final float CAVERN_SHARE = 0.8f, SECOND_CAVERN = 0.35f;
    /** Places tried for a floor's caverns. */
    static final int CAVERN_TRIES = 200;

    /**
     * Our caverns (PitCaverns), full depth: a chasm, a sinkhole or a vault in a place for one of the game's rooms, before
     * anything else of the floors' own. Each is made here, from the seed, to know how far it reaches; every other floor
     * whose heights it reaches gives that place up, as rock that nothing is cut into, so it is laid before any floor's
     * passages. It is drawn between its own heights (Layout.pieceBands, set in make).
     */
    private void layCaverns(Random r) {
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            int want = r.nextFloat() < CAVERN_SHARE ? (settings.size >= 4 && r.nextFloat() < SECOND_CAVERN ? 2 : 1) : 0;
            String last = null;
            for (int tries = 0; tries < CAVERN_TRIES && want > 0; tries++) {
                String kind = PitCaverns.KINDS[r.nextInt(PitCaverns.KINDS.length)];
                int i = r.nextInt(n - PIECE_CELLS + 1), j = r.nextInt(n - PIECE_CELLS + 1);
                long salt = Dungeon.mix(seed, 361, k * 4096 + tries);
                if (kind.equals(last) || PitCaverns.CHASM.equals(kind) && PitCaverns.chasm() == null || !free(f, i, j, PIECE_CELLS, PIECE_CELLS)) continue;
                Piece p = new Piece();
                p.i = i;
                p.j = j;
                p.x = square(i);
                p.y = square(j);
                int ways = 0;
                for (int s = 0; s < 4; s++) {
                    int[] c = outside(p, s);
                    p.exits[s] = c != null && f.cell[c[0]] == 0 && f.cell[c[1]] == 0;
                    if (p.exits[s]) ways++;
                }
                if (ways < 2) continue;
                // Two or three ways in, not four; a vault two on sides next to each other, which leave wall enough for its
                // ramp and shelf (two facing each other leave too little).
                int keep = 2 + r.nextInt(2);
                if (PitCaverns.VAULT.equals(kind)) {
                    List<Integer> pairs = new ArrayList<Integer>();
                    for (int s = 0; s < 4; s++) if (p.exits[s] && p.exits[(s + 1) % 4]) pairs.add(s);
                    if (!pairs.isEmpty()) {
                        int s0 = pairs.get(r.nextInt(pairs.size()));
                        for (int s = 0; s < 4; s++) p.exits[s] = s == s0 || s == (s0 + 1) % 4;
                        ways = keep = 2;
                    }
                }
                while (ways > keep) {
                    int s = r.nextInt(4);
                    if (!p.exits[s]) continue;
                    p.exits[s] = false;
                    ways--;
                }
                p.cavern = PitCaverns.name(kind, salt);
                Level made = cavern(p.cavern, p.tile(), Pit.band(f.theme));
                if (made == null) continue;
                float[] e = PitCaverns.extent(made);
                p.low = e[0] + walk(k) + 0.5f;
                p.high = e[1] + walk(k) + 0.5f;
                // From the fourth way, stairs and wells from the floor above land in this floor's upper part, which leaves a
                // cavern's pieces out (upperParts): keep off them whichever way the cavern reaches.
                if (sharesPiece(k, p.x, p.y, k + 1 < floors && p.low < walk(k) - SPLIT_BELOW, k > 0 && (p.high > walk(k - 1) - SPLIT_BELOW || settings.maze >= 4))) continue;
                List<Floor> span = new ArrayList<Floor>();
                boolean ok = true;
                for (int q = 0; q < floors && ok; q++) {
                    if (q == k) continue;
                    float low = q >= floors - 1 ? -1e9f : walk(q) - SPLIT_BELOW, high = q <= 0 ? 1e9f : walk(q - 1) - SPLIT_BELOW;
                    if (p.low >= high - 0.01f || p.high <= low + 0.01f) continue;
                    span.add(floor[q]);
                    ok = free(floor[q], i, j, PIECE_CELLS, PIECE_CELLS);
                }
                if (!ok) continue;
                p.type = GenTile.TileTypes.intersection;
                System.arraycopy(p.exits, 0, p.used, 0, 4);
                addRoom(f, i, j, PIECE_CELLS, PIECE_CELLS, PIECE);   // its set (none) is added with the floor's other rooms'
                for (int b = j; b < j + PIECE_CELLS; b++) for (int a = i; a < i + PIECE_CELLS; a++) f.cell[at(a, b)] = 4;
                f.pieces.add(p);
                for (Floor g : span) {
                    for (int b = j; b < j + PIECE_CELLS; b++) for (int a = i; a < i + PIECE_CELLS; a++) g.cell[at(a, b)] = 5;
                    g.given.add(new int[] {p.x, p.y});
                }
                last = kind;
                want--;
            }
        }
    }

    /**
     * One of our caverns, as the maze has it: a chasm's or a sinkhole's roof kept under the floor above (they reach down
     * only, so the floor above keeps its place); a vault's is not.
     */
    static Level cavern(String name, GenTile tile, Pit.Band band) {
        Level made = PitCaverns.make(name, tile, band);
        if (made == null || PitCaverns.VAULT.equals(PitCaverns.kind(name))) return made;
        float roof = -0.5f + DROP - SPLIT_BELOW - 0.05f;   // in the cavern's own heights, its ground at -0.5
        for (Tile t : made.tiles) if (t != null && !t.blockMotion && !t.renderSolid) Pit.clampTile(t, -1e9f, roof);
        return made;
    }

    /**
     * Whether a piece of the map that a cavern at (x, y) would be in has stairs or a well going the way the cavern reaches
     * (down, up). Such a piece is drawn between the cavern's heights, so from the next floor its copy of the stairs or the
     * well (the same squares, walled in this floor's stone) would be drawn over that floor's own.
     */
    private boolean sharesPiece(int k, int x, int y, boolean down, boolean up) {
        for (int y0 = y / 17 * 17; y0 < y + PIECE_WIDE; y0 += 17) {
            for (int x0 = x / 17 * 17; x0 < x + PIECE_WIDE; x0 += 17) {
                for (int b = y0; b < y0 + 17; b++) {
                    for (int a = x0; a < x0 + 17; a++) {
                        if (down && (stairs[k].tread(a, b) >= 0 || hole(k, a, b))) return true;
                        if (up && (stairs[k - 1].tread(a, b) >= 0 || hole(k - 1, a, b))) return true;
                    }
                }
            }
        }
        return false;
    }

    private void layPieces(Floor f, int want, Random r) {
        for (int tries = 0; tries < 400 && want > 0; tries++) {
            Piece p = new Piece();
            p.i = r.nextInt(n - PIECE_CELLS + 1);
            p.j = r.nextInt(n - PIECE_CELLS + 1);
            if (!free(f, p.i, p.j, PIECE_CELLS, PIECE_CELLS)) continue;
            boolean[] can = new boolean[4];
            for (int s = 0; s < 4; s++) {
                int[] c = outside(p, s);
                can[s] = c != null && f.cell[c[0]] == 0 && f.cell[c[1]] == 0;
            }
            // Any of the game's kinds of room whose ways in, turned some way, are all on sides there is ground by.
            List<GenTile> fit = new ArrayList<GenTile>();
            for (GenTile.TileTypes type : GenTile.TileTypes.values()) {
                for (int turn = 0; turn < 4 && MazePieces.folder(type) != null; turn++) {
                    GenTile g = new GenTile(type, turn, 0);
                    if (g.exitTop && !can[0] || g.exitRight && !can[1] || g.exitBottom && !can[2] || g.exitLeft && !can[3]) continue;
                    fit.add(g);
                }
            }
            if (fit.isEmpty()) continue;
            GenTile g = fit.get(r.nextInt(fit.size()));
            p.type = g.type;
            p.turn = g.rot;
            p.used[0] = g.exitTop;
            p.used[1] = g.exitRight;
            p.used[2] = g.exitBottom;
            p.used[3] = g.exitLeft;
            p.x = square(p.i);
            p.y = square(p.j);
            addRoom(f, p.i, p.j, PIECE_CELLS, PIECE_CELLS, PIECE);
            for (int j = p.j; j < p.j + PIECE_CELLS; j++) for (int i = p.i; i < p.i + PIECE_CELLS; i++) f.cell[at(i, j)] = 4;
            f.sets.add(null);
            f.pieces.add(p);
            want--;
        }
    }

    /** The two cells outside the middle of a piece's side, or null if they are off the floor. */
    private int[] outside(Piece p, int side) {
        int i = side == 1 ? p.i + PIECE_CELLS : side == 3 ? p.i - 1 : p.i + 2, j = side == 0 ? p.j - 1 : side == 2 ? p.j + PIECE_CELLS : p.j + 2;
        int di = side == 0 || side == 2 ? 1 : 0, dj = 1 - di;
        return inside(i, j) && inside(i + di, j + dj) ? new int[] {at(i, j), at(i + di, j + dj)} : null;
    }

    /** Opens the game's rooms onto the passages outside their ways in; one with none left is filled in by MazeShape. */
    private void joinPieces(Floor f) {
        for (Piece p : f.pieces) {
            for (int s = 0; s < 4; s++) {
                if (!p.used[s]) continue;
                int[] c = outside(p, s);
                if (f.cell[c[0]] != 1 || f.cell[c[1]] != 1 || f.far[c[0]] < 0 || f.far[c[1]] < 0) {
                    p.used[s] = false;
                    continue;
                }
                int[] across = s == 0 || s == 2 ? new int[] {1, 0} : new int[] {0, 1};
                if (!joined(f, c[0], across)) join(f, c[0], across);
                join(f, c[0], new int[] {-SIDES[s][0], -SIDES[s][1]});
            }
        }
    }

    /** Whether a cell must stay as it is: where stairs come or go, where the player comes on, or outside a piece's way in. */
    boolean kept(Floor f, int c) {
        if (c == f.in || stairEnd(f, c)) return true;
        for (Crossover x : f.overs) {
            if (x.start && c == at(x.ci(-3), x.cj(-3)) || x.end && c == at(x.ci(x.span + 2), x.cj(x.span + 2))) return true;
            if (x.kind == Crossover.WEAVE && (c == at(x.si(-1), x.sj(-1)) || c == at(x.si(1), x.sj(1)))) return true;
        }
        for (Piece p : f.pieces) {
            for (int s = 0; s < 4; s++) {
                int[] o = p.used[s] ? outside(p, s) : null;
                if (o != null && (o[0] == c || o[1] == c)) return true;
            }
        }
        return false;
    }

    private void deadEnds(Floor f, Random r) {
        float open = settings.tangle == 0 ? 0.15f : settings.tangle == 1 ? 0.35f : 0.6f, fill = settings.tangle == 0 ? 0.4f : 0.6f;
        List<Integer> ends = new ArrayList<Integer>();
        for (int c = 0; c < n * n; c++) if (f.cell[c] == 1 && ways(f, c) == 1 && !kept(f, c)) ends.add(c);
        f.deadEnds = ends.size();
        java.util.Collections.shuffle(ends, r);
        int closets = Math.max(3, n / 4);
        for (int c : ends) {
            if (f.cell[c] != 1 || ways(f, c) != 1) continue;
            float pick = r.nextFloat();
            if (pick < open) {
                int[] far = distances(f, c), best = null;
                int most = 7;
                for (int[] d : DIRS) {
                    int i = c % n + d[0], j = c / n + d[1];
                    if (!inside(i, j) || f.cell[at(i, j)] != 1 && f.cell[at(i, j)] != 2 || joined(f, c, d) || far[at(i, j)] <= most || barred(f, c, d)) continue;
                    most = far[at(i, j)];
                    best = d;
                }
                if (best != null) {
                    join(f, c, best);
                    f.opened++;
                    continue;
                }
            }
            if (closets > 0 && pick > open + (1f - open) * fill) {
                closets--;
                f.closets++;
                f.room[c] = f.rooms.size();
                f.cell[c] = 2;
                f.rooms.add(new int[] {c % n, c / n, 1, 1, CLOSET, MazeShape.RECT});
                f.sets.add("closet");
                for (int[] d : DIRS) if (joined(f, c, d)) join(f, c, d);   // its one way on is a room's way in now
                continue;
            }
            int end = c;
            while (f.cell[end] == 1 && ways(f, end) == 1 && !kept(f, end)) {
                int next = end;
                for (int[] d : DIRS) {
                    if (!joined(f, end, d)) continue;
                    next = at(end % n + d[0], end / n + d[1]);
                    int from = d[0] + d[1] > 0 ? end : next;
                    if (d[0] != 0) f.east[from] = f.eastDoor[from] = false;
                    else f.south[from] = f.southDoor[from] = false;
                    break;
                }
                f.cell[end] = 0;
                f.pruned++;
                end = next;
            }
        }
    }

    /** Whether a room can go there: on rock, a cell clear of any other room, and not on any stairs' ends. */
    private boolean free(Floor f, int i0, int j0, int w, int d) {
        for (int j = j0 - 1; j <= j0 + d; j++) {
            for (int i = i0 - 1; i <= i0 + w; i++) {
                boolean in = i >= i0 && i < i0 + w && j >= j0 && j < j0 + d;
                if (!inside(i, j)) {
                    if (in) return false;
                    continue;
                }
                int c = at(i, j);
                if (f.room[c] >= 0 || in && (f.cell[c] != 0 || stairEnd(f, c))) return false;
            }
        }
        return true;
    }

    private void addRoom(Floor f, int i0, int j0, int w, int d, int what) {
        for (int j = j0; j < j0 + d; j++) {
            for (int i = i0; i < i0 + w; i++) {
                int c = at(i, j);
                f.room[c] = f.rooms.size();
                f.cell[c] = 2;
                if (i + 1 < i0 + w) f.east[c] = true;
                if (j + 1 < j0 + d) f.south[c] = true;
            }
        }
        f.rooms.add(new int[] {i0, j0, w, d, what, 0});
    }

    private void layWells(Random r) {
        if (settings.wells == 0) return;
        // Few: a run of two holes, then two floors with none. Many: a new run as soon as the last has landed.
        int gap = settings.wells == 1 ? 2 : 0;
        for (int k = settings.wells == 1 && floors > 3 ? 1 : 0; k + 1 < floors; k += 2 + gap) {
            int holes = Math.min(2, floors - 1 - k);
            for (int tries = 0; tries < 80; tries++) {
                int i = r.nextInt(n - 3), j = r.nextInt(n - 3);
                boolean ok = true;
                for (int q = k; q <= k + holes; q++) ok &= free(floor[q], i, j, 4, 4);
                if (!ok) continue;
                for (int q = k; q <= k + holes; q++) addRoom(floor[q], i, j, 4, 4, WELL);
                for (int h = 0; h < holes; h++) {
                    Well w = new Well();
                    w.upper = k + h;
                    w.x = square(i) + 5;
                    w.y = square(j) + 5;
                    w.reach = 2 - h;
                    wells.add(w);
                }
                break;
            }
        }
    }

    static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private boolean layStair(int k, Random r) {
        Floor up = floor[k], down = floor[k + 1];
        Stair best = null;
        int bestFar = -1, found = 0;
        for (int tries = 0; tries < 900 && found < 12; tries++) {
            Stair s = new Stair();
            int[] d = DIRS[r.nextInt(4)];
            s.upper = k;
            s.dx = d[0];
            s.dy = d[1];
            s.i = r.nextInt(n);
            s.j = r.nextInt(n);
            int hi = s.i - s.dx, hj = s.j - s.dy, fi = s.i + RUN * s.dx, fj = s.j + RUN * s.dy;
            if (!inside(hi, hj) || !inside(fi, fj)) continue;
            s.head = at(hi, hj);
            s.foot = at(fi, fj);
            // Rock on both floors all along it, and its ends in no room and not where the last flight lands.
            boolean ok = up.cell[s.head] == 0 && down.cell[s.foot] == 0 && s.head != up.in;
            for (int c = 0; c < RUN && ok; c++) {
                int q = at(s.i + c * s.dx, s.j + c * s.dy);
                ok = up.cell[q] == 0 && down.cell[q] == 0 && q != up.in;
            }
            if (!ok) continue;
            found++;
            int far = Math.abs(hi - up.in % n) + Math.abs(hj - up.in / n);
            if (far > bestFar) {
                bestFar = far;
                best = s;
            }
        }
        if (best == null) return false;
        for (int c = 0; c < RUN; c++) {
            int q = at(best.i + c * best.dx, best.j + c * best.dy);
            up.cell[q] = 3;
            down.cell[q] = 3;
        }
        stairs[k] = best;
        down.in = best.foot;
        return true;
    }

    /** Joins the cells of a floor into a maze from its way in, then opens some dead ends; measures how far each cell is. */
    private void carve(Floor f, Random r) {
        float newest = settings.tangle == 0 ? 0.97f : settings.tangle == 1 ? 0.8f : 0.55f;
        float open = settings.tangle == 0 ? 0.12f : settings.tangle == 1 ? 0.4f : 0.75f;
        boolean[] in = new boolean[n * n];
        List<Integer> live = new ArrayList<Integer>();
        take(f, f.in, in, live);
        while (!live.isEmpty()) {
            int pick = r.nextFloat() < newest ? live.size() - 1 : r.nextInt(live.size());
            int c = live.get(pick);
            List<int[]> next = new ArrayList<int[]>();
            for (int[] d : DIRS) {
                int i = c % n + d[0], j = c / n + d[1];
                int to = f.overs.isEmpty() ? -1 : through(f, c, d);
                if (to >= 0) {
                    if (!in[to] && f.cell[to] < 3) next.add(d);
                } else if (inside(i, j) && !in[at(i, j)] && f.cell[at(i, j)] < 3 && (f.overs.isEmpty() || !barred(f, c, d))) next.add(d);
            }
            if (next.isEmpty()) {
                live.remove(pick);
                continue;
            }
            int[] d = next.get(r.nextInt(next.size()));
            int to = f.overs.isEmpty() ? -1 : through(f, c, d);
            if (to >= 0) {
                openThrough(f, c, d);
                take(f, to, in, live);
                continue;
            }
            join(f, c, d);
            take(f, at(c % n + d[0], c / n + d[1]), in, live);
        }
        if (settings.maze >= 2) return;
        // Dead ends, from a list made before any is opened.
        List<Integer> ends = new ArrayList<Integer>();
        for (int c = 0; c < n * n; c++) if (f.cell[c] == 1 && ways(f, c) == 1 && !stairEnd(f, c)) ends.add(c);
        f.deadEnds = ends.size();
        for (int c : ends) {
            if (r.nextFloat() >= open) continue;
            List<int[]> next = new ArrayList<int[]>();
            for (int[] d : DIRS) {
                int i = c % n + d[0], j = c / n + d[1];
                if (inside(i, j) && in[at(i, j)] && f.cell[at(i, j)] != 3 && !joined(f, c, d)) next.add(d);
            }
            if (next.isEmpty()) continue;
            join(f, c, next.get(r.nextInt(next.size())));
            f.opened++;
        }
        measure(f);
    }

    /** How far each cell is from where the player comes onto the floor. */
    private void measure(Floor f) {
        f.far = distances(f, f.in);
    }

    private int[] distances(Floor f, int from) {
        int[] far = new int[n * n];
        java.util.Arrays.fill(far, -1);
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        far[from] = 0;
        todo.add(from);
        while (!todo.isEmpty()) {
            int c = todo.poll();
            for (int[] d : DIRS) {
                if (!joined(f, c, d)) continue;
                int to = at(c % n + d[0], c / n + d[1]);
                if (far[to] >= 0 && far[to] <= far[c] + 1) continue;
                far[to] = far[c] + 1;
                todo.add(to);
            }
            // Through a crossing: over its run (six cells' walk), or under its deck (two).
            for (Crossover x : f.overs) {
                int p = at(x.ci(x.fromT()), x.cj(x.fromT())), q = at(x.ci(x.toT()), x.cj(x.toT()));
                int ends = !x.through() ? -1 : c == p ? q : c == q ? p : -1;
                int sides = x.kind != Crossover.WEAVE ? -1 : c == at(x.si(-1), x.sj(-1)) ? at(x.si(1), x.sj(1)) : c == at(x.si(1), x.sj(1)) ? at(x.si(-1), x.sj(-1)) : -1;
                int[][] ways = {{x.over ? ends : -1, x.walk()}, {x.under ? sides : -1, 2}};
                for (int[] w : ways) {
                    if (w[0] < 0 || far[w[0]] >= 0 && far[w[0]] <= far[c] + w[1]) continue;
                    far[w[0]] = far[c] + w[1];
                    todo.add(w[0]);
                }
            }
        }
        return far;
    }

    /** A cell joined to the maze: with it, if it is in a room, the whole room. */
    private void take(Floor f, int c, boolean[] in, List<Integer> live) {
        if (f.room[c] < 0) {
            f.cell[c] = 1;
            in[c] = true;
            live.add(c);
            return;
        }
        int[] q = f.rooms.get(f.room[c]);
        for (int j = q[1]; j < q[1] + q[3]; j++) {
            for (int i = q[0]; i < q[0] + q[2]; i++) {
                in[at(i, j)] = true;
                // Passages go on from a few of the room's cells, not from every one: else it has a way in at each.
                if ((i + j * 2) % 5 == 0) live.add(0, at(i, j));
            }
        }
        live.add(c);
    }

    /** Whether a cell is where a flight of stairs leaves the floor or comes onto it. */
    private boolean stairEnd(Floor f, int c) {
        return f.index > 0 && stairs[f.index - 1] != null && stairs[f.index - 1].foot == c
                || f.index + 1 < floors && stairs[f.index] != null && stairs[f.index].head == c;
    }

    private void join(Floor f, int c, int[] d) {
        int to = at(c % n + d[0], c / n + d[1]), from = d[0] + d[1] > 0 ? c : to;
        boolean door = f.room[c] != f.room[to];
        if (d[0] != 0) {
            f.east[from] = true;
            f.eastDoor[from] = door;
        } else {
            f.south[from] = true;
            f.southDoor[from] = door;
        }
    }

    boolean joined(Floor f, int c, int[] d) {
        int i = c % n + d[0], j = c / n + d[1];
        if (!inside(i, j)) return false;
        int from = d[0] + d[1] > 0 ? c : at(i, j);
        return d[0] != 0 ? f.east[from] : f.south[from];
    }

    int ways(Floor f, int c) {
        int w = 0;
        for (int[] d : DIRS) if (joined(f, c, d)) w++;
        return f.overs.isEmpty() ? w : w + throughs(f, c);
    }

    /** Whether floor k has a hole at a local square. */
    boolean hole(int k, int x, int y) {
        for (Well w : wells) if (w.upper == k && Math.abs(x - w.x) <= w.reach && Math.abs(y - w.y) <= w.reach) return true;
        return false;
    }

    /** What a local square of a floor is, treads and holes apart: 0 rock, 1 passage, 2 room, 3 a room's way in. */
    int kind(Floor f, int x, int y) {
        return f.shape == null ? base(f, x, y) : f.shape.kindAt(x, y);
    }

    /** The cell a local square is in, with the wall after it; -1 off the grid. */
    int cellAt(int x, int y) {
        int i = Math.floorDiv(x - EDGE, PITCH), j = Math.floorDiv(y - EDGE, PITCH);
        return inside(i, j) ? at(i, j) : -1;
    }

    boolean onStairs(int k, int x, int y) {
        for (int s = Math.max(0, k - 1); s <= k && s + 1 < floors; s++) if (stairs[s].tread(x, y) >= 0) return true;
        return false;
    }

    /** The same by the cells alone, before the squares are shaped. */
    int base(Floor f, int x, int y) {
        // The square between a flight's end and the cell it comes from or to.
        for (int s = Math.max(0, f.index - 1); s <= f.index && s + 1 < floors; s++) {
            Stair t = stairs[s];
            int c = s == f.index ? t.head : t.foot;
            int wi = s == f.index ? t.dx : -t.dx, wj = s == f.index ? t.dy : -t.dy;   // from the cell towards the stairs
            int ax = square(c % n), ay = square(c / n);
            if (wi != 0 && x == (wi > 0 ? ax + 2 : ax - 1) && y >= ay && y <= ay + 1) return 1;
            if (wj != 0 && y == (wj > 0 ? ay + 2 : ay - 1) && x >= ax && x <= ax + 1) return 1;
        }
        // A crossing: its ramps and its lower passage are passage; the deck's ends, over the lower passage's walls, rock.
        for (Crossover o : f.overs) {
            int a = o.along(x, y), b = o.across(x, y);
            if (o.inRoom(a)) continue;   // a bridge's or a gallery's squares in its room are the room's, shaped later
            if (o.ramp(a, b) || o.lower(a, b)) return 1;
            if (o.upper(a, b)) return 0;
        }
        int i = Math.floorDiv(x - EDGE, PITCH), j = Math.floorDiv(y - EDGE, PITCH);
        int px = Math.floorMod(x - EDGE, PITCH), py = Math.floorMod(y - EDGE, PITCH);
        if (!inside(i, j)) return 0;
        int c = at(i, j);
        if (f.far[c] < 0) return 0;
        // The game's rooms have ways in of their own (MazeShape.pieceDoors).
        if (f.cell[c] == 4 || px == 2 && py < 2 && f.east[c] && f.cell[c + 1] == 4 || py == 2 && px < 2 && f.south[c] && f.cell[c + n] == 4) return 0;
        int own = f.room[c] >= 0 ? 2 : 1;
        if (px < 2 && py < 2) return own;
        if (py < 2) return !f.east[c] ? 0 : !f.eastDoor[c] ? own : py == 0 ? 3 : 0;
        if (px < 2) return !f.south[c] ? 0 : !f.southDoor[c] ? own : px == 0 ? 3 : 0;
        // Where four walls meet: open only inside a room.
        return own == 2 && inside(i + 1, j + 1) && f.room[at(i + 1, j + 1)] == f.room[c] ? 2 : 0;
    }

    private float roofOf(int k, int x, int y) {
        int kind = kind(floor[k], x, y);
        return walk(k) + (kind == 2 ? ROOM : kind == 3 ? DOORWAY : PASSAGE);
    }

    // ------------------------------------------------------------------------------------------------ the level

    static Maze build(Settings settings) throws Exception {
        long began = System.nanoTime();
        Main.log("making a maze of " + settings.floors + " floors with seed " + settings.seed);
        Maze m = plan(settings);
        m.make();
        for (Floor f : m.floor) {
            Main.log(String.format(Locale.ROOT, "floor %s: %s, %d rooms, %d dead ends (%d opened), the way down %s cells from the way in, %d monsters, %d items, %d lights",
                    Layout.name(f.index), f.theme, f.rooms.size(), f.deadEnds, f.opened,
                    f.index + 1 < m.floors ? "" + f.far[m.stairs[f.index].head] : "no", f.monsters, f.items, f.lights));
            if (f.shape != null) Main.log("floor " + Layout.name(f.index) + ": " + m.describe(f));
            for (Piece p : f.pieces) {
                if (p.cavern == null) continue;
                String figures = PitCaverns.FIGURES.get(p.cavern);
                Main.log(String.format(Locale.ROOT, "floor %s: the cavern %s at %d,%d, %s, from %.2f to %.2f%s", Layout.name(f.index), p.cavern, p.x, p.y,
                        p.ways == 0 ? "no way in, so rock" : p.ways + " ways in", p.low, p.high, figures == null ? "" : " (" + figures + ")"));
            }
            if (!f.given.isEmpty()) Main.log("floor " + Layout.name(f.index) + ": " + f.given.size() + " places given up to caverns on other floors");
            for (Crossover o : f.overs) {
                Main.log(String.format(Locale.ROOT, "floor %s: %s at cell %d,%d running %s, its middle at square %d,%d, its deck %d to %d along", Layout.name(f.index),
                        o.name(), o.i, o.j, o.dx != 0 ? "east" : "south", square(o.i), square(o.j), o.deckLo, o.deckHi));
            }
        }
        if (m.settings.maze >= 4) Main.log("the maze's floors are two parts each: " + m.decks + " squares of deck, " + m.upperLights + " lights copied into the upper parts"
                + (m.settings.maze >= 5 ? ", " + m.caches + " things put on galleries" : ""));
        Main.log("the maze is " + m.level.width + " by " + m.level.height + " squares, " + m.wells.size() + " holes in wells; made in "
                + (System.nanoTime() - began) / 1000000L + " ms");
        Main.log(m.layout.goal.toString());
        return m;
    }

    private String describe(Floor f) {
        StringBuilder rooms = new StringBuilder(), pieces = new StringBuilder();
        for (String set : f.sets) if (set != null && !set.equals("closet")) rooms.append(rooms.length() > 0 ? ", " : "").append(set);
        for (Piece p : f.pieces) if (p.name != null) pieces.append(pieces.length() > 0 ? ", " : "").append(p.type).append(' ').append(p.name).append(" at ").append(p.x).append(',').append(p.y);
        MazeShape s = f.shape;
        return "rooms " + rooms + "; the game's " + pieces + "; " + f.closets + " closets, " + f.pruned + " cells filled in, " + s.halls + " grand halls, " + s.squeezes + " squeezes, "
                + s.humps + " humps, " + s.dips + " dips, " + s.ribbed + " ribbed, " + s.niches.size() + " niches, " + s.slits + " slits, " + s.closed + " squares closed, " + f.props + " props";
    }

    private void make() throws Exception {
        Dungeon.seedAll(Dungeon.mix(seed, 999, 0));
        List<Level> templates = settings.templates(false);
        int cols = Pit.columns(floors, Math.min(5, Dungeon.MAX_ROW / part)), rows = (floors + cols - 1) / cols;
        int bigW = cols * part, bigH = rows * part;
        int[] slotOf = Pit.placeParts(floors, cols);
        // Laid the fourth way, each floor is two parts: the upper ones below the lower ones in the map (Settings.maze 4).
        boolean two = settings.maze >= 4;
        int parts = two ? 2 * floors : floors;
        int[] ox = new int[parts], oy = new int[parts], width = new int[parts], depth = new int[parts];
        float[] split = new float[Math.max(0, parts - 1)], cross = new float[Math.max(0, parts - 1)];
        Goal goal = new Goal();
        goal.depths = new int[parts];
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            f.template = templates.get(k);
            f.theme = f.template.theme;
            f.band = Pit.band(f.theme);
            int p = partOf(k);
            goal.depths[p] = f.template.dungeonLevel;
            ox[p] = (slotOf[k] % cols) * part;
            oy[p] = (slotOf[k] / cols) * part;
            width[p] = part;
            depth[p] = part;
            if (two) {
                int u = upperOf(k);
                goal.depths[u] = goal.depths[p];
                ox[u] = ox[p];
                oy[u] = oy[p] + bigH;
                width[u] = depth[u] = part;
                split[u] = walk(k) + SPLIT_UP;
                cross[u] = walk(k) + CROSS_UP;
                if (k + 1 < floors) {
                    split[p] = walk(k) - SPLIT_BELOW;
                    cross[p] = walk(k) - CROSS_DOWN;
                }
            } else if (k + 1 < floors) {
                split[k] = walk(k) - SPLIT_BELOW;
                cross[k] = walk(k) - CROSS_BELOW;
            }
        }
        layout = new Layout(ox, oy, width, depth, split, cross);
        List<Dungeon.Link> holes = new ArrayList<Dungeon.Link>();
        List<int[]> links = new ArrayList<int[]>();
        for (Stair s : stairs) {
            int[] q = s.squares();
            links.add(new int[] {partOf(s.upper), q[0], q[1], q[2], q[3]});
        }
        for (Well w : wells) {
            Dungeon.Link l = new Dungeon.Link();
            l.upper = partOf(w.upper);
            l.x = w.x - w.reach;
            l.y = w.y - w.reach;
            l.w = l.d = 2 * w.reach + 1;
            l.upperFloor = walk(w.upper);
            l.lowerFloor = walk(w.upper + 1);
            holes.add(l);
            links.add(new int[] {l.upper, l.x, l.y, l.w, l.d});
        }
        int[][] t = new int[5][links.size()];
        for (int i = 0; i < links.size(); i++) for (int q = 0; q < 5; q++) t[q][i] = links.get(i)[q];
        layout.withLinks(t[0], t[1], t[2], t[3], t[4]);
        if (two) {
            boolean[] same = new boolean[parts - 1];
            for (int k = 0; k < floors; k++) same[upperOf(k)] = true;
            layout.withStoreys(same);
        }
        layout.kind = Settings.MAZE;
        layout.seed = seed;
        layout.settings = settings;
        layout.goal = goal;
        layout.pieceBands = cavernBands();
        float dim = 0.09f * settings.light;
        layout.ambient = new float[] {dim, dim * 0.95f, dim * 1.1f};

        level = Finishing.blank(bigW, two ? 2 * bigH : bigH);
        for (int k = 0; k < floors; k++) {
            Loading.floor("Digging", k, floors);
            int p = partOf(k);
            Level w = finish(floor[k], ox[p], oy[p], bigW, bigH, goal);
            for (int y = oy[p]; y < oy[p] + part; y++) {
                for (int x = ox[p]; x < ox[p] + part; x++) {
                    Tile tile = w.getTileOrNull(x, y);
                    if (tile != null) level.setTile(x, y, tile);
                }
            }
            level.entities.addAll(w.entities);
            level.non_collidable_entities.addAll(w.non_collidable_entities);
            level.static_entities.addAll(w.static_entities);
        }
        Level top = floor[0].template;
        level.levelName = NAME;
        level.theme = top.theme;
        level.dungeonLevel = top.dungeonLevel;
        level.darkness = top.darkness;
        level.fogColor.set(0.03f, 0.03f, 0.04f, 1f);
        level.fogStart = 8f;
        level.fogEnd = 30f;
        level.viewDistance = 32f;
        level.skyLightColor.set(top.skyLightColor);
        level.shadowColor.set(top.shadowColor);
        level.music = top.music;
        level.actionMusic = top.actionMusic;
        level.ambientSound = top.ambientSound;
        level.ambientSoundVolume = top.ambientSoundVolume;
        level.spawnMonsters = false;
        level.spawnEncounterDuringChase = false;
        // Lamps near a flight of stairs or a well light both floors' parts of it, so nothing held changes at a crossing.
        List<Dungeon.Link> open = new ArrayList<Dungeon.Link>(holes);
        for (Stair s : stairs) {
            int[] q = s.squares();
            Dungeon.Link l = new Dungeon.Link();
            l.upper = partOf(s.upper);
            l.x = q[0];
            l.y = q[1];
            l.w = q[2];
            l.d = q[3];
            l.upperFloor = walk(s.upper);
            l.lowerFloor = walk(s.upper + 1);
            open.add(l);
        }
        // A link joins floor k's lower part to floor k + 1's, two parts on when each floor is two.
        java.util.function.IntUnaryOperator below = two ? q -> q + 2 : q -> q + 1;
        Dungeon.shareLight(level, layout, open, below);
        Dungeon.lightShafts(level, layout, holes, below);
        lightStairs();
        if (two) upperParts();
    }

    /** Lights in the upper parts, copied from the lower ones, decks laid, and things lifted onto galleries (for the dev server). */
    int upperLights, decks, caches;

    /**
     * Settings.maze 4: each floor's upper part, a copy of its lower part's squares (but for a cavern's, drawn whole from
     * the lower part) with the crossings' decks laid in it, and lit by copies of the lower part's lights (as plain lights:
     * a torch's flame stays where it is). So a square seen in either part is the same square, lit alike, and the walls of a
     * room cut at the parts' split meet without a seam. Nothing is put in it but lights: what stands and moves is put in
     * the lower part, and Things moves it across when it climbs a ramp.
     */
    private void upperParts() {
        for (int k = 0; k < floors; k++) {
            int p = partOf(k), u = upperOf(k);
            int px = layout.originX[p], py = layout.originY[p], ux = layout.originX[u], uy = layout.originY[u];
            for (int y = 0; y < part; y++) {
                for (int x = 0; x < part; x++) {
                    Tile t = level.getTileOrNull(px + x, py + y);
                    if (t == null || layout.pieceBand(p, px + x + 0.5f, py + y + 0.5f) >= 0) continue;
                    level.setTile(ux + x, uy + y, Tile.copy(t));
                }
            }
            for (Crossover o : floor[k].overs) {
                for (int b = 0; b <= 1; b++) {
                    for (int a = o.deckLo; a <= o.deckHi; a++) {
                        int x = o.x(a, b), y = o.y(a, b);
                        level.setTile(ux + x, uy + y, deckTile(k, x, y));
                        decks++;
                    }
                }
                int[] c = o.cache();
                if (c == null) continue;
                Tile under = level.getTileOrNull(px + c[0], py + c[1]);
                float below = under == null ? walk(k) : under.floorHeight;
                for (Array<Entity> list : Dungeon.lists(level)) {
                    for (int e = 0; e < list.size; e++) {
                        Entity thing = list.get(e);
                        if (!(thing instanceof Item) || (int) Math.floor(thing.x) != px + c[0] || (int) Math.floor(thing.y) != py + c[1]) continue;
                        thing.x += ux - px;
                        thing.y += uy - py;
                        thing.z += walk(k) + DECK - below;
                        caches++;
                    }
                }
            }
        }
        List<Entity> copies = new ArrayList<Entity>();
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (!(e instanceof Light)) continue;
                int p = layout.floorAt(e.x, e.y);
                if (p < 0 || p % 2 == 0) continue;
                Light l = (Light) e;
                Light copy = new Light(l.x + layout.shiftX(p, p - 1), l.y + layout.shiftY(p, p - 1), l.z, new Color(l.lightColor), l.range, l.lightFullHeight, l.shadowTiles);
                copy.invertLight = l.invertLight;
                copy.on = l.on;
                copy.isActive = l.isActive;
                copies.add(copy);
            }
        }
        for (Entity copy : copies) level.non_collidable_entities.add(copy);
        upperLights = copies.size();
    }

    /** A crossing's deck: walked at DECK, under a roof as high as the upper part goes, laid with the floor's own stone. */
    private Tile deckTile(int k, int x, int y) {
        Floor f = floor[k];
        int pick = (int) ((Dungeon.mix(seed, 70, x + y * part) >> 5) & 0x7fffffff);
        String ground = MazeSets.skin(f, MazeSets.INLAY), roofSkin = MazeSets.skin(f, MazeSets.ROOF), wall = MazeSets.skin(f, MazeSets.WALL);
        Tile t = new Tile();
        t.floorHeight = walk(k) + DECK;
        t.ceilHeight = walk(k) + MazeShape.TOP - 0.05f;
        t.floorTex = MazeSets.one(ground, pick);
        t.floorTexAtlas = MazeSets.atlas(ground);
        t.ceilTex = MazeSets.one(roofSkin, pick);
        t.ceilTexAtlas = MazeSets.atlas(roofSkin);
        t.wallTex = t.wallBottomTex = MazeSets.one(wall, pick);
        t.wallTexAtlas = t.wallBottomTexAtlas = MazeSets.atlas(wall);
        return t;
    }

    /**
     * Each piece of the map that a cavern (one with a way in) is in, drawn between the cavern's heights as well as its
     * floor's: four numbers each, as Layout.pieceBands. A piece of the map with two caverns in it has the heights of both.
     */
    private float[] cavernBands() {
        List<float[]> rooms = new ArrayList<float[]>();
        for (Floor f : floor) for (Piece p : f.pieces) if (p.cavern != null && p.ways > 0) rooms.add(new float[] {partOf(f.index), p.x, p.y, PIECE_WIDE, p.low, p.high});
        return layout.bandsOf(rooms);
    }

    /** Where the player starts: in the middle of the start's room, looking into the maze. */
    float startPlaceX() {
        return square(startX + 1) + 1f;
    }

    float startPlaceY() {
        return square(startY + 1) + 1f;
    }

    /** The square of floor k at a local place: rock, the maze, a tread or a well, the same from either floor it joins. */
    private Tile tile(int k, int x, int y) {
        for (int s = Math.max(0, k - 1); s <= k && s + 1 < floors; s++) {
            int tread = stairs[s].tread(x, y);
            if (tread < 0) continue;
            float h = stairs[s].height(tread);
            // Its stone is the floor above's all the way down; its roof comes down with it.
            Pit.Band b = floor[s].band;
            Tile t = painted(b, b, b, h, Math.min(walk(s) + PASSAGE, h + 2.2f), x, y);
            t.floorTex = b.wall2;
            t.floorTexAtlas = b.atlasWall;
            return t;
        }
        Floor f = floor[k];
        if (f.shape != null) return shaped(k, x, y);
        if (kind(f, x, y) == 0) {
            Tile t = Tile.NewSolidTile();
            // Rooms are walled in the theme's other stone, so a room shows as one from the passage.
            boolean room = false;
            for (int b = -1; b <= 1; b++) for (int a = -1; a <= 1; a++) room |= kind(f, x + a, y + b) == 2;
            t.wallTex = room ? f.band.wall2 : f.band.wall;
            t.wallTexAtlas = f.band.atlasWall;
            return t;
        }
        int low = k, high = k;
        while (low + 1 < floors && hole(low, x, y)) low++;
        while (high > 0 && hole(high - 1, x, y)) high--;
        Tile t = painted(floor[low].band, f.band, floor[high].band, walk(low), roofOf(high, x, y), x, y);
        if (kind(f, x, y) >= 2) t.wallTex = t.wallBottomTex = f.band.wall2;   // over a room's way in, the room's stone
        return t;
    }

    /** A square of a shaped floor: its heights and paving by what it is, its walls by what is beside it. */
    private Tile shaped(int k, int x, int y) {
        Floor f = floor[k];
        MazeShape s = f.shape;
        int i = s.at(x, y), pick = (int) ((Dungeon.mix(seed, 70, x + y * part) >> 5) & 0x7fffffff);
        int kind = s.kind[i];
        if (kind == MazeShape.ROCK || kind == MazeShape.PIECE) {
            int room = -1;
            for (int b = -1; b <= 1; b++) for (int a = -1; a <= 1; a++) if (s.kindAt(x + a, y + b) == MazeShape.ROOM) room = Math.max(room, s.room[s.at(x + a, y + b)]);
            String wall = room >= 0 ? MazeSets.wallOf(f, f.sets.get(room)) : MazeSets.skin(f, MazeSets.WALL);
            Tile t = Tile.NewSolidTile();
            t.wallTex = MazeSets.one(wall, pick);
            t.wallTexAtlas = MazeSets.atlas(wall);
            return t;
        }
        int low = k, high = k;
        while (low + 1 < floors && hole(low, x, y)) low++;
        while (high > 0 && hole(high - 1, x, y)) high--;
        boolean shared = low != high;
        String set = s.room[i] >= 0 ? f.sets.get(s.room[i]) : null;
        String floorSkin = shared || kind != MazeShape.ROOM ? MazeSets.skin(floor[low], shared ? MazeSets.ROOM_FLOOR : MazeSets.FLOOR) : MazeSets.floorOf(f, set);
        if (!shared) {
            switch (s.look[i]) {
                case MazeShape.INLAY: floorSkin = MazeSets.skin(f, MazeSets.INLAY); break;
                case MazeShape.WATER: floorSkin = MazeSets.skin(f, MazeSets.WATER); break;
                case MazeShape.CARPET: floorSkin = "dungeon:27"; break;
                case MazeShape.RAIL_X: floorSkin = "t1:52"; break;
                case MazeShape.RAIL_Y: floorSkin = "t1:57"; break;
                case MazeShape.GRASS: floorSkin = "t1:27,27,40"; break;
                default: break;
            }
        }
        String roofSkin = MazeSets.skin(floor[high], MazeSets.ROOF), wall = kind == MazeShape.ROOM ? MazeSets.wallOf(f, set) : MazeSets.skin(f, MazeSets.WALL);
        Tile t = new Tile();
        t.floorHeight = shared ? walk(low) : walk(k) + s.lift[i];
        t.ceilHeight = walk(high) + (shared ? ROOM : s.roof[i]);
        t.floorTex = MazeSets.one(floorSkin, pick);
        t.floorTexAtlas = MazeSets.atlas(floorSkin);
        t.ceilTex = MazeSets.one(roofSkin, pick);
        t.ceilTexAtlas = MazeSets.atlas(roofSkin);
        t.wallTex = t.wallBottomTex = MazeSets.one(wall, pick);
        t.wallTexAtlas = t.wallBottomTexAtlas = MazeSets.atlas(wall);
        if (s.look[i] == MazeShape.WATER) t.init(Level.Source.LEVEL_LOAD);   // what it is, water, is read from its picture
        return t;
    }

    /** A plain open square of a floor, cut where a way in of one of the game's rooms meets rock. */
    Tile cut(int k, int x, int y) {
        Pit.Band b = floor[k].band;
        return painted(b, b, b, walk(k), walk(k) + PASSAGE, x, y);
    }

    private Tile painted(Pit.Band ground, Pit.Band wall, Pit.Band roof, float low, float high, int x, int y) {
        Tile t = new Tile();
        t.floorHeight = low;
        t.ceilHeight = high;
        int pick = (int) ((Dungeon.mix(seed, 70, x + y * part) >> 5) & 0x7fffffff);
        t.floorTex = ground.floors[pick % ground.floors.length];
        t.floorTexAtlas = ground.atlasFloor;
        t.ceilTex = roof.ceil;
        t.ceilTexAtlas = roof.atlasCeil;
        t.wallTex = wall.wall;
        t.wallTexAtlas = wall.atlasWall;
        t.wallBottomTex = t.wallTex;
        t.wallBottomTexAtlas = wall.atlasWall;
        return t;
    }

    /** A floor's squares, its things by the game's markers, and the game's own finishing, at its place in the whole. */
    private Level finish(Floor f, int ox, int oy, int bigW, int bigH, Goal goal) throws Exception {
        final int k = f.index;
        Level made = Finishing.blank(part, part);
        final MazeSets sets = f.shape == null ? null : new MazeSets(this, f, made, new Random(Dungeon.mix(seed, 340, k)));
        if (sets != null) sets.pave();
        for (int y = 0; y < part; y++) for (int x = 0; x < part; x++) made.setTile(x, y, tile(k, x, y));
        if (sets != null) MazePieces.put(this, f, made, piecesUsed);
        if (k == 0) {
            goal.fromFloor = partOf(0);
            goal.fromX = startPlaceX();
            goal.fromY = startPlaceY();
        }
        if (k == floors - 1) {
            int[] q = roomOf(f, ORB);
            goal.orbFloor = partOf(k);
            goal.orbX = square(q[0] + 2);
            goal.orbY = square(q[1] + 2);
            made.editorMarkers.add(new EditorMarker(GenInfo.Markers.boss, goal.orbX, goal.orbY));
            made.entities.add(new Light(goal.orbX + 0.5f, goal.orbY + 0.5f, walk(k) + 1.8f, new Color(0.85f, 0.35f, 1.35f, 1f), 6f, false, true));
        }
        if (sets == null) markers(f, made, new Random(Dungeon.mix(seed, 310, k)));
        else {
            sets.furnish();
            f.props = sets.props;
        }
        // A dead-end gallery's cache, the game's secret (gold or a good thing), put down under its deck and lifted onto it
        // when the floor's upper part is made.
        for (Crossover o : f.overs) {
            int[] c = o.cache();
            if (c != null) made.editorMarkers.add(new EditorMarker(GenInfo.Markers.secret, c[0], c[1]));
        }
        // A crossing's lamps: over its deck (lighting the gap under it too), and halfway up each ramp, in the floor's light.
        for (Crossover o : f.overs) {
            Color c = new Color(f.band.light).mul(0.8f);
            c.a = 1f;
            List<float[]> at = new ArrayList<float[]>();
            int length = o.deckHi - o.deckLo + 1, lamps = Math.max(1, Math.round(length / 7f));
            for (int q = 0; q < lamps; q++) at.add(new float[] {o.deckLo + length * (q + 0.5f) / lamps, 1f, DECK + 1.1f, 4.5f});
            if (o.rampLo) at.add(new float[] {o.deckLo - 3, 1f, STEP * 4 + 1.1f, 3.5f});
            if (o.rampHi) at.add(new float[] {o.deckHi + 3, 1f, STEP * 4 + 1.1f, 3.5f});
            for (float[] q : at) {
                float lx = square(o.i) + q[0] * o.dx + q[1] * o.dy, ly = square(o.j) + q[0] * o.dy + q[1] * o.dx;
                made.entities.add(new Light(lx, ly, walk(k) + q[2], new Color(c), q[3], false, true));
            }
        }
        final Level w = f.template;
        Finishing.paste(w, made, bigW, bigH, ox, oy, DungeonGenerator.GetGenData(f.theme));
        Dungeon.seedAll(Dungeon.mix(seed, 7, k));
        Random dice = new Random(Dungeon.mix(seed, 8, k));
        Finishing.keepThings(w, dice);
        settings.apply(w, Dungeon.mix(seed, 9, k));
        // What the maze and the game's rooms put there stays; the game's decoration, put round it, is looked over below.
        final java.util.Set<Entity> own = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Entity, Boolean>());
        Finishing.Steps steps = Finishing.gameSteps(w, () -> {
            for (Array<Entity> list : Dungeon.lists(w)) for (Entity e : list) own.add(e);
        });
        Dungeon.removeAll(w, Stairs.class, -1, -1, 0, 0);
        Array<Vector2> clear = steps.keepClear;
        clear.add(new Vector2(ox + square(f.in % n), oy + square(f.in / n)));
        if (k + 1 < floors) clear.add(new Vector2(ox + square(stairs[k].head % n), oy + square(stairs[k].head / n)));
        final int x0 = ox, y0 = oy;
        Finishing.traps(w, ox, oy, part, part, steps, (x, y) -> shared(k, x - x0, y - y0) || crossing(k, x - x0, y - y0, 0) != null, dice);
        // The game's decoration: nothing solid where it could close a passage or a room's way in, nothing at all on the
        // stairs or over a well (those squares are in two floors' parts).
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                int x = (int) Math.floor(e.x) - ox, y = (int) Math.floor(e.y) - oy;
                if (x < 0 || y < 0 || x >= part || y >= part || e instanceof Light) continue;
                if (sets != null && own.contains(e) || f.shape != null && f.shape.kindAt(x, y) == MazeShape.PIECE) continue;
                boolean out = shared(k, x, y) || crossing(k, x, y, 0) != null && !(e instanceof Item && cacheAt(f, x, y));
                boolean loose = e instanceof Monster || e instanceof Item || e instanceof Breakable || e instanceof Door;
                if (!out && e.isSolid && !loose) {
                    for (int b = -1; b <= 1; b++) {
                        for (int a = -1; a <= 1; a++) {
                            int kind = kind(f, x + a, y + b);
                            out |= kind == 1 || kind == 3;
                        }
                    }
                }
                if (!out && sets != null && e.isSolid && !loose) {
                    out = !sets.mayBlock(x, y);
                    if (!out) sets.blocked[x + y * part] = true;
                }
                if (out) list.removeIndex(i);
            }
        }
        // The shared squares again as made: the game's painters pick textures at random, and both parts must agree.
        for (int y = 0; y < part; y++) for (int x = 0; x < part; x++) if (shared(k, x, y)) w.setTile(ox + x, oy + y, tile(k, x, y));
        if (k == 0) {
            // The way out: in the rock at the west edge, at the end of a short lobby off the start's room.
            goal.exitX = EDGE - 2;
            goal.exitY = goal.standY = square(startY + 1);
            goal.standX = EDGE - 1;
            goal.exitBearing = 180f;
            Tile lobby = painted(f.band, f.band, f.band, walk(0), walk(0) + 1f, goal.standX, goal.standY);
            lobby.wallTex = lobby.wallBottomTex = f.band.wall2;
            w.setTile(ox + goal.standX, oy + goal.standY, lobby);
            Goal.inFrontOfDoor(w, ox, oy, goal.exitX, goal.exitY, 1, 0, true);
            goal.makeDoor(w, ox, oy);
            goal.exitFloor = partOf(0);
        }
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (Entity e : list) {
                if (e instanceof Monster) f.monsters++;
                else if (e instanceof Item) f.items++;
                else if (e instanceof Light) f.lights++;
            }
        }
        w.editorMarkers.clear();
        return w;
    }

    /** Whether a local square is a dead-end gallery's cache. */
    private static boolean cacheAt(Floor f, int x, int y) {
        for (Crossover o : f.overs) {
            int[] c = o.cache();
            if (c != null && c[0] == x && c[1] == y) return true;
        }
        return false;
    }

    /** Whether a local square is in two floors' parts: a tread, a hole, or the ground under one. */
    boolean shared(int k, int x, int y) {
        for (int s = Math.max(0, k - 1); s <= k && s + 1 < floors; s++) if (stairs[s].tread(x, y) >= 0) return true;
        return hole(k, x, y) || k > 0 && hole(k - 1, x, y);
    }

    static int[] roomOf(Floor f, int what) {
        for (int[] q : f.rooms) if (q[4] == what) return q;
        return null;
    }

    /** The game's markers: doors, torches, monsters, and things to find, most of them at the ends of dead ends. */
    private void markers(Floor f, Level made, Random r) {
        int k = f.index;
        Array<EditorMarker> out = made.editorMarkers;
        // Doors in under half of the rooms' ways in.
        for (int c = 0; c < n * n; c++) {
            if (f.far[c] < 0) continue;
            int x = square(c % n), y = square(c / n);
            if (f.east[c] && f.eastDoor[c] && r.nextFloat() < 0.45f) out.add(new EditorMarker(GenInfo.Markers.door, x + 2, y));
            if (f.south[c] && f.southDoor[c] && r.nextFloat() < 0.45f) out.add(new EditorMarker(GenInfo.Markers.door, x, y + 2));
        }
        // Torches: at two or four corners of each room, and along the passages, none near another.
        List<int[]> lit = new ArrayList<int[]>();
        // And at both ends of the stairs, so they are seen from the passage and from each other.
        if (k > 0) lit.add(new int[] {square(stairs[k - 1].foot % n), square(stairs[k - 1].foot / n)});
        if (k + 1 < floors) lit.add(new int[] {square(stairs[k].head % n), square(stairs[k].head / n)});
        for (int[] q : f.rooms) {
            if (f.far[at(q[0], q[1])] < 0) continue;
            int x1 = square(q[0] + q[2] - 1) + 1, y1 = square(q[1] + q[3] - 1) + 1;
            lit.add(new int[] {square(q[0]), square(q[1])});
            lit.add(new int[] {x1, y1});
            if (q[2] * q[3] >= 9) {
                lit.add(new int[] {x1, square(q[1])});
                lit.add(new int[] {square(q[0]), y1});
            }
        }
        List<Integer> passages = new ArrayList<Integer>();
        for (int c = 0; c < n * n; c++) if (f.far[c] >= 0 && f.cell[c] == 1) passages.add(c);
        java.util.Collections.shuffle(passages, r);
        for (int c : passages) {
            int x = square(c % n) + r.nextInt(2), y = square(c / n) + r.nextInt(2);
            boolean near = false;
            for (int[] q : lit) near |= Math.hypot(q[0] - x, q[1] - y) < 7.5f;
            if (!near) lit.add(new int[] {x, y});
        }
        for (int[] q : lit) out.add(new EditorMarker(GenInfo.Markers.torch, q[0], q[1]));

        boolean[] used = new boolean[n * n];
        // Things to find: at the dead ends, the furthest a secret one; then in the rooms.
        List<Integer> ends = new ArrayList<Integer>();
        for (int c : passages) if (ways(f, c) == 1 && !stairEnd(f, c)) ends.add(c);
        java.util.Collections.sort(ends, (a, b) -> f.far[b] - f.far[a]);
        int loot = Math.max(3, n * n / 55);
        for (int e = 0; e < ends.size() && loot > 0; e++) {
            int c = ends.get(e);
            used[c] = true;
            out.add(new EditorMarker(e == 0 ? GenInfo.Markers.secret : GenInfo.Markers.loot, square(c % n), square(c / n)));
            loot--;
        }
        List<Integer> places = new ArrayList<Integer>();
        for (int c = 0; c < n * n; c++) if (f.far[c] >= 0 && !shared(k, square(c % n), square(c / n))) places.add(c);
        java.util.Collections.shuffle(places, r);
        int monsters = Math.max(4, n * n / 42), piles = monsters;
        for (int c : places) {
            int[] room = f.room[c] < 0 ? null : f.rooms.get(f.room[c]);
            // None by the way in, the way down or the orb, whose boss is enough.
            if (used[c] || f.far[c] < 5 || room != null && room[4] >= START) continue;
            if (k + 1 < floors && Math.abs(c % n - stairs[k].head % n) + Math.abs(c / n - stairs[k].head / n) < 2) continue;
            int x = square(c % n), y = square(c / n);
            if (monsters > 0 && (room != null || r.nextFloat() < 0.5f)) {
                out.add(new EditorMarker(GenInfo.Markers.monster, x, y));
                monsters--;
            } else if (loot > 0 && room != null) {
                out.add(new EditorMarker(GenInfo.Markers.loot, x, y));
                loot--;
            } else if (piles > 0) {
                out.add(new EditorMarker(GenInfo.Markers.decorPile, x, y));
                piles--;
            }
        }
    }

    /** Lamps down each flight, the same in both floors' parts, in the colour of the floor above's light. */
    private void lightStairs() {
        for (Stair s : stairs) {
            Color c = new Color(floor[s.upper].band.light).mul(0.75f);
            c.a = 1f;
            for (int k = s.upper; k <= s.upper + 1; k++) {
                int p = partOf(k);
                for (int i : new int[] {1, 5, 9, 13}) {
                    level.non_collidable_entities.add(new Light(layout.originX[p] + s.alongX(i), layout.originY[p] + s.alongY(i), s.height(i) + 1.8f,
                            new Color(c), 3.6f, false, true));
                }
            }
        }
    }

    /**
     * For the tests (/crossovers): each crossing (its floor, the floor's two parts, the walking height, the middle cell's
     * first square and the way the upper passage runs: a place `a` along and `b` across is x + a dx + b dy, y + a dy + b dx)
     * and each flight (its three parts from top to foot, the way down, the places before its top tread and after its last,
     * and where on it a body crosses from one part to the next, with the heights).
     */
    String crossovers(Layout l) {
        StringBuilder out = new StringBuilder("{\"maze\":" + settings.maze + ",\"floors\":" + floors + ",\"crossings\":[");
        boolean first = true;
        for (Floor f : floor) {
            for (Crossover o : f.overs) {
                int u = upperOf(f.index);
                out.append(first ? "" : ",").append(String.format(Locale.ROOT,
                        "{\"floor\":%d,\"lower\":%d,\"upper\":%d,\"walk\":%.3f,\"deck\":%.3f,\"cross\":%.3f,\"x\":%d,\"y\":%d,\"dx\":%d,\"dy\":%d,"
                                + "\"kind\":%d,\"span\":%d,\"deckLo\":%d,\"deckHi\":%d,\"rampLo\":%b,\"rampHi\":%b,\"start\":%b,\"end\":%b,\"wallSide\":%d}",
                        f.index, partOf(f.index), u, walk(f.index), walk(f.index) + DECK, u < l.cross.length ? l.cross[u] : 0f, square(o.i), square(o.j), o.dx, o.dy,
                        o.kind, o.span, o.deckLo, o.deckHi, o.rampLo, o.rampHi, o.start, o.end, o.wallSide));
                first = false;
            }
        }
        out.append("],\"stairs\":[");
        for (int k = 0; k + 1 < floors; k++) {
            Stair s = stairs[k];
            int top = partOf(k), next = top + 1;
            // A body crosses where the feet pass a crossing height: between the treads either side of it.
            int t1 = (int) Math.floor((walk(k) - l.cross[top]) / STEP) - 1, t2 = (int) Math.floor((walk(k) - l.cross[next]) / STEP) - 1;
            out.append(k > 0 ? "," : "").append(String.format(Locale.ROOT,
                    "{\"upper\":%d,\"parts\":[%d,%d,%d],\"dx\":%d,\"dy\":%d,\"head\":[%.2f,%.2f],\"foot\":[%.2f,%.2f],\"cross\":[[%.2f,%.2f,%.3f],[%.2f,%.2f,%.3f]]}",
                    k, top, next, settings.maze >= 4 ? next + 1 : next, s.dx, s.dy, s.alongX(0) - s.dx * 1.5f, s.alongY(0) - s.dy * 1.5f,
                    s.alongX(TREADS - 1) + s.dx * 1.5f, s.alongY(TREADS - 1) + s.dy * 1.5f,
                    (s.alongX(t1) + s.alongX(t1 + 1)) / 2f, (s.alongY(t1) + s.alongY(t1 + 1)) / 2f, l.cross[top],
                    (s.alongX(t2) + s.alongX(t2 + 1)) / 2f, (s.alongY(t2) + s.alongY(t2 + 1)) / 2f, settings.maze >= 4 ? l.cross[next] : 0f));
        }
        return out.append("]}").toString();
    }

    /**
     * A floor's plan in letters, for the tests: # rock, . passage, o room, + a room's way in, treads in letters (small
     * ones go down from the floor, big ones come onto it), * a hole, $ the orb, ! the way out, @ the start, # rock, P one of the
     * game's rooms, u a niche, = a slit, ~ water, ^ raised ground, _ sunk ground; at a crossing, 1 to 6 a ramp's steps, % its
     * deck (over the lower passage, or over rock at its ends), , the lower passage.
     */
    String map(int k) {
        StringBuilder out = new StringBuilder();
        Goal g = Goal.now();
        for (int y = 0; y < part; y++) {
            for (int x = 0; x < part; x++) {
                int down = k + 1 < floors ? stairs[k].tread(x, y) : -1, up = k > 0 ? stairs[k - 1].tread(x, y) : -1;
                char c = down >= 0 ? (char) ('a' + down) : up >= 0 ? (char) ('A' + up) : hole(k, x, y) ? '*' : "#.o+Pu=".charAt(kind(floor[k], x, y));
                if (c == '.' || c == 'o') {
                    MazeShape s = floor[k].shape;
                    if (s != null && s.look[s.at(x, y)] == MazeShape.WATER) c = '~';
                    else if (s != null && s.lift[s.at(x, y)] != 0f) c = s.lift[s.at(x, y)] > 0f ? '^' : '_';
                }
                Crossover o = crossing(k, x, y, 0);
                if (o != null) {
                    int a = o.along(x, y), b = o.across(x, y);
                    if (o.deck(a, b)) c = '%';
                    else if (o.ramp(a, b)) c = (char) ('0' + o.step(a));
                    else if (o.lower(a, b)) c = ',';
                }
                if (g != null && g.orbFloor == partOf(k) && g.orbX == x && g.orbY == y) c = '$';
                if (g != null && g.exitFloor == partOf(k) && g.exitX == x && g.exitY == y) c = '!';
                if (k == 0 && x == (int) startPlaceX() && y == (int) startPlaceY()) c = '@';
                out.append(c);
            }
            out.append('\n');
        }
        return out.toString();
    }
}
