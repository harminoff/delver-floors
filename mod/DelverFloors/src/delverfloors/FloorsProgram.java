package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.gfx.WorldChunk;
import com.interrupt.dungeoneer.gfx.shaders.ShaderInfo;

import java.lang.reflect.Field;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The game's shader for walls, floors and ceilings, with one thing added: it can leave out everything above or
 * below a height. And a hook: once a frame, as the game finishes its first use of it (just before it draws the
 * level's pieces), every other floor's pieces that are in view are drawn, moved into place, each cut at its slabs.
 *
 * The game's own shader text is taken from the shader the game built, changed in memory, and built again; no
 * shader file is shipped or changed.
 *
 * In the tower, the game draws the floor the player is in (its half of the map) as ever, but only between the
 * middles of its slabs (Tower.bandLow and bandHigh). Then this draws each other floor's half, moved by
 * Tower.OFFSET for each floor between them so that it sits above or below, and only between the middles of its
 * own slabs. Each half's walls round the holes and the stairwells run past its slabs; cutting each floor at the
 * same heights as its neighbours leaves one slab between each pair, and one building seen through the holes.
 * The game is kept from drawing the other floors' halves where they really are, off to the side.
 */
final class FloorsProgram extends ShaderProgram {
    /** Heights drawn: everything between these (the world's height is the shader's y). */
    static float low = -1e9f, high = 1e9f;
    /** Whether the tower is the level being played. Elsewhere nothing is cut and nothing more is drawn. */
    static boolean active;
    /** For the dev server, to measure what drawing the other floors costs: false leaves them out (each floor is still cut). */
    static boolean drawOther = true;
    /** For the dev server: only floors at most this many floors away are drawn. */
    static int reach = 99;
    /** For the dev server: how many pieces of other floors were drawn last frame, which floors, and how long it took. */
    static int otherPieces;
    static String otherFloors = "";
    static float otherMillis;

    private static boolean failed, drawing;
    private static long drawnFrame = -1;
    private static Field xOffset, bounds;
    private static final Matrix4 kept = new Matrix4(), shift = new Matrix4();
    private static final BoundingBox moved = new BoundingBox();
    private static final Vector3 movedMin = new Vector3(), movedMax = new Vector3();
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*(void)?\\s*\\)\\s*\\{");

    private final int lowAt, highAt;

    private FloorsProgram(String vertex, String fragment) {
        super(vertex, fragment);
        lowAt = isCompiled() ? getUniformLocation("u_floorsLow") : -1;
        highAt = isCompiled() ? getUniformLocation("u_floorsHigh") : -1;
    }

    /** Called once a frame: makes sure the game's world shader is this one (the game rebuilds it on some option changes). */
    static void watch() {
        ShaderInfo info = GlRenderer.worldShaderInfo;
        if (failed || info == null || info.shader == null || info.shader instanceof FloorsProgram) return;
        ShaderProgram old = info.shader;
        if (!old.isCompiled()) return;
        String vertex = withHeight(old.getVertexShaderSource());
        String fragment = withCut(old.getFragmentShaderSource());
        if (vertex == null || fragment == null) {
            failed = true;
            Main.log("the world's shader has no main() to add to; nothing is cut (another mod's shader?)");
            return;
        }
        FloorsProgram ours = new FloorsProgram(vertex, fragment);
        if (!ours.isCompiled()) {
            failed = true;
            Main.log("the world's shader would not build with the cut: " + ours.getLog());
            ours.dispose();
            return;
        }
        info.shader = ours;
        if (GlRenderer.smoothLighting == old) GlRenderer.smoothLighting = ours;
        info.init();
        old.dispose();
        Main.log("the world's shader can now leave out what is above or below a height");
    }

    /** The vertex shader, also handing on each point's height. */
    static String withHeight(String vertex) {
        Matcher main = MAIN.matcher(vertex);
        if (!main.find() || !vertex.contains("a_position")) return null;
        return vertex.substring(0, main.start()) + "varying float v_floorsHeight;\n" + main.group()
                + "\n  v_floorsHeight = a_position.y;\n" + vertex.substring(main.end());
    }

    /** The fragment shader, leaving out what is outside the heights asked for. */
    static String withCut(String fragment) {
        Matcher main = MAIN.matcher(fragment);
        if (!main.find()) return null;
        return fragment.substring(0, main.start()) + "uniform float u_floorsLow;\nuniform float u_floorsHigh;\nvarying float v_floorsHeight;\n"
                + main.group() + "\n  if (v_floorsHeight < u_floorsLow || v_floorsHeight > u_floorsHigh) discard;\n" + fragment.substring(main.end());
    }

    /** The heights the game draws the player's own floor with: between the middles of its slabs. */
    static void ownFloor(int floor) {
        low = Tower.bandLow(floor);
        high = Tower.bandHigh(floor);
    }

    @Override
    public void begin() {
        super.begin();
        if (lowAt >= 0) setUniformf(lowAt, active ? low : -1e9f);
        if (highAt >= 0) setUniformf(highAt, active ? high : 1e9f);
    }

    @Override
    public void end() {
        super.end();
        if (!active || drawing) return;
        long frame = Gdx.graphics.getFrameId();
        if (frame == drawnFrame) return;
        drawnFrame = frame;
        try {
            drawOtherFloors();
        } catch (Throwable problem) {
            active = false;
            Main.log("drawing the other floors failed, so they are no longer drawn: " + problem);
            problem.printStackTrace();
        }
    }

    /**
     * Every other floor's pieces that are in view, moved into place and cut at their slabs. The game has just ended
     * its first use of the shader (its pieces' batched models) and has worked out which of its pieces are in view;
     * it draws those next. This sits between: it marks the other floors' pieces as out of view, so the game doesn't
     * draw them where they really are, and draws them moved instead.
     */
    private static void drawOtherFloors() throws Exception {
        Game game = Game.instance;
        GlRenderer renderer = GameManager.renderer;
        if (game == null || game.player == null || renderer == null || renderer.chunks == null || renderer.camera == null) return;
        if (xOffset == null) {
            xOffset = WorldChunk.class.getDeclaredField("xOffset");
            xOffset.setAccessible(true);
            bounds = WorldChunk.class.getDeclaredField("bounds");
            bounds.setAccessible(true);
        }
        int own = Tower.regionOf(game.player.x);
        long began = System.nanoTime();
        Matrix4 combined = renderer.camera.combined;
        kept.set(combined);
        drawing = true;
        int pieces = 0;
        boolean[] drawn = new boolean[Tower.FLOORS];
        try {
            for (int i = 0; i < renderer.chunks.size; i++) {
                WorldChunk chunk = renderer.chunks.get(i);
                int floor = Tower.regionOf(xOffset.getInt(chunk));
                if (floor == own) continue;
                chunk.visible = false;   // where it really is, off to the side: the game is not to draw it
                if (!drawOther || Math.abs(floor - own) > reach) continue;
                // A floor further east in the map is lower down: seen from the player's floor it is drawn that far west.
                float dx = (own - floor) * Tower.OFFSET;
                // In view? Its box, moved into place and cut at its slabs.
                BoundingBox box = (BoundingBox) bounds.get(chunk);
                float bottom = Math.max(box.min.y, Tower.bandLow(floor)), top = Math.min(box.max.y, Tower.bandHigh(floor));
                if (bottom > top) continue;
                moved.set(movedMin.set(box.min.x + dx, bottom, box.min.z), movedMax.set(box.max.x + dx, top, box.max.z));
                if (!renderer.camera.frustum.boundsInFrustum(moved)) continue;
                combined.set(kept).mul(shift.setToTranslation(dx, 0f, 0f));
                low = Tower.bandLow(floor);
                high = Tower.bandHigh(floor);
                chunk.render();
                pieces++;
                drawn[floor] = true;
            }
        } finally {
            combined.set(kept);
            ownFloor(own);
            drawing = false;
        }
        StringBuilder floors = new StringBuilder();
        for (int k = 0; k < drawn.length; k++) if (drawn[k]) floors.append(Tower.letter(k));
        otherPieces = pieces;
        otherFloors = floors.toString();
        otherMillis = (System.nanoTime() - began) / 1e6f;
    }
}
