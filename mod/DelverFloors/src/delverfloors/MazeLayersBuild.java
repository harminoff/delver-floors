package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.generator.GenInfo;
import com.interrupt.dungeoneer.generator.GenTile;
import com.interrupt.dungeoneer.generator.GenTheme;
import com.interrupt.dungeoneer.tiles.Tile;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * A maze in thin layers built from its plan (MazeLayers; Settings.maze 6; CROSSOVER.md): every layer a part of the map, as
 * in the layers test, no links, any two neighbours crossing anywhere by height.
 *
 * As the layers test is, the level is first laid out as columns: every local square has the open spaces in it, bottom to
 * top. A passage is a space on its layer, a ramp's steps spaces reaching two layers' bands, a tall room one space through
 * every layer it reaches, cut by its gallery's ledge and its bridge, a well's rooms one space through their holes. Then
 * each layer's part takes, square by square, the one space that reaches into its band. A square's looks are worked out
 * from its space alone, so a square in two parts is the same square in both.
 *
 * Each layer is then finished as the maze finishes a floor: its part pasted into its theme's level, the game's surprises,
 * prefabs and decoration, its markers turned into torches, monsters (of the layer's theme), loot, a secret at the
 * furthest dead end, piles and traps, half a floor's each. Nothing is kept on a square of another layer's floor (above a
 * tall room, the room's floor seen from its upper layers), on a ramp, a gallery's stair or by a hole; nothing solid by a
 * passage or on a gallery's ledge, where it could close the way; no trap where two parts share the square. The game's
 * rooms go in their slots (piece), our caverns in theirs (cavern), and plain rooms are furnished (Sets, for MazeSets). A
 * room of our own is come into through doorways, some with the game's doors (cutDoorways); MAZE-LAYERS.md has what is
 * left. A light near squares another part shares is put in that part too, casting no shadows in either, so a crossing sees the same light on both sides.
 */
final class MazeLayersBuild {
    final MazeLayers m;
    final Settings settings;
    final int layers, part, n;
    Level level;
    Layout layout;
    /** Where the player starts, local to layer 0. */
    float startX, startY;
    private final Pit.Band[] band;
    private final Level[] template;
    private final List<List<Space>> columns = new ArrayList<List<Space>>();
    /** Squares (local, every layer) to keep things off: a ramp's, a gallery's stair, a hole's; and a gallery's ledge. */
    private boolean[][] noThings, ledge;
    int lightsShared, lightsCopied, torches, monsters, items, props, traps, thingsOff;
    /** The game's rooms (MazePieces) and our caverns: each square's own tile (local) and the layers its room reaches; what each layer gets from them. */
    private Tile[][] pieceTile;   // [layer][x + y * part]: rooms on other layers may share squares
    private int[][] pieceBottom, pieceTop;
    private boolean[] pieceMade;
    private List<List<Entity>> pieceThings;
    private List<Array<EditorMarker>> pieceMarks;
    private final java.util.Set<String> piecesUsed = new java.util.HashSet<String>();
    private final Map<String, List<Object[]>> pieceLists = new java.util.HashMap<String, List<Object[]>>();
    int pieces, caverns, piecesRefused, furnished, niches;
    /** Each layer's niches (local x, y, the way to the rock behind) and the places where three passages or more meet. */
    private List<List<int[]>> nicheList, meets;
    /** A room's doorways (cutDoorways): the room whose stone each square is walled in, by its number plus 1 (0 for none), and each layer's doors (local x, y). */
    private int[][] doorwayOf;
    private List<List<int[]>> doorList;
    int doorways, doors, doorwaysWide;
    static final float DOORWAY = Maze.DOORWAY, DOORWAY_WIDE = 1.3f;
    /** What each room is furnished as (MazeSets), by its number; null for nothing in particular. */
    private String[] sets;
    /** How many rooms of each set, for the log. */
    final Map<String, Integer> setCounts = new java.util.TreeMap<String, Integer>();
    final List<String> setPlaces = new ArrayList<String>();
    final List<String> pieceNames = new ArrayList<String>();
    final Map<String, Integer> offKinds = new java.util.TreeMap<String, Integer>();

    /** An open space in a column: its floor and ceiling, and whether it is a room's (walled in the theme's other stone). */
    private static final class Space {
        float floor, ceiling;
        boolean room;

        Space(float floor, float ceiling, boolean room) {
            this.floor = floor;
            this.ceiling = ceiling;
            this.room = room;
        }
    }

    private MazeLayersBuild(MazeLayers m, Settings settings) {
        this.m = m;
        this.settings = settings;
        layers = m.layers;
        part = m.part;
        n = m.n;
        band = new Pit.Band[layers];
        template = new Level[layers];
    }

    static float walk(int k) {
        return MazeLayers.walk(k);
    }

    static int square(int c) {
        return MazeLayers.square(c);
    }

    static MazeLayersBuild build(Settings settings) throws Exception {
        long began = System.nanoTime();
        Main.log("making a maze in " + 2 * settings.floors + " layers with seed " + settings.seed);
        MazeLayers m = MazeLayers.plan(settings);
        long planned = System.nanoTime();
        MazeLayersBuild b = new MazeLayersBuild(m, settings);
        b.make();
        Main.log(String.format(Locale.ROOT, "the maze in layers: %s; %d torches, %d lights shared with other parts (%d copies); %d of the game's rooms (%d tried and not joined on foot), %d caverns, %d props of the rooms' sets and passages, %d niches, %d doorways (%d wide), %d doors, %d monsters, %d items, %d props, %d traps, %d things taken off; the level %d by %d squares; planned in %d ms, built in %d ms",
                m.describe(), b.torches, b.lightsShared, b.lightsCopied, b.pieces, b.piecesRefused, b.caverns, b.furnished, b.niches, b.doorways, b.doorwaysWide, b.doors, b.monsters, b.items, b.props, b.traps, b.thingsOff, b.level.width, b.level.height, (planned - began) / 1000000L, (System.nanoTime() - planned) / 1000000L));
        Main.log(b.layout.goal.toString());
        if (Main.TEST) {
            StringBuilder some = new StringBuilder();
            for (int k = 0; k < b.layers; k++) for (int i = 0; i < Math.min(3, b.nicheList.get(k).size()); i++) {
                int[] q = b.nicheList.get(k).get(i);
                some.append(' ').append((char) ('A' + k)).append(' ').append(q[0]).append(',').append(q[1]).append(',').append(q[2]).append(',').append(q[3]);
            }
            Main.log("niches (layer, local x, y, the way to the rock behind), the first of each layer:" + some);
            some.setLength(0);
            for (int k = 0; k < b.layers; k++) for (int[] q : b.doorList.get(k)) some.append(' ').append((char) ('A' + k)).append(' ').append(q[0]).append(',').append(q[1]).append(',').append(q[2]).append(',').append(q[3]);
            Main.log("doors (layer, local x, y, the way into the room):" + some);
        }
        if (Main.TEST) Main.log("things taken off: " + b.offKinds + "; the game's rooms and caverns: " + b.pieceNames + "; the rooms' sets: " + b.setCounts + " at " + b.setPlaces);
        return b;
    }

    private void make() throws Exception {
        Dungeon.seedAll(Dungeon.mix(m.seed, 999, 0));
        // A theme to every floor chosen, so two layers each: going down still changes the look.
        List<Level> templates = settings.templates(false);
        for (int k = 0; k < layers; k++) {
            template[k] = templates.get(Math.min(templates.size() - 1, k / 2));
            band[k] = Pit.band(template[k].theme);
        }
        int cols = Pit.columns(layers, Math.min(5, Dungeon.MAX_ROW / part)), rows = (layers + cols - 1) / cols;
        int[] slotOf = Pit.placeParts(layers, cols);
        int[] ox = new int[layers], oy = new int[layers], width = new int[layers], depth = new int[layers];
        float[] split = new float[Math.max(0, layers - 1)], cross = new float[Math.max(0, layers - 1)];
        Goal goal = new Goal();
        goal.depths = new int[layers];
        for (int k = 0; k < layers; k++) {
            ox[k] = (slotOf[k] % cols) * part;
            oy[k] = (slotOf[k] / cols) * part;
            width[k] = depth[k] = part;
            goal.depths[k] = template[k].dungeonLevel;
            if (k + 1 < layers) {
                split[k] = walk(k + 1) + MazeLayers.SPLIT_OVER;
                cross[k] = walk(k + 1) + MazeLayers.CROSS_OVER;
            }
        }
        layout = new Layout(ox, oy, width, depth, split, cross);   // no links: a body crosses anywhere, as in the tower
        layout.kind = Settings.MAZE;
        layout.seed = m.seed;
        layout.settings = settings;
        layout.goal = goal;
        float dim = 0.09f * settings.light;
        layout.ambient = new float[] {dim, dim * 0.95f, dim * 1.1f};

        lay();
        int bigW = cols * part, bigH = rows * part;
        level = Finishing.blank(bigW, bigH);
        // The start, the orb, the way out.
        MazeLayers.Room home = m.rooms.get(m.startRoom), orb = m.rooms.get(m.orbRoom);
        startX = square(m.start % n) + 1f;
        startY = square(m.start / n) + 1f;
        goal.fromFloor = 0;
        goal.fromX = startX;
        goal.fromY = startY;
        goal.orbFloor = orb.bottom;
        goal.orbX = square(orb.i + orb.w / 2);
        goal.orbY = square(orb.j + orb.d / 2);
        pickSets();
        List<Array<EditorMarker>> marks = markers(goal);
        for (int k = 0; k < layers; k++) {
            Loading.floor("Digging", k, layers);
            finish(k, marks.get(k), bigW, bigH);
        }
        Level top = template[0];
        level.levelName = Maze.NAME;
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

        int k0 = orb.bottom;
        level.non_collidable_entities.add(new Light(ox[k0] + goal.orbX + 0.5f, oy[k0] + goal.orbY + 0.5f, walk(k0) + 1.8f, new Color(0.85f, 0.35f, 1.35f, 1f), 6f, false, false));
        goal.exitFloor = 0;
        goal.exitX = MazeLayers.EDGE - 2;
        goal.exitY = goal.standY = square(home.j + 1);
        goal.standX = MazeLayers.EDGE - 1;
        goal.exitBearing = 180f;
        Tile lobby = new Tile();
        lobby.floorHeight = walk(0);
        lobby.ceilHeight = walk(0) + 1f;
        paint(lobby, band[0], 0, goal.standX, goal.standY, true);
        level.setTile(ox[0] + goal.standX, oy[0] + goal.standY, lobby);
        Goal.inFrontOfDoor(level, ox[0], oy[0], goal.exitX, goal.exitY, 1, 0, true);
        goal.makeDoor(level, ox[0], oy[0]);
        shareLights();
    }

    // ------------------------------------------------------------------------------------------------ the columns

    /** The plan laid out as columns of open spaces. */
    private void lay() {
        columns.clear();
        for (int i = 0; i < part * part; i++) columns.add(new ArrayList<Space>());
        noThings = new boolean[layers][part * part];
        ledge = new boolean[layers][part * part];
        pieceTile = new Tile[layers][part * part];
        pieceBottom = new int[layers][part * part];
        pieceTop = new int[layers][part * part];
        pieceMade = new boolean[m.rooms.size()];
        pieceThings = new ArrayList<List<Entity>>();
        pieceMarks = new ArrayList<Array<EditorMarker>>();
        for (int k = 0; k < layers; k++) {
            pieceThings.add(new ArrayList<Entity>());
            pieceMarks.add(new Array<EditorMarker>());
        }
        doorwayOf = new int[layers][part * part];
        doorList = new ArrayList<List<int[]>>();
        for (int k = 0; k < layers; k++) doorList.add(new ArrayList<int[]>());
        float pass = MazeLayers.PASSAGE;
        // Passages, and the walls between cells joined on a layer.
        for (int k = 0; k < layers; k++) {
            float g = walk(k);
            for (int c = 0; c < n * n; c++) {
                int i = c % n, j = c / n;
                if (m.cell[k][c] == MazeLayers.PASS) open(square(i), square(i) + 1, square(j), square(j) + 1, g, g + pass, false);
                if (m.east[k][c] && !inOnePiece(k, c, c + 1) && !intoRoom(k, c, c + 1)) open(square(i) + 2, square(i) + 2, square(j), square(j) + 1, g, g + pass, false);
                if (m.south[k][c] && !inOnePiece(k, c, c + n) && !intoRoom(k, c, c + n)) open(square(i), square(i) + 1, square(j) + 2, square(j) + 2, g, g + pass, false);
            }
        }
        for (int r = 0; r < m.rooms.size(); r++) {
            MazeLayers.Room q = m.rooms.get(r);
            if (q.what == MazeLayers.GONE) continue;
            try {
                if (q.what == MazeLayers.PIECE && piece(r, q)) continue;
                if (q.what == MazeLayers.CAVERN && cavern(r, q)) continue;
                if (q.what == MazeLayers.CAVERN && q.cavern == MazeLayers.SINKHOLE) {
                    // A sinkhole that could not be made is a room on its rim's layer, where it is come into.
                    open(square(q.i), square(q.i + q.w - 1) + 1, square(q.j), square(q.j + q.d - 1) + 1, walk(q.top()), walk(q.top()) + MazeLayers.PASSAGE, true);
                    continue;
                }
            } catch (Exception e) {
                Main.log("the maze in layers: one of the game's rooms could not be put in: " + e);
            }
            room(q);
        }
        cutDoorways();
        for (MazeLayers.Ramp p : m.ramps) if (p.open && p.run.length > 0) ramp(p);
        // Wells: each room's floor holed into the room below, the holes smaller going down so all are seen from the top.
        for (int r = 0; r < m.rooms.size(); r++) {
            MazeLayers.Room q = m.rooms.get(r);
            if (q.what == MazeLayers.GONE || m.wellBelow(r) < 0) continue;
            int half = m.wellHalf(r);
            int cx = (square(q.i) + square(q.i + q.w - 1) + 1) / 2, cy = (square(q.j) + square(q.j + q.d - 1) + 1) / 2;
            open(cx - half, cx + half, cy - half, cy + half, walk(q.bottom + 1), walk(q.bottom) + pass, true);
            mark(noThings, q.bottom, q.bottom + 1, cx - half - 1, cx + half + 1, cy - half - 1, cy + half + 1);
        }
        // Holes at the ends of passages, into the passage below.
        for (int[] h : m.holes) {
            int i = h[1] % n, j = h[1] / n;
            open(square(i), square(i) + 1, square(j), square(j) + 1, walk(h[0] + 1), walk(h[0]) + pass, false);
            mark(noThings, h[0], h[0] + 1, square(i), square(i) + 1, square(j), square(j) + 1);
        }
        cutNiches();
    }

    /** Whether a join of two cells of layer k is a way into a room (from a passage, or from another room). */
    private boolean intoRoom(int k, int a, int b) {
        return m.roomAt[k][a] != m.roomAt[k][b];
    }

    /**
     * The ways into rooms: through the wall between a room's cell and the next, two squares wide in the plan. One of the
     * game's rooms or our caverns has its own ways in, and is left open to the passage as before. Any other room has a
     * doorway, on its floor's layer and its gallery's alike: most a square wide and 1.1 high, as the downward maze's, on
     * either of the two squares, and half of those with a door (hang); three in ten both squares wide and 1.3 high, never
     * with a door. From the seed alone, and nothing of the plan's: which cells are joined is as it was.
     */
    private void cutDoorways() {
        for (int k = 0; k < layers; k++) {
            float g = walk(k);
            for (int c = 0; c < m.nn; c++) {
                for (int way = 0; way < 2; way++) {
                    boolean east = way == 0;
                    int to = east ? c + 1 : c + n;
                    if (!(east ? m.east[k][c] : m.south[k][c]) || !intoRoom(k, c, to) || inOnePiece(k, c, to)) continue;
                    int x = square(c % n) + (east ? 2 : 0), y = square(c / n) + (east ? 0 : 2), ax = east ? 0 : 1, ay = east ? 1 : 0;
                    int a = m.roomAt[k][c], b = m.roomAt[k][to], room = b >= 0 && !ours(a) ? b : a;
                    if (a >= 0 && pieceMade[a] || b >= 0 && pieceMade[b] || !ours(room)) {
                        open(x, x + ax, y, y + ay, g, g + MazeLayers.PASSAGE, false);
                        continue;
                    }
                    long dice = Dungeon.mix(m.seed, 690, (k * m.nn + c) * 2 + way);
                    boolean wide = (dice >>> 20) % 10 < 3, door = (dice >>> 30 & 1) != 0;
                    int one = wide ? 0 : (int) (dice >>> 40 & 1);
                    if (!wide) {
                        x += ax * one;
                        y += ay * one;
                        ax = ay = 0;
                    }
                    open(x, x + ax, y, y + ay, g, g + (wide ? DOORWAY_WIDE : DOORWAY), false);
                    doorwayOf[k][x + y * part] = doorwayOf[k][x + ax + (y + ay) * part] = room + 1;
                    doorways++;
                    if (wide) doorwaysWide++;
                    else if (door && !cave(k)) doorList.get(k).add(new int[] {x, y, east ? (room == b ? 1 : -1) : 0, east ? 0 : (room == b ? 1 : -1)});
                }
            }
        }
    }

    /** Whether a room is one of our own, with walls for a doorway: not a passage (-1) nor one cut off. */
    private boolean ours(int room) {
        return room >= 0 && !pieceMade[room] && m.rooms.get(room).what != MazeLayers.GONE;
    }

    private boolean cave(int k) {
        String t = template[k].theme;
        return t != null && t.toUpperCase(Locale.ROOT).contains("CAVE");
    }

    /**
     * Layer k's doors, put in made: the game's own, one of its theme's, or of the dungeon's where a theme lists none (the
     * sewer, the ruins, the cold), turned to stand between the walls either side. None in a cave. A door of the game's may
     * be stuck, and its sliding ones are stone that looks like the wall round it; none of these are either, as a room can be
     * the only way on.
     */
    private void hang(int k, Level made) {
        if (doorList.get(k).isEmpty()) return;
        GenTheme theme = DungeonGenerator.GetGenData(template[k].theme);
        if (theme == null || theme.doors == null || theme.doors.size == 0) theme = DungeonGenerator.GetGenData("DUNGEON");
        if (theme == null || theme.doors == null || theme.doors.size == 0) return;
        List<com.interrupt.dungeoneer.entities.Door> kinds = new ArrayList<com.interrupt.dungeoneer.entities.Door>();
        for (int i = 0; i < theme.doors.size; i++) {
            if (theme.doors.get(i).doorOpenType != com.interrupt.dungeoneer.entities.Door.DoorOpenType.SLIDE) kinds.add(theme.doors.get(i));
        }
        if (kinds.isEmpty()) return;
        Random r = new Random(Dungeon.mix(m.seed, 691, k));
        for (int[] q : doorList.get(k)) {
            com.interrupt.dungeoneer.entities.Door d = new com.interrupt.dungeoneer.entities.Door(kinds.get(r.nextInt(kinds.size())));
            d.doorState = com.interrupt.dungeoneer.entities.Door.DoorState.CLOSED;
            d.isLocked = false;
            d.x = q[0] + 0.5f;
            d.y = q[1] + 0.5f;
            d.z = walk(k) + 0.5f;
            if (r.nextBoolean()) {   // hung on the other side
                d.rotate90();
                d.rotate90();
            }
            d.placeFromPrefab(made);
            made.entities.add(d);
            doors++;
        }
    }

    /**
     * Niches cut into the rock beside plain passages, one square deep and lower than the passage, about one for every 30 of
     * a layer's passage squares, none within 5 of another: something to see on the way (MazeSets.dress fills them). Only
     * where the square and the three round it but the passage are rock in the layer's band and in none of the game's rooms,
     * so a niche opens onto nothing else and is in no other part. Also the places where three passages or more meet.
     */
    private void cutNiches() {
        nicheList = new ArrayList<List<int[]>>();
        meets = new ArrayList<List<int[]>>();
        for (int k = 0; k < layers; k++) {
            List<int[]> got = new ArrayList<int[]>(), meet = new ArrayList<int[]>();
            nicheList.add(got);
            meets.add(meet);
            for (int c = 0; c < m.nn; c++) {
                if (m.cell[k][c] != MazeLayers.PASS) continue;
                int i = c % n, ways = (m.east[k][c] ? 1 : 0) + (i > 0 && m.east[k][c - 1] ? 1 : 0) + (m.south[k][c] ? 1 : 0) + (c >= n && m.south[k][c - n] ? 1 : 0);
                if (ways >= 3) meet.add(new int[] {square(i), square(c / n)});
            }
            float g = walk(k), low = layout.bandLow(k), high = layout.bandHigh(k);
            List<int[]> maybe = new ArrayList<int[]>();
            int passages = 0;
            for (int y = MazeLayers.EDGE; y < part - 2; y++) {
                for (int x = MazeLayers.EDGE; x < part - 2; x++) {
                    Space s = slice(x, y, low, high);
                    if (s == null || s.room || Math.abs(s.floor - g) > 0.01f || Math.abs(s.ceiling - g - MazeLayers.PASSAGE) > 0.01f || noThings[k][x + y * part] || inPiece(k, x, y)) continue;
                    passages++;
                    for (int[] d : MazeLayers.DIRS) maybe.add(new int[] {x + d[0], y + d[1], d[0], d[1]});
                }
            }
            Collections.shuffle(maybe, new Random(Dungeon.mix(m.seed, 680, k)));
            int want = Math.max(2, passages / 30);
            for (int[] q : maybe) {
                if (got.size() >= want) break;
                int x = q[0], y = q[1];
                if (x < MazeLayers.EDGE || y < MazeLayers.EDGE || x > part - 3 || y > part - 3 || slice(x, y, low, high) != null || inPiece(k, x, y)) continue;
                boolean ok = true;
                for (int[] d : MazeLayers.DIRS) {
                    int bx = x + d[0], by = y + d[1];
                    if (bx == x - q[2] && by == y - q[3]) continue;   // the passage it opens onto
                    ok &= slice(bx, by, low, high) == null && !inPiece(k, bx, by);
                }
                for (int[] o : got) ok &= Math.abs(o[0] - x) + Math.abs(o[1] - y) >= 5;
                if (!ok) continue;
                open(x, x, y, y, g, g + 1.1f, false);
                got.add(new int[] {x, y, q[2], q[3]});
                niches++;
            }
        }
    }

    /** Whether two cells of layer k are both in one of the game's rooms: the room's own walls stand between them. */
    private boolean inOnePiece(int k, int a, int b) {
        int ra = m.roomAt[k][a];
        return ra >= 0 && ra == m.roomAt[k][b] && m.rooms.get(ra).what == MazeLayers.PIECE;
    }

    /** The sides of a slot (north, east, south, west) as MazeLayers.DIRS: the way out of each. */
    private static final int[] OUT = {3, 0, 2, 1};

    /**
     * One of the game's own hand-made rooms (17 squares a side) in a slot of the plan two layers tall: of the kind its
     * joined sides need (a hall, a corner, a dead end, a crossing), turned to them, from its floor's layer's theme, not one
     * used already while others are left. Raised to that layer's walk and kept between it and a passage's height over the
     * layer above, its bottomless pits made shallow; a way cut in from each side the maze joins where rock stands, and
     * nowhere in it got into and not out of (MazePieces). Its squares become spaces, keeping their own looks; its things
     * go to the layer whose band they stand in. False if there is no room of that kind to be had.
     */
    private boolean piece(int index, MazeLayers.Room q) throws Exception {
        int b = q.bottom;
        if (b < 1) return false;
        boolean[] used = new boolean[4];
        int ways = 0;
        for (int s = 0; s < 4; s++) {
            for (int o = 2; o <= 3; o++) {
                int ci = s == 1 ? q.i + q.w - 1 : s == 3 ? q.i : q.i + o, cj = s == 0 ? q.j : s == 2 ? q.j + q.d - 1 : q.j + o;
                used[s] |= m.joined(b, m.at(ci, cj), OUT[s]);
            }
            if (used[s]) ways++;
        }
        if (ways == 0) return false;
        Random r = new Random(Dungeon.mix(m.seed, 640, index));
        List<GenTile> best = new ArrayList<GenTile>();
        int fewest = 9;
        for (GenTile.TileTypes type : GenTile.TileTypes.values()) {
            if (MazePieces.folder(type) == null) continue;
            for (int turn = 0; turn < 4; turn++) {
                GenTile g = new GenTile(type, turn, 0);
                boolean[] exits = {g.exitTop, g.exitRight, g.exitBottom, g.exitLeft};
                int extra = 0;
                boolean ok = true;
                for (int s = 0; s < 4; s++) {
                    if (used[s] && !exits[s]) ok = false;
                    if (!used[s] && exits[s]) extra++;
                }
                if (!ok) continue;
                if (extra < fewest) {
                    fewest = extra;
                    best.clear();
                }
                if (extra == fewest) best.add(g);
            }
        }
        if (best.isEmpty()) return false;
        // Rooms of those kinds, turned so, in a random order: the first whose ways in join on foot, both ways.
        Collections.shuffle(best, r);
        int x0 = square(q.i), y0 = square(q.j), tries = 0;
        for (GenTile g : best) {
            String folder = DungeonGenerator.GetThemeDir(template[b].theme) + MazePieces.folder(g.type);
            List<Object[]> all = pieceLists.get(folder);
            if (all == null) pieceLists.put(folder, all = MazePieces.read(folder));
            List<Object[]> from = new ArrayList<Object[]>(), again = new ArrayList<Object[]>();
            for (Object[] a : all) (piecesUsed.contains(folder + a[0]) ? again : from).add(a);
            Collections.shuffle(from, r);
            Collections.shuffle(again, r);
            from.addAll(again);   // ones used already, last
            for (Object[] one : from) {
                if (tries++ >= 24) break;
                Level piece = Pit.read((FileHandle) one[1]);
                if (piece == null) continue;
                piece.makeEntityIdsUnique("L" + index);
                for (int turn = 0; turn < g.rot; turn++) piece.rotate90();
                float low = walk(b) - 0.15f;
                float[] before = floors(piece, walk(b) + 0.5f);
                MazePieces.fit(piece, walk(b) + 0.5f, low, walk(b - 1) + MazeLayers.PASSAGE);
                shallow(piece, before, low);
                stepped(piece);
                Level t = Finishing.blank(part, part);
                t.paste(piece, x0, y0);
                Maze.Piece p = new Maze.Piece();
                p.x = x0;
                p.y = y0;
                System.arraycopy(used, 0, p.used, 0, 4);
                doors(t, p, b);
                MazePieces.unstick(part, p, t);
                if (!joins(t, p)) {
                    piecesRefused++;
                    continue;
                }
                piecesUsed.add(folder + one[0]);
                keep(index, t, x0, y0, b - 1, b);
                pieces++;
                pieceNames.add((char) ('A' + b) + " " + x0 + "," + y0 + " " + g.type + ":" + one[0]);
                return true;
            }
        }
        return false;
    }

    /**
     * Whether each way into a room made in t joins every other on foot, both ways, as the game's monsters walk (no jump,
     * no ladder) and with the room's solid things in the way: in thin layers a room can be the only way on.
     */
    private boolean joins(Level t, Maze.Piece p) {
        boolean[] held = new boolean[part * part];
        PitTests.markBlocked(t, part, part, held);
        int first = -1;
        for (int s = 0; s < 4 && first < 0; s++) if (p.used[s]) first = s;
        if (first < 0) return true;
        boolean[] out = walkFrom(t, p, first, held, true), back = walkFrom(t, p, first, held, false);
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
    private boolean[] walkFrom(Level t, Maze.Piece p, int side, boolean[] held, boolean out) {
        boolean[] seen = new boolean[part * part];
        java.util.ArrayDeque<Integer> todo = new java.util.ArrayDeque<Integer>();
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

    /** Whether a square of layer k's part is in one of the game's rooms (which are two layers high). */
    private boolean inPiece(int k, int x, int y) {
        return k >= 0 && k < layers && x >= 0 && y >= 0 && x < part && y < part && pieceTile[k][x + y * part] != null;
    }

    /** The layer whose band a height is in. */
    private int b(float h) {
        for (int k = 0; k < layers - 1; k++) if (h >= layout.bandLow(k)) return k;
        return layers - 1;
    }

    /** The layer a thing at height z in one of the game's rooms or our caverns is on (-1: in its walls). */
    private int pieceLayer(int k, int x, int y, float z) {
        Tile t = pieceTile[k][x + y * part];
        if (t.blockMotion || t.renderSolid) return -1;
        int on = b(z - 0.5f);
        return Math.max(pieceTop[k][x + y * part], Math.min(pieceBottom[k][x + y * part], on));
    }

    /** A door three squares wide in the wall's line on each side used, on layer k, and a way cut in from it to the first open square. */
    private void doors(Level t, Maze.Piece p, int k) {
        for (int s = 0; s < 4; s++) {
            if (!p.used[s]) continue;
            for (int o = 7; o <= 9; o++) {
                int x = p.doorX(s, o), y = p.doorY(s, o);
                t.setTile(x, y, cutTile(k, x, y));
                open(x, x, y, y, walk(k), walk(k) + MazeLayers.PASSAGE, false);
            }
            int dx = -Maze.SIDES[s][0], dy = -Maze.SIDES[s][1];
            boolean met = false;
            for (int o = 7; o <= 9; o++) met |= PitTests.stand(t.getTileOrNull(p.doorX(s, o) + dx, p.doorY(s, o) + dy));
            for (int step = 1; step < Maze.PIECE_WIDE && !met; step++) {
                int x = p.doorX(s, 8) + dx * step, y = p.doorY(s, 8) + dy * step;
                if (PitTests.stand(t.getTileOrNull(x, y))) break;
                t.setTile(x, y, cutTile(k, x, y));
            }
        }
    }

    /** A room of 17 squares made in t at (x0, y0), reaching layers top to bottom: its squares become spaces with their own looks, its things and markers go to the layers they stand in. */
    private void keep(int index, Level t, int x0, int y0, int top, int bottom) {
        int wide = Maze.PIECE_WIDE;
        for (int y = y0; y < y0 + wide; y++) {
            for (int x = x0; x < x0 + wide; x++) {
                Tile tt = t.getTileOrNull(x, y);
                int i = x + y * part;
                for (int k = top; k <= bottom; k++) {
                    pieceBottom[k][i] = bottom;
                    pieceTop[k][i] = top;
                    pieceTile[k][i] = tt == null ? Tile.NewSolidTile() : tt;
                }
                if (tt == null || tt.blockMotion || tt.renderSolid || tt.ceilHeight <= tt.floorHeight + 0.01f) continue;
                float lo = tt.floorHeight + Math.min(Math.min(tt.slopeNE, tt.slopeNW), Math.min(tt.slopeSE, tt.slopeSW));
                float hi = tt.ceilHeight + Math.max(Math.max(tt.ceilSlopeNE, tt.ceilSlopeNW), Math.max(tt.ceilSlopeSE, tt.ceilSlopeSW));
                open(x, x, y, y, lo, hi, true);
            }
        }
        for (Entity e : t.entities) {
            if (e == null) continue;
            int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
            if (x < x0 || y < y0 || x >= x0 + wide || y >= y0 + wide) continue;
            int on = pieceLayer(bottom, x, y, e.z);
            if (on >= 0) pieceThings.get(on).add(e);
        }
        for (EditorMarker e : t.editorMarkers) {
            int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
            if (x < x0 || y < y0 || x >= x0 + wide || y >= y0 + wide) continue;
            int on = pieceLayer(bottom, x, y, pieceTile[bottom][x + y * part].floorHeight + 0.5f);
            if (on >= 0) pieceMarks.get(on).add(e);
        }
        pieceMade[index] = true;
    }

    /**
     * One of our caverns (PitCaverns) in a slot of the plan three layers tall, made from the seed with the ways the maze
     * joins: a sinkhole, its rim on the top layer and its floor raised to the bottom layer's walk, or a vault, its floor
     * the bottom layer's and its dome kept under a passage's height over the top layer. No chasm: in thin layers a body
     * that fell into one would fall through every layer below. False if none could be made.
     */
    private boolean cavern(int index, MazeLayers.Room q) {
        int b = q.bottom, top = q.top(), at = q.cavern == MazeLayers.SINKHOLE ? top : b;
        if (q.cavern == 0 || b - top != 2) return false;
        Maze.Piece p = new Maze.Piece();
        p.x = square(q.i);
        p.y = square(q.j);
        int ways = 0;
        for (int s = 0; s < 4; s++) {
            for (int o = 2; o <= 3; o++) {
                int ci = s == 1 ? q.i + q.w - 1 : s == 3 ? q.i : q.i + o, cj = s == 0 ? q.j : s == 2 ? q.j + q.d - 1 : q.j + o;
                p.used[s] |= m.joined(at, m.at(ci, cj), OUT[s]);
            }
            p.exits[s] = p.used[s];
            if (p.used[s]) ways++;
        }
        if (ways == 0) return false;
        String kind = q.cavern == MazeLayers.SINKHOLE ? PitCaverns.SINKHOLE : PitCaverns.VAULT, name = null;
        Level piece = null;
        for (int tries = 0; tries < 8 && piece == null; tries++) {
            name = PitCaverns.name(kind, Dungeon.mix(m.seed, 660, index * 8 + tries));
            piece = PitCaverns.make(name, p.tile(), band[at]);
        }
        if (piece == null) {
            Main.log("the maze in layers: no " + kind + " could be made for room " + index);
            return false;
        }
        piece.makeEntityIdsUnique("C" + index);
        int wide = Maze.PIECE_WIDE;
        float shift = walk(at) + 0.5f;
        float[] before = floors(piece, shift);
        MazePieces.fit(piece, shift, walk(b) - 0.15f, walk(top) + MazeLayers.PASSAGE);
        // What stood on ground the fitting raised (a sinkhole's floor), raised with it.
        for (Entity e : piece.entities) {
            if (e == null) continue;
            int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
            Tile t = piece.getTileOrNull(x, y);
            if (t == null || x < 0 || y < 0 || x >= wide || y >= wide) continue;
            float lift = t.floorHeight - before[x + y * wide];
            if (lift > 0.001f) e.z += lift;
        }
        Level t = Finishing.blank(part, part);
        t.paste(piece, p.x, p.y);
        doors(t, p, at);
        MazePieces.unstick(part, p, t);
        keep(index, t, p.x, p.y, top, b);
        caverns++;
        pieceNames.add((char) ('A' + at) + " " + p.x + "," + p.y + " " + name + " (" + PitCaverns.FIGURES.get(name) + ")");
        return true;
    }

    /** Each square's floor in a room of 17 squares as it will be once moved up by shift. */
    private static float[] floors(Level piece, float shift) {
        int wide = Maze.PIECE_WIDE;
        float[] out = new float[wide * wide];
        for (int y = 0; y < wide; y++) for (int x = 0; x < wide; x++) {
            Tile t = piece.getTileOrNull(x, y);
            out[x + y * wide] = t == null ? 0f : t.floorHeight + shift;
        }
        return out;
    }

    /**
     * A sunken part of one of the game's rooms (a channel crossed by ladders, a pit) that fitting to a thin layer lifted
     * to its floor's least height: raised again in steps of 0.3 from the floor beside it, so it is walked out of, by the
     * player and by monsters, rather than climbed out of. Water is left as it is.
     */
    private static void shallow(Level piece, float[] before, float low) {
        int wide = Maze.PIECE_WIDE;
        boolean[] lifted = new boolean[wide * wide], done = new boolean[wide * wide];
        for (int y = 0; y < wide; y++) {
            for (int x = 0; x < wide; x++) {
                Tile t = piece.getTileOrNull(x, y);
                int i = x + y * wide;
                if (t == null || t.blockMotion || t.renderSolid) continue;
                com.interrupt.dungeoneer.tiles.TileData data = com.interrupt.managers.TileManager.instance.getDataForTile(t);
                if (data != null && data.isWater) continue;
                lifted[i] = before[i] < low - 0.01f;
                done[i] = !lifted[i];
            }
        }
        for (int pass = 0; pass < wide; pass++) {
            boolean any = false;
            float[] next = new float[wide * wide];
            for (int y = 0; y < wide; y++) {
                for (int x = 0; x < wide; x++) {
                    int i = x + y * wide;
                    if (!lifted[i] || done[i]) continue;
                    float best = -Float.MAX_VALUE;
                    for (int[] d : Maze.DIRS) {
                        int a = x + d[0], b = y + d[1];
                        if (a < 0 || b < 0 || a >= wide || b >= wide || !done[a + b * wide]) continue;
                        Tile o = piece.getTileOrNull(a, b);
                        best = Math.max(best, o.floorHeight + Math.max(Math.max(o.slopeNE, o.slopeNW), Math.max(o.slopeSE, o.slopeSW)));
                    }
                    next[i] = best;
                }
            }
            for (int i = 0; i < wide * wide; i++) {
                if (!lifted[i] || done[i] || next[i] == -Float.MAX_VALUE) continue;
                Tile t = piece.getTileOrNull(i % wide, i / wide);
                float floor = Math.max(t.floorHeight, next[i] - 0.3f);
                if (t.ceilHeight - floor >= 1.0f) {
                    for (Entity e : piece.entities) {
                        if (e != null && (int) Math.floor(e.x) == i % wide && (int) Math.floor(e.y) == i / wide && e.z - 0.5f < t.floorHeight + 0.6f) e.z += floor - t.floorHeight;
                    }
                    t.floorHeight = floor;
                    t.slopeNE = t.slopeNW = t.slopeSE = t.slopeSW = 0f;
                }
                done[i] = true;
                any = true;
            }
            if (!any) break;
        }
    }

    /**
     * A step in one of the game's rooms too high to walk up but low enough to jump (the game's own hall has one of 0.57,
     * from its doors to its walkway): its lower side raised to a walkable step under the higher, and so on out from it.
     * In thin layers a game's room can be the only way on, for the player and for the monsters that follow, which can't
     * jump. Water is left as it is.
     */
    private static void stepped(Level piece) {
        int wide = Maze.PIECE_WIDE;
        float[] e = new float[3];
        for (int pass = 0; pass < 40; pass++) {
            boolean changed = false;
            for (int y = 0; y < wide; y++) {
                for (int x = 0; x < wide; x++) {
                    Tile a = piece.getTileOrNull(x, y);
                    if (!PitTests.stand(a)) continue;
                    com.interrupt.dungeoneer.tiles.TileData data = com.interrupt.managers.TileManager.instance.getDataForTile(a);
                    if (data != null && data.isWater) continue;
                    float lift = 0f;
                    for (int[] d : Maze.DIRS) {
                        int bx = x + d[0], by = y + d[1];
                        if (bx < 0 || by < 0 || bx >= wide || by >= wide) continue;
                        Tile b = piece.getTileOrNull(bx, by);
                        if (!PitTests.stand(b) || !PitTests.edge(a, x, y, b, bx, by, e)) continue;
                        float rise = e[1] - e[0];
                        if (rise > PitTests.STEP && rise <= 1.0f && e[2] - e[1] >= PitTests.ROOM) lift = Math.max(lift, rise - 0.3f);
                    }
                    if (lift < 0.001f || a.ceilHeight - (a.floorHeight + lift) < 1.0f) continue;
                    for (Entity thing : piece.entities) {
                        if (thing != null && (int) Math.floor(thing.x) == x && (int) Math.floor(thing.y) == y && thing.z - 0.5f < a.floorHeight + 0.6f) thing.z += lift;
                    }
                    a.floorHeight += lift;
                    changed = true;
                }
            }
            if (!changed) return;
        }
    }

    /** A plain square of passage on layer k, for a way into one of the game's rooms. */
    private Tile cutTile(int k, int x, int y) {
        Tile t = new Tile();
        t.floorHeight = walk(k);
        t.ceilHeight = walk(k) + MazeLayers.PASSAGE;
        paint(t, band[k], k, x, y, false);
        return t;
    }

    /** Marks the box of squares on layers k0 to k1. */
    private void mark(boolean[][] what, int k0, int k1, int x0, int x1, int y0, int y1) {
        for (int k = Math.max(0, k0); k <= Math.min(layers - 1, k1); k++)
            for (int y = Math.max(0, y0); y <= Math.min(part - 1, y1); y++) for (int x = Math.max(0, x0); x <= Math.min(part - 1, x1); x++) what[k][x + y * part] = true;
    }

    /**
     * A room: one space from its floor to over its top layer's walk by a passage's height, its gallery's ledge and its
     * bridge cut across it a layer up (a slab under each), and the stair from the gallery's end down to the floor, a step a
     * square, along the next column (or row) in.
     */
    private void room(MazeLayers.Room q) {
        int x0 = square(q.i), x1 = square(q.i + q.w - 1) + 1, y0 = square(q.j), y1 = square(q.j + q.d - 1) + 1;
        float floor = walk(q.bottom), ceiling = walk(q.bottom - q.height + 1) + MazeLayers.PASSAGE;
        open(x0, x1, y0, y1, floor, ceiling, true);
        if (q.gallery < 0) return;
        float g = walk(q.gallery), under = g - (MazeLayers.PITCH - MazeLayers.PASSAGE);
        boolean ns = (q.sides & (MazeLayers.N | MazeLayers.S)) != 0;
        if ((q.sides & MazeLayers.N) != 0) ledge(q.gallery, x0, x1, y0, y0 + 1, under, g);
        if ((q.sides & MazeLayers.S) != 0) ledge(q.gallery, x0, x1, y1 - 1, y1, under, g);
        if ((q.sides & MazeLayers.W) != 0) ledge(q.gallery, x0, x0 + 1, y0, y1, under, g);
        if ((q.sides & MazeLayers.E) != 0) ledge(q.gallery, x1 - 1, x1, y0, y1, under, g);
        if (q.bridge == 1) ledge(q.gallery, square(q.i + q.w / 2), square(q.i + q.w / 2) + 1, y0, y1, under, g);
        if (q.bridge == 0) ledge(q.gallery, x0, x1, square(q.j + q.d / 2), square(q.j + q.d / 2) + 1, under, g);
        // The stair: from the ledge's edge, STEPS squares, each a step lower, the last the floor itself.
        int steps = MazeLayers.STEPS;
        for (int a = 1; a < steps; a++) {
            float h = g - MazeLayers.STEP * a;
            if (ns) {
                int sx = square(q.i + 1), sy = (q.sides & MazeLayers.N) != 0 ? y0 + 1 + a : y1 - 1 - a;
                solid(sx, sx + 1, sy, sy, floor - 0.01f, h);   // two squares wide: the cell's
                mark(noThings, q.gallery, q.bottom, sx, sx + 1, sy, sy);
            } else {
                int sy = square(q.j + 1), sx = (q.sides & MazeLayers.W) != 0 ? x0 + 1 + a : x1 - 1 - a;
                solid(sx, sx, sy, sy + 1, floor - 0.01f, h);
                mark(noThings, q.gallery, q.bottom, sx, sx, sy, sy + 1);
            }
        }
    }

    private void ledge(int k, int x0, int x1, int y0, int y1, float under, float g) {
        solid(x0, x1, y0, y1, under, g);
        mark(ledge, k, k, x0, x1, y0, y1);
    }

    /**
     * A ramp from layer k down to k + 1: from its head cell, the wall square at the upper walk, then the run's RUN cells and
     * the walls between them, STEPS squares a step lower each, the last at the lower walk, then the wall square before
     * its foot cell. The head and foot are passages of their layers.
     */
    private void ramp(MazeLayers.Ramp p) {
        int[] d = MazeLayers.DIRS[p.dir];
        int hi = p.head % n, hj = p.head / n;
        float g = walk(p.k), pass = MazeLayers.PASSAGE;
        for (int a = 0; a <= MazeLayers.STEPS + 1; a++) {
            float floor = a <= MazeLayers.STEPS ? g - MazeLayers.STEP * a : walk(p.k + 1);
            // Along: from the head cell's edge; across: the cell's two squares.
            int x0, x1, y0, y1;
            if (d[0] != 0) {
                x0 = x1 = d[0] > 0 ? square(hi) + 2 + a : square(hi) - 1 - a;
                y0 = square(hj);
                y1 = y0 + 1;
            } else {
                y0 = y1 = d[1] > 0 ? square(hj) + 2 + a : square(hj) - 1 - a;
                x0 = square(hi);
                x1 = x0 + 1;
            }
            open(x0, x1, y0, y1, floor, floor + pass, false);
            mark(noThings, p.k, p.k + 1, x0, x1, y0, y1);
        }
    }

    private List<Space> col(int x, int y) {
        return columns.get(x + y * part);
    }

    /** Opens floor to ceiling in every square of the box, joining any space it touches. */
    private void open(int x0, int x1, int y0, int y1, float floor, float ceiling, boolean room) {
        for (int y = Math.max(0, y0); y <= Math.min(part - 1, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(part - 1, x1); x++) {
                List<Space> c = col(x, y);
                Space s = new Space(floor, ceiling, room);
                for (int i = c.size() - 1; i >= 0; i--) {
                    Space o = c.get(i);
                    if (o.floor > s.ceiling || o.ceiling < s.floor) continue;
                    s.floor = Math.min(s.floor, o.floor);
                    s.ceiling = Math.max(s.ceiling, o.ceiling);
                    s.room |= o.room;
                    c.remove(i);
                }
                c.add(s);
            }
        }
    }

    /** Fills floor to ceiling with rock in every square of the box, cutting any space it meets. */
    private void solid(int x0, int x1, int y0, int y1, float floor, float ceiling) {
        for (int y = Math.max(0, y0); y <= Math.min(part - 1, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(part - 1, x1); x++) {
                List<Space> c = col(x, y), out = new ArrayList<Space>();
                for (Space o : c) {
                    if (o.ceiling <= floor || o.floor >= ceiling) {
                        out.add(o);
                        continue;
                    }
                    if (o.floor < floor) out.add(new Space(o.floor, floor, o.room));
                    if (o.ceiling > ceiling) out.add(new Space(ceiling, o.ceiling, o.room));
                }
                c.clear();
                c.addAll(out);
            }
        }
    }

    /** The one space of a column that reaches between low and high, or null for rock. Two would be a fault in the plan. */
    private Space slice(int x, int y, float low, float high) {
        Space found = null;
        for (Space s : col(x, y)) {
            if (s.floor >= high || s.ceiling <= low) continue;
            if (found != null) throw new IllegalStateException("two spaces at (" + x + ", " + y + ") between " + low + " and " + high);
            found = s;
        }
        return found;
    }

    // ------------------------------------------------------------------------------------------------ the squares

    /** The layer whose walk a height is on or just above (a step down a ramp counts as the layer it leaves). */
    private int layerOf(float height) {
        int k = (int) Math.floor((-0.5f - height) / MazeLayers.PITCH + 0.01f);
        return Math.max(0, Math.min(layers - 1, k));
    }

    /** A copy of a tile, its roof's slopes too (the game's Tile.copy leaves them out: a cavern's dome would be flat). */
    private static Tile copy(Tile own) {
        Tile t = Tile.copy(own);
        t.ceilSlopeNE = own.ceilSlopeNE;
        t.ceilSlopeNW = own.ceilSlopeNW;
        t.ceilSlopeSE = own.ceilSlopeSE;
        t.ceilSlopeSW = own.ceilSlopeSW;
        return t;
    }

    /** An open square: its space's heights, its floor in the look of the layer it is on, its roof in the look of the layer it is under. */
    private Tile tile(Space s, int x, int y) {
        // One of the game's rooms keeps its own looks, in both its layers' parts.
        int k = layerOf(s.floor), i = x + y * part;
        Tile own = pieceTile == null ? null : pieceTile[k][i];
        if (own != null && !own.blockMotion && !own.renderSolid && s.floor > walk(pieceBottom[k][i]) - 0.6f && s.floor < walk(pieceTop[k][i]) + MazeLayers.PASSAGE)
            return copy(own);
        Tile t = new Tile();
        t.floorHeight = s.floor;
        t.ceilHeight = s.ceiling;
        int lf = layerOf(s.floor), lc = layerOf(s.ceiling - MazeLayers.PASSAGE);
        paint(t, band[lf], lc, x, y, s.room);
        // A furnished room's own floor and walls (MazeSets), as the maze has them.
        // A doorway is walled in its room's stone, so the wall over it is the room's, however tall the room.
        int way = doorwayOf[lf][i];
        if (way > 0) t.wallTex = t.wallBottomTex = band[lf].wall2;
        String set = s.room ? setAt(lf, x, y) : way > 0 && sets != null ? sets[way - 1] : null;
        if (set != null) {
            int pick = (int) ((Dungeon.mix(m.seed, 70, x + y * part) >> 5) & 0x7fffffff);
            String floorSkin = way > 0 ? null : MazeSets.floorOfSet(set, ruins(lf)), wallSkin = MazeSets.wallOfSet(set);
            if (floorSkin != null) {
                t.floorTex = MazeSets.one(floorSkin, pick);
                t.floorTexAtlas = MazeSets.atlas(floorSkin);
            }
            if (wallSkin != null) {
                t.wallTex = t.wallBottomTex = MazeSets.one(wallSkin, pick);
                t.wallTexAtlas = t.wallBottomTexAtlas = MazeSets.atlas(wallSkin);
            }
        }
        return t;
    }

    /** The set a room reaching layer k is furnished as, at a square in its box; null for none. */
    private String setAt(int k, int x, int y) {
        if (sets == null || x < MazeLayers.EDGE || y < MazeLayers.EDGE) return null;
        int i = (x - MazeLayers.EDGE) / MazeLayers.CELL, j = (y - MazeLayers.EDGE) / MazeLayers.CELL;
        if (i >= n || j >= n || m.roomAt[k][i + j * n] < 0) return null;
        int q = m.roomAt[k][i + j * n];
        MazeLayers.Room room = m.rooms.get(q);
        boolean in = x >= square(room.i) && x <= square(room.i + room.w - 1) + 1 && y >= square(room.j) && y <= square(room.j + room.d - 1) + 1;
        return in && room.top() <= k && k <= room.bottom ? sets[q] : null;
    }

    private boolean ruins(int k) {
        String t = template[k].theme == null ? "" : template[k].theme.toUpperCase(Locale.ROOT);
        return t.contains("UNDEAD") || t.contains("TEMPLE") || t.contains("RUIN");
    }

    private void paint(Tile t, Pit.Band ground, int roofLayer, int x, int y, boolean room) {
        int pick = (int) ((Dungeon.mix(m.seed, 70, x + y * part) >> 5) & 0x7fffffff);
        Pit.Band roof = band[roofLayer];
        t.floorTex = ground.floors[pick % ground.floors.length];
        t.floorTexAtlas = ground.atlasFloor;
        t.ceilTex = roof.ceil;
        t.ceilTexAtlas = roof.atlasCeil;
        t.wallTex = t.wallBottomTex = room ? ground.wall2 : ground.wall;
        t.wallTexAtlas = t.wallBottomTexAtlas = ground.atlasWall;
    }

    /** Rock in layer k's part: walled in the layer's stone, a room's other stone where a room's space in the band is beside it. */
    private Tile rock(int k, int x, int y, float low, float high) {
        // One of the game's rooms' own walls, in its two layers' parts.
        Tile own = pieceTile == null ? null : pieceTile[k][x + y * part];
        if (own != null && (own.blockMotion || own.renderSolid)) return copy(own);
        Tile t = Tile.NewSolidTile();
        boolean room = false;
        String set = null;
        for (int b = -1; b <= 1 && !room; b++) {
            for (int a = -1; a <= 1 && !room; a++) {
                if (x + a < 0 || y + b < 0 || x + a >= part || y + b >= part) continue;
                Space s = slice(x + a, y + b, low, high);
                room = s != null && s.room;
                if (room) set = setAt(k, x + a, y + b);   // a tall room's walls the same in every part it reaches
            }
        }
        t.wallTex = room ? band[k].wall2 : band[k].wall;
        t.wallTexAtlas = band[k].atlasWall;
        String wallSkin = set == null ? null : MazeSets.wallOfSet(set);
        if (wallSkin != null) {
            int pick = (int) ((Dungeon.mix(m.seed, 70, x + y * part) >> 5) & 0x7fffffff);
            t.wallTex = MazeSets.one(wallSkin, pick);
            t.wallTexAtlas = MazeSets.atlas(wallSkin);
        }
        return t;
    }

    // ------------------------------------------------------------------------------------------------ lights and markers

    /**
     * Each layer's markers, at local places: torches along its passages (none nearer another than 7.5), at a room's
     * corners and its gallery's ends, at both ends and the middle of each ramp, in each well; the orb's boss; and things to
     * find and fight, more the deeper the layer: a secret at the furthest dead end and loot at the next, piles at most of
     * the rest, then monsters (in rooms, often two together, or half the time in a passage), loot in rooms and piles, none
     * near the start, a ramp's end or the orb. A layer has a classic maze floor's monsters at the top, nearly twice them at
     * the bottom.
     */
    private List<Array<EditorMarker>> markers(Goal goal) {
        Random r = new Random(Dungeon.mix(m.seed, 610, 0));
        List<List<int[]>> lit = new ArrayList<List<int[]>>();
        List<Array<EditorMarker>> out = new ArrayList<Array<EditorMarker>>();
        for (int k = 0; k < layers; k++) {
            lit.add(new ArrayList<int[]>());
            out.add(new Array<EditorMarker>());
        }
        // Cells by a ramp's end, kept clear: a monster there would stand in the way on.
        boolean[][] byRamp = new boolean[layers][m.nn];
        for (MazeLayers.Ramp p : m.ramps) {
            if (!p.open || p.run.length == 0) continue;
            int[] d = MazeLayers.DIRS[p.dir];
            int hx = square(p.head % n), hy = square(p.head / n), fx = square(p.foot % n), fy = square(p.foot / n);
            lit.get(p.k).add(new int[] {hx, hy});
            lit.get(p.k + 1).add(new int[] {fx, fy});
            // Half way down, a metre over the lower walk: in the lower layer's band.
            lit.get(p.k + 1).add(new int[] {d[0] != 0 ? (d[0] > 0 ? hx + 6 : hx - 5) : hx, d[1] != 0 ? (d[1] > 0 ? hy + 6 : hy - 5) : hy});
            for (int c = 0; c < m.nn; c++) {
                if (Math.abs(c % n - p.head % n) + Math.abs(c / n - p.head / n) < 2) byRamp[p.k][c] = true;
                if (Math.abs(c % n - p.foot % n) + Math.abs(c / n - p.foot / n) < 2) byRamp[p.k + 1][c] = true;
            }
        }
        for (int q = 0; q < m.rooms.size(); q++) {
            MazeLayers.Room room = m.rooms.get(q);
            if (room.what == MazeLayers.GONE || pieceMade[q]) continue;   // the game's rooms bring their own lights
            int x0 = square(room.i), x1 = square(room.i + room.w - 1) + 1, y0 = square(room.j), y1 = square(room.j + room.d - 1) + 1;
            List<int[]> at = lit.get(room.bottom);
            at.add(new int[] {x0, y0});
            at.add(new int[] {x1, y1});
            if (room.w * room.d >= 9 || room.what == MazeLayers.ORB) {
                at.add(new int[] {x1, y0});
                at.add(new int[] {x0, y1});
            }
            if (room.gallery >= 0) {
                List<int[]> up = lit.get(room.gallery);
                if ((room.sides & MazeLayers.N) != 0) up.add(new int[] {x1, y0});
                if ((room.sides & MazeLayers.S) != 0) up.add(new int[] {x1, y1});
                if ((room.sides & MazeLayers.W) != 0) up.add(new int[] {x0, y1});
                if ((room.sides & MazeLayers.E) != 0) up.add(new int[] {x1, y1});
            }
        }
        for (int k = 0; k < layers; k++) {
            List<Integer> passages = new ArrayList<Integer>();
            for (int c = 0; c < n * n; c++) if (m.cell[k][c] == MazeLayers.PASS) passages.add(c);
            Collections.shuffle(passages, r);
            List<int[]> at = lit.get(k);
            for (int c : passages) {
                int x = square(c % n) + r.nextInt(2), y = square(c / n) + r.nextInt(2);
                boolean near = false;
                for (int[] q : at) near |= Math.hypot(q[0] - x, q[1] - y) < 7.5f;
                if (!near) at.add(new int[] {x, y});
            }
            for (int[] q : at) out.get(k).add(new EditorMarker(GenInfo.Markers.torch, q[0], q[1]));
            torches += at.size();
        }
        out.get(goal.orbFloor).add(new EditorMarker(GenInfo.Markers.boss, (int) goal.orbX, (int) goal.orbY));

        // Things to find and fight, by how far each cell is walked from the start.
        int[] far = m.distances(m.start);
        for (int k = 0; k < layers; k++) {
            Random dice = new Random(Dungeon.mix(m.seed, 620, k));
            Array<EditorMarker> to = out.get(k);
            boolean[] used = new boolean[m.nn];
            List<Integer> ends = new ArrayList<Integer>();
            for (int c = 0; c < m.nn; c++) if (far[k * m.nn + c] >= 5 && !m.holeAt[k][c] && m.deadEnd(k * m.nn + c)) ends.add(c);
            final int layer = k;
            Collections.sort(ends, (a, b) -> far[layer * m.nn + b] - far[layer * m.nn + a]);
            // More the deeper: the bottom layer has half as much again to find as the top, and three quarters again to fight.
            float deep = layers > 1 ? k / (float) (layers - 1) : 1f;
            int loot = Math.max(3, Math.round(m.nn / 70f * (1f + 0.5f * deep)));
            int ended = 0;
            for (int e = 0; e < ends.size(); e++) {
                int c = ends.get(e);
                int x = square(c % n) + dice.nextInt(2), y = square(c / n) + dice.nextInt(2);
                used[c] = true;
                if (loot > 0 && ended < Math.max(2, loot / 2)) {   // the furthest dead ends: the secret, then loot
                    to.add(new EditorMarker(e == 0 ? GenInfo.Markers.secret : GenInfo.Markers.loot, x, y));
                    loot--;
                    ended++;
                } else if (dice.nextFloat() < 0.6f) to.add(new EditorMarker(GenInfo.Markers.decorPile, x, y));   // and the rest seldom bare
            }
            List<Integer> places = new ArrayList<Integer>();
            for (int c = 0; c < m.nn; c++) {
                if (used[c] || far[k * m.nn + c] < 5 || byRamp[k][c] || m.holeAt[k][c] || m.rampAt[k][c] >= 0) continue;
                if (m.cell[k][c] == MazeLayers.PASS) places.add(c);
                else if (m.cell[k][c] == MazeLayers.ROOM && m.roomAt[k][c] >= 0) {
                    MazeLayers.Room q = m.rooms.get(m.roomAt[k][c]);
                    if (q.bottom == k && !pieceMade[m.roomAt[k][c]] && q.what != MazeLayers.START && q.what != MazeLayers.ORB && q.what != MazeLayers.WELL && q.what != MazeLayers.GONE) places.add(c);
                }
            }
            Collections.shuffle(places, dice);
            int fighters = Math.max(4, Math.round(m.nn / 36f * (1f + 0.75f * deep))), piles = Math.max(3, m.nn / 60);
            for (int c : places) {
                boolean room = m.cell[k][c] == MazeLayers.ROOM;
                int sx = dice.nextInt(2), sy = dice.nextInt(2), x = square(c % n) + sx, y = square(c / n) + sy;
                if (fighters > 0 && (room || dice.nextFloat() < 0.5f)) {
                    to.add(new EditorMarker(GenInfo.Markers.monster, x, y));
                    fighters--;
                    // In a room, often two together, on the cell's square across.
                    if (room && fighters > 0 && dice.nextFloat() < 0.45f) {
                        to.add(new EditorMarker(GenInfo.Markers.monster, square(c % n) + 1 - sx, square(c / n) + 1 - sy));
                        fighters--;
                    }
                } else if (loot > 0 && room) {
                    to.add(new EditorMarker(GenInfo.Markers.loot, x, y));
                    loot--;
                } else if (piles > 0) {
                    to.add(new EditorMarker(GenInfo.Markers.decorPile, x, y));
                    piles--;
                }
            }
        }
        return out;
    }

    /** What each plain room is furnished as, by its theme (the theme of the layer it stands on), none the same twice on a floor while others suit. */
    private void pickSets() {
        sets = new String[m.rooms.size()];
        Random r = new Random(Dungeon.mix(m.seed, 671, 0));
        Map<Integer, List<String>> had = new java.util.HashMap<Integer, List<String>>();
        for (int q = 0; q < m.rooms.size(); q++) {
            MazeLayers.Room room = m.rooms.get(q);
            if (room.what != MazeLayers.PLAIN && room.what != MazeLayers.LOW || pieceMade[q]) continue;
            List<String> bag = had.get(room.bottom / 2);
            if (bag == null) had.put(room.bottom / 2, bag = new ArrayList<String>());
            sets[q] = MazeSets.pick(template[room.bottom].theme, bag, room.w, room.d, r);
            setCounts.merge(sets[q], 1, Integer::sum);
            if (Main.TEST) setPlaces.add((char) ('A' + room.bottom) + " " + square(room.i + room.w / 2) + "," + square(room.j + room.d / 2) + " " + sets[q]);
        }
    }

    /** Layer k's rooms furnished as the downward maze's are (MazeSets), each by its set, kept off the markers, the start and the orb. */
    private void furnish(int k, Level made, Array<EditorMarker> marks) {
        Sets f = new Sets(k, made, new Random(Dungeon.mix(m.seed, 670, k)));
        for (EditorMarker e : marks) if (e.x >= 0 && e.y >= 0 && e.x < part && e.y < part) f.taken[f.at(e.x, e.y)] = true;
        if (k == 0) {
            for (int b = -1; b <= 1; b++) for (int a = -1; a <= 1; a++) f.keep((int) startX + a, (int) startY + b);
            int y = square(m.rooms.get(m.startRoom).j + 1);
            for (int b = -1; b <= 1; b++) for (int x = 0; x <= MazeLayers.EDGE; x++) f.keep(x, y + b);   // before the way out
        }
        MazeLayers.Room orb = m.rooms.get(m.orbRoom);
        if (k == orb.bottom) {
            int x = square(orb.i + orb.w / 2), y = square(orb.j + orb.d / 2);
            for (int b = -2; b <= 2; b++) for (int a = -2; a <= 2; a++) f.keep(x + a, y + b);
        }
        for (int q = 0; q < m.rooms.size(); q++) if (m.rooms.get(q).bottom == k && f.box(q) != null) f.room(q);
        f.dress(nicheList.get(k), meets.get(k), 12);
        furnished += f.props;
    }

    /** One layer's squares as the rooms' furnishing asks for them (MazeSets): rock, passages, rooms, their ways in. */
    private final class Sets extends MazeSets {
        private final int k;
        private final byte[] kind;
        private final int[] roomOf;
        private final float[] floor, roof;
        private final boolean[] hole;
        private final String theme;

        Sets(int k, Level made, Random r) {
            super(made, r, part);
            this.k = k;
            int all = part * part;
            kind = new byte[all];
            roomOf = new int[all];
            floor = new float[all];
            roof = new float[all];
            hole = new boolean[all];
            java.util.Arrays.fill(roomOf, -1);
            String t = template[k].theme;
            theme = t == null ? "" : t.toUpperCase(Locale.ROOT);
            float low = layout.bandLow(k), high = layout.bandHigh(k);
            for (int y = 0; y < part; y++) {
                for (int x = 0; x < part; x++) {
                    int i = x + y * part;
                    Space s = slice(x, y, low, high);
                    if (s == null) {
                        kind[i] = MazeShape.ROCK;
                        continue;
                    }
                    floor[i] = s.floor;
                    roof[i] = Math.min(s.ceiling, walk(k) + MazeShape.TOP);
                    if (layerOf(s.floor) != k) {   // a well's hole, a tall room seen from above it: open, not walked on
                        kind[i] = MazeShape.PASSAGE;
                        hole[i] = true;
                    } else if (noThings[k][i] || ledge[k][i] || doorwayOf[k][i] > 0 || inPiece(k, x, y)) kind[i] = MazeShape.DOOR;   // kept clear
                    else {
                        int q = cellRoom(x, y);
                        if (s.room && q >= 0) {
                            kind[i] = MazeShape.ROOM;
                            roomOf[i] = q;
                        } else kind[i] = MazeShape.PASSAGE;
                    }
                }
            }
            // A passage's square beside a room's is its way in.
            for (int y = 0; y < part; y++) {
                for (int x = 0; x < part; x++) {
                    int i = x + y * part;
                    if (kind[i] != MazeShape.PASSAGE || hole[i]) continue;
                    for (int[] d : Maze.DIRS) if (kindAt(x + d[0], y + d[1]) == MazeShape.ROOM) kind[i] = MazeShape.DOOR;
                }
            }
        }

        /** The room on this layer, standing on it, whose box holds a square; -1 for none. */
        private int cellRoom(int x, int y) {
            if (x < MazeLayers.EDGE || y < MazeLayers.EDGE) return -1;
            int i = (x - MazeLayers.EDGE) / MazeLayers.CELL, j = (y - MazeLayers.EDGE) / MazeLayers.CELL;
            if (i >= n || j >= n) return -1;
            int q = m.roomAt[k][i + j * n];
            if (q < 0) return -1;
            MazeLayers.Room room = m.rooms.get(q);
            boolean in = x >= square(room.i) && x <= square(room.i + room.w - 1) + 1 && y >= square(room.j) && y <= square(room.j + room.d - 1) + 1;
            return in && room.bottom == k ? q : -1;
        }

        void keep(int x, int y) {
            if (x >= 0 && y >= 0 && x < part && y < part) taken[at(x, y)] = true;
        }

        @Override
        int at(int x, int y) {
            return x + y * part;
        }

        @Override
        int kindAt(int x, int y) {
            return x < 0 || y < 0 || x >= part || y >= part ? MazeShape.ROCK : kind[x + y * part];
        }

        @Override
        byte lookAt(int x, int y) {
            return MazeShape.PLAIN;
        }

        @Override
        int roomAt(int x, int y) {
            return x < 0 || y < 0 || x >= part || y >= part ? -1 : roomOf[x + y * part];
        }

        @Override
        float walkZ() {
            return walk(k);
        }

        @Override
        float roofZ(int x, int y) {
            return roof[x + y * part];
        }

        /** Under the roof of a room one layer high. */
        @Override
        float lampZ(int q) {
            return Math.min(walk(k) + 1.9f, walk(m.rooms.get(q).top()) + MazeLayers.PASSAGE - 0.35f);
        }

        @Override
        boolean cave() {
            return theme.contains("CAVE");
        }

        @Override
        boolean sewer() {
            return theme.contains("SEWER");
        }

        @Override
        boolean ruins() {
            return theme.contains("UNDEAD") || theme.contains("TEMPLE") || theme.contains("RUIN");
        }

        @Override
        String setOf(int q) {
            return sets[q];
        }

        @Override
        int whatOf(int q) {
            MazeLayers.Room room = m.rooms.get(q);
            if (pieceMade[q]) return Maze.PIECE;
            switch (room.what) {
                case MazeLayers.START: return Maze.START;
                case MazeLayers.ORB: return Maze.ORB;
                case MazeLayers.WELL: return Maze.WELL;
                case MazeLayers.PLAIN: case MazeLayers.LOW: return Maze.PLAIN;
                default: return Maze.PIECE;   // gone, or one of the game's rooms or our caverns not made: nothing put in
            }
        }

        @Override
        boolean keptAt(int x, int y) {
            return false;
        }

        @Override
        boolean holeAt(int x, int y) {
            return x < 0 || y < 0 || x >= part || y >= part || hole[x + y * part];
        }

        @Override
        List<int[]> squares(int q) {
            MazeLayers.Room room = m.rooms.get(q);
            List<int[]> out = new ArrayList<int[]>();
            for (int y = square(room.j); y <= square(room.j + room.d - 1) + 1; y++) {
                for (int x = square(room.i); x <= square(room.i + room.w - 1) + 1; x++) {
                    if (kindAt(x, y) == MazeShape.ROOM && roomOf[x + y * part] == q && !off(x, y)) out.add(new int[] {x, y});
                }
            }
            return out;
        }

        @Override
        float ground(int x, int y) {
            return floor[x + y * part];
        }

        @Override
        boolean off(int x, int y) {
            return !owns(k, x, y) || ledge[k][x + y * part];
        }
    }

    /**
     * Layer k finished as the maze finishes a floor: its squares in a level of their own, pasted into its theme's, which
     * then makes its surprises, prefabs, decoration and markers' things; what may not stay is taken away (owns), traps put
     * in, and all of it copied into the level, the squares other parts share as made (the game's painting picks at random).
     */
    private void finish(int k, Array<EditorMarker> marks, int bigW, int bigH) throws Exception {
        int ox = layout.originX[k], oy = layout.originY[k];
        float low = layout.bandLow(k), high = layout.bandHigh(k);
        Level made = Finishing.blank(part, part);
        for (int y = 0; y < part; y++) {
            for (int x = 0; x < part; x++) {
                Space s = slice(x, y, low, high);
                made.setTile(x, y, s == null ? rock(k, x, y, low, high) : tile(s, x, y));
            }
        }
        made.editorMarkers.addAll(marks);
        made.editorMarkers.addAll(pieceMarks.get(k));
        for (Entity e : pieceThings.get(k)) made.entities.add(e);
        furnish(k, made, marks);
        hang(k, made);
        Level w = template[k];
        Finishing.paste(w, made, bigW, bigH, ox, oy, DungeonGenerator.GetGenData(w.theme));
        Dungeon.seedAll(Dungeon.mix(m.seed, 7, k));
        Random dice = new Random(Dungeon.mix(m.seed, 8, k));
        Finishing.keepThings(w, dice);
        settings.apply(w, Dungeon.mix(m.seed, 9, k));
        Finishing.Steps steps = Finishing.gameSteps(w);
        steps.keepClear.add(new Vector2(ox + startX, oy + startY));
        for (MazeLayers.Ramp p : m.ramps) {
            if (!p.open || p.run.length == 0) continue;
            if (p.k == k) steps.keepClear.add(new Vector2(ox + square(p.head % n), oy + square(p.head / n)));
            if (p.k + 1 == k) steps.keepClear.add(new Vector2(ox + square(p.foot % n), oy + square(p.foot / n)));
        }
        traps += Finishing.traps(w, ox, oy, part, part, steps, (x, y) -> !alone(k, x - ox, y - oy) || doorway(k, x - ox, y - oy), dice);
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e instanceof Light) continue;
                int x = (int) Math.floor(e.x) - ox, y = (int) Math.floor(e.y) - oy;
                boolean loose = e instanceof com.interrupt.dungeoneer.entities.Monster || e instanceof com.interrupt.dungeoneer.entities.Item
                        || e instanceof com.interrupt.dungeoneer.entities.Breakable || e instanceof com.interrupt.dungeoneer.entities.Door;
                // What one of the game's rooms brought, or the game put in one, is its own to place, as in the maze.
                // In one of the game's rooms, which is two layers high, a thing is on the layer whose band it stands in.
                boolean out = inPiece(k, x, y) ? pieceLayer(k, x, y, e.z) != k : !owns(k, x, y) || e.isSolid && !loose && !roomy(k, x, y)
                        || doorway(k, x, y) && !(e instanceof com.interrupt.dungeoneer.entities.Door);   // nothing in a doorway but its door
                if (out) {
                    list.removeIndex(i);
                    thingsOff++;
                    if (Main.TEST) offKinds.merge(e.getClass().getSimpleName() + (owns(k, x, y) ? " solid" : x >= 0 && y >= 0 && x < part && y < part && slice(x, y, low, high) == null ? " rock" : " notOwned"), 1, Integer::sum);
                } else if (e instanceof com.interrupt.dungeoneer.entities.Monster) monsters++;
                else if (e instanceof com.interrupt.dungeoneer.entities.Item) items++;
                else props++;
            }
        }
        for (int y = 0; y < part; y++) {
            for (int x = 0; x < part; x++) {
                // A square another part shares is made again: the game's steps change the squares they are given.
                Tile t = alone(k, x, y) ? w.getTileOrNull(ox + x, oy + y) : null;
                if (t == null) {
                    Space q = slice(x, y, low, high);
                    t = q == null ? rock(k, x, y, low, high) : tile(q, x, y);
                }
                level.setTile(ox + x, oy + y, t);
            }
        }
        level.entities.addAll(w.entities);
        level.non_collidable_entities.addAll(w.non_collidable_entities);
        level.static_entities.addAll(w.static_entities);
        w.editorMarkers.clear();
    }

    private boolean doorway(int k, int x, int y) {
        return x >= 0 && y >= 0 && x < part && y < part && doorwayOf[k][x + y * part] > 0;
    }

    /** Whether a thing may stand on layer k's local square: open, its floor on layer k, and not a ramp's, a stair's or by a hole. */
    private boolean owns(int k, int x, int y) {
        if (x < 0 || y < 0 || x >= part || y >= part || noThings[k][x + y * part]) return false;
        Space s = slice(x, y, layout.bandLow(k), layout.bandHigh(k));
        return s != null && layerOf(s.floor) == k;
    }

    /** Whether layer k's local square is in no other part: its space within the layer's band. */
    private boolean alone(int k, int x, int y) {
        if (x < 0 || y < 0 || x >= part || y >= part) return false;
        Space s = slice(x, y, layout.bandLow(k), layout.bandHigh(k));
        return s == null || s.floor >= layout.bandLow(k) - 0.01f && s.ceiling <= layout.bandHigh(k) + 0.01f;
    }

    /** Whether something solid may stand on layer k's square: every square round it rock or a room's floor on k, none a ledge, a passage or a way on. */
    private boolean roomy(int k, int x, int y) {
        for (int b = -1; b <= 1; b++) {
            for (int a = -1; a <= 1; a++) {
                int qx = x + a, qy = y + b;
                if (qx < 0 || qy < 0 || qx >= part || qy >= part) continue;
                Space s = slice(qx, qy, layout.bandLow(k), layout.bandHigh(k));
                if (s == null) continue;
                if (!s.room || layerOf(s.floor) != k || ledge[k][qx + qy * part] || noThings[k][qx + qy * part]) return false;
            }
        }
        return true;
    }

    /**
     * A light near squares that another part has too (a ramp's steps, a tall room, a well) lights them in that part as
     * well: a copy goes in each part whose band such a square's space reaches, within the light's reach, and neither the
     * light nor its copies cast shadows (the game traces shadows through the squares of the part, which differ). So such
     * a square is lit the same whichever part draws it. Other lights stay in their own part, casting shadows as the game's
     * do.
     */
    private void shareLights() {
        List<Light> all = new ArrayList<Light>();
        for (Array<Entity> list : Dungeon.lists(level)) for (Entity e : list) if (e instanceof Light) all.add((Light) e);
        for (Light l : all) {
            int k = layout.floorAt(l.x, l.y);
            if (k < 0) continue;
            float lx = l.x - layout.originX[k], ly = l.y - layout.originY[k];
            float low = layout.bandLow(k), high = layout.bandHigh(k);
            boolean[] reaches = new boolean[layers];
            int reach = (int) Math.ceil(l.range);
            for (int y = (int) Math.floor(ly) - reach; y <= (int) Math.floor(ly) + reach; y++) {
                for (int x = (int) Math.floor(lx) - reach; x <= (int) Math.floor(lx) + reach; x++) {
                    if (x < 0 || y < 0 || x >= part || y >= part) continue;
                    Space s = slice(x, y, low, high);
                    if (s == null) continue;
                    for (int j = 0; j < layers; j++) if (j != k && s.floor < layout.bandHigh(j) && s.ceiling > layout.bandLow(j)) reaches[j] = true;
                }
            }
            boolean any = false;
            for (int j = 0; j < layers; j++) {
                if (!reaches[j]) continue;
                any = true;
                Light copy = new Light(l.x - layout.originX[k] + layout.originX[j], l.y - layout.originY[k] + layout.originY[j], l.z, new Color(l.lightColor), l.range, l.lightFullHeight, false);
                level.non_collidable_entities.add(copy);
                lightsCopied++;
            }
            if (any) {
                l.shadowTiles = false;
                lightsShared++;
            }
        }
    }
}
