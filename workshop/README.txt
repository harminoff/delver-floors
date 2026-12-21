;; The players' README.txt, put into the Workshop item by tools\package-workshop.ps1. Lines starting with ";;"
;; are left out; {ITEM_ID} becomes the item's id. Keep it in step with workshop\description.txt.
Delver: Expeditions
===================

Two new ways to play Delver. Choose an empty save slot and press Play, and pick one.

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

Choose an empty save slot on the main menu and press Play. A window asks what the new game is:

- Delver: the game as it comes.
- Adventure: asks what a death is to be, then begins in the town. The elder has your first work; J (or the pause menu)
  opens the quest log. One Life ends with the first death. Lost and Found wakes you at the last fire you rested by, with
  your pack and gold left where you fell to be fetched. Safe Return wakes you there with everything.
- Custom Game: choose the style and the rest, then press Start. Point at a setting to see what it does.

What you began last is chosen first next time. A slot with a game in it goes on as it was.

The map shows one floor at a time: the mouse wheel or the arrow keys show the others.

GOOD TO KNOW

Windows only. Adventures and custom games give no Steam achievements. With Delver Multiplayer 0.6.0 or later on as well, a new co-op
run is a Custom Game when that was the last kind of game its host began from the menu (begin a Delver game for normal Delver);
every player needs both mods. This is new, and was tried on one PC only. With Delver HD, its look changes a little as you pass from floor to floor. If something goes
wrong, please send customgame-log.txt and modloader-log.txt from Delver's folder.

Code mods are not sandboxed: they run with the same access to your PC as the game.

UNINSTALLING

Finish or erase your adventures and custom games first: they need this mod to be played. Take the line out of Delver's launch
options and unsubscribe. To take the code mod loader out of delver.jar as well: right-click Delver > Properties >
Installed Files > Verify integrity of game files (keep it if you use Delver HD or Delver Multiplayer).
