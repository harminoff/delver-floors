;; The players' README.txt, put into the Workshop item by tools\package-workshop.ps1. Lines starting with ";;"
;; are left out; {ITEM_ID} becomes the item's id and {LOADER_ID} that of Harminoff's Mod Loader. Keep it in step with workshop\description.txt.
Delver: Expeditions
===================

A whole new adventure for Delver, and new kinds of dungeon to play on their own. Choose an empty save slot and press
Play, and pick one.

Adventure: a story with an ending, begun with nothing in a small town under the open sky, in a land made new for every
run. Take work from the elder and the notice board, go down into the dungeons in the hills, and earn all you have.

Custom Game: one of the dungeons by itself, set as you like: the Pit, the Downward Maze, the Layered Maze, the Castle or
the Stacked Dungeon, 1 to 16 floors, all in one level with no loading between them. Take the orb from its boss, and get
out.

SETTING IT UP

Already set up, with this mod's launch line, Delver HD's or Delver Multiplayer's? Do nothing: all still works.

New here? Once, for all our mods:

1. Subscribe on the Steam Workshop to this mod and to Harminoff's Mod Loader, which Steam offers with it:
   https://steamcommunity.com/sharedfiles/filedetails/?id={LOADER_ID}
2. On Windows: in Steam, right-click Delver > Manage > Browse local files. Click steamapps in the address bar, open
   workshop > content > 249630 > {LOADER_ID} and double-click Install.cmd.
   On a Steam Deck (not tried yet): in Delver's Properties > Compatibility, force the current stable Proton. Then, in
   Desktop Mode, paste this in Konsole:

     bash ~/.local/share/Steam/steamapps/workshop/content/249630/{LOADER_ID}/install.sh

3. Press Play in Steam. No launch options, no other program.

THE OLD LAUNCH LINE

This mod was first set up with a line in Delver's launch options that runs setup\CustomGameSetup.jar in this folder. It
goes on working, and that file stays here for it. Once you have run the loader's installer you may take the line out;
until then leave it, as it is what lets the game run code mods. With the loader in, it changes nothing and only starts
the game. What it did last is in customgame-setup-log.txt in Delver's folder.

Never unsubscribe with the line still there: Delver would not start from Steam. Take it out first.

PLAYING

Choose an empty save slot on the main menu and press Play. A window asks what the new game is:

- Delver: the game as it comes.
- Adventure: asks what a death is to be, then begins in the town. The elder has your first work; J (View on
  a controller, or the pause menu) opens the quest log. One Life ends with the first death. Lost and Found wakes you at the last fire you rested by, with
  your pack and gold left where you fell to be fetched. Safe Return wakes you there with everything.
- Custom Game: choose the style and the rest, then press Start. Point at a setting to see what it does.

What you began last is chosen first next time. A slot with a game in it goes on as it was.

The map shows one floor at a time: the mouse wheel, the arrow keys or the D-pad show the others.

With a controller: the stick or the D-pad goes through what a window has to choose, with a gold frame round what is
chosen; A presses it and B shuts the window. The windows name the buttons as an Xbox controller and the Steam Deck do.
In the Custom Game window, A on the seed sets it a digit at a time.

GOOD TO KNOW

Made for Windows. Made to run on Steam Deck through Proton, not tried there yet. It does not run on the Linux Delver.

Adventures and custom games give no Steam achievements. With Delver Multiplayer 0.6.0 or later on as well, a new co-op
run is a Custom Game when that was the last kind of game its host began from the menu (begin a Delver game for normal Delver);
every player needs both mods. This is new, and was tried on one PC only. With Delver HD, its look changes a little as you pass from floor to floor. If something goes
wrong, please send customgame-log.txt and modloader-log.txt from Delver's folder.

Code mods are not sandboxed: they run with the same access to your PC as the game.

UNINSTALLING

Finish or erase your adventures and custom games first: they need this mod to be played. If this mod's old line is in
Delver's launch options, take it out. Then unsubscribe. The page of Harminoff's Mod Loader says how to take the loader
out; keep it if you use other mods of ours. If you used an old launch line, the loader is in delver.jar as well: right-click
Delver > Properties > Installed Files > Verify integrity of game files puts the game's own back.
