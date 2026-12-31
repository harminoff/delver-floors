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
  behind an entrance. Since the town, the orb is replaced by the quest's thing (below); the stand-in is kept for places
  that keep none.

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
  within 0.7 of the player and under the middle of the screen, and a warp can't be seen: the maintainer stood at two of them
  and saw nothing. Now walking into the notch goes in (`PLAYER_TOUCHED`), a torch burns at each side of its mouth, the
  entrance's name shows when near, and coming back the player is stood outside the notch so as not to go straight in
  again. Walked in on foot by the test on seed 9, and then by the maintainer, who went in, left and went back in.
- **The game makes a dungeon of its own, and it is thrown away**, each first time a maze or pit of ours is gone into
  (the warp is marked generated). The time that costs was not measured apart.
- **The orb is the wrong thing to fetch.** Taking it shows the game's "return to the surface and escape" and starts its
  end of the game, which the stand-in has to call off. Mended by the town's quests (below).
- **Monsters outdoors need a spawner of our own**, and none was seen fighting or finding its way over the slopes.
- **The game's dungeon behind an entrance is always of the first depth** (the warp sets no `dungeonLevel`), and its
  theme is always the dungeon's.
- **A game stopped without saving after leaving a dungeon loads inside it again**: the game writes the player's file
  as it leaves, before it takes the travel path off. Quitting by the menu saves again. Seen once, by killing the game.
- **Dying behind an entrance** was not tried. The game's death deletes the whole save. (Tried since, and no longer the only
  rule: "What a death is", at the end.)
- **The look**: always dusk; the rock at the edge shows as a dark wall against the sky (still so: drawing the outdoor
  squares as the game's own sky, `Tile.drawWalls` off, did not take it away).
- **With Delver HD, in co-op, and from the menu**: not tried. (It is on the menu now, as its own Adventure button: see
  the tenth step below.)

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

The maintainer played it and saw torches floating in the air and windows above the eaves of the houses. Both were real:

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

The maintainer found the entrances plain: a block of rock with three walls of a notch. The game's own cave mouths were read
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
- Lairs cleared stay empty, and nothing comes back on its own (a notice of the board's fills one again: the sixth step).
- The beasts don't keep to their lairs: once they see the player they follow like any of the game's monsters.
- Floating eyes cast from afar, so the old ruins are dangerous early on.
- The game's own decoration and the land are not changed round a lair, but for the spiders' eggs and the bones.

## The town's notice board (2026-12-18, sixth step)

The elder's chain ends after eleven quests. To keep the player going out and coming back for gold, the town has a notice
board (`OverworldBoard.java`) that never runs out. Kinds of quest were looked at in other games first: Doran and
Parberry's study of quests in four online role-playing games (each quest serves what the giver wants, as a verb and a
thing), the made-up village quests of Caves of Qud, and what is said of escort and timed quests (fragile and disliked).

**What it is.** A board on the north side of the town's square: two posts, a plank, three notices. Each notice is its own
thing to use: looking at it says what it asks and pays ("Take the notice: Clear the spiders in the woods (4): 26 gold"),
using it takes it. Using the notice in hand says how far it has gone, or hands it in. One notice is carried at a time,
beside the elder's task; taking another puts the first back up. When one is paid, a new one goes up in its place.

| Kind | What the player does |
|---|---|
| clear | kill every beast of a lair outdoors; a lair emptied before is filled again when its notice goes up |
| kill | kill so many of a kind behind an entrance (as the elder's kill) |
| deep | go down to the bottom floor of a level of floors |
| gather | bring so many things: wild apples in the woods or old skulls by a ruin, put down when the notice is taken; or spider fangs, slime jelly or worm hide, left by the beasts of a lair where they die while the notice is in hand |
| rescue | find someone of the town at the far end of a place behind an entrance (by the orb's place in a level of floors); coming within reach finds them, they go out ahead, and they stand in the town afterwards |
| deliver | take a parcel to the hermit, who lives by a campfire out in the land (a tent, a fire, a log), and who pays |

Escorting was left out on purpose: the one rescued goes out alone, so there is no one to keep alive on the way.

A new notice's kind and place come from the seed and how many were put up before it, each kind as likely as another and
nearer places likelier. None asks for the same kind and place as another up, nor for a lair the elder has asked about and
not been told is clear. The pay grows with the distance and the size of the task: about 18 gold for a gather nearby, 70
for the bottom of a far pit.

The board's record (the notices, how many were put up and paid, the lairs, the gathering grounds, the entrances and the
hermit's camp) is in a hidden trigger of its own, saved with the outdoor level. The notice in hand is kept on the player
beside the elder's task (`OverworldQuestWatch.JOB`), and both are watched at once.

**What was found.** By hand on seed 9, every kind was done once, a notice swapped, and the game saved and loaded with a
gather half done (2 of 4): the board, the count and the rescued herb-wife in the town were all as they were. The first
try put no hermit's camp and no woods to gather in: the farthest walk had been measured over the water, so every square
looked near. The hermit's camp also had trees through it, since it is put after them; their trees, rocks and bushes are
now cleared. A dev request holding the beasts out of the level (`/monsters?on=0`) makes a lair look empty, and a notice
put up then fills it again, so the test keeps the beasts in while it uses the board.

`tools\test-overworld.ps1` now does the board after the elder's chain: two notices swapped, then notices taken as they
come up until every kind has been done, each paid and a new one up in its place, and the board unchanged over the save
made in the maze. It passed on seeds 9 and 1, with no exceptions:

- seed 9: eight notices (two deliveries, a deep, a clear, two rescues, slime jelly, a kill), 297 gold, two of the town in
  the square afterwards;
- seed 1: six (a clear, a kill of mages, a rescue, wild apples, the bottom of the pit, a delivery), 218 gold.

**What is weak.**

- Nobody has played it: the kills, the gathering and the finding were by dev requests.
- In a level of floors the lost one sits by the orb's place, which is where its guardian is.
- The same person can go missing again once brought home (seed 1 asked for Old Hob twice running).
- The board is plain: a plank and three papers, and what a notice says is read only by looking at it.
- Things lying to be gathered stay in the land if the notice is put back up.
- The hermit's camp is only somewhere to deliver to; the hermit has nothing else to say or sell.

## The quest log (2026-12-18, seventh step)

With the elder's chain and a notice in hand at once, the player had no way to see either again but by going back to the
elder or the board. The quest log (`OverworldLog.java`) opens with J (L if J is given to something else in the game's
keys), or with View on a controller, anywhere in the outdoor level or behind its entrances, and shuts with the same, Esc or B. It holds the game still while open,
in the look of the game's own windows. The first task given says which key opens it.

It shows:

- the elder's task in hand: its short line and gold, what the elder said in full, and how far it has gone ("Killed 2 of
  4", "Down to floor 3 of 8", "You have it. Take it back to the elder."), in green once done;
- the notice in hand, the same way;
- the quests done, newest first (the last seven of up to fifty kept), with their gold and who gave them;
- the player's deeds: the elder's quests done of all, notices done, gold from quests, lairs cleared, guardians slain,
  things fetched, townsfolk rescued, parcels delivered, places gone into of all, the deepest floor reached; and the
  game's own monsters killed, secrets found, level and gold.

The elder's and the board's records are in the outdoor level, which a level behind an entrance can't read. So the log is
kept on the player, as the tasks in hand are: what a task says is written when it is given, and a quest done when it is
paid. Talking to the elder or using the board sets the counts of quests done from their records.

**What was found.** On seed 9, by dev requests: the log read the elder's first clear and a rescue notice outdoors, then the
same inside the Old Cellars with the herb-wife found; the clear and the rescue in the list of quests done once paid; the
third floor of the Sunken Maze as the deepest; and all of it the same after a save inside the maze and a start again.
`tools\test-overworld.ps1` checks that the log holds every quest the elder and the board paid, with the gold, the
counts and the rescued all tallying, and the same after its save and load. It passed on seeds 9 and 1 (19 and 17 quests
done, 951 and 856 gold from them), with no exceptions; the pictures of the log were looked at.

**What is weak.**

- The tests open the window with `/questlog`. The maintainer has seen it in play, which led to its pages (below).
- The quests done list says what was asked ("Kill 4 slimes in The Sunken Maze"), not what was done.

### The tasks on screen

The tasks in hand also stay on screen while playing (`OverworldTrack.java`): at the top left, short of the game's quick
slots, the elder's task and the notice, each its short line and a shorter word on how far it has gone ("Killed 2 of 4",
"Floor 3 of 8", "Take it to the hermit"), green once done ("Done. Back to the elder."), over a see-through dark ground,
with the log's key below. They are part of the game's own display, so they hide with it, and they hide while a window or
the inventory is open, after death, and when nothing is in hand. Pictured on seed 9 in the Sunken Maze and in the town;
`tools\test-overworld.ps1` checks the notice is on screen while it is held and nothing is once none is.

### The log's pages

The log is in three pages, with tabs at its top: **Current** (the elder's task and the notice in
hand), **Done** (the quests done, the last twelve, each with its gold and who gave it, and the count and gold of all of
them) and **Deeds** (the figures, in two columns). A click on a tab turns to it, as do left and right (or A and D), Tab,
and 1 to 3. Every page is drawn the size of the tallest, so the window doesn't jump, and the page open is kept to the
next opening. `/questlog?tab=current|done|deeds` turns it for a test.
`tools\test-overworld.ps1` turns the window to each page by name and pictures it; on seeds 1 and 9 each page read
right (17 quests done on both, 868 and 831 gold), and the pictures were looked at.

## Water and rocks outdoors (2026-12-18)

The maintainer, playing seed 1, found two things wrong.

- **Water looked laid on the land.** Low land had been raised to the waterline, so a lake's bed was a flat of sand at
  the water's height, and only squares with all four corners at the line were water: small pools level with the sand
  round them. The game draws water at its floor height with a dark strip down its edge, so such a pool looked like a
  sheet lying on the sand. Now a square with three of its four corners at the waterline is water, and every water square
  lies 0.15 below the waterline (`OverworldLand.SINK`), so its banks stand above it. The flats on seed 1 became ponds and
  streams with sandy banks. `/landcheck` counts water not clearly below the ground beside it, and the outdoor test fails
  on any.
- **A rock with one face.** The game's only rock (`Rock Debris`, `meshes/debris_0.obj`) is made to lean on a wall and has
  no back, so from behind or the side it was a thin edge. Each is now two, back to back, and has a face from every
  side.

Seed 1 was pictured where the maintainer stood: the pools now lie below sandy banks, and the rock shows a face from three
sides. `tools\test-overworld.ps1` passed on seeds 1 and 9 with every walk, quest, entrance and the save and load, with
no exceptions; seed 9, run with the water check, had none above its banks (3 pools).

A saved outdoor level keeps the land it was made with: the game saves its squares and things (`levels\<n>.bin`) and
loads them back, and they are not made again from the seed. A game saved before the fix, still had 399 water
edges level with the sand after a restart, so they began a new one. A change to the land reaches only new games until a
saved land is brought up to date on loading.


## A purpose, and rewards that grow with the player (2026-12-18, eighth step)

The maintainer asked for a reason to do the quests, and for rewards that are items, not only gold, which grow with the
adventure: always something better, or as good but different, never far too strong nor below the player. The elder was
to be the first steps, then send the player to the board, and go on giving his own quests beside it.

**Why.** The elder keeps what is left of the town's memory. When the ground split and the old ways under the hills
opened, beasts came up out of them, and the town's keepsakes were carried down. Each keepsake says why it matters when he
asks for it (the gate's lantern kept the beasts back; the founding stone has been cold since its gem was taken; the
town's purse pays the smith who arms the player), and he says what each did when it comes home. His smaller tasks each
give a reason too (the spiders take the sheep; the slimes foul the water).

**The elder first.** His first words tell the story. His three lairs by the town are the first steps, each with a
starter gift: a better weapon than they carry, a body armour, two health potions (a first wand and one potion since the
twenty-second step). When the third is paid he
tells the player about the board, which is shut until then (its notices hidden, a line in his hand on it), and says he
will still have tasks. His chain goes on beside the board, each of his later quests paying an item for whatever the
player is weakest in.

**Who pays in what.** Every notice is put up by one of seven of the town's folk, with a reason of their own, and pays
in what they make:

| Poster | Pays in |
|---|---|
| Bran the smith | blades (the game's swords, maces, hammers and daggers) |
| Odo the fletcher | bows (with ten arrows) |
| Hesk the armourer | armour: body, legs, head or shield, the slot most in need |
| Mirelle the jeweller | rings and amulets |
| Sabine the apothecary | potions, named for the player so they know them again |
| Father Aldo | scrolls |
| Old Quill the hedge-mage | wands |

A gather is put up by whoever wants the thing (spider fangs and wild apples the apothecary, slime jelly the hedge-mage,
worm hide the armourer, old skulls the priest); a rescue by the lost one's kin; the others by someone with nothing else
on the board. In play, using the board opens a window of its three notices side by side: who put each up and why, what
it asks, what it pays, and the item's figures beside the best the player has of the same ("Damage 3 to 6; yours: damage
2 to 3"), in green when it is better. A button (or 1 to 3) takes a notice or hands it in.

**How good** (`OverworldRewards.java`). The reward level is the player's level, one more for a place two rings out and
two for the farthest, and one more for the elder's slayings and keepsakes. It sets the best tier of the game's items
that may be given (weapons in five tiers, bows in six, armour in seven), the conditions (fine from level 3, excellent
from 6) and whether an enchantment may come (from 4). Of what that allows, the reward is better than the best the player
has of that kind or slot by at most about a third (half again for a starter gift), the smaller steps likelier; if
nothing is, the same strength in a different thing; and a player far behind their level is given the weakest of it, to
catch up. When the player already has better than the level allows, there is no item and the gold is doubled. A
notice's item is chosen when it is first seen and chosen again, until it is taken, if the player has come to have
better. Potions, scrolls and wands grow by level in kind and number rather than by measure.

`/rewards?sweep=1` runs a made-up player from level 1 to 12, taking every reward of the smith, fletcher, armourer and
jeweller as it comes and keeping the best: no reward may be weaker than what was had (by more than a twentieth, for a
different thing as good) nor more than a third better.

**What was found.** The first run on seed 1 found two faults. The second starter gift, a body armour, found nothing
better than what the player wore and paid double gold instead; a starter gift with nothing in its slot now goes to
whatever the player is weakest in (a Buckler there). And the board's window offered a Shortbow (damage 1 to 3) to a player
who had been given a Composite Bow (4 to 8) since the notice went up; the items are now chosen again when the window
opens and when `/board` is asked. The game's font has no semicolon, so the log's done list says "..., for a Buckler".

`tools\test-overworld.ps1` now checks that the board is shut before the elder's lairs and open after the third, with the
elder's words about it; that every quest that promised an item gave it; that the window shows three notices, each with
its poster, reason and pay; and the sweep. It passed on seeds 1 and 9 with no exceptions, and the pictures of the window
and the log were looked at:

- the sweep: 94 rewards given from level 1 to 12, 50 times nothing better, none breaking the rule;
- seed 1: the elder gave an Iron mace, a Buckler, two health potions, a Shortbow, a Skullcap, leather pants, a Ring and
  a Fine Amulet of Protection, a Composite Bow, an Iron cap and quilted leather pants; the board potions, a scroll, and
  double gold three times; 950 gold and 14 items from 17 quests;
- seed 9: much the same from the elder (an Unholy Amulet of Health among them); the board scrolls, a Lesser ice wand,
  and double gold three times; 921 gold and 14 items.

**What is weak.**

- Nobody has played it. The elder's and the notices' words, the gifts and the window were read in the test's pictures
  and figures only.
- The test player stays at level 1 (its kills are by dev requests), so after the elder's eleven gifts the smith,
  fletcher, armourer and jeweller had nothing better to give, and paid double gold. A player who levels up as they go
  will see more items; how fast items come against levels has not been tried in play.
- The elder gives an item for every quest, which may be too generous beside the board.
- Strength is one figure per kind (a weapon's middle damage, armour's protection): a weapon's speed and reach, and what
  an enchantment does beyond its numbers, are not weighed.
- A saved game from before keeps its board open from the start, and the elder's quests already given pay gold only.
- Nothing is sold yet: the gold has no use but the game's own shops in the town.

## Regions, places worth finding, and ways that open (2026-12-18, ninth step)

The maintainer asked whether the places behind the entrances are made once or change, and chose two answers: new entrances
that open further out as quests are done, and finished places that fall in and lead somewhere new. With it, the land was
to be made at random but with a purpose, by three ideas from a short video on worlds worth exploring (which could not be
read, so these were worked from their names): seeding each of the world's things from the land's seed, places of interest
put where they would be for a reason, and Voronoi cells for the kinds of land.

**Regions** (`OverworldRegions.java`). The land is cut into cells of 22 squares, each with a site at a random spot in
it; every square belongs to the region of the nearest site, measured from a place moved a little by noise so the
borders wave, and near a border the land is mixed with the next region's over a few squares. The town's region is
meadow, those under the mountains at the edge highland, and the rest are shared out: the blight (at most two, far out,
never beside the town), then marsh (only in the low middle: on the mountains' lower slopes a marsh came out dry), then
highland and forest, by a climate of wet and high read at each site; the rest meadow. Each kind shapes its heights
(meadow gentle and low, forest rolling, marsh at the water with pools and hummocks, highland in ridges, the blight
broken) and its crags, and each region has a seed of its own for how thick its trees are, how many are pines and how
many stones lie about. Seeds 1 and 9 have 64 regions: 12 or 13 meadow, 11 forest, 5 marsh, 7 highland, 2 blight and 26
or 27 under the mountains.

**Places of interest.** One in each inner region but the town's, up to twelve, put where it would be: the ruined
watchtower on a highland's peak, the chapel by the water in a marsh (a shrine in the others), the farmstead on flat
meadow about 36 squares from the town (standing stones on a low hill in the others), a woodsman's camp (tent, fire,
logs) in a forest's clearing, a cairn or an old mine on the other highlands, a burned altar in the hollow of the blight.
Each is made of the game's own things, flattened ground and an old track to it, and each has a crate to break holding
gold and a scroll, more the further out it is.

**Sealed entrances.** Four more cave mouths stand far out (beyond 58 squares from the town, on raised ground, each in a
region of its own), filled with fallen rock: the game's rocks heaped in the mouth and spilling out, and a hidden solid
block, so the player can't go in. They are rings 4 to 7, nearest first: one each of the game's own dungeon, a maze, a
pit and a stacked dungeon, in an order from the seed, at least a floor deeper than the first four and deeper further
out, the first two keeping the two keepsakes the first four do not. Quests there reward up to four levels above the
player's (`OverworldRewards.level`).

**The ground splits** (`OverworldOpenings.java`). After 10 quests done (the elder's and the board's together), and
every 5 after, the next sealed entrance opens: its rocks are taken away, its torches lit and the game's warp put in; the
board can send the player there; the elder's chain grows by a slaying or a descent there (a kill in the game's own
dungeon) and, while it keeps a keepsake, a fetch after it; a message says where it opened; and the elder tells of it
when next spoken to. At the same time the nearest of the first places whose quests are all done (nothing of the elder's
left there, no notice up or in hand for it, the player not in it) falls in: its warp is given a new way down, a new seed
and a floor more, so going in finds a place never seen, and the board's notices send the player there afresh. The
record is a hidden trigger saved with the outdoor level.

**What was found.**

- The first regions left the middle of the land mostly highland, and the marshes came out dry: the mountains at the edge
  rise over 26 squares, and a marsh on that slope is lifted out of the water. Regions are now shared out by kind, and a
  marsh goes only in the low middle. For the same reason, places of interest stay 26 squares from the edge: the first
  watchtower stood on the mountains' flank at (21, 33), where too few squares were level to strew the skulls a notice
  asks for (4 of 6 were found). It is now put on a hilltop that stands above what is round it, and the strewing looks
  wider when it finds too few spots.
- The rocks sealing a mouth were at first made one by one without the game's prefab, and were not drawn: the mouth
  looked open. They are now prefabs, taken away by where they lie. Taken out of the level, a solid rock still blocked
  until the game's index of still things was made again.
- The test starts its game again partway through, which let the openings fire in the middle of the elder's chain; it
  now holds them shut from the start of every game (`DELVERFLOORS_HOLDOPENINGS=1`) until the end.
- With the elder's eleven gifts carried, the pack had six places free, and six apples gathered filled it, so the next
  delivery could not be taken. Things gathered for a notice are now one of the game's stacks, as its arrows are: one
  place in the pack however many. `/quests` now lists the pack and its free places.
- The first sealed dungeon was no deeper than the first; every sealed place is now at least a floor deeper.

`tools\test-overworld.ps1` now checks the regions and places (each with its cache, each kind pictured), the four
sealed entrances shut with their rocks, a walk into one stopped at the rock; and at the end, once let go, that as many
opened as the quests done call for, with no rocks left and a warp in each, those not due still shut; that the elder has
a task in the first, that as many places fell in as the record says (their ways down changed), that the elder speaks
of it, that the first opened can be gone into, and that all of it is the same over a save outdoors and a start again.
It passed on seeds 1 and 9 with no exceptions, and the pictures were looked at:

- seed 1: 64 regions (13 meadow, 11 forest, 5 marsh, 7 highland, 2 blight, 26 under the mountains), 9 places of
  interest besides the 3 ruins; the sealed The Barrow Deeps (the game's own), The Black Well (a pit of 5), The Drowned
  Vaults and The Lost Galleries; after 17 quests two opened, and The Sunken Maze and The Shaft fell in (a maze of 4
  and a pit of 5 now); 942 gold.
- seed 9: 64 regions (12 meadow, 11 forest, 5 marsh, 7 highland, 2 blight, 27 under the mountains), 9 places; after
  17 quests The Drowned Vaults (a stacked dungeon) and The Long Drop opened, and The Sunken Maze and The Deep Halls fell
  in; 1,000 gold. The dungeon's depth was raised to 4 after that run, and it was opened, gone into and left again on
  its own.

**What is weak.**

- Nobody has played it. The land was looked at from above (`/land`) and in a few pictures of each kind of place.
- Places of interest are seen from six squares off in the test's pictures; some (the cairn, the burned altar) are small
  among the trees and rocks, and their caches are plain crates.
- A cave falling in is told by a message and the elder only: nothing is seen at the mouth, and a level saved behind
  the old way is left in the save unused.
- The far places' rewards are a level or more above the first four's, but the elder's new tasks there pay gold by a
  rule of thumb, not by how deep they are.
- The video the ideas came from could not be read; the three ideas were worked from their names alone.

## Adventure, and the mod's new name (2026-12-18, tenth step)

The maintainer found the outdoor level could only be started by `play.ps1`, and asked for it to be a thing of its own beside
Custom Game: a run of its own rather than one more style among the one-off games, which have settings it has no use for.
They named the mod **Delver: Expeditions** and the outdoor run **Adventure**.

- **An Adventure button** on the main menu, beside the Custom Game button (`FloorsMenu`). It opens a small window that
  says what an Adventure is and offers the menu's empty save slots ("Begin in slot 1"); a slot with a game in it says
  so, to be erased from the game's own menu first. Beginning one starts the game's loading as its Play button does,
  and the new game is the outdoor level from a new seed, whatever the Custom Game menu says. The loading screen says
  "A new Adventure", the save slot "Adventure" (the level's name, `Overworld.NAME`, was "Custom Game: Outdoors"; a game
  saved under that name is still known, `Overworld.named`). Begun again after a death, it is a new Adventure.
- The two buttons sit in the row under the slots, between whatever the game has there (its version number, the Discord
  button); when there is no room for all the Custom Game button says ("Custom Game: Pit, 8 floors"), it says
  "Custom Game: Pit", then "Custom Game".
- **The name.** What players read of the mod (its title in `modInfo.json`, the Workshop page and its title, the players'
  README, the setup's messages) is now Delver: Expeditions. The files a subscriber's launch line and logs name
  (`setup\CustomGameSetup.jar`, `customgame-log.txt`) keep their names, or every launch line would break. The code,
  the folders and the repository keep theirs.
- The map's page for the outdoor level says "The Wilds".

Tried by its menu in a test folder of its own (`play.ps1 -In advtest`): the two buttons pictured, the window pictured,
an Adventure begun in slots 2 and 3 (the town, seeds 983000 and 503200), saved, shown as "Adventure" in its slot and
gone on with by the game's Play; a Custom Game pit begun after it in another slot. Going back to the main menu from
outdoors had failed a frame (the outdoor level's work ran with no level); it no longer does. No exceptions after that.

**What is weak.** The Adventure has no settings: its size, its monsters and its light are as the trial made them. Not
tried with a controller, nor with Delver Multiplayer: a co-op run is still made from the Custom Game menu only.

## One way to start, and the pause menu (2026-12-18, eleventh step)

The maintainer found the main menu confusing: the Adventure and Custom Game buttons sat under the slots beside the other mods'
buttons, and looked like two ways to play at once, while Custom Game was really a setting that changed what Play did.

- **The game's way is kept**: choose a slot, then Play. Play on an empty slot opens a window (`FloorsMenu.NewGameWindow`)
  that asks what the new game is: Delver, an Adventure, or a Custom Game, whose own window now starts the game (Start).
  The two buttons under the slots, the Adventure's window of slots, and Custom Game's "off" are gone. What was begun last
  is chosen first (`Settings.start`, kept with the menu's settings). The game's own listener on its Play button is kept
  behind ours, so a slot with a game in it, and a slot's controller button, work as before.
- **The pause menu keeps Quit last** (`PauseMenu`): other mods add their buttons under the game's Resume, Options and
  Quit, so Quit was in the middle. Each frame the pause menu is up, if Quit is not last it is moved to the end, a little
  apart, on screen and in the controller's order. During an Adventure a Quest log button goes above it.
- **Co-op**: a new run hosted with Delver Multiplayer is a Custom Game when that was the last kind begun; Delver otherwise.

Tried by its menu in `test\advtest`, with Delver HD and Delver Multiplayer copied in from their own built mods: the
window pictured with each kind remembered (across a restart too); an Adventure, a Delver game and a Custom Game pit
each begun in slot 1; a saved Adventure gone on with by Play; the pause menu pictured as Resume, Options, Multiplayer,
Quest log (J), Quit, and as Resume, Options, Multiplayer, Quit in the pit; the Quest log button and Quit pressed. No
exceptions. Delver HD's built mod put no button on either menu in that copy, so the order with it was not seen.
`play.ps1`'s menu no longer sets a test level, which had made its menu take the co-op test's settings instead of the
menu's file.

## With other mods' monsters and weapons (2026-12-18)

The maintainer asked how the Adventure gets on with two Workshop mods that add data only: **Weapon Expansion Pack** (884334031:
about 70 blades by tier, a bow and four shields, in its `items.dat`) and **Enemy Pack Mod** (2806440139: about 30
monsters in its `monsters.dat`, under the game's themes DUNGEON, CAVE, UNDEAD and SEWER). Both were copied, with the
maintainer's leave, from their Workshop folder into the test copy's `mods` folder, and taken out again after.

- **The game merges them into its own lists**, and the Adventure draws from those lists, so they mostly work: on seed 9
  the pack's monsters were about half of those behind every entrance (26 of 47 in the game's own dungeon, 26 of 57 in
  the maze, 62 of 109 in the pit, 53 of 90 in the stacked dungeon), drawn with their own pictures; the weapon pack's
  iron blades lay in every place (2 to 6 in each); and the rewards took its weapons (`/rewards?sweep=1`: 93 given,
  none broken). Outdoors nothing changed: the lairs are a fixed list of the game's beasts. The town's traders are the
  game's shops and draw from the same lists (read from the code, not opened).
- **Kill quests named things that never move.** The pack has a bear trap and a slimer among its dungeon monsters, both
  with no speed, and the kinds a kill may name grew from 5 to 16 with them. Now a kind that never moves (`speed` 0) is
  left out (`OverworldQuests.kinds`): 14 with the pack. Its other monsters may be named, and most kill notices name
  them while it is on.
- **A kind gone from the game** (its mod switched off since the task was taken) would have left a kill no monster could
  count for, and none to put in. Now such a kill takes any monster and says so (`OverworldQuests.gone`), in its notice,
  the news, the quest log and the tasks on screen. Tried: the elder's "Kill 3 zombie thugs" taken with the pack on,
  saved, loaded without it; it read "Kill 3 monsters", counted a thief and two bats, and was paid. No exceptions.
- **Still weak.** The rewards lean to the weapon pack's halberds and glaives, which have the most damage at each tier
  (the better-than check looks at damage alone). A reward taken from a mod switched off since (the Iron sabre the elder
  gave for a lair in that trial) stays in the pack without its pictures; what the game does with it when held was not
  tried. `/overworld` now counts the monsters and items of the level by name (`monsterKinds`, `itemKinds`), and
  `/things` gives each monster's name.

## What a death is (2026-12-21, twelfth step)

An Adventure ended with the first death: the game deletes the save when its game-over screen goes. Now the player chooses
when one is begun (`FloorsMenu.DeathWindow`), and the game's death is stepped in front of (`OverworldDeath`).

| Rule | `Settings.death` | A death |
|---|---|---|
| One Life | `one` | The game's own: the Adventure and its save are gone. |
| Lost and Found | `found` | Wake at the last fire rested by. What was carried lies where the player fell |
| Safe Return | `safe` | Wake at the last fire rested by with everything. What was killed stays dead |

- **Fires** burn in the town, by every way down (the sealed ones too), in the hermit's camp and the woodsmen's. Used, one heals,
  saves and is where the player wakes next. Until one is used it is the town's. One Life's land has none, and is as it was.
- **Lost and Found keeps** what is worn, the weapon in hand (the best in the pack if none is), its arrows, keys and quest
  things. **It leaves** the rest of the pack, all the gold and the experience since the last level (never a level).
  They lie under a blue light with drifting motes, marked "Your pack" on the map, told in the quest log and on screen,
  and are taken back by walking over them. A second death loses them, all but quest things, which move to the new place.
- **Where they lie is always got to**: the last safe ground stood on, not the bottom of a chasm or the middle of a fall. A
  place that holds them does not fall in when its quests are done.
- **Monsters come back** with Lost and Found: those of a place are written down on the first arrival, and on an arrival after a
  rest or a death the missing are put back where they first stood. Never a guardian, and none within 4 squares of the way in.
  Safe Return leaves them dead, and the beasts outdoors stay dead with either.

### How it works

`everyFrame` looks at the player's health before the game does, and `struck` once more at the end of the frame, for a blow
struck in between (from another floor's monster); a player the game has already set dying is caught too, while the game-over
screen isn't up. The rule, the last fire, the count of rests and what was lost are kept on the player (`seenMessages`, saved
with them), the monsters in a hidden trigger in their level. The save is made on waking, so quitting doesn't undo a death.

### What was found

`test-death.ps1` (parts `own`, `floors`, `dying`, `safe`, `one`; each starts its own games) passed whole on seeds 1 and 9, and
`own` on 3 and 5 too:

- In the game's own dungeon and in a maze (6 layers), a pit (4 floors) and a stacked dungeon (3): the player fell at the bottom, woke by
  the fire whole, and took back every thing, the gold and the experience, over a save and a start again as well. Dying a second
  time first lost it all but the quest things.
- Saved while dying and loaded, the player woke. One Life still ended, with the save gone.
- The four monsters killed in the game's dungeon were all back on each of 4 seeds, and 9 of 9 in the maze. None came back without a rest.
- Killed by the spiders of a lair, not by a request: woke at the town's fire, 77 gold and three things left among them.
- A rest or a waking saves in 43 to 96 ms.
- `test-overworld.ps1` on seed 9 passed with it (One Life), before the last change to how monsters are paired.

### What is not done, and what is weak

- Nobody has played it. How hard Lost and Found is, how far a fire is from the bottom, and whether the monsters coming back is a
  chore are for a person to say.
- Not tried with a controller or with Delver HD. Co-op has no Adventure.
- There are no fires below: a death at the bottom of a deep place is the whole way down again.
- One early picture of the town, as a new game faded in, came out plain red. It was not seen again and the cause was not found.

## The story's base: the kit, the fliers and the first lairs (2026-12-21, thirteenth step)

`STORY.md` plans a story for the Adventure, in five branches. This is the first, `feat/adventure-base`. It mends what a
first play met (the elder's first quest was to kill bats, and the only wand in the pack was a greater fire wand), and it
cuts the seams the next three branches fill side by side. A land made now is the land it was, but for one record.

### What it is

- **The kit** (gone since the twenty-second step: a new Adventure begins with nothing) (`OverworldKit`, called from `Main.install` beside `OverworldDeath.begin`). A new Adventure is begun with an
  iron dagger in hand, leather armour and trousers worn, a lesser missile wand (20 charges), a health potion already known
  for one, and bread. The game's kit (`player.dat`) has a wand, a potion and a food by its dice: the wand is taken, whatever
  it is, and the potion and the food are left. A player the game made bare (a slot whose tutorial was never seen: nothing
  carried) is given all of it. Only what is missing is given, and no game file is changed.
- **Fliers within reach** (`OverworldCreatures.keepLow`, called by `Things.keepLow`). A bat, a floating eye or a vampire bat
  outdoors flies no more than 0.9 above the ground under it. The game has a wandering flier aim at a height anywhere
  between the floor and the roof, and outdoors the roof is the sky: an aim over 0.9 is changed for one between 0.45 and
  0.9, and a flier that is higher sinks at 2 a second. The ground is the highest under the corners of its body, so one
  over a crag's edge is not pressed against the rock.
- **The elder's first lairs** are chosen where the lairs are made (`OverworldCreatures.place`, `first()`), no longer by the
  elder (`OverworldQuests.begin`): the three nearest the town by walking that don't fly, of three kinds where there are
  three. Their creatures are at level 1 whatever ring they lie in. Each lair's place is chosen first and the lair filled
  once, at its level, as a monster can't be given a level twice.
- **`Settings.story`** (gone since the seventeenth step): 0 for an Adventure saved before, 1 for a new one. The mod is in beta,
  and it was decided that an Adventure saved with an older build need not keep working. Every Adventure has the story now, and
  what the steps below say of a land without it (`story=0`) is how it was tried then.
- **The story's record** (`OverworldStory`): a hidden trigger `dfo-story` under the town, `story 1|act|rested|stage` (the
  act, the places laid to rest, how many of the castle's wards are broken), and the act on the player as well
  (`seenMessages`), to be asked inside a place. The hooks are there and empty (`choresDone`, `event`, `rested(key)`, `ending`), with a call each frame.
- **Two empty files for the branches to come**: `OverworldWood.plant` (called before the plants are put in) and
  `OverworldCastle.site` (right after the town's site is chosen) with `OverworldCastle.stage`. Each is one line in
  `OverworldLand.make()`.
- **Requests**: `/story` (the record, the line on the player, what the land was made with, the kit given and what the
  player has of it; `act=N` sets the act), `/fliers` (each flier outdoors and how high it is over the ground; `low=0`
  lets them fly as the game has them, to compare). `/overworld` gives each lair's levels.
- **`test-overworld.ps1` in parts**: `-Parts land,chain,board,save,openings` (all of them with none named), `-Settings`
  for an Adventure's settings (`death=safe`), `-Player bare` for the player of a slot never played in. A part run alone
  sees to what it needs: the board opened by request, a sealed way opened by request, and its figures say so. A part's
  figures go to `overworld-<seed>-<parts>.json`. A new part is a name in `$known` and a block under `if (Want 'name')`.

### What was found

One PC, no frame cap, without Delver HD. Every picture was looked at.

| | What was seen |
|---|---|
| The whole test, seeds 9 and 1 | Passed, no exceptions: 18 and 17 quests done, two sealed ways opened on each, 454 and 427 frames a second standing |
| The kit, the game's kit player | Over the starts a Missile wand, a Storm wand or a Greater ice wand was taken and a lesser missile wand given, with a health potion and bread where the dice had dealt neither; once nothing was taken (the dice had dealt a lesser missile wand and a health potion) and only bread given. Always one lesser missile wand and no other, the dagger in hand, the armour worn, a health potion known for one, bread. Level 1, 8 health |
| The kit, a bare player | Seed 9: nothing taken, all six given, the dagger in hand and the armour worn. Level 2 and 12 health, as the game makes them. The elder's chain run with one on seed 1: all eleven quests done |
| The first lairs | Spiders in the woods, slimes in the marsh, worms in the burnt land, on both seeds, all at level 1. On seed 9 the nearest lair of all is bats in the crags, 43 squares' walk from the town, which is where the first play was sent; the three are 46, 52 and 77 |
| A bat's height, seed 9, the crags' lair, four bats read every 2 s for a minute | As the game has them (`/fliers?low=0`): 4.1 over the ground on average, 1.05 to 8.52, never within a blade's reach in 120 readings; one hung at 4.7 the whole minute. Kept low: 0.84 on average, 0.5 to 0.90, all 120 within. In the whole test (stood by the lair from a new game, 30 to 40 readings) 0.70 and 0.69 on average, 0.90 and 0.92 at most. The two pictures: bats against the sky over a rock 3 high, then at its foot |
| The story's record | `story 1|1||0` in a new land, `1|1` on the player, act 1; the same after a save inside the maze and a load, asked inside and back outdoors |
| A land made without the story (`story=0`) | No record, act 0, and every figure of the land the same as with it: 11,278 things, 554 trees, the nine lairs, the places, the walks to every entrance. Its pictures are the same |
| `test-death.ps1 -Parts own`, seed 9 | Passed: the kit's wand, potion and bread left where the player fell and taken back |
| Parts alone | `land` (seed 9), `chain`, `board` and `save,openings` (seed 1) each passed by itself |
| An Adventure begun from the game's menu (`play.ps1`, `/menu`: Play on an empty slot, Adventure, Lost and Found) | Story 1 and its record, a Greater ice wand taken and a lesser missile wand and bread given, 8 of 8 health, the town's fire burning. Once |

### What is not done, and what is weak

- **Nobody has played it.** Whether a lesser missile wand and a dagger are enough for three lairs at level 1 is for a
  person to say, and so is whether bats at head height are fair: they reach the player now as the player reaches them.
- **A bare player keeps the game's level 2 and 12 health**, a kit player has level 1 and 8. Left as the game makes them.
- **The game's own potion and food are kept** beside the health potion and the bread, so one kit has four things and
  another six. Every wand but a lesser missile wand is taken, another mod's among them.
- **Fliers can't climb.** Held to 0.9 over the ground under them, a bat meets a crag's side as a wall and goes round or
  stays. The highest seen was 0.91; one coming off a crag is over the low ground for a moment as it sinks.
- **An Adventure begun between this and the story's last branch** has a record at act 1 and none of the story's land (the
  woodlot, the castle's site, the sealed near entrances). The later branches must not be tried on such a save.
- **The hooks are empty** and nothing calls `OverworldCastle.stage` yet. `/story?act=N` sets the act and nothing follows.
- **Not tried**: a player's copy (no `DELVERFLOORS_TEST`; the menu's Adventure was begun once in a test game), Delver HD,
  a controller, co-op (which has no Adventure), and an Adventure saved before this loaded again: the code asks for the
  record first, and a land made with `story=0` stands in for one in the test, but no old save was to hand in this copy.
- Several of the test's pictures are red or of a wall close up: a monster's blow reddens the screen even when the player
  can't be hurt (the first lair's picture is taken among its spiders), and a place is come into facing a wall. The
  plain red picture the twelfth step could not explain may have been the same.

## The first jobs: apples, logs, a parcel, the pond and the hill (2026-12-21, fourteenth step)

The story's second branch, `feat/adventure-chores` (`STORY.md`, act 1): five small jobs from the elder before his chain.

### What it is

- **The woodlot** (`OverworldWood.plant`, `lot`, `tree`): one stand of 16 to 22 leafy trees in a patch of 9 by 9 squares, 21 to
  36 squares from the town on the side of the nearest wood, 2 squares apart so it reads as a place and can be walked
  through. Each is the game's own `Breakable` with the game's tree for its model, 6 hit points, and a log in what it
  leaves (`spawns`). Any blade fells one; the splinters are the game's, fewer and shorter-lived than a crate's, whose
  hid the log for half a minute. Every other tree in the land is a plain model as before. No axe and no stump: the game has neither.
- **The log**: a gathered thing (`OverworldBoard.LYING`, third in the list), a stack in the pack, lying as the game's own
  log model where the tree stood. No notice of the board asks for it.
- **The pond** (`pond`): a pool a few squares across in a free corner of the town's level ground, a little below its banks,
  with a lair of three slimes at level 1, `dfo-lair-pond-at-X-Y-the_pond`. (Where no corner had room there was no pond and no
  job: from the twenty-first step it is then dug outside the town.)
- **The five jobs**, put before the chain by `OverworldQuests.begin` (`OverworldWood.chores`; what they pay was changed in the
  twenty-second step, which has the table as it is now):

  | # | Job | Kind | Pays |
  |---|---|---|---|
  | 1 | 5 wild apples from the wood by the town | gather | 6 gold, bread |
  | 2 | 4 logs from the woodlot | gather | 10 gold, an iron sword |
  | 3 | A parcel to the hermit (which of the board's, by the seed) | deliver | 12 gold, 2 health potions |
  | 4 | The pond's 3 slimes | clear | 12 gold, a shortbow and ten arrows |
  | 5 | Up to the old stones (tower, cairn or camp) and look | visit | 15 gold |

  Gathered things are handed over as they are paid for. A parcel lost is given again on asking, apples and logs run short
  are topped up (new apples lie, a felled wood is no dead end), and with no hermit in the land the parcel's job is let go.
  Where the apples lay was put right in the twenty-first step: by squares alone some could not be got to.
- **A visit** is a new kind of quest: within 5 squares of the place, outdoors (`OverworldQuestWatch.reached`).
- **The elder** opens with a quiet town, says at the first talk that the fire is where the player will wake (only in a land
  with fires), and calls `OverworldStory.choresDone` once, when the fifth is paid. It begins the day the ground splits (the sixteenth step).
- **The hermit** takes the elder's parcel before looking at the board's notice, and pays nothing: the elder does.
- **Requests**: `/chores` (trees standing, logs and apples lying and carried, slimes, the hill, the jobs, how often
  `choresDone` was called; `stand=` puts the player by any of them, `pick=1` uses what lies in reach, `lose=1` loses the
  parcel, `hp=N`, `room=N` empties the pack of spare potions and food).

### What was found

One PC, without Delver HD, two other threads' games running beside it, so **no frame rate here counts** but where it says so.

| | What was seen |
|---|---|
| Fourteen lands (seeds 1 to 12, 47, 123), made and read | Every one has all five jobs, 16 to 22 trees, three slimes, ten lairs with the pond's, no water above its banks, no exceptions. By walking from the town: the woodlot 24 to 37 squares, the apples 26 to 70, the hill 30 to 50, the hermit 113 to 149. Read before the log's look, the splinters and some words were last changed; the land's making was not changed after |
| `-Parts chores`, seeds 9 and 1 | Passed. A tree falls to 3 blows of the kit's dagger (once to 2), with one log each time. Saved and started again with 2 or 3 apples of 5, and 2 logs of 4 with two trees down: all as it was. The parcel lost, given again once, walked to the hermit's camp and taken; nothing counted on the hill from the town, counted within reach on foot. `choresDone` once, the board still shut, the first lair next |
| The whole test, seeds 9 and 1 | Passed, no exceptions: 23 and 22 quests done (16 for the elder, all paid and kept over a save inside the maze; 7 and 6 for the board), three sealed ways opened on each, where without the jobs it is two. The first time through, two of the test's own checks failed (it counted the elder's quests without the five, and a level gained stood as a window over the log); put right, and all of it run again |
| The whole test without the story (`story=0`), seeds 9 and 1 | Passed, no exceptions: 18 and 17 quests done, eleven for the elder, two sealed ways, no jobs, no trees to fell, no pond |
| A land without the story beside `master`'s own (its code built and run in the same test copy), seeds 9 and 1 | The same: the picture of the land to the last dot, every place, lair and count, the elder's first words, his chain, the board's notices. Only the time to build it and what the game's dice put in the pack differ |
| `test-death.ps1 -Parts own`, seeds 9 and 1, a log felled first | Passed. The log lies with the rest of the pack where the player fell and is taken back with it. Then two deaths outdoors, the second before the first's things were fetched: six things left the first time, only the log the second |
| Frame rate, seed 9, lands made new, the other threads' games running, three seconds a figure | From the woodlot's south side looking at its 21 trees: 472, 474, 477 and 454 a second; the same place without the story: 463 and 489. Looking away: 601 and 607, without 589. At the start 489 to 501, without 460 to 487. No cost to be seen, but it was never measured alone. Several other runs stood at 60 exactly, with the story and without it: a cap came on in the middle of a game with the story off, from outside the game |
| The pictures | The woodlot reads as a stand of trees with the town behind it; after four are felled there is a gap to the sky. The log lies as a log, seen from its end and its side. On seed 1 a rock stands before the camera in both woodlot pictures. White chips lie round a felled tree for some seconds: the game's own, from any plain blade on anything that breaks |

Found on the way: an animal's lair near the woodlot sent spiders among the trees, so lairs keep 24 squares from it; the
game's font has no semicolon and a long message runs off both sides of the screen, so what is told on screen is
short lines.

### What is not done, and what is weak

- **Nobody has played it.** Whether five errands are a pleasant start or a slow one is for a person to say.
- **The third job is long**: the hermit's camp was placed for the board's notices, 113 to 149 squares' walk each way.
- **A parcel can be doubled** (mended in the seventeenth step): drop it, ask again, pick the first up.
- **The pack fills** (room made for it in the eighteenth step): a player who drinks, eats and drops nothing has no room for the last keepsake (23 places; the jobs add
  six things). The test met it on seed 1 and now makes room; a player has to drop something, and is told so by the game.
- **The log's picture in the pack** is the nearest the game has, not a log.
- **The castle's place for the fifth job** (`dfo-castle-site`) was tried once the castle was in (the next step's end).
- **Not tried**: a person playing, a player's copy (no `DELVERFLOORS_TEST`), Delver HD, a controller, felling with the sword,
  a bow or a wand, a tree on fire, and an Adventure saved by an older build (a land made with `story=0` stands in for one).

## The castle outdoors: the hill, the rise, the wards and the gate (2026-12-21, fifteenth step)

The story's third branch, `feat/adventure-castle` (`STORY.md`). A new Adventure's land keeps a hill for the castle that comes
up at the second act; until then old stones stand on it. The day the ground splits (the next step) calls for it.
All of it is `OverworldCastle`.

### What it is

- **The hill** (`site`, `find`, `cut`). 35 to 60 squares' walk from the town, on high ground, with room for a castle 23
  squares a side and 3 of flat ground round it (`BIG`), or for a keep of 17 (`SMALL`) where no hill has that. It is levelled
  at its top, crags and all; where that would lift a river's bed or the town through the slope of the land round it
  (`limit`), it is cut down to a height that does not; where neither will do, the search goes out to 90. Roads,
  lairs, places and plants keep off it. A track leads up from the nearest road.
- **The old stones**: stumps of the walls and towers to come, 0.3 to 1.25 high, a hidden trigger `dfo-castle-site` to stand
  at, and, but for One Life, a fire to rest by ("the old stones"; "the castle gate" once it has risen).
- **`stage(game, n)`**, the only thing the story calls. 0: it rises. 1 to 3: that many wards are broken. 4: the last breaks
  and the gate opens. It may be asked twice, or for a later stage at once. What stands at each stage is worked out from
  the record alone (`plan`), so a repeat, a skipped stage and a game loaded at any stage all come to the same castle.
- **The rise is in steps**, 30 a second for 5 seconds, not at once behind a white flash: the game can build the few pieces
  of the map it is in again each step, as it does for its own lifts, and no step shows. The towers' tops come first,
  their stone moving with them. A game saved while it rises has it standing when loaded.
- **The castle**: walls 4 high with towers of 6 at the corners, a gatehouse in the south side, a court (gone in the nineteenth step, and the door moved to the gate), a keep against the
  north wall. On each tower burns a ward, a violet fire. **A ward breaks** and its fire goes out, the tower's top falls in and
  a length of wall beside it comes down to rubble, never lower than 1.45, so none can be climbed. In order: south-west,
  north-east, north-west, south-east. The two in the south take some of the front with them, to be seen from the track.
- **The gate** is filled with rock until the fourth. Then the way is clear through the court to the keep's door, the
  game's warp, and behind it a castle of ours (`Settings.CASTLE`, 6 floors, from the land's seed) called The Risen Castle.
  Coming out puts the player before the keep's door.
- **What else knows of it**: `SightLines.changed` reads the squares again (it kept what it had read of the ground), the
  paths and the game's map are made again, and what the player lost on ground that changes is moved beside it
  (`OverworldDeath.moveLost`).
- **The record**: a hidden trigger `dfo-castle`, `castle 1|x|y|half|ground|sky|stage|walk|key`.
- **Requests**: `/keep` (where it is, its stage, the last rise's times; `stage=N` as the story asks; `stepped=0` puts it up
  at once, to compare; `now=1` skips the 5 seconds). `java -cp <classes>;<the game's jar> delverfloors.OverworldCastle 1 50` sweeps seeds.
- **`-Parts castle`** of `test-overworld.ps1`, in games of its own, as Lost and Found.

### What was found

One PC, no frame cap, without Delver HD. Every picture was looked at. Other test games ran beside these, so the times in the
tests' own figures don't count (two whole runs stood at 60 frames a second, seeds 9 and 1, where others gave 446 and 458; why was
not found); the rise was timed again alone.

| | What was seen |
|---|---|
| A hill, seeds 1 to 50 | All 50: 42 castles and 8 keeps (seeds 3, 5, 12, 19, 21, 22, 23, 34), 37 to 89 squares' walk, one further than 60 |
| A hill, seeds 51 to 1000 | 721 castles, 222 keeps, 8 further than 60, **7 with none** (161, 242, 497, 566, 640, 739, 987). In the four looked into (the first four) the town itself is shut off, 53 to 1,400 squares to be walked to from it. That is an old fault of the land and not looked into further |
| The castle's part, seeds 9 and 1 | Passed on both, no exceptions. Seed 9: the hill at (108, 40), 52 squares' walk from the town, 43 steps on foot to the stones. Seed 1: (82, 114), 60 and 57. At every stage from the stones to the open gate the wards alight, the rock in the gate, the torches, the warp and the walks were as they should be, the same asked twice and the same loaded from a save. Saved as it rose (0.65 and 0.67 up), it stood when loaded |
| Pictures | 43 a seed the same with everything drawn as with only what can be seen (0.000% of dots different). No step in the rise, no gap at the foot of a wall, nothing hung in the air |
| Getting in before the gate opens | Walked at the shut gate, the fallen front wall and the fallen side wall, 11 tries a seed with three wards broken: never in |
| In by the gate, seeds 9 and 1 | On foot from the fire to the keep's door and in: a castle of 6 floors, 229 and 237 monsters, one lich (level 13, level 11) on the bottom floor, loading 1.7 and 1.8 s. Saved inside and loaded. Out again before the keep's door |
| Falling there (Lost and Found) | What was lost where the east wall would stand, moved to beside it as the castle rose and taken back, on both seeds. Fallen inside: awake by the fire at the castle gate, the pack left in The Risen Castle and shown there |
| One Life and Safe Return, seed 9, by hand | One Life: no fire, the rest as it should be. Safe Return: fallen in the court and inside the castle, awake by the castle gate both times, the pack whole |
| The player on the hill as it rises, seed 9, by hand | Stood in the court, in the keep, on the south-east tower and in the gate: put beside the walls each time, and from there on foot to the stones |
| A small keep, seed 23, by hand | Rises and opens, seen over the town's roofs, on the map with its fire, no exceptions |
| The rise, seed 9, looking at it from the town, **no other Delver running** | 145 steps in 4.99 s; the mod's own work 0.18 ms a step, 0.74 at most; the longest frame while it rises 15 ms. 461 frames a second before, 441 while it rises, 518 after, 520 with the gate open; 733 before the open gate. As it comes to stand, one frame of 117 ms |
| The other parts, whole runs | Seed 1 passed (17 quests done, no exceptions). Seed 9 had one fault each of two times, and not the castle's: the pack was full by the board's sixth or eighth notice ("Your pack is full. Make room for the sack of flour."), and the test didn't make room (it does now, `Make-Room`, counted as `roomMade`); `-Parts board` by itself passed. With `story=0` seed 9 failed once and passed the next time: in the first, no square could be found in the game's own dungeon to put the elder's three mages in, and none were there |
| `test-death.ps1`, seed 9, all its parts | Passed, no exceptions. The first run failed: the castle's fire, first in the land, was fire 0 and moved the others' numbers on. It is listed last now |
| A land made without the story (`story=0`), seeds 9 and 1, beside a build of the commit before this branch | The same places, openings, fires, figures and log, and the same picture of the land from above. The count of things on seed 9 is 11,263 or 11,264 from one start to the next on both builds. `/keep` says there is no castle |

With the first jobs merged in, the two branches together were proved in four parts of the test on seed 9 only (`land`, `chores`,
`castle`, `board`; the fifth job leads to the old stones, is walked to and paid there), and on 14 lands the woodlot and the
pond keep off the hill and its track. The whole pass came with the event (the next step).

### What is not done, and what is weak

- **What is behind the gate** was the Custom Game's castle as it is, its orb of no use outdoors, until the seventeenth step.
- **Nobody has played it.** Whether the rise is worth watching, whether the stones make a player wonder, is for a person to say.
- **About one land in 140 has no hill**, and there `stage` does nothing (what the story comes to there is in the seventeenth step). The town being shut
  off in those is the thing to mend, as such a land can't be played at all.
- **One frame of about a tenth of a second as it comes to stand**, when the paths over the whole land are made again. It falls
  at the end of the rise, under the event's last shake.
- **A new land isn't the land it was without the story**: the hill keeps other things off it. On seed 9 a slimes' lair is by
  the shore and not in the marsh.
- **A quest can be left that can't be done** (mended in the seventeenth step), seen once and not of this branch's making: a kill in the game's own dungeon
  whose monsters found no place to be put (`OverworldQuestWatch.putIn`, 0 of 3 mages in The Old Cellars, seed 9 with
  `story=0`). The elder's chain stopped there for good, and a player could meet it: the game's dungeon differs from start to start.
- **From the town it is seen over the roofs**, from some squares and not from others; the elder says which way to look.
- **A keep's hill has few stones**, and they are low. The castle within is far bigger than the one outdoors and not its shape.
- **Not tried**: a player's copy (no `DELVERFLOORS_TEST`), Delver HD, a controller, co-op (which has no Adventure), a person's
  own eyes on the rise, and a small keep but by hand, on seed 23.

## The day the ground split (2026-12-21, sixteenth step)

The fourth branch of `STORY.md`, `feat/adventure-event`: acts 2 and 3, joined with the first jobs and the castle. The Adventure told of a split that had already
happened; now a new one begins before it, and the player sees it. All of it is the game's own monsters, skies and sounds.

### What it is

- **The quiet** (act 1, made with the land). The four cave mouths by the town are filled with rock as the far ones are
  (`OverworldOpenings.shut`), the lairs are chosen and written down but empty (`OverworldCreatures.Plan`, a hidden trigger
  `dfo-lairs`), the board is shut, and the sky is the game's evening one (`sky2.png`, blue over red) with a lighter ground.
- **The event** (`OverworldStory`). `choresDone(game)` begins it, called as the elder pays the last of his first jobs. It goes a step at a time, each kept in the record, and stops while a window holds the game:

  | Seconds | Step | What happens |
  |---|---|---|
  | 0 to 6 | 1 | The ground shakes harder and harder, the sky dims and the fog closes in from 58 squares to 24 |
  | 6 | 2 | A white flash, the earthquake's sound. The four mouths open together, the lairs fill, the sky and its light become the night every Adventure had, `OverworldCastle.stage(game, 0)`; act 2 |
  | 6 to 11 | 2, 3 | The castle rises on its hill, the ground shaking less and less; one more shake as it comes to stand |
  | 8.5 | 3 | Three looters in the town (the game's thieves, level 1), the elder shouts to arm, the board opens |
  | 15 | 4 | The sky and fog are clear again |

- **The looters** are put 7 squares or more from the player, no enemies at first. They turn on the player, all three,
  when one is struck or the player is within 5.5 squares, but never in the first 4 seconds. The elder gives no task while they
  are about. The beasts of the lairs within 40 squares of the town leave the player be until he has told of the day.
- **The telling** (act 3): what happened, which way to look over the roofs for the castle, its four wards, the board, and then the first of today's chain.
- **Laid to rest.** When both of the elder's quests in a place by the town are paid, `OverworldStory.rested` counts it,
  the elder and the screen say so, `OverworldCastle.stage` is called with the count (a ward breaks, at the fourth the gate opens), and with Lost and Found its monsters
  are no longer brought back by a rest (`OverworldDeath.roster` lets its list go). The fourth begins act 4: he says that
  the castle's gate is open (and, from the seventeenth step, gives his last task there).
- **A Story page** in the quest log, the fourth: what has happened, and the places laid to rest.
- **The far entrances** count quests from the event on, so the first act's jobs do not open one.
- **A land with no hill** (about one in 140) has no castle, and nothing waits for one: the day comes as in any other, the fifth job
  goes to the nearest place of interest, the elder speaks of four places to be laid to rest and of no castle or wards, each place at rest is
  told as so many of four, and the Story page leaves the castle out. After the fourth there was nothing more until the seventeenth step.
- **Waking in the raid** (`OverworldStory.calm`, called as the player wakes): the looters are no enemies again for 8 seconds
  at least and are put back 7 squares off, and beasts that had followed the player from a lair go back to it.
- **The ending** (`OverworldStory.ending`) turns the sky back to the evening's. Nothing called it but `/story?end=1` until the seventeenth step.
- **Requests**: `/story?event=1` (begin it), `event=2` (all of it at once), `looters=kill` or `turn`, `rest=K` (lay place K
  to rest), `end=1`. `/openings` lists the near mouths, `/overworld` the lairs waiting and how many of each are held back.

### What was found

**The three branches together**: the first jobs, the castle and this day, merged, were proved by one whole run of `test-overworld.ps1` on seed 9
and by `test-death.ps1 -Parts own` on seed 9 (2026-12-21): both passed with no exceptions, and every picture was looked at. Seed 1, the other
parts of the death test and Delver HD were not run on the three together. An earlier whole run stopped at the castle's part on a fault of the
test's own, and the death test failed twice before it passed, each time in its own steps (it had killed the three monsters outdoors, not in the
place laid to rest; then it asked for three fewer in the place and
found 33 and 32, and 38 and 35, 31 and 28, 20 and 17 in other runs: why is in the seventeenth step). The game's code was not changed for either.

- **The day.** Begun by the elder paying the fifth job; the castle rose while the ground shook, 0 to whole in the 5 seconds after the split, from a
  save made 2 seconds into the shaking too. Three looters, no far entrance opened early, the five jobs not counted.
- **The chain.** All 16 quests paid (5 jobs, 11 of the elder's); places laid to rest at the 5th, 7th, 9th and 10th of the 11, each breaking a
  ward (3, 2, 1, 0 left), the fourth opening the gate; the same after a save and a load. The castle behind the gate gone into: 229 monsters.
- **Frame rate** from one spot in the town with no other Delver running: 485 a second before the day, 424 after.
- **Room in the pack.** The test made room 7 times (2 in the chain, 5 on the board) and nothing went wrong, but in the board's last rounds
  there was nothing left to use up, with 3 places free where it needs 2: a longer run would fill it.
- **Weak** (mended in the seventeenth step): seen from before the elder, on seed 9, the words on screen lay over the castle as it rose.

What follows is the branch by itself, before the first jobs and the castle were merged in (the elder's first talk began the day
then, and no castle rose). One PC, without Delver HD unless said. The chores and castle threads were running games of their own, so **the frame rates
don't count**: 524 a second before and 493 after on seed 9, 545 and 490 on seed 1. Every picture was looked at.

| | Seed 9 | Seed 1 |
|---|---|---|
| `test-overworld.ps1`, whole | Passed, no exceptions | Passed, no exceptions |
| The mouths shut | 18 rocks in each; a walk at each stopped 1.3 squares before its face | The same |
| The lairs | 9 waiting, none alive; 35 creatures after, 14 of them held back till the telling | 9; 37, 15 held back |
| The shaking and the fog | The fog's end moved at most 9 squares a second | 8 |
| Saved 2.1 s into the shaking and loaded | Went on: looters, mouths open, once | The same |
| Saved in the raid and loaded | Three looters still, no enemies; all three turned on a player come near | The same |
| The mouths open | Each led to its own place: 29, 111, 103 and 89 monsters. The maze's walked into, the others by request | 41, 118, 122, 82 |
| The elder's chain | 11 quests paid; places laid to rest at the 5th, 7th, 9th and 10th; act 4 | The same |
| Quests in all, far mouths opened, places fallen in | 18, 2, 2 | 17, 2, 2 |
| Bats' height | 0.69 on average, 0.81 at most | 0.68, 0.90 |
| `test-death.ps1 -Parts own,floors` | Passed: 4 of 4 brought back; in a place laid to rest 46 monsters after each of two rests, none brought back. Dead in the raid after 4 s, woken by the town's fire, whole 5 s later, the looters 6 to 8.5 squares off and no enemies | Passed: 4 of 4; 26 and 26, none brought back; dead after 4 s, whole 5 s later, looters 5.8 to 8 off and no enemies |
| `test-overworld.ps1 -Settings 'story=0'`, whole | Passed, no exceptions | Passed, no exceptions |

- **Which build.** The lairs near the town were held back last of all. The whole tests with the story and the deaths on seed 1 were
  run after that; the deaths on seed 9 and the runs without the story just before it, with everything else in. In a land
  without the story nothing calls it.
- **A land without the story is as it was.** Made by this build and by the base's (`e8a35b7`), seeds 9 and 1: `/overworld`,
  `/board`, `/fliers`, `/squares`, `/questlog` and `/landcheck` the same but for times; `/quests` but for the kit's potions and food, the
  game's dice; `/things` but for the times and one of the fire's sparks; `/openings` but for three new names, all empty.
- **A player killed in the raid was killed again and again at the fire.** The first run of the death test met it: woken with
  life, 4 of 8 gone within 5 seconds, though no looter was an enemy. Left alone it went on for 30 deaths. The debugger said who
  struck: a spider of the lair 20 squares south, which had seen the player in the square and come in, while a thief stood
  in the very spot they woke on. Hence the calm on waking and the lairs near the town held back.
- **A player who stands still through the raid** (a play copy, seed 9, 8 health): the looters turned at 12 seconds, the
  first blow at 20, dead at 26. After each waking there were 12 to 18 seconds before the next blow.
- **In a play copy** the elder's telling comes in the game's own window a paragraph to a page, nine pages after his name.
  It was opened and pictured at its first page, and its later pages were not turned.
- **With Delver HD** (its built mod, once, seed 9): the sky dims, flashes and turns as without it, no exceptions. The clear
  sky at the ending was not seen with it: that picture is red from a looter's blow.

### What is not done, and what is weak

- **Nobody has played it.** Whether three thieves are fair to a One Life player with 8 health is for a person to say: a
  thief takes one health a second once beside them.
- **A land with no hill was not run with the event** (it was in the seventeenth step): what is said of it above is read from the code.
- **Joined, seed 9 alone was run**, and with Delver HD not at all.
- **The shaking** was read as a figure, not seen: the test holds the view still, and a picture doesn't show it. The sounds
  were not heard (tests are mute).
- **A looter that wanders off** more than 24 squares from the town is no longer waited for, and is still about.
- **Beasts held back** are held for as long as the elder is not spoken to: a player who walks off first finds the lairs near
  the town tame until one of their beasts is struck.
- **Followers are sent home only on a waking**. A lair near the town still sees a
  player in the square after the telling, as it did before.
- **Not tried**: a player's copy (no `DELVERFLOORS_TEST`), a controller, One Life through the raid with a person playing,
  Safe Return in the raid. Co-op has no Adventure.
- The "GFX ERROR" square behind the pack left in the game's own dungeon was the elder's Blue Gem: its picture number, and the
  Silver Candlestick's, were 8 too high (a row of the game's items), so one was a blank and the other a shield. Mended (93 and 90).

## The lord of the castle, and the ending (2026-12-21, seventeenth step)

The last branch of the story, `feat/adventure-finale`. The story stopped at the castle's open gate; now it has a last task, a lord
to slay, an ending, and a game that goes on after it. `STORY.md` is the story's own doc.

### What it is

- **The castle behind the gate** (`Overworld.behind`, `OverworldCastle.FLOORS`): **4 floors** in place of 6, of the smallest size,
  the storeys Gatehouse, Lord's Chambers, Cisterns and Crypts. There is no fire below, so a death at the bottom is the whole
  way down again. (Since the twentieth step it is gone up, and its storeys are others.) **The dead hold it** (`Settings.dead`, `Castle.theDead`): the game's own undead, skeletons, their
  mages (none on the first floor), minions and skulls, 9 on the first floor and 2 more on each below it; left to itself the
  game would have put 86 in it. The theme is the castle's own, stone and timber, with the dead in it and not the game's
  `UNDEAD` rooms, so it is still a castle someone lived in.
- **Its lord** (`OverworldCastle.lord`) is the game's one boss, the lich, by the place an orb would lie, with twice his life
  and four of the dead standing 3 to 6 steps from him. The orb itself is taken out: it is no part of this story.
- **The last task** is one of the elder's slays, given as the fourth place is paid for, or the next time he is spoken to. It is
  in the quest log, on the Story page, among the tasks on screen and on the map as his others are, and is kept
  through a save and a death. It pays 250 gold and one of the game's items chosen as the others are. Nothing is to be carried.
- **The ending**, when the elder is told: he pays, the sky turns back to the evening's, and once his words are shut a card of
  our own is shown (the game's `MessageOverlay`: "The Sky Clears", two pages). The game's win is never called.
- **The castle made ours** (`OverworldCastle.ours`, `furnish`; a tenth field of its record): a fire on each tower where the ward burned, torches down
  the court's side walls, and a fire in the court with a log to sit on, a crate and a barrel; Old Tam, who has left the square for
  it with his guitar, a watch by the keep's door, a mason and a traveller, each with a word to say. But for One Life the fire is one to rest and wake by
  ("the castle's court"). All this is before the gate since the nineteenth step, and the court is gone. What was slain in the castle stays dead from the moment its lord falls.
- **The game goes on.** The elder has words that fit and goes on to give a task in the next far entrance that opens, as he did before
  there was a story; the board, the traders and the sealed ways are untouched.
- **A land with no hill** (seeds 161 and 242 of the first 300; 7 of seeds 51 to 1000) ends with the last place laid to rest. The
  elder: "Listen. Do you hear? Nothing. The ground is still. The old tales had a castle in them, that would come up out of the hills
  if the ways were left open. None has, and now none will." The sky clears, the card tells of the old places where it
  would have told of the lord, the Story page says the same, and nobody speaks of a castle to be taken.
- **A land with fewer than four places by the town** (seed 161 has three) could never lay a fourth to rest, and the story
  would have waited for ever. It counts the places the land has (`OverworldStory.places`), and the wards of the missing ones break with the first.
- **Old saved games** are no longer looked after, by decision: `Settings.story`, what it guarded, the older forms of the
  records and the test's `story=0` are gone.

### So that the story can't get stuck

- **A kill whose monsters have nowhere to stand** (`OverworldQuestWatch`) held the elder's chain for good. They are now looked a
  place for in three tries, each less choosy (near the player, anywhere on the floor, any ground that holds one); where that fails, any
  monster of the place counts; where there are too few, fewer are asked for; and with none left at all the task is done.
- **A kill whose monsters can't be got to**: come back to with none more slain since the last visit, only
  those that can be walked to are counted on, and the rest made up as above.
- **The lord**: where a castle came out with no boss, one is put by the orb's place, looked for up to 60 steps round (`Goal.seeToBoss`).
- **The parcel put down** is pointed to when the elder is asked for another, and not given twice.
- **Things asked for** that are lost come back as they did (the hermit's parcel, keepsakes, gathered things): read through and
  nothing else found.

### Mended on the way

- **The words of a rescue** ("find Old Hob, somewhere at the far end of this place") ran off both sides of the screen: they are two lines.
- **The words over the rise.** The castle comes up with nothing written across it; what the elder shouts comes once it stands.
- **33 monsters that became 32 after three kills.** None had come in. A monster killed more than 17 squares off is not taken out of the level
  until the player comes near, and `/overworld` counted it as living. It counts the living now.
- **Monsters that stayed dead** (Lost and Found): what a quest put into a place as the player came in was not on its list of who stands there, and
  afterwards answered for a dead one of its kind. In the castle, 2 of 4 came back. The list is written once they are in, and 4 of 4 do.
- **The Silver Candlestick** is the Brass Candlestick: looked at in the game, its picture is a brass one, lit.

### What was found

One PC, no frame cap, without Delver HD, no other Delver running. Every picture was looked at.

| | What was seen |
|---|---|
| `test-overworld.ps1 -Seed 9`, whole, once | Every part ran to its end, the castle's too, no exceptions, and one check failed, of the test's own making: the new part leaves a notice in hand, so the board's part found two papers up where it looked for three. It allows for that now, and the two parts by themselves passed (`-Parts ending,board`, seed 9, no exceptions). All 17 of the elder's quests paid, 15 notices, 4 far entrances opened |
| The castle behind the gate, seed 9 | 54 monsters (15 skeletons, 7 mages, 15 minions, 16 skulls, the lich at level 13 with 118 life), 1,085 to 1,272 squares a floor, walked from the gate to him and back, no square to be stuck in |
| `test-overworld.ps1 -Seed 1 -Parts ending` | Passed, no exceptions. The castle: 51 monsters (19 skeletons, 5 mages, 16 minions, 10 skulls, the lich at level 12 with 114 life), 1,040 to 1,376 squares a floor, walked from the gate to him and back, no square to be stuck in |
| `test-death.ps1 -Seed 9 -Parts castle` | Passed at the third try, no exceptions (the first two found the monsters that stayed dead, and a fault of the test's own). Four killed of 54; fallen, and woken by the fire at the gate; 4 of 4 brought back, never the lord. The lord and three more slain: 50 left, and none brought back by two rests. Fallen after the ending, and woken in the castle's court |
| `test-death.ps1 -Seed 9 -Parts own` | Passed, no exceptions: run again as the list of who stands in a place is written later. 57, three killed, 54 after each of two rests in a place laid to rest |
| Frames a second, before the ending and after | Seed 1: before the castle's front 373 and 409, in the town 403 and 419. Seed 9: 630 and 611, 408 and 398 in the whole run, 641 and 642, 405 and 402 in the two parts |
| A land with no hill, seed 161, by hand | All 12 of the elder's quests there driven through: three places laid to rest, the ending and its card with the third, no castle spoken of, 3 of 3 on the Story page; the elder then gave a task in a far entrance. No exceptions |
| Kills that can't be made up, by hand | Three liches asked for in the game's dungeon: put in. With nowhere for them to stand: any three monsters. Ninety asked for: 53, as many as there were |
| A player's copy, once | The game's untouched jar in a `steamapps` folder, the loader put in by the setup's launch line, no `DELVERFLOORS_TEST`. From the menu: an empty slot, Play, Adventure, Lost and Found. The town on a quiet evening (seed 959700, its own), the kit in the pack, the elder's words turned page by page to the end, and the first job on screen, 0 of 5 apples. No exceptions. The mod had to be in the `mods` folder, as Steam was not running, and the dev server was put in by a second mod to work the menu |

The pictures: the castle risen with nothing over it; the lich in his hall with the dead about him; the card over the town;
the evening sky; the castle from its track with fire on its four broken towers, and its court with torches, the fire and the four of
the town's folk about it.

### What is not done, and what is weak

- **Nobody has played it.** How hard the lord is (level 12 and 13 in the tests, twice a lich's life, four dead about him) for the player who has come that far, and whether
  four floors are enough of a last place, are for a person to say.
- **The castle outside and inside are not one shape**, and its people stay in the court: the floors below stay empty.
- **For a person to judge**: the hermit's camp is 113 to 149 squares' walk from the town; and a player with 8 health who stood still
  died 14 seconds after the looters turned, which may be unfair in One Life.
- **The town shut off by its river** in a few of the lands with no hill was not mended. On seed 161 the three places could all be walked to.
- **The elder's window opens on a page with only his name**, as it has since it was made, and his first telling is seven pages.
- **Not tried**: a person playing it, seed 1 whole, Delver HD, a controller, co-op (which has no Adventure), the ending in
  Safe Return (the outdoor test's Adventures are One Life, the death test's Lost and Found), and a castle's keep of the small kind with its court lit.

## Room for what is found (2026-12-21, eighteenth step)

On the same branch, `feat/adventure-finale`. The maintainer, reading what the last step left weak: there is no storage, and would it be
possible in the story to unlock a chest? The game has none to open: no container, no window for one, no model of one. It has a way
to a bigger pack. Both are here now, in `OverworldStore`.

### What it is

- **A pack that grows.** One place more as the elder tells what must be done after the ground split ("the saddler has sewn a
  pocket onto your pack"), and one for each of the castle's wards broken: 23 places to 28 by the time its gate opens, in a land
  with three places by the town too. The elder says so, the screen says so ("Your pack holds one thing more: 24 in all."), and the
  Story page says how many. They are given by the game's `Player.addInventorySlot`, to this player alone. The game's own item for it
  (`BagUpgrade`) can write to `Game.progression`, which outlives the game being played: it is not used.
- **A strongbox, for 110 gold.** Bran the smith stands in the square. On the quiet evening he has nothing to offer. Once the looters
  are seen off and the elder has told of the day, he does: "There was not a lock in the town worth the name." Without the gold he says
  what it costs; with it, his words come in a window with two buttons, so that talking to him never takes gold by itself.
  **The price**: chosen when a new player had 40 gold: with the five jobs' 55 that was 95 as the ground splits, and two of the elder's next
  tasks (11 to 13 each) made it up. Since the twenty-second step there is no gold to begin with, so it takes about five.
- **Where**: beside the town's fire, or by the elder in One Life, which has none. The spot is found as the land is made
  (`build`): off the streets, clear of everything standing, and only where the smith and the box shut no ground off.
- **What it looks like**: the game's crate with the iron-bound plate of its floor traps on four sides and for a lid. They are plain
  models, so nothing breaks or pushes them; what is used, and walked into, is one trigger round them.
- **The window** (`OverworldStoreWindow`): the strongbox on the left, the pack on the right, a click moves a thing across, and what is
  under the pointer is named at the foot. A stack goes as a stack and joins its own kind. It **holds 30**: more than the pack at its
  biggest, so all of a pack goes in at one stop, and as much as the window shows with no scrolling.
- **A second one**, free, by the fire in the castle's court (before its gate since the nineteenth step) after the ending, onto the same things.
- **Kept on the player** (`seenMessages`), a line to a thing, as the pack a fallen player leaves is. A thing is read back as it goes in and
  refused if it would not come out the same.
- **The rules of death**: Lost and Found leaves the strongbox and the pack's places alone, Safe Return changes nothing, and in One Life all
  of it goes with the save. The window that asks for the rule says so.
- **Things a quest asks for** are not carried while they are stored: the count goes down as they go in and up as they come out.
  The elder and the board look in the strongbox before giving a parcel again or scattering more to gather, and say where it is; so do the
  quest log and the tasks on screen. A notice pinned back up takes its parcel out of the strongbox too.
- The keepsake that was called the Iron Strongbox is the **Iron Coffer**.

### What was found

Seed 9, one PC, no exceptions in any run, every picture looked at.

| | What was seen |
|---|---|
| `test-overworld.ps1 -Parts store` | Passed. Nothing offered before the day or among the looters; refused at 109 gold; sold for 110, once. 11 things put in (a plain dagger, a mace with two enchantments, a wand with 2 charges, potions, 7 arrows), saved, started again, taken out: each the same to the letter. Arrows 7 and 7 made 14 stored, and 21 carried. Five apples counted 5, 0 while stored, 0 after asking, 5 taken out; no more scattered. One parcel, never two. The pack's places 23, 24, 25, 26, 27, 28, and the game's lasting upgrade untouched. After the ending the court's strongbox had the same 17 things, and again after a save |
| `test-death.ps1 -Parts own` | Passed. A mace, a wand and arrows in the strongbox and the pack's 24 places the same after a death, a save and a start again, and two more deaths |
| `test-overworld.ps1 -Parts ending`, `board`, `event` | Passed, each by itself |
| Safe Return, by hand | Fallen and woken: the strongbox's arrows and the 24 places as they were |
| Every item of the game's (`/store?sweep=1`) | 144 items and 66 enchantments come back as they went in. The first try refused a wand or two at random: the game deals each missile a count to its next spark by chance as it is made, which is left out of the comparison now |
| Frames a second in the town | 425 to 444 before, 413 to 430 after, with the smith and the strongbox there: within what two runs differ by, or 2 to 3% |

The pictures: the smith and his strongbox by the fire, the box in the castle's court by its fire, the offer, the window full and empty, the
Story page, the message as a place is laid to rest, and the window that asks for the rule of death, its words within it.

### What is not done, and what is weak

- **Nobody has played it**: whether 110 gold is the right wait is for a person to say.
- **The pack can still fill**, far from the town: five places and a strongbox put it off, and the strongbox has to be walked to.
- **The strongbox can fill too**, at 30 things, and nothing sells from it.
- **Rewards look at what is carried, not at what is stored**: a player who locks their best blade away and then hands in a quest may be paid
  a lesser one.
- **A weapon taken out goes to the pack**, not back into the hand it was in.
- **The smith is the game's townsman in the purple coat**, as one of the traders is: there are only so many.
- **In One Life the strongbox is by the elder**, with no fire near it.
- **Not tried**: a person playing it, any seed but 9, a controller, Delver HD, a player's copy with it.

## The door in the wall (2026-12-22, nineteenth step)

On the same branch. The maintainer played it on seed 9, stood in the court, and wrote: "The outside of the castle looks great, however, the
inside is a big empty thing with a column in the center. Can you just move the door to the outside, so we dont have the big empty open area?"

### What it is

- **The gate is the way in.** Its arch is one square deep, three wide and two high, with the keep's old door at the back of it and a
  torch on each side. The game's warp lies under the arch, so walking in anywhere goes in. Coming out puts the player before it, facing away.
- **Inside the walls there is no open ground.** The keep stands as it was, and the rest is roofed: a hall down each side and one from the
  keep to the gate, tiled as the town's houses are, eaves at 2.8 and ridges at 4 and 4.4, under the walls' 4 and 4.5. From before the
  castle none of it shows until a wall falls. Where one does, the edge of the hall behind falls too, 1.8 at its lowest, and the roofs and a hall's
  broken end are seen past the rubble in place of paving. The walls, towers, keep, wards, rubble and the rock in the gate are as they were.
- **Boards lie over the gatehouse.** The game gives a square with a way through it no top, so from higher ground there was a
  hole over the arch. There always had been.
- **After the ending** the folk are on the flat ground before the gate: the watch and the mason on its left with a crate and a barrel, Old
  Tam and the traveller on its right with a log and the second strongbox. The track up the middle is left clear. The fire is the one that has
  burned there since before the castle rose; the court's is gone, as two fires to rest by would have stood 6 squares apart. In One Life there
  is no fire (the court had one that could not be rested by).
- **`/keep`**: `walkToGate` in place of `walkToCourt`, `lit` in place of `courtLit`, `courtFire` gone, and `camp` in place of the court's
  views. Each view is the nearest open ground with nothing solid within a square and no trunk in the way: `far` was in a tree on seed 9.
  `/store?look=castle` is the second strongbox.

### Mended on the way

- **`/overlays?clear=1` in a game being played** left the keys with a window that was gone when two were up, as the game's own clear shuts them
  from the bottom. They are shut from the top now, and it says what the keys go to (`keysGoTo`).
- **An entrance's name** ("The Risen Castle", "The Old Cellars") is shown as the player comes near, but only ever was until the game had said
  anything at all, as the game keeps its last words after they have faded. It is shown now, and gives way to whatever else is said.
- **A strip of far land missing** when a cave's mouth or the castle's gate is looked over from above (`SightLines` took what is over a roofed square for
  rock). Found by the new picture of the roofs. Outdoors such a square is open above now.

### What was found

Seed 9, one PC, no exceptions in any run, every picture looked at.

| | What was seen |
|---|---|
| `test-overworld.ps1 -Parts castle` | The first run failed on one thing, the missing strip above, in its seven pictures of the roofs. Mended, it passed: 48 pictures the same with everything drawn (one dot in 20,000 different in one of them); 11 tries at the shut gate and the fallen walls, never in; nobody stuck at any of `/keep`'s 11 views; in by the gate on foot from the fire, out again before it. The rise: 137 steps, 0.20 ms each, 0.84 at most |
| `-Parts ending`, `-Parts store` | Passed. The castle's front ran at 628 frames a second before the ending and 614 after, the town at 410 and 407 |
| `test-death.ps1 -Parts castle` | Passed. Woken by the gate's fire before the ending and after it |
| In `play.ps1`, by hand | The castle's name over its gate, the card, the strongbox and the folk. The pause menu over the quest log, shut: the keys back with the game |
| A small keep, seed 23, by hand | Risen, open and the town's: roofed the same, no open ground from the air, the folk and the strongbox on its flat ground, in and out by the gate |

The pictures: each stage from the air on all sides, from before the gate and from behind; the rise; the folk and the strongbox by the fire; the
first room inside; the way out. From no side is there open ground to see inside the walls.

### What is weak, and what was not tried

- **The door is as small as a house's** in so big a gate: the game's picture of one is a square.
- **The halls can't be gone into**: they are roofs on solid stone, and a fallen wall shows broken stone and no room.
- **The folk have no fire in One Life**, only the torches and the towers.
- **What the folk say when spoken to** in a game being played was read and not seen: the keys sent to the window did not reach it.
- **Not tried**: the test's parts on any seed but 9, Safe Return's words at the ending, Delver HD, a controller, and a whole
  run of `test-overworld.ps1`, left for when the maintainer asks for no more changes.

## Up, not down (2026-12-22, twentieth step)

On the same branch. The maintainer: "for this castle, we start at the top and go down, like a dungeon. But a castle goes up, can we reverse it so
it's like we go up it four floors and back down?"

- **The castle behind the gate is gone up**: in on the lowest floor, up a corner tower at a time
  through the Gatehouse, the Garrison and the Great Hall to the Lord's Chambers, and down again to the way out. More of the dead on each
  floor up, and no casters on the first, as before. `CASTLE.md` has how it is laid.
- **The lord's hall** is a room of its own in place of the crypt's: raised, carpeted, a seat against a wall, braziers and paintings.
- **A short way down**: his floor has a gallery over the great hall, which can be jumped from.
- **The words** say up and top: the elder's, the quest log's, the story's page and the message on going in. The map counts floors from the gate,
  and no longer marks or lists an orb, which this castle never had. The log's "Deepest floor" doesn't count the castle's floors.
- **A castle gone into before this is not kept as it was**: its floors still go down, but the map names them the other way about.

| | What was seen |
|---|---|
| Plans, outside the game | 600 castles gone up, of 1 to 16 floors and every size: none failed, every room joined. 12 that go down, drawn before and after: the same |
| `test-styles.ps1`, as the story has it, seeds 9 and 47, 4 floors | Passed: in on the lowest floor, the lord's place on the highest, every square walked both ways, each stair both ways with no crossing seen, the jump into the great hall, the map |
| `test-overworld.ps1 -Seed 9 -Parts ending` | Passed: in on floor 1, the lord (level 14, 122 life) on floor 4, 66 monsters in all, saved and loaded inside, the ending |
| `test-death.ps1 -Seed 9 -Parts castle` | Passed: fallen at the top, woken at the gate, the dead back, then not back once he is slain |

**Weak, or not tried**: nobody has played it. All four floors have the dungeon's looks now, where two of the storeys before had their own.
There are no windows, so nothing inside shows how high one is. The `castle` part (the gate walked into) was not run again, as nothing outdoors
but words changed. (The Custom Game window's castle went up later the same day: `CASTLE.md`.)

## Every quest can be finished (2026-12-22, twenty-first step)

Branch `fix/adventure-quests-finishable`. The maintainer: "First quest was to collect 5 apples, however, I could only find 4. We need to make sure that
the quest and what it needs is in line and can be completed."

### What had happened

In your own game (seed 993600) seven apples had been laid, and four were picked up. The other three lay at the top of the bank on the
town's own ground behind the farm: two outside its fence in tufts of grass, one inside it, where the fence has no gate. The "wood" was a bare
hillside with not a tree near its middle. A place was good enough if its square was open, and the elder counted all three as still to be
found, so he never laid more.

### What it is

- **Where one can walk to** (`OverworldReach`): a flood from the elder over half squares, round every solid thing, up no more than a body
  steps, there and back; 10 to 60 ms. What a quest puts down is put only where it gets to: apples, logs, skulls, what a lair's beasts leave,
  the lairs themselves, a keepsake or a lost one in the game's own dungeon.
- **The apples** (`OverworldBoard.spots`): one under each tree first, 1 to 1.8 squares from the trunk, clear of grass and stones, off the
  steep, never on the town's ground, and three over the number. The wood is chosen by its real trees, and given more up to eleven
  (`OverworldWood.apples`). The board's apples and skulls are laid the same way.
- **How far off** (`OverworldFinish.hint`): the task on screen ends "The nearest is 12 steps off, to your left." within 24 squares of a
  thing asked for, 40 of a beast.
- **What went wrong is put right** (`OverworldFinish`): every 20 seconds, what lies where nobody can walk is brought to where they can, and
  what is short (eaten, sold, left at a death) is made up. Asked again, the elder and the board have more laid, somewhere else. A beast
  out of reach or over 30 squares off goes back to its lair; one gone without being slain counts. A keepsake that is nowhere is back in its
  place. The board's parcel is given again as the elder's was.
- **The pond** is dug outside the town where no corner of it has level ground (`OverworldWood.pondWest`): the land had no slimes, and so no job.
- **Requests**: `/finishable` (what every quest in the land asks for, and whether it can be got to), with ways to put things out of reach or
  lose them; `/goto?fine=1`, the flood's own way walked.

### What else was found wanting, quest by quest

| Quest | What was wrong |
|---|---|
| Apples | Above |
| Logs | Nothing: every tree of the lot is walked to, and a log is laid where there are none left |
| The parcel, the board's deliver | The board's, lost, was never given again |
| The pond's slimes | No pond in some lands (seed 993600, once the castle's hill had lifted a corner of the town) |
| The hill | Nothing |
| A clear | On seed 4 a lair by the river under a crag, up a bank no body climbs: nobody could have cleared it. A beast that strayed or vanished could not be made up |
| A gather from a lair | What a beast left could lie where it died, in the river or on a crag |
| A gather from a ground | As the apples; some "woods" had no trees |
| A kill, a slay, a deep | Monsters put in to make up a kill could stand behind a locked door or furniture |
| A fetch, a rescue | In the game's own dungeon, put at the farthest square whatever stood in the way: behind a locked door, or down a drop with no way back up. A keepsake lost for good (left at a second death) ended the chain |

### What was found

One PC, without Delver HD, four games at once, so no frame rate here counts.

| | What was seen |
|---|---|
| `test-overworld.ps1 -Parts finish`, 24 lands (seeds 1 to 14, 47, 100, 555, 2024, 4242, 31337, 77777, 123456, 959700, 993600) | Passed on all, no exceptions. In each: five apples walked to and picked up by the game's own use, with the rest put out of reach half way and brought back, and the elder asked again; paid. The woodlot, pond, hermit, hill, three lairs and a notice's apples or skulls walked to. Beasts put out of reach sent home, one gone counted. A lair's trophies and the hermit's parcel lost and had again. Each of the four places by the town gone into: its bottom, its orb's place walked to and back, its keepsake lost and there again. The first sweep failed on half of the lands, on the faults in the table above and on the flood's own |
| The game's own dungeon alone, in 56 new lands | The keepsake walked to there and back in all, 13 to 209 squares in. Before the last mending one in five was not |
| `-Parts chores,event,chain`, seeds 9, 1 and 993600 | Passed. On 993600 the river lies before the maze's mouth, so the test goes there from the town now |
| `-Parts board` and `store`, seeds 9 and 1; `openings` on 9; `land` on 993600; `test-death.ps1 -Parts own` on 9 | Passed. Five apples would not go into the strongbox on seed 9: a thing come to rest at a speed of minus nothing read back as nothing, and was refused. Mended |
| The pictures of the apples, all of those lands | Apples plainly seen under the trees on nearly all from where the test stands; on three or four a rock, a bush or a trunk stands in front, and the words on screen say how far and which way |

Found on the way, and now in the test: the flood was wrong several times where the walk was not. A fence thinner than half a square lay between two
of its middles; the elder's own trigger is solid; a small stone on a slope can be stepped on from above and not from below; the shoulders of the
dungeon's arches hang low and are gone under all the same. Each was found by walking.

### What is weak, or was not tried

- **Nobody has played it.** The words for how far off are new on the screen, and may be more help than is wanted.
- **In the game's own dungeon** the ways are reckoned by the flood, not walked by the test. Where a drop by the door has no way back up, the
  keepsake is on the near side of it, 13 to 20 squares in; what the game itself put below stays there.
- **A kill's beasts** in such a place are counted wherever they stand on the first visit; come back, and those out of reach are made up.
- **The far places** that open later are seen to by the same code, but only the four by the town are gone into by the test.
- **Not tried**: a player's copy, Delver HD, other mods' monsters, a controller.

## Nothing to begin with (2026-12-22, twenty-second step)

On `feat/adventure-bare-start`. The maintainer, after playing it: "Have the player start with either nothing or something very basic, they need to
earn their way and weapons etc through gameplay."

### What it is

- **A new Adventure begins with nothing** (`OverworldKit.begin`): an empty pack, nothing worn or in hand, no potion known, no gold, level 1
  with 8 health. The same for both players the game makes: the one with its kit, and the one of a slot never played in, who came with
  nothing but at level 2 with 12 health. How many things the pack holds is left as the game gave it. Nothing at all rather than a stick or a
  loaf, as the first jobs hold no danger: the first dagger is then the first thing that is theirs.
- **Where the gold came from**: the game hands what gold a game ended with to the next one in that slot (`Progression.gold`), 40 in a new one.
  That bought an iron sword (10) and leather armour (8) from the town's shops before the first word with the elder.
- **Each job pays what the next one needs** (`OverworldWood.chores`):

  | # | Job | Pays | For |
  |---|---|---|---|
  | 1 | Apples | 6 gold, the elder's worn iron dagger, bread | the trees |
  | 2 | Logs | 10 gold, an iron sword | the pond |
  | 3 | The parcel | 12 gold, leather armour | the pond |
  | 4 | The pond's slimes | 12 gold, 2 health potions | the looters |
  | 5 | The hill | 15 gold, a shortbow and ten arrows | the looters, and what flies |
  | | The first two lairs | 11 to 13 gold each, whatever the player is weakest in: a buckler, then a cap | |
  | | The third lair | gold, a lesser wand (missile, fire or ice, by the seed) and a health potion | the ways below |

  After these the elder's tasks and the board pay as before. The armour comes before the first fight and not after it: see the figures.
- **The first of a kind is a plain one.** A reward was measured against the best of its kind the player had, and with none at all anything the
  level allows would do. It is now near the weakest of the level (`OverworldRewards.FIRST`: at most about a third better), as it is for a
  player with a poor one.
- **A blade lost is no dead end** (`OverworldKit.lend`). A player with no blade when logs are asked for, or with no weapon of any kind,
  is lent another worn dagger when they speak to the elder. Not before the first job is paid. A death never takes the weapon in hand.
- **A weapon given goes into an empty hand**; armour goes in the pack, and the elder says to put it on.
- **The nearest of the elder's three lairs has three beasts at most** (it could be four): the player comes to it with no wand now.
- **What the elder says** goes with it: he greets "a new face, and empty hands", says what the dagger is and isn't good for, and names what each thing is for.
- **`/spar`** (`OverworldSpar`, for tests): a fight fought out with what the player has, or with things named, by a plain hand that walks up, charges each blow and
  never steps back, shoots or casts. A person does better. `test-overworld.ps1` fights the pond's slimes and the looters so, with what was earned,
  where it killed them by request before.

### What was found

One PC. Fights on open ground (seed 9's hill), level 1, 8 health, no potions, ten of each:

| | The old kit (dagger, armour 3) | The old kit and the job's sword | The sword, no armour | The sword and leather armour (now) | The worn dagger |
|---|---|---|---|---|---|
| Three slimes: won, life lost | 10, 5 to 6 | 10, 2 to 4 | **3**, 6 to 10 | 10, 1 to 3 | 0 |
| Three looters | 9, 4 to 8 | 10, 2 to 4 | 9, 4 to 8 | 10, 2 to 4 | 0 |

So the armour is paid before the pond (at first it was to be the hill's, after it), and the looters are met as well armed as before.

Runs, without exceptions, every picture looked at:

| | What was seen |
|---|---|
| The start, seeds 9 and 1 | From the kit player in a slot where a game ended with 517 gold: a dagger, a potion, a fire wand, an ale, armour, trousers and the 517 gold taken. From the bare one: 40 gold taken, level 2 with 12 health back to 1 with 8. The same nothing from both, and no hand in the picture |
| `-Parts land,chores,event`, seed 9 (kit) and seed 1 (bare); `chores` again on seed 9 (bare) and 1 (kit) | Trees fell to 3 to 6 blows of the worn dagger. The dagger thrown away was lent again, once. The pond's slimes: 3 of 3 for 1 to 3 life, six times. The looters: 3 of 3 for 4 life (seed 9). On seed 1 the test sets him down among all three, already striking: he lost 8 once with two potions unused, so he drinks what he carries now, and won for 11 life and both potions |
| The raid as a player meets it, by the elder, seed 1, five times | 2 or 3 life of 8 lost, no potion drunk. Twice one of the three hung back and was not fought |
| Three looters all round from the first moment, open ground, ten times | Won 10, 4 to 7 life lost, with no potion. The old kit alone: 0 of 10 |
| The first three lairs fought with what was earned (`/spar`, rested before each), seeds 9 and 1 | None lost. Spiders: four for 12 life and two potions (three since), three for 7. Slimes 1 and 5, with a buckler. Worms 3, and 0 with two of the four out of reach |
| `-Parts chain`, seeds 9 and 1; the rewards' sweep | Passed: all eleven quests; 94 made-up rewards, none against the rule. A buckler, a skullcap, then a lesser missile wand (9) or ice wand (1) with a potion |
| `-Parts store`, seed 9; `test-death.ps1 -Parts own,dying,safe`, seed 9 | Passed |
| With the twenty-first step merged in: `-Parts chores,event`, seed 993600 | Passed. The dagger thrown away with the logs in hand was lent again, once. The slimes at that land's mended pond: 3 of 3 for 3 life. The looters: 3 of 3 for 4, no potion drunk |
| A Custom Game (a maze) | Starts as the game has it: 40 gold, level 2 and 12 health in a slot never played in |

Two runs stopped for the PC and not the mod: other threads' games were up, and `/paths` (which times the game's own slow path finding, 65 seconds here
at best) went past the 120 a request waits; and once a game was too slow to come up. Run again, both passed. The first chain on seed 1 failed on the
looters' bodies, killed by request from 50 squares off and counted as living: the count leaves out the dead now.

### What is weak, and what was not tried

- **Nobody has played it.** Whether a first job with no blade is a good beginning, and whether a player puts the armour on, is for a person to say.
- **Four spiders** with that armour cost 12 life of the 18 that 8 health and two potions make, so the nearest lair has three now, which cost 7. A lair
  further on can still have four.
- **The strongbox** (110 gold) is about three of the elder's tasks later than it was, with no 40 gold to begin with. Its price was left alone.
- **A few monsters hang back** behind houses or up a slope and never come to a fighter who only walks straight at them: such fights were counted by those that came.
- **Not tried**: the parts `ending`, `openings`, `castle`, `save` and `finish`, any seed but 9, 1 and 993600, the slimes fought at a pond dug outside
  the town, a player's copy, Delver HD, a controller.


## A town to live in (2026-12-22, twenty-third step)

Branch `feat/adventure-town`, on top of the finale's. The maintainer: "our starting town is pretty basic with just a few buildings we can't enter, and
people in the middle. Can you review this area and enhance it so it is more lively and looks better?"

### What it is

- **Fourteen buildings, all with an inside to walk into**: the inn, the elder's hall with a bell tower, four shops, the smith's forge, a barn and six
  cottages. They are shapes and pictures of our own (`tools\town`, made into `meshes\dfo` and `dfo_*.png` by `tools\make-town.ps1`), dealt out by
  the seed, and mirrored where the pond lies in the north-east. Boxes unseen stop a body at their walls and furniture.
- **The traders are in their shops**, behind a counter, and are traded with over it.
- **Outside**: cobbled streets under four arches, a well, a tree with a bench round it, two market stalls, a notice board with a roof, lamps,
  pennants, flower beds, gardens, washing, a field with a scarecrow, a hen run, smoke from the chimneys.
- **Twenty-one folk and beasts** (`OverworldFolk`): fifteen people, a dog, a cat and four hens. All but three keepers have rounds: the watchman from gate to gate, the
  farmer between field, trough, pen and inn, the prentice at the anvil with a clang and sparks, children at play with the dog after them. They walk
  round what is in the way, go in and out by the doors, turn to the player who comes near, and say something else at each act of the story.
  One who stands in the way is walked past once pressed up against for a moment (a walk to the east gate stuck on one of them).
- **They look like the game's own people.** The first ones, drawn by code, were stiff and wide-faced beside them. Each is now drawn by us
  from three sides in the game's colours and build (`folk.py`), redrawn by the art model on this PC (FLUX.2 klein 4B, as for Delver
  Multiplayer's backs) with a sheet of the game's people beside it for the manner (`atlas.py`, `redraw.py`), and read back to 32 dots in the
  colours we drew them in. Eight to 24 tries each, about 3 seconds a try; the ones kept are named in `picks.json` and are in `folk_art.png`. No picture of the people shares more than 17 dots in 100 with any
  of the game's, where two of the game's own share up to 30. The sheet of the game's people, and all the tries, stay in `test\art`, out of git.
- **They walk as the game's people do** (`steps.py`): a foot forward, the body up a dot over the feet together, the other foot forward, up again, with
  the arms swung against the feet and what they carry going with the body, from the front, from behind and from the side; the smith lifts his hammer
  and brings it down. At first they only bobbed, and coming towards the player they were seen from the side: asked for three sides in one picture,
  the model turns the front to the left. The fronts were asked for again by themselves (`redraw.py front`), looking straight at the viewer.
- **The dog, the cat and the hens** (`beasts.py`) go by the nearest the game has, which is no nearer than its spider, its worm and Samson, the shaggy
  sleeper by the fire: they were the model's pattern (`atlas.py ... beasts`, `redraw.py beasts`). As those are, they are drawn at the size they are, so
  a dot of a hen is as big as a dot of a person (the first ones were shrunk, and finer than all round them); they have big heads and dark coats in clumps;
  they walk in four pictures, legs in pairs across from each other, the body and the head never still (they had two, from the side alone, and came at
  the player sideways); and at rest they breathe. A hen looks, pecks and looks; the cat dozes; Button wags at whoever stands by, and follows at
  Nell's heels where the dog had walked inside her. 6 to 22 tries each; two of a hen's six pictures are our own drawing, as the model turned a
  hen pecking towards the viewer to its side every time. No picture of them shares more than 17 dots in 100 with any of the game's.
- **The game's own camp is round the fire** (`OverworldCamp`; the maintainer, having played the town: "Put the original cast around a fire like they are in the
  main game"). The game's Camp level was read for who sits where, and they sit so round the fire in the square, to within a hand: the scholar, who has
  been the town's elder all along, north-west of it; Joff north-east with his two crates and a candle; the guitar player, Old Tam, east before his log, with
  his music; the mage south before another; and the third log, on the west side, empty for the player. Samson lies south-east and not east, where a lamp
  and the way to the weapons are. Left out for want of room: the three tents, and the table with a tankard. The north side is open: there the player
  wakes, facing the fire with everyone about it. The fire burns in every Adventure (before, One Life had none), and is one to rest by where it was.
  Each has words of ours at each act and for the looters, and Samson can be petted, which lifts his head as it does in the game.
- **They stay when the looters come.** Old Tam's hand lies still and there is no music; Samson keeps his head up; no looter is put in their ring. After the
  ending Old Tam, Joff and Samson are before the castle's gate (in place of a mason and a traveller with their faces), and the mage and
  the elder keep the one in the square.
- **Nobody is there twice.** Joff had stood in for Bran the smith and for the keeper of the weapons, and the mage for the keeper of the potions. Those
  three are now the town's own (`folk.py`: Bran, Isolde, Sabine), drawn as the rest were and stood still (at most 21 dots in 100 as in any of the game's pictures). Hoody and Jeff keep their shops.
- **The story reaches them**: as the ground splits they run indoors, and they come out when the looters are gone. The roofs and walls take the
  light of the evening's or the night's sky.
- **The town goes round the pond** (`OverworldWood.pondWest`, `pondFits`, `keepCorner`). The pond is dug last, and with the town in the other
  three corners it had one left. That one was also where a road out of the town, the woodlot or the castle's track might go first: of 83 lands,
  the pond was outside the town in 14 that had room for it, and 7 had none at all, and no slimes for the elder's fourth job. The corner is now kept from the
  moment the town is laid until the pond is dug. Where neither north corner is level, the town has the ground itself, and the pond is outside.

### What was found

Seeds 9 and 1 (1 is a mirrored town), one PC, no exceptions in any run, the pictures looked at.

| | What was seen |
|---|---|
| `test-overworld.ps1 -Seed 9 -Parts land,chores,event,board,store,save` | All held but one thing: from the town no entrance could be walked to, as the test's walker knew only the square a solid thing is put on, and walked into the notice board. It knows a thing's whole width outdoors now (`DungeonTests.walls`). `land` and `event` again: passed, all four walks with no second try |
| `test-overworld.ps1 -Seed 1 -Parts land`, `test-death.ps1 -Seed 9 -Parts own` | Passed |
| The folk's ways | 122 places to be on seed 9, a way to each, on both seeds |
| On foot | Seed 9: into 13 buildings by their doors, and up to the forge, which has no door. Seed 1: into the inn and the hall |
| The day the ground splits | All indoors with the looters about, out again 25 seconds after the last was killed |
| Saved, stopped, started, loaded | The folk back on their rounds |
| With the camp round the fire: `test-overworld.ps1 -Seed 9 -Parts land,chores,event,save`, `-Seed 1 -Parts land,ending`, `test-death.ps1 -Seed 9 -Parts own,dying` | Passed, but that the first two still counted 18 folk where there are 21; `land` again with that put right: passed on both seeds |
| The ring, by hand | All there and speaking in the quiet, with the looters about, saved and loaded among them, after a death in the square (the player woke by the fire, facing it), and after the last looter; the mage and the elder alone after the ending |
| Frames a second, in the town | 370 to 409, where the old town ran at 336 |
| With `master` merged in (the new start, the swap at the board, what can be finished): `test-overworld.ps1 -Seed 9 -Parts land,chores,event,board,save` | All held but two walks through the square, which gave up behind one of the folk: the walker counted 60 frames, a sixth of a second, where they let a player by after 0.9. It counts a second too now; 20 of 20 such walks arrived, and `chores,event` again passed |
| The pond on 83 lands (seeds 1 to 80, 993600, 959700, 123456) | 80 in the town's free corner, 3 outside (3, 71, 78: no level corner), none without; nothing of the town's on water, all three slimes walked to in each |
| The pond, the town and the fire in pictures | Seeds 993600, 24 (mirrored), 71 and 3 (the pond outside): all there, `/finishable` finds nothing wrong |
| All of it on `master` (2026-12-23): `test-overworld.ps1 -Seed 9` whole and `test-death.ps1 -Seed 9` whole, 24 minutes | The rules of death passed. Outdoors all held but two faults of the test's own: `store` took the blade in hand for changed, as its clocks run, and three walks of `finish` stuck on the corner of a trunk or the cart, which an ordinary walk passes |
| With those put right, and Bran indoors in the raid (branch `fix/raid-folk-and-tests`): `finish` on seeds 9, 993600 and 3, `event,store` on 9 | Passed. The way worked out for a walk also ran over a flower bed's edge, too low to seem in the way, and through the baker behind her stall (seed 3): it goes round both now. `finish` on 1 and 24 passed before the last of these |
| Who is out in the raid | All but the hens and those by the fire indoors within 19 seconds, Bran among them, who had stood in the street through it, and one who had just come out of a house as it began and stayed out. Bran is back by the square 15 seconds after the last looter |

### What is weak, and what was not tried

- **The looters may be too hard for what the player has by then**: the test's plain fighter lost all 8 of their life on seed 9 and used a potion, 7 and a potion another
  time, and 4 on seed 993600. Left as it is until somebody has fought them.
- **The maintainer has walked about it, and not since `master` was merged in.** Doors stand open: none can be shut.
- **The folk only walk and talk.** They have no quests, can't be hurt, and don't sleep: it is always the same hour.
- **The looters walk through nobody's house**: they stay in the square and the streets.
- **The one brought back in a rescue has Samson's picture** (`OverworldBoard`, from before), and he is by the fire now.
- **Joff and the mage only talk.** In the game's camp they sell; here the shops do.
- **The insides are not known to the flood that says what can be walked to** (`OverworldReach`, by half squares: a door is narrower), so no quest
  puts anything in a building.
- **Not tried**: a player's copy, co-op, Delver HD's look on our shapes, a controller; and the whole of the outdoor test on any seed but 9.

## What is said is so (2026-12-25, twenty-fourth step)

Branch `fix/adventure-things-said`. The maintainer, on the third of the first jobs, sent a picture of the hermit up to the neck in a hillside, and with it: the
elder said to follow the path to him and there was none, and only what is so should be talked of; each quest the elder begins "There is more" and pays "gold
and" a thing, and nearly everything lies to the north-east; and a place like the Old Cellars has no door, only a wall one goes in by.

### What it is

- **Nobody stands in the ground** (`OverworldFooting`). The hermit had been put at the ground's height in the middle of their square, on a slope. Everyone outdoors now
  stands on the highest ground under their breadth, as the game stands its own things, and anybody found lower as a land is come to (a saved one) is
  lifted. The hermit's camp is put on level ground, off the rim of the mountains, and the ground under it is levelled.
- **There is a trail to the hermit** (`OverworldTrail`): from where the way to the camp last leaves a road to the camp's edge, in the tracks' stone, with
  planks over water, and a signpost with an arrow at the road (and another where it leaves an older track). The post can be read. The elder and the
  board's notices say where the post is by where it is; the hermit speaks of the trail only if there is one; and how far the camp is, and
  which way, is on screen as for anything else asked for.
- **The elder does not say the same thing each time** (`lead`, `promise`, `handed`, `reason`): how he comes to a task follows from what kind it is and how many of its kind came
  before, and so do how he offers the pay and hands it over. Why a place should be thinned out or gone to the bottom of is told by what kind of place it is.
- **Nor pay the same way.** Of the first jobs only the two long walks pay gold (20 and 35, 55 in all as before); the first two lairs and the walks to the
  bottom pay a thing alone; the kills pay gold alone, twice as much; the gold not paid by one is added to the next that pays any, so the sum is as it was.
- **The tasks lie round about the town**, not on one side (`OverworldLand.send`, `crowded`): the castle's hill, the entrances, the woodlot, the apples, the hermit and
  the elder's three lairs are each chosen with a weight against the directions already taken.
- **Every mouth has a door** (`OverworldDoors`), by what is behind it: the cellars' is the game's plain one in a timber frame, the maze's its barred one in dark stone, the
  shaft's red boards between a mine's props, the deep halls' brown boards banded with iron and studded, in pale stone. It is shut, stops a body, and
  opens inwards by the game's Use, on steps going down into the dark. Walking into the dark goes in, as before. The castle's gate has the last
  of these too, where its door was a picture on the wall. The frames, the steps and two of the doors are shapes of our own (`tools\town\buildings.py`,
  `mouths`); the game's own iron and stone doors looked like more wall.

### Mended on the way

- A mouth's torches lit nothing until the land was next loaded, as the game lists its lights when a level is set going: the four mouths by the town
  opened in the dark. They are listed as the mouths open now.
- A bridge ended at the height of the middle of the bank's square, and on a bank that slopes across, one side of it was a step of 0.41, too high to walk up: the way
  from the town to a maze stopped there (seed 393300). It ends at the height of the bank's edge. And where three ways shared a bridge it was laid three times
  in one place.

### What was found

Seeds 393300 (the land the maintainer was in), 9 and 1, one PC, no exceptions, the pictures looked at.

| | What was seen |
|---|---|
| Which way the tasks lie, 60 lands (seeds 1 to 30, 393300 to 393329, `/lands`) | How much they pull one way (0 all round, 1 all one way): 0.23, where `master` has 0.33; none over 0.6, where it has five. The maintainer's land: 0.31, where it was 0.74 |
| The hermit in the same 60 | There in each, nobody in the ground or over it; a trail to each, 5 to 134 squares long and whole, with a signpost |
| `test-overworld.ps1 -Seed 393300`: `land,event`, `finish` | Passed: the trail walked, the shut door of the maze stopping the player, opened, and gone in by. The run before these found the bridge above |
| `-Seed 9`, whole | All held but one of the test's own: it took somebody sitting on a bench for sunk. With that put right, `land` again: passed |
| `-Seed 9 -Parts castle`, `-Seed 1 -Parts land,chores,event,finish`, `test-death.ps1 -Seed 9 -Parts own,castle` | Passed, the castle's door gone in by |
| The doors by hand | All four and the castle's opened by the game's Use; back out of the maze before its door, open as it was left, and so after a save and a load |
| With Delver HD on | The doors, their frames, the dark behind and the hermit's camp look as they should. The torches at a mouth showed no flame in its pictures |

### What is weak, and what was not tried

- **Nobody has played it.** The words were read in the test's output, the doors and the trail looked at in pictures.
- **The doors don't shut behind you**, and one left open is open on coming back.
- **Fallen rock lies before the door** of a mouth not open yet, and the door behind it is shut but not locked: nothing is behind it to go into.
- **Two lands of 60 have no road the way to the hermit goes by** (13 and 393311): the trail begins at the town's edge there, and the words say so.
- **Not tried**: a player's copy, co-op.

## A path hardly seen, and a reason to go up the hill (2026-12-26, twenty-fifth step)

Branch `t3/hermit-path-castle-rumble-quest`. The maintainer, playing: the path to the hermit didn't come from the town, he was too near for a path to
matter, and should be camped somewhere out of sight; the walk up to the hill gave no reason to go, and should be a thing to fetch, with the
castle's rising watched and no words over it, and then a report to the elder; and small rumbles before it, to hint at what comes.

### What it is

- **The hermit lives far off and out of sight** (`OverworldBoard.camp`): 48 squares or more from the town, 14 from any lair, mouth or ruin, off the roads,
  in a hollow or a wood where there is one, with trees planted round the camp (`OverworldLand.screen`). Several places are tried, and one is taken whose way
  from the town winds no more than it must.
- **The path begins at the town's gate** (`OverworldTrail`): the gate with the shortest way, a signpost outside it, then worn earth no brighter than the
  grass beside it, in patches, all the way to the camp. Where it uses a road the road is part of it. On screen, by the path: "You are on the path"; off it, how far away it is.
- **The last of the first jobs is a tablet to fetch** (`OverworldWood.tablet`). The ground has been trembling, and the elder's
  grandmother told of a tablet up there that says what is under the hill and how it is kept quiet: he wants it before the ground shakes again. It lies by a lone stone 9 to 21 squares before the castle's hill
  (`OverworldCastle.lookout`), with the ground between kept bare. Its picture is ours (`tools\town\things.py`, `dfo_things.png`).
- **Taking it begins the day** (`OverworldQuestWatch.reached`), and the castle's rising is watched (`OverworldScene`): the eye turns to the hill in 1.6
  seconds, the castle comes up over 8 seconds (5 before), and the eye is given back 2 seconds after it stands. It is done with the game's own cutscene eye, so no words, hand
  or display are drawn, and the keys do nothing meanwhile. Then two lines: the old ways have opened, take the tablet back.
- **The elder is told.** He reads the tablet, sees what he has done, and pays the bow while the looters are about. They have come into the
  town meanwhile, and he shouts for help as the player comes near it. His account of the day leaves out what the player saw for themselves.
- **The ground trembles before the day** (`OverworldStory.trembles`): 45 seconds in, then every 75 to 150 seconds and soon after each job is paid, harder and
  longer with each job, and once more as the player comes up to the tablet. Nothing is written on screen. Six of the townsfolk have a word on it.
- **Every lair is held back** until the elder has told of the day, not only those near the town, as the player now has the whole way home to walk after it.

### What was found

One PC, no exceptions, the pictures looked at.

| | What was seen |
|---|---|
| Lands 1 to 60 (`/lands`) | A camp in each, 48 to 93 squares from the town; a trail to each, whole, from a gate, 50 to 156 squares long; the tablet 27 to 66 squares from the town. Before bridges already there counted as a way over, and more places were tried, two trails went 272 and 296 squares, round the end of the river |
| Seed 9, the day begun by the tablet | The castle watched for 14.2 seconds with no words on screen, then "Take the tablet back to the elder". Three looters beaten with what the first jobs paid |
| Seed 159100 , by hand | The first jobs played through one after another, the tablet taken, the castle seen to rise, the elder told, the looters seen off and his first task given |
| `check.ps1` | All it picks for the change passed |

### What is weak, and what was not tried

- **Nobody has played it.** The words were read in the test's output, and the path, the camp and the rising looked at in pictures.
- **A game saved while the castle rises** goes on without the eye being turned to it.
- **In a land with no hill** the tablet lies at the nearest place of interest, and nothing rises.
- **Not tried**: a player's copy, co-op, Delver HD, a controller during the rising.
