package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.dungeoneer.tiles.TileData;
import com.interrupt.managers.TileManager;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The dev server's help with the pit (Pit): what it is, a map of every floor, and the checks made on its tiles. */
final class PitTests {
    /**
     * The highest the player steps up between squares (the game's Player.stepHeight is 0.35; in water the step is
     * reckoned from the water's top, which is 0.4 above the floor a body wades on), and the least room a body needs
     * to stand.
     */
    static final float STEP = 0.34f, ROOM = 0.7f;

    /** How much higher than a step the game's jump lifts a body (Player.jumpHeight 0.05 against gravity 0.0035 a tick: 0.357), less a little. */
    static final float JUMP = 0.33f;

    /** A body's height (Player's collision height), which with the jump is the room a jump needs above the ground. */
    static final float BODY = 0.65f;

    private PitTests() {
    }

    static Pit pit() {
        Pit p = Pit.last;
        if (p != null && Layout.now == p.layout) return p;
        // A pit loaded from a save: described again from its seed (the same steps make the same pit), and kept only
        // if that description fits the level that was loaded.
        Layout now = Layout.now;
        if (now == null || !"pit".equals(now.kind) || Main.instance == null || Main.instance.tower == null) return null;
        if (redescribed == now) return null;   // tried already, and it did not fit
        redescribed = now;
        try {
            long began = System.nanoTime();
            Pit again = Pit.describe(now.settings);
            boolean fits = again.level.width == Main.instance.tower.width && again.level.height == Main.instance.tower.height
                    && java.util.Arrays.equals(again.layout.originX, now.originX) && java.util.Arrays.equals(again.layout.originY, now.originY)
                    && java.util.Arrays.equals(again.layout.split, now.split);
            Main.log("the loaded pit described again from seed " + now.seed + " in " + (System.nanoTime() - began) / 1000000L + " ms: "
                    + (fits ? "it fits the loaded level" : "it does NOT fit the loaded level"));
            if (!fits) return null;
            Main.log("the loaded level against the pit described again: " + tileDifferences(again.level, Main.instance.tower, now));
            again.level = Main.instance.tower;
            again.layout = now;
            Pit.last = again;
            return again;
        } catch (Exception failed) {
            Main.log("the loaded pit could not be described again: " + failed);
            return null;
        }
    }

    private static Layout redescribed;

    /** The top two floors' things as built, sorted, to a file in the pictures' folder. */
    static String listThings(String name) throws Exception {
        Pit p = pit();
        if (p == null) return "{\"error\":\"the level is not the pit\"}";
        java.util.List<String> lines = new java.util.ArrayList<String>(p.thingsListed);
        java.util.Collections.sort(lines);
        java.io.File file = new java.io.File(DevServer.shotFile(name).getParentFile(), name + ".txt");
        java.nio.file.Files.write(file.toPath(), lines, java.nio.charset.StandardCharsets.UTF_8);
        return "{\"file\":" + DevServer.quote(file.getAbsolutePath()) + ",\"things\":" + lines.size() + "}";
    }

    /** How the tiles of two levels of the same pit differ, field by field, over every floor's part, with a few examples. */
    static String tileDifferences(Level a, Level b, Layout l) {
        java.util.Map<String, Integer> count = new java.util.TreeMap<String, Integer>();
        java.util.Map<String, String> example = new java.util.HashMap<String, String>();
        for (int k = 0; k < l.floors; k++) {
            for (int y = 0; y < Pit.PART; y++) {
                for (int x = 0; x < Pit.PART; x++) {
                    Tile s = a.getTileOrNull(l.originX[k] + x, l.originY[k] + y), t = b.getTileOrNull(l.originX[k] + x, l.originY[k] + y);
                    java.util.List<String> fields = new java.util.ArrayList<String>();
                    if ((s == null) != (t == null)) fields.add("missing");
                    else if (s != null && (s.renderSolid || t.renderSolid)) {
                        // The game's save keeps only these of a tile drawn solid.
                        if (s.renderSolid != t.renderSolid) fields.add("renderSolid");
                        if (s.blockMotion != t.blockMotion) fields.add("blockMotion");
                        if (s.wallTex != t.wallTex) fields.add("wallTex");
                        if (!java.util.Objects.equals(s.wallTexAtlas, t.wallTexAtlas)) fields.add("wallTexAtlas");
                    } else if (s != null) {
                        if (s.blockMotion != t.blockMotion) fields.add("blockMotion");
                        if (s.floorHeight != t.floorHeight) fields.add("floorHeight");
                        if (s.ceilHeight != t.ceilHeight) fields.add("ceilHeight");
                        if (s.slopeNE != t.slopeNE || s.slopeNW != t.slopeNW || s.slopeSE != t.slopeSE || s.slopeSW != t.slopeSW) fields.add("slopes");
                        if (s.ceilSlopeNE != t.ceilSlopeNE || s.ceilSlopeNW != t.ceilSlopeNW || s.ceilSlopeSE != t.ceilSlopeSE || s.ceilSlopeSW != t.ceilSlopeSW) fields.add("ceilSlopes");
                        if (s.floorTex != t.floorTex) fields.add("floorTex");
                        if (s.wallTex != t.wallTex) fields.add("wallTex");
                        if (s.ceilTex != t.ceilTex) fields.add("ceilTex");
                        if (!java.util.Objects.equals(s.wallBottomTex, t.wallBottomTex)) fields.add("wallBottomTex");
                        if (!java.util.Objects.equals(s.floorTexAtlas, t.floorTexAtlas)) fields.add("floorTexAtlas");
                        if (!java.util.Objects.equals(s.wallTexAtlas, t.wallTexAtlas)) fields.add("wallTexAtlas");
                        if (!java.util.Objects.equals(s.ceilTexAtlas, t.ceilTexAtlas)) fields.add("ceilTexAtlas");
                        if (s.tileSpaceType != t.tileSpaceType) fields.add("tileSpaceType");
                        if (kindOfTile(s) != kindOfTile(t)) fields.add("kind");
                    }
                    for (String f : fields) {
                        count.put(f, count.containsKey(f) ? count.get(f) + 1 : 1);
                        if (!example.containsKey(f)) {
                            example.put(f, Layout.name(k) + " " + x + "," + y + (s == null || t == null ? "" : " built " + describeTile(s) + " loaded " + describeTile(t)));
                        }
                    }
                }
            }
        }
        if (count.isEmpty()) return "the same";
        StringBuilder out = new StringBuilder();
        for (String f : count.keySet()) out.append(f).append(' ').append(count.get(f)).append(" (").append(example.get(f)).append("); ");
        return out.toString();
    }

    private static String describeTile(Tile t) {
        return String.format(Locale.ROOT, "[solid %b, floor %.3f, ceil %.3f, tex %d/%d/%d bottom %s, atlas %s/%s/%s, space %s]", t.blockMotion,
                t.floorHeight, t.ceilHeight, t.floorTex, t.wallTex, t.ceilTex, t.wallBottomTex, t.floorTexAtlas, t.wallTexAtlas, t.ceilTexAtlas,
                t.tileSpaceType);
    }

    // ------------------------------------------------------------------------------------------------ what it is

    /** The pit: seed, floors, size, times, the start, and for every floor its rooms, ways, path and places to look from. */
    static String info(Main main) {
        Pit p = pit();
        if (p == null) return "{\"error\":\"the level is not the pit\"}";
        Layout l = p.layout;
        Runtime rt = Runtime.getRuntime();
        int chunks = GameManager.renderer.chunks == null ? -1 : GameManager.renderer.chunks.size;
        int things = 0;
        for (Array<Entity> list : Dungeon.lists(p.level)) things += list.size;
        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "{\"seed\":%d,\"floors\":%d,\"size\":[%d,%d],\"pieces\":%d,\"things\":%d,\"shapeMs\":%d,\"ringMs\":%d,"
                        + "\"finishMs\":%d,\"joinMs\":%d,\"initMs\":%d,\"memoryUsedMb\":%.1f,\"copiedLights\":%d,\"removedOutOfBand\":%d,"
                        + "\"start\":[%.2f,%.2f],\"startBearing\":%.1f,\"startTunnel\":%b,\"drop\":%.2f,\"viewDistance\":%.1f,\"fog\":[%.1f,%.1f],"
                        + "\"span\":%.4f,\"rampIn\":%.2f,\"rampOut\":%.2f,\"orb\":[%d,%d],\"exit\":[%d,%d],\"exitStand\":[%d,%d],\"exitBearing\":%.0f,\"notes\":[",
                p.seed, p.floors, p.level.width, p.level.height, chunks, things, p.shapeMillis, p.ringMillis, p.finishMillis, p.joinMillis,
                main.initMillis, (rt.totalMemory() - rt.freeMemory()) / 1048576.0, p.copiedLights, p.removedOutOfBand, p.startX, p.startY,
                p.startBearing, p.startFloorTunnel > 0, Pit.DROP, p.level.viewDistance, p.level.fogStart, p.level.fogEnd, Pit.SPAN, Pit.RAMP_IN,
                Pit.RAMP_OUT, p.bossX, p.bossY, p.exitX, p.exitY, p.exitStandX, p.exitStandY, p.exitBearing));
        for (int i = 0; i < p.notes.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(p.notes.get(i)));
        out.append("],\"floorList\":[");
        for (int k = 0; k < p.floors; k++) {
            Pit.Floor f = p.floor[k];
            if (k > 0) out.append(',');
            out.append(String.format(Locale.ROOT, "{\"floor\":\"%s\",\"name\":%s,\"theme\":\"%s\",\"walk\":%.3f,\"bandLow\":%.3f,\"bandHigh\":%.3f,"
                            + "\"cross\":%.3f,\"origin\":[%d,%d],\"shaft\":%.2f,\"handmade\":%d,\"madeUp\":%d,\"pillars\":%d,\"boulders\":%d,\"lips\":%d,\"rimLips\":%d,\"bitesClosed\":%d,\"edgesTwoDown\":%d,\"monstersByEnds\":%d,\"halls\":%d,\"roomThings\":%d,\"windows\":%d,\"pathTorches\":%d,\"raisedOutOfOneWay\":%d,"
                            + "\"pocketsFilled\":%d,\"stair\":%b,\"rimBroken\":%b,\"posts\":%d,\"trail\":%d,\"restFire\":%b,\"exitKinds\":\"%s\",\"clampedTiles\":%d,\"pitsFilled\":%d,\"monsters\":%d,\"items\":%d,\"lights\":%d,\"view\":[%.2f,%.2f,%.1f],",
                    Layout.name(k), DevServer.quote(f.name), f.theme, Pit.walk(k), Math.max(-999f, l.bandLow(k)), Math.min(999f, l.bandHigh(k)),
                    k < p.floors - 1 ? p.cross[k] : -999f, l.originX[k], l.originY[k], f.r0, f.handmade, f.madeUp, f.pillars, f.boulders, f.lips, f.rimLips, f.bitesClosed, f.edgesTwoDown, f.monstersByEnds, f.halls, f.roomThings, f.windows, f.pathTorches, f.unstuck, f.pocketsFilled, f.stair, f.rimBroken, f.posts, f.trailSquares, f.restFire, f.exitKind.toString().replaceAll("[\\[\\] ]", ""),
                    f.clampedTiles, f.pitsFilled, f.monsters, f.items, f.lights, f.viewX, f.viewY, f.viewBearing));
            out.append("\"bigRooms\":[");
            boolean any = false;
            for (int s = 0; s < 12; s++) {
                if (!f.big(s)) continue;
                String figures = PitCaverns.FIGURES.get(f.bigAt[s]);
                out.append(any ? "," : "").append(String.format(Locale.ROOT, "{\"slot\":%d,\"name\":%s,\"ours\":%b,\"low\":%.2f,\"high\":%.2f,\"figures\":%s}",
                        s, DevServer.quote(f.bigAt[s]), PitCaverns.is(f.bigAt[s]), Math.max(-999f, f.bigLowAt[s]), Math.min(999f, f.bigHighAt[s]),
                        DevServer.quote(figures == null ? "" : figures)));
                any = true;
            }
            out.append("],\"givesUp\":[");
            any = false;
            for (int s = 0; s < 12; s++) {
                if (f.hostFor[s] < 0) continue;
                out.append(any ? "," : "").append(String.format(Locale.ROOT, "{\"slot\":%d,\"to\":\"%s\"}", s, Layout.name(f.hostFor[s])));
                any = true;
            }
            out.append(String.format(Locale.ROOT, "],\"caverns\":%d,\"chasmSquares\":%d,\"givenUpRock\":%d,\"ceilingsLowered\":%d,\"thingsGivenUp\":%d,",
                    f.caverns, f.chasmSquares, f.givenUp, f.ceilingsLowered, f.thingsGivenUp));
            out.append("\"windowAt\":[");
            for (int w = 0; w < f.windowAt.size(); w++) {
                int[] q = f.windowAt.get(w);
                out.append(w == 0 ? "" : ",").append('[').append(q[0]).append(',').append(q[1]).append(',').append(q[2]).append(',').append(q[3]).append(']');
            }
            out.append("],");
            out.append("\"slots\":[");
            for (int s = 0; s < 12; s++) {
                if (s > 0) out.append(',');
                out.append(String.format(Locale.ROOT, "{\"piece\":%s,\"kind\":%s,\"inward\":%b,\"centre\":[%.1f,%.1f]}",
                        DevServer.quote(String.valueOf(f.slotPiece[s])), DevServer.quote(String.valueOf(f.slotKind[s])), f.inward[s],
                        Pit.SLOT_X[s] * 17 + 8.5f, Pit.SLOT_Y[s] * 17 + 8.5f));
            }
            out.append("],\"exits\":[");
            for (int i = 0; i < f.exits.size(); i++) {
                int[] e = f.exits.get(i);
                out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "[%d,%d,%d,%d]", e[0], e[1], e[2], e[3]));
            }
            out.append("],\"pools\":[");
            for (int i = 0; i < f.pools.size(); i++) {
                float[] q = f.pools.get(i);
                out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "[%.2f,%.2f,%.2f]", q[0], q[1], q[2]));
            }
            out.append("]");
            if (k + 1 < p.floors) {
                float a = f.pathStart;
                float rm = Pit.RAMP_IN + Pit.RAMP_W * 0.6f;
                // Where along the path its height is the crossing height (Pit.pathHeight turned round).
                float length = Pit.SPAN * Pit.RAMP_IN - 2f * Pit.RAMP_FLAT;
                float uc = ((Pit.walk(k) - p.cross[k]) / Pit.DROP * length + Pit.RAMP_FLAT) / Pit.RAMP_IN;
                out.append(String.format(Locale.ROOT, ",\"path\":{\"start\":%.4f,\"top\":[%.2f,%.2f],\"bottom\":[%.2f,%.2f],\"route\":\"%s\","
                                + "\"topBearing\":%.1f,\"marks\":\"%.3f,%.3f\",\"crossAt\":[%.2f,%.2f,%.1f]}",
                        a, Pit.MID + Math.cos(a) * rm, Pit.MID + Math.sin(a) * rm, Pit.MID + Math.cos(a + Pit.SPAN) * rm,
                        Pit.MID + Math.sin(a + Pit.SPAN) * rm, route(a, rm, -0.1f, Pit.SPAN + 0.22f),
                        Math.toDegrees(a + Math.PI / 2), p.split[k], p.cross[k],
                        Pit.MID + Math.cos(a + uc) * rm, Pit.MID + Math.sin(a + uc) * rm, Math.toDegrees(a + uc + Math.PI / 2)));
            }
            out.append('}');
        }
        // Fingerprints of each floor's squares and of its things as built, to see whether a seed makes the same pit again.
        out.append("],\"fingerprints\":[");
        for (int k = 0; k < p.floors; k++) {
            long tiles = 17, ring = 17, things2 = 17;
            for (int y = 0; y < Pit.PART; y++) {
                for (int x = 0; x < Pit.PART; x++) {
                    Tile t = p.level.getTileOrNull(l.originX[k] + x, l.originY[k] + y);
                    // A tile drawn solid keeps only its wall texture in the game's save (TileSerializer), so only that counts.
                    long h = t == null ? 1 : t.renderSolid ? (t.blockMotion ? 4 : 5) + 37L * t.wallTex + 67L * String.valueOf(t.wallTexAtlas).hashCode()
                            : (t.blockMotion ? 2 : 3) + 7L * Float.floatToIntBits(t.floorHeight)
                            + 11L * Float.floatToIntBits(t.slopeNE) + 17L * Float.floatToIntBits(t.slopeNW) + 19L * Float.floatToIntBits(t.slopeSE)
                            + 23L * Float.floatToIntBits(t.slopeSW) + 13L * Float.floatToIntBits(t.ceilHeight)
                            + 29L * Float.floatToIntBits(t.ceilSlopeNE) + 41L * Float.floatToIntBits(t.ceilSlopeNW)
                            + 43L * Float.floatToIntBits(t.ceilSlopeSE) + 47L * Float.floatToIntBits(t.ceilSlopeSW)
                            + 31L * t.floorTex + 37L * t.wallTex + 53L * t.ceilTex + 59L * java.util.Objects.hashCode(t.wallBottomTex)
                            + 61L * String.valueOf(t.floorTexAtlas).hashCode() + 67L * String.valueOf(t.wallTexAtlas).hashCode()
                            + 71L * String.valueOf(t.ceilTexAtlas).hashCode() + 73L * java.util.Objects.hashCode(t.tileSpaceType == null ? null : t.tileSpaceType.name()) + 79L * kindOfTile(t);
                    if (Pit.inMiddle(x, y)) tiles = tiles * 1000003L + h;
                    else ring = ring * 1000003L + h;
                }
            }
            things2 = p.thingsAtBuild != null ? p.thingsAtBuild[k] : 0;
            out.append(k > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"middle\":\"%016x\",\"ring\":\"%016x\",\"things\":\"%016x\"}", tiles, ring, things2));
        }
        out.append("]}");
        return out.toString();
    }

    /** Local places round the shaft at radius rm, from angle a + from to a + to, a step of about a square apart. */
    static String route(float a, float rm, float from, float to) {
        StringBuilder out = new StringBuilder();
        float step = 0.9f / rm;
        for (float u = from; u <= to + 1e-4f; u += step) {
            if (out.length() > 0) out.append(';');
            out.append(String.format(Locale.ROOT, "%.2f,%.2f", Pit.MID + Math.cos(a + u) * rm, Pit.MID + Math.sin(a + u) * rm));
        }
        return out.toString();
    }

    // ------------------------------------------------------------------------------------------------ the map

    /**
     * A map of every floor, laid out as their parts are, to <shots>/name.png: rock dark; the ring's rooms grey (lighter
     * higher); the rim brown, paler where it is open above; the shaft blue-black (darker the deeper its floor);
     * paths yellow (their lip orange), boulders grey-brown, the start's tunnel and the start magenta, ways onto the
     * rim green, fires at the paths' ends bright yellow, windows sky blue, pools of light in their colour, monsters
     * red, items gold, the look-out place cyan, and the outline of the floor above's shaft as cyan dots.
     */
    static String map(String name, int scale) throws Exception {
        Pit p = pit();
        if (p == null) return "{\"error\":\"the level is not the pit\"}";
        Layout l = p.layout;
        int s = Math.max(2, scale);
        Level level = p.level;
        Pixmap img = new Pixmap(level.width * s, level.height * s, Pixmap.Format.RGBA8888);
        img.setColor(0.03f, 0.03f, 0.04f, 1f);
        img.fill();
        for (int k = 0; k < p.floors; k++) {
            Pit.Floor f = p.floor[k];
            float w = Pit.walk(k);
            for (int y = 0; y < Pit.PART; y++) {
                for (int x = 0; x < Pit.PART; x++) {
                    Tile t = level.getTileOrNull(l.originX[k] + x, l.originY[k] + y);
                    int i = Pit.at(x, y);
                    float r, g, b;
                    boolean open = Dungeon.open(t);
                    float h = open ? t.getFloorHeight(x + 0.5f, y + 0.5f) - w : 0f;
                    float lift = Math.max(-0.25f, Math.min(0.25f, h * 0.06f));
                    if (!Pit.inMiddle(x, y)) {
                        if (!open) { r = 0.1f; g = 0.1f; b = 0.12f; }
                        else { r = 0.45f + lift; g = 0.45f + lift; b = 0.47f + lift; }
                    } else {
                        byte kd = f.kind[i], wh = f.what[i];
                        if (kd == Pit.SOLID || !open) { r = 0.16f; g = 0.13f; b = 0.12f; }
                        else if (kd == Pit.HOLE) {
                            float depth = Math.max(0f, Math.min(1f, (w - t.getFloorHeight(x + 0.5f, y + 0.5f)) / (Pit.DROP * 4f)));
                            r = 0.02f; g = 0.05f + 0.15f * (1 - depth); b = 0.15f + 0.35f * (1 - depth);
                        } else if (wh == Pit.PATH_ABOVE || wh == Pit.PATH_OWN) { r = 0.85f + lift * 0.3f; g = 0.75f + lift * 0.3f; b = 0.25f; }
                        else if (wh == Pit.LIP_SQUARE) { r = 0.95f; g = 0.5f; b = 0.15f; }
                        else if (wh == Pit.BOULDER) { r = 0.42f; g = 0.36f; b = 0.3f; }
                        else if (wh == Pit.TUNNEL) { r = 0.8f; g = 0.25f; b = 0.75f; }
                        else if (wh == Pit.EXIT) { r = 0.25f; g = 0.8f; b = 0.3f; }
                        else if (wh == Pit.REST_FIRE) { r = 1f; g = 0.85f; b = 0.2f; }
                        else if (wh == Pit.OPENING) { r = 0.3f; g = 0.75f; b = 0.95f; }
                        else {
                            boolean under = !f.covered[i];
                            r = (under ? 0.6f : 0.42f) + lift; g = (under ? 0.45f : 0.3f) + lift; b = (under ? 0.32f : 0.2f) + lift;
                        }
                        // The floor above's shaft, outlined.
                        if (k > 0 && p.floor[k - 1].kind[i] == Pit.HOLE) {
                            boolean edge = false;
                            int[][] near = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                            for (int[] d : near) if (Pit.inMiddle(x + d[0], y + d[1]) && p.floor[k - 1].kind[Pit.at(x + d[0], y + d[1])] != Pit.HOLE) edge = true;
                            if (edge) {
                                img.setColor(clamp(r), clamp(g), clamp(b), 1f);
                                img.fillRectangle((l.originX[k] + x) * s, (l.originY[k] + y) * s, s, s);
                                img.setColor(0.3f, 0.95f, 1f, 1f);
                                img.fillRectangle((l.originX[k] + x) * s + s / 2 - 1, (l.originY[k] + y) * s + s / 2 - 1, 2, 2);
                                continue;
                            }
                        }
                    }
                    img.setColor(clamp(r), clamp(g), clamp(b), 1f);
                    img.fillRectangle((l.originX[k] + x) * s, (l.originY[k] + y) * s, s, s);
                }
            }
            for (float[] q : f.pools) {
                Color c = k == p.floors - 1 && q[0] == Pit.MID && q[1] == Pit.MID ? new Color(1f, 0.75f, 0.4f, 1f) : f.band.light;
                img.setColor(c.r, c.g, c.b, 1f);
                img.fillCircle((int) ((l.originX[k] + q[0]) * s), (int) ((l.originY[k] + q[1]) * s), Math.max(2, s));
            }
            if (f.viewX >= 0) {
                img.setColor(0.3f, 0.95f, 1f, 1f);
                img.drawCircle((int) ((l.originX[k] + f.viewX) * s), (int) ((l.originY[k] + f.viewY) * s), Math.max(3, s));
            }
            // A label: one dot per floor down, top left of the part.
            img.setColor(1f, 1f, 1f, 1f);
            for (int n = 0; n <= k; n++) img.fillRectangle((l.originX[k] + 1) * s + n * (s + 2), (l.originY[k] + 1) * s, s, s);
        }
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e instanceof Monster) img.setColor(0.95f, 0.15f, 0.15f, 1f);
                else if (e instanceof Item) img.setColor(0.95f, 0.8f, 0.2f, 1f);
                else continue;
                img.fillRectangle((int) (e.x * s) - 1, (int) (e.y * s) - 1, Math.max(2, s / 2 + 1), Math.max(2, s / 2 + 1));
            }
        }
        img.setColor(1f, 1f, 1f, 1f);
        img.fillCircle((int) ((l.originX[0] + p.startX) * s), (int) ((l.originY[0] + p.startY) * s), Math.max(2, s));
        File file = DevServer.shotFile(name);
        PixmapIO.writePNG(Gdx.files.absolute(file.getAbsolutePath()), img);
        img.dispose();
        return "{\"file\":" + DevServer.quote(file.getAbsolutePath()) + "}";
    }

    static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    // ------------------------------------------------------------------------------------------------ the checks

    /**
     * The light a body would have (the game's own sum, as for the player) at places round every floor's rim, two
     * squares out from the shaft every 20 degrees, and at seven places down every path: for each, the brightest of red,
     * green and blue (1 is full). Counts the places under 0.15 (near black) and over 1.6 (glare).
     */
    static String light(Main main) {
        Pit p = pit();
        if (p == null) return "{\"error\":\"no pit\"}";
        Layout l = p.layout;
        Level level = main.tower;
        Color c = new Color();
        StringBuilder out = new StringBuilder("{\"rims\":[");
        int dark = 0, glare = 0, places = 0;
        for (int k = 0; k < p.floors; k++) {
            out.append(k == 0 ? "" : ",").append("{\"floor\":\"").append(Layout.name(k)).append("\",\"light\":[");
            int under = 0;
            for (int n = 0; n < 18; n++) {
                float a = (float) Math.toRadians(n * 20);
                float r = (k + 1 < p.floors ? p.radius(k, a) : 9.5f) + 2f;
                float lx = Pit.MID + (float) Math.cos(a) * r, ly = Pit.MID + (float) Math.sin(a) * r;
                float v = brightest(level, c, l.originX[k] + lx, l.originY[k] + ly);
                out.append(n == 0 ? "" : ",").append(String.format(Locale.ROOT, "%.2f", v));
                if (v < 0.15f) under++;
                if (v > 1.6f) glare++;
                places++;
            }
            dark += under;
            out.append("],\"under015\":").append(under).append('}');
        }
        out.append("],\"paths\":[");
        for (int k = 0; k + 1 < p.floors; k++) {
            out.append(k == 0 ? "" : ",").append("{\"from\":\"").append(Layout.name(k)).append("\",\"light\":[");
            for (int n = 0; n < 7; n++) {
                float u = Pit.SPAN * n / 6f, a = p.floor[k].pathStart + u, r = Pit.RAMP_IN + Pit.RAMP_W * 0.6f;
                float lx = Pit.MID + (float) Math.cos(a) * r, ly = Pit.MID + (float) Math.sin(a) * r;
                int j = p.pathHeight(k, u) >= l.split[k] ? k : k + 1;
                float v = brightest(level, c, l.originX[j] + lx, l.originY[j] + ly);
                out.append(n == 0 ? "" : ",").append(String.format(Locale.ROOT, "%.2f", v));
                if (v < 0.15f) dark++;
                if (v > 1.6f) glare++;
                places++;
            }
            out.append("]}");
        }
        return out.append("],\"places\":").append(places).append(",\"under015\":").append(dark).append(",\"over16\":").append(glare)
                .append(",\"detailLevel\":").append(com.interrupt.dungeoneer.game.Options.instance.graphicsDetailLevel).append('}').toString();
    }

    private static float brightest(Level level, Color c, float x, float y) {
        Tile t = level.getTileOrNull((int) x, (int) y);
        float feet = t == null ? 0f : t.getFloorHeight(x, y);
        level.getLightColorAt(x, y, feet + 0.5f, null, c);
        return Math.max(c.r, Math.max(c.g, c.b));
    }

    /**
     * The checks made on the level's tiles:
     *
     * - Getting about, square by square: a body steps to a square beside it if the floor there is at most STEP higher
     *   where they meet (or any amount lower: a drop) and there is room to stand. The floors are read at three places
     *   along the edge (its middle and 0.2 either side), leaving out places behind a diagonal wall; a square with a
     *   solid thing in it (not a door) can't be stood in; a ladder lets a body climb from its square. A rise of up to
     *   STEP + JUMP is a jump: getting back counts it (stuckEvenJumping), getting there and "stuck" do not. A square in a floor's part whose
     *   floor is past a crossing height (in the middle, where crossing is allowed) is the same square in the next
     *   floor's part, as a crossing makes it. From the start: which squares can be reached, which of those can get
     *   back to the start, which floors can be reached walking only (no drop of more than a step), and for every
     *   drop down the shaft, whether where it lands has a way back up.
     * - The look of the stack: at every split, at five points of every square, the floor above's part and the floor
     *   below's part must agree on whether the square is open at the split; and neither may have air wholly on the
     *   wrong side of it (which would be cut away by the drawing and leave a hole to see through).
     */
    /**
     * Getting about the pit from the start, as /pitcheck measures it, for the checks and for the chase (Escape, which
     * puts chasers only where the player could walk): every square's canonical square (where a body standing on it is
     * after the crossings), the squares solid things stand in, the moves between squares, and which squares are
     * reached from the start and lead back to it, with and without drops and jumps. start < 0: the start is not a
     * square to stand on (and nothing else is filled in).
     */
    static final class Reach {
        int W, H, n, start;
        int[] canon;
        boolean[] blocked, isNode, reach, back, backJumping, reachJumping, walkReach, walkBack;
        float[] ladderTop;
        List<int[]> moves;

        /** The canonical square under a place of the map, or -1. */
        int at(float x, float y) {
            int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
            if (ix < 0 || iy < 0 || ix >= W || iy >= H) return -1;
            return canon[ix + iy * W];
        }

        /** Whether the square under a place is walked to from the start and back from it, with no drop. */
        boolean walkedBothWays(float x, float y) {
            int i = at(x, y);
            return start >= 0 && i >= 0 && walkReach[i] && walkBack[i];
        }
    }

    static Reach reach(Pit p, Level level) {
        return reach(p.layout, 0, p.startX, p.startY, level);
    }

    /** The same in any level of floors, from a local place on a floor. */
    static Reach reach(Layout l, int fromFloor, float fromX, float fromY, Level level) {
        int W = level.width, H = level.height, n = W * H;
        // Canonical squares: where a body standing on each would be after the crossings.
        int[] canon = new int[n];
        for (int i = 0; i < n; i++) canon[i] = -1;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (!stand(level.getTileOrNull(x, y))) continue;
                canon[x + y * W] = settle(l, level, x, y);
            }
        }
        // What the tiles don't say: squares a solid thing stands in (a brazier, a crystal, a statue; not doors, which
        // open, nor monsters and items), and ladders (each lets a body climb from its square to the top of its run).
        boolean[] blocked = new boolean[n];
        float[] ladderTop = new float[n];
        for (int i = 0; i < n; i++) ladderTop[i] = -Float.MAX_VALUE;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e == null || !(e instanceof com.interrupt.dungeoneer.entities.Ladder)) continue;
                int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
                if (x < 0 || y < 0 || x >= W || y >= H) continue;
                ladderTop[x + y * W] = Math.max(ladderTop[x + y * W], e.z - 0.5f + e.collision.z);
            }
        }
        markBlocked(level, W, H, blocked);
        // Moves between canonical squares: 0 a walk (a rise of at most STEP), 1 a drop (more than a step down), 2 a
        // jump (a rise of at most STEP + JUMP, which the game's jump reaches).
        List<int[]> moves = new ArrayList<int[]>();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        boolean[] isNode = new boolean[n];
        for (int i = 0; i < n; i++) if (canon[i] == i && !blocked[i]) isNode[i] = true;
        float[] crossing = new float[3];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int i = x + y * W;
                if (!isNode[i]) continue;
                Tile a = level.getTileOrNull(x, y);
                for (int[] d : dirs) {
                    int bx = x + d[0], by = y + d[1];
                    if (bx < 0 || by < 0 || bx >= W || by >= H) continue;
                    if (blocked[bx + by * W]) continue;
                    Tile b = level.getTileOrNull(bx, by);
                    if (!stand(b) && !fallInto(b)) continue;
                    if (!edge(a, x, y, b, bx, by, crossing)) continue;
                    float ha = crossing[0], hb = crossing[1], roof = crossing[2];
                    float rise = hb - ha;
                    boolean climb = ladderTop[i] > -Float.MAX_VALUE && hb <= ladderTop[i] + STEP;   // up the ladder, off at its top
                    int kind;
                    if (rise <= STEP || climb) kind = 0;
                    else if (rise <= STEP + JUMP) kind = 2;
                    else continue;
                    if (roof - Math.max(ha, hb) < ROOM || kind == 2 && roof - ha < BODY + JUMP) continue;
                    int to = stand(b) ? canon[bx + by * W] : settle(l, level, bx, by);
                    if (to < 0 || to == i || blocked[to]) continue;
                    // A drop: onto the next square, its edge more than a step below this one's there (a slope the game
                    // walks tick by tick is a walk both ways, however much lower its middle is); through the shaft to
                    // where a fall settles, the ground there more than a step below.
                    float below;
                    if (stand(b) && to == canon[bx + by * W]) below = hb;
                    else {
                        Tile land = level.getTileOrNull(to % W, to / W);
                        below = ground(land, to % W, to / W, to % W + 0.5f, to / W + 0.5f);
                    }
                    moves.add(new int[] {i, to, ha - below > STEP + 0.05f ? 1 : kind});
                }
            }
        }
        // Lists of moves out of and into each square.
        int[] outStart = new int[n + 1], inStart = new int[n + 1];
        for (int[] m : moves) {
            outStart[m[0] + 1]++;
            inStart[m[1] + 1]++;
        }
        for (int i = 0; i < n; i++) {
            outStart[i + 1] += outStart[i];
            inStart[i + 1] += inStart[i];
        }
        int[] outTo = new int[moves.size()], outDrop = new int[moves.size()], inFrom = new int[moves.size()], inDrop = new int[moves.size()];
        int[] fillOut = outStart.clone(), fillIn = inStart.clone();
        for (int[] m : moves) {
            outTo[fillOut[m[0]]] = m[1];
            outDrop[fillOut[m[0]]++] = m[2];
            inFrom[fillIn[m[1]]] = m[0];
            inDrop[fillIn[m[1]]++] = m[2];
        }
        int sx = (int) (l.originX[fromFloor] + fromX), sy = (int) (l.originY[fromFloor] + fromY);
        int start = canon[sx + sy * W];
        Reach r = new Reach();
        r.W = W;
        r.H = H;
        r.n = n;
        r.canon = canon;
        r.blocked = blocked;
        r.ladderTop = ladderTop;
        r.isNode = isNode;
        r.moves = moves;
        r.start = start;
        if (start < 0) return r;
        // Reached: walking and dropping (no jumps). Back: walking, with or without jumps.
        boolean[] reach = flood(start, outStart, outTo, outDrop, true, false, n);
        boolean[] back = flood(start, inStart, inFrom, inDrop, true, false, n);
        boolean[] backJumping = flood(start, inStart, inFrom, inDrop, true, true, n);
        // Reached only with a jump: places a player gets to only by jumping (a sill, a ledge), counted apart.
        boolean[] reachJumping = flood(start, outStart, outTo, outDrop, true, true, n);
        boolean[] walkReach = flood(start, outStart, outTo, outDrop, false, false, n);
        boolean[] walkBack = flood(start, inStart, inFrom, inDrop, false, false, n);
        r.reach = reach;
        r.back = back;
        r.backJumping = backJumping;
        r.reachJumping = reachJumping;
        r.walkReach = walkReach;
        r.walkBack = walkBack;
        return r;
    }

    static String check(Main main) {
        Pit p = pit();
        if (p == null) return "{\"error\":\"the level is not the pit\"}";
        Layout l = p.layout;
        Level level = main.tower;
        Reach r = reach(p, level);
        if (r.start < 0) return "{\"error\":\"the start is not a square to stand on\"}";
        int W = r.W, H = r.H, n = r.n, start = r.start;
        int[] canon = r.canon;
        boolean[] blocked = r.blocked, isNode = r.isNode;
        float[] ladderTop = r.ladderTop;
        List<int[]> moves = r.moves;
        boolean[] reach = r.reach, back = r.back, backJumping = r.backJumping, reachJumping = r.reachJumping, walkReach = r.walkReach, walkBack = r.walkBack;
        int floors = p.floors;
        int[] nodes = new int[floors], reached = new int[floors], returned = new int[floors], walked = new int[floors], stuck = new int[floors];
        int[] stuckJumping = new int[floors], onlyByJump = new int[floors];
        List<String> stuckJumpingAt = new ArrayList<String>();
        int[] middleNodes = new int[floors], middleReached = new int[floors], stuckMiddle = new int[floors];
        List<String> stuckAt = new ArrayList<String>(), unreachedMiddle = new ArrayList<String>(), stuckMiddleAt = new ArrayList<String>();
        // In the middle, squares meant to be walked on (the rim, paths, ways in, the start's tunnel): those not reached,
        // and those reached but not walked to and back with no drop (a floor cut in two).
        int[] middleUnreachedWalkable = new int[floors], middleNotWalked = new int[floors];
        List<String> notWalkedAt = new ArrayList<String>(), unreachedWalkableAt = new ArrayList<String>();
        for (int i = 0; i < n; i++) {
            if (!isNode[i]) continue;
            int x = i % W, y = i / W, k = l.floorAt(x + 0.5f, y + 0.5f);
            int lx = x - l.originX[k], ly = y - l.originY[k];
            nodes[k]++;
            boolean mid = Pit.inMiddle(lx, ly);
            if (mid) middleNodes[k]++;
            if (reachJumping[i] && !reach[i]) onlyByJump[k]++;
            if (reach[i]) {
                reached[k]++;
                if (mid) middleReached[k]++;
            } else if (mid && unreachedMiddle.size() < 30) unreachedMiddle.add(Layout.name(k) + " " + lx + "," + ly + " what " + p.floor[k].what[Pit.at(lx, ly)]);
            if (reach[i] && back[i]) returned[k]++;
            if (reach[i] && !backJumping[i]) {
                stuckJumping[k]++;
                if (stuckJumpingAt.size() < 30) stuckJumpingAt.add(Layout.name(k) + " " + lx + "," + ly);
            }
            if (reach[i] && !back[i]) {
                stuck[k]++;
                if (mid) {
                    stuckMiddle[k]++;
                    if (stuckMiddleAt.size() < 30) stuckMiddleAt.add(Layout.name(k) + " " + lx + "," + ly + " what " + p.floor[k].what[Pit.at(lx, ly)]);
                }
                if (stuckAt.size() < 30) stuckAt.add(Layout.name(k) + " " + lx + "," + ly);
            }
            if (walkReach[i] && walkBack[i]) walked[k]++;
            if (mid) {
                byte wh = p.floor[k].what[Pit.at(lx, ly)];
                boolean meant = p.floor[k].kind[Pit.at(lx, ly)] == Pit.GROUND && (wh == Pit.RIM || wh == Pit.PATH_ABOVE || wh == Pit.PATH_OWN || wh == Pit.TUNNEL || wh == Pit.EXIT);
                if (meant && !reach[i]) {
                    middleUnreachedWalkable[k]++;
                    if (unreachedWalkableAt.size() < 20) unreachedWalkableAt.add(Layout.name(k) + " " + lx + "," + ly + " what " + wh);
                }
                if (meant && reach[i] && !(walkReach[i] && walkBack[i])) {
                    middleNotWalked[k]++;
                    if (notWalkedAt.size() < 20) notWalkedAt.add(Layout.name(k) + " " + lx + "," + ly + " what " + wh);
                }
            }
        }
        // Drops down the shaft (falls that end at least one floor lower): where they land, and whether it has a way up.
        int drops = 0, landings = 0, landingsStuck = 0;
        boolean[] landed = new boolean[n];
        List<String> badLandings = new ArrayList<String>();
        for (int[] m : moves) {
            if (m[2] == 0 || !reach[m[0]]) continue;
            int kf = l.floorAt(m[0] % W + 0.5f, m[0] / W + 0.5f), kt = l.floorAt(m[1] % W + 0.5f, m[1] / W + 0.5f);
            if (kt <= kf) continue;
            drops++;
            if (landed[m[1]]) continue;
            landed[m[1]] = true;
            landings++;
            if (!back[m[1]]) {
                landingsStuck++;
                if (badLandings.size() < 20) badLandings.add(Layout.name(kt) + " " + (m[1] % W - l.originX[kt]) + "," + (m[1] / W - l.originY[kt]));
            }
        }
        // Every square a fall down the shaft can end on (open above, on any floor below the top): whether it has a
        // way back to the start, walking (with jumps).
        int underShaft = 0, underShaftStuck = 0, underShaftStuckJumping = 0;
        List<String> underShaftAt = new ArrayList<String>();
        for (int k = 1; k < floors; k++) {
            for (int ly = Pit.C0; ly < Pit.C1; ly++) {
                for (int lx = Pit.C0; lx < Pit.C1; lx++) {
                    if (p.floor[k - 1].kind[Pit.at(lx, ly)] != Pit.HOLE) continue;
                    int x = l.originX[k] + lx, y = l.originY[k] + ly;
                    Tile t = level.getTileOrNull(x, y);
                    if (t == null || (!stand(t) && !fallInto(t))) continue;
                    int to = stand(t) ? canon[x + y * W] : settle(l, level, x, y);
                    if (to < 0 || !isNode[to]) continue;
                    underShaft++;
                    if (!back[to]) underShaftStuck++;
                    if (!backJumping[to]) {
                        underShaftStuckJumping++;
                        int kt = l.floorAt(to % W + 0.5f, to / W + 0.5f);
                        if (underShaftAt.size() < 20) underShaftAt.add(Layout.name(kt) + " " + (to % W - l.originX[kt]) + "," + (to / W - l.originY[kt]));
                    }
                }
            }
        }
        // The look of the stack, at every split.
        int[] split1 = new int[Math.max(0, floors - 1)], split2 = new int[Math.max(0, floors - 1)], differ = new int[Math.max(0, floors - 1)], differAbove = new int[Math.max(0, floors - 1)];
        List<String> splitAt = new ArrayList<String>(), differAt = new ArrayList<String>();
        int[] bigOverlap = new int[Math.max(0, floors - 1)];
        splits(p, l, level, split1, split2, differ, differAbove, splitAt, differAt, bigOverlap);
        StringBuilder out = new StringBuilder("{");
        out.append("\"start\":").append(DevServer.quote(Layout.name(l.floorAt(start % W + 0.5f, start / W + 0.5f)) + " " + (start % W) + "," + (start / W)));
        out.append(",\"moves\":").append(moves.size());
        out.append(",\"nodes\":").append(ints(nodes)).append(",\"reached\":").append(ints(reached)).append(",\"returned\":").append(ints(returned));
        out.append(",\"walkedBothWays\":").append(ints(walked)).append(",\"stuck\":").append(ints(stuck)).append(",\"stuckInMiddle\":").append(ints(stuckMiddle));
        out.append(",\"middleNodes\":").append(ints(middleNodes)).append(",\"middleReached\":").append(ints(middleReached));
        out.append(",\"reachedOnlyByJumping\":").append(ints(onlyByJump));
        out.append(",\"stuckEvenJumping\":").append(ints(stuckJumping)).append(",\"stuckEvenJumpingAt\":").append(strings(stuckJumpingAt));
        out.append(",\"landingsUnderShaft\":").append(underShaft).append(",\"underShaftNoWayUp\":").append(underShaftStuck)
                .append(",\"underShaftNoWayUpEvenJumping\":").append(underShaftStuckJumping).append(",\"underShaftNoWayUpAt\":").append(strings(underShaftAt));
        int blockedCount = 0, ladders = 0;
        for (int i = 0; i < n; i++) {
            if (blocked[i]) blockedCount++;
            if (ladderTop[i] > -Float.MAX_VALUE) ladders++;
        }
        out.append(",\"squaresWithSolidThings\":").append(blockedCount).append(",\"ladderSquares\":").append(ladders);
        out.append(",\"drops\":").append(drops).append(",\"landings\":").append(landings).append(",\"landingsWithNoWayUp\":").append(landingsStuck);
        out.append(",\"bigRoomAirOverlaps\":").append(ints(bigOverlap));
        out.append(",\"splitOpenOneSide\":").append(ints(split1)).append(",\"splitAirBeyondBand\":").append(ints(split2));
        out.append(",\"splitFloorsDiffer\":").append(ints(differ)).append(",\"splitFloorsDifferAboveCrossing\":").append(ints(differAbove)).append(",\"splitFloorsDifferAt\":").append(strings(differAt));
        out.append(",\"middleUnreachedWalkable\":").append(ints(middleUnreachedWalkable)).append(",\"middleUnreachedWalkableAt\":").append(strings(unreachedWalkableAt));
        out.append(",\"middleNotWalkedBothWays\":").append(ints(middleNotWalked)).append(",\"middleNotWalkedBothWaysAt\":").append(strings(notWalkedAt));
        out.append(",\"stuckAt\":").append(strings(stuckAt)).append(",\"stuckInMiddleAt\":").append(strings(stuckMiddleAt)).append(",\"unreachedMiddle\":").append(strings(unreachedMiddle));
        out.append(",\"badLandings\":").append(strings(badLandings)).append(",\"splitAt\":").append(strings(splitAt));
        // The goal and the way out: the orb's square on the bottom floor, and the square in front of the exit door on
        // the top floor, each walked to from the start and back with no drop (a drop down the shaft is a way down,
        // not a way back up).
        int bottom = floors - 1;
        boolean orbPlaced = p.bossX >= 0, exitPlaced = p.exitX >= 0;
        float ox = l.originX[bottom] + p.bossX + 0.5f, oy = l.originY[bottom] + p.bossY + 0.5f;
        float ex = l.originX[0] + p.exitStandX + 0.5f, ey = l.originY[0] + p.exitStandY + 0.5f;
        int orbSquare = orbPlaced ? r.at(ox, oy) : -1;
        Tile door = exitPlaced ? level.getTileOrNull(l.originX[0] + p.exitX, l.originY[0] + p.exitY) : null;
        out.append(",\"orbPlace\":").append(DevServer.quote(orbPlaced ? Layout.name(bottom) + " " + p.bossX + "," + p.bossY : ""));
        out.append(",\"orbReached\":").append(orbSquare >= 0 && reach[orbSquare]);
        out.append(",\"orbWalkedBothWays\":").append(orbPlaced && r.walkedBothWays(ox, oy));
        out.append(",\"exitPlace\":").append(DevServer.quote(exitPlaced ? "A " + p.exitX + "," + p.exitY + " from " + p.exitStandX + "," + p.exitStandY : ""));
        out.append(",\"exitIsDoor\":").append(door instanceof com.interrupt.dungeoneer.tiles.ExitTile);
        out.append(",\"exitWalkedBothWays\":").append(exitPlaced && r.walkedBothWays(ex, ey));
        out.append(String.format(java.util.Locale.ROOT, ",\"exitFromStart\":%.1f", exitPlaced ? Math.hypot(p.exitStandX + 0.5f - p.startX, p.exitStandY + 0.5f - p.startY) : -1.0));
        int floorsReached = 0, floorsWalked = 0;
        for (int k = 0; k < floors; k++) {
            if (reached[k] > 0) floorsReached++;
            if (walked[k] > 0) floorsWalked++;
        }
        out.append(",\"floorsReached\":").append(floorsReached).append(",\"floorsWalkedBothWays\":").append(floorsWalked);
        out.append('}');
        return out.toString();
    }

    /** The splits' checks (see check): per split, the squares open on one side only, with air beyond its band, and
     * whose two parts' floors differ (at all, and above the crossing height). */
    private static void splits(Pit p, Layout l, Level level, int[] split1, int[] split2, int[] differ, int[] differAbove,
                               List<String> splitAt, List<String> differAt, int[] bigOverlap) {
        int floors = p.floors;
        float[][] samples = {{0.05f, 0.05f}, {0.95f, 0.05f}, {0.05f, 0.95f}, {0.95f, 0.95f}, {0.5f, 0.5f}};
        for (int k = 0; k + 1 < floors; k++) {
            float cut = p.split[k];
            for (int y = 0; y < Pit.PART; y++) {
                for (int x = 0; x < Pit.PART; x++) {
                    Tile a = level.getTileOrNull(l.originX[k] + x, l.originY[k] + y);
                    Tile b = level.getTileOrNull(l.originX[k + 1] + x, l.originY[k + 1] + y);
                    boolean openAnyWay = false, wrongSide = false, differs = false, differsAbove = false;
                    if (!Pit.inMiddle(x, y) && (p.floor[k].big(Pit.slotAt(x, y)) || p.floor[k + 1].big(Pit.slotAt(x, y)))) {
                        // A big room's slot: one floor's air reaches past the split on purpose, and the other floor
                        // has given that space up. They must not both have air at the same height anywhere.
                        boolean oa = a != null && !a.blockMotion && !a.renderSolid, ob = b != null && !b.blockMotion && !b.renderSolid;
                        boolean overlap = false;
                        for (float[] q : samples) {
                            if (!oa || !ob) break;
                            float px = x + q[0], py = y + q[1];
                            float fa = a.floorHeight + corner(a, false, q), fb = b.floorHeight + corner(b, false, q);
                            float ca = a.ceilHeight + corner(a, true, q), cb = b.ceilHeight + corner(b, true, q);
                            if (Math.min(ca, cb) - Math.max(fa, fb) > 0.01f) overlap = true;
                        }
                        if (overlap) {
                            bigOverlap[k]++;
                            if (splitAt.size() < 30) splitAt.add("big room's air overlaps " + Layout.name(k) + "/" + Layout.name(k + 1) + " " + x + "," + y);
                        }
                        continue;
                    }
                    for (float[] q : samples) {
                        float px = x + q[0], py = y + q[1];
                        boolean oa = a != null && !a.blockMotion && !a.renderSolid;
                        boolean ob = b != null && !b.blockMotion && !b.renderSolid;
                        float fa = oa ? drawnFloor(a, q, px, py) : 0f, ca = oa ? a.getCeilHeight(px, py) : 0f;
                        float fb = ob ? drawnFloor(b, q, px, py) : 0f, cb = ob ? b.getCeilHeight(px, py) : 0f;
                        boolean upA = oa && fa < cut - 0.001f && ca > cut + 0.001f;
                        boolean upB = ob && fb < cut - 0.001f && cb > cut + 0.001f;
                        if (upA != upB) openAnyWay = true;
                        // Air wholly on the far side of the split in one part is drawn from the other: that one
                        // must have the same surface there (the floor above's ceiling, the floor below's ground).
                        if (oa && !upA && ca <= cut && ca > fa && !(ob && Math.abs(cb - ca) < 0.01f)) wrongSide = true;
                        if (ob && !upB && fb >= cut && cb > fb && !(oa && Math.abs(fa - fb) < 0.01f)) wrongSide = true;
                        if (upA && upB && Math.abs(fa - fb) > 0.01f && fa > cut - Pit.CLAMP + 0.01f) differs = true;
                        // Above the crossing height a body standing there is still on the floor above: it must stand
                        // where the floor below's part says too.
                        if (upA && upB && Math.abs(fa - fb) > 0.01f && Math.max(fa, fb) > p.cross[k]) differsAbove = true;
                    }
                    if (openAnyWay) {
                        split1[k]++;
                        if (splitAt.size() < 30) splitAt.add("open one side " + Layout.name(k) + "/" + Layout.name(k + 1) + " " + x + "," + y);
                    }
                    if (wrongSide) {
                        split2[k]++;
                        if (splitAt.size() < 30) splitAt.add("air beyond its band " + Layout.name(k) + "/" + Layout.name(k + 1) + " " + x + "," + y
                                + describe(p, k, x, y, a) + " |" + describe(p, k + 1, x, y, b));
                    }
                    if (differsAbove) differAbove[k]++;
                    if (differs) {
                        differ[k]++;
                        if (differAt.size() < 20) differAt.add(Layout.name(k) + "/" + Layout.name(k + 1) + " " + x + "," + y
                                + describe(p, k, x, y, a) + " |" + describe(p, k + 1, x, y, b));
                    }
                }
            }
        }
    }

    private static String describe(Pit p, int k, int x, int y, Tile t) {
        String what = "";
        if (Pit.inMiddle(x, y)) {
            int i = Pit.at(x, y);
            what = " kind " + p.floor[k].kind[i] + " what " + p.floor[k].what[i];
        }
        if (t == null) return what + " null";
        return String.format(Locale.ROOT, "%s solid %b floor %.2f..%.2f ceiling %.2f..%.2f", what, t.blockMotion || t.renderSolid,
                t.getFloorHeight(x + 0.05f, y + 0.05f), t.getFloorHeight(x + 0.95f, y + 0.95f), t.getCeilHeight(x + 0.05f, y + 0.05f),
                t.getCeilHeight(x + 0.95f, y + 0.95f));
    }

    /** Where a body standing at map square (x, y) ends up after the crossings (and any fall through the shaft). */
    static int settle(Layout l, Level level, int x, int y) {
        int k = l.floorAt(x + 0.5f, y + 0.5f);
        int lx = x - l.originX[k], ly = y - l.originY[k];
        Tile t = level.getTileOrNull(x, y);
        float h = t == null ? 0f : ground(t, x, y, x + 0.5f, y + 0.5f);
        {
            // Down while past the crossing under its floor; else up while past the one over it.
            boolean moved = false;
            while (k + 1 < l.floors && h < l.cross[k] && l.mayCross(k, lx + 0.5f, ly + 0.5f)) {
                k++;
                moved = true;
                Tile below = level.getTileOrNull(l.originX[k] + lx, l.originY[k] + ly);
                if (below == null || below.blockMotion || below.renderSolid) return -1;
                h = ground(below, l.originX[k] + lx, l.originY[k] + ly, l.originX[k] + lx + 0.5f, l.originY[k] + ly + 0.5f);
            }
            while (!moved && k > 0 && h > l.cross[k - 1] && l.mayCross(k - 1, lx + 0.5f, ly + 0.5f)) {
                k--;
                Tile above = level.getTileOrNull(l.originX[k] + lx, l.originY[k] + ly);
                if (above == null || above.blockMotion || above.renderSolid) return -1;
                h = ground(above, l.originX[k] + lx, l.originY[k] + ly, l.originX[k] + lx + 0.5f, l.originY[k] + ly + 0.5f);
            }
        }
        int mx = l.originX[k] + lx, my = l.originY[k] + ly;
        return stand(level.getTileOrNull(mx, my)) ? mx + my * level.width : -1;
    }

    /**
     * Marks the squares a solid thing keeps a body out of (the same for the checks here and the pit's building): solid
     * and at least a quarter square across, standing higher than a step over the floor and lower than a body's height
     * (a lamp on a wall over the head, or a beam, is not); doors open, barrels and crates break, and a crusher or a
     * lift (`Mover`) moves, so none of those counts.
     */
    static void markBlocked(Level level, int W, int H, boolean[] blocked) {
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e == null || e instanceof com.interrupt.dungeoneer.entities.Ladder) continue;
                int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
                if (x < 0 || y < 0 || x >= W || y >= H) continue;
                if (!e.isSolid || e instanceof Monster || e instanceof Item || e instanceof com.interrupt.dungeoneer.entities.Door
                        || e instanceof com.interrupt.dungeoneer.entities.Breakable || e instanceof com.interrupt.dungeoneer.entities.Player
                        || e instanceof com.interrupt.dungeoneer.entities.Mover) continue;   // a crusher or a lift moves out of the way
                if (e.collision.x < 0.25f || e.collision.y < 0.25f) continue;   // thin things a body slips past
                Tile t = level.getTileOrNull(x, y);
                if (t == null) continue;
                float bottom = e.z - 0.5f, top = bottom + e.collision.z, floorThere = ground(t, x, y, e.x, e.y);
                if (top - floorThere > STEP && bottom - floorThere < BODY) blocked[x + y * W] = true;
            }
        }
    }

    /**
     * The edge between two squares beside each other, as a body steps across it, the one measure used by the checks
     * here and by the pit's building: three places along it (its middle and 0.2 either side), each just inside both
     * squares; a place is open if neither square's slanted wall is there, and the body needs one. Into out: the
     * highest ground on a's side, on b's side, and the lowest roof over either. False when no place is open.
     */
    static boolean edge(Tile a, int ax, int ay, Tile b, int bx, int by, float[] out) {
        int dx = bx - ax, dy = by - ay;
        float ha = -Float.MAX_VALUE, hb = -Float.MAX_VALUE, roof = Float.MAX_VALUE;
        int open = 0;
        for (int q = -1; q <= 1; q++) {
            float ex = ax + 0.5f + dx * 0.5f + (dx == 0 ? q * 0.2f : 0f), ey = ay + 0.5f + dy * 0.5f + (dy == 0 ? q * 0.2f : 0f);
            float px = ex - dx * 0.1f, py = ey - dy * 0.1f, qx = ex + dx * 0.1f, qy = ey + dy * 0.1f;
            if (diagonalWall(a, ax, ay, px, py, null) || diagonalWall(b, bx, by, qx, qy, null)) continue;
            open++;
            ha = Math.max(ha, ground(a, ax, ay, px, py));
            hb = Math.max(hb, ground(b, bx, by, qx, qy));
            roof = Math.min(roof, Math.min(ceiling(a, ax, ay, px, py), ceiling(b, bx, by, qx, qy)));
        }
        out[0] = ha;
        out[1] = hb;
        out[2] = roof;
        return open > 0;
    }

    static boolean diagonalWall(Tile t, int tx, int ty, float x, float y, com.badlogic.gdx.math.Vector3 zero) {
        if (t == null || t.tileSpaceType == Tile.TileSpaceType.EMPTY) return false;
        // The game's own test of a place against a square's slanted wall, as its sight lines use it: behind the wall
        // is closed. (Its test for bodies moving takes their centre less half a square, which is not this.)
        return t.pointBehindAngle(x, y);
    }

    private static boolean[] flood(int start, int[] first, int[] to, int[] drop, boolean drops, boolean jumps, int n) {
        boolean[] seen = new boolean[n];
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        seen[start] = true;
        todo.add(start);
        while (!todo.isEmpty()) {
            int c = todo.poll();
            for (int e = first[c]; e < first[c + 1]; e++) {
                if (!drops && drop[e] == 1) continue;
                if (!jumps && drop[e] == 2) continue;
                int t = to[e];
                if (seen[t]) continue;
                seen[t] = true;
                todo.add(t);
            }
        }
        return seen;
    }

    /** A tile's floor (or ceiling) above its height at a place in its square (q: the share across x and y), its slopes between. */
    static float corner(Tile t, boolean ceiling, float[] q) {
        float ne = ceiling ? t.ceilSlopeNE : t.slopeNE, nw = ceiling ? t.ceilSlopeNW : t.slopeNW;
        float se = ceiling ? t.ceilSlopeSE : t.slopeSE, sw = ceiling ? t.ceilSlopeSW : t.slopeSW;
        float top = ne + (nw - ne) * q[0], bottom = se + (sw - se) * q[0];
        return top + (bottom - top) * q[1];
    }

    /** The floor drawn at a place: a chasm's (the game's pit square) where it is drawn, not as far down as a body falls. */
    static float drawnFloor(Tile t, float[] q, float px, float py) {
        TileData data = TileManager.instance.getDataForTile(t);
        return data != null && data.darkenFloor ? t.floorHeight + corner(t, false, q) : t.getFloorHeight(px, py);
    }

    /** A square a body can stand in: open, room to stand, not a bottomless pit. */
    static boolean stand(Tile t) {
        if (t == null || t.blockMotion || t.renderSolid || !t.hasRoomFor(ROOM)) return false;
        TileData data = TileManager.instance.getDataForTile(t);
        return data == null || !data.darkenFloor;
    }

    /** A square a body falls into (open, but its floor is past a crossing: the shaft). */
    static boolean fallInto(Tile t) {
        return t != null && !t.blockMotion && !t.renderSolid && t.getMinOpenHeight() > ROOM;
    }

    /** Water, a pit, or plain ground (for the fingerprints: the same in every run). */
    private static int kindOfTile(Tile t) {
        TileData data = TileManager.instance.getDataForTile(t);
        return data == null ? 0 : (data.isWater ? 1 : 0) + (data.darkenFloor ? 2 : 0) + (data.isLava ? 4 : 0);
    }

    static float ground(Tile t, int tx, int ty, float x, float y) {
        float h = t.getFloorHeight(Math.max(tx + 0.02f, Math.min(tx + 0.98f, x)), Math.max(ty + 0.02f, Math.min(ty + 0.98f, y)));
        TileData data = TileManager.instance.getDataForTile(t);
        return data != null && data.isWater ? h + 0.4f : h;
    }

    static float ceiling(Tile t, int tx, int ty, float x, float y) {
        return t.getCeilHeight(Math.max(tx + 0.02f, Math.min(tx + 0.98f, x)), Math.max(ty + 0.02f, Math.min(ty + 0.98f, y)));
    }

    static String ints(int[] v) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) out.append(i > 0 ? "," : "").append(v[i]);
        return out.append(']').toString();
    }

    static String strings(List<String> v) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < v.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(v.get(i)));
        return out.append(']').toString();
    }
}
