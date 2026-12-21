package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ArrayMap;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.gfx.WorldChunk;
import com.interrupt.dungeoneer.gfx.shaders.ShaderInfo;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The cut at the slabs, and the drawing of the other floors, moved into place.
 *
 * The cut. Whatever shader the game draws walls, floors and ceilings with (the game's own, or Delver HD's) gets two
 * numbers, u_floorsLow and u_floorsHigh, and leaves out everything whose height is outside them. If the shader in
 * place doesn't have them yet, its text is taken, the cut added in memory, and it is built again; no shader file is
 * shipped or changed. A shader that already has them is left alone, whatever class it is: Delver HD wraps every world
 * shader in a class of its own, built from the same text, and keeps it so; with the cut in that text, both mods are
 * served by one shader and neither puts its own back. The two numbers are handed to the game's holder of the shader
 * (GlRenderer.worldShaderInfo) as values it sets each time it starts drawing with it, so no hook in the shader's own
 * class is needed.
 *
 * The other floors. The game draws the floor the player is in (its part of the map) as ever, but only between the
 * middles of its slabs (Layout.bandLow and bandHigh). Two hooks (FloorsHook: pieces of the map with nothing in them,
 * kept in the game's list) do the rest each frame. After the game has worked out which pieces of the map are in view
 * and before it draws any, the first marks every other floor's pieces as out of view (hideOtherFloors), so the game
 * doesn't draw them where they really are, off to the side. After the game has drawn the player's floor, the last
 * draws each other floor's pieces in view (drawOtherFloors), moved from its part of the map to the player's
 * (Layout.shiftX and shiftY) so that it sits above or below, between the middles of its own slabs. Each
 * floor's walls round the holes and the stairwells run past its slabs; cutting each floor at the same heights as its
 * neighbours leaves one slab between each pair, and one building seen through the holes.
 *
 * Water and lava are drawn by the game with shaders of their own, after the walls, in four rounds over the same
 * pieces. They get the same cut, and the last hook draws the other floors' water in each round (FloorsWater).
 */
final class FloorsProgram {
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
    /** For the dev server: the world shader's class, and how many times this run it was found new or built again. */
    static String shaderNow = "";
    static int shaderChanges, cutsAdded;

    static final String LOW = "u_floorsLow", HIGH = "u_floorsHigh";

    private static boolean failed, drawing, warnedNoCut;
    private static ShaderProgram seen;
    /** The raw text of the files the world's shader was last made from, if it was made from them; when they were written; when last looked at. */
    private static String fileVertex, fileFragment;
    private static long fileTimes, lookedAtFiles;
    private static float bandLow = Float.NaN, bandHigh = Float.NaN;
    private static FloorsHook first, last;
    private static Field xOffset, yOffset, bounds, position, locationsField, valuesField;
    private static final Matrix4 kept = new Matrix4(), shift = new Matrix4();
    private static final BoundingBox moved = new BoundingBox();
    private static final Vector3 movedMin = new Vector3(), movedMax = new Vector3();
    private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*(void)?\\s*\\)\\s*\\{");

    private FloorsProgram() {
    }

    /**
     * Called once a frame, before the game runs: makes sure the world's shader has the cut (the game rebuilds it on
     * some option changes; Delver HD wraps it in its own class), that the cut is set for this frame, and, in the
     * tower, that the hook is in the game's list of pieces.
     */
    static void watch() {
        ShaderInfo info = GlRenderer.worldShaderInfo;
        if (info == null || info.shader == null) return;
        ShaderProgram now = info.shader;
        if (now != seen) {
            if (!failed && now.isCompiled() && !hasCut(now)) {
                // Made from the shader files as they are (the game's, or a mod's such as Delver HD's)? Then changes to
                // the files are followed (followFiles), as the files' own mod would follow them if the cut weren't in.
                String[] files = fileTexts();
                boolean fromFiles = files != null && now.getVertexShaderSource().equals(withLights(files[0]))
                        && now.getFragmentShaderSource().equals(withLights(files[1]));
                ShaderProgram ours = withCut(now.getVertexShaderSource(), now.getFragmentShaderSource());
                if (ours != null) {
                    replace(info, now, ours);
                    now = ours;
                    cutsAdded++;
                    fileVertex = fromFiles ? files[0] : null;
                    fileFragment = fromFiles ? files[1] : null;
                }
            } else {
                rebind(info, now);   // built by someone else from a text with the cut: where its numbers are may differ
            }
            seen = now;
            changed(now);
        }
        long millis = System.currentTimeMillis();
        if (millis - lookedAtFiles >= 300) {
            lookedAtFiles = millis;
            followFiles(info);
        }
        FloorsWater.watch();
        if (!active) band(-1e9f, 1e9f);
        keepHook();
    }

    private static void changed(ShaderProgram now) {
        shaderChanges++;
        shaderNow = now.getClass().getName();
        bandLow = bandHigh = Float.NaN;
        Main.log("the world's shader is now " + shaderNow + (hasCut(now) ? ", with the cut" : ", without the cut")
                + " (change " + shaderChanges + ", cut added " + cutsAdded + " times)");
    }

    /** Puts a new shader in the holder, and wherever the game keeps the old one too, and lets the old one go. */
    private static void replace(ShaderInfo info, ShaderProgram old, ShaderProgram made) {
        rebind(info, made);
        if (GlRenderer.smoothLighting == old) GlRenderer.smoothLighting = made;
        old.dispose();
    }

    /**
     * A mod that lets players change its look as the game runs (the DelverHD app rewrites the numbers in its shader
     * files, and Delver HD then builds its shaders again) can't rebuild a world shader that has the cut in it: it
     * finds its shaders by their text, and the cut changed it. So when the world's shader files change, the shader is
     * built again here, from their new text, with the cut. A few times a second, as Delver HD looks.
     */
    private static void followFiles(ShaderInfo info) {
        if (fileVertex == null || fileFragment == null || failed || info.shader == null) return;
        long times = fileTimes();
        if (times == fileTimes) return;   // not written since last looked at (the text is read only when they are)
        fileTimes = times;
        String[] files = fileTexts();
        if (files == null || (files[0].equals(fileVertex) && files[1].equals(fileFragment))) return;
        fileVertex = files[0];
        fileFragment = files[1];   // a text that won't build is not tried again until the files change once more
        ShaderProgram made = withCut(withLights(files[0]), withLights(files[1]));
        if (made == null) {
            failed = false;   // the next change of the files may build
            Main.log("the world's shader files changed, but would not build with the cut; the shader is left as it was");
            return;
        }
        ShaderProgram old = info.shader;
        replace(info, old, made);
        cutsAdded++;
        seen = made;
        Main.log("the world's shader files changed: built again with the cut");
        changed(made);
    }

    /** The world shader's two files as the game would find them now (vertex, fragment); null if either isn't found. */
    private static FileHandle[] files() {
        try {
            FileHandle[] found = new FileHandle[2];
            String[] names = {"main.vert", "main.frag"};
            for (int i = 0; i < 2; i++) {
                FileHandle file = Game.modManager.findFile("shaders/" + GlRenderer.getShaderPrefix() + names[i]);
                if (file == null || !file.exists()) file = Game.modManager.findFile("shaders/" + names[i]);
                if (file == null || !file.exists()) return null;
                found[i] = file;
            }
            return found;
        } catch (Throwable unreadable) {
            return null;
        }
    }

    /** The two files' texts, raw (vertex, fragment); null if not found. */
    private static String[] fileTexts() {
        FileHandle[] found = files();
        if (found == null) return null;
        try {
            fileTimes = fileTimes(found);
            return new String[] {found[0].readString(), found[1].readString()};
        } catch (Throwable unreadable) {
            return null;
        }
    }

    /** When the two files were last written, as one number (0 for files inside the game's jar, which never change). */
    private static long fileTimes() {
        FileHandle[] found = files();
        return found == null ? -1 : fileTimes(found);
    }

    private static long fileTimes(FileHandle[] found) {
        return found[0].lastModified() * 31 + found[1].lastModified();
    }

    /** A shader file's text as the game builds it: with the number of moving lights filled in. */
    private static String withLights(String text) {
        return text.replace("{{MAX_DYNAMIC_LIGHTS}}", Integer.toString(GlRenderer.MAX_DYNAMIC_LIGHTS));
    }

    /** Whether a shader's text has the cut: ours, or one made from ours by another mod. */
    static boolean hasCut(ShaderProgram shader) {
        String fragment = shader.getFragmentShaderSource();
        return fragment != null && fragment.contains(LOW) && fragment.contains(HIGH);
    }

    /** A shader built from a shader's text with the cut added; null (said once) if that can't be done. */
    private static ShaderProgram withCut(String vertexText, String fragmentText) {
        ShaderProgram ours = cutShader(vertexText, fragmentText, "the world's shader");
        if (ours == null) failed = true;
        return ours;
    }

    /** A shader built from a shader's text with the cut added; null (said in the log) if that can't be done. what: its name, for the log. */
    static ShaderProgram cutShader(String vertexText, String fragmentText, String what) {
        String vertex = withHeight(vertexText);
        String fragment = withCut(fragmentText);
        if (vertex == null || fragment == null) {
            Main.log(what + " has no main() to add to; nothing is cut (another mod's shader?)");
            return null;
        }
        ShaderProgram ours = new ShaderProgram(vertex, fragment);
        if (!ours.isCompiled()) {
            Main.log(what + " would not build with the cut: " + ours.getLog());
            ours.dispose();
            return null;
        }
        return ours;
    }

    /** The vertex shader, also handing on each point's height. */
    static String withHeight(String vertex) {
        if (vertex == null) return null;
        Matcher main = MAIN.matcher(vertex);
        if (!main.find() || !vertex.contains("a_position")) return null;
        return vertex.substring(0, main.start()) + "varying float v_floorsHeight;\n" + main.group()
                + "\n  v_floorsHeight = a_position.y;\n" + vertex.substring(main.end());
    }

    /** The fragment shader, leaving out what is outside the heights asked for. */
    static String withCut(String fragment) {
        if (fragment == null) return null;
        Matcher main = MAIN.matcher(fragment);
        if (!main.find()) return null;
        return fragment.substring(0, main.start()) + "uniform float " + LOW + ";\nuniform float " + HIGH + ";\nvarying float v_floorsHeight;\n"
                + main.group() + "\n  if (v_floorsHeight < " + LOW + " || v_floorsHeight > " + HIGH + ") discard;\n" + fragment.substring(main.end());
    }

    /**
     * Gives the holder a shader, keeping the values the game had given it by name (each sheet's size, say): a shader
     * built from other text may number its values otherwise, and the holder remembers them by number.
     */
    @SuppressWarnings("unchecked")
    static void rebind(ShaderInfo info, ShaderProgram shader) {
        Map<String, Object> values = new LinkedHashMap<String, Object>();
        try {
            if (locationsField == null) {
                locationsField = ShaderInfo.class.getDeclaredField("attributeLocations");
                locationsField.setAccessible(true);
                valuesField = ShaderInfo.class.getDeclaredField("attributes");
                valuesField.setAccessible(true);
            }
            ArrayMap<String, Integer> locations = (ArrayMap<String, Integer>) locationsField.get(info);
            ArrayMap<Integer, Object> given = (ArrayMap<Integer, Object>) valuesField.get(info);
            for (int i = 0; i < locations.size; i++) {
                String name = locations.getKeyAt(i);
                Object value = given.get(locations.getValueAt(i));
                if (value != null && !LOW.equals(name) && !HIGH.equals(name)) values.put(name, value);
            }
            locations.clear();
            given.clear();
        } catch (Exception unknown) {
            Main.log("the world shader's holder is not as expected; its values are refilled as the game draws: " + unknown);
        }
        info.shader = shader;
        info.init();
        for (Map.Entry<String, Object> each : values.entrySet()) info.setAttribute(each.getKey(), each.getValue());
    }

    /** The heights the game draws the player's own floor with: between the middles of its slabs. */
    static void ownFloor(int floor) {
        own = floor;
        low = Layout.now.bandLow(floor);
        high = Layout.now.bandHigh(floor);
        band(active ? low : -1e9f, active ? high : 1e9f);
    }

    /** The player's own floor, as last set. */
    private static int own;

    /** The cut back to the player's own floor's slabs (after its static models, drawn with its storey's). */
    static void ownBand() {
        band(active ? low : -1e9f, active ? high : 1e9f);
    }

    /**
     * The cut for the game's static models (merged into the pieces of the map) of the player's own floor: its whole
     * storey's heights (Layout.withStoreys), so a pillar in a room that a floor and its upper part share stands whole. The
     * same as its own slabs where a storey is one floor.
     */
    static void storeyBandOfOwn() {
        if (active && Layout.now != null) band(Layout.now.storeyLow(own), Layout.now.storeyHigh(own));
    }

    /** The same for another floor's static models (ThingsSeen). */
    static void storeyBandOf(int floor) {
        band(Layout.now.storeyLow(floor), Layout.now.storeyHigh(floor));
    }

    /** The player's own floor's pieces with heights of their own (Layout.pieceBands) in view this frame, drawn by the last hook. */
    private static final Array<WorldChunk> ownWide = new Array<WorldChunk>(false, 8);
    /** The same pieces, drawn: their water is drawn by the last hook, then they are shown again (FloorsWater.draw). */
    static final Array<WorldChunk> ownWideWater = new Array<WorldChunk>(false, 8);
    /** Whether pieces with heights of their own are drawn so (a test can turn it off, /widebands). */
    static boolean drawWide = true;
    /** How many of them the last frame drew (for the dev server). */
    static int ownWideDrawn;

    /** The other floors' pieces drawn this frame, for whoever draws what stands on them (ThingsSeen). */
    static final Array<WorldChunk> drawnPieces = new Array<WorldChunk>(false, 32);

    /** Sets the cut to a floor's slabs, for whoever draws something of that floor with the world's shader (ThingsSeen). */
    static void bandOf(int floor) {
        band(Layout.now.bandLow(floor), Layout.now.bandHigh(floor));
    }

    /** Sets the cut to one piece's heights: its own if it has some (Layout.pieceBands), else its floor's slabs. */
    static void bandOfPiece(int floor, WorldChunk piece) throws Exception {
        fields();
        if (!drawWide) {
            bandOf(floor);
            return;
        }
        int x0 = xOffset.getInt(piece), y0 = yOffset.getInt(piece);
        band(Layout.now.bandLow(floor, x0, y0), Layout.now.bandHigh(floor, x0, y0));
    }

    /** Sets the cut: from now on, each time the game starts drawing with the world's shader, these heights are drawn. */
    private static void band(float from, float to) {
        FloorsWater.band(from, to);
        ShaderInfo info = GlRenderer.worldShaderInfo;
        if (info == null || info.shader == null || (from == bandLow && to == bandHigh)) return;
        bandLow = from;
        bandHigh = to;
        info.setAttribute(LOW, from);
        info.setAttribute(HIGH, to);
    }

    /**
     * Keeps the two hooks in the game's list of pieces in the tower (the game makes the list anew with each level):
     * the first at the eye, the last far off, as the game draws its pieces nearest first. Takes them out elsewhere.
     */
    private static void keepHook() {
        GlRenderer renderer = GameManager.renderer;
        if (renderer == null || renderer.camera == null) return;
        Array<WorldChunk> chunks = renderer.chunks;
        try {
            if (position == null) {
                position = WorldChunk.class.getDeclaredField("position");
                position.setAccessible(true);
            }
            if (first == null) {
                first = new FloorsHook(renderer, false);
                last = new FloorsHook(renderer, true);
            }
            if (!active || chunks == null) {
                if (chunks != null) {
                    chunks.removeValue(first, true);
                    chunks.removeValue(last, true);
                }
                return;
            }
            ((Vector3) position.get(first)).set(renderer.camera.position);
            ((Vector3) position.get(last)).set(renderer.camera.position).add(1e6f, 0f, 0f);
            int at = chunks.indexOf(first, true);
            if (at != 0) {
                if (at > 0) chunks.removeIndex(at);
                chunks.insert(0, first);
            }
            if (!chunks.contains(last, true)) chunks.add(last);
        } catch (Exception problem) {
            active = false;
            Main.log("the hooks for drawing the other floors could not go in: " + problem);
        }
    }

    /**
     * Marks the other floors' pieces as out of view, so the game doesn't draw them where they really are, off to the
     * side. Called by the first hook, after the game has worked out which pieces are in view, before it draws any.
     */
    static void hideOtherFloors() {
        if (!active) return;
        try {
            GlRenderer renderer = GameManager.renderer;
            Game game = Game.instance;
            Layout layout = Layout.now;
            if (layout == null || game == null || game.player == null || renderer == null || renderer.chunks == null) return;
            fields();
            int own = Coop.viewFloor(layout, game.player);
            if (renderer.camera != null) CastleSight.look(layout, game.level, game.player, own, renderer.camera.position.x, renderer.camera.position.z);
            ownWide.clear();
            ownWideWater.clear();
            ShaderInfo info = GlRenderer.worldShaderInfo;
            boolean wide = drawWide && layout.pieceBands.length > 0 && info != null && info.shader != null && hasCut(info.shader);
            for (int i = 0; i < renderer.chunks.size; i++) {
                WorldChunk chunk = renderer.chunks.get(i);
                if (chunk instanceof FloorsHook) continue;
                if (floorOf(chunk, layout) != own || CastleSight.hidden(layout, own, xOffset.getInt(chunk), yOffset.getInt(chunk))) chunk.visible = false;
                else if (wide && chunk.visible && layout.pieceBand(own, xOffset.getInt(chunk) + 0.5f, yOffset.getInt(chunk) + 0.5f) >= 0) {
                    // A piece of the player's own floor drawn between heights of its own (a room reaching into the
                    // floor below or above): the last hook draws it, with its own cut.
                    chunk.visible = false;
                    ownWide.add(chunk);
                }
            }
        } catch (Throwable problem) {
            active = false;
            Main.log("hiding the other floors failed, so they are no longer drawn: " + problem);
            Main.trace(problem);
        }
    }

    private static void fields() throws Exception {
        if (xOffset != null) return;
        xOffset = WorldChunk.class.getDeclaredField("xOffset");
        xOffset.setAccessible(true);
        yOffset = WorldChunk.class.getDeclaredField("yOffset");
        yOffset.setAccessible(true);
        bounds = WorldChunk.class.getDeclaredField("bounds");
        bounds.setAccessible(true);
    }

    /** Which floor a piece of the map belongs to. */
    private static int floorOf(WorldChunk chunk, Layout layout) throws Exception {
        return layout.floorAt(xOffset.getInt(chunk) + 0.5f, yOffset.getInt(chunk) + 0.5f);
    }

    /** Which floor a piece of the map belongs to, for whoever draws more of the pieces in drawnPieces (FloorsWater). */
    static int floorOfPiece(WorldChunk chunk, Layout layout) throws Exception {
        fields();
        return floorOf(chunk, layout);
    }

    /**
     * Every other floor's pieces that are in view, moved into place and cut at their slabs. Called by the last hook,
     * after the game has drawn the pieces of the player's floor.
     */
    static void drawOtherFloors() {
        if (!active || drawing) return;
        try {
            drawOtherFloorsNow();
        } catch (Throwable problem) {
            active = false;
            Main.log("drawing the other floors failed, so they are no longer drawn: " + problem);
            Main.trace(problem);
        }
    }

    private static void drawOtherFloorsNow() throws Exception {
        Game game = Game.instance;
        GlRenderer renderer = GameManager.renderer;
        Layout layout = Layout.now;
        if (layout == null || game == null || game.player == null || renderer == null || renderer.chunks == null || renderer.camera == null) return;
        fields();
        ShaderInfo info = GlRenderer.worldShaderInfo;
        boolean cut = info != null && info.shader != null && hasCut(info.shader);
        if (!cut && !warnedNoCut) {
            warnedNoCut = true;
            Main.log("the world's shader has no cut, so the other floors are not drawn (they would show whole)");
        }
        int own = Coop.viewFloor(layout, game.player);
        long began = System.nanoTime();
        Matrix4 combined = renderer.camera.combined;
        kept.set(combined);
        drawing = true;
        int pieces = 0;
        boolean[] drawn = new boolean[layout.floors];
        drawnPieces.clear();
        try {
            // The player's own floor's pieces with heights of their own, where they are, each with its own cut. They
            // stay out of the game's rounds of water that follow the walls, which would cut their water at the floor's
            // own slabs (a sinkhole's pool, below them, was not drawn): the last hook draws it (FloorsWater.draw).
            for (int i = 0; i < ownWide.size; i++) {
                WorldChunk chunk = ownWide.get(i);
                int x0 = xOffset.getInt(chunk), y0 = yOffset.getInt(chunk);
                band(layout.bandLow(own, x0, y0), layout.bandHigh(own, x0, y0));
                chunk.render();
                ownWideWater.add(chunk);
            }
            ownWideDrawn = ownWide.size;
            ownWide.clear();
            band(low, high);
            for (int i = 0; i < renderer.chunks.size; i++) {
                WorldChunk chunk = renderer.chunks.get(i);
                if (chunk instanceof FloorsHook) continue;
                int floor = floorOf(chunk, layout);
                if (floor == own) continue;
                chunk.visible = false;   // where it really is, off to the side: the game is not to draw it (the first hook saw to that)
                if (!cut || !drawOther || Math.abs(floor - own) > reach) continue;
                // On a level with links (a generated dungeon), only the pieces near the link that leads this way.
                if (!layout.mayShow(floor, own, xOffset.getInt(chunk), yOffset.getInt(chunk), 17)) continue;
                // In view? Its box, moved into place and cut at its slabs (the map's y is the shader's z).
                float dx = layout.shiftX(floor, own), dz = layout.shiftY(floor, own);
                BoundingBox box = (BoundingBox) bounds.get(chunk);
                int x0 = xOffset.getInt(chunk), y0 = yOffset.getInt(chunk);
                float lowest = drawWide ? layout.bandLow(floor, x0, y0) : layout.bandLow(floor), highest = drawWide ? layout.bandHigh(floor, x0, y0) : layout.bandHigh(floor);
                float bottom = Math.max(box.min.y, lowest), top = Math.min(box.max.y, highest);
                if (bottom > top) continue;
                moved.set(movedMin.set(box.min.x + dx, bottom, box.min.z + dz), movedMax.set(box.max.x + dx, top, box.max.z + dz));
                if (!renderer.camera.frustum.boundsInFrustum(moved)) continue;
                moveTo(floor, own, layout, combined);
                band(lowest, highest);
                ThingsLights.use(floor, own, layout, kept, renderer.camera);
                chunk.render();
                drawnPieces.add(chunk);
                pieces++;
                drawn[floor] = true;
            }
            // Everything else of the other floors (monsters, items, sprites, the game's static models), on the pieces
            // just drawn. It moves the eye for each floor itself, and it marks every other floor's things so that the
            // game doesn't draw them where they really are, so it is called whether or not a floor has a piece in view.
            combined.set(kept);
            ThingsLights.putBack();
            ThingsSeen.draw(renderer, layout, own);
        } finally {
            combined.set(kept);
            ThingsLights.putBack();
            band(low, high);
            drawing = false;
        }
        StringBuilder floors = new StringBuilder();
        for (int k = 0; k < drawn.length; k++) if (drawn[k]) floors.append(Layout.name(k));
        otherPieces = pieces;
        otherFloors = floors.toString();
        otherMillis = (System.nanoTime() - began) / 1e6f;
    }

    /** The view moved so that floor's part of the map is drawn above or below the player's, and the cut set to its slabs. */
    private static void moveTo(int floor, int own, Layout layout, Matrix4 combined) {
        // A floor further east in the map is lower down, so seen from the player's floor it is drawn that far west.
        combined.set(kept).mul(shift.setToTranslation(layout.shiftX(floor, own), 0f, layout.shiftY(floor, own)));
        band(layout.bandLow(floor), layout.bandHigh(floor));
    }
}
