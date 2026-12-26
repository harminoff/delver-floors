package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.overlays.MessageOverlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The ground splits: the sealed entrances (OverworldLand.pickSealed: four cave mouths far out, filled with fallen rock)
 * open one by one as the player does quests, the first after FIRST quests done (the elder's and the board's together),
 * then one every EVERY. Each is a ring further out and deeper than the last, so there is always somewhere harder to go.
 *
 * When one opens: its rocks are taken away and the game's warp put in its tunnel; the board can send the player there;
 * the elder's chain grows by a task there and, while keepsakes are left, one to fetch from it; the elder tells of it when
 * next spoken to; and a message says so at once. And one of the places whose quests are all done caves in: its warp is
 * given a new travel path (a new seed, a floor deeper), so going in again finds a place never seen, which the board's
 * notices then send the player to.
 *
 * Its record is a hidden trigger of its own (OPENINGS), saved with the outdoor level:
 *
 *   openings 1|opened|reformed
 *   site key|name|x|y|ring|ground|kind          one line for each sealed entrance, nearest first
 *   news text                                   what the elder will say of the last opening, until he says it
 *
 * Until the story's event (OverworldStory) the four cave mouths near the town are shut as well, in the same way (shut,
 * with the land), until the day the ground splits, when they open together (openNear, from the story's event); and the
 * quests that open the far ones are counted from that day, not from the first job done in the quiet before it. So
 * the record has more:
 *
 *   openings 1|opened|reformed|from|near        from: the quests done when the near mouths opened; near: 1 once they have
 *   near key|name|x|y|ring|ground|kind          one line for each mouth near the town, nearest first
 */
final class OverworldOpenings {
    static final String OPENINGS = "dfo-openings";
    /** Quests done before the first opening, and between the others. */
    static final int FIRST = 10, EVERY = 5;

    private OverworldOpenings() {
    }

    static final class Record {
        int opened, reformed;
        final List<String[]> sites = new ArrayList<String[]>();
        String news = "";
        /** The mouths near the town, whether they have opened, and the quests done by then. */
        final List<String[]> near = new ArrayList<String[]>();
        boolean nearOpen;
        int from;

        String write() {
            StringBuilder out = new StringBuilder("openings 1|").append(opened).append('|').append(reformed);
            out.append('|').append(from).append('|').append(nearOpen ? 1 : 0);
            for (String[] s : sites) out.append("\nsite ").append(String.join("|", s));
            for (String[] s : near) out.append("\nnear ").append(String.join("|", s));
            if (!news.isEmpty()) out.append("\nnews ").append(news.replace('\n', ' '));
            return out.toString();
        }

        static Record read(String text) {
            if (text == null || !text.startsWith("openings 1|")) return null;
            Record r = new Record();
            for (String line : text.split("\n")) {
                if (line.startsWith("openings ")) {
                    String[] p = line.substring(9).split("\\|", -1);
                    r.opened = Main.number(p[1], 0);
                    r.reformed = Main.number(p[2], 0);
                    r.from = Main.number(p[3], 0);
                    r.nearOpen = "1".equals(p[4]);
                } else if (line.startsWith("site ") || line.startsWith("near ")) {
                    String[] p = line.substring(5).split("\\|", -1);
                    if (p.length == 7) (line.startsWith("site ") ? r.sites : r.near).add(p);
                } else if (line.startsWith("news ")) r.news = line.substring(5);
            }
            return r;
        }

        /** The quests done for the next opening (since the day the ground split), or -1 when all are open. */
        int due() {
            return opened >= sites.size() ? -1 : FIRST + EVERY * opened;
        }

        /** Whether the mouths near the town are shut still: before the ground splits. */
        boolean quiet() {
            return !nearOpen;
        }
    }

    /** With the land: the sealed entrances' record. */
    static void build(OverworldLand l) {
        Record r = new Record();
        for (Overworld.Entrance e : l.o.entrances) {
            if (!e.sealed) continue;
            r.sites.add(new String[] {e.key, e.name, String.valueOf(e.x), String.valueOf(e.y), String.valueOf(e.ring), String.valueOf(e.ground), e.kind});
        }
        r.sites.sort((a, b) -> Integer.compare(Main.number(a[4], 0), Main.number(b[4], 0)));
        Trigger t = new Trigger();
        t.id = OPENINGS;
        t.triggersId = null;
        t.hidden = true;
        t.isSolid = false;
        t.collision.set(0.01f, 0.01f, 0.01f);
        t.x = l.townX + 0.5f;
        t.y = l.townY + 0.5f;
        t.z = l.townGround - 50f;
        t.triggerValue = r.write();
        l.level.entities.add(t);
    }

    /**
     * With the land (OverworldStory.build, last of all): the four mouths near the town shut as the far
     * ones are. Each one's warp and torches are taken out again and its mouth filled with fallen rock, and it is written
     * in the record, to be opened on the day the ground splits.
     */
    static void shut(OverworldLand l) {
        Record r = record(l.level);
        if (r == null) return;
        for (Overworld.Entrance e : l.o.entrances) {
            if (e.sealed) continue;
            for (int i = l.level.entities.size - 1; i >= 0; i--) {
                Entity x = l.level.entities.get(i);
                boolean warp = x instanceof TriggeredWarp && e.key.equals(((TriggeredWarp) x).travelPath);
                boolean torch = (OverworldDoors.TORCH + e.key).equals(x.id);
                if (warp || torch) l.level.entities.removeIndex(i);
            }
            l.seal(e);
            r.near.add(new String[] {e.key, e.name, String.valueOf(e.x), String.valueOf(e.y), String.valueOf(e.ring), String.valueOf(e.ground), e.kind});
        }
        r.near.sort((a, b) -> Integer.compare(Main.number(a[4], 0), Main.number(b[4], 0)));
        write(l.level, r);
        Main.log("the mouths near the town: " + r.near.size() + " shut until the ground splits");
    }

    static Trigger trigger(Level level) {
        if (level == null) return null;
        for (int ei = 0; ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (e instanceof Trigger && OPENINGS.equals(e.id)) return (Trigger) e;
        }
        return null;
    }

    static Record record(Level level) {
        Trigger t = trigger(level);
        return t == null ? null : Record.read(t.triggerValue);
    }

    private static void write(Level level, Record r) {
        Trigger t = trigger(level);
        if (t != null) t.triggerValue = r.write();
    }

    /** Where a body stands before the mouth that leads to a place, open or shut still: x, y and the ground's height; or null. */
    static float[] mouth(Level level, String key) {
        for (TriggeredWarp w : Overworld.warps(level)) if (key.equals(w.travelPath)) return new float[] {w.x, w.y + 2.4f, w.z - 0.5f};
        Record r = record(level);
        if (r != null) for (List<String[]> all : java.util.Arrays.asList(r.near, r.sites)) for (String[] s : all) {
            if (key.equals(s[0])) return new float[] {Main.number(s[2], 0) + 0.5f, Main.number(s[3], 0) + 4.5f, Float.parseFloat(s[5])};
        }
        return null;
    }

    /** The quests the player has done: the elder's and the board's. */
    static int done(Player p) {
        java.util.Map<String, Integer> c = OverworldLog.counts(p);
        return c.getOrDefault("elder", 0) + c.getOrDefault("board", 0);
    }

    private static int frames;
    /**
     * Openings held off (a test's, /openings?hold=1, or from the start with DELVERFLOORS_HOLDOPENINGS=1, since a test
     * starts its game again), so the places it goes to stay as they were.
     */
    static boolean held = Main.TEST && "1".equals(System.getenv("DELVERFLOORS_HOLDOPENINGS"));

    /** Now and then outdoors: the next sealed entrance opened when enough quests are done. */
    static void everyFrame(Game g) {
        if (held || ++frames % 30 != 0 || g.player == null) return;
        Record r = record(g.level);
        if (r == null || r.quiet()) return;   // nothing opens in the quiet before the ground first splits
        int due = r.due();
        if (due >= 0 && done(g.player) - r.from >= due) open(g, r);
    }

    /**
     * A mouth unsealed: its fallen rock taken away (and only rock, of a mouth near the town: bones lie in some of those),
     * the game's warp put in its tunnel and its torches lit. How many things were taken away. The caller sees to the
     * game's indexes of solid things and of lights, and the pieces of the map (after, once for however many mouths).
     */
    private static int unseal(Level level, Overworld.Entrance e, boolean rockOnly) {
        int taken = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity x = list.get(i);
                boolean rock = OverworldDoors.rock(e, x)
                        && (!rockOnly || String.valueOf(((com.interrupt.dungeoneer.entities.Model) x).meshFile).contains("debris"));
                if (x.id != null && x.id.equals(OverworldLand.SEAL + e.key) || rock) {
                    x.isActive = false;
                    list.removeIndex(i);
                    taken++;
                }
            }
        }
        level.SpawnEntity(OverworldLand.warp(e));
        for (Entity t : OverworldDoors.torches(e)) level.SpawnEntity(t);
        return taken;
    }

    /**
     * The day the ground splits (OverworldStory's event): the mouths near the town open together, and the quests that
     * open the far ones are counted from now. Their names, nearest first; none where there is nothing to open.
     */
    static List<String> openNear(Game g) {
        List<String> names = new ArrayList<String>();
        Record r = record(g.level);
        if (r == null || !r.quiet()) return names;
        Level level = g.level;
        int taken = 0;
        for (String[] s : r.near) {
            taken += unseal(level, entrance(s), true);
            names.add(s[1]);
        }
        level.updateStaticSpatialHash();
        level.updateLights(Level.Source.LEVEL_LOAD);   // the torches just lit: the game lists its lights as a level is set going
        level.isDirty = true;
        level.rendererDirty = true;
        level.needsSaving = true;
        r.nearOpen = true;
        // The tablet's job, which begins the day as it is taken, is paid for after it, and is one of the quiet's all the same.
        OverworldQuestWatch.Task held = OverworldQuestWatch.held(g.player);
        r.from = done(g.player) + (held != null && OverworldQuests.VISIT.equals(held.type) ? 1 : 0);
        write(level, r);
        Main.log("the ground splits: the " + names.size() + " mouths near the town opened together, " + taken + " rocks taken away; the far ones count from " + r.from + " quests done");
        return names;
    }

    /** Opens the next sealed entrance; what is said of it. */
    static String open(Game g, Record r) {
        if (r.opened >= r.sites.size()) return "";
        String[] s = r.sites.get(r.opened);
        Level level = g.level;
        Overworld.Entrance e = entrance(s);
        // The fallen rock taken away, the warp and the torches put in.
        int taken = unseal(level, e, false);
        // The game's index of solid things that stand still still has the rocks: made again without them.
        level.updateStaticSpatialHash();
        level.updateLights(Level.Source.LEVEL_LOAD);   // the torches just lit: the game lists its lights as a level is set going
        // The pieces of the map were built with the rocks' pictures in them: built again.
        level.isDirty = true;
        level.rendererDirty = true;
        level.needsSaving = true;
        r.opened++;
        // The board can send the player there.
        OverworldBoard.Record b = OverworldBoard.record(level);
        if (b != null) {
            b.entrances.add(new String[] {e.key, String.valueOf(e.ring)});
            OverworldBoard.write(level, b);
        }
        // The elder's chain grows.
        Trigger elder = OverworldQuests.elder(level);
        if (elder != null) OverworldQuests.extend(elder, e);
        String way = OverworldQuests.way(e.x - g.player.x, e.y - g.player.y);
        String said = "The ground shakes. Far off to the " + way + ", rock falls away from a cave mouth: " + e.name + " is open.";
        // And a place whose quests are all done caves in, to open somewhere new.
        String fell = reform(g, r, b);
        r.news = "The ground has split again, to the " + OverworldQuests.way(e.x - (elder == null ? g.player.x : elder.x), e.y - (elder == null ? g.player.y : elder.y))
                + " of the town: a new way down, " + e.name + ". Whatever came up the old ways came up from there." + (fell.isEmpty() ? "" : " And " + fell + " has fallen in; the way down there leads somewhere new now.");
        write(level, r);
        Main.log("the ground splits: " + e.name + " (" + e.key + ") opened, " + taken + " rocks taken away; " + (fell.isEmpty() ? "nothing fell in" : fell + " fell in") + "; " + done(g.player) + " quests done");
        if (Main.PLAY) {
            try {
                Array<String> lines = new Array<String>();
                lines.add("The Ground Splits");
                lines.add(said);
                if (!fell.isEmpty()) lines.add(fell + " has fallen in. The way down there leads somewhere new.");
                MessageOverlay message = new MessageOverlay(lines, null, null);
                message.pausesGame = false;
                OverlayManager.instance.push(message);
            } catch (Throwable problem) {
                Game.ShowMessage(said, 6f, 1f);
            }
        }
        return said + (fell.isEmpty() ? "" : " " + fell + " has fallen in.");
    }

    static Overworld.Entrance entrance(String[] s) {
        Overworld.Entrance e = new Overworld.Entrance();
        e.key = s[0];
        e.name = s[1];
        e.x = Main.number(s[2], 0);
        e.y = Main.number(s[3], 0);
        e.ring = Main.number(s[4], 4);
        e.ground = Float.parseFloat(s[5]);
        e.kind = s[6];
        return e;
    }

    /**
     * A place whose quests are all done (the elder's there paid, no notice up or in hand for it), nearest the town first,
     * is given a new travel path: a new seed and, for a level of floors, a floor more. Its name, for what is said; "" if none.
     */
    private static String reform(Game g, Record r, OverworldBoard.Record b) {
        Level level = g.level;
        Trigger elder = OverworldQuests.elder(level);
        List<OverworldQuests.Quest> chain = elder == null ? new ArrayList<OverworldQuests.Quest>() : OverworldQuests.read(elder);
        OverworldQuestWatch.Task held = OverworldQuestWatch.held(g.player), job = OverworldQuestWatch.held(g.player, OverworldQuestWatch.JOB);
        TriggeredWarp pick = null;
        int pickRing = Integer.MAX_VALUE;
        for (TriggeredWarp w : Overworld.warps(level)) {
            String key = w.travelPath;
            if (key == null || OverworldCastle.key(key)) continue;   // the castle never falls in
            boolean asked = false, busy = false;
            for (OverworldQuests.Quest q : chain) if (key.equals(q.key)) {
                asked = true;
                busy |= q.state < 2;
            }
            if (b != null) for (OverworldQuests.Quest q : b.notices) busy |= q != null && key.equals(q.key);
            busy |= held != null && key.equals(held.key) || job != null && key.equals(job.key);
            busy |= key.equals(g.player.getCurrentTravelKey());
            busy |= OverworldDeath.holds(g.player, key);   // what the player lost lies there
            if (!asked || busy) continue;
            int ring = b == null ? 0 : b.ringOf(key);
            if (ring < pickRing) {
                pickRing = ring;
                pick = w;
            }
        }
        if (pick == null) return "";
        String old = pick.travelPath;
        String[] p = old.split("-");
        long seed = Dungeon.mix(Layout.now == null ? 0L : Layout.now.seed, 700 + r.reformed, old.hashCode()) % 1000000L;
        String key;
        if ("game".equals(p[1])) key = Overworld.KEY + "game-" + Math.abs(seed) + "-99";
        else key = Overworld.KEY + p[1] + "-" + (Main.number(p[2], 3) + 1) + "-" + Math.abs(seed) + "-99";
        pick.travelPath = key;
        pick.id = key;
        r.reformed++;
        if (b != null) {
            for (String[] en : b.entrances) if (en[0].equals(old)) en[0] = key;
            OverworldBoard.write(level, b);
        }
        Main.log("the ground splits: " + pick.levelName + " fell in, its way down now " + key + " (was " + old + ")");
        return pick.levelName;
    }

    /** What the elder says of the last opening, once (null if nothing). */
    static String news(Level level) {
        Record r = record(level);
        if (r == null || r.news.isEmpty()) return null;
        String said = r.news;
        r.news = "";
        write(level, r);
        return said;
    }

    // ---- dev

    /**
     * /openings[?open=1][&hold=0|1]: the sealed entrances, how many are open, the quests done and due; with open=1, the next
     * opened now. The mouths near the town as well (near), whether they are open, and the quests
     * done when they opened (from), which the far ones' count begins at.
     */
    static String info(Game g, boolean openNow, int hold) {
        if (hold >= 0) held = hold > 0;
        Record r = record(g.level);
        if (r == null) return "{\"error\":\"no sealed entrances here\"}";
        String said = openNow ? open(g, r) : "";
        r = record(g.level);
        StringBuilder out = new StringBuilder("{\"held\":").append(held).append(",\"opened\":").append(r.opened).append(",\"reformed\":").append(r.reformed).append(",\"done\":").append(done(g.player))
                .append(",\"due\":").append(r.due()).append(",\"said\":").append(DevServer.quote(said)).append(",\"news\":").append(DevServer.quote(r.news)).append(",\"sites\":[");
        for (int i = 0; i < r.sites.size(); i++) {
            String[] s = r.sites.get(i);
            int rocks = 0;
            Overworld.Entrance e = entrance(s);
            for (Array<Entity> list : Dungeon.lists(g.level)) for (Entity x : list) if (OverworldDoors.rock(e, x)) rocks++;
            boolean warp = false;
            for (TriggeredWarp w : Overworld.warps(g.level)) warp |= s[0].equals(w.travelPath);
            out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"key\":%s,\"name\":%s,\"at\":[%s,%s],\"ring\":%s,\"kind\":%s,\"open\":%b,\"rocks\":%d,\"warp\":%b}",
                    DevServer.quote(s[0]), DevServer.quote(s[1]), s[2], s[3], s[4], DevServer.quote(s[6]), i < r.opened, rocks, warp));
        }
        out.append("],\"from\":").append(r.from).append(",\"nearOpen\":").append(r.nearOpen).append(",\"near\":[");
        for (int i = 0; i < r.near.size(); i++) {
            String[] s = r.near.get(i);
            int rocks = 0;
            boolean blocked = false, warp = false;
            Overworld.Entrance e = entrance(s);
            for (Array<Entity> list : Dungeon.lists(g.level)) for (Entity x : list) {
                if (OverworldDoors.rock(e, x) && String.valueOf(((com.interrupt.dungeoneer.entities.Model) x).meshFile).contains("debris")) rocks++;
                blocked |= (OverworldLand.SEAL + e.key).equals(x.id);
            }
            for (TriggeredWarp w : Overworld.warps(g.level)) warp |= Math.abs(w.x - (e.x + 0.5f)) < 0.1f && Math.abs(w.y - (e.y - 0.5f)) < 0.1f;
            out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"key\":%s,\"name\":%s,\"at\":[%s,%s],\"ring\":%s,\"kind\":%s,\"rocks\":%d,\"blocked\":%b,\"warp\":%b}",
                    DevServer.quote(s[0]), DevServer.quote(s[1]), s[2], s[3], s[4], DevServer.quote(s[6]), rocks, blocked, warp));
        }
        out.append("],\"warps\":[");
        int n = 0;
        for (TriggeredWarp w : Overworld.warps(g.level)) out.append(n++ > 0 ? "," : "").append(DevServer.quote(w.levelName + " " + w.travelPath));
        return out.append("]}").toString();
    }
}
