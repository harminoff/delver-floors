package delverfloors;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.DynamicLight;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.gfx.GlRenderer;

import java.lang.reflect.Field;

/**
 * The other floors' lights that move or change: the orb's red glow, a burning thing's, a lamp carried by a monster.
 *
 * Walls and floors are lit once from the level's fixed lights, but these (DynamicLight) light them anew every frame:
 * each asks the game for one of its few slots (GlRenderer.getLight, MAX_DYNAMIC_LIGHTS, 4) when it is in the eye's
 * view at its real place in the map, and the game gives the world's shader the 4 nearest the eye. Another floor's is
 * far off to the side, so it never lit that floor as it is drawn stacked: the orb's glow on the bottom floor showed
 * only once the player stood there, and came on as they crossed.
 *
 * So each frame, while Things goes through the level's lists, the other floors' moving lights are noted by floor
 * (look); and as FloorsProgram draws a floor's pieces, the lights handed to the shader are made the 4 nearest the eye
 * of the frame's own and that floor's, each of those moved to the spot stacked with it (use), and put back after
 * (putBack). Things of other floors (ThingsSeen) are lit as before.
 */
final class ThingsLights {
    /** For the dev server: whether the other floors' moving lights light their floors. */
    static boolean on = true;
    /** For the dev server: the other floors' moving lights noted last frame. */
    static int notedLastFrame;

    @SuppressWarnings("unchecked")
    private static Array<DynamicLight>[] byFloor = new Array[0];
    private static int noted;
    private static float[] savedPositions, savedColors;
    private static int savedUsed;
    private static boolean saved;
    private static int applied = -1;
    private static Field pool;
    private static boolean noPool;
    // The lights to choose from for one floor: position (x, height, y), colour and range, and distance from the eye.
    private static float[] cand = new float[64 * 8];
    private static final Vector3 work = new Vector3();

    private ThingsLights() {
    }

    /** Starts the frame's noting (before Things goes through the lists). */
    @SuppressWarnings("unchecked")
    static void beginFrame(Layout layout) {
        if (byFloor.length != layout.floors) {
            byFloor = new Array[layout.floors];
            for (int k = 0; k < layout.floors; k++) byFloor[k] = new Array<DynamicLight>(false, 4);
        }
        for (Array<DynamicLight> list : byFloor) list.clear();
        notedLastFrame = noted;
        noted = 0;
    }

    /** Notes a thing's moving lights, or the thing itself if it is one, when it is on another floor. */
    static void look(Layout layout, Entity e, int own) {
        if (!on || byFloor.length != layout.floors) return;
        boolean isLight = e instanceof DynamicLight;
        Array<Entity> attached = isLight ? null : e.getAttached();
        if (!isLight && (attached == null || attached.size == 0)) return;
        int floor = layout.floorAt(e.x, e.y);
        if (floor == own || floor < 0 || floor >= byFloor.length) return;
        if (isLight) add(floor, (DynamicLight) e);
        else for (int i = 0; i < attached.size; i++) if (attached.get(i) instanceof DynamicLight) add(floor, (DynamicLight) attached.get(i));
    }

    private static void add(int floor, DynamicLight l) {
        if (!l.isActive || !l.on) return;
        byFloor[floor].add(l);
        noted++;
    }

    /**
     * Before a floor's pieces are drawn: the lights the shader is given are made the nearest the eye of the frame's
     * own and that floor's, those moved to the spot stacked with the player's. view is the eye's view, not moved.
     */
    @SuppressWarnings("unchecked")
    static void use(int floor, int own, Layout layout, Matrix4 view, PerspectiveCamera camera) {
        if (!on || floor == applied) return;
        int max = Math.min(GlRenderer.MAX_DYNAMIC_LIGHTS, GlRenderer.lightColors.length / 4);
        if (!saved) {
            if (savedPositions == null || savedPositions.length != GlRenderer.lightPositions.length) savedPositions = new float[GlRenderer.lightPositions.length];
            if (savedColors == null || savedColors.length != GlRenderer.lightColors.length) savedColors = new float[GlRenderer.lightColors.length];
            System.arraycopy(GlRenderer.lightPositions, 0, savedPositions, 0, savedPositions.length);
            System.arraycopy(GlRenderer.lightColors, 0, savedColors, 0, savedColors.length);
            savedUsed = GlRenderer.usedLights;
            saved = true;
        } else {
            System.arraycopy(savedPositions, 0, GlRenderer.lightPositions, 0, savedPositions.length);
            System.arraycopy(savedColors, 0, GlRenderer.lightColors, 0, savedColors.length);
            GlRenderer.usedLights = savedUsed;
        }
        applied = floor;
        Array<DynamicLight> theirs = floor >= 0 && floor < byFloor.length ? byFloor[floor] : null;
        if (theirs == null || theirs.size == 0) return;
        Array<com.interrupt.dungeoneer.gfx.DynamicLight> ours = ownLights();
        if (ours == null) return;
        int ownCount = Math.min(ours.size, max), n = 0;
        if (cand.length < (ownCount + theirs.size) * 8) cand = new float[(ownCount + theirs.size) * 8];
        Vector3 eye = camera.position;
        for (int i = 0; i < ownCount; i++) {
            com.interrupt.dungeoneer.gfx.DynamicLight l = ours.get(i);
            n = put(n, l.position.x, l.position.y, l.position.z, l.color.x, l.color.y, l.color.z, l.range, eye);
        }
        float dx = layout.shiftX(floor, own), dy = layout.shiftY(floor, own);
        for (int i = 0; i < theirs.size; i++) {
            DynamicLight l = theirs.get(i);
            if (l.workColor.isZero()) continue;
            n = put(n, l.x + dx, l.z, l.y + dy, l.workColor.x, l.workColor.y, l.workColor.z, l.range, eye);
        }
        // Nearest the eye first, as the game's own (DynamicLightSorter); a few, so a plain sort.
        for (int i = 1; i < n; i++) {
            for (int j = i; j > 0 && cand[j * 8 + 7] < cand[(j - 1) * 8 + 7]; j--) {
                for (int f = 0; f < 8; f++) {
                    float t = cand[j * 8 + f];
                    cand[j * 8 + f] = cand[(j - 1) * 8 + f];
                    cand[(j - 1) * 8 + f] = t;
                }
            }
        }
        int used = Math.min(n, max);
        for (int i = 0; i < max; i++) {
            if (i < used) {
                work.set(cand[i * 8], cand[i * 8 + 1], cand[i * 8 + 2]).mul(view);
                GlRenderer.lightPositions[i * 3] = work.x;
                GlRenderer.lightPositions[i * 3 + 1] = work.y;
                GlRenderer.lightPositions[i * 3 + 2] = work.z;
                GlRenderer.lightColors[i * 4] = cand[i * 8 + 3];
                GlRenderer.lightColors[i * 4 + 1] = cand[i * 8 + 4];
                GlRenderer.lightColors[i * 4 + 2] = cand[i * 8 + 5];
                GlRenderer.lightColors[i * 4 + 3] = cand[i * 8 + 6] * 0.3333f;
            } else {
                for (int f = 0; f < 4; f++) GlRenderer.lightColors[i * 4 + f] = 0f;
            }
        }
        GlRenderer.usedLights = Math.max(savedUsed, used);
    }

    private static int put(int n, float x, float h, float y, float r, float g, float b, float range, Vector3 eye) {
        int o = n * 8;
        cand[o] = x;
        cand[o + 1] = h;
        cand[o + 2] = y;
        cand[o + 3] = r;
        cand[o + 4] = g;
        cand[o + 5] = b;
        cand[o + 6] = range;
        cand[o + 7] = eye.dst2(x, h, y);
        return n + 1;
    }

    /** The game's lights given this frame, nearest the eye first (GlRenderer.usedLightPool, by reflection). */
    @SuppressWarnings("unchecked")
    private static Array<com.interrupt.dungeoneer.gfx.DynamicLight> ownLights() {
        if (noPool) return null;
        try {
            if (pool == null) {
                pool = GlRenderer.class.getDeclaredField("usedLightPool");
                pool.setAccessible(true);
            }
            return (Array<com.interrupt.dungeoneer.gfx.DynamicLight>) pool.get(null);
        } catch (Exception unknown) {
            noPool = true;
            Main.log("the game's moving lights can't be read, so other floors' moving lights don't light their floors: " + unknown);
            return null;
        }
    }

    /** Gives the shader back the frame's own lights, after the other floors' pieces are drawn. */
    static void putBack() {
        if (saved) {
            System.arraycopy(savedPositions, 0, GlRenderer.lightPositions, 0, savedPositions.length);
            System.arraycopy(savedColors, 0, GlRenderer.lightColors, 0, savedColors.length);
            GlRenderer.usedLights = savedUsed;
        }
        saved = false;
        applied = -1;
    }
}
