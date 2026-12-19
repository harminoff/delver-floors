package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Options;
import com.interrupt.dungeoneer.screens.GameScreen;

import java.io.File;
import java.lang.reflect.Field;
import java.util.Locale;

/**
 * Saving a level of floors and loading it back.
 *
 * The game saves a level as it is (its squares and everything in it), so the tower is saved by the game's own
 * save like any level, with the player wherever they are, possibly in another floor's part of the map. What the
 * game doesn't know is where the floors are: the Layout. That is written as plain numbers in a file of its own,
 * beside the game's save of that level:
 *
 *   save/<slot>/delverfloors/level-<number>[-<travel key>].txt
 *
 * whenever a level of floors becomes the one played (remember) and when the dev server saves (save). When the
 * game loads a level for which such a file exists, and the level's name and size match it, adopt makes it the
 * level of floors again (Layout.now, Main.tower) instead of building a new one. Any level that sets Layout.now
 * is saved this way, not only the tower.
 *
 * It writes only in the save folder of the game it runs in, and from a test never in a Steam install's.
 */
final class ThingsSave {
    private ThingsSave() {
    }

    /** The file for the level being played: save/<slot>/delverfloors/level-<number>[-<travel key>].txt. */
    static FileHandle fileFor(Game game) throws Exception {
        String key = game.player == null ? null : game.player.getCurrentTravelKey();
        String name = "level-" + levelNumber(game) + (key == null ? "" : "-" + key.replaceAll("[^A-Za-z0-9_-]", "_")) + ".txt";
        return Game.getFile("save/" + game.getSaveSlot() + "/delverfloors/" + name);
    }

    /** Writes the layout of the level being played beside its save. */
    static String remember(Game game) {
        Layout layout = Layout.now;
        if (layout == null || game == null || game.level == null) return null;
        try {
            FileHandle file = fileFor(game);
            if (!safe(file)) return null;
            file.writeString(write(layout, game.level), false, "UTF-8");
            return file.file().getAbsolutePath();
        } catch (Exception problem) {
            Main.log("could not write where the floors are: " + problem);
            return null;
        }
    }

    /** The game's own save (the level and the player), and the layout beside it. Returns what was written. */
    static String save(Game game) throws Exception {
        Things.releaseExperience();   // never saved with monsters' experience held off
        String layoutFile = remember(game);
        if (layoutFile == null) throw new IllegalStateException("the layout could not be written, so the game was not saved");
        game.level.needsSaving = true;
        game.save();
        File slot = Game.getFile("save/" + game.getSaveSlot()).file().getAbsoluteFile();
        return "{\"layout\":" + DevServer.quote(layoutFile) + ",\"saveFolder\":" + DevServer.quote(slot.getPath()) + "}";
    }

    /**
     * If the level the game has just loaded was saved as a level of floors, makes it so again and returns true.
     * Called before a new tower would be built (Main.install).
     */
    static boolean adopt(Main main, Game game) {
        try {
            FileHandle file = fileFor(game);
            if (!file.exists()) return false;
            Level level = game.level;
            Layout layout = read(file.readString("UTF-8"), level);
            if (layout == null) {
                Main.log("a layout was saved beside this level, but it doesn't fit it (another level?); building the tower");
                return false;
            }
            Layout.now = layout;
            main.tower = level;
            Player player = game.player;
            player.godMode = !Main.PLAY;
            player.ignoreStairs = true;
            // The game has already built the level's pieces for drawing. Marking the drawing dirty empties them, and
            // only a level marked changed builds them again (GlRenderer.Tesselate), so both, as for a new tower.
            level.isDirty = true;
            level.rendererDirty = true;
            GameScreen.resetDelta = true;
            if (Main.TEST) Options.instance.hideUI = !Main.PLAY;
            if (ThingsTest.WANTED) Things.frozen = true;   // the test's things hold still after loading, as after building
            Main.log("the saved tower is back: " + layout.floors + " floors from " + file.file().getName() + ", the player at "
                    + Main.where(player) + ", " + Things.all(level).size() + " things");
            return true;
        } catch (Exception problem) {
            Main.log("could not read where the floors are: " + problem);
            return false;
        }
    }

    static String write(Layout layout, Level level) {
        StringBuilder out = new StringBuilder();
        out.append("# Delver Floors: where each floor of this level is (Layout), beside the game's save of it\n");
        out.append("level ").append(level.levelName == null ? "" : level.levelName.replace('\n', ' ')).append('\n');
        out.append("size ").append(level.width).append(' ').append(level.height).append('\n');
        out.append("floors ").append(layout.floors).append('\n');
        numbers(out, "originX", layout.originX);
        numbers(out, "originY", layout.originY);
        numbers(out, "width", layout.width);
        numbers(out, "depth", layout.depth);
        numbers(out, "split", layout.split);
        numbers(out, "cross", layout.cross);
        numbers(out, "linkFloor", layout.linkFloor);
        numbers(out, "linkX", layout.linkX);
        numbers(out, "linkY", layout.linkY);
        numbers(out, "linkW", layout.linkW);
        numbers(out, "linkD", layout.linkD);
        if (layout.shownPieces != null) {
            out.append("shownPieces");
            for (long v : layout.shownPieces) out.append(' ').append(v);
            out.append('\n');
        }
        if (layout.pieceBands.length > 0) numbers(out, "pieceBands", layout.pieceBands);
        if (layout.anywhere != null) {
            int[] same = new int[layout.anywhere.length];
            for (int i = 0; i < same.length; i++) same[i] = layout.anywhere[i] ? 1 : 0;
            numbers(out, "storeys", same);
        }
        if (layout.ambient != null) numbers(out, "ambient", layout.ambient);
        if (!layout.kind.isEmpty()) out.append("kind ").append(layout.kind).append(' ').append(layout.seed).append('\n');
        if (layout.settings != null) out.append("settings ").append(layout.settings.write().trim().replace('\n', ';')).append('\n');
        if (layout.goal != null) out.append("goal ").append(layout.goal.write()).append('\n');
        return out.toString();
    }

    /** The layout in a file, or null if it is not for this level. */
    static Layout read(String text, Level level) {
        String name = null;
        int w = -1, h = -1, floors = -1;
        int[] ox = null, oy = null, wd = null, dp = null;
        int[] lf = new int[0], lx = new int[0], ly = new int[0], lw = new int[0], ld = new int[0];
        float[] split = null, cross = null, ambient = null, pieceBands = null;
        int[] storeys = null;
        long[] shown = null;
        String kind = "", settings = null, goal = null;
        long seed = 0;
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int space = line.indexOf(' ');
            String key = space < 0 ? line : line.substring(0, space), rest = space < 0 ? "" : line.substring(space + 1).trim();
            if (key.equals("level")) name = rest;
            else if (key.equals("size")) {
                String[] p = rest.split("\\s+");
                w = Integer.parseInt(p[0]);
                h = Integer.parseInt(p[1]);
            } else if (key.equals("floors")) floors = Integer.parseInt(rest);
            else if (key.equals("originX")) ox = ints(rest);
            else if (key.equals("originY")) oy = ints(rest);
            else if (key.equals("width")) wd = ints(rest);
            else if (key.equals("depth")) dp = ints(rest);
            else if (key.equals("split")) split = floats(rest);
            else if (key.equals("cross")) cross = floats(rest);
            else if (key.equals("linkFloor")) lf = ints(rest);
            else if (key.equals("linkX")) lx = ints(rest);
            else if (key.equals("linkY")) ly = ints(rest);
            else if (key.equals("linkW")) lw = ints(rest);
            else if (key.equals("linkD")) ld = ints(rest);
            else if (key.equals("settings")) settings = rest;
            else if (key.equals("goal")) goal = rest;
            else if (key.equals("ambient")) ambient = floats(rest);
            else if (key.equals("pieceBands")) pieceBands = floats(rest);
            else if (key.equals("storeys")) storeys = ints(rest);
            else if (key.equals("shownPieces")) {
                String[] p = rest.split("\\s+");
                shown = new long[p.length];
                for (int i = 0; i < p.length; i++) shown[i] = Long.parseLong(p[i]);
            } else if (key.equals("kind")) {
                String[] p = rest.split("\\s+");
                kind = p[0];
                seed = p.length > 1 ? Long.parseLong(p[1]) : 0;
            }
        }
        String levelName = level.levelName == null ? "" : level.levelName.replace('\n', ' ');
        if (name == null || !name.equals(levelName) || w != level.width || h != level.height) return null;
        Layout layout = new Layout(ox, oy, wd, dp, split == null ? new float[0] : split, cross == null ? new float[0] : cross)
                .withLinks(lf, lx, ly, lw, ld);
        if (shown != null && shown.length == layout.floors) layout.shownPieces = shown;
        if (ambient != null && ambient.length == 3) layout.ambient = ambient;
        if (pieceBands != null && pieceBands.length % 4 == 0) layout.pieceBands = pieceBands;
        if (storeys != null && storeys.length == layout.floors - 1) {
            boolean[] same = new boolean[storeys.length];
            for (int i = 0; i < same.length; i++) same[i] = storeys[i] != 0;
            layout.withStoreys(same);
        }
        layout.kind = kind;
        layout.seed = seed;
        layout.settings = new Settings();
        layout.settings.maze = 1;   // what a maze is when its file doesn't say: saved before there was another way
        if (settings != null) layout.settings.read(settings.replace(';', '\n'));
        else {
            // Saved before there were settings: what it was made with is its kind, its floors and its seed.
            layout.settings.style = kind;
            layout.settings.floors = layout.floors;
            layout.settings.seed = seed;
        }
        if (goal != null) layout.goal = Goal.read(goal, layout.floors);
        return layout.floors == floors ? layout : null;
    }

    private static void numbers(StringBuilder out, String key, int[] values) {
        out.append(key);
        for (int v : values) out.append(' ').append(v);
        out.append('\n');
    }

    private static void numbers(StringBuilder out, String key, float[] values) {
        out.append(key);
        for (float v : values) out.append(' ').append(String.format(Locale.ROOT, "%s", Float.toString(v)));
        out.append('\n');
    }

    private static int[] ints(String text) {
        if (text.isEmpty()) return new int[0];
        String[] p = text.split("\\s+");
        int[] v = new int[p.length];
        for (int i = 0; i < p.length; i++) v[i] = Integer.parseInt(p[i]);
        return v;
    }

    private static float[] floats(String text) {
        if (text.isEmpty()) return new float[0];
        String[] p = text.split("\\s+");
        float[] v = new float[p.length];
        for (int i = 0; i < p.length; i++) v[i] = Float.parseFloat(p[i]);
        return v;
    }

    /** The game's level number (not public in Game). */
    static int levelNumber(Game game) throws Exception {
        Field f = Game.class.getDeclaredField("levelNum");
        f.setAccessible(true);
        return f.getInt(game);
    }

    /** A test never writes in a Steam install's folder: only a copy of the game is tested. A player's copy does, as the game. */
    static boolean safe(FileHandle file) throws Exception {
        if (!Main.TEST) return true;
        String path = file.file().getCanonicalPath().toLowerCase(Locale.ROOT);
        if (path.contains("steamapps")) {
            Main.log("not writing in a Steam install's folder: " + path);
            return false;
        }
        return true;
    }
}
