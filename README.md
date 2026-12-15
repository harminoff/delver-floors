# Delver Floors

A test of one idea for [Delver](https://store.steampowered.com/app/249630/Delver/) (1.08): floors stacked one above the
other in a single level, so the player can walk down a stairwell or drop through a hole to the floor below with no
loading, and see one floor from another. It is a proof, not a mod to play: no monsters, no saving, nothing to do
but look and walk. It needs the code mod loader (the one Delver HD installs into `delver.jar`).

## The idea

A Delver level is a flat grid: each square has one floor height and one ceiling height, so two rooms can't sit one
above the other. This lays the floors **side by side** in one ordinary level and makes them **look** stacked.

- **The tower.** The number of floors is a setting (`-Floors` on `run-test.ps1`, or `DELVERFLOORS_FLOORS`; 1 to 4,
  3 by default). Floor A is the first 51 squares of the map, floor B the next 51, floor C the next, each 3 squares
  lower than the one above. Every floor uses the same local places, so a spot on floor B is the same spot on floor
  A moved 51 squares east, and on floor C 102 squares east.
- **Looks.** Each floor has its own walls, floor and light, so a picture shows which is which: A the game's own
  brick and brown floor in warm light, B the icy blue "cold" set in blue light, C the green "sewer" brick and
  wooden floor in green light. The stairwells keep the game's plain brick, lit in the colour of the floor above.
- **Holes.** A's floor has a 4 by 4 hole; under it, B's floor has a 2 by 2 hole in the middle. So from A's rim you
  see down to B's floor around B's hole and through it to C's floor, and from C you look up through both. (Two
  holes of the same size, lined up, didn't work: a column six squares deep and two wide only shows its walls and
  the next floor down, from anywhere you can stand.) With more floors each hole is a ring bigger than the one
  below it.
- **Stairwells.** Between each pair of floors a stairwell of ten steps, built the same in both floors' parts of the
  map. They take turns: A to B goes east from A's room down into B's east room; B to C goes west from there down
  into C's room. Floors with a stairwell arriving at the east end (B, and D with four floors) have an east room
  and a passage to the west room.
- **Drawing.** Each floor is only ever drawn as a band of heights: from the middle of the slab above it to the
  middle of the slab below it (the top floor has no top, the bottom floor no bottom). A middle floor like B is cut
  at both its slabs. The game draws the part of the map the player is in, as ever, cut to that floor's band. The
  mod's copy of the game's wall-and-floor shader leaves out everything outside the band. Once a frame it then
  draws every other floor whose band, moved into place, falls in the view, moved 51 squares for each floor
  between, each cut to its own band. The real copies of the other floors, off to the side, are never drawn. So the
  floors join into one building with one slab between each pair, and the picture is the same whichever floor's
  part of the map the player stands in.
- **Crossing.** Every frame, before the game moves anything, the mod checks the height of the player's feet.
  Going down past halfway down a stairwell (or falling past that height through a hole) moves the player 51
  squares east into the floor below; coming back up moves them back. Speed, fall and facing are kept. It goes on
  checking in the same frame, so a fall from A through both holes crosses twice. As the picture doesn't depend on
  which part the player is in, nothing on screen changes when they cross.

No file of the game is changed, and no shader file is shipped: the game's own shader text is changed in memory.

## What was proved (three floors)

Run with `tools\test-floors.ps1` at 1280 by 720, on Delver's own Java 8, on 2026-12-14. The pictures and the figures
(`results.txt`) are in `test\shots` after a run (not in git). Differences are the mean change of each pixel's colour
(0 to 255) and the share of the 921,600 pixels that changed by more than 24.

| Proof | Result |
|---|---|
| 1. From A, down through both holes | A's brown rim, B's blue room and floor through A's hole, and C's green wooden floor through B's hole (`1-holes-from-A`, `1-holes-from-A-steep`). |
| 2. From C, up through both holes | C's green ceiling, B's blue hole lining and dark ceiling, and A's warm-lit ceiling through A's hole (`2-holes-from-C`, `2-holes-from-C-steep`). |
| 3. The stairwells | From the top of A to B, B's blue room at the foot (`3-stairs-A-to-B-from-A`); from the foot, up to A's ceiling (`3-stairs-A-to-B-from-B`). From the top of B to C, C's green floor at the foot (`3-stairs-B-to-C-from-B`); from the foot, up to B (`3-stairs-B-to-C-from-C`). |
| 4a. Walking down A to B to C, at 60 frames a second | A to B: (19.655, 8.000) to (70.655, 8.000), feet -2.157 both sides. The frame across the crossing differs from the one before by 20.6 and 42.4% of pixels, against 20.7 and 42.8% for the step before it. B to C: (69.343, 11.927) to (120.343, 11.927), feet -5.157: 20.6 and 42.0% across, 20.2 and 41.3% before. Pictures `4a-walk-down-c1-0/1/2`, `4a-walk-down-c2-0/1/2`. |
| 4b. Walking back up C to B to A | C to B: (120.804, 12.000) to (69.804, 12.000), feet -5.000: 16.9 and 34.0% across, 13.9 and 26.9% before. B to A: (70.192, 8.080) to (19.192, 8.080), feet -2.000: 17.9 and 39.4% across, 15.3 and 32.4% before. The frame across is busier, but not because of the crossing: see 4d. Pictures `4b-walk-up-c1-0/1/2`, `4b-walk-up-c2-0/1/2`. |
| 4c. Falling from A to C through both holes | Two crossings in one fall of 1.5 seconds. A to B at feet -2.233, falling 0.112 a frame: 17.3 and 35.7% across, 17.1 and 35.7% before. B to C at feet -5.308, falling 0.186 (the speed kept through the first crossing): 14.0 and 30.8% across, 13.7 and 30.9% before. Landed on C at (112.000, 10.000), feet -6.500. Pictures `4c-fall-A-to-C-c1-0/1/2`, `4c-fall-A-to-C-c2-0/1/2`. |
| 4d. The same walks with crossing off | The player stays in one floor's part of the map, and the same frames are measured where the crossing would have been. Down A to B: 20.6 across, 20.7 before; down B to C: 20.7 across, 21.0 before. Up C to B: 17.3 across, 15.3 before; up B to A: 18.4 across, 15.9 before. The fall: 17.0 across, 17.1 before at the first height; 14.0 across, 13.7 before at the second. So the crossing frames are like the walk's own frames. Going up, the crossing height lies between two steps, so the crossing always comes on the frame the player steps up. The game lifts the player a whole step at once but eases the eye up over the next 27 frames or so, most in the first, so the frame after the step is the busiest, crossing or not. Pictures `4d-control-1` to `4d-control-5`. |
| 5. Crossing standing still | The same eye held still, pictured before and after a forced crossing, at eight places on both links: the A-B stairwell looking down and up, the A-B hole, the B-C stairwell looking down and up, the B-C hole looking across and up, and climbing the B-C stairwell. Mean difference 0.001 to 0.007, with 0.002% to 0.018% of pixels changed (20 to 170 pixels). The same eye pictured twice without crossing: 0.000 at every place. Pictures `5-*-before`, `5-*-before-again`, `5-*-after`. |
| 6. Frame rate | See below. |
| 7. The real copies don't show | From A with the other floors off (`/other?on=0`), the hole is black (`7-holes-from-A-other-floors-off`). With only the next floor down (`/other?reach=1`), B is there and B's hole is black (`7-holes-from-A-only-B`). What fills the holes is the moved copies, and the floor's own parts outside its band are cut away. |

### Frame rate

No frame cap, no vertical sync, from A looking down both holes; five seconds each, two rounds.

| Drawn | Round 1 | Round 2 | Drawing the other floors |
|---|---|---|---|
| Own floor only | 6,407 a second (0.156 ms a frame) | 6,235 (0.160 ms) | — |
| Own and B | 6,058 (0.165 ms) | 5,814 (0.172 ms) | 0.016 to 0.019 ms, 2 pieces |
| All three | 6,007 (0.166 ms) | 5,529 (0.181 ms) | 0.016 to 0.020 ms, 4 pieces |

From B, all three: 5,650 a second (0.177 ms), 0.014 ms, 3 pieces.

Each extra floor in view costs one more draw of each of its pieces (17 by 17 squares) in the view: here about 0.005 to
0.01 ms a frame, which at a normal 60 frames a second is nothing. The game's own pass no longer draws the other
floors' real copies, so they aren't paid for twice. Two things make it grow on a real level. First, the view test
looks only at the view, not at what hides what: a floor hidden behind a slab but in the view is still sent (the
depth test then hides it). Second, a real level has many more pieces. A real version would draw a floor only through
the holes and stairwells that lead to it, so a floor that can't be seen would cost nothing.

## Build and run

PowerShell, from the repository's folder. Delver is looked for in
`C:\Program Files (x86)\Steam\steamapps\common\Delver`; `build.ps1` and `make-test-copy.ps1` take `-GameDir` for
anywhere else. The game must
already have the code mod loader in its `delver.jar` (the Delver HD app puts it there; `DelverHD.jar install-loader`
adds only the loader).

```powershell
.\tools\make-test-copy.ps1 -Fresh
```
Copies `delver.jar` and its Java into `test\game` (once), wipes the copy's saves, writes its options (a window, no
sound, no frame cap), builds the mod and puts it in the copy's `mods` folder. Nothing in the Steam folder is
changed, and the real saves are never read or written.

```powershell
.\tools\run-test.ps1
```
Starts the copy with `DELVERFLOORS_TEST=1`. It starts a new game, swaps its level for the test tower and stands the
player on floor A, and answers a dev server on `127.0.0.1:47830`. `-Floors 2` (1 to 4) builds a different tower;
the proofs are written for 3. The game's output goes to `test\game.log`.

```powershell
.\tools\test-floors.ps1
```
Runs every proof above: pictures to `test\shots`, figures to the screen and `test\shots\results.txt`.

```powershell
.\tools\stop-test.ps1
```
Closes the test game (only the one `run-test.ps1` started).

`tools\build.ps1` only compiles (`-Install` also copies the mod into `test\game`). It compiles with `javac --release 8`
against the game's `delver.jar.original`, as the game runs on its own Java 8.

The dev server's requests (`/status`, `/place`, `/shot`, `/walk`, `/cross`, `/auto`, `/diff`, `/fps`, `/other`,
`/limit`) are listed at the top of `DevServer.java`.

## Files

| File | What it does |
|---|---|
| `mod/DelverFloors/java/main.txt` | Names the class the loader starts. The compiled classes go beside it. |
| `mod/DelverFloors/src/delverfloors/Main.java` | Starts the test game, puts in the tower, holds the dev server's settings, and moves the player across. |
| `mod/DelverFloors/src/delverfloors/Tower.java` | Builds the test level: the floors and their heights and bands, the holes, the stairwells, the looks and the lights. |
| `mod/DelverFloors/src/delverfloors/FloorsProgram.java` | The game's world shader with the height band, and the drawing of the other floors, moved. |
| `mod/DelverFloors/src/delverfloors/DevServer.java` | The test requests. |
| `tools/*.ps1` | Build, the test copy, start and stop, and the proofs. |

## What is not done (later jobs)

- **Delver HD.** HD replaces the same world shader with its own, so the two can't run together as they are: each
  would keep swapping its own shader back in. To work together, HD's shader would take the same height band (two
  numbers), and HD's code would draw the other floors, or Delver Floors would add the band to whatever shader is
  in place. The test copy runs Delver Floors alone.
- **Everything but walls, floors and ceilings.** Only the level's own pieces of the other floors are drawn.
  Monsters, items, sprites, decals, water, lava and the game's static models on other floors are not, and none
  were in the test.
- **Monsters, sound and paths.** A monster or a sound on another floor is 51 squares or more away to the game, so
  monsters wouldn't chase or hear across floors, and the game's path finding knows nothing of the stairwells. Each
  needs the same move-across idea.
- **Light.** Light is worked out for each floor's part of the map on its own, so a light on one floor doesn't
  light another. The stairwells have the same lights in both floors' parts by hand. A real builder would copy
  lights near the stairs and holes. The parts are 51 squares wide (they were 34 with two floors). I widened them
  while chasing a green tint on floor B, thinking floor C's lights reached across. The tint was the stairwells'
  plain light on B's icy floor, so the extra width may not be needed.
- **Saving.** The tower is never saved; a save would hold it as an ordinary level, with the player possibly in
  another floor's part.
- **Cost on a real level.** See the frame rate above: every floor in the view is drawn, seen or not. On this tiny
  test that is nothing; on a full-size level with several floors it would add up, until floors are drawn only
  through the holes and stairwells that show them.
- **Other numbers of floors.** The tower takes 1 to 4, but only 3 was run with the new code (2 was proved with the
  earlier code, before floors were a setting). More than 4 would need a bigger west room for the rings of holes,
  or holes that aren't nested.
- **Multiplayer.** Not tried. One level holds every floor, so it should suit Delver Multiplayer, which shares one
  level between players; each player's picture would need cutting for the floor they're on.

Never copy anything from the game, from Delver's extracted files, or from other mods into this repository.
