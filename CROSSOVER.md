# Crossover mazes: passages over and under each other

A design note (2026-12-19). Its first step is built and proved: one floor with a gallery layer, a weave crossing
and a bridge over a tall room (`Weave.java`, below). In the maze, weave crossings (`Settings.maze` 4) and bridges and
galleries (5) are built and proved, on trial; windows and parts of the map are not done. It asks whether the maze (`Maze`, `Settings.maze` 3) could wind over and
under itself, with bridges across halls, galleries, windows from one passage into another and passages that cross
over others, so a floor is a place to get lost in and not a set of corridors with one stair down. It also covers how
the map could show such a maze.

## What a crossover maze is

- **Weave mazes.** A maze drawn on a flat grid in which a passage may pass under another where they cross. Walter
  Pullen's *Think Labyrinth* calls them 2.5D: more than flat, less than a true 3D maze. The point is that they can
  still be drawn on paper. Jamis Buck (*Mazes for Programmers*, ch. 9 and 10) makes them with the usual algorithms and
  a few rules: a passage goes straight through a crossing, both ways on are open, and no dead end lies over or under
  another passage. Robin Houston's way, which Buck also gives, is the one that fits here. **Scatter the crossings on
  the blank grid first, then grow the maze round them.**
- **3D mazes.** Several levels, joined up and down at many places, not one. This is Pullen's 3D maze, and it is what
  the stack of floors already is, with few joins.
- **What makes a dungeon good to get lost in.** Justin Alexander's *Jaquaying* (now *Xandering*) *the Dungeon*:
  loops, more than one way between levels, joins that skip a level, sub-levels off the main way, and seeing places
  before you can reach them. He also warns that players lose track of how far they have gone up or down. The map has
  to answer that.

Sources: [Mazes for Programmers, weaves](https://www.oreilly.com/library/view/mazes-for-programmers/9781680501315/f_0070.html),
[Buck's weave maze gist](https://gist.github.com/jamis/854218), [Houston's scattered crossings](https://gist.github.com/robinhouston/874649),
[Think Labyrinth glossary](https://astrolog.org/labyrnth/glossary.htm),
[Xandering the Dungeon, techniques](https://thealexandrian.net/wordpress/13103/roleplaying-games/xandering-the-dungeon-part-2-xandering-techniques).

## What the code has now

- A square has one floor and one ceiling, so two places to stand at one spot must lie on two floors' parts of the
  map. The tower's holes prove the trick that solves it. A floor's square may open below its band (a hole) or above
  it (a shaft). Each floor is drawn only within its band, so the column is put together from every floor's slice of
  it, with no seam (proofs 1 and 2).
- **The caverns** (PR 8, `Layout.pieceBands`) go the other way. One 17-square piece of the map is drawn whole between
  heights of its own, and every floor it reaches gives that slot up. That suits a big room, but it is too coarse for
  crossovers: a bridge over a passage is a few squares, not a slot of 17 by 17. The rift with its bridges works
  because the drop under the bridge is deadly and empty. Nothing walks under it.
- **The maze already has the small parts.** Humps and dips, low squeezes, slits through thin walls (windows within a
  floor), wells through two floors, and dead ends opened into loops. What it lacks is a second height to stand at
  within a floor.

## The idea: a gallery layer inside each floor

Give each maze floor a second, sparse part of the map, its **gallery layer** (U), above the floor's own (L). To
`Layout` it is just another floor, so drawing, crossing, things, sound and saving work as they do now. To the
player and the maze's plan, a floor and its gallery layer are one floor.

It fits inside the 4 squares the maze already has from floor to floor, so stairs, wells and caverns keep their
heights. With `g` the floor's walking height:

```
 g+3.3  ---------------- split under the floor above (as now: 0.7 below its walk)
        |  U band       |  U walks at g+1.7, roof up to g+3.2 (MazeShape.TOP, as now)
 g+1.6  ---------------- new split: just above a passage's roof (1.5)
        |  L band       |  passages (roof g+1.5) never reach U; rooms (roof g+2.5) do
 g-0.7  ---------------- split above the floor below (as now)
```

- **Most of U is rock.** Passages stop below the split, so they never touch U and cost nothing more to draw. Only
  rooms poke through: U carries their upper part as open air, the way the tower's holes are carried. That open air
  is where bridges and galleries go.
- **A deck** (bridge, gallery, raised passage) is a U square: floor g+1.7, the deck 0.5 thick (underside g+1.2), the
  split inside it.
- **Going up to U** is a ramp of 1.7 over 6 squares, two cells. That is 0.28 a tread, about the maze's own stair tread
  (0.27), and well under the 0.5 the player climbs. The crossing height goes halfway up, where both parts look the
  same, as on every stairwell now.

Cross-section of a weave crossing (looking along the under passage):

```
              ramp up      deck       ramp down          U: over passage, walks at g+1.7
          ___________/‾‾‾‾‾‾‾‾‾‾‾‾‾‾‾\___________
 L: ________________|  under: roof   |________________   L: under passage, level at g,
                    |  g+1.2 (a low  |                      a low squeeze under the deck
                    |  squeeze)      |                      (headroom 1.2; a doorway is 1.1)
```

The over passage is a hump of 5 cells (2 up, 1 across, 2 down). The under passage stays level and goes through a
squeeze one cell long. Both shapes are already in `MazeShape`.

### Every crossover is one shape: ramp, deck, ramp, over something

| Over what | What the player gets |
|---|---|
| a passage | a **weave crossing**: the maze goes over itself |
| a tall room | a **bridge across a hall**: you see the room and what is in it below you, and it sees you |
| along a room's wall | a **gallery** or balcony, with a stair down inside the room, or a dead end with a cache on it |
| a chasm (`PitCaverns` rift) | a bridge over a deadly drop, as now, but joined to the U layer |
| part of a room | a **split-level room**: a raised half with a crawl space under it (the `DAIS` shape, made real) |

**Windows across heights.** A slit (`MazeShape.SLIT`) in a wall between a deck and a room's air shows the room from
above. One in a passage beside a sunken room shows it from the side. Slits are already squares seen through and not
walked through. Only the heights change.

**Falling off.** A deck over a room or a passage drops you about 1.7 into the place under it. It does no harm, and it
is a one-way way in. That is Alexander's discontinuous join and Dark Souls' shortcut: see a place from the bridge,
drop into it, and find the way back up later.

## How the plan makes it

Following Houston and the maze's own rule of "the big things first, then the maze round them" (`Maze.layRooms`):

1. **Place the crossovers first**, after the rooms and before `carve`. A weave crossing needs a straight run of 5
   free cells one way and 3 across its middle. A bridge needs a tall room with free cells in line with two of its
   sides. A gallery needs a room's wall and one way up.
2. **Each crossover's two ways through are made beforehand and count as places.** "A room counts as one place" today;
   a crossing is *two* places, one over and one under, each joined only to the cells at its own two ends. Growing
   the maze round them keeps Buck's rules for free: straight through, open both ways, no dead end under a deck.
3. **Squares** (`MazeShape`): a second set of heights for U, `deck[i]` and `deckRoof[i]`, beside `lift` and `roof`.
4. **Slicing** (`Maze.finish`): write L's squares as now, with a roof above g+1.6 carried on into U. Write U's squares
   as deck where there is one, open air over every L square whose roof goes past the split, and rock everywhere else.
   One check covers every case: at most one open space per square within each band. Anything that breaks it is a plan
   bug, caught at build time.
5. **Lights.** Each part has its own lights, so a bridge over a lit hall would be dark. Copy every light whose reach
   touches the other layer's open squares into that layer, as the tower's stairwells do by hand.
6. A new `Settings.maze` number (4), keeping 3 for saved games, as CLAUDE.md requires.

## What `Layout` needs

The first three are done (`Layout.withStoreys`, `mayShow`) and proved on storeys of the weave test (below). Caverns
and stairs in the maze come with the maze.

- **`storey[k]`**: which maze floor each layer belongs to, so the map, the bars, `Ways` and the floor names can treat
  L and U as one floor.
- **Cross anywhere between a floor and its own gallery layer.** The maze has links (its stairs and wells), and with
  links a body crosses only inside one. Between L and U it must cross wherever its feet pass the height (ramps,
  falling off a deck), as on the tower. A flag for each pair of floors is enough.
- **Always draw the gallery layer of the player's own floor.** `mayShow` draws other floors only near links. U holds
  the top half of every room on the floor, so it must never be cut to "near links", or room ceilings vanish.
- **Caverns** reach through U as they reach through the floors now. The span check in `layCaverns` already loops over
  floors and compares bands, so U gives up the slot too.
- Stairs between floors now cross twice (L to the U below, then to its L). Falls already do this.

## The map

At present the page shows one floor at a time, cut from the game's own map picture. Its bars are one per floor, and
it takes squares seen only on the player's floor (`FloorsMap.Seen`). With gallery layers, a page per layer would
break every crossing in half, with the over passage on one page and the under passage on another. So:

1. **A page per floor, made of both its layers.** Draw L's part of the game's map picture, then U's deck squares
   over it. The mask of deck squares comes from the plan, which can always be made again from the seed. Draw the
   page from a picture made like the corner map's (`FloorsMap.Corner` already copies from the game's `Pixmap`), not
   straight from its texture.
2. **Draw it the way weave mazes are drawn on paper.** A deck gets a dark edge along both sides, so the passage
   under it visibly stops at the edge and comes out on the far side. That is how a crossing reads on paper, and it
   is why weave mazes count as 2.5D.
3. **The player's own layer goes on top.** On U, decks are drawn solid over L. On L, decks are drawn as their two
   edges only, so the squeeze or hall the player is in shows through. The arrow is filled on L and hollow on U.
4. **Seen means seen at that spot.** A square seen on either layer of the player's floor is put on the map. A bridge
   seen from the hall below it is mapped, and the hall seen from the bridge.
5. **Seen versus been.** Squares seen from afar (through a window, from a bridge, down a well) are drawn faint, and
   squares walked on are drawn full. The player can see on the map that they have seen the orb's room but have not
   found the way in. That is the "seeing places before you can reach them" that makes the maze an adventure, and the
   map is how it is kept.
6. **New marks**: ramp up and ramp down (a chevron, like the stairs marks), and bridge. Weave crossings need no mark;
   the edges show them.
7. The bars stay one per floor. The corner map shows the same picture for the player's own floor.

The design keeps each spot to at most two places to stand per floor (L and U). That limit keeps the map drawable,
just as the 2.5D limit keeps a weave maze drawable on paper. A third layer would need a map that pages by height.

## What to watch

- **Drawing cost.** U is mostly rock and only rooms reach it, but the player's own floor now draws its rooms' upper
  halves as moved copies every frame. Measure with `/fps` on an 8-floor maze before and after.
- **Paths and chasers.** `FloorsPaths`, `Ways` and the escape's chasers have to path across L and U: up ramps, and
  down by falling off decks (one way). The chasers' fixes in PR 8 (round steep ramps and ladders) are the place to
  start.
- **Delver HD.** With HD's look on, a crossing is not invisible (CLAUDE.md). The ramps would add many crossings, so
  check how it looks with HD on.
- **Monsters on decks.** A monster on a bridge over a hall is the best picture this gives, and also the first thing to
  test: aim, line of sight and hits across the deck. Done on the weave test (below).

## What was proved: the weave test (2026-12-19)

`DELVERFLOORS_LEVEL=weave` (`.\tools\run-test.ps1 -Level weave`) builds one floor with its gallery layer, laid by hand
(`Weave.java`): a passage that goes over another on a ramp, deck and ramp, and a bridge across a tall room, reached by
ramps from passages that loop back. To `Layout` they are floors A (the gallery layer) and B (the floor), split at
G + 1.6 and crossed at G + 0.85, with no links, so a body crosses anywhere and every part is drawn. The level is first
laid out as columns of open spaces, then each part takes the one space of each square that reaches into its band; two
in one band stop the build. Every light is in both parts at the same place.

`.\tools\test-weave.ps1`, at 1280 by 720 on Delver's own Java 8, pictures in `test\shots` (`w1-` to `w4-`), figures in
`test\shots\weave-results.txt`. Mean difference of each pixel's colour (0 to 255) and the share of pixels changed by
more than 24, as for the tower.

| Proof | Result |
|---|---|
| The places | Under the crossing, the deck's edge and its low roof over the passage ahead (`w1-under-crossing`, `-near`). Up the ramp to it, and from its top, the deck going on over the passage (`w1-ramp-up-to-crossing`, `w1-on-crossing`). From the tall room's floor, the bridge across it with its edge half a square thick (`w1-bridge-from-under`, `-from-corner`). From the bridge, along it, down off its edge and across the room below (`w1-along-bridge`, `w1-down-off-bridge`, `w1-across-from-bridge`). |
| Crossing standing still | Nine places: both ramps of the crossing up and down, both of the bridge, and the tall room from below the bridge and from its corner. Mean difference 0.001 to 0.012, 0.001% to 0.022% of pixels; the same eye pictured twice without crossing: 0.000 everywhere. The tower gave 0.001 to 0.007. |
| Walking over the crossing | Up from R2, over the deck and down: 2 crossings. B to A at feet 0.471, the frame across differing by 25.0 (48.9%) against 20.3 (40.2%) before; the same walk with crossing off, 26.0 (51.2%) against 22.8 (44.6%), so it is the step up a tread, not the crossing (as on the tower's stairs). A to B on the way down, 12.3 against 13.0. |
| Walking under it | Along the passage under the deck (headroom 1.2): no crossing, on B all the way to x 20. |
| Over the bridge | Up one ramp, across, down the other: 2 crossings, 28.9 against 24.6 going up (the tread again), 19.4 against 19.4 going down. Walking under the bridge in the tall room: no crossing. |
| Off the bridge | Walked off its north edge, fell into the room, crossed A to B at feet 0.317 falling 0.080 a frame: 15.7 (31.2%) across, 15.1 (29.8%) before; with crossing off, 15.7 against 15.2. Landed on B at feet -0.5. |
| Down the ramp | A to B at feet 0.347: 22.0 against 21.3; with crossing off, 21.8 against 21.7. |
| The gallery layer left out | `/other?on=0`: from under the bridge, the bridge and the room's upper half are black; up the ramp, its upper half and the deck are black (`w4-`). What makes them is the gallery layer's part, drawn moved into place. |
| Frame rate | From under the bridge, no cap: 3,707 and 3,692 a second with only the own part, 3,538 and 3,440 with both (0.27 to 0.29 ms a frame; drawing the gallery layer 0.014 ms, 3 pieces). |
| The game's output | No exceptions. |

## What was proved: storeys of it, to the tower's most (2026-12-19)

`.\tools\run-test.ps1 -Level weave -Floors N` stacks N storeys of the weave floor (1 to 128: two parts each, the
tower's 256), each 4 lower than the one above, as the maze's floors are. Every storey has the same plan, and two ways
down to the next:
- **A stair:** 13 steps of 0.286, straight down from a passage off P1 to one off P5 in the storey below.
- **A hole:** at the end of an alcove off P5, onto the end of the same alcove below. Its place swaps between two
  alcoves from storey to storey, so holes never line up.

The level then has what the maze has:
- **Links.** Between a storey's floor and the gallery layer of the storey below, a body crosses only on the stair or
  in the hole.
- **The `Layout` changes above.** Between a storey's own two parts it crosses anywhere (`Layout.withStoreys`:
  `storey[k]`, `anywhere[k]`). The player's own storey is always drawn whole. Another storey is drawn near the links
  of the first pair towards the player that crosses only in links (`mayShow`, passing over pairs that cross
  anywhere). Both are saved beside a level (`ThingsSave`, `storeys`).
- **Lights.** A light that reaches where a body crosses between storeys (the stair's middle, the hole) is put in the
  parts of both storeys (`Weave.shareAtCrossings`): 889 of 8,170 at 128 storeys.

At 128 storeys the level is 816 by 799 squares. It is planned and cut in 130 ms, started in 0.3 s, and uses 177 MB.

`.\tools\test-weave.ps1` runs every proof of the single storey on the top, middle and bottom storeys (0, 64, 127). It
also runs new proofs of the way down from storeys 0 and 64. Figures are in `test\shots\weave-results.txt`; the
pictures are named `w-s<storey>-` and `w-d<storey>-`.

| Proof | Result |
|---|---|
| A storey's own crossings, standing still | Nine places in each storey. Storey 0: 0.001 to 0.012. Storey 64: 0.004 to 0.053. Storey 127: 0.009 to 0.140 (at most 0.26% of pixels). The same eye pictured twice without crossing: 0.000 everywhere. The changes at storey 127 are scattered single pixels and thin lines along texture edges (2,364 of 2,377), with none on the held dagger or across a wall. That is the precision of the numbers that place things, which the tower shows too far from the map's corner (x about 780, heights near -508). |
| A storey's own walks | In all three storeys: over the crossing 2 crossings, under it 0, over the bridge 2, under it 0, off the bridge 1, down the ramp 1. Each frame across a crossing is like the same walk's frame with crossing off (storey 127, up the ramp: 26.0 against 22.0 before, control 26.0 against 22.5). |
| The gallery layer left out | Black where the bridge and ramps' upper halves were, in every storey. |
| Between storeys, standing still | Seven places from storeys 0 and 64: both stair crossings going down and going up, and the hole looking down, up and across. From storey 0: 0.000 to 0.008. From storey 64: 0.006 to 0.052. |
| Down the stair | 2 crossings. From storey 64: 129 to 130 at 22.8 against 22.9 before, then 130 to 131 at 10.2 against 9.8. Crossing off: 22.3 against 21.3, and 9.5 against 9.5. |
| Up the stair | 2 crossings. From storey 65: 24.6 against 20.1, then 20.9 against 16.3. Crossing off: 24.5 against 19.2, and 20.6 against 17.1. Each step up a tread is the larger change, as on the ramps and the tower's stairs. |
| Down the hole | 2 crossings in one fall, 10 frames apart. From storey 64: 36.9 against 37.2, then 15.4 against 18.1. Crossing off: 37.9 against 36.4, then 14.6 against 15.6. The player lands on the storey below. |
| Frame rate, no cap | At 128 storeys, storey 64: 722 to 740 frames a second with only the own part drawn, 533 to 577 with the other parts (0.8 to 0.9 ms of each frame for them). At one storey, measured the same way: about 3,600 and 3,400. The plain tower at 256 floors (816 by 527 squares, 2,938 lights): about 1,050 and 890, with 0.47 ms of each frame spent hiding the other floors' pieces even when they are not drawn. So most of the cost is the size of the whole level, in the tower as in the weave, and the weave at 128 storeys is half as big again. Every run had another copy of the game open on the PC. |
| The game's output | No exceptions. |

Seen in the pictures: from the stair's head down it and from its foot up it, the hole from its alcove and from
below. Every before and after pair of a still crossing is the same picture. The holes' alcoves are dark at their end,
where no light reaches.

The single storey (`-Floors 1`, no links) was proved again after these changes with the same figures as before
(worst still crossing 0.012, every walk's crossings right). So was the tower, which has no
storeys: at 3 floors its worst still crossings were 0.006 (stairwells) and 0.007 (holes), and at 64 floors 0.049 and
0.047, with a fall through all 63 crossings, as before.

## What was proved: monsters and items on it (2026-12-19)

`.\tools\test-weave-things.ps1` starts its own games: one storey, then three. `DELVERFLOORS_THINGS=1` with the weave
puts four skeletons and two items in R1, held still (`ThingsTest.populateWeave`), and each proof puts the ones it needs
where it wants them. Figures are in `test\shots\weave-things-results.txt`; the pictures are named `wt`.

| Proof | Result |
|---|---|
| Seen across the parts | A skeleton and a potion on the bridge (A), seen from the hall under it (B); a skeleton in the hall, seen from the bridge's edge; a skeleton on the crossing's deck, seen up the ramp. Each is drawn in place, and is gone with other parts' things left out (`/seen?on=0`: the picture changes by 0.14 to 0.47). |
| Crossing standing still | A skeleton on the ramp at the crossing height, B to A and back, and a skeleton and a potion in the hall, B to A: the picture changes by 0.004 to 0.008. |
| Falling | A skeleton and a potion off the bridge into the hall: one crossing each (A to B at feet 0.30 and 0.32), landing on the hall's floor. Down the hole from storey 0: two crossings each, landing in the alcove below. |
| Chasing | The player walks ahead while the monster is held, then waits where it can see them. Up the ramp onto the deck and down the far side: 2 crossings. Along the passage under the deck: none. Up onto the bridge and down its far ramp: 2. Down the stair to the next storey (B, C, D) and up it (D, C, B): 2 each. Each time the skeleton comes to within 1.3 of the player, on their part. |
| Sight | A skeleton in the hall sees the player on the bridge's edge at once. One in the passage right under the deck doesn't see the player on the deck, nor one on the deck the player under it, in 5 s. |
| Blows | A skeleton under the bridge or the deck, or on the deck over the player, does them no harm in 5 s, as the game's reach in height (0.6) is less than the 1.7 between them. A skeleton beside the player on the bridge takes 14 to 33 health in 5 s. One on A a step up the ramp hits the player on B, and the player's blow there takes 80 from one on A. |
| The game's output | No exceptions. |

Two faults were found and fixed in `Things.sight`, the sight of a monster on another part:
- **The stair.** Two parts hold its middle steps both, but only there. The line of sight went on into the next part only
  where the two met at the point the line had reached; on the stair it had left the first part one square later,
  where they no longer meet. So a monster at the stair's foot never saw past its own part. It now goes on where they
  met at the last point too.
- **Where to go.** A monster that sees the player only by a way out of its part is shown the player where that way
  leaves it, but only when its own part was closed between them. On the stair its own part is open all along, at
  another height: the player's stacked spot was the top of the next storey's own stair, which the game's path finding
  reached the long way round. It is now shown the way out whenever its own part doesn't hold the player's height there.

And one for every level of floors: the game sees an unseen player within 0.75 along the map, as if it bumped into
them, so a monster right under a deck (or a tower's slab) would see the player standing over it. A monster that can't
see the player across the parts now takes its turn with them stood 0.8 off (`Things.UNSEEN_OFF`).

After these changes the tower's things proofs (`test-things.ps1`) held as before: chases down and up the stairwell, a
monster seeing the player through a hole and not through a slab, sound and saving. So did the pit's escape on seed 1 at
8 floors: 4 of 4 chasers put on the bottom floor climbed to the player, then the win, with no exceptions.

Not tried yet: saving on it (the weave level is never saved), Delver HD, and the map.

## The maze's weave crossings: `Settings.maze` 4 (2026-12-19)

The first kind of crossover in the maze itself, built so that bridges over rooms and galleries can follow on the same
parts and heights.

**Two parts a floor.** Maze floor k is two parts of the map: its upper part (part 2k) and its own (2k + 1), one storey
(`Layout.withStoreys`). The upper parts are laid below the own parts in the map, so the map stays under 375 squares
wide (the game keys some things on x + 375 y). An upper part is a copy of its own part's squares, every light copied
too, with the decks laid in. A 17-square piece that a cavern touches is left out of it: a cavern is drawn whole from
its own part. Inside a storey a body crosses wherever its feet pass 0.933 above the floor's walk (3.5 steps), except
in a cavern's piece, where it stays in the own part whatever its height (`Layout.mayCross`). The stairs and wells join
a floor's own part to the next floor's upper part, so a stair down crosses twice, as on the weave test's storeys.
`Maze.partOf` and `upperOf` turn a floor into its parts.

**One crossing.** A straight run of 7 cells, east or south, across the middle of 3 cells the other way, placed after
the rooms and before the maze is grown (`Maze.layCrossovers`; about one for every 220 cells, at least one a floor). It
keeps off rooms, stairs, the start, other crossings, and the pieces caverns touch. The over-route is 16 squares long:
6 steps of 4/15 up (every standing height a whole number of steps, none near a crossing), a deck of 4 squares at
1.867, and 6 steps down. The under-route passes under the deck's middle 2 squares with a roof 1.367 high. The deck
has a gap open to the high roof on both sides of its middle, so a body walking off it falls into the passage below.
Lamps light the deck and both ramps. Growing the maze treats a crossing as two ways through: over it from landing to
landing, and under it from side to side. Each counts in the maze's distances, so the stairs and the orb are placed
with them. Traps and furniture keep off it.

**The rest.** Every check, plan and request that counted floors as parts now counts storeys:
- the escape's chasers (`Escape`, `Ways`): led between storeys, come on the ground of the player's storey or one or two
  above;
- the map: a page a storey, its upper part's squares drawn over its own, and the corner map the same;
- `/goal`, which also checks that every square the two parts share is the same in both;
- `test-styles.ps1`.

Static models are drawn with the whole storey's band, so a tall prop isn't cut at the split. `/crossovers` lists the
crossings and stairs with their heights; `/mazemap` draws the deck `%`, the ramp steps as digits and the under-route
`,`.

**Proved** with `.\tools\test-crossover.ps1` against `run-test.ps1 -Level maze -Seed 1 -Floors 3 -Settings 'maze=4'`
(5 crossings, 2 stairs, 40 squares of deck, 554 lights copied; results in `test\shots\crossover-results.txt`, pictures
named `x-`):

| Proof | Result |
|---|---|
| Pictures | Up each ramp, on each deck, down through the gap, along the passage under it and close under the deck, down the far ramp; each stair from its head and its foot. All 34 looked at: the steps, the deck as a raised walk, the gap down to the passage, the deck's underside spanning the passage, no wall missing. |
| Crossing standing still | 20 on the ramps (up from the own part, down from the upper part, at both ends of each crossing) and 8 on the stairs: the picture changes by 0.004 to 0.099, no more than the same picture taken again (up to 0.395 where something moves in view: 0.420 after). |
| Walks | Over each crossing: 2 crossings. Under each: none. Off each deck into the gap: 1. Down each ramp from the deck: 1. Down each stair and up it: 2 each. Each with the same walk with crossing off. |
| The map | One page a floor ("Floor 1 of 3"), the decks over the floor's own squares; a crossing reads as on paper, the over-route drawn across the passage under it. |
| `/goal` | The orb got to and walked both ways, the exit a door walked both ways, every open square walked to and back, no item out of reach, and the 10,941 squares the two parts of a floor share all the same. |
| The game's output | No exceptions. |

The same proofs held on two more mazes, each with `-Most` crossings and every stair:

| Maze | Crossings, stairs | Result |
|---|---|---|
| Seed 3, 8 floors | 9 crossings (3 proved), 7 stairs | Every proof held; the worst still crossing 0.231; the 264 squares stairs and wells share the same on both floors, every floor got to. |
| Seed 9, 5 floors, size 5 | 10 crossings (4 proved), 4 stairs | Every proof held; the worst still crossing 0.243; the 146 shared squares the same, every floor got to. |

`test-styles.ps1 -Settings 'maze=4'` passed whole on seed 3 at 8 floors too (16 parts, 7 stairs walked down and up, the
chasers 4 of 4). After the changes, the default maze (3, seed 1, 3 floors) passed `test-styles.ps1` (the chasers 3 of
4, which the test takes), and so did the pit's escape (`test-escape.ps1`, seed 1, 8 floors: 4 of 4 chasers climbed, then
the win).

Two faults were found and fixed, both from the upper part leaving out a cavern's pieces:
- **A crossing's ramp ran into a cavern's piece.** The upper part had no ramp there, and a body on it crossed up and
  fell back 249 times. Crossings now keep out of those pieces, and the crossing rule keeps a body in the own part
  anywhere in one. That costs places: the top floor of seed 1, with two caverns, had none until the check was narrowed
  to the squares that matter (the ramps, the deck and the gap).
- **Stairs and wells from the floor above landed in a cavern's piece** (seed 3 at 8 floors), on rock in the upper part,
  and nothing below floor 4 could be reached. A cavern now keeps off the stairs and wells arriving from the floor above,
  whichever way it reaches (`Maze.layCaverns`). `test-crossover.ps1` now checks the shared squares and that every floor
  is got to.

Not done yet: windows across heights, the map's deck edges and seen versus been, and making 4 or 5 the maze's default.
Bridges over rooms and galleries followed, as `Settings.maze` 5 (below).

## Bridges and galleries: `Settings.maze` 5 (2026-12-19)

Maze 5 is maze 4 with two more kinds of crossing, both in rooms. Every crossing is now one shape (`Maze.Crossover`):
a ramp of 6 steps up, a deck, and a ramp of 6 steps down, running east or south, over something. Its `kind` says
what it is over:

- **A bridge** crosses a room along one of its inner rows, from wall to wall. Its ramps climb in the passages outside,
  and its deck spans the room at 1.867 over the floor. From the bridge the room and what is in it are seen below, and
  the room sees the player. Walking off it drops into the room. It needs a room of 3 cells by 3 or more, not a dais.
- **A gallery** runs along a room's first or last row. Its ramp climbs inside the room, against the wall, to a deck
  along that wall. The room side of the deck is open. It needs a plain, pillared, pool or dais room at least 4 cells
  long. A gallery comes in two kinds:
  - **with a way out**: the deck goes on through the room's end wall to a ramp down outside, into a passage. Its other
    end is the ramp inside the room, so a gallery is a second way between the room and the passage beyond;
  - **with a cache**: the deck ends at the room's wall, a dead end to climb to for what lies on it, gold or one of the
    game's items (the game's secret marker, lifted onto the deck in the upper part).
  The ones with a way out are tried first.

**The rules.** A room with a bridge or a gallery has its roof raised to the top of the floor's band. Under the deck the
room's floor runs on with a roof 1.367 high, so the room can be walked under a bridge and below a gallery. A room has
one crossing at most. Bridges and galleries are laid after the rooms and before the weave crossings. They use dice of
their own (the seed and the floor), and the weave crossings are counted apart from them. Growing the maze treats a
bridge's or gallery's deck as a way through, and a gallery with a cache as a way in that ends. The room's wall beside
a gallery's ramp is never opened (`Maze.barred`), so no door comes out halfway up the ramp. A lamp lights about every
7 squares of deck, and one lights each ramp. Maze 4 is laid as it was: the plans of every floor of an 8-floor maze 4
(seed 3) are the same from the code before and after, and only `/crossovers` says more. Mazes of 3 and before are as
they were, and 3 is still what a new game gets.

**Proved** with `.\tools\test-crossover.ps1`, widened to every kind. A bridge or gallery is pictured up its ramp, on
its deck and looking off its open side, and from the room under it and close under the deck. It is crossed standing
still on each ramp, and walked over (or up to the cache and back), under the deck across the room, off the deck and
down a ramp, each with the same walk with crossing off. A cache must lie on its deck. The runs:

| Maze | Crossings | Result |
|---|---|---|
| Seed 1, 3 floors | 8: 1 bridge, 2 galleries with a way out, 5 weave crossings; all proved, and 2 stairs | Every proof held; the worst still crossing 0.288; the 10,867 squares the two parts of a floor share all the same; every floor got to. |
| Seed 3, 8 floors | 15: 5 bridges, 5 galleries, 5 weave crossings; 2 of each kind proved, and 7 stairs | Every proof held; the worst still crossing 0.575, on a stair (0.815 with nothing done); the 264 squares stairs and wells share the same on both floors; every floor got to. |
| Seed 9, 5 floors, size 5 | 17: 2 of each kind proved, and 4 stairs; then its one gallery with a cache (floor D) alone, with `-Caches` | Every proof held; the worst still crossing 0.351 (0.112 with nothing done). The cache, gold, lies on its deck; walked up to it and back, one crossing each way. |

All the pictures were looked at: the bridges span their halls with the room below, a pillar standing under one; the
galleries read as balconies, the room open beside them; a gallery's ramp climbs inside its room. A gallery with a
cache has no far ramp, so its "ramp down" picture is the end wall close up. `test-styles.ps1 -Settings 'maze=5'` passed whole on seed 3 at 8 floors: every stair walked down and
up, the chasers 3 of 4, saved and started again mid-escape, and the door won.

Three faults were found and fixed:
- **The cache vanished.** The game's finishing steps put the secret's item on the deck's square in the own part. Things
  on crossing squares are cleared there, so it went with them. It is now kept, and lifted onto the deck in the upper part.
- **A floor with a bridge or a gallery had no weave crossing**, because the count of weave crossings took the room's
  crossings in. Seed 9 had none at all. They are now counted apart.
- **Chasers stayed in a gallery's room** on seed 3's bottom floor (1 of 4 climbed). One of the floor's own skeleton
  mages rested beside the room's door, and its body reached 0.2 into the square before the door. The escape's guide
  takes a chaser only to a square nothing stands in, and it counted that square as stood in. It now looks only at a
  square's middle (`Escape.standsIn`), for every kind of level. After that the pit's escape (`test-escape.ps1`, seed 1,
  8 floors) held as before: 4 of 4 chasers climbed, then the save and the win.

Not done yet: bridges over a cavern's drop joined to the upper part, windows across heights, the map's deck edges and
seen versus been, and a default.

## Thin layers: the layers test (2026-12-20)

The weave makes each floor two parts, a passage's floor and a gallery layer over it. That limits a floor to two
heights, and the stairs between floors stay a whole storey tall. Thin layers are a different way to the same end: one
stack of layers, each one passage high and only `PITCH` (1.7) below the one above, every two neighbours crossing
anywhere by height, as the tower's floors do. A way goes up or down a layer wherever it climbs, so a passage can climb a
layer, run on, climb another and come down again, and passages lie over passages over passages, as many deep as the
stack. There are no floors and no storeys: a level's depth is the layer. Each climb is a ramp of 7 steps of 0.243, not a
stair of 4.

`Layers.java` (`DELVERFLOORS_LEVEL=layers`, `DELVERFLOORS_FLOORS` layers, 6 by default, 1 to 64) is a hand-built test
of it, laid as the weave is (columns of open spaces cut into parts, one part a layer, with no links):

- a **well** 10 squares across through every layer, from the bottom layer's floor to above the top one;
- a **gallery** 2 wide round it on every layer, open to the well;
- a **bridge** across the well on every layer but the bottom, east-west on even layers and north-south on odd ones, so
  each crosses over the one below, on a slab 0.5 thick;
- **ramps** of 6 steps down a lane outside the gallery, from each layer to the next, the east lane on even layers and
  the west on odd ones, so the way down goes half round a gallery and down a ramp, half round the next and down the
  other lane;
- lamps on every gallery, in the ramps and over the well, each put in every part whose band it reaches. None casts
  shadows: the game traces shadows along the map only, through solid squares, which differ from layer to layer.

A layer's split from the one below is 1.45 over the lower one's walk (above its passages' roof, under the upper one's
slab); a body crosses at 0.85 over it, halfway down a ramp, between its third and fourth steps.

**Proved** with `.\tools\test-layers.ps1` (pictures named `l-`, figures in `test\shots\layers-results.txt`) and
`.\tools\test-layers-things.ps1` (it starts its own game; `lt-`, `layers-things-results.txt`):

| Layers | Still crossings (every ramp both ways, the well at three heights) | Walks and falls | Frames a second, uncapped: own layer / every layer | Start |
|---|---|---|---|---|
| 6 | 19, the most a picture changed 0.019 (0.030% of pixels) | Down from the top to the bottom and back up, 5 crossings each way; a fall down the well, 5; off a bridge onto the one below, 1 | 3,600 / 2,500 to 2,700 | 12 ms to lay |
| 16 | 39, the most 0.050 (0.079%) | The same, 15 each way; the fall 15 | 2,900 to 3,300 / 1,500 to 1,700 | 7 ms to lay |
| 64 | 135, the most 0.076 (0.125%) | The same, 63 each way (in 11 walks of up to 6 layers); the fall 63 | 1,900 to 2,100 / 830 to 1,030 | 28 ms to lay; the game up 24 s after it was started; 740 MB in all |

Each crossing on a walk changed the picture about as much as the frame before it did, and as the same walk with
crossing off. Two pictures of the same eye with nothing done differ by 0.000; the changes after a crossing are scattered
single pixels, more of them far from the map's corner (as in the tower). Looking down the well from the top
layer, every layer's bridge is drawn, crossing the one below into the dark; with the other layers left out the well is
empty under the top gallery.

Monsters and items (6 layers): seen on the bridge a layer down, on the well's floor from the top layer and on a gallery
two layers down across the well; a monster and an item moved between layers on a ramp with no change to the picture; a
monster and an item falling the whole well (5 crossings) and a monster off the gallery's edge onto the bridge below (1);
chasing the player down a ramp, up a ramp, and along a gallery under another; seeing the player from the well's floor
at its top edge, and not through a gallery's floor or a bridge from right under it; hitting the player beside them and
across the crossing line on a ramp (2 of 7 blows struck from the layer above), but not through a floor or a bridge; and
the player's blow across that line. No exceptions in any run.

What the proofs taught:
- **A monster on the step where a crossing lies crosses back and forth.** Its body spans both steps' squares, the game
  stands it on the higher, and it steps up and down as it moves. Each crossing moves nothing, so nothing shows, but a
  chase up a ramp crossed 3 or 5 times for 1. The same holds for the weave and the maze's ramps.
- **A potion that falls far breaks**, as anywhere in the game (`Potion.hitWorld`, landing faster than 0.2).
- **A walk through many layers takes longer than a dev request may** (120 s): the test walks the way in pieces.

Not done: rooms, a planner that lays a maze in layers, the escape's chasers and the map counting layers, and the light
(the test is dim, and black above the top layer). A level of 64 layers is 816 by 187 squares; the bands keep the
drawing cheap, but every layer's walls in the well are built in each part, so the well's cost grows with the square of
its depth.

## A maze in thin layers: the plan (2026-12-20)

What the layers test proved, made into the maze: `Settings.maze` 6, a new way of laying it, the old ways kept for
games saved with them. This section is the plan and the record of each step; `MAZE-LAYERS.md` is the maze as it stands
now and what is left.

### What it gives

Mazes 4 and 5 are floors of two parts: a floor's passages, and decks over them, a stair a storey tall between floors.
A maze in layers has no floors. Every layer is a maze of its own, a passage high, under the next with only a slab
between, and a way goes up or down a layer wherever a ramp is. So the way to the orb can go down two layers, run on,
climb one, cross over the passage it came along, and drop three; passages lie over passages over passages; and a tall
room is seen into from a gallery two layers up long before it is reached. Depth is the layer the player stands on.

### Sizes

| | |
|---|---|
| Layer pitch | 2.0: a passage 1.5 high (the maze's passages now) and a slab 0.5 |
| Split, crossing | 1.75 over the lower layer's walk (in the slab); a body crosses at 1.125 over it, halfway down a ramp |
| Ramp | 8 steps of 0.25, a run of 3 cells (8 squares); a skeleton walks it, as it does the test's steps of 0.243 |
| Rooms | low (one layer, 1.5), tall (two, 3.5: the maze's rooms now are 2.5), great (three or four, 5.5 or 7.5) |
| Layers | twice `Settings.floors` (a floor of 4 is two layers), so a level is as deep as the player chose: 16 by default |
| A layer | the maze's part now (`17 * size` squares a side, n cells across); every layer a part of `Layout` |

Every layer has the whole of its part, so a level of 16 layers has twice the cells of 8 floors. To keep the walking
the same, a layer is about half maze and half rock (the rock is where tall rooms, caverns and shafts go), and the
monsters and loot a layer gets are half a floor's.

### How things take cells

The plan is a grid of cells on every layer, as now (a cell two squares wide, a square of wall between). What each thing
takes, worked out from the heights above:

- **A passage** takes its cells on its own layer only. Any cell of any layer may have a passage over or under it: the
  slab between is 0.5 everywhere.
- **A ramp** from layer n down to n + 1 takes its 3 cells on both. Its ceiling stays under layer n - 1's slab all the
  way, but under all but its first step there is no room for a passage of layer n + 1 (it would need its roof 0.25 or
  more under the step). Its head is a cell of layer n before the run, its foot a cell of n + 1 after it.
- **A tall room** takes its cells on every layer it spans. It is entered at its floor, from its bottom layer's
  passages, and may be entered higher up by a **gallery**: a ledge a cell wide along one or more walls, on an inner
  layer, joined to that layer's passages (the test's galleries, and maze 5's). A great room may have a **bridge**
  across it on an inner layer.
- **A shaft** is a hole through one or more layers' floors, into a tall room or a passage below: a way down that
  can't be climbed, and a way to see down. Nested shafts, each a ring bigger than the one below, as the wells now.
- **Our caverns** (`PitCaverns`: a rift, a sinkhole, a vault) and **the game's own rooms** (`MazePieces`, 17 squares
  a side) are tall rooms: two or three layers, their heights clamped into that span as the maze clamps them to a
  floor's band now.

### The plan, in order

All of it from the settings alone (rule 1 of the maze: `Ways`, `/mazemap`, `/goal` and a loaded save make it again).

1. **The start** on the top layer at the west edge, a tall room down into layer 1. **The orb's room** a great room
   on the bottom three layers, as far from the start across the map as fits, with a gallery round it on the middle
   one, so it is seen from above before its floor is reached.
2. **Shafts**: one or two nests of shafts down through three or four layers, each into a tall room.
3. **Tall rooms, caverns and the game's rooms**, by area and `Settings.chambers`, spread over the layers; the
   furnished rooms (`MazeSets`) are tall, with a gallery on half of them.
4. **Ramps**: between each two layers so many, by area (2 to 4 at size 4), spread out, none of a pair near another of
   the same pair, each run in rock on both layers with its head and foot free.
5. **The maze**: one growing tree over the cells of all layers at once, from the start, a ramp counting as a passage
   joining its head and foot and a tall room as one place joining every layer it is entered from; going on from the
   newest or from any, as `Settings.tangle` says.
6. **Dead ends**, as maze 3: some opened onto a neighbour a long walk away (now also on another layer, by a ramp the
   tree didn't take), many filled in, the rest closets.
7. **Holes**: a few cells' floors dropped into the passage below, where that is a long walk round: one-way shortcuts.
8. **Judge it**: the way from the start to the orb, by walking distance. It must reach the bottom, climb at least a
   few times (a layer or more each), and be neither too short nor too long for the depth. Of a few plans tried, keep the
   one that judges best, as the stairs' heads are chosen now. This is where "down two, along, up one, down three" is
   made sure of, rather than hoped for.
9. **The squares**, layer by layer (`MazeShape` as now, each layer a `Floor`).

### Building it

- **Columns of open spaces, cut into parts**, as `Weave` and `Layers` are built (and that code shared, not copied): a
  passage is a space on its layer, a ramp a space reaching two bands, a tall room one space reaching its layers'.
  Each part takes, square by square, the one space reaching its band. `Layout` has a part a layer, no links, every two
  neighbours crossing anywhere, as the tower; there are no storeys.
- **The look**: a theme to every three or four layers (the game's themes, `Settings.templates`), so going down still
  changes the look, and a ramp between two themes painted half and half.
- **Light**: a lamp goes in its own layer's part, casting shadows as now. Only where its space reaches another part (a
  tall room, a ramp, a shaft) does a copy go in that part, casting none. The test put a lamp in every part within 1.25
  of its band, so a gallery's lamps also lit, faintly, the layers above and below through the slab: the maze must not.

### What else changes

- **The chasers.** `Escape` and `Ways` take the way from a chaser's floor to the player's as running through the
  floors between, in order, one way between each two. In layers the way can climb and then drop. `Ways` will answer
  instead "from this layer and place, which way on (a ramp, a tall room's gallery) is next towards the player, and
  where its end is", from a route over the plan's cells; maze 3 to 5, the pit and the dungeon answer it as now. Chasers
  are put in and led by walking distance along that route, not by how many floors apart.
- **The goal**: the orb on the bottom layer, the door by the start, `/goal` walking the route (`Goal` counts layers as
  it counts storeys now).
- **The map**: a page a layer, the player's own first. On it the layer above and the one below are drawn faint under
  its own, so passages over and under show; ramps are marked with an arrow and the layer they lead to, shafts and holes
  as now; a gauge down the side shows the layers and which have been seen. The corner map is the player's layer.
- **Sound**: a monster a layer up is 2 off, so it is heard as close as it is. Whether that is too loud across a slab
  is for playing to say.
- **Cost**: the drawing is cheap (64 layers, 830 frames a second); what to measure is the turns of every layer's
  monsters near the player, all within 17 squares along the map. Tall spaces' walls are built in every part they
  reach.

### Steps, and how each is proved

1. **The plan** alone (`MazeLayers`, beside `Maze`): `/mazemap` draws every layer with its ramps, rooms and shafts, and
   checks every cell meant to be reached is, on many seeds; nothing built yet.
2. **Built, no monsters**: every kind of ramp, gallery, bridge and shaft crossed standing still and walked, against
   the same walks with crossing off (`test-crossover.ps1` taught the new kinds); the route walked start to orb to exit
   (`/goal`); start-up time and frame rate at 16 and 32 layers.
3. **The goal and the chasers**: the `Ways` change, proved first on mazes 3 to 5, the pit and the dungeon as they are
   (`test-escape.ps1`, `test-styles.ps1`), then on layers: chasers along a route that climbs and drops.
4. **The map**: pages, the faint layers, the marks.
5. **Monsters and loot**, lit and furnished: `test-styles.ps1 -Settings 'maze=6'` whole, saved and started again.
6. **Played**: on trial in the Custom Game, not yet the default.

### Step 1 done: the plan alone (2026-12-20)

`MazeLayers` makes the plan from the settings (seed, floors, size, tangle, chambers, wells; twice as many layers as
floors) with nothing of the game's, so it is swept outside the game (`java -cp mod\DelverFloors\java;<delver.jar.original>
delverfloors.MazeLayers sweep FROM TO LAYERS SIZE [TANGLE CHAMBERS WELLS]`, or `map SEED LAYERS SIZE` for every layer in
letters), and in a running game by `/mazelayers` (answered anywhere; nothing is built yet, so `/mazemap` is left to the
built maze). The last plan made is kept, as the level, the chasers and the map will each ask for it.

What changed from the order above, each found by a sweep:

- **The way is laid first, as a spine.** One tree grown from the start over every layer took ramps as they came, and
  the way to the orb climbed 0 or 1 times in 16 layers: the tree reaches each layer by the nearest ramp down. Now a
  profile of depths is drawn first (down one or two, now and then up one or two, about a fifth of the layers' count of
  climbs, spread down the depth, never two climbs without two descents between, so the way doesn't bob between two
  layers), and on each layer a winding passage is cut through rock from where the way came on to a far ramp of the
  profile. It may cross a room's floor, never a passage or room it has been through: coming back to one lets the way
  skip the climbs between. Where it is stuck (the pair's ramps used by earlier visits), it lays a fresh ramp where it
  fits. The tree then grows off it.
- **Nothing may skip a climb.** A ramp left over, a dead end opened onto a neighbour, a hole: each is kept only if the
  way from the start to the orb keeps its number of climbs and at least 85% of its length. A well's lower rooms are come
  into only by falling (their doors lead out): a passage beside the bottom of a well joined it from the side, and the
  fall closed a loop that skipped four climbs.
- **Rooms the tree never reaches are rock again** (0 to 2 a plan), rather than walled-in rooms.
- **Dead ends** open onto a neighbour more than a layer's width away by walking from the start, worked out again every
  ten opened (10 to 17 ways round on 16 layers). A walk from each dead end was most of the time.
- **Blocks of rock** (2 to 4 cells a side, a third of each layer's free cells) are laid after the spine, so a layer is
  part maze, part rock: about a quarter passages, a third rooms (tall rooms take their cells on every layer they reach).

The figures, from the sweeps (seeds 1 to 12 unless said; ms is a whole plan, all its tries):

| Floors (layers) | Size | Planned | Climbs on the way | Its length (cells) | ms |
|---|---|---|---|---|---|
| 1 (2) | 3, 4, 5 | 36 of 36 | 0 (0 to 2 at size 5) | 34 to 79 | 9 to 16 |
| 2 (4) | 3, 5 | 24 of 24 | 0 to 3 | 62 to 218 | 9 to 24 |
| 4 (8) | 3, 5 | 24 of 24 | 1 to 3 | 124 to 314 | 19 to 71 |
| 8 (16), the default | 4 | 200 of 200 (seeds 1 to 200) | 3 to 8, mean 5.1 | 371 to 575 | 123 |
| 16 (32) | 3 | 100 of 100 (seeds 2000 to 2099) | 3 to 10 | 459 to 783 | 63 |
| 16 (32) | 5 | 50 of 50 (seeds 1000 to 1049) | 6 to 11 | 863 to 1,165 | 771 |

Every plan of every sweep reaches every passage cell and every room it keeps from the start. Every setting of tangle,
chambers and wells (0 and 2) plans on all 12 seeds at 8 floors. The maps were looked at layer by layer (seeds 1 and 9):
passages winding between rooms and rock, galleries along tall rooms, ramps three cells long going down (`vvv`) and
coming in (`^^^`), a well's holes, the orb's room on the bottom layer.

Still to judge in the built maze: whether rooms a third of a layer are too many, and whether a way about 30 cells a
layer is long enough.

### Step 2 done: built, no monsters (2026-12-20)

`Settings.maze` 6 (on trial, not in the menu) builds the plan (`MazeLayersBuild`): a part a layer, placed as the maze's
floors are, no links and no storeys, every two neighbours crossing anywhere, at 0.8 above the lower walk (`SPLIT_OVER`
went from 1.75 to 1.8: a ramp's step stood exactly at the cut). The squares are columns of open spaces, as in the
layers test, each part taking the one space that reaches its band: passages and the walls between joined cells, rooms
from their floor to a passage's height over their top layer, a gallery's ledge and a bridge cut across a room a layer
up, ramps of 8 steps of a quarter, wells holed into the room below (each hole two squares narrower than the one
above, so all are seen from the top), the plan's holes 2 by 2 into the passage below. A square's looks come from its
space alone (floor in the look of the layer it is on, roof in the look of the layer it is under, a theme to each two
layers), so a square two parts share is the same in both. Our caverns' and the game's rooms' slots are plain tall rooms
for now. Lights are the game's torches, put in by its own markers (ramps' ends and middles, rooms' corners, galleries'
ends, passages 7.5 apart); a torch whose reach takes in squares another part shares is copied into that part, and
neither casts shadows, so those squares are lit alike from both. The orb, its boss and the door are put in as in the maze.

What changed in the plan, each found by the built maze or `/goal`:

- **A gallery runs along one wall**, in a room at least 4 cells across it and 3 along it, with a stair inside the room
  from its end down to the floor (2 squares wide, a step a square along the next column in); a bridge, where there is one,
  meets it. The plan had a gallery's layer reached from the room's floor with no way up.
- **Holes are only at dead ends**, so nothing walks across one.
- **A ramp is never laid over another's head or foot.** A ramp's ends stay rock until the ramp is opened, so a later
  ramp's run went through one, and the first ramp then led into the second's steps with no way on.
- **Every place got to leads back to the start.** A well's lower rooms are taken with its top, and a passage grown from
  its bottom room joined the rest only by the fall (seed 9: a room and 24 squares off it, got to, never left). Now, where
  a place has no way back, a wall to a neighbour that has one is opened, or a passage dug through rock to the nearest,
  if the way to the orb keeps its climbs; otherwise the place is cut off (its rooms rock again, the ramps and holes into
  it shut), and a plan whose orb that cuts off is not kept. 45 of 100 plans needed it at 8 floors (1 to 3 walls or
  passages), 66 cut something off (up to 378 cells, a well's lower rooms with what grew from them).

The plan's figures after (seeds 1 to 100 at 8 floors, 1 to 30 otherwise): 100 of 100 at 8 floors, climbs 4 to 7 (mean
5.1), the way 366 to 544 cells, 84 ms a plan; 32 layers at size 4, 30 of 30, climbs 6 to 12 (mean 8.7), 193 ms; at size 3,
3 to 8; every setting of tangle, chambers and wells tried plans on all seeds.

Proved by `tools\test-maze-layers.ps1` (for a game started with `run-test.ps1 -Level maze -Settings 'maze=6'`), which
finds its places in the plan (`/mazelayers?places=1`):

| | 16 layers (seed 9) | 32 layers (seed 9) |
|---|---|---|
| Planned, built, set going | 192, 117, 70 ms | 242, 183, 119 ms |
| The level, memory | 272 by 272 squares, 133 MB | 272 by 544 squares, 144 MB |
| Torches, shared with another part | 531, 356 | 1,063, 737 |
| `/goal` | every check | every check |
| Crossings standing still: ramps up and down, galleries, a well | 13, worst 0.217 | 19, worst 0.235 |
| Walks down and up ramps and galleries' stairs, one crossing each | 16 of 16 | 24 of 24 |
| Falls down wells and holes, landing on the layer below | 5 of 5 | 7 of 7 |
| Frames a second, every layer drawn | 940 to 1,050 (2,300 over a gallery's room) | 720 to 1,300 |
| Frames a second, the player's layer only | 2,470 to 2,820 | 1,600 to 1,860 |

- **Standing still**, a crossing changes the picture by at most 0.09 but in the orb's room, where 0.217 and 0.235 are
  the orb's glow on the floor: a light that moves lights only the player's own layer's squares (as in the tower).
- **Walking and falling**, the picture changes across the crossing frame as much as across the frame before (a ramp
  down 7.9 to 13.2 and 7.9 to 13.8; stepping up a little more, as every step up does), and as much as the same walk with
  crossing off.
- **`/goal`** on seeds 1, 3 and 9 at 16 layers and 9 at 32: the orb and the door walked to and back, every square walked
  both ways but a well's lower rooms (96 and 112 squares, fallen into and left by falling on), nothing got to without a
  way out, the squares two layers share (9,734 to 21,136) the same in both. A square is shared where both parts have it
  open and their spaces meet; a passage over another is not.
- **Saved and started again** (seed 3): the same orb, door and walk.

Not done: monsters and loot (step 5), the chasers (`Ways` has no answer for a maze in layers yet, step 3), the map
(a page a layer, nothing more, step 4), our caverns and the game's rooms, the menu. Seen in the pictures: the wall over a
passage's mouth into a tall room is in the passage's stone, and the wells, lit only at their rooms' corners, are dark.

### Step 3 done: the chasers (2026-12-20)

With the orb carried, the undead follow the player through the layers. `Ways` answers for a maze in layers
(`Ways.OfLayers`) from a walk over the plan's cells from the player's: along passages, ramps (head to foot, both ways)
and rooms (any place to come in by to any other, a gallery's to its floor's by the stair), never down a well or a
hole, which nothing could come back up. A chaser's way on is the first ramp or gallery stair on that walk from its own
cell, and its squares on a layer are the steps whose space reaches that layer's band, as built. Maze 3 to 5, the pit
and the dungeon answer as before.

What else changed, each found by a chase that went wrong:

- **Apart by the walk, not by the layer.** Two places on one layer need not join on it: the walk between them can go
  down two layers and up again. A chaser on the player's layer is still led while the walk to the player leaves it
  (`Ways.apart` with places), and one whose way is not known is never taken for being on the player's floor.
- **Led on the player's own layer when far off.** A way on can come down onto the player's layer 50 squares from them,
  and the game moves no monster more than 17 squares from the player. Such a chaser is led over the layer by a flood
  from the player's square, and given its turn as another layer's are (`Escape.toPlayer`, `Ways.leadsOnFloor`).
- **Six layers' reach** (`Ways.lead`): a chaser further off is taken out, as one more than two floors off is in the
  pit; a way on may go down a few layers before it climbs.
- **A room's inner cells** are as far as the place it was come into by: a chaser stood inside a room had no way on.
- **Fliers kept low.** The game's animated skull flies 1.1 over the floor, past the crossing height of a thin layer, and
  crossed up into the layer above standing still. In a level of thin layers with no storeys (this maze, the layers test)
  a flier is kept a quarter below its layer's crossing height (`Things.keepLow`).
- **The game's halo colours** (not the layers' own): the game keeps an empty list for every colour of halo it ever drew
  until the next level, and the escape's beams fade through colours. Drawing other floors' things went through the
  list for each floor: with the orb carried three minutes, 2.4 ms a frame and 258 frames a second at 16 layers, against
  856 now that the empty lists are dropped each frame (`ThingsSeen`). The pit and the classic maze had it too.

Proved with `test-maze-layers.ps1 -Parts chase` (seed 9): chasers put on another layer at most 12 cells of the plan's
walk from the player held at a ramp's end (24 for two layers off), which must reach the player's layer within 7 squares
of them in 60 s (120 s). `/chase?put=...&near=N` puts them, `/chase?wayat=F,x,y` says what way a place leads to.

| | 16 layers | 32 layers |
|---|---|---|
| A layer below, climbing to the player | 6 of 6 | 6 of 6 |
| A layer above, coming down | 5 of 6 | 5 of 6 |
| Two layers below | 1 of 2 (2 with no ground near enough) | 5 of 5 |
| The escape's own undead come round the player | 3 in 10 s, none on a ramp, a hole or in sight | the same |

The whole proof at 16 layers on the final code (`test-maze-layers.ps1`, every part, 16 minutes) passed, the frame rate
taken after the chase with the orb carried: 750 to 850 frames a second with every layer drawn (1,570 to 1,640 over a
gallery's room), 1,640 to 2,070 the player's layer only.

The misses at 16 layers were animated skulls (before fliers were kept low, one crossed up; after, two still stopped
short, 4 and 12 squares off); at 32 one skeleton mage stopped 11 squares off on the player's layer. Fliers are the
weakest part of the chase. Not done: the map (step 4), monsters and loot (step 5); a chaser follows only by the plan,
so a monster of step 5 that wanders onto a layer it cannot walk back from is the game's to handle.

### Step 4 done: the map (2026-12-20)

The map of a maze in layers is a page a layer, the player's own first, as in every level of floors; the side's bars are
the gauge, one a layer, darker for those been to, the player's arrow and the orb's mark beside theirs. What is new:

- **The layers above and below, faint** under the one shown (`FloorsMapPage.faint`), so a passage over or under shows
  where it crosses this layer's, and a page says where it leads before it is turned. A line under the page says so.
- **The ways' ends marked**: a ramp's or a gallery stair's top with "Way down", its foot with "Way up", holes and
  wells with the hole's mark, their squares dotted as falls (`Ways.layerMarks`, `dropSquares`); each once seen.
- **A tall space seen is seen on every layer it reaches.** The game puts on its map only what the player sees in their
  own part; a room, a well or a ramp is one space cut into a part on each layer it reaches, so a square seen on one is
  put on each where the same floor and ceiling stand at that place (`FloorsMap.Seen.shareSeen`). Walking down the first
  ramp put 12 squares on the layer above that were seen from below.
- `Layout.thin()` says a level is of thin layers: the layers test, and a maze of `Settings.maze` 6 or more (from its
  saved settings, so a loaded one is too).

Proved with `test-maze-layers.ps1 -Parts map` (seed 9, 16 layers): down the first ramp, the map opens on the layer
below with a page a layer, the ramp's foot marked up there and its head down on the layer above, squares shared, the
arrow keys turning to the layer above, the corner map the player's layer; pictures looked at. Maze 5's map
(`test-crossover.ps1`) is as it was.

Not done: seen from afar against walked (the plan's point 5) and the ramps' marks saying which layer (they always lead
to the next).

### Step 5 done: monsters and loot, lit and furnished (2026-12-20)

Each layer is finished as the maze finishes a floor (`MazeLayersBuild.finish`): its squares in a level of their own,
pasted into its theme's, which makes the game's surprises, prefabs, decoration and the markers' things; then traps. A
thing stays only where it stands on its own layer's floor (`owns`), and a solid one only where it blocks no passage or
way on (`roomy`). The markers are the maze's, a layer at a time: torches, the boss by the orb, a secret at the furthest
dead end, loot, monsters and piles by walking distance from the start, none by a ramp's end or the start.

**The game's rooms** go in the PIECE slots, two layers high (`piece`): of the theme's rooms of the kind and turn with
the fewest extra ways in, the first not yet used whose ways in join on foot both ways once fitted to the band
(`joins`, as a monster walks: no jump, no ladder, their solid things in the way). Two or three a maze are refused so.
Their pits and pools are clamped into the band, as in the maze, and then made walkable again: squares the clamp
lifted are stepped up from their neighbours (`shallow`), and any step a body can't climb is raised under it if the roof
allows (`stepped`). One hall's way in had 0.57 of its own. A door is cut in each side used, and the way in to its
first open square. Its squares, things and markers are kept a layer at a time (`keep`, `pieceTile[k]`): two rooms on
other layers over the same squares once made one's pool plain floor.

**Our caverns** go in the CAVERN slots, three layers high (`cavern`): a sinkhole come into at its rim on its top layer
by three sides, its floor and pool on its bottom one, or a vault come into on its floor by two sides next to each
other, its dome over all three (`PitCaverns.make` at the slot's band, roofs' slopes copied too: `Tile.copy` drops them).
The plan comes into them only where they are entered (`MazeLayers.Room.entered`, `passCost`), and the way still climbs
(mean 5 climbs over 100 plans, at least 2).

**The rooms furnished** as the maze's are (`MazeSets`): each plain room gets a set by its layer's theme (a library,
a barracks, a nest, a cistern, a temple...), none twice on a floor while others suit, with the set's own floor and walls,
every layer of a tall room walled alike. `MazeSets` reaches its grid through hooks, and `MazeLayersBuild.Sets` gives
them from the layer's spaces (rock, passage, room, the way in beside a room, kept-clear squares as ways in); mazes 3 to
5 are built exactly as before (a 4-floor maze 3 on seed 1: the same rooms, props, monsters and lights).

What else changed, each found by a walk or a chase that went wrong:

- **A well's holes strictly smaller going down** (9, 7, 5, 3): a well four deep had two holes of 7, and the room between
  them was got to by nothing, not even a fall.
- **A flier climbs a ramp.** Kept under its layer's crossing height everywhere (step 3), a skull could never cross up;
  over a ramp's upper steps it now rises with the ground (`Things.keepLow`).
- **The test shuts the level-up window.** The escape's beams kill monsters near the player for them; a level up then
  held the game still, and every chaser after it stood where it was put.

Proved on seeds 1, 9 and 3 at 16 layers:

| | seed 1 | seed 9 | seed 3 |
|---|---|---|---|
| Our caverns | 4 (2 sinkholes, 2 vaults) | 2 | 4 |
| Set pieces in the rooms | 586 | 544 | 551 |
| Monsters, items | 112, 395 | 115, 494 | 113, 355 |
| Built in | 0.8 s | 1.0 s | 0.9 s |
| `/goal` | orb and exit walked both ways; every square walked both ways but in the game's rooms and wells; nothing stuck; every item in reach | the same | the same |

`test-styles.ps1 -Level maze -Seed 9 -Floors 8 -Settings 'maze=6'` whole passed: every layer walked to and back, the
map a page a layer, the boss, the door refusing without the orb, the orb, the undead, a save mid-escape and the game
started again with the orb carried and the chase going on, and the door winning. The layers test's monsters
(`test-layers-things.ps1`) pass as before.

Pictures looked at: a sinkhole from its rim and floor, a vault (its ramp, lake, crystal and dome), one of the game's
pool rooms, and eight furnished rooms (a study, a chapel, a jail, a temple, a crystal cave, a shrine, a mine, a mess).

The chase (`test-maze-layers.ps1 -Parts chase`, seed 1, run alone): a layer below 6 of 6, two below 4 of 5, the
undead come; a layer above 4 of 6, one short (a skull hovering 4.3 squares off on the layer above, a mage that came down
and stood 10 off to cast). Before fliers rose over ramps, all four skulls put below the player stopped short.

Frame rates (seed 1, with its monsters, after the rooms were furnished): 275 to 560 frames a second with every layer
drawn, 800 to 1,270 the player's layer only, against 750 to 850 and 1,640 to 2,070 in step 3 with no monsters. The
other layers' things are the most of it; still far above 60.

Weak: fliers coming down to the player; the frame rate with every layer drawn, which the other layers' things more than
halved. Not done: the squares of the game's rooms that `/goal` doesn't walk to (49 to 82 a maze) are counted
apart and not looked into; seen from afar against walked on the map; played (step 6).

### More to see and fight (2026-12-20)

Played, the maze was sparse: mostly walking through bare passages. Each layer had half a classic floor's monsters and
loot (5 monsters at size 4), the passages none of the classic maze's clutter, niches or hung things, as `MazeShape` and
`MazeSets.furnish` make them only for a maze of floors. Now (`MazeLayersBuild.cutNiches`, `markers`; `MazeSets.dress`,
which mazes 3 to 5 never call):

- **Monsters** from `nn / 36` a layer at the top to three quarters again at the bottom (12 to 21 at size 4), often two
  together in a room; **loot** from `nn / 70` to half as much again; the furthest dead ends the secret and loot, most of
  the rest a pile.
- **Niches** cut into the rock beside plain passages, about one in 30 passage squares, none within 5 of another, only
  where the square and the three round it but the passage are rock in the layer's band (so a niche is in no other part)
  and in none of the game's rooms; each with a prop of the theme or, one in five, loot and a small lamp.
- **Clutter** along the passages' walls, one square in 12, and chains or crystals hung where three passages meet.

The plan is not changed, so the way, the chasers' ways and a saved maze's plan are as they were. Seed 9 at 16 layers:
294 monsters (115), 1,382 items (501), 365 niches, built in 1.2 s. `/goal`, the walks and the falls pass. The chase and
the frame rate, each against the code before on the same seed and PC, are in `MAZE-LAYERS.md` ("Weak"): the frame rate a
third lower, the chase two layers down 1 of 5 against 3 of 5.

The frame rate was won back by drawing other layers' small things only near the eye in a level of thin layers
(`ThingsSeen.FAR_HEIGHT_THIN` 4.5 and `REACH_THIN` 22 squares; props built into the map's pieces too): with every layer
drawn, 242 to 244 frames a second at the start against 134 without it and 208 to 210 before the maze was filled, the
same pictures at the openings, and the layers test's and the tower's monster proofs passing.

## A way to build it

1. **Prove it on the tower** (hand-built, like the first proof): done, above.
2. **The `Layout` changes** above, with the tower's proofs run again at 3 and 64 floors: done, above, proved on
   storeys of the weave up to 128 (256 parts).
3. **The maze, `Settings.maze` 4**: weave crossings first (the simplest): done, above. Then bridges over halls and
   galleries (`Settings.maze` 5): done, above. Then windows across heights.
4. **The map**: a page per floor with both layers (done, above), decks with edges, seen versus been.
5. **Play it**: loops across heights, drops that are shortcuts, the orb's room seen from a bridge long before it is
   reached.
6. **Thin layers** in place of floors of two parts (above): the test level is proved to 64 layers, with monsters. A
   maze in layers, `Settings.maze` 6: planned, built, chased, mapped, and with monsters, loot, the game's rooms, our
   caverns and furnished rooms (steps 1 to 5 above). Next, played (step 6).
