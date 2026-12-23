package delverfloors;

import com.badlogic.gdx.Gdx;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Armor;
import com.interrupt.dungeoneer.entities.items.Potion;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * For the tests only (/spar): a fight fought out, to say whether what an Adventure's player has by then is enough. The
 * player's own blade, armour and life, and the monsters' own blows and wits; only the hand is made up, and it is a plain
 * one: it turns to the nearest, walks up at the game's pace, charges each blow in full and lets go a moment after the
 * other is within reach, and never steps back, blocks, shoots or casts. A person who does any of that comes off better.
 *
 * The player can't die of it: their life is raised while it lasts, what it cost is counted against the life they came
 * with, and that life (less the cost, 1 at least) is given back after.
 */
final class OverworldSpar {
    static final String ID = "dfo-spar";
    /** Seconds from the other coming within reach, the blow charged, to letting go. */
    private static final float SLOW = 0.25f;
    /** Life lent for the fight, and what a health potion mends (the game's gives 4 to 8, and never past the most). */
    private static final int SPARE = 1000, SIP = 5;

    private final Map<String, String> ask;
    private final List<Monster> foes = new ArrayList<Monster>();
    private int life, came, most, lost, lastHp, blows, drunk, potions, level, exp;
    private float time, charge, ready, sip, first = -1f;
    private boolean begun, god;
    String body;

    OverworldSpar(Map<String, String> ask) {
        this.ask = ask;
    }

    private float number(String key, float otherwise) {
        try {
            return ask.containsKey(key) ? Float.parseFloat(ask.get(key)) : otherwise;
        } catch (NumberFormatException e) {
            return otherwise;
        }
    }

    /**
     * What the player carries put on as a person would: the best of each place of armour worn, the best blade in hand.
     * For /spar and for the test, whose player opens no pack.
     */
    static void wear(Player p) {
        for (String slot : new String[] {"ARMOR", "PANTS", "HAT", "OFFHAND", "RING", "AMULET"}) {
            Item best = OverworldRewards.best(p, slot);
            if (best instanceof Armor && p.equippedItems.get(slot) != best) p.equipArmor(best);
        }
        Item blade = OverworldRewards.best(p, OverworldRewards.MELEE);
        p.handAnimation = null;   // (nothing is changed for another in the middle of a blow)
        p.handAnimateTimer = 0f;
        if (blade != null && p.GetHeldItem() != blade) p.equip(blade, false);
        Game.RefreshUI();
    }

    /** One frame; true when it is over (body then says how it went). */
    boolean step(Main main, Game g) {
        Level l = g.level;
        Player p = g.player;
        if (!begun) {
            begun = true;
            if (ask.containsKey("pack")) {
                // Stood with these things and no others, to measure what each step of the climb is worth.
                OverworldKit.begin(p);
                OverworldRewards.give(p, OverworldRewards.Reward.read(ask.get("pack")));
            }
            if (ask.containsKey("wear")) wear(p);
            String kind = ask.get("monsters");
            if (kind != null) put(l, p, kind, ask.containsKey("theme") ? ask.get("theme") : "DUNGEON", (int) number("n", 3f), number("from", 6f));
            else for (int i = 0; i < l.entities.size; i++) {
                Entity e = l.entities.get(i);
                if (e instanceof Monster && e.isActive && ((Monster) e).hp > 0 && e.id != null && e.id.equals(ask.get("id"))) foes.add((Monster) e);
            }
            if (ask.containsKey("wear") && foes.isEmpty() && !ask.containsKey("id") && kind == null) {
                body = OverworldKit.has(p);
                return true;
            }
            came = foes.size();
            life = Math.min(p.hp, p.getMaxHp());
            most = p.maxHp;
            level = p.level;
            exp = p.exp;
            god = p.godMode;
            p.godMode = false;
            p.maxHp = most + SPARE;
            p.hp = p.maxHp;
            lastHp = p.hp;
            potions = (int) number("potions", 0f);
            main.holdPlace = false;
            main.holdLook = true;
            return false;
        }
        float dt = Math.min(0.083f, Gdx.graphics.getRawDeltaTime());
        time += dt;
        // What the last frame cost (a level gained in the fight fills the life the game keeps: not counted as mended).
        if (p.hp < lastHp) {
            lost += lastHp - p.hp;
            if (first < 0f) first = time;
        }
        lastHp = p.hp;
        Monster near = null;
        double d = Double.MAX_VALUE;
        int left = 0;
        for (Monster m : foes) {
            if (!m.isActive || m.hp <= 0) continue;
            left++;
            double each = Math.hypot(m.x - p.x, m.y - p.y);
            if (each < d) {
                d = each;
                near = m;
            }
        }
        boolean dead = lost >= life + SIP * drunk;
        if (near == null || dead || time > number("seconds", 90f)) return over(main, p, left, dead);
        main.heldRot = Main.rotFor((float) Math.toDegrees(Math.atan2(near.y - p.y, near.x - p.x)));
        // Looking at its middle, up or down a slope.
        main.heldYrot = (float) Math.max(-0.6, Math.min(0.6, Math.atan2(near.z + near.collision.z * 0.5f - (p.z + p.eyeHeight + 0.3f), Math.max(0.5, d))));
        float reach = p.GetHeldItem() instanceof com.interrupt.dungeoneer.entities.items.Weapon ? ((com.interrupt.dungeoneer.entities.items.Weapon) p.GetHeldItem()).reach : 0f;
        double strike = reach * 1.2 + near.collision.x;
        boolean close = d <= Math.max(strike * 0.8, 0.5);
        main.walking = true;
        main.walkXa = close ? 0f : (float) ((near.x - p.x) / d * 0.05);
        main.walkYa = close ? 0f : (float) ((near.y - p.y) / d * 0.05);
        if (sip > 0f) {
            sip -= dt;
            return false;
        }
        if (potions > drunk && life + SIP * drunk - lost <= 3) {
            // A second's work, with no blow struck.
            drunk++;
            sip = 1f;
            charge = 0f;
            return false;
        }
        if (p.handAnimateTimer > 0f) return false;
        charge += dt * 60f;
        if (charge < p.attackChargeTime || d > strike) {
            if (d > strike) ready = 0f;
            return false;
        }
        ready += dt;
        if (ready < SLOW) return false;
        p.attackCharge = p.attackChargeTime;
        p.hasAttacked = false;
        blows++;
        charge = 0f;
        ready = 0f;
        return false;
    }

    private boolean over(Main main, Player p, int left, boolean dead) {
        main.walking = false;
        main.heldYrot = 0f;
        p.xa = 0f;
        p.ya = 0f;
        int gained = p.level - level;
        p.maxHp = Math.max(1, p.maxHp - SPARE);
        p.hp = Math.max(1, Math.min(p.getMaxHp(), life + SIP * drunk - lost));
        p.godMode = god;
        if (ask.containsKey("monsters")) for (Monster m : foes) m.isActive = false;
        if ("0".equals(ask.get("exp"))) {
            // Fought to be measured, again and again: the player is left as they were.
            p.level = level;
            p.exp = exp;
            p.maxHp = most;
            p.hp = life;
        }
        Item held = p.GetHeldItem();
        body = String.format(Locale.ROOT, "{\"foes\":%d,\"left\":%d,\"won\":%b,\"died\":%b,\"life\":%d,\"lost\":%d,\"drunk\":%d,\"blows\":%d,\"seconds\":%.1f,\"firstHurt\":%.1f,\"levels\":%d,\"armour\":%d,\"held\":%s}",
                came, left, left == 0 && came > 0, dead, life, lost, drunk, blows, time, first, gained, p.GetArmorClass(), DevServer.quote(held == null ? "" : held.GetName()));
        return true;
    }

    /** Monsters of the game's put on open ground round the player, at level 1 as the first ones met are, all of them roused. */
    private void put(Level l, Player p, String kind, String theme, int n, float from) {
        MonsterManager mm = Game.GetMonsterManager();
        for (int k = 0; k < 400 && foes.size() < n; k++) {
            double a = k * 2.4 + foes.size(), far = from + (k % 5) * 0.5;
            float x = (float) Math.floor(p.x + Math.cos(a) * far) + 0.5f, y = (float) Math.floor(p.y + Math.sin(a) * far) + 0.5f;
            Tile t = l.getTileOrNull((int) x, (int) y);
            if (t == null || t.renderSolid || t.blockMotion || t.data != null && t.data.isWater || !l.canSee(p.x, p.y, x, y)) continue;
            boolean near = false;
            for (Monster m : foes) near |= Math.hypot(m.x - x, m.y - y) < 1.5;
            if (near) continue;
            Monster m = mm.GetMonster(theme, kind);
            if (m == null) return;
            m.x = x;
            m.y = y;
            m.z = t.getFloorHeight(x, y) + 0.5f;
            m.Init(l, 1);
            if (!m.isActive || l.checkEntityCollision(x, y, m.z, m.collision, m) != null) continue;
            m.id = ID;
            l.SpawnEntity(m);
            m.alerted = true;
            foes.add(m);
        }
    }
}
