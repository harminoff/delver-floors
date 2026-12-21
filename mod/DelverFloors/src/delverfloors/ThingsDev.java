package delverfloors;

import com.badlogic.gdx.Gdx;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The dev server's requests for monsters, items, sounds and saving (listed at the top of DevServer). Each is a
 * job on the game's thread; step returns the answer, or null to be called again next frame.
 */
final class ThingsDev {
    private static final String[] PATHS = {"/things", "/thing", "/thingcross", "/freeze", "/seen", "/turns", "/hear", "/hearrecord", "/sounds", "/save", "/track",
            "/water", "/emitters", "/clock", "/tilesounds", "/exp"};

    private static ThingsSound.Probe probe;
    private static StringBuilder track;
    private static Entity tracked;
    private static int trackedCrossings;

    private ThingsDev() {
    }

    static boolean handles(String path) {
        for (String p : PATHS) if (p.equals(path)) return true;
        return false;
    }

    static String step(String path, Map<String, String> ask, Game game, int frame) throws Exception {
        Layout layout = Layout.now;
        Level level = game.level;
        if (path.equals("/things")) return things(layout, game);
        if (path.equals("/thing")) {
            Entity e = need(level, ask);
            if (has(ask, "floor") && has(ask, "x") && has(ask, "y")) {
                int floor = floor(layout, ask.get("floor"));
                e.x = layout.originX[floor] + f(ask, "x", 0f);
                e.y = layout.originY[floor] + f(ask, "y", 0f);
                Tile tile = level.getTileOrNull((int) e.x, (int) e.y);
                float feet = has(ask, "feet") ? f(ask, "feet", 0f) : tile == null ? e.z - 0.5f : tile.getFloorHeight(e.x, e.y);
                e.z = feet + 0.5f;
                e.xa = 0f;
                e.ya = 0f;
                e.za = 0f;
                e.physicsSleeping = false;
                if (e instanceof Monster) {
                    Monster m = (Monster) e;
                    m.targetx = m.last_targetx = e.x;
                    m.targety = m.last_targety = e.y;
                }
            }
            if (has(ask, "xa")) e.xa = f(ask, "xa", 0f);
            if (has(ask, "ya")) e.ya = f(ask, "ya", 0f);
            if (has(ask, "za")) e.za = f(ask, "za", 0f);
            if (has(ask, "xa") || has(ask, "ya") || has(ask, "za")) e.physicsSleeping = false;
            if (e instanceof Monster) {
                Monster m = (Monster) e;
                if (has(ask, "hostile")) m.hostile = !"0".equals(ask.get("hostile"));
                if (has(ask, "alert")) m.alerted = !"0".equals(ask.get("alert"));
            }
            if (has(ask, "freeze")) Things.frozenOne.put(e, !"0".equals(ask.get("freeze")));
            Things.putOnPurpose(e);
            return "{\"thing\":" + thing(layout, e) + "}";
        }
        if (path.equals("/thingcross")) {
            Entity e = need(level, ask);
            int from = layout.floorAt(e.x, e.y);
            String dir = s(ask, "dir", from < layout.floors - 1 ? "down" : "up");
            int moved = Things.cross(layout, e, dir.equals("up") ? -1 : 1);
            Things.putOnPurpose(e);
            return "{\"crossing\":" + (moved == 0 ? "null" : DevServer.quote(Things.lastCrossing)) + ",\"thing\":" + thing(layout, e) + "}";
        }
        if (path.equals("/freeze")) {
            boolean on = !"0".equals(s(ask, "on", "1"));
            if (has(ask, "id")) Things.frozenOne.put(need(level, ask), on);
            else {
                Things.frozen = on;
                if (has(ask, "clear")) Things.frozenOne.clear();
            }
            return "{\"frozen\":" + Things.frozen + ",\"held\":" + Things.frozenOne.size() + "}";
        }
        if (path.equals("/seen")) {
            ThingsSeen.on = !"0".equals(s(ask, "on", "1"));
            if (has(ask, "far")) ThingsSeen.FAR_HEIGHT = Float.parseFloat(ask.get("far"));
            if (has(ask, "farThin")) ThingsSeen.FAR_HEIGHT_THIN = Float.parseFloat(ask.get("farThin"));
            if (has(ask, "reach")) ThingsSeen.REACH_THIN = Float.parseFloat(ask.get("reach"));
            return String.format(Locale.ROOT, "{\"seen\":%b,\"farHeight\":%.1f,\"farHeightThin\":%.1f,\"reachThin\":%.1f,\"thingsAsked\":%d,\"picturesMoved\":%d,\"modelsDrawn\":%d,\"ms\":%.3f}",
                    ThingsSeen.on, ThingsSeen.FAR_HEIGHT, ThingsSeen.FAR_HEIGHT_THIN, ThingsSeen.REACH_THIN, ThingsSeen.thingsAsked, ThingsSeen.picturesMoved, ThingsSeen.modelsDrawn, ThingsSeen.millis);
        }
        if (path.equals("/turns")) {
            Things.stackedTurns = !"0".equals(s(ask, "on", "1"));
            return "{\"stackedTurns\":" + Things.stackedTurns + "}";
        }
        if (path.equals("/hear")) {
            if (has(ask, "remove")) {
                if (probe != null) probe.isActive = false;
                probe = null;
                return "{\"probe\":null}";
            }
            if (has(ask, "floor")) {
                if (probe != null) probe.isActive = false;
                int floor = floor(layout, ask.get("floor"));
                float x = layout.originX[floor] + f(ask, "x", 10f), y = layout.originY[floor] + f(ask, "y", 10f);
                Tile tile = level.getTileOrNull((int) x, (int) y);
                float feet = has(ask, "feet") ? f(ask, "feet", 0f) : tile == null ? 0f : tile.getFloorHeight(x, y);
                probe = new ThingsSound.Probe(x, y, feet + 0.5f, f(ask, "radius", 12f));
                level.non_collidable_entities.add(probe);
                return "{\"probe\":\"put\",\"at\":" + DevServer.quote(Things.where(layout, probe)) + "}";
            }
            if (probe == null) return "{\"probe\":null}";
            return hear(layout, game);
        }
        if (path.equals("/hearrecord")) {
            if (probe == null) return "{\"probe\":null}";
            if (!"0".equals(s(ask, "on", "1"))) {
                probe.record.setLength(0);
                probe.recording = true;
                return "{\"recording\":true}";
            }
            probe.recording = false;
            return "{\"record\":[" + probe.record + "]}";
        }
        if (path.equals("/sounds")) {
            StringBuilder out = new StringBuilder("{\"sounds\":[");
            for (int i = 0; i < Things.soundLog.size(); i++) out.append(i == 0 ? "" : ",").append(Things.soundLog.get(i));
            if (has(ask, "clear")) Things.soundLog.clear();
            return out.append("]}").toString();
        }
        if (path.equals("/save")) return ThingsSave.save(game);
        if (path.equals("/exp")) return exp(layout, game, ask);
        if (path.equals("/water")) {
            // Drawing the other floors' water, lava and waterfalls: ?on=0|1; what it drew last frame.
            if (has(ask, "on")) FloorsWater.on = !"0".equals(ask.get("on"));
            com.interrupt.dungeoneer.gfx.shaders.ShaderInfo water = com.interrupt.dungeoneer.gfx.GlRenderer.waterShaderInfo,
                    edges = com.interrupt.dungeoneer.gfx.GlRenderer.waterEdgeShaderInfo;
            return String.format(Locale.ROOT, "{\"on\":%b,\"piecesDrawn\":%d,\"ms\":%.3f,\"cutsAdded\":%d,\"waterCut\":%b,\"edgesCut\":%b}",
                    FloorsWater.on, FloorsWater.piecesDrawn, FloorsWater.millis, FloorsWater.cutsAdded,
                    water != null && water.shader != null && FloorsProgram.hasCut(water.shader), edges != null && edges.shader != null && FloorsProgram.hasCut(edges.shader));
        }
        if (path.equals("/emitters")) {
            // Other floors' emitters taking their turns with the eye at the stacked spot: ?on=0|1; particles and emitters by floor.
            if (has(ask, "on")) ThingsEmitters.on = !"0".equals(ask.get("on"));
            return String.format(Locale.ROOT, "{\"on\":%b,\"turnsLastFrame\":%d,\"ms\":%.3f,\"byFloor\":%s}", ThingsEmitters.on, ThingsEmitters.turnsLastFrame,
                    ThingsEmitters.millis, ThingsEmitters.count(layout, level));
        }
        if (path.equals("/clock")) {
            // The game's clock: ?scale=0 holds everything the game moves by its clock (things, particles, the water's
            // ripples, torches' flames); scale=1 lets it go again. The player is moved by the dev server as ever.
            if (has(ask, "scale")) game.SetGameTimeScale(f(ask, "scale", 1f));
            return String.format(Locale.ROOT, "{\"scale\":%.3f,\"rendererTime\":%.4f}", game.GetGameTimeScale(), com.interrupt.dungeoneer.gfx.GlRenderer.time);
        }
        if (path.equals("/tilesounds")) {
            // The other floors' water and lava heard: ?on=0|1; each sound's loudness from the player's floor and the others.
            if (has(ask, "on")) ThingsTileSounds.on = !"0".equals(ask.get("on"));
            return ThingsTileSounds.report(layout, game);
        }
        if (path.equals("/track")) {
            // Where a thing is on each frame, for falls and walks: ?id=X&frames=N.
            if (frame == 0) {
                tracked = need(level, ask);
                track = new StringBuilder();
                Integer n = Things.crossedBy.get(tracked);
                trackedCrossings = n == null ? 0 : n;
            }
            Integer n = Things.crossedBy.get(tracked);
            int crossed = (n == null ? 0 : n) - trackedCrossings;
            track.append(frame == 0 ? "" : ",").append(String.format(Locale.ROOT, "{\"frame\":%d,\"at\":%s,\"moving\":[%.4f,%.4f,%.4f],\"crossed\":%d}",
                    Gdx.graphics.getFrameId(), DevServer.quote(Things.where(layout, tracked)), tracked.xa, tracked.ya, tracked.za, crossed));
            if (frame < (int) f(ask, "frames", 120f)) return null;
            return "{\"id\":" + DevServer.quote(Things.name(tracked)) + ",\"track\":[" + track + "],\"lastCrossing\":" + DevServer.quote(Things.lastCrossing) + "}";
        }
        return null;
    }

    /**
     * The player's experience, and tests of who earns it (Things.releaseExperience):
     *   hold=0|1   experience only for monsters the player hurt (1), or by the game's own rule (0);
     *   kill=N     hurts N monsters to death with nobody's blow, as a trap or a fall does: half of them the nearest to
     *              the player on their own floor (the game's own turn runs those), the rest on other floors near the
     *              stacked spot (their turns are taken here). They are given the ids exp-1, exp-2...;
     *   tag=ID     gives the nearest live monster to the player's local place, on any floor, that id (for /thing); with name=N, the
     *              nearest of those the game calls N;
     *   hp=N&id=ID sets a monster's health;
     *   swing=1    the held weapon swung at full strength on the player's next turn, as on letting go of the button.
     */
    private static String exp(Layout layout, Game game, Map<String, String> ask) {
        Level level = game.level;
        Player player = game.player;
        int own = layout.floorAt(player.x, player.y);
        StringBuilder done = new StringBuilder();
        if (has(ask, "hold")) Things.holdExperience = !"0".equals(ask.get("hold"));
        if (has(ask, "kill")) {
            int n = Integer.parseInt(ask.get("kill")), ownWanted = (n + 1) / 2, number = 0;
            java.util.List<Monster> mine = new java.util.ArrayList<Monster>(), others = new java.util.ArrayList<Monster>();
            // Only monsters within 16 squares of the player's stacked spot: a monster further off takes no turn (Monster.tick)
            // and so never gets round to dying.
            for (int i = 0; i < level.entities.size; i++) {
                Entity e = level.entities.get(i);
                if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0 || Things.hurtByPlayer.containsKey(e)) continue;
                int k = layout.floorAt(e.x, e.y);
                float sx = player.x + layout.shiftX(own, k), sy = player.y + layout.shiftY(own, k);
                if (Math.abs(e.x - sx) >= 16f || Math.abs(e.y - sy) >= 16f) continue;
                (k == own ? mine : others).add((Monster) e);
            }
            final float px = player.x, py = player.y;
            java.util.Collections.sort(mine, new java.util.Comparator<Monster>() {
                public int compare(Monster a, Monster b) {
                    return Double.compare(Math.hypot(a.x - px, a.y - py), Math.hypot(b.x - px, b.y - py));
                }
            });
            java.util.List<Monster> chosen = new java.util.ArrayList<Monster>();
            for (int i = 0; i < mine.size() && chosen.size() < ownWanted; i++) chosen.add(mine.get(i));
            for (int i = 0; i < others.size() && chosen.size() < n; i += Math.max(1, others.size() / Math.max(1, n))) chosen.add(others.get(i));
            for (Monster m : chosen) {
                m.id = "exp-" + (++number);
                m.hit(0f, 0f, m.hp + 3, 0f, com.interrupt.dungeoneer.entities.items.Weapon.DamageType.PHYSICAL, null);
                done.append(done.length() == 0 ? "" : ",").append(String.format(Locale.ROOT, "{\"id\":\"%s\",\"monster\":%s,\"level\":%d,\"at\":%s,\"ownFloor\":%b,\"hp\":%d}",
                        m.id, DevServer.quote(m.name), m.level, DevServer.quote(Things.where(layout, m)), layout.floorAt(m.x, m.y) == own, m.hp));
            }
        }
        if (has(ask, "tag")) {
            Monster best = null;
            double bestD = Double.MAX_VALUE;
            float lx = player.x - layout.originX[own], ly = player.y - layout.originY[own];
            for (int i = 0; i < level.entities.size; i++) {
                Entity e = level.entities.get(i);
                if (!(e instanceof Monster) || !e.isActive || ((Monster) e).hp <= 0 || (e.id != null && e.id.startsWith("exp-"))) continue;
                if (has(ask, "name") && !ask.get("name").equals(((Monster) e).name)) continue;
                int k = layout.floorAt(e.x, e.y);
                double d = Math.hypot(e.x - layout.originX[k] - lx, e.y - layout.originY[k] - ly) + 1000 * Math.abs(k - own);
                if (d < bestD) {
                    bestD = d;
                    best = (Monster) e;
                }
            }
            if (best != null) {
                best.id = ask.get("tag");
                done.append(done.length() == 0 ? "" : ",").append(String.format(Locale.ROOT, "{\"tagged\":\"%s\",\"monster\":%s,\"level\":%d,\"hp\":%d}",
                        best.id, DevServer.quote(best.name), best.level, best.hp));
            }
        }
        if (has(ask, "hp")) {
            Monster m = (Monster) need(level, ask);
            m.hp = Integer.parseInt(ask.get("hp"));
        }
        if (has(ask, "swing")) {
            player.attackCharge = player.attackChargeTime;
            player.hasAttacked = false;
        }
        return String.format(Locale.ROOT, "{\"playerExp\":%d,\"playerLevel\":%d,\"hold\":%b,\"hurtByPlayer\":%d,\"unexplainedExp\":%d,\"lastExpRise\":%s,\"inHand\":%s,\"done\":[%s]}",
                player.exp, player.level, Things.holdExperience, Things.hurtByPlayer.size(), Things.unexplainedExp, DevServer.quote(Things.lastExpRise),
                DevServer.quote(player.GetHeldItem() == null ? "" : player.GetHeldItem().name), done);
    }

    private static String things(Layout layout, Game game) {
        Player player = game.player;
        int own = layout.floorAt(player.x, player.y);
        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "{\"player\":{\"floor\":\"%s\",\"local\":[%.3f,%.3f],\"feet\":%.3f},", Layout.name(own),
                player.x - layout.originX[own], player.y - layout.originY[own], player.z - 0.5f));
        out.append(String.format(Locale.ROOT, "\"frozen\":%b,\"seen\":%b,\"stackedTurns\":%b,\"turnsLastFrame\":%d,\"crossings\":%d,\"lastCrossing\":%s,",
                Things.frozen, ThingsSeen.on, Things.stackedTurns, Things.turnsLastFrame, Things.crossings, DevServer.quote(Things.lastCrossing)));
        out.append("\"jumps\":").append(Things.jumps).append(",\"lastJump\":").append(DevServer.quote(Things.lastJump)).append(',');
        out.append("\"lastSight\":").append(Things.lastSight == null ? "null" : Things.lastSight.text(layout)).append(',');
        out.append(String.format(Locale.ROOT, "\"seenLastFrame\":{\"thingsAsked\":%d,\"picturesMoved\":%d,\"modelsDrawn\":%d,\"ms\":%.3f},",
                ThingsSeen.thingsAsked, ThingsSeen.picturesMoved, ThingsSeen.modelsDrawn, ThingsSeen.millis));
        // Every thing in the level by kind, solid and not (what the frame's turns and drawing go through).
        java.util.TreeMap<String, Integer> kinds = new java.util.TreeMap<String, Integer>();
        for (com.badlogic.gdx.utils.Array<Entity> list : java.util.Arrays.asList(game.level.entities, game.level.non_collidable_entities)) {
            if (list == null) continue;
            for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (e == null) continue;
                String kind = e.getClass().getSimpleName();
                Integer c = kinds.get(kind);
                kinds.put(kind, c == null ? 1 : c + 1);
            }
        }
        out.append("\"kinds\":{");
        int written = 0;
        for (java.util.Map.Entry<String, Integer> e : kinds.entrySet()) out.append(written++ == 0 ? "" : ",").append(DevServer.quote(e.getKey())).append(':').append(e.getValue());
        out.append("},");
        out.append("\"things\":[");
        List<Entity> all = Things.all(game.level);
        for (int i = 0; i < all.size(); i++) out.append(i == 0 ? "" : ",").append(thing(layout, all.get(i)));
        return out.append("]}").toString();
    }

    static String thing(Layout layout, Entity e) {
        int k = layout.floorAt(e.x, e.y);
        Integer crossed = Things.crossedBy.get(e);
        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "{\"id\":%s,\"kind\":\"%s\",\"floor\":\"%s\",\"local\":[%.3f,%.3f],\"feet\":%.3f,\"moving\":[%.4f,%.4f,%.4f],\"active\":%b,\"frozen\":%b,\"crossings\":%d",
                DevServer.quote(Things.name(e)), e.getClass().getSimpleName(), Layout.name(k), e.x - layout.originX[k], e.y - layout.originY[k], e.z - 0.5f,
                e.xa, e.ya, e.za, e.isActive, Things.isFrozen(e), crossed == null ? 0 : crossed));
        if (e instanceof Monster) {
            Monster m = (Monster) e;
            int tk = layout.floorAt(m.targetx, m.targety);
            out.append(String.format(Locale.ROOT, ",\"hostile\":%b,\"alerted\":%b,\"hp\":%d,\"heading\":[%.3f,%.3f]", m.hostile, m.alerted, m.hp,
                    m.targetx - layout.originX[tk], m.targety - layout.originY[tk]));
            out.append(",\"name\":").append(DevServer.quote(m.name == null ? "" : m.name));
            Things.Sight sight = Things.sights.get(m);
            if (sight != null && sight.floor == k) out.append(",\"sight\":").append(sight.text(layout));
        }
        return out.append('}').toString();
    }

    private static String hear(Layout layout, Game game) {
        Player player = game.player;
        int own = layout.floorAt(player.x, player.y), floor = layout.floorAt(probe.x, probe.y);
        float[] would = ThingsSound.figures(probe, 0f, 0f);
        float[] stacked = ThingsSound.figures(probe, layout.shiftX(own, floor), layout.shiftY(own, floor));
        return String.format(Locale.ROOT,
                "{\"probe\":%s,\"player\":%s,\"game\":{\"volume\":%.4f,\"pan\":%.4f},\"stacked\":{\"volume\":%.4f,\"pan\":%.4f},"
                        + "\"now\":{\"volume\":%.4f,\"pan\":%.4f},\"turns\":%d,\"stackedTurns\":%d,\"lastTurnFrame\":%d,\"frame\":%d}",
                DevServer.quote(Things.where(layout, probe)), DevServer.quote(Main.where(player)), would[0], would[1], stacked[0], stacked[1],
                probe.heardVolume, probe.heardPan, probe.turns, probe.stackedTurns, probe.lastTurnFrame, Gdx.graphics.getFrameId());
    }

    private static Entity need(Level level, Map<String, String> ask) {
        String id = s(ask, "id", "");
        Entity e = Things.find(level, id);
        if (e == null) throw new IllegalArgumentException("no thing with id " + id);
        return e;
    }

    private static int floor(Layout layout, String v) {
        v = v.trim().toUpperCase(Locale.ROOT);
        int k = Character.isDigit(v.charAt(0)) ? Integer.parseInt(v) : v.charAt(0) - 'A';
        return Math.max(0, Math.min(layout.floors - 1, k));
    }

    private static boolean has(Map<String, String> ask, String name) {
        return ask.containsKey(name) && ask.get(name) != null && !ask.get(name).isEmpty();
    }

    private static String s(Map<String, String> ask, String name, String otherwise) {
        return has(ask, name) ? ask.get(name) : otherwise;
    }

    private static float f(Map<String, String> ask, String name, float otherwise) {
        return has(ask, name) ? Float.parseFloat(ask.get(name)) : otherwise;
    }
}
