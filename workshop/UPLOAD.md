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
- `modPreview.png`: the title picture, square and under 1 MB: the Adventure's town on seed 9 from above (a test game's
  screen, `/place?x=99.5&y=97&feet=9&bearing=270&pitch=-18&hold=1`, its middle square), with DELVER EXPEDITIONS in
  blocky letters drawn for it, light at the top to orange below, with a dark edge and shadow.
- `screenshots\screenshot-*`: the pictures beside it, in name order. Every upload puts exactly these on the page. They are
  1280 by 720, from the test game with Light set to Bright: pit seed 9, maze seed 1, dungeon seed 3.

## Trying it as a subscriber

1. Subscribe, and let Steam download it. Take any copy of the mod out of the game's own `mods` folder.
2. Subscribe to Harminoff's Mod Loader too, and run its `Install.cmd` once. (With this mod's, Delver HD's or Delver
   Multiplayer's old launch line that is not needed: the line puts the older loader in.)
3. Start Delver from Steam. `modloader-log.txt` says `Started delverfloors.Main`, and Play on an empty slot asks what the new game is.
