package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameApplication;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.input.ControllerState;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.screens.BaseScreen;
import com.interrupt.dungeoneer.screens.LoadingScreen;
import com.interrupt.dungeoneer.screens.MainMenuScreen;
import com.interrupt.dungeoneer.screens.OverlayWrapperScreen;
import com.interrupt.dungeoneer.ui.SpinnerButton;
import com.interrupt.dungeoneer.ui.UiSkin;
import com.interrupt.managers.StringManager;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Delver: Expeditions in the game's own main menu. The game's way to start is kept: choose a save slot, then Play. Play on
 * an empty slot opens a window that asks what the new game is to be: Delver as it comes, an Adventure (the outdoor level,
 * with a window of its own for what a death is in it),
 * or a Custom Game, whose window (made of the game's own menu parts) chooses the style, how many floors and the rest
 * (Settings) and starts it. A game already in a slot goes on as it was, and one begun again after a death is of the same
 * kind as the one before it.
 *
 * Only in a player's copy, or a test with DELVERFLOORS_MENU (Main.MENU). No game class is changed: the game's own listener
 * on its Play button is put behind one of ours, on each menu the game builds.
 */
final class FloorsMenu {
    private FloorsMenu() {
    }

    /** What the game being started is to be made as, or null if it was begun before (its save says what it is). */
    static Settings next;
    /** What the last game played was, so one begun again after dying is the same. */
    static Settings played;

    /** How many save slots the game's menu has. */
    private static final int MENU_SLOTS = 3;

    private static Screen seen;
    private static boolean fromMenu;
    /** What the New game window began: the next game started from the menu is made so. */
    private static Settings chosen;
    /** The game's Play button that ours stands in front of. */
    private static TextButton hooked;
    private static ChoiceWindow chooserOpen;
    private static ChoiceWindow deathOpen;
    private static Field uiField, overlayUi, playField, savesField, selectedField, slotField;
    private static boolean failed;
    private static Window open;
    private static Texture white;

    /** Once a frame, before the game runs. */
    static void everyFrame() {
        if (failed) return;
        try {
            Screen screen = GameApplication.instance == null ? null : GameApplication.instance.getScreen();
            if (screen != seen) {
                seen = screen;
                if (screen instanceof LoadingScreen) starting((LoadingScreen) screen);
                if (screen != null) fromMenu = screen instanceof MainMenuScreen || fromMenu && screen instanceof OverlayWrapperScreen;
            }
            if (screen instanceof MainMenuScreen) Main.custom = false;
            if (screen instanceof MainMenuScreen) onMainMenu((MainMenuScreen) screen);
        } catch (Throwable problem) {
            failed = true;
            Main.log("the menu is off: " + problem);
            Main.trace(problem);
        }
    }

    /** A game is being started, from the menu or again after a death: notes whether it is a new one, and what it is to be. */
    private static void starting(LoadingScreen screen) throws Exception {
        if (slotField == null) slotField = field(LoadingScreen.class, "saveSlot");
        int slot = slotField.getInt(screen);
        // The menu has three slots. Another mod's own (Delver Multiplayer keeps its shared run in 20 and 21) are left to it:
        // but the run this PC hosts (Coop) is a custom game if the menu says so; a joiner is sent the host's level.
        if (slot < 0 || slot >= MENU_SLOTS && !(Coop.TRIAL && slot == Coop.RUN_SLOT)) {
            next = played = null;
            Main.custom = false;
            Main.log("a game in slot " + slot + ", which is not one of the menu's: left alone");
            return;
        }
        if (Game.getFile("save/" + slot + "/player.dat").exists()) {
            next = null;
            if (Game.getFile("save/" + slot + "/delverfloors").exists()) Main.needed = true;   // before the game loads it
            Main.log("going on with the game in slot " + slot);
            return;
        }
        // From the menu, what the New game window chose. The co-op run this PC hosts is a Custom Game when that was the
        // last thing begun from the window; Delver as it comes otherwise (an Adventure is not for co-op yet).
        if (slot == Coop.RUN_SLOT) next = Settings.START_CUSTOM.equals(Settings.start) ? Settings.menu.copy() : normal();
        else if (fromMenu) next = chosen != null ? chosen.copy() : normal();
        else next = played != null ? played.copy() : normal();
        chosen = null;
        if (!Settings.NORMAL.equals(next.style)) screen.text = Overworld.STYLE.equals(next.style) ? "A new " + Settings.ADVENTURE : "Custom Game: " + next.describe();
        Main.log("a new game in slot " + slot + ": " + next.describe());
        if (Settings.NORMAL.equals(next.style)) return;
        Main.needed = true;
        // The game's first ever run in a slot starts its tutorial, empty-handed: say it has been seen, so the player
        // starts with the usual things. (The game reads this file a moment later, as it fades in.)
        FileHandle progress = Game.getFile("save/game_" + slot + ".dat");
        if (!progress.exists() && ThingsSave.safe(progress)) progress.writeString("{\n\"sawTutorial\": true\n}", false, "UTF-8");
    }

    private static Settings normal() {
        Settings s = new Settings();
        s.style = Settings.NORMAL;
        return s;
    }

    private static Field field(Class<?> of, String name) throws Exception {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    // ------------------------------------------------------------------------------------------------ the main menu

    private static void onMainMenu(final MainMenuScreen screen) throws Exception {
        if (uiField == null) {
            uiField = field(BaseScreen.class, "ui");
            playField = field(MainMenuScreen.class, "playButton");
            savesField = field(MainMenuScreen.class, "saveGames");
            selectedField = field(MainMenuScreen.class, "selectedSave");
        }
        TextButton play = (TextButton) playField.get(screen);
        if (play == null || play == hooked) return;
        hooked = play;
        // The game's own listener (made in MainMenuScreen) is taken off and called by ours. A slot's controller button and
        // the game's other ways to play go through the button's listeners too, so they come to ours as well.
        Array<EventListener> listeners = play.getListeners();
        ClickListener game = null;
        for (int i = 0; i < listeners.size; i++) {
            EventListener l = listeners.get(i);
            if (l instanceof ClickListener && l.getClass().getName().startsWith(MainMenuScreen.class.getName())) {
                game = (ClickListener) l;
                listeners.removeIndex(i);
                break;
            }
        }
        if (game == null) {
            Main.log("the game's Play button is not as this mod knows it: new games are Delver as it comes");
            return;
        }
        final ClickListener theirs = game;
        play.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                int slot = -1;
                try {
                    Integer selected = (Integer) selectedField.get(screen);
                    Object[] saves = (Object[]) savesField.get(screen);
                    if (selected != null && selected >= 0 && selected < MENU_SLOTS && selected < saves.length && saves[selected] == null) slot = selected;
                } catch (Exception problem) {
                    Main.log("the menu could not tell whether the slot is empty: " + problem);
                }
                if (slot < 0) {
                    chosen = null;
                    theirs.clicked(event, x, y);
                    return;
                }
                Main.log("Play on the empty slot " + slot + ": the New game window");
                GameApplication.SetScreen(new OverlayWrapperScreen(new NewGameWindow(slot)));
            }
        });
        Main.log("the main menu's Play button asks what a new game is to be");
    }

    /** What an Adventure is made as: the outdoor level, from a new seed each time, with the rule of death last chosen. */
    static Settings adventureSettings() {
        Settings s = new Settings();
        s.style = Overworld.STYLE;
        s.seedFixed = false;
        s.death = Settings.menu.death;
        return s;
    }

    /** A new game in an empty slot, made as chosen, started as the game's own Play starts one. */
    private static void begin(int slot, Settings as, String which) {
        chosen = as;
        Settings.start = which;
        Settings.saveMenu();
        fromMenu = true;
        Main.log("a new game asked for in slot " + slot + ": " + as.describe());
        OverlayManager.instance.clear();
        GameApplication.SetScreen(new LoadingScreen(StringManager.get("screens.MainMenuScreen.creatingDungeon"), slot));
    }

    /** A window of a few big buttons, each with a line or two under it saying what it is. */
    private abstract static class ChoiceWindow extends PadWindow {
        final int slot;

        ChoiceWindow(int slot) {
            this.slot = slot;
            dimScreen = false;
        }

        @Override
        public void onShow() {
            super.onShow();
            ui.addListener(new InputListener() {
                @Override
                public boolean keyDown(InputEvent event, int keycode) {
                    if (keycode == 131 || keycode == 4) {
                        if (OverlayManager.instance.current() == ChoiceWindow.this) OverlayManager.instance.remove(ChoiceWindow.this);   // Escape, or Back
                    }
                    return false;
                }
            });
        }

        @Override
        public void resume() {
            super.resume();
            makeLayout();   // the Custom Game button says what it is set to
        }

        @Override
        boolean namesKeys() {
            return false;
        }

        /** Drawn only while it is the window in front: under another it is out of sight. */
        @Override
        protected void draw(float delta) {
            if (running) super.draw(delta);
        }

        Stage ui() {
            return ui;
        }

        Label label(String text, Color colour) {
            Label.LabelStyle style = new Label.LabelStyle(UiSkin.getSkin().get(Label.LabelStyle.class));
            style.fontColor = colour;
            Label l = new Label(text, style);
            l.setWrap(true);
            return l;
        }

        void choice(Table content, String text, String about, final Runnable action, boolean last) {
            TextButton b = new TextButton(" " + text + " ", UiSkin.getSkin().get(TextButton.TextButtonStyle.class));
            b.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    action.run();
                }
            });
            content.add(b).width(WIDTH).height(18f).padTop(4f);
            content.row();
            content.add(label(about, HINT)).width(WIDTH - 8f).padLeft(8f).padTop(3f);
            content.row();
            if (last && gamepadSelectionIndex == null) gamepadSelectionIndex = buttonOrder.size;   // made again, what was chosen stays so
            addGamepadButtonOrder(b, null);
        }

        /** An empty window with its title. */
        Table titled(String title) {
            buttonOrder.clear();
            buttonLabels.clear();
            Table content = new Table();
            content.add(label(title, Color.WHITE)).width(WIDTH).align(Align.left).padBottom(2f);
            content.row();
            return content;
        }

        void back(Table content) {
            TextButton back = new TextButton(" Back ", UiSkin.getSkin().get(TextButton.TextButtonStyle.class));
            back.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    OverlayManager.instance.remove(ChoiceWindow.this);
                }
            });
            content.add(back).align(Align.right).padTop(8f);
            addGamepadButtonOrder(back, null);
        }
    }

    /**
     * An Adventure chosen: what a death is to be in it (OverworldDeath), which begins it. The rule last chosen is chosen
     * for a controller.
     */
    static final class DeathWindow extends ChoiceWindow {
        DeathWindow(int slot) {
            super(slot);
        }

        @Override
        public void onShow() {
            super.onShow();
            deathOpen = this;
        }

        @Override
        public void onHide() {
            super.onHide();
            deathOpen = null;
        }

        private void rule(Table content, final String rule, String about) {
            choice(content, OverworldDeath.title(rule), about, new Runnable() {
                public void run() {
                    Settings.menu.death = rule;
                    begin(slot, adventureSettings(), Settings.START_ADVENTURE);
                }
            }, rule.equals(Settings.menu.death));
        }

        @Override
        public Table makeContent() {
            Table content = titled("A new Adventure: when you fall...");
            rule(content, OverworldDeath.ONE, "It is over. The Adventure ends there, and its save with it, and all you have stored.");
            rule(content, OverworldDeath.FOUND, "You wake at the last fire you rested by. Your pack, gold and experience since your last level stay where you fell: "
                    + "fetch them before you fall again. What you have stored in the town is safe. Resting brings the monsters below back.");
            rule(content, OverworldDeath.SAFE, "You wake at the last fire you rested by, with everything you had. What you killed stays dead.");
            back(content);
            return content;
        }
    }

    /**
     * Play on an empty slot: what the new game is to be. Delver begins at once; an Adventure asks what a death is to be,
     * and Custom Game opens its window, each of which starts it. What was begun last is chosen for a controller.
     */
    static final class NewGameWindow extends ChoiceWindow {
        NewGameWindow(int slot) {
            super(slot);
        }

        @Override
        public void onShow() {
            super.onShow();
            chooserOpen = this;
        }

        @Override
        public void onHide() {
            super.onHide();
            chooserOpen = null;
        }

        @Override
        public Table makeContent() {
            Table content = titled("New game in slot " + (slot + 1));
            choice(content, "Delver", "The game as it comes.", new Runnable() {
                public void run() {
                    begin(slot, normal(), Settings.START_DELVER);
                }
            }, Settings.START_DELVER.equals(Settings.start));
            choice(content, Settings.ADVENTURE, "A town under the open sky, with work from its elder and its notice board, and old ways under the hills "
                    + "that lead down into the dark.", new Runnable() {
                public void run() {
                    OverlayManager.instance.push(new DeathWindow(slot));
                }
            }, Settings.START_ADVENTURE.equals(Settings.start));
            choice(content, "Custom Game: " + Settings.menu.describe(), "One level of floors to the orb and back out: a pit, a maze, a castle or the game's own floors "
                    + "stacked, made as you choose.", new Runnable() {
                public void run() {
                    OverlayManager.instance.push(new Window(slot));
                }
            }, Settings.START_CUSTOM.equals(Settings.start));
            back(content);
            return content;
        }
    }

    // ------------------------------------------------------------------------------------------------ the window

    private static final float WIDTH = 300f, NAME = 108f, CONTROL = 150f, READING = 34f;
    private static final Color HINT = new Color(0.82f, 0.82f, 0.82f, 1f), DIM = new Color(0.6f, 0.6f, 0.6f, 1f);

    /** A choice of a few things, each with its name. */
    /** The style choice of a maze laid in thin layers: the maze style, with Settings.maze at Settings.LAYERED. */
    private static final String LAYERED = "layered";
    private static final String[][] STYLES = {{Settings.PIT, "The Pit"}, {Settings.MAZE, "Downward Maze"}, {LAYERED, "Layered Maze"}, {Settings.CASTLE, "The Castle"}, {Settings.DUNGEON, "Stacked Dungeon"}};
    private static final String[][] THEMES = {{"all", "All, by depth"}, {"dungeon", "Dungeon"}, {"cave", "Caves"}, {"sewer", "Sewers"}, {"ruins", "Ruins"}};
    private static final String[][] MONSTERS = {{"0.0", "None"}, {"0.5", "Few"}, {"1.0", "Normal"}, {"1.75", "Many"}, {"2.5", "Swarming"}};
    private static final String[][] LOOT = {{"0.5", "Scarce"}, {"1.0", "Normal"}, {"2.0", "Plenty"}};
    private static final String[][] LIGHT = {{"0.3", "Dark"}, {"1.0", "Normal"}, {"2.5", "Bright"}};
    private static final String[][] CHASE = {{"0", "Off"}, {"1", "Slow"}, {"2", "Normal"}, {"3", "Relentless"}};
    private static final String[][] SIZES = {{"3", "Small"}, {"4", "Medium"}, {"5", "Large"}};
    private static final String[][] TANGLES = {{"0", "Long and winding"}, {"1", "Mixed"}, {"2", "Open, many ways"}};
    private static final String[][] DOORS = {{"0", "Few"}, {"1", "Normal"}, {"2", "Many, ways round"}};
    private static final String[][] CHAMBERS = {{"0", "A few"}, {"1", "Normal"}, {"2", "Many"}};
    private static final String[][] WELLS = {{"0", "None"}, {"1", "A few"}, {"2", "Many"}};

    private static final class Choice {
        final String value, name;

        Choice(String[] pair) {
            value = pair[0];
            name = pair[1];
        }

        public String toString() {
            return name;
        }
    }

    private static Array<Choice> choices(String[][] pairs) {
        Array<Choice> out = new Array<Choice>();
        for (String[] p : pairs) out.add(new Choice(p));
        return out;
    }

    static final class Window extends PadWindow {
        private static final int SEED_DIGITS = 9;
        /** The empty save slot it starts a game in. */
        private final int slot;
        private final Map<Actor, String> hints = new IdentityHashMap<Actor, String>();
        private Label hint;
        private String hovered;
        private TextField seed;
        private Drawable seedPlain, seedChosen;
        private com.badlogic.gdx.scenes.scene2d.ui.Skin skinThen = UiSkin.getSkin();
        /** The seed being set with a controller, which has no keys to type it with: a digit at a time (way). */
        private boolean setting;
        /** A choice that changes which lines there are: the window is made again at the next tick, not inside its own button. */
        private boolean again;

        Window(int slot) {
            this.slot = slot;
            dimScreen = false;
        }

        @Override
        public void onShow() {
            super.onShow();
            ui.addListener(new InputListener() {
                @Override
                public boolean keyDown(InputEvent event, int keycode) {
                    if ((keycode == 131 || keycode == 4) && OverlayManager.instance.current() == Window.this) OverlayManager.instance.remove(Window.this);   // Escape, or Back
                    return false;
                }
            });
            open = this;
        }

        @Override
        public void onHide() {
            super.onHide();
            takeSeed();
            Settings.saveMenu();
            Main.log("the menu's settings kept: " + Settings.menu.write().trim().replace('\n', ' '));
            open = null;
        }

        @Override
        protected void makeLayout() {
            takeSeed();
            super.makeLayout();
        }

        /** A on the seed sets it a digit at a time, and A or B again is done with it. */
        @Override
        void press(Actor on) {
            if (on == seed && seed != null) {
                setting = !setting;
                ui.setKeyboardFocus(setting ? seed : null);   // a keyboard on the screen (the Steam Deck's) types in it too
            } else super.press(on);
        }

        @Override
        boolean back() {
            boolean was = setting;
            setting = false;
            if (was) ui.setKeyboardFocus(null);
            return was;
        }

        @Override
        boolean way(ControllerState.DPAD to) {
            if (!setting || seed == null) return super.way(to);
            String now = seed.getText();
            if (to == ControllerState.DPAD.LEFT) now = now.isEmpty() ? now : now.substring(0, now.length() - 1);
            else if (to == ControllerState.DPAD.RIGHT) now = now.length() < SEED_DIGITS ? now + (now.isEmpty() ? "1" : "0") : now;
            else if (now.isEmpty()) now = "1";
            else now = now.substring(0, now.length() - 1) + (now.charAt(now.length() - 1) - '0' + (to == ControllerState.DPAD.UP ? 1 : 9)) % 10;
            seed.setText(now);
            seed.setCursorPosition(now.length());
            return true;
        }

        @Override
        public void tick(float delta) {
            super.tick(delta);
            com.badlogic.gdx.scenes.scene2d.ui.Skin now = UiSkin.getSkin();
            if (now != skinThen) {
                // The game's menu art was loaded again (another mod's new look): the old pictures are gone.
                skinThen = now;
                background = new com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable(new com.badlogic.gdx.graphics.g2d.NinePatch(now.getRegion("window"), 11, 11, 11, 11));
                again = true;
            }
            if (again) {
                again = false;
                makeLayout();
            }
            setting &= chosen() == seed && seed != null;
            if (seed != null) seed.getStyle().background = chosen() == seed ? seedChosen : seedPlain;
            String say = Pad.using() ? null : hovered;
            if (say == null && setting) say = "Up and down: the last digit. Right: one more. Left: one less. " + Pad.take() + ": done.";
            if (say == null && chosen() != null) say = hints.get(chosen()) + (chosen() == seed && Pad.using() ? " " + Pad.take() + ": set it." : "");
            if (say == null) say = about(Settings.menu);
            if (!hint.getText().toString().equals(say)) hint.setText(say);
        }

        private Label label(String text, Color colour) {
            Label.LabelStyle style = new Label.LabelStyle(UiSkin.getSkin().get(Label.LabelStyle.class));
            style.fontColor = colour;
            return new Label(text, style);
        }

        private TextButton button(String text, final Runnable action) {
            TextButton b = new TextButton(" " + text + " ", UiSkin.getSkin().get(TextButton.TextButtonStyle.class));
            b.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    action.run();
                }
            });
            return b;
        }

        /** A line of the window: a name, its control, a number beside it or nothing; with what it does, for the hint. */
        private void line(Table lines, String name, Actor control, Label reading, final String does) {
            Table row = new Table();
            Label l = label(name, Color.WHITE);
            row.add(l).width(NAME).align(Align.left);
            row.add(control).width(reading == null ? CONTROL + READING : CONTROL).height(15f).align(Align.left);
            if (reading != null) row.add(reading).width(READING).align(Align.right);
            row.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
            row.addListener(new InputListener() {
                @Override
                public void enter(InputEvent event, float x, float y, int pointer, Actor from) {
                    if (pointer == -1) hovered = does;
                }

                @Override
                public void exit(InputEvent event, float x, float y, int pointer, Actor to) {
                    if (pointer == -1 && does.equals(hovered)) hovered = null;
                }
            });
            hints.put(control, does);
            addGamepadButtonOrder(control, l);
            lines.add(row).width(WIDTH).padTop(2f);
            lines.row();
        }

        Stage ui() {
            return ui;
        }

        /** A button that goes through its choices: a click (or left or right) for the next, a right click for the one before. */
        private void choose(Table lines, String name, String[][] pairs, String value, final Taken taken, String does) {
            final Array<Choice> all = choices(pairs);
            SpinnerButton<Choice> b = new SpinnerButton<Choice>(all, UiSkin.getSkin().get(TextButton.TextButtonStyle.class)) {
                @Override
                public void setValueNext() {
                    super.setValueNext();
                    taken.take(getValue().value);
                }
            };
            final SpinnerButton<Choice> made = b;
            b.addListener(new InputListener() {
                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, int mouse) {
                    if (mouse != 1) return false;
                    int i = all.indexOf(made.getValue(), true);
                    made.setValue(all.get((i + all.size - 1) % all.size));
                    taken.take(made.getValue().value);
                    return true;
                }
            });
            // The nearest of the choices, for a number set by hand in the file.
            Choice is = all.get(0);
            for (Choice c : all) {
                if (c.value.equals(value)) is = c;
                else if (pairs == MONSTERS || pairs == LOOT || pairs == LIGHT) {
                    float v = Float.parseFloat(value);
                    if (Math.abs(Float.parseFloat(c.value) - v) < Math.abs(Float.parseFloat(is.value) - v)) is = c;
                }
            }
            b.setValue(is);
            line(lines, name, b, null, does);
        }

        @Override
        public Table makeContent() {
            final Settings s = Settings.menu;
            hints.clear();
            buttonOrder.clear();
            buttonLabels.clear();
            hovered = null;
            seed = null;
            Table content = new Table();
            content.add(label("Custom Game", Color.WHITE)).align(Align.left).padBottom(2f);
            content.row();
            Table lines = new Table();
            choose(lines, "Style", STYLES, s.layered() ? LAYERED : s.style, new Taken() {
                public void take(String v) {
                    s.style = LAYERED.equals(v) ? Settings.MAZE : v;
                    if (Settings.MAZE.equals(s.style)) s.maze = LAYERED.equals(v) ? Settings.LAYERED : new Settings().maze;
                    again = true;
                }
            }, "What the level is: a pit, a maze, a maze in layers, a castle packed with rooms, or the game's own floors stacked up.");
            if (!Settings.NORMAL.equals(s.style)) {
                final Label count = label("" + s.floors, Color.WHITE);
                count.setAlignment(Align.right);
                final Slider floors = new Slider(1f, Settings.MOST, 1f, false, UiSkin.getSkin().get(Slider.SliderStyle.class));
                floors.setValue(s.floors);
                floors.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, Actor actor) {
                        s.floors = Math.round(floors.getValue());
                        count.setText("" + s.floors);
                    }
                });
                line(lines, "Floors", floors, count, "How many floors to the orb, 1 to " + Settings.MOST + ". More floors take longer to make when a new game starts.");
                if (Settings.MAZE.equals(s.style)) {
                    choose(lines, "Floor size", SIZES, "" + s.size, new Taken() {
                        public void take(String v) {
                            s.size = Integer.parseInt(v);
                        }
                    }, "How big each floor of the maze is. Bigger floors take longer to make.");
                    choose(lines, "Passages", TANGLES, "" + s.tangle, new Taken() {
                        public void take(String v) {
                            s.tangle = Integer.parseInt(v);
                        }
                    }, "Long winding passages with more dead ends, or short ones with many ways round.");
                    choose(lines, "Rooms", CHAMBERS, "" + s.chambers, new Taken() {
                        public void take(String v) {
                            s.chambers = Integer.parseInt(v);
                        }
                    }, "How many rooms break up the passages: libraries, nests, temples and more, and the game's own.");
                    choose(lines, "Open wells", WELLS, "" + s.wells, new Taken() {
                        public void take(String v) {
                            s.wells = Integer.parseInt(v);
                        }
                    }, "Rooms with a hole in the floor, to look down at the floors below, or jump.");
                }
                if (Settings.CASTLE.equals(s.style)) {
                    choose(lines, "Floor size", SIZES, "" + s.size, new Taken() {
                        public void take(String v) {
                            s.size = Integer.parseInt(v);
                        }
                    }, "How big the castle is. About 11, 21 or 30 rooms on every floor.");
                    choose(lines, "Great rooms", CHAMBERS, "" + s.chambers, new Taken() {
                        public void take(String v) {
                            s.chambers = Integer.parseInt(v);
                        }
                    }, "How many of the big rooms are the game's own, made by hand: about half, nearly all, or all.");
                    choose(lines, "Doors", DOORS, "" + s.tangle, new Taken() {
                        public void take(String v) {
                            s.tangle = Integer.parseInt(v);
                        }
                    }, "One long way through from room to room, or more doors and more ways round.");
                    choose(lines, "Tall halls", WELLS, "" + s.wells, new Taken() {
                        public void take(String v) {
                            s.wells = Integer.parseInt(v);
                        }
                    }, "Halls two floors high, with a gallery round them to look down from, or jump.");
                }
                choose(lines, "Looks", THEMES, s.theme, new Taken() {
                    public void take(String v) {
                        s.theme = v;
                    }
                }, "Which of the game's places the floors look like, with that place's monsters. They still get harder the nearer the orb.");
                choose(lines, "Monsters", MONSTERS, "" + s.monsters, new Taken() {
                    public void take(String v) {
                        s.monsters = Float.parseFloat(v);
                    }
                }, "How many monsters live there. The orb's boss is always there.");
                choose(lines, "Treasure", LOOT, "" + s.loot, new Taken() {
                    public void take(String v) {
                        s.loot = Float.parseFloat(v);
                    }
                }, "How many things there are to find.");
                choose(lines, "Light", LIGHT, "" + s.light, new Taken() {
                    public void take(String v) {
                        s.light = Float.parseFloat(v);
                    }
                }, "How well you see away from the lamps.");
                choose(lines, "Escape chase", CHASE, "" + s.chase, new Taken() {
                    public void take(String v) {
                        s.chase = Integer.parseInt(v);
                    }
                }, "How many of the undead come after you once you take the orb, and how fast.");
                TextField.TextFieldStyle style = new TextField.TextFieldStyle();
                style.font = UiSkin.getFont();
                style.fontColor = Color.WHITE;
                style.messageFontColor = DIM;
                style.background = seedPlain = UiSkin.getSkin().getDrawable("down");
                seedChosen = framed(seedPlain);
                style.cursor = pixel(Color.WHITE);
                style.cursor.setMinWidth(1f);
                style.selection = pixel(new Color(0.3f, 0.4f, 0.7f, 1f));
                seed = new TextField(s.seedFixed ? "" + s.seed : "", style);
                seed.setMessageText("new each time");
                seed.setMaxLength(SEED_DIGITS);
                seed.setTextFieldFilter(new TextField.TextFieldFilter.DigitsOnlyFilter());
                line(lines, "Seed", seed, null, "Empty: every new game is a different place. A number: always the same one, to play again or share."
                        + (played != null && played.seed != 0 ? " The last one played was " + played.seed + "." : ""));
            }
            content.add(lines).width(WIDTH);
            content.row();
            hint = label("", HINT);
            hint.setWrap(true);
            hint.setAlignment(Align.topLeft);
            content.add(hint).width(WIDTH).height(UiSkin.getFont().getLineHeight() * 4f + 2f).padTop(4f);
            content.row();
            Table foot = new Table();
            TextButton start = button("Start", new Runnable() {
                public void run() {
                    takeSeed();
                    seed = null;
                    begin(slot, Settings.menu.copy(), Settings.START_CUSTOM);
                }
            });
            TextButton back = button("Back", new Runnable() {
                public void run() {
                    OverlayManager.instance.remove(Window.this);
                }
            });
            TextButton usual = button("Defaults", new Runnable() {
                public void run() {
                    String style = s.style, death = s.death;   // an Adventure's, not this window's
                    seed = null;
                    s.read(new Settings().write());
                    s.style = style;
                    s.death = death;
                    again = true;
                }
            });
            foot.add(start).align(Align.left).expandX();
            foot.add(usual).align(Align.right).padRight(4f);
            foot.add(back).align(Align.right);
            hints.put(start, "Begins a new game in slot " + (slot + 1) + " made as these say.");
            hints.put(usual, "Puts everything but the style back as it comes.");
            hints.put(back, "Keeps these and goes back to choose another kind of game.");
            buttonOrder.add(start);
            buttonOrder.add(usual);
            buttonOrder.add(back);
            content.add(foot).width(WIDTH).padTop(4f);
            return content;
        }

        private void takeSeed() {
            if (seed == null) return;
            String text = seed.getText().trim();
            Settings.menu.seedFixed = !text.isEmpty();
            Settings.menu.seed = text.isEmpty() ? 0 : Settings.seedOf(text);
        }
    }

    private interface Taken {
        void take(String value);
    }

    static com.badlogic.gdx.scenes.scene2d.utils.Drawable pixel(Color colour) {
        if (white == null) {
            Pixmap dot = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            dot.setColor(Color.WHITE);
            dot.fill();
            white = new Texture(dot);
            dot.dispose();
            // Making it bound it: the game is told that nothing is bound, so that it binds its own again.
            Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
            GlRenderer.clearBoundTexture();
        }
        return new TextureRegionDrawable(new TextureRegion(white)).tint(colour);
    }

    /** What the style chosen is, for the hint when nothing is pointed at. */
    private static String about(Settings s) {
        if (Settings.PIT.equals(s.style)) return "A huge open shaft with rooms and caves off every floor. Get down it, take the orb at the bottom, and climb back out.";
        if (s.layered()) return "Passages over and under each other, two layers to a floor, joined by ramps and wells. Find the way down to the orb, and back up and out.";
        if (Settings.MAZE.equals(s.style)) return "A maze on every floor. Find the stairs down, take the orb at the bottom, and find your way back up and out.";
        if (Settings.CASTLE.equals(s.style)) return "A castle, room against room with no passages. Find the stairs in its towers up to the lord's chambers, take the orb at the top, and get back down and out.";
        if (Settings.DUNGEON.equals(s.style)) return "The game's own floors, one above another, joined by holes. No way back up: the way out is at the bottom.";
        return "";
    }

    // ------------------------------------------------------------------------------------------------ for the tests

    static boolean handles(String path) {
        return path.equals("/menu");
    }

    /**
     * /menu[?press=text[&at=0..1][&button=0|1]|key=N|type=text|title=1|again=1|pause=1]: works the menus as a player does, by the
     * mouse, at the place the thing is drawn, and says what is up and what is chosen.
     */
    static String dev(Map<String, String> ask) throws Exception {
        String did = "";
        Screen screen = GameApplication.instance == null ? null : GameApplication.instance.getScreen();
        Overlay up = OverlayManager.instance == null ? null : OverlayManager.instance.current();
        if (overlayUi == null) {
            overlayUi = field(Overlay.class, "ui");
        }
        Stage stage = open != null ? open.ui() : deathOpen != null ? deathOpen.ui() : chooserOpen != null ? chooserOpen.ui() : up != null && up.visible ? (Stage) overlayUi.get(up)
                : screen instanceof BaseScreen && uiField != null ? (Stage) uiField.get(screen) : null;
        InputProcessor input = Gdx.input.getInputProcessor();
        if (ask.containsKey("title")) {
            GameApplication.ShowMainMenuScreen();
            did = "main menu";
        } else if (ask.containsKey("again")) {
            // What any key does on the screen after a death (the game goes on with the dead one unless told it hasn't started).
            if (Game.instance == null) return "{\"error\":\"no game has been played\"}";
            GameApplication.instance.mainScreen.didStart = false;
            GameApplication.SetScreen(new LoadingScreen("LOADING", Game.instance.getSaveSlot()));
            did = "begun again";
        } else if (ask.containsKey("pause")) {
            // The game's pause menu, as Escape opens it in play.
            if (Game.instance == null || OverlayManager.instance == null) return "{\"error\":\"not playing\"}";
            OverlayManager.instance.push(new com.interrupt.dungeoneer.overlays.PauseOverlay());
            did = "paused";
        } else if (ask.containsKey("key")) {
            input.keyDown(Integer.parseInt(ask.get("key")));
            did = "key";
        } else if (ask.containsKey("type")) {
            for (char c : ask.get("type").toCharArray()) input.keyTyped(c);
            did = "typed";
        } else if (ask.containsKey("press") && stage != null) {
            Actor found = find(stage.getRoot(), ask.get("press"));
            if (found == null) return "{\"error\":\"nothing says that\",\"shown\":" + shown(stage) + "}";
            float part = ask.containsKey("at") ? Float.parseFloat(ask.get("at")) : 0.5f;
            Vector2 at = stage.stageToScreenCoordinates(found.localToStageCoordinates(new Vector2(found.getWidth() * part, found.getHeight() / 2f)));
            int mouse = ask.containsKey("button") ? Integer.parseInt(ask.get("button")) : 0;
            input.mouseMoved((int) at.x, (int) at.y);
            input.touchDown((int) at.x, (int) at.y, 0, mouse);
            input.touchUp((int) at.x, (int) at.y, 0, mouse);
            did = "pressed at " + (int) at.x + "," + (int) at.y;
        }
        return "{\"did\":" + DevServer.quote(did) + ",\"screen\":" + DevServer.quote(screen == null ? "none" : screen.getClass().getSimpleName()) + ",\"window\":" + (open != null || deathOpen != null || chooserOpen != null)
                + ",\"settings\":" + DevServer.quote(Settings.menu.write().trim().replace('\n', ' ')) + ",\"shown\":" + (stage == null ? "\"\"" : shown(stage)) + "}";
    }

    /** The button or label that says something, or the control on the line of that name ("Floors:"). */
    private static Actor find(Group group, String text) {
        boolean control = text.endsWith(":") && !text.startsWith("Custom Game");
        String want = control ? text.substring(0, text.length() - 1) : text;
        for (Actor a : group.getChildren()) {
            if (!a.isVisible()) continue;
            String says = a instanceof TextButton ? ((TextButton) a).getText().toString() : a instanceof Label ? ((Label) a).getText().toString() : null;
            if (says != null && (control ? says.trim().equals(want) : says.trim().startsWith(want))) return control && group.getChildren().size > 1 ? group.getChildren().get(1) : a;
            if (a instanceof Group && !(a instanceof TextButton)) {
                Actor in = find((Group) a, text);
                if (in != null) return in;
            }
        }
        return null;
    }

    private static String shown(Stage stage) {
        StringBuilder out = new StringBuilder();
        list(stage.getRoot(), out);
        return DevServer.quote(out.toString());
    }

    private static void list(Group group, StringBuilder out) {
        for (Actor a : group.getChildren()) {
            if (!a.isVisible()) continue;
            if (a instanceof TextButton) out.append('[').append(((TextButton) a).getText().toString().trim()).append("] ");
            else if (a instanceof Label) out.append(((Label) a).getText()).append(" | ");
            else if (a instanceof TextField) out.append('<').append(((TextField) a).getText()).append("> ");
            else if (a instanceof Group) list((Group) a, out);
        }
    }
}
