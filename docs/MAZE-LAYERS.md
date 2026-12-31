# A maze in thin layers

The maze laid in thin layers (`Settings.maze` 6), as it stands on 2026-12-20, on the branch `feat/thin-layers`. This is
the one place to start from: what it is, how to run it, where the code is, what is proved, what is weak and what is
left. How it came to be, step by step with every figure, is in `CROSSOVER.md` ("Thin layers" and "A maze in thin
layers"); this file doesn't repeat those figures.

**Where it is: steps 1 to 5 of the plan are done and proved** (planned, built, chased, mapped, with monsters, loot, the
game's rooms, our caverns and furnished rooms). **Step 6, played, has begun**: a player found it sparse, mostly walking
through bare passages, so its passages were dressed and it was given two to four times the monsters and more loot, more
the deeper (2026-12-20). It is merged into `master` and is what a player gets (once released) as the Custom Game window's
**Layered Maze** and behind every maze entrance of an Adventure begun or gone into from now on (2026-12-20).

## What it is

The other mazes are floors stacked a storey apart, with stairs between them; mazes 4 and 5 make each floor two parts, a
floor's passages and decks over them. A maze in layers has no floors. It is a stack of layers, each a passage high with
only a slab between it and the next, and a way goes up or down a layer wherever it has a ramp. So the way to the orb can
go down two layers, run on, climb one, cross over the passage it came along, and drop three. Passages lie over passages
over passages, and a tall room is seen into from a gallery two layers up long before its floor is reached.

Every layer is a part of `Layout`, laid side by side as the floors are, with no links and no storeys: any two
neighbouring layers cross anywhere, by the height of a body's feet, as the tower's floors do. `Layout.thin()` says a
level is of thin layers (this maze, from its saved settings, and the layers test).

| | |
|---|---|
| Layers | twice `Settings.floors`: 16 by default, at most 32 (the menu's 16 floors, `Settings.MOST`) |
| Layer | the maze's part (`17 * size` squares a side), a grid of cells two squares wide with a square of wall between |
| Pitch | 2.0 a layer: a passage 1.5 high (`PASSAGE`) and a slab 0.5 |
| Split, crossing | 1.8 over the lower layer's walk (`SPLIT_OVER`, in the slab); a body crosses at 1.125 (`CROSS_OVER`), halfway down a ramp |
| Ramp | 8 steps of 0.25 over a run of 3 cells (`RUN`, `STEPS`), taken on both layers; a skeleton walks it |
| Rooms | low (one layer), tall (two or more); a gallery on an inner layer along one wall, a stair inside the room down to the floor, sometimes a bridge across |
| Wells | rooms a layer high going down, each with a hole in its floor into the next, the holes strictly smaller going down (9, 7, 5, 3), the last a tall room: a way down that can't be climbed |
| Holes | 2 by 2, at dead ends only, into the passage below: one-way shortcuts |
| Look | a theme to each two layers; a square's looks come from its space alone, so a square two layers share is the same in both |

### How the plan is made (`MazeLayers`)

From the settings alone (seed, floors, size, tangle, chambers, wells), with nothing of the game's in it, so the level,
the chasers' ways, the map, `/goal` and a loaded save each make it again, and it is swept outside the game.

1. The start (top layer, west edge) and the orb's room (the bottom layers, east, a gallery round part of it).
2. Wells; slots for the game's rooms (`PIECE`, two layers) and our caverns (`CAVERN`, three); tall and low rooms.
3. **The spine first**: a profile of depths (down one or two, now and then up one or two, about a fifth of the layers'
   count of climbs, never two climbs without two descents between), and on each layer a winding passage cut through rock
   to a far ramp of the profile. It never comes back to a place it has been through, which would let it skip climbs.
4. Blocks of rock, so a layer is part maze, part rock; then one growing tree over every layer off the spine.
5. Ramps the tree left out, dead ends opened onto a far neighbour, holes: **each kept only if the way to the orb keeps
   its climbs and 85% of its length.** Rooms the tree never reached are rock again.
6. **Every place got to leads back to the start**: a wall opened or a passage dug where that keeps the climbs, or the
   place cut off (`backOut`). A plan whose orb that cuts off is not kept.
7. The way judged (reaches the bottom, climbs a few times, neither too short nor too long); of up to 10 good tries, the
   best kept.

### How it is built (`MazeLayersBuild`)

- **Columns of open spaces, cut into parts**, as the weave and the layers test are: a passage is a space on its layer, a
  ramp's steps reach two layers' bands, a tall room is one space through every layer it reaches (cut by its gallery's
  ledge and bridge). Each layer's part takes, square by square, the one space that reaches its band.
- **Lights**: the game's torches by its own markers. A torch whose reach takes in squares another part shares is copied
  into that part, and neither casts shadows, so a crossing sees the same light on both sides.
- **Each layer finished as the maze finishes a floor** (`finish`): pasted into its theme's level for the game's
  surprises, prefabs and decoration; monsters, loot, a secret at the furthest dead end, piles and traps, half a floor's
  each. A thing stays only on its own layer's floor (`owns`); a solid one only where it closes no way (`roomy`).
- **The game's rooms** (`piece`), two layers high, of the theme's rooms the first whose ways in join on foot once fitted
  to the band (`joins`); pits and pools clamped and then stepped back to walkable (`shallow`, `stepped`).
- **Our caverns** (`cavern`, `PitCaverns.make`), three layers high: a sinkhole entered at its rim, or a vault entered on
  its floor. No chasms: a body falls through thin layers.
- **Rooms furnished** as the maze's (`MazeSets`, through the hooks `MazeLayersBuild.Sets` gives).
- **Doorways and doors** (`cutDoorways`, `hang`): a passage comes into a room of our own by a doorway, on its floor's
  layer and its gallery's alike: seven in ten a square wide and 1.1 high (the downward maze's), three in ten both squares
  wide and 1.3 high. About half the narrow ones have one of the game's doors, of the layer's theme or, where the theme
  lists none (the sewer, the ruins, the cold), the dungeon's; none in a cave, none locked or stuck, and none of the
  sliding stone ones, which look like the wall round them, as a room can be the only way on. The game's rooms and our
  caverns keep their own ways in. A doorway is a square of one layer alone, so its door is never shared by two. Decided
  by the seed as the level is built; the plan is unchanged, so saved mazes are too.
- **Passages dressed** (`cutNiches`, `MazeSets.dress`): niches cut into the rock beside plain passages (about one in
  every 30 passage squares, lower than the passage, only where nothing else is in the rock), each with a prop of the
  layer's theme or, one in five, loot and a small lamp; clutter along the passages' walls (one square in 12); chains or
  crystals hung where three passages meet.
- **More to fight and find the deeper it goes** (`markers`): monsters from `nn / 36` a layer at the top to three quarters
  again at the bottom (12 to 21 at size 4, where it was 5 on every layer), often two together in a room; loot from
  `nn / 70` to half as much again; the furthest dead ends hold the secret and loot, most of the others a pile.
- The orb, its boss and the exit door as in the maze (`Goal`).

### What else knows about it

- **The chase** (`Ways.OfLayers`): a walk over the plan's cells from the player's, along passages, ramps (both ways) and
  rooms (a gallery to its floor by the stair), never down a well or a hole. A chaser is apart from the player by that
  walk, not by layers (`Ways.apart`); one that comes down onto the player's layer far off is led over it
  (`Escape.toPlayer`, `Ways.leadsOnFloor`); one more than six layers off is taken out (`Ways.lead`).
- **Other layers' small things drawn only near** (`ThingsSeen.FAR_HEIGHT_THIN`, `REACH_THIN`): see "Weak", 8.
- **Fliers kept low** (`Things.keepLow`): the game's skull flies past a thin layer's crossing height, so in thin layers a
  flier is kept under it, but rises with the ground over a ramp's upper steps. It ducks under a doorway (`Things.duck`).
- **Doors and the chase** (`Escape.openDoor`): a shut door no longer counts as something standing in the way, and a led
  chaser near one opens it, whatever it is; the game's skulls and bats can't open doors themselves. In every style.
- **The map**: a page a layer, the layers above and below faint (`FloorsMapPage.faint`), the ways' ends marked
  (`Ways.layerMarks`, `dropSquares`), a ramp's or stair's with the number of the layer it leads to, a tall space seen on
  every layer it reaches (`FloorsMap.shares`). The squares the player has walked are washed red (`FloorsWalked`): the
  square stood on and the open ones round it, kept in the level in a hidden trigger, so saved with it. The corner map
  shows only what is seen, as the game's does.
- **Saving**: as any level of floors (`ThingsSave`); the plan is made again from the saved settings.

## Where the code is

| File | What |
|---|---|
| `MazeLayers.java` | The plan, and its `main` for sweeps outside the game; `/mazelayers` |
| `MazeLayersBuild.java` | The level built from the plan, each layer finished, the game's rooms, our caverns, `Sets` for `MazeSets` |
| `Ways.java` (`OfLayers`) | The chasers' ways, the map's marks |
| `Escape.java` | The chase; `toPlayer` for a chaser far off on the player's layer |
| `Things.java` (`keepLow`, `duck`) | Fliers under the crossing height, and under a doorway |
| `FloorsMap.java`, `FloorsMapPage.java` | The map's faint layers, shared squares and numbered marks |
| `FloorsWalked.java` | The squares walked, for the map |
| `GoalTests.java` | `/goal` for a maze in layers (wells' lower rooms left out of the walk both ways) |
| `Layout.java` (`thin`) | Which levels are of thin layers |
| `Main.java` | `settings.maze >= 6` builds this instead of `Maze` |
| `tools\test-maze-layers.ps1` | Its proofs; `test-styles.ps1 -Settings 'maze=6'` for the whole game round it |

## Running it

```
.\tools\run-test.ps1 -Level maze -Settings 'maze=6' [-Seed S -Floors F]   # F floors are 2F layers
.\tools\test-maze-layers.ps1 [-Parts goal,pictures,still,walks,falls,map,doors,chase,fps] [-Most N]
.\tools\test-styles.ps1 -Level maze -Seed 9 -Floors 8 -Settings 'maze=6'  # starts its own game: goal, map, escape, save, win
.\tools\play.ps1 -Level maze -Settings 'maze=6' [-Seed S]                  # for a person to play
```

The plan alone, outside the game (compiled classes in `mod\DelverFloors\java`):

```
java -cp "mod\DelverFloors\java;<delver.jar.original>" delverfloors.MazeLayers sweep FROM TO LAYERS SIZE [TANGLE CHAMBERS WELLS]
java -cp "mod\DelverFloors\java;<delver.jar.original>" delverfloors.MazeLayers map SEED LAYERS SIZE
```

Dev requests: `/mazelayers` (`places=1`: where the ramps, galleries and wells are, as the test finds them; `layer=K`: a
layer in letters), `/goal`, `/chase?put=H&near=N`, `/chase?wayat=F,x,y`, `/floorsmap` (what is seen and walked a layer, the marks), `/doors?list=1` (`shut=1` shuts them).

Times: `test-maze-layers.ps1` whole at 16 layers about 20 minutes, its chase alone 10 to 13; `-Parts goal` a minute or
two. The chase needs `/limit?fps=60` (the script sets it) and the level-up window shut (`/overlays?clear=1`).

## What is proved

On seeds 1, 3 and 9 at 16 layers, and 9 at 32 (the figures in `CROSSOVER.md`):

- **Plans**: 100 of 100 at 8 floors, climbs 4 to 7 on the way (mean 5.1), 84 ms; 30 of 30 at 32 layers. Every setting of
  tangle, chambers and wells plans. Every place kept is reached and leads back.
- **Crossings invisible**: standing still on ramps up and down, in wells and galleries' rooms (at most 0.09 but for the
  orb's glow); walks and falls change the picture across the crossing frame as much as across the frame before, and as
  the same walk with crossing off.
- **`/goal`**: orb and door walked to and back, every square walked both ways but a well's lower rooms and the game's
  rooms' odd corners, nothing got to without a way out, every item in reach, squares two layers share the same in both.
- **The chase**: seed 9, all ten of its test's ramps, with every door shut first (2026-12-20): a layer below 8 of 10, a layer
  above 10 of 10, two layers below 7 of 8; the escape's undead come.
- **The whole game round it** (`test-styles.ps1 -Settings 'maze=6'`, seed 9 at 8 floors): every layer walked, the map,
  the boss, the door refusing without the orb, the orb, the undead, a save mid-escape and the game started again with the
  chase going on, and the win.
- **Cost**: planned and built in 0.8 to 1.3 s; 133 to 185 MB. Frame rates are in "Weak".
- **Dressed and filled** (2026-12-20, seed 9 at 16 layers): 294 monsters (115 before), 1,382 items (501), 365 niches,
  1,808 props of the rooms' sets and the passages (545); 7 or 8 monsters on each of the top two layers, 17 to 25 on the
  rest. `/goal` passed (every square walked both ways, every item in reach), and every walk and fall crossed as it
  should. Pictures of niches (a bookcase, a cobweb over an arrow, bones) and passages (crystals hung where they meet,
  spider eggs, barrels, a pot) looked at.
- **Doorways and doors** (2026-12-20, 16 layers): seed 9 has 138 doorways (37 of them wide) and 44 doors, seed 1 has 128
  (45) and 32. `/goal` passed on seeds 1, 3 and 9 with them in. The `doors` part, on seeds 9 and 1: every door is set in a
  wall, a shut one stops the player and an open one lets them through (3 of 3), and a monster opens one to come at the
  player (3 of 3 and 2 of 3). A skeleton put behind ten doors from both sides, twice over, came through 36 times of 40;
  the other four it never set out, the player being out of its sight. Pictures of doors, shut and open, and of doorways
  from inside tall rooms looked at: the game's sliding stone doors read as a dead end in the dark, and were left out.
- **The map** (2026-12-20): walked squares told apart from seen ones, a number on every ramp's mark, and the squares
  walked the same after a save and a load. Pages looked at, little seen and all of it.
- **At 32 layers with doorways and the map's marks** (2026-12-20, seed 9): `goal`, `map` and `doors` pass.

## What is left

### Before a player sees it (step 6)

1. **Merged into `master`** (2026-12-20). Done.
2. **In the Custom Game window and the Adventure** (2026-12-20). Done: the window's Style has **Layered Maze** beside the
   Downward Maze (`FloorsMenu.LAYERED`: the maze style with `Settings.maze` at `Settings.LAYERED`, 6; the Downward Maze puts
   it back to 3), and a new maze behind an Adventure's entrance is laid in layers (`Overworld.behind`); one already gone
   into keeps the way it was laid, from its save. The Adventure's "go to the bottom" quest counts floors of two layers
   (`OverworldQuestWatch.deeper`). Proved with `/menu` (the styles in turn, a 2-floor Layered Maze started from the
   window and saved with `maze=6`), 200 plans each at the Adventure's sizes (6, 8, 10 and 12 layers, size 4: none failed)
   and `test-overworld.ps1`, which found one fault: come back out of the maze by `/leave` or `/useexit` (dev jobs, run
   at the start of the frame's step), the player was crossed by the maze's layout that same frame and stood 68 squares
   from the entrance. The step now stops when a job has changed the level (`Main`).
3. **Played by a person.** What only playing can say: whether rooms a third of a layer are too many; whether a way of
   about 30 cells a layer is long enough; whether 16 layers is too deep for the default; whether a monster a layer up,
   2 off and heard as close as it is, is too loud through a slab; whether the climbs feel like climbs.
4. **A player's copy** (no `DELVERFLOORS_TEST`, as in `LESSONS.md`): a Layered Maze chosen from the menu, saved,
   loaded from its slot, the drawing and path finding left alone in normal Delver.
5. **Freeze the plan once released.** Any change to how `MazeLayers` lays a maze changes saved mazes under the player:
   while it is on trial that is allowed; after a release, a change needs `Settings.maze` 7 and 6 kept.
6. **`CHANGELOG.md` and `README.md`.** Done: both name the Layered Maze; `HOW-IT-WORKS.md`'s own section on how it is made
   points here.

### Weak

7. **The chase.** Still the weakest part, though better since led chasers open doors and fliers duck (2026-12-20): on seed
   9 at 16 layers, the same six ramps before and after, a layer below 5 of 6 both times, a layer above 4 of 6 and then 6
   of 6, two layers below 2 of 5 and then 4 of 5. The chasers differ from run to run (the test puts what kind it gets
   where there is ground), so one run each says only roughly how much. Those that fail are held by others standing in
   a narrow way: the guide steps a chaser only to a square nothing stands in, and a doorway is one square wide. A bat
   resting behind a door held one so.
8. **The frame rate.** Only what can be seen is drawn since 2026-12-21 (`SightLines`; `HOW-IT-WORKS.md`, "Drawing only what can be seen"): 291
   frames a second to 663 over 64 places on seed 9. What follows is from before it. Filling the maze took a third off it; drawing other layers' small things only near the eye won it
   back (`ThingsSeen.FAR_HEIGHT_THIN`, `REACH_THIN`: in thin layers, items, little pictures and the props built into the
   map's pieces only within 4.5 above or below the eye, two layers, and other layers' pieces' things only within 22
   squares along the map; monsters and anything that glows are always drawn). Seed 9 at 16 layers, every layer drawn, on
   one PC with another game running on it throughout: at the start 208 to 210 frames a second before the maze was
   filled, 134 filled, 242 to 244 with the cut; down a well 237 to 243, 149, 238 to 240; over a gallery's room 750 to
   771, 504 to 535, 604 to 609; down a ramp in the middle 227, 146, 310 to 312. Pictures down the well and over three
   galleries are the same with the cut and without (at most 0.42, the braziers' flames); the layers test's monsters
   (`test-layers-things.ps1`) and the tower's (`test-things.ps1`) pass. Other levels keep 17.5 and no reach. Still to
   do if a slower PC needs it: other layers' torches and glowing things are drawn at every height.
   Doorways and doors cost nothing that shows: the build before and the one after, one after the other with nothing else
   running, gave 236 and 233 to 243 down a well, 567 to 574 and 551 to 615 over a gallery's room, 313 to 314 and 315 to
   328 down a ramp.
9. **Light.** The wells, lit only at their rooms' corners, are dark. A light that moves (the orb's glow) lights only the
   player's own layer's squares, so standing in the orb's room a crossing changes the picture by 0.2.
10. **The wall over a passage's mouth into a tall room** was in the passage's stone. Done with the doorways: it is the room's.
11. **The game's rooms**: 49 to 82 squares a maze that `/goal` doesn't walk to are counted apart and not looked into; two
   or three rooms a maze are refused for ways in that don't join on foot.

### Not done

12. **The map**: walked told apart from seen, and a ramp's mark numbered. Done (2026-12-20); see "What else knows about
    it". A maze saved before it begins with nothing walked.
13. **Delver HD** with a maze in layers: untried. With HD's look on a crossing is not invisible (`STATUS.md`), and a maze in
    layers crosses at every ramp.
14. **Co-op** with Delver Multiplayer: untried. Its `Floors.java` shares any level of floors, but nothing has checked the
    layers, the fliers kept low or the chase led by `Ways.OfLayers` with two players.
15. **Doorways and doors.** Done (2026-12-20); see "How it is built". Not yet: what the older mazes' doors still have, a
    few stuck ones, and in themes with no doors of their own a plain one narrower than its doorway.
