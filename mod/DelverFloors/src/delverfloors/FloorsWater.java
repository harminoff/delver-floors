package delverfloors;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.gfx.WorldChunk;
import com.interrupt.dungeoneer.gfx.shaders.ShaderInfo;

/**
 * Water, lava and waterfalls: the cut at the slabs, and the other floors' drawn in place.
 *
 * How the game draws them. A piece of the map keeps its water apart from its walls (four lots: still water and lava,
 * waterfalls, and the foam along the edges of each), drawn with two shaders of their own (GlRenderer.waterShaderInfo
 * and waterEdgeShaderInfo), not the walls' one. After all the walls, the game goes through its list of pieces four
 * more times, once for each lot, drawing those still in view. So the other floors' water was never drawn: their
 * pieces are out of view by then (FloorsProgram.hideOtherFloors), and nothing drew them moved.
 *
 * The cut. Each floor's water is drawn only between the middles of its slabs, as its walls are: the same two
 * numbers (u_floorsLow, u_floorsHigh) are added, in memory, to the text of both water shaders, and set with the
 * walls' (FloorsProgram.band). A waterfall pouring into a hole therefore stops at the slab's middle, as the hole's
 * walls do; the floor below has no water of its own there to carry it on (not done).
 *
 * The other floors. The last hook in the game's list (FloorsHook) is also the last piece of each of those four
 * rounds, after the player's own floor's water. For each it draws the same lot of every other floor's piece that
 * FloorsProgram has just drawn (FloorsProgram.drawnPieces), with the game's shader as the game set it up for that
 * round, moved into place by changing camera.combined around the draw and cut at that floor's slabs. The water's
 * waves and ripples are worked out from each point's real place in the map, which doesn't change at a crossing, so
 * a floor's water looks the same drawn by the game and drawn here.
 */
final class FloorsWater {
    /** For the dev server: draw the other floors' water (true) or leave it out. */
    static boolean on = true;
    /** For the dev server: pieces whose water was drawn last frame (each of the four lots counts once), and how long it took. */
    static int piecesDrawn;
    static float millis;
    /** For the dev server: how many times the cut was added to a water shader this run. */
    static int cutsAdded;

    static final int STILL = 0, FALLING = 1, EDGES = 2, FALLING_EDGES = 3;
    static final String[] NAMES = {"water", "waterfalls", "water's edges", "waterfalls' edges"};

    /** One of the two water shaders: the shader last seen in its holder, whether adding the cut failed, and the cut last set. */
    private static final class Watched {
        final String name;
        ShaderProgram seen;
        boolean failed;
        float low = Float.NaN, high = Float.NaN;

        Watched(String name) {
            this.name = name;
        }
    }

    private static final Watched WATER = new Watched("water"), EDGE_SHADER = new Watched("water's edges");
    private static final Matrix4 kept = new Matrix4(), shift = new Matrix4();
    private static long began;
    private static boolean failed;

    private FloorsWater() {
    }

    /** Called once a frame from FloorsProgram.watch: makes sure both water shaders have the cut. */
    static void watch() {
        watch(GlRenderer.waterShaderInfo, WATER);
        watch(GlRenderer.waterEdgeShaderInfo, EDGE_SHADER);
    }

    private static void watch(ShaderInfo info, Watched watched) {
        if (info == null || info.shader == null || info.shader == watched.seen) return;
        ShaderProgram now = info.shader;
        if (!watched.failed && now.isCompiled() && !FloorsProgram.hasCut(now)) {
            ShaderProgram ours = FloorsProgram.cutShader(now.getVertexShaderSource(), now.getFragmentShaderSource(), "the " + watched.name + " shader");
            if (ours == null) {
                watched.failed = true;   // its water is then drawn whole, as the game draws it
            } else {
                FloorsProgram.rebind(info, ours);
                if (GlRenderer.waterShader == now) GlRenderer.waterShader = ours;
                now.dispose();
                now = ours;
                cutsAdded++;
            }
        } else if (FloorsProgram.hasCut(now)) {
            FloorsProgram.rebind(info, now);   // built by someone else from a text with the cut: where its numbers are may differ
        }
        watched.seen = now;
        watched.low = watched.high = Float.NaN;
        Main.log("the " + watched.name + " shader is now " + now.getClass().getName() + (FloorsProgram.hasCut(now) ? ", with the cut" : ", without the cut"));
    }

    private static void drawLot(WorldChunk piece, int lot) {
        if (lot == STILL) piece.renderWater();
        else if (lot == FALLING) piece.renderWaterfall();
        else if (lot == EDGES) piece.renderWaterEdges();
        else piece.renderWaterfallEdges();
    }

    /** Sets the cut in both water shaders (called with the walls', FloorsProgram.band). */
    static void band(float from, float to) {
        band(GlRenderer.waterShaderInfo, WATER, from, to);
        band(GlRenderer.waterEdgeShaderInfo, EDGE_SHADER, from, to);
    }

    private static void band(ShaderInfo info, Watched watched, float from, float to) {
        if (info == null || info.shader == null || (from == watched.low && to == watched.high)) return;
        watched.low = from;
        watched.high = to;
        info.setAttribute(FloorsProgram.LOW, from);
        info.setAttribute(FloorsProgram.HIGH, to);
    }

    /**
     * Draws one lot (STILL, FALLING, EDGES, FALLING_EDGES) of every other floor's pieces drawn this frame, moved into
     * place and cut at their slabs. Called by the last hook in each of the game's rounds of water, after the player's
     * own floor's.
     */
    static void draw(int lot) {
        if (!FloorsProgram.active || failed) {
            for (int i = 0; i < FloorsProgram.ownWideWater.size; i++) FloorsProgram.ownWideWater.get(i).visible = true;
            FloorsProgram.ownWideWater.clear();
            return;
        }
        GlRenderer renderer = GameManager.renderer;
        Game game = Game.instance;
        Layout layout = Layout.now;
        if (renderer == null || renderer.camera == null || game == null || game.player == null || layout == null) return;
        if (lot == STILL) {
            began = System.nanoTime();
            piecesDrawn = 0;
        }
        Array<WorldChunk> pieces = FloorsProgram.drawnPieces;
        Matrix4 combined = renderer.camera.combined;
        kept.set(combined);
        int own = Coop.viewFloor(layout, game.player);
        Array<WorldChunk> wide = FloorsProgram.ownWideWater;
        try {
            // The player's own floor's pieces with heights of their own, kept out of the game's rounds so that their
            // water is cut at their own heights, not the floor's; shown again after the last round.
            for (int i = 0; i < wide.size; i++) {
                WorldChunk piece = wide.get(i);
                FloorsProgram.bandOfPiece(own, piece);
                drawLot(piece, lot);
            }
            if (on && pieces.size > 0) {
                for (int i = 0; i < pieces.size; i++) {
                    WorldChunk piece = pieces.get(i);
                    int floor = FloorsProgram.floorOfPiece(piece, layout);
                    if (floor == own) continue;
                    combined.set(kept).mul(shift.setToTranslation(layout.shiftX(floor, own), 0f, layout.shiftY(floor, own)));
                    FloorsProgram.bandOfPiece(floor, piece);
                    drawLot(piece, lot);
                    if (lot == STILL) piecesDrawn++;
                }
            }
        } catch (Throwable problem) {
            failed = true;
            Main.log("drawing the other floors' water failed, so it is no longer drawn: " + problem);
            problem.printStackTrace();
        } finally {
            combined.set(kept);
            FloorsProgram.bandOf(own);
            if (lot == FALLING_EDGES) {
                for (int i = 0; i < wide.size; i++) wide.get(i).visible = true;   // for the game's things on them, drawn next
                wide.clear();
            }
        }
        if (lot == FALLING_EDGES) millis = (System.nanoTime() - began) / 1e6f;
    }
}
