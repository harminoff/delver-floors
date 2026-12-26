package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Weapon;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The elder's task in hand (OverworldQuests), carried by the player, and how far it has gone, watched in the place it names.
 *
 * The task is kept on the player, in the game's own record of notes read (Player.seenMessages, a list of names and words
 * that the game saves with the player, under a name no note of the game's has), as "type|key|need|what|count". So it goes
 * with the player through the game's warps and is saved by the game with them, at the same moments as the level they are
 * in: progress made in a place and the place itself are never saved apart.
 *
 * Watching works the same in the game's own levels and in our levels of floors: every 15 frames the monsters of the level
 * are looked at, and one seen alive and then with no health left (or gone from the level with none) has died. Only deaths
 * in the place the task names count, and only of the kind asked for (a kill) or of the game's bosses (a slay). A monster
 * already dead when the player arrives is never seen alive, so a level loaded again counts nothing twice. For a deep, the
 * floor the player stands on in a level of floors (Layout.floorAt) is watched.
 *
 * Arriving in the place a kill names, the monsters of that kind short of what is still to kill are put in (the elder's word
 * makes it so, as the fetch's thing is put in); arriving where a slay is asked with no boss alive, the orb's boss is seen to
 * (Goal.seeToBoss). A task that can't be made up is never left undone for it: with too few of a kind to be had, any monster
 * counts, then fewer will do, and a place with no guardian is done with. What is alive but was not come at on a first visit
 * is not counted on again: more are put in where they can be walked to.
 *
 * The player can carry two tasks at once: the elder's (HELD) and a notice taken from the town's board (JOB, OverworldBoard),
 * each under its own name in the record, both watched. A notice may also ask to gather things (counted in the pack, the
 * beasts of a lair leaving them where they die while it is in hand) or to find someone lost (put at the far end of the place
 * on arriving, found by coming within reach of them).
 *
 * The elder gives a gather and a delivery too, in the story's first jobs (OverworldWood), and a visit: to come within reach
 * of a place outdoors, which is all it asks. A delivery of his is counted when the hermit takes the parcel
 * (OverworldBoard.hermit), and paid by the elder. What such a job needs in the land is seen to each time he speaks (seeTo).
 */
final class OverworldQuestWatch {
    /** The name of the task in hand in the player's record. */
    static final String HELD = "dfo-quest";
    /** The name of the notice in hand from the town's board. */
    static final String JOB = "dfo-job";
    private static final String[] SLOTS = {HELD, JOB};

    private OverworldQuestWatch() {
    }

    static final class Task {
        String type = "", key = "", what = "";
        int need = 1, count;
        /** Under which name the player's record keeps it (HELD or JOB); not written. */
        String slot = HELD;

        boolean done() {
            return count >= need;
        }

        String write() {
            return type + '|' + key + '|' + need + '|' + what + '|' + count;
        }

        static Task read(String text) {
            if (text == null) return null;
            String[] p = text.split("\\|", -1);
            if (p.length != 5) return null;
            Task t = new Task();
            t.type = p[0];
            t.key = p[1];
            t.need = Main.number(p[2], 1);
            t.what = p[3];
            t.count = Main.number(p[4], 0);
            return t;
        }
    }

    static Task held(Player p) {
        return held(p, HELD);
    }

    static Task held(Player p, String slot) {
        Task t = p == null || p.seenMessages == null ? null : Task.read(p.seenMessages.get(slot));
        if (t != null) t.slot = slot;
        return t;
    }

    /** Gives the player a quest of the elder's as the task in hand, nothing done yet. */
    static Task hold(Player p, OverworldQuests.Quest q) {
        return hold(p, q, HELD);
    }

    static Task hold(Player p, OverworldQuests.Quest q, String slot) {
        if (HELD.equals(slot)) fresh = true;
        Task t = new Task();
        t.type = q.type;
        t.key = q.key;
        t.need = q.need;
        t.what = q.what;
        t.slot = slot;
        p.seenMessages.put(slot, t.write());
        return t;
    }

    /** Whether the elder's task in hand was given in the talk now going on. */
    private static boolean fresh;

    /**
     * What one of the elder's first jobs needs, seen to each time he speaks with it in hand: apples lying in their wood (more
     * put there if too few can be had: OverworldFinish.supply), logs to be had (some put in the woodlot if its trees are
     * gone), the parcel in the pack. Returns what he says if more have been laid, or a parcel lost on the way is given
     * again, or null.
     */
    static String seeTo(Game g, Task t) {
        boolean first = fresh;
        fresh = false;
        Player p = g.player;
        if (OverworldBoard.GATHER.equals(t.type)) {
            int carried = OverworldBoard.count(p, t.what), stored = OverworldStore.count(p, t.what), more = OverworldFinish.supply(g, t, true, first);
            keep(p, t, Math.min(t.need, carried));
            String again = more <= 0 || first ? "" : OverworldWood.LOG.equals(t.what) ? "\"I had the last of the felled wood left out there for you. Look on the ground.\""
                    : "\"You could find no more? There was a wind in the night, and more have come down. Look close in under the trees.\"";
            String kept = stored > 0 && carried < t.need ? "\"Some of them are in your strongbox. Take them out, and bring them here to me.\"" : "";
            return again.isEmpty() && kept.isEmpty() ? null : (again + " " + kept).trim();
        }
        if (OverworldQuests.VISIT.equals(t.type)) return OverworldWood.tablet(g, t);
        if (!OverworldBoard.DELIVER.equals(t.type) || t.done()) return null;
        OverworldBoard.Record r = OverworldBoard.record(g.level);
        if (r == null || r.hermit == null) {   // a land with nowhere for the hermit's camp: nothing to ask of the player
            keep(p, t, t.need);
            Main.log("the elder's parcel: no hermit in this land, so it is as good as delivered");
            return "\"But no: the hermit has moved on, the shepherds say. Leave it with me.\"";
        }
        return parcel(g, t, true, first);
    }

    /**
     * The parcel of a task in hand, the elder's or the board's: where it is, if it is not in the pack, or another given if it
     * is nowhere. What is said of it, or null with it in the pack.
     */
    static String parcel(Game g, Task t, boolean elders, boolean first) {
        String said = where(g, t, first);
        return said == null || elders ? said : said.replace("\"", "");
    }

    private static String where(Game g, Task t, boolean first) {
        Player p = g.player;
        if (OverworldBoard.count(p, t.what) > 0) return null;
        for (int i = 0; i < g.level.entities.size; i++) {   // put down somewhere: that one, and not a second
            Entity e = g.level.entities.get(i);
            if (e.isActive && e instanceof com.interrupt.dungeoneer.entities.Item && t.what.equals(((com.interrupt.dungeoneer.entities.Item) e).name))
                return Math.hypot(e.x - p.x, e.y - p.y) < 6 ? "\"You have put it down. It lies there, by you.\"" : "\"You put it down on the way? It lies there still, " + OverworldQuests.wayTo(g, e.x, e.y) + ".\"";
        }
        if (OverworldDeath.holdsThing(p, t.what)) return "\"It lies where you fell. Fetch it, and take it on.\"";
        if (OverworldStore.holds(p, t.what)) return "\"It is in your strongbox. Take it out, and take it on.\"";
        com.interrupt.dungeoneer.entities.Item parcel = OverworldBoard.make(t.what, p.x, p.y, p.z);
        boolean room = p.addToInventory(parcel, false);
        if (!room) g.level.SpawnEntity(parcel);
        Main.log((HELD.equals(t.slot) ? "the elder's" : "the notice's") + " parcel: " + t.what + (first ? " given" : " given again") + (room ? "" : ", at the player's feet: the pack is full"));
        Game.RefreshUI();
        return (first ? "" : "\"You have lost it? Here is another. Mind it better.\"") + (room ? first ? "You take the " + t.what.toLowerCase(Locale.ROOT) + "." : ""
                : (first ? "" : " ") + "Your pack is full: the " + t.what.toLowerCase(Locale.ROOT) + " is at your feet.");
    }

    static Task drop(Player p) {
        return drop(p, HELD);
    }

    static Task drop(Player p, String slot) {
        p.seenMessages.remove(slot);
        return null;
    }

    private static void keep(Player p, Task t) {
        p.seenMessages.put(t.slot, t.write());
    }

    static void keep(Player p, Task t, int count) {
        t.count = count;
        keep(p, t);
    }

    // ---- watching

    private static Level watched;
    private static int frames;
    private static final List<String> prepared = new ArrayList<String>();
    private static final Map<Monster, Boolean> alive = new IdentityHashMap<Monster, Boolean>();
    private static final Map<Monster, Boolean> counted = new IdentityHashMap<Monster, Boolean>();
    /** For /quests: deaths seen in this level (any kind) and those that counted, monsters put in on arriving. */
    static int deathsSeen, deathsCounted, putIn;
    static String lastNews = "";

    /**
     * Every frame, in any level (Main.everyFrame): the tasks in hand for where the player is (a clear outdoors, a gather
     * anywhere, every other behind the entrance it names), watched.
     */
    static void everyFrame(Main main, Game g) {
        if (g == null || g.player == null || g.level == null) return;
        String key = g.player.getCurrentTravelKey();
        boolean outdoors = main.tower == g.level && Layout.now != null && Overworld.STYLE.equals(Layout.now.kind);
        List<Task> tasks = new ArrayList<Task>();
        for (String slot : SLOTS) {
            Task t = held(g.player, slot);
            if (t == null || OverworldQuests.FETCH.equals(t.type) || OverworldBoard.DELIVER.equals(t.type)) continue;
            boolean gather = OverworldBoard.GATHER.equals(t.type);
            if (t.done() && !gather) continue;
            boolean here = OverworldQuests.CLEAR.equals(t.type) || OverworldQuests.VISIT.equals(t.type) ? outdoors : gather || key != null && key.startsWith(Overworld.KEY) && key.equals(t.key);
            if (here) tasks.add(t);
        }
        if (tasks.isEmpty()) {
            watched = null;
            return;
        }
        if (g.level != watched) {
            watched = g.level;
            frames = 0;
            prepared.clear();
            alive.clear();
            counted.clear();
            deathsSeen = deathsCounted = putIn = 0;
        }
        // The level is set going and the player put in place (Main.install) over the first frames.
        if (++frames < 30) return;
        for (Task t : tasks) {
            String name = t.slot + '|' + t.type + '|' + t.key + '|' + t.what;
            if (prepared.contains(name)) continue;
            prepared.add(name);
            if (!t.done()) prepare(main, g, t);
            prepared.add(t.slot + '|' + t.type + '|' + t.key + '|' + t.what);   // (what it asks for may have been changed)
        }
        if (frames % 15 != 0) return;
        for (Task t : tasks) {
            if (OverworldBoard.GATHER.equals(t.type)) gathered(g, t);
            else if (OverworldBoard.RESCUE.equals(t.type)) found(g, t);
            else if (OverworldQuests.DEEP.equals(t.type)) deeper(main, g, t);
            else if (OverworldQuests.VISIT.equals(t.type)) reached(g, t);
        }
        look(g, tasks);
    }

    /**
     * A deep: the floor the player stands on, in a level of floors. In a maze laid in thin layers, two layers to a floor, the
     * floor its layer is in; in one of two parts a floor, its storey.
     */
    private static void deeper(Main main, Game g, Task t) {
        Layout l = Layout.now;
        if (main.tower != g.level || l == null) return;
        int k = l.floorAt(g.player.x, g.player.y);
        if (k < 0) return;
        int floor = (l.thin() && l.settings != null && l.settings.floors > 0 ? k * l.settings.floors / l.floors : l.storeyOf(k)) + 1;
        if (floor <= t.count) return;
        t.count = Math.min(t.need, floor);
        keep(g.player, t);
        if (floor > 1) news(g, t.done() ? "The bottom of this place. " + back(t) : "Floor " + floor + " of " + t.need + ".");
    }

    /** Where the ground last trembled at the player's coming near the tablet (once a time outdoors). */
    private static Level cameNear;

    /**
     * A visit, for the tablet on the castle's hill (OverworldWood.visitAt): the ground trembles as the player comes up to it, and
     * as it is taken the day the ground splits begins, watched from there with nothing written over it (OverworldStory).
     */
    private static void reached(Game g, Task t) {
        if (t.done()) return;
        float[] at = OverworldWood.visitAt(g.level, t.key);
        if (OverworldBoard.count(g.player, t.what) == 0) {
            if (at != null && cameNear != g.level && Math.hypot(at[0] - g.player.x, at[1] - g.player.y) < OverworldWood.REACH) {
                cameNear = g.level;
                OverworldStory.tremble(4);
            }
            return;
        }
        t.count = t.need;
        keep(g.player, t);
        Main.log(String.format(Locale.ROOT, "the elder's %s taken at (%.1f, %.1f)", t.what, g.player.x, g.player.y));
        boolean quiet = OverworldStory.act(g) == OverworldStory.QUIET;
        if (quiet) OverworldStory.choresDone(g);
        if (!OverworldScene.on()) news(g, "You have the " + t.what.toLowerCase(Locale.ROOT) + "." + (quiet ? "\nThe ground is shaking." : "") + "\n" + back(t));
    }

    /** What is gathered for the tasks in hand counted again by what the pack holds now: things have gone into the strongbox, or come out. */
    static void recount(Player p) {
        for (String slot : SLOTS) {
            Task t = held(p, slot);
            if (t != null && OverworldBoard.GATHER.equals(t.type)) keep(p, t, Math.min(t.need, OverworldBoard.count(p, t.what)));
        }
    }

    /** A gather: how many of the things the pack holds. */
    private static void gathered(Game g, Task t) {
        int n = Math.min(t.need, OverworldBoard.count(g.player, t.what));
        if (n == t.count) return;
        boolean more = n > t.count;
        t.count = n;
        keep(g.player, t);
        if (more) news(g, t.done() ? "That is " + t.need + " " + OverworldBoard.plural(t.what, t.need) + ". " + back(t)
                : capital(OverworldBoard.plural(t.what, 2)) + " for the " + (HELD.equals(t.slot) ? "elder" : "notice") + ": " + n + " of " + t.need + ".");
    }

    /** A rescue: the lost one is found by coming within reach of them, and goes out ahead of the player. */
    private static void found(Game g, Task t) {
        if (t.done()) return;
        Entity lost = OverworldBoard.lost(g.level, t.what);
        if (lost == null) return;
        if (Math.abs(lost.x - g.player.x) > 1.6f || Math.abs(lost.y - g.player.y) > 1.6f || Math.abs(lost.z - g.player.z) > 1.2f) return;
        lost.isActive = false;
        g.level.entities.removeValue(lost, true);
        t.count = t.need;
        keep(g.player, t);
        news(g, t.what + " is found, and goes out ahead of you. " + back(t));
        Main.log(String.format(Locale.ROOT, "the notice's rescue: %s found at (%.1f, %.1f)", t.what, lost.x, lost.y));
    }

    /** Where to go once a task is done. */
    static String back(Task t) {
        return HELD.equals(t.slot) ? "Go back to the elder." : "Go back to the board.";
    }

    /** Beasts of a clear that are gone without having been seen to die, counted (OverworldFinish.counted). */
    static void gone(Game g, Task t, int count) {
        keep(g.player, t, Math.max(t.count, Math.min(t.need, count)));
        news(g, t.done() ? "None of them is left. " + back(t) : capital(OverworldQuests.kindName(t.what, 2)) + " gone for " + (HELD.equals(t.slot) ? "the elder" : "the notice") + ": " + t.count + " of " + t.need + ".");
    }

    /** Whose task it is, as the player is told on arriving. */
    private static String whose(Task t) {
        return HELD.equals(t.slot) ? "The elder's task" : "The notice";
    }

    /** Monsters seen alive, then dead, and what each death counts for. */
    private static void look(Game g, List<Task> tasks) {
        Level level = g.level;
        IdentityHashMap<Monster, Boolean> here = new IdentityHashMap<Monster, Boolean>();
        List<Monster> died = new ArrayList<Monster>();
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!(e instanceof Monster)) continue;
            Monster m = (Monster) e;
            if (counted.containsKey(m)) continue;
            if (alive.containsKey(m)) {
                if (m.hp <= 0) died.add(m);
                else if (!m.isActive) alive.remove(m);   // switched off by the game, not killed
                else here.put(m, Boolean.TRUE);
            } else if (m.isActive && m.hp > 0) {
                alive.put(m, Boolean.TRUE);
                here.put(m, Boolean.TRUE);
            }
        }
        for (Monster m : new ArrayList<Monster>(alive.keySet())) if (!here.containsKey(m) && !died.contains(m)) {
            if (m.hp <= 0) died.add(m);
            else alive.remove(m);
        }
        List<String> bosses = OverworldQuests.bossNames();
        for (Monster m : died) {
            alive.remove(m);
            counted.put(m, Boolean.TRUE);
            deathsSeen++;
            String what = "";
            for (Task t : tasks) {
                if (t.done() || OverworldQuests.DEEP.equals(t.type) || OverworldBoard.RESCUE.equals(t.type) || OverworldQuests.VISIT.equals(t.type)) continue;
                boolean slay = OverworldQuests.SLAY.equals(t.type);
                if (!(slay ? bosses.contains(m.name) : matches(t, m))) continue;
                what += ", and counts for the " + (HELD.equals(t.slot) ? "elder's " : "notice's ") + t.type;
                deathsCounted++;
                if (OverworldBoard.GATHER.equals(t.type)) {
                    // A beast of the lair leaves what the notice asks for where it died; picking it up is what counts.
                    OverworldBoard.leave(g.level, t.what, m);
                    continue;
                }
                t.count++;
                keep(g.player, t);
                if (slay && OverworldCastle.key(t.key)) news(g, "The lord of the castle is slain.\nHis dead will not rise again.\n" + back(t));
                else if (slay) news(g, "The guardian is slain. " + back(t));
                else news(g, t.done() ? "That is " + t.need + " " + OverworldQuests.kindName(t.what, t.need) + ". " + back(t)
                        : capital(OverworldQuests.kindName(t.what, 2)) + " killed for " + (HELD.equals(t.slot) ? "the elder" : "the notice") + ": " + t.count + " of " + t.need + ".");
            }
            Main.log(String.format(Locale.ROOT, "a %s died at (%.1f, %.1f)%s", m.name, m.x, m.y, what));
        }
    }

    /** Whether a monster is of the kind a kill asks for: the same plain name (a THIEF2 is a thief too). */
    private static boolean matches(Task t, Monster m) {
        if (OverworldQuests.VISIT.equals(t.type) || OverworldBoard.DELIVER.equals(t.type)) return false;   // no monster is asked for
        if (OverworldQuests.CLEAR.equals(t.type) || OverworldBoard.GATHER.equals(t.type)) return t.key.equals(m.id);
        String name = t.what.substring(t.what.indexOf(':') + 1);
        return name.isEmpty() || OverworldQuests.gone(t.what) || OverworldQuests.plain(name).equals(OverworldQuests.plain(m.name));
    }

    private static void news(Game g, String said) {
        lastNews = said;
        Main.log("told the player: " + said);
        Game.ShowMessage(said, 4f, 1f);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** On arriving in the place: the monsters a kill still needs, the guardian a slay needs. */
    private static void prepare(Main main, Game g, Task t) {
        Level level = g.level;
        if (OverworldQuests.SLAY.equals(t.type)) {
            int living = bosses(level).size();
            if (living == 0 && main.tower == level && Layout.now != null && Layout.now.goal != null) Layout.now.goal.seeToBoss(level, Layout.now);
            boolean castle = OverworldCastle.key(t.key);
            if (castle) OverworldCastle.lord(g, bosses(level));
            Main.log("the elder's slay: " + living + " of the game's bosses alive here on arriving, " + bosses(level).size() + " now");
            if (bosses(level).isEmpty()) {
                // Nowhere for one to stand: nothing to ask of the player.
                keep(g.player, t, t.need);
                news(g, "Whatever guarded this place is gone.\n" + back(t));
            } else news(g, whose(t) + (castle ? ": slay the lord of the castle.\nHe sits at the top of it." : ": slay the guardian at the bottom."));
            return;
        }
        if (OverworldQuests.DEEP.equals(t.type)) {
            news(g, whose(t) + ": go down to the " + OverworldQuests.ordinal(t.need) + " floor of this place.");
            return;
        }
        if (OverworldBoard.RESCUE.equals(t.type)) {
            String put = OverworldBoard.putLost(main, g, t.what);
            news(g, whose(t) + ": find " + t.what + ",\nsomewhere at the far end of this place.");
            Main.log("the notice's rescue: " + put);
            return;
        }
        if (OverworldQuests.CLEAR.equals(t.type) || OverworldBoard.GATHER.equals(t.type)) return;
        if (OverworldQuests.VISIT.equals(t.type)) {
            OverworldWood.tablet(g, t);
            return;
        }
        String name = OverworldQuests.gone(t.what) ? "" : t.what.substring(t.what.indexOf(':') + 1), theme = t.what.indexOf(':') > 0 ? t.what.substring(0, t.what.indexOf(':')) : OverworldQuests.THEME;
        int living = 0;
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e instanceof Monster && e.isActive && ((Monster) e).hp > 0 && matches(t, (Monster) e)) living++;
        }
        // Come back to with none more killed: those alive may be where the player can't get at them, so only the ones
        // walked to from here are counted on.
        String tried = t.key + '|' + t.count;
        boolean again = tried.equals(g.player.seenMessages.put(TRIED + t.slot, tried));
        int alive = living;
        if (again) living = walkedTo(main, g, t);
        int short_ = t.need - t.count - living, before = putIn;
        if (short_ > 0 && !name.isEmpty()) {
            putIn += putIn(main, g, theme, name, short_, t.key);
            short_ -= putIn - before;
        }
        if (short_ > 0) {
            // None or too few of them could be had. Any monster of the place will do, then, and if those are too few, fewer.
            int any = 0;
            for (int i = 0; i < level.entities.size; i++) {
                Entity e = level.entities.get(i);
                if (e instanceof Monster && e.isActive && ((Monster) e).hp > 0) any++;
            }
            if (!name.isEmpty()) t.what = "";
            t.need = Math.min(t.need, t.count + any);
            keep(g.player, t);
            Main.log("the kill can't be made up of " + (name.isEmpty() ? "monsters" : name) + ": now any " + (t.need - t.count) + " of the " + any + " alive here");
            if (t.done()) {
                news(g, "Nothing is left alive here.\n" + back(t));
                return;
            }
        }
        news(g, whose(t) + ": kill " + (t.need - t.count) + " " + OverworldQuests.kindName(t.what, t.need - t.count) + " here.");
        Main.log(String.format(Locale.ROOT, "the elder's kill: %d %s alive here on arriving%s, %d still to kill, %d put in", alive, name, again ? ", " + living + " of them walked to (nothing killed the last time)" : "", t.need - t.count, putIn));
    }

    /** What the player remembers of the last visit for a kill: the place and how many were killed, to know a visit that got nowhere. */
    private static final String TRIED = "dfo-tried-";

    /** The game's bosses alive in a level. */
    private static List<Monster> bosses(Level level) {
        List<String> names = OverworldQuests.bossNames();
        List<Monster> out = new ArrayList<Monster>();
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e instanceof Monster && e.isActive && ((Monster) e).hp > 0 && names.contains(((Monster) e).name)) out.add((Monster) e);
        }
        return out;
    }

    /** How many monsters a kill counts stand on ground walked to from the player, on their own floor. */
    private static int walkedTo(Main main, Game g, Task t) {
        int[] steps = steps(main, g, Integer.MAX_VALUE, 0.9f);
        int n = 0;
        for (int i = 0; steps != null && i < g.level.entities.size; i++) {
            Entity e = g.level.entities.get(i);
            if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0 || !matches(t, (Monster) e)) continue;
            int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
            if (x >= 0 && y >= 0 && x < g.level.width && y < g.level.height && steps[x + y * g.level.width] >= 0) n++;
        }
        return n;
    }

    /** Squares' walk from the player over their own floor's dry ground, to `most` of them, with so much room over it; -1 where there is no way. */
    private static int[] steps(Main main, Game g, int most, float room) {
        Level level = g.level;
        int w = level.width, h = level.height, sx = (int) Math.floor(g.player.x), sy = (int) Math.floor(g.player.y);
        Layout l = main.tower == level ? Layout.now : null;
        int ownFloor = l == null ? -1 : l.floorAt(g.player.x, g.player.y);
        if (sx < 0 || sy < 0 || sx >= w || sy >= h) return null;
        int[] steps = new int[w * h];
        Arrays.fill(steps, -1);
        if (l == null) {
            // One of the game's own places: as a body walks it, round what is solid, and back again.
            OverworldReach walk = new OverworldReach(level, g.player.x, g.player.y, true, true);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                Tile t = level.getTileOrNull(x, y);
                int n = t == null || t.blockMotion || t.renderSolid || t.getCeilHeight(x + 0.5f, y + 0.5f) - t.getFloorHeight(x + 0.5f, y + 0.5f) < room ? -1 : walk.walk(x + 0.6f, y + 0.6f);
                if (n <= most) steps[x + y * w] = n;
            }
            return steps;
        }
        ArrayDeque<Integer> open = new ArrayDeque<Integer>();
        steps[sx + sy * w] = 0;
        open.add(sx + sy * w);
        int[] dx = {1, -1, 0, 0}, dy = {0, 0, 1, -1};
        while (!open.isEmpty()) {
            int i = open.poll(), x = i % w, y = i / w;
            Tile here = level.getTileOrNull(x, y);
            if (here == null || steps[i] >= most) continue;
            float hh = here.getFloorHeight(x + 0.5f, y + 0.5f);
            for (int k = 0; k < 4; k++) {
                int nx = x + dx[k], ny = y + dy[k];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h || steps[nx + ny * w] >= 0) continue;
                if (l != null && l.floorAt(nx + 0.5f, ny + 0.5f) != ownFloor) continue;
                Tile t = level.getTileOrNull(nx, ny);
                if (t == null || t.blockMotion || t.renderSolid || t.IsSolid() || t.data != null && (t.data.isWater || t.data.isLava)) continue;
                float th = t.getFloorHeight(nx + 0.5f, ny + 0.5f);
                if (Math.abs(th - hh) > 0.6f || t.getCeilHeight(nx + 0.5f, ny + 0.5f) - th < room) continue;
                steps[nx + ny * w] = steps[i] + 1;
                open.add(nx + ny * w);
            }
        }
        return steps;
    }

    /**
     * Puts n monsters of a kind on ground walked to from the player: 8 to 40 steps off and 4 apart where there is room, then
     * anywhere on the floor, closer together, and at last on any ground that will hold one.
     */
    private static int putIn(Main main, Game g, String theme, String name, int n, String key) {
        MonsterManager mm = Game.GetMonsterManager();
        if (mm == null || nowhere) return 0;
        Level level = g.level;
        int w = level.width, put = 0;
        List<Integer> used = new ArrayList<Integer>();
        String how = "";
        // Each try: the furthest and the nearest, how far apart, the room over it, and whether only where the game itself would put one.
        float[][] tries = {{40, 8, 4, 0.9f, 1}, {Integer.MAX_VALUE, 8, 3, 0.9f, 1}, {Integer.MAX_VALUE, 4, 2, 0.8f, 0}};
        for (float[] a : tries) {
            if (put >= n) break;
            int[] steps = steps(main, g, (int) a[0], a[3]);
            if (steps == null) break;
            List<Integer> fit = new ArrayList<Integer>();
            for (int c = 0; c < steps.length; c++) if (steps[c] >= a[1] && (a[4] == 0 || level.getTile(c % w, c / w).CanSpawnHere())) fit.add(c);
            java.util.Collections.shuffle(fit, new Random(key.hashCode()));
            for (int c : fit) {
                if (put >= n) break;
                int x = c % w, y = c / w;
                boolean near = false;
                for (int u : used) near |= Math.abs(u % w - x) + Math.abs(u / w - y) < a[2];
                if (near) continue;
                Monster m = mm.GetMonster(theme, name);
                if (m == null) return put;
                Tile t = level.getTile(x, y);
                m.x = x + 0.5f;
                m.y = y + 0.5f;
                m.z = t.getFloorHeight(m.x, m.y) + 0.5f;
                m.Init(level, g.player.level);
                if (!m.isActive) continue;   // the game found it doesn't fit there
                level.SpawnEntity(m);
                used.add(c);
                put++;
            }
            how += (how.isEmpty() ? "" : ", then ") + fit.size() + " squares to choose from";
        }
        Main.log("the elder's kill: " + put + " " + name + " put in, of " + n + " wanted (" + how + ")");
        return put;
    }

    // ---- the dev requests

    static String heldJson(Player p) {
        return heldJson(held(p));
    }

    static String heldJson(Task t) {
        if (t == null) return "null";
        return "{\"type\":" + DevServer.quote(t.type) + ",\"key\":" + DevServer.quote(t.key) + ",\"need\":" + t.need + ",\"what\":" + DevServer.quote(t.what)
                + ",\"count\":" + t.count + ",\"done\":" + t.done() + "}";
    }

    /** What the watch sees here: monsters of the task's kind alive, deaths seen and counted, monsters put in. */
    static String watchJson(Game g) {
        Task t = held(g.player);
        int ofKind = 0, bosses = 0, monsters = 0;
        List<String> bossNames = OverworldQuests.bossNames();
        for (int i = 0; i < g.level.entities.size; i++) {
            Entity e = g.level.entities.get(i);
            if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0) continue;
            monsters++;
            if (t != null && !t.what.isEmpty() && matches(t, (Monster) e)) ofKind++;
            if (bossNames.contains(((Monster) e).name)) bosses++;
        }
        boolean here = t != null && t.key.equals(g.player.getCurrentTravelKey()), watching = watched == g.level;
        return String.format(Locale.ROOT, "{\"here\":%b,\"watching\":%b,\"monsters\":%d,\"ofKind\":%d,\"bosses\":%d,\"deathsSeen\":%d,\"deathsCounted\":%d,\"putIn\":%d,\"lastNews\":%s}",
                here, watching, monsters, ofKind, bosses, watching ? deathsSeen : 0, watching ? deathsCounted : 0, watching ? putIn : 0, DevServer.quote(lastNews));
    }

    /**
     * /questkill?n=1[&kind=quest|job|any|other|boss]: kills n living monsters of this level, nearest the player first, by
     * the game's own blow from the player (Monster.hit), strong enough to take all their health: of the elder's task's kind
     * (quest, the default; the game's bosses for a slay; the lair's creatures for a clear), of the notice's in hand (job), of
     * any kind, of any but the elder's task's, or bosses. Answers once the watch has had 20 frames to see them.
     */
    /** For a test (/questkill?ask=): no monster can be put in, as if none fitted anywhere. */
    static boolean nowhere;

    /** /questkill?ask=THEME:NAME&key=K&need=N[&nowhere=1]: a kill put in hand by hand, to be made up on arriving in K. */
    static String ask(Game g, String what, String key, int need, boolean none) {
        Task t = new Task();
        t.type = OverworldQuests.KILL;
        t.key = key;
        t.what = what;
        t.need = need;
        keep(g.player, t);
        nowhere = none;
        return heldJson(t);
    }

    static final class Kill {
        int wanted, killed, waited;
        String kind;
        List<String> names = new ArrayList<String>();
    }

    static String kill(Game g, Kill k) {
        if (k.waited > 0) {
            if (++k.waited < 22) return null;
            Task t = held(g.player, "job".equals(k.kind) ? JOB : HELD);
            StringBuilder out = new StringBuilder("{\"killed\":").append(k.killed).append(",\"wanted\":").append(k.wanted).append(",\"names\":[");
            for (int i = 0; i < k.names.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(k.names.get(i)));
            return out.append("],\"held\":").append(heldJson(t)).append(",\"count\":").append(t == null ? -1 : t.count).append('}').toString();
        }
        String kind = k.kind;
        Task t = held(g.player, "job".equals(kind) ? JOB : HELD);
        if ("job".equals(kind)) kind = "quest";
        if ("quest".equals(kind) && t != null && OverworldQuests.SLAY.equals(t.type)) kind = "boss";
        List<String> bosses = OverworldQuests.bossNames();
        List<Monster> targets = new ArrayList<Monster>();
        for (int i = 0; i < g.level.entities.size; i++) {
            Entity e = g.level.entities.get(i);
            if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0) continue;
            Monster m = (Monster) e;
            boolean ok = "any".equals(kind) ? !bosses.contains(m.name) : "other".equals(kind) ? !bosses.contains(m.name) && (t == null || !matches(t, m)) : "boss".equals(kind) ? bosses.contains(m.name) : t != null && (!t.what.isEmpty() || OverworldQuests.KILL.equals(t.type) && !bosses.contains(m.name)) && matches(t, m);
            if (ok) targets.add(m);
        }
        final Player p = g.player;
        targets.sort((a, b) -> Double.compare(Math.hypot(a.x - p.x, a.y - p.y), Math.hypot(b.x - p.x, b.y - p.y)));
        for (int i = 0; i < Math.min(k.wanted, targets.size()); i++) {
            Monster m = targets.get(i);
            for (int blow = 0; blow < 20 && m.hp > 0; blow++) m.hit(0f, 0f, Math.max(1, m.hp) + 20, 0f, Weapon.DamageType.PHYSICAL, p);
            if (m.hp <= 0) {
                k.killed++;
                k.names.add(m.name);
            }
        }
        k.waited = 1;
        return null;
    }

    /** /questdeep: stands the player at the orb's place, on the bottom floor of the level of floors they are in. */
    static String deep(Main main, Game g) {
        Layout l = Layout.now;
        if (main.tower != g.level || l == null || l.goal == null || l.goal.orbX < 0) return "{\"error\":\"not in a level of floors with an orb's place\"}";
        Goal goal = l.goal;
        main.place(g.player, goal.orbFloor, goal.orbX + 0.5f, goal.orbY + 0.5f, Float.NaN, 0f, 0f, false);
        return String.format(Locale.ROOT, "{\"floor\":\"%s\",\"floors\":%d,\"at\":[%d,%d]}", Layout.name(goal.orbFloor), l.floors, goal.orbX, goal.orbY);
    }

    /** /questsave: the game's own save, wherever the player is (in a level of floors, with its layout beside it). */
    static String save(Main main, Game g) throws Exception {
        if (main.tower == g.level) return ThingsSave.save(g);
        g.level.needsSaving = true;
        g.save();
        return "{\"saved\":" + DevServer.quote(String.valueOf(g.level.levelName)) + ",\"travelKey\":" + DevServer.quote(String.valueOf(g.player.getCurrentTravelKey())) + "}";
    }
}
