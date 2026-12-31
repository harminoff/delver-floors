# Delver: Expeditions: notes for whoever works on it

A code mod for **Delver 1.08** (Java 8, libGDX, Steam app 249630): floors stacked one above the other in a single level, so the player walks
down a stairwell or drops through a hole to the floor below with no loading, and sees one floor from another; and an outdoor Adventure
built on that. Workshop item 3857804938, public. Players see "Delver: Expeditions", "Adventure" and "Custom Game"; the code says Delver
Floors.

Read `README.md` first. Then, before changing a part, its doc:

| | |
|---|---|
| `docs/HOW-IT-WORKS.md` | The stacking of floors, what was proved with what figures, how to run each test, what is not done |
| `docs/STATUS.md` | What is built and proved, part by part, and open questions |
| `docs/LESSONS.md` | How the game behaves where it is not obvious, and how tests mislead: **search it before working on a part** |
| `docs/OVERWORLD.md`, `STORY.md`, `CASTLE.md`, `MAZE-LAYERS.md`, `CROSSOVER.md` | One part each |

What is on `master` and not on Steam goes under "Not released yet" at the top of `CHANGELOG.md`.

## Rules that must hold

1. **No game class is changed or replaced, and no game file is changed.** The mod works through public fields,
   reflection and subclasses. The cut at the slabs is added, in memory, to the text of whatever world shader is in
   place; no shader file is shipped.
2. **No game code or art in the repository.** The decompiled game is read-only reference outside it (below). Never
   copy from it, from the game's extracted files or from other mods.
3. **The real game is never touched by a test.** Tests run only from the copy in `test\game`. Scripts read
   `delver.jar`, `delver.jar.original` and `jre-x64-windows` from the Steam install and write nothing there. The
   real saves and the Workshop folders are never read or written. Delver HD for a test is copied from its
   repository's built mod, never from the Workshop.
4. **Stop only the game you started.** `tools\stop-test.ps1` stops the one in `test\game.pid`. Ask before closing
   your own game or the DelverHD app.
5. **Without `DELVERFLOORS_TEST` the mod is a player's copy.** It asks what a new game is when Play is pressed on an empty slot, keeps the pause menu's Quit last, and leaves normal Delver alone:
   no dev server, no test settings, the drawing and path finding untouched until a custom game is played (`Main.needed`),
   Steam achievements held back only during one, and never a custom game outside the menu's three slots, but for the co-op run
   this PC hosts (Delver Multiplayer's slot 20): that is a custom game when the last game begun from the menu was one (`Coop`).
6. **Build output stays out of git**: `test\`, the compiled classes, `dist\`, every `build\`. Commit only when
   asked. Ask before each push and each Workshop upload, and before changing who can see either.
   **"Ship it"** from the maintainer is that yes for the work in hand: commit it, push it, open a pull request to `master`, merge it once
   the build and the tests for what changed pass, bring the main checkout level if it is clean and on `master`, and
   tidy up the branch. Make the sensible choices yourself and say what they were. It is not a yes to a Workshop
   upload, to changing who can see anything, or to anything else that cannot be undone: ask for those.

## Where things are

All of the mod is in `mod\DelverFloors\src\delverfloors\`.

| File | What |
|------|------|
| `Main.java` | Started by the loader. Starts the test game, puts in the tower or the dungeon (or takes back a saved one), moves the player between floors (`crossIfDue`). The settings are listed at its top. |
| `Layout.java` | Where each floor is: its part of the map, its slab and crossing heights, the links between floors, and which floors share a storey (`withStoreys`: they cross anywhere and are drawn together). The one rule for crossing (`crossTo`), each floor's band (`bandLow`, `bandHigh`), how far to move things (`shiftX`, `shiftY`), and what to draw (`mayShow`). `Layout.now` is the level being played. |
| `Tower.java` | Builds the test tower: heights, holes, stairwells, looks, lights, and the lights for things that move. |
| `Layers.java` | The layers test (`DELVERFLOORS_LEVEL=layers`): a stack of thin layers (`DELVERFLOORS_FLOORS`, 1 to 64), each a passage high, crossing anywhere, round a well with galleries, bridges crossing each other and ramps between layers; laid as the weave is; `/layers`. |
| `Weave.java` | The weave test (`DELVERFLOORS_LEVEL=weave`): storeys (`DELVERFLOORS_FLOORS`, 1 to 128) of a floor with a gallery layer, a passage over another and a bridge over a tall room, joined by a stair and a hole, laid as columns of open spaces and cut into parts. `docs/CROSSOVER.md` has the plan and the proofs. |
| `Dungeon.java`, `DungeonTests.java` | A stack of the game's generated floors joined by holes, and its dev requests (map, walker, figures). |
| `Pit.java`, `PitTests.java` | The pit, and its dev requests and checks. `Finishing.java` has the game's finishing steps, shared with the dungeon. The orb's place (`placeBoss`) and the way out (`placeExit`) are in `Pit`. |
| `PitCaverns.java` | Our caverns, big rooms made from the seed as natural rock: a chasm, a sinkhole, a vault. In the pit, the maze and the dungeon. |
| `Escape.java`, `EscapeTests.java` | The pit's escape: the chase while the orb is carried, the game's Steam achievements held back, the mod letting go after the win (`leftThePit`); its dev requests. |
| `Settings.java`, `FloorsMenu.java` | What the player can choose (written beside each level); the game's Play on an empty slot made to ask what the new game is (Delver, Adventure, Custom Game), and the Custom Game window. |
| `PauseMenu.java` | The game's pause menu with Quit kept last, under other mods' buttons, and a Quest log button during an Adventure. |
| `PadWindow.java`, `Pad.java` | What every window of the mod is made from: the controller's and the arrow keys' turn, the gold frame round what is chosen, small words at two dots or more, drawn smaller where there is no room; and whether a controller is in use, its buttons' names, the button for the quest log; `/pad`. |
| `Loading.java`, `FloorsPaths.java` | The loading screen and bar (work says how far it is: `part`, `floor`, `at`); the game's path finding set up quickly, the same places and ways (`/paths`). |
| `Maze.java` | The downward maze: planned whole, then built. From `Settings.maze` 4, weave crossings (`Crossover`, `layCrossovers`) and two parts a floor (`upperParts`); from 5, bridges and galleries in rooms (`layRoomCrossings`, `layBridge`, `layGallery`); `/crossovers`. |
| `MazeLayers.java` | The plan of a maze in thin layers (`docs/CROSSOVER.md`, `Settings.maze` 6): rooms, wells, ramps, the way to the orb laid first as a spine that climbs and drops, the maze grown off it, nothing allowed to skip a climb, every place got to leading back; from the settings alone, swept outside the game by its `main`; `/mazelayers` (with `places=1`, where things are). |
| `MazeLayersBuild.java` | The maze in thin layers built from its plan: columns of open spaces cut into a part a layer, the game's torches by its markers (copied into a part that shares their squares), the orb and door; each layer finished as the maze's floors are (monsters, loot, decoration, traps), the game's rooms (`piece`, two layers high, tried until their ways in join on foot) and our caverns (`cavern`) in their slots, doorways and doors (`cutDoorways`, `hang`), and the rooms furnished by `MazeSets` (`Sets`, the layer's squares as it asks for them). |
| `CastlePlan.java`, `Castle.java`, `CastleRooms.java`, `CastleSets.java` | The castle: planned from the settings alone (storeys, suites, towers' stairs, halls, doors; swept by its `main`), built as the maze is with a picture to each face of its thin walls, and the game's hand-made rooms put in the plan's places for them (their outer ring is the shared wall), its own rooms' walls, floors and furniture (`MazeSets`' and its own), and in the story's castle the undead in place of the game's monsters (`theDead`); `/castle`, `/gamerooms`. |
| `MazeShape.java`, `MazeSets.java`, `MazePieces.java` | The maze's squares (rooms' shapes, kinds of passage), its furnished rooms (reaching its grid through hooks a subclass gives for the maze in layers), and the game's own rooms put in it. |
| `Goal.java`, `Ways.java`, `GoalTests.java` | The orb and exit in any style, the ways chasers are led along (in a maze in layers, by a walk over its plan: `Ways.OfLayers`), and `/goal`. |
| `ThingsLights.java` | Other floors' moving lights (the orb's glow) lighting their floors as they are drawn. |
| `FloorsWater.java`, `ThingsEmitters.java`, `ThingsTileSounds.java`, `WaterTest.java` | Other floors' water and lava, particles and their sounds, and the test's own. |
| `FloorsMap.java`, `FloorsMapPage.java` | The player's map: the game's page swapped for one of a floor at a time, the marks on it, the corner map; in thin layers the layers above and below faint, and a tall space seen on every layer it reaches, ramps' marks numbered with the layer they lead to; `/floorsmap`. |
| `FloorsWalked.java` | In thin layers, which squares the player has walked, washed red on the map; kept in a hidden trigger, so saved with the level. |
| `ThingsDeaths.java` | Which monsters died and which gave experience. |
| `FloorsProgram.java`, `FloorsHook.java` | The cut at the slabs in whatever world shader is in place, and two empty pieces of the map in the game's list that hide the other floors' real copies and draw them moved. |
| `SightLines.java` | Which squares of each floor can be seen from the eye, worked out each frame by lines through the stacked columns of open space; the only ones drawn (`FloorsProgram`, `Layout.mayShow`, `ThingsSeen`), and what lies still far from them takes no turns (`rests`); `/cut`. |
| `Things.java` | Other floors' monsters, items, things in flight and sounds: crossing, their turns with the player moved to the stacked spot, sight across floors. |
| `ThingsSeen.java` | Draws the other floors' things in place. |
| `ThingsSound.java`, `ThingsSave.java`, `ThingsTest.java`, `ThingsDev.java` | Sound figures, saving the layout beside the game's save, the test's own monsters and items, and their dev requests. |
| `ThingsReach.java` | A blade's blow across the line between two floors, struck again where its target is. |
| `Overworld.java` | The trial's outdoor level: the entrances (the game's warps), what is behind each (`behind`), coming back out; `/overworld`, `/enter`, `/leave`, `/land`, `/landcheck` (water above its banks, heights and things near a place). `Main.install` puts a level of floors in behind an entrance. |
| `OverworldLand.java`, `OverworldTown.java` | The outdoor level made from its seed: heights, the town's site, entrances by rings of walking distance and the sealed ones far out, ruins and places of interest with their caches, the kinds of land, roads, trees and props; and the town: its ground, streets, 14 buildings with their insides (our own shapes, `meshes\dfo`, and boxes unseen that stop a body), gardens, stalls, lights, the elder and the traders, its places written in a hidden trigger (`dfo-town`: `kind|building#house|x|y|fx|fy`) for the folk; `light` puts evening's or night's light on its roofs. |
| `OverworldFolk.java` | The town's 21 folk and beasts: who they are, their rounds, what they say at each act of the story, their ways (a grid of four places to a square), indoors while the looters are about, the forge's clang, Old Tam's guitar, the hearths' flames; not saved, made anew each time; `/folk` (`say=NAME`, `ways=1`: places with no way to them). |
| `OverworldCamp.java` | The fire in the town's square and who sits round it, by the places the game's Camp level gives them: the game's people by its names (`Guitar`, `Joff`, `Magi`, `Samson`; the elder is `OverworldTown`'s), logs, crates, a candle; their words at each act, and with looters about (`OverworldFolk.stage`, `danger`); three of them gone to the castle after the ending (`leave`). The fire is made one to rest by in `OverworldDeath`. Saved with the land; `/camp` (`say=N`). |
| `OverworldRegions.java` | The land's regions: a jittered site in each cell of a grid, every square in the region of the nearest (measured from a place moved by noise, so borders wave), each region's kind (the town's meadow, highland under the mountains, the rest shared out by climate) and its own seed for trees, pines and stones. |
| `OverworldOpenings.java` | The sealed entrances opened as quests are done (rocks taken away, the game's warp put in, the board and the elder's chain told), a finished place fallen in to lead somewhere new, the elder's news; its record in a hidden trigger; `/openings`. The four near the town are shut the same way until the event (`shut`, `openNear`), and the count for the far ones begins there. |
| `OverworldCreatures.java` | The beasts outdoors: lairs of spiders, slimes, bats, worms, floating eyes and vampire bats where each would live, their creatures named by their lair; the elder's first three lairs chosen here (the nearest that don't fly, at level 1, three in the very first); fliers kept within a blade's reach of the ground (`keepLow`); the game's spawner off; `/fliers`. The lairs are chosen with the land and filled at the event (`Plan`, `wake`), those near the town held back until the elder has told of it (`hold`). |
| `OverworldStory.java` | The Adventure's story (`docs/STORY.md`): its record in a hidden trigger (`story 1|act|rested|stage`) and on the player, `act()`; the ground's trembling before the day (`trembles`; `/story?tremble=1`); the day the ground splits (`choresDone`, `event`, `split`, `raid`: shaking, sky, fog, looters), a step at a time and kept in the record; places laid to rest (`rested`); the looters (`watchLooters`, `calm` on a waking); the ending (`ending`: the sky cleared, the card, the castle ours; called as the last task, or with no castle the last place, is paid for), how many places the land has (`places`); `/story` (`event=1` or `2`, `looters=kill`, `rest=K`, `end=1`). |
| `OverworldScene.java` | The castle's rising watched: the player's eye turned to it and held there by the game's cutscene eye (no words, hand or display drawn), the keys taken meanwhile, and given back once it stands; `/story` gives `scene`, `sceneLasted`. |
| `OverworldKit.java` | What a new Adventure is begun with: nothing, for either player the game makes (`begin`: pack, worn things, gold, known potions, level); the worn dagger the elder lends a player with no blade (`lend`); what the player has, for `/story`. |
| `OverworldStore.java`, `OverworldStoreWindow.java` | Room for what is found: the pack's places as the story goes (`pockets`), Bran the smith and his price, the strongboxes in the square and before the castle's gate (the game's crate and trap plates), what is stored (kept on the player as text, each thing checked to come back the same), what a quest asks of it (`holds`, `count`); and its window, a click to move a thing; `/store` |
| `OverworldWood.java` | The story's first jobs in the land: the woodlot (the game's `Breakable` as trees that leave a log), the pond and its slimes (`dfo-lair-pond-at-...`), the five jobs put before the elder's chain (`chores`, `chore(q)`), the last one's stone tablet (`tablet`) and where it lies (`site`: `dfo-castle-site`, or the nearest place of interest 30 squares' walk off); `/chores`. |
| `OverworldCastle.java` | The castle outdoors: its hill (found, cut flat and kept clear; `main` sweeps seeds outside the game), the old stones, the castle (walls, towers, a keep and roofed halls with no court, a door at the back of the gate's arch), what stands at each stage worked out from its record alone, the rise, the wards, the gate and the warp to the castle behind it; `stage(game, n)` for the story; its lord and his guard (`lord`), and the castle ours after the ending, its folk before the gate (`ours`, `furnish`, `folkSpeak`); its record in a hidden trigger; `/keep`. |
| `OverworldBoard.java`, `OverworldBoardWindow.java` | The town's notice board: three notices at a time, a new one for each paid (clear, kill, deep, gather, rescue, deliver), each with its poster, reason and item; shut until the elder opens it; its record in a hidden trigger; the hermit's camp, the gathering grounds, the lost townsfolk; and its window in play; `/board`, `/boardtake`, `/boardwindow`, `/hermit`, `/questgather`, `/questfind`. |
| `OverworldRewards.java` | What quests pay besides gold: one of the game's items, picked for the player as they are (a step better than their best of the kind, by the reward level of the player and the place), the first of a kind near the weakest of the level (`FIRST`), two things in one reward (`also`, written A+B), a weapon given put in an empty hand; the townsfolk who pay in each kind; `/rewards` (with `sweep=1`, a made-up run through levels 1 to 12 checked). |
| `OverworldSpar.java` | For tests only: a fight fought out by a plain hand that never steps back, with what the player has or is given, to say whether it is enough; and the best of the pack put on (`wear=1`); `/spar`. |
| `OverworldLog.java` | The quest log, opened with J (View on a controller), in three pages (Current, Done, Deeds), and a fourth, Story, in an Adventure with one: the tasks in hand in full and how far they have gone, the quests done, the player's deeds and the game's own figures; kept on the player beside the tasks; `/questlog`. |
| `OverworldTrack.java` | The tasks in hand on screen while playing, at the top left, in the game's own screen stage (`Game.ui`); `/questtrack`. |
| `OverworldQuests.java`, `OverworldQuestWatch.java` | The elder's chain of quests (a kill, a deep or a slay in each place, then its fetch), his story, starter gifts and items, his talk and his record; the task in hand kept on the player (`seenMessages`), kills counted in the named place, monsters put in to make up a kill, or other or fewer monsters asked for when that can't be, the elder's task and the board's notice watched at once; `/quests`, `/talk`, `/takething`, `/questkill`, `/questdeep`, `/questsave`. |
| `OverworldDeath.java` | What a death is in an Adventure: the three rules, the fires rested by, what is left where the player fell and taking it back, waking, a place's monsters written down and brought back; `/death`, `/die`, `/rest`, `/lost`. |
| `OverworldReach.java` | Where a body can walk to in a level laid flat (outdoors, or one of the game's own), by half squares round everything solid: `town` (from the elder), `walk`, `near`, `nearest`, `farthest`, `way`. Anything a quest puts down is asked of it. |
| `OverworldDoors.java` | The door in each cave mouth, by what is behind it (a cellar's, a barred one, a mine's, one banded with iron), its frame, the steps behind it going down into the dark, and the mouth's torches; and the castle's gate's (`gate`); `/mouthdoors`, `/use`. |
| `OverworldFooting.java` | How high the ground is under somebody (the highest under their breadth), and anybody found sunk in it stood up; `/standing` (`sink=1`). |
| `OverworldTrail.java` | The trail to the hermit's camp: laid from the town's gate with the shortest way, worn earth hardly brighter than the grass, a signpost outside the gate, the words for the way (`directions`), its record in a hidden trigger (`dfo-trail`), what is wrong with it (`wrong`, read by `/finishable`). |
| `OverworldSweep.java` | For tests only: many lands made one after another, and each one's tasks by direction and distance, its trail and its people; `/lands?from=S&n=N` (start the game again after it). |
| `OverworldFinish.java` | That a quest can always be finished: things to gather counted by whether they can be walked to, moved or made up (`supply`), strayed beasts sent back (`home`), a kill's count set right, a keepsake put again (`keepsake`), the words on screen for how far off the nearest is (`hint`); `/finishable`. |
| `Coop.java` | What Delver Multiplayer calls, by name, to share a level of floors with any number of players. `tools\coop-pair.ps1` runs two to four games. |
| `QuickStart.java` | For tests only: a game ready in 4.5 s and not 27 (no asking for controllers, no fade from black). |
| `DevServer.java` | The test requests, all listed at the top of the file. |

Elsewhere in the repository:

| Path | What |
|------|------|
| `mod\DelverFloors\java\main.txt` | Names `delverfloors.Main` for the loader. The compiled classes go beside it (git-ignored). |
| `docs/MAZE-LAYERS.md` | The maze in thin layers (`Settings.maze` 6): what it is, how to run it, the code, what is proved, what is weak and what is left. Start there before touching `MazeLayers*`. |
| `docs/OVERWORLD.md` | Two trials (2026-12-17): the game's own unfinished overworld (broken, not built on), and the outdoor level of our own that followed (`Overworld.java`), then its land, town and quests: what works, what is weak, what is not done. |
| `docs/STORY.md` | The Adventure's story: its four acts and ending, the first jobs, lands that lack something, how it is built and what the rules of death ask of it. What was found building it is in `docs/OVERWORLD.md`, thirteenth to twenty-third steps. |
| `docs/CASTLE.md` | The castle: what it is, how to run it, the code, what is proved, what is weak. |
| `tools\town\`, `tools\make-town.ps1` | Draws the town's pictures and makes its shapes (Python with Pillow) into `mod\DelverFloors` (`dfo_*.png`, `meshes\dfo`, `data`), which are in git: run only after changing the scripts. The townsfolk and beasts come from `folk_art.png`: drawn by `folk.py`, redrawn in the manner of the game's people by a model on this PC (`redraw.py draw`, `read`, `keep`; its docstring says how), the tries kept named in `picks.json`; `steps.py` makes the people's walk out of three pictures; `beasts.py` draws the hens, dog and cat and makes their walks and rests out of six (`redraw.py beasts`). |
| `setup\`, `workshop\`, `CHANGELOG.md` | The setup launcher the launch lines of players from before Harminoff's Mod Loader run (from Delver Multiplayer; `setup\loader` must match Delver HD's, see its `FROM.txt`); the Workshop page, with `UPLOAD.md` the steps. Its pictures are of the test game, the one exception to rule 2. |
| `tools\` | `package-workshop.ps1`, `upload-workshop.ps1`, `build.ps1`, `make-test-copy.ps1`, `run-test.ps1`, `stop-test.ps1`, `play.ps1` (to play it), `check.ps1` (what to run after a change), and the proofs it picks from: `test-floors.ps1` (the tower, any number of floors), `test-things.ps1`, `test-dungeon.ps1`, `test-pit.ps1`, `test-escape.ps1`, `test-styles.ps1`, `test-water.ps1`, `test-floors-hd.ps1`, `test-overworld.ps1`, `test-death.ps1`, `test-layers-things.ps1`, `test-maze-layers.ps1`. |
| `test\` | Git-ignored: the game copy (`test\game`), its output (`test\game.log`), pictures and figures (`test\shots`). |

Outside the repository. The sister repositories are looked for beside this one (`tools\find-repo.ps1`):

- `doom-delver`: its `tools\setup-reference.ps1` makes `reference\delver-decompiled` on your own PC, the decompiled game and the source of
  truth for how it works. Check every signature there. Read only.
- `delver-texture-mods`: Delver HD (Workshop item 3848328436) and the older code mod loader (`tools\modloader`).
  Its built mod, `dist\Workshop\HDDelver`, is what `make-test-copy.ps1 -WithHD` copies into the test game.
- `delver-multiplayer`: co-op (Workshop item 3855135530). From its 0.6.0 it shares a level of floors (its `Floors.java`).
- `delver-mod-loader`: the loader players have. Its `docs\DESIGN.md` has the rules all six repositories share.
- Don't change any of those from here.
- `C:\Program Files (x86)\Steam\steamapps\common\Delver`: the real game. If it has an older loader in `delver.jar`,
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
.\tools\play.ps1 [-Level L -Seed S] [-Continue] # for a person to play, in test\play: the main menu with nothing given; never give them run-test.ps1
.\tools\check.ps1 [-Plan|-Only a,b|-Seed S|-Wide|-All|-List]  # after a change: what it can break, and only that (below)
                                              # the scripts under it, one at a time, to work on one of them:
.\tools\test-floors.ps1                       # the tower's proofs, for the game run-test.ps1 started
.\tools\test-layers-things.ps1               # monsters and items in the layers test: starts and stops its own game
.\tools\test-maze-layers.ps1 [-Parts goal,...] [-Most N]  # a maze in layers, for run-test.ps1 -Level maze -Settings 'maze=6' [-Floors F]
.\tools\stop-test.ps1                         # stop the copy run-test.ps1 started
.\tools\test-things.ps1                       # monsters, items, sound, saving: starts and stops its own games
.\tools\test-dungeon.ps1 -Seed S -Floors N    # a generated dungeon: starts and stops its own game
.\tools\test-pit.ps1 -Seed S [-Sweep|-Repeat]  # the pit (25 minutes a seed): starts and stops its own games
.\tools\test-escape.ps1 [-Seed S -Floors N]   # the pit's orb, door, chase, save and win (one pit; -Runs 1:8,9:8,... for several)
.\tools\test-styles.ps1 -Level maze|castle|pit|dungeon [-Seed S -Floors N -Settings 'a=b;c=d'] [-Parts goal,stairs,map,escape]  # any style, any settings
.\tools\test-water.ps1                        # water, lava and particles: starts and stops its own game
.\tools\test-overworld.ps1 -Seed S [-Parts land,chores,event,chain,ending,board,save,openings,castle,store,finish] [-Settings 'death=safe'] [-Player bare]  # the outdoor level, its town, quests and entrances (20 minutes whole): starts and stops its own games
.\tools\test-death.ps1 -Seed S [-Parts own,floors,castle,dying,safe,one] # an Adventure's rules of death (a minute or two a part): starts and stops its own games
.\tools\test-floors-hd.ps1                    # the tower's proofs with Delver HD (after make-test-copy.ps1 -WithHD and run-test.ps1 -HDDev)
.\tools\build.ps1 [-Install]                  # compile only (and copy into test\game)
```

- **After a change: `.\tools\check.ps1`, once, when the change is done.** It reads what has changed since `master`, picks the few
  checks that change can break, runs them four at a time in copies of the game of their own (`test\lanes`), and says `passed` or
  `FAILED` for each. Most changes take 2 to 5 minutes. While working, build and look at the one thing being worked on; don't
  test after each edit. The rest of the rules:
  - After a fix, run it again: only what failed, or what the fix touched, is run. Nothing after a change to docs, a commit, or a
    merge that brought nothing near it: what passed on the same code is remembered (`test\check\passed.json`).
  - One seed is enough. Another (`-Seed`) only for a fault found on it, or a change to what the seed makes (the land, a plan),
    and then the one check that shows it, not all of them.
  - Don't run the `test-*.ps1` scripts whole or one after another. `-Only name,name` runs checks by name, `-Plan` says what would
    be run and for how long, `-List` lists them all. `-Wide` adds the checks further from the change, for one to what many things
    rest on. `-All` (about 20 minutes), the big sizes (64 floors: 44 minutes) and many seeds: only when the maintainer asks, or before a
    Workshop upload.
  - If what is to be run comes to more than 10 minutes, say so and why before starting it.
  - A new source file goes in its `$covers`, a new part of a test in its `$checks`. It says so when a file is in neither.
  - By hand still: the menus and a player's copy (`/menu`, and the lessons), co-op (`coop-pair.ps1`), Delver HD if the shader changed
    (`test-floors-hd.ps1`), and frame rates, which mean nothing with other games running (`test-floors.ps1`, `test-water.ps1`,
    `test-things.ps1 -Parts cost`).
- **Not tested any more** (2026-12-25): the weave test, the layers test itself, and `Settings.maze` 4 and 5, which no player can choose.
  Their scripts (`test-weave.ps1`, `test-weave-things.ps1`, `test-crossover.ps1`, `test-layers.ps1`) are in git at `81207aa`,
  should that work be taken up again. `test-layers-things.ps1` stays: it proves monsters and items in thin layers, which the Layered Maze is.
- **Java versions.** The mod is compiled with `javac --release 8` against `delver.jar.original`, because the
  game runs on its own Java 8. The JDK on the path is newer. It compiles for 8, but it can't run the loader, so
  the game is run with `test\game\jre-x64-windows`.
- **Test options**, as environment variables (see the top of `Main.java`): `DELVERFLOORS_TEST=1`,
  `DELVERFLOORS_FLOORS` (the tower 1 to 256, 3 by default; the dungeon 1 to 32, 8 by default),
  `DELVERFLOORS_LEVEL=dungeon`, `pit`, `maze`, `castle`, `overworld`, `weave` or `layers`, `DELVERFLOORS_SETTINGS="a=b;c=d"`, `DELVERFLOORS_SEED`, `DELVERFLOORS_ROOMS=0`, `DELVERFLOORS_THINGS=1`,
  `DELVERFLOORS_WATER=1`, `DELVERFLOORS_PLAY=1` (mouse, UI and health as in the game; set by `play.ps1` only),
  `DELVERFLOORS_SLOT`, `DELVERFLOORS_PORT`, `DELVERFLOORS_SHOTS`, `DELVERFLOORS_WINDOW=1280x800` (the window's size).
- **Dev server.** It answers on `127.0.0.1:47830`, never 47811, which is Delver HD's. Delver HD's own dev tools
  in a test go on 47842 (`run-test.ps1 -HDDev`). The requests are listed at the top of `DevServer.java`: the
  tower's (`/status`, `/layout`, `/place`, `/shot`, `/walk`, `/cross`, `/auto`, `/diff`, `/fps`, `/other`,
  `/limit`, `/hold`, `/thinglights`, `/movinglights`, `/god`: the player can't be hurt), the things' (`/things`, `/thing`, `/thingcross`, `/freeze`, `/seen`,
  `/turns`, `/hear`, `/hearrecord`, `/sounds`, `/save`, `/track`) and the dungeon's (`/dungeon`, `/map`, `/goto`,
  `/monsters`, `/doors`, `/light`, `/squares`, `/cut`), and the pit's (`/pit`, `/pitmap`, `/pitcheck`, `/pitlight`,
  `/pitthings`, `/exp`, `/deaths`, `/overlays`, `/clock`), and the escape's (`/escape`, `/boss`, `/takeorb`,
  `/useexit`, `/chase`, `/look`). Jobs run only in the level of floors, except those marked to run anywhere
  (`/escape`, `/useexit`, `/shot`, `/menu`), which see the game's ending too. `/menu` works the menus by mouse and key
  (the Custom Game window too), `/goal` walks any style from start to orb to exit (`at=F` lists a floor's squares not walked; `/squares?roofs=1` gives roofs), `/mazemap` draws the maze, `/paths` compares
  the quick path finding with the game's.
- **A passing run** means that `check.ps1` says passed (the figures hold, no exceptions in the game's output), and, for a change to
  how something looks, that you have looked at the pictures of it yourself. A figure alone has misled before.
- **Proving a crossing is invisible.** Picture the same eye before and after a forced crossing, standing still.
  For walks and falls, compare with the same run with crossing off (`/auto?on=0`).

## Conventions

- Commits are conventional, with scopes `floors` (the mod), `tools` and `docs`. The subject says what the player
  or the tester now sees, in plain words, lowercase, at most 72 characters. The body says why, and what was
  measured.
- Docs, comments and messages use plain words for what the player sees ("picture", "light", "floor"), not
  graphics jargon, and British spelling ("colour"). Match the style of the file you are in.
