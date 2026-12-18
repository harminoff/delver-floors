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
 * (Goal.seeToBoss).
 */
final class OverworldQuestWatch {
    /** The name of the task in hand in the player's record. */
    static final String HELD = "dfo-quest";

    private OverworldQuestWatch() {
    }

    static final class Task {
        String type = "", key = "", what = "";
        int need = 1, count;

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
        return p == null || p.seenMessages == null ? null : Task.read(p.seenMessages.get(HELD));
    }

    /** Gives the player a quest as the task in hand, nothing done yet. */
    static Task hold(Player p, OverworldQuests.Quest q) {
        Task t = new Task();
        t.type = q.type;
        t.key = q.key;
        t.need = q.need;
        t.what = q.what;
        p.seenMessages.put(HELD, t.write());
        return t;
    }

    static Task drop(Player p) {
        p.seenMessages.remove(HELD);
        return null;
    }

    private static void keep(Player p, Task t) {
        p.seenMessages.put(HELD, t.write());
    }

    static void keep(Player p, Task t, int count) {
        t.count = count;
        keep(p, t);
    }

    // ---- watching

    private static Level watched;
    private static int frames;
    private static boolean prepared;
    private static final Map<Monster, Boolean> alive = new IdentityHashMap<Monster, Boolean>();
    private static final Map<Monster, Boolean> counted = new IdentityHashMap<Monster, Boolean>();
    /** For /quests: deaths seen in this level (any kind) and those that counted, monsters put in on arriving. */
    static int deathsSeen, deathsCounted, putIn;
    static String lastNews = "";

    /** Every frame, in any level (Main.everyFrame): nothing unless the player is behind an entrance with a task for it in hand. */
    static void everyFrame(Main main, Game g) {
        if (g == null || g.player == null || g.level == null) return;
        String key = g.player.getCurrentTravelKey();
        Task t = held(g.player);
        // A lair to clear is watched outdoors; every other task in the place behind an entrance it names.
        boolean clear = t != null && OverworldQuests.CLEAR.equals(t.type);
        boolean outdoors = main.tower == g.level && Layout.now != null && Overworld.STYLE.equals(Layout.now.kind);
        if (clear ? !outdoors : key == null || !key.startsWith(Overworld.KEY)) {
            watched = null;
            return;
        }
        if (t == null || !clear && !key.equals(t.key) || t.done() || OverworldQuests.FETCH.equals(t.type)) return;
        if (g.level != watched) {
            watched = g.level;
            frames = 0;
            prepared = false;
            alive.clear();
            counted.clear();
            deathsSeen = deathsCounted = putIn = 0;
        }
        // The level is set going and the player put in place (Main.install) over the first frames.
        if (++frames < 30) return;
        if (!prepared) {
            prepared = true;
            if (!clear) prepare(main, g, t);
        }
        if (frames % 15 != 0) return;
        if (OverworldQuests.DEEP.equals(t.type)) {
            Layout l = Layout.now;
            if (main.tower != g.level || l == null) return;
            int floor = l.floorAt(g.player.x, g.player.y) + 1;
            if (floor <= t.count) return;
            t.count = Math.min(t.need, floor);
            keep(g.player, t);
            if (floor > 1) news(g, t.done() ? "The bottom of this place. Go back to the elder." : "Floor " + floor + " of " + t.need + ".");
            return;
        }
        look(g, t);
    }

    /** Monsters seen alive, then dead. */
    private static void look(Game g, Task t) {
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
        List<String> bosses = OverworldQuests.SLAY.equals(t.type) ? OverworldQuests.bossNames() : null;
        for (Monster m : died) {
            alive.remove(m);
            counted.put(m, Boolean.TRUE);
            deathsSeen++;
            boolean counts = bosses != null ? bosses.contains(m.name) : matches(t, m);
            Main.log(String.format(Locale.ROOT, "the elder's %s: a %s died at (%.1f, %.1f)%s", t.type, m.name, m.x, m.y, counts ? ", and counts" : ""));
            if (!counts || t.done()) continue;
            deathsCounted++;
            t.count++;
            keep(g.player, t);
            if (bosses != null) news(g, "The guardian is slain. Go back to the elder.");
            else news(g, t.done() ? "That is " + t.need + " " + OverworldQuests.kindName(t.what, t.need) + ". Go back to the elder."
                    : capital(OverworldQuests.kindName(t.what, 2)) + " killed for the elder: " + t.count + " of " + t.need + ".");
        }
    }

    /** Whether a monster is of the kind a kill asks for: the same plain name (a THIEF2 is a thief too). */
    private static boolean matches(Task t, Monster m) {
        if (OverworldQuests.CLEAR.equals(t.type)) return t.key.equals(m.id);
        String name = t.what.substring(t.what.indexOf(':') + 1);
        return name.isEmpty() || OverworldQuests.plain(name).equals(OverworldQuests.plain(m.name));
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
            List<String> bosses = OverworldQuests.bossNames();
            int living = 0;
            for (int i = 0; i < level.entities.size; i++) {
                Entity e = level.entities.get(i);
                if (e instanceof Monster && e.isActive && ((Monster) e).hp > 0 && bosses.contains(((Monster) e).name)) living++;
            }
            if (living == 0 && main.tower == level && Layout.now != null && Layout.now.goal != null) Layout.now.goal.seeToBoss(level, Layout.now);
            news(g, "The elder's task: slay the guardian at the bottom.");
            Main.log("the elder's slay: " + living + " of the game's bosses alive here on arriving");
            return;
        }
        if (OverworldQuests.DEEP.equals(t.type)) {
            news(g, "The elder's task: go down to the " + OverworldQuests.ordinal(t.need) + " floor of this place.");
            return;
        }
        String name = t.what.substring(t.what.indexOf(':') + 1), theme = t.what.indexOf(':') > 0 ? t.what.substring(0, t.what.indexOf(':')) : OverworldQuests.THEME;
        int living = 0;
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e instanceof Monster && e.isActive && ((Monster) e).hp > 0 && matches(t, (Monster) e)) living++;
        }
        int short_ = t.need - t.count - living;
        if (short_ > 0 && !name.isEmpty()) putIn = putIn(main, g, theme, name, short_, t.key);
        news(g, "The elder's task: kill " + (t.need - t.count) + " " + OverworldQuests.kindName(t.what, t.need - t.count) + " here.");
        Main.log(String.format(Locale.ROOT, "the elder's kill: %d %s alive here on arriving, %d still to kill, %d put in", living, name, t.need - t.count, putIn));
    }

    /** Puts n monsters of a kind on ground walked to from the player, 8 to 40 steps off and apart from each other. */
    private static int putIn(Main main, Game g, String theme, String name, int n, String key) {
        MonsterManager mm = Game.GetMonsterManager();
        if (mm == null) return 0;
        Level level = g.level;
        int w = level.width, h = level.height, sx = (int) Math.floor(g.player.x), sy = (int) Math.floor(g.player.y);
        Layout l = main.tower == level ? Layout.now : null;
        int ownFloor = l == null ? -1 : l.floorAt(g.player.x, g.player.y);
        int[] steps = new int[w * h];
        Arrays.fill(steps, -1);
        if (sx < 0 || sy < 0 || sx >= w || sy >= h) return 0;
        ArrayDeque<Integer> open = new ArrayDeque<Integer>();
        steps[sx + sy * w] = 0;
        open.add(sx + sy * w);
        List<Integer> fit = new ArrayList<Integer>();
        int[] dx = {1, -1, 0, 0}, dy = {0, 0, 1, -1};
        while (!open.isEmpty()) {
            int i = open.poll(), x = i % w, y = i / w;
            Tile here = level.getTileOrNull(x, y);
            if (here == null || steps[i] >= 40) continue;
            float hh = here.getFloorHeight(x + 0.5f, y + 0.5f);
            for (int k = 0; k < 4; k++) {
                int nx = x + dx[k], ny = y + dy[k];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h || steps[nx + ny * w] >= 0) continue;
                if (l != null && l.floorAt(nx + 0.5f, ny + 0.5f) != ownFloor) continue;
                Tile t = level.getTileOrNull(nx, ny);
                if (t == null || t.blockMotion || t.renderSolid || t.IsSolid() || t.data != null && (t.data.isWater || t.data.isLava)) continue;
                float th = t.getFloorHeight(nx + 0.5f, ny + 0.5f);
                if (Math.abs(th - hh) > 0.6f || t.getCeilHeight(nx + 0.5f, ny + 0.5f) - th < 0.9f) continue;
                steps[nx + ny * w] = steps[i] + 1;
                open.add(nx + ny * w);
                if (steps[nx + ny * w] >= 8 && t.CanSpawnHere()) fit.add(nx + ny * w);
            }
        }
        java.util.Collections.shuffle(fit, new Random(key.hashCode()));
        List<Integer> used = new ArrayList<Integer>();
        int put = 0;
        for (int c : fit) {
            if (put >= n) break;
            int x = c % w, y = c / w;
            boolean near = false;
            for (int u : used) near |= Math.abs(u % w - x) + Math.abs(u / w - y) < 4;
            if (near) continue;
            Monster m = mm.GetMonster(theme, name);
            if (m == null) break;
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
        Main.log("the elder's kill: " + put + " " + name + " put in, of " + n + " wanted (" + fit.size() + " squares to choose from)");
        return put;
    }

    // ---- the dev requests

    static String heldJson(Player p) {
        Task t = held(p);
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
     * /questkill?n=1[&kind=quest|any|boss]: kills n living monsters of this level, nearest the player first, by the game's
     * own blow from the player (Monster.hit), strong enough to take all their health: of the task's kind (quest, the
     * default; the game's bosses for a slay; the lair's creatures for a clear), of any kind, of any other kind, or bosses. Answers once the watch has had 20 frames to see them.
     */
    static final class Kill {
        int wanted, killed, waited;
        String kind;
        List<String> names = new ArrayList<String>();
    }

    static String kill(Game g, Kill k) {
        if (k.waited > 0) {
            if (++k.waited < 22) return null;
            Task t = held(g.player);
            StringBuilder out = new StringBuilder("{\"killed\":").append(k.killed).append(",\"wanted\":").append(k.wanted).append(",\"names\":[");
            for (int i = 0; i < k.names.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(k.names.get(i)));
            return out.append("],\"held\":").append(heldJson(g.player)).append(",\"count\":").append(t == null ? -1 : t.count).append('}').toString();
        }
        Task t = held(g.player);
        String kind = k.kind;
        if ("quest".equals(kind) && t != null && OverworldQuests.SLAY.equals(t.type)) kind = "boss";
        List<String> bosses = OverworldQuests.bossNames();
        List<Monster> targets = new ArrayList<Monster>();
        for (int i = 0; i < g.level.entities.size; i++) {
            Entity e = g.level.entities.get(i);
            if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0) continue;
            Monster m = (Monster) e;
            boolean ok = "any".equals(kind) ? !bosses.contains(m.name) : "other".equals(kind) ? !bosses.contains(m.name) && (t == null || !matches(t, m)) : "boss".equals(kind) ? bosses.contains(m.name) : t != null && !t.what.isEmpty() && matches(t, m);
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
