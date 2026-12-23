package delverfloors;

import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Armor;
import com.interrupt.dungeoneer.entities.items.Potion;
import com.interrupt.dungeoneer.entities.items.Weapon;
import com.interrupt.dungeoneer.game.Game;

import java.util.ArrayList;
import java.util.List;

/**
 * What a new Adventure's player sets out with: nothing. Everything they come to have is earned in the land, from the
 * elder's first job on (OverworldWood.chores: a worn dagger, a sword, potions, a bow, armour), then from the first
 * lairs, the board and the traders. Seen to as the Adventure begins (Main.install); no file of the game's is changed,
 * and Delver as it comes, a Custom Game and a co-op run keep the game's own start.
 *
 * The game makes one of two players. In a slot whose tutorial has been seen, its kit (player.dat): level 1, 8 health, a
 * dagger, leather armour and trousers, and a potion, a wand and a food by its dice. In a slot never played in, one with
 * nothing at level 2 with 12 health. Both also have the slot's gold: 40 in a new one, and after a game that ended there
 * all the gold that game ended with, which bought a weapon in the town at once. Here both begin the same:
 *
 *   the pack     empty, nothing worn, nothing in hand, no kind of potion known, no gold
 *   the player   level 1, 8 health, no experience, as the game's own kit player is
 *
 * The size of the pack is left as the game gave it (a slot may have bought bigger bags in Delver).
 */
final class OverworldKit {
    /** The game's names for the things the first jobs and the tests speak of. */
    static final String BLADE = "Iron dagger", ARMOUR = "Leather armor", FOOD = "Bread";
    static final int LEVEL = 1, HEALTH = 8;

    private OverworldKit() {
    }

    /** What was seen to in the last Adventure begun in this run of the game, for the log and /story. */
    static String last = "";

    /** A new Adventure: the player's kit, gold and level taken back to nothing. */
    static void begin(Player p) {
        if (p == null) return;
        List<String> out = new ArrayList<String>();
        int gold = p.gold, level = p.level, health = p.maxHp;
        try {
            for (int i = 0; i < p.inventory.size; i++) {
                Item it = p.inventory.get(i);
                if (it == null) continue;
                out.add(it.name);
                p.removeFromInventory(it);
            }
            for (Item it : p.equippedItems.values()) if (it != null) out.add(it.name);
            p.equippedItems.clear();
            p.startingInventory.clear();
            for (int i = p.inventory.size; i < p.inventorySize; i++) p.inventory.add(null);
            p.heldItem = null;
            p.selectedBarItem = null;
            p.discoveredPotions.clear();
            p.keys = 0;
            p.gold = 0;
            p.level = LEVEL;
            p.exp = 0;
            p.maxHp = HEALTH;
            p.hp = HEALTH;
            Game.RefreshUI();
            if (Game.hud != null) Game.hud.refreshEquipLocations();
        } catch (Throwable problem) {
            Main.log("the kit could not be seen to: " + problem);
            Main.trace(problem);
        }
        last = "taken: " + (out.isEmpty() ? "nothing" : String.join(", ", out)) + "; " + gold + " gold; from level " + level + " with " + health + " health to level " + p.level + " with " + p.maxHp;
        Main.log("a new Adventure begins with nothing, " + last);
    }

    /**
     * A blade lent by the elder to a player who has none and needs one, so a dagger thrown away or lost is no dead end:
     * his logs are asked for and there is nothing to fell a tree with, or there is no weapon of any kind left. Never before
     * the first job has been paid, which is what pays the first. What he says, or null.
     */
    static String lend(Player p, List<OverworldQuests.Quest> all) {
        boolean logs = false;
        for (OverworldQuests.Quest q : all) {
            if (q.state < 2 && OverworldWood.chore(q) && q.item.startsWith(BLADE + '^')) return null;
            logs |= q.state == 1 && OverworldWood.LOG.equals(q.what);
        }
        if (OverworldRewards.best(p, OverworldRewards.MELEE) != null || !logs && armed(p)) return null;
        String given = OverworldRewards.give(p, OverworldRewards.Reward.read(OverworldRewards.of(BLADE, Item.ItemCondition.worn, 1)));
        if (given.isEmpty()) return null;
        Main.log("the elder lends the player " + given);
        return "\"You have nothing to cut with? Here, I have another. Try to keep hold of this one.\" The elder gives you " + given + ".";
    }

    private static boolean armed(Player p) {
        for (int i = 0; i < p.inventory.size; i++) if (p.inventory.get(i) instanceof Weapon) return true;
        return false;
    }

    /** For /story: what the player has now, of all a kit might be. */
    static String has(Player p) {
        int carried = 0, weapons = 0, potions = 0, bread = 0;
        StringBuilder worn = new StringBuilder();
        for (int i = 0; i < p.inventory.size; i++) {
            Item it = p.inventory.get(i);
            if (it == null) continue;
            carried++;
            if (it instanceof Weapon) weapons++;
            if (it instanceof Potion) potions++;
            if (FOOD.equalsIgnoreCase(it.name)) bread++;
        }
        for (Item it : p.equippedItems.values()) if (it instanceof Armor) worn.append(worn.length() > 0 ? ", " : "").append(it.name);
        Item held = p.GetHeldItem(), blade = OverworldRewards.best(p, OverworldRewards.MELEE);
        return "{\"carried\":" + carried + ",\"weapons\":" + weapons + ",\"blade\":" + DevServer.quote(blade == null ? "" : blade.GetName()) + ",\"held\":" + DevServer.quote(held == null ? "" : held.GetName())
                + ",\"worn\":" + DevServer.quote(worn.toString()) + ",\"potions\":" + potions + ",\"potionsKnown\":" + p.discoveredPotions.size + ",\"bread\":" + bread + ",\"gold\":" + p.gold
                + ",\"level\":" + p.level + ",\"exp\":" + p.exp + ",\"hp\":" + p.hp + ",\"maxHp\":" + p.getMaxHp() + ",\"armour\":" + p.GetArmorClass() + "}";
    }
}
