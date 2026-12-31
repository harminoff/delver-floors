package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.overlays.MessageOverlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The quests of the outdoor level, given by the elder in the town one at a time, as a chain that starts small and near and
 * works up to the fetches:
 *
 *   clear  kill every creature of a lair outdoors (OverworldCreatures), the three lairs nearest the town, given first
 *   kill   kill so many of one kind of monster in a named place (3 in the nearest, one more for each ring out)
 *   deep   go down to the bottom floor of a named level of floors, and come back
 *   slay   slay the guardian at the bottom of a named level of floors (the orb's boss, one of the game's BOSS kind)
 *          (the last of the story is one: the lord of the risen castle, given as its gate opens: castle)
 *   fetch  bring back the thing carried off into a named place (the first quests of this trial, kept as the biggest)
 *
 * The chain begins (docs/STORY.md) with five small jobs of the quiet town, before any lair, which
 * teach the game and arm a player who begins with nothing (OverworldKit): wild apples gathered for a worn dagger and
 * bread, logs felled with it in the woodlot for a sword, a parcel carried to the hermit for leather armour, the pond's
 * slimes cleared for two potions, and a walk up to the hill to look, for a shortbow and its arrows (OverworldWood.chores).
 * They are the board's gather and deliver given by the elder, a clear of the pond's own lair, and one new kind:
 *
 *   visit  go to a place and come back (OverworldQuestWatch counts it within reach of the place)
 *
 * When the last of them is paid the story is told (OverworldStory.choresDone).
 *
 * After those jobs the chain goes on outdoors: the three lairs of creatures nearest the town on foot (of different kinds where it can, and
 * never of fliers, which a blade is slow to reach: OverworldCreatures.first), to be cleared, nearest first. Then every entrance has one small task (the nearest always a kill; the other three a kill, a deep and a slay in an order from
 * the seed) and its fetch. They are given in order of ring, a fetch counted a ring and a half further out than its small
 * task, so each place is first gone into for something small and the fetches come after: the nearest's kill, the next's
 * small task, the nearest's fetch, the third's small task, the second's fetch, the fourth's small task, the third's fetch,
 * the fourth's fetch. The gold grows with the ring and the size of the task, a small task always paying less than the
 * fetch from the same place.
 *
 * Which thing is behind an entrance is the last number of its travel path (dfo-maze-3-SEED-THING), so a level behind an
 * entrance knows it without the outdoor level. The elder's word on each quest (not asked, asked, done) is kept in the
 * elder's own trigger (its triggerValue), saved with the outdoor level by the game. The task in hand, and how far it has
 * gone, is kept on the player (OverworldQuestWatch), so it goes with them into the place it names and is saved with them
 * by the game wherever they are; the elder reads it when spoken to. A level behind an entrance is marked once its thing is
 * put in (a trigger named MARK, saved with that level), so it is never put in twice.
 */
final class OverworldQuests {
    static final String ELDER = "dfo-elder", MARK = "dfo-quest-placed", SHOP = "dfo-shop-";
    static final String KILL = "kill", DEEP = "deep", SLAY = "slay", FETCH = "fetch", CLEAR = "clear", VISIT = "visit";
    /** The town's keepsakes, carried off below, to fetch: name, picture in the game's items, what it says of itself, why the town wants it. */
    static final String[][] THINGS = {
        {"Elder's Lantern", "78", "An old brass lantern. The elder wants it back.", "It hung at the town's gate for a hundred years, and the beasts kept back from its light. Since it was taken they come closer every night."},
        {"Brass Candlestick", "90", "From the town's chapel, before it fell.", "Father Aldo cannot bless the dead without it, and we have buried too many unblessed this year."},
        {"Faded Map", "61", "A map of the land, older than the town.", "It shows where the old ways run beneath us. We need to know how deep they go, and where they come up."},
        {"Blue Gem", "93", "Cold to the touch. The elder knows its worth.", "It was set in the town's founding stone. The stone has been cold and dark since it was prised out."},
        {"Sealed Scroll", "72", "The seal is the town's. It has not been opened.", "The founders' charter. What it says of the ways below, only the founders knew; the seal must come back whole."},
        {"Iron Coffer", "57", "Heavy, and something shifts inside.", "The town's purse, taken in the night. Without it we cannot pay the smith, and without the smith we cannot arm the likes of you."},
    };
    /** The gold for each ring of entrances' fetch, nearest first. */
    static final int[] REWARD = {40, 80, 120, 160};
    /** The monsters a kill is asked for are of this kind of the game's (every level behind an entrance starts with it). */
    static final String THEME = "DUNGEON";

    private OverworldQuests() {
    }

    /** One quest of the elder's: what kind, which entrance (its travel path), ring, state (0 not asked, 1 asked, 2 done), how many, the gold, of what. */
    static final class Quest {
        String type = FETCH, key = "", what = "";
        int ring, state, need = 1, reward;
        /** The item it pays besides the gold (OverworldRewards.Reward, written), or "": chosen when it is offered. */
        String item = "";
        /** Who asks: one of OverworldRewards.POSTERS for a notice, -1 for the elder. */
        int from = -1;

        String write() {
            return type + '|' + key + '|' + ring + '|' + state + '|' + need + '|' + reward + '|' + what + '|' + item + '|' + from;
        }

        OverworldRewards.Reward reward() {
            return OverworldRewards.Reward.read(item);
        }

        static Quest read(String text) {
            String[] p = text.split("\\|", -1);
            Quest q = new Quest();
            if (p.length != 9) return null;
            q.type = p[0];
            q.key = p[1];
            q.ring = Main.number(p[2], 0);
            q.state = Main.number(p[3], 0);
            q.need = Main.number(p[4], 1);
            q.reward = Main.number(p[5], 0);
            q.what = p[6];
            q.item = p[7];
            q.from = Main.number(p[8], -1);
            return q;
        }

        boolean same(OverworldQuestWatch.Task t) {
            return t != null && type.equals(t.type) && key.equals(t.key);
        }
    }

    /** n different things, in an order from the seed. */
    static int[] shuffled(long seed, int n) {
        Integer[] all = new Integer[THINGS.length];
        for (int i = 0; i < all.length; i++) all[i] = i;
        java.util.Collections.shuffle(Arrays.asList(all), new Random(Dungeon.mix(seed, 74, 0)));
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = all[i % all.length];
        return out;
    }

    /** The thing behind the entrance a travel path names, or -1. */
    static int thingOf(String key) {
        if (key == null || !key.startsWith(Overworld.KEY)) return -1;
        String[] p = key.split("-");
        int want = "game".equals(p.length > 1 ? p[1] : "") ? 4 : 5;
        if (p.length != want) return -1;
        int q = Main.number(p[want - 1], -1);
        return q >= 0 && q < THINGS.length ? q : -1;
    }

    /** How many floors the level behind an entrance has (1 for one of the game's own). */
    static int floorsOf(String key) {
        String[] p = key == null ? new String[0] : key.split("-");
        return p.length == 5 ? Math.max(1, Main.number(p[2], 1)) : 1;
    }

    // ---- the chain

    /** The elder's record for a new outdoor level: every quest of the chain, in the order they are given, none asked yet. */
    static String begin(Overworld o) {
        List<Overworld.Entrance> byRing = new ArrayList<Overworld.Entrance>();
        for (Overworld.Entrance e : o.entrances) if (!e.sealed) byRing.add(e);   // the sealed ones are asked about as they open
        byRing.sort((a, b) -> Integer.compare(a.ring, b.ring));
        // The small tasks of the entrances past the first: a kill, a deep and a slay, in an order from the seed.
        List<String> small = new ArrayList<String>(Arrays.asList(KILL, DEEP, SLAY));
        java.util.Collections.shuffle(small, new Random(Dungeon.mix(o.seed, 75, 0)));
        List<Quest> all = new ArrayList<Quest>();
        List<Float> order = new ArrayList<Float>();
        // The first jobs of the quiet town come before everything.
        for (Quest chore : OverworldWood.chores(o)) {
            order.add(-20f + all.size());
            all.add(chore);
        }
        // First the lairs nearest the town, cleared outdoors: three, of different kinds where there are, and none of
        // fliers (OverworldCreatures.first, which put their creatures in at level 1).
        if (o.creatures != null) {
            List<OverworldCreatures.Lair> chosen = o.creatures.first();
            for (int k = 0; k < chosen.size(); k++) {
                OverworldCreatures.Lair lair = chosen.get(k);
                Quest clear = new Quest();
                clear.type = CLEAR;
                clear.key = lair.id;
                clear.ring = 0;
                clear.need = lair.count;
                clear.reward = 5 + 2 * lair.count;
                clear.what = OverworldCreatures.KINDS[lair.kind][0] + ":" + OverworldCreatures.KINDS[lair.kind][1];
                all.add(clear);
                order.add(-3f + k);
            }
        }
        int n = 0;
        for (Overworld.Entrance e : byRing) {
            int floors = floorsOf(e.key);
            String kind = n == 0 || floors < 2 ? KILL : small.get((n - 1) % small.size());
            n++;
            Quest task = new Quest();
            task.type = kind;
            task.key = e.key;
            task.ring = e.ring;
            if (KILL.equals(kind)) {
                task.need = 3 + e.ring;
                task.reward = 5 * task.need + 10 * e.ring;
            } else if (DEEP.equals(kind)) {
                task.need = floors;
                task.reward = 10 * floors + 15 * e.ring;
            } else {
                task.need = 1;
                task.reward = 25 + 20 * e.ring + 5 * floors;
            }
            all.add(task);
            order.add((float) e.ring);
            Quest fetch = new Quest();
            fetch.type = FETCH;
            fetch.key = e.key;
            fetch.ring = e.ring;
            fetch.reward = REWARD[Math.max(0, Math.min(REWARD.length - 1, e.ring))];
            all.add(fetch);
            order.add(e.ring + 1.5f);
        }
        Integer[] index = new Integer[all.size()];
        for (int i = 0; i < index.length; i++) index[i] = i;
        Arrays.sort(index, (a, b) -> Float.compare(order.get(a), order.get(b)));
        StringBuilder out = new StringBuilder();
        for (Integer i : index) out.append(out.length() > 0 ? ";" : "").append(all.get(i).write());
        return out.toString();
    }

    /** The elder's record, in the order the quests are given. */
    static List<Quest> read(Trigger elder) {
        List<Quest> out = new ArrayList<Quest>();
        if (elder == null || elder.triggerValue == null) return out;
        for (String part : elder.triggerValue.split(";")) {
            Quest q = Quest.read(part);
            if (q != null) out.add(q);
        }
        return out;
    }

    private static void write(Trigger elder, List<Quest> all) {
        StringBuilder out = new StringBuilder();
        for (Quest q : all) out.append(out.length() > 0 ? ";" : "").append(q.write());
        elder.triggerValue = out.toString();
    }

    /**
     * A sealed entrance opened (OverworldOpenings): the elder's chain grows by a task there (a slaying in a level of
     * floors, a kill in one of the game's own) and, if it keeps one of the keepsakes, a fetch from it after.
     */
    static void extend(Trigger elder, Overworld.Entrance e) {
        List<Quest> all = read(elder);
        for (Quest q : all) if (e.key.equals(q.key)) return;
        int floors = floorsOf(e.key);
        Quest task = new Quest();
        task.key = e.key;
        task.ring = e.ring;
        if (floors >= 2) {
            task.type = e.ring % 2 == 0 ? SLAY : DEEP;
            task.need = SLAY.equals(task.type) ? 1 : floors;
            task.reward = SLAY.equals(task.type) ? 25 + 20 * e.ring + 5 * floors : 10 * floors + 15 * e.ring;
        } else {
            task.type = KILL;
            task.need = 3 + e.ring;
            task.reward = 5 * task.need + 10 * e.ring;
        }
        all.add(task);
        if (thingOf(e.key) >= 0) {
            Quest fetch = new Quest();
            fetch.type = FETCH;
            fetch.key = e.key;
            fetch.ring = e.ring;
            fetch.reward = REWARD[REWARD.length - 1] + 40 * Math.max(0, e.ring - 3);
            all.add(fetch);
        }
        write(elder, all);
        Main.log("the elder's chain: " + (all.size()) + " quests, now with " + task.type + (thingOf(e.key) >= 0 ? " and fetch" : "") + " in " + e.name);
    }

    /** The lairs of the elder's still to be asked about, told again how many creatures each got as the ground split (OverworldCreatures.wake). */
    static void recount(Level level, java.util.Map<String, Integer> counts) {
        Trigger elder = elder(level);
        if (elder == null) return;
        List<Quest> all = read(elder);
        boolean changed = false;
        for (Quest q : all) {
            Integer n = CLEAR.equals(q.type) && q.state == 0 ? counts.get(q.key) : null;
            if (n == null || n == q.need || n < 1) continue;
            q.need = n;
            q.reward = 5 + 2 * n;
            changed = true;
        }
        if (changed) write(elder, all);
    }

    static Trigger elder(Level level) {
        if (level == null) return null;
        for (Entity e : level.entities) if (e instanceof Trigger && ELDER.equals(e.id)) return (Trigger) e;
        return null;
    }

    // ---- outdoors

    private static Trigger watched;
    private static Level watchedIn;
    private static boolean answered;
    static int talks, handedIn;
    static String lastSaid = "";

    /** Once a frame outdoors: when the elder is spoken to (used: their trigger leaves waiting), they answer. */
    static void everyFrame(Game g) {
        if (watchedIn != g.level) {
            watchedIn = g.level;
            watched = elder(g.level);
        }
        Trigger elder = watched;
        if (elder == null) return;
        if (elder.getTriggerStatus() == Trigger.TriggerStatus.WAITING) {
            answered = false;
            return;
        }
        if (answered) return;
        answered = true;
        talk(g, elder);
    }

    /**
     * What the elder says, and does: takes back what was brought and pays for it, pays for the task in hand if it is done,
     * reminds the player of it if not, and otherwise asks the next of the chain. His first tasks after the ground has split,
     * the lairs by the town, each pay a starter gift (a blade, then armour, or what the player is weakest in, then a wand and a potion).
     *
     * What he says goes by the act (OverworldStory). In the first he gives the jobs of a quiet town; as the last of those is
     * paid the ground splits (told, OverworldStory.choresDone), and until the looters in the square are seen off he gives
     * nothing. Then he tells what has happened, and the chain goes on, with the board, which the day itself has opened,
     * beside it; and as both his tasks in a place by the town are paid he says it is laid to rest.
     */
    static List<String> talk(Game g, Trigger elder) {
        talks++;
        Player p = g.player;
        List<Quest> all = read(elder);
        List<String> said = new ArrayList<String>();
        OverworldQuestWatch.Task held = OverworldQuestWatch.held(p);
        // A thing brought back is paid for, asked for yet or not.
        for (Quest q : all) {
            int thing = thingOf(q.key);
            if (!FETCH.equals(q.type) || thing < 0 || q.state == 2) continue;
            Item carried = carried(p, thing);
            if (carried == null) continue;
            p.removeFromInventory(carried);
            boolean early = q.state == 0;
            if (early) offer(p, all, q, seedOf(g));
            q.state = 2;
            handedIn++;
            if (q.same(held)) held = OverworldQuestWatch.drop(p);
            said.add("\"The " + THINGS[thing][0] + "! " + (early ? "I had not even asked you for it yet." : "You found it.") + " " + home(thing) + "\"");
            pay(p, q, said);
            OverworldLog.done(p, OverworldQuestWatch.HELD, q);
            Main.log("outdoors: the " + THINGS[thing][0] + " brought back to the elder, " + q.reward + " gold and " + (q.item.isEmpty() ? "nothing" : q.item) + "; the player's gold is now " + p.gold);
        }
        Quest asked = null, next = null;
        for (Quest q : all) {
            if (q.state == 1 && asked == null) asked = q;
            if (q.state == 0 && next == null) next = q;
        }
        // The beasts of a lair asked for again: any that stand where nobody can walk to are brought back to it.
        if (asked != null && OverworldCreatures.where(asked.key) != null) OverworldFinish.home(g, asked.key, true);
        // The task in hand, if it is done, is paid for.
        if (asked != null && !FETCH.equals(asked.type)) {
            if (!asked.same(held)) held = OverworldQuestWatch.hold(p, asked);   // asked, but not in hand
            if (held.done()) {
                asked.state = 2;
                handedIn++;
                OverworldQuestWatch.drop(p);
                said.add("\"" + thanks(asked) + "\"");
                String gift = gift(all, asked);
                if (gift != null) said.add("\"" + gift + "\"");
                pay(p, asked, said);
                OverworldLog.done(p, OverworldQuestWatch.HELD, asked);
                Main.log("outdoors: the elder's " + asked.type + " in " + asked.key + " done (" + held.count + " of " + asked.need + "), " + asked.reward + " gold and " + (asked.item.isEmpty() ? "nothing" : asked.item) + "; the player's gold is now " + p.gold);
                asked = null;
                for (Quest q : all) if (q.state == 0 && next == null) next = q;
            }
        }
        // The story's part: whether there is a task to give now, or the day itself (or its ending) comes first.
        int was = OverworldStory.act(g);
        boolean tasks = story(g, all, asked, next, said);
        next = null;
        for (Quest q : all) if (q.state == 0 && next == null) next = q;   // the castle's may have come before what was next
        boolean told = tasks && was == OverworldStory.SPLIT;
        // News of the ground splitting, once.
        String news = OverworldOpenings.news(g.level);
        if (news != null) said.add("\"" + news + "\"");
        String hint = null;
        if (!tasks) {
            // The ground is shaking, or looters are about: nothing asked until that is over. Or it has all just ended.
        } else if (asked != null) {
            said.add("\"" + ask(g, asked) + "\"");
            hint = OverworldLog.given(p, OverworldQuestWatch.HELD, asked, ask(g, asked));
            if (!FETCH.equals(asked.type)) said.add("\"" + progress(asked, held) + "\"");
            else if (thingOf(asked.key) >= 0 && OverworldStore.holds(p, THINGS[thingOf(asked.key)][0])) said.add("\"You have it locked away? Take it out of your strongbox, and bring it here to me.\"");
        } else if (next != null) {
            next.state = 1;
            if (KILL.equals(next.type) && next.what.isEmpty()) next.what = chooseKind(next);
            offer(p, all, next, seedOf(g));
            OverworldQuestWatch.Task given = OverworldQuestWatch.hold(p, next);
            // A lair already thinned before it was asked for: those dead are counted.
            if (CLEAR.equals(next.type)) OverworldQuestWatch.keep(p, given, Math.max(0, next.need - OverworldCreatures.living(g.level, next.key)));
            boolean first = true;
            for (Quest q : all) first &= q == next || q.state == 0;
            if (told) said.add("\"We begin with what is closest to the town.\"");
            else if (first) {
                // The first thing he ever says, in a quiet town (with a word on the fires, where the land has them to rest by).
                said.add("\"A new face, and empty hands. Welcome. It is a quiet town, and there is always work for a willing pair of them.\"");
                said.add(!OverworldDeath.wakes(p) ? "\"Start with something small, and we will see you fed and armed.\""
                        : "\"Start with something small, and we will see you fed and armed. If you are hurt or weary, rest by the fire in the square: it is where you will wake, should the worst happen.\"");
            } else said.add("\"" + lead(all, next) + "\"");
            String why = null;
            if (FETCH.equals(next.type)) {
                int thing = thingOf(next.key);
                said.add("\"The " + THINGS[thing][0] + " was carried into " + where(g, next.key) + ". " + THINGS[thing][3] + "\"");
                why = "The " + THINGS[thing][0] + " was carried into " + where(g, next.key) + ". " + THINGS[thing][3];
            } else {
                said.add("\"" + ask(g, next) + "\"");
                if (reason(next) != null) said.add("\"" + reason(next) + "\"");
            }
            said.add("\"" + promise(all, next) + "\"");
            hint = OverworldLog.given(p, OverworldQuestWatch.HELD, next, why != null ? why : ask(g, next) + (reason(next) != null ? " " + reason(next) : ""));
        } else {
            said.add(!OverworldStory.ended(p) ? "\"All the keepsakes are home, and the town remembers itself, thanks to you. The board will always want hands; and the ways below go deeper than my map shows.\""
                    : "\"The children play in the square after dark again. " + (OverworldCastle.record(g.level) == null ? "" : "And there are lights in the castle. ") + "I have nothing more to ask of you. But the board will always want hands, and the ways below go deeper than my map shows.\"");
        }
        if (hint != null) said.add(hint);
        write(elder, all);
        OverworldLog.elderSays(p, all);
        told(g, all, said);   // the first jobs (OverworldWood): their words, a lost parcel given again, the story told when the last is paid
        lastSaid = String.join(" ", said);
        Main.log("the elder: " + lastSaid);
        if (Main.PLAY) {
            try {
                Array<String> lines = new Array<String>();
                lines.add("The Elder");
                for (String s : said) lines.add(s);
                MessageOverlay message = new MessageOverlay(lines, null, null);
                message.pausesGame = false;
                window = message;
                OverlayManager.instance.push(message);
            } catch (Throwable problem) {
                Game.ShowMessage(String.join("\n", said), 8f, 1f);
            }
        }
        return said;
    }

    private static MessageOverlay window;

    /** Shuts the elder's window, if it is open still: the castle is about to rise behind it. */
    static void shut() {
        if (window != null && OverlayManager.instance != null && OverlayManager.instance.current() == window) OverlayManager.instance.remove(window);
        window = null;
    }

    /** The last task of the story, given as the castle's gate opens: its lord, before anything else still to be asked. */
    private static boolean castle(List<Quest> all, OverworldCastle.Record c) {
        for (Quest q : all) if (c.key.equals(q.key)) return false;
        Quest lord = new Quest();
        lord.type = SLAY;
        lord.key = c.key;
        lord.ring = 4;
        lord.reward = 250;
        int at = 0;
        while (at < all.size() && all.get(at).state > 0) at++;
        all.add(at, lord);
        Main.log("the elder's chain: the lord of the castle, in " + c.key);
        return true;
    }

    /** Whether a quest belongs to the time after the ground split: anything but the first act's jobs (its lair, the pond's, among them). */
    private static boolean uproar(Quest q) {
        return KILL.equals(q.type) || DEEP.equals(q.type) || SLAY.equals(q.type) || FETCH.equals(q.type) || CLEAR.equals(q.type) && !q.key.startsWith(OverworldCreatures.POND);
    }

    /**
     * What the elder says of the story itself, and what comes of it: the first jobs done, he feels
     * the ground shake (told begins the day itself, once his record is written); the looters seen off, he tells what has
     * happened, and where the castle stands; both his tasks in a place by the town paid, it is laid to rest. Whether he
     * has a task to give (or remind of) now. A land with no hill for a castle (about one in 140) has none: there he
     * speaks of the places by the town alone.
     */
    private static boolean story(Game g, List<Quest> all, Quest asked, Quest next, List<String> said) {
        if (OverworldStory.act(g) == OverworldStory.QUIET) {
            if (asked != null || next != null && !uproar(next)) return true;
            // None of the quiet's jobs is left: the day itself, begun as this talk ends.
            said.add("\"Wait. Do you feel that? The ground...\"");
            return false;
        }
        OverworldCastle.Record castle = OverworldCastle.record(g.level);
        String hill = castle == null ? "" : corner(g, castle.x + 0.5f, castle.y + 0.5f);
        if (OverworldStory.act(g) == OverworldStory.SPLIT) {
            int step = OverworldStory.step(g.level), looters = OverworldStory.looting(g.level);
            if (step == OverworldStory.SHAKING) {
                said.add("\"Wait. Do you feel that? The ground...\"");
                return false;
            }
            if (step == OverworldStory.SPLIT_DONE) {
                said.add("\"The hills have split! Arm yourself!\"");
                return false;
            }
            if (looters > 0) {
                OverworldStory.heard();
                said.add("\"" + (looters >= OverworldStory.LOOTERS ? "Looters, in the town!" : looters == 1 ? "One of them is still about!" : "Two of them are still about!") + " Arm yourself and see them off, then come to me.\"");
                return false;
            }
            said.add("\"You saw them off. Good. I have never seen a day like it.\"");
            said.add("\"The ground split, and the old ways under the hills opened. Beasts came up out of them into the land, and while we hid, the looters carried the town's keepsakes down into the dark." + (castle == null ? "" : " And you saw more of it than any of us: out of the hill to the " + hill + " rose a castle. Look for its towers over the roofs.") + "\"");
            String places = number(OverworldStory.places(g.level));
            if (castle == null) said.add("\"The old tales tell of " + places + " places by the town that kept the dark shut in. Do what I ask of you in a place and bring home what was carried there, and it is laid to rest. Lay all " + places + " to rest, and the land may sleep again.\"");
            else said.add("\"The old tales tell of it. Four wards hold it shut, and they are bound to the " + places + " places by the town. Do what I ask of you in a place and bring home what was carried there, and it is laid to rest, and a ward breaks. Break them all, and we shall see who sits in that castle.\"");
            said.add("\"The townsfolk have put their own troubles on the board in the square, and each pays in what they make: blades, armour, potions and more. Choose the work that pays in what you need.\"");
            int had = g.player.inventorySize;
            OverworldStory.setAct(g, OverworldStory.UPROAR);
            if (g.player.inventorySize > had) {
                said.add("\"You will be carrying more than you came with. The saddler has sewn a pocket onto your pack, and will sew on another for each " + (castle == null ? "place you lay to rest" : "ward you break") + ".\"");
                said.add(OverworldStore.more(g.player, g.player.inventorySize - had));
            }
            said.add("\"And have a word with Bran the smith, " + (OverworldDeath.wakes(g.player) ? "by the fire" : "here in the square") + ". After today we shall all be wanting locks.\"");
        }
        if (OverworldStory.act(g) >= OverworldStory.UPROAR) for (String[] place : OverworldStory.toRest(g, all)) {
            int had = g.player.inventorySize, stage = OverworldStory.rested(g, place[0]);
            if (stage == 0) continue;
            String[] left = {"none is left", "one is left", "two are left", "three are left"}, places = {"", "One place is left.", "Two places are left.", "Three places are left."};
            said.add("\"" + place[1] + " is laid to rest. What you have slain there stays down now. " + (castle == null
                    ? (stage < OverworldStory.WARDS ? places[OverworldStory.WARDS - stage] : "That was the last of them. The town will sleep easier.") + "\""
                    : stage < OverworldStory.WARDS
                    ? "And a ward of the castle is broken: " + left[OverworldStory.WARDS - stage] + ".\""
                    : "That was the last of them, and the last ward is broken. The castle's gate is open, on the hill to the " + hill + ".\""));
            if (g.player.inventorySize > had) said.add(OverworldStore.more(g.player, g.player.inventorySize - had));
        }
        if (OverworldStory.act(g) < OverworldStory.CASTLE || OverworldStory.ended(g.player)) return true;
        if (castle == null) {
            // A land with no hill, so no castle and no lord: with them all at rest it is over.
            said.add("\"Listen. Do you hear? Nothing. The ground is still. The old tales had a castle in them, that would come up out of the hills if the ways were left open. None has, and now none will.\"");
            said.add("\"Look up. The sky is clearing. I had forgotten the colour of it.\"");
            OverworldStory.ending(g);
            return false;
        }
        castle(all, castle);
        for (Quest q : all) if (castle.key.equals(q.key) && q.state == 2) {
            said.add("\"Look up. The sky is clearing. I had forgotten the colour of it.\"");
            said.add("\"The castle stands empty, and it is ours now, and yours. " + (OverworldDeath.wakes(g.player) ? "There is a fire before its gate: rest by it when you like, and wake by it, should the worst happen."
                    : "Some of us have gone up to light its torches and keep it.") + "\"");
            OverworldStory.ending(g);
            return false;
        }
        return true;
    }

    /** "40 gold and a Steel shortsword": what a quest pays, as said. */
    static String pays(Quest q) {
        OverworldRewards.Reward r = q.reward();
        return OverworldRewards.withGold(q.reward, r == null ? "" : called(r, OverworldRewards.name(r)));
    }

    /** A reward as the elder says it: a bow's arrows named with it. */
    private static String called(OverworldRewards.Reward r, String name) {
        if (name.isEmpty()) return name;
        if (OverworldRewards.make(r) instanceof com.interrupt.dungeoneer.entities.items.Bow) return name + " with ten arrows";
        return name;
    }

    /** The first job paid in the elder's talk now going on, for told(). */
    private static Quest chorePaid;

    /** Pays a quest: its gold, and its item into the pack (at the player's feet if it is full). */
    static void pay(Player p, Quest q, List<String> said) {
        // What was gathered for him is handed over.
        if (OverworldBoard.GATHER.equals(q.type) || VISIT.equals(q.type)) OverworldBoard.take(p, q.what, q.need);
        if (OverworldWood.chore(q)) chorePaid = q;
        p.gold += q.reward;
        OverworldRewards.Reward r = q.reward();
        String given = r == null ? "" : OverworldRewards.give(p, r);
        said.add(handed(q, given.isEmpty() ? "" : called(r, given)));
    }

    /** How a quest is paid, as the player sees it: who sends what, and the gold counted out or a purse handed over. */
    private static String handed(Quest q, String things) {
        if (q.reward <= 0) return things.isEmpty() ? "The elder shakes your hand." : "You are given " + things + ".";
        if (things.isEmpty()) return (q.reward >= 40 ? "The elder hands you a purse: " : "The elder counts it into your hand: ") + q.reward + " gold.";
        int way = Math.abs(q.key.hashCode() + q.type.hashCode()) % 3;
        return way == 0 ? "You are given " + things + ", and " + q.reward + " gold with it."
                : way == 1 ? "The elder counts out " + q.reward + " gold, and gives you " + things + "."
                : "A purse of " + q.reward + " gold is put in your hand, and " + things + ".";
    }

    /** The place of a quest among those of its kind in the chain, so the same words don't come twice running. */
    private static int nth(List<Quest> all, Quest q) {
        int k = 0;
        for (Quest each : all) {
            if (each == q) return k;
            if (each.type.equals(q.type) && OverworldWood.chore(each) == OverworldWood.chore(q)) k++;
        }
        return k;
    }

    /** How the elder comes to the next task: from what it is, not the same words each time. */
    private static String lead(List<Quest> all, Quest q) {
        if (OverworldWood.chore(q)) {
            if (OverworldBoard.GATHER.equals(q.type)) return OverworldWood.LOG.equals(q.what) ? "Now that you have something with an edge, the smith could use you." : "The baker has been asking for a pair of legs younger than ours.";
            if (OverworldBoard.DELIVER.equals(q.type)) return "How do you feel about a long walk? There is somebody out there we ought not to forget.";
            if (CLEAR.equals(q.type)) return "You have steel in your hand and leather on your back. It is time you used them.";
            return "You have felt it, I know you have. The ground trembles, a little harder each time, and it is not thunder.";
        }
        String[] ways;
        if (OverworldCastle.key(q.key)) return "Sit down a moment. I have one thing left to ask, and it is the worst of them.";
        if (CLEAR.equals(q.type)) ways = new String[] {"We begin with what is closest to the town.", "You have a hand for this, and they are not the only ones that came up.", "One more nest of them, and folk can sleep with their windows open."};
        else if (KILL.equals(q.type)) ways = new String[] {"It is time to go to where they come from.", "The way down there is crawling again.", "I need somebody to thin them out before they find the road."};
        else if (DEEP.equals(q.type)) ways = new String[] {"I need eyes more than I need a blade this time.", "Nobody has a map of this one.", "This is a question, not a fight. Though I dare say you will find one."};
        else if (SLAY.equals(q.type)) ways = new String[] {"There is one down there the others are afraid of.", "Whet your blade before you go on this one.", "I would not ask this of anybody else."};
        else ways = new String[] {"Now I can speak of what was taken.", "While you are learning your way about down there, listen.", "There is something of ours I had given up on.", "I have had word of another of the keepsakes."};
        return ways[nth(all, q) % ways.length];
    }

    /** What the elder promises for a task: who pays for a first job and in what, and for the rest the pay itself, in words that change. */
    private static String promise(List<Quest> all, Quest q) {
        if (OverworldWood.chore(q)) {
            if (OverworldBoard.GATHER.equals(q.type)) return OverworldWood.LOG.equals(q.what) ? "Bran has no coin to spare, but he will make you a sword out of the first heat." : "There is a loaf in it for you, and I will look out something with an edge.";
            if (OverworldBoard.DELIVER.equals(q.type)) return "It is a long way, so there is " + q.reward + " gold in it, and Hesk has a coat of leather nobody is wearing.";
            if (CLEAR.equals(q.type)) return "Sabine draws her water there. She will see you right for potions.";
            return "I will pay " + q.reward + " gold to have it here before the ground shakes again, and Odo has a bow for whoever goes.";
        }
        String pays = pays(q);
        String[] ways = FETCH.equals(q.type) ? new String[] {"Bring it back and you shall have " + pays + ".", "It is worth " + pays + " to us.", "Whoever carries it home has earned " + pays + ".", "We have put by " + pays + " for the one who finds it."}
                : new String[] {"There is " + pays + " in it for you.", "I have put by " + pays + " for whoever manages it.", "Do it and you shall have " + pays + ".", "The town will pay for that: " + pays + "."};
        return ways[(nth(all, q) + (q.type.hashCode() & 3)) % ways.length];
    }

    /**
     * After the elder has spoken, for the first jobs: a parcel lost on the way is given again, what a job in hand
     * needs in the land is seen to, a blade is lent to a player left with none (OverworldKit.lend), and when the last of the jobs has just been paid the story is told so
     * (OverworldStory.choresDone), once his record is written.
     */
    static void told(Game g, List<Quest> all, List<String> said) {
        Quest paid = chorePaid;
        chorePaid = null;
        Quest asked = null;
        int left = 0;
        for (Quest q : all) {
            if (!OverworldWood.chore(q)) continue;
            if (q.state < 2) left++;
            if (q.state == 1) asked = q;
        }
        if (asked != null) {
            OverworldQuestWatch.Task held = OverworldQuestWatch.held(g.player);
            if (asked.same(held)) {
                String again = OverworldQuestWatch.seeTo(g, held);
                if (again != null) said.add(again);
            }
        }
        String lent = OverworldKit.lend(g.player, all);
        if (lent != null) said.add(lent);
        if (paid != null && left > 0) OverworldStory.jobPaid();
        if (paid != null && left == 0) {
            OverworldWood.done++;
            Main.log("the elder's first jobs are all paid: the story is told (OverworldStory.choresDone)");
            OverworldStory.choresDone(g);
        }
    }

    /**
     * What a quest of the elder's will pay besides gold, chosen as it is asked, for the player as they are then: the first
     * three lairs a blade, armour, and a wand with a potion (a starter's gifts, half again better at most); then whatever the player is
     * weakest in, at the reward level of the place (one more for a slaying or a keepsake, which may come enchanted). When
     * the player has better than the level gives, the gold is doubled instead.
     *
     * Not every one pays gold and a thing: the first two lairs pay a thing alone, a deep the same, and their gold goes on
     * the next task (passOn), so nothing is lost by it; a kill pays gold alone, twice as much.
     */
    static void offer(Player p, List<Quest> all, Quest q, long seed) {
        if (!q.item.isEmpty() || OverworldWood.chore(q)) return;   // a first job pays what it was written with (a visit, gold alone)
        Random dice = new Random(Dungeon.mix(seed, 76, all.indexOf(q) * 131 + q.key.hashCode()));
        boolean bigger = SLAY.equals(q.type) || FETCH.equals(q.type);
        int level = OverworldRewards.level(p, q.ring, bigger);
        OverworldRewards.Reward r;
        int clear = -1, k = 0;
        for (Quest each : all) {
            if (!CLEAR.equals(each.type) || OverworldWood.chore(each)) continue;
            if (each == q) clear = k;
            k++;
        }
        if (KILL.equals(q.type)) {
            q.reward *= 2;
            return;
        }
        if (clear == 0) r = OverworldRewards.forSlot(p, OverworldRewards.MELEE, Math.max(2, level), false, true, dice);
        else if (clear == 1) r = OverworldRewards.forSlot(p, "ARMOR", Math.max(2, level), false, true, dice);
        else if (clear == 2) {
            // The first magic the player is given, and something for the ways below.
            r = OverworldRewards.wand(p, 1, dice);
            r.also = OverworldRewards.Reward.read(OverworldRewards.of("potion:health", 1));
        } else r = OverworldRewards.forElder(p, level, bigger && level >= 3, false, dice);
        // A starter gift the player already has as good as: the gift goes to whatever they are weakest in.
        if (r == null) r = OverworldRewards.forElder(p, Math.max(clear >= 0 ? 2 : 1, level), false, clear >= 0, dice);
        if (r == null) {
            q.reward *= 2;
            q.item = "";
        } else {
            q.item = r.write();
            if (clear == 0 || clear == 1 || DEEP.equals(q.type)) passOn(all, q);
        }
    }

    /** A task's gold put on the next of the chain not asked yet, so this one pays a thing alone; kept where it is the last. */
    private static void passOn(List<Quest> all, Quest q) {
        for (int i = all.indexOf(q) + 1; i < all.size(); i++) {
            Quest next = all.get(i);
            if (next.state != 0 || OverworldWood.chore(next)) continue;
            next.reward += q.reward;
            q.reward = 0;
            return;
        }
    }

    /** The elder's word with a starter gift, as he hands it over. */
    private static String gift(List<Quest> all, Quest q) {
        if (OverworldWood.chore(q)) {
            if (OverworldBoard.GATHER.equals(q.type)) return OverworldWood.LOG.equals(q.what) ? "Bran the smith made this with the last of his charcoal. Put that old dagger away: this is a proper blade."
                    : "The baker sends a loaf. Food mends you slowly, so eat it after a fight and not in one. And have my old dagger. It is blunt, and no friend in a fight, but it will cut wood.";
            if (OverworldBoard.DELIVER.equals(q.type)) return "Hesk the armourer has left this for you. Put it on before you go near anything with teeth.";
            if (CLEAR.equals(q.type)) return "Sabine the apothecary sends these for your trouble. A potion mends you at once: keep them for when it goes badly.";
            if (VISIT.equals(q.type)) return "Odo the fletcher strung this for you. Take it. There are things abroad now that are better met at a distance.";
            return null;
        }
        int k = 0;
        for (Quest each : all) {
            if (!CLEAR.equals(each.type) || OverworldWood.chore(each)) continue;
            if (each == q) break;
            k++;
        }
        OverworldRewards.Reward r = q.reward();
        if (!CLEAR.equals(q.type) || r == null || k > 2) return null;
        if (r.name.startsWith("potion:")) return "Sabine the apothecary made these. Keep them for when it goes badly.";
        Item it = OverworldRewards.make(r);
        String slot = OverworldRewards.slotOf(it);
        if (OverworldRewards.MELEE.equals(slot)) return "Take this. It is a better blade than the one you carry.";
        if (OverworldRewards.RANGED.equals(slot)) return "Take this bow. Better to meet them at a distance.";
        if (OverworldRewards.WAND.equals(slot)) return "Old Quill the hedge-mage made this, and Sabine sends a potion with it. A wand holds only so much: do not waste it on what a blade will do for.";
        if (!slot.isEmpty()) return "Wear this. The beasts bite harder further out.";
        return "Take this. You will need it.";
    }

    private static float townX() {
        Trigger elder = elder(Game.instance.level);
        return elder == null ? Game.instance.player.x : elder.x;
    }

    private static float townY() {
        Trigger elder = elder(Game.instance.level);
        return elder == null ? Game.instance.player.y : elder.y;
    }

    /** Why the elder asks for a task, beyond the asking. */
    static String reason(Quest q) {
        if (OverworldBoard.GATHER.equals(q.type)) return OverworldWood.LOG.equals(q.what) ? "The smith's forge is cold for want of charcoal. Any blade will fell a tree, if you keep at it. Pick up what it leaves."
                : "The baker wants them for the feast day. They lie in the grass under the trees. Pick them up as you find them.";
        if (OverworldBoard.DELIVER.equals(q.type)) return OverworldTrail.directions(Game.instance.level, townX(), townY()) + " They are no friend of company, but they will not turn away what the town sends.";
        if (VISIT.equals(q.type)) return "My grandmother said it tells what is under that hill, and how it is kept quiet. Nobody has read it since. I am too old for the climb. It lies before a lone stone, a little short of the others.";
        if (CLEAR.equals(q.type)) {
            String name = what(q.what);
            if ("SPIDER".equals(name)) return "They take the sheep from the high fields, and the shepherds will not go up.";
            if (name.endsWith("BAT")) return "They come down on the town at dusk. Two children were bitten last week.";
            if (name.contains("SLIME")) return "They foul the water where the town draws it.";
            if (name.contains("WORM")) return "They burrow under the fields and the crops fall in.";
            if (name.contains("EYE")) return "Folk who meet their gaze go strange for days.";
            return "Nobody will go that way while they are there.";
        }
        if (KILL.equals(q.type)) return behind(q.key, "They come up the old way at night and prowl the fields. Fewer of them, fewer come up.",
                "Left to themselves they will fill the place, and then they will want another.",
                "They have been heard at the mouth of it after dark. I would not have them come any further.",
                "Whoever goes for the keepsakes has to get past them first.");
        if (DEEP.equals(q.type)) return behind(q.key, "Nobody living has seen the bottom. If the keepsakes went further down, I must know how far.",
                "The old people never wrote down where it ends, and I do not like a thing that has no end.",
                "Drop a stone in it and you will not hear it land. I must know what is down there.",
                "It was dug for something, and at the bottom you may see what.");
        if (SLAY.equals(q.type) && OverworldCastle.key(q.key)) return "He was a king here once, the tales say, and would not lie down. While he sits there the sky stays dark, and his dead walk. Rest first, and go in with all you have.";
        if (SLAY.equals(q.type)) return "While it lives, nothing that goes down comes back. Kill it and the way is open.";
        return null;
    }

    /** Of four sayings, the one for the kind of place a travel path leads to (one of the game's, a maze, a pit, the deep halls): the four by the town are one of each, so none is heard twice of them. */
    private static String behind(String key, String game, String maze, String pit, String halls) {
        return key.contains(Settings.MAZE) ? maze : key.contains(Settings.PIT) ? pit : key.contains(Settings.DUNGEON) ? halls : game;
    }

    /** What the elder says of a keepsake brought home. */
    private static String home(int thing) {
        String[] words = {
            "It will hang at the gate again tonight.",
            "Father Aldo will weep, I think.",
            "Now we can see where the old ways run.",
            "Back in the stone it goes. Feel how it warms.",
            "And the seal whole. Good.",
            "The town's purse. The smith will be paid, and you with him.",
        };
        return thing >= 0 && thing < words.length ? words[thing] : "";
    }

    private static long seedOf(Game g) {
        return Layout.now != null ? Layout.now.seed : 0L;
    }

    /** What the elder asks: "Kill 4 skeletons in The Old Cellars, to the south-east." */
    static String ask(Game g, Quest q) {
        if (OverworldBoard.GATHER.equals(q.type)) {
            int[] c = OverworldBoard.groundAt(q.key);
            String way = c == null ? "" : " " + wayTo(g, c[0] + 0.5f, c[1] + 0.5f);
            if (OverworldWood.LOG.equals(q.what)) return "There is a woodlot just outside the town," + way.replace(" of the town", "") + ". Fell its trees, and bring me " + q.need + " logs.";
            return capital(OverworldBoard.plural(q.what, 2)) + " grow in the wood" + way + ". Bring me " + q.need + ".";
        }
        if (OverworldBoard.DELIVER.equals(q.type)) {
            OverworldBoard.Record r = OverworldBoard.record(g.level);
            String[] h = r == null ? null : r.hermit;
            return "Take this " + q.what.toLowerCase(Locale.ROOT) + " to the hermit" + (h == null ? "." : ", who lives by a campfire in " + h[2] + " " + wayTo(g, Main.number(h[0], 0) + 0.5f, Main.number(h[1], 0) + 0.5f) + ".");
        }
        if (VISIT.equals(q.type)) {
            float[] at = OverworldWood.visitAt(g.level, q.key);
            return "Fetch me the tablet that lies by " + OverworldWood.visitName(g.level, q.key) + (at == null ? "" : ", " + wayTo(g, at[0], at[1])) + ".";
        }
        String place = where(g, q.key);
        if (KILL.equals(q.type)) return "Kill " + q.need + " " + kindName(q.what, q.need) + " in " + place + ".";
        if (CLEAR.equals(q.type) && OverworldWood.chore(q)) {
            Object[] pond = OverworldCreatures.where(q.key);
            // (With no corner of the town level enough for it, the pond is a little way out: OverworldWood.pond.)
            Trigger elder = elder(g.level);
            if (pond != null && elder != null && Math.max(Math.abs((Integer) pond[0] - elder.x), Math.abs((Integer) pond[1] - elder.y)) > 17)
                return capital(kindName(q.what, 2)) + " have got into the pond outside the town, " + wayTo(g, (Integer) pond[0] + 0.5f, (Integer) pond[1] + 0.5f).replace(" of the town", "") + ". Kill all " + q.need + " of them.";
            return capital(kindName(q.what, 2)) + " have got into the pond" + (pond == null ? "" : " at the " + corner(g, (Integer) pond[0] + 0.5f, (Integer) pond[1] + 0.5f) + " corner of the town") + ". Kill all " + q.need + " of them.";
        }
        if (CLEAR.equals(q.type)) {
            String name = what(q.what);
            String home = "SPIDER".equals(name) ? "nest" : name.endsWith("BAT") ? "roost" : "lair";
            return capital(kindName(q.what, 2)) + " have made a " + home + " " + place + ". Kill all " + q.need + " of them.";
        }
        if (DEEP.equals(q.type)) return "Go down to the bottom of " + place + ", its " + ordinal(q.need) + " floor, and come back to tell me what is there.";
        if (SLAY.equals(q.type) && OverworldCastle.key(q.key)) return "One thing is left. The castle has a lord, " + number(floorsOf(q.key) - 1) + " floors up from its gate, and what came up out of the ground came at his word. Go into " + place + ", and slay him.";
        if (SLAY.equals(q.type)) return "Something guards the bottom of " + place + ". Slay it, and come back.";
        int thing = thingOf(q.key);
        return "Bring back the " + (thing < 0 ? "thing" : THINGS[thing][0]) + " from " + place + ". It lies at the far end.";
    }

    /** How far the task in hand has gone, in the elder's words. */
    static String progress(Quest q, OverworldQuestWatch.Task t) {
        int c = t == null ? 0 : t.count;
        if (OverworldBoard.GATHER.equals(q.type)) return c == 0 ? "You have brought none yet." : "You have " + c + " of " + q.need + ".";
        if (OverworldBoard.DELIVER.equals(q.type)) return "The hermit has not had it yet.";
        if (VISIT.equals(q.type)) return "You have not brought it yet.";
        if (KILL.equals(q.type) || CLEAR.equals(q.type)) return c == 0 ? "You have killed none of them yet." : "You have killed " + c + " of them; " + (q.need - c) + " to go.";
        if (DEEP.equals(q.type)) return c <= 1 ? "You have not gone below the first floor yet." : "You have been down to the " + ordinal(c) + " floor.";
        return OverworldCastle.key(q.key) ? "Its lord sits there still." : "It still lives.";
    }

    private static String thanks(Quest q) {
        if (OverworldCastle.key(q.key)) return "You went up through all his dead, and slew him? Let me sit down. It is over, then.";
        if (OverworldBoard.GATHER.equals(q.type)) return OverworldWood.LOG.equals(q.what) ? capital(number(q.need)) + " good logs. Bran's forge will burn tonight."
                : capital(number(q.need)) + " " + OverworldBoard.plural(q.what, q.need) + ", and not a worm in them. The baker will be glad.";
        if (OverworldBoard.DELIVER.equals(q.type)) return "So the hermit still keeps that fire. Good. Now you know the way, and how far the land goes.";
        if (VISIT.equals(q.type)) return OverworldBoard.count(Game.instance.player, q.what) > 0 ? "You have it. Give it here. 'While this stone lies, the hill sleeps.' Then I have done this. I sent you to lift it." : "You lifted it, and left it lying? No matter. We felt it here. I sent you to do it, so it is my doing and not yours.";
        if (KILL.equals(q.type)) return capital(number(q.need)) + " " + kindName(q.what, q.need) + " fewer. Well done.";
        if (CLEAR.equals(q.type)) {
            Object[] w = OverworldCreatures.where(q.key);
            return "The " + kindName(q.what, 2) + " are gone from " + (w == null ? "there" : (String) w[2]) + ". Well done.";
        }
        if (DEEP.equals(q.type)) return "So that is what lies at the bottom. Now I know.";
        return "The guardian is dead? Then the bottom of that place is open to us again.";
    }

    /**
     * A kind of monster for a kill: one of the game's of THEME, from the travel path (so the same in every game of this
     * seed), as "THEME:ID" (the game's name for it, which the player never sees).
     */
    static String chooseKind(Quest q) {
        List<String> kinds = kinds();
        if (kinds.isEmpty()) return "";
        return THEME + ":" + kinds.get(new Random(q.key.hashCode() * 31L + q.ring).nextInt(kinds.size()));
    }

    /**
     * The kinds a kill may be asked for: the game's monsters of THEME, one of each plain name, but for bosses and things
     * that never move (a mod's bear trap is a monster to the game, but no beast to hunt).
     */
    static List<String> kinds() {
        List<String> out = new ArrayList<String>(), plain = new ArrayList<String>();
        MonsterManager mm = Game.GetMonsterManager();
        if (mm == null || mm.monsters == null || mm.monsters.get(THEME) == null) return out;
        List<String> bosses = bossNames();
        for (Monster m : mm.monsters.get(THEME)) {
            if (m.name == null || m.name.isEmpty() || bosses.contains(m.name) || plain.contains(plain(m.name)) || m.speed <= 0) continue;
            out.add(m.name);
            plain.add(plain(m.name));
        }
        return out;
    }

    /** The game's names for its monsters are ids ("THIEF2", "DRUIDETTE"); what the player would call them, which a kill counts by. */
    private static final String[][] PLAIN = {{"DRUIDETTE", "druid"}, {"SKELETON", "skeleton"}, {"SPIDER", "spider"}, {"EYE", "floating eye"}};

    /** "THEME:NAME" to NAME. */
    static String what(String what) {
        return what == null ? "" : what.substring(what.indexOf(':') + 1);
    }

    static String plain(String id) {
        if (id == null) return "";
        for (String[] p : PLAIN) if (p[0].equalsIgnoreCase(id)) return p[1];
        return id.replaceAll("[0-9_]+", " ").trim().toLowerCase(Locale.ROOT);
    }

    static List<String> bossNames() {
        List<String> out = new ArrayList<String>();
        MonsterManager mm = Game.GetMonsterManager();
        Array<Monster> bosses = mm == null || mm.monsters == null ? null : mm.monsters.get("BOSS");
        if (bosses != null) for (Monster m : bosses) if (m.name != null) out.add(m.name);
        return out;
    }

    /** Whether each "THEME:NAME" asked about is still among the game's monsters, for the manager it was asked of. */
    private static final java.util.Map<String, Boolean> there = new java.util.HashMap<String, Boolean>();
    private static MonsterManager thereOf;

    /**
     * Whether a kill's kind is gone from the game: named, with its theme, and no longer among the game's monsters (a mod
     * that had it switched off since the task was taken). Such a kill takes any monster instead, and says so.
     */
    static boolean gone(String what) {
        int colon = what == null ? -1 : what.indexOf(':');
        if (colon <= 0 || colon == what.length() - 1) return false;
        MonsterManager mm = Game.GetMonsterManager();
        if (mm == null || mm.monsters == null) return false;
        if (thereOf != mm) {
            there.clear();
            thereOf = mm;
        }
        Boolean known = there.get(what);
        if (known == null) {
            Array<Monster> list = mm.monsters.get(what.substring(0, colon));
            String name = what.substring(colon + 1);
            known = false;
            for (int i = 0; list != null && i < list.size; i++) if (name.equalsIgnoreCase(list.get(i).name)) known = true;
            there.put(what, known);
        }
        return !known;
    }

    /** "THEME:Name" to "skeletons" (or "skeleton" for one); "" (or a kind gone from the game) is any monster. */
    static String kindName(String what, int n) {
        return named(what == null || gone(what) ? "" : what, n);
    }

    /** "THEME:Name" to "skeletons" (or "skeleton" for one), whether or not the kind is still in the game. */
    static String named(String what, int n) {
        String name = what == null ? "" : what.substring(what.indexOf(':') + 1);
        if (name.isEmpty()) return n == 1 ? "monster" : "monsters";
        name = plain(name);
        if (n == 1) return name;
        if (name.endsWith("man")) return name.substring(0, name.length() - 3) + "men";
        if (name.endsWith("s") || name.endsWith("x") || name.endsWith("ch") || name.endsWith("sh")) return name + "es";
        if (name.endsWith("y") && name.length() > 1 && "aeiou".indexOf(name.charAt(name.length() - 2)) < 0) return name.substring(0, name.length() - 1) + "ies";
        if (name.endsWith("f")) return name.substring(0, name.length() - 1) + "ves";
        return name + "s";
    }

    static String ordinal(int n) {
        String[] words = {"zeroth", "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth"};
        return n >= 0 && n < words.length ? words[n] : n + "th";
    }

    private static String number(int n) {
        String[] words = {"no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};
        return n >= 0 && n < words.length ? words[n] : String.valueOf(n);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static Item carried(Player p, int thing) {
        for (int i = 0; i < p.inventory.size; i++) {
            Item it = p.inventory.get(i);
            if (it != null && !(it instanceof QuestItem) && THINGS[thing][0].equals(it.name)) return it;
        }
        return null;
    }

    /** "The Sunken Maze, to the north-east": the entrance's name, and the way to it from the town (just the name away from the outdoor level). */
    static String where(Game g, String key) {
        Object[] lair = OverworldCreatures.where(key);
        if (lair != null) {
            Trigger elder = elder(g.level);
            float dx = (Integer) lair[0] + 0.5f - (elder == null ? g.player.x : elder.x), dy = (Integer) lair[1] + 0.5f - (elder == null ? g.player.y : elder.y);
            String place = (String) lair[2];
            String at = place.endsWith("shore") || place.endsWith("hills") || place.endsWith("heights") ? "on " : place.endsWith("crags") ? "among " : place.startsWith("the old") ? "at " : "in ";
            return at + place + " to the " + way(dx, dy) + " of the town";
        }
        for (TriggeredWarp w : Overworld.warps(g.level)) {
            if (!key.equals(w.travelPath)) continue;
            Trigger elder = elder(g.level);
            float dx = w.x - (elder == null ? g.player.x : elder.x), dy = w.y - (elder == null ? g.player.y : elder.y);
            return w.levelName + ", to the " + way(dx, dy);
        }
        if (key.equals(g.player.getCurrentTravelKey()) && g.level != null && g.level.levelName != null) return g.level.levelName.startsWith("Custom Game") ? "this place" : g.level.levelName;
        return "the dark";
    }

    /** "to the north-east of the town": the way to a place from the elder. */
    static String wayTo(Game g, float x, float y) {
        return "to the " + corner(g, x, y) + " of the town";
    }

    private static String corner(Game g, float x, float y) {
        Trigger elder = elder(g.level);
        return way(x - (elder == null ? g.player.x : elder.x), y - (elder == null ? g.player.y : elder.y));
    }

    /** The way from the town, in the words of the map (north at the top, at -y). */
    static String way(float dx, float dy) {
        String[] ways = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};
        return ways[(int) Math.round(Math.atan2(dy, dx) / (Math.PI / 4)) & 7];
    }

    // ---- behind an entrance

    /**
     * A level behind an entrance has been made or loaded: the first time, its thing is put at its far end (in place of the
     * orb, if it has one), and the level marked. Returns what was done, for the log.
     */
    static String arrived(Game g, Level level) {
        String key = g.player == null ? null : g.player.getCurrentTravelKey();
        if (OverworldCastle.key(key)) return OverworldCastle.arrived(level);
        int thing = thingOf(key);
        if (thing < 0 || level == null) return null;
        for (Array<Entity> list : Dungeon.lists(level)) for (Entity e : list) if (e instanceof Trigger && MARK.equals(e.id)) return null;
        float x = -1f, y = -1f, z = 0f;
        int orbs = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (!(e instanceof QuestItem)) continue;
                if (orbs++ == 0) {
                    x = e.x;
                    y = e.y;
                    z = e.z;
                }
                e.isActive = false;
                list.removeIndex(i);
            }
        }
        String how = "where the orb was";
        if (orbs == 0) {
            int[] far = farthest(level, g.player.x, g.player.y);
            if (far == null) return "nowhere to put the " + THINGS[thing][0];
            x = far[0] + 0.5f;
            y = far[1] + 0.5f;
            z = level.getTile(far[0], far[1]).getFloorHeight(x, y) + 0.5f;
            how = "at the farthest square walked to from the way in";
        }
        level.SpawnEntity(make(thing, x, y, z));
        Trigger mark = new Trigger();
        mark.id = MARK;
        mark.triggersId = null;
        mark.hidden = true;
        mark.isSolid = false;
        mark.collision.set(0.01f, 0.01f, 0.01f);
        mark.x = x;
        mark.y = y;
        mark.z = z - 50f;   // out of anyone's way
        level.SpawnEntity(mark);
        String said = String.format(Locale.ROOT, "the %s put %s (%.1f, %.1f)", THINGS[thing][0], how, x, y);
        Main.log("behind an entrance: " + said);
        return said;
    }

    static Item make(int thing, float x, float y, float z) {
        Item it = new Item(x, y, Main.number(THINGS[thing][1], 78), Item.ItemType.junk, THINGS[thing][0]);
        it.description = THINGS[thing][2];
        it.cost = 0;
        it.z = z;
        return it;
    }

    /**
     * The square farthest on foot from (x, y), there and back, round what is solid and through no locked door
     * (OverworldReach). In a place with next to nowhere to go so, by squares alone, down any drop; and that square itself
     * if there is nowhere to go at all. (A few of the game's places have a drop near the door with no way back up.)
     */
    static int[] farthest(Level level, float fx, float fy) {
        int[] far = new OverworldReach(level, fx, fy, true, true).farthest();
        if (far != null && far[2] >= 10) return new int[] {far[0], far[1]};
        Main.log("the farthest square: " + (far == null ? "none" : "only " + far[2] + " squares' walk off") + " by a walk there and back, so by squares alone");
        int w = level.width, h = level.height, start = (int) Math.floor(fx) + (int) Math.floor(fy) * w;
        int[] dist = new int[w * h];
        Arrays.fill(dist, -1);
        if (start < 0 || start >= dist.length) return null;
        ArrayDeque<Integer> open = new ArrayDeque<Integer>();
        dist[start] = 0;
        open.add(start);
        int best = start;
        int[] dx = {1, -1, 0, 0}, dy = {0, 0, 1, -1};
        while (!open.isEmpty()) {
            int i = open.poll(), x = i % w, y = i / w;
            Tile here = level.getTileOrNull(x, y);
            if (here == null) continue;
            float hh = here.getFloorHeight(x + 0.5f, y + 0.5f);
            for (int k = 0; k < 4; k++) {
                int nx = x + dx[k], ny = y + dy[k];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h || dist[nx + ny * w] >= 0) continue;
                Tile t = level.getTileOrNull(nx, ny);
                if (t == null || t.blockMotion || t.renderSolid || t.IsSolid() || t.data != null && t.data.isWater) continue;
                float th = t.getFloorHeight(nx + 0.5f, ny + 0.5f);
                if (th - hh > 0.6f || t.getCeilHeight(nx + 0.5f, ny + 0.5f) - th < 0.7f) continue;
                dist[nx + ny * w] = dist[i] + 1;
                open.add(nx + ny * w);
                if (dist[nx + ny * w] > dist[best] && t.CanSpawnHere()) best = nx + ny * w;
            }
        }
        return new int[] {best % w, best / w};   // with nowhere to walk to, where they stand: never nowhere, or what is asked for could not be found
    }

    // ---- the dev requests

    /** /quests: the elder's chain (outdoors), the task in hand and how far it has gone, what the player carries, the gold. Answered anywhere. */
    static String info(Game g) {
        StringBuilder out = new StringBuilder("{");
        Trigger elder = elder(g.level);
        out.append("\"elder\":").append(elder == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f]", elder.x, elder.y));
        out.append(",\"quests\":[");
        int n = 0;
        if (elder != null) for (Quest q : read(elder)) {
            int t = thingOf(q.key);
            out.append(n++ > 0 ? "," : "").append("{\"type\":").append(DevServer.quote(q.type)).append(",\"key\":").append(DevServer.quote(q.key)).append(",\"ring\":").append(q.ring)
                    .append(",\"state\":").append(q.state).append(",\"need\":").append(q.need).append(",\"reward\":").append(q.reward).append(",\"what\":").append(DevServer.quote(q.what))
                    .append(",\"item\":").append(DevServer.quote(q.reward() == null ? "" : OverworldRewards.name(q.reward()))).append(",\"thing\":").append(DevServer.quote(t < 0 ? "" : THINGS[t][0])).append(",\"asked\":").append(DevServer.quote(ask(g, q))).append('}');
        }
        out.append("],\"held\":").append(OverworldQuestWatch.heldJson(g.player));
        out.append(",\"carried\":[");
        n = 0;
        for (int i = 0; i < g.player.inventory.size; i++) {
            Item it = g.player.inventory.get(i);
            for (String[] t : THINGS) if (it != null && t[0].equals(it.name)) out.append(n++ > 0 ? "," : "").append(DevServer.quote(it.name));
        }
        // The whole pack, and how many of its places are free.
        out.append("],\"pack\":[");
        int free = 0;
        n = 0;
        for (int i = 0; i < g.player.inventory.size; i++) {
            Item it = g.player.inventory.get(i);
            if (it == null) free++;
            else out.append(n++ > 0 ? "," : "").append(DevServer.quote(it.name));
        }
        out.append("],\"packFree\":").append(free + Math.max(0, g.player.inventorySize - g.player.inventory.size));
        int lying = 0, marked = 0;
        for (Array<Entity> list : Dungeon.lists(g.level)) for (Entity e : list) {
            if (e instanceof Item && !(e instanceof QuestItem)) for (String[] t : THINGS) if (t[0].equals(((Item) e).name)) lying++;
            if (e instanceof Trigger && MARK.equals(e.id)) marked++;
        }
        out.append(",\"lying\":").append(lying).append(",\"marked\":").append(marked).append(",\"gold\":").append(g.player.gold)
                .append(",\"talks\":").append(talks).append(",\"handedIn\":").append(handedIn).append(",\"lastSaid\":").append(DevServer.quote(lastSaid));
        out.append(",\"watch\":").append(OverworldQuestWatch.watchJson(g));
        out.append(",\"kinds\":[");
        n = 0;
        for (String k : kinds()) out.append(n++ > 0 ? "," : "").append(DevServer.quote(k));
        out.append("],\"bosses\":[");
        n = 0;
        for (String k : bossNames()) out.append(n++ > 0 ? "," : "").append(DevServer.quote(k));
        // The entrances' warps here and their state (a warp fires only while waiting), for a test whose entrance did nothing.
        out.append("],\"warps\":[");
        n = 0;
        for (TriggeredWarp w : Overworld.warps(g.level)) {
            out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"key\":%s,\"status\":\"%s\",\"during\":\"%s\",\"active\":%b,\"distance\":%.1f}", DevServer.quote(w.travelPath),
                    w.getTriggerStatus(), w.triggersDuring, w.isActive, Math.hypot(w.x - g.player.x, w.y - g.player.y)));
        }
        out.append("],\"holdingOrb\":").append(g.player.isHoldingOrb);
        return out.append('}').toString();
    }

    /** /talk: speaks to the elder as the player's use of them does. */
    static String talkNow(Game g) {
        Trigger elder = elder(g.level);
        if (elder == null) return "{\"error\":\"no elder here\"}";
        int before = g.player.gold;
        OverworldRewards.given.clear();
        List<String> said = talk(g, elder);
        return "{\"said\":" + DevServer.quote(String.join(" ", said)) + ",\"paid\":" + (g.player.gold - before) + ",\"gold\":" + g.player.gold + ",\"given\":" + DevServer.list(OverworldRewards.given)
                + ",\"held\":" + OverworldQuestWatch.heldJson(g.player) + "}";
    }

    /** /takething: the thing lying in this level put in the player's pack (as picking it up does). */
    static String takeThing(Game g) {
        for (Array<Entity> list : Dungeon.lists(g.level)) {
            for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (!(e instanceof Item) || e instanceof QuestItem) continue;
                for (String[] t : THINGS) {
                    if (!t[0].equals(((Item) e).name)) continue;
                    if (!g.player.addToInventory((Item) e)) return "{\"error\":\"no room in the pack\"}";
                    e.isActive = false;
                    list.removeIndex(i);
                    return "{\"taken\":" + DevServer.quote(t[0]) + String.format(Locale.ROOT, ",\"at\":[%.1f,%.1f]}", e.x, e.y);
                }
            }
        }
        return "{\"error\":\"nothing to fetch lies here\"}";
    }
}
