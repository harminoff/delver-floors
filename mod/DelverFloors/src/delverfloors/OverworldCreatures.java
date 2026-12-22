package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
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
 * Those first lairs (first) are never of fliers, and their creatures are at level 1 however far out they lie. A flier
 * is kept within a blade's reach of the ground (keepLow): outdoors its roof is the sky.
 *
 * The game's own spawner (Level.spawnMonsters: the level's theme, which outdoors is DUNGEON, so thieves and mages) is off.
 *
 * In a land with the story (Overworld.story) the lairs are chosen with the land and left empty: the first act's land has
 * no beasts in it. Where each creature will stand is tried then as it would be put (so the elder and the board know how
 * many there will be) and written in a hidden trigger (LAIRS), and they are put in, with the signs of them, on the day the
 * ground splits (wake, from OverworldStory's event), from that record alone, as the land itself is gone by then:
 *
 *   lairs 1|woken                              woken: 0 until the event, then 1
 *   lair id|kind|level|x,y x,y ...|x,y ...     the level its creatures are made at, where each stands, where its signs lie
 *
 * A lair whose id begins LAIR + "pond" is the first act's own (the slimes at the pond), not in the record and never waited for.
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
        int x, y, kind, ring, count, wanted;
        float walk;
        String place = "", id = "";
        /** One of those the elder asks to be cleared first (first()); and whether its creatures have been put. */
        boolean first, filled;
        /** The level its creatures are made at (the player's level the game is given), where each stands, and where its signs lie. */
        int level = 1;
        final List<int[]> spots = new ArrayList<int[]>(), signs = new ArrayList<int[]>();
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
        // In a land with the story the lairs wait, empty, for the day the ground splits (wake).
        boolean quiet = l.o.story >= 1;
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
            lair.wanted = (kind == EYE || kind == VAMPIRE ? 2 : 3) + lair.ring + (l.roll(bx, by, 320) < 0.4f ? 1 : 0);
            lairs.add(lair);
        }
        // The elder's first lairs are settled as they are filled: the nearest that are not fliers, of different kinds where
        // there are (then of any), their creatures at level 1 however far out they lie. Then the rest, by their ring.
        List<Lair> near = new ArrayList<Lair>(lairs);
        near.sort((a, b) -> Float.compare(a.walk, b.walk));
        int chosen = 0;
        for (int pass = 0; pass < 2; pass++) for (Lair lair : near) {
            if (chosen >= FIRST || lair.filled || flies(lair.kind)) continue;
            boolean sameKind = false;
            for (Lair c : lairs) sameKind |= c.first && c.kind == lair.kind;
            if (pass == 0 && sameKind) continue;
            lair.count = fill(lair, lair.wanted, 1, quiet);
            lair.filled = true;
            if (lair.count == 0) continue;
            lair.first = true;
            chosen++;
        }
        for (Lair lair : lairs) if (!lair.filled) {
            // The game works a monster's level out from the player's it is given: 1 near the town, up to about 4 far out.
            lair.count = fill(lair, lair.wanted, 1 + 4 * lair.ring, quiet);
            lair.filled = true;
        }
        for (int i = lairs.size() - 1; i >= 0; i--) if (lairs.get(i).count == 0) lairs.remove(i);
        for (Lair lair : lairs) Main.log(String.format(Locale.ROOT, "  a lair of %d %s in %s at (%d, %d), ring %d, %.0f squares' walk from the town%s%s", lair.count, KINDS[lair.kind][1], lair.place, lair.x, lair.y, lair.ring, lair.walk,
                lair.first ? ", one of the elder's first" : "", quiet ? ", empty until the ground splits" : ""));
        l.level.spawnMonsters = false;
        if (quiet) {
            Plan plan = new Plan();
            for (Lair lair : lairs) {
                Planned p = new Planned();
                p.id = lair.id;
                p.kind = lair.kind;
                p.level = lair.level;
                p.spots.addAll(lair.spots);
                p.signs.addAll(lair.signs);
                plan.lairs.add(p);
            }
            Trigger t = new Trigger();
            t.id = LAIRS;
            t.triggersId = null;
            t.hidden = true;
            t.isSolid = false;
            t.collision.set(0.01f, 0.01f, 0.01f);
            t.x = l.townX + 0.5f;
            t.y = l.townY + 0.5f;
            t.z = l.townGround - 50f;
            t.triggerValue = plan.write();
            l.level.entities.add(t);
            planIn = l.level;
            planTrigger = t;
        }
    }

    /** How many lairs the elder asks to be cleared first. */
    static final int FIRST = 3;

    /**
     * Whether a kind flies. A flier never chases and is knocked away by every blow, a poor first fight for a player with
     * a dagger: none is among the elder's first lairs.
     */
    static boolean flies(int kind) {
        return kind == BAT || kind == EYE || kind == VAMPIRE;
    }

    /** The lairs the elder asks to be cleared first, nearest first: up to FIRST, fewer where the land has few that walk. */
    List<Lair> first() {
        List<Lair> out = new ArrayList<Lair>();
        for (Lair lair : lairs) if (lair.first) out.add(lair);
        out.sort((a, b) -> Float.compare(a.walk, b.walk));
        return out;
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
        if (Math.hypot(x - l.townX, y - l.townY) < 24 || OverworldWood.near(l, x, y)) return false;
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

    /**
     * Puts up to n creatures of the lair's kind round its centre, and the signs of them; returns how many were put. The
     * game works a monster's level out from the player's level it is given (Monster.Init): 1 makes level 1. Dry, each is
     * only tried where it would stand (the game's own test of a monster's place, which touches nothing in the level) and
     * neither it nor a sign is put: where they will be is kept in the lair, for the record.
     */
    private int fill(Lair lair, int n, int playerLevel, boolean dry) {
        lair.level = playerLevel;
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
            m.Init(l.level, playerLevel);
            if (!m.isActive) continue;
            m.id = lair.id;
            if (!dry) l.level.SpawnEntity(m);
            used.add(s);
            put++;
        }
        lair.spots.addAll(used);
        if (!dry) creatures += put;
        // The signs of them: eggs among the spiders, bones where the bats and the eyes are, stones turned up by the worms.
        float h = l.mean(lair.x, lair.y);
        for (int k = 0, signs = 0; k < spots.size() && signs < 3; k++) {
            int[] s = spots.get(spots.size() - 1 - k);
            boolean taken = false;
            for (int[] u : used) taken |= u[0] == s[0] && u[1] == s[1];
            if (taken || l.roll(s[0], s[1], 340) > 0.55f) continue;
            float x = s[0] + 0.5f, y = s[1] + 0.5f, g = l.level.tiles[l.sq(s[0], s[1])].getFloorHeight(x, y);
            if (dry) {
                if (lair.kind == SLIME) continue;
                lair.signs.add(s);
                signs++;
                continue;
            }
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

    // ---- the lairs that wait (a land with the story)

    /** The record of the lairs that wait for the day the ground splits, and the first words of an id that never waits. */
    /** How near a woken player a lair's beast is sent back from (its game sees 17 squares at most). */
    private static final float HOME = 17f;
    /** How near the town a lair's beasts are held back while the looters are there. */
    private static final float HELD = 40f;

    static final String LAIRS = "dfo-lairs", POND = LAIR + "pond";

    /** One lair as the record has it. */
    static final class Planned {
        String id = "";
        int kind, level = 1;
        final List<int[]> spots = new ArrayList<int[]>(), signs = new ArrayList<int[]>();
    }

    /** The record: the lairs chosen with the land, and whether their creatures have come up. */
    static final class Plan {
        boolean woken;
        final List<Planned> lairs = new ArrayList<Planned>();

        String write() {
            StringBuilder out = new StringBuilder("lairs 1|").append(woken ? 1 : 0);
            for (Planned p : lairs) out.append("\nlair ").append(p.id).append('|').append(p.kind).append('|').append(p.level).append('|').append(squares(p.spots)).append('|').append(squares(p.signs));
            return out.toString();
        }

        private static String squares(List<int[]> list) {
            StringBuilder out = new StringBuilder();
            for (int[] s : list) out.append(out.length() > 0 ? " " : "").append(s[0]).append(',').append(s[1]);
            return out.toString();
        }

        private static void squares(String text, List<int[]> into) {
            for (String one : text.split(" ")) {
                String[] xy = one.split(",");
                if (xy.length == 2) into.add(new int[] {Main.number(xy[0], 0), Main.number(xy[1], 0)});
            }
        }

        static Plan read(String text) {
            if (text == null || !text.startsWith("lairs 1|")) return null;
            Plan plan = new Plan();
            for (String line : text.split("\n")) {
                if (line.startsWith("lairs ")) plan.woken = line.endsWith("|1");
                else if (line.startsWith("lair ")) {
                    String[] f = line.substring(5).split("\\|", -1);
                    if (f.length != 5) continue;
                    Planned p = new Planned();
                    p.id = f[0];
                    p.kind = Math.max(0, Math.min(KINDS.length - 1, Main.number(f[1], 0)));
                    p.level = Main.number(f[2], 1);
                    squares(f[3], p.spots);
                    squares(f[4], p.signs);
                    plan.lairs.add(p);
                }
            }
            return plan;
        }

        Planned lair(String id) {
            for (Planned p : lairs) if (p.id.equals(id)) return p;
            return null;
        }
    }

    private static Level planIn;
    private static Trigger planTrigger;
    private static String planText;
    private static Plan planRead;

    /** The record of the lairs that wait, in a land with the story; null in any other. */
    static Plan plan(Level level) {
        if (level == null) return null;
        if (planIn != level) {   // looked for once a level
            planIn = level;
            planTrigger = null;
            for (int ei = 0; ei < level.entities.size; ei++) {
                Entity e = level.entities.get(ei);
                if (e instanceof Trigger && LAIRS.equals(e.id)) planTrigger = (Trigger) e;
            }
        }
        if (planTrigger == null) return null;
        if (planRead == null || planText != planTrigger.triggerValue) {
            planText = planTrigger.triggerValue;
            planRead = Plan.read(planText);
        }
        return planRead;
    }

    /** Whether a lair is one that waits still: chosen, its creatures not yet come up. */
    static boolean waits(Level level, String id) {
        Plan plan = plan(level);
        return plan != null && !plan.woken && plan.lair(id) != null;
    }

    /**
     * The day the ground splits (OverworldStory's event): the creatures of every lair that waited are put where the
     * record says, at the level it says, and the signs of them; then the elder and the board are told how many each
     * lair got, where that is not what was reckoned with the land. Once; how many lairs and creatures, for the log.
     */
    static int[] wake(Game g) {
        Level level = g.level;
        Plan plan = plan(level);
        MonsterManager mm = Game.GetMonsterManager();
        if (plan == null || plan.woken || mm == null) return new int[] {0, 0};
        java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<String, Integer>();
        int all = 0;
        for (Planned p : plan.lairs) {
            int put = 0;
            for (int[] s : p.spots) {
                Monster m = mm.GetMonster(KINDS[p.kind][0], KINDS[p.kind][1]);
                com.interrupt.dungeoneer.tiles.Tile t = level.getTileOrNull(s[0], s[1]);
                if (m == null || t == null) continue;
                m.x = s[0] + 0.5f;
                m.y = s[1] + 0.5f;
                m.z = t.getFloorHeight(m.x, m.y) + 0.5f;
                m.Init(level, p.level);
                // Something stands there now that did not when the land was made: beside it, on the same ground.
                for (int i = 0; i < 9 && !m.isActive; i++) {
                    float x = s[0] + i % 3 - 1 + 0.5f, y = s[1] + i / 3 - 1 + 0.5f;
                    com.interrupt.dungeoneer.tiles.Tile n = level.getTileOrNull((int) x, (int) y);
                    if (n == null || n.blockMotion || n.renderSolid || Math.abs(n.getFloorHeight(x, y) - t.getFloorHeight(s[0] + 0.5f, s[1] + 0.5f)) > 0.3f) continue;
                    m.x = x;
                    m.y = y;
                    m.z = n.getFloorHeight(x, y) + 0.5f;
                    m.placeMonster(level);
                }
                if (!m.isActive) continue;
                m.id = p.id;
                level.SpawnEntity(m);
                put++;
            }
            for (int k = 0; k < p.signs.size(); k++) {
                int[] s = p.signs.get(k);
                com.interrupt.dungeoneer.tiles.Tile t = level.getTileOrNull(s[0], s[1]);
                if (t == null) continue;
                float x = s[0] + 0.5f, y = s[1] + 0.5f, ground = t.getFloorHeight(x, y), turn = (s[0] * 73 + s[1] * 151) % 360;
                if (p.kind == SPIDER) sign(level, "Breakables", "Spider_Egg", x, y, ground, 0f);
                else if (p.kind == WORM) {
                    // (Back to back, as every rock of ours: the game's has no back. OverworldLand.prop.)
                    sign(level, "Misc Meshes", "Rock Debris", x, y, ground, turn);
                    sign(level, "Misc Meshes", "Rock Debris", x, y, ground, turn + 180f);
                } else sign(level, "Clutter", k == 0 ? "Skull" : "Bones_" + (1 + k % 2), x, y, ground, turn);
            }
            counts.put(p.id, put);
            all += put;
            Main.log(String.format(Locale.ROOT, "  %d %s come up in the lair %s, %d signs of them", put, KINDS[p.kind][1], p.id, p.signs.size()));
        }
        plan.woken = true;
        planTrigger.triggerValue = plan.write();
        level.needsSaving = true;
        // The elder's lairs and the board's were reckoned with the land: told again where a lair got another number.
        OverworldQuests.recount(level, counts);
        OverworldBoard.Record b = OverworldBoard.record(level);
        if (b != null) {
            boolean changed = false;
            for (String[] a : b.lairs) {
                Integer n = counts.get(a[0]);
                if (n == null || a.length < 4 || n == Main.number(a[3], -1)) continue;
                a[3] = String.valueOf(n);
                changed = true;
            }
            for (OverworldQuests.Quest q : b.notices) {
                Integer n = q == null || !OverworldQuests.CLEAR.equals(q.type) || q.state != 0 ? null : counts.get(q.key);
                if (n == null || n == q.need || n < 1) continue;
                q.need = n;
                q.reward = 8 + 3 * q.need + 6 * q.ring;
                changed = true;
            }
            if (changed) OverworldBoard.write(level, b);
        }
        return new int[] {plan.lairs.size(), all};
    }

    /** One of the game's things put by its name while the game runs (as OverworldLand.prop puts them with the land). */
    private static void sign(Level level, String category, String name, float x, float y, float ground, float turn) {
        Prefab p = new Prefab(category, name);
        p.x = x;
        p.y = y;
        p.z = ground + 0.5f;
        p.rotation.z = turn;
        level.SpawnEntity(p);
    }

    // ---- in the level

    /** How high over the ground under it a flier's middle may be outdoors, and how fast one found higher is brought down. */
    static final float FLY = 0.9f, SINK = 2f;
    /** Whether fliers are kept low (a test lets them go, for the figure to compare with), and the highest any has been since asked. */
    static boolean low = true;
    static float highest;

    /**
     * Outdoors a square's roof is the sky, 14 over the lowest ground, and a flier with nothing to chase chooses its height
     * anywhere under its roof (Monster.tick): a bat, which never chases and is knocked away by every blow, spent its time
     * far over the player's head, out of a blade's reach (the dagger's is 0.45). Kept within what a room gives it: its
     * middle at most FLY over the ground under it, which a blow struck looking level reaches. Once a frame for each
     * (Things.keepLow), in a land saved before this as well.
     */
    static void keepLow(Monster m) {
        Level level = Game.instance == null ? null : Game.instance.level;
        float ground = level == null ? Float.NaN : ground(level, m);
        if (Float.isNaN(ground)) return;
        float top = ground + FLY;
        highest = Math.max(highest, m.z - ground);
        if (!low) return;
        if (m.targetz > top) {
            // Spread under the cap as the game spreads them under a roof, by the height it chose: the same until it chooses again.
            float share = m.targetz * 3.7f;
            m.targetz = ground + FLY * (0.5f + 0.5f * (share - (float) Math.floor(share)));
        }
        if (m.z > top) {
            m.z = Math.max(top, m.z - SINK * Math.min(0.1f, com.badlogic.gdx.Gdx.graphics.getDeltaTime()));
            if (m.za > 0f) m.za = 0f;
        }
    }

    /**
     * The ground under a flier: the highest under its middle and the corners of its body, as it rests on the higher of the
     * squares it is over (at a crag's edge, the crag). NaN over no open square.
     */
    private static float ground(Level level, Monster m) {
        float ground = Float.NaN;
        for (int i = 0; i < 5; i++) {
            float x = m.x + (i == 0 ? 0f : (i % 2 == 0 ? -1 : 1) * m.collision.x), y = m.y + (i == 0 ? 0f : (i < 3 ? -1 : 1) * m.collision.y);
            com.interrupt.dungeoneer.tiles.Tile t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
            if (t == null || t.renderSolid || t.blockMotion) continue;
            float h = t.getFloorHeight(x, y);
            if (Float.isNaN(ground) || h > ground) ground = h;
        }
        return ground;
    }

    /** /fliers[?low=0|1]: the fliers outdoors, each one's height over its ground, and the highest any has been since last asked. */
    static String fliers(Level level, int set) {
        if (set >= 0) low = set > 0;
        StringBuilder out = new StringBuilder("{\"low\":").append(low).append(String.format(Locale.ROOT, ",\"most\":%.2f,\"highestSince\":%.2f,\"fliers\":[", FLY, highest));
        highest = 0f;
        int n = 0;
        for (int ei = 0; level != null && ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (!(e instanceof Monster) || !((Monster) e).floating || !e.isActive) continue;
            Monster m = (Monster) e;
            float ground = ground(level, m);
            if (Float.isNaN(ground)) ground = m.z;
            out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"name\":%s,\"lair\":%s,\"at\":[%.1f,%.1f],\"over\":%.2f,\"aim\":%.2f,\"level\":%d,\"hp\":%d}",
                    DevServer.quote(String.valueOf(m.name)), DevServer.quote(String.valueOf(m.id)), m.x, m.y, m.z - ground, m.targetz - ground, m.level, m.hp));
        }
        return out.append("]}").toString();
    }

    /**
     * Sends the lairs' beasts that are near a place and away from their own lair back to it, at rest: what followed the
     * player into the town and killed them there would go on killing them each time they woke (a spider did, from a lair
     * 20 squares off). How many went.
     */
    static int sendHome(Level level, float x, float y) {
        Plan plan = plan(level);
        int sent = 0;
        for (int ei = 0; level != null && ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            Object[] lair = e instanceof Monster && e.isActive ? where(e.id) : null;
            if (lair == null || Math.hypot(e.x - x, e.y - y) > HOME) continue;
            int lx = (Integer) lair[0], ly = (Integer) lair[1];
            if (Math.hypot(lx + 0.5f - x, ly + 0.5f - y) < HOME || Math.hypot(e.x - lx, e.y - ly) < 6) continue;
            Planned p = plan == null ? null : plan.lair(e.id);
            int[] to = {lx, ly};
            if (p != null && !p.spots.isEmpty()) to = p.spots.get(sent % p.spots.size());
            move(level, (Monster) e, to[0], to[1]);
            sent++;
        }
        return sent;
    }

    /**
     * Holds back the beasts of the lairs near the town, or lets them go: held, they are no enemies of the player's (the
     * game's own word, saved with them) unless one is struck. A spider sees a player in the square from its lair 20 squares
     * off, and came in on top of the looters. How many were held or let go.
     */
    static int hold(Level level, boolean held) {
        com.interrupt.dungeoneer.entities.triggers.Trigger town = OverworldStory.trigger(level);
        int n = 0;
        for (int ei = 0; town != null && ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            Object[] lair = e instanceof Monster && e.isActive && e.id != null && !e.id.startsWith(POND) ? where(e.id) : null;
            if (lair == null || ((Monster) e).hostile != held || Math.hypot((Integer) lair[0] - town.x, (Integer) lair[1] - town.y) > HELD) continue;
            ((Monster) e).hostile = !held;
            n++;
        }
        return n;
    }

    /** Stands a monster at rest in the middle of a square. */
    static void move(Level level, Monster m, int x, int y) {
        com.interrupt.dungeoneer.tiles.Tile t = level.getTileOrNull(x, y);
        if (t == null) return;
        m.x = m.targetx = x + 0.5f;
        m.y = m.targety = y + 0.5f;
        m.z = t.getFloorHeight(m.x, m.y) + 0.5f;
        m.xa = m.ya = m.za = 0f;
        m.alerted = false;
    }

    /** The lair's centre and place from its id ("dfo-lair-N-at-X-Y-PLACE"), or null. */
    static Object[] where(String id) {
        if (id == null || !id.startsWith(LAIR)) return null;
        String[] p = id.split("-", 7);
        if (p.length < 7) return null;
        return new Object[] {Main.number(p[4], 0), Main.number(p[5], 0), p[6].replace('_', ' ')};
    }

    /**
     * The creatures of a lair still alive in the level; of one that waits for the day the ground splits, those that will
     * come up (so nothing takes it for emptied, and fills it, before then).
     */
    static int living(Level level, String id) {
        int n = 0;
        if (level == null) return 0;
        if (waits(level, id)) return plan(level).lair(id).spots.size();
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
                if (c == null) byId.put(m.id, c = new int[] {0, 0, Integer.MAX_VALUE, 0, 0});
                c[0]++;
                // (The game keeps a monster's level one under what it was made at: Actor.initLevel.)
                c[2] = Math.min(c[2], m.level + 1);
                c[3] = Math.max(c[3], m.level + 1);
                if (m.isActive && m.hp > 0) {
                    c[1]++;
                    if (!m.hostile) c[4]++;
                    if (!first.containsKey(m.id)) first.put(m.id, new float[] {m.x, m.y, m.z - 0.5f});
                }
                kindOf.put(m.id, m.name);
            }
        }
        StringBuilder out = new StringBuilder("{\"lairs\":[");
        int n = 0;
        for (java.util.Map.Entry<String, int[]> e : byId.entrySet()) {
            Object[] w = where(e.getKey());
            out.append(n++ > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"id\":%s,\"kind\":%s,\"place\":%s,\"at\":[%d,%d],\"inLevel\":%d,\"alive\":%d,\"levels\":[%d,%d],\"held\":%d,\"one\":%s}", DevServer.quote(e.getKey()),
                    DevServer.quote(kindOf.get(e.getKey())), DevServer.quote(w == null ? "" : (String) w[2]), w == null ? 0 : (Integer) w[0], w == null ? 0 : (Integer) w[1], e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3], e.getValue()[4],
                    first.containsKey(e.getKey()) ? String.format(Locale.ROOT, "[%.1f,%.1f,%.2f]", first.get(e.getKey())[0], first.get(e.getKey())[1], first.get(e.getKey())[2]) : "null"));
        }
        out.append("],\"otherMonsters\":").append(others).append(",\"otherNames\":[");
        for (int i = 0; i < otherNames.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(otherNames.get(i)));
        out.append("],\"spawnMonsters\":").append(level.spawnMonsters);
        // In a land with the story: the lairs chosen with it, and whether their creatures have come up.
        Plan plan = plan(level);
        if (plan != null) {
            out.append(",\"woken\":").append(plan.woken).append(",\"waiting\":[");
            for (int i = 0; !plan.woken && i < plan.lairs.size(); i++) {
                Planned p = plan.lairs.get(i);
                out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"id\":%s,\"kind\":%s,\"level\":%d,\"creatures\":%d,\"signs\":%d}", DevServer.quote(p.id), DevServer.quote(KINDS[p.kind][1]), p.level, p.spots.size(), p.signs.size()));
            }
            out.append(']');
        }
        return out.append('}').toString();
    }
}
