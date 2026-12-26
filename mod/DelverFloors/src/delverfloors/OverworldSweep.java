package delverfloors;

import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;

import java.util.List;
import java.util.Locale;

/**
 * For tests only: lands made from many seeds, one after another, without being played, to see how the elder's tasks lie
 * round the town (/lands). The game has to be started again afterwards, as what the land's makers remember is of the last.
 */
final class OverworldSweep {
    private OverworldSweep() {
    }

    /**
     * One land: the way from the town to each of the first eight tasks (the first jobs in it: not the pond, in the town
     * itself), in degrees, and how alike they are: 1 all the same way, 0 evenly round.
     */
    static String land(long seed) {
        Settings s = new Settings();
        s.style = Overworld.STYLE;
        s.seed = seed;
        s.seedFixed = true;
        Overworld o = Overworld.build(s);
        Level level = o.land.level;
        List<OverworldQuests.Quest> all = OverworldQuests.read(OverworldQuests.elder(level));
        OverworldBoard.Record b = OverworldBoard.record(level);
        StringBuilder ways = new StringBuilder();
        double sx = 0, sy = 0;
        int n = 0;
        int[] octants = new int[8];
        for (OverworldQuests.Quest q : all) {
            float[] at = null;
            Object[] lair = OverworldCreatures.where(q.key);
            int[] ground = OverworldBoard.groundAt(q.key);
            if (OverworldQuests.FETCH.equals(q.type) || q.key.startsWith(OverworldCreatures.POND)) continue;
            if (OverworldBoard.DELIVER.equals(q.type)) at = b == null || b.hermit == null ? null : new float[] {Main.number(b.hermit[0], 0), Main.number(b.hermit[1], 0)};
            else if (OverworldQuests.VISIT.equals(q.type)) at = OverworldWood.visitAt(level, q.key);
            else if (lair != null) at = new float[] {(Integer) lair[0], (Integer) lair[1]};
            else if (ground != null) at = new float[] {ground[0], ground[1]};
            else for (Overworld.Entrance e : o.entrances) if (e.key.equals(q.key)) at = new float[] {e.x, e.y};
            if (at == null || n >= 8) continue;
            double dx = at[0] - o.land.townX, dy = at[1] - o.land.townY, d = Math.max(1, Math.hypot(dx, dy));
            sx += dx / d;
            sy += dy / d;
            octants[(int) Math.round(Math.atan2(dy, dx) / (Math.PI / 4)) & 7]++;
            n++;
            ways.append(ways.length() > 0 ? "," : "").append(DevServer.quote(q.type + " " + OverworldQuests.way((float) dx, (float) dy) + " " + Math.round(d)));
        }
        int most = 0, used = 0;
        for (int k : octants) {
            most = Math.max(most, k);
            if (k > 0) used++;
        }
        return String.format(Locale.ROOT, "{\"seed\":%d,\"tasks\":%d,\"alike\":%.2f,\"mostOneWay\":%d,\"waysUsed\":%d,\"ways\":[%s]%s}", seed, n, Math.hypot(sx, sy) / Math.max(1, n), most, used, ways, extra(o, level));
    }

    private static String extra(Overworld o, Level level) {
        OverworldTrail.Record t = OverworldTrail.record(level);
        String wrong = t == null ? "no trail" : OverworldTrail.wrong(level, new OverworldReach(level, o.town.elderX, o.town.elderY, false, false));
        String people = OverworldFooting.info(level, false);
        return ",\"trail\":" + (t == null ? 0 : t.squares.size()) + ",\"trailWrong\":" + DevServer.quote(wrong) + ",\"gate\":" + DevServer.quote(t == null ? "" : t.gate) + ",\"hermit\":" + (OverworldBoard.record(level).hermit != null) + ",\"standing\":" + DevServer.quote(people.substring(0, people.indexOf(",\"all\"")) );
    }
}
