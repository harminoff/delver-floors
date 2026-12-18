# The game's overworld: a trial

A trial run on 2026-12-17 to answer one question: could an overworld with our random dungeons behind entrances, as in
Caves of Qud, be built on the unfinished overworld that is still inside Delver 1.08? This is what was found, so the
next session need not find it again. The second half is the trial that followed the same day: an outdoor level of our
own, which is built (`Overworld.java`, `DELVERFLOORS_LEVEL=overworld`) and works.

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

## The outdoor level of our own: a trial (2026-12-17)

Built as the recommendation says, as a test level only (`-Level overworld`; the Custom Game menu doesn't offer it). The
end it is a step towards: a roguelike where the player goes from the land into random dungeons to fetch things, brings
them back for rewards, and buys and trades outdoors.

### What it is

- **The land** (`Overworld.make`): one ordinary level of 136 by 136 squares (8 by 8 of the game's pieces) under the
  game's sky. Heights come from the seed as sloped squares, every corner shared by the four squares round it, so the
  ground has no steps; no corner is more than 0.42 above the next, so all of it can be walked. Water lies in the low
  places, three squares of rock ring the edge, and trees stand in clumps (pines on the high ground). The grass, stones
  and mist are the game's own decoration for its outdoor theme (`Level.decorateLevel` with `generator/Outdoor`).
- **To the mod it is a level of one floor** (`Layout`, kind `overworld`), so the map, the saving and the quick path
  finding work on it as they are.
- **An entrance** is a rock five squares a side with a notch in its south face, and in the notch one of the game's
  warps (`TriggeredWarp`), fired by walking into it. The warp's travel path says what is behind it: `dfo-game-...` one of the game's own
  generated levels, left to the game from end to end; `dfo-maze-FLOORS-SEED`, `dfo-pit-...` or `dfo-dungeon-...` a level
  of floors of ours, which `Main.install` puts in where the game's warp arrives. The game saves each under its travel
  path, and the layout goes beside it under the same key (`ThingsSave` already wrote the key into the file's name).
- **The way back** is the game's: its exit door (`ExitTile`) leads back along a travel path instead of ending the game,
  and every level behind an entrance has one by its start.
- **A stand-in for a quest** (`Overworld.everyFrame`): an orb carried back out is taken from the pack and paid for with
  100 gold, and the game's end of the game, which taking the orb starts, is called off. The chase is off in a level
  behind an entrance.

### What was found

`tools\test-overworld.ps1 -Seed S` is the proof; it passed on seed 9, and the same steps were run by hand on seeds 1, 7
and 23. One PC, no frame cap, without Delver HD.

| | State | What was seen |
|---|---|---|
| Making and starting | works | Made in 160 to 200 ms, started in 225 to 280 ms. About 21,000 things, 20,000 of them the game's decoration, 460 to 570 trees. |
| Drawing | works | 550 to 690 frames a second standing. The sky, the water, the far land fading into the sky's colour. |
| Walking | works | From the start to all three entrances on seeds 7, 9 and 23 (one entrance on seed 1), over slopes and through water, never stuck. The steepest square rises 0.59 across. |
| The map | works | The page and the corner map fill in as the land is seen, water in blue. |
| One of the game's dungeons behind an entrance | works | 68 by 68 squares, 33 to 52 monsters. Left and come back to: the same level, and the player back at the entrance. |
| A maze and a pit of ours behind an entrance | works | Three floors each, with their orb, boss and exit door; `/goal` walked the pit's orb and door both ways. Left by the door, come back to: the saved one, not a new one. |
| Bringing the orb back | works | Taken in the maze, carried out by the door, paid for outdoors (40 gold to 140), and gone from the maze on going in again. |
| Saving | works | Saved inside the maze, the game started again: loaded inside, at the same spot, the gold kept; then out by the way out to the entrance. |
| Monsters outdoors | weak | The game's spawner put none in during 45 s in the open (it wants a square the player can't see, and outdoors most can be seen). It put one in while the orb was carried. |

Four things went wrong on the way and are mended:

- The level's name must start "Custom Game: ". Named otherwise it started in 10 s, all of it the game's path finding
  (`Pathfinding.reduce`), and so did every return from a dungeon. `FloorsPaths` takes only levels named so; its places
  and joins are the game's exactly (`/paths`: 0 of 67,070 differ, 9.7 s against 0.04 s).
- A level the game saves on leaving must have `needsSaving` set, or it is made anew on going in again.
- The game's warp leaves the player where they stood outdoors when the level it loads has no stairs up and no start of
  its own, as a saved level of ours has not. Coming in again, the player is put before the exit door (`Goal`'s
  `standX`, `standY`).
- The way the player faces is carried between levels. Coming out, they are turned to face out of the notch.

### What is not done, and what is weak

- **Played once, and the entrances did nothing.** They were first opened by Use, which the game aims only at a thing
  within 0.7 of the player and under the middle of the screen, and a warp can't be seen: the user stood at two of them
  and saw nothing. Now walking into the notch goes in (`PLAYER_TOUCHED`), a torch burns at each side of its mouth, the
  entrance's name shows when near, and coming back the player is stood outside the notch so as not to go straight in
  again. Walked in on foot by the test on seed 9; the name on screen has not been looked at.
- **The game makes a dungeon of its own, and it is thrown away**, each first time a maze or pit of ours is gone into
  (the warp is marked generated). The time that costs was not measured apart.
- **The orb is the wrong thing to fetch.** Taking it shows the game's "return to the surface and escape" and starts its
  end of the game, which the stand-in has to call off. The game's warp can put a thing of its own choosing in the level
  it makes (`objectivePrefabToSpawn`), and it has gold, shops (`TriggeredShop`), people to talk to (`Npc`,
  `TriggeredDialogue`) and a check of what the player carries (`TriggeredInventoryCheck`). None of those was tried.
- **Monsters outdoors need a spawner of our own**, and none was seen fighting or finding its way over the slopes.
- **The game's dungeon behind an entrance is always of the first depth** (the warp sets no `dungeonLevel`), and its
  theme is always the dungeon's.
- **A game stopped without saving after leaving a dungeon loads inside it again**: the game writes the player's file
  as it leaves, before it takes the travel path off. Quitting by the menu saves again. Seen once, by killing the game.
- **Dying behind an entrance** was not tried. The game's death deletes the whole save.
- **The look**: always dusk; the rock at the edge shows as a dark wall against the sky; an entrance is a plain block of
  stone; the three entrances are always one of each kind.
- **With Delver HD, in co-op, and from the Custom Game menu**: not tried, and the menu has no such style.
