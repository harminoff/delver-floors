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
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Delver Floors: a proof that floors one above the other can be one level with no loading between them.
 * Started by the code mod loader (java/main.txt). Without DELVERFLOORS_TEST it is the mod
 * as a player has it: the Custom Game button on the game's main menu (FloorsMenu), and nothing else until a custom game is
 * started or gone on with. No dev server, no test settings, and normal Delver is left as it is. With it, a test:
 *
 *   DELVERFLOORS_TEST=1      start a new game in a save slot as soon as the menu is up, then swap its level for the
 *                            test tower (Tower) and stand the player in floor A
 *   DELVERFLOORS_PLAY=1      with DELVERFLOORS_TEST: for a person to play. The mouse turns the view, the game's UI shows
 *                            and the player can be hurt; without it the view is held still for the tests' pictures
 *   DELVERFLOORS_FLOORS=N    how many floors the tower has (3 when not set, 1 to 256; the dungeon 1 to 32, the pit
 *                            1 to 16, each 8 when not set)
 *   DELVERFLOORS_LEVEL=dungeon  a stack of floors made by the game's generator instead of the tower (see Dungeon,
 *                            which also reads DELVERFLOORS_SEED and DELVERFLOORS_ROOMS; floors 8 when not set)
 *   DELVERFLOORS_LEVEL=pit   one tall level round an open shaft, a ring of rooms on every floor, paths down the
 *                            shaft's wall (see Pit, which also reads DELVERFLOORS_SEED; floors 8 when not set)
 *   DELVERFLOORS_LEVEL=maze  a maze that goes down, its floors joined by stairs and wells (see Maze; floors 8 when not set)
 *   DELVERFLOORS_LEVEL=weave  passages over and under each other, a test (see Weave, docs/CROSSOVER.md); DELVERFLOORS_FLOORS
 *                            is its storeys, 1 to 128, 1 when not set
 *   DELVERFLOORS_LEVEL=layers  thin layers, a way climbing and dropping through them, a test (see Layers, docs/CROSSOVER.md);
 *                            DELVERFLOORS_FLOORS is its layers, 1 to 64, 6 when not set
 *   DELVERFLOORS_LEVEL=overworld  a trial: an outdoor level with dungeons behind entrances (see Overworld, docs/OVERWORLD.md)
 *   DELVERFLOORS_SETTINGS=.. any other setting the menu has, as "theme=cave;monsters=2" (see Settings)
 *   DELVERFLOORS_MENU=1      with DELVERFLOORS_PLAY: the game starts at its own menu, with Delver Floors' settings in it
 *                            (FloorsMenu), instead of starting a game at once
 *   DELVERFLOORS_THINGS=1    puts the test's monsters and items in the tower, held still (see ThingsTest)
 *   DELVERFLOORS_WATER=1     puts the test's water, falling water and torches in the tower (see WaterTest)
 *   DELVERFLOORS_HOLDOPENINGS=1  outdoors, the sealed entrances held shut until /openings?hold=0 (see OverworldOpenings)
 *   DELVERFLOORS_SAMPLE=1    notes in the log where setting a new level going spends its time
 *   DELVERFLOORS_SLOT=N      the save slot for that game (0 when not set); a level of floors saved there is loaded
 *   DELVERFLOORS_PORT=N      the dev server's port (47830 when not set); see DevServer
 *   DELVERFLOORS_WINDOW=WxH  how big a test's window is (1280x720 when not set; 1280x800 is the Steam Deck's screen)
 *   DELVERFLOORS_SHOTS=DIR   where pictures go (../shots when not set, which is test\shots from test\game)
 *
 * Once a frame, before the game runs: the world's shader is made one that can cut at a height (FloorsProgram), the
 * dev server's jobs take their turn, the player is moved between floors' parts of the map when they pass a crossing
 * height, and the other floors' monsters, items and sounds cross and take their turns (Things). In the pit, once the
 * orb is taken, the dead come after the player (Escape). In a test the game's Steam achievements are held back.
 */
public final class Main implements Runnable {
    static Main instance;

    /** DELVERFLOORS_TEST: one of the project's own runs, with the dev server. Never so in a player's copy. */
    static final boolean TEST = System.getenv("DELVERFLOORS_TEST") != null;
    /** A player's copy, or DELVERFLOORS_PLAY=1 in a test: played by a person, so the mouse, the view, the UI and the player's health are the game's own. */
    static final boolean PLAY = !TEST || "1".equals(System.getenv("DELVERFLOORS_PLAY"));
    private final int slot = number(System.getenv("DELVERFLOORS_SLOT"), 0);
    DevServer dev;

    /** The test tower, once it is the level being played. */
    Level tower;
    /**
     * A player's copy, or DELVERFLOORS_MENU=1 with DELVERFLOORS_PLAY: the game starts at its own menu, where the player chooses what a new
     * game is (FloorsMenu) and which save slot it goes in. Without it a game starts at once, as the options say.
     */
    static final boolean MENU = !TEST || PLAY && "1".equals(System.getenv("DELVERFLOORS_MENU"));

    /** DELVERFLOORS_SAMPLE=1: while a new level is set going, note where the game spends the time (in the log). */
    static final boolean SAMPLE = "1".equals(System.getenv("DELVERFLOORS_SAMPLE"));
    /** How long the level took to set going once it was in place (its things, its light, its paths). */
    long initMillis;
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
    /**
     * How long the first frame in the tower took to draw (the game builds every piece of the map as it first draws
     * them), and the slowest of the next 300, the frame it was put in not counted (see the log for that).
     */
    float firstFrameMs, slowestEarlyFrameMs;
    private int framesInTower;
    private long installedAt;
    /** Whether things that move get the lights of the neighbouring floors at the crossings (Tower.addThingLights), and whether they are in. */
    boolean thingLights = true, thingLightsIn;
    /** Whether the level played is the test tower (Tower), new or loaded from a save: only it has those lights. */
    private boolean ownTower;

    @Override
    public void run() {
        instance = this;
        if (!TEST) log("Custom Game, " + new java.util.Date());
        else log(MENU ? "the game's own menu, with Delver Floors in it" : "test run: a new game in slot " + slot + ", then the tower");
        if (TEST) dev = DevServer.start(this);
        if (!PLAY) QuickStart.noControllers();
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
                // A blow from another floor (Things) lands after the first look, and the game's turn comes next.
                OverworldDeath.struck(Main.this, playing());
            } catch (Throwable problem) {
                if (!failedOnce) {
                    failedOnce = true;
                    log("a frame failed: " + problem);
                    Main.trace(problem);
                }
            } finally {
                Gdx.app.postRunnable(this);
            }
        }
    };

    /**
     * Whether a custom game has been started or gone on with since the game was opened: only then are the drawing and the
     * path finding made ours, so someone who plays only normal Delver has the game's own throughout.
     */
    static boolean needed;
    /** Whether the game being played (or just ended, its last screens still up) is a custom one. */
    static boolean custom;

    /** A game found to be the game's own (from the menu): no level of floors is made in it. */
    private Game leftAlone;
    /** One of the game's own levels behind an entrance of the outdoor level (Overworld): left as it is. */
    private Level gamesOwn;
    /** The game whose level one of the game's warps has just changed (not one loaded from a save). */
    private Game arrived;
    /** The pit made for this run (null for the tower, the dungeon or a loaded game), for its first frames. */
    private Pit builtPit;

    /** A test's window: as big as asked for ("1280x800"), or 1280 by 720. */
    private static void window(String size) {
        String[] v = size == null ? new String[0] : size.split("x");
        Gdx.graphics.setWindowedMode(v.length == 2 ? number(v[0], 1280) : 1280, v.length == 2 ? number(v[1], 720) : 720);
    }

    private void everyFrame() {
        // Normally given back as last frame was drawn (FloorsHook); here in case that frame was not drawn or failed.
        Things.releaseExperience();
        Pad.everyFrame();
        if (MENU && started) FloorsMenu.everyFrame();
        // The pause menu's Quit kept last, under other mods' buttons (PauseMenu).
        if (started) PauseMenu.everyFrame();
        // Never a real Steam achievement from a test, nor from a custom game (one can be a single easy floor).
        Escape.guardSteam(TEST || custom);
        if (TEST || needed) {
            FloorsProgram.watch();
            FloorsPaths.watch();
        }
        if (!started && GameApplication.instance != null && GameApplication.instance.getScreen() != null && ++framesWithScreen > (TEST ? 90 : 0)) {
            started = true;
            if (TEST && (!PLAY || !Options.instance.fullScreen)) window(System.getenv("DELVERFLOORS_WINDOW"));
            if (PLAY) saveOnClose();
            if (MENU && Coop.TRIAL && TEST && System.getenv("DELVERFLOORS_LEVEL") != null) {
                Settings.menu = Settings.fromOptions();
                Settings.start = Settings.START_CUSTOM;   // a co-op test hosts the level asked for
            }
            else if (MENU) Settings.loadMenu();
            else {
                Settings.menu = Settings.fromOptions();
                GameApplication.SetScreen(new LoadingScreen("LOADING", slot));
                log("starting a game in slot " + slot);
            }
        }
        Game game = playing();
        Escape.watchLeaving(this, game);
        // A death in an Adventure that is not to end it: seen before the game's own turn, which would end it (OverworldDeath).
        OverworldDeath.everyFrame(this, game);
        // The player's eye turned to the castle as it rises (OverworldScene).
        OverworldScene.everyFrame(this, game);
        // The elder's task in hand, watched in the place it names, ours or the game's own (OverworldQuestWatch).
        OverworldQuestWatch.everyFrame(this, game);
        // What the tasks in hand ask for kept where it can be had (OverworldFinish).
        OverworldFinish.everyFrame(this, game);
        // The quest log's key, and the places and floors reached (OverworldLog).
        OverworldLog.everyFrame(this, game);
        if (game != null && game.level != gamesOwn) gamesOwn = null;
        if (game != null && tower != null && game.level != tower && (PLAY || Overworld.inside(game) || Overworld.named(game.level))) {
            // Back from the menu, or a new game after dying: the saved level is made one of floors again, or a new one put in.
            arrived = game;
            tower = null;
            builtPit = null;
            framesPlaying = 30;
            framesInTower = 0;
            thingLightsIn = false;
        }
        // Not after the pit's way out has taken the player to the game's ending (a level reached by the game's warp):
        // that is the game's own to the end, and no level of floors is made in it.
        if (game != null && game != leftAlone && game.level != gamesOwn && tower == null && ++framesPlaying > settleFrames() && !Escape.leftThePit(game)) install(game);
        boolean inTower = game != null && tower != null && game.level == tower;
        FloorsProgram.active = inTower;
        ambient(inTower);
        if (!inTower) {
            if (dev != null) dev.everyFrame();
            return;
        }
        // In a test the mouse is let go, so the window doesn't hold it, and doesn't turn the view.
        if (!PLAY) Gdx.input.setCursorCatched(false);
        // Frame 0 is the one the tower is put in (this runs after install); frame 1's time since includes drawing frame 0.
        // Over the pit's first frames: no monster the game puts in as it starts may wait at a way's end (Pit.clearEnds).
        if (builtPit != null && framesInTower >= 1 && framesInTower <= 120) {
            int taken = 0;
            for (int k = 0; k < Layout.now.floors; k++) taken += builtPit.clearEnds(tower, k, Layout.now.originX[k], Layout.now.originY[k]);
            if (taken > 0) log("monsters taken out from the ways' ends on frame " + framesInTower + ": " + taken);
        }
        if (framesInTower == 1 && !PLAY) QuickStart.noFade();
        if (framesInTower == 1) firstFrameMs = (System.nanoTime() - installedAt) / 1e6f;
        else if (framesInTower > 1 && framesInTower < 300) slowestEarlyFrameMs = Math.max(slowestEarlyFrameMs, 1000f * Gdx.graphics.getRawDeltaTime());
        if (Loading.KEEP && framesInTower >= 1 && framesInTower <= 4) DevServer.keep("load-after-" + framesInTower);
        framesInTower++;
        // Once the game has built the tower's pieces (and lit their walls and floors), the lights for things that move.
        // The game builds them all at once as it first draws the tower, after this runs on the frame it is put in.
        if (ownTower && thingLights && !thingLightsIn && framesInTower > 3 && GameManager.renderer.chunks != null && GameManager.renderer.chunks.size > 0) {
            thingLightsIn = true;
            log("lights for things that move: " + Tower.addThingLights(tower));
        }
        // The dev server's jobs first: what is on screen now is the last frame, drawn before anything below moves.
        if (dev != null) dev.everyFrame();
        // A job that left the level (/leave, /useexit) has put the player in another: nothing below is for that one. Crossing
        // by this level's layout once moved a player come back out of a maze in layers a layer's width over, outdoors.
        if (game.level != tower) return;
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
        Things.everyFrame(this, game);
        if (!Coop.joined()) Escape.everyFrame(this, game);   // the host's game runs the chase
        FloorsMap.everyFrame(game);
        Overworld.everyFrame(game);
        FloorsProgram.ownFloor(Coop.viewFloor(Layout.now, player));
    }

    /** The game saves when its menu is used to quit, not when its window is closed: for a person playing, both do. */
    private void saveOnClose() {
        Gdx.app.addLifecycleListener(new com.badlogic.gdx.LifecycleListener() {
            public void pause() {
            }

            public void resume() {
            }

            public void dispose() {
                Game game = playing();
                if (game == null || tower == null || game.level != tower || Coop.joined() || game.gameOver || game.player.isDead) return;
                try {
                    ThingsSave.save(game);
                    log("saved as the window closed");
                } catch (Throwable problem) {
                    log("could not save as the window closed: " + problem);
                }
            }
        });
    }

    /** The game's light everywhere (Level.ambientColor) as it was before a level of floors set its own, or null. */
    private static com.badlogic.gdx.graphics.Color gameAmbient;

    /** Sets the light everywhere to the level of floors' own while it is played, and puts the game's back after. */
    static void ambient(boolean inLevel) {
        float[] a = Layout.now == null ? null : Layout.now.ambient;
        if (inLevel && a != null) {
            if (gameAmbient == null) gameAmbient = new com.badlogic.gdx.graphics.Color(Level.ambientColor);
            Level.ambientColor.set(a[0], a[1], a[2], 0f);
        } else if (gameAmbient != null) {
            Level.ambientColor.set(gameAmbient);
            gameAmbient = null;
        }
    }

    /** For the dev server: the lights for things that move, in or out (out: the game's index of lights made again from the level's own). */
    void thingLights(boolean on) {
        thingLights = on;
        if (!ownTower) return;
        if (thingLightsIn && !on) {
            tower.updateLights(Level.Source.LEVEL_LOAD);
            thingLightsIn = false;
        } else if (!thingLightsIn && on && framesInTower > 3) {
            Tower.addThingLights(tower);
            thingLightsIn = true;
        }
    }

    /**
     * Moves the player into the floor below's half when their feet are below the crossing height under their floor,
     * or into the floor above's when they are above the one over it; again if that is still due (never more than once
     * a floor). forced: 1 or -1 moves them one floor down or up now, whatever their height. Returns how many floors.
     */
    int crossIfDue(Player player, int forced) {
        Layout layout = Layout.now;
        int moved = 0;
        for (int guard = 0; guard < layout.floors; guard++) {
            int from = layout.floorAt(player.x, player.y);
            int to = forced != 0 ? from + forced : layout.crossTo(player.x, player.y, player.z - 0.5f);
            if (to < 0 || to >= layout.floors) break;
            String before = where(player);
            player.x += layout.shiftX(from, to);
            player.y += layout.shiftY(from, to);
            crossings++;
            moved++;
            crossedOnFrame = Gdx.graphics.getFrameId();
            lastCrossing = Layout.name(from) + " to " + Layout.name(to) + " on frame " + crossedOnFrame + ": before " + before
                    + ", after " + where(player) + String.format(", moving %.4f %.4f %.4f", player.xa, player.ya, player.za);
            if (TEST) log("crossed " + lastCrossing);
            if (forced != 0) break;
        }
        return moved;
    }

    static String where(Player player) {
        return String.format("(%.3f, %.3f, feet %.3f, floor %s)", player.x, player.y, player.z - 0.5f,
                Layout.name(Layout.now.floorAt(player.x, player.y)));
    }

    /** Swaps the game's level for the tower, the way the game changes level, and stands the player in floor A. */
    /**
     * How many frames the game draws of its own first level before a level of floors is put in: none, so the player goes
     * from the loading screen straight to it. (The test tower keeps the 30 its proofs were made with.)
     */
    private static int settleFrames() {
        Settings wanted = MENU ? FloorsMenu.next : Settings.menu;
        return wanted != null && Settings.TOWER.equals(wanted.style) ? 30 : 0;
    }

    /** A level of floors is about to be played: the drawing and the path finding are made ready before its first frame. */
    private static void ours() {
        custom = true;
        if (needed) return;
        needed = true;
        FloorsProgram.watch();
        FloorsPaths.watch();
    }

    /** Co-op's joiner: the level the host sent is the one being played from here on (Coop.take). */
    void joined(Level level) {
        ours();
        Finishing.quickCopies();
        tower = level;
        builtPit = null;
        ownTower = false;
        framesInTower = 0;
        installedAt = System.nanoTime();
        level.isDirty = true;
        level.rendererDirty = true;
        ambient(true);
        FloorsProgram.active = true;
    }

    private void install(Game game) {
        if (ThingsSave.adopt(this, game)) {
            ours();
            FloorsMenu.next = null;
            // Begun again after a death: an Adventure in a new land, from inside a place behind an entrance too.
            FloorsMenu.played = Overworld.inside(game) || Overworld.STYLE.equals(Layout.now.kind) ? OverworldDeath.again(game) : Layout.now.settings;
            // The lights for things that move are not saved with the level: a loaded tower's are worked out again.
            ownTower = Tower.remade(game.level, Layout.now);
            installedAt = System.nanoTime();
            Escape.installed(game.level);
            if (Overworld.inside(game)) {
                game.level.needsSaving = true;
                // Come in again by the entrance (the game's warp leaves the player where they stood outdoors): put by
                // the way out, their back to it. One loaded from a save made inside stays where they were.
                Goal g = Layout.now.goal;
                if (arrived == game && g != null) {
                    if (g.standX >= 0) place(game.player, g.exitFloor, g.standX + 0.5f, g.standY + 0.5f, Float.NaN, g.exitBearing + 180f, 0f, false);
                    else place(game.player, g.fromFloor, g.fromX, g.fromY, Float.NaN, 0f, 0f, false);
                    if (PLAY) holdLook = false;
                }
            }
            if (arrived == game && Overworld.STYLE.equals(Layout.now.kind)) {
                // Back out of an entrance: the game stands the player where they went in, facing as they last did inside. Turned to face out.
                Overworld.cameOut(this, game);
            }
            arrived = null;
            return;
        }
        // Behind an entrance of the outdoor level (Overworld): one of the game's own levels is left as it is, and a
        // level of floors is made with what the entrance says, in place of the level the game's warp made.
        Settings behind = Overworld.behind(game);
        if (Overworld.inside(game) && behind == null) {
            gamesOwn = game.level;
            FloorsMenu.next = null;
            FloorsMenu.played = OverworldDeath.again(game);
            if (TEST) Options.instance.hideUI = !PLAY;
            log("behind an entrance: the game's own level " + game.level.levelName + " (" + game.level.width + " by " + game.level.height + "), left as it is");
            OverworldQuests.arrived(game, game.level);   // but for the quest's thing, put in once
            return;
        }
        if (behind == null && Overworld.named(game.level)) {
            gamesOwn = game.level;
            log("an outdoor level with no layout beside it: left as it is");
            return;
        }
        // From the menu, only a game just begun is made one of floors, and only if the player chose that: one saved as
        // the game's own is left as it is.
        if (behind == null && MENU && (FloorsMenu.next == null || Settings.NORMAL.equals(FloorsMenu.next.style))) {
            leftAlone = game;
            custom = false;
            FloorsMenu.next = FloorsMenu.played = null;
            if (TEST) Options.instance.hideUI = false;
            log("the game's own level, left as it is");
            return;
        }
        ours();
        long began = System.nanoTime();
        Settings settings = behind != null ? behind : (MENU ? FloorsMenu.next : Settings.menu).forNewLevel();
        if (behind == null) {
            FloorsMenu.next = null;
            FloorsMenu.played = settings;
        }
        Loading.begin(Overworld.STYLE.equals(settings.style) && behind == null ? "A new " + Settings.ADVENTURE : "Custom Game: " + settings.describe());
        Loading.part("Digging", 0f, 0.6f);
        Finishing.quickCopies();
        Dungeon dungeon = null;
        if (Settings.DUNGEON.equals(settings.style)) {
            try {
                dungeon = Dungeon.build(settings);
            } catch (Throwable failed) {
                log("the dungeon could not be made, so the tower is used: " + failed);
                Main.trace(failed);
            }
        }
        Pit pit = null;
        if (Settings.PIT.equals(settings.style)) {
            try {
                pit = Pit.build(settings);
                builtPit = pit;
            } catch (Throwable failed) {
                log("the pit could not be made, so the tower is used: " + failed);
                Main.trace(failed);
            }
        }
        Maze maze = null;
        MazeLayersBuild layered = null;
        if (Settings.MAZE.equals(settings.style)) {
            try {
                if (settings.maze >= 6) layered = MazeLayersBuild.build(settings);   // laid in thin layers, on trial
                else maze = Maze.build(settings);
            } catch (Throwable failed) {
                log("the maze could not be made, so the tower is used: " + failed);
                Main.trace(failed);
            }
        }
        Castle castle = null;
        if (Settings.CASTLE.equals(settings.style)) {
            try {
                castle = Castle.build(settings);
            } catch (Throwable failed) {
                log("the castle could not be made, so the tower is used: " + failed);
                Main.trace(failed);
            }
        }
        Overworld outdoors = null;
        if (Overworld.STYLE.equals(settings.style)) {
            try {
                outdoors = Overworld.build(settings);
            } catch (Throwable failed) {
                log("the outdoor level could not be made, so the tower is used: " + failed);
                Main.trace(failed);
            }
        }
        boolean goal = dungeon != null || pit != null || maze != null || layered != null || castle != null;
        Level level = dungeon != null ? dungeon.level : pit != null ? pit.level : maze != null ? maze.level : layered != null ? layered.level : castle != null ? castle.level : outdoors != null ? outdoors.level : Weave.ON ? Weave.build() : Layers.ON ? Layers.build() : Tower.build();
        Layout.now = dungeon != null ? dungeon.layout : pit != null ? pit.layout : maze != null ? maze.layout : layered != null ? layered.layout : castle != null ? castle.layout : outdoors != null ? outdoors.layout : Weave.ON ? Weave.layout() : Layers.ON ? Layers.layout() : Tower.layout();
        long built = System.nanoTime();
        ownTower = !goal && outdoors == null && !Weave.ON && !Layers.ON;
        if (behind != null) level.needsSaving = true;   // the game saves it under its travel path as the player leaves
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
        ambient(true);
        long lighting = System.nanoTime();
        // A generated level's things are first set going as a newly made level's are (LEVEL_START), as Level.load does.
        final Thread setting = Thread.currentThread();
        final java.util.Map<String, Long> samples = new java.util.HashMap<String, Long>();
        final java.util.concurrent.atomic.AtomicBoolean sampling = new java.util.concurrent.atomic.AtomicBoolean(SAMPLE);
        Thread sampler = new Thread(new Runnable() {
            public void run() {
                // Where setting the level going spends its time: the game's method on top of the stack, looked at as
                // often as the system lets the thread sleep, each look counting the real time since the one before.
                long before = System.nanoTime();
                while (sampling.get()) {
                    StackTraceElement[] stack = setting.getStackTrace();
                    long now = System.nanoTime();
                    for (StackTraceElement e : stack) {
                        if (!e.getClassName().startsWith("com.interrupt")) continue;
                        String key = e.getClassName().replace("com.interrupt.dungeoneer.", "") + "." + e.getMethodName();
                        synchronized (samples) {
                            Long n = samples.get(key);
                            samples.put(key, (n == null ? 0L : n) + (now - before));
                        }
                        break;
                    }
                    before = now;
                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException stop) {
                        return;
                    }
                }
            }
        });
        sampler.setDaemon(true);
        if (SAMPLE) sampler.start();
        Loading.part("Waking the monsters", 0.6f, 0.7f);
        level.init(goal ? Level.Source.LEVEL_START : Level.Source.LEVEL_LOAD);
        if (goal && Layout.now.goal != null) {
            Layout.now.goal.seeToWay(level, Layout.now);
            if (castle != null) Goal.seeToDoorways(level, Layout.now, castle.plan);
            Layout.now.goal.seeToBoss(level, Layout.now);
        }
        Loading.end();
        initMillis = (System.nanoTime() - lighting) / 1000000L;
        sampling.set(false);
        if (SAMPLE) {
            try {
                sampler.join(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            List<Map.Entry<String, Long>> top;
            synchronized (samples) {
                top = new ArrayList<Map.Entry<String, Long>>(new java.util.HashMap<String, Long>(samples).entrySet());
            }
            Collections.sort(top, new Comparator<Map.Entry<String, Long>>() {
                public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                    return Long.compare(b.getValue(), a.getValue());
                }
            });
            StringBuilder where = new StringBuilder();
            for (int i = 0; i < Math.min(6, top.size()); i++) where.append(i > 0 ? ", " : "").append(top.get(i).getKey()).append(' ').append(top.get(i).getValue() / 1000000L).append(" ms");
            log("setting the level going spent its time in: " + where);
        }
        player.godMode = !PLAY;
        player.ignoreStairs = true;
        tower = level;
        if ((goal || outdoors != null) && behind == null) {
            // The pit (or the maze, or the dungeon) is the game's first level, from which the game's exit door leads out (ExitTile): the game
            // opens that door only when the player is not inside a level reached by one of its warps (their travel
            // path is empty), and a new game starts with a warp (its first cut scene, which the pit stands in for).
            // So the player is taken off it, and the pit is saved and loaded as the first level itself.
            int warps = 0;
            try {
                for (; warps < 16 && player.getCurrentTravelPath() != null; warps++) player.popTravelPath();
            } catch (Throwable odd) {
                log("could not take the player off the game's warp: " + odd);
            }
            if (warps > 0) log("the player taken off the game's opening warp (" + warps + "), so this is the first level and its door leads out");
            if (outdoors != null) {
                OverworldDeath.begin(player, settings);
                OverworldStory.begin(player);
                OverworldKit.begin(player);
            }
            // The game puts in more monsters as it sets the level going: none of them may wait at a way's end either.
            for (int k = 0; pit != null && k < Layout.now.floors; k++) pit.clearEnds(level, k, Layout.now.originX[k], Layout.now.originY[k]);
        }
        Things.installed(game, level);
        Escape.installed(level);
        if (behind != null) OverworldQuests.arrived(game, level);   // the quest's thing in place of the orb
        if (dungeon != null) place(player, 0, dungeon.startX, dungeon.startY, Float.NaN, dungeon.startBearing, 0f, false);
        else if (pit != null) place(player, 0, pit.startX, pit.startY, Float.NaN, pit.startBearing, 0f, false);
        else if (maze != null) place(player, maze.partOf(0), maze.startPlaceX(), maze.startPlaceY(), Float.NaN, 0f, 0f, false);
        else if (layered != null) place(player, 0, layered.startX, layered.startY, Float.NaN, 0f, 0f, false);
        else if (castle != null) place(player, castle.plan.start(), castle.startX, castle.startY, Float.NaN, 0f, 0f, false);
        else if (outdoors != null) place(player, 0, outdoors.startX, outdoors.startY, Float.NaN, 270f, 0f, false);   // in the town's south street, facing the elder
        else if (Weave.ON) place(player, Weave.FLOOR, Weave.START_X, Weave.START_Y, Float.NaN, 90f, 0f, false);
        else if (Layers.ON) place(player, 0, Layers.START_X, Layers.START_Y, Float.NaN, 0f, 0f, false);
        else place(player, 0, 5.5f, 8.0f, Float.NaN, 90f, 0f, false);
        if (PLAY) holdLook = false;   // placed looking the right way, then the view is the player's
        if (dungeon != null) log("the dungeon's level was set going (things, light, paths) in " + initMillis + " ms");
        if (maze != null || layered != null) log("the maze's level was set going (things, light, paths) in " + initMillis + " ms");
        if (castle != null) log("the castle's level was set going (things, light, paths) in " + initMillis + " ms");
        if (pit != null) log("the pit's level was set going (things, light, paths) in " + initMillis + " ms");
        level.rendererDirty = true;
        GameScreen.resetDelta = true;
        if (TEST) Options.instance.hideUI = !PLAY;
        Runtime memory = Runtime.getRuntime();
        log("the tower is up: " + Layout.now.floors + " floors, " + level.width + " by " + level.height + " tiles, the player in floor " + Layout.name(Math.max(0, Layout.now.floorAt(player.x, player.y)))
                + String.format(java.util.Locale.ROOT, " (built in %.0f ms, started in %.0f ms; memory %d of %d MB)", (built - began) / 1e6,
                (System.nanoTime() - built) / 1e6, (memory.totalMemory() - memory.freeMemory()) >> 20, memory.maxMemory() >> 20));
        installedAt = System.nanoTime();
    }

    /**
     * Stands the player at a local place in one floor's half, feet at a height (the floor's, for NaN), looking along
     * a bearing (degrees: 0 is east, 90 is south, the way y grows) and a pitch (degrees, above the level is positive).
     */
    void place(Player player, int floor, float lx, float ly, float feet, float bearing, float pitch, boolean hold) {
        float x = Layout.now.originX[floor] + lx, y = Layout.now.originY[floor] + ly;
        if (Float.isNaN(feet)) {
            // The ground where the player is put, slopes and all. A solid square's floorHeight is not ground (the game
            // leaves it at its default, near the top floor's height), and feet put there lay in the top floor's band,
            // so the next frame's crossing carried the player straight up to it (seed 1, E's far rim, gave A): on a
            // solid square, or ground outside the floor's band, the feet are put inside the band instead.
            Tile tile = tower.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
            boolean ground = tile != null && !tile.renderSolid && !tile.blockMotion;
            feet = ground ? tile.getFloorHeight(x, y) : Float.NaN;
            float lo = Layout.now.bandLow(floor), hi = Layout.now.bandHigh(floor);
            if (Float.isNaN(feet) || feet < lo || feet > hi - 1f) {
                float was = feet;
                feet = Math.max(lo + 0.1f, Math.min(hi - 1f, Float.isNaN(feet) ? player.z - 0.5f : feet));
                if (Float.isNaN(feet) || feet < lo || feet > hi) feet = lo < -1e5f ? hi - 2f : hi > 1e5f ? lo + 2f : (lo + hi) / 2f;
                log("/place on " + Layout.name(floor) + " at (" + lx + ", " + ly + "): " + (ground ? "its ground " + was + " is outside the floor's band"
                        : "a solid square") + "; feet put at " + feet);
            }
        }
        holdPlace = hold;
        heldZ = feet + 0.5f;
        player.x = x;
        player.y = y;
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

    /** A player's copy has no window for its messages, so it writes them in Delver's folder, afresh each time it starts. */
    static final String LOG = "customgame-log.txt";
    private static int logged;

    static synchronized void log(String line) {
        System.out.println("[Delver Floors] " + line);
        if (TEST || logged > 5000) return;
        try {
            java.io.PrintWriter out = new java.io.PrintWriter(new java.io.OutputStreamWriter(new java.io.FileOutputStream(LOG, logged > 0), "UTF-8"));
            out.println(line);
            out.close();
            logged++;
        } catch (java.io.IOException unwritable) {
            logged = Integer.MAX_VALUE;   // the folder can't be written in: do without
        }
    }

    /** Where something went wrong, in the log and on the console. */
    static void trace(Throwable problem) {
        problem.printStackTrace();
        if (TEST) return;
        java.io.StringWriter text = new java.io.StringWriter();
        problem.printStackTrace(new java.io.PrintWriter(text));
        log(text.toString().trim());
    }
}
