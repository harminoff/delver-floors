package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Actor;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.items.Decoration;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.PositionedSound;
import com.interrupt.dungeoneer.entities.projectiles.Projectile;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.screens.GameScreen;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Monsters, items, things in flight and sounds on floors other than the player's.
 *
 * To the game another floor is far off to the side: a monster there doesn't move at all (the game leaves alone
 * every monster more than 17 squares from the player), a sound there is silent, and nothing but the player moves
 * between floors. Once a frame, before the game runs, this does three things:
 *
 *   - crossing: anything that moves (monsters, items, things in flight) and is past a crossing height is moved to
 *     the same spot on the floor above or below, by the one rule for crossing (Layout.crossTo), keeping its speed;
 *   - the other floors' things take their turn here instead of in the game's own loop (Entity.skipTick), each
 *     with the player and the eye moved for that turn to the spot on its floor that is stacked with the player's.
 *     So to a monster one floor down the player is where they would be if the floors were stacked, and a sound
 *     on another floor is placed against the player's stacked spot. A monster's sight of the player is also
 *     checked through the stacked floors (seesAcross): through a hole or down a stairwell yes, through a slab no;
 *   - the eye is kept on the player's floor between frames, so the game's own sounds are placed against it there
 *     on the frame the player crosses too.
 *
 * Drawing the other floors' things is ThingsSeen; sounds' figures are ThingsSound; saving is ThingsSave; the
 * test's own monsters and items are ThingsTest.
 */
final class Things {
    /** For the dev server: things hold still (they take no turns at all). */
    static boolean frozen;
    /** For the dev server: these things hold still whatever frozen says (true), or move whatever it says (false). */
    static final Map<Entity, Boolean> frozenOne = new IdentityHashMap<Entity, Boolean>();
    /** For the dev server: whether things on other floors take their turns with the player moved to the stacked spot. */
    static boolean stackedTurns = true;

    /** Crossings of things, for the dev server. */
    static int crossings;
    static String lastCrossing = "";
    static final Map<Entity, Integer> crossedBy = new IdentityHashMap<Entity, Integer>();
    /** Turns taken here last frame, for the dev server. */
    static int turnsLastFrame;
    /** Whether a turn is being taken here now, with the player moved by (shiftedX, shiftedY). */
    static boolean inStackedTurn;
    static float shiftedX, shiftedY;

    /** The last sounds started on another floor, for the dev server. */
    static final List<String> soundLog = new ArrayList<String>();
    private static final Map<Entity, Boolean> heard = new java.util.WeakHashMap<Entity, Boolean>();

    private Things() {
    }

    /** Called once a frame while the tower (any level with a Layout) is played, after the player's own crossing. */
    static void everyFrame(Main main, Game game) {
        ThingsSeen.putBack();
        Layout layout = Layout.now;
        Level level = game.level;
        Player player = game.player;
        if (layout == null || level == null || player == null) return;
        keepEyeOnPlayersFloor(layout, player);
        ThingsDeaths.everyFrame(layout, level, player);
        if (watching) watchJumps(layout, level, "the game's own turn");
        if (Main.TEST && (watching || player.isHoldingOrb)) watchSpeeds(layout, level, "the game's own turn");   // the chase's pushing
        crossAll(layout, level.entities);
        crossAll(layout, level.non_collidable_entities);
        int own = layout.floorAt(player.x, player.y);
        turnsLastFrame = 0;
        SightLines.resting = 0;
        if (game.gameOver || (OverlayManager.instance != null && OverlayManager.instance.shouldPauseGame())) return;
        float delta = gameDelta(game);
        beginHolding(player);
        ThingsLights.beginFrame(layout);
        takeTurns(layout, level, player, own, level.entities, delta);
        takeTurns(layout, level, player, own, level.non_collidable_entities, delta);
        ThingsEmitters.takeTurns(layout, level, own, delta);
        ThingsTileSounds.everyFrame(layout, level, player, own);
        listenForNewSounds(layout, level, own);
        if (watching) watchJumps(layout, level, null);
        ThingsReach.everyFrame(layout, level, player, own);
        beforeGamesTurn(player);
    }

    /**
     * Whether things are watched for jumps (below). It looks at every thing twice a frame, so it is on only with
     * the test's own things (DELVERFLOORS_THINGS), not in a level with tens of thousands of them.
     */
    static boolean watching = ThingsTest.WANTED;

    /** How many times a thing has jumped further in one frame than it could move, and the last time. */
    static int jumps;
    static String lastJump = "";
    private static final Map<Entity, float[]> lastAt = new java.util.WeakHashMap<Entity, float[]>();

    /**
     * Watches for a thing moved further between two looks than anything moves in a frame (more than a square),
     * crossings left aside: what: where it was moved (null: only remember where things are).
     */
    private static void watchJumps(Layout layout, Level level, String what) {
        for (Entity e : all(level)) {
            float[] was = lastAt.get(e);
            if (what != null && was != null && (Math.abs(e.x - was[0]) > 1f || Math.abs(e.y - was[1]) > 1f || Math.abs(e.z - was[2]) > 1f)) jumped(layout, e, was, what);
            if (was == null) lastAt.put(e, was = new float[3]);
            was[0] = e.x;
            was[1] = e.y;
            was[2] = e.z;
        }
    }

    /** Things already reported with a speed that is not a number or no end of one (a test watch: the first sighting only). */
    private static final java.util.Set<Entity> brokenSpeeds = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<Entity, Boolean>());
    static int speedsBroken;
    static String lastSpeedBroken = "";

    static boolean finite(Entity e) {
        return !Float.isNaN(e.xa) && !Float.isInfinite(e.xa) && !Float.isNaN(e.ya) && !Float.isInfinite(e.ya) && !Float.isNaN(e.za) && !Float.isInfinite(e.za);
    }

    /** In a test, every monster whose speed is not a finite number, the first time it is seen so. */
    private static void watchSpeeds(Layout layout, Level level, String what) {
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e instanceof Monster && !finite(e) && !brokenSpeeds.contains(e)) speedBroke(layout, level, e, what);
        }
    }

    private static void speedBroke(Layout layout, Level level, Entity e, String what) {
        brokenSpeeds.add(e);
        speedsBroken++;
        StringBuilder near = new StringBuilder();
        for (int i = 0; i < level.entities.size; i++) {
            Entity o = level.entities.get(i);
            if (o == e || !(o instanceof Monster) || Math.abs(o.x - e.x) > 1.5f || Math.abs(o.y - e.y) > 1.5f) continue;
            near.append(String.format(java.util.Locale.ROOT, "; %s at %s, moving %s %s %s, %.3f apart along the map, %.3f in height",
                    name(o), where(layout, o), o.xa, o.ya, o.za, Math.hypot(o.x - e.x, o.y - e.y), o.z - e.z));
        }
        Monster m = e instanceof Monster ? (Monster) e : null;
        lastSpeedBroke(String.format(java.util.Locale.ROOT, "%s in %s on frame %d: at %s, moving %s %s %s%s%s", name(e), what, Gdx.graphics.getFrameId(),
                where(layout, e), e.xa, e.ya, e.za, m == null ? "" : String.format(java.util.Locale.ROOT, ", aim (%.3f, %.3f), its speed %s, floating %b, onFloor %b",
                        m.targetx - layout.originX[layout.floorAt(e.x, e.y)], m.targety - layout.originY[layout.floorAt(e.x, e.y)], m.speed, m.floating, m.isOnFloor), near));
    }

    private static void lastSpeedBroke(String text) {
        lastSpeedBroken = text;
        Main.log("a monster's speed broke: " + text);
    }

    /** Forgets where a thing was, after it was put somewhere on purpose (the dev server). */
    static void putOnPurpose(Entity e) {
        lastAt.remove(e);
    }

    private static void jumped(Layout layout, Entity e, float[] was, String what) {
        jumps++;
        int k = layout.floorAt(was[0], was[1]);
        lastJump = String.format(java.util.Locale.ROOT, "%s in %s on frame %d: from (%.3f, %.3f, feet %.3f, floor %s) to %s, moving %.4f %.4f %.4f",
                name(e), what, Gdx.graphics.getFrameId(), was[0] - layout.originX[k], was[1] - layout.originY[k], was[2] - 0.5f, Layout.name(k), where(layout, e), e.xa, e.ya, e.za);
        Main.log("a thing jumped: " + lastJump);
    }

    /** Called once a level of floors is the one played (Main.install): the test's things, and the layout written beside the save. */
    static void installed(Game game, Level level) {
        ThingsTest.populate(level);
        WaterTest.populate(level);
        ThingsSave.remember(game);
    }

    /** Whether a thing moves of itself and so may cross: monsters and other creatures, items, things in flight. */
    static boolean moves(Entity e) {
        return (e instanceof Actor && !(e instanceof Player)) || e instanceof Item || e instanceof Projectile;
    }

    /** Whether a thing's turn asks where the player is: what moves, and sounds. */
    static boolean asksForPlayer(Entity e) {
        return moves(e) || e instanceof PositionedSound;
    }

    /**
     * Whether a thing is drawn: everything in the level's lists but the player and the level's lights. A light that
     * is seen (a torch: its flame is its picture) is drawn.
     */
    static boolean drawn(Entity e) {
        return !(e instanceof Player) && (!(e instanceof Light) || (!e.hidden && e.artType != Entity.ArtType.hidden));
    }

    static boolean isFrozen(Entity e) {
        if (frozen && e instanceof Decoration) return false;   // a candle: with no turn it gives no light (ThingsLights keeps it steady)
        if (frozenOne.isEmpty()) return frozen && moves(e);
        Boolean one = frozenOne.get(e);
        return one != null ? one : frozen && moves(e);
    }

    // ---- crossing ----

    private static void crossAll(Layout layout, Array<Entity> list) {
        if (list == null) return;
        for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e != null && e.isActive && moves(e) && !isFrozen(e) && !Coop.placedByPartner(e)) {
                keepLow(layout, e);
                cross(layout, e, 0);
            }
        }
    }

    /**
     * In a level of thin layers (the layers test, a maze in layers: a passage high, crossing 1.125 over the floor), a flying
     * monster is kept a quarter below its layer's crossing height. The game's animated skull flies 1.1 over the floor and
     * crossed up into the layer above, standing still, and was led away from there. And it ducks: a doorway is lower than
     * it flies (duck).
     */
    private static void keepLow(Layout layout, Entity e) {
        if (!(e instanceof Monster) || !((Monster) e).floating) return;
        if (Overworld.STYLE.equals(layout.kind)) {
            OverworldCreatures.keepLow((Monster) e);   // outdoors the roof is the sky
            return;
        }
        int k = layout.floorAt(e.x, e.y);
        if (k < 0 || !layout.thin()) return;   // (not the weave's storeys)
        duck(layout, k, (Monster) e);
        if (k == 0) return;
        float top = layout.cross[k - 1] + 0.5f - 0.25f;   // its z: its feet are 0.5 under it, as crossing has them
        // Over a ramp's upper steps it rises with the ground, its feet a little over it, and so crosses up as a walker
        // does: kept under the crossing height everywhere, a flier never climbed to the layer above.
        Level level = Game.instance == null ? null : Game.instance.level;
        Tile under = level == null ? null : level.getTileOrNull((int) Math.floor(e.x), (int) Math.floor(e.y));
        if (under != null && !under.blockMotion) top = Math.max(top, under.floorHeight + 0.5f + 0.3f);
        Monster m = (Monster) e;
        if (m.z > top) m.z = top;
        if (m.targetz > top) m.targetz = top;
    }

    /**
     * Brings a flying monster down to pass under a low roof (a room's doorway, 1.1 over the floor) where it is or a little
     * ahead of it, towards its aim: its head a little under it, a few frames' sinking, and never lower than a walker.
     */
    private static void duck(Layout layout, int k, Monster m) {
        Level level = Game.instance == null ? null : Game.instance.level;
        if (level == null) return;
        Tile under = level.getTileOrNull((int) Math.floor(m.x), (int) Math.floor(m.y));
        if (under == null || under.IsSolid()) return;
        float dx = m.targetx - m.x, dy = m.targety - m.y, far = (float) Math.hypot(dx, dy);
        if (far > 0.01f) {
            dx /= far;
            dy /= far;
        }
        float roof = Float.MAX_VALUE;
        for (int i = 0; i < 6; i++) {
            float ahead = i == 4 ? 0.7f : i == 5 ? 1.2f : 0f;
            float x = m.x + dx * ahead + (i < 4 ? (i % 2 == 0 ? -1 : 1) * m.collision.x : 0f), y = m.y + dy * ahead + (i < 4 ? (i < 2 ? -1 : 1) * m.collision.y : 0f);
            if (layout.floorAt(x, y) != k) continue;
            Tile t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
            if (t == null || t.IsSolid() || Math.abs(t.floorHeight - under.floorHeight) > 0.6f) continue;
            roof = Math.min(roof, t.getCeilHeight(x, y));
        }
        if (roof == Float.MAX_VALUE) return;
        float most = Math.max(roof + 0.5f - m.collision.z - 0.05f, under.getFloorHeight(m.x, m.y) + 0.5f);
        if (m.z > most) m.z = Math.max(most, m.z - 2f * Math.min(0.1f, Gdx.graphics.getDeltaTime()));
        if (m.targetz > most) m.targetz = most;
    }

    /**
     * Moves a thing to the floor below or above when it is past the crossing height, again if that is still due,
     * as the player is moved (Main.crossIfDue). forced: 1 or -1 moves it one floor down or up now. Returns how many.
     */
    static int cross(Layout layout, Entity e, int forced) {
        int moved = 0;
        for (int guard = 0; guard < layout.floors; guard++) {
            int from = layout.floorAt(e.x, e.y);
            int to = forced != 0 ? from + forced : layout.crossTo(e.x, e.y, e.z - 0.5f);
            if (to < 0 || to >= layout.floors) break;
            String before = where(layout, e);
            move(e, layout.shiftX(from, to), layout.shiftY(from, to));
            moved++;
            crossings++;
            Integer n = crossedBy.get(e);
            crossedBy.put(e, n == null ? 1 : n + 1);
            lastCrossing = name(e) + ", " + Layout.name(from) + " to " + Layout.name(to) + " on frame " + Gdx.graphics.getFrameId()
                    + ": before " + before + ", after " + where(layout, e) + String.format(", moving %.4f %.4f %.4f", e.xa, e.ya, e.za);
            Main.log("a thing crossed: " + lastCrossing);
            if (forced != 0) break;
        }
        return moved;
    }

    /** Moves a thing along the map, keeping its speed, and with it where a monster was heading. */
    static void move(Entity e, float dx, float dy) {
        e.x += dx;
        e.y += dy;
        if (e instanceof Monster) {
            Monster m = (Monster) e;
            m.targetx += dx;
            m.targety += dy;
            m.last_targetx += dx;
            m.last_targety += dy;
        }
        // Attached things (a monster's light, say) follow by themselves on its next turn.
    }

    // ---- turns on other floors ----

    private static void takeTurns(Layout layout, Level level, Player player, int own, Array<Entity> list, float delta) {
        if (list == null) return;
        // By index, as a turn can add to the list (a sound, a thing in flight); those take their turn this frame too.
        for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e == null || !e.isActive) continue;
            if (SightLines.rests(layout, e) || silent(layout, player, e, own)) {   // nothing would come of its turn
                e.skipTick = true;
                continue;
            }
            if (holding && moves(e)) lookAt(e);
            ThingsLights.look(layout, e, own);
            if (!asksForPlayer(e)) {
                // Emitters (and torches) ask where the eye is, not the player: their turns are a floor at a time, later.
                if (stackedTurns && ThingsEmitters.on && ThingsEmitters.emits(e)) {
                    int floor = layout.floorAt(e.x, e.y);
                    if (floor != own) ThingsEmitters.waitTurn(layout, e, floor);
                }
                continue;
            }
            if (isFrozen(e)) {
                e.skipTick = true;
                continue;
            }
            int floor = layout.floorAt(e.x, e.y);
            // On the player's own floor only a chaser led to them (a maze in layers: its way leaves the floor and comes
            // back, and the game moves no monster more than 17 squares from the player).
            if (floor == own && !(e instanceof Monster && Escape.leads((Monster) e)) || !stackedTurns || Coop.partnerRuns(e)) continue;
            takeStackedTurn(layout, level, player, e, floor, own, delta);
        }
    }

    /** Whether a lasting sound (a fire's crackle, water) is not playing and too far off to be heard, so that its turn would do nothing. */
    private static boolean silent(Layout layout, Player player, Entity e, int own) {
        if (e.getClass() != com.interrupt.dungeoneer.entities.AmbientSound.class || Coop.partnerRuns(e)) return false;
        com.interrupt.dungeoneer.entities.AmbientSound s = (com.interrupt.dungeoneer.entities.AmbientSound) e;
        int k = layout.floorAt(e.x, e.y);
        if (k < 0 || own < 0 || s.curVolume > 0f) return false;
        return Math.max(Math.abs(e.x - player.x - layout.shiftX(own, k)), Math.abs(e.y - player.y - layout.shiftY(own, k))) > s.radius + 0.5f;
    }

    // ---- experience ----
    //
    // The game gives the player experience for any monster's death (Monster.die, when givesExp is set), whoever killed
    // it. In one flat level that is nearly always the player: a monster takes turns only within 17 squares of them. In a
    // level of floors every floor's monsters are awake (against the stacked spot), fall down the shaft, walk onto traps
    // and hit each other, so a "Level Up" came with no fight. So here experience is given only for a monster the player
    // has hurt, on any floor, their own included: every other monster's givesExp is held off from before the first
    // turn of the frame until the game's turn and the player's are over (released by the first hook as the frame is
    // drawn, FloorsHook, or at the start of the next frame, or before a save), and given back after.
    //
    // Hurt by the player: its health fell during a frame in which the player was swinging and it stood within reach,
    // or a thing in flight of the player's (an arrow, a spell, an explosion, a thrown thing) was near it. A monster at
    // zero health lives on for 22 ticks before it dies (Monster.tick), so it is marked well before then, and stays the
    // player's if it is knocked or falls onto another floor, or burns.

    /** Monsters the player has hurt (this level's). */
    static final Map<Monster, Boolean> hurtByPlayer = new IdentityHashMap<Monster, Boolean>();
    /** For the dev server: experience only for monsters the player hurt (true), or by the game's own rule (false). */
    static boolean holdExperience = true;
    /** Experience the game gave this level that the holding did not explain, for the dev server (0 when it holds). */
    static int unexplainedExp;
    static String lastExpRise = "";
    /** Monsters whose givesExp is held off now; every monster looked at this frame and its health then. */
    private static final List<Monster> held = new ArrayList<Monster>();
    private static final List<Monster> looked = new ArrayList<Monster>();
    private static int[] hpThen = new int[512];
    /** Where the player's things in flight were this frame (x, y pairs). */
    private static float[] playersThings = new float[16];
    private static final List<Entity> playersThingsSeen = new ArrayList<Entity>();
    private static int playersThingsCount;
    private static boolean holding, swingingThen;
    private static int expThen;
    /** How near a monster has to be to the player swinging, or to one of their things in flight, to count as hurt by them. */
    private static final float REACH = 3f;

    /** Starts the frame's holding: called before the first turn, when the game is about to take its turn too. */
    private static void beginHolding(Player player) {
        releaseExperience();
        holding = true;
        swingingThen = player.handAnimateTimer > 0f;
        playersThingsCount = 0;
    }

    /** Looks at one monster or thing in flight before any turn of the frame touches it. */
    private static void lookAt(Entity e) {
        if (e instanceof Monster) {
            Monster m = (Monster) e;
            if (looked.size() == hpThen.length) hpThen = java.util.Arrays.copyOf(hpThen, hpThen.length * 2);
            hpThen[looked.size()] = m.hp;
            looked.add(m);
            if (holdExperience && m.givesExp && !hurtByPlayer.containsKey(m)) {
                m.givesExp = false;
                held.add(m);
            }
        } else if (playersThing(e)) {
            if (playersThingsCount * 2 + 2 > playersThings.length) playersThings = java.util.Arrays.copyOf(playersThings, playersThings.length * 2);
            playersThings[playersThingsCount * 2] = e.x;
            playersThings[playersThingsCount * 2 + 1] = e.y;
            if (playersThingsSeen.size() == playersThingsCount) playersThingsSeen.add(e);
            else playersThingsSeen.set(playersThingsCount, e);
            playersThingsCount++;
        }
    }

    /**
     * A thing in flight of the player's: an arrow or a spell (an explosion it sets off goes off where it hits), or a
     * thing they threw (only the player throws things).
     */
    private static boolean playersThing(Entity e) {
        if (e instanceof Projectile || e instanceof com.interrupt.dungeoneer.entities.projectiles.Missile) return e.owner instanceof Player;
        return e instanceof Item && !e.isOnFloor && Math.abs(e.xa) + Math.abs(e.ya) > 0.03f;
    }

    /** Remembers the experience before the game's own turn: everything this mod gives a turn has had it. */
    private static void beforeGamesTurn(Player player) {
        expThen = player.exp;
    }

    /**
     * Ends the frame's holding: gives back every held monster's experience, and marks the monsters the player hurt this
     * frame. Called once the game's turn and the player's are over (the first hook as the frame is drawn), at the start
     * of every frame, and before a save. Does nothing when nothing is held.
     */
    static void releaseExperience() {
        if (!holding) return;
        holding = false;
        for (int i = 0; i < held.size(); i++) held.get(i).givesExp = true;
        held.clear();
        Player player = Game.instance == null ? null : Game.instance.player;
        if (player != null) {
            boolean swinging = swingingThen || player.handAnimateTimer > 0f;
            for (int i = 0; i < looked.size(); i++) {
                Monster m = looked.get(i);
                if (m.hp < hpThen[i] && !hurtByPlayer.containsKey(m) && byPlayer(m, player, swinging)) {
                    hurtByPlayer.put(m, Boolean.TRUE);
                    Main.log("marked hurt by the player: " + name(m) + " (health " + hpThen[i] + " to " + m.hp + ") " + byWhat);
                }
            }
            if (player.exp != expThen) expRose(player.exp - expThen, "the game's own turn (the player's floor " + Layout.name(Layout.now == null ? 0 : Layout.now.floorAt(player.x, player.y)) + ")");
        }
        looked.clear();
        playersThingsCount = 0;
    }

    static boolean held(Monster m) {
        return holding && held.contains(m);
    }

    /** Its experience stays off: it is another player's (Coop). */
    static void letGo(Monster m) {
        held.remove(m);
    }

    private static String byWhat = "";

    private static boolean byPlayer(Monster m, Player player, boolean swinging) {
        if (swinging && Math.abs(m.x - player.x) < REACH && Math.abs(m.y - player.y) < REACH) {
            byWhat = "by the player's swing";
            return true;
        }
        for (int i = 0; i < playersThingsCount; i++) {
            if (Math.abs(m.x - playersThings[i * 2]) < REACH && Math.abs(m.y - playersThings[i * 2 + 1]) < REACH) {
                Entity t = playersThingsSeen.get(i);
                byWhat = "by a thing in flight near it: " + t.getClass().getSimpleName() + " " + name(t) + ", its owner " + (t.owner == null ? "none" : t.owner.getClass().getSimpleName());
                return true;
            }
        }
        return false;
    }

    /** Experience rose during a turn: written to the game's output with the monsters that died then and whether the player had hurt them. */
    private static void expRose(int by, String when) {
        StringBuilder died = new StringBuilder();
        int explained = 0;
        for (int i = 0; i < looked.size(); i++) {
            Monster m = looked.get(i);
            if (m.isActive && m.hp > 0) continue;
            boolean players = hurtByPlayer.containsKey(m);
            if (players && !m.isActive) explained += 3 + m.level;
            died.append(died.length() == 0 ? "" : ", ").append(m.name).append(m.isActive ? " (dying)" : "").append(players ? " (hurt by the player)" : "");
        }
        if (by > explained) unexplainedExp += by - explained;
        lastExpRise = String.format(java.util.Locale.ROOT, "by %d in %s on frame %d; dead or dying: %s", by, when, Gdx.graphics.getFrameId(), died.length() == 0 ? "none" : died);
        Main.log("experience rose " + lastExpRise);
    }

    /** One turn of a thing on another floor, with the player and the eye moved to the spot on its floor stacked with the player's. */
    /** How far along the map from a monster that can't see the player across the floors the player is stood for its turn. */
    static final float UNSEEN_OFF = 0.8f;

    private static void takeStackedTurn(Layout layout, Level level, Player player, Entity e, int floor, int own, float delta) {
        float sx = layout.shiftX(own, floor), sy = layout.shiftY(own, floor);
        int view = Coop.viewFloor(layout, player);   // their own floor, but when they watch their partner
        PerspectiveCamera camera = GameManager.renderer == null ? null : GameManager.renderer.camera;
        boolean wasInvisible = player.invisible;
        float realX = player.x, realY = player.y, eyeX = 0f, eyeZ = 0f;
        player.x += sx;
        player.y += sy;
        if (camera != null) {
            eyeX = camera.position.x;
            eyeZ = camera.position.z;
            camera.position.x += layout.shiftX(view, floor);
            camera.position.z += layout.shiftY(view, floor);
        }
        // An emitter it carries also asks whether it is in the eye's view: that is worked out again for the moved eye.
        boolean carries = camera != null && ThingsEmitters.on && ThingsEmitters.carriesEmitter(e, camera.position.x, camera.position.y, camera.position.z);
        if (carries) camera.update();
        inStackedTurn = true;
        shiftedX = sx;
        shiftedY = sy;
        try {
            // The game leaves a monster alone when the player is more than 17 squares off along the map (Monster.tick),
            // so only a nearer one's sight is worked out: a long line through the floors is costly to check.
            if (e instanceof Monster && Math.abs(player.x - e.x) <= 17f && Math.abs(player.y - e.y) <= 17f) {
                // A monster sees the player only if the floors stacked leave a way open between them. If they can be
                // seen only through a stairwell that leaves the monster's floor's part of the map (the player at its
                // foot, say), the monster is shown the player where that way leaves its floor, and goes there.
                Sight sight = sight(layout, level, e.x, e.y, e.z, floor, player.x, player.y, player.z, own);
                if (!sight.sees) {
                    player.invisible = true;
                    // The game sees even an unseen player within 0.75 along the map (as if it bumped into them), so a
                    // monster right under a deck or a slab would see the player standing on it: keep it further off.
                    float dx = player.x - e.x, dy = player.y - e.y, d = (float) Math.sqrt(dx * dx + dy * dy);
                    if (d < UNSEEN_OFF) {
                        if (d < 0.001f) {
                            dx = 1f;
                            dy = 0f;
                            d = 1f;
                        }
                        player.x = e.x + dx / d * UNSEEN_OFF;
                        player.y = e.y + dy / d * UNSEEN_OFF;
                    }
                } else if (sight.leaves && (!level.canSee(e.x, e.y, player.x, player.y)
                        || !holds(layout, level, floor, player.x - layout.originX[floor], player.y - layout.originY[floor], player.z - 0.5f))) {
                    // Shown where the way leaves its floor when its own part is closed between them, or when the stacked
                    // spot is somewhere else in its own part (the weave's stair: the top of the next storey's own stair,
                    // 4 below the player, which the game's path finding would reach the long way round).
                    player.x = sight.leaveX;
                    player.y = sight.leaveY;
                }
                lastSight = sight;
                sights.put(e, sight);
            }
            // A chaser the pit's escape leads to the player (Escape.leads) takes its turn with the player unseen: one
            // that saw them would stop to cast or shoot at the stacked spot (the game's monster stands still after each)
            // instead of walking the way Escape aims it.
            if (e instanceof Monster && Escape.leads((Monster) e)) {
                standOff(player, e);
                player.invisible = true;
            }
            float wasX = e.x, wasY = e.y, wasZ = e.z;
            int exp = player.exp;
            boolean finiteBefore = finite(e);
            boolean alertedBefore = e instanceof Monster && ((Monster) e).alerted;
            e.tick(level, delta);   // its experience is held off unless the player hurt it (see releaseExperience)
            if (Main.TEST && alertedBefore && !((Monster) e).alerted) Main.log(String.format(java.util.Locale.ROOT,
                    "%s on floor %s forgot the player: at (%.3f, %.3f, feet %.3f), the player stood at (%.3f, %.3f, %.3f)%s, sight %s",
                    name(e), Layout.name(floor), e.x - layout.originX[floor], e.y - layout.originY[floor], e.z - 0.5f,
                    player.x - layout.originX[floor], player.y - layout.originY[floor], player.z, player.invisible ? " unseen" : "",
                    sights.get(e) == null ? "none" : sights.get(e).text(layout)));
            if (Main.TEST && finiteBefore && !finite(e)) speedBroke(layout, level, e, "a stacked turn on floor " + Layout.name(floor)
                    + String.format(java.util.Locale.ROOT, ", the player stood at (%.3f, %.3f, %.3f), delta %s", player.x - layout.originX[floor], player.y - layout.originY[floor], player.z, delta));
            if (player.exp != exp) expRose(player.exp - exp, "the turn of " + name(e) + " on floor " + Layout.name(floor));
            if (Math.abs(e.x - wasX) > 1f || Math.abs(e.y - wasY) > 1f || Math.abs(e.z - wasZ) > 1f)
                jumped(layout, e, new float[] {wasX, wasY, wasZ}, String.format(java.util.Locale.ROOT, "a turn on floor %s, the player at (%.3f, %.3f, %.3f)%s", Layout.name(floor),
                        player.x - layout.originX[floor], player.y - layout.originY[floor], player.z, e instanceof Monster && sights.get(e) != null ? " sight " + sights.get(e).text(layout) : ""));
        } finally {
            inStackedTurn = false;
            player.invisible = wasInvisible;
            player.x = realX;
            player.y = realY;
            if (camera != null) {
                camera.position.x = eyeX;
                camera.position.z = eyeZ;
                if (carries) camera.update();
            }
        }
        e.skipTick = true;   // the game's own loop is not to run it again this frame
        turnsLastFrame++;
    }

    /**
     * Stands a player where a led chaser's turn moves it along: at most 16 squares off along the map, as the game moves no
     * monster further from the player, and not within 4, as one right under or over the player would take itself to have
     * reached them, and stand there hitting them through the slab. The caller puts the player back.
     */
    static void standOff(Player player, Entity chaser) {
        float dx = player.x - chaser.x, dy = player.y - chaser.y;
        if (Math.abs(dx) < 4f && Math.abs(dy) < 4f) dx = 8f;
        player.x = chaser.x + Math.max(-16f, Math.min(16f, dx));
        player.y = chaser.y + Math.max(-16f, Math.min(16f, dy));
    }

    /**
     * Whether a line from (x, y, z) to (x2, y2, z2), both given in floor's part of the map, is open through the
     * floors as they look stacked: each point of it is checked in the part of the floor whose band holds its
     * height, so it passes through holes and stairwells and stops at slabs and walls.
     */
    static boolean seesAcross(Layout layout, float x, float y, float z, int floor, float x2, float y2, float z2) {
        float dx = x2 - x, dy = y2 - y, dz = z2 - z;
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = Math.max(2, (int) (length / 0.1f));
        Level level = Game.instance.level;
        for (int i = 1; i < steps; i++) {
            float t = i / (float) steps;
            float px = x + dx * t, py = y + dy * t, h = z + dz * t;
            float lx = px - layout.originX[floor], ly = py - layout.originY[floor];
            int k = floorForHeight(layout, h);
            if (k < 0 || lx < 0f || ly < 0f || lx >= layout.width[k] || ly >= layout.depth[k]) return false;
            Tile tile = level.getTileOrNull((int) (layout.originX[k] + lx), (int) (layout.originY[k] + ly));
            if (tile == null || tile.IsSolid() || tile.blockMotion) return false;
            if (h < tile.getFloorHeight(px, py) || h > tile.getCeilHeight(px, py)) return false;
        }
        return true;
    }

    /** What a monster on another floor makes of the player: whether it sees them, and where its way to them leaves its floor. */
    static final class Sight {
        boolean sees, straight, byWay, leaves;
        float leaveX, leaveY;
        int floor;

        String text(Layout layout) {
            return String.format(java.util.Locale.ROOT, "{\"sees\":%b,\"straight\":%b,\"byWay\":%b,\"leaves\":%s}", sees, straight, byWay,
                    leaves ? String.format(java.util.Locale.ROOT, "[%.2f,%.2f]", leaveX - layout.originX[floor], leaveY - layout.originY[floor]) : "null");
        }
    }

    /** The last monster's sight worked out here, and each monster's last, for the dev server. */
    static Sight lastSight;
    static final Map<Entity, Sight> sights = new java.util.WeakHashMap<Entity, Sight>();

    /**
     * Whether something at (x, y, z) on floor sees the player at the stacked spot (x2, y2, z2) on floor target,
     * both given in floor's part of the map. Either of two ways:
     *
     *   - straight: the line between them is open through the floors as they look stacked (seesAcross): through a
     *     hole, say, but never through a slab;
     *   - by way of the floors' links: as the game sees on one floor (along the map, heights left aside), going
     *     on into the next floor's part where the two are linked (a stairwell built the same in both parts, or a
     *     place where they meet past the slab's middle) and either its own part is closed or the line's height has
     *     left it for the next one's. So a monster at the top of a stairwell sees the player at its foot, and one
     *     at the foot sees the player at the top, as in one flat level, but not through a floor.
     *
     * leaveX, leaveY: the last point on the line still open in floor's own part, where the way leaves it.
     */
    static Sight sight(Layout layout, Level level, float x, float y, float z, int floor, float x2, float y2, float z2, int target) {
        Sight sight = new Sight();
        sight.floor = floor;
        sight.straight = seesAcross(layout, x, y, z, floor, x2, y2, z2);
        float dx = x2 - x, dy = y2 - y, dz = z2 - z;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(2, (int) (length / 0.1f));
        int k = floor, dir = target > floor ? 1 : -1;
        boolean open = true;
        float lastX = x, lastY = y, lastLX = x - layout.originX[floor], lastLY = y - layout.originY[floor];
        for (int i = 1; i <= steps && open; i++) {
            float t = i / (float) steps;
            float px = x + dx * t, py = y + dy * t, h = z + dz * t;
            float lx = px - layout.originX[floor], ly = py - layout.originY[floor];
            boolean here = openAt(layout, level, k, lx, ly);
            int next = k + dir;
            boolean canGo = k != target && openAt(layout, level, next, lx, ly);
            // Go on into the next floor's part where this floor's is closed and the two were linked at the last
            // open point, or where the line's height has left this floor's part for the next one's and the two are
            // linked here or were at the last point (a long stair shared by two parts only where they meet).
            boolean go = canGo && (!here ? link(layout, level, k, next, lastLX, lastLY)
                    : (link(layout, level, k, next, lx, ly) || link(layout, level, k, next, lastLX, lastLY))
                            && !holds(layout, level, k, lx, ly, h) && holds(layout, level, next, lx, ly, h));
            if (go) {
                if (k == floor) {
                    sight.leaves = true;
                    sight.leaveX = lastX;
                    sight.leaveY = lastY;
                }
                k = next;
            } else if (!here) {
                open = false;
                break;
            }
            if (k == floor) {
                lastX = px;
                lastY = py;
            }
            lastLX = lx;
            lastLY = ly;
        }
        // The way ends on the player's floor, or still on a floor between whose part holds the player's height there
        // (a stairwell is built the same in both floors' parts, so its foot is open in the upper floor's part too).
        boolean reached = k == target;
        if (open && !reached) reached = holds(layout, level, k, x2 - layout.originX[floor], y2 - layout.originY[floor], z2 - 0.5f);
        sight.byWay = open && reached;
        sight.sees = sight.straight || sight.byWay;
        return sight;
    }

    /** Whether floor k's part of the map is open at a local place, as the game sees along the map (Level.canSee). */
    static boolean openAt(Layout layout, Level level, int k, float lx, float ly) {
        if (k < 0 || k >= layout.floors || lx < 0f || ly < 0f || lx >= layout.width[k] || ly >= layout.depth[k]) return false;
        Tile tile = level.getTileOrNull((int) (layout.originX[k] + lx), (int) (layout.originY[k] + ly));
        return tile != null && !tile.IsSolid() && !tile.hide && tile.ceilHeight > tile.floorHeight;
    }

    /** Whether floor k's part at a local place holds a height: between its floor and its ceiling, give or take a little. */
    static boolean holds(Layout layout, Level level, int k, float lx, float ly, float h) {
        if (!openAt(layout, level, k, lx, ly)) return false;
        Tile tile = level.getTileOrNull((int) (layout.originX[k] + lx), (int) (layout.originY[k] + ly));
        return h >= tile.floorHeight - 0.1f && h <= tile.ceilHeight + 0.1f;
    }

    /** Whether floors j and k are linked at a local place: built the same in both parts there (a stairwell), or meeting there. */
    static boolean link(Layout layout, Level level, int j, int k, float lx, float ly) {
        if (!openAt(layout, level, j, lx, ly) || !openAt(layout, level, k, lx, ly)) return false;
        Tile a = level.getTileOrNull((int) (layout.originX[j] + lx), (int) (layout.originY[j] + ly));
        Tile b = level.getTileOrNull((int) (layout.originX[k] + lx), (int) (layout.originY[k] + ly));
        return Math.abs(a.floorHeight - b.floorHeight) < 0.01f || meet(layout, level, j, k, lx, ly);
    }

    /** Whether floors j and k (next to each other) meet at a local place: the upper one open below its slab's middle there, the lower one above it. */
    static boolean meet(Layout layout, Level level, int j, int k, float lx, float ly) {
        int upper = Math.min(j, k), lower = Math.max(j, k);
        if (upper < 0 || lower >= layout.floors) return false;
        float split = layout.split[upper];
        Tile above = level.getTileOrNull((int) (layout.originX[upper] + lx), (int) (layout.originY[upper] + ly));
        Tile below = level.getTileOrNull((int) (layout.originX[lower] + lx), (int) (layout.originY[lower] + ly));
        return above != null && below != null && above.floorHeight < split && below.ceilHeight > split;
    }

    /** The floor whose band holds a height, or -1. */
    static int floorForHeight(Layout layout, float h) {
        for (int k = 0; k < layout.floors; k++) {
            if (h >= layout.bandLow(k) && h <= layout.bandHigh(k)) return k;
        }
        return -1;
    }

    /** The time a frame's turn takes, as the game works it out (GameScreen and Game.tick), from the last frame's time. */
    static float gameDelta(Game game) {
        float delta = GameScreen.resetDelta ? 1f / 60f : Math.min(Gdx.graphics.getDeltaTime(), 0.083f);
        return delta * 60f * game.GetGameTimeScale();
    }

    /**
     * The eye (the camera) is only moved to the player in the game's drawing, after its turn. On the frame the
     * player crosses, the game's own sounds would be placed against an eye still on the floor left behind, so the
     * eye goes with the player at once.
     */
    private static void keepEyeOnPlayersFloor(Layout layout, Player player) {
        if (GameManager.renderer == null || GameManager.renderer.camera == null) return;
        PerspectiveCamera camera = GameManager.renderer.camera;
        int eye = layout.floorAt(camera.position.x, camera.position.z), own = Coop.viewFloor(layout, player);
        if (eye == own) return;
        camera.position.x += layout.shiftX(eye, own);
        camera.position.z += layout.shiftY(eye, own);
    }

    // ---- sounds ----

    /** Sounds that started on another floor this frame (a monster's cry, a landing): what the game would play against what it plays. */
    private static void listenForNewSounds(Layout layout, Level level, int own) {
        Array<Entity> list = level.non_collidable_entities;
        if (list == null) return;
        for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (!(e instanceof PositionedSound) || e instanceof ThingsSound.Probe || heard.containsKey(e)) continue;
            heard.put(e, Boolean.TRUE);
            int floor = layout.floorAt(e.x, e.y);
            if (floor == own) continue;
            PositionedSound s = (PositionedSound) e;
            float[] game = ThingsSound.figures(s, 0f, 0f);
            float[] now = ThingsSound.figures(s, layout.shiftX(own, floor), layout.shiftY(own, floor));
            String line = String.format(java.util.Locale.ROOT,
                    "{\"frame\":%d,\"sound\":\"%s\",\"floor\":\"%s\",\"local\":[%.2f,%.2f],\"playerFloor\":\"%s\",\"game\":{\"volume\":%.3f,\"pan\":%.3f},\"now\":{\"volume\":%.3f,\"pan\":%.3f}}",
                    Gdx.graphics.getFrameId(), s.getClass().getSimpleName(), Layout.name(floor), e.x - layout.originX[floor], e.y - layout.originY[floor],
                    Layout.name(own), game[0], game[1], now[0], now[1]);
            soundLog.add(line);
            if (soundLog.size() > 40) soundLog.remove(0);
            if (Main.TEST) Main.log("a sound on another floor: " + line);
        }
    }

    // ---- naming ----

    static String name(Entity e) {
        if (e.id != null && !e.id.isEmpty()) return e.id;
        if (e instanceof Monster) return ((Monster) e).name;
        if (e instanceof Item) return ((Item) e).name;
        return e.getClass().getSimpleName();
    }

    static String where(Layout layout, Entity e) {
        int k = layout.floorAt(e.x, e.y);
        return String.format(java.util.Locale.ROOT, "(%.3f, %.3f, feet %.3f, floor %s)", e.x - layout.originX[k], e.y - layout.originY[k], e.z - 0.5f, Layout.name(k));
    }

    /** Every thing in the level's lists, for the dev server. */
    static List<Entity> all(Level level) {
        List<Entity> found = new ArrayList<Entity>();
        // By index: libGDX's own iterators can't be used twice at once.
        if (level.entities != null) for (int i = 0; i < level.entities.size; i++) if (moves(level.entities.get(i))) found.add(level.entities.get(i));
        if (level.non_collidable_entities != null)
            for (int i = 0; i < level.non_collidable_entities.size; i++) if (moves(level.non_collidable_entities.get(i))) found.add(level.non_collidable_entities.get(i));
        return found;
    }

    static Entity find(Level level, String id) {
        for (Entity e : all(level)) if (id.equals(e.id)) return e;
        return null;
    }
}
