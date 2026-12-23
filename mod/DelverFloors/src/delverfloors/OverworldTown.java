package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector3;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.ParticleEmitter;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredShop;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.EntityManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The town on the outdoor level: a cobbled square with a well, four streets out of it under arches, and round it an inn, a
 * hall with a bell in its tower, four shops with their traders at their counters, a forge, six houses, a barn, a field and
 * a pen of hens. Every building can be walked into. The elder (who gives the quests, OverworldQuests) sits by the fire in the
 * square with those the game has round its own (OverworldCamp);
 * who else lives here and what they do all day is OverworldFolk's.
 *
 * The buildings and the things in the streets are shapes of our own (meshes/dfo, made by tools/town/buildings.py) in our
 * own pictures. Each is put by its name (put); what the mod must know of it besides its shape (what stops a body, where
 * its lamps, its smoke and its rooms are, where somebody could stand or sit) is read from meshes/dfo/town.txt.
 *
 * A room is squares with a ceiling of their own: the game draws a wall from the sky down to a lower ceiling unless the
 * square under it is open sky to it, so a room's squares have the sky's wall picture (OverworldLand.SKY_WALL).
 */
final class OverworldTown {
    /** The one who plays in the square, until the castle is the town's: then they play before its gate (OverworldCastle). */
    static final String MUSICIAN = "dfo-musician";
    /** The town's record: a line to each place somebody can stand or sit. */
    static final String TOWN = "dfo-town";
    /** What is drawn as it is painted, in the picture of the land's sky (light); a hidden box of a wall or a counter. */
    private static final String PAINTED = "dfo-town-painted", WALL = "dfo-town-wall";

    private static final String FOLDER = "meshes/dfo/", LIT = "dfo_town.png", EVENING = "dfo_town_evening.png", NIGHT = "dfo_town_night.png";

    /** Squares out from the middle to the end of each street, and to the side of the square. */
    static final int STREET = 15, SQUARE = 4;
    /** Whoever keeps a counter or a stall stands on a step behind it, or only their hair would show. */
    static final float STEP = 0.24f;

    final OverworldLand land;
    final int tx, ty;
    final float g;
    final List<int[]> houses = new ArrayList<int[]>();
    int chimneys, gardens, hippedRoofs, shapes, boxes, lamps;
    float elderX, elderY;
    /** The inn to the east of the street and the hall to the west, for a pond in the north-east corner (OverworldWood.pond). */
    final boolean turned;
    /** Whether that corner is level enough for a pond. In a few lands neither is, and the pond is dug outside the town. */
    final boolean pond;
    private final StringBuilder places = new StringBuilder();

    OverworldTown(OverworldLand land) {
        this.land = land;
        this.tx = land.townX;
        this.ty = land.townY;
        this.g = land.townGround;
        this.turned = !OverworldWood.pondWest(land);
        this.pond = OverworldWood.pondFits(land);
    }

    void build() {
        ground();
        buildings();
        streets();
        gardens();
        // The fire in the square, and the elder at it with the rest of those the game has round its own (OverworldCamp).
        OverworldCamp.build(land, tx + 0.5f, ty + 0.5f, g);
        elderX = tx + 0.5f + OverworldCamp.X - 1.02f;
        elderY = ty + 0.5f + OverworldCamp.Y - 0.85f;
        person("Beardy", elderX, elderY);
        Trigger elder = new Trigger();
        elder.id = OverworldQuests.ELDER;
        elder.triggerType = Trigger.TriggerType.USE;
        elder.useVerb = "Talk to the elder";
        elder.triggersId = null;
        elder.triggerResets = true;
        elder.triggerResetTime = 0.4f;
        elder.hidden = true;
        elder.isSolid = true;
        elder.collision.set(0.3f, 0.3f, 0.9f);
        elder.x = elderX;
        elder.y = elderY;
        elder.z = g + 0.5f;
        elder.triggerValue = OverworldQuests.begin(land.o);
        land.level.entities.add(elder);
        // Where everybody can be, for the townsfolk (OverworldFolk).
        spots();
        Trigger record = new Trigger();
        record.id = TOWN;
        record.triggersId = null;
        record.hidden = true;
        record.isSolid = false;
        record.useVerb = "";
        record.collision.set(0.01f, 0.01f, 0.01f);
        record.x = tx + 0.5f;
        record.y = ty + 0.5f;
        record.z = g - 50f;
        record.triggerValue = places.toString();
        land.level.entities.add(record);
        Main.log(String.format(Locale.ROOT, "the town: %d buildings, %d shapes, %d boxes that stop a body, %d lamps%s", houses.size(), shapes, boxes, lamps, turned ? ", the inn to the east" : ""));
    }

    // ---- the ground

    /** Level ground of the town's own: the square and the streets cobbled, lanes of earth, the rest grass kept clear of trees. */
    private void ground() {
        for (int dy = -STREET; dy <= STREET; dy++) for (int dx = -STREET; dx <= STREET; dx++) {
            if (pond && dy <= -8 && (turned ? dx >= 8 : dx <= -8)) continue;   // the pond's corner, left as it is
            land.biome[land.sq(tx + dx, ty + dy)] = OverworldLand.BUILT;
        }
        // Kept for the pond, the last thing dug: a road out of the town, the woodlot or the castle's track took it in one land in four.
        if (pond) OverworldWood.keepCorner(land, true);
        for (int dy = -STREET; dy <= STREET; dy++) for (int dx = -STREET; dx <= STREET; dx++) {
            boolean square = Math.abs(dx) <= SQUARE && Math.abs(dy) <= SQUARE;
            if (square || Math.abs(dy) <= 1 || Math.abs(dx) <= 1) cobble(dx, dy, square);
        }
        for (int dx = -8; dx <= 8; dx++) cobble(dx, -5, false);   // before the inn and the hall
        for (int dx = 2; dx <= 8; dx++) cobble(side(dx), -6, false);
        // Lanes of earth: north by the hall to the house behind it, and east and west to the barn, the field and the pen.
        for (int dy = -12; dy <= -5; dy++) lane(side(9), dy);
        for (int dx = -13; dx <= 13; dx++) lane(dx, 9);
        for (int dy = 10; dy <= 14; dy++) lane(side(8), dy);
        for (int dy = 2; dy <= 8; dy++) for (int k = -1; k <= 1; k += 2) lane(9 * k, dy);
    }

    private int side(int dx) {
        return turned ? -dx : dx;
    }

    private float side(float dx) {
        return turned ? -dx : dx;
    }

    private void cobble(int dx, int dy, boolean square) {
        float r = land.roll(tx + dx, ty + dy, 70);
        boolean edge = !square && dx != 0 && dy != 0;
        land.flatAt(tx + dx, ty + dy, g, edge && r < 0.35f ? 12 : 2, OverworldLand.TOWN);
    }

    private void lane(int dx, int dy) {
        int i = land.sq(tx + dx, ty + dy);
        if (land.biome[i] == OverworldLand.TOWN || land.blocked[i]) return;
        land.flatAt(tx + dx, ty + dy, g, land.roll(tx + dx, ty + dy, 74) < 0.2f ? 49 : 48, OverworldLand.ROAD);
    }

    // ---- what stands where (places from the middle of the square, x east, y south)

    private void buildings() {
        put(turned ? "inn_east" : "inn", side(-4.5f), -8f, 'S');
        put("hall", side(5f), -9.5f, 'S');
        shop(put("potions", -7.5f, -3f, 'S'), null, TriggeredShop.ShopType.potions, "Potions", "Draughts of every colour.");
        shop(put("scrolls", 7.5f, -3f, 'S'), "Hoody", TriggeredShop.ShopType.scrolls, "Scrolls", "Words that do things.");
        shop(put("weapons", 6.5f, 4f, 'W'), null, TriggeredShop.ShopType.weapons, "Weapons", "Blades and bows, for gold.");
        shop(put("armour", -6.5f, 4f, 'E'), "Jeff", TriggeredShop.ShopType.armor, "Armour", "Mail and plate, for gold.");
        put("forge", 6f, 7.5f, 'S');
        // The houses, their roofs and walls dealt out by the seed.
        String[] kinds = {"cottage_thatch", "cottage_red", "cottage_slate", "cottage_moss", "cottage_thatch", "cottage_red"};
        int[] order = OverworldQuests.shuffled(land.seed + 9, kinds.length);
        Object[][] at = {{-12.5f, -3f, 'S'}, {12.5f, -3f, 'S'}, {side(12f), -10.5f, turned ? 'E' : 'W'}, {side(-4f), 12.5f, turned ? 'W' : 'E'}, {-12.5f, 3f, 'N'}, {12.5f, 3f, 'N'}};
        for (int k = 0; k < at.length; k++) put(kinds[order[k]], (Float) at[k][0], (Float) at[k][1], (Character) at[k][2]);
        put("barn", side(4.5f), 12f, turned ? 'E' : 'W');
        // The ways to the shops' and the houses' doors are roads to the land: nothing else is put there.
        for (int dx = 3; dx <= 4; dx++) for (int k = -1; k <= 1; k += 2) land.biome[land.sq(tx + dx * k, ty + 4)] = OverworldLand.ROAD;
    }

    private void streets() {
        put("well", 0f, 0f, 'S');
        put("stall_food", -2.9f, -3.6f, 'S');
        put("stall_bread", 3.9f, -2.5f, 'W');
        put("notices", 2.1f, -4.1f, 'S');   // where the board's notices are (OverworldBoard)
        put("gate", 0f, -14f, 'S');
        put("gate", 0f, 14f, 'S');
        put("gate", -15f, 0f, 'W');
        put("gate", 15f, 0f, 'E');
        // The old tree in the square, a bench round it.
        tree(-2.9f, 2.9f, 1.15f);
        put("ringbench", -2.9f, 2.9f, 'S');
        float[][] posts = {{-1.95f, -1.95f}, {4.2f, 1.85f}, {-4.25f, 1.7f}, {side(1.9f), -6.9f}, {1.95f, 5.2f}, {-1.95f, 8f}, {side(1.95f), -10.8f}, {-10f, 1.95f}, {10f, 1.95f}};
        for (float[] p : posts) put("lamppost", p[0], p[1], Math.abs(p[0]) > 5f ? 'N' : p[0] < 0f ? 'E' : 'W');   // each held out over the way
        put("pennants_9", 0f, 3.1f, 'S');
        put("pennants_4", side(0.5f), -7.6f, 'S');
        put("table_set", side(-2.8f), 5.9f, 'S');
        if (!turned) put("bench", -5.4f, -5.05f, 'S');   // (turned, it would be in the way to the inn's door)
        put("flowerbed", side(2.6f), -6.05f, 'S');
        put("flowerbed", side(7.4f), -6.05f, 'S');
        put("bench", side(8.3f), -5.4f, 'S');
        put("bench", -10f, -1.45f, 'S');
        put("sunflowers", 10f, -2.4f, 'S');
        put("cart", side(2.7f), 7.6f, 'S');
        put("woodpile", side(-4.6f), -11.0f, 'N');
        put("barrel", 8.1f, 7.2f, 'S');
        put("crates", 8.2f, 8.2f, 'S');
        put("trough", side(9.6f), 8.0f, 'S');
    }

    private void gardens() {
        // A field of wheat and cabbages with a scarecrow in it, fenced, open to the lane.
        for (int dx = -13; dx <= -8; dx++) for (int dy = 10; dy <= 13; dy++) {
            int x = side(dx);
            land.flatAt(tx + x, ty + dy, g, dx % 2 == 0 ? 32 : 1, OverworldLand.BUILT);
            land.blocked[land.sq(tx + x, ty + dy)] = true;
            if (dx == -10 && dy == 11) put("scarecrow", x, dy, 'S');
            else if (dx != -10) put(dx < -10 ? "wheat" : "cabbages", x, dy, 'S');
        }
        fence(-13.5f, 9.5f, -7.5f, 13.5f, -10f);
        gardens++;
        // The hens' pen, with a house for them.
        for (int dx = 10; dx <= 14; dx++) for (int dy = 10; dy <= 13; dy++) land.blocked[land.sq(tx + side(dx), ty + dy)] = true;
        fence(9.5f, 9.5f, 14.5f, 13.5f, 99f);
        put("coop", side(12.6f), 10.3f, 'S');
        put("strawbed", side(10.6f), 12.6f, 'S');
        // A kitchen garden behind the armourer's, hay by the barn, washing out to dry.
        for (int dy = 4; dy <= 6; dy++) {
            land.flatAt(tx - 10, ty + dy, g, 32, OverworldLand.BUILT);
            put("cabbages", -10f, dy, 'S');
        }
        put("washing", -12.6f, 6.4f, 'S');
        put("hay", side(7.1f), 10.4f, 'E');
        put("hay", side(7.1f), 13.4f, 'S');
        put("sunflowers", side(-6.2f), 13.2f, 'S');
        put("woodpile", 13f, 5.3f, 'S');
        put("barrel", -14.0f, 5.3f, 'S');
        float[][] trees = {{side(9.4f), -13.8f}, {side(-6.2f), -13.4f}, {side(-2.8f), -12.9f}, {side(11.6f), -6.8f}, {12.9f, 7.0f}, {side(-10.4f), -6.4f}, {side(14f), -6.2f}};
        for (int k = 0; k < trees.length; k++) if (land.roll(k, tx, 76) < 0.85f) tree(trees[k][0], trees[k][1], 0.9f + 0.2f * land.roll(k, ty, 77));
    }

    /** A fence round a place, with a gap in its north side at one square (99: none). */
    private void fence(float x0, float y0, float x1, float y1, float gap) {
        for (float x = x0 + 0.5f; x < x1; x++) {
            if (Math.abs(x - gap) > 0.1f) put("fence", side(x), y0, 'S');
            put("fence", side(x), y1, 'S');
        }
        for (float y = y0 + 0.5f; y < y1; y++) {
            put("fence", side(x0), y, 'E');
            put("fence", side(x1), y, 'E');
        }
    }

    /** The places somebody has a reason to be that belong to no shape. */
    private void spots() {
        spot("gate", "north", 0.9f, -12.5f, 0, -1);
        spot("gate", "south", -0.9f, 12.5f, 0, 1);
        spot("gate", "west", -13.4f, 0.8f, -1, 0);
        spot("gate", "east", 13.4f, -0.8f, 1, 0);
        spot("well", "well", 0.85f, 0.2f, -1, 0);
        spot("well", "well", -0.85f, -0.3f, 1, 0);
        spot("stand", "listen", -0.4f, 2.6f, 1, 0);
        spot("stand", "listen", 0.1f, 4.0f, 0.7f, -0.7f);
        spot("stand", "elder", -0.5f, 1.45f, 1, 0.2f);
        spot("stand", "square", 2.7f, -0.2f, 0, 1);
        spot("stand", "square", -3.2f, -1.2f, 1, 0);
        spot("stand", "tree", -1.7f, 2.9f, -1, 0);
        spot("stand", "tree", -2.9f, 4.1f, 0, -1);
        spot("board", "board", 1.4f, -3.2f, 0, -1);
        spot("board", "board", 2.8f, -3.2f, 0, -1);
        spot("flowers", "bed", side(2.6f), -5.3f, 0, -1);
        spot("flowers", "bed", side(6.7f), -5.3f, 0, -1);
        spot("flowers", "sunflowers", 10f, -1.7f, 0, -1);
        spot("field", "field", side(-10f), 10.1f, side(-1f), 0);
        spot("field", "field", side(-10f), 12.7f, side(1f), 0);
        spot("field", "field", -9.1f, 5f, -1, 0);
        spot("trough", "trough", side(9.6f), 7.3f, 0, 1);
        spot("pen", "pen", side(10.2f), 8.9f, 0, 1);
        spot("pen", "pen", side(12.4f), 8.9f, 0, 1);
        spot("wash", "wash", -12.6f, 5.6f, 0, 1);
        spot("pond", "pond", side(-11.2f), -7.6f, 0, -1);
        float[][] play = {{0f, 6.5f}, {1f, 10f}, {-1f, -7f}, {-6f, 0.5f}, {6.5f, -0.6f}, {11f, 0.6f}, {-11f, -0.4f}, {2.0f, -1.0f}, {-0.6f, 4.8f}, {1.2f, -2.2f}, {-6f, 9f}, {9f, 6f}, {0.8f, -11f}};
        for (float[] p : play) spot("play", "street", p[0], p[1], 0, 1);
        for (int k = 0; k < 8; k++) spot("peck", "pen", side(10.4f + 0.48f * k), 11.3f + 0.4f * (k * 5 % 4), k % 2 == 0 ? 1 : -1, 0);
    }

    private void spot(String kind, String of, float ox, float oy, float fx, float fy) {
        place(kind, of, tx + 0.5f + ox, ty + 0.5f + oy, fx, fy);
    }

    // ---- putting a shape

    /** What town.txt says of a shape: its size, whether it has the two kinds of face, and its notes. */
    private static final class Shape {
        int w, d;
        boolean lit, painted;
        final List<String[]> notes = new ArrayList<String[]>();
    }

    private static Map<String, Shape> read;

    private static Map<String, Shape> shapes() {
        if (read != null) return read;
        Map<String, Shape> all = new HashMap<String, Shape>();
        FileHandle f = Game.findInternalFileInMods(FOLDER + "town.txt");
        if (f == null || !f.exists()) {
            Main.log("the town's shapes are missing (" + FOLDER + "town.txt): is the mod's meshes folder there?");
            return all;
        }
        Shape now = null;
        for (String line : f.readString("UTF-8").split("\\r?\\n")) {
            String[] v = line.trim().split("\\s+");
            if (v.length == 0 || v[0].isEmpty() || v[0].startsWith("#")) continue;
            if ("building".equals(v[0])) {
                now = new Shape();
                now.w = Integer.parseInt(v[2]);
                now.d = Integer.parseInt(v[3]);
                now.lit = "1".equals(v[4]);
                now.painted = "1".equals(v[5]);
                all.put(v[1], now);
            } else if (now != null) now.notes.add(v);
        }
        read = all;
        return all;
    }

    /** Where a shape stands, turned: 0 facing south, 1 east, 2 north, 3 west. */
    private final class Placed {
        String name;
        Shape shape;
        float x, y;
        int turn;

        /** A place given from the shape's middle with its front to the south, in the map. */
        float[] at(float ax, float ay) {
            float[] r = way(ax, ay);
            return new float[] {x + r[0], y + r[1]};
        }

        float[] way(float ax, float ay) {
            switch (turn) {
                case 1: return new float[] {ay, -ax};
                case 2: return new float[] {-ax, -ay};
                case 3: return new float[] {-ay, ax};
                default: return new float[] {ax, ay};
            }
        }
    }

    private static float num(String[] v, int k) {
        return Float.parseFloat(v[k]);
    }

    /**
     * Puts one of the shapes with its middle so far from the square's, its front to one side: its two meshes (lit by the
     * game, and as painted), the boxes that stop a body, its lamps and smoke, its rooms' ceilings and floors.
     */
    private Placed put(String name, float ox, float oy, char face) {
        Shape s = shapes().get(name);
        if (s == null) return null;
        Placed p = new Placed();
        p.name = name;
        p.shape = s;
        p.x = tx + 0.5f + ox;
        p.y = ty + 0.5f + oy;
        p.turn = "SENW".indexOf(face);
        if (s.lit) mesh(p, FOLDER + name + ".obj", LIT, false);
        if (s.painted) mesh(p, FOLDER + name + "_day.obj", NIGHT, true);
        shapes++;
        boolean house = false, rooms = false;
        for (String[] v : s.notes) rooms |= "room".equals(v[0]);
        for (String[] v : s.notes) {
            if ("room".equals(v[0])) {
                room(p, v);
                house = !"forge".equals(name);
            } else if ("floor".equals(v[0])) floor(p, v);
            else if ("solid".equals(v[0])) solid(p, v);
            else if ("light".equals(v[0])) {
                float[] a = p.at(num(v, 1), num(v, 2));
                land.level.entities.add(new Light(a[0], a[1], g + num(v, 3), new Color(num(v, 4), num(v, 5), num(v, 6), 1f), num(v, 7), false, false));
                lamps++;
            } else if ("spot".equals(v[0])) {
                float[] a = p.at(num(v, 2), num(v, 3)), w = p.way(num(v, 4), num(v, 5));
                place(v[1], rooms ? name + "#" + houses.size() : name, a[0], a[1], w[0], w[1]);
            } else {
                float[] a = p.at(num(v, 1), num(v, 2));
                if ("smoke".equals(v[0])) chimneys++;
                // A hearth's flames are lit with the townsfolk: a picture that moves (OverworldFolk).
                if ("fire".equals(v[0])) place("fire", name, a[0], a[1], num(v, 3), 0f);
                else land.level.entities.add(emitter(v[0], a[0], a[1], g + num(v, 3)));
            }
        }
        if (house) {
            int w = p.turn % 2 == 0 ? s.w : s.d, d = p.turn % 2 == 0 ? s.d : s.w;
            int x0 = Math.round(p.x - w / 2f), y0 = Math.round(p.y - d / 2f);
            houses.add(new int[] {x0, y0, x0 + w - 1, y0 + d - 1});
        }
        return p;
    }

    /** A line of the town's record: what for, of which building, where, and the way one faces there (a fire: how high it is). */
    private void place(String kind, String of, float x, float y, float fx, float fy) {
        places.append(places.length() > 0 ? "\n" : "").append(String.format(Locale.ROOT, "%s|%s|%.2f|%.2f|%.2f|%.2f", kind, of, x, y, fx, fy));
    }

    private void mesh(Placed p, String file, String picture, boolean painted) {
        Model m = new Model(file, picture);
        m.x = p.x;
        m.y = p.y;
        m.z = g + 0.5f;
        m.rotation.z = p.turn * 90f;
        m.isSolid = false;
        m.isDynamic = false;
        m.receiveDecals = false;
        m.fullbrite = painted;
        if (painted) m.id = PAINTED;
        land.level.static_entities.add(m);
        land.props++;
    }

    /** Whether something solid that stays where it is (a stall, a bench, the well, a lamp) stands within that far of a place. */
    static boolean stands(Level level, float x, float y, float far) {
        for (int i = 0; i < level.static_entities.size; i++) {
            Entity e = level.static_entities.get(i);
            if (e.isSolid && Math.abs(e.x - x) < e.collision.x + far && Math.abs(e.y - y) < e.collision.y + far) return true;
        }
        return false;
    }

    /** The town's roofs in the picture for the light of a sky: the quiet's evening, or the night (OverworldStory.look). */
    static void light(Level level, boolean night) {
        for (int i = 0; i < level.static_entities.size; i++) {
            Entity e = level.static_entities.get(i);
            if (!PAINTED.equals(e.id) || !(e instanceof Model)) continue;
            ((Model) e).textureFile = night ? NIGHT : EVENING;
            if (e.drawable != null) e.updateDrawable();
        }
    }

    private void solid(Placed p, String[] v) {
        float[] a = p.at(num(v, 1), num(v, 2)), b = p.at(num(v, 3), num(v, 4));
        float x0 = Math.min(a[0], b[0]), y0 = Math.min(a[1], b[1]), x1 = Math.max(a[0], b[0]), y1 = Math.max(a[1], b[1]);
        Entity e = new Entity();
        e.id = WALL;
        e.artType = Entity.ArtType.hidden;
        e.hidden = true;
        e.isSolid = true;
        e.isDynamic = false;
        e.canStepUpOn = false;   // the player's step is 0.5, higher than a counter
        e.x = (x0 + x1) / 2f;
        e.y = (y0 + y1) / 2f;
        e.z = g + num(v, 5) + 0.5f;
        e.collision.set((x1 - x0) / 2f, (y1 - y0) / 2f, num(v, 6) - num(v, 5));
        land.level.static_entities.add(e);
        boxes++;
        // The squares it stands on: no road, tree, fire or strongbox there.
        for (int y = (int) Math.floor(y0 + 0.12f); y <= (int) Math.floor(y1 - 0.12f); y++) for (int x = (int) Math.floor(x0 + 0.12f); x <= (int) Math.floor(x1 - 0.12f); x++) {
            land.blocked[land.sq(x, y)] = true;
            land.clean[land.sq(x, y)] = true;
        }
    }

    /** Paving under a shape that has no room. */
    private void floor(Placed p, String[] v) {
        for (int j = (int) num(v, 2); j < (int) num(v, 4); j++) for (int i = (int) num(v, 1); i < (int) num(v, 3); i++) {
            float[] a = p.at(i + 0.5f - p.shape.w / 2f, j + 0.5f - p.shape.d / 2f);
            land.flatAt((int) Math.floor(a[0]), (int) Math.floor(a[1]), g, (int) num(v, 5), OverworldLand.BUILT);
        }
    }

    private void room(Placed p, String[] v) {
        float cx = p.shape.w / 2f, cy = p.shape.d / 2f;
        for (int j = (int) num(v, 2); j < (int) num(v, 4); j++) for (int i = (int) num(v, 1); i < (int) num(v, 3); i++) {
            float[] a = p.at(i + 0.5f - cx, j + 0.5f - cy);
            int x = (int) Math.floor(a[0]), y = (int) Math.floor(a[1]);
            Tile t = land.flatAt(x, y, g, (int) num(v, 6), OverworldLand.BUILT);
            t.ceilTex = (byte) num(v, 7);
            t.ceilHeight = g + num(v, 5);
            land.blocked[land.sq(x, y)] = true;
        }
    }

    private static ParticleEmitter emitter(String kind, float x, float y, float z) {
        ParticleEmitter e = new ParticleEmitter();
        e.x = x;
        e.y = y;
        e.z = z + 0.5f;
        e.particlesCollide = false;
        e.particlesFloat = true;
        e.particleDampenAmount = 1f;
        e.particleSpawnCount = 1;
        boolean steam = "steam".equals(kind);
        e.particleAtlas = "dust_puffs";
        e.particleStartTex = 0;
        e.particleEndTex = 2;
        e.particleColor = steam ? new Color(0.55f, 0.95f, 0.55f, 0.7f) : new Color(0.62f, 0.60f, 0.68f, 0.75f);
        e.particlesFullbrite = true;
        e.particleLifetime = steam ? 60f : 330f;
        e.particleRandomLifetime = steam ? 20f : 90f;
        e.particleSpawnInterval = steam ? 22f : 26f;
        e.particleSpread = new Vector3(0.05f, 0.05f, 0.02f);
        e.particleVelocity = new Vector3(steam ? 0f : 0.0022f, steam ? 0f : -0.0012f, steam ? 0.005f : 0.0075f);
        e.particleRandomVelocity = new Vector3(0.0012f, 0.0012f, 0.002f);
        e.particleStartScale = steam ? 0.35f : 0.5f;
        e.particleEndScale = steam ? 0.05f : 1.9f;
        e.spawnDistance = steam ? 12f : 46f;
        return e;
    }

    /** One of the game's trees, solid as the land's are. */
    private void tree(float ox, float oy, float size) {
        Model m = new Model("meshes/tree.obj");
        m.x = tx + 0.5f + ox;
        m.y = ty + 0.5f + oy;
        m.z = g + 0.5f;
        m.scale = size;
        m.isSolid = true;
        m.isDynamic = false;
        m.collision.set(0.2f, 0.2f, 2f);
        land.level.static_entities.add(m);
        land.blocked[land.sq((int) Math.floor(m.x), (int) Math.floor(m.y))] = true;
        land.o.trees++;
    }

    /**
     * The picture of a raised square's side facing (dx, dy). The game draws the side of a raised square, seen from the lower
     * one beside it, with the raised square's picture for the way from the lower one to it: from the square at y - 1 that is
     * north, at y + 1 south, at x + 1 west, at x - 1 east (Tesselator).
     */
    static void side(Tile t, int dx, int dy, int tex) {
        Byte b = (byte) tex;
        if (dy < 0) t.bottomNorthTex = b;
        else if (dy > 0) t.bottomSouthTex = b;
        else if (dx > 0) t.bottomWestTex = b;
        else t.bottomEastTex = b;
    }

    // ---- who is always in one place

    /** One of the game's people, standing. */
    private Entity person(String name, float x, float y) {
        Entity e = EntityManager.instance == null ? null : EntityManager.instance.getEntity("NPCs", name);
        if (e == null) return null;
        e.x = x;
        e.y = y;
        e.z = g + 0.5f;
        land.level.entities.add(e);
        land.blocked[land.sq((int) Math.floor(x), (int) Math.floor(y))] = true;
        return e;
    }

    /**
     * A trader behind the counter of their shop: one of the game's people (null: one of the town's own, OverworldFolk), and
     * the game's shop to use, which stands on the counter before them (the game's Use reaches 0.7).
     */
    private void shop(Placed p, String name, TriggeredShop.ShopType type, String title, String description) {
        if (p == null) return;
        for (String[] v : p.shape.notes) {
            if (!"spot".equals(v[0]) || !"keeper".equals(v[1])) continue;
            float[] a = p.at(num(v, 2), num(v, 3)), w = p.way(num(v, 4), num(v, 5));
            Entity trader = name == null ? null : person(name, a[0], a[1]);
            if (trader != null) trader.z += STEP;
            TriggeredShop shop = new TriggeredShop();
            shop.shopType = type;
            shop.title = title;
            shop.description = description;
            shop.useVerb = "Trade";
            shop.triggerType = Trigger.TriggerType.USE;
            shop.triggersId = null;
            shop.triggerResets = true;
            shop.triggerResetTime = 0.4f;
            shop.collision.set(0.35f, 0.35f, 0.9f);
            shop.x = a[0] + 0.55f * w[0];
            shop.y = a[1] + 0.55f * w[1];
            shop.z = g + 0.5f;
            shop.id = OverworldQuests.SHOP + title;
            land.level.entities.add(shop);
            return;
        }
    }
}
