package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.ParticleEmitter;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.WorldChunk;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.EntityManager;
import com.interrupt.managers.TileManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The story's castle outdoors (docs/STORY.md): the hill it rises out of, the castle risen, its four wards broken one by one
 * as places are laid to rest, and its gate.
 *
 * The hill. With the land, a place is chosen on high ground NEAR to FAR squares' walk from the town, dry and big
 * enough for a castle 23 squares across (BIG), or for a keep of 17 (SMALL) where that does not fit. It is made flat, and
 * nothing else of the land is put on it. Until the day the ground splits only old stones stand there: the tops of a few
 * of its walls, a hand or two out of the grass. A track leads there, and where the land has fires one burns beside them.
 * Some way short of them, by the track, a lone stone stands on open ground (lookout): the elder's tablet lies before it
 * (OverworldWood), and from there the whole castle is seen as it rises (OverworldScene). A hidden trigger (SITE) marks the spot,
 * and nothing grows between it and the castle.
 *
 * The castle is built of raised squares, as the ruins and the town's houses are: a wall with a tower at each corner, a
 * gatehouse in its south side, and inside the walls no open ground at all: a keep against the north wall and roofed halls
 * all round it, lower than the walls, so from before it nothing of them is seen until a wall falls. The way in is the gate
 * itself: an arch in the gatehouse with a door at the back of it. stage(game, 0) raises it out of the ground: every square
 * of it comes up together over RISE seconds, as one block from below, the towers' tops first (the game builds the pieces
 * of the map it changes again each step, as it does for its own lifts). Each tower carries a ward, a cold fire.
 * stage(game, n) breaks the first n: the tower's fire goes out, its top falls in and a length of the wall beside it falls
 * to rubble, with the edge of the hall behind (never low enough to climb). With the fourth, the rock that fills the gate
 * is taken away and the game's warp is put under its arch, to a castle of ours (Overworld.behind).
 *
 * Behind the gate is a castle of FLOORS small floors, gone up from it, whose people are the game's dead
 * (Settings.dead), and at the top of it its lord (lord): the game's one boss, with twice his life, and four of his dead about him. No orb is kept there
 * (arrived). With him slain and the story ended the castle is the town's (ours): fires burn on its towers where the wards
 * were, and some of the town's folk are camped on the flat ground before its gate, round the fire that has burned there
 * since before it rose (where a death is not the end: in a One Life land there is none).
 *
 * Its record is a hidden trigger of its own (CASTLE), saved with the outdoor level:
 *
 *   castle 1|x|y|half|ground|sky|stage|walk|key|ours      stage: -1 not risen, 0 risen, 1 to 4 that many wards broken;
 *                                                         ours: 1 once it is the town's
 *
 * What stands at each stage is worked out from the record alone (plan), so a game loaded at any stage, and stage asked
 * for twice, or for a later one before an earlier, all come to the same castle. A game saved while it was rising is
 * finished as it is loaded (settle).
 */
final class OverworldCastle {
    /** The record's trigger, where to stand to look, the gate's blocker, its door, the wards' lights, the torches of the open gate, the fire before it, and the first of the towers' lights once the castle is the town's. */
    static final String CASTLE = "dfo-castle", SITE = "dfo-castle-site", GATE = "dfo-castle-gate", LEAF = "dfo-castle-door", WARD = "dfo-castle-ward-", TORCH = "dfo-castle-torch",
            FIRE = OverworldDeath.FIRE + "castle", LIT = "dfo-castle-lit", FOLK = "dfo-castle-folk-", LORD = "dfo-castle-lord";
    static final String NAME = "The Risen Castle";
    /** Half the castle's width (the squares from -half to half): the castle, and the keep for a hill too small for it. */
    static final int BIG = 11, SMALL = 8;
    /** How much flat ground lies round its walls, the walk from the town it is looked for at (FURTHEST only where there is none by FAR), and the floors behind its gate. */
    static final int APRON = 3, FLOORS = 4;
    static final float NEAR = 35f, FAR = 60f, FURTHEST = 90f;
    /** The most the ground of its hill may differ before it is made flat. */
    static final float STEEPEST = 6f;
    /** How long it takes to rise, in seconds, and how many times a second its squares are moved. */
    static final float RISE = 8f, STEPS = 30f;
    static final int WARDS = 4;

    /** What a square of the castle's ground is. */
    private static final byte LAND = 0, HALL = 1, WALL = 2, TOWER = 3, GATEHOUSE = 4, KEEP = 5, PASSAGE = 6, DOOR = 7, RUBBLE = 8, BROKEN = 9, STONE = 10;
    /** The towers, by the ward each carries (which breaks first to last): south-west, north-east, north-west, south-east. */
    private static final int[][] TOWERS = {{-1, 1}, {1, -1}, {-1, -1}, {1, 1}};
    private static final String[] TOWER_NAMES = {"south-west", "north-east", "north-west", "south-east"};
    /** The game's pictures: plain stone, stone with dark courses, carved stone, mossy stone, flagstones, cobbles, rubble, the halls' roofs. */
    private static final int STONE_WALL = 0, DARK_WALL = 7, CARVED = 17, MOSSY = 28, FLAGS = 22, GREEN_FLAGS = 30, COBBLES = 2, RUBBLE_TOP = 33, ROOF = 54;
    /** The halls inside the walls: how high their eaves are over the ground, and how much their roofs rise a square: those down each side, and the one between the keep and the gate. */
    private static final float EAVES = 2.8f, SIDE_ROOF = 0.6f, MIDDLE_ROOF = 0.4f;

    private OverworldCastle() {
    }

    /** Whether a travel path is the castle's: no other way down leads to one. */
    static boolean key(String travelPath) {
        return travelPath != null && travelPath.startsWith(Overworld.KEY + Settings.CASTLE + "-");
    }

    // ------------------------------------------------------------------------------------------------ the record

    static final class Record {
        int x, y, r, stage = -1;
        float ground, sky, walk;
        String key = "";
        boolean ours;

        String write() {
            return "castle 1|" + x + '|' + y + '|' + r + '|' + ground + '|' + sky + '|' + stage + '|' + walk + '|' + key + '|' + (ours ? 1 : 0);
        }

        static Record read(String text) {
            if (text == null || !text.startsWith("castle 1|")) return null;
            String[] p = text.split("\\|", -1);
            if (p.length < 9) return null;
            Record c = new Record();
            try {
                c.x = Integer.parseInt(p[1]);
                c.y = Integer.parseInt(p[2]);
                c.r = Integer.parseInt(p[3]);
                c.ground = Float.parseFloat(p[4]);
                c.sky = Float.parseFloat(p[5]);
                c.stage = Math.max(-1, Math.min(WARDS, Integer.parseInt(p[6])));
                c.walk = Float.parseFloat(p[7]);
                c.key = p[8];
                c.ours = p.length > 9 && "1".equals(p[9]);
            } catch (NumberFormatException wrong) {
                Main.log("the castle's record can't be read: " + wrong);
                return null;
            }
            return c;
        }

        /** The squares where its ward's fire burns over tower w (1 to 4), and its light beside the tower's outer corner. */
        float[] ward(int w) {
            int su = TOWERS[w - 1][0], sv = TOWERS[w - 1][1];
            return new float[] {x + 0.5f + su * (r - 1), y + 0.5f + sv * (r - 1), ground + 7.6f,
                    (su > 0 ? x + r + 1 : x - r) + 0.7f * su, (sv > 0 ? y + r + 1 : y - r) + 0.7f * sv, ground + 5.5f};
        }
    }

    private static Level foundIn;
    private static Trigger found;

    static Trigger trigger(Level level) {
        if (level == null) return null;
        if (foundIn == level) return found;   // looked for once a level: a land with no castle is not gone through every frame
        foundIn = level;
        found = null;
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e instanceof Trigger && CASTLE.equals(e.id)) found = (Trigger) e;
        }
        return found;
    }

    /** The castle's record in the outdoor level, or null: no castle there. */
    static Record record(Level level) {
        Trigger t = Overworld.named(level) ? trigger(level) : null;
        return t == null ? null : Record.read(t.triggerValue);
    }

    private static void write(Level level, Record c) {
        Trigger t = trigger(level);
        if (t == null) return;
        t.triggerValue = c.write();
        level.needsSaving = true;
    }

    // ------------------------------------------------------------------------------------------------ the hill

    private static OverworldLand sitedFor;
    private static Record sited;
    /** A sweep of seeds (main): the land is made only as far as the castle's site, and what was found kept here. */
    private static boolean sweeping;

    private static final class Swept extends RuntimeException {
        final Record found;

        Swept(Record found) {
            super(null, null, false, false);
            this.found = found;
        }
    }

    /**
     * With the land, once the town has its place and the walk from it is known (walk: squares on foot from the town to
     * each square, Float.MAX_VALUE where there is no way), before the entrances and the places of interest are given theirs.
     */
    /** The hill kept for it in a land being made: its middle square; null in a land with none. */
    static int[] hill(OverworldLand l) {
        return sitedFor == l && sited != null ? new int[] {sited.x, sited.y} : null;
    }

    static void site(OverworldLand l, float[] walk) {
        sitedFor = l;
        sited = null;
        int[] at = null;
        int r = BIG;
        float[] most = limit(l, 1f), least = limit(l, -1f);
        // First ground that can be made flat at its top; then a hill cut down to a height that fits; then one further out.
        for (int n = 0; n < 6 && at == null; n++) {
            r = n % 2 == 0 ? BIG : SMALL;
            at = find(l, walk, most, least, r, n < 4 ? FAR : FURTHEST, n >= 2);
        }
        if (at == null) {
            Main.log("no hill for the story's castle in this land");
            if (sweeping) throw new Swept(null);
            return;
        }
        Record c = new Record();
        c.x = at[0];
        c.y = at[1];
        c.r = r;
        c.walk = walk[l.sq(c.x, c.y + r + 2)];
        c.ground = at[2] + 0.5f;
        if (sweeping) throw new Swept(c);
        cut(l, c);
        c.ground = l.flatten(c.x, c.y, r + APRON, true);
        // Nothing else is put where the castle will stand (no tree, rock, lair or camp), and every road and track goes round it.
        for (int v = -r - 1; v <= r + 1; v++) for (int u = -r - 1; u <= r + 1; u++) l.blocked[l.sq(c.x + u, c.y + v)] = true;
        c.key = Overworld.KEY + Settings.CASTLE + "-" + FLOORS + "-" + Math.abs(Dungeon.mix(l.seed, 800, 0) % 1000000L) + "-99";
        sited = c;
    }

    /**
     * The best place for a castle of this half-width: the walk to before its gate NEAR to far, clear of the town and of any
     * water, and of those the highest ground that stands most above what is round it. The hill is made flat at its highest
     * corner, crags on it and all, and the ground round it raised to meet it (OverworldLand.ease): so nowhere that would
     * lift the river or the town with it. With cut, it may be made flat lower than that (cut), at the highest that fits.
     * Its place, and its ground's height (less a half).
     */
    private static int[] find(OverworldLand l, float[] walk, float[] most, float[] least, int r, float far, boolean cut) {
        int n = l.N, reach = r + APRON, edge = 16 + reach;
        float best = -Float.MAX_VALUE;
        int[] at = null;
        for (int y = edge; y < n - edge; y++) {
            for (int x = edge; x < n - edge; x++) {
                float d = walk[l.sq(x, y + r + 2)];
                if (d < NEAR || d > far || Math.hypot(x - l.townX, y - l.townY) < 22 + reach) continue;
                float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE, cap = Float.MAX_VALUE, floor = -Float.MAX_VALUE, crags = 0f;
                boolean fits = true;
                for (int dy = -reach - 1; dy <= reach + 1 && fits; dy++) {
                    for (int dx = -reach - 1; dx <= reach + 1; dx++) {
                        int i = l.sq(x + dx, y + dy);
                        if (l.river[i] || l.waterDist[i] == 0) {
                            fits = false;
                            break;
                        }
                        if (Math.abs(dx) > reach || Math.abs(dy) > reach) continue;
                        if (l.lift[i] != 0f) crags++;
                    }
                }
                if (!fits) continue;
                for (int cy = y - reach; cy <= y + reach + 1; cy++) for (int cx = x - reach; cx <= x + reach + 1; cx++) {
                    int c = l.at(cx, cy);
                    lo = Math.min(lo, l.corner[c]);
                    hi = Math.max(hi, l.corner[c]);
                    cap = Math.min(cap, most[c]);
                    floor = Math.max(floor, least[c]);
                }
                float flat = (float) Math.ceil(hi - 0.5f) + 0.5f;
                if (cut) flat = Math.min(flat, (float) Math.floor(cap - 0.5f) + 0.5f);
                else if (hi - lo > STEEPEST) continue;
                if (flat > cap || flat < floor || flat < Overworld.WATER + 0.6f) continue;
                float round = 0f;
                int count = 0;
                for (int dy = -reach - 9; dy <= reach + 9; dy += 3) for (int dx = -reach - 9; dx <= reach + 9; dx += 3) {
                    if (!l.inside(x + dx, y + dy, 0)) continue;
                    round += l.mean(x + dx, y + dy);
                    count++;
                }
                float score = flat + 1.5f * (flat - round / Math.max(1, count)) - 0.8f * (cut ? Math.abs(hi - flat) + Math.abs(flat - lo) : hi - lo) - 4f * crags / ((2 * reach + 1) * (2 * reach + 1)) + 0.4f * l.roll(x, y, 470);
                if (score > best) {
                    best = score;
                    at = new int[] {x, y, Math.round(flat - 0.5f)};
                }
            }
        }
        return at;
    }

    /** The ground round a hill whose top is taken off, no steeper than the land is (nothing if its flat is its highest corner). */
    private static void cut(OverworldLand l, Record c) {
        int reach = c.r + APRON;
        for (int cy = 0; cy <= l.N; cy++) for (int cx = 0; cx <= l.N; cx++) {
            int dx = Math.max(0, Math.max(c.x - reach - cx, cx - c.x - reach - 1)), dy = Math.max(0, Math.max(c.y - reach - cy, cy - c.y - reach - 1)), slant = Math.min(dx, dy);
            float top = c.ground + Overworld.STEEP * (Math.max(dx, dy) - slant + 1.41f * slant);
            int i = l.at(cx, cy);
            if (l.corner[i] > top) l.corner[i] = top;
        }
        l.corner[l.at(c.x, c.y)] = c.ground;   // flatten makes it flat at its highest corner
    }

    /**
     * The highest each corner of the land could be made (way 1), or the lowest (way -1), without the slope that meets it
     * (OverworldLand.ease: STEEP a square) moving the river's bed or the town. A lake may lose a little of its shore, as to
     * an entrance.
     */
    private static float[] limit(OverworldLand l, float way) {
        int n = l.N, w = n + 1;
        float[] most = new float[w * w];   // the lowest worked out as the highest, upside down
        java.util.Arrays.fill(most, 1000f);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            if (!l.river[l.sq(x, y)] && (Math.abs(x - l.townX) > 15 || Math.abs(y - l.townY) > 15)) continue;
            for (int c : new int[] {l.at(x, y), l.at(x + 1, y), l.at(x, y + 1), l.at(x + 1, y + 1)}) most[c] = way * l.corner[c] + 0.01f;
        }
        float straight = Overworld.STEEP, across = straight * 1.41f;
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) {
            int c = x + y * w;
            if (x > 0) most[c] = Math.min(most[c], most[c - 1] + straight);
            if (y > 0) most[c] = Math.min(most[c], most[c - w] + straight);
            if (x > 0 && y > 0) most[c] = Math.min(most[c], most[c - w - 1] + across);
            if (x < n && y > 0) most[c] = Math.min(most[c], most[c - w + 1] + across);
        }
        for (int y = n; y >= 0; y--) for (int x = n; x >= 0; x--) {
            int c = x + y * w;
            if (x < n) most[c] = Math.min(most[c], most[c + 1] + straight);
            if (y < n) most[c] = Math.min(most[c], most[c + w] + straight);
            if (x < n && y < n) most[c] = Math.min(most[c], most[c + w + 1] + across);
            if (x > 0 && y < n) most[c] = Math.min(most[c], most[c + w - 1] + across);
        }
        if (way < 0f) for (int i = 0; i < most.length; i++) most[i] = -most[i];
        return most;
    }

    /** Whether a place is far enough from the castle's hill for something else to be put there (OverworldLand.farFrom). */
    static boolean clearOf(OverworldLand l, int x, int y, float apart) {
        return sitedFor != l || sited == null || Math.hypot(x - sited.x, y - sited.y) >= Math.max(apart, sited.r + 14f);
    }

    /**
     * With the land, once its squares, its roads and the town are made and before anything grows: the hill kept for the
     * castle, the old stones on it, a track to it, where to stand to look, the fire beside it, and the record.
     */
    static void build(OverworldLand l) {
        Record c = sitedFor == l ? sited : null;
        if (c == null) return;
        c.sky = l.lowest + Overworld.SKY;
        Level level = l.level;
        int r = c.r;
        List<Integer> way = track(l, c);
        // The flat ground round it is kept clear too, and the way up to its gate: the story's woodlot looks for just such ground.
        for (int v = -r - APRON - 1; v <= r + APRON + 1; v++) for (int u = -r - APRON - 1; u <= r + APRON + 1; u++) l.blocked[l.sq(c.x + u, c.y + v)] = true;
        Plan stones = plan(c, -1);
        apply(level, c, stones, null, 1f);
        java.util.Random dice = new java.util.Random(Dungeon.mix(l.seed, 801, 0));
        for (int v = -r; v <= r; v++) for (int u = -r; u <= r; u++) {
            if (stones.kind[stones.at(u, v)] != STONE) continue;
            int i = l.sq(c.x + u, c.y + v);
            l.clean[i] = true;
            l.biome[i] = OverworldLand.BUILT;
            // Fallen stone beside some of them.
            int nu = u + dice.nextInt(3) - 1, nv = v + dice.nextInt(3) - 1;
            if (dice.nextFloat() < 0.3f && Math.abs(nu) <= r && Math.abs(nv) <= r && stones.kind[stones.at(nu, nv)] == LAND)
                l.prop("Misc Meshes", "Rock Debris", c.x + nu + 0.5f, c.y + nv + 0.5f, c.ground, dice.nextFloat() * 360f, true);
        }
        lookout(l, c, way);
        level.entities.add(hidden(CASTLE, c.x + 0.5f, c.y + 0.5f, c.ground - 50f, c.write()));
        foundIn = null;
        // A fire to rest by, as by every way down, where a death is not the end (OverworldDeath): beside the way up.
        if (OverworldDeath.known(l.o.death) && !OverworldDeath.ONE.equals(l.o.death)) {
            float fx = c.x + 4.5f, fy = c.y + r + 2.5f;
            l.prop("Generator", "Campfire", fx, fy, c.ground, 0f, true);
            level.entities.add(new Light(fx, fy, c.ground + 0.9f, new Color(1f, 0.6f, 0.3f, 1f), 5f, false, false));
            level.entities.add(restFire(FIRE, "the old stones", fx, fy, fx - 1f, fy, c.ground));
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) l.clean[l.sq((int) fx + dx, (int) fy + dy)] = true;
        }
        Main.log(String.format(Locale.ROOT, "the story's castle: a hill for a %s at (%d, %d), ground %.1f, %.0f squares' walk from the town, behind its gate %s",
                r >= BIG ? "castle" : "keep", c.x, c.y, c.ground, c.walk, c.key));
    }

    /** A fire's trigger to rest by (OverworldDeath): what it is by, and where to stand. */
    private static Trigger restFire(String id, String by, float fx, float fy, float standX, float standY, float ground) {
        Trigger fire = hidden(id, fx, fy, ground + 0.5f, by + '|' + standX + '|' + standY);
        fire.triggerType = Trigger.TriggerType.USE;
        fire.useVerb = "Rest by the fire";
        fire.triggerResets = true;
        fire.triggerResetTime = 0.4f;
        fire.isSolid = true;
        fire.collision.set(0.3f, 0.3f, 0.9f);
        return fire;
    }

    private static Trigger hidden(String id, float x, float y, float z, String value) {
        Trigger t = new Trigger();
        t.id = id;
        t.triggersId = null;
        t.hidden = true;
        t.isSolid = false;
        t.useVerb = "";
        t.collision.set(0.01f, 0.01f, 0.01f);
        t.x = x;
        t.y = y;
        t.z = z;
        t.triggerValue = value;
        return t;
    }

    /** How far before the castle's walls the lookout is, at the least, at the most, and best. */
    private static final int LOOK_NEAR = 9, LOOK_FAR = 21, LOOK_BEST = 14;

    /**
     * The lookout: a lone stone beside the track, the castle's whole front before it with nothing between that hides it, and
     * the ground from one to the other kept bare. Where no such place is found, it is before the gate, as near as can be.
     */
    private static void lookout(OverworldLand l, Record c, List<Integer> way) {
        int n = l.N, r = c.r, bx = -1, by = -1;
        float best = -Float.MAX_VALUE;
        float[] walk = OverworldWood.walk(l);
        int out = r + LOOK_FAR;
        for (int y = c.y - out; y <= c.y + out; y++) for (int x = c.x - out; x <= c.x + out; x++) {
            if (!l.inside(x, y, 6)) continue;
            int j = l.sq(x, y);
            if (l.blocked[j] || l.track[j] || l.wet(x, y) || l.river[j] || l.level.tiles[j] == null || l.level.tiles[j].blockMotion || walk[j] > c.walk + 40f) continue;
            byte b = l.biome[j];
            if (b == OverworldLand.ROAD || b == OverworldLand.TOWN || b == OverworldLand.BUILT || b == OverworldLand.WATER) continue;
            int wall = Math.max(Math.abs(x - c.x), Math.abs(y - c.y)) - r;
            if (wall < LOOK_NEAR || wall > LOOK_FAR || l.high(x, y) - l.low(x, y) > 0.6f) continue;
            float off = 99f, rise = behind(l, c, x, y);
            for (int i : way) off = Math.min(off, (float) Math.hypot(i % n - x, i / n - y));
            // The foot of the walls may be behind the brow of the hill, as it is from anywhere below it; not much more.
            float score = -0.12f * Math.abs(wall - LOOK_BEST) - 0.3f * rise - 2f * Math.max(0f, rise - 1.2f) + (y > c.y + r ? 0.8f : 0f) - 0.8f * (l.high(x, y) - l.low(x, y)) - 0.06f * Math.max(0f, off - 2f) - 0.01f * walk[j] + 0.1f * l.roll(x, y, 480);
            score -= 0.35f * Math.max(0f, 28f - (float) Math.hypot(x - l.townX, y - l.townY));   // out of the town, not at its gate
            for (Overworld.Entrance e : l.o.entrances) if (between(c, x, y, e.x, e.y)) score -= 3f;
            for (int[] p : l.ruins) if (between(c, x, y, p[0], p[1])) score -= 3f;
            for (int[] p : l.places) if (between(c, x, y, p[0], p[1])) score -= 3f;
            if (score <= best) continue;
            best = score;
            bx = x;
            by = y;
        }
        if (bx < 0) {
            l.level.entities.add(hidden(SITE, c.x + 0.5f, c.y + r + 2.5f, c.ground + 0.5f, ""));
            Main.log("the castle's lookout: nowhere by its track, so before its gate");
            return;
        }
        // Bare ground between, that a way may still cross: no tree hides the castle, and none stands close by.
        for (int y = Math.min(by, c.y) - r - 4; y <= Math.max(by, c.y) + r + 4; y++) for (int x = Math.min(bx, c.x) - r - 4; x <= Math.max(bx, c.x) + r + 4; x++) {
            if (!l.inside(x, y, 1) || l.blocked[l.sq(x, y)] || Math.hypot(x - bx, y - by) > 2.6 && !between(c, bx, by, x, y)) continue;
            byte b = l.biome[l.sq(x, y)];
            if (b == OverworldLand.ROAD || b == OverworldLand.TOWN || b == OverworldLand.BUILT || b == OverworldLand.WATER) continue;
            l.blocked[l.sq(x, y)] = true;
            l.track[l.sq(x, y)] = true;
        }
        float x = bx + 0.5f, y = by + 0.5f, toX = c.x + 0.5f - x, toY = c.y + 0.5f - y, len = (float) Math.hypot(toX, toY);
        l.level.entities.add(hidden(SITE, x, y, l.level.tiles[l.sq(bx, by)].getFloorHeight(x, y) + 0.5f, ""));
        // The stone on the side away from the castle, its broad face to whoever looks from there.
        float px = x - 0.75f * toX / len, py = y - 0.75f * toY / len;
        l.prop("Misc Meshes", "Obelisk", px, py, l.level.tiles[l.sq((int) Math.floor(px), (int) Math.floor(py))].getFloorHeight(px, py), (float) Math.toDegrees(Math.atan2(toX, toY)), true);
        Main.log(String.format(Locale.ROOT, "the castle's lookout: (%d, %d), %d squares before its walls, %.2f of it behind a rise", bx, by, Math.max(Math.abs(bx - c.x), Math.abs(by - c.y)) - r, behind(l, c, bx, by)));
    }

    /** How far the ground between a square and the castle comes up over the line from an eye there to the foot of its walls. */
    private static float behind(OverworldLand l, Record c, int x, int y) {
        float eye = l.mean(x, y) + 0.65f, most = 0f;
        for (int side = -1; side <= 1; side++) {
            // To the middle of it and to each side, along its nearer walls.
            float dx = c.x - x, dy = c.y - y, len = (float) Math.hypot(dx, dy), tx = dx - side * dy / len * c.r * 0.8f, ty = dy + side * dx / len * c.r * 0.8f, far = (float) Math.hypot(tx, ty);
            for (float d = 1f; d < far; d += 0.5f) {
                int sx = (int) Math.floor(x + 0.5f + tx * d / far), sy = (int) Math.floor(y + 0.5f + ty * d / far);
                if (Math.abs(sx - c.x) <= c.r && Math.abs(sy - c.y) <= c.r) break;
                most = Math.max(most, l.high(sx, sy) - (eye + (c.ground + 0.8f - eye) * d / far));
            }
        }
        return most;
    }

    /** Whether a square lies in what is seen of the castle from another: a wedge from the eye to both sides of it. */
    private static boolean between(Record c, int fromX, int fromY, int x, int y) {
        float dx = c.x - fromX, dy = c.y - fromY, len = (float) Math.hypot(dx, dy), along = ((x - fromX) * dx + (y - fromY) * dy) / len, off = Math.abs((x - fromX) * dy - (y - fromY) * dx) / len;
        return along > 0f && along < len && off <= 1.5f + (c.r + 2f) * along / Math.max(1f, len - c.r);
    }

    /** An old track from the nearest road to before the gate, as the ruins have; its squares. */
    private static List<Integer> track(OverworldLand l, Record c) {
        int n = l.N, fx = c.x, fy = c.y + c.r + 3, best = -1;
        double near = Double.MAX_VALUE;
        for (int i = 0; i < l.biome.length; i++) {
            if (l.biome[i] != OverworldLand.ROAD && l.biome[i] != OverworldLand.TOWN) continue;
            double d = Math.hypot(i % n - fx, i / n - fy);
            if (d < near) {
                near = d;
                best = i;
            }
        }
        if (best < 0) return new ArrayList<Integer>();
        List<Integer> track = l.route(best % n, best / n, fx, fy, false);
        l.bridge(track);
        for (int i : track) {
            int x = i % n, y = i / n;
            if (l.biome[i] == OverworldLand.ROAD || l.biome[i] == OverworldLand.TOWN || l.biome[i] == OverworldLand.BUILT || l.biome[i] == OverworldLand.WATER) continue;
            l.clean[i] = true;
            l.blocked[i] = true;   // nor is anything put on the way up: the woodlot and the pond are, after this
            l.track[i] = true;
            if (l.roll(x, y, 51) < 0.7f) l.level.tiles[i].floorTex = (byte) (l.roll(x, y, 52) < 0.5f ? 41 : 49);
            l.trackSquares++;
        }
        return track;
    }

    // ------------------------------------------------------------------------------------------------ what stands there

    /** What stands on each square from -r - 1 to r + 1 round the castle's middle, at a stage. */
    private static final class Plan {
        final int r, side;
        final byte[] kind;
        /** How high over the hill's ground a square's top is, and its four corners' own heights over that (NE, NW, SE, SW, as the game's slopes). */
        final float[] top, jag;

        Plan(int r) {
            this.r = r;
            side = 2 * r + 3;
            kind = new byte[side * side];
            top = new float[side * side];
            jag = new float[side * side * 4];
        }

        int at(int u, int v) {
            return u + r + 1 + (v + r + 1) * side;
        }

        byte kind(int u, int v) {
            return Math.abs(u) > r + 1 || Math.abs(v) > r + 1 ? LAND : kind[at(u, v)];
        }

        boolean roofed(int u, int v) {
            byte k = kind(u, v);
            return k == PASSAGE || k == DOOR;
        }

        boolean stone(int i) {
            return kind[i] != LAND;
        }
    }

    private static int keepHalf(int r) {
        return r >= BIG ? 4 : 3;
    }

    private static float keepTop(int r) {
        return r >= BIG ? 9f : 8f;
    }

    /** What a square of the whole castle is. */
    private static byte whole(int r, int u, int v) {
        int a = Math.abs(u), b = Math.abs(v), w = r - 1;
        if (a > r || b > r) return LAND;
        if (a >= r - 2 && b >= r - 2) return TOWER;
        if (v >= w && a <= 3) return v == r && a <= 1 ? PASSAGE : v == w && a == 0 ? DOOR : GATEHOUSE;   // an arch, and a door at the back of it
        if (a > w || b > w) return LAND;
        if (a == w || b == w) return WALL;
        if (a <= keepHalf(r) && v <= -2) return KEEP;
        return HALL;
    }

    /**
     * How high the halls' roofs are over their eaves at a corner cu of the hall square u: a ridge runs north and south down
     * the hall on each side and down the one between the keep and the gate, with a valley where two of them meet.
     */
    private static float roof(int r, int u, int cu) {
        int k = keepHalf(r), from = u > k ? k + 1 : u < -k ? 2 - r : -k, to = u > k ? r - 1 : u < -k ? -k : k + 1;
        return (Math.abs(u) > k ? SIDE_ROOF : MIDDLE_ROOF) * Math.min(cu - from, to - cu);
    }

    /** How high a square of the whole castle stands over the ground (a way through counted as the stone over it). */
    private static float height(int r, int u, int v, byte kind) {
        boolean merlon = ((u + v) & 1) == 0;
        switch (kind) {
            case WALL: return 4f + (merlon ? 0.5f : 0f);
            case TOWER: return 7f + (merlon && !(Math.abs(u) == r - 1 && Math.abs(v) == r - 1) ? 0.5f : 0f);
            case GATEHOUSE: return 6f + (merlon && v == r ? 0.5f : 0f);
            case PASSAGE: case DOOR: return 6f;
            case HALL: return EAVES;
            case KEEP: {
                int k = keepHalf(r);
                boolean rim = Math.abs(u) == k || v == -2 || v == -(r - 2);
                boolean turret = u <= -k + 1 && v <= -(r - 3);
                return keepTop(r) + (turret ? 1.5f : 0f) + (rim && merlon ? 0.5f : 0f);
            }
            default: return 0f;
        }
    }

    /** A number from 0 to 1 for a place of this castle, the same every time. */
    private static float roll(Record c, int x, int y, int salt) {
        long h = (c.x * 73856093L ^ c.y * 19349663L) * 0x9E3779B97F4A7C15L + x * 0xC2B2AE3D27D4EB4FL + y * 0x165667B19E3779F9L + salt * 0x27D4EB2F165667C5L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    /** The castle at a stage: -1 the old stones, 0 whole, 1 to 4 with that many wards broken. */
    private static Plan plan(Record c, int stage) {
        int r = c.r;
        Plan p = new Plan(r);
        for (int v = -r - 1; v <= r + 1; v++) {
            for (int u = -r - 1; u <= r + 1; u++) {
                byte k = whole(r, u, v);
                int i = p.at(u, v);
                if (stage < 0) {
                    // The old stones: the tops of some of its walls, most where its towers are.
                    float chance = k == TOWER ? 0.5f : k == GATEHOUSE ? 0.35f : k == WALL ? 0.16f : k == KEEP && (Math.abs(u) == keepHalf(r) || v == -3 || v == -(r - 2)) ? 0.3f : 0f;
                    if (roll(c, u, v, 1) >= chance) continue;
                    p.kind[i] = STONE;
                    p.top[i] = 0.3f + 0.95f * roll(c, u, v, 2);
                    rough(c, p, u, v, 0.22f);
                    continue;
                }
                p.kind[i] = k;
                p.top[i] = height(r, u, v, k);
                if (k == HALL) for (int n = 0; n < 4; n++) p.jag[i * 4 + n] = roof(r, u, u + (n & 1));
            }
        }
        for (int w = 1; w <= stage; w++) {
            int su = TOWERS[w - 1][0], sv = TOWERS[w - 1][1];
            // The tower's top fallen in.
            for (int b = r - 2; b <= r; b++) for (int a = r - 2; a <= r; a++) {
                int u = su * a, v = sv * b, i = p.at(u, v);
                p.kind[i] = BROKEN;
                p.top[i] = 5.2f + 1.3f * roll(c, u, v, 3);
                rough(c, p, u, v, 0.35f);
            }
            // The walls beside it fallen to rubble: lowest in the middle of each length, ragged at its ends.
            for (int[] at : fallen(r, w)) {
                int i = p.at(at[0], at[1]);
                p.kind[i] = RUBBLE;
                p.top[i] = (at[2] == 0 ? 2.7f : at[2] == 1 ? 1.9f : 1.45f) + 0.6f * roll(c, at[0], at[1], 4);
                rough(c, p, at[0], at[1], 0.3f);
                // And the edge of the hall behind it.
                int hu = at[0] - at[3], hv = at[1] - at[4], h = p.at(hu, hv);
                if (p.kind[h] != HALL) continue;
                p.kind[h] = RUBBLE;
                p.top[h] = 2.1f + 0.7f * roll(c, hu, hv, 4);
                rough(c, p, hu, hv, 0.3f);
            }
        }
        return p;
    }

    /**
     * The squares of wall that fall with ward w, each with how far it is from the end of its length, and which way is out:
     * a length of the side wall by its tower, and for the two towers in front the front wall as far as the gatehouse,
     * where someone coming up to the gate sees it.
     */
    private static List<int[]> fallen(int r, int w) {
        int su = TOWERS[w - 1][0], sv = TOWERS[w - 1][1], side = sv > 0 ? 3 : r >= BIG ? 6 : 4, front = sv > 0 ? r - 6 : 0;
        List<int[]> at = new ArrayList<int[]>();
        for (int n = 0; n < side; n++) at.add(new int[] {su * (r - 1), sv * (r - 3 - n), Math.min(n, side - 1 - n), su, 0});
        for (int n = 0; n < front; n++) at.add(new int[] {su * (r - 3 - n), r - 1, Math.min(n, front - 1 - n), 0, 1});
        return at;
    }

    /** A square's corners made uneven, each corner the same for the squares that share it. */
    private static void rough(Record c, Plan p, int u, int v, float by) {
        int i = p.at(u, v) * 4;
        p.jag[i] = by * (2f * roll(c, u, v, 9) - 1f);
        p.jag[i + 1] = by * (2f * roll(c, u + 1, v, 9) - 1f);
        p.jag[i + 2] = by * (2f * roll(c, u, v + 1, 9) - 1f);
        p.jag[i + 3] = by * (2f * roll(c, u + 1, v + 1, 9) - 1f);
    }

    /**
     * Makes the level's squares what a plan says. With a plan to rise from and how far it has risen (0 to 1), the castle
     * stands that far out of the ground: all of it lower by the same amount, nothing under what stood there before, its
     * ways through still stone. Whether any square's height changed.
     */
    private static boolean apply(Level level, Record c, Plan p, Plan from, float risen) {
        int r = p.r;
        boolean rising = from != null && risen < 1f;
        float sunk = rising ? (1f - risen) * (keepTop(r) + 2.5f) : 0f;
        boolean changed = false;
        for (int v = -r - 1; v <= r + 1; v++) {
            for (int u = -r - 1; u <= r + 1; u++) {
                int i = p.at(u, v);
                Tile t = level.getTileOrNull(c.x + u, c.y + v);
                if (t == null || t.renderSolid) continue;
                byte k = p.kind[i];
                float was = t.floorHeight + t.slopeNE + 2f * t.slopeNW + 3f * t.slopeSE + 5f * t.slopeSW + 7f * t.ceilHeight;
                if (rising) {
                    if (!p.stone(i)) continue;
                    float before = from.stone(i) ? from.top[i] : 0f, h = p.top[i] - sunk;
                    if (h <= before) {
                        if (!from.stone(i)) continue;
                        stone(t, c, from, i, from.top[i], true, c.sky);
                    } else stone(t, c, p, i, h, false, Math.max(c.sky, c.ground + h + 1.5f));
                    // Its pictures come up with it: they are drawn by the height in the world, so they are moved by what it still has to rise.
                    t.materials = null;
                    if (h > before) t.offsetBottomWallSurfaces(-sunk);
                } else if (k == LAND) {
                    // Open ground. Beside a way through, its sky comes down to the top of the stone over the way, so the
                    // wall the game draws over the way's roof is that stone and no higher (OverworldLand.entranceRocks).
                    float sky = c.sky;
                    for (int d = 0; d < 4; d++) {
                        int nu = u + DX[d], nv = v + DY[d];
                        if (p.roofed(nu, nv)) sky = c.ground + height(r, nu, nv, p.kind(nu, nv));
                    }
                    t.ceilHeight = Math.max(sky, t.floorHeight + 2f);
                } else if (k == PASSAGE || k == DOOR) {
                    float lintel = k == PASSAGE ? 2f : 1f;
                    int face = k == PASSAGE ? STONE_WALL : CARVED;
                    t.floorHeight = c.ground;
                    t.slopeNE = t.slopeNW = t.slopeSE = t.slopeSW = 0f;
                    t.floorTex = (byte) (k == PASSAGE ? COBBLES : FLAGS);
                    t.ceilTex = (byte) STONE_WALL;
                    t.wallTex = (byte) face;
                    t.wallBottomTex = (byte) face;
                    plain(t);
                    t.ceilHeight = c.ground + lintel;
                    t.ceilSlopeNE = t.ceilSlopeNW = t.ceilSlopeSE = t.ceilSlopeSW = 0f;
                    t.materials = null;
                } else {
                    float top = p.top[i], most = Math.max(Math.max(p.jag[i * 4], p.jag[i * 4 + 1]), Math.max(p.jag[i * 4 + 2], p.jag[i * 4 + 3]));
                    // Beside a way through, its own sky comes down to its top, or to the top of the stone over the way if that is
                    // higher: no wall is drawn from the sky to the way's roof.
                    float beside = 0f;
                    for (int d = 0; d < 4; d++) if (p.roofed(u + DX[d], v + DY[d])) beside = Math.max(top + most, height(r, u + DX[d], v + DY[d], p.kind(u + DX[d], v + DY[d])));
                    stone(t, c, p, i, top, true, beside > 0f ? c.ground + beside + 0.02f : Math.max(c.sky, c.ground + top + most + 1.5f));
                    t.materials = null;
                }
                if (TileManager.instance != null && level.isLoaded) t.init(Level.Source.LEVEL_LOAD);
                changed |= was != t.floorHeight + t.slopeNE + 2f * t.slopeNW + 3f * t.slopeSE + 5f * t.slopeSW + 7f * t.ceilHeight;
            }
        }
        return changed;
    }

    private static final int[] DX = {1, -1, 0, 0}, DY = {0, 0, 1, -1};

    /** A square of stone standing h over the ground, with the pictures of what it is (rough: with its corners uneven, as a roof's always are). */
    private static void stone(Tile t, Record c, Plan p, int i, float h, boolean rough, float sky) {
        byte k = p.kind[i];
        rough |= k == HALL;
        float ne = rough ? p.jag[i * 4] : 0f, nw = rough ? p.jag[i * 4 + 1] : 0f, se = rough ? p.jag[i * 4 + 2] : 0f, sw = rough ? p.jag[i * 4 + 3] : 0f;
        float lo = Math.min(Math.min(ne, nw), Math.min(se, sw));
        t.floorHeight = c.ground + h + lo;
        t.slopeNE = ne - lo;
        t.slopeNW = nw - lo;
        t.slopeSE = se - lo;
        t.slopeSW = sw - lo;
        int face = k == STONE ? MOSSY : k == TOWER || k == BROKEN ? DARK_WALL : k == KEEP ? CARVED : STONE_WALL;
        t.floorTex = (byte) (k == STONE || k == RUBBLE || k == BROKEN ? RUBBLE_TOP : k == HALL ? ROOF : FLAGS);
        t.ceilTex = OverworldLand.SKY_WALL;
        t.wallTex = OverworldLand.SKY_WALL;   // open above: no wall stands over it where the sky beside it is lower
        t.wallBottomTex = (byte) face;
        plain(t);
        t.ceilHeight = sky;
        t.ceilSlopeNE = t.ceilSlopeNW = t.ceilSlopeSE = t.ceilSlopeSW = 0f;
    }

    /** No side with a picture of its own: the game gives every side one as it sets a level going, and those would stay. */
    private static void plain(Tile t) {
        t.northTex = t.southTex = t.eastTex = t.westTex = null;
        t.bottomNorthTex = t.bottomSouthTex = t.bottomEastTex = t.bottomWestTex = null;
        t.northTexAtlas = t.southTexAtlas = t.eastTexAtlas = t.westTexAtlas = null;
        t.bottomNorthTexAtlas = t.bottomSouthTexAtlas = t.bottomEastTexAtlas = t.bottomWestTexAtlas = null;
    }

    /** Whether the level's squares are what a plan says (their heights). */
    private static boolean stands(Level level, Record c, Plan p) {
        for (int v = -p.r; v <= p.r; v++) for (int u = -p.r; u <= p.r; u++) {
            int i = p.at(u, v);
            Tile t = level.getTileOrNull(c.x + u, c.y + v);
            if (t == null || !p.stone(i)) continue;
            if (p.kind[i] == PASSAGE || p.kind[i] == DOOR) {
                if (Math.abs(t.floorHeight - c.ground) > 0.01f) return false;
                continue;
            }
            float lo = Math.min(Math.min(p.jag[i * 4], p.jag[i * 4 + 1]), Math.min(p.jag[i * 4 + 2], p.jag[i * 4 + 3]));
            if (Math.abs(t.floorHeight - (c.ground + p.top[i] + lo)) > 0.01f) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------ the stages

    /** The castle as it rises. */
    private static final class Rise {
        Level level;
        Record c;
        Plan from, to;
        float done, sinceStep;
        int steps;
        long began, worst, spent, lastFrame, longest;
        int frames;
    }

    private static Rise rising;
    private static Level settled;
    /** For /keep: the last rise's steps, how long the longest and all of them took, its frames and the longest whole one, and the work when it stood (in ms). */
    static int lastSteps, lastFrames;
    static float lastWorstMs, lastMeanMs, lastStoodMs, lastSeconds, lastLongestMs;
    /** How it rises: in steps (true), or at once under a white flash (/keep?stepped=0, to compare). */
    static boolean stepped = true;

    /**
     * The castle's wards: n of the four broken (0 to 4). 0 is the day the ground splits: the castle rises, now. 4: the last
     * ward breaks and the gate opens. Asked outdoors, the player far off in the town. Asked twice for the same, nothing
     * more happens; asked for a later stage first, the earlier ones happen at once.
     */
    static void stage(Game g, int n) {
        if (g == null || g.level == null) return;
        Record c = record(g.level);
        if (c == null) return;   // no castle in this land
        n = Math.max(0, Math.min(WARDS, n));
        if (n <= c.stage) return;
        try {
            if (rising != null) stood(g, rising.c);
            c = record(g.level);
            if (c.stage < 0) {
                if (n == 0 && stepped) {
                    rise(g, c);
                    return;
                }
                c.stage = 0;
                write(g.level, c);
                clear(g, c, -c.r - 1, -c.r - 1, c.r + 1, c.r + 1, true);
                if (n == 0) Game.flash(Color.WHITE, 900);
                stood(g, c);
            }
            for (int w = c.stage + 1; w <= n; w++) breakWard(g, c, w);
        } catch (Throwable problem) {
            Main.log("the castle's stage " + n + " failed: " + problem);
            Main.trace(problem);
        }
    }

    /** The rise begun: what lies on the hill moved off it, and the first step taken. */
    private static void rise(Game g, Record c) {
        Rise up = new Rise();
        up.level = g.level;
        up.c = c;
        up.from = plan(c, -1);
        up.to = plan(c, 0);
        up.began = System.nanoTime();
        c.stage = 0;
        write(g.level, c);   // risen, to the record: a game saved from here on is finished as it is loaded
        clear(g, c, -c.r - 1, -c.r - 1, c.r + 1, c.r + 1, true);
        rising = up;
        settled = g.level;
        Main.log("the castle rises at (" + c.x + ", " + c.y + ")");
    }

    /** How far it has come up, 0 to 1: 1 with none rising. */
    static float risen() {
        return rising == null ? 1f : rising.done;
    }

    /** Once a frame outdoors: a rise carried on, and a castle loaded half risen made whole. */
    static void everyFrame(Game g) {
        if (rising != null && rising.level != g.level) rising = null;
        if (rising != null) {
            step(g);
            return;
        }
        if (folkIn != g.level || !folkHere.isEmpty()) folkSpeak(g);
        if (settled == g.level) return;
        settled = g.level;
        Record c = record(g.level);
        if (c == null || c.stage < 0) return;
        try {
            if (!stands(g.level, c, plan(c, c.stage))) {
                Main.log("the castle was saved as it rose: stood up now");
                stood(g, c);
            } else things(g.level, c);
        } catch (Throwable problem) {
            Main.log("the castle could not be seen to: " + problem);
            Main.trace(problem);
        }
    }

    private static void step(Game g) {
        Rise up = rising;
        long now = System.nanoTime();
        if (up.lastFrame != 0) up.longest = Math.max(up.longest, now - up.lastFrame);
        up.lastFrame = now;
        up.frames++;
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 1f / 12f);
        up.done += dt / RISE;
        up.sinceStep += dt;
        if (up.done >= 1f) {
            lastSteps = up.steps;
            lastFrames = up.frames;
            lastLongestMs = up.longest / 1e6f;
            lastWorstMs = up.worst / 1e6f;
            lastMeanMs = up.steps == 0 ? 0f : up.spent / 1e6f / up.steps;
            lastSeconds = (System.nanoTime() - up.began) / 1e9f;
            stood(g, up.c);
            return;
        }
        if (up.sinceStep < 1f / STEPS) return;
        up.sinceStep = 0f;
        long began = System.nanoTime();
        float f = up.done * up.done * (3f - 2f * up.done);
        apply(up.level, up.c, up.to, up.from, f);
        up.level.cleanupLightCache();
        pieces(up.c, false);
        long took = System.nanoTime() - began;
        up.steps++;
        up.spent += took;
        up.worst = Math.max(up.worst, took);
    }

    /** The castle stands as its record says: its squares, what is on them, and everything that reads the ground told. */
    private static void stood(Game g, Record c) {
        long began = System.nanoTime();
        rising = null;
        settled = g.level;
        apply(g.level, c, plan(c, c.stage), null, 1f);
        things(g.level, c);
        renameFire(g.level, "the castle gate");
        told(g.level, c);
        lastStoodMs = (System.nanoTime() - began) / 1e6f;
        Main.log(String.format(Locale.ROOT, "the castle stands at (%d, %d), stage %d; seen to in %.0f ms", c.x, c.y, c.stage, lastStoodMs));
    }

    /** Ward w (1 to 4) breaks: its tower's fire out, the tower's top and a length of wall fallen; with the last, the gate opens. */
    private static void breakWard(Game g, Record c, int w) {
        int r = c.r;
        c.stage = w;
        write(g.level, c);
        // What lies where the stone falls (on the wall, and at its foot) is moved clear of it.
        List<int[]> falls = fallen(r, w);
        for (int[] at : falls) clear(g, c, at[0] - 1, at[1] - 1, at[0] + 1, at[1] + 1, false);
        apply(g.level, c, plan(c, w), null, 1f);
        // Stone fallen at the wall's foot.
        java.util.Random dice = new java.util.Random(Dungeon.mix(c.x * 1000L + c.y, 810 + w, 0));
        for (int[] at : falls) {
            if (dice.nextFloat() > 0.6f) continue;
            float along = 0.4f * (dice.nextFloat() - 0.5f), off = 1.05f + 0.3f * (dice.nextFloat() - 0.5f);
            rock(g.level, c.x + 0.5f + at[0] + (at[3] != 0 ? at[3] * off : along), c.y + 0.5f + at[1] + (at[4] != 0 ? at[4] * off : along), c.ground, dice.nextFloat() * 360f, true);
        }
        things(g.level, c);
        told(g.level, c);
        Main.log("the castle's ward on its " + TOWER_NAMES[w - 1] + " tower is broken (" + w + " of " + WARDS + ")" + (w == WARDS ? ": its gate is open" : ""));
    }

    /** One of the game's rocks (two, back to back: OverworldLand.prop), put in while the game runs. */
    private static void rock(Level level, float x, float y, float ground, float turn, boolean spawn) {
        for (int back = 0; back < 2; back++) {
            Prefab p = new Prefab("Misc Meshes", "Rock Debris");
            p.x = x;
            p.y = y;
            p.z = ground + 0.5f;
            p.rotation.z = turn + 180f * back;
            if (spawn) level.SpawnEntity(p);
            else level.entities.add(p);
        }
    }

    /**
     * What stands on the castle besides its stone, made to fit its stage: a ward's fire and light on each tower not yet
     * broken, rock filling the gate until the last breaks, and then the warp under its arch, two torches before it and two beside its door.
     */
    private static void things(Level level, Record c) {
        if (c.stage < 0) return;
        int r = c.r;
        float g = c.ground;
        boolean lights = false, solids = false;
        for (int w = 1; w <= WARDS; w++) {
            float[] at = c.ward(w);
            Entity light = byId(level, WARD + w);
            if (c.stage < w && light == null) {
                Light glow = new Light(at[3], at[4], at[5], new Color(0.55f, 0.32f, 1f, 1f), 8f, false, false);
                glow.id = WARD + w;
                level.SpawnEntity(glow);
                for (int n = 0; n < 5; n++) {   // a blaze over the tower's top: one in the middle, four round it
                    Prefab fire = new Prefab("Generator", "Magic Fire Effect");
                    fire.x = at[0] + (n == 0 ? 0f : n < 3 ? 0.55f : -0.55f);
                    fire.y = at[1] + (n == 0 ? 0f : n % 2 == 0 ? 0.55f : -0.55f);
                    fire.z = at[2] + (n == 0 ? 0.55f : 0.1f);
                    level.SpawnEntity(fire);
                }
                lights = true;
            } else if (c.stage >= w && light != null) {
                remove(level, light);
                for (Array<Entity> list : Dungeon.lists(level)) for (int i = list.size - 1; i >= 0; i--) {
                    Entity e = list.get(i);
                    if (e instanceof ParticleEmitter && Math.abs(e.x - at[0]) < 1.4f && Math.abs(e.y - at[1]) < 1.4f && e.z > g + 4f) remove(level, e);
                }
                lights = true;
            }
        }
        if (byId(level, LEAF) == null) {   // the gate's door, shut in its doorway from the first
            OverworldDoors.gate(level, LEAF, c.x + 0.5f, c.y + r, g);
            solids = true;
        }
        Entity blocker = byId(level, GATE);
        if (c.stage < WARDS && blocker == null) {
            // Fallen rock fills the gate, as it does a cave mouth far out (OverworldLand.seal): heaped in the way, two high.
            float gx = c.x + 0.5f, gy = c.y + r + 0.5f;
            float[][] at = {{-0.95f, 0.1f, 0f, 10f}, {0f, 0.25f, 0f, 75f}, {0.95f, 0.05f, 0f, 150f}, {-0.5f, 0.9f, 0f, 220f}, {0.55f, 1.0f, 0f, 300f}, {0.05f, 1.6f, 0f, 40f},
                    {-0.6f, -0.6f, 0f, 120f}, {0.6f, -0.5f, 0f, 200f}, {-0.45f, 0.2f, 0.7f, 340f}, {0.5f, 0.15f, 0.7f, 100f}, {0f, -0.4f, 0.75f, 260f}};
            for (float[] a : at) rock(level, gx + a[0], gy + a[1], g + a[2], a[3], true);
            Trigger wall = hidden(GATE, gx, gy - 0.5f, g + 0.5f, "");
            wall.isSolid = true;
            wall.triggerType = Trigger.TriggerType.USE;
            wall.useVerb = "Fallen rock blocks the gate";
            wall.collision.set(1.5f, 1f, 1.6f);
            level.SpawnEntity(wall);
            // A way through has no top of its own: boards over it, for who looks down on the gatehouse from higher ground.
            for (int u = -1; u <= 1; u++) prop(level, "Misc Meshes", "Wood Bridge", gx + u, gy, g + 6.3f);
            prop(level, "Misc Meshes", "Wood Bridge", gx, gy - 1f, g + 6.3f);
            solids = true;
        } else if (c.stage >= WARDS && blocker != null) {
            remove(level, blocker);
            for (Array<Entity> list : Dungeon.lists(level)) for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e instanceof Model && !OverworldDoors.ours(e) && inGate(c, e)) remove(level, e);
            }
            solids = true;
        }
        if (c.stage >= WARDS && warp(level, c) == null) {
            level.SpawnEntity(newWarp(c));
            Color warm = new Color(1f, 0.62f, 0.3f, 1f);
            float[][] at = {{c.x - 1.5f, c.y + r + 1.06f}, {c.x + 2.5f, c.y + r + 1.06f}, {c.x - 0.5f, c.y + r + 0.06f}, {c.x + 1.5f, c.y + r + 0.06f}};
            for (float[] a : at) {
                Entity torch = Pit.torch(a[0], a[1], g + 1.25f, warm);
                torch.id = TORCH;
                level.SpawnEntity(torch);
            }
            lights = true;
        }
        if (c.ours && byId(level, LIT) == null) {
            furnish(level, c);
            lights = solids = true;
        }
        if (solids) level.updateStaticSpatialHash();
        if (lights) level.updateLights(Level.Source.LEVEL_LOAD);
        if (lights || solids) level.needsSaving = true;
    }

    /** The story ended: the castle is the town's, and stands so from now on. Outdoors, once. */
    static void ours(Game g) {
        Record c = g == null ? null : record(g.level);
        if (c == null || c.ours) return;
        if (c.stage < WARDS) stage(g, WARDS);
        c = record(g.level);
        c.ours = true;
        write(g.level, c);
        things(g.level, c);
        told(g.level, c);
        OverworldDeath.forgetFires();
        Main.log("the castle is the town's: its towers lit, " + folk.length + " of the town's folk before its gate");
    }

    /** Who of the town is at the castle once it is ours: the game's person, where (from the middle of the gate's front, and out from it), what to use them by, and what they say. */
    private static final String[][] folk = {
        {"Guitar", "5.6", "2.4", "Listen", "Old Tam plays on. \"This one is about you. I have not found the rhyme for it yet.\""},
        {"Jeff", "-2.6", "0.8", "Talk to the watch", "\"Nobody goes in and nothing comes out, but you. It is quiet in there. I listen at the door.\""},
        {"Joff", "2.6", "2.2", "Talk to Joff", "\"A whole castle that wants furnishing, and me with two crates! I said a week. Call it a month.\""},
        {"Samson", "6.4", "1.1", "Pet Samson", "He has found the best of the view, and gone to sleep in front of it."},
    };

    /**
     * The castle lit and lived by: a fire on each tower, where its ward burned, and before the gate, clear of the track up to
     * it, the town's folk with a few of their goods and a strongbox, round the fire that is there already. Before it and not
     * in it: inside the walls there is no open ground, and here whoever comes up to the castle, or out of it, is among them.
     */
    private static void furnish(Level level, Record c) {
        float g = c.ground, mx = c.x + 0.5f, my = c.y + c.r + 1f;   // the middle of the gate's front
        for (int w = 1; w <= WARDS; w++) {
            float[] at = c.ward(w);
            Tile top = level.getTileOrNull((int) at[0], (int) at[1]);
            float z = top == null ? at[2] : top.getFloorHeight(at[0], at[1]) + 0.5f;
            prop(level, "Generator", "Campfire", at[0], at[1], z);
            Light glow = new Light(at[3], at[4], at[5], new Color(1f, 0.55f, 0.25f, 1f), 7f, false, false);
            if (w == 1) glow.id = LIT;
            level.SpawnEntity(glow);
        }
        prop(level, "Misc Meshes", "Log", mx + 4.1f, my + 2.6f, g + 0.5f);   // by the fire (build), 4 along and 1.5 out
        OverworldStore.castle(level, mx + 5.2f, my + 0.7f, g);
        prop(level, "Breakables", "Crate", mx - 6.3f, my + 1.2f, g + 0.5f);
        prop(level, "Breakables", "Barrel", mx - 6.5f, my + 2.2f, g + 0.5f);
        // Old Tam, Joff and Samson have left the fire in the square for the castle.
        OverworldCamp.leave(level);
        for (int i = 0; i < folk.length; i++) {
            String[] f = folk[i];
            float x = mx + Float.parseFloat(f[1]), y = my + Float.parseFloat(f[2]);
            Entity person = EntityManager.instance == null ? null : EntityManager.instance.getEntity("NPCs", f[0]);
            if (person == null) continue;
            person.x = x;
            person.y = y;
            person.z = g + 0.5f;
            OverworldFooting.stand(level, person);
            level.SpawnEntity(person);
            Trigger talk = hidden(FOLK + i, x, y, g + 0.5f, "");
            talk.triggerType = Trigger.TriggerType.USE;
            talk.useVerb = f[3];
            talk.triggerResets = true;
            talk.triggerResetTime = 0.4f;
            talk.isSolid = true;
            talk.collision.set(0.3f, 0.3f, 0.9f);
            level.SpawnEntity(talk);
        }
        folkIn = null;
    }

    private static void prop(Level level, String category, String name, float x, float y, float z) {
        Prefab p = new Prefab(category, name);
        p.x = x;
        p.y = y;
        p.z = z;
        level.SpawnEntity(p);
    }

    private static Level folkIn;
    private static final List<Trigger> folkHere = new ArrayList<Trigger>();
    private static Trigger spoken;

    /** Once a frame outdoors, with the castle ours: whoever of its folk is spoken to says their word. */
    private static void folkSpeak(Game g) {
        if (folkIn != g.level) {
            folkIn = g.level;
            folkHere.clear();
            spoken = null;
            for (int i = 0; i < folk.length; i++) {
                Entity e = byId(g.level, FOLK + i);
                if (e instanceof Trigger) folkHere.add((Trigger) e);
            }
        }
        for (Trigger t : folkHere) {
            boolean waiting = t.getTriggerStatus() == Trigger.TriggerStatus.WAITING;
            if (waiting && spoken == t) spoken = null;
            if (waiting || spoken == t) continue;
            spoken = t;
            Game.ShowMessage(folk[Main.number(t.id.substring(FOLK.length()), 0)][4].replace(". \"", ".\n\""), 5f, 1f);
        }
    }

    // ------------------------------------------------------------------------------------------------ behind the gate

    /** The castle behind the gate has been made or loaded: the orb the game's boss keeps is not this one's, and goes. What was done, for the log. */
    static String arrived(Level level) {
        int orbs = 0;
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = list.size - 1; i >= 0; i--) if (list.get(i) instanceof com.interrupt.dungeoneer.entities.items.QuestItem) {
            list.get(i).isActive = false;
            list.removeIndex(i);
            orbs++;
        }
        if (orbs > 0) {
            level.needsSaving = true;
            Main.log("behind the castle's gate: no orb is kept here (" + orbs + " taken out)");
        }
        return orbs > 0 ? "the orb taken out" : null;
    }

    /**
     * The castle's lord, seen to as the player comes in with the elder's word against him: the boss by the orb's place (one
     * was put there if none stood) is given twice his life, once, and four of the game's dead stand about him.
     */
    static void lord(Game g, List<Monster> bosses) {
        for (Monster m : bosses) if (LORD.equals(m.id)) return;
        if (bosses.isEmpty()) return;
        Monster lord = bosses.get(0);
        lord.id = LORD;
        lord.maxHp *= 2;
        lord.hp = lord.maxHp;
        Level level = g.level;
        Layout l = Layout.now;
        com.interrupt.managers.MonsterManager mm = Game.GetMonsterManager();
        int k = l == null ? -1 : l.floorAt(lord.x, lord.y), put = 0;
        if (k >= 0 && mm != null) {
            int ox = l.originX[k], oy = l.originY[k], w = l.width[k];
            int[] steps = Goal.steps(level, ox, oy, w, l.depth[k], (int) Math.floor(lord.x) - ox, (int) Math.floor(lord.y) - oy, 6);
            String[] guard = {"SKELETON", "SKELETON MAGE", "SKELETON", "SKELETON MINION"};
            for (int far = 3; far <= 6 && put < guard.length; far++) for (int i = 0; i < steps.length && put < guard.length; i++) {
                if (steps[i] != far) continue;
                Monster m = mm.GetMonster("UNDEAD", guard[put]);
                if (m == null) break;
                m.x = ox + i % w + 0.5f;
                m.y = oy + i / w + 0.5f;
                m.z = level.getTile((int) m.x, (int) m.y).getFloorHeight(m.x, m.y) + 0.5f;
                boolean near = false;
                for (Entity e : stood) near |= Math.hypot(e.x - m.x, e.y - m.y) < 1.8;
                if (near) continue;
                m.Init(level, g.player.level);
                if (!m.isActive) continue;
                level.SpawnEntity(m);
                stood.add(m);
                put++;
            }
            stood.clear();
        }
        level.needsSaving = true;
        Main.log(String.format(Locale.ROOT, "the castle's lord: a %s of level %d with %d life at (%.1f, %.1f), %d of his dead about him", lord.name, lord.level + 1, lord.hp, lord.x, lord.y, put));
    }

    /** The guard as it is put in, to stand apart. */
    private static final List<Entity> stood = new ArrayList<Entity>();

    private static Entity byId(Level level, String id) {
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) if (id.equals(list.get(i).id)) return list.get(i);
        return null;
    }

    private static void remove(Level level, Entity e) {
        e.isActive = false;
        for (Array<Entity> list : Dungeon.lists(level)) list.removeValue(e, true);
    }

    /** Whether a thing is where the rock that fills the gate lies. */
    private static boolean inGate(Record c, Entity e) {
        return e.x >= c.x - 1.3f && e.x <= c.x + 2.3f && e.y >= c.y + c.r - 1.2f && e.y <= c.y + c.r + 2.6f && e.z < c.ground + 4f;
    }

    static TriggeredWarp warp(Level level, Record c) {
        for (TriggeredWarp w : Overworld.warps(level)) if (c.key.equals(w.travelPath)) return w;
        return null;
    }

    /** The game's warp in the gate's doorway, behind its door, which goes in on a touch, as a cave mouth's does (OverworldLand.warp). */
    private static TriggeredWarp newWarp(Record c) {
        TriggeredWarp warp = new TriggeredWarp();
        warp.x = c.x + 0.5f;
        warp.y = c.y + c.r - 0.7f;
        warp.z = c.ground + 0.5f;
        warp.collision.set(0.45f, 0.3f, 0.7f);
        warp.travelPath = c.key;
        warp.levelName = NAME;
        warp.generated = true;
        warp.levelTheme = "DUNGEON";
        warp.fogStart = 5f;
        warp.fogEnd = 22f;
        warp.id = c.key;
        warp.triggerType = Trigger.TriggerType.PLAYER_TOUCHED;
        return warp;
    }

    /** The fire beside the way up is by a castle's gate now. */
    private static void renameFire(Level level, String by) {
        Entity fire = byId(level, FIRE);
        if (!(fire instanceof Trigger)) return;
        String[] v = String.valueOf(((Trigger) fire).triggerValue).split("\\|", -1);
        if (v.length != 3 || v[0].equals(by)) return;
        ((Trigger) fire).triggerValue = by + '|' + v[1] + '|' + v[2];
        OverworldDeath.forgetFires();
    }

    /**
     * What lies on squares that are about to change, from (u0, v0) to (u1, v1) round the castle's middle: the player, a
     * monster, a thing lying there and the pack a fallen player left are moved to open ground beside the castle; with
     * all, the grass and the old stones' rocks are taken away, as stone will be there.
     */
    private static void clear(Game g, Record c, int u0, int v0, int u1, int v1, boolean all) {
        Level level = g.level;
        float x0 = c.x + u0, y0 = c.y + v0, x1 = c.x + u1 + 1, y1 = c.y + v1 + 1;
        int moved = 0, taken = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e.x < x0 || e.x >= x1 || e.y < y0 || e.y >= y1 || e.z < c.ground - 5f) continue;
                if (e.id != null && (e.id.startsWith(CASTLE) || e.id.startsWith(OverworldDeath.FIRE) || OverworldDeath.GRAVE.equals(e.id))) continue;
                if (e instanceof Player) continue;
                if (e instanceof Monster || e instanceof Item) {
                    float[] to = beside(level, c, e.x, e.y);
                    e.x = to[0];
                    e.y = to[1];
                    e.z = to[2] + 0.5f;
                    moved++;
                } else if (all && !(e instanceof Trigger)) {
                    e.isActive = false;
                    list.removeIndex(i);
                    taken++;
                }
            }
        }
        Player p = g.player;
        if (p != null && p.x >= x0 && p.x < x1 && p.y >= y0 && p.y < y1) {
            float[] to = beside(level, c, p.x, p.y);
            p.x = to[0];
            p.y = to[1];
            p.z = to[2] + 0.5f;
            moved++;
        }
        OverworldDeath.Lost lost = OverworldDeath.lostHere(p);
        if (lost != null && lost.x >= x0 && lost.x < x1 && lost.y >= y0 && lost.y < y1) {
            float[] to = beside(level, c, lost.x, lost.y);
            OverworldDeath.moveLost(g, to[0], to[1], to[2]);
            Main.log(String.format(Locale.ROOT, "what the player lost lay where the castle's stone is: moved to (%.1f, %.1f)", to[0], to[1]));
        }
        if (taken > 0) level.updateStaticSpatialHash();
        if (moved > 0 || taken > 0) Main.log("the castle's ground cleared: " + moved + " moved off it, " + taken + " things of the hill taken away");
    }

    /** Open ground beside the castle nearest a place: on the flat round its walls, not before its gate. */
    private static float[] beside(Level level, Record c, float x, float y) {
        int ring = c.r + 2;
        float best = Float.MAX_VALUE;
        float[] at = {c.x + 0.5f, c.y + c.r + 2.5f, c.ground};
        for (int v = -ring; v <= ring; v++) for (int u = -ring; u <= ring; u++) {
            if (Math.max(Math.abs(u), Math.abs(v)) != ring || v > 0 && Math.abs(u) <= 5) continue;
            Tile t = level.getTileOrNull(c.x + u, c.y + v);
            if (!Dungeon.standable(t)) continue;
            float d = (float) Math.hypot(c.x + u + 0.5f - x, c.y + v + 0.5f - y);
            if (d < best) {
                best = d;
                at = new float[] {c.x + u + 0.5f, c.y + v + 0.5f, t.floorHeight};
            }
        }
        return at;
    }

    /** The pieces of the map the castle is in, to be built again: their squares only, or (all) the things worked into them too. */
    private static void pieces(Record c, boolean all) {
        if (GameManager.renderer == null) return;
        WorldChunk last = null;
        for (int y = c.y - c.r - 2; y <= c.y + c.r + 2 + 16; y += 17) {
            for (int x = c.x - c.r - 2; x <= c.x + c.r + 2 + 16; x += 17) {
                WorldChunk piece = GameManager.renderer.GetWorldChunkAt(Math.min(x, c.x + c.r + 2), Math.min(y, c.y + c.r + 2));
                if (piece == null || piece == last) continue;
                last = piece;
                if (all) piece.refresh();
                else piece.needsRetessellation = true;
            }
        }
    }

    /** The ground has changed: the light, the pieces of the map, what can be seen, the monsters' paths and the map are worked out again. */
    private static void told(Level level, Record c) {
        level.cleanupLightCache();
        pieces(c, true);
        SightLines.changed(level, c.x - c.r - 2, c.y - c.r - 2, c.x + c.r + 2, c.y + c.r + 2);
        try {
            if (Game.pathfinding instanceof FloorsPaths) ((FloorsPaths) Game.pathfinding).quickly(level);
            else Game.pathfinding.InitForLevel(level);
        } catch (Throwable problem) {
            Main.log("the paths were not worked out again after the castle changed: " + problem);
        }
        level.mapIsDirty = true;
        level.needsSaving = true;
    }

    // ------------------------------------------------------------------------------------------------ dev

    /** Whether a body can walk between two squares: no step up or down more than the player takes. */
    private static boolean steps(Level level, int x, int y, int nx, int ny) {
        Tile a = level.getTileOrNull(x, y), b = level.getTileOrNull(nx, ny);
        if (!Dungeon.open(a) || !Dungeon.open(b) || !a.hasRoomFor(0.7f) || !b.hasRoomFor(0.7f)) return false;
        float ex = (x + nx + 1) / 2f, ey = (y + ny + 1) / 2f;
        return Math.abs(a.getFloorHeight(ex - 0.01f * (nx - x), ey - 0.01f * (ny - y)) - b.getFloorHeight(ex + 0.01f * (nx - x), ey + 0.01f * (ny - y))) <= 0.36f;
    }

    /** How many squares' walk it is over the level's ground from one square to another (no solid thing counted but the gate's rock), or -1. */
    static int walk(Level level, Record c, int x0, int y0, int x1, int y1) {
        int w = level.width, h = level.height;
        int[] far = new int[w * h];
        ArrayDeque<Integer> open = new ArrayDeque<Integer>();
        far[x0 + y0 * w] = 1;
        open.add(x0 + y0 * w);
        boolean shut = byId(level, GATE) != null;
        while (!open.isEmpty()) {
            int i = open.poll(), x = i % w, y = i / w;
            if (x == x1 && y == y1) return far[i] - 1;
            for (int d = 0; d < 4; d++) {
                int nx = x + DX[d], ny = y + DY[d];
                if (nx < 1 || ny < 1 || nx >= w - 1 || ny >= h - 1 || far[nx + ny * w] != 0 || !steps(level, x, y, nx, ny)) continue;
                if (shut && c != null && Math.abs(nx - c.x) <= 1 && (ny == c.y + c.r || ny == c.y + c.r - 1)) continue;
                far[nx + ny * w] = far[i] + 1;
                open.add(nx + ny * w);
            }
        }
        return -1;
    }

    /**
     * /keep[?stage=N][&stepped=0|1][&now=1]: the castle's record and what stands (its squares against its plan, the wards
     * alight, the rock in its gate, its warp, the fire, the walk from the town to where it is looked at from, to its gate and to its door),
     * the places to look at it from, and the last rise's figures. stage=N asks for a stage as the story does
     * (OverworldCastle.stage); stepped=0 raises it at once under a flash; now=1 ends a rise at once.
     */
    static String info(Game g, int stage, int step, boolean now) {
        Level level = g.level;
        Record c = record(level);
        if (c == null) return "{\"castle\":false,\"outdoors\":" + Overworld.named(level) + "}";
        if (step >= 0) stepped = step > 0;
        int before = c.stage;
        if (stage >= 0) stage(g, stage);
        if (now && rising != null) stood(g, rising.c);
        c = record(level);
        int r = c.r;
        StringBuilder out = new StringBuilder("{\"castle\":true");
        out.append(String.format(Locale.ROOT, ",\"at\":[%d,%d],\"half\":%d,\"kind\":\"%s\",\"ground\":%.2f,\"sky\":%.2f,\"stage\":%d,\"was\":%d,\"walkAtSite\":%.1f,\"key\":%s",
                c.x, c.y, r, r >= BIG ? "castle" : "keep", c.ground, c.sky, c.stage, before, c.walk, DevServer.quote(c.key)));
        out.append(",\"record\":").append(DevServer.quote(c.write())).append(",\"ours\":").append(c.ours);
        int here = 0;
        for (int i = 0; i < folk.length; i++) if (byId(level, FOLK + i) != null) here++;
        out.append(",\"folk\":").append(here).append(",\"lit\":").append(byId(level, LIT) != null);
        out.append(",\"rising\":").append(rising != null).append(String.format(Locale.ROOT, ",\"risen\":%.3f", rising == null ? (c.stage >= 0 ? 1f : 0f) : rising.done));
        out.append(",\"stands\":").append(rising == null && stands(level, c, plan(c, c.stage)));
        int alight = 0, fires = 0, rocks = 0, stones = 0, torches = 0;
        StringBuilder wards = new StringBuilder();
        for (int w = 1; w <= WARDS; w++) {
            boolean lit = byId(level, WARD + w) != null;
            if (lit) alight++;
            float[] at = c.ward(w);
            int motes = 0;
            for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (e instanceof ParticleEmitter && Math.abs(e.x - at[0]) < 1.4f && Math.abs(e.y - at[1]) < 1.4f && e.z > c.ground + 4f) motes++;
            }
            fires += motes > 0 ? 1 : 0;
            Tile top = level.getTileOrNull((int) at[0], (int) at[1]);
            wards.append(w > 1 ? "," : "").append(String.format(Locale.ROOT, "{\"tower\":\"%s\",\"alight\":%b,\"fire\":%b,\"top\":%.2f}", TOWER_NAMES[w - 1], lit, motes > 0, top == null ? 0f : top.floorHeight - c.ground));
        }
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e instanceof Model && !OverworldDoors.ours(e) && inGate(c, e)) rocks++;
            else if (e instanceof Model && Math.abs(e.x - c.x - 0.5f) <= r + 2 && Math.abs(e.y - c.y - 0.5f) <= r + 2 && ((Model) e).meshFile != null && ((Model) e).meshFile.contains("debris")) stones++;
            if (TORCH.equals(e.id)) torches++;
        }
        out.append(",\"wardsAlight\":").append(alight).append(",\"wardFires\":").append(fires).append(",\"wards\":[").append(wards).append("]");
        out.append(",\"gateRocks\":").append(rocks).append(",\"gateBlocked\":").append(byId(level, GATE) != null).append(",\"otherRocks\":").append(stones).append(",\"torches\":").append(torches);
        TriggeredWarp warp = warp(level, c);
        out.append(",\"warp\":").append(warp != null);
        if (warp != null) {
            List<TriggeredWarp> all = Overworld.warps(level);
            out.append(",\"entrance\":").append(all.indexOf(warp)).append(String.format(Locale.ROOT, ",\"warpAt\":[%.1f,%.1f]", warp.x, warp.y));
        }
        Entity site = byId(level, SITE), fire = byId(level, FIRE);
        out.append(",\"site\":").append(site == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f,%.2f]", site.x, site.y, site.z - 0.5f));
        out.append(",\"fire\":").append(fire == null ? "null" : String.format(Locale.ROOT, "{\"at\":[%.1f,%.1f],\"value\":%s}", fire.x, fire.y, DevServer.quote(String.valueOf(((Trigger) fire).triggerValue))));
        Trigger elder = OverworldQuests.elder(level);
        int tx = elder == null ? -1 : (int) elder.x, ty = elder == null ? -1 : (int) elder.y + 4;
        if (site != null && elder != null) {
            out.append(",\"walkToSite\":").append(walk(level, c, tx, ty, (int) site.x, (int) site.y));
            out.append(",\"walkToGate\":").append(walk(level, c, tx, ty, c.x, c.y + r + 1));
            out.append(",\"walkToDoor\":").append(walk(level, c, tx, ty, c.x, c.y + r - 1));
        }
        // What is in the way of someone looking: things lying on the castle's squares that should have been moved off.
        int onStone = 0;
        Plan p = plan(c, c.stage);
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            int u = (int) Math.floor(e.x) - c.x, v = (int) Math.floor(e.y) - c.y;
            if (Math.abs(u) > r || Math.abs(v) > r || e.z < c.ground - 5f || !(e instanceof Monster || e instanceof Item)) continue;
            byte k = p.kind[p.at(u, v)];
            if (k != LAND && k != PASSAGE && k != DOOR) onStone++;
        }
        OverworldDeath.Lost lost = OverworldDeath.lostHere(g.player);
        out.append(",\"thingsInStone\":").append(onStone);
        out.append(",\"lost\":").append(lost == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f,%.2f]", lost.x, lost.y, lost.z));
        // Where to look from: before the gate, each corner, each side, close to its door, and at the camp by it.
        out.append(",\"views\":").append(views(level, c));
        out.append(String.format(Locale.ROOT, ",\"lastRise\":{\"stepped\":%b,\"steps\":%d,\"meanMs\":%.2f,\"worstMs\":%.2f,\"frames\":%d,\"longestFrameMs\":%.1f,\"seconds\":%.2f,\"stoodMs\":%.1f}", stepped, lastSteps, lastMeanMs, lastWorstMs, lastFrames, lastLongestMs, lastSeconds, lastStoodMs));
        return out.append('}').toString();
    }

    /**
     * The places to look at the castle from, each its x, y, way to face and pitch: on open ground with nothing solid within
     * a square, the nearest such to where it would be best seen from that has no trunk in the way (a far one can fall in the
     * woodlot, where whoever is stood there is stuck in a tree), and turned to what is looked at if it had to be moved.
     */
    private static String views(Level level, Record c) {
        float mx = c.x + 0.5f, my = c.y + 0.5f, r = c.r;
        String[] names = {"front", "far", "southwest", "southeast", "northwest", "northeast", "west", "east", "gate", "door", "camp"};
        // Where from and where to look, round the castle's middle, and the pitch.
        float[][] at = {{0, r + 9, 0, 0, 6}, {0, r + 16, 0, 0, 4}, {-r - 8, r + 8, 0, 0, 8}, {r + 8, r + 8, 0, 0, 8}, {-r - 8, -r - 8, 0, 0, 8}, {r + 8, -r - 8, 0, 0, 8}, {-r - 10, 0, 0, 0, 8}, {r + 10, 0, 0, 0, 8},
                {0, r + 3.5f, 0, 0, 2}, {0, r + 2f, 0, 0, 0}, {-0.5f, r + 3.4f, 5, r + 1.6f, -4}};
        List<Entity> solid = new ArrayList<Entity>();
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e.isSolid && !(e instanceof Player) && !(e instanceof Monster) && Math.abs(e.x - mx) < r + 30 && Math.abs(e.y - my) < r + 30) solid.add(e);
        }
        StringBuilder out = new StringBuilder("{");
        for (int n = 0; n < names.length; n++) {
            float[] a = at[n], best = null;
            float near = Float.MAX_VALUE;
            for (int dy = -8; dy <= 8; dy++) for (int dx = -8; dx <= 8; dx++) {
                float d = dx * dx + dy * dy, x = mx + a[0] + dx, y = my + a[1] + dy;
                if (d >= near || !clearGround(level, solid, x, y)) continue;
                // Each solid thing outside the walls within two squares of the line to what is looked at, before it, counts against it.
                float lx = mx + a[2] - x, ly = my + a[3] - y, len = (float) Math.hypot(lx, ly);
                if (n < 8) for (Entity e : solid) {
                    if (Math.max(Math.abs(e.x - mx), Math.abs(e.y - my)) <= r + 2) continue;
                    float along = ((e.x - x) * lx + (e.y - y) * ly) / len, off = Math.abs((e.x - x) * ly - (e.y - y) * lx) / len;
                    if (along > 0f && along < len && off < 2f) d += 20f;
                }
                if (d >= near) continue;
                near = d;
                best = new float[] {x, y};
            }
            if (best == null) continue;
            double face = Math.toDegrees(Math.atan2(my + a[3] - best[1], mx + a[2] - best[0]));
            out.append(out.length() > 1 ? "," : "").append(String.format(Locale.ROOT, "\"%s\":[%.1f,%.1f,%.0f,%.0f]", names[n], best[0], best[1], (face + 360) % 360, a[4]));
        }
        return out.append('}').toString();
    }

    /** Whether someone can be stood at (x, y) and walk off again: ground no steeper than they climb, and nothing solid within a square. */
    private static boolean clearGround(Level level, List<Entity> solid, float x, float y) {
        int tx = (int) Math.floor(x), ty = (int) Math.floor(y);
        com.interrupt.dungeoneer.tiles.TileData data = TileManager.instance == null || level.getTileOrNull(tx, ty) == null ? null : TileManager.instance.getDataForTile(level.getTileOrNull(tx, ty));
        if (data != null && data.isWater) return false;
        for (int d = 0; d < 4; d++) if (!steps(level, tx, ty, tx + DX[d], ty + DY[d])) return false;
        for (Entity e : solid) if (Math.abs(e.x - x) < 1f + e.collision.x && Math.abs(e.y - y) < 1f + e.collision.y) return false;
        return true;
    }

    /**
     * A sweep of seeds, outside the game: each land made as far as its castle's site (nothing of the game is needed that
     * far), and what was found counted. java -cp <the compiled mod>;<delver.jar.original> delverfloors.OverworldCastle 1 50
     */
    public static void main(String[] args) {
        long first = args.length > 0 ? Long.parseLong(args[0]) : 1, last = args.length > 1 ? Long.parseLong(args[1]) : 50;
        int castles = 0, keeps = 0, none = 0, further = 0;
        float least = Float.MAX_VALUE, most = 0f;
        sweeping = true;
        for (long seed = first; seed <= last; seed++) {
            Overworld o = new Overworld();
            o.seed = seed;
            Record c = null;
            try {
                new OverworldLand(o).make();
            } catch (Swept done) {
                c = done.found;
            }
            if (c == null) {
                none++;
                System.out.println("seed " + seed + ": no hill");
                continue;
            }
            if (c.r >= BIG) castles++;
            else keeps++;
            if (c.walk > FAR) further++;
            least = Math.min(least, c.walk);
            most = Math.max(most, c.walk);
            System.out.println(String.format(Locale.ROOT, "seed %d: a %s at (%d, %d), %.0f squares' walk, its ground at %.1f", seed, c.r >= BIG ? "castle" : "keep", c.x, c.y, c.walk, c.ground));
        }
        System.out.println(String.format(Locale.ROOT, "%d seeds: %d castles, %d keeps (%d of them all further than %.0f), %d with no hill; the walk %.0f to %.0f", last - first + 1, castles, keeps, further, FAR, none, least, most));
    }
}
