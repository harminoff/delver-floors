package delverfloors;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.overlays.PauseOverlay;
import com.interrupt.dungeoneer.overlays.WindowOverlay;
import com.interrupt.dungeoneer.ui.UiSkin;
import com.interrupt.managers.StringManager;

import java.lang.reflect.Field;

/**
 * The game's pause menu with Quit last. The game makes it Resume, Options, Quit, and other mods (Delver HD, Delver
 * Multiplayer) add their buttons under that, which left Quit in the middle. Each frame the pause menu is up, if Quit is not
 * the last thing in it, its buttons are laid again in the same order with Quit moved to the end, a little apart, on screen
 * and for a controller. During an Adventure a Quest log button goes above it. Nothing is taken off the screen, so the other
 * mods, which put their button back only once it has gone, leave theirs where it is.
 */
final class PauseMenu {
    private PauseMenu() {
    }

    private static boolean failed;
    private static String quitText;
    private static Field orderField;
    private static TextButton logButton;

    /** Once a frame, before the game runs. */
    static void everyFrame() {
        if (failed || OverlayManager.instance == null) return;
        try {
            Overlay up = OverlayManager.instance.current();
            if (up instanceof PauseOverlay && up.visible) tidy((PauseOverlay) up);
        } catch (Throwable problem) {
            failed = true;
            Main.log("the pause menu is left as it is: " + problem);
            Main.trace(problem);
        }
    }

    private static void tidy(final PauseOverlay pause) throws Exception {
        if (pause.stageTable == null || pause.stageTable.getChildren().size == 0) return;
        Actor frame = pause.stageTable.getChildren().first();
        if (!(frame instanceof Table) || ((Table) frame).getChildren().size == 0) return;
        Actor inside = ((Table) frame).getChildren().first();
        if (!(inside instanceof Table)) return;
        Table content = (Table) inside;
        if (quitText == null) quitText = StringManager.get("overlays.PauseOverlay.quitButton").trim();
        TextButton quit = null;
        for (Actor a : content.getChildren()) {
            if (a instanceof TextButton && ((TextButton) a).getText().toString().trim().equals(quitText)) quit = (TextButton) a;
        }
        if (quit == null) return;
        final Game game = Game.instance;
        boolean addLog = OverworldLog.ours(game) && (logButton == null || logButton.getParent() != content);
        if (content.getChildren().peek() == quit && !addLog) return;

        Array<Actor> was = new Array<Actor>(content.getChildren());
        content.clearChildren();
        for (Actor a : was) {
            if (a == quit) continue;
            Cell<Actor> cell = content.add(a);
            if (a instanceof Label) cell.padBottom(8f);
            else cell.padBottom(1f).fillX();
            content.row();
        }
        if (orderField == null) {
            orderField = WindowOverlay.class.getDeclaredField("buttonOrder");
            orderField.setAccessible(true);
        }
        @SuppressWarnings("unchecked")
        Array<Actor> order = (Array<Actor>) orderField.get(pause);
        order.removeValue(quit, true);
        if (addLog) {
            logButton = new TextButton(" Quest log (" + OverworldLog.keyName() + ") ", UiSkin.getSkin().get(TextButton.TextButtonStyle.class));
            logButton.addListener(new ClickListener() {
                @Override
                public void clicked(InputEvent event, float x, float y) {
                    OverlayManager.instance.remove(pause);
                    if (game.player != null && game.player.hp > 0) OverworldLog.open(game);
                }
            });
            content.add(logButton).padBottom(1f).fillX();
            content.row();
            order.removeValue(logButton, true);
            order.add(logButton);
        }
        content.add(quit).padTop(6f).fillX();
        order.add(quit);
        Main.log("the pause menu laid again with Quit last" + (addLog ? ", under a Quest log button" : ""));
    }
}
