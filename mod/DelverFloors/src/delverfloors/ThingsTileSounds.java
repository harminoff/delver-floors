package delverfloors;

import com.interrupt.dungeoneer.Audio;
import com.interrupt.dungeoneer.audio.PlayingSound;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The sound of the other floors' water and lava (running water, a waterfall, bubbling lava).
 *
 * The game plays these from the squares themselves, not from things: each frame (Audio.tick) it looks at every
 * square within 12 of the player, asks each water or lava square how loud it is from where the player is
 * (Audio.getTileAmbientSoundVolume: by the distance along the map and in height, against the square's radius, and
 * for water by how far it falls), and plays one loop of each sound at the loudest. Another floor's squares are far
 * off to the side, so they were never heard.
 *
 * Here, once a frame, the same is asked of each other floor's squares near the spot on that floor stacked with the
 * player's (the player moved there for the asking, as for Things' turns), with the game's own method. Within a floor
 * the loudest square counts, as in the game; the other floors are added up, and one loop of each sound is played at
 * that (at most full loudness), beside the game's own loop for the player's floor. At a crossing the two swap what
 * they cover, so the two together stay the same: the game's loop takes over the floor the player comes to, and this
 * one the floor left behind.
 *
 * Its loops are the game's own looping sounds (Audio.playSound), so the game stops them with its own when the
 * level is left.
 */
final class ThingsTileSounds {
    /** For the dev server: whether the other floors' water and lava are heard. */
    static boolean on = true;
    /** How far the game listens for squares, along the map (Audio.tick). */
    static final int RADIUS = 12;
    /** How many floors up and down are listened to: further, a square is out of reach in height anyway. */
    static final int FLOORS_HEARD = 3;

    private static final Map<String, PlayingSound> playing = new TreeMap<String, PlayingSound>();
    private static final Map<String, Float> loudest = new TreeMap<String, Float>();
    private static final Map<String, Float> floor = new TreeMap<String, Float>();
    /** Last frame's figures, for the dev server: each sound's loudness from the other floors, and how long it took. */
    private static final Map<String, Float> last = new TreeMap<String, Float>();
    static float millis;
    private static int turn;

    private ThingsTileSounds() {
    }

    /** Called once a frame from Things.everyFrame. */
    static void everyFrame(Layout layout, Level level, Player player, int own) {
        long began = System.nanoTime();
        // Worked out every fourth frame (a twentieth of a second at most frame rates): loudness changes slowly, and
        // it looks at hundreds of squares on each floor heard.
        if (!on) loudest.clear();
        else if (turn++ % 4 == 0) {
            loudest.clear();
            listen(layout, level, player, own, loudest, false);
        }
        for (Map.Entry<String, Float> each : loudest.entrySet()) {
            String name = each.getKey();
            float volume = Math.min(1f, each.getValue());
            PlayingSound sound = playing.get(name);
            if (sound == null) {
                sound = Audio.playSound(name, volume, 1f, true);
                if (sound != null) playing.put(name, sound);
            } else {
                sound.setVolume(volume);
            }
        }
        // A sound no other floor makes now is stopped.
        java.util.Iterator<Map.Entry<String, PlayingSound>> it = playing.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, PlayingSound> each = it.next();
            if (loudest.containsKey(each.getKey())) continue;
            PlayingSound sound = each.getValue();
            if (sound.sound != null) sound.sound.stop(sound.location);
            it.remove();
        }
        last.clear();
        last.putAll(loudest);
        millis = (System.nanoTime() - began) / 1e6f;
    }

    /**
     * The loudest each sound is, heard from the player's stacked spot on each other floor (ownToo: from the player's
     * own floor instead, as the game itself works it out), into into.
     */
    private static void listen(Layout layout, Level level, Player player, int own, Map<String, Float> into, boolean ownToo) {
        float realX = player.x, realY = player.y;
        try {
            for (int k = Math.max(0, own - FLOORS_HEARD); k <= Math.min(layout.floors - 1, own + FLOORS_HEARD); k++) {
                if ((k == own) != ownToo) continue;
                // Each floor's loudest square, as the game works out its own floor's, and the floors added up, so that
                // the game's loop and this one together come to the same whichever floor the player is on.
                floor.clear();
                player.x = realX + layout.shiftX(own, k);
                player.y = realY + layout.shiftY(own, k);
                int x0 = Math.max(layout.originX[k], (int) player.x - RADIUS), x1 = Math.min(layout.originX[k] + layout.width[k], (int) (player.x + RADIUS));
                int y0 = Math.max(layout.originY[k], (int) player.y - RADIUS), y1 = Math.min(layout.originY[k] + layout.depth[k], (int) (player.y + RADIUS));
                for (int x = x0; x < x1; x++) {
                    for (int y = y0; y < y1; y++) {
                        Tile t = level.getTileOrNull(x, y);
                        if (t == null || t.data == null || t.data.ambientSound == null) continue;
                        float volume = Audio.getTileAmbientSoundVolume(t, x, y, player, level);
                        if (!(volume > 0f)) continue;   // still water with no fall gives no number at all, as in the game
                        // No new number made for each square: only a louder square changes the map.
                        Float was = floor.get(t.data.ambientSound);
                        if (was == null || volume > was.floatValue()) floor.put(t.data.ambientSound, volume);
                    }
                }
                for (Map.Entry<String, Float> each : floor.entrySet()) {
                    Float was = into.get(each.getKey());
                    into.put(each.getKey(), (was == null ? 0f : was) + each.getValue());
                }
            }
        } finally {
            player.x = realX;
            player.y = realY;
        }
    }

    /** For the dev server: each sound's loudness from the other floors (as played), from the player's floor (as the game plays it), and both. */
    static String report(Layout layout, Game game) {
        Map<String, Float> ownFloor = new TreeMap<String, Float>();
        int own = layout.floorAt(game.player.x, game.player.y);
        listen(layout, game.level, game.player, own, ownFloor, true);
        java.util.Set<String> names = new java.util.TreeSet<String>(ownFloor.keySet());
        names.addAll(last.keySet());
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "{\"on\":%b,\"playerFloor\":\"%s\",\"loops\":%d,\"ms\":%.3f,\"sounds\":{",
                on, Layout.name(own), playing.size(), millis));
        boolean first = true;
        for (String name : names) {
            float other = last.containsKey(name) ? last.get(name) : 0f, mine = ownFloor.containsKey(name) ? ownFloor.get(name) : 0f;
            out.append(first ? "" : ",").append(DevServer.quote(name)).append(String.format(Locale.ROOT,
                    ":{\"playerFloor\":%.4f,\"otherFloors\":%.4f,\"both\":%.4f}", mine, other, mine + other));
            first = false;
        }
        return out.append("}}").toString();
    }
}
