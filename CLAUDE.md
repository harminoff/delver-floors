# CLAUDE.md

Delver Floors is a test of one idea for [Delver](https://store.steampowered.com/app/249630/Delver/) 1.08 (Java 8,
libGDX): floors stacked one above the other in a single level, so the player walks down a stairwell or drops
through a hole to the floor below with no loading, and sees one floor from another. It is a code mod, started by
the code mod loader. This file is the orientation for a new session. The depth is in `README.md`: the idea, what
was proved with what figures, how to build and run, and what is not done. Read it before changing anything.

## Where it stands (2026-12-14)

- **A proof, not a mod to play.** No monsters, no saving, nothing to do but look and walk. Not on the Workshop.
  The repository is local only, with no remote.
- **Proved with three floors.** Each floor is seen from the others through the holes and stairwells. Crossing is
  invisible going down and up, and a fall from the top floor crosses twice. Drawing the other floors costs about
  0.01 ms a frame on the tiny test level. The figures are in the README.
- **Run only with the current code at 3 floors.** Two floors were proved with the earlier code. 1 and 4 floors
  are allowed by the setting but have not been run since floors became a setting.
- **Clashes with Delver HD.** Both mods replace the game's world shader, so they can't run together yet. The test
  copy runs this mod alone.

## Rules that must hold

1. **No game class is changed or replaced, and no game file is changed.** The mod works through public fields,
   reflection and subclasses. `FloorsProgram` is a libGDX `ShaderProgram` built from the game's own shader text,
   changed in memory; no shader file is shipped.
2. **No game code or art in the repository.** The decompiled game is read-only reference outside it (below). Never
   copy from it, from the game's extracted files or from other mods.
3. **The user's real game is never touched by a test.** Tests run only from the copy in `test\game`. Scripts read
   `delver.jar`, `delver.jar.original` and `jre-x64-windows` from the Steam install and write nothing there. The
   real saves and the Workshop folders are never read or written.
4. **Stop only the game you started.** `tools\stop-test.ps1` stops the one in `test\game.pid`. Ask before closing
   the user's own game or the DelverHD app.
5. **Without `DELVERFLOORS_TEST` the mod does nothing.** Keep it that way while it is a test, so a copy left in a
   real `mods` folder changes nothing.
6. **Build output stays out of git**: `test\`, the compiled classes, `dist\`, every `build\`. Commit only when
   asked. Ask before adding a remote or pushing.

## Where things are

| Path | What |
|------|------|
| `mod\DelverFloors\src\delverfloors\Main.java` | Started by the loader. Starts the test game, swaps in the tower, moves the player between floors (`crossIfDue`). |
| `mod\DelverFloors\src\delverfloors\Tower.java` | Builds the test level and holds every height: `floorOf(k)`, `ceilingOf(k)`, each floor's band (`bandLow`, `bandHigh`, split in the slab at `splitUnder`), the crossing height (`crossUnder`, on the feet) and `OFFSET`. |
| `mod\DelverFloors\src\delverfloors\FloorsProgram.java` | The world shader with the height band, and the drawing of the other floors, moved into place. |
| `mod\DelverFloors\src\delverfloors\DevServer.java` | The test requests, listed at the top of the file. |
| `mod\DelverFloors\java\main.txt` | Names `delverfloors.Main` for the loader. The compiled classes go beside it (git-ignored). |
| `tools\` | `build.ps1`, `make-test-copy.ps1`, `run-test.ps1`, `stop-test.ps1`, `test-floors.ps1` (every proof). |
| `test\` | Git-ignored: the game copy (`test\game`), its output (`test\game.log`), pictures and figures (`test\shots`). |

Outside the repository, on the user's PC:

- `..\Doom Delver\reference\delver-decompiled`: the decompiled game, the source of truth for how it works.
  Check every signature there. Read only.
- `..\Delver Texture Mods`: Delver HD (Workshop item 3848328436) and the code mod loader (`tools\modloader`).
  Its `HeldMirror.java` and `WorldProgram.java` are where the drawing tricks used here were learnt.
- `..\Delver Multiplayer`: two-player co-op (Workshop item 3855135530). It shares one level between two games,
  so a tower of floors in one level should suit it.
- Don't change either of those repositories from here.
- `C:\Program Files (x86)\Steam\steamapps\common\Delver`: the real game. Its `delver.jar` has the loader;
  `delver.jar.original` is the untouched one, which is compiled against.

## How it works, in one page

- **Side by side, looking stacked.** A Delver level is a flat grid with one floor and one ceiling per square, so
  the floors are laid side by side in one level: floor k is the map's columns `k*OFFSET` to `(k+1)*OFFSET`
  (`OFFSET` is 51), each floor 3 squares lower than the one above. Every floor uses the same local places, so a
  spot on floor B is the same spot on floor A moved `OFFSET` east.
- **Drawing.** Each floor is drawn only as a band of heights, from the middle of the slab above it to the middle
  of the slab below it. The game draws the floor the player is in, cut to its band. Once a frame,
  `FloorsProgram.end()` runs as the game first ends the world shader (after its batched models, before the
  level's pieces). It then does two things:
  - hides every other floor's real pieces from the game's own pass (`chunk.visible = false`);
  - draws each other floor's pieces that fall in the view, moved into place by changing `camera.combined`
    around the draw, each cut to its own band.

  The picture is therefore the same whichever floor's part of the map the player stands in.
- **Crossing.** Every frame, before the game moves anything, `Main.crossIfDue` checks the height of the
  player's feet. Past the crossing height in a stairwell or a hole, it moves the player by `OFFSET` to the
  neighbouring floor, keeping speed, fall and facing. It keeps checking in the same frame, so one fall can cross
  several floors.

## Build and test

PowerShell, from the repository's folder. `build.ps1` and `make-test-copy.ps1` take `-GameDir` for a game
somewhere else.

```
.\tools\make-test-copy.ps1 -Fresh   # copy the game and its Java into test\game, wipe its saves, build, install
.\tools\run-test.ps1 [-Floors N]    # start the copy with DELVERFLOORS_TEST=1; output in test\game.log
.\tools\test-floors.ps1             # every proof: pictures and results.txt in test\shots (expects 3 floors)
.\tools\stop-test.ps1               # stop the copy run-test.ps1 started
.\tools\build.ps1 [-Install]        # compile only (and copy into test\game)
```

- **Java versions.** The mod is compiled with `javac --release 8` against `delver.jar.original`, because the
  game runs on its own Java 8. The JDK on the path is newer. It compiles for 8, but it can't run the loader, so
  the game is run with `test\game\jre-x64-windows`.
- **Test options**, as environment variables (see the top of `Main.java`): `DELVERFLOORS_TEST=1`,
  `DELVERFLOORS_FLOORS` (1 to 4, 3 by default), `DELVERFLOORS_SLOT`, `DELVERFLOORS_PORT`,
  `DELVERFLOORS_SHOTS`.
- **Dev server.** It answers on `127.0.0.1:47830`, never 47811, which is Delver HD's. Its requests are
  `/status`, `/place`, `/shot`, `/walk`, `/cross`, `/auto`, `/diff`, `/fps`, `/other` and `/limit`.
- **A passing run** means three things: the figures in `results.txt` hold, `test\game.log` has no exceptions,
  and you have looked at every picture yourself. A figure alone has misled before.
- **Proving a crossing is invisible.** Picture the same eye before and after a forced crossing, standing still.
  For walks and falls, compare with the same run with crossing off (`/auto?on=0`).

## Lessons

- `Start-Process` doesn't quote its arguments, and the repository's folder has a space in its name.
- A picture read from the screen is the last frame shown, drawn before the current job ran. Wait 60 frames or
  more after moving the player. The first picture after a long move once differed from a later one.
- With no frame cap the game runs at about 6,000 frames a second, so movement per frame is tiny. Use
  `/limit?fps=60` when comparing frames of a walk.
- The world's height is the shader's y, so the cut is on `a_position.y`. `ShaderInfo.setAttributes` keeps a
  reference to `camera.combined`, so changing that matrix before a draw moves what is drawn. Put it back after.
- Holes lined up straight down can't be seen through: a column 2 wide and 6 deep shows only its walls and the
  next floor. Nest them instead, each hole a ring bigger than the one below.
- A floor's colour in a picture is its texture times the light. The icy floor under plain light looks green. A
  green tint on floor B came from that, not from floor C's light leaking across, so check the light before
  blaming a leak.
- Going up stairs, the game lifts the player a whole step at once and eases the eye up over about 27 frames
  (`Actor.stepUpTick`; `GlRenderer` adds `getStepUpValue()` to the eye). The frames after a step change the most,
  with or without a crossing.
- Drawing the other floors only checks what falls in the view (`frustum.boundsInFrustum`), not what hides what. A
  floor behind a slab is still drawn if it is in the view.
- Pieces of the map with no open square aren't kept, so `/status` shows 6 pieces for the 153-wide tower.

## Open questions (do not act on these unasked)

- **Working with Delver HD.** Either Delver HD's shader takes the same height band (two numbers) and Delver HD
  draws the other floors, or this mod adds the band to whatever world shader is in place.
- **Draw a floor only through the holes and stairwells that lead to it**, so a floor that can't be seen costs
  nothing on a full-size level.
- **Everything on other floors but walls, floors and ceilings**: monsters, items, sprites, decals, water. None of
  it is drawn there yet.
- **Monsters, paths, sound and light across floors.** To the game, another floor is 51 squares or more away. A
  real builder would copy lights near the stairs and holes.
- **Saving** the tower, with the player possibly in another floor's part of the map.
- **Real dungeon floors.** The game generates each floor on its own; they would need lining up, with the ladders
  turned into stairwells or holes.
- **Multiplayer**, with Delver Multiplayer.
- **Floor width.** Floors were widened from 34 to 51 squares while chasing the green tint above, and can probably
  go back to 34.
- Whether this becomes a mod of its own to play, or part of another.

## Conventions

- Commits are conventional, with scopes `floors` (the mod), `tools` and `docs`. The subject says what the player
  or the tester now sees, in plain words, lowercase, at most 72 characters. The body says why, and what was
  measured.
- Docs, comments and messages use plain words for what the player sees ("picture", "light", "floor"), not
  graphics jargon, and British spelling ("colour"). Match the style of the file you are in.
