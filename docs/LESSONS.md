# Lessons

Things that cost time once: how the game behaves where it is not obvious, and how the tests mislead. Search here before
working on a part.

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

- To try the menu, `play.ps1 -In <folder> -Port N` uses `test\<folder>` instead of `test\play`, so your own saved games
  there are left alone. Send the output to a file: a pipe waits for the game to close.
- Begin again after a death needs `mainScreen.didStart = false`, as the game's own death screen sets it, or the game goes
  on with the dead player (`/menu?again=1` does both).
- What somebody is playing in `test\play` (its style and seed) is in `test\play\save\<slot>\delverfloors\level-<n>.txt`,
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
- A thing in the pack still carries where it lay when it was picked up, and the last figure of its height comes back otherwise from
  being written down (5.4397836, 5.439784): two copies are the same thing whatever their `x`, `y` and `z` (`OverworldStore.json`).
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
  answers, and `DELVERFLOORS_PORT` alone may be set, to keep off the port of a Delver being played.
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
- The art model (FLUX.2 klein, run locally) keeps the layout and build of the first picture it is given and takes the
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
