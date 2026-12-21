package delverfloors;

import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Where an Adventure's story is (STORY.md), in four acts:
 *
 *   1  a quiet town        the first jobs, no beasts in the land
 *   2  the ground splits   the event itself, begun when the last job is handed in
 *   3  the uproar          the elder's chain; each place laid to rest breaks one of the castle's wards
 *   4  the castle          its gate open, its lord below
 *
 * Only the record and the places to hang the story on are here yet: nothing reads the act, the hooks do nothing, and a
 * land made with the story is the same as one made without it but for its record.
 *
 * The record is a hidden trigger of its own (STORY) in the outdoor level, saved with it by the game:
 *
 *   story 1|act|rested|stage        rested: the places laid to rest (their entrances' travel paths, with commas between)
 *                                   stage: how many of the castle's wards are broken (0 to 4)
 *
 * No record, no story: only a land made with Settings.story has one, so an Adventure saved before there was a story goes
 * on as it was, and everything new asks act() first (0 there). The act is written on the player as well (seenMessages,
 * saved with them wherever they are), beside the rule of death, so it can be asked inside a place behind an entrance,
 * where the outdoor level and its record are not to hand; the record is the one that counts, and outdoors the player's
 * line is kept the same as it.
 */
final class OverworldStory {
    /** The record's trigger in the outdoor level, and the line on the player. */
    static final String STORY = "dfo-story";
    static final int NONE = 0, QUIET = 1, SPLIT = 2, UPROAR = 3, CASTLE = 4;
    /** The castle's wards: a place laid to rest breaks one. */
    static final int WARDS = 4;

    private OverworldStory() {
    }

    static final class Record {
        int act = QUIET, stage;
        final List<String> rested = new ArrayList<String>();

        String write() {
            return "story 1|" + act + '|' + String.join(",", rested) + '|' + stage;
        }

        static Record read(String text) {
            if (text == null || !text.startsWith("story 1|")) return null;
            String[] p = text.split("\\|", -1);
            if (p.length < 4) return null;
            Record r = new Record();
            r.act = Math.max(QUIET, Math.min(CASTLE, Main.number(p[1], QUIET)));
            for (String key : p[2].split(",")) if (!key.isEmpty()) r.rested.add(key);
            r.stage = Math.max(0, Math.min(WARDS, Main.number(p[3], 0)));
            return r;
        }
    }

    // ---- the record

    /** With the land, if it is made with the story: its record, at the first act. */
    static void build(OverworldLand l) {
        if (l.o.story < 1) return;
        Trigger t = new Trigger();
        t.id = STORY;
        t.triggersId = null;
        t.hidden = true;
        t.isSolid = false;
        t.collision.set(0.01f, 0.01f, 0.01f);
        t.x = l.townX + 0.5f;
        t.y = l.townY + 0.5f;
        t.z = l.townGround - 50f;
        t.triggerValue = new Record().write();
        l.level.entities.add(t);
        foundIn = l.level;
        found = t;
        Main.log("the story's record: " + t.triggerValue);
    }

    private static Level foundIn;
    private static Trigger found;
    private static String readText;
    private static Record readRecord;

    static Trigger trigger(Level level) {
        if (level == null) return null;
        if (foundIn == level) return found;   // looked for once a level: a land with no story is not gone through every frame
        foundIn = level;
        found = null;
        for (int ei = 0; ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (e instanceof Trigger && STORY.equals(e.id)) found = (Trigger) e;
        }
        return found;
    }

    /** The story's record in the outdoor level, or null: no story there. Read, not to be changed (write a changed copy). */
    static Record record(Level level) {
        Trigger t = Overworld.named(level) ? trigger(level) : null;
        if (t == null) return null;
        if (readRecord == null || readText != t.triggerValue) {
            readText = t.triggerValue;
            readRecord = Record.read(readText);
        }
        return readRecord;
    }

    /** Writes the record, and the act on the player beside it. */
    static void write(Game g, Record r) {
        Trigger t = trigger(g.level);
        if (t == null || r == null) return;
        t.triggerValue = r.write();
        g.level.needsSaving = true;
        if (g.player != null) g.player.seenMessages.put(STORY, "1|" + r.act);
    }

    // ---- what the rest of the mod asks

    /** A new Adventure: that it has the story, and its first act, written on the player. One without is left with nothing written. */
    static void begin(Player p, Settings s) {
        if (s.story < 1) return;
        p.seenMessages.put(STORY, s.story + "|" + QUIET);
        Main.log("this Adventure has the story (" + s.story + ")");
    }

    /** Whether this player's Adventure has the story: 0 for one begun before there was one. */
    static int story(Player p) {
        String line = p == null ? null : p.seenMessages.get(STORY);
        return line == null ? 0 : Math.max(0, Main.number(line.split("\\|", -1)[0], 0));
    }

    /**
     * The act the story is in, 0 where there is none: outdoors by the land's record, inside a place behind an entrance
     * by what is written on the player.
     */
    static int act(Game g) {
        if (g == null || g.player == null) return NONE;
        if (Overworld.named(g.level)) {
            Record r = record(g.level);
            return r == null ? NONE : r.act;
        }
        String line = g.player.seenMessages.get(STORY);
        String[] p = line == null ? new String[0] : line.split("\\|", -1);
        return p.length < 2 || Main.number(p[0], 0) < 1 ? NONE : Math.max(QUIET, Math.min(CASTLE, Main.number(p[1], QUIET)));
    }

    /** Sets the act (outdoors, where the record is); false where there is no story. */
    static boolean setAct(Game g, int act) {
        Record was = g == null ? null : record(g.level);
        if (was == null) return false;
        Record r = Record.read(was.write());
        r.act = Math.max(QUIET, Math.min(CASTLE, act));
        write(g, r);
        return true;
    }

    // ---- the story's turns: nothing yet

    /** Once a frame outdoors (Overworld.everyFrame): the event's and the ending's turns will be taken here. */
    static void everyFrame(Game g) {
        Record r = record(g.level);
        if (r == null) return;   // no story in this land
    }

    /** The last of the first jobs has been handed in to the elder: the quiet is over. */
    static void choresDone(Game g) {
    }

    /** The day the ground split: the cave mouths open, the castle rises, the beasts come up, the looters come. */
    static void event(Game g) {
    }

    /**
     * A place has been laid to rest: both of its quests are paid (key: its entrance's travel path). One more of the
     * castle's wards breaks (OverworldCastle.stage).
     */
    static void rested(Game g, String key) {
    }

    /** The castle's lord is slain and the elder told. */
    static void ending(Game g) {
    }

    // ---- dev

    /**
     * /story[?act=N]: whether there is a story here and where it is (the land's record, the line on the player, what
     * the land was made with), and the kit this run's new Adventure was given; with act=N, the act set first (outdoors).
     */
    static String info(Game g, int act) {
        boolean outdoors = Overworld.named(g.level);
        boolean set = act > 0 && setAct(g, act);
        Record r = record(g.level);
        Trigger t = outdoors ? trigger(g.level) : null;
        StringBuilder out = new StringBuilder("{\"outdoors\":").append(outdoors);
        out.append(",\"story\":").append(story(g.player)).append(",\"act\":").append(act(g));
        out.append(",\"record\":").append(t == null ? "null" : DevServer.quote(String.valueOf(t.triggerValue)));
        out.append(",\"rested\":[");
        for (int i = 0; r != null && i < r.rested.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(r.rested.get(i)));
        out.append("],\"stage\":").append(r == null ? 0 : r.stage);
        out.append(",\"player\":").append(g.player.seenMessages.get(STORY) == null ? "null" : DevServer.quote(g.player.seenMessages.get(STORY)));
        out.append(",\"madeWith\":").append(outdoors && Layout.now != null && Layout.now.settings != null ? Layout.now.settings.story : -1);
        if (act > 0) out.append(",\"set\":").append(set);
        return out.append(",\"kit\":").append(DevServer.quote(OverworldKit.last)).append(",\"has\":").append(OverworldKit.has(g.player)).append('}').toString();
    }
}
