package delverfloors;

/**
 * The story's woodlot by the town (STORY.md, the first jobs): trees that can be felled, and the logs they leave.
 *
 * Nothing yet: the place for it is cut (OverworldLand.make calls plant before any other tree is put), and a land is the
 * same with it as without. Only a land made with the story has one (Overworld.story).
 */
final class OverworldWood {
    private OverworldWood() {
    }

    /** With the land, after its roads and before its plants: the woodlot's trees, where no other may then grow. */
    static void plant(OverworldLand l) {
        if (l.o.story < 1) return;
    }
}
