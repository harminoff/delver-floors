package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.gfx.drawables.DrawableMesh;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * A trial (DELVERFLOORS_LEVEL=overworld): an outdoor level of our own, of a fixed size, with dungeons behind entrances.
 * OVERWORLD.md says why it is not the game's unfinished overworld, and what this trial found.
 *
 * The land is one ordinary level of SIZE by SIZE squares under an open sky: heights from the seed as sloped squares
 * (every corner shared by the four squares round it, so the ground has no steps), water in the low places, a wall of
 * rock round the edge, trees, and the game's own outdoor decoration. To the rest of the mod it is a level of one floor
 * (Layout), so the map, the saving and the quick path finding work on it as on any other.
 *
 * An entrance is a rock with a notch in it, and in the notch one of the game's own warps (TriggeredWarp), which the game
 * saves, loads and comes back from by itself. What is behind it is told by the warp's travel path, which the game keeps
 * for the player while they are inside:
 *
 *   dfo-game-...            one of the game's generated levels, the game's own from end to end (its stairs up lead back)
 *   dfo-maze-FLOORS-SEED    a level of floors of ours, put in where the game's warp arrives (Main.install), saved under
 *   dfo-pit-FLOORS-SEED     that travel path with its layout beside it, and left by its way out (the game's exit door
 *   dfo-dungeon-FLOORS-SEED leads back along a travel path instead of ending the game)
 */
final class Overworld {
    static final String STYLE = "overworld", NAME = "Custom Game: Outdoors", KEY = "dfo-";
    /** Squares a side (8 of the game's pieces of 17), and how many at the edge are rock. */
    static final int SIZE = 136, EDGE = 3;
    /** The height of the water, how high the sky is above the lowest ground, and how much a corner may differ from the next. */
    static final float WATER = -1.3f, SKY = 14f, STEEP = 0.42f;
    /** How high an entrance's rock stands over its ground. */
    static final float ROCK = 2.6f;

    static final class Entrance {
        int x, y;
        float ground;
        String key, name;
    }

    Level level;
    Layout layout;
    long seed;
    float startX, startY;
    final List<Entrance> entrances = new ArrayList<Entrance>();
    int trees, decorated;
    long builtMs;
    private float[] corner;

    /** The one built in this run of the game, for the dev requests (null after a load: the level itself is asked then). */
    static Overworld last;
    /** The game whose first level is an outdoor one: in it, a level reached by a warp is a dungeon behind an entrance. */
    static Game game;

    // ---- what Main asks

    /** Whether the player of this game is inside a dungeon behind one of the outdoor level's entrances. */
    static boolean inside(Game g) {
        String key = g == null || g.player == null ? null : g.player.getCurrentTravelKey();
        return key != null && key.startsWith(KEY);
    }

    /** The settings of the level of floors behind the entrance the player went in by, or null for one of the game's own. */
    static Settings behind(Game g) {
        if (!inside(g)) return null;
        String[] p = g.player.getCurrentTravelKey().split("-");
        if (p.length < 4 || !(Settings.MAZE.equals(p[1]) || Settings.PIT.equals(p[1]) || Settings.DUNGEON.equals(p[1]))) return null;
        Settings s = new Settings();
        s.style = p[1];
        s.floors = Main.number(p[2], 3);
        s.seed = Settings.seedOf(p[3]);
        s.seedFixed = true;
        s.chase = 0;   // the orb is something to bring back, not the end of the game
        s.tidy();
        return s;
    }

    // ---- building

    static Overworld build(Settings settings) {
        long began = System.nanoTime();
        Overworld o = new Overworld();
        o.seed = settings.seed;
        o.make();
        o.builtMs = (System.nanoTime() - began) / 1000000L;
        Main.log(String.format(Locale.ROOT, "the outdoor level: %d by %d squares, seed %d, %d entrances, %d trees, %d things of the game's decoration; made in %d ms",
                SIZE, SIZE, o.seed, o.entrances.size(), o.trees, o.decorated, o.builtMs));
        last = o;
        return o;
    }

    private static float hash(long seed, int x, int y, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + y * 0x165667B19E3779F9L + salt * 0x27D4EB2F165667C5L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return ((h & 0xFFFFFF) / (float) 0xFFFFFF) * 2f - 1f;
    }

    /** Smooth noise from -1 to 1. */
    private float noise(float x, float y, int salt) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        float a = hash(seed, x0, y0, salt), b = hash(seed, x0 + 1, y0, salt), c = hash(seed, x0, y0 + 1, salt), d = hash(seed, x0 + 1, y0 + 1, salt);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    private int at(int cx, int cy) {
        return cx + cy * (SIZE + 1);
    }

    /** Raises every corner until none is more than STEEP below the one beside it (and 1.41 times that cornerwise). */
    private void ease() {
        boolean changed = true;
        for (int pass = 0; changed && pass < 400; pass++) {
            changed = false;
            for (int n = 0; n < 2; n++) {
                for (int j = 0; j <= SIZE; j++) {
                    for (int i = 0; i <= SIZE; i++) {
                        int cx = n == 0 ? i : SIZE - i, cy = n == 0 ? j : SIZE - j;
                        float h = corner[at(cx, cy)];
                        for (int dy = -1; dy <= 1; dy++) {
                            for (int dx = -1; dx <= 1; dx++) {
                                if (dx == 0 && dy == 0 || cx + dx < 0 || cy + dy < 0 || cx + dx > SIZE || cy + dy > SIZE) continue;
                                float least = corner[at(cx + dx, cy + dy)] - (dx != 0 && dy != 0 ? STEEP * 1.41f : STEEP);
                                if (h < least) h = least;
                            }
                        }
                        if (h > corner[at(cx, cy)] + 1e-4f) {
                            corner[at(cx, cy)] = h;
                            changed = true;
                        }
                    }
                }
            }
        }
    }

    /** Makes the ground flat for r squares round a square, at its highest corner there (and never under water). */
    private float flatten(int x, int y, int r) {
        float top = WATER + 0.6f;
        for (int cy = y - r; cy <= y + r + 1; cy++) for (int cx = x - r; cx <= x + r + 1; cx++) top = Math.max(top, corner[at(cx, cy)]);
        for (int cy = y - r; cy <= y + r + 1; cy++) for (int cx = x - r; cx <= x + r + 1; cx++) corner[at(cx, cy)] = top;
        return top;
    }

    private void make() {
        Random dice = new Random(Dungeon.mix(seed, 71, 3));
        corner = new float[(SIZE + 1) * (SIZE + 1)];
        for (int cy = 0; cy <= SIZE; cy++) {
            for (int cx = 0; cx <= SIZE; cx++) {
                corner[at(cx, cy)] = 2.6f * noise(cx / 30f, cy / 30f, 1) + 0.65f * noise(cx / 11f, cy / 11f, 2) + 0.08f * noise(cx / 3f, cy / 3f, 3);
            }
        }
        ease();
        // The start in the middle; the entrances round it, each a third of a turn from the last, 34 to 46 squares out.
        int mid = SIZE / 2;
        flatten(mid, mid, 4);
        startX = mid + 0.5f;
        startY = mid + 0.5f;
        String[][] kinds = {{"game", "The Old Cellars"}, {Settings.MAZE, "The Sunken Maze"}, {Settings.PIT, "The Shaft"}};
        float turn = dice.nextFloat() * 6.2832f;
        for (int i = 0; i < kinds.length; i++) {
            float a = turn + i * 6.2832f / kinds.length, far = 34f + dice.nextFloat() * 12f;
            Entrance e = new Entrance();
            e.x = Math.max(EDGE + 8, Math.min(SIZE - EDGE - 9, mid + Math.round((float) Math.cos(a) * far)));
            e.y = Math.max(EDGE + 8, Math.min(SIZE - EDGE - 9, mid + Math.round((float) Math.sin(a) * far)));
            e.ground = flatten(e.x, e.y, 5);
            e.name = kinds[i][1];
            long s = Dungeon.mix(seed, 500 + i, 0) % 1000000L;
            e.key = KEY + kinds[i][0] + ("game".equals(kinds[i][0]) ? "-" : "-3-") + s;
            entrances.add(e);
        }
        ease();
        float lowest = Float.MAX_VALUE;
        for (int i = 0; i < corner.length; i++) {
            if (corner[i] < WATER) corner[i] = WATER;
            lowest = Math.min(lowest, corner[i]);
        }

        level = Finishing.blank(SIZE, SIZE);
        level.levelName = NAME;
        level.theme = "DUNGEON";
        for (int y = EDGE; y < SIZE - EDGE; y++) {
            for (int x = EDGE; x < SIZE - EDGE; x++) {
                float ne = corner[at(x, y)], nw = corner[at(x + 1, y)], se = corner[at(x, y + 1)], sw = corner[at(x + 1, y + 1)];
                float low = Math.min(Math.min(ne, nw), Math.min(se, sw)), high = Math.max(Math.max(ne, nw), Math.max(se, sw));
                Tile t = ground(low, lowest);
                t.slopeNE = ne - low;
                t.slopeNW = nw - low;
                t.slopeSE = se - low;
                t.slopeSW = sw - low;
                if (high <= WATER) t.floorTex = 3;                // water
                else if (high - low > 0.34f) t.floorTex = 48;     // bare earth where it is steep
                level.tiles[x + y * SIZE] = t;
            }
        }
        for (Entrance e : entrances) {
            for (int y = e.y - 2; y <= e.y + 2; y++) {
                for (int x = e.x - 2; x <= e.x + 2; x++) {
                    boolean notch = x == e.x && y > e.y;
                    Tile t = ground(notch ? e.ground : e.ground + ROCK, lowest);
                    t.floorTex = 48;
                    level.tiles[x + y * SIZE] = t;
                }
            }
            TriggeredWarp warp = new TriggeredWarp();
            warp.x = e.x + 0.5f;
            warp.y = e.y + 1.5f;
            warp.z = e.ground + 0.5f;
            warp.collision.set(0.45f, 0.45f, 0.7f);
            warp.travelPath = e.key;
            warp.levelName = e.name;
            warp.generated = true;
            warp.levelTheme = "DUNGEON";
            warp.fogStart = 5f;
            warp.fogEnd = 22f;
            warp.id = e.key;
            // Walking into the notch goes in. (The game's Use finds a thing only within 0.7 of the player and under the
            // middle of the screen, and a warp can't be seen: a person stood before one and nothing happened.)
            warp.triggerType = com.interrupt.dungeoneer.entities.triggers.Trigger.TriggerType.PLAYER_TOUCHED;
            level.entities.add(warp);
            // A burning torch on the rock at each side of the notch's mouth, to find it by.
            Color warm = new Color(1f, 0.62f, 0.3f, 1f);
            level.entities.add(Pit.torch(e.x - 0.5f, e.y + 3.06f, e.ground + 1.6f, warm));
            level.entities.add(Pit.torch(e.x + 1.5f, e.y + 3.06f, e.ground + 1.6f, warm));
        }

        // Trees in clumps, pines on the high ground; none by the start, an entrance or the water.
        for (int y = EDGE + 1; y < SIZE - EDGE - 1; y++) {
            for (int x = EDGE + 1; x < SIZE - EDGE - 1; x++) {
                Tile t = level.tiles[x + y * SIZE];
                if (t == null || t.floorTex != 27 || near(x, y, 7)) continue;
                float wood = noise(x / 9f, y / 9f, 7);
                if (wood < 0.15f || dice.nextFloat() > 0.05f + 0.16f * (wood - 0.15f)) continue;
                float px = x + 0.5f, py = y + 0.5f, h = t.getFloorHeight(px, py);
                Model tree = new Model(h > 1.6f ? "meshes/pine.obj" : "meshes/tree.obj");
                tree.x = px;
                tree.y = py;
                tree.z = h + 0.5f;
                tree.isSolid = true;
                tree.isDynamic = false;
                tree.collision.set(0.2f, 0.2f, 2f);
                level.static_entities.add(tree);
                trees++;
            }
        }

        // The game's own outdoor look: its textures for these walls and floors, and its grass, stones and mist.
        level.genTheme = DungeonGenerator.GetGenData("OUTDOOR");
        Dungeon.seedAll(Dungeon.mix(seed, 72, 0));
        int before = level.entities.size + level.non_collidable_entities.size + level.static_entities.size;
        try {
            level.decorateLevel();
        } catch (Throwable problem) {
            Main.log("the game's outdoor decoration failed: " + problem);
            Main.trace(problem);
        }
        decorated = level.entities.size + level.non_collidable_entities.size + level.static_entities.size - before;

        level.skybox = new DrawableMesh("meshes/sky.obj", "sky.png");
        level.skyLightColor = new Color(0.62f, 0.66f, 0.85f, 1f);
        level.fogColor.set(0.30f, 0.09f, 0.22f, 1f);   // the sky's colour low down, so the far land fades into it
        level.fogStart = 14f;
        level.fogEnd = 58f;
        level.viewDistance = 60f;
        level.ambientSound = "env_outdoor.mp3";
        level.spawnMonsters = true;
        level.needsSaving = true;
        level.makeStairsDown = false;

        layout = new Layout(new int[] {0}, new int[] {0}, new int[] {SIZE}, new int[] {SIZE}, new float[0], new float[0]);
        layout.kind = STYLE;
        layout.seed = seed;
        layout.ambient = new float[] {0.10f, 0.10f, 0.15f};
        Settings s = new Settings();
        s.style = STYLE;
        s.floors = 1;
        s.seed = seed;
        s.seedFixed = true;
        layout.settings = s;
    }

    /** An open square under the sky: the game leaves out the ceiling for that ceiling texture, and lights the ground from the sky. */
    private static Tile ground(float floor, float lowest) {
        Tile t = new Tile();
        t.floorHeight = floor;
        t.ceilHeight = lowest + SKY;
        t.floorTex = 27;
        t.ceilTex = 36;
        return t;
    }

    private boolean near(int x, int y, int r) {
        if (Math.abs(x + 0.5f - startX) < r && Math.abs(y + 0.5f - startY) < r) return true;
        for (Entrance e : entrances) if (Math.abs(x - e.x) < r && Math.abs(y - e.y) < r) return true;
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            Tile t = level.getTileOrNull(x + dx, y + dy);
            if (t == null || t.floorTex == 3) return true;
        }
        return false;
    }

    private static boolean saidName;

    /**
     * Back out of an entrance: the game stands the player where they went in, touching the warp and facing as they last
     * did inside. Stood outside the notch instead, facing out (every notch opens to the south).
     */
    static void cameOut(Main main, Game g) {
        TriggeredWarp nearest = null;
        for (TriggeredWarp w : warps(g.level)) if (nearest == null || Math.abs(w.x - g.player.x) + Math.abs(w.y - g.player.y) < Math.abs(nearest.x - g.player.x) + Math.abs(nearest.y - g.player.y)) nearest = w;
        if (nearest == null || Math.abs(nearest.x - g.player.x) + Math.abs(nearest.y - g.player.y) > 4f) return;
        main.place(g.player, 0, nearest.x, nearest.y + 2.4f, Float.NaN, 90f, 0f, false);
        if (Main.PLAY) main.holdLook = false;
    }

    /** How many orbs were brought back out and paid for, in this run of the game. */
    static int handedIn;

    /**
     * Once a frame outdoors. The trial's stand-in for a quest: an orb carried back out from behind an entrance is taken
     * and paid for in gold, and the game's own end of the game (which it starts when the orb is picked up) is called off.
     */
    static void everyFrame(Game g) {
        if (Layout.now == null || !STYLE.equals(Layout.now.kind)) return;
        Player p = g.player;
        // Near an entrance, its name is shown (unless the game is saying something else).
        if ((Game.message.size == 0 || saidName) && Main.PLAY) {
            saidName = false;
            for (TriggeredWarp w : warps(g.level)) {
                if (Math.abs(p.x - w.x) > 3.5f || p.y < w.y || p.y > w.y + 6f) continue;
                Game.ShowMessage(w.levelName, 0.3f, 1f);
                saidName = true;
            }
        }
        if (!p.isHoldingOrb) return;
        int taken = 0;
        for (int i = p.inventory.size - 1; i >= 0; i--) {
            if (!(p.inventory.get(i) instanceof com.interrupt.dungeoneer.entities.items.QuestItem)) continue;
            p.removeFromInventory(p.inventory.get(i));
            taken++;
        }
        p.isHoldingOrb = false;
        p.gold += 100 * taken;
        handedIn += taken;
        Game.ShowMessage("You brought it back. 100 gold.", 5f, 1f);
        Main.log("outdoors: " + taken + " orb(s) brought back and paid for; the player's gold is now " + p.gold);
    }

    // ---- the dev requests

    /** Every warp of ours in a level. */
    static List<TriggeredWarp> warps(Level level) {
        List<TriggeredWarp> out = new ArrayList<TriggeredWarp>();
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) if (e instanceof TriggeredWarp && ((TriggeredWarp) e).travelPath != null && ((TriggeredWarp) e).travelPath.startsWith(KEY)) out.add((TriggeredWarp) e);
        }
        return out;
    }

    /** /overworld: where the game is (outdoors, or behind which entrance), and what the outdoor level holds. Answered anywhere. */
    static String info(Main main, Game g) {
        StringBuilder out = new StringBuilder("{");
        if (g == null || g.level == null || g.player == null) return "{\"playing\":false}";
        Level level = g.level;
        Player p = g.player;
        boolean outdoors = main.tower == level && Layout.now != null && STYLE.equals(Layout.now.kind);
        out.append("\"outdoors\":").append(outdoors);
        out.append(",\"level\":").append(DevServer.quote(String.valueOf(level.levelName))).append(",\"size\":\"").append(level.width).append('x').append(level.height).append('"');
        out.append(",\"travelKey\":").append(DevServer.quote(String.valueOf(p.getCurrentTravelKey())));
        out.append(",\"levelOfFloors\":").append(main.tower == level).append(",\"kind\":").append(DevServer.quote(main.tower == level && Layout.now != null ? Layout.now.kind : ""));
        out.append(",\"floors\":").append(main.tower == level && Layout.now != null ? Layout.now.floors : 0);
        out.append(String.format(Locale.ROOT, ",\"player\":[%.2f,%.2f,%.2f]", p.x, p.y, p.z - 0.5f));
        int monsters = 0, things = 0, orbs = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            things += list.size;
            for (Entity e : list) {
                if (e instanceof com.interrupt.dungeoneer.entities.Monster) monsters++;
                if (e instanceof com.interrupt.dungeoneer.entities.items.QuestItem) orbs++;
            }
        }
        int carried = 0;
        for (int i = 0; i < p.inventory.size; i++) if (p.inventory.get(i) instanceof com.interrupt.dungeoneer.entities.items.QuestItem) carried++;
        out.append(",\"things\":").append(things).append(",\"monsters\":").append(monsters).append(",\"orbsLying\":").append(orbs).append(",\"orbsCarried\":").append(carried)
                .append(",\"holdingOrb\":").append(p.isHoldingOrb).append(",\"gold\":").append(p.gold).append(",\"handedIn\":").append(handedIn);
        out.append(",\"stairsUp\":").append(level.up == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f]", level.up.x, level.up.y));
        out.append(",\"waysOut\":[");
        int ways = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e instanceof com.interrupt.dungeoneer.entities.Stairs) out.append(ways++ > 0 ? "," : "").append(String.format(Locale.ROOT, "\"stairs %s %.1f,%.1f\"", ((com.interrupt.dungeoneer.entities.Stairs) e).direction, e.x, e.y));
                if (e instanceof TriggeredWarp && ((TriggeredWarp) e).isExit) out.append(ways++ > 0 ? "," : "").append(String.format(Locale.ROOT, "\"exit warp %.1f,%.1f\"", e.x, e.y));
            }
        }
        for (int i = 0; i < level.tiles.length; i++) if (level.tiles[i] instanceof com.interrupt.dungeoneer.tiles.ExitTile) out.append(ways++ > 0 ? "," : "").append("\"exit door " + i % level.width + "," + i / level.width + "\"");
        out.append("],\"entrances\":[");
        int n = 0;
        for (TriggeredWarp w : warps(level)) {
            out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"name\":%s,\"key\":%s,\"at\":[%.1f,%.1f,%.2f]}", DevServer.quote(w.levelName), DevServer.quote(w.travelPath), w.x, w.y, w.z - 0.5f));
        }
        out.append("]");
        if (last != null && last.level == level) {
            out.append(",\"seed\":").append(last.seed).append(",\"trees\":").append(last.trees).append(",\"decorated\":").append(last.decorated).append(",\"builtMs\":").append(last.builtMs);
        }
        if (outdoors) {
            int open = 0, water = 0, sloped = 0;
            float steepest = 0f;
            for (Tile t : level.tiles) {
                if (t == null || t.blockMotion || t.renderSolid) continue;
                open++;
                if (t.floorTex == 3) water++;
                if (!t.isFlat()) sloped++;
                steepest = Math.max(steepest, t.getMaxFloorHeight() - t.getMinFloorHeight());
            }
            out.append(String.format(Locale.ROOT, ",\"open\":%d,\"water\":%d,\"sloped\":%d,\"steepest\":%.3f", open, water, sloped, steepest));
        }
        return out.append("}").toString();
    }

    /**
     * /enter?n=0: stands the player in entrance n's notch and fires its warp as the player's use of it does (the game's
     * loading screen, then the level behind it). /enter?n=0&look=1 only stands them before it, looking at it.
     */
    static String enter(Main main, Game g, int n, boolean lookOnly) {
        List<TriggeredWarp> warps = warps(g.level);
        if (n < 0 || n >= warps.size()) return "{\"error\":\"no such entrance\"}";
        TriggeredWarp w = warps.get(n);
        main.place(g.player, 0, w.x, w.y + (lookOnly ? 4.5f : 1.0f), Float.NaN, 270f, lookOnly ? 4f : 0f, false);
        if (!lookOnly) w.use(g.player, 0f, 0f);
        return "{\"entrance\":" + DevServer.quote(w.levelName) + ",\"key\":" + DevServer.quote(w.travelPath) + ",\"fired\":" + !lookOnly + "}";
    }

    /** /leave: the way back out used as the game does it (its stairs up, or its exit door, both of which go back along the travel path). */
    static String leave(Game g) {
        if (!inside(g)) return "{\"error\":\"not behind an entrance\"}";
        String key = g.player.getCurrentTravelKey();
        g.doLevelExit(null);
        return "{\"left\":" + DevServer.quote(key) + ",\"now\":" + DevServer.quote(String.valueOf(g.level.levelName)) + "}";
    }

    /** /land?name=N&scale=4: a picture of the outdoor level from above (height as light and dark, water, trees, entrances, the player). */
    static String picture(Game g, String name, int scale) {
        Level level = g.level;
        int s = Math.max(1, Math.min(8, scale));
        com.badlogic.gdx.graphics.Pixmap p = new com.badlogic.gdx.graphics.Pixmap(level.width * s, level.height * s, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
        p.setColor(0.08f, 0.08f, 0.08f, 1f);
        p.fill();
        for (int y = 0; y < level.height; y++) {
            for (int x = 0; x < level.width; x++) {
                Tile t = level.getTileOrNull(x, y);
                if (t == null || t.renderSolid) continue;
                float h = t.getFloorHeight(x + 0.5f, y + 0.5f), v = Math.max(0f, Math.min(1f, (h + 2f) / 7f));
                if (t.floorTex == 3) p.setColor(0.15f, 0.35f, 0.8f, 1f);
                else if (t.floorTex == 48 || t.floorTex == 41 || t.floorTex == 45) p.setColor(0.3f + 0.4f * v, 0.25f + 0.3f * v, 0.15f + 0.2f * v, 1f);
                else p.setColor(0.1f + 0.3f * v, 0.3f + 0.6f * v, 0.1f + 0.25f * v, 1f);
                p.fillRectangle(x * s, y * s, s, s);
            }
        }
        p.setColor(0.02f, 0.2f, 0.05f, 1f);
        for (Entity e : level.static_entities) if (e instanceof Model && ((Model) e).meshFile != null && (((Model) e).meshFile.contains("tree") || ((Model) e).meshFile.contains("pine"))) p.fillRectangle((int) (e.x * s) - s / 4, (int) (e.y * s) - s / 4, Math.max(2, s / 2), Math.max(2, s / 2));
        p.setColor(1f, 0.5f, 0f, 1f);
        for (TriggeredWarp w : warps(level)) p.fillRectangle((int) (w.x * s) - s, (int) (w.y * s) - s, 2 * s, 2 * s);
        p.setColor(1f, 0f, 0f, 1f);
        for (Entity e : level.entities) if (e instanceof com.interrupt.dungeoneer.entities.Monster) p.fillRectangle((int) (e.x * s) - s / 2, (int) (e.y * s) - s / 2, s, s);
        p.setColor(1f, 1f, 1f, 1f);
        p.fillRectangle((int) (g.player.x * s) - s / 2, (int) (g.player.y * s) - s / 2, s, s);
        try {
            String file = DevServer.save(p, name);
            return "{\"file\":" + DevServer.quote(file) + "}";
        } catch (Exception problem) {
            return "{\"error\":" + DevServer.quote(String.valueOf(problem)) + "}";
        } finally {
            p.dispose();
        }
    }
}
