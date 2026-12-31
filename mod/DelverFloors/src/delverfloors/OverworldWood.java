package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Breakable;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * What the land has for the story's first jobs (docs/STORY.md, "The first jobs"):
 *
 *   the woodlot   a stand of trees by the town that a blade can fell, each leaving a log. A tree of the land is a plain
 *                 model that takes no turn; these are the game's Breakable (its crates and barrels), which takes one every
 *                 frame, so there is one woodlot of a dozen or two and every other tree is as it was. Six hit points:
 *                 three or four blows of a dagger, up to six of a worn one. The game has no axe and no stump: any blade fells, and the tree goes
 *                 to splinters with the game's own sound of breaking wood.
 *   the pond      a pool in a corner of the town's own ground, and three slimes by it at level 1: a lair of its own, told
 *                 from the land's lairs by "pond" where they have a number (dfo-lair-pond-at-X-Y-the_pond). It is not in
 *                 the list of lairs, so the board never posts a notice for it.
 *   the wood      where the wild apples lie, in the nearest woods beyond the woodlot, away from every lair.
 *   the hill      where the last job sends the player, for an old tablet that lies there (TABLET). The story's castle puts a
 *                 hidden trigger where it lies, before a lone stone from which the castle's hill is seen (SITE,
 *                 OverworldCastle.lookout); a level without one uses the nearest place of interest thirty squares' walk or
 *                 more from the town, written in the job's key, so the job works either way. It is put there as the elder asks
 *                 for it (tablet), and taking it begins the day the ground splits.
 *
 * The woodlot and the pond are made before the land's trees (plant), so none grows in them; the apples' ground, the slimes
 * and the place to look at are settled as the elder's chain is written (chores), after the lairs are in.
 */
final class OverworldWood {
    /** The id of each tree of the woodlot, and what it leaves. */
    static final String TREE = "dfo-wood-tree", LOG = "Log";
    /** The pond's lair, the place the last job sends the player to, and the castle's trigger there (OverworldCastle). */
    static final String POND = OverworldCreatures.LAIR + "pond-at-", VISIT = "dfo-visit-at-", SITE = "dfo-castle-site";
    /** The apples' ground and the woodlot, as the board's grounds are named. */
    static final String APPLES = OverworldBoard.GROUND + "apples-at-", WOOD = OverworldBoard.GROUND + "wood-at-";
    /** What the last job is for. */
    static final String TABLET = "Stone Tablet";
    static final int HITS = 6, SLIMES = 3, APPLES_WANTED = 5, LOGS_WANTED = 4;
    /** How near the place to look at counts as there. */
    static final float REACH = 5f;

    private OverworldWood() {
    }

    /** What the land being made has for the chores. */
    static final class Made {
        OverworldLand land;
        float[] walk;
        int lotX = -1, lotY = -1, trees, pondX = -1, pondY = -1, slimes;
        boolean settled;
        final List<OverworldQuests.Quest> chores = new ArrayList<OverworldQuests.Quest>();
    }

    static Made made;
    /** How many times the last of the chores has been paid in this run (OverworldQuests.told), for the test. */
    static int done;

    // ---- making, with the land

    /** The woodlot and the pond, before any other tree is put. */
    static void plant(OverworldLand l) {
        Made m = new Made();
        m.land = l;
        m.walk = walk(l);
        made = m;
        lot(l, m);
        pond(l, m);
    }

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DY = {0, 0, 1, -1, 1, -1, 1, -1};

    /** How far each square is from the town on foot (as the land measures it for its entrances: slopes dear, water dearer). */
    static float[] walk(OverworldLand l) {
        int N = l.N;
        float[] cost = new float[N * N];
        Arrays.fill(cost, Float.MAX_VALUE);
        PriorityQueue<float[]> open = new PriorityQueue<float[]>(1024, (a, b) -> Float.compare(a[0], b[0]));
        cost[l.sq(l.townX, l.townY)] = 0f;
        open.add(new float[] {0f, l.sq(l.townX, l.townY)});
        while (!open.isEmpty()) {
            float[] top = open.poll();
            int i = (int) top[1];
            if (top[0] > cost[i]) continue;
            int x = i % N, y = i / N;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (!l.inside(nx, ny, 0) || !l.sameStep(i, l.sq(nx, ny))) continue;
                if (k >= 4 && (!l.sameStep(i, l.sq(nx, y)) || !l.sameStep(i, l.sq(x, ny)))) continue;
                float len = k < 4 ? 1f : 1.414f, dh = Math.abs(l.mean(nx, ny) - l.mean(x, y)) / len;
                float c = top[0] + len * (1f + 16f * dh * dh) * (l.wet(nx, ny) ? 25f : 1f);
                if (c < cost[l.sq(nx, ny)]) {
                    cost[l.sq(nx, ny)] = c;
                    open.add(new float[] {c, l.sq(nx, ny)});
                }
            }
        }
        return cost;
    }

    /** Open, dry ground with nothing on it: no road, building, water, rock or thing. */
    private static boolean open(OverworldLand l, int x, int y) {
        if (!l.inside(x, y, 2)) return false;
        int i = l.sq(x, y);
        byte b = l.biome[i];
        Tile t = l.level.tiles[i];
        return !l.blocked[i] && !l.river[i] && !l.wet(x, y) && b != OverworldLand.ROAD && b != OverworldLand.TOWN && b != OverworldLand.BUILT && b != OverworldLand.WATER
                && t != null && !t.renderSolid && !t.blockMotion;
    }

    /** How far a square is from the nearest road or street, up to `most`. */
    static int fromRoad(OverworldLand l, int x, int y, int most) {
        int best = most;
        for (int dy = -most; dy <= most; dy++) for (int dx = -most; dx <= most; dx++) {
            if (!l.inside(x + dx, y + dy, 0)) continue;
            byte b = l.biome[l.sq(x + dx, y + dy)];
            if (b == OverworldLand.ROAD || b == OverworldLand.TOWN) best = Math.min(best, Math.max(Math.abs(dx), Math.abs(dy)));
        }
        return best;
    }

    /**
     * The woodlot: a patch nine squares across just outside the town, on open ground of one step and nearly level, by a
     * road where there is one, its trees two squares apart so it reads as a place and each can be walked round.
     */
    private static void lot(OverworldLand l, Made m) {
        int N = l.N, bx = -1, by = -1, r = 4;
        float best = -Float.MAX_VALUE;
        // The nearest woods with some size to them, where the apples will be (apples): the lot is on another side of the town,
        // so the second job shows the player ground the first didn't.
        int wx = -1, wy = -1;
        float near = Float.MAX_VALUE;
        for (int y = 12; y < N - 12; y += 2) for (int x = 12; x < N - 12; x += 2) {
            float w = m.walk[l.sq(x, y)];
            if (w >= near || w < 30f || Math.hypot(x - l.townX, y - l.townY) < 30) continue;
            int woods = 0;
            for (int dy = -4; dy <= 4; dy += 2) for (int dx = -4; dx <= 4; dx += 2) if (l.biome[l.sq(x + dx, y + dy)] == OverworldLand.FOREST) woods++;
            if (woods < 18) continue;
            near = w;
            wx = x;
            wy = y;
        }
        for (int pass = 0; pass < 2 && bx < 0; pass++) {
            for (int y = 12; y < N - 12; y++) for (int x = 12; x < N - 12; x++) {
                double d = Math.hypot(x - l.townX, y - l.townY);
                if (d < 21 || d > (pass == 0 ? 27 : 36) || m.walk[l.sq(x, y)] > 60f) continue;
                int i = l.sq(x, y);
                float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                boolean fits = true;
                for (int dy = -r; dy <= r && fits; dy++) for (int dx = -r; dx <= r && fits; dx++) {
                    fits = open(l, x + dx, y + dy) && l.sameStep(i, l.sq(x + dx, y + dy));
                    if (!fits) break;
                    lo = Math.min(lo, l.low(x + dx, y + dy));
                    hi = Math.max(hi, l.high(x + dx, y + dy));
                }
                if (!fits || hi - lo > 1.8f) continue;
                byte b = l.biome[i];
                float land = b == OverworldLand.FOREST ? 0.5f : b == OverworldLand.MEADOW ? 0.3f : -1f;
                int road = fromRoad(l, x, y, 12);
                float same = wx < 0 ? 0f : (float) Math.max(0, ((x - l.townX) * (wx - l.townX) + (y - l.townY) * (wy - l.townY)) / (d * Math.hypot(wx - l.townX, wy - l.townY)));
                float score = land - (hi - lo) * 0.6f - Math.abs(road - 6) * 0.12f - 1.2f * same - l.crowded(x, y) + 0.4f * l.roll(x, y, 500);
                if (score > best) {
                    best = score;
                    bx = x;
                    by = y;
                }
            }
        }
        if (bx < 0) {
            Main.log("the woodlot: no ground for it by the town");
            return;
        }
        m.lotX = bx;
        m.lotY = by;
        l.send(bx, by, 0.8f);
        // Rows two apart, every other row shifted a square, some places left empty; each tree a little off its square's middle.
        for (int dy = -r; dy <= r; dy += 2) for (int dx = -r; dx <= r; dx += 2) {
            int x = bx + dx + ((dy / 2) % 2 != 0 && dx < r ? 1 : 0), y = by + dy;
            if (l.roll(x, y, 501) < 0.22f) continue;
            float px = x + 0.3f + 0.4f * l.roll(x, y, 502), py = y + 0.3f + 0.4f * l.roll(x, y, 503);
            l.level.entities.add(tree(px, py, l.level.tiles[l.sq(x, y)].getFloorHeight(px, py) + 0.5f));
            m.trees++;
        }
        // Nothing else grows or is put there, and no lair is made in it.
        for (int dy = -r - 1; dy <= r + 1; dy++) for (int dx = -r - 1; dx <= r + 1; dx++) if (l.inside(bx + dx, by + dy, 0)) l.blocked[l.sq(bx + dx, by + dy)] = true;
        Main.log(String.format(Locale.ROOT, "the woodlot: %d trees to fell at (%d, %d), %.0f squares' walk from the town", m.trees, bx, by, m.walk[l.sq(bx, by)]));
    }

    /**
     * A tree that can be felled: the game's own tree as one of its breakable things (as the caches' crates are), which
     * shakes at a blow and goes to splinters at the sixth point of harm, leaving a log where it stood. It has to be one of
     * the level's moving things: a still one is kept in a list that takes no turns, and would never fall.
     */
    static Breakable tree(float x, float y, float z) {
        Breakable t = new Breakable("meshes/tree.obj", "meshes.png");
        t.x = x;
        t.y = y;
        t.z = z;
        t.id = TREE;
        t.hp = HITS;
        t.isSolid = true;
        t.isDynamic = true;
        t.collision.set(0.2f, 0.2f, 2f);
        t.lootSpawnChance = 0f;
        t.surpriseSpawnChance = 0f;
        t.gibNum = 10;
        t.gibLifetime = 240f;   // the crates' splinters lie for half a minute, the colour of the log they would hide
        t.shakeAmount = 1.5f;
        t.spawns.add(OverworldBoard.gathered(LOG, x, y, z));
        return t;
    }

    /**
     * The pond: a pool a few squares across in a corner of the town's own level ground, behind its houses, its water a
     * little below its banks as the land's is. The north corners first, away from where the player starts. Where no corner
     * is free, the nearest level ground outside the town: the slimes are one of the first jobs in every land.
     */
    private static void pond(OverworldLand l, Made m) {
        int[][] corners = {{-12, -12}, {12, -12}, {-12, 12}, {12, 12}};
        int first = pondWest(l) ? 0 : 1;
        if (pondFits(l)) keepCorner(l, false);
        List<int[]> places = new ArrayList<int[]>();
        for (int k = 0; k < corners.length; k++) {
            int[] c = corners[k < 2 ? (k + first) % 2 : k];
            places.add(new int[] {l.townX + c[0], l.townY + c[1], 0});
        }
        List<int[]> outside = new ArrayList<int[]>();
        for (int y = 12; y < l.N - 12; y++) for (int x = 12; x < l.N - 12; x++) {
            int far = Math.max(Math.abs(x - l.townX), Math.abs(y - l.townY));
            if (far >= 20 && far <= 45 && m.walk[l.sq(x, y)] < 70f && (m.lotX < 0 || Math.hypot(x - m.lotX, y - m.lotY) > 12) && OverworldCastle.clearOf(l, x, y, 0f)) outside.add(new int[] {x, y, 1});
        }
        outside.sort((a, b) -> Float.compare(m.walk[l.sq(a[0], a[1])], m.walk[l.sq(b[0], b[1])]));
        places.addAll(outside);
        for (int[] c : places) {
            if (m.pondX >= 0) break;
            int cx = c[0], cy = c[1];
            boolean town = c[2] == 0;
            float bank = town ? l.townGround : l.low(cx, cy), uneven = town ? 0.02f : 0.35f;
            if (!town) for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) bank = Math.min(bank, l.low(cx + dx, cy + dy));
            List<int[]> water = new ArrayList<int[]>();
            boolean fits = true;
            for (int dy = -3; dy <= 3 && fits; dy++) for (int dx = -3; dx <= 3 && fits; dx++) {
                int x = cx + dx, y = cy + dy;
                fits = open(l, x, y) && Math.abs(l.high(x, y) - bank) < uneven && Math.abs(l.low(x, y) - bank) < uneven && l.sameStep(l.sq(cx, cy), l.sq(x, y));
                if (fits && Math.hypot(dx * 0.9, dy) < 1.5 + 0.8 * l.roll(x, y, 511) && Math.abs(dx) < 3 && Math.abs(dy) < 3) water.add(new int[] {x, y});
            }
            if (!fits || water.size() < 6) continue;
            for (int[] w : water) {
                int i = l.sq(w[0], w[1]);
                Tile t = l.ground(bank - OverworldLand.SINK);
                t.floorTex = 3;
                t.wallBottomTex = 5;
                l.level.tiles[i] = t;
                l.biome[i] = OverworldLand.WATER;
                l.clean[i] = true;
            }
            // Its banks bare of the land's trees and stones, so the slimes have room and the water is seen.
            for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) if (l.inside(cx + dx, cy + dy, 0) && !l.blocked[l.sq(cx + dx, cy + dy)] && l.biome[l.sq(cx + dx, cy + dy)] != OverworldLand.WATER) pondBank.add(l.sq(cx + dx, cy + dy));
            for (int i : pondBank) l.blocked[i] = true;
            m.pondX = cx;
            m.pondY = cy;
            Main.log(String.format(Locale.ROOT, "the pond: %d squares of water at (%d, %d), %s", water.size(), cx, cy, town ? "in the town's " + (cy < l.townY ? "north" : "south") + "-" + (cx < l.townX ? "west" : "east") + " corner"
                    : String.format(Locale.ROOT, "outside the town, %.0f squares' walk off: no corner of it is free", m.walk[l.sq(cx, cy)])));
        }
        if (m.pondX < 0) Main.log("the pond: no level ground for it in the town or near it");
    }

    /**
     * Whether the pond is meant for the town's north-west corner, not its north-east. As it falls, where the ground of both
     * is as level as the town's: a hill beside the town (the castle's) can lift one, and then it is the other.
     */
    static boolean pondWest(OverworldLand l) {
        boolean west = level(l, l.townX - 12, l.townY - 12), east = level(l, l.townX + 12, l.townY - 12);
        return west != east ? west : l.roll(l.townX, l.townY, 510) < 0.5f;
    }

    /** Whether the corner it is meant for is level enough to dig it in; where it isn't (neither is, then) the town has the ground itself. */
    static boolean pondFits(OverworldLand l) {
        return level(l, l.townX + (pondWest(l) ? -12 : 12), l.townY - 12);
    }

    /** Keeps everything off the corner the pond is meant for, or gives it back: the town asks for it before the roads and the woodlot are laid. */
    static void keepCorner(OverworldLand l, boolean keep) {
        int cx = l.townX + (pondWest(l) ? -12 : 12), cy = l.townY - 12;
        for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) l.blocked[l.sq(cx + dx, cy + dy)] = keep;
    }

    /** Whether the ground for a pond and its banks is all at the town's own height, and not the castle's. */
    private static boolean level(OverworldLand l, int cx, int cy) {
        if (!OverworldCastle.clearOf(l, cx, cy, 0f)) return false;
        for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) {
            if (!l.inside(cx + dx, cy + dy, 2) || Math.abs(l.high(cx + dx, cy + dy) - l.townGround) >= 0.02f || Math.abs(l.low(cx + dx, cy + dy) - l.townGround) >= 0.02f) return false;
        }
        return true;
    }

    /** The squares round the pond, kept bare while the land's trees are put, then given back. */
    private static final List<Integer> pondBank = new ArrayList<Integer>();

    /** Whether a square is too near the woodlot for a lair: its beasts would be on whoever is felling. Never in a land without one. */
    static boolean near(OverworldLand l, int x, int y) {
        return made != null && made.land == l && made.lotX >= 0 && Math.hypot(x - made.lotX, y - made.lotY) < 24;
    }

    // ---- the chores, with the elder's chain

    /**
     * The first jobs, in the order they are given, for the elder's chain (OverworldQuests.begin):
     * apples for a worn dagger and bread (the player has nothing: OverworldKit), logs, felled with it, for a sword, a parcel
     * to the hermit for leather armour, before the first fight (the pond's slimes kill a player with no armour on), the
     * pond's slimes for two potions, a tablet fetched from the hill for a shortbow and its arrows. The first two and the slimes pay in what the player
     * needs and no gold; the two long walks, the hermit's and the hill's, in gold as well (55 in all).
     * None before the lairs are in (the chain is written twice as the land is made). What each needs in the land is
     * settled here, once.
     */
    static List<OverworldQuests.Quest> chores(Overworld o) {
        List<OverworldQuests.Quest> none = new ArrayList<OverworldQuests.Quest>();
        Made m = made;
        if (o == null || m == null || m.land != o.land || o.creatures == null) return none;
        if (m.settled) return m.chores;
        m.settled = true;
        OverworldLand l = m.land;
        for (int i : pondBank) l.blocked[i] = false;
        pondBank.clear();
        int[] apples = apples(l, m);
        if (apples != null) m.chores.add(chore(OverworldBoard.GATHER, APPLES + apples[0] + "-" + apples[1] + "-the_wood", OverworldBoard.LYING[0][0], APPLES_WANTED, 0, OverworldRewards.of(OverworldKit.BLADE, Item.ItemCondition.worn, 1) + "+" + OverworldRewards.of(OverworldKit.FOOD, 1)));
        if (m.trees >= LOGS_WANTED + 2) m.chores.add(chore(OverworldBoard.GATHER, WOOD + m.lotX + "-" + m.lotY + "-the_woodlot", LOG, LOGS_WANTED, 0, OverworldRewards.of("Iron sword", 1)));
        String[] parcel = OverworldBoard.PARCELS[(int) (Dungeon.mix(o.seed, 520, 0) >>> 20 & 0xFFFF) % OverworldBoard.PARCELS.length];
        m.chores.add(chore(OverworldBoard.DELIVER, OverworldBoard.HERMIT, parcel[0], 1, 20, OverworldRewards.of(OverworldKit.ARMOUR, 1)));
        slimes(l, m);
        if (m.slimes > 0) m.chores.add(chore(OverworldQuests.CLEAR, POND + m.pondX + "-" + m.pondY + "-the_pond", OverworldCreatures.KINDS[OverworldCreatures.SLIME][0] + ":" + OverworldCreatures.KINDS[OverworldCreatures.SLIME][1], m.slimes, 0, OverworldRewards.of("potion:health", 2)));
        String hill = hill(l, m);
        if (hill != null) m.chores.add(chore(OverworldQuests.VISIT, hill, TABLET, 1, 35, OverworldRewards.of("Shortbow", 1)));
        for (OverworldQuests.Quest q : m.chores) Main.log("  the elder's first jobs: " + q.write());
        return m.chores;
    }

    private static OverworldQuests.Quest chore(String type, String key, String what, int need, int gold, String pays) {
        OverworldQuests.Quest q = new OverworldQuests.Quest();
        q.type = type;
        q.key = key;
        q.what = what;
        q.need = need;
        q.reward = gold;
        q.ring = 0;
        q.item = pays;
        return q;
    }

    /** Whether a quest of the elder's is one of the first jobs, by its kind and its key. */
    static boolean chore(OverworldQuests.Quest q) {
        if (q == null || q.from >= 0) return false;
        return OverworldQuests.VISIT.equals(q.type) || OverworldBoard.GATHER.equals(q.type) || OverworldBoard.DELIVER.equals(q.type) || q.key.startsWith(POND);
    }

    /** How many trees the apples' wood has at the least. */
    private static final int TREES = 11;

    /**
     * How many of the land's trees stand within seven squares of a place, on ground a body walks to from the town. A place
     * can be woods by its kind of land and have no tree near it: the first apples of one land were laid on a bare bank.
     */
    static int trees(OverworldLand l, int x, int y) {
        Made m = made;
        int n = 0;
        for (int k = 0; k < l.level.static_entities.size; k++) {
            Entity e = l.level.static_entities.get(k);
            if (Math.abs(e.x - x - 0.5f) > 7f || Math.abs(e.y - y - 0.5f) > 7f || !OverworldBoard.trunk(e) || Math.hypot(e.x - x - 0.5f, e.y - y - 0.5f) > 7) continue;
            int i = l.sq((int) Math.floor(e.x), (int) Math.floor(e.y));
            if ((m == null || m.land != l || m.walk[i] < Float.MAX_VALUE) && l.sameStep(i, l.sq(x, y))) n++;
        }
        return n;
    }

    /**
     * The apples' ground: woods with room, and trees where it can be, 26 squares or more from the town, clear of every
     * lair, entrance and ruin, and another way from the town than the woodlot where it can be; open ground where
     * the land has no woods near enough. Where few trees stand there, more are put among them.
     */
    private static int[] apples(OverworldLand l, Made m) {
        int N = l.N, bx = -1, by = -1;
        float best = -Float.MAX_VALUE;
        boolean woods = true;
        for (int pass = 0; pass < 2 && bx < 0; pass++) {
            woods = pass == 0;
            for (int y = 12; y < N - 12; y += 2) for (int x = 12; x < N - 12; x += 2) {
                int i = l.sq(x, y);
                float w = m.walk[i];
                if (w < 24f || w > (woods ? 80f : 50f) || !open(l, x, y) || Math.max(Math.abs(x - l.townX), Math.abs(y - l.townY)) < 26) continue;
                byte b = l.biome[i];
                if (woods ? b != OverworldLand.FOREST : b != OverworldLand.MEADOW && b != OverworldLand.FOREST) continue;
                if (!apart(l, x, y)) continue;
                int room = 0;
                for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) if (open(l, x + dx, y + dy) && l.sameStep(i, l.sq(x + dx, y + dy)) && Math.abs(l.mean(x + dx, y + dy) - l.mean(x, y)) < 1.5f) room++;
                if (room < 24) continue;
                float score = -w - 25f * l.crowded(x, y) + 6f * l.roll(x, y, 521) + Math.min(TREES, trees(l, x, y));
                if (score > best) {
                    best = score;
                    bx = x;
                    by = y;
                }
            }
        }
        if (bx < 0) {
            Main.log("the apples: no ground for them");
            return null;
        }
        l.send(bx, by, 0.8f);
        // A wood to anyone who comes to it, however thinly the land's own trees stand there: some more put among them.
        int stood = trees(l, bx, by), grown = 0;
        if (stood < TREES) {
            for (int k = 0; k < 40 && stood + grown < TREES; k++) {
                double a = k * 2.4, d = 2.4 + 3.6 * l.roll(bx + k, by, 522);
                int x = bx + (int) Math.round(Math.cos(a) * d), y = by + (int) Math.round(Math.sin(a) * d);
                if (!open(l, x, y) || !l.sameStep(l.sq(bx, by), l.sq(x, y)) || m.walk[l.sq(x, y)] == Float.MAX_VALUE) continue;
                boolean beside = false;   // each to be walked round
                for (int n = 0; n < l.level.static_entities.size && !beside; n++) {
                    Entity e = l.level.static_entities.get(n);
                    beside = OverworldBoard.trunk(e) && Math.hypot(e.x - x - 0.5f, e.y - y - 0.5f) < 1.9;
                }
                if (beside) continue;
                Model t = new Model("meshes/tree.obj");
                t.x = x + 0.5f;
                t.y = y + 0.5f;
                t.z = l.level.tiles[l.sq(x, y)].getFloorHeight(t.x, t.y) + 0.5f;
                t.isSolid = true;
                t.isDynamic = false;
                t.collision.set(0.2f, 0.2f, 2f);
                l.level.static_entities.add(t);
                l.blocked[l.sq(x, y)] = true;
                l.o.trees++;
                grown++;
            }
        }
        Main.log(String.format(Locale.ROOT, "the apples: in %s at (%d, %d), %.0f squares' walk from the town%s", woods ? "the woods" : "open ground", bx, by, m.walk[l.sq(bx, by)], ", " + stood + " trees there" + (grown == 0 ? "" : " and " + grown + " put among them")));
        return new int[] {bx, by};
    }

    private static boolean apart(OverworldLand l, int x, int y) {
        if (l.o.creatures != null) for (OverworldCreatures.Lair lair : l.o.creatures.lairs) if (Math.hypot(x - lair.x, y - lair.y) < 16) return false;
        for (Overworld.Entrance e : l.o.entrances) if (Math.hypot(x - e.x, y - e.y) < 10) return false;
        for (int[] r : l.ruins) if (Math.hypot(x - r[0], y - r[1]) < 10) return false;
        for (int[] p : l.places) if (Math.hypot(x - p[0], y - p[1]) < 8) return false;
        return true;
    }

    /** The pond's slimes: three of the game's, at level 1, on the open ground round the water, under the pond's own id. */
    private static void slimes(OverworldLand l, Made m) {
        MonsterManager mm = Game.GetMonsterManager();
        if (m.pondX < 0 || mm == null) return;
        String id = POND + m.pondX + "-" + m.pondY + "-the_pond";
        List<int[]> spots = new ArrayList<int[]>();
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            double d = Math.hypot(dx, dy);
            if (d >= 2.5 && d <= 4.3 && open(l, m.pondX + dx, m.pondY + dy)) spots.add(new int[] {m.pondX + dx, m.pondY + dy});
        }
        spots.sort((a, b) -> Float.compare(l.roll(a[0], a[1], 530), l.roll(b[0], b[1], 530)));
        List<int[]> used = new ArrayList<int[]>();
        for (int[] s : spots) {
            if (m.slimes >= SLIMES) break;
            boolean close = false;
            for (int[] u : used) close |= Math.abs(u[0] - s[0]) + Math.abs(u[1] - s[1]) < 3;
            if (close) continue;
            Monster slime = mm.GetMonster(OverworldCreatures.KINDS[OverworldCreatures.SLIME][0], OverworldCreatures.KINDS[OverworldCreatures.SLIME][1]);
            if (slime == null) break;
            slime.x = s[0] + 0.5f;
            slime.y = s[1] + 0.5f;
            slime.z = l.level.tiles[l.sq(s[0], s[1])].getFloorHeight(slime.x, slime.y) + 0.5f;
            slime.Init(l.level, 1);
            if (!slime.isActive) continue;
            slime.id = id;
            l.level.SpawnEntity(slime);
            used.add(s);
            m.slimes++;
        }
        Main.log("the pond: " + m.slimes + " slimes put round it, as " + id);
    }

    /** What the land's places of interest are called when a job sends the player to one. */
    static String placeName(int kind) {
        String name = OverworldLand.PLACE_NAMES[Math.max(0, Math.min(OverworldLand.PLACE_NAMES.length - 1, kind))];
        return (kind < 3 ? "the old " : "the ") + name;
    }

    /**
     * The key of the last job: the nearest place of interest thirty squares' walk or more from the town (any, where none
     * is so far), for a level where the castle has left no trigger to stand at.
     */
    private static String hill(OverworldLand l, Made m) {
        List<int[]> all = new ArrayList<int[]>(l.ruins);
        all.addAll(l.places);
        int[] best = null;
        float bestWalk = Float.MAX_VALUE;
        for (int pass = 0; pass < 2 && best == null; pass++) for (int[] p : all) {
            float w = m.walk[l.sq(p[0], p[1])];
            if (w == Float.MAX_VALUE || pass == 0 && w < 30f || w >= bestWalk) continue;
            bestWalk = w;
            best = p;
        }
        if (best == null) return null;
        Main.log(String.format(Locale.ROOT, "the hill to look at (where the castle leaves no mark): %s at (%d, %d), %.0f squares' walk from the town", placeName(best[2]), best[0], best[1], bestWalk));
        return VISIT + best[0] + "-" + best[1] + "-" + placeName(best[2]).replace(' ', '_');
    }

    // ---- in the level

    private static Level siteIn;
    private static Trigger site;

    /** The castle's trigger to stand at, if this level has one. */
    static Trigger site(Level level) {
        if (level != siteIn) {
            siteIn = level;
            site = null;
            if (level != null) for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (e instanceof Trigger && SITE.equals(e.id)) site = (Trigger) e;
            }
        }
        return site;
    }

    /** Where a visit sends the player: the castle's trigger if the level has one, else the place its key names; x, y. */
    static float[] visitAt(Level level, String key) {
        Trigger t = site(level);
        if (t != null) return new float[] {t.x, t.y};
        if (key == null || !key.startsWith(VISIT)) return null;
        String[] p = key.split("-", 6);
        return p.length < 6 ? null : new float[] {Main.number(p[3], 0) + 0.5f, Main.number(p[4], 0) + 0.5f};
    }

    /**
     * The tablet the last job is for, while it is not taken yet: put where it lies, if it is nowhere to be had. What the elder says
     * of one that is somewhere else than there, or null.
     */
    static String tablet(Game g, OverworldQuestWatch.Task t) {
        if (t.done() || t.what.isEmpty() || OverworldBoard.count(g.player, t.what) > 0 || OverworldStore.holds(g.player, t.what)) return null;
        if (OverworldDeath.holdsThing(g.player, t.what)) return "\"It lies where you fell. Fetch it, and bring it here to me.\"";
        if (lying(g.level, t.what) > 0) return null;
        float[] at = visitAt(g.level, t.key);
        if (at == null) return null;
        // On ground the player can walk to; the castle's lookout is chosen for it, a ruin may have stones in the way.
        OverworldReach walk = OverworldReach.town(g.level, 15f);
        if (walk != null) for (float r = 1f; r <= 6f; r += 1f) {
            float[] near = walk.nearest(at[0], at[1], r);
            if (near == null) continue;
            if (r > 1f) at = near;
            break;
        }
        Tile under = g.level.getTileOrNull((int) Math.floor(at[0]), (int) Math.floor(at[1]));
        Item it = OverworldBoard.make(t.what, at[0], at[1], (under == null ? 0f : under.getFloorHeight(at[0], at[1])) + 0.55f);
        g.level.SpawnEntity(it);
        Main.log(String.format(Locale.ROOT, "the %s lies at (%.1f, %.1f)", t.what, at[0], at[1]));
        return null;
    }

    /** What the place a visit sends the player to is called: "the old stones on the hill", or the place its key names. */
    static String visitName(Level level, String key) {
        if (site(level) != null) return "the old stones on the hill";
        String[] p = key == null ? new String[0] : key.split("-", 6);
        return p.length < 6 ? "the hill" : p[5].replace('_', ' ');
    }

    /** The trees of the woodlot still standing. */
    static List<Breakable> standing(Level level) {
        List<Breakable> out = new ArrayList<Breakable>();
        if (level != null) for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e instanceof Breakable && TREE.equals(e.id) && e.isActive) out.add((Breakable) e);
        }
        return out;
    }

    static int lying(Level level, String name) {
        int n = 0;
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e instanceof Item && e.isActive && name.equals(((Item) e).name)) n++;
        }
        return n;
    }

    // ---- the dev request

    /** For the tests: potions and food taken out of the pack, the last first, until this many of its places are free. */
    private static int makeRoom(Player p, int want) {
        int used = 0;
        for (int i = p.inventorySize - 1; i >= 0; i--) {
            int free = Math.max(0, p.inventorySize - p.inventory.size);
            for (int j = 0; j < p.inventory.size; j++) if (p.inventory.get(j) == null) free++;
            if (free >= want) break;
            Item it = i < p.inventory.size ? p.inventory.get(i) : null;
            if (!(it instanceof com.interrupt.dungeoneer.entities.items.Potion) && !(it instanceof com.interrupt.dungeoneer.entities.items.Food)) continue;
            if (OverworldBoard.LYING[0][0].equals(it.name)) continue;   // apples, which may be a task's
            p.removeFromInventory(it);
            used++;
        }
        return used;
    }

    /**
     * /chores: the woodlot's trees standing, logs and apples lying and carried, the pond's slimes, the place to look at,
     * the first jobs in the elder's chain and how often the last has been paid. Outdoors. With
     *   stand=tree    the player stood before the nearest standing tree, facing it, within a blade's reach
     *   stand=lot     the player stood south of the woodlot, looking at it (for a picture)
     *   stand=log     ... on the nearest log lying (apple, pond, hill, hermit, elder the same)
     *   pick=1        every log and apple within reach used, as the player's use of it picks it up
     *   lose=1        the elder's parcel taken out of the pack, as if lost on the way
     *   drop=1        the elder's parcel put down where the player stands (pick=1 picks it up again)
     *   room=N        spare potions and food taken out until N places of the pack are free, as if used (a test's player uses none)
     *   hp=N          every standing tree's hit points set (a test's fell by fewer blows)
     */
    static String info(Game g, Map<String, String> ask) {
        Level level = g.level;
        Player p = g.player;
        Trigger elder = OverworldQuests.elder(level);
        if (elder == null) return "{\"error\":\"not in the outdoor level\"}";
        List<OverworldQuests.Quest> chain = OverworldQuests.read(elder);
        String apples = "", wood = "", pond = "", hill = "";
        for (OverworldQuests.Quest q : chain) {
            if (q.key.startsWith(APPLES)) apples = q.key;
            else if (q.key.startsWith(WOOD)) wood = q.key;
            else if (q.key.startsWith(POND)) pond = q.key;
            else if (OverworldQuests.VISIT.equals(q.type)) hill = q.key;
        }
        List<Breakable> trees = standing(level);
        StringBuilder out = new StringBuilder("{");
        String stand = ask.get("stand");
        if (stand != null) {
            float[] to = null;
            float bearing = 270f, back = 0f;
            if ("tree".equals(stand) || "lot".equals(stand) && wood.isEmpty()) {
                Breakable near = null;
                for (Breakable t : trees) if (near == null || Math.hypot(t.x - p.x, t.y - p.y) < Math.hypot(near.x - p.x, near.y - p.y)) near = t;
                if (near != null) {
                    // From the south where the ground is open, else from another side: facing it, within a blade's reach.
                    float[][] sides = {{0f, 1f, 270f}, {1f, 0f, 180f}, {-1f, 0f, 0f}, {0f, -1f, 90f}};
                    for (float[] s : sides) {
                        Tile t = level.getTileOrNull((int) Math.floor(near.x + s[0] * 0.62f), (int) Math.floor(near.y + s[1] * 0.62f));
                        if (t == null || t.blockMotion || t.data != null && t.data.isWater) continue;
                        if (level.checkEntityCollision(near.x + s[0] * 0.62f, near.y + s[1] * 0.62f, near.z, p.collision, near) != null) continue;
                        to = new float[] {near.x + s[0] * 0.62f, near.y + s[1] * 0.62f};
                        bearing = s[2];
                        break;
                    }
                    out.append("\"tree\":").append(String.format(Locale.ROOT, "[%.2f,%.2f],\"treeHp\":%d,", near.x, near.y, near.hp));
                }
            } else if ("lot".equals(stand)) {
                int[] c = OverworldBoard.groundAt(wood);
                to = new float[] {c[0] + 0.5f, c[1] + 7.5f};
            } else if ("log".equals(stand) || "apple".equals(stand)) {
                String name = "log".equals(stand) ? LOG : OverworldBoard.LYING[0][0];
                Entity near = null;
                for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
                    Entity e = list.get(i);
                    if (!(e instanceof Item) || !e.isActive || !name.equals(((Item) e).name)) continue;
                    if (near == null || Math.hypot(e.x - p.x, e.y - p.y) < Math.hypot(near.x - p.x, near.y - p.y)) near = e;
                }
                if (near != null) to = new float[] {near.x, near.y + 0.5f};
            } else if ("pond".equals(stand) && !pond.isEmpty()) {
                Object[] w = OverworldCreatures.where(pond);
                to = new float[] {(Integer) w[0] + 0.5f, (Integer) w[1] + 6.5f};
            } else if ("hill".equals(stand)) {
                to = visitAt(level, hill);
                back = Main.number(ask.get("off"), 0);
                if (to != null) to = new float[] {to[0], to[1] + back};
            } else if ("hermit".equals(stand)) {
                for (int i = 0; i < level.entities.size; i++) if (OverworldBoard.HERMIT.equals(level.entities.get(i).id)) to = new float[] {level.entities.get(i).x, level.entities.get(i).y + 1.2f};
            } else if ("elder".equals(stand)) to = new float[] {elder.x, elder.y + 1.2f};
            if (to != null) {
                Main.instance.place(p, 0, to[0], to[1], Float.NaN, bearing, "lot".equals(stand) ? -4f : 0f, false);
                out.append(String.format(Locale.ROOT, "\"stood\":[%.2f,%.2f],", to[0], to[1]));
            } else out.append("\"stood\":null,");
        }
        OverworldQuestWatch.Task held = OverworldQuestWatch.held(p);
        if (ask.containsKey("lose") && held != null && OverworldBoard.DELIVER.equals(held.type)) for (Item it : OverworldBoard.carried(p, held.what)) p.removeFromInventory(it);
        if (ask.containsKey("drop") && held != null && OverworldBoard.DELIVER.equals(held.type)) for (Item it : OverworldBoard.carried(p, held.what)) {
            p.removeFromInventory(it);
            p.dropItem(it, level, 0f);
        }
        if (ask.containsKey("room")) out.append("\"used\":").append(makeRoom(p, Main.number(ask.get("room"), 3))).append(',');
        if (ask.containsKey("hp")) for (Breakable t : trees) t.hp = Math.max(1, Main.number(ask.get("hp"), HITS));
        if (ask.containsKey("pick")) {
            int used = 0;
            List<Item> near = new ArrayList<Item>();
            for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (e instanceof Item && e.isActive && (LOG.equals(((Item) e).name) || held != null && held.what.equals(((Item) e).name) || OverworldBoard.LYING[0][0].equals(((Item) e).name)) && Math.hypot(e.x - p.x, e.y - p.y) <= 1.1) near.add((Item) e);
            }
            for (Item it : near) {
                it.use(p, 0f, 0f);
                if (!it.isActive) used++;
            }
            out.append("\"picked\":").append(used).append(',');
        }
        int[] lot = OverworldBoard.groundAt(wood), ground = OverworldBoard.groundAt(apples);
        Object[] pondAt = OverworldCreatures.where(pond);
        float[] look = hill.isEmpty() ? null : visitAt(level, hill);
        out.append("\"story\":").append(OverworldStory.act(g));
        out.append(",\"woodlot\":").append(lot == null ? "null" : "[" + lot[0] + "," + lot[1] + "]").append(",\"trees\":").append(trees.size());
        out.append(",\"logsLying\":").append(lying(level, LOG)).append(",\"logsCarried\":").append(OverworldBoard.count(p, LOG));
        out.append(",\"apples\":").append(ground == null ? "null" : "[" + ground[0] + "," + ground[1] + "]").append(",\"applesLying\":").append(lying(level, OverworldBoard.LYING[0][0])).append(",\"applesCarried\":").append(OverworldBoard.count(p, OverworldBoard.LYING[0][0]));
        out.append(",\"pond\":").append(pondAt == null ? "null" : "[" + pondAt[0] + "," + pondAt[1] + "]").append(",\"pondId\":").append(DevServer.quote(pond)).append(",\"slimes\":").append(pond.isEmpty() ? 0 : OverworldCreatures.living(level, pond));
        Item tablet = null;
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) if (list.get(i) instanceof Item && list.get(i).isActive && TABLET.equals(((Item) list.get(i)).name)) tablet = (Item) list.get(i);
        out.append(",\"tabletAt\":").append(tablet == null ? "null" : String.format(Locale.ROOT, "[%.2f,%.2f,%.2f]", tablet.x, tablet.y, tablet.z)).append(",\"tabletCarried\":").append(OverworldBoard.count(p, TABLET));
        out.append(",\"hill\":").append(look == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f]", look[0], look[1])).append(",\"hillName\":").append(DevServer.quote(hill.isEmpty() ? "" : visitName(level, hill)))
                .append(",\"hillKey\":").append(DevServer.quote(hill)).append(",\"castleSite\":").append(site(level) != null);
        out.append(",\"chores\":[");
        int n = 0, left = 0;
        for (OverworldQuests.Quest q : chain) {
            if (!chore(q)) continue;
            if (q.state < 2) left++;
            out.append(n++ > 0 ? "," : "").append("{\"type\":").append(DevServer.quote(q.type)).append(",\"key\":").append(DevServer.quote(q.key)).append(",\"what\":").append(DevServer.quote(q.what))
                    .append(",\"need\":").append(q.need).append(",\"state\":").append(q.state).append(",\"reward\":").append(q.reward).append(",\"pays\":").append(DevServer.quote(OverworldQuests.pays(q))).append('}');
        }
        out.append("],\"left\":").append(left).append(",\"choresDone\":").append(done);
        out.append(String.format(Locale.ROOT, ",\"player\":[%.2f,%.2f,%.2f]", p.x, p.y, p.z));
        return out.append('}').toString();
    }
}
