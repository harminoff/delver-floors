package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.gfx.WorldChunk;
import com.interrupt.dungeoneer.gfx.decals.DDecal;
import com.interrupt.dungeoneer.gfx.drawables.DrawableMesh;
import com.interrupt.dungeoneer.gfx.drawables.DrawableText;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Draws the other floors' things (monsters, items, sprites, things in flight, the game's static models) where
 * they would be if the floors were stacked, and keeps the game from drawing them where they really are, off to
 * the side. Called once a frame from FloorsProgram.drawOtherFloors, after the other floors' walls and floors are
 * drawn and before the game draws its own things.
 *
 * The trick: for each other floor, the eye is moved by the same amount the floor is moved to sit above or below
 * (the other way), and the game's own drawing of each thing is asked for (GlRenderer.Render), so the game decides
 * in its own way whether it is in view, near enough, and how it is lit, at the thing's real place, by the light of
 * the part of the map it is really in. What it queues is then moved into place:
 *
 *   - sprites (monsters, items, particles, beams, haloes' glows) are queued as pictures at a place in the world, and
 *     the game draws them later in the frame; each one queued is moved by the floor's shift before that;
 *   - models are drawn at once, with the eye still moved, and taken out of the game's queue; their shadows and
 *     haloes, drawn later, are moved;
 *   - pictures laid on walls and floors (projected decals) are drawn at once, with the eye moved;
 *   - writing in the world (DrawableText) is not drawn on other floors.
 *
 * A thing on another floor is then marked out of drawing distance (Entity.outOfDrawDistance, never saved) so the
 * game's own pass skips it, and the mark is put back before the game's next turn (putBack, from Things).
 */
final class ThingsSeen {
    /** For the dev server: draw the other floors' things (true) or leave them out. */
    static boolean on = true;
    /** For the dev server: how many things of other floors were asked for last frame, how many pictures and models that queued, and how long it took. */
    static int thingsAsked, picturesMoved, modelsDrawn;
    static float millis;

    private static Field usedDecals, meshesToRender, decalsToRender, stencilShadows, stencilHaloColors, chunkEntities, chunkX, chunkY;
    private static boolean failed;

    /** The things marked out of drawing distance, with what to put back: their mark and their timer. */
    private static Entity[] marked = new Entity[256];
    private static boolean[] markedWas = new boolean[256];
    private static Float[] markedTimer = new Float[256];
    private static int markedCount;
    /** The timer of a marked thing: so long that the game doesn't work out its distance again this frame. */
    private static final Float NEVER = 1e9f;

    /** This frame's things to ask for and pieces of the map with things of their own, by floor. */
    private static Array<Entity>[] things;
    private static Array<WorldChunk>[] pieces;
    /** For each piece of the map (17 squares a side): its floor, and whether its things are drawn this frame. */
    private static int[] pieceFloor = new int[0];
    private static boolean[] pieceShown = new boolean[0];
    private static int piecesAcross, piecesDown;
    private static final Map<Array<DrawableMesh>, Integer> haloSizes = new IdentityHashMap<Array<DrawableMesh>, Integer>();

    private ThingsSeen() {
    }

    /** Puts back what draw() marked, before anything else runs. */
    static void putBack() {
        for (int i = 0; i < markedCount; i++) {
            Entity e = marked[i];
            e.outOfDrawDistance = markedWas[i];
            e.drawUpdateTimer = markedTimer[i];
            marked[i] = null;
            markedTimer[i] = null;
        }
        markedCount = 0;
    }

    /**
     * Draws every other floor's things, moved into place. own: the floor the player is on.
     *
     * A big level has tens of thousands of things, so each is looked at once: a thing of another floor is marked
     * so the game doesn't draw it off to the side, and the game is asked to draw it only if the piece of the map
     * it stands on is one FloorsProgram has just drawn (in view, and near the way from its floor to the player's).
     */
    @SuppressWarnings("unchecked")
    static void draw(GlRenderer renderer, Layout layout, int own) {
        if (failed) return;
        Game game = Game.instance;
        if (game == null || game.level == null || renderer.camera == null) return;
        long began = System.nanoTime();
        PerspectiveCamera camera = renderer.camera;
        float eyeX = camera.position.x, eyeY = camera.position.y, eyeZ = camera.position.z;
        eyeHeight = eyeY;
        thin = layout.thin();
        int asked = 0, pictures = 0, models = 0;
        boolean moved = false;
        try {
            if (usedDecals == null) findFields();
            Array<DDecal> decals = (Array<DDecal>) usedDecals.get(renderer);
            Array<DrawableMesh> meshes = (Array<DrawableMesh>) meshesToRender.get(renderer);
            Array<Entity> projected = (Array<Entity>) decalsToRender.get(renderer);
            Array<DrawableMesh> shadows = (Array<DrawableMesh>) stencilShadows.get(renderer);
            HashMap<Color, Array<DrawableMesh>> haloes = (HashMap<Color, Array<DrawableMesh>>) stencilHaloColors.get(renderer);
            // The game keeps an empty list for every halo colour it ever drew, until the next level: the escape's beams
            // fade through colours, so with the orb carried three minutes this map had grown enough that going through
            // it for each floor took 2 ms a frame. An empty one is made again by the game when it is needed.
            for (java.util.Iterator<Array<DrawableMesh>> it = haloes.values().iterator(); it.hasNext(); ) if (it.next().size == 0) it.remove();
            Array<DrawableText> text = renderer.textToRender;
            Level level = game.level;
            if (things == null || things.length != layout.floors) {
                things = new Array[layout.floors];
                pieces = new Array[layout.floors];
                for (int k = 0; k < layout.floors; k++) {
                    things[k] = new Array<Entity>(false, 64);
                    pieces[k] = new Array<WorldChunk>(false, 16);
                }
            }
            // Things kept with the map's pieces (the game's static sprites and models) are drawn with their piece:
            // the game skips the other floors' pieces altogether (FloorsProgram marks them out of view), so they
            // need no mark.
            sight = null;
            if (Layout.nearLinksOnly && Settings.CASTLE.equals(layout.kind)) {
                sight = new boolean[layout.floors][];
                for (int k = 0; k < layout.floors; k++) sight[k] = k == own ? CastleSight.squares(layout, k) : Ways.seenNow(layout, own, k);
            }
            if (sight != null && sight[own] != null) hideOwnPieces(renderer, layout, own);
            sortPieces(layout, level, own, eyeX, eyeZ);
            sortThings(layout, level.entities, own);
            sortThings(layout, level.non_collidable_entities, own);

            for (int floor = 0; floor < layout.floors; floor++) {
                Array<Entity> floorThings = things[floor];
                Array<WorldChunk> floorPieces = pieces[floor];
                if (floor == own || (floorThings.size == 0 && floorPieces.size == 0)) continue;
                float dx = layout.shiftX(floor, own), dz = layout.shiftY(floor, own);
                // The eye moved the other way: the floor's things, at their real places, are then seen from where
                // the player sees the floor drawn moved, and the camera's view is the one FloorsProgram draws it with.
                camera.position.set(eyeX - dx, eyeY, eyeZ - dz);
                camera.update();
                FloorsProgram.bandOf(floor);
                moved = true;
                int decals0 = decals.size, meshes0 = meshes.size, projected0 = projected.size, text0 = text.size, shadows0 = shadows.size;
                haloSizes.clear();
                for (Array<DrawableMesh> a : haloes.values()) haloSizes.put(a, a.size);

                // Asked for first, then marked: the game works out a thing's drawing distance from the moved eye.
                for (int i = 0; i < floorThings.size; i++) {
                    Entity e = floorThings.get(i);
                    renderer.Render(e);
                    mark(e);
                }
                asked += floorThings.size;
                // The pieces' own things (the game's sprites that never move: grass, bones, webs, candles): those more
                // than FAR_HEIGHT above or below the eye only if they glow, seen through the dark from far off.
                for (int i = 0; i < floorPieces.size; i++) {
                    Array<Entity> list = (Array<Entity>) chunkEntities.get(floorPieces.get(i));
                    if (list == null) continue;
                    for (int j = 0; j < list.size; j++) {
                        Entity e = list.get(j);
                        if (far(e) && !glows(e) || !inSight(layout, floor, (int) e.x, (int) e.y)) continue;
                        renderer.Render(e);
                        asked++;
                    }
                }

                for (int i = decals0; i < decals.size; i++) decals.get(i).translate(dx, 0f, dz);
                pictures += decals.size - decals0;
                if (meshes.size > meshes0) {
                    Gdx.gl.glEnable(2884);
                    Gdx.gl.glDepthFunc(515);
                    for (int i = meshes0; i < meshes.size; i++) {
                        renderer.renderMesh(meshes.get(i), GlRenderer.modelShaderInfo);
                        models++;
                    }
                    meshes.truncate(meshes0);
                    Gdx.gl.glDisable(2884);
                    Gdx.gl.glDepthFunc(513);
                }
                if (projected.size > projected0) {
                    if (projected0 == 0) renderer.renderDecals();   // draws and empties the queue, which held only these
                    else projected.truncate(projected0);
                    Gdx.gl.glDepthFunc(513);
                }
                // Writing is left out, but for the other players' names in co-op.
                int names = 0;
                for (int i = text0; i < text.size; i++) {
                    DrawableText one = text.get(i);
                    if (!Coop.nameTag(one)) continue;
                    one.parentPosition.add(dx, dz, 0f);   // set afresh each frame by the other mod
                    text.set(text0 + names++, one);
                }
                text.truncate(text0 + names);
                // A shadow darkens whatever lies just under the thing, through the slab too: seen from below, a floor
                // above would cast its things' shadows on the player's own ceiling. So only floors below keep theirs.
                if (floor < own) shadows.truncate(shadows0);
                else for (int i = shadows0; i < shadows.size; i++) shift(shadows.get(i), dx, dz);
                for (Array<DrawableMesh> a : haloes.values()) {
                    Integer before = haloSizes.get(a);
                    for (int i = before == null ? 0 : before; i < a.size; i++) shift(a.get(i), dx, dz);
                }
                // The game's static models on that floor (merged into its pieces), cut at its slabs as its walls are; in
                // thin layers only on floors within the far height, as small things are (a floor's props are many).
                if (floorPieces.size > 0 && GlRenderer.worldShaderInfo != null && !(thin && farFloor(layout, floor))) {
                    FloorsProgram.storeyBandOf(floor);
                    GlRenderer.worldShaderInfo.begin();
                    for (int i = 0; i < floorPieces.size; i++) floorPieces.get(i).renderStaticMeshBatch(GlRenderer.worldShaderInfo);
                    GlRenderer.worldShaderInfo.end();
                }
            }
        } catch (Throwable problem) {
            failed = true;
            Main.log("drawing the other floors' things failed, so they are no longer drawn: " + problem);
            problem.printStackTrace();
        } finally {
            if (moved) {
                camera.position.set(eyeX, eyeY, eyeZ);
                camera.update();
                FloorsProgram.bandOf(own);
            }
            if (things != null) {
                for (int k = 0; k < things.length; k++) {
                    things[k].clear();
                    pieces[k].clear();
                }
            }
        }
        thingsAsked = asked;
        picturesMoved = pictures;
        modelsDrawn = models;
        millis = (System.nanoTime() - began) / 1e6f;
    }

    /**
     * Works out, for each piece of the map, its floor and whether its things are drawn this frame: those of the
     * pieces FloorsProgram has just drawn, unless the dev server's /things has turned them off.
     */
    private static void sortPieces(Layout layout, Level level, int own, float eyeX, float eyeZ) throws Exception {
        piecesAcross = level.width / 17 + 1;
        piecesDown = level.height / 17 + 1;
        int count = piecesAcross * piecesDown;
        if (pieceFloor.length < count) {
            pieceFloor = new int[count];
            pieceShown = new boolean[count];
        }
        for (int py = 0; py < piecesDown; py++) {
            for (int px = 0; px < piecesAcross; px++) {
                pieceFloor[py * piecesAcross + px] = layout.floorAt(px * 17 + 0.5f, py * 17 + 0.5f);
                pieceShown[py * piecesAcross + px] = false;
            }
        }
        if (!on) return;
        Array<WorldChunk> drawn = FloorsProgram.drawnPieces;
        for (int i = 0; i < drawn.size; i++) {
            WorldChunk chunk = drawn.get(i);
            int x = chunkX.getInt(chunk), y = chunkY.getInt(chunk);
            int px = x / 17, py = y / 17;
            if (x < 0 || y < 0 || px >= piecesAcross || py >= piecesDown) continue;
            int floor = pieceFloor[py * piecesAcross + px];
            if (floor == own) continue;
            if (reach() > 0f && reachOf(x, y, eyeX - layout.shiftX(floor, own), eyeZ - layout.shiftY(floor, own)) > reach()) continue;
            pieceShown[py * piecesAcross + px] = true;
            pieces[floor].add(chunk);
        }
    }

    /**
     * In a level of thin layers (Layout.thin), how far along the map, not counting height, another layer's piece may be
     * from the eye and still have its things drawn. The view test doesn't know what hides what, so nearly every layer is
     * in view somewhere through the slabs, and their things cost more than the rest of the frame; another layer is seen
     * only through an opening, and a thing far along it only down a long line through one. Other levels have no limit.
     */
    static float REACH_THIN = 22f;

    private static float reach() {
        return thin ? REACH_THIN : 0f;
    }

    /** How far a piece of the map (its corner x, y; 17 squares a side) is from a place, along the map. */
    private static float reachOf(int x, int y, float px, float py) {
        float ax = Math.max(0f, Math.max(x - px, px - (x + 17))), ay = Math.max(0f, Math.max(y - py, py - (y + 17)));
        return (float) Math.sqrt(ax * ax + ay * ay);
    }

    private static int floorOfPiece(Layout layout, int x, int y) {
        int px = x / 17, py = y / 17;
        if (x < 0 || y < 0 || px >= piecesAcross || py >= piecesDown) return layout.floorAt(x + 0.5f, y + 0.5f);
        return pieceFloor[py * piecesAcross + px];
    }

    /** By floor, the squares that can be seen from the player's (Ways.seen: the castle's rooms), or null for all of them. */
    private static boolean[][] sight;

    private static boolean inSight(Layout layout, int floor, int x, int y) {
        if (sight == null || floor < 0 || sight[floor] == null) return true;
        int lx = x - layout.originX[floor], ly = y - layout.originY[floor], w = layout.width[floor];
        return lx >= 0 && ly >= 0 && lx < w && ly < layout.depth[floor] && sight[floor][lx + ly * w];
    }

    private static boolean shown(int x, int y) {
        int px = x / 17, py = y / 17;
        return x >= 0 && y >= 0 && px < piecesAcross && py < piecesDown && pieceShown[py * piecesAcross + px];
    }

    /**
     * Sorts a list's things of other floors: those on a piece that is drawn are kept for their floor's turn (asked
     * for, then marked); the rest are marked out of drawing distance at once. Either way a thing of another floor
     * is never drawn where it really is.
     */
    private static void sortThings(Layout layout, Array<Entity> list, int own) {
        if (list == null) return;
        for (int i = 0; i < list.size; i++) {
            Entity e = list.get(i);
            if (e == null || !Things.drawn(e)) continue;
            int x = (int) e.x, y = (int) e.y;
            int floor = floorOfPiece(layout, x, y);
            if (floor == own) {   // behind a wall of a castle's
                if (!inSight(layout, floor, x, y)) markHidden(e);
                continue;
            }
            if (shown(x, y) && !(far(e) && small(e)) && inSight(layout, floor, x, y)) things[floor].add(e);
            else mark(e);
        }
    }

    /** The things kept with the pieces of the player's own floor (the game's sprites that never move), those in rooms that can't be seen. */
    private static void hideOwnPieces(GlRenderer renderer, Layout layout, int own) throws Exception {
        for (int i = 0; i < renderer.chunks.size; i++) {
            WorldChunk chunk = renderer.chunks.get(i);
            if (!chunk.visible || chunk instanceof FloorsHook) continue;
            Array<Entity> list = (Array<Entity>) chunkEntities.get(chunk);
            for (int j = 0; list != null && j < list.size; j++) {
                Entity e = list.get(j);
                if (!inSight(layout, own, (int) e.x, (int) e.y)) markHidden(e);
            }
        }
    }

    /** Marks a thing behind a wall; its distance is worked out again at once when it comes into sight, as the game would only a third of a second later. */
    private static void markHidden(Entity e) {
        mark(e);
        if (markedTimer[markedCount - 1] != null) markedTimer[markedCount - 1] = 0f;
    }

    /** A thing too small to see from FAR_HEIGHT away unless it glows: an item, a particle, a little picture. */
    private static boolean small(Entity e) {
        if (glows(e) || e instanceof com.interrupt.dungeoneer.entities.Monster) return false;
        return e instanceof com.interrupt.dungeoneer.entities.Item || e instanceof com.interrupt.dungeoneer.entities.Particle
                || e.collision.x < 0.15f && e.collision.y < 0.15f;
    }

    /**
     * How far above or below the eye small things are left out unless they glow (a level of detail: a tuft of grass
     * three floors down is a pixel or two, dark and in fog, and there are thousands of them). By height, not by
     * floors: the eye's height is the same either side of a crossing, so nothing comes or goes as the player crosses
     * (counted in floors, the grass two floors up popped out at a crossing that made it three).
     */
    static float FAR_HEIGHT = 17.5f;
    /**
     * The same in a level of thin layers: two layers up or down (they are 2 apart). Nine layers each way were in reach
     * at 17.5, and the maze in layers, dressed and filled, ran at a third less with them all drawn. There the props of a
     * floor's pieces are left out past it too (farFloor).
     */
    static float FAR_HEIGHT_THIN = 4.5f;
    private static boolean thin;

    private static float farHeight() {
        return thin ? FAR_HEIGHT_THIN : FAR_HEIGHT;
    }

    /** Whether a floor's whole band is further above or below the eye than the far height. */
    private static boolean farFloor(Layout layout, int floor) {
        float low = layout.bandLow(floor), high = layout.bandHigh(floor);
        return eyeHeight > high + farHeight() || eyeHeight < low - farHeight();
    }

    /** The eye's height this frame. */
    private static float eyeHeight;

    private static boolean far(Entity e) {
        return Math.abs(e.z - eyeHeight) > farHeight();
    }

    private static boolean glows(Entity e) {
        return e.fullbrite || e instanceof com.interrupt.dungeoneer.entities.Light || e.getHaloMode() != Entity.HaloMode.NONE;
    }

    /** Marks a thing out of drawing distance for the rest of the frame, remembering what to put back. */
    private static void mark(Entity e) {
        if (markedCount == marked.length) {
            marked = java.util.Arrays.copyOf(marked, markedCount * 2);
            markedWas = java.util.Arrays.copyOf(markedWas, markedCount * 2);
            markedTimer = java.util.Arrays.copyOf(markedTimer, markedCount * 2);
        }
        marked[markedCount] = e;
        markedWas[markedCount] = e.outOfDrawDistance;
        markedTimer[markedCount] = e.drawUpdateTimer;
        markedCount++;
        e.outOfDrawDistance = true;
        e.drawUpdateTimer = NEVER;
    }

    private static void shift(DrawableMesh mesh, float dx, float dz) {
        mesh.x += dx;
        mesh.y += dz;
        mesh.update();
    }

    private static void findFields() throws Exception {
        usedDecals = field(GlRenderer.class, "usedDecals");
        meshesToRender = field(GlRenderer.class, "meshesToRender");
        decalsToRender = field(GlRenderer.class, "decalsToRender");
        stencilShadows = field(GlRenderer.class, "stencilShadows");
        stencilHaloColors = field(GlRenderer.class, "stencilHaloColors");
        chunkEntities = field(WorldChunk.class, "entities");
        chunkX = field(WorldChunk.class, "xOffset");
        chunkY = field(WorldChunk.class, "yOffset");
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
