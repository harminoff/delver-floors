# Putting Delver: Expeditions on the Steam Workshop

Uploading is done with your own Steam account by `tools\upload-workshop.ps1`. Steam must be running and signed in; the
script asks for no name or password. Close Delver first: the uploader uses the Steam library in DelvEdit.jar, which
can't reach Steam while the game has it open. It needs Java 22 or later on the path. Commit before uploading.

The item (3857804938) is **public**, and people are subscribed to it: an upload goes to them at once.

## Harminoff's Mod Loader

The page and the players' README send players to the loader's installer, so both need its Workshop id. Put the number, and
nothing else, in `workshop\loader-id.txt` once the loader's item exists, and commit it: the scripts put it in place of
`{LOADER_ID}` in the description, the change notes and `README.txt`. While the file is empty the package can be made for
trying (it warns), and `upload-workshop.ps1` refuses to upload.

After the upload, list the loader as a required item of this one, with the loader repository's `tools\workshop\SetRequired`.

`setup\CustomGameSetup.jar` stays in the item for good, at that place: the launch options of everyone set up before the
loader name it, and without it their Delver does not start. The package script fails when it is not there.

## Updating

1. Add a `## <version> (<date>)` heading at the top of `CHANGELOG.md`, and write `workshop\changenotes.txt`. Commit.
2. `.\tools\package-workshop.ps1` builds and checks `dist\Workshop\CustomGame`.
3. `.\tools\upload-workshop.ps1 -Check` says what would be sent, and what Steam has now.
4. `.\tools\upload-workshop.ps1` uploads it. Who can see the item stays as it is.

`-Visibility public`, `friends` or `private` on an upload changes who sees the item. `-NoDescription` leaves the page's
text alone. The first upload was made with `-Create -Visibility private`, and the item has been made public since; its id is in
`mod\DelverFloors\modInfo.json`, so later uploads go to the same item.

## The page

- `description.txt` (Steam's BBCode, under 8000 bytes) and `README.txt` (goes in the package): keep them in step.
- `modPreview.png`: the title picture, square and under 1 MB: the fire in the Adventure's town on seed 159100, the chapel behind it
  (`/place?x=89&y=88.5&feet=1.5&bearing=245&pitch=17.5&hold=1` with `fieldOfView` 56 in `save\options.txt`, the square from 365 dots in),
  the edges a little darker, with DELVER EXPEDITIONS in blocky letters drawn for it, light at the top to orange below. Look at it 200 dots
  wide too, as the Workshop's lists show it.
- `screenshots\screenshot-*`: the pictures beside it, in name order, each under 1 MB. Every upload puts exactly these on the page.
  First the Adventure as a player meets it (the town, its square, the elder's first job, the notice board, the strongbox), then the map (M)
  of each kind of dungeon, every floor of it in one picture, in the order the description lists them: the maintainer asked for the maps, not for
  pictures of play in them, and for the castle from its first floor up. Each floor's page is cut to its map, with the page's own words under it.
  The Adventure's are 1920 by 1080 and the maps' 2560 by 1440, all from a test game with Delver HD (`make-test-copy.ps1 -WithHD`) set to Cinematic. Delver HD needs its maps
  for the walls and floors to stand out: a copy of `mods\HD-Maps`, which its "Maps for textures" window makes, in the test game's
  `mods`. The log then says "using normal and shine maps". The town is seed 159100. The maps are the pit (seed 9, 8 floors), the mazes
  (seed 1, 16 floors), the castle (seed 9, 8 floors) and the stacked dungeon (seed 3, 16 floors), with every square marked seen by a line put in
  the test copy only (`Tile.seen`, then `level.mapIsDirty`), as `/floorsmap?reveal=1` leaves out other floors. Nothing of the story past the
  town is shown.

An upload that ends with "still at its old address" has left those pictures broken on the page (404), and sending the same files again
does not mend it: Steam points the page at the copies it threw away (2026-12-26; it happened to two that changed places, and to those it
"had lost"). Give each a comment in its file, which changes nothing seen but makes it a new file to Steam, and upload again.

## Trying it as a subscriber

1. Subscribe, and let Steam download it. Take any copy of the mod out of the game's own `mods` folder.
2. Subscribe to Harminoff's Mod Loader too, and run its `Install.cmd` once. (With this mod's, Delver HD's or Delver
   Multiplayer's old launch line that is not needed: the line puts the older loader in.)
3. Start Delver from Steam. `modloader-log.txt` says `Started delverfloors.Main`, and Play on an empty slot asks what the new game is.
