package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.ItemStack;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every task of an Adventure can be finished: what it still asks for is there, where a body can walk to
 * (OverworldReach), and is put right where it is not. A player once found four of the five apples the elder asks for first:
 * the other three of the seven laid had come down inside a farm's shut fence and on the town's own ground behind it, and as
 * they counted as lying there he never had any more laid.
 *
 *   gather   as long as too few can be had (in the pack, in the strongbox, lying where they can be walked to, trees or beasts
 *            left to yield them), more are laid, or beasts come back: looked at every 20 seconds outdoors, and at once when
 *            the elder or the board is asked again. Asked again for things that lie about, he has fresh ones laid, so
 *            nobody has to find the last ones of the first lot.
 *   clear    a lair's beasts that stand where nobody can walk to, or have gone far off, go back to it; and one that is gone
 *            without having been seen to die counts as killed (the living are what is asked about).
 *   fetch    a keepsake that is nowhere (not carried, stored, lying here nor where the player fell) lies at the far end of its
 *            place again on coming in.
 *   deliver  a parcel lost is given again, by the elder (OverworldQuestWatch.seeTo) as by the board.
 *
 * A kill, a slay, a deep and a rescue are seen to on arriving in their place (OverworldQuestWatch.prepare). The nearest thing
 * still to gather, or beast still to kill, is told of on screen when it is not far (hint).
 */
final class OverworldFinish {
    /** How many are laid over what is asked for, and how far off on screen the nearest thing and the nearest beast are told of. */
    static final int SPARE = 3;
    private static final float NEAR_THING = 24f, NEAR_BEAST = 40f;

    private OverworldFinish() {
    }

    // ---- gathering

    /** What there is of the thing a gather asks for. */
    static final class Had {
        int carried, stored, lying, out, yield;

        int all() {
            return carried + stored + lying + yield;
        }
    }

    private static int number(Item it) {
        return it instanceof ItemStack ? ((ItemStack) it).count : 1;
    }

    private static boolean wanted(Entity e, String name) {
        return e instanceof Item && e.isActive && name.equals(((Item) e).name);
    }

    static Had had(Game g, OverworldQuestWatch.Task t, OverworldReach walk) {
        Had h = new Had();
        h.carried = OverworldBoard.count(g.player, t.what);
        h.stored = OverworldStore.count(g.player, t.what);
        for (Array<Entity> list : Dungeon.lists(g.level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (!wanted(e, t.what)) continue;
            if (walk == null || walk.near(e)) h.lying += number((Item) e);
            else h.out += number((Item) e);
        }
        if (OverworldWood.LOG.equals(t.what)) h.yield = OverworldWood.standing(g.level).size();
        else if (OverworldCreatures.where(t.key) != null) h.yield = OverworldCreatures.living(g.level, t.key);
        return h;
    }

    /**
     * Sees that enough of what a gather asks for can be had. `asked`: the elder or the board is being asked, for the first
     * time (`first`: some are laid over the number, as they always are) or again. How many were laid, or beasts came back.
     */
    static int supply(Game g, OverworldQuestWatch.Task t, boolean asked, boolean first) {
        if (DungeonTests.holding() && OverworldCreatures.where(t.key) != null) return 0;   // a test has the beasts out of the level
        OverworldReach walk = OverworldReach.town(g.level, asked ? 0f : 15f);
        if (walk == null) return 0;
        Had h = had(g, t, walk);
        if (h.carried + h.stored >= t.need) return 0;
        boolean lair = OverworldCreatures.where(t.key) != null, logs = OverworldWood.LOG.equals(t.what);
        boolean again = asked && !first && !lair && !logs;   // those not found are taken up, and fresh ones laid
        int moved = 0;
        for (Array<Entity> list : Dungeon.lists(g.level)) for (int i = list.size - 1; i >= 0; i--) {
            Entity e = list.get(i);
            if (!wanted(e, t.what) || Math.hypot(e.x - g.player.x, e.y - g.player.y) < 6) continue;
            boolean got = walk.near(e);
            if (got && !again) continue;
            float[] to = again ? null : walk.nearest(e.x, e.y, 12f);
            if (to != null) {
                // Where nobody can walk to: brought to the nearest place where somebody can.
                e.x = to[0];
                e.y = to[1];
                e.z = g.level.getTile((int) Math.floor(e.x), (int) Math.floor(e.y)).getFloorHeight(e.x, e.y) + 0.5f;
                e.xa = e.ya = e.za = 0f;
                moved++;
                continue;
            }
            e.isActive = false;
            list.removeIndex(i);
        }
        h = had(g, t, walk);
        if (moved > 0) Main.log("the gather of " + t.what + ": " + moved + " lying out of reach brought to where they can be walked to");
        if (h.all() >= (asked ? t.need + SPARE : t.need) || lair && h.all() >= t.need) return 0;
        int n = t.need + SPARE - h.all(), put = 0;
        if (lair) {
            Object[] w = OverworldCreatures.where(t.key);
            OverworldBoard.Record r = OverworldBoard.record(g.level);
            String[] a = r == null ? null : r.lair(t.key);
            // Not under the player's eyes, unless they stand at the board and ask.
            if (a != null && (asked || Math.hypot((Integer) w[0] - g.player.x, (Integer) w[1] - g.player.y) > 20)) put = OverworldBoard.refill(g.level, t.key, Main.number(a[1], 0), Main.number(a[2], 0), t.need - h.all() + 1);
        } else put = OverworldBoard.scatter(g.level, t.key, t.what, n, Dungeon.mix(OverworldBoard.seedOf(g), 93, laid++ * 131 + (first ? 0 : h.all())));
        Main.log(String.format(Locale.ROOT, "the gather of %d %s: %d carried, %d stored, %d lying, %d to come of trees or beasts; %d more %s%s", t.need, t.what, h.carried, h.stored, h.lying, h.yield, put, lair ? "beasts back" : "laid", asked ? first ? ", asked for" : ", asked again" : ""));
        return put;
    }

    /** How many times things have been laid in this run, so each time they lie somewhere else. */
    private static int laid;

    // ---- every so often

    private static long at;
    private static Level seen;
    private static int frames, gone;
    private static final Map<Monster, Integer> stray = new IdentityHashMap<Monster, Integer>();
    /** For /finishable: beasts brought back to their lair, and lairs' beasts gone that were counted, in this run. */
    static int broughtBack, countedGone;

    /** Every frame, in any level (Main.everyFrame). */
    static void everyFrame(Main main, Game g) {
        if (g == null || g.player == null || g.level == null || g.player.hp <= 0) return;
        if (seen != g.level) {
            seen = g.level;
            frames = 0;
            gone = 0;
            stray.clear();
        }
        // (Nothing in the first frames: the level is set going, and what is asked for put in: OverworldQuestWatch, OverworldDeath.)
        if (++frames < 60) return;
        long now = System.nanoTime();
        if (now - at < 1000000000L) return;
        at = now;
        second++;
        if (Overworld.named(g.level) && Layout.now != null && main.tower == g.level) {
            for (String slot : new String[] {OverworldQuestWatch.HELD, OverworldQuestWatch.JOB}) {
                OverworldQuestWatch.Task t = OverworldQuestWatch.held(g.player, slot);
                if (t == null || t.done()) continue;
                boolean gather = OverworldBoard.GATHER.equals(t.type), clear = OverworldQuests.CLEAR.equals(t.type);
                if (clear) counted(g, t);
                if (second % 20 != 0 || !gather && !clear) continue;
                if (OverworldCreatures.where(t.key) != null) home(g, t.key, false);
                if (gather) supply(g, t, false, false);
            }
        } else if (Overworld.inside(g) && second % 5 == 0) keepsake(g);
    }

    private static int second;

    // ---- a lair's beasts

    /**
     * A clear asks for all of a lair's beasts, and is watched by their deaths; one gone in another way (fallen out of the
     * level, dead before it was looked at) would never be counted. So with fewer alive than are still to be killed, for two
     * looks running, those gone are counted.
     */
    private static void counted(Game g, OverworldQuestWatch.Task t) {
        if (DungeonTests.holding() || OverworldCreatures.waits(g.level, t.key)) return;
        int living = OverworldCreatures.living(g.level, t.key);
        if (living >= t.need - t.count) {
            gone = 0;
            return;
        }
        if (++gone < 3) return;
        gone = 0;
        countedGone++;
        Main.log("the clear of " + t.key + ": " + living + " alive with " + t.count + " of " + t.need + " counted, so those gone are counted too");
        OverworldQuestWatch.gone(g, t, t.need - living);
    }

    /**
     * Beasts of a lair where nobody can walk to, or more than 30 squares from it, stood in it again: only those the player is
     * not near, and seen so twice running (at once, when `asked` about). How many.
     */
    static int home(Game g, String id, boolean asked) {
        Object[] w = OverworldCreatures.where(id);
        OverworldReach walk = w == null || DungeonTests.holding() ? null : OverworldReach.town(g.level, 15f);
        if (walk == null) return 0;
        int lx = (Integer) w[0], ly = (Integer) w[1], sent = 0;
        List<Monster> out = new ArrayList<Monster>();
        for (int i = 0; i < g.level.entities.size; i++) {
            Entity e = g.level.entities.get(i);
            if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0 || !id.equals(e.id)) continue;
            boolean away = Math.hypot(e.x - g.player.x, e.y - g.player.y) > 8;
            if (!away || got(walk, (Monster) e) && Math.hypot(e.x - lx, e.y - ly) < 30) {
                stray.remove(e);
                continue;
            }
            Integer before = stray.put((Monster) e, 1);
            if (asked || before != null) out.add((Monster) e);
        }
        for (Monster m : out) {
            int[] to = null;
            for (int r = 0; r <= 5 && to == null; r++) for (int dy = -r; dy <= r && to == null; dy++) for (int dx = -r; dx <= r && to == null; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dy)) != r) continue;
                float x = lx + dx + 0.5f, y = ly + dy + 0.5f;
                if (walk.walk(x, y) < 0 || !walk.bare(x, y)) continue;
                boolean free = true;
                for (int i = 0; i < g.level.entities.size && free; i++) {
                    Entity e = g.level.entities.get(i);
                    free = e == m || !(e instanceof Monster) || !e.isActive || Math.hypot(e.x - x, e.y - y) > 1.2;
                }
                if (free) to = new int[] {lx + dx, ly + dy};
            }
            if (to == null) continue;
            Main.log(String.format(Locale.ROOT, "a %s of %s stood at (%.1f, %.1f), %s: back in its lair", m.name, id, m.x, m.y, got(walk, m) ? "far off" : "where nobody can walk to"));
            OverworldCreatures.move(g.level, m, to[0], to[1]);
            stray.remove(m);
            sent++;
        }
        broughtBack += sent;
        return sent;
    }

    /** Whether somebody can walk to within a blade's reach of a beast. */
    private static boolean got(OverworldReach walk, Monster m) {
        Tile t = walk.level.getTileOrNull((int) Math.floor(m.x), (int) Math.floor(m.y));
        return walk.near(m.x, m.y, t == null || !m.floating ? m.z - 0.5f : t.getFloorHeight(m.x, m.y), 1.2f);
    }

    // ---- a keepsake

    /** In the place a fetch in hand names, its keepsake put in: with it nowhere to be had, it lies at the far end again. */
    static boolean keepsake(Game g) {
        OverworldQuestWatch.Task t = OverworldQuestWatch.held(g.player);
        if (t == null || !OverworldQuests.FETCH.equals(t.type) || !t.key.equals(g.player.getCurrentTravelKey())) return false;
        int thing = OverworldQuests.thingOf(t.key);
        if (thing < 0) return false;
        String name = OverworldQuests.THINGS[thing][0];
        if (OverworldBoard.count(g.player, name) > 0 || OverworldStore.holds(g.player, name) || OverworldDeath.holdsThing(g.player, name)) return false;
        Trigger mark = null;
        for (Array<Entity> list : Dungeon.lists(g.level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (wanted(e, name)) return false;
            if (e instanceof Trigger && OverworldQuests.MARK.equals(e.id)) mark = (Trigger) e;
        }
        if (mark == null) return false;
        g.level.SpawnEntity(OverworldQuests.make(thing, mark.x, mark.y, mark.z + 50f));
        Main.log(String.format(Locale.ROOT, "the %s was nowhere to be had: it lies at (%.1f, %.1f) again", name, mark.x, mark.y));
        return true;
    }

    // ---- on screen

    /** " The nearest is 12 steps off, to your left.": for the tasks on screen, of the things or beasts asked for; "" with none near. */
    static String hint(Game g, OverworldQuestWatch.Task t) {
        if (g == null || g.level == null || t == null || t.done() || !Overworld.named(g.level)) return "";
        if (OverworldBoard.DELIVER.equals(t.type)) return OverworldTrail.hint(g);
        boolean gather = OverworldBoard.GATHER.equals(t.type), clear = OverworldQuests.CLEAR.equals(t.type);
        if (OverworldQuests.VISIT.equals(t.type)) {
            float[] at = OverworldWood.visitAt(g.level, t.key);
            return at == null || Math.hypot(at[0] - g.player.x, at[1] - g.player.y) > 45 ? "" : " It lies " + off(g.player, at[0], at[1]) + ".";
        }
        if (!gather && !clear) return "";
        Player p = g.player;
        Entity best = null;
        double near = Double.MAX_VALUE;
        for (Array<Entity> list : Dungeon.lists(g.level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            boolean beast = e instanceof Monster && t.key.equals(e.id) && e.isActive && ((Monster) e).hp > 0;
            if (!beast && !(gather && wanted(e, t.what))) continue;
            double d = Math.hypot(e.x - p.x, e.y - p.y) + (gather && beast ? 6 : 0);   // what lies ready before what must be killed for it
            if (d > (beast ? NEAR_BEAST : NEAR_THING) || d >= near) continue;
            near = d;
            best = e;
        }
        if (best == null) return "";
        return " The nearest is " + off(p, best.x, best.y) + ".";
    }

    /** "12 steps off, to your left": how far a place is from the player and on which side of them. */
    static String off(Player p, float x, float y) {
        float dx = x - p.x, dy = y - p.y;
        int steps = Math.max(1, (int) Math.round(Math.hypot(dx, dy)));
        // The game's forward is (sin rot, cos rot), and to its right (-cos rot, sin rot).
        double fx = Math.sin(p.rot), fy = Math.cos(p.rot), along = dx * fx + dy * fy, right = -dx * fy + dy * fx;
        String side = Math.abs(along) >= Math.abs(right) ? along > 0 ? "ahead of you" : "behind you" : right > 0 ? "to your right" : "to your left";
        return (steps == 1 ? "a step" : steps + " steps") + " off, " + side;
    }

    // ---- the dev request

    private static final class Said {
        final StringBuilder out = new StringBuilder("[");
        int n, bad;

        void add(String what, String key, boolean ok, String why) {
            out.append(n++ > 0 ? "," : "").append("{\"what\":").append(DevServer.quote(what)).append(",\"key\":").append(DevServer.quote(key)).append(",\"ok\":").append(ok).append(",\"said\":").append(DevServer.quote(why)).append('}');
            if (!ok) bad++;
        }
    }

    /**
     * /finishable: whether each task the land can give can be finished: outdoors, every quest of the elder's chain, every
     * lair, gathering ground and mouth, the hermit's camp and the hill, by a walk from the elder (OverworldReach); behind an
     * entrance, whether its keepsake or lost one is walked to. And everything lying of the tasks in hand, with how far it is
     * from a trunk and from what stands by it.
     *   round=R    (inside one of the game's own places) the ground R squares round the player as the walk has it
     *   look=1     as if the 20 seconds were up: strays go home, what is short is laid
     *   lift=apple|log|skull|...   every such thing lying put on top of the town's nearest shut-in square, out of reach (a test)
     *   astray=1   the beasts of the lair in hand put there too
     *   vanish=N   N beasts of the lair in hand gone, with no death to see
     *   hold=TYPE&key=K&need=N[&what=W]   such a task put in hand as the elder's, nothing done yet
     *   post=lair|ground|deliver          a gather from a lair, one from a ground, or a parcel to the hermit up on the board, first
     *   lose=1     the thing of the tasks in hand taken out of the pack, as if lost (a keepsake, a parcel, what was gathered)
     */
    static String info(Main main, Game g, Map<String, String> ask) {
        Level level = g.level;
        StringBuilder out = new StringBuilder("{");
        if (ask.containsKey("hold")) {
            OverworldQuests.Quest q = new OverworldQuests.Quest();
            q.type = ask.get("hold");
            q.key = ask.get("key");
            q.need = Main.number(ask.get("need"), 1);
            q.what = ask.containsKey("what") ? ask.get("what") : "";
            OverworldQuestWatch.hold(g.player, q);
        }
        if (ask.containsKey("post") && Overworld.named(level)) {
            OverworldQuests.Quest q = OverworldBoard.postNow(g, ask.get("post"));
            out.append("\"posted\":").append(q == null ? "null" : DevServer.quote(OverworldBoard.brief(q))).append(',');
        }
        if (ask.containsKey("lose")) {
            int lost = 0;
            for (String slot : new String[] {OverworldQuestWatch.HELD, OverworldQuestWatch.JOB}) {
                OverworldQuestWatch.Task t = OverworldQuestWatch.held(g.player, slot);
                if (t == null) continue;
                int thing = OverworldQuests.FETCH.equals(t.type) ? OverworldQuests.thingOf(t.key) : -1;
                for (Item it : OverworldBoard.carried(g.player, thing >= 0 ? OverworldQuests.THINGS[thing][0] : t.what)) {
                    g.player.removeFromInventory(it);
                    lost++;
                }
            }
            out.append("\"lost\":").append(lost).append(',');
        }
        if (!Overworld.named(level)) {
            boolean put = ask.containsKey("look") && keepsake(g);
            Said s = new Said();
            String key = g.player.getCurrentTravelKey();
            int thing = OverworldQuests.thingOf(key);
            boolean floors = main.tower == level && Layout.now != null && Layout.now.goal != null;
            OverworldReach walk = floors ? null : new OverworldReach(level, g.player.x, g.player.y, false, true);
            for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                boolean keep = thing >= 0 && wanted(e, OverworldQuests.THINGS[thing][0]), lost = e.id != null && e.id.startsWith(OverworldBoard.LOST);
                if (!keep && !lost) continue;
                // (In a level of floors both are by the orb's place, which /goal walks to, there and back.)
                boolean ok = floors ? Math.hypot(e.x - Layout.now.originX[Layout.now.goal.orbFloor] - Layout.now.goal.orbX - 0.5f, e.y - Layout.now.originY[Layout.now.goal.orbFloor] - Layout.now.goal.orbY - 0.5f) < 2.2 : walk.near(e.x, e.y, e.z - 0.5f, 1f);
                s.add(keep ? "keepsake" : "lost", keep ? ((Item) e).name : e.id, ok, String.format(Locale.ROOT, "at (%.1f, %.1f), %s", e.x, e.y, floors ? "by the orb's place" : walk.walk(e.x, e.y) + " squares' walk"));
            }
            if (walk != null && ask.containsKey("round")) out.append("\"round\":").append(walk.picture(g.player.x, g.player.y, Main.number(ask.get("round"), 8))).append(',');
            return out.append("\"inside\":").append(DevServer.quote(String.valueOf(key))).append(",\"putAgain\":").append(put).append(",\"bad\":").append(s.bad).append(",\"checks\":").append(s.out).append("]}").toString();
        }
        OverworldQuestWatch.Task[] held = {OverworldQuestWatch.held(g.player), OverworldQuestWatch.held(g.player, OverworldQuestWatch.JOB)};
        String lift = ask.get("lift");
        if (lift != null || ask.containsKey("astray")) {
            OverworldReach walk = OverworldReach.town(level, 0f);
            float[] shut = null;
            double near = Double.MAX_VALUE;
            for (int y = 2; y < level.height - 2; y++) for (int x = 2; x < level.width - 2; x++) {
                Tile t = level.getTileOrNull(x, y);
                if (t == null || t.blockMotion || t.renderSolid || t.IsSolid() || walk.near(x + 0.5f, y + 0.5f, t.getFloorHeight(x + 0.5f, y + 0.5f), 2f)) continue;
                double d = Math.hypot(x - g.player.x, y - g.player.y);
                if (d < 9 || d >= near) continue;
                near = d;
                shut = new float[] {x + 0.5f, y + 0.5f, t.getFloorHeight(x + 0.5f, y + 0.5f) + 0.5f};
            }
            int n = 0;
            if (shut != null) for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                boolean beast = ask.containsKey("astray") && e instanceof Monster && e.isActive && (held[0] != null && held[0].key.equals(e.id) || held[1] != null && held[1].key.equals(e.id));
                if (!beast && !(lift != null && e instanceof Item && ((Item) e).name != null && ((Item) e).name.toLowerCase(Locale.ROOT).contains(lift))) continue;
                e.x = shut[0];
                e.y = shut[1];
                e.z = shut[2];
                n++;
            }
            out.append("\"shutIn\":").append(shut == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f]", shut[0], shut[1])).append(",\"putThere\":").append(n).append(',');
        }
        int vanish = Main.number(ask.get("vanish"), 0);
        for (int i = level.entities.size - 1; i >= 0 && vanish > 0; i--) {
            Entity e = level.entities.get(i);
            if (!(e instanceof Monster) || !e.isActive || !(held[0] != null && held[0].key.equals(e.id) || held[1] != null && held[1].key.equals(e.id))) continue;
            e.isActive = false;
            level.entities.removeIndex(i);
            vanish--;
        }
        if (ask.containsKey("look")) {
            int sent = 0, laidNow = 0;
            OverworldReach.town(level, 0f);
            for (OverworldQuestWatch.Task t : held) {
                if (t == null || t.done()) continue;
                if (OverworldCreatures.where(t.key) != null) sent += home(g, t.key, true);
                if (OverworldBoard.GATHER.equals(t.type)) laidNow += supply(g, t, false, false);
            }
            out.append("\"sentHome\":").append(sent).append(",\"laidNow\":").append(laidNow).append(',');
        }
        OverworldReach walk = OverworldReach.town(level, 0f);
        if (walk == null) return "{\"error\":\"no elder here\"}";
        Said s = new Said();
        Trigger elder = OverworldQuests.elder(level);
        OverworldBoard.Record r = OverworldBoard.record(level);
        for (OverworldQuests.Quest q : OverworldQuests.read(elder)) if (q.state < 2) place(g, walk, r, s, "elder's " + q.type, q);
        if (r != null) {
            for (OverworldQuests.Quest q : r.notices) if (q != null) place(g, walk, r, s, "notice's " + q.type, q);
            for (String[] a : r.lairs) beasts(level, walk, s, "lair", a[0], 1);
            for (String[] a : r.grounds) ground(level, walk, s, "ground", a[0], OverworldBoard.LYING[Main.number(a[1], 0)][0], 6);
            hermit(level, walk, s, "hermit");
        }
        int mouths = 0;
        for (TriggeredWarp w : Overworld.warps(level)) {
            mouths++;
            s.add("mouth", w.travelPath, walk.near(w.x, w.y + 1.5f, w.z - 0.5f, 1.8f), String.format(Locale.ROOT, "%s at (%.1f, %.1f)", w.levelName, w.x, w.y));
        }
        // What lies of the tasks in hand.
        StringBuilder lie = new StringBuilder("[");
        int n = 0;
        for (OverworldQuestWatch.Task t : held) if (t != null && OverworldBoard.GATHER.equals(t.type)) for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (!wanted(e, t.what)) continue;
            float trunk = 99f;
            for (Array<Entity> l2 : Dungeon.lists(level)) for (int j = 0; j < l2.size; j++) if (OverworldBoard.trunk(l2.get(j))) trunk = Math.min(trunk, (float) Math.hypot(l2.get(j).x - e.x, l2.get(j).y - e.y));
            boolean ok = walk.near(e);
            lie.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"name\":%s,\"at\":[%.2f,%.2f,%.2f],\"walked\":%b,\"walk\":%d,\"trunk\":%.2f,\"covered\":%.2f,\"fromTown\":%.1f}", DevServer.quote(t.what), e.x, e.y, e.z - 0.5f, ok, walk.walk(e.x, e.y), trunk,
                    OverworldBoard.clearOf(level, e.x, e.y), Math.max(Math.abs(e.x - elder.x), Math.abs(e.y - elder.y))));
        }
        for (OverworldQuestWatch.Task t : held) if (t != null && OverworldBoard.GATHER.equals(t.type)) {
            Had h = had(g, t, walk);
            out.append(String.format(Locale.ROOT, "\"%s\":{\"need\":%d,\"carried\":%d,\"stored\":%d,\"lying\":%d,\"outOfReach\":%d,\"yield\":%d},", t.slot, t.need, h.carried, h.stored, h.lying, h.out, h.yield));
        }
        out.append("\"bad\":").append(s.bad).append(",\"mouths\":").append(mouths).append(",\"broughtBack\":").append(broughtBack).append(",\"countedGone\":").append(countedGone).append(String.format(Locale.ROOT, ",\"walkMs\":%.1f", OverworldReach.lastMs));
        return out.append(",\"lying\":").append(lie).append("],\"checks\":").append(s.out).append("]}").toString();
    }

    private static void place(Game g, OverworldReach walk, OverworldBoard.Record r, Said s, String who, OverworldQuests.Quest q) {
        Level level = g.level;
        if (OverworldBoard.GATHER.equals(q.type) && OverworldBoard.groundAt(q.key) != null) {
            if (OverworldWood.LOG.equals(q.what)) {
                int got = 0, all = 0;
                for (Entity e : OverworldWood.standing(level)) {
                    all++;
                    if (walk.near(e.x, e.y, e.z - 0.5f, 0.9f)) got++;
                }
                s.add(who, q.key, got >= q.need, got + " of " + all + " trees walked to, for " + q.need);
            } else ground(level, walk, s, who, q.key, q.what, q.need);
        } else if (OverworldBoard.GATHER.equals(q.type)) beasts(level, walk, s, who, q.key, 1);
        else if (OverworldQuests.CLEAR.equals(q.type)) beasts(level, walk, s, who, q.key, q.state == 1 ? 0 : q.need);
        else if (OverworldBoard.DELIVER.equals(q.type)) hermit(level, walk, s, who);
        else if (OverworldQuests.VISIT.equals(q.type)) {
            float[] at = OverworldWood.visitAt(level, q.key);
            Tile t = at == null ? null : level.getTileOrNull((int) Math.floor(at[0]), (int) Math.floor(at[1]));
            boolean got = t != null && walk.near(at[0], at[1], t.getFloorHeight(at[0], at[1]), OverworldWood.REACH - 1f);
            s.add(who, q.key, got, at == null ? "nowhere to go" : String.format(Locale.ROOT, "%s at (%.1f, %.1f)", OverworldWood.visitName(level, q.key), at[0], at[1]));
        } else if (!OverworldCastle.key(q.key)) {
            // Behind an entrance: the mouth has to be there, open or shut (a deep's floors are those its key names).
            float[] mouth = OverworldOpenings.mouth(level, q.key);
            boolean got = mouth != null && walk.near(mouth[0], mouth[1], mouth[2], 1.8f);
            int floors = OverworldQuests.floorsOf(q.key);
            s.add(who, q.key, got && (!OverworldQuests.DEEP.equals(q.type) || q.need == floors) && (!OverworldQuests.FETCH.equals(q.type) || OverworldQuests.thingOf(q.key) >= 0),
                    mouth == null ? "no mouth in the land leads there" : String.format(Locale.ROOT, "its mouth at (%.1f, %.1f), %d floors", mouth[0], mouth[1], floors));
        }
    }

    private static void ground(Level level, OverworldReach walk, Said s, String who, String key, String what, int need) {
        List<float[]> spots = OverworldBoard.spots(level, key, what, need + SPARE, 1L, walk);
        int[] c = OverworldBoard.groundAt(key);
        float far = 0f, trunk = 0f;
        for (float[] a : spots) {
            far = Math.max(far, (float) Math.hypot(a[0] - c[0] - 0.5f, a[1] - c[1] - 0.5f));
            trunk = Math.max(trunk, a[2]);
        }
        boolean apples = OverworldBoard.LYING[0][0].equals(what);
        s.add(who, key, spots.size() >= need + SPARE && far <= 16f && (!apples || trunk <= 2.5f), String.format(Locale.ROOT, "%d places for %d %s, the furthest %.1f from its middle%s", spots.size(), need + SPARE, what, far, apples ? String.format(Locale.ROOT, " and %.1f from a trunk", trunk) : ""));
    }

    private static void beasts(Level level, OverworldReach walk, Said s, String who, String id, int need) {
        int got = 0, all = 0;
        if (OverworldCreatures.waits(level, id)) {
            for (int[] a : OverworldCreatures.plan(level).lair(id).spots) {
                Tile t = level.getTileOrNull(a[0], a[1]);
                all++;
                if (t != null && walk.near(a[0] + 0.5f, a[1] + 0.5f, t.getFloorHeight(a[0] + 0.5f, a[1] + 0.5f), 1.2f)) got++;
            }
        } else for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0 || !id.equals(e.id)) continue;
            all++;
            if (got(walk, (Monster) e)) got++;
        }
        // (A lair emptied is filled again as a notice for it goes up or is taken: its middle has to be walked to.)
        Object[] w = OverworldCreatures.where(id);
        float mx = (Integer) w[0] + 0.5f, my = (Integer) w[1] + 0.5f;
        Tile m = level.getTileOrNull((int) mx, (int) my);
        boolean middle = m != null && walk.near(mx, my, m.getFloorHeight(mx, my), 2f);
        s.add(who, id, got == all && (all >= need || need <= 1) && middle, got + " of " + all + " beasts walked to" + (need > 1 ? ", for " + need : "") + (middle ? "" : ", its middle not"));
    }

    private static void hermit(Level level, OverworldReach walk, Said s, String who) {
        Entity h = null;
        for (int i = 0; i < level.entities.size; i++) if (OverworldBoard.HERMIT.equals(level.entities.get(i).id)) h = level.entities.get(i);
        String wrong = h == null ? "" : OverworldTrail.wrong(level, walk);
        s.add("trail", OverworldTrail.TRAIL, wrong.isEmpty(), wrong.isEmpty() ? h == null ? "no hermit, no trail" : "whole, " + OverworldTrail.record(level).squares.size() + " squares" : wrong);
        s.add(who, OverworldBoard.HERMIT, h == null ? "elder's deliver".equals(who) : walk.near(h.x, h.y, h.z - 0.5f, 1.3f), h == null ? "no hermit in this land (the elder's parcel is as good as delivered)" : String.format(Locale.ROOT, "at (%.1f, %.1f)", h.x, h.y));
    }
}
