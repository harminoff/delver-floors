package delverfloors;

import com.interrupt.dungeoneer.game.Game;

/**
 * The story's castle outdoors (STORY.md): the hill it rises out of, the castle risen, its four wards broken one by one
 * as places are laid to rest, and its gate.
 *
 * Nothing yet: the places for it are cut (OverworldLand.make calls site right after the town's is chosen, and stage is
 * for OverworldStory.rested to call), and a land is the same with it as without. Only a land made with the story has
 * one (Overworld.story).
 */
final class OverworldCastle {
    private OverworldCastle() {
    }

    /**
     * With the land, once the town has its place and the walk from it is known (walk: squares on foot from the town to
     * each square, Float.MAX_VALUE where there is no way), before the entrances and the places of interest are given theirs.
     */
    static void site(OverworldLand l, float[] walk) {
        if (l.o.story < 1) return;
    }

    /** The castle's wards: n of the four broken (0 to 4; at 4 its gate is open). Asked outdoors, as a place is laid to rest. */
    static void stage(Game g, int n) {
    }
}
