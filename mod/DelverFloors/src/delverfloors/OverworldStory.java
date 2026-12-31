package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.Audio;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Monster;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.Weapon;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.GlRenderer;
import com.interrupt.dungeoneer.gfx.drawables.DrawableMesh;
import com.interrupt.dungeoneer.gfx.shaders.ShaderInfo;
import com.interrupt.dungeoneer.overlays.MessageOverlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.tiles.Tile;
import com.interrupt.managers.MonsterManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where an Adventure's story is (docs/STORY.md), in four acts:
 *
 *   1  a quiet town        the first jobs: no beasts in the land, the cave mouths by the town shut, the board bare
 *   2  the ground splits   the event, begun when the tablet is taken from the hill (choresDone), until the elder has told of it
 *   3  the uproar          the elder's chain; each place laid to rest breaks one of the castle's wards
 *   4  the castle          its gate open, its lord at the top
 *
 * The quiet is made with the land (build): the lairs are chosen and left empty
 * (OverworldCreatures), the four mouths near the town are filled with fallen rock as the far ones are
 * (OverworldOpenings.shut), the board stays shut, and the sky is the game's evening one (sky2.png).
 *
 * The quiet is not quite one: now and then the ground trembles, a little more with each job done (trembles).
 *
 * The event begins as the player takes the tablet from the castle's hill, the last of the first jobs (OverworldWood), and
 * is watched from there: their eye is turned to the hill and nothing is written over it (OverworldScene). It takes some
 * seconds (everyFrame): the ground shakes harder and harder, the fog turns and the sky darkens;
 * then, under a white flash, the ground splits (split): the near mouths open together, the lairs' creatures come up, the
 * sky and its light become night (sky.png), and the castle rises
 * (OverworldCastle.stage 0), with no words over it; once it stands, three looters are in the town (raid: the game's
 * thieves, at level 1, who leave the player be until they come near or strike one), and the board
 * opens. The elder shouts to arm as the player comes back to the town (shout). How far it has
 * got is in the record, so a game saved in the middle of it goes on from the step it was at.
 *
 * A place by the town is laid to rest when the elder's quests there are both paid (rested, from OverworldQuests.talk):
 * it is counted in the record, the castle told (OverworldCastle.stage 1 to 4), and its monsters no longer come back
 * with a rest (OverworldDeath asks atRest). The fourth opens the castle's gate, and the fourth act begins: the elder's last
 * task is its lord (OverworldQuests.castle). With him slain the castle's dead stay down too, and once the elder has been
 * told the story ends (ending): the sky clears, the castle is the town's (OverworldCastle.ours), and a card of our own says
 * so, in the game's message window and never its win screen, which would end the game. The act stays the fourth, and all
 * else goes on. A land with no hill has no castle: there it ends as the fourth place is laid to rest.
 *
 * The record is a hidden trigger of its own (STORY) in the outdoor level, saved with it by the game:
 *
 *   story 1|act|rested|stage[|step|ended]   rested: the places laid to rest (their entrances' travel paths, with commas between)
 *                                           stage: how many of the castle's wards are broken (0 to 4)
 *                                           step: how far the event has got (0 not begun, 1 shaking, 2 split, 3 the raid, 4 over)
 *                                           ended: 1 once the sky has cleared (the last two left out while both are 0)
 *
 * The act is written on the player as well (seenMessages,
 * saved with them wherever they are), beside the rule of death, so it can be asked inside a place behind an entrance,
 * where the outdoor level and its record are not to hand, and with it the places laid to rest and their names
 * ("1|act[|key~name,key~name|ended]"); the record is the one that counts, and outdoors the player's line is kept the same.
 */
final class OverworldStory {
    /** The record's trigger in the outdoor level, and the line on the player; the looters' id; a land with no castle, on the player. */
    static final String STORY = "dfo-story", LOOTER = "dfo-looter", NO_CASTLE = "dfo-story-no-castle", CARD = "dfo-story-card";
    static final int NONE = 0, QUIET = 1, SPLIT = 2, UPROAR = 3, CASTLE = 4;
    /** The castle's wards: a place laid to rest breaks one. */
    static final int WARDS = 4;
    /** The event's steps. */
    static final int SHAKING = 1, SPLIT_DONE = 2, RAID = 3, OVER = 4;
    /** Seconds: the shaking before the ground splits, from the split to the looters (once the castle stands), until the storm is gone, and until it is over. */
    static final float SHAKE = 4f, TO_RAID = OverworldCastle.RISE + 0.7f, CLEARED = OverworldCastle.RISE + 4f, SETTLE = OverworldCastle.RISE + 6f;
    /** How many looters come, how near the player may come before they turn on them, and how long they hold off at first and after a death. */
    static final int LOOTERS = 3;
    static final float NEAR = 5.5f, WARNING = 4f, TRUCE = 8f;

    private OverworldStory() {
    }

    static final class Record {
        int act = QUIET, stage, step;
        boolean ended;
        final List<String> rested = new ArrayList<String>();

        String write() {
            return "story 1|" + act + '|' + String.join(",", rested) + '|' + stage + (step > 0 || ended ? "|" + step + '|' + (ended ? 1 : 0) : "");
        }

        static Record read(String text) {
            if (text == null || !text.startsWith("story 1|")) return null;
            String[] p = text.split("\\|", -1);
            if (p.length < 4) return null;
            Record r = new Record();
            r.act = Math.max(QUIET, Math.min(CASTLE, Main.number(p[1], QUIET)));
            for (String key : p[2].split(",")) if (!key.isEmpty()) r.rested.add(key);
            r.stage = Math.max(0, Math.min(WARDS, Main.number(p[3], 0)));
            if (p.length >= 6) {
                r.step = Math.max(0, Math.min(OVER, Main.number(p[4], 0)));
                r.ended = "1".equals(p[5]);
            }
            return r;
        }
    }

    // ---- the record

    /**
     * With the land, once everything else is in it: its record, at the first act, and the
     * quiet of that act (the mouths near the town shut, the evening sky; the lairs were left empty as they were chosen).
     */
    static void build(OverworldLand l) {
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
        OverworldOpenings.shut(l);
        look(l.level, CALM);
        applyFog(l.level, CALM);
        Main.log("the story's record: " + t.triggerValue);
    }

    private static Level foundIn;
    private static Trigger found;
    private static String readText;
    private static Record readRecord;

    static Trigger trigger(Level level) {
        if (level == null) return null;
        if (foundIn == level) return found;   // looked for once a level
        foundIn = level;
        found = null;
        for (int ei = 0; ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (e instanceof Trigger && STORY.equals(e.id)) found = (Trigger) e;
        }
        return found;
    }

    /** The story's record in the outdoor level, or null anywhere else. Read, not to be changed (write a changed copy). */
    static Record record(Level level) {
        Trigger t = Overworld.named(level) ? trigger(level) : null;
        if (t == null) return null;
        if (readRecord == null || readText != t.triggerValue) {
            readText = t.triggerValue;
            readRecord = Record.read(readText);
        }
        return readRecord;
    }

    /** A copy of the record to change and write, or null. */
    private static Record changing(Level level) {
        Record was = record(level);
        return was == null ? null : Record.read(was.write());
    }

    /** Writes the record, and on the player beside it the act, the places laid to rest and whether it has ended. */
    static void write(Game g, Record r) {
        Trigger t = trigger(g.level);
        if (t == null || r == null) return;
        t.triggerValue = r.write();
        g.level.needsSaving = true;
        if (g.player == null) return;
        StringBuilder line = new StringBuilder("1|").append(r.act);
        if (!r.rested.isEmpty() || r.ended) {
            line.append('|');
            for (int i = 0; i < r.rested.size(); i++) line.append(i > 0 ? "," : "").append(r.rested.get(i)).append('~').append(name(g.level, r.rested.get(i)));
            line.append('|').append(r.ended ? 1 : 0).append('|').append(places(g.level));
        }
        g.player.seenMessages.put(STORY, line.toString());
        // A land with no hill for a castle: noted for the quest log's page, which is read inside a place too.
        if (r.act >= SPLIT && OverworldCastle.record(g.level) == null) g.player.seenMessages.put(NO_CASTLE, "1");
    }

    /** The name of a place by the town, by its entrance's travel path as the land was made. */
    private static String name(Level level, String key) {
        OverworldOpenings.Record o = OverworldOpenings.record(level);
        if (o != null) for (String[] s : o.near) if (s[0].equals(key)) return s[1].replace('|', ' ').replace(',', ' ').replace('~', ' ');
        return "a place by the town";
    }

    // ---- what the rest of the mod asks

    /** A new Adventure: its first act, written on the player. */
    static void begin(Player p) {
        p.seenMessages.put(STORY, "1|" + QUIET);
        Main.log("this Adventure's story begins");
    }

    private static String[] line(Player p) {
        String line = p == null ? null : p.seenMessages.get(STORY);
        return line == null ? new String[0] : line.split("\\|", -1);
    }

    /**
     * The act the story is in, 0 outside an Adventure: outdoors by the land's record, inside a place behind an entrance
     * by what is written on the player.
     */
    static int act(Game g) {
        if (g == null || g.player == null) return NONE;
        if (Overworld.named(g.level)) {
            Record r = record(g.level);
            return r == null ? NONE : r.act;
        }
        return act(g.player);
    }

    /** The act by what is written on the player (the quest log's, which is read anywhere). */
    static int act(Player p) {
        String[] f = line(p);
        return f.length < 2 ? NONE : Math.max(QUIET, Math.min(CASTLE, Main.number(f[1], QUIET)));
    }

    /** Sets the act (outdoors, where the record is); false anywhere else. */
    static boolean setAct(Game g, int act) {
        Record r = g == null ? null : changing(g.level);
        if (r == null) return false;
        r.act = Math.max(QUIET, Math.min(CASTLE, act));
        write(g, r);
        pockets(g, r);
        if (act >= UPROAR) {
            int freed = OverworldCreatures.hold(g.level, false);
            if (freed > 0) Main.log("the uproar: " + freed + " beasts near the town held back no longer");
        }
        return true;
    }

    /**
     * The pack's places that go with how far the story is (OverworldStore.pockets): one once the elder has told of the
     * day, and one for each ward broken, so five with the gate open, in a land with three places too. What to say of
     * those given now.
     */
    private static String pockets(Game g, Record r) {
        return OverworldStore.more(g.player, OverworldStore.pockets(g.player, (r.act >= UPROAR ? 1 : 0) + r.stage));
    }

    /** The places laid to rest, by what is written on the player: each its entrance's travel path and its name. */
    static List<String[]> restedPlaces(Player p) {
        List<String[]> out = new ArrayList<String[]>();
        String[] f = line(p);
        if (f.length >= 3) for (String one : f[2].split(",")) {
            String[] kn = one.split("~", 2);
            if (kn.length == 2 && !kn[0].isEmpty()) out.add(kn);
        }
        return out;
    }

    /** How many places there are to lay to rest, by what is written on the player. */
    static int places(Player p) {
        String[] f = line(p);
        return f.length >= 5 ? Main.number(f[4], WARDS) : WARDS;
    }

    /** Whether a place (its entrance's travel path) is laid to rest: asked anywhere, of the player. */
    static boolean atRest(Player p, String key) {
        if (key != null) for (String[] kn : restedPlaces(p)) if (kn[0].equals(key)) return true;
        return OverworldCastle.key(key) && lordSlain(p);
    }

    /** Whether the castle's lord is slain: the elder's task for it done, whether or not he has been told. */
    static boolean lordSlain(Player p) {
        if (ended(p)) return true;
        OverworldQuestWatch.Task t = OverworldQuestWatch.held(p);
        return t != null && OverworldCastle.key(t.key) && t.done();
    }

    /** Whether the story has come to its end (the sky cleared), by what is written on the player. */
    static boolean ended(Player p) {
        String[] f = line(p);
        return f.length >= 4 && "1".equals(f[3]);
    }

    /** How far the event has got outdoors: 0 before it, OVER after. */
    static int step(Level level) {
        Record r = record(level);
        return r == null ? 0 : r.step;
    }

    // ---- the story's turns

    private static Level clockIn;
    private static float clock, rumbled, truce;
    private static int frames;

    /** Once a frame outdoors (Overworld.everyFrame): the event's turn, the looters watched, the sky's. */
    static void everyFrame(Game g) {
        Record r = record(g.level);
        if (r == null) return;
        // The game held still (its menu, the quest log, a level gained): the event waits with it.
        boolean held = OverlayManager.instance != null && OverlayManager.instance.shouldPauseGame();
        float dt = held ? 0f : Math.min(0.1f, Gdx.graphics.getDeltaTime());
        if (r.step >= SHAKING && r.step < OVER) {
            if (clockIn != g.level) {
                // A game saved in the middle of it: on from the start of the step it was at.
                clockIn = g.level;
                clock = r.step == SHAKING ? 0f : r.step == SPLIT_DONE ? SHAKE : SHAKE + TO_RAID;
                rumbled = clock;
            }
            clock += dt;
            if (r.step == SHAKING) {
                float k = Math.min(1f, clock / SHAKE);
                if (dt > 0f) g.player.shake(0.5f + 3.5f * k * k);
                if (clock - rumbled > 2.4f) {
                    rumbled = clock;
                    Audio.playSound("break/earthquake1.mp3", 0.5f + 0.5f * k, 0.9f + 0.2f * k);
                }
                if (clock >= SHAKE) split(g);
            } else {
                // It shakes on for as long as the castle rises, less and less, and once more as the castle comes to stand.
                float up = (clock - SHAKE) / OverworldCastle.RISE;
                if (dt > 0f && up < 1f) g.player.shake(0.5f + 2f * (1f - up));
                if (up >= 1f && rumbled < SHAKE + OverworldCastle.RISE) {
                    rumbled = clock;
                    if (OverworldCastle.record(g.level) != null) {
                        g.player.shake(4f);
                        Audio.playSound("break/earthquake1.mp3", 0.8f, 0.8f);
                    }
                }
                if (r.step == SPLIT_DONE) {
                    if (clock >= SHAKE + TO_RAID) raid(g);
                } else if (clock >= SHAKE + SETTLE) {
                    Record now = changing(g.level);
                    now.step = OVER;
                    write(g, now);
                    Main.log("the day the ground split: over");
                }
            }
        }
        if (r.act == QUIET && r.step == 0) trembles(g, dt);
        else if (r.act == SPLIT && r.step >= RAID) shout(g);
        r = record(g.level);
        sky(g.level, r, dt);
        if (r.ended && g.player.seenMessages.containsKey(CARD)) card(g);
        truce = Math.max(0f, truce - dt);
        if (r.act == SPLIT && r.step >= RAID && ++frames % 10 == 0) watchLooters(g);
    }

    // ---- before the day

    /** Seconds from coming outdoors to the first tremor, between them at the least and as much again at most, and after a job is paid. */
    private static final float FIRST = 45f, BETWEEN = 75f, AFTER_JOB = 7f;
    private static Level trembleIn;
    private static float toNext, trembling, trembleFor, trembleHard;
    /** How many tremors there have been in this run, for the townsfolk (they speak of them) and the dev requests. */
    static int trembled;

    /** How many of the elder's first jobs are paid. */
    private static int jobsPaid(Level level) {
        Trigger elder = OverworldQuests.elder(level);
        int n = 0;
        if (elder != null) for (OverworldQuests.Quest q : OverworldQuests.read(elder)) if (OverworldWood.chore(q) && q.state == 2) n++;
        return n;
    }

    /** One of the first jobs has been paid, and another is left: the ground trembles as the player goes on their way. */
    static void jobPaid() {
        toNext = Math.min(toNext, AFTER_JOB);
    }

    /** The quiet's tremors: small ones, now and then, a little harder and longer with each job done. Nothing is said of them on screen. */
    private static void trembles(Game g, float dt) {
        if (trembleIn != g.level) {
            trembleIn = g.level;
            toNext = FIRST;
            trembling = 0f;
        }
        if (dt <= 0f || g.player.hp <= 0) return;
        if (trembling > 0f) {
            trembling -= dt;
            float k = Math.max(0f, trembling / trembleFor);
            g.player.shake(trembleHard * (float) Math.sin(Math.PI * Math.min(1f, 0.15f + k * 0.85f)));
            return;
        }
        toNext -= dt;
        if (toNext <= 0f) tremble(jobsPaid(g.level));
    }

    /** One tremor, as hard as so many jobs done make it. */
    static void tremble(int jobs) {
        trembleFor = trembling = 1.6f + 0.35f * jobs;
        trembleHard = 0.7f + 0.3f * jobs;
        toNext = BETWEEN * (1f + (float) Math.random());
        trembled++;
        Audio.playSound("break/earthquake1.mp3", 0.16f + 0.07f * jobs, 0.75f);
        Main.log(String.format(Locale.ROOT, "the ground trembles: %.1f for %.1f seconds, the next in %.0f", trembleHard, trembleFor, toNext));
    }

    /**
     * The tablet has been taken from the hill (or, in a land whose elder never asks for it, the last of his first jobs handed in): the
     * quiet is over, and the ground begins to shake, watched from the hill by whoever stands there. Outdoors, once; nothing
     * past the first act.
     */
    static void choresDone(Game g) {
        Record r = g == null ? null : changing(g.level);
        if (r == null || r.act != QUIET || r.step != 0) return;
        r.act = SPLIT;
        r.step = SHAKING;
        write(g, r);
        clockIn = g.level;
        clock = 0f;
        rumbled = 0f;
        Audio.playSound("break/earthquake1.mp3", 0.6f, 0.9f);
        shouted = false;
        if (!OverworldScene.begin(g)) Game.ShowMessage("The ground is shaking.", 4f, 1f);
        Main.log("the day the ground split: the shaking begins");
    }

    /**
     * The day the ground split, all of it at once and without the wait (a test's hurry; the event's own turns take it a
     * step at a time): the cave mouths open, the castle rises, the beasts come up, the looters come.
     */
    static void event(Game g) {
        choresDone(g);
        Record r = g == null ? null : record(g.level);
        if (r == null || r.step < SHAKING || r.step >= OVER) return;
        if (r.step < SPLIT_DONE) split(g);
        if (record(g.level).step < RAID) raid(g);
        r = changing(g.level);
        r.step = OVER;
        write(g, r);
        applyFog(g.level, TURNED);
        Main.log("the day the ground split: over (all at once)");
    }

    /** The ground splits: the mouths by the town open together, the lairs' creatures come up, the sky turns, the castle rises. */
    private static void split(Game g) {
        Record r = changing(g.level);
        if (r == null || r.step >= SPLIT_DONE) return;
        Game.flash(Color.WHITE, OverworldScene.on() ? 14 : 110);
        g.player.shake(9f);
        Audio.playSound("break/earthquake2.mp3", 1f);
        Audio.playSound("explode.mp3", 0.7f, 0.7f);
        int[] woke = OverworldCreatures.wake(g);
        // They leave the player be until the elder has told of the day (setAct): the looters are enough.
        int held = OverworldCreatures.hold(g.level, true);
        List<String> opened = OverworldOpenings.openNear(g);
        look(g.level, TURNED);
        // The pieces of the map are built again once, for the mouths and for the new light of the sky on the ground.
        g.level.isDirty = true;
        g.level.rendererDirty = true;
        r.act = Math.max(r.act, SPLIT);
        r.step = SPLIT_DONE;
        write(g, r);
        clock = Math.max(clock, SHAKE);
        // The castle rises now, over some seconds (its own turn: nothing of it is made here); in a land with no hill, none does.
        OverworldCastle.stage(g, 0);
        // The castle rises now, seen from wherever they stand: no window before it, and no word over it for who watches from the hill.
        OverworldQuests.shut();
        if (!OverworldScene.on()) Game.ShowMessage("The ground splits.", 1.2f, 1f);
        Main.log("the day the ground split: " + opened.size() + " mouths by the town opened (" + String.join(", ", opened) + "), " + woke[1] + " creatures come up in " + woke[0] + " lairs (" + held + " held back), the sky turned");
    }

    /** What the event last told the player, for the dev requests. */
    static String said = "";

    /** A little after: looters in the town, the elder's shout, and the board opened. */
    private static void raid(Game g) {
        Record r = changing(g.level);
        if (r == null || r.step >= RAID) return;
        int put = looters(g);
        boolean board = OverworldBoard.opens(g.level);
        r.step = RAID;
        write(g, r);
        truce = Math.max(truce, WARNING);   // the shout is heard before any of them turns
        // On screen and not in a window: the looters are about, and the elder's own window may still be open.
        OverworldCastle.Record castle = OverworldCastle.record(g.level);
        String rising = castle == null ? "" : "A castle rises to the " + OverworldQuests.way(castle.x - trigger(g.level).x, castle.y - trigger(g.level).y) + ".\n";
        // Out on the hill nothing is written over the castle, and the shout is heard on coming back (shout).
        shouted = !OverworldScene.on() || put == 0;
        said = "The old ways under the hills have opened.\n" + rising + (put > 0 ? SHOUT : "The elder shouts: \"Arm yourself! Nothing will be as it was.\"");
        if (!OverworldScene.on()) Game.ShowMessage(said, 8f, 1f);
        Main.log("the day the ground split: " + put + " looters in the town, the board " + (board ? "opened" : "as it was") + (OverworldScene.on() ? "; not told yet: " : "; told: ") + said.replace('\n', ' '));
    }

    private static final String SHOUT = "The elder shouts: \"Looters! In the square! Arm yourself!\"";
    /** Whether the elder's shout has been heard (since the game was started: a load on the way back has it heard again). */
    private static boolean shouted;

    private static boolean inTown(Game g) {
        Trigger t = trigger(g.level);
        return t != null && Math.hypot(g.player.x - t.x, g.player.y - t.y) < 26;
    }

    /** The elder has told the player of the looters to their face: he does not shout it after. */
    static void heard() {
        shouted = true;
    }

    /** The player coming back to the town with the looters in it still: the elder's shout, once. */
    private static void shout(Game g) {
        if (shouted || OverworldScene.on() || !inTown(g) || Game.messageTimer > 0f) return;   // (what is on screen is read first)
        shouted = true;
        if (looting(g.level) == 0) return;
        truce = Math.max(truce, WARNING);
        Game.ShowMessage(SHOUT, 6f, 1f);
        Main.log("told: " + SHOUT);
    }

    /** The castle stands, and the player's eye is their own again (OverworldScene): now what it was, and what to do. */
    static void watched(Game g) {
        boolean carried = OverworldBoard.count(g.player, OverworldWood.TABLET) > 0;
        String now = "The old ways under the hills have opened.\n" + (carried ? "Take the tablet back to the elder." : "Go back to the elder.");
        Game.ShowMessage(now, 7f, 1f);
        Main.log("told: " + now.replace('\n', ' '));
    }

    /**
     * How many places by the town there are to lay to rest: four, but for the odd land (one in a few hundred) where one of
     * its ways down had no room, and there are three.
     */
    static int places(Level level) {
        OverworldOpenings.Record o = OverworldOpenings.record(level);
        return o == null || o.near.isEmpty() ? WARDS : Math.min(WARDS, o.near.size());
    }

    /**
     * A place has been laid to rest: both of its quests are paid (key: its entrance's travel path as the land was made).
     * It is counted, one more of the castle's wards breaks (OverworldCastle.stage; with fewer places than wards, the first
     * breaks what the missing ones would have), and at the last the castle's gate is open and the last act begins. Outdoors (the elder's, as he pays). The stage it made, or 0 if it was at rest already.
     */
    static int rested(Game g, String key) {
        Record r = g == null ? null : changing(g.level);
        if (r == null || key == null || r.rested.contains(key) || r.rested.size() >= WARDS) return 0;
        r.rested.add(key);
        int places = places(g.level);
        r.stage = Math.min(WARDS, r.rested.size() + WARDS - places);
        if (r.stage >= WARDS) r.act = CASTLE;
        write(g, r);
        String name = name(g.level, key);
        boolean castle = OverworldCastle.record(g.level) != null;
        Main.log("laid to rest: " + name + " (" + key + "), " + r.rested.size() + " of " + places + (r.stage >= WARDS && castle ? "; the castle's gate is open" : ""));
        OverworldCastle.stage(g, r.stage);
        String more = pockets(g, r);
        Game.ShowMessage(name + " is laid to rest.\n" + (r.stage >= WARDS && castle ? "The castle's gate is open." : r.rested.size() + " of " + places + ".") + (more.isEmpty() ? "" : "\n" + more), 7f, 1f);
        return r.stage;
    }

    /**
     * The castle's lord is slain and the elder told (in a land with no castle, the fourth place laid to rest): the story
     * ends. The sky clears, the castle is made the town's, and the card is shown once the elder's window is shut. Outdoors.
     */
    static void ending(Game g) {
        Record r = g == null ? null : changing(g.level);
        if (r == null || r.ended) return;
        r.ended = true;
        write(g, r);
        g.player.seenMessages.put(CARD, "1");   // kept until it is shown, over a save too
        cardWait = 0;
        Game.flash(Color.WHITE, 90);
        look(g.level, CALM);
        OverworldCastle.ours(g);
        g.level.isDirty = true;
        g.level.rendererDirty = true;
        Main.log("the story's ending: the sky clears");
    }

    private static int cardWait;
    /** The card last shown, for the dev requests. */
    static String cardSaid = "";

    /** The ending's card: a little after the elder's window is shut, in the game's message window, a page at a time. */
    private static void card(Game g) {
        if (OverlayManager.instance == null || OverlayManager.instance.current() != null || g.getShowingMenu()) {
            cardWait = 0;
            return;
        }
        if (++cardWait < 45 || g.player.hp <= 0) return;
        Player p = g.player;
        p.seenMessages.remove(CARD);
        boolean castle = !p.seenMessages.containsKey(NO_CASTLE);
        Map<String, Integer> c = OverworldLog.counts(p);
        int quests = c.getOrDefault("elder", 0) + c.getOrDefault("board", 0), falls = c.getOrDefault("falls", 0);
        Array<String> lines = new Array<String>();
        lines.add("The Sky Clears\n" + (castle ? "The lord of the castle is slain, and his dead lie down. The ground is still, for the first time since the day it split."
                : "The old places by the town are laid to rest, and nothing rose from the hills. The ground is still, for the first time since the day it split."));
        lines.add((castle ? "In the town they take the shutters down. Some go up the hill with torches, and by nightfall there are lights in the castle." : "In the town they take the shutters down, and the lantern is lit at the gate.")
                + " You came here a stranger, looking for work.");
        lines.add(quests + (quests == 1 ? " quest done" : " quests done") + (falls > 0 ? ", and " + (falls == 1 ? "one fall" : falls + " falls") + " got up from" : "") + ". They will tell of it here for a hundred years.");
        lines.add("The land is open to you still: the board has its notices, and the far ways go deeper.");
        cardSaid = lines.toString(" / ");
        Main.log("the ending's card: " + cardSaid);
        try {
            MessageOverlay message = new MessageOverlay(lines, null, null);
            message.pausesGame = false;   // the sky goes on clearing behind it
            OverlayManager.instance.push(message);
        } catch (Throwable problem) {
            Game.ShowMessage("The sky clears.", 6f, 1f);
        }
    }

    // ---- the looters

    /** The looters alive in a level. */
    static List<Monster> looters(Level level) {
        List<Monster> out = new ArrayList<Monster>();
        for (int ei = 0; level != null && ei < level.entities.size; ei++) {
            Entity e = level.entities.get(ei);
            if (e instanceof Monster && LOOTER.equals(e.id) && e.isActive && ((Monster) e).hp > 0) out.add((Monster) e);
        }
        return out;
    }

    /** How many looters are about in the town still (one that has wandered off into the land is no longer the town's trouble). */
    static int looting(Level level) {
        Trigger t = trigger(level);
        int n = 0;
        if (t != null) for (Monster m : looters(level)) if (Math.hypot(m.x - t.x, m.y - t.y) < 24) n++;
        return n;
    }

    /** The places by the town whose quests of the elder's are all paid and that are not laid to rest yet: key and name, nearest first. */
    static List<String[]> toRest(Game g, List<OverworldQuests.Quest> chain) {
        List<String[]> out = new ArrayList<String[]>();
        Record r = record(g.level);
        OverworldOpenings.Record o = OverworldOpenings.record(g.level);
        if (r == null || o == null) return out;
        for (String[] s : o.near) {
            boolean asked = false, left = false;
            for (OverworldQuests.Quest q : chain) if (s[0].equals(q.key)) {
                asked = true;
                left |= q.state < 2;
            }
            if (asked && !left && !r.rested.contains(s[0])) out.add(new String[] {s[0], s[1]});
        }
        return out;
    }

    /**
     * Puts the looters in the town: the game's thieves at level 1, on the cobbles of the square and the first of its
     * streets, 7 squares or more from the player where there is room (the nearest such first, so they are in the square
     * and not off down a street), apart from each other. They are not the player's enemy yet (the game's own word for
     * it, saved with them): they turn on the player when one is struck or the player comes near (watchLooters). How many
     * were put.
     */
    private static int looters(Game g) {
        Level level = g.level;
        MonsterManager mm = Game.GetMonsterManager();
        if (mm == null) return 0;
        int put = 0;
        for (int[] s : places(g)) {
            if (put >= LOOTERS) break;
            Monster m = mm.GetMonster(OverworldQuests.THEME, "THIEF");
            if (m == null) return put;
            m.x = s[0] + 0.5f;
            m.y = s[1] + 0.5f;
            m.z = level.getTile(s[0], s[1]).getFloorHeight(m.x, m.y) + 0.5f;
            m.Init(level, 1);
            if (!m.isActive) continue;
            m.id = LOOTER;
            m.hostile = false;
            level.SpawnEntity(m);
            put++;
        }
        return put;
    }

    /** Squares of the town's square and first streets for looters to stand in, best first: 7 or more from the player and the nearest such, then nearer ones, 2.5 apart. */
    private static List<int[]> places(Game g) {
        Level level = g.level;
        Trigger t = trigger(level);
        List<int[]> used = new ArrayList<int[]>();
        if (t == null) return used;
        int tx = (int) Math.floor(t.x), ty = (int) Math.floor(t.y);
        float ground = t.z + 50f;
        final Player p = g.player;
        List<int[]> spots = new ArrayList<int[]>();
        for (int dy = -8; dy <= 8; dy++) for (int dx = -8; dx <= 8; dx++) {
            boolean square = Math.abs(dx) <= OverworldTown.SQUARE && Math.abs(dy) <= OverworldTown.SQUARE, street = Math.abs(dx) <= 1 || Math.abs(dy) <= 1;
            if (!square && !street) continue;
            Tile tile = level.getTileOrNull(tx + dx, ty + dy);
            if (tile == null || tile.blockMotion || tile.renderSolid || Math.abs(tile.getFloorHeight(tx + dx + 0.5f, ty + dy + 0.5f) - ground) > 0.3f) continue;
            if (OverworldCamp.round(tx + 0.5f, ty + 0.5f, tx + dx + 0.5f, ty + dy + 0.5f)) continue;
            if (OverworldTown.stands(level, tx + dx + 0.5f, ty + dy + 0.5f, 0.35f)) continue;
            spots.add(new int[] {tx + dx, ty + dy});
        }
        for (float far = 7f; far >= 3f && used.size() < 3 * LOOTERS; far -= 2f) {
            final float least = far;
            List<int[]> from = new ArrayList<int[]>();
            for (int[] s : spots) if (Math.hypot(s[0] + 0.5f - p.x, s[1] + 0.5f - p.y) >= least) from.add(s);
            from.sort((a, b) -> Double.compare(Math.hypot(a[0] + 0.5f - p.x, a[1] + 0.5f - p.y), Math.hypot(b[0] + 0.5f - p.x, b[1] + 0.5f - p.y)));
            for (int[] s : from) {
                boolean close = false;
                for (int[] u : used) close |= Math.hypot(u[0] - s[0], u[1] - s[1]) < 2.5;
                if (!close) used.add(s);
            }
        }
        return used;
    }

    /**
     * The looters turn on the player, all of them, when one has been struck (the game makes that one an enemy) or the
     * player comes near one; coming near does not count for a little while after a death (calm).
     */
    private static void watchLooters(Game g) {
        List<Monster> all = looters(g.level);
        boolean turn = false, waiting = false;
        for (Monster m : all) {
            turn |= m.hostile || truce <= 0f && Math.hypot(m.x - g.player.x, m.y - g.player.y) < NEAR;
            waiting |= !m.hostile;
        }
        if (!turn || !waiting) return;
        for (Monster m : all) m.hostile = true;
        Main.log("the looters turn on the player (" + all.size() + ")");
    }

    /**
     * The player has woken after a death (OverworldDeath): the looters leave them be again, as they did at first, and
     * for a little while even close by, so the town's fire beside the square is not a place to be killed at over and over.
     * Any that stood round the fire is put back in the square, away from it: they gather where the player fell, and one
     * woke inside a thief and could not get out. What had followed the player there from its lair goes back to it.
     */
    static void calm(Game g) {
        if (act(g) == 0) return;
        Level level = g.level;
        int home = OverworldCreatures.sendHome(level, g.player.x, g.player.y);
        if (home > 0) Main.log("the player wakes: " + home + " beasts that had followed them go back to their lairs");
        List<Monster> all = looters(level);
        if (all.isEmpty()) return;
        int moved = 0;
        List<int[]> places = null;
        for (Monster m : all) {
            m.hostile = false;
            m.alerted = false;
            if (Math.hypot(m.x - g.player.x, m.y - g.player.y) >= NEAR) continue;
            if (places == null) places = places(g);
            int[] to = null;
            for (int[] s : places) {
                boolean taken = false;
                for (Monster o : all) taken |= o != m && Math.hypot(o.x - s[0] - 0.5f, o.y - s[1] - 0.5f) < 2;
                if (!taken && to == null) to = s;
            }
            if (to == null) continue;
            OverworldCreatures.move(level, m, to[0], to[1]);
            moved++;
        }
        truce = TRUCE;
        Main.log("the looters leave the woken player be (" + all.size() + ", " + moved + " put back in the square)");
    }

    // ---- the sky

    /** A sky: the game's picture for it, the light it gives the ground, and the fog's colour, start and end. */
    private static final class Look {
        final String picture;
        final float[] light, fog;

        Look(String picture, float[] light, float[] fog) {
            this.picture = picture;
            this.light = light;
            this.fog = fog;
        }
    }

    /**
     * The quiet's sky is the game's evening one, blue over a red horizon; the sky after the ground splits is
     * night (OverworldLand.make's own figures); and at the split itself the fog
     * turns dark, but no nearer (STORM: its light is the colour the sky's picture is dimmed to): the castle has to be seen
     * through it from the hill.
     */
    private static final Look CALM = new Look("sky2.png", new float[] {0.80f, 0.74f, 0.72f}, new float[] {0.32f, 0.27f, 0.44f, 16f, 58f}),
            TURNED = new Look("sky.png", new float[] {0.62f, 0.66f, 0.85f}, new float[] {0.30f, 0.09f, 0.22f, 14f, 58f}),
            STORM = new Look("", new float[] {0.30f, 0.16f, 0.16f}, new float[] {0.13f, 0.04f, 0.06f, 11f, 64f});

    /** Gives a level a sky and its light, kept and saved by the game. (Its ground is lit by it as its pieces are built.) */
    private static void look(Level level, Look look) {
        if (level.skybox == null || !look.picture.equals(level.skybox.textureFile)) level.skybox = new DrawableMesh("meshes/sky.obj", look.picture);
        level.skyLightColor.set(look.light[0], look.light[1], look.light[2], 1f);
        OverworldTown.light(level, look == TURNED);
        if (Game.instance != null && Game.instance.level == level) GlRenderer.skybox = level.skybox;
    }

    private static void applyFog(Level level, Look look) {
        fog(level, look.fog[0], look.fog[1], look.fog[2], look.fog[3], look.fog[4]);
    }

    /** Sets a level's fog, and the game's own copy of it if this is the level it is drawing. */
    private static void fog(Level level, float r, float g, float b, float start, float end) {
        level.fogColor.set(r, g, b, 1f);
        level.fogStart = start;
        level.fogEnd = end;
        if (Game.instance != null && Game.instance.level == level) {
            GlRenderer.fogColor.set(level.fogColor);
            GlRenderer.fogStart = start;
            GlRenderer.fogEnd = end;
        }
    }

    /** The sky drawn darker for a while: the game's own sky's mesh and picture, with a colour of ours in place of white. */
    private static final class Dimmed extends DrawableMesh {
        final Color tint = new Color(1f, 1f, 1f, 1f);

        Dimmed(String picture) {
            super("meshes/sky.obj", picture);
        }

        @Override
        public void draw(PerspectiveCamera camera, Color color, ShaderInfo shader, float fogStart, float fogEnd, Color fogColor, float time) {
            super.draw(camera, tint, shader, fogStart, fogEnd, fogColor, time);
        }
    }

    private static Dimmed dimmed;
    /** How dark the sky was last drawn (1: as it is), for the dev requests. */
    static float dim = 1f;

    private static float smooth(float k) {
        k = Math.max(0f, Math.min(1f, k));
        return k * k * (3f - 2f * k);
    }

    /**
     * The sky's and the fog's turn. While the ground shakes, the fog goes from the quiet's to the storm's and the sky
     * darkens with it; after the split they come out of the storm into the night, over the time until it is over; at any
     * other time the fog is brought the rest of the way to what the land's sky asks for (after the ending, the quiet's
     * again). The level's own sky is never the dimmed one, so a game saved in the middle keeps the game's.
     */
    private static void sky(Level level, Record r, float dt) {
        Look want = r.step >= SPLIT_DONE && !r.ended ? TURNED : CALM;
        float dark = 0f;   // how far into the storm
        if (r.step == SHAKING) dark = smooth(clock / SHAKE);
        else if (r.step == SPLIT_DONE || r.step == RAID) dark = 1f - smooth((clock - SHAKE) / CLEARED);
        if (r.step >= SHAKING && r.step < OVER) {
            float[] a = want.fog, b = STORM.fog;
            fog(level, a[0] + (b[0] - a[0]) * dark, a[1] + (b[1] - a[1]) * dark, a[2] + (b[2] - a[2]) * dark, a[3] + (b[3] - a[3]) * dark, a[4] + (b[4] - a[4]) * dark);
        } else {
            // The rest of the way, a share each frame (the ending's clearing, and a level saved part of the way).
            float[] to = want.fog;
            float gap = Math.abs(level.fogColor.r - to[0]) + Math.abs(level.fogColor.g - to[1]) + Math.abs(level.fogColor.b - to[2]) + Math.abs(level.fogStart - to[3]) / 20f + Math.abs(level.fogEnd - to[4]) / 20f;
            if (gap > 0f) {
                float k = gap < 0.01f ? 1f : Math.min(1f, dt * 0.7f);
                fog(level, level.fogColor.r + (to[0] - level.fogColor.r) * k, level.fogColor.g + (to[1] - level.fogColor.g) * k, level.fogColor.b + (to[2] - level.fogColor.b) * k,
                        level.fogStart + (to[3] - level.fogStart) * k, level.fogEnd + (to[4] - level.fogEnd) * k);
            }
        }
        dim = 1f - dark;
        if (dark > 0.004f && level.skybox != null) {
            if (dimmed == null || !String.valueOf(level.skybox.textureFile).equals(dimmed.textureFile)) dimmed = new Dimmed(level.skybox.textureFile);
            float[] s = STORM.light;
            dimmed.tint.set(1f + (s[0] - 1f) * dark, 1f + (s[1] - 1f) * dark, 1f + (s[2] - 1f) * dark, 1f);
            GlRenderer.skybox = dimmed;
        } else if (dimmed != null && GlRenderer.skybox == dimmed) GlRenderer.skybox = level.skybox;
    }

    // ---- the quest log's page

    /** The story so far, for the quest log's page: a heading and what to tell under it. Read from the player, so anywhere. */
    static String[] page(Player p) {
        String[] page = told(p);
        page[1] += OverworldStore.page(p);
        return page;
    }

    private static String[] told(Player p) {
        int act = act(p);
        if (ended(p)) return new String[] {"The Sky Clears", p.seenMessages.containsKey(NO_CASTLE) ? "All the places by the town are laid to rest. The ground is still, and the sky over the town is clear again."
                : "The lord of the castle is slain, and the sky over the town is clear again. The castle on the hill is the town's now, and yours. " + (OverworldDeath.wakes(p) ? "A fire burns before its gate to rest by." : "Its torches are lit.")};
        if (act <= QUIET) return new String[] {"A Quiet Town", "You came to this town a stranger, looking for work. It is a quiet place: the elder in the square has odd jobs for a newcomer, and nothing has troubled anyone here in years. Though now and then, these last days, the ground trembles."};
        if (act == SPLIT) return new String[] {"The Day the Ground Split", "You lifted a tablet from before the old stones, and the ground shook and split. The old ways under the hills are open, the sky has turned, and looters came into the town in the uproar. See them off, and speak to the elder."};
        boolean castle = !p.seenMessages.containsKey(NO_CASTLE);
        if (act == UPROAR) return new String[] {"The Uproar", "The old ways under the hills are open. Beasts have come up into the land, and the town's keepsakes were carried down. " + (castle ? "A castle has risen out of the hill, held shut by four wards. " : "")
                + "Each of the places by the town is laid to rest when both of the elder's tasks there are done" + (castle ? ", and each one laid to rest breaks a ward." : ".")};
        if (!castle) return new String[] {"The Old Places", "All the places by the town are laid to rest, and what was slain there stays down."};
        return new String[] {"The Castle", "All the places by the town are laid to rest. The last ward is broken, and the castle's gate stands open. "
                + (lordSlain(p) ? "Its lord is slain, and what fell there stays down. Tell the elder." : "Its lord sits at the top of it, among his dead: the elder has asked you to slay him.")};
    }

    // ---- dev

    /**
     * /story[?act=N][&tremble=1][&event=1|2][&looters=kill|turn][&rest=K][&end=1]: where the story is (the land's record, the
     * line on the player), the event's step and clock, the looters, the
     * sky and fog as they are drawn, the quest log's page, and the kit this run's new Adventure was given. First, outdoors:
     * tremble=1 has the ground tremble as before the day; act=N sets the act; event=1 begins the event as the tablet taken does (choresDone), event=2 does all that is
     * left of it at once; looters=kill kills them by the game's own blow from the player, looters=turn turns them on the
     * player; rest=K lays the K-th place by the town to rest (0 the nearest) as the elder does; end=1 is the ending.
     */
    static String info(Game g, int act, int event, String looters, int rest, boolean end) {
        boolean outdoors = Overworld.named(g.level);
        boolean set = act > 0 && setAct(g, act);
        String did = "";
        if (outdoors && event == 1) {
            choresDone(g);
            did = "begun";
        } else if (outdoors && event >= 2) {
            event(g);
            did = "done at once";
        }
        if (outdoors && "kill".equals(looters)) {
            int killed = 0;
            for (Monster m : looters(g.level)) {
                for (int blow = 0; blow < 20 && m.hp > 0; blow++) m.hit(0f, 0f, Math.max(1, m.hp) + 20, 0f, Weapon.DamageType.PHYSICAL, g.player);
                if (m.hp <= 0) killed++;
            }
            did += (did.isEmpty() ? "" : ", ") + killed + " looters killed";
        } else if (outdoors && "turn".equals(looters)) for (Monster m : looters(g.level)) m.hostile = true;
        if (outdoors && rest >= 0) {
            OverworldOpenings.Record o = OverworldOpenings.record(g.level);
            int stage = o == null || rest >= o.near.size() ? -1 : rested(g, o.near.get(rest)[0]);
            did += (did.isEmpty() ? "" : ", ") + "laid to rest: stage " + stage;
        }
        if (outdoors && end) {
            ending(g);
            did += (did.isEmpty() ? "" : ", ") + "ended";
        }
        Record r = record(g.level);
        Trigger t = outdoors ? trigger(g.level) : null;
        StringBuilder out = new StringBuilder("{\"outdoors\":").append(outdoors);
        out.append(",\"act\":").append(act(g));
        out.append(",\"record\":").append(t == null ? "null" : DevServer.quote(String.valueOf(t.triggerValue)));
        out.append(",\"rested\":[");
        for (int i = 0; r != null && i < r.rested.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(r.rested.get(i)));
        out.append("],\"stage\":").append(r == null ? 0 : r.stage);
        out.append(",\"step\":").append(r == null ? 0 : r.step).append(",\"ended\":").append(r != null && r.ended).append(String.format(Locale.ROOT, ",\"clock\":%.2f", clock));
        out.append(String.format(Locale.ROOT, ",\"trembled\":%d,\"scene\":%b,\"scenes\":%d,\"sceneLasted\":%.1f,\"message\":%s", trembled, OverworldScene.on(), OverworldScene.shown, OverworldScene.lasted, DevServer.quote(Game.messageTimer > 0f ? Game.message.toString(" / ") : "")));
        out.append(",\"did\":").append(DevServer.quote(did)).append(",\"said\":").append(DevServer.quote(said));
        out.append(",\"card\":").append(DevServer.quote(cardSaid)).append(",\"cardWaiting\":").append(g.player.seenMessages.containsKey(CARD)).append(",\"lordSlain\":").append(lordSlain(g.player));
        out.append(",\"player\":").append(g.player.seenMessages.get(STORY) == null ? "null" : DevServer.quote(g.player.seenMessages.get(STORY)));
        if (act > 0) out.append(",\"set\":").append(set);
        out.append(",\"restedPlaces\":[");
        List<String[]> places = restedPlaces(g.player);
        for (int i = 0; i < places.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(places.get(i)[1]));
        String[] page = page(g.player);
        out.append("],\"page\":[").append(DevServer.quote(page[0])).append(',').append(DevServer.quote(page[1])).append(']');
        if (outdoors) {
            out.append(",\"looters\":[");
            List<Monster> all = looters(g.level);
            for (int i = 0; i < all.size(); i++) {
                Monster m = all.get(i);
                out.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "{\"name\":%s,\"at\":[%.1f,%.1f],\"level\":%d,\"hp\":%d,\"enemy\":%b,\"alerted\":%b,\"from\":%.1f}", DevServer.quote(String.valueOf(m.name)), m.x, m.y, m.level + 1, m.hp, m.hostile, m.alerted,
                        Math.hypot(m.x - g.player.x, m.y - g.player.y)));
            }
            Level level = g.level;
            out.append(String.format(Locale.ROOT, "],\"shake\":%.2f,\"sky\":{\"picture\":%s,\"drawn\":%s,\"dim\":%.2f,\"fog\":[%.3f,%.3f,%.3f],\"fogStart\":%.1f,\"fogEnd\":%.1f,\"drawnFog\":[%.3f,%.3f,%.3f],\"drawnFogEnd\":%.1f,\"light\":[%.2f,%.2f,%.2f]}",
                    g.player.screenshakeAmount, DevServer.quote(level.skybox == null ? "" : level.skybox.textureFile), DevServer.quote(GlRenderer.skybox == null ? "" : GlRenderer.skybox.textureFile + (GlRenderer.skybox == dimmed ? " dimmed" : "")), dim,
                    level.fogColor.r, level.fogColor.g, level.fogColor.b, level.fogStart, level.fogEnd, GlRenderer.fogColor.r, GlRenderer.fogColor.g, GlRenderer.fogColor.b, GlRenderer.fogEnd,
                    level.skyLightColor.r, level.skyLightColor.g, level.skyLightColor.b));
        }
        return out.append(",\"kit\":").append(DevServer.quote(OverworldKit.last)).append(",\"has\":").append(OverworldKit.has(g.player)).append('}').toString();
    }
}
