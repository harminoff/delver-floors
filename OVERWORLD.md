# The game's overworld: a trial

A trial run on 2026-12-17 to answer one question: could an overworld with our random dungeons behind entrances, as in
Caves of Qud, be built on the unfinished overworld that is still inside Delver 1.08? Nothing here is built. This is what
was found, so the next session need not find it again.

**The answer: no. Build an outdoor level of our own, of a fixed size, and use the game's warps for the entrances.** The
warps are the part that works, and they work for any level.

## What the game has

- `com.interrupt.dungeoneer.game.OverworldLevel` (a `Level`), `OverworldChunk`, and in `game\terrain`
  `OverworldTerrainGenerator`, `TerrainNoise`, `FoliageGenerator` and `threading\OverworldGenerationThread`. The level
  keeps 7 by 7 pieces of 25 squares round the player, makes new ones as the player moves and drops the far ones.
- Land from noise (hills, small bumps, ridges), trees and bushes from more noise, and hand-made maps pasted into about
  one piece in ten (`areasOfInterest`, `randomInterestChance`), with fixed ones by piece (`areas`, "0,0" the start).
- The released game never uses it. What drives it is the engine's test mod `Outside`
  (`..\Doom Delver\reference\delverengine\test_mods\Outside`): a `data\dungeons.dat` with one level of class
  `OverworldLevel`, twelve maps, and textures. The engine's licence is zlib. Rule 2 still holds: none of it goes into
  this repository.
- The released game does have the outdoor theme (`generator\Outdoor`), a sky (`sky.png`, `meshes\sky.obj`), tree
  prefabs and `audio\env_outdoor.mp3`.
- `TriggeredWarp` (`Game.warpToLevel`, `Game.doLevelExit`): a door to another level, generated or from a file, saved
  under its own travel path, with the player put back where they left.

## How it was run

The `Outside` mod was copied into the test copy's `mods` folder as a plain data mod: the game reads
`data/dungeons.dat` from mods (`Game.buildLevelLayout`), so level 0 became the overworld. A slot whose `game_N.dat` says
the tutorial was seen starts there. The game was started with no `DELVERFLOORS_*` set, so this mod was a player's copy
and left the level alone. A second, throw-away mod answered requests on 127.0.0.1:47850. All of it is in the
git-ignored `test\overworld-trial` (source, logs, figures) and `test\shots\overworld` (44 pictures); a fresh test copy
wipes neither, but neither is kept by git.

## What was found

Figures are from four runs on one PC, with no frame cap.

| | State | What was seen |
|---|---|---|
| Loads and draws | works | Hills, trees, ruins, a still dusk sky with stars, fog from 10 to 75. About 330 frames a second standing. The first frame of a new game took about 11 s (49 pieces built at once). |
| Light | partly | Lit by the level's sky light only. The time of day's colour is set to black every frame, so there is no day or night. |
| Walking far | broken | A piece of land was missing in 94% of frames while moving, up to 9 of 49 at once, sometimes the player's own for seconds. The game builds a piece's drawing on a worker thread that has no OpenGL context: 69 errors in the logs ("No OpenGL context found", `StaticMeshPool`). |
| Walking at all | partly | The test mod's ridges are cliffs about 4 squares high: a walk stalled after 84 squares. Distance was covered by gliding the player. |
| The same land on return | broken | After going 168 squares away and back, 32 of 121 squares had other heights (by up to 2.0) and every bush had moved. Reused pieces seem to keep old state (read from the code, not proved). |
| What changes outdoors | broken | A piece's things are `transient` and made again from the seed. Only what the pasted places' markers make (monsters, potions) goes in the level's own list and stays changed; those are never dropped, so they pile up (24 monsters after a long walk, some 190 squares off). |
| Pasted places | partly | They appear (8 in the first 49 pieces) and their markers make monsters. Whether they sit right on the land was not seen clearly. |
| Monsters | partly | They notice and attack when close. No spawning (`spawnMonster` is empty) and no path finding (the level's `init` never sets it up). |
| The map | broken | The page is blank and the corner map an empty box (`updateSeenTiles` is empty). |
| Saving | broken, one line mends it | `Level.preSaveCleanup` throws a NullPointerException: an overworld made from data has no list of squares. Given an empty one, it saved and loaded with the same seed and place. |
| A warp to a dungeon and back | broken, the same line mends it | Unmended, the warp saves first, so it hits the same error and the game hangs on the loading screen. Mended: a generated dungeon of 68 by 68 squares and 34 monsters was entered, 3 killed, left and entered again: 31 monsters and 3 corpses. The player came back to the exact spot. |
| A pit behind a warp | not settled | Going in, swapping a 3-floor pit in as `Main.install` does, and coming back worked, and the pit was saved under its travel path. The pit itself came out broken: `Settings` takes its themes from the game's list of levels, which the test mod had replaced with the one overworld. |
| With Delver HD | works, same holes | It draws, at about 230 frames a second standing. |
| Co-op | not tried | |

From the code alone: the land's noise has fixed seeds, so the hills are the same in every game; the level's seed picks
only the places and the decoration.

## Why not build on it

Mending it means overriding most of `OverworldLevel` in a subclass: building pieces without the worker thread, a clean
start for reused pieces, saving what changes outdoors, path finding, the map, spawning, light. That is writing it again.
It also has no fixed grid, and `Layout`, `FloorsPaths` and `FloorsMap` all take a level to be one.

## If an outdoor level of our own is built

The three big pieces of work:

1. **The land from a seed**: heights as sloped squares, cliffs that can be walked round, trees and rocks, and places put
   on it. It has to stay cheap: the game's overworld held about 26,000 things in its 49 pieces.
2. **The entrances**: warps into generated dungeons and into our pits, mazes and stacked dungeons, with themes that
   don't come from the game's list of levels, and each dungeon's layout saved under its own travel path
   (`ThingsSave` writes one layout a slot today).
3. **Life outdoors**: monsters that spawn and find their way over slopes (`FloorsPaths` on a big level), the map, and
   the sky, fog and light.

A dungeon behind a warp is another level, reached with a short load. Looking down into one from the surface, as the
floors of one level are seen from each other, is not part of this.
