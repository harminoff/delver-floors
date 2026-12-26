package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.controllers.Controller;
import com.badlogic.gdx.controllers.ControllerListener;
import com.badlogic.gdx.controllers.Controllers;
import com.badlogic.gdx.controllers.PovDirection;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Options;
import com.interrupt.dungeoneer.input.Actions;
import com.interrupt.dungeoneer.input.GamepadBinding;
import com.interrupt.dungeoneer.input.GamepadDefinition;
import com.interrupt.dungeoneer.input.Xbox360Pad;

import java.util.Map;

/**
 * The player's controller, for the mod's own windows (PadWindow) and words: whether it is what they play with now (the last
 * thing touched, it or the keys and mouse), what its buttons are called, and the one button more than the game's own, which
 * opens the quest log: View (Share on Sony's), which the game gives nothing, or the first free after it if the player has
 * given it something in the game's options.
 *
 * The game reads the controller itself (GamepadManager) and tells only of the buttons it has a use for, so a listener of
 * ours stands beside its own.
 */
final class Pad {
    private static final String[] XBOX = {"A", "B", "X", "Y", "LB", "RB", "View", "Menu", "left stick", "right stick"},
            SONY = {"Square", "Cross", "Circle", "Triangle", "L1", "R1", "L2", "R2", "Share", "Options", "L3", "R3"};
    /** The buttons that may open the quest log, the first of them that the game's options leave free. */
    private static final int[] XBOX_LOG = {6, 9, 8}, SONY_LOG = {8, 11, 10};
    /** How far the mouse is moved, in dots within half a second, before it is taken to be in use. */
    private static final int MOVED = 12;

    private static boolean using, listening, failed, logPressed;
    private static int moved;
    private static long since;

    private Pad() {
    }

    /** Whether the controller is what the player last used. */
    static boolean using() {
        return using;
    }

    /** Every frame, menus and play alike. */
    static void everyFrame() {
        // Not before the game has looked for its controllers: asking is what takes long (QuickStart).
        if (!listening && !failed && Game.gamepadManager != null) {
            try {
                Controllers.addListener(new Heard());
                listening = true;
            } catch (Throwable problem) {
                failed = true;
                Main.log("no controller can be heard: " + problem);
            }
        }
        long now = System.currentTimeMillis();
        if (now - since > 500) {
            since = now;
            moved = 0;
        }
        moved += Math.abs(Gdx.input.getDeltaX()) + Math.abs(Gdx.input.getDeltaY());
        if (Gdx.input.isKeyJustPressed(Input.Keys.ANY_KEY) || Gdx.input.justTouched() || moved > MOVED) using = false;
    }

    /** Whether the quest log's button has been pressed since last asked. */
    static boolean logPressed() {
        boolean was = logPressed;
        logPressed = false;
        return was;
    }

    // ------------------------------------------------------------------------------------------------------ its names

    /** Sony's have their buttons in another order, and the game tells them by the same word. */
    private static boolean sony() {
        try {
            Array<Controller> all = Controllers.getControllers();
            return all.size > 0 && all.first().getName().toLowerCase().contains("sony");
        } catch (Throwable none) {
            return false;
        }
    }

    private static String button(int number) {
        String[] names = sony() ? SONY : XBOX;
        return number >= 0 && number < names.length ? names[number] : "button " + number;
    }

    /** What the button for one of the game's actions is called, as the player has it set. */
    static String name(Actions.Action action) {
        GamepadBinding b = Actions.gamepadBindings.get(action);
        if (b == null) return "";
        return b.type == GamepadBinding.GamepadInputType.BUTTON ? button(b.number) : b.toString().toLowerCase();
    }

    /** The button that takes what is chosen. */
    static String take() {
        return name(Actions.Action.USE);
    }

    /** The button that shuts a window of ours: B, or the game's own for it if the player uses B to take. */
    static String close() {
        String b = name(Actions.Action.MENU_CANCEL);
        return b.isEmpty() || b.equals(take()) ? name(Actions.Action.INVENTORY) : b;
    }

    /** The number of the button that opens the quest log, or -1 if the player has given all it could be something else to do. */
    private static int logButton() {
        for (int n : sony() ? SONY_LOG : XBOX_LOG) {
            boolean free = true;
            for (GamepadBinding b : Actions.gamepadBindings.values()) if (b.type == GamepadBinding.GamepadInputType.BUTTON && b.number == n) free = false;
            if (free) return n;
        }
        return -1;
    }

    /** What the quest log's button is called, or "" with none. */
    static String log() {
        int n = logButton();
        return n < 0 ? "" : button(n);
    }

    // ------------------------------------------------------------------------------------------------------ listening

    /** Hears every button. It answers false to all of them, so the game's own listener hears them too. */
    private static final class Heard implements ControllerListener {
        @Override
        public boolean buttonDown(Controller controller, int number) {
            using = true;
            if (number == logButton()) logPressed = true;
            return false;
        }

        @Override
        public boolean axisMoved(Controller controller, int axis, float value) {
            if (Math.abs(value) > 0.5f) using = true;
            return false;
        }

        @Override
        public boolean povMoved(Controller controller, int pov, PovDirection way) {
            if (way != PovDirection.center) using = true;
            return false;
        }

        @Override
        public boolean buttonUp(Controller controller, int number) {
            return false;
        }

        @Override
        public boolean xSliderMoved(Controller controller, int slider, boolean value) {
            return false;
        }

        @Override
        public boolean ySliderMoved(Controller controller, int slider, boolean value) {
            return false;
        }

        @Override
        public boolean accelerometerMoved(Controller controller, int which, Vector3 value) {
            return false;
        }

        @Override
        public void connected(Controller controller) {
        }

        @Override
        public void disconnected(Controller controller) {
        }
    }

    // ---- dev

    /**
     * /pad?press=A[&with=keys]: a controller's button pressed and let go, by the name it has here (A, B, View, ...) or up, down,
     * left, right for its D-pad, given to the game's listener and ours as a real one's is. with=keys: the keys last used again.
     */
    static String dev(Map<String, String> ask) {
        if (Actions.gamepadBindings.isEmpty()) Options.SetGamepadBindings(new GamepadDefinition(new Xbox360Pad()));   // no controller here: as the game sets one
        String press = ask.get("press");
        Heard ours = new Heard();
        String did = "";
        if (press != null) {
            PovDirection way = "up".equals(press) ? PovDirection.north : "down".equals(press) ? PovDirection.south : "left".equals(press) ? PovDirection.west : "right".equals(press) ? PovDirection.east : null;
            if (way != null) {
                ours.povMoved(null, 0, way);
                Game.gamepadManager.povMoved(null, 0, way);
                did = "D-pad " + press;
            }
            for (int i = 0; i < XBOX.length; i++) {
                if (!XBOX[i].equalsIgnoreCase(press)) continue;
                ours.buttonDown(null, i);
                Game.gamepadManager.buttonDown(null, i);
                Game.gamepadManager.buttonUp(null, i);
                did = XBOX[i];
            }
        }
        if ("keys".equals(ask.get("with"))) using = false;
        return "{\"did\":" + DevServer.quote(did) + ",\"using\":" + using + ",\"take\":" + DevServer.quote(take()) + ",\"close\":" + DevServer.quote(close()) + ",\"log\":" + DevServer.quote(log())
                + ",\"window\":" + PadWindow.info() + "}";
    }
}
