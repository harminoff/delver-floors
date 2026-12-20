package delverfloors;

import com.interrupt.dungeoneer.game.Level;

/**
 * How a chaser gets about a level of floors, whatever its style (Escape): which squares of a floor are its way to the
 * next one, where to aim to get over the crossing, and which squares a chaser may not come at.
 */
abstract class Ways {
    final Layout layout;

    Ways(Layout layout) {
        this.layout = layout;
    }

    /*
     * Floors here are storeys (Layout.withStoreys, a floor and its upper part counted as one), as Escape asks; in a level
     * with no storeys, its floors.
     */

    /** Whether there is a way walked both up and down between floor upper and the one below. */
    abstract boolean joined(int upper);

    /** Whether a local square of floor k is on its part of the way to the next floor up, or down. */
    abstract boolean onWay(int k, boolean up, int lx, int ly);

    /** From a local place at the end of floor k's part of the way: the local place to aim at, past the crossing. */
    abstract void over(int k, boolean up, float lx, float ly, float[] to);

    /** Why no chaser may come at a local square that is ground (null: one may). */
    abstract String refusal(int k, int lx, int ly);

    /** For the map: the local place of the top (on floor upper) or the foot (on the floor below) of the way between them. */
    boolean end(int upper, boolean top, float[] to) {
        return false;
    }

    /** Getting about from where the goal says (Goal.fromX). */
    PitTests.Reach reach(Level level) {
        Goal g = Goal.now();
        return PitTests.reach(layout, g.fromFloor, g.fromX, g.fromY, level);
    }

    private static Ways known;
    private static Layout triedFor;

    /** The ways of the level being played, or null if it has no goal (the tower) or can't be described. */
    static Ways now() {
        Layout l = Layout.now;
        if (l == null) return null;
        if (triedFor == l) return known;
        triedFor = l;
        known = null;
        if (Goal.now() == null) return null;
        if (Settings.PIT.equals(l.kind)) {
            Pit pit = PitTests.pit();
            if (pit != null) known = new OfPit(l, pit);
        } else if (Settings.MAZE.equals(l.kind)) {
            known = new OfMaze(l, Maze.plan(l.settings));
        } else if (Settings.DUNGEON.equals(l.kind)) known = new OfDungeon(l);
        return known;
    }

    /** The pit: the paths round the shaft's wall. */
    private static final class OfPit extends Ways {
        private final Pit pit;

        OfPit(Layout layout, Pit pit) {
            super(layout);
            this.pit = pit;
        }

        boolean joined(int upper) {
            return upper >= 0 && upper + 1 < pit.floors;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            if (!Pit.inMiddle(lx, ly)) return false;
            int i = Pit.at(lx, ly);
            return pit.floor[k].kind[i] == Pit.GROUND && pit.floor[k].what[i] == (up ? Pit.PATH_ABOVE : Pit.PATH_OWN);
        }

        void over(int k, boolean up, float px, float py, float[] to) {
            double a = pit.floor[up ? k - 1 : k].pathStart;
            float rm = Pit.RAMP_IN + Pit.RAMP_W * 0.5f;
            double u = Math.atan2(py - Pit.MID, px - Pit.MID) - a;
            u = ((u + 0.5) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI) - 0.5;   // along the way, from its head
            double t = up ? u - 1.2 / rm : u + 1.2 / rm;
            to[0] = Pit.MID + (float) Math.cos(a + t) * rm;
            to[1] = Pit.MID + (float) Math.sin(a + t) * rm;
        }

        boolean end(int upper, boolean top, float[] to) {
            if (!joined(upper)) return false;
            double a = pit.floor[upper].pathStart + (top ? 0f : Pit.SPAN);
            float rm = Pit.RAMP_IN + Pit.RAMP_W * 0.5f;
            to[0] = Pit.MID + (float) Math.cos(a) * rm;
            to[1] = Pit.MID + (float) Math.sin(a) * rm;
            return true;
        }

        String refusal(int k, int lx, int ly) {
            if (!Pit.inMiddle(lx, ly)) return null;
            int i = Pit.at(lx, ly);
            byte kind = pit.floor[k].kind[i], what = pit.floor[k].what[i];
            if (kind != Pit.GROUND) return "over the shaft";
            if (what == Pit.PATH_ABOVE || what == Pit.PATH_OWN || what == Pit.LIP_SQUARE) return "on a path";
            if (what != Pit.RIM && what != Pit.TUNNEL && what != Pit.EXIT && what != Pit.OPENING) return "on a feature of the rim";
            return null;
        }
    }

    /** The maze: its flights of stairs. */
    private static final class OfMaze extends Ways {
        private final Maze maze;

        OfMaze(Layout layout, Maze maze) {
            super(layout);
            this.maze = maze;
        }

        boolean joined(int upper) {
            return upper >= 0 && upper + 1 < maze.floors;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            Maze.Stair s = maze.stairs[up ? k - 1 : k];
            int i = s.tread(lx, ly);
            if (i < 0) return false;
            // To the first tread past the crossing, where the body is moved to the next floor.
            float h = s.height(i), cross = layout.cross[layout.bottomOf(up ? k - 1 : k)];   // into the next storey
            return up ? h <= cross + Maze.STEP + 0.01f : h >= cross - Maze.STEP - 0.01f;
        }

        void over(int k, boolean up, float px, float py, float[] to) {
            Maze.Stair s = maze.stairs[up ? k - 1 : k];
            float on = up ? -1.2f : 1.2f;
            to[0] = s.dx != 0 ? px + s.dx * on : s.midX();
            to[1] = s.dy != 0 ? py + s.dy * on : s.midY();
        }

        boolean end(int upper, boolean top, float[] to) {
            if (!joined(upper)) return false;
            Maze.Stair s = maze.stairs[upper];
            int tread = top ? 0 : Maze.TREADS - 1;
            to[0] = s.alongX(tread);
            to[1] = s.alongY(tread);
            return true;
        }

        String refusal(int k, int lx, int ly) {
            if (k > 0 && maze.stairs[k - 1].tread(lx, ly) >= 0 || k + 1 < maze.floors && maze.stairs[k].tread(lx, ly) >= 0) return "on the stairs";
            return maze.hole(k, lx, ly) ? "over a well" : null;
        }
    }

    /** The dungeon: holes only, so no way up. Chasers come and follow on the bottom floor. */
    private static final class OfDungeon extends Ways {
        OfDungeon(Layout layout) {
            super(layout);
        }

        boolean joined(int upper) {
            return false;
        }

        boolean onWay(int k, boolean up, int lx, int ly) {
            return false;
        }

        void over(int k, boolean up, float lx, float ly, float[] to) {
            to[0] = lx;
            to[1] = ly;
        }

        String refusal(int k, int lx, int ly) {
            return k < layout.floors - 1 && layout.mayCross(k, lx + 0.5f, ly + 0.5f) ? "over a hole" : null;
        }
    }
}
