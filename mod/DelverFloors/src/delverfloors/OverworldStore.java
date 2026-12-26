package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.Audio;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Armor;
import com.interrupt.dungeoneer.entities.items.ItemModification;
import com.interrupt.dungeoneer.entities.items.ItemStack;
import com.interrupt.dungeoneer.entities.items.Potion;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.entities.items.Sword;
import com.interrupt.dungeoneer.entities.items.Wand;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.overlays.MessageOverlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.ItemManager;
import com.interrupt.utils.JsonUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Room for what an Adventure's player finds, in two ways.
 *
 * The pack's places: one more is sewn on as the elder tells what must be done, and one for each of the castle's wards
 * that a place laid to rest breaks, so five by the time its gate opens (pockets). They are given to this player alone, by
 * the game's own way of making a pack bigger (Player.addInventorySlot), and never by its lasting upgrade, which would be
 * kept for every game played after this one.
 *
 * The strongbox: Bran the smith stands in the square, by the town's fire where the land has one and by the elder where it
 * has none. Once the looters have been through the town he offers to make the player a strongbox and stand it there, for
 * gold, once. After the ending a second stands before the castle's gate, by the fire there, for nothing, and opens on the same
 * things. What is in it is kept on the player (seenMessages, saved with them), a thing to a line, written as the pack a
 * fallen player leaves is (OverworldDeath): so a death leaves it be, and with One Life it goes with the save.
 *
 * A thing in the strongbox is not carried: no quest counts it until it is taken out. Whatever gives out things for a
 * quest asks here first (holds, count), so none is given twice.
 */
final class OverworldStore {
    /** The land's record of where the strongbox is to stand; the smith; the strongboxes (0 the square's, 1 the castle's); what those are made of. */
    static final String PLACE = "dfo-store", SMITH = "dfo-store-smith", BOX = "dfo-store-box-", PART = "dfo-store-part";
    /** On the player: what is stored, whether the square's is paid for, and how many places the pack has been given. */
    private static final String KEPT = "dfo-store-kept", BOUGHT = "dfo-store-bought", POCKETS = "dfo-store-pockets";
    /**
     * What the smith asks: more than a new player has as the ground splits (40 to begin with and 55 for the five jobs), and
     * less than they have with the elder's next two tasks paid (11 to 13 gold each), if they buy nothing.
     */
    static final int PRICE = 110;
    /** How many places the strongbox has: more than the pack at its biggest in the story (28), so all of one goes in at one stop. */
    static final int HOLDS = 30;

    private OverworldStore() {
    }

    // ------------------------------------------------------------------------------------------------ the pack's places

    /** The player's pack given places until it has had this many in all; how many were given now. */
    static int pockets(Player p, int want) {
        int had = Main.number(p.seenMessages.get(POCKETS), 0), given = 0;
        if (want <= had) return 0;
        for (int i = had; i < want; i++) if (p.canAddInventorySlot()) {
            while (p.inventory.size < p.inventorySize) p.inventory.add(null);
            p.addInventorySlot();
            given++;
        }
        p.seenMessages.put(POCKETS, String.valueOf(want));
        Main.log("the pack: " + given + " more, " + p.inventorySize + " places in all (" + want + " given in this Adventure)");
        return given;
    }

    /** "Your pack holds one thing more: 24 in all.", or "" for none given. */
    static String more(Player p, int given) {
        return given <= 0 ? "" : "Your pack holds " + things(given) + " more: " + p.inventorySize + " in all.";
    }

    private static String things(int n) {
        String[] words = {"nothing", "one thing", "two things", "three things", "four things", "five things"};
        return n < words.length ? words[n] : n + " things";
    }

    /** For the quest log's Story page: how much bigger the pack is, and where the strongbox stands. */
    static String page(Player p) {
        int given = Main.number(p.seenMessages.get(POCKETS), 0);
        String said = given <= 0 ? "" : " Your pack holds " + things(given) + " more than it did.";
        boolean castle = OverworldStory.ended(p) && !p.seenMessages.containsKey(OverworldStory.NO_CASTLE);
        if (bought(p)) said += " Your strongbox stands in the town's square" + (castle ? ", and another before the castle's gate with the same things in it." : ".");
        else if (castle) said += " A strongbox of yours stands before the castle's gate.";
        return said;
    }

    // ------------------------------------------------------------------------------------------------ what is stored

    /** What is in one place of the strongbox: the thing to look at, and all of it as text. */
    static final class Kept {
        Item item;
        String data = "";
    }

    private static String readFrom;
    private static List<Kept> readAs = new ArrayList<Kept>();

    /** What is stored: read, not to be changed. */
    static List<Kept> stored(Player p) {
        String text = p == null ? null : p.seenMessages.get(KEPT);
        if (text == null) return new ArrayList<Kept>();
        if (!text.equals(readFrom)) {
            List<Kept> out = new ArrayList<Kept>();
            for (String line : text.split("\n")) {
                if (line.isEmpty()) continue;
                Kept k = new Kept();
                k.data = line;
                k.item = copy(line);
                if (k.item != null) out.add(k);
            }
            readFrom = text;
            readAs = out;
        }
        return readAs;
    }

    private static void write(Player p, List<Kept> all) {
        StringBuilder out = new StringBuilder();
        for (Kept k : all) out.append(out.length() > 0 ? "\n" : "").append(k.data);
        if (all.isEmpty()) p.seenMessages.remove(KEPT);
        else p.seenMessages.put(KEPT, out.toString());
    }

    /** How many things of a name are stored: a stack counts as its count. */
    static int count(Player p, String name) {
        int n = 0;
        if (name != null) for (Kept k : stored(p)) if (name.equals(k.item.name)) n += k.item instanceof ItemStack ? ((ItemStack) k.item).count : 1;
        return n;
    }

    static boolean holds(Player p, String name) {
        return count(p, name) > 0;
    }

    /** Everything of a name taken out of the strongbox for good: a notice's parcel, as the notice is pinned back up. */
    static void remove(Player p, String name) {
        List<Kept> left = new ArrayList<Kept>();
        for (Kept k : stored(p)) if (!name.equals(k.item.name)) left.add(k);
        if (left.size() < stored(p).size()) write(p, left);
    }

    /** A thing as text, or null if what is read back would differ from it in anything. */
    private static String whole(Item it) {
        // What is carried goes nowhere; and a thing that came to rest at a speed of minus nothing read back as nothing, and was refused.
        it.xa = it.ya = it.za = 0f;
        String data = OverworldDeath.pack(it);
        if (data == null) return null;
        Item back = copy(data);
        String was = json(it), is = back == null ? "" : json(back);
        if (is.equals(was)) return data;
        int at = 0;
        while (at < was.length() && at < is.length() && was.charAt(at) == is.charAt(at)) at++;
        at = Math.max(0, at - 40);
        Main.log("the " + it.name + " would not come back as it is, so it stays out of the strongbox: " + was.substring(at, Math.min(was.length(), at + 90)).replaceAll("\\s+", " ") + " would be " + is.substring(at, Math.min(is.length(), at + 90)).replaceAll("\\s+", " "));
        return null;
    }

    /**
     * All of a thing as text, but for a missile's count to its next spark (the game deals that out by chance each time it
     * makes one, so two of the same wand differ in it), a blade's clocks, which run on for as long as it is in the hand, and
     * what is left of the speed it was picked up at, which goes as it is put in (whole). Nor where it lay when it was
     * picked up: the last figure of its height comes back otherwise from being written down, and a dagger read as another.
     */
    private static String json(Item it) {
        return JsonUtil.toJson(it, Item.class).replaceAll("\\s*\"?\\b(trailTimer|attackTimer|lastTickTime|xa|ya|za|x|y|z)\"?: ?[-+0-9.eE]+,?", "");
    }

    private static Item copy(String data) {
        try {
            return OverworldDeath.unpack(data);
        } catch (Throwable problem) {
            Main.log("a thing in the strongbox can't be read: " + problem);
            return null;
        }
    }

    /** What the last move came to, or the smith's last word: for the window and the dev request. */
    static String said = "";

    /** The thing in one of the pack's places put in the strongbox, all of it (a stack to one of its kind there). Whether it went. */
    static boolean put(Game g, int slot) {
        Player p = g.player;
        Item it = slot < 0 || slot >= p.inventory.size ? null : p.inventory.get(slot);
        if (it == null) return false;
        if (it instanceof QuestItem) {
            said = "The " + name(it) + " will not be locked away.";
            return false;
        }
        List<Kept> all = new ArrayList<Kept>(stored(p));
        int with = -1;
        for (int i = 0; i < all.size() && with < 0; i++) if (sameStack(all.get(i).item, it)) with = i;
        if (with < 0 && all.size() >= HOLDS) {
            said = "The strongbox is full.";
            return false;
        }
        Kept k = new Kept();
        k.item = with < 0 ? it : copy(all.get(with).data);
        if (with >= 0 && k.item != null) ((ItemStack) k.item).count += ((ItemStack) it).count;
        k.data = k.item == null ? null : whole(k.item);
        if (k.data == null) {
            said = "The " + name(it) + " will not go in.";
            return false;
        }
        if (with < 0) all.add(k);
        else all.set(with, k);
        write(p, all);
        p.removeFromInventory(it);
        moved(g);
        said = "In the strongbox: " + name(it) + ".";
        return true;
    }

    /** A stored thing taken out into the pack: to a stack of its kind there, or the first free place, the quick slots last. Whether it came. */
    static boolean take(Game g, int which) {
        Player p = g.player;
        List<Kept> all = new ArrayList<Kept>(stored(p));
        Item it = which < 0 || which >= all.size() ? null : copy(all.get(which).data);
        if (it == null) return false;
        while (p.inventory.size < p.inventorySize) p.inventory.add(null);
        ItemStack with = null;
        for (int i = 0; i < p.inventory.size && with == null; i++) if (sameStack(p.inventory.get(i), it)) with = (ItemStack) p.inventory.get(i);
        if (with != null) with.count += ((ItemStack) it).count;
        else if (!p.addToBackpack(it) && !p.addToInventory(it, false)) {
            said = "Your pack is full.";
            return false;
        }
        all.remove(which);
        write(p, all);
        p.resetInventoryDrawables();
        moved(g);
        said = "In your pack: " + name(it) + ".";
        return true;
    }

    private static boolean sameStack(Item a, Item b) {
        return a instanceof ItemStack && b instanceof ItemStack && ((ItemStack) a).stackType != null && ((ItemStack) a).stackType.equalsIgnoreCase(((ItemStack) b).stackType);
    }

    /** After a thing has gone in or out: what is gathered for a quest counted again at once, by what is carried. */
    private static void moved(Game g) {
        OverworldQuestWatch.recount(g.player);
        Game.RefreshUI();
        Audio.playSound("/ui/ui_button_click.mp3", 0.25f);
    }

    /** A thing's name as the player reads it. */
    static String name(Item it) {
        String name = it.GetName();
        return name == null || name.isEmpty() ? String.valueOf(it.name) : name;
    }

    // ------------------------------------------------------------------------------------------------ where it stands

    static boolean bought(Player p) {
        return p.seenMessages.containsKey(BOUGHT);
    }

    /** Whether the smith has his offer to make: the looters have been, the elder has told of the day, and it is not paid for yet. */
    static boolean offered(Game g) {
        return OverworldStory.act(g) >= OverworldStory.UPROAR && !bought(g.player);
    }

    /**
     * With the land, once its fires are in: a place for the strongbox and one beside it for the smith, by the town's fire,
     * or by the elder where a death is the end and there is none. Never on a street, nor within a square of the fire or
     * the elder, nor where the two would shut off any ground that could be walked to.
     */
    static void build(OverworldLand l) {
        int ax = l.townX, ay = l.townY + 2, wx = -1, wy = -1;   // the elder's
        String by = "elder";
        for (int i = 0; i < l.level.entities.size; i++) {
            Entity e = l.level.entities.get(i);
            if (!(e instanceof Trigger) || e.id == null || !e.id.startsWith(OverworldDeath.FIRE)) continue;
            String[] v = String.valueOf(((Trigger) e).triggerValue).split("\\|", -1);
            if (v.length != 3 || !"the town".equals(v[0])) continue;
            by = "town's fire";
            ax = (int) Math.floor(e.x);
            ay = (int) Math.floor(e.y);
            wx = (int) Math.floor(Float.parseFloat(v[1]));
            wy = (int) Math.floor(Float.parseFloat(v[2]));
        }
        int[] at = spot(l, ax, ay, wx, wy);
        if (at == null) {
            Main.log("no room in the town for the smith and a strongbox");
            return;
        }
        float ground = l.mean(at[0], at[1]), sx = at[2] + 0.5f, sy = at[3] + 0.5f, sz = l.mean(at[2], at[3]) + 0.5f;
        // (Bran himself is one of the town's folk: OverworldFolk.)
        l.level.entities.add(trigger(SMITH, "Talk to the smith", sx, sy, sz, 0.3f, 0.9f));
        Trigger place = trigger(PLACE, "", at[0] + 0.5f, at[1] + 0.5f, ground - 50f, 0.01f, 0.01f);   // out of anyone's way
        place.isSolid = false;
        place.triggerValue = (at[0] + 0.5f) + "|" + (at[1] + 0.5f) + "|" + ground + "|" + (at[4] + 0.5f) + "|" + (at[5] + 0.5f);
        l.level.entities.add(place);
        for (int k = 0; k < 6; k += 2) l.clean[l.sq(at[k], at[k + 1])] = true;
        l.blocked[l.sq(at[0], at[1])] = l.blocked[l.sq(at[2], at[3])] = true;
        Main.log(String.format(Locale.ROOT, "the smith at (%d, %d), and room for a strongbox at (%d, %d), %.1f from the %s", at[2], at[3], at[0], at[1], Math.hypot(at[0] - ax, at[1] - ay), by));
    }

    /**
     * The strongbox's square, the smith's and the one to use the strongbox from, as near (ax, ay) as there is room; (wx, wy)
     * is where the player wakes by the fire. Null if there is none.
     */
    private static int[] spot(OverworldLand l, int ax, int ay, int wx, int wy) {
        final int R = 9, W = 2 * R + 1;
        boolean[] open = new boolean[W * W], room = new boolean[W * W];
        List<float[]> things = new ArrayList<float[]>();
        for (Array<Entity> list : Dungeon.lists(l.level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (!(e instanceof Light) && e.z > -20f && Math.hypot(e.x - ax, e.y - ay) < 2 * R) things.add(new float[] {e.x, e.y});
        }
        float ground = l.mean(ax, ay);
        for (int i = 0; i < W * W; i++) {
            int x = ax - R + i % W, y = ay - R + i / W;
            boolean woken = x == wx && y == wy;
            open[i] = woken || OverworldDeath.free(l, x, y, true);
            if (!open[i] || woken || l.biome[l.sq(x, y)] == OverworldLand.ROAD || Math.abs(l.mean(x, y) - ground) > 0.12f) continue;
            if (Math.abs(x - l.townX) <= 1 || Math.abs(y - l.townY) <= 1) continue;   // the streets
            if (Math.max(Math.abs(x - ax), Math.abs(y - ay)) < 2) continue;
            boolean clear = true;
            for (float[] t : things) clear &= Math.hypot(t[0] - x - 0.5f, t[1] - y - 0.5f) >= 0.95f;
            room[i] = clear;
        }
        int walked = reach(open, W, -1, -1);
        int[] best = null;
        double least = Double.MAX_VALUE;
        for (int b = 0; b < W * W; b++) for (int s = 0; s < W * W; s++) {
            if (!room[b] || !room[s] || s == b) continue;
            int bx = b % W, by = b / W, sx = s % W, sy = s / W;
            double apart = Math.hypot(sx - bx, sy - by);
            if (apart > 1.5) continue;
            double score = Math.hypot(bx - R, by - R) + 0.6 * Math.hypot(sx - R, sy - R) + (apart > 1.1 ? 0.3 : 0);
            if (score >= least || reach(open, W, b, s) != walked - 2) continue;
            int from = -1;
            for (int n : beside(b, W)) if (n >= 0 && open[n] && n != s && (from < 0 || Math.hypot(n % W - R, n / W - R) < Math.hypot(from % W - R, from / W - R))) from = n;
            if (from < 0) continue;
            least = score;
            best = new int[] {ax - R + bx, ay - R + by, ax - R + sx, ay - R + sy, ax - R + from % W, ay - R + from / W};
        }
        return best;
    }

    private static int[] beside(int i, int w) {
        int x = i % w, y = i / w;
        return new int[] {x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, y > 0 ? i - w : -1, y < w - 1 ? i + w : -1};
    }

    /** How many squares the biggest part of the open ground that can be walked over has, with squares a and b shut. */
    private static int reach(boolean[] open, int w, int a, int b) {
        boolean[] seen = new boolean[open.length];
        int most = 0;
        for (int i = 0; i < open.length; i++) {
            if (!open[i] || seen[i] || i == a || i == b) continue;
            int n = 0;
            ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
            todo.add(i);
            seen[i] = true;
            while (!todo.isEmpty()) {
                n++;
                for (int k : beside(todo.poll(), w)) if (k >= 0 && open[k] && !seen[k] && k != a && k != b) {
                    seen[k] = true;
                    todo.add(k);
                }
            }
            most = Math.max(most, n);
        }
        return most;
    }

    private static Trigger trigger(String id, String verb, float x, float y, float z, float half, float high) {
        Trigger t = new Trigger();
        t.id = id;
        t.triggerType = Trigger.TriggerType.USE;
        t.useVerb = verb;
        t.triggersId = null;
        t.triggerResets = true;
        t.triggerResetTime = 0.4f;
        t.hidden = true;
        t.isSolid = true;
        t.collision.set(half, half, high);
        t.x = x;
        t.y = y;
        t.z = z;
        return t;
    }

    /**
     * A strongbox stood in the land: the game's crate, with the iron-bound plate of its floor traps on every side of it and
     * for a lid. They are plain models, so no blow breaks them and nothing pushes them; what is used, and walked into, is
     * one trigger round them all.
     */
    private static void stand(Level level, int n, float x, float y, float ground) {
        if (find(level, BOX + n) != null) return;
        part(level, "meshes/crate.obj", 1f, x, y, ground + 0.5f, 0f, 0f);
        part(level, "meshes/trap.obj", 0.69f, x, y, ground + 1f, 0f, 0f);
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 2 * k;
            part(level, "meshes/trap.obj", 0.69f, x + 0.25f * (float) Math.sin(a), y + 0.25f * (float) Math.cos(a), ground + 0.76f, 90f, 90f * k);
        }
        level.SpawnEntity(trigger(BOX + n, "Open your strongbox", x, y, ground + 0.5f, 0.34f, 0.6f));
        level.needsSaving = true;
        listed = false;
        Main.log(String.format(Locale.ROOT, "a strongbox stands %s at (%.1f, %.1f)", n == 0 ? "in the town's square" : "before the castle's gate", x, y));
    }

    private static void part(Level level, String mesh, float scale, float x, float y, float z, float lean, float turn) {
        Model m = new Model(mesh);
        m.id = PART;
        m.x = x;
        m.y = y;
        m.z = z;
        m.scale = scale;
        m.rotation.set(lean, 0f, turn);
        m.isDynamic = true;   // drawn as a thing by itself: the pieces of the map are built already
        m.isSolid = false;
        m.floating = true;
        level.SpawnEntity(m);
    }

    /** The castle is the town's: a strongbox before its gate, that nobody asks gold for (OverworldCastle.furnish). */
    static void castle(Level level, float x, float y, float ground) {
        stand(level, 1, x, y, ground);
    }

    private static Entity find(Level level, String id) {
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) if (id.equals(list.get(i).id)) return list.get(i);
        return null;
    }

    /** The land's place for it: its x, y and ground, and the x and y to use it from; null if there is none. */
    private static float[] place(Level level) {
        Entity e = find(level, PLACE);
        String[] v = e instanceof Trigger ? String.valueOf(((Trigger) e).triggerValue).split("\\|", -1) : new String[0];
        if (v.length != 5) return null;
        float[] out = new float[5];
        for (int i = 0; i < 5; i++) out[i] = Float.parseFloat(v[i]);
        return out;
    }

    // ------------------------------------------------------------------------------------------------ the smith

    /** What Bran says, by how far the story is, his price at the end of it while he has one to ask. */
    static List<String> smith(Game g) {
        List<String> words = new ArrayList<String>();
        Player p = g.player;
        int act = OverworldStory.act(g);
        boolean wakes = OverworldDeath.wakes(p);
        if (act <= OverworldStory.QUIET) {
            words.add("\"There is little for a smith to do in a town as quiet as this one, and I do not complain of it. If it is work you want, ask the elder.\"");
        } else if (act == OverworldStory.SPLIT) {
            words.add(OverworldStory.step(g.level) < OverworldStory.RAID || OverworldStory.looting(g.level) > 0 ? "\"Not now! Arm yourself, and see to them first!\"" : "\"You saw them off! Tell the elder, and then come and see me.\"");
        } else if (!bought(p)) {
            words.add("\"They went through every house on the square while we hid. There was not a lock in the town worth the name.\"");
            words.add("\"I can make you a strongbox, bound in iron, and stand it here" + (wakes ? " by the fire. Leave in it what you cannot carry. Nobody opens it but you, and it will be here when you wake, whatever has become of your pack.\""
                    : ". Leave in it what you cannot carry. Nobody opens it but you.\""));
            words.add("\"It costs " + PRICE + " gold.\"");
        } else if (OverworldStory.ended(p) && OverworldCastle.record(g.level) != null) {
            words.add("\"There is one for you up by the castle's gate now, and it opens on the same things as this. A smith must have some secrets.\"");
        } else words.add("\"There it stands. Nobody opens it but you.\"");
        said = String.join(" ", words);
        return words;
    }

    /** The strongbox paid for and stood in its place: outdoors, once, after the looters, by a player with the gold for it. Whether it was. */
    static boolean buy(Game g) {
        Player p = g.player;
        float[] at = place(g.level);
        if (at == null || !offered(g) || p.gold < PRICE) return false;
        p.gold -= PRICE;
        p.seenMessages.put(BOUGHT, "1");
        if (Math.abs(p.x - at[0]) < 0.75f && Math.abs(p.y - at[1]) < 0.75f) {   // the player is stood where it is to stand
            p.x = at[3];
            p.y = at[4];
        }
        stand(g.level, 0, at[0], at[1], at[2]);
        Audio.playSound("ui/ui_buy.mp3", 0.6f);
        Game.RefreshUI();
        said = "The strongbox is yours.\nIt stands beside the smith.";
        Game.ShowMessage(said, 5f, 1f);
        Main.log("the strongbox bought for " + PRICE + " gold; the player's gold is now " + p.gold);
        return true;
    }

    private static Level hereIn;
    /** Whether `here` is all there is in this level: not after one more has been stood in it. */
    private static boolean listed;
    private static final List<Trigger> here = new ArrayList<Trigger>();
    private static Trigger answered;

    /** Once a frame outdoors: the smith spoken to, or a strongbox opened. */
    static void everyFrame(Game g) {
        if (hereIn != g.level) {
            hereIn = g.level;
            answered = null;
            listed = false;
            // What is paid for stands there, whatever the land was saved with.
            float[] at = place(g.level);
            if (at != null && bought(g.player)) stand(g.level, 0, at[0], at[1], at[2]);
        }
        if (!listed) {
            listed = true;
            here.clear();
            for (String id : new String[] {SMITH, BOX + 0, BOX + 1}) {
                Entity e = find(g.level, id);
                if (e instanceof Trigger) here.add((Trigger) e);
            }
        }
        for (int i = 0; i < here.size(); i++) {
            Trigger t = here.get(i);
            if (t.getTriggerStatus() == Trigger.TriggerStatus.WAITING) {
                if (answered == t) answered = null;
                continue;
            }
            if (answered == t) continue;
            answered = t;
            if (SMITH.equals(t.id)) spoken(g);
            else OverworldStoreWindow.open(g, false);
            return;
        }
    }

    /** The smith's word in the game's message window, or his offer in one of ours when the player has the gold for it. */
    private static void spoken(Game g) {
        List<String> words = smith(g);
        Main.log("the smith: " + said);
        if (offered(g) && g.player.gold >= PRICE && OverworldStoreWindow.open(g, true)) return;
        try {
            Array<String> lines = new Array<String>();
            lines.add("Bran the Smith");
            for (String s : words) lines.add(s);
            MessageOverlay message = new MessageOverlay(lines, null, null);
            message.pausesGame = false;
            OverlayManager.instance.push(message);
        } catch (Throwable problem) {
            Game.ShowMessage(String.join("\n", words), 8f, 1f);
        }
    }

    // ------------------------------------------------------------------------------------------------ the dev request

    /**
     * /store: the smith, the strongboxes, what is stored and carried, and the pack's places (DevServer lists what it can be
     * asked to do). A thing is named by the game's name for it, and its "print" is all of it as text, in short: the same
     * before and after says that nothing of it changed.
     */
    static String info(Main main, Game g, Map<String, String> ask) {
        Player p = g.player;
        boolean outdoors = Overworld.named(g.level);
        List<String> did = new ArrayList<String>();
        if (ask.containsKey("gold")) p.gold = Main.number(ask.get("gold"), p.gold);
        if (ask.containsKey("give")) give(p, did);
        if (outdoors && ask.containsKey("smith")) did.add(String.join(" ", smith(g)));
        if (outdoors && ask.containsKey("buy")) did.add(buy(g) ? "bought" : "not bought");
        String put = ask.get("put"), take = ask.get("take");
        if (put != null) for (int i = 0; i < p.inventory.size; i++) {
            Item it = p.inventory.get(i);
            if (it == null || !"all".equals(put) && !put.equals(it.name)) continue;
            did.add((put(g, i) ? "in: " : "stays: ") + it.name);
            if (!"all".equals(put)) break;
        }
        if (take != null) for (int i = 0; i < stored(p).size(); i++) {
            String name = stored(p).get(i).item.name;
            if (!"all".equals(take) && !take.equals(name)) continue;
            boolean out = take(g, i);
            did.add((out ? "out: " : "stays: ") + name);
            if (!"all".equals(take)) break;
            if (out) i--;
        }
        if (put != null || take != null) OverworldStoreWindow.again();
        if (ask.containsKey("shut")) OverworldStoreWindow.shut();
        if (ask.containsKey("open")) OverworldStoreWindow.open(g, false);
        if (ask.containsKey("over")) did.add(OverworldStoreWindow.point(ask.get("over"), false) ? "over it" : "nothing there");
        if (ask.containsKey("click")) did.add(OverworldStoreWindow.point(ask.get("click"), true) ? "clicked" : "nothing there");
        if (outdoors && ask.containsKey("offer")) {
            smith(g);
            OverworldStoreWindow.open(g, true);
        }
        float[] at = outdoors ? place(g.level) : null;
        Entity smith = outdoors ? find(g.level, SMITH) : null, square = outdoors ? find(g.level, BOX + 0) : null, castle = outdoors ? find(g.level, BOX + 1) : null;
        String look = ask.get("look");
        Entity to = "castle".equals(look) ? castle : "smith".equals(look) ? smith : "square".equals(look) ? square : null;
        if (to != null) lookAt(main, g, to);
        StringBuilder out = new StringBuilder("{\"outdoors\":").append(outdoors).append(",\"act\":").append(OverworldStory.act(g)).append(",\"price\":").append(PRICE).append(",\"holds\":").append(HOLDS);
        out.append(",\"gold\":").append(p.gold).append(",\"offered\":").append(outdoors && offered(g)).append(",\"bought\":").append(bought(p));
        out.append(",\"did\":").append(DevServer.list(did)).append(",\"said\":").append(DevServer.quote(said)).append(",\"window\":").append(OverworldStoreWindow.isOpen());
        out.append(",\"smith\":").append(at(smith)).append(",\"place\":").append(at == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f,%.2f]", at[0], at[1], at[2]));
        out.append(",\"square\":").append(at(square)).append(",\"castle\":").append(at(castle));
        int parts = 0;
        if (outdoors) for (Array<Entity> list : Dungeon.lists(g.level)) for (int i = 0; i < list.size; i++) if (PART.equals(list.get(i).id)) parts++;
        out.append(",\"parts\":").append(parts).append(",\"stored\":[");
        List<Kept> all = stored(p);
        for (int i = 0; i < all.size(); i++) out.append(i > 0 ? "," : "").append(thing(all.get(i).item));
        out.append("],\"pack\":[");
        int n = 0;
        for (int i = 0; i < p.inventory.size; i++) if (p.inventory.get(i) != null) out.append(n++ > 0 ? "," : "").append(thing(p.inventory.get(i)));
        out.append("],\"places\":").append(p.inventorySize).append(",\"packFree\":").append(p.inventorySize - n).append(",\"pockets\":").append(Main.number(p.seenMessages.get(POCKETS), 0));
        out.append(",\"lasting\":").append(g.progression == null ? 0 : g.progression.inventoryUpgrades + g.progression.hotbarUpgrades);
        out.append(",\"kept\":").append(p.seenMessages.get(KEPT) == null ? 0 : p.seenMessages.get(KEPT).length()).append(",\"tasks\":").append(OverworldQuestWatch.heldJson(p));
        if (ask.containsKey("sweep")) out.append(",\"sweep\":").append(sweep());
        return out.append('}').toString();
    }

    private static String at(Entity e) {
        return e == null ? "null" : String.format(Locale.ROOT, "[%.1f,%.1f,%.2f]", e.x, e.y, e.z - 0.5f);
    }

    private static String thing(Item it) {
        StringBuilder out = new StringBuilder("{\"name\":").append(DevServer.quote(String.valueOf(it.name))).append(",\"shown\":").append(DevServer.quote(name(it)));
        if (it instanceof ItemStack) out.append(",\"count\":").append(((ItemStack) it).count);
        if (it instanceof Wand) out.append(",\"charges\":").append(((Wand) it).charges);
        if (it instanceof Potion) out.append(",\"kind\":").append(DevServer.quote(String.valueOf(((Potion) it).potionType)));
        out.append(",\"condition\":").append(DevServer.quote(String.valueOf(it.itemCondition)));
        if (it.prefixEnchantment != null || it.enchantment != null) out.append(",\"enchanted\":").append(DevServer.quote((it.prefixEnchantment == null ? "" : it.prefixEnchantment.name) + "/" + (it.enchantment == null ? "" : it.enchantment.name)));
        return out.append(",\"print\":\"").append(Integer.toHexString(json(it).hashCode())).append("\"}").toString();
    }

    /** The player stood up to 2.2 squares off, on the side with the most open ground, looking at it. */
    private static void lookAt(Main main, Game g, Entity to) {
        float bx = to.x, by = to.y + 1.4f;
        int most = -1;
        for (int k = 0; k < 8; k++) {
            float cx = (float) Math.cos(Math.PI / 4 * k), cy = (float) Math.sin(Math.PI / 4 * k);
            int open = 0;
            for (boolean clear = true; clear && open < 7; ) {
                float x = to.x + cx * (0.9f + 0.4f * open), y = to.y + cy * (0.9f + 0.4f * open);
                Tile t = g.level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
                clear = Dungeon.open(t);
                for (int i = 0; clear && i < g.level.entities.size; i++) {
                    Entity e = g.level.entities.get(i);
                    clear = !e.isSolid || e == to || e == g.player || e.z < -20f || Math.hypot(e.x - x, e.y - y) > 0.55;
                }
                if (clear) open++;
            }
            if (open <= most) continue;
            most = open;
            float far = Math.min(2.2f, 0.5f + 0.4f * open);
            bx = to.x + far * cx;
            by = to.y + far * cy;
        }
        main.place(g.player, 0, bx, by, Float.NaN, (float) Math.toDegrees(Math.atan2(to.y - by, to.x - bx)), -10f, false);
    }

    /** For a test: a worn blade with two enchantments, a wand with two charges left, a potion and seven arrows, into the pack. */
    private static void give(Player p, List<String> did) {
        ItemManager m = Game.GetItemManager();
        List<Item> all = new ArrayList<Item>();
        Item blade = m.FindItem("Steel mace", Item.ItemCondition.worn);
        if (blade == null) blade = m.FindItem(OverworldKit.BLADE, Item.ItemCondition.worn);
        blade.prefixEnchantment = m.GetRandomWeaponPrefixEnchantment();
        blade.enchantment = m.GetRandomWeaponSuffixEnchantment();
        all.add(blade);
        Item wand = m.FindItem("Fire wand", Item.ItemCondition.fine);
        if (wand instanceof Wand) ((Wand) wand).charges = 2;
        all.add(wand);
        OverworldRewards.Reward potion = new OverworldRewards.Reward();
        potion.name = "potion:shield";
        all.add(OverworldRewards.make(potion));
        Item arrows = m.FindItem("Arrows", Item.ItemCondition.normal);
        if (arrows instanceof ItemStack) ((ItemStack) arrows).count = 7;
        all.add(arrows);
        for (Item it : all) if (it != null) did.add((p.addToInventory(it, false) ? "given: " : "no room: ") + it.name);
    }

    /** Every one of the game's items, and a blade and a coat with each of its enchantments: which would not come back the same. */
    private static String sweep() {
        ItemManager m = Game.GetItemManager();
        List<Item> all = new ArrayList<Item>();
        for (Array<Sword> l : m.melee.values()) for (int i = 0; i < l.size; i++) all.add(l.get(i));
        for (Array<Armor> l : m.armor.values()) for (int i = 0; i < l.size; i++) all.add(l.get(i));
        for (Array<Item> l : m.ranged.values()) for (int i = 0; i < l.size; i++) all.add(l.get(i));
        for (Array<?> l : Arrays.<Array<?>>asList(m.unique, m.wands, m.potions, m.food, m.scrolls, m.decorations, m.junk)) for (int i = 0; l != null && i < l.size; i++) all.add((Item) l.get(i));
        int things = all.size();
        for (Array<ItemModification> l : Arrays.asList(m.weaponEnchantments, m.weaponPrefixEnchantments, m.armorEnchantments, m.armorPrefixEnchantments)) for (int i = 0; l != null && i < l.size; i++) {
            Item it = m.FindItem(l == m.armorEnchantments || l == m.armorPrefixEnchantments ? OverworldKit.ARMOUR : OverworldKit.BLADE, Item.ItemCondition.fine);
            it.enchantment = l.get(i);
            all.add(it);
        }
        List<String> wrong = new ArrayList<String>();
        for (Item it : all) if (whole(it) == null) wrong.add(it.name + (it.enchantment == null ? "" : " " + it.enchantment.name));
        return "{\"things\":" + things + ",\"enchantments\":" + (all.size() - things) + ",\"wrong\":" + DevServer.list(wrong) + "}";
    }
}
