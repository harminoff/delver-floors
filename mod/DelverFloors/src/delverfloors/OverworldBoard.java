package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.entities.Sprite;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.overlays.MessageOverlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.EntityManager;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The town's notice board: three notices at a time, each a job for the town, and a new one put up in the place of each
 * that is done, for as long as the game goes on. Beside the elder's chain (OverworldQuests), which ends, it is what keeps
 * the player going out and coming back with gold.
 *
 * A notice is one of:
 *
 *   clear    kill every beast of a lair outdoors; a lair already emptied is filled again when the notice goes up
 *   kill     kill so many of a kind in a place behind an entrance (as the elder's kill)
 *   deep     go down to the bottom floor of a level of floors behind an entrance
 *   gather   bring so many things: picked up where they lie (wild apples in the woods, old skulls by a ruin), or left
 *            by the beasts of a lair where they die (spider fangs, slime jelly, worm hide) while the notice is in hand
 *   rescue   find someone of the town lost at the far end of a place behind an entrance; found, they go out ahead of the
 *            player and are in the town afterwards
 *   deliver  take a parcel to the hermit, who lives by a campfire out in the land, and who pays for it
 *
 * Each notice is its own thing to use on the board: looking at it says what it asks and pays ("Take the notice: ..."), and
 * using it takes it; using a notice taken asks how far it has gone, or hands it in. One notice is carried at a time, beside
 * the elder's task: taking another puts the first back up. What is on the board, how many have been put up and paid, the
 * lairs, gathering grounds, entrances and the hermit's camp are kept in the board's own hidden trigger (its triggerValue),
 * saved by the game with the outdoor level, so the board goes on the same after a load. The notice in hand is kept on the
 * player (OverworldQuestWatch.JOB), and watched there.
 *
 * What a new notice asks comes from the seed and how many have been put up before it, so the same game gives the same
 * board; a notice never asks for a lair the elder has asked to be cleared and not yet been told is clear, nor for the same
 * place and kind as another on the board.
 */
final class OverworldBoard {
    static final String BOARD = "dfo-board", NOTICE = "dfo-notice-", PAPER = "dfo-paper-", HERMIT = "dfo-hermit", LOST = "dfo-lost-", RESCUED = "dfo-rescued-", GROUND = "dfo-ground-";
    static final String GATHER = "gather", RESCUE = "rescue", DELIVER = "deliver";
    static final int SLOTS = 3;

    /** Things lying in the land to gather: name, picture in the game's items, the ground they lie on, what they say of themselves. */
    static final String[][] LYING = {
        {"Wild Apple", "65", "woods", "Small and sour, from trees nobody planted."},
        {"Old Skull", "56", "ruin", "Someone's, once. The priest would see it buried."},
        // What a felled tree of the story's woodlot leaves (OverworldWood), for the elder; no notice asks for it.
        {OverworldWood.LOG, "75", "woodlot", "Green wood, and heavier than it looks."},
    };
    /** What each kind of beast (OverworldCreatures.KINDS) leaves where it dies while a notice for it is in hand, or null. */
    static final String[][] TROPHY = {
        {"Spider Fang", "35", "Still sharp. The apothecary pays for these."},
        {"Slime Jelly", "4", "It wobbles in its jar."},
        null,
        {"Worm Hide", "75", "Tough and leathery. The armourer wants it."},
        null,
        null,
    };
    /** What may be sent to the hermit: name, picture, what it says. */
    static final String[][] PARCELS = {
        {"Sack of Flour", "58", "For the hermit, from the miller."},
        {"Bundle of Letters", "60", "For the hermit. Tied with string."},
        {"Jar of Lamp Oil", "69", "For the hermit's lamp."},
        {"Loaf of Bread", "64", "For the hermit, from the baker."},
    };
    /** What the elder's last first job is for (OverworldWood): a picture of our own, on a sheet of its own. */
    static final String[][] TABLET = {{OverworldWood.TABLET, "0", "Letters are cut deep into it, and moss has filled them. It is colder than the day."}};
    /** The townsfolk who go missing. */
    static final String[] LOST_NAMES = {"Tam the woodcutter", "Wenna the miller's girl", "Old Hob", "Marten the tinker", "Agna the herb-wife", "Pip the stable boy", "Corwin the shepherd", "Ysolde the weaver"};
    /** Where the townsfolk brought home stand, from the middle of the town's square. */
    private static final float[][] HOME = {{-3.2f, -1.9f}, {-1.7f, 1.3f}, {-1.2f, 3.2f}, {1.8f, -2.0f}, {-3.1f, 0.2f}, {3.6f, -0.4f}, {-0.9f, -3.0f}, {-1.4f, 4.1f}};

    private OverworldBoard() {
    }

    // ---- the board's record

    /** What the board keeps: counts, the places it can send the player, and the notices up. */
    static final class Record {
        int posted, paid, rescued, tx, ty;
        float ground;
        /** Whether the elder has sent the player to the board yet; until then it shows no notices. */
        boolean open;
        /** id, kind, ring, how many it began with. */
        final List<String[]> lairs = new ArrayList<String[]>();
        /** id ("dfo-ground-N-at-X-Y-PLACE"), what lies there (LYING), ring. */
        final List<String[]> grounds = new ArrayList<String[]>();
        /** travel path, ring. */
        final List<String[]> entrances = new ArrayList<String[]>();
        /** x, y, place, ring; empty if the land had nowhere for a camp. */
        String[] hermit = null;
        final OverworldQuests.Quest[] notices = new OverworldQuests.Quest[SLOTS];

        String write() {
            StringBuilder out = new StringBuilder();
            out.append("board 2|").append(posted).append('|').append(paid).append('|').append(rescued).append('|').append(tx).append('|').append(ty).append('|').append(ground).append('|').append(open ? 1 : 0).append('\n');
            out.append("lairs ").append(join(lairs)).append('\n');
            out.append("grounds ").append(join(grounds)).append('\n');
            out.append("entrances ").append(join(entrances)).append('\n');
            out.append("hermit ").append(hermit == null ? "" : String.join(",", hermit)).append('\n');
            out.append("notices ");
            for (int k = 0; k < SLOTS; k++) out.append(k > 0 ? "~" : "").append(notices[k] == null ? "-" : notices[k].write());
            return out.toString();
        }

        private static String join(List<String[]> list) {
            StringBuilder out = new StringBuilder();
            for (String[] a : list) out.append(out.length() > 0 ? "~" : "").append(String.join(",", a));
            return out.toString();
        }

        static Record read(String text) {
            if (text == null || !text.startsWith("board 2|")) return null;
            Record r = new Record();
            for (String line : text.split("\n")) {
                int space = line.indexOf(' ');
                if (space < 0) continue;
                String name = line.substring(0, space), rest = line.substring(space + 1);
                if (name.equals("board")) {
                    String[] p = rest.split("\\|", -1);
                    r.posted = Main.number(p[1], 0);
                    r.paid = Main.number(p[2], 0);
                    r.rescued = Main.number(p[3], 0);
                    r.tx = Main.number(p[4], 0);
                    r.ty = Main.number(p[5], 0);
                    r.ground = Float.parseFloat(p[6]);
                    r.open = "1".equals(p[7]);
                } else if (name.equals("notices")) {
                    String[] p = rest.split("~", -1);
                    for (int k = 0; k < SLOTS && k < p.length; k++) r.notices[k] = p[k].equals("-") ? null : OverworldQuests.Quest.read(p[k]);
                } else if (name.equals("hermit")) {
                    r.hermit = rest.isEmpty() ? null : rest.split(",", -1);
                } else {
                    List<String[]> into = name.equals("lairs") ? r.lairs : name.equals("grounds") ? r.grounds : name.equals("entrances") ? r.entrances : null;
                    if (into == null || rest.isEmpty()) continue;
                    for (String a : rest.split("~")) into.add(a.split(",", -1));
                }
            }
            return r;
        }

        String[] lair(String id) {
            for (String[] a : lairs) if (a[0].equals(id)) return a;
            return null;
        }

        String[] groundOf(String id) {
            for (String[] a : grounds) if (a[0].equals(id)) return a;
            return null;
        }

        int ringOf(String key) {
            for (String[] a : entrances) if (a[0].equals(key)) return Main.number(a[1], 0);
            String[] lair = lair(key);
            if (lair != null) return Main.number(lair[2], 0);
            String[] g = groundOf(key);
            return g == null ? 0 : Main.number(g[2], 0);
        }
    }

    static Trigger board(Level level) {
        if (level == null) return null;
        for (int ei = 0; ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (e instanceof Trigger && BOARD.equals(e.id)) return (Trigger) e;
        }
        return null;
    }

    static Record record(Level level) {
        Trigger b = board(level);
        return b == null ? null : Record.read(b.triggerValue);
    }

    static void write(Level level, Record r) {
        Trigger b = board(level);
        if (b != null) b.triggerValue = r.write();
    }

    // ---- building, with the outdoor level

    /** Puts up the board in the town, the hermit's camp in the land, and the first three notices (after the lairs). */
    static void build(OverworldLand l, float[] walk) {
        Overworld o = l.o;
        Record r = new Record();
        r.tx = l.townX;
        r.ty = l.townY;
        r.ground = l.townGround;
        float most = 1f;
        // The farthest walk over dry land (as the lairs measure it: crossing the water costs far more).
        for (int i = 0; i < walk.length; i++) if (walk[i] < Float.MAX_VALUE && !l.wet(i % l.N, i / l.N)) most = Math.max(most, walk[i]);
        if (o.creatures != null) for (OverworldCreatures.Lair lair : o.creatures.lairs) r.lairs.add(new String[] {lair.id, String.valueOf(lair.kind), String.valueOf(lair.ring), String.valueOf(lair.count)});
        for (Overworld.Entrance e : o.entrances) if (!e.sealed) r.entrances.add(new String[] {e.key, String.valueOf(e.ring)});
        grounds(l, walk, most, r);
        r.hermit = camp(l, walk, most);

        // The notices, on the board on the north side of the square (one of the town's shapes: OverworldTown.streets), facing the well.
        float g = l.townGround, bx = l.townX + 2.6f, by = l.townY - 3.6f;
        for (int k = 0; k < SLOTS; k++) {
            float nx = bx + (k - 1) * 0.6f;
            Sprite paper = new Sprite(nx, by + 0.16f, g + 0.5f + 0.34f, 60, true);
            paper.spriteAtlas = "item";
            paper.artType = Entity.ArtType.item;
            paper.scale = 0.55f;
            paper.id = PAPER + k;
            l.level.entities.add(paper);
            Trigger notice = new Trigger();
            notice.id = NOTICE + k;
            notice.triggerType = Trigger.TriggerType.USE;
            notice.useVerb = "Read the notice";
            notice.triggersId = null;
            notice.triggerResets = true;
            notice.triggerResetTime = 0.4f;
            notice.hidden = true;
            notice.isSolid = false;
            notice.collision.set(0.25f, 0.12f, 0.55f);
            notice.x = nx;
            notice.y = by + 0.3f;
            notice.z = g + 0.5f + 0.45f;
            l.level.entities.add(notice);
        }
        l.level.entities.add(new Light(bx + 0.5f, by + 1.2f, g + 1.6f, new Color(1f, 0.72f, 0.42f, 1f), 3.5f, false, false));
        Trigger record = new Trigger();
        record.id = BOARD;
        record.triggersId = null;
        record.hidden = true;
        record.isSolid = false;
        record.collision.set(0.01f, 0.01f, 0.01f);
        record.x = bx;
        record.y = by;
        record.z = g - 50f;   // out of anyone's way
        l.level.entities.add(record);
        int blocked = l.sq((int) Math.floor(bx), (int) Math.floor(by));
        l.blocked[blocked] = true;

        Random dice = new Random(Dungeon.mix(o.seed, 90, -1));
        for (int k = 0; k < SLOTS; k++) r.notices[k] = post(l.level, r, o.seed, null, dice.nextInt(1000));
        record.triggerValue = r.write();
        Main.log("the board: " + r.lairs.size() + " lairs, " + r.grounds.size() + " gathering grounds, " + r.entrances.size() + " entrances, hermit " + (r.hermit == null ? "none" : r.hermit[2] + " at " + r.hermit[0] + "," + r.hermit[1]));
        for (OverworldQuests.Quest q : r.notices) if (q != null) Main.log("  the board's notice: " + q.write());
    }

    /** Gathering grounds: woods with room, away from the lairs (wild apples), and each ruin (old skulls). */
    private static void grounds(OverworldLand l, float[] walk, float most, Record r) {
        int N = l.N, made = 0;
        for (int pass = 0; pass < 2 && made < 2; pass++) {
            int bx = -1, by = -1;
            float best = -1f;
            for (int y = 12; y < N - 12; y += 3) for (int x = 12; x < N - 12; x += 3) {
                int i = l.sq(x, y);
                if (walk[i] == Float.MAX_VALUE || l.biome[i] != OverworldLand.FOREST || !open(l, x, y)) continue;
                float share = walk[i] / most;
                if (share < 0.12f || share > (pass == 0 ? 0.45f : 0.75f)) continue;
                if (!apart(l, r, x, y, 12f)) continue;
                int room = 0;
                for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) if (open(l, x + dx, y + dy) && l.sameStep(i, l.sq(x + dx, y + dy))) room++;
                if (room < 20 || OverworldWood.trees(l, x, y) < (pass == 0 ? 6 : 4)) continue;
                float score = l.roll(x, y, 400 + pass) - share * 0.5f;
                if (score > best) {
                    best = score;
                    bx = x;
                    by = y;
                }
            }
            if (bx < 0) continue;
            float share = walk[l.sq(bx, by)] / most;
            r.grounds.add(new String[] {GROUND + made + "-at-" + bx + "-" + by + "-the_woods", "0", String.valueOf(share < 0.4f ? 0 : share < 0.6f ? 1 : 2)});
            made++;
        }
        for (int[] ruin : l.ruins) {
            float share = walk[l.sq(ruin[0], ruin[1])] == Float.MAX_VALUE ? 0.5f : walk[l.sq(ruin[0], ruin[1])] / most;
            String place = "the old " + new String[] {"watchtower", "chapel", "farmstead"}[ruin[2]];
            r.grounds.add(new String[] {GROUND + made + "-at-" + ruin[0] + "-" + ruin[1] + "-" + place.replace(' ', '_'), "1", String.valueOf(share < 0.4f ? 0 : share < 0.6f ? 1 : 2)});
            made++;
        }
    }

    private static boolean open(OverworldLand l, int x, int y) {
        if (!l.inside(x, y, 2)) return false;
        int i = l.sq(x, y);
        byte b = l.biome[i];
        Tile t = l.level.tiles[i];
        return !l.blocked[i] && !l.river[i] && !l.wet(x, y) && b != OverworldLand.ROAD && b != OverworldLand.TOWN && b != OverworldLand.BUILT && b != OverworldLand.WATER
                && t != null && !t.renderSolid && !t.blockMotion;
    }

    private static boolean apart(OverworldLand l, Record r, int x, int y, float fromLairs) {
        if (Math.hypot(x - l.townX, y - l.townY) < 22) return false;
        for (String[] lair : r.lairs) {
            Object[] w = OverworldCreatures.where(lair[0]);
            if (w != null && Math.hypot(x - (Integer) w[0], y - (Integer) w[1]) < fromLairs) return false;
        }
        for (Overworld.Entrance e : l.o.entrances) if (Math.hypot(x - e.x, y - e.y) < 10) return false;
        for (int[] ruin : l.ruins) if (Math.hypot(x - ruin[0], y - ruin[1]) < 10) return false;
        return true;
    }

    /** How far from the town the hermit's camp is at least, and the walk to it that is best. */
    private static final float HERMIT_OFF = 48f, HERMIT_WALK = 110f;

    /**
     * The hermit's camp: a tent, a campfire and a log, a long way out in the woods or the hills, off every road and away
     * from every other place, in a hollow if there is one, with trees put close round it: it is seen from a few steps off
     * and no further. x, y, place, ring.
     */
    private static String[] camp(OverworldLand l, float[] walk, float most) {
        int N = l.N, bx = -1, by = -1;
        float straightest = Float.MAX_VALUE;
        Record none = new Record();
        if (l.o.creatures != null) for (OverworldCreatures.Lair lair : l.o.creatures.lairs) none.lairs.add(new String[] {lair.id});
        // On level ground first, then on what there is: a camp once stood on a mountainside, its hermit in the ground to the chin.
        for (int pass = 0; pass < 3 && straightest > 2.2f; pass++) {
            List<float[]> all = new ArrayList<float[]>();
            for (int y = 12; y < N - 12; y += 2) for (int x = 12; x < N - 12; x += 2) {
                int i = l.sq(x, y);
                if (walk[i] == Float.MAX_VALUE || !open(l, x, y)) continue;
                byte b = l.biome[i];
                if (b != OverworldLand.HIGH && b != OverworldLand.FOREST && b != OverworldLand.MEADOW) continue;
                float off = (float) Math.hypot(x - l.townX, y - l.townY);
                if (off < HERMIT_OFF - 8f * pass || walk[i] > 0.95f * most) continue;
                if (!apart(l, none, x, y, 14f)) continue;
                // Nor by anything else there is to come upon: whoever goes to an old mine should not trip over his tent.
                float other = Float.MAX_VALUE;
                for (int[] p : l.places) other = Math.min(other, (float) Math.hypot(x - p[0], y - p[1]));
                for (int[] p : l.ruins) other = Math.min(other, (float) Math.hypot(x - p[0], y - p[1]));
                for (Overworld.Entrance e : l.o.entrances) other = Math.min(other, (float) Math.hypot(x - e.x, y - e.y));
                if (other < 15 - 2 * pass) continue;
                // Room for the tent, the fire, the log and the hermit: the squares round it open, on one step, nearly level.
                boolean even = true;
                for (int dy = -1; dy <= 1 && even; dy++) for (int dx = -1; dx <= 1 && even; dx++) {
                    even = open(l, x + dx, y + dy) && l.sameStep(i, l.sq(x + dx, y + dy)) && Math.abs(l.mean(x + dx, y + dy) - l.mean(x, y)) < 0.5f;
                }
                if (!even) continue;
                float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                for (int cy = y - 1; cy <= y + 2; cy++) for (int cx = x - 1; cx <= x + 2; cx++) {
                    lo = Math.min(lo, l.corner[l.at(cx, cy)]);
                    hi = Math.max(hi, l.corner[l.at(cx, cy)]);
                }
                if (hi - lo > 0.45f + 0.45f * pass) continue;
                // Not up in the mountains round the edge where there is room elsewhere, and another way from the town than the other jobs.
                boolean rim = Math.min(Math.min(x, y), Math.min(N - x, N - y)) < 20;
                // Ground higher all round hides it.
                float round = 0;
                for (int k = 0; k < 8; k++) round += l.mean(x + (int) Math.round(6 * Math.cos(k * Math.PI / 4)), y + (int) Math.round(6 * Math.sin(k * Math.PI / 4))) / 8f;
                float hollow = Math.max(-0.4f, Math.min(0.4f, 0.3f * (round - l.mean(x, y))));
                float score = 0.5f * l.roll(x, y, 410) + (b == OverworldLand.FOREST ? 0.7f : b == OverworldLand.HIGH ? 0.4f : 0f) - Math.abs(walk[i] - HERMIT_WALK) / (walk[i] > HERMIT_WALK ? 40f : 70f) - Math.max(0f, walk[i] - 1.8f * off) / 30f + hollow - 0.6f * (hi - lo) - (rim ? 0.5f : 0f) - 0.8f * l.crowded(x, y) - 0.14f * (14 - OverworldWood.fromRoad(l, x, y, 14));   // and off by itself, not by a road
                all.add(new float[] {score, x, y});
            }
            // The best of them that a trail comes to without going half round the land for it (a river lies in some ways): of the
            // first few, each some way from the others, the one with the straightest.
            all.sort((a, b) -> Float.compare(b[0], a[0]));
            List<float[]> tried = new ArrayList<float[]>();
            for (float[] at : all) {
                if (tried.size() >= (straightest < 2.2f ? 14 : 40) || straightest < 1.75f) break;
                boolean near = false;
                for (float[] t : tried) near |= Math.hypot(t[1] - at[1], t[2] - at[2]) < 18;
                if (near) continue;
                tried.add(at);
                int steps = OverworldTrail.way(l, (int) at[1], (int) at[2], null).size();
                float bend = steps <= 2 ? 1000f : steps / (float) Math.hypot(at[1] - l.townX, at[2] - l.townY);
                if (bx >= 0 && bend >= straightest) continue;
                straightest = bend;
                bx = (int) at[1];
                by = (int) at[2];
            }
        }
        if (bx < 0) return null;
        float g = l.level(bx, by, 1), x = bx + 0.5f, y = by + 0.5f;   // the camp's own ground made level
        byte b = l.biome[l.sq(bx, by)];
        String place = b == OverworldLand.HIGH ? "the hills" : b == OverworldLand.FOREST ? "the woods" : "the fields";
        // A clearing: no tree within reach of its crown, nor rock, bush or log, where the camp goes.
        int cleared = 0;
        for (int k = l.level.static_entities.size - 1; k >= 0; k--) {
            Entity e = l.level.static_entities.get(k);
            if (!(e instanceof com.interrupt.dungeoneer.entities.Model) || Math.hypot(e.x - x, e.y - y) > 4.2f) continue;
            String mesh = ((com.interrupt.dungeoneer.entities.Model) e).meshFile;
            if (mesh == null || !(mesh.endsWith("tree.obj") || mesh.endsWith("pine.obj"))) continue;
            l.level.static_entities.removeIndex(k);
            l.blocked[l.sq((int) Math.floor(e.x), (int) Math.floor(e.y))] = false;
            l.o.trees--;
            cleared++;
        }
        for (int k = l.level.entities.size - 1; k >= 0; k--) {
            Entity e = l.level.entities.get(k);
            if (!(e instanceof Prefab) || Math.hypot(e.x - x, e.y - y) > 3.6f) continue;
            l.level.entities.removeIndex(k);
            l.blocked[l.sq((int) Math.floor(e.x), (int) Math.floor(e.y))] = false;
            cleared++;
        }
        l.prop("Misc Meshes", "Tent", x - 1.2f, y - 1.0f, l.mean(bx - 1, by - 1), 200f, true);
        l.prop("Misc Meshes", "Campfire", x, y + 0.6f, g, 0f, true);
        l.prop("Generator", "Campfire", x, y + 0.6f, g, 0f, false);
        l.prop("Misc Meshes", "Log", x + 1.1f, y + 0.7f, g, 0f, true);
        l.level.entities.add(new Light(x, y + 0.6f, g + 0.9f, new Color(1f, 0.6f, 0.3f, 1f), 5f, false, false));
        Entity hermit = EntityManager.instance == null ? null : EntityManager.instance.getEntity("NPCs", "Hoody");
        if (hermit != null) {
            hermit.x = x + 0.9f;
            hermit.y = y - 0.3f;
            OverworldFooting.stand(l.level, hermit);
            hermit.id = HERMIT + "-person";
            l.level.entities.add(hermit);
        }
        Trigger talk = new Trigger();
        talk.id = HERMIT;
        talk.triggerType = Trigger.TriggerType.USE;
        talk.useVerb = "Talk to the hermit";
        talk.triggersId = null;
        talk.triggerResets = true;
        talk.triggerResetTime = 0.4f;
        talk.hidden = true;
        talk.isSolid = true;
        talk.collision.set(0.3f, 0.3f, 0.9f);
        talk.x = x + 0.9f;
        talk.y = y - 0.3f;
        OverworldFooting.stand(l.level, talk);
        l.level.entities.add(talk);
        l.blocked[l.sq((int) Math.floor(x + 0.9f), (int) Math.floor(y - 0.3f))] = true;
        OverworldTrail.make(l, bx, by);
        int hidden = l.screen(bx, by, 4.3f, 9f);
        float share = walk[l.sq(bx, by)] / most;
        Main.log(String.format(Locale.ROOT, "the hermit's camp in %s at (%d, %d), %.0f squares off and %.0f squares' walk from the town, %d trees and stones cleared, %d trees put round it", place, bx, by, Math.hypot(bx - l.townX, by - l.townY), walk[l.sq(bx, by)], cleared, hidden));
        return new String[] {String.valueOf(bx), String.valueOf(by), place, String.valueOf(share < 0.4f ? 0 : share < 0.6f ? 1 : 2), String.valueOf(Math.round(walk[l.sq(bx, by)]))};
    }

    // ---- notices

    /**
     * A new notice: its kind and place from the seed and how many were put up before it, none asking for the same as
     * another up or in hand, nor for a lair the elder is still asking about. In the level (outdoors), a lair it names that has
     * too few beasts is filled again. Null if nothing could be asked (never, with the hermit and the grounds).
     */
    static OverworldQuests.Quest post(Level level, Record r, long seed, Player player, int salt) {
        Random dice = new Random(Dungeon.mix(seed, 91, r.posted * 31 + salt));
        r.posted++;
        List<String> busy = new ArrayList<String>();
        for (OverworldQuests.Quest q : r.notices) if (q != null && q.state < 2) busy.add(q.type + "|" + q.key);
        List<String> busyTypes = new ArrayList<String>();
        for (OverworldQuests.Quest q : r.notices) if (q != null && q.state < 2) busyTypes.add(q.type);
        List<String> busyLairs = new ArrayList<String>();
        for (OverworldQuests.Quest q : r.notices) if (q != null && q.state < 2) busyLairs.add(q.key);
        Trigger elder = OverworldQuests.elder(level);
        if (elder != null) for (OverworldQuests.Quest q : OverworldQuests.read(elder)) if (OverworldQuests.CLEAR.equals(q.type) && q.state < 2) busyLairs.add(q.key);
        OverworldQuestWatch.Task elderTask = OverworldQuestWatch.held(player);
        if (elderTask != null) busyLairs.add(elderTask.key);

        List<OverworldQuests.Quest> choices = new ArrayList<OverworldQuests.Quest>();
        // Clears and trophies: any lair not asked about elsewhere.
        for (String[] lair : r.lairs) {
            if (busyLairs.contains(lair[0])) continue;
            int kind = Main.number(lair[1], 0), ring = Main.number(lair[2], 0);
            OverworldQuests.Quest clear = new OverworldQuests.Quest();
            clear.type = OverworldQuests.CLEAR;
            clear.key = lair[0];
            clear.ring = ring;
            clear.what = OverworldCreatures.KINDS[kind][0] + ":" + OverworldCreatures.KINDS[kind][1];
            clear.need = Math.max(2, Main.number(lair[3], 3));
            clear.reward = 8 + 3 * clear.need + 6 * ring;
            choices.add(clear);
            if (TROPHY[kind] != null) {
                OverworldQuests.Quest gather = new OverworldQuests.Quest();
                gather.type = GATHER;
                gather.key = lair[0];
                gather.ring = ring;
                gather.what = TROPHY[kind][0];
                gather.need = 3 + dice.nextInt(2);
                gather.reward = 7 * gather.need + 6 * ring;
                choices.add(gather);
            }
        }
        for (String[] gr : r.grounds) {
            OverworldQuests.Quest gather = new OverworldQuests.Quest();
            gather.type = GATHER;
            gather.key = gr[0];
            gather.ring = Main.number(gr[2], 0);
            gather.what = LYING[Main.number(gr[1], 0)][0];
            gather.need = 4 + dice.nextInt(3);
            gather.reward = 3 * gather.need + 6 + 6 * gather.ring;
            choices.add(gather);
        }
        List<String> kinds = OverworldQuests.kinds();
        for (String[] e : r.entrances) {
            int ring = Main.number(e[1], 0), floors = OverworldQuests.floorsOf(e[0]);
            if (!kinds.isEmpty()) {
                OverworldQuests.Quest kill = new OverworldQuests.Quest();
                kill.type = OverworldQuests.KILL;
                kill.key = e[0];
                kill.ring = ring;
                kill.what = OverworldQuests.THEME + ":" + kinds.get(dice.nextInt(kinds.size()));
                kill.need = 3 + ring + dice.nextInt(2);
                kill.reward = 5 * kill.need + 10 * ring;
                choices.add(kill);
            }
            if (floors >= 2) {
                OverworldQuests.Quest deep = new OverworldQuests.Quest();
                deep.type = OverworldQuests.DEEP;
                deep.key = e[0];
                deep.ring = ring;
                deep.need = floors;
                deep.reward = 10 * floors + 15 * ring;
                choices.add(deep);
            }
            OverworldQuests.Quest rescue = new OverworldQuests.Quest();
            rescue.type = RESCUE;
            rescue.key = e[0];
            rescue.ring = ring;
            rescue.what = LOST_NAMES[dice.nextInt(LOST_NAMES.length)];
            rescue.need = 1;
            rescue.reward = 35 + 20 * ring + 5 * floors;
            choices.add(rescue);
        }
        if (r.hermit != null) {
            OverworldQuests.Quest deliver = new OverworldQuests.Quest();
            deliver.type = DELIVER;
            deliver.key = HERMIT;
            deliver.ring = Main.number(r.hermit[3], 1);
            deliver.what = PARCELS[dice.nextInt(PARCELS.length)][0];
            deliver.need = 1;
            deliver.reward = 10 + Main.number(r.hermit.length > 4 ? r.hermit[4] : "80", 80) / 8;
            choices.add(deliver);
        }
        // Not the same kind in the same place as one up; a kind not on the board yet when there is one.
        List<OverworldQuests.Quest> fresh = new ArrayList<OverworldQuests.Quest>(), other = new ArrayList<OverworldQuests.Quest>();
        for (OverworldQuests.Quest q : choices) {
            if (busy.contains(q.type + "|" + q.key) || (GATHER.equals(q.type) || OverworldQuests.CLEAR.equals(q.type)) && busyLairs.contains(q.key)) continue;
            if (busyTypes.contains(q.type)) other.add(q);
            else fresh.add(q);
        }
        List<OverworldQuests.Quest> from = fresh.isEmpty() ? other : fresh;
        if (from.isEmpty()) return null;
        // Each kind as likely as another, then a place of that kind, the nearer the likelier.
        List<String> types = new ArrayList<String>();
        for (OverworldQuests.Quest q : from) if (!types.contains(q.type)) types.add(q.type);
        String type = types.get(dice.nextInt(types.size()));
        List<OverworldQuests.Quest> ofType = new ArrayList<OverworldQuests.Quest>();
        for (OverworldQuests.Quest q : from) if (q.type.equals(type)) for (int w = 0; w < 4 - Math.min(3, q.ring); w++) ofType.add(q);
        OverworldQuests.Quest q = ofType.get(dice.nextInt(ofType.size()));
        if (OverworldQuests.CLEAR.equals(q.type) && level != null) {
            // A lair emptied before is filled again: the beasts come back.
            String[] lair = r.lair(q.key);
            int living = OverworldCreatures.living(level, q.key);
            if (living < 2) living += refill(level, q.key, Main.number(lair[1], 0), Main.number(lair[2], 0), Main.number(lair[3], 3));
            if (living < 1) return post(level, r, seed, player, salt + 1);
            q.need = living;
            q.reward = 8 + 3 * q.need + 6 * q.ring;
        }
        q.from = poster(r, q, dice);
        return q;
    }

    /** What each thing gathered is wanted by: the poster of a gather. */
    private static int wants(String what) {
        if ("Slime Jelly".equals(what)) return OverworldRewards.MAGE;
        if ("Worm Hide".equals(what)) return OverworldRewards.ARMOURER;
        if ("Old Skull".equals(what)) return OverworldRewards.PRIEST;
        return OverworldRewards.APOTHECARY;
    }

    /** Who puts a notice up: for a gather, who wants the thing; otherwise one of the townsfolk with nothing on the board yet. */
    private static int poster(Record r, OverworldQuests.Quest q, Random dice) {
        if (GATHER.equals(q.type)) return wants(q.what);
        List<Integer> free = new ArrayList<Integer>(), all = new ArrayList<Integer>();
        for (int i = 0; i < OverworldRewards.POSTERS.length; i++) {
            all.add(i);
            boolean up = false;
            for (OverworldQuests.Quest n : r.notices) up |= n != null && n != q && n.state < 2 && n.from == i;
            if (!up) free.add(i);
        }
        List<Integer> from = free.isEmpty() ? all : free;
        return from.get(dice.nextInt(from.size()));
    }

    /**
     * The item each notice up pays, chosen for the player as they are now: picked when first seen, and again for a notice
     * not yet taken when the player has come to have better (or had nothing better offered before). A notice taken keeps
     * what it promised.
     */
    static boolean refresh(Record r, Player p, long seed) {
        if (r == null || p == null || Game.GetItemManager() == null) return false;
        boolean changed = false;
        for (int k = 0; k < SLOTS; k++) {
            OverworldQuests.Quest q = r.notices[k];
            if (q == null || q.state != 0) continue;
            OverworldRewards.Reward had = q.reward();
            boolean stale = q.item.isEmpty() || NOTHING.equals(q.item);
            if (had != null) {
                Item it = OverworldRewards.make(had);
                String slot = OverworldRewards.slotOf(it);
                if (it == null) stale = true;
                else if (!slot.isEmpty() && OverworldRewards.power(it) < OverworldRewards.power(OverworldRewards.best(p, slot)) * 0.95f - 0.01f) stale = true;
            }
            if (!stale) continue;
            int level = OverworldRewards.level(p, q.ring, false);
            OverworldRewards.Reward pick = OverworldRewards.forPoster(p, q.from, level, new Random(Dungeon.mix(seed, 93, r.posted * 7 + k * 131 + p.level * 1009 + q.key.hashCode())));
            String item = pick == null ? NOTHING : pick.write();
            if (!item.equals(q.item)) {
                q.item = item;
                changed = true;
            }
        }
        return changed;
    }

    /** A notice's item when its poster has nothing better than what the player carries: the gold is doubled instead. */
    static final String NOTHING = "-";

    /** The gold a notice pays: doubled when its poster has nothing for the player. */
    static int gold(OverworldQuests.Quest q) {
        return q.reward * (NOTHING.equals(q.item) ? 2 : 1);
    }

    /** "25 gold and a Steel mace": what a notice pays, as said. */
    static String pays(OverworldQuests.Quest q) {
        OverworldRewards.Reward r = q.reward();
        return gold(q) + " gold" + (r == null ? "" : " and " + OverworldRewards.name(r));
    }

    /** "Bran the smith": who put a notice up, or "" for the elder's. */
    static String poster(OverworldQuests.Quest q) {
        return q.from >= 0 && q.from < OverworldRewards.POSTERS.length ? OverworldRewards.POSTERS[q.from][0] : "";
    }

    /** Why the notice is up, in its poster's words. */
    static String reason(OverworldQuests.Quest q) {
        int who = q.from;
        if (who < 0 || who >= OverworldRewards.POSTERS.length) return "";
        if (GATHER.equals(q.type)) {
            if ("Spider Fang".equals(q.what)) return "I draw the venom from them to make the cure for it. Half the shepherds have been bitten this season.";
            if ("Slime Jelly".equals(q.what)) return "The jelly holds a working better than any ink. I have run dry.";
            if ("Worm Hide".equals(q.what)) return "There is no better leather for a jerkin, and the town's hunters need jerkins.";
            if ("Old Skull".equals(q.what)) return "The dead of the old town lie unburied by the ruins. They should rest in the churchyard.";
            return "The wild apples make a cordial that keeps a fever down. There is fever in the town.";
        }
        if (RESCUE.equals(q.type)) {
            String[] kin = {"brother", "sister", "cousin", "apprentice", "neighbour", "oldest friend"};
            return q.what + " is my " + kin[Math.abs(q.what.hashCode() + who) % kin.length] + ". Bring them home, and I will pay in the best I make.";
        }
        if (DELIVER.equals(q.type)) return "The hermit was kind to me once, and nobody else will go that far out. I will pay you for the walk.";
        if (OverworldQuests.DEEP.equals(q.type)) {
            String[] below = {"the old smiths' forges", "yew roots that grow without light", "the armouries of the old town", "veins of gems", "mosses that heal", "the old shrines", "where the old ways lead"};
            return "They say " + below[who] + (who == 1 || who == 3 ? " are" : who == 6 ? " is" : " are") + " to be found at the bottom. I must know.";
        }
        String[] motive = {
            "My charcoal-burners will not go out while they are about, and without charcoal there is no forge.",
            "I need the yew from out there for my staves, and my cutters will not go.",
            "They have been at the hides drying on my racks.",
            "My couriers will not take the roads while they are about.",
            "My herb-gatherers will not go out while they are about.",
            "They dig at the graves. The dead must be left in peace.",
            "They trouble my readings of the old ways. The fewer of them, the clearer I see.",
        };
        return motive[who];
    }

    /** Puts n beasts of a kind back round a lair's centre (for a lair emptied before), from the level alone; how many. */
    static int refill(Level level, String id, int kind, int ring, int n) {
        Object[] w = OverworldCreatures.where(id);
        MonsterManager mm = Game.GetMonsterManager();
        if (w == null || mm == null) return 0;
        int cx = (Integer) w[0], cy = (Integer) w[1];
        Tile middle = level.getTileOrNull(cx, cy);
        if (middle == null) return 0;
        float h = middle.getFloorHeight(cx + 0.5f, cy + 0.5f);
        List<int[]> spots = new ArrayList<int[]>();
        OverworldReach walk = OverworldReach.town(level, 15f);
        for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) {
            Tile t = level.getTileOrNull(cx + dx, cy + dy);
            if (walk != null && walk.walk(cx + dx + 0.5f, cy + dy + 0.5f) < 0) continue;   // where the player can get at them
            if (t == null || t.blockMotion || t.renderSolid || t.IsSolid() || t.data != null && (t.data.isWater || t.data.isLava) || !t.CanSpawnHere()) continue;
            if (Math.abs(t.getFloorHeight(cx + dx + 0.5f, cy + dy + 0.5f) - h) > 1.2f) continue;
            spots.add(new int[] {cx + dx, cy + dy});
        }
        java.util.Collections.shuffle(spots, new Random(id.hashCode() * 31L + level.entities.size));
        spots.sort((a, b) -> Integer.compare(Math.abs(a[0] - cx) + Math.abs(a[1] - cy), Math.abs(b[0] - cx) + Math.abs(b[1] - cy)));
        int put = 0;
        List<int[]> used = new ArrayList<int[]>();
        for (int[] s : spots) {
            if (put >= n) break;
            boolean close = false;
            for (int[] u : used) close |= Math.abs(u[0] - s[0]) + Math.abs(u[1] - s[1]) < 2;
            if (close) continue;
            Monster m = mm.GetMonster(OverworldCreatures.KINDS[kind][0], OverworldCreatures.KINDS[kind][1]);
            if (m == null) break;
            m.x = s[0] + 0.5f;
            m.y = s[1] + 0.5f;
            m.z = level.getTile(s[0], s[1]).getFloorHeight(m.x, m.y) + 0.5f;
            m.Init(level, 1 + 4 * ring);
            if (!m.isActive) continue;
            m.id = id;
            level.SpawnEntity(m);
            used.add(s);
            put++;
        }
        Main.log("the board: " + put + " " + OverworldCreatures.KINDS[kind][1] + " back in the lair " + id);
        return put;
    }

    /** What a notice says, short, as looking at it shows: "Clear the bats on the hills (4): 25 gold and a Steel mace". */
    static String brief(OverworldQuests.Quest q) {
        String task = task(q);
        if (task.equals(q.type)) return task;
        if (OverworldQuests.SLAY.equals(q.type) || OverworldQuests.FETCH.equals(q.type) || q.from < 0) return task + ": " + (q.from < 0 && !q.item.isEmpty() ? OverworldQuests.pays(q) : q.reward + " gold");
        return task + ": " + pays(q);
    }

    /** What a notice asks, in a few words: "Clear the bats on the hills (4)". */
    static String task(OverworldQuests.Quest q) {
        return briefGold(q).replaceFirst(": \\d+ gold$", "");
    }

    private static String briefGold(OverworldQuests.Quest q) {
        String place = placeWord(q.key);
        if (OverworldQuests.CLEAR.equals(q.type)) return "Clear the " + OverworldQuests.kindName(q.what, 2) + " " + at(place) + place + " (" + q.need + "): " + q.reward + " gold";
        if (OverworldQuests.KILL.equals(q.type)) return "Kill " + q.need + " " + OverworldQuests.kindName(q.what, q.need) + " in " + place + ": " + q.reward + " gold";
        if (OverworldQuests.DEEP.equals(q.type)) return "Go to the bottom of " + place + ": " + q.reward + " gold";
        if (RESCUE.equals(q.type)) return "Find " + q.what + " in " + place + ": " + q.reward + " gold";
        if (GATHER.equals(q.type)) return "Bring " + q.need + " " + plural(q.what, q.need) + " from " + place + ": " + q.reward + " gold";
        if (DELIVER.equals(q.type)) return "Take a " + q.what.toLowerCase(Locale.ROOT) + " to the hermit: " + q.reward + " gold";
        // The elder's, for the quest log (OverworldLog).
        if (OverworldQuests.VISIT.equals(q.type)) {
            Level out = named != null ? named : Overworld.game == null ? null : Overworld.game.level;
            return "Fetch the " + q.what.toLowerCase(Locale.ROOT) + " from " + OverworldWood.visitName(out, q.key) + ": " + q.reward + " gold";
        }
        if (OverworldQuests.SLAY.equals(q.type) && OverworldCastle.key(q.key)) return "Slay the lord of the castle: " + q.reward + " gold";
        if (OverworldQuests.SLAY.equals(q.type)) return "Slay the guardian of " + place + ": " + q.reward + " gold";
        if (OverworldQuests.FETCH.equals(q.type)) {
            int thing = OverworldQuests.thingOf(q.key);
            return "Bring back the " + (thing < 0 ? "thing" : OverworldQuests.THINGS[thing][0]) + " from " + place + ": " + q.reward + " gold";
        }
        return q.type;
    }

    /** What a notice says in full, when it is taken. */
    static String ask(Game g, Record r, OverworldQuests.Quest q) {
        String where = OverworldQuests.where(g, q.key);
        if (OverworldQuests.CLEAR.equals(q.type)) {
            String name = OverworldQuests.what(q.what);
            String home = "SPIDER".equals(name) ? "nest" : name.endsWith("BAT") ? "roost" : "lair";
            return capital(OverworldQuests.kindName(q.what, 2)) + " have made a " + home + " " + where + ". Kill all " + q.need + " of them.";
        }
        if (OverworldQuests.KILL.equals(q.type)) return "Kill " + q.need + " " + OverworldQuests.kindName(q.what, q.need) + " in " + where + ".";
        if (OverworldQuests.DEEP.equals(q.type)) return "Wanted: someone to go down to the bottom of " + where + ", its " + OverworldQuests.ordinal(q.need) + " floor, and come back.";
        if (RESCUE.equals(q.type)) return q.what + " went into " + where + (where.contains(",") ? "," : "") + " and has not come back. Find them.";
        if (GATHER.equals(q.type)) {
            String[] ground = r.groundOf(q.key);
            if (ground != null) return capital(plural(q.what, 2)) + " are to be found " + groundWhere(g, ground) + ". Bring " + q.need + ".";
            return "The " + OverworldQuests.kindName(OverworldCreatures.KINDS[kindOfLair(r, q.key)][1], 2) + " " + where + " carry " + plural(q.what, 2) + ". Kill them, and bring " + q.need + ".";
        }
        if (DELIVER.equals(q.type)) {
            String[] h = r.hermit;
            return "The hermit lives by a campfire in " + h[2] + " to the " + OverworldQuests.way(Main.number(h[0], 0) - r.tx, Main.number(h[1], 0) - r.ty) + " of the town. " + OverworldTrail.directions(g.level, r.tx + 0.5f, r.ty + 0.5f) + " Take them this " + q.what.toLowerCase(Locale.ROOT) + ". They will pay.";
        }
        return q.type;
    }

    private static String groundWhere(Game g, String[] ground) {
        int[] c = groundAt(ground[0]);
        int x = c == null ? 0 : c[0], y = c == null ? 0 : c[1];
        String place = placeWord(ground[0]);
        Trigger elder = OverworldQuests.elder(g.level);
        float dx = x + 0.5f - (elder == null ? g.player.x : elder.x), dy = y + 0.5f - (elder == null ? g.player.y : elder.y);
        return at(place) + place + " to the " + OverworldQuests.way(dx, dy) + " of the town";
    }

    /** The ground's centre, from its id ("dfo-ground-N-at-X-Y-PLACE"). */
    static int[] groundAt(String id) {
        if (id == null || !id.startsWith(GROUND)) return null;
        String[] p = id.split("-", 7);
        return p.length < 7 ? null : new int[] {Main.number(p[4], 0), Main.number(p[5], 0)};
    }

    private static String at(String place) {
        return place.endsWith("shore") || place.endsWith("hills") || place.endsWith("heights") ? "on " : place.endsWith("crags") ? "among " : place.startsWith("the old") ? "at " : "in ";
    }

    /** A place's name alone: an entrance's, a lair's or a ground's. */
    private static String placeWord(String key) {
        Object[] lair = OverworldCreatures.where(key);
        if (lair != null) return (String) lair[2];
        if (key.startsWith(GROUND)) {
            String[] p = key.split("-", 7);
            return p.length < 7 ? "the land" : p[6].replace('_', ' ');
        }
        Level outdoors = named != null ? named : Overworld.game == null ? null : Overworld.game.level;
        if (outdoors != null) for (TriggeredWarp w : Overworld.warps(outdoors)) if (key.equals(w.travelPath)) return w.levelName;
        return "the dark";
    }

    private static int kindOfLair(Record r, String id) {
        String[] lair = r.lair(id);
        return lair == null ? 0 : Main.number(lair[1], 0);
    }

    static String plural(String name, int n) {
        return OverworldQuests.kindName(":" + name, n);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---- things

    private static String[] thing(String name) {
        for (String[] t : LYING) if (t[0].equals(name)) return t;
        for (String[] t : TROPHY) if (t != null && t[0].equals(name)) return t;
        for (String[] t : PARCELS) if (t[0].equals(name)) return t;
        for (String[] t : TABLET) if (t[0].equals(name)) return t;
        return null;
    }

    static Item make(String name, float x, float y, float z) {
        String[] t = thing(name);
        Item it = new Item(x, y, t == null ? 60 : Main.number(t[1], 60), Item.ItemType.junk, name);
        it.description = t == null ? "" : t[t.length - 1];
        it.cost = 1;
        it.z = z;
        if (OverworldWood.TABLET.equals(name)) it.spriteAtlas = "dfo_things";
        return it;
    }

    /** The prefix of a gathered thing's kind of stack. */
    static final String STACK = "dfo-";

    /**
     * A thing to gather: one of the game's stacks (as its arrows are), so that those picked up go into one place in the
     * pack, counted, and a gather of six does not fill it.
     */
    static Item gathered(String name, float x, float y, float z) {
        Item one = make(name, x, y, z);
        com.interrupt.dungeoneer.entities.items.ItemStack s = new com.interrupt.dungeoneer.entities.items.ItemStack(one, 1, STACK + name);
        s.name = name;
        s.description = one.description;
        s.cost = 1;
        s.x = x;
        s.y = y;
        s.z = z;
        if (OverworldWood.LOG.equals(name)) {
            // The game's items have no picture of a log, so one lying is the game's own model of it, a little smaller (a
            // stack's picture is drawn lower than its place, which would bury a model: not so here).
            s.meshFile = "meshes/log.obj";
            s.textureFile = "meshes.png";
            s.scale = 0.8f;
            s.yOffset = 0f;
        }
        return s;
    }

    /** How many things of a name are in the pack: a stack counts as its count. */
    static int count(Player p, String name) {
        int n = 0;
        for (Item it : carried(p, name)) n += it instanceof com.interrupt.dungeoneer.entities.items.ItemStack ? ((com.interrupt.dungeoneer.entities.items.ItemStack) it).count : 1;
        return n;
    }

    /** Takes n things of a name out of the pack, from its stacks first. */
    static void take(Player p, String name, int n) {
        for (Item it : carried(p, name)) {
            if (n <= 0) break;
            if (it instanceof com.interrupt.dungeoneer.entities.items.ItemStack && ((com.interrupt.dungeoneer.entities.items.ItemStack) it).count > n) {
                ((com.interrupt.dungeoneer.entities.items.ItemStack) it).count -= n;
                n = 0;
            } else {
                n -= it instanceof com.interrupt.dungeoneer.entities.items.ItemStack ? ((com.interrupt.dungeoneer.entities.items.ItemStack) it).count : 1;
                p.removeFromInventory(it);
            }
        }
    }

    /** The things of a name in the pack. */
    static List<Item> carried(Player p, String name) {
        List<Item> out = new ArrayList<Item>();
        if (p == null || name == null) return out;
        for (int i = 0; i < p.inventory.size; i++) {
            Item it = p.inventory.get(i);
            if (it != null && name.equals(it.name)) out.add(it);
        }
        return out;
    }

    /** A beast of a lair killed for a gather leaves the thing where it died, or where that can't be walked to, as near as can be. */
    static void leave(Level level, String name, Monster m) {
        float x = m.x, y = m.y;
        String moved = "";
        Tile t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
        OverworldReach walk = Overworld.named(level) ? OverworldReach.town(level, 60f) : null;
        if (walk != null && (t == null || !walk.near(x, y, t.getFloorHeight(x, y), 0.6f))) {
            float[] near = walk.nearest(x, y, 12f);
            if (near != null) {
                moved = String.format(Locale.ROOT, ", moved from (%.1f, %.1f) to where it can be walked to", x, y);
                x = near[0];
                y = near[1];
                t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
            }
        }
        float z = t == null ? m.z : t.getFloorHeight(x, y) + 0.5f;
        level.SpawnEntity(gathered(name, x, y, z));
        Main.log(String.format(Locale.ROOT, "the notice's gather: a %s left where the %s died (%.1f, %.1f)%s", name, m.name, x, y, moved));
    }

    /** One of the land's trees, standing (the woodlot's too). */
    static boolean trunk(Entity e) {
        String mesh = !e.isActive ? null : e instanceof com.interrupt.dungeoneer.entities.Model ? ((com.interrupt.dungeoneer.entities.Model) e).meshFile
                : e instanceof com.interrupt.dungeoneer.entities.Breakable && OverworldWood.TREE.equals(e.id) ? "tree.obj" : null;
        return mesh != null && (mesh.endsWith("tree.obj") || mesh.endsWith("pine.obj"));
    }

    /** Whether something is seen where it stands, so a thing lying in it would be hidden: the land's grass, stones and props. */
    private static boolean shows(Entity e) {
        return e.isActive && !e.hidden && !(e instanceof Light) && !(e instanceof Trigger) && !(e instanceof Monster) && !(e instanceof Player) && !(e instanceof Item)
                && !(e instanceof com.interrupt.dungeoneer.entities.AmbientSound) && !(e instanceof com.interrupt.dungeoneer.entities.ParticleEmitter);
    }

    /** How far a place is from what stands or grows nearest to it: from the side of what is solid, from the middle of the rest. */
    static float clearOf(Level level, float x, float y) {
        return clearOf(near(level, x, y, 3f), x, y);
    }

    private static float clearOf(List<Entity> all, float x, float y) {
        float least = 3f;
        for (Entity e : all) {
            float d = e.isSolid ? (float) Math.hypot(Math.max(0f, Math.abs(e.x - x) - e.collision.x), Math.max(0f, Math.abs(e.y - y) - e.collision.y)) : (float) Math.hypot(e.x - x, e.y - y);
            least = Math.min(least, d);
        }
        return least;
    }

    /** What stands or grows within so many squares of a place. */
    private static List<Entity> near(Level level, float x, float y, float r) {
        List<Entity> out = new ArrayList<Entity>();
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (Math.abs(e.x - x) <= r && Math.abs(e.y - y) <= r && (shows(e) || OverworldReach.stops(e))) out.add(e);
        }
        return out;
    }

    /** How near the middle of the town nothing to gather lies: its streets, its fields and the banks round them. */
    private static final int TOWNS = 18;

    /**
     * Where n things to gather would lie round a ground's middle: x, y and how far from a trunk (99: no matter). Each is
     * walked to from the town, off its ground and out in the open: beside nothing solid, in no grass or stones, in no square
     * a tree or fence stands in, so it is seen by whoever comes near. Apples lie under the trees, one to a tree first: a step
     * or two from the trunk. Too few such places, and they are looked for further out, then closer together, and at last
     * without the trees: whatever the land is like, all n are found.
     */
    static List<float[]> spots(Level level, String id, String name, int n, long seed, OverworldReach walk) {
        List<float[]> out = new ArrayList<float[]>();
        int[] c = groundAt(id);
        if (c == null || walk == null) return out;
        Record r = record(level);
        Random dice = new Random(seed);
        boolean apples = LYING[0][0].equals(name);
        List<Entity> all = near(level, c[0] + 0.5f, c[1] + 0.5f, 24f);
        Game g = Game.instance;
        // How far out, how far apart, how clear of what stands there, whether under a tree, and how far from the player.
        float[][] passes = {{7f, 2.2f, 0.55f, 1f, 5f}, {10f, 2f, 0.5f, 1f, 5f}, {10f, 1.4f, 0.4f, 1f, 0f}, {15f, 1.6f, 0.4f, 1f, 0f}, {8f, 1.6f, 0.4f, 0f, 0f}, {15f, 1.4f, 0.35f, 0f, 0f}, {24f, 1f, 0.3f, 0f, 0f}};
        for (float[] a : passes) {
            if (out.size() >= n) break;
            if (a[3] > 0f && !apples && a != passes[0] && a != passes[1]) continue;
            List<float[]> tries = new ArrayList<float[]>();
            if (apples && a[3] > 0f) {
                List<Entity> trunks = new ArrayList<Entity>();
                for (Entity e : all) if (trunk(e) && Math.hypot(e.x - c[0] - 0.5f, e.y - c[1] - 0.5f) <= a[0]) trunks.add(e);
                java.util.Collections.shuffle(trunks, dice);
                // Round every tree once, then again: so one lies under each before any has two.
                for (int round = 0; round < 12; round++) for (Entity e : trunks) {
                    double turn = dice.nextFloat() * Math.PI * 2, d = 1.0 + 0.8 * dice.nextFloat();
                    tries.add(new float[] {e.x + (float) (Math.cos(turn) * d), e.y + (float) (Math.sin(turn) * d)});
                }
            } else {
                int reach = (int) a[0];
                for (int dy = -reach; dy <= reach; dy++) for (int dx = -reach; dx <= reach; dx++) tries.add(new float[] {c[0] + dx + 0.3f + 0.4f * dice.nextFloat(), c[1] + dy + 0.3f + 0.4f * dice.nextFloat()});
                java.util.Collections.shuffle(tries, dice);
            }
            for (float[] at : tries) {
                if (out.size() >= n) break;
                float x = at[0], y = at[1];
                if (r != null && Math.max(Math.abs(x - r.tx - 0.5f), Math.abs(y - r.ty - 0.5f)) < TOWNS || g != null && g.player != null && Math.hypot(x - g.player.x, y - g.player.y) < a[4]) continue;
                if (walk.walk(x, y) < 0 || !walk.bare(x, y)) continue;
                Tile t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
                if (!t.CanSpawnHere() || Math.abs(t.slopeNE - t.slopeSW) > 0.6f || Math.abs(t.slopeNW - t.slopeSE) > 0.6f) continue;
                boolean fits = true;
                // Not at the foot of a bank or a wall: what lies there is held up on it by its own breadth.
                for (int q = 0; q < 4; q++) {
                    float qx = x + ((q & 1) == 0 ? -0.25f : 0.25f), qy = y + ((q >> 1) == 0 ? -0.25f : 0.25f);
                    Tile by = level.getTileOrNull((int) Math.floor(qx), (int) Math.floor(qy));
                    fits &= by != null && !by.blockMotion && by.getFloorHeight(qx, qy) < t.getFloorHeight(x, y) + 0.3f;
                }
                for (float[] u : out) fits &= Math.hypot(u[0] - x, u[1] - y) >= a[1];
                float trunk = 99f;
                for (Entity e : all) {
                    if (e.isSolid && Math.floor(e.x) == Math.floor(x) && Math.floor(e.y) == Math.floor(y)) fits = false;
                    if (apples && trunk(e)) trunk = Math.min(trunk, (float) Math.hypot(e.x - x, e.y - y));
                }
                if (fits && clearOf(all, x, y) >= a[2]) out.add(new float[] {x, y, trunk});
            }
        }
        return out;
    }

    /** Puts n things to gather round a ground's middle, where they can be walked to and seen (spots); how many. */
    static int scatter(Level level, String id, String name, int n, long seed) {
        List<float[]> spots = spots(level, id, name, n, seed, OverworldReach.town(level, 5f));
        StringBuilder at = new StringBuilder();
        for (float[] s : spots) {
            level.SpawnEntity(gathered(name, s[0], s[1], level.getTile((int) Math.floor(s[0]), (int) Math.floor(s[1])).getFloorHeight(s[0], s[1]) + 0.5f));
            at.append(String.format(Locale.ROOT, " (%.1f, %.1f)", s[0], s[1]));
        }
        Main.log("a gather: " + spots.size() + " " + name + " put round " + id + ":" + at);
        return spots.size();
    }

    // ---- the lost

    static Entity lost(Level level, String name) {
        if (level == null) return null;
        for (int ei = 0; ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if ((LOST + name).equals(e.id) && e.isActive) return e;
        }
        return null;
    }

    /**
     * Arriving where a rescue is asked: the lost one is put at the far end (by the orb's place on the bottom floor of a level
     * of floors; the square farthest on foot in one of the game's), unless they are there already. What was done, for the log.
     */
    static String putLost(Main main, Game g, String name) {
        Level level = g.level;
        if (lost(level, name) != null) return name + " is here already";
        float x = -1f, y = -1f;
        Layout l = main.tower == level ? Layout.now : null;
        if (l != null && l.goal != null && l.goal.orbX >= 0) {
            int f = l.goal.orbFloor, ox = l.originX[f] + l.goal.orbX, oy = l.originY[f] + l.goal.orbY;
            Tile orb = level.getTileOrNull(ox, oy);
            float oh = orb == null ? 0f : orb.getFloorHeight(ox + 0.5f, oy + 0.5f);
            int[][] near = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
            for (int[] d : near) {
                Tile t = level.getTileOrNull(ox + d[0], oy + d[1]);
                if (t == null || t.blockMotion || t.renderSolid || t.IsSolid() || t.data != null && (t.data.isWater || t.data.isLava)) continue;
                if (Math.abs(t.getFloorHeight(ox + d[0] + 0.5f, oy + d[1] + 0.5f) - oh) > 0.6f || l.floorAt(ox + d[0] + 0.5f, oy + d[1] + 0.5f) != f) continue;
                x = ox + d[0] + 0.5f;
                y = oy + d[1] + 0.5f;
                break;
            }
            if (x < 0) {
                x = ox + 0.5f;
                y = oy + 0.5f;
            }
        } else {
            int[] far = OverworldQuests.farthest(level, g.player.x, g.player.y);
            if (far == null) return "nowhere to put " + name;
            x = far[0] + 0.5f;
            y = far[1] + 0.5f;
        }
        Entity person = EntityManager.instance == null ? null : EntityManager.instance.getEntity("NPCs", "Samson");
        if (person == null) return "the game has no one to stand for " + name;
        person.x = x;
        person.y = y;
        OverworldFooting.stand(level, person);
        person.id = LOST + name;
        level.SpawnEntity(person);
        return String.format(Locale.ROOT, "%s put at (%.1f, %.1f)", name, x, y);
    }

    /** Someone brought home stands in the town afterwards. */
    private static void home(Level level, Record r, String name) {
        float[] at = HOME[r.rescued % HOME.length];
        r.rescued++;
        Entity person = EntityManager.instance == null ? null : EntityManager.instance.getEntity("NPCs", "Samson");
        if (person == null) return;
        person.x = r.tx + 0.5f + at[0];
        person.y = r.ty + 0.5f + at[1];
        person.z = r.ground + 0.5f;
        OverworldFooting.stand(level, person);
        person.id = RESCUED + name;
        level.SpawnEntity(person);
    }

    // ---- using the board and the hermit

    private static Level watchedIn;
    /** The outdoor level, whose entrances' names the notices give. */
    private static Level named;
    private static final List<Trigger> watched = new ArrayList<Trigger>();
    private static final Map<Trigger, Boolean> answered = new IdentityHashMap<Trigger, Boolean>();
    static int taken, handedIn, delivered;
    static String lastSaid = "";

    /** Once a frame outdoors: a notice or the hermit used (their trigger leaves waiting) is answered, once. */
    static void everyFrame(Game g) {
        if (watchedIn != g.level) {
            watchedIn = g.level;
            named = g.level;
            watched.clear();
            answered.clear();
            for (int ei = 0; ei < g.level.entities.size; ei++) {
                Entity e = g.level.entities.get(ei);
                if (e instanceof Trigger && e.id != null && (e.id.startsWith(NOTICE) || HERMIT.equals(e.id) || OverworldTrail.POST.equals(e.id))) watched.add((Trigger) e);
            }
            if (!watched.isEmpty()) {
                Record r = record(g.level);
                if (r != null && r.open && refresh(r, g.player, seedOf(g))) write(g.level, r);
                show(g.level, r);
            }
        }
        for (Trigger t : watched) {
            if (t.getTriggerStatus() == Trigger.TriggerStatus.WAITING) {
                answered.remove(t);
                continue;
            }
            if (answered.containsKey(t)) continue;
            answered.put(t, Boolean.TRUE);
            if (HERMIT.equals(t.id)) hermit(g);
            else if (OverworldTrail.POST.equals(t.id)) finish(g, record(g.level), OverworldTrail.sign(g), "A Signpost");
            else {
                Record r = record(g.level);
                // In play, the board's window: every notice side by side, to choose by what each pays.
                if (Main.PLAY && r != null && r.open && OverworldBoardWindow.open(g)) continue;
                use(g, Main.number(t.id.substring(NOTICE.length()), 0));
            }
        }
    }

    /** The elder sends the player to the board: it opens (once; true then), its notices chosen for the player as they are. */
    static boolean opens(Level level) {
        Record r = record(level);
        if (r == null || r.open) return false;
        r.open = true;
        Game g = Game.instance;
        if (g != null) refresh(r, g.player, seedOf(g));
        write(level, r);
        show(level, r);
        Main.log("the board: opened by the elder");
        return true;
    }

    /** The notices' papers shown or hidden, and what looking at each says. */
    static void show(Level level, Record r) {
        if (r == null) return;
        for (int ei = 0; ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (e.id == null) continue;
            if (e.id.startsWith(PAPER)) {
                int k = Main.number(e.id.substring(PAPER.length()), 0);
                e.hidden = !r.open || k >= SLOTS || r.notices[k] == null || r.notices[k].state != 0;
            } else if (e.id.startsWith(NOTICE) && e instanceof Trigger) {
                int k = Main.number(e.id.substring(NOTICE.length()), 0);
                OverworldQuests.Quest q = k < SLOTS ? r.notices[k] : null;
                String who = q == null || poster(q).isEmpty() ? "" : poster(q) + ": ";
                ((Trigger) e).useVerb = !r.open || q == null ? "Read the board" : Main.PLAY ? "Read the notices" : q.state == 0 ? "Take the notice: " + who + brief(q) : "Your notice: " + brief(q);
            }
        }
    }

    /** Using notice k: taking it, or for the one in hand, how far it has gone or handing it in. */
    static List<String> use(Game g, int k) {
        List<String> said = new ArrayList<String>();
        Record r = record(g.level);
        Player p = g.player;
        if (r == null || k < 0 || k >= SLOTS) return said;
        if (!r.open) {
            said.add("The board is bare but for one line, in the elder's hand: \"Work for the town is given out by me. Come and see me first.\"");
            return finish(g, r, said);
        }
        refresh(r, p, seedOf(g));
        OverworldQuestWatch.Task held = OverworldQuestWatch.held(p, OverworldQuestWatch.JOB);
        OverworldQuests.Quest q = r.notices[k];
        if (q == null) {
            r.notices[k] = q = post(g.level, r, seedOf(g), p, k);
            if (q == null) {
                said.add("The board is bare.");
                return finish(g, r, said);
            }
        }
        if (q.state == 1) {
            if (held == null || !q.same(held)) {
                // Taken, but not in hand: back up on the board.
                q.state = 0;
                said.add("The notice is back on the board.");
            } else if (DELIVER.equals(q.type)) {
                said.add("\"" + ask(g, r, q) + "\"");
                OverworldLog.given(p, OverworldQuestWatch.JOB, q, ask(g, r, q));
                String again = carried(p, q.what).isEmpty() ? OverworldQuestWatch.parcel(g, held, false, false) : null;
                said.add(again == null ? "You carry the " + q.what.toLowerCase(Locale.ROOT) + "." : again);
            } else if (held.done()) {
                handIn(g, r, k, q, said);
            } else {
                said.add("\"" + ask(g, r, q) + "\"");
                OverworldLog.given(p, OverworldQuestWatch.JOB, q, ask(g, r, q));
                said.add(progress(q, held));
                if (GATHER.equals(q.type)) {
                    boolean lair = r.groundOf(q.key) == null;
                    if (OverworldFinish.supply(g, held, true, false) > 0) said.add(lair ? "More of them have been seen there since." : "Someone has written under it: \"More have been seen there since. Look again.\"");
                    if (OverworldStore.count(p, q.what) > 0) said.add("Some of them are in your strongbox.");
                }
                if (OverworldCreatures.where(q.key) != null) OverworldFinish.home(g, q.key, true);
            }
            return finish(g, r, said);
        }
        // A notice up: taken, the one in hand (if any, and not done) going back up.
        if (held != null) {
            int mine = -1;
            for (int j = 0; j < SLOTS; j++) if (r.notices[j] != null && r.notices[j].state == 1 && r.notices[j].same(held)) mine = j;
            if (held.done() && mine >= 0 && !DELIVER.equals(held.type)) {
                said.add("You have a notice done. Hand it in first.");
                return finish(g, r, said);
            }
            if (mine >= 0) {
                r.notices[mine].state = 0;
                if (DELIVER.equals(r.notices[mine].type)) {
                    // The parcel goes back with it, out of the strongbox too: another is given with the notice.
                    for (Item it : carried(p, r.notices[mine].what)) p.removeFromInventory(it);
                    OverworldStore.remove(p, r.notices[mine].what);
                }
                said.add("You pin your notice back up.");
            }
            OverworldQuestWatch.drop(p, OverworldQuestWatch.JOB);
        }
        if (DELIVER.equals(q.type)) {
            Item parcel = make(q.what, p.x, p.y, p.z);
            if (!p.addToInventory(parcel)) {
                said.add("Your pack is full. Make room for the " + q.what.toLowerCase(Locale.ROOT) + ".");
                return finish(g, r, said);
            }
        }
        q.state = 1;
        OverworldQuestWatch.Task t = OverworldQuestWatch.hold(p, q, OverworldQuestWatch.JOB);
        if (OverworldCreatures.where(q.key) != null) OverworldFinish.home(g, q.key, true);
        taken++;
        if (OverworldQuests.CLEAR.equals(q.type)) OverworldQuestWatch.keep(p, t, Math.max(0, q.need - OverworldCreatures.living(g.level, q.key)));
        if (GATHER.equals(q.type)) {
            OverworldFinish.supply(g, t, true, true);
            OverworldQuestWatch.keep(p, t, Math.min(q.need, count(p, q.what)));
        }
        said.add("\"" + ask(g, r, q) + "\"" + (poster(q).isEmpty() ? "" : " - " + poster(q)));
        if (!reason(q).isEmpty()) said.add("\"" + reason(q) + "\"");
        said.add(poster(q).isEmpty() ? "\"" + (DELIVER.equals(q.type) ? "The hermit will pay you " : "The town will pay ") + gold(q) + " gold.\""
                : "It pays " + pays(q) + (NOTHING.equals(q.item) ? " (" + poster(q) + " has nothing better than what you carry, so pays double)." : "."));
        String hint = OverworldLog.given(p, OverworldQuestWatch.JOB, q, ask(g, r, q) + (reason(q).isEmpty() ? "" : " " + reason(q)));
        if (hint != null) said.add(hint);
        Main.log("the board: notice " + k + " taken, " + q.write());
        return finish(g, r, said);
    }

    private static void handIn(Game g, Record r, int k, OverworldQuests.Quest q, List<String> said) {
        Player p = g.player;
        if (GATHER.equals(q.type)) {
            take(p, q.what, q.need);
        }
        p.gold += gold(q);
        r.paid++;
        handedIn++;
        OverworldQuestWatch.drop(p, OverworldQuestWatch.JOB);
        OverworldLog.done(p, OverworldQuestWatch.JOB, q);
        said.add(thanks(q));
        said.add(paid(p, q, "the town's purse"));
        if (RESCUE.equals(q.type)) home(g.level, r, q.what);
        Main.log("the board: notice " + k + " handed in, " + gold(q) + " gold and " + (q.reward() == null ? "nothing" : q.item) + "; the player's gold is now " + p.gold + "; " + q.write());
        r.notices[k] = post(g.level, r, seedOf(g), p, k);
        if (r.notices[k] != null) said.add("A new notice goes up: " + brief(r.notices[k]) + ".");
    }

    /** The notice's item given (into the pack, or at the player's feet), and what is said of the payment. */
    private static String paid(Player p, OverworldQuests.Quest q, String purse) {
        OverworldRewards.Reward reward = q.reward();
        String given = reward == null ? "" : OverworldRewards.give(p, reward);
        if (poster(q).isEmpty()) return "You take " + gold(q) + " gold from " + purse + ".";
        return poster(q) + " pays you " + gold(q) + " gold" + (given.isEmpty() ? "" : " and " + given) + ".";
    }

    private static String thanks(OverworldQuests.Quest q) {
        if (OverworldQuests.CLEAR.equals(q.type)) return "The " + OverworldQuests.kindName(q.what, 2) + " are gone from " + placeWord(q.key) + ". The notice is done.";
        if (OverworldQuests.KILL.equals(q.type)) return q.need + " " + OverworldQuests.kindName(q.what, q.need) + " the fewer. The notice is done.";
        if (OverworldQuests.DEEP.equals(q.type)) return "You have seen the bottom of " + placeWord(q.key) + ". The notice is done.";
        if (RESCUE.equals(q.type)) return q.what + " is home, thanks to you.";
        if (GATHER.equals(q.type)) return "You leave the " + plural(q.what, q.need) + " in the box under the board.";
        return "The notice is done.";
    }

    private static String progress(OverworldQuests.Quest q, OverworldQuestWatch.Task t) {
        int c = t == null ? 0 : t.count;
        if (OverworldQuests.CLEAR.equals(q.type) || OverworldQuests.KILL.equals(q.type)) return c == 0 ? "You have killed none of them yet." : "You have killed " + c + " of them; " + (q.need - c) + " to go.";
        if (OverworldQuests.DEEP.equals(q.type)) return c <= 1 ? "You have not gone below the first floor yet." : "You have been down to the " + OverworldQuests.ordinal(c) + " floor.";
        if (RESCUE.equals(q.type)) return q.what + " is still missing.";
        if (GATHER.equals(q.type)) return "You have " + c + " of " + q.need + ".";
        return "";
    }

    /**
     * The hermit: takes the parcel the elder sent (the story's first jobs: he pays for it himself, in the town), or the one
     * the notice in hand is for, and pays for that; otherwise a word.
     */
    static List<String> hermit(Game g) {
        List<String> said = new ArrayList<String>();
        Record r = record(g.level);
        Player p = g.player;
        OverworldQuestWatch.Task sent = OverworldQuestWatch.held(p);
        if (sent != null && DELIVER.equals(sent.type) && !sent.done()) {
            List<Item> from = carried(p, sent.what);
            if (!from.isEmpty()) {
                p.removeFromInventory(from.get(0));
                OverworldQuestWatch.keep(p, sent, sent.need);
                delivered++;
                Game.RefreshUI();
                said.add("\"A " + sent.what.toLowerCase(Locale.ROOT) + ", and from the elder. So the old man still counts me among his own.\"");
                said.add("\"" + (OverworldTrail.record(g.level) == null ? "You found me with no path to follow?" : "You found the path, then? I let the grass have most of it. I did not come out here to be found.") + " Tell them I feel it too, out here. The ground has been talking in its sleep.\"");
                said.add("Go back to the elder.");
                Main.log("the hermit: the elder's " + sent.what + " delivered; the elder pays for it");
                return finish(g, r, said, "The Hermit");
            }
            if (OverworldQuestWatch.held(p, OverworldQuestWatch.JOB) == null) {
                said.add("\"The elder sent you with something. Where is it?\"");
                return finish(g, r, said, "The Hermit");
            }
        }
        OverworldQuestWatch.Task held = OverworldQuestWatch.held(p, OverworldQuestWatch.JOB);
        int k = -1;
        if (r != null && held != null && DELIVER.equals(held.type)) for (int j = 0; j < SLOTS; j++) if (r.notices[j] != null && r.notices[j].state == 1 && r.notices[j].same(held)) k = j;
        List<Item> parcel = held == null ? new ArrayList<Item>() : carried(p, held.what);
        if (k >= 0 && !parcel.isEmpty()) {
            OverworldQuests.Quest q = r.notices[k];
            p.removeFromInventory(parcel.get(0));
            p.gold += gold(q);
            r.paid++;
            delivered++;
            OverworldQuestWatch.drop(p, OverworldQuestWatch.JOB);
            OverworldLog.done(p, OverworldQuestWatch.JOB, q);
            said.add("\"A " + q.what.toLowerCase(Locale.ROOT) + "? Then the town remembers me. Here.\"");
            OverworldRewards.Reward reward = q.reward();
            String given = reward == null ? "" : OverworldRewards.give(p, reward);
            said.add("The hermit gives you " + gold(q) + " gold" + (given.isEmpty() ? "" : ", and " + given + " that " + poster(q) + " sent for whoever brought it") + ".");
            Main.log("the hermit: " + q.what + " delivered, " + gold(q) + " gold and " + (given.isEmpty() ? "nothing" : given) + "; the player's gold is now " + p.gold);
            r.notices[k] = post(g.level, r, seedOf(g), p, k);
            return finish(g, r, said, "The Hermit");
        }
        said.add(held != null && DELIVER.equals(held.type) ? "\"You were to bring me something. Where is it?\"" : "\"Few come this far out. Fewer come back from the caves.\"");
        return finish(g, r, said, "The Hermit");
    }

    private static List<String> finish(Game g, Record r, List<String> said) {
        return finish(g, r, said, "The Notice Board");
    }

    /** Set while the board's window uses a notice: what is said shows in the window, not in a message of its own. */
    static boolean quiet;

    private static List<String> finish(Game g, Record r, List<String> said, String title) {
        if (r != null && r.open) refresh(r, g.player, seedOf(g));
        write(g.level, r);
        if (r != null) OverworldLog.boardSays(g.player, r.paid, r.rescued);
        show(g.level, r);
        lastSaid = String.join(" ", said);
        Main.log(title.toLowerCase(Locale.ROOT) + ": " + lastSaid);
        if (Main.PLAY && !quiet && !said.isEmpty()) {
            try {
                Array<String> lines = new Array<String>();
                lines.add(title);
                for (String s : said) lines.add(s);
                MessageOverlay message = new MessageOverlay(lines, null, null);
                message.pausesGame = false;
                OverlayManager.instance.push(message);
            } catch (Throwable problem) {
                Game.ShowMessage(String.join("\n", said), 8f, 1f);
            }
        }
        return said;
    }

    static long seedOf(Game g) {
        return Layout.now != null ? Layout.now.seed : 0L;
    }

    // ---- the dev requests

    /** /board: the notices, the one in hand, the counts, the places the board knows. Outdoors. */
    static String info(Game g) {
        Record r = record(g.level);
        if (r != null) named = g.level;
        if (r == null) return "{\"error\":\"no board here\"}";
        if (r.open && refresh(r, g.player, seedOf(g))) write(g.level, r);
        StringBuilder out = new StringBuilder("{\"open\":").append(r.open).append(",\"notices\":[");
        for (int k = 0; k < SLOTS; k++) {
            OverworldQuests.Quest q = r.notices[k];
            out.append(k > 0 ? "," : "");
            if (q == null) {
                out.append("null");
                continue;
            }
            int living = OverworldCreatures.where(q.key) != null ? OverworldCreatures.living(g.level, q.key) : -1;
            out.append("{\"type\":").append(DevServer.quote(q.type)).append(",\"key\":").append(DevServer.quote(q.key)).append(",\"ring\":").append(q.ring).append(",\"state\":").append(q.state)
                    .append(",\"need\":").append(q.need).append(",\"reward\":").append(q.reward).append(",\"what\":").append(DevServer.quote(q.what))
                    .append(",\"from\":").append(DevServer.quote(poster(q))).append(",\"item\":").append(DevServer.quote(q.item)).append(",\"pays\":").append(DevServer.quote(pays(q))).append(",\"gold\":").append(gold(q))
                    .append(",\"brief\":").append(DevServer.quote(brief(q))).append(",\"asked\":").append(DevServer.quote(ask(g, r, q))).append(",\"living\":").append(living).append('}');
        }
        out.append("],\"held\":").append(OverworldQuestWatch.heldJson(OverworldQuestWatch.held(g.player, OverworldQuestWatch.JOB)));
        out.append(",\"posted\":").append(r.posted).append(",\"paid\":").append(r.paid).append(",\"rescued\":").append(r.rescued).append(",\"taken\":").append(taken).append(",\"handedIn\":").append(handedIn).append(",\"delivered\":").append(delivered);
        out.append(",\"gold\":").append(g.player.gold).append(",\"lastSaid\":").append(DevServer.quote(lastSaid));
        out.append(",\"grounds\":[");
        for (int i = 0; i < r.grounds.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(r.grounds.get(i)[0]));
        OverworldTrail.Record trail = OverworldTrail.record(g.level);
        out.append("],\"trail\":[");
        for (int k = 0; trail != null && k < trail.squares.size(); k += 4) out.append(k > 0 ? "," : "").append('[').append(trail.squares.get(k)[0]).append(',').append(trail.squares.get(k)[1]).append(']');
        out.append("],\"hermit\":").append(r.hermit == null ? "null" : String.format(Locale.ROOT, "{\"at\":[%s,%s],\"place\":%s}", r.hermit[0], r.hermit[1], DevServer.quote(r.hermit[2])));
        int townsfolk = 0, papers = 0, lying = 0;
        List<String> names = new ArrayList<String>();
        for (OverworldQuests.Quest q : r.notices) if (q != null && GATHER.equals(q.type)) names.add(q.what);
        for (int ei = 0; ei < g.level.entities.size; ei++) {
            Entity e = g.level.entities.get(ei);
            if (e.id != null && e.id.startsWith(RESCUED)) townsfolk++;
            if (e.id != null && e.id.startsWith(PAPER) && !e.hidden) papers++;
            if (e instanceof Item && names.contains(((Item) e).name)) lying++;
        }
        out.append(",\"townsfolk\":").append(townsfolk).append(",\"papersShown\":").append(papers).append(",\"gatherLying\":").append(lying);
        Trigger b = board(g.level);
        out.append(",\"board\":").append(b == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f]", b.x, b.y));
        return out.append('}').toString();
    }

    /** For a test (/finishable?post=): a gather from a lair or a ground, or a parcel to the hermit, put up as the first notice. */
    static OverworldQuests.Quest postNow(Game g, String kind) {
        Record r = record(g.level);
        if (r != null) for (int k = 1; k < SLOTS; k++) if (r.notices[k] != null && r.notices[k].state == 0 && (DELIVER.equals(r.notices[k].type) || GATHER.equals(r.notices[k].type))) r.notices[k] = null;
        for (int salt = 0; r != null && salt < 4000; salt++) {
            r.notices[0] = null;
            int posted = r.posted;
            OverworldQuests.Quest q = post(null, r, seedOf(g), g.player, 7000 + salt);   // (with no level, no lair is filled for one looked at and left)
            r.posted = posted;
            if (q == null || !("deliver".equals(kind) ? DELIVER.equals(q.type) : GATHER.equals(q.type) && "ground".equals(kind) == (r.groundOf(q.key) != null))) continue;
            r.posted++;
            r.notices[0] = q;
            write(g.level, r);
            show(g.level, r);
            return q;
        }
        return null;
    }

    /** /boardtake?n=K: uses notice K as the player's use of it does. */
    static String takeNow(Game g, int k) {
        if (record(g.level) == null) return "{\"error\":\"no board here\"}";
        int before = g.player.gold;
        OverworldRewards.given.clear();
        List<String> said = use(g, k);
        return "{\"said\":" + DevServer.quote(String.join(" ", said)) + ",\"paid\":" + (g.player.gold - before) + ",\"gold\":" + g.player.gold + ",\"given\":" + DevServer.list(OverworldRewards.given) + ",\"held\":"
                + OverworldQuestWatch.heldJson(OverworldQuestWatch.held(g.player, OverworldQuestWatch.JOB)) + "}";
    }

    /** /hermit: speaks to the hermit as the player's use of them does. */
    static String hermitNow(Game g) {
        if (record(g.level) == null) return "{\"error\":\"no board here\"}";
        int before = g.player.gold;
        OverworldRewards.given.clear();
        List<String> said = hermit(g);
        return "{\"said\":" + DevServer.quote(String.join(" ", said)) + ",\"paid\":" + (g.player.gold - before) + ",\"gold\":" + g.player.gold + ",\"given\":" + DevServer.list(OverworldRewards.given) + "}";
    }

    /** /questgather: picks up every thing lying here that the notice in hand asks for (as walking over it does). */
    static String gatherNow(Game g) {
        OverworldQuestWatch.Task t = OverworldQuestWatch.held(g.player, OverworldQuestWatch.JOB);
        if (t == null || !GATHER.equals(t.type)) return "{\"error\":\"no gather in hand\"}";
        int took = 0;
        for (Array<Entity> list : Dungeon.lists(g.level)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (!(e instanceof Item) || !t.what.equals(((Item) e).name) || !e.isActive) continue;
                if (!g.player.addToInventory((Item) e)) break;
                e.isActive = false;
                list.removeIndex(i);
                took++;
            }
        }
        return "{\"took\":" + took + ",\"carried\":" + count(g.player, t.what) + "}";
    }

    /**
     * /questfind[?look=1]: stands the player where the lost one of the notice in hand is (the watch finds them within 15
     * frames); with look, out of reach on the first open square of four round them, facing them, to picture them.
     */
    static String findNow(Main main, Game g, boolean look) {
        OverworldQuestWatch.Task t = OverworldQuestWatch.held(g.player, OverworldQuestWatch.JOB);
        if (t == null || !RESCUE.equals(t.type)) return "{\"error\":\"no rescue in hand\"}";
        Entity lost = lost(g.level, t.what);
        if (lost == null) return "{\"error\":\"" + t.what + " is not here\"}";
        if (look) {
            float[][] round = {{0f, 2.2f, 270f}, {0f, -2.2f, 90f}, {2.2f, 0f, 180f}, {-2.2f, 0f, 0f}};
            for (float[] d : round) {
                Tile tile = g.level.getTileOrNull((int) Math.floor(lost.x + d[0]), (int) Math.floor(lost.y + d[1]));
                if (tile == null || tile.blockMotion || tile.renderSolid || tile.IsSolid() || Math.abs(tile.getFloorHeight(lost.x + d[0], lost.y + d[1]) + 0.5f - lost.z) > 0.6f) continue;
                Layout l = main.tower == g.level ? Layout.now : null;
                if (l != null) {
                    int f = l.floorAt(lost.x, lost.y);
                    main.place(g.player, f, lost.x + d[0] - l.originX[f], lost.y + d[1] - l.originY[f], Float.NaN, d[2], -8f, false);
                } else {
                    // One of the game's own levels: placed by hand, facing the lost one.
                    g.player.x = lost.x + d[0];
                    g.player.y = lost.y + d[1];
                    g.player.z = lost.z;
                    g.player.xa = g.player.ya = g.player.za = 0f;
                    g.player.rot = Main.rotFor(d[2]);
                    g.player.yrot = (float) Math.toRadians(-8f);
                }
                return String.format(Locale.ROOT, "{\"looking\":[%.1f,%.1f,%.2f]}", lost.x, lost.y, lost.z - 0.5f);
            }
            return "{\"error\":\"no open square by " + t.what + "\"}";
        }
        g.player.x = lost.x + 0.6f;
        g.player.y = lost.y;
        g.player.z = lost.z;
        g.player.xa = g.player.ya = g.player.za = 0f;
        return String.format(Locale.ROOT, "{\"at\":[%.1f,%.1f,%.2f]}", lost.x, lost.y, lost.z - 0.5f);
    }
}
