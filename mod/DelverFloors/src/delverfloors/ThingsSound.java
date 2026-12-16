package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.interrupt.dungeoneer.GameManager;
import com.interrupt.dungeoneer.entities.AmbientSound;
import com.interrupt.dungeoneer.entities.Entity;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.entities.PositionedSound;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Level;
import com.interrupt.dungeoneer.game.Options;

import java.lang.reflect.Method;

/**
 * How loud a sound is, and from which side, as the game itself works it out, for the proofs. The test copy's
 * sound is off, so nothing is heard; the figures are the game's own methods asked with the player and the eye
 * where they are (what the game would play) and moved to the stacked spot (what it plays now, since the sound's
 * turn is taken that way: Things.takeStackedTurn).
 *
 * A sound's loudness is the game's: 1 at the sound, falling to 0 at its radius, by the larger of the two
 * distances along the map (height doesn't count), before the player's sound setting. Its pan is -1 to 1, from
 * which side of the eye it is.
 */
final class ThingsSound {
    private static Method soundVolume, ambientVolume;

    private ThingsSound() {
    }

    /**
     * The volume and pan of a sound as its next turn would work them out, with the player and the eye moved by
     * (sx, sy) for it (0, 0: where they are). A plain sound's volume goes by the player, an ambient one's by the
     * eye; both pans go by the eye.
     */
    static float[] figures(PositionedSound sound, float sx, float sy) {
        Player player = Game.instance.player;
        PerspectiveCamera camera = GameManager.renderer.camera;
        float setting = Options.instance.sfxVolume;
        player.x += sx;
        player.y += sy;
        camera.position.x += sx;
        camera.position.z += sy;
        try {
            Options.instance.sfxVolume = 1f;   // figures before the player's setting, which is 0 in the test copy
            float volume;
            if (sound instanceof AmbientSound) {
                if (ambientVolume == null) {
                    ambientVolume = AmbientSound.class.getDeclaredMethod("getPositionalVolume");
                    ambientVolume.setAccessible(true);
                }
                volume = (Float) ambientVolume.invoke(sound);
            } else {
                if (soundVolume == null) {
                    soundVolume = PositionedSound.class.getDeclaredMethod("getPositionalVolume");
                    soundVolume.setAccessible(true);
                }
                volume = (Float) soundVolume.invoke(sound);
            }
            return new float[] {volume, sound.getPositionalPan()};
        } catch (Exception problem) {
            Main.log("could not ask a sound how loud it is: " + problem);
            return new float[] {Float.NaN, Float.NaN};
        } finally {
            Options.instance.sfxVolume = setting;
            player.x -= sx;
            player.y -= sy;
            camera.position.x -= sx;
            camera.position.z -= sy;
        }
    }

    /**
     * A silent sound for the proofs: the game's own ambient sound, kept where it is put, that plays nothing and
     * notes on each of its turns the volume and pan the game would give it then. It is never saved.
     */
    static final class Probe extends AmbientSound {
        float heardVolume = Float.NaN, heardPan = Float.NaN;
        int turns, stackedTurns;
        long lastTurnFrame = -1;
        /** The figures on every turn while recording. */
        final StringBuilder record = new StringBuilder();
        boolean recording;

        Probe(float x, float y, float z, float radius) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.volume = 1f;
            this.persists = false;
            this.artType = Entity.ArtType.hidden;
            this.soundFile = null;
        }

        @Override
        public void tick(Level level, float delta) {
            float[] now = figures(this, 0f, 0f);
            curVolume = now[0];
            heardVolume = now[0];
            heardPan = now[1];
            turns++;
            if (Things.inStackedTurn) stackedTurns++;
            lastTurnFrame = Gdx.graphics.getFrameId();
            if (recording) {
                Player p = Game.instance.player;
                Layout layout = Layout.now;
                // The player's real floor: during a stacked turn they are moved by the shift for it.
                float px = p.x - (Things.inStackedTurn ? Things.shiftedX : 0f), py = p.y - (Things.inStackedTurn ? Things.shiftedY : 0f);
                record.append(String.format(java.util.Locale.ROOT, "%s{\"frame\":%d,\"volume\":%.4f,\"pan\":%.4f,\"stackedTurn\":%b,\"playerFloor\":\"%s\"}",
                        record.length() == 0 ? "" : ",", lastTurnFrame, heardVolume, heardPan, Things.inStackedTurn,
                        Layout.name(layout.floorAt(px, py))));
            }
        }

        @Override
        public void init(Level level, Level.Source source) {
            // Nothing to load: it plays nothing.
        }

        @Override
        public void onDispose() {
        }
    }
}
