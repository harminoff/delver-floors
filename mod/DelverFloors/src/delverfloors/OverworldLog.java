package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton.TextButtonStyle;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.QuestItem;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.input.Actions;
import com.interrupt.dungeoneer.input.ControllerState;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.ui.UiSkin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The player's quest log, opened with a key (J) in the outdoor level and behind its entrances: the elder's task in hand
 * and the board's notice in hand, each with what it asks in full and how far it has gone; the quests done, newest first;
 * and what the player has done (quests, gold from them, lairs cleared, townsfolk rescued, the deepest floor, places gone
 * into) beside the game's own figures (monsters killed, level, gold, secrets); and where the
 * story is (OverworldStory), with the places laid to rest.
 *
 * Its record is kept on the player, as the tasks in hand are (OverworldQuestWatch): in the game's record of notes read
 * (Player.seenMessages), under names no note of the game's has, so it goes with the player through the warps and is saved
 * with them. The elder's and the board's own records stay in the outdoor level, which the log can't read from a dungeon:
 * so what a task says is written here when it is given, and the quests done when they are paid.
 *
 *   dfo-log-dfo-quest, dfo-log-dfo-job   what the task in hand says: type|key|reward|short|full
 *   dfo-log-done                         the quests done, oldest first, a line each: who|type|reward|short
 *   dfo-log-counts                       name=number;... (elder, elderAll, board, gold, deepest, entrances, told, and one
 *                                        per kind of quest done)
 *   dfo-log-places                       the travel paths of the places gone into
 */
final class OverworldLog {
    private static final String LOG = "dfo-log-", DONE = LOG + "done", COUNTS = LOG + "counts", PLACES = LOG + "places";
    /** The quests done kept for the log: the oldest go past this. */
    private static final int KEEP = 50;
    /** How many of the quests done the window shows. */
    private static final int SHOWN = 12;
    /** The log's pages, and the one open (kept from one opening to the next). */
    static final String[] TABS = {"Current", "Done", "Deeds", "Story"};
    static int tab = 0;
    /** How wide a page of the log is drawn. */
    private static final float WIDE = 420f;

    private OverworldLog() {
    }

    // ---- the record

    /** A task given (or reminded of): what it says, kept with the player. */
    static String given(Player p, String slot, OverworldQuests.Quest q, String full) {
        if (p == null || q == null) return null;
        p.seenMessages.put(LOG + slot, q.type + '|' + q.key + '|' + gold(q) + '|' + clean(title(q)) + '|' + clean(full) + '|' + clean(item(q)));
        Map<String, Integer> c = counts(p);
        if (c.containsKey("told")) return null;
        c.put("told", 1);
        write(p, c);
        return "(" + opener() + ": your quest log.)";
    }

    /** A quest paid for: put in the record of quests done, and counted. */
    static void done(Player p, String slot, OverworldQuests.Quest q) {
        if (p == null || q == null) return;
        String who = OverworldQuestWatch.JOB.equals(slot) ? "board" : "elder";
        List<String> all = doneLines(p);
        all.add(who + '|' + q.type + '|' + gold(q) + '|' + clean(title(q) + (item(q).isEmpty() ? "" : ", for " + item(q))));
        while (all.size() > KEEP) all.remove(0);
        p.seenMessages.put(DONE, String.join("\n", all));
        Map<String, Integer> c = counts(p);
        c.put(who, c.getOrDefault(who, 0) + 1);
        c.put(q.type, c.getOrDefault(q.type, 0) + 1);
        c.put("gold", c.getOrDefault("gold", 0) + gold(q));
        if (!item(q).isEmpty()) c.put("items", c.getOrDefault("items", 0) + 1);
        write(p, c);
        // What the task said goes with it (not a thing brought back early, while another task is in hand).
        String said = p.seenMessages.get(LOG + slot);
        if (said != null && said.startsWith(q.type + '|' + q.key + '|')) p.seenMessages.remove(LOG + slot);
    }

    /** The elder's record read outdoors: how many quests are done and how many there are. */
    static void elderSays(Player p, List<OverworldQuests.Quest> chain) {
        int done = 0;
        for (OverworldQuests.Quest q : chain) if (q.state == 2) done++;
        Map<String, Integer> c = counts(p);
        c.put("elder", Math.max(done, c.getOrDefault("elder", 0)));
        c.put("elderAll", chain.size());
        write(p, c);
    }

    /** The board's record read outdoors: notices paid and townsfolk rescued. */
    static void boardSays(Player p, int paid, int rescued) {
        Map<String, Integer> c = counts(p);
        c.put("board", Math.max(paid, c.getOrDefault("board", 0)));
        c.put(OverworldBoard.RESCUE, Math.max(rescued, c.getOrDefault(OverworldBoard.RESCUE, 0)));
        write(p, c);
    }

    /** "Kill 4 slimes in The Sunken Maze": a notice's short line without its gold. */
    static String title(OverworldQuests.Quest q) {
        return OverworldBoard.task(q);
    }

    /** The gold a quest pays (a notice's doubled when its poster had nothing for the player). */
    private static int gold(OverworldQuests.Quest q) {
        return q.from >= 0 ? OverworldBoard.gold(q) : q.reward;
    }

    /** "a Steel mace": the item a quest pays, or "". */
    private static String item(OverworldQuests.Quest q) {
        OverworldRewards.Reward r = q.reward();
        return r == null ? "" : OverworldRewards.name(r);
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('|', '/').replace('\n', ' ');
    }

    static Map<String, Integer> counts(Player p) {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        String text = p == null ? null : p.seenMessages.get(COUNTS);
        if (text == null) return out;
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0) out.put(part.substring(0, eq), Main.number(part.substring(eq + 1), 0));
        }
        return out;
    }

    static void write(Player p, Map<String, Integer> c) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> e : c.entrySet()) out.append(out.length() > 0 ? ";" : "").append(e.getKey()).append('=').append(e.getValue());
        p.seenMessages.put(COUNTS, out.toString());
    }

    private static List<String> doneLines(Player p) {
        List<String> out = new ArrayList<String>();
        String text = p.seenMessages.get(DONE);
        if (text != null) for (String line : text.split("\n")) if (!line.isEmpty()) out.add(line);
        return out;
    }

    private static List<String> places(Player p) {
        List<String> out = new ArrayList<String>();
        String text = p.seenMessages.get(PLACES);
        if (text != null) for (String k : text.split(",")) if (!k.isEmpty()) out.add(k);
        return out;
    }

    // ---- every frame

    private static int frames;
    private static Integer key;

    /** The key that opens the log: J, or L if the player has given J to something of the game's. */
    static int key() {
        if (key == null) key = Actions.keyBindings.containsValue(Input.Keys.J) ? Input.Keys.L : Input.Keys.J;
        return key;
    }

    static String keyName() {
        return Input.Keys.toString(key());
    }

    /** What opens the log for the player as they play now: the key, or the controller's button (Pad). */
    static String opener() {
        String button = Pad.using() ? Pad.log() : "";
        return button.isEmpty() ? keyName() : button;
    }

    /** Whether the log belongs to the game being played: the outdoor level, a place behind its entrances, or a player with a record. */
    static boolean ours(Game g) {
        return g != null && g.player != null && g.level != null && (Overworld.named(g.level) || Overworld.inside(g) || g.player.seenMessages.containsKey(COUNTS));
    }

    /** Every frame (Main.everyFrame): the key, and the places and floors the player reaches. */
    static void everyFrame(Main main, Game g) {
        boolean ours = ours(g), pressed = Pad.logPressed();
        // The tasks in hand on screen (OverworldTrack), hidden in a game without quests.
        OverworldTrack.everyFrame(g, ours);
        if (!ours) return;
        Player p = g.player;
        if (pressed || Gdx.input.isKeyJustPressed(key())) {
            Overlay up = OverlayManager.instance == null ? null : OverlayManager.instance.current();
            if (up instanceof Window) OverlayManager.instance.remove(up);
            else if (up == null && p.hp > 0) open(g);
        }
        if (++frames % 30 != 0) return;
        Map<String, Integer> c = counts(p);
        boolean changed = false;
        if (Overworld.inside(g)) {
            String here = p.getCurrentTravelKey();
            List<String> been = places(p);
            if (!been.contains(here)) {
                been.add(here);
                p.seenMessages.put(PLACES, String.join(",", been));
            }
            if (main.tower == g.level && Layout.now != null) {
                int floor = OverworldCastle.key(here) ? 1 : Layout.now.floorAt(p.x, p.y) + 1;   // the castle goes up
                if (floor > c.getOrDefault("deepest", 0)) {
                    c.put("deepest", floor);
                    changed = true;
                }
            } else if (c.getOrDefault("deepest", 0) < 1) {
                c.put("deepest", 1);
                changed = true;
            }
        } else if (Overworld.named(g.level)) {
            int n = Overworld.warps(g.level).size();
            if (n != c.getOrDefault("entrances", -1)) {
                c.put("entrances", n);
                changed = true;
            }
        }
        if (changed) write(p, c);
    }

    static void open(Game g) {
        OverlayManager.instance.push(new Window(g));
    }

    // ---- what the log shows

    /** One task in hand, as the log shows it. */
    static final class Shown {
        String who, title = "", full = "", progress = "", item = "";
        int reward;
        boolean done;
    }

    /** The task in hand under a slot, as the log shows it, or null. */
    static Shown inHand(Player p, String slot) {
        OverworldQuestWatch.Task t = OverworldQuestWatch.held(p, slot);
        if (t == null) return null;
        boolean board = OverworldQuestWatch.JOB.equals(slot);
        Shown s = new Shown();
        s.who = board ? "board" : "elder";
        String[] said = p.seenMessages.containsKey(LOG + slot) ? p.seenMessages.get(LOG + slot).split("\\|", -1) : null;
        OverworldQuests.Quest q = new OverworldQuests.Quest();
        q.type = t.type;
        q.key = t.key;
        q.need = t.need;
        q.what = t.what;
        if (said != null && (said.length == 5 || said.length == 6) && said[0].equals(t.type) && said[1].equals(t.key)) {
            s.reward = Main.number(said[2], 0);
            s.title = said[3];
            s.full = said[4];
            s.item = said.length == 6 ? said[5] : "";
            if (OverworldQuests.KILL.equals(t.type) && t.what.isEmpty()) s.title = s.full = title(q);   // too few of its kind were to be had: any will do
            else if (OverworldQuests.gone(t.what)) {
                // A kind gone from the game since (its mod switched off): any monster counts now, and the words say so.
                String was = OverworldQuests.named(t.what, t.need), now = OverworldQuests.kindName(t.what, t.need);
                s.title = s.title.replace(was, now);
                s.full = s.full.replace(was, now);
            }
        } else {
            s.title = title(q);
        }
        s.done = t.done();
        s.progress = progress(p, t, board);
        return s;
    }

    /** How far a task has gone, in a line. */
    static String progress(Player p, OverworldQuestWatch.Task t, boolean board) {
        return progress(p, t, board, false);
    }

    /** The same, short, for the lines on screen while playing (OverworldTrack). */
    static String progress(Player p, OverworldQuestWatch.Task t, boolean board, boolean brief) {
        String back = (brief ? "Back to the " : "Go back to the ") + (board ? "board" : "elder") + ".";
        // The elder's own parcel, taken by the hermit: his to pay for (a notice's is done with as it is handed over).
        if (OverworldBoard.DELIVER.equals(t.type) && t.done()) return (brief ? "Delivered. " : "The hermit has it. ") + back;
        if (brief) {
            if (OverworldQuests.VISIT.equals(t.type)) return t.done() ? (has(p, t.what) ? "You have it. " : "") + back : "Find it and take it.";
            if (OverworldQuests.FETCH.equals(t.type)) {
                int thing = OverworldQuests.thingOf(t.key);
                return thing >= 0 && has(p, OverworldQuests.THINGS[thing][0]) ? "Found. " + back : thing >= 0 && OverworldDeath.holdsThing(p, OverworldQuests.THINGS[thing][0]) ? "Found, and left where you fell." : thing >= 0 && OverworldStore.holds(p, OverworldQuests.THINGS[thing][0]) ? "Found. It is in your strongbox." : "Not found yet.";
            }
            if (OverworldBoard.DELIVER.equals(t.type)) return has(p, t.what) ? "Take it to the hermit." : OverworldDeath.holdsThing(p, t.what) ? "Left where you fell." : OverworldStore.holds(p, t.what) ? "It is in your strongbox." : "Lost on the way.";
            if (OverworldBoard.GATHER.equals(t.type)) return t.count + " of " + t.need + (t.done() ? ". " + back : " gathered.");
            if (t.done()) return (OverworldBoard.RESCUE.equals(t.type) ? "Found. " : "Done. ") + back;
            if (OverworldQuests.DEEP.equals(t.type)) return t.count <= 1 ? "Floor 1 of " + t.need + "." : "Floor " + t.count + " of " + t.need + ".";
        }
        if (OverworldQuests.FETCH.equals(t.type)) {
            int thing = OverworldQuests.thingOf(t.key);
            return thing >= 0 && has(p, OverworldQuests.THINGS[thing][0]) ? "You have it. Take it back to the elder." : thing >= 0 && OverworldDeath.holdsThing(p, OverworldQuests.THINGS[thing][0]) ? "You found it. It lies where you fell." : thing >= 0 && OverworldStore.holds(p, OverworldQuests.THINGS[thing][0]) ? "You found it. It is in your strongbox." : "Not found yet. It lies at the far end.";
        }
        if (OverworldBoard.DELIVER.equals(t.type)) return has(p, t.what) ? "You carry it. The hermit's camp is out in the land." : OverworldDeath.holdsThing(p, t.what) ? "It lies where you fell." : OverworldStore.holds(p, t.what) ? "It is in your strongbox." : board ? "You have lost it. Ask at the board for another." : "You have lost it. Ask the elder for another.";
        if (OverworldBoard.GATHER.equals(t.type)) {
            int stored = t.done() ? 0 : OverworldStore.count(p, t.what);
            return t.count + " of " + t.need + " in your pack" + (stored > 0 ? ", and " + stored + " in your strongbox." : ".") + (t.done() ? " " + back : "");
        }
        if (OverworldQuests.VISIT.equals(t.type)) return t.done() ? (has(p, t.what) ? "You have it. " : "") + "Go back to the elder." : "Not found yet. It lies before a lone stone, short of the old stones.";
        if (t.done()) return (OverworldBoard.RESCUE.equals(t.type) ? "Found, and gone home ahead of you. " : "Done. ") + back;
        if (OverworldQuests.KILL.equals(t.type) || OverworldQuests.CLEAR.equals(t.type)) return "Killed " + t.count + " of " + t.need + ".";
        if (OverworldQuests.DEEP.equals(t.type)) return t.count <= 1 ? "Not below the first floor yet, of " + t.need + "." : "Down to floor " + t.count + " of " + t.need + ".";
        if (OverworldQuests.SLAY.equals(t.type)) return OverworldCastle.key(t.key) ? "He sits at the top of it still." : "It still lives.";
        if (OverworldBoard.RESCUE.equals(t.type)) return "Still missing.";
        return t.count + " of " + t.need + ".";
    }

    private static boolean has(Player p, String name) {
        for (int i = 0; i < p.inventory.size; i++) {
            Item it = p.inventory.get(i);
            if (it != null && !(it instanceof QuestItem) && name.equals(it.name)) return true;
        }
        return false;
    }

    /** What to say when nothing is in hand under a slot. */
    static String none(Player p, boolean board) {
        if (board) return "No notice in hand. The board stands in the town's square.";
        if (OverworldStory.act(p) == OverworldStory.SPLIT) return "Looters are in the town. See them off, then speak to the elder.";
        Map<String, Integer> c = counts(p);
        int all = c.getOrDefault("elderAll", 0);
        if (all > 0 && c.getOrDefault("elder", 0) >= all) return "You have done all the elder asked.";
        return "Nothing asked. Speak to the elder in the town.";
    }

    /** The quests done, newest first: "40|Clear the bats on the hills (4)|board". */
    static List<String[]> doneShown(Player p) {
        List<String[]> out = new ArrayList<String[]>();
        List<String> all = doneLines(p);
        for (int i = all.size() - 1; i >= 0; i--) {
            String[] f = all.get(i).split("\\|", -1);
            if (f.length == 4) out.add(new String[]{f[2], f[3], f[0]});
        }
        return out;
    }

    /** The figures: what the player has done, then the game's own. */
    static List<String[]> figures(Player p) {
        Map<String, Integer> c = counts(p);
        List<String[]> out = new ArrayList<String[]>();
        int all = c.getOrDefault("elderAll", 0);
        out.add(new String[]{"Elder's quests", c.getOrDefault("elder", 0) + (all > 0 ? " of " + all : "")});
        out.add(new String[]{"Notices done", String.valueOf(c.getOrDefault("board", 0))});
        out.add(new String[]{"Gold from quests", String.valueOf(c.getOrDefault("gold", 0))});
        out.add(new String[]{"Rewards won", String.valueOf(c.getOrDefault("items", 0))});
        out.add(new String[]{"Lairs cleared", String.valueOf(c.getOrDefault(OverworldQuests.CLEAR, 0))});
        out.add(new String[]{"Guardians slain", String.valueOf(c.getOrDefault(OverworldQuests.SLAY, 0))});
        out.add(new String[]{"Things fetched", String.valueOf(c.getOrDefault(OverworldQuests.FETCH, 0))});
        out.add(new String[]{"Townsfolk rescued", String.valueOf(c.getOrDefault(OverworldBoard.RESCUE, 0))});
        out.add(new String[]{"Parcels delivered", String.valueOf(c.getOrDefault(OverworldBoard.DELIVER, 0))});
        int places = places(p).size(), entrances = c.getOrDefault("entrances", 0);
        out.add(new String[]{"Places explored", places + (entrances > 0 ? " of " + entrances : "")});
        out.add(new String[]{"Deepest floor", c.containsKey("deepest") ? String.valueOf(c.get("deepest")) : "-"});
        if (OverworldDeath.wakes(p)) out.add(new String[]{"Times fallen", String.valueOf(c.getOrDefault("falls", 0))});
        out.add(new String[]{"Monsters killed", String.valueOf(p.history == null ? 0 : p.history.monstersKilled)});
        out.add(new String[]{"Secrets found", String.valueOf(p.history == null ? 0 : p.history.secretsFound)});
        out.add(new String[]{"Level", String.valueOf(p.level)});
        out.add(new String[]{"Gold", String.valueOf(p.gold)});
        return out;
    }

    // ---- the window

    private static final Color HEADING = new Color(1f, 0.82f, 0.45f, 1f), DIM = new Color(0.72f, 0.7f, 0.66f, 1f),
            GOOD = new Color(0.6f, 0.9f, 0.55f, 1f), GOLD = new Color(1f, 0.86f, 0.3f, 1f);

    /** The log's window, in the look of the game's own (its character and pause windows). */
    static final class Window extends PadWindow {
        private final Game game;

        Window(Game game) {
            this.game = game;
            pausesGame = true;
            catchInput = true;
            showCursor = true;
            animate = false;   // at once, as the game's character window
        }

        @Override
        public void onShow() {
            super.onShow();
            final Overlay me = this;
            ui.addListener(new InputListener() {
                @Override
                public boolean keyDown(InputEvent event, int keycode) {
                    if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) OverlayManager.instance.remove(me);
                    else if (keycode == Input.Keys.A) show(tab + TABS.length - 1);
                    else if (keycode == Input.Keys.D || keycode == Input.Keys.TAB) show(tab + 1);
                    else if (keycode >= Input.Keys.NUM_1 && keycode < Input.Keys.NUM_1 + TABS.length) show(keycode - Input.Keys.NUM_1);
                    return false;
                }
            });
        }

        /** Left and right turn the page, by the arrows, the D-pad and the stick. */
        @Override
        boolean way(ControllerState.DPAD to) {
            if (to == ControllerState.DPAD.LEFT) show(tab + TABS.length - 1);
            else if (to == ControllerState.DPAD.RIGHT) show(tab + 1);
            return true;
        }

        /** So do the two buttons that change what is in hand in play (LB and RB). */
        @Override
        void other(ControllerState pad) {
            if (pad.buttonEvents.contains(Actions.Action.ITEM_PREVIOUS, true)) show(tab + TABS.length - 1);
            else if (pad.buttonEvents.contains(Actions.Action.ITEM_NEXT, true)) show(tab + 1);
        }

        /** The line at the foot: how to turn the pages and close it. */
        private static String keys() {
            if (!Pad.using()) return "Left, right or 1 to " + TABS.length + ": pages.   " + keyName() + " or Esc: close";
            String by = Pad.name(Actions.Action.ITEM_PREVIOUS), on = Pad.name(Actions.Action.ITEM_NEXT);
            return (by.isEmpty() || on.isEmpty() ? "Left, right" : by + ", " + on + ", left or right") + ": pages.   " + (Pad.log().isEmpty() ? "" : Pad.log() + " or ") + Pad.close() + ": close";
        }

        /** Turns to another page of the log and draws the window again. */
        void show(int which) {
            int n = TABS.length;
            tab = (which % n + n) % n;
            makeLayout();
        }

        @Override
        public Table makeContent() {
            Skin skin = UiSkin.getSkin();
            Player p = game.player;
            Table content = new Table();
            content.add(label(skin, "Quest Log", 1f, Color.WHITE, false)).padBottom(4f);
            content.row();
            // The tabs: the page open in the heading's colour, the others dim; a click, left and right, Tab or a number turn.
            Table tabs = new Table();
            for (int i = 0; i < TABS.length; i++) {
                final int which = i;
                TextButton b = new TextButton(" " + TABS[i] + " ", skin.get(i == tab ? "gamepad-selected" : "default", TextButtonStyle.class));
                b.getLabel().setFontScale(size(0.7f));
                b.getLabel().setColor(i == tab ? HEADING : DIM);
                b.addListener(new ClickListener() {
                    @Override
                    public void clicked(InputEvent event, float x, float y) {
                        if (which != tab) show(which);
                    }
                });
                tabs.add(b).height(18f).padLeft(i > 0 ? 4f : 0f);
            }
            content.add(tabs).padBottom(6f);
            content.row();
            // Every page is drawn the same size, the tallest of them, so the window doesn't jump as it turns.
            Table[] pages = {current(skin, p), done(skin, p), deeds(skin, p), story(skin, p)};
            float tall = 0f;
            for (Table page : pages) {
                // A wrapped line knows its height only once it has its width: lay the page out once, then ask.
                page.setSize(WIDE, 2000f);
                page.validate();
                page.invalidateHierarchy();
                page.validate();
                tall = Math.max(tall, page.getPrefHeight());
            }
            content.add(pages[tab]).width(WIDE).height(tall).top().left();
            content.row();
            content.add(label(skin, keys(), 0.55f, DIM, false)).padTop(6f);
            return content;
        }

        private Table current(Skin skin, Player p) {
            Table page = new Table();
            page.top().left();
            task(skin, page, "The Elder", inHand(p, OverworldQuestWatch.HELD), none(p, false));
            task(skin, page, "The Notice", inHand(p, OverworldQuestWatch.JOB), none(p, true));
            OverworldDeath.Lost lost = OverworldDeath.lost(p);
            if (lost != null) {
                // Left where the player last fell (OverworldDeath): shown as a task, which it is.
                Shown s = new Shown();
                s.title = lost.summary();
                s.full = lost.names();
                s.progress = "Left where you fell, in " + lost.place + ". Fall again first, and it is gone.";
                task(skin, page, "What You Lost", s, "");
            }
            return page;
        }

        private Table done(Skin skin, Player p) {
            Table page = new Table();
            page.top().left();
            List<String[]> done = doneShown(p);
            int elder = 0, board = 0, gold = 0;
            for (String[] d : done) {
                if ("board".equals(d[2])) board++;
                else elder++;
                gold += Integer.parseInt(d[0]);
            }
            String sum = done.isEmpty() ? "" : "  " + elder + " for the elder, " + board + " from the board, " + gold + " gold";
            page.add(label(skin, "Done (" + done.size() + (done.size() >= KEEP ? "+" : "") + ")" + sum, 0.75f, HEADING, false)).left().padBottom(3f);
            page.row();
            if (done.isEmpty()) {
                page.add(label(skin, "Nothing yet.", 0.62f, DIM, true)).width(WIDE).left();
                page.row();
            }
            for (int i = 0; i < done.size() && i < SHOWN; i++) {
                String[] d = done.get(i);
                Table line = new Table();
                line.add(label(skin, "+" + d[0], 0.62f, GOLD, false)).width(32f).left().top();
                line.add(label(skin, "board".equals(d[2]) ? "Notice" : "Elder", 0.62f, DIM, false)).width(44f).left().top();
                line.add(label(skin, d[1], 0.62f, Color.WHITE, true)).width(WIDE - 76f).left();
                page.add(line).left().padBottom(1f);
                page.row();
            }
            if (done.size() > SHOWN) {
                page.add(label(skin, "and " + (done.size() - SHOWN) + " before these", 0.58f, DIM, false)).left().padTop(2f);
                page.row();
            }
            return page;
        }

        private Table deeds(Skin skin, Player p) {
            Table page = new Table();
            page.top().left();
            page.add(label(skin, "Deeds", 0.75f, HEADING, false)).colspan(4).left().padBottom(3f);
            page.row();
            // Two columns of figures, the quests' first, then the player's own.
            List<String[]> figures = figures(p);
            int half = (figures.size() + 1) / 2;
            for (int r = 0; r < half; r++) {
                for (int c = 0; c < 2; c++) {
                    int i = r + c * half;
                    if (i >= figures.size()) break;
                    page.add(label(skin, figures.get(i)[0], 0.62f, DIM, false)).width(WIDE / 2f - 60f).left().padLeft(c > 0 ? 16f : 0f).padBottom(2f);
                    page.add(label(skin, figures.get(i)[1], 0.62f, Color.WHITE, false)).width(44f).right().padBottom(2f);
                }
                page.row();
            }
            return page;
        }

        /** Where the story is, told; and the places by the town laid to rest. */
        private Table story(Skin skin, Player p) {
            Table page = new Table();
            page.top().left();
            String[] told = OverworldStory.page(p);
            page.add(label(skin, told[0], 0.75f, HEADING, false)).left().padBottom(3f);
            page.row();
            page.add(label(skin, told[1], 0.62f, Color.WHITE, true)).width(WIDE).left().padBottom(6f);
            page.row();
            if (OverworldStory.act(p) < OverworldStory.UPROAR) return page;
            List<String[]> rested = OverworldStory.restedPlaces(p);
            page.add(label(skin, "Laid to Rest (" + rested.size() + " of " + OverworldStory.places(p) + ")", 0.75f, HEADING, false)).left().padBottom(2f);
            page.row();
            if (rested.isEmpty()) {
                page.add(label(skin, "None yet.", 0.62f, DIM, false)).left();
                page.row();
            }
            for (String[] place : rested) {
                page.add(label(skin, place[1], 0.62f, GOOD, false)).left().padBottom(1f);
                page.row();
            }
            return page;
        }

        private void task(Skin skin, Table to, String name, Shown s, String none) {
            to.add(label(skin, name, 0.75f, HEADING, false)).left().padBottom(2f);
            to.row();
            if (s == null) {
                to.add(label(skin, none, 0.62f, DIM, true)).width(WIDE).left().padBottom(6f);
                to.row();
                return;
            }
            to.add(label(skin, s.title + (s.reward > 0 || !s.item.isEmpty() ? "  (" + OverworldRewards.withGold(s.reward, s.item) + ")" : ""), 0.68f, Color.WHITE, true)).width(WIDE).left();
            to.row();
            if (!s.full.isEmpty()) {
                to.add(label(skin, s.full, 0.58f, DIM, true)).width(WIDE).left().padTop(1f);
                to.row();
            }
            to.add(label(skin, s.progress, 0.62f, s.done ? GOOD : Color.WHITE, true)).width(WIDE).left().padTop(1f).padBottom(6f);
            to.row();
        }

        private Label label(Skin skin, String text, float scale, Color colour, boolean wrap) {
            Label l = new Label(text, skin.get(LabelStyle.class));
            l.setFontScale(size(scale));
            l.setColor(colour);
            l.setWrap(wrap);
            return l;
        }
    }

    // ---- dev requests

    /** /questlog[?open=1|shut=1]: what the log shows, as it would show it; open or shut its window. */
    static String info(Game g, boolean open, boolean shut, String page) {
        if (!ours(g)) return "{\"error\":\"no quest log in this game\"}";
        Overlay up = OverlayManager.instance.current();
        if (shut && up instanceof Window) OverlayManager.instance.remove(up);
        if (open && up == null) open(g);
        for (int i = 0; page != null && i < TABS.length; i++) {
            if (!TABS[i].equalsIgnoreCase(page)) continue;
            if (OverlayManager.instance.current() instanceof Window) ((Window) OverlayManager.instance.current()).show(i);
            else tab = i;
        }
        Player p = g.player;
        StringBuilder out = new StringBuilder("{\"key\":").append(DevServer.quote(keyName())).append(",\"open\":").append(OverlayManager.instance.current() instanceof Window)
                .append(",\"tab\":").append(DevServer.quote(TABS[tab]));
        for (String slot : new String[]{OverworldQuestWatch.HELD, OverworldQuestWatch.JOB}) {
            Shown s = inHand(p, slot);
            out.append(",\"").append(OverworldQuestWatch.JOB.equals(slot) ? "notice" : "elder").append("\":");
            if (s == null) out.append("{\"none\":").append(DevServer.quote(none(p, OverworldQuestWatch.JOB.equals(slot)))).append('}');
            else out.append("{\"title\":").append(DevServer.quote(s.title)).append(",\"reward\":").append(s.reward).append(",\"full\":").append(DevServer.quote(s.full)).append(",\"item\":").append(DevServer.quote(s.item))
                    .append(",\"progress\":").append(DevServer.quote(s.progress)).append(",\"done\":").append(s.done).append('}');
        }
        OverworldDeath.Lost lost = OverworldDeath.lost(p);
        out.append(",\"lost\":").append(DevServer.quote(lost == null ? "" : lost.summary() + ", in " + lost.place));
        out.append(",\"done\":[");
        List<String[]> done = doneShown(p);
        for (int i = 0; i < done.size(); i++) out.append(i > 0 ? "," : "").append("{\"gold\":").append(done.get(i)[0]).append(",\"title\":").append(DevServer.quote(done.get(i)[1])).append(",\"from\":").append(DevServer.quote(done.get(i)[2])).append('}');
        out.append("],\"figures\":{");
        List<String[]> figures = figures(p);
        for (int i = 0; i < figures.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(figures.get(i)[0])).append(':').append(DevServer.quote(figures.get(i)[1]));
        return out.append("}}").toString();
    }
}
