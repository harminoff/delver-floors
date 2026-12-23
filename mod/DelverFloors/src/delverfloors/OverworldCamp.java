package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Light;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.managers.EntityManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The fire in the town's square and the ones who sit round it: those of the game's own camp, where a game of Delver
 * begins, each at the side of the fire they have there. The scholar is the town's elder (OverworldTown); the guitar player
 * is Old Tam; Joff has two of his crates and a candle; the mage sits before a log; Samson lies asleep a little way off; and
 * one log is left empty, for the player. They are the game's people, asked for by its names for them, with words of ours,
 * which change as the story goes on.
 *
 * They stay where they are when the looters come: Old Tam stops playing, and Samson lifts his head and keeps it up. Once
 * the castle is the town's, Old Tam, Joff and Samson are before its gate (OverworldCastle), and the mage and
 * the elder keep this one. People and words are saved with the land; the rest is worked out from the story each time.
 */
final class OverworldCamp {
    /** Someone's place to speak to them, and the one who is seen there (Old Tam is OverworldTown.MUSICIAN). */
    private static final String TALK = "dfo-camp-talk-", SEEN = "dfo-camp-";
    /** From the middle of the town's record square: where the fire is. */
    static final float X = 1.4f, Y = 2.5f;
    /** Where the player wakes, from the fire: the open side, between the elder and Joff. */
    static final float WAKE_X = 0.1f, WAKE_Y = -0.95f;
    /** How far from the fire is theirs: no looter is put there. */
    private static final float ROUND = 2.1f;

    /** One of them: the game's name for them, ours, where they sit (from the fire, x east, y south), and their words. */
    private static final class One {
        final String of, name, use;
        final float x, y;
        /** In the quiet, once the ground has split, with the castle's gate open, when it is over, and with looters about. */
        final String[][] says;

        One(String of, String name, String use, float x, float y, String[]... says) {
            this.of = of;
            this.name = name;
            this.use = use;
            this.x = x;
            this.y = y;
            this.says = says;
        }
    }

    private static String[] of(String... a) {
        return a;
    }

    private static final int TAM = 0, SAMSON = 3;

    private static final One[] ROUND_IT = {
        new One("Guitar", "", "Listen to Old Tam", 1.23f, 0.13f,
            of("Old Tam nods to you and plays the tune again from the beginning.",
               "You ask for the ninth song. He smiles, shakes his head, and goes on with the fourth.",
               "The tune goes round and comes back. It sounds like a road you have walked before."),
            of("It is the same tune, but he plays it lower now, and watches the sky between the notes.",
               "He has lost a string to the shaking. He plays round the place where it was."),
            of("He plays the ninth song at last. It is about a castle, and it stops before the end."),
            of("He plays, and somebody sings."),
            of("Old Tam's hand lies flat on the strings. He shakes his head at you, very slightly.")),
        new One("Joff", "Joff", "Talk to Joff", 1.31f, -1.10f,
            of("\"Pull up a log! We only stopped to sell the last of the rope. That was two winters ago.\"",
               "\"What's in the crates? Lamp oil, twine, and a cheese we don't discuss.\"",
               "\"That's Samson over there. You can pet him. He'll make out he hasn't noticed.\""),
            of("\"A week, I said. One week by the fire, and then the road. Now look at the road!\"",
               "\"Going down one of those holes? Count your potions. Then count them again on the stairs. Then come and sit with us.\"",
               "\"I had the cheese on the top crate when it shook. The cheese never moved. I think about that.\""),
            of("\"All that stone, and nobody asked me for a price.\"",
               "\"You'll be going up there, then. Sit a minute first. The castle has waited this long.\""),
            of("\"I always said you'd do it. Ask anyone. Don't ask Samson.\""),
            of("\"Don't look at me, friend. I'm a crate.\"")),
        new One("Magi", "The mage", "Talk to the mage", -0.39f, 0.88f,
            of("\"There is a hum under this town, very low. I have told them so. They think it is the bees.\"",
               "\"Sit, if you are sitting. The fire is on the point of saying something.\"",
               "\"I have carried nine books over those hills. Not one of them was any use in the rain.\""),
            of("\"I told them it was speaking. I had not thought that it would shout.\"",
               "\"The dead down there are not angry. They were woken, that is all. You would be short with people too.\""),
            of("\"Nobody forced that gate. It was let open. Remember it, when you are inside.\""),
            of("\"The hum has stopped. I find I miss it a little. You need not tell the others.\""),
            of("\"Behind me, or beside me. Not in front of me.\"")),
        new One("Samson", "", "Pet Samson", 1.45f, 1.25f,
            of("Samson lifts his head, thinks about it, and puts it down again.",
               "He is very warm, and smells of wood smoke.",
               "He makes out he hasn't noticed."),
            of("He isn't asleep. He has only got his eyes shut.",
               "He puts his head on your boot. It is heavier than you would think."),
            of("He looks at the hill for a while, and then at you."),
            of("He sighs, and goes back to sleep."),
            of("You can feel the growl in him more than hear it. It isn't for you.")),
    };

    private OverworldCamp() {
    }

    // ------------------------------------------------------------------------------------------------ with the land

    /** The fire and who is round it, with the town: middle is the middle of the town's square. The elder is put in by the town. */
    static void build(OverworldLand l, float middleX, float middleY, float g) {
        float fx = middleX + X, fy = middleY + Y;
        l.prop("Generator", "Campfire", fx, fy, g, 0f, true);
        l.level.entities.add(new Light(fx, fy, g + 0.9f, new Color(1f, 0.6f, 0.3f, 1f), 5f, false, false));
        log(l, fx - 1.30f, fy + 0.04f, g, -6f);          // the player's
        log(l, fx - 0.39f, fy + 1.32f, g, 65f);
        log(l, fx + 1.86f, fy + 0.11f, g, 181.6f);
        l.prop("Breakables", "Crate", fx + 1.84f, fy - 1.28f, g, 210f, true);
        l.prop("Breakables", "Crate", fx + 1.27f, fy - 1.82f, g, 254f, true);
        l.prop("Clutter", "Candle_2", fx + 1.80f, fy - 1.04f, g + 0.54f, 0f, false);
        for (int k = 0; k < ROUND_IT.length; k++) {
            One o = ROUND_IT[k];
            float x = fx + o.x, y = fy + o.y;
            Entity e = EntityManager.instance == null ? null : EntityManager.instance.getEntity("NPCs", o.of);
            if (e == null) continue;
            e.x = x;
            e.y = y;
            e.z = g + 0.5f;
            e.id = k == TAM ? OverworldTown.MUSICIAN : SEEN + k;
            l.level.entities.add(e);
            Trigger t = new Trigger();
            t.id = TALK + k;
            t.triggerType = Trigger.TriggerType.USE;
            t.useVerb = o.use;
            t.triggersId = null;
            t.triggerResets = true;
            t.triggerResetTime = 0.4f;
            t.hidden = true;
            t.isSolid = true;
            t.collision.set(k == SAMSON ? 0.32f : 0.25f, k == SAMSON ? 0.32f : 0.25f, k == SAMSON ? 0.45f : 0.8f);
            t.x = x;
            t.y = y;
            t.z = g + 0.5f;
            l.level.entities.add(t);
            keep(l, x, y);
        }
    }

    private static void log(OverworldLand l, float x, float y, float g, float turn) {
        Model m = new Model("meshes/log.obj");
        m.x = x;
        m.y = y;
        m.z = g + 0.5f;
        m.rotation.z = turn;
        m.isSolid = true;
        m.isDynamic = false;
        boolean across = Math.abs(Math.sin(Math.toRadians(turn))) > 0.7;
        m.collision.set(across ? 0.35f : 0.1f, across ? 0.1f : 0.35f, 0.2f);
        l.level.static_entities.add(m);
        keep(l, x, y);
    }

    /** Nothing else is put on a square of theirs. */
    private static void keep(OverworldLand l, float x, float y) {
        int i = l.sq((int) Math.floor(x), (int) Math.floor(y));
        l.blocked[i] = l.clean[i] = true;
    }

    /** Whether a place is in their ring; middle is the middle of the town's square. */
    static boolean round(float middleX, float middleY, float x, float y) {
        return Math.hypot(x - middleX - X, y - middleY - Y) < ROUND;
    }

    /** The castle is the town's: Old Tam, Joff and Samson are up at its gate now, and out of the lists here. */
    static void leave(Level level) {
        for (Array<Entity> list : Dungeon.lists(level)) for (int i = list.size - 1; i >= 0; i--) {
            String id = list.get(i).id;
            if (id == null) continue;
            boolean gone = OverworldTown.MUSICIAN.equals(id) || (TALK + TAM).equals(id);
            for (int k = 0; k < ROUND_IT.length; k++) if (k != 2) gone |= (SEEN + k).equals(id) || (TALK + k).equals(id);
            if (gone) list.removeIndex(i);
        }
        in = null;
    }

    // ------------------------------------------------------------------------------------------------ as it is played

    private static Level in;
    private static final Entity[] seen = new Entity[ROUND_IT.length];
    private static final Trigger[] talk = new Trigger[ROUND_IT.length];
    private static final int[] said = new int[ROUND_IT.length];
    private static Trigger answered;
    private static int frames;

    /** Once a frame outdoors, before the game's own turn: whoever was spoken to answers, and how they sit with looters about. */
    static void everyFrame(Game g) {
        if (in != g.level) look(g.level);
        boolean danger = OverworldFolk.danger();
        // Old Tam's hand still, and Samson's head up: his lift of it again each time it is over (while it lasts, nothing comes of asking).
        if (danger && seen[TAM] != null) seen[TAM].skipTick = true;
        if (danger && seen[SAMSON] != null && ++frames % 20 == 0) seen[SAMSON].onTrigger(null, null);
        for (int k = 0; k < talk.length; k++) {
            Trigger t = talk[k];
            if (t == null) continue;
            boolean waiting = t.getTriggerStatus() == Trigger.TriggerStatus.WAITING;
            if (waiting && answered == t) answered = null;
            if (waiting || answered == t) continue;
            answered = t;
            speak(g, k);
        }
    }

    private static void look(Level level) {
        in = level;
        answered = null;
        for (int k = 0; k < ROUND_IT.length; k++) {
            seen[k] = null;
            talk[k] = null;
        }
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e.id == null) continue;
            for (int k = 0; k < ROUND_IT.length; k++) {
                if ((k == TAM ? OverworldTown.MUSICIAN : SEEN + k).equals(e.id)) seen[k] = e;
                else if ((TALK + k).equals(e.id) && e instanceof Trigger) talk[k] = (Trigger) e;
            }
        }
    }

    /** One of them spoken to: the next of their words for how things stand. */
    private static String speak(Game g, int k) {
        One o = ROUND_IT[k];
        String[] now = o.says[OverworldFolk.danger() ? 4 : OverworldFolk.stage(g)];
        String words = now[said[k]++ % now.length];
        if (k == SAMSON && seen[k] != null) seen[k].onTrigger(null, null);
        float seconds = Math.max(3f, Math.min(6f, words.length() * 0.06f)) + 1f;
        Game.ShowMessage(OverworldFolk.wrap(o.name.isEmpty() ? words : o.name + "\n" + words, 58), seconds, 1f);
        return words;
    }

    /** /camp[?say=N]: who is round the fire, where, and the picture each shows now; say=N speaks to one. */
    static String info(Game g, int say) {
        if (in != g.level) look(g.level);
        StringBuilder out = new StringBuilder("{\"stage\":").append(OverworldFolk.stage(g)).append(",\"danger\":").append(OverworldFolk.danger()).append(",\"round\":[");
        List<String> rows = new ArrayList<String>();
        for (int k = 0; k < ROUND_IT.length; k++) {
            Entity e = seen[k];
            boolean here = e != null && g.level.entities.contains(e, true), speaks = talk[k] != null && g.level.entities.contains(talk[k], true);
            rows.add(String.format(Locale.ROOT, "{\"name\":%s,\"here\":%b,\"speaks\":%b,\"at\":[%.2f,%.2f],\"picture\":%d}", DevServer.quote(ROUND_IT[k].of), here, speaks,
                    e == null ? 0f : e.x, e == null ? 0f : e.y, e == null ? -1 : e.tex));
        }
        out.append(String.join(",", rows)).append(']');
        if (say >= 0 && say < ROUND_IT.length && talk[say] != null) out.append(",\"said\":").append(DevServer.quote(speak(g, say)));
        return out.append('}').toString();
    }
}
