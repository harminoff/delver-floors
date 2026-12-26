package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.Vector3;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Camera;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;

import java.util.Locale;

/**
 * The castle seen to rise: as the ground begins to shake with the player on its hill (OverworldStory.choresDone), their
 * eye is turned to where it will come up and kept there until it stands, and then given back, facing it.
 *
 * It is done with the game's own cutscene eye (GlRenderer.cutsceneCamera): while one is set the game draws no words, no
 * hand and nothing of its display, so nothing covers the castle, and leaves the eye where it is put. The eye stays at the
 * player's own, so nothing moves but the way it looks, and the ground's shaking still shakes it. A window of ours with
 * nothing in it takes the keys and the mouse meanwhile, and holds nothing still. Nothing of it is saved: a game saved in
 * the middle goes on without it.
 */
final class OverworldScene {
    /** How near the castle's walls the player has to be, how long the turning takes, and how long the eye rests on the castle once it stands. */
    private static final float NEAR = 34f, TURN = 1.6f, REST = 2.2f;
    /** However it goes, the eye is given back after this long. */
    private static final float LONGEST = OverworldStory.SHAKE + OverworldCastle.RISE + 12f;

    private OverworldScene() {
    }

    /** The window that takes the keys: nothing is drawn in it, and the game goes on behind it. */
    private static final class Still extends Overlay {
        Still() {
            pausesGame = false;
            showCursor = false;
        }

        @Override
        public void tick(float delta) {
        }

        @Override
        public void onShow() {
            Gdx.input.setInputProcessor(new InputAdapter());
        }

        @Override
        public void onHide() {
        }
    }

    private static Level in;
    private static Still window;
    private static Camera eye;
    private static OverworldCastle.Record castle;
    private static float clock, rested, fromRot, fromPitch, rot, pitch;
    /** For /story: how many there have been, and how long the last took. */
    static int shown;
    static float lasted;

    static boolean on() {
        return in != null;
    }

    /** Whether the player is where the castle's rising is to be watched from. */
    static boolean near(Game g) {
        OverworldCastle.Record c = g == null || g.player == null ? null : OverworldCastle.record(g.level);
        return c != null && c.stage < 0 && Math.max(Math.abs(g.player.x - c.x - 0.5f), Math.abs(g.player.y - c.y - 0.5f)) - c.r <= NEAR;
    }

    /** Begins it, if the player is near enough. Whether it has begun. */
    static boolean begin(Game g) {
        if (in != null || !near(g) || g.player.hp <= 0 || GameManager.renderer == null || OverlayManager.instance == null) return false;
        in = g.level;
        castle = OverworldCastle.record(g.level);
        clock = rested = 0f;
        rot = fromRot = g.player.rot;
        pitch = fromPitch = g.player.yrot;
        eye = new Camera();
        window = new Still();
        OverlayManager.instance.push(window);
        shown++;
        Main.log(String.format(Locale.ROOT, "the castle's rising is watched from (%.1f, %.1f)", g.player.x, g.player.y));
        look(g);
        return true;
    }

    /** Once a frame, wherever the player is (Main.everyFrame). */
    static void everyFrame(Main main, Game g) {
        if (in == null) return;
        if (g == null || g.level != in || g.player == null || g.player.hp <= 0 || g.player.isDead) {
            end(main, g);
            return;
        }
        // Another window over ours (a level gained, the pause menu): the castle waits for nothing, but the eye is not lost.
        float dt = Math.min(0.1f, Gdx.graphics.getDeltaTime());
        clock += dt;
        boolean stands = OverworldStory.step(g.level) >= OverworldStory.SPLIT_DONE && OverworldCastle.risen() >= 1f;
        if (stands) rested += dt;
        look(g);
        main.heldRot = g.player.rot;
        main.heldYrot = g.player.yrot;
        if (rested >= REST || clock >= LONGEST) end(main, g);
    }

    /** The eye put at the player's own, turned as far as it has got to where the castle comes up. */
    private static void look(Game g) {
        Player p = g.player;
        p.xa = p.ya = 0f;
        float ex = p.x, ey = p.y, ez = p.z + p.getStepUpValue() + p.eyeHeight;
        boolean split = OverworldStory.step(g.level) >= OverworldStory.SPLIT_DONE;
        // First at the old stones, then up with the castle to the half of its height.
        float up = split ? smooth(OverworldCastle.risen()) : 0f, dx = castle.x + 0.5f - ex, dy = castle.y + 0.5f - ey, far = (float) Math.hypot(dx, dy);
        float toRot = (float) Math.atan2(dx, dy), toPitch = (float) Math.atan2(castle.ground + 1f + 3.2f * up - ez, Math.max(4f, far - castle.r * 0.6f));
        float k = smooth(clock / TURN), turn = toRot - fromRot;
        while (turn > Math.PI) turn -= 2 * Math.PI;
        while (turn < -Math.PI) turn += 2 * Math.PI;
        rot = fromRot + turn * k;
        pitch = fromPitch + (toPitch - fromPitch) * k;
        p.rot = rot;
        p.yrot = pitch;
        p.rota = p.rotya = 0f;
        eye.x = ex;
        eye.y = ey;
        eye.z = ez;
        GlRenderer r = GameManager.renderer;
        PerspectiveCamera c = r.camera;
        c.position.set(ex, ez, ey);
        c.up.set(Vector3.Y);
        c.direction.set((float) (Math.sin(rot) * Math.cos(pitch)), (float) Math.sin(pitch), (float) (Math.cos(rot) * Math.cos(pitch)));
        if (p.screenshakeAmount > 0f) {
            c.direction.rotate(new Vector3((float) -Math.cos(rot), 0f, (float) Math.sin(rot)), p.screenshake.x);
            c.direction.rotate(Vector3.Y, p.screenshake.y);
        }
        c.update();
        r.cutsceneCamera = eye;
    }

    private static float smooth(float k) {
        k = Math.max(0f, Math.min(1f, k));
        return k * k * (3f - 2f * k);
    }

    /** The eye given back to the player, who is left looking at the castle. */
    private static void end(Main main, Game g) {
        lasted = clock;
        boolean whole = g != null && g.level == in;
        in = null;
        if (GameManager.renderer != null && GameManager.renderer.cutsceneCamera == eye) GameManager.renderer.cutsceneCamera = null;
        if (window != null && OverlayManager.instance != null) OverlayManager.instance.remove(window);
        window = null;
        eye = null;
        if (g != null && g.input != null) g.input.ignoreLastMouseLocation = true;   // or the view jumps by what the mouse moved meanwhile
        Main.log(String.format(Locale.ROOT, "the castle's rising has been watched, %.1f seconds", lasted));
        if (whole && g.player != null && g.player.hp > 0) OverworldStory.watched(g);
    }
}
