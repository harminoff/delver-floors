package delverfloors;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Particle;
import com.interrupt.dungeoneer.entities.ParticleEmitter;
import com.interrupt.dungeoneer.entities.Torch;
import com.interrupt.dungeoneer.game.Level;

import java.lang.reflect.Field;

/**
 * The other floors' particles: torch flames and sparks, drips, lava motes, dust.
 *
 * A particle emitter (ParticleEmitter) makes particles only when the eye is near it (its spawnDistance, 40 squares
 * unless set, 15 for a torch's) and it is in the eye's view (Game.camera.frustum), and the nearer the eye, the more
 * often. To the game another floor's emitter is far off to the side, behind or beyond the view, so it never made
 * any. Each frame, before the game runs, every emitter of another floor (and every torch, which works its own
 * emitter in its turn) takes its turn here instead of in the game's own loop (Entity.skipTick), with the eye moved,
 * and its view worked out again (camera.update), to the spot on the emitter's floor that is stacked with the
 * player's, as Things does for monsters and sounds. One move of the eye serves all of a floor's emitters.
 *
 * The particles they make are ordinary things of that floor, in the level's list: the game moves them, ages them and
 * takes them out when they die, as anywhere (they ask nothing of the player); ThingsSeen draws them in place.
 */
final class ThingsEmitters {
    /** For the dev server: whether other floors' emitters take their turns here (true) or the game's way (false). */
    static boolean on = true;
    /** For the dev server: emitters' turns taken here last frame, and how long they took. */
    static int turnsLastFrame;
    static float millis;

    @SuppressWarnings("unchecked")
    private static Array<Entity>[] byFloor = new Array[0];
    private static int waiting;
    private static Field attached;
    private static boolean noAttached;

    private ThingsEmitters() {
    }

    /** Whether a thing makes particles in its own turn: an emitter, or a torch with one. */
    static boolean emits(Entity e) {
        return e instanceof ParticleEmitter || (e instanceof Torch && ((Torch) e).emitter != null);
    }

    /**
     * Whether a thing carries an emitter with it (a burning monster, a thing in flight with a trail) near enough to the eye
     * to make particles: past its own distance the game asks no more of it, so the eye's view need not be worked out for it
     * (done for every such thing of every floor, that took a sixth of the time in a castle of 16 floors).
     */
    static boolean carriesEmitter(Entity e, float eyeX, float eyeY, float eyeZ) {
        if (noAttached) return false;
        try {
            if (attached == null) {
                attached = Entity.class.getDeclaredField("attached");
                attached.setAccessible(true);
            }
            @SuppressWarnings("unchecked")
            Array<Entity> list = (Array<Entity>) attached.get(e);
            if (list == null) return false;
            float dx = e.x - eyeX, dy = e.y - eyeZ, dz = e.z - eyeY, off = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            // It hangs a little way from what carries it: 4 to spare.
            for (int i = 0; i < list.size; i++) if (list.get(i) instanceof ParticleEmitter && off <= ((ParticleEmitter) list.get(i)).spawnDistance + 4f) return true;
        } catch (Exception unknown) {
            noAttached = true;
            Main.log("things' attachments can't be read, so emitters carried by things on other floors make no particles: " + unknown);
        }
        return false;
    }

    /** Puts an emitter of another floor in line for its turn this frame (Things.takeTurns, while going through the level's lists). */
    @SuppressWarnings("unchecked")
    static void waitTurn(Layout layout, Entity e, int floor) {
        if (byFloor.length != layout.floors) {
            byFloor = new Array[layout.floors];
            for (int k = 0; k < layout.floors; k++) byFloor[k] = new Array<Entity>(false, 16);
        }
        byFloor[floor].add(e);
        waiting++;
    }

    /** The turns of the emitters put in line this frame, a floor at a time, each with the eye at the stacked spot. */
    static void takeTurns(Layout layout, Level level, int own, float delta) {
        long began = System.nanoTime();
        int turns = 0;
        if (waiting > 0) {
            PerspectiveCamera camera = GameManager.renderer == null ? null : GameManager.renderer.camera;
            float eyeX = camera == null ? 0f : camera.position.x, eyeZ = camera == null ? 0f : camera.position.z;
            try {
                for (int floor = 0; floor < byFloor.length; floor++) {
                    Array<Entity> list = byFloor[floor];
                    if (list.size == 0) continue;
                    if (camera != null) {
                        camera.position.x = eyeX + layout.shiftX(own, floor);
                        camera.position.z = eyeZ + layout.shiftY(own, floor);
                        camera.update();
                    }
                    for (int i = 0; i < list.size; i++) {
                        Entity e = list.get(i);
                        e.tick(level, delta);
                        e.skipTick = true;   // the game's own loop is not to run it again this frame
                        turns++;
                    }
                }
            } finally {
                for (Array<Entity> list : byFloor) list.clear();
                waiting = 0;
                if (camera != null) {
                    camera.position.x = eyeX;
                    camera.position.z = eyeZ;
                    camera.update();
                }
            }
        }
        turnsLastFrame = turns;
        millis = (System.nanoTime() - began) / 1e6f;
    }

    /** For the dev server: the particles alive on each floor, and the emitters. */
    static String count(Layout layout, Level level) {
        int[] particles = new int[layout.floors], emitters = new int[layout.floors];
        for (Array<Entity> list : java.util.Arrays.asList(level.entities, level.non_collidable_entities)) {
            if (list == null) continue;
            for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (e instanceof Particle && e.isActive) particles[layout.floorAt(e.x, e.y)]++;
                else if (emits(e)) emitters[layout.floorAt(e.x, e.y)]++;
            }
        }
        StringBuilder out = new StringBuilder("{");
        for (int k = 0; k < layout.floors; k++) {
            if (particles[k] == 0 && emitters[k] == 0) continue;
            if (out.length() > 1) out.append(',');
            out.append('"').append(Layout.name(k)).append("\":{\"particles\":").append(particles[k]).append(",\"emitters\":").append(emitters[k]).append('}');
        }
        return out.append('}').toString();
    }
}
