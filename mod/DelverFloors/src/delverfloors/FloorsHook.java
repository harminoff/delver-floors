package delverfloors;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.gfx.WorldChunk;

/**
 * A piece of the map with nothing in it, put in the game's list of pieces while the tower is played. The game draws a
 * frame's pieces in two rounds: first it works out which are in view, then it draws those, nearest the eye first. A
 * hook is always in view. Two are used:
 *
 * - the first stands at the eye, so it is drawn before any other piece: it marks the other floors' pieces as out of
 *   view (FloorsProgram.hideOtherFloors), after the game has chosen what is in view and before it draws any of them
 *   where they really are;
 * - the last stands far away, so it is drawn after every piece of the player's floor: it draws the other floors,
 *   moved into place (FloorsProgram.drawOtherFloors). Drawn after the floor the player is in, the graphics card may
 *   skip what that floor hides of them (with Delver HD's shader this was measured to make no difference, though).
 *   It is also the last piece of each of the game's four rounds of water, and draws the other floors' water then.
 *
 * Neither depends on which shader the walls are drawn with, so they work the same with the game's own and with
 * Delver HD's.
 */
final class FloorsHook extends WorldChunk {
    /** False for the first hook, true for the last. */
    final boolean last;

    FloorsHook(GlRenderer renderer, boolean last) {
        super(renderer);
        this.last = last;
        setSize(0, 0);   // covers no square, so the game never finds it as the piece at a place
        hasBuilt = true;
        visible = true;
    }

    @Override
    public boolean UpdateVisiblity(PerspectiveCamera camera) {
        visible = true;
        return true;
    }

    @Override
    public void Tesselate(Level level, GlRenderer renderer) {
        hasBuilt = true;   // nothing to build
    }

    /** The game draws the static models of every piece in view before any walls, the first hook's first. */
    @Override
    public void renderStaticMeshBatch(com.interrupt.dungeoneer.gfx.shaders.ShaderInfo shader) {
        if (!last) FloorsProgram.storeyBandOfOwn();
    }

    @Override
    public void render() {
        if (last) FloorsProgram.drawOtherFloors();
        else {
            FloorsProgram.ownBand();
            // The game's turn and the player's are over by the time the frame is drawn.
            Things.releaseExperience();
            FloorsProgram.hideOtherFloors();
        }
    }

    // After the walls, the game goes through its list four more times for the water (still water and lava,
    // waterfalls, and the edges of each), drawing what is in view: the last hook then draws the other floors' (FloorsWater).

    @Override
    public void renderWater() {
        if (last) FloorsWater.draw(FloorsWater.STILL);
    }

    @Override
    public void renderWaterfall() {
        if (last) FloorsWater.draw(FloorsWater.FALLING);
    }

    @Override
    public void renderWaterEdges() {
        if (last) FloorsWater.draw(FloorsWater.EDGES);
    }

    @Override
    public void renderWaterfallEdges() {
        if (last) FloorsWater.draw(FloorsWater.FALLING_EDGES);
    }
}
