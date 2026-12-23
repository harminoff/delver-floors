package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Breakable;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.Arrays;

/**
 * Where a body can walk to from a place, and back again: a flood over half squares of a level laid flat (the outdoor
 * level, or one of the game's own), up and down no more than a body steps, round everything solid that stands still and
 * over what is low enough to step on (a bridge's planks). What a quest asks for is put only where this gets to
 * (OverworldBoard.scatter), and what lies or stands where it doesn't is put right (OverworldFinish). By squares alone an
 * apple inside a farm's shut fence was as good as any other: the first task ever given could not be finished.
 */
final class OverworldReach {
    /** Up or down from one half square to the next, room over it, how much of a body is on each side of its middle. */
    private static final float STEP = 0.34f, ROOM = 0.7f, BODY = 0.2f;

    final Level level;
    private final int w, h;
    /** The height stood on at the middle of each half square (NaN: nothing stands there), and the steps to it (-1: no way). */
    private final float[] ground, floor;
    private final int[] steps;
    /** Whether something thin (a fence) stands between a half square and the next, along x or along y, and over neither's middle. */
    private final boolean[] shutX, shutY;
    private final int[] queue;
    private int reached;
    private final boolean drops;

    /**
     * From (x, y), or the nearest half square to it that a body can stand in. Water is waded, but not where only dry ground
     * will do (`dry`); outdoors, what can be broken stands in the way (a bush), and in the game's own levels it doesn't
     * (`smash`: a barrel in a doorway), nor does a door, but one that is locked; there one goes down a drop too, if there is
     * another way back up.
     */
    OverworldReach(Level level, float x, float y, boolean dry, boolean smash) {
        this(level, x, y, dry, smash, 0f);
    }

    /** With so much to spare round everything solid: for a test's walker, which sticks where a way only just brushes a trunk. */
    OverworldReach(Level level, float x, float y, boolean dry, boolean smash, float spare) {
        this.level = level;
        drops = smash;
        w = level.width * 2;
        h = level.height * 2;
        ground = new float[w * h];
        steps = new int[w * h];
        shutX = new boolean[w * h];
        shutY = new boolean[w * h];
        queue = new int[w * h];
        Arrays.fill(steps, -1);
        for (int ty = 0; ty < level.height; ty++) for (int tx = 0; tx < level.width; tx++) {
            Tile t = level.getTileOrNull(tx, ty);
            boolean stand = t != null && !t.blockMotion && !t.renderSolid && !t.IsSolid() && (t.data == null || !t.data.isLava && !t.data.darkenFloor && t.data.hurts <= 0 && !(dry && t.data.isWater));
            for (int k = 0; k < 4; k++) {
                float px = tx + 0.25f + 0.5f * (k & 1), py = ty + 0.25f + 0.5f * (k >> 1);
                int i = tx * 2 + (k & 1) + (ty * 2 + (k >> 1)) * w;
                // (The game counts water's floor 0.4 under its surface, and a body in it climbs out from the surface.)
                float g = stand ? t.getFloorHeight(px, py) + (t.data != null && t.data.isWater ? 0.4f : 0f) : Float.NaN;
                ground[i] = stand && t.getCeilHeight(px, py) - g < ROOM ? Float.NaN : g;
            }
        }
        floor = ground.clone();
        // How low a thing hangs to stop a body. Inside, the shoulders of the game's own arches come down to 0.54: the way under
        // one is a quarter of a square wide, between two middles, and a player goes through without a thought.
        float over = smash ? 0.45f : 0.65f;
        for (Array<Entity> list : Dungeon.lists(level)) for (int k = 0; k < list.size; k++) {
            Entity e = list.get(k);
            if (!stops(e) || smash && (e instanceof Breakable || e instanceof Door && !((Door) e).isLocked)) continue;
            float ex = e.collision.x + BODY + spare, ey = e.collision.y + BODY + spare, top = e.z + e.collision.z - 0.5f, bottom = e.z - 0.5f;
            if (!e.canStepUpOn) top = Math.max(top, bottom + 10f);   // however low (the town's flower beds and counters), it stops a body
            int x0 = Math.max(0, (int) Math.ceil((e.x - ex) * 2f - 0.5f)), x1 = Math.min(w - 1, (int) Math.floor((e.x + ex) * 2f - 0.5f));
            int y0 = Math.max(0, (int) Math.ceil((e.y - ey) * 2f - 0.5f)), y1 = Math.min(h - 1, (int) Math.floor((e.y + ey) * 2f - 0.5f));
            for (int cy = y0; cy <= y1; cy++) for (int cx = x0; cx <= x1; cx++) {
                int i = cx + cy * w;
                // Stood on, not walked through: as high as its top, so the flood goes over what is low and round what is not.
                if (bottom < floor[i] + over && top > ground[i]) ground[i] = top;
            }
            // Thinner than half a square with a body's breadth on it, it can lie between two middles.
            if (x0 == x1 + 1 && x1 >= 0 && x0 < w) for (int cy = y0; cy <= y1; cy++) shutX[x1 + cy * w] |= bottom < floor[x1 + cy * w] + over && top > floor[x1 + cy * w] + STEP;
            if (y0 == y1 + 1 && y1 >= 0 && y0 < h) for (int cx = x0; cx <= x1; cx++) shutY[cx + y1 * w] |= bottom < floor[cx + y1 * w] + over && top > floor[cx + y1 * w] + STEP;
        }
        flood(x, y);
    }

    /** Whether a thing of the level stands in a body's way and stays there: not what lives (the town's folk among it, who move on, but for one who keeps a stall), nor what can be picked up. */
    static boolean stops(Entity e) {
        return e != null && e.isSolid && e.isActive && !(e instanceof Player) && !(e instanceof Monster) && !(e instanceof OverworldFolk.Person && !((OverworldFolk.Person) e).keeps()) && !(e instanceof Item) && !(e instanceof Light);
    }

    private static Level townOf;
    private static long townAt;
    private static OverworldReach town;

    /** From the elder, in the town of the outdoor level: made again if the last is older than so many seconds. Null with no elder. */
    static OverworldReach town(Level level, float seconds) {
        if (town != null && townOf == level && System.nanoTime() - townAt < seconds * 1e9) return town;
        Trigger elder = OverworldQuests.elder(level);
        if (elder == null) return null;
        long began = System.nanoTime();
        town = new OverworldReach(level, elder.x, elder.y, false, false);
        townOf = level;
        townAt = System.nanoTime();
        lastMs = (townAt - began) / 1e6f;
        return town;
    }

    /** How long the last one from the town took, for /finishable. */
    static float lastMs;

    private void flood(float x, float y) {
        int start = -1;
        float best = Float.MAX_VALUE;
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int cx = (int) Math.floor(x * 2f) + dx, cy = (int) Math.floor(y * 2f) + dy;
            if (cx < 0 || cy < 0 || cx >= w || cy >= h || Float.isNaN(ground[cx + cy * w])) continue;
            Tile t = level.getTileOrNull(cx / 2, cy / 2);
            float over = Math.abs(ground[cx + cy * w] - t.getFloorHeight(cx * 0.5f + 0.25f, cy * 0.5f + 0.25f));
            float d = (float) Math.hypot(cx * 0.5f + 0.25f - x, cy * 0.5f + 0.25f - y) + (over > 0.45f ? 10f : 0f);   // not on top of what stands there
            if (d >= best) continue;
            best = d;
            start = cx + cy * w;
        }
        if (start < 0) return;
        int from = 0, to = 0;
        steps[start] = 0;
        queue[to++] = start;
        while (from < to) {
            int i = queue[from++], cx = i % w, cy = i / w;
            for (int k = 0; k < 4; k++) {
                int nx = cx + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = cy + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                int j = nx + ny * w;
                if (steps[j] >= 0 || Float.isNaN(ground[j]) || !steps(i, j, k < 2) || !drops && !steps(j, i, k < 2)) continue;
                steps[j] = steps[i] + 1;
                queue[to++] = j;
            }
        }
        reached = to;
        if (!drops) return;
        // Down a drop there may be another way back up, or none: only what one comes back from counts.
        boolean[] home = new boolean[w * h];
        int[] back = new int[to];
        from = to = 0;
        home[start] = true;
        back[to++] = start;
        while (from < to) {
            int i = back[from++], cx = i % w, cy = i / w;
            for (int k = 0; k < 4; k++) {
                int nx = cx + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = cy + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                int j = nx + ny * w;
                if (steps[j] < 0 || home[j] || !steps(j, i, k < 2)) continue;
                home[j] = true;
                back[to++] = j;
            }
        }
        for (int i = 0; i < home.length; i++) if (!home[i]) steps[i] = -1;
    }

    /**
     * Whether a body steps from one half square to the next beside it (down, it drops any way). Within a square any slope is
     * walked; from one square to another what counts is the higher side where they meet, under a body's whole breadth (the
     * game's own rule: 0.35, and out of water that much over its surface); and onto a thing, how high it is.
     */
    private boolean steps(int i, int j, boolean along) {
        if (along ? shutX[Math.min(i, j)] : shutY[Math.min(i, j)]) return false;
        int ax = i % w, ay = i / w, bx = j % w, by = j / w;
        if (ground[i] != floor[i] || ground[j] != floor[j]) {
            float up = ground[j] - ground[i], foot = ground[i];
            // Up onto a stone on a slope: from the ground at its foot, not from where the last step was.
            if (up > 0.12f && up <= STEP && ground[i] == floor[i]) for (float g : new float[] {at(ax / 2, ay / 2, (ax + bx) * 0.25f + 0.25f, (ay + by) * 0.25f + 0.25f), floor[j]}) if (g < foot && g > ground[i] - 0.45f) foot = g;
            return ground[j] - foot <= STEP;
        }
        if (ax / 2 == bx / 2 && ay / 2 == by / 2) return true;
        float x = (ax + bx) * 0.25f + 0.25f, y = (ay + by) * 0.25f + 0.25f;
        float up = -Float.MAX_VALUE;
        for (float side = -BODY; side <= BODY; side += BODY) {
            up = Math.max(up, at(bx / 2, by / 2, along ? x : x + side, along ? y + side : y));
        }
        return up - at(ax / 2, ay / 2, x, y) <= STEP;
    }

    /** The height stood on in a square at the place in it nearest (x, y), water counted at its surface. */
    private float at(int tx, int ty, float x, float y) {
        Tile t = level.getTileOrNull(tx, ty);
        if (t == null) return Float.NaN;
        return t.getFloorHeight(Math.max(tx + 0.02f, Math.min(tx + 0.98f, x)), Math.max(ty + 0.02f, Math.min(ty + 0.98f, y))) + (t.data != null && t.data.isWater ? 0.4f : 0f);
    }

    /** How many squares' walk it is to the half square that holds (x, y); -1 where there is no way. */
    int walk(float x, float y) {
        int cx = (int) Math.floor(x * 2f), cy = (int) Math.floor(y * 2f);
        if (cx < 0 || cy < 0 || cx >= w || cy >= h || steps[cx + cy * w] < 0) return -1;
        return (steps[cx + cy * w] + 1) / 2;
    }

    /** The way from where the flood began to the half square that holds (x, y), corner to corner, as x, y pairs; null where there is none. */
    float[][] way(float x, float y) {
        int cx = (int) Math.floor(x * 2f), cy = (int) Math.floor(y * 2f);
        if (walk(x, y) < 0) return null;
        java.util.ArrayList<float[]> out = new java.util.ArrayList<float[]>();
        int lx = 0, ly = 0;
        for (int i = cx + cy * w; steps[i] > 0; ) {
            int next = -1, nx = 0, ny = 0;
            // The way it came last tried first, so the walk is of long straight pieces.
            for (int k = -1; k < 4 && next < 0; k++) {
                nx = k < 0 ? lx : k == 0 ? 1 : k == 1 ? -1 : 0;
                ny = k < 0 ? ly : k == 2 ? 1 : k == 3 ? -1 : 0;
                int px = i % w + nx, py = i / w + ny;
                if (nx == 0 && ny == 0 || px < 0 || py < 0 || px >= w || py >= h) continue;
                if (steps[px + py * w] == steps[i] - 1 && steps(px + py * w, i, ny == 0)) next = px + py * w;
            }
            if (next < 0) return null;
            if (nx != lx || ny != ly) out.add(0, new float[] {i % w * 0.5f + 0.25f, i / w * 0.5f + 0.25f});
            lx = nx;
            ly = ny;
            i = next;
        }
        if (out.isEmpty()) out.add(new float[] {cx * 0.5f + 0.25f, cy * 0.5f + 0.25f});
        return out.toArray(new float[0][]);
    }

    /** Whether a body can come within r of (x, y) and be on about its height there (feet: what it stands or lies on). */
    boolean near(float x, float y, float feet, float r) {
        int n = (int) Math.ceil(r * 2f);
        for (int dy = -n; dy <= n; dy++) for (int dx = -n; dx <= n; dx++) {
            int cx = (int) Math.floor(x * 2f) + dx, cy = (int) Math.floor(y * 2f) + dy;
            if (cx < 0 || cy < 0 || cx >= w || cy >= h || steps[cx + cy * w] < 0) continue;
            if (Math.hypot(cx * 0.5f + 0.25f - x, cy * 0.5f + 0.25f - y) <= r && Math.abs(ground[cx + cy * w] - feet) <= 1.1f) return true;
        }
        return false;
    }

    /** Whether an item where it lies can be picked up by someone who has walked to it (the game's reach for it is 1.1). */
    boolean near(Entity e) {
        return near(e.x, e.y, e.z - 0.5f, 0.75f);
    }

    /** The middle of the nearest half square to (x, y) that is walked to, on the ground itself, within r; or null. */
    float[] nearest(float x, float y, float r) {
        int n = (int) Math.ceil(r * 2f);
        float best = r;
        float[] at = null;
        for (int dy = -n; dy <= n; dy++) for (int dx = -n; dx <= n; dx++) {
            int cx = (int) Math.floor(x * 2f) + dx, cy = (int) Math.floor(y * 2f) + dy;
            if (cx < 0 || cy < 0 || cx >= w || cy >= h || steps[cx + cy * w] < 0) continue;
            float px = cx * 0.5f + 0.25f, py = cy * 0.5f + 0.25f, d = (float) Math.hypot(px - x, py - y);
            if (d > best || !bare(px, py)) continue;
            best = d;
            at = new float[] {px, py};
        }
        return at;
    }

    /** Whether the walk over (x, y) is on dry ground and not on top of something. */
    boolean bare(float x, float y) {
        Tile t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
        if (t == null || t.data != null && t.data.isWater) return false;
        float px = (float) Math.floor(x * 2f) * 0.5f + 0.25f, py = (float) Math.floor(y * 2f) * 0.5f + 0.25f;
        return Math.abs(ground[(int) Math.floor(x * 2f) + (int) Math.floor(y * 2f) * w] - t.getFloorHeight(px, py)) < 0.05f;
    }

    /**
     * For a test: the half squares round (x, y) as the walk has them, y growing downwards. "." walked to, "o" walked to on
     * top of something, "x" ground not got to, "#" no ground, "@" where (x, y) is; then the solid things there.
     */
    String picture(float x, float y, int r) {
        StringBuilder out = new StringBuilder("{\"rows\":[");
        int mx = (int) Math.floor(x * 2f), my = (int) Math.floor(y * 2f);
        for (int cy = my - r * 2; cy <= my + r * 2; cy++) {
            StringBuilder row = new StringBuilder();
            for (int cx = mx - r * 2; cx <= mx + r * 2; cx++) {
                int i = cx + cy * w;
                boolean in = cx >= 0 && cy >= 0 && cx < w && cy < h;
                row.append(cx == mx && cy == my ? '@' : !in || Float.isNaN(ground[i]) ? '#' : steps[i] < 0 ? 'x' : ground[i] != floor[i] ? 'o' : '.');
            }
            StringBuilder heights = new StringBuilder();
            if ((cy & 1) == 0) for (int cx = mx / 2 - r; cx <= mx / 2 + r; cx++) {
                int i = cx * 2 + cy * w;
                heights.append(cx < 0 || cy < 0 || cx * 2 >= w || cy >= h || Float.isNaN(floor[i]) ? "     #" : String.format(java.util.Locale.ROOT, "%6.2f", floor[i]));
            }
            out.append(cy == my - r * 2 ? "" : ",").append(DevServer.quote(String.format(java.util.Locale.ROOT, "%5.1f %s %s", cy * 0.5f, row, heights)));
        }
        out.append("],\"solid\":[");
        int n = 0;
        for (Array<Entity> list : Dungeon.lists(level)) for (int k = 0; k < list.size; k++) {
            Entity e = list.get(k);
            if (!stops(e) || Math.abs(e.x - x) > r || Math.abs(e.y - y) > r) continue;
            out.append(n++ > 0 ? "," : "").append(DevServer.quote(String.format(java.util.Locale.ROOT, "%s at %.2f,%.2f,%.2f size %.2f %.2f %.2f", e.getClass().getSimpleName(), e.x, e.y, e.z - 0.5f, e.collision.x, e.collision.y, e.collision.z)));
        }
        return out.append("]}").toString();
    }

    /** The square farthest on foot, where the game itself would put something; x, y, and the squares' walk to it. Null if nowhere. */
    int[] farthest() {
        for (int k = reached - 1; k >= 0; k--) {
            int i = queue[k], tx = i % w / 2, ty = i / w / 2;
            // All four quarters of it got to, so what is put at its middle is in nothing and against nothing.
            boolean whole = true;
            for (int q = 0; q < 4 && whole; q++) whole = steps[tx * 2 + (q & 1) + (ty * 2 + (q >> 1)) * w] >= 0 && bare(tx + 0.25f + 0.5f * (q & 1), ty + 0.25f + 0.5f * (q >> 1));
            Tile t = level.getTileOrNull(tx, ty);
            if (whole && t != null && t.CanSpawnHere()) return new int[] {tx, ty, (steps[i] + 1) / 2};
        }
        return null;
    }
}
