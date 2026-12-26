package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.Audio;
import com.interrupt.dungeoneer.entities.AmbientSound;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Model;
import com.interrupt.dungeoneer.entities.Particle;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.Sprite;
import com.interrupt.dungeoneer.entities.triggers.Trigger;
import com.interrupt.dungeoneer.game.CachePools;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.gfx.drawables.DrawableSprite;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.tiles.Tile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * Who lives in the town and what they do all day: an innkeeper and two sellers at their counters, the smith's prentice at
 * the forge, a farmer, a watchman going from gate to gate, two children and a dog running about, a cat, hens in their pen,
 * and others who walk between their houses, the shops, the well and the benches. They go in and out by the doors, turn to
 * the player who comes near, and have a word when spoken to, which changes as the story goes on (OverworldStory). When the
 * ground splits and looters come they run indoors, and come out when the town is clear.
 *
 * They are the mod's own, in pictures of our own (dfo_folk.png, made by tools/town/pictures.py), and are not saved: each
 * time the land is come into they are made anew, somewhere on their rounds. Where they may go is from the town's record
 * (OverworldTown.TOWN), and how they get there from a grid of the town, four places to a square, with everything in it that
 * stops a body.
 */
final class OverworldFolk {
    private static final String ID = "dfo-folk-", SOUND = "dfo-folk-sound";
    /** Past this far from the middle of the town, nobody in it moves. */
    private static final float AWAY = 40f;

    private OverworldFolk() {
    }

    // ---- who

    /** What someone is, and so how they move and are pictured. */
    private static final int GROWN = 0, CHILD = 1, HEN = 2, DOG = 3, CAT = 4;
    /** How big each kind is drawn: a beast as it is, dot for dot with the grown ones. */
    private static final float[] SIZE = {1f, 0.84f, 1f, 1f, 1f};
    /** How far each goes in one of the four pictures of its walk. */
    private static final float[] STRIDE = {0.17f, 0.17f, 0.06f, 0.16f, 0.09f};
    /** What a beast at rest does, a picture at a time: 5 to 7 are its pictures at rest, 0 is stood. A hen looks and pecks;
     *  the dog breathes, and now and then its tail goes (all the time with the player by it); the cat breathes, and dozes. */
    private static final int[][] REST = {null, null, {0, 0, 6, 5, 6, 5, 0, 7, 7, 0, 6, 5}, {5, 5, 6, 6, 5, 5, 6, 6, 5, 7, 5, 7}, {5, 5, 6, 6, 5, 5, 6, 6, 5, 7, 7, 7}};
    private static final float[] RESTS = {0f, 0f, 3f, 2.5f, 1.6f};

    /** Someone of the town: the row of their pictures, their pace (squares a second), and their rounds. */
    private static final class Who {
        final String name, use;
        final int kind, row;
        final float pace;
        /** Each "what of-what seconds": a kind of place in the town's record, in which building (* any, home their own), how long there. */
        final String[] rounds;
        /** What they say: in the quiet, once the ground has split, with the castle's gate open, and when it is over. */
        final String[][] says;

        Who(String name, String use, int kind, int row, float pace, String[] rounds, String[]... says) {
            this.name = name;
            this.use = use;
            this.kind = kind;
            this.row = row;
            this.pace = pace;
            this.rounds = rounds;
            this.says = says;
        }
    }

    private static String[] of(String... a) {
        return a;
    }

    private static final Who[] TOWNSFOLK = {
        new Who("Marta", "Talk to the innkeeper", GROWN, 0, 0.8f, of("keeper inn 0"),
            of("\"Sit where you like. The stew is hot, and nobody here will ask your business twice.\"",
               "\"The elder has odd jobs going, if you want your keep. Take what they offer: nobody else is hiring.\"",
               "\"Quiet night. They are all quiet nights, here. I used to complain of it.\""),
            of("\"Every plate off the shelf, and a crack across my hearth you could lose a boot in. Sit. You look worse than the plates.\"",
               "\"I keep the door open and the lamps lit. If the way home is dark, look for them.\"",
               "\"They say things have come up out of the old places. In my cellar there are only onions. I have looked twice.\""),
            of("\"So the gate stands open. Eat something first. Nobody ever did a brave thing well on an empty stomach.\""),
            of("\"Yours is the chair by the fire. No, put your gold away. Nobody will take it in here.\"")),
        new Who("Bram", "Talk to the farmer", GROWN, 1, 0.75f, of("field * 16", "field * 14", "trough * 6", "pen * 9", "inside barn 10", "seat inn 18", "well * 5"),
            of("\"Good soil, this. My father said something was buried under it. Turnips, I told him.\"",
               "\"The wheat wants another week. The crows want it today.\"",
               "\"Mind the hens. The brown one bites.\""),
            of("\"I felt it come up through the spade. Then the whole field jumped.\"",
               "\"Look at that sky. How am I to tell when it's morning?\"",
               "\"I'll not sleep, but I'll have the harvest in. A town has to eat, split or no split.\""),
            of("\"I can see that castle from the end of my field. I plough with my back to it.\""),
            of("\"Best crop in thirty years. Whatever was buried down there, it did the ground good.\"")),
        new Who("Nell", "Talk to Nell", CHILD, 2, 1.75f, of("play * 2", "play * 1", "play * 3", "well * 2", "stand tree 4", "play * 1"),
            of("\"You can't catch me! Wick can't either, and he's the fastest.\"",
               "\"There are slimes in the pond. We're not allowed to look at them. We looked at them.\"",
               "\"That's Button. He's not lost, he's ours.\""),
            of("\"The ground went BOOM. Wick cried. I didn't.\"",
               "\"Are you going down the holes? Bring me something. Not a spider.\""),
            of("\"The castle's got a light in it. Garrick says it hasn't. It has.\""),
            of("\"I'm going to have adventures too. I've got a stick already.\"")),
        new Who("Wick", "Talk to Wick", CHILD, 3, 1.85f, of("play * 1", "play * 2", "pen * 3", "play * 1", "stand tree 5", "play * 2"),
            of("\"Are you going to have a real sword? Can I hold it? Can I hold it for a bit?\"",
               "\"Nell cheats.\"",
               "\"Garrick says he fought a troll once. He won't say who won.\""),
            of("\"I wasn't crying. It was dust.\"",
               "\"There's a castle now! It wasn't there before. Grown-ups never tell you anything.\""),
            of("\"Is there a king in it? Is he nice?\""),
            of("\"I told everybody I know you. I do know you, don't I?\"")),
        new Who("Edda", "Talk to Edda", GROWN, 4, 0.55f, of("buyer * 8", "seat * 16", "well * 7", "inside hall 12", "board * 6", "inside home 14", "flowers * 6"),
            of("\"Sixty years I've walked to this well. It gets a little farther every winter.\"",
               "\"The apples are good this week. The turnips are turnips.\"",
               "\"You've a kind face. It wants feeding.\""),
            of("\"My mother used to tell of ways under the hills. We were sent to bed for asking.\"",
               "\"I'm too old to run, so I sit. You would be surprised how often it comes to the same.\""),
            of("\"She told of a castle, too. I had hoped that one was only a story.\""),
            of("\"I should like to see the inside of it once. When they have swept.\"")),
        new Who("Garrick", "Talk to the watchman", GROWN, 5, 0.85f, of("gate * 7", "gate * 6", "gate * 7", "stand square 6", "gate * 6", "seat inn 12"),
            of("\"All's well. All's always well. I've had this spear nine years and used it for a washing line.\"",
               "\"Four gates, and I walk them all. Keep to the road after dark and you'll find one of them.\"",
               "\"Stay clear of the pond till someone sees to those slimes.\""),
            of("\"Nine years of nothing, and now this. Keep that blade where your hand can find it.\"",
               "\"They'll not get past me. That is what I tell the children. Between us, hurry.\"",
               "\"Beasts keep to their lairs if you let them be. Mostly.\""),
            of("\"The gate up there is open, and I've been told to watch it. I'm watching it. From here.\""),
            of("\"All's well. I've missed saying that.\"")),
        new Who("Lysa", "Talk to the grocer", GROWN, 6, 0.8f, of("keeper stall_food 0"),
            of("\"Apples, turnips, all from the next field! Well. All from the only field.\"",
               "\"Bram grows it, I sell it, Edda squeezes it and puts it back.\""),
            of("\"Half my crates went over when it shook. The other half are the good ones, as it happens.\"",
               "\"No carts since the ground split. We've the field and what's in the barn. It'll do.\""),
            of("\"If they've a kitchen up at that castle, tell them I deliver.\""),
            of("\"Carts on the road again! I'd forgotten what an orange smells like.\"")),
        new Who("Father Aldo", "Talk to Father Aldo", GROWN, 7, 0.65f, of("keeper hall 22", "inside hall 12", "stand elder 9", "seat * 10", "flowers * 6", "gate * 6"),
            of("\"The bell is for weddings, fires and lost sheep. We have not had a fire in years.\"",
               "\"Come in and sit whenever you like. The benches are hard, but the roof is sound.\""),
            of("\"I rang the bell when it shook, and I went on ringing until my hands gave out. I did not know what else to do.\"",
               "\"Whatever you find down there was somebody once. Be quick, and be kind if you can.\""),
            of("\"There are old names cut in the stones of that hill. I have been reading them out, evenings. Someone should.\""),
            of("\"They sleep now, all of them. Listen how still it is.\"")),
        new Who("Dunn", "Talk to the prentice", GROWN, 8, 0.8f, of("smith forge 26", "smith forge 30", "trough * 5", "inside weapons 7", "smith forge 28"),
            of("\"Mind the sparks. Bran says I'm to make forty nails before supper. This is a nail. This was a nail.\"",
               "\"It all goes to the shop in the end. If it's sharp, I made it.\""),
            of("\"No more nails. Blades, Bran says, and quick about it.\"",
               "\"The anvil walked a yard when it shook. It took four of us to walk it back.\""),
            of("\"Bring me a piece of whatever they made that gate from. Bran won't sleep until he knows.\""),
            of("\"Hinges! The castle wants two hundred hinges. I liked it better when it was haunted.\"")),
        new Who("Wynn", "Talk to the baker", GROWN, 9, 0.8f, of("keeper stall_bread 0"),
            of("\"Bread! Yesterday's is cheaper. Today's is warmer. Tomorrow's, you'll have to wait for.\"",
               "\"Rosalind's been past three times and bought one bun. I think it's the weather she likes.\""),
            of("\"The oven's cracked, but it draws better than it did. I'm not complaining. I am, a bit.\"",
               "\"Things look better over a loaf. Not much better. A bit.\""),
            of("\"I made a loaf in the shape of it. The towers came off. A good sign, I thought.\""),
            of("\"A bun with your face on it. It's meant to be your face. The currants are the eyes.\"")),
        new Who("Rosalind", "Talk to Rosalind", GROWN, 10, 0.85f, of("flowers * 9", "buyer stall_bread 7", "wash * 8", "stand listen 10", "flowers * 8", "inside home 12", "pond * 7", "inside potions 6"),
            of("\"Every window in the town, and I planted most of them. It is a small sort of fame.\"",
               "\"Old Tam knows eleven songs. Ask for the ninth.\"",
               "\"Do try the bread. Try it often. It needn't be for eating.\""),
            of("\"Something has to be in flower. It may as well be here.\"",
               "\"They still open in the evening, even under that sky. I find it helps to look at them.\""),
            of("\"There were roses on that hill before the castle came. I should like them back.\""),
            of("\"I am going to plant the whole of that courtyard. Nobody has told me I can't.\"")),
        new Who("Ansel", "Talk to the traveller", GROWN, 11, 0.75f, of("seat inn 20", "inside scrolls 8", "stand listen 12", "inside armour 8", "board * 7", "seat * 14", "gate * 6"),
            of("\"I only stopped for the night. That was in the spring.\"",
               "\"I've seen a good many towns. Most of them aren't this fond of flags.\"",
               "\"There are ruins all over those hills. Some of them have things left in them, for those who'll break a box.\""),
            of("\"I'd leave, but have you seen the road? I'll wait for you to finish.\"",
               "\"Read the board, when the elder opens it. The town pays in what it makes, and it makes good things.\""),
            of("\"I've walked past that hill a dozen times. It was a hill.\""),
            of("\"Road's clear, and I've no excuse. One more night, I think.\"")),
        // In the places the game's own Joff and mage had, now those two are by the fire (OverworldCamp). They are spoken to by
        // what the game or OverworldStore has before them: the shop on the counter, the smith's trigger.
        new Who("Isolde", "", GROWN, 16 + 1, 0.8f, of("keeper weapons 0")),
        new Who("Sabine", "", GROWN, 16 + 2, 0.7f, of("keeper potions 0")),
        new Who("Bran", "", GROWN, 16, 0.8f, of("bran * 0")),
        new Who("the first hen", "", HEN, 12, 0.5f, of("peck * 3")),
        new Who("the second hen", "", HEN, 13, 0.5f, of("peck * 4")),
        new Who("the third hen", "", HEN, 12, 0.5f, of("peck * 5")),
        new Who("the fourth hen", "", HEN, 13, 0.5f, of("peck * 2")),
        new Who("Button", "Pat the dog", DOG, 14, 2.0f, of("follow Nell 2"),
            of("He leans on your leg, and wags.", "He sniffs your boots with great interest."),
            of("He stays close to your leg. His tail is down, but it is wagging.")),
        new Who("the cat", "Stroke the cat", CAT, 15, 0.7f, of("inside barn 30", "stand tree 25", "stand square 6", "inside inn 30", "flowers * 14"),
            of("It allows this.", "It looks at you, and then at something behind you."),
            of("It allows this. Nothing under the hills has troubled it at all.")),
    };

    /** A place in the town's record: what for, of which building, where, and the way one faces there. */
    private static final class Place {
        String kind, of;
        float x, y, fx, fy;
        Person taken;
    }

    /** One of them, in the level: a thing to use, drawn as a picture that stands towards the eye. */
    static final class Person extends Trigger {
        transient Who who;
        transient Place at, going;
        transient int home;
        transient List<float[]> path = new ArrayList<float[]>();
        transient float wait, faceX = 0f, faceY = 1f, walked, held, spoke, beat, lift;
        transient int round, said, blocked;

        Person() {
            persists = false;
            hidden = false;
            artType = Entity.ArtType.sprite;
            spriteAtlas = "dfo_folk";
            triggersId = null;
            triggerResets = true;
            triggerResetTime = 0.3f;
            triggerType = Trigger.TriggerType.USE;
            shadowType = Entity.ShadowType.BLOB;
        }

        /** Whether they stand in their place for good: the grocer and the baker behind their stalls. */
        boolean keeps() {
            return who != null && who.rounds[0].endsWith(" 0") && at != null && path.isEmpty() && danger == 0;
        }

        @Override
        public void use(Player p, float projx, float projy) {
            if (who != null && who.says.length > 0) speak(Game.instance, this);
        }

        @Override
        public void updateLight(Level level) {
            color = level.getLightColorAt(x, y, z + 0.08f, null, new Color());
        }
    }

    // ---- the town as they know it

    private static Level level;
    private static final List<Person> people = new ArrayList<Person>();
    private static final List<Place> places = new ArrayList<Place>();
    private static final Random dice = new Random();
    private static float tx, ty, ground;
    private static int frames, danger;
    /** The flames on the hearths, and the first of their eight pictures. */
    private static final List<Sprite> flames = new ArrayList<Sprite>();
    private static final int FLAMES = 7;
    private static float clock;

    /** Four places to a square, this many squares either way of the middle. */
    private static final int SPAN = 16, STEPS = 4, N = 2 * SPAN * STEPS + 1;
    private static final boolean[] free = new boolean[N * N];
    private static final float[] cost = new float[N * N];
    private static final int[] from = new int[N * N];

    /** Once a frame outdoors. */
    static void everyFrame(Game g) {
        if (g.level != level) arrive(g);
        if (people.isEmpty()) return;
        // The game takes out what it doesn't save each time it saves the level.
        if (++frames % 30 == 0 && !g.level.entities.contains(people.get(0), true)) {
            for (Person p : people) if (!g.level.entities.contains(p, true)) g.level.SpawnEntity(p);
            for (Sprite f : flames) if (!g.level.entities.contains(f, true)) g.level.SpawnEntity(f);
            sounds();
        }
        if (OverlayManager.instance != null && OverlayManager.instance.shouldPauseGame()) return;
        if (Math.max(Math.abs(g.player.x - tx), Math.abs(g.player.y - ty)) > AWAY) return;
        if (frames % 15 == 0) watch(g);
        float dt = Math.min(0.1f, Gdx.graphics.getDeltaTime());
        for (int i = 0; i < people.size(); i++) live(g, people.get(i), dt);
        if (frames % 15 == 0) smith(g);
        clock += dt;
        for (int i = 0; i < flames.size(); i++) flames.get(i).tex = FLAMES + 8 * ((int) (clock * 9f + 3 * i) % 8);
    }

    private static void arrive(Game g) {
        level = g.level;
        people.clear();
        places.clear();
        flames.clear();
        danger = 0;
        Trigger record = null;
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (e instanceof Trigger && OverworldTown.TOWN.equals(e.id)) record = (Trigger) e;
        }
        if (record == null || record.triggerValue == null) return;
        long began = System.nanoTime();
        tx = record.x;
        ty = record.y;
        ground = record.z + 50f;
        for (String line : record.triggerValue.split("\n")) {
            String[] v = line.split("\\|");
            if (v.length < 6) continue;
            Place p = new Place();
            p.kind = v[0];
            p.of = v[1];
            p.x = Float.parseFloat(v[2]);
            p.y = Float.parseFloat(v[3]);
            p.fx = Float.parseFloat(v[4]);
            p.fy = Float.parseFloat(v[5]);
            if (!"pond".equals(p.kind) || water(p.x, p.y, 7)) places.add(p);     // dug outside the town in some lands: nothing to look at here
        }
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!OverworldStore.SMITH.equals(e.id)) continue;
            Place p = new Place();
            p.kind = "bran";
            p.of = "strongbox";
            p.x = e.x;
            p.y = e.y;
            p.fx = tx - e.x;
            p.fy = ty - e.y;
            places.add(p);
        }
        survey();
        List<Integer> homes = new ArrayList<Integer>();
        for (Place p : places) if ("door".equals(p.kind) && p.of.startsWith("cottage")) homes.add(house(p.of));
        for (int k = 0; k < TOWNSFOLK.length; k++) {
            Who w = TOWNSFOLK[k];
            Person p = new Person();
            p.who = w;
            p.id = ID + k;
            p.useVerb = w.use;
            p.home = homes.isEmpty() ? 0 : homes.get(k % homes.size());
            p.collision.set(w.kind == HEN ? 0.08f : 0.16f, w.kind == HEN ? 0.08f : 0.16f, w.kind == GROWN ? 0.7f : w.kind == CHILD ? 0.55f : 0.35f);
            p.isSolid = w.says.length > 0;
            p.round = dice.nextInt(w.rounds.length);
            Place first = choose(p, w.rounds[p.round]);
            for (int i = 1; first == null && i < w.rounds.length; i++) {      // somebody is there already: their next place
                p.round = (p.round + 1) % w.rounds.length;
                first = choose(p, w.rounds[p.round]);
            }
            if (first == null) {
                Main.log("the town's folk: nowhere for " + w.name + " (" + w.rounds[p.round] + ")");
                continue;
            }
            p.x = first.x;
            p.y = first.y;
            come(p, first);
            p.wait *= dice.nextFloat();
            p.tex = sheet(w);
            p.z = Math.max(ground, OverworldFooting.ground(level, p.x, p.y)) + 0.5f + p.lift;
            p.scale = SIZE[w.kind];
            p.yOffset = -0.5f * (1f - p.scale);      // with their feet on the ground
            p.drawable = new DrawableSprite(p.tex, p.artType);
            level.SpawnEntity(p);
            people.add(p);
        }
        for (Place p : places) {
            if (!"fire".equals(p.kind)) continue;
            Sprite f = new Sprite(p.x, p.y, ground + p.fx + 0.5f, FLAMES);
            f.spriteAtlas = "dfo_folk";
            f.fullbrite = true;
            f.persists = false;
            level.SpawnEntity(f);
            flames.add(f);
        }
        sounds();
        Main.log(String.format(Locale.ROOT, "the town's folk: %d of them, %d places to be, made in %.0f ms", people.size(), places.size(), (System.nanoTime() - began) / 1e6));
    }

    /**
     * What the player speaks to and walks into where Bran stands (OverworldStore's trigger) is there only while he is: put far
     * down while he is indoors, and up again once he is back and the player is not stood in his place.
     */
    private static void smith(Game g) {
        boolean there = false;
        for (Person p : people) there |= p.at != null && "bran".equals(p.at.kind) && p.path.isEmpty();
        for (int i = 0; i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!OverworldStore.SMITH.equals(e.id)) continue;
            boolean down = e.z < ground - 20f;
            if (there == !down) return;
            if (there && Math.max(Math.abs(g.player.x - e.x), Math.abs(g.player.y - e.y)) < e.collision.x + 0.25f) return;
            e.z += there ? 50f : -50f;
            return;
        }
    }

    /** Whether there is water within so many squares of a place. */
    private static boolean water(float x, float y, int far) {
        for (int dy = -far; dy <= far; dy++) for (int dx = -far; dx <= far; dx++) {
            Tile t = level.getTileOrNull((int) Math.floor(x) + dx, (int) Math.floor(y) + dy);
            if (t != null && t.data != null && t.data.isWater) return true;
        }
        return false;
    }

    /** The number a house has in the record ("cottage_red#8"). */
    private static int house(String of) {
        int k = of.indexOf('#');
        return k < 0 ? -1 : Main.number(of.substring(k + 1), -1);
    }

    /** What is heard in the town: Old Tam's guitar, and the forge's fire. */
    private static void sounds() {
        quiet("");
        for (int i = 0; danger == 0 && i < level.entities.size; i++) {
            Entity e = level.entities.get(i);
            if (!OverworldTown.MUSICIAN.equals(e.id)) continue;
            sound(e.x, e.y, "music/campfire-guitar.mp3", 0.5f, 11f);
            break;
        }
        for (Place p : places) if ("smith".equals(p.kind)) sound(p.x, p.y, "torch.mp3", 0.5f, 6f);
    }

    private static void sound(float x, float y, String file, float volume, float radius) {
        AmbientSound s = new AmbientSound(x, y, ground + 1f, file, volume, 1f, radius);
        s.id = SOUND;
        s.persists = false;
        level.SpawnEntity(s);
    }

    /** Takes out our sounds whose file begins so. */
    private static void quiet(String file) {
        for (int i = level.entities.size - 1; i >= 0; i--) {
            Entity e = level.entities.get(i);
            if (!SOUND.equals(e.id) || !(e instanceof AmbientSound) || !((AmbientSound) e).soundFile.startsWith(file)) continue;
            e.onDispose();
            level.entities.removeIndex(i);
        }
    }

    /** Whether the town is a place to be out in: every quarter of a second. */
    private static void watch(Game g) {
        // Old Tam gone to the castle, his music with him.
        if (frames % 120 == 0 && OverworldStory.ended(g.player)) {
            boolean here = false;
            for (int i = 0; i < level.entities.size; i++) here |= OverworldTown.MUSICIAN.equals(level.entities.get(i).id);
            if (!here) quiet("music/");
        }
        int step = OverworldStory.act(g) == OverworldStory.SPLIT ? OverworldStory.step(level) : 0;
        int now = step >= OverworldStory.SHAKING && (step < OverworldStory.OVER || OverworldStory.looting(level) > 0) ? 1 : 0;
        if (now == danger) return;
        danger = now;
        sounds();      // Old Tam's hand is on the strings while they are about (OverworldCamp)
        Main.log("the town's folk " + (danger > 0 ? "run indoors" : "come out again"));
        for (Person p : people) {
            if (p.who.kind == HEN) continue;
            p.held = 0f;
            // Stopped on the way, they are no longer where they set out from: someone just come out of a house would stay
            // in the street as if they were in it, and a trader on the way home would never go back to the stall.
            if (!p.path.isEmpty()) {
                if (p.going != null && p.going.taken == p) p.going.taken = null;
                p.at = p.going = null;
                p.path.clear();
            }
            p.wait = danger > 0 ? 0f : 1f + 8f * dice.nextFloat();
        }
    }

    // ---- a frame of one of them

    private static void live(Game g, Person p, float dt) {
        Who w = p.who;
        float px = g.player.x - p.x, py = g.player.y - p.y, near = (float) Math.sqrt(px * px + py * py);
        boolean speaks = w.says.length > 0;
        p.spoke = Math.max(0f, p.spoke - dt);
        boolean walking = !p.path.isEmpty();
        if (p.spoke > 0f) {
            turn(p, px, py);
            walking = false;
        } else if (walking) {
            float[] to = p.path.get(0);
            float dx = to[0] - p.x, dy = to[1] - p.y, d = (float) Math.sqrt(dx * dx + dy * dy);
            // The player in the way: a moment's pause, then past them.
            boolean met = w.kind != HEN && near < 0.55f && px * dx + py * dy > 0f;
            if (met && p.held < 1.6f && danger == 0) {
                p.held += dt;
                p.isSolid = speaks && near > 0.3f;
                turn(p, px, py);
                walking = false;
            } else {
                if (!met) p.held = Math.max(0f, p.held - 0.5f * dt);
                p.isSolid = speaks && near > 0.6f;
                float go = (danger > 0 ? w.pace : heel(p)) * (danger > 0 ? w.kind == GROWN ? 2.6f : 1.4f : 1f) * dt;
                if (d <= go) {
                    p.x = to[0];
                    p.y = to[1];
                    p.path.remove(0);
                    if (p.path.isEmpty()) come(p, p.going);
                } else {
                    p.x += dx / d * go;
                    p.y += dy / d * go;
                    turn(p, dx, dy);
                }
                p.walked += go;
            }
        } else {
            // The player pressed up against them for a moment is let by: they may be stood in a gate or a narrow way.
            p.held = near < 0.5f ? p.held + dt : 0f;
            p.isSolid = speaks && near > 0.3f && p.held < 0.9f;
            p.wait -= dt;
            boolean kept = p.keeps() && ("keeper".equals(p.at.kind) || "bran".equals(p.at.kind));
            if (p.wait <= 0f && !kept) next(p);
            else if (p.at != null && "smith".equals(p.at.kind)) {
                turn(p, p.at.fx, p.at.fy);
                strike(p, dt);
            } else if ((w.kind <= CHILD || w.kind == DOG) && near < 2.2f) turn(p, px, py);
            else if (p.at != null) turn(p, p.at.fx, p.at.fy);
        }
        if (p.at == null || !"smith".equals(p.at.kind) || !p.path.isEmpty()) p.beat = 0f;
        p.z = Math.max(ground, OverworldFooting.ground(level, p.x, p.y)) + 0.5f + (p.path.isEmpty() ? p.lift : 0f);   // the town's edge is not quite level
        picture(p, walking);
    }

    /** Their pace: at somebody's heels it is as quick as they are, and slower when it is nearly on them. */
    private static float heel(Person p) {
        if (p.going == null || !"follow".equals(p.going.kind)) return p.who.pace;
        for (Person o : people) {
            if (!o.who.name.equals(p.going.of) || o.path.isEmpty()) continue;
            float d = (float) Math.sqrt((o.x - p.x) * (o.x - p.x) + (o.y - p.y) * (o.y - p.y)) / 0.8f;
            return Math.min(p.who.pace, o.who.pace * Math.max(0.15f, d * d));
        }
        return p.who.pace;
    }

    private static void turn(Person p, float x, float y) {
        float d = (float) Math.sqrt(x * x + y * y);
        if (d < 0.01f) return;
        p.faceX = x / d;
        p.faceY = y / d;
    }

    /** At the anvil: a blow every second or so, its ring and its sparks. */
    private static void strike(Person p, float dt) {
        p.beat += dt;
        if (p.beat < 1.15f) return;
        p.beat = 0.01f + 0.2f * dice.nextFloat();
        float x = p.x + 0.42f * p.at.fx, y = p.y + 0.42f * p.at.fy;
        Audio.playPositionedSound("clang.mp3,clang_02.mp3", new Vector3(x, y, p.z), 0.22f, 1.25f + 0.1f * dice.nextFloat(), 11f);
        for (int k = 0; k < 5; k++) {
            Particle s = CachePools.getParticle(x, y, ground + 0.94f, 0.012f * (dice.nextFloat() - 0.5f), 0.012f * (dice.nextFloat() - 0.5f), 0.006f + 0.008f * dice.nextFloat(),
                    18f + 14f * dice.nextFloat(), 0, new Color(1f, 0.75f, 0.35f, 1f), true);
            s.scale = 0.25f;
            level.SpawnNonCollidingEntity(s);
        }
    }

    /** Which picture: by the way they face, as it is seen from the eye, and where they are in their stride. */
    private static void picture(Person p, boolean walking) {
        Vector3 eye = Game.camera == null ? null : Game.camera.position;
        float ex = eye == null ? 0f : eye.x - p.x, ey = eye == null ? 1f : eye.z - p.y;
        float d = Math.max(0.01f, (float) Math.sqrt(ex * ex + ey * ey));
        float along = (p.faceX * ex + p.faceY * ey) / d, across = (p.faceX * ey - p.faceY * ex) / d;
        int kind = p.who.kind, k;
        // Eight from each side (tools/town/steps.py, beasts.py): stood, the four of the walk, then an arm up to strike and the
        // blow, or a beast's three at rest.
        int step = 0;
        if (walking) step = 1 + (int) (p.walked / STRIDE[kind]) % 4;
        else if (p.beat > 0f) step = p.beat < 0.35f ? 6 : 5;
        else if (kind == DOG && d < 2.2f) step = (int) (clock * 7f) % 2 == 0 ? 5 : 7;
        else if (kind >= HEN) step = REST[kind][(int) (clock * RESTS[kind] + 5 * people.indexOf(p) + 100) % REST[kind].length];
        k = (along > 0.72f ? 0 : along < -0.72f ? 8 : across < 0f ? 16 : 24) + step;
        p.tex = sheet(p.who) + k;
    }

    /** Where someone's pictures begin in dfo_folk.png: two rows for each, in the order of tools/town/folk.py. */
    private static int sheet(Who w) {
        return 32 * w.row;
    }

    /** Where they were going has been reached. */
    private static void come(Person p, Place to) {
        if (p.at != null && p.at.taken == p) p.at.taken = null;
        p.at = to;
        p.going = null;
        p.lift = 0f;
        if (to == null) {
            p.wait = 2f;
            return;
        }
        to.taken = p;
        turn(p, to.fx, to.fy);
        boolean person = p.who.kind <= CHILD;
        if ("keeper".equals(to.kind) && person) p.lift = OverworldTown.STEP;
        if ("seat".equals(to.kind)) p.lift = person ? -0.14f : 0.21f;
        // Spoken to over a counter: the game's Use reaches 0.7.
        if (person) p.collision.x = p.collision.y = "keeper".equals(to.kind) ? 0.5f : 0.16f;
        p.wait = Float.parseFloat(p.who.rounds[p.round].split(" ")[2]) * (0.7f + 0.6f * dice.nextFloat());
    }

    /** The next place on their rounds, or indoors when the town is no place to be. */
    private static void next(Person p) {
        Place to;
        if (danger > 0 && p.who.kind != HEN) {
            if (p.at != null && ("inside".equals(p.at.kind) || "keeper".equals(p.at.kind) && !p.at.of.startsWith("stall"))) {
                p.wait = 3f;
                return;
            }
            to = choose(p, "inside home 5");
            if (to == null) to = choose(p, "inside * 5");
        } else {
            p.round = (p.round + 1) % p.who.rounds.length;
            to = choose(p, p.who.rounds[p.round]);
        }
        p.wait = 1f + dice.nextFloat();
        if (to == null || to == p.at) return;
        List<float[]> way = way(p.x, p.y, to.x, to.y);
        if (way == null) {
            p.blocked++;
            return;
        }
        if (p.at != null && p.at.taken == p) p.at.taken = null;
        to.taken = p;
        if (p.who.kind <= CHILD) p.collision.x = p.collision.y = 0.16f;
        p.going = to;
        p.path = way;
    }

    /** One of the places a line of somebody's rounds could mean that nobody is at, by chance; null if there is none. */
    private static Place choose(Person p, String round) {
        String[] r = round.split(" ");
        if ("follow".equals(r[0])) {
            for (Person o : people) {
                if (!o.who.name.equals(r[1])) continue;
                Place by = new Place();
                by.kind = "follow";
                by.of = r[1];
                float[] near = o.path.isEmpty() ? new float[] {o.x, o.y} : o.path.get(o.path.size() - 1);
                by.x = near[0] + 0.7f * (dice.nextFloat() - 0.5f);
                by.y = near[1] + 0.65f;
                by.fx = -1f;
                int n = nearest(by.x, by.y, 0.8f);
                if (n < 0) return null;
                by.x = nodeX(n);
                by.y = nodeY(n);
                return by;
            }
            return null;
        }
        List<Place> all = new ArrayList<Place>();
        for (Place o : places) {
            if (!o.kind.equals(r[0]) || o.taken != null && o.taken != p || o == p.at) continue;
            // "*" is anywhere but in somebody's house, unless there is nowhere else to run to.
            boolean fits = "*".equals(r[1]) ? danger > 0 || !o.of.startsWith("cottage")
                    : "home".equals(r[1]) ? house(o.of) == p.home : o.of.equals(r[1]) || o.of.startsWith(r[1] + "#") || o.of.startsWith(r[1] + "_");
            if (fits) all.add(o);
        }
        return all.isEmpty() ? null : all.get(dice.nextInt(all.size()));
    }

    // ---- getting there

    private static int node(float x, float y) {
        int i = Math.round((x - tx + SPAN) * STEPS), j = Math.round((y - ty + SPAN) * STEPS);
        return i < 0 || j < 0 || i >= N || j >= N ? -1 : j * N + i;
    }

    private static float nodeX(int n) {
        return tx - SPAN + (n % N) / (float) STEPS;
    }

    private static float nodeY(int n) {
        return ty - SPAN + (n / N) / (float) STEPS;
    }

    /** Which places of the grid a body can stand at: level ground, clear of all that is solid. */
    private static void survey() {
        for (int n = 0; n < N * N; n++) {
            float x = nodeX(n), y = nodeY(n);
            Tile t = level.getTileOrNull((int) Math.floor(x), (int) Math.floor(y));
            free[n] = t != null && !t.blockMotion && !t.renderSolid && t.getCeilHeight(x, y) - ground > 0.9f && Math.abs(t.getFloorHeight(x, y) - ground) < 0.2f;
        }
        for (int l = 0; l < 2; l++) {
            Array<Entity> list = l == 0 ? level.static_entities : level.entities;
            for (int i = 0; i < list.size; i++) {
                Entity e = list.get(i);
                if (!e.isSolid || !e.isActive || e instanceof Person || Math.abs(e.x - tx) > SPAN + 1 || Math.abs(e.y - ty) > SPAN + 1) continue;
                float low = e.z - 0.5f - ground;
                if (low > 0.75f || low + e.collision.z < 0.12f) continue;
                float wide = e instanceof Model ? Math.min(0.25f, e.collision.x) : e.collision.x, deep = e instanceof Model ? Math.min(0.25f, e.collision.y) : e.collision.y;
                int i0 = (int) Math.ceil((e.x - wide - 0.16f - tx + SPAN) * STEPS), i1 = (int) Math.floor((e.x + wide + 0.16f - tx + SPAN) * STEPS);
                int j0 = (int) Math.ceil((e.y - deep - 0.16f - ty + SPAN) * STEPS), j1 = (int) Math.floor((e.y + deep + 0.16f - ty + SPAN) * STEPS);
                for (int j = Math.max(0, j0); j <= Math.min(N - 1, j1); j++) for (int k = Math.max(0, i0); k <= Math.min(N - 1, i1); k++) free[j * N + k] = false;
            }
        }
    }

    /** The nearest place of the grid that can be stood at, no farther than that, or -1. */
    private static int nearest(float x, float y, float far) {
        int best = -1, reach = (int) Math.ceil(far * STEPS), c = node(x, y);
        float least = far;
        if (c < 0) return -1;
        for (int j = c / N - reach; j <= c / N + reach; j++) for (int i = c % N - reach; i <= c % N + reach; i++) {
            if (i < 0 || j < 0 || i >= N || j >= N || !free[j * N + i]) continue;
            float d = (float) Math.hypot(nodeX(j * N + i) - x, nodeY(j * N + i) - y);
            if (d < least) {
                least = d;
                best = j * N + i;
            }
        }
        return best;
    }

    /** The way from one place to another, its corners only; null if there is none. */
    private static List<float[]> way(float x0, float y0, float x1, float y1) {
        int a = nearest(x0, y0, 1.1f), b = nearest(x1, y1, 1.1f);
        if (a < 0 || b < 0) return null;
        Arrays.fill(cost, Float.MAX_VALUE);
        PriorityQueue<float[]> open = new PriorityQueue<float[]>(64, (p, q) -> Float.compare(p[0], q[0]));
        cost[a] = 0f;
        from[a] = a;
        open.add(new float[] {0f, a});
        while (!open.isEmpty()) {
            float[] top = open.poll();
            int n = (int) top[1];
            if (n == b) break;
            if (top[0] > cost[n] + far(n, b) + 0.001f) continue;
            for (int dj = -1; dj <= 1; dj++) for (int di = -1; di <= 1; di++) {
                int i = n % N + di, j = n / N + dj;
                if (di == 0 && dj == 0 || i < 0 || j < 0 || i >= N || j >= N) continue;
                int m = j * N + i;
                if (!free[m] || di != 0 && dj != 0 && (!free[n + di] || !free[n + dj * N])) continue;
                float c = cost[n] + (di != 0 && dj != 0 ? 1.414f : 1f);
                if (c >= cost[m]) continue;
                cost[m] = c;
                from[m] = n;
                open.add(new float[] {c + far(m, b), m});
            }
        }
        if (cost[b] == Float.MAX_VALUE) return null;
        List<Integer> back = new ArrayList<Integer>();
        for (int n = b; ; n = from[n]) {
            back.add(n);
            if (n == a) break;
        }
        // Straight on from each corner for as long as nothing is in the way.
        List<float[]> out = new ArrayList<float[]>();
        out.add(new float[] {nodeX(a), nodeY(a)});
        for (int k = back.size() - 1; k > 0; ) {
            int m = k - 1;
            while (m > 0 && clear(back.get(k), back.get(m - 1))) m--;
            k = m;
            out.add(new float[] {nodeX(back.get(k)), nodeY(back.get(k))});
        }
        out.add(new float[] {x1, y1});
        return out;
    }

    private static float far(int a, int b) {
        int dx = Math.abs(a % N - b % N), dy = Math.abs(a / N - b / N);
        return Math.max(dx, dy) + 0.414f * Math.min(dx, dy);
    }

    private static boolean clear(int a, int b) {
        int steps = 2 * Math.max(Math.abs(a % N - b % N), Math.abs(a / N - b / N));
        for (int k = 1; k < steps; k++) {
            float t = k / (float) steps, i = a % N + t * (b % N - a % N), j = a / N + t * (b / N - a / N);
            int i0 = (int) Math.floor(i), i1 = (int) Math.ceil(i), j0 = (int) Math.floor(j), j1 = (int) Math.ceil(j);
            if (!free[j0 * N + i0] || !free[j0 * N + i1] || !free[j1 * N + i0] || !free[j1 * N + i1]) return false;
        }
        return true;
    }

    // ---- speaking

    /** How the story stands, for what is said in the town: quiet, the ground split, the castle's gate open, over. */
    static int stage(Game g) {
        int act = OverworldStory.act(g);
        return OverworldStory.ended(g.player) ? 3 : act >= OverworldStory.CASTLE ? 2 : act >= OverworldStory.SPLIT ? 1 : 0;
    }

    /** Whether looters are about, or the ground is shaking. */
    static boolean danger() {
        return danger > 0;
    }

    /** What some of them say, once, when the ground has trembled in the quiet days before it splits (OverworldStory.trembles). */
    private static final String[][] TREMBLED = {
        {"Marta", "\"Did you feel that? Every cup on the shelf, talking to its neighbour.\""},
        {"Bram", "\"There it goes again. The cows were lying down before it came. They always know.\""},
        {"Nell", "\"The ground did a wobble! Do you think it'll do it again?\""},
        {"Wick", "\"That wasn't me.\""},
        {"Edda", "\"In sixty years the ground has never so much as shrugged. I don't care for it.\""},
        {"Garrick", "\"Thunder. That's what I've written down. There's not a cloud, but that's what I've written.\""},
    };
    private static final java.util.Set<String> toldOf = new java.util.HashSet<String>();
    private static Level toldIn;

    /** Their word on the trembling, the first time they are spoken to after some; or null. */
    private static String trembled(Game g, Person p) {
        if (toldIn != g.level) {
            toldIn = g.level;
            toldOf.clear();
        }
        if (stage(g) != 0 || OverworldStory.trembled == 0) return null;
        for (String[] t : TREMBLED) if (t[0].equals(p.who.name) && toldOf.add(t[0])) return t[1];
        return null;
    }

    /** Somebody spoken to: their word for how the story stands, a different one each time. */
    private static String speak(Game g, Person p) {
        String[][] says = p.who.says;
        String[] now = says[Math.min(stage(g), says.length - 1)];
        boolean person = p.who.kind <= CHILD;
        String felt = danger > 0 ? null : trembled(g, p);
        String said = danger > 0 && person ? "\"Not now! Get inside, or get them out of here!\"" : felt != null ? felt : now[p.said++ % now.length];
        p.spoke = Math.max(3f, Math.min(6f, said.length() * 0.06f));
        if (person) said = p.who.name + "\n" + said;
        Game.ShowMessage(wrap(said, 58), p.spoke + 1f, 1f);
        return said;
    }

    static String wrap(String text, int most) {
        StringBuilder out = new StringBuilder();
        for (String part : text.split("\n")) {
            if (out.length() > 0) out.append('\n');
            int line = 0;
            for (String word : part.split(" ")) {
                if (line > 0 && line + 1 + word.length() > most) {
                    out.append('\n');
                    line = 0;
                }
                if (line > 0) out.append(' ');
                out.append(word);
                line += word.length() + 1;
            }
        }
        return out.toString();
    }

    // ---- the dev request

    /** /folk: everybody, where they are and what they are at; ways=1 tries the way to every place; say=NAME speaks to one. */
    static String info(Game g, String say, boolean ways) {
        StringBuilder out = new StringBuilder("{\"danger\":").append(danger).append(",\"places\":").append(places.size()).append(",\"folk\":[");
        for (Person p : people) {
            out.append(p == people.get(0) ? "" : ",").append(String.format(Locale.ROOT, "{\"name\":%s,\"at\":[%.2f,%.2f],\"does\":\"%s\",\"wait\":%.1f,\"noWay\":%d,\"in\":%b}", DevServer.quote(p.who.name), p.x, p.y,
                    p.path.isEmpty() ? p.at == null ? "" : p.at.kind + " " + p.at.of : "walks to " + p.going.kind + " " + p.going.of, p.wait, p.blocked, g.level.entities.contains(p, true)));
        }
        out.append(']');
        if (ways) {
            StringBuilder none = new StringBuilder();
            // (The hens keep to their pen, a trader's place is shut in by the counter, and nobody goes to a fire.)
            for (Place p : places) if (!"peck".equals(p.kind) && !"fire".equals(p.kind) && !("keeper".equals(p.kind) && (p.taken == null || p.taken.who.says.length == 0)) && way(tx, ty + 6f, p.x, p.y) == null) none.append(none.length() > 0 ? "," : "").append(DevServer.quote(p.kind + " " + p.of + String.format(Locale.ROOT, " %.1f,%.1f", p.x - tx, p.y - ty)));
            out.append(",\"noWayTo\":[").append(none).append(']');
        }
        for (Person p : people) if (p.who.name.equalsIgnoreCase(say) && p.who.says.length > 0) out.append(",\"said\":").append(DevServer.quote(speak(g, p)));
        return out.append('}').toString();
    }
}
