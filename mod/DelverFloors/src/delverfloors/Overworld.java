package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A trial (DELVERFLOORS_LEVEL=overworld): an outdoor level of our own, of a fixed size, with dungeons behind entrances.
 * OVERWORLD.md says why it is not the game's unfinished overworld, and what this trial found.
 *
 * The land is one ordinary level of SIZE by SIZE squares under an open sky, made by OverworldLand: heights from the seed
 * as sloped squares (every corner shared by the four squares round it, so the ground has no steps), land of seven kinds,
 * a town (OverworldTown) with the elder who gives the quests (OverworldQuests) and traders, entrances, ruins, roads,
 * trees and the game's own outdoor decoration. To the rest of the mod it is a level of one floor (Layout), so the map,
 * the saving and the quick path finding work on it as on any other.
 *
 * An entrance is a rock with a notch in it, and in the notch one of the game's own warps (TriggeredWarp), which the game
 * saves, loads and comes back from by itself. What is behind it is told by the warp's travel path, which the game keeps
 * for the player while they are inside (THING is the quest's thing put in it, OverworldQuests):
 *
 *   dfo-game-SEED-THING             one of the game's generated levels, the game's own from end to end (its stairs up lead back)
 *   dfo-maze-FLOORS-SEED-THING      a level of floors of ours, put in where the game's warp arrives (Main.install), saved
 *   dfo-pit-FLOORS-SEED-THING       under that travel path with its layout beside it, and left by its way out (the game's
 *   dfo-dungeon-FLOORS-SEED-THING   exit door leads back along a travel path instead of ending the game)
 *
 * Outdoor levels made before the town (2026-12-17) have no last number: no thing is put in behind their entrances.
 */
final class Overworld {
    static final String STYLE = "overworld", NAME = "Adventure", KEY = "dfo-";
    /** The name the outdoor level had before it was called an Adventure (games saved then). */
    static final String OLD_NAME = "Custom Game: Outdoors";

    /** Whether a level is the outdoor level, by its name (now or as it was). */
    static boolean named(Level level) {
        return level != null && (NAME.equals(level.levelName) || OLD_NAME.equals(level.levelName));
    }
    /** Squares a side (10 of the game's pieces of 17), and how many at the edge are left solid. */
    static final int SIZE = 170, EDGE = 3;
    /** The height of the water, how high the sky is above the lowest ground, and how much a corner may differ from the next. */
    static final float WATER = -1.3f, SKY = 14f, STEEP = 0.42f;
    /** How high an entrance's rock stands over its ground. */
    static final float ROCK = 2.6f;

    static final class Entrance {
        int x, y, ring;
        float ground, walk;
        String key, name, kind;
        /** Blocked by fallen rock until the ground splits (OverworldOpenings). */
        boolean sealed;
    }

    Level level;
    Layout layout;
    long seed;
    float startX, startY;
    /** What a death is in it (OverworldDeath): with any but One Life, it has fires to rest by. */
    String death = OverworldDeath.ONE;
    /** Whether it has the story (Settings.story, OverworldStory): 0 for a land made as they were before it. */
    int story;
    final List<Entrance> entrances = new ArrayList<Entrance>();
    int trees, decorated;
    long builtMs;
    OverworldLand land;
    OverworldTown town;
    OverworldCreatures creatures;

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
        if (p.length < 4 || !(Settings.MAZE.equals(p[1]) || Settings.PIT.equals(p[1]) || Settings.DUNGEON.equals(p[1]) || Settings.CASTLE.equals(p[1]))) return null;
        Settings s = new Settings();
        s.style = p[1];
        s.floors = Main.number(p[2], 3);
        s.seed = Settings.seedOf(p[3]);
        s.seedFixed = true;
        s.chase = 0;   // the orb is something to bring back, not the end of the game
        // A maze is laid in thin layers. Only a new one: a maze already gone into is loaded with the way it was laid
        // (ThingsSave), as are those of an Adventure begun before.
        if (Settings.MAZE.equals(s.style)) s.maze = Settings.LAYERED;
        s.tidy();
        return s;
    }

    // ---- building

    static Overworld build(Settings settings) {
        long began = System.nanoTime();
        Overworld o = new Overworld();
        o.seed = settings.seed;
        o.death = settings.death;
        o.story = settings.story;
        o.land = new OverworldLand(o);
        o.land.make();
        o.layout = new Layout(new int[] {0}, new int[] {0}, new int[] {SIZE}, new int[] {SIZE}, new float[0], new float[0]);
        o.layout.kind = STYLE;
        o.layout.seed = o.seed;
        o.layout.ambient = new float[] {0.10f, 0.10f, 0.15f};
        Settings s = new Settings();
        s.style = STYLE;
        s.floors = 1;
        s.seed = o.seed;
        s.seedFixed = true;
        s.death = o.death;
        s.story = o.story;
        o.layout.settings = s;
        o.builtMs = (System.nanoTime() - began) / 1000000L;
        OverworldLand l = o.land;
        Main.log(String.format(Locale.ROOT, "the outdoor land: a river of %d squares (%d of them fords), %d bridge pieces, %d squares of crags", l.riverSquares, l.fords, l.bridges, l.cragSquares));
        Main.log(String.format(Locale.ROOT, "the outdoor level: %d by %d squares, seed %d; the town at (%d, %d) with %d houses; %d entrances, %d ruins, %d road squares, %d of tracks; %d trees, %d rocks, %d bushes, %d things of ours, %d of the game's decoration; made in %d ms",
                SIZE, SIZE, o.seed, l.townX, l.townY, o.town.houses.size(), o.entrances.size(), l.ruins.size(), l.roadSquares, l.trackSquares, o.trees, l.rocks, l.bushes, l.props, o.decorated, o.builtMs));
        Main.log("the land: " + l.account());
        for (Entrance e : o.entrances) Main.log(String.format(Locale.ROOT, "  entrance %d, %s (%s) at (%d, %d), %.0f squares from the town%s", e.ring, e.name, e.key, e.x, e.y, Math.hypot(e.x - l.townX, e.y - l.townY), e.sealed ? ", sealed" : ""));
        Main.log("the land's " + l.regions.account());
        for (int[] r : l.ruins) Main.log(String.format(Locale.ROOT, "  ruin: %s at (%d, %d), in a %s region", OverworldLand.PLACE_NAMES[r[2]], r[0], r[1], OverworldLand.NAMES[l.regions.kind[l.regions.cell(r[0], r[1])]]));
        for (int[] p : l.places) Main.log(String.format(Locale.ROOT, "  place: %s at (%d, %d), in a %s region", OverworldLand.PLACE_NAMES[p[2]], p[0], p[1], OverworldLand.NAMES[l.regions.kind[p[3]]]));
        last = o;
        return o;
    }

    private static boolean saidName;

    /**
     * Back out of an entrance: the game stands the player where they went in, touching the warp and facing as they last
     * did inside. Stood in the cave's mouth instead, facing out (every mouth opens to the south).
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
        if (Layout.now == null || !STYLE.equals(Layout.now.kind) || g.level == null || g.player == null) return;   // none on the main menu
        Player p = g.player;
        // Only our creatures outdoors: the game's spawner (on in games saved before them) brings people of the level's theme.
        if (g.level.spawnMonsters) g.level.spawnMonsters = false;
        OverworldQuests.everyFrame(g);
        OverworldBoard.everyFrame(g);
        OverworldOpenings.everyFrame(g);
        OverworldStory.everyFrame(g);
        OverworldCastle.everyFrame(g);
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

    /** [{"name":N,"n":count},...], for the monsters and items of a level by the game's names (which may differ only in case). */
    private static String kinds(java.util.Map<String, Integer> counts) {
        StringBuilder out = new StringBuilder("[");
        for (java.util.Map.Entry<String, Integer> e : counts.entrySet())
            out.append(out.length() > 1 ? "," : "").append("{\"name\":").append(DevServer.quote(e.getKey())).append(",\"n\":").append(e.getValue()).append('}');
        return out.append(']').toString();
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
        java.util.Map<String, Integer> monsterKinds = new java.util.TreeMap<String, Integer>(), itemKinds = new java.util.TreeMap<String, Integer>();
        for (Array<Entity> list : Dungeon.lists(level)) {
            things += list.size;
            for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (e instanceof com.interrupt.dungeoneer.entities.Monster) {
                    monsters++;
                    String n = String.valueOf(((com.interrupt.dungeoneer.entities.Monster) e).name);
                    monsterKinds.put(n, monsterKinds.containsKey(n) ? monsterKinds.get(n) + 1 : 1);
                } else if (e instanceof com.interrupt.dungeoneer.entities.Item) {
                    String n = String.valueOf(((com.interrupt.dungeoneer.entities.Item) e).name);
                    itemKinds.put(n, itemKinds.containsKey(n) ? itemKinds.get(n) + 1 : 1);
                }
                if (e instanceof com.interrupt.dungeoneer.entities.items.QuestItem) orbs++;
            }
        }
        int carried = 0;
        for (int i = 0; i < p.inventory.size; i++) if (p.inventory.get(i) instanceof com.interrupt.dungeoneer.entities.items.QuestItem) carried++;
        out.append(",\"things\":").append(things).append(",\"monsters\":").append(monsters).append(",\"orbsLying\":").append(orbs).append(",\"orbsCarried\":").append(carried)
                .append(",\"holdingOrb\":").append(p.isHoldingOrb).append(",\"gold\":").append(p.gold).append(",\"handedIn\":").append(handedIn);
        out.append(",\"monsterKinds\":").append(kinds(monsterKinds)).append(",\"itemKinds\":").append(kinds(itemKinds));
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
            OverworldLand l = last.land;
            out.append(String.format(Locale.ROOT, ",\"town\":[%d,%d,%.2f],\"houses\":%d,\"elder\":[%.1f,%.1f],\"roads\":%d,\"tracks\":%d,\"rocks\":%d,\"bushes\":%d,\"props\":%d,\"land\":%s",
                    l.townX, l.townY, l.townGround, last.town.houses.size(), last.town.elderX, last.town.elderY, l.roadSquares, l.trackSquares, l.rocks, l.bushes, l.props, DevServer.quote(l.account())));
            out.append(String.format(Locale.ROOT, ",\"river\":%d,\"fords\":%d,\"bridges\":%d,\"crags\":%d,\"chimneys\":%d,\"gardens\":%d,\"hipped\":%d",
                    l.riverSquares, l.fords, l.bridges, l.cragSquares, last.town.chimneys, last.town.gardens, last.town.hippedRoofs));
            out.append(",\"ruins\":[");
            for (int i = 0; i < l.ruins.size(); i++) out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"kind\":\"%s\",\"at\":[%d,%d]}", new String[] {"watchtower", "chapel", "farmstead"}[l.ruins.get(i)[2]], l.ruins.get(i)[0], l.ruins.get(i)[1]));
            out.append("],\"places\":[");
            for (int i = 0; i < l.places.size(); i++) {
                int[] pl = l.places.get(i);
                int caches = 0;
                for (Entity e : level.entities) if ((OverworldLand.CACHE + i).equals(e.id)) caches++;
                out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"kind\":%s,\"at\":[%d,%d],\"region\":%s,\"cache\":%d}", DevServer.quote(OverworldLand.PLACE_NAMES[pl[2]]), pl[0], pl[1], DevServer.quote(OverworldLand.NAMES[l.regions.kind[pl[3]]]), caches));
            }
            out.append("],\"regions\":").append(DevServer.quote(l.regions.account()));
            out.append(",\"sealed\":[");
            int m = 0;
            for (Entrance e : l.o.entrances) if (e.sealed) out.append(m++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"name\":%s,\"key\":%s,\"ring\":%d,\"at\":[%d,%d],\"ground\":%.2f}", DevServer.quote(e.name), DevServer.quote(e.key), e.ring, e.x, e.y, e.ground));
            out.append("],\"shops\":[");
            int k = 0;
            for (Entity e : level.entities) if (e instanceof com.interrupt.dungeoneer.entities.triggers.TriggeredShop && e.id != null && e.id.startsWith(OverworldQuests.SHOP)) out.append(k++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"who\":%s,\"at\":[%.1f,%.1f]}", DevServer.quote(e.id.substring(OverworldQuests.SHOP.length())), e.x, e.y));
            out.append("]");
            if (last.creatures != null) out.append(",\"creatures\":").append(last.creatures.creatures).append(",\"eggs\":").append(last.creatures.eggs);
        }
        if (outdoors) out.append(",\"beasts\":").append(OverworldCreatures.json(level));
        if (outdoors && OverworldBoard.board(level) != null) out.append(",\"noticeBoard\":").append(OverworldBoard.info(g));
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

    /**
     * /landcheck: water not clearly below the dry ground beside it (a water square less than 0.05 under the lowest corner
     * of a square next to it: level with the sand, it looks laid on top), the pools and the small ones, and with r the
     * heights of the squares within r of (x, y) (up to 4) and the things within r: their kind, place and turn.
     */
    static String landCheck(Game g, float px, float py, float r) {
        Level level = g.level;
        int high = 0;
        StringBuilder places = new StringBuilder();
        int[][] next = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = 1; y < level.height - 1; y++) for (int x = 1; x < level.width - 1; x++) {
            Tile t = level.getTileOrNull(x, y);
            if (t == null || t.renderSolid || t.floorTex != 3) continue;
            for (int[] d : next) {
                Tile n = level.getTileOrNull(x + d[0], y + d[1]);
                if (n == null || n.renderSolid || n.floorTex == 3) continue;
                // The lowest corner of the dry square, against the water's face (its floor height: the game wades a body 0.4 lower).
                float w = t.floorHeight + Math.max(Math.max(t.slopeNE, t.slopeNW), Math.max(t.slopeSE, t.slopeSW));
                float land = n.floorHeight + Math.min(Math.min(n.slopeNE, n.slopeNW), Math.min(n.slopeSE, n.slopeSW));
                if (w - land < -0.05f) continue;   // water at least a little below the bank is right
                if (high < 30) places.append(high > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"at\":[%d,%d],\"water\":%.2f,\"land\":[%d,%d],\"landHeight\":%.2f,\"landTex\":%d}", x, y, w, x + d[0], y + d[1], land, n.floorTex));
                high++;
            }
        }
        // Pools: water squares joined side by side, the small ones listed (size, a square of each, its height and its neighbours').
        StringBuilder pools = new StringBuilder();
        boolean[] seen = new boolean[level.width * level.height];
        int poolCount = 0;
        for (int y = 1; y < level.height - 1; y++) for (int x = 1; x < level.width - 1; x++) {
            Tile t = level.getTileOrNull(x, y);
            if (t == null || t.renderSolid || t.floorTex != 3 || seen[x + y * level.width]) continue;
            java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<int[]>();
            open.add(new int[]{x, y});
            seen[x + y * level.width] = true;
            int size = 0;
            float lowest = Float.MAX_VALUE;
            while (!open.isEmpty()) {
                int[] c = open.poll();
                size++;
                for (int[] d : next) {
                    int nx = c[0] + d[0], ny = c[1] + d[1];
                    Tile n = level.getTileOrNull(nx, ny);
                    if (n == null || n.renderSolid) continue;
                    if (n.floorTex != 3) {
                        lowest = Math.min(lowest, n.getFloorHeight(nx + 0.5f, ny + 0.5f));
                        continue;
                    }
                    if (seen[nx + ny * level.width]) continue;
                    seen[nx + ny * level.width] = true;
                    open.add(new int[]{nx, ny});
                }
            }
            poolCount++;
            if (size <= 16 && pools.length() < 3000) pools.append(pools.length() > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"size\":%d,\"at\":[%d,%d],\"water\":%.2f,\"slopes\":[%.2f,%.2f,%.2f,%.2f],\"lowestBeside\":%.2f}",
                    size, x, y, t.floorHeight, t.slopeNE, t.slopeNW, t.slopeSE, t.slopeSW, lowest));
        }
        StringBuilder squares = new StringBuilder();
        if (r > 0f && r <= 4f) for (int y = (int) (py - r); y <= (int) (py + r); y++) {
            squares.append(squares.length() > 0 ? "," : "").append('"').append(y).append(':');
            for (int x = (int) (px - r); x <= (int) (px + r); x++) {
                Tile t = level.getTileOrNull(x, y);
                if (t == null || t.renderSolid) squares.append(" #");
                else squares.append(String.format(Locale.ROOT, " %s%.2f/%.2f/%.2f/%.2f", t.floorTex == 3 ? "~" : "", t.getNEFloorHeight(), t.getNWFloorHeight(), t.getSEFloorHeight(), t.getSWFloorHeight()));
            }
            squares.append('"');
        }
        StringBuilder props = new StringBuilder();
        if (r > 0f) {
            int n = 0;
            for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (Math.hypot(e.x - px, e.y - py) > r) continue;
                String what = e instanceof Model ? ((Model) e).meshFile : e instanceof com.interrupt.dungeoneer.entities.Prefab ? "Prefab " + ((com.interrupt.dungeoneer.entities.Prefab) e).name
                        : e.getClass().getSimpleName() + (e.id == null ? "" : " " + e.id);
                props.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"what\":%s,\"at\":[%.2f,%.2f,%.2f],\"turn\":%.0f}", DevServer.quote(String.valueOf(what)), e.x, e.y, e.z,
                        e instanceof Model ? ((Model) e).rotation.z : 0f));
            }
        }
        return "{\"waterAboveLand\":" + high + ",\"places\":[" + places + "],\"pools\":" + poolCount + ",\"smallPools\":[" + pools + "],\"squares\":[" + squares + "],\"props\":[" + props + "]}";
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
                float h = t.getFloorHeight(x + 0.5f, y + 0.5f), v = Math.max(0f, Math.min(1f, (h + 2f) / 11f));
                int f = t.floorTex;
                if (f == 3) p.setColor(0.15f, 0.35f, 0.8f, 1f);
                else if (f == 48 || f == 41 || f == 49) p.setColor(0.55f + 0.3f * v, 0.42f + 0.25f * v, 0.25f + 0.15f * v, 1f);   // roads and tracks
                else if (f == 43) p.setColor(0.8f, 0.74f, 0.5f, 1f);                                                              // sand
                else if (f == 2 || f == 22) p.setColor(0.62f, 0.62f, 0.66f, 1f);                                                   // cobbles, flags
                else if (f == 54 || f == 13) p.setColor(0.7f, 0.25f, 0.15f, 1f);                                                   // roofs
                else if (f == 4 || f == 33 || f == 58) p.setColor(0.3f + 0.35f * v, 0.3f + 0.3f * v, 0.32f + 0.3f * v, 1f);        // rock
                else if (f == 32 || f == 1) p.setColor(0.22f + 0.15f * v, 0.18f + 0.1f * v, 0.16f + 0.1f * v, 1f);                 // ash
                else if (f == 5) p.setColor(0.12f + 0.15f * v, 0.28f + 0.25f * v, 0.2f + 0.15f * v, 1f);                            // marsh
                else p.setColor(0.1f + 0.3f * v, 0.3f + 0.6f * v, 0.1f + 0.25f * v, 1f);
                // A cliff (a step higher than the player climbs to the square beside): drawn dark.
                Tile r = level.getTileOrNull(x + 1, y), d = level.getTileOrNull(x, y + 1);
                if (r != null && !r.renderSolid && Math.abs(r.getFloorHeight(x + 1.02f, y + 0.5f) - t.getFloorHeight(x + 0.98f, y + 0.5f)) > 0.6f
                        || d != null && !d.renderSolid && Math.abs(d.getFloorHeight(x + 0.5f, y + 1.02f) - t.getFloorHeight(x + 0.5f, y + 0.98f)) > 0.6f) p.setColor(0.12f, 0.1f, 0.1f, 1f);
                p.fillRectangle(x * s, y * s, s, s);
            }
        }
        p.setColor(0.02f, 0.2f, 0.05f, 1f);
        for (Entity e : level.static_entities) if (e instanceof Model && ((Model) e).meshFile != null && (((Model) e).meshFile.contains("tree") || ((Model) e).meshFile.contains("pine"))) p.fillRectangle((int) (e.x * s) - s / 4, (int) (e.y * s) - s / 4, Math.max(2, s / 2), Math.max(2, s / 2));
        p.setColor(0.6f, 0.4f, 0.15f, 1f);
        for (Entity e : level.static_entities) if (e instanceof Model && ((Model) e).meshFile != null && ((Model) e).meshFile.contains("bridge")) p.fillRectangle((int) (e.x * s) - s / 2, (int) (e.y * s) - s / 2, s, s);
        p.setColor(1f, 0.5f, 0f, 1f);
        for (TriggeredWarp w : warps(level)) p.fillRectangle((int) (w.x * s) - s, (int) (w.y * s) - s, 2 * s, 2 * s);
        // The regions' borders (thin, dark), the places of interest (magenta) and the sealed entrances (grey), when this run made the land.
        OverworldLand made = last == null ? null : last.land;
        if (made != null && made.level == level) {
            p.setColor(0f, 0f, 0f, 0.35f);
            for (int y = 0; y < level.height; y++) for (int x = 0; x < level.width - 1; x++) {
                if (made.regions.cell(x, y) != made.regions.cell(x + 1, y) || y + 1 < level.height && made.regions.cell(x, y) != made.regions.cell(x, y + 1)) p.fillRectangle(x * s, y * s, Math.max(1, s / 2), Math.max(1, s / 2));
            }
            p.setColor(1f, 0.2f, 1f, 1f);
            for (int[] r : made.ruins) p.fillRectangle(r[0] * s - s, r[1] * s - s, 3 * s, 3 * s);
            for (int[] q : made.places) p.fillRectangle(q[0] * s - s, q[1] * s - s, 3 * s, 3 * s);
            p.setColor(0.75f, 0.75f, 0.75f, 1f);
            for (Entrance e : made.o.entrances) if (e.sealed) p.fillRectangle(e.x * s - s, e.y * s - s, 2 * s, 2 * s);
        }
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
