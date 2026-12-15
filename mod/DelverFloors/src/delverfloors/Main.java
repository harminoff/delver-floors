package delverfloors;

import com.badlogic.gdx.Gdx;
import com.interrupt.dungeoneer.GameApplication;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Options;
import com.interrupt.dungeoneer.screens.GameScreen;
import com.interrupt.dungeoneer.screens.LoadingScreen;

/**
 * Delver Floors: a proof that floors one above the other can be one level with no loading between them.
 * Started by the code mod loader (java/main.txt). It does nothing unless DELVERFLOORS_TEST is set:
 *
 *   DELVERFLOORS_TEST=1      start a new game in a save slot as soon as the menu is up, then swap its level for the
 *                            test tower (Tower) and stand the player in floor A
 *   DELVERFLOORS_FLOORS=N    how many floors the tower has (3 when not set)
 *   DELVERFLOORS_SLOT=N      the save slot for that game (0 when not set)
 *   DELVERFLOORS_PORT=N      the dev server's port (47830 when not set); see DevServer
 *   DELVERFLOORS_SHOTS=DIR   where pictures go (../shots when not set, which is test\shots from test\game)
 *
 * Once a frame, before the game runs: the world's shader is made one that can cut at a height (FloorsProgram), the
 * dev server's jobs take their turn, and the player is moved between floors' halves when they pass a crossing height.
 */
public final class Main implements Runnable {
    static Main instance;

    final boolean testing = System.getenv("DELVERFLOORS_TEST") != null;
    private final int slot = number(System.getenv("DELVERFLOORS_SLOT"), 0);
    private DevServer dev;

    /** The test tower, once it is the level being played. */
    Level tower;
    /** Whether the player is moved between floors' halves at the crossing heights. */
    boolean autoCross = true;
    int crossings;
    long crossedOnFrame = -1;
    String lastCrossing = "";

    /** Held by the dev server: the way the player looks, and how fast they walk (tiles a 60th of a second). */
    boolean holdLook;
    float heldRot, heldYrot;
    float walkXa, walkYa;
    boolean walking;
    /** Held by the dev server: the player kept at one height, still, even in the air (to compare the halves from one spot). */
    boolean holdPlace;
    float heldZ;

    private boolean started, failedOnce;
    private int framesWithScreen, framesPlaying;

    @Override
    public void run() {
        instance = this;
        if (!testing) {
            log("loaded; it does nothing without DELVERFLOORS_TEST");
            return;
        }
        log("test run: a new game in slot " + slot + ", then the tower");
        dev = DevServer.start(this);
        Thread waiter = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    while (Gdx.app == null) Thread.sleep(50);
                    Gdx.app.postRunnable(frame);
                } catch (InterruptedException stopped) {
                    // The game is closing.
                }
            }
        }, "Delver Floors");
        waiter.setDaemon(true);
        waiter.start();
    }

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            try {
                everyFrame();
            } catch (Throwable problem) {
                if (!failedOnce) {
                    failedOnce = true;
                    log("a frame failed: " + problem);
                    problem.printStackTrace();
                }
            } finally {
                Gdx.app.postRunnable(this);
            }
        }
    };

    private void everyFrame() {
        FloorsProgram.watch();
        if (!started && GameApplication.instance != null && GameApplication.instance.getScreen() != null && ++framesWithScreen > 90) {
            started = true;
            Gdx.graphics.setWindowedMode(1280, 720);
            GameApplication.SetScreen(new LoadingScreen("LOADING", slot));
            log("starting a game in slot " + slot);
        }
        Game game = playing();
        if (game != null && tower == null && ++framesPlaying > 30) install(game);
        boolean inTower = game != null && tower != null && game.level == tower;
        FloorsProgram.active = inTower;
        if (!inTower) {
            if (dev != null) dev.everyFrame();
            return;
        }
        // The mouse is let go, so the test window doesn't hold it, and doesn't turn the view.
        Gdx.input.setCursorCatched(false);
        // The dev server's jobs first: what is on screen now is the last frame, drawn before anything below moves.
        if (dev != null) dev.everyFrame();
        Player player = game.player;
        if (holdLook) {
            player.rot = heldRot;
            player.yrot = heldYrot;
            player.rota = 0f;
            player.rotya = 0f;
        }
        if (walking) {
            player.xa = walkXa;
            player.ya = walkYa;
        }
        if (holdPlace) {
            player.z = heldZ;
            player.xa = 0f;
            player.ya = 0f;
            player.za = 0f;
        }
        if (autoCross) crossIfDue(player, 0);
        FloorsProgram.ownFloor(Tower.regionOf(player.x));
    }

    /**
     * Moves the player into the floor below's half when their feet are below the crossing height under their floor,
     * or into the floor above's when they are above the one over it; again if that is still due (never more than once
     * a floor). forced: 1 or -1 moves them one floor down or up now, whatever their height. Returns how many floors.
     */
    int crossIfDue(Player player, int forced) {
        int moved = 0;
        for (int guard = 0; guard < Tower.FLOORS; guard++) {
            int from = Tower.regionOf(player.x);
            float feet = player.z - 0.5f;
            int step = 0;
            if (forced != 0) step = forced;
            else if (from < Tower.FLOORS - 1 && feet < Tower.crossUnder(from)) step = 1;
            else if (from > 0 && feet > Tower.crossUnder(from - 1)) step = -1;
            int to = from + step;
            if (step == 0 || to < 0 || to >= Tower.FLOORS) break;
            String before = where(player);
            player.x += step * Tower.OFFSET;
            crossings++;
            moved++;
            crossedOnFrame = Gdx.graphics.getFrameId();
            lastCrossing = Tower.letter(from) + " to " + Tower.letter(to) + " on frame " + crossedOnFrame + ": before " + before
                    + ", after " + where(player) + String.format(", moving %.4f %.4f %.4f", player.xa, player.ya, player.za);
            log("crossed " + lastCrossing);
            if (forced != 0) break;
        }
        return moved;
    }

    static String where(Player player) {
        return String.format("(%.3f, %.3f, feet %.3f, floor %s)", player.x, player.y, player.z - 0.5f, Tower.letter(Tower.regionOf(player.x)));
    }

    /** Swaps the game's level for the tower, the way the game changes level, and stands the player in floor A. */
    private void install(Game game) {
        Level level = Tower.build();
        Level old = game.level;
        try {
            old.preSaveCleanup();   // stops its sounds and lights, as leaving a level does
        } catch (Throwable untidy) {
            log("the old level did not close cleanly: " + untidy);
        }
        GameManager.renderer.freeLoadedLevel();
        Player player = game.player;
        game.level = level;
        level.setPlayer(player);
        level.init(Level.Source.LEVEL_LOAD);
        player.godMode = true;
        player.ignoreStairs = true;
        tower = level;
        place(player, 0, 5.5f, 8.0f, Float.NaN, 90f, 0f, false);
        level.rendererDirty = true;
        GameScreen.resetDelta = true;
        Options.instance.hideUI = true;
        log("the tower is up: " + Tower.FLOORS + " floors, " + level.width + " by " + level.height + " tiles, the player in floor A");
    }

    /**
     * Stands the player at a local place in one floor's half, feet at a height (the floor's, for NaN), looking along
     * a bearing (degrees: 0 is east, 90 is south, the way y grows) and a pitch (degrees, above the level is positive).
     */
    void place(Player player, int floor, float lx, float ly, float feet, float bearing, float pitch, boolean hold) {
        if (Float.isNaN(feet)) feet = Tower.floorAt(tower, floor, lx, ly);
        holdPlace = hold;
        heldZ = feet + 0.5f;
        player.x = lx + floor * Tower.OFFSET;
        player.y = ly;
        player.z = feet + 0.5f;
        player.xa = 0f;
        player.ya = 0f;
        player.za = 0f;
        heldRot = rotFor(bearing);
        heldYrot = (float) Math.toRadians(pitch);
        holdLook = true;
        player.rot = heldRot;
        player.yrot = heldYrot;
    }

    /** The game's rot for a bearing: rot 0 looks along y, and its forward step is (sin rot, cos rot). */
    static float rotFor(float bearing) {
        double r = Math.toRadians(bearing);
        return (float) Math.atan2(Math.cos(r), Math.sin(r));
    }

    /** The game being played, or null at the menus and while loading. */
    static Game playing() {
        if (!GameManager.gameHasStarted) return null;
        Game game = Game.instance;
        if (game == null || game.level == null || game.player == null) return null;
        GameApplication app = GameApplication.instance;
        if (app == null || app.getScreen() != app.mainScreen) return null;
        return game;
    }

    static int number(String text, int otherwise) {
        try {
            return text == null || text.trim().isEmpty() ? otherwise : Integer.parseInt(text.trim());
        } catch (NumberFormatException wrong) {
            return otherwise;
        }
    }

    static void log(String line) {
        System.out.println("[Delver Floors] " + line);
    }
}
