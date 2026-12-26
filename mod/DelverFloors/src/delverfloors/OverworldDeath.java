package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Base64Coder;
import com.interrupt.dungeoneer.Audio;
import com.interrupt.dungeoneer.entities.AmbientSound;
import com.interrupt.dungeoneer.entities.DynamicLight;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.ParticleEmitter;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.Sprite;
import com.interrupt.dungeoneer.entities.items.Bow;
import com.interrupt.dungeoneer.entities.items.Gun;
import com.interrupt.dungeoneer.entities.items.ItemStack;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.entities.items.Weapon;
import com.interrupt.dungeoneer.entities.projectiles.Missile;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredWarp;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.animation.lerp3d.LerpFrame;
import com.interrupt.dungeoneer.gfx.animation.lerp3d.LerpedAnimation;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.MonsterManager;
import com.interrupt.utils.JsonUtil;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * What a death is in an Adventure, chosen as it is begun (FloorsMenu's window; Settings.death):
 *
 *   one     One Life: the game's own way. A death ends the Adventure and its save.
 *   found   Lost and Found: the player wakes by the fire they last rested at. The pack, the gold and the experience won
 *           since the last level stay where they fell, to be fetched; falling again first loses them for good. What is
 *           worn, the weapon in hand (and its arrows), the keys and what is in the strongbox (OverworldStore) are kept. Resting, and a death, bring back the
 *           monsters killed in the places behind the entrances (never a guardian).
 *   safe    Safe Return: the player wakes by that fire with everything they had, and what is killed stays dead.
 *
 * The rule is written on the player as the Adventure begins (seenMessages, saved with them). With One Life the land has no fires and nothing
 * here does anything.
 *
 * The game ends a game in two steps: the frame the player's life is gone it lays them down (Player.die, which drops what
 * is in hand), and once that has played out it ends the game and deletes the save. Main asks here before the game's turn
 * each frame, so what is lost is taken before the first step, and the player is stood up again before the second.
 *
 * A thing asked for by a quest is never lost for good: it goes with the pack, and from the last place to the new one when
 * the player falls again. The places what was lost lies in can't fall in (OverworldOpenings) while it is there.
 */
final class OverworldDeath {
    static final String ONE = "one", FOUND = "found", SAFE = "safe";
    /** What the player remembers: the rule, the fire last rested at, how often monsters have been brought back, fallen and not yet woken, what was lost. */
    private static final String RULE = "dfo-death", REST = "dfo-fire", TURN = "dfo-turn", FALLEN = "dfo-fallen", LOST = "dfo-lost";
    /** The ids of the fires' triggers, what was lost where it lies, and the list of monsters in a place behind an entrance. */
    static final String FIRE = "dfo-fire-", GRAVE = "dfo-grave", ROSTER = "dfo-roster";
    /** The place of a death outdoors, where the others have their entrance's key. */
    private static final String LAND = "land";
    /** How near the lost things are taken back by walking, and how near a monster may not be brought back. */
    private static final float REACH = 0.9f, CLEAR = 4f;

    private OverworldDeath() {
    }

    static boolean known(String rule) {
        return ONE.equals(rule) || FOUND.equals(rule) || SAFE.equals(rule);
    }

    static String title(String rule) {
        return FOUND.equals(rule) ? "Lost and Found" : SAFE.equals(rule) ? "Safe Return" : "One Life";
    }

    /** The rule this player lives by. */
    static String rule(Player p) {
        String rule = p == null ? null : p.seenMessages.get(RULE);
        return known(rule) ? rule : ONE;
    }

    /** Whether a death is not the end for this player. */
    static boolean wakes(Player p) {
        return !ONE.equals(rule(p));
    }

    /** A new Adventure: its rule written on the player. */
    static void begin(Player p, Settings s) {
        p.seenMessages.put(RULE, known(s.death) ? s.death : ONE);
        Main.log("death in this Adventure: " + title(s.death));
    }

    /** What a new game after this one is to be (begun again after a death): an Adventure with the same rule, in a new land. */
    static Settings again(Game g) {
        Settings s = FloorsMenu.adventureSettings();
        s.death = rule(g.player);
        return s;
    }

    // ------------------------------------------------------------------------------------------------ the fires

    /** A fire to rest by. */
    static final class Fire {
        Trigger trigger;
        /** What it is by: "the town", "the hermit's camp", or empty for an entrance (named by what is there now). */
        String by = "";
        float x, y, standX, standY;

        /** Where it is, in words. */
        String place(Level level) {
            if (!by.isEmpty()) return by;
            TriggeredWarp near = null;
            for (TriggeredWarp w : Overworld.warps(level)) if (near == null || Math.hypot(w.x - x, w.y - y) < Math.hypot(near.x - x, near.y - y)) near = w;
            return near == null || Math.hypot(near.x - x, near.y - y) > 16 ? "the fallen rocks" : near.levelName;
        }
    }

    /**
     * With the land, unless a death ends the Adventure: the fire in the town's square, a fire by every entrance (the sealed
     * ones too, for when they open), and the hermit's and the woodsmen's fires made ones to rest by.
     */
    static void build(OverworldLand l, String rule) {
        if (!known(rule) || ONE.equals(rule)) return;
        int n = 0;
        StringBuilder said = new StringBuilder();
        List<Object[]> wanted = new ArrayList<Object[]>();
        // The town's burns in every Adventure (OverworldCamp): here it is made one to rest by.
        float tx = l.townX + 0.5f + OverworldCamp.X, ty = l.townY + 0.5f + OverworldCamp.Y;
        l.level.entities.add(trigger(l, n++, "the town", tx, ty, tx + OverworldCamp.WAKE_X, ty + OverworldCamp.WAKE_Y));
        l.blocked[l.sq((int) Math.floor(tx + OverworldCamp.WAKE_X), (int) Math.floor(ty + OverworldCamp.WAKE_Y))] = true;
        said.append(String.format(Locale.ROOT, " (%d, %d)", (int) Math.floor(tx), (int) Math.floor(ty)));
        for (Overworld.Entrance e : l.o.entrances) wanted.add(new Object[] {"", e.x + 3, e.y + 7, e.x, e.y + 6});
        for (Object[] w : wanted) {
            int wx = (Integer) w[1], wy = (Integer) w[2], ax = (Integer) w[3], ay = (Integer) w[4];
            int[] at = spot(l, wx, wy, ax, ay);
            if (at == null) {
                Main.log("no room for a fire by (" + ax + ", " + ay + ")");
                continue;
            }
            float x = at[0] + 0.5f, y = at[1] + 0.5f, g = l.mean(at[0], at[1]);
            l.prop("Generator", "Campfire", x, y, g, 0f, true);
            l.level.entities.add(new Light(x, y, g + 0.9f, new Color(1f, 0.6f, 0.3f, 1f), 5f, false, false));
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) l.clean[l.sq(at[0] + dx, at[1] + dy)] = true;
            l.level.entities.add(trigger(l, n++, (String) w[0], x, y, at[2] + 0.5f, at[3] + 0.5f));
            l.blocked[l.sq(at[2], at[3])] = true;   // nothing grows where the player wakes
            said.append(String.format(Locale.ROOT, " (%d, %d)", at[0], at[1]));
        }
        OverworldBoard.Record board = OverworldBoard.record(l.level);
        if (board != null && board.hermit != null) {
            int hx = Main.number(board.hermit[0], 0), hy = Main.number(board.hermit[1], 0);
            l.level.entities.add(trigger(l, n++, "the hermit's camp", hx + 0.5f, hy + 1.1f, hx + 0.4f, hy + 1.95f));
        }
        for (int[] p : l.places) {
            if (p[2] != OverworldLand.CAMP) continue;
            float g = l.mean(p[0], p[1]);
            l.prop("Generator", "Campfire", p[0] + 1f, p[1] + 0.8f, g, 0f, false);   // the woodsman's logs, lit
            l.level.entities.add(trigger(l, n++, "the woodsman's camp", p[0] + 1f, p[1] + 0.8f, p[0] + 0.05f, p[1] + 0.8f));
        }
        Main.log("fires to rest by: " + n + ", new ones at" + said);
    }

    private static Trigger trigger(OverworldLand l, int n, String by, float x, float y, float standX, float standY) {
        // From the lower of the fire's ground and the player's, up to over the higher: on a slope the game looks for it there.
        float there = l.level.getTile((int) x, (int) y).getFloorHeight(x, y), stand = l.level.getTile((int) standX, (int) standY).getFloorHeight(standX, standY);
        float ground = Math.min(there, stand);
        Trigger t = new Trigger();
        t.id = FIRE + n;
        t.triggerType = Trigger.TriggerType.USE;
        t.useVerb = "Rest by the fire";
        t.triggersId = null;
        t.triggerResets = true;
        t.triggerResetTime = 0.4f;
        t.hidden = true;
        t.isSolid = true;
        t.collision.set(0.3f, 0.3f, 0.9f + Math.abs(there - stand));
        t.x = x;
        t.y = y;
        t.z = ground + 0.5f;
        t.triggerValue = by + '|' + standX + '|' + standY;
        return t;
    }

    /** Whether a fire could burn on a square, or the player stand on it. */
    static boolean free(OverworldLand l, int x, int y, boolean town) {
        if (!l.inside(x, y, 2)) return false;
        int i = l.sq(x, y);
        byte b = l.biome[i];
        Tile t = l.level.tiles[i];
        return !l.blocked[i] && !l.river[i] && !l.wet(x, y) && b != OverworldLand.BUILT && b != OverworldLand.WATER && (town || b != OverworldLand.TOWN)
                && t != null && !t.renderSolid && !t.blockMotion;
    }

    /**
     * The square for a fire nearest a place wanted: walked to from a square by it in a few steps, level and clear all
     * round, off the road, with nothing standing close and no tree over it; and the square beside it to wake on, on the
     * side one comes from. Null if there is none.
     */
    private static int[] spot(OverworldLand l, int wx, int wy, int ax, int ay) {
        int N = l.N, sx = -1, sy = -1;
        for (int d = 0; d <= 4 && sx < 0; d++) for (int s = -1; s <= 1 && sx < 0; s += 2) if (free(l, ax + s * (d / 2), ay + (d + 1) / 2, false)) {
            sx = ax + s * (d / 2);
            sy = ay + (d + 1) / 2;
        }
        if (sx < 0) return null;
        List<float[]> things = new ArrayList<float[]>();
        for (Array<Entity> list : Dungeon.lists(l.level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e instanceof Light || e.z < -20f || Math.hypot(e.x - sx, e.y - sy) > 20) continue;
            String mesh = e instanceof Model ? ((Model) e).meshFile : null;
            things.add(new float[] {e.x, e.y, mesh != null && (mesh.endsWith("tree.obj") || mesh.endsWith("pine.obj")) ? 2.6f : 1.5f});
        }
        int[] steps = new int[N * N];
        ArrayDeque<int[]> open = new ArrayDeque<int[]>();
        steps[l.sq(sx, sy)] = 1;
        open.add(new int[] {sx, sy});
        int[] best = null;
        float least = Float.MAX_VALUE;
        int[] dx = {1, -1, 0, 0}, dy = {0, 0, 1, -1};
        while (!open.isEmpty()) {
            int[] c = open.poll();
            int i = l.sq(c[0], c[1]);
            float score = (float) Math.hypot(c[0] - wx, c[1] - wy);
            if (score < least && clear(l, c[0], c[1], ax, things)) {
                least = score;
                int side = 0;
                for (int k = 1; k < 4; k++) if (Math.hypot(c[0] + dx[k] - ax, c[1] + dy[k] - ay) < Math.hypot(c[0] + dx[side] - ax, c[1] + dy[side] - ay)) side = k;
                best = new int[] {c[0], c[1], c[0] + dx[side], c[1] + dy[side]};
            }
            if (steps[i] > 12) continue;
            for (int k = 0; k < 4; k++) {
                int nx = c[0] + dx[k], ny = c[1] + dy[k];
                if (!free(l, nx, ny, false) || steps[l.sq(nx, ny)] > 0 || !l.sameStep(i, l.sq(nx, ny))) continue;
                steps[l.sq(nx, ny)] = steps[i] + 1;
                open.add(new int[] {nx, ny});
            }
        }
        return best;
    }

    private static boolean clear(OverworldLand l, int x, int y, int ax, List<float[]> things) {
        int i = l.sq(x, y);
        if (l.biome[i] == OverworldLand.ROAD) return false;
        if (Math.abs(x - ax) < 2) return false;   // not in the middle of the way in
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            if (!free(l, x + dx, y + dy, false) || !l.sameStep(i, l.sq(x + dx, y + dy)) || Math.abs(l.mean(x + dx, y + dy) - l.mean(x, y)) > 0.4f) return false;
        }
        for (float[] t : things) if (Math.hypot(t[0] - x - 0.5f, t[1] - y - 0.5f) < t[2]) return false;
        return true;
    }

    private static Level firesIn;
    private static List<Fire> fires = new ArrayList<Fire>();
    private static Trigger answered;

    /** The fires of the outdoor level. */
    static List<Fire> fires(Level level) {
        if (firesIn == level) return fires;
        firesIn = level;
        answered = null;
        fires = new ArrayList<Fire>();
        for (int i = 0; level != null && i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!(e instanceof Trigger) || e.id == null || !e.id.startsWith(FIRE)) continue;
            Fire f = new Fire();
            f.trigger = (Trigger) e;
            f.x = e.x;
            f.y = e.y;
            f.standX = e.x;
            f.standY = e.y + 1f;
            String[] v = String.valueOf(f.trigger.triggerValue).split("\\|", -1);
            if (v.length == 3) {
                f.by = v[0];
                f.standX = Float.parseFloat(v[1]);
                f.standY = Float.parseFloat(v[2]);
            }
            fires.add(f);
        }
        for (int i = 0; i < fires.size(); i++) if (OverworldCastle.FIRE.equals(fires.get(i).trigger.id)) {
            fires.add(fires.remove(i));   // last, though it was put in first: the others keep the numbers they had
            break;
        }
        return fires;
    }

    /** The fire the player wakes by: the last they rested at, or the town's. */
    private static Fire waking(Level level, Player p) {
        List<Fire> all = fires(level);
        String id = p.seenMessages.get(REST);
        for (Fire f : all) if (f.trigger.id.equals(id)) return f;
        for (Fire f : all) if ("the town".equals(f.by)) return f;
        return all.isEmpty() ? null : all.get(0);
    }

    /** The player rests: whole again, the fire remembered, the monsters below back (Lost and Found), and the game saved. */
    static void rest(Main main, Game g, Fire f) {
        Player p = g.player;
        boolean found = FOUND.equals(rule(p));
        p.seenMessages.put(REST, f.trigger.id);
        whole(p);
        if (found) turn(p);
        Game.flash(Color.BLACK, 45);
        String saved = save(main, g);
        Game.ShowMessage("You rest, and your wounds close.\nIf you fall, you will wake here." + (found ? "\nBelow, the dead stir again." : ""), 5f, 1f);
        Main.log("rested by the fire at " + f.place(g.level) + " (" + f.trigger.id + "), " + saved);
    }

    private static void turn(Player p) {
        p.seenMessages.put(TURN, String.valueOf(turnOf(p) + 1));
    }

    private static int turnOf(Player p) {
        return Main.number(p.seenMessages.get(TURN), 0);
    }

    /** Full health, and nothing ailing. */
    private static void whole(Player p) {
        p.clearStatusEffects();
        p.drunkMod = 0f;
        p.hp = p.getMaxHp();
    }

    /** The game saved, as its own menu saves it; how long it took, for the log. */
    private static String save(Main main, Game g) {
        long began = System.nanoTime();
        try {
            OverworldQuestWatch.save(main, g);
        } catch (Throwable problem) {
            Main.log("could not save by the fire: " + problem);
            return "not saved";
        }
        // The game stops a level's standing sounds (the fires') as it saves it, for good: it only saves one it is leaving.
        for (Array<Entity> list : Dungeon.lists(g.level)) for (int i = 0; i < list.size; i++) if (list.get(i) instanceof AmbientSound) list.get(i).editorStartPreview(g.level);
        return "saved in " + (System.nanoTime() - began) / 1000000L + " ms";
    }

    // ------------------------------------------------------------------------------------------------ what was lost

    /** One thing left behind. */
    private static final class Thing {
        int slot = -1;
        String name = "", data = "";
        boolean quest;
    }

    /** What was left where the player last fell. */
    static final class Lost {
        /** The travel key of the place (LAND outdoors), and its name. */
        String key = LAND, place = "";
        float x, y, z;
        int gold, exp;
        final List<Thing> things = new ArrayList<Thing>();

        boolean nothing() {
            return gold <= 0 && exp <= 0 && things.isEmpty();
        }

        String write() {
            StringBuilder out = new StringBuilder();
            out.append(key).append('|').append(place.replace('|', '/')).append('|').append(x).append('|').append(y).append('|').append(z).append('|').append(gold).append('|').append(exp);
            for (Thing t : things) out.append('\n').append(t.slot).append('|').append(t.quest ? 1 : 0).append('|').append(t.name.replace('|', '/').replace('\n', ' ')).append('|').append(t.data);
            return out.toString();
        }

        static Lost read(String text) {
            if (text == null || text.isEmpty()) return null;
            String[] lines = text.split("\n");
            String[] h = lines[0].split("\\|", -1);
            if (h.length != 7) return null;
            Lost l = new Lost();
            try {
                l.key = h[0];
                l.place = h[1];
                l.x = Float.parseFloat(h[2]);
                l.y = Float.parseFloat(h[3]);
                l.z = Float.parseFloat(h[4]);
                l.gold = Integer.parseInt(h[5]);
                l.exp = Integer.parseInt(h[6]);
                for (int i = 1; i < lines.length; i++) {
                    String[] f = lines[i].split("\\|", -1);
                    if (f.length != 4) continue;
                    Thing t = new Thing();
                    t.slot = Integer.parseInt(f[0]);
                    t.quest = "1".equals(f[1]);
                    t.name = f[2];
                    t.data = f[3];
                    l.things.add(t);
                }
            } catch (NumberFormatException wrong) {
                Main.log("what was lost can't be read: " + wrong);
                return null;
            }
            return l;
        }

        /** "80 gold, 5 things and what you had learned". */
        String summary() {
            List<String> parts = new ArrayList<String>();
            if (gold > 0) parts.add(gold + " gold");
            if (!things.isEmpty()) parts.add(things.size() == 1 ? things.get(0).name : things.size() + " things");
            if (exp > 0) parts.add(exp + " experience");
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) out.append(i == 0 ? "" : i == parts.size() - 1 ? " and " : ", ").append(parts.get(i));
            return out.toString();
        }

        /** The names of the things, for the quest log. */
        String names() {
            StringBuilder out = new StringBuilder();
            int shown = 0;
            for (Thing t : things) {
                if (shown == 8) break;
                out.append(shown++ > 0 ? ", " : "").append(t.name);
            }
            return out + (things.size() > shown ? " and " + (things.size() - shown) + " more" : "") + (things.isEmpty() ? "" : ".");
        }
    }

    private static String readFrom;
    private static Lost readAs;

    /** What the player has lying where they last fell, or null. */
    static Lost lost(Player p) {
        String text = p == null ? null : p.seenMessages.get(LOST);
        if (text == null) return null;
        if (text != readFrom) {   // asked every frame: read anew only when written anew
            readAs = Lost.read(text);
            readFrom = text;
        }
        return readAs;
    }

    /** Whether a place holds what the player lost. */
    static boolean holds(Player p, String key) {
        Lost l = lost(p);
        return l != null && l.key.equals(key);
    }

    /** What was lost, if it lies in the place the player is in. */
    static Lost lostHere(Player p) {
        Lost l = lost(p);
        String key = p == null ? null : p.getCurrentTravelKey();
        return l != null && l.key.equals(key != null && key.startsWith(Overworld.KEY) ? key : LAND) ? l : null;
    }

    /** Whether a thing of this name lies with what was lost. */
    static boolean holdsThing(Player p, String name) {
        Lost l = lost(p);
        if (l != null) for (Thing t : l.things) if (t.name.equals(name)) return true;
        return false;
    }

    /** The place the player is in: an entrance's travel key, or LAND. */
    private static String here(Game g) {
        return Overworld.inside(g) ? g.player.getCurrentTravelKey() : LAND;
    }

    /** An item as text, or null if it would not come back as it was. */
    static String pack(Item it) {
        try {
            String json = JsonUtil.toJson(it, Item.class);
            Item back = JsonUtil.fromJson(Item.class, json);
            if (back == null || back.getClass() != it.getClass() || !String.valueOf(back.name).equals(String.valueOf(it.name))) return null;
            if (it instanceof ItemStack && (((ItemStack) back).count != ((ItemStack) it).count || (((ItemStack) back).item == null) != (((ItemStack) it).item == null))) return null;
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DeflaterOutputStream out = new DeflaterOutputStream(bytes);
            out.write(json.getBytes("UTF-8"));
            out.close();
            return new String(Base64Coder.encode(bytes.toByteArray()));
        } catch (Throwable problem) {
            Main.log("the " + it.name + " can't be left behind: " + problem);
            return null;
        }
    }

    static Item unpack(String data) throws Exception {
        InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(Base64Coder.decode(data)));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] some = new byte[4096];
        for (int n; (n = in.read(some)) > 0; ) bytes.write(some, 0, n);
        return JsonUtil.fromJson(Item.class, new String(bytes.toByteArray(), "UTF-8"));
    }

    /** Whether something is asked for by a quest: the elder's keepsakes, parcels, and what the board has gathered. */
    private static boolean quest(String name) {
        for (String[][] kind : new String[][][] {OverworldQuests.THINGS, OverworldBoard.PARCELS, OverworldBoard.LYING, OverworldBoard.TROPHY, OverworldBoard.TABLET})
            for (String[] t : kind) if (t != null && t[0].equals(name)) return true;
        return false;
    }

    /** The weapon the player keeps: the one in hand, or if that is none, their best blade, bow or wand. */
    private static Item kept(Player p) {
        Item held = p.GetHeldItem();
        if (held instanceof Weapon) return held;
        Item best = null;
        for (String slot : new String[] {OverworldRewards.MELEE, OverworldRewards.RANGED, OverworldRewards.WAND}) if (best == null) best = OverworldRewards.best(p, slot);
        return p.inventory.contains(best, true) ? best : null;
    }

    /** The experience it took to come to a level (the game's own sum, Actor.getNextLevel, for the level before). */
    private static int floorOf(int level) {
        return Math.max(0, level - 1) * 4 * Math.max(0, level - 1) * 2;
    }

    /** The player's life is gone. With Lost and Found, what they carry is taken now, before the game lays them down. */
    private static void fall(Main main, Game g) {
        Player p = g.player;
        fellIn = g;
        waited = 0;
        String at = "";
        if (FOUND.equals(rule(p))) {
            Lost old = lost(p), now = new Lost();
            now.key = here(g);
            boolean known = safeIn == g.level;
            now.x = known ? safeX : p.x;
            now.y = known ? safeY : p.y;
            now.z = known ? safeZ : p.z - 0.5f;
            now.place = place(g, now);
            now.gold = Math.max(0, p.gold);
            now.exp = Math.max(0, p.exp - floorOf(p.level));
            Item keep = kept(p);
            List<Item> taken = new ArrayList<Item>();
            for (int i = 0; i < p.inventory.size; i++) {
                Item it = p.inventory.get(i);
                if (it == null || it == keep || it instanceof QuestItem || p.equippedItems.containsValue(it) || fits(it, keep)) continue;
                Thing t = new Thing();
                t.data = pack(it);
                if (t.data == null) continue;   // it stays with the player rather than be spoiled
                t.slot = i;
                t.name = String.valueOf(it.name);
                t.quest = quest(it.name);
                now.things.add(t);
                taken.add(it);
            }
            int gone = 0;
            if (old != null) for (Thing t : old.things) {
                if (!t.quest) {
                    gone++;
                    continue;
                }
                t.slot = -1;
                now.things.add(t);
            }
            boolean goneAny = old != null && (gone > 0 || old.gold > 0 || old.exp > 0);
            // Written down first: whatever goes wrong after, nothing is lost that isn't down.
            if (now.nothing()) p.seenMessages.remove(LOST);
            else p.seenMessages.put(LOST, now.write());
            for (Item it : taken) p.inventory.set(p.inventory.indexOf(it, true), null);
            p.gold = 0;
            p.exp -= now.exp;
            p.heldItem = keep == null ? null : Integer.valueOf(p.inventory.indexOf(keep, true));
            at = now.nothing() ? "" : "Your pack stays where you fell.";
            if (goneAny) at += (at.isEmpty() ? "" : "\n") + "What you left before is gone.";
            g.level.needsSaving = true;
            Main.log(String.format(Locale.ROOT, "the player fell in %s (%s) at (%.1f, %.1f, %.2f): left %s; kept %s%s", now.place, now.key, now.x, now.y, now.z,
                    now.nothing() ? "nothing" : now.summary(), keep == null ? "no weapon" : keep.name, goneAny ? "; what was left before is gone" : ""));
        } else Main.log("the player fell in " + here(g) + ", and loses nothing");
        // The game drops what is in hand as it lays the player down: nothing is, until they wake.
        bar = p.heldItem;
        p.selectedBarItem = null;
        p.seenMessages.put(FALLEN, "1");
        Map<String, Integer> c = OverworldLog.counts(p);
        c.put("falls", c.getOrDefault("falls", 0) + 1);
        OverworldLog.write(p, c);
        Game.RefreshUI();
        Game.ShowMessage(at.isEmpty() ? "You fall." : "You fall.\n" + at, 4f, 1f);
    }

    /** Whether a stack is what the weapon kept shoots. */
    private static boolean fits(Item it, Item weapon) {
        if (!(it instanceof ItemStack)) return false;
        if (weapon instanceof Bow) return ((ItemStack) it).item instanceof Missile;
        return weapon instanceof Gun && ((ItemStack) it).stackType != null && ((ItemStack) it).stackType.equals(((Gun) weapon).ammoType);
    }

    /** Where something lost lies, in words: "The Sunken Maze", or "the land north of the town". */
    private static String place(Game g, Lost l) {
        if (!LAND.equals(l.key)) {
            for (TriggeredWarp w : Overworld.warps(g.level)) if (l.key.equals(w.travelPath)) return w.levelName;
            String name = OverworldQuests.where(g, l.key);
            return "the dark".equals(name) || name.startsWith("this") ? "the place you were in" : name;
        }
        Trigger elder = OverworldQuests.elder(g.level);
        if (elder == null) return "the land";
        if (Math.hypot(l.x - elder.x, l.y - elder.y) < 16) return "the town";
        return "the land " + OverworldQuests.way(l.x - elder.x, l.y - elder.y) + " of the town";
    }

    // ------------------------------------------------------------------------------------------------ waking

    private static Game fellIn;
    private static int waited;
    /** What was in hand as the player fell. */
    private static Integer bar;

    /** The player has fallen: once they lie still, out of the place they fell in, to the fire. */
    private static void wake(Main main, Game g) {
        Player p = g.player;
        if (p.isDead && p.dyingAnimation != null && p.dyingAnimation.playing) {
            if (p.dyingAnimation != dying) p.dyingAnimation = dying = plain(p.dyingAnimation);
            return;
        }
        if (!p.isDead && p.hp <= 0 && fellIn == g && ++waited < 10) return;   // the game has yet to lay them down (a window is open)
        if (p.isDead || p.hp <= 0) {
            up(p);
            waited = 0;
        }
        if (Overworld.inside(g)) {
            // Saved as it is and left, as its own way out leaves it. The land is made ready over the next frames.
            Game.flash(Color.BLACK, 120);
            g.doLevelExit(null);
            return;
        }
        if (main.tower != g.level && ++waited < 600) return;
        Fire f = waking(g.level, p);
        if (main.tower == g.level && f != null) {
            float bearing = (float) Math.toDegrees(Math.atan2(f.y - f.standY, f.x - f.standX));
            main.place(p, 0, f.standX, f.standY, Float.NaN, bearing, -8f, false);
            if (Main.PLAY) main.holdLook = false;
        }
        p.xa = p.ya = p.za = 0f;
        whole(p);
        if (bar != null && fellIn == g && bar >= 0 && bar < p.inventory.size && p.inventory.get(bar) != null) p.selectedBarItem = bar;
        bar = null;
        p.seenMessages.remove(FALLEN);
        Lost l = lost(p);
        if (l != null) {
            l.place = place(g, l);
            p.seenMessages.put(LOST, l.write());
        }
        if (FOUND.equals(rule(p))) turn(p);
        safeIn = null;
        markedIn = null;
        OverworldStory.calm(g);
        Game.RefreshUI();
        Game.flash(Color.BLACK, 120);
        String saved = save(main, g);
        String by = f == null ? "in the land" : "by the fire " + ("the town".equals(f.by) ? "in " : "at ") + f.place(g.level);
        Game.ShowMessage("You wake " + by + "." + (l == null ? "" : "\nWhat you carried lies in\n" + l.place + "."), 7f, 1f);
        Main.log(String.format(Locale.ROOT, "the player woke %s at (%.1f, %.1f), %s", by, p.x, p.y, saved));
    }

    private static LerpedAnimation dying;

    /**
     * The game's fall to the ground, made to be saved: its own holds the curve it moves by, which is written with the player
     * and can't be read back, and a player saved as they fall was lost with all they had. This one goes by many small even
     * steps along the same curve instead.
     */
    private static LerpedAnimation plain(LerpedAnimation theirs) {
        int steps = 10;
        Array<LerpFrame> frames = new Array<LerpFrame>();
        LerpFrame from = theirs.frames.get(0), to = theirs.frames.get(1);
        for (int i = 0; i < steps; i++) {
            float t = Interpolation.pow4In.apply(i / (float) steps);
            frames.add(new LerpFrame(new Vector3(from.transform).lerp(to.transform, t), new Vector3(from.rotation).lerp(to.rotation, t), from.length / steps));
        }
        for (int i = 1; i < theirs.frames.size; i++) frames.add(theirs.frames.get(i));
        LerpedAnimation ours = new LerpedAnimation(frames);
        ours.play(theirs.speed);
        return ours;
    }

    /** Alive and on their feet. */
    private static void up(Player p) {
        p.isDead = false;
        p.dyingAnimation = null;
        whole(p);
        p.floating = false;
        p.xa = p.ya = p.za = 0f;
        p.screenshakeAmount = 0f;
    }

    // ------------------------------------------------------------------------------------------------ the lost things where they lie

    private static Level markedIn;
    private static Sprite bag;
    private static float bagZ;
    private static int frames;

    /** Arrived in a level: what was lost shown lying there if this is the place, and never otherwise (the level may have been saved with it). */
    private static void mark(Game g) {
        markedIn = g.level;
        unmark(g.level);
        Lost l = lost(g.player);
        if (l == null || !l.key.equals(here(g))) return;
        Tile t = g.level.getTileOrNull((int) Math.floor(l.x), (int) Math.floor(l.y));
        if (!Dungeon.open(t)) {
            // Not the level it was (the game made it anew): the nearest ground to stand on.
            int[] near = nearest(g.level, (int) Math.floor(l.x), (int) Math.floor(l.y));
            if (near == null) near = new int[] {(int) Math.floor(g.player.x), (int) Math.floor(g.player.y)};
            l.x = near[0] + 0.5f;
            l.y = near[1] + 0.5f;
            l.z = g.level.getTile(near[0], near[1]).getFloorHeight(l.x, l.y);
            g.player.seenMessages.put(LOST, l.write());
            Main.log("what was lost was in rock, and is put at the nearest ground (" + near[0] + ", " + near[1] + ")");
        }
        bagZ = l.z + 0.43f;
        bag = new Sprite(l.x, l.y, bagZ, 58, false);
        bag.spriteAtlas = "item";
        bag.artType = Entity.ArtType.item;
        bag.isDynamic = true;
        bag.floating = true;
        bag.fullbrite = true;
        bag.id = GRAVE;
        g.level.SpawnEntity(bag);
        DynamicLight glow = new DynamicLight(l.x, l.y, l.z + 0.9f, 3f, new Vector3(0.45f, 0.65f, 1f));
        glow.lightType = DynamicLight.LightType.sin_slight;
        glow.id = GRAVE;
        g.level.SpawnEntity(glow);
        ParticleEmitter motes = new ParticleEmitter();
        motes.x = l.x;
        motes.y = l.y;
        motes.z = l.z + 0.45f;
        motes.id = GRAVE;
        motes.particleStartTex = motes.particleEndTex = 18;
        motes.particleColor = new Color(0.55f, 0.75f, 1f, 1f);
        motes.particleSpawnCount = 1;
        motes.particleSpawnInterval = 9f;
        motes.particleRandomSpawnInterval = 6f;
        motes.particleLifetime = 110f;
        motes.particleSpread = new Vector3(0.28f, 0.28f, 0.1f);
        motes.particleVelocity = new Vector3(0f, 0f, 0.009f);
        motes.particleRandomVelocity = new Vector3(0.002f, 0.002f, 0.003f);
        motes.particlesFloat = true;
        motes.particlesCollide = false;
        motes.particleDampenAmount = 1f;
        motes.particlesFullbrite = true;
        motes.particleStartScale = 0.35f;
        motes.particleEndScale = 0.05f;
        g.level.SpawnEntity(motes);
        Main.log(String.format(Locale.ROOT, "what was lost lies here at (%.1f, %.1f, %.2f): %s", l.x, l.y, l.z, l.summary()));
    }

    /** What was lost, outdoors, moved: the ground it lay on is about to change (OverworldCastle). */
    static void moveLost(Game g, float x, float y, float z) {
        Lost l = lostHere(g.player);
        if (l == null) return;
        l.x = x;
        l.y = y;
        l.z = z;
        g.player.seenMessages.put(LOST, l.write());
        markedIn = null;   // shown where it is now from the next frame
    }

    /** The land's fires are read again: one of them is by something new. */
    static void forgetFires() {
        firesIn = null;
    }

    private static void unmark(Level level) {
        bag = null;
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = list.size - 1; i >= 0; i--) {
            Entity e = list.get(i);
            if (!GRAVE.equals(e.id)) continue;
            e.isActive = false;
            list.removeIndex(i);
        }
    }

    private static int[] nearest(Level level, int x, int y) {
        for (int r = 1; r < Math.max(level.width, level.height); r++) for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
            if (Math.max(Math.abs(dx), Math.abs(dy)) == r && Dungeon.standable(level.getTileOrNull(x + dx, y + dy))) return new int[] {x + dx, y + dy};
        }
        return null;
    }

    /** The player is back where they fell: everything taken up again, each thing to the slot it had if that is free. */
    static String takeBack(Game g) {
        Player p = g.player;
        Lost l = lost(p);
        if (l == null) return "nothing lost";
        p.seenMessages.remove(LOST);
        unmark(g.level);
        p.gold += l.gold;
        int feet = 0;
        for (Thing t : l.things) {
            Item it;
            try {
                it = unpack(t.data);
            } catch (Throwable problem) {
                Main.log("the " + t.name + " left behind can't be made again: " + problem);
                continue;
            }
            it.isActive = true;
            if (!(it instanceof ItemStack && stacked(p, (ItemStack) it)) && !slotted(p, it, t.slot) && !p.addToInventory(it, false)) {
                it.x = p.x;
                it.y = p.y;
                it.z = p.z + 0.4f;
                g.level.SpawnEntity(it);
                feet++;
            }
        }
        p.resetInventoryDrawables();
        Game.RefreshUI();
        Audio.playSound("pu_gold.mp3", 0.5f, 0.8f);
        String said = "You take back what you left:\n" + l.summary() + "." + (feet > 0 ? "\nYour pack is full: " + feet + " at your feet." : "");
        Game.ShowMessage(said, 5f, 1f);
        Main.log("taken back in " + l.key + ": " + l.summary() + (feet > 0 ? ", " + feet + " put at the feet" : ""));
        if (l.exp > 0) p.addExperience(l.exp);   // last: a level gained opens the game's window for it
        return l.summary();
    }

    private static boolean stacked(Player p, ItemStack stack) {
        for (int i = 0; i < p.inventory.size; i++) {
            if (!(p.inventory.get(i) instanceof ItemStack)) continue;
            ItemStack has = (ItemStack) p.inventory.get(i);
            if (has.stackType == null || !has.stackType.equalsIgnoreCase(stack.stackType)) continue;
            has.count += stack.count;
            return true;
        }
        return false;
    }

    private static boolean slotted(Player p, Item it, int slot) {
        if (slot < 0 || slot >= p.inventorySize) return false;
        while (p.inventory.size <= slot) p.inventory.add(null);
        if (p.inventory.get(slot) != null) return false;
        p.inventory.set(slot, it);
        return true;
    }

    // ------------------------------------------------------------------------------------------------ the monsters brought back

    private static Level rosterIn;
    private static int rosterFrames;
    /** What the last arrival did, for the dev requests. */
    private static String rosterSaid = "";

    /**
     * Some frames after arriving behind an entrance, with Lost and Found: the first time, its monsters are written down (45
     * frames in, once those a quest puts in are there, OverworldQuestWatch: left out of the list, they were later taken for
     * the dead ones of their kind, which then stayed dead); after a rest or a death since, those missing are put back where they first stood, each on a place no living one of
     * its kind answers for. Never a guardian (one of the game's bosses): it is slain once.
     */
    private static void roster(Game g) {
        if (rosterIn != g.level) {
            rosterIn = g.level;
            rosterFrames = 0;
            rosterSaid = "";
        }
        rosterFrames++;
        if (rosterFrames != 20 && rosterFrames != 45) return;
        Level level = g.level;
        int turn = turnOf(g.player);
        Trigger mark = null;
        List<Monster> living = new ArrayList<Monster>();
        List<String> bosses = OverworldQuests.bossNames();
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e instanceof Trigger && ROSTER.equals(e.id)) mark = (Trigger) e;
            if (e instanceof Monster && e.isActive && ((Monster) e).hp > 0 && !bosses.contains(((Monster) e).name)) living.add((Monster) e);
        }
        boolean atRest = OverworldStory.atRest(g.player, g.player.getCurrentTravelKey());
        if (rosterFrames != (mark == null && !atRest ? 45 : 20)) return;
        if (atRest) {
            // A place laid to rest (the story's): its monsters stay dead, and the list of them is let go.
            if (mark != null) {
                mark.isActive = false;
                for (Array<Entity> list : Dungeon.lists(level)) list.removeValue(mark, true);
                level.needsSaving = true;
            }
            rosterSaid = "laid to rest: none brought back" + (mark == null ? "" : ", its list let go");
            Main.log("the monsters of this place: " + rosterSaid);
            return;
        }
        if (mark == null) {
            StringBuilder out = new StringBuilder().append(turn).append('|');
            for (Monster m : living) out.append(m.name).append('~').append(theme(level, m)).append('~').append(String.format(Locale.ROOT, "%.2f~%.2f~%.2f", m.x, m.y, m.z)).append(';');
            mark = new Trigger();
            mark.id = ROSTER;
            mark.triggersId = null;
            mark.hidden = true;
            mark.isSolid = false;
            mark.collision.set(0.01f, 0.01f, 0.01f);
            mark.x = g.player.x;
            mark.y = g.player.y;
            mark.z = g.player.z - 50f;   // out of anyone's way
            mark.triggerValue = out.toString();
            level.SpawnEntity(mark);
            level.needsSaving = true;
            rosterSaid = living.size() + " written down";
            Main.log("the monsters of this place: " + rosterSaid);
            return;
        }
        String text = String.valueOf(mark.triggerValue);
        int bar = text.indexOf('|');
        if (bar < 0 || Main.number(text.substring(0, bar), 0) >= turn) return;
        mark.triggerValue = turn + text.substring(bar);
        level.needsSaving = true;
        List<String[]> missing = new ArrayList<String[]>();
        // Paired nearest first: taken in the list's order, a dead one's place was answered for by its living neighbour, and
        // the neighbour's own place, where it still stood, was then the one to fill.
        final List<double[]> pairs = new ArrayList<double[]>();
        for (String one : text.substring(bar + 1).split(";")) {
            String[] f = one.split("~", -1);
            if (f.length != 5) continue;
            float x = Float.parseFloat(f[2]), y = Float.parseFloat(f[3]);
            for (int i = 0; i < living.size(); i++) {
                Monster m = living.get(i);
                if (f[0].equals(m.name)) pairs.add(new double[] { Math.hypot(m.x - x, m.y - y), missing.size(), i });
            }
            missing.add(f);
        }
        int all = missing.size();
        Collections.sort(pairs, new Comparator<double[]>() {
            public int compare(double[] a, double[] b) {
                return Double.compare(a[0], b[0]);
            }
        });
        boolean[] taken = new boolean[living.size()];
        for (double[] p : pairs) {
            if (taken[(int) p[2]] || missing.get((int) p[1]) == null) continue;
            taken[(int) p[2]] = true;
            missing.set((int) p[1], null);
        }
        missing.removeAll(Collections.singleton(null));
        int back = 0;
        MonsterManager mm = Game.GetMonsterManager();
        for (String[] f : missing) {
            Monster m = mm == null ? null : mm.GetMonster(f[1], f[0]);
            float x = Float.parseFloat(f[2]), y = Float.parseFloat(f[3]), z = Float.parseFloat(f[4]);
            if (m == null || Math.hypot(x - g.player.x, y - g.player.y) < CLEAR) {
                Main.log(f[0] + " not brought back at (" + f[2] + ", " + f[3] + ", " + f[4] + "): " + (m == null ? "no such monster in " + f[1] : "too near the player"));
                continue;
            }
            m.x = x;
            m.y = y;
            m.z = z;
            m.Init(level, g.player.level);
            for (int i = 0; i < 9 && !m.isActive; i++) {   // something stands there now: beside it, on the same ground
                m.x = x + i % 3 - 1;
                m.y = y + i / 3 - 1;
                Tile t = level.getTileOrNull((int) m.x, (int) m.y);
                if (t != null && !t.blockMotion && Math.abs(t.getFloorHeight(m.x, m.y) - level.getTile((int) x, (int) y).getFloorHeight(x, y)) < 0.3f) m.placeMonster(level);
            }
            if (!m.isActive) {
                Main.log(f[0] + " not brought back at (" + f[2] + ", " + f[3] + ", " + f[4] + "): it doesn't fit there now");
                continue;
            }
            level.SpawnEntity(m);
            back++;
        }
        rosterSaid = back + " brought back of " + missing.size() + " missing, " + all + " in all";
        Main.log("the monsters of this place: " + rosterSaid);
    }

    /** The game's list a monster is from: the one with its name and its picture (names are used in more than one). */
    private static String theme(Level level, Monster m) {
        MonsterManager mm = Game.GetMonsterManager();
        String named = String.valueOf(level.theme);
        boolean sure = false;
        if (mm != null) for (Map.Entry<String, Array<Monster>> e : mm.monsters.entrySet()) {
            for (int i = 0; i < e.getValue().size; i++) {
                Monster is = e.getValue().get(i);
                if (sure || is.name == null || !is.name.equals(m.name)) continue;
                named = e.getKey();
                sure = is.tex == m.tex;
            }
        }
        return named;
    }

    // ------------------------------------------------------------------------------------------------ every frame

    private static Level safeIn;
    private static float safeX, safeY, safeZ;
    private static int failures;

    /** Every frame, before the game's own turn (Main.everyFrame). */
    static void everyFrame(Main main, Game g) {
        if (g == null || g.player == null || g.level == null || g.gameOver) return;
        Player p = g.player;
        if (!wakes(p) || !(Overworld.inside(g) || Overworld.named(g.level))) return;
        try {
            if (p.seenMessages.containsKey(FALLEN)) {
                wake(main, g);
                return;
            }
            if (p.hp <= 0 || p.isDead) {
                fall(main, g);
                return;
            }
            frames++;
            if (markedIn != g.level) mark(g);
            if (frames % 5 == 0) footing(g);
            Lost l = lost(p);
            if (l != null && bag != null) {
                bag.z = bagZ + 0.05f * (float) Math.sin(frames * 0.05f);
                if (Math.hypot(p.x - l.x, p.y - l.y) < REACH && Math.abs(p.z - 0.5f - l.z) < 1.3f) takeBack(g);
            }
            if (Overworld.inside(g)) {
                if (FOUND.equals(rule(p))) roster(g);
            } else if (main.tower == g.level) resting(main, g);
        } catch (Throwable problem) {
            if (failures++ < 5) {
                Main.log("the rules of death failed: " + problem);
                Main.trace(problem);
            }
            // Whatever failed, a death is not to end this game: the player is stood up where they are.
            if (p.isDead || p.hp <= 0) up(p);
        }
    }

    /** At the end of the mod's own work each frame, just before the game's turn: a life gone since everyFrame looked. */
    static void struck(Main main, Game g) {
        if (g == null || g.player == null || g.level == null || g.gameOver || g.player.hp > 0 || g.player.isDead || !wakes(g.player) || g.player.seenMessages.containsKey(FALLEN)) return;
        everyFrame(main, g);
    }

    /** The last place the player stood on firm ground: where the pack is left, not at the bottom of a chasm or in lava. */
    private static void footing(Game g) {
        Player p = g.player;
        if (!p.isOnFloor || p.inwater || p.floating) return;
        Tile t = g.level.getTileOrNull((int) Math.floor(p.x), (int) Math.floor(p.y));
        if (t == null || t.renderSolid || t.blockMotion || t.data != null && (t.data.isWater || t.data.isLava || t.data.hurts > 0 || t.data.darkenFloor)) return;
        safeIn = g.level;
        safeX = p.x;
        safeY = p.y;
        safeZ = p.z - 0.5f;
    }

    /** A fire used is a rest by it, once. */
    private static void resting(Main main, Game g) {
        for (Fire f : fires(g.level)) {
            if (f.trigger.getTriggerStatus() == Trigger.TriggerStatus.WAITING) {
                if (answered == f.trigger) answered = null;
                continue;
            }
            if (answered == f.trigger) continue;
            answered = f.trigger;
            rest(main, g, f);
            return;
        }
    }

    // ------------------------------------------------------------------------------------------------ the dev requests

    /** /death: the rule, the fires, the last rested at, what was lost and where, whether it is shown here, and the monsters brought back. */
    static String info(Main main, Game g) {
        Player p = g.player;
        StringBuilder out = new StringBuilder("{\"rule\":").append(DevServer.quote(rule(p)));
        out.append(",\"hp\":").append(p.hp).append(",\"maxHp\":").append(p.getMaxHp()).append(",\"dead\":").append(p.isDead).append(",\"gameOver\":").append(g.gameOver)
                .append(",\"fallen\":").append(p.seenMessages.containsKey(FALLEN)).append(",\"turn\":").append(turnOf(p))
                .append(",\"falls\":").append(OverworldLog.counts(p).getOrDefault("falls", 0)).append(",\"gold\":").append(p.gold).append(",\"exp\":").append(p.exp).append(",\"level\":").append(p.level);
        out.append(",\"message\":").append(DevServer.quote(Game.message.toString(" / ")));
        Item held = p.GetHeldItem();
        out.append(",\"held\":").append(DevServer.quote(held == null ? "" : held.name)).append(",\"pack\":[");
        int n = 0;
        for (int i = 0; i < p.inventory.size; i++) {
            Item it = p.inventory.get(i);
            if (it != null) out.append(n++ > 0 ? "," : "").append(DevServer.quote(i + ":" + it.name + (it instanceof ItemStack ? " x" + ((ItemStack) it).count : "")));
        }
        out.append("],\"worn\":[");
        n = 0;
        for (Item it : p.equippedItems.values()) if (it != null) out.append(n++ > 0 ? "," : "").append(DevServer.quote(it.name));
        out.append("],\"rested\":").append(DevServer.quote(String.valueOf(p.seenMessages.get(REST)))).append(",\"fires\":[");
        n = 0;
        if (main.tower == g.level && Overworld.named(g.level)) for (Fire f : fires(g.level)) out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT,
                "{\"id\":%s,\"place\":%s,\"at\":[%.2f,%.2f],\"stand\":[%.2f,%.2f]}", DevServer.quote(f.trigger.id), DevServer.quote(f.place(g.level)), f.x, f.y, f.standX, f.standY));
        out.append("],\"lost\":");
        Lost l = lost(p);
        if (l == null) out.append("null");
        else {
            out.append(String.format(Locale.ROOT, "{\"key\":%s,\"place\":%s,\"at\":[%.2f,%.2f,%.2f],\"gold\":%d,\"exp\":%d,\"things\":[", DevServer.quote(l.key), DevServer.quote(l.place), l.x, l.y, l.z, l.gold, l.exp));
            for (int i = 0; i < l.things.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(l.things.get(i).name));
            out.append("],\"bytes\":").append(p.seenMessages.get(LOST).length()).append('}');
        }
        int shown = 0;
        for (Array<Entity> list : Dungeon.lists(g.level)) for (int i = 0; i < list.size; i++) if (GRAVE.equals(list.get(i).id)) shown++;
        return out.append(",\"shownHere\":").append(shown).append(",\"monsters\":").append(DevServer.quote(rosterSaid)).append('}').toString();
    }

    /** /rest?n=K[&look=1]: uses fire K as the player's use of it does; with look=1, only stands them where they would wake. */
    static String restNow(Main main, Game g, int n, boolean look) {
        List<Fire> all = main.tower == g.level ? fires(g.level) : new ArrayList<Fire>();
        if (n < 0 || n >= all.size()) return "{\"error\":\"no such fire here\"}";
        Fire f = all.get(n);
        main.place(g.player, 0, f.standX, f.standY, Float.NaN, (float) Math.toDegrees(Math.atan2(f.y - f.standY, f.x - f.standX)), look ? -14f : 0f, false);
        if (!look) f.trigger.use(g.player, 0f, 0f);
        return info(main, g);
    }

    /** /lost?off=N: stands the player N squares from what they lost here, looking at it (0: on it, so it is taken back); far: at the farthest square walked to from here. */
    static String lostNow(Main main, Game g, float off, boolean far) {
        if (far) {
            int[] at = OverworldQuests.farthest(g.level, g.player.x, g.player.y);
            if (at == null) return "{\"error\":\"nowhere to go\"}";
            g.player.x = at[0] + 0.5f;
            g.player.y = at[1] + 0.5f;
            g.player.z = g.level.getTile(at[0], at[1]).getFloorHeight(g.player.x, g.player.y) + 0.5f;
            return info(main, g);
        }
        Lost l = lost(g.player);
        if (l == null || !l.key.equals(here(g))) return "{\"error\":\"nothing lost here\"}";
        float x = l.x, y = l.y;
        for (int k = 0; off > 0f && k < 16; k++) {
            float a = (float) (k * Math.PI / 8), tx = l.x + off * (float) Math.cos(a), ty = l.y + off * (float) Math.sin(a);
            Tile t = g.level.getTileOrNull((int) Math.floor(tx), (int) Math.floor(ty));
            if (!Dungeon.open(t) || Math.abs(t.getFloorHeight(tx, ty) - l.z) > 0.6f) continue;
            x = tx;
            y = ty;
            break;
        }
        Player p = g.player;
        float bearing = (float) Math.toDegrees(Math.atan2(l.y - y, l.x - x));
        if (main.tower == g.level) {
            int floor = Layout.now.floorAt(x, y);
            main.place(p, floor, x - Layout.now.originX[floor], y - Layout.now.originY[floor], off > 0f ? Float.NaN : l.z, bearing, -10f, false);
            if (Main.PLAY) main.holdLook = false;
        } else {
            p.x = x;
            p.y = y;
            p.z = (off > 0f ? g.level.getTile((int) Math.floor(x), (int) Math.floor(y)).getFloorHeight(x, y) : l.z) + 0.5f;
            p.rot = Main.rotFor(bearing);
        }
        return info(main, g);
    }
}
