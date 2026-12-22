package delverfloors;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton.TextButtonStyle;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Scaling;
import com.interrupt.dungeoneer.Audio;
import com.interrupt.dungeoneer.entities.Item;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.items.ItemStack;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.overlays.WindowOverlay;
import com.interrupt.dungeoneer.ui.UiSkin;

import java.util.List;

/**
 * The strongbox opened (OverworldStore): what is in it on the left and what is in the pack on the right, a square to a
 * place as in the game's own pack, and a click on a thing moves it to the other side, all of it (a stack as a stack). What
 * is under the pointer is named at the foot of the window with what the game says of it. The smith's offer of one, to a
 * player with the gold for it, is this window too, with two buttons: a word with the smith takes no gold by itself.
 */
final class OverworldStoreWindow extends WindowOverlay {
    private static final int ACROSS = 6;
    private static final float CELL = 27f, WIDE = 330f, FOOT = 2 * ACROSS * CELL + 24f;
    private static final Color HEADING = new Color(1f, 0.82f, 0.45f, 1f), DIM = new Color(0.72f, 0.7f, 0.66f, 1f), GOLD = new Color(1f, 0.86f, 0.3f, 1f),
            EMPTY = new Color(1f, 1f, 1f, 0.35f), FULL = new Color(1f, 1f, 1f, 0.7f), UNDER = new Color(1f, 0.82f, 0.45f, 1f);

    private final Game game;
    private final boolean offer;
    private Label name, about;
    private Table left, right;

    private OverworldStoreWindow(Game game, boolean offer) {
        this.game = game;
        this.offer = offer;
        pausesGame = true;
        catchInput = true;
        showCursor = true;
        animate = false;
    }

    /** Opens the strongbox, or the smith's offer of one, if nothing else is up; whether it is up now. */
    static boolean open(Game g, boolean offer) {
        if (OverlayManager.instance == null) return false;
        Overlay up = OverlayManager.instance.current();
        if (up instanceof OverworldStoreWindow) return true;
        if (up != null || g.player == null || g.player.hp <= 0) return false;
        if (!offer) OverworldStore.said = "";
        OverlayManager.instance.push(new OverworldStoreWindow(g, offer));
        if (!offer) Audio.playSound("inventory/open_inventory.mp3", 0.4f);
        return true;
    }

    static boolean isOpen() {
        return OverlayManager.instance != null && OverlayManager.instance.current() instanceof OverworldStoreWindow;
    }

    static void shut() {
        if (isOpen()) OverlayManager.instance.remove(OverlayManager.instance.current());
    }

    /** Drawn anew, after a thing was moved by other than a click in it. */
    static void again() {
        if (isOpen()) ((OverworldStoreWindow) OverlayManager.instance.current()).makeLayout();
    }

    /** For a test: the pointer put over a place ("box:3" or "pack:0", counted from 0), and pressed there if asked. Whether there is one. */
    static boolean point(String where, boolean press) {
        String[] v = where.split(":");
        if (!isOpen() || v.length != 2) return false;
        OverworldStoreWindow w = (OverworldStoreWindow) OverlayManager.instance.current();
        Table grid = "box".equals(v[0]) ? w.left : w.right;
        int n = Main.number(v[1], -1);
        if (grid == null || n < 0 || n >= grid.getChildren().size) return false;
        w.ui.act(0f);
        Actor square = grid.getChildren().get(n);
        Vector2 at = w.ui.stageToScreenCoordinates(square.localToStageCoordinates(new Vector2(square.getWidth() / 2, square.getHeight() / 2)));
        int x = Math.round(at.x), y = Math.round(at.y);
        w.ui.mouseMoved(x, y);
        w.ui.act(0f);
        if (press) {
            w.ui.touchDown(x, y, 0, Input.Buttons.LEFT);
            w.ui.touchUp(x, y, 0, Input.Buttons.LEFT);
        }
        return true;
    }

    @Override
    public void onShow() {
        super.onShow();
        final Overlay me = this;
        ui.addListener(new InputListener() {
            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) OverlayManager.instance.remove(me);
                return false;
            }
        });
    }

    @Override
    public Table makeContent() {
        buttonOrder.clear();
        return offer ? offered() : box();
    }

    private Table box() {
        final Player p = game.player;
        Skin skin = UiSkin.getSkin();
        List<OverworldStore.Kept> stored = OverworldStore.stored(p);
        Table content = new Table();
        content.add(label(skin, "Your Strongbox", 1f, Color.WHITE)).colspan(2).padBottom(2f);
        content.row();
        content.add(label(skin, OverworldDeath.wakes(p) ? "Click a thing to move it. What is in here stays, whatever becomes of you." : "Click a thing to move it.", 0.6f, DIM)).colspan(2).padBottom(4f);
        content.row();
        int carried = 0;
        for (int i = 0; i < p.inventory.size; i++) if (p.inventory.get(i) != null) carried++;
        content.add(label(skin, "In the strongbox: " + stored.size() + " of " + OverworldStore.HOLDS, 0.7f, HEADING)).left().padBottom(3f);
        content.add(label(skin, "In your pack: " + carried + " of " + p.inventorySize, 0.7f, HEADING)).left().padBottom(3f).padLeft(24f);
        content.row();
        left = new Table();
        right = new Table();
        for (int i = 0; i < Math.max(OverworldStore.HOLDS, stored.size()); i++) {
            final int which = i;
            cell(left, skin, i < stored.size() ? stored.get(i).item : null, false, i, new Runnable() {
                public void run() {
                    OverworldStore.take(game, which);
                }
            });
        }
        for (int i = 0; i < p.inventorySize; i++) {
            final int which = i;
            Item it = i < p.inventory.size ? p.inventory.get(i) : null;
            cell(right, skin, it, it != null && it == p.GetHeldItem(), i, new Runnable() {
                public void run() {
                    OverworldStore.put(game, which);
                }
            });
        }
        content.add(left).top().left();
        content.add(right).top().left().padLeft(24f);
        content.row();
        Table foot = new Table();
        name = label(skin, OverworldStore.said, 0.68f, Color.WHITE);
        about = label(skin, "", 0.58f, DIM);
        name.setAlignment(Align.left);
        about.setAlignment(Align.topLeft);
        about.setWrap(true);
        foot.add(name).width(FOOT).height(13f).left();
        foot.row();
        foot.add(about).width(FOOT).height(24f).left().top();
        content.add(foot).colspan(2).left().padTop(4f);
        content.row();
        content.add(label(skin, "Esc: close", 0.55f, DIM)).colspan(2).padTop(2f);
        return content;
    }

    /** One place, of the strongbox or of the pack: empty, or with its thing's picture, a stack's count, and a click to move it. */
    private void cell(Table grid, Skin skin, final Item it, final boolean held, int i, final Runnable move) {
        final Table square = new Table();
        square.setBackground(skin.newDrawable("table-hover", it == null ? EMPTY : FULL));
        if (it != null) {
            Stack stack = new Stack();
            Image picture = new Image(new TextureRegionDrawable(it.getInventoryTextureRegion()), Scaling.fit);
            stack.add(picture);
            String corner = it instanceof ItemStack ? String.valueOf(((ItemStack) it).count) : held ? "in hand" : "";
            if (!corner.isEmpty()) {
                Table over = new Table();
                over.add(label(skin, corner, 0.5f, it instanceof ItemStack ? Color.WHITE : HEADING)).expand().bottom().right();
                stack.add(over);
            }
            square.add(stack).size(CELL - 6f);
            square.setTouchable(Touchable.enabled);
            final Skin s = skin;
            square.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    move.run();
                    makeLayout();
                }

                @Override
                public void enter(InputEvent event, float x, float y, int pointer, Actor from) {
                    super.enter(event, x, y, pointer, from);
                    square.setBackground(s.newDrawable("table-hover", UNDER));
                    show(it);
                }

                @Override
                public void exit(InputEvent event, float x, float y, int pointer, Actor to) {
                    super.exit(event, x, y, pointer, to);
                    square.setBackground(s.newDrawable("table-hover", FULL));
                }
            });
            buttonOrder.add(square);
        }
        grid.add(square).size(CELL - 2f).pad(1f);
        if (i % ACROSS == ACROSS - 1) grid.row();
    }

    /** What is under the pointer, named at the foot with what the game says of it. */
    private void show(Item it) {
        Color colour = it.GetTextColor();
        name.setText(OverworldStore.name(it));
        name.setColor(colour == null ? Color.WHITE : colour);
        String said = it.GetInfoText();
        said = said == null ? "" : said.trim().replaceAll("\\s*\\n\\s*", ". ");
        String more = it.description == null ? "" : it.description.trim();
        about.setText(said + (said.isEmpty() || more.isEmpty() ? "" : said.endsWith(".") ? " " : ". ") + more);
    }

    /** The smith's offer: his words, and whether to pay. */
    private Table offered() {
        Skin skin = UiSkin.getSkin();
        Table content = new Table();
        content.add(label(skin, "Bran the Smith", 1f, Color.WHITE)).colspan(2).padBottom(6f);
        content.row();
        for (String words : OverworldStore.smith(game)) {
            Label l = label(skin, words, 0.68f, Color.WHITE);
            l.setWrap(true);
            content.add(l).width(WIDE).colspan(2).left().padBottom(5f);
            content.row();
        }
        content.add(label(skin, "You have " + game.player.gold + " gold.", 0.64f, GOLD)).colspan(2).left().padBottom(6f);
        content.row();
        final Overlay me = this;
        TextButton pay = button(skin, "Pay " + OverworldStore.PRICE + " gold"), no = button(skin, "Not now");
        pay.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                OverlayManager.instance.remove(me);
                OverworldStore.buy(game);
            }
        });
        no.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                OverlayManager.instance.remove(me);
            }
        });
        content.add(pay).height(20f).width(130f).padRight(10f);
        content.add(no).height(20f).width(130f);
        buttonOrder.add(pay);
        buttonOrder.add(no);
        return content;
    }

    private static TextButton button(Skin skin, String text) {
        TextButton b = new TextButton(" " + text + " ", skin.get("default", TextButtonStyle.class));
        b.getLabel().setFontScale(0.7f);
        return b;
    }

    private static Label label(Skin skin, String text, float scale, Color colour) {
        Label l = new Label(text, skin.get(LabelStyle.class));
        l.setFontScale(scale);
        l.setColor(colour);
        return l;
    }
}
