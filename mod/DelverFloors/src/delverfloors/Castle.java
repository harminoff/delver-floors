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
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.generator.GenInfo;
import com.interrupt.dungeoneer.generator.GenTheme;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.helpers.TileEdges;
import com.interrupt.managers.EntityManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The castle (CASTLE.md): a keep sunk in the ground, gone into at the top (the story's stands on it, and is gone up:
 * Settings.rises, the start on the lowest floor and the orb's place on the highest), every floor packed with rooms that share their
 * walls and open straight into one another by doors, with no passages. Each floor is a storey with a use, from the
 * gatehouse down to the crypts, and its rooms are what that storey would have. Planned by CastlePlan, furnished by
 * CastleSets, with the game's own hand-made rooms among them (CastleRooms), and finished as the maze's floors are (Maze.finish).
 */
final class Castle {
    static final String NAME = "Custom Game: Castle";

    final CastlePlan plan;
    final Settings settings;
    Layout layout;
    Level level;
    float startX, startY;
    private final int part, floors;
    private final Level[] template;
    private final int[] monsters, items, lights, doors, props;
    private int lightsShared;
    /** The game's rooms on each floor, by the plan's; and, once the game has painted a floor, its squares as painted. */
    private final List<Map<Integer, CastleRooms.Placed>> handmade = new ArrayList<Map<Integer, CastleRooms.Placed>>();
    private final Tile[][] painted;
    private final CastleRooms rooms;

    private Castle(Settings settings) {
        this.settings = settings;
        plan = CastlePlan.plan(settings);
        part = plan.part;
        floors = plan.floors;
        template = new Level[floors];
        monsters = new int[floors];
        items = new int[floors];
        lights = new int[floors];
        doors = new int[floors];
        props = new int[floors];
        painted = new Tile[floors][];
        rooms = new CastleRooms(this);
        for (int k = 0; k < floors; k++) handmade.add(new HashMap<Integer, CastleRooms.Placed>());
    }

    static Castle build(Settings settings) throws Exception {
        long began = System.nanoTime();
        Main.log("making a castle of " + settings.floors + " floors with seed " + settings.seed);
        Castle c = new Castle(settings);
        c.make();
        for (CastlePlan.Floor f : c.plan.floor) {
            int k = f.index;
            Main.log(String.format(Locale.ROOT, "floor %s: %s (%s), %d rooms, %d doorways, the way on %d rooms from the way in, %d monsters, %d items, %d lights, %d doors, %d props, the game's rooms: %s",
                    Layout.name(k), f.storey.name, c.template[k].theme, f.walkedTo(), f.doors.size(), f.rooms.get(f.on >= 0 ? f.on : c.plan.orbRoom).far,
                    c.monsters[k], c.items[k], c.lights[k], c.doors[k], c.props[k], c.names(k)));
        }
        Main.log("the game's rooms in the castle: " + c.rooms.refused + " tried and not used, " + c.rooms.empty + " places without one");
        Main.log("the castle is " + c.level.width + " by " + c.level.height + " squares, " + c.plan.holes.size() + " halls two floors high, " + c.lightsShared
                + " lights shared; made in " + (System.nanoTime() - began) / 1000000L + " ms");
        Main.log(c.layout.goal.toString());
        return c;
    }

    // ------------------------------------------------------------------------------------------------ the whole

    /** The game's level each floor is made like, in the order the player comes to them: as deep as any style's, but of its storey's theme, unless the player chose one. */
    private void pickTemplates() {
        Map<String, List<Level>> of = new HashMap<String, List<Level>>();
        for (int k = 0; k < floors; k++) {
            String theme = "all".equals(settings.theme) ? plan.floor[k].storey.theme : settings.theme;
            if (!of.containsKey(theme)) {
                Settings s = settings.copy();
                s.theme = theme;
                of.put(theme, s.templates(false));
            }
            template[k] = of.get(theme).get(plan.before(k));
        }
    }

    private void make() throws Exception {
        Dungeon.seedAll(Dungeon.mix(plan.seed, 999, 0));
        pickTemplates();
        int cols = Pit.columns(floors, Math.min(5, Dungeon.MAX_ROW / part)), rows = (floors + cols - 1) / cols;
        int bigW = cols * part, bigH = rows * part;
        int[] slotOf = Pit.placeParts(floors, cols);
        int[] ox = new int[floors], oy = new int[floors], width = new int[floors], depth = new int[floors];
        float[] split = new float[Math.max(0, floors - 1)], cross = new float[Math.max(0, floors - 1)];
        Goal goal = new Goal();
        goal.depths = new int[floors];
        for (int k = 0; k < floors; k++) {
            goal.depths[k] = template[k].dungeonLevel;
            ox[k] = (slotOf[k] % cols) * part;
            oy[k] = (slotOf[k] / cols) * part;
            width[k] = depth[k] = part;
            if (k + 1 == floors) continue;
            split[k] = CastlePlan.walk(k) - CastlePlan.SPLIT_BELOW;
            cross[k] = CastlePlan.walk(k) - CastlePlan.CROSS_BELOW;
        }
        layout = new Layout(ox, oy, width, depth, split, cross);
        List<int[]> links = new ArrayList<int[]>();
        for (CastlePlan.Stair s : plan.stairs) links.add(new int[] {s.upper, s.x0, s.y0, CastlePlan.TOWER, CastlePlan.TOWER});
        for (CastlePlan.Hole h : plan.holes) links.add(new int[] {h.upper, h.x, h.y, h.w, h.d});
        int[][] t = new int[5][links.size()];
        for (int i = 0; i < links.size(); i++) for (int q = 0; q < 5; q++) t[q][i] = links.get(i)[q];
        layout.withLinks(t[0], t[1], t[2], t[3], t[4]);
        layout.kind = Settings.CASTLE;
        layout.seed = plan.seed;
        layout.settings = settings;
        layout.goal = goal;
        float dim = 0.1f * settings.light;
        layout.ambient = new float[] {dim, dim * 0.95f, dim * 1.05f};

        level = Finishing.blank(bigW, bigH);
        for (int k = 0; k < floors; k++) {
            Loading.floor("Building", k, floors);
            Level w = finish(k, bigW, bigH, goal);
            for (int y = oy[k]; y < oy[k] + part; y++) {
                for (int x = ox[k]; x < ox[k] + part; x++) {
                    Tile tile = w.getTileOrNull(x, y);
                    if (tile != null) level.setTile(x, y, tile);
                }
            }
            level.entities.addAll(w.entities);
            level.non_collidable_entities.addAll(w.non_collidable_entities);
            level.static_entities.addAll(w.static_entities);
        }
        Level top = template[plan.start()];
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
        shareLights(links);
    }

    /**
     * A light in a stair's tower or over a hall's hole lights both floors' parts of it, so that nothing held changes at a
     * crossing. The copy casts shadows as the first does: those squares are the same in both parts, and the walls round
     * them too, so neither shines through a wall into the room beside it.
     */
    private void shareLights(List<int[]> links) {
        List<Light> copies = new ArrayList<Light>();
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (!(e instanceof Light)) continue;
                Light l = (Light) e;
                int k = layout.floorAt(l.x, l.y);
                if (k < 0) continue;
                float lx = l.x - layout.originX[k], ly = l.y - layout.originY[k];
                for (int[] q : links) {
                    if (k != q[0] && k != q[0] + 1 || lx < q[1] || ly < q[2] || lx >= q[1] + q[3] || ly >= q[2] + q[4]) continue;
                    int other = k == q[0] ? k + 1 : k - 1;
                    Light copy = new Light(l.x + layout.shiftX(k, other), l.y + layout.shiftY(k, other), l.z, new Color(l.lightColor), l.range, l.lightFullHeight, l.shadowTiles);
                    copy.invertLight = l.invertLight;
                    copy.on = l.on;
                    copy.isActive = l.isActive;
                    copies.add(copy);
                }
            }
        }
        for (Light l : copies) level.non_collidable_entities.add(l);
        lightsShared = copies.size();
    }

    // ------------------------------------------------------------------------------------------------ squares

    String themeOf(int k) {
        return template[k].theme;
    }

    private String names(int k) {
        StringBuilder out = new StringBuilder();
        for (CastlePlan.Room q : plan.floor[k].rooms) {
            CastleRooms.Placed p = handmade.get(k).get(q.id);
            if (p != null) out.append(out.length() > 0 ? ", " : "").append(p.name).append(" at ").append(q.x0).append(",").append(q.y0);
        }
        return out.length() == 0 ? "none" : out.toString();
    }

    /** The game's room a local square of floor k is inside (not in its wall), or null. */
    CastleRooms.Placed roomOfGame(int k, int x, int y) {
        if (x < 0 || y < 0 || x >= part || y >= part || handmade.get(k).isEmpty()) return null;
        return handmade.get(k).get(plan.floor[k].room[plan.at(x, y)]);
    }

    /** Whether a local square of floor k is rock inside one of the game's rooms, which the plan knows nothing of. */
    boolean rockOfGame(int k, int x, int y) {
        CastleRooms.Placed p = roomOfGame(k, x, y);
        if (p == null) return false;
        Tile t = p.at(x, y);
        return t == null || t.blockMotion || t.renderSolid;
    }

    /** Ground at floor k's height with so much room over it, for a way into one of the game's rooms, its walls as the rock's that was there. */
    Tile ground(int k, Tile was, float high) {
        int look = look(k);
        Tile t = open(CastlePlan.walk(k), CastlePlan.walk(k) + high, CastleSets.floor("", look), CastleSets.roof("", look), CastleSets.wall("", look), 0);
        if (was != null) {
            t.wallTex = was.wallTex;
            t.wallTexAtlas = was.wallTexAtlas;
        }
        return t;
    }

    private static final int[][] SIDES = {{0, -1}, {0, 1}, {1, 0}, {-1, 0}};

    private static boolean has(String theme, String... any) {
        String t = theme == null ? "" : theme.toUpperCase(Locale.ROOT);
        for (String one : any) if (t.contains(one)) return true;
        return false;
    }

    /** What floor k's stone is like: one of CastleSets' looks. */
    int look(int k) {
        String t = template[k].theme;
        return has(t, "CAVE") ? CastleSets.CAVE : has(t, "SEWER") ? CastleSets.SEWER : has(t, "UNDEAD", "TEMPLE", "RUIN") ? CastleSets.RUINS : CastleSets.DUNGEON;
    }

    private int pick(int x, int y) {
        return (int) ((Dungeon.mix(plan.seed, 70, x + y * part) >> 5) & 0x7fffffff);
    }

    /** How a wall is faced towards the room that has a local square of floor k; null where that is a doorway or rock. */
    private String wallAt(int k, int x, int y) {
        if (x < 0 || y < 0 || x >= part || y >= part) return null;
        CastlePlan.Stair s = plan.stairAt(k, x, y);
        if (s != null) return s.level(x, y) < 0 ? null : CastleSets.wall("stairs", look(s.upper));
        CastlePlan.Floor f = plan.floor[k];
        int i = plan.at(x, y);
        if (f.kind[i] != MazeShape.ROOM) return null;
        return CastleSets.wall(f.rooms.get(f.room[i]).set, look(k));
    }

    /**
     * The local square of floor k. A wall between two rooms is one square thick, so each of its faces has the picture of
     * the room that sees it, and so has the wall over a doorway. A hole's squares, and those under it, are the same from
     * either floor.
     */
    Tile tile(int k, int x, int y) {
        int pick = pick(x, y), i = plan.at(x, y);
        CastleRooms.Placed own = roomOfGame(k, x, y);
        if (own != null) return painted[k] == null ? own.at(x, y) : painted[k][i];
        CastlePlan.Stair s = plan.stairAt(k, x, y);
        if (s != null) {
            int look = look(s.upper), at = s.level(x, y);
            String wall = CastleSets.wall("stairs", look);
            if (at < 0) return rock(wall, pick);
            return open(s.height(at), CastlePlan.walk(s.upper) + 2.5f, CastleSets.floor("stairs", look), CastleSets.roof("stairs", look), wall, pick);
        }
        CastlePlan.Floor f = plan.floor[k];
        if (f.kind[i] == MazeShape.ROCK) {
            Tile t = rock(CastleSets.wall("", look(k)), pick);
            faces(t, k, x, y, pick);
            return t;
        }
        if (f.kind[i] == MazeShape.DOOR) {
            int look = look(k);
            Tile t = open(CastlePlan.walk(k), CastlePlan.walk(k) + f.roof[i], CastleSets.floor("", look), CastleSets.roof("", look), CastleSets.wall("", look), pick);
            faces(t, k, x, y, pick);
            return t;
        }
        int low = plan.hole(k, x, y) ? k + 1 : k, high = k > 0 && plan.hole(k - 1, x, y) ? k - 1 : k;
        CastlePlan.Floor under = plan.floor[low], over = plan.floor[high];
        String set = under.rooms.get(under.room[i]).set, above = over.rooms.get(over.room[i]).set;
        String ground = CastleSets.floor(set, look(low));
        byte laid = under.look[i];
        if (laid == MazeShape.INLAY) ground = CastleSets.inlay(look(low));
        else if (laid == MazeShape.WATER) ground = CastleSets.water(look(low));
        else if (laid == MazeShape.CARPET) ground = "dungeon:27";
        else if (laid == MazeShape.GRASS) ground = "t1:27,27,40";
        else if (laid == CastlePlan.CHEQUER) ground = CastleSets.chequer(look(low), (x + y) % 2 == 0);
        Tile t = open(CastlePlan.walk(low) + under.lift[i], CastlePlan.walk(high) + over.roof[i], ground, CastleSets.roof(above, look(high)), CastleSets.wall(set, look(low)), pick);
        if (low == high) {   // the side of a step, or of the floor at a hole's edge, is the storey's stone
            t.wallBottomTex = MazeSets.one(CastleSets.wall("", look(k)), pick);
            t.wallBottomTexAtlas = MazeSets.atlas(CastleSets.wall("", look(k)));
        }
        if (laid == MazeShape.WATER) t.init(Level.Source.LEVEL_LOAD);   // what it is, water, is read from its picture
        return t;
    }

    /** Each face of a wall, or of the wall over a doorway, as the room before it is walled. */
    private void faces(Tile t, int k, int x, int y, int pick) {
        for (int[] d : SIDES) {
            String wall = wallAt(k, x + d[0], y + d[1]);
            if (wall == null) continue;
            Byte tex = MazeSets.one(wall, pick);
            String atlas = MazeSets.atlas(wall);
            CastleRooms.Placed own = roomOfGame(k, x + d[0], y + d[1]);
            Tile as = own == null ? null : painted[k] == null ? own.at(x, y) : painted[k][plan.at(x, y)];
            if (as != null) {   // the wall one of the game's rooms has there itself
                TileEdges edge = d[1] < 0 ? TileEdges.North : d[1] > 0 ? TileEdges.South : d[0] > 0 ? TileEdges.West : TileEdges.East;
                tex = as.getWallTex(edge);
                atlas = as.getWallTexAtlas(edge);
            }
            // Seen from the square at y - 1 a side is north, from y + 1 south, from x + 1 west, from x - 1 east (OverworldTown.side).
            if (d[1] < 0) {
                t.northTex = tex;
                t.northTexAtlas = atlas;
            } else if (d[1] > 0) {
                t.southTex = tex;
                t.southTexAtlas = atlas;
            } else if (d[0] > 0) {
                t.westTex = tex;
                t.westTexAtlas = atlas;
            } else {
                t.eastTex = tex;
                t.eastTexAtlas = atlas;
            }
        }
    }

    private static Tile rock(String wall, int pick) {
        Tile t = Tile.NewSolidTile();
        t.wallTex = MazeSets.one(wall, pick);
        t.wallTexAtlas = MazeSets.atlas(wall);
        return t;
    }

    private static Tile open(float low, float high, String floor, String roof, String wall, int pick) {
        Tile t = new Tile();
        t.floorHeight = low;
        t.ceilHeight = high;
        t.floorTex = MazeSets.one(floor, pick);
        t.floorTexAtlas = MazeSets.atlas(floor);
        t.ceilTex = MazeSets.one(roof, pick);
        t.ceilTexAtlas = MazeSets.atlas(roof);
        t.wallTex = t.wallBottomTex = MazeSets.one(wall, pick);
        t.wallTexAtlas = t.wallBottomTexAtlas = MazeSets.atlas(wall);
        return t;
    }

    // ------------------------------------------------------------------------------------------------ one floor

    /** Whether nothing may be put on a local square of floor k: a stair, or open air. */
    boolean bare(int k, int x, int y) {
        return plan.stairAt(k, x, y) != null || plan.hole(k, x, y);
    }

    /** A floor's squares, its things by the game's markers, and the game's own finishing, at its place in the whole (as Maze.finish). */
    private Level finish(final int k, int bigW, int bigH, Goal goal) throws Exception {
        final CastlePlan.Floor f = plan.floor[k];
        final int ox = layout.originX[k], oy = layout.originY[k];
        final Level made = Finishing.blank(part, part);
        // The game's rooms first, with what is in them; then every square, theirs with the rest.
        handmade.get(k).putAll(rooms.of(k));
        for (CastleRooms.Placed p : handmade.get(k).values()) {
            made.paste(p.alone, p.x0 - 1, p.y0 - 1);
            p.alone = null;
        }
        for (int y = 0; y < part; y++) for (int x = 0; x < part; x++) made.setTile(x, y, tile(k, x, y));
        final CastleSets sets = new CastleSets(this, k, made, new Random(Dungeon.mix(plan.seed, 340, k)));
        if (!handmade.get(k).isEmpty()) PitTests.markBlocked(made, part, part, sets.blocked);   // what stands in the game's rooms
        if (k == plan.start()) {
            CastlePlan.Room q = f.rooms.get(plan.startRoom);
            startX = q.x0 + 2.5f;
            startY = (q.y0 + q.y1) / 2 + 0.5f;
            goal.fromFloor = k;
            goal.fromX = startX;
            goal.fromY = startY;
            goal.exitX = q.x0 - 2;
            goal.exitY = goal.standY = (q.y0 + q.y1) / 2;
            goal.standX = q.x0 - 1;
            goal.exitBearing = 180f;
            for (int b = -1; b <= 1; b++) for (int x = q.x0; x <= q.x0 + 3; x++) sets.keep(x, goal.standY + b);
        }
        if (k == plan.end()) {
            CastlePlan.Room q = f.rooms.get(plan.orbRoom);
            goal.orbFloor = k;
            goal.orbX = (q.x0 + q.x1) / 2;
            goal.orbY = (q.y0 + q.y1) / 2;
            made.editorMarkers.add(new EditorMarker(GenInfo.Markers.boss, goal.orbX, goal.orbY));
            made.entities.add(new Light(goal.orbX + 0.5f, goal.orbY + 0.5f, CastlePlan.walk(k) + 2.1f, new Color(0.85f, 0.35f, 1.35f, 1f), 6.5f, false, true));
            for (int b = -2; b <= 2; b++) for (int a = -2; a <= 2; a++) sets.keep(goal.orbX + a, goal.orbY + b);
        }
        sets.furnish();
        props[k] = sets.props;
        hang(f, made);
        lightStairs(k, made);
        final Level w = template[k];
        Finishing.paste(w, made, bigW, bigH, ox, oy, DungeonGenerator.GetGenData(w.theme));
        Dungeon.seedAll(Dungeon.mix(plan.seed, 7, k));
        Random dice = new Random(Dungeon.mix(plan.seed, 8, k));
        Finishing.keepThings(w, dice);
        settings.apply(w, Dungeon.mix(plan.seed, 9, k));
        final Set<Entity> own = Collections.newSetFromMap(new IdentityHashMap<Entity, Boolean>());
        Finishing.Steps steps = Finishing.gameSteps(w, () -> {
            for (Array<Entity> list : Dungeon.lists(w)) for (Entity e : list) own.add(e);
        });
        Dungeon.removeAll(w, Stairs.class, -1, -1, 0, 0);
        if (settings.dead) theDead(w, new Random(Dungeon.mix(plan.seed, 10, k)), k, plan.before(k));
        CastlePlan.Room in = f.rooms.get(f.in);
        steps.keepClear.add(new Vector2(ox + (in.x0 + in.x1) / 2f, oy + (in.y0 + in.y1) / 2f));
        if (k == plan.start()) steps.keepClear.add(new Vector2(ox + startX, oy + startY));
        Finishing.traps(w, ox, oy, part, part, steps, (x, y) -> plan.shared(k, x - ox, y - oy) || sets.byDoor(x - ox, y - oy), dice);
        // The game's decoration: nothing on the stairs or over a hole, nothing solid where it could close a way, and nothing
        // in a doorway but its door.
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                int x = (int) Math.floor(e.x) - ox, y = (int) Math.floor(e.y) - oy;
                if (x < 0 || y < 0 || x >= part || y >= part || e instanceof Light || own.contains(e)) continue;
                boolean loose = e instanceof Monster || e instanceof Item || e instanceof Breakable;
                boolean out = bare(k, x, y) || f.kind[plan.at(x, y)] == MazeShape.DOOR;
                if (!out && e.isSolid && !loose) {
                    out = sets.byDoor(x, y) || !sets.mayBlock(x, y);
                    if (!out) sets.blocked[plan.at(x, y)] = true;
                }
                if (out) list.removeIndex(i);
            }
        }
        // Every square again as made: the game's painters pick pictures at random, and know nothing of the castle's rooms.
        // The game's own rooms are theirs to paint, so those are kept as painted, and the walls round them on that side.
        Tile[] as = new Tile[part * part];
        for (int y = 0; y < part; y++) for (int x = 0; x < part; x++) as[plan.at(x, y)] = w.getTileOrNull(ox + x, oy + y);
        painted[k] = as;
        for (int y = 0; y < part; y++) for (int x = 0; x < part; x++) w.setTile(ox + x, oy + y, tile(k, x, y));
        if (k == plan.start()) {
            // The way out: in the keep's west wall, a square deep.
            String wall = CastleSets.wall("gatehouse", look(k));
            Tile lobby = open(CastlePlan.walk(k), CastlePlan.walk(k) + 1f, CastleSets.floor("", look(k)), CastleSets.roof("", look(k)), wall, 0);
            w.setTile(ox + goal.standX, oy + goal.standY, lobby);
            Goal.inFrontOfDoor(w, ox, oy, goal.exitX, goal.exitY, 1, 0, true);
            goal.makeDoor(w, ox, oy);
            goal.exitFloor = k;
        }
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (Entity e : list) {
                if (e instanceof Monster) monsters[k]++;
                else if (e instanceof Item) items[k]++;
                else if (e instanceof Light) lights[k]++;
                else if (e instanceof Door) doors[k]++;
            }
        }
        w.editorMarkers.clear();
        return w;
    }

    /**
     * The people of the story's castle: in the place of each monster the game chose, one of its undead (never of the boss),
     * the casters of them seldom, and none on the first floor. No more of them than DEAD and two for each floor gone through (before): the
     * game chooses 20 to 40 for a floor of this size, and there is no fire to rest by on the way to the lord.
     */
    private static final int DEAD = 9;

    private static void theDead(Level w, Random dice, int k, int before) {
        com.interrupt.managers.MonsterManager mm = Game.GetMonsterManager();
        Array<Monster> kinds = mm == null || mm.monsters == null ? null : mm.monsters.get("UNDEAD");
        if (kinds == null || kinds.size == 0) return;
        List<String> bosses = OverworldQuests.bossNames();
        int player = Game.instance == null || Game.instance.player == null ? 1 : Game.instance.player.level, put = 0, out = 0;
        int here = 0;
        for (Array<Entity> list : Dungeon.lists(w)) for (Entity e : list) if (e instanceof Monster && !bosses.contains(((Monster) e).name)) here++;
        int leave = Math.min(here, DEAD + 2 * before);
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e instanceof com.interrupt.dungeoneer.entities.MonsterSpawner) {
                    ((com.interrupt.dungeoneer.entities.MonsterSpawner) e).monsterTheme = "UNDEAD";
                    ((com.interrupt.dungeoneer.entities.MonsterSpawner) e).monsterName = "";
                }
                if (!(e instanceof Monster) || bosses.contains(((Monster) e).name)) continue;
                list.removeIndex(i);
                e.isActive = false;   // the level's index of solid things has it still, and nothing would fit where it was
                boolean stays = dice.nextInt(here--) < leave;
                if (!stays) continue;
                leave--;
                boolean stands = false;
                for (int tries = 0; tries < 6 && !stands; tries++) {
                    Monster kind = kinds.get(dice.nextInt(kinds.size));
                    if (String.valueOf(kind.name).contains("MAGE") && (before == 0 || dice.nextInt(3) > 0)) continue;
                    Monster m = mm.Copy(Monster.class, kind);
                    m.x = e.x;
                    m.y = e.y;
                    m.z = e.z;
                    m.Init(w, player);
                    if (!m.isActive) continue;
                    list.add(m);
                    stands = true;
                }
                if (stands) put++;
                else out++;
            }
        }
        Main.log("floor " + Layout.name(k) + ": the castle's people are the dead, " + put + " of them" + (out > 0 ? " (" + out + " did not fit)" : ""));
    }

    /**
     * The doors: the game's own wooden ones (its theme's, or the dungeon's where a theme lists none), never stuck or locked,
     * as a room can be the only way on; and before a secret closet the game's sliding stone one, which looks like the wall.
     */
    private void hang(CastlePlan.Floor f, Level made) {
        GenTheme theme = DungeonGenerator.GetGenData(template[f.index].theme);
        if (theme == null || theme.doors == null || theme.doors.size == 0) theme = DungeonGenerator.GetGenData("DUNGEON");
        List<Door> kinds = new ArrayList<Door>();
        if (theme != null && theme.doors != null) for (int i = 0; i < theme.doors.size; i++) if (theme.doors.get(i).doorOpenType != Door.DoorOpenType.SLIDE) kinds.add(theme.doors.get(i));
        Random r = new Random(Dungeon.mix(plan.seed, 691, f.index));
        for (CastlePlan.Door q : f.doors) {
            Door d = null;
            if (q.what == CastlePlan.HIDDEN) {
                Entity e = EntityManager.instance == null ? null : EntityManager.instance.getEntity("Doors", "Hidden_1");
                if (e instanceof Door) d = (Door) e;
            } else if (q.what == CastlePlan.DOOR && !kinds.isEmpty()) d = new Door(kinds.get(r.nextInt(kinds.size())));
            if (d == null) continue;
            d.doorState = Door.DoorState.CLOSED;
            d.isLocked = false;
            d.getsStuckOpen = false;
            d.stuckChance = 0f;
            d.x = q.x + 0.5f;
            d.y = q.y + 0.5f;
            d.z = CastlePlan.walk(f.index) + 0.5f;
            if (r.nextBoolean()) {   // hung on the other side
                d.rotate90();
                d.rotate90();
            }
            d.placeFromPrefab(made);
            made.entities.add(d);
        }
    }

    /** Lamps down each stair, put on the floor above and shared with the one below (shareLights). */
    private void lightStairs(int k, Level made) {
        if (k + 1 >= floors) return;
        CastlePlan.Stair s = plan.stairs[k];
        Color c = new Color(0.62f, 0.44f, 0.26f, 1f);
        float[] p = new float[2];
        for (float along : new float[] {1.5f, 8f, 14f, 18.5f}) {
            s.place(along, p);
            made.entities.add(new Light(p[0], p[1], s.height(s.level((int) p[0], (int) p[1])) + 1.7f, new Color(c), 4.2f, false, true));
        }
    }
}
