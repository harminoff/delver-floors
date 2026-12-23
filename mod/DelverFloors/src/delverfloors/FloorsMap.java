package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.spells.FillMap;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Options;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.overlays.MapOverlay;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.tiles.Tile;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The player's map in a level of floors. The game draws one map of the whole level, which here is every floor side by
 * side: each would be a small part of the page, and the corner map and the map-filling spell would show other floors.
 * A floor here is a storey (Layout.withStoreys): a floor and its upper part are one page, the upper part's squares (a
 * crossing's deck) drawn over the lower part's.
 *
 *   - the map key's page (the game's MapOverlay) is swapped for one that shows a floor at a time (FloorsMapPage);
 *   - the corner map is given a picture of the player's own floor only (Corner);
 *   - the list in which the game is told of squares newly seen turns away other floors' (Seen).
 *
 * The drawing of the squares is still the game's: both maps are cut from the picture it makes.
 */
final class FloorsMap {
    private FloorsMap() {
    }

    private static Level level;
    private static Corner corner;
    private static Field mapField;
    private static boolean noCorner;

    /** Called each frame in a level of floors, before the game's turn. */
    static void everyFrame(Game game) {
        Layout layout = Layout.now;
        GlRenderer renderer = GameManager.renderer;
        if (layout == null || renderer == null || game.level == null) return;
        if (game.level != level) {
            level = game.level;
            if (corner != null) corner.dispose();
            corner = null;
        }
        if (!(level.dirtyMapTiles instanceof Seen)) {
            Seen seen = new Seen(level);
            seen.addAll(level.dirtyMapTiles);
            level.dirtyMapTiles = seen;
        }
        FloorsWalked.everyFrame(level, layout, game.player);
        Overlay up = OverlayManager.instance == null ? null : OverlayManager.instance.current();
        if (up != null && up.getClass() == MapOverlay.class && renderer.mapTextureRegion != null) OverlayManager.instance.replaceCurrent(new FloorsMapPage(layout, game));
        if (!noCorner && renderer.mapTextureRegion != null) {
            try {
                corner(renderer, layout, game.player);
            } catch (Exception unknown) {
                noCorner = true;
                Main.log("the corner map can't be kept to one floor: " + unknown);
            }
        }
    }

    // ------------------------------------------------------------------------------------------- squares newly seen

    /** The game's list of squares to put on the map. */
    private static final class Seen extends Array<Vector2> {
        private final Level of;
        /** Whether the game has drawn its map again since the corner map was last made. */
        boolean drawn = true;
        int turnedAway, shared;

        Seen(Level of) {
            this.of = of;
        }

        /** While the whole map is drawn (mapIsDirty) every floor's seen squares are told; after that, only the player's storey can be seen. */
        @Override
        public void add(Vector2 at) {
            Layout layout = Layout.now;
            Player player = Game.instance == null ? null : Game.instance.player;
            if (!of.mapIsDirty && layout != null && player != null && of == Game.instance.level
                    && layout.storeyOf(layout.floorAt(at.x, at.y)) != layout.storeyOf(layout.floorAt(player.x, player.y))) {
                Tile t = of.getTileOrNull((int) at.x, (int) at.y);
                if (t != null) t.seen = false;
                turnedAway++;
                return;
            }
            super.add(at);
            if (layout != null && layout.thin() && !of.mapIsDirty) shareSeen(layout, at);
        }

        /**
         * In thin layers a tall space (a room, a well, a ramp) is cut into a part on each layer it reaches, all at the
         * same local place: seen on one, it is seen on each (the same floor and ceiling there), as the player sees it whole.
         */
        private void shareSeen(Layout layout, Vector2 at) {
            for (int[] q : shares(of, layout, (int) at.x, (int) at.y)) {
                Tile t = of.getTileOrNull(q[0], q[1]);
                if (t.seen) continue;
                t.seen = true;
                shared++;
                super.add(new Vector2(q[0], q[1]));
            }
        }

        @Override
        public void clear() {
            super.clear();
            drawn = true;
        }
    }

    /** In thin layers, the squares of other layers' parts that are the same open space as one of the level's: x, y each. */
    static List<int[]> shares(Level level, Layout layout, int x, int y) {
        List<int[]> out = new ArrayList<int[]>(2);
        int k = layout.floorAt(x, y);
        Tile here = level.getTileOrNull(x, y);
        if (k < 0 || !open(here)) return out;
        for (int by = -1; by <= 1; by += 2) {
            for (int q = k + by; q >= 0 && q < layout.floors; q += by) {
                int qx = (int) (x + layout.shiftX(k, q)), qy = (int) (y + layout.shiftY(k, q));
                Tile t = level.getTileOrNull(qx, qy);
                if (!open(t) || t.floorHeight != here.floorHeight || t.ceilHeight != here.ceilHeight) break;
                out.add(new int[] {qx, qy});
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------- the corner map

    private static void corner(GlRenderer renderer, Layout layout, Player player) throws Exception {
        int own = layout.floorAt(player.x, player.y);
        Seen seen = (Seen) level.dirtyMapTiles;
        if (corner == null || corner.floor != own || seen.drawn) {
            if (mapField == null) {
                mapField = GlRenderer.class.getDeclaredField("map");
                mapField.setAccessible(true);
            }
            Pixmap whole = (Pixmap) mapField.get(renderer);
            if (whole == null) return;
            if (corner == null || corner.floor != own) {
                if (corner != null) corner.dispose();
                corner = new Corner(layout, own);
            }
            corner.draw(whole);
            seen.drawn = false;
        }
        renderer.miniMap = corner;
    }

    /**
     * One floor's picture (its storey's: each of its parts, the lowest first), with a clear edge all round that goes on
     * for ever. The game places its corner map by parts of its own whole picture, round where the player is; those are
     * turned here into parts of this one.
     */
    private static final class Corner extends TextureRegion {
        private static final int EDGE = 2;
        final int floor;
        private final int x, y, wide, deep;
        /** Where in the game's whole picture each part of the storey is, the lowest first: x, y, x, y... */
        private final int[] parts;
        private final Pixmap picture;

        Corner(Layout layout, int floor) {
            this.floor = floor;
            int s = layout.storeyOf(floor), bottom = layout.bottomOf(s);
            parts = new int[2 * (bottom - layout.topOf(s) + 1)];
            for (int i = 0; 2 * i < parts.length; i++) {
                parts[2 * i] = layout.originX[bottom - i] * 4;
                parts[2 * i + 1] = layout.originY[bottom - i] * 4;
            }
            x = layout.originX[floor] * 4;
            y = layout.originY[floor] * 4;
            wide = layout.width[floor] * 4;
            deep = layout.depth[floor] * 4;
            picture = new Pixmap(power(wide + 2 * EDGE), power(deep + 2 * EDGE), Pixmap.Format.RGBA8888);
            Texture t = new Texture(picture);
            t.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge);
            setTexture(t);
        }

        private static int power(int least) {
            int p = 1;
            while (p < least) p *= 2;
            return p;
        }

        void draw(Pixmap whole) {
            for (int i = 0; 2 * i < parts.length; i++) {
                picture.setBlending(i == 0 ? Pixmap.Blending.None : Pixmap.Blending.SourceOver);
                picture.drawPixmap(whole, EDGE, EDGE, parts[2 * i], parts[2 * i + 1], wide, deep);
            }
            picture.setBlending(Pixmap.Blending.None);
            getTexture().draw(picture, 0, 0);
        }

        @Override
        public void setRegion(float u, float v, float u2, float v2) {
            TextureRegion game = GameManager.renderer.mapTextureRegion;
            if (game == null || getTexture() == null) return;
            float w = game.getTexture().getWidth(), h = game.getTexture().getHeight();
            super.setRegion((u * w - x + EDGE) / picture.getWidth(), (v * h - y + EDGE) / picture.getHeight(),
                    (u2 * w - x + EDGE) / picture.getWidth(), (v2 * h - y + EDGE) / picture.getHeight());
        }

        void dispose() {
            getTexture().dispose();
            picture.dispose();
        }
    }

    // --------------------------------------------------------------------------------------------- what is on a floor

    static final int DOWN = 0, UP = 1, HOLE = 2, EXIT = 3, ORB = 4, GRAVE = 5, FIRE = 6;

    /** A place marked on a floor's page, at a local place. */
    static final class Mark {
        final int kind;
        final float x, y;
        /** The storey it leads to, where the page says so (thin layers' ramps and stairs); -1 for none. */
        final int to;

        Mark(int kind, float x, float y) {
            this(kind, x, y, -1);
        }

        Mark(int kind, float x, float y, int to) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.to = to;
        }
    }

    static boolean open(Tile t) {
        return t != null && t != Tile.solidWall && !t.IsSolid() && !t.floorAndCeilingAreSameHeight();
    }

    /** Which storeys have a square the player has seen. */
    static boolean[] visited(Level level, Layout layout) {
        boolean[] been = new boolean[layout.storeys()];
        for (int k = 0; k < layout.floors; k++) {
            int s = layout.storeyOf(k);
            for (int y = 0; y < layout.depth[k] && !been[s]; y++) {
                for (int x = 0; x < layout.width[k] && !been[s]; x++) {
                    Tile t = level.getTileOrNull(layout.originX[k] + x, layout.originY[k] + y);
                    been[s] = open(t) && t.seen;
                }
            }
        }
        return been;
    }

    /** The smallest rectangle of local squares with all of a storey's open squares in it: x, y, width, depth. */
    static int[] bounds(Level level, Layout layout, int s) {
        int k = layout.bottomOf(s);
        int x0 = layout.width[k], y0 = layout.depth[k], x1 = -1, y1 = -1;
        for (int q = layout.topOf(s); q <= k; q++) {
            for (int y = 0; y < layout.depth[q]; y++) {
                for (int x = 0; x < layout.width[q]; x++) {
                    if (!open(level.getTileOrNull(layout.originX[q] + x, layout.originY[q] + y))) continue;
                    x0 = Math.min(x0, x);
                    x1 = Math.max(x1, x);
                    y0 = Math.min(y0, y);
                    y1 = Math.max(y1, y);
                }
            }
        }
        if (x1 < 0) return new int[] {0, 0, layout.width[k], layout.depth[k]};
        x0 = Math.max(0, x0 - 1);
        y0 = Math.max(0, y0 - 1);
        x1 = Math.min(layout.width[k] - 1, x1 + 1);
        y1 = Math.min(layout.depth[k] - 1, y1 + 1);
        return new int[] {x0, y0, x1 - x0 + 1, y1 - y0 + 1};
    }

    /** Whether the player has seen any open square of a local rectangle, or of the squares round it, in a storey's parts. */
    private static boolean seen(Level level, Layout layout, int s, int x, int y, int w, int d) {
        for (int k = layout.topOf(s); k <= layout.bottomOf(s); k++) {
            for (int qy = Math.max(0, y - 1); qy <= Math.min(layout.depth[k] - 1, y + d); qy++) {
                for (int qx = Math.max(0, x - 1); qx <= Math.min(layout.width[k] - 1, x + w); qx++) {
                    Tile t = level.getTileOrNull(layout.originX[k] + qx, layout.originY[k] + qy);
                    if (open(t) && t.seen) return true;
                }
            }
        }
        return false;
    }

    /** The local squares of storey s that the player has seen and would fall through to the next one: x, y, x, y... */
    static int[] drops(Level level, Layout layout, int s) {
        com.badlogic.gdx.utils.IntArray out = new com.badlogic.gdx.utils.IntArray();
        Ways ways = Ways.now();
        float[] at = new float[2];
        boolean stairs = !Settings.PIT.equals(layout.kind) && ways != null && ways.end(s, true, at);
        for (int i = 0; i < layout.linkFloor.length; i++) {
            int x = layout.linkX[i], y = layout.linkY[i], w = layout.linkW[i], d = layout.linkD[i], k = layout.linkFloor[i];
            if (layout.storeyOf(k) != s || stairs && at[0] >= x && at[0] <= x + w && at[1] >= y && at[1] <= y + d) continue;
            for (int qy = y; qy < y + d; qy++) {
                for (int qx = x; qx < x + w; qx++) {
                    Tile t = level.getTileOrNull(layout.originX[k] + qx, layout.originY[k] + qy);
                    if (open(t) && t.seen && t.getMaxFloorHeight() < layout.cross[k]) out.addAll(qx, qy);
                }
            }
        }
        // Thin layers: holes and wells, where the floor is below the crossing to the layer under.
        if (layout.thin() && ways != null && s < layout.floors - 1) {
            int[] cand = ways.dropSquares(s);
            for (int i = 0; i < cand.length; i += 2) {
                Tile t = level.getTileOrNull(layout.originX[s] + cand[i], layout.originY[s] + cand[i + 1]);
                if (open(t) && t.seen && t.getMaxFloorHeight() < layout.cross[s]) out.addAll(cand[i], cand[i + 1]);
            }
        }
        return out.toArray();
    }

    /** Whether the level has an orb: the story's castle has its lord in that place. */
    static boolean orb(Layout layout) {
        return layout.settings == null || !layout.settings.dead;
    }

    /** The places to mark on storey s's page: only those the player has seen. */
    static List<Mark> marks(Level level, Layout layout, Player player, int s) {
        List<Mark> out = new ArrayList<Mark>();
        Ways ways = Ways.now();
        float[] at = new float[2];
        int k = s;   // a storey, as Ways and seen take it
        if (ways != null) {
            if (ways.end(k, true, at) && seen(level, layout, k, (int) at[0], (int) at[1], 1, 1)) out.add(new Mark(DOWN, at[0], at[1]));
            if (k > 0 && ways.end(k - 1, false, at) && seen(level, layout, k, (int) at[0], (int) at[1], 1, 1)) out.add(new Mark(UP, at[0], at[1]));
        }
        // The links that aren't a way walked: holes to drop through. The pit's one link is its whole shaft, which is plain to see.
        if (!Settings.PIT.equals(layout.kind)) {
            boolean stairs = ways != null && ways.end(k, true, at);
            for (int i = 0; i < layout.linkFloor.length; i++) {
                int x = layout.linkX[i], y = layout.linkY[i], w = layout.linkW[i], d = layout.linkD[i];
                if (layout.storeyOf(layout.linkFloor[i]) != k || stairs && at[0] >= x && at[0] <= x + w && at[1] >= y && at[1] <= y + d) continue;
                if (seen(level, layout, k, x, y, w, d)) out.add(new Mark(HOLE, x + w / 2f, y + d / 2f));
            }
        }
        // Thin layers: the ramps' and galleries' ends (down at the top, up at the foot), the holes and the wells.
        if (layout.thin() && ways != null)
            for (float[] m : ways.layerMarks(k)) if (seen(level, layout, k, (int) m[1], (int) m[2], 1, 1)) out.add(new Mark((int) m[0], m[1], m[2], (int) m[3]));
        Goal goal = Goal.now();
        if (goal != null) {
            if (layout.storeyOf(goal.exitFloor) == k && goal.exitX >= 0 && seen(level, layout, k, goal.standX, goal.standY, 1, 1)) out.add(new Mark(EXIT, goal.exitX + 0.5f, goal.exitY + 0.5f));
            if (orb(layout) && layout.storeyOf(goal.orbFloor) == k && goal.orbX >= 0 && !player.isHoldingOrb && seen(level, layout, k, goal.orbX, goal.orbY, 1, 1)) out.add(new Mark(ORB, goal.orbX + 0.5f, goal.orbY + 0.5f));
        }
        // An Adventure's fires, and what the player left where they fell (OverworldDeath): they have been there, seen or not.
        if (Overworld.STYLE.equals(layout.kind))
            for (OverworldDeath.Fire f : OverworldDeath.fires(level)) if (seen(level, layout, k, (int) f.x, (int) f.y, 1, 1)) out.add(new Mark(FIRE, f.x, f.y));
        OverworldDeath.Lost lost = OverworldDeath.lostHere(player);
        if (lost != null) {
            int on = layout.floorAt(lost.x, lost.y);
            if (on >= 0 && layout.storeyOf(on) == k) out.add(new Mark(GRAVE, lost.x - layout.originX[on], lost.y - layout.originY[on]));
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------ for the tests

    static String dev(Game game, Map<String, String> ask) throws Exception {
        Layout layout = Layout.now;
        if (ask.containsKey("ui")) Options.instance.hideUI = !"1".equals(ask.get("ui"));
        Overlay up = OverlayManager.instance.current();
        if (ask.containsKey("open") && up == null) OverlayManager.instance.push(new MapOverlay());   // as the map key does
        if (ask.containsKey("shut") && up != null) OverlayManager.instance.clear();
        if (ask.containsKey("reveal")) new FillMap().doCast(game.player, null, null);
        if (ask.containsKey("key")) Gdx.input.getInputProcessor().keyDown(Integer.parseInt(ask.get("key")));
        if (ask.containsKey("wheel")) Gdx.input.getInputProcessor().scrolled(Integer.parseInt(ask.get("wheel")));
        up = OverlayManager.instance.current();
        FloorsMapPage page = up instanceof FloorsMapPage ? (FloorsMapPage) up : null;
        if (page != null && ask.containsKey("click")) page.clickBar(Integer.parseInt(ask.get("click")));
        // Squares that are one and the same on two floors would be seen on both.
        Map<Tile, Integer> owner = new java.util.IdentityHashMap<Tile, Integer>();
        int shared = 0;
        int[] squares = new int[layout.floors], walked = new int[layout.floors];
        for (int k = 0; k < layout.floors; k++) {
            for (int y = 0; y < layout.depth[k]; y++) {
                for (int x = 0; x < layout.width[k]; x++) {
                    Tile t = game.level.getTileOrNull(layout.originX[k] + x, layout.originY[k] + y);
                    if (t == null) continue;
                    Integer other = owner.put(t, k);
                    if (other != null && other != k) shared++;
                    if (open(t) && t.seen) squares[k]++;
                    if (open(t) && FloorsWalked.at(game.level, layout.originX[k] + x, layout.originY[k] + y)) walked[k]++;
                }
            }
        }
        StringBuilder out = new StringBuilder("{\"up\":" + DevServer.quote(up == null ? "" : up.getClass().getSimpleName()) + ",\"page\":" + (page == null ? -1 : page.floor())
                + ",\"own\":" + layout.storeyOf(layout.floorAt(game.player.x, game.player.y)) + ",\"corner\":" + (corner == null ? -1 : corner.floor) + ",\"cornerUsed\":" + (GameManager.renderer.miniMap == corner)
                + ",\"shared\":" + shared + ",\"turnedAway\":" + (game.level.dirtyMapTiles instanceof Seen ? ((Seen) game.level.dirtyMapTiles).turnedAway : -1)
                + ",\"seenShared\":" + (game.level.dirtyMapTiles instanceof Seen ? ((Seen) game.level.dirtyMapTiles).shared : -1)
                + String.format(Locale.ROOT, ",\"openMs\":%.1f", FloorsMapPage.openMs) + ",\"seen\":" + java.util.Arrays.toString(squares) + ",\"walked\":" + java.util.Arrays.toString(walked) + ",\"marks\":[");
        for (int k = 0; k < layout.storeys(); k++) {
            StringBuilder row = new StringBuilder();
            for (Mark m : marks(game.level, layout, game.player, k)) row.append(String.format(Locale.ROOT, "%s%s %.1f,%.1f%s", row.length() > 0 ? "; " : "", FloorsMapPage.NAMES[m.kind], m.x, m.y, m.to < 0 ? "" : " to " + (m.to + 1)));
            out.append(k > 0 ? "," : "").append(DevServer.quote(row.toString()));
        }
        return out.append("]}").toString();
    }
}
