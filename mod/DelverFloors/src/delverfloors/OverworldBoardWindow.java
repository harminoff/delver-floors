package delverfloors;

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
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.ui.UiSkin;

import java.util.List;

/**
 * The notice board read in play: its three notices side by side, each with who put it up and why, what it asks, and what
 * it pays (gold and an item, with the item's figures beside the best the player has of the same), so the player can choose
 * the work by the reward they want. A button (or 1 to 3) takes a notice, or hands in the one in hand; what is said shows at
 * the foot of the window. With a controller or the arrows a notice is chosen, which has light behind it and a frame round its
 * button; the button of the one in hand is a dark one pressed in, chosen or not. The tests use the notices one at a time without it (/boardtake), and open it with /boardwindow.
 */
final class OverworldBoardWindow extends PadWindow {
    private static final float WIDE = 458f;
    private static final Color HEADING = new Color(1f, 0.82f, 0.45f, 1f), DIM = new Color(0.72f, 0.7f, 0.66f, 1f),
            GOOD = new Color(0.6f, 0.9f, 0.55f, 1f), GOLD = new Color(1f, 0.86f, 0.3f, 1f);

    private final Game game;
    private String said = "";
    /** Each notice's block and button (null where there is no notice), and the look of the button of the one in hand. */
    private final Table[] blocks = new Table[OverworldBoard.SLOTS];
    private final TextButton[] takes = new TextButton[OverworldBoard.SLOTS];
    private TextButton yours;
    private TextButtonStyle inHand, inHandChosen;
    private Drawable behind;

    private OverworldBoardWindow(Game game) {
        this.game = game;
        pausesGame = true;
        catchInput = true;
        showCursor = true;
        animate = false;
    }

    /** Opens the window over the game, if nothing else is up; whether it is up now. */
    static boolean open(Game g) {
        if (OverlayManager.instance == null) return false;
        Overlay up = OverlayManager.instance.current();
        if (up instanceof OverworldBoardWindow) return true;
        if (up != null || g.player == null || g.player.hp <= 0) return false;
        OverworldBoard.Record r = OverworldBoard.record(g.level);
        if (r == null || !r.open) return false;
        // The items chosen again for the player as they are now (a reward given since may have passed one).
        if (OverworldBoard.refresh(r, g.player, OverworldBoard.seedOf(g))) OverworldBoard.write(g.level, r);
        OverlayManager.instance.push(new OverworldBoardWindow(g));
        return true;
    }

    static boolean isOpen() {
        return OverlayManager.instance != null && OverlayManager.instance.current() instanceof OverworldBoardWindow;
    }

    static void shut() {
        if (isOpen()) OverlayManager.instance.remove(OverlayManager.instance.current());
    }

    @Override
    public void onShow() {
        super.onShow();
        if (Pad.using() && yours != null) gamepadSelectionIndex = buttonOrder.indexOf(yours, true);
        final Overlay me = this;
        ui.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) OverlayManager.instance.remove(me);
                else if (keycode >= Input.Keys.NUM_1 && keycode < Input.Keys.NUM_1 + OverworldBoard.SLOTS) choose(keycode - Input.Keys.NUM_1);
                return false;
            }
        });
    }

    /** Uses notice k as using it on the board does (takes it, or hands it in), and draws the window again. */
    void choose(int k) {
        OverworldBoard.quiet = true;
        try {
            List<String> lines = OverworldBoard.use(game, k);
            said = String.join(" ", lines);
        } finally {
            OverworldBoard.quiet = false;
        }
        makeLayout();
    }

    @Override
    public void tick(float delta) {
        super.tick(delta);
        for (int k = 0; k < blocks.length; k++) if (blocks[k] != null) blocks[k].setBackground(takes[k] != null && takes[k] == chosen() ? behind : null);
    }

    @Override
    TextButtonStyle look(TextButton b, boolean chosen) {
        return b != yours ? super.look(b, chosen) : chosen ? inHandChosen : inHand;
    }

    @Override
    public Table makeContent() {
        Skin skin = UiSkin.getSkin();
        buttonOrder.clear();
        yours = null;
        behind = FloorsMenu.pixel(new Color(1f, 0.9f, 0.7f, 0.13f));
        inHand = new TextButtonStyle(skin.get("default", TextButtonStyle.class));
        inHand.up = inHand.down = skin.newDrawable("down", new Color(0.55f, 0.5f, 0.45f, 1f));
        inHandChosen = chosenStyle(inHand.up);
        Player p = game.player;
        OverworldBoard.Record r = OverworldBoard.record(game.level);
        Table content = new Table();
        content.add(label(skin, "The Notice Board", 1f, Color.WHITE, false)).padBottom(2f);
        content.row();
        content.add(label(skin, "The townsfolk pay in what they make. Choose by what you need.", 0.6f, DIM, false)).padBottom(6f);
        content.row();
        OverworldQuestWatch.Task held = OverworldQuestWatch.held(p, OverworldQuestWatch.JOB);
        for (int k = 0; r != null && k < OverworldBoard.SLOTS; k++) {
            OverworldQuests.Quest q = r.notices[k];
            Table block = blocks[k] = new Table();
            takes[k] = null;
            block.pad(3f, 6f, 3f, 6f);
            if (q == null) {
                block.add(label(skin, (k + 1) + ".  A torn corner where a notice was.", 0.65f, DIM, false)).width(WIDE).left();
                content.add(block).width(WIDE + 12f).left().padBottom(2f);
                content.row();
                continue;
            }
            String who = OverworldBoard.poster(q);
            int from = q.from;
            block.add(label(skin, (k + 1) + ".  " + (who.isEmpty() ? "The town" : who) + (from >= 0 ? ", who pays in " + OverworldRewards.POSTERS[from][2] : ""), 0.72f, HEADING, false)).width(WIDE - 90f).left();
            final int which = k;
            boolean mine = q.state == 1 && held != null && q.same(held);
            String verb = mine ? (held.done() && !OverworldBoard.DELIVER.equals(q.type) ? "Hand in" : "Yours") : "Take";
            TextButton b = new TextButton(" " + verb + " ", mine ? inHand : skin.get("default", TextButtonStyle.class));
            b.getLabel().setFontScale(size(0.68f));
            b.getLabel().setColor(mine ? HEADING : Color.WHITE);
            b.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    choose(which);
                }
            });
            if (mine) yours = b;
            takes[k] = b;
            buttonOrder.add(b);
            block.add(b).height(18f).width(80f).right().padLeft(10f);
            block.row();
            block.add(label(skin, OverworldBoard.task(q), 0.66f, Color.WHITE, true)).width(WIDE).colspan(2).left().padTop(1f);
            block.row();
            String why = OverworldBoard.reason(q);
            if (!why.isEmpty()) {
                block.add(label(skin, "\"" + why + "\"", 0.56f, DIM, true)).width(WIDE).colspan(2).left().padTop(1f);
                block.row();
            }
            block.add(label(skin, "Pays " + OverworldBoard.pays(q) + (OverworldBoard.NOTHING.equals(q.item) ? " (nothing better than yours to give, so double)" : ""), 0.64f, GOLD, true)).width(WIDE).colspan(2).left().padTop(2f);
            block.row();
            OverworldRewards.Reward reward = q.reward();
            if (reward != null) {
                String figures = OverworldRewards.figures(p, reward);
                if (!figures.isEmpty()) {
                    Item it = OverworldRewards.make(reward);
                    String slot = OverworldRewards.slotOf(it);
                    boolean better = !slot.isEmpty() && OverworldRewards.power(it) > OverworldRewards.power(OverworldRewards.best(p, slot)) + 0.01f;
                    block.add(label(skin, figures, 0.56f, better ? GOOD : DIM, true)).width(WIDE).colspan(2).left().padTop(1f);
                    block.row();
                }
            }
            if (mine) {
                block.add(label(skin, OverworldLog.progress(p, held, true), 0.58f, held.done() ? GOOD : Color.WHITE, true)).width(WIDE).colspan(2).left().padTop(1f);
                block.row();
            }
            content.add(block).width(WIDE + 12f).left().padBottom(2f);
            content.row();
        }
        if (!said.isEmpty()) {
            content.add(label(skin, said, 0.6f, Color.WHITE, true)).width(WIDE).left().padBottom(4f);
            content.row();
        }
        content.add(label(skin, Pad.using() ? "Up, down: choose.   " + Pad.take() + ": take or hand in.   " + Pad.close() + ": close" : "1 to 3, or a button: take or hand in.   Esc: close", 0.55f, DIM, false)).padTop(2f);
        return content;
    }

    private Label label(Skin skin, String text, float scale, Color colour, boolean wrap) {
        Label l = new Label(text, skin.get(LabelStyle.class));
        l.setFontScale(size(scale));
        l.setColor(colour);
        l.setWrap(wrap);
        return l;
    }

    // ---- dev

    /** /boardwindow[?open=1|shut=1][&take=K]: opens or shuts the window, or uses notice K through it; what it shows. */
    static String info(Game g, boolean open, boolean shut, int take) {
        if (shut) shut();
        if (open) open(g);
        String said = "";
        if (take >= 0 && isOpen()) {
            OverworldBoardWindow w = (OverworldBoardWindow) OverlayManager.instance.current();
            w.choose(take);
            said = w.said;
        }
        OverworldBoard.Record r = OverworldBoard.record(g.level);
        StringBuilder out = new StringBuilder("{\"open\":").append(isOpen()).append(",\"boardOpen\":").append(r != null && r.open).append(",\"said\":").append(DevServer.quote(said)).append(",\"notices\":[");
        for (int k = 0; r != null && k < OverworldBoard.SLOTS; k++) {
            OverworldQuests.Quest q = r.notices[k];
            out.append(k > 0 ? "," : "");
            if (q == null) {
                out.append("null");
                continue;
            }
            OverworldRewards.Reward reward = q.reward();
            out.append("{\"poster\":").append(DevServer.quote(OverworldBoard.poster(q))).append(",\"task\":").append(DevServer.quote(OverworldBoard.task(q)))
                    .append(",\"why\":").append(DevServer.quote(OverworldBoard.reason(q))).append(",\"pays\":").append(DevServer.quote(OverworldBoard.pays(q)))
                    .append(",\"figures\":").append(DevServer.quote(reward == null ? "" : OverworldRewards.figures(g.player, reward))).append(",\"state\":").append(q.state).append('}');
        }
        return out.append("]}").toString();
    }
}
