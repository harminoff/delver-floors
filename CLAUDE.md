# CLAUDE.md

Delver Floors is a test of one idea for [Delver](https://store.steampowered.com/app/249630/Delver/) 1.08 (Java 8,
libGDX): floors stacked one above the other in a single level, so the player walks down a stairwell or drops
through a hole to the floor below with no loading, and sees one floor from another. It is a code mod, started by
the code mod loader. This file is the orientation for a new session. The depth is in `README.md`: the idea, what
was proved with what figures, how to build and run, and what is not done. Read it before changing anything.

## Where it stands (2026-12-20)

- **Released: 0.3.1 as Delver: Expeditions** (2026-12-18; 0.3.0 the same day), after 0.2.0 as Custom Game (2026-12-17, from `master` `144323a`). Steam Workshop item **3857804938**, **public** (Steam's own answer, 2026-12-26; an upload goes to its subscribers at once); the code is in the private GitHub repository
  `harminoff/delver-floors`. Without `DELVERFLOORS_TEST` the mod is what a player has (README, "The Workshop"); with it, a test.
- **On `master`, not on Steam yet** (2026-12-19): big rooms and our caverns in every level of floors, and the fixes
  listed under "Not released yet" in `CHANGELOG.md`. Upload only when the user asks.
- **Four kinds of level.** The test tower (`Tower`, built by hand, 1 to 256 floors, 3 by default) and a stack of
  the game's own generated floors (`Dungeon`, `DELVERFLOORS_LEVEL=dungeon`, 1 to 32 floors, 8 by default, joined
  by holes only), and the pit (`Pit`, `DELVERFLOORS_LEVEL=pit`, 1 to 16 floors, 8 by default): random rooms round an
  open shaft, made to show the idea off. And the maze (`Maze`, `DELVERFLOORS_LEVEL=maze`, 1 to 16 floors, 8 by default). All are described to the rest of the code by one `Layout`.
- **The tower is proved from 1 to 64 floors** by one script (`test-floors.ps1`): each floor seen from its
  neighbours, crossing invisible standing still, walks and falls like the same runs with crossing off. 256 floors
  build and run, and start in a moment since `FloorsPaths`.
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
  Big rooms (2026-12-19): pieces that go well past a floor's band (a chasm, a sinkhole, a tall cavern), one or two a
  floor, are chosen first and kept whole, the next floor giving up that slot (`Pit.planBig`, `giveUp`), and drawn to
  their own heights (`Layout.pieceBands`); the game's pits stay deadly. Most are caverns of our own made from the seed
  (`PitCaverns`: a rift with bridges, a sinkhole with a ramp, a vault with a shelf), the rest the game's or other mods'.
  The same caverns go full depth in the maze (`Maze.layCaverns`) and the stacked dungeon (`Dungeon.caverns`).
- **The pit has the game's goal**: the orb and a boss on the bottom floor (the game's boss marker), the game's exit
  door by the start (`ExitTile`: stuck without the orb, the game's win and ending with it), and a chase of the
  game's undead while the orb is carried (`Escape`; the game's own spawner can't work in a level of floors). Proved
  with `test-escape.ps1` on seeds 1, 9 and 47 at 8 floors, seed 5 at 2 and seed 11 at 1, including chasers put on
  the bottom floor 8 to 14 steps from the way that climb to the player (4 of 4 on each pit in the last run; earlier
  runs failed on seeds 9, 47 and 5, and the README says why). The boss fight is one blow from the test server.
- **Water, lava and particles** show on other floors (`test-water.ps1`).
- **The generated dungeon** was run with 3, 8 and 16 floors. Its ways down are holes with no way back up.
- **The maze has rooms and set pieces**: furnished rooms of 30 kinds, the game's own hand-made rooms, and passages of
  many kinds, and our caverns reaching through the floors (`Settings.maze` 3, the lowest there is:
  1 and 2, the first ways, are gone, and a game saved with one is not kept as it was).
- **Passages over and under each other** (`CROSSOVER.md`): a plan for the maze, and its first step proved by the weave
  test (`Weave`, `test-weave.ps1`): one floor with a gallery layer, a passage over another and a bridge over a tall
  room, crossing invisible on every ramp and in a fall off the bridge. Its second step, the `Layout` changes (a storey of
  two parts crossing anywhere, in a level with links), is proved on storeys of it up to 128 (256 parts), joined by stairs
  and holes. Monsters and items on it are proved too (`test-weave-things.ps1`): seen, crossing, falling, chasing over and
  under and between storeys, sight and blows across a deck. In the maze, `Settings.maze` 4 (on trial, not the default):
  weave crossings, each floor two parts (`Maze.partOf`, `upperOf`), the chasers, map and `/goal` counting storeys;
  proved with `test-crossover.ps1` and `test-styles.ps1 -Settings 'maze=4'`. `Settings.maze` 5 (on trial): bridges across
  rooms and galleries along their walls, out through the end wall or ending at it with a cache (`Crossover.kind`,
  `layRoomCrossings`); proved the same way on seeds 1, 3 and 9. Windows across heights are next.
- **Thin layers** (2026-12-20, branch `feat/thin-layers`, not merged; `CROSSOVER.md`): another way to passages over and
  under each other, one stack of layers each a passage high, any two neighbours crossing anywhere, ramps between them.
  The layers test (`Layers`, `DELVERFLOORS_LEVEL=layers`, 1 to 64 layers, 1.7 apart) is proved at 6, 16 and 64
  (`test-layers.ps1`), monsters and items on 6 (`test-layers-things.ps1`).
- **A maze in thin layers**, `Settings.maze` 6, the Custom Game window's **Layered Maze** and the maze behind an Adventure's
  entrances (2026-12-20; one gone into before keeps its way): **`MAZE-LAYERS.md` is its doc**: what it is,
  how to run it, the code, what is proved, and the list of what is left. Steps 1 to 5 of its plan are done (planned by
  `MazeLayers`, built by `MazeLayersBuild`, chased by `Ways.OfLayers`, mapped a page a layer, with monsters, loot, the
  game's rooms, our caverns and furnished rooms), proved at 16 and 32 layers (`test-maze-layers.ps1`,
  `test-styles.ps1 -Settings 'maze=6'`). Step 6, played, has begun: merged, in the menu and the Adventure, played by the
  user; a player's copy and a release are next. Weakest: fliers coming down in the chase. Its passages are dressed and it has two to four times the monsters (2026-12-20).
- **The castle** (2026-12-21, not released, its first version tried by the user; `Castle`, `DELVERFLOORS_LEVEL=castle`, 1 to 16 floors, 8 by
  default; the Custom Game window's **The Castle**): a keep packed with rooms that share their walls, with no passages, each floor
  a storey with a use (`CastlePlan.STOREYS`), stairs in its corner towers, halls two floors high, and the game's hand-made rooms about three quarters of each floor (`Settings.castle` 4;
  1 to 3, the first ways, are gone). **`CASTLE.md` is its doc.**
  Proved with `test-styles.ps1 -Level castle`. It is gone up (2026-12-22), in a Custom Game and in the story: the start and the way out on the
  lowest floor, the orb on the highest, so the player with it goes down. Floor A is still the highest.
- **Only what can be seen is drawn** in any level of floors (`SightLines`, 2026-12-21, not on Steam yet): lines from the eye
  through the map's squares, stopped by rock, slabs and shut doors. The Layered Maze went from 291 frames a second to 663, the
  Downward Maze 286 to 834, the stacked dungeon 631 to 925, the pit 403 to 610 (README, "Drawing only what can be seen").
- **The map shows a floor at a time** in any level of floors, with other floors' pages, marks for the ways, holes, exit and
  orb, and a corner map of the player's own floor.
- **Co-op** (0.2.0, with Delver Multiplayer 0.6.0): a new co-op run is a custom game when the last game its host began from
  the menu was a Custom Game (`Coop`; `DELVERFLOORS_COOP=0` switches it off). Tried with two and three games on one PC, never over Steam; with
  the host carrying the orb, four of five runs reached the ending and the fifth's cause was not found.
- **The mod is called Delver: Expeditions** for players (from 0.3.0). A new game starts as in the game: choose an empty slot
  and Play, and a window asks what it is (`FloorsMenu.NewGameWindow`): **Delver** as it comes, an **Adventure** (the outdoor
  level, a run of its own, a new seed each time) or a **Custom Game** (a one-off level of floors, set and started in its own
  window). What was begun last is chosen first (`Settings.start`). The game's Play keeps working for saved games: ours stands
  in front of its listener. The launch line's jar and the log files keep their old names.
- **The pause menu keeps Quit last** (`PauseMenu`), under other mods' buttons, with a Quest log button during an Adventure.
- **Every window works with a controller, and can be read at 1280 by 800** (2026-12-26, `feat/use-mod-loader`, not on Steam yet; README, "A
  controller, and a small screen"): all are made from `PadWindow`, the quest log opens with View, words name the button in use (`Pad`). Tried with
  the test server's presses (`/pad`), never with a real controller or on a Steam Deck.
- **Players set up through Harminoff's Mod Loader** (2026-12-26; its plan is `..\Delver Mod Loader\PLAN.md`), once for all the user's mods, with no
  launch line. `setup\CustomGameSetup.jar` stays in the item for good: older launch lines name it. The loader's id goes in
  `workshop\loader-id.txt`; nothing can be uploaded while it is empty.
- **An outdoor level with dungeons behind entrances**, the Adventure (`Overworld`, `DELVERFLOORS_LEVEL=overworld`, or the Adventure
  button): 170 squares a side under the game's sky, in regions (Voronoi cells, about 22 squares across, wavy borders) of
  meadow, forest, marsh, highland and blight, each shaping its heights and plants, with crags, a river and mountains at
  the edge; a town (in a meadow) with an elder and four of the game's shops; a place of interest in each region where it
  fits (the ruined watchtower on a highland peak, a woodsman's camp in a forest clearing, a shrine by marsh water,
  standing stones, a cairn, a burned altar, an old mine), each with a cache to break; roads, and four cave mouths by
  walking distance from the town (one of the game's dungeons, a maze, a pit, a stacked dungeon), and four more far out
  sealed by fallen rock, one opening after 10 quests done and one every 5 more, deeper each time, while a place whose
  quests are all done falls in and leads somewhere new (`OverworldOpenings`); and nine lairs of the game's beasts (no people).
  The elder gives a chain of eleven quests: three lairs near the town to clear, then in each place a small task (kill so
  many of a kind, go down to the bottom, slay the guardian), then one of the town's keepsakes to fetch. He tells why (the
  old ways under the hills opened, beasts came up, the keepsakes were carried down) and teaches: each lair pays a starter
  gift, and after the third he opens the board. The notice board never runs out: clear, kill, deep, gather, rescue and
  deliver (to a hermit's camp out in the land), a new notice for each paid. Each notice is put up by one of the town's
  folk with a reason, and pays in what they make (blades, bows, armour, jewels, potions, scrolls, wands): one of the
  game's items chosen for the player as they are, a step better than their best of that kind and never weaker
  (`OverworldRewards`). In play the board opens a window of its three notices side by side, to choose by the reward.
  A quest log (J), in three pages, shows the elder's task and the notice in hand, the quests done and the player's deeds, anywhere, and
  the tasks in hand stay on screen at the top left with how far they have gone.
  **What a death is** is asked when an Adventure is begun (`OverworldDeath`, `Settings.death`; 2026-12-21, not on Steam yet): One Life
  (the save goes), Lost and Found (wake at the last fire rested by, pack, gold and experience left where the player fell, one
  chance to fetch them, monsters below back) or Safe Return (wake with everything). Proved with `test-death.ps1` on seeds 1 and 9.
  Proved with `test-overworld.ps1` on seeds 9 and 1 (walking, every quest done, in and out, save and load); the user
  walked into and out of the first version's entrances. `OVERWORLD.md` has what is weak. The end it serves: a roguelike of quests
  fetched from random dungeons, with trade outdoors.
- **The Adventure's story** (`STORY.md` is its doc: four acts and an ending; 2026-12-21, not on Steam yet; built whole, in five
  branches, and played by nobody). Its base: a new Adventure begins with nothing (`OverworldKit`, 2026-12-22; OVERWORLD.md, twenty-second
  step: no thing, no gold, level 1, whichever player the game made), all of it earned; fliers outdoors keep within 0.9 of the
  ground (`OverworldCreatures.keepLow`); the elder's first lairs are never fliers and are at level 1; and every land carries
  the story's record (`OverworldStory`). An Adventure saved with an older build need not keep working (the user's word, in beta).
  **The castle outdoors** (`OverworldCastle`; OVERWORLD.md, fifteenth step): a hill kept for it in a new land, old stones,
  `stage(game, n)` raising it out of the ground over 5 seconds, its four wards broken one by one, its gate the way into a
  castle of 4 small floors. Inside its walls outdoors there is no open ground: a keep and roofed halls (nineteenth step).
- **The story's first jobs** (2026-12-21, not on Steam yet; `OVERWORLD.md`, fourteenth step): in a
  new Adventure the elder begins with five jobs (apples, logs, a parcel to the hermit, three slimes at the town's pond, a stone
  tablet from the hill), paying a worn dagger and bread, a sword, leather armour, two potions, a bow, and a little gold for the two long walks: what
  the next needs, the armour before the first fight. Then his eleven quests, the first two lairs paying for what the player
  is weakest in (a buckler, a cap), the third a first wand with a potion. One woodlot by the
  town has trees that any blade fells for a log (`OverworldWood`).
- **Every quest of an Adventure can be finished** (2026-12-22, `fix/adventure-quests-finishable`, not on Steam yet; `OVERWORLD.md`, twenty-first step): the
  user found 4 of the first job's 5 apples. What is asked for is put only where it can be walked to (`OverworldReach`), counted so and made up
  (`OverworldFinish`), and the task on screen says how far off the nearest is. Proved with `test-overworld.ps1 -Parts finish` over many seeds.
- **The day the ground splits** (2026-12-21, `feat/adventure-event`, not on Steam yet; `OVERWORLD.md`, sixteenth step): a new
  Adventure begins on a quiet evening (no beasts but the pond's slimes, the four near mouths shut, the board shut). The last of the
  first jobs' tablet taken begins the day (`OverworldStory.choresDone`): shaking, a flash, the sky and fog turned, the castle risen, the
  mouths open, the lairs filled, three looters in the town. Then the elder tells what must be done, and a place whose quests are
  both paid is laid to rest (its monsters stay dead) and breaks a ward of the castle, the fourth opening its gate.
- **The lord of the castle, and the ending** (2026-12-21, `feat/adventure-finale`, not on Steam yet; `OVERWORLD.md`, seventeenth to twentieth steps):
  the gate open, the elder's last task is to slay the castle's lord, the game's lich with twice his life, at the top of 4 small floors, gone up from the gate (twentieth step), of
  the game's undead (`Settings.dead`). With the lord slain and the elder told, the sky clears, a card is shown, and the castle is the
  town's: lit, with four of its folk camped by the fire before its gate. The game goes on. In a land with no hill the story ends with the last place
  laid to rest, and a land with three places by the town counts three. A kill that can't be made up no longer stops the
  elder's quests. Proved by one whole run of `test-overworld.ps1` on seed 9, its part `ending` on seed 1, and
  `test-death.ps1 -Parts castle` and `own` on seed 9.
  **Room for what is found** (`OverworldStore`): the pack's five new places, one as the elder tells of the day and one for each ward
  broken (never by `Game.progression`, which outlives the game), and a strongbox bought from the smith after the looters for 110 gold, by the
  town's fire or the elder, holding 30, a second before the castle's gate after the ending. Proved by `test-overworld.ps1 -Parts store` on seed 9.
- **The town made whole** (2026-12-22, `feat/adventure-town`, not on Steam yet; `OVERWORLD.md`, twenty-third step): 14 buildings that can be
  gone into, streets, stalls, gardens and lamps, all shapes and pictures of our own (`tools\town`, `tools\make-town.ps1`), and 21 folk
  and beasts on rounds of their own (`OverworldFolk`), who run indoors when the ground splits. Round the fire in the square, in every
  Adventure, sit those of the game's own camp (`OverworldCamp`), as they do there: the elder, Old Tam, Joff, the mage and Samson.
- **What is said is so** (2026-12-25, `fix/adventure-things-said`, not on Steam yet; `OVERWORLD.md`, twenty-fourth step): the user found the hermit
  up to the neck in a hillside and no path to him. People stand on the ground (`OverworldFooting`), a trail with a signpost goes to the hermit
  (`OverworldTrail`), the cave mouths and the castle's gate have doors to open (`OverworldDoors`), the tasks lie in different directions, and the
  elder's words and pay change from one to the next.
- **A path hardly seen, and the castle seen to rise** (2026-12-26, `t3/hermit-path-castle-rumble-quest`, not on Steam yet; `OVERWORLD.md`, twenty-fifth step): the
  hermit is far off, hidden among trees, and a faint path goes to him from the town's gate; the last of the first jobs is a stone tablet to fetch from before the
  castle's hill, and taking it begins the day: the player's eye is turned to the castle as it rises, with no words on screen (`OverworldScene`). The elder pays for
  it with the looters about. The ground trembles now and then before it.
- **Custom Game**, one of the kinds of new game on the game's main menu (`play.ps1` with nothing given), chooses the kind of
  level and its settings: the pit, a downward maze (`Maze`), a castle (`Castle`) or the stacked dungeon. Every style has the same
  goal (`Goal`, `Ways`). Proved with `test-styles.ps1` on two mazes, two dungeons and a pit, and the menu by `/menu`.
  Players see "Delver: Expeditions", "Adventure" and "Custom Game", never "Delver Floors": the user asked for those names.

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
5. **Without `DELVERFLOORS_TEST` the mod is a player's copy.** It asks what a new game is when Play is pressed on an empty slot, keeps the pause menu's Quit last, and leaves normal Delver alone:
   no dev server, no test settings, the drawing and path finding untouched until a custom game is played (`Main.needed`),
   Steam achievements held back only during one, and never a custom game outside the menu's three slots, but for the co-op run
   this PC hosts (Delver Multiplayer's slot 20): that is a custom game when the last game begun from the menu was one (`Coop`).
6. **Build output stays out of git**: `test\`, the compiled classes, `dist\`, every `build\`. Commit only when
   asked. Ask before each push and each Workshop upload, and before changing who can see either.
   **"Ship it"** is that yes for the work in hand: commit it, push it, open a pull request to `master`, merge it once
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
| `Weave.java` | The weave test (`DELVERFLOORS_LEVEL=weave`): storeys (`DELVERFLOORS_FLOORS`, 1 to 128) of a floor with a gallery layer, a passage over another and a bridge over a tall room, joined by a stair and a hole, laid as columns of open spaces and cut into parts. `CROSSOVER.md` has the plan and the proofs. |
| `Dungeon.java`, `DungeonTests.java` | A stack of the game's generated floors joined by holes, and its dev requests (map, walker, figures). |
| `Pit.java`, `PitTests.java` | The pit, and its dev requests and checks. `Finishing.java` has the game's finishing steps, shared with the dungeon. The orb's place (`placeBoss`) and the way out (`placeExit`) are in `Pit`. |
| `PitCaverns.java` | Our caverns, big rooms made from the seed as natural rock: a chasm, a sinkhole, a vault. In the pit, the maze and the dungeon. |
| `Escape.java`, `EscapeTests.java` | The pit's escape: the chase while the orb is carried, the game's Steam achievements held back, the mod letting go after the win (`leftThePit`); its dev requests. |
| `Settings.java`, `FloorsMenu.java` | What the player can choose (written beside each level); the game's Play on an empty slot made to ask what the new game is (Delver, Adventure, Custom Game), and the Custom Game window. |
| `PauseMenu.java` | The game's pause menu with Quit kept last, under other mods' buttons, and a Quest log button during an Adventure. |
| `PadWindow.java`, `Pad.java` | What every window of the mod is made from: the controller's and the arrow keys' turn, the gold frame round what is chosen, small words at two dots or more, drawn smaller where there is no room; and whether a controller is in use, its buttons' names, the button for the quest log; `/pad`. |
| `Loading.java`, `FloorsPaths.java` | The loading screen and bar (work says how far it is: `part`, `floor`, `at`); the game's path finding set up quickly, the same places and ways (`/paths`). |
| `Maze.java` | The downward maze: planned whole, then built. From `Settings.maze` 4, weave crossings (`Crossover`, `layCrossovers`) and two parts a floor (`upperParts`); from 5, bridges and galleries in rooms (`layRoomCrossings`, `layBridge`, `layGallery`); `/crossovers`. |
| `MazeLayers.java` | The plan of a maze in thin layers (`CROSSOVER.md`, `Settings.maze` 6): rooms, wells, ramps, the way to the orb laid first as a spine that climbs and drops, the maze grown off it, nothing allowed to skip a climb, every place got to leading back; from the settings alone, swept outside the game by its `main`; `/mazelayers` (with `places=1`, where things are). |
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
| `OverworldStory.java` | The Adventure's story (`STORY.md`): its record in a hidden trigger (`story 1|act|rested|stage`) and on the player, `act()`; the ground's trembling before the day (`trembles`; `/story?tremble=1`); the day the ground splits (`choresDone`, `event`, `split`, `raid`: shaking, sky, fog, looters), a step at a time and kept in the record; places laid to rest (`rested`); the looters (`watchLooters`, `calm` on a waking); the ending (`ending`: the sky cleared, the card, the castle ours; called as the last task, or with no castle the last place, is paid for), how many places the land has (`places`); `/story` (`event=1` or `2`, `looters=kill`, `rest=K`, `end=1`). |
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
| `MAZE-LAYERS.md` | The maze in thin layers (`Settings.maze` 6): what it is, how to run it, the code, what is proved, what is weak and what is left. Start there before touching `MazeLayers*`. |
| `OVERWORLD.md` | Two trials (2026-12-17): the game's own unfinished overworld (broken, not built on), and the outdoor level of our own that followed (`Overworld.java`), then its land, town and quests: what works, what is weak, what is not done. |
| `STORY.md` | The Adventure's story: its four acts and ending, the first jobs, lands that lack something, how it is built and what the rules of death ask of it. What was found building it is in `OVERWORLD.md`, thirteenth to twenty-third steps. |
| `CASTLE.md` | The castle: what it is, how to run it, the code, what is proved, what is weak. |
| `tools\town\`, `tools\make-town.ps1` | Draws the town's pictures and makes its shapes (Python with Pillow) into `mod\DelverFloors` (`dfo_*.png`, `meshes\dfo`, `data`), which are in git: run only after changing the scripts. The townsfolk and beasts come from `folk_art.png`: drawn by `folk.py`, redrawn in the manner of the game's people by a model on this PC (`redraw.py draw`, `read`, `keep`; its docstring says how), the tries kept named in `picks.json`; `steps.py` makes the people's walk out of three pictures; `beasts.py` draws the hens, dog and cat and makes their walks and rests out of six (`redraw.py beasts`). |
| `setup\`, `workshop\`, `CHANGELOG.md` | The setup launcher the launch lines of players from before Harminoff's Mod Loader run (from Delver Multiplayer; `setup\loader` must match Delver HD's, see its `FROM.txt`); the Workshop page, with `UPLOAD.md` the steps. Its pictures are of the test game, the one exception to rule 2. |
| `tools\` | `package-workshop.ps1`, `upload-workshop.ps1`, `build.ps1`, `make-test-copy.ps1`, `run-test.ps1`, `stop-test.ps1`, `play.ps1` (to play it), `check.ps1` (what to run after a change), and the proofs it picks from: `test-floors.ps1` (the tower, any number of floors), `test-things.ps1`, `test-dungeon.ps1`, `test-pit.ps1`, `test-escape.ps1`, `test-styles.ps1`, `test-water.ps1`, `test-floors-hd.ps1`, `test-overworld.ps1`, `test-death.ps1`, `test-layers-things.ps1`, `test-maze-layers.ps1`. |
| `test\` | Git-ignored: the game copy (`test\game`), its output (`test\game.log`), pictures and figures (`test\shots`). |

Outside the repository, on the user's PC:

- `..\Doom Delver\reference\delver-decompiled`: the decompiled game, the source of truth for how it works.
  Check every signature there. Read only.
- `..\Delver Texture Mods`: Delver HD (Workshop item 3848328436) and the code mod loader (`tools\modloader`).
  Its built mod, `dist\Workshop\HDDelver`, is what `make-test-copy.ps1 -WithHD` copies into the test game.
- `..\Delver Multiplayer`: co-op for up to 8 players (Workshop item 3855135530, public, 0.6.0). It shares one level between the
  games; from 0.6.0 it shares a level of floors (its `Floors.java`).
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
    rest on. `-All` (about 20 minutes), the big sizes (64 floors: 44 minutes) and many seeds: only when the user asks, or before a
    Workshop upload.
  - If what is to be run comes to more than 10 minutes, say so to the user and why before starting it.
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

## Lessons

Tests and pictures:

- To test a player's copy, start a copy of the game with no `DELVERFLOORS_*` set, under a folder named `steamapps`, through the
  setup jar, with a second mod in the test folder that calls `DevServer.start(Main.instance)`: package-private works, as the
  loader puts every mod on one class path. `ThingsSave.safe` once kept such a copy from saving at all.
- `Start-Process` doesn't quote its arguments, and the repository's folder has a space in its name.
- Never pipe `run-test.ps1` into another command (`| tail`, `| Select-Object`): the game it starts holds the pipe open,
  and the command waits until the game is closed. Send its output to a file.
- A picture read from the screen is the last frame shown, drawn before the current job ran. Wait 60 frames or
  more after moving the player. The first picture after a long move once differed from a later one.
- The game fades in from black for about 15 seconds after a new game (`Game.flashTimer`), and pictures taken then differ by up to
  40 from one to the next. A test's game is spared it, and the game's 10 seconds of asking the PC for its controllers, by
  `QuickStart`: ready in 4.5 s, not 27. Never a fixed wait: ask `/layout` whether `fade` is 0 or less (a waking fades too).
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
- The test's view is very wide: a wall 4 squares ahead looks like the far end of a long corridor. Stand close, or
  walk to it, before calling a wall missing.
- A picture taken from inside solid rock shows the shaft through the walls. Check `/squares` for `#` at the eye
  before blaming the drawing.
- A monster can stand in the way of a test's walk or fall. Try again with `/monsters?on=0` before blaming the level.

- To try the menu, `play.ps1 -In <folder> -Port N` uses `test\<folder>` instead of `test\play`, so the user's own saved games
  there are left alone. Send the output to a file: a pipe waits for the game to close.
- Begin again after a death needs `mainScreen.didStart = false`, as the game's own death screen sets it, or the game goes
  on with the dead player (`/menu?again=1` does both).
- What the user is playing in `test\play` (its style and seed) is in `test\play\save\<slot>\delverfloors\level-<n>.txt`,
  `settings`. Read it before reproducing something they saw: a land made from another seed looks nothing like theirs.
- A monster's blow reddens the whole screen for a moment even when the player can't be hurt (`Monster.tryDamageHit`), so a
  picture taken among monsters comes out red: the first lair's in `test-overworld.ps1` does. Stand back and wait until
  `/layout` says `fade` is 0 or less.
- `javac` writes a note to its error output ("uses unchecked or unsafe operations"), and PowerShell makes that an error when
  a script's error output is sent to a file (`*>`, `2>&1`): `make-test-copy.ps1` stopped at the build so. Send only the
  output (`>`).
- The player a test gets is the game's choice by `save\game_<slot>.dat`: with `sawTutorial` true, its kit (`player.dat`:
  level 1, 8 health, a wand, a potion and a food by its dice); with no such file, a bare one (nothing carried, level 2, 12
  health), which is what any slot never played in gives. `test-overworld.ps1 -Player bare` removes the file. An Adventure takes
  either back to nothing at level 1, so a test that skips the elder's first jobs has no blade: give what they pay (`Earned`
  in `test-death.ps1`), or `/spar?wear=1&pack=...`.
- The gold a game ended with is kept beside the slot (`Progression.gold`, 40 in a new one) and handed to the next game there.
- `Player.ChangeHeldItem` does nothing, without a word, while a blow's animation plays: clear `handAnimation` first.
- Is a fight fair? Fight it ten times (`/spar?monsters=SLIME&n=3&pack=...&exp=0`) on open ground, not in the town's streets,
  where the monsters stay behind houses. Read `left` too: one creature in four stood where nobody could come at it.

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
- The game's view test (`frustum.boundsInFrustum`) only checks what falls in the view, not what hides what: `SightLines` does. A
  floor behind a slab is still drawn if it is in the view. On a level with links, only pieces near a link are drawn.
- The game makes a wall's face with the open square that faces it, so everything inside a 17-square slot is in that
  slot's own piece of the map. One piece can therefore be cut to heights of its own with no seam (`Layout.pieceBands`);
  the player's own floor's such pieces are drawn in the last hook, the rest hidden at the first.
- The game draws water in four rounds over its pieces after the walls, with whatever cut was set last. A piece with
  heights of its own is kept out of those rounds and its water drawn by the last hook with its own cut
  (`FloorsWater.draw`): in the game's rounds, a sinkhole's pool below the floor's slab wasn't drawn, and the floor
  below showed through.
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
- Lights that move or change (`DynamicLight`: the orb's glow, a burning thing's) are worked out every frame, and the
  game gives the world's shader the 4 nearest the eye, at their real place. Another floor's is far off, so
  `ThingsLights` swaps in that floor's, moved into place, as its pieces are drawn. Other floors' things are not lit
  by them yet. A light that stands still (a campfire's, a candle's) lights only its own floor; a spell's or a monster's
  lights the others too.
- The game's candles and glowing crystals are items (`Decoration`) carrying a light, and a light gives nothing in a frame
  without a turn: holding things still for a test must not stop them. `/movinglights?slots=1`, asked twice, lists the
  lights each floor is drawn with.
- The game's map is one picture of the whole level, 4 dots to a square (`GlRenderer.mapTextureRegion`), made as squares are
  seen (`Level.dirtyMapTiles`, emptied each time). Cut from it rather than drawing squares again. The game sets its corner
  map's part by shares of that picture, so a replacement (`FloorsMap.Corner`) has to turn them into its own.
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

- The maze's plan (`Maze.plan`, with `MazeShape`) is made again from the settings alone, by `Ways`, `/mazemap`, `/goal` and a
  loaded save: anything in it must come from the seed, never from the level. Changing how it is laid changes saved mazes
  under the player, so a new way needs a new `Settings.maze` number; an old way may go while the mod is in beta.
- The game's hand-made rooms are 17 squares a side, their ways in three squares wide at the middle of a side, which is
  six of the maze's cells. `Level.paste` and `rotate90` do the placing.
- The game's chasm floor is a picture of its own (`t1` 37) whose tile data darkens it, kills (`hurts` 1000) and puts the
  true floor 30 below (`Tile.getFloorHeight`); water is `t1` 3. `PitCaverns` finds both in `TileManager.tileData`. A piece
  of ours is made in a piece's own heights (floor at -0.5) and already turned, so it is never `rotate90`'d.
- A piece of the map with heights of its own (`Layout.pieceBands`) is drawn whole between them, so it must hold no stairs or
  hole to the floor it reaches: from that floor, its copy of the stairs, in its own floor's stone, is drawn over the real
  ones. The maze's pieces are not lined up with the map's, so a cavern there checks every piece it touches.
- Many of the game's props are solid though they look like trifles (a pilaster, a headstone, a crystal), and one stood over
  the line between two squares blocks both. `MazeSets.HARD` lists them; a new prop that is solid must go in it.
- The game's only rock, `Rock Debris` (`meshes/debris_0.obj`), is made to lean on a wall and has no back: free-standing, it
  shows a thin edge from behind. `OverworldLand.prop` puts a second one back to back with it.
- The game draws a water square's surface at its floor height (and wades a body 0.4 below it), with a dark strip down
  its edge. Water level with the ground beside it looks laid on top of it: keep water below its banks (`OverworldLand.SINK`).
- A game room's water cut deeper than a floor's band is lifted to fit (`Pit.clampTile`, to 0.45 above the band's
  bottom, as a body wades 0.4 below it), and then stood above its sloped banks like a block. `Pit.bankWater` raises
  ground beside water to just above it, in the pit's and the maze's game rooms.
- A level of ours must be named "Custom Game: ..." (`Loading.ours`): only then is its path finding set up quickly. The
  outdoor level, named otherwise, took 10 s to start and 10 s on every return to it.
- A square is under the sky when its ceiling texture is 36 of the first atlas (`tiles.dat`: no ceiling drawn, lit by
  `Level.skyLightColor`); the sky itself is `Level.skybox`. A square's four corner heights are `floorHeight` plus
  `slopeNE` (at its x, y), `slopeNW` (x + 1), `slopeSE` (y + 1) and `slopeSW`.
- A raised square's sides are drawn with that square's own bottom wall textures (`wallBottomTex`, or `bottomNorthTex` and
  the rest), from the lower square's floor up to its own, and a wall's picture repeats every unit of height from heights
  a half above a whole number: a house on ground at k + 0.5 with eaves 1 higher shows its door once (`OverworldTown`).
- The game draws a wall from a square's ceiling down to a neighbour's lower ceiling unless that neighbour is drawn as
  sky (`Tile.drawWalls` off), so a roofed room beside open sky stands under a wall as high as the sky. `drawWalls` comes
  from the tile data of the square's *wall* picture: give every open square the sky's wall picture (36) and the faces
  of its steps their bottom pictures, and a cave mouth (`OverworldLand.entranceRocks`) has only a short lintel over it.
- Each side of a raised square can have its own picture (`bottomNorthTex` and the rest). Seen from the square at y - 1
  that side is north, from y + 1 south, from x + 1 west, from x - 1 east (`OverworldTown.side`). A gable's side runs up
  into the roof, so it repeats its picture there: give it a plain one.
- The player climbs 0.5 (`Entity.stepHeight`) and stands on solid things (`standingOn`): the game's `Wood Bridge` piece
  (`Misc Meshes`) is a plank a square long to cross a gap on, at its z the deck's height plus 0.35. `Wood Post` there
  is a small trim for a wall; the upright post is `Wood Beam`.
- A level file of the game's can be read outside the game with `KryoSerializer.loadLevel` from a small program
  compiled against `delver.jar.original`, given a stand-in `Gdx.app` (a `java.lang.reflect.Proxy`): the tutorial was
  read so (`OVERWORLD.md`). Things it can't make (its triggers) end the list early.
- A level's `spawnMonsters` puts a monster of the level's theme in, now and then, while it has fewer than 3. Outdoors the
  theme is DUNGEON, so the outdoor level, which had it on, would fill with thieves and mages (read from the code; now off).
- A monster's `id` is saved with it, so it can carry what it belongs to (`OverworldCreatures`: its lair).
- The game's lists (`level.entities`, a libGDX `Array`) hand out two iterators in turn: a for-each inside another over the
  same list throws "#iterator() cannot be used nested". Count through with an index where the body may look at the list.
- The game's monster names are ids (THIEF, THIEF2, DRUIDETTE), not words for the player: `OverworldQuests` has plain names.
- The game's level-up window (`LevelUpOverlay`) holds the game still, so a warp doesn't fire in a test until it is closed.
- A window of the game's that holds the game still (`pausesGame`) stays in `OverlayManager`'s list until the next frame is
  drawn after it is shut. A warp asked for in that frame (`Game.doLevelExit`) was lost: wait a frame after shutting one.
- The game's display is a screen stage (`Game.ui`, in screen dots), drawn unless the player hides it (`Options.hideUI`, which
  `run-test.ps1` sets), and emptied when the game makes its display anew (`GlRenderer.initHud`): something of ours put
  there must be put back. The quick slots sit at its top in the middle.
- A game window (`WindowOverlay`) draws its content anew with `makeLayout()`, which calls `makeContent()` again: that is
  how the quest log turns its pages. A wrapped `Label` knows its height only once it has its width, so lay a table out
  (`setSize`, `validate`) before asking its height.
- Things put in a level after it is set going go in by `Level.SpawnEntity`, which sets them going too.
- One of the game's models made by `EntityManager.getEntity` and put straight in the level's list was not drawn; put in
  by a `Prefab` it is. What a prefab makes does not keep the prefab's id, so find it again by place (`OverworldLand.inSeal`).
- The pack has 23 places, the quick slots among them (an Adventure's story adds five, `OverworldStore.pockets`). The game's `ItemStack` (its arrows) takes one place for many: a stack picked up joins one of the
  same `stackType` (`Player.addToInventory`). Things gathered for a notice are stacks (`OverworldBoard.gathered`).
- A solid thing that stands still is in the level's index of them (`staticSpatialhash`) as well as its lists: taken
  out of the lists it still blocks until `Level.updateStaticSpatialHash()` is called.
- The game's things as text (`JsonUtil.toJson`) leave out what is as the game makes it, and a missile's `trailTimer` is made by chance:
  two copies of one wand differ in it, so leave it out when comparing (`OverworldStore.json`).
- A game window has about 500 by 281 units to fill on a wide screen, however sharp (about 420 wide by `WindowOverlay`'s sums at 4:3): the
  strongbox's five rows of 27 with a line or two fill its height.
- `check.ps1`'s `store` failed once in six runs of the same code (2026-12-26): the dagger in the hand read otherwise once it was put away than
  when listed just before ("not everything went in as it was"). What differed was not found (not its wear, nor its attack's power and time). Run it again.
- The game gives every window in its list a turn, those under another too, and each reads the controller: a window of ours must extend `PadWindow`,
  whose turn is only for the one in front. The game's restyles every button in `buttonOrder` too, and marks the chosen one by gold words only.
- While a window holds the game still, the game doesn't work out a controller's stick or D-pad unless the window calls `gamepadManager.tick`
  with `menuMode` on. In play B is `MENU_CANCEL` in `buttonEvents` only; a menu's "cancel" is the Inventory button (X).
- Words drawn at less than 2 dots of the screen to a dot of the game's font, or at a part of a dot, lose lines: `PadWindow.size`.
- With everything taken out of the pack and put back, nothing is in the hand, and a test's `/exp?swing=1` fells no tree.
- The game's items are found by name with `ItemManager.FindItem(name, condition)` (a copy), from its lists by tier
  (`melee`, `ranged`, `armor`; `Weapon.getBaseDamage`, `getRandDamage`, `Armor.GetArmor`). A potion's kind has a colour
  of its own in each game (`Player.shuffledPotions`, dealt out on the first `GetRandomPotion`). The game's font has no
  semicolon.
- One of the game's warps (`TriggeredWarp`) keeps its travel path if given one, and the game saves the level behind it
  under that name, but only a level with `needsSaving` set. Arriving in a saved level with no stairs up and no start,
  the player is left at the place they came from in the other level; and the way they face is carried over.
- Marking the drawing dirty (`level.rendererDirty`) empties the level's pieces; only a level marked changed
  (`level.isDirty`) builds them again. A loaded level marked only dirty is drawn with no walls at all.
- Setting a level going (`Level.init`) costs far more than the map's size: 0.7 s for the tower at 16 floors, 14 s
  at 64, 587 s at 256, and 46 s for a 16-floor dungeon. That was one step of the game's path finding, comparing every
  place with every other; `FloorsPaths` does it in a blink (a 16-floor maze went from 463 s to 0.4 s). To find such a
  thing, sample the main thread with `jstack` while it is stuck.
- After a big level is saved, the game's copying (`LevelSerializer`'s kryo) is slow until given a new reference resolver
  (`Finishing.quickCopies`).
- The game's hand-made rooms have a ring of wall of their own, so packed side by side with it shared they need no passages
  (`CastleRooms`). A door goes at the middle of a side: the way in is 3 wide, and beside it a door opens onto rock.
- One solid prop in the only way through a room can shut off most of a floor, not only the way to the orb:
  `Goal.seeToDoorways` clears it between any two doors of a castle's room.
- A plan that throws everything away for one bad floor never finishes with many floors: lay the bad floor again
  (`CastlePlan.withHandmade`).
- Plan sweeps outside the game take a quarter of the PC's memory each unless told (`-Xmx256m`). Nine beside four test games
  ran it out, and killed games looked like failing tests.
- `Monster.placeMonster` switches a monster off, without a word, where it doesn't fit. `Goal.seeToBoss` puts the orb's boss
  nearby then. The game's decoration can also block a narrow way (`Goal.seeToWay`). One seed passing proves little for the
  dungeon, whose floors differ from start to start: sweep many, with `/goal` and `/boss`.
- A level is put in before the game's first frame (the tower after 30). The game's opening warp comes from its own first level
  being played, so it no longer happens; `Main.install` still takes it off the player if it has.
- Work inside one frame can show progress by drawing and calling LWJGL's `Display.update()` itself (`Loading`).
  `DELVERFLOORS_LOADSHOTS=1` saves each picture.
- The game has no `data/dungeons.dat`; the list of levels is built from the themes' `section.dat` files
  (`Game.buildLevelLayout`).
- `Level.load` makes a new, unseeded generator, so to repeat a floor call `DungeonGenerator.MakeDungeon` yourself
  and then the same finishing steps. `RoomGenerator` keeps dice of its own that can't be reached, and the
  managers for monsters, items and prefabs keep theirs (seed those by reflection).
- Generated floors drift apart unless each is chosen to line up with the one above; the level's size, and so its
  start-up time, follows the drift.
- A new game in the test copy starts in the camp and warps to the intro level, which leaves a travel path on the
  player (`getCurrentTravelKey`). The game's exit door follows that path back instead of winning, so `Main.install`
  takes it off for a new pit. In an empty slot the game is the tutorial (level number -1), so the pit saves as
  `levels/-1.bin` and its layout as `level--1.txt`.
- The game's escape spawner (`Level.spawnMonstersIfNeeded`) counts every monster in the level against 15 and picks
  squares anywhere in the map, so it does nothing in a level of floors. `Escape` has its own.
- Monsters follow across floors by sight only, and take no turns more than 17 squares from the player along either
  axis. `Escape.guide` leads a chaser up to two floors off by a flood over its floor (`toWay`, walkable steps) to the
  end of the way towards the player, setting its aim one square on each frame and holding off the game's own choice
  (`nextTargetf`, `stuckWanderTimer`, private, by reflection). A led chaser further than 17 squares off is given its
  turn with the player stood 16 squares from it and unseen (`Things.takeStackedTurn`, `Escape.leads`). A flying
  monster sets its height only along a path it found, so a flying chaser above the player is sunk to their height.
- The game takes a monster's aim as reached when it is within 0.12 along x or along y, the smaller of the two
  (`Monster.tick`'s `targetdist`), and chooses another itself: keep an aim 0.15 off on both axes. Judge whether a
  square is on a pit's way by the pit's own map (`PATH_ABOVE`, `PATH_OWN`), not by distance from the middle: the
  ground beside the way's raised part is at the same distance.
- An alerted monster stops to cast or shoot whenever it sees the player in range, and stands still after each. In a
  stacked turn it sees the player at the stacked spot, so a led chaser takes its turn with `player.invisible` on.
- The game's escape drops magic beams near the player that count as the player's: monsters they kill give
  experience. The checks count only experience from monsters the player didn't hurt (`/exp` `unexplainedExp`).
- To see why chasers do what they do, `/chase?trace=all` (or ids) logs each one's place, aim and the reasons it was
  led or let be, and what holds it still (its speed, stun, waiting); `/chase?put=H&from=8&to=14` puts one that far from
  the way (`&near=N`: at most N of the level's steps from the player); `/chase?wayat=F,x,y` says which way a place leads to.
- A monster moves only where the floor under each corner of its body (0.3 from its middle) is at most 0.5 above the
  floor under its middle (`Level.isFree`, with the monster's step of 0.5), so a ramp rising 1.8 in a square stops a
  skeleton that the narrower player walks up. Thin solid things count too: a game room's ladder on the line between
  two squares. `Escape`'s flood (`walks`) leaves out both, and the guide steps only to a square it can walk to from
  where it stands: a square nearer the way by another route (a ledge 4 higher) was once its aim.
- The game's push between two monsters pressed together (`Monster.encroached`) gives each a share of the other's
  speed. A led skeleton pressing on a resting vampire bat grew both without end (infinity, then not a number), and
  neither moved again. `Escape.holdSpeeds` keeps a chaser's and its neighbours' speed to 0.6; in a test, a monster
  whose speed is not a finite number is logged ("a monster's speed broke") and `test-escape.ps1` fails on it.
- The guide steps a chaser only to a square nothing stands in, judged at the square's middle (`Escape.standsIn`): judged
  over most of it, a skeleton mage resting at the edge of a room's doorway kept every chaser in the room.
- Winning calls Steam (`SteamApi.api.achieve`), and so does the orb if its `giveAchievement` is set. `Escape`
  wraps `SteamApi.api` every frame so a test never grants one.
- A blow knocks the player back even when they can't be hurt, so a test's walk stalls once monsters reach the
  player. Walk first, then let them come.
- The game sees an unseen player within 0.75 along the map, as if bumping into them (`Monster.tick`), so a monster on
  another floor right under the player would see them through the slab. `Things.UNSEEN_OFF` stands them 0.8 off.
- A dev job runs at the start of the frame's step, so one that leaves the level (`/leave`, `/useexit`) does it before the
  step's crossing and things: the step stops when the level has changed. Without that, a player come back out of a maze
  in layers was crossed by the maze's layout, a layer's width over, outdoors (thin layers cross anywhere; stairs don't).
- The view test lets nearly every thin layer through the slabs (it doesn't know what hides what), so in thin layers other
  layers' small things and their pieces' props are drawn only within 4.5 of the eye's height and 22 squares along the map
  (`ThingsSeen.FAR_HEIGHT_THIN`, `REACH_THIN`; `/seen?farThin=&reach=`). With them all drawn, a filled maze in layers ran at
  134 frames a second where it now runs at 242. Monsters and glowing things are always drawn.
- The game never asks whether a wall stands before a thing it draws, on the player's own floor either: most of what was drawn was
  behind one. `SightLines` leaves it out, and `/cut?on=0`, which draws everything, gives the picture to compare with. A shut
  door counts as a wall only if it has no window (the game's `door_1` is barred) and leaves no gap.
- Two pictures from one place differ by themselves where the player bobs (stood by a test on something, or in a square of a layer that
  belongs mostly to the next) or a flame moves: take everything drawn, as it is, and everything again, at uneven intervals, and count
  only what differs from both, every time of five.
- The game remembers which picture it set last for its models (`GlRenderer.bindTexture`), but walls and sprites set theirs without telling
  it. After drawing anything of ours, `GlRenderer.clearBoundTexture()`: chairs in the Layered Maze came out in red and yellow.
- To compare pictures from places chosen by a script, leave out eyes in rock, a slanted corner's among them (`/tile`'s `space`),
  and look at each that differs: furniture pushes the player, flames move, and things of the floor above poke through its slab.
- A room tried on by itself must be tried with the doorway it will have: tried 1.1 high and built 1.0, the crypts' rooms, whose
  ground rises inside the door, shut off a castle's last floor, on 2 of 4 castles, neither of them the one looked at most.
- A thing that carries an emitter needs the eye's view worked out for its turn on another floor (`camera.update`), so that is done only
  within the emitter's own distance (`ThingsEmitters.carriesEmitter`).
- The game goes over every solid thing in the level each frame (`Level.updateSpatialHash`): furniture on every floor has its price.
- A test's walk (0.05 a frame) is three times a skeleton's pace, and across floors a monster follows by sight only: a
  chase in a test walks ahead with the monster held, then waits where it can see the player (`test-layers-things.ps1`).
- A monster on the step of a ramp where the crossing height lies stands on the higher of the squares under its body, so it
  crosses back and forth as it moves (nothing shows). A test counts a monster's crossings give or take pairs, and reads
  where it stood every 2 frames to say which side a blow came from (`test-layers-things.ps1`).
- Run with `powershell -File`, a script's list parameter arrives as one string (`goal,walks`): split it on commas.
  In PowerShell a list of lists put out by a loop or `ForEach-Object` is flattened into one list of numbers: put a comma
  before each (`, $ramp`). A maze in layers' ramps were once all stood at (0, 0).
- A dev request waits 120 s for its job: a walk through many layers is walked in pieces (`test-maze-layers.ps1`). A test's
  `/walk` with a direction keeps walking while falling, so a long fall drifts: fall with `speed=0` from a held place.
- A potion that lands faster than 0.2 breaks (`Potion.hitWorld`): a test's long fall uses food.
- In a maze in layers (`Settings.maze` 6) a well's rooms under its top are come into only by falling, so `/goal` leaves
  them out of the walk both ways (`notWalkedInWells`); a place got to with no way back to the start is a fault the plan
  mends or cuts off (`MazeLayers.backOut`).
- In a maze laid the fourth way a floor is two parts, so anything that takes a floor must say which it means: a part
  (`Layout.floorAt`, `/place?floor=`, the letters in logs) or a storey (`Ways`, the map's pages, the escape's counts;
  `Layout.storeyOf`, `bottomOf`, `topOf`). The upper part leaves out caverns' pieces, so a crossing there had a ramp in
  one part only, and a body on it crossed up and fell back each frame: inside a storey nothing crosses in such a piece.
- In a maze in layers two places on one layer need not join on it, so a chaser is apart from the player by the walk
  between them (`Ways.apart` with places), not by layers; one can come down onto the player's layer 50 squares off, where
  the game moves no monster, so it is led there over the layer (`Escape.toPlayer`). A chaser whose way is not known is
  never taken for being on the player's floor.
- The guide judges a chaser stuck by frames (60), so a chase in a test needs `/limit?fps=60`: uncapped, every chaser was
  stuck all the time.
- A test that puts a chaser "so many steps from its way" says nothing of how far its walk to the player is: in a maze in
  layers that walk can wind through other layers. Put them by the walk (`/chase?put=...&near=N`).
- The game's animated skull flies 1.1 over the floor, past a thin layer's crossing height: in a level of thin layers a
  flier is kept under it (`Things.keepLow`), but over a ramp's upper steps it rises with the ground, or it never climbs to
  the layer above. `Layout.thin()` says which levels those are (the layers test's flag, or a
  maze of 6 or more by its settings); a band's height can't say it, as the top and bottom layers' bands are open.
- In a test's chase the escape's beams kill monsters near the player for them, and a level up's window then holds the game
  still: every chaser after it stood where it was put. Shut it as the test goes (`/overlays?clear=1`, `Clear-Screens`).
- The game's `Tile.copy` leaves out a roof's slopes (`ceilSlopeNE` and the rest) and the tile's `data`: a cavern's dome
  copied with it is flat (`MazeLayersBuild.copy`).
- Some of the game's rooms have a step higher than a body climbs (0.57 from a hall's way in to its walkway), and clamping a
  room's pits to a band leaves more: a room laid in thin layers is stepped (`MazeLayersBuild.stepped`, `shallow`) and
  tried until its ways in join on foot (`joins`).
- The lowest bit of `Dungeon.mix` is not fair: chosen by it, one kind of cavern came 49 times to the other's 312. Take a
  higher bit (`>>> 20`).
- Rooms laid on squares two layers share must be kept a layer at a time: one room's squares written over another's on
  other layers rebuilt a hall's pool as plain floor (`MazeLayersBuild.pieceTile[k]`).
- A well's holes must be strictly smaller going down: two the same size leave the room between them got to by nothing,
  not even a fall (`/goal` found its dead end).
- The game puts a square on its map only when the player sees it in their own part, and `/floorsmap?reveal=1` (the game's
  map spell) reveals round the player's place in the whole map, so parts beside theirs, of other layers, get some too.
- The game keeps an empty list for every colour of halo it ever drew (`GlRenderer.stencilHaloColors`) until the next
  level, and the escape's beams fade through colours: going through them for each floor drawn cost 2.4 ms a frame after
  three minutes with the orb (258 frames a second, 856 with the empty ones dropped each frame, `ThingsSeen`). A frame rate
  that falls the longer a run goes on is something that grows: count the level's things by kind (`/things`, `kinds`)
  and sample the game's thread ("LWJGL Application") with `jstack`.
- A blow can land after the mod's first look at the player and before the game's own turn (a monster of another floor, taking its turn
  in ours), and the game then sets the player dying. Look again at the end of the frame (`OverworldDeath.struck`).
- The game's dying animation can't be read back from a save (it holds an `Interpolation`): a player saved while dying was lost on
  loading. `OverworldDeath.plain` puts one in its place that can.
- Saving stops the level's standing sounds (`AmbientSound`): a save made in play has to start them again.
- To pair things written down with things living, take the nearest pairs first over all of them. Taken one after another, a dead
  monster's place was answered for by its living neighbour, and the neighbour's place was then filled while it still stood there.
- The game pauses itself when its window loses the focus, which holds a test's warp: `/overlays?clear=1`. In a new `play.ps1`
  folder the opening splash screen waits for a click or a typed key (`/menu?type=x`; `key=` does nothing there). One of several test games started
  at once stood at the splash until it was stopped: start it again.
- A script's `tail -f` (a monitor) on a results file kept PowerShell's `Add-Content` from writing to it, and the test
  stopped: write results with a retry, as `test-styles.ps1` does.
- The game's skulls and vampire bats can't open doors, and one door in ten of the dungeon's is stuck for every monster:
  the guide opens them (`Escape.openDoor`). Only the Dungeon theme lists doors (`doors` in its `info.dat`); the game's door
  marker in another theme makes a plain one with a body only a quarter of a square wide.
- A monster's id is its name until it is given one, so many share it: name one with `/exp?tag=ID&name=SKELETON` before
  asking for it by id.
- A way shared by two parts only at its middle (the weave's stair) is where sight across parts goes wrong first: the
  line leaves one part a square after the last place both hold it (`Things.sight`).
- The game's starting kit is made as the player is (`Player.init`), long before a level of ours is put in, so an Adventure's
  player is taken back to nothing afterwards (`OverworldKit.begin`, from `Main.install`).
- A monster's level is given once, as it is made (`Monster.Init(level, playerLevel)`): `Actor.initLevel` adds to what the
  monster has and keeps one less than the level asked for, and `Level.SpawnEntity` puts it in the level's index of solid
  things. A lair can't be levelled or filled again cheaply: choose its level first, then fill it once
  (`OverworldCreatures.place`). Outdoors a player's level of 1 to 5 makes monsters of level 1, 9 makes 2.
- A flier that wanders aims at a height anywhere between the floor and the roof (`Monster.tick`), and under the sky the roof
  is 14 above the lowest ground: bats flew 4.1 over the ground on average, where a blade never reaches.
  `OverworldCreatures.keepLow` changes such an aim and sinks the flier. Judge the ground as the highest under its body's
  corners: judged under its middle, a bat over a crag's edge was pressed down against the rock and hung 1.27 up.
- Ground can be changed in play, smoothly: set the squares' heights, `Level.cleanupLightCache()`, and mark the pieces of the
  map they are in (`WorldChunk.needsRetessellation`, as the game's lifts do), 30 times a second. `Tile.offsetBottomWallSurfaces`
  moves a wall's picture with it, or the stone seems to be uncovered and not to rise. At the end, `WorldChunk.refresh()` for
  the pieces' props too, and whatever read the ground told: `SightLines.changed`, the paths (120 ms of one frame), the map.
- The game gives each square's four sides a picture of their own as it sets a level going (`northTex` and the rest, `Level.init`),
  so changing `wallTex` in play changes nothing: clear them (`OverworldCastle.plain`). A castle's gate had the sky's
  placeholder picture over it.
- Ground made flat is made so at its highest corner and the land round it raised to meet it, 0.42 a square
  (`OverworldLand.ease`), which can lift a river's bed or the town 20 squares off. `OverworldCastle.limit` works out how high,
  and how low, each corner can go.
- A test script's `$u` is its address: a loop over `$u` sent every request after it nowhere ("Unable to connect"). And a
  function's bare argument `-1` arrives as text, which is not less than 0: write `(-1)`.
- With the game's clock held (`/clock?scale=0`) sparks stay where they were: a fire just put out still hangs in the air, and
  one just come near has none.
- `OverworldStory.act` is 0 outside an Adventure: inside a place it is read from the player's line, as the outdoor level and its
  record are not to hand there.
- The fog (`GlRenderer.fogColor`, `fogStart`, `fogEnd`) and the sky (`GlRenderer.skybox`) are the drawing's own copies of the
  level's, taken only when a level is set to be drawn or marked dirty: set them each frame and they turn smoothly, free. The
  light of the sky on the ground is worked into the pieces of the map and needs them built again. The sky's picture is dimmed
  by a `DrawableMesh` of our own whose `draw` hands on a colour in place of white (`OverworldStory.Dimmed`).
- `hostile` false on one of the game's monsters makes it wander and leave the player be, and it is saved; the game makes it true
  when it is struck. A blow begun before still lands, and `/things` or the lairs' figures don't show it: to learn who strikes
  a player, start the game with the debugger open (`JAVA_TOOL_OPTIONS`, `jdwp`) and have `jdb` stop in `DamageAction.doAction`.
- While `GlRenderer.cutsceneCamera` is set the game draws no words, no hand and no display, and leaves the eye where it is put: set it each frame, and
  `renderer.camera` with it. A window (`Overlay`) with `pausesGame` false takes the keys without stopping the game.
- What killed the player gathers where they wake if that is near: woken inside a thief, or beside a spider that had come 20
  squares from its lair, they were killed over and over at the town's fire (`OverworldStory.calm`, `OverworldCreatures.sendHome`).
- In a test, `/walk` waits while the player is in one of the game's own levels, and goes on once outdoors again. `/overworld` gives
  the town's place (`town`) only in the run that made the land, not after a load.
- A test's window started again can come up held to 60 frames a second by the PC: `/limit?fps=0` before measuring.
- Several threads' scripts share `$env:TEMP`: one overwrote another's. Keep a thread's own in a folder of its own.
- Monsters held out of the level (`/monsters?on=0`) are not saved with it, and the elder counts a lair's living as he asks for
  it: held out then, the lair is cleared and paid for at once. Put them back before a save and before he gives a clear.
- The test's walker outdoors goes at hundreds of frames a second: judge it stuck by time as well as frames, as the town's folk let a
  player by only after 0.9 s (`DungeonTests`). And start it with the looters gone: they stand in the way.
- What is made last in the land finds its place taken: keep the place from the start (`OverworldWood.keepCorner`, the pond's).
- The game's `Breakable` leaves one of its `spawns` when it breaks, splinters that lie for `gibLifetime` (thousands of ticks
  unless told), and chips of the blade's colour, white for a plain one. A blade's blow reaches 0.45: stand 0.6 from a trunk.
- The pack's 23 places fill in a test whose player uses nothing: `/quests` gives `packFree`, `/chores?room=N` makes room.
- A level gained by a test's last kill stands as a window over whatever is opened next: `Clear-Screens` before opening one.
- `run-test.ps1` goes on with whatever is saved in its slot, whatever `-Seed` and `-Settings` say: to compare two lands, empty
  `test\game\save\<slot>` each time and read back which land it is (`/overworld`'s `things`). Three runs of one saved land once
  passed for a comparison. And a frame rate of 60 exactly is a cap from outside the game: measure again.
- A monster killed more than 17 squares from the player stays in the level's list, its life at 0, until the player comes near:
  count only those with life left.
- A thing taken out of the level's lists while a level is being made is still in its index of solid things, and nothing fits where
  it was: set its `isActive` false first (`Castle.theDead`: 0 of 86 undead found room before that).
- Whatever a quest puts into a place as the player arrives must be in before the list of who stands there is written
  (`OverworldDeath.roster`, 45 frames in): put in after, it answered for a dead monster of its kind, which stayed dead.
- The game's `OverlayManager.clear()` hides its windows from the bottom up, and each one's `hide()` gives back the input it found, so
  with one window over another (the elder's over the pause window) the keys are left with a dead one: the player looks and can't
  walk. Shut them from the top down (`DevServer.shutWindows`, which `/overlays?clear=1` does now).
- A square with a way through it (`PASSAGE`) has no top: from higher ground the hole shows. Boards lie over the castle's gatehouse.
- `/rest?look=1` only looks at a fire. To rest by it in a test, leave `look` out.
- The game's `MessageOverlay` asks the keyboard itself, so `/menu?key=` doesn't turn its pages: post `WM_KEYDOWN` and `WM_KEYUP` for
  space to the test game's window. In a player's copy the second mod must set `Main.instance.dev = DevServer.start(...)`, or nothing
  answers, and `DELVERFLOORS_PORT` alone may be set, to keep off the user's port.
- A test run that ends at once without a results file did not pass, whatever its exit code: look for the file and its date.
- That a square is open says nothing of whether it can be walked to: a fence is a thing, not a square, and the first job's apples lay
  inside one. Ask `OverworldReach`, and prove it by walking the way it gives (`/goto?fine=1`): the flood was wrong four times before
  the walks agreed (thin fences between two middles, solid triggers, steps taken at a square's middle and not at its edge, water).
- A player steps up 0.35, and out of water 0.35 over its surface, though `Tile.getFloorHeight` gives water's floor 0.4 under it.
- An item lies on the highest ground under its breadth, so one put at the foot of a bank lies up on it.
- A walk with no frame cap keeps to its line to a hundredth of a square or sticks on a trunk's corner: `Goto` with `fine` gets back onto
  the line first.
- To prove a change leaves the land as it was, build `master`'s `mod` (from `git archive`) into the test copy, run both, and compare
  `/overworld`, `/quests`, `/talk`, `/board` and the picture `/land` makes.
- A shape of our own (`Model`) stops nobody: it is walked through until boxes unseen (`Entity`, solid, `hidden`) are put in it. A box
  no higher than 0.5 is climbed onto unless `canStepUpOn` is false: the player stood on the shops' counters.
- The game's Use reaches 0.7. Someone behind a counter is out of reach of it: a trader's `TriggeredShop` stands 0.55 in front of
  them, and folk at a counter have a wider body while there.
- The sky's light is worked into the pieces of the map, not into a `Model`, which is lit as a thing. The town's roofs and outer walls have
  their light drawn into their picture, one picture for evening and one for night (`OverworldTown.light`, called by the story's `look`).
- A thing with `persists` false is taken out of the level at every save, not only left out of the file: whoever put it there has to
  look each frame and put it back (`OverworldFolk.everyFrame`).
- The art model (FLUX.2 klein, `C:\Programming\Tools\sprite-backs`) keeps the layout and build of the first picture it is given and takes the
  manner of the second: a stiff drawing comes back stiff, so make ours in the right build first. Give it a ground far from every colour of the one
  drawn (grey hair was lost on grey), and read each dot back only into the colours they were drawn in. Ask for a front by itself, or it comes back
  turned to the side; and make the steps of a walk in code from one picture (`tools\town\steps.py`), as a model's four are never the same person.
- Who is in one of the game's levels, and where, is read from its file outside the game (`KryoSerializer.loadLevel`, a stand-in `Gdx.app`): give
  `StringManager.localizedStrings` an empty map first, or its triggers can't be made and the list ends at the first of them.
- One of the game's people (`Npc`) plays the picture it has for being spoken to on `onTrigger`: Samson lifts his head. `skipTick` each frame holds one still.
- The game's `Sword` has clocks of its own (`attackTimer`, `lastTickTime`) that run while it is held: leave them out when comparing two
  copies of a blade (`OverworldStore.json`).
- A test's walk along a line that touches a trunk or a cart exactly sticks on it, where a player slides by: the walker's flood keeps 0.01
  clear (`OverworldReach`'s `spare`). A thing that can't be stepped onto (`canStepUpOn` false) stops a body however low it is, and
  someone who keeps a stall never steps aside (`OverworldFolk.Person.keeps`): the flood counts both.
- A light put into a level in play lights nothing until the game's list of lights is made again (`Level.updateLights(LEVEL_LOAD)`): the torches of
  a mouth just opened were dark until the next load.
- One of our shapes that stands still (`Model`, `isDynamic` false) is drawn with its piece of the map and only from `level.static_entities`: put in play by
  `SpawnEntity` it is never seen. `updateDrawable`, `init`, `SpawnStaticEntity`, then the piece made again (`OverworldDoors.gate`).
- The game's `Door` takes any shape: made from its hinge along, 1 wide and 1 high about the middle of its thickness (`leaf_mine`, `leaf_halls`). To the west with
  `doorInvertOpen` it opens north, away from who stands south of it. Its stone ones (`door_2`, `door_3`) look like the wall they hang in.
- The game's Use takes what is under the middle of the view (`/use`): turn the player to it first, as a walk leaves them facing where it ended.
- The town is laid mirrored on some seeds (seed 1; 9 is not). A bench clear of a door on one was in front of it on the other: walk both.

## Open questions (do not act on these unasked)

- **A crossing that is invisible with Delver HD's look on.** Delver HD would have to work out what it makes round
  the eye for each floor in view, and know the floors. That is a change in the Delver HD repository.
- **Delver HD's models, water and filter on other floors.** Not carried across yet.
- **Paths across floors.** A monster on another floor follows by sight only.
- **A way back up in the dungeon**, and stairwells there instead of holes.
- **Doors, traps and triggers on other floors** still take their turns against the player's real place.
- **Writing in the world** on other floors is not drawn.
- **The hand-made levels** (Camp, The Well, Lost City, The Breach, the boss) are not in the dungeon's stack.
- **Multiplayer**: released in 0.2.0 with Delver Multiplayer 0.6.0 (README, "Co-op"), tried on one PC
  with two and three players: the orb, way out, chase and knock-outs are Delver Multiplayer's own rules. Over Steam,
  and things, doors and reviving across floors, are untried.
- **An overworld with dungeons behind entrances** (like Caves of Qud), towards a roguelike of quests and trade. The
  trial works, with a town, quests and ruins (`Overworld*.java`); `OVERWORLD.md` lists what is not done: nobody has
  played the town or its quests, quests other than fetching, monsters outdoors, the
  menu, Delver HD and co-op.
- **Floor width.** The tower's floors were widened from 34 to 51 squares while chasing the green tint above, and
  can probably go back to 34.

## Conventions

- Commits are conventional, with scopes `floors` (the mod), `tools` and `docs`. The subject says what the player
  or the tester now sees, in plain words, lowercase, at most 72 characters. The body says why, and what was
  measured.
- Docs, comments and messages use plain words for what the player sees ("picture", "light", "floor"), not
  graphics jargon, and British spelling ("colour"). Match the style of the file you are in.
