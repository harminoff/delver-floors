package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.viewport.FillViewport;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Options;
import com.interrupt.dungeoneer.gfx.TextureAtlas;
import com.interrupt.dungeoneer.input.Actions;
import com.interrupt.dungeoneer.input.ControllerState;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.ui.UiSkin;

import java.util.ArrayList;
import java.util.List;

/**
 * The map key's page in a level of floors: one floor, as big as the game's page has room for, with the places that
 * matter marked once seen; and at the side a bar for each floor, darker for those been to. The wheel, the arrow keys, a
 * controller's pad or a click on a bar turn to another floor that has been seen. In thin layers the squares the player has
 * walked are washed in a colour of their own (FloorsWalked), and a ramp's or stair's mark has the number of the layer it
 * leads to beside it.
 *
 * It is laid out in the squares of the game's own page picture (352 by 240), from its top left.
 */
final class FloorsMapPage extends Overlay {
    private static final float PAGE_W = 352f, PAGE_H = 240f;
    /** The room for the map on the page, inside its letters and numbers. */
    private static final float MAP_X = 33f, MAP_Y = 35f, MAP_W = 203f, MAP_H = 177f;
    /** How wide the title's box is, inside its lines. */
    private static final float TITLE_W = 82f;
    /** The side panel, under the title's box; its bars, and what the marks mean. */
    private static final float SIDE_X = 250f, SIDE_Y = 63f, SIDE_W = 78f, SIDE_H = 151f;
    private static final float BARS_Y = 67f, BARS_H = 72f, BAR_X = 266f, BAR_W = 44f, KEY_Y = 150f, KEY_STEP = 13.5f;

    private static final Color INK = new Color(0.298f, 0.122f, 0.122f, 1f), PANEL = new Color(0.875f, 0.596f, 0.451f, 1f), PAPER = new Color(0.961f, 0.839f, 0.698f, 1f);
    private static final Color BEEN = new Color(0.55f, 0.3f, 0.3f, 1f), NOT_BEEN = new Color(0.8f, 0.52f, 0.39f, 1f);
    /** The map's colours on the paper, as the game tints it. */
    private static final Color MAP = new Color(1f, 0.6f, 0.6f, 0.6f), WALKED = new Color(0.8f, 0.2f, 0.08f, 0.7f);

    static final String[] NAMES = {"Stairs down", "Stairs up", "Hole", "Way out", "The orb", "Your pack", "Fire"};
    /** The marks, drawn here: # ink, o paper, . nothing. */
    private static final String[][] SHAPES = {
            {"###########", "#ooooooooo#", "#ooo###ooo#", "#ooo###ooo#", "#ooo###ooo#", "#o#######o#", "#oo#####oo#", "#ooo###ooo#", "#oooo#oooo#", "#ooooooooo#", "###########"},
            {"###########", "#ooooooooo#", "#oooo#oooo#", "#ooo###ooo#", "#oo#####oo#", "#o#######o#", "#ooo###ooo#", "#ooo###ooo#", "#ooo###ooo#", "#ooooooooo#", "###########"},
            {"...#####...", ".##ooooo##.", ".#oo###oo#.", "#oo#####oo#", "#o#######o#", "#o#######o#", "#o#######o#", "#oo#####oo#", ".#oo###oo#.", ".##ooooo##.", "...#####..."},
            {"...#####...", "..#ooooo#..", ".#ooo#ooo#.", ".#ooo#ooo#.", ".#ooo#ooo#.", ".#ooo#o#o#.", ".#ooo#ooo#.", ".#ooo#ooo#.", ".#ooo#ooo#.", ".#ooo#ooo#.", "###########"},
            {".....#.....", "....#o#....", "...#ooo#...", "..#ooooo#..", ".#oo###oo#.", "#oo#####oo#", ".#oo###oo#.", "..#ooooo#..", "...#ooo#...", "....#o#....", ".....#....."},
            {"....###....", "...#ooo#...", "..#######..", ".#ooooooo#.", "#ooooooooo#", "#oo#####oo#", "#oo#ooo#oo#", "#oo#####oo#", "#ooooooooo#", "#ooooooooo#", ".#########."},
            {".....#.....", "....##.....", "....#o#....", "...#oo##...", "..#oo#o#...", "..#o##oo#..", ".#oo#o#o#..", ".#o#ooo#o#.", ".#o#ooo#o#.", "..##ooo##..", "...#####..."}};
    private static TextureRegion[] icons;
    private static TextureRegion dot;

    /** How long it took to make the last one ready, for the dev server. */
    static float openMs;

    private final Layout layout;
    private final Level level;
    private final Player player;
    private final List<Integer> kinds;
    private boolean[] been;
    /** The floor shown, and the one the player is on. */
    private int shown, own;
    /** The part of the floor shown that has anything in it (FloorsMap.bounds). */
    private int[] part;
    private List<FloorsMap.Mark> marks;
    private int[] drops;
    private TextureRegion page, arrow;
    /** The floor shown, each of its parts (a storey's), the lowest first: drawn one over another. */
    private TextureRegion[] map;
    /** In thin layers, the layers under and over the one shown (null where there is none), drawn faint beneath it. */
    private TextureRegion[] faint = new TextureRegion[2];
    /** In thin layers, the squares walked on the layer shown, a dot a square; and the numbers by its marks. */
    private Texture walked;
    private final List<Label> numbers = new ArrayList<Label>();
    private float keyY = KEY_Y, keyStep = KEY_STEP;
    /** How strongly the layers under and over are drawn, against the layer shown's MAP.a. */
    static final float FAINT = 0.16f;
    /** Whether the orb has been seen and not taken. */
    private boolean orbKnown;
    private Group root;
    private Label title, floorName, turning;
    /** Whether there are other floors to turn to, and whether the words under the page are for a controller (turningWords). */
    private boolean others, padThen;
    private float up;

    FloorsMapPage(Layout layout, Game game) {
        this.layout = layout;
        level = game.level;
        player = game.player;
        kinds = kinds();
        pausesGame = true;
        showCursor = true;
    }

    int floor() {
        return shown;
    }

    // ------------------------------------------------------------------------------------------------- setting it up

    @Override
    public void onShow() {
        long began = System.nanoTime();
        renderer = GameManager.renderer;
        if (icons == null) makeIcons();
        own = layout.storeyOf(layout.floorAt(player.x, player.y));   // a page is a storey (Layout.withStoreys)
        been = FloorsMap.visited(level, layout);
        been[own] = true;
        Goal goal = Goal.now();
        if (goal != null) for (FloorsMap.Mark m : FloorsMap.marks(level, layout, player, layout.storeyOf(goal.orbFloor))) if (m.kind == FloorsMap.ORB) orbKnown = true;
        page = UiSkin.getSkin().getRegion("map-window");
        arrow = TextureAtlas.getCachedRegion(Entity.ArtType.item.toString()).getSprite(62);   // the game's own, as on its map

        ui = new Stage(new FillViewport(worldWidth(), worldHeight()));
        root = new Group();
        root.setSize(PAGE_W, PAGE_H);
        root.addActor(new Drawn());
        String style = Settings.PIT.equals(layout.kind) ? "The Pit" : Settings.MAZE.equals(layout.kind) ? "The Maze" : Settings.CASTLE.equals(layout.kind) ? "The Castle" : Settings.DUNGEON.equals(layout.kind) ? "The Dungeon" : Overworld.STYLE.equals(layout.kind) ? "The Wilds" : "The Tower";
        title = write(style, 0.8f, 289f, 38.5f, true, INK);
        floorName = write("", 0.6f, 289f, 50.5f, true, INK);
        if (layout.thin()) {   // one more to fit in: the squares walked
            keyY = 148f;
            keyStep = 11.6f;
        }
        int rows = kinds.size() + (layout.thin() ? 1 : 0);
        if (rows > 1) keyStep = Math.min(keyStep, (208f - keyY) / (rows - 1));   // all of them inside the panel
        if (layout.thin()) write("Walked", 0.55f, 267f, keyY + kinds.size() * keyStep, false, INK);
        for (int i = 0; i < kinds.size(); i++) write(name(kinds.get(i)), 0.55f, 267f, keyY + i * keyStep, false, INK);
        int floorsBeen = 0;
        for (boolean b : been) if (b) floorsBeen++;
        others = floorsBeen > 1;
        padThen = Pad.using();
        if (layout.thin() || others) turning = write(turningWords(), layout.thin() ? 0.55f : 0.6f, PAGE_W / 2f, PAGE_H + 7f, true, PAPER);
        ui.addActor(root);
        turnTo(own);

        Gdx.input.setInputProcessor(new Keys());
        Game.gamepadManager.controllerState.clearEvents();
        place();
        openMs = (System.nanoTime() - began) / 1e6f;
    }

    @Override
    public void onHide() {
        if (ui != null) ui.dispose();
        ui = null;
        if (walked != null) walked.dispose();
        walked = null;
    }

    /** Under the page: how to turn to another floor, and in thin layers what is drawn faint. */
    private String turningWords() {
        if (layout.thin()) return (!others ? "" : padThen ? "D-pad: layers.  " : "Wheel, arrows: layers.  ") + "Faint: above and below.  Number: where a way leads";
        return padThen ? "D-pad or stick: other floors" : "Mouse wheel or arrow keys: other floors";
    }

    private String name(int kind) {
        if (layout.thin()) {
            if (kind == FloorsMap.DOWN) return "Way down";
            if (kind == FloorsMap.UP) return "Way up";
        }
        if (Settings.PIT.equals(layout.kind)) {
            if (kind == FloorsMap.DOWN) return "Path down";
            if (kind == FloorsMap.UP) return "Path up";
        }
        return NAMES[kind];
    }

    /** The marks this kind of level can have. */
    private List<Integer> kinds() {
        List<Integer> out = new ArrayList<Integer>();
        Ways ways = Ways.now();
        boolean stairs = ways != null && ways.joined(0);
        if (stairs) {
            out.add(FloorsMap.DOWN);
            out.add(FloorsMap.UP);
        }
        if (layout.thin() || !Settings.PIT.equals(layout.kind) && layout.linkFloor.length > (stairs ? layout.storeys() - 1 : 0)) out.add(FloorsMap.HOLE);
        if (Goal.now() != null) {
            out.add(FloorsMap.EXIT);
            if (FloorsMap.orb(layout)) out.add(FloorsMap.ORB);
        }
        if (Overworld.STYLE.equals(layout.kind) && !OverworldDeath.fires(level).isEmpty()) out.add(FloorsMap.FIRE);
        if (OverworldDeath.lostHere(player) != null) out.add(FloorsMap.GRAVE);
        return out;
    }

    /** A line of writing, its middle at y from the top, and at x its middle or its start. */
    private Label write(String text, float size, float x, float y, boolean middle, Color colour) {
        Label label = new Label(text, UiSkin.getSkin());
        label.setFontScale(size(size));
        label.setColor(colour);
        label.setAlignment(middle ? Align.center : Align.left);
        label.setBounds(middle ? x - 200f : x, PAGE_H - y - 10f, 400f, 20f);
        root.addActor(label);
        return label;
    }

    private void turnTo(int floor) {
        shown = floor;
        part = FloorsMap.bounds(level, layout, floor);
        marks = FloorsMap.marks(level, layout, player, floor);
        drops = FloorsMap.drops(level, layout, floor);
        int bottom = layout.bottomOf(floor);
        map = new TextureRegion[bottom - layout.topOf(floor) + 1];
        for (int i = 0; i < map.length; i++) {
            int k = bottom - i;
            map[i] = new TextureRegion(renderer.mapTextureRegion.getTexture(), (layout.originX[k] + part[0]) * 4, (layout.originY[k] + part[1]) * 4, part[2] * 4, part[3] * 4);
        }
        for (int i = 0; i < 2; i++) {
            int k = floor + (i == 0 ? 1 : -1);
            faint[i] = layout.thin() && k >= 0 && k < layout.floors
                    ? new TextureRegion(renderer.mapTextureRegion.getTexture(), (layout.originX[k] + part[0]) * 4, (layout.originY[k] + part[1]) * 4, part[2] * 4, part[3] * 4) : null;
        }
        if (layout.thin()) {
            if (walked != null) walked.dispose();
            walked = walked(floor);
            for (Label l : numbers) l.remove();
            numbers.clear();
            Vector2 at = new Vector2();
            for (FloorsMap.Mark m : marks) {
                if (m.to < 0) continue;
                onPage(m.x, m.y, at);
                numbers.add(write(String.valueOf(m.to + 1), 0.45f, numberX(m, at.x) + numberWide(m) / 2f, at.y, true, INK));
            }
        }
        if (Settings.CASTLE.equals(layout.kind)) {   // each floor of the castle has a name of its own
            String name = CastlePlan.storeyOf(floor, layout.floors).name;
            title.setText(name);
            title.setFontScale(size(0.8f));
            if (title.getPrefWidth() > TITLE_W) title.setFontScale(size(0.55f));
            if (title.getPrefWidth() > TITLE_W && name.startsWith("The ")) title.setText(name.substring(4));
        }
        boolean up = Settings.CASTLE.equals(layout.kind);   // counted from the gate, on the ground
        floorName.setText((layout.thin() ? "Layer " : "Floor ") + (up ? layout.storeys() - floor : floor + 1) + " of " + layout.storeys());
    }

    /** Layer k's walked squares as a picture of the part shown, a white dot a square. */
    private Texture walked(int k) {
        Pixmap p = new Pixmap(part[2], part[3], Pixmap.Format.RGBA8888);
        for (int y = 0; y < part[3]; y++) {
            for (int x = 0; x < part[2]; x++) {
                if (FloorsWalked.at(level, layout.originX[k] + part[0] + x, layout.originY[k] + part[1] + y)) p.drawPixel(x, y, 0xffffffff);
            }
        }
        Texture t = new Texture(p);
        p.dispose();
        return t;
    }

    /** The box a mark's number stands in: how wide, and where it begins, beside the mark (on its left at the map's right edge). */
    private static float numberWide(FloorsMap.Mark m) {
        return m.to + 1 < 10 ? 5.5f : 8.5f;
    }

    private static float numberX(FloorsMap.Mark m, float x) {
        return x + 4.5f + numberWide(m) > MAP_X + MAP_W + 4f ? x - 4f - numberWide(m) : x + 4f;
    }

    /** Turns to the next floor down (1) or up (-1) that has been seen, if there is one. */
    private void turn(int by) {
        for (int k = shown + by; k >= 0 && k < layout.storeys(); k += by) {
            if (!been[k]) continue;
            turnTo(k);
            return;
        }
    }

    // ------------------------------------------------------------------------------------------------------ its size

    private static float scale() {
        return Math.min(Gdx.graphics.getWidth() / 400f, Gdx.graphics.getHeight() / 268f);
    }

    /** The size to write at: near the one wanted, but a whole number of the screen's dots to a dot of the font, and two or more (PadWindow.size). */
    private static float size(float wanted) {
        return Math.max(2, Math.round(wanted * scale())) / scale();
    }

    private static float worldWidth() {
        return Gdx.graphics.getWidth() / scale();
    }

    private static float worldHeight() {
        return Gdx.graphics.getHeight() / scale();
    }

    private void place() {
        ui.getViewport().setWorldSize(worldWidth(), worldHeight());
        ui.getViewport().update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
        root.setPosition((worldWidth() - PAGE_W) / 2f, (worldHeight() - PAGE_H) / 2f);
    }

    @Override
    public void resize(int width, int height) {
        if (ui != null) place();
    }

    // ------------------------------------------------------------------------------------------------------ each frame

    @Override
    public void tick(float delta) {
        if (!running) return;
        up += delta;
        ControllerState pad = Game.gamepadManager.controllerState;
        if (pad.dpadEvents.size > 0) {
            for (ControllerState.DPAD d : pad.dpadEvents) turn(d == ControllerState.DPAD.DOWN || d == ControllerState.DPAD.RIGHT ? 1 : -1);
            pad.clearEvents();
        } else if (pad.buttonEvents.size > 0 || pad.menuButtonEvents.size > 0) {
            OverlayManager.instance.pop();
            pad.clearEvents();
            pad.resetState();
        }
        // The game's own turn, which works out the stick and lets the D-pad's presses through, stands still under the map.
        Game.gamepadManager.menuMode = true;
        Game.gamepadManager.tick(delta);
        if (turning != null && Pad.using() != padThen) {
            padThen = Pad.using();
            turning.setText(turningWords());
        }
    }

    @Override
    protected void draw(float delta) {
        if (ui == null) return;
        root.getColor().a = Math.min(1f, up * 8f);
        super.draw(delta);
    }

    /** Where a local place of the floor shown is on the page, from its top left. */
    private void onPage(float lx, float ly, Vector2 to) {
        float s = mapScale();
        to.set(MAP_X + (MAP_W - part[2] * s) / 2f + (lx - part[0]) * s, MAP_Y + (MAP_H - part[3] * s) / 2f + (ly - part[1]) * s);
    }

    /** How big a square of the level is on the page. */
    private float mapScale() {
        return Math.min(6f, Math.min(MAP_W / part[2], MAP_H / part[3]));
    }

    private float barStep() {
        return Math.min(9f, BARS_H / layout.storeys());
    }

    /** Everything but the writing. */
    private final class Drawn extends Actor {
        private final Vector2 at = new Vector2();
        private Batch batch;
        private float alpha;

        @Override
        public void draw(Batch batch, float parentAlpha) {
            this.batch = batch;
            alpha = parentAlpha;
            colour(Color.BLACK, 0.5f);
            batch.draw(dot, -2000f, -2000f, 5000f, 5000f);
            colour(Color.WHITE, 1f);
            batch.draw(page, 0f, 0f, PAGE_W, PAGE_H);

            float s = mapScale();
            onPage(part[0], part[1], at);
            // The layers under and over, faint, so passages over and under the one shown show where they cross it.
            for (TextureRegion f : faint) {
                if (f == null) continue;
                colour(MAP, FAINT);
                batch.draw(f, at.x, PAGE_H - at.y - part[3] * s, part[2] * s, part[3] * s);
            }
            colour(MAP, MAP.a);
            for (TextureRegion m : map) batch.draw(m, at.x, PAGE_H - at.y - part[3] * s, part[2] * s, part[3] * s);
            if (walked != null) {
                onPage(part[0], part[1], at);
                colour(WALKED, WALKED.a);
                batch.draw(walked, at.x, PAGE_H - at.y - part[3] * s, part[2] * s, part[3] * s);
            }
            colour(INK, 0.45f);
            for (int i = 0; i < drops.length; i += 2) {
                onPage(drops[i], drops[i + 1], at);
                batch.draw(dot, at.x, PAGE_H - at.y - s, s, s);
            }
            for (FloorsMap.Mark m : marks) {
                onPage(m.x, m.y, at);
                if (m.to >= 0) {
                    float x = numberX(m, at.x), w = numberWide(m);
                    box(INK, x - 0.7f, at.y - 4f, w + 1.4f, 8f);
                    box(PAPER, x, at.y - 3.3f, w, 6.6f);
                }
                icon(m.kind, at.x, at.y, 9f);
            }
            if (shown == own) {
                float beat = (float) Math.sin(up * 6f), size = 14f * (1.1f + beat * 0.1f);
                int at0 = layout.floorAt(player.x, player.y);
                onPage(player.x - layout.originX[at0], player.y - layout.originY[at0], at);
                colour(Color.WHITE, 0.8f + beat * 0.2f);
                batch.draw(arrow, at.x - size / 2f, PAGE_H - at.y - size / 2f, size / 2f, size / 2f, size, size, 1f, 1f, player.rot * 57.29578f + 180f);
            }

            // The side: the floors, and what the marks mean.
            box(PANEL, SIDE_X, SIDE_Y, SIDE_W, SIDE_H);
            float step = barStep(), thick = Math.max(1.2f, step * 0.7f);
            Goal goal = Goal.now();
            for (int k = 0; k < layout.storeys(); k++) {
                float y = BARS_Y + k * step;
                if (k == shown) box(INK, BAR_X - 1.2f, y - 1.2f, BAR_W + 2.4f, thick + 2.4f);
                box(k == shown ? PAPER : been[k] ? BEEN : NOT_BEEN, BAR_X, y, BAR_W, thick);
                if (k == own) {
                    colour(Color.WHITE, 1f);
                    batch.draw(arrow, BAR_X - 14f, PAGE_H - y - thick / 2f - 6f, 6f, 6f, 12f, 12f, 1f, 1f, 270f);
                }
                if (orbKnown && layout.storeyOf(goal.orbFloor) == k) icon(FloorsMap.ORB, BAR_X + BAR_W + 8f, y + thick / 2f, 8f);
            }
            for (int i = 0; i < kinds.size(); i++) icon(kinds.get(i), 259f, keyY + i * keyStep, 10f);
            if (walked != null) {
                float y = keyY + kinds.size() * keyStep;
                box(INK, 254f, y - 4.5f, 10f, 9f);
                box(PAPER, 255f, y - 3.5f, 8f, 7f);
                colour(MAP, MAP.a);
                batch.draw(dot, 255f, PAGE_H - y - 3.5f, 8f, 7f);
                colour(WALKED, WALKED.a);
                batch.draw(dot, 255f, PAGE_H - y - 3.5f, 8f, 7f);
            }
            batch.setColor(Color.WHITE);
        }

        private void colour(Color c, float a) {
            batch.setColor(c.r, c.g, c.b, a * alpha);
        }

        private void box(Color c, float x, float y, float w, float h) {
            colour(c, 1f);
            batch.draw(dot, x, PAGE_H - y - h, w, h);
        }

        private void icon(int kind, float x, float y, float size) {
            colour(Color.WHITE, 1f);
            batch.draw(icons[kind], x - size / 2f, PAGE_H - y - size / 2f, size, size);
        }
    }

    private static void makeIcons() {
        icons = new TextureRegion[SHAPES.length];
        for (int i = 0; i < SHAPES.length; i++) {
            Pixmap p = new Pixmap(16, 16, Pixmap.Format.RGBA8888);
            for (int y = 0; y < 11; y++) {
                for (int x = 0; x < 11; x++) {
                    char c = SHAPES[i][y].charAt(x);
                    if (c != '.') p.drawPixel(x, y, Color.rgba8888(c == '#' ? INK : PAPER));
                }
            }
            icons[i] = new TextureRegion(new Texture(p), 0, 0, 11, 11);
            p.dispose();
        }
        Pixmap p = new Pixmap(2, 2, Pixmap.Format.RGBA8888);
        p.setColor(Color.WHITE);
        p.fill();
        dot = new TextureRegion(new Texture(p));
        p.dispose();
    }

    // ------------------------------------------------------------------------------------------------ keys and mouse

    private final class Keys extends InputAdapter {
        @Override
        public boolean keyDown(int key) {
            Integer mapKey = Actions.keyBindings.get(Actions.Action.MAP);
            if (key == Input.Keys.ESCAPE || mapKey != null && key == mapKey) OverlayManager.instance.pop();
            else if (key == Input.Keys.DOWN || key == Input.Keys.RIGHT || key == Input.Keys.PAGE_DOWN) turn(1);
            else if (key == Input.Keys.UP || key == Input.Keys.LEFT || key == Input.Keys.PAGE_UP) turn(-1);
            return false;
        }

        @Override
        public boolean scrolled(int by) {
            turn(by > 0 ? 1 : -1);
            return false;
        }

        @Override
        public boolean touchDown(int x, int y, int pointer, int button) {
            if (ui == null) return false;
            Vector2 at = root.stageToLocalCoordinates(ui.screenToStageCoordinates(new Vector2(x, y)));
            int k = (int) Math.floor((PAGE_H - at.y - BARS_Y) / barStep());
            if (button == 0 && at.x >= SIDE_X && at.x <= SIDE_X + SIDE_W && k >= 0 && k < layout.storeys()) {
                if (been[k]) turnTo(k);
                return false;
            }
            Actions.Action does = button == 0 ? Options.instance.mouseButton1Action : button == 1 ? Options.instance.mouseButton2Action : button == 2 ? Options.instance.mouseButton3Action : null;
            if (does == Actions.Action.MAP) OverlayManager.instance.pop();
            return false;
        }
    }

    /** For the dev server: presses the mouse on floor k's bar. */
    void clickBar(int k) {
        Vector2 at = ui.stageToScreenCoordinates(root.localToStageCoordinates(new Vector2(BAR_X + BAR_W / 2f, PAGE_H - BARS_Y - (k + 0.4f) * barStep())));
        Gdx.input.getInputProcessor().touchDown((int) at.x, (int) at.y, 0, 0);
    }
}
