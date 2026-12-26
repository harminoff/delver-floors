package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton.TextButtonStyle;
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.interrupt.dungeoneer.game.Colors;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.input.Actions;
import com.interrupt.dungeoneer.input.ControllerState;
import com.interrupt.dungeoneer.overlays.Overlay;
import com.interrupt.dungeoneer.overlays.OverlayManager;
import com.interrupt.dungeoneer.overlays.WindowOverlay;
import com.interrupt.dungeoneer.ui.SpinnerButton;
import com.interrupt.dungeoneer.ui.UiSkin;

/**
 * What every window of the mod's own is made from: one of the game's (WindowOverlay), with a turn of its own in place of the
 * game's for the controller and the arrow keys. As in the game's, the stick, the D-pad or the arrows go through buttonOrder,
 * A (the game's Use) or Enter presses what is chosen, and its Inventory button shuts the window; besides that:
 *
 *   - B shuts it too;
 *   - a window under another takes no part (the game gives them all their turns, so the one beneath took every press);
 *   - the press that opened a window does nothing in it;
 *   - what is chosen has a frame of its own: the game only changes the colour of its words, which some of ours have already;
 *   - what is chosen stays so, and looks it, when the window is made again;
 *   - it is made again when the player goes over to a controller or back, for the words that name a key or button;
 *   - its small words are drawn at least two dots of the screen to a dot of the font, and a whole number of them, or letters
 *     lose lines on a small screen (the Steam Deck's 1280 by 800);
 *   - it is drawn smaller, whole, on a screen with no room for it.
 */
abstract class PadWindow extends WindowOverlay {
    /** How long an arrow key is held before it goes on, and then between one step and the next. */
    private static final float HOLD = 0.35f, REPEAT = 0.13f;

    private boolean fresh = true, padThen;
    private Actor lit;
    private ControllerState.DPAD held;
    private float wait;
    private float laidOutW, laidOutH;
    /** A plain button chosen, as it looks; made again with the window, whose pictures may have been changed by another mod. */
    private TextButtonStyle framed;

    // ---- for each window to say

    /** The stick or an arrow pushed: whether the window has done something of its own with it. */
    boolean way(ControllerState.DPAD to) {
        Actor on = chosen();
        if (to != ControllerState.DPAD.LEFT && to != ControllerState.DPAD.RIGHT) return false;
        if (on instanceof Slider) {
            Slider s = (Slider) on;
            s.setValue(s.getValue() + (to == ControllerState.DPAD.LEFT ? -s.getStepSize() : s.getStepSize()));
            return true;
        }
        if (on instanceof SpinnerButton) {
            ((SpinnerButton<?>) on).setValueNext();
            return true;
        }
        return on instanceof CheckBox;
    }

    /** Whether what can be chosen is laid out in rows, gone through by where each thing is; else one after another. */
    boolean rows() {
        return false;
    }

    /** What is chosen pressed. */
    void press(Actor on) {
        for (EventListener l : new com.badlogic.gdx.utils.Array<EventListener>(on.getListeners())) if (l instanceof ClickListener) ((ClickListener) l).clicked(new InputEvent(), on.getX(), on.getY());
    }

    /** What a button looks like, chosen or not. */
    TextButtonStyle look(TextButton b, boolean chosen) {
        if (!chosen) return UiSkin.getSkin().get("default", TextButtonStyle.class);
        if (framed == null) framed = chosenStyle(null);
        return framed;
    }

    /** Whether the window has words that name a key or a button, so that it is made again when the player changes over. */
    boolean namesKeys() {
        return true;
    }

    // ---- what is chosen

    Actor chosen() {
        return gamepadSelectionIndex == null || gamepadSelectionIndex < 0 || gamepadSelectionIndex >= buttonOrder.size ? null : buttonOrder.get(gamepadSelectionIndex);
    }

    private void go(ControllerState.DPAD to) {
        if (buttonOrder.size == 0) return;
        if (chosen() == null) gamepadSelectionIndex = 0;
        else if (rows()) gamepadSelectionIndex = across(to);
        else gamepadSelectionIndex = (gamepadSelectionIndex + (to == ControllerState.DPAD.DOWN || to == ControllerState.DPAD.RIGHT ? 1 : buttonOrder.size - 1)) % buttonOrder.size;
    }

    /** The thing next to the one chosen: along its row, or in the nearest row above or below with anything in it. */
    private int across(ControllerState.DPAD to) {
        boolean level = to == ControllerState.DPAD.LEFT || to == ControllerState.DPAD.RIGHT;
        int by = to == ControllerState.DPAD.RIGHT || to == ControllerState.DPAD.UP ? 1 : -1;   // the stage's y goes up
        Vector2 from = middle(chosen()), at;
        int best = gamepadSelectionIndex;
        float least = Float.MAX_VALUE;
        for (int i = 0; i < buttonOrder.size; i++) {
            at = middle(buttonOrder.get(i));
            float along = (level ? at.x - from.x : at.y - from.y) * by, off = Math.abs(level ? at.y - from.y : at.x - from.x);
            if (along < 3f || level && off > 3f) continue;
            float far = level ? along : along * 1000f + off;
            if (far < least) {
                least = far;
                best = i;
            }
        }
        return best;
    }

    private static Vector2 middle(Actor a) {
        return a.localToStageCoordinates(new Vector2(a.getWidth() / 2f, a.getHeight() / 2f));
    }

    /** What is chosen shown so, and the rest not. */
    private void light() {
        Actor on = chosen();
        for (Actor a : buttonOrder) {
            if (a instanceof TextButton && !(a instanceof CheckBox)) {
                TextButtonStyle style = look((TextButton) a, a == on);
                if (((TextButton) a).getStyle() != style) ((TextButton) a).setStyle(style);
            }
            Label name = buttonLabels.get(a);
            if (name != null) name.setColor(a == on ? Colors.PARALYZE : Color.WHITE);
        }
        if (on == lit) return;
        if (lit != null) for (EventListener l : lit.getListeners()) if (l instanceof ClickListener) ((ClickListener) l).exit(new InputEvent(), lit.getX(), lit.getY(), 0, null);
        if (on != null) for (EventListener l : on.getListeners()) if (l instanceof ClickListener) ((ClickListener) l).enter(new InputEvent(), on.getX(), on.getY(), 0, null);
        lit = on;
    }

    // ---- its turn

    @Override
    public void onShow() {
        padThen = Pad.using();
        super.onShow();
        if (padThen && gamepadSelectionIndex == null && buttonOrder.size > 0) gamepadSelectionIndex = 0;
    }

    @Override
    public void tick(float delta) {
        if (!running) return;
        timer += delta;
        ControllerState pad = controllerState = Game.gamepadManager.controllerState;
        ControllerState.DPAD to = arrow(delta);
        if (pad.dpadEvents.size > 0) to = pad.dpadEvents.first();
        boolean press = pad.buttonEvents.contains(Actions.Action.USE, true) || pad.menuButtonEvents.contains(ControllerState.MenuButtons.SELECT, true) || Gdx.input.isKeyJustPressed(Input.Keys.ENTER);
        boolean back = pad.menuButtonEvents.contains(ControllerState.MenuButtons.CANCEL, true) || !press && pad.buttonEvents.contains(Actions.Action.MENU_CANCEL, true);
        if (fresh) {
            fresh = false;
            to = null;
            press = back = false;
        }
        if (back && !back()) {
            pad.clearEvents();
            pad.resetState();
            OverlayManager.instance.remove(this);
            return;
        }
        if (to != null && !way(to)) go(to);
        if (press && chosen() != null) press(chosen());
        else other(pad);
        if (running && (namesKeys() && Pad.using() != padThen || ui.getWidth() != laidOutW || ui.getHeight() != laidOutH)) {
            padThen = Pad.using();
            if (padThen && chosen() == null && buttonOrder.size > 0) gamepadSelectionIndex = 0;
            makeLayout();
        }
        light();
        Game.gamepadManager.menuMode = true;
        Game.gamepadManager.tick(delta);
    }

    /** The button that shuts a window pressed: whether the window has a use of its own for it now. */
    boolean back() {
        return false;
    }

    /** Any other of the controller's buttons, once a frame (ControllerState.buttonEvents). */
    void other(ControllerState pad) {
    }

    /** The arrow key pressed, or held long enough to go on. */
    private ControllerState.DPAD arrow(float delta) {
        ControllerState.DPAD now = Gdx.input.isKeyPressed(Input.Keys.UP) ? ControllerState.DPAD.UP : Gdx.input.isKeyPressed(Input.Keys.DOWN) ? ControllerState.DPAD.DOWN
                : Gdx.input.isKeyPressed(Input.Keys.LEFT) ? ControllerState.DPAD.LEFT : Gdx.input.isKeyPressed(Input.Keys.RIGHT) ? ControllerState.DPAD.RIGHT : null;
        if (now != held) {
            held = now;
            wait = HOLD;
            return now;
        }
        if (now == null || (wait -= delta) > 0f) return null;
        wait = REPEAT;
        return now;
    }

    // ---- how it is laid out

    @Override
    protected void makeLayout() {
        framed = null;
        super.makeLayout();
        if (gamepadSelectionIndex != null && gamepadSelectionIndex >= buttonOrder.size) gamepadSelectionIndex = buttonOrder.size == 0 ? null : (Integer) (buttonOrder.size - 1);
        stageTable.validate();
        laidOutW = ui.getWidth();
        laidOutH = ui.getHeight();
        Table frame = (Table) stageTable.getChildren().first();
        float w = frame.getPrefWidth(), h = frame.getPrefHeight(), scale = Math.min(1f, Math.min((laidOutW - 4f) / w, (laidOutH - 4f) / h));
        frame.setTransform(scale < 1f);
        frame.setOrigin(w / 2f, h / 2f);
        frame.setScale(scale);
    }

    /** The size to draw small words at: near the one wanted, but at least two dots of the screen to a dot of the font, and a whole number. */
    float size(float wanted) {
        float dots = ui == null || ui.getWidth() <= 0f ? 0f : Gdx.graphics.getWidth() / ui.getWidth();
        return dots <= 0f || wanted >= 1f ? wanted : Math.max(2, Math.round(wanted * dots)) / dots;
    }

    // ---- looks

    /** A button chosen: gold words in a gold frame, on its own picture (null: a plain button's). */
    static TextButtonStyle chosenStyle(Drawable on) {
        TextButtonStyle style = new TextButtonStyle(UiSkin.getSkin().get("gamepad-selected", TextButtonStyle.class));
        style.up = new Framed(on == null ? style.up : on);
        style.down = new Framed(on == null ? style.down : on);
        return style;
    }

    /** A picture, which may be see-through, with a gold line round it. */
    static Drawable framed(Drawable in) {
        return new Framed(in);
    }

    /** A picture with a gold line round it. */
    private static final class Framed extends BaseDrawable {
        private static final float WIDE = 1.5f;
        private final Drawable in, line = FloorsMenu.pixel(Colors.PARALYZE);

        Framed(Drawable in) {
            super(in);
            this.in = in;
        }

        @Override
        public void draw(Batch batch, float x, float y, float w, float h) {
            in.draw(batch, x, y, w, h);
            line.draw(batch, x - WIDE, y - WIDE, w + 2 * WIDE, WIDE);
            line.draw(batch, x - WIDE, y + h, w + 2 * WIDE, WIDE);
            line.draw(batch, x - WIDE, y, WIDE, h);
            line.draw(batch, x + w, y, WIDE, h);
        }
    }

    // ---- dev

    /** For /pad: the window up, what is chosen in it, and how many things can be. */
    static String info() {
        Overlay up = OverlayManager.instance == null ? null : OverlayManager.instance.current();
        if (!(up instanceof PadWindow)) return DevServer.quote(up == null ? "" : up.getClass().getSimpleName());
        PadWindow w = (PadWindow) up;
        Actor on = w.chosen();
        return "{\"is\":" + DevServer.quote(w.getClass().getSimpleName()) + ",\"at\":" + w.gamepadSelectionIndex + ",\"of\":" + w.buttonOrder.size + ",\"says\":" + DevServer.quote(on instanceof TextButton ? ((TextButton) on).getText().toString().trim() : on == null ? "" : on.getClass().getSimpleName()) + "}";
    }
}
