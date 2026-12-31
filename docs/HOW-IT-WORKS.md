# How Delver: Expeditions works

Players know it as **Delver: Expeditions**. Pressing Play on an empty save slot asks what the new game is: **Delver** as it
comes, an **Adventure** (the outdoor run of quests and dungeons, [OVERWORLD.md](OVERWORLD.md)) or a **Custom Game** (a one-off level of
floors). Below is the idea it began as.

A test of one idea for [Delver](https://store.steampowered.com/app/249630/Delver/) (1.08): floors stacked one above the
other in a single level, so the player can walk down a stairwell or drop through a hole to the floor below with no
loading, and see one floor from another. Players get it on the Steam Workshop (released as Custom Game up to 0.2.0, and as
Delver: Expeditions from 0.3.0): Play on an empty save slot asks what a new game is. It needs a code
mod loader: Harminoff's Mod Loader, or the older one an older launch line put into `delver.jar` ([The Workshop](#the-workshop)).

What it does now:

- a test tower of 1 to 256 floors, with holes and stairwells between them;
- monsters, items and sounds on other floors: seen, crossing, chasing and heard as if the floors were stacked;
- saving and loading, with the player on any floor;
- running together with Delver HD;
- water, lava, torches and particles on other floors;
- a stack of the game's own generated dungeon floors, joined by holes;
- the pit: one tall level of random rooms round an open shaft, made to show all of it at once, with the game's own
  goal: take the orb from the bottom floor and get back up to the door by the start, chased by the dead;
- a downward maze of the same kind, joined by stairs and open wells;
- **Custom Game**, one of the kinds of new game on the game's main menu, where the player chooses the kind of level and
  its settings.

Each has limits, listed under [What is not done](#what-is-not-done).

## The idea

A Delver level is a flat grid: each square has one floor height and one ceiling height, so two rooms can't sit one
above the other. This lays the floors **side by side** in one ordinary level and makes them **look** stacked.

- **Where each floor is.** Every floor has its own part of the map, and each is lower than the one before. Every
  floor uses the same local places, so a spot on floor B is the same spot on floor A moved along the map. One
  small class, `Layout`, holds this for whatever level is played: each floor's part of the map, the height in each
  slab where the floors are split, the height at which a body crosses, and the links between floors. Drawing,
  crossing, monsters, sound and saving ask only `Layout`.
- **Drawing.** Each floor is only ever drawn as a band of heights: from the middle of the slab above it to the
  middle of the slab below it (the top floor has no top, the bottom floor no bottom). The game draws the part of
  the map the player is in, as ever, cut to that floor's band. The cut is two numbers added, in memory, to the
  game's shader for walls, floors and ceilings (or to Delver HD's, when that is in place). Once a frame the mod
  then draws every other floor that falls in the view, moved into place, each cut to its own band. The real
  copies of the other floors, off to the side, are never drawn. Of all the floors, only what can be seen from the eye is
  drawn ("Drawing only what can be seen", below). So the floors join into one building with one
  slab between each pair, and the picture is the same whichever floor's part of the map the player stands in.
- **Crossing.** Every frame, before the game moves anything, the mod checks the height of the player's feet.
  Going down past halfway down a stairwell (or falling past that height through a hole) moves the player to the
  same local place on the floor below; coming back up moves them back. Speed, fall and facing are kept. It goes
  on checking in the same frame, so one fall can cross several floors. As the picture doesn't depend on which
  part the player is in, nothing on screen changes when they cross.
- **Everything else on a floor.** Monsters, items and things in flight cross by the same rule. Things on another
  floor are drawn in place by moving the eye and asking the game's own drawing, and they take their turns with
  the player moved to the spot on their floor that is stacked with the player's, so the game's own monsters
  chase, attack and hear as if the floors were stacked.

No file of the game is changed, and no shader file is shipped.

## The test tower

The tower is built by hand (`Tower.java`) so that pictures show which floor is which. The number of floors is a
setting (`-Floors` on `run-test.ps1`, or `DELVERFLOORS_FLOORS`; 1 to 256, 3 by default).

- **Parts of the map.** Each floor's part is 51 squares wide and 17 deep, each floor 3 squares lower than the one
  above. Sixteen floors lie side by side, then the next sixteen in a row 34 squares further south. One long row
  would break the game's index of lights, which numbers a square `x + 3000 * y`.
- **Looks.** Six looks in turn (the game's own textures): plain, cold, sewer, cave, temple and dungeon, and lights
  of six colours in turn, so neighbouring floors never look alike. With three floors: A brown in warm light, B icy
  blue, C green.
- **Holes.** Every floor but the last has a hole in its west room, centred on the same spot. The holes come in
  runs of three, 6, 4 and 2 squares wide, so each is a ring bigger than the one below and three floors can be seen
  down at once. (Holes of the same size, lined up, don't work: a column six squares deep and two wide only shows
  its walls and the next floor down.) With 3 floors A's hole is 4 wide and B's 2. Seen from its own part of the
  map, a hole's column is open at most 8 floors down and up; further it is rock, which is never seen.
- **Stairwells.** Between each pair of floors a stairwell of ten steps, built the same in both floors' parts of
  the map. They take turns: A to B goes east from A's room down into B's east room; B to C goes west from there.
- **Lights for things that move.** The game lights walls and floors once, when it builds them, but it lights
  things that move (the item in hand, monsters, items) from the lights near them every frame. At a hole the
  player's part of the map changes at the crossing, so the item in hand changed colour there. Each floor's part
  therefore also holds copies of the neighbouring floors' lights that reach a crossing, seen only by things that
  move. With them the item's colour stays the same (figures below).

## What was proved

Everything below was run at 1280 by 720 on Delver's own Java 8, on 2026-12-14. Pictures and figures are in
`test\shots` after a run (not in git). Differences between two pictures are the mean change of each pixel's colour
(0 to 255) and the share of the 921,600 pixels that changed by more than 24. Other test games were often running
on the same PC, so frame rates are rough and lower than they would be alone.

### The tower, three floors

`tools\test-floors.ps1`, with the game's starting dagger in hand. No exceptions in the game's output.

| Proof | Result |
|---|---|
| 1. Down the holes | From A: A's brown rim, B's blue floor round B's hole, and C's green wooden floor through it (`1-hole-A-B-from-A`, `1-top-down-the-holes`). From B: C's floor (`1-hole-B-C-from-B`). |
| 2. Up the holes | From C: B's blue hole lining, and A's ceiling through both holes (`2-hole-B-C-from-C`, `2-bottom-up-the-holes`). From B: A's ceiling (`2-hole-A-B-from-B`). |
| 3. The stairwells | From the top of A to B, B's blue room at the foot, and from the foot up to A (`3-stairs-A-B-from-A`, `-from-B`); the same from B to C (`3-stairs-B-C-from-B`, `-from-C`). |
| 4a. Walking down, at 60 frames a second | A to B: (19.652, 8.000) to (70.652, 8.000), feet -2.156 both sides. The frame across the crossing differs from the one before by 21.0, against 21.3 for the step before it. B to C: 20.4 across, 19.1 before. |
| 4b. Walking back up | C to B: 16.8 across, 13.5 before. B to A: 18.1 across, 16.3 before. The frame across is busier, but not because of the crossing: see 4d. |
| 4c. Falling from A to C through both holes | Two crossings in one fall. A to B at feet -2.251, falling 0.113 a frame: 15.7 across, 16.4 before. B to C at feet -5.316: 13.1 across, 12.8 before. Landed on C at (10.000, 10.000), feet -6.500. |
| 4d. The same walks with crossing off | The same frames, measured where the crossing would have been. Down: 20.7 across, 21.3 before (A to B) and 20.4, 20.6 (B to C). Up: 16.5, 14.0 (C to B) and 17.6, 13.9 (B to A). The fall: 16.3, 15.9 and 13.1, 12.8. So the crossing frames are like the walk's own. Going up, the crossing always comes on the frame the player steps up, and the game eases the eye up over the next 27 frames or so, most in the first, so that frame is the busiest, crossing or not. |
| 5. Crossing standing still | The same eye held still, pictured before and after a forced crossing, at ten places: each stairwell looking down, up and climbing, each hole looking across and up. Mean difference 0.001 to 0.007, with 0.002% to 0.016% of pixels changed. The same eye pictured twice without crossing: 0.000 at every place. |
| 5. The same without the lights for things that move | At the two holes 1.287 (3.3% of pixels) and 0.952 (3.1%): only the dagger changes colour. With them, 0.001 and 0.007. |
| 7. The real copies don't show | From A with the other floors off (`/other?on=0`), the hole is black. With only the next floor down, B is there and B's hole is black. |

Frame rate, no frame cap, from A looking down both holes, five seconds each, two rounds:

| Drawn | Round 1 | Round 2 | Time spent on the other floors |
|---|---|---|---|
| Own floor only | 3,754 a second (0.266 ms a frame) | 5,819 (0.172 ms) | 0.002 ms |
| Own and B | 3,487 (0.287 ms) | 5,390 (0.186 ms) | 0.012 to 0.014 ms, 2 pieces |
| All three | 3,331 (0.300 ms) | 5,087 (0.197 ms) | 0.019 to 0.021 ms, 4 pieces |

Each extra floor in view costs one more draw of each of its pieces (17 by 17 squares) in the view. The game's own
pass no longer draws the other floors' real copies, so they aren't paid for twice.

### The tower, many floors

The same script reads the tower from the game (`/layout`) and runs every proof for each pair of floors.

| Floors | Map | Set going in | Crossings (walking down, up, falling) | Most a still crossing changed the picture (stairwells, holes) | Proofs took |
|---|---|---|---|---|---|
| 1 | 51 by 17 | | none | | 29 s |
| 2 | 102 by 17 | | 1, 1, 1 | 0.006, 0.002 | 97 s |
| 3 | 153 by 17 | 0.03 s | 2, 2, 2 | 0.006, 0.007 | 166 s |
| 4 | 204 by 17 | | 3, 3, 3 | 0.006, 0.008 | 211 s |
| 6 | 306 by 17 | 0.09 s | 5, 5, 5 | 0.009, 0.012 | 304 s |
| 16 | 816 by 17 | 0.7 s | 15, 15, 15 | 0.048, 0.016 | 703 s |
| 64 | 816 by 119 | 14 s | 63, 63, 63 | 0.049, 0.047 | 2,655 s |
| 256 | 816 by 527 | 587 s | looked at, not run through every proof | | |

The 3 and 6 floor rows are from the code as it is now, with everything else in this README in it. The others were
run before the monsters, the dungeon and the Delver HD work were joined to it.

- **The largest still differences** (0.048 at 16 floors) are single pixels scattered along the edges of textures,
  far from the map's corner, where the numbers that place things lose a little precision. They are not a change
  of light.
- **64 floors.** Walking down, the frame across a crossing and the one before are never more than 0.9 apart. The
  fall lands on the last floor at feet -189.5, and its first 8 crossings match the same fall with crossing off.
  315 still crossings, none above 0.049.
- **256 floors** build and run: 512 pieces, 2,938 lights, about 400 MB of the 786 MB the game may use. The pictures
  from the top, the middle and the bottom look right, and a fall crossed 67 floors in 15 seconds, some of them two
  in one frame.
- **What limits it is starting.** The tower itself is built in under 0.1 s. Setting it going took 587 seconds with
  256 floors against 14 with 64. The game sets up its path finding for the whole map when a level starts, empty
  rock included, and that grows much faster than the map (worked out from the game's code, not timed inside).
  About 64 floors is the most that starts in reasonable time.
  (Those times are from before [the quicker start](#starting-a-level).)
- **Drawing doesn't grow with the floors.** The view ends 32 squares off, so at most about 14 floors are ever
  drawn. From A down the holes with every floor on, the other floors take 0.10 to 0.11 ms of each frame (28
  pieces) with 16 floors and 0.10 to 0.18 ms with 64: about 0.004 ms a piece.

### Monsters and items on other floors

`tools\test-things.ps1`, on the 3-floor tower. With `DELVERFLOORS_THINGS=1` the tower gets the game's own
skeletons, bread and potions (11 of them, held still until a test lets one go).

**Seen.** Each other floor's things are drawn where they would be if the floors were stacked. The game decides in
its own way what is near enough and how it is lit. Sprites, models, shadows and outlines are covered.

| Proof | What it shows |
|---|---|
| From A down the holes (`t1-holes-from-A`) | B's skeleton and bread on B's floor round its hole, with their shadows, and C's potion through B's hole. With drawing them off: gone, 1.31% of pixels differ. |
| From the top of the A-B stairwell (`t1-stairs-from-A`) | B's skeleton and potion in B's east room at the foot. |
| From B looking up the stairwell (`t1-A-from-B-stairs`) | A's skeleton and bread at the top. |
| From C up through B's hole (`t1-B-from-C-hole`) | A skeleton standing on B by the hole's edge, and B's items. |

**Crossing and chasing.**

| Proof | Result |
|---|---|
| Bread hanging in the hole at the crossing height, forced across, eye held still | The same picture twice: 0.000. Before and after: 0.000 too. (Before the lights for things that move it was 0.082, 0.21% of pixels: the bread changed light as it crossed.) |
| A skeleton on the A-B stairs forced down, and one forced up | 0.000 and 0.000% both. |
| Bread dropped into A's hole | Crossed A to B at feet -2.24, falling 0.112 a frame, then 0.116; B to C at -5.24, falling 0.182 then 0.186 (the speed kept). Landed on C, feet -6.500. |
| Bread thrown over A's hole | Crossed twice, still moving east (0.0385 then 0.0377 a frame, only the air's slowing); landed on C. |
| A skeleton stepping into A's hole | Crossed twice and landed on C. |
| Chase down: a skeleton on A, the player walks down the stairwell to B | It follows down the stairwell, crosses A to B, and catches the player in B's east room (`t4-chase-down-caught`). |
| Chase up: the skeleton in B's east room, the player walks up to A | It follows up, crosses B to A, and catches the player at the top. |
| A skeleton on A by the hole, the player below on B | Alerted within 20 frames (it sees the player through the hole), walks to the hole, falls in and crosses. A skeleton on A two squares from the player on B, with the slab between: not alerted after 5 seconds. |

A monster sees across floors in two ways: a straight line through the floors as they are stacked is open (through
a hole, never through a slab), or the game's own flat look along the map gets there by way of a stairwell. If the
way leaves the monster's floor's part of the map, the monster is shown the player at the point where it leaves,
so it goes there, crosses, and goes on chasing.

**Sound.** A sound on another floor is placed against the player at the stacked spot. The test copy's sound is
off, so the figures are the game's own volume and pan, worked out by its own methods, with a silent test sound.

| Proof | The game's way | Now |
|---|---|---|
| A sound on B, the player on A above it | volume 0.000 | volume 0.792, pan 0.451 |
| The same on A, the player on B below | volume 0.000 | volume 0.792, pan 0.451 |
| The player in A's hole, forced across to B | | 0.7917 before, 0.7917 after |
| The player walks down the stairwell from A to B, a sound in B's east room | | 212 turns, one a frame; the largest change in a turn 0.021 in volume; at the crossing 0.4674 to 0.4715 |
| A skeleton's footsteps on A while the player is on B | 0.000 | up to 0.296 |

**Cost.** From A down the holes, 6 things asked for and 4 pictures moved: 5,067 and 5,075 frames a second (0.197 ms
a frame) with the other floors' things not drawn, 4,231 and 4,271 (0.235 ms) with them drawn, so about 0.04 ms a
frame. Measured round the drawing itself it is 0.012 to 0.014 ms.

### Water, lava and particles on other floors

`tools\test-water.ps1`, on the 3-floor tower. With `DELVERFLOORS_WATER=1` the tower gets the game's own water, lava,
torches and drips round its holes and stairwells.

- **Water and lava.** The game draws them after the walls, with shaders of their own. Both get the cut at the
  slabs, and the other floors' water is drawn moved as the walls are. From A down the holes, B's pool and lava and
  C's water show (`w1-A-down-to-C`; without them 8.3% of pixels differ). The most any still crossing changed the
  picture was 0.021.
- **Particles.** Each floor's emitters take their turns with the eye moved to the stacked spot. With the player on
  A, B had 18 to 22 particles alive, against 0 before. Torches on other floors show, flames and all.
- **Sound.** Other floors' water and lava are heard, the same before and after a crossing (lava 0.9864 both).
- **Cost.** About 0.02 to 0.03 ms a frame each for the water and the particles.

### Saving

The level is saved by the game's own save, like any level, with the player wherever they are. What the game
doesn't know, the layout, is written as plain numbers beside it, in the save's folder:
`save\<slot>\delverfloors\level-<level number>[-<travel key>].txt`. It is written whenever a level of floors
becomes the one played, and by `/save`. When the game loads a level and such a file fits it (same name and size),
it is made a level of floors again instead of a new one being built.

- **The tower** (in `test-things.ps1`): things moved off their first places and across floors, the player in B's
  passage, saved, the game closed and started again. The player and all 11 things are on the same floor at the
  same place and height (largest difference 0). Pictures from four set places differ by a mean of 0.04 to 0.14
  between saved and loaded, with no pixel changed by more than 24: only the skeletons' pose, which the game
  doesn't save. The log shows the lights for things that move put back after loading (21 of them).
- **A generated dungeon** (by hand, once): a 3-floor dungeon saved with the player on B beside a hole, the game
  closed and started again. The three floors and their holes came back, the player at the same place. All 221
  monsters and items were on the same floors, 219 at the same place to a tenth of a square (the other 2 were
  monsters that moved before they could be held still). Stepping into B's hole crossed to C as before.

### With Delver HD

Delver Floors runs together with [Delver HD](https://steamcommunity.com/sharedfiles/filedetails/?id=3848328436)
as Delver HD is now, in either order of loading. Both replace the game's shader for walls, floors and ceilings.
Delver Floors adds the cut at the slabs to whichever is in place and then leaves it alone, and Delver HD keeps
its own wrapper round the same text. The other floors are hidden and drawn from two empty pieces of the map put in
the game's list of pieces, not from the shader, so they are drawn the same with either. When the DelverHD app
changes Delver HD's settings, Delver Floors builds the walls' shader again from Delver HD's new files.

Proved with `tools\test-floors-hd.ps1` on the 3-floor tower, Delver HD's filter on and its clock held.
The figures are from the code as it is now.

| Proof | Result |
|---|---|
| Starting | The world shader changes twice at the start (ours with the cut, then Delver HD's wrapper round it) and never after. No exceptions. Before the rest was joined to it, the same was seen with Delver HD's folder loaded before Delver Floors' (`-HDName AHDDelver`); that order was not run again. |
| Each floor seen from the others | Every view as without Delver HD, with Delver HD's look on every floor, each floor cut cleanly at its slabs. |
| The real copies don't show | With the other floors off the view through the holes is black. |
| Crossing standing still, Delver HD's look off (F8) | As invisible as without Delver HD: 0.040 to 0.127, 0.002% to 0.018% of pixels. |
| Crossing standing still, Delver HD's look on | **Not invisible**: at the stairwells 4.3 to 7.4 (2.7% to 7.4% of pixels), at the holes 10.2 to 49.7 (27% to 91%), against 0.15 to 0.99 for the same picture taken twice. |
| Crossing while walking and falling | The walls join with no jump, but the light changes. Walking down A to B: 27.1 across against 25.6 before (without crossing 24.6 and 24.4). Falling A to B: 56.1 across against 19.6 before (without crossing 18.2 and 18.8). |
| Frame rate, from A down the holes | Own floor only 683 a second (1.46 ms a frame); with B 408 (2.45 ms); all three 379 (2.64 ms). Delver HD's own timers: the walls 0.48 ms on the graphics card with the own floor only, 1.10 ms with B and 1.20 ms with all three; its filter 0.25 to 0.65 ms. |

**Why the crossing shows with Delver HD's look on.** Much of Delver HD's look is worked out round the eye, at the
eye's real place in the map: the nearest fixed lights, maps of light, water and open sky round the eye, torch
shadows, floors that mirror the room, drifting dust. On the player's own floor those are right. A floor seen
across a hole is drawn moved, but its real place in the map is 51 squares or more away, so it is lit and dusted
with what Delver HD worked out for the player's floor. At a crossing the eye's real place jumps to the next
floor's part of the map, and everything worked out round it jumps too. This can't be mended from this side: see
[What Delver HD would have to change](#what-delver-hd-would-have-to-change).

**Monsters, items, saving and the dungeon with Delver HD.** `test-things.ps1` and a 3-floor dungeon
(`test-dungeon.ps1 -Seed 1 -Floors 3`) were each run once with Delver HD in the copy. Its clock was not held, so
two pictures of the same view differ by 0.5 to 1 from its drifting dust and the still figures say little. No
exceptions in any of the four games.

- Other floors' monsters and items show in place, as Delver HD's solid ones (`t1-holes-from-A` and the others).
- The dropped bread, the thrown bread and the skeleton each fell through both holes to C. The chases down and up
  crossed and caught the player. The skeleton by the hole saw the player below; the one over the slab did not.
- The sound figures were the same as without Delver HD.
- The save round trip put the player and all 11 things back (largest move 0).
- From A down the holes: 368 and 375 frames a second with the other floors' things not drawn, 364 with them.
- The dungeon: both links crossed by falling in, the floor below seen down each shaft. A still crossing changed
  the picture by 0.49 to 0.72, against 0.42 to 0.67 with nothing done, so at those two holes it hardly showed,
  probably because the lights copied across each hole make what Delver HD works out round the eye nearly the
  same on both sides. That is two holes, looking straight down and up the shaft, no more. 247 to 257 frames a
  second.

### A generated dungeon

`DELVERFLOORS_LEVEL=dungeon` (or `run-test.ps1 -Level dungeon`) puts in a stack of real dungeon floors, made by
the game's own generator, instead of the tower. `tools\test-dungeon.ps1` starts one and proves it.

**How the game makes a level** (from the decompiled game; the later open
[Delver engine](https://github.com/Interrupt/delverengine) and the
[Delver Modding Handbook](https://delvermod.fandom.com/wiki/Dungeons.dat) describe the same pieces):

- The game has no list of levels in its files. `Game.buildLevelLayout` builds it from each theme's
  `generator/<theme>/section.dat`: Camp, Dungeon 1 and 2, The Well, Cave 1 and 2, Lost City, Sewer 1 and 2, The
  Breach, Ruins 1 and 2, then the boss. Eight of these are generated; the others are drawn by hand.
- `DungeonGenerator.MakeDungeon` lays out a maze of 17-square pieces in a grid of 4 by 4 (68 by 68 squares): a
  start, corners, halls, crossings, ends and an end with the way down. For each it takes a hand-made piece from
  the theme's folders, turned to fit, or by chance has `RoomGenerator` make up a room.
- `Level.load` then sorts the pieces' things into the level's lists, adds the theme's surprises, paints the walls
  and floors (`decorateLevel`), puts in torches, monsters, loot and the stairs from their markers, scatters traps,
  and sets the level going (`init`: lights, paths, the pieces that are drawn).

**How the stack is made** (`Dungeon.java`):

1. Each floor's map comes from `MakeDungeon`, called as the game calls it, with every set of dice seeded. Floor k
   is the k-th generated level of the game's list, round again after the eighth.
2. Each floor below the top is made up to 4 times, and the one whose way up best lines up with the way down of
   the floor above is kept. It is placed so the two are the same local square. Without this the floors drift
   apart and the level grows.
3. Each floor is moved down so its highest ceiling is half a square, the slab, below the lowest floor of the one
   above.
4. Each floor is finished by the game's own methods, as `Level.load` does it. The game's stairs are taken out.
5. At each floor's way down a hole of 1 to 3 squares is cut, the same squares on both floors. A fall lands where
   the game would have put the player coming down the stairs.
6. Every light that reaches a hole is copied into the other floor's part, and dim lights are put up each shaft,
   so the item in hand is lit the same on both sides and a deep shaft isn't black.
7. A body crosses only over a hole (`Layout` keeps them as links), so falling into a pit or deep water elsewhere
   does not cross. Another floor's pieces are drawn only within 12 squares of the hole that leads towards the
   player's floor.

**What was proved.** No exceptions in any run, and the maps and pictures looked at. On 2026-12-15 the 3-floor run
passed again. In the 8-floor run one fall failed, because a monster stood at the hole's edge and blocked the player;
the same fall with the monsters out crossed and landed.

| Run | Map | Made, set going | Things | Frame rate: near holes only / every piece in view / no other floor |
|---|---|---|---|---|
| seed 1, 3 floors, monsters in | 357 by 102 | 0.9 s, 0.8 s | 8,586 | 1,027 / 999 / 1,636 a second |
| seed 3, 8 floors | 306 by 476 | 1.6 s, 6.4 s | 22,291 | 737 / 675 / 1,182 a second (measured without monsters) |
| seed 4, 16 floors (before the monsters were joined to it) | 306 by 1,224 | 4.4 s, 46 s | 52,260 | 286 / 294 / 312 a second |

- **Real floors in the game's order.** 8 floors: Dungeon 1 and 2, Cave 1 and 2, Sewer 1 and 2, Ruins 1 and 2, each
  with its own textures, monsters, items and lights (`<tag>-map.png`).
- **Repeatable** with `-Rooms 0`: the same seed made the same floors, holes and heights twice.
- **Holes.** From the rim the floor below is seen down the shaft, and from the landing the floor above, lit, with
  nothing missing. The light on things is the same on both sides of every hole sampled.
- **Crossing standing still**: 0.008 to 0.022 on seed 1, and 0.294 in one picture, where 63% of the pixels moved by
  one step of 255, too little to see. **Dropping through a hole** matches the same drop with crossing off. **Falling in from the rim** lands
  on the floor below, standing, at every link.
- **Top to bottom.** Every link of the 3-floor and 8-floor runs was crossed by falling in from the rim, one after
  another. The test's walker reached only some rims on foot (it can't swim, jump or climb); where it couldn't,
  the player was put at the rim.
- **Monsters and items in the dungeon.** A level of 8 floors holds about 22,600 things. The game is asked to
  draw only those standing on pieces of other floors that are drawn that frame, and each thing is looked at
  once a frame. Before that was done the 8-floor dungeon ran at 253 frames a second; after, 737.

### Drawing only what can be seen

The game asks whether a thing is in the view and near enough, never whether a wall stands before it, so in a maze or a castle most
of what was drawn was behind one. `SightLines` works out each frame which squares of each floor can be seen, for any level of
floors:

- Over each square stands a column with every floor's open space there, each between the heights that floor is drawn between.
  What touches is joined, so a hole, a well or a tall room is one space however many floors it is cut into.
- Lines go out from the eye along the map, each with the slopes at which it still sees anything. At each line between two squares only the
  slopes open on both sides go on; a line with none left has met rock, a slab or a shut door, and stops. Where two lines side by
  side end apart, more go between.
- What a line comes into is seen, with the squares round it. A sloped floor or roof counts as open to its furthest corner, a
  slanted wall's square as open: rather too much than too little. With the eye in rock (a test's, never a player's), everything
  is drawn.
- **A shut door is a wall** if nothing shows through or round it: the game's plain door and its hidden one, whole, with walls
  either side. One of its doors has a barred window and is seen through, as is a gap over a door.
- **Things lying still take no turns** where nothing could be seen of them even with every door open, and three squares past
  that: items, barrels, torches and their flames. Monsters, anything moving, burning, falling or lit go on as ever.

It takes 0.03 to 0.35 ms a frame. Mean of 64 views from 32 open places spread over the floors, seed 9, before and after, on one PC:

| Level | Before | After |
|---|---|---|
| The Layered Maze, 16 layers | 291 frames a second | 663 |
| The Downward Maze, 8 floors | 286 | 834 |
| The stacked dungeon, 8 floors | 631 | 925 |
| The pit, 8 floors | 403 | 610 |
| The castle, 8 floors (it had a way of its own before) | 442 | 528 |

`/cut?on=0` draws everything and gives everything its turn, to compare; `/cut` tells how many squares and pieces were seen,
things resting, and how long it took. The two pictures were compared from more than 500 places in the five styles, looking every way, up and down, on several seeds, with doors shut and open, and none lacked anything a player would see; the few that differed did by a flame, the player bobbing, or a thing of the floor below that had poked up through the slab.

### The pit

`.\tools\run-test.ps1 -Level pit -Seed S` (8 floors by default, 1 to 16) starts a level made to show the idea
off: one tall cave with an open shaft down its middle, and on every floor a ring of rooms and corridors round it.

**How it is made** (`Pit.java`):

- **The rooms.** Each floor is 68 by 68 squares, a ring of 17-square pieces: some the game's own hand-made ones,
  none twice on a floor, and some made up by the game's `RoomGenerator`. Ways in of four kinds lead onto the shaft,
  never onto lava, and wide lit openings show the rooms from across it. Where no room is near enough, a lit hall is
  cut into the rock.
- **The shaft** has a wavy edge about 11 squares from its middle, and its rims are 7 apart in height. The themes go down in
  bands of two floors (dungeon, cave, sewer, ruins), each lit in its own colour, from a ribbed vault at the top to
  a tall spire ringed by fires at the bottom.
- **The ways down.** A path winds down the shaft's wall from each floor to the next, some cut as stairs, with a low
  wall on its open side. A post marks each end: a fire bowl and red light for a way down, a crystal and white light
  for a way up. On some floors rock cuts the rim, so the way on goes through the rooms.
- **Falling.** A slip off a path or rim is meant to land one floor down at most, and wherever a fall lands there is
  a way back up.
- **Big rooms.** Nine floors in ten get a room kept whole though it reaches well into the floor below or above, and
  half of those a second. A big room is one of the game's hand-made pieces (a chasm, a sunken hall, a tall cavern),
  another mod's (More Chunks' CaveBridge), or more often one of our own caverns (`PitCaverns.java`), made from the
  seed as natural rock:
  - **a chasm**: a rift 6 to 9 deep across the cave, the game's deadly fall at its bottom, crossed on bridges of rock
    two squares wide where the ways in cross it, sometimes with a spire of rock standing up out of it;
  - **a sinkhole**: a round pit 4.5 to 6 deep with a ledge round its rim and a ramp curling down its wall to a floor
    with the game's loot, sometimes a pool;
  - **a vault**: a cave whose roof rises 6 to 10 above its floor, with columns, rock hanging from the roof, a ramp up
    its wall to a shelf with loot, and in half of them a shallow lake.

  They are chosen first, before the rest of the rings, and the floor next to one gives up that part of its ring: rock,
  or lower ceilings, where it would meet the big room. A big room is drawn to its own depth, not cut at the floor's
  band, so a chasm is seen going down into the dark and a vault's roof is seen high overhead. A piece that reaches that
  far is used only whole, never cut down to a floor: cut down, More Chunks' BigClimb left a pocket that was dropped into
  and never left. Every way of our caverns can be walked by the game's monsters, and every way in reaches every other
  and the loot on foot. The game's pits stay deadly, as in the game.
- **Monsters and loot** are the game's, from its own markers, with none left within 7 squares of a way's end at the
  start. A monster on another floor gives experience only if the player hurt it, so one that dies on a trap gives
  none.
- The same seed makes the same pit, and it saves and loads like any level.
- **The goal** is the game's: the orb, guarded by a boss, on the bottom floor, and a way out by the start
  (below).

**What was proved.** `tools\test-pit.ps1` for seeds 1, 9 and 47 at 8 floors, run 2026-12-15. It checks that every
floor can be reached and left on foot, walks every path down and up, steps off every path and landing, hugs every
path's inner side, crosses with the eye still at every split, runs a fight, measures the frame rate with the
monsters in, and saves and loads. It exits 1 if anything fails.

| Check | Seed 1 | Seed 9 | Seed 47 |
|---|---|---|---|
| Every floor reached and left on foot, paths walked both ways | yes | yes | yes |
| 77 slips off the paths, 42 steps off landings, 7 walks along the inner side | none over one floor | none over one floor | none over one floor |
| Still crossings: most pixels changed (fails at 300 of 921,600) | 41 | 90 | 235 |
| Frames a second at the slowest view, the top rim looking down, with one game running | 235 | 238 | 220 |
| Start-up, with one game running | 15.5 s | 15.8 s | 14.8 s |
| Experience from six monsters the player didn't hurt | 0 | 0 | 0 |
| Saved, loaded and checked again | yes | yes | yes |
| Exceptions in the game's output | 0 | 0 | 0 |

- **The full runs were made side by side**, three seeds and a sweep at once, so each one failed on frame rate or
  start-up. Those two rows were measured again with one game running, in a shorter run of the same views.
- **Seed 1 also fails the fight**: the player's swing misses the monster in front of them. By hand at the same place
  18 swings missed once. The cause isn't known.
- **The map checks** passed on 27 pits of 1 to 16 floors (`-Sweep`), and seed 3 built twice was the same pit.
- **Two faults in the pictures were the test's own**: some `room-out` pictures are taken from inside solid rock, so
  the shaft shows through the walls.
- **Reviews.** It was reviewed, scored and improved three times: 33, 43 and 43 of 60. It was not scored again after
  the third improvement.
- **Big rooms** (2026-12-19). The map checks (`/pitcheck`) passed on seeds 1, 9 and 47 of the game alone and on seeds
  1, 2, 3, 4, 9 and 47 with More Chunks, at 8 floors: nothing reached and not left, no air of one floor in another's,
  nothing open on one side of a split only, the orb and the way out walked to and back, every floor walked both ways, no
  exceptions. CaveBridge (seed 4) and BigClimb (seed 2) were big rooms; cut down to a floor, BigClimb had left 36 squares
  that were dropped into and never left (seeds 3, 9 and 47). The full proof on seed 1 passed but for a piece used twice
  on a floor (since fixed, and checked by the map checks) and the frame rate, 173 a second at the slowest view: on the
  same PC that day, the build before big rooms measured the same (208 against 215 at the bottom looking up, 182 against
  178 at the top looking down). At first the escape test held on seeds 1, 9, 47 and 11, but on seed 5 at 2 floors 3 of
  24 chasers put on the bottom floor did not climb, in four runs. Three things held walking chasers still, all on ground
  the player walks. A ramp rising 1.8 in a square is too steep for the game's monsters, which are wider than the player.
  A ladder of a big room stood on the line between two squares. And the guide sometimes aimed a chaser at a ledge 4
  higher, nearer the way by another route. A skeleton pressed against a resting vampire bat, and the game's push
  between two monsters grew both their speeds without end, so neither moved again. The chase now leads round all of
  these and keeps the speeds in bounds. After that, seed 5 at 2 floors held three times (12 of 12 chasers climbed), and
  the full escape test held on seeds 1, 9 and 47 at 8 floors, 5 at 2 and 11 at 1, with no speed out of bounds.
- **Our caverns** (2026-12-19). The map checks (`-Sweep`) passed on seeds 1, 2, 3, 9 and 47 at 8 floors, 5 at 2, 11 at
  1, 16 at 3 and 22 at 5: nothing reached and not left, nothing open on one side of a split only, the orb and the way
  out walked to and back, no exceptions. Seed 1 had twelve big rooms on seven of its eight floors, six of them ours
  (three vaults, two chasms, a sinkhole); seed 3 had ten on seven floors, nine of them ours (three chasms, four sinkholes, two vaults). The
  escape test held on seeds 1 and 9 at 8 floors, 5 at 2 and 11 at 1. On seed 47 the chase, the save and the load held,
  but the door used with the orb did nothing (no message, the level unchanged); run again, seed 47 held to the game's
  ending. The cause wasn't found; a chaser between the player and the door is likely, and the test now notes what the
  player was looking at when they used it.
- **Our caverns in the maze and the dungeon** (2026-12-19). In the maze (`Maze.layCaverns`, `Settings.maze` 3) a
  cavern takes the place of one of the maze's pieces, with two or three ways in (a vault two, on sides next to each
  other, which leave wall for its shelf), and every other floor it reaches gives up that place (cell 5, rock). It goes
  only where no piece of the map it is in holds stairs or a well going its way: such a piece is drawn between the
  cavern's heights, and from the next floor its copy of the stairs, in its own floor's stone, was drawn over that
  floor's own (seen on seed 1's floor A before this). A chasm's or a sinkhole's roof is kept under the floor above. In
  the dungeon (`Dungeon.caverns`) a cavern replaces one of the generator's corners, halls or crossings, with its ways,
  where every floor it reaches is solid rock there and no hole is in its pieces. `test-styles.ps1` passed on the maze
  of seed 1 at 8 floors (eight caverns, four sinkholes, three chasms, a vault with its shelf), seed 3 at 4 floors
  (`size=3;tangle=2;wells=2;theme=cave`: a vault and a chasm) and the dungeon of seed 1 at 8 floors (four: two
  chasms, a sinkhole, a vault), with every stairs crossing unseen and no exceptions. The dungeon's caverns reach less
  far past their floors than the pit's, as its floors are further apart.

### The pit's goal and escape

The pit is played as the game itself is: go down to the bottom, kill the boss there and take the orb, then get back
up with the dead after you and leave by the door near where you started, to the game's own ending. Nothing is won
without the orb. (`Pit.java` places them, `Escape.java` runs the chase, `EscapeTests.java` has the test requests.)

- **The orb and the boss** are the game's: the pit puts the game's boss marker on the bottom floor, and the game
  makes its orb and a random boss there, as it does on its last level (seed 1's is a lich of level 14). The place is plain ground of the
  rim, flat, with room round it, walked to from the start and back, away from the spire, its fires and crystals, and
  round the shaft from the foot of the last path (10 squares or more from it, 8 if nothing else fits). A violet light hangs over it, and
  the fires and crystals keep off it. The orb is taken the game's way, with the use key.
- **The way out** is the game's exit door (`ExitTile`, with the game's own door picture), set in the rock wall of a
  square walked to from the start, within a few steps of it and preferably behind the player as they start. A warm
  light hangs before it, and the things the room had standing in front of it (shelves, chests) are taken out.
  Without the orb the door says the game's "cannot leave without the orb"; with it, the game's win takes the player
  to its ending level. The game's own door is used rather than a class of the mod's, so a save holds only game
  classes. The new game's opening warp is taken off the player when a new pit is put in: the game's door would
  otherwise lead back along it instead of out.
- **The escape.** Taking the orb starts the game's own escape: its message, its chase music, the flashes, shakes and
  falling dust. The game's own spawner can't send the dead here: it adds monsters only while the whole level has
  fewer than 15 (the pit has about 200), picks squares anywhere in the map, which here is every floor side by side,
  and the pit has it off. So the mod has its own, in the spirit of the game's: one of the game's UNDEAD monsters every
  3 seconds, alerted, while fewer than 6 are within two floors of the player. (The game's adds one a second up to 15
  in a level of one floor, most of them far off; here they all come near.) Each comes on the player's floor (half
  the time) or one or two floors above, 6 to 16 squares away, on ground walked to from the start and back, inside
  its floor's band; never over the shaft, on a path or its lip, in rock or in a solid thing, nor in the player's
  sight ahead of them or within 9 squares. Chasers left more than two floors from the player's are taken out, so
  more go on coming as the player climbs, however deep the pit. (At first no more came once 24 were kept anywhere in
  the level, and those left far below still counted, so on a deep pit the chase would have dried up partway up.)
  They are made at level 20 for the player, as in the game's escape, at their floor's depth: levels of
  about 10 to 13 at the bottom, 4 or so near the top. They are kept by their id, saved with the level, so a game saved
  mid-escape goes on with the same chasers.
- **Chasers across floors.** The game's path finding is one flat map, so on its own a monster on another floor
  follows only by sight and stops where it lost the player. A chaser on another floor, at most two from the
  player's, is led to them. A flood over its floor's walkable squares (a step up or down at most, with room to
  stand, as the pit's checks walk) gives the walk from each square to the end of the way towards the player, where
  it crosses. Each frame the chaser is aimed one square along that walk, so it goes round to the way's foot, up or
  down the way, and crosses as any monster does; on the player's floor the game's own chase takes over. The game
  moves a monster only within 17 squares of the player along the map, so a led chaser further off is given its turn
  with the player stood 16 squares from it, towards them. In its turn a led chaser doesn't see the player: one that
  did would stop to cast or shoot at them from below, and stand still after each. A flying one above the player that
  has seen them sinks to their height.
- **Steam.** While the mod runs, the game's Steam achievements are held back (the orb's, the win's), so a test never
  grants a real one. The test copy has no Steam id anyway, and the log says Steam is not running.
- After the win the mod lets go: the ending is the game's, with no level of floors made in it.
- **The orb's glow from above.** The orb carries the game's red, pulsing light, one of the lights the game works out
  every frame (at most 4, those nearest the eye, where they really are in the map). Another floor's never lit that
  floor as it is drawn stacked, so the glow on the ground round the orb showed only from the bottom floor and came on
  as the player crossed: the pit's still crossing at G looking down failed on it. Now, as each other floor's pieces
  are drawn, the lights given to the drawing are the nearest of the frame's own and that floor's, moved into place
  (`ThingsLights.java`; `/movinglights?on=0` turns it off). Across that crossing the picture changed by 0.116 with
  it and 1.856 without. The things of other floors are still lit without them: a monster by the orb turns red as the
  player crosses.

**What was proved.** `tools\test-escape.ps1`, run 2026-12-16. For each pit it checks the orb and the boss (once each,
on the bottom floor, walked to from the start and back), uses the door without the orb, kills the boss with one
blow from the test server, takes the orb with the use key and watches the chase start. Then the climb: the player is
held three steps above the crossing of the last way up, and four times a chaser is put on the bottom floor, 8 to 14
walking steps from the way, alone; each must find the way, climb it, cross and come within 3 squares of the player
within 60 seconds (its walk is at most about 40 squares at about 1.1 a second, some 36 seconds; a skeleton mage
stops about 2 squares off to cast). Then the player is taken up to the top a floor at a time, 20 seconds on each,
checking that new chasers go on coming and that no more than six are kept. Then it saves, closes the game, starts it
again from the save, and leaves by the door with the orb. It exits 1 if anything fails. `/pitcheck`, and so `test-pit.ps1` and its `-Sweep`, also check that the orb
and the door are walked to from the start and back.

| Check | Seed 1, 8 floors | Seed 9, 8 | Seed 47, 8 | Seed 5, 2 | Seed 11, 1 |
|---|---|---|---|---|---|
| The orb, once, on the bottom floor, walked to from the start and back | H (26, 43) | H (26, 26) | H (43, 40) | B (29, 23) | A (43, 28) |
| Its boss, awake, on the orb | lich, level 14 | lich, 14 | lich, 13 | lich, 9 | lich, 6 |
| The door, walked to from the start and back; things taken from before it | 1 square; 2 | 1; 4 | 1; 1 | 0; 2 | 1; 2 |
| The door without the orb: the game's message, the level kept | yes | yes | yes | yes | yes |
| The orb taken with the use key, the game's escape message | yes | yes | yes | yes | yes |
| Chasers in the first seconds, at most 6 near; any on a wrong square | 4; none | 4; none | 4; none | 4; none | 4; none |
| The game's flashes and shakes (the most shake) | 6.17 | 3.49 | 6.26 | 3.03 | 6.24 |
| Chasers put on the bottom floor 8 to 14 steps from the way that climbed, crossed and reached the player | 4 of 4 | 4 of 4 | 4 of 4 | 4 of 4 | (one floor) |
| Their times, in seconds | 10, 10, 8, 22 | 24, 20, 6, 26 | 24, 28, 31, 24 | 8, 10, 10, 20 | |
| Up to the top a floor at a time: chasers made, taken out, most kept | 11, 5, 6 | 11, 5, 6 | 14, 8, 6 | 6, 0, 6 | |
| Experience from monsters the player did not hurt (all experience) | 0 (0) | 0 (3) | 0 (0) | 0 (0) | 0 (3) |
| Saved, closed, started again: the orb carried, the same chasers, the chase going on | 6 chasers | 6 | 6 | 6 | 4 |
| The door with the orb: the game's ending, and no pit made in it | yes | yes | yes | yes | yes |
| Exceptions in the game's output | 0 | 0 | 0 | 0 | 0 |

- The table is the last run of all five, with the final code. Every new floor of the climb either had a new chaser or
  already six within two floors of the player. All experience in the chase came from monsters killed by the game's
  escape, which drops magic beams from the ceiling near the player and counts them as the player's (the game's
  output names each); the game gives that experience too.
- **How following across floors failed before.** The first check (a chaser that happened to be near followed the
  player up) failed on seeds 9 and 47 before chasers were led to the ways, then on seed 5 (a chaser that had come
  down was counted), and on seed 47 again in a later run of all five: chasers on the bottom floor 8 or more squares
  from the way ended a minute where they started, with no crossing, though counted as led. Traced on seed 47, with
  chasers put 8 to 14 steps from the way, 1 of 3 reached the player. The causes, each measured: (1) the game moves
  no monster more than 17 squares from the player along the map, and the leading gave up past 16.5, so those
  chasers never moved; (2) a square was judged on the way by its distance from the middle, which takes in the ground
  beside the way's raised part, so chasers were aimed into its side; (3) along the way they were aimed round its
  curve, which a corner of the next square blocked; (4) the game takes an aim as reached when it is within 0.12 on
  either axis and picks another; (5) a chaser that saw the player at the stacked spot stopped to cast or shoot (a
  skeleton mage stood 50 seconds at the top of a way). After the fixes, traced runs reached 6 of 6 and 8 of 8 on seed
  47 and 8 of 8 on seed 5. In the run of all five before the last fix (5), seeds 47 and 5 each failed one of four
  (a skeleton mage, a skeleton minion), both held at one spot; the run before that failed the experience check on
  seeds 9, 47 and 5, which then counted the escape's beams as well (it now counts only experience not explained).
- Every boss in these runs was a lich.
- **The pit's own proof** (`test-pit.ps1`, seed 1, 8 floors) was run again with the orb, the boss and the door in:
  the orb and the door were walked to from the start and back, the door 4.5 squares from it. The first run failed
  the still crossing at G looking down (the orb's glow, above) and the fight (the known miss); the second, with the
  glow carried across, held every check but the frame rate at the top rim looking down, 188.5 a second against a
  mark of 200 (222.5 in the first run). Measured again at that view, it was 192 a second with the other floors'
  moving lights on and 193 with them off, so the PC was slower, not the drawing. A third run, after the chasers'
  turns were changed (`Things.java`), held every check: 216.1 frames a second at that view (with two other Java
  programs running beside it), no exceptions, the pictures looked at. Seeds 9 and 47 were not run again.
- **Pictures** (`test\shots\escape<seed>-<floors>-*.png`): the door before the room's light, the boss on the orb
  under its violet light, the orb red over the boss's remains, chasers coming at the player, a chaser that
  followed the player up (seed 9's has none in view: the skull was beside the player), and the game's ending. Looked
  at for every pit.

### Custom games

`tools\play.ps1` with nothing given opens the game at its own main menu. Choosing an empty save slot and pressing Play
opens a window that asks what the new game is (`FloorsMenu.NewGameWindow`): **Delver** as it comes, an **Adventure** (a new
outdoor run, [OVERWORLD.md](OVERWORLD.md)) or a **Custom Game**, whose button says what is chosen ("Custom Game: Pit, 8 floors"). Delver
begins at once; an Adventure first asks what a death is to be in it (`FloorsMenu.DeathWindow`; One Life, Lost and Found or Safe
Return, [OVERWORLD.md](OVERWORLD.md), "What a death is"); Custom Game opens a window of settings, whose Start begins it. The settings, and which
kind was begun last (chosen first next time, for a controller too), are kept in `save\delverfloors-menu.txt`.
(`FloorsMenu.java` is the windows, `Settings.java` the settings.) A slot with a game in it goes on as the game does: the
game's own listener on its Play button is kept, behind ours.

| Setting | Choices |
|---|---|
| Style | Pit, Downward Maze, Layered Maze (`MAZE-LAYERS.md`), The Castle (`CASTLE.md`), Stacked Dungeon |
| Floors | 1 to 16 |
| Floor size, Passages, Rooms, Open wells | For the maze only: how big, how winding or looped, how many rooms, how many holes through the floors |
| Floor size, Great rooms, Doors, Tall halls | For the castle: how big, how many of the game's own hand-made rooms, how many ways round there are between its rooms, how many halls two floors high |
| Looks | All by depth, or one of the game's themes for every floor |
| Monsters, Treasure, Light | None or little up to a lot |
| Escape chase | How hard the dead come once the orb is taken, or not at all |
| Seed | Empty for a new place each time, or a number for the same place again |

- **A saved game keeps what it was made with**: its settings and goal are written beside the level. Changing the menu
  changes only new games. After a death, beginning again makes the same kind of level.
- **Normal Delver is left alone.** Begun as Delver, and in any save the mod didn't make, no level of floors is put in.
- **The same goal in every style**: the orb and its boss at the bottom (the game switches a boss off where it
  doesn't fit; `Goal.seeToBoss` then puts one on the nearest ground to the orb), the exit door, the chase (`Goal.java`,
  `Ways.java`). In the pit and the maze the door is by the start. In the stacked dungeon it is on the bottom floor,
  near where the last hole lands, since there is no way back up.

**The maze** has stairs down far from the stairs in, and wells open through several floors. Each floor is planned whole
before it is built, so every floor is known to be joined to the next. It was first a maze of passages all two squares
wide that filled the whole floor, with a few bare boxes for rooms. Set beside other ways of making such places, what it
lacked was plain:

| Other makers of levels | What they do | Now in the maze |
|---|---|---|
| Rooms and mazes (Nystrom) | Rooms first, the maze between, dead ends filled back in | Big things placed first; about half the dead ends filled in, which leaves rock to cut halls and niches into |
| Brogue | Rooms of many shapes; a way round only where the walk was long; set pieces | Nine shapes; a dead end is opened only onto a neighbour a long walk away; 30 kinds of furnished room |
| NetHack, Dungeon Crawl | Special rooms and hand-made vaults | No kind of room twice on a floor while others are left; the game's own hand-made rooms |
| Delver's own | Hand-made pieces, 17 squares a side, full of props | The same pieces, read from the game being played: six cells of the maze are exactly 17 squares |

- `Maze.java` lays out the cells: wells, stairs, the game's rooms, then a great room, galleries, middling and small
  rooms, then the maze round them. Each remaining dead end is a way round, is filled in, or ends in a closet with
  something worth the walk. The game's rooms are joined on last, so none is ever the only way on.
- `MazeShape.java` makes squares of them: round, cross-shaped, pillared, sunken, raised and cave-like rooms under stepped
  roofs; grand halls with bays, low squeezes one square wide, humps, dips and wet dips, ribbed roofs, worn caves,
  higher roofs where passages meet, niches, and slits that show one passage from the next. It then walks the floor and
  fills in anything cut off.
- `MazeSets.java` furnishes each kind of room with the game's props, paving, walls and coloured light: libraries,
  barracks, crypts and jails in the dungeon; nests, mines, camps and groves in the caves; cisterns, pipe rooms and dens
  in the sewers; temples, tombs and treasuries in the ruins. A solid thing goes only where the squares round it still join.
- `MazePieces.java` puts in the game's rooms: turned to meet the passages, kept between the floors above and below, pits
  made shallow, and any place raised that could be dropped into and not left.

A maze's plan is worked out again from its settings, and the first ways of laying one (`maze` 1 and 2) are gone: a maze
saved with one of them is not kept as it was.

**What was proved** (`test-styles.ps1`, 2026-12-16), with no failures and no exceptions:

| Level | Settings |
|---|---|
| Maze, seed 3, 4 floors | small, looped, many wells |
| Maze, seed 1, 8 floors | as it comes |
| Dungeon, seed 1 at 3 floors and seed 3 at 5 | as it comes |
| Pit, seed 9, 4 floors | one look, no monsters, little treasure, bright, hardest chase |

In the maze runs (of the first kind of maze) every open square was walked to and back, and standing still across a crossing on each flight of stairs
changed the picture by 0.012 or less on average. Four of four chasers climbed the stairs to the player in both. In every
run the door refused without the orb, the undead came, a save in mid-escape came back, and the door won with the orb.
For the dungeon the walk from the start to the orb is not checked there: the walker can't do the slopes and drops of
the game's own floors.

Three faults in the goal were found by starting many levels, and put right: the orb without its boss (it didn't fit
where the game put it), a solid prop in the only way between the orb and the door in a dungeon (`Goal.seeToWay` clears
it), and a dungeon with no place for the door near the landing (now looked for over the whole floor). After that, 18
starts (12 dungeons, 3 mazes, 3 pits, of 1 to 10 floors) all had the orb's boss, the door, and a way walked between.

**The maze as it is now** (2026-12-17) was proved the same way, with no failures, on seed 1 at 8 floors, seed 3 at 4
(small, looped, many wells, all caves) and seed 7 at 5 (big, many rooms); a dungeon, a pit, the escape, the things' and
the water's tests were run again after it. Then about 110 mazes of mixed sizes and settings were each walked from start
to orb to exit: one failed (seed 57, 8 floors, `size=4;chambers=2;tangle=0;wells=1`: an exception, then no answer). Its
log was lost, 17 more starts of the same maze were clean, and the cause is not known. The game's own rooms are left out
of one check: they have ledges and pools that aren't walked to, but nothing in them may be stuck or out of reach. A
maze of 16 big floors is made in 4 s, one of 8 as it comes in 1.3 s, and runs at about 680 frames a second. Pictures of
the rooms and passages on floors of two mazes were looked at.

Its candles, braziers and campfires showed a fault in the lights of other floors (`ThingsLights`): a fire near the stairs
lit the next floor from one side of a crossing and not from the other. A fire that stands still now lights only its own
floor, as the game has it. Grass in sight of the stairs still leans a little differently across a crossing (0.11 on
average at most), as it sways by where it is in the map.

The menu was worked through the mouse and keys by the test server, and looked at: choosing a maze and playing it,
saving and coming back to it, a normal game in another slot, and dying in a pit and beginning again in a new one.

### The map

The game draws one map of the whole level, which here is every floor side by side, so a floor of a 16-floor maze was a
sixteenth of the page, and the level's long name pushed the map under the page's frame. Now, in a level of floors:

- **The map key shows one floor**, as big as the game's page has room for, with a short title ("The Maze, Floor 3 of
  16"). The wheel, the arrow keys, a controller's pad or a click on a floor's bar turn to other floors that have been
  seen; the rest stay shut.
- **At the side is a bar for each floor**: been to, not been to, the one shown and the one the player is on.
- **Marks** show the stairs (or the pit's paths) down and up, holes, the way out and the orb, each once its place has
  been seen. The orb's goes once it is taken. Squares that drop to the next floor are shaded.
- **The corner map shows only the player's own floor**, and **the game's map-filling spell uncovers only that floor**;
  it uncovered them all.

The squares are still drawn by the game: the page and the corner map are cut from the picture it makes (`FloorsMap`,
`FloorsMapPage`). Nothing more is saved: which squares were seen is in the game's own save (in the
Layered Maze the squares walked are kept too, in the level itself: `FloorsWalked`).

Tried on 2026-12-17 in a 16-floor maze, an 8-floor pit and a 4-floor dungeon: the map key and Escape, the wheel, keys and
clicks, the spell, a fall through a hole, a save and load, and windows of 800 by 600, 1280 by 720 and 1920 by 1080, with
every picture looked at. It opens in about 2 ms (18 ms the first time). A maze, a pit and a dungeon passed
`test-styles.ps1` again after it. The map has not been tried with Delver HD, whose code doesn't touch the game's map.

## A controller, and a small screen

Every window of the mod can be worked with a controller alone (2026-12-26): what a new game is, what a death is, Custom
Game, the notice board, the quest log, the strongbox, the smith's offer, and the map. They are all made from `PadWindow`,
which takes the controller's turn itself in place of the game's (`WindowOverlay.tick`):

- **What is chosen has a gold frame.** The game only turns its words gold, which "Yours" on the notice board is already.
- The stick or the D-pad goes through what can be chosen (in the strongbox, along and between its rows), A presses it, B or
  the Inventory button shuts the window. On the board, one press goes from notice to notice.
- **The quest log opens with View** (Share on a PlayStation controller), which the game gives nothing to, and turns its
  pages with left and right or the shoulder buttons.
- The seed in the Custom Game window is set a digit at a time: A, then up and down for the last digit, right for one more.
- **Words that name a key name the button** once the player uses a controller, and the key again once they press one or move
  the mouse (`Pad`). The names follow the buttons the player has chosen in the game's options.
- The map's floors turn with the D-pad: the game doesn't work a controller's D-pad out while a map is up, so they never did.
- One window over another each took every press (Delver gives them all their turns): only the one in front does now.

**Small words** in these windows were drawn at 1.4 to 1.7 dots of the screen to a dot of the letter at 1280 by 800 (the Steam
Deck's screen), so letters lost lines. They are now drawn at a whole number of dots, two or more. Every window was looked
at at 1280 by 800, and all but the pause menu and the smith's offer at 1920 by 1080 or 1280 by 720 too: all of it can be read, and it fits.

Tried with presses made by the test server (`/pad?press=A`), which go in where a real controller's do, and with real keys
sent to the window. **Not tried: a real controller, a Steam Deck, Proton.** `DELVERFLOORS_WINDOW=1280x800` gives a test's window that size.

### Starting a level

A level of floors used to keep the game still while it was set going: 24 s for an 8-floor maze, nearly 8 minutes for the
biggest of 16. Nearly all of it was one step of the game's path finding, which makes places at the same spot one by
comparing every place with every other. `FloorsPaths`, put in the game's public field for its path finding, looks them
up by their spot instead. `/paths` sets a level up both ways and compares every place and every way between them:

| Level | The game's way | The quick way | Differing |
|---|---|---|---|
| Maze, seed 1, 8 floors | 23,926 ms | 33 ms | 0 of 88,257 |
| Pit, seed 9, 4 floors | 3,121 ms | 37 ms | 0 of 32,374 |
| Dungeon, seed 1, 3 floors | 763 ms | 25 ms | 0 of 10,825 |

The tower of 256 floors is set going in 0.2 s (587 s before) and a 16-floor dungeon in 0.3 s (46 s). Only levels of floors use it; any other level is set up the game's own way.

**The loading screen** (`Loading`) says what is being made, what is being done ("Digging floor 3 of 8") and has a bar that
follows the work done. Making a level holds the game up, so the work itself puts a new picture on the screen as it goes.
From the click to the level: 1.2 to 1.6 s for the 8-floor pit, 2.3 s for the biggest 16-floor maze, with never more than
0.3 s between pictures, then up to 1.3 s more under the last one ("Raising the walls") as the game builds the walls for
drawing. A saved game shows it too, for a twentieth of a second. The level is made before the game draws any of its own first level.

A game made after another was saved in the same sitting took 11 s instead of 2: the game's copying of things keeps a list
as big as the biggest level saved, and wipes it all for each thing copied. `Finishing.quickCopies` gives it a new one.

### Passages over and under each other (the weave test)

(The scripts that proved this and the next three sections, `test-weave.ps1`, `test-weave-things.ps1`, `test-crossover.ps1` and
`test-layers.ps1`, were taken away on 2026-12-25, as no player can choose these levels. They are in git at `81207aa`.)

A test for a maze that winds over and under itself (`CROSSOVER.md`): one floor with a **gallery layer**, a second part
of the map that is the same place as the floor, cut apart at 1.6 above its walking height, just over a passage's roof.
Passages stay in the floor's part; decks (bridges, raised passages) are in the gallery layer's; ramps and the tall room
are in both, as the tower's stairwells and holes are. It has a passage that goes over another (ramp up, deck, ramp down,
the passage under it going through a low squeeze) and a bridge across a tall room, both on loops.
`.\tools\run-test.ps1 -Level weave`, then `.\tools\test-weave.ps1`. Proved on 2026-12-19: crossing standing still at
nine places changed the picture by at most 0.012 (0.022% of pixels), walks and a fall off the bridge across the
crossings changed frames like the same walks with crossing off, walking under the deck and the bridge crossed nothing,
and the gallery layer cost 0.014 ms a frame.

`-Floors N` stacks N such storeys (1 to 128, two parts each: the tower's 256), 4 apart, joined by a stair and a hole
down from each. Between storeys a body crosses only there (links, as in the maze), and between a storey's own two parts
anywhere (`Layout.withStoreys`), and the player's own storey is always drawn whole. At 128 storeys it starts in 0.3 s;
on the top, middle and bottom storeys, and down the stair, up it and down the hole from storeys 0 and 64, every proof
held (the worst still crossing 0.140 at storey 127, scattered pixels from the precision of places far from the map's
corner), at 533 to 740 frames a second. The figures are in `CROSSOVER.md`.

Monsters and items work on it (`.\tools\test-weave-things.ps1`, which starts its own games): seen on a bridge from the
hall below it and the other way, crossing between the parts standing still with no change, falling off the bridge and
down the hole, chasing the player over the deck, under it, over the bridge and down and up the stair between storeys,
seeing the player across the hall but not through a deck, and hitting them only where the game's reach allows: not
through a deck, but across the line between the parts on a ramp. Making the stair work fixed how a monster on another
part sees the player along a way shared by two parts only at its middle.

### The maze with weave crossings (`Settings.maze` 4, on trial)

`-Settings 'maze=4'` lays a maze whose passages go over and under each other: each floor has one or more **weave
crossings**, a passage that climbs 6 steps to a deck, crosses another passage running under it, and comes down 6 steps
the far side. A gap beside the deck drops into the passage below. Each floor is two parts of the map, one storey: its
upper part (a copy of its squares with the decks laid in) and its own (`Maze.partOf`, `upperOf`), crossing anywhere by
height but in a cavern's piece. The stairs cross twice. The escape's chasers, the map (a page a floor, its decks drawn
over it), `/goal` and `test-styles.ps1` count floors as storeys. Mazes of 3 and before are laid as they were, and 3 is
still what a new game gets. `CROSSOVER.md` has the plan and the proofs.

`.\tools\run-test.ps1 -Level maze -Settings 'maze=4'`, then `.\tools\test-crossover.ps1` (pictures named `x-`, figures in
`test\shots\crossover-results.txt`). Proved on 2026-12-19 on seed 1 at 3 floors: 5 crossings and 2 stairs, crossing
standing still in 28 places changed the picture by no more than it changes on its own, every walk over, under, off a deck,
down a ramp and down and up a stair crossed as it should, and `/goal` found every square walked to and back and the two
parts of each floor the same. `test-styles.ps1 -Settings 'maze=4'` on the same maze passed whole: chasers climbed the
stairs to the player (4 of 4), it was saved and started again mid-escape, and the door won. The same held on seed 3 at 8
floors and seed 9 at 5 floors of size 5, and the default maze and the pit's escape held as before.

### Bridges and galleries (`Settings.maze` 5, on trial)

`-Settings 'maze=5'` lays maze 4 with two more kinds of crossing, in rooms. A **bridge** crosses a room from wall to wall
on a deck reached by ramps from the passages outside: the room is seen below it, and walking off drops into it. A
**gallery** climbs inside a room to a deck along its wall, and either goes out through the room's end wall to a passage
beyond, or ends at the wall with a cache on it (gold or one of the game's items). The room's roof is raised, and its
floor runs on under the deck. Maze 4 is laid as it was. `CROSSOVER.md` has the rules and the proofs.

`.\tools\run-test.ps1 -Level maze -Settings 'maze=5'`, then `.\tools\test-crossover.ps1` (`-Most 2` for two of each
kind, `-Caches` for the galleries with a cache). Proved on 2026-12-19 on seed 1 at 3 floors (8 crossings, all proved),
seed 3 at 8 floors and seed 9 at 5 floors of size 5 (two of each kind): every crossing standing still changed the
picture no more than it changes on its own, every walk crossed as it should, and the shared squares were the same.
`test-styles.ps1 -Settings 'maze=5'` passed whole on seed 3 at 8 floors once chasers could pass a resting monster at
the edge of a doorway (`Escape.standsIn`, for every kind of level; the pit's escape held as before).

### Thin layers (the layers test)

Another way to the same end (`CROSSOVER.md`): instead of floors of two parts, one stack of **thin layers**, each one
passage high and 1.7 below the one above, any two neighbours crossing anywhere by height as the tower's floors do. A way
climbs or drops a layer wherever it has a ramp (7 steps of 0.243, not a stair a storey tall), so passages lie over
passages over passages, as many deep as the stack. The test (`DELVERFLOORS_LEVEL=layers`, 1 to 64 layers, 6 by default)
is a well through every layer with a gallery round it on each, a bridge across it on each crossing the one below, and
ramps down from each layer to the next.

`.\tools\run-test.ps1 -Level layers [-Floors N]`, then `.\tools\test-layers.ps1`; `.\tools\test-layers-things.ps1`
starts its own game. Proved on 2026-12-20 at 6, 16 and 64 layers: crossing standing still on every ramp both ways and
in the well changed the picture by at most 0.076 (0.125% of pixels, at 64), the whole way down and back up crossed once
for every layer, a fall down the well crossed every layer (63 at 64) and landed on its floor, and every layer in view
cost about a millisecond a frame at 64 (830 to 1,030 frames a second, against 1,900 to 2,100 for the player's own
layer alone). Monsters and items, on 6 layers: seen from other layers, crossing, falling the whole well, chasing down
and up ramps, seeing up the well but not through a floor or a bridge, and blows across the line on a ramp.

The **Layered Maze** (`Settings.maze` 6), in the Custom Game window and behind an Adventure's maze entrances, is a maze
laid in such layers: `MAZE-LAYERS.md` is its doc. Its rooms have doorways and doors, and its map tells the ground walked
from the ground only seen and numbers each ramp with the layer it leads to.

**The Castle** (`Settings.CASTLE`) is packed with rooms that share their walls and open straight into each other, with no
passages, and is gone up, the orb at its top: `CASTLE.md` is its doc.

## Build and run

PowerShell, from the repository's folder. Delver is looked for in
`C:\Program Files (x86)\Steam\steamapps\common\Delver`; `build.ps1` and `make-test-copy.ps1` take `-GameDir` for
anywhere else. The game must already have the older code mod loader in its
`delver.jar` (`tools\install-loader.ps1` of `delver-texture-mods` puts it there).

```powershell
.\tools\make-test-copy.ps1 -Fresh
```
Copies `delver.jar` and its Java into `test\game` (once), wipes the copy's saves, writes its options (a window, no
sound, no frame cap), builds the mod and puts it in the copy's `mods` folder. Nothing in the Steam folder is
changed, and the real saves are never read or written.

```powershell
.\tools\play.ps1
```
To play rather than test: the game's main menu, where Play on an empty slot asks what the new game is. The mouse turns the view, the UI and sound
are on, and monsters can kill you. It runs in `test\play`, with options and saves of its own, and uses the game copied
into `test\game` and the newest build of the mod. Games saved there stay there. Its output goes to `test\play.log`.

`-Seed S`, `-Level pit|maze|dungeon|tower` or `-Floors N` starts that level at once in the first save slot instead,
wiping the game there. `-Continue` goes straight into the game saved there.

```powershell
.\tools\run-test.ps1
```
For the tests, not for playing: the view is held still, the mouse let go, the UI hidden and the sound off.
Starts the copy with `DELVERFLOORS_TEST=1`. It starts a new game, swaps its level for the test tower and stands the
player on floor A, and answers a dev server on `127.0.0.1:47830`. `-Floors N` builds a tower of N floors.
`-Level dungeon -Seed S` puts in a generated dungeon (`-Rooms 0` to make the same one exactly again), and
`-Level pit -Seed S` the pit, and `-Level maze -Seed S` the maze. `-Settings 'size=3;monsters=2'` sets any of the
menu's settings (`Settings.java` lists them). `-Slot N`
picks the save slot; a level of floors saved there is loaded instead. The game's output goes to `test\game.log`.

```powershell
.\tools\check.ps1
```
After a change, the only one to run: it reads what has changed since `master`, picks the checks that change can break,
builds, and runs them four at a time, each in a copy of the game of its own under `test\lanes`. It says passed or FAILED
for each, and doesn't run again what has passed on the same code. `-Plan` only says what it would run and for how long,
`-List` lists every check, `-Only a,b` runs those, `-Wide` adds those further from the change, and `-All` runs everything.
The scripts below are what it picks from.

```powershell
.\tools\test-floors.ps1
```
Runs the tower's proofs against that game, for however many floors it has: pictures to `test\shots`, figures to
the screen and `test\shots\results.txt`.

```powershell
.\tools\stop-test.ps1
```
Closes the test game (only the one `run-test.ps1` started).

```powershell
.\tools\test-things.ps1
```
Monsters, items, sound and saving. It starts and stops its own games (the save round trip empties the copy's
`save\1` first) and writes `test\shots\things-results.txt`.

```powershell
.\tools\test-dungeon.ps1 -Seed 3 -Floors 8 -Sample 3
```
Starts a game with that dungeon, proves it and stops it. It writes `test\shots\d<seed>-<floors>-results.txt`, a
map and the pictures it names. `-Sample K` proves the first, the last and K-2 links between instead of all.

```powershell
.\tools\test-pit.ps1 -Seed 1 -Floors 8
```
Proves the pit: about 25 minutes, starting and stopping its own games. It writes
`test\shots\pit<seed>-<floors>-results.txt` and its pictures, and exits 1 on any failure. `-Sweep` runs only the
checks of the map over many seeds and sizes, and `-Repeat` builds a seed twice and compares.

```powershell
.\tools\test-escape.ps1 [-Seed S -Floors N]
```
The pit's goal and escape: seed 1 at 8 floors, the one pit given, or several (`-Runs 1:8,9:8,47:8,5:2,11:1`). It
starts and stops its own games (in save slot 3, emptied first) and writes `test\shots\escape-results.txt` (or
`escape<seed>-<floors>-results.txt`), pictures of the door, the orb and its boss, the orb, a chaser, a chaser that
followed the player up, and the ending, and the game's output for each pit. It exits 1 on any failure.

```powershell
.\tools\test-styles.ps1 -Level maze|castle|pit|dungeon [-Seed S -Floors N -Settings 'a=b;c=d' -PlanOnly]
```
Any style with any settings: the map, the goal, the stairs, the chase, a save and the win. It starts and stops its own
games (save slot 6, emptied first) and writes `test\shots\<name>-results.txt`. `-PlanOnly` checks only the map.

```powershell
.\tools\test-water.ps1
```
Water, lava, torches and particles on other floors of the tower. It starts and stops its own game.

Each script takes `-Port`, so copies of the repository's `tools` and `test\game` in folders of their own can be
tested at the same time. Measure frame rates with one game running only.

With Delver HD:

```powershell
.\tools\make-test-copy.ps1 -Fresh -WithHD
```
```powershell
.\tools\run-test.ps1 -HDDev
```
```powershell
.\tools\test-floors-hd.ps1
```
`-WithHD` puts Delver HD in the copy's `mods` folder too, taken from the built mod in its repository (`-HDDir`, by
default `dist\Workshop\HDDelver` of a `delver-texture-mods` beside this one; never the Workshop's or the real game's), and chooses
Delver HD's filter in the copy's options. `-HDName` is the folder it goes in: the game loads mods in the order of
their folders' names, so the default `HDDelver` loads after `DelverFloors` and `AHDDelver` before it. Without
`-WithHD` any Delver HD in the copy is taken out. `run-test.ps1 -HDDev` turns on Delver HD's dev tools on
`-HDPort` (47842 by default; never 47811, which your own Delver HD may hold).

`tools\build.ps1` only compiles (`-Install` also copies the mod into `test\game`). It compiles with
`javac --release 8` against the game's `delver.jar.original`, as the game runs on its own Java 8.

The settings are listed at the top of `Main.java`, and the dev server's requests at the top of `DevServer.java`.

## The Workshop

`workshop\UPLOAD.md` has the steps. `tools\package-workshop.ps1` makes and checks `dist\Workshop\CustomGame`, and
`tools\upload-workshop.ps1` sends it, with the page's text and pictures from `workshop\`. Both, and the setup in
`setup\`, come from the Delver Multiplayer project.

**The item is public** (3857804938). It was made private on 2026-12-17; on 2026-12-26 Steam answered that anyone can see it, with 8
subscribers.

**A player sets up once for all our mods**, with Harminoff's Mod Loader, a Workshop item of its own: its installer puts
`delver.l4j.ini` and a jar in Delver's folder and leaves `delver.jar` as it is. No launch option is needed. The page and the players'
`README.txt` say how; its id is in `workshop\loader-id.txt`, and nothing is uploaded while that is empty.

**Players set up before that need do nothing.** Their launch options name `setup\CustomGameSetup.jar` in this item, so it stays there
for good and still answers `launch`: without it their Delver does not start. It puts the older loader into `delver.jar` as it always
did, unless the new one is in (`GameFolder.agentIn` finds a loader's jar named in the ini): then it changes nothing and
starts the game. If the ini names a jar that is gone, it says so.

**A player's copy** is the same code with no `DELVERFLOORS_TEST` set:

- no dev server and no test settings; its messages go to `customgame-log.txt` in Delver's folder;
- Delver as it comes is the first choice for a new game until another is begun. The drawing and the path finding are
  made the mod's own only once a custom game is started or gone on with, so a normal game has the game's own;
- only the menu's three save slots can have a custom game. Delver Multiplayer keeps its shared run in slots 20 and 21,
  so those are left alone, but for a new run this PC hosts (see "Co-op");
- Steam achievements are held back while a custom game is played, and the game's own Steam is put back after.

Checked in a copy of the game under a `steamapps` folder, started through the setup's launch line, its menus worked by a
small test-only driver: a normal game (the game's own drawing throughout), a pit made, saved by closing the window and
gone on with, a normal game after it in the same sitting, and Delver HD and Delver Multiplayer switched on beside it.

## Files

| File | What it does |
|---|---|
| `mod/DelverFloors/java/main.txt` | Names the class the loader starts. The compiled classes go beside it. |
| `mod/DelverFloors/src/delverfloors/Main.java` | Starts the test game, puts in the tower, the dungeon or the pit, or takes back a saved level of floors, and moves the player across. |
| `.../Layout.java` | Where each floor is, the one rule for crossing, each floor's band, and the links between floors. |
| `.../Tower.java` | Builds the test tower: the floors and their heights, the holes, the stairwells, the looks and the lights. |
| `.../Layers.java` | Builds the layers test: a stack of thin layers round a well, with galleries, bridges crossing each other and ramps between layers. |
| `.../Weave.java` | Builds the weave test: storeys of a floor and its gallery layer, joined by a stair and a hole, laid as columns of open spaces and cut into the parts. |
| `.../Dungeon.java`, `DungeonTests.java` | Builds a stack of the game's generated floors joined by holes; its map, walker and figures for the tests. |
| `.../Pit.java`, `PitTests.java` | Builds the pit (with the orb's place and the way out); its map, checks and figures for the tests. |
| `.../Escape.java`, `EscapeTests.java` | The pit's escape: the chase while the orb is carried, Steam held back, the mod letting go after the win; its test requests. |
| `.../Settings.java`, `FloorsMenu.java` | What the player can choose, kept and read back; the New game window on Play, and the Custom Game window. |
| `.../PadWindow.java`, `Pad.java` | What all the mod's windows are made from, so that a controller can work them; whether a controller is in use, and its buttons' names. |
| `.../PauseMenu.java` | The game's pause menu with Quit kept last, under other mods' buttons. |
| `.../Maze.java` | Plans and builds the downward maze. |
| `.../Castle.java`, `CastlePlan.java`, `CastleRooms.java`, `CastleSets.java` | The castle: built, planned (from the settings alone), the game's hand-made rooms put in it, and its own rooms furnished. |
| `.../SightLines.java` | Which squares of each floor can be seen from the eye: the only ones drawn. |
| `.../MazeShape.java` | A maze floor square by square: rooms' shapes, kinds of passage, niches, slits. |
| `.../MazeSets.java` | What the maze's rooms and passages are furnished as. |
| `.../MazePieces.java` | The game's own hand-made rooms in the maze. |
| `.../Goal.java`, `Ways.java`, `GoalTests.java` | The orb and the exit door in any style; the ways between floors chasers are led along; the walk that checks both. |
| `.../Loading.java`, `FloorsPaths.java` | The loading screen and its bar; the game's path finding set up quickly. |
| `.../Finishing.java` | The game's own finishing steps for a generated floor, used by the dungeon and the pit. |
| `.../ThingsLights.java` | Other floors' lights that move or change (the orb's glow) lighting their floors as they are drawn. |
| `.../FloorsWater.java`, `ThingsEmitters.java`, `ThingsTileSounds.java`, `WaterTest.java` | Other floors' water and lava, particles and the sound of water and lava; the test's own. |
| `.../FloorsMap.java`, `FloorsMapPage.java` | The map: one floor at a time, its marks, and the corner map of the player's own floor. |
| `.../ThingsDeaths.java` | Which monsters died, where and why, and which gave experience. |
| `.../FloorsProgram.java` | The cut at the slabs in whatever world shader is in place, following changes to its files; hiding the other floors' real copies and drawing them moved. |
| `.../FloorsHook.java` | The two empty pieces of the map in the game's list that hide the other floors before the game draws its pieces and draw them after. |
| `.../Things.java` | Other floors' monsters, items, things in flight and sounds: crossing, their turns, sight across floors. |
| `.../ThingsSeen.java` | Draws the other floors' things in place. |
| `.../ThingsSound.java`, `ThingsSave.java`, `ThingsTest.java`, `ThingsDev.java` | Sound figures; the layout saved beside the game's save; the test's monsters and items; their test requests. |
| `.../DevServer.java` | The test requests. |
| `setup/` | What the launch line of players set up before Harminoff's Mod Loader runs: puts the older code mod loader into `delver.jar` if no loader is in, then starts the game. `setup/loader` must stay the same as Delver HD's. |
| `workshop/` | The Workshop page: its text, pictures, change notes and the steps to upload. |
| `tools/package-workshop.ps1`, `upload-workshop.ps1`, `tools/workshop/` | Make and check the upload folder, and upload it. |
| `tools/*.ps1` | Build, the test copy, start and stop, and the proofs. |

## Co-op

Players can share a level of floors, from Custom Game 0.2.0 with Delver Multiplayer 0.6.0. A new co-op run is a custom
game when the last game its host began from the menu was a Custom Game (`DELVERFLOORS_COOP=0` switches that off); every player
needs both mods. The host's game sends the whole level,
so a joiner doesn't make it; its layout goes just before it, as a message of its own (`FLOORS`), and only to a game whose
greeting says it knows that message: a game that doesn't is sent away with a line saying why. Delver Multiplayer's check
of mods already turns away a joiner without the same Custom Game. `Coop.java` is this mod's side, `Floors.java` the
other's. `tools\coop-pair.ps1` starts the games on one PC (`-Players 3` for three, `-Again join` to start a joiner again,
`-HostOptions save=N` to have the host save and leave, `-Continue` to go on). The rules are Delver Multiplayer's own, for
any number of players: its way out, orb, knock-outs and kept characters, with what a level of floors needs added.
Tried on 2026-12-17, on the 3-floor pit (seed 9) unless said:

- the joiner matched all 87 monsters, 126 items and 279 doors and the like; with three players, both joiners did;
- each player sees the others, name and all, on another floor (Ava on A sees Ben on B below, and he sees her);
- the joiner walked from A to B and the host fell from A to C, each crossing by themselves;
- with the host on A and the joiner on C, a goblin on C hunted and hit the joiner only; with three on three floors, one on
  C hit only the player on C;
- the joiner killed an eye on C with the host on A: 9 experience to the joiner, once, and none to the host;
- **the chase** comes for whoever carries the orb, host or joiner: 6 chasers by the carrier on C, hitting them and not the
  other player on A. With the carrier stood on B and the others on A, 4 of 4 chasers put on C crossed to B in 24 to 28 s,
  with the host, the joiner and (of three) the third player carrying it; they then wait about 20 squares off until the
  carrier comes nearer, as the game moves no monster more than 17 squares from a player on its floor;
- **the way out** waits for everyone not out ("Waiting at the way out for ...") and opens when anyone carries the orb; every
  game reached the ending, with the host carrying, the joiner carrying, and with three (the third carrying);
- **a carrier who runs out of time** puts the orb down where they fell, and **one whose game closes or who leaves** leaves it
  where they stood, taken out of their kept character: with three players, every game saw it lie there and another player
  took it (a joiner out, the host out, and a joiner's game closed, who then joined again without it). There is only ever
  one. A player who is only knocked down keeps it. Delver Multiplayer's branch holds this rule, in the normal dungeon too
  (seen there for the host out and a joiner leaving);
- **a player who is out** watches another player and is back beside the player who got there, with a quarter of their
  health, when a standing player stands on a floor the party has not been on: before the orb is taken, deeper than any a
  standing player has stood on (the host, out on A, came back when Cy stood on C); once it is taken, higher than any since
  (the joiner carrying the orb, out on C, came back when the host stood on B; with three, Ben came back when Cy carried it
  up to B). Otherwise they are back when the party gets out, as Delver Multiplayer has it for the last floor;
- a 3-floor maze (seed 9: 54 monsters, 421 items, 452 doors and the like matched) and a 3-floor dungeon (seed 3: 123 items,
  318 matched) were joined, walked, and the joiner put on the floor below; each game showed the other player where they were;
- the host saved and left with the players on B and C; the run went on with the layout back, the host where they had been
  and the joiner beside them.

What differs from the first trial, made on Delver Multiplayer 0.3.3: once the orb is taken, any standing player going higher brings an out player back, not
only the carrier; and a player already on a higher floor when it is taken means an out player is back only at the end.

Not done: nobody has tried it over Steam, where the level (5 MB for the pit, 37 MB for a 16-floor maze) may take long;
picking things up, doors and reviving across floors, and frame rates, were not tried; a joiner forced down a floor in the dungeon, away from a hole, saw only dark.

## What is not done

**An early release.** As a player has it, it was tried on one PC (see [The Workshop](#the-workshop)). It was not tried
with a real controller, on a Steam Deck, or with the game's own map replaced by another mod.

**Many floors**

- 64 floors is the most run through every proof; 256 was looked at, not proved pair by pair. 16 and more floors
  were not run again after the other work was joined to it.
- Floors beyond the fog (more than about 10 down the tower's holes) are black but still drawn.

**Monsters, items and sound**

- **Paths across floors.** The game's path finding is one flat map and doesn't cross floors. A monster on another
  floor follows by sight only: once it can't see the player, it stops chasing where it last saw them.
- **Only monsters, items, things in flight and sounds take stacked turns.** Doors, traps, triggers and others on
  another floor take their turns the game's way, against the player's real place.
- **Hitting across a split.** The game's sword looks for what it hits where the player really is, so `ThingsReach` strikes
  a swing that met nothing again on the floor above or below, if the way there is open (6 of 6 swings hit across the line,
  0 of 6 before; 0 of 6 at a monster out of reach). Only a blade's blow: a wand's or a bow's shot crosses by itself.
- **Not drawn on other floors:** writing in the world, and anything the game draws outside its drawing of things and
  water. A waterfall into a hole stops at the slab's middle. Particles are not cut at the slabs.
- **Grass** leans by its real place in the map, so another floor's grass can shift by up to two pixels at a crossing.
  The pit's test allows for that.
- **Shadows of things on floors above the player are left out**: a shadow darkens whatever is just under the
  thing, through the slab too.
- **Light across floors.** Walls and floors are lit by their own floor's lights only. The copies made for things
  that move cover the crossings, not a light that would shine across a hole at a monster in the room.
- Proved with 11 things on the tower. In the dungeon only the frame rate, the save and the crossing of the player
  were run with monsters there; nobody has watched a dungeon's monster chase the player down a hole.

**Saving**

- Only the round trip from the dev server's `/save`. Saving from the game's menu, dying, and travelling to
  another level and back weren't tried.
- The tower's lights for things that move aren't saved; they are worked out again when a saved tower is loaded
  (the log shows them back, but no crossing was pictured after a load).

**Delver HD**

- **A crossing is not invisible with Delver HD's look on** (above). It is with F8.
- **Its models.** Its solid monsters and items showed on other floors in the one run above. Its other models
  (torches, pots, flames, smoke) were not looked at on other floors: from its code they are drawn only where they
  really are, and none of its models are cut at the slabs.
- **Its filter** (dust, mist, mirrors, shadows followed through the map) takes a pixel of another floor to be in
  the player's part of the map.
- **Water** on other floors was run once with Delver HD (`test-water.ps1`, its December 17 build): water, lava and falls
  show on every floor. The pit was not run with it.
- **F8** leaves the walls' shader as Delver HD's with the cut; live settings aren't followed while F8 is on.
- Monsters, items, saving and the dungeon were run once each with Delver HD, without its clock held: looked at,
  not proved picture by picture.
- Only 3 floors were run with Delver HD (the tower and one dungeon).

**The pit**

- **The low walls that stop falls hide part of the view down** from the rim on several floors.
- **Some pits have a floor or two whose rooms can't be seen from across the shaft** (seed 47's G).
- The way out of the start's tunnel shows little of the shaft until a few steps on.
- A sword swing sometimes misses a monster right in front of the player on their own floor (see seed 1's fight).
- The stairs are only cut steps: no side walls and no straight flights.
- Some rooms are dark.
- Only 8 floors were run through the full proof. Other sizes had the map checks only.

**The pit's goal and escape**

- **The fight with the boss is one blow from the test server**, not a fight. Whether a player at the level they
  reach the bottom can beat a level 20 boss was not tried; nor were the boss's own tricks (a lich's summons).
- **Chasers are led only from the two floors next to the player's**, along their floors to the ways round the shaft.
  On the player's own floor it is the game's chase, by sight and the game's paths. Those left further off are taken
  out.
- **The proof of following across floors** stands the player still above the crossing, held: a walk up with the
  chasers close behind stalls, as a blow knocks the player back even when they can't be hurt.
- **Dying with the orb** wasn't tried. Dying without it was, from the Custom Game menu.
- **Played by a person** (`play.ps1`): the way out and the win weren't tried there. From the code, the mod makes no
  level of floors in the ending, and a new game from the menu is a new pit.
- The win's last screen (the game's win screen after the ending level) wasn't waited for.

**Custom games**

- In some dungeons (seeds 21 and 23 at 3 floors) the orb is only a few steps from the way out: little escape.
- The menu was worked by the test server, not by a person, and with a gamepad not at all.
- Only the settings in the table above were run. The rest (other sizes, looks and amounts together) were not.
- The loading bar stops at four fifths for up to 1.3 s as the game builds the walls, which can't be done in parts.

**The generated dungeon**

- **Holes only, and no way back up.** The game's stairs are taken out and the ways down are holes. So the escape is
  only from the orb to a door on the same floor.
- The generator's made-up rooms can't be repeated with a seed (`RoomGenerator` keeps dice that can't be reached);
  with `-Rooms 0` they are left out and the floors repeat exactly.
- Fog, darkness and music are the top floor's for the whole stack.
- The hand-made levels (Camp, The Well, Lost City, The Breach, the boss) are not in the stack.
- Whether a player can walk from each landing to the next hole was not proved: the test's walker can't swim, jump
  or climb, and reached only some rims.
- Wandering monsters are not sent, and nothing stops a monster walking into a hole.
- 32 floors is allowed by the setting but was not run.

**Multiplayer.** Tried on one PC only, never over Steam (see "Co-op").

### What Delver HD would have to change

These are changes in the Delver HD repository, not here.

1. **For the crossing to be invisible with its look on**: everything it works out round the eye would have to be
   worked out for each floor in view as if the eye were in that floor's part of the map, and handed to the shader
   before that floor is drawn. For that Delver HD needs to know the floors: for a height, which floor it is in, and
   how far that floor's part of the map lies from the player's (`Layout`'s `bandLow`, `bandHigh`, `shiftX` and
   `shiftY`). A small shared way in would do: a static method Delver Floors offers and Delver HD looks for, and a
   call from Delver Floors before each floor is drawn. Its frame-to-frame smoothing would also need telling that
   the eye's jump at a crossing is no move.
2. **For F8 and live settings with the cut in**: Delver HD's own `main.frag` could carry the band itself (the two
   numbers, wide open by default). Delver Floors leaves alone any world shader whose text has `u_floorsLow` and
   `u_floorsHigh`, so it would then never change Delver HD's text.
3. **For its models on other floors**: a way to draw a floor's models with the view moved, and the cut in its
   models' shaders.

Never copy anything from the game, from Delver's extracted files, or from other mods into this repository.
