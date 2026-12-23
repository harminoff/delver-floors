package delverfloors;

import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameApplication;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.entities.items.Weapon;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.ExitTile;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The dev server's requests for the pit's goal and escape (listed at the top of DevServer; see Escape). Each is a job
 * on the game's thread; step returns the answer, or null to be called again next frame. /escape and /useexit also
 * run when the pit is not the level played (after the way out has taken the player to the game's ending), with game
 * null when no game is being played.
 */
final class EscapeTests {
    private static final String[] PATHS = {"/escape", "/boss", "/takeorb", "/useexit", "/chase", "/look"};
    private static final String[] ANYWHERE = {"/escape", "/useexit"};

    private EscapeTests() {
    }

    static boolean handles(String path) {
        for (String p : PATHS) if (p.equals(path)) return true;
        return false;
    }

    static boolean anywhere(String path) {
        for (String p : ANYWHERE) if (p.equals(path)) return true;
        return false;
    }

    // What /takeorb and /useexit keep between frames.
    private static QuestItem taking;
    private static Level usedIn;
    private static String usedMessage = "", usedLevelFile = "", usedLookingAt = "";
    private static boolean holdingBefore;

    static String step(String path, Map<String, String> ask, Main main, Game game, int frame) throws Exception {
        if (path.equals("/escape")) return info(main, game);
        if (path.equals("/chase")) {
            if (ask.containsKey("on")) Escape.chase = !"0".equals(ask.get("on"));
            if (has(ask, "every")) Escape.every = Float.parseFloat(ask.get("every"));
            if (has(ask, "cap")) Escape.cap = Integer.parseInt(ask.get("cap"));
            if (ask.containsKey("trace")) {
                Escape.trace = ask.get("trace").replace(',', ' ').trim();
                Escape.guideWhy.clear();
            }
            if (has(ask, "traceEvery")) Escape.traceEvery = Math.max(1, Integer.parseInt(ask.get("traceEvery")));
            int cleared = 0;
            if ("1".equals(ask.get("clear")) && game != null && game.level != null) {
                String keep = ask.containsKey("keep") ? ask.get("keep").toUpperCase(Locale.ROOT) : "";
                for (Monster m : Escape.chasers(game.level)) {
                    if (Layout.now != null && !keep.isEmpty() && Layout.name(Layout.now.floorAt(m.x, m.y)).equals(keep)) continue;
                    game.level.entities.removeValue(m, true);
                    cleared++;
                }
            }
            String put = "";
            if (has(ask, "wayat") && game != null && Layout.now != null && Ways.now() != null) {
                // The way on from a place (floor letter or number, x, y local), for the player where they stand.
                String[] a = ask.get("wayat").split(",");
                Layout l = Layout.now;
                String which = a[0].toUpperCase(Locale.ROOT);
                int k = which.matches("\\d+") ? Integer.parseInt(which) : which.charAt(0) - 'A';
                float lx = Float.parseFloat(a[1]), ly = Float.parseFloat(a[2]);
                int own = l.floorAt(game.player.x, game.player.y);
                float olx = game.player.x - l.originX[own], oly = game.player.y - l.originY[own];
                Ways w = Ways.now();
                Ways.Way way = w.next(k, lx, ly, own, olx, oly);
                put = String.format(Locale.ROOT, ",\"wayat\":{\"apart\":%d,\"steps\":%d,\"way\":%s,\"why\":%s}", w.apart(k, lx, ly, own, olx, oly),
                        w.steps(k, lx, ly, own, olx, oly), way == null ? "null" : DevServer.quote(way.key()), DevServer.quote(w.whyNot(k, lx, ly, own, olx, oly)));
            }
            if (has(ask, "put") && game != null && game.level != null && Layout.now != null) {
                String which = ask.get("put").toUpperCase(Locale.ROOT);   // a letter, or past Z a number (Layout.name)
                int k = which.matches("\\d+") ? Integer.parseInt(which) : which.charAt(0) - 'A';
                int from = has(ask, "from") ? Integer.parseInt(ask.get("from")) : 8, until = has(ask, "to") ? Integer.parseInt(ask.get("to")) : 14;
                Monster m = Escape.put(game.level, game.player, k, from, until, has(ask, "near") ? Integer.parseInt(ask.get("near")) : -1);
                Layout l = Layout.now;
                put = m == null ? ",\"put\":null" : String.format(Locale.ROOT, ",\"put\":{\"id\":%s,\"name\":%s,\"floor\":\"%s\",\"place\":[%.1f,%.1f],\"walkToWay\":%d,\"stepsToPlayer\":%d}",
                        DevServer.quote(m.id), DevServer.quote(m.name), Layout.name(k), m.x - l.originX[k], m.y - l.originY[k], Escape.walkToWay(m, game.player), Escape.stepsToPlayer(m, game.player));
            }
            StringBuilder whys = new StringBuilder("{");
            for (Map.Entry<String, Integer> e : Escape.guideWhy.entrySet()) whys.append(whys.length() > 1 ? "," : "").append(DevServer.quote(e.getKey())).append(':').append(e.getValue());
            return String.format(Locale.ROOT, "{\"chase\":%b,\"every\":%.0f,\"cap\":%d,\"cleared\":%d,\"trace\":%s,\"guideFrames\":%s%s}", Escape.chase, Escape.every, Escape.cap, cleared,
                    DevServer.quote(Escape.trace), whys.append('}'), put);
        }
        Pit pit = PitTests.pit();
        Goal goal = Goal.now();
        if (goal == null) return "{\"error\":\"the level has no goal\"}";
        Layout layout = Layout.now;
        if (path.equals("/boss")) return boss(ask, main, game, frame);
        if (path.equals("/look")) return look(ask, main, game, goal, pit, layout);
        if (path.equals("/takeorb")) return takeOrb(main, game, layout, frame);
        if (path.equals("/useexit")) return useExit(main, game, goal, layout, frame, ask.containsKey("key"));
        return "{\"error\":\"unknown\"}";
    }

    /** The bosses of the game's BOSS list in a level. */
    static List<Monster> bosses(Level level) {
        Set<String> names = new HashSet<String>();
        Array<Monster> list = Game.GetMonsterManager() == null || Game.GetMonsterManager().monsters == null ? null : Game.GetMonsterManager().monsters.get("BOSS");
        if (list != null) for (Monster m : list) names.add(m.name);
        List<Monster> out = new ArrayList<Monster>();
        for (Entity e : level.entities) if (e instanceof Monster && names.contains(((Monster) e).name)) out.add((Monster) e);
        return out;
    }

    /** The orbs lying in a level (not carried). */
    static List<QuestItem> orbs(Level level) {
        List<QuestItem> out = new ArrayList<QuestItem>();
        for (Array<Entity> list : Dungeon.lists(level)) for (Entity e : list) if (e instanceof QuestItem) out.add((QuestItem) e);
        return out;
    }

    /** /boss?do=kill: every live boss takes a blow from the player that kills it (the fight, short); then where they are. */
    private static String boss(Map<String, String> ask, Main main, Game game, int frame) {
        if ("kill".equals(ask.get("do"))) {
            if (frame == 0) {
                for (Monster m : bosses(game.level)) if (m.isActive && m.hp > 0) m.takeDamage(m.hp + 100, Weapon.DamageType.PHYSICAL, game.player);
            }
            if (frame < 90) return null;
        }
        return info(main, game);
    }

    /** /look?at=orb|boss|exit&back=2.5&pitch=-10: stands the player back that far from it, looking at it (for pictures). */
    private static String look(Map<String, String> ask, Main main, Game game, Goal goal, Pit pit, Layout layout) {
        String at = ask.containsKey("at") ? ask.get("at") : "orb";
        float back = has(ask, "back") ? Float.parseFloat(ask.get("back")) : 2.5f;
        float pitch = has(ask, "pitch") ? Float.parseFloat(ask.get("pitch")) : -10f;
        int k;
        float tx, ty;
        if (at.equals("shaft")) {
            if (pit == null) return "{\"error\":\"the level is not the pit\"}";
            // On the floor given (the bottom when not given), on plain ground right under the open shaft of the floor
            // above, about 7 squares from the middle, looking up across it: where chasers above see the player.
            k = ask.containsKey("floor") ? Math.max(1, Math.min(layout.floors - 1, ask.get("floor").toUpperCase(Locale.ROOT).charAt(0) - 'A')) : layout.floors - 1;
            if (k < 1) return "{\"error\":\"one floor: no shaft above\"}";
            float best = Float.MAX_VALUE;
            int bx = -1, by = -1;
            for (int y = Pit.C0; y < Pit.C1; y++) {
                for (int x = Pit.C0; x < Pit.C1; x++) {
                    int i = Pit.at(x, y);
                    if (pit.floor[k - 1].kind[i] != Pit.HOLE || pit.floor[k].kind[i] != Pit.GROUND || pit.floor[k].what[i] != Pit.RIM) continue;
                    if (!PitTests.stand(game.level.getTileOrNull(layout.originX[k] + x, layout.originY[k] + y))) continue;
                    float d = Math.abs((float) Math.hypot(x + 0.5f - Pit.MID, y + 0.5f - Pit.MID) - 7f);
                    if (d < best) {
                        best = d;
                        bx = x;
                        by = y;
                    }
                }
            }
            if (bx < 0) return "{\"error\":\"no ground under the shaft\"}";
            float bearing = (float) Math.toDegrees(Math.atan2(Pit.MID - by - 0.5f, Pit.MID - bx - 0.5f));
            main.place(game.player, k, bx + 0.5f, by + 0.5f, Float.NaN, bearing, has(ask, "pitch") ? pitch : 30f, false);
            return "{\"at\":\"shaft\",\"player\":" + DevServer.quote(Main.where(game.player)) + "}";
        }
        if (at.equals("exit")) {
            // Back from the door along the way it faces, as far as the room allows, looking at it.
            if (goal.exitX < 0) return "{\"error\":\"no way out\"}";
            double a = Math.toRadians(goal.exitBearing);
            float fx = (float) Math.cos(a), fy = (float) Math.sin(a);
            float faceX = goal.exitX + 0.5f - fx * 0.5f, faceY = goal.exitY + 0.5f - fy * 0.5f;
            for (float d = back; d >= 0.6f; d -= 0.25f) {
                float px = faceX - fx * d, py = faceY - fy * d;
                Tile t = game.level.getTileOrNull(layout.originX[goal.exitFloor] + (int) Math.floor(px), layout.originY[goal.exitFloor] + (int) Math.floor(py));
                if (!PitTests.stand(t)) continue;
                if (!game.level.canSee(layout.originX[goal.exitFloor] + px, layout.originY[goal.exitFloor] + py, layout.originX[goal.exitFloor] + faceX - fx * 0.05f, layout.originY[goal.exitFloor] + faceY - fy * 0.05f)) continue;
                main.place(game.player, goal.exitFloor, px, py, Float.NaN, goal.exitBearing, pitch, false);
                return "{\"at\":\"exit\",\"player\":" + DevServer.quote(Main.where(game.player)) + String.format(Locale.ROOT, ",\"fromDoor\":%.2f}", d);
            }
            return "{\"error\":\"no place to stand before the door\"}";
        } else if (at.equals("boss")) {
            List<Monster> b = bosses(game.level);
            if (b.isEmpty()) return "{\"error\":\"no boss\"}";
            tx = b.get(0).x;
            ty = b.get(0).y;
            k = layout.floorAt(tx, ty);
        } else if (at.equals("chaser")) {
            // The chaser nearest the player (stacked), on any floor.
            Monster near = null;
            float least = Float.MAX_VALUE;
            int own = layout.floorAt(game.player.x, game.player.y);
            for (Monster m : Escape.chasers(game.level)) {
                int mk = layout.floorAt(m.x, m.y);
                float d = (float) Math.hypot(m.x - game.player.x - layout.shiftX(own, mk), m.y - game.player.y - layout.shiftY(own, mk)) + 3f * Math.abs(mk - own);
                if (d < least) {
                    least = d;
                    near = m;
                }
            }
            if (near == null) return "{\"error\":\"no chaser\"}";
            tx = near.x;
            ty = near.y;
            k = layout.floorAt(tx, ty);
        } else {
            k = layout.floors - 1;
            tx = layout.originX[k] + goal.orbX + 0.5f;
            ty = layout.originY[k] + goal.orbY + 0.5f;
            for (QuestItem q : orbs(game.level)) {
                if (!q.isActive) continue;
                tx = q.x;
                ty = q.y;
                k = layout.floorAt(tx, ty);
            }
        }
        // The first of 24 bearings round it with ground to stand on in the floor's band, that far off, in sight of it;
        // the way to the pit's middle first, so the picture has the shaft behind.
        float lo = layout.bandLow(k), hi = layout.bandHigh(k);
        double toMiddle = Math.atan2(layout.originY[k] + layout.depth[k] / 2f - ty, layout.originX[k] + layout.width[k] / 2f - tx);
        for (int i = 0; i < 24; i++) {
            double a = toMiddle + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 12;
            float px = tx + (float) Math.cos(a) * back, py = ty + (float) Math.sin(a) * back;
            Tile t = game.level.getTileOrNull((int) Math.floor(px), (int) Math.floor(py));
            if (!PitTests.stand(t) || layout.floorAt(px, py) != k) continue;
            float h = t.getFloorHeight(px, py);
            if (h < lo || h > hi - 1f || !game.level.canSee(px, py, tx, ty)) continue;
            float bearing = (float) Math.toDegrees(Math.atan2(ty - py, tx - px));
            main.place(game.player, k, px - layout.originX[k], py - layout.originY[k], Float.NaN, bearing, pitch, false);
            return "{\"at\":" + DevServer.quote(at) + ",\"player\":" + DevServer.quote(Main.where(game.player)) + String.format(Locale.ROOT, ",\"bearing\":%.0f}", bearing);
        }
        return "{\"error\":\"no place to stand in sight of the " + at + "\"}";
    }

    /**
     * /takeorb: the orb taken as a player takes it: stood beside it, looking down at it, and the game's use (the key
     * the player presses, Player.Use), which picks it up and starts the escape. Fails while a boss stands on it.
     */
    private static String takeOrb(Main main, Game game, Layout layout, int frame) {
        Player player = game.player;
        if (frame == 0) {
            taking = null;
            for (QuestItem q : orbs(game.level)) if (q.isActive && q.isOnFloor) taking = q;
            if (taking == null) return "{\"error\":\"no orb lying in the level\",\"holdingOrb\":" + player.isHoldingOrb + "}";
            for (Monster m : bosses(game.level)) {
                if (m.isActive && m.hp > 0 && Math.hypot(m.x - taking.x, m.y - taking.y) < 1.2f) return "{\"error\":\"a boss stands at the orb (/boss?do=kill first)\"}";
            }
            int k = layout.floorAt(taking.x, taking.y);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float px = taking.x + (float) Math.cos(a) * 0.45f, py = taking.y + (float) Math.sin(a) * 0.45f;
                Tile t = game.level.getTileOrNull((int) Math.floor(px), (int) Math.floor(py));
                if (!PitTests.stand(t)) continue;
                float bearing = (float) Math.toDegrees(Math.atan2(taking.y - py, taking.x - px));
                main.place(player, k, px - layout.originX[k], py - layout.originY[k], Float.NaN, bearing, -45f, true);
                return null;
            }
            return "{\"error\":\"no place to stand beside the orb\"}";
        }
        if (taking == null) return "{\"error\":\"lost the orb\"}";
        // Aimed at the orb from where the eye is now (the game picks an item at 0.34 below its height, within 0.7).
        if (frame == 30 || frame == 50 || frame == 70) {
            Vector3 eye = GameManager.renderer.camera.position;
            float dx = taking.x - eye.x, dy = taking.y - eye.z, dz = taking.z - 0.34f - eye.y;
            float pitch = (float) Math.toDegrees(Math.atan2(dz, Math.hypot(dx, dy))) + (frame == 50 ? 6f : frame == 70 ? -6f : 0f);
            main.heldYrot = (float) Math.toRadians(pitch);
            return null;
        }
        if (frame == 42 || frame == 62 || frame == 82) {
            player.Use(game.level);
            if (player.isHoldingOrb || frame == 82) {
                main.holdPlace = false;
                return "{\"holdingOrb\":" + player.isHoldingOrb + ",\"orbInPack\":" + orbInPack(player) + ",\"tries\":" + ((frame - 42) / 20 + 1)
                        + ",\"message\":" + DevServer.quote(lines(Game.message)) + ",\"player\":" + DevServer.quote(Main.where(player)) + "}";
            }
        }
        return null;
    }

    /**
     * /useexit: the way out used as a player uses it: stood in front of the door, facing it, and the game's use
     * (Player.Use, which finds the door ahead and calls its use). Then 120 frames for what follows (the game's
     * ending, if the orb is carried), and what the level is then.
     */
    private static String useExit(Main main, Game game, Goal goal, Layout layout, int frame, boolean key) {
        if (frame == 0) {
            if (game == null || main.tower == null || game.level != main.tower) return "{\"error\":\"the pit is not the level played\"}";
            if (goal.exitX < 0) return "{\"error\":\"no way out\"}";
            main.place(game.player, goal.exitFloor, goal.standX + 0.5f, goal.standY + 0.5f, Float.NaN, goal.exitBearing, 0f, false);
            return null;
        }
        if (frame < 60) return null;
        if (frame == 60) {
            if (game == null || game.level != main.tower) return "{\"error\":\"left the pit before the door was used\"}";
            usedIn = game.level;
            holdingBefore = game.player.isHoldingOrb;
            usedLookingAt = lines(Game.useMessage);
            Game.message.clear();
            if (key) game.input.keyEvents.add(com.interrupt.dungeoneer.input.Actions.keyBindings.get(com.interrupt.dungeoneer.input.Actions.Action.USE));
            else game.player.Use(game.level);
            usedMessage = lines(Game.message);
            usedLevelFile = String.valueOf(game.level == null ? null : game.level.levelFileName);
            return null;
        }
        if (frame < 180) return null;
        Game now = Game.instance;
        Level level = now == null ? null : now.level;
        return "{\"holdingOrbBefore\":" + holdingBefore + ",\"lookingAt\":" + DevServer.quote(usedLookingAt) + ",\"message\":" + DevServer.quote(usedMessage)
                + ",\"levelChanged\":" + (level != usedIn) + ",\"levelFileAfterUse\":" + DevServer.quote(usedLevelFile) + ",\"after\":" + info(main, now) + "}";
    }

    private static int orbInPack(Player player) {
        int n = 0;
        for (int i = 0; i < player.inventory.size; i++) if (player.inventory.get(i) instanceof QuestItem) n++;
        return n;
    }

    /** /escape: the goal, the way out and the chase, and where the game is (the pit or not). */
    static String info(Main main, Game game) {
        StringBuilder out = new StringBuilder("{");
        Object screen = GameApplication.instance == null ? null : GameApplication.instance.getScreen();
        out.append("\"screen\":").append(DevServer.quote(screen == null ? "" : screen.getClass().getSimpleName()));
        out.append(",\"steam\":").append(DevServer.quote(Escape.steamState()));
        out.append(",\"heldAchievements\":").append(PitTests.strings(Escape.heldAchievements));
        if (game == null || game.level == null || game.player == null) return out.append(",\"game\":false}").toString();
        Level level = game.level;
        Player player = game.player;
        boolean inPit = main.tower != null && level == main.tower && Layout.now != null && Goal.now() != null;
        out.append(",\"game\":true,\"inPit\":").append(inPit);
        out.append(",\"level\":").append(DevServer.quote(level.levelName == null ? "" : level.levelName));
        out.append(",\"levelFile\":").append(DevServer.quote(level.levelFileName == null ? "" : level.levelFileName));
        out.append(",\"travelKey\":").append(DevServer.quote(player.getCurrentTravelKey() == null ? "" : player.getCurrentTravelKey()));
        out.append(",\"gameOver\":").append(game.gameOver).append(",\"playerDead\":").append(player.isDead);
        out.append(",\"holdingOrb\":").append(player.isHoldingOrb).append(",\"orbInPack\":").append(orbInPack(player));
        out.append(",\"escapeEffects\":").append(player.makeEscapeEffects);
        out.append(",\"actionMusic\":").append(DevServer.quote(level.actionMusic == null ? "" : level.actionMusic));
        out.append(String.format(Locale.ROOT, ",\"sawFlash\":%b,\"sawShake\":%b,\"mostShake\":%.2f,\"framesHolding\":%d", Escape.sawFlash, Escape.sawShake,
                Escape.mostShake, Escape.framesHolding));
        out.append(",\"message\":").append(DevServer.quote(lines(Game.message)));
        out.append(",\"monsters\":").append(level.getMonsterCount());
        if (!inPit) return out.append('}').toString();
        Layout layout = Layout.now;
        Goal goal = Goal.now();
        Ways ways = Ways.now();
        out.append(",\"orbs\":[");
        List<QuestItem> orbs = orbs(level);
        for (int i = 0; i < orbs.size(); i++) {
            QuestItem q = orbs.get(i);
            int k = layout.floorAt(q.x, q.y);
            out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"floor\":\"%s\",\"place\":[%.2f,%.2f],\"feet\":%.2f,\"active\":%b,\"onFloor\":%b}",
                    Layout.name(k), q.x - layout.originX[k], q.y - layout.originY[k], q.z - 0.5f, q.isActive, q.isOnFloor));
        }
        out.append("],\"bosses\":[");
        List<Monster> bosses = bosses(level);
        for (int i = 0; i < bosses.size(); i++) {
            Monster m = bosses.get(i);
            int k = layout.floorAt(m.x, m.y);
            float fromOrb = goal.orbX < 0 ? -1f : (float) Math.hypot(m.x - layout.originX[layout.floors - 1] - goal.orbX - 0.5f, m.y - layout.originY[layout.floors - 1] - goal.orbY - 0.5f);
            out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"name\":%s,\"level\":%d,\"hp\":%d,\"maxHp\":%d,\"active\":%b,\"alerted\":%b,\"floor\":\"%s\",\"place\":[%.2f,%.2f],\"feet\":%.2f,\"fromOrbPlace\":%.2f}",
                    DevServer.quote(m.name), m.level, m.hp, m.maxHp, m.isActive, m.alerted, Layout.name(k), m.x - layout.originX[k], m.y - layout.originY[k], m.z - 0.5f, fromOrb));
        }
        out.append(']');
        {
            Tile door = goal.exitX < 0 ? null : level.getTileOrNull(layout.originX[goal.exitFloor] + goal.exitX, layout.originY[goal.exitFloor] + goal.exitY);
            out.append(",\"orbPlace\":[").append(goal.orbX).append(',').append(goal.orbY).append(']');
            out.append(",\"exit\":{\"place\":[").append(goal.exitX).append(',').append(goal.exitY).append("],\"stand\":[").append(goal.standX).append(',').append(goal.standY)
                    .append("],\"bearing\":").append(Math.round(goal.exitBearing)).append(",\"isDoor\":").append(door instanceof ExitTile)
                    .append(",\"tex\":").append(door == null ? -1 : door.wallTex).append(",\"atlas\":").append(DevServer.quote(door == null ? "" : String.valueOf(door.wallTexAtlas)))
                    .append(String.format(Locale.ROOT, ",\"fromStart\":%.1f}", goal.exitX < 0 ? -1.0 : Math.hypot(goal.standX + 0.5f - goal.fromX, goal.standY + 0.5f - goal.fromY)));
        }
        int own = layout.floorAt(player.x, player.y);
        out.append(String.format(Locale.ROOT, ",\"playerFloor\":\"%s\",\"chase\":{\"on\":%b,\"every\":%.0f,\"cap\":%d,\"spawned\":%d,\"reachMs\":%d,\"refused\":{",
                Layout.name(own), Escape.chase, Escape.every, Escape.cap, Escape.spawned, Escape.reachMillis));
        int r = 0;
        for (Map.Entry<String, Integer> e : Escape.refused.entrySet()) out.append(r++ > 0 ? "," : "").append(DevServer.quote(e.getKey())).append(':').append(e.getValue());
        out.append("}},\"chasers\":[");
        List<Monster> chasers = Escape.chasers(level);
        int nearPlayer = 0, crossed = 0;
        for (int i = 0; i < chasers.size(); i++) {
            Monster m = chasers.get(i);
            int k = layout.floorAt(m.x, m.y);
            if (Math.abs(layout.storeyOf(k) - layout.storeyOf(own)) <= 2) nearPlayer++;
            Integer c = Things.crossedBy.get(m);
            if (c != null && c > 0) crossed++;
            float sx = player.x + layout.shiftX(own, k), sy = player.y + layout.shiftY(own, k);
            out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT,
                    "{\"id\":%s,\"name\":%s,\"level\":%d,\"hp\":%d,\"alerted\":%b,\"floor\":\"%s\",\"place\":[%.2f,%.2f],\"feet\":%.2f,\"fromPlayer\":%.1f,\"crossings\":%d,\"givesExp\":%b,\"hurtByPlayer\":%b}",
                    DevServer.quote(m.id), DevServer.quote(m.name), m.level, m.hp, m.alerted, Layout.name(k), m.x - layout.originX[k], m.y - layout.originY[k], m.z - 0.5f,
                    Math.hypot(m.x - sx, m.y - sy), c == null ? 0 : c, m.givesExp, Things.hurtByPlayer.containsKey(m)));
        }
        out.append("],\"chasersNearPlayer\":").append(nearPlayer).append(",\"chasersCrossed\":").append(crossed);
        out.append(",\"guidedFrames\":").append(Escape.guided);
        out.append(",\"retired\":").append(Escape.retired);
        out.append(",\"reachedAcross\":").append(PitTests.strings(new ArrayList<String>(Escape.reachedAcross)));
        out.append(",\"spawns\":[").append(String.join(",", Escape.spawns)).append(']');
        // Every square a chaser came at, checked again (ground with room, in its floor's band and above its crossing
        // height, not over the shaft nor on a path, walked to from the start and back), and the rules at the time:
        // 6 squares or more from the player, on their floor or one or two above (in a castle, whose way out is down, below: Ways.chaserFloor).
        if (ways != null) {
            int bad = 0, tooNear = 0, wrongFloor = 0;
            List<String> badAt = new ArrayList<String>();
            for (float[] s : Escape.spawnSquares) {
                int k = (int) s[0], x = (int) s[1], y = (int) s[2], pk = (int) s[3];
                String why = Escape.groundRefusal(ways, layout, level, k, x, y);
                if (why != null) {
                    bad++;
                    if (badAt.size() < 10) badAt.add(Layout.name(k) + " " + (x - layout.originX[k]) + "," + (y - layout.originY[k]) + " " + why);
                }
                if (s[4] < Escape.NEAR) tooNear++;
                int ks = layout.storeyOf(k), ps = layout.storeyOf(pk);   // floors counted as storeys
                int ahead = Settings.CASTLE.equals(layout.kind) ? ks - ps : ps - ks;
                if (ahead < 0 || ahead > 2) wrongFloor++;
            }
            out.append(",\"spawnsOnBadGround\":").append(bad).append(",\"spawnsOnBadGroundAt\":").append(PitTests.strings(badAt));
            out.append(",\"spawnsTooNear\":").append(tooNear).append(",\"spawnsOnWrongFloor\":").append(wrongFloor);
        }
        return out.append('}').toString();
    }

    private static String lines(Array<String> lines) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; lines != null && i < lines.size; i++) s.append(i > 0 ? " / " : "").append(lines.get(i));
        return s.toString();
    }

    private static boolean has(Map<String, String> ask, String key) {
        return ask.containsKey(key) && !ask.get(key).isEmpty();
    }
}
