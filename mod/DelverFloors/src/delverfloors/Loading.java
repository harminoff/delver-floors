package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.interrupt.dungeoneer.Art;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.ui.UiSkin;
import org.lwjgl.opengl.Display;

/**
 * The picture shown while a level of floors is made: what it is, what is being done, and a bar of how much is done.
 * Making a level keeps the game from drawing, so the work says how far it has got (at), and a new picture is put on the
 * screen from inside it, a few times a second, which also keeps the window answering. Each part of the work has its share
 * of the bar, from how long it takes; within a part the bar follows what is really done. A picture that can't be drawn
 * is never allowed to stop the level being made.
 */
final class Loading {
    /** DELVERFLOORS_LOADSHOTS=1: for the tests, every picture is saved too (load-1.png...). */
    static final boolean KEEP = "1".equals(System.getenv("DELVERFLOORS_LOADSHOTS"));
    /** The least time between two pictures, so drawing them costs little. */
    private static final long EVERY = 60L * 1000000L;

    private static final Color WOOD = new Color(0.50f, 0.40f, 0.29f, 1f), EDGE = new Color(0.16f, 0.13f, 0.10f, 1f), DIM = new Color(0.72f, 0.72f, 0.72f, 1f);

    private static boolean active, broken;
    private static String title = "", doing = "";
    private static float from, to, shown;
    private static long began, lastDrawn, longest;
    private static String longestIn = "";
    private static int pictures;
    private static SpriteBatch batch;
    private static Texture white;

    private Loading() {
    }

    /** Whether a level is one of this mod's, by its name (a saved one's too, before anything else is known of it). */
    static boolean ours(Level level) {
        return level != null && level.levelName != null && (level.levelName.startsWith("Custom Game: ") || level.levelName.startsWith("Delver Floors ") || Overworld.named(level));
    }

    static boolean active() {
        return active;
    }

    static void begin(String what) {
        active = true;
        title = what;
        doing = "";
        from = to = shown = 0f;
        pictures = 0;
        longest = 0;
        longestIn = "";
        began = lastDrawn = System.nanoTime();
    }

    /** The next part of the work, and its share of the bar. */
    static void part(String what, float start, float end) {
        if (!active) return;
        shown = Math.max(shown, start);
        if (!doing.isEmpty()) draw();   // the part before, done; counts the time since the last picture as its own
        doing = what;
        from = start;
        to = end;
        draw();
    }

    /** How much of this part is done, 0 to 1. */
    static void at(float done) {
        if (!active) return;
        shown = Math.max(shown, from + (to - from) * Math.max(0f, Math.min(1f, done)));
        if (System.nanoTime() - lastDrawn >= EVERY) draw();
    }

    /** This part is at one of so many floors, and what is being done there. */
    static void floor(String what, int floor, int floors) {
        if (!active) return;
        doing = what + " floor " + (floor + 1) + " of " + floors;
        at(floor / (float) floors);
    }

    /** The work is done but for the walls: the game builds those as it first draws the level, under this last picture. */
    static void end() {
        if (!active) return;
        part("Raising the walls", 0.8f, 1f);
        active = false;
        Main.log("loading: " + (System.nanoTime() - began) / 1000000L + " ms, " + pictures + " pictures, the longest without a new one "
                + longest / 1000000L + " ms (" + longestIn + ")");
    }

    private static void draw() {
        long now = System.nanoTime();
        if (now - lastDrawn > longest) {
            longest = now - lastDrawn;
            longestIn = doing;
        }
        if (!broken) {
            try {
                picture();
                pictures++;
            } catch (Throwable problem) {
                broken = true;
                Main.log("the loading screen can't be drawn: " + problem);
                Main.trace(problem);
            }
        }
        lastDrawn = System.nanoTime();
    }

    private static void picture() {
        int w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
        if (w < 1 || h < 1) return;   // minimised
        if (batch == null) {
            batch = new SpriteBatch(200);
            Pixmap dot = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            dot.setColor(Color.WHITE);
            dot.fill();
            white = new Texture(dot);
            dot.dispose();
        }
        GL20 gl = Gdx.gl;
        gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, 0);
        gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        gl.glDisable(GL20.GL_DEPTH_TEST);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glDisable(GL20.GL_SCISSOR_TEST);
        gl.glActiveTexture(GL20.GL_TEXTURE0);
        gl.glClearColor(0f, 0f, 0f, 1f);
        gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, w, h);
        BitmapFont font = UiSkin.getFont();
        float wasX = font.getData().scaleX, wasY = font.getData().scaleY;
        Color was = new Color(font.getColor());
        batch.begin();
        try {
            // The game's own picture for loading, behind, filling the height as it does on the game's screen.
            Texture back = Art.loadTexture("splash/Delver-Creation-BG.png");
            float bw = h * back.getWidth() / (float) back.getHeight();
            batch.setColor(0.6f, 0.6f, 0.6f, 1f);
            batch.draw(back, (w - bw) / 2f, 0, bw, h);

            float barW = Math.min(w * 0.6f, h * 0.9f), barH = Math.round(h / 28f), x = Math.round((w - barW) / 2f), y = Math.round(h * 0.2f);
            float edge = Math.max(2f, Math.round(h / 240f));
            box(EDGE, x - 2 * edge, y - 2 * edge, barW + 4 * edge, barH + 4 * edge);
            box(WOOD, x - edge, y - edge, barW + 2 * edge, barH + 2 * edge);
            box(EDGE, x, y, barW, barH);
            box(WOOD, x + edge, y + edge, Math.max(0f, Math.round((barW - 2 * edge) * shown)), barH - 2 * edge);

            text(font, title, h / 22f, w, y + barH + h / 9f, Color.WHITE);
            text(font, doing, h / 34f, w, y - h / 24f, DIM);
        } finally {
            batch.setColor(Color.WHITE);
            batch.end();
            font.getData().setScale(wasX, wasY);
            font.setColor(was);
            // What is bound has changed behind the game's back: it is told that nothing is, so that it binds its own again.
            gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
            GlRenderer.clearBoundTexture();
        }
        if (KEEP) keep(w, h);
        Display.update();   // shows it, and takes the window's messages, so it isn't marked as not answering
    }

    private static void box(Color colour, float x, float y, float w, float h) {
        batch.setColor(colour);
        batch.draw(white, x, y, w, h);
    }

    /** A line in the middle, its letters so many pixels high, with its top at y. */
    private static void text(BitmapFont font, String words, float high, int w, float y, Color colour) {
        font.getData().setScale(1f);
        font.getData().setScale(high / font.getLineHeight());
        GlyphLayout line = new GlyphLayout(font, words);
        float x = Math.round((w - line.width) / 2f), drop = Math.max(1f, high / 10f);
        font.setColor(0f, 0f, 0f, 1f);
        font.draw(batch, words, x + drop, y - drop);
        font.setColor(colour);
        font.draw(batch, words, x, y);
    }

    private static void keep(int w, int h) {
        byte[] seen = ScreenUtils.getFrameBufferPixels(0, 0, w, h, true);
        Pixmap picture = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        picture.getPixels().put(seen).position(0);
        PixmapIO.writePNG(Gdx.files.absolute(new java.io.File(DevServer.SHOTS, "load-" + (pictures + 1) + ".png").getAbsolutePath()), picture);
        picture.dispose();
    }
}
