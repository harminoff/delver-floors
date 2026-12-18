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
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.GameApplication;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.overlays.WindowOverlay;
import com.interrupt.dungeoneer.screens.BaseScreen;
import com.interrupt.dungeoneer.screens.LoadingScreen;
import com.interrupt.dungeoneer.screens.MainMenuScreen;
import com.interrupt.dungeoneer.screens.OverlayWrapperScreen;
import com.interrupt.dungeoneer.ui.SpinnerButton;
import com.interrupt.dungeoneer.ui.UiSkin;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Delver Floors in the game's own main menu: a button under the save slots says what a new game will be, and opens a
 * window, made of the game's own menu parts, where it is chosen: the style, how many floors, and the rest (Settings).
 * It is for new games only. The player then picks an empty save slot, as always; a game already in a slot goes on as it
 * was, whatever the window says, and one begun again after a death is of the same kind as the one before it.
 *
 * Only in a player's copy, or a test with DELVERFLOORS_MENU (Main.MENU). No game class is changed: the button is added to the screen the game has
 * built, each time it builds it.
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
    private static TextButton button, adventureButton;
    /** The next new game, begun by the Adventure button, is an Adventure (the outdoor level), whatever Custom Game says. */
    static boolean adventure;
    private static AdventureWindow adventureOpen;
    private static Table slots;
    private static Field uiField, slotsField, entriesField, slotField;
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
                button = null;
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
        Settings normal = new Settings();
        normal.style = Settings.NORMAL;
        next = fromMenu || slot == Coop.RUN_SLOT ? Settings.menu.copy() : played != null ? played.copy() : normal;
        if (adventure && slot < MENU_SLOTS) next = adventureSettings();
        adventure = false;
        if (!Settings.NORMAL.equals(next.style)) screen.text = Overworld.STYLE.equals(next.style) ? "A new " + Settings.ADVENTURE : "Custom Game: " + next.describe();
        Main.log("a new game in slot " + slot + ": " + next.describe());
        if (Settings.NORMAL.equals(next.style)) return;
        Main.needed = true;
        // The game's first ever run in a slot starts its tutorial, empty-handed: say it has been seen, so the player
        // starts with the usual things. (The game reads this file a moment later, as it fades in.)
        FileHandle progress = Game.getFile("save/game_" + slot + ".dat");
        if (!progress.exists() && ThingsSave.safe(progress)) progress.writeString("{\n\"sawTutorial\": true\n}", false, "UTF-8");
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
            slotsField = field(MainMenuScreen.class, "buttonTable");
            entriesField = field(BaseScreen.class, "gamepadEntries");
        }
        if (button == null) {
            Stage stage = (Stage) uiField.get(screen);
            slots = (Table) slotsField.get(screen);
            if (stage == null || slots == null || slots.getStage() == null || slots.getChildren().size == 0) return;   // not built yet
            button = new TextButton(" Custom Game: " + (Settings.NORMAL.equals(Settings.menu.style) ? "off" : Settings.menu.describe()) + " ", UiSkin.getSkin().get(TextButton.TextButtonStyle.class));
            button.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    GameApplication.SetScreen(new OverlayWrapperScreen(new Window()));
                }
            });
            stage.addActor(button);
            adventureButton = new TextButton(" " + Settings.ADVENTURE + " ", UiSkin.getSkin().get(TextButton.TextButtonStyle.class));
            adventureButton.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    GameApplication.SetScreen(new OverlayWrapperScreen(new AdventureWindow()));
                }
            });
            stage.addActor(adventureButton);
            Main.log("the Custom Game and " + Settings.ADVENTURE + " buttons are on the main menu: " + Settings.menu.describe());
        }
        // A line of its own under the game's row of buttons, which other mods add theirs to. Gone while the menu asks
        // something (Erase), when that row is not shown.
        button.setVisible(slots.getStage() != null);
        adventureButton.setVisible(button.isVisible());
        if (!button.isVisible()) return;
        // Side by side, the Adventure first, between what the game has in that row at either side (its version number,
        // the Discord button); the Custom Game button says only its name if there is no room for what it is set to.
        Vector2 at = slots.localToStageCoordinates(new Vector2(slots.getWidth() / 2f, 0f));
        float y = Math.round(Math.max(4f, at.y - 24f));
        float[] room = {0f, button.getStage().getWidth()};
        room(button.getStage().getRoot(), y, y + 20f, at.x, room);
        String what = Settings.NORMAL.equals(Settings.menu.style) ? "off" : Settings.menu.describe();
        float wide = room[1] - room[0] - 12f;
        for (String says : new String[] {" Custom Game: " + what + " ", " Custom Game: " + what.split(",")[0] + " ", " Custom Game "}) {
            if (!button.getText().toString().equals(says)) button.setText(says);
            if (adventureButton.getPrefWidth() + 6f + button.getPrefWidth() <= wide) break;
        }
        button.setSize(button.getPrefWidth(), 20f);
        adventureButton.setSize(adventureButton.getPrefWidth(), 20f);
        float both = adventureButton.getWidth() + 6f + button.getWidth();
        float left = Math.round(Math.max(room[0] + 6f, Math.min(at.x - both / 2f, room[1] - 6f - both)));
        adventureButton.setPosition(left, y);
        button.setPosition(left + adventureButton.getWidth() + 6f, y);
        // The game makes its list of what a controller can reach anew with the menu; ours go last in it.
        @SuppressWarnings("unchecked")
        Array<BaseScreen.GamepadEntry> entries = (Array<BaseScreen.GamepadEntry>) entriesField.get(screen);
        for (BaseScreen.GamepadEntry entry : entries) if (entry.table == button) return;
        for (final TextButton b : new TextButton[] {adventureButton, button}) {
            entries.add(screen.new GamepadEntry(b, screen.new GamepadEntryListener() {
                @Override
                public void onPress() {
                    click(b);
                }
            }, screen.new GamepadEntryListener()));
        }
    }

    /**
     * The room in the row from y0 to y1 about x: room[0] is raised to the right edge of whatever the game has in that row
     * (over half of it, or of the row) to the left of x, room[1] lowered to the left edge of what is to the right. Buttons and words
     * count; ours do not, nor what fills the screen behind the menu.
     */
    private static void room(Group group, float y0, float y1, float x, float[] room) {
        for (Actor a : group.getChildren()) {
            if (!a.isVisible() || a == button || a == adventureButton) continue;
            boolean leaf = a instanceof com.badlogic.gdx.scenes.scene2d.ui.Button || !(a instanceof Group);
            if (!leaf) {
                room((Group) a, y0, y1, x, room);
                continue;
            }
            Vector2 lo = a.localToStageCoordinates(new Vector2(0f, 0f)), hi = a.localToStageCoordinates(new Vector2(a.getWidth(), a.getHeight()));
            float overlap = Math.min(hi.y, y1) - Math.max(lo.y, y0);
            if (overlap < Math.min(y1 - y0, hi.y - lo.y) / 2f || hi.x - lo.x <= 0f || hi.x - lo.x > group.getStage().getWidth() / 2f) continue;
            if ((lo.x + hi.x) / 2f < x) room[0] = Math.max(room[0], hi.x);
            else room[1] = Math.min(room[1], lo.x);
        }
    }

    /** What an Adventure is made as: the outdoor level, from a new seed each time. */
    static Settings adventureSettings() {
        Settings s = new Settings();
        s.style = Overworld.STYLE;
        s.seedFixed = false;
        return s;
    }

    /**
     * The Adventure button's window: an Adventure begins in the town, so there is nothing to choose but the save slot. An
     * empty one begins at once; one with a game in it must be erased first from the game's own menu.
     */
    static final class AdventureWindow extends WindowOverlay {
        AdventureWindow() {
            dimScreen = false;
        }

        @Override
        public void onShow() {
            super.onShow();
            ui.addListener(new InputListener() {
                @Override
                public boolean keyDown(InputEvent event, int keycode) {
                    if (keycode == 131 || keycode == 4) OverlayManager.instance.remove(AdventureWindow.this);   // Escape, or Back
                    return false;
                }
            });
            adventureOpen = this;
        }

        @Override
        public void onHide() {
            super.onHide();
            adventureOpen = null;
        }

        Stage ui() {
            return ui;
        }

        private Label label(String text, Color colour) {
            Label.LabelStyle style = new Label.LabelStyle(UiSkin.getSkin().get(Label.LabelStyle.class));
            style.fontColor = colour;
            Label l = new Label(text, style);
            l.setWrap(true);
            return l;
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

        @Override
        public Table makeContent() {
            buttonOrder.clear();
            buttonLabels.clear();
            Table content = new Table();
            content.add(label(Settings.ADVENTURE, Color.WHITE)).width(WIDTH).align(Align.left).padBottom(4f);
            content.row();
            content.add(label("You begin in a town under the open sky. Its elder has work for you, its folk post their troubles on a board, "
                    + "and the old ways under the hills lead down into the dark. Bring back what was lost, and the land opens further.", HINT)).width(WIDTH).padBottom(6f);
            content.row();
            for (int i = 0; i < MENU_SLOTS; i++) {
                final int slot = i;
                boolean used = Game.getFile("save/" + slot + "/player.dat").exists();
                if (used) {
                    content.add(label("Slot " + (slot + 1) + ": a game is saved here (erase it from the menu to use it)", DIM)).width(WIDTH).padTop(2f);
                } else {
                    TextButton b = button("Begin in slot " + (slot + 1), new Runnable() {
                        public void run() {
                            begin(slot);
                        }
                    });
                    content.add(b).width(WIDTH).height(18f).padTop(2f);
                    addGamepadButtonOrder(b, null);
                }
                content.row();
            }
            TextButton back = button("Back", new Runnable() {
                public void run() {
                    OverlayManager.instance.remove(AdventureWindow.this);
                }
            });
            content.add(back).align(Align.right).padTop(8f);
            addGamepadButtonOrder(back, null);
            return content;
        }

        /** A new Adventure in an empty slot, as the game's own play button starts a game there. */
        private void begin(int slot) {
            adventure = true;
            fromMenu = true;
            Main.log("a new " + Settings.ADVENTURE + " asked for, in slot " + slot);
            OverlayManager.instance.remove(this);
            GameApplication.SetScreen(new LoadingScreen("A new " + Settings.ADVENTURE, slot));
        }
    }

    private static void click(Actor actor) {
        for (EventListener l : actor.getListeners()) if (l instanceof ClickListener) ((ClickListener) l).clicked(new InputEvent(), 0f, 0f);
    }

    // ------------------------------------------------------------------------------------------------ the window

    private static final float WIDTH = 300f, NAME = 108f, CONTROL = 150f, READING = 34f;
    private static final Color HINT = new Color(0.82f, 0.82f, 0.82f, 1f), DIM = new Color(0.6f, 0.6f, 0.6f, 1f);

    /** A choice of a few things, each with its name. */
    private static final String[][] STYLES = {{Settings.PIT, "The Pit"}, {Settings.MAZE, "Downward Maze"}, {Settings.DUNGEON, "Stacked Dungeon"}, {Settings.NORMAL, "Normal Delver"}};
    private static final String[][] THEMES = {{"all", "All, by depth"}, {"dungeon", "Dungeon"}, {"cave", "Caves"}, {"sewer", "Sewers"}, {"ruins", "Ruins"}};
    private static final String[][] MONSTERS = {{"0.0", "None"}, {"0.5", "Few"}, {"1.0", "Normal"}, {"1.75", "Many"}, {"2.5", "Swarming"}};
    private static final String[][] LOOT = {{"0.5", "Scarce"}, {"1.0", "Normal"}, {"2.0", "Plenty"}};
    private static final String[][] LIGHT = {{"0.3", "Dark"}, {"1.0", "Normal"}, {"2.5", "Bright"}};
    private static final String[][] CHASE = {{"0", "Off"}, {"1", "Slow"}, {"2", "Normal"}, {"3", "Relentless"}};
    private static final String[][] SIZES = {{"3", "Small"}, {"4", "Medium"}, {"5", "Large"}};
    private static final String[][] TANGLES = {{"0", "Long and winding"}, {"1", "Mixed"}, {"2", "Open, many ways"}};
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

    static final class Window extends WindowOverlay {
        private final Map<Actor, String> hints = new IdentityHashMap<Actor, String>();
        private Label hint;
        private String hovered;
        private TextField seed;
        private com.badlogic.gdx.scenes.scene2d.ui.Skin skinThen = UiSkin.getSkin();
        private float laidOutW, laidOutH;
        /** A choice that changes which lines there are: the window is made again at the next tick, not inside its own button. */
        private boolean again;

        Window() {
            dimScreen = false;
        }

        @Override
        public void onShow() {
            super.onShow();
            ui.addListener(new InputListener() {
                @Override
                public boolean keyDown(InputEvent event, int keycode) {
                    if (keycode == 131 || keycode == 4) OverlayManager.instance.remove(Window.this);   // Escape, or Back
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
            super.makeLayout();
            stageTable.validate();
            // Drawn smaller, whole, where the game's UI size or a narrow screen leaves no room for it.
            laidOutW = ui.getWidth();
            laidOutH = ui.getHeight();
            Table frame = (Table) stageTable.getChildren().first();
            float w = frame.getPrefWidth(), h = frame.getPrefHeight();
            float scale = Math.min(1f, Math.min((laidOutW - 4f) / w, (laidOutH - 4f) / h));
            frame.setTransform(scale < 1f);
            frame.setOrigin(w / 2f, h / 2f);
            frame.setScale(scale);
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
            if (again || ui.getWidth() != laidOutW || ui.getHeight() != laidOutH) {
                again = false;
                takeSeed();
                makeLayout();
            }
            String say = hovered;
            if (say == null && gamepadSelectionIndex != null && gamepadSelectionIndex < buttonOrder.size) say = hints.get(buttonOrder.get(gamepadSelectionIndex));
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
            choose(lines, "Style", STYLES, s.style, new Taken() {
                public void take(String v) {
                    s.style = v;
                    again = true;
                }
            }, "What a new game is: an open pit, a maze going down, the game's own floors stacked up, or Delver as it comes.");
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
                line(lines, "Floors", floors, count, "How many floors down to the orb, 1 to " + Settings.MOST + ". More floors take longer to make when a new game starts.");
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
                choose(lines, "Looks", THEMES, s.theme, new Taken() {
                    public void take(String v) {
                        s.theme = v;
                    }
                }, "Which of the game's places the floors look like, with that place's monsters. They still get harder going down.");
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
                style.background = UiSkin.getSkin().getDrawable("down");
                style.cursor = pixel(Color.WHITE);
                style.cursor.setMinWidth(1f);
                style.selection = pixel(new Color(0.3f, 0.4f, 0.7f, 1f));
                seed = new TextField(s.seedFixed ? "" + s.seed : "", style);
                seed.setMessageText("new each time");
                seed.setMaxLength(9);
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
            TextButton done = button("Done", new Runnable() {
                public void run() {
                    OverlayManager.instance.remove(Window.this);
                }
            });
            TextButton usual = button("Defaults", new Runnable() {
                public void run() {
                    String style = s.style;
                    seed = null;
                    s.read(new Settings().write());
                    s.style = style;
                    again = true;
                }
            });
            foot.add(done).align(Align.left).expandX();
            foot.add(usual).align(Align.right);
            hints.put(done, "Keeps these and goes back. Then choose an empty save slot and play.");
            hints.put(usual, "Puts everything but the style back as it comes.");
            buttonOrder.add(done);
            buttonOrder.add(usual);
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

    private static com.badlogic.gdx.scenes.scene2d.utils.Drawable pixel(Color colour) {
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
        if (Settings.MAZE.equals(s.style)) return "A maze on every floor. Find the stairs down, take the orb at the bottom, and find your way back up and out.";
        if (Settings.DUNGEON.equals(s.style)) return "The game's own floors, one above another, joined by holes. No way back up: the way out is at the bottom.";
        return "New games are Delver as it comes.";
    }

    // ------------------------------------------------------------------------------------------------ for the tests

    static boolean handles(String path) {
        return path.equals("/menu");
    }

    /**
     * /menu[?press=text[&at=0..1][&button=0|1]|key=N|type=text|title=1|again=1]: works the menus as a player does, by the
     * mouse, at the place the thing is drawn, and says what is up and what is chosen.
     */
    static String dev(Map<String, String> ask) throws Exception {
        String did = "";
        Screen screen = GameApplication.instance == null ? null : GameApplication.instance.getScreen();
        Stage stage = open != null ? open.ui() : adventureOpen != null ? adventureOpen.ui() : screen instanceof BaseScreen && uiField != null ? (Stage) uiField.get(screen) : null;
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
        return "{\"did\":" + DevServer.quote(did) + ",\"screen\":" + DevServer.quote(screen == null ? "none" : screen.getClass().getSimpleName()) + ",\"window\":" + (open != null || adventureOpen != null)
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
