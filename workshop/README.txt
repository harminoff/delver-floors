;; The players' README.txt, put into the Workshop item by tools\package-workshop.ps1. Lines starting with ";;"
;; are left out; {ITEM_ID} becomes the item's id. Keep it in step with workshop\description.txt.
Delver: Expeditions
===================

Two new ways to play Delver, each a button on the main menu.

Adventure: begin in a town under the open sky, in a land made new for every run. Take work from the elder and the
notice board, go down into the caves and ruins in the hills, and bring back what was lost.

Custom Game: a one-off run of your own making: a huge open pit, a maze that goes down, or Delver's own floors stacked
one above another, 1 to 16 floors, all in one level with no loading between them. Take the orb at the bottom, and
get out.

SETTING IT UP

1. Subscribe to the mod on the Steam Workshop.
2. In Steam: right-click Delver > Properties > General > Launch Options, and paste this one line:

     "C:\Program Files (x86)\Steam\steamapps\common\Delver\jre-x64-windows\bin\javaw.exe" -jar "C:\Program Files (x86)\Steam\steamapps\workshop\content\249630\{ITEM_ID}\setup\CustomGameSetup.jar" launch %command%

   That is for Steam's usual folder. If Delver is in another Steam library (say D:\SteamLibrary), put that
   folder in place of C:\Program Files (x86)\Steam, in both places, and keep the quotes.

   If you already use Delver HD's or Delver Multiplayer's launch line, you need nothing more: they put in the
   same code mod loader.

PLAYING

Press Adventure on the main menu and choose an empty save slot. The elder in the town has your first work; J opens
the quest log.

Or press Custom Game on the main menu, choose the style and the rest, press Done, then choose an empty save slot.
Point at a setting to see what it does. Settings are for new games only. The button starts on "off": new games
are Delver as it comes until you choose something else.

The map shows one floor at a time: the mouse wheel or the arrow keys show the others.

GOOD TO KNOW

Windows only. Adventures and custom games give no Steam achievements. With Delver Multiplayer 0.6.0 or later on as well, a new co-op
run is a custom game when its host has a style chosen in the Custom Game menu (set it to "off" for normal Delver);
every player needs both mods. This is new, and was tried on one PC only. With Delver HD, its look changes a little as you pass from floor to floor. If something goes
wrong, please send customgame-log.txt and modloader-log.txt from Delver's folder.

Code mods are not sandboxed: they run with the same access to your PC as the game.

UNINSTALLING

Finish or erase your adventures and custom games first: they need this mod to be played. Take the line out of Delver's launch
options and unsubscribe. To take the code mod loader out of delver.jar as well: right-click Delver > Properties >
Installed Files > Verify integrity of game files (keep it if you use Delver HD or Delver Multiplayer).
