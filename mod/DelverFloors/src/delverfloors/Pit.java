package delverfloors;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ArrayMap;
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
import com.interrupt.dungeoneer.generator.RoomGenerator;
import com.interrupt.dungeoneer.serializers.KryoSerializer;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.dungeoneer.tiles.TileData;
import com.interrupt.dungeoneer.tiles.TileMaterials;
import com.interrupt.managers.TileManager;
import com.interrupt.utils.JsonUtil;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The third kind of level (DELVERFLOORS_LEVEL=pit): one tall level round a big open shaft. Every floor is a ring of
 * rooms round the shaft; a path winds down the shaft's wall from each floor to the next, and the shaft can be
 * dropped down. DELVERFLOORS_FLOORS (8 when not set, 1 to 16) and DELVERFLOORS_SEED as for the dungeon.
 *
 * One floor's part of the map is 4 by 4 of the game's 17-square pieces (68 by 68):
 *
 * - The ring: the outer 12 pieces, a loop, each joined to the next at the middle of their shared side. Corners get
 *   the game's corner pieces; the side pieces are halls, or (one or two a side) three-way pieces whose third way
 *   opens onto the shaft. Each piece is, by a seeded choice, one of the game's hand-made pieces for the floor's
 *   theme (one whose heights fit the floor), turned as the game turns them, or a room made up by the game's
 *   RoomGenerator with its dice seeded. Doors as the game puts them. Nothing opens to the outside.
 * - The middle: the 2 by 2 pieces in the centre (34 by 34): the rim and the shaft, made here, square by square.
 *
 * Heights: floor k's rim is at W(k) = -0.5 - 7k (the game's floors are at -0.5). The band it is drawn in is
 * split SPLIT_BELOW (2.5) below its rim: pieces of the game's whose floors go deeper than that, or whose ceilings
 * reach the next band, are clamped (and those that fit are chosen first). The game's pits (squares that kill, drawn
 * at their floor) are kept as they are, clamped into the band with the rest.
 *
 * Big rooms, chosen before the rings (planBig): a floor may have one piece that goes well past its band, deeper (a
 * chasm, a sunken hall) or taller, kept whole. The floor below (or above) gives up the same slot: its squares there
 * are made rock, or its ceilings lowered, wherever they would meet the big room's air, and its things there are
 * taken out (giveUp). Each floor gives up at most one slot, never its own big room's, and the big room is drawn cut
 * to its own heights rather than the floor's band (Layout.pieceBands), so its depth is seen whole. A piece that
 * reaches that far is never cut down to a floor's band in the ring (reachesFar), unless there is nothing else.
 *
 * The middle is made from one description of every column of squares, for all floors at once: in floor k's band a
 * square is rock (SOLID), ground with air above it (GROUND), or open all the way down through the band (HOLE, the
 * shaft). A hole always has air or ground under it in the next band, never rock. Each floor's part of the map then
 * gets, at each square, the one stretch of air that reaches into its band, from the ground under it (however many
 * floors down) to the ceiling over it (however many floors up), clamped CLAMP beyond the band. So wherever a
 * square is open at a split it is open in both floors' parts there, the same tile; and where it is shut, it is
 * shut in both, with each face inside its own band. That is what makes the stack look solid.
 *
 * The shaft of floor k is a ring of noise round the middle, different on every floor. Path k (from floor k down to
 * floor k + 1) is an arc 3 squares wide hugging the shaft wall, its floor sloping evenly (0.3 a square at its
 * inner edge) from W(k) to W(k + 1). Its top part is ground in floor k's band, cut into the rim; its lower part is
 * ground in floor k + 1's band, open above (the shaft of floor k there reaches back to it), with a wall behind it
 * and a lip on its open side where the drop is deep; under the whole of it floor k + 1's rim is a ledge, which
 * catches a slip and is where the path lands. Each path starts 120 to 134 degrees of rim on from where the one
 * above came down, so every floor is a walk round the rim (or through the ring) between them.
 */
final class Pit {
    /**
     * The floors' parts touch (no gap of rock between them): setting a level going costs the game's path finding time
     * that grows with the square of the level's size, and a gap of 17 squares made 8 floors take 14.7 s. At most 16
     * floors: 12 took 33 s to set going, and 16 well over a minute. Parts are
     * placed so that parts side by side or one above the other in the map are at least two floors apart in height
     * when that can be done, so a light in one is too far, in height, to light the other's rooms.
     */
    static final int PIECE = 17, PART = 68, PITCH = PART, COLS = 4;
    /** Height from one floor's rim to the next; the band's split below the rim; the crossing below the split. */
    static final float DROP = 7f, SPLIT_BELOW = 2.5f, CROSS_BELOW = 0.6f;
    /** The middle: squares C0 to C1 - 1 each way; its centre point. */
    static final int C0 = 17, C1 = 51;
    static final float MID = 34f;
    /** The path: its outer edge from the centre, its width, the fall a square along its inner edge, its flat ends. */
    static final float RAMP_OUT = 13.8f, RAMP_W = 3.0f, RAMP_SLOPE = 0.3f, RAMP_FLAT = 1.3f;
    static final float RAMP_IN = RAMP_OUT - RAMP_W;
    /** Below a path the next floor's shaft is pulled in to leave a ledge this wide. */
    static final float PINCH = RAMP_IN - 2.4f;
    /** How far past its band a tile's floor or ceiling is kept (further is never seen, and costs walls). */
    static final float CLAMP = 3.5f;
    /** The least height of the lip along a path's inner side over the path: more than the game's step of 0.5. */
    static final float LIP = 0.64f;
    /** The share of ring pieces taken from the game's hand-made ones (the rest are made-up rooms). */
    static final float HANDMADE = 0.5f;
    static final byte OUT = 0, SOLID = 1, GROUND = 2, HOLE = 3;
    /**
     * What a square of the middle is (Floor.what): the rim; the lower part of the path from the floor above; this
     * floor's own path; a boulder; the start's tunnel; a way in from the ring; a lip; the fire at the place to rest; an
     * opening of a room onto the rim; a way's marker post; the spire.
     */
    static final byte RIM = 0, PATH_ABOVE = 1, PATH_OWN = 2, BOULDER = 3, TUNNEL = 4, EXIT = 5, LIP_SQUARE = 6, REST_FIRE = 7, OPENING = 8,
            MARKER = 9, SPIRE = 10;
    /** The arc each path takes (radians), from its length along its inner edge. */
    static final float SPAN = (DROP / RAMP_SLOPE + 2f * RAMP_FLAT) / RAMP_IN;

    static Pit last;

    final long seed;
    final int floors;
    Level level;
    Layout layout;
    final Floor[] floor;
    final float[] split, cross;
    float startX, startY, startBearing;
    int startFloorTunnel;
    /**
     * The goal: where the game's boss marker stands on the bottom floor (local square; -1 if none), which gives the
     * orb (QuestItem) and a boss beside it, as the game's own levels do (placeBoss).
     */
    int bossX = -1, bossY = -1;
    /**
     * The way out: the top floor's square made the game's exit door (ExitTile; -1 if none), the square in front of
     * it the player stands on to use it, and the bearing from there to the door (placeExit).
     */
    int exitX = -1, exitY = -1, exitStandX = -1, exitStandY = -1;
    float exitBearing;
    /** The exit's wall texture: the wooden door in the game's first wall atlas (t1, the one its exit doors use). */
    static final byte EXIT_TEX = 6;
    static final String EXIT_ATLAS = "t1";
    long shapeMillis, ringMillis, finishMillis, joinMillis;
    int copiedLights, removedOutOfBand;
    final List<String> notes = new ArrayList<String>();

    /** One floor of the pit. */
    static final class Floor {
        int index;
        String theme, roomType, name;
        int dungeonLevel;
        Level template, work, made;
        GenTheme genTheme;
        Band band;
        /** The shaft's outline: radius r0 plus three waves. */
        float r0;
        final float[] amp = new float[3], phase = new float[3];
        /** Path k: where round the shaft it starts (radians, 0 east, growing clockwise as seen from above). */
        float pathStart;
        /** Whether this floor's way down is a stair (flat treads) rather than a smooth slope. */
        boolean stair;
        /** Per square of the part: what is in this floor's band, and the floor's and ceiling's corner heights. */
        final byte[] kind = new byte[PART * PART];
        final float[] fl = new float[PART * PART * 4], ce = new float[PART * PART * 4];
        /** Per square, what it is in the middle: RIM, PATH_ABOVE, PATH_OWN ... SPIRE (below). */
        final byte[] what = new byte[PART * PART];
        final boolean[] covered = new boolean[PART * PART];
        /** Rim squares laid with the path's stone: the trail from where the way from above comes in to the way down. */
        final boolean[] trail = new boolean[PART * PART];
        /** The marks of the ways between floors: x, y, height of the top of a post, 1 for a way down or 0 for a way up. */
        final List<float[]> postLights = new ArrayList<float[]>();
        int posts, trailSquares;
        boolean restFire, rimBroken;
        float[] mouthLamp;
        final String[] slotPiece = new String[12];
        final String[] slotKind = new String[12];
        final boolean[] inward = new boolean[12];
        /** Which of the ring's pieces have a window onto the shaft (openWindows). */
        final boolean[] windowSlot = new boolean[12];
        /** The windows: local square and the way into the middle. */
        final List<int[]> windowAt = new ArrayList<int[]>();
        final List<Integer> exitKind = new ArrayList<Integer>();
        final List<int[]> exits = new ArrayList<int[]>();   // boundary square x, y, inward dx, dy, slot
        final List<float[]> exitHeights = new ArrayList<float[]>();   // x, y, height
        final List<float[]> pools = new ArrayList<float[]>();   // x, y, height
        final List<float[]> windowLamps = new ArrayList<float[]>();   // x, y, height: lamps in the rooms behind the openings
        final List<float[]> shaftLights = new ArrayList<float[]>();
        int rimLips, monstersByEnds, roomThings, halls, bitesClosed, edgesTwoDown;
        final int[] hallRefused = new int[5];
        float[] restPool;
        /** The start tunnel's last square and its way (x, y, dx, dy), on the top floor. */
        float[] mouth;
        int pillars, boulders, lips, monsters, items, lights, handmade, madeUp, clampedTiles, banksRaised, pitsFilled, pathTorches, windows, unstuck, pocketsFilled;
        float viewX = -1, viewY = -1, viewBearing;
        long shapeSeed;
        /** The floor's dice for its ring: which side pieces open onto the shaft, then each slot's piece. */
        Random ringDice;
        /**
         * The floor's big rooms, chosen before anything else (planBig), by slot: a piece too deep or too tall for the
         * floor's band (a chasm, a sinkhole, a tall cavern), one of the game's hand-made pieces or one of our own caverns
         * (PitCaverns), kept whole and drawn between bigLowAt and bigHighAt; null where there is none.
         */
        final String[] bigAt = new String[12];
        final float[] bigLowAt = new float[12], bigHighAt = new float[12];
        /** Per slot: the floor whose big room this floor's slot gives up its space to, above or below; -1 for none. */
        final int[] hostFor = {-1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1};
        /** Squares of the ring given up (in part or whole) to another floor's big room: no window or hall is cut there. */
        final boolean[] claimed = new boolean[PART * PART];
        int chasmSquares, givenUp, ceilingsLowered, thingsGivenUp, bigChoices, wallsGiven, caverns;
        /** Our caverns tried for this floor: not made well, made but not fitting (a floor it reaches can't give up its slot). */
        int cavernsTried, cavernsFailed, cavernsUnfit;

        boolean big(int s) {
            return s >= 0 && s < 12 && bigAt[s] != null;
        }

        int bigs() {
            int n = 0;
            for (String b : bigAt) if (b != null) n++;
            return n;
        }

        int hosts() {
            int n = 0;
            for (int h : hostFor) if (h >= 0) n++;
            return n;
        }
    }

    /** Textures and light for a theme, for the parts of the rim and the paths made here. */
    static final class Band {
        String atlasFloor, atlasWall, atlasCeil;
        byte[] floors;
        byte wall, wall2, ceil, path;
        String atlasPath;
        Color light;
        String propCategory, propName;
    }

    /** Solid things the game's decoration put in the middle, taken out. */
    int decorTakenOut;

    final Settings settings;

    private Pit(Settings settings) {
        this.settings = settings;
        seed = settings.seed;
        floors = settings.floors;
        floor = new Floor[floors];
        split = new float[Math.max(0, floors - 1)];
        cross = new float[Math.max(0, floors - 1)];
        for (int k = 0; k + 1 < floors; k++) {
            split[k] = walk(k) - SPLIT_BELOW;
            cross[k] = split[k] - CROSS_BELOW;
        }
    }

    static float walk(int k) {
        return -0.5f - DROP * k;
    }

    float splitBelow(int k) {
        return k >= floors - 1 ? -1e9f : split[k];
    }

    float splitAbove(int k) {
        return k <= 0 ? 1e9f : split[k - 1];
    }

    /** The vault over the top floor: how many ribs, turned how far, and the radius of the round opening at its crown. */
    static final int RIBS = 8;
    static final float RIB_TURN = 0.2f, OCULUS = 2.3f;

    /** How tall the posts that mark the ways' ends stand above the rim. */
    static final float POST = 2.6f;

    /**
     * No monster within 7 squares of floor k's ways' ends (the head of the way down, the foot of the way from above),
     * in the ring's rooms behind them too: one waiting there met the player as they came off a path or went to the
     * next. Done on each floor's part when it is finished, and again on the whole level over its first frames, since the
     * game puts in more monsters as it starts (seed 47: a zombie 4 squares from D's head, there on the first frame and
     * not when the level had been set going).
     */
    int clearEnds(Level level, int k, int originX, int originY) {
        int taken = 0;
        float mid = RAMP_IN + RAMP_W / 2f;
        List<float[]> ends = new ArrayList<float[]>();
        if (k + 1 < floors) ends.add(new float[] {MID + (float) Math.cos(floor[k].pathStart) * mid, MID + (float) Math.sin(floor[k].pathStart) * mid});
        if (k > 0) {
            float a = floor[k - 1].pathStart + SPAN;
            ends.add(new float[] {MID + (float) Math.cos(a) * mid, MID + (float) Math.sin(a) * mid});
        }
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (!(e instanceof Monster)) continue;
                float lx = e.x - originX, ly = e.y - originY;
                if (lx < 0 || ly < 0 || lx >= PART || ly >= PART) continue;   // another floor's part
                for (float[] end : ends) {
                    if (Math.hypot(lx - end[0], ly - end[1]) >= 7f) continue;
                    list.removeIndex(i);
                    floor[k].monstersByEnds++;
                    taken++;
                    break;
                }
            }
        }
        return taken;
    }

    /** The highest a roof of floor k's part may be: a little under the split above it (no limit on the top floor). */
    float roofCap(int k) {
        return k <= 0 ? Float.MAX_VALUE : split[k - 1] - 0.05f;
    }

    // ------------------------------------------------------------------------------------------------ building

    static Pit build(Settings settings) throws Exception {
        Main.log("making a pit of " + settings.floors + " floors with seed " + settings.seed);
        Pit pit = new Pit(settings);
        pit.make();
        last = pit;
        return pit;
    }

    /** The pit its settings make, described (its level made too, but not played). */
    static Pit describe(Settings settings) throws Exception {
        // Making the pit seeds the game's dice (Dungeon.seedAll) to repeat it: in a game being played their rolls
        // must go on as they would have, so where they stood is put back. (Nothing made here is set going or drawn:
        // its levels are blank ones, Finishing.blank.)
        long[][] dice = Dungeon.diceState();
        try {
            Pit pit = new Pit(settings);
            pit.make();
            return pit;
        } finally {
            Dungeon.restoreDice(dice);
        }
    }

    private void make() throws Exception {
        long began = System.nanoTime();
        Dungeon.seedAll(Dungeon.mix(seed, 999, 0));
        // Themes in bands down the stack: the game's generated levels in order, spread over the floors.
        List<Level> templates = settings.templates(false);
        Random shapes = new Random(Dungeon.mix(seed, 11, 0));
        for (int k = 0; k < floors; k++) {
            Floor f = new Floor();
            f.index = k;
            f.template = templates.get(k);
            f.theme = f.template.theme;
            f.roomType = f.template.roomGeneratorType;
            f.dungeonLevel = f.template.dungeonLevel;
            f.name = f.template.levelName == null ? f.theme : f.template.levelName;
            f.genTheme = DungeonGenerator.GetGenData(f.theme);
            f.band = band(f.theme);
            f.shapeSeed = Dungeon.mix(seed, 12, k);
            Random r = new Random(f.shapeSeed);
            f.r0 = 10.2f + r.nextFloat() * 1.0f;
            for (int i = 0; i < 3; i++) {
                f.amp[i] = (i == 0 ? 0.9f : i == 1 ? 0.65f : 0.35f) * (0.6f + 0.8f * r.nextFloat());
                f.phase[i] = r.nextFloat() * 6.2831855f;
            }
            floor[k] = f;
        }
        // Where each path starts: the first anywhere, each next one 120 to 134 degrees of rim on from where the one
        // before comes down, so every floor is a walk round the rim (or through the ring) from one path to the next.
        // Path k's lower part then comes round under the top of path k - 1, ending before path k - 1's split: further
        // on (up to 200 degrees, as it was) its foot came under path k - 1's lower part, where the floor between is
        // opened over it, and a slip off path k - 1 there fell two floors (seed 9, E).
        float lo = SPAN + 2.094f, hi = SPAN + 2.34f;
        floor[0].pathStart = shapes.nextFloat() * 6.2831855f;
        for (int k = 1; k < floors; k++) floor[k].pathStart = wrap(floor[k - 1].pathStart + lo + shapes.nextFloat() * (hi - lo));
        // A second kind of way: on two of the ways down (one with three floors or fewer) the path is a stair cut in
        // the shaft's side, flat treads a short step apart, not a smooth slope. Never two stairs one after the other.
        if (floors >= 2) {
            Random kinds = new Random(Dungeon.mix(seed, 36, 0));
            int want = floors >= 4 ? 2 : 1;
            for (int tries = 0; tries < 50 && want > 0; tries++) {
                int k = kinds.nextInt(floors - 1);
                if (floor[k].stair || k > 0 && floor[k - 1].stair || k + 2 < floors && floor[k + 1].stair) continue;
                floor[k].stair = true;
                want--;
            }
        }

        // 1. The middle: shaft, rim and paths, for every floor at once.
        for (int k = 0; k < floors; k++) shapeMiddle(floor[k]);
        settleMiddle();
        long shaped = System.nanoTime();

        // 2. Each floor's ring, then its features and the game's finishing, in a level as big as the whole pit.
        int cols = columns(floors), rows = (floors + cols - 1) / cols;
        int bigW = (cols - 1) * PITCH + PART, bigH = (rows - 1) * PITCH + PART;
        int[] originX = new int[floors], originY = new int[floors], width = new int[floors], depth = new int[floors];
        int[] slotOf = placeParts(floors, cols);
        for (int k = 0; k < floors; k++) {
            originX[k] = (slotOf[k] % cols) * PITCH;
            originY[k] = (slotOf[k] / cols) * PITCH;
            width[k] = PART;
            depth[k] = PART;
        }
        Progression progression = new Progression();
        for (int k = 0; k < floors; k++) chooseInward(floor[k]);
        planBig(progression);
        Set<String> usedAbove = new HashSet<String>();
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            Loading.floor("Digging", k, 2 * floors);
            usedAbove = ring(f, progression, usedAbove);
            progression.markDungeonAreaAsSeen(f.theme);
        }
        giveUpSpace();
        placeStartTunnel(floor[0]);
        for (int k = 0; k < floors; k++) features(floor[k]);
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            f.pocketsFilled = fillPockets(f);
            // After the pockets are filled (a new boulder may stand where a view or a marker would have been): the
            // place to look from and rest, then the game's markers.
            chooseView(f);
            restPoint(f);
            placeMarkers(f);
        }
        if (startFloorTunnel == 0) {
            notes.add("no way onto the shaft for the start: the player starts on the rim");
            startX = floor[0].viewX;
            startY = floor[0].viewY;
            startBearing = floor[0].viewBearing;
        }
        long ringed = System.nanoTime();
        for (int k = 0; k < floors; k++) {
            Loading.floor("Furnishing", k, floors);
            finish(floor[k], originX[k], originY[k], bigW, bigH);
        }
        long finished = System.nanoTime();

        // 3. One level.
        Level joined = Finishing.blank(bigW, bigH);
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            for (int y = 0; y < PART; y++) {
                for (int x = 0; x < PART; x++) {
                    Tile t = f.work.getTileOrNull(originX[k] + x, originY[k] + y);
                    if (t != null) joined.setTile(originX[k] + x, originY[k] + y, t);
                }
            }
            joined.entities.addAll(f.work.entities);
            joined.non_collidable_entities.addAll(f.work.non_collidable_entities);
            joined.static_entities.addAll(f.work.static_entities);
        }
        Level top = floor[0].template;
        joined.levelName = "Custom Game: Pit";
        joined.theme = top.theme;
        joined.dungeonLevel = top.dungeonLevel;
        joined.darkness = top.darkness;
        // One fog for the whole picture: a dim blue-grey rather than black, so what is far off fades to a colour,
        // starting past the shaft's width and ending beyond the pit's depth, so from the top the bottom's fires
        // show through it.
        joined.fogColor.set(0.045f, 0.045f, 0.06f, 1f);
        joined.fogStart = 14f;
        joined.fogEnd = Math.max(46f, DROP * floors + 14f);
        joined.viewDistance = joined.fogEnd + 2f;
        joined.skyLightColor.set(top.skyLightColor);
        joined.shadowColor.set(top.shadowColor);
        joined.music = top.music;
        joined.actionMusic = top.actionMusic;
        joined.ambientSound = top.ambientSound;
        joined.ambientSoundVolume = top.ambientSoundVolume;
        joined.spawnMonsters = false;
        joined.spawnEncounterDuringChase = false;
        level = joined;

        layout = new Layout(originX, originY, width, depth, split.clone(), cross.clone());
        int links = Math.max(0, floors - 1);
        int[] lf = new int[links], lx = new int[links], ly = new int[links], lw = new int[links], ld = new int[links];
        for (int k = 0; k < links; k++) {
            lf[k] = k;
            lx[k] = C0;
            ly[k] = C0;
            lw[k] = C1 - C0;
            ld[k] = C1 - C0;
        }
        layout.withLinks(lf, lx, ly, lw, ld);
        long[] shown = new long[floors];
        for (int k = 0; k < floors; k++) {
            long bits = 0;
            for (int py = 1; py <= 2; py++) for (int px = 1; px <= 2; px++) bits |= 1L << (px + py * 4);
            for (int s = 0; s < 12; s++) if (floor[k].inward[s] || floor[k].windowSlot[s]) bits |= 1L << (SLOT_X[s] + SLOT_Y[s] * 4);
            shown[k] = bits;
        }
        layout.shownPieces = shown;
        List<Float> bands = new ArrayList<Float>();
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            for (int s = 0; s < 12; s++) {
                if (!f.big(s)) continue;
                bands.add((float) k);
                bands.add((float) (SLOT_X[s] + SLOT_Y[s] * 4));
                bands.add(f.bigLowAt[s] - 0.05f);
                bands.add(f.bigHighAt[s] + 0.05f);
            }
        }
        layout.pieceBands = new float[bands.size()];
        for (int i = 0; i < bands.size(); i++) layout.pieceBands[i] = bands.get(i);
        float dim = AMBIENT * settings.light;
        layout.ambient = new float[] {dim, dim * 0.95f, dim * 1.1f};
        layout.kind = "pit";
        layout.seed = seed;
        layout.settings = settings;
        layout.goal = goal();
        shareLight();
        // A fingerprint of each floor's things as built, before the game sets them going (they move after that).
        thingsAtBuild = new long[floors];
        for (int k = 0; k < floors; k++) thingsAtBuild[k] = 17;
        for (com.badlogic.gdx.utils.Array<com.interrupt.dungeoneer.entities.Entity> list : Dungeon.lists(level)) {
            for (com.interrupt.dungeoneer.entities.Entity e : list) {
                int k = layout.floorAt(e.x, e.y);
                if (k < 0) continue;
                // A spawner's id is a random UUID the game gives it (not from the seed): only that it has one counts.
                String id = e.id == null ? "" : e.id.replaceAll("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", "uuid");
                // A potion's look and name come from the player's shuffle of potions (Player.shuffledPotions), one
                // for each game, not from the seed: its kind counts instead.
                String what = e instanceof com.interrupt.dungeoneer.entities.items.Potion
                        ? e.getClass().getName() + "/" + ((com.interrupt.dungeoneer.entities.items.Potion) e).potionType
                        : e.getClass().getName() + "/" + id + "/" + e.tex + "/" + e.spriteAtlas
                        + (e instanceof Prefab ? "/" + ((Prefab) e).category + "/" + ((Prefab) e).name : "")
                        + (e instanceof Item ? "/" + ((Item) e).name + "/" + ((Item) e).itemCondition
                                + "/" + (((Item) e).enchantment == null ? "" : ((Item) e).enchantment.name) : "")
                        + (e instanceof Monster ? "/" + ((Monster) e).level + "/" + ((Monster) e).baseLevel : "")
                        + (e instanceof Light ? String.format(Locale.ROOT, "/%.3f,%.3f,%.3f/%.2f", ((Light) e).lightColor.r,
                                ((Light) e).lightColor.g, ((Light) e).lightColor.b, ((Light) e).range) : "");
                thingsAtBuild[k] += (what.hashCode() * 31L + Math.round(e.x * 8)) * 1000003L + Math.round(e.y * 8) * 7919L + Math.round(e.z * 8) * 104729L;
                if (k < 2) thingsListed.add(Layout.name(k) + " " + what + " " + Math.round(e.x * 8) + "," + Math.round(e.y * 8) + "," + Math.round(e.z * 8));
            }
        }
        long joinedAt = System.nanoTime();
        shapeMillis = (shaped - began) / 1000000L;
        ringMillis = (ringed - shaped) / 1000000L;
        finishMillis = (finished - ringed) / 1000000L;
        joinMillis = (joinedAt - finished) / 1000000L;
        for (Floor f : floor) {
            Main.log(String.format(Locale.ROOT, "floor %s: %s (%s), shaft %.1f, path from %.0f degrees, %d hand-made pieces and %d made-up rooms, "
                            + "%d ways onto the shaft, %d pillars, %d boulders, %d lip squares, %d pools of light, %d tiles clamped, %d banks raised, %d pits filled, "
                            + "%d monsters, %d items, %d lights, %d chasm squares, %d pieces it could have as a big room",
                    Layout.name(f.index), f.name, f.theme, f.r0, Math.toDegrees(f.pathStart), f.handmade, f.madeUp, f.exits.size(), f.pillars,
                    f.boulders, f.lips, f.pools.size(), f.clampedTiles, f.banksRaised, f.pitsFilled, f.monsters, f.items, f.lights, f.chasmSquares, f.bigChoices));
            for (int s = 0; s < 12; s++) {
                if (f.big(s)) Main.log(String.format(Locale.ROOT, "floor %s: a big room %s in slot %d, drawn from %.2f to %.2f%s",
                        Layout.name(f.index), f.bigAt[s], s, f.bigLowAt[s], f.bigHighAt[s],
                        PitCaverns.FIGURES.containsKey(f.bigAt[s]) ? " (" + PitCaverns.FIGURES.get(f.bigAt[s]) + ")" : ""));
                if (f.hostFor[s] >= 0) Main.log(String.format(Locale.ROOT, "floor %s: slot %d gives up space to %s's big room",
                        Layout.name(f.index), s, Layout.name(f.hostFor[s])));
            }
            if (f.cavernsTried > 0) Main.log(String.format(Locale.ROOT, "floor %s: %d of our caverns tried, %d not made well, %d not fitting",
                    Layout.name(f.index), f.cavernsTried, f.cavernsFailed, f.cavernsUnfit));
            if (f.hosts() > 0) Main.log(String.format(Locale.ROOT, "floor %s: in all %d squares made rock, %d ceilings lowered, %d things taken out, %d squares given walls for big rooms",
                    Layout.name(f.index), f.givenUp, f.ceilingsLowered, f.thingsGivenUp, f.wallsGiven));
        }
        Main.log("our caverns' chasm floor " + java.util.Arrays.toString(PitCaverns.chasm()) + ", water " + java.util.Arrays.toString(PitCaverns.water()));
        Main.log("the orb and its boss on floor " + Layout.name(floors - 1) + " at (" + bossX + ", " + bossY + "); the way out on floor A at ("
                + exitX + ", " + exitY + "), stood at from (" + exitStandX + ", " + exitStandY + ")");
        for (String note : notes) Main.log("pit: " + note);
        Main.log("the pit is " + bigW + " by " + bigH + " squares; shaped in " + shapeMillis + " ms, rings in " + ringMillis + " ms, finished in "
                + finishMillis + " ms, joined in " + joinMillis + " ms; " + copiedLights + " lights copied across splits, "
                + removedOutOfBand + " things out of their band taken out");
    }

    /**
     * How many parts to a row: the fewest places in all (empty places are rock the game still sets going), then the
     * squarest (the wider of two as square), at most COLS + 1 to a row; 5 floors make a row of 5, 6 make 3 by 2, 8 make
     * 4 by 2, 9 make 3 by 3.
     */
    static int columns(int floors) {
        return columns(floors, COLS + 1);
    }

    /** The same, with at most so many to a row. */
    static int columns(int floors, int most) {
        int best = 1, bestSlots = Integer.MAX_VALUE, bestOdd = Integer.MAX_VALUE;
        for (int cols = 1; cols <= Math.min(floors, most); cols++) {
            int rows = (floors + cols - 1) / cols, slots = cols * rows, odd = Math.abs(cols - rows);
            if (slots < bestSlots || slots == bestSlots && odd <= bestOdd) {
                best = cols;
                bestSlots = slots;
                bestOdd = odd;
            }
        }
        return best;
    }

    /**
     * Which place in the map (row by row, cols to a row) each floor's part takes: floors next to each other in height
     * are kept from being next to each other in the map when that can be done (a short search); otherwise in order.
     */
    static int[] placeParts(int floors, int cols) {
        int[] floorAt = new int[floors];
        boolean[] used = new boolean[floors];
        int[] slotOf = new int[floors];
        if (place(0, floors, cols, floorAt, used, new int[] {200000})) {
            for (int s = 0; s < floors; s++) slotOf[floorAt[s]] = s;
        } else {
            for (int k = 0; k < floors; k++) slotOf[k] = k;
        }
        return slotOf;
    }

    private static boolean place(int slot, int floors, int cols, int[] floorAt, boolean[] used, int[] budget) {
        if (slot == floors) return true;
        if (--budget[0] < 0) return false;
        for (int k = 0; k < floors; k++) {
            if (used[k]) continue;
            if (slot % cols > 0 && Math.abs(floorAt[slot - 1] - k) < 2) continue;
            if (slot >= cols && Math.abs(floorAt[slot - cols] - k) < 2) continue;
            used[k] = true;
            floorAt[slot] = k;
            if (place(slot + 1, floors, cols, floorAt, used, budget)) return true;
            used[k] = false;
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the middle

    /** The radius of floor k's shaft at an angle. */
    float radius(int k, float theta) {
        Floor f = floor[k];
        float r = f.r0;
        r += f.amp[0] * (float) Math.sin(2 * theta + f.phase[0]);
        r += f.amp[1] * (float) Math.sin(3 * theta + f.phase[1]);
        r += f.amp[2] * (float) Math.sin(5 * theta + f.phase[2]);
        r = Math.max(8.6f, Math.min(12.2f, r));
        // Under the whole of the path from the floor above: pulled in, leaving a ledge to land on (its foot) or to
        // catch a slip from its upper part.
        if (k >= 1) {
            float s = floor[k - 1].pathStart;
            float w = window(theta, s - 0.05f, s + SPAN + 0.12f, 0.3f);
            r += (Math.min(r, PINCH) - r) * w;
        }
        // By the lower part of this floor's own path: wide enough to open the path's inner side.
        if (k + 1 < floors) {
            float s = floor[k].pathStart;
            float w = window(theta, s + 0.3f * SPAN, s + SPAN, 0.25f);
            r += (Math.max(r, RAMP_IN + 0.25f) - r) * w;
        }
        return r;
    }

    /** 1 inside the arc lo..hi (radians, going round), falling smoothly to 0 within soft of it. */
    static float window(float theta, float lo, float hi, float soft) {
        float len = hi - lo;
        float t = wrap(theta - lo);
        if (t <= len) return 1f;
        float out = Math.min(t - len, 6.2831855f - t);
        if (out >= soft) return 0f;
        return 0.5f * (1f + (float) Math.cos(Math.PI * out / soft));
    }

    static float wrap(float a) {
        float t = a % 6.2831855f;
        return t < 0 ? t + 6.2831855f : t;
    }

    static float angle(float x, float y) {
        return wrap((float) Math.atan2(y - MID, x - MID));
    }

    static float dist(float x, float y) {
        return (float) Math.hypot(x - MID, y - MID);
    }

    /** How far along path k a point is (radians from its start), or -1 when not on it. */
    float onPath(int k, float x, float y) {
        if (k < 0 || k + 1 >= floors) return -1f;
        float r = dist(x, y);
        if (r < RAMP_IN || r > RAMP_OUT + TURNOUT) return -1f;
        float u = wrap(angle(x, y) - floor[k].pathStart);
        if (u > SPAN || r > outer(u)) return -1f;
        return u;
    }

    /** How far a turnout half way down each path widens it outwards, and over how many squares along. */
    static final float TURNOUT = 1.4f, TURNOUT_LONG = 4.5f;

    /** A path's outer edge from the centre, at an angle round it: wider at the turnout, two thirds of the way down. */
    static float outer(float u) {
        float along = Math.abs(u - 0.64f * SPAN) * RAMP_OUT;
        if (along >= TURNOUT_LONG / 2f + 1f) return RAMP_OUT;
        return RAMP_OUT + TURNOUT * (1f - smooth((along - TURNOUT_LONG / 2f) / 1f));
    }

    /** Path k's height at an angle round it (radians from its start; clamped to its ends). */
    float pathHeight(int k, float u) {
        float along = u * RAMP_IN - RAMP_FLAT, length = SPAN * RAMP_IN - 2f * RAMP_FLAT;
        float t = Math.max(0f, Math.min(1f, along / length));
        return walk(k) - DROP * t;
    }

    /** Path k's height at a corner of the map, whichever side of its ends. */
    float pathHeightAt(int k, float x, float y) {
        float u = wrap(angle(x, y) - floor[k].pathStart);
        if (u > SPAN) u = u > SPAN / 2f + 3.1415927f ? 0f : SPAN;
        return pathHeight(k, u);
    }

    /** A smooth noise in -1..1 for floor k, salt picking one of several. */
    float noise(int k, int salt, float x, float y) {
        long h = Dungeon.mix(seed, 500 + salt, k);
        float a = (h & 1023) / 1023f * 6.28f, b = ((h >> 10) & 1023) / 1023f * 6.28f, c = ((h >> 20) & 1023) / 1023f * 6.28f;
        float v = (float) (Math.sin(x * 0.61 + a) * Math.cos(y * 0.53 + b) * 0.55 + Math.sin((x + y) * 0.37 + c) * 0.3
                + Math.sin(x * 1.13 - y * 0.97 + a + c) * 0.15);
        return Math.max(-1f, Math.min(1f, v / 0.85f));
    }

    static int at(int x, int y) {
        return x + y * PART;
    }

    static boolean inMiddle(int x, int y) {
        return x >= C0 && x < C1 && y >= C0 && y < C1;
    }

    static boolean boundary(int x, int y) {
        return inMiddle(x, y) && (x == C0 || y == C0 || x == C1 - 1 || y == C1 - 1);
    }

    /** What is in floor k's band in the middle, before the ring and the features. */
    private void shapeMiddle(Floor f) {
        int k = f.index;
        float w = walk(k);
        for (int y = 0; y < PART; y++) {
            for (int x = 0; x < PART; x++) {
                int i = at(x, y);
                if (!inMiddle(x, y)) {
                    f.kind[i] = OUT;
                    continue;
                }
                if (boundary(x, y)) {
                    f.kind[i] = SOLID;
                    continue;
                }
                float px = x + 0.5f, py = y + 0.5f;
                float u = onPath(k, px, py), uAbove = onPath(k - 1, px, py);
                if (uAbove >= 0 && !pathUpper(k - 1, x, y)) {
                    // The lower part of the path from the floor above: ground in this floor's band.
                    f.kind[i] = GROUND;
                    f.what[i] = PATH_ABOVE;
                    pathCorners(k - 1, x, y, f.fl, i);
                } else if (u >= 0 && pathUpper(k, x, y)) {
                    f.kind[i] = GROUND;
                    f.what[i] = PATH_OWN;
                    pathCorners(k, x, y, f.fl, i);
                } else if (u >= 0 || (k + 1 < floors && dist(px, py) < radius(k, angle(px, py)))) {
                    f.kind[i] = HOLE;
                } else {
                    f.kind[i] = GROUND;
                    f.what[i] = RIM;
                }
            }
        }
        // The spire: a column of rock up the middle of the shaft from the bottom through the lowest floors, its top a
        // little below the rim of the highest of them, crowned with crystal and lit, seen from every rim. Rock in the
        // floors under its top; its top ground in that floor's band (a fall onto it drops off its side to the bottom).
        int top = spireTop();
        if (top >= 0 && k >= top) {
            for (int y = C0; y < C1; y++) {
                for (int x = C0; x < C1; x++) {
                    int i = at(x, y);
                    float px = x + 0.5f, py = y + 0.5f;
                    if (dist(px, py) >= spireRadius(k, angle(px, py))) continue;
                    if (k == top) {
                        f.kind[i] = GROUND;
                        f.what[i] = SPIRE;
                        for (int c = 0; c < 4; c++) f.fl[i * 4 + c] = spireHeight() - 0.25f * dist(x + (c & 1), y + (c >> 1));
                    } else {
                        f.kind[i] = SOLID;
                        f.what[i] = SPIRE;
                    }
                }
            }
        }
        // The rim's ground: the floor's height, a little noise, shelves a quarter of a square high.
        for (int y = C0; y < C1; y++) {
            for (int x = C0; x < C1; x++) {
                int i = at(x, y);
                if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
                float shelf = 0.25f * Math.round(noise(k, 3, x + 0.5f, y + 0.5f) * 1.3f);
                for (int c = 0; c < 4; c++) {
                    float cx = x + (c & 1), cy = y + (c >> 1);
                    f.fl[i * 4 + c] = w + 0.22f * noise(k, 1, cx, cy) + shelf;
                }
            }
        }
        // The bottom: a shallow basin under the shaft.
        if (k == floors - 1) {
            for (int y = C0; y < C1; y++) {
                for (int x = C0; x < C1; x++) {
                    int i = at(x, y);
                    if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
                    for (int c = 0; c < 4; c++) {
                        float cx = x + (c & 1), cy = y + (c >> 1);
                        float r = dist(cx, cy);
                        float dip = r < 8f ? 0.9f * (1f - r / 8f) * (1f - r / 8f) : 0f;
                        f.fl[i * 4 + c] = w - dip + (r < 8f ? 0f : 0.22f * noise(k, 1, cx, cy) * Math.min(1f, (r - 8f) / 3f));
                    }
                }
            }
        }
    }

    /** The floor the spire's top is in (three floors up from the bottom), or -1 with too few floors for one. */
    int spireTop() {
        return floors >= 4 ? floors - 3 : -1;
    }

    /** The height of the top of the spire: a little below its floor's rim, in its band. */
    float spireHeight() {
        return walk(spireTop()) - 1.4f;
    }

    /** The spire's radius in floor k at an angle: thicker further down, a little rough. */
    float spireRadius(int k, float theta) {
        float r = 1.25f + 0.45f * (k - spireTop());
        long h = Dungeon.mix(seed, 90, k);
        r += 0.25f * (float) Math.sin(3 * theta + (h & 255) / 40f) + 0.15f * (float) Math.sin(5 * theta + ((h >> 8) & 255) / 40f);
        return Math.min(2.6f, r);
    }

    /** Whether path k's square is wholly in floor k's band (its top part), rather than the next floor's. */
    boolean pathUpper(int k, int x, int y) {
        if (floor[k].stair) {
            float[] tread = new float[4];
            pathCorners(k, x, y, tread, 0);
            return tread[0] >= split[k] + 0.02f;
        }
        float least = Float.MAX_VALUE;
        for (int c = 0; c < 4; c++) least = Math.min(least, pathHeightAt(k, x + (c & 1), y + (c >> 1)));
        return least >= split[k] + 0.02f;
    }

    /** The height of a stair's tread: a step of STAIR_STEP for each STAIR_STEP the slope goes down. */
    static final float STAIR_STEP = 0.3f;

    private void pathCorners(int k, int x, int y, float[] into, int i) {
        if (floor[k].stair) {
            // Each square flat, at its tread: the slope at its middle, taken down to the step below.
            float h = pathHeightAt(k, x + 0.5f, y + 0.5f), w = walk(k);
            float tread = w - (float) Math.ceil((w - h) / STAIR_STEP - 0.001f) * STAIR_STEP;
            for (int c = 0; c < 4; c++) into[i * 4 + c] = Math.max(tread, w - DROP);
            return;
        }
        for (int c = 0; c < 4; c++) into[i * 4 + c] = pathHeightAt(k, x + (c & 1), y + (c >> 1));
    }

    /**
     * After every floor is shaped: no hole over rock (the band below is opened to ground), which squares are
     * covered, and the ceilings.
     */
    private void settleMiddle() {
        for (int k = 0; k + 1 < floors; k++) {
            Floor f = floor[k], below = floor[k + 1];
            for (int i = 0; i < PART * PART; i++) {
                if (f.kind[i] == HOLE && below.kind[i] == SOLID) {
                    below.kind[i] = GROUND;
                    below.what[i] = RIM;
                    for (int c = 0; c < 4; c++) below.fl[i * 4 + c] = walk(k + 1);
                }
            }
        }
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            float w = walk(k);
            for (int y = C0; y < C1; y++) {
                for (int x = C0; x < C1; x++) {
                    int i = at(x, y);
                    f.covered[i] = k == 0 || floor[k - 1].kind[i] != HOLE;
                    if (!f.covered[i] || f.kind[i] == SOLID) continue;
                    for (int c = 0; c < 4; c++) {
                        float cx = x + (c & 1), cy = y + (c >> 1);
                        float h;
                        if (k == 0) {
                            // The top: a high rough vault over the shaft, coming down to the rooms round it.
                            // Eight ribs run down it from a round opening at the crown, where a cold light hangs
                            // high up, so looking up from the floors below shows a shape and not a brown blur.
                            float r = dist(cx, cy);
                            float rise = Math.max(0f, Math.min(1f, 1f - (r - 6f) / 11f));
                            h = w + 3.0f + 6.5f * (float) Math.pow(rise, 1.3) + 0.5f * noise(k, 2, cx, cy);
                            float phase = (angle(cx, cy) + RIB_TURN) * RIBS / 6.2831855f;
                            float across = Math.abs(phase - Math.round(phase)) * 6.2831855f / RIBS * r;
                            if (r > OCULUS && across < 0.75f) h -= 1.5f * rise;
                            if (r <= OCULUS) h = w + 16f;
                        } else {
                            // Under the floor above's rim: a gallery, higher towards the opening above.
                            float out = dist(cx, cy) - radius(k - 1, angle(cx, cy));
                            float rise = Math.max(0f, Math.min(1f, 1f - out / 3f));
                            h = w + 2.6f + 0.45f * noise(k, 2, cx, cy) + 1.5f * rise;
                        }
                        if (f.kind[i] == GROUND) h = Math.max(h, f.fl[i * 4 + c] + 2.0f);
                        h = Math.min(h, roofCap(k));
                        f.ce[i * 4 + c] = h;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the ring

    /** The ring's slots, in order round the loop, as pieces of the part. */
    static final int[] SLOT_X = {0, 1, 2, 3, 3, 3, 3, 2, 1, 0, 0, 0};
    static final int[] SLOT_Y = {0, 0, 0, 0, 1, 2, 3, 3, 3, 3, 2, 1};

    /** Fills floor f's ring with pieces; returns the names of the hand-made pieces used (not to be used next floor). */
    private Set<String> ring(Floor f, Progression progression, Set<String> usedAbove) throws Exception {
        int k = f.index;
        Random r = f.ringDice;
        Level made = Finishing.blank(PART, PART);   // not new Level(w, h): that sets the game going on it (its path finding, its dice)
        made.genTheme = f.genTheme;
        made.roomGeneratorType = f.roomType;
        Set<String> used = new HashSet<String>();
        // The big rooms' pieces are this floor's from the start, so no other slot takes one before its own slot is reached.
        for (String b : f.bigAt) if (b != null) used.add(b);
        Level[] pieces = new Level[12];
        for (int s = 0; s < 12; s++) {
            int sx = SLOT_X[s], sy = SLOT_Y[s];
            GenTile tile = slotTile(f, s);
            GenTile.TileTypes type = tile.type;
            // Half the slots, by the floor's dice, try a hand-made piece first; the rest, and any slot with no
            // hand-made piece left that this floor has not used, a room made up by the theme's room maker. The
            // floor's big room, chosen before, takes its slot (the dice are still rolled, so the rest are as they were).
            Dungeon.seedAll(Dungeon.mix(seed, 200 + k, s));
            boolean handFirst = f.roomType == null || r.nextFloat() < HANDMADE;
            String name = f.big(s) ? f.bigAt[s] : handFirst ? pickPiece(f, type, r, progression, usedAbove, used) : null;
            Level piece = name == null ? madeUpRoom(f, tile, s) : PitCaverns.is(name) ? PitCaverns.make(name, tile, f.band) : null;
            if (piece == null && PitCaverns.is(name)) {
                notes.add("floor " + Layout.name(k) + " slot " + s + ": the cavern " + name + " could not be made again");
                name = pickPiece(f, type, r, progression, usedAbove, used);
            }
            if (piece != null && PitCaverns.is(name)) {
                // One of our own caverns, made already turned to the slot's ways.
                f.caverns++;
            } else if (piece != null) {
                name = "room:" + f.roomType.toLowerCase(Locale.ROOT);
                f.madeUp++;
            } else if (name == null) {
                name = pickPiece(f, type, r, progression, usedAbove, used);
            }
            if (piece == null && name != null) {
                if (used.contains(name) && !f.big(s)) notes.add("floor " + Layout.name(k) + ": the piece " + name + " used twice");
                used.add(name);
                f.handmade++;
                piece = loadPiece(f, type, name);
                piece.makeEntityIdsUnique(k + "_" + s);
                for (int turn = tile.rot; turn > 0; turn--) piece.rotate90();
            } else if (piece != null) {
                piece.makeEntityIdsUnique(k + "_" + s);
            }
            f.slotPiece[s] = name;
            f.slotKind[s] = type + " turned " + tile.rot;
            if (piece == null) {
                notes.add("floor " + Layout.name(k) + " slot " + s + ": no piece at all");
                continue;
            }
            made.paste(piece, sx * PIECE, sy * PIECE);
            pieces[s] = piece;
        }
        // Doors: on about half the joins between ring pieces next to each other round the loop, chosen by the floor's
        // dice, at the middle of the shared side. The game's own way of making a door is called to make each.
        if (f.genTheme.doors.size > 0) {
            Random doors = new Random(Dungeon.mix(seed, 600, k));
            try {
                Method door = DungeonGenerator.class.getDeclaredMethod("addDoorAt", Level.class, Level.class, float.class, float.class, Door.DoorDirection.class);
                door.setAccessible(true);
                DungeonGenerator dg = new DungeonGenerator(new Random(Dungeon.mix(seed, 601, k)), f.dungeonLevel);
                for (int s = 0; s < 12; s++) {
                    int o = (s + 1) % 12;
                    if (pieces[s] == null || pieces[o] == null || !doors.nextBoolean()) continue;
                    int ax = SLOT_X[s], ay = SLOT_Y[s], bx = SLOT_X[o], by = SLOT_Y[o];
                    boolean turn = doors.nextBoolean();
                    if (ay == by) {
                        door.invoke(dg, made, pieces[o], (float) (Math.max(ax, bx) * PIECE), PIECE / 2f + ay * PIECE,
                                turn ? Door.DoorDirection.NORTH : Door.DoorDirection.SOUTH);
                    } else {
                        door.invoke(dg, made, pieces[o], PIECE / 2f + ax * PIECE, (float) (Math.max(ay, by) * PIECE),
                                turn ? Door.DoorDirection.WEST : Door.DoorDirection.EAST);
                    }
                }
            } catch (Exception noDoor) {
                notes.add("floor " + Layout.name(k) + ": no doors (" + noDoor + ")");
            }
        }
        // The ring's heights moved down to the floor, and kept inside its band.
        float shift = walk(k) + 0.5f;
        float low = splitBelow(k) + 0.1f, high = splitAbove(k) - 0.05f;
        for (int y = 0; y < PART; y++) {
            for (int x = 0; x < PART; x++) {
                Tile t = made.getTileOrNull(x, y);
                if (t == null) continue;
                if (inMiddle(x, y)) {
                    made.setTile(x, y, null);
                    continue;
                }
                t.floorHeight += shift;
                t.ceilHeight += shift;
                if (t.blockMotion || t.renderSolid) continue;
                // Nothing opens to the outside of the part.
                if (x == 0 || y == 0 || x == PART - 1 || y == PART - 1) {
                    made.setTile(x, y, Tile.NewSolidTile());
                    continue;
                }
                TileData data = TileManager.instance.getDataForTile(t);
                boolean pit = data != null && data.darkenFloor;
                boolean water = data != null && data.isWater;
                int bs = slotAt(x, y);
                if (f.big(bs)) {
                    // A big room: kept whole between its own heights, and its chasm as it was made, deadly.
                    if (pit) f.chasmSquares++;
                    if (clampTile(t, water ? f.bigLowAt[bs] + 0.45f : f.bigLowAt[bs], f.bigHighAt[bs])) f.clampedTiles++;
                    if (t.getMinOpenHeight() < 0.9f && !pit) made.setTile(x, y, Tile.NewSolidTile());
                    continue;
                }
                if (pit) {
                    // A chasm, kept as the game made it: deadly (the game lets a body fall far below its floor), its
                    // floor drawn inside the band. A big room's chasm keeps its depth (above).
                    f.chasmSquares++;
                    if (clampTile(t, low, high)) f.clampedTiles++;
                    continue;
                }
                if (clampTile(t, water ? low + 0.45f : low, high)) f.clampedTiles++;
                if (t.getMinOpenHeight() < 0.9f) made.setTile(x, y, Tile.NewSolidTile());
            }
        }
        f.banksRaised += bankWater(made, 0, 0, PART, PART);
        for (Entity e : made.entities) if (e != null) e.z += shift;
        f.made = made;
        return used;
    }

    /** Which side pieces of floor f's ring open onto the shaft: one or two a side. The first of the ring's dice. */
    private void chooseInward(Floor f) {
        f.ringDice = new Random(Dungeon.mix(seed, 20, f.index));
        Random r = f.ringDice;
        for (int[] side : SIDES) {
            if (r.nextFloat() < 0.4f) {
                f.inward[side[0]] = true;
                f.inward[side[1]] = true;
            } else {
                f.inward[side[r.nextInt(2)]] = true;
            }
        }
    }

    /** The side slots in pairs, one pair a side of the ring. */
    static final int[][] SIDES = {{1, 2}, {4, 5}, {7, 8}, {10, 11}};

    /** The other slot on the same side of the ring as side slot s, or -1 for a corner. */
    static int partner(int s) {
        for (int[] side : SIDES) {
            if (side[0] == s) return side[1];
            if (side[1] == s) return side[0];
        }
        return -1;
    }

    /** The kind of piece slot s of floor f takes (a corner, a hall, or three ways when it opens onto the shaft), turned so its ways meet. */
    private static GenTile slotTile(Floor f, int s) {
        int sx = SLOT_X[s], sy = SLOT_Y[s];
        boolean n = false, e = false, so = false, w = false;
        for (int d = -1; d <= 1; d += 2) {
            int o = (s + d + 12) % 12;
            int dx = SLOT_X[o] - sx, dy = SLOT_Y[o] - sy;
            if (dx == 1) e = true;
            if (dx == -1) w = true;
            if (dy == 1) so = true;
            if (dy == -1) n = true;
        }
        if (f.inward[s]) {
            if (sy == 0) so = true;
            else if (sy == 3) n = true;
            else if (sx == 0) e = true;
            else w = true;
        }
        int ways = (n ? 1 : 0) + (e ? 1 : 0) + (so ? 1 : 0) + (w ? 1 : 0);
        boolean straight = ways == 2 && ((n && so) || (e && w));
        GenTile.TileTypes type = ways == 3 ? GenTile.TileTypes.tri_intersection : straight ? GenTile.TileTypes.hall : GenTile.TileTypes.corner;
        int rot = -1;
        for (int t = 0; t < 4 && rot < 0; t++) {
            GenTile g = new GenTile(type, t, 0);
            if (g.exitTop == n && g.exitRight == e && g.exitBottom == so && g.exitLeft == w) rot = t;
        }
        return new GenTile(type, Math.max(0, rot), 0);
    }

    /** The share of floors that get a big room. */
    static final float BIG_SHARE = 0.9f;
    /** The share of floors with a big room that get a second, one of our own caverns of another kind. */
    static final float SECOND_BIG = 0.5f;
    /** The share of first big rooms that are our own caverns where the theme has a hand-made one too. */
    static final float OURS_FIRST = 0.6f;
    /** How far past a floor's band (below or above) a piece must reach to be a big room. */
    static final float BIG_PAST = 0.75f;

    /**
     * Big rooms first: before any ring is made, for most floors a piece that is too deep or too tall for a floor's band,
     * in a slot of the right kind: one of the game's hand-made pieces (a chasm crossed by a bridge, a cavern climbed by
     * ledges) or one of our own caverns (PitCaverns: a rift, a sinkhole, a tall vault), and on half of those floors a
     * second, one of ours of another kind. Each is kept whole: drawn between heights of its own (Layout.pieceBands), its
     * chasm deadly. The floor below gives up the space its depth reaches into, in the same slot, and the floor above the
     * space its height reaches into (giveUpSpace). A floor gives up at most two slots, never one with a big room of its
     * own nor, where it can be helped, one that opens onto the shaft (another on that side opens instead). Chosen from
     * the seed alone, by dice of its own, so the rest of each ring is chosen as before.
     */
    private void planBig(Progression progression) throws Exception {
        Random plan = new Random(Dungeon.mix(seed, 41, 0));
        Set<String> chosen = new HashSet<String>();
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            boolean wanted = plan.nextFloat() < BIG_SHARE, second = plan.nextFloat() < SECOND_BIG, oursFirst = plan.nextFloat() < OURS_FIRST;
            List<Object[]> handmade = new ArrayList<Object[]>();
            for (int s = 0; s < 12; s++) {
                if (f.hostFor[s] >= 0) continue;
                GenTile tile = slotTile(f, s);
                for (String[] p : pieces(f, tile.type)) {
                    if (!"clamped".equals(p[1]) || chosen.contains(p[0])) continue;
                    if (p[0].contains("_unique") && progression.uniqueTilesSeen.contains(p[0], false)) continue;
                    Object[] c = bigChoice(k, s, p[0], pieceExtent.get(f.theme + "/" + tile.type + "/" + p[0]));
                    if (c != null) handmade.add(c);
                }
            }
            f.bigChoices = handmade.size();
            if (!wanted) continue;
            Object[] first = oursFirst || handmade.isEmpty() ? cavernChoice(k, plan, null) : null;
            if (first == null && !handmade.isEmpty()) {
                // The further a piece reaches out of the band, the likelier: the biggest rooms are what this is for.
                float sum = 0f;
                for (Object[] c : handmade) sum += (Float) c[5];
                float pick = plan.nextFloat() * sum;
                first = handmade.get(handmade.size() - 1);
                for (Object[] each : handmade) {
                    pick -= (Float) each[5];
                    if (pick <= 0f) {
                        first = each;
                        break;
                    }
                }
            }
            if (first == null) continue;
            placeBig(f, first, chosen, progression);
            if (!second) continue;
            Object[] next = cavernChoice(k, plan, PitCaverns.is((String) first[1]) ? PitCaverns.kind((String) first[1]) : null);
            if (next != null) placeBig(f, next, chosen, progression);
        }
    }

    /**
     * A piece (its name and its lowest floor and highest roof in its own heights) as a big room of floor k in slot s:
     * slot, name, extent, the floor below and above that give up space (-1 for none), how far past the band it reaches;
     * null if it doesn't reach far enough, or a floor it reaches into can't give up the slot.
     */
    private Object[] bigChoice(int k, int s, String name, float[] extent) {
        if (extent == null) return null;
        float low = -0.5f - SPLIT_BELOW + 0.1f, high = -0.5f + DROP - SPLIT_BELOW - 0.05f;   // a band in a piece's own heights
        float past = Math.max(0f, Math.max(low - extent[0], extent[1] - high));
        if (past < BIG_PAST) return null;   // a little too deep or tall: clamped as before, not a big room
        boolean deep = extent[0] < low, tall = extent[1] > high;
        int below = deep && k + 1 < floors ? k + 1 : -1, above = tall && k > 0 ? k - 1 : -1;
        if (below >= 0 && !mayHost(floor[below], s) || above >= 0 && !mayHost(floor[above], s)) return null;
        return new Object[] {s, name, extent, below, above, past};
    }

    /**
     * One of our own caverns for floor k, not of the kind given: slots and kinds tried in an order of the dice, the
     * first that can be made and fits taken; null for none.
     */
    private Object[] cavernChoice(int k, Random plan, String notKind) {
        Floor f = floor[k];
        List<int[]> order = new ArrayList<int[]>();
        for (int s = 0; s < 12; s++) for (int q = 0; q < PitCaverns.KINDS.length; q++) order.add(new int[] {s, q});
        java.util.Collections.shuffle(order, plan);
        for (int[] o : order) {
            int s = o[0];
            String kind = PitCaverns.KINDS[o[1]];
            if (f.big(s) || f.hostFor[s] >= 0 || kind.equals(notKind)) continue;
            if (PitCaverns.CHASM.equals(kind) && PitCaverns.chasm() == null) continue;
            // A second big room not beside the first: two great caves side by side leave the floor little else.
            boolean beside = false;
            for (int d = -1; d <= 1; d += 2) if (f.big((s + d + 12) % 12)) beside = true;
            if (beside) continue;
            String name = PitCaverns.name(kind, Dungeon.mix(seed, 43, k * 64 + s * 4 + o[1]));
            f.cavernsTried++;
            Level made = PitCaverns.make(name, slotTile(f, s), f.band);
            if (made == null) {
                f.cavernsFailed++;
                continue;
            }
            Object[] c = bigChoice(k, s, name, PitCaverns.extent(made));
            if (c != null) return c;
            f.cavernsUnfit++;
        }
        return null;
    }

    /** Floor f's big room as chosen (bigChoice), with its own heights; the floors it reaches into give up its slot. */
    private void placeBig(Floor f, Object[] c, Set<String> chosen, Progression progression) {
        int k = f.index, s = (Integer) c[0], below = (Integer) c[3], above = (Integer) c[4];
        String name = (String) c[1];
        float[] extent = (float[]) c[2];
        float low = -0.5f - SPLIT_BELOW + 0.1f, high = -0.5f + DROP - SPLIT_BELOW - 0.05f;
        float shift = walk(k) + 0.5f;
        f.bigAt[s] = name;
        // Its own heights: as deep and as tall as it is, but never past the floor it reaches into (whose band ends at
        // the next split), and the floor's own band where it doesn't reach out of it.
        f.bigLowAt[s] = extent[0] < low ? Math.max(extent[0] + shift - 0.1f, below >= 0 && below < floors - 1 ? split[below] + 0.1f : -1e9f)
                : splitBelow(k) + 0.1f;
        f.bigHighAt[s] = extent[1] > high ? Math.min(extent[1] + shift + 0.05f, above >= 1 ? split[above - 1] - 0.05f : 1e9f)
                : splitAbove(k) - 0.05f;
        chosen.add(name);
        if (name.contains("_unique")) progression.uniqueTilesSeen.add(name);
        if (below >= 0) host(floor[below], s, k);
        if (above >= 0) host(floor[above], s, k);
    }

    /** The piece's own rock nearest a square, within its slot (x0, y0 its corner), as it was made; null for none. */
    private static Tile nearestRock(Level m, int x, int y, int x0, int y0) {
        for (int d = 1; d < PIECE; d++) {
            for (int yy = y - d; yy <= y + d; yy++) {
                for (int xx = x - d; xx <= x + d; xx++) {
                    if (Math.max(Math.abs(xx - x), Math.abs(yy - y)) != d || xx < x0 || yy < y0 || xx >= x0 + PIECE || yy >= y0 + PIECE) continue;
                    Tile t = m.getTileOrNull(xx, yy);
                    if (t != null && t.renderSolid) return t;
                }
            }
        }
        return null;
    }

    /** How far a piece of the theme goes past the band in a piece's own heights, below or above; 0 when it fits. */
    private float pastBand(Floor f, GenTile.TileTypes type, String name) {
        float[] extent = pieceExtent.get(f.theme + "/" + type + "/" + name);
        if (extent == null) return 0f;
        float low = -0.5f - SPLIT_BELOW + 0.1f, high = -0.5f + DROP - SPLIT_BELOW - 0.05f;
        return Math.max(0f, Math.max(low - extent[0], extent[1] - high));
    }

    /** Whether a piece reaches far enough past the band to be a big room (and so is never cut down to the band). */
    private boolean reachesFar(Floor f, GenTile.TileTypes type, String[] p) {
        return "clamped".equals(p[1]) && pastBand(f, type, p[0]) >= BIG_PAST;
    }

    /**
     * Whether floor h can give up its slot s to another floor's big room: at most two slots a floor, and never one
     * whose partner on that side would have to open onto the shaft instead when that partner is a big room (its ways
     * would change) or is given up itself.
     */
    private static boolean mayHost(Floor h, int s) {
        if (h.hostFor[s] >= 0 || h.big(s) || h.hosts() >= 2) return false;
        if (!h.inward[s]) return true;
        int p = partner(s);
        return p >= 0 && (h.inward[p] || !h.big(p) && h.hostFor[p] < 0);
    }

    /** Floor h's slot s gives up its space to floor from's big room; it no longer opens onto the shaft (its partner does). */
    private static void host(Floor h, int s, int from) {
        h.hostFor[s] = from;
        if (h.inward[s]) {
            h.inward[s] = false;
            h.inward[partner(s)] = true;
        }
    }

    /** After every ring is made: each floor's big room takes the space it reaches into from the floor below or above. */
    private void giveUpSpace() {
        for (int k = 0; k < floors; k++) {
            Floor f = floor[k];
            for (int s = 0; s < 12; s++) {
                if (!f.big(s)) continue;
                if (k + 1 < floors && f.bigLowAt[s] < split[k]) giveUp(f, s, floor[k + 1], true);
                if (k > 0 && f.bigHighAt[s] > split[k - 1]) giveUp(f, s, floor[k - 1], false);
            }
        }
    }

    /**
     * Floor h's slot under (down) or over floor f's big room gives up the space the big room's air reaches into past
     * the split between them, over each square and a square round it: below, the ceilings come down under the big
     * room's lowest floor there (a chasm's bottom), or the square is rock if too little room is left; above, a square
     * is rock wherever its floor is not over the big room's highest ceiling there. What stood in a square made rock,
     * or above a ceiling brought down, goes.
     */
    private void giveUp(Floor f, int s, Floor h, boolean down) {
        int x0 = SLOT_X[s] * PIECE, y0 = SLOT_Y[s] * PIECE;
        float cut = down ? split[f.index] : split[f.index - 1];
        float[] top = new float[PART * PART];
        java.util.Arrays.fill(top, Float.MAX_VALUE);
        boolean[] rock = new boolean[PART * PART];
        for (int y = y0; y < y0 + PIECE; y++) {
            for (int x = x0; x < x0 + PIECE; x++) {
                float lim = down ? Float.MAX_VALUE : -Float.MAX_VALUE;
                boolean near = false;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx, yy = y + dy;
                        if (xx < x0 || yy < y0 || xx >= x0 + PIECE || yy >= y0 + PIECE) continue;
                        Tile t = f.made.getTileOrNull(xx, yy);
                        if (t == null || t.blockMotion || t.renderSolid) continue;
                        if (down) {
                            float lowest = t.floorHeight + Math.min(Math.min(t.slopeNE, t.slopeNW), Math.min(t.slopeSE, t.slopeSW));
                            if (lowest < cut) {
                                lim = Math.min(lim, lowest);
                                near = true;
                            }
                        } else {
                            float highest = t.ceilHeight + Math.max(Math.max(t.ceilSlopeNE, t.ceilSlopeNW), Math.max(t.ceilSlopeSE, t.ceilSlopeSW));
                            if (highest > cut) {
                                lim = Math.max(lim, highest);
                                near = true;
                            }
                        }
                    }
                }
                if (!near) continue;
                int i = at(x, y);
                h.claimed[i] = true;
                Tile t = h.made.getTileOrNull(x, y);
                if (t == null || t.blockMotion || t.renderSolid) continue;
                float[] fl = {t.floorHeight + t.slopeNE, t.floorHeight + t.slopeNW, t.floorHeight + t.slopeSE, t.floorHeight + t.slopeSW};
                float[] ce = {t.ceilHeight + t.ceilSlopeNE, t.ceilHeight + t.ceilSlopeNW, t.ceilHeight + t.ceilSlopeSE, t.ceilHeight + t.ceilSlopeSW};
                boolean solid = false, lowered = false;
                if (down) {
                    for (int c = 0; c < 4; c++) {
                        if (ce[c] > lim - 0.15f) {
                            ce[c] = lim - 0.15f;
                            lowered = true;
                        }
                    }
                    if (lowered) {
                        setCorners(t, fl, ce);
                        solid = t.getMinOpenHeight() < 0.9f;
                    }
                } else {
                    for (int c = 0; c < 4; c++) if (fl[c] < lim + 0.15f) solid = true;
                }
                if (solid) {
                    // Rock with the picture of the piece's own rock nearest it (an open square's wall picture can be
                    // one the game draws no walls with, and the rock's faces would not be drawn), else the floor's.
                    Tile r = Tile.NewSolidTile();
                    Tile like = nearestRock(h.made, x, y, x0, y0);
                    r.wallTex = like != null ? like.wallTex : h.band.wall;
                    r.wallTexAtlas = like != null ? like.wallTexAtlas : h.band.atlasWall;
                    h.made.setTile(x, y, r);
                    rock[i] = true;
                    h.givenUp++;
                } else if (lowered) {
                    h.ceilingsLowered++;
                    top[i] = Math.min(Math.min(ce[0], ce[1]), Math.min(ce[2], ce[3]));
                }
            }
        }
        // An open square beside new rock whose own wall picture is one the game draws no walls with (water's edge, the
        // sky's) never needed a wall there in the piece: given the nearest rock's picture, or the rock's face is not
        // drawn and the square looks through it.
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = y0; y < y0 + PIECE; y++) {
            for (int x = x0; x < x0 + PIECE; x++) {
                Tile t = h.made.getTileOrNull(x, y);
                if (t == null || t.blockMotion || t.renderSolid || TileManager.instance.drawWalls(t)) continue;
                boolean byRock = false;
                for (int[] d : dirs) {
                    int xx = x + d[0], yy = y + d[1];
                    if (xx >= 0 && yy >= 0 && xx < PART && yy < PART && rock[at(xx, yy)]) byRock = true;
                }
                if (!byRock) continue;
                Tile like = nearestRock(h.made, x, y, x0, y0);
                t.wallTex = like != null ? like.wallTex : h.band.wall;
                t.wallTexAtlas = like != null ? like.wallTexAtlas : h.band.atlasWall;
                h.wallsGiven++;
            }
        }
        for (Array<Entity> list : Dungeon.lists(h.made)) {
            for (int q = list.size - 1; q >= 0; q--) {
                Entity e = list.get(q);
                if (e == null) continue;
                int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
                if (x < 0 || y < 0 || x >= PART || y >= PART) continue;
                int i = at(x, y);
                if (rock[i] || e.z - 0.5f > top[i] - 0.25f) {
                    list.removeIndex(q);
                    h.thingsGivenUp++;
                }
            }
        }
        for (int q = h.made.editorMarkers.size - 1; q >= 0; q--) {
            EditorMarker m = h.made.editorMarkers.get(q);
            if (m.x >= 0 && m.y >= 0 && m.x < PART && m.y < PART && rock[at(m.x, m.y)]) h.made.editorMarkers.removeIndex(q);
        }
    }

    /** Moves a tile's floor and ceiling corners into low..high; whether anything moved. */
    static boolean clampTile(Tile t, float low, float high) {
        float[] fl = {t.floorHeight + t.slopeNE, t.floorHeight + t.slopeNW, t.floorHeight + t.slopeSE, t.floorHeight + t.slopeSW};
        float[] ce = {t.ceilHeight + t.ceilSlopeNE, t.ceilHeight + t.ceilSlopeNW, t.ceilHeight + t.ceilSlopeSE, t.ceilHeight + t.ceilSlopeSW};
        boolean moved = false;
        for (int c = 0; c < 4; c++) {
            if (fl[c] < low) {
                fl[c] = low;
                moved = true;
            }
            if (ce[c] > high) {
                ce[c] = high;
                moved = true;
            }
        }
        if (!moved) return false;
        setCorners(t, fl, ce);
        return true;
    }

    /** How far below its banks water is kept. */
    static final float BANK = 0.12f;

    /**
     * Water lifted to fit its floor's band (clampTile) can end up above the ground beside it, and the game draws water at
     * its floor's height, so it stood on the floor like a block. Each corner of an open square beside water that is lower
     * than the water is raised to just above it. Returns how many squares were raised.
     */
    static int bankWater(Level l, int x0, int y0, int w, int h) {
        int raised = 0;
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                Tile water = l.getTileOrNull(x, y);
                if (water == null || water.blockMotion || water.renderSolid) continue;
                TileData data = TileManager.instance.getDataForTile(water);
                if (data == null || !data.isWater) continue;
                float top = water.floorHeight + Math.max(Math.max(water.slopeNE, water.slopeNW), Math.max(water.slopeSE, water.slopeSW)) + BANK;
                for (int[] d : DIRS4) {
                    Tile t = l.getTileOrNull(x + d[0], y + d[1]);
                    if (t == null || t.blockMotion || t.renderSolid) continue;
                    TileData beside = TileManager.instance.getDataForTile(t);
                    if (beside != null && (beside.isWater || beside.darkenFloor)) continue;
                    float[] fl = {t.floorHeight + t.slopeNE, t.floorHeight + t.slopeNW, t.floorHeight + t.slopeSE, t.floorHeight + t.slopeSW};
                    float[] ce = {t.ceilHeight + t.ceilSlopeNE, t.ceilHeight + t.ceilSlopeNW, t.ceilHeight + t.ceilSlopeSE, t.ceilHeight + t.ceilSlopeSW};
                    boolean moved = false;
                    for (int c = 0; c < 4; c++) {
                        if (fl[c] < top) {
                            fl[c] = top;
                            moved = true;
                        }
                    }
                    if (!moved) continue;
                    setCorners(t, fl, ce);
                    raised++;
                }
            }
        }
        return raised;
    }

    private static final int[][] DIRS4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Sets a tile's four floor and four ceiling corners (NE, NW, SE, SW: the corners at (0,0), (1,0), (0,1), (1,1)). */
    static void setCorners(Tile t, float[] fl, float[] ce) {
        float lowest = Math.min(Math.min(fl[0], fl[1]), Math.min(fl[2], fl[3]));
        float highest = Math.max(Math.max(ce[0], ce[1]), Math.max(ce[2], ce[3]));
        t.floorHeight = lowest;
        t.slopeNE = fl[0] - lowest;
        t.slopeNW = fl[1] - lowest;
        t.slopeSE = fl[2] - lowest;
        t.slopeSW = fl[3] - lowest;
        t.ceilHeight = highest;
        t.ceilSlopeNE = ce[0] - highest;
        t.ceilSlopeNW = ce[1] - highest;
        t.ceilSlopeSE = ce[2] - highest;
        t.ceilSlopeSW = ce[3] - highest;
    }

    /** The game's hand-made pieces of a kind for a theme, with whether each fits a band; loaded once. */
    private final Map<String, List<String[]>> pieceLists = new HashMap<String, List<String[]>>();
    private final Map<String, FileHandle> pieceFiles = new HashMap<String, FileHandle>();
    /** Each hand-made piece's lowest floor and highest ceiling, in its own heights (its floor at -0.5). */
    private final Map<String, float[]> pieceExtent = new HashMap<String, float[]>();

    static String folder(GenTile.TileTypes type) {
        switch (type) {
            case corner: return "Corners/";
            case hall: return "Halls/";
            case tri_intersection: return "TriIntersections/";
            default: return "Intersections/";
        }
    }

    @SuppressWarnings("unchecked")
    private List<String[]> pieces(Floor f, GenTile.TileTypes type) throws Exception {
        String key = f.theme + "/" + type;
        List<String[]> list = pieceLists.get(key);
        if (list != null) return list;
        list = new ArrayList<String[]>();
        Method files = DungeonGenerator.class.getDeclaredMethod("getLevelFilesInDir", String.class);
        files.setAccessible(true);
        ArrayMap<String, FileHandle> found = (ArrayMap<String, FileHandle>) files.invoke(null, DungeonGenerator.GetThemeDir(f.theme) + folder(type));
        float low = -0.5f - SPLIT_BELOW + 0.1f, high = -0.5f + DROP - SPLIT_BELOW - 0.05f;
        for (int i = 0; i < found.size; i++) {
            String name = found.getKeyAt(i);
            FileHandle file = found.getValueAt(i);
            pieceFiles.put(key + "/" + name, file);
            Level piece = read(file);
            if (piece == null || piece.width != PIECE || piece.height != PIECE) continue;
            float least = Float.MAX_VALUE, most = -Float.MAX_VALUE;
            for (Tile t : piece.tiles) {
                if (t == null || t.blockMotion || t.renderSolid) continue;
                TileData data = TileManager.instance.getDataForTile(t);
                float drop = data != null && data.isWater ? 0.45f : 0f;
                least = Math.min(least, t.floorHeight + Math.min(Math.min(t.slopeNE, t.slopeNW), Math.min(t.slopeSE, t.slopeSW)) - drop);
                most = Math.max(most, t.ceilHeight + Math.max(Math.max(t.ceilSlopeNE, t.ceilSlopeNW), Math.max(t.ceilSlopeSE, t.ceilSlopeSW)));
            }
            boolean fits = least >= low && most <= high;
            list.add(new String[] {name, fits ? "fits" : "clamped"});
            pieceExtent.put(key + "/" + name, new float[] {least, most});
        }
        pieceLists.put(key, list);
        return list;
    }

    static Level read(FileHandle file) {
        try {
            if (file.name().endsWith(".bin")) return KryoSerializer.loadLevel(file.readBytes());
            return JsonUtil.fromJson(Level.class, file.readString());
        } catch (Exception broken) {
            return null;
        }
    }

    private Level loadPiece(Floor f, GenTile.TileTypes type, String name) {
        return read(pieceFiles.get(f.theme + "/" + type + "/" + name));
    }

    /**
     * A hand-made piece for a slot: never one this floor has used already, and if it can be, not one the floor above
     * used; one that fits the band before one that does not. The game's "_unique" pieces once in a whole game. Null
     * when every piece of the kind is used on this floor.
     */
    private String pickPiece(Floor f, GenTile.TileTypes type, Random r, Progression progression, Set<String> usedAbove, Set<String> used) throws Exception {
        List<String[]> all = pieces(f, type);
        for (int pass = 0; pass < 4; pass++) {
            boolean fitting = pass < 2, freshAbove = pass % 2 == 0;
            List<String> from = new ArrayList<String>();
            for (String[] p : all) {
                if (fitting && !"fits".equals(p[1])) continue;
                // A piece that reaches as far past the band as a big room does is used whole, as a big room, or not at
                // all: cut down to the band, its climbs and drops are broken (More Chunks' BigClimb left a pocket
                // that was dropped into and never left). Only when there is nothing else at all.
                if (pass < 3 && reachesFar(f, type, p)) continue;
                if (used.contains(p[0]) || freshAbove && usedAbove.contains(p[0])) continue;
                if (p[0].contains("_unique") && progression.uniqueTilesSeen.contains(p[0], false)) continue;
                from.add(p[0]);
            }
            if (from.isEmpty()) continue;
            String name = from.get(r.nextInt(from.size()));
            if (name.contains("_unique")) progression.uniqueTilesSeen.add(name);
            return name;
        }
        return null;
    }

    /** A room the theme's room maker makes up for a slot, with the slot's ways out; null if it has none or fails. */
    private Level madeUpRoom(Floor f, GenTile tile, int s) {
        if (f.roomType == null) return null;
        int k = f.index;
        for (int attempt = 0; attempt < 10; attempt++) {
            Level room = Finishing.blank(PIECE, PIECE);
            Dungeon.seedAll(Dungeon.mix(seed, 400 + k, s * 16 + attempt));
            RoomGenerator maker = new RoomGenerator(room, f.roomType);
            maker.random.setSeed(Dungeon.mix(seed, 300 + k, s * 16 + attempt));
            if (maker.generate(tile.exitTop, tile.exitBottom, tile.exitRight, tile.exitLeft)) return room;
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------------ features

    /** The ways from the ring onto the rim of floor f, through the rock round the middle. */
    private void openExits(Floor f) {
        int k = f.index;
        for (int s = 0; s < 12; s++) {
            if (!f.inward[s]) continue;
            int sx = SLOT_X[s], sy = SLOT_Y[s];
            int bx, by, dx, dy;
            if (sy == 0) { bx = sx * PIECE + 8; by = C0; dx = 0; dy = 1; }
            else if (sy == 3) { bx = sx * PIECE + 8; by = C1 - 1; dx = 0; dy = -1; }
            else if (sx == 0) { bx = C0; by = sy * PIECE + 8; dx = 1; dy = 0; }
            else { bx = C1 - 1; by = sy * PIECE + 8; dx = -1; dy = 0; }
            // The open squares of the piece along its inner edge, at the middle of the side and either side of it.
            // Each is opened at the height a body walks there (water at its top), and only those near the highest
            // of them, so a way never opens onto the bottom of a channel deeper than a step.
            int opened = 0;
            float height = 0f;
            boolean start = k == 0 && s == startSlot;
            float[] walkAt = new float[3];
            float highest = -Float.MAX_VALUE;
            for (int o = -1; o <= 1; o++) {
                walkAt[o + 1] = Float.NaN;
                if (start && o != 0) continue;
                int x = bx + (dx == 0 ? o : 0), y = by + (dy == 0 ? o : 0);
                Tile ringSide = f.made.getTileOrNull(x - dx, y - dy);
                if (ringSide == null || !Dungeon.open(ringSide) || !PitTests.stand(ringSide)) continue;   // not onto a chasm
                // Not onto lava, nor beside it within two squares of the way: a way in that opens onto a room of lava
                // is a way to burn.
                if (lavaNear(f.made, x - 2 * dx, y - 2 * dy, 2)) continue;
                TileData data = TileManager.instance.getDataForTile(ringSide);
                float h = ringSide.getFloorHeight(x - dx + 0.5f, y - dy + 0.5f) + (data != null && data.isWater ? 0.4f : 0f);
                walkAt[o + 1] = h;
                highest = Math.max(highest, h);
            }
            for (int o = -1; o <= 1; o++) {
                float h = walkAt[o + 1];
                if (Float.isNaN(h) || h < highest - 0.3f) continue;
                int x = bx + (dx == 0 ? o : 0), y = by + (dy == 0 ? o : 0);
                int i = at(x, y);
                f.kind[i] = GROUND;
                f.what[i] = EXIT;
                for (int c = 0; c < 4; c++) {
                    f.fl[i * 4 + c] = h;
                    f.ce[i * 4 + c] = h + (start ? 1.8f : 2.3f);
                    f.ce[i * 4 + c] = Math.min(f.ce[i * 4 + c], roofCap(k));
                }
                f.covered[i] = true;
                height += h;
                opened++;
            }
            if (opened == 0) {
                notes.add("floor " + Layout.name(k) + " slot " + s + ": its piece has no way open towards the shaft");
                f.inward[s] = false;
                continue;
            }
            f.exits.add(new int[] {bx, by, dx, dy, s});
            f.exitHeights.add(new float[] {bx + 0.5f, by + 0.5f, height / opened});
        }
        shapeExits(f);
    }

    /** The kinds of way in from the ring: an arch with a torch either side, a rough broken gap with rubble before it,
     * a low crawl with no light, a wide double opening with a pillar in the middle. */
    static final int ARCH = 0, GAP = 1, CRAWL = 2, DOUBLE = 3;

    /**
     * Gives each way in a kind, going round the ring so that no two next to each other are alike (the start's way is
     * an arch), and shapes it so.
     */
    private void shapeExits(Floor f) {
        int k = f.index, n = f.exits.size();
        Random r = new Random(Dungeon.mix(seed, 35, k));
        // Round the ring in order: the start's way an arch; every other way the next kind round from a turn of the
        // dice that is not its neighbour's before it, nor (for the last) the first's.
        int[] kinds = new int[n];
        int offset = r.nextInt(4);
        for (int e = 0; e < n; e++) {
            if (k == 0 && f.exits.get(e)[4] == startSlot) {
                kinds[e] = ARCH;
                continue;
            }
            int next = e + 1 < n && k == 0 && f.exits.get(e + 1)[4] == startSlot ? ARCH : -1;
            for (int t = 0; t < 4; t++) {
                int kind = (offset + e + t) % 4;
                if (e > 0 && kind == kinds[e - 1] || kind == next || e == n - 1 && n > 1 && kind == kinds[0]) continue;
                kinds[e] = kind;
                break;
            }
        }
        for (int e = 0; e < n; e++) {
            int[] x = f.exits.get(e);
            int kind = kinds[e];
            f.exitKind.add(kind);
            if (kind == ARCH) continue;
            int bx = x[0], by = x[1], dx = x[2], dy = x[3];
            int ax = dx == 0 ? 1 : 0, ay = dy == 0 ? 1 : 0;
            float h = f.exitHeights.get(e)[2];
            float cap = roofCap(k);
            if (kind == GAP || kind == DOUBLE) {
                // Wider: two more squares each side where the room behind is open at about the same height.
                for (int o = -2; o <= 2; o++) {
                    int sx = bx + o * ax, sy = by + o * ay, i = at(sx, sy);
                    if (f.what[i] == EXIT) continue;
                    if (f.kind[i] != SOLID || f.kind[at(sx + dx, sy + dy)] != GROUND) continue;
                    Tile ringSide = f.made.getTileOrNull(sx - dx, sy - dy);
                    if (ringSide == null || !Dungeon.open(ringSide)) continue;
                    float hh = ringSide.getFloorHeight(sx - dx + 0.5f, sy - dy + 0.5f);
                    if (Math.abs(hh - h) > 0.25f || ringSide.isWater()) continue;
                    f.kind[i] = GROUND;
                    f.what[i] = EXIT;
                    f.covered[i] = true;
                    for (int c = 0; c < 4; c++) {
                        f.fl[i * 4 + c] = hh;
                        f.ce[i * 4 + c] = Math.min(hh + 2.3f, cap);
                    }
                }
            }
            for (int o = -2; o <= 2; o++) {
                int sx = bx + o * ax, sy = by + o * ay, i = at(sx, sy);
                if (f.what[i] != EXIT) continue;
                for (int c = 0; c < 4; c++) {
                    float fl = f.fl[i * 4 + c];
                    if (kind == CRAWL) f.ce[i * 4 + c] = Math.min(fl + 1.05f, cap);
                    if (kind == GAP) f.ce[i * 4 + c] = Math.min(fl + 1.5f + 0.9f * r.nextFloat(), cap);
                }
            }
            if (kind == DOUBLE) {
                // A pillar in the middle, if the way is wide enough to keep a square open either side of it.
                int open = 0;
                for (int o = -2; o <= 2; o++) if (f.what[at(bx + o * ax, by + o * ay)] == EXIT) open++;
                int i = at(bx, by);
                if (open >= 3 && f.what[at(bx - ax, by - ay)] == EXIT && f.what[at(bx + ax, by + ay)] == EXIT) {
                    f.kind[i] = SOLID;
                    f.what[i] = RIM;
                    // The way's own square is now the opening beside the pillar.
                    x[0] = bx - ax;
                    x[1] = by - ay;
                    f.exitHeights.get(e)[0] -= ax;
                    f.exitHeights.get(e)[1] -= ay;
                }
            }
            if (kind == GAP) {
                // Rubble: a fallen block on the rim beside the way, where it leaves the rim in one piece.
                for (int side = -1; side <= 1; side += 2) {
                    int sx = bx + side * 2 * ax + dx * 2, sy = by + side * 2 * ay + dy * 2, i = at(sx, sy);
                    if (!inMiddle(sx, sy) || f.kind[i] != GROUND || f.what[i] != RIM) continue;
                    int before = rimPieces(f);
                    f.what[i] = BOULDER;
                    if (rimPieces(f) > before) {
                        f.what[i] = RIM;
                        continue;
                    }
                    float lift = 0.35f + 0.3f * r.nextFloat();
                    for (int c = 0; c < 4; c++) f.fl[i * 4 + c] += lift + 0.15f * (r.nextFloat() - 0.5f);
                    break;
                }
            }
        }
    }

    int startSlot = -1;

    /**
     * The ring's one-way places made two-way: from the ways onto the rim, which squares of the ring a body reaches
     * (walking and dropping) and which of those it can get back from walking (a player who does not think to jump
     * must not be stuck in a water channel); a square reached but not left (the bottom of a channel or a sunken
     * floor, often after its band's clamp) is raised to a step (0.3) below the square it would climb out to, if its
     * ceiling leaves room; again from the new edge, so a channel gets steps up its side. The pieces' own things on a
     * square raised go up with it. Returns how many squares were raised.
     */
    private int unstick(Floor f) {
        Level m = f.made;
        int n = PART * PART, raised = 0;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        com.badlogic.gdx.math.Vector3 zero = new com.badlogic.gdx.math.Vector3();
        float[] lifted = new float[n], oldFloor = new float[n];
        for (int i = 0; i < n; i++) oldFloor[i] = Float.NaN;
        // Squares solid things keep a body out of (a crusher's blocks, a statue) are neither reached nor a way back.
        boolean[] held = new boolean[n];
        PitTests.markBlocked(m, PART, PART, held);
        for (int pass = 0; pass < 120; pass++) {
            boolean[] reach = new boolean[n], back = new boolean[n];
            ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
            for (int[] e : f.exits) {
                int x = e[0] - e[2], y = e[1] - e[3];
                if (!ringStand(m, x, y)) continue;
                reach[at(x, y)] = back[at(x, y)] = true;
                todo.add(at(x, y));
            }
            ArrayDeque<Integer> todoBack = new ArrayDeque<Integer>(todo);
            // Reached with the game's jump too (a body that jumps onto a sill and drops behind it is as stuck), left
            // walking only.
            flood(reach, todo, (c, j) -> ringStand(m, j % PART, j / PART) && !held[j]
                    && ringRise(m, c % PART, c / PART, j % PART, j / PART, zero) <= PitTests.STEP + PitTests.JUMP);
            flood(back, todoBack, (c, j) -> ringStand(m, j % PART, j / PART) && !held[j]
                    && ringRise(m, j % PART, j / PART, c % PART, c / PART, zero) <= PitTests.STEP);
            boolean changed = false;
            for (int i = 0; i < n; i++) {
                if (!reach[i] || back[i]) continue;
                int x = i % PART, y = i / PART;
                Tile t = m.getTileOrNull(x, y);
                float best = Float.MAX_VALUE;
                for (int[] d : dirs) {
                    int bx = x + d[0], by = y + d[1];
                    if (!ringStand(m, bx, by) || held[at(bx, by)] || !back[at(bx, by)]) continue;
                    float rise = ringRise(m, x, y, bx, by, zero);
                    if (rise < best) best = rise;
                }
                if (best == Float.MAX_VALUE || best > 40f) continue;
                float lift = best - 0.3f;
                if (lift <= 0f) continue;
                float short_ = 0.9f - (t.getMinOpenHeight() - lift);
                if (short_ > 0f) {
                    // Too low under its ceiling once raised: the ceiling goes up too, if that keeps under the split above
                    // and the square's space above is not given up to another floor's big room.
                    if (f.claimed[i]) continue;
                    float cap = roofCap(f.index);
                    float top = Math.max(Math.max(t.ceilHeight + t.ceilSlopeNE, t.ceilHeight + t.ceilSlopeNW),
                            Math.max(t.ceilHeight + t.ceilSlopeSE, t.ceilHeight + t.ceilSlopeSW));
                    if (top + short_ > cap) continue;
                    t.ceilHeight += short_;
                }
                if (Float.isNaN(oldFloor[i])) oldFloor[i] = t.floorHeight;
                t.floorHeight += lift;
                lifted[i] += lift;
                raised++;
                changed = true;
            }
            if (!changed) break;
        }
        // The things standing on a raised square (not those hung higher up) go up with its floor.
        for (Array<Entity> list : Dungeon.lists(m)) {
            for (Entity e : list) {
                if (e == null) continue;
                int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y);
                if (x < 0 || y < 0 || x >= PART || y >= PART) continue;
                int i = at(x, y);
                if (lifted[i] > 0f && e.z - 0.5f < oldFloor[i] + 1.0f) e.z += lifted[i];
            }
        }
        return raised;
    }

    /** A square of the ring (not the middle) a body can stand in, in the ring's own level. */
    private static boolean ringStand(Level m, int x, int y) {
        if (x < 0 || y < 0 || x >= PART || y >= PART || inMiddle(x, y)) return false;
        return PitTests.stand(m.getTileOrNull(x, y));
    }

    /** How far a body climbs stepping from one square to the one beside it (any amount below 0 is a drop); MAX if no way. */
    private static float ringRise(Level m, int ax, int ay, int bx, int by, com.badlogic.gdx.math.Vector3 zero) {
        float[] e = new float[3];
        if (!PitTests.edge(m.getTileOrNull(ax, ay), ax, ay, m.getTileOrNull(bx, by), bx, by, e)) return Float.MAX_VALUE;
        if (e[2] - Math.max(e[0], e[1]) < PitTests.ROOM) return Float.MAX_VALUE;
        return e[1] - e[0];
    }

    /**
     * Openings from the ring's rooms onto the rim, so that from across the shaft lit rooms are seen and what moves in
     * them: on each floor two or three, each three squares wide, or five with two pillars (an arcade), in the
     * middle's outer wall where a room lies at most three squares back and a few squares of rim in front. The opening
     * runs at the room's floor (cut through the rock between), up to a little over a body's height: where the room is
     * about level with the rim it is walked through, where it stands higher it is a balcony over the rim. Rooms with
     * lava or water at the opening are passed over, and so are rooms too low to stand in. Kept apart and away from the
     * ways in. Each gets a lamp inside, so the room is lit when seen from across.
     */
    private void openWindows(Floor f) {
        int k = f.index;
        float w = walk(k);
        Random r = new Random(Dungeon.mix(seed, 34, k));
        List<int[]> spots = new ArrayList<int[]>();
        for (int side = 0; side < 4; side++) {
            for (int t = C0 + 4; t < C1 - 4; t++) {
                int x = side == 0 ? t : side == 1 ? t : side == 2 ? C0 : C1 - 1;
                int y = side == 0 ? C0 : side == 1 ? C1 - 1 : t;
                int dx = side == 2 ? 1 : side == 3 ? -1 : 0, dy = side == 0 ? 1 : side == 1 ? -1 : 0;
                spots.add(new int[] {x, y, dx, dy});
            }
        }
        java.util.Collections.shuffle(spots, r);
        int want = 2 + r.nextInt(2);
        for (int[] p : spots) {
            if (f.windows >= want) break;
            int x = p[0], y = p[1], dx = p[2], dy = p[3];
            int ax = dy != 0 ? 1 : 0, ay = dx != 0 ? 1 : 0;   // along the wall
            boolean apart = true;
            for (int[] m : f.windowAt) if (Math.abs(m[0] - x) + Math.abs(m[1] - y) < 9) apart = false;
            if (!apart || nearExit(f, x + 0.5f, y + 0.5f, 4.5f)) continue;
            // Five squares wide if it can be, else three.
            for (int half = 2; half >= 1; half--) {
                if (openWindow(f, x, y, dx, dy, ax, ay, half, w)) break;
            }
        }
        // No room of the ring near enough at a height that fits: a lit hall cut into the rock behind the middle's wall,
        // seen from across.
        if (f.windows == 0) {
            for (int half = 2; half >= 1 && f.windows == 0; half--) for (int[] p : spots) if (carveHall(f, p[0], p[1], p[2], p[3], half)) break;
        }
        if (f.windows == 0) notes.add("floor " + Layout.name(k) + ": no room opens onto the shaft where it is seen from across (halls refused: "
                + java.util.Arrays.toString(f.hallRefused) + " for shape, rim height, ring not rock, roof, not seen)");
    }

    /**
     * A hall cut into solid rock of the ring behind the middle's outer wall at (x, y): 5 wide and 3 deep, its floor at
     * the rim's height in front, opening onto the rim by an arcade of three with two pillars, a lamp inside and a
     * monster of the floor in it. Only where all of it (and a square round it) is rock now, the rim in front is
     * within a step of its floor, and it is seen from across. Whether it was made.
     */
    private static boolean hallNo(Floor f, int why) {
        f.hallRefused[why]++;
        return false;
    }

    private boolean carveHall(Floor f, int x, int y, int dx, int dy, int half) {
        int k = f.index;
        int ax = dy != 0 ? 1 : 0, ay = dx != 0 ? 1 : 0;
        float back = -Float.MAX_VALUE;
        for (int o = -half; o <= half; o++) {
            int sx = x + o * ax, sy = y + o * ay, i = at(sx, sy), front = at(sx + dx, sy + dy);
            if (f.kind[i] != SOLID || f.what[i] != RIM || f.kind[front] != GROUND || f.what[front] != RIM) return hallNo(f, 0);
            if (f.kind[at(sx + 2 * dx, sy + 2 * dy)] != GROUND) return hallNo(f, 0);
            back = Math.max(back, max4(f.fl, front));
        }
        for (int o = -half; o <= half; o++) {
            int front = at(x + o * ax + dx, y + o * ay + dy);
            for (int c = 0; c < 4; c++) if (f.fl[front * 4 + c] < back - PitTests.STEP + 0.02f) return hallNo(f, 1);
        }
        // Cut through rock, or through the edge of a room of the ring (it then joins the hall; a sunken or raised
        // join is made two-way by unstick after), never by lava or water.
        for (int o = -half - 1; o <= half + 1; o++) {
            for (int n = 1; n <= 4; n++) {
                Tile t = f.made.getTileOrNull(x + o * ax - n * dx, y + o * ay - n * dy);
                if (t == null || f.claimed[at(x + o * ax - n * dx, y + o * ay - n * dy)]) return hallNo(f, 2);
                if (!(t.renderSolid || t.blockMotion) && (lavaNear(f.made, x + o * ax - n * dx, y + o * ay - n * dy, 0) || t.isWater())) return hallNo(f, 2);
            }
        }
        float top = Math.min(back + 2.2f, roofCap(k));
        if (top - back < 1.5f) return hallNo(f, 3);
        if (!seenAcross(f, x, y, back)) return hallNo(f, 4);
        Band b = f.band;
        for (int o = -half; o <= half; o++) {
            for (int n = 1; n <= 3; n++) {
                Tile cut = new Tile();
                setCorners(cut, new float[] {back, back, back, back}, new float[] {top, top, top, top});
                cut.floorTex = b.floors[0];
                cut.floorTexAtlas = b.atlasFloor;
                cut.ceilTex = b.ceil;
                cut.ceilTexAtlas = b.atlasCeil;
                cut.wallTex = b.wall;
                cut.wallTexAtlas = b.atlasWall;
                cut.wallBottomTex = b.wall;
                cut.wallBottomTexAtlas = b.atlasWall;
                int hx = x + o * ax - n * dx, hy = y + o * ay - n * dy;
                f.made.setTile(hx, hy, cut);
                // The room's own things on a square cut to the hall's floor go (they stood at another height).
                for (Array<Entity> list : Dungeon.lists(f.made)) {
                    for (int q = list.size - 1; q >= 0; q--) {
                        Entity e = list.get(q);
                        if (e != null && (int) Math.floor(e.x) == hx && (int) Math.floor(e.y) == hy) list.removeIndex(q);
                    }
                }
                for (int q = f.made.editorMarkers.size - 1; q >= 0; q--) {
                    EditorMarker m = f.made.editorMarkers.get(q);
                    if (m.x == hx && m.y == hy) f.made.editorMarkers.removeIndex(q);
                }
            }
            f.windowSlot[slotAt(x + o * ax - dx, y + o * ay - dy)] = true;
            if (half == 2 && Math.abs(o) == 1) continue;   // the arcade's two pillars
            int i = at(x + o * ax, y + o * ay);
            f.kind[i] = GROUND;
            f.what[i] = OPENING;
            f.covered[i] = true;
            for (int c = 0; c < 4; c++) {
                f.fl[i * 4 + c] = back;
                f.ce[i * 4 + c] = Math.min(back + 1.7f, top);
            }
        }
        int rx = x - 2 * dx, ry = y - 2 * dy;
        f.windowLamps.add(new float[] {rx + 0.5f, ry + 0.5f, back + 1.5f});
        f.made.editorMarkers.add(new EditorMarker(GenInfo.Markers.monster, x - 3 * dx, y - 3 * dy));
        f.roomThings++;
        f.windowAt.add(new int[] {x, y, dx, dy, half});
        f.windows++;
        f.halls++;
        return true;
    }

    /** Whether any square within reach (each way) of a square of a made level is lava. */
    static boolean lavaNear(Level m, int x, int y, int reach) {
        for (int oy = -reach; oy <= reach; oy++) {
            for (int ox = -reach; ox <= reach; ox++) {
                Tile t = m.getTileOrNull(x + ox, y + oy);
                if (t == null) continue;
                TileData data = TileManager.instance == null ? null : TileManager.instance.getDataForTile(t);
                if (t.data != null && t.data.isLava || data != null && data.isLava) return true;
            }
        }
        return false;
    }

    /** Whether a square of floor k's part is where the wall behind the lower part of the path from above stands (see features). */
    private boolean pathWallAt(int k, int x, int y) {
        if (k == 0 || floor[k - 1].kind[at(x, y)] == HOLE) return false;
        float px = x + 0.5f, py = y + 0.5f, d = dist(px, py);
        float u = wrap(angle(px, py) - floor[k - 1].pathStart);
        if (u > SPAN || d < outer(u) - 0.05f || d > outer(u) + 1.0f) return false;
        return u >= 0.3f * SPAN && u <= SPAN - 0.25f;
    }

    /**
     * Whether an opening at (x, y), its floor at height back, is seen from the rim across the shaft: a line from a
     * little above its floor to the eye of a body standing on the far rim, straight across the middle, passes no rock,
     * no path's side wall, no ground (a path's lower part, a lip) and no roof.
     */
    private boolean seenAcross(Floor f, int x, int y, float back) {
        // From straight across, or a little to either side (the spire stands in the middle of the lower floors).
        for (float turn : new float[] {0f, 0.5f, -0.5f, 0.9f, -0.9f}) if (seenFrom(f, x, y, back, turn)) return true;
        return false;
    }

    private boolean seenFrom(Floor f, int x, int y, float back, float turn) {
        int k = f.index;
        float ax = x + 0.5f, ay = y + 0.5f, a = angle(ax, ay) + 3.1415927f + turn;
        float far = (floors > 1 && k + 1 < floors ? radius(k, a) : 9f) + 1.6f;
        float bx = MID + (float) Math.cos(a) * far, by = MID + (float) Math.sin(a) * far;
        int far0 = at((int) Math.floor(bx), (int) Math.floor(by));
        if (f.kind[far0] != GROUND) return false;   // somewhere a body stands
        float ha = back + 1.0f, hb = max4(f.fl, far0) + 0.6f;
        float len = (float) Math.hypot(bx - ax, by - ay);
        for (float s = 0.7f; s < len - 0.7f; s += 0.2f) {
            float t = s / len, px = ax + (bx - ax) * t, py = ay + (by - ay) * t, h = ha + (hb - ha) * t;
            int sx = (int) Math.floor(px), sy = (int) Math.floor(py);
            if (!inMiddle(sx, sy)) continue;
            int j = at(sx, sy);
            if (f.kind[j] == SOLID || pathWallAt(k, sx, sy)) return false;
            if (f.kind[j] == GROUND && h < max4(f.fl, j) + 0.45f) return false;
            if (f.kind[j] == GROUND && f.covered[j]) {
                float roof = Math.min(Math.min(f.ce[j * 4], f.ce[j * 4 + 1]), Math.min(f.ce[j * 4 + 2], f.ce[j * 4 + 3]));
                if (h > roof - 0.1f) return false;
            }
        }
        return true;
    }

    /** One opening of 2 * half + 1 squares centred on (x, y); whether it was made. */
    private boolean openWindow(Floor f, int x, int y, int dx, int dy, int ax, int ay, int half, float w) {
        int k = f.index;
        int[] depths = new int[2 * half + 1];
        Tile behind = null;
        // Every square along: wall now, rim in front, and the same room the same number of squares back.
        for (int o = -half; o <= half; o++) {
            int sx = x + o * ax, sy = y + o * ay;
            int i = at(sx, sy), front = at(sx + dx, sy + dy);
            if (f.kind[i] != SOLID || f.what[i] != RIM) return false;
            if (f.kind[front] != GROUND || f.what[front] != RIM) return false;
            if (f.kind[at(sx + 2 * dx, sy + 2 * dy)] != GROUND) return false;
            int d = -1;
            for (int n = 1; n <= 6 && d < 0; n++) {
                if (f.claimed[at(sx - n * dx, sy - n * dy)]) return false;   // given up to another floor's big room
                Tile t = f.made.getTileOrNull(sx - n * dx, sy - n * dy);
                if (t != null && Dungeon.open(t)) d = n - 1;
                else if (t != null && !t.renderSolid && !t.blockMotion) return false;
            }
            if (d < 0) return false;
            depths[o + half] = d;
            Tile t = f.made.getTileOrNull(sx - (d + 1) * dx, sy - (d + 1) * dy);
            if (t.isWater() || t.data != null && t.data.isLava || t.tileSpaceType != Tile.TileSpaceType.EMPTY) return false;
            com.interrupt.dungeoneer.tiles.TileData data = com.interrupt.managers.TileManager.instance == null ? null
                    : com.interrupt.managers.TileManager.instance.getDataForTile(t);
            if (data != null && (data.isLava || data.isWater)) return false;
            if (o == 0) behind = t;
        }
        int rx = x - (depths[half] + 1) * dx, ry = y - (depths[half] + 1) * dy;
        float back = behind.getFloorHeight(rx + 0.5f, ry + 0.5f), ceil = behind.getCeilHeight(rx + 0.5f, ry + 0.5f);
        if (back < w - 0.5f || back > w + 1.6f) return false;
        // Every square's room at about the centre's height, so the opening's floor meets each.
        for (int o = -half; o <= half; o++) {
            int sx = x + o * ax, sy = y + o * ay, d = depths[o + half];
            Tile t = f.made.getTileOrNull(sx - (d + 1) * dx, sy - (d + 1) * dy);
            if (Math.abs(t.getFloorHeight(sx - (d + 1) * dx + 0.5f, sy - (d + 1) * dy + 0.5f) - back) > PitTests.STEP) return false;
        }
        float top = Math.min(Math.min(back + 1.7f, ceil), roofCap(k));
        if (top - back < 0.9f) return false;
        // No lava anywhere near the room behind: seen from across, a room of lava reads as a fire, and a body that
        // goes in burns.
        if (lavaNear(f.made, rx - dx * 2, ry - dy * 2, 3)) return false;
        if (!seenAcross(f, x, y, back)) return false;
        for (int o = -half; o <= half; o++) {
            int sx = x + o * ax, sy = y + o * ay;
            // The flat floor of each opening must not stand lower than the rim it opens on by more than a step.
            if (back < max4(f.fl, at(sx + dx, sy + dy)) - PitTests.STEP) return false;
        }
        for (int o = -half; o <= half; o++) {
            if (half == 2 && Math.abs(o) == 1) continue;   // the arcade's two pillars
            int sx = x + o * ax, sy = y + o * ay;
            for (int n = 1; n <= depths[o + half]; n++) {
                Tile cut = new Tile();
                setCorners(cut, new float[] {back, back, back, back}, new float[] {top, top, top, top});
                cut.floorTex = behind.floorTex;
                cut.floorTexAtlas = behind.floorTexAtlas;
                cut.ceilTex = behind.ceilTex;
                cut.ceilTexAtlas = behind.ceilTexAtlas;
                cut.wallTex = behind.wallTex;
                cut.wallTexAtlas = behind.wallTexAtlas;
                cut.wallBottomTex = behind.wallTex;
                cut.wallBottomTexAtlas = behind.wallTexAtlas;
                f.made.setTile(sx - n * dx, sy - n * dy, cut);
            }
            int i = at(sx, sy);
            f.kind[i] = GROUND;
            f.what[i] = OPENING;
            f.covered[i] = true;
            for (int c = 0; c < 4; c++) {
                f.fl[i * 4 + c] = back;
                f.ce[i * 4 + c] = top;
            }
            f.windowSlot[slotAt(sx - dx, sy - dy)] = true;
        }
        // A lamp a little inside the room, so it is lit when seen from across the shaft.
        f.windowLamps.add(new float[] {rx + 0.5f - dx * 1.5f, ry + 0.5f - dy * 1.5f, back + 1.2f});
        // Something in the lit room to be seen from across: a monster of the floor, or (every other opening) its loot.
        int mx = rx - dx, my = ry - dy;
        if (Dungeon.standable(f.made.getTileOrNull(mx, my))) {
            boolean monster = f.windows % 2 == 0;
            f.made.editorMarkers.add(new EditorMarker(monster ? GenInfo.Markers.monster : GenInfo.Markers.loot, mx, my));
            f.roomThings++;
        }
        f.windowAt.add(new int[] {x, y, dx, dy, half});
        f.windows++;
        return true;
    }

    /** The ring's slot of a local square in the ring, or 0 for a square of the middle. */
    static int slotAt(int x, int y) {
        int px = x / PIECE, py = y / PIECE;
        for (int s = 0; s < 12; s++) if (SLOT_X[s] == px && SLOT_Y[s] == py) return s;
        return 0;
    }

    static float max4(float[] corners, int i) {
        return Math.max(Math.max(corners[i * 4], corners[i * 4 + 1]), Math.max(corners[i * 4 + 2], corners[i * 4 + 3]));
    }

    /** Each floor's things as built, hashed (see the end of the building). */
    long[] thingsAtBuild;
    /** The top two floors' things as built, one line each (for finding what differs between two builds of a seed). */
    final List<String> thingsListed = new ArrayList<String>();

    /** On the top floor: which way onto the shaft the player starts by, a narrow dim way through the rim from it. */
    private void placeStartTunnel(Floor f) {
        // The side piece opening onto the shaft farthest round from where the top floor's path starts.
        float best = -1f;
        for (int s = 0; s < 12; s++) {
            if (!f.inward[s]) continue;
            float cx = SLOT_X[s] * PIECE + 8.5f, cy = SLOT_Y[s] * PIECE + 8.5f;
            float a = angle(cx, cy);
            float mid = floors > 1 ? wrap(f.pathStart + SPAN / 2f) : 0f;
            float off = Math.abs(wrap(a - mid));
            off = Math.min(off, 6.2831855f - off);
            if (off > best) {
                best = off;
                startSlot = s;
            }
        }
    }

    /** The exits, the start's tunnel, the ledges' boulders, pillars, lips, pools of light, markers. */
    private void features(Floor f) {
        int k = f.index;
        Random r = new Random(Dungeon.mix(seed, 30, k));
        openExits(f);
        f.unstuck = unstick(f);
        openWindows(f);
        // An opening can join the rim to a sunken place of a room that no way in reached before: again.
        f.unstuck += unstick(f);
        float w = walk(k);
        List<float[]> anchors = new ArrayList<float[]>(f.exitHeights);
        // Where the paths meet the rim: the top of this floor's path, the foot of the one from above.
        if (k + 1 < floors) {
            float a = f.pathStart;
            anchors.add(new float[] {MID + (float) Math.cos(a) * (RAMP_IN + RAMP_W / 2f), MID + (float) Math.sin(a) * (RAMP_IN + RAMP_W / 2f), w});
        }
        if (k > 0) {
            float a = floor[k - 1].pathStart + SPAN;
            anchors.add(new float[] {MID + (float) Math.cos(a) * (RAMP_IN + RAMP_W / 2f), MID + (float) Math.sin(a) * (RAMP_IN + RAMP_W / 2f), w});
        }
        // The start's tunnel: one square wide, low, straight in from the way out of the ring, ending near the edge.
        if (k == 0 && startSlot >= 0) {
            for (int[] e : f.exits) {
                if (e[4] != startSlot) continue;
                float h = f.exitHeights.get(f.exits.indexOf(e))[2];
                int x = e[0], y = e[1];
                List<Integer> tunnel = new ArrayList<Integer>();
                for (int step = 1; step < 12; step++) {
                    x += e[2];
                    y += e[3];
                    float px = x + 0.5f, py = y + 0.5f;
                    // To the edge itself, so its mouth opens straight onto the shaft (it stopped two squares short, and
                    // whatever stood on the rim there filled the first view).
                    if (floors > 1 && dist(px, py) <= radius(0, angle(px, py)) + 0.9f) break;
                    if (floors == 1 && dist(px, py) <= 6f) break;
                    int i = at(x, y);
                    if (f.what[i] != RIM || f.kind[i] != GROUND) break;
                    f.what[i] = TUNNEL;
                    for (int c = 0; c < 4; c++) {
                        f.fl[i * 4 + c] = h;
                        f.ce[i * 4 + c] = h + 1.8f;   // the top floor: no split above
                    }
                    for (int side = -1; side <= 1; side += 2) {
                        int sx = x + side * e[3], sy = y + side * e[2];
                        int j = at(sx, sy);
                        if (f.kind[j] == GROUND && f.what[j] == RIM) f.kind[j] = SOLID;
                    }
                    anchors.add(new float[] {px, py, h});
                    tunnel.add(i);
                }
                // Its mouth flares: the last two squares' roof rises towards the vault, and a lamp hangs in it.
                for (int m = 0; m < Math.min(2, tunnel.size()); m++) {
                    int i = tunnel.get(tunnel.size() - 1 - m);
                    for (int c = 0; c < 4; c++) f.ce[i * 4 + c] = h + (m == 0 ? 3.4f : 2.5f);
                    if (m == 0) f.mouthLamp = new float[] {i % PART + 0.5f, i / PART + 0.5f, h + 2.4f};
                }
                if (!tunnel.isEmpty()) {
                    int i = tunnel.get(tunnel.size() - 1);
                    f.mouth = new float[] {i % PART + 0.5f, i / PART + 0.5f, e[2], e[3]};
                }
                // The player stands in the ring piece, two squares back from the way out, facing it.
                int px = e[0] - 2 * e[2], py = e[1] - 2 * e[3];
                if (!Dungeon.standable(f.made.getTileOrNull(px, py))) {
                    px = e[0] - e[2];
                    py = e[1] - e[3];
                }
                if (!Dungeon.standable(f.made.getTileOrNull(px, py))) {
                    // The way out itself: always open, flat, at the height of the room behind it.
                    px = e[0];
                    py = e[1];
                }
                startX = px + 0.5f;
                startY = py + 0.5f;
                startBearing = e[2] == 1 ? 0f : e[2] == -1 ? 180f : e[3] == 1 ? 90f : 270f;
                startFloorTunnel = 1;
            }
        }
        // The rim's ground eased to the heights of the ways onto it and of the paths' ends.
        for (int y = C0; y < C1; y++) {
            for (int x = C0; x < C1; x++) {
                int i = at(x, y);
                if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
                for (int c = 0; c < 4; c++) {
                    float cx = x + (c & 1), cy = y + (c >> 1);
                    float keep = 1f, pull = 0f, pulls = 0f;
                    for (float[] a : anchors) {
                        float d = (float) Math.hypot(cx - a[0], cy - a[1]);
                        float near = 1f - smooth(d / 3.5f);
                        keep = Math.min(keep, 1f - near);
                        pull += near * a[2];
                        pulls += near;
                    }
                    float h = f.fl[i * 4 + c];
                    float base = k == floors - 1 && dist(cx, cy) < 8f ? h : w;
                    float target = pulls > 0f ? pull / pulls : base;
                    f.fl[i * 4 + c] = base + (h - base) * keep + (target - base) * (1f - keep);
                    if (f.covered[i]) f.ce[i * 4 + c] = Math.max(f.ce[i * 4 + c], f.fl[i * 4 + c] + 2.0f);
                    f.ce[i * 4 + c] = Math.min(f.ce[i * 4 + c], roofCap(k));
                }
            }
        }
        // A wall behind the lower part of the path from the floor above, so it hugs the shaft's side.
        if (k > 0) {
            for (int y = C0 + 1; y < C1 - 1; y++) {
                for (int x = C0 + 1; x < C1 - 1; x++) {
                    int i = at(x, y);
                    if (f.kind[i] != GROUND || f.what[i] != RIM || !pathWallAt(k, x, y)) continue;
                    f.kind[i] = SOLID;
                }
            }
        }
        // A lip along the whole inner side of the paths in this floor's band, top part and lower part alike: every
        // path square with a square inwards of it that is not the path, unless that square is ground about as high
        // as the path with more ground beyond it (a ledge two squares wide or more, walked onto, as at the foot). Higher
        // than a step (the game's is 0.35), but rough: its height changes from stretch to stretch. The head's flat
        // landing has it too (the next floor is open under it, over the lower part of its own path, so a step off it
        // fell two floors); the foot's flat end is left open onto the ledge it lands on.
        List<Integer> lipAt = new ArrayList<Integer>();
        // Where the shaft bites into a path's outer part (a hole inwards of a square on or past the path's middle line,
        // seed 1 at A's head), the hole is closed with ground and a lip on it: {hole, path square}.
        List<int[]> bites = new ArrayList<int[]>();
        for (int y = C0 + 1; y < C1 - 1; y++) {
            for (int x = C0 + 1; x < C1 - 1; x++) {
                int i = at(x, y);
                if (f.kind[i] != GROUND || (f.what[i] != PATH_ABOVE && f.what[i] != PATH_OWN)) continue;
                int owner = f.what[i] == PATH_ABOVE ? k - 1 : k;
                float px = x + 0.5f, py = y + 0.5f, d = dist(px, py);
                float u = wrap(angle(px, py) - floor[owner].pathStart);
                if (u > SPAN - 1.6f / RAMP_IN) continue;
                // Never on the path's middle line: where the shaft reaches into the path at its head (seed 9, A), a lip
                // there would stand across the way down; the lip goes on the path's inner part only.
                int[][] near = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                if (d > RAMP_IN + 1.0f) {
                    for (int[] n : near) {
                        float nx = x + n[0] + 0.5f, ny = y + n[1] + 0.5f;
                        if (dist(nx, ny) >= d - 0.05f || onPath(owner, nx, ny) >= 0) continue;
                        int j = at(x + n[0], y + n[1]);
                        if (inMiddle(x + n[0], y + n[1]) && f.kind[j] == HOLE) bites.add(new int[] {j, i});
                    }
                    continue;
                }
                boolean inner = false;
                for (int[] n : near) {
                    // Off the path inwards: nearer the middle and not on the same path (by where the path runs: its
                    // other part is another floor's in this floor's part).
                    float nx = x + n[0] + 0.5f, ny = y + n[1] + 0.5f;
                    if (dist(nx, ny) >= d - 0.05f || onPath(owner, nx, ny) >= 0) continue;
                    int j = at(x + n[0], y + n[1]);
                    float hp = average(f.fl, i);
                    if (f.kind[j] == SOLID) continue;
                    if (f.kind[j] == HOLE || average(f.fl, j) < hp - PitTests.STEP) {
                        inner = true;
                        continue;
                    }
                    if (average(f.fl, j) > hp + PitTests.STEP) continue;
                    // About level: a lip unless the ground goes on inwards for another square.
                    int j2 = at(x + 2 * n[0], y + 2 * n[1]);
                    if (!(f.kind[j2] == GROUND && Math.abs(average(f.fl, j2) - average(f.fl, j)) <= PitTests.STEP)) inner = true;
                }
                if (inner) lipAt.add(i);
            }
        }
        for (int i : lipAt) {
            int owner = f.what[i] == PATH_ABOVE ? k - 1 : k;
            float px = i % PART + 0.5f, py = i / PART + 0.5f;
            int segment = (int) Math.floor(wrap(angle(px, py) - floor[owner].pathStart) * RAMP_IN / 1.5f);
            float lip = LIP + 0.08f * ((Dungeon.mix(seed, 40 + owner, segment) >> 3) & 3);
            f.what[i] = LIP_SQUARE;
            for (int c = 0; c < 4; c++) f.fl[i * 4 + c] += lip;
            f.lips++;
        }
        for (int[] bite : bites) {
            int j = bite[0], i = bite[1];
            if (f.kind[j] != HOLE) continue;   // closed already, from another square beside it
            int owner = f.what[i] == PATH_ABOVE ? k - 1 : k;
            float px = j % PART + 0.5f, py = j / PART + 0.5f;
            int segment = (int) Math.floor(wrap(angle(px, py) - floor[owner].pathStart) * RAMP_IN / 1.5f);
            float lip = LIP + 0.08f * ((Dungeon.mix(seed, 40 + owner, segment) >> 3) & 3), ground = average(f.fl, i);
            f.kind[j] = GROUND;
            f.what[j] = LIP_SQUARE;
            for (int c = 0; c < 4; c++) f.fl[j * 4 + c] = ground + lip;
            f.lips++;
            f.bitesClosed++;
            // The floor below is now covered there: a roof under the split, as everywhere under this floor's ground
            // (so the split is open on both sides or neither).
            if (k + 1 < floors) {
                Floor below = floor[k + 1];
                below.covered[j] = true;
                if (below.kind[j] != SOLID) {
                    for (int c = 0; c < 4; c++) {
                        float h = walk(k + 1) + 2.6f;
                        if (below.kind[j] == GROUND) h = Math.max(h, below.fl[j * 4 + c] + 2.0f);
                        below.ce[j * 4 + c] = Math.min(h, roofCap(k + 1));
                    }
                }
            }
        }
        f.edgesTwoDown = edgesTwoDown(f);
        if (f.edgesTwoDown > 0) notes.add("floor " + Layout.name(k) + ": " + f.edgesTwoDown + " squares of path or landing beside a fall of two floors with no lip");
        rimLips(f);
        breakRim(f);
        markWays(f);
        // Pillars in the galleries and boulders along the edge, only where they leave the rim in one piece.
        List<Integer> candidates = new ArrayList<Integer>();
        for (int y = C0 + 2; y < C1 - 2; y++) for (int x = C0 + 2; x < C1 - 2; x++) candidates.add(at(x, y));
        java.util.Collections.shuffle(candidates, r);
        int wantPillars = 3 + r.nextInt(4), wantBoulders = 5 + r.nextInt(6);
        for (int i : candidates) {
            if (f.pillars >= wantPillars && f.boulders >= wantBoulders) break;
            if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
            int x = i % PART, y = i / PART;
            float px = x + 0.5f, py = y + 0.5f;
            if (nearAny(f, x, y, 2.5f) || nearPathEnd(k, px, py, 3.5f) || nearExit(f, px, py, 4f) || inExitView(f, px, py)) continue;
            float edge = floors > 1 && k + 1 < floors ? dist(px, py) - radius(k, angle(px, py)) : 99f;
            boolean pillar = f.pillars < wantPillars && f.covered[i] && edge > 2.5f && (k == 0 || floor[k - 1].kind[i] != HOLE);
            boolean boulder = !pillar && f.boulders < wantBoulders && edge > 0.2f && edge < 1.8f;
            if (!pillar && !boulder) continue;
            byte oldKind = f.kind[i], oldWhat = f.what[i];
            int before = rimPieces(f);
            if (pillar) f.kind[i] = SOLID;
            else f.what[i] = BOULDER;
            if (rimPieces(f) > before) {
                f.kind[i] = oldKind;
                f.what[i] = oldWhat;
                continue;
            }
            if (pillar) f.pillars++;
            else {
                // Boulders of every size: low and flat, tall, or tipped (one side well above the other), some with a
                // second stone beside them.
                int shape = r.nextInt(3);
                float lift = shape == 0 ? 0.55f + 0.2f * r.nextFloat() : shape == 1 ? 1.0f + 0.5f * r.nextFloat() : 0.7f + 0.3f * r.nextFloat();
                int high = r.nextInt(4);
                for (int c = 0; c < 4; c++) f.fl[i * 4 + c] += lift + (shape == 2 ? (c == high ? 0.45f : c == 3 - high ? -0.1f : 0.15f) : 0.12f * (r.nextFloat() - 0.5f));
                f.boulders++;
                if (r.nextInt(3) == 0) {
                    int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    int[] s = side[r.nextInt(4)];
                    int j = at(x + s[0], y + s[1]);
                    if (f.kind[j] == GROUND && f.what[j] == RIM && !nearAny(f, x + s[0], y + s[1], 2f)) {
                        int before2 = rimPieces(f);
                        f.what[j] = BOULDER;
                        if (rimPieces(f) > before2) f.what[j] = RIM;
                        else {
                            float lift2 = lift * (0.45f + 0.3f * r.nextFloat());
                            for (int c = 0; c < 4; c++) f.fl[j * 4 + c] += Math.max(0.5f, lift2) + 0.1f * (r.nextFloat() - 0.5f);
                            f.boulders++;
                        }
                    }
                }
            }
        }
        // Pools of light along the edge, and the bottom's bright basin. (The ways' ends have lamps of their own, on
        // their standing stones: see markWays.)
        if (k == floors - 1) {
            f.pools.add(new float[] {MID, MID, walk(k) - 0.9f});
        }
        {
            int want = 5 + r.nextInt(2) + (k == floors - 1 ? 1 : 0);
            for (int tries = 0; tries < 400 && f.pools.size() < want; tries++) {
                int x = C0 + 2 + r.nextInt(C1 - C0 - 4), y = C0 + 2 + r.nextInt(C1 - C0 - 4);
                int i = at(x, y);
                if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
                float px = x + 0.5f, py = y + 0.5f;
                float edge = k + 1 < floors ? dist(px, py) - radius(k, angle(px, py)) : dist(px, py) - 9.5f;
                if (edge < 0.8f || edge > 2.4f || nearAny(f, x, y, 2f) || f.mouth != null && inExitView(f, px, py)) continue;
                boolean apart = true;
                for (float[] p : f.pools) if (Math.hypot(p[0] - px, p[1] - py) < 7f) apart = false;
                if (!apart) continue;
                f.pools.add(new float[] {px, py, average(f.fl, i)});
            }
        }
    }

    /**
     * The game's markers on the rim: a few monsters and some loot. None near the start, no monster near a path (where
     * it would wait on a ledge three squares wide), a way in, or the place to rest; some monsters by the openings of
     * the rooms, where they are seen from across.
     */
    private void placeMarkers(Floor f) {
        int k = f.index;
        Random r = new Random(Dungeon.mix(seed, 31, k));
        int monsters = k == 0 ? 2 : 3, loot = 2;
        float sx = startFloorTunnel > 0 ? startX : floor[0].viewX, sy = startFloorTunnel > 0 ? startY : floor[0].viewY;
        if (k == floors - 1) {
            placeBoss(f, sx, sy);
            if (bossX >= 0) f.made.editorMarkers.add(new EditorMarker(GenInfo.Markers.boss, bossX, bossY));
        }
        for (int tries = 0; tries < 400 && (monsters > 0 || loot > 0); tries++) {
            int x, y;
            // Every other monster tried first in front of an opening, two or three squares out on the rim.
            if (monsters > 0 && tries % 2 == 0 && !f.windowAt.isEmpty()) {
                int[] wn = f.windowAt.get(r.nextInt(f.windowAt.size()));
                x = wn[0] + wn[2] * (2 + r.nextInt(2)) + (wn[3] != 0 ? r.nextInt(3) - 1 : 0);
                y = wn[1] + wn[3] * (2 + r.nextInt(2)) + (wn[2] != 0 ? r.nextInt(3) - 1 : 0);
            } else {
                x = C0 + 2 + r.nextInt(C1 - C0 - 4);
                y = C0 + 2 + r.nextInt(C1 - C0 - 4);
            }
            if (!inMiddle(x, y)) continue;
            int i = at(x, y);
            if (f.kind[i] != GROUND || f.what[i] != RIM || !flat(f.fl, i, 0.2f) || nearAny(f, x, y, 2f)) continue;
            if (k == 0 && Math.hypot(x + 0.5f - sx, y + 0.5f - sy) < 12f) continue;
            // The boss keeps the orb alone: no other monster within 6 squares of it, nothing on its ground.
            if (bossX >= 0 && k == floors - 1 && Math.hypot(x - bossX, y - bossY) < (monsters > 0 ? 6f : 2.5f)) continue;
            if (monsters > 0) {
                if (nearPathEnd(k, x + 0.5f, y + 0.5f, 7f) || nearExit(f, x + 0.5f, y + 0.5f, 4f) || nearPath(f, x, y, 4)) continue;
                if (Math.hypot(x + 0.5f - f.viewX, y + 0.5f - f.viewY) < 7f) continue;
                f.made.editorMarkers.add(new EditorMarker(GenInfo.Markers.monster, x, y));
                monsters--;
            } else {
                f.made.editorMarkers.add(new EditorMarker(GenInfo.Markers.loot, x, y));
                loot--;
            }
        }
    }

    /**
     * The goal, on the bottom floor: the square for the game's boss marker, which gives the orb (the game's QuestItem)
     * and a boss from the game's BOSS list beside it (Level.addEntitiesFromMarkers). Plain rim with level ground all
     * round it (room for the boss to stand and fight), a roof well above it, beyond the fires and crystals round the
     * middle (they are placed after, and keep off it), away from the foot of the way down from above (where the
     * player comes in), the ways in and the paths, and as far round the rim from that foot as it can be, so the walk
     * to it crosses the bottom floor. With one floor, also far from the start. The same seed gives the same square.
     */
    private void placeBoss(Floor f, float sx, float sy) {
        int k = f.index;
        float foot = k > 0 ? floor[k - 1].pathStart + SPAN : angle(sx, sy);
        for (int pass = 0; pass < 2 && bossX < 0; pass++) {
            // The second pass, if the first finds nothing, asks less: a level square of its own, a wider band of radius.
            boolean strict = pass == 0;
            float best = Float.MAX_VALUE;
            for (int y = C0 + 2; y < C1 - 2; y++) {
                for (int x = C0 + 2; x < C1 - 2; x++) {
                    int i = at(x, y);
                    if (f.kind[i] != GROUND || f.what[i] != RIM || !flat(f.fl, i, 0.2f)) continue;
                    float px = x + 0.5f, py = y + 0.5f, d = dist(px, py);
                    if (d < (strict ? 9.3f : 8.9f) || d > (strict ? 14.5f : 16f)) continue;
                    boolean room = true;
                    for (int c = 0; c < 4; c++) if (f.ce[i * 4 + c] - f.fl[i * 4 + c] < 1.5f) room = false;
                    for (int oy = -1; oy <= 1 && room && strict; oy++) {
                        for (int ox = -1; ox <= 1; ox++) {
                            int j = at(x + ox, y + oy);
                            if (f.kind[j] != GROUND || f.what[j] != RIM || !flat(f.fl, j, 0.3f) || Math.abs(average(f.fl, j) - average(f.fl, i)) > 0.3f) room = false;
                        }
                    }
                    if (!room) continue;
                    if (nearPathEnd(k, px, py, strict ? 10f : 8f) || nearExit(f, px, py, 4f) || nearPath(f, x, y, strict ? 3 : 2) || nearAny(f, x, y, 2.5f)) continue;
                    if (k == 0 && Math.hypot(px - sx, py - sy) < 14f) continue;
                    if (f.viewX >= 0 && Math.hypot(px - f.viewX, py - f.viewY) < 4f) continue;
                    float off = Math.abs(wrap(angle(px, py) - foot - 3.1415927f));
                    off = Math.min(off, 6.2831855f - off);
                    float score = off + 0.15f * Math.abs(d - 11f);
                    if (score < best) {
                        best = score;
                        bossX = x;
                        bossY = y;
                    }
                }
            }
            if (bossX >= 0 && !strict) notes.add("floor " + Layout.name(k) + ": the orb's place had to ask less (no level ground all round it)");
        }
        if (bossX < 0) notes.add("floor " + Layout.name(k) + ": NO place for the orb and its boss");
    }

    /**
     * The way out, on the top floor near the start: a square of the ring's rock, beside a square the player walks to
     * from the start, made the game's exit door (ExitTile, the door it has in its first level's wall). Using it does
     * what the game's exit does: with the orb in the pack the game is won (GameApplication.ShowGameOverScreen, which
     * goes to the game's ending), without it the game's message that the door is stuck. It is a game class, saved
     * and loaded with the level like any square. The door is a square of rock with one open side (so the door is
     * drawn once), as near the start as can be, behind the player as they start (they look out at the shaft) and in
     * a room about a square high, where the door's picture fills the wall once. A warm lamp hangs before it. Made
     * after the game's painters have chosen the walls' textures, which would paint it over.
     */
    private void placeExit(Floor f, Level w, int ox, int oy) {
        if (startX <= 0) return;
        Goal g = new Goal();
        int cleared = g.placeDoor(w, 0, ox, oy, PART, PART, startX, startY, startBearing, 14, (x, y) -> inMiddle(x, y));
        if (cleared < 0) {
            notes.add("NO square near the start for the way out");
            return;
        }
        exitX = g.exitX;
        exitY = g.exitY;
        exitStandX = g.standX;
        exitStandY = g.standY;
        exitBearing = g.exitBearing;
        if (cleared > 0) notes.add("the way out: " + cleared + " solid things (and what was on them) taken from before the door");
    }

    /** The goal as numbers, for the Layout. */
    Goal goal() {
        Goal g = new Goal();
        g.orbFloor = floors - 1;
        g.orbX = bossX;
        g.orbY = bossY;
        g.exitX = exitX;
        g.exitY = exitY;
        g.standX = exitStandX;
        g.standY = exitStandY;
        g.exitBearing = exitBearing;
        g.fromX = startX;
        g.fromY = startY;
        g.depths = new int[floors];
        for (int k = 0; k < floors; k++) g.depths[k] = floor[k].dungeonLevel;
        return g;
    }

    /**
     * A lip along the rim's edge wherever a fall off it would go past the next floor down: the next floor is open
     * there too, over the lower part of its own path, which comes round under this floor's way down and the rim
     * before it. So a step off the rim there, or off the head of the way down, falls at most one floor: the lip stops
     * it. Plain rim only, on its edge (a square beside the shaft), and only where the rim stays in one piece.
     */
    private void rimLips(Floor f) {
        int k = f.index;
        if (k + 2 >= floors) return;   // from the floor above the bottom a fall ends on the bottom
        Floor below = floor[k + 1];
        int[][] near = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        List<Integer> put = new ArrayList<Integer>();
        for (int y = C0 + 1; y < C1 - 1; y++) {
            for (int x = C0 + 1; x < C1 - 1; x++) {
                int i = at(x, y);
                if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
                // Not on a way's own line (a square of rim whose middle is on this floor's way down or the foot of the
                // way from above): a lip there would stand across the way (seed 9, A's head).
                if (onPath(k, x + 0.5f, y + 0.5f) >= 0f || onPath(k - 1, x + 0.5f, y + 0.5f) >= 0f) continue;
                for (int[] n : near) {
                    int j = at(x + n[0], y + n[1]);
                    if (f.kind[j] == HOLE && below.kind[j] == HOLE) {
                        put.add(i);
                        break;
                    }
                }
            }
        }
        int before = rimPieces(f);
        for (int i : put) {
            f.what[i] = LIP_SQUARE;
            if (rimPieces(f) > before) f.what[i] = RIM;   // it would cut the rim
        }
        for (int i : put) {
            if (f.what[i] != LIP_SQUARE) continue;
            float px = i % PART + 0.5f, py = i / PART + 0.5f;
            int segment = (int) Math.floor(angle(px, py) * MID / 1.5f);
            float lip = LIP + 0.08f * ((Dungeon.mix(seed, 60 + k, segment) >> 3) & 3);
            for (int c = 0; c < 4; c++) f.fl[i * 4 + c] += lip;
            f.lips++;
            f.rimLips++;
        }
    }

    /**
     * How many squares of a path or its landings (the foot's flat end left out: it is open onto its ledge) lie beside
     * a square open through this floor and the next, with no lip between: a step off there falls two floors. Found
     * from the squares alone; the building notes any.
     */
    private int edgesTwoDown(Floor f) {
        int k = f.index, count = 0;
        if (k + 2 >= floors) return 0;   // from the floor above the bottom a fall ends on the bottom
        Floor below = floor[k + 1];
        int[][] near = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = C0 + 1; y < C1 - 1; y++) {
            for (int x = C0 + 1; x < C1 - 1; x++) {
                int i = at(x, y);
                if (f.kind[i] != GROUND || (f.what[i] != PATH_ABOVE && f.what[i] != PATH_OWN)) continue;
                int owner = f.what[i] == PATH_ABOVE ? k - 1 : k;
                if (wrap(angle(x + 0.5f, y + 0.5f) - floor[owner].pathStart) > SPAN - 1.6f / RAMP_IN) continue;
                for (int[] n : near) {
                    int j = at(x + n[0], y + n[1]);
                    if (f.kind[j] == HOLE && below.kind[j] == HOLE) {
                        count++;
                        break;
                    }
                }
            }
        }
        return count;
    }
    /** Whether a square of a path (or its lip) lies within reach squares (each way) of a square. */
    private boolean nearPath(Floor f, int x, int y, int reach) {
        for (int dy = -reach; dy <= reach; dy++) {
            for (int dx = -reach; dx <= reach; dx++) {
                if (!inMiddle(x + dx, y + dy)) continue;
                byte w = f.what[at(x + dx, y + dy)];
                if (w == PATH_ABOVE || w == PATH_OWN || w == LIP_SQUARE) return true;
            }
        }
        return false;
    }

    /**
     * The marks of the ways between floors, used for nothing else: a pair of standing stones either side of the head
     * of this floor's way down and of the foot of the way from above, each with a lamp on it, cold blue-white for a way
     * down, green for a way up; and a trail of the path's stone laid across the rim from the foot of the way in to the
     * head of the way on.
     */
    private void markWays(Floor f) {
        int k = f.index;
        float mid = RAMP_IN + RAMP_W / 2f;
        List<float[]> ends = new ArrayList<float[]>();   // angle just off the path's end, 1 down / 0 up
        if (k + 1 < floors) ends.add(new float[] {f.pathStart + 0.25f / mid, 1f});
        if (k > 0) ends.add(new float[] {floor[k - 1].pathStart + SPAN - 0.25f / mid, 0f});
        for (float[] e : ends) {
            // One post an end (each fire bowl is a fire that throws sparks, drawn from every floor that sees it):
            // at the wall side if it can stand there, else at the shaft's edge.
            for (float rad : new float[] {RAMP_OUT + 0.8f, RAMP_IN - 0.8f}) {
                if (postAt(f, e)) break;
                int x = (int) Math.floor(MID + Math.cos(e[0]) * rad), y = (int) Math.floor(MID + Math.sin(e[0]) * rad);
                if (!inMiddle(x, y) || boundary(x, y)) continue;
                int i = at(x, y);
                if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
                int before = rimPieces(f);
                f.what[i] = MARKER;
                if (rimPieces(f) > before) {
                    f.what[i] = RIM;
                    continue;
                }
                // A tall post, higher than anything else on the rim, with a fire bowl (the way down) or a crystal (the
                // way up) on its top; under a roof, as tall as the roof leaves room for.
                float ground = average(f.fl, i), top = ground + POST;
                if (f.covered[i]) {
                    top = Math.max(ground + 1.25f, Math.min(top, roofCap(k) - 1.3f));
                    for (int c = 0; c < 4; c++) f.ce[i * 4 + c] = Math.max(f.ce[i * 4 + c], Math.min(roofCap(k), top + 1.3f));
                }
                for (int c = 0; c < 4; c++) f.fl[i * 4 + c] = top;
                f.postLights.add(new float[] {x + 0.5f, y + 0.5f, top + 0.9f, e[1], top, e[0]});
                f.posts++;
            }
        }
        // The trail: from the foot of the way from above, round the rim the shorter way, to the head of the way down.
        if (k > 0 && k + 1 < floors && !f.rimBroken) {
            float from = floor[k - 1].pathStart + SPAN;
            float[] way = shorterWay(k);
            float span = way[0], dir = way[1];
            for (float t = 0f; t <= span; t += 0.4f / (RAMP_OUT + 1f)) {
                float a = from + dir * t;
                // At each angle, the rim's square nearest the path's middle line that is plain rim.
                for (float rad = mid; rad < 17f; rad += 0.5f) {
                    for (float side = -0.5f; side <= 0.5f; side += 1f) {
                        int x = (int) Math.floor(MID + Math.cos(a) * (rad + side)), y = (int) Math.floor(MID + Math.sin(a) * (rad + side));
                        if (!inMiddle(x, y)) continue;
                        int i = at(x, y);
                        if (f.kind[i] == GROUND && f.what[i] == RIM && !f.trail[i]) {
                            f.trail[i] = true;
                            f.trailSquares++;
                        }
                    }
                    int x = (int) Math.floor(MID + Math.cos(a) * rad), y = (int) Math.floor(MID + Math.sin(a) * rad);
                    if (inMiddle(x, y) && f.trail[at(x, y)]) break;
                }
            }
        }
    }

    /**
     * On every other floor between the top and the bottom, the rim broken between where the way from above comes in
     * and the next way down: a buttress of rock from the shaft's edge to the middle's outer wall, two squares thick,
     * half way round the shorter way, so the way on runs through the ring's rooms (or the long way round). Only where
     * every part of the rim it leaves still has a way in from the ring.
     */
    private void breakRim(Floor f) {
        int k = f.index;
        if (k == 0 || k + 1 >= floors || k % 2 == 0) return;
        float from = floor[k - 1].pathStart + SPAN;
        float[] way = shorterWay(k);
        float span = way[0], dir = way[1];
        if (span < 0.9f) return;   // too close: no room for a buttress clear of both ends
        for (float shift : new float[] {0f, 0.15f, -0.15f, 0.3f, -0.3f}) {
            float a = from + dir * span * (0.5f + shift);
            List<Integer> put = new ArrayList<Integer>();
            for (float rad = 7f; rad < 25f; rad += 0.3f) {
                for (float side = -0.9f; side <= 0.9f; side += 0.45f) {
                    float px = MID + (float) Math.cos(a) * rad - (float) Math.sin(a) * side, py = MID + (float) Math.sin(a) * rad + (float) Math.cos(a) * side;
                    int x = (int) Math.floor(px), y = (int) Math.floor(py);
                    if (!inMiddle(x, y) || boundary(x, y)) continue;
                    int i = at(x, y);
                    // Under the floor above's rim only: rock under the open shaft would show from above as a hole in it.
                    if (f.kind[i] != GROUND || f.what[i] != RIM || !f.covered[i] || put.contains(i) || nearExitSquare(f, x, y, 3)) continue;
                    put.add(i);
                }
            }
            if (put.isEmpty()) continue;
            for (int i : put) f.kind[i] = SOLID;
            if (rimWithoutWayIn(f) == 0 && rimPieces(f) > 1) {
                f.rimBroken = true;
                return;
            }
            for (int i : put) f.kind[i] = GROUND;
        }
    }

    /**
     * The shorter way round floor k's rim from where the way from above comes down to where the way down starts: how
     * far (an angle, at most half way round) and which way (1 with the angles rising, -1 against).
     */
    private float[] shorterWay(int k) {
        float span = wrap(floor[k].pathStart - (floor[k - 1].pathStart + SPAN));
        return span > 3.1415927f ? new float[] {6.2831855f - span, -1f} : new float[] {span, 1f};
    }

    /** Whether a post already marks the way's end at this angle. */
    private static boolean postAt(Floor f, float[] end) {
        for (float[] q : f.postLights) if (q.length > 5 && q[5] == end[0]) return true;
        return false;
    }

    /** Whether a way in's square is within r squares (along both axes) of a square. */
    private static boolean nearExitSquare(Floor f, int x, int y, int r) {
        for (int[] e : f.exits) if (Math.abs(e[0] - x) <= r && Math.abs(e[1] - y) <= r) return true;
        return false;
    }

    /** How many squares of the rim no way in from the ring reaches, walking square to square (heights aside). */
    private int rimWithoutWayIn(Floor f) {
        boolean[] seen = new boolean[PART * PART];
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        for (int[] e : f.exits) {
            int i = at(e[0], e[1]);
            if (!seen[i]) {
                seen[i] = true;
                todo.add(i);
            }
        }
        flood(seen, todo, (c, j) -> walkable(f, j));
        int left = 0;
        for (int y = C0; y < C1; y++) for (int x = C0; x < C1; x++) if (walkable(f, at(x, y)) && !seen[at(x, y)]) left++;
        return left;
    }

    /**
     * A place to rest on each floor, where the view is: a fire beside it, and no monster near (see placeMarkers). (A
     * parapet on the edge in front, a little over a step high, stood as a block across the view at the eye's height:
     * left out.)
     */
    private void restPoint(Floor f) {
        if (f.viewX < 0) return;
        int k = f.index;
        int vx = (int) f.viewX, vy = (int) f.viewY;
        float d = dist(f.viewX, f.viewY);
        float ux = (MID - f.viewX) / d, uy = (MID - f.viewY) / d;
        // The fire: a step or two to one side, or a little behind, on plain rim.
        float[][] offsets = {{1.6f, 0.5f}, {-1.6f, 0.5f}, {2.4f, 0.5f}, {-2.4f, 0.5f}, {1.2f, 1.5f}, {-1.2f, 1.5f}, {2.2f, 1.5f},
                {-2.2f, 1.5f}, {0f, 1.8f}, {3.2f, 1f}, {-3.2f, 1f}, {1.5f, 2.6f}, {-1.5f, 2.6f}};
        for (float[] o : offsets) {
            float side = o[0], behind = o[1];
            int x = (int) Math.floor(f.viewX - uy * side - ux * behind), y = (int) Math.floor(f.viewY + ux * side - uy * behind);
            if (!inMiddle(x, y)) continue;
            int i = at(x, y);
            if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
            f.what[i] = REST_FIRE;
            f.restPool = new float[] {x + 0.5f, y + 0.5f, average(f.fl, i)};
            f.pools.add(f.restPool);
            f.restFire = true;
            break;
        }
        if (!f.restFire) notes.add("floor " + Layout.name(k) + ": no room for a fire at the place to rest");
    }

    static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    static float average(float[] corners, int i) {
        return (corners[i * 4] + corners[i * 4 + 1] + corners[i * 4 + 2] + corners[i * 4 + 3]) / 4f;
    }

    static boolean flat(float[] corners, int i, float within) {
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int c = 0; c < 4; c++) {
            lo = Math.min(lo, corners[i * 4 + c]);
            hi = Math.max(hi, corners[i * 4 + c]);
        }
        return hi - lo <= within;
    }

    /** Whether a place is near either end of this floor's path down, or the bottom of the path from the floor above,
     *  where a body steps off a path onto the rim and nothing should stand in the way. */
    private boolean nearPathEnd(int k, float px, float py, float reach) {
        float rm = RAMP_IN + RAMP_W * 0.5f;
        List<Float> ends = new ArrayList<Float>();
        if (k + 1 < floors) {
            ends.add(floor[k].pathStart);
            ends.add(floor[k].pathStart + SPAN);
        }
        if (k > 0) ends.add(floor[k - 1].pathStart + SPAN);
        for (float a : ends) {
            if (Math.hypot(MID + Math.cos(a) * rm - px, MID + Math.sin(a) * rm - py) < reach) return true;
        }
        return false;
    }

    /** Whether a place is within reach of a way in from the ring. */
    static boolean nearExit(Floor f, float px, float py, float reach) {
        for (int[] e : f.exits) if (Math.hypot(e[0] + 0.5f - px, e[1] + 0.5f - py) < reach) return true;
        return false;
    }

    /** Whether a place stands between a way in from the ring and the shaft, within a square and a half of that line. */
    static boolean inExitView(Floor f, float px, float py) {
        for (int[] e : f.exits) {
            float ax = e[0] + 0.5f, ay = e[1] + 0.5f, dx = MID - ax, dy = MID - ay;
            float len2 = dx * dx + dy * dy;
            float t = Math.max(0f, Math.min(1f, ((px - ax) * dx + (py - ay) * dy) / len2));
            if (t < 0.75f && Math.hypot(ax + dx * t - px, ay + dy * t - py) < 1.5f) return true;
        }
        // The rooms' openings, seen from across the shaft.
        for (int[] wn : f.windowAt) {
            float ax = wn[0] + 0.5f, ay = wn[1] + 0.5f, dx = MID - ax, dy = MID - ay, len2 = dx * dx + dy * dy;
            float t = Math.max(0f, Math.min(1f, ((px - ax) * dx + (py - ay) * dy) / len2));
            if (Math.hypot(ax + dx * t - px, ay + dy * t - py) < 1.5f + wn[4]) return true;
        }
        // The first view: out of the start tunnel's mouth, straight on and towards the middle.
        if (f.mouth != null) {
            float ax = f.mouth[0], ay = f.mouth[1];
            float[][] ends = {{ax + f.mouth[2] * 30f, ay + f.mouth[3] * 30f}, {MID, MID}};
            for (float[] b : ends) {
                float dx = b[0] - ax, dy = b[1] - ay, len2 = dx * dx + dy * dy;
                float t = Math.max(0f, Math.min(1f, ((px - ax) * dx + (py - ay) * dy) / len2));
                if (Math.hypot(ax + dx * t - px, ay + dy * t - py) < 2f) return true;
            }
        }
        return false;
    }

    /** Whether a square is within reach of a way onto the rim, a path, the start's tunnel or another feature. */
    private boolean nearAny(Floor f, int x, int y, float reach) {
        int n = (int) Math.ceil(reach);
        for (int dy = -n; dy <= n; dy++) {
            for (int dx = -n; dx <= n; dx++) {
                if (dx * dx + dy * dy > reach * reach) continue;
                int xx = x + dx, yy = y + dy;
                if (!inMiddle(xx, yy)) continue;
                byte w = f.what[at(xx, yy)];
                if (w == PATH_ABOVE || w == PATH_OWN || w == TUNNEL || w == EXIT || w == LIP_SQUARE || w == OPENING || w == MARKER) return true;
            }
        }
        for (float[] p : f.pools) if (Math.hypot(p[0] - (x + 0.5f), p[1] - (y + 0.5f)) < reach + 0.5f) return true;
        return false;
    }

    /** How many pieces floor f's rim ground (not boulders) is in, walking square to square (with the paths). */
    private int rimPieces(Floor f) {
        boolean[] seen = new boolean[PART * PART];
        int pieces = 0;
        ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
        for (int y = C0; y < C1; y++) {
            for (int x = C0; x < C1; x++) {
                int start = at(x, y);
                if (seen[start] || !walkable(f, start)) continue;
                pieces++;
                seen[start] = true;
                todo.add(start);
                flood(seen, todo, (c, j) -> walkable(f, j));
            }
        }
        return pieces;
    }

    /** Whether a move from one square of a floor's part to its neighbour is allowed (squares numbered by at). */
    interface Move {
        boolean ok(int from, int to);
    }

    /**
     * Breadth-first from the squares waiting in todo (already marked in seen), square to square the four ways inside
     * the part, wherever move allows: every square reached is marked.
     */
    static void flood(boolean[] seen, ArrayDeque<Integer> todo, Move move) {
        while (!todo.isEmpty()) {
            int c = todo.poll(), cx = c % PART, cy = c / PART;
            for (int d = 0; d < 4; d++) {
                int x = cx + (d == 0 ? 1 : d == 1 ? -1 : 0), y = cy + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (x < 0 || y < 0 || x >= PART || y >= PART) continue;
                int j = at(x, y);
                if (seen[j] || !move.ok(c, j)) continue;
                seen[j] = true;
                todo.add(j);
            }
        }
    }

    /** A place on the rim to look from: by the edge, facing across to where this floor's path starts. */
    private void chooseView(Floor f) {
        int k = f.index;
        float facing = k + 1 < floors ? f.pathStart : 0f;
        // Each place by the edge is marked down for what would spoil the view (rock between it and the shaft, a roof
        // over it, a path, a fire or the path from above beside it) and for how far round it is from facing the
        // path's start across the shaft; the best is taken.
        float best = Float.MAX_VALUE;
        for (int y = C0 + 1; y < C1 - 1; y++) {
            for (int x = C0 + 1; x < C1 - 1; x++) {
                int i = at(x, y);
                if (f.kind[i] != GROUND || f.what[i] != RIM) continue;
                float px = x + 0.5f, py = y + 0.5f;
                float edge = floors > 1 && k + 1 < floors ? dist(px, py) - radius(k, angle(px, py)) : dist(px, py) - 9f;
                if (edge < 0.6f || edge > 3.5f) continue;
                float score = Math.abs(wrap(angle(px, py) - facing - 3.1415927f));
                score = Math.min(score, 6.2831855f - score);
                if (!flat(f.fl, i, 0.3f)) score += 0.5f;
                if (edge > 1.6f) score += 0.5f;
                if (nearAny(f, x, y, 2.5f)) score += 1f;
                if (k > 0 && f.covered[i]) score += 2f;
                if (k > 0 && nearAny(floor[k - 1], x, y, 3f)) score += 1f;
                for (float[] q : f.pools) if (Math.hypot(q[0] - px, q[1] - py) < 3f) score += 1f;
                // Across the picture, not only its middle: three lines out from the eye, a third of a right angle apart.
                float d = dist(px, py), ux = (MID - px) / d, uy = (MID - py) / d;
                for (float turn = -0.35f; turn <= 0.36f; turn += 0.35f) {
                    float cx = ux * (float) Math.cos(turn) - uy * (float) Math.sin(turn), cy = uy * (float) Math.cos(turn) + ux * (float) Math.sin(turn);
                    for (float step = 0.5f; step <= 4f; step += 0.5f) {
                        int sx = (int) Math.floor(px + cx * step), sy = (int) Math.floor(py + cy * step);
                        if (!inMiddle(sx, sy)) break;
                        int j = at(sx, sy);
                        if (f.kind[j] == SOLID || (f.kind[j] == GROUND && f.fl[j * 4] > f.fl[i * 4] + 0.6f)) score += turn == 0f ? 5f : 3f;
                    }
                }
                // Rock or a boulder right beside the eye fills the picture whichever way it looks.
                for (int oy = -1; oy <= 1; oy++) {
                    for (int ox = -1; ox <= 1; ox++) {
                        int j = at(x + ox, y + oy);
                        if (f.kind[j] == SOLID || (f.kind[j] == GROUND && f.fl[j * 4] > f.fl[i * 4] + 0.6f)) score += 2f;
                    }
                }
                if (score < best) {
                    best = score;
                    f.viewX = px;
                    f.viewY = py;
                    f.viewBearing = (float) Math.toDegrees(Math.atan2(MID - py, MID - px));
                }
            }
        }
    }

    /**
     * Squares of the rim no walk reaches (a shelf of the rim's noise too high to step up to, shut in by boulders,
     * pillars, lips or a pool's fire) made boulders, so every square of the rim that looks walkable is reached. The
     * floor's tiles as they will be made, walked from the ways onto the rim as the game's step allows (the same
     * measure as /pitcheck: three places along each edge, diagonal walls), up or down a step at most, so a square
     * reached only by a drop is filled too. Returns how many squares were filled.
     */
    private int fillPockets(Floor f) {
        int k = f.index, n = PART * PART, filled = 0;
        Level m = f.made;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        com.badlogic.gdx.math.Vector3 zero = new com.badlogic.gdx.math.Vector3();
        boolean[] blocked = new boolean[n];
        for (float[] p : f.pools) blocked[at((int) p[0], (int) p[1])] = true;
        for (int pass = 0; pass < 4; pass++) {
            for (int y = C0; y < C1; y++) for (int x = C0; x < C1; x++) m.setTile(x, y, middleTile(k, x, y));
            boolean[] reach = new boolean[n];
            ArrayDeque<Integer> todo = new ArrayDeque<Integer>();
            for (int[] e : f.exits) {
                int i = at(e[0], e[1]);
                if (!PitTests.stand(m.getTileOrNull(e[0], e[1])) || reach[i]) continue;
                reach[i] = true;
                todo.add(i);
            }
            // Not over a lip: a shelf of the rim reached only along a path's lip is one a step's measure may just allow
            // here and the tile checks not (seed 4 A, by a lip at a corner), so it is filled. A step up or down, no
            // more: a square reached only by a drop is one a body can't walk back from.
            flood(reach, todo, (c, j) -> !blocked[j] && f.what[j] != LIP_SQUARE && PitTests.stand(m.getTileOrNull(j % PART, j / PART))
                    && Math.abs(ringRise(m, c % PART, c / PART, j % PART, j / PART, zero)) <= PitTests.STEP);
            int reached = 0;
            for (int y = C0; y < C1; y++) for (int x = C0; x < C1; x++) if (reach[at(x, y)]) reached++;
            if (reached < 100) {
                notes.add(Layout.name(k) + ": the rim was not walked from its ways in (" + reached + " squares), so no squares were filled");
                break;
            }
            int now = 0;
            for (int y = C0; y < C1; y++) {
                for (int x = C0; x < C1; x++) {
                    int i = at(x, y);
                    if (reach[i] || blocked[i] || f.kind[i] != GROUND || f.what[i] != RIM) continue;
                    f.what[i] = BOULDER;
                    for (int c = 0; c < 4; c++) f.fl[i * 4 + c] += 0.6f;
                    now++;
                }
            }
            filled += now;
            if (now == 0) break;
        }
        return filled;
    }

    private static boolean walkable(Floor f, int i) {
        return f.kind[i] == GROUND && f.what[i] != BOULDER && f.what[i] != LIP_SQUARE && f.what[i] != REST_FIRE && f.what[i] != OPENING;
    }

    // ------------------------------------------------------------------------------------------------ tiles

    /** Floor k's tile at a local square of the middle, from the description of the whole column there. */
    Tile middleTile(int k, int x, int y) {
        int i = at(x, y);
        Floor f = floor[k];
        // Walls beside a path are of the path's own floor in both floors' parts, so its sides do not change stone
        // where the bands meet half way down it, only at its foot.
        Band b = f.band;
        for (int o = Math.max(0, k - 1); o <= k && o + 1 < floors; o++) {
            for (int n = 0; n < 9; n++) {
                if (onPath(o, x - 1 + n % 3 + 0.5f, y - 1 + n / 3 + 0.5f) >= 0) {
                    b = floor[o].band;
                    break;
                }
            }
        }
        if (f.kind[i] == SOLID) {
            Tile t = Tile.NewSolidTile();
            t.wallTex = ((x * 7 + y * 13) & 3) == 0 ? b.wall2 : b.wall;
            t.wallTexAtlas = b.atlasWall;
            return t;
        }
        int j = k;
        while (j + 1 < floors && floor[j].kind[i] == HOLE) j++;
        int u = k;
        while (u > 0 && floor[u - 1].kind[i] == HOLE) u--;
        Floor ground = floor[j], roof = floor[u];
        float low = k >= floors - 1 ? -1e9f : split[k] - CLAMP, high = k <= 0 ? 1e9f : split[k - 1] + CLAMP;
        float[] fl = new float[4], ce = new float[4];
        for (int c = 0; c < 4; c++) {
            fl[c] = Math.max(low, ground.fl[i * 4 + c]);
            ce[c] = Math.min(high, roof.ce[i * 4 + c]);
        }
        Tile t = new Tile();
        setCorners(t, fl, ce);
        int pick = (int) ((Dungeon.mix(seed, 70 + j, i) >> 5) & 0x7fffffff);
        byte what = ground.what[i];
        Band gb = ground.band;
        if (what == PATH_ABOVE || what == PATH_OWN || what == LIP_SQUARE) {
            // The path's own stone all the way down, its lip too (a lip on the lower part belongs to the path above).
            boolean lower = what == PATH_ABOVE || what == LIP_SQUARE && j > 0 && onPath(j - 1, x + 0.5f, y + 0.5f) >= 0 && !pathUpper(j - 1, x, y);
            Band pb = lower ? floor[j - 1].band : gb;
            t.floorTex = pb.path;
            t.floorTexAtlas = pb.atlasPath;
            // A stair's treads are of its own stone, the band's dressed wall, so a stair reads apart from a slope.
            if (what != LIP_SQUARE && floor[lower ? j - 1 : j].stair) {
                t.floorTex = pb.wall2;
                t.floorTexAtlas = pb.atlasWall;
            }
        } else if (what == BOULDER || what == MARKER) {
            t.floorTex = what == BOULDER && pick % 3 == 0 ? gb.wall2 : gb.wall;
            t.floorTexAtlas = gb.atlasWall;
        } else if (ground.trail[i]) {
            t.floorTex = gb.path;
            t.floorTexAtlas = gb.atlasPath;
        } else {
            t.floorTex = gb.floors[pick % gb.floors.length];
            t.floorTexAtlas = gb.atlasFloor;
        }
        t.ceilTex = roof.band.ceil;
        t.ceilTexAtlas = roof.band.atlasCeil;
        t.wallTex = ((x * 7 + y * 13) & 3) == 0 ? b.wall2 : b.wall;
        t.wallTexAtlas = b.atlasWall;
        t.wallBottomTex = t.wallTex;
        t.wallBottomTexAtlas = b.atlasWall;
        return t;
    }

    // ------------------------------------------------------------------------------------------------ finishing

    /** Which floor's band a height is in. */
    int bandOf(float z) {
        for (int k = 0; k + 1 < floors; k++) if (z >= split[k]) return k;
        return floors - 1;
    }

    /**
     * The light of the shaft in floor f's part: a wide dim wash from the shaft's middle at the rim's height and half
     * way up to the floor above, in the band's colour, so the shaft's wall is seen all round and floors down; torches
     * on the rock along every path in this band (each path's own part and the lower part of the one from above),
     * and one either side of every way in from the ring; and over the top floor, a light under the vault.
     */
    private void lightShaft(Floor f, Level made) {
        int k = f.index;
        Band b = f.band;
        if (k + 1 < floors || floors == 1) {
            made.entities.add(new Light(MID, MID, walk(k) + 2.0f, tint(b.light, SHAFT_GLOW), SHAFT_REACH, false, false));
        }
        if (k > 0) {
            Color c = tint(b.light, SHAFT_GLOW * 0.5f).add(tint(floor[k - 1].band.light, SHAFT_GLOW * 0.4f));
            c.a = 1f;
            made.entities.add(new Light(MID, MID, walk(k) + 4.0f, c, SHAFT_REACH, false, false));
        } else {
            made.entities.add(new Light(MID, MID, walk(0) + 7.5f, tint(b.light, SHAFT_GLOW), SHAFT_REACH - 4f, false, false));
        }
        // Torches along the paths: on the rock at the path's outer side, every few squares, in whichever band they are.
        for (int j = Math.max(0, k - 1); j <= k && j + 1 < floors; j++) {
            Random r = new Random(Dungeon.mix(seed, 32, j));
            float step = 3.4f / RAMP_OUT;
            for (float u = 0.6f / RAMP_OUT + r.nextFloat() * step * 0.5f; u < SPAN - 0.3f / RAMP_OUT; u += step * (0.8f + 0.4f * r.nextFloat())) {
                float a = floor[j].pathStart + u;
                float h = pathHeight(j, u) + 1.35f;
                if (bandOf(h - 0.5f) != k) continue;
                float out = outer(u);
                float x = MID + (float) Math.cos(a) * (out - 0.12f), y = MID + (float) Math.sin(a) * (out - 0.12f);
                // Only on rock: the square behind is rock, or ground standing as high as the torch.
                int bx = (int) Math.floor(MID + Math.cos(a) * (out + 0.45f)), by = (int) Math.floor(MID + Math.sin(a) * (out + 0.45f));
                int bi = at(bx, by);
                boolean rock = f.kind[bi] == SOLID || (f.kind[bi] == GROUND && Math.min(Math.min(f.fl[bi * 4], f.fl[bi * 4 + 1]),
                        Math.min(f.fl[bi * 4 + 2], f.fl[bi * 4 + 3])) >= h - 0.25f);
                if (!rock) continue;
                made.entities.add(torch(x, y, h, floor[j].band.light));
                f.pathTorches++;
            }
        }
        // A torch either side of an arch or a double opening, one beside a broken gap, none by a crawl; on the rock
        // round it.
        for (int[] e : f.exits) {
            int ei = f.exits.indexOf(e);
            float h = f.exitHeights.get(ei)[2];
            int kind = ei < f.exitKind.size() ? f.exitKind.get(ei) : ARCH;
            if (kind == CRAWL) continue;
            for (int side = -1; side <= 1; side += kind == GAP ? 3 : 2) {
                for (int o = 1; o <= 4; o++) {
                    int x = e[0] + side * o * e[3], y = e[1] + side * o * e[2];
                    if (!inMiddle(x, y) || f.kind[at(x, y)] != SOLID) continue;
                    made.entities.add(torch(x + 0.5f + e[2] * 0.62f, y + 0.5f + e[3] * 0.62f, h + 1.4f, b.light));
                    break;
                }
            }
        }
    }

    /** The light everywhere in the pit before any lamp (Layout.ambient): enough that nothing is quite black. */
    static final float AMBIENT = 0.07f;

    /** The shaft's wash of light: how bright (times the band's colour) and how far it reaches. */
    static final float SHAFT_GLOW = 0.35f, SHAFT_REACH = 20f;

    static Color tint(Color c, float by) {
        Color t = new Color(c).mul(by);
        t.a = 1f;
        return t;
    }

    /** A burning torch on a wall (the game's own, with its flame and sound), its light leaning to a colour. */
    static Entity torch(float x, float y, float z, Color colour) {
        Entity e = com.interrupt.managers.EntityManager.instance == null ? null
                : com.interrupt.managers.EntityManager.instance.getEntity("Lights", "Torch");
        Light t = e instanceof Light ? (Light) e : new Light(x, y, z, Color.WHITE, 4.6f);
        t.x = x;
        t.y = y;
        t.z = z;
        t.spawnChance = 1f;
        t.lightColor = new Color(0.62f, 0.5f, 0.32f, 1f).add(tint(colour, 0.35f));
        t.lightColor.a = 1f;
        t.range = 4.6f;
        return t;
    }

    /** As Level.load finishes a generated level, in a level the size of the whole pit, at the floor's place. */
    private void finish(Floor f, int originX, int originY, int bigW, int bigH) throws Exception {
        int k = f.index;
        Level made = f.made;
        // The middle's tiles, and the things made here: pools of light, the shaft's lights, the bottom's fires.
        for (int y = C0; y < C1; y++) for (int x = C0; x < C1; x++) made.setTile(x, y, middleTile(k, x, y));
        Band b = f.band;
        for (float[] p : f.pools) {
            boolean bottom = k == floors - 1 && p[0] == MID && p[1] == MID;
            if (bottom) {
                if (spireTop() < 0) made.entities.add(new Light(p[0], p[1], p[2] + 2.6f, new Color(1f, 0.72f, 0.4f, 1f), 9f, false, false));
                else {
                    // Round the spire's foot: a bright ring of light on the basin.
                    for (int q = 0; q < 4; q++) {
                        float a = q * 1.5707964f + 0.4f;
                        made.entities.add(new Light(MID + (float) Math.cos(a) * 3.4f, MID + (float) Math.sin(a) * 3.4f, p[2] + 1.8f,
                                new Color(1.45f, 0.95f, 0.45f, 1f), 8.5f, false, false));
                    }
                }
                // Fires round the spire's foot (or the basin's middle) in two or three clumps at uneven angles, one
                // fire left alone, and crystals in a few clumps against the wall. None by the foot of the last path,
                // none on a square the game's markers will fill.
                Random r = new Random(Dungeon.mix(seed, 33, k));
                List<float[]> put = new ArrayList<float[]>();
                float pathFoot = k > 0 ? floor[k - 1].pathStart + SPAN : -99f;
                boolean[] marked = new boolean[PART * PART];
                for (EditorMarker m : made.editorMarkers) if (inMiddle(m.x, m.y)) marked[at(m.x, m.y)] = true;
                // The boss's ground: the squares round the orb too, so a fire or crystal never crowds the fight.
                for (int oy = -1; oy <= 1 && bossX >= 0; oy++) for (int ox = -1; ox <= 1; ox++) marked[at(bossX + ox, bossY + oy)] = true;
                int fireClumps = 2 + r.nextInt(2), crystalClumps = 2 + r.nextInt(2);
                List<float[]> plan = new ArrayList<float[]>();   // angle, radius, 1 fire / 0 crystal
                float a0 = r.nextFloat() * 6.2831855f;
                for (int c = 0; c < fireClumps; c++) {
                    float a = a0 + c * (6.2831855f / fireClumps) + (r.nextFloat() - 0.5f) * 1.2f;
                    int n = 2 + (c == 0 ? 1 : 0);
                    for (int q = 0; q < n; q++) plan.add(new float[] {a + (q - n / 2f) * 0.55f + r.nextFloat() * 0.15f, 3.4f + r.nextFloat() * 1.3f, 1f});
                }
                plan.add(new float[] {a0 + 3.1415927f / fireClumps + r.nextFloat() * 0.5f, 5.6f, 1f});
                // Crystals in loose clumps of one to four, scattered in angle and distance alike (not rows).
                for (int c = 0; c < crystalClumps; c++) {
                    float a = r.nextFloat() * 6.2831855f, rr = 6.4f + r.nextFloat() * 1.4f;
                    int n = 1 + r.nextInt(4);
                    for (int q = 0; q < n; q++) plan.add(new float[] {a + (r.nextFloat() - 0.5f) * 0.45f, rr + (r.nextFloat() - 0.5f) * 1.6f, 0f});
                }
                for (float[] q : plan) {
                    boolean fire = q[2] > 0.5f;
                    for (int tries = 0; tries < 8; tries++, q[0] += 0.13f) {
                        float x = MID + (float) Math.cos(q[0]) * q[1], y = MID + (float) Math.sin(q[0]) * q[1];
                        int i = at((int) x, (int) y);
                        if (f.kind[i] != GROUND || f.what[i] != RIM || marked[i]) continue;
                        float off = Math.abs(wrap(q[0] - pathFoot));
                        if (Math.min(off, 6.2831855f - off) < 0.5f) continue;
                        boolean apart = true;
                        for (float[] o : put) if (Math.hypot(o[0] - x, o[1] - y) < (fire ? 1.3f : 0.9f)) apart = false;
                        if (!apart) continue;
                        put.add(new float[] {x, y});
                        Prefab thing = fire ? new Prefab("Generator", "Temple Brazier") : new Prefab("Cave Sets", "Crystal");
                        thing.x = x;
                        thing.y = y;
                        thing.z = floorAt(k, x, y) + 0.5f;
                        made.entities.add(thing);
                        break;
                    }
                }
                continue;
            }
            if (p == f.restPool) {
                // The place to rest: the band's own fire or crystal on the ground under a warm white light, unlike the
                // posts (tall) and the floor's pools of light (the band's colour).
                Prefab fire = new Prefab(b.propCategory, b.propName);
                fire.x = p[0];
                fire.y = p[1];
                fire.z = p[2] + 0.5f;
                made.entities.add(fire);
                made.entities.add(new Light(p[0], p[1], p[2] + 1.4f, new Color(1.1f, 0.95f, 0.75f, 1f), 5f, false, false));
                continue;
            }
            Prefab prop = new Prefab(b.propCategory, b.propName);
            prop.x = p[0];
            prop.y = p[1];
            prop.z = p[2] + 0.5f;
            made.entities.add(prop);
            made.entities.add(new Light(p[0], p[1], p[2] + 1.5f, new Color(b.light), 4.8f, false, false));
        }
        // The orb's place: a violet light no other place in the pit has, over the orb's own red glow, so the goal is
        // seen from the rims above.
        if (k == floors - 1 && bossX >= 0) {
            float ox = bossX + 0.5f, oy = bossY + 0.5f;
            made.entities.add(new Light(ox, oy, floorAt(k, ox, oy) + 1.6f, new Color(0.85f, 0.35f, 1.35f, 1f), 5f, false, false));
        }
        // The spire: crystals on its top under a cold light that reaches the rims round it, and lamps up its sides in
        // each floor it passes, so it is seen from every rim as a lit column.
        int top = spireTop();
        if (top >= 0 && k >= top) {
            Random sr = new Random(Dungeon.mix(seed, 91, k));
            if (k == top) {
                float h = spireHeight();
                for (int q = 0; q < 3; q++) {
                    float a = q * 2.1f + sr.nextFloat(), rr = q == 0 ? 0f : 0.45f;
                    Prefab crystal = new Prefab("Cave Sets", "Crystal");
                    crystal.x = MID + (float) Math.cos(a) * rr;
                    crystal.y = MID + (float) Math.sin(a) * rr;
                    crystal.z = floorAt(k, crystal.x, crystal.y) + 0.5f;
                    made.entities.add(crystal);
                }
                // Brighter and further than any other light, so the spire's top is the one landmark seen from every rim.
                made.entities.add(new Light(MID, MID, h + 1.8f, new Color(0.6f, 1.15f, 1.4f, 1f), 13f, false, false));
            }
            float from = k == top ? spireHeight() - 1.2f : walk(k) + 0.8f;
            for (float h = from; h > walk(k) - 2.4f && h < splitAbove(k); h -= 2.6f) {
                float a = sr.nextFloat() * 6.2831855f;
                for (int q = 0; q < 3; q++, a += 2.0943952f) {
                    float rr = spireRadius(k, a) + 0.55f;
                    made.entities.add(new Light(MID + (float) Math.cos(a) * rr, MID + (float) Math.sin(a) * rr, h,
                            new Color(0.4f, 0.85f, 0.95f, 1f), 3.4f, false, false));
                }
            }
        }
        if (f.mouthLamp != null) made.entities.add(new Light(f.mouthLamp[0], f.mouthLamp[1], f.mouthLamp[2], new Color(0.9f, 0.7f, 0.45f, 1f), 4.5f, false, false));
        // Over the top floor: lamps under the vault, so it is not a dark cap over the shaft.
        if (k == 0 && floors > 1) {
            // A lamp under every other rib, a little way up it, and a cold bright light high in the crown's opening.
            for (int q = 0; q < RIBS; q += 2) {
                float a = q * 6.2831855f / RIBS - RIB_TURN, rr = 8f;
                float x = MID + (float) Math.cos(a) * rr, y = MID + (float) Math.sin(a) * rr;
                float roof = f.ce[at((int) x, (int) y) * 4];
                made.entities.add(new Light(x, y, roof - 0.7f, tint(b.light, 0.9f), 5.5f, false, false));
            }
            made.entities.add(new Light(MID, MID, walk(0) + 14.5f, new Color(0.75f, 0.9f, 1.2f, 1f), 9f, false, false));
        }
        // The ways' marks: on each post a fire bowl (the way down) or a crystal (the way up), and a lamp in a colour
        // no floor's band light has (crimson down, or cold white on the warm band, whose light is near crimson; white
        // up, or pale gold where the down is cold white), so the two ways read apart from each other and from the
        // floor's own pools of light.
        boolean warm = b.light.r > b.light.g && b.light.r > b.light.b && b.light.g > b.light.b;
        for (float[] q : f.postLights) {
            boolean down = q[3] > 0.5f;
            Color c = down ? (warm ? new Color(0.75f, 1.0f, 1.3f, 1f) : new Color(1.35f, 0.2f, 0.28f, 1f))
                    : (warm ? new Color(1.25f, 1.05f, 0.45f, 1f) : new Color(1.15f, 1.15f, 1.1f, 1f));
            made.entities.add(new Light(q[0], q[1], q[2], c, 4.2f, false, false));
            Prefab onPost = down ? new Prefab("Generator", "Temple Brazier") : new Prefab("Cave Sets", "Crystal");
            onPost.x = q[0];
            onPost.y = q[1];
            onPost.z = q[4] + 0.5f;
            made.entities.add(onPost);
        }
        for (float[] q : f.windowLamps) made.entities.add(new Light(q[0], q[1], q[2], new Color(0.95f, 0.75f, 0.5f, 1f), 5.5f, false, false));
        lightShaft(f, made);
        Level w = f.template;
        f.work = w;
        Finishing.paste(w, made, bigW, bigH, originX, originY, f.genTheme);
        Dungeon.seedAll(Dungeon.mix(seed, 7, k));
        Random dice = new Random(Dungeon.mix(seed, 8, k));
        Finishing.keepThings(w, dice);
        java.util.Set<Entity> before = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Entity, Boolean>());
        for (Array<Entity> list : Dungeon.lists(w)) for (Entity e : list) before.add(e);
        settings.apply(w, Dungeon.mix(seed, 9, k));
        Finishing.Steps steps = Finishing.gameSteps(w);
        Array<Vector2> keepClear = steps.keepClear;
        // The game's decoration of the middle's ground: what stands in the way (a solid thing on a ledge two squares
        // wide closes it) is taken out; the rim's own things are the pit's (and the markers' monsters and loot).
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e == null || before.contains(e) || !e.isSolid || e instanceof Monster || e instanceof Item
                        || e instanceof com.interrupt.dungeoneer.entities.Breakable || e instanceof Door) continue;
                if (!inMiddle((int) Math.floor(e.x) - originX, (int) Math.floor(e.y) - originY)) continue;
                list.removeIndex(i);
                decorTakenOut++;
            }
        }
        Dungeon.removeAll(w, Stairs.class, -1, -1, 0, 0);
        // Traps only in the ring's rooms, clear of the ways onto the rim and of the start.
        for (int[] e : f.exits) keepClear.add(new Vector2(originX + e[0] + 0.5f, originY + e[1] + 0.5f));
        if (k == 0 && startX > 0) keepClear.add(new Vector2(originX + startX, originY + startY));
        final int ox = originX, oy = originY;
        // The ring's stair places (no stairs here: the paths are the ways) hold things worth finding, as in the game.
        Finishing.stairItems(w, steps.stairs, null, dice);
        Finishing.traps(w, originX, originY, PART, PART, steps, (x, y) -> inMiddle(x - ox, y - oy), dice);
        // The middle's tiles again as made here: the game's painters choose textures at random, and the two
        // floors' parts must agree wherever a tile is open across a split.
        for (int y = C0; y < C1; y++) for (int x = C0; x < C1; x++) w.setTile(originX + x, originY + y, middleTile(k, x, y));
        if (k == 0) placeExit(f, w, originX, originY);
        // Anything the game put outside this floor's band (on the shaft's clamped floor, or a path's lower part
        // that is drawn from the floor below) is taken out: that floor has its own.
        float low = splitBelow(k) - 0.05f, high = splitAbove(k) + 0.05f;
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (int i = list.size - 1; i >= 0; i--) {
                Entity e = list.get(i);
                if (e == null) continue;
                float h = e.z - 0.5f;
                int lx = (int) Math.floor(e.x) - originX, ly = (int) Math.floor(e.y) - originY;
                int bs = lx >= 0 && ly >= 0 && lx < PART && ly < PART && !inMiddle(lx, ly) ? slotAt(lx, ly) : -1;
                boolean big = f.big(bs);
                if (big ? h < f.bigLowAt[bs] - 0.15f || h > f.bigHighAt[bs] + 0.05f : h < low || h > high) {
                    list.removeIndex(i);
                    removedOutOfBand++;
                }
            }
        }
        clearEnds(w, k, originX, originY);
        for (Array<Entity> list : Dungeon.lists(w)) {
            for (Entity e : list) {
                if (e instanceof Monster) f.monsters++;
                else if (e instanceof Item) f.items++;
                if (e instanceof Light) f.lights++;
            }
        }
        w.editorMarkers.clear();
        f.made = null;
    }

    /** The height of floor k's ground at a local place, from the description of the middle. */
    float floorAt(int k, float x, float y) {
        int i = at((int) x, (int) y);
        float fx = x - (int) x, fy = y - (int) y;
        float[] fl = floor[k].fl;
        return fl[i * 4] * (1 - fx) * (1 - fy) + fl[i * 4 + 1] * fx * (1 - fy) + fl[i * 4 + 2] * (1 - fx) * fy + fl[i * 4 + 3] * fx * fy;
    }

    // ------------------------------------------------------------------------------------------------ light

    /**
     * Light across the splits: every light whose reach crosses a split where the shaft (or a path) is open there is
     * put in that floor's part too, at the same local place, and neither casts shadows (the two parts' walls
     * differ), so walls and floors on both sides of a split are lit alike.
     */
    private void shareLight() {
        List<Entity> copies = new ArrayList<Entity>();
        for (Array<Entity> list : Dungeon.lists(level)) {
            for (Entity e : list) {
                if (!(e instanceof Light)) continue;
                Light l = (Light) e;
                int k = layout.floorAt(l.x, l.y);
                float lx = l.x - layout.originX[k], ly = l.y - layout.originY[k];
                if (lx < C0 - 4 || ly < C0 - 4 || lx > C1 + 4 || ly > C1 + 4) continue;
                float h = l.z - 0.5f;
                for (int dir = -1; dir <= 1; dir += 2) {
                    int j = k;
                    while (true) {
                        int next = j + dir;
                        if (next < 0 || next >= floors) break;
                        float cut = dir > 0 ? split[j] : split[next];
                        if (Math.abs(h - cut) >= l.range) break;
                        int upper = dir > 0 ? j : next;
                        if (!openNear(upper, lx, ly, (float) Math.sqrt(l.range * l.range - (h - cut) * (h - cut)))) break;
                        l.shadowTiles = false;
                        Light copy = new Light(lx + layout.originX[next], ly + layout.originY[next], l.z, new Color(l.lightColor), l.range,
                                l.lightFullHeight, false);
                        copy.invertLight = l.invertLight;
                        copy.on = l.on;
                        copies.add(copy);
                        j = next;
                    }
                }
            }
        }
        for (Entity copy : copies) level.non_collidable_entities.add(copy);
        copiedLights = copies.size();
    }

    /** Whether some square open across the split under floor upper lies within reach of a local place. */
    private boolean openNear(int upper, float lx, float ly, float reach) {
        int n = (int) Math.ceil(reach);
        for (int y = (int) ly - n; y <= (int) ly + n; y++) {
            for (int x = (int) lx - n; x <= (int) lx + n; x++) {
                if (!inMiddle(x, y)) continue;
                if (floor[upper].kind[at(x, y)] != HOLE) continue;
                float dx = Math.max(0f, Math.max(x - lx, lx - (x + 1))), dy = Math.max(0f, Math.max(y - ly, ly - (y + 1)));
                if (dx * dx + dy * dy <= reach * reach) return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------ themes

    static Band band(String theme) {
        Band b = new Band();
        String t = theme == null ? "" : theme.toUpperCase(Locale.ROOT);
        if (t.contains("CAVE")) {
            b.atlasFloor = "cave";
            b.floors = new byte[] {11, 8, 9, 11};
            b.atlasWall = "cave";
            b.wall = 0;
            b.wall2 = 1;
            b.atlasCeil = "cave";
            b.ceil = 0;
            b.atlasPath = "cave";
            b.path = 10;
            b.light = new Color(0.3f, 0.85f, 0.45f, 1f);
            b.propCategory = "Cave Sets";
            b.propName = "Crystal";
        } else if (t.contains("SEWER")) {
            b.atlasFloor = "t1";
            b.floors = new byte[] {33, 32, 33};
            b.atlasWall = "t1";
            b.wall = 4;
            b.wall2 = 5;
            b.atlasCeil = "t1";
            b.ceil = 4;
            b.atlasPath = "t1";
            b.path = 2;
            b.light = new Color(0.25f, 0.65f, 0.85f, 1f);
            b.propCategory = "Cave Sets";
            b.propName = "Crystal";
        } else if (t.contains("UNDEAD") || t.contains("TEMPLE") || t.contains("RUIN")) {
            b.atlasFloor = "temple";
            b.floors = new byte[] {7, 17, 12};
            b.atlasWall = "temple";
            b.wall = 0;
            b.wall2 = 2;
            b.atlasCeil = "temple";
            b.ceil = 12;
            b.atlasPath = "temple";
            b.path = 13;
            b.light = new Color(0.7f, 0.32f, 0.9f, 1f);
            b.propCategory = "Generator";
            b.propName = "Temple Brazier";
        } else {
            b.atlasFloor = "dungeon";
            b.floors = new byte[] {12, 13, 19, 12};
            b.atlasWall = "t1";
            b.wall = 4;
            b.wall2 = 1;
            b.atlasCeil = "t1";
            b.ceil = 1;
            b.atlasPath = "dungeon";
            b.path = 14;
            b.light = new Color(0.95f, 0.55f, 0.22f, 1f);
            b.propCategory = "Generator";
            b.propName = "Temple Brazier";
        }
        return b;
    }

}
