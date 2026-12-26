package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Options;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * For testing: plain GET requests on 127.0.0.1:DELVERFLOORS_PORT (47830 when not set). Each request is a job done
 * between frames on the game's thread, before the game runs the frame. Places are local to a floor's half (A, B,
 * C...), so the same numbers name the same spot on any floor. Answers are JSON.
 *
 *   /status                                  where the player is, the frame rate, how many crossings
 *   /run?do=hurt&by=999 | do=again&wait=0    hurts the player as a monster would (with DELVERFLOORS_PLAY it can
 *                                            kill); or after that many seconds goes to the main menu and, 3
 *                                            seconds later, back into the save slot, as a person would
 *   /layout                                  where each floor is (part of the map, slab and crossing heights), the
 *                                            map's size, its pieces and lights, the memory used, how long the first
 *                                            frame in the tower took (the game builds the pieces then) and the slowest
 *                                            of the next 300, and the game's fade from black (fade > 0)
 *   /god?on=1&hp=N                          the player can't be hurt (on=0: as the game has it), for a person
 *                                            trying a level out; hp: their health set to N (a test counting blows)
 *   /place?floor=A&x=5.5&y=8&feet=&bearing=90&pitch=0
 *                                            stands the player there (feet: the floor's height when left out),
 *                                            looking that way (bearing 0 east, 90 south; pitch above level
 *                                            positive), and holds that look until the next /place; with
 *                                            hold=1 it also keeps the player still at that height, in the air too
 *   /shot?name=N&frames=6                    after that many frames, saves the screen to <shots>/N.png
 *   /auto?on=0|1                             moving the player between floors at the crossing heights, off or on
 *   /cross?dir=down|up                       moves the player into the floor below's (or above's) half now, as a
 *                                            crossing does
 *   /walk?dx=1&dy=0&speed=0.05&seconds=8&name=N
 *                                            walks the player that way (speed in tiles a 60th of a second; 0 to
 *                                            stand, as for a fall) and watches every frame; at each crossing it saves
 *                                            the frame two before (N-c1-0), the one before (N-c1-1) and the one after
 *                                            (N-c1-2), and measures how much each differs from the one before. It
 *                                            stops 10 frames after the first crossing (crossings=2: the second).
 *                                            "crossed" is every crossing on the way, two in one frame included (those
 *                                            are pictured once)
 *   /walk?route=25.5,8;25.5,12;12,12&speed=0.05&seconds=30&name=N
 *                                            walks to each local place in turn, facing the way it walks, and stops
 *                                            10 frames after the last
 *   /walk?...&marks=-5.15,-2.15              also saves and measures the frames where the feet pass those heights,
 *                                            as at a crossing (N-m1-0/1/2): with /auto?on=0, the same walk without
 *                                            crossing, to compare with one that crosses there
 *   /deaths                                  every monster's death in this level: where, what was round it
 *   /diff?a=N&b=M[&noise=P,Q,R&block=16&grow=2]  how much two saved pictures differ; with noise, how many pixels
 *                                            change in clumps, in blocks (and within grow blocks of them) where nothing
 *                                            changed in the pictures taken with nothing done; and the share left out
 *   /fps?seconds=4                           the frame rate over that time
 *   /other?on=0|1&reach=2                    drawing the other floors, off or on, and only those at most reach
 *                                            floors away (to measure what each costs)
 *   /limit?fps=60                            caps the frame rate (0: no cap)
 *   /tile?floor=E&x=9&y=60&wall=sewer:3     one square's fields (solid, heights, slopes, pictures); with wall, its wall picture
 *                                            changed and the drawing made again (a trial)
 *   /widebands?on=0|1                        pieces with heights of their own (Layout.pieceBands) drawn so, or as their floor
 *   /bob?on=0|1                              the game's head bob off or on
 *   /hold                                    if the player holds nothing, takes the first weapon in their pack in hand
 *                                            (/status says what is held)
 *   /thinglights?on=0|1                      the lights for things that move at the crossings (Tower), out or in
 *   /movinglights?on=0|1                     the other floors' moving lights (the orb's glow, ThingsLights) lighting
 *                                            their floors, off or on; says how many were noted last frame, and asked
 *                                            twice with slots=1, the lights each floor is drawn with
 *
 * Monsters, items, sounds and saving (ThingsDev; things are named by id, the test's own by ThingsTest):
 *   /things                                  every monster, item and thing in flight: floor, local place, feet,
 *                                            speed, crossings, held still or not, and for monsters the name, hostile,
 *                                            alerted, health and where they head; and what drawing the other
 *                                            floors' things did last frame
 *   /thing?id=X&floor=B&x=&y=&feet=&xa=&ya=&za=&hostile=1&alert=1&freeze=1
 *                                            puts a thing at a local place (feet: the floor's height when left
 *                                            out), and sets its speed, a monster's hostility and alert, and
 *                                            whether it is held still, each only when given
 *   /thingcross?id=X&dir=down|up             moves a thing to the floor below (above) now, as a crossing does
 *   /freeze?on=0|1&id=X                      things hold still (take no turns), all of them or one (&clear=1
 *                                            forgets the ones set one by one)
 *   /seen?on=0|1&far=17.5&farThin=4.5&reach=22  drawing the other floors' things moved into place, off or on; how
 *                                            far above or below the eye only glowing small things are drawn (999: all;
 *                                            farThin in thin layers, where a floor's props are left out past it too);
 *                                            in thin layers, how far along the map another layer's pieces have their
 *                                            things drawn (0: no limit); last frame's figures
 *   /turns?on=0|1                            other floors' things taking their turns with the player moved to
 *                                            the stacked spot, off (the game's own way) or on
 *   /hear?floor=B&x=10&y=10&feet=&radius=12  puts a silent test sound there; /hear alone gives its volume and pan
 *                                            as the game would play it, stacked, and as its last turn had them;
 *                                            /hear?remove=1 takes it away
 *   /hearrecord?on=1|0                       records the test sound's volume and pan on every turn; on=0 stops
 *                                            and gives them
 *   /sounds                                  the last sounds started on another floor, as the game would play
 *                                            them and as they play (&clear=1 empties the list)
 *   /save                                    saves the game (the game's own save) and the layout beside it
 *   /exp?hold=0|1&kill=N&tag=ID&hp=N&id=ID&swing=1
 *                                            the player's experience, and tests of who earns it: experience only for
 *                                            monsters the player hurt, or by the game's rule; N monsters killed by
 *                                            nobody's blow (ids exp-1...); a monster given an id; its health; a swing
 *                                            of the held weapon (see ThingsDev.exp)
 *   /track?id=X&frames=120                   where a thing is on each frame for that many frames
 *   /water?on=0|1                            drawing the other floors' water, lava and falling water, off or on; what
 *                                            it drew last frame and whether each water shader has the cut
 *   /emitters?on=0|1                         other floors' flames, drips and sparks taking their turns, off or on;
 *                                            particles and emitters by floor
 *   /clock?scale=0|1                         holds the game's clock (things, particles, ripples, flames) or lets it go
 *   /tilesounds?on=0|1                       the other floors' water and lava heard, off or on; each one's loudness
 *
 * The outdoor level and its entrances (DELVERFLOORS_LEVEL=overworld; see Overworld):
 *   /overworld                               where the game is (outdoors, or behind which entrance), the level's size,
 *                                            things, monsters and orbs, and the entrances, and outdoors the lairs of
 *                                            beasts (each one's kind, place, creatures alive, one's place) and any
 *                                            other monsters; the monsters and items by the game's names (monsterKinds,
 *                                            itemKinds); answered anywhere
 *   /enter?n=0[&look=1]                      fires entrance n's warp as the player's use does (look=1: only stands the
 *                                            player before it)
 *   /leave                                   goes back out as the game's stairs up and exit door do; answered anywhere
 *   /land?name=N&scale=4                     a picture of the outdoor level from above
 *   /openings[?open=1][&hold=0|1]            the sealed entrances far out (OverworldOpenings): which are open, the quests
 *                                            done and due for the next; with open=1, the next opened now (and a place
 *                                            whose quests are done fallen in, to open somewhere new); hold=1 keeps them
 *                                            from opening by themselves until hold=0
 *   /rewards[?level=L&sweep=1]               what each poster and the elder would give now (OverworldRewards); with sweep,
 *                                            a made-up run through levels 1 to 12 taking every reward, checked; anywhere
 *   /landcheck[?x=X&y=Y&r=R]                 water not below the dry ground beside it, the pools; with r, the heights and
 *                                            things within r of (x, y)
 *   /quests                                  the elder's chain of quests (outdoors), the task in hand and how far it has
 *                                            gone, what the watch sees here, the things carried and lying here, the
 *                                            gold, the kinds of monster a kill may name; answered anywhere
 *   /talk                                    speaks to the elder (as the player's use of them does), and what was paid;
 *                                            answered anywhere
 *   /takething                               puts the quest's thing lying in this level in the pack; answered anywhere
 *   /questkill?n=1[&kind=quest|any|other|boss] kills n monsters here, nearest first, by the game's own blow from the
 *                                            player: of the task's kind (a slay's: the bosses; a clear's: its lair's
 *                                            creatures), of any kind but bosses, of any but the task's, or bosses;
 *                                            answers after 20 frames, with the task's count; anywhere
 *   /questdeep                               stands the player at the orb's place, on the bottom floor of this level
 *                                            of floors
 *   /questsave                               the game's own save, wherever the player is (with the layout beside it in
 *                                            a level of floors); answered anywhere
 *   /board[?open=1]                          the town's notice board (outdoors): its notices (who put each up, what it
 *                                            pays), the one in hand, the counts, the gathering grounds and the hermit's
 *                                            camp; with open=1, opened first, as the elder opens it after his clears
 *   /boardwindow[?open=1|shut=1][&take=K]    the board's window, as a player reads it: opened, shut, or notice K taken
 *                                            (or handed in) through it; what each notice shows
 *   /boardtake?n=K                           uses notice K (0 to 2) as the player's use of it does: takes it, or for
 *                                            the one in hand says how far it has gone or hands it in
 *   /hermit                                  speaks to the hermit (as the player's use of them does), and what was paid
 *   /questgather                             picks up every thing lying here that the notice in hand asks for
 *   /questlog[?open=1|shut=1][&tab=T]        what the quest log shows (the tasks in hand, the quests done, the figures),
 *                                            anywhere; open or shut its window; turn it to a page (current, done, deeds)
 *   /questtrack[?ui=0|1]                     the tasks in hand on screen (OverworldTrack), anywhere; with ui, the
 *                                            game's display shown or hidden, for a picture
 *   /questfind[?look=1]                      stands the player where the lost one of the notice in hand is; with
 *                                            look, two squares off facing them, to picture them
 *   (/questkill?kind=job kills the beasts or monsters the notice in hand asks for)
 *   /questkill?ask=THEME:NAME&key=K&need=3   puts a kill in hand by hand, in the place whose travel path is K, to see it
 *   [&nowhere=1]                             made up on arriving there (nowhere=1: as if no monster fitted anywhere)
 *   /death                                   what a death is here (OverworldDeath; DELVERFLOORS_SETTINGS="death=found" or
 *                                            safe), the player's life, pack and gold, the fires, what was lost and where,
 *                                            and the monsters brought back on arriving; answered anywhere
 *   /die[?gold=N&exp=E]                      the player's life gone, as by a blow (with N gold on them, and E more
 *                                            experience); hp=N: left with N, for a real blow; anywhere
 *   /rest?n=K[&look=1]                       rests by fire K as the player's use of it does (look: only stood by it)
 *   /lost?off=N | far=1                      stands the player N squares from what they lost here (0: on it, taking it);
 *                                            far: at the farthest square walked to from where they are, to fall there
 *   /story[?tremble=1&jobs=N][&act=N][&event=1|2][&looters=kill|turn][&rest=K][&end=1]
 *                                            where the story is (OverworldStory: the land's record, the line on the player, the
 *                                            event's step, its looters, the sky and the fog, the quest log's page), and
 *                                            what this run's new Adventure took from the player (OverworldKit); first, outdoors:
 *                                            act=N sets the act (1 to 4), event=1 begins the day the ground splits as the
 *                                            last job handed in does, event=2 does all of it at once, looters=kill or
 *                                            turn kills them or turns them on the player, rest=K lays the K-th place by
 *                                            the town to rest, end=1 clears the sky; answered anywhere
 *   /spar?id=X | monsters=THIEF&n=3[&theme=DUNGEON&from=6] [&wear=1&potions=N&exp=0&seconds=90]
 *                                            a fight fought out with the player's own blade, armour and life by a plain hand
 *                                            that never steps back (OverworldSpar), with the monsters of that id or n put
 *                                            round the player at level 1: what it cost, whether it was won; wear: the best
 *                                            the pack holds put on first (by itself: that alone, and what the player has);
 *                                            exp=0: the player left as they were; pack=REWARD: everything taken from them
 *                                            first and this given (as OverworldRewards writes it), at level 1
 *   /store[?smith=1][&buy=1][&gold=N][&give=1][&put=NAME|all][&take=NAME|all]
 *         [&open=1|offer=1|shut=1][&over=box:N|pack:N][&click=box:N|pack:N][&look=square|castle|smith][&sweep=1]
 *                                            the smith, the strongboxes, what is stored and carried, and the pack's places
 *                                            (OverworldStore); smith=1 speaks to him, buy=1 pays him if he would be paid,
 *                                            gold=N gives the player that much, give=1 puts an enchanted blade, a wand with
 *                                            two charges, a potion and seven arrows in the pack, put and take move a thing
 *                                            by the game's name for it, open, offer and shut are the window, over and click
 *                                            put the pointer on a place in it and press there, look stands the player
 *                                            before one of them, sweep=1 tries every item of the game for
 *                                            coming back as it went in; answered anywhere
 *   /chores[?stand=S&pick=1]                 the story's first jobs (OverworldWood): the woodlot's trees standing, logs and
 *                                            apples lying and carried, the pond's slimes, the hill, the elder's five; stand
 *                                            = tree, lot, log, apple, pond, hill, hermit, elder: the player stood there;
 *                                            pick=1: uses each log and apple in reach; hp=N: each tree's hit points
 *   /standing[?sink=1]                  outdoors: everyone's feet over the ground, and how many are in it (OverworldFooting); sink=1 puts
 *                                       the hermit half in it, to be lifted out
 *   /mouthdoors                         outdoors: the door in each cave mouth (OverworldDoors); /use presses the game's Use where the player looks
 *   /lands?from=S&n=N                   N lands made from seed S on, without playing them: which way each task lies (OverworldSweep); start
 *                                       the game again afterwards
 *   /finishable[?look=1&lift=apple&astray=1&vanish=N]
 *                                            whether each task can be finished (OverworldFinish): outdoors every quest of
 *                                            the elder's and the board's, lair, gathering ground and mouth walked to, and
 *                                            each thing lying of the tasks in hand, walked to or not, its trunk and what
 *                                            stands by it; behind an entrance, its keepsake. lift, astray, vanish: things
 *                                            put out of reach, the lair's beasts there, beasts gone with no death seen;
 *                                            look=1: put right at once, as every 20 seconds
 *   /keep[?stage=N][&stepped=0|1][&now=1]    the story's castle outdoors (OverworldCastle): its record, whether it stands as
 *                                            that says, its wards, gate, warp and fire, the walk there from the town, where
 *                                            to look at it from, and the last rise's figures; stage=N asks for a stage (0:
 *                                            it rises; 1 to 4: so many wards broken); stepped=0 raises it at once; now=1
 *                                            ends a rise at once
 *   /camp[?say=N]                           who is round the fire in the square (OverworldCamp), and the picture each shows; say=N
 *                                           speaks to one (0 Old Tam, 1 Joff, 2 the mage, 3 Samson)
 *   /folk[?say=NAME][&ways=1]                who lives in the town (OverworldFolk): where each is and what they are at; say
 *                                            speaks to one; ways lists the places nobody can walk to from the square
 *   /fliers[?low=0|1]                        the flying beasts outdoors: each one's height over its ground now, and the
 *                                            highest any has been since last asked; low=0 lets them fly as the game has
 *                                            them, for the figure to compare with
 *
 * For a generated dungeon (DELVERFLOORS_LEVEL=dungeon):
 *   /dungeon                                 its seed, floors (theme, place, heights, ways up and down, monsters,
 *                                            items, lights), links (hole, rim, exit, heights), times, size, memory
 *   /map?name=N&scale=3&reach=1              saves a map of the whole level to <shots>/N.png (see DungeonTests.map);
 *                                            with reach=1, a dot in each square the player can walk to
 *   /goto?x=12.5&y=30.5&speed=0.08&seconds=100
 *                                            walks the player across their floor to that local place by a path
 *                                            round walls and solid things (finding it again when stuck); fine=1,
 *                                            outdoors: the way OverworldReach finds by half squares, to prove it
 *   /monsters?on=0|1                         takes the monsters out of the level, or puts them back (for pictures)
 *   /doors[?list=1&shut=1]                   opens every door; with list=1 or shut=1, lists them (floor, local place, state,
 *                                            the way through, whether set in a wall), shut=1 shutting them first
 *   /light                                   the light where the player is
 *   /squares?floor=B&x=60&y=20&r=5&all=0     the floor's squares round a local place: heights, # walls, ~ water,
 *                                            / slopes, * solid things (all=1: and the things listed, solid or not;
 *                                            roofs=1: the roofs' heights in place of the floors')
 *   /atlas?name=N                            where a set of textures is used (a mod's, by its name in walltextures.dat):
 *                                            squares on each floor that have it, by piece of 17 squares
 *   /cut?on=0|1                              drawing only what can be seen from the eye (SightLines), or everything, to compare
 *
 * For the pit (DELVERFLOORS_LEVEL=pit; see PitTests):
 *   /pit                                     its seed, size, times, start, and every floor: theme, heights, the ring's
 *                                            pieces, the ways onto the rim, pools of light, a place to look from, its
 *                                            path down (ends, a route along it, the heights it crosses); fingerprints
 *   /pitmap?name=N&scale=4                   saves a map of every floor to <shots>/N.png
 *   /pitcheck                                the checks on the tiles: getting about from the start (walking, drops,
 *                                            crossings) and the split between every two floors
 *   /pitlight                                the light at 18 places round every rim and 7 down every path (the
 *                                            brightest colour; places under 0.15 and over 1.6 counted)
 *   /pitthings?name=N                        the top two floors' things as built, one a line, to N.txt in the
 *                                            pictures' folder (to compare two builds of a seed)
 *   /overlays?clear=1                        what the game shows over the picture (a level up, a menu), and with
 *                                            clear=1 takes it away; such a screen pauses the game and hides the view
 *
 * Any level with a goal (the pit, the maze, the dungeon):
 *   /goal?at=N                               whether the orb, the way out, every floor and everything to be had are
 *                                            walked to, and whether the squares two floors share agree (GoalTests);
 *                                            with at, the squares not walked listed on floor N (a letter) only
 *   /mazemap?floor=A                         the maze's plan of a floor, in letters (Maze.map); in a maze in layers,
 *                                            a layer's
 *   /mazelayers?seed=S&floors=F[&size=Z&tangle=T&chambers=C&wells=W&layer=K&places=1]  the plan of a maze in thin
 *                                            layers (MazeLayers, twice F layers): its figures, and layer K in letters,
 *                                            or every layer with layer=all; with places=1, where its start, orb, ramps,
 *                                            wells, galleries and holes are (MazeLayers.places); the level's own settings
 *                                            in a maze in layers with no seed given, else the menu's; answered anywhere
 *   /castle[?floor=A]                        the castle's plan: its figures, a floor's storey and map in letters, and where its
 *                                            stairs, holes, rooms and doors are (CastlePlan)
 *   /gamerooms?theme=DUNGEON[&map=1]         the game's own hand-made rooms of a theme: how open each is, its heights and ways in
 *   /layers                                  the layers test's plan: its layers, heights and places (Layers)
 *   /crossovers                              a maze laid the fourth way: each floor's passages over others and its
 *                                            flight down, with their parts, heights and places (Maze.crossovers)
 *   /floorsmap[?open=1|key=N|wheel=1|click=K|reveal=1|shut=1|ui=1]  the map of the floors: opens it as the map key
 *                                            does, turns its pages, clicks floor K's bar, casts the game's map-filling
 *                                            spell (reveal), shows the corner map (ui); says what is on it
 *   /pad[?press=A][&with=keys]              a controller's button pressed as a real one's is (A, B, X, Y, LB, RB, View, Menu, or
 *                                            up, down, left, right): what the window up has chosen, what its buttons are called;
 *                                            with=keys: as if the keys were touched again; answered anywhere
 *   /menu[?press=TEXT|key=N|type=TEXT|title=1|again=1|pause=1]  the game's own menu and our windows in it (New game, Custom Game)
 *                                            and the window in front in play: presses what says that (or "Floors:", the
 *                                            control on that line; at=0..1 along it; button=1 the right mouse button) as
 *                                            the mouse does, and says what is shown; pause=1 opens the game's pause menu
 *
 * The pit's goal and escape (see Escape and EscapeTests), in the others too:
 *   /escape                                  where the game is (the pit, or the game's ending after the way out),
 *                                            Steam (achievements held back), the orb (lying, carried), the bosses, the
 *                                            way out, whether the game's escape effects were seen, the chase (pace,
 *                                            cap, squares turned down and why) and every chaser (floor, place, how
 *                                            far from the player, crossings, experience), and every square a chaser
 *                                            came at checked again; also answered away from the pit
 *   /boss?do=kill                            every live boss takes a killing blow from the player (the fight, short),
 *                                            then /escape
 *   /look?at=orb|boss|exit|chaser&back=2.5&pitch=-10
 *                                            stands the player that far from it, in sight of it, looking at it (the
 *                                            exit: back from the door along its facing; chaser: the nearest)
 *   /look?at=shaft&floor=H                   stands the player on that floor under the open shaft of the one above,
 *                                            looking up across it
 *   /takeorb                                 the orb taken as a player takes it: stood beside it, looking down at it,
 *                                            the game's use (Player.Use); refused while a boss stands at it
 *   /useexit[?key=1]                         the way out used as a player uses it (key=1: by the Use key itself, which
 *                                            Delver Multiplayer sees first): stood before the door, facing
 *                                            it, the game's use; then what the level is 120 frames later (the game's
 *                                            ending when the orb is carried); also answered away from the pit
 *   /chase?on=0|1&every=180&cap=6&clear=1&keep=H
 *                                            the chase off or on, one chaser every that many ticks, at most cap
 *                                            within two floors of the player; clear=1 takes every chaser out (but
 *                                            those on floor keep)
 *   /chase?put=H&from=8&to=14                one chaser put on that floor, that many walking steps from its way
 *                                            towards the player (answered as "put", with its walk); &near=N: only
 *                                            where the walk to the player is at most N of the level's steps (a maze
 *                                            in layers: cells of its plan); the floor a letter or past Z a number
 *   /chase?wayat=F,x,y                       the way on towards the player from a local place of floor F, as a chaser
 *                                            there would be led ("wayat": apart, steps, way, and why there is none)
 *   /chase?trace=all|<ids>&traceEvery=30     each chaser named written to the game's output every that many frames:
 *                                            place, feet, aim, flood steps, and why it was led or let be ("guideFrames"
 *                                            in the answer counts those over all chasers)
 *
 * /shot is also taken away from the tower (the game's ending is pictured too).
 */
final class DevServer {
    static final int PORT = Main.number(System.getenv("DELVERFLOORS_PORT"), 47830);
    static final String SHOTS = System.getenv("DELVERFLOORS_SHOTS") != null ? System.getenv("DELVERFLOORS_SHOTS") : "../shots";

    private final Main main;
    private final ConcurrentLinkedQueue<Job> jobs = new ConcurrentLinkedQueue<Job>();
    private Job current;

    private DevServer(Main main) {
        this.main = main;
    }

    static DevServer start(Main main) {
        try {
            final DevServer dev = new DevServer(main);
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 0);
            // A thread for each request: one that waits for the level of floors must not keep the next from being read.
            server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(new java.util.concurrent.ThreadFactory() {
                public Thread newThread(Runnable work) {
                    Thread t = new Thread(work, "Delver Floors request");
                    t.setDaemon(true);
                    return t;
                }
            }));
            server.createContext("/", new HttpHandler() {
                @Override
                public void handle(HttpExchange exchange) {
                    dev.answer(exchange);
                }
            });
            server.start();
            new File(SHOTS).mkdirs();
            Main.log("dev server on 127.0.0.1:" + PORT + ", pictures to " + new File(SHOTS).getAbsolutePath());
            return dev;
        } catch (Throwable problem) {
            Main.log("the dev server could not start: " + problem);
            return null;
        }
    }

    private abstract static class Job {
        final Map<String, String> ask;
        final CountDownLatch done = new CountDownLatch(1);
        int frame;
        String body = "{}";
        int status = 200;
        /** Taken when the tower is not the level played too (after the pit's way out, at the game's ending); game may be null then. */
        boolean anywhere;
        /** The asker was told it took too long: not done any more. */
        volatile boolean givenUp;

        Job(Map<String, String> ask) {
            this.ask = ask;
        }

        /** Called once a frame until it says it is done. */
        abstract boolean step(Game game) throws Exception;

        float f(String name, float otherwise) {
            String v = ask.get(name);
            return v == null || v.isEmpty() ? otherwise : Float.parseFloat(v);
        }

        String s(String name, String otherwise) {
            String v = ask.get(name);
            return v == null || v.isEmpty() ? otherwise : v;
        }

        /** A floor, by letter (A is the top) or number (0 is the top). */
        int floor(String name) {
            String v = s(name, "A").trim().toUpperCase(Locale.ROOT);
            int k = Character.isDigit(v.charAt(0)) ? Integer.parseInt(v) : v.charAt(0) - 'A';
            return Math.max(0, Math.min(Layout.now.floors - 1, k));
        }
    }

    private void answer(HttpExchange exchange) {
        try {
            Map<String, String> ask = query(exchange.getRequestURI().getRawQuery());
            Job job = jobFor(exchange.getRequestURI().getPath(), ask);
            if (job == null) {
                send(exchange, 404, "{\"error\":\"unknown request\"}");
                return;
            }
            jobs.add(job);
            if (!job.done.await(120, TimeUnit.SECONDS)) {
                job.givenUp = true;
                send(exchange, 504, "{\"error\":\"the game did not answer in time (not in the tower yet?)\"}");
                return;
            }
            send(exchange, job.status, job.body);
        } catch (Throwable problem) {
            try {
                send(exchange, 500, "{\"error\":" + quote(String.valueOf(problem)) + "}");
            } catch (Throwable ignored) {
                // The asker went away.
            }
        }
    }

    private static void send(HttpExchange exchange, int status, String text) throws Exception {
        byte[] body = text.getBytes("UTF-8");
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        OutputStream out = exchange.getResponseBody();
        out.write(body);
        out.close();
    }

    private static Map<String, String> query(String raw) throws Exception {
        Map<String, String> ask = new HashMap<String, String>();
        if (raw == null) return ask;
        for (String part : raw.split("&")) {
            int eq = part.indexOf('=');
            if (eq < 0) ask.put(URLDecoder.decode(part, "UTF-8"), "");
            else ask.put(URLDecoder.decode(part.substring(0, eq), "UTF-8"), URLDecoder.decode(part.substring(eq + 1), "UTF-8"));
        }
        return ask;
    }

    /** Called once a frame. Jobs wait while the tower is not being played, but for those taken anywhere. */
    void everyFrame() {
        Game game = Main.playing();
        boolean inTower = game != null && main.tower != null && game.level == main.tower;
        if (current != null && current.givenUp) current = null;
        if (current == null) {
            // The first that can be done here: one that waits for the level of floors doesn't hold up one that doesn't.
            for (Job next : jobs) {
                if (!next.givenUp && !next.anywhere && !inTower) continue;
                jobs.remove(next);
                if (next.givenUp) continue;
                current = next;
                break;
            }
            if (current == null) return;
        }
        Job job = current;
        if (!job.anywhere && !inTower) return;
        boolean finished;
        try {
            finished = job.step(inTower ? game : Game.instance);
            job.frame++;
        } catch (Throwable problem) {
            job.status = 500;
            job.body = "{\"error\":" + quote(String.valueOf(problem)) + "}";
            problem.printStackTrace();
            finished = true;
        }
        if (finished) {
            current = null;
            job.done.countDown();
        }
    }

    /** Saves what is on the screen now (the last frame drawn). */
    static void keep(String name) {
        try {
            Pixmap picture = screen();
            save(picture, name);
            picture.dispose();
        } catch (Throwable problem) {
            Main.log("no picture " + name + ": " + problem);
        }
    }

    private Job jobFor(String path, Map<String, String> ask) {
        if (path.equals("/status")) return new Job(ask) {
            boolean step(Game game) {
                body = status(game);
                return true;
            }
        };
        if (path.equals("/layout")) return new Job(ask) {
            boolean step(Game game) {
                body = layout(game);
                return true;
            }
        };
        if (path.equals("/thinglights")) return new Job(ask) {
            boolean step(Game game) {
                main.thingLights(!"0".equals(s("on", "1")));
                body = "{\"thingLights\":" + main.thingLightsIn + "}";
                return true;
            }
        };
        if (path.equals("/movinglights")) return new Job(ask) {
            boolean step(Game game) {
                String on = s("on", "");
                if (!on.isEmpty()) ThingsLights.on = !"0".equals(on);
                body = "{\"on\":" + ThingsLights.on + ",\"notedLastFrame\":" + ThingsLights.notedLastFrame + (ThingsLights.keep ? ",\"slots\":\"" + ThingsLights.describe() + "\"" : "") + "}";
                ThingsLights.keep = "1".equals(s("slots", "0"));
                return true;
            }
        };
        if (path.equals("/hold")) return new Job(ask) {
            boolean step(Game game) {
                Player player = game.player;
                if (player.GetHeldItem() == null) {
                    for (int i = 0; i < player.inventory.size; i++) {
                        com.interrupt.dungeoneer.entities.Item item = player.inventory.get(i);
                        if (item instanceof com.interrupt.dungeoneer.entities.items.Weapon) {
                            player.equip(item, false);
                            break;
                        }
                    }
                }
                body = status(game);
                return true;
            }
        };
        if (path.equals("/god")) return new Job(ask) {
            boolean step(Game game) {
                game.player.godMode = !"0".equals(s("on", "1"));
                if (ask.containsKey("hp")) {
                    game.player.maxHp = Math.max(game.player.maxHp, (int) f("hp", 8f));
                    game.player.hp = (int) f("hp", 8f);
                }
                body = status(game);
                return true;
            }
        };
        if (path.equals("/place")) return new Job(ask) {
            boolean step(Game game) {
                main.walking = false;
                if (!ask.containsKey("floor") && ask.containsKey("half")) ask.put("floor", ask.get("half"));
                main.place(game.player, floor("floor"), f("x", 5.5f), f("y", 8f), f("feet", Float.NaN), f("bearing", 0f), f("pitch", 0f),
                        "1".equals(s("hold", "0")));
                // In a game played by a person, placed looking the right way, then the view is theirs again.
                if (Main.PLAY) main.holdLook = false;
                body = status(game);
                return true;
            }
        };
        if (path.equals("/shot")) {
            Job shot = new Job(ask) {
                boolean step(Game game) throws Exception {
                    if (frame < (int) f("frames", 6)) return false;
                    Pixmap picture = screen();
                    String file = save(picture, s("name", "shot"));
                    picture.dispose();
                    boolean inTower = game != null && game.level == main.tower;
                    body = "{\"file\":" + quote(file) + ",\"player\":" + quote(inTower ? Main.where(game.player) : "not in the tower") + "}";
                    return true;
                }
            };
            shot.anywhere = true;   // the game's ending, after the pit's way out, is pictured too
            return shot;
        }
        if (path.equals("/auto")) return new Job(ask) {
            boolean step(Game game) {
                main.autoCross = !"0".equals(s("on", "1"));
                body = "{\"auto\":" + main.autoCross + "}";
                return true;
            }
        };
        if (path.equals("/cross")) return new Job(ask) {
            boolean step(Game game) {
                int from = Layout.now.floorAt(game.player.x, game.player.y);
                String dir = s("dir", from < Layout.now.floors - 1 ? "down" : "up");
                int moved = main.crossIfDue(game.player, dir.equals("up") ? -1 : 1);
                body = "{\"crossing\":" + (moved == 0 ? "null" : quote(main.lastCrossing)) + "}";
                return true;
            }
        };
        if (path.equals("/walk")) return new Walk(ask);
        if (path.equals("/other")) return new Job(ask) {
            boolean step(Game game) {
                FloorsProgram.drawOther = !"0".equals(s("on", "1"));
                FloorsProgram.reach = (int) f("reach", 99f);
                body = "{\"drawOther\":" + FloorsProgram.drawOther + ",\"reach\":" + FloorsProgram.reach + "}";
                return true;
            }
        };
        if (path.equals("/run")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                if ("hurt".equals(s("do", ""))) {
                    int took = game.player.takeDamage((int) f("by", 1f), com.interrupt.dungeoneer.entities.items.Weapon.DamageType.PHYSICAL, null);
                    body = "{\"took\":" + took + ",\"hp\":" + game.player.hp + "}";
                } else if ("again".equals(s("do", ""))) {
                    final int slot = game.getSaveSlot();
                    final long wait = (long) (1000f * f("wait", 0f));
                    Thread later = new Thread(new Runnable() {
                        public void run() {
                            try {
                                Thread.sleep(wait);
                                Gdx.app.postRunnable(new Runnable() {
                                    public void run() {
                                        com.interrupt.dungeoneer.GameApplication.ShowMainMenuScreen();
                                    }
                                });
                                Thread.sleep(3000);
                            } catch (InterruptedException closing) {
                                return;
                            }
                            Gdx.app.postRunnable(new Runnable() {
                                public void run() {
                                    com.interrupt.dungeoneer.GameApplication.SetScreen(new com.interrupt.dungeoneer.screens.LoadingScreen("LOADING", slot));
                                }
                            });
                        }
                    });
                    later.setDaemon(true);
                    later.start();
                }
                return true;
            }
        };
        if (path.equals("/tile")) return new Job(ask) {
            boolean step(Game game) {
                Layout l = Layout.now;
                int k = Math.max(0, floor("floor"));
                int x = (int) Math.floor(f("x", 0)) + (l == null ? 0 : l.originX[k]), y = (int) Math.floor(f("y", 0)) + (l == null ? 0 : l.originY[k]);
                com.interrupt.dungeoneer.tiles.Tile t = game.level.getTileOrNull(x, y);
                String wall = s("wall", "");
                if (t != null && wall.contains(":")) {
                    // A trial: the square's wall picture changed and the drawing made again.
                    t.wallTexAtlas = wall.substring(0, wall.indexOf(':')).isEmpty() ? null : wall.substring(0, wall.indexOf(':'));
                    t.wallTex = (byte) Integer.parseInt(wall.substring(wall.indexOf(':') + 1));
                    t.init(com.interrupt.dungeoneer.game.Level.Source.EDITOR);
                    game.level.isDirty = true;
                    game.level.rendererDirty = true;
                }
                body = t == null ? "{\"tile\":null}" : String.format(Locale.ROOT,
                        "{\"x\":%d,\"y\":%d,\"renderSolid\":%b,\"blockMotion\":%b,\"hide\":%b,\"drawWalls\":%b,\"space\":\"%s\",\"floor\":%.3f,\"ceil\":%.3f,"
                                + "\"wallTex\":%d,\"wallAtlas\":%s,\"wallBottomTex\":%d,\"floorTex\":%d,\"water\":%b,\"slopes\":[%.3f,%.3f,%.3f,%.3f],\"chunkOfIt\":%s}",
                        x, y, t.renderSolid, t.blockMotion, t.hide, t.drawWalls, t.tileSpaceType, t.floorHeight, t.ceilHeight, t.wallTex,
                        quote(String.valueOf(t.wallTexAtlas)), t.wallBottomTex, t.floorTex, t.isWater(), t.slopeNE, t.slopeNW, t.slopeSE, t.slopeSW,
                        quote(String.valueOf(t)));
                return true;
            }
        };
        if (path.equals("/widebands")) return new Job(ask) {
            boolean step(Game game) {
                FloorsProgram.drawWide = !s("on", "1").equals("0");
                body = "{\"drawWide\":" + FloorsProgram.drawWide + "}";
                return true;
            }
        };
        if (path.equals("/limit")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                // The game sets its frame cap once, at the start; the window's settings hold it and are read every frame.
                java.lang.reflect.Field config = Gdx.graphics.getClass().getDeclaredField("config");
                config.setAccessible(true);
                Object settings = config.get(Gdx.graphics);
                int fps = (int) f("fps", 0f);
                settings.getClass().getField("foregroundFPS").setInt(settings, fps);
                settings.getClass().getField("backgroundFPS").setInt(settings, fps);
                body = "{\"fpsLimit\":" + fps + "}";
                return true;
            }
        };
        if (path.equals("/bob")) return new Job(ask) {
            boolean step(Game game) {
                // The game's head bob: off for the walks, whose frames either side of a crossing are compared with the
                // same walk with crossing off, where the bob is at another point of its swing. The game writes its
                // options on every save (Game.save), so a save while it is off keeps it off in the test copy's
                // options; test-pit.ps1 turns it back on after the walks.
                com.interrupt.dungeoneer.game.Options.instance.headBobEnabled = !"0".equals(s("on", "1"));
                body = "{\"headBob\":" + com.interrupt.dungeoneer.game.Options.instance.headBobEnabled + "}";
                return true;
            }
        };
        if (path.equals("/deaths")) return new Job(ask) {
            boolean step(Game game) {
                Player p = game.player;
                body = "{\"deaths\":[" + String.join(",", ThingsDeaths.deaths) + "],\"takenOut\":" + ThingsDeaths.takenOut
                        + ",\"playerExp\":" + (p == null ? -1 : p.exp) + ",\"playerLevel\":" + (p == null ? -1 : p.level) + "}";
                return true;
            }
        };
        if (path.equals("/diff")) return new Job(ask) {
            boolean step(Game game) {
                Pixmap a = new Pixmap(Gdx.files.absolute(shotFile(s("a", "a")).getAbsolutePath()));
                Pixmap b = new Pixmap(Gdx.files.absolute(shotFile(s("b", "b")).getAbsolutePath()));
                body = difference(a, b);
                // With noise=N,M,...: also the pixels that change from a to b where nothing changed in any pair of the
                // pictures taken with nothing done (every one against every other): the picture is cut in blocks of
                // block pixels (16 when not given), and a block where any pair differs, and the blocks within grow
                // of it (2 when not given), are left out: a flame near the eye flares past where it was in four
                // pictures with nothing done (the bottom's fires seen from 4 squares above, on seed 9). Counted only where a pixel has three or more changed beside
                // it: a lone pixel along a texture's edge is the precision of the numbers placing things far from the
                // map's corner; a thing come or gone is a clump.
                String noise = s("noise", "");
                if (!noise.isEmpty()) {
                    String[] names = noise.split(",");
                    Pixmap[] ns = new Pixmap[names.length];
                    for (int i = 0; i < names.length; i++) ns[i] = new Pixmap(Gdx.files.absolute(shotFile(names[i]).getAbsolutePath()));
                    boolean[] moving = new boolean[a.getWidth() * a.getHeight()];
                    int block = Math.max(1, Integer.parseInt(s("block", "16"))), grow = Math.max(0, Integer.parseInt(s("grow", "2")));
                    for (int i = 0; i < ns.length; i++) for (int j = i + 1; j < ns.length; j++) differing(ns[i], ns[j], moving, 0);
                    boolean[] changed = new boolean[moving.length];
                    differing(a, b, changed, 0);
                    boolean[] left = new boolean[changed.length];
                    int alone = 0, count = 0, w = a.getWidth(), h = a.getHeight();
                    int bw = w / block + 1, bh = h / block + 1, masked = 0;
                    boolean[] busy = new boolean[bw * bh], near = new boolean[bw * bh];
                    for (int i = 0; i < moving.length; i++) if (moving[i]) busy[(i % w) / block + (i / w) / block * bw] = true;
                    for (int by = 0; by < bh; by++) for (int bx = 0; bx < bw; bx++) {
                        if (!busy[bx + by * bw]) continue;
                        for (int oy = -grow; oy <= grow; oy++) for (int ox = -grow; ox <= grow; ox++) {
                            int qx = bx + ox, qy = by + oy;
                            if (qx >= 0 && qy >= 0 && qx < bw && qy < bh) near[qx + qy * bw] = true;
                        }
                    }
                    for (int i = 0; i < changed.length; i++) {
                        boolean out = near[(i % w) / block + (i / w) / block * bw];
                        if (out) masked++;
                        left[i] = changed[i] && !out;
                    }
                    for (int i = 0; i < left.length; i++) {
                        if (!left[i]) continue;
                        alone++;
                        int px = i % w, py = i / w, beside = 0;
                        for (int oy = -1; oy <= 1; oy++) for (int ox = -1; ox <= 1; ox++) {
                            int qx = px + ox, qy = py + oy;
                            if ((ox != 0 || oy != 0) && qx >= 0 && qy >= 0 && qx < w && qy < h && left[qx + qy * w]) beside++;
                        }
                        if (beside >= 3) count++;
                    }
                    // The same, leaving out pixels a shift of up to two pixels explains (each picture's colour there is
                    // found within two pixels of it in the other). With the clock held, grass still moves a little across
                    // a crossing: the game sways each blade by its real east-west place, and another floor's grass is
                    // drawn moved into place, so it leans as if it stood where it is drawn, not where it is. Close to
                    // the eye that is up to two pixels. A thing come, gone or lit differently is not explained so.
                    int shifted = 0;
                    boolean[] unshifted = new boolean[left.length];
                    for (int i = 0; i < left.length; i++) {
                        if (!left[i]) continue;
                        if (withinPixel(a, b, i, w, h) && withinPixel(b, a, i, w, h)) shifted++;
                        else unshifted[i] = true;
                    }
                    int unshiftedCount = 0;
                    for (int i = 0; i < unshifted.length; i++) {
                        if (!unshifted[i]) continue;
                        int px = i % w, py = i / w, beside = 0;
                        for (int oy = -1; oy <= 1; oy++) for (int ox = -1; ox <= 1; ox++) {
                            int qx = px + ox, qy = py + oy;
                            if ((ox != 0 || oy != 0) && qx >= 0 && qy >= 0 && qx < w && qy < h && unshifted[qx + qy * w]) beside++;
                        }
                        if (beside >= 3) unshiftedCount++;
                    }
                    body = body.substring(0, body.length() - 1) + ",\"changedNotShifted\":" + unshiftedCount + ",\"shiftedByAPixel\":" + shifted
                            + ",\"changedNotInNoise\":" + count + ",\"changedNotInNoiseAll\":" + alone
                            + String.format(Locale.ROOT, ",\"leftOut\":\"%.1f%%\"", 100.0 * masked / changed.length) + "}";
                    for (Pixmap m : ns) m.dispose();
                }
                a.dispose();
                b.dispose();
                return true;
            }
        };
        if (path.equals("/fps")) return new Job(ask) {
            float time;
            int frames;
            float slowest;
            long gcCount0 = -1, gcMs0, gcLast;
            int slowFrames, slowWithGc;

            boolean step(Game game) {
                // The Java collector's runs beside the frames: a slow frame with a run in it was the collector's.
                long gcCount = 0, gcMs = 0;
                for (java.lang.management.GarbageCollectorMXBean b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
                    gcCount += Math.max(0, b.getCollectionCount());
                    gcMs += Math.max(0, b.getCollectionTime());
                }
                if (gcCount0 < 0) {
                    gcCount0 = gcCount;
                    gcMs0 = gcMs;
                    gcLast = gcCount;
                }
                if (frame > 0) {
                    float delta = Gdx.graphics.getRawDeltaTime();
                    time += delta;
                    frames++;
                    slowest = Math.max(slowest, delta);
                    if (delta > 0.02f) {
                        slowFrames++;
                        if (gcCount != gcLast) slowWithGc++;
                    }
                }
                gcLast = gcCount;
                if (time < f("seconds", 4f)) return false;
                body = String.format(Locale.ROOT, "{\"gcRuns\":%d,\"gcMs\":%d,\"framesOver20ms\":%d,\"ofThoseWithGc\":%d,", gcCount - gcCount0, gcMs - gcMs0, slowFrames, slowWithGc)
                        + String.format(Locale.ROOT, "\"frames\":%d,\"seconds\":%.3f,\"fps\":%.1f,\"averageMs\":%.3f,\"slowestMs\":%.2f,"
                                + "\"otherFloors\":\"%s\",\"otherFloorPieces\":%d,\"otherFloorCpuMs\":%.3f,\"fpsLimit\":%d,\"vsync\":%b,\"window\":\"%dx%d\"}",
                        frames, time, frames / time, 1000f * time / frames, 1000f * slowest, FloorsProgram.otherFloors, FloorsProgram.otherPieces,
                        FloorsProgram.otherMillis,
                        Options.instance.fpsLimit, Options.instance.vsyncEnabled, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
                return true;
            }
        };
        if (FloorsMenu.handles(path)) {
            Job menu = new Job(ask) {
                boolean step(Game game) throws Exception {
                    body = FloorsMenu.dev(ask);
                    return true;
                }
            };
            menu.anywhere = true;
            return menu;
        }
        if (path.equals("/floorsmap")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                body = FloorsMap.dev(game, ask);
                return true;
            }
        };
        if (path.equals("/paths")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                body = FloorsPaths.compare(game.level);
                return true;
            }
        };
        if (path.equals("/mazemap")) return new Job(ask) {
            boolean step(Game game) {
                Layout l = Layout.now;
                if (l == null || !Settings.MAZE.equals(l.kind)) body = "{\"error\":\"the level is not a maze\"}";
                else if (l.settings.maze >= 6) body = "{\"layer\":" + floor("floor") + ",\"map\":" + quote(MazeLayers.plan(l.settings).map(floor("floor"))) + "}";
                else body = "{\"floor\":" + floor("floor") + ",\"map\":" + quote(Maze.plan(l.settings).map(floor("floor"))) + "}";
                return true;
            }
        };
        if (path.equals("/gamerooms")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                body = MazePieces.survey(s("theme", "DUNGEON"), "1".equals(s("map", "0")));
                return true;
            }
        };
        if (path.equals("/castle")) return new Job(ask) {
            boolean step(Game game) {
                Layout l = Layout.now;
                if (l == null || !Settings.CASTLE.equals(l.kind)) body = "{\"error\":\"the level is not a castle\"}";
                else {
                    CastlePlan c = CastlePlan.plan(l.settings);
                    String figures = c.describe();
                    int k = Math.max(0, Math.min(c.floors - 1, floor("floor")));
                    body = figures.substring(0, figures.length() - 1) + ",\"storey\":" + quote(c.floor[k].storey.name) + ",\"map\":" + quote(c.map(k)) + "," + c.places() + "}";
                }
                return true;
            }
        };
        if (path.equals("/mazelayers")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    // The level's own, when it is a maze in layers and no seed is given; the menu's otherwise.
                    Layout l = Layout.now;
                    boolean own = l != null && Settings.MAZE.equals(l.kind) && l.settings.maze >= 6 && s("seed", "").isEmpty();
                    Settings s = own ? l.settings.copy() : Settings.menu.copy();
                    s.seed = Long.parseLong(s("seed", String.valueOf(s.seed)));
                    s.floors = (int) f("floors", s.floors);
                    s.size = (int) f("size", s.size);
                    s.tangle = (int) f("tangle", s.tangle);
                    s.chambers = (int) f("chambers", s.chambers);
                    s.wells = (int) f("wells", s.wells);
                    long began = System.nanoTime();
                    MazeLayers m = MazeLayers.plan(s);
                    long ms = (System.nanoTime() - began) / 1000000;
                    String which = s("layer", "0");
                    StringBuilder maps = new StringBuilder();
                    for (int k = 0; k < m.layers; k++) {
                        if (!which.equals("all") && !which.equals(String.valueOf(k))) continue;
                        maps.append(maps.length() > 0 ? "," : "").append("\"").append(k).append("\":").append(quote(m.map(k)));
                    }
                    String figures = m.describe();
                    body = figures.substring(0, figures.length() - 1) + ",\"ms\":" + ms + ",\"maps\":{" + maps + "}"
                            + (s("places", "0").equals("1") ? ",\"places\":" + m.places() : "") + "}";
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/layers")) return new Job(ask) {
            boolean step(Game game) {
                body = Layers.ON ? Layers.describe() : "{\"error\":\"the level is not the layers test\"}";
                return true;
            }
        };
        if (path.equals("/crossovers")) return new Job(ask) {
            boolean step(Game game) {
                Layout l = Layout.now;
                if (l == null || !Settings.MAZE.equals(l.kind)) body = "{\"error\":\"the level is not a maze\"}";
                else if (l.settings.maze >= 6) body = "{\"error\":\"a maze in layers: see /mazelayers?places=1\"}";
                else body = Maze.plan(l.settings).crossovers(l);
                return true;
            }
        };
        if (path.equals("/goal")) return new Job(ask) {
            boolean step(Game game) {
                String at = ask.get("at");
                body = GoalTests.check(game, at == null || at.isEmpty() ? -1 : Character.toUpperCase(at.charAt(0)) - 'A');
                return true;
            }
        };
        if (EscapeTests.handles(path)) {
            Job escape = new Job(ask) {
                boolean step(Game game) throws Exception {
                    String answer = EscapeTests.step(path, ask, main, game, frame);
                    if (answer == null) return false;
                    body = answer;
                    return true;
                }
            };
            escape.anywhere = EscapeTests.anywhere(path);
            return escape;
        }
        if (ThingsDev.handles(path)) return new Job(ask) {
            boolean step(Game game) throws Exception {
                String answer = ThingsDev.step(path, ask, game, frame);
                if (answer == null) return false;
                body = answer;
                return true;
            }
        };
        // For the pit (DELVERFLOORS_LEVEL=pit); see PitTests.
        if (path.equals("/pit")) return new Job(ask) {
            boolean step(Game game) {
                body = PitTests.info(main);
                return true;
            }
        };
        if (path.equals("/pitmap")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                body = PitTests.map(s("name", "pitmap"), (int) f("scale", 4f));
                return true;
            }
        };
        if (path.equals("/pitthings")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                body = PitTests.listThings(s("name", "pitthings"));
                return true;
            }
        };
        if (path.equals("/pitlight")) return new Job(ask) {
            boolean step(Game game) {
                body = PitTests.light(main);
                return true;
            }
        };
        if (path.equals("/pitcheck")) return new Job(ask) {
            boolean step(Game game) {
                body = PitTests.check(main);
                return true;
            }
        };
        if (path.equals("/overlays")) {
            Job job = new Job(ask) {
            boolean step(Game game) throws Exception {
                com.interrupt.dungeoneer.overlays.Overlay now = com.interrupt.dungeoneer.overlays.OverlayManager.instance.current();
                String shown = now == null ? "" : now.getClass().getSimpleName();
                boolean cleared = false;
                if ("1".equals(s("clear", "0")) && now != null) {
                    shutWindows();
                    cleared = true;
                }
                body = "{\"shown\":\"" + shown + "\",\"cleared\":" + cleared + ",\"keysGoTo\":" + quote(String.valueOf(com.badlogic.gdx.Gdx.input.getInputProcessor()).replaceAll(".*\\.|@.*", "")) + "}";
                return true;
            }
            };
            job.anywhere = true;   // the game pauses itself when its window is left, inside its own dungeons too
            return job;
        }
        if (path.equals("/pad")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    body = Pad.dev(ask);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        // For a generated dungeon (DELVERFLOORS_LEVEL=dungeon); see DungeonTests.
        if (path.equals("/questtrack")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null ? "{\"playing\":false}" : OverworldTrack.info(g, (int) f("ui", -1f));
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/questlog")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null ? "{\"playing\":false}" : OverworldLog.info(g, f("open", 0f) > 0f, f("shut", 0f) > 0f, s("tab", null));
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/board") || path.equals("/boardtake") || path.equals("/hermit") || path.equals("/questgather") || path.equals("/questfind")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    if (g != null && path.equals("/board") && f("open", 0f) > 0f) OverworldBoard.opens(g.level);
                    body = g == null ? "{\"playing\":false}" : path.equals("/board") ? OverworldBoard.info(g) : path.equals("/boardtake") ? OverworldBoard.takeNow(g, (int) f("n", 0f))
                            : path.equals("/hermit") ? OverworldBoard.hermitNow(g) : path.equals("/questgather") ? OverworldBoard.gatherNow(g) : OverworldBoard.findNow(main, g, f("look", 0f) > 0f);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/overworld") || path.equals("/leave") || path.equals("/quests") || path.equals("/talk") || path.equals("/takething")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null ? "{\"playing\":false}" : path.equals("/leave") ? Overworld.leave(g) : path.equals("/quests") ? OverworldQuests.info(g)
                            : path.equals("/talk") ? OverworldQuests.talkNow(g) : path.equals("/takething") ? OverworldQuests.takeThing(g) : Overworld.info(main, g);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/questkill") || path.equals("/questsave")) {
            final OverworldQuestWatch.Kill kill = new OverworldQuestWatch.Kill();
            Job job = new Job(ask) {
                boolean step(Game game) throws Exception {
                    Game g = Main.playing();
                    if (kill.kind == null) {
                        kill.wanted = (int) f("n", 1f);
                        kill.kind = s("kind", "quest");
                    }
                    if (g == null) body = "{\"playing\":false}";
                    else if (path.equals("/questsave")) body = OverworldQuestWatch.save(main, g);
                    else if (!s("ask", "").isEmpty()) body = OverworldQuestWatch.ask(g, s("ask", ""), s("key", ""), (int) f("need", 3f), f("nowhere", 0f) > 0);
                    else body = OverworldQuestWatch.kill(g, kill);
                    return body != null;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/death") || path.equals("/die") || path.equals("/rest") || path.equals("/lost")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    if (g == null) {
                        body = "{\"playing\":false}";
                        return true;
                    }
                    if (path.equals("/die")) {
                        if (ask.containsKey("gold")) g.player.gold = (int) f("gold", 0f);
                        g.player.exp += (int) f("exp", 0f);
                        g.player.hp = (int) f("hp", 0f);
                    }
                    body = path.equals("/rest") ? OverworldDeath.restNow(main, g, (int) f("n", 0f), f("look", 0f) > 0f) : path.equals("/lost") ? OverworldDeath.lostNow(main, g, f("off", 2f), f("far", 0f) > 0f) : OverworldDeath.info(main, g);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/questdeep")) return new Job(ask) {
            boolean step(Game game) {
                body = OverworldQuestWatch.deep(main, game);
                return true;
            }
        };
        if (path.equals("/enter")) return new Job(ask) {
            boolean step(Game game) {
                body = Overworld.enter(main, game, (int) f("n", 0f), "1".equals(s("look", "0")));
                return true;
            }
        };
        if (path.equals("/openings")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null ? "{\"playing\":false}" : OverworldOpenings.info(g, f("open", 0f) > 0f, (int) f("hold", -1f));
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/standing") || path.equals("/mouthdoors")) return new Job(ask) {
            boolean step(Game game) {
                body = !Overworld.named(game.level) ? "{\"error\":\"not outdoors\"}" : path.equals("/standing") ? OverworldFooting.info(game.level, f("sink", 0f) > 0f) : OverworldDoors.info(game.level);
                return true;
            }
        };
        if (path.equals("/lands")) return new Job(ask) {
            final StringBuilder out = new StringBuilder("[");
            int made;
            boolean step(Game game) {
                int n = (int) f("n", 10f);
                if (made >= n) {
                    body = out.append(']').toString();
                    return true;
                }
                out.append(made > 0 ? "," : "").append(OverworldSweep.land(Long.parseLong(s("from", "1")) + made++));
                return false;
            }
        };
        if (path.equals("/folk")) return new Job(ask) {
            boolean step(Game game) {
                body = Overworld.named(game.level) ? OverworldFolk.info(game, s("say", ""), f("ways", 0f) > 0f) : "{\"error\":\"not outdoors\"}";
                return true;
            }
        };
        if (path.equals("/camp")) return new Job(ask) {
            boolean step(Game game) {
                body = Overworld.named(game.level) ? OverworldCamp.info(game, (int) f("say", -1f)) : "{\"error\":\"not outdoors\"}";
                return true;
            }
        };
        if (path.equals("/fliers")) return new Job(ask) {
            boolean step(Game game) {
                body = Overworld.named(game.level) ? OverworldCreatures.fliers(game.level, (int) f("low", -1f)) : "{\"error\":\"not outdoors\"}";
                return true;
            }
        };
        if (path.equals("/finishable")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null ? "{\"playing\":false}" : OverworldFinish.info(main, g, ask);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/chores")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null || g.player == null ? "{\"playing\":false}" : OverworldWood.info(g, ask);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/store")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null || g.player == null ? "{\"playing\":false}" : OverworldStore.info(main, g, ask);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/story")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    if (f("tremble", 0f) > 0f) OverworldStory.tremble((int) f("jobs", 0f));
                    body = g == null || g.player == null ? "{\"playing\":false}" : OverworldStory.info(g, (int) f("act", 0f), (int) f("event", 0f), s("looters", ""), (int) f("rest", -1f), f("end", 0f) > 0f);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/keep")) {
            return new Job(ask) {
                boolean step(Game game) {
                    body = OverworldCastle.info(game, (int) f("stage", -1f), (int) f("stepped", -1f), f("now", 0f) > 0f);
                    return true;
                }
            };
        }
        if (path.equals("/boardwindow")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null || OverworldBoard.record(g.level) == null ? "{\"error\":\"no board here\"}" : OverworldBoardWindow.info(g, f("open", 0f) > 0f, f("shut", 0f) > 0f, (int) f("take", -1f));
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/rewards")) {
            Job job = new Job(ask) {
                boolean step(Game game) {
                    Game g = Main.playing();
                    body = g == null || g.player == null ? "{\"playing\":false}" : OverworldRewards.info(g, (int) f("level", g.player.level), f("sweep", 0f) > 0f);
                    return true;
                }
            };
            job.anywhere = true;
            return job;
        }
        if (path.equals("/landcheck")) return new Job(ask) {
            boolean step(Game game) {
                body = Overworld.landCheck(game, f("x", 0f), f("y", 0f), f("r", 0f));
                return true;
            }
        };
        if (path.equals("/land")) return new Job(ask) {
            boolean step(Game game) {
                body = Overworld.picture(game, s("name", "land"), (int) f("scale", 4f));
                return true;
            }
        };
        if (path.equals("/dungeon")) return new Job(ask) {
            boolean step(Game game) {
                body = DungeonTests.info(main);
                return true;
            }
        };
        if (path.equals("/map")) return new Job(ask) {
            boolean step(Game game) {
                body = DungeonTests.map(s("name", "map"), (int) f("scale", 3f), "1".equals(s("reach", "0")) ? game.player : null);
                return true;
            }
        };
        if (path.equals("/monsters")) return new Job(ask) {
            boolean step(Game game) {
                body = DungeonTests.monsters(game.level, !"0".equals(s("on", "1")));
                return true;
            }
        };
        if (path.equals("/use")) return new Job(ask) {
            boolean step(Game game) {
                game.player.Use(game.level);
                body = OverworldDoors.info(game.level);
                return true;
            }
        };
        if (path.equals("/doors")) return new Job(ask) {
            boolean step(Game game) {
                body = "1".equals(s("list", "0")) || "1".equals(s("shut", "0")) ? DungeonTests.doors(Layout.now, game.level, "1".equals(s("shut", "0"))) : DungeonTests.openDoors(game.level);
                return true;
            }
        };
        if (path.equals("/light")) return new Job(ask) {
            boolean step(Game game) {
                body = DungeonTests.light(game.level, game.player);
                return true;
            }
        };
        if (path.equals("/squares")) return new Job(ask) {
            boolean step(Game game) {
                body = DungeonTests.squares(game.level, floor("floor"), (int) f("x", 0f), (int) f("y", 0f), (int) f("r", 5f), "1".equals(s("all", "0")), "1".equals(s("roofs", "0")));
                return true;
            }
        };
        if (path.equals("/atlas")) return new Job(ask) {
            boolean step(Game game) {
                body = DungeonTests.atlasUse(game.level, s("name", ""));
                return true;
            }
        };
        if (path.equals("/cut")) return new Job(ask) {
            boolean step(Game game) {
                Layout.nearLinksOnly = !"0".equals(s("on", "1"));
                body = "{\"nearLinksOnly\":" + Layout.nearLinksOnly + ",\"squaresSeen\":" + SightLines.squaresSeen + ",\"piecesSeen\":" + SightLines.piecesSeen + ",\"known\":" + SightLines.known(Layout.now) + ",\"sightMillis\":" + SightLines.millis + ",\"thingsResting\":" + SightLines.resting + "}";
                return true;
            }
        };
        if (path.equals("/spar")) return new Job(ask) {
            final OverworldSpar fight = new OverworldSpar(ask);

            boolean step(Game game) {
                if (!fight.step(main, game)) return false;
                body = fight.body;
                return true;
            }
        };
        if (path.equals("/goto")) return new Job(ask) {
            DungeonTests.Goto walk;

            boolean step(Game game) {
                if (walk == null) {
                    main.holdPlace = false;
                    walk = new DungeonTests.Goto(f("x", 0f), f("y", 0f), f("speed", 0.08f), f("seconds", 100f));
                    walk.fine = f("fine", 0f) > 0f;
                }
                if (!walk.step(game.level, game.player, main)) return false;
                body = walk.result;
                return true;
            }
        };
        return null;
    }

    /** Walks (or stands, for a fall), along a route if given, and watches every frame for crossings. */
    private final class Walk extends Job {
        Pixmap older, last;
        String olderAt, lastAt;
        float olderFeet = Float.NaN, lastFeet = Float.NaN;
        float[][] route;
        float[] marks;
        int waypoint, seen, found, wanted, afterFrames = -1, crossingsBefore;
        final StringBuilder results = new StringBuilder();
        float time;

        Walk(Map<String, String> ask) {
            super(ask);
        }

        boolean step(Game game) throws Exception {
            Player player = game.player;
            if (frame == 0) {
                main.holdPlace = false;
                seen = main.crossings;
                crossingsBefore = main.crossings;
                String heights = s("marks", "");
                if (!heights.isEmpty()) {
                    String[] parts = heights.split(",");
                    marks = new float[parts.length];
                    for (int i = 0; i < parts.length; i++) marks[i] = Float.parseFloat(parts[i].trim());
                }
                String places = s("route", "");
                if (!places.isEmpty()) {
                    String[] parts = places.split(";");
                    route = new float[parts.length][];
                    for (int i = 0; i < parts.length; i++) {
                        String[] xy = parts[i].split(",");
                        route[i] = new float[] {Float.parseFloat(xy[0].trim()), Float.parseFloat(xy[1].trim())};
                    }
                    wanted = (int) f("crossings", 99f);
                    steer(player);
                } else {
                    float dx = f("dx", 1f), dy = f("dy", 0f), speed = f("speed", 0.05f);
                    float length = (float) Math.sqrt(dx * dx + dy * dy);
                    main.walkXa = length == 0f ? 0f : dx / length * speed;
                    main.walkYa = length == 0f ? 0f : dy / length * speed;
                    main.walking = speed > 0f;
                    wanted = (int) f("crossings", 1f);
                }
                return false;
            }
            time += Gdx.graphics.getRawDeltaTime();
            // What is on screen now is the last frame, drawn with the player where they are now.
            Pixmap now = screen();
            String nowAt = Main.where(player);
            long frameId = Gdx.graphics.getFrameId();
            if (main.crossings > seen) {
                if (main.crossedOnFrame == frameId - 1 && last != null && older != null) {
                    found++;
                    String name = s("name", "walk") + "-c" + found;
                    save(older, name + "-0");
                    save(last, name + "-1");
                    save(now, name + "-2");
                    if (results.length() > 0) results.append(',');
                    results.append("{\"crossing\":").append(quote(main.lastCrossing))
                            .append(",\"pictures\":").append(quote(name + "-0/1/2"))
                            .append(",\"frames\":[").append(quote(olderAt)).append(',').append(quote(lastAt)).append(',').append(quote(nowAt)).append(']')
                            .append(",\"beforeCrossing\":").append(difference(older, last))
                            .append(",\"acrossCrossing\":").append(difference(last, now)).append('}');
                }
                seen = main.crossings;
                if (found >= wanted) afterFrames = 0;
            }
            // Heights to mark (for walks with crossing off, to compare with walks that cross there): the same frames
            // as a crossing would save, from the moment a crossing there would have happened.
            if (marks != null && older != null && last != null) {
                for (float mark : marks) {
                    if ((olderFeet - mark) * (lastFeet - mark) >= 0f) continue;
                    found++;
                    String name = s("name", "walk") + "-m" + found;
                    save(older, name + "-0");
                    save(last, name + "-1");
                    save(now, name + "-2");
                    if (results.length() > 0) results.append(',');
                    results.append("{\"passedHeight\":").append(mark)
                            .append(",\"pictures\":").append(quote(name + "-0/1/2"))
                            .append(",\"frames\":[").append(quote(olderAt)).append(',').append(quote(lastAt)).append(',').append(quote(nowAt)).append(']')
                            .append(",\"beforeIt\":").append(difference(older, last))
                            .append(",\"acrossIt\":").append(difference(last, now)).append('}');
                    if (found >= wanted) afterFrames = 0;
                }
            }
            if (older != null) older.dispose();
            older = last;
            olderAt = lastAt;
            olderFeet = lastFeet;
            last = now;
            lastAt = nowAt;
            lastFeet = player.z - 0.5f;
            if (route != null && waypoint < route.length) {
                steer(player);
                if (waypoint >= route.length) afterFrames = 0;
            }
            boolean over = time > f("seconds", 8f) || (afterFrames >= 0 && ++afterFrames > 10);
            if (!over) return false;
            main.walking = false;
            player.xa = 0f;
            player.ya = 0f;
            if (older != null) older.dispose();
            if (last != null) last.dispose();
            body = "{\"crossings\":[" + results + "],\"crossed\":" + (main.crossings - crossingsBefore) + ",\"end\":" + quote(Main.where(player))
                    + (route != null ? ",\"routeFinished\":" + (waypoint >= route.length) : "") + ",\"seconds\":" + String.format(Locale.ROOT, "%.2f", time) + "}";
            return true;
        }

        /** Heads for the next place on the route (local to whichever floor the player is on), facing that way. */
        private void steer(Player player) {
            int floor = Layout.now.floorAt(player.x, player.y);
            float lx = player.x - Layout.now.originX[floor], ly = player.y - Layout.now.originY[floor];
            float speed = f("speed", 0.05f);
            while (waypoint < route.length) {
                float dx = route[waypoint][0] - lx, dy = route[waypoint][1] - ly;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < 0.2f) {
                    waypoint++;
                    continue;
                }
                main.walkXa = dx / d * speed;
                main.walkYa = dy / d * speed;
                main.walking = true;
                main.heldRot = Main.rotFor((float) Math.toDegrees(Math.atan2(dy, dx)));
                return;
            }
            main.walking = false;
        }
    }

    private String status(Game game) {
        Player player = game.player;
        Layout layout = Layout.now;
        int floor = layout.floorAt(player.x, player.y);
        return String.format(Locale.ROOT, "{\"floor\":\"%s\",\"floors\":%d,\"local\":[%.3f,%.3f],\"feet\":%.3f,\"x\":%.3f,\"y\":%.3f,\"rot\":%.4f,\"yrot\":%.4f,"
                        + "\"moving\":[%.4f,%.4f,%.4f],\"auto\":%b,\"crossings\":%d,\"lastCrossing\":%s,\"fps\":%d,\"frame\":%d,"
                        + "\"otherFloors\":\"%s\",\"otherFloorPieces\":%d,\"chunks\":%d,\"held\":%s,"
                        + "\"mouseTurns\":%b,\"ui\":%b,\"hp\":%d,\"canBeHurt\":%b}",
                Layout.name(floor), layout.floors, player.x - layout.originX[floor], player.y - layout.originY[floor], player.z - 0.5f, player.x, player.y, player.rot, player.yrot,
                player.xa, player.ya, player.za, main.autoCross, main.crossings, quote(main.lastCrossing), Gdx.graphics.getFramesPerSecond(),
                Gdx.graphics.getFrameId(), FloorsProgram.otherFloors, FloorsProgram.otherPieces,
                com.interrupt.dungeoneer.GameManager.renderer.chunks == null ? -1 : com.interrupt.dungeoneer.GameManager.renderer.chunks.size,
                player.GetHeldItem() == null ? "null" : quote(player.GetHeldItem().name),
                Gdx.input.isCursorCatched() && !main.holdLook, !com.interrupt.dungeoneer.game.Options.instance.hideUI, player.hp, !player.godMode);
    }

    /** Where each floor is (Layout), how big the map is, and what the game holds for it. */
    private String layout(Game game) {
        Layout layout = Layout.now;
        StringBuilder names = new StringBuilder(), x = new StringBuilder(), y = new StringBuilder(), split = new StringBuilder(), cross = new StringBuilder();
        for (int k = 0; k < layout.floors; k++) {
            String comma = k > 0 ? "," : "";
            names.append(comma).append(quote(Layout.name(k)));
            x.append(comma).append(layout.originX[k]);
            y.append(comma).append(layout.originY[k]);
            if (k < layout.floors - 1) {
                split.append(comma).append(String.format(Locale.ROOT, "%.3f", layout.split[k]));
                cross.append(comma).append(String.format(Locale.ROOT, "%.3f", layout.cross[k]));
            }
        }
        Runtime memory = Runtime.getRuntime();
        int lights = 0;
        for (com.badlogic.gdx.utils.Array<com.interrupt.dungeoneer.entities.Entity> list : java.util.Arrays.asList(game.level.entities,
                game.level.non_collidable_entities, game.level.static_entities)) {
            if (list == null) continue;
            for (int i = 0; i < list.size; i++) if (list.get(i) instanceof com.interrupt.dungeoneer.entities.Light) lights++;
        }
        return String.format(Locale.ROOT, "{\"floors\":%d,\"names\":[%s],\"originX\":[%s],\"originY\":[%s],\"split\":[%s],\"cross\":[%s],"
                        + "\"map\":\"%dx%d\",\"chunks\":%d,\"lights\":%d,\"memoryMb\":%d,\"maxMemoryMb\":%d,\"firstFrameMs\":%.1f,\"slowestEarlyFrameMs\":%.1f,\"fade\":%.1f,"
                        + "\"drawnFog\":[%.1f,%.1f],\"drawnFogColour\":[%.3f,%.3f,%.3f],\"ambient\":[%.3f,%.3f,%.3f],\"drawnLevelIsPlayed\":%b,"
                        + "\"pieceBands\":%s,\"ownWidePiecesDrawn\":%d}",
                layout.floors, names, x, y, split, cross, game.level.width, game.level.height,
                com.interrupt.dungeoneer.GameManager.renderer.chunks == null ? -1 : com.interrupt.dungeoneer.GameManager.renderer.chunks.size, lights,
                (memory.totalMemory() - memory.freeMemory()) >> 20, memory.maxMemory() >> 20, main.firstFrameMs, main.slowestEarlyFrameMs, Game.flashTimer,
                com.interrupt.dungeoneer.gfx.GlRenderer.fogStart, com.interrupt.dungeoneer.gfx.GlRenderer.fogEnd,
                com.interrupt.dungeoneer.gfx.GlRenderer.fogColor.r, com.interrupt.dungeoneer.gfx.GlRenderer.fogColor.g,
                com.interrupt.dungeoneer.gfx.GlRenderer.fogColor.b, com.interrupt.dungeoneer.game.Level.ambientColor.r,
                com.interrupt.dungeoneer.game.Level.ambientColor.g, com.interrupt.dungeoneer.game.Level.ambientColor.b,
                com.interrupt.dungeoneer.GameManager.renderer.loadedLevel == game.level,
                java.util.Arrays.toString(layout.pieceBands), FloorsProgram.ownWideDrawn);
    }

    /** The last frame shown (the front buffer): read before the game draws the next one. */
    private static Pixmap screen() {
        GL11.glReadBuffer(GL11.GL_FRONT);
        try {
            return ScreenUtils.getFrameBufferPixmap(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        } finally {
            GL11.glReadBuffer(GL11.GL_BACK);
        }
    }

    /** Saves a picture read from the screen (bottom row first) the right way up. */
    static String save(Pixmap picture, String name) {
        int w = picture.getWidth(), h = picture.getHeight();
        Pixmap upright = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        ByteBuffer from = picture.getPixels(), to = upright.getPixels();
        byte[] row = new byte[w * 4];
        for (int y = 0; y < h; y++) {
            from.position((h - 1 - y) * w * 4);
            from.get(row);
            to.position(y * w * 4);
            to.put(row);
        }
        from.position(0);
        to.position(0);
        File file = shotFile(name);
        FileHandle handle = Gdx.files.absolute(file.getAbsolutePath());
        PixmapIO.writePNG(handle, upright);
        upright.dispose();
        return file.getAbsolutePath();
    }

    /**
     * The picture file for a name, always in the pictures' folder: a name with anything but letters, digits, '-', '_'
     * and '.' in it, or starting with '.', is refused, so no request can write or read outside that folder.
     */
    static File shotFile(String name) {
        if (name == null || name.isEmpty() || name.startsWith(".") || !name.matches("[A-Za-z0-9._-]+"))
            throw new IllegalArgumentException("a picture's name may have only letters, digits, '-', '_' and '.', and not start with '.': " + name);
        return new File(SHOTS, name + ".png");
    }

    /** Whether picture a's colour at pixel i is found (each part within 24) at i or within two pixels of it in b. */
    static boolean withinPixel(Pixmap a, Pixmap b, int i, int w, int h) {
        ByteBuffer x = a.getPixels(), y = b.getPixels();
        int sa = a.getFormat() == Pixmap.Format.RGBA8888 ? 4 : 3, sb = b.getFormat() == Pixmap.Format.RGBA8888 ? 4 : 3;
        int px = i % w, py = i / w;
        for (int oy = -2; oy <= 2; oy++) {
            for (int ox = -2; ox <= 2; ox++) {
                int qx = px + ox, qy = py + oy;
                if (qx < 0 || qy < 0 || qx >= w || qy >= h) continue;
                int j = qx + qy * w;
                boolean same = true;
                for (int c = 0; c < 3 && same; c++) same = Math.abs((x.get(i * sa + c) & 0xff) - (y.get(j * sb + c) & 0xff)) <= 24;
                if (same) return true;
            }
        }
        return false;
    }

    /** Marks the pixels where two pictures differ by more than 24 in a colour, and those within grow pixels of them. */
    static void differing(Pixmap a, Pixmap b, boolean[] into, int grow) {
        int w = a.getWidth(), h = a.getHeight();
        if (b.getWidth() != w || b.getHeight() != h) return;
        ByteBuffer x = a.getPixels(), y = b.getPixels();
        int sa = a.getFormat() == Pixmap.Format.RGBA8888 ? 4 : 3, sb = b.getFormat() == Pixmap.Format.RGBA8888 ? 4 : 3;
        for (int i = 0; i < w * h; i++) {
            boolean d = false;
            for (int c = 0; c < 3 && !d; c++) d = Math.abs((x.get(i * sa + c) & 0xff) - (y.get(i * sb + c) & 0xff)) > 24;
            if (!d) continue;
            into[i] = true;
            int px = i % w, py = i / w;
            for (int oy = -grow; oy <= grow; oy++) for (int ox = -grow; ox <= grow; ox++) {
                int qx = px + ox, qy = py + oy;
                if (qx >= 0 && qy >= 0 && qx < w && qy < h) into[qx + qy * w] = true;
            }
        }
    }

    /** How much two pictures of the same size differ: the mean difference of a colour (0 to 255), and the share of pixels that differ by more than 24 in any colour. */
    static String difference(Pixmap a, Pixmap b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return "{\"error\":\"the pictures are not the same size\"}";
        ByteBuffer x = a.getPixels(), y = b.getPixels();
        int n = a.getWidth() * a.getHeight();
        boolean fourA = a.getFormat() == Pixmap.Format.RGBA8888, fourB = b.getFormat() == Pixmap.Format.RGBA8888;
        long sum = 0;
        int differing = 0;
        for (int i = 0; i < n; i++) {
            int worst = 0;
            for (int c = 0; c < 3; c++) {
                int p = x.get(i * (fourA ? 4 : 3) + c) & 0xff, q = y.get(i * (fourB ? 4 : 3) + c) & 0xff;
                int d = Math.abs(p - q);
                sum += d;
                if (d > worst) worst = d;
            }
            if (worst > 24) differing++;
        }
        return String.format(Locale.ROOT, "{\"meanDifference\":%.3f,\"pixelsDiffering\":\"%.3f%%\"}", sum / (3.0 * n), 100.0 * differing / n);
    }

    /**
     * Every window over the picture shut, the topmost first: each gives back the input it found when it was shown, so shut
     * from the bottom up, as the game's own clear does, the keys are left with a window that is gone (the game's pause window
     * under the elder's: the player could look and not walk).
     */
    private static void shutWindows() throws Exception {
        java.lang.reflect.Field f = com.interrupt.dungeoneer.overlays.OverlayManager.class.getDeclaredField("overlays");
        f.setAccessible(true);
        com.badlogic.gdx.utils.Array<?> all = (com.badlogic.gdx.utils.Array<?>) f.get(com.interrupt.dungeoneer.overlays.OverlayManager.instance);
        for (int i = all.size - 1; i >= 0; i--) {
            com.interrupt.dungeoneer.overlays.Overlay o = (com.interrupt.dungeoneer.overlays.Overlay) all.get(i);
            if (!o.visible) continue;   // shut already, and in the list until the next frame is drawn
            int before = all.size;
            o.hide();
            if (all.size > before) i = all.size;   // it opened another as it went
        }
        Game.ignoreEscape = true;
        Game.ignoreTouch = true;
    }

    /** A list of words as a JSON array. */
    static String list(java.util.List<String> words) {
        StringBuilder out = new StringBuilder("[");
        for (String w : words) out.append(out.length() > 1 ? "," : "").append(quote(w));
        return out.append(']').toString();
    }

    static String quote(String text) {
        if (text == null) return "null";
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < 32) out.append(' ');
            else out.append(c);
        }
        return out.append('"').toString();
    }
}
