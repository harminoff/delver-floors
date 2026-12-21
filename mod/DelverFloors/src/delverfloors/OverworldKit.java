package delverfloors;

import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Potion;
import com.interrupt.dungeoneer.entities.items.Wand;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.managers.ItemManager;

import java.util.ArrayList;
import java.util.List;

/**
 * What a new Adventure's player sets out with, seen to as the Adventure begins (Main.install), in the pack the game made
 * and with the game's own items; no file of the game's is changed.
 *
 * The game's kit (its player.dat) is a dagger, leather armour, worn leather trousers, and a potion, a wand and a food
 * each chosen at random: the wand one of eleven, a greater fire wand of 4 charges as likely as a lesser missile wand of
 * 20. And in a slot whose tutorial has not been seen the game makes a player with nothing at all (Game's "READY PLAYER
 * ONE": level 2, 12 health), which is any slot never played in. So:
 *
 *   the wand     any wand but a lesser missile wand is taken out, and a lesser missile wand is there
 *   a blade      the game's iron dagger, in hand, if the player has no blade
 *   armour       the game's leather armour and worn leather trousers, worn, where nothing is worn there
 *   a potion     a health potion, known for what it is (the game's random potion is left beside it)
 *   food         bread (the game's random food is left beside it)
 *
 * The level and health the game gave are left as they are.
 */
final class OverworldKit {
    static final String WAND = "Lesser missile wand", BLADE = "Iron dagger", ARMOUR = "Leather armor", TROUSERS = "Leather pants", FOOD = "Bread";

    private OverworldKit() {
    }

    /** What was seen to in the last Adventure begun in this run of the game, for the log and /story. */
    static String last = "";

    /** A new Adventure: the player's kit seen to. */
    static void begin(Player p) {
        ItemManager m = Game.GetItemManager();
        if (p == null || m == null) return;
        List<String> out = new ArrayList<String>(), in = new ArrayList<String>();
        try {
            if (p.inventory.size < p.inventorySize) for (int i = p.inventory.size; i < p.inventorySize; i++) p.inventory.add(null);
            boolean wand = false;
            for (int i = 0; i < p.inventory.size; i++) {
                Item it = p.inventory.get(i);
                if (!(it instanceof Wand)) continue;
                if (WAND.equalsIgnoreCase(it.name)) wand = true;
                else {
                    out.add(it.name);
                    p.removeFromInventory(it);
                }
            }
            if (OverworldRewards.best(p, OverworldRewards.MELEE) == null) {
                Item blade = make(m, BLADE, Item.ItemCondition.normal);
                if (blade != null && p.addToInventory(blade, false)) {
                    if (p.GetHeldItem() == null) p.equip(blade, false);
                    in.add(blade.name);
                }
            }
            if (!wand) put(p, make(m, WAND, Item.ItemCondition.normal), in);
            wear(p, make(m, ARMOUR, Item.ItemCondition.normal), in);
            wear(p, make(m, TROUSERS, Item.ItemCondition.worn), in);
            boolean health = false, food = false;
            for (int i = 0; i < p.inventory.size; i++) {
                Item it = p.inventory.get(i);
                health |= it instanceof Potion && ((Potion) it).potionType == Potion.PotionType.health;
                food |= it != null && FOOD.equalsIgnoreCase(it.name);
            }
            if (!health) {
                OverworldRewards.Reward r = new OverworldRewards.Reward();
                r.name = "potion:health";
                put(p, OverworldRewards.make(r), in);
            }
            if (!p.discoveredPotions.contains(Potion.PotionType.health, true)) p.discoveredPotions.add(Potion.PotionType.health);
            if (!food) put(p, make(m, FOOD, Item.ItemCondition.normal), in);
            Game.RefreshUI();
        } catch (Throwable problem) {
            Main.log("the kit could not be seen to: " + problem);
            Main.trace(problem);
        }
        last = (out.isEmpty() ? "nothing taken" : "taken: " + String.join(", ", out)) + "; " + (in.isEmpty() ? "nothing given" : "given: " + String.join(", ", in));
        Main.log("a new Adventure's kit, " + last);
    }

    /** For /story: what of the kit the player has now. */
    static String has(Player p) {
        int wands = 0, others = 0, health = 0, bread = 0;
        for (int i = 0; i < p.inventory.size; i++) {
            Item it = p.inventory.get(i);
            if (it instanceof Wand && WAND.equalsIgnoreCase(it.name)) wands++;
            else if (it instanceof Wand) others++;
            if (it instanceof Potion && ((Potion) it).potionType == Potion.PotionType.health) health++;
            if (it != null && FOOD.equalsIgnoreCase(it.name)) bread++;
        }
        Item held = p.GetHeldItem(), blade = OverworldRewards.best(p, OverworldRewards.MELEE);
        return "{\"missileWands\":" + wands + ",\"otherWands\":" + others + ",\"blade\":" + DevServer.quote(blade == null ? "" : blade.name) + ",\"held\":" + DevServer.quote(held == null ? "" : held.name)
                + ",\"body\":" + DevServer.quote(worn(p, "ARMOR")) + ",\"legs\":" + DevServer.quote(worn(p, "PANTS")) + ",\"healthPotions\":" + health
                + ",\"healthKnown\":" + p.discoveredPotions.contains(Potion.PotionType.health, true) + ",\"bread\":" + bread + ",\"level\":" + p.level + ",\"maxHp\":" + p.getMaxHp() + "}";
    }

    private static String worn(Player p, String place) {
        Item it = p.equippedItems.get(place);
        return it == null ? "" : it.name;
    }

    private static Item make(ItemManager m, String name, Item.ItemCondition condition) {
        Item it = m.FindItem(name, condition);
        if (it == null) Main.log("the game has no " + name + " for the kit");
        else it.identified = true;
        return it;
    }

    private static void put(Player p, Item it, List<String> said) {
        if (it != null && p.addToInventory(it, false)) said.add(it.name);
    }

    /** Worn, if nothing is worn in its place and nothing for that place is carried. */
    private static void wear(Player p, Item it, List<String> said) {
        if (it == null || p.equippedItems.get(it.equipLoc) != null) return;
        for (int i = 0; i < p.inventory.size; i++) {
            Item have = p.inventory.get(i);
            if (have instanceof com.interrupt.dungeoneer.entities.items.Armor && it.equipLoc != null && it.equipLoc.equals(have.equipLoc)) return;
        }
        p.equipArmor(it);
        said.add(it.name);
    }
}
