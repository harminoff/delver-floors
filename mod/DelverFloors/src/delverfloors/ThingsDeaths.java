package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.TileManager;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every monster's death, written to the game's output with where it was and what was round it, so a death with no
 * fight (the game gives the player experience for any monster's death, and a "Level Up" comes with no fight) can be
 * traced to its cause. The monsters are looked at every 15 frames: what is known of each is at most that old.
 */
final class ThingsDeaths {
    private ThingsDeaths() {
    }

    /** What was last seen of a monster: its place, its health, the highest it stood in the last second or so. */
    private static final class Seen {
        float x, y, z, hp, highest;
        int frame;
        String effects = "";
    }

    private static final Map<Monster, Seen> alive = new IdentityHashMap<Monster, Seen>();
    private static final Map<Monster, Boolean> reported = new IdentityHashMap<Monster, Boolean>();
    private static Level watched;
    private static int frame;
    /** The deaths so far in this level, one line each (for /deaths). */
    static final List<String> deaths = new ArrayList<String>();
    /** Monsters gone from the level with health left (taken out, not killed). */
    static int takenOut;

    static void everyFrame(Layout layout, Level level, Player player) {
        frame++;
        if (level != watched) {
            alive.clear();
            reported.clear();
            deaths.clear();
            takenOut = 0;
            Things.hurtByPlayer.clear();
            watched = level;
        }
        if (frame % 15 != 0) return;
        IdentityHashMap<Monster, Boolean> now = new IdentityHashMap<Monster, Boolean>();
        // By index, not the list's own iterator: libGDX's lists hand out one iterator at a time, and died() looks
        // through the list again.
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!(e instanceof Monster)) continue;
            Monster m = (Monster) e;
            if (reported.containsKey(m)) continue;   // a dead one the game keeps in the list (as a body)
            now.put(m, Boolean.TRUE);
            Seen s = alive.get(m);
            if (s == null) {
                s = new Seen();
                s.highest = m.z;
                alive.put(m, s);
            }
            if (!m.isActive || m.hp <= 0) {
                died(layout, level, player, m, s);
                alive.remove(m);
                reported.put(m, Boolean.TRUE);
                continue;
            }
            s.highest = frame - s.frame > 60 ? Math.max(m.z, s.z) : Math.max(s.highest, m.z);
            s.x = m.x;
            s.y = m.y;
            s.z = m.z;
            s.hp = m.hp;
            s.frame = frame;
            s.effects = m.statusEffects == null || m.statusEffects.size == 0 ? "" : m.statusEffects.toString();
        }
        // A monster gone from the level between two looks died there if its health is gone; with health left it was
        // taken out (by the proofs, or the game tidying), not killed.
        List<Monster> gone = new ArrayList<Monster>();
        for (Map.Entry<Monster, Seen> en : alive.entrySet()) if (!now.containsKey(en.getKey())) gone.add(en.getKey());
        for (Monster m : gone) {
            if (m.hp <= 0) died(layout, level, player, m, alive.get(m));
            else takenOut++;
            alive.remove(m);
        }
    }

    private static void died(Layout layout, Level level, Player player, Monster m, Seen s) {
        float x = s.frame > 0 ? s.x : m.x, y = s.frame > 0 ? s.y : m.y, z = s.frame > 0 ? s.z : m.z;
        int k = layout.floorAt(x, y), own = layout.floorAt(player.x, player.y);
        Tile t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
        com.interrupt.dungeoneer.tiles.TileData data = t == null || TileManager.instance == null ? null : TileManager.instance.getDataForTile(t);
        String under = t == null ? "nothing" : data != null && data.isLava ? "lava" : t.isWater() ? "water" : "ground";
        float nearestTrap = Float.MAX_VALUE;
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            // A trap prefab is replaced by its parts when the level is set going: spikes, shooters and the like.
            String kind = e.getClass().getSimpleName();
            boolean trap = e instanceof Prefab ? "Traps".equals(((Prefab) e).category) : kind.equals("Spikes") || kind.contains("Trap");
            if (!trap) continue;
            nearestTrap = Math.min(nearestTrap, (float) Math.hypot(e.x - x, e.y - y));
        }
        float lx = x - layout.originX[k], ly = y - layout.originY[k];
        // Experience was given for it only if the player had hurt it (Things.releaseExperience) and it gives any.
        boolean hurt = Things.hurtByPlayer.containsKey(m), given = m.givesExp && (hurt || !Things.holdExperience);
        String line = String.format(Locale.ROOT,
                "{\"monster\":%s,\"id\":%s,\"floor\":\"%s\",\"local\":[%.2f,%.2f],\"feet\":%.2f,\"playerFloor\":\"%s\",\"playerDistance\":%.1f,"
                        + "\"lastHp\":%s,\"hp\":%s,\"fell\":%.2f,\"under\":\"%s\",\"nearestTrap\":%.1f,\"effects\":%s,\"expGiven\":%b,\"hurtByPlayer\":%b,\"frame\":%d}",
                DevServer.quote(m.name), m.id == null ? "null" : DevServer.quote(m.id), Layout.name(k), lx, ly, z - 0.5f, Layout.name(own), Math.hypot(player.x - x, player.y - y),
                String.valueOf(s.hp), String.valueOf(m.hp), s.highest - z, under, nearestTrap == Float.MAX_VALUE ? -1f : nearestTrap, DevServer.quote(s.effects), given, hurt, frame);
        deaths.add(line);
        Main.log("a monster died: " + line);
    }
}
