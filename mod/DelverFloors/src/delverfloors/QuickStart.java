package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.controllers.Controller;
import com.badlogic.gdx.controllers.ControllerListener;
import com.badlogic.gdx.controllers.ControllerManager;
import com.badlogic.gdx.controllers.Controllers;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;
import com.interrupt.dungeoneer.game.Game;
import java.lang.reflect.Field;

/**
 * For tests only: a game started without two waits that prove nothing. The game lists the PC's game controllers as it
 * opens (10 seconds of nothing on the PC it was measured on), and fades in from black over 13 seconds, which every test waited out before its
 * first picture. A start took 27 seconds and takes about 4 without them, and a test may start twenty games. Never in a player's
 * copy, nor where a person plays (DELVERFLOORS_PLAY): both keep their controllers and their fade.
 */
final class QuickStart {
    private QuickStart() {
    }

    /** The game told there are no controllers before it asks: it is started before its first screen, so in time. */
    static void noControllers() {
        if (Gdx.app == null) return;
        try {
            Field field = Controllers.class.getDeclaredField("managers");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            ObjectMap<Object, ControllerManager> managers = (ObjectMap<Object, ControllerManager>) field.get(null);
            if (!managers.containsKey(Gdx.app)) managers.put(Gdx.app, new None());
        } catch (Exception problem) {
            Main.log("the controllers are looked for after all: " + problem);
        }
    }

    /** The fade from black over, as the level's first frame is drawn. */
    static void noFade() {
        Game.flashTimer = 0f;
    }

    private static final class None implements ControllerManager {
        private final Array<Controller> controllers = new Array<Controller>();
        private final Array<ControllerListener> listeners = new Array<ControllerListener>();

        @Override
        public Array<Controller> getControllers() {
            return controllers;
        }

        @Override
        public void addListener(ControllerListener listener) {
            listeners.add(listener);
        }

        @Override
        public void removeListener(ControllerListener listener) {
            listeners.removeValue(listener, true);
        }

        @Override
        public Array<ControllerListener> getListeners() {
            return listeners;
        }

        @Override
        public void clearListeners() {
            listeners.clear();
        }
    }
}
