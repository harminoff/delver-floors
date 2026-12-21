package delverfloors;

import com.badlogic.gdx.utils.Array;
import com.interrupt.api.steam.SteamApi;
import com.interrupt.api.steam.SteamApiInterface;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The pit's goal and its escape, after the game's own: take the orb from the bottom floor, then get back up to the
 * door by the start with the dead after you.
 *
 * The orb and its boss are the game's (Pit puts the game's boss marker on the bottom floor), and so is the way out
 * (Pit makes a square by the start the game's exit door, ExitTile): with the orb in the pack it wins the game and goes
 * to the game's ending, without it the door is stuck. Picking the orb up starts the game's own escape: its message,
 * its music, the flashes, shakes and dust (Player.tickEscapeEffects).
 *
 * What the game's escape can't do here is send the dead after the player. Its spawner (Level.spawnMonstersIfNeeded)
 * adds a monster only while the whole level has fewer than 15, and the pit has about 200; it picks squares anywhere
 * in the level, which here is every floor's part side by side; and the pit has it off (Level.spawnMonsters). So
 * this is the chase, in the spirit of the game's: while the player holds the orb, one of the game's UNDEAD monsters
 * every SPAWN_EVERY ticks, alerted, made as the game makes them (Monster.Init with 20 for the player's level, which
 * the game uses during its escape) at the depth of the floor it comes on (each floor of the pit is one of the game's
 * levels, deeper going down, as the game's escape climbs through levels of falling depth). It comes on the player's
 * floor or one or two floors above, 6 to 16 squares from where the player is (stacked), on ground the player can walk
 * to from the start and back from: never in the air over the shaft, on a path or its lip, in rock or in a solid
 * thing, nor in the player's sight ahead of them or within 9 squares on their own floor. At most CAP chasers at once within two floors of the player;
 * those left further below don't count, so the chase keeps up as the player climbs. They are tagged by their id
 * (CHASER...), which is saved with the level, so a game saved mid-escape goes on with the same chasers. Things moves
 * and turns them across floors like any monster, and gives no experience for them unless the player hurt them.
 *
 * Also, while the mod runs a test: the game's Steam achievements are held back (NoAchievements), so a test never
 * grants a real one.
 */
final class Escape {
    private Escape() {
    }

    /** The id every chaser has, before its number. */
    static final String CHASER = "delverfloors-chaser-";
    /** One chaser every this many of the game's ticks (60 a second), while there are fewer than cap. */
    static final float SPAWN_EVERY = 180f;
    static final int CAP = 6;
    /** Squares from the player (stacked) a chaser comes at, least and most. */
    static final float NEAR = 6f, FAR = 16f;
    /** Squares from the player within which a chaser never comes in their sight, even behind them. */
    static final float SEEN = 9f;

    /** For the dev server: the chase on or off, its pace and its cap. */
    static boolean chase = true;
    static float every = SPAWN_EVERY;
    static int cap = CAP;

    private static float timer;
    private static int serial = -1;
    static int spawned;
    /** Why squares were turned down, counted, for the dev server. */
    static final Map<String, Integer> refused = new LinkedHashMap<String, Integer>();
    /** Every chaser made: its id, floor, local square, feet, its level, how far from the player and on which floor they were. */
    static final List<String> spawns = new ArrayList<String>();
    /** The same, as numbers: floor, map square x and y, the player's floor, how far from the player (stacked). */
    static final List<float[]> spawnSquares = new ArrayList<float[]>();
    private static final Random dice = new Random();

    /** Getting about the pit from the start (PitTests.reach), worked out when the chase first needs it in a level. */
    private static PitTests.Reach reach;
    private static Level reachFor;
    static long reachMillis = -1;

    /** Frames' worth of chasers led along a way between floors (for the dev server). */
    static long guided;

    /**
     * A chaser on another floor than the player's, at most two floors off, is led along the way between its floor and
     * the next one towards the player: the game's path finding is one flat map and never leads across floors, so on
     * its own a chaser that loses sight of the player stops. (The game moves a monster only within 17 squares of the
     * player, so Things gives a led one its turn with the player stood nearer it, unseen: leads.) On the way (the path
     * round the shaft's wall), it is aimed a little further along, up or down; off it, one square nearer the way's part
     * on its floor, walking (toWay). Past the crossing height Things moves it to the next floor, and on the player's
     * floor the game's own chase takes over. True if it was led.
     */
    static boolean guide(Ways ways, Layout layout, Level level, Player player, Monster m, int k, int own) {
        float[] track = guideTrack.get(m);
        if (track == null) guideTrack.put(m, track = new float[] {m.x, m.y, guideFrame, -1f, Float.NaN, Float.NaN});
        // The aim given last frame, changed since by the game's own turn of the monster (traced).
        if (!Float.isNaN(track[4]) && (m.targetx != track[4] || m.targety != track[5])) why(m, "aim changed in the game's turn");
        track[4] = track[5] = Float.NaN;
        // How far apart, and which way to take, are the level's to say (Ways): on the same storey (Layout.withStoreys, a
        // floor and its upper part counted as one) a chaser is on the player's floor.
        int apart = apart(ways, layout, m, k, player, own);
        if (k < 0 || own < 0) return why(m, "on no floor");
        boolean onFloor = apart == 0;
        if (onFloor && !farOnFloor(ways, m, player)) return why(m, "on the player's floor");
        if (Coop.fightsOther(layout, level, m, k)) return why(m, "at the other player");
        // One that hasn't moved for a second while led is let be for two, so the game's own way out of being stuck
        // (wandering) works.
        if (guideFrame < track[3]) return why(m, "let be, after being stuck");
        if (guideFrame - track[2] >= 60f) {
            boolean stuck = Math.hypot(m.x - track[0], m.y - track[1]) < 0.3f;
            track[0] = m.x;
            track[1] = m.y;
            track[2] = guideFrame;
            if (stuck) {
                track[3] = guideFrame + 120f;
                track[2] = track[3];   // led again for a second after that before it is looked at again
                return why(m, "stuck: let be");
            }
        }
        if (apart > ways.lead()) return why(m, "too many floors from the player's");
        Ways.Way way = onFloor ? null : nextWay(ways, layout, m, k, player, own);
        if (way == null && !onFloor) return why(m, "no way between the floors");
        // One square nearer the way's end at the crossing, walking, by a flood over its floor (toWay); there, on along
        // the way past the crossing. On the player's floor and far off, one square nearer the player (toPlayer).
        int[] dist = onFloor ? toPlayer(layout, level, k, player) : toWay(ways, layout, level, k, way, true);
        int w = layout.width[k], d = layout.depth[k];
        int cx = (int) Math.floor(m.x) - layout.originX[k], cy = (int) Math.floor(m.y) - layout.originY[k];
        if (cx < 0 || cy < 0 || cx >= w || cy >= d) return why(m, "off its floor");
        int here = dist[cx + cy * w];
        if (here < 0) return why(m, "on a square the flood did not reach");
        float tx, ty;
        String how;
        if (onFloor && here == 0) return why(m, "at the player's square");
        if (here == 0) {
            how = "led over the crossing";
            ways.over(way, k, m.x - layout.originX[k], m.y - layout.originY[k], aim);
            tx = layout.originX[k] + aim[0];
            ty = layout.originY[k] + aim[1];
        } else {
            how = onFloor ? "led over the player's floor" : ways.onWay(way, k, cx, cy) ? "led up or down the way" : "led over the floor";
            int best = -1;
            boolean blocked = false;
            for (int[] n : NEXT) {
                int nx = cx + n[0], ny = cy + n[1];
                if (nx < 0 || ny < 0 || nx >= w || ny >= d) continue;
                int dn = dist[nx + ny * w];
                if (dn < 0 || dn >= here || best >= 0 && dn >= dist[best]) continue;
                // Only a square it can walk to from here, by the flood's own rule: one nearer the way by another route
                // (a ledge above, say) is no step for it.
                if (!walks(level, layout.originX[k] + nx, layout.originY[k] + ny, layout.originX[k] + cx, layout.originY[k] + cy, edgeWork)) continue;
                // Not at a square something solid stands in (another monster, a prop): pressed into it, the game's
                // push between two monsters (each given a share of the other's speed) can grow without end.
                // A door is no such thing: it is opened as the chaser comes to it.
                if (standsIn(level, m, layout.originX[k] + nx, layout.originY[k] + ny)) {
                    blocked = true;
                    continue;
                }
                best = nx + ny * w;
            }
            if (best < 0) return why(m, blocked ? "the way on stood in: let be" : "no square nearer the crossing");
            tx = layout.originX[k] + best % w + 0.5f;
            ty = layout.originY[k] + best / w + 0.5f;
            if (openDoor(level, m, layout.originX[k] + best % w, layout.originY[k] + best / w) || openDoor(level, m, layout.originX[k] + cx, layout.originY[k] + cy)) {
                track[0] = m.x;   // not stuck while it waits for the door
                track[1] = m.y;
                track[2] = guideFrame;
            }
        }
        // The game takes a monster's aim as reached, and chooses another itself, when it is within 0.12 along either
        // the map's x or its y (Monster.tick's targetdist is the smaller of the two): kept 0.15 off on both.
        if (Math.abs(tx - m.x) < 0.15f) tx = m.x + (tx >= m.x ? 0.15f : -0.15f);
        if (Math.abs(ty - m.y) < 0.15f) ty = m.y + (ty >= m.y ? 0.15f : -0.15f);
        m.alerted = true;
        m.targetx = tx;
        m.targety = ty;
        Tile t = level.getTileOrNull((int) Math.floor(tx), (int) Math.floor(ty));
        if (m.floating && t != null) m.targetz = t.getFloorHeight(tx, ty) + 0.3f;
        m.canSafelyNavigateToTarget = true;
        // The game's own chase would choose again at once (a new aim every 50 ticks, and wandering when stuck).
        try {
            if (nextTargetf == null) {
                nextTargetf = Monster.class.getDeclaredField("nextTargetf");
                nextTargetf.setAccessible(true);
                stuckWanderTimer = Monster.class.getDeclaredField("stuckWanderTimer");
                stuckWanderTimer.setAccessible(true);
            }
            nextTargetf.setFloat(m, 50f);
            stuckWanderTimer.setFloat(m, 0f);
        } catch (Exception e) {
            return why(m, "the game's fields can't be set");
        }
        track[4] = m.targetx;
        track[5] = m.targety;
        why(m, how);
        return true;
    }

    /**
     * Whether something solid other than m stands in the middle of a square, at a body's height over its floor. A body
     * only at its edge leaves room to pass: a skeleton mage resting beside a room's door, reaching 0.2 into the square
     * before it, once kept every chaser in the room. A door that opens is not in the way (openDoor).
     */
    static boolean standsIn(Level level, Monster m, int x, int y) {
        Entity e = inTheWay(level, m, x, y);
        return e != null && !opens(e);
    }

    private static Entity inTheWay(Level level, Monster m, int x, int y) {
        Tile t = level.getTileOrNull(x, y);
        return t == null ? null : level.checkEntityCollision(x + 0.5f, y + 0.5f, t.getFloorHeight(x + 0.5f, y + 0.5f) + 0.5f, 0.2f, 0.2f, 1.5f, m);
    }

    /** Whether a thing is a door that a chaser gets through: any but a locked one or a trapdoor. */
    private static boolean opens(Entity e) {
        if (!(e instanceof Door)) return false;
        Door d = (Door) e;
        return !d.isLocked && d.doorType == Door.DoorType.NORMAL;
    }

    /**
     * Opens the shut door in the middle of a square a led chaser is about to walk into, once it is near. The game has
     * a monster open a door by walking into it, but not its skulls and bats, and none a stuck one: with the orb carried,
     * a door holds none of them. Whether a door there was still in the way.
     */
    private static boolean openDoor(Level level, Monster m, int x, int y) {
        Entity e = inTheWay(level, m, x, y);
        if (e == null || !opens(e)) return false;
        Door d = (Door) e;
        if ((d.doorState == Door.DoorState.CLOSED || d.doorState == Door.DoorState.STUCK) && Math.abs(d.x - m.x) <= 1.2f && Math.abs(d.y - m.y) <= 1.2f) {
            d.doOpen(false);
            why(m, "opens a door");
        }
        return true;
    }

    /**
     * The most a chaser, or a monster next to one, may move in a tick: the hardest knock the game gives (Monster.hit).
     * The game's push between two monsters gives each a share of the other's speed; between a walker pressing on and a
     * flyer (which slows little) that grew without end, the two stuck together with no end of speed, neither moving.
     */
    static final float MOST_SPEED = 0.6f;
    static int speedsHeld;

    /** A chaser's speed, and that of the monsters within a square and a half of it, kept to MOST_SPEED (none, if not a number). */
    private static void holdSpeeds(Level level, Monster m) {
        Array<Entity> near = level.spatialhash.getEntitiesAt(m.x, m.y, 1f);
        holdSpeed(m);
        for (int i = 0; i < near.size; i++) {
            Entity e = near.get(i);
            if (e != m && e instanceof Monster && Math.abs(e.x - m.x) <= 1.5f && Math.abs(e.y - m.y) <= 1.5f) holdSpeed(e);
        }
    }

    private static void holdSpeed(Entity e) {
        float xa = held(e.xa), ya = held(e.ya);
        if (xa != e.xa || ya != e.ya) {
            if (speedsHeld++ < 20) Main.log(String.format(Locale.ROOT, "the chase: %s's speed held, from %s %s", e.id, e.xa, e.ya));
            e.xa = xa;
            e.ya = ya;
        }
    }

    private static float held(float v) {
        if (Float.isNaN(v)) return 0f;
        return Math.max(-MOST_SPEED, Math.min(MOST_SPEED, v));
    }

    /** Chasers taken out, left more than two floors from the player's (for the dev server). */
    static int retired;

    /** How many floors from the player's a chaser is led to them, and kept. */
    static final int LEAD_FLOORS = 2;

    /**
     * Whether a monster is a chaser that is led to the player with the orb now: Things then
     * gives it its turn however far off it is (the game moves a monster only within 17 squares of the player).
     */
    static boolean leads(Monster m) {
        return led.containsKey(m);
    }

    /** The chasers led, as last worked out in everyFrame (a turn moves the players about, so it can't be asked then). */
    private static final Map<Monster, Boolean> led = new java.util.IdentityHashMap<Monster, Boolean>();

    // ---- tracing the leading (/chase?trace=): why each chaser was led or let be, frame by frame

    /** Frames of each reason, over all chasers, since the trace was cleared. */
    static final Map<String, Integer> guideWhy = new LinkedHashMap<String, Integer>();
    /** Each chaser's reasons since its last trace line. */
    private static final Map<Monster, Map<String, Integer>> whySince = new java.util.IdentityHashMap<Monster, Map<String, Integer>>();
    /** The chasers traced: ids, or "all"; a line each every traceEvery frames in the game's log. */
    static String trace = "";
    static int traceEvery = 30;

    private static boolean why(Monster m, String why) {
        Integer n = guideWhy.get(why);
        guideWhy.put(why, n == null ? 1 : n + 1);
        if (!trace.isEmpty()) {
            Map<String, Integer> mine = whySince.get(m);
            if (mine == null) whySince.put(m, mine = new LinkedHashMap<String, Integer>());
            Integer c = mine.get(why);
            mine.put(why, c == null ? 1 : c + 1);
        }
        return false;
    }

    /** A trace line for a chaser, and its reasons since the last. */
    private static void traceLine(Ways ways, Layout layout, Level level, Player player, Monster m, int k, int own) {
        float sx = player.x + layout.shiftX(own, k), sy = player.y + layout.shiftY(own, k);
        String flood = "";
        if (ways != null && k >= 0 && own >= 0) {
            Ways.Way way = nextWay(ways, layout, m, k, player, own);
            if (way != null) {
                int[] dist = toWay(ways, layout, level, k, way, true);
                int cx = (int) Math.floor(m.x) - layout.originX[k], cy = (int) Math.floor(m.y) - layout.originY[k];
                if (cx >= 0 && cy >= 0 && cx < layout.width[k] && cy < layout.depth[k]) flood = " flood " + dist[cx + cy * layout.width[k]];
            }
        }
        float stuck = -1f;
        try {
            if (stuckWanderTimer != null) stuck = stuckWanderTimer.getFloat(m);
        } catch (Exception ignored) {
            // Left at -1.
        }
        Integer crossed = Things.crossedBy.get(m);
        Map<String, Integer> mine = whySince.remove(m);
        String held = "";
        try {
            held = String.format(Locale.ROOT, " moving %.4f %.4f, stun %s, after an attack %s, waiting %s, hurt %b, fleeing %b, on the floor %b, on a thing %b;",
                    m.xa, m.ya, field(m, "stuntime"), field(m, "postAttackMoveWaitTimer"), field(m, "waiting"),
                    field(m, "hurtAnimation") != null && ((com.interrupt.dungeoneer.gfx.animation.SpriteAnimation) field(m, "hurtAnimation")).playing, m.fleeing, m.isOnFloor, m.isOnEntity);
        } catch (Exception e) {
            held = " (" + e + ")";
        }
        Main.log(String.format(Locale.ROOT, "chase trace %s %s: on %s (player %s) at (%.2f, %.2f) feet %.2f, aim (%.2f, %.2f) %.2f away, alerted %b, safe %b, stuck wander %.1f, from the stacked spot %.1f,%s crossed %d; %s",
                m.id, m.name, Layout.name(k), Layout.name(own), m.x - layout.originX[k], m.y - layout.originY[k], m.z - 0.5f,
                m.targetx - layout.originX[k], m.targety - layout.originY[k], Math.hypot(m.targetx - m.x, m.targety - m.y),
                m.alerted, m.canSafelyNavigateToTarget, stuck, Math.hypot(m.x - sx, m.y - sy), flood, crossed == null ? 0 : crossed,
                mine == null ? "{}" : mine.toString()) + held);
    }

    private static Object field(Monster m, String name) throws Exception {
        java.lang.reflect.Field f = Monster.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(m);
    }

    private static java.lang.reflect.Field nextTargetf, stuckWanderTimer;
    /** Each led chaser's place a while ago, the frame then, and the frame until which it is let be. */
    private static final Map<Monster, float[]> guideTrack = new java.util.IdentityHashMap<Monster, float[]>();
    private static long guideFrame;
    private static final float[] aim = new float[2], edgeWork = new float[3];
    private static final int[][] NEXT = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** Per floor and way (Ways.Way.key): walking steps from each square of the floor to the way's squares (-1: none), and the level. */
    private static final Map<String, int[]> toWay = new java.util.HashMap<String, int[]>();
    private static Level toWayFor;

    /** How many ways apart a monster on floor k is from the player on floor own (Ways.apart, from where each is). */
    private static int apart(Ways ways, Layout layout, Entity m, int k, Player player, int own) {
        if (k < 0 || own < 0 || own >= layout.floors) return ways.apart(k, own);
        return ways.apart(k, m.x - layout.originX[k], m.y - layout.originY[k], own, player.x - layout.originX[own], player.y - layout.originY[own]);
    }

    /** Whether a chaser on the player's floor is far enough off to be led to them there (Ways.leadsOnFloor): 14 squares along either axis. */
    private static boolean farOnFloor(Ways ways, Entity m, Player player) {
        return ways.leadsOnFloor() && (Math.abs(m.x - player.x) > 14f || Math.abs(m.y - player.y) > 14f);
    }

    /** Walking steps from every square of floor k to the player's square on it, worked out again when they move a square. */
    private static int[] toPlayer(Layout layout, Level level, int k, Player player) {
        int px = (int) Math.floor(player.x) - layout.originX[k], py = (int) Math.floor(player.y) - layout.originY[k];
        String key = k + "/player/" + px + "," + py;
        if (toPlayerFor != level || !key.equals(toPlayerKey)) {
            int w = layout.width[k], d = layout.depth[k], ox = layout.originX[k], oy = layout.originY[k];
            toPlayerDist = new int[w * d];
            java.util.Arrays.fill(toPlayerDist, -1);
            if (px >= 0 && py >= 0 && px < w && py < d) {
                java.util.ArrayDeque<Integer> todo = new java.util.ArrayDeque<Integer>();
                toPlayerDist[px + py * w] = 0;
                todo.add(px + py * w);
                float[] e = new float[3];
                while (!todo.isEmpty()) {
                    int c = todo.poll(), cx = c % w, cy = c / w;
                    for (int[] n : NEXT) {
                        int nx = cx + n[0], ny = cy + n[1];
                        if (nx < 0 || ny < 0 || nx >= w || ny >= d || toPlayerDist[nx + ny * w] >= 0) continue;
                        if (!walks(level, ox + cx, oy + cy, ox + nx, oy + ny, e)) continue;
                        toPlayerDist[nx + ny * w] = toPlayerDist[c] + 1;
                        todo.add(nx + ny * w);
                    }
                }
            }
            toPlayerFor = level;
            toPlayerKey = key;
        }
        return toPlayerDist;
    }

    private static int[] toPlayerDist;
    private static String toPlayerKey;
    private static Level toPlayerFor;

    /** The next way for a monster on floor k to take towards the player on floor own (Ways.next), or null. */
    private static Ways.Way nextWay(Ways ways, Layout layout, Entity m, int k, Player player, int own) {
        return nextWay(ways, layout, k, m.x - layout.originX[k], m.y - layout.originY[k], player, own);
    }

    /** The same from a local place of floor k (the player's own place not a number when they are on no floor). */
    private static Ways.Way nextWay(Ways ways, Layout layout, int k, float lx, float ly, Player player, int own) {
        boolean on = own >= 0 && own < layout.floors;
        return ways.next(k, lx, ly, own, on ? player.x - layout.originX[own] : Float.NaN, on ? player.y - layout.originY[own] : Float.NaN);
    }

    /**
     * Walking steps from every square of floor k to its part of the way towards the player (Ways.onWay), or, with end, to
     * that part's end at the crossing (its squares within 0.6 of its top going up, of its bottom going down): a flood
     * out from those squares, a step up or down at most, with room to stand (as the pit's checks walk). Up the way
     * itself it goes by the same steps, so a chaser led by it keeps to the way's walkable squares.
     */
    static int[] toWay(Ways ways, Layout layout, Level level, int k, Ways.Way way, boolean end) {
        if (toWayFor != level) {
            toWay.clear();
            toWayFor = level;
        }
        boolean up = way.up;
        String key = k + "/" + way.key() + (end ? "/end" : "");
        int[] dist = toWay.get(key);
        if (dist != null) return dist;
        int w = layout.width[k], d = layout.depth[k], ox = layout.originX[k], oy = layout.originY[k];
        dist = new int[w * d];
        java.util.Arrays.fill(dist, -1);
        java.util.ArrayDeque<Integer> todo = new java.util.ArrayDeque<Integer>();
        float top = -1e9f, bottom = 1e9f;
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < d; y++) {
                for (int x = 0; x < w; x++) {
                    if (!ways.onWay(way, k, x, y)) continue;
                    Tile t = level.getTileOrNull(ox + x, oy + y);
                    if (!PitTests.stand(t)) continue;
                    float h = t.getFloorHeight(ox + x + 0.5f, oy + y + 0.5f);
                    if (pass == 0) {
                        top = Math.max(top, h);
                        bottom = Math.min(bottom, h);
                        continue;
                    }
                    if (end && (up ? h < top - 0.6f : h > bottom + 0.6f)) continue;
                    dist[x + y * w] = 0;
                    todo.add(x + y * w);
                }
            }
        }
        float[] e = new float[3];
        while (!todo.isEmpty()) {
            int c = todo.poll(), cx = c % w, cy = c / w;
            for (int[] n : NEXT) {
                int nx = cx + n[0], ny = cy + n[1];
                if (nx < 0 || ny < 0 || nx >= w || ny >= d || dist[nx + ny * w] >= 0) continue;
                if (!walks(level, ox + cx, oy + cy, ox + nx, oy + ny, e)) continue;
                dist[nx + ny * w] = dist[c] + 1;
                todo.add(nx + ny * w);
            }
        }
        toWay.put(key, dist);
        return dist;
    }

    /**
     * Whether the flood goes from square a to its neighbour b (a chaser walks it from b to a): b stands, the step
     * between them is one a body takes with room over it, and nothing solid that stands still is in the way: a ladder or
     * a prop on the line between the squares, or in the middle of b (the game's rooms have them, and a chaser led into
     * one walks against it). Nor onto a slope too steep for the game's monster to walk up (the player, narrower, can).
     */
    private static boolean walks(Level level, int ax, int ay, int bx, int by, float[] e) {
        Tile there = level.getTileOrNull(bx, by), here = level.getTileOrNull(ax, ay);
        if (!PitTests.stand(there) || !PitTests.edge(there, bx, by, here, ax, ay, e)) return false;
        if (Math.abs(e[1] - e[0]) > PitTests.STEP || e[2] - Math.max(e[0], e[1]) < PitTests.ROOM) return false;
        if (blocks(level, (ax + bx) * 0.5f + 0.5f, (ay + by) * 0.5f + 0.5f, e) || blocks(level, bx + 0.5f, by + 0.5f, e)) return false;
        return !steep(there, bx + 0.5f, by + 0.5f);
    }

    /**
     * Whether a square's floor is too steep for a walking chaser: the game lets a monster move only where the floor under
     * each corner of its body is at most 0.5 above the floor under its middle (Level.isFree), so a ramp rising 1.8 in a
     * square, 0.54 at a skeleton's corners, stops it.
     */
    private static boolean steep(Tile t, float x, float y) {
        float h = t.getFloorHeight(x, y);
        for (int i = -1; i <= 1; i += 2)
            for (int j = -1; j <= 1; j += 2)
                if (t.getFloorHeight(x + i * BODY, y + j * BODY) - h > 0.45f) return true;
        return false;
    }

    /** A walking chaser's half-width and height (the game's skeletons). */
    private static final float BODY = 0.3f, BODY_HEIGHT = 0.6f;

    /**
     * Whether a solid thing that stands still (in the level's index of them) is in the way of a chaser's body at a
     * place, on ground between the heights e[0] and e[1] (PitTests.edge's).
     */
    private static boolean blocks(Level level, float x, float y, float[] e) {
        float low = Math.min(e[0], e[1]) + 0.5f, high = Math.max(e[0], e[1]) + 0.5f + BODY_HEIGHT;
        Array<Entity> near = level.staticSpatialhash.getEntitiesAt(x, y, BODY);
        for (int i = 0; i < near.size; i++) {
            Entity t = near.get(i);
            if (!t.isSolid || t instanceof Monster) continue;
            if (x > t.x - t.collision.x - BODY && x < t.x + t.collision.x + BODY && y > t.y - t.collision.y - BODY && y < t.y + t.collision.y + BODY
                    && t.z < high && t.z + t.collision.z > low) return true;
        }
        return false;
    }

    /** The chasers that came within reach of the player on the player's floor after crossing between floors (ids). */
    static final java.util.Set<String> reachedAcross = new java.util.LinkedHashSet<String>();

    /** The game's escape effects seen while the orb is held (for the dev server): a flash, a shake. */
    static boolean sawFlash, sawShake;
    static float mostShake;
    static int framesHolding;

    // ------------------------------------------------------------------------------------------------ every frame

    /** A level of floors has just become the one played (built or loaded): the chase starts afresh in it. */
    static void installed(Level level) {
        timer = 0f;
        // The pace chosen for this level (Settings.chase).
        int pace = Layout.now == null || Layout.now.settings == null ? 2 : Layout.now.settings.chase;
        chase = pace > 0;
        every = pace == 1 ? SPAWN_EVERY * 2f : pace == 3 ? SPAWN_EVERY / 2f : SPAWN_EVERY;
        cap = pace == 1 ? CAP / 2 : pace == 3 ? CAP + 4 : CAP;
        serial = -1;
        reach = null;
        reachFor = null;
        sawFlash = sawShake = false;
        mostShake = 0f;
        reachedAcross.clear();
        guideTrack.clear();
        retired = 0;
        framesHolding = 0;
        int orbs = 0;
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (e instanceof QuestItem) {
                    noAchievement((QuestItem) e);
                    orbs++;
                }
            }
        }
        if (Goal.now() != null) Main.log("the pit's orb: " + orbs + " in the level");
    }

    /** Once a frame while the level of floors is played, after the crossings and the other floors' turns. */
    static void everyFrame(Main main, Game game) {
        Layout layout = Layout.now;
        led.clear();
        if (Goal.now() == null) return;
        Player player = game.player;
        if (!player.isHoldingOrb) return;
        framesHolding++;
        // The game's own effects, watched: they are its, and nothing here makes them.
        if (Game.flashTimer > 0f) sawFlash = true;
        if (player.screenshakeAmount > 0f) sawShake = true;
        mostShake = Math.max(mostShake, player.screenshakeAmount);
        // The orb carried: the game's flag to grant Steam's achievement for it stays off (it is off on the game's own).
        for (int i = 0; i < player.inventory.size; i++) if (player.inventory.get(i) instanceof QuestItem) noAchievement((QuestItem) player.inventory.get(i));
        if (game.gameOver) return;
        // Shared with another player: whoever carries the orb is the one chased.
        player = Coop.chased(player);
        if (player == game.player && player.isDead) return;
        if (OverlayManager.instance != null && OverlayManager.instance.shouldPauseGame()) return;
        int own = layout.floorAt(player.x, player.y);
        int near = 0;
        Ways ways = Ways.now();
        guideFrame++;
        for (Monster m : chasers(game.level)) {
            int k = layout.floorAt(m.x, m.y);
            // One left more than two floors from the player's is out of the chase: taken out, so that new ones go on
            // coming however deep the pit (a level of floors would otherwise fill up with them, far below).
            int apart = ways != null ? apart(ways, layout, m, k, player, own) : Math.abs(layout.storeyOf(k) - layout.storeyOf(own));
            if (apart > (ways != null ? ways.lead() : LEAD_FLOORS) && !Coop.otherOn(layout, k)) {
                game.level.entities.removeValue(m, true);
                guideTrack.remove(m);
                retired++;
                Main.log("the chase: " + m.id + " (" + m.name + ") left behind on " + Layout.name(k) + ", the player on " + Layout.name(own) + ": taken out");
                continue;
            }
            near++;
            holdSpeeds(game.level, m);
            if ((apart > 0 && apart <= (ways != null ? ways.lead() : LEAD_FLOORS) || apart == 0 && ways != null && farOnFloor(ways, m, player))
                    && !Coop.fightsOther(layout, game.level, m, k)) led.put(m, Boolean.TRUE);
            if (ways != null && guide(ways, layout, game.level, player, m, k, own)) {
                guided++;
            } else if (m.floating && m.alerted && (ways != null ? ways.above(k, own) : layout.storeyOf(k) < layout.storeyOf(own))) {
                // A flying chaser above the player, chasing by sight down the shaft, goes down to the player's height:
                // the game sets a flyer's height only along a path it found, and its paths stay on one floor.
                m.targetz = player.z;
            }
            if (!trace.isEmpty() && guideFrame % traceEvery == 0 && ("all".equals(trace) || (" " + trace + " ").contains(" " + m.id + " ")))
                traceLine(ways, layout, game.level, player, m, k, own);
            Integer crossed = Things.crossedBy.get(m);
            if (crossed != null && crossed > 0 && apart == 0 && Math.hypot(m.x - player.x, m.y - player.y) < 1.5f && reachedAcross.add(m.id)) {
                Main.log("the chase: " + m.id + " (" + m.name + ") reached the player on " + Layout.name(own) + " after crossing " + crossed + " time(s)");
            }
        }
        // (With the chase off for a test, those there are still led; no more come.)
        if (!chase) return;
        timer += Things.gameDelta(game);
        if (timer < every) return;
        if (near >= cap) {
            timer = every;   // full: the next one as soon as one falls or is left behind
            return;
        }
        timer = spawn(game.level, player, own) ? 0f : every - 20f;
    }

    /** The live chasers in a level. */
    static List<Monster> chasers(Level level) {
        List<Monster> out = new ArrayList<Monster>();
        for (Entity e : level.entities) {
            if (!(e instanceof Monster) || e.id == null || !e.id.startsWith(CHASER)) continue;
            Monster m = (Monster) e;
            if (m.isActive && m.hp > 0) out.add(m);
        }
        return out;
    }

    /** Tries squares round the player for a chaser; returns whether one was made. */
    private static boolean spawn(Level level, Player player, int own) {
        Ways ways = Ways.now();
        Layout layout = Layout.now;
        if (ways == null) {
            count("the level could not be described");
            return false;
        }
        workOutReach(ways, level);
        if (reach.start < 0) {
            count("the start is not a square to stand on");
            return false;
        }
        for (int tries = 0; tries < 80; tries++) {
            float roll = dice.nextFloat();
            // Where the level says (Ways.chaserFloor): as it comes, on the ground of the player's storey or one or two above.
            int k = ways.chaserFloor(own, roll);
            float sx = player.x + layout.shiftX(own, k), sy = player.y + layout.shiftY(own, k);
            double a = dice.nextDouble() * Math.PI * 2;
            float r = NEAR + dice.nextFloat() * (FAR - NEAR);
            int x = (int) Math.floor(sx + Math.cos(a) * r), y = (int) Math.floor(sy + Math.sin(a) * r);
            String why = refusal(ways, layout, level, player, own, k, x, y);
            if (why == null && Coop.nearOther(layout, level, k, x + 0.5f, y + 0.5f, NEAR, SEEN)) why = "near the other player";
            if (why != null) {
                count(why);
                continue;
            }
            Monster m = make(layout, level, player, own, k, x, y);
            if (m == null) return false;
            if (!m.isActive) continue;
            return true;
        }
        return false;
    }

    private static void workOutReach(Ways ways, Level level) {
        if (reach == null || reachFor != level) {
            long began = System.nanoTime();
            reach = ways.reach(level);
            reachFor = level;
            reachMillis = (System.nanoTime() - began) / 1000000L;
            Main.log("the chase: where the player can walk worked out in " + reachMillis + " ms");
        }
    }

    /**
     * For a test (/chase?put=): a chaser on floor k, on a square from which the walk to the way towards the player's
     * floor (toWay) is from to until steps, ground a chaser may come on, with nothing there. Null if there is none.
     */
    static Monster put(Level level, Player player, int k, int from, int until) {
        return put(level, player, k, from, until, -1);
    }

    /** The same, and where near is 0 or more, only where the walk to the player is at most near of the level's steps (Ways.steps). */
    static Monster put(Level level, Player player, int k, int from, int until, int near) {
        Ways ways = Ways.now();
        Layout layout = Layout.now;
        if (ways == null || layout == null) return null;
        workOutReach(ways, level);
        int own = layout.floorAt(player.x, player.y);
        if (k < 0 || k >= layout.floors || ways.apart(k, own) == 0) return null;
        // The way from the middle of floor k (a test puts chasers anywhere on it), or in a maze in layers, where the way
        // on depends on where the chaser is, each square's own.
        Ways.Way middle = nextWay(ways, layout, k, layout.width[k] * 0.5f, layout.depth[k] * 0.5f, player, own);
        boolean each = layout.settings != null && Settings.MAZE.equals(layout.kind) && layout.settings.maze >= 6;
        if (middle == null && !each) return null;
        int w = layout.width[k], cells = w * layout.depth[k];
        List<Integer> squares = new ArrayList<Integer>();
        for (int i = 0; i < cells; i++) {
            Ways.Way way = each ? nextWay(ways, layout, k, i % w + 0.5f, i / w + 0.5f, player, own) : middle;
            if (way == null) continue;
            int[] dist = toWay(ways, layout, level, k, way, false);
            if (dist[i] < from || dist[i] > until) continue;
            if (near >= 0) {
                int s = ways.steps(k, i % w + 0.5f, i / w + 0.5f, own, player.x - layout.originX[own], player.y - layout.originY[own]);
                if (s < 0 || s > near) continue;
            }
            int x = layout.originX[k] + i % w, y = layout.originY[k] + i / w;
            if (groundRefusal(ways, layout, level, k, x, y) != null) continue;
            Tile t = level.getTileOrNull(x, y);
            if (level.checkEntityCollision(x + 0.5f, y + 0.5f, t.getFloorHeight(x + 0.5f, y + 0.5f) + 0.5f, 0.5f) != null) continue;
            squares.add(i);
        }
        for (int tries = 0; tries < 20 && !squares.isEmpty(); tries++) {
            int i = squares.remove(dice.nextInt(squares.size()));
            Monster m = make(layout, level, player, own, k, layout.originX[k] + i % w, layout.originY[k] + i / w);
            if (m == null) return null;
            if (m.isActive) return m;
        }
        return null;
    }

    /** For a test: the level's own steps from a chaser to the player (Ways.steps; -1: not known). */
    static int stepsToPlayer(Monster m, Player player) {
        Ways ways = Ways.now();
        Layout layout = Layout.now;
        if (ways == null || layout == null) return -1;
        int k = layout.floorAt(m.x, m.y), own = layout.floorAt(player.x, player.y);
        if (k < 0 || own < 0) return -1;
        return ways.steps(k, m.x - layout.originX[k], m.y - layout.originY[k], own, player.x - layout.originX[own], player.y - layout.originY[own]);
    }

    /** For a test: the walk in steps from a chaser's square to the way towards the player's floor (-1: none, -2: on the player's floor). */
    static int walkToWay(Monster m, Player player) {
        Ways ways = Ways.now();
        Layout layout = Layout.now;
        if (ways == null || layout == null) return -1;
        int k = layout.floorAt(m.x, m.y), own = layout.floorAt(player.x, player.y);
        if (k >= 0 && apart(ways, layout, m, k, player, own) == 0) return -2;
        Ways.Way way = k < 0 ? null : nextWay(ways, layout, m, k, player, own);
        if (way == null) return -1;
        int[] dist = toWay(ways, layout, Game.instance.level, k, way, false);
        int cx = (int) Math.floor(m.x) - layout.originX[k], cy = (int) Math.floor(m.y) - layout.originY[k];
        if (cx < 0 || cy < 0 || cx >= layout.width[k] || cy >= layout.depth[k]) return -1;
        return dist[cx + cy * layout.width[k]];
    }

    /** Makes a chaser at a square of floor k (inactive if the game's placeMonster found no room); null if the game has none. */
    private static Monster make(Layout layout, Level level, Player player, int own, int k, int x, int y) {
        if (serial < 0) {
            // Numbers go on from the highest a chaser in the level has (one loaded from a save too).
            serial = 0;
            for (Entity e : level.entities) {
                if (e.id == null || !e.id.startsWith(CHASER)) continue;
                try {
                    serial = Math.max(serial, Integer.parseInt(e.id.substring(CHASER.length())));
                } catch (NumberFormatException ignored) {
                    // Not one of ours after all.
                }
            }
        }
        {
            float sx = player.x + layout.shiftX(own, k), sy = player.y + layout.shiftY(own, k);
            Monster m = Game.GetMonsterManager().GetRandomMonster("UNDEAD");
            if (m == null) {
                count("the game has no UNDEAD monsters");
                return null;
            }
            Tile t = level.getTileOrNull(x, y);
            m.x = x + 0.5f;
            m.y = y + 0.5f;
            m.z = t.getFloorHeight(m.x, m.y) + 0.5f;
            // Made at the depth of its floor: the game's escape makes them at the depth of the level it is in.
            int depth = level.dungeonLevel;
            level.dungeonLevel = layout.goal.depths[k];
            try {
                m.Init(level, 20);
            } finally {
                level.dungeonLevel = depth;
            }
            if (!m.isActive) {
                count("no room for it (the game's placeMonster)");
                return m;
            }
            m.alerted = true;
            m.id = CHASER + (++serial);
            level.entities.add(m);
            spawned++;
            float dist = (float) Math.hypot(m.x - sx, m.y - sy);
            String line = String.format(Locale.ROOT, "{\"id\":%s,\"name\":%s,\"level\":%d,\"floor\":\"%s\",\"place\":[%.1f,%.1f],\"feet\":%.2f,\"fromPlayer\":%.1f,\"playerFloor\":\"%s\"}",
                    DevServer.quote(m.id), DevServer.quote(m.name), m.level, Layout.name(k), m.x - layout.originX[k], m.y - layout.originY[k], m.z - 0.5f, dist, Layout.name(own));
            spawns.add(line);
            spawnSquares.add(new float[] {k, x, y, own, dist});
            if (spawns.size() > 200) {
                spawns.remove(0);
                spawnSquares.remove(0);
            }
            Main.log("the chase: " + m.name + " (level " + m.level + ") on " + Layout.name(k) + String.format(Locale.ROOT, " at (%.1f, %.1f), %.1f squares from the player on %s",
                    m.x - layout.originX[k], m.y - layout.originY[k], dist, Layout.name(own)));
            return m;
        }
    }

    /**
     * Why a chaser may not come at a square of floor k (null: it may): off the floor, not ground, outside the floor's
     * band or below its crossing height, over the shaft, on a path or its lip, not walked to from the start and back,
     * too near the player (stacked) or in their sight on their own floor (ahead of them, or near), or something already
     * there.
     */
    static String refusal(Ways ways, Layout layout, Level level, Player player, int own, int k, int x, int y) {
        int lx = x - layout.originX[k], ly = y - layout.originY[k];
        if (lx < 1 || ly < 1 || lx >= layout.width[k] - 1 || ly >= layout.depth[k] - 1) return "off the floor";
        String why = groundRefusal(ways, layout, level, k, x, y);
        if (why != null) return why;
        float sx = player.x + layout.shiftX(own, k), sy = player.y + layout.shiftY(own, k);
        if (Math.hypot(x + 0.5f - sx, y + 0.5f - sy) < NEAR) return "too near the player";
        // In sight on the player's floor: not ahead of them (within 70 degrees of their facing; the facing is (sin rot,
        // cos rot), Main.rotFor), nor within SEEN squares. Behind them it may: on the open bottom floor every square
        // is in sight, and the game's own spawner only keeps off the player's own square and those round it.
        if (ways.apart(k, own) == 0 && level.canSee(x + 0.5f, y + 0.5f, sx, sy)) {
            float dx = x + 0.5f - sx, dy = y + 0.5f - sy, d = (float) Math.hypot(dx, dy);
            float ahead = (dx * (float) Math.sin(player.rot) + dy * (float) Math.cos(player.rot)) / Math.max(0.01f, d);
            if (d < SEEN) return "in the player's sight, near";
            if (ahead > (float) Math.cos(Math.toRadians(70))) return "in the player's sight, ahead";
        }
        Tile t = level.getTileOrNull(x, y);
        if (level.checkEntityCollision(x + 0.5f, y + 0.5f, t.getFloorHeight(x + 0.5f, y + 0.5f) + 0.5f, 0.5f) != null) return "something there";
        return null;
    }

    /** The part of refusal that is about the square alone, the same whenever it is asked (the checks ask it again). */
    static String groundRefusal(Ways ways, Layout layout, Level level, int k, int x, int y) {
        int lx = x - layout.originX[k], ly = y - layout.originY[k];
        Tile t = level.getTileOrNull(x, y);
        if (t == null || !PitTests.stand(t) || !t.CanSpawnHere() || !t.hasRoomFor(0.65f)) return "not ground with room";
        float h = t.getFloorHeight(x + 0.5f, y + 0.5f);
        if (h < layout.bandLow(k) + 0.1f || h + 1f > layout.bandHigh(k)) return "outside the floor's band";
        if (k < layout.floors - 1 && h < layout.cross[k] + 0.3f) return "below the crossing height";
        String not = ways.refusalOn(k, lx, ly);
        if (not != null) return not;
        if (reach != null && reachFor == level) {
            int i = x + y * reach.W;
            if (reach.canon[i] != i || reach.blocked[i] || !reach.reach[i] || !reach.back[i]) return "not walked to from the start and back";
        }
        return null;
    }

    private static void count(String why) {
        Integer n = refused.get(why);
        refused.put(why, n == null ? 1 : n + 1);
    }

    /** The game's flag for Steam's achievement for the orb, off (it is a private field, off when the game makes one). */
    static void noAchievement(QuestItem orb) {
        try {
            java.lang.reflect.Field f = QuestItem.class.getDeclaredField("giveAchievement");
            f.setAccessible(true);
            f.setBoolean(orb, false);
        } catch (Exception none) {
            // Not there in this version of the game.
        }
    }

    // ------------------------------------------------------------------------------------------------ Steam

    /**
     * In a test, and while a custom game is played, the game's Steam is wrapped so that achievements go nowhere (each
     * is logged and counted instead); everything else is the game's. The game sets its Steam once the window is up
     * (DesktopStarter), so this is checked every frame. hold: false puts the game's own back.
     */
    static void guardSteam(boolean hold) {
        if (!hold) {
            if (SteamApi.api instanceof NoAchievements) SteamApi.api = ((NoAchievements) SteamApi.api).game;
            return;
        }
        if (SteamApi.api == null || SteamApi.api instanceof NoAchievements) return;
        SteamApiInterface game = SteamApi.api;
        SteamApi.api = new NoAchievements(game);
        String running;
        try {
            running = game.isAvailable() ? "is running for this game" : "is not running for this game";
        } catch (Throwable notYet) {
            running = "is not set going yet";
        }
        Main.log("Steam achievements are held back in this game (the game's " + game.getClass().getSimpleName() + "; Steam " + running + ")");
    }

    /** For the dev server: whether Steam is running for this game, or why that can't be asked. */
    static String steamState() {
        SteamApiInterface api = SteamApi.api;
        try {
            return (api instanceof NoAchievements ? "held back, " + ((NoAchievements) api).game.getClass().getSimpleName() : api.getClass().getSimpleName())
                    + (api.isAvailable() ? ", running" : ", not running");
        } catch (Throwable notYet) {
            return api.getClass().getSimpleName() + ", " + notYet;
        }
    }

    /** The achievements the game tried to grant in this run, held back. */
    static final List<String> heldAchievements = new ArrayList<String>();

    static final class NoAchievements implements SteamApiInterface {
        final SteamApiInterface game;

        NoAchievements(SteamApiInterface game) {
            this.game = game;
        }

        public boolean init() {
            return game.init();
        }

        public Array<String> getWorkshopFolders() {
            return game.getWorkshopFolders();
        }

        public void runCallbacks() {
            game.runCallbacks();
        }

        public void achieve(String name) {
            heldAchievements.add(name);
            Main.log("held back the Steam achievement " + name);
        }

        public void achieve(String name, int progress, int most) {
            heldAchievements.add(name);
            Main.log("held back the Steam achievement " + name + " (" + progress + " of " + most + ")");
        }

        public void dispose() {
            game.dispose();
        }

        public void uploadToWorkshop(Long id, String image, String title, String folder) {
            if (!Main.TEST) game.uploadToWorkshop(id, image, title, folder);   // never from a test
        }

        public boolean isAvailable() {
            return game.isAvailable();
        }
    }

    /** The game whose player left the pit holding the orb (through the way out, to the game's ending), or null. */
    private static Game escapedGame;
    /** The game whose player held the orb in the pit last frame, or null. */
    private static Game holdingInPit;

    /**
     * Called every frame before a level of floors may be made: notes when the player leaves the pit holding the orb.
     * Leaving the pit any other way (the game's intro warp before the pit is made, the menu, a death) is not an escape.
     */
    static void watchLeaving(Main main, Game game) {
        if (game == null) return;
        boolean inPit = main.tower != null && game.level == main.tower && Layout.now != null && Layout.now.goal != null;
        if (inPit) {
            holdingInPit = game.player.isHoldingOrb && !game.player.isDead ? game : null;
        } else if (holdingInPit == game && (Overworld.inside(game) || Overworld.NAME.equals(game.level.levelName))) {
            holdingInPit = null;   // out of a dungeon behind an entrance, back under the sky: the game goes on
        } else if (holdingInPit == game && main.tower != null && game.level != main.tower) {
            // The same game, in another level: the game's warp. (A game loaded from the menu is another Game.)
            holdingInPit = null;
            escapedGame = game;
            Main.log("the player left the pit with the orb: now in " + game.level.levelName + " (" + game.level.levelFileName + "), the game's own to the end");
        }
    }

    /** Whether this game's player has left the pit with the orb: no level of floors is made in the game's ending. */
    static boolean leftThePit(Game game) {
        return game != null && game == escapedGame;
    }
}
