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

- **The land** (first `Overworld.make`, now `OverworldLand`, below): one ordinary level of 136 by 136 squares (8 by 8 of
  the game's pieces; 170 by 170 since the town) under the game's sky. Heights come from the seed as sloped squares, every corner shared by the four squares round it, so the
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
  behind an entrance. Since the town, the orb is replaced by the quest's thing (below); the stand-in is kept for games
  saved before.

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
  again. Walked in on foot by the test on seed 9, and then by the user, who went in, left and went back in.
- **The game makes a dungeon of its own, and it is thrown away**, each first time a maze or pit of ours is gone into
  (the warp is marked generated). The time that costs was not measured apart.
- **The orb is the wrong thing to fetch.** Taking it shows the game's "return to the surface and escape" and starts its
  end of the game, which the stand-in has to call off. Mended by the town's quests (below).
- **Monsters outdoors need a spawner of our own**, and none was seen fighting or finding its way over the slopes.
- **The game's dungeon behind an entrance is always of the first depth** (the warp sets no `dungeonLevel`), and its
  theme is always the dungeon's.
- **A game stopped without saving after leaving a dungeon loads inside it again**: the game writes the player's file
  as it leaves, before it takes the travel path off. Quitting by the menu saves again. Seen once, by killing the game.
- **Dying behind an entrance** was not tried. The game's death deletes the whole save.
- **The look**: always dusk; the rock at the edge shows as a dark wall against the sky (still so: drawing the outdoor
  squares as the game's own sky, `Tile.drawWalls` off, did not take it away).
- **With Delver HD, in co-op, and from the Custom Game menu**: not tried, and the menu has no such style.

## The land, the town and the quests (2026-12-17, second step)

Asked for next: the things to fetch, a town to trade in, land of many kinds, buildings and ruins, all placed so they
seem put there for a reason. Ways of doing it were read first (Red Blob Games on noise, biomes and roads; Martin
O'Leary's scoring of town sites; least-cost roads with slope squared; Caves of Qud's villages and their quests; Pixel
Dungeon's one-giver, one-thing quests). The numbers are our own.

### What it is

- **`OverworldLand`** makes the land in six steps, all from the seed:
  1. Heights from noise, highlands where a second noise is high, a rim of hills round the edge, marsh pools where the
     land is low and wet, eased so all of it can be walked.
  2. The town where the land is flattest near the middle, near water but not at it (every place scored).
  3. Four entrances by how far they are to walk from the town (the game's own path cost: steps lengthened by slope
     squared, water 25 times over), one in each ring at 30, 48, 66 and 84 hundredths of the farthest walk, each on the
     most raised ground in its ring: the game's own dungeon nearest, then a maze of 3 floors, a pit of 4, a stacked
     dungeon of 3. Three ruins where their builders would have put them: a watchtower on the highest hilltop, a chapel
     4 to 9 squares from water, a farmstead on flat open ground about 36 squares from the town.
  4. Seven kinds of land by height, wetness (noise and nearness to water) and a blight: water, sand on the shore,
     meadow, forest, marsh, highland (the highest fifth and the steepest), and ash. The lookups are moved by noise so the
     borders wind, and a little dither. Flattened places are plain ground.
  5. Roads from the town to each entrance, nearest first, each the cheapest way over slope squared (woods, highland,
     marsh dearer, water 40 times, a winding noise) and along the roads before it, which cost a third; two wide where a
     noise says. Overgrown tracks from the nearest road to each ruin, patchy.
  6. Trees thick in forest, in clumps and alone on meadow, a few on marsh and highland (pines high up), none near roads
     and thinning for five squares from them; rocks on highland and steep ground, bushes by water, logs, and bones in the
     ash. The game's own grass and mist are kept off roads, the town, buildings, stone, sand and ash.
- **`OverworldTown`**: a cobbled square with the well, four streets, and up to 16 houses along them, their doors to the
  street. A house is raised ground under a pitched roof (each square's four corners its own), its sides the game's
  timbered walls, with a door (texture 42) on the street and windows (38) elsewhere. The elder stands by the well; four
  traders stand at the square's sides, each the game's own shop (`TriggeredShop`: weapons, armour, potions, scrolls)
  with a barrel, crate, pot or table beside them; a bard sits by the well. Lamps over the square, torches by some doors
  and on posts at the ends of the streets.
- **Ruins** are walls of raised ground that have fallen: lower towards a noise, gaps where it is high (corners kept
  more often), rubble (the game's `Rock Debris`) where they fell and round them, grass growing in. The watchtower's walls
  are tall and grey with vines, the chapel's carved, with an altar and a churchyard of headstones, the farmstead's low
  and plastered, with a barrel, a log and bones.
- **`OverworldQuests`**: the elder asks for one thing at a time, nearest entrance first ("The Blue Gem was carried into
  The Old Cellars, to the south-east"), and pays 40, 80, 120 or 160 gold for it by ring. Which thing is behind an
  entrance is the last number of its travel path, so the level behind knows without the outdoor level. The first time a
  level behind an entrance is made or gone into, its thing is put in: where the orb was, guarded by the orb's boss, in
  our maze, pit or stacked dungeon (the orb taken out); at the farthest square walked to from the way in, in the game's
  own dungeon. A trigger marks the level so it is never put in twice. The elder's word on each quest lives in the elder's
  own trigger, saved with the outdoor level by the game. The things are plain items of the game's (a lantern, a
  candlestick, a map, a gem, a scroll, a strongbox), six of them, four chosen by the seed.

### What was found

`tools\test-overworld.ps1 -Seed 9` passed: the land, the town and the ruins all there, walks from the town to all four
entrances, the elder spoken to, each entrance gone into, its thing there once in place of the orb, taken, brought out
and handed in (40 gold to 440, all four quests done), the maze gone into again with nothing put in again, saved there,
the game started again, and the elder's quests all done after the load. Seeds 1 and 23 were made and looked at.

| | State | What was seen |
|---|---|---|
| Making and starting | works | Made in 400 to 455 ms, started in 520 to 580 ms. About 20,000 things, 10,800 of them the game's decoration, 550 trees, 500 rocks, 760 things of ours. |
| Drawing | works | 780 frames a second standing in the town on seed 9, without Delver HD. |
| Path finding | works | `/paths`: 0 of 105,525 places differ from the game's own; the game's way took 37.8 s, the quick one 64 ms. |
| The land | works | Seed 9: meadow 37 hundredths, highland 22, ash 15, forest 17, water, shore and marsh 2 each. Seed 23: forest 23, ash 4. |
| The town | works | 8 to 12 houses. Their roofs and walls draw as meant; the people stand where put. |
| Walking | works | From the town to all four entrances on seed 9, along the roads, no replans. |
| Quests | works | All four on seed 9, by the dev requests (`/talk`, `/takething`), not by a person. |
| The shops | not tried | Placed and listed; nobody has bought anything. |

### What is not done, and what is weak

- **Nobody has played the town.** The elder is spoken to by `/talk` and the things taken by `/takething`; a person
  has not walked up and pressed Use on the elder or a trader, nor picked a thing up from the floor.
- **The houses can't be gone into.** The game draws a wall from the sky's height down to any square whose roof is lower
  than the sky, so a house with a room inside stands under a wall 12 high. It would need the rooms' squares drawn as
  sky with their ceiling kept (`drawWalls` off, `drawCeiling` on), which was not tried.
- **Crag tops can't be reached**: no ramp or stair leads up their cliffs yet, so they are scenery. The river's gorge
  can be walked along but not climbed out of except at a ford.
- **The town is always the same shape**: a square and a cross of streets; only the houses vary.
- **The quests are all "fetch one thing"**, and the rewards are gold only. The traders' stock never changes.
- **Houses still can't be gone into**, and the gable ends are plain plaster all the way up (no small gable window).
- **The town stands on a raised, flat plateau** with a skirt of steep ground round it, from how the ground is
  flattened (raised to its highest corner).
- **Monsters outdoors**: still none.
- **The ruins hold nothing to find**, and the land's things (rocks, logs, bushes) are the game's own few; there is
  no dead tree.

## Houses rebuilt and the land made wilder (2026-12-17, third step)

The user played it and saw torches floating in the air and windows above the eaves of the houses. Both were real:

- **The torches at the ends of the streets** stood on the game's `Wood Post`, which is a small trim for a wall, a
  quarter of a unit high. They now stand on its upright beam (`Misc Meshes`, `Wood Beam`, a unit high), on its street
  side. The torch by a door is now beside the door, not over the next window.
- **The windows in the gables**: a raised square's sides are one picture from the ground up to its roof, repeating
  each unit of height, so the end of a gabled house showed its window again in the triangle of the gable. Each side of
  a square can have its own picture (`bottomNorthTex` and the rest; from the square at y - 1 that side is north, at
  y + 1 south, at x + 1 west, at x - 1 east), and the houses now use that.

The houses follow how village houses are built: long and low with the eaves to the street, the door in the long side,
one storey under the eaves so the door and windows show once; the roof pitched about 37 degrees (it was about 25); the
gable ends plain timbered plaster, as a gable is, or the roof hipped (sloping on all four sides, every wall one storey,
windows round it), always hipped when the house is not longer than it is deep. Most have a stone chimney stack against
one end standing above the ridge, and some a woodpile, barrel or crate against the other end and a garden of dug rows
behind. Seed 9: 8 houses, 6 hipped, 5 chimneys, 4 gardens.

The land, after the game's tutorial level (read from its file, `levels/tutorial.bin`, offline: 60 by 60 squares, a
valley whose floor is 8 units below its rim, cliffs and ledges round a winding way down, a cave into the rock and a
chasm crossed by three of the game's wooden bridge pieces; the player climbs 0.5, so its walls are walls):

- **Mountains at the edge**: the land rises over 26 squares to near the height of the sky, and the edge of the map is
  solid rock (dark slate) instead of the game's plain wall, so the far view is of mountains and a rock face.
- **Crags**: where a noise is high, the land stands up in flat-topped blocks one or two steps of 1.6 above it, with
  cliffs round them (seed 9: 2,047 squares). None near the middle (the town) or the mountains. Walking and the roads
  don't go up or down a cliff, so the town, entrances and ruins are put only where they can be walked to.
- **A river** from one side of the map to the other, along the lowest ground with a noise to make it wind, two or three
  squares wide. Where the land beside it is low its banks slope down to it and it can be waded (a ford); where the land
  is high it runs between cliffs in a gorge, up to 4.4 deep on seed 9. Where a road or a track crosses water it goes on
  the game's wooden bridge pieces (`Misc Meshes`, `Wood Bridge`, a solid plank a square long that the player stands
  on), rising evenly from bank to bank. Seed 9: a river of 520 squares, 178 of them fords, one bridge of 3 pieces.
- **Cliff faces** take one rock picture for a stretch (dark slate, or dark stone with vines), not a square-by-square
  patchwork, which looked like a chessboard.

`tools\test-overworld.ps1 -Seed 9` passed with all of it: walks from the town to all four entrances arrived with no
replans, every quest done and paid (440 gold), save and load, no exceptions; made in about 0.5 s, started in 0.66 s,
860 frames a second in the town; `/paths` 0 of 105,253 places differ.

### The entrances made cave mouths

The user found the entrances plain: a block of rock with three walls of a notch. The game's own cave mouths were read
from its files (`levels/tutorial.bin` and the start level's): in both a short roofed tunnel goes into the foot of a
cliff whose top nearly meets the sky, about 1.3 to 2.5 high inside (the tutorial's) or 4 (the start's), dark stone with
vines on the walls, and the land round it high.

An entrance is now a crag of rough rock, 10 to 13 squares across and 4 to 5 high in its middle, its top uneven, its
face a rock picture for the land (dark slate, or dark stone with vines). In its south face is a cave mouth three squares
wide under a low, uneven roof (1.75 at the mouth), widening to a small hall behind and narrowing to a tunnel one square
wide that goes down into the dark; walking into its end goes in. A torch burns on the rock at each side of the mouth,
rubble lies by the way in, and in the deeper ones bones lie in the hall. Coming out, the player is stood in the hall
facing out.

The game draws a wall from a square's ceiling down to a lower roof beside it unless that square's wall picture is the
sky's (36, `drawWalls` off in the game's tile data). The first try had slabs of rock floating over the crag and over
the mouth, as high as the sky: the sky's walls down to the roof. Every open square's wall picture is now the sky's (the
pictures of steps and cliffs are their bottom pictures, which were already set), the sky over the mouth comes down to
the top of the rock, and the wall over the mouth is a short lintel of rock. That also took away the plain wall that
stood over the mountains at the edge of the map.

`tools\test-overworld.ps1 -Seed 9` passed with it: walks to all four entrances arrived with no replans, every quest done
and paid, save and load, no exceptions; 913 frames a second in the town; `/paths` 0 of 104,861 places differ.

## The elder's chain of quests (2026-12-17, fourth step)

Asked for next: smaller tasks first, such as "kill so many in that dungeon", working up to the fetches. Ways of doing it
were read first (Pixel Dungeon's Imp asks for so many of one kind; the first errands in Caves of Qud's villages are
near and small; quest-givers start the player close to the town and send them further and deeper as they go). The
numbers are our own. It was built by a second agent alongside the land and houses, then put together with them.

**What it is.** The elder gives one task at a time from a chain of eight laid down with the outdoor level: for every
entrance a small task and then its fetch. The small tasks are:

- a **kill**: so many of one kind of the game's monsters, 3 in the nearest place and one more for each ring out;
- a **deep**: down to the bottom floor of a level of floors and back;
- a **slay**: the guardian at the bottom, the orb's boss, one of the game's bosses.

The nearest entrance always has a kill, and the other three have a kill, a deep and a slay in an order from the seed.
They are given by ring, with a fetch counted a ring and a half further out than its small task: the nearest's kill, the
next's small task, the nearest's fetch, and so on to the farthest's fetch. The gold grows with the ring and the size of
the task (seed 9: 15, 30, 40, 70, 80, 100, 120 and 160), and a small task always pays less than the fetch from the same
place. The elder says plainly what and where ("Kill 3 mages in The Old Cellars, to the south-east."), and when spoken
to again, how far it has got. A thing fetched before it was asked for is still paid for.

**How it is kept and counted (`OverworldQuestWatch`).**

- **Where it is kept.** The task in hand, and how far it has gone, is kept on the player, in the game's own saved list
  of notes read (`Player.seenMessages`, under "dfo-quest", a name none of the game's notes has). It goes with them
  through the game's warps and is saved with them at the same moments as the place they are in. The elder's record of
  the chain stays in his trigger (`type|key|ring|state|need|reward|what` per quest; saves in the old three-field form
  are read as fetches).
- **Counting kills.** In the place the task names, the monsters are looked at every 15 frames, in the game's own dungeon
  as in ours: one seen alive and then with no health left has died there.
  - Only that place counts, and only the kind asked for, by a plain name. The game calls its monsters THIEF, THIEF2 and
    DRUIDETTE, so "thieves" covers THIEF and THIEF2.
  - A body already dead when the player arrives is never counted.
- **Topping up.** A kill short of monsters of its kind has them put in on arriving, 8 to 40 steps from the player on
  their floor. A slay with no boss alive has the orb's boss seen to (`Goal.seeToBoss`).
- **Deep** is done on reaching the bottom floor (`Layout.floorAt`).

**What was found.** `tools\test-overworld.ps1` passed on seeds 9 and 1:

- the chain was checked, and monsters killed in the wrong place counted for nothing;
- every quest was taken, done (by `/questkill`, `/questdeep`, `/takething`), handed in and paid what it named;
- a kill made in the game's own dungeon was kept over a save made there and a start again.
- put together with the cave mouths, the new land and the houses, both seeds passed again: walks to all four entrances
  arrived, all 8 quests were paid (seed 9 from 40 gold to 655, seed 1 to 645), no exceptions, 897 and 760 frames a
  second in the town, `/paths` with no place different.

The game's level-up window holds the game still, so no warp fires. A monster struck far off by `/questkill` dies
properly only when the player comes near, and its experience once stopped the test's next entrance (two runs of five).
The test now closes the window, as a player would.

**What is weak.** Nobody has played it.

- The kills are the game's own blow from the player, given by a dev request, not a swing.
- Any death of the kind in the place counts: traps and other monsters included.
- The monsters put in are always of the dungeon's kind, and the plain names know only the DUNGEON theme's monsters.
- There is one task at a time, no choice, no failing, and gold only.

## Beasts outdoors, and the elder's first quests to clear them (2026-12-18, fifth step)

Asked for next: enemies outdoors, only ones that are not people, put where they would live, and quests to clear some
of them as the first quests.

**The game's spawner would have brought people out.** The outdoor level had the game's `spawnMonsters` on. The game
then puts a monster of the level's theme in now and then, where the player can't see, while there are fewer than 3.
Outdoors the theme is DUNGEON, so these would be thieves, druids and mages. This was read from the game's code, not
watched. It is off now, in new games and in loaded ones.

**What it is (`OverworldCreatures`).** Lairs of the game's beasts, each kind where it would live:

| Kind | Where |
|---|---|
| spiders | in the woods, among their eggs (the game's `Spider_Egg`) |
| slimes | on the marsh and the shore |
| bats | under the crags and on the hills |
| worms | in the burnt land, with stones turned up |
| floating eyes | round a ruin, among bones |
| vampire bats | on the far heights only |

Nine lairs are looked for: one of each kind, the first five preferring ground nearer the town, then more spiders, bats
and slimes, and the vampire bats past 0.6 of the farthest walk. A lair is 2 to 7 of one kind: 3 near the town, more
further out, and stronger, as the game works out a monster's level from the player's level it is given (1 near the
town, more further out). It must be:

- on ground walked to from the town, 24 squares or more from it;
- 12 from an entrance, 20 from another lair, and 5 from a road;
- on one step of the land, its creatures within 3 squares of the middle.

Every creature carries its lair's name as its id (`dfo-lair-N-at-X-Y-PLACE`), which the game saves with it. Seed 9:
nine lairs, 38 creatures, 6 eggs, and no other monster.

**The first quests.** The elder's chain begins outdoors with the three lairs nearest the town on foot, of different kinds
where there are, nearest first: "Slimes have made a lair in the marsh to the north-east of the town. Kill all 4 of
them." It pays 5 gold and 2 a creature (13 for 4), less than the first dungeon's kill. Then come the eight before:
eleven quests in all. A clear is watched outdoors as a kill is watched inside: a creature of the lair seen alive and then
with no health left counts, and others count nothing. A lair thinned before it was asked for has its dead counted when
it is given, so it can always be finished.

**What was found.** Every kind showed where it was put (pictures of each lair). `tools\test-overworld.ps1` checks:

- the lairs, with no other monster and the spawner off;
- the chain beginning with three clears;
- a creature of another lair counting for nothing;
- a lair's first kill kept over a save outdoors and a start again;
- each lair cleared and paid;
- no monster but the lairs' outdoors at the end.

It passed on seeds 9 and 1:

- nine lairs each (38 and 36 creatures) and no other monster, at the start or the end;
- the clears were slimes, worms and bats on seed 9, and bats, slimes and floating eyes on seed 1;
- all 11 quests were paid, from 40 gold to 694 and 678;
- the walks to all four entrances arrived, there were no exceptions, and the town ran at 995 and 870 frames a second.

On both seeds the first clear's creature of another lair was of the next lair to be cleared, and the elder counted it
when he gave that lair.

**What is weak.**

- Nobody has played it: the kills were by `/questkill`.
- Lairs cleared stay empty, and nothing comes back.
- The beasts don't keep to their lairs: once they see the player they follow like any of the game's monsters.
- Floating eyes cast from afar, so the old ruins are dangerous early on.
- The game's own decoration and the land are not changed round a lair, but for the spiders' eggs and the bones.

