# Delver: Expeditions

An adventure, and dungeons of stacked floors, for [Delver](https://store.steampowered.com/app/249630/Delver/) 1.08.
[On the Steam Workshop](https://steamcommunity.com/sharedfiles/filedetails/?id=3857804938). (The code calls it by its first name, Delver
Floors.)

![The town at evening](workshop/screenshots/screenshot-01-town.jpg)

Press Play on an empty save slot, and choose what the new game is:

- **Adventure**: a land made new for every run, with a town, a story told through quests, a notice board that never runs out, and
  dungeons behind doors in the hills.
- **Custom Game**: one of the dungeons by itself (the Pit, the Downward Maze, the Layered Maze, the Castle or the Stacked Dungeon). All
  its floors are in one level: look over an edge, see the floors below, and walk or jump down with no loading.
- **Delver**, as it comes.

## Playing it

1. Subscribe to [Delver: Expeditions](https://steamcommunity.com/sharedfiles/filedetails/?id=3857804938) and to
   [Harminoff's Mod Loader](https://steamcommunity.com/sharedfiles/filedetails/?id=3863781492) on the Steam Workshop.
2. Once, on Windows: in Steam, right-click Delver > Manage > Browse local files. Click `steamapps` in the address bar, open
   `workshop > content > 249630 > 3863781492` and double-click `Install.cmd`.
   Once, on a Steam Deck (made for it, not tried on one yet): the steps are on the loader's page.
3. Press Play in Steam. No launch options are needed.

It works beside Delver HD, and Custom Games can be played together with Delver Multiplayer.

## Building it

You need Windows, Delver 1.08 and a JDK of 9 or later on the path (22 or later to upload). Scripts look for Delver in `C:\Program Files (x86)\Steam\steamapps\common\Delver`, and take `-GameDir` for anywhere else.

```powershell
.\tools\make-test-copy.ps1 -Fresh    # builds, and makes a throwaway copy of the game in test\game
.\tools\play.ps1                     # play your build there; the real game and its saves are not touched
.\tools\check.ps1                    # after a change: runs the checks that change can break
```

## Where to read on

| | |
|---|---|
| [AGENTS.md](AGENTS.md) | For whoever changes this code, person or AI agent: the rules, where things are, how to test |
| [docs/HOW-IT-WORKS.md](docs/HOW-IT-WORKS.md) | How floors are stacked in one level, with what was measured |
| [docs/OVERWORLD.md](docs/OVERWORLD.md), [docs/STORY.md](docs/STORY.md) | The Adventure: its land and quests, and its story (**spoilers**) |
| [docs/CASTLE.md](docs/CASTLE.md), [docs/MAZE-LAYERS.md](docs/MAZE-LAYERS.md), [docs/CROSSOVER.md](docs/CROSSOVER.md) | The Castle, the Layered Maze, and passages over and under each other |
| [docs/STATUS.md](docs/STATUS.md), [docs/LESSONS.md](docs/LESSONS.md) | What is done and what is not; what cost time once |
| [workshop/UPLOAD.md](workshop/UPLOAD.md) | Putting a new version on the Workshop |
| [CHANGELOG.md](CHANGELOG.md) | What changed |

## The other Delver mods

| Repository | What it is |
|---|---|
| [delver-mod-loader](https://github.com/harminoff/delver-mod-loader) | Runs code mods, and puts their tools in the game. All the others need it. |
| [delver-texture-mods](https://github.com/harminoff/delver-texture-mods) | Delver HD: light, water, lava and solid things; Minecraft packs made into Delver ones. |
| [delver-multiplayer](https://github.com/harminoff/delver-multiplayer) | Co-op. |
| [doom-delver](https://github.com/harminoff/doom-delver) | Doom maps, converted and played in Delver. |
| [DelverDiorama](https://github.com/harminoff/DelverDiorama) | Delver seen from above, in 2.5D. |

## Licence

[MIT](LICENSE): use it, change it and share it, and keep the notice.

The licence covers what was made for this mod, not what is other people's:

- Delver, its art and its data are Priority Interrupt's, also where they show in pictures.

This is an unofficial fan mod, and needs your own copy of the game. No game code is in here.
