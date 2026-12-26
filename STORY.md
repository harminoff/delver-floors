# The Adventure's story

What the story of an Adventure is, and how it is built. It was a plan first (2026-12-21), written after a first play in
which the elder's first quest was to kill bats and the only wand in the pack was a greater fire wand; all of the plan is
built. What was found while building it, with the figures, is in `OVERWORLD.md`, thirteenth to twenty-third steps. Nobody has
played it from start to end yet.

## The story

Four acts and an ending. Every Adventure has it.

1. **A quiet town.** The player is a newcomer taking odd jobs. No beasts in the land but the slimes at the pond, no cave
   mouths open, the board shut. Five small jobs from the elder teach the game: picking up, hitting, the roads, the
   traders, one easy fight.
   All through it the ground trembles now and then, a little harder with each job done, and nobody knows why.
2. **The day the ground split.** The last job is to fetch a stone tablet that lies before the old stones on a hill. Lifting it
   starts the day: the ground shakes, the player's eye is turned to the hill, and a broken castle rises out of it with nothing
   written over it; the sky turns, the four cave mouths burst open, beasts come up into the land, and looters run into the square.
   The player takes the tablet back to the elder, who reads it ("While this stone lies, the hill sleeps") and knows what he has done. The board opens. With the looters seen off, the elder tells what must be done,
   the saddler sews a pocket onto the player's pack, and the smith, whose town was just robbed, has a strongbox to sell (110 gold).
3. **The uproar.** Eleven tasks from the elder: three lairs to clear, then a small task and a keepsake to fetch in each of the
   four places. A place whose two tasks are both paid is *laid to rest*: what was slain there stays down, and one of the
   castle's four wards breaks (a tower's fire goes out and a length of its wall falls), and the player's
   pack is given another place, five more than at the start by the end of it. The fourth opens its gate.
4. **The castle.** The elder's last task: go in and slay its lord. Behind the gate are four small floors of the dead, gone
   up: the gatehouse, the garrison, the great hall and the lord's chambers, with the lich at the top, four of his dead about
   him. Then down again and out.

**The ending.** The lord slain and the elder told, the sky clears and a card tells what came of it. The castle is the town's
and the player's: fires on its towers again, and before its gate four of the town's folk, round the fire to rest by and wake
at that has been there since before the castle rose (none in a One Life land), with a second strongbox that opens on the same
things as the first. What fell in the castle stays down. The game goes on: the elder has a word for the player, and
the board, the traders and the far entrances work as before.

**Who the enemy is.** Only the game's own monsters, under the names the mod gives them; no art of ours. The
*looters* are the game's thieves, who come for what the town has while it is in uproar. *What came up* is the game's
beasts outdoors (spiders, slimes, bats, worms, floating eyes). The castle's lord is the game's one boss, the lich: the dead are his (skeletons,
their mages, minions and skulls), and the castle rose for him.

### The first jobs (act 1)

| # | Job | Kind | What it pays | What it teaches |
|---|-----|------|--------------|-----------------|
| 1 | Pick 5 wild apples in the wood by the town | gather | a worn dagger, bread | the tasks on screen, the map, picking up |
| 2 | Fell trees and bring 4 logs to the smith | gather | a sword | swinging a blade |
| 3 | Carry a parcel to the hermit's camp | deliver | 20 gold, leather armour | the land, a faint path to follow from the town's gate and its signpost, how far things are; putting armour on |
| 4 | Kill the three slimes at the pond | clear | two health potions | a fight on the ground |
| 5 | Fetch the stone tablet from the old stones on the hill | visit | 35 gold, a shortbow and arrows | where the castle is, seen to rise; a bow for the looters, before any flier |

The player begins with nothing at all (`OverworldKit`), so each job pays what the next one asks for: a blade before the trees,
armour before the first fight. After these they have a sword, leather armour, a bow, two potions and 55 gold, and nothing they did
not earn. The first two lairs of act 3 pay for whatever they are weakest in (a buckler and a cap, as a rule, the sword being as good
as their level gives), the third a first wand with a potion.

### Lands that lack something

- **No hill** (7 lands in 950: seeds 161 and 242 are two): no castle rises, and the elder and the Story page speak of none. The story
  ends as the last place is laid to rest: the elder says that in the old tales a castle would have come up out of the hills, that
  none has and now none will, the sky clears, and the card tells of the old places in the castle's stead. There is no last
  task, and nothing is made the town's.
- **Fewer than four places by the town** (seed 161 has three): the story counts the places the land has. The castle, if there is one, has the missing
  ones' wards broken with the first place laid to rest, so its gate opens with the last.

## How it is built

| What | Where |
|------|-------|
| Which act it is, the day the ground splits, places laid to rest, the ending and its card, the Story page | `OverworldStory` |
| What a new Adventure begins with (nothing), and the blade the elder lends to a player with none | `OverworldKit` |
| What a job, a lair or a notice pays | `OverworldRewards`; the first jobs' in `OverworldWood.chores` |
| The pack's new places, the smith, the strongboxes in the square and before the castle | `OverworldStore`, `OverworldStoreWindow` |
| The woodlot, the pond, the first jobs | `OverworldWood` |
| The elder's tasks and words; how far they have gone, and what mends one that can't be done | `OverworldQuests`, `OverworldQuestWatch` |
| The castle outdoors: hill, stones, rise, wards, gate, lord and guard, and who is before its gate when it is ours | `OverworldCastle` |
| The castle behind the gate, with the dead in it | `Castle` (`Settings.dead`), asked for by `Overworld.behind` |
| The mouths shut and opened, the lairs filled, the looters' waking calm | `OverworldOpenings`, `OverworldCreatures`, `OverworldStory` |

- **The record** is a hidden trigger `dfo-story` in the outdoor level, `story 1|act|rested|stage`, from the day on with
  `|step` (1 the ground shakes, 2 it has split, 3 the looters are about, 4 over) and `|ended`. A line of it is kept on the player
  too (`OverworldStory.write` keeps both in step), so it can be read inside a place, where the outdoor level is not to hand:
  `OverworldStory.act(game)` answers anywhere.
- **What calls what.** The tablet picked up (`OverworldQuestWatch.reached`) calls `choresDone`, which begins the day and
  `OverworldScene`, the castle's rising watched. The elder pays for the tablet with the looters about. Paying a place's second task
  calls `rested`, which calls `OverworldCastle.stage(game, n)`. Paying the last task (or, with no castle, the last place) calls `ending`.
- **The castle is one task and one way down like any other**, so the log, the tasks on screen, the save, the map and the
  rules of death treat it as they do the rest.
- **To try a part of it**: `/story` (`event=1`, `rest=K`, `end=1`), `/keep?stage=N`, `/chores`, `/store`; the parts `chores`, `event`, `chain`,
  `ending`, `store` and `castle` of `test-overworld.ps1`, and `own`, `floors` and `castle` of `test-death.ps1`.

## The rules of death in it

What a death is (`OverworldDeath`, `Settings.death`) is chosen as an Adventure is begun. What the story owes it:

- **The first fight must not end a One Life game unfairly.** The pond's slimes are at level 1 and asked for after the
  sword and the armour are paid: with the sword alone, a player who never steps back fell to them 7 times in 10. The looters
  come after the potions and the bow too, three of them at level 1, no enemies until struck or come near to.
- **The elder's first words tell of the fire**, where the land has them: rest there, and it is where you wake.
- **Things asked for are kept through a death** only if `OverworldDeath.quest` knows their names.
- **What is in the strongbox is not lost** with the pack, and the pack's places stay; in One Life they go with the save. A thing a quest
  asks for that is locked away is not carried, and is never given twice.
- **Laid to rest means its monsters stay dead.** With Lost and Found a place's monsters come back at each rest, until it
  is laid to rest. The castle's do until its lord is slain; the lord himself never comes back.
- **No fire inside.** A death at the top of the castle is the whole way up again from the fire at its gate, so it has
  four small floors and not the six it first had.
- **A pack lying where the castle rises** or a wall falls is moved to open ground beside it.

## Decided (2026-12-21)

1. **After the castle falls** the game goes on, with an ending of our own; the game's win screen is not called.
2. **No art of our own.** The story is told with the game's monsters.
3. **The places by the town** open the gate, four in nearly every land.
4. **One woodlot** by the town has the trees that can be felled.
5. **Old saved games** need not keep working: the mod is in beta, and an Adventure saved with an older build is not looked after.

## How it was made

In five branches, each a T3 Code thread with a worktree and a port of its own: the base (`feat/adventure-base`: the kit, low fliers, the record), then side by
side the first jobs (`feat/adventure-chores`), the castle outdoors (`feat/adventure-castle`) and the day (`feat/adventure-event`), then this
last, `feat/adventure-finale`.

## Not in it

Houses that can be gone into, trade (selling), co-op in an Adventure, Delver HD's look outdoors, and the castle seen from outside matching the one inside.
