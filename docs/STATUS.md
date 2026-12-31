# Where Delver: Expeditions stands

What has been built and proved, kept up as it changes. The newest release is in `../CHANGELOG.md`.

## Where it stands (2026-12-26)

- **Released: 0.4.0** (2026-12-26: the Adventure's story and all below), after 0.3.1 as Delver: Expeditions (2026-12-18; 0.3.0 the same day) and 0.2.0 as Custom Game (2026-12-17, from `master` `144323a`). Steam Workshop item **3857804938**, **public** (Steam's own answer, 2026-12-26; an upload goes to its subscribers at once). Without `DELVERFLOORS_TEST` the mod is what a player has (`HOW-IT-WORKS.md`, "The Workshop"); with it, a test.
- **What is on `master` and not on Steam** goes under a heading "Not released yet" at the top of `CHANGELOG.md`. Upload only when the maintainer asks.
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
  that needs changes inside Delver HD (`HOW-IT-WORKS.md` says which).
- **The pit** was built, then reviewed, scored and improved three times (33, 43 and 43 of 60; not scored after the
  third improvement). Proved at 8 floors on seeds 1, 9 and 47 (`test-pit.ps1`). `HOW-IT-WORKS.md` has what is still weak.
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
  runs failed on seeds 9, 47 and 5, and `HOW-IT-WORKS.md` says why). The boss fight is one blow from the test server.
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
  maintainer; a player's copy and a release are next. Weakest: fliers coming down in the chase. Its passages are dressed and it has two to four times the monsters (2026-12-20).
- **The castle** (2026-12-21, its first version tried by the maintainer; `Castle`, `DELVERFLOORS_LEVEL=castle`, 1 to 16 floors, 8 by
  default; the Custom Game window's **The Castle**): a keep packed with rooms that share their walls, with no passages, each floor
  a storey with a use (`CastlePlan.STOREYS`), stairs in its corner towers, halls two floors high, and the game's hand-made rooms about three quarters of each floor (`Settings.castle` 4;
  1 to 3, the first ways, are gone). **`CASTLE.md` is its doc.**
  Proved with `test-styles.ps1 -Level castle`. It is gone up (2026-12-22), in a Custom Game and in the story: the start and the way out on the
  lowest floor, the orb on the highest, so the player with it goes down. Floor A is still the highest.
- **Only what can be seen is drawn** in any level of floors (`SightLines`, 2026-12-21): lines from the eye
  through the map's squares, stopped by rock, slabs and shut doors. The Layered Maze went from 291 frames a second to 663, the
  Downward Maze 286 to 834, the stacked dungeon 631 to 925, the pit 403 to 610 (`HOW-IT-WORKS.md`, "Drawing only what can be seen").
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
- **Every window works with a controller, and can be read at 1280 by 800** (2026-12-26, `feat/use-mod-loader`; `HOW-IT-WORKS.md`, "A
  controller, and a small screen"): all are made from `PadWindow`, the quest log opens with View, words name the button in use (`Pad`). Tried with
  the test server's presses (`/pad`), never with a real controller or on a Steam Deck.
- **Players set up through Harminoff's Mod Loader** (2026-12-26; a repository of its own), once for all our mods, with no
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
  **What a death is** is asked when an Adventure is begun (`OverworldDeath`, `Settings.death`; 2026-12-21): One Life
  (the save goes), Lost and Found (wake at the last fire rested by, pack, gold and experience left where the player fell, one
  chance to fetch them, monsters below back) or Safe Return (wake with everything). Proved with `test-death.ps1` on seeds 1 and 9.
  Proved with `test-overworld.ps1` on seeds 9 and 1 (walking, every quest done, in and out, save and load); the maintainer
  walked into and out of the first version's entrances. `OVERWORLD.md` has what is weak. The end it serves: a roguelike of quests
  fetched from random dungeons, with trade outdoors.
- **The Adventure's story** (`STORY.md` is its doc: four acts and an ending; 2026-12-21; built whole, in five
  branches, and played by nobody). Its base: a new Adventure begins with nothing (`OverworldKit`, 2026-12-22; OVERWORLD.md, twenty-second
  step: no thing, no gold, level 1, whichever player the game made), all of it earned; fliers outdoors keep within 0.9 of the
  ground (`OverworldCreatures.keepLow`); the elder's first lairs are never fliers and are at level 1; and every land carries
  the story's record (`OverworldStory`). An Adventure saved with an older build need not keep working (it is in beta).
  **The castle outdoors** (`OverworldCastle`; OVERWORLD.md, fifteenth step): a hill kept for it in a new land, old stones,
  `stage(game, n)` raising it out of the ground over 5 seconds, its four wards broken one by one, its gate the way into a
  castle of 4 small floors. Inside its walls outdoors there is no open ground: a keep and roofed halls (nineteenth step).
- **The story's first jobs** (2026-12-21; `OVERWORLD.md`, fourteenth step): in a
  new Adventure the elder begins with five jobs (apples, logs, a parcel to the hermit, three slimes at the town's pond, a stone
  tablet from the hill), paying a worn dagger and bread, a sword, leather armour, two potions, a bow, and a little gold for the two long walks: what
  the next needs, the armour before the first fight. Then his eleven quests, the first two lairs paying for what the player
  is weakest in (a buckler, a cap), the third a first wand with a potion. One woodlot by the
  town has trees that any blade fells for a log (`OverworldWood`).
- **Every quest of an Adventure can be finished** (2026-12-22, `fix/adventure-quests-finishable`; `OVERWORLD.md`, twenty-first step): the
  user found 4 of the first job's 5 apples. What is asked for is put only where it can be walked to (`OverworldReach`), counted so and made up
  (`OverworldFinish`), and the task on screen says how far off the nearest is. Proved with `test-overworld.ps1 -Parts finish` over many seeds.
- **The day the ground splits** (2026-12-21, `feat/adventure-event`; `OVERWORLD.md`, sixteenth step): a new
  Adventure begins on a quiet evening (no beasts but the pond's slimes, the four near mouths shut, the board shut). The last of the
  first jobs' tablet taken begins the day (`OverworldStory.choresDone`): shaking, a flash, the sky and fog turned, the castle risen, the
  mouths open, the lairs filled, three looters in the town. Then the elder tells what must be done, and a place whose quests are
  both paid is laid to rest (its monsters stay dead) and breaks a ward of the castle, the fourth opening its gate.
- **The lord of the castle, and the ending** (2026-12-21, `feat/adventure-finale`; `OVERWORLD.md`, seventeenth to twentieth steps):
  the gate open, the elder's last task is to slay the castle's lord, the game's lich with twice his life, at the top of 4 small floors, gone up from the gate (twentieth step), of
  the game's undead (`Settings.dead`). With the lord slain and the elder told, the sky clears, a card is shown, and the castle is the
  town's: lit, with four of its folk camped by the fire before its gate. The game goes on. In a land with no hill the story ends with the last place
  laid to rest, and a land with three places by the town counts three. A kill that can't be made up no longer stops the
  elder's quests. Proved by one whole run of `test-overworld.ps1` on seed 9, its part `ending` on seed 1, and
  `test-death.ps1 -Parts castle` and `own` on seed 9.
  **Room for what is found** (`OverworldStore`): the pack's five new places, one as the elder tells of the day and one for each ward
  broken (never by `Game.progression`, which outlives the game), and a strongbox bought from the smith after the looters for 110 gold, by the
  town's fire or the elder, holding 30, a second before the castle's gate after the ending. Proved by `test-overworld.ps1 -Parts store` on seed 9.
- **The town made whole** (2026-12-22, `feat/adventure-town`; `OVERWORLD.md`, twenty-third step): 14 buildings that can be
  gone into, streets, stalls, gardens and lamps, all shapes and pictures of our own (`tools\town`, `tools\make-town.ps1`), and 21 folk
  and beasts on rounds of their own (`OverworldFolk`), who run indoors when the ground splits. Round the fire in the square, in every
  Adventure, sit those of the game's own camp (`OverworldCamp`), as they do there: the elder, Old Tam, Joff, the mage and Samson.
- **What is said is so** (2026-12-25, `fix/adventure-things-said`; `OVERWORLD.md`, twenty-fourth step): a player found the hermit
  up to the neck in a hillside and no path to him. People stand on the ground (`OverworldFooting`), a trail with a signpost goes to the hermit
  (`OverworldTrail`), the cave mouths and the castle's gate have doors to open (`OverworldDoors`), the tasks lie in different directions, and the
  elder's words and pay change from one to the next.
- **A path hardly seen, and the castle seen to rise** (2026-12-26, `t3/hermit-path-castle-rumble-quest`; `OVERWORLD.md`, twenty-fifth step): the
  hermit is far off, hidden among trees, and a faint path goes to him from the town's gate; the last of the first jobs is a stone tablet to fetch from before the
  castle's hill, and taking it begins the day: the player's eye is turned to the castle as it rises, with no words on screen (`OverworldScene`). The elder pays for
  it with the looters about. The ground trembles now and then before it.
- **Custom Game**, one of the kinds of new game on the game's main menu (`play.ps1` with nothing given), chooses the kind of
  level and its settings: the pit, a downward maze (`Maze`), a castle (`Castle`) or the stacked dungeon. Every style has the same
  goal (`Goal`, `Ways`). Proved with `test-styles.ps1` on two mazes, two dungeons and a pit, and the menu by `/menu`.
  Players see "Delver: Expeditions", "Adventure" and "Custom Game", never "Delver Floors": the maintainer asked for those names.

## Open questions (not to be started unasked)

- **A crossing that is invisible with Delver HD's look on.** Delver HD would have to work out what it makes round
  the eye for each floor in view, and know the floors. That is a change in the Delver HD repository.
- **Delver HD's models, water and filter on other floors.** Not carried across yet.
- **Paths across floors.** A monster on another floor follows by sight only.
- **A way back up in the dungeon**, and stairwells there instead of holes.
- **Doors, traps and triggers on other floors** still take their turns against the player's real place.
- **Writing in the world** on other floors is not drawn.
- **The hand-made levels** (Camp, The Well, Lost City, The Breach, the boss) are not in the dungeon's stack.
- **Multiplayer**: released in 0.2.0 with Delver Multiplayer 0.6.0 (`HOW-IT-WORKS.md`, "Co-op"), tried on one PC
  with two and three players: the orb, way out, chase and knock-outs are Delver Multiplayer's own rules. Over Steam,
  and things, doors and reviving across floors, are untried.
- **An overworld with dungeons behind entrances** (like Caves of Qud), towards a roguelike of quests and trade. The
  trial works, with a town, quests and ruins (`Overworld*.java`); `OVERWORLD.md` lists what is not done: nobody has
  played the town or its quests, quests other than fetching, monsters outdoors, the
  menu, Delver HD and co-op.
- **Floor width.** The tower's floors were widened from 34 to 51 squares while chasing the green tint above, and
  can probably go back to 34.
