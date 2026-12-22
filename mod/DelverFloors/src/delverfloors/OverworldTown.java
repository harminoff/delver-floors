package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.entities.triggers.TriggeredShop;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.EntityManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The town on the outdoor level: a cobbled square with a well, four streets out of it, houses along the streets with
 * their doors to the street, and the people: the elder by the well (who gives the quests, OverworldQuests), four traders
 * at the square's sides (the game's own shops), a bard.
 *
 * A house is a block of raised ground under a pitched roof (each square's corners its own), its sides drawn with the game's
 * plastered and timbered walls, each side its own picture (house). They can't be gone into: the game draws a wall from the
 * sky down to any roof that is lower than the sky (OVERWORLD.md).
 */
final class OverworldTown {
    /** The one who plays in the square, until the castle is the town's: then they play before its gate (OverworldCastle). */
    static final String MUSICIAN = "dfo-musician";

    /** Squares out from the middle to the end of each street, and to the side of the square. */
    static final int STREET = 14, SQUARE = 4;

    final OverworldLand land;
    final int tx, ty;
    final float g;
    final Random dice;
    final List<int[]> houses = new ArrayList<int[]>();
    int chimneys, gardens, hippedRoofs;
    float elderX, elderY;

    OverworldTown(OverworldLand land) {
        this.land = land;
        this.tx = land.townX;
        this.ty = land.townY;
        this.g = land.townGround;
        this.dice = new Random(Dungeon.mix(land.seed, 73, 0));
    }

    void build() {
        // The square and the streets, cobbled.
        for (int dy = -STREET; dy <= STREET; dy++) {
            for (int dx = -STREET; dx <= STREET; dx++) {
                boolean square = Math.abs(dx) <= SQUARE && Math.abs(dy) <= SQUARE;
                boolean street = Math.abs(dy) <= 1 || Math.abs(dx) <= 1;
                if (!square && !street) continue;
                land.flatAt(tx + dx, ty + dy, g, square ? 2 : land.roll(tx + dx, ty + dy, 70) < 0.25f ? 22 : 2, OverworldLand.TOWN);
            }
        }
        // Houses along both sides of each street, two to a side, some places left empty.
        int[][] arms = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] arm : arms) {
            for (int side = -1; side <= 1; side += 2) {
                int first = 6 + dice.nextInt(2), w = 3 + dice.nextInt(3), deep = 3 + dice.nextInt(2);
                if (dice.nextFloat() < 0.85f) house(arm, side, first, w, deep);
                int second = first + w + 1;
                if (second + 2 <= STREET && dice.nextFloat() < 0.6f) house(arm, side, second, Math.min(3 + dice.nextInt(2), STREET - second + 1), 3 + dice.nextInt(2));
            }
        }
        // The well in the middle, and the elder by it.
        land.prop("Misc Meshes", "Well", tx + 0.5f, ty + 0.5f, g, 0f, true);
        elderX = tx + 0.5f;
        elderY = ty + 2.2f;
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
        // The traders at the sides of the square, each with something of their trade beside them.
        trader("Joff", TriggeredShop.ShopType.weapons, "Weapons", "Blades and bows, for gold.", tx + SQUARE + 0.5f, ty - 2.5f, "Breakables", "Barrel");
        trader("Jeff", TriggeredShop.ShopType.armor, "Armour", "Mail and plate, for gold.", tx + SQUARE + 0.5f, ty + 3.5f, "Breakables", "Crate");
        trader("Magi", TriggeredShop.ShopType.potions, "Potions", "Draughts of every colour.", tx - SQUARE + 0.5f, ty - 2.5f, "Breakables", "Pot");
        trader("Hoody", TriggeredShop.ShopType.scrolls, "Scrolls", "Words that do things.", tx - SQUARE + 0.5f, ty + 3.5f, "Furniture", "Table");
        Entity musician = person("Guitar", tx - 1.5f, ty + 1.5f);
        if (musician != null) musician.id = MUSICIAN;
        land.prop("Furniture", "Stool", tx - 2.5f, ty + 1.5f, g, 0f, false);
        // Light: lamps over the square, and posts with lamps at the ends of the streets.
        for (int i = 0; i < 4; i++) {
            float lx = tx + 0.5f + (i % 2 == 0 ? -3f : 3f), ly = ty + 0.5f + (i < 2 ? -3f : 3f);
            land.level.entities.add(new Light(lx, ly, g + 1.6f, new Color(1f, 0.72f, 0.42f, 1f), 6.5f, false, false));
        }
        for (int[] arm : arms) {
            float px = tx + 0.5f + arm[0] * STREET + (arm[1] != 0 ? 2f : 0f), py = ty + 0.5f + arm[1] * STREET + (arm[0] != 0 ? 2f : 0f);
            int sx = (int) Math.floor(px), sy = (int) Math.floor(py);
            if (land.blocked[land.sq(sx, sy)]) continue;
            // A post (the game's upright beam, a unit high) with the torch on its side towards the street.
            land.prop("Misc Meshes", "Wood Beam", px, py, g, 0f, true);
            float ox = arm[1] != 0 ? -0.13f : 0f, oy = arm[0] != 0 ? -0.13f : 0f;
            land.level.entities.add(Pit.torch(px + ox, py + oy, g + 0.85f, new Color(1f, 0.62f, 0.3f, 1f)));
        }
    }

    /**
     * A house, as village houses are built: a long, low block with its eaves to the street and its door in the long side, so
     * the walls under the eaves are one storey and the door and windows show once; a roof pitched about 37 degrees, either
     * gabled (the ends rise to a point, plain timbered plaster with no window, as a gable is) or hipped (sloping on all four
     * sides, so every wall is one storey and can have windows); a stone chimney stack against one end on most; a garden
     * or a woodpile behind or beside some. Along the street from `first` for `w` squares, back from 3 for `deep`.
     */
    private void house(int[] arm, int side, int first, int w, int deep) {
        int ax = arm[0], ay = arm[1], px = -ay * side, py = ax * side;
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
        for (int a = first; a < first + w; a++) {
            for (int c = 3; c < 3 + deep; c++) {
                int x = tx + ax * a + px * c, y = ty + ay * a + py * c;
                if (land.blocked[land.sq(x, y)] || land.biome[land.sq(x, y)] == OverworldLand.TOWN) return;
                x0 = Math.min(x0, x);
                y0 = Math.min(y0, y);
                x1 = Math.max(x1, x);
                y1 = Math.max(y1, y);
            }
        }
        final boolean alongX = ay == 0;   // the ridge runs along the street
        final boolean hipped = w <= deep || dice.nextFloat() < 0.35f;
        final float eave = g + 1f, slope = 0.75f;
        final int bx0 = x0, by0 = y0, bx1 = x1 + 1, by1 = y1 + 1;
        int roof = dice.nextFloat() < 0.7f ? 54 : 13;
        int doorA = first + (w <= 3 ? 1 : 1 + dice.nextInt(w - 2));
        boolean plastered = dice.nextFloat() < 0.75f;
        int plain = plastered ? 39 : 43, window = 38;
        for (int a = first; a < first + w; a++) {
            for (int c = 3; c < 3 + deep; c++) {
                int x = tx + ax * a + px * c, y = ty + ay * a + py * c;
                float ne = roof(x, y, bx0, by0, bx1, by1, alongX, hipped, eave, slope), nw = roof(x + 1, y, bx0, by0, bx1, by1, alongX, hipped, eave, slope);
                float se = roof(x, y + 1, bx0, by0, bx1, by1, alongX, hipped, eave, slope), sw = roof(x + 1, y + 1, bx0, by0, bx1, by1, alongX, hipped, eave, slope);
                Tile t = land.raised(x, y, ne, nw, se, sw, roof, plain);
                // Each outer side its own picture: the street side windows and the door, the back windows and plain wall,
                // the ends plain if gabled (the wall there goes up into the roof), windows if hipped.
                if (c == 3) side(t, -px, -py, a == doorA ? 42 : window);
                if (c == 3 + deep - 1) side(t, px, py, land.roll(x, y, 71) < 0.55f ? window : plain);
                if (a == first) side(t, -ax, -ay, hipped && land.roll(x, y, 72) < 0.5f ? window : plain);
                if (a == first + w - 1) side(t, ax, ay, hipped && land.roll(x, y, 73) < 0.5f ? window : plain);
            }
        }
        houses.add(new int[] {x0, y0, x1, y1});
        // A stone chimney stack against one end, standing above the ridge.
        int end = dice.nextBoolean() ? first - 1 : first + w, mid = 3 + deep / 2;
        boolean chimney = false;
        if (dice.nextFloat() < 0.7f) {
            int cx = tx + ax * end + px * mid, cy = ty + ay * end + py * mid;
            if (free(cx, cy)) {
                float top = eave + slope * deep / 2f + (hipped ? 0.2f : 0.55f);
                land.raised(cx, cy, top, top, top, top, 4, 7);
                chimney = true;
            }
        }
        // A torch beside the door on some.
        int dx = tx + ax * doorA + px * 3, dy = ty + ay * doorA + py * 3;
        if (dice.nextFloat() < 0.6f) {
            float fx = dx + 0.5f - px * 0.56f + ax * 0.45f, fy = dy + 0.5f - py * 0.56f + ay * 0.45f;   // beside the door
            land.level.entities.add(Pit.torch(fx, fy, g + 0.75f, new Color(1f, 0.62f, 0.3f, 1f)));
        }
        // A woodpile against the other end, or a barrel or crate there.
        int other = end == first - 1 ? first + w : first - 1;
        int wx = tx + ax * other + px * (3 + deep - 1), wy = ty + ay * other + py * (3 + deep - 1);
        float r = dice.nextFloat();
        if (r < 0.4f && free(wx, wy)) land.prop("Misc Meshes", "Log", wx + 0.5f, wy + 0.5f, g, alongX ? 0f : 90f, true);
        else if (r < 0.75f && free(wx, wy)) land.prop("Breakables", dice.nextBoolean() ? "Barrel" : "Crate", wx + 0.5f, wy + 0.5f, g, 0f, true);
        // A garden behind some: rows of dug earth the length of the house.
        if (dice.nextFloat() < 0.45f) {
            for (int a = first; a < first + w; a++) {
                for (int c = 3 + deep; c < 3 + deep + 2; c++) {
                    int x = tx + ax * a + px * c, y = ty + ay * a + py * c;
                    if (!free(x, y) || Math.abs(land.mean(x, y) - g) > 0.05f) continue;
                    land.flatAt(x, y, g, (alongX ? x : y) % 2 == 0 ? 32 : 1, OverworldLand.BUILT);
                }
            }
            gardens++;
        }
        if (chimney) chimneys++;
        if (hipped) hippedRoofs++;
    }

    /** The height of a roof at a corner (cx, cy) of the house from (x0, y0) to (x1, y1): the eaves at the sides, rising to the ridge. */
    private static float roof(int cx, int cy, int x0, int y0, int x1, int y1, boolean alongX, boolean hipped, float eave, float slope) {
        float across = alongX ? Math.min(cy - y0, y1 - cy) : Math.min(cx - x0, x1 - cx);
        float along = alongX ? Math.min(cx - x0, x1 - cx) : Math.min(cy - y0, y1 - cy);
        return eave + slope * (hipped ? Math.min(across, along) : across);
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

    private boolean free(int x, int y) {
        return x > 0 && y > 0 && x < land.N - 1 && y < land.N - 1 && !land.blocked[land.sq(x, y)] && land.biome[land.sq(x, y)] != OverworldLand.TOWN && land.biome[land.sq(x, y)] != OverworldLand.BUILT;
    }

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

    /** A trader: one of the game's people, the game's shop to use them by, and a thing of their trade beside them. */
    private void trader(String name, TriggeredShop.ShopType type, String title, String description, float x, float y, String category, String thing) {
        person(name, x, y);
        TriggeredShop shop = new TriggeredShop();
        shop.shopType = type;
        shop.title = title;
        shop.description = description;
        shop.useVerb = "Trade";
        shop.triggerType = Trigger.TriggerType.USE;
        shop.triggersId = null;
        shop.triggerResets = true;
        shop.triggerResetTime = 0.4f;
        shop.collision.set(0.3f, 0.3f, 0.9f);
        shop.x = x;
        shop.y = y;
        shop.z = g + 0.5f;
        shop.id = OverworldQuests.SHOP + name;
        land.level.entities.add(shop);
        land.prop(category, thing, x + (x > tx ? 0f : 0f), y - 1f, g, 0f, true);
    }
}
