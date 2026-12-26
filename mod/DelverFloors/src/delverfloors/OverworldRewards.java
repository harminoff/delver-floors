package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Armor;
import com.interrupt.dungeoneer.entities.items.Bow;
import com.interrupt.dungeoneer.entities.items.ItemModification;
import com.interrupt.dungeoneer.entities.items.ItemStack;
import com.interrupt.dungeoneer.entities.items.Potion;
import com.interrupt.dungeoneer.entities.items.Sword;
import com.interrupt.dungeoneer.entities.items.Wand;
import com.interrupt.dungeoneer.entities.items.Weapon;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.managers.ItemManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * What the quests pay besides gold: one of the game's own items, picked for the player as they are when the quest is
 * offered, so it is worth having and no more.
 *
 * Each of the town's folk who put up notices pays in what they make (POSTERS): the smith in blades, the fletcher in bows,
 * the armourer in armour, the jeweller in rings and amulets, the apothecary in potions, the priest in scrolls, the
 * hedge-mage in wands. So the player can look at the board and pick the work that pays in what they want.
 *
 * How good: the reward level is the player's level, one more for a place two rings out and two for the farthest, and
 * one more for the elder's own bigger tasks. It sets the best tier of the game's items that may be given (the game's
 * weapons come in tiers 1 to 5, its bows 1 to 6, its armour 1 to 7), the conditions (fine from level 3, excellent from 6)
 * and whether an enchantment may come with it (from 4). Of what that allows, the reward is better than the best the
 * player has of that kind (or in that slot of armour), by at most about a third; if nothing is, the same strength (within
 * a twentieth) in a different thing; and for a player far behind what their level gives, the weakest of the level, to
 * catch up. Never weaker: when the player already has better than the level allows, there is no item, and the gold is
 * doubled instead.
 *
 * Every Adventure is begun with nothing (OverworldKit), so the first of a kind is most often what a reward is: it is the
 * weakest the level gives or a little better (FIRST), never the best of it.
 *
 * A reward is written "name^condition^prefix^suffix^count", or "potion:TYPE^...^count" for the apothecary's (the game
 * gives each player their own colours for the kinds of potion), and kept with the quest it pays for. Two things paid
 * together (the elder's first jobs) are the two of them written with a "+" between.
 */
final class OverworldRewards {
    static final String MELEE = "melee", RANGED = "ranged", ARMOUR = "armour", JEWEL = "jewel", POTION = "potion", SCROLL = "scroll", WAND = "wand";

    /** The townsfolk who put up notices: name, what they pay in, the word for it. */
    static final String[][] POSTERS = {
        {"Bran the smith", MELEE, "blades"},
        {"Odo the fletcher", RANGED, "bows"},
        {"Hesk the armourer", ARMOUR, "armour"},
        {"Mirelle the jeweller", JEWEL, "rings and amulets"},
        {"Sabine the apothecary", POTION, "potions"},
        {"Father Aldo", SCROLL, "scrolls"},
        {"Old Quill the hedge-mage", WAND, "wands"},
    };
    static final int SMITH = 0, FLETCHER = 1, ARMOURER = 2, JEWELLER = 3, APOTHECARY = 4, PRIEST = 5, MAGE = 6;
    /** How much stronger than the weakest its level gives the first thing of a kind may be, for a player with none. */
    private static final float FIRST = 1.3f;
    private static final String[] BODY = {"ARMOR", "PANTS", "HAT", "OFFHAND"}, JEWELS = {"RING", "AMULET"};

    private OverworldRewards() {
    }

    /** One reward: the game's item by name, its condition, its enchantments by name, how many. */
    static final class Reward {
        String name = "", prefix = "", suffix = "";
        Item.ItemCondition condition = Item.ItemCondition.normal;
        int count = 1;
        /** Paid together with it, or null. */
        Reward also;

        String write() {
            return name + '^' + condition.name() + '^' + prefix + '^' + suffix + '^' + count + (also == null ? "" : '+' + also.write());
        }

        static Reward read(String text) {
            if (text == null || text.isEmpty()) return null;
            int plus = text.indexOf('+');
            if (plus >= 0) {
                Reward first = read(text.substring(0, plus));
                if (first != null) first.also = read(text.substring(plus + 1));
                return first;
            }
            String[] p = text.split("\\^", -1);
            if (p.length != 5 || p[0].isEmpty()) return null;
            Reward r = new Reward();
            r.name = p[0];
            try {
                r.condition = Item.ItemCondition.valueOf(p[1]);
            } catch (IllegalArgumentException e) {
                r.condition = Item.ItemCondition.normal;
            }
            r.prefix = p[2];
            r.suffix = p[3];
            r.count = Math.max(1, Main.number(p[4], 1));
            return r;
        }

        Reward copy() {
            return read(write());
        }
    }

    /** A reward of one plain thing, written, for a quest that always pays the same (the elder's first jobs). */
    static String of(String name, Item.ItemCondition condition, int count) {
        Reward r = new Reward();
        r.name = name;
        r.condition = condition;
        r.count = count;
        return r.write();
    }

    static String of(String name, int count) {
        return of(name, Item.ItemCondition.normal, count);
    }

    // ---- how far along the player is

    /** The reward level for a quest a ring out (0 to 3, and the sealed ones 4 to 7, up to four more), one more if it is one of the elder's bigger tasks. */
    static int level(Player p, int ring, boolean bigger) {
        int base = p == null ? 1 : Math.max(1, p.level);
        return Math.max(1, Math.min(12, base + (ring >= 7 ? 4 : ring >= 5 ? 3 : ring >= 3 ? 2 : ring >= 2 ? 1 : 0) + (bigger ? 1 : 0)));
    }

    /** The best tier of the game's items of a kind the reward level allows. */
    static int cap(String kind, int level) {
        if (MELEE.equals(kind)) return Math.max(1, Math.min(5, 1 + (level - 1) / 2));
        if (RANGED.equals(kind)) return Math.max(1, Math.min(6, 1 + (level - 1) / 2));
        return Math.max(1, Math.min(7, 1 + 2 * (level - 1) / 3));
    }

    // ---- the game's items

    /** The game's item for a reward, made new; null if the game has no such thing. */
    static Item make(Reward r) {
        ItemManager m = Game.GetItemManager();
        if (m == null || r == null) return null;
        Item it;
        if (r.name.startsWith("potion:")) {
            it = potion(m, r.name.substring(7));
        } else {
            it = m.FindItem(r.name, r.condition);
        }
        if (it == null) return null;
        if (!r.prefix.isEmpty()) it.prefixEnchantment = modification(m, it instanceof Armor ? m.armorPrefixEnchantments : m.weaponPrefixEnchantments, r.prefix);
        if (!r.suffix.isEmpty()) it.enchantment = modification(m, it instanceof Armor ? m.armorEnchantments : m.weaponEnchantments, r.suffix);
        if (it instanceof ItemStack) ((ItemStack) it).count = r.count;
        it.identified = true;
        try {
            m.updateCostWithEnchantments(it);
        } catch (Throwable ignored) {
            // the price is only for selling it
        }
        return it;
    }

    /** A potion of one kind, in this player's colour for it. */
    private static Potion potion(ItemManager m, String type) {
        Player p = Game.instance == null ? null : Game.instance.player;
        if (p == null) return null;
        if (p.shuffledPotions.size == 0) m.GetRandomPotion();   // the game deals the colours out on first asking
        for (int i = 0; i < p.shuffledPotions.size; i++) {
            Potion each = p.shuffledPotions.get(i);
            if (each.potionType != null && each.potionType.name().equals(type)) return (Potion) ItemManager.Copy(Potion.class, each);
        }
        return null;
    }

    private static ItemModification modification(ItemManager m, Array<ItemModification> list, String name) {
        if (list == null) return null;
        for (int i = 0; i < list.size; i++) if (name.equals(list.get(i).name)) return m.Copy(ItemModification.class, list.get(i));
        return null;
    }

    /** How strong a thing is, by one measure for each kind: a weapon's middle damage, armour's protection, a wand's tier. */
    static float power(Item it) {
        if (it == null) return 0f;
        float condition = it.itemCondition == null ? 0f : it.itemCondition.ordinal() - 2;
        if (it instanceof Wand) {
            String n = it.name == null ? "" : it.name.toLowerCase(Locale.ROOT);
            return (n.startsWith("lesser") ? 1f : n.startsWith("greater") ? 3f : n.startsWith("storm") || n.startsWith("paralyze") ? 2.5f : 2f) + condition * 0.25f;
        }
        if (it instanceof Weapon) {
            Weapon w = (Weapon) it;
            return w.getBaseDamage() + w.getRandDamage() * 0.5f + w.getElementalDamage();
        }
        if (it instanceof Armor) {
            Armor a = (Armor) it;
            if (isJewel(a)) return 1.5f * tierOf(a.name) + a.GetArmor() + (a.enchantment != null ? 1.5f : 0f) + (a.prefixEnchantment != null ? 1.5f : 0f) + condition;
            return a.GetArmor() + (a.enchantment != null ? 1f : 0f) + (a.prefixEnchantment != null ? 1f : 0f);
        }
        return 0f;
    }

    private static boolean isJewel(Armor a) {
        return "RING".equals(a.equipLoc) || "AMULET".equals(a.equipLoc);
    }

    /** The game's armour tier an item is listed under (1 to 7), or 1. */
    static int tierOf(String name) {
        ItemManager m = Game.GetItemManager();
        if (m == null || name == null) return 1;
        for (Map.Entry<String, Array<Armor>> e : m.armor.entrySet()) for (int i = 0; i < e.getValue().size; i++) if (name.equalsIgnoreCase(e.getValue().get(i).name)) return Main.number(e.getKey(), 1);
        return 1;
    }

    /** What slot of the body a kind of reward fills: the kind itself, or the armour's place. */
    static String slotOf(Item it) {
        if (it instanceof Wand) return WAND;
        if (it instanceof Bow) return RANGED;
        if (it instanceof Sword) return MELEE;
        if (it instanceof Armor) return it.equipLoc == null || it.equipLoc.isEmpty() ? "ARMOR" : it.equipLoc;
        return "";
    }

    /** The best the player has for a slot (MELEE, RANGED, WAND, or an armour place): carried or worn. */
    static Item best(Player p, String slot) {
        Item best = null;
        if (p == null) return null;
        List<Item> all = new ArrayList<Item>();
        for (int i = 0; i < p.inventory.size; i++) if (p.inventory.get(i) != null) all.add(p.inventory.get(i));
        for (Item it : p.equippedItems.values()) if (it != null) all.add(it);
        for (Item it : all) if (slot.equals(slotOf(it)) && (best == null || power(it) > power(best))) best = it;
        return best;
    }

    // ---- choosing

    /** Every thing the game has of a slot within the tiers allowed, in each condition allowed, plain and (if allowed) enchanted. */
    private static List<Reward> candidates(String slot, int level, boolean enchant, Random dice) {
        ItemManager m = Game.GetItemManager();
        List<Reward> out = new ArrayList<Reward>();
        if (m == null) return out;
        String kind = MELEE.equals(slot) ? MELEE : RANGED.equals(slot) ? RANGED : ARMOUR;
        int top = cap(kind, level), low = Math.max(1, top - 1);
        if ("RING".equals(slot) || "AMULET".equals(slot)) low = Math.max(1, Math.min(low, 2));
        List<Item.ItemCondition> conditions = new ArrayList<Item.ItemCondition>();
        conditions.add(Item.ItemCondition.normal);
        if (level >= 3) conditions.add(Item.ItemCondition.fine);
        if (level >= 6) conditions.add(Item.ItemCondition.excellent);
        for (int tier = low; tier <= top; tier++) {
            Array<? extends Item> list = MELEE.equals(kind) ? m.melee.get(String.valueOf(tier)) : RANGED.equals(kind) ? m.ranged.get(String.valueOf(tier)) : m.armor.get(String.valueOf(tier));
            if (list == null) continue;
            for (int i = 0; i < list.size; i++) {
                Item each = list.get(i);
                if (each == null || each.name == null || each instanceof ItemStack) continue;
                if (MELEE.equals(kind) && !(each instanceof Sword) || RANGED.equals(kind) && !(each instanceof Bow)) continue;
                if (ARMOUR.equals(kind)) {
                    String loc = each.equipLoc == null || each.equipLoc.isEmpty() ? "ARMOR" : each.equipLoc;
                    if (!loc.equals(slot)) continue;
                }
                for (Item.ItemCondition c : conditions) {
                    Reward r = new Reward();
                    r.name = each.name;
                    r.condition = c;
                    out.add(r);
                    if (enchant && each.canSpawnEnchanted) {
                        Reward e = r.copy();
                        boolean armour = ARMOUR.equals(kind);
                        Array<ItemModification> from = dice.nextBoolean()
                                ? (armour ? m.armorEnchantments : m.weaponEnchantments)
                                : (armour ? m.armorPrefixEnchantments : m.weaponPrefixEnchantments);
                        if (from != null && from.size > 0) {
                            ItemModification mod = from.get(dice.nextInt(from.size));
                            if (from == m.armorEnchantments || from == m.weaponEnchantments) e.suffix = mod.name;
                            else e.prefix = mod.name;
                            if (mod.name != null) out.add(e);
                        }
                    }
                }
            }
        }
        return out;
    }

    /**
     * The reward for a slot: better than the player's best by at most about a third (half again, for the elder's starter
     * gifts), else the same strength in a different thing; null if the level allows nothing as good.
     */
    static Reward forSlot(Player p, String slot, int level, boolean enchant, boolean generous, Random dice) {
        Item have = best(p, slot);
        float now = power(have);
        float most = now * (generous ? 1.5f : 1.3f) + 1.5f;
        List<Reward> better = new ArrayList<Reward>(), same = new ArrayList<Reward>();
        final java.util.Map<Reward, Float> strength = new java.util.IdentityHashMap<Reward, Float>();
        List<Reward> all = new ArrayList<Reward>();
        List<Item> made = new ArrayList<Item>();
        float least = Float.MAX_VALUE;
        for (Reward r : candidates(slot, level, enchant, dice)) {
            Item it = make(r);
            if (it == null) continue;
            all.add(r);
            made.add(it);
            strength.put(r, power(it));
            if (power(it) > now + 0.01f) least = Math.min(least, power(it));
        }
        if (have == null) most = least * FIRST + 0.5f;   // the first of its kind: from the bottom of what the level gives
        for (int i = 0; i < all.size(); i++) {
            Reward r = all.get(i);
            Item it = made.get(i);
            float pw = strength.get(r);
            boolean other = have == null || !it.name.equalsIgnoreCase(have.name) || it.itemCondition != have.itemCondition || !r.suffix.isEmpty() || !r.prefix.isEmpty();
            if (pw > now + 0.01f && pw <= most) better.add(r);
            else if (other && pw >= now * 0.95f && pw <= now + 0.01f) same.add(r);
        }
        if (better.isEmpty() && same.isEmpty() && !strength.isEmpty()) {
            // Far behind what the level gives: the weakest of the level, a catch-up, not the best of it.
            for (Map.Entry<Reward, Float> e : strength.entrySet()) if (e.getValue() > now + 0.01f && e.getValue() <= least * 1.15f + 0.01f) better.add(e.getKey());
        }
        if (!better.isEmpty()) {
            // Nearer the bottom of the window is likelier: a step up, not a leap.
            better.sort((a, b) -> Float.compare(strength.get(a), strength.get(b)));
            int i = Math.min(better.size() - 1, (int) (better.size() * dice.nextFloat() * dice.nextFloat() * 1.6f));
            return better.get(i);
        }
        return same.isEmpty() ? null : same.get(dice.nextInt(same.size()));
    }

    /** The reward a poster pays in: for armour and jewels, the slot most in need (or any that can be bettered). */
    static Reward forPoster(Player p, int poster, int level, Random dice) {
        String kind = POSTERS[Math.max(0, Math.min(POSTERS.length - 1, poster))][1];
        boolean enchant = level >= 4 && dice.nextFloat() < 0.35f;
        if (MELEE.equals(kind) || RANGED.equals(kind)) return forSlot(p, kind, level, enchant, false, dice);
        if (ARMOUR.equals(kind) || JEWEL.equals(kind)) return forSlots(p, ARMOUR.equals(kind) ? BODY : JEWELS, level, enchant, false, dice);
        if (POTION.equals(kind)) return potions(level, dice);
        if (SCROLL.equals(kind)) return scrolls(level, dice);
        return wand(p, level, dice);
    }

    /** Of several slots, the one with no item first, then one that can be bettered, from the dice. */
    private static Reward forSlots(Player p, String[] slots, int level, boolean enchant, boolean generous, Random dice) {
        List<String> order = new ArrayList<String>();
        for (String s : slots) if (best(p, s) == null) order.add(s);
        List<String> rest = new ArrayList<String>();
        for (String s : slots) if (!order.contains(s)) rest.add(s);
        java.util.Collections.shuffle(order, dice);
        java.util.Collections.shuffle(rest, dice);
        order.addAll(rest);
        for (String s : order) {
            Reward r = forSlot(p, s, level, enchant, generous, dice);
            if (r != null) return r;
        }
        return null;
    }

    /** What the elder gives: for whatever the player is weakest in, a blade, armour, a bow or a jewel; potions if nothing. */
    static Reward forElder(Player p, int level, boolean enchant, boolean generous, Random dice) {
        String[] order = {MELEE, "ARMOR", "OFFHAND", "HAT", "PANTS", RANGED, "RING", "AMULET"};
        String pick = null;
        float gain = 0f;
        for (String s : order) {
            Reward r = forSlot(p, s, level, false, generous, new Random(dice.nextLong()));
            if (r == null) continue;
            Item it = make(r);
            float now = power(best(p, s)), g = (power(it) - now) / Math.max(1f, now) + (now <= 0f ? 1f : 0f);
            if (g > gain + 0.05f) {
                gain = g;
                pick = s;
            }
        }
        if (pick == null) return potions(level, dice);
        return forSlot(p, pick, level, enchant, generous, dice);
    }

    static Reward potions(int level, Random dice) {
        Reward r = new Reward();
        String type = level >= 7 && dice.nextFloat() < 0.3f ? "maxhealth" : level >= 4 && dice.nextFloat() < 0.35f ? "restore" : level >= 3 && dice.nextFloat() < 0.25f ? "shield" : "health";
        r.name = "potion:" + type;
        r.count = Math.max(1, Math.min(4, 1 + level / 3));
        return r;
    }

    static Reward scrolls(int level, Random dice) {
        List<String> may = new ArrayList<String>();
        for (String s : new String[]{"Scroll of Health", "Scroll of Identify", "Scroll of Teleport", "Scroll of Haste"}) may.add(s);
        if (level >= 4) for (String s : new String[]{"Scroll of Greater Health", "Scroll of Flame", "Scroll of Freezing", "Scroll of Resist Magic"}) may.add(s);
        if (level >= 7) for (String s : new String[]{"Scroll of Enchant Weapon", "Scroll of Enchant Armor", "Scroll of Blizzard", "Scroll of Invisibility"}) may.add(s);
        Reward r = new Reward();
        r.name = may.get(dice.nextInt(may.size()));
        r.count = level >= 5 ? 2 : 1;
        return r;
    }

    /** A wand of the tier the level allows; one the player has not got when there is such. */
    static Reward wand(Player p, int level, Random dice) {
        String tier = level >= 7 ? "Greater " : level >= 4 ? "" : "Lesser ";
        List<String> may = new ArrayList<String>();
        for (String e : new String[]{"missile", "fire", "ice"}) may.add(capital(tier + e) + " wand");
        if (level >= 6) {
            may.add("Storm wand");
            may.add("Paralyze wand");
        }
        List<String> fresh = new ArrayList<String>();
        for (String w : may) {
            boolean got = false;
            for (int i = 0; p != null && i < p.inventory.size; i++) got |= p.inventory.get(i) != null && w.equalsIgnoreCase(p.inventory.get(i).name);
            if (!got) fresh.add(w);
        }
        Reward r = new Reward();
        List<String> from = fresh.isEmpty() ? may : fresh;
        r.name = from.get(dice.nextInt(from.size()));
        return r;
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---- saying and giving

    /** Gold and what comes with it, as a player reads them: "12 gold and a Shortbow", "6 gold, a Worn Iron dagger and a loaf of bread". */
    static String withGold(int gold, String things) {
        if (gold <= 0 && !things.isEmpty()) return things;
        return gold + " gold" + (things.isEmpty() ? "" : (things.contains(" and ") ? ", " : " and ") + things);
    }

    /** The reward as a player reads it: "a fine Steel sword", "2 health potions", "a Shortbow and a loaf of bread". */
    static String name(Reward r) {
        if (r == null) return "";
        if (r.also != null) {
            Reward first = r.copy(), second = r.also;
            first.also = null;
            return name(first) + " and " + name(second);
        }
        if (r.name.startsWith("potion:")) {
            String type = r.name.substring(7);
            String word = "maxhealth".equals(type) ? "greater health" : type;
            return r.count + " " + word + " potion" + (r.count == 1 ? "" : "s");
        }
        if ("Bread".equals(r.name)) return r.count == 1 ? "a loaf of bread" : r.count + " loaves of bread";
        Item it = make(r);
        String n = it == null ? r.name : it.GetName();
        if (r.count > 1) return r.count + " " + (n.startsWith("Scroll of") ? "Scrolls" + n.substring(6) : n.endsWith("s") ? n : n + "s");
        String low = n.toLowerCase(java.util.Locale.ROOT);
        if (low.endsWith("pants") || low.endsWith("greaves")) return "a pair of " + n;
        if ("ARMOR".equals(slotOf(it)) && (low.contains("armor") || low.contains("mail"))) return "a suit of " + n;
        return (startsWithVowel(n) ? "an " : "a ") + n;
    }

    private static boolean startsWithVowel(String s) {
        return !s.isEmpty() && "AEIOUaeiou".indexOf(s.charAt(0)) >= 0;
    }

    /** What the reward does, and what the player has for the same: "damage 6 to 10; yours 2 to 3". */
    static String figures(Player p, Reward r) {
        Item it = make(r);
        if (it == null) return "";
        String slot = slotOf(it);
        if (r.name.startsWith("potion:")) return "Named for you, so you will know them again.";
        if (slot.isEmpty()) return "";
        Item have = best(p, slot);
        String mine = have == null ? "you have none" : "yours: " + stat(have);
        return capital(stat(it)) + "; " + mine + ".";
    }

    private static String stat(Item it) {
        if (it instanceof Wand) return it.GetName();
        if (it instanceof Weapon) {
            Weapon w = (Weapon) it;
            return "damage " + w.getBaseDamage() + " to " + (w.getBaseDamage() + w.getRandDamage());
        }
        if (it instanceof Armor) {
            Armor a = (Armor) it;
            String place = "ARMOR".equals(slotOf(a)) ? "body" : slotOf(a).toLowerCase(Locale.ROOT).replace("offhand", "shield").replace("pants", "legs").replace("hat", "head");
            return a.GetArmor() + " armour (" + place + ")" + (a.enchantment != null || a.prefixEnchantment != null ? ", enchanted" : "");
        }
        return it.GetName();
    }

    /** What was given since last asked, for the dev requests: "a Steel mace", ... */
    static final List<String> given = new ArrayList<String>();

    /** Gives the reward: into the pack, or at the player's feet when it is full; what was given, for the log. */
    static String give(Player p, Reward r) {
        if (p == null || r == null) return "";
        if (r.also != null) {
            Reward first = r.copy();
            first.also = null;
            String one = give(p, first), two = give(p, r.also);
            return one + (one.isEmpty() || two.isEmpty() ? "" : " and ") + two;
        }
        given.add(name(r) + " (" + r.write() + ")");
        int n = r.name.startsWith("potion:") || r.name.startsWith("Scroll") ? r.count : 1;
        for (int i = 0; i < n; i++) {
            Item it = make(r);
            if (it == null) return "";
            if (it instanceof Potion && ((Potion) it).potionType != null && !p.discoveredPotions.contains(((Potion) it).potionType, true)) p.discoveredPotions.add(((Potion) it).potionType);
            put(p, it);
        }
        if (make(r) instanceof Bow) {
            // A bow comes with arrows for it.
            ItemManager m = Game.GetItemManager();
            Item arrows = m == null ? null : m.FindItem("Arrows", Item.ItemCondition.normal);
            if (arrows instanceof ItemStack) {
                ((ItemStack) arrows).count = 10;
                put(p, arrows);
            }
        }
        Game.RefreshUI();
        return name(r);
    }

    /** Into the pack; a weapon goes into an empty hand, by the game's own rule for one picked up. */
    private static void put(Player p, Item it) {
        if (p.addToInventory(it, it instanceof Weapon)) return;
        it.x = p.x;
        it.y = p.y;
        it.z = p.z + 0.4f;
        it.isActive = true;
        if (Game.instance != null && Game.instance.level != null) Game.instance.level.SpawnEntity(it);
    }

    // ---- dev

    /**
     * /rewards[?level=L]: what each poster and the elder would give the player now at a level; and with sweep=1, a run
     * of levels 1 to 12 where the player takes every reward as it comes (best kept), each checked never weaker than what
     * was had and never above a third better (half again for the elder's), and the first of a kind never far above the
     * weakest its level gives.
     */
    static String info(Game g, int level, boolean sweep) {
        Player p = g.player;
        StringBuilder out = new StringBuilder("{\"playerLevel\":").append(p.level).append(",\"level\":").append(level).append(",\"posters\":{");
        for (int i = 0; i < POSTERS.length; i++) {
            Reward r = forPoster(p, i, level, new Random(31L * i + level));
            out.append(i > 0 ? "," : "").append(DevServer.quote(POSTERS[i][0])).append(':').append(r == null ? "null" : "{\"reward\":" + DevServer.quote(name(r)) + ",\"figures\":" + DevServer.quote(figures(p, r)) + ",\"spec\":" + DevServer.quote(r.write()) + "}");
        }
        Reward e = forElder(p, level, false, false, new Random(level));
        out.append("},\"elder\":").append(e == null ? "null" : DevServer.quote(name(e)));
        if (sweep) out.append(",\"sweep\":").append(sweep(level));
        return out.append('}').toString();
    }

    /** The weakest thing of a slot that a level gives, for the check of a first one. */
    private static float weakest(String slot, int level) {
        float least = Float.MAX_VALUE;
        for (Reward r : candidates(slot, level, false, new Random(0))) {
            float f = power(make(r));
            if (f > 0.01f) least = Math.min(least, f);
        }
        return least;
    }

    /** A made-up player's run through the levels taking every reward; the steps and any that broke the rules. */
    private static String sweep(int seed) {
        Player was = Game.instance.player;
        Player p = new Player();
        p.inventory.clear();
        for (int i = 0; i < p.inventorySize; i++) p.inventory.add(null);
        p.shuffledPotions = was.shuffledPotions;
        StringBuilder steps = new StringBuilder("[");
        int broken = 0, given = 0, none = 0;
        Random dice = new Random(seed);
        try {
            Game.instance.player = p;
            for (int level = 1; level <= 12; level++) {
                p.level = level;
                for (int round = 0; round < 3; round++) for (int poster = 0; poster < 4; poster++) {
                    Reward r = forPoster(p, poster, level, new Random(dice.nextLong()));
                    if (r == null) {
                        none++;
                        continue;
                    }
                    Item it = make(r);
                    String slot = slotOf(it);
                    float before = power(best(p, slot)), after = power(it);
                    boolean ok = after >= before * 0.95f - 0.01f && (before <= 0f ? after <= weakest(slot, level) * FIRST + 0.51f : after <= before * 1.3f + 1.51f);
                    if (!ok) broken++;
                    given++;
                    if (round == 0 && poster == 0 || !ok) steps.append(steps.length() > 1 ? "," : "").append(String.format(Locale.ROOT, "{\"level\":%d,\"slot\":\"%s\",\"had\":%.1f,\"got\":%.1f,\"what\":%s,\"ok\":%b}", level, slot, before, after, DevServer.quote(name(r)), ok));
                    // Kept in place of the old one.
                    Item old = best(p, slot);
                    if (old != null) {
                        int at = p.inventory.indexOf(old, true);
                        if (at >= 0) p.inventory.set(at, null);
                    }
                    for (int i = 0; i < p.inventory.size; i++) if (p.inventory.get(i) == null) {
                        p.inventory.set(i, it);
                        break;
                    }
                }
            }
        } finally {
            Game.instance.player = was;
        }
        return "{\"given\":" + given + ",\"none\":" + none + ",\"broken\":" + broken + ",\"steps\":" + steps + "]}";
    }
}
