package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.generator.GenInfo;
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
 * Not yet: monsters and loot, the game's decoration and rooms, our caverns (their slots are plain tall rooms), doors. The
 * lights are the game's torches, by its markers, and a light near squares another part shares is put in that part too,
 * casting no shadows in either, so a crossing sees the same light on both sides.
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
    int lightsShared, lightsCopied, torches;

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
        Main.log(String.format(Locale.ROOT, "the maze in layers: %s; %d torches, %d lights shared with other parts (%d copies); the level %d by %d squares; planned in %d ms, built in %d ms",
                m.describe(), b.torches, b.lightsShared, b.lightsCopied, b.level.width, b.level.height, (planned - began) / 1000000L, (System.nanoTime() - planned) / 1000000L));
        Main.log(b.layout.goal.toString());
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
        level = Finishing.blank(cols * part, rows * part);
        for (int k = 0; k < layers; k++) {
            Loading.floor("Digging", k, layers);
            float low = layout.bandLow(k), high = layout.bandHigh(k);
            for (int y = 0; y < part; y++) {
                for (int x = 0; x < part; x++) {
                    Space s = slice(x, y, low, high);
                    level.setTile(ox[k] + x, oy[k] + y, s == null ? rock(k, x, y, low, high) : tile(s, x, y));
                }
            }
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

        markers(goal);
        Goal.inFrontOfDoor(level, ox[0], oy[0], goal.exitX, goal.exitY, 1, 0, true);
        goal.makeDoor(level, ox[0], oy[0]);
        shareLights();
    }

    // ------------------------------------------------------------------------------------------------ the columns

    /** The plan laid out as columns of open spaces. */
    private void lay() {
        columns.clear();
        for (int i = 0; i < part * part; i++) columns.add(new ArrayList<Space>());
        float pass = MazeLayers.PASSAGE;
        // Passages, and the walls between cells joined on a layer.
        for (int k = 0; k < layers; k++) {
            float g = walk(k);
            for (int c = 0; c < n * n; c++) {
                int i = c % n, j = c / n;
                if (m.cell[k][c] == MazeLayers.PASS) open(square(i), square(i) + 1, square(j), square(j) + 1, g, g + pass, false);
                if (m.east[k][c]) open(square(i) + 2, square(i) + 2, square(j), square(j) + 1, g, g + pass, false);
                if (m.south[k][c]) open(square(i), square(i) + 1, square(j) + 2, square(j) + 2, g, g + pass, false);
            }
        }
        for (MazeLayers.Room q : m.rooms) if (q.what != MazeLayers.GONE) room(q);
        for (MazeLayers.Ramp p : m.ramps) if (p.open && p.run.length > 0) ramp(p);
        // Wells: each room's floor holed into the room below, the holes smaller going down so all are seen from the top.
        for (int r = 0; r < m.rooms.size(); r++) {
            MazeLayers.Room q = m.rooms.get(r);
            if (q.what == MazeLayers.GONE || m.wellBelow(r) < 0) continue;
            int below = 0;
            for (int b = m.wellBelow(r); b >= 0; b = m.wellBelow(b)) below++;
            int size = Math.max(3, Math.min(7, 1 + 2 * below)), half = size / 2;
            int cx = (square(q.i) + square(q.i + q.w - 1) + 1) / 2, cy = (square(q.j) + square(q.j + q.d - 1) + 1) / 2;
            open(cx - half, cx + half, cy - half, cy + half, walk(q.bottom + 1), walk(q.bottom) + pass, true);
        }
        // Holes at the ends of passages, into the passage below.
        for (int[] h : m.holes) {
            int i = h[1] % n, j = h[1] / n;
            open(square(i), square(i) + 1, square(j), square(j) + 1, walk(h[0] + 1), walk(h[0]) + pass, false);
        }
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
        if ((q.sides & MazeLayers.N) != 0) solid(x0, x1, y0, y0 + 1, under, g);
        if ((q.sides & MazeLayers.S) != 0) solid(x0, x1, y1 - 1, y1, under, g);
        if ((q.sides & MazeLayers.W) != 0) solid(x0, x0 + 1, y0, y1, under, g);
        if ((q.sides & MazeLayers.E) != 0) solid(x1 - 1, x1, y0, y1, under, g);
        if (q.bridge == 1) solid(square(q.i + q.w / 2), square(q.i + q.w / 2) + 1, y0, y1, under, g);
        if (q.bridge == 0) solid(x0, x1, square(q.j + q.d / 2), square(q.j + q.d / 2) + 1, under, g);
        // The stair: from the ledge's edge, STEPS squares, each a step lower, the last the floor itself.
        int steps = MazeLayers.STEPS;
        for (int a = 1; a < steps; a++) {
            float h = g - MazeLayers.STEP * a;
            if (ns) {
                int sx = square(q.i + 1), sy = (q.sides & MazeLayers.N) != 0 ? y0 + 1 + a : y1 - 1 - a;
                solid(sx, sx + 1, sy, sy, floor - 0.01f, h);   // two squares wide: the cell's
            } else {
                int sy = square(q.j + 1), sx = (q.sides & MazeLayers.W) != 0 ? x0 + 1 + a : x1 - 1 - a;
                solid(sx, sx, sy, sy + 1, floor - 0.01f, h);
            }
        }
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

    /** An open square: its space's heights, its floor in the look of the layer it is on, its roof in the look of the layer it is under. */
    private Tile tile(Space s, int x, int y) {
        Tile t = new Tile();
        t.floorHeight = s.floor;
        t.ceilHeight = s.ceiling;
        int lf = layerOf(s.floor), lc = layerOf(s.ceiling - MazeLayers.PASSAGE);
        paint(t, band[lf], lc, x, y, s.room);
        return t;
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
        Tile t = Tile.NewSolidTile();
        boolean room = false;
        for (int b = -1; b <= 1 && !room; b++) {
            for (int a = -1; a <= 1 && !room; a++) {
                if (x + a < 0 || y + b < 0 || x + a >= part || y + b >= part) continue;
                Space s = slice(x + a, y + b, low, high);
                room = s != null && s.room;
            }
        }
        t.wallTex = room ? band[k].wall2 : band[k].wall;
        t.wallTexAtlas = band[k].atlasWall;
        return t;
    }

    // ------------------------------------------------------------------------------------------------ lights and markers

    /**
     * The game's markers: torches along each layer's passages (none nearer another than 7.5), at a room's corners and its
     * gallery's ends, at both ends and the middle of each ramp, in each well; and the orb's boss. Turned into things by the
     * game (its addEntitiesFromMarkers), each floor's layers with their own theme's torches.
     */
    private void markers(Goal goal) throws Exception {
        Map<Integer, Array<EditorMarker>> byTemplate = new LinkedHashMap<Integer, Array<EditorMarker>>();
        Random r = new Random(Dungeon.mix(m.seed, 610, 0));
        List<List<int[]>> lit = new ArrayList<List<int[]>>();
        for (int k = 0; k < layers; k++) lit.add(new ArrayList<int[]>());
        for (MazeLayers.Ramp p : m.ramps) {
            if (!p.open || p.run.length == 0) continue;
            int[] d = MazeLayers.DIRS[p.dir];
            int hx = square(p.head % n), hy = square(p.head / n), fx = square(p.foot % n), fy = square(p.foot / n);
            lit.get(p.k).add(new int[] {hx, hy});
            lit.get(p.k + 1).add(new int[] {fx, fy});
            // Half way down, a metre over the lower walk: in the lower layer's band.
            lit.get(p.k + 1).add(new int[] {d[0] != 0 ? (d[0] > 0 ? hx + 6 : hx - 5) : hx, d[1] != 0 ? (d[1] > 0 ? hy + 6 : hy - 5) : hy});
        }
        for (int q = 0; q < m.rooms.size(); q++) {
            MazeLayers.Room room = m.rooms.get(q);
            if (room.what == MazeLayers.GONE) continue;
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
        }
        for (int k = 0; k < layers; k++) {
            int key = Math.min(layers - 1, k / 2);
            Array<EditorMarker> out = byTemplate.get(key);
            if (out == null) byTemplate.put(key, out = new Array<EditorMarker>());
            for (int[] q : lit.get(k)) out.add(new EditorMarker(GenInfo.Markers.torch, layout.originX[k] + q[0], layout.originY[k] + q[1]));
            if (k == goal.orbFloor) out.add(new EditorMarker(GenInfo.Markers.boss, layout.originX[k] + goal.orbX, layout.originY[k] + goal.orbY));
        }
        Method markers = Level.class.getDeclaredMethod("addEntitiesFromMarkers", Array.class, Array.class, Boolean[].class, Array.class,
                GenTheme.class, int.class, int.class);
        markers.setAccessible(true);
        Boolean[] trapAllowed = new Boolean[level.width * level.height];
        java.util.Arrays.fill(trapAllowed, Boolean.TRUE);
        for (Map.Entry<Integer, Array<EditorMarker>> e : byTemplate.entrySet()) {
            GenTheme theme = DungeonGenerator.GetGenData(template[e.getKey() * 2 < layers ? e.getKey() * 2 : layers - 1].theme);
            level.genTheme = theme;
            Dungeon.seedAll(Dungeon.mix(m.seed, 611, e.getKey()));
            markers.invoke(level, e.getValue(), new Array<Vector2>(), trapAllowed, new Array<Vector2>(), theme, 0, 0);
            for (EditorMarker q : e.getValue()) if (q.type == GenInfo.Markers.torch) torches++;
        }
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
