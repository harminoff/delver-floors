package delverfloors;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Breakable;
import com.interrupt.dungeoneer.entities.Door;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.ParticleEmitter;
import com.interrupt.dungeoneer.entities.Torch;
import com.interrupt.dungeoneer.entities.items.FusedBomb;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.entities.projectiles.Missile;
import com.interrupt.dungeoneer.entities.triggers.TriggeredElevator;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.drawables.DrawableMesh;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Which squares of each floor can be seen from the eye, in any level of floors, worked out each frame as it is drawn. The
 * game asks only whether a thing is in the view and near enough, never whether a wall stands before it, so in a maze or a
 * castle most of what it drew was behind one, and so was most of what was drawn of the other floors.
 *
 * The floors are taken as they look, stacked. Over each square stands a column with the open space of every floor there,
 * each floor's between the heights it is drawn between (Layout's bands), and what touches is joined: a hole, a well or a
 * tall room is one space, however many floors it is cut into. Lines go out from the eye along the map, close enough
 * together that no square is missed, each with the slopes at which it still sees anything: at every line between two
 * squares only the slopes that are in open space on both sides go on. A line that has none left has met rock, a slab or a
 * shut door, and stops. Each square a line comes into is seen, and those round it (its walls, and what leans over the line).
 *
 * Never too little: a slope of the ground or the roof counts as open to its furthest corner, and a slanted wall's square as
 * open. A shut door hides what is behind it only if there is nothing to see through or round: see `shut`. With the eye in rock
 * nothing is known, and all is drawn as before.
 *
 * Only the squares seen are drawn (FloorsProgram, ThingsSeen, Layout.mayShow). Things that lie still where nothing could be
 * seen of them, even with every door open, take no turns either (rests). /cut?on=0 draws and turns everything, to compare.
 */
final class SightLines {
    /** The game's doors with nothing to see through: its plain wooden one and its hidden one of stone. */
    private static final List<String> SOLID = Arrays.asList("meshes/door_0.obj", "meshes/door_2.obj");
    /** How far above and below what is seen of a floor's column its things are still drawn: a tall one stands past its own floor's cut. */
    private static final float TALL = 3f;
    /** How far apart lines are where they reach furthest, in squares; where two beside each other end apart, more go between. */
    private static final double APART = 0.7;
    private static final int BETWEEN = 3;
    private static final double SPARE = 0.02;
    /** Every how many frames it is worked out what could be seen with every door open, all round; and how far past that things still take turns. */
    private static final int OFTEN = 8;
    private static final int PAST = 3;

    private static Layout of;
    private static Level in;
    private static int floors, wide, deep, across, down, wideReach;
    /** By floor and square (x + y * wide): the lowest and highest open height, lo over hi where there is none; the first and last floor of the space it is part of. */
    private static float[][] lo, hi;
    /** The lowest and highest height of the space a floor is the first of. */
    private static float[][] spaceLo, spaceHi;
    private static short[][] first, last;
    /** By floor: the heights it is drawn between. */
    private static float[] bandLow, bandHigh;
    private static final List<Gate> gates = new ArrayList<Gate>();
    private static final List<Lift> lifts = new ArrayList<Lift>();
    private static int eyeIn;   // the square the eye is in
    private static int next;   // the column read again next

    /** By floor and square, the frame it was last come into, and last shown; by floor and 17-square piece the same. */
    private static int[][] entered, shown, pieces;
    /** What could be seen with every door open. */
    private static int[][] nearEntered, near;
    private static int stamp, nearStamp, frames;
    private static boolean known, nearKnown;

    /** For the dev server: squares and pieces shown, things resting, and how long it took, last frame. */
    static int squaresSeen, piecesSeen, resting;
    static float millis;

    /** A door that hides what is behind it when shut. */
    private static final class Gate {
        Door door;
        int k, i;
        float top;
        boolean shut;
    }

    /** A floor or roof of the game's that moves: its squares are read again as it does. */
    private static final class Lift {
        Tile tile;
        int x0, y0, x1, y1;
        float was;
    }

    private SightLines() {
    }

    private static boolean ready(Layout layout) {
        return known && of == layout && layout == Layout.now && Layout.nearLinksOnly;
    }

    /** Whether it is known what can be seen; if not, everything is to be drawn. */
    static boolean known(Layout layout) {
        return ready(layout);
    }

    /** Whether a local square of a floor is seen (or nothing is known). */
    static boolean seen(Layout layout, int k, int x, int y) {
        return !ready(layout) || k >= 0 && x >= 0 && y >= 0 && x < wide && y < deep && shown[k][x + y * wide] == stamp;
    }

    /** Whether any of a thing can be seen, by how wide it is. */
    static boolean seen(Layout layout, int k, Entity e) {
        if (!ready(layout)) return true;
        if (k < 0) return false;
        float x = e.x - layout.originX[k], y = e.y - layout.originY[k];
        if (seen(layout, k, (int) x, (int) y)) return true;
        float r = Math.max(e.collision.x, e.collision.y);
        if (e.drawable instanceof DrawableMesh && ((DrawableMesh) e.drawable).bbox != null) {
            DrawableMesh m = (DrawableMesh) e.drawable;
            r = Math.max(r, Math.max(m.bbox.max.x - m.bbox.min.x, m.bbox.max.z - m.bbox.min.z) * 0.7f * e.scale);
        }
        if (r <= 1f) return false;   // the squares round those seen are shown too
        for (int b = (int) (y - r); b <= (int) (y + r); b++) for (int a = (int) (x - r); a <= (int) (x + r); a++) if (seen(layout, k, a, b)) return true;
        return false;
    }

    /** Whether nothing in a 17-square piece of the map (its corner, in the whole map) is seen. */
    static boolean hidden(Layout layout, int k, int x0, int y0) {
        if (!ready(layout) || k < 0) return false;
        int px = (x0 - layout.originX[k]) / 17, py = (y0 - layout.originY[k]) / 17;
        return px >= 0 && py >= 0 && px < across && py < down && pieces[k][px + py * across] != stamp;
    }

    /** Whether a thing lies still where nobody could see it, and can miss its turn: furniture, items, barrels, torches and their flames. */
    static boolean rests(Layout layout, Entity e) {
        if (!nearKnown || !ready(layout)) return false;
        boolean flame = e instanceof Torch || e instanceof ParticleEmitter, item = e instanceof Item, barrel = e instanceof Breakable;
        if (!flame && !item && !barrel) return false;
        int k = layout.floorAt(e.x, e.y);
        if (k < 0) return false;
        int x = (int) e.x - layout.originX[k], y = (int) e.y - layout.originY[k];
        if (x < 0 || y < 0 || x >= wide || y >= deep || near[k][x + y * wide] == nearStamp) return false;
        if (!flame) {
            if (!e.isOnFloor && !e.isOnEntity || Math.abs(e.xa) > 1e-4f || Math.abs(e.ya) > 1e-4f || Math.abs(e.za) > 1e-4f) return false;
            if (item && (e instanceof FusedBomb || e instanceof QuestItem || e instanceof Missile)) return false;
            if (barrel && (((Breakable) e).hp <= 0 || ((Breakable) e).shakeTimer > 0f)) return false;
            Array<Entity> with = e.getAttached();
            if (with != null) for (int i = 0; i < with.size; i++) if (with.get(i) instanceof com.interrupt.dungeoneer.entities.Fire) return false;
        }
        resting++;
        return true;
    }

    /** Works it out for the camera as it stands, seeing from floor own's part of the map. */
    static void look(Layout layout, Level level, int own, PerspectiveCamera camera) {
        known = false;
        if (own < 0 || !Layout.nearLinksOnly) return;
        long began = System.nanoTime();
        if (of != layout || in != level) {
            read(layout, level);
            of = layout;
            in = level;
            nearKnown = false;
            frames = 0;
        }
        float x = camera.position.x - layout.originX[own], y = camera.position.z - layout.originY[own], z = camera.position.y;
        int i = (int) Math.floor(x) + (int) Math.floor(y) * wide;
        boolean on = x >= 0 && y >= 0 && x < wide && y < deep;
        eyeIn = on ? i : -1;
        keepUp(layout, level);
        int start = on ? spaceAt(i, z) : -1;
        if (start < 0) {   // in rock: everything
            nearKnown = false;
            return;
        }
        if (frames++ % OFTEN == 0) {
            nearStamp++;
            for (Gate g : gates) if (g.shut) set(g, false);
            around(x, y, z, start, 0, Math.PI, camera.far, nearEntered, near, nearStamp, PAST, null);
            for (Gate g : gates) if (shut(g)) set(g, true);
            nearKnown = true;
        }
        stamp++;
        squaresSeen = piecesSeen = 0;
        // All the camera takes in, along the map: every way round if it looks up or down so far that some of it is behind.
        double mid = Math.atan2(camera.direction.z, camera.direction.x), half = 0, far = camera.far;
        for (int c = 4; c < 8; c++) {
            Vector3 q = camera.frustum.planePoints[c];
            double dx = q.x - camera.position.x, dy = q.z - camera.position.z, away = Math.hypot(dx, dy);
            far = Math.max(far, away);
            if (dx * Math.cos(mid) + dy * Math.sin(mid) < 0.1 * away) half = Math.PI;
            else half = Math.max(half, Math.abs(turn(Math.atan2(dy, dx) - mid)) + 0.05);
        }
        if (Math.hypot(camera.direction.x, camera.direction.z) < 0.2) half = Math.PI;
        around(x, y, z, start, mid, Math.min(half, Math.PI), far, entered, shown, stamp, 1, pieces);
        known = true;
        millis = (System.nanoTime() - began) / 1e6f;
    }

    // ------------------------------------------------------------------------------------------------ the columns

    private static void read(Layout layout, Level level) {
        floors = layout.floors;
        wide = deep = 0;
        for (int k = 0; k < floors; k++) {
            wide = Math.max(wide, layout.width[k]);
            deep = Math.max(deep, layout.depth[k]);
        }
        across = (wide + 16) / 17;
        down = (deep + 16) / 17;
        int n = wide * deep;
        lo = new float[floors][n];
        hi = new float[floors][n];
        spaceLo = new float[floors][n];
        spaceHi = new float[floors][n];
        first = new short[floors][n];
        last = new short[floors][n];
        entered = new int[floors][n];
        shown = new int[floors][n];
        nearEntered = new int[floors][n];
        near = new int[floors][n];
        pieces = new int[floors][across * down];
        stamp = nearStamp = 0;
        bandLow = new float[floors];
        bandHigh = new float[floors];
        for (int k = 0; k < floors; k++) {
            bandLow[k] = layout.bandLow(k);
            bandHigh[k] = layout.bandHigh(k);
        }
        // How many floors past its own a room with heights of its own reaches.
        wideReach = 0;
        for (int b = 0; b + 3 < layout.pieceBands.length; b += 4) {
            int k = (int) layout.pieceBands[b];
            for (int j = 0; j < floors; j++) if (layout.pieceBands[b + 2] < bandHigh[j] && layout.pieceBands[b + 3] > bandLow[j]) wideReach = Math.max(wideReach, Math.abs(j - k));
        }
        gates.clear();
        lifts.clear();
        for (int i = 0; i < n; i++) column(layout, level, i);
        for (int list = 0; list < 2; list++) {
            Array<Entity> all = list == 0 ? level.entities : level.non_collidable_entities;
            for (int e = 0; all != null && e < all.size; e++) {
                if (all.get(e) instanceof Door) gate(layout, level, (Door) all.get(e));
                else if (all.get(e) instanceof TriggeredElevator) lift(layout, level, (TriggeredElevator) all.get(e));
            }
        }
        next = 0;
    }

    /** Reads a square's column of the map: each floor's open heights there, and which of them join. */
    private static void column(Layout layout, Level level, int i) {
        int x = i % wide, y = i / wide;
        for (int k = 0; k < floors; k++) {
            lo[k][i] = 1f;
            hi[k][i] = 0f;
            if (x >= layout.width[k] || y >= layout.depth[k]) continue;
            int mx = layout.originX[k] + x, my = layout.originY[k] + y;
            Tile t = level.getTileOrNull(mx, my);
            if (t == null || t.renderSolid) continue;
            float low = t.data != null && t.data.darkenFloor ? -1e6f : t.floorHeight + Math.min(Math.min(t.slopeNE, t.slopeNW), Math.min(t.slopeSE, t.slopeSW));
            // Outdoors a roofed square (a cave's mouth, the castle's gate) has the open sky over its stone too, to be looked over from higher ground.
            float high = !t.drawCeiling || !t.drawWalls || Overworld.STYLE.equals(layout.kind) ? 1e6f : t.ceilHeight + Math.max(Math.max(t.ceilSlopeNE, t.ceilSlopeNW), Math.max(t.ceilSlopeSE, t.ceilSlopeSW));
            if (t.hide) {
                low = -1e6f;
                high = 1e6f;
            }
            float from = bandLow[k], to = bandHigh[k];
            if (layout.pieceBands.length > 0) {
                from = layout.bandLow(k, mx, my);
                to = layout.bandHigh(k, mx, my);
            }
            lo[k][i] = Math.max(low, from);
            hi[k][i] = Math.min(high, to);
        }
        join(i);
    }

    private static boolean open(int k, int i) {
        return hi[k][i] - lo[k][i] > 0.01f;
    }

    private static void join(int i) {
        int top = -1;
        for (int k = 0; k < floors; k++) {
            if (!open(k, i)) continue;
            if (top < 0 || spaceLo[top][i] > hi[k][i] + 0.05f) {
                top = k;
                spaceLo[k][i] = lo[k][i];
                spaceHi[k][i] = hi[k][i];
            } else {
                spaceLo[top][i] = Math.min(spaceLo[top][i], lo[k][i]);
                spaceHi[top][i] = Math.max(spaceHi[top][i], hi[k][i]);
            }
            first[k][i] = (short) top;
            last[top][i] = (short) k;
        }
    }

    /** The first floor of the space at a height in a column, or -1 in rock. */
    private static int spaceAt(int i, float z) {
        for (int k = 0; k < floors; k++) if (open(k, i) && z >= lo[k][i] - 0.02f && z <= hi[k][i] + 0.02f) return first[k][i];
        return -1;
    }

    /**
     * A door, if shut it hides what is behind it: one of the two with nothing to see through, across a way one square wide.
     * What stands open over it, in a doorway higher than it is, goes on being seen through.
     */
    private static void gate(Layout layout, Level level, Door d) {
        if (!SOLID.contains(d.doorMesh) || d.doorType == Door.DoorType.TRAPDOOR || d.scale < 0.99f) return;
        float x = d.startLoc == null ? d.x : d.startLoc.x, y = d.startLoc == null ? d.y : d.startLoc.y, z = d.startLoc == null ? d.z : d.startLoc.z;   // one that slid open stands to the side
        int k = layout.floorAt(x, y);
        if (k < 0) return;
        int lx = (int) x - layout.originX[k], ly = (int) y - layout.originY[k], i = lx + ly * wide;
        if (lx < 1 || ly < 1 || lx >= wide - 1 || ly >= deep - 1 || !open(k, i)) return;
        boolean alongX = !open(k, i - 1) && !open(k, i + 1), alongY = !open(k, i - wide) && !open(k, i + wide);
        if (alongX == alongY) return;
        if (Math.abs(x - (int) x - 0.5f) > 0.05f && alongX || Math.abs(y - (int) y - 0.5f) > 0.05f && alongY) return;   // not in the middle of its way
        if (z - 0.5f > level.getTileOrNull((int) x, (int) y).getMinFloorHeight() + 0.02f) return;   // a gap under it
        Gate g = new Gate();
        g.door = d;
        g.k = k;
        g.i = i;
        g.top = z - 0.5f + 1f;   // they are as high as a square is wide
        gates.add(g);
    }

    /** Whether a door hides anything now; not one the eye is in the way of. */
    private static boolean shut(Gate g) {
        Door d = g.door;
        return g.i != eyeIn && d.isActive && !d.hidden && (d.doorState == Door.DoorState.CLOSED || d.doorState == Door.DoorState.STUCK);
    }

    private static void set(Gate g, boolean shut) {
        g.shut = shut;
        column(of, in, g.i);
        // Another door in the column (on another floor) keeps its own state.
        for (Gate o : gates) if (o.i == g.i && o.shut) lo[o.k][o.i] = Math.max(lo[o.k][o.i], o.top - 0.02f);
        join(g.i);
    }

    private static void lift(Layout layout, Level level, TriggeredElevator e) {
        int k = layout.floorAt(e.x, e.y);
        Tile t = level.getTileOrNull((int) e.x, (int) e.y);
        if (k < 0 || t == null) return;
        Lift l = new Lift();
        l.tile = t;
        l.x0 = Math.max(0, (int) Math.floor(e.x - e.collision.x) - 1 - layout.originX[k]);
        l.x1 = Math.min(wide - 1, (int) Math.ceil(e.x + e.collision.x) + 1 - layout.originX[k]);
        l.y0 = Math.max(0, (int) Math.floor(e.y - e.collision.y) - 1 - layout.originY[k]);
        l.y1 = Math.min(deep - 1, (int) Math.ceil(e.y + e.collision.y) + 1 - layout.originY[k]);
        l.was = t.floorHeight + 3 * t.ceilHeight;
        lifts.add(l);
    }

    /** Doors that opened or shut, floors that moved, and the rest of the map a little at a time in case anything else changed. */
    private static void keepUp(Layout layout, Level level) {
        if (of != layout || in != level) return;
        for (int l = 0; l < lifts.size(); l++) {
            Lift t = lifts.get(l);
            float is = t.tile.floorHeight + 3 * t.tile.ceilHeight;
            if (is == t.was) continue;
            t.was = is;
            for (int y = t.y0; y <= t.y1; y++) for (int x = t.x0; x <= t.x1; x++) again(layout, level, x + y * wide);
        }
        int n = wide * deep;
        for (int c = 0; c < 1 + n / 240; c++) again(layout, level, next = (next + 1) % n);
        for (int j = 0; j < gates.size(); j++) {
            Gate g = gates.get(j);
            boolean shut = shut(g);
            if (shut != g.shut) set(g, shut);
        }
    }

    /** Squares of the level's map whose heights changed at once (the castle outdoors, risen: OverworldCastle), read again now and not a few a frame. */
    static void changed(Level level, int x0, int y0, int x1, int y1) {
        if (of == null || in != level) return;   // nothing read yet: it will be, as it is
        for (int k = 0; k < floors; k++) for (int y = Math.max(0, y0 - of.originY[k]); y <= Math.min(deep - 1, y1 - of.originY[k]); y++)
            for (int x = Math.max(0, x0 - of.originX[k]); x <= Math.min(wide - 1, x1 - of.originX[k]); x++) again(of, level, x + y * wide);
        nearKnown = false;
        frames = 0;
    }

    private static void again(Layout layout, Level level, int i) {
        column(layout, level, i);
        boolean any = false;
        for (int j = 0; j < gates.size(); j++) {
            Gate g = gates.get(j);
            if (g.i != i || !g.shut) continue;
            lo[g.k][i] = Math.max(lo[g.k][i], g.top - 0.02f);
            any = true;
        }
        if (any) join(i);
    }

    // ------------------------------------------------------------------------------------------------ the lines

    /** The spaces a line is in (each by its first floor) and the slopes it sees at in each, for this square and the next. */
    private static int[] at = new int[64], at2 = new int[64];
    private static double[] from = new double[64], to = new double[64], from2 = new double[64], to2 = new double[64];

    private static float eyeX, eyeY, eyeZ;
    private static double furthest;
    private static int start;
    private static int[][] in2, out;
    private static int[][] outPieces;
    private static int mark, round;
    private static double endX, endY;

    /** Lines all through the angles within half of mid. */
    private static void around(float x, float y, float z, int space, double mid, double half, double far, int[][] into, int[][] show, int with, int margin, int[][] showPieces) {
        eyeX = x;
        eyeY = y;
        eyeZ = z;
        start = space;
        furthest = far;
        in2 = into;
        out = show;
        mark = with;
        round = margin;
        outPieces = showPieces;
        int i = (int) x + (int) y * wide;
        for (int k = space; k <= last[space][i]; k++) if (open(k, i)) enter(k, i);
        int many = (int) Math.ceil(2 * half * far / APART);
        double each = 2 * half / many, bx = 0, by = 0;
        for (int l = 0; l <= many; l++) {
            double a = mid - half + l * each;
            line(a);
            double ex = endX, ey = endY;
            if (l > 0) between(a - each, bx, by, a, ex, ey, BETWEEN);
            bx = ex;
            by = ey;
        }
    }

    /** More lines between two that end apart: one goes on past what the other met, and a narrow way through may lie between. */
    private static void between(double a, double ax, double ay, double b, double bx, double by, int more) {
        if (more == 0 || Math.abs(ax - bx) < 1.5 && Math.abs(ay - by) < 1.5) return;
        double c = (a + b) / 2;
        line(c);
        double cx = endX, cy = endY;
        between(a, ax, ay, c, cx, cy, more - 1);
        between(c, cx, cy, b, bx, by, more - 1);
    }

    private static void line(double angle) {
        double dx = Math.cos(angle), dy = Math.sin(angle);
        int x = (int) eyeX, y = (int) eyeY, sx = dx < 0 ? -1 : 1, sy = dy < 0 ? -1 : 1;
        double perX = Math.abs(dx) < 1e-9 ? 1e9 : 1 / Math.abs(dx), perY = Math.abs(dy) < 1e-9 ? 1e9 : 1 / Math.abs(dy);
        double toX = (dx < 0 ? eyeX - x : x + 1 - eyeX) * perX, toY = (dy < 0 ? eyeY - y : y + 1 - eyeY) * perY;
        int i = x + y * wide, n = 1;
        at[0] = start;
        from[0] = -1e9;
        to[0] = 1e9;
        double d = 0;
        while (true) {
            if (toX < toY) {
                d = toX;
                toX += perX;
                x += sx;
            } else {
                d = toY;
                toY += perY;
                y += sy;
            }
            if (d > furthest || x < 0 || y < 0 || x >= wide || y >= deep) break;
            int j = x + y * wide, m = 0;
            double away = Math.max(d, 1e-4), leaves = Math.min(Math.min(toX, toY), furthest);
            for (int s = 0; s < n; s++) {
                int a = at[s];
                double z0 = Math.max(eyeZ + from[s] * away, spaceLo[a][i]) - SPARE, z1 = Math.min(eyeZ + to[s] * away, spaceHi[a][i]) + SPARE;
                if (z0 > z1) continue;
                for (int k = Math.max(0, floorOf(z1) - wideReach); k < floors; k++) {
                    if (bandHigh[k] < z0) {
                        if (wideReach == 0 || k > floorOf(z0) + wideReach) break;
                    }
                    if (!open(k, j)) continue;
                    int b = first[k][j], c = last[b][j];
                    double w0 = Math.max(z0, spaceLo[b][j]), w1 = Math.min(z1, spaceHi[b][j]);
                    if (w0 <= w1) {
                        double f = (w0 - eyeZ) / away, g = (w1 - eyeZ) / away;
                        int had = 0;
                        while (had < m && at2[had] != b) had++;
                        if (had == m) {
                            if (m == at2.length) break;
                            at2[m] = b;
                            from2[m] = f;
                            to2[m++] = g;
                        } else {
                            from2[had] = Math.min(from2[had], f);
                            to2[had] = Math.max(to2[had], g);
                        }
                    }
                    k = Math.max(k, c);
                }
            }
            if (m == 0) break;
            for (int s = 0; s < m; s++) {
                double z0 = eyeZ + Math.min(from2[s] * away, from2[s] * leaves) - TALL, z1 = eyeZ + Math.max(to2[s] * away, to2[s] * leaves) + TALL;
                for (int k = at2[s]; k <= last[at2[s]][j]; k++) if (open(k, j) && lo[k][j] <= z1 && hi[k][j] >= z0) enter(k, j);
            }
            int[] ints = at;
            at = at2;
            at2 = ints;
            double[] swap = from;
            from = from2;
            from2 = swap;
            swap = to;
            to = to2;
            to2 = swap;
            n = m;
            i = j;
        }
        endX = x;
        endY = y;
    }

    /** The floor whose heights a height is among. */
    private static int floorOf(double z) {
        int a = 0, b = floors - 1;
        while (a < b) {
            int c = (a + b) / 2;
            if (z >= bandLow[c]) b = c;
            else a = c + 1;
        }
        return a;
    }

    private static void enter(int k, int i) {
        if (in2[k][i] == mark) return;
        in2[k][i] = mark;
        int x = i % wide, y = i / wide;
        for (int b = Math.max(0, y - round); b <= Math.min(deep - 1, y + round); b++) {
            for (int a = Math.max(0, x - round); a <= Math.min(wide - 1, x + round); a++) {
                int j = a + b * wide;
                if (out[k][j] == mark) continue;
                out[k][j] = mark;
                if (outPieces == null) continue;
                squaresSeen++;
                int p = a / 17 + b / 17 * across;
                if (outPieces[k][p] != mark) piecesSeen++;
                outPieces[k][p] = mark;
            }
        }
    }

    /** An angle from -half a turn to half a turn. */
    private static double turn(double a) {
        return a - 2 * Math.PI * Math.floor((a + Math.PI) / (2 * Math.PI));
    }
}
