package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.dungeoneer.tiles.TileData;
import com.interrupt.managers.TileManager;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The dev server's help with a generated dungeon (Dungeon): what it is, a map of it, paths across a floor. */
final class DungeonTests {
    /** Monsters taken out of the level by /monsters?on=0, to be put back. */
    private static final List<Entity> heldMonsters = new ArrayList<Entity>();

    private DungeonTests() {
    }

    /** What the dungeon is: its seed, its floors and links, how long it took, its size, memory. */
    static String info(Main main) {
        Dungeon d = Dungeon.last;
        if (d == null || Layout.now != d.layout) return "{\"error\":\"the level is not a generated dungeon\"}";
        Layout l = d.layout;
        Runtime rt = Runtime.getRuntime();
        StringBuilder out = new StringBuilder();
        int chunks = GameManager.renderer.chunks == null ? -1 : GameManager.renderer.chunks.size;
        int things = 0;
        java.util.Map<String, Integer> kinds = new java.util.TreeMap<String, Integer>();
        for (Array<Entity> list : Dungeon.lists(d.level)) {
            things += list.size;
            for (Entity e : list) {
                String kind = e.getClass().getSimpleName();
                kinds.put(kind, kinds.containsKey(kind) ? kinds.get(kind) + 1 : 1);
            }
        }
        StringBuilder kindText = new StringBuilder("{");
        for (java.util.Map.Entry<String, Integer> kind : kinds.entrySet()) {
            if (kindText.length() > 1) kindText.append(',');
            kindText.append('"').append(kind.getKey()).append("\":").append(kind.getValue());
        }
        kindText.append('}');
        out.append(String.format(Locale.ROOT, "{\"seed\":%d,\"rooms\":%b,\"floors\":%d,\"size\":[%d,%d],\"part\":[%d,%d],\"pieces\":%d,\"things\":%d,"
                        + "\"generateMs\":%d,\"finishMs\":%d,\"joinMs\":%d,\"initMs\":%d,\"memoryUsedMb\":%.1f,\"memoryMaxMb\":%.1f,"
                        + "\"copiedLights\":%d,\"unshadowedLights\":%d,\"shaftLights\":%d,\"clearedThings\":%d,\"nearLinksOnly\":%b,\"start\":[%.2f,%.2f],"
                        + "\"kinds\":%s,",
                d.seed, l.settings.rooms, l.floors, d.level.width, d.level.height, l.width[0], l.depth[0], chunks, things,
                d.generateMillis, d.finishMillis, d.joinMillis, main.initMillis, (rt.totalMemory() - rt.freeMemory()) / 1048576.0,
                rt.maxMemory() / 1048576.0, d.copiedLights, d.unshadowedLights, d.shaftLights, d.clearedThings, Layout.nearLinksOnly, d.startX, d.startY,
                kindText));
        out.append("\"floorList\":[");
        for (Dungeon.Floor f : d.floors) {
            if (f.index > 0) out.append(',');
            out.append(String.format(Locale.ROOT, "{\"floor\":\"%s\",\"name\":%s,\"theme\":\"%s\",\"dungeonLevel\":%d,\"seed\":%d,\"tries\":%d,"
                            + "\"origin\":[%d,%d],\"mapAt\":[%d,%d],\"mapSize\":[%d,%d],\"low\":%.3f,\"high\":%.3f,\"shift\":%.3f,"
                            + "\"bandLow\":%.3f,\"bandHigh\":%.3f,\"up\":[%d,%d],\"upFrom\":\"%s\",\"down\":[%d,%d],\"monsters\":%d,\"items\":%d,\"lights\":%d}",
                    Layout.name(f.index), DevServer.quote(f.name), f.theme, f.dungeonLevel, f.seed, f.attempts, l.originX[f.index], l.originY[f.index],
                    f.offX, f.offY, f.width, f.depth, f.low, f.high, f.shift, Math.max(-999f, l.bandLow(f.index)), Math.min(999f, l.bandHigh(f.index)),
                    f.upX < 0 ? -1 : f.offX + f.upX, f.upX < 0 ? -1 : f.offY + f.upY, f.upKind,
                    f.downX < 0 ? -1 : f.offX + f.downX, f.downX < 0 ? -1 : f.offY + f.downY, f.monsters, f.items, f.lights));
        }
        // Fingerprints of each floor's squares and things, to see whether a seed makes the same floors again.
        out.append("],\"fingerprints\":[");
        for (int k = 0; k < l.floors; k++) {
            long tiles = 17, things2 = 17, lights = 17;
            for (int y = l.originY[k]; y < l.originY[k] + l.depth[k]; y++) {
                for (int x = l.originX[k]; x < l.originX[k] + l.width[k]; x++) {
                    Tile t = d.level.getTileOrNull(x, y);
                    if (t == null) continue;
                    tiles = tiles * 31 + x * 7919L + y + Float.floatToIntBits(t.floorHeight) + 3L * Float.floatToIntBits(t.ceilHeight) + t.floorTex * 13L + t.wallTex;
                }
            }
            for (Array<Entity> list : Dungeon.lists(d.level)) {
                for (Entity e : list) {
                    if (l.floorAt(e.x, e.y) != k) continue;
                    long h = e.getClass().getName().hashCode() * 1000003L + Math.round(e.x * 100) * 7919L + Math.round(e.y * 100);
                    if (e instanceof Light) lights += h; else things2 += h;   // a sum: the same whatever the order of the lists
                }
            }
            out.append(k > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"floor\":\"%s\",\"squares\":\"%x\",\"lights\":\"%x\",\"things\":\"%x\"}",
                    Layout.name(k), tiles, lights, things2));
        }
        out.append("],\"links\":[");
        for (int i = 0; i < d.links.size(); i++) {
            Dungeon.Link k = d.links.get(i);
            if (i > 0) out.append(',');
            out.append(String.format(Locale.ROOT, "{\"upper\":\"%s\",\"lower\":\"%s\",\"x\":%d,\"y\":%d,\"w\":%d,\"d\":%d,\"centre\":[%.2f,%.2f],"
                            + "\"rim\":[%d,%d],\"exit\":[%d,%d],\"upperFloor\":%.3f,\"lowerFloor\":%.3f,\"upperCeiling\":%.3f,\"cross\":%.3f,\"split\":%.3f}",
                    Layout.name(k.upper), Layout.name(k.upper + 1), k.x, k.y, k.w, k.d, k.x + k.w / 2f, k.y + k.d / 2f, k.rimX, k.rimY, k.exitX, k.exitY,
                    k.upperFloor, k.lowerFloor, k.upperCeiling, l.cross[k.upper], l.split[k.upper]));
        }
        return out.append("]}").toString();
    }

    /**
     * A picture of the whole level, `scale` pixels a square: each floor's part (outlined), its open squares shaded
     * by height within the floor (light high, dark low) and tinted by its theme, water blue, the hole down from a
     * floor red, the landing from the floor above green, monsters magenta, items white, the start a white cross.
     */
    static String map(String name, int scale, Player reachFrom) {
        Dungeon d = Dungeon.last;
        if (d == null || Layout.now != d.layout) return "{\"error\":\"the level is not a generated dungeon\"}";
        Level level = d.level;
        Layout l = d.layout;
        int s = Math.max(1, Math.min(8, scale));
        Pixmap p = new Pixmap(level.width * s, level.height * s, Pixmap.Format.RGBA8888);
        p.setColor(0.04f, 0.04f, 0.05f, 1f);
        p.fill();
        for (int k = 0; k < l.floors; k++) {
            Dungeon.Floor f = d.floors.get(k);
            Color tint = tint(f.theme);
            p.setColor(0.09f, 0.09f, 0.11f, 1f);
            p.fillRectangle(l.originX[k] * s + 1, l.originY[k] * s + 1, l.width[k] * s - 2, l.depth[k] * s - 2);
            for (int y = l.originY[k]; y < l.originY[k] + l.depth[k]; y++) {
                for (int x = l.originX[k]; x < l.originX[k] + l.width[k]; x++) {
                    Tile t = level.getTileOrNull(x, y);
                    if (t == null || t.renderSolid) continue;
                    if (t.blockMotion || t.getMinOpenHeight() <= 0.1f) {
                        p.setColor(0.2f, 0.2f, 0.2f, 1f);
                    } else {
                        float floor = t.floorHeight - f.shift;
                        float lit = 0.35f + 0.65f * clamp((floor - (f.low + 0.4f)) / Math.max(0.5f, f.high - f.low - 1.4f), 0f, 1f);
                        TileData data = TileManager.instance.getDataForTile(t);
                        if (data != null && data.isWater) p.setColor(0.15f, 0.35f, 0.9f, 1f);
                        else if (data != null && data.darkenFloor) p.setColor(0.25f, 0f, 0.25f, 1f);
                        else p.setColor(tint.r * lit, tint.g * lit, tint.b * lit, 1f);
                    }
                    p.fillRectangle(x * s, y * s, s, s);
                }
            }
        }
        if (reachFrom != null) {
            // The squares of the player's floor a body can walk to from where the player is: a dot in each.
            int[] reached = reach(level, reachFrom);
            int k = l.floorAt(reachFrom.x, reachFrom.y);
            p.setColor(0.3f, 1f, 1f, 1f);
            for (int i = 0; i < reached.length; i++) {
                if (reached[i] < 0) continue;
                int x = l.originX[k] + i % l.width[k], y = l.originY[k] + i / l.width[k];
                p.fillRectangle(x * s + s / 3, y * s + s / 3, Math.max(1, s / 3), Math.max(1, s / 3));
            }
        }
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e instanceof Monster) p.setColor(1f, 0.2f, 1f, 1f);
                else if (e instanceof Item) p.setColor(1f, 1f, 1f, 1f);
                else continue;
                p.fillRectangle((int) (e.x * s) - 1, (int) (e.y * s) - 1, Math.max(2, s / 2), Math.max(2, s / 2));
            }
        }
        for (Dungeon.Link k : d.links) {
            int a = k.upper, b = k.upper + 1;
            p.setColor(1f, 0.1f, 0.1f, 1f);
            p.fillRectangle((l.originX[a] + k.x) * s, (l.originY[a] + k.y) * s, k.w * s, k.d * s);
            p.setColor(0.1f, 1f, 0.2f, 1f);
            p.fillRectangle((l.originX[b] + k.x) * s, (l.originY[b] + k.y) * s, k.w * s, k.d * s);
            // A ring round both, a little wider, so they show at a glance.
            p.setColor(1f, 1f, 0.2f, 1f);
            p.drawRectangle((l.originX[a] + k.x - 2) * s, (l.originY[a] + k.y - 2) * s, (k.w + 4) * s, (k.d + 4) * s);
            p.drawRectangle((l.originX[b] + k.x - 2) * s, (l.originY[b] + k.y - 2) * s, (k.w + 4) * s, (k.d + 4) * s);
        }
        p.setColor(1f, 1f, 1f, 1f);
        int sx = (int) ((l.originX[0] + d.startX) * s), sy = (int) ((l.originY[0] + d.startY) * s);
        p.drawLine(sx - 3 * s, sy, sx + 3 * s, sy);
        p.drawLine(sx, sy - 3 * s, sx, sy + 3 * s);
        p.setColor(0.5f, 0.5f, 0.55f, 1f);
        for (int k = 0; k < l.floors; k++) p.drawRectangle(l.originX[k] * s, l.originY[k] * s, l.width[k] * s, l.depth[k] * s);
        File file = DevServer.shotFile(name);
        PixmapIO.writePNG(Gdx.files.absolute(file.getAbsolutePath()), p);
        p.dispose();
        return "{\"file\":" + DevServer.quote(file.getAbsolutePath()) + ",\"scale\":" + s + ",\"dungeon\":" + info(Main.instance) + "}";
    }

    private static Color tint(String theme) {
        String t = theme == null ? "" : theme.toUpperCase(Locale.ROOT);
        if (t.equals("CAVE")) return new Color(0.45f, 0.9f, 0.4f, 1f);
        if (t.equals("SEWER")) return new Color(0.35f, 0.85f, 0.8f, 1f);
        if (t.equals("UNDEAD")) return new Color(0.8f, 0.5f, 0.95f, 1f);
        return new Color(0.95f, 0.75f, 0.5f, 1f);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Solid things taken out of the way by routes that had no other way (barrels, crates; the player could smash them). */
    static int clearedForRoutes;

    /**
     * A path for the player across their floor to a local place: a route for /walk ("x,y;x,y;..."), through
     * squares a body can walk (open, room to stand, not a pit, no step over 0.35, no solid thing but a monster or a
     * door), corner to corner. Null when there is none.
     */
    static String route(Level level, Player player, float toX, float toY, java.util.Set<Integer> avoid) {
        String around = route(level, player, toX, toY, true, avoid);
        if (around != null) return around;
        // No way round the solid things: go through them, taking out the ones on the way.
        String through = route(level, player, toX, toY, false, avoid);
        if (through == null) return null;
        Layout l = Layout.now;
        int k = l.floorAt(player.x, player.y);
        for (int[] sq : lastPath) clearedForRoutes += removeSolid(level, l.originX[k] + sq[0], l.originY[k] + sq[1]);
        Main.log("a route went through solid things; " + clearedForRoutes + " taken out of the way so far");
        return through;
    }

    /** Takes the solid things on a square (but doors, lights, monsters) out of the level's moving things. */
    private static int removeSolid(Level level, int x, int y) {
        int n = 0;
        for (int i = level.entities.size - 1; i >= 0; i--) {
            Entity e = level.entities.get(i);
            if (e == null || !e.isSolid || e instanceof Door || e instanceof Light || e instanceof Monster || e instanceof Player) continue;
            if ((int) Math.floor(e.x) == x && (int) Math.floor(e.y) == y) {
                level.entities.removeIndex(i);
                n++;
            }
        }
        return n;
    }

    private static List<int[]> lastPath = new ArrayList<int[]>();
    /** From the last path found: which squares of floor lastReachFloor were reached (not -1). */
    private static int[] lastReach;
    private static int lastReachFloor = -1;

    /** Which squares of the player's floor can be walked to from where the player is (local squares, row by row). */
    static int[] reach(Level level, Player player) {
        route(level, player, -1f, -1f, true, new java.util.HashSet<Integer>());
        return lastReach;
    }

    private static String route(Level level, Player player, float toX, float toY, boolean thingsBlock, java.util.Set<Integer> avoid) {
        Layout l = Layout.now;
        int k = l.floorAt(player.x, player.y);
        int x0 = l.originX[k], y0 = l.originY[k], w = l.width[k], h = l.depth[k];
        boolean[] blocked = new boolean[w * h];
        for (int a : avoid) {
            int ax = a % 10000, ay = a / 10000;
            if (ax >= 0 && ay >= 0 && ax < w && ay < h) blocked[ax + ay * w] = true;
        }
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (!thingsBlock || !e.isSolid || e instanceof Monster || e instanceof Door || e instanceof Player || e instanceof Light) continue;
                int ex = (int) Math.floor(e.x) - x0, ey = (int) Math.floor(e.y) - y0;
                if (ex >= 0 && ey >= 0 && ex < w && ey < h) blocked[ex + ey * w] = true;
            }
        }
        int sx = (int) Math.floor(player.x) - x0, sy = (int) Math.floor(player.y) - y0, tx = (int) Math.floor(toX), ty = (int) Math.floor(toY);
        java.util.Map<Integer, List<Entity>> walls = thingsBlock && Overworld.named(level) ? walls(level) : new java.util.HashMap<Integer, List<Entity>>();
        boolean anywhere = tx < 0 || ty < 0 || tx >= w || ty >= h;   // no place: find all the floor that can be reached
        if (anywhere) {
            tx = 0;
            ty = 0;
        }
        blocked[sx + sy * w] = false;
        int[] from = new int[w * h];
        java.util.Arrays.fill(from, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
        from[sx + sy * w] = sx + sy * w;
        queue.add(sx + sy * w);
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        while (!queue.isEmpty()) {
            int at = queue.poll();
            if (at == tx + ty * w) break;
            int ax = at % w, ay = at / w;
            for (int[] st : steps) {
                int bx = ax + st[0], by = ay + st[1];
                if (bx < 0 || by < 0 || bx >= w || by >= h || from[bx + by * w] >= 0 || blocked[bx + by * w]) continue;
                if (!step(level, x0 + ax, y0 + ay, x0 + bx, y0 + by)) continue;
                if (st[0] != 0 && st[1] != 0 && (blocked[bx + ay * w] || blocked[ax + by * w] || !step(level, x0 + ax, y0 + ay, x0 + bx, y0 + ay)
                        || !step(level, x0 + ax, y0 + ay, x0 + ax, y0 + by))) continue;
                if (stopped(walls, x0 + ax + 0.5f, y0 + ay + 0.5f, x0 + bx + 0.5f, y0 + by + 0.5f)) continue;
                from[bx + by * w] = at;
                queue.add(bx + by * w);
            }
        }
        lastReach = from;
        lastReachFloor = k;
        if (anywhere || from[tx + ty * w] < 0) return null;
        List<int[]> path = new ArrayList<int[]>();
        for (int at = tx + ty * w; ; at = from[at]) {
            path.add(0, new int[] {at % w, at / w});
            if (at == from[at]) break;
        }
        lastPath = path;
        StringBuilder out = new StringBuilder();
        for (int i = 1; i < path.size(); i++) {
            int[] a = path.get(i - 1), b = path.get(i);
            boolean last = i == path.size() - 1;
            if (!last) {
                int[] c = path.get(i + 1);
                if (b[0] - a[0] == c[0] - b[0] && b[1] - a[1] == c[1] - b[1]) continue;   // straight on
            }
            if (out.length() > 0) out.append(';');
            out.append(String.format(Locale.ROOT, "%.2f,%.2f", b[0] + 0.5f, b[1] + 0.5f));
        }
        return out.length() == 0 ? String.format(Locale.ROOT, "%.2f,%.2f", tx + 0.5f, ty + 0.5f) : out.toString();
    }

    /** The solid things outdoors by the squares they reach into (x + y * 10000), as the town's walls and tables stop a body on more than the one they are put on. */
    private static java.util.Map<Integer, List<Entity>> walls(Level level) {
        java.util.Map<Integer, List<Entity>> out = new java.util.HashMap<Integer, List<Entity>>();
        for (int i = 0; i < level.static_entities.size; i++) {
            Entity e = level.static_entities.get(i);
            if (e == null || !e.isSolid) continue;
            for (int y = (int) (e.y - e.collision.y - 0.22f); y <= (int) (e.y + e.collision.y + 0.22f); y++) {
                for (int x = (int) (e.x - e.collision.x - 0.22f); x <= (int) (e.x + e.collision.x + 0.22f); x++) {
                    List<Entity> there = out.get(x + y * 10000);
                    if (there == null) out.put(x + y * 10000, there = new ArrayList<Entity>());
                    there.add(e);
                }
            }
        }
        return out;
    }

    /** Whether one of those stands in the way of a body going straight from the middle of one square to the next's. */
    private static boolean stopped(java.util.Map<Integer, List<Entity>> walls, float ax, float ay, float bx, float by) {
        return stopped(walls.get((int) ax + (int) ay * 10000), ax, ay, bx, by) || stopped(walls.get((int) bx + (int) by * 10000), ax, ay, bx, by);
    }

    private static boolean stopped(List<Entity> walls, float ax, float ay, float bx, float by) {
        if (walls == null) return false;
        for (int i = 0; i < walls.size(); i++) {
            Entity e = walls.get(i);
            float wide = e.collision.x + 0.22f, deep = e.collision.y + 0.22f;
            for (int s = 1; s <= 8; s++) {
                if (Math.abs(ax + (bx - ax) * s / 8f - e.x) < wide && Math.abs(ay + (by - ay) * s / 8f - e.y) < deep) return true;
            }
        }
        return false;
    }

    /** Whether a body can go from square a to square b: up no more than a step where they meet, down any way. */
    private static boolean step(Level level, int ax, int ay, int bx, int by) {
        Tile a = level.getTileOrNull(ax, ay), b = level.getTileOrNull(bx, by);
        if (!Dungeon.open(b) || !b.hasRoomFor(0.7f)) return false;
        TileData data = TileManager.instance.getDataForTile(b);
        if (data != null && data.darkenFloor) return false;
        if (a == null) return true;
        float mx = (ax + bx) / 2f + 0.5f, my = (ay + by) / 2f + 0.5f;   // where they meet
        return ground(b, bx, by, mx, my) - ground(a, ax, ay, mx, my) <= 0.45f;
    }

    /** The floor's height in square (tx, ty) nearest (x, y), water counted at its floor's height (it is waded). */
    private static float ground(Tile t, int tx, int ty, float x, float y) {
        float h = t.getFloorHeight(clamp(x, tx + 0.02f, tx + 0.98f), clamp(y, ty + 0.02f, ty + 0.98f));
        TileData data = TileManager.instance.getDataForTile(t);
        return data != null && data.isWater ? h + 0.4f : h;
    }

    /**
     * Walks the player to a local place on their floor by a path round walls (route above), a frame at a time. When
     * the player makes no headway for a second, the square ahead is counted as blocked and the path is found again.
     * Done when there, when no path is left, or after `seconds` (kept under the dev server's two minutes).
     */
    static final class Goto {
        final float toX, toY, speed, seconds;
        float[][] legs;
        int leg, replans, stuckFrames;
        /** How long, in seconds: 60 frames are a sixth of one when the game runs at 400 a second. */
        float stuckFor;
        float time, lastX, lastY;
        String result;
        final java.util.Set<Integer> avoid = new java.util.HashSet<Integer>();

        Goto(float toX, float toY, float speed, float seconds) {
            this.toX = toX;
            this.toY = toY;
            this.speed = speed;
            this.seconds = Math.min(seconds, 100f);
        }

        /** The way as OverworldReach has it, by half squares round what is solid: to prove it by walking it (outdoors). */
        boolean fine;

        private boolean plan(Level level, Player player) {
            if (fine) {
                OverworldReach reach = new OverworldReach(level, player.x, player.y, false, false, 0.01f);
                legs = reach.way(toX, toY);
                float[] by = legs == null ? reach.nearest(toX, toY, 2f) : null;   // (a tree stands on the very spot)
                if (by != null) legs = reach.way(by[0], by[1]);
                leg = 0;
                return legs != null;
            }
            String route = route(level, player, toX, toY, avoid);
            if (route == null) return false;
            String[] parts = route.split(";");
            legs = new float[parts.length][];
            for (int i = 0; i < parts.length; i++) {
                String[] xy = parts[i].split(",");
                legs[i] = new float[] {Float.parseFloat(xy[0]), Float.parseFloat(xy[1])};
            }
            leg = 0;
            return true;
        }

        /** One frame; true when done (result then says how it went). */
        boolean step(Level level, Player player, Main main) {
            Layout l = Layout.now;
            int k = l.floorAt(player.x, player.y);
            float lx = player.x - l.originX[k], ly = player.y - l.originY[k];
            if (legs == null) {
                lastX = lx;
                lastY = ly;
                if (!plan(level, player)) return finish(main, player, "no way there on this floor");
            }
            time += Gdx.graphics.getRawDeltaTime();
            while (leg < legs.length) {
                float dx = legs[leg][0] - lx, dy = legs[leg][1] - ly;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < (fine ? 0.05f : 0.15f)) {   // (by half squares there is less than 0.15 to spare round a corner)
                    leg++;
                    continue;
                }
                // Back onto the line first: beside a trunk there can be a hundredth of a square to spare, which a hand on
                // the keys gets round without a thought.
                if (fine && Math.min(Math.abs(dx), Math.abs(dy)) > 0.005f) {
                    if (Math.abs(dx) < Math.abs(dy)) dy = 0f;
                    else dx = 0f;
                    d = Math.abs(dx + dy);
                }
                float s = Math.min(speed, d);
                main.walkXa = dx / d * s;
                main.walkYa = dy / d * s;
                main.walking = true;
                main.heldRot = Main.rotFor((float) Math.toDegrees(Math.atan2(dy, dx)));
                break;
            }
            if (leg >= legs.length) return finish(main, player, null);
            if (Math.abs(lx - lastX) + Math.abs(ly - lastY) < 0.004f) {
                stuckFrames++;
                stuckFor += Gdx.graphics.getRawDeltaTime();
            } else {
                stuckFrames = 0;
                stuckFor = 0f;
            }
            lastX = lx;
            lastY = ly;
            if (stuckFrames > 60 && stuckFor > 1.1f) {   // (one of the town's folk lets a player by after 0.9 s of it)
                // The square the player is pushing into can't be entered: go round it.
                int ax = (int) Math.floor(lx + Math.signum(main.walkXa) * 0.45f), ay = (int) Math.floor(ly + Math.signum(main.walkYa) * 0.45f);
                avoid.add(ax + ay * 10000);
                replans++;
                stuckFrames = 0;
                stuckFor = 0f;
                if (replans > 12 || !plan(level, player)) return finish(main, player, "stuck at the square (" + ax + ", " + ay + ")");
            }
            if (time > seconds) return finish(main, player, "out of time");
            return false;
        }

        private boolean finish(Main main, Player player, String trouble) {
            main.walking = false;
            player.xa = 0f;
            player.ya = 0f;
            result = String.format(Locale.ROOT, "{\"arrived\":%b,%s\"replans\":%d,\"seconds\":%.2f,\"player\":%s}", trouble == null,
                    trouble == null ? "" : "\"error\":" + DevServer.quote(trouble) + ",", replans, time, DevServer.quote(Main.where(player)));
            return true;
        }
    }

    /**
     * Where a set of textures (a mod's, by its name in walltextures.dat) is used: for every floor, how many squares have
     * it on any face, and the pieces of 17 squares they are in, by their corner (local), most used first.
     */
    static String atlasUse(Level level, String atlas) {
        Layout l = Layout.now;
        StringBuilder out = new StringBuilder("{\"atlas\":").append(DevServer.quote(atlas)).append(",\"floors\":[");
        for (int k = 0; l != null && k < l.floors; k++) {
            java.util.Map<String, Integer> pieces = new java.util.TreeMap<String, Integer>();
            int squares = 0;
            for (int y = 0; y < l.depth[k]; y++) {
                for (int x = 0; x < l.width[k]; x++) {
                    Tile t = level.getTileOrNull(l.originX[k] + x, l.originY[k] + y);
                    if (t == null) continue;
                    String[] faces = {t.wallTexAtlas, t.wallBottomTexAtlas, t.floorTexAtlas, t.ceilTexAtlas, t.northTexAtlas, t.southTexAtlas,
                            t.eastTexAtlas, t.westTexAtlas, t.bottomNorthTexAtlas, t.bottomSouthTexAtlas, t.bottomEastTexAtlas, t.bottomWestTexAtlas};
                    boolean uses = false;
                    for (String f : faces) uses |= atlas.equals(f);
                    if (!uses) continue;
                    squares++;
                    String piece = (x / 17 * 17) + "," + (y / 17 * 17);
                    pieces.put(piece, pieces.containsKey(piece) ? pieces.get(piece) + 1 : 1);
                }
            }
            out.append(k > 0 ? "," : "").append("{\"floor\":\"").append(Layout.name(k)).append("\",\"squares\":").append(squares).append(",\"pieces\":{");
            int n = 0;
            for (java.util.Map.Entry<String, Integer> e : pieces.entrySet()) out.append(n++ > 0 ? "," : "").append(DevServer.quote(e.getKey())).append(':').append(e.getValue());
            out.append("}}");
        }
        return out.append("]}").toString();
    }

    /** The squares of a floor round a local place, one line each row: floor height (# for a wall, ~ water, solid things *). */
    static String squares(Level level, int floor, int cx, int cy, int r, boolean all) {
        return squares(level, floor, cx, cy, r, all, false);
    }

    /** With roofs, each square's roof height in place of its floor's. */
    static String squares(Level level, int floor, int cx, int cy, int r, boolean all, boolean roofs) {
        Layout l = Layout.now;
        StringBuilder out = new StringBuilder("{\"rows\":[");
        for (int y = cy - r; y <= cy + r; y++) {
            if (y > cy - r) out.append(',');
            StringBuilder row = new StringBuilder(String.format(Locale.ROOT, "%3d:", y));
            for (int x = cx - r; x <= cx + r; x++) {
                Tile t = level.getTileOrNull(l.originX[floor] + x, l.originY[floor] + y);
                if (t == null || !Dungeon.open(t)) {
                    row.append("      #");
                    continue;
                }
                TileData data = TileManager.instance.getDataForTile(t);
                boolean thing = false;
                for (Array<Entity> list : Dungeon.lists(level)) {
                    for (Entity e : list) {
                        if (e.isSolid && !(e instanceof Light) && (int) Math.floor(e.x) == l.originX[floor] + x && (int) Math.floor(e.y) == l.originY[floor] + y) thing = true;
                    }
                }
                row.append(String.format(Locale.ROOT, "%7.2f", roofs ? t.ceilHeight + t.ceilSlopeNE : t.floorHeight + t.slopeNE)).setCharAt(row.length() - 7,
                        thing ? '*' : data != null && data.isWater ? '~' : t.isFlat() ? ' ' : '/');
            }
            out.append(DevServer.quote(row.toString()));
        }
        // The solid things there: what each is, where (local), how big, and its top over the floor.
        out.append("],\"solid\":[");
        boolean first = true;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e == null || !all && (!e.isSolid || e instanceof Light)) continue;
                float lx = e.x - l.originX[floor], ly = e.y - l.originY[floor];
                if (Math.abs(lx - cx - 0.5f) > r + 0.5f || Math.abs(ly - cy - 0.5f) > r + 0.5f) continue;
                Tile t = level.getTileOrNull((int) Math.floor(e.x), (int) Math.floor(e.y));
                float top = e.z - 0.5f + e.collision.z - (t == null ? 0f : t.getFloorHeight(e.x, e.y));
                out.append(first ? "" : ",").append(DevServer.quote(String.format(Locale.ROOT, "%s %s at %.2f,%.2f size %.2f %.2f %.2f, top %.2f over the floor",
                        e.getClass().getSimpleName(), e.id == null ? "" : e.id, lx, ly, e.collision.x, e.collision.y, e.collision.z, top)));
                first = false;
            }
        }
        return out.append("]}").toString();
    }

    /** Whether a test has the monsters out of the level now. */
    static boolean holding() {
        return !heldMonsters.isEmpty();
    }

    /** Takes the monsters out of the level (on false), so pictures and walks aren't disturbed, or puts them back. */
    static String monsters(Level level, boolean on) {
        if (!on) {
            for (Array<Entity> list : Dungeon.lists(level)) {
                for (int i = list.size - 1; i >= 0; i--) {
                    if (list.get(i) instanceof Monster) heldMonsters.add(list.removeIndex(i));
                }
            }
        } else {
            for (Entity m : heldMonsters) level.entities.add(m);
            heldMonsters.clear();
        }
        int inLevel = 0;
        for (Array<Entity> list : Dungeon.lists(level)) for (Entity e : list) if (e instanceof Monster) inLevel++;
        return "{\"monstersInLevel\":" + inLevel + ",\"monstersHeld\":" + heldMonsters.size() + "}";
    }

    /** Opens every door in the level (for a walk across floors). */
    static String openDoors(Level level) {
        int n = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e instanceof Door) {
                    ((Door) e).doOpen(false);
                    n++;
                }
            }
        }
        return "{\"doorsOpened\":" + n + "}";
    }

    /**
     * Every door: its floor, local place, whether it is shut, the way through it (x or y), and whether rock stands on both
     * sides of it and open floor before and behind. shut: shuts them all first.
     */
    static String doors(Layout layout, Level level, boolean shut) {
        StringBuilder out = new StringBuilder("{\"doors\":[");
        int n = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (int i = 0; i < list.size; i++) {
                if (!(list.get(i) instanceof Door)) continue;
                Door d = (Door) list.get(i);
                if (shut && (d.doorState == Door.DoorState.OPEN || d.doorState == Door.DoorState.OPENING)) d.doClose(false);
                float x = d.startLoc == null ? d.x : d.startLoc.x, y = d.startLoc == null ? d.y : d.startLoc.y;
                int k = layout.floorAt(x, y), tx = (int) Math.floor(x), ty = (int) Math.floor(y);
                if (k < 0) continue;
                boolean alongX = d.doorDirection == Door.DoorDirection.NORTH || d.doorDirection == Door.DoorDirection.SOUTH;
                int ax = alongX ? 1 : 0, ay = alongX ? 0 : 1;
                boolean set = FloorsMap.open(level.getTileOrNull(tx + ax, ty + ay)) && FloorsMap.open(level.getTileOrNull(tx - ax, ty - ay))
                        && !FloorsMap.open(level.getTileOrNull(tx + ay, ty + ax)) && !FloorsMap.open(level.getTileOrNull(tx - ay, ty - ax));
                out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"floor\":%d,\"x\":%.1f,\"y\":%.1f,\"state\":\"%s\",\"through\":\"%s\",\"set\":%b,\"solid\":%b,\"mesh\":%s}",
                        k, x - layout.originX[k], y - layout.originY[k], d.doorState, alongX ? "x" : "y", set, d.isSolid, DevServer.quote(d.doorMesh)));
            }
        }
        return out.append("]}").toString();
    }

    /** The light where the player is, as the game works it out for the things there (the item held, sprites). */
    static String light(Level level, Player player) {
        Color c = level.getLightColorAt(player.x, player.y, player.z, null, new Color());
        return String.format(Locale.ROOT, "{\"light\":[%.4f,%.4f,%.4f],\"player\":%s}", c.r, c.g, c.b, DevServer.quote(Main.where(player)));
    }
}
