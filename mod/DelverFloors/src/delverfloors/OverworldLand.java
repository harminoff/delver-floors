package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.gfx.drawables.DrawableMesh;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * Makes the outdoor level (Overworld) from its seed, so that what is on it seems put there for a reason:
 *
 *  1. Heights: hills from noise, highlands where a second noise is high, a rim of hills at the edge, marsh where the land
 *     is low and wet, every corner shared by the four squares round it and no corner much steeper than the next.
 *  2. The town where the land is flat, near water, near the middle (scored over every place).
 *  3. The entrances by how far they are to walk from the town: one in each of four rings, the nearer the easier, each on
 *     raised ground where it can be seen. Three ruins, each where its builders would have put it: a watchtower on the
 *     highest hilltop, a chapel by the water, a farmstead on flat meadow.
 *  4. Land by height, wetness and a blight: water, shore, meadow, forest, marsh, highland, ash. The borders are wavy
 *     (the lookups are moved by noise) and dithered.
 *  5. Roads from the town to each entrance, nearest first, each over the land's easiest way and along the roads before it
 *     where it can; old overgrown tracks to the ruins.
 *  6. Trees, rocks, bushes, logs and bones by the land they grow on, thinning by roads and the town; then the game's own
 *     grass and mist, kept off roads, the town and stone.
 *
 * The ways of doing it come from writing on map making (Red Blob Games on noise and biomes, Martin O'Leary on scoring
 * town sites, least-cost roads with slope squared); the numbers are our own.
 */
final class OverworldLand {
    static final byte WATER = 0, SHORE = 1, MEADOW = 2, FOREST = 3, MARSH = 4, HIGH = 5, ASH = 6, ROAD = 7, TOWN = 8, BUILT = 9;
    /** The game's picture for open sky: as a square's wall picture, nothing is drawn towards that square from above. */
    static final byte SKY_WALL = 36;
    static final String[] NAMES = {"water", "shore", "meadow", "forest", "marsh", "highland", "ash", "road", "town", "built"};

    /** The four kinds behind the entrances, nearest ring first: style, name, floors. */
    private static final String[][] KINDS = {{"game", "The Old Cellars", "0"}, {Settings.MAZE, "The Sunken Maze", "3"}, {Settings.PIT, "The Shaft", "4"}, {Settings.DUNGEON, "The Deep Halls", "3"}};
    /** How far along the walk from the town each ring is, as a share of the farthest. */
    private static final float[] RINGS = {0.30f, 0.48f, 0.66f, 0.84f};
    /** How far a water square lies below the waterline, so its banks stand a little above it. */
    static final float SINK = 0.15f;

    final int N = Overworld.SIZE, EDGE = Overworld.EDGE;
    final Overworld o;
    final long seed;
    final Random dice;
    float[] corner;
    byte[] biome;
    /** A building, a rock or a solid thing: no road, tree or prop on it. */
    boolean[] blocked;
    /** No grass or clutter of the game's decoration. */
    boolean[] clean;
    /** Made flat for the town, an entrance or a ruin: plain ground, never highland, ash or marsh. */
    boolean[] settled;
    int[] waterDist;
    /** How far a square is raised above its corners: the tops of the crags, with cliffs round them. */
    float[] lift;
    /** The river: flat water at the bottom of its bed, with cliffs where it cuts through high ground. */
    boolean[] river;
    float lowest;
    Level level;
    int townX, townY;
    float townGround;
    /** Each ruin: x, y, kind (0 watchtower, 1 chapel, 2 farmstead). */
    final List<int[]> ruins = new ArrayList<int[]>();
    int roadSquares, trackSquares, rocks, bushes, props, riverSquares, fords, bridges, cragSquares;
    final int[] biomeCount = new int[NAMES.length];

    OverworldLand(Overworld o) {
        this.o = o;
        this.seed = o.seed;
        this.dice = new Random(Dungeon.mix(seed, 71, 3));
    }

    // ---- noise and the grid

    private float hash(int x, int y, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + y * 0x165667B19E3779F9L + salt * 0x27D4EB2F165667C5L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    /** Smooth noise from -1 to 1. */
    float noise(float x, float y, int salt) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        float a = hash(x0, y0, salt) * 2f - 1f, b = hash(x0 + 1, y0, salt) * 2f - 1f, c = hash(x0, y0 + 1, salt) * 2f - 1f, d = hash(x0 + 1, y0 + 1, salt) * 2f - 1f;
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    /** A number from 0 to 1 for a square, the same every time. */
    float roll(int x, int y, int salt) {
        return hash(x, y, salt + 1000);
    }

    int at(int cx, int cy) {
        return cx + cy * (N + 1);
    }

    int sq(int x, int y) {
        return x + y * N;
    }

    boolean inside(int x, int y, int margin) {
        return x >= EDGE + margin && y >= EDGE + margin && x < N - EDGE - margin && y < N - EDGE - margin;
    }

    float low(int x, int y) {
        if (river != null && river[sq(x, y)]) return Overworld.WATER;
        return Math.min(Math.min(corner[at(x, y)], corner[at(x + 1, y)]), Math.min(corner[at(x, y + 1)], corner[at(x + 1, y + 1)])) + raise(x, y);
    }

    float high(int x, int y) {
        if (river != null && river[sq(x, y)]) return Overworld.WATER;
        return Math.max(Math.max(corner[at(x, y)], corner[at(x + 1, y)]), Math.max(corner[at(x, y + 1)], corner[at(x + 1, y + 1)])) + raise(x, y);
    }

    float mean(int x, int y) {
        if (river != null && river[sq(x, y)]) return Overworld.WATER;
        return (corner[at(x, y)] + corner[at(x + 1, y)] + corner[at(x, y + 1)] + corner[at(x + 1, y + 1)]) * 0.25f + raise(x, y);
    }

    private float raise(int x, int y) {
        return lift == null || x < 0 || y < 0 || x >= N || y >= N ? 0f : lift[sq(x, y)];
    }

    /**
     * Water: the river, and low ground with three of its four corners at the waterline (land below the water was raised
     * to it, so a lake's bed is flat there; a square with only one corner up is still the lake, not a strip of sand).
     */
    boolean wet(int x, int y) {
        if (river != null && river[sq(x, y)]) return true;
        float line = Overworld.WATER + 0.02f - raise(x, y);
        int under = (corner[at(x, y)] <= line ? 1 : 0) + (corner[at(x + 1, y)] <= line ? 1 : 0) + (corner[at(x, y + 1)] <= line ? 1 : 0) + (corner[at(x + 1, y + 1)] <= line ? 1 : 0);
        return under >= 3;
    }

    /** Whether a body can go straight from one square to the next: not up or down a cliff. */
    boolean sameStep(int a, int b) {
        return Math.abs(lift[a] - lift[b]) < 0.01f;
    }

    /** Whether the squares round (x, y) as far as r are all of one height (no crag) and dry of the river. */
    private boolean even(int x, int y, int r) {
        for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
            if (!inside(x + dx, y + dy, 0)) return false;
            int i = sq(x + dx, y + dy);
            if (lift[i] != 0f || river[i]) return false;
        }
        return true;
    }

    // ---- making

    void make() {
        corner = new float[(N + 1) * (N + 1)];
        biome = new byte[N * N];
        blocked = new boolean[N * N];
        clean = new boolean[N * N];
        settled = new boolean[N * N];
        lift = new float[N * N];
        river = new boolean[N * N];
        heights();
        ease();
        crags();
        river();
        waterDistances();
        pickTown();
        ease();
        float[] walk = walkFrom(townX, townY);
        pickEntrances(walk);
        pickRuins(walk);
        ease();
        lowest = Float.MAX_VALUE;
        for (int i = 0; i < corner.length; i++) {
            if (corner[i] < Overworld.WATER) corner[i] = Overworld.WATER;
            lowest = Math.min(lowest, corner[i]);
        }
        waterDistances();
        biomes();

        level = Finishing.blank(N, N);
        level.levelName = Overworld.NAME;
        level.theme = "DUNGEON";
        o.level = level;
        tiles();
        OverworldTown town = new OverworldTown(this);
        town.build();
        o.town = town;
        entranceRocks();
        for (int[] r : ruins) ruin(r);
        roads();
        plants();
        o.creatures = new OverworldCreatures(this);
        o.creatures.place(walk);
        // The elder's chain begins with the lairs nearest the town, so it is written again now they are in.
        Trigger elder = OverworldQuests.elder(level);
        if (elder != null) elder.triggerValue = OverworldQuests.begin(o);
        // The town's notice board, the hermit's camp and the gathering grounds, and the board's first notices.
        OverworldBoard.build(this, walk);
        decorate();

        level.skybox = new DrawableMesh("meshes/sky.obj", "sky.png");
        level.skyLightColor = new Color(0.62f, 0.66f, 0.85f, 1f);
        level.fogColor.set(0.30f, 0.09f, 0.22f, 1f);   // the sky's colour low down, so the far land fades into it
        level.fogStart = 14f;
        level.fogEnd = 58f;
        level.viewDistance = 60f;
        level.ambientSound = "env_outdoor.mp3";
        level.spawnMonsters = false;   // the game's spawner would bring the level's theme (people) out of nowhere
        level.needsSaving = true;
        level.makeStairsDown = false;
        for (int i = 0; i < biome.length; i++) if (level.tiles[i] != null && !level.tiles[i].renderSolid) biomeCount[biome[i]]++;
    }

    /** 1. Hills, highlands, a rim at the edge, marsh in the low wet places. */
    private void heights() {
        for (int cy = 0; cy <= N; cy++) {
            for (int cx = 0; cx <= N; cx++) {
                float e = 2.4f * noise(cx / 34f, cy / 34f, 1) + 0.8f * noise(cx / 13f, cy / 13f, 2) + 0.1f * noise(cx / 3f, cy / 3f, 3);
                float m = noise(cx / 46f, cy / 46f, 4);
                if (m > 0.15f) e += (m - 0.15f) * 7f;
                int d = Math.min(Math.min(cx, cy), Math.min(N - cx, N - cy));
                // Mountains round the edge, as the tutorial's valley is walled by its cliffs: the land rises to them over
                // 24 squares, with crags of their own, so the far view is of peaks, not the edge of the map.
                if (d < 26) e += (float) Math.pow((26 - d) / 26f, 1.3) * 15f * (0.75f + 0.25f * noise(cx / 11f, cy / 11f, 9));
                e = Math.min(e, Overworld.WATER + Overworld.SKY - 1.6f);
                float wetness = noise(cx / 40f, cy / 40f, 5);
                if (wetness > 0.3f && e < 0.6f) e = Math.min(e, Overworld.WATER + 0.25f + 0.55f * noise(cx / 4f, cy / 4f, 8));
                corner[at(cx, cy)] = e;
            }
        }
    }

    /** Raises every corner until none is more than STEEP below the one beside it (and 1.41 times that cornerwise). */
    private void ease() {
        float steep = Overworld.STEEP;
        boolean changed = true;
        for (int pass = 0; changed && pass < 400; pass++) {
            changed = false;
            for (int n = 0; n < 2; n++) {
                for (int j = 0; j <= N; j++) {
                    for (int i = 0; i <= N; i++) {
                        int cx = n == 0 ? i : N - i, cy = n == 0 ? j : N - j;
                        float h = corner[at(cx, cy)];
                        for (int dy = -1; dy <= 1; dy++) {
                            for (int dx = -1; dx <= 1; dx++) {
                                if (dx == 0 && dy == 0 || cx + dx < 0 || cy + dy < 0 || cx + dx > N || cy + dy > N) continue;
                                float least = corner[at(cx + dx, cy + dy)] - (dx != 0 && dy != 0 ? steep * 1.41f : steep);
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

    /** Makes the ground flat from (x - r, y - r) to (x + r, y + r), at its highest corner there (never under water); returns that height. */
    float flatten(int x, int y, int r, boolean wholeOrHalf) {
        float top = Overworld.WATER + 0.6f;
        for (int cy = y - r; cy <= y + r + 1; cy++) for (int cx = x - r; cx <= x + r + 1; cx++) top = Math.max(top, corner[at(cx, cy)]);
        // Walls are drawn a picture a unit high from heights a half above a whole number, so a building's ground is put there.
        if (wholeOrHalf) top = (float) Math.ceil(top - 0.5f) + 0.5f;
        for (int cy = y - r; cy <= y + r + 1; cy++) for (int cx = x - r; cx <= x + r + 1; cx++) corner[at(cx, cy)] = top;
        for (int sy = y - r; sy <= y + r; sy++) for (int sx = x - r; sx <= x + r; sx++) lift[sq(sx, sy)] = 0f;
        for (int sy = y - r - 3; sy <= y + r + 3; sy++) for (int sx = x - r - 3; sx <= x + r + 3; sx++) if (sx >= 0 && sy >= 0 && sx < N && sy < N) settled[sq(sx, sy)] = true;
        return top;
    }

    /** How many squares each square is from water, up to 40. */
    private void waterDistances() {
        waterDist = new int[N * N];
        Arrays.fill(waterDist, 40);
        ArrayDeque<Integer> open = new ArrayDeque<Integer>();
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) if (wet(x, y)) {
            waterDist[sq(x, y)] = 0;
            open.add(sq(x, y));
        }
        while (!open.isEmpty()) {
            int i = open.poll(), x = i % N, y = i / N, d = waterDist[i] + 1;
            if (d >= 40) continue;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (nx < 0 || ny < 0 || nx >= N || ny >= N || waterDist[sq(nx, ny)] <= d) continue;
                waterDist[sq(nx, ny)] = d;
                open.add(sq(nx, ny));
            }
        }
    }

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DY = {0, 0, 1, -1, 1, -1, 1, -1};

    /** 2. The town: the flattest place near the middle, near water but not at it, scored over every place. */
    private void pickTown() {
        int mid = N / 2;
        float best = -Float.MAX_VALUE;
        townX = mid;
        townY = mid;
        for (int y = mid - 32; y <= mid + 32; y += 2) {
            for (int x = mid - 32; x <= mid + 32; x += 2) {
                float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                boolean bad = false;
                for (int cy = y - 14; cy <= y + 15 && !bad; cy += 2) {
                    for (int cx = x - 14; cx <= x + 15; cx += 2) {
                        float h = corner[at(cx, cy)];
                        lo = Math.min(lo, h);
                        hi = Math.max(hi, h);
                        if (h <= Overworld.WATER + 0.1f) bad = true;
                    }
                }
                if (bad || !even(x, y, 16)) continue;
                int wd = waterDist[sq(x, y)];
                float centre = (float) Math.hypot(x - mid, y - mid);
                float score = -2f * (hi - lo) + 2f * (float) Math.exp(-wd / 12f) - (wd < 16 ? 2f : 0f) - centre / 30f + 0.3f * roll(x, y, 1);
                if (score > best) {
                    best = score;
                    townX = x;
                    townY = y;
                }
            }
        }
        townGround = flatten(townX, townY, 15, true);
        o.startX = townX + 0.5f;
        o.startY = townY + 6.5f;
    }

    /** How hard each square is to walk to from (x, y): steps lengthened by slope squared, water many times over. */
    private float[] walkFrom(int x0, int y0) {
        float[] cost = new float[N * N];
        Arrays.fill(cost, Float.MAX_VALUE);
        PriorityQueue<float[]> open = new PriorityQueue<float[]>(1024, (a, b) -> Float.compare(a[0], b[0]));
        cost[sq(x0, y0)] = 0f;
        open.add(new float[] {0f, sq(x0, y0)});
        while (!open.isEmpty()) {
            float[] top = open.poll();
            int i = (int) top[1];
            if (top[0] > cost[i]) continue;
            int x = i % N, y = i / N;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (!inside(nx, ny, 0) || !sameStep(i, sq(nx, ny))) continue;
                if (k >= 4 && (!sameStep(i, sq(nx, y)) || !sameStep(i, sq(x, ny)))) continue;
                float len = k < 4 ? 1f : 1.414f, dh = Math.abs(mean(nx, ny) - mean(x, y)) / len;
                float step = len * (1f + 16f * dh * dh) * (wet(nx, ny) ? 25f : 1f);
                float c = top[0] + step;
                if (c < cost[sq(nx, ny)]) {
                    cost[sq(nx, ny)] = c;
                    open.add(new float[] {c, sq(nx, ny)});
                }
            }
        }
        return cost;
    }

    /** How much a square stands over the land round it. */
    private float prominence(int x, int y, int r) {
        float sum = 0f;
        int n = 0;
        for (int dy = -r; dy <= r; dy += 2) for (int dx = -r; dx <= r; dx += 2) {
            if (!inside(x + dx, y + dy, 0)) continue;
            sum += mean(x + dx, y + dy);
            n++;
        }
        return n == 0 ? 0f : mean(x, y) - sum / n;
    }

    private boolean farFrom(int x, int y, float apart) {
        if (Math.hypot(x - townX, y - townY) < Math.max(apart, 26f)) return false;
        for (Overworld.Entrance e : o.entrances) if (Math.hypot(x - e.x, y - e.y) < apart) return false;
        for (int[] r : ruins) if (Math.hypot(x - r[0], y - r[1]) < apart) return false;
        return true;
    }

    /** 3. One entrance in each ring of walking distance from the town, on raised ground. */
    private void pickEntrances(float[] walk) {
        float most = 0f;
        for (int y = 14; y < N - 14; y++) for (int x = 14; x < N - 14; x++) if (walk[sq(x, y)] < Float.MAX_VALUE && !wet(x, y)) most = Math.max(most, walk[sq(x, y)]);
        int[] items = OverworldQuests.shuffled(seed, KINDS.length);
        for (int i = 0; i < KINDS.length; i++) {
            int bx = -1, by = -1;
            for (int relax = 0; relax < 4 && bx < 0; relax++) {
                float tolerance = (0.06f + 0.05f * relax) * most, apart = 32f - 6f * relax, best = -Float.MAX_VALUE;
                for (int y = 14; y < N - 14; y++) {
                    for (int x = 14; x < N - 14; x++) {
                        float d = walk[sq(x, y)];
                        if (Math.abs(d - RINGS[i] * most) > tolerance || wet(x, y) || waterDist[sq(x, y)] < 3 || !farFrom(x, y, apart) || !even(x, y, 6)) continue;
                        float score = prominence(x, y, 8) + 0.6f * roll(x, y, 2 + i);
                        if (score > best) {
                            best = score;
                            bx = x;
                            by = y;
                        }
                    }
                }
            }
            if (bx < 0) continue;
            Overworld.Entrance e = new Overworld.Entrance();
            e.x = bx;
            e.y = by;
            e.ground = flatten(bx, by, 5, false);
            e.name = KINDS[i][1];
            e.kind = KINDS[i][0];
            e.ring = i;
            long s = Dungeon.mix(seed, 500 + i, 0) % 1000000L;
            e.key = Overworld.KEY + KINDS[i][0] + ("game".equals(KINDS[i][0]) ? "" : "-" + KINDS[i][2]) + "-" + s + "-" + items[i];
            o.entrances.add(e);
        }
    }

    /** 3. The ruins, each where it would have been built. */
    private void pickRuins(float[] walk) {
        for (int kind = 0; kind < 3; kind++) {
            int bx = -1, by = -1;
            float best = -Float.MAX_VALUE;
            for (int y = 16; y < N - 16; y++) {
                for (int x = 16; x < N - 16; x++) {
                    if (wet(x, y) || !farFrom(x, y, 24f) || walk[sq(x, y)] == Float.MAX_VALUE || !even(x, y, 5)) continue;
                    int wd = waterDist[sq(x, y)];
                    float score;
                    if (kind == 0) score = mean(x, y) + 1.5f * prominence(x, y, 10);                                  // a watchtower: the highest hilltop
                    else if (kind == 1) score = wd < 4 || wd > 9 ? -Float.MAX_VALUE : -Math.abs(wd - 6) * 0.3f - (high(x, y) - low(x, y)) * 3f;   // a chapel by the water
                    else {                                                                                             // a farmstead: flat, open ground
                        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                        for (int dy = -4; dy <= 4; dy += 2) for (int dx = -4; dx <= 4; dx += 2) {
                            lo = Math.min(lo, mean(x + dx, y + dy));
                            hi = Math.max(hi, mean(x + dx, y + dy));
                        }
                        score = -(hi - lo) * 2f - (wd < 5 ? 2f : 0f) - Math.abs((float) Math.hypot(x - townX, y - townY) - 36f) / 12f;
                    }
                    score += 0.5f * roll(x, y, 20 + kind);
                    if (score > best) {
                        best = score;
                        bx = x;
                        by = y;
                    }
                }
            }
            if (bx < 0) continue;
            flatten(bx, by, 4, true);
            ruins.add(new int[] {bx, by, kind});
        }
    }

    /** 4. The land each square is, by its height, wetness and the blight. */
    private void biomes() {
        int mid = N / 2;
        // Highland is the highest fifth of the land, whatever the seed's heights.
        float[] all = new float[N * N];
        int n = 0;
        for (int y = EDGE; y < N - EDGE; y++) for (int x = EDGE; x < N - EDGE; x++) if (!wet(x, y)) all[n++] = mean(x, y);
        Arrays.sort(all, 0, n);
        float highland = n == 0 ? 3f : all[(int) (n * 0.8f)];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float wx = x + 4f * noise(x / 9f, y / 9f, 11), wy = y + 4f * noise(x / 9f, y / 9f, 12);
                float h = mean(x, y), steep = high(x, y) - low(x, y);
                int wd = waterDist[sq(x, y)];
                float moist = 0.8f * noise(wx / 40f, wy / 40f, 5) + 0.8f * (float) Math.exp(-wd / 6f) + 0.1f * roll(x, y, 3);
                float blight = noise(wx / 52f, wy / 52f, 6) + 0.06f * roll(x, y, 4);
                float wood = noise(wx / 24f, wy / 24f, 13) + 0.45f * moist + 0.08f * roll(x, y, 5);
                byte b;
                if (wet(x, y)) b = WATER;
                else if (wd <= 2 && h < Overworld.WATER + 0.9f) b = SHORE;
                else if (settled[sq(x, y)]) b = wood > 0.3f ? FOREST : MEADOW;
                else if (blight > 0.5f && Math.hypot(x - townX, y - townY) > 38 && Math.hypot(x - mid, y - mid) > 20) b = ASH;
                else if (h > highland || steep > 0.38f) b = HIGH;
                else if (moist > 0.75f && h < 0.7f) b = MARSH;
                else if (wood > 0.3f) b = FOREST;
                else b = MEADOW;
                biome[sq(x, y)] = b;
            }
        }
    }

    /**
     * Crags: where a noise is high, the land stands up in flat-topped blocks with cliffs round them, one or two steps of
     * 1.6 (the player climbs 0.5), as the tutorial's valley has ledges and walls. Not near the middle (where the town
     * goes) or the mountains at the edge, and lone squares are evened out with the ones round them.
     */
    private void crags() {
        int mid = N / 2;
        float[] want = new float[N * N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (!inside(x, y, 4)) continue;
                int d = Math.min(Math.min(x, y), Math.min(N - 1 - x, N - 1 - y));
                float away = (float) Math.hypot(x - mid, y - mid);
                float p = noise(x / 22f, y / 22f, 90) + 0.35f * noise(x / 7f, y / 7f, 91) - (away < 44 ? (44 - away) / 20f : 0f) - (d < 28 ? (28 - d) / 10f : 0f);
                want[sq(x, y)] = p > 0.62f ? 3.2f : p > 0.36f ? 1.6f : 0f;
                if (mean(x, y) < Overworld.WATER + 0.3f) want[sq(x, y)] = 0f;
            }
        }
        for (int y = 1; y < N - 1; y++) {
            for (int x = 1; x < N - 1; x++) {
                float v = want[sq(x, y)];
                int same = 0;
                for (int k = 0; k < 8; k++) if (want[sq(x + DX[k], y + DY[k])] == v) same++;
                lift[sq(x, y)] = same >= 3 ? v : want[sq(x + 1, y)] == want[sq(x - 1, y)] ? want[sq(x + 1, y)] : want[sq(x, y + 1)];
                if (lift[sq(x, y)] > 0f) cragSquares++;
            }
        }
    }

    /**
     * The river: from one side of the map to the other, along the lowest ground (the cheapest way where low land is cheap,
     * a noise making it wind), two or three squares wide. Where the land beside it is low its banks slope down to it and it
     * can be waded (a ford); where it is high it runs in a gorge between cliffs, crossed by the roads on the game's wooden
     * bridges, as the tutorial's chasm is.
     */
    private void river() {
        double turn = dice.nextDouble() * Math.PI * 2;
        int ring = N / 2 - EDGE - 2;
        int sx = Math.round(N / 2f + (float) Math.cos(turn) * ring), sy = Math.round(N / 2f + (float) Math.sin(turn) * ring);
        double back = turn + Math.PI + (dice.nextDouble() - 0.5) * 1.2;
        int ex = Math.round(N / 2f + (float) Math.cos(back) * ring), ey = Math.round(N / 2f + (float) Math.sin(back) * ring);
        sx = Math.max(EDGE + 1, Math.min(N - EDGE - 2, sx));
        sy = Math.max(EDGE + 1, Math.min(N - EDGE - 2, sy));
        ex = Math.max(EDGE + 1, Math.min(N - EDGE - 2, ex));
        ey = Math.max(EDGE + 1, Math.min(N - EDGE - 2, ey));
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (float c : corner) {
            lo = Math.min(lo, c);
            hi = Math.max(hi, c);
        }
        float[] cost = new float[N * N];
        int[] from = new int[N * N];
        Arrays.fill(cost, Float.MAX_VALUE);
        PriorityQueue<float[]> open = new PriorityQueue<float[]>(1024, (a, b) -> Float.compare(a[0], b[0]));
        cost[sq(sx, sy)] = 0f;
        from[sq(sx, sy)] = -1;
        open.add(new float[] {0f, sq(sx, sy)});
        int end = sq(ex, ey);
        while (!open.isEmpty()) {
            float[] top = open.poll();
            int i = (int) top[1];
            if (i == end) break;
            if (top[0] > cost[i]) continue;
            int x = i % N, y = i / N;
            for (int k = 0; k < 4; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (!inside(nx, ny, 1)) continue;
                float h = (mean(nx, ny) - lo) / Math.max(1f, hi - lo);
                float step = 1f + 9f * h * h + 2.4f * (noise(nx / 12f, ny / 12f, 92) + 1f) + 3f * lift[sq(nx, ny)];
                float c = cost[i] + step;
                if (c < cost[sq(nx, ny)]) {
                    cost[sq(nx, ny)] = c;
                    from[sq(nx, ny)] = i;
                    open.add(new float[] {c, sq(nx, ny)});
                }
            }
        }
        if (cost[end] == Float.MAX_VALUE) return;
        // The bed, by the land as it was: a ford where the land beside it is low, a gorge where it is high.
        List<Integer> bed = new ArrayList<Integer>();
        for (int i = end; i >= 0; i = from[i]) {
            int x = i % N, y = i / N;
            float wide = 1.0f + 0.7f * (noise(x / 15f, y / 15f, 95) + 1f) / 2f;
            int r = (int) Math.ceil(wide);
            for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
                if (dx * dx + dy * dy > wide * wide || !inside(x + dx, y + dy, 1) || river[sq(x + dx, y + dy)]) continue;
                river[sq(x + dx, y + dy)] = true;
                bed.add(sq(x + dx, y + dy));
            }
        }
        riverSquares = bed.size();
        int[] fromFord = new int[N * N];
        Arrays.fill(fromFord, 99);
        ArrayDeque<Integer> wave = new ArrayDeque<Integer>();
        for (int i : bed) {
            int x = i % N, y = i / N;
            lift[i] = 0f;
            float bank = Math.max(Math.max(corner[at(x, y)], corner[at(x + 1, y)]), Math.max(corner[at(x, y + 1)], corner[at(x + 1, y + 1)]));
            if (bank < Overworld.WATER + 1.4f) {
                fromFord[i] = 0;
                wave.add(i);
                fords++;
            }
        }
        // Banks of a ford slope down to the water, 0.38 a square, no cliff to climb.
        while (!wave.isEmpty()) {
            int i = wave.poll(), x = i % N, y = i / N, d = fromFord[i] + 1;
            if (d > 5) continue;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (!inside(nx, ny, 0) || fromFord[sq(nx, ny)] <= d || river[sq(nx, ny)]) continue;
                fromFord[sq(nx, ny)] = d;
                lift[sq(nx, ny)] = 0f;
                wave.add(sq(nx, ny));
            }
        }
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
            int f = fromFord[sq(x, y)];
            if (f == 99) continue;
            float most = Overworld.WATER - 0.05f + 0.38f * f;
            for (int cy = y; cy <= y + 1; cy++) for (int cx = x; cx <= x + 1; cx++) corner[at(cx, cy)] = Math.min(corner[at(cx, cy)], most);
        }
        // No crag stands in the river or on its near banks.
        for (int i : bed) {
            int x = i % N, y = i / N;
            for (int k = 0; k < 8; k++) if (inside(x + DX[k], y + DY[k], 0)) lift[sq(x + DX[k], y + DY[k])] = 0f;
        }
    }

    /** Where a way crosses water: the game's wooden bridge pieces, each a square long, rising evenly from one bank to the other. */
    private void bridge(List<Integer> path) {
        for (int k = 1; k < path.size() - 1; k++) {
            int i = path.get(k);
            if (!wet(i % N, i / N)) continue;
            int k1 = k;
            while (k1 + 1 < path.size() && wet(path.get(k1 + 1) % N, path.get(k1 + 1) / N)) k1++;
            if (k1 + 1 >= path.size()) break;
            int before = path.get(k - 1), after = path.get(k1 + 1);
            float h0 = level.tiles[before].getFloorHeight(before % N + 0.5f, before / N + 0.5f), h1 = level.tiles[after].getFloorHeight(after % N + 0.5f, after / N + 0.5f);
            int run = k1 - k + 1;
            for (int j = k; j <= k1; j++) {
                int s = path.get(j), x = s % N, y = s / N, p = path.get(j - 1);
                float deck = h0 + (h1 - h0) * (j - k + 1) / (run + 1f);
                boolean alongX = x != p % N;
                Model m = new Model("meshes/wood-bridge.obj", "textures/Sewer/meshes.png");
                m.x = x + 0.5f;
                m.y = y + 0.5f;
                m.z = deck + 0.35f;
                m.rotation.z = alongX ? 90f : 0f;
                m.isSolid = true;
                m.isDynamic = false;
                m.collision.set(0.5f, 0.5f, 0.1f);
                level.static_entities.add(m);
                clean[s] = true;
                bridges++;
            }
            k = k1;
        }
    }

    /** The ground of every square under the open sky, its picture by its land. */
    private void tiles() {
        // The edge of the map: solid rock, so the cliff it shows above the mountains is rock, not the game's plain wall.
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
            if (inside(x, y, 0)) continue;
            Tile rock = Tile.NewSolidTile();
            rock.wallTex = 4;
            level.tiles[sq(x, y)] = rock;
        }
        for (int y = EDGE; y < N - EDGE; y++) {
            for (int x = EDGE; x < N - EDGE; x++) {
                int i = sq(x, y);
                if (river[i] || biome[i] == WATER) {
                    // Flat, and a little below the banks (every corner of dry ground is at the waterline or above): water
                    // level with the sand round it looks laid on top of it, the game's dark edge showing beneath.
                    Tile t = ground(Overworld.WATER - SINK);
                    t.floorTex = 3;
                    t.wallBottomTex = 5;
                    clean[i] = true;
                    level.tiles[i] = t;
                    continue;
                }
                float up = lift[i];
                float ne = corner[at(x, y)] + up, nw = corner[at(x + 1, y)] + up, se = corner[at(x, y + 1)] + up, sw = corner[at(x + 1, y + 1)] + up;
                float lo = Math.min(Math.min(ne, nw), Math.min(se, sw));
                Tile t = ground(lo);
                t.slopeNE = ne - lo;
                t.slopeNW = nw - lo;
                t.slopeSE = se - lo;
                t.slopeSW = sw - lo;
                float r = roll(x, y, 6);
                switch (biome[sq(x, y)]) {
                    case WATER: t.floorTex = 3; break;
                    case SHORE: t.floorTex = 43; break;
                    case MEADOW: t.floorTex = (byte) (r < 0.05f ? 44 : 27); break;
                    case FOREST: t.floorTex = (byte) (r < 0.12f ? 40 : 27); break;
                    case MARSH: t.floorTex = (byte) (r < 0.55f ? 5 : 27); break;
                    case HIGH: t.floorTex = (byte) (high(x, y) - low(x, y) > 0.34f ? 33 : r < 0.2f ? 58 : 4); break;
                    case ASH: t.floorTex = (byte) (r < 0.05f ? 33 : r < 0.25f ? 1 : 32); break;
                    default: t.floorTex = 27;
                }
                // The face of a cliff (a crag's side, the river's bank) is drawn with the higher square's picture.
                byte b = biome[sq(x, y)];
                // One rock for a stretch of cliff (picked by a broad noise), not a patchwork square by square.
                int cliff = b == HIGH ? 4 : b == ASH ? 33 : b == SHORE ? 43 : noise(x / 14f, y / 14f, 7) > 0.25f ? 4 : 5;
                t.wallBottomTex = (byte) cliff;
                if (b == SHORE || b == HIGH || b == ASH) clean[sq(x, y)] = true;
                level.tiles[sq(x, y)] = t;
            }
        }
    }

    /** An open square under the sky: the game leaves out the ceiling for that ceiling texture, and lights the ground from the sky. */
    Tile ground(float floor) {
        Tile t = new Tile();
        t.floorHeight = floor;
        t.ceilHeight = lowest + Overworld.SKY;
        t.floorTex = 27;
        t.ceilTex = 36;
        // Open sky (the game's tile data for 36: no ceiling, no walls drawn towards it), so lowering the sky over some
        // squares (by a cave mouth) makes no wall between them; the face of a step up to it is its bottom wall picture.
        t.wallTex = SKY_WALL;
        t.wallBottomTex = 4;
        return t;
    }

    /**
     * A block of raised ground with its own corner heights (a roof, a wall, a rock): the faces round it are drawn with the
     * picture given, from the ground beside it up to its top.
     */
    Tile raised(int x, int y, float ne, float nw, float se, float sw, int top, int face) {
        float lo = Math.min(Math.min(ne, nw), Math.min(se, sw));
        Tile t = ground(lo);
        t.slopeNE = ne - lo;
        t.slopeNW = nw - lo;
        t.slopeSE = se - lo;
        t.slopeSW = sw - lo;
        t.floorTex = (byte) top;
        t.wallTex = (byte) face;
        t.wallBottomTex = (byte) face;
        level.tiles[sq(x, y)] = t;
        blocked[sq(x, y)] = true;
        clean[sq(x, y)] = true;
        biome[sq(x, y)] = BUILT;
        return t;
    }

    /** Makes a square's ground flat at a height (its corners are its own). */
    Tile flatAt(int x, int y, float h, int floorTex, byte land) {
        Tile t = ground(h);
        t.floorTex = (byte) floorTex;
        level.tiles[sq(x, y)] = t;
        biome[sq(x, y)] = land;
        clean[sq(x, y)] = true;
        return t;
    }

    /**
     * The entrances, after the cave mouths of the game's own outdoor levels (the tutorial's and the start's, read from
     * their files): a crag of rough rock standing out of the ground, and in its south face a cave mouth three squares wide
     * under a low, uneven roof, narrowing to a tunnel that goes down into the dark, the warp at its end. A torch burns on
     * the rock at each side of the mouth and rubble lies before it; the tunnel goes on into the dark.
     *
     * The game draws a wall from a square's ceiling (for open sky, the sky's height) down to a lower roof beside it, unless
     * that roofed square is open sky too (SKY_WALL). The game's levels keep their rock nearly as high as the sky round a cave
     * mouth; this land is lower than its sky, so the open squares before the mouth have their sky brought down to the top
     * of the rock, and the rock beside the cave to its own top: the wall over the mouth is then a short lintel of rock, and
     * no wall stands between open squares whose skies differ, as they are all open sky to the game.
     */
    private void entranceRocks() {
        Color warm = new Color(1f, 0.62f, 0.3f, 1f);
        for (Overworld.Entrance e : o.entrances) {
            float g = e.ground;
            byte land = biome[sq(e.x, e.y + 5)];
            int rock = land == ASH ? 33 : land == HIGH || noise(e.x / 14f, e.y / 14f, 7) > 0.25f ? 4 : 5;
            // The cave: the mouth (dy 2), a wider hall behind it (dy 1), then a tunnel one wide (dy 0 and -1), going down.
            int[][] cave = {{-1, 2}, {0, 2}, {1, 2}, {-1, 1}, {0, 1}, {1, 1}, {0, 0}, {0, -1}};
            boolean[] isCave = new boolean[N * N];
            for (int[] c : cave) isCave[sq(e.x + c[0], e.y + c[1])] = true;
            float lintel = g + 2.5f + 0.2f * noise(e.x, e.y, 31);
            // The crag: a rough blob of rock round the cave, highest towards its middle, its south side flush with the mouth.
            float cx = e.x + 0.5f, cy = e.y - 0.5f, rx = 5.2f + 1.2f * (noise(e.x / 3f, e.y / 3f, 32) + 1f) / 2f, ry = 4.2f;
            for (int y = e.y - 7; y <= e.y + 2; y++) {
                for (int x = e.x - 7; x <= e.x + 8; x++) {
                    if (!inside(x, y, 1)) continue;
                    int i = sq(x, y);
                    if (isCave[i]) continue;
                    float dx = (x + 0.5f - cx) / rx, dy = (y + 0.5f - cy) / ry, r = (float) Math.sqrt(dx * dx + dy * dy);
                    boolean nearMouth = y >= e.y && Math.abs(x - e.x) <= 2;
                    if (r > 1f + 0.22f * noise(x / 2.2f, y / 2.2f, 33) && !nearMouth) continue;
                    float base = Math.max(g, high(x, y));
                    float top = Math.max(base + 1.4f, g + 2.4f + 2.2f * Math.max(0f, 1f - r) + 0.5f * noise(x / 1.7f, y / 1.7f, 34));
                    if (nearMouth) top = Math.max(top, lintel + 0.15f);
                    float j = 0.35f;
                    Tile t = raised(x, y, top + j * noise(x * 1.3f, y * 1.3f, 35), top + j * noise((x + 1) * 1.3f, y * 1.3f, 35), top + j * noise(x * 1.3f, (y + 1) * 1.3f, 35), top + j * noise((x + 1) * 1.3f, (y + 1) * 1.3f, 35), rock, rock);
                    t.wallTex = SKY_WALL;   // open above, so no wall stands over it where the sky beside it is lowered
                    boolean touches = false;
                    for (int k = 0; k < 4; k++) if (isCave[sq(x + DX[k], y + DY[k])]) touches = true;
                    if (touches) t.ceilHeight = top + j + 0.02f;
                }
            }
            for (int k = 0; k < cave.length; k++) {
                int x = e.x + cave[k][0], y = e.y + cave[k][1], i = sq(x, y);
                float floor = g - 0.22f * (2 - cave[k][1]);
                Tile t = ground(floor);
                t.floorTex = (byte) (cave[k][1] == 2 ? 48 : 32);
                t.ceilTex = (byte) rock;
                t.wallTex = t.wallBottomTex = (byte) rock;
                float roof = cave[k][1] == 2 ? 1.75f : cave[k][1] == 1 ? 1.5f : 1.3f;
                t.ceilHeight = floor + roof;
                t.ceilSlopeNE = 0.3f * (noise(x * 1.7f, y * 1.7f, 36) + 1f) / 2f;
                t.ceilSlopeNW = 0.3f * (noise((x + 1) * 1.7f, y * 1.7f, 36) + 1f) / 2f;
                t.ceilSlopeSE = 0.3f * (noise(x * 1.7f, (y + 1) * 1.7f, 36) + 1f) / 2f;
                t.ceilSlopeSW = 0.3f * (noise((x + 1) * 1.7f, (y + 1) * 1.7f, 36) + 1f) / 2f;
                level.tiles[i] = t;
                biome[i] = BUILT;
                clean[i] = true;
            }
            // Before the mouth, the sky comes down to the top of the rock (so the wall over the mouth is its lintel).
            for (int x = e.x - 1; x <= e.x + 1; x++) {
                Tile t = level.tiles[sq(x, e.y + 3)];
                if (t != null) t.ceilHeight = lintel;
            }
            TriggeredWarp warp = new TriggeredWarp();
            warp.x = e.x + 0.5f;
            warp.y = e.y - 0.5f;
            warp.z = g - 0.66f + 0.5f;
            warp.collision.set(0.45f, 0.45f, 0.7f);
            warp.travelPath = e.key;
            warp.levelName = e.name;
            warp.generated = true;
            warp.levelTheme = "DUNGEON";
            warp.fogStart = 5f;
            warp.fogEnd = 22f;
            warp.id = e.key;
            // Walking into the end of the tunnel goes in. (The game's Use finds a thing only within 0.7 of the player and
            // under the middle of the screen, and a warp can't be seen: a person stood before one and nothing happened.)
            warp.triggerType = Trigger.TriggerType.PLAYER_TOUCHED;
            level.entities.add(warp);
            level.entities.add(Pit.torch(e.x - 1.5f, e.y + 3.06f, g + 1.25f, warm));
            level.entities.add(Pit.torch(e.x + 2.5f, e.y + 3.06f, g + 1.25f, warm));
            for (int y = e.y + 3; y <= e.y + 5; y++) for (int x = e.x - 1; x <= e.x + 1; x++) clean[sq(x, y)] = true;
            // Rubble fallen from the crag at the sides of the way in, and bones inside the deeper ones.
            for (int side = -1; side <= 1; side += 2) {
                int x = e.x + (side < 0 ? -2 : 3), y = e.y + 4;
                if (inside(x, y, 1) && !blocked[sq(x, y)]) rubble(x, y, mean(x, y));
            }
            if (e.ring >= 2) prop("Clutter", e.ring == 2 ? "Bones_1" : "Skull", e.x + 1.4f, e.y + 1.6f, g - 0.22f, 40f, false);
        }
    }

    /**
     * A ruin: walls of stone (or plaster) that have partly fallen, lower towards their ends, gaps where they fell, rubble
     * where they fell, and the land growing back in.
     */
    private void ruin(int[] r) {
        int x0 = r[0], y0 = r[1], kind = r[2];
        float g = mean(x0, y0);
        int w = kind == 0 ? 6 : kind == 1 ? 8 : 6, d = kind == 0 ? 6 : kind == 1 ? 5 : 5;
        int left = x0 - w / 2, top = y0 - d / 2;
        float tall = kind == 0 ? 2.6f : kind == 1 ? 1.4f : 0.9f;
        int[] faces = kind == 0 ? new int[] {0, 7, 11} : kind == 1 ? new int[] {17, 18, 28} : new int[] {39, 43, 15};
        int floor = kind == 2 ? 48 : 22;
        for (int y = top; y < top + d; y++) {
            for (int x = left; x < left + w; x++) {
                boolean wall = x == left || y == top || x == left + w - 1 || y == top + d - 1;
                boolean door = kind != 0 && y == top + d - 1 && (x == left + w / 2) || kind == 0 && y == top + d - 1 && x == left + 2;
                if (!wall || door) {
                    flatAt(x, y, g, roll(x, y, 40) < 0.4f ? 27 : floor, BUILT);
                    continue;
                }
                boolean corner = (x == left || x == left + w - 1) && (y == top || y == top + d - 1);
                float decay = 0.5f + 0.5f * noise(x / 2.5f, y / 2.5f, 41) + 0.35f * roll(x, y, 42) - (corner ? 0.35f : 0f);
                if (decay > 0.78f) {   // fallen here
                    flatAt(x, y, g, 33, BUILT);
                    rubble(x, y, g);
                    continue;
                }
                float h = g + Math.max(0.25f, tall * (1f - decay) + 0.2f * noise(x * 0.7f, y * 0.7f, 43));
                int face = faces[(int) (roll(x, y, 44) * faces.length) % faces.length];
                float j = 0.15f * tall;
                raised(x, y, h + j * noise(x, y, 45), h + j * noise(x + 1, y, 45), h + j * noise(x, y + 1, 45), h + j * noise(x + 1, y + 1, 45), 22, face);
            }
        }
        // Rubble round the outside, and what the ruin was for inside it.
        for (int i = 0; i < 6; i++) {
            int x = left - 1 + (int) (roll(i, kind, 46) * (w + 2)), y = top - 1 + (int) (roll(kind, i, 47) * (d + 2));
            if (inside(x, y, 1) && !blocked[sq(x, y)]) rubble(x, y, mean(x, y));
        }
        if (kind == 1) {
            prop("Misc Meshes", "Altar", left + w / 2 + 0.5f, top + 1.5f, g, 0f, true);
            for (int i = 0; i < 5; i++) {   // the churchyard, in rows south of the door
                int x = left + 1 + 2 * (i % 3), y = top + d + 2 + 2 * (i / 3);
                if (inside(x, y, 2) && !blocked[sq(x, y)] && !wet(x, y)) prop("Misc Meshes", "Headstone", x + 0.5f, y + 0.5f, mean(x, y), 180f + 12f * noise(i, 0, 48), true);
            }
        } else if (kind == 0) {
            prop("Misc Meshes", "Rock Debris", left + 2.5f, top + 2.5f, g, 37f, true);
            prop("Clutter", "Skeleton", left + 3.5f, top + 3.5f, g, 0f, false);
        } else {
            prop("Misc Meshes", "Log", left + w + 1.5f, top + 1.5f, mean(left + w + 1, top + 1), 90f, true);
            prop("Breakables", "Barrel", left + 1.5f, top + 1.5f, g, 0f, true);
            prop("Clutter", "Bones_1", left + 3.5f, top + 2.5f, g, 0f, false);
        }
    }

    private void rubble(int x, int y, float h) {
        prop("Misc Meshes", "Rock Debris", x + 0.5f, y + 0.5f, h, roll(x, y, 49) * 360f, true);
    }

    /** One of the game's things, put by its name, standing on the ground. */
    void prop(String category, String name, float x, float y, float ground, float turn, boolean solid) {
        Prefab p = new Prefab(category, name);
        p.x = x;
        p.y = y;
        p.z = ground + 0.5f;
        p.rotation.z = turn;
        level.entities.add(p);
        if ("Rock Debris".equals(name)) {
            // The game's rock is made to lean on a wall, with no back: from behind it shows a thin edge. A second one
            // turned round, back to back, makes a stone with a face on every side.
            Prefab back = new Prefab(category, name);
            back.x = x;
            back.y = y;
            back.z = p.z;
            back.rotation.z = turn + 180f;
            level.entities.add(back);
        }
        int i = sq((int) Math.floor(x), (int) Math.floor(y));
        clean[i] = true;
        if (solid) blocked[i] = true;
        props++;
    }

    /** 5. Roads from the town to each entrance (nearest first, each taking the roads before it where it can), then tracks to the ruins. */
    private void roads() {
        List<Overworld.Entrance> order = new ArrayList<Overworld.Entrance>(o.entrances);
        order.sort((a, b) -> Double.compare(Math.hypot(a.x - townX, a.y - townY), Math.hypot(b.x - townX, b.y - townY)));
        for (Overworld.Entrance e : order) {
            List<Integer> path = route(townX, townY + 6, e.x, e.y + 3, true);
            bridge(path);
            for (int k = 0; k < path.size(); k++) {
                int i = path.get(k), x = i % N, y = i / N;
                paveRoad(x, y);
                if (k > 0 && noise(x / 6f, y / 6f, 50) > -0.1f) {   // two wide where the noise says, across the way it goes
                    int p = path.get(k - 1), dx = x - p % N, dy = y - p / N;
                    paveRoad(x + (dy != 0 ? 1 : 0), y + (dx != 0 ? 1 : 0));
                }
            }
        }
        for (int[] r : ruins) {
            int fx = r[0], fy = r[1] + (r[2] == 0 ? 3 : r[2] == 1 ? 3 : 3);
            // From the nearest road square to the ruin's door.
            int best = -1;
            double near = Double.MAX_VALUE;
            for (int i = 0; i < biome.length; i++) {
                if (biome[i] != ROAD && biome[i] != TOWN) continue;
                double dd = Math.hypot(i % N - fx, i / N - fy);
                if (dd < near) {
                    near = dd;
                    best = i;
                }
            }
            if (best < 0 || near > 60) continue;
            List<Integer> track = route(best % N, best / N, fx, fy, false);
            bridge(track);
            for (int i : track) {
                int x = i % N, y = i / N;
                if (biome[i] == ROAD || biome[i] == TOWN || biome[i] == BUILT || biome[i] == WATER) continue;
                clean[i] = true;
                if (roll(x, y, 51) < 0.6f) level.tiles[i].floorTex = (byte) (roll(x, y, 52) < 0.5f ? 41 : 49);
                trackSquares++;
            }
        }
    }

    private void paveRoad(int x, int y) {
        if (!inside(x, y, 1)) return;
        int i = sq(x, y);
        if (biome[i] == TOWN || biome[i] == BUILT || biome[i] == WATER || blocked[i]) return;
        if (biome[i] != ROAD) roadSquares++;
        biome[i] = ROAD;
        clean[i] = true;
        level.tiles[i].floorTex = 48;
    }

    /** The easiest way from one square to another: slope squared, water and woods dearer, roads (if taken) cheap. */
    private List<Integer> route(int x0, int y0, int x1, int y1, boolean takeRoads) {
        float[] cost = new float[N * N];
        int[] from = new int[N * N];
        Arrays.fill(cost, Float.MAX_VALUE);
        PriorityQueue<float[]> open = new PriorityQueue<float[]>(1024, (a, b) -> Float.compare(a[0], b[0]));
        int start = sq(x0, y0), end = sq(x1, y1);
        cost[start] = 0f;
        from[start] = -1;
        open.add(new float[] {0f, start});
        while (!open.isEmpty()) {
            float[] top = open.poll();
            int i = (int) top[1];
            if (i == end) break;
            float here = cost[i];
            if (top[0] > here + (float) Math.hypot(i % N - x1, i / N - y1) * 0.15f + 1e-3f) continue;
            int x = i % N, y = i / N;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (!inside(nx, ny, 1)) continue;
                int j = sq(nx, ny);
                if (blocked[j] && j != end || !sameStep(i, j)) continue;
                if (k >= 4 && (blocked[sq(nx, y)] || blocked[sq(x, ny)] || !sameStep(i, sq(nx, y)) || !sameStep(i, sq(x, ny)) || wet(nx, ny) || wet(x, y))) continue;
                float len = k < 4 ? 1f : 1.414f, dh = Math.abs(mean(nx, ny) - mean(x, y)) / len;
                float step = len * (1f + 25f * dh * dh) * (1.1f + 0.6f * noise(nx / 7f, ny / 7f, 53));   // the noise makes it wind
                byte b = biome[j];
                if (b == WATER) step *= 40f;
                else if (b == FOREST) step *= 1.3f;
                else if (b == HIGH) step *= 1.5f;
                else if (b == MARSH) step *= 2f;
                if (takeRoads && (b == ROAD || b == TOWN)) step *= 0.3f;
                float c = here + step;
                if (c < cost[j]) {
                    cost[j] = c;
                    from[j] = i;
                    open.add(new float[] {c + (float) Math.hypot(nx - x1, ny - y1) * 0.15f, j});
                }
            }
        }
        List<Integer> path = new ArrayList<Integer>();
        if (cost[end] == Float.MAX_VALUE) return path;
        for (int i = end; i >= 0; i = from[i]) path.add(0, i);
        return path;
    }

    /** 6. Trees, rocks, bushes, logs and bones by the land, thinning by roads and the town. */
    private void plants() {
        int[] fromWay = new int[N * N];
        Arrays.fill(fromWay, 9);
        ArrayDeque<Integer> open = new ArrayDeque<Integer>();
        for (int i = 0; i < biome.length; i++) if (biome[i] == ROAD || biome[i] == TOWN || biome[i] == BUILT) {
            fromWay[i] = 0;
            open.add(i);
        }
        while (!open.isEmpty()) {
            int i = open.poll(), x = i % N, y = i / N, d = fromWay[i] + 1;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (nx < 0 || ny < 0 || nx >= N || ny >= N || fromWay[sq(nx, ny)] <= d) continue;
                fromWay[sq(nx, ny)] = d;
                open.add(sq(nx, ny));
            }
        }
        boolean[] tree = new boolean[N * N];
        for (int y = EDGE + 1; y < N - EDGE - 1; y++) {
            for (int x = EDGE + 1; x < N - EDGE - 1; x++) {
                int i = sq(x, y);
                if (blocked[i] || level.tiles[i] == null || biome[i] == WATER || biome[i] == ROAD || biome[i] == TOWN || biome[i] == BUILT) continue;
                float away = Math.max(0f, Math.min(1f, (fromWay[i] - 1.5f) / 4f));
                byte b = biome[i];
                float r = roll(x, y, 60);
                // Trees: thick in the woods, clumps and lone ones on the meadow, a few on the marsh and the highland.
                float p = b == FOREST ? 0.24f : b == MEADOW ? (noise(x / 10f, y / 10f, 61) > 0.45f ? 0.08f : 0.008f) : b == MARSH ? 0.035f : b == HIGH ? 0.025f : 0f;
                if (r < p * away && clear(tree, x, y, b == FOREST ? 1 : 2)) {
                    float px = x + 0.2f + 0.6f * roll(x, y, 62), py = y + 0.2f + 0.6f * roll(x, y, 63), h = level.tiles[i].getFloorHeight(px, py);
                    boolean pine = b == HIGH || noise(x / 30f, y / 30f, 14) > 0.25f || mean(x, y) > 2.0f;
                    Model m = new Model(pine ? "meshes/pine.obj" : "meshes/tree.obj");
                    m.x = px;
                    m.y = py;
                    m.z = h + 0.5f;
                    m.isSolid = true;
                    m.isDynamic = false;
                    m.collision.set(0.2f, 0.2f, 2f);
                    level.static_entities.add(m);
                    tree[i] = true;
                    blocked[i] = true;
                    o.trees++;
                    continue;
                }
                if (away <= 0f) continue;
                float q = roll(x, y, 64);
                float steep = high(x, y) - low(x, y);
                float h = level.tiles[i].getFloorHeight(x + 0.5f, y + 0.5f);
                if (b == HIGH && q < (steep > 0.3f ? 0.06f : 0.03f) || b == ASH && q < 0.02f || b == MEADOW && q < 0.004f) {
                    prop("Misc Meshes", "Rock Debris", x + 0.5f, y + 0.5f, h, roll(x, y, 65) * 360f, true);
                    rocks++;
                } else if ((b == SHORE || b == MARSH) && q < 0.05f || b == FOREST && q < 0.015f) {
                    prop("Breakables", "Bush", x + 0.5f, y + 0.5f, h, 0f, true);
                    bushes++;
                } else if ((b == FOREST && q < 0.021f) || (b == ASH && q < 0.03f)) {
                    prop("Misc Meshes", "Log", x + 0.5f, y + 0.5f, h, roll(x, y, 66) * 360f, true);
                } else if (b == ASH && q < 0.04f) {
                    prop("Clutter", q < 0.033f ? "Bones_1" : q < 0.037f ? "Bones_2" : "Skull", x + 0.5f, y + 0.5f, h, roll(x, y, 67) * 360f, false);
                }
            }
        }
    }

    private boolean clear(boolean[] tree, int x, int y, int r) {
        for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
            int nx = x + dx, ny = y + dy;
            if (nx >= 0 && ny >= 0 && nx < N && ny < N && tree[sq(nx, ny)]) return false;
        }
        return true;
    }

    /** The game's own outdoor look (its grass, stones and mist), kept off roads, the town, buildings, stone, sand and ash. */
    private void decorate() {
        level.genTheme = DungeonGenerator.GetGenData("OUTDOOR");
        Dungeon.seedAll(Dungeon.mix(seed, 72, 0));
        Array<Entity>[] lists = Dungeon.lists(level);
        int[] before = new int[lists.length];
        for (int k = 0; k < lists.length; k++) before[k] = lists[k].size;
        try {
            level.decorateLevel();
        } catch (Throwable problem) {
            Main.log("the game's outdoor decoration failed: " + problem);
            Main.trace(problem);
        }
        int kept = 0, taken = 0;
        for (int k = 0; k < lists.length; k++) {
            Array<Entity> list = lists[k];
            for (int j = list.size - 1; j >= before[k]; j--) {
                Entity e = list.get(j);
                int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
                if (x < 0 || y < 0 || x >= N || y >= N || clean[sq(x, y)] || blocked[sq(x, y)] && e.isSolid) {
                    list.removeIndex(j);
                    taken++;
                } else kept++;
            }
        }
        o.decorated = kept;
        Main.log("the game's outdoor decoration: " + kept + " kept, " + taken + " taken off roads, the town, buildings and stone");
    }

    /** A short account of the land, for the log and /overworld. */
    String account() {
        StringBuilder out = new StringBuilder();
        int all = 0;
        for (int c : biomeCount) all += c;
        for (int b = 0; b < NAMES.length; b++) if (biomeCount[b] > 0) out.append(out.length() > 0 ? ", " : "").append(NAMES[b]).append(' ').append(Math.round(100f * biomeCount[b] / Math.max(1, all))).append('%');
        return out.toString();
    }
}
