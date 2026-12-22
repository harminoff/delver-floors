package delverfloors;

import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.GenInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * What the castle's rooms are furnished, paved and walled as: the maze's sets where a castle has the same (a library, a
 * chapel, a jail; MazeSets), and its own (a great hall, a kitchen, bedchambers, a guardroom, a torture chamber). Every
 * solid thing is put down as MazeSets puts them, so none closes a way.
 */
final class CastleSets extends MazeSets {
    /** The stone a storey is built of. */
    static final int DUNGEON = 0, CAVE = 1, SEWER = 2, RUINS = 3;

    private final Castle c;
    private final CastlePlan p;
    private final CastlePlan.Floor f;
    private final int k, look;

    CastleSets(Castle c, int k, Level made, Random r) {
        super(made, r, c.plan.part);
        this.c = c;
        this.k = k;
        p = c.plan;
        f = p.floor[k];
        look = c.look(k);
    }

    // ------------------------------------------------------------------------------------------------ paving and walls

    private static final String[] WALLS = {"dungeon:0,0,1,2", "cave:0,1", "sewer:0,0,0,1", "temple:0,0,1,2"},
            FLOORS = {"dungeon:12,12,13", "cave:8,8,9,10", "sewer:8,12,8", "temple:8,9,8,10"},
            ROOFS = {"t1:1", "cave:0", "sewer:0", "temple:12"},
            INLAYS = {"dungeon:8", "cave:9,8", "dungeon:18", "temple:21,20"},
            WATERS = {"t1:3", "t1:3", "sewer:6", "t1:3"};

    /** A room's walls, as "atlas:picture,picture": its set's own, or its storey's stone. */
    static String wall(String set, int look) {
        if (is(set, "library")) return "dungeon:28,28,1";
        if (is(set, "treasury")) return "temple:3";
        if (is(set, "study", "parlour", "mess")) return "t1:15";
        if (is(set, "bedchamber", "barracks")) return "t1:14";
        if (is(set, "solar")) return "room:6";
        if (is(set, "wardrobe")) return "room:4";
        if (look == RUINS && is(set, "temple", "orbhall")) return "temple:2,2,5";
        if (look != DUNGEON) return WALLS[look];
        if (is(set, "greathall", "galleryround", "throne", "gallery", "gatehouse", "chapel", "lordhall")) return "dungeon:15";
        if (is(set, "cellar", "bath", "store", "pantry", "privy")) return "dungeon:3,0";
        if (is(set, "jail", "cell", "torture")) return "dungeon:19";
        return WALLS[look];
    }

    static String floor(String set, int look) {
        if (is(set, "library", "study", "parlour", "bedchamber", "solar", "wardrobe", "gallery", "galleryround")) return "dungeon:16,16,24";
        if (is(set, "barracks", "mess", "workshop")) return "dungeon:24,16,25,26,16";
        if (is(set, "treasury")) return "temple:20,21,22";
        if (look == RUINS && is(set, "tombs")) return "temple:17,11,16";
        if (look != DUNGEON) return FLOORS[look];
        // The game grows grass and scatters stones on some floors (the rubble of FLOORS), which a kept room is not laid with.
        if (is(set, "kitchen", "pantry")) return "t1:54";   // (55 has moss on it)
        if (is(set, "shrine", "bath")) return "t1:54,55";
        if (is(set, "jail", "cell", "torture", "crypt")) return "dungeon:19";
        if (is(set, "stairs", "guardroom", "armoury", "store", "training", "privy", "closet")) return "dungeon:15,15,19";
        return FLOORS[look];
    }

    static String roof(String set, int look) {
        if (look == DUNGEON && is(set, "library", "study", "parlour", "bedchamber", "solar", "wardrobe", "gallery", "galleryround", "greathall", "throne", "mess", "barracks", "kitchen", "gatehouse", "lordhall")) return "dungeon:16";
        return ROOFS[look];
    }

    static String inlay(int look) {
        return INLAYS[look];
    }

    static String water(int look) {
        return WATERS[look];
    }

    static String chequer(int look, boolean light) {
        return look == RUINS ? light ? "temple:8" : "temple:20" : light ? "dungeon:15" : "dungeon:19";
    }

    // ------------------------------------------------------------------------------------------------ the grid

    private boolean outside(int x, int y) {
        return x < 0 || y < 0 || x >= p.part || y >= p.part;
    }

    void keep(int x, int y) {
        if (!outside(x, y)) taken[at(x, y)] = true;
    }

    @Override
    int at(int x, int y) {
        return x + y * p.part;
    }

    @Override
    int kindAt(int x, int y) {
        return outside(x, y) || c.rockOfGame(k, x, y) ? MazeShape.ROCK : f.kind[at(x, y)];
    }

    @Override
    byte lookAt(int x, int y) {
        return f.look[at(x, y)];
    }

    @Override
    int roomAt(int x, int y) {
        return outside(x, y) ? -1 : f.room[at(x, y)];
    }

    @Override
    float walkZ() {
        return CastlePlan.walk(k);
    }

    @Override
    float roofZ(int x, int y) {
        return walkZ() + f.roof[at(x, y)];
    }

    @Override
    float lampZ(int n) {
        return walkZ() + Math.min(2.1f, f.rooms.get(n).roof - 0.3f);
    }

    @Override
    boolean cave() {
        return look == CAVE;
    }

    @Override
    boolean sewer() {
        return look == SEWER;
    }

    @Override
    boolean ruins() {
        return look == RUINS;
    }

    /** The maze's name for a set, where it has one like it. */
    @Override
    String setOf(int n) {
        String set = f.rooms.get(n).set;
        return set.equals("garden") ? "grove" : set.equals("bath") ? "pool" : set;
    }

    @Override
    int whatOf(int n) {
        CastlePlan.Room q = f.rooms.get(n);
        return q.far < 0 || q.what == CastlePlan.STAIR || c.roomOfGame(k, q.x0, q.y0) != null ? Maze.PIECE : q.what == CastlePlan.CLOSET ? Maze.CLOSET : Maze.PLAIN;
    }

    @Override
    boolean keptAt(int x, int y) {
        return false;
    }

    @Override
    boolean holeAt(int x, int y) {
        return p.hole(k, x, y);
    }

    @Override
    List<int[]> squares(int n) {
        CastlePlan.Room q = f.rooms.get(n);
        List<int[]> out = new ArrayList<int[]>();
        for (int y = q.y0; y <= q.y1; y++) for (int x = q.x0; x <= q.x1; x++) if (roomAt(x, y) == n && !off(x, y)) out.add(new int[] {x, y});
        return out;
    }

    @Override
    float ground(int x, int y) {
        return walkZ() + f.lift[at(x, y)];
    }

    @Override
    boolean off(int x, int y) {
        return c.bare(k, x, y);
    }

    /** Nothing hangs under a hole: there is no roof there. */
    @Override
    void hang(String category, String name, int x, int y, float down) {
        if (k > 0 && p.hole(k - 1, x, y)) return;
        super.hang(category, name, x, y, down);
    }

    // ------------------------------------------------------------------------------------------------ furnishing

    @Override
    void furnish() {
        torches();
        for (CastlePlan.Room q : f.rooms) if (box(q.id) != null) room(q.id);
        lives();
    }

    /** A torch in each room but the smallest, on a wall and not beside a door; more in a great one. */
    private void torches() {
        for (CastlePlan.Room q : f.rooms) {
            if (box(q.id) == null) continue;
            List<int[]> all = squares(q.id), put = new ArrayList<int[]>();
            Collections.shuffle(all, r);
            int want = all.size() < 13 ? (r.nextFloat() < 0.4f ? 1 : 0) : all.size() < 50 ? 1 : all.size() < 90 ? 2 : 4;
            for (int[] s : all) {
                if (put.size() >= want) break;
                if (taken[at(s[0], s[1])] || byDoor(s[0], s[1]) || f.lift[at(s[0], s[1])] != 0f) continue;
                boolean wall = false, near = false;
                for (int[] d : Maze.DIRS) wall |= kindAt(s[0] + d[0], s[1] + d[1]) == MazeShape.ROCK;
                for (int[] o : put) near |= Math.hypot(o[0] - s[0], o[1] - s[1]) < 5f;
                if (!wall || near) continue;
                mark(GenInfo.Markers.torch, s[0], s[1]);
                put.add(s);
            }
        }
    }

    @Override
    void room(int n) {
        int[] b = box(n), mid = middle(n);
        CastlePlan.Room q = f.rooms.get(n);
        String set = q.set.equals("handmade") ? "greathall" : q.set;   // a place none of the game's rooms fitted
        int size = squares(n).size(), walls = Math.max(2, (int) Math.sqrt(size));
        float up = lampZ(n);
        boolean alongX = q.w() >= q.d();
        if (is(set, "gatehouse")) {
            along(n, "Breakables", "Barrel", 2, 0.25f, false);
            along(n, "Breakables", "Crate", 2, 0.28f, false);
            along(n, "Dungeon Sets", "Bench", 2, 0.21f, false);
            along(n, "Dungeon Sets", "Pilaster", 4, 0.13f, false);
            lamps(b, up, 0.8f, 0.55f, 0.3f, 6f);
        } else if (is(set, "orbhall")) {
            along(n, cave() ? "Cave Sets" : "Generator", cave() ? "Crystal" : "Temple Brazier", 6, 0.4f, !cave());
            along(n, "Misc Meshes", "Obelisk", 4, 0.2f, false);
            scatter(n, "Clutter", "Bones_1", 3, false);
            scatter(n, "Clutter", "Skull", 4, false);
        } else if (is(set, "greathall")) {
            tables(n, alongX, 2 + size / 22);   // down both sides of the carpet
            along(n, "Dungeon Sets", "Pilaster", 6, 0.13f, false);
            along(n, "Furniture", "Painting_0", 3, 0.01f, false);
            along(n, "Furniture", "Painting_2", 3, 0.01f, false);
            along(n, "Breakables", "Barrel Horizontal Stand", 2, 0.32f, false);
            scatter(n, "Clutter", "Tankard", 4, false);
            lamps(b, up, 1.0f, 0.68f, 0.34f, 7f);
        } else if (is(set, "galleryround")) {
            along(n, "Furniture", "Painting_1", walls, 0.01f, false);
            along(n, "Furniture", "Painting_2", walls / 2, 0.01f, false);
            along(n, "Dungeon Sets", "Bench", 3, 0.21f, false);
            for (int side = 0; side < 4; side++) {
                lamp(side == 0 ? q.x0 + 1f : side == 1 ? q.x1 : (q.x0 + q.x1 + 1) / 2f, side == 2 ? q.y0 + 1f : side == 3 ? q.y1 : (q.y0 + q.y1 + 1) / 2f, up, 0.6f, 0.45f, 0.28f, 5f);
            }
        } else if (is(set, "kitchen")) {
            along(n, "Generator", "Campfire", 1, 0.45f, true);
            put("Furniture", "Table", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            along(n, "Dungeon Sets", "Shelf Filled", 3, 0.13f, false);
            along(n, "Furniture", "Table", 2, 0.4f, true);
            along(n, "Breakables", "Barrel", 3, 0.28f, false);
            along(n, "Breakables", "Pot", 2, 0.25f, false);
            scatter(n, "Items", "Bread", 1, false);
            scatter(n, "Clutter", "Bowl", 2, false);
            scatter(n, "Clutter", "Plate", 2, false);
            lamps(b, up, 1.0f, 0.55f, 0.25f, 5.5f);
        } else if (is(set, "pantry")) {
            along(n, "Dungeon Sets", "Shelf Filled", 2, 0.13f, false);
            along(n, "Breakables", "Barrel", 2, 0.28f, false);
            along(n, "Breakables", "Crate", 1, 0.28f, false);
            if (r.nextFloat() < 0.5f) scatter(n, "Items", "Bread", 1, false);
            lamps(b, up, 0.6f, 0.42f, 0.25f, 3.5f);
        } else if (is(set, "bedchamber")) {
            along(n, "Furniture", "Bed", 1, 0.26f, false);
            along(n, "Furniture", "Bookshelf", 1, 0.2f, false);
            along(n, "Furniture", "Table", 1, 0.4f, true);
            scatter(n, "Furniture", "Chair", 1, false);
            along(n, "Furniture", "Painting_1", 1, 0.01f, false);
            along(n, "Furniture", "Painting_2", 1, 0.01f, false);
            if (r.nextFloat() < 0.4f) along(n, "Breakables", "LootCrate", 1, 0.28f, false);
            scatter(n, "Clutter", "Candle_2", 2, false);
            lamps(b, up, 0.8f, 0.55f, 0.35f, 4.5f);
        } else if (is(set, "solar")) {
            put("Generator", "Table Set", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            along(n, "Furniture", "Bed", 1, 0.26f, false);
            along(n, "Dungeon Sets", "Bookcase", 2, 0.13f, false);
            along(n, "Furniture", "Painting_0", 2, 0.01f, false);
            along(n, "Furniture", "Painting_1", 2, 0.01f, false);
            along(n, "Dungeon Sets", "Bench", 1, 0.21f, false);
            along(n, "Breakables", "LootCrate", 1, 0.28f, false);
            scatter(n, "Clutter", "Gold_Candlestick", 2, false);
            lamps(b, up, 0.95f, 0.7f, 0.42f, 6f);
        } else if (is(set, "wardrobe")) {
            along(n, "Dungeon Sets", "Shelf", 2, 0.13f, false);
            along(n, "Breakables", "Crate", 1, 0.28f, false);
            if (r.nextFloat() < 0.4f) along(n, "Breakables", "LootCrate", 1, 0.28f, false);
            lamps(b, up, 0.6f, 0.45f, 0.3f, 3.2f);
        } else if (is(set, "privy")) {
            along(n, "Furniture", "Stool", 1, 0.3f, false);
            along(n, "Breakables", "Pot", 1, 0.25f, false);
            scatter(n, "Groups", "Flies", 1, false);
            lamps(b, up, 0.45f, 0.45f, 0.25f, 3f);
        } else if (is(set, "parlour")) {
            put("Generator", "Table Set", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            along(n, "Furniture", "Bookshelf", 1, 0.2f, false);
            along(n, "Furniture", "Painting_1", 2, 0.01f, false);
            along(n, "Furniture", "Painting_2", 1, 0.01f, false);
            along(n, "Dungeon Sets", "Bench", 1, 0.21f, false);
            scatter(n, "Clutter", "Cup", 2, false);
            lamps(b, up, 0.95f, 0.62f, 0.34f, 5f);
        } else if (is(set, "armoury")) {
            along(n, "Dungeon Sets", "Shelf", walls / 2, 0.13f, false);
            along(n, "Breakables", "Crate", walls, 0.28f, false);
            along(n, "Breakables", "LootCrate", 1, 0.28f, false);
            put("Furniture", "Table", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            if (r.nextFloat() < 0.5f) spot(GenInfo.Markers.loot, n);
            lamps(b, up, 0.7f, 0.5f, 0.35f, 4.5f);
        } else if (is(set, "guardroom")) {
            put("Generator", "Table Set", mid[0], mid[1], 0f, 0f, 0f, 90f, true);
            along(n, "Dungeon Sets", "Bench", 1, 0.21f, false);
            along(n, "Breakables", "Barrel", 2, 0.28f, false);
            along(n, "Breakables", "Crate", 1, 0.28f, false);
            if (size > 36) along(n, "Furniture", "Bed", 1, 0.26f, false);
            scatter(n, "Clutter", "Tankard", 2, false);
            lamps(b, up, 0.85f, 0.5f, 0.25f, 4.5f);
        } else if (is(set, "training")) {
            around(n, mid, 2, "Dungeon Sets", "Wood Post", false);
            along(n, "Dungeon Sets", "Bench", 3, 0.21f, false);
            along(n, "Breakables", "Barrel", 3, 0.28f, false);
            along(n, "Breakables", "Crate", 3, 0.28f, false);
            creature(n);
            creature(n);
            lamps(b, up, 0.95f, 0.6f, 0.32f, 7f);
        } else if (is(set, "throne")) {
            // The lord's seat against the far wall, on its step, with a brazier at either hand.
            int x = alongX ? q.x1 : (q.x0 + q.x1) / 2, y = alongX ? (q.y0 + q.y1) / 2 : q.y1;
            put("Furniture", "Chair", x, y, alongX ? 0.15f : 0f, alongX ? 0f : 0.15f, 0f, turnTo(alongX ? 1 : 0, alongX ? 0 : 1), false);
            put("Generator", "Temple Brazier", alongX ? x : x - 2, alongX ? y - 2 : y, 0f, 0f, 0f, 0f, true);
            put("Generator", "Temple Brazier", alongX ? x : x + 2, alongX ? y + 2 : y, 0f, 0f, 0f, 0f, true);
            along(n, "Dungeon Sets", "Pilaster", 6, 0.13f, false);
            along(n, "Furniture", "Painting_0", 3, 0.01f, false);
            along(n, "Dungeon Sets", "Bench", 3, 0.21f, false);
            creature(n);
            lamps(b, up, 0.95f, 0.65f, 0.4f, 6.5f);
        } else if (is(set, "lordhall")) {
            // The hall at the top of a castle gone up: the lord's seat against the middle of a wall with no door in it, a brazier
            // at either hand; he stands before it, on the raised ground (Castle.finish).
            for (int side = 0; side < 4; side++) {
                int dx = side == 0 ? 1 : side == 1 ? -1 : 0, dy = side == 2 ? 1 : side == 3 ? -1 : 0;
                boolean door = false;
                for (CastlePlan.Door d : f.doors) {
                    if (d.a != q.id && d.b != q.id) continue;
                    door |= dx > 0 ? d.x > q.x1 : dx < 0 ? d.x < q.x0 : dy > 0 ? d.y > q.y1 : d.y < q.y0;
                }
                if (door) continue;
                int x = dx > 0 ? q.x1 : dx < 0 ? q.x0 : (q.x0 + q.x1) / 2, y = dy > 0 ? q.y1 : dy < 0 ? q.y0 : (q.y0 + q.y1) / 2;
                put("Furniture", "Chair", x, y, dx * 0.15f, dy * 0.15f, 0f, turnTo(dx, dy), false);
                put("Generator", "Temple Brazier", x + 2 * dy, y + 2 * dx, 0f, 0f, 0f, 0f, true);
                put("Generator", "Temple Brazier", x - 2 * dy, y - 2 * dx, 0f, 0f, 0f, 0f, true);
                break;
            }
            along(n, "Dungeon Sets", "Pilaster", 8, 0.13f, false);
            along(n, "Furniture", "Painting_0", 3, 0.01f, false);
            along(n, "Furniture", "Painting_2", 3, 0.01f, false);
            along(n, "Generator", "Temple Brazier", 2, 0.4f, true);
            scatter(n, "Clutter", "Bones_1", 3, false);
            scatter(n, "Clutter", "Skull", 3, false);
            lamps(b, up, 0.85f, 0.5f, 0.3f, 7f);
        } else if (is(set, "torture")) {
            put("Furniture", "Table", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            along(n, "Generator", "Temple Brazier", 1, 0.4f, true);
            for (int i = 0; i < 3; i++) {
                int[] at = any(n);
                if (at != null) hang("Decorations", "Hanging_Chain_" + (1 + r.nextInt(4)), at[0], at[1], 0f);
            }
            along(n, "Clutter", "Skeleton", 2, 0.3f, false);
            scatter(n, "Clutter", "Bones_1", 3, false);
            scatter(n, "Clutter", "Skull", 2, false);
            creature(n);
            lamps(b, up, 0.95f, 0.32f, 0.18f, 5f);
        } else if (is(set, "cell")) {
            along(n, "Furniture", "Bed", 1, 0.26f, false);
            scatter(n, "Clutter", r.nextBoolean() ? "Skeleton" : "Bones_1", 1, false);
            if (r.nextFloat() < 0.5f) hang("Decorations", "Hanging_Chain_" + (1 + r.nextInt(4)), mid[0], mid[1], 0f);
            lamps(b, up, 0.35f, 0.35f, 0.4f, 3f);
        } else if (is(set, "workshop")) {
            along(n, "Furniture", "Table", 3, 0.4f, true);
            put("Furniture", "Table", mid[0], mid[1], 0f, 0f, 0f, 0f, true);
            along(n, "Dungeon Sets", "Shelf Filled", 2, 0.13f, false);
            along(n, "Breakables", "Crate", 3, 0.28f, false);
            along(n, "Misc Meshes", "Log", 1, 0.3f, false);
            scatter(n, "Clutter", "Lantern", 1, false);
            lamps(b, up, 0.9f, 0.6f, 0.3f, 5f);
        } else super.room(n);
        if (q.what == CastlePlan.LANDING || q.what == CastlePlan.START) between(n, set);
    }

    /** What stands between the pillars of a room as big as its place: tables where people sat, or goods stacked. */
    private void between(int n, String set) {
        CastlePlan.Room q = f.rooms.get(n);
        boolean sat = is(set, "parlour", "study", "library", "solar", "bedchamber", "guardroom", "barracks", "mess", "gatehouse", "armoury", "workshop", "kitchen", "chapel", "gallery");
        int most = 3;
        List<int[]> spots = new ArrayList<int[]>();
        for (int i = 5; i <= 9; i += 4) for (int o = 3; o <= 11; o += 8) {
            spots.add(new int[] {q.x0 + i, q.y0 + o, 0});
            spots.add(new int[] {q.x0 + o, q.y0 + i, 90});
        }
        Collections.shuffle(spots, r);
        for (int[] s : spots) {
            if (most == 0 || roomAt(s[0], s[1]) != n) continue;
            boolean put = sat ? put("Generator", "Table Set", s[0], s[1], 0f, 0f, 0f, s[2], true)
                    : put("Breakables", r.nextBoolean() ? "Crate" : "Barrel", s[0], s[1], 0f, 0f, 0f, r.nextInt(4) * 90f, false);
            if (put) most--;
        }
    }

    /** Tables with their stools in two rows down a hall, a carpet's width apart. */
    private void tables(int n, boolean alongX, int most) {
        CastlePlan.Room q = f.rooms.get(n);
        int length = alongX ? q.w() : q.d(), across = alongX ? q.d() : q.w(), done = 0;
        for (int a = 2; a < length - 2 && done < most; a += 3) {
            for (int row = 0; row < 2; row++) {
                int o = row == 0 ? across / 2 - 2 : across - 1 - (across / 2 - 2);
                int x = alongX ? q.x0 + a : q.x0 + o, y = alongX ? q.y0 + o : q.y0 + a;
                if (roomAt(x, y) == n && put("Generator", "Table Set", x, y, 0f, 0f, 0f, alongX ? 0f : 90f, true)) done++;
            }
        }
    }

    /** One of the game's markers somewhere free in a room; false if there is nowhere. */
    private boolean spot(GenInfo.Markers what, int n) {
        for (int tries = 0; tries < 30; tries++) {
            int[] q = any(n);
            if (q == null) return false;
            if (taken[at(q[0], q[1])] || lookAt(q[0], q[1]) == MazeShape.WATER || byDoor(q[0], q[1])) continue;
            mark(what, q[0], q[1]);
            return true;
        }
        return false;
    }

    /**
     * Monsters by what a room is for, most where guards and the dead are, none next to where the player comes onto the
     * floor; things to find in about one room in eight, and the game's secret thing behind each hidden door (or, on a floor
     * with none, in its furthest closet).
     */
    private void lives() {
        List<CastlePlan.Room> all = new ArrayList<CastlePlan.Room>();
        CastlePlan.Room furthest = null;
        boolean hidden = false;
        for (CastlePlan.Room q : f.rooms) {
            if (box(q.id) == null) continue;
            if (q.secret) hidden |= spot(GenInfo.Markers.secret, q.id);
            if (q.what == CastlePlan.CLOSET && (furthest == null || q.far > furthest.far)) furthest = q;
            if (q.what == CastlePlan.PLAIN || q.what == CastlePlan.LANDING || q.what == CastlePlan.HALL) all.add(q);
        }
        if (!hidden && furthest != null) spot(GenInfo.Markers.secret, furthest.id);
        Collections.shuffle(all, r);
        int loot = Math.max(2, all.size() / 8);
        for (CastlePlan.Room q : all) {
            if (q.far >= 2 && !is(q.set, "jail", "den", "bones", "treasury", "training", "throne", "torture")) {
                float chance = q.leaf() ? 0.08f : is(q.set, "guardroom", "barracks", "crypt", "tombs", "heads", "temple", "greathall") ? 0.5f : 0.33f;
                if (r.nextFloat() < chance) creature(q.id);
                if (q.w() * q.d() >= 60 && r.nextFloat() < chance) creature(q.id);
            }
            if (loot > 0 && spot(GenInfo.Markers.loot, q.id)) loot--;
            else if (r.nextFloat() < 0.15f) spot(GenInfo.Markers.decorPile, q.id);
        }
    }
}
