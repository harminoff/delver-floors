package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.editor.EditorMarker;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Prefab;
import com.interrupt.dungeoneer.entities.Stairs;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Progression;
import com.interrupt.dungeoneer.generator.DungeonGenerator;
import com.interrupt.dungeoneer.generator.GenInfo;
import com.interrupt.dungeoneer.generator.GenTheme;
import com.interrupt.dungeoneer.generator.GenTile;
import com.interrupt.dungeoneer.serializers.KryoSerializer;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.dungeoneer.tiles.TileData;
import com.interrupt.dungeoneer.tiles.TileMaterials;
import com.interrupt.managers.TileManager;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The second kind of level (DELVERFLOORS_LEVEL=dungeon): a stack of real Delver floors, each made by the game's own
 * generator, all in one level, joined by holes where the game would put its stairs.
 *
 *   DELVERFLOORS_FLOORS=N    how many floors (8 when not set, which is every generated floor of the game's dungeon)
 *   DELVERFLOORS_SEED=S      a number, so a run can be made again (a new one each run when not set; it is logged)
 *   DELVERFLOORS_ROOMS=0     leave out the generator's made-up rooms (see below), so every floor repeats exactly
 *
 * How the game makes a floor, and what is done here instead:
 *
 * - Which floors, in what order: the game's list of levels (Game.buildLevelLayout, from each theme's section.dat)
 *   goes Camp, Dungeon 1 and 2, The Well, Cave 1 and 2, Lost City, Sewer 1 and 2, The Breach, Ruins 1 and 2, the
 *   boss. The ones it generates are the eight Dungeon, Cave, Sewer and Ruins floors; the others are drawn by hand
 *   and loaded from files. Floor k here is the k-th generated one, round again after the eighth.
 * - The map: DungeonGenerator.MakeDungeon lays out a grid of 4 by 4 pieces of 17 squares (68 by 68), picks a
 *   hand-made piece for each from the theme's folders (a start, corners, halls, crossings, ends) or, by chance,
 *   has RoomGenerator make up a room, and puts doors between them. It is called as the game calls it, with a
 *   Random made from the seed. Its made-up rooms use a Random of their own that can't be reached from outside, so
 *   those rooms (and the game's own dice they roll) differ from run to run; DELVERFLOORS_ROOMS=0 leaves them out.
 * - The rest, as Level.load does for a generated level: the pieces' things sorted into the level's lists, the
 *   theme's surprises, prefabs, decorateLevel (the theme's texture painters and decorations), and
 *   addEntitiesFromMarkers (torches, monsters, loot, keys, doors, secrets and the stairs), all the game's own
 *   methods, called on a level as big as the whole stack so that everything is made where it will stay. Traps
 *   are scattered the way load does it.
 * - The stairs: the game puts its way up at the start piece's stair-up marker and its way down at one of the end
 *   pieces' exit markers, picked at random. Here each floor below the top is made a few times (CHOICES), and the
 *   map and the floor above's exit that keep the floors best lined up are kept; both ways become a hole (Links below). The game's stair things are taken out (using one would load
 *   another level). The other exit markers get a piece of loot, as in the game.
 *
 * The floors are then laid in a grid of parts of the map, each part a whole number of 17-square pieces, each floor
 * placed in its part so that its way up is the same local square as the way down of the floor above. Each floor is
 * moved down so that its highest ceiling is half a square (the slab) below the lowest floor of the floor above;
 * the band each floor is drawn in is split in the middle of that slab.
 */
final class Dungeon {
    /** Empty squares round each floor inside its part, so no light reaches across into the next part. */
    static final int MARGIN = 9;
    static final float SLAB = 0.5f;
    /** The widest a hole is made (in squares), where both floors are open enough. */
    static final int HOLE = 3;
    /** How many usable maps are made for each floor below the top, to pick the one that lines up best. */
    static final int CHOICES = 4;
    /** Parts are laid in rows no wider than this many squares (the game keys some things on x + 375 y). */
    static final int MAX_ROW = 370;

    /** The last dungeon built, for the dev server: what each floor is, where its links are, how long it took. */
    static Dungeon last;

    final long seed;
    final Level level;
    final Layout layout;
    final List<Floor> floors = new ArrayList<Floor>();
    final List<Link> links = new ArrayList<Link>();
    /** Where the player first stands: floor 0, local place and bearing. */
    float startX, startY, startBearing;
    long generateMillis, finishMillis, joinMillis;
    int copiedLights, unshadowedLights, clearedThings, shaftLights;

    /** One generated floor. */
    static final class Floor {
        int index;
        String name, theme, roomType;
        int dungeonLevel, attempts;
        long seed;
        Level made, work;
        int width, depth;
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE, shift;
        int offX, offY;
        int upX = -1, upY = -1;
        final List<int[]> downs = new ArrayList<int[]>();
        int downX = -1, downY = -1;
        int rooms, monsters, items, lights;
        String upKind = "";
        /** The generator's plan of the floor (its pieces of 17 squares, row by row), and our caverns put in for some. */
        GenTile[] tiles;
        final List<float[]> caverns = new ArrayList<float[]>();
        final List<String> cavernNames = new ArrayList<String>();
    }

    /** A hole between floor upper and the one below, in local squares, with places to test it from. */
    static final class Link {
        int upper, x, y, w, d;
        float upperFloor, lowerFloor, upperCeiling;
        int rimX = -1, rimY = -1, exitX = -1, exitY = -1;
    }

    private Dungeon(long seed, Level level, Layout layout) {
        this.seed = seed;
        this.level = level;
        this.layout = layout;
    }

    static Dungeon build(Settings settings) throws Exception {
        final long seed = settings.seed;
        final int FLOORS = settings.floors;
        final boolean ROOMS = settings.rooms;
        Main.log("making a dungeon of " + FLOORS + " floors with seed " + seed + (ROOMS ? "" : ", without made-up rooms"));
        long began = System.nanoTime();
        seedAll(mix(seed, 999, 0));
        List<Level> templates = settings.templates(true);
        int round = 0;
        for (Level l : Game.buildLevelLayout()) if (l.generated) round++;   // every generated level of the game, then again, deeper
        Progression progression = new Progression();

        // 1. Each floor's map, from the game's generator.
        List<Floor> floors = new ArrayList<Floor>();
        int[] ox = new int[FLOORS], oy = new int[FLOORS];
        for (int k = 0; k < FLOORS; k++) {
            Loading.floor("Digging", k, FLOORS);
            Floor f = new Floor();
            f.index = k;
            Level template = templates.get(k);
            f.work = template;
            f.theme = template.theme;
            f.roomType = template.roomGeneratorType;
            f.dungeonLevel = template.dungeonLevel + (k / round) * 8;
            f.name = (template.levelName == null ? f.theme : template.levelName) + (k >= round ? " (round " + (k / round + 1) + ")" : "");
            // 2. Lined up as they come: each floor's way up under one of the ways down of the floor above. Of the
            // first few usable maps (CHOICES), and of the floor above's exits, the pair that keeps this floor most
            // nearly under the top one (so the parts stay small: the time the game takes to set the level going
            // grows with its size), then where the widest hole fits on both floors (a square wider counts as 8 of
            // drift). The floor above's other exits get loot, as the game's do.
            Floor above = k > 0 ? floors.get(k - 1) : null;
            int bestScore = Integer.MIN_VALUE, usableMaps = 0;
            for (int attempt = 0; attempt < 40 && usableMaps < (k == 0 ? 1 : CHOICES); attempt++) {
                long tried = mix(seed, k, attempt);
                seedAll(tried);
                Level made;
                GenTile[] plan;
                try {
                    DungeonGenerator generator = new DungeonGenerator(new Random(tried), f.dungeonLevel);
                    made = generator.MakeDungeon(f.theme, ROOMS ? f.roomType : null, template.roomGeneratorChance, progression);
                    plan = genTiles(generator);
                } catch (Exception broken) {
                    Main.log("floor " + Layout.name(k) + ": the generator failed (" + broken + "), trying again");
                    continue;
                }
                Floor maybe = new Floor();
                if (!usable(maybe, made, k == 0, k == FLOORS - 1)) continue;
                usableMaps++;
                int score = 0, downX = -1, downY = -1;
                if (above != null) {
                    score = Integer.MIN_VALUE;
                    for (int[] d : above.downs) {
                        int drift = Math.max(Math.abs(ox[k - 1] + d[0] - maybe.upX), Math.abs(oy[k - 1] + d[1] - maybe.upY));
                        int[] hole = widestHole(squaresOf(above.made, 0, 0), squaresOf(made, d[0] - maybe.upX, d[1] - maybe.upY), d[0], d[1]);
                        int s = (hole == null ? 0 : hole[2]) * 8 - drift;
                        if (s > score) {
                            score = s;
                            downX = d[0];
                            downY = d[1];
                        }
                    }
                }
                if (score <= bestScore) continue;
                bestScore = score;
                f.made = made;
                f.tiles = plan;
                f.seed = tried;
                f.attempts = attempt + 1;
                f.upX = maybe.upX;
                f.upY = maybe.upY;
                f.upKind = maybe.upKind;
                f.downs.clear();
                f.downs.addAll(maybe.downs);
                if (above != null) {
                    above.downX = downX;
                    above.downY = downY;
                    ox[k] = ox[k - 1] + downX - f.upX;
                    oy[k] = oy[k - 1] + downY - f.upY;
                }
            }
            if (f.made == null) throw new IllegalStateException("floor " + Layout.name(k) + " (" + f.theme + "): no usable map in 40 tries");
            progression.markDungeonAreaAsSeen(f.theme);
            f.width = f.made.width;
            f.depth = f.made.height;
            measureHeights(f);
            floors.add(f);
        }
        long generated = System.nanoTime();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (int k = 0; k < FLOORS; k++) {
            minX = Math.min(minX, ox[k]);
            minY = Math.min(minY, oy[k]);
            maxX = Math.max(maxX, ox[k] + floors.get(k).width);
            maxY = Math.max(maxY, oy[k] + floors.get(k).depth);
        }
        int partW = up17(maxX - minX + 2 * MARGIN), partD = up17(maxY - minY + 2 * MARGIN);
        int cols = Math.max(1, Math.min(FLOORS, MAX_ROW / partW)), rows = (FLOORS + cols - 1) / cols;
        int bigW = cols * partW, bigH = rows * partD;
        int[] originX = new int[FLOORS], originY = new int[FLOORS], width = new int[FLOORS], depth = new int[FLOORS];
        for (int k = 0; k < FLOORS; k++) {
            Floor f = floors.get(k);
            f.offX = ox[k] - minX + MARGIN;
            f.offY = oy[k] - minY + MARGIN;
            originX[k] = (k % cols) * partW;
            originY[k] = (k / cols) * partD;
            width[k] = partW;
            depth[k] = partD;
        }

        // 3. Heights: each floor moved down below the one above, with a slab between.
        float[] split = new float[FLOORS - 1], cross = new float[FLOORS - 1];
        for (int k = 0; k + 1 < FLOORS; k++) {
            Floor f = floors.get(k), below = floors.get(k + 1);
            below.shift = f.shift + f.low - below.high - SLAB;
            split[k] = f.shift + f.low - SLAB / 2f;
            cross[k] = split[k];
        }

        // 3b. Our caverns, full depth, in place of some of the generator's rooms (Dungeon.caverns).
        caverns(seed, floors, split);

        // 4. Finish each floor where it will stay, as the game finishes a generated level.
        Goal goal = new Goal();
        goal.depths = new int[FLOORS];
        for (Floor f : floors) goal.depths[f.index] = f.dungeonLevel;
        placeOrb(floors.get(FLOORS - 1), goal);
        for (Floor f : floors) {
            Loading.floor("Furnishing", f.index, FLOORS);
            finish(settings, f, originX[f.index], originY[f.index], bigW, bigH, partW, partD, floors);
        }
        long finished = System.nanoTime();

        // 5. One level, the floors joined.
        Level level = Finishing.blank(bigW, bigH);
        for (Floor f : floors) {
            int x0 = originX[f.index], y0 = originY[f.index];
            for (int y = y0; y < y0 + partD; y++) {
                for (int x = x0; x < x0 + partW; x++) {
                    Tile t = f.work.getTileOrNull(x, y);
                    if (t != null) level.setTile(x, y, t);
                }
            }
            level.entities.addAll(f.work.entities);
            level.non_collidable_entities.addAll(f.work.non_collidable_entities);
            level.static_entities.addAll(f.work.static_entities);
        }
        Level top = floors.get(0).work;
        level.levelName = "Custom Game: Dungeon";
        level.theme = top.theme;
        level.dungeonLevel = top.dungeonLevel;
        level.darkness = top.darkness;
        level.fogColor.set(top.fogColor);
        level.fogStart = top.fogStart;
        level.fogEnd = top.fogEnd;
        level.viewDistance = Math.max(top.viewDistance, 20f);
        level.skyLightColor.set(top.skyLightColor);
        level.shadowColor.set(top.shadowColor);
        level.music = top.music;
        level.actionMusic = top.actionMusic;
        level.ambientSound = top.ambientSound;
        level.ambientSoundVolume = top.ambientSoundVolume;
        // The game sends wandering monsters of the level's theme to wherever the player is; one theme for every
        // floor would be wrong, so none are sent (the floors' own monsters are all there).
        level.spawnMonsters = false;
        level.spawnEncounterDuringChase = false;

        Layout layout = new Layout(originX, originY, width, depth, split, cross);
        List<float[]> deep = new ArrayList<float[]>();
        for (Floor f : floors) for (float[] c : f.caverns) deep.add(new float[] {f.index, f.offX + c[0], f.offY + c[1], 17, c[2], c[3]});
        layout.pieceBands = layout.bandsOf(deep);
        Dungeon dungeon = new Dungeon(seed, level, layout);
        dungeon.floors.addAll(floors);
        for (int k = 0; k + 1 < FLOORS; k++) dungeon.join(floors.get(k), floors.get(k + 1));
        int n = dungeon.links.size();
        int[] lf = new int[n], lx = new int[n], ly = new int[n], lw = new int[n], ld = new int[n];
        for (int i = 0; i < n; i++) {
            Link link = dungeon.links.get(i);
            lf[i] = link.upper;
            lx[i] = link.x;
            ly[i] = link.y;
            lw[i] = link.w;
            ld[i] = link.d;
        }
        layout.withLinks(lf, lx, ly, lw, ld);
        dungeon.shareLight();
        dungeon.lightShafts();
        dungeon.placeStart(floors.get(0), originX[0], originY[0]);
        // The floors can't be climbed back, so the way out is on the bottom floor too, by where the player lands.
        Floor last = floors.get(FLOORS - 1);
        goal.fromFloor = last.index;
        goal.fromX = FLOORS == 1 ? dungeon.startX : last.offX + last.upX + 0.5f;
        goal.fromY = FLOORS == 1 ? dungeon.startY : last.offY + last.upY + 0.5f;
        // As near as can be; else anywhere walked to from there; else anywhere walked to from the orb.
        int door = goal.placeDoor(level, last.index, originX[last.index], originY[last.index], partW, partD, goal.fromX, goal.fromY, 0f, 30, null);
        if (door < 0) door = goal.placeDoor(level, last.index, originX[last.index], originY[last.index], partW, partD, goal.fromX, goal.fromY, 0f, Integer.MAX_VALUE, null);
        if (door < 0 && goal.orbX >= 0) door = goal.placeDoor(level, last.index, originX[last.index], originY[last.index], partW, partD, goal.orbX + 0.5f, goal.orbY + 0.5f, 0f, Integer.MAX_VALUE, null);
        if (door < 0)
            Main.log("the dungeon: NO square for the way out");
        layout.kind = "dungeon";
        layout.seed = seed;
        layout.settings = settings;
        layout.goal = goal;
        if (settings.light > 1f) {
            float dim = 0.035f * settings.light;
            layout.ambient = new float[] {dim, dim, dim};
        }
        Main.log(goal.toString());
        long joined = System.nanoTime();
        dungeon.generateMillis = (generated - began) / 1000000L;
        dungeon.finishMillis = (finished - generated) / 1000000L;
        dungeon.joinMillis = (joined - finished) / 1000000L;
        for (Floor f : floors) {
            Main.log(String.format(Locale.ROOT, "floor %s: %s (%s, level %d), seed %d after %d tries, %d by %d at (%d, %d) in its part, "
                            + "heights %.2f to %.2f moved %.2f, way up %s (%d, %d), way down (%d, %d), %d monsters, %d items, %d lights",
                    Layout.name(f.index), f.name, f.theme, f.dungeonLevel, f.seed, f.attempts, f.width, f.depth, f.offX, f.offY,
                    f.low, f.high, f.shift, f.upKind, f.upX, f.upY, f.downX, f.downY, f.monsters, f.items, f.lights));
        }
        for (Floor f : floors) {
            for (int i = 0; i < f.caverns.size(); i++) {
                float[] c = f.caverns.get(i);
                String name = f.cavernNames.get(i), figures = PitCaverns.FIGURES.get(name);
                Main.log(String.format(Locale.ROOT, "floor %s: the cavern %s at local (%d, %d), from %.2f to %.2f%s", Layout.name(f.index), name,
                        f.offX + (int) c[0], f.offY + (int) c[1], c[2], c[3], figures == null ? "" : " (" + figures + ")"));
            }
        }
        for (Link link : dungeon.links) {
            Main.log(String.format(Locale.ROOT, "link %s to %s: %d by %d hole at local (%d, %d), floor %.2f above, %.2f below, crossing at %.2f",
                    Layout.name(link.upper), Layout.name(link.upper + 1), link.w, link.d, link.x, link.y, link.upperFloor, link.lowerFloor,
                    cross[link.upper]));
        }
        Main.log("the dungeon is " + bigW + " by " + bigH + " squares (" + cols + " by " + rows + " parts of " + partW + " by " + partD
                + "); made in " + dungeon.generateMillis + " ms, finished in " + dungeon.finishMillis + " ms, joined in " + dungeon.joinMillis + " ms");
        Dungeon.last = dungeon;
        return dungeon;
    }

    /** The generator's plan of the floor it made last: its pieces' kinds and ways, or null if it can't be read. */
    private static GenTile[] genTiles(DungeonGenerator generator) {
        try {
            java.lang.reflect.Field field = DungeonGenerator.class.getDeclaredField("genTiles");
            field.setAccessible(true);
            return (GenTile[]) field.get(generator);
        } catch (Exception unknown) {
            return null;
        }
    }

    /** How often a floor has one of our caverns. */
    static final float CAVERN_SHARE = 0.85f;

    /**
     * Our caverns (PitCaverns), full depth: on most floors one of the generator's rooms (a corner, a hall or a crossing,
     * never the start, an end or a room with a way down in it) is made one of our caverns with the same ways out, a
     * vault only where its ways leave wall enough for its shelf. The floors are already laid one under another, so it
     * goes only where every other floor it reaches is solid rock already (each floor's own heights were measured
     * without it), and not in a piece of the map with a hole going its way (a piece is drawn between the cavern's
     * heights, holes and all). A chasm's or a sinkhole's roof is kept under the floor above.
     */
    private static void caverns(long seed, List<Floor> floors, float[] split) {
        int count = floors.size();
        Random r = new Random(mix(seed, 370, 0));
        for (Floor f : floors) {
            int k = f.index;
            if (f.tiles == null || r.nextFloat() >= CAVERN_SHARE) continue;
            int size = (int) Math.round(Math.sqrt(f.tiles.length));
            List<Integer> order = new ArrayList<Integer>();
            for (int i = 0; i < f.tiles.length; i++) {
                GenTile g = f.tiles[i];
                if (g == null || g.type != GenTile.TileTypes.corner && g.type != GenTile.TileTypes.hall && g.type != GenTile.TileTypes.intersection
                        && g.type != GenTile.TileTypes.tri_intersection) continue;
                order.add(i);
            }
            java.util.Collections.shuffle(order, r);
            for (int i : order) {
                GenTile g = f.tiles[i];
                int x0 = (i % size) * 17, y0 = (i / size) * 17;
                if (holdsWay(f, x0, y0)) continue;
                List<String> kinds = new ArrayList<String>();
                if (PitCaverns.chasm() != null) kinds.add(PitCaverns.CHASM);
                kinds.add(PitCaverns.SINKHOLE);
                if (g.type == GenTile.TileTypes.corner) kinds.add(PitCaverns.VAULT);
                String kind = kinds.get(r.nextInt(kinds.size())), name = PitCaverns.name(kind, mix(seed, 371, k * 64 + i));
                Level piece = PitCaverns.make(name, g, Pit.band(f.theme));
                if (piece == null) continue;
                if (!PitCaverns.VAULT.equals(kind) && k > 0) {
                    float roof = split[k - 1] - f.shift - 0.05f;
                    for (Tile t : piece.tiles) if (t != null && !t.blockMotion && !t.renderSolid) Pit.clampTile(t, -1e9f, roof);
                }
                float[] e = PitCaverns.extent(piece);
                float low = e[0] + f.shift, high = e[1] + f.shift;
                boolean down = k + 1 < count && low < split[k], up = k > 0 && high > split[k - 1];
                boolean ok = true;
                for (int q = 0; q < count && ok; q++) {
                    if (q == k) continue;
                    float bandLow = q + 1 < count ? split[q] : -1e9f, bandHigh = q > 0 ? split[q - 1] : 1e9f;
                    if (low >= bandHigh - 0.01f || high <= bandLow + 0.01f) continue;
                    Floor o = floors.get(q);
                    ok = solid(o, f.offX + x0 - o.offX, f.offY + y0 - o.offY);
                }
                // No hole going the way it reaches in a piece of the map it is in (the holes are at the ways up and down).
                if (ok && down && f.downX >= 0) ok = !samePiece(f.offX + x0, f.offY + y0, f.offX + f.downX, f.offY + f.downY);
                if (ok && up && f.upX >= 0) ok = !samePiece(f.offX + x0, f.offY + y0, f.offX + f.upX, f.offY + f.upY);
                if (!ok) continue;
                Level made = f.made;
                for (int q = made.entities.size - 1; q >= 0; q--) {
                    Entity thing = made.entities.get(q);
                    if (thing != null && !(thing instanceof Door) && thing.x >= x0 && thing.x < x0 + 17 && thing.y >= y0 && thing.y < y0 + 17) made.entities.removeIndex(q);
                }
                for (int q = made.editorMarkers.size - 1; q >= 0; q--) {
                    EditorMarker m = made.editorMarkers.get(q);
                    if (m.x >= x0 && m.x < x0 + 17 && m.y >= y0 && m.y < y0 + 17) made.editorMarkers.removeIndex(q);
                }
                for (int y = 0; y < 17; y++) for (int x = 0; x < 17; x++) if (piece.getTileOrNull(x, y) == null) piece.setTile(x, y, Tile.NewSolidTile());
                piece.makeEntityIdsUnique("c" + k + "_" + i);
                made.paste(piece, x0, y0);
                f.caverns.add(new float[] {x0, y0, low, high});
                f.cavernNames.add(name);
                break;
            }
        }
    }

    /** Whether a floor's way up or one of its ways down is in its piece of 17 squares at (x0, y0). */
    private static boolean holdsWay(Floor f, int x0, int y0) {
        if (f.upX >= x0 - 2 && f.upX < x0 + 19 && f.upY >= y0 - 2 && f.upY < y0 + 19) return true;
        for (int[] d : f.downs) if (d[0] >= x0 - 2 && d[0] < x0 + 19 && d[1] >= y0 - 2 && d[1] < y0 + 19) return true;
        return false;
    }

    /** Whether a floor has nothing open in the 17 squares from (x0, y0) of its map. */
    private static boolean solid(Floor f, int x0, int y0) {
        for (int y = y0; y < y0 + 17; y++) for (int x = x0; x < x0 + 17; x++) if (open(f.made.getTileOrNull(x, y))) return false;
        return true;
    }

    /** Whether a place (with the 2 squares round it a hole may take) shares a piece of the map with a cavern at (x0, y0), local squares. */
    private static boolean samePiece(int x0, int y0, int x, int y) {
        for (int b = y - 2; b <= y + 2; b++) {
            for (int a = x - 2; a <= x + 2; a++) {
                int pa = Math.floorDiv(a, 17), pb = Math.floorDiv(b, 17);
                if (pa >= Math.floorDiv(x0, 17) && pa <= Math.floorDiv(x0 + 16, 17) && pb >= Math.floorDiv(y0, 17) && pb <= Math.floorDiv(y0 + 16, 17)) return true;
            }
        }
        return false;
    }

    /** The orb's place on the bottom floor: the square furthest to walk to from where the player lands, level ground round it. */
    private static void placeOrb(Floor f, Goal goal) {
        Level made = f.made;
        int sx = f.upX, sy = f.upY;
        for (EditorMarker m : made.editorMarkers) {
            if (sx >= 0) break;
            if (m.type == GenInfo.Markers.playerStart) {
                sx = m.x;
                sy = m.y;
            }
        }
        goal.orbFloor = f.index;
        if (sx < 0 || sy < 0) return;
        int[] steps = Goal.steps(made, 0, 0, f.width, f.depth, sx, sy, Integer.MAX_VALUE);
        int furthest = 0;
        for (int n : steps) furthest = Math.max(furthest, n);
        // Room over the head, how uneven the ground round it may be, and how many of the 9 squares there are ground: the
        // best there is in the further half of the floor (a cave has little flat ground), or else the furthest of any.
        float[][] tiers = {{1.2f, 0.05f, 9}, {1f, 0.15f, 9}, {0.9f, 0.3f, 7}, {0.8f, 0.35f, 4}, {0.75f, 0.5f, 1}};
        int best = -1;
        for (float[] tier : tiers) {
            int far = best < 0 ? 0 : steps[best];
            for (int i = 0; i < steps.length; i++) {
                int x = i % f.width, y = i / f.width;
                Tile at = steps[i] < 1 ? null : made.getTileOrNull(x, y);
                if (steps[i] <= far || !standable(at) || !at.hasRoomFor(tier[0])) continue;
                int level = 0;
                for (int b = -1; b <= 1; b++) {
                    for (int a = -1; a <= 1; a++) {
                        Tile t = made.getTileOrNull(x + a, y + b);
                        if (standable(t) && Math.abs(t.floorHeight - at.floorHeight) < tier[1] && !anything(made, Entity.class, x + a, y + b)) level++;
                    }
                }
                if (level < tier[2]) continue;
                best = i;
                far = steps[i];
            }
            if (best >= 0 && steps[best] * 2 >= furthest) break;
        }
        if (best < 0) {
            Main.log("the dungeon: NO place for the orb and its boss");
            return;
        }
        int x = best % f.width, y = best / f.width;
        for (int i = made.editorMarkers.size - 1; i >= 0; i--) {
            EditorMarker m = made.editorMarkers.get(i);
            if (Math.abs(m.x - x) <= 2 && Math.abs(m.y - y) <= 2) made.editorMarkers.removeIndex(i);
        }
        made.editorMarkers.add(new EditorMarker(GenInfo.Markers.boss, x, y));
        goal.orbX = f.offX + x;
        goal.orbY = f.offY + y;
    }

    /** Whether a generated map has what a floor here needs: a way up (but the top) and a way down (but the bottom). */
    private static boolean usable(Floor f, Level made, boolean top, boolean bottom) {
        f.downs.clear();
        f.upX = -1;
        int startX = -1, startY = -1;
        for (EditorMarker m : made.editorMarkers) {
            if (m.type == GenInfo.Markers.stairUp && f.upX < 0) {
                f.upX = m.x;
                f.upY = m.y;
            } else if (m.type == GenInfo.Markers.playerStart && startX < 0) {
                startX = m.x;
                startY = m.y;
            } else if ((m.type == GenInfo.Markers.exitLocation || m.type == GenInfo.Markers.stairDown) && open(made.getTileOrNull(m.x, m.y))) {
                f.downs.add(new int[] {m.x, m.y});
            }
        }
        f.upKind = "stair-up marker";
        if (f.upX < 0 && startX >= 0) {
            f.upX = startX;
            f.upY = startY;
            f.upKind = "player-start marker";
        }
        if (f.upX >= 0 && !open(made.getTileOrNull(f.upX, f.upY))) f.upX = -1;
        return (top || f.upX >= 0) && (bottom || !f.downs.isEmpty());
    }

    /** The lowest floor and the highest ceiling of the open squares of a floor's map, in its own heights. */
    private static void measureHeights(Floor f) {
        for (int y = 0; y < f.depth; y++) {
            for (int x = 0; x < f.width; x++) {
                Tile t = f.made.getTileOrNull(x, y);
                if (t == null || t.blockMotion || t.renderSolid) continue;
                if (t.floorHeight >= t.ceilHeight && t.getMinOpenHeight() <= 0f) continue;   // closed: drawn as a wall
                f.low = Math.min(f.low, t.getMinFloorHeight() - 0.4f);   // water is drawn and stood in below its floor
                f.high = Math.max(f.high, t.ceilHeight + Math.max(Math.max(t.ceilSlopeNE, t.ceilSlopeNW), Math.max(t.ceilSlopeSE, t.ceilSlopeSW)));
            }
        }
        if (f.low > f.high) {
            f.low = -0.5f;
            f.high = 0.5f;
        }
    }

    /** As Level.load finishes a generated level, but in a level the size of the whole stack, at the floor's place. */
    private static void finish(Settings settings, Floor f, int originX, int originY, int bigW, int bigH, int partW, int partD, List<Floor> floors) throws Exception {
        Level w = f.work;
        Level made = f.made;
        // Its heights moved down into its place in the stack, before anything is made from them.
        for (Tile t : made.tiles) {
            if (t == null) continue;
            t.floorHeight += f.shift;
            t.ceilHeight += f.shift;
        }
        for (Entity e : made.entities) if (e != null) e.z += f.shift;
        Finishing.paste(w, made, bigW, bigH, originX + f.offX, originY + f.offY, made.genTheme);
        seedAll(mix(f.seed, 7, 1));
        Random dice = new Random(mix(f.seed, 8, 1));
        Finishing.keepThings(w, dice);
        settings.apply(w, mix(f.seed, 9, 1));
        Finishing.Steps steps = Finishing.gameSteps(w);
        Array<Vector2> keepClear = steps.keepClear;

        // The game's stairs out: using them would load another level. The holes take their place.
        int stairs = removeAll(w, Stairs.class, -1, -1, 0, 0);
        int baseX = originX + f.offX, baseY = originY + f.offY;
        // The way down and the way up of the floors round this one, in this level's squares, kept clear of traps.
        if (f.downX >= 0) keepClear.add(new Vector2(baseX + f.downX, baseY + f.downY));
        if (f.index > 0 && f.upX >= 0) keepClear.add(new Vector2(baseX + f.upX, baseY + f.upY));
        // The stair places not used for the way down hold things worth finding, as in the game.
        Finishing.stairItems(w, steps.stairs, f.downX >= 0 ? new Vector2(baseX + f.downX, baseY + f.downY) : null, dice);
        Finishing.traps(w, originX, originY, partW, partD, steps, null, dice);
        for (Array<Entity> list : lists(w)) {
            for (Entity e : list) {
                if (e instanceof Monster) f.monsters++;
                else if (e instanceof Item) f.items++;
                if (e instanceof Light) f.lights++;
            }
        }
        if (stairs != 2 && f.index > 0 && f.index < floors.size() - 1) Main.log("floor " + Layout.name(f.index) + ": " + stairs + " stair things taken out");
        w.editorMarkers.clear();
        f.made = null;   // not needed any more; its tiles and things are in the work level
    }

    /** Makes the hole between floor f and the floor below, at f's way down (the same local square as below's way up). */
    private void join(Floor f, Floor below) {
        int k = f.index;
        int px = f.offX + f.downX, py = f.offY + f.downY;
        Link link = new Link();
        link.upper = k;
        // The widest square hole, up to HOLE, round the way down, open on both floors and clear of other links.
        int[] widest = widestHole(squaresOf(k), squaresOf(k + 1), px, py);
        if (widest != null) {
            link.x = widest[0];
            link.y = widest[1];
            link.w = widest[2];
            link.d = widest[2];
        } else {   // even the one square: the markers' squares are open, so take it as it is
            link.x = px;
            link.y = py;
            link.w = 1;
            link.d = 1;
        }
        int ax = layout.originX[k], ay = layout.originY[k], bx = layout.originX[k + 1], by = layout.originY[k + 1];
        Tile upperAt = level.getTileOrNull(ax + px, ay + py), lowerAt = level.getTileOrNull(bx + px, by + py);
        link.upperFloor = upperAt == null ? Float.NaN : upperAt.floorHeight;
        link.upperCeiling = upperAt == null ? Float.NaN : upperAt.ceilHeight;
        link.lowerFloor = lowerAt == null ? Float.NaN : lowerAt.floorHeight;
        // The same squares in both floors' parts: the floor below's floor, the floor above's ceiling.
        for (int y = link.y; y < link.y + link.d; y++) {
            for (int x = link.x; x < link.x + link.w; x++) {
                Tile upper = level.getTileOrNull(ax + x, ay + y), lower = level.getTileOrNull(bx + x, by + y);
                if (upper == null || lower == null) continue;
                Tile hole = Tile.copy(lower);
                hole.ceilHeight = upper.ceilHeight;
                hole.ceilSlopeNE = upper.ceilSlopeNE;
                hole.ceilSlopeNW = upper.ceilSlopeNW;
                hole.ceilSlopeSE = upper.ceilSlopeSE;
                hole.ceilSlopeSW = upper.ceilSlopeSW;
                hole.ceilTex = upper.ceilTex;
                hole.ceilTexAtlas = upper.ceilTexAtlas;
                level.setTile(bx + x, by + y, hole);
                level.setTile(ax + x, ay + y, Tile.copy(hole));
            }
        }
        // Nothing left standing in the hole or on the landing (monsters, barrels, loot), but the lights.
        clearedThings += removeAll(level, null, ax + link.x, ay + link.y, link.w, link.d);
        clearedThings += removeAll(level, null, bx + link.x, by + link.y, link.w, link.d);
        // Places to look from: a square at the rim on the floor above, and one beside the landing below.
        int[][] around = new int[4 * (link.w + 1)][];
        int n = 0;
        for (int i = 0; i < link.w; i++) {
            around[n++] = new int[] {link.x + i, link.y - 1};
            around[n++] = new int[] {link.x + i, link.y + link.d};
            around[n++] = new int[] {link.x - 1, link.y + i};
            around[n++] = new int[] {link.x + link.w, link.y + i};
        }
        float bestUpper = -1, bestLower = -1;
        for (int i = 0; i < n; i++) {
            int x = around[i][0], y = around[i][1];
            float roomA = roomAround(level, ax + x, ay + y), roomB = roomAround(level, bx + x, by + y);
            Tile a = level.getTileOrNull(ax + x, ay + y), b = level.getTileOrNull(bx + x, by + y);
            if (standable(a) && Math.abs(a.floorHeight - link.upperFloor) < 0.36f && roomA > bestUpper) {
                bestUpper = roomA;
                link.rimX = x;
                link.rimY = y;
            }
            if (standable(b) && Math.abs(b.floorHeight - link.lowerFloor) < 0.36f && roomB > bestLower) {
                bestLower = roomB;
                link.exitX = x;
                link.exitY = y;
            }
        }
        links.add(link);
    }

    /** Squares by place: a floor's tiles, or null where a hole may not go. */
    interface Squares {
        Tile at(int x, int y);
    }

    /** Floor k's squares in the joined level, by local place: none at a door, outside its part, or by another link. */
    private Squares squaresOf(final int k) {
        return new Squares() {
            public Tile at(int x, int y) {
                if (x < 0 || y < 0 || x >= layout.width[k] || y >= layout.depth[k]) return null;
                for (Link other : links) {
                    if (Math.abs(other.upper - k) <= 1 && x >= other.x - 1 && x <= other.x + other.w && y >= other.y - 1 && y <= other.y + other.d) return null;
                }
                int mx = layout.originX[k] + x, my = layout.originY[k] + y;
                return anything(level, Door.class, mx, my) ? null : level.getTileOrNull(mx, my);
            }
        };
    }

    /** A generated map's squares, moved by (dx, dy): none at a door the generator put between pieces. */
    private static Squares squaresOf(final Level made, final int dx, final int dy) {
        return new Squares() {
            public Tile at(int x, int y) {
                int mx = x - dx, my = y - dy;
                for (Entity e : made.entities) if (e instanceof Door && (int) Math.floor(e.x) == mx && (int) Math.floor(e.y) == my) return null;
                return made.getTileOrNull(mx, my);
            }
        };
    }

    /**
     * The widest square hole (up to HOLE) that takes in (px, py), where every square is one a body can stand on in
     * both a and b, at one floor height in each (so its rim is even); the most nearly centred of that width. Returns
     * {x, y, width}, or null if not even the one square will do.
     */
    static int[] widestHole(Squares a, Squares b, int px, int py) {
        for (int size = HOLE; size >= 1; size--) {
            int[] best = null;
            int bestOff = Integer.MAX_VALUE;
            for (int y0 = py - size + 1; y0 <= py; y0++) {
                for (int x0 = px - size + 1; x0 <= px; x0++) {
                    int off = Math.abs(2 * (px - x0) - (size - 1)) + Math.abs(2 * (py - y0) - (size - 1));   // 0: (px, py) in the middle
                    if (off < bestOff && fits(a, x0, y0, size) && fits(b, x0, y0, size)) {
                        bestOff = off;
                        best = new int[] {x0, y0, size};
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static boolean fits(Squares s, int x0, int y0, int size) {
        Tile first = s.at(x0, y0);
        if (!standable(first)) return false;
        for (int y = y0; y < y0 + size; y++) {
            for (int x = x0; x < x0 + size; x++) {
                Tile t = s.at(x, y);
                if (!standable(t) || Math.abs(t.floorHeight - first.floorHeight) > 0.05f) return false;
            }
        }
        return true;
    }

    /**
     * Light at the links: every light whose reach touches a hole, on either floor, is put in both floors' parts at
     * the same place, and casts no shadows in either, so a body anywhere in the hole is lit the same whichever
     * part of the map it is in (the item the player holds is lit by the light where they really are).
     */
    private void shareLight() {
        int[] n = shareLight(level, layout, links);
        unshadowedLights = n[0];
        copiedLights = n[1];
    }

    static int[] shareLight(Level level, Layout layout, List<Link> links) {
        return shareLight(level, layout, links, k -> k + 1);
    }

    /** The same, a link joining floor upper to floor below.applyAsInt(upper) (the maze's lower parts, two apart: Maze). */
    static int[] shareLight(Level level, Layout layout, List<Link> links, java.util.function.IntUnaryOperator below) {
        int unshadowedLights = 0;
        List<Entity> copies = new ArrayList<Entity>();
        for (Link link : links) {
            for (Array<Entity> list : lists(level)) {
                for (Entity e : list) {
                    if (!(e instanceof Light)) continue;
                    Light l = (Light) e;
                    int floor = layout.floorAt(l.x, l.y), lower = below.applyAsInt(link.upper);
                    if (floor != link.upper && floor != lower) continue;
                    float lx = l.x - layout.originX[floor], ly = l.y - layout.originY[floor];
                    float dx = Math.max(0f, Math.max(link.x - lx, lx - (link.x + link.w)));
                    float dy = Math.max(0f, Math.max(link.y - ly, ly - (link.y + link.d)));
                    if (Math.sqrt(dx * dx + dy * dy) > l.range + 0.5f) continue;
                    int other = floor == link.upper ? lower : link.upper;
                    if (l.shadowTiles) unshadowedLights++;
                    l.shadowTiles = false;
                    Light copy = new Light(l.x + layout.shiftX(floor, other), l.y + layout.shiftY(floor, other), l.z, new Color(l.lightColor), l.range,
                            l.lightFullHeight, false);
                    copy.invertLight = l.invertLight;
                    copy.on = l.on;
                    copy.isActive = l.isActive;
                    copies.add(copy);
                }
            }
        }
        for (Entity copy : copies) level.non_collidable_entities.add(copy);
        return new int[] {unshadowedLights, copies.size()};
    }

    /**
     * A light or two in each hole, the same in both floors' parts, so the shaft can be seen from above and below
     * (the game's own lights are on the floors, and a deep shaft is otherwise black). They cast shadows: in the hole
     * itself both parts are open, so they light it the same in either.
     */
    private void lightShafts() {
        shaftLights = lightShafts(level, layout, links);
    }

    static int lightShafts(Level level, Layout layout, List<Link> links) {
        return lightShafts(level, layout, links, k -> k + 1);
    }

    /** The same, a link joining floor upper to floor below.applyAsInt(upper). */
    static int lightShafts(Level level, Layout layout, List<Link> links, java.util.function.IntUnaryOperator below) {
        int shaftLights = 0;
        Color colour = new Color(0.5f, 0.42f, 0.3f, 1f);   // dim: they are up to 3 squares apart, and add up
        for (Link link : links) {
            float cx = link.x + link.w / 2f, cy = link.y + link.d / 2f;
            // From a square under the floor above to a square and a half over the floor below, no more than 3 apart.
            float top = link.upperFloor - 1.0f, bottom = link.lowerFloor + 1.6f;
            int n = top <= bottom ? 1 : 1 + (int) Math.ceil((top - bottom) / 3f);
            float[] heights = new float[n];
            for (int i = 0; i < n; i++) heights[i] = n == 1 ? (link.upperFloor + link.lowerFloor) / 2f : top - (top - bottom) * i / (n - 1);
            for (int floor : new int[] {link.upper, below.applyAsInt(link.upper)}) {
                for (float h : heights) {
                    level.non_collidable_entities.add(new Light(layout.originX[floor] + cx, layout.originY[floor] + cy, h + 0.5f, new Color(colour), 3.5f, false, true));
                    shaftLights++;
                }
            }
        }
        return shaftLights;
    }

    /** The player starts on the top floor: at its player-start marker, or where the game's way up would be. */
    private void placeStart(Floor top, int originX, int originY) {
        Level w = top.work;
        if (w.playerStartX != null && w.playerStartY != null) {
            startX = w.playerStartX - originX + 0.5f;
            startY = w.playerStartY - originY + 0.5f;
        } else if (top.upX >= 0) {
            startX = top.offX + top.upX + 0.5f;
            startY = top.offY + top.upY + 0.5f;
        } else {
            startX = top.offX + top.downX + 0.5f;
            startY = top.offY + top.downY + 0.5f;
        }
        startBearing = 0f;
    }

    // ---- small helpers

    static long mix(long seed, int a, int b) {
        long h = seed * 0x9E3779B97F4A7C15L + a * 0xC2B2AE3D27D4EB4FL + b * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        return h & 0x7FFFFFFFFFFFL;
    }

    /** The game's own dice (Game.rand, and libGDX's, which the game's lists pick from), set from a seed. */
    static void seedAll(long seed) {
        Game.rand.setSeed(seed);
        MathUtils.random.setSeed(seed ^ 0x5DEECE66DL);
        // The managers that pick monsters, items and prefabs each keep dice of their own.
        Object[] managers = {Game.GetItemManager(), Game.GetMonsterManager(), com.interrupt.managers.EntityManager.instance};
        for (int i = 0; i < managers.length; i++) {
            if (managers[i] == null) continue;
            try {
                java.lang.reflect.Field dice = managers[i].getClass().getDeclaredField("random");
                dice.setAccessible(true);
                ((Random) dice.get(managers[i])).setSeed(seed + 31L * (i + 1));
            } catch (Exception none) {
                // Not there in this version of the game: those picks are not repeatable.
            }
        }
    }

    /** The dice seedAll reseeds: the game's, libGDX's, and the managers' own. */
    private static Random[] allDice() {
        Object[] managers = {Game.GetItemManager(), Game.GetMonsterManager(), com.interrupt.managers.EntityManager.instance};
        Random[] dice = new Random[2 + managers.length];
        dice[0] = Game.rand;
        dice[1] = MathUtils.random;
        for (int i = 0; i < managers.length; i++) {
            if (managers[i] == null) continue;
            try {
                java.lang.reflect.Field f = managers[i].getClass().getDeclaredField("random");
                f.setAccessible(true);
                dice[2 + i] = (Random) f.get(managers[i]);
            } catch (Exception none) {
                // Not there in this version of the game.
            }
        }
        return dice;
    }

    /** Where every die seedAll touches stands now, to be put back with restoreDice: making a pit to describe it must not change the game's own rolls. */
    static long[][] diceState() {
        Random[] dice = allDice();
        long[][] state = new long[dice.length][];
        for (int i = 0; i < dice.length; i++) {
            Random d = dice[i];
            if (d == null) continue;
            try {
                if (d instanceof com.badlogic.gdx.math.RandomXS128) {
                    com.badlogic.gdx.math.RandomXS128 x = (com.badlogic.gdx.math.RandomXS128) d;
                    state[i] = new long[] {x.getState(0), x.getState(1)};
                } else {
                    java.lang.reflect.Field seed = Random.class.getDeclaredField("seed"), have = Random.class.getDeclaredField("haveNextNextGaussian"),
                            next = Random.class.getDeclaredField("nextNextGaussian");
                    seed.setAccessible(true);
                    have.setAccessible(true);
                    next.setAccessible(true);
                    state[i] = new long[] {((java.util.concurrent.atomic.AtomicLong) seed.get(d)).get(), have.getBoolean(d) ? 1 : 0,
                            Double.doubleToRawLongBits(next.getDouble(d))};
                }
            } catch (Exception none) {
                state[i] = null;
            }
        }
        return state;
    }

    static void restoreDice(long[][] state) {
        Random[] dice = allDice();
        for (int i = 0; i < dice.length && i < state.length; i++) {
            Random d = dice[i];
            long[] s = state[i];
            if (d == null || s == null) continue;
            try {
                if (d instanceof com.badlogic.gdx.math.RandomXS128) ((com.badlogic.gdx.math.RandomXS128) d).setState(s[0], s[1]);
                else {
                    java.lang.reflect.Field seed = Random.class.getDeclaredField("seed"), have = Random.class.getDeclaredField("haveNextNextGaussian"),
                            next = Random.class.getDeclaredField("nextNextGaussian");
                    seed.setAccessible(true);
                    have.setAccessible(true);
                    next.setAccessible(true);
                    ((java.util.concurrent.atomic.AtomicLong) seed.get(d)).set(s[0]);
                    have.setBoolean(d, s[1] != 0);
                    next.setDouble(d, Double.longBitsToDouble(s[2]));
                }
            } catch (Exception none) {
                // Left as it is.
            }
        }
    }

    private static int up17(int n) {
        return (n + 16) / 17 * 17;
    }


    @SuppressWarnings("unchecked")
    static Array<Entity>[] lists(Level level) {
        return new Array[] {level.entities, level.non_collidable_entities, level.static_entities};
    }

    /** Takes out of a level every thing of a kind (null: everything but lights) in a rectangle of squares (w 0: anywhere). */
    static int removeAll(Level level, Class<?> kind, int x0, int y0, int w, int d) {
        int removed = 0;
        for (Array<Entity> list : lists(level)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e == null) continue;
                boolean match = kind == null ? !(e instanceof Light) : kind.isInstance(e);
                boolean inside = w == 0 || (e.x >= x0 && e.x < x0 + w && e.y >= y0 && e.y < y0 + d);
                if (match && inside) {
                    list.removeIndex(i);
                    removed++;
                }
            }
        }
        return removed;
    }

    private static boolean anything(Level level, Class<?> kind, int x, int y) {
        for (Array<Entity> list : lists(level)) {
            for (Entity e : list) if (kind.isInstance(e) && (int) Math.floor(e.x) == x && (int) Math.floor(e.y) == y) return true;
        }
        return false;
    }

    /** An open square with a floor (not a wall, closed, water or a pit). */
    static boolean open(Tile t) {
        return t != null && !t.blockMotion && !t.renderSolid && t.getMinOpenHeight() > 0.1f;
    }

    /** An open square a body can stand on: flat, dry, no pit, room to stand. */
    static boolean standable(Tile t) {
        if (!open(t) || !t.isFlat() || !t.hasRoomFor(0.75f)) return false;
        TileData data = TileManager.instance == null ? null : TileManager.instance.getDataForTile(t);
        return data == null || (!data.isWater && !data.darkenFloor);
    }

    /** How many of the 8 squares round one are open (to pick the roomiest place to look from). */
    private static float roomAround(Level level, int x, int y) {
        int n = 0;
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) if (open(level.getTileOrNull(x + dx, y + dy))) n++;
        return n;
    }
}
