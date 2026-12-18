package delverfloors;

import java.util.ArrayList;
import java.util.List;

/**
 * The outdoor land's regions: a Voronoi map of cells, one to each chunk of CELL squares, each cell the squares nearer its
 * site than any other's, so the land is in patches of one kind each, as a person would find it, rather than kinds
 * sprinkled by height.
 *
 *  - Sites: one in each chunk of the grid, put somewhere in it by the seed (the chunk's own number from the seed, so the
 *    same seed gives the same sites). A square belongs to the nearest site, measured from a place moved a little by noise,
 *    so the borders wander. Its distance to the border is the gap between the nearest site and the next (F2 - F1).
 *  - Kinds, each for a reason: the cell nearest the middle is the town's farmland (meadow); cells under the mountains at
 *    the edge are foothills (highland); the rest from a climate read at the site (wetness and height from wide noise,
 *    wildness from the distance to the middle): forest where wet, marsh where wet and low, highland where high, the blight
 *    (ash) only far out and never beside the town's cell, meadow otherwise. Every kind is made to appear at least once.
 *  - Each cell has a seed of its own (its flavour), from which its objects are chosen: how thick its trees, pine or broad,
 *    how much rock and clutter.
 *  - The land's heights follow the kinds (OverworldLand.heights): marsh sinks to the water, highland stands up, meadow is
 *    gentle, mixed over a few squares at the borders.
 *
 * After the Voronoi biomes of Red Blob Games' map making and of the usual "worth exploring" way of seeding a world: the
 * kinds are chosen for the cells, then the places of interest (OverworldLand.pickPlaces) at a special spot of each.
 */
final class OverworldRegions {
    /** The size of a chunk: one site to each. */
    static final int CELL = 22;
    /** Kinds of region (OverworldLand's kinds of land). */
    static final byte MEADOW = OverworldLand.MEADOW, FOREST = OverworldLand.FOREST, MARSH = OverworldLand.MARSH, HIGH = OverworldLand.HIGH, ASH = OverworldLand.ASH;

    final OverworldLand l;
    final int N, cols, count;
    final float[] siteX, siteY;
    final byte[] kind;
    /** Each cell's own seed for its objects, and what it gives: tree thickness (0.6 to 1.4 times), share of pines, rock. */
    final long[] flavour;
    final float[] trees, pines, stone;
    /** Whether a cell lies under the mountains at the edge, and the town's cell. */
    final boolean[] rim;
    int home;
    /** For each square: its cell, the next nearest cell, and how far (in squares, about) it is from the border between them. */
    final int[] cellOf, nextOf;
    final float[] edge;

    OverworldRegions(OverworldLand l) {
        this.l = l;
        this.N = l.N;
        this.cols = (N + CELL - 1) / CELL;
        this.count = cols * cols;
        siteX = new float[count];
        siteY = new float[count];
        kind = new byte[count];
        flavour = new long[count];
        trees = new float[count];
        pines = new float[count];
        stone = new float[count];
        rim = new boolean[count];
        cellOf = new int[N * N];
        nextOf = new int[N * N];
        edge = new float[N * N];
    }

    /** The sites, every square's cell, and the kinds. */
    void make() {
        float mid = N / 2f;
        float best = Float.MAX_VALUE;
        for (int j = 0; j < cols; j++) {
            for (int i = 0; i < cols; i++) {
                int c = i + j * cols;
                // Somewhere in the middle three quarters of the chunk, the chunk's own from the seed.
                siteX[c] = Math.min(N - 1, i * CELL + CELL * (0.15f + 0.7f * l.roll(i, j, 401)));
                siteY[c] = Math.min(N - 1, j * CELL + CELL * (0.15f + 0.7f * l.roll(i, j, 402)));
                flavour[c] = Dungeon.mix(l.seed, 403, c);
                float d = Math.min(Math.min(siteX[c], siteY[c]), Math.min(N - siteX[c], N - siteY[c]));
                rim[c] = d < 15f;
                float m = (float) Math.hypot(siteX[c] - mid, siteY[c] - mid);
                if (m < best) {
                    best = m;
                    home = c;
                }
            }
        }
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                // The borders wander: distances are measured from a place moved by noise.
                float wx = x + 0.5f + 5f * l.noise(x / 11f, y / 11f, 404), wy = y + 0.5f + 5f * l.noise(x / 11f, y / 11f, 405);
                int ci = Math.max(0, Math.min(cols - 1, (int) (wx / CELL))), cj = Math.max(0, Math.min(cols - 1, (int) (wy / CELL)));
                float d1 = Float.MAX_VALUE, d2 = Float.MAX_VALUE;
                int c1 = 0, c2 = 0;
                for (int j = cj - 2; j <= cj + 2; j++) for (int i = ci - 2; i <= ci + 2; i++) {
                    if (i < 0 || j < 0 || i >= cols || j >= cols) continue;
                    int c = i + j * cols;
                    float d = (float) Math.hypot(wx - siteX[c], wy - siteY[c]);
                    if (d < d1) {
                        d2 = d1;
                        c2 = c1;
                        d1 = d;
                        c1 = c;
                    } else if (d < d2) {
                        d2 = d;
                        c2 = c;
                    }
                }
                int s = x + y * N;
                cellOf[s] = c1;
                nextOf[s] = c2;
                edge[s] = (d2 - d1) / 2f;
            }
        }
        kinds();
    }

    /** Each cell's kind, by its climate and place, and its flavour. */
    private void kinds() {
        float mid = N / 2f;
        float[][] score = new float[count][];
        for (int c = 0; c < count; c++) {
            float sx = siteX[c], sy = siteY[c];
            float wet = l.noise(sx / 60f, sy / 60f, 410) + 0.25f * l.noise(sx / 23f, sy / 23f, 411);
            float high = l.noise(sx / 52f, sy / 52f, 412);
            float wild = Math.min(1f, (float) Math.hypot(sx - mid, sy - mid) / (mid * 0.85f));
            float j = 0.3f;
            // A marsh lies in the low ground away from the mountains, whose slopes would lift it dry.
            float hem = Math.min(Math.min(sx, sy), Math.min(l.N - sx, l.N - sy)), foot = hem < 40f ? (40f - hem) / 10f : 0f;
            // meadow, forest, marsh, highland, ash
            score[c] = new float[] {
                0.35f - Math.abs(wet) - 0.3f * wild + j * l.roll(c, 0, 413),
                0.25f + wet + j * l.roll(c, 0, 414),
                -0.15f + 1.4f * wet - 1.2f * high - 0.4f * wild + (foot > 0f ? -9f : 0f) + j * l.roll(c, 0, 415),
                0.1f + 1.5f * high + 0.3f * wild + j * l.roll(c, 0, 416),
                wild < 0.55f ? -9f : -0.75f + 1.4f * wild - 0.5f * wet + j * l.roll(c, 0, 417),
            };
        }
        byte[] order = {MEADOW, FOREST, MARSH, HIGH, ASH};
        // The inner cells shared out: each kind takes the cells that suit it best, up to its share, the blight (at most
        // two, far out, not beside the town) first, then marsh, highland and forest; the rest are meadow.
        List<Integer> free = new ArrayList<Integer>();
        for (int c = 0; c < count; c++) {
            if (c == home) kind[c] = MEADOW;
            else if (rim[c]) kind[c] = HIGH;
            else {
                kind[c] = MEADOW;
                free.add(c);
            }
        }
        int n = free.size();
        int[][] shares = {{4, Math.min(2, Math.max(1, n / 12))}, {2, Math.max(1, Math.round(n * 0.14f))}, {3, Math.max(1, Math.round(n * 0.2f))}, {1, Math.max(1, Math.round(n * 0.3f))}};
        for (int[] share : shares) {
            final int k = share[0];
            List<Integer> fits = new ArrayList<Integer>(free);
            fits.sort((a, b) -> Float.compare(score[b][k], score[a][k]));
            int given = 0;
            for (int c : fits) {
                if (given >= share[1]) break;
                if (order[k] == ASH && beside(c, home) || score[c][k] < -5f) continue;   // the blight not by the town; none where a kind can't be
                kind[c] = order[k];
                free.remove(Integer.valueOf(c));
                given++;
            }
        }
        for (int c = 0; c < count; c++) {
            java.util.Random dice = new java.util.Random(flavour[c]);
            trees[c] = 0.6f + 0.8f * dice.nextFloat();
            pines[c] = kind[c] == HIGH ? 0.85f : dice.nextFloat() < 0.35f ? 0.75f : 0.15f * dice.nextFloat();
            stone[c] = 0.5f + dice.nextFloat();
        }
    }

    private int inner(byte k) {
        int n = 0;
        for (int c = 0; c < count; c++) if (!rim[c] && c != home && kind[c] == k) n++;
        return n;
    }

    /** Whether two cells' chunks touch. */
    boolean beside(int a, int b) {
        return Math.abs(a % cols - b % cols) <= 1 && Math.abs(a / cols - b / cols) <= 1;
    }

    int cell(int x, int y) {
        return x < 0 || y < 0 || x >= N || y >= N ? home : cellOf[x + y * N];
    }

    /** How much the nearest cell has a square, from 0.5 (on the border) to 1 (a few squares in). */
    float share(int x, int y) {
        float e = x < 0 || y < 0 || x >= N || y >= N ? 9f : edge[x + y * N];
        float t = Math.max(0f, Math.min(1f, e / 7f));
        return 0.5f + 0.5f * t * t * (3f - 2f * t);
    }

    /** The cells of a kind, but for the rim and the town's. */
    List<Integer> inner(int... kinds) {
        List<Integer> out = new ArrayList<Integer>();
        for (int c = 0; c < count; c++) {
            if (rim[c] || c == home) continue;
            for (int k : kinds) if (kind[c] == k) out.add(c);
        }
        return out;
    }

    static String name(byte k) {
        return OverworldLand.NAMES[k];
    }

    /** A short account: how many cells of each kind (the rim apart). */
    String account() {
        int[] n = new int[OverworldLand.NAMES.length];
        int rims = 0;
        for (int c = 0; c < count; c++) {
            if (rim[c]) rims++;
            else n[kind[c]]++;
        }
        StringBuilder out = new StringBuilder();
        for (int k = 0; k < n.length; k++) if (n[k] > 0) out.append(out.length() > 0 ? ", " : "").append(n[k]).append(' ').append(OverworldLand.NAMES[k]);
        return count + " regions: " + out + ", and " + rims + " under the mountains";
    }
}
