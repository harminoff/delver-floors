package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The creatures of the outdoor level: no people, only the game's beasts, each kind in lairs where it would live.
 *
 *   spiders         in the woods, among their eggs
 *   slimes          on the marsh and the shore
 *   bats            under the crags and on the hills
 *   worms           in the burnt land
 *   floating eyes   haunting the ruins
 *   vampire bats    on the far heights only
 *
 * A lair is a few of one kind (3 near the town, more further out, and stronger: the game's level for a monster is worked
 * out from the player's level it is given, more the further out), on ground a body can walk to from the town, away from
 * the roads, the town, the entrances and each other. Every creature of a lair carries its lair's name as its id
 * ("dfo-lair-N-at-X-Y-PLACE"), saved with it by the game, which the elder's first quests count by: clear the nearest lairs.
 *
 * The game's own spawner (Level.spawnMonsters: the level's theme, which outdoors is DUNGEON, so thieves and mages) is off.
 */
final class OverworldCreatures {
    static final String LAIR = "dfo-lair-";

    /** A kind: the game's theme and name for it, then the kind of land (as the quest says it). */
    static final String[][] KINDS = {
        {"CAVE", "SPIDER"},
        {"DUNGEON", "SLIME"},
        {"CAVE", "BAT"},
        {"CAVE", "WORM"},
        {"CAVE", "EYE"},
        {"SEWER", "VAMPIRE BAT"},
    };
    static final int SPIDER = 0, SLIME = 1, BAT = 2, WORM = 3, EYE = 4, VAMPIRE = 5;
    /** The lairs looked for, in turn: each kind once, then the commoner ones again. */
    private static final int[] WANTED = {SPIDER, SLIME, BAT, WORM, EYE, SPIDER, BAT, SLIME, VAMPIRE};

    static final class Lair {
        int x, y, kind, ring, count;
        float walk;
        String place = "", id = "";
    }

    private final OverworldLand l;
    private final int N;
    final List<Lair> lairs = new ArrayList<Lair>();
    int creatures, eggs;

    OverworldCreatures(OverworldLand l) {
        this.l = l;
        this.N = l.N;
    }

    /** Puts the lairs in the new level (after the roads and the trees, before the game's decoration). */
    void place(float[] walk) {
        float most = 0f;
        for (int i = 0; i < walk.length; i++) if (walk[i] < Float.MAX_VALUE && !l.wet(i % N, i / N)) most = Math.max(most, walk[i]);
        for (int w = 0; w < WANTED.length; w++) {
            int kind = WANTED[w];
            int bx = -1, by = -1;
            float best = -Float.MAX_VALUE;
            for (int y = 10; y < N - 10; y += 2) {
                for (int x = 10; x < N - 10; x += 2) {
                    float d = walk[l.sq(x, y)];
                    if (d == Float.MAX_VALUE || !suits(kind, x, y) || !apart(x, y)) continue;
                    // The nearer lairs come first: those the elder asks to be cleared. The far heights' bats are far.
                    float share = d / Math.max(1f, most);
                    if (kind == VAMPIRE ? share < 0.6f : share < 0.16f) continue;
                    float score = l.roll(x, y, 300 + w) - (w < 5 ? share * 1.2f : 0f) + (kind == VAMPIRE ? share : 0f);
                    if (room(x, y) < 6) continue;
                    if (score > best) {
                        best = score;
                        bx = x;
                        by = y;
                    }
                }
            }
            if (bx < 0) continue;
            Lair lair = new Lair();
            lair.x = bx;
            lair.y = by;
            lair.kind = kind;
            lair.walk = walk[l.sq(bx, by)];
            float share = lair.walk / Math.max(1f, most);
            lair.ring = share < 0.4f ? 0 : share < 0.6f ? 1 : share < 0.8f ? 2 : 3;
            lair.place = placeWord(kind, bx, by);
            lair.id = LAIR + lairs.size() + "-at-" + bx + "-" + by + "-" + lair.place.replace(' ', '_');
            int wanted = (kind == EYE || kind == VAMPIRE ? 2 : 3) + lair.ring + (l.roll(bx, by, 320) < 0.4f ? 1 : 0);
            lair.count = fill(lair, wanted);
            if (lair.count == 0) continue;
            lairs.add(lair);
            Main.log(String.format(Locale.ROOT, "  a lair of %d %s in %s at (%d, %d), ring %d, %.0f squares' walk from the town", lair.count, KINDS[kind][1], lair.place, bx, by, lair.ring, lair.walk));
        }
        l.level.spawnMonsters = false;
    }

    /** Whether the land at a square is where this kind lives. */
    private boolean suits(int kind, int x, int y) {
        if (!open(x, y)) return false;
        byte b = l.biome[l.sq(x, y)];
        switch (kind) {
            case SPIDER: return b == OverworldLand.FOREST;
            case SLIME: return b == OverworldLand.MARSH || b == OverworldLand.SHORE;
            case BAT: return b == OverworldLand.HIGH || underCrag(x, y, 2);
            case WORM: return b == OverworldLand.ASH;
            case EYE: return nearRuin(x, y) >= 0;
            case VAMPIRE: return b == OverworldLand.HIGH;
            default: return false;
        }
    }

    /** Open ground a creature can stand on: no road, building, water, tree or rock. */
    private boolean open(int x, int y) {
        if (!l.inside(x, y, 2)) return false;
        int i = l.sq(x, y);
        byte b = l.biome[i];
        return !l.blocked[i] && !l.river[i] && !l.wet(x, y) && b != OverworldLand.ROAD && b != OverworldLand.TOWN && b != OverworldLand.BUILT && b != OverworldLand.WATER
                && l.level.tiles[i] != null && !l.level.tiles[i].renderSolid && !l.level.tiles[i].blockMotion;
    }

    private boolean underCrag(int x, int y, int r) {
        float here = l.lift[l.sq(x, y)];
        for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
            if (l.inside(x + dx, y + dy, 0) && l.lift[l.sq(x + dx, y + dy)] > here + 0.5f) return true;
        }
        return false;
    }

    /** The ruin a square is 4 to 9 squares from, or -1. */
    private int nearRuin(int x, int y) {
        for (int k = 0; k < l.ruins.size(); k++) {
            int[] r = l.ruins.get(k);
            double d = Math.hypot(x - r[0], y - r[1]);
            if (d >= 4 && d <= 9) return k;
        }
        return -1;
    }

    /** Far enough from the town, the entrances, the ruins (but for the eyes'), the roads and the other lairs. */
    private boolean apart(int x, int y) {
        if (Math.hypot(x - l.townX, y - l.townY) < 24) return false;
        for (Overworld.Entrance e : l.o.entrances) if (Math.hypot(x - e.x, y - e.y) < 12) return false;
        for (Lair o : lairs) if (Math.hypot(x - o.x, y - o.y) < 20) return false;
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            if (!l.inside(x + dx, y + dy, 0)) continue;
            byte b = l.biome[l.sq(x + dx, y + dy)];
            if (b == OverworldLand.ROAD || b == OverworldLand.TOWN) return false;
        }
        return true;
    }

    /** How many squares round a centre a creature of the lair could stand on (the same step, no cliff between). */
    private int room(int cx, int cy) {
        int n = 0;
        for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) if (spot(cx, cy, cx + dx, cy + dy)) n++;
        return n;
    }

    private boolean spot(int cx, int cy, int x, int y) {
        return open(x, y) && l.sameStep(l.sq(cx, cy), l.sq(x, y)) && Math.abs(l.mean(x, y) - l.mean(cx, cy)) < 1.2f;
    }

    /** What the elder calls the place: "the woods", "the marsh", "the crags", "the burnt land", "the old chapel". */
    private String placeWord(int kind, int x, int y) {
        switch (kind) {
            case SPIDER: return "the woods";
            case SLIME: return l.biome[l.sq(x, y)] == OverworldLand.SHORE ? "the shore" : "the marsh";
            case BAT: return underCrag(x, y, 2) ? "the crags" : "the hills";
            case WORM: return "the burnt land";
            case EYE: {
                int r = nearRuin(x, y);
                return r < 0 ? "the ruins" : "the old " + new String[] {"watchtower", "chapel", "farmstead"}[l.ruins.get(r)[2]];
            }
            default: return "the heights";
        }
    }

    /** Puts up to n creatures of the lair's kind round its centre, and the signs of them; returns how many were put. */
    private int fill(Lair lair, int n) {
        MonsterManager mm = Game.GetMonsterManager();
        if (mm == null) return 0;
        String theme = KINDS[lair.kind][0], name = KINDS[lair.kind][1];
        List<int[]> spots = new ArrayList<int[]>();
        for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) if (spot(lair.x, lair.y, lair.x + dx, lair.y + dy)) spots.add(new int[] {lair.x + dx, lair.y + dy});
        // In an order from the seed, the nearer the middle the sooner.
        spots.sort((a, b) -> Float.compare(Math.abs(a[0] - lair.x) + Math.abs(a[1] - lair.y) + 2.5f * l.roll(a[0], a[1], 330), Math.abs(b[0] - lair.x) + Math.abs(b[1] - lair.y) + 2.5f * l.roll(b[0], b[1], 330)));
        int put = 0;
        List<int[]> used = new ArrayList<int[]>();
        for (int[] s : spots) {
            if (put >= n) break;
            boolean close = false;
            for (int[] u : used) close |= Math.abs(u[0] - s[0]) + Math.abs(u[1] - s[1]) < 2;
            if (close) continue;
            Monster m = mm.GetMonster(theme, name);
            if (m == null) break;
            m.x = s[0] + 0.5f;
            m.y = s[1] + 0.5f;
            m.z = l.level.tiles[l.sq(s[0], s[1])].getFloorHeight(m.x, m.y) + 0.5f;
            // The game works a monster's level out from the player's it is given: 1 near the town, up to about 4 far out.
            m.Init(l.level, 1 + 4 * lair.ring);
            if (!m.isActive) continue;
            m.id = lair.id;
            l.level.SpawnEntity(m);
            used.add(s);
            put++;
        }
        creatures += put;
        // The signs of them: eggs among the spiders, bones where the bats and the eyes are, stones turned up by the worms.
        float h = l.mean(lair.x, lair.y);
        for (int k = 0, signs = 0; k < spots.size() && signs < 3; k++) {
            int[] s = spots.get(spots.size() - 1 - k);
            boolean taken = false;
            for (int[] u : used) taken |= u[0] == s[0] && u[1] == s[1];
            if (taken || l.roll(s[0], s[1], 340) > 0.55f) continue;
            float x = s[0] + 0.5f, y = s[1] + 0.5f, g = l.level.tiles[l.sq(s[0], s[1])].getFloorHeight(x, y);
            if (lair.kind == SPIDER) {
                l.prop("Breakables", "Spider_Egg", x, y, g, 0f, false);
                eggs++;
            } else if (lair.kind == BAT || lair.kind == EYE || lair.kind == VAMPIRE) l.prop("Clutter", signs == 0 ? "Skull" : "Bones_" + (1 + signs % 2), x, y, g, l.roll(s[0], s[1], 341) * 360f, false);
            else if (lair.kind == WORM) l.prop("Misc Meshes", "Rock Debris", x, y, g, l.roll(s[0], s[1], 342) * 360f, true);
            else continue;
            signs++;
        }
        return put;
    }

    // ---- in the level

    /** The lair's centre and place from its id ("dfo-lair-N-at-X-Y-PLACE"), or null. */
    static Object[] where(String id) {
        if (id == null || !id.startsWith(LAIR)) return null;
        String[] p = id.split("-", 7);
        if (p.length < 7) return null;
        return new Object[] {Main.number(p[4], 0), Main.number(p[5], 0), p[6].replace('_', ' ')};
    }

    /** The creatures of a lair still alive in the level. */
    static int living(Level level, String id) {
        int n = 0;
        if (level == null) return 0;
        for (int ei = 0; ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (e instanceof Monster && id.equals(e.id) && e.isActive && ((Monster) e).hp > 0) n++;
        }
        return n;
    }

    /** The lairs in a level now (from its creatures, so a loaded game too): id, kind, alive, centre. */
    static String json(Level level) {
        java.util.Map<String, int[]> byId = new java.util.LinkedHashMap<String, int[]>();
        java.util.Map<String, String> kindOf = new java.util.HashMap<String, String>();
        java.util.Map<String, float[]> first = new java.util.HashMap<String, float[]>();
        int others = 0;
        List<String> otherNames = new ArrayList<String>();
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (!(e instanceof Monster)) continue;
                Monster m = (Monster) e;
                if (m.id == null || !m.id.startsWith(LAIR)) {
                    others++;
                    if (!otherNames.contains(m.name)) otherNames.add(m.name);
                    continue;
                }
                int[] c = byId.get(m.id);
                if (c == null) byId.put(m.id, c = new int[2]);
                c[0]++;
                if (m.isActive && m.hp > 0) {
                    c[1]++;
                    if (!first.containsKey(m.id)) first.put(m.id, new float[] {m.x, m.y, m.z - 0.5f});
                }
                kindOf.put(m.id, m.name);
            }
        }
        StringBuilder out = new StringBuilder("{\"lairs\":[");
        int n = 0;
        for (java.util.Map.Entry<String, int[]> e : byId.entrySet()) {
            Object[] w = where(e.getKey());
            out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"id\":%s,\"kind\":%s,\"place\":%s,\"at\":[%d,%d],\"inLevel\":%d,\"alive\":%d,\"one\":%s}", DevServer.quote(e.getKey()),
                    DevServer.quote(kindOf.get(e.getKey())), DevServer.quote(w == null ? "" : (String) w[2]), w == null ? 0 : (Integer) w[0], w == null ? 0 : (Integer) w[1], e.getValue()[0], e.getValue()[1],
                    first.containsKey(e.getKey()) ? String.format(Locale.ROOT, "[%.1f,%.1f,%.2f]", first.get(e.getKey())[0], first.get(e.getKey())[1], first.get(e.getKey())[2]) : "null"));
        }
        out.append("],\"otherMonsters\":").append(others).append(",\"otherNames\":[");
        for (int i = 0; i < otherNames.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(otherNames.get(i)));
        return out.append("],\"spawnMonsters\":").append(level.spawnMonsters).append('}').toString();
    }
}
