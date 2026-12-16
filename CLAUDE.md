# CLAUDE.md

Delver Floors is a test of one idea for [Delver](https://store.steampowered.com/app/249630/Delver/) 1.08 (Java 8,
libGDX): floors stacked one above the other in a single level, so the player walks down a stairwell or drops
through a hole to the floor below with no loading, and sees one floor from another. It is a code mod, started by
the code mod loader. This file is the orientation for a new session. The depth is in `README.md`: the idea, what
was proved with what figures, how to build and run, and what is not done. Read it before changing anything.

## Where it stands (2026-12-15)

- **A test, not a mod to play.** It does nothing without `DELVERFLOORS_TEST`. `tools\play.ps1` starts it for a person. Not on the Workshop. The repository
  is local only, with no remote.
- **Three kinds of level.** The test tower (`Tower`, built by hand, 1 to 256 floors, 3 by default) and a stack of
  the game's own generated floors (`Dungeon`, `DELVERFLOORS_LEVEL=dungeon`, 1 to 32 floors, 8 by default, joined
  by holes only), and the pit (`Pit`, `DELVERFLOORS_LEVEL=pit`, 1 to 16 floors, 8 by default): random rooms round an
  open shaft, made to show the idea off. All are described to the rest of the code by one `Layout`.
- **The tower is proved from 1 to 64 floors** by one script (`test-floors.ps1`): each floor seen from its
  neighbours, crossing invisible standing still, walks and falls like the same runs with crossing off. 256 floors
  build and run but take about ten minutes to start. What limits it is the game setting a level going, not
  drawing.
- **Monsters, items and sounds work across floors, and the game can be saved**, proved on the 3-floor tower
  (`test-things.ps1`): seen through holes and stairwells, crossing as the player does, chasing down and up,
  heard from the next floor, and a save and load round trip. A save and load of the dungeon was tried once by
  hand.
- **Runs with Delver HD**, in either order of loading (`test-floors-hd.ps1` on the 3-floor tower; monsters,
  items, saving and a 3-floor dungeon were each run once with it). With Delver HD's look on, a crossing in the
  tower is *not* invisible: Delver HD works much of its look out round the eye's real place in the map. Fixing
  that needs changes inside Delver HD (the README says which).
- **The pit** was built, then reviewed, scored and improved three times (33, 43 and 43 of 60; not scored after the
  third improvement). Proved at 8 floors on seeds 1, 9 and 47 (`test-pit.ps1`). The README has what is still weak.
- **Water, lava and particles** show on other floors (`test-water.ps1`).
- **The generated dungeon** was run with 3, 8 and 16 floors. Its ways down are holes with no way back up, and
  setting a 16-floor one going takes 46 seconds.

## Rules that must hold

1. **No game class is changed or replaced, and no game file is changed.** The mod works through public fields,
   reflection and subclasses. The cut at the slabs is added, in memory, to the text of whatever world shader is in
   place; no shader file is shipped.
2. **No game code or art in the repository.** The decompiled game is read-only reference outside it (below). Never
   copy from it, from the game's extracted files or from other mods.
3. **The user's real game is never touched by a test.** Tests run only from the copy in `test\game`. Scripts read
   `delver.jar`, `delver.jar.original` and `jre-x64-windows` from the Steam install and write nothing there. The
   real saves and the Workshop folders are never read or written. Delver HD for a test is copied from its
   repository's built mod, never from the Workshop.
4. **Stop only the game you started.** `tools\stop-test.ps1` stops the one in `test\game.pid`. Ask before closing
   the user's own game or the DelverHD app.
5. **Without `DELVERFLOORS_TEST` the mod does nothing.** Keep it that way while it is a test, so a copy left in a
   real `mods` folder changes nothing.
6. **Build output stays out of git**: `test\`, the compiled classes, `dist\`, every `build\`. Commit only when
   asked. Ask before adding a remote or pushing.

## Where things are

All of the mod is in `mod\DelverFloors\src\delverfloors\`.

| File | What |
|------|------|
| `Main.java` | Started by the loader. Starts the test game, puts in the tower or the dungeon (or takes back a saved one), moves the player between floors (`crossIfDue`). The settings are listed at its top. |
| `Layout.java` | Where each floor is: its part of the map, its slab and crossing heights, and the links between floors. The one rule for crossing (`crossTo`), each floor's band (`bandLow`, `bandHigh`), how far to move things (`shiftX`, `shiftY`), and what to draw (`mayShow`). `Layout.now` is the level being played. |
| `Tower.java` | Builds the test tower: heights, holes, stairwells, looks, lights, and the lights for things that move. |
| `Dungeon.java`, `DungeonTests.java` | A stack of the game's generated floors joined by holes, and its dev requests (map, walker, figures). |
| `Pit.java`, `PitTests.java` | The pit, and its dev requests and checks. `Finishing.java` has the game's finishing steps, shared with the dungeon. |
| `FloorsWater.java`, `ThingsEmitters.java`, `ThingsTileSounds.java`, `WaterTest.java` | Other floors' water and lava, particles and their sounds, and the test's own. |
| `ThingsDeaths.java` | Which monsters died and which gave experience. |
| `FloorsProgram.java`, `FloorsHook.java` | The cut at the slabs in whatever world shader is in place, and two empty pieces of the map in the game's list that hide the other floors' real copies and draw them moved. |
| `Things.java` | Other floors' monsters, items, things in flight and sounds: crossing, their turns with the player moved to the stacked spot, sight across floors. |
| `ThingsSeen.java` | Draws the other floors' things in place. |
| `ThingsSound.java`, `ThingsSave.java`, `ThingsTest.java`, `ThingsDev.java` | Sound figures, saving the layout beside the game's save, the test's own monsters and items, and their dev requests. |
| `DevServer.java` | The test requests, all listed at the top of the file. |

Elsewhere in the repository:

| Path | What |
|------|------|
| `mod\DelverFloors\java\main.txt` | Names `delverfloors.Main` for the loader. The compiled classes go beside it (git-ignored). |
| `tools\` | `build.ps1`, `make-test-copy.ps1`, `run-test.ps1`, `stop-test.ps1`, `play.ps1` (to play it), and the proofs: `test-floors.ps1` (the tower, any number of floors), `test-things.ps1`, `test-dungeon.ps1`, `test-pit.ps1`, `test-water.ps1`, `test-floors-hd.ps1`. |
| `test\` | Git-ignored: the game copy (`test\game`), its output (`test\game.log`), pictures and figures (`test\shots`). |

Outside the repository, on the user's PC:

- `..\Doom Delver\reference\delver-decompiled`: the decompiled game, the source of truth for how it works.
  Check every signature there. Read only.
- `..\Delver Texture Mods`: Delver HD (Workshop item 3848328436) and the code mod loader (`tools\modloader`).
  Its built mod, `dist\Workshop\HDDelver`, is what `make-test-copy.ps1 -WithHD` copies into the test game.
- `..\Delver Multiplayer`: two-player co-op (Workshop item 3855135530). It shares one level between two games,
  so a tower of floors in one level should suit it.
- Don't change either of those repositories from here.
- `C:\Program Files (x86)\Steam\steamapps\common\Delver`: the real game. Its `delver.jar` has the loader;
  `delver.jar.original` is the untouched one, which is compiled against.

## How it works, in one page

- **Side by side, looking stacked.** A Delver level is a flat grid with one floor and one ceiling per square, so
  the floors are laid side by side in one level, each lower than the one before. `Layout` says where: floor k's
  part of the map is a rectangle from (`originX[k]`, `originY[k]`), and the same local place on every floor is one
  spot above another. Origins are multiples of 17 squares, the size of the game's pieces of the map, so every
  piece belongs to one floor. The tower's parts are 51 squares wide in rows of 16; the dungeon's are bigger and
  laid in a grid.
- **Drawing.** Each floor is drawn only as a band of heights, from the middle of the slab above it to the middle
  of the slab below it. The cut is two numbers (`u_floorsLow`, `u_floorsHigh`) added to the text of the world
  shader in place, the game's or Delver HD's, and handed to `GlRenderer.worldShaderInfo`. Two empty pieces of the
  map (`FloorsHook`) sit in the game's list of pieces, which it draws nearest the eye first: the first, at the
  eye, hides every other floor's real pieces (`chunk.visible = false`); the last, far off, draws each other
  floor's pieces that fall in the view, moved into place by changing `camera.combined` around the draw, each cut
  to its own band. The picture is therefore the same whichever floor's part of the map the player stands in.
- **Things.** After the pieces, `ThingsSeen.draw` moves the eye the other way for each floor, asks the game's own
  drawing for each thing standing on a piece just drawn (`GlRenderer.Render`), and moves what that queued. Every
  thing of another floor is marked out of drawing distance for the frame, so the game never draws it off to the
  side. Before the game runs each frame, `Things.everyFrame` moves monsters, items and things in flight across
  (`Layout.crossTo`) and gives the other floors' things their turn with the player moved to the stacked spot.
- **Crossing.** Every frame, before the game moves anything, `Main.crossIfDue` checks the height of the
  player's feet. Past the crossing height, it moves the player to the same local place on the neighbouring floor,
  keeping speed, fall and facing. It keeps checking in the same frame, so one fall can cross several floors. On a
  level with links (the dungeon) a body crosses only over a hole.
- **Saving.** The game saves the level as any other. The layout is written as plain numbers beside it
  (`save\<slot>\delverfloors\`), and a loaded level with such a file is made a level of floors again.

## Build and test

PowerShell, from the repository's folder. `build.ps1` and `make-test-copy.ps1` take `-GameDir` for a game
somewhere else.

```
.\tools\make-test-copy.ps1 -Fresh [-WithHD]   # copy the game and its Java into test\game, wipe its saves, build, install
.\tools\run-test.ps1 [-Floors N] [-Level dungeon -Seed S -Rooms 0] [-Slot N] [-HDDev]
                                              # start the copy with DELVERFLOORS_TEST=1; output in test\game.log
.\tools\play.ps1 [-Seed S] [-Continue]         # for a person to play (the pit), in test\play; never give them run-test.ps1
.\tools\test-floors.ps1                       # the tower's proofs, for the game run-test.ps1 started
.\tools\stop-test.ps1                         # stop the copy run-test.ps1 started
.\tools\test-things.ps1                       # monsters, items, sound, saving: starts and stops its own games
.\tools\test-dungeon.ps1 -Seed S -Floors N    # a generated dungeon: starts and stops its own game
.\tools\test-pit.ps1 -Seed S [-Sweep|-Repeat]  # the pit (25 minutes a seed): starts and stops its own games
.\tools\test-water.ps1                        # water, lava and particles: starts and stops its own game
.\tools\test-floors-hd.ps1                    # the tower's proofs with Delver HD (after make-test-copy.ps1 -WithHD and run-test.ps1 -HDDev)
.\tools\build.ps1 [-Install]                  # compile only (and copy into test\game)
```

- **Java versions.** The mod is compiled with `javac --release 8` against `delver.jar.original`, because the
  game runs on its own Java 8. The JDK on the path is newer. It compiles for 8, but it can't run the loader, so
  the game is run with `test\game\jre-x64-windows`.
- **Test options**, as environment variables (see the top of `Main.java`): `DELVERFLOORS_TEST=1`,
  `DELVERFLOORS_FLOORS` (the tower 1 to 256, 3 by default; the dungeon 1 to 32, 8 by default),
  `DELVERFLOORS_LEVEL=dungeon` or `pit`, `DELVERFLOORS_SEED`, `DELVERFLOORS_ROOMS=0`, `DELVERFLOORS_THINGS=1`,
  `DELVERFLOORS_WATER=1`, `DELVERFLOORS_PLAY=1` (mouse, UI and health as in the game; set by `play.ps1` only),
  `DELVERFLOORS_SLOT`, `DELVERFLOORS_PORT`, `DELVERFLOORS_SHOTS`.
- **Dev server.** It answers on `127.0.0.1:47830`, never 47811, which is Delver HD's. Delver HD's own dev tools
  in a test go on 47842 (`run-test.ps1 -HDDev`). The requests are listed at the top of `DevServer.java`: the
  tower's (`/status`, `/layout`, `/place`, `/shot`, `/walk`, `/cross`, `/auto`, `/diff`, `/fps`, `/other`,
  `/limit`, `/hold`, `/thinglights`), the things' (`/things`, `/thing`, `/thingcross`, `/freeze`, `/seen`,
  `/turns`, `/hear`, `/hearrecord`, `/sounds`, `/save`, `/track`) and the dungeon's (`/dungeon`, `/map`, `/goto`,
  `/monsters`, `/doors`, `/light`, `/squares`, `/cut`), and the pit's (`/pit`, `/pitmap`, `/pitcheck`, `/pitlight`,
  `/pitthings`, `/exp`, `/deaths`, `/overlays`, `/clock`).
- **A passing run** means three things: the figures in the results file hold, `test\game.log` has no exceptions,
  and you have looked at every picture yourself. A figure alone has misled before.
- **Proving a crossing is invisible.** Picture the same eye before and after a forced crossing, standing still.
  For walks and falls, compare with the same run with crossing off (`/auto?on=0`).

## Lessons

Tests and pictures:

- `Start-Process` doesn't quote its arguments, and the repository's folder has a space in its name.
- A picture read from the screen is the last frame shown, drawn before the current job ran. Wait 60 frames or
  more after moving the player. The first picture after a long move once differed from a later one.
- The game fades in from black for about 15 seconds after a new game (`Game.flashTimer`). Pictures taken then
  differ by up to 40 from one to the next. Wait until `/layout` says `fade` is 0 or less.
- With no frame cap the game runs at thousands of frames a second, so movement per frame is tiny. Use
  `/limit?fps=60` when comparing frames of a walk.
- The game's clock moves at most a twelfth of a second a frame. When frames are slow (saving pictures), a walk or
  fall takes longer in real time, so give it more time.
- A new game gives the player a dagger, held in view and lit by the light where the player really is. Any
  difference in light between two floors' parts at a crossing shows on it. Check `/light` on both sides before
  blaming the drawing.
- A shaft seen from straight above or below is mostly its own wall close up, so pictures of a drop differ a lot
  from frame to frame. Compare with the same drop with crossing off, not with zero.
- Walking over an item picks it up: keep test items out of the player's walks.
- Frame rates swing widely when other games are running on the PC. Measure alone.
- `run-test.ps1` can't be played: it holds the view, lets the mouse go, hides the UI and mutes the sound.
- To close a game from a script as its X does, post `WM_SYSCOMMAND`/`SC_CLOSE`. `CloseMainWindow` destroys the window
  and leaves the game running without one.
- Each test script takes `-Port`, so copies of `tools` and `test\game` in folders of their own can run side by side.
  Frame rates and start-up times from such a run don't count.
- A picture taken from inside solid rock shows the shaft through the walls. Check `/squares` for `#` at the eye
  before blaming the drawing.
- A monster can stand in the way of a test's walk or fall. Try again with `/monsters?on=0` before blaming the level.

Drawing:

- The world's height is the shader's y, so the cut is on `a_position.y`. `ShaderInfo.setAttributes` keeps a
  reference to `camera.combined`, so changing that matrix before a draw moves what is drawn. Put it back after.
- The game's list of pieces of the map is drawn nearest the eye first, after the view test, so an empty piece at
  the eye (and one far off) is a hook at the start (and end) of the drawing of the level's pieces, whatever shader
  draws them. The list is made anew with each level; the hooks are put back each frame.
- Delver HD binds and ends the world shader outside the drawing, every frame. A hook on the shader's `end()` runs
  then too, with last frame's view, so the moment for the other floors must not come from the shader.
- Delver HD and the DelverHD app find shaders by their exact text. Anything another mod adds to a shader's text
  hides it from Delver HD's live settings and from F8. `FloorsProgram` follows the shader's files itself.
- A shader's numbers are remembered by the game by position, per shader (`ShaderInfo.attributeLocations`). When
  replacing a shader, clear those lists and give the values again by name.
- Holes lined up straight down can't be seen through: a column 2 wide and 6 deep shows only its walls and the
  next floor. Nest them instead, each hole a ring bigger than the one below.
- Walls are split every 1.25 squares of height, so a hole open through many floors costs many walls.
- Drawing the other floors only checks what falls in the view (`frustum.boundsInFrustum`), not what hides what. A
  floor behind a slab is still drawn if it is in the view. On a level with links, only pieces near a link are drawn.
- Pieces of the map with no open square aren't kept, so `/status` shows few pieces for a wide tower. The two
  hooks are counted too.
- Far from the map's corner, pictures differ by single pixels along texture edges after a crossing (0.048 at x
  about 700), from the precision of the numbers that place things. Mark the changed pixels before blaming light.

Light:

- A floor's colour in a picture is its texture times the light. The icy floor under plain light looks green. A
  green tint on floor B came from that, not from floor C's light leaking across, so check the light before
  blaming a leak.
- Walls and floors are lit once, when the game builds the pieces of the map. Things that move are lit every frame
  from the game's index of lights. So lights added to the index after the pieces are built light only things that
  move (`Tower.addThingLights`). They are not saved with the level.
- The game's light index numbers a square `x + 3000 * y`, so a map wider than 3,000 squares mixes up its lights.
- A shaft with no light of its own is black from both ends. Many lights close together add up and glare.

Things:

- To draw another floor's thing in place, move the eye the other way (camera position, then `camera.update()`),
  ask `GlRenderer.Render(entity)`, and move what it queued: pictures (`usedDecals`) and shadows are drawn later in
  the frame, models must be drawn at once while the eye is moved. Then mark the thing `outOfDrawDistance` so the
  game's own pass skips it, and put that back before the game's next turn: left on, it also stops the thing moving.
- `Entity.skipTick` makes the game's loop skip a thing for one frame; set it after taking its turn yourself.
- A monster only moves when the player is within 17 squares (`Monster.tick`), so a monster on another floor
  freezes unless the player is moved to the stacked spot for its turn.
- A level has tens of thousands of things. Anything done for every thing of every other floor every frame shows:
  asking the game to draw them all cost 2 ms a frame at 8 floors. Look at each thing once, and ask only for those
  on pieces that are drawn.
- Going up stairs, the game lifts the player a whole step at once and eases the eye up over about 27 frames
  (`Actor.stepUpTick`; `GlRenderer` adds `getStepUpValue()` to the eye). The frames after a step change the most,
  with or without a crossing.
- There is no greatest falling speed: a fall through many floors crosses some of them two in one frame.

Levels:

- Marking the drawing dirty (`level.rendererDirty`) empties the level's pieces; only a level marked changed
  (`level.isDirty`) builds them again. A loaded level marked only dirty is drawn with no walls at all.
- Setting a level going (`Level.init`) costs far more than the map's size: 0.7 s for the tower at 16 floors, 14 s
  at 64, 587 s at 256, and 46 s for a 16-floor dungeon. Empty rock counts. Pack floors tightly.
- The game has no `data/dungeons.dat`; the list of levels is built from the themes' `section.dat` files
  (`Game.buildLevelLayout`).
- `Level.load` makes a new, unseeded generator, so to repeat a floor call `DungeonGenerator.MakeDungeon` yourself
  and then the same finishing steps. `RoomGenerator` keeps dice of its own that can't be reached, and the
  managers for monsters, items and prefabs keep theirs (seed those by reflection).
- Generated floors drift apart unless each is chosen to line up with the one above; the level's size, and so its
  start-up time, follows the drift.

## Open questions (do not act on these unasked)

- **A crossing that is invisible with Delver HD's look on.** Delver HD would have to work out what it makes round
  the eye for each floor in view, and know the floors. That is a change in the Delver HD repository.
- **Delver HD's models, water and filter on other floors.** Not carried across yet.
- **Paths across floors.** A monster on another floor follows by sight only.
- **A way back up in the dungeon**, and stairwells there instead of holes.
- **Starting big levels faster**: the game's path finding and light for the whole map are set up at the start.
- **Doors, traps and triggers on other floors** still take their turns against the player's real place.
- **Writing in the world** on other floors is not drawn.
- **The hand-made levels** (Camp, The Well, Lost City, The Breach, the boss) are not in the dungeon's stack.
- **Multiplayer**, with Delver Multiplayer.
- **Floor width.** The tower's floors were widened from 34 to 51 squares while chasing the green tint above, and
  can probably go back to 34.
- Whether this becomes a mod of its own to play, or part of another.

## Conventions

- Commits are conventional, with scopes `floors` (the mod), `tools` and `docs`. The subject says what the player
  or the tester now sees, in plain words, lowercase, at most 72 characters. The body says why, and what was
  measured.
- Docs, comments and messages use plain words for what the player sees ("picture", "light", "floor"), not
  graphics jargon, and British spelling ("colour"). Match the style of the file you are in.
