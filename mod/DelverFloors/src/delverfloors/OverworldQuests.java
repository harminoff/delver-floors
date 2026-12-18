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
 *   fetch  bring back the thing carried off into a named place (the first quests of this trial, kept as the biggest)
 *
 * The chain begins outdoors: the three lairs of creatures nearest the town on foot (of different kinds where it can), to
 * be cleared, nearest first. Then every entrance has one small task (the nearest always a kill; the other three a kill, a deep and a slay in an order from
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
    static final String KILL = "kill", DEEP = "deep", SLAY = "slay", FETCH = "fetch", CLEAR = "clear";
    /** The things to fetch: name, picture in the game's items, what it says of itself. */
    static final String[][] THINGS = {
        {"Elder's Lantern", "78", "An old brass lantern. The elder wants it back."},
        {"Silver Candlestick", "98", "From the town's chapel, before it fell."},
        {"Faded Map", "61", "A map of the land, older than the town."},
        {"Blue Gem", "101", "Cold to the touch. The elder knows its worth."},
        {"Sealed Scroll", "72", "The seal is the town's. It has not been opened."},
        {"Iron Strongbox", "57", "Heavy, and something shifts inside."},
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

        String write() {
            return type + '|' + key + '|' + ring + '|' + state + '|' + need + '|' + reward + '|' + what;
        }

        static Quest read(String text) {
            String[] p = text.split("\\|", -1);
            Quest q = new Quest();
            if (p.length == 3) {
                // Written before the small tasks (2026-12-17): fetches only, "key|ring|state".
                q.key = p[0];
                q.ring = Main.number(p[1], 0);
                q.state = Main.number(p[2], 0);
                q.reward = REWARD[Math.max(0, Math.min(REWARD.length - 1, q.ring))];
                return q;
            }
            if (p.length != 7) return null;
            q.type = p[0];
            q.key = p[1];
            q.ring = Main.number(p[2], 0);
            q.state = Main.number(p[3], 0);
            q.need = Main.number(p[4], 1);
            q.reward = Main.number(p[5], 0);
            q.what = p[6];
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
        List<Overworld.Entrance> byRing = new ArrayList<Overworld.Entrance>(o.entrances);
        byRing.sort((a, b) -> Integer.compare(a.ring, b.ring));
        // The small tasks of the entrances past the first: a kill, a deep and a slay, in an order from the seed.
        List<String> small = new ArrayList<String>(Arrays.asList(KILL, DEEP, SLAY));
        java.util.Collections.shuffle(small, new Random(Dungeon.mix(o.seed, 75, 0)));
        List<Quest> all = new ArrayList<Quest>();
        List<Float> order = new ArrayList<Float>();
        // First the lairs nearest the town, cleared outdoors: three, of different kinds where there are.
        if (o.creatures != null) {
            List<OverworldCreatures.Lair> near = new ArrayList<OverworldCreatures.Lair>(o.creatures.lairs);
            near.sort((a, b) -> Float.compare(a.walk, b.walk));
            List<OverworldCreatures.Lair> chosen = new ArrayList<OverworldCreatures.Lair>();
            for (int pass = 0; pass < 2; pass++) for (OverworldCreatures.Lair lair : near) {
                if (chosen.size() >= 3 || chosen.contains(lair)) continue;
                boolean sameKind = false;
                for (OverworldCreatures.Lair c : chosen) sameKind |= c.kind == lair.kind;
                if (pass == 0 && sameKind) continue;
                chosen.add(lair);
            }
            chosen.sort((a, b) -> Float.compare(a.walk, b.walk));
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
        boolean old = false;
        for (String part : elder.triggerValue.split(";")) {
            Quest q = Quest.read(part);
            if (q == null) continue;
            old |= part.split("\\|", -1).length == 3;
            out.add(q);
        }
        if (old) out.sort((a, b) -> Integer.compare(a.ring, b.ring));
        return out;
    }

    private static void write(Trigger elder, List<Quest> all) {
        StringBuilder out = new StringBuilder();
        for (Quest q : all) out.append(out.length() > 0 ? ";" : "").append(q.write());
        elder.triggerValue = out.toString();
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
     * reminds the player of it if not, and otherwise asks the next of the chain.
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
            p.gold += q.reward;
            boolean early = q.state == 0;
            q.state = 2;
            handedIn++;
            OverworldLog.done(p, OverworldQuestWatch.HELD, q);
            if (q.same(held)) held = OverworldQuestWatch.drop(p);
            said.add("\"The " + THINGS[thing][0] + "! " + (early ? "I had not even asked you for it yet." : "You found it.") + "\"");
            said.add("The elder gives you " + q.reward + " gold.");
            Main.log("outdoors: the " + THINGS[thing][0] + " brought back to the elder, " + q.reward + " gold; the player's gold is now " + p.gold);
        }
        Quest asked = null, next = null;
        for (Quest q : all) {
            if (q.state == 1 && asked == null) asked = q;
            if (q.state == 0 && next == null) next = q;
        }
        // The task in hand, if it is done, is paid for.
        if (asked != null && !FETCH.equals(asked.type)) {
            if (!asked.same(held)) held = OverworldQuestWatch.hold(p, asked);   // asked, but the player's record lost (a game saved before it was kept)
            if (held.done()) {
                p.gold += asked.reward;
                asked.state = 2;
                handedIn++;
                OverworldQuestWatch.drop(p);
                OverworldLog.done(p, OverworldQuestWatch.HELD, asked);
                said.add("\"" + thanks(asked) + "\"");
                said.add("The elder gives you " + asked.reward + " gold.");
                Main.log("outdoors: the elder's " + asked.type + " in " + asked.key + " done (" + held.count + " of " + asked.need + "), " + asked.reward + " gold; the player's gold is now " + p.gold);
                asked = null;
                for (Quest q : all) if (q.state == 0 && next == null) next = q;
            }
        }
        String hint = null;
        if (asked != null) {
            said.add("\"" + ask(g, asked) + "\"");
            hint = OverworldLog.given(p, OverworldQuestWatch.HELD, asked, ask(g, asked));
            if (!FETCH.equals(asked.type)) said.add("\"" + progress(asked, held) + "\"");
        } else if (next != null) {
            next.state = 1;
            if (KILL.equals(next.type) && next.what.isEmpty()) next.what = chooseKind(next);
            OverworldQuestWatch.Task given = OverworldQuestWatch.hold(p, next);
            // A lair already thinned before it was asked for: those dead are counted.
            if (CLEAR.equals(next.type)) OverworldQuestWatch.keep(p, given, Math.max(0, next.need - OverworldCreatures.living(g.level, next.key)));
            boolean first = true;
            for (Quest q : all) first &= q == next || q.state == 0;
            said.add(first ? "\"Traveller. The town has troubles, and few to help it. Start with something small.\"" : said.isEmpty() ? "\"I have something else for you.\"" : "\"There is more.\"");
            if (FETCH.equals(next.type)) {
                int thing = thingOf(next.key);
                said.add("\"The " + THINGS[thing][0] + " was carried into " + where(g, next.key) + ". " + THINGS[thing][2] + "\"");
                said.add("\"Bring it back and you shall have " + next.reward + " gold.\"");
            } else {
                said.add("\"" + ask(g, next) + "\"");
                said.add("\"Do it and you shall have " + next.reward + " gold.\"");
            }
            hint = OverworldLog.given(p, OverworldQuestWatch.HELD, next, FETCH.equals(next.type) ? "The " + THINGS[thingOf(next.key)][0] + " was carried into " + where(g, next.key) + ". " + THINGS[thingOf(next.key)][2] : ask(g, next));
        } else {
            said.add("\"You have done all I asked. The town is in your debt.\"");
        }
        if (hint != null) said.add(hint);
        write(elder, all);
        OverworldLog.elderSays(p, all);
        lastSaid = String.join(" ", said);
        Main.log("the elder: " + lastSaid);
        if (Main.PLAY) {
            try {
                Array<String> lines = new Array<String>();
                lines.add("The Elder");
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

    /** What the elder asks: "Kill 4 skeletons in The Old Cellars, to the south-east." */
    static String ask(Game g, Quest q) {
        String place = where(g, q.key);
        if (KILL.equals(q.type)) return "Kill " + q.need + " " + kindName(q.what, q.need) + " in " + place + ".";
        if (CLEAR.equals(q.type)) {
            String name = what(q.what);
            String home = "SPIDER".equals(name) ? "nest" : name.endsWith("BAT") ? "roost" : "lair";
            return capital(kindName(q.what, 2)) + " have made a " + home + " " + place + ". Kill all " + q.need + " of them.";
        }
        if (DEEP.equals(q.type)) return "Go down to the bottom of " + place + ", its " + ordinal(q.need) + " floor, and come back to tell me what is there.";
        if (SLAY.equals(q.type)) return "Something guards the bottom of " + place + ". Slay it, and come back.";
        int thing = thingOf(q.key);
        return "Bring back the " + (thing < 0 ? "thing" : THINGS[thing][0]) + " from " + place + ". It lies at the far end.";
    }

    /** How far the task in hand has gone, in the elder's words. */
    static String progress(Quest q, OverworldQuestWatch.Task t) {
        int c = t == null ? 0 : t.count;
        if (KILL.equals(q.type) || CLEAR.equals(q.type)) return c == 0 ? "You have killed none of them yet." : "You have killed " + c + " of them; " + (q.need - c) + " to go.";
        if (DEEP.equals(q.type)) return c <= 1 ? "You have not gone below the first floor yet." : "You have been down to the " + ordinal(c) + " floor.";
        return "It still lives.";
    }

    private static String thanks(Quest q) {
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

    /** The kinds a kill may be asked for: the game's monsters of THEME, one of each plain name, but for bosses. */
    static List<String> kinds() {
        List<String> out = new ArrayList<String>(), plain = new ArrayList<String>();
        MonsterManager mm = Game.GetMonsterManager();
        if (mm == null || mm.monsters == null || mm.monsters.get(THEME) == null) return out;
        List<String> bosses = bossNames();
        for (Monster m : mm.monsters.get(THEME)) {
            if (m.name == null || m.name.isEmpty() || bosses.contains(m.name) || plain.contains(plain(m.name))) continue;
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

    /** "THEME:Name" to "skeletons" (or "skeleton" for one); "" is any monster. */
    static String kindName(String what, int n) {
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

    /** The square farthest on foot from (x, y), over open, dry ground that a body can step up. */
    static int[] farthest(Level level, float fx, float fy) {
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
        return best == start ? null : new int[] {best % w, best / w};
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
                    .append(",\"thing\":").append(DevServer.quote(t < 0 ? "" : THINGS[t][0])).append(",\"asked\":").append(DevServer.quote(ask(g, q))).append('}');
        }
        out.append("],\"held\":").append(OverworldQuestWatch.heldJson(g.player));
        out.append(",\"carried\":[");
        n = 0;
        for (int i = 0; i < g.player.inventory.size; i++) {
            Item it = g.player.inventory.get(i);
            for (String[] t : THINGS) if (it != null && t[0].equals(it.name)) out.append(n++ > 0 ? "," : "").append(DevServer.quote(it.name));
        }
        int lying = 0, marked = 0;
        for (Array<Entity> list : Dungeon.lists(g.level)) for (Entity e : list) {
            if (e instanceof Item && !(e instanceof QuestItem)) for (String[] t : THINGS) if (t[0].equals(((Item) e).name)) lying++;
            if (e instanceof Trigger && MARK.equals(e.id)) marked++;
        }
        out.append("],\"lying\":").append(lying).append(",\"marked\":").append(marked).append(",\"gold\":").append(g.player.gold)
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
        List<String> said = talk(g, elder);
        return "{\"said\":" + DevServer.quote(String.join(" ", said)) + ",\"paid\":" + (g.player.gold - before) + ",\"gold\":" + g.player.gold + ",\"held\":" + OverworldQuestWatch.heldJson(g.player) + "}";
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
