# The castle

A style of Custom Game, **The Castle** (`Settings.CASTLE`, `DELVERFLOORS_LEVEL=castle`), as it stands on 2026-12-22: a
keep gone into at its gate, on the ground, and gone up, packed with rooms that share their walls and open straight into each
other. There are no passages. The idea came from *Claustrophobia: The Downward Struggle*. This is the one place to
start from: what it is, how to run it, the code, what is proved and what is weak.

## What it is

- **Storeys with a use.** Each floor is a storey of the castle, and its rooms are the ones that storey would have, up
  from the gate: the Gatehouse, the Storerooms, the Garrison, the Baths (the sewer's looks), the Prison, the Great Hall, the
  Chapel (the ruins' looks, with its tombs), the Lord's Chambers. With 4 floors it is the Gatehouse, the Garrison, the Great Hall
  and the Lord's Chambers. With fewer than 8 floors some are left out, always keeping the last (and the first, from 2 floors); with more,
  some last two floors (`CastlePlan.STOREYS`, `storeyOf`). The map names the storey at the top of its page.
- **Rooms in suites.** A kitchen has its pantry beside it, a lord's bedchamber its wardrobe and privy, a guardroom its
  cells. A room that only serves another has one door and is never on the way anywhere.
- **Walls one square thick**, each face with the picture of the room it faces, so a panelled study and a stone
  guardroom can share one.
- **The game's own hand-made rooms**, about three quarters of every floor: colonnades, flooded crossings, cells, a beer hall,
  whatever the storey's theme has. Each is 17 squares a side with a ring of wall round it and its ways in at the middle of
  its sides, so in the castle that ring *is* the wall it shares with its neighbours, with one of the castle's doors where a
  way in was. They bring their own shapes, heights, water, props, lights and monsters.
- **Towers at the corners.** A stair winds up inside one of them from each floor to the next, round a solid middle, never
  in the tower the last one came up, so every floor has to be crossed.
- **A landing at each stair**: a room as big as one of the game's, bent round the stair's tower, with a row of pillars down
  the middle of each arm and tables or goods between them.
- **Halls two floors high**: a hole in the upper floor with a gallery round it, looked down into (and jumped into) from
  above.
- **Doorways**: open, arched (two squares wide), with a door, or hidden: a door that looks like the wall, with the game's
  secret marker behind it. Behind one is a closet with something to find.
- The goal is the other styles', the other way up: the orb and its boss at the top, in the lord's hall (`lordhall`: carpeted, raised, a
  seat against a wall), the door by the start on the lowest floor, and the undead after the player while they carry it down. New ones
  come on the player's floor or the two below, ahead of them (`Ways.OfCastle.chaserFloor`), and those left above come down after them.
  With tall halls, the lord's floor has a gallery over the one below, which can be jumped from.

| | |
|---|---|
| Floors | 1 to 16, 8 by default |
| Floor size (`size`) | 3, 4 (default) or 5 pieces of 17 squares a side: about 11, 21 or 30 rooms a floor (3 by 3, 4 by 4 or 5 by 5 places) |
| Great rooms (`chambers`) | how many of a floor's places have one of the game's rooms, leaving out the stairs' landings, halls, start and orb: half for few, nearly all as normal (one left for the castle's own, from medium), all for many |
| Doors (`tangle`) | how many doorways there are past those that join every room, so how many ways round |
| Tall halls (`wells`) | none, a few, many |
| Height | 4 a floor, split and crossed as the maze's floors are |
| Looks, monsters, treasure, light, chase, seed | as in every style |

## How the plan is made (`CastlePlan`)

From the settings alone, with nothing of the game's in it, so that the level, the chasers' ways, the map and a loaded
save each make it again, and it can be swept outside the game. **Changing how it is laid changes castles already saved**,
so a new way needs a number of its own: `Settings.castle` is 4. The first two ways (1, with none of the game's rooms, and
2, with about a third of each floor) are gone, and so is 3, gone down from its gate at the top; a castle saved with one is not kept as it was.

A floor is 3, 4 or 5 places a side, each of 15 squares, which with the wall round it is one of the
game's rooms exactly. A stair's tower stands in a corner place, whose landing is bent round it (`landing`); a hall two floors
high fills a place; the start and the orb's room have one each, the orb's the furthest from the stair (`farthest`); the rest
are the game's rooms but for those kept for the castle's own (`layPlaces`), which are packed with a storey's suites as below.
At medium that is 12 or 13 places of 16, 78% of the floor. Counted by the room it is less, 58% (70% with many), as the
castle's own rooms are small: every closet and stair counts as one.

In order:

1. The towers and their stairs with their landings, then the start, the halls two floors high and the orb's room.
2. The places for the game's rooms. The plan doesn't know the rooms, which come from the game's files (and other mods'):
   only where one goes and which sides have a door.
3. The storey's suites, largest room first, then more of its rooms until nothing more fits, each where it touches the
   most wall already there.
4. Rooms grow into the gaps left, and the smallest gaps become closets.
5. Doorways: a suite's own, then as few as join every room, then some for ways round. A floor whose way on is under 4 rooms
   long, or with a room that matters not joined, is laid again, up to 60 times (`withHandmade`):
   with many of the game's rooms in 16 floors, throwing the whole castle away each time never finished.

## How one of the game's rooms is put in (`CastleRooms`)

For each place, a room of the floor's theme with a way in on each side that has a door, turned to them: the fewest ways to
spare first, the ones used least first, and those that are only bends and lengths of passage last (`roomy`), as a castle
has no passages. It is raised to its floor, kept between the floors over and under it (0.6 below the walk to 3.2 above),
its ring shut but for the doors, a way cut in where rock stands before one, steps too high to walk up eased, and tried on a
level of its own: one whose doors don't all join on foot, both ways, as the undead walk, is left and another tried. The
game's painters then pick its pictures, and the walls round it keep on its side what they picked. A place no room fits is
furnished as a great hall; that has not happened yet.

## Drawing

Only what can be seen from the eye is drawn, on the player's own floor and the others: `SightLines`, which every level of floors
uses (`HOW-IT-WORKS.md`, "Drawing only what can be seen"). It began here, following the plan's doorways (one castle went from 280 frames a
second to 563); lines through the map's own squares do better still (442 to 528 over 64 places in seed 9's castle, the same day).

A shut door is a wall to it only if nothing shows through or round it, so the castle's own doorways are made for that:
they are a door's height, 1, and a room is only used if the ground inside leaves the tallest monster (0.8) room under the
lintel.

## How to run it

```
.\tools\play.ps1 -Level castle [-Seed S]      # to play it (or Custom Game, Style: The Castle)
.\tools\run-test.ps1 -Level castle -Seed 9    # to test it; /castle?floor=A gives its plan, a floor's map and its places
.\tools\test-styles.ps1 -Level castle -Seed 9 [-Parts goal,stairs,map,escape]
java -cp <the compiled mod> delverfloors.CastlePlan sweep 1 150 8 4     # plans only: seeds, floors, size
java -cp <the compiled mod> delverfloors.CastlePlan map 9 8 4           # one plan, in letters
```

## The code

| File | What |
|---|---|
| `CastlePlan.java` | The plan, its checks (`wrong`), its map in letters and its sweeps (`main`). |
| `Castle.java` | The level built from it: walls a face at a time, doors, lights shared by two floors, the orb, boss and door; each floor finished as the maze's are. |
| `CastleSets.java` | The rooms' walls, floors and furniture: the maze's sets where a castle has the same, and its own. |
| `CastleRooms.java` | The game's hand-made rooms chosen for the plan's places and made to fit (with `MazePieces`' and `MazeLayersBuild`'s steps). `/gamerooms?theme=DUNGEON&map=1` lists what the game has. |
| `Ways.OfCastle` | The way chasers are led up and down the stairs, and which floors they come on. |

## What is proved

**Gone up** (`Settings.castle` 4, 2026-12-22):

- **Plans**: 415 swept, of 1 to 16 floors, every size, and few, normal and many of the game's rooms: none failed, every room joined. The
  story's castle (4 floors) is laid as it was before the others were turned: 4 seeds drawn before and after, the same.
- **The walk to the orb and back, and to every square of its own rooms**: seeds 9 and 47 (8 floors), 2 (1 floor), 14 (ruins looks), 21 (16
  floors), 33 (sewer looks, large, few of the game's rooms) and the story's on seed 9.
- **The stairs and the halls**: seed 9, all 7 stairs both ways and 3 halls, no crossing seen. **The map**: seeds 9 and 47.
- **The escape**: seeds 9 and 47: the boss and orb at the top, the first undead on the player's floor or the two below, chasers coming down the
  stair after the player (8 of 8) and climbing it to them (7 of 8: a skeleton mage on seed 9 stayed at the stair's foot for a minute and a
  half, and why was not looked into), a save mid-escape, and the win. The chase was tried at the top stair only, not over a whole way out.

**Gone down**, the ways before, which are gone (some of it on the second way; it says where):

- **Plans**: 336 swept, of 1 to 16 floors, every size, and few, normal and many of the game's rooms: none failed, every room of
  every floor joined.
- **The walk to the orb and back, and to every square of its own rooms**: on seeds 2 (1 floor), 5 (large), 14 (crypt
  looks), 21 (16 floors), 33 (sewer looks, few) and 47, as it is now; and before the landings had pillars on 8 (ruins, many), 9, 47
  (cave) and 61 (small).
- **The stairs, the halls and the map**: on seed 47, and before the pillars on 5 (large, but for the map), 9 and 33 (sewer). A crossing on a stair changes the picture by 0.007 to 0.06 of 255.
- **The escape**: on seed 47, and before the pillars on 5 (large) and 9: the boss, orb and door, the chasers climbing the stairs, a
  save mid-escape, and the win.
- **Nothing in view is left out**: the same eye with everything drawn (`/cut?on=0`) and not, on seed 9: from 90 places in rooms,
  with the doors shut and then open, 76 on stairs and in and round the halls, and 7 close up to shut doors; and from 40 in rooms of
  a large sewer castle (seed 33) and 40 of one of the second way. What differed was
  looked at: flames, sparks, water, the player pushed off a piece of furniture between the pictures, an eye inside a pillar,
  and a few things of the floor above that poke through its slab (a sewer's ladder and drains) and are no longer drawn there.
- **Frame rate**, no cap, the mean over 93 views from 30 rooms of 8 medium floors: seed 9, 487 a second (153 with everything
  drawn); a castle of the second way (seed 616300) went from 280 to 563.

## What is weak

- **Hardly played.** The maintainer liked the first version, but found its rooms boxy, which the game's rooms are for, and asked for
  more of them after the second. Gone up, as it is now, it has not been played yet.
- **The game's rooms repeat.** It has about 78 of its dungeon, 32 of its sewer, 17 of its cave and 15 of its ruins, and a castle of 8
  medium floors has 100 places, so one all of sewer, cave or ruins looks shows each several times, turned otherwise.
- The floors are a grid of squares, plain to see on the map.
- The castle's own rooms are still plain boxes, but for the landings.
- The game's rooms have their own ledges, pools and shut-off corners, some not walked to; `/goal` counts them apart
  (`notWalkedInTheGamesRooms`).
- **Large castles are heavier.** The game goes over every solid thing in the level each frame, seen or not, and a castle has far
  more furniture than a maze.
- A flame flickering, or the orb's glow, lights only its own floor's props, as in every style. In a hall two floors high
  that can be seen as a small change on props across the crossing.
- No roof, battlements or windows: nothing inside shows how high one is.
- It was not tried with Delver HD or in co-op.

## In an Adventure

It is the last place of the story, behind the gate of the castle outdoors (`OverworldCastle`, `Overworld.behind`; `OVERWORLD.md`,
seventeenth and twentieth steps): 4 floors of size 3, about 930 to 1,220 squares each, with
`Settings.dead`: the game's undead in place of its other monsters, 9 on the first floor and 2 more on each after it (`Castle.theDead`).
There is no orb; its boss is the castle's lord.

**Up, not down** (2026-12-22): the maintainer asked for the story's castle to be gone up, "a castle goes up", and then for every castle. The
floors are laid in the map as ever, floor A the highest, so crossing, drawing and the chasers' ways are the same; the player starts on
the last floor and the orb is on the first (`CastlePlan.start`, `end`, `before`), and the storeys were put in the order they are climbed
through, four of them under other names (the Cellars, Cisterns, Dungeons and Crypts were made to be under the ground). The map counts
floors from the gate.

```
.\tools\test-styles.ps1 -Level castle -Seed 9 -Floors 4 -Settings 'size=3;dead=true;chase=0' -Parts goal,stairs,map
java -cp <the compiled mod> delverfloors.CastlePlan map 9 4 3 1 1 2
```
