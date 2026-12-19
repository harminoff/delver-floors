package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.GenInfo;
import com.interrupt.dungeoneer.generator.GenTile;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.dungeoneer.tiles.TileData;
import com.interrupt.managers.TileManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Caverns of our own for the pit's big rooms (Pit.planBig): one of the ring's 17-square pieces made here from the
 * seed, as natural rock (walls bent by noise, no straight lines), far deeper or taller than a floor's band, so the
 * floor below or above gives up the space it reaches into, as for the game's own big rooms. Made in a piece's own
 * heights (its floor at -0.5) and already turned to the slot's ways out, each 3 squares wide at the middle of its side.
 *
 * - A chasm: a rift across the cave, its bottom the game's deadly fall (a square that darkens to black, its true floor
 *   far below), 6 to 9 deep, crossed by bridges of rock two squares wide where the ways in cross it; the far side of
 *   the rift, where no way in reaches, falls away with it. Sometimes a spire of rock stands up out of it.
 * - A sinkhole: a round pit 4.5 to 6 deep with a ledge round its rim, a ramp curling down its wall to a floor at the
 *   bottom with a pool, a light and a cache. Falling in hurts nothing; the ramp is the way back up.
 * - A vault: a cave whose roof rises in a dome 6 to 10 above its floor, with columns of rock, rock hanging from the
 *   roof, a ramp up its wall to a high shelf with a cache, and in half of them a shallow lake.
 *
 * Every way of a cavern can be walked by the game's monsters (a step of at most 0.45 between squares, slopes of at
 * most SLOPE a square), and every way in reaches every other and the cavern's special place on foot; a cavern that
 * would not is not used (make returns null).
 */
final class PitCaverns {
    static final String PREFIX = "cavern:";
    static final String CHASM = "chasm", SINKHOLE = "sinkhole", VAULT = "vault";
    static final String[] KINDS = {CHASM, SINKHOLE, VAULT};
    static final int N = Pit.PIECE;
    static final float FLOOR = -0.5f;
    /** The steepest a ramp is, a square along its middle. */
    static final float SLOPE = 0.33f;
    /** The least room under a roof, on a square that can be walked. */
    static final float ROOM = 2.1f;

    /** What a square of a cavern is. */
    static final byte ROCK = 0, GROUND = 1, DROP = 2, WATER = 3, RAMP = 4, SHELF = 5, BOTTOM = 6;

    static String name(String kind, long salt) {
        return PREFIX + kind + ":" + Long.toHexString(salt);
    }

    static boolean is(String name) {
        return name != null && name.startsWith(PREFIX);
    }

    static String kind(String name) {
        return name.split(":")[1];
    }

    // ------------------------------------------------------------------------------------------------ the game's tiles

    /** The game's chasm floor (a picture with darkenFloor) and water, as atlas and number; looked for once. */
    private static String[] chasmTile, waterTile;

    /** An atlas and picture number whose tile data has darkenFloor (the game's deadly fall); null if the game has none. */
    static String[] chasm() {
        if (chasmTile == null) chasmTile = find(true);
        return chasmTile.length == 0 ? null : chasmTile;
    }

    static String[] water() {
        if (waterTile == null) waterTile = find(false);
        return waterTile.length == 0 ? null : waterTile;
    }

    /** The first picture (by atlas name, then number) that is a chasm's floor, or plain water; t1's first when it has one. */
    private static String[] find(boolean darken) {
        Map<String, java.util.HashMap<String, TileData>> all = TileManager.instance == null ? null : TileManager.instance.tileData;
        if (all == null) return new String[0];
        List<String> atlases = new ArrayList<String>(all.keySet());
        java.util.Collections.sort(atlases);
        if (atlases.remove("t1")) atlases.add(0, "t1");
        for (String atlas : atlases) {
            List<Integer> numbers = new ArrayList<Integer>();
            for (String key : all.get(atlas).keySet()) {
                try {
                    numbers.add(Integer.parseInt(key));
                } catch (NumberFormatException notOne) {
                    // not a picture's number
                }
            }
            java.util.Collections.sort(numbers);
            for (int n : numbers) {
                TileData d = all.get(atlas).get(Integer.toString(n));
                // The game's chasm hurts (a fall's death); its water does not.
                if (d == null || d.isLava || !darken && d.hurts > 0) continue;
                if (darken ? d.darkenFloor && !d.isWater : d.isWater && !d.darkenFloor) return new String[] {atlas, Integer.toString(n)};
            }
        }
        return new String[0];
    }

    // ------------------------------------------------------------------------------------------------ making one

    /** The cavern named, for a slot with tile's ways out, in the band's stone; null if it can't be made well. */
    static Level make(String name, GenTile tile, Pit.Band band) {
        String[] p = name.split(":");
        PitCaverns c = new PitCaverns(p[1], Long.parseLong(p[2], 16), tile, band);
        return c.build() ? c.made : null;
    }

    /** What each cavern made was like, by its name, for the log and the test. */
    static final Map<String, String> FIGURES = new HashMap<String, String>();

    private final String kind;
    private final long salt;
    private final Random r;
    private final GenTile tile;
    private final Pit.Band band;
    Level made;

    private final byte[] what = new byte[N * N];
    private final boolean[] corridor = new boolean[N * N];
    private final int[] exitOf = new int[N * N];
    /** Per square, its four floor and four roof corners (NE, NW, SE, SW). */
    private final float[] fl = new float[N * N * 4], ce = new float[N * N * 4];
    private float cx, cy, r0;
    private final float[] amp = new float[2], phase = new float[2];
    /** The ways in: the side (0 top, 1 right, 2 bottom, 3 left). */
    private final List<Integer> exits = new ArrayList<Integer>();
    /** The cavern's special place (a cache's square), -1 for none. */
    private int specialX = -1, specialY = -1;
    private float specialZ;
    /** Kind's own figures. */
    private float depth, height;
    private int bridges;

    private PitCaverns(String kind, long salt, GenTile tile, Pit.Band band) {
        this.kind = kind;
        this.salt = salt;
        this.r = new Random(salt);
        this.tile = tile;
        this.band = band;
    }

    static int at(int x, int y) {
        return x + y * N;
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < N && y < N;
    }

    /** Smooth noise, 0 to 1, from the cavern's own salt. */
    private float noise(float x, float y, int s) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = lattice(x0, y0, s), b = lattice(x0 + 1, y0, s), c = lattice(x0, y0 + 1, s), d = lattice(x0 + 1, y0 + 1, s);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    private float lattice(int x, int y, int s) {
        long h = Dungeon.mix(salt, 9000 + s, x * 7919 + y * 104729);
        return ((h >>> 11) & 0xffffff) / (float) 0xffffff;
    }

    private float radius(float theta) {
        return r0 + amp[0] * (float) Math.sin(3 * theta + phase[0]) + amp[1] * (float) Math.sin(5 * theta + phase[1]);
    }

    private boolean build() {
        cx = N / 2f + (r.nextFloat() - 0.5f) * 1.2f;
        cy = N / 2f + (r.nextFloat() - 0.5f) * 1.2f;
        r0 = (VAULT.equals(kind) || SINKHOLE.equals(kind) ? 6.7f : 6.1f) + r.nextFloat() * 0.6f;
        amp[0] = 0.35f + r.nextFloat() * 0.35f;
        amp[1] = 0.2f + r.nextFloat() * 0.25f;
        phase[0] = r.nextFloat() * 6.2831855f;
        phase[1] = r.nextFloat() * 6.2831855f;
        if (tile.exitTop) exits.add(0);
        if (tile.exitRight) exits.add(1);
        if (tile.exitBottom) exits.add(2);
        if (tile.exitLeft) exits.add(3);
        java.util.Arrays.fill(exitOf, -1);
        // The cave: open within a wavy round wall, roughened by noise, never on the piece's edge.
        for (int y = 1; y < N - 1; y++) {
            for (int x = 1; x < N - 1; x++) {
                float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
                float d = (float) Math.hypot(dx, dy), th = (float) Math.atan2(dy, dx);
                if (d < radius(th) + 1.1f * (noise(x / 2.3f, y / 2.3f, 1) - 0.5f)) what[at(x, y)] = GROUND;
            }
        }
        // The ways in: three squares wide from the side's middle to the cave's middle.
        int mx = Math.round(cx - 0.5f), my = Math.round(cy - 0.5f);
        for (int e : exits) {
            for (int o = -1; o <= 1; o++) {
                int n = e == 0 ? my : e == 2 ? N - 1 - my : e == 1 ? N - 1 - mx : mx;
                for (int s = 0; s <= n; s++) {
                    int x = e == 1 ? N - 1 - s : e == 3 ? s : N / 2 + o, y = e == 0 ? s : e == 2 ? N - 1 - s : N / 2 + o;
                    if (!inside(x, y)) continue;
                    what[at(x, y)] = GROUND;
                    corridor[at(x, y)] = true;
                    if (exitOf[at(x, y)] < 0) exitOf[at(x, y)] = e * 4 + (o + 1);
                }
            }
        }
        // Plain heights first: a floor that rolls a little (flat by the sides, where it meets the next piece) and a roof
        // about three above it.
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int i = at(x, y);
                for (int c = 0; c < 4; c++) {
                    float vx = x + (c == 1 || c == 3 ? 1 : 0), vy = y + (c >= 2 ? 1 : 0);
                    fl[i * 4 + c] = baseFloor(vx, vy);
                    ce[i * 4 + c] = FLOOR + 3.0f + 0.7f * (noise(vx / 3f, vy / 3f, 3) - 0.5f);
                }
            }
        }
        boolean ok;
        if (CHASM.equals(kind)) ok = makeChasm();
        else if (SINKHOLE.equals(kind)) ok = makeSinkhole();
        else ok = makeVault();
        if (!ok) return false;
        // Room under every roof, and no roof below a floor.
        for (int i = 0; i < N * N; i++) {
            if (what[i] == ROCK) continue;
            float least = what[i] == DROP ? 0.5f : ROOM;
            for (int c = 0; c < 4; c++) {
                float f = what[i] == DROP ? fl[i * 4 + c] + depth : fl[i * 4 + c];   // a rift's roof is over its rim
                if (ce[i * 4 + c] < f + least) ce[i * 4 + c] = f + least;
            }
        }
        if (!walkedThrough()) return false;
        makeLevel();
        return true;
    }

    private float baseFloor(float vx, float vy) {
        float edge = Math.min(Math.min(vx, vy), Math.min(N - vx, N - vy));
        float blend = Math.max(0f, Math.min(1f, (edge - 2.5f) / 2.5f));
        return FLOOR + blend * 0.32f * (noise(vx / 3.2f, vy / 3.2f, 2) - 0.5f);
    }

    // ------------------------------------------------------------------------------------------------ the kinds

    /** A rift across the cave, deadly, crossed by bridges where the ways in cross it. */
    private boolean makeChasm() {
        if (PitCaverns.chasm() == null) return false;
        depth = 6f + r.nextFloat() * 3f;
        float theta = r.nextFloat() * 3.1415927f, off = (r.nextFloat() - 0.5f) * 2.6f, half = 1.35f + r.nextFloat() * 0.75f;
        float nx = -(float) Math.sin(theta), ny = (float) Math.cos(theta);
        int[] side = new int[4];
        for (int e = 0; e < 4; e++) side[e] = r.nextBoolean() ? 1 : -1;
        for (int y = 1; y < N - 1; y++) {
            for (int x = 1; x < N - 1; x++) {
                int i = at(x, y);
                if (what[i] != GROUND) continue;
                float px = x + 0.5f - cx, py = y + 0.5f - cy;
                float along = px * ny - py * nx, d = px * nx + py * ny - off;
                if (Math.abs(d) >= half + 0.9f * (noise(along / 2.5f, 0.5f, 4) - 0.5f)) continue;
                // A bridge: a way in crossing the rift keeps two of its three squares.
                if (corridor[i] && keptOnBridge(x, y, side)) {
                    bridges++;
                    continue;
                }
                what[i] = DROP;
            }
        }
        // Ground no way in reaches (beyond the rift) falls away with it.
        boolean[] reached = reach(false);
        for (int i = 0; i < N * N; i++) if (what[i] == GROUND && !reached[i]) what[i] = DROP;
        int drops = 0;
        for (int i = 0; i < N * N; i++) if (what[i] == DROP) drops++;
        if (drops < 10) return false;
        // A spire of rock standing up out of the rift, away from the bridges.
        if (r.nextFloat() < 0.6f) {
            List<Integer> can = new ArrayList<Integer>();
            for (int y = 2; y < N - 2; y++) {
                for (int x = 2; x < N - 2; x++) {
                    boolean all = true;
                    for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) if (what[at(x + dx, y + dy)] != DROP) all = false;
                    if (all) can.add(at(x, y));
                }
            }
            if (!can.isEmpty()) what[can.get(r.nextInt(can.size()))] = ROCK;
        }
        for (int i = 0; i < N * N; i++) {
            if (what[i] != DROP) continue;
            for (int c = 0; c < 4; c++) {
                fl[i * 4 + c] = FLOOR - depth;
                ce[i * 4 + c] += 1.0f;
            }
        }
        // A dim light down in the rift, so its walls are seen going down, and a crystal on its edge.
        float[] mid = middleOf(DROP);
        FIGURES.put(PREFIX + kind + ":" + Long.toHexString(salt), String.format(java.util.Locale.ROOT, "depth %.1f, %d bridge squares, %d squares of rift", depth, bridges, drops));
        lights.add(new float[] {mid[0], mid[1], FLOOR - depth * 0.45f, 0.75f, 7.5f});
        edgeCrystal();
        return true;
    }

    private boolean keptOnBridge(int x, int y, int[] side) {
        int code = exitOf[at(x, y)];
        if (code < 0) return true;
        int e = code / 4, o = code % 4 - 1;
        return o == 0 || o == side[e];
    }

    /** A round pit with a ledge round it and a ramp curling down its wall to a floor with a pool. */
    private boolean makeSinkhole() {
        float least = Float.MAX_VALUE;
        for (int q = 0; q < 72; q++) least = Math.min(least, wallAt(q * 6.2831855f / 72));
        float rb = Math.min(4f, least - 3.1f);
        if (rb < 2.2f) return false;
        float out = rb + 2.0f, rm = rb + 1f;
        depth = 4.5f + r.nextFloat() * 1.5f;
        float span = depth / SLOPE / rm;
        if (span > 4.8f) {
            span = 4.8f;
            depth = span * SLOPE * rm;
        }
        float a0 = r.nextFloat() * 6.2831855f;
        int turn = r.nextBoolean() ? 1 : -1;
        boolean pool = rb >= 2.4f;
        for (int y = 1; y < N - 1; y++) {
            for (int x = 1; x < N - 1; x++) {
                int i = at(x, y);
                if (what[i] != GROUND) continue;
                float d = (float) Math.hypot(x + 0.5f - cx, y + 0.5f - cy);
                if (d >= out) continue;
                if (d >= rb && rampAngle(x + 0.5f, y + 0.5f, a0, turn) <= span) {
                    what[i] = RAMP;
                    for (int c = 0; c < 4; c++) {
                        float vx = x + (c == 1 || c == 3 ? 1 : 0), vy = y + (c >= 2 ? 1 : 0);
                        float a = Math.max(0f, Math.min(span, rampAngle(vx, vy, a0, turn)));
                        fl[i * 4 + c] = FLOOR - depth * a / span;
                    }
                    continue;
                }
                what[i] = pool && d < rb - 1.0f ? WATER : BOTTOM;
                for (int c = 0; c < 4; c++) fl[i * 4 + c] = FLOOR - depth - (what[i] == WATER ? 0.15f : 0f);
            }
        }
        // The roof over the pit a little higher, rising to its middle.
        for (int i = 0; i < N * N; i++) {
            int x = i % N, y = i / N;
            float d = (float) Math.hypot(x + 0.5f - cx, y + 0.5f - cy);
            for (int c = 0; c < 4; c++) ce[i * 4 + c] += Math.max(0f, 1.2f * (1f - d / (out + 1.5f)));
        }
        // The cache at the bottom, by the pool, and the light over it.
        int best = -1;
        float bestD = -1;
        for (int i = 0; i < N * N; i++) {
            if (what[i] != BOTTOM) continue;
            int x = i % N, y = i / N;
            float d = (float) Math.hypot(x + 0.5f - cx, y + 0.5f - cy);
            if (d > bestD && d < rb - 0.4f) {
                bestD = d;
                best = i;
            }
        }
        if (best < 0) return false;
        specialX = best % N;
        specialY = best / N;
        specialZ = FLOOR - depth;
        lights.add(new float[] {cx, cy, FLOOR - depth + 1.8f, 0.9f, 6.5f});
        // and one where the ramp starts.
        float rx = cx + (float) Math.cos(a0) * rm, ry = cy + (float) Math.sin(a0) * rm;
        lights.add(new float[] {rx, ry, FLOOR + 1.6f, 0.6f, 4.5f});
        crystalAt(cx + (float) Math.cos(a0 + 3.1415927f) * (rb - 0.6f), cy + (float) Math.sin(a0 + 3.1415927f) * (rb - 0.6f), FLOOR - depth);
        FIGURES.put(PREFIX + kind + ":" + Long.toHexString(salt), String.format(java.util.Locale.ROOT, "depth %.1f, bottom %.1f across, ramp %.0f degrees, pool %b", depth, 2 * rb,
                Math.toDegrees(span), pool));
        return true;
    }

    /** How far round from a0, the way the ramp turns, a point is: 0 to 2 pi, a little before a0 counting as before it. */
    private float rampAngle(float x, float y, float a0, int turn) {
        float a = (float) Math.atan2(y - cy, x - cx);
        float d = turn * (a - a0);
        while (d < -0.6f) d += 6.2831855f;
        while (d >= 6.2831855f - 0.6f) d -= 6.2831855f;
        return d;
    }

    /** The distance from the cave's middle to its wall, going out at an angle. */
    private float wallAt(float theta) {
        float d = 0f;
        while (d < N) {
            int x = (int) Math.floor(cx + Math.cos(theta) * d), y = (int) Math.floor(cy + Math.sin(theta) * d);
            if (!inside(x, y) || what[at(x, y)] == ROCK) return d;
            d += 0.25f;
        }
        return d;
    }

    /** A tall cave: a domed roof, columns, hanging rock, a ramp to a high shelf, sometimes a lake. */
    private boolean makeVault() {
        height = 6f + r.nextFloat() * 4f;
        for (int i = 0; i < N * N; i++) {
            int x = i % N, y = i / N;
            for (int c = 0; c < 4; c++) {
                float vx = x + (c == 1 || c == 3 ? 1 : 0), vy = y + (c >= 2 ? 1 : 0);
                float dx = vx - cx, dy = vy - cy;
                float d = (float) Math.hypot(dx, dy), wall = radius((float) Math.atan2(dy, dx)) + 0.6f;
                float dome = (float) Math.pow(Math.max(0f, 1f - d / wall), 0.55f);
                ce[i * 4 + c] = FLOOR + 2.9f + height * dome + 0.8f * (noise(vx / 2.2f, vy / 2.2f, 5) - 0.5f);
            }
        }
        // The shelf: along the wall in the widest gap between the ways in, a ramp up to it, then a flat top.
        float shelfH = 2.2f + r.nextFloat() * 0.9f;
        float[] gap = widestGap();
        float rampLen = shelfH / SLOPE, flatLen = 3.2f, at = 5.2f;
        float rampSpan = rampLen / at, flatSpan = flatLen / at;
        boolean shelf = gap[1] - gap[0] >= rampSpan + flatSpan + 1.1f;
        if (shelf) {
            int turn = r.nextBoolean() ? 1 : -1;
            float a0 = turn > 0 ? gap[0] + 0.55f : gap[1] - 0.55f;
            for (int y = 1; y < N - 1; y++) {
                for (int x = 1; x < N - 1; x++) {
                    int i = at(x, y);
                    if (what[i] != GROUND || corridor[i]) continue;
                    float a = (float) Math.atan2(y + 0.5f - cy, x + 0.5f - cx);
                    float d = (float) Math.hypot(x + 0.5f - cx, y + 0.5f - cy);
                    if (d < wallAt(a) - 2.1f) continue;
                    float s = along(a, a0, turn);
                    if (s < 0 || s > rampSpan + flatSpan) continue;
                    what[i] = s <= rampSpan ? RAMP : SHELF;
                    for (int c = 0; c < 4; c++) {
                        float vx = x + (c == 1 || c == 3 ? 1 : 0), vy = y + (c >= 2 ? 1 : 0);
                        float sv = Math.max(0f, along((float) Math.atan2(vy - cy, vx - cx), a0, turn));
                        fl[i * 4 + c] = FLOOR + shelfH * Math.min(1f, sv / rampSpan);
                    }
                }
            }
            // The cache on the shelf: its square furthest along.
            float far = -1;
            for (int i = 0; i < N * N; i++) {
                if (what[i] != SHELF) continue;
                int x = i % N, y = i / N;
                float s = along((float) Math.atan2(y + 0.5f - cy, x + 0.5f - cx), a0, turn);
                boolean byWall = false;
                for (int[] dd : DIRS) if (inside(x + dd[0], y + dd[1]) && what[at(x + dd[0], y + dd[1])] == ROCK) byWall = true;
                if (byWall && s > far) {
                    far = s;
                    specialX = x;
                    specialY = y;
                }
            }
            specialZ = FLOOR + shelfH;
            if (specialX >= 0) lights.add(new float[] {specialX + 0.5f, specialY + 0.5f, FLOOR + shelfH + 1.5f, 0.7f, 4.5f});
        }
        // Columns of rock standing on the floor, apart, never in a way in nor beside the shelf.
        int columns = 2 + r.nextInt(4), stood = 0;
        for (int tries = 0; tries < 40 && stood < columns; tries++) {
            int x = 2 + r.nextInt(N - 4), y = 2 + r.nextInt(N - 4), i = at(x, y);
            if (what[i] != GROUND || corridor[i] || nearKind(x, y, RAMP) || nearKind(x, y, SHELF) || nearKind(x, y, ROCK)) continue;
            what[i] = ROCK;
            if (!walkedThrough()) {
                what[i] = GROUND;
                continue;
            }
            stood++;
        }
        // Rock hanging from the roof over a few squares of floor.
        int hanging = 3 + r.nextInt(5);
        for (int tries = 0; tries < 40 && hanging > 0; tries++) {
            int x = 2 + r.nextInt(N - 4), y = 2 + r.nextInt(N - 4), i = at(x, y);
            if (what[i] != GROUND || corridor[i]) continue;
            float drop = 1.5f + r.nextFloat() * 3f;
            for (int c = 0; c < 4; c++) ce[i * 4 + c] = Math.max(fl[i * 4 + c] + ROOM, ce[i * 4 + c] - drop);
            hanging--;
        }
        // A lake in half of them: shallow water where low noise lies, off the ways in and away from the shelf.
        boolean lake = r.nextFloat() < 0.5f && PitCaverns.water() != null;
        int wet = 0;
        if (lake) {
            float level = 0.36f + r.nextFloat() * 0.08f;
            for (int y = 2; y < N - 2; y++) {
                for (int x = 2; x < N - 2; x++) {
                    int i = at(x, y);
                    if (what[i] != GROUND || corridor[i] || nearKind(x, y, RAMP) || nearKind(x, y, SHELF)) continue;
                    if (noise(x / 3.6f, y / 3.6f, 6) >= level) continue;
                    what[i] = WATER;
                    for (int c = 0; c < 4; c++) fl[i * 4 + c] = FLOOR - 0.15f;
                    wet++;
                }
            }
        }
        // Light high in the dome, so its height is seen, and crystals on the floor.
        lights.add(new float[] {cx, cy, FLOOR + 2.9f + height * 0.7f, 0.65f, 10.5f});
        for (int q = 0; q < 2; q++) {
            float a = r.nextFloat() * 6.2831855f;
            crystalAt(cx + (float) Math.cos(a) * 3.2f, cy + (float) Math.sin(a) * 3.2f, FLOOR);
        }
        FIGURES.put(PREFIX + kind + ":" + Long.toHexString(salt), String.format(java.util.Locale.ROOT, "roof %.1f high, shelf %s, %d columns, lake of %d squares", height + 2.4f,
                shelf ? String.format(java.util.Locale.ROOT, "%.1f up", shelfH) : "none", stood, wet));
        return true;
    }

    private static float along(float a, float a0, int turn) {
        float d = turn * (a - a0);
        while (d < -3.1415927f) d += 6.2831855f;
        while (d > 3.1415927f) d -= 6.2831855f;
        return d;
    }

    /** The widest gap round the middle between the ways in (start, end angles, the end the larger). */
    private float[] widestGap() {
        List<Float> angles = new ArrayList<Float>();
        for (int e : exits) {
            float ex = e == 1 ? N : e == 3 ? 0 : N / 2f, ey = e == 0 ? 0 : e == 2 ? N : N / 2f;
            angles.add((float) Math.atan2(ey - cy, ex - cx));
        }
        if (angles.isEmpty()) return new float[] {0f, 6.2831855f};
        java.util.Collections.sort(angles);
        float bestA = 0, bestB = 0;
        for (int q = 0; q < angles.size(); q++) {
            float a = angles.get(q), b = q + 1 < angles.size() ? angles.get(q + 1) : angles.get(0) + 6.2831855f;
            if (b - a > bestB - bestA) {
                bestA = a;
                bestB = b;
            }
        }
        return new float[] {bestA, bestB};
    }

    static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private boolean nearKind(int x, int y, byte kind) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dy != 0) && inside(x + dx, y + dy) && what[at(x + dx, y + dy)] == kind) return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------ checks

    /** The squares reached on foot from the ways in (with or without the step rule). */
    private boolean[] reach(boolean steps) {
        boolean[] seen = new boolean[N * N];
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        for (int e : exits) {
            int x = e == 1 ? N - 1 : e == 3 ? 0 : N / 2, y = e == 0 ? 0 : e == 2 ? N - 1 : N / 2;
            if (walkable(at(x, y)) && !seen[at(x, y)]) {
                seen[at(x, y)] = true;
                todo.add(at(x, y));
            }
        }
        while (!todo.isEmpty()) {
            int i = todo.poll(), x = i % N, y = i / N;
            for (int d = 0; d < 4; d++) {
                int xx = x + DIRS[d][0], yy = y + DIRS[d][1];
                if (!inside(xx, yy)) continue;
                int j = at(xx, yy);
                if (seen[j] || !walkable(j)) continue;
                if (steps && !step(i, j, d)) continue;
                seen[j] = true;
                todo.add(j);
            }
        }
        return seen;
    }

    private boolean walkable(int i) {
        return what[i] != ROCK && what[i] != DROP;
    }

    /** Whether the shared side of squares i and j (j beside i, direction d) is a step of at most 0.45 at both ends. */
    private boolean step(int i, int j, int d) {
        // Corners: NE (0,0), NW (1,0), SE (0,1), SW (1,1). Going +x, i's NW and SW meet j's NE and SE; and so on.
        int[][] pairs = d == 0 ? new int[][] {{1, 0}, {3, 2}} : d == 1 ? new int[][] {{0, 1}, {2, 3}} : d == 2 ? new int[][] {{2, 0}, {3, 1}}
                : new int[][] {{0, 2}, {1, 3}};
        for (int[] p : pairs) if (Math.abs(fl[i * 4 + p[0]] - fl[j * 4 + p[1]]) > 0.45f) return false;
        return true;
    }

    /** Every way in reaches every other, and the special place, on foot and back. */
    private boolean walkedThrough() {
        boolean[] seen = reach(true);
        for (int e : exits) {
            int x = e == 1 ? N - 1 : e == 3 ? 0 : N / 2, y = e == 0 ? 0 : e == 2 ? N - 1 : N / 2;
            if (!seen[at(x, y)]) return false;
        }
        if (specialX >= 0 && !seen[at(specialX, specialY)]) return false;
        // A square that can be stood on and isn't reached is a pocket: one fallen into could not get out. The bottom
        // of a sinkhole is reached by its ramp, so that counts too.
        for (int i = 0; i < N * N; i++) if (walkable(i) && !seen[i]) return false;
        return true;
    }

    // ------------------------------------------------------------------------------------------------ the level

    /** Lights to put: x, y, z, share of the band's light, range. */
    private final List<float[]> lights = new ArrayList<float[]>();
    private final List<float[]> crystals = new ArrayList<float[]>();

    private void crystalAt(float x, float y, float ground) {
        int i = at((int) Math.floor(x), (int) Math.floor(y));
        if (!inside((int) Math.floor(x), (int) Math.floor(y)) || corridor[i] || what[i] == ROCK || what[i] == DROP || what[i] == WATER) return;
        crystals.add(new float[] {x, y, ground});
    }

    private void edgeCrystal() {
        for (int tries = 0; tries < 30; tries++) {
            int x = 2 + r.nextInt(N - 4), y = 2 + r.nextInt(N - 4), i = at(x, y);
            if (what[i] != GROUND || corridor[i] || !nearKind(x, y, DROP)) continue;
            crystalAt(x + 0.5f, y + 0.5f, FLOOR);
            lights.add(new float[] {x + 0.5f, y + 0.5f, FLOOR + 1.3f, 0.7f, 4.5f});
            return;
        }
    }

    private float[] middleOf(byte kind) {
        float sx = 0, sy = 0;
        int n = 0;
        for (int i = 0; i < N * N; i++) {
            if (what[i] != kind) continue;
            sx += i % N + 0.5f;
            sy += i / N + 0.5f;
            n++;
        }
        return n == 0 ? new float[] {cx, cy} : new float[] {sx / n, sy / n};
    }

    private void makeLevel() {
        made = Finishing.blank(N, N);
        String[] drop = PitCaverns.chasm(), wet = PitCaverns.water();
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int i = at(x, y);
                int pick = (int) ((Dungeon.mix(salt, 77, i) >>> 5) & 0x7fffffff);
                byte wallTex = pick % 4 == 0 ? band.wall2 : band.wall;
                if (what[i] == ROCK) {
                    Tile t = Tile.NewSolidTile();
                    t.wallTex = wallTex;
                    t.wallTexAtlas = band.atlasWall;
                    made.setTile(x, y, t);
                    continue;
                }
                Tile t = new Tile();
                float[] f = {fl[i * 4], fl[i * 4 + 1], fl[i * 4 + 2], fl[i * 4 + 3]};
                float[] c = {ce[i * 4], ce[i * 4 + 1], ce[i * 4 + 2], ce[i * 4 + 3]};
                Pit.setCorners(t, f, c);
                switch (what[i]) {
                    case DROP:
                        t.floorTex = (byte) Integer.parseInt(drop[1]);
                        t.floorTexAtlas = drop[0];
                        break;
                    case WATER:
                        t.floorTex = (byte) Integer.parseInt(wet[1]);
                        t.floorTexAtlas = wet[0];
                        break;
                    case RAMP:
                    case SHELF:
                        t.floorTex = band.path;
                        t.floorTexAtlas = band.atlasPath;
                        break;
                    default:
                        t.floorTex = band.floors[pick % band.floors.length];
                        t.floorTexAtlas = band.atlasFloor;
                }
                t.ceilTex = band.ceil;
                t.ceilTexAtlas = band.atlasCeil;
                t.wallTex = wallTex;
                t.wallTexAtlas = band.atlasWall;
                t.wallBottomTex = wallTex;
                t.wallBottomTexAtlas = band.atlasWall;
                made.setTile(x, y, t);
            }
        }
        for (float[] l : lights) {
            Color c = new Color(band.light.r * l[3] + 0.25f, band.light.g * l[3] + 0.22f, band.light.b * l[3] + 0.2f, 1f);
            made.entities.add(new Light(l[0], l[1], l[2], c, l[4], false, false));
        }
        for (float[] q : crystals) {
            Prefab crystal = new Prefab(band.propCategory, band.propName);
            crystal.x = q[0];
            crystal.y = q[1];
            crystal.z = q[2] + 0.5f;
            made.entities.add(crystal);
        }
        // The game's own furnishing: a few monsters about the cave, and its loot at the special place.
        if (specialX >= 0) made.editorMarkers.add(new EditorMarker(GenInfo.Markers.loot, specialX, specialY));
        int monsters = 1 + r.nextInt(2);
        for (int tries = 0; tries < 40 && monsters > 0; tries++) {
            int x = 2 + r.nextInt(N - 4), y = 2 + r.nextInt(N - 4), i = at(x, y);
            if (what[i] != GROUND && what[i] != BOTTOM || corridor[i] || x == specialX && y == specialY) continue;
            made.editorMarkers.add(new EditorMarker(GenInfo.Markers.monster, x, y));
            monsters--;
        }
    }

    /** The lowest floor and highest roof of a made cavern, in its own heights, as Pit measures the game's pieces. */
    static float[] extent(Level piece) {
        float least = Float.MAX_VALUE, most = -Float.MAX_VALUE;
        for (Tile t : piece.tiles) {
            if (t == null || t.blockMotion || t.renderSolid) continue;
            TileData data = TileManager.instance.getDataForTile(t);
            float drop = data != null && data.isWater ? 0.45f : 0f;
            least = Math.min(least, t.floorHeight + Math.min(Math.min(t.slopeNE, t.slopeNW), Math.min(t.slopeSE, t.slopeSW)) - drop);
            most = Math.max(most, t.ceilHeight + Math.max(Math.max(t.ceilSlopeNE, t.ceilSlopeNW), Math.max(t.ceilSlopeSE, t.ceilSlopeSW)));
        }
        return new float[] {least, most};
    }
}
