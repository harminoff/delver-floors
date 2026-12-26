package delverfloors;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Options;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.ui.UiSkin;

import java.util.ArrayList;
import java.util.List;

/**
 * The tasks in hand on screen while playing: at the top left, the elder's task and the board's notice, each its short line
 * and how far it has gone (green once done), as the quest log has them (OverworldLog), and what was left where the player
 * last fell (OverworldDeath). Put in the game's own screen stage
 * (Game.ui, drawn with the rest of the game's display, and not at all when the player hides it), and put back when the
 * game makes that stage anew. Hidden while a window or the inventory is open, after death, and with no task in hand.
 */
final class OverworldTrack {
    private static final Color HEADING = new Color(1f, 0.82f, 0.45f, 1f), GOOD = new Color(0.6f, 0.9f, 0.55f, 1f), DIM = new Color(0.85f, 0.83f, 0.78f, 1f);

    private static Table box;
    private static String shown = "";
    private static int frames, scaleShown;
    /** For /questtrack: the lines on screen, and whether they are. */
    static final List<String> lines = new ArrayList<String>();
    static boolean visible;

    private OverworldTrack() {
    }

    /** Every frame (OverworldLog.everyFrame), with whether the game is one with quests. */
    static void everyFrame(Game g, boolean ours) {
        Stage stage = Game.ui;
        if (stage == null) return;
        boolean want = ours && g != null && g.player != null && g.player.hp > 0 && !g.gameOver && !g.getShowingMenu()
                && (OverlayManager.instance == null || OverlayManager.instance.current() == null);
        if (want && (++frames % 15 == 0 || box == null || box.getStage() != stage)) want = build(g, stage);
        else if (want) want = !lines.isEmpty();
        visible = want && box != null;
        if (box != null) box.setVisible(visible);
    }

    /** The lines for the tasks in hand; the box made anew only when they change. Returns whether there is anything to show. */
    private static boolean build(Game g, Stage stage) {
        Player p = g.player;
        List<String[]> rows = new ArrayList<String[]>();
        for (String slot : new String[]{OverworldQuestWatch.HELD, OverworldQuestWatch.JOB}) {
            OverworldLog.Shown s = OverworldLog.inHand(p, slot);
            if (s == null) continue;
            boolean board = OverworldQuestWatch.JOB.equals(slot);
            OverworldQuestWatch.Task t = OverworldQuestWatch.held(p, slot);
            String brief = OverworldLog.progress(p, t, board, true) + OverworldFinish.hint(g, t);
            rows.add(new String[]{board ? "Notice" : "Elder", s.title, brief, String.valueOf(s.done)});
        }
        OverworldDeath.Lost lost = OverworldDeath.lost(p);
        if (lost != null) rows.add(new String[]{"Lost", lost.summary(), "In " + lost.place + ".", "false"});
        lines.clear();
        for (String[] r : rows) {
            lines.add(r[0] + ": " + r[1]);
            lines.add("  " + r[2]);
        }
        if (rows.isEmpty()) return false;
        int scale = Math.max(1, Math.round(stage.getHeight() * (Options.instance == null ? 1f : Math.min(1f, Options.instance.uiSize)) / 450f));
        String opener = OverworldLog.opener(), text = String.join("\n", lines) + scale + opener;
        if (box != null && box.getStage() == stage && text.equals(shown) && scale == scaleShown) return true;
        shown = text;
        scaleShown = scale;
        if (box != null) box.remove();
        box = new Table();
        box.setTouchable(Touchable.disabled);
        box.setBackground(new Shade());
        box.pad(4f * scale);
        // Short of the game's quick slots, at the top in the middle.
        float wide = Math.max(90f * scale, Math.min(180f * scale, stage.getWidth() * 0.5f - 160f * scale));
        for (String[] r : rows) {
            box.add(label(r[0], scale, HEADING, false)).left().top().padRight(4f * scale);
            box.add(label(r[1], scale, Color.WHITE, true)).width(wide).left();
            box.row();
            box.add();
            box.add(label(r[2], scale, Boolean.parseBoolean(r[3]) ? GOOD : DIM, true)).width(wide).left().padBottom(2f * scale);
            box.row();
        }
        box.add(label(opener + ": quest log", Math.max(Math.min(2, scale), scale - 1), DIM, false)).colspan(2).right();
        box.pack();
        box.setPosition(6f * scale, stage.getHeight() - box.getHeight() - 6f * scale);
        stage.addActor(box);
        return true;
    }

    private static Label label(String text, float scale, Color colour, boolean wrap) {
        Label l = new Label(text, UiSkin.getSkin().get(LabelStyle.class));
        l.setFontScale(scale);
        l.setColor(colour);
        l.setWrap(wrap);
        return l;
    }

    /** A see-through dark ground behind the lines, so they read over the sky and over snow. */
    private static final class Shade extends BaseDrawable {
        @Override
        public void draw(Batch batch, float x, float y, float width, float height) {
            TextureRegion white = GameManager.renderer == null ? null : GameManager.renderer.flashRegion;
            if (white == null) return;
            Color was = batch.getColor().cpy();
            batch.setColor(0f, 0f, 0f, 0.45f * was.a);
            batch.draw(white, x, y, width, height);
            batch.setColor(was);
        }
    }

    /** /questtrack[?ui=0|1]: the lines on screen; with ui, the game's display shown (1) or hidden (0), for a picture. */
    static String info(Game g, int ui) {
        if (ui >= 0 && Options.instance != null) Options.instance.hideUI = ui == 0;
        StringBuilder out = new StringBuilder("{\"visible\":").append(visible).append(",\"onStage\":").append(box != null && box.getStage() == Game.ui)
                .append(",\"scale\":").append(scaleShown).append(",\"hideUI\":").append(Options.instance != null && Options.instance.hideUI).append(",\"lines\":[");
        for (int i = 0; i < lines.size(); i++) out.append(i > 0 ? "," : "").append(DevServer.quote(lines.get(i)));
        return out.append("]}").toString();
    }
}
