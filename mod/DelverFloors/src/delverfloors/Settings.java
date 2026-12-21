package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.generator.GenInfo;
import com.interrupt.dungeoneer.serializers.KryoSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * What a level of floors is made like: its style, how many floors, and the rest the player can choose (FloorsMenu).
 * The builders (Pit, Maze, Dungeon) are handed one. The ones a level was made with are saved beside it (ThingsSave), so
 * that it can be described again and its chase goes on as it was. What was last chosen in the menu is kept in
 * save/delverfloors-menu.txt.
 *
 * Everything left as it is when not set makes exactly the levels the tests were proved on.
 */
final class Settings {
    /** The styles: the game as it comes, the open pit, the downward maze, the castle, the stack of the game's own floors, the test tower. */
    static final String NORMAL = "normal", PIT = "pit", MAZE = "maze", CASTLE = "castle", DUNGEON = "dungeon", TOWER = "tower";
    /** What players call the outdoor level's run (Overworld.STYLE), one of the kinds of new game the main menu offers. */
    static final String ADVENTURE = "Adventure";
    /** The kinds of new game the main menu's New game window begins (FloorsMenu). */
    static final String START_DELVER = "delver", START_ADVENTURE = "adventure", START_CUSTOM = "custom";
    /**
     * Which of them was begun last, kept with the menu's settings: chosen for a controller next time, and a new co-op run
     * this PC hosts (Coop) is a Custom Game only after a Custom Game.
     */
    static String start = START_DELVER;
    /** The most floors the menu gives (more take minutes to start). */
    static final int MOST = 16;

    String style = TOWER;
    int floors = 8;
    /** The number the level is made from; used only when fixed, else a new one for each new game. */
    long seed;
    boolean seedFixed;
    /** "all" (the game's themes in order down the floors), or one of THEMES. */
    String theme = "all";
    /** How many of the game's monsters and things to find, against the usual number. */
    float monsters = 1f, loot = 1f;
    /** The light everywhere before any lamp, against the usual. */
    float light = 1f;
    /** The chase once the orb is taken: 0 none, 1 slow, 2 as proved, 3 relentless. */
    int chase = 2;
    /**
     * The maze: pieces of 17 squares a side (3, 4, 5), how it is laid (0 tangled, 1 mixed, 2 open), wells (0 none, 1 few, 2 many).
     * The castle: the same sizes, how many ways round there are between its rooms, and its halls two floors high.
     */
    int size = 4, tangle = 1, wells = 1;
    /** The maze: how many rooms, its own and the game's (0 few, 1 some, 2 many). The castle: how many of its rooms are the game's hand-made ones. */
    int chambers = 1;
    /**
     * Which way a maze is laid: 1 the first, of plain passages, which games saved with it must go on being; 2 with rooms;
     * 3 now, with our caverns (PitCaverns) reaching through the floors above and below; 4, on trial, with passages over
     * and under each other (CROSSOVER.md: each floor two parts, its decks over its own); 5, on trial, with bridges across
     * rooms and galleries along their walls as well; 6, on trial, laid in thin layers, two a floor (MazeLayers,
     * MazeLayersBuild; MAZE-LAYERS.md): the Custom Game window's Layered Maze, and the Adventure's mazes.
     */
    int maze = 3;
    /** Which way a castle is laid: 1 the first, all of our own rooms, which games saved with it go on being; 2 with the game's hand-made rooms among them (CastleRooms), about a third of a floor; 3 most of its rooms the game's, side by side (CastlePlan.grid). */
    int castle = 3;
    /** The way a Layered Maze is laid (Settings.maze): in thin layers. */
    static final int LAYERED = 6;

    /** Whether this is a maze laid in thin layers. */
    boolean layered() {
        return MAZE.equals(style) && maze >= LAYERED;
    }
    /** An Adventure: what a death is (OverworldDeath: one, found, safe). In the menu's settings, the rule last chosen. */
    String death = OverworldDeath.ONE;
    /**
     * An Adventure: whether it has the story (OverworldStory; STORY.md). 0 for one saved before there was one (no such
     * line in its settings): it goes on as it was. STORY for a new one.
     */
    int story;
    /** The story a new Adventure is given. */
    static final int STORY = 1;
    /** The dungeon: whether the game's room maker is used beside its hand-made pieces. */
    boolean rooms = true;

    static final String[] THEMES = {"all", "dungeon", "cave", "sewer", "ruins"};

    /** What the menu holds: what a new game is made with. */
    static Settings menu = new Settings();
    /** What the level being played was made with. */

    Settings copy() {
        Settings s = new Settings();
        s.read(write());
        return s;
    }

    /** The settings from the test options (Main). */
    static Settings fromOptions() {
        Settings s = new Settings();
        String level = System.getenv("DELVERFLOORS_LEVEL");
        s.style = PIT.equalsIgnoreCase(level) ? PIT : MAZE.equalsIgnoreCase(level) ? MAZE : CASTLE.equalsIgnoreCase(level) ? CASTLE : DUNGEON.equalsIgnoreCase(level) ? DUNGEON : Overworld.STYLE.equalsIgnoreCase(level) ? Overworld.STYLE : TOWER;
        s.floors = Main.number(System.getenv("DELVERFLOORS_FLOORS"), 8);
        s.rooms = !"0".equals(System.getenv("DELVERFLOORS_ROOMS"));
        if (Overworld.STYLE.equals(s.style)) s.story = STORY;   // a test's Adventure is a new one (DELVERFLOORS_SETTINGS="story=0": as before)
        String text = System.getenv("DELVERFLOORS_SEED");
        if (text != null && !text.trim().isEmpty()) {
            s.seedFixed = true;
            s.seed = seedOf(text.trim());
        }
        // Any other setting for a test, as it is written in a file: "monsters=2;theme=cave".
        String more = System.getenv("DELVERFLOORS_SETTINGS");
        if (more != null) s.read(more.replace(';', '\n'));
        s.tidy();
        return s;
    }

    /** A seed typed in: a number as it is, anything else by its letters. */
    static long seedOf(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException notNumber) {
            return text.hashCode();
        }
    }

    /** The settings for a new level: these, with a seed of its own if none is fixed. */
    Settings forNewLevel() {
        Settings s = copy();
        if (!s.seedFixed) s.seed = Math.abs(System.nanoTime() % 1000000L);
        return s;
    }

    /** Brings every value inside what the builders can make. */
    void tidy() {
        floors = Math.max(1, Math.min(DUNGEON.equals(style) ? 32 : MOST, floors));
        monsters = Math.max(0f, Math.min(4f, monsters));
        loot = Math.max(0f, Math.min(4f, loot));
        light = Math.max(0f, Math.min(5f, light));
        chase = Math.max(0, Math.min(3, chase));
        size = Math.max(3, Math.min(5, size));
        tangle = Math.max(0, Math.min(2, tangle));
        wells = Math.max(0, Math.min(2, wells));
        chambers = Math.max(0, Math.min(2, chambers));
        castle = Math.max(1, Math.min(3, castle));
        boolean known = false;
        for (String t : THEMES) known |= t.equals(theme);
        if (!known) theme = "all";
        if (!OverworldDeath.known(death)) death = OverworldDeath.ONE;
        story = Overworld.STYLE.equals(style) ? Math.max(0, Math.min(STORY, story)) : 0;
    }

    String write() {
        return "style=" + style + "\nfloors=" + floors + "\nseed=" + seed + "\nseedFixed=" + seedFixed + "\ntheme=" + theme + "\nmonsters=" + monsters
                + "\nloot=" + loot + "\nlight=" + light + "\nchase=" + chase + "\nsize=" + size + "\ntangle=" + tangle + "\nwells=" + wells + "\nchambers=" + chambers + "\nmaze=" + maze + "\ncastle=" + castle + "\nrooms=" + rooms + "\ndeath=" + death + "\nstory=" + story + "\n";
    }

    /** Takes in what write wrote; a line that makes no sense is left out. */
    void read(String text) {
        boolean castles = false, way = false;   // a castle written down before there were two ways to lay one is of the first
        for (String line : text.split("[\\r\\n]+")) {
            int eq = line.indexOf('=');
            if (eq < 0) continue;
            String key = line.substring(0, eq).trim(), value = line.substring(eq + 1).trim();
            try {
                castles |= key.equals("style") && value.equals(CASTLE);
                way |= key.equals("castle");
                if (key.equals("style")) style = value;
                else if (key.equals("floors")) floors = Integer.parseInt(value);
                else if (key.equals("seed")) seed = Long.parseLong(value);
                else if (key.equals("seedFixed")) seedFixed = Boolean.parseBoolean(value);
                else if (key.equals("theme")) theme = value;
                else if (key.equals("monsters")) monsters = Float.parseFloat(value);
                else if (key.equals("loot")) loot = Float.parseFloat(value);
                else if (key.equals("light")) light = Float.parseFloat(value);
                else if (key.equals("chase")) chase = Integer.parseInt(value);
                else if (key.equals("size")) size = Integer.parseInt(value);
                else if (key.equals("tangle")) tangle = Integer.parseInt(value);
                else if (key.equals("wells")) wells = Integer.parseInt(value);
                else if (key.equals("chambers")) chambers = Integer.parseInt(value);
                else if (key.equals("maze")) maze = Integer.parseInt(value);
                else if (key.equals("castle")) castle = Integer.parseInt(value);
                else if (key.equals("rooms")) rooms = Boolean.parseBoolean(value);
                else if (key.equals("death")) death = value;
                else if (key.equals("story")) story = Integer.parseInt(value);
            } catch (NumberFormatException wrong) {
                Main.log("settings: left out " + line);
            }
        }
        if (castles && !way) castle = 1;
    }

    // ---- the menu's file

    private static FileHandle file() {
        return Game.getFile("save/delverfloors-menu.txt");
    }

    /**
     * What was last chosen in the menu; the first time, the pit of 8 floors, and Delver as it comes last begun. A file from
     * before the New game window, which had no start, said normal Delver by its style.
     */
    static void loadMenu() {
        Settings s = new Settings();
        s.style = NORMAL;
        start = START_DELVER;
        try {
            if (file().exists()) {
                String text = file().readString("UTF-8");
                s.read(text);
                start = NORMAL.equals(s.style) ? START_DELVER : START_CUSTOM;
                for (String line : text.split("[\\r\\n]+")) {
                    String v = line.startsWith("start=") ? line.substring(6).trim() : null;
                    if (START_DELVER.equals(v) || START_ADVENTURE.equals(v) || START_CUSTOM.equals(v)) start = v;
                }
            }
        } catch (Exception problem) {
            Main.log("could not read the menu's settings: " + problem);
        }
        if (!(PIT.equals(s.style) || MAZE.equals(s.style) || CASTLE.equals(s.style) || DUNGEON.equals(s.style))) s.style = PIT;
        s.tidy();
        s.floors = Math.min(MOST, s.floors);
        s.castle = new Settings().castle;   // a new game's castle is always laid the newest way
        menu = s;
    }

    static void saveMenu() {
        menu.tidy();
        try {
            FileHandle f = file();
            if (ThingsSave.safe(f)) f.writeString(menu.write() + "start=" + start + "\n", false, "UTF-8");
        } catch (Exception problem) {
            Main.log("could not write the menu's settings: " + problem);
        }
    }

    /** One line saying what a new game will be. */
    String describe() {
        if (NORMAL.equals(style)) return "normal game";
        if (Overworld.STYLE.equals(style)) return ADVENTURE + ", " + OverworldDeath.title(death);
        return (layered() ? "Layered Maze" : styleName(style)) + ", " + floors + (floors == 1 ? " floor" : " floors");
    }

    static String styleName(String style) {
        return PIT.equals(style) ? "Pit" : MAZE.equals(style) ? "Maze" : CASTLE.equals(style) ? "Castle" : DUNGEON.equals(style) ? "Dungeon" : NORMAL.equals(style) ? "Normal" : "Tower";
    }

    // ---- what the builders ask

    /**
     * The game's level each floor is made like: its theme, its room maker, its depth. All the generated levels of the
     * game in order, spread over the floors (round says: gone through again and again instead, as the dungeon does).
     * With one theme chosen, only that theme's, but each floor as deep in the dungeon (dungeonLevel) as it would be.
     */
    List<Level> templates(boolean round) {
        Array<Level> all = new Array<Level>();
        for (Level l : Game.buildLevelLayout()) if (l.generated) all.add(l);
        if (all.size == 0) throw new IllegalStateException("the game's list of levels has no generated ones");
        Array<Level> of = new Array<Level>();
        for (Level l : all) if (ofTheme(l.theme)) of.add(l);
        if (of.size == 0) {
            Main.log("no level of the game has the theme " + theme + ": all are used");
            of = all;
        }
        List<Level> out = new ArrayList<Level>();
        for (int k = 0; k < floors; k++) {
            int t = round ? k % all.size : Math.min(all.size - 1, k * all.size / floors);
            Level l = (Level) KryoSerializer.copyObject(of.size == all.size ? all.get(t) : of.get(k % of.size));
            l.dungeonLevel = all.get(t).dungeonLevel;
            out.add(l);
        }
        return out;
    }

    private boolean ofTheme(String name) {
        if ("all".equals(theme)) return true;
        String t = name == null ? "" : name.toUpperCase(Locale.ROOT);
        boolean cave = t.contains("CAVE"), sewer = t.contains("SEWER"), ruins = t.contains("UNDEAD") || t.contains("TEMPLE") || t.contains("RUIN");
        return "cave".equals(theme) ? cave : "sewer".equals(theme) ? sewer : "ruins".equals(theme) ? ruins : !cave && !sewer && !ruins;
    }

    /**
     * More or fewer monsters and things to find: the game's markers for them, taken out or doubled on a free square
     * beside, before the game makes what they stand for. As it is at 1, with no dice rolled.
     */
    void apply(Level level, long seed) {
        if (monsters == 1f && loot == 1f) return;
        Random dice = new Random(seed);
        Array<EditorMarker> out = new Array<EditorMarker>();
        for (EditorMarker m : level.editorMarkers) {
            float by = m.type == GenInfo.Markers.monster ? monsters : m.type == GenInfo.Markers.loot ? loot : 1f;
            int n = by == 1f ? 1 : (int) by + (dice.nextFloat() < by - (int) by ? 1 : 0);
            for (int i = 0; i < n; i++) {
                if (i == 0) {
                    out.add(m);
                    continue;
                }
                for (int tries = 0; tries < 12; tries++) {
                    int x = m.x + dice.nextInt(5) - 2, y = m.y + dice.nextInt(5) - 2;
                    com.interrupt.dungeoneer.tiles.Tile from = level.getTileOrNull(m.x, m.y), t = level.getTileOrNull(x, y);
                    if (x == m.x && y == m.y || from == null || !Dungeon.standable(t) || Math.abs(t.floorHeight - from.floorHeight) > 0.6f) continue;
                    out.add(new EditorMarker(m.type, x, y));
                    break;
                }
            }
        }
        level.editorMarkers = out;
    }
}
