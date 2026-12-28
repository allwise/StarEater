# Star Eater

You are the `o`. Eat the `*`. The `E`s and `S`s are coming for you.

The trick, same as in the original: **you can walk off one edge of the screen and come out of the
other, and the enemies never worked that out.** They take the plain route across the field, so a
well-timed wrap sends them trudging all the way back.

This version turns that idea into a roguelite: every level rolls a random mix of rules, the
difficulty keeps climbing, every tenth level is a boss, and a permanent skill tree carries you a
little further each run. Every run has a six-letter seed key, so two people can play the very same
run and compare.

There are four ways to play, and they open one boss at a time:

| Mode | What it is | Opens |
|---|---|---|
| **Campaign** | Thirty levels, three bosses, and the skill tree to grow into. Beat the third boss and it is complete. | from the start |
| **Arcade Matrix** | No skill tree. Every level is the classic grid. | boss 1 |
| **Arcade Flow** | No skill tree. Every level glides: glide, scroller or orbit, never the grid. | boss 2 |
| **Endless** | No skill tree. One level, dealt once, that never ends: each quota is a wave, and each wave is harder. | boss 3 |

On Android the game is free to try: the **demo** is the campaign up to and including the first boss
(levels 1 to 10), Arcade Matrix (which that boss opens), a small skill tree (Aegis I, Thrusters I and II,
Gravity Maw I; the demo banks 60% of the stardust it earns), seeded runs (stopping at level 10) and the daily run (fully playable, five tries a day). Skills bought before are kept and wait for the unlock. One in-app purchase, **UNLOCK FULL GAME** (Google Play product
`full_game`), opens levels 11 to 30, Arcade Flow and Endless. It is offered when a demo run beats the
first boss - buy it there and the run carries straight on into level 11 - and on the MORE page, with
RESTORE for a reinstall or a new phone. There are no ads and nothing else to buy. On desktop there is
no store and the whole game is open (`trial=1` pretends otherwise, with a purchase that goes through).

Built with **Kotlin + [libGDX](https://libgdx.com/)**. Runs on desktop today; the Android module
shares all of the game code.

## Running it

You need a JDK (17 or newer). Nothing else.

```bash
./gradlew lwjgl3:run
```

Build a single runnable jar (ends up in `lwjgl3/build/libs/StarEater-<version>-desktop.jar`):

```bash
./gradlew lwjgl3:dist
```

Run the tests:

```bash
./gradlew core:test
```

### Controls

| | Keyboard | Touch / mouse |
|---|---|---|
| Move | Arrow keys or WASD | Drag anywhere (a floating stick), or tilt the phone |
| Step once (classic levels) | Tap a direction | Quick tap towards where you want to go |
| Top button: Overdrive *(skill)*, or pocket 1 | `SPACE` or `1` | Tap it |
| Middle button: Nova pulse *(skill)*, or pocket 2 | `E` or `2` | Tap it |
| Bottom button: pocket 3 | `C` or `3` | Tap it |
| Pause | `ESC` or `P` | The `||` button in the status strip, or the back button |
| Music on/off | `M` | Volumes are in the options, which are also the pause menu |
| Fullscreen | `F11` | |

Menus work with the mouse, a finger, or just arrows + `ENTER`.

The title screen has two pages. The front one is what there is to play - START (the campaign), the DAILY
RUN, each other mode once its boss is beaten (until then a line says which boss opens the next one),
and the skill tree with the SKINS shop beside it. The daily run is a mode of its own (below): its button counts down to tomorrow's seed,
and its star sends out rings until you have started today's. MORE holds the rest: seeded runs, high scores, how to play and the options.

The three action buttons run down one edge of the field - top, middle, bottom - on the right, or on
the left if the picture has been slid left to put the joystick pad on the right. In the campaign
they are pictures, like the pockets: Overdrive's arrow (dim while it recharges, a ring filling round
it) and the Nova burst, which charges as you eat.

### Options

Under MORE on the title screen - and the pause menu *is* the options, so volume, the side the
picture sits on and the controls can all be changed in the middle of a level. RESUME goes back to
it; tilt steering takes however the phone is held at that moment as level.

- **Music** and **sound** volume, ten steps each (0 is off).
- **Screen: left / centre / right.** The picture is always 16:9. On a screen wider than that, this
  slides it to one side while a level is being played, so the spare width ends up under one thumb.
  The bar left over is marked out as a joystick pad, and the floating stick works and is drawn out
  there, so steering never has to cover the game. Menus and every other screen stay in the middle,
  with their backdrop running out to the edges; a small diagram beside the buttons shows where the
  picture will go. A fresh install starts on **left**.
- **Tilt steering** (phones and tablets): lean the device the way you want to go. However it is held
  when a level starts counts as level, and it re-centres after every pause. Three sensitivities. In
  classic levels a firm lean is a held direction. While tilt steers, touch is for the buttons only:
  no floating stick and no tap-to-step, so a hand resting on the glass cannot fight the lean.
- **Vibration** (where there is a motor), on unless turned off. A faint tap for each star (a firmer
  one for the rare ones, a thump for a Nova), a hard double thud when you are eaten, a firm knock
  when a shield takes a hit, two taps for a level cleared, a rolling rumble for a boss going down,
  and smaller ones for Overdrive, items, pick-ups, the Warden sealing the edges, an enemy biting
  through your Serpent tail and the Countdown's last five seconds - plus the taps on the slot reels
  and the initials wheels. Star taps on a big combo are thinned out so they never run into a drone.
- **Screen shake**, off unless turned on: the picture jolts on big hits - a shield going, being
  eaten, a boss falling, the edges slamming shut.

## How a run works

(This is the campaign. The arcades and Endless differ as described further down.)

1. **Level 1 is always the original**: classic tile movement, no twists, `E` and `S`.
2. Every level after that rolls **1 to 5 rules**: one movement mode plus up to four modifiers. Early
   levels roll few rules, later levels roll more. The briefing deals them out on a **slot machine**:
   one reel for the movement mode, four for the twists, and a reel that lands on a blank is a twist
   you were spared. Which reel deals what, and the order they stop in, is shuffled every time; one
   press stops them all if you are in a hurry.
3. Each level also rolls its **roster** of enemy types from the ones unlocked so far.
4. Eat the level's **quota** of stars to clear it. The quota grows every level, then drops back by
   seven after each boss: the twists and the enemies keep piling on as before, and the star count
   gives a little back so that a late level is no longer than an early one.
5. Every tenth level is a **boss**. The third one, on level 30, is the end of the campaign.
6. Get eaten and the run ends. Your **stardust** is banked and can be spent on the skill tree.

Every boss is a **checkpoint**: once you have beaten the one on level 10, a FROM LEVEL button
appears next to PLAY and new runs can start on level 11 (then 21, and so on) instead of level 1.

At the start of a level the `o` beams in, and wears a marker until you first move, so there is no
doubt which thing on the screen is you.

Within a level, enemies start slow and single, then keep arriving, speeding up and getting smarter
the longer you take. Across levels, all of those numbers scale up too: steeply over the first ten
levels, while everything is new, and only gently after that, so the back two thirds of the campaign
are a matter of practice rather than a wall.

In the dark levels (Dark Nebula, Lights Out) there are fewer enemies and they are a little slower,
and anything outside your light shows as a pair of eyes, so nothing arrives out of nowhere. A sun
is a light too: a gravity-well sun shows everything out to half the reach of its pull, and the sun
in the middle of an orbit level lights halfway out to the top and bottom of the field. Black holes
light nothing, so a dark level with a black hole in it is as hard as it ever was.

### Movement modes

| Mode | What it is |
|---|---|
| **Classic** | The original. Everything lives on tiles; one tap, one step. Wraps on all four edges. |
| **Glide** | Thrust and drift like a space shooter. Momentum carries you; wraps on all four edges. |
| **Scroller** | A top-down scroller. Stars stream down from the top; you fly freely but only the sides wrap. It stops quicker than glide, but half a push on the stick still gets close to top speed. |
| **Orbit** | A solar system. A sun (or a black hole) sits in the middle and pulls on everything, stars ride their orbits, and you coast unless you burn. The field is bigger than the screen, so the camera follows you; to make up for it there are more stars than on other levels and a quarter fewer enemies, arriving less often. From level 3. |

### Gravity

Things that pull come in two kinds, in orbit levels and in the Gravity Wells rule alike.

- **Suns** only pull. They come in three stages - a pale dwarf, a golden star, a red giant - each
  heavier than the last (the single strength the game used to have sat between stages two and
  three). Nothing happens if you touch one: fly straight through it.
- **Black holes** pull about like a middling sun, and the black disc is exactly the size of the part
  that kills. It is instant: no shield and no moment of invulnerability helps. Only a Second Wind
  gets you thrown back out, once.

### Modifier rules

| Rule | Effect | Modes |
|---|---|---|
| Dark Nebula | You only see what is near you. Distant stars still glimmer. | all |
| Debris Field | Walls. Smart enemies path around them, dim ones get stuck. A star a magnet lets go of inside one slides out. | classic, glide |
| Shy Stars | Stars drift away as you approach. Cut them off with a wrap. A star magnet fights it, and you can see both: in the far half of the magnet's reach a star still backs off, only slower; inside half the reach the pull wins. (Softened 2026-12-17: they notice you from 3.7 tiles and back off at 3.4 at most.) | classic, glide |
| Fading Light | Stars burn out if you take too long. | classic, glide |
| Swarm | Twice the enemies, each a bit slower. | all |
| Countdown | A clock that only stars can top up. Run out and you take a hit. The clock goes gold to red over the last ten seconds; under five the field flashes red on every tick. | all |
| Meteor Shower | A row or column flashes, then gets flattened. Rocks stun enemies too. | all |
| Restless | No brakes: you can steer but never stop. | classic, glide |
| Serpent | Every star grows your tail (drawn as one joined-up body, so it is plain where it bites), and biting it hurts. It works on them too: an enemy that runs into the tail is stunned and bites it off there, so it is a wall that holds once and then needs to grow back. | classic, glide |
| Gravity Wells | Suns that drag you off course and the odd black hole. One or two in glide (two more in a Deep Space field); in the scroller up to three drift down the screen. Use them as slings: falling past a sun can carry you up to 60% over your top speed for a moment. | glide, scroller |
| Inversion | The edges are solid for you, and open for *them*. | all |
| Deep Space | The field is four screens big and the camera follows you. Arrows on the rim point at off-screen stars. It still wraps. | classic, glide |
| Lights Out | Pitch black apart from a small glow around you. Every star you eat lights up its patch for a few seconds. | all |

Dark Nebula and Lights Out are never rolled together. Deep Space and Gravity Wells only both work
in glide, so on their own they hardly ever met: a glide level with Deep Space now brings Gravity
Wells along more often than not.

### Enemies

| | Name | Behaviour | From level |
|---|---|---|---|
| `E` | Eater | Walks straight at you. Cannot wrap. | 1 |
| `S` | Stalker | Aims at where you are heading, to cut you off. | 1 |
| `B` | Bouncer | Ricochets around diagonally and ignores you. | 2 |
| `Z` | Zoomer | Prowls, lines you up, telegraphs, then charges. | 3 |
| `W` | Warper | The one that learned the trick: takes the wrapped route. It swims: a surge with each pull of its arms, then a glide. | 4 |
| `H` | Hive | Slow, but hatches fast, short-lived mites (`e`). | 6 |

On classic (grid) levels the enemies are their letters, as in the original. Everywhere else they
are drawn as creatures built from the same strokes: the E's arms are jaws that chomp faster as it
closes in, the S slithers, the B rolls, the Z coils and springs, the W flaps, the H swells until a
mite pops out.

"Intelligence" is a single 0..1 dial per level. Dim enemies hesitate, wander and press their faces
against walls; sharp ones lead their target, path around debris and turn on a dime.

### Bosses

Every tenth level is one enormous letter and a couple of minions, with no other twists. There are
no guns in this game, so a boss is not shot down, it is out-eaten: **every star you eat hurts it**,
and the level's quota is its health bar. Bosses cannot be stunned (they are slowed instead) and get
faster as they are worn down.

| Boss | Trick |
|---|---|
| The Devourer (`E`) | Lumbers after you, telegraphs, then lunges. Coughs up mites. |
| The Leviathan (`S`) | A serpent whose whole trailing body is deadly. |
| The Warden (`W`) | Knows the wrap, calls a cross of rocks down on your tile, and **locks the edges**. |

They rotate: level 10, 20, 30, then round again, scaled up.

A boss briefing starts like any other, and then the boss takes the slot machine over: every reel
slams to a stop on its letter.

The Warden's **edge block** is announced so that you can get ready for it: a klaxon, the whole rim
of the field throbbing red, and a countdown across the top for a couple of seconds. Then the rim
turns into a wall of teeth and for six seconds *nobody* wraps, not you and not the Warden, with a
second countdown until it opens again. Any boss can use it: it is one call, `World.sealEdges`.

### Stars

| Star | Value | Notes |
|---|---|---|
| Star | 1 | The plain `*`. |
| Gold star | 3 | |
| Pulsar | 4 | Blinks. Can only be eaten while lit. |
| Comet | 5 | Keeps moving. |
| Nova | 10 | Burns out in a few seconds; eating it stuns everything nearby. |

Every star counts one towards the quota; the value is what goes into your score and your stardust.
Eat stars in quick succession to build a combo multiplier (up to x9; in the daily run the cap
starts at x5 and rises by one with every level, with no ceiling). In the daily a combo that runs
out only slides down one step, but the higher it is the shorter it holds (x5 about 2.3 seconds,
x10 1.7, x20 1.1), so the top gets harder and harder to keep.

Points are made to be felt without getting in the way: each star's points pop up where it was
eaten (larger from x5 up) and fly up to the score as a mote of light, and the score rolls up when
they land, swelling a little in the combo's colour. While the combo sits at its cap a ring breathes
round the o, and reaching the cap plays a chime. The daily shows the cap beside the combo
(`COMBO x6/7`), lit gold for a moment each time a new level raises it, with today's best next to
it. Every 10,000 points the score gives off a short gold sparkle.

### The arcades and Endless

**Arcade Matrix**, **Arcade Flow** and **Endless** leave the skill tree at home. Your kit is whatever
you pick up, plus whatever is in your pockets. Power-ups turn up on the field every ten seconds or
so as tilted squares, and blink out again if you leave them lying.

| Power-up | Lasts | Effect |
|---|---|---|
| Thrusters | the run, stacks x4 | 8% faster each. |
| Frenzy | the run, stacks x3 | Combos last longer. |
| Lucky Stars | the run, stacks x3 | Rare stars turn up more often. |
| Shield | 20 s | Soaks one hit. Popped is popped. |
| Magnet | 15 s | Stars drift towards you. |
| Overdrive | 8 s | 30% faster, straight away. |
| Wrap Echo | 20 s | Wrapping leaves a decoy behind. |
| Supply Drop | at once | Puts a random item in an empty pocket. |

The clocks only run while you are playing, and carry over from one level to the next. What you are
carrying is shown bottom left: timed ones wear a ring that drains, permanent ones show a pip per
stack. These runs still bank stardust, and each mode has a high-score board of its own.

In **Endless and the daily run** (one level that never ends) the shield, the magnet and overdrive
come in two levels instead of running on a clock. The first one picked up is level 1 and stays: a
shield until it takes a hit, a magnet (reach 3.4) and a 10% boost for good. Another one on top is
level 2 for a while, then it drops back to level 1: a second shield gives **7 seconds of
invincibility** (the o flashes through bright colours, and blinks hard in the last second and a
half), a second magnet reaches 5.2 tiles for 15 seconds, a second overdrive is the full
30% for 8 seconds. The HUD shows a pip per level, and a draining ring while level 2 runs.

#### Pockets

You have **three pockets**, each holding one single-use item, and they are the three action buttons.
Before the run you pack them out of your banked stardust. After every fifth level there is a **pit
stop** to restock - but a pit stop only takes what *this run* has earned so far, so it is always a
choice between spending it now and banking it, and every purchase on a run puts the prices up a
quarter. Anything bought on a visit can be put back before you leave.

| Item | Price | Effect |
|---|---|---|
| Overdrive | 30 | 30% faster for six seconds. |
| Stun Blast | 40 | Freezes everything near you. |
| Wipe | 70 | Clears the field of enemies. Bosses only stagger. |
| Flare | 25 | Lights a dark level for twelve seconds, and dazzles the enemies (they lose you) for a few. |
| Shield Cell | 50 | Soaks one hit. Not on a clock: it waits until it is needed. |
| Star Pull | 45 | Every star on the field flies to you. |

A run that never uses anything from its pockets is a **pure run**, and gets a diamond on the board.

#### Endless

One arena - a way of moving, two twists, three kinds of hostile - dealt once from the seed and kept.
There is no clearing it: each quota of stars is a **wave**, and each wave makes the level's numbers
those of the next level up, in place, without stopping. The tune runs three per cent faster every
wave.

### Skill tree and the boards

Stardust buys permanent skills across three branches:

- **Hull** - shields that recharge each level, a once-per-run revive, in-level shield regrowth.
- **Engine** - speed, the *Overdrive* button (30% faster for six seconds, then a breather), *Wrap
  Echo* (wrapping leaves an afterimage enemies chase), and at the bottom, the dearest of the lot,
  *Side Jets*: turn and brake harder in glide, scroller and orbit, no faster in a straight line (the
  grid has no drift to fight).
- **Maw** - a star magnet in three steps (Gravity Maw I is short-reached and gentle, II reaches
  further and pulls harder, III is the wide, full-strength pull), longer combos, rarer stars, more
  stardust (after Maw III), and the Nova Pulse stun.

There is a high-score board for each mode - **Campaign**, **Matrix**, **Flow**, **Endless** - the
daily's diary, and a **Seed** board listing the campaign runs on one seed key, where everyone played
identical levels (`<` and `>` step through every campaign seed you have played, newest first).
Every game-over screen shows your top ten for its mode beside the run, with this run lit up in it
(spelled out as the initials go in), or just under it when it did not make the list.
Two marks do the work that more boards would: a gold star is a campaign run played with the complete
skill tree, and a diamond is an arcade or endless run that never used its pockets.

The score is on the board before the initials are asked for, so closing the game there does not lose it.
Initials go in on three wheels: slide up or down anywhere to turn the lit one, tap to the left or
right of them to move along (or just type).

On Android there are **world boards** too, through Google Play Games: one for each mode and one for
the daily run (only runs of the daily mode go on the daily board, and only on the day they began).
Every finished run is sent, whether or not it made your own top ten, with its level, marks, your
three initials, the seed and your country (two letters from the phone's region setting) tucked into
the score's tag; Play keeps only your best. The game shows them itself, in the same panel as the
daily's: the place, a flag, the initials with the Play Games name after them in brackets
(`KIM (Allwise)`, cut short when long), and the score, your own row lit. The high-score screen has
your list on the left and the world's on the right for every tab (the Seed tab's world side is the
campaign board's top filtered to that seed, so it only finds a seed's runs that made the top 25).
On a game-over screen WORLD swaps your top ten for the world's (and YOURS swaps back). GOOGLE PLAY opens Play's own board.
Signing in is Play's own: the game never throws a sign-in at you mid-run, and the world lists ask
again as soon as you are signed in. Until the Play Console ids are filled in (see CLAUDE.md) none
of it is there.

The skills are deliberately utility rather than raw power - difficulty never stops scaling, so a
full tree raises the ceiling without removing the need to actually dodge.

### The skin shop

SKINS, beside the skill tree on the title screen, is where stardust goes once the tree is full (or
before, if you must). Looks only: nothing in it changes how the game plays. There are five tabs -
**colours** (some of them shimmer), **trails**, **hats**, **symbols** to be instead of the `o`, and
**celebrations**, which go off when you clear a level and when you are eaten - and
one of each can be worn at a time. The first card of every tab is the plain look, and TAKE OFF goes
back to it, so any of it can be switched off. Tapping something you do not own tries it on in the panel.

Most are bought, from 350 stardust (a party hat) to 3000 (the crown) and 3750 (the Big Bang). These are earned instead, and sit
in the shop with a padlock and what it takes until they are:

| Skin | How |
|---|---|
| Ice, Amethyst, Supernova *(shimmers)* | Beat the campaign boss on level 10, 20, 30 |
| Phosphor *(colour)* | Reach level 10 in Arcade Matrix |
| Slipstream *(trail)* | Reach level 10 in Arcade Flow |
| Halo *(hat)* | Reach wave 10 in Endless |
| Propeller cap *(hat)* | Score in the daily run on seven different days |
| Mortarboard *(hat)* | Buy the whole skill tree |
| Hot Streak *(trail)* | Keep a x9 combo going for 15 seconds in one level, any mode |
| Diamond *(symbol)* | Reach level 10 in Matrix, Flow or Endless without using a pocket item |
| Horns *(hat)* | Beat any boss without taking a hit, shields included |
| Laurel *(hat)* | Win the campaign in one run, from level 1 |

**Seasonal hats** are only sold at their time of year, but are yours all year once bought:

| Hat | On sale |
|---|---|
| Nisse hat | 1 December to 6 January |
| Bunny ears | the fifteen days up to Easter Monday |
| Russ cap | 1 to 20 May |
| Flower crown | 15 June to 5 July |
| Witch hat | 15 October to 2 November |

What you had already done counts. A star on the SKINS button means something earned is waiting there.
Trails are not drawn on Serpent levels, where a line behind you is something that bites. Being
invincible still flashes, whatever the colour. In the demo the whole shop can be looked at and tried on,
but only the party hat can be bought and only Ice earned. Anything else earned meanwhile is handed
over with the full game.

### Seeds

Every run has a seed key: six characters such as `STA-R22` (no `I`, `O`, `0` or `1`, so it can be
read out loud). The key decides the whole run: which rules each level rolls, which enemies, the
wall layouts, where the boss is. The same key deals the same run to anyone.

- **START** starts a run on a fresh random key. BACK from the first briefing goes back; from a later one it ends the run. The key is shown in the briefing, in the HUD and on
  the game-over screen, so a good run can be replayed or handed to a friend.
- **SEEDED RUN** lets you type a key, take today's key (the same for everybody that day, and always from level 1), or roll a
  random one, and shows your best scores on it. MODE (top right) steps through every mode you have
  open: a key can be played as the campaign, Matrix, Flow or Endless (the arcade modes start at
  the pockets). A daily's key played as Endless deals the same field as that day's daily.
- On the high-score screen, **tap a run** (yours or the world's) to open SEEDED RUN on its key, in
  its mode (a day of the daily opens as Endless); BACK returns to the same tab.
- After a run, **SAME SEED** replays it.
- The **daily run** is a game mode of its own, on the title screen's front page. Everyone gets the
  same field on the same day, and the day turns over when Google Play resets its daily boards,
  midnight Pacific time (about 09:00 in Norway), so the course and the board change together (a
  countdown shows how long is left; the DAILY button and the game-over screen carry it). It is one long level that never
  ends, dealt like Endless: the wave counter pings over and the arena gets more frantic, the star
  count is capped but their points keep growing, and power-up drops are capped (three a wave, never a
  supply drop). Everyone plays the same **arcade kit** (no skill tree, no pockets), so it is level
  ground. It earns no stardust, only the score. Tries are unlimited in the full game and five a day
  in the demo. The HUD shows your best of the day, and COPY SCORE on the game-over screen puts a
  line like `STAR EATER DAILY 10 Dec - 12345 - LEVEL 7 - allwise.dev/stareater` on the clipboard.
  Its world board is Play's own Today view. On the
  game-over screen the right half is today's world top (the top few plus your own row, read from Play
  and filtered to scores set on today's seed; asked for again a few seconds in, once the score just
  sent has landed). Where there is no Play Games, it lists your last days instead. The daily asks for
  initials whenever a run is the day's best (the one the world board keeps), already filled with your
  last ones, so they can be changed any time. The local DAILY tab is a diary, one row for each day (the best of its tries, newest first,
  the best day shining, its seed key, and the world place it had when last seen, like `#4/21`), kept for 60
  days. A daily begun before the day turned is not sent: Play's board has moved on to another course.

There are five **saved-seed slots**, which work like the preset buttons on a car radio. They sit
beside the button on every briefing, on the game-over screen and on the SEEDED RUN screen: press
and hold one to keep the seed in hand, tap it on the SEEDED RUN screen to bring that key back.

Scores are stored on the device only; comparing with a friend means comparing screens.

### Sound

All of it is synthesised by the game at start-up: pulse, triangle, saw and noise voices in
`core/.../audio/Synth.kt`, with the effects and the six looping tunes written as code in
`Sounds.kt`. The two arcades and Endless each have a tune of their own, all three of them the
original tune dressed differently: tightened into runs of sixteenths for Matrix, slowed and held for
Flow, looped over a galloping bass for Endless. Tunes are streamed from memory a block at a time rather than handed to the platform's
music player, because that is the only way to get a loop with no hiccup at the seam on a phone. After a run, the title tune comes back an octave down and low-passed, as if from the
next room, once the game-over jingle has had its say. There are no audio files in the repository. `./gradlew core:test` also drops every
effect and tune as a WAV into `core/build/synth-preview/`, to listen to without launching the game.

## Project layout

```
core/      All game code. No platform dependencies beyond libGDX.
  sim/       The simulation: pure Kotlin, no rendering or input. Unit-tested and bot-testable.
  meta/      Skill tree, save data, high scores.
  gfx/       Drawing toolkit, the world renderer (with its camera) and the creature animations.
  audio/     The chip synth, the tunes and effects, and playback.
  input/     Keyboard / touch / tilt -> InputState.
  ui/        Screens.
lwjgl3/    Desktop launcher.
android/   Android launcher.
assets/    The font. Everything else is drawn in code.
art/       The icon, as an SVG.
tools/     The script that renders the icons from it.
```

The simulation only ever sees an `InputState` and only ever emits entities plus a list of `Fx`
events, which is what lets the same code run under the unit tests, the bot, the desktop window
and a phone.

### Adding a rule

Rules are self-contained. Subclass `Rule` in `core/.../sim/Rules.kt`, override the hooks you need
(`setup`, `update`, `onStarSpawn`, `onStarEaten`), and register it in `Rules.all` with the level it
unlocks at and the movement modes it supports. The level generator, the briefing screen and the
soak test pick it up from there.

### Adding an enemy

Subclass `EnemyType` in `core/.../sim/Enemies.kt` and implement `think`: write a desired direction
and a pace onto the enemy. The level's movement mode turns that into tile steps or steering, so a
new enemy works in every mode without knowing about any of them. Add it to `Enemies.all`.

### Adding a movement mode

Add a `MoveKind`, implement `Movement` (how the player moves, how an enemy's desire becomes motion)
and return it from `Movement.create`. If the mode wants a field bigger than the screen, set the
spec's `width` and `height` in `LevelGen.build`; the camera takes care of the rest.

### Adding a skin

Add a line to `Cosmetic` in `core/.../meta/Cosmetic.kt` with a price or a goal, and draw it in
`gfx/PlayerArt.kt` (a trail: `gfx/TrailArt.kt`, plus its card in `SkinScreen.swatch`). Sixteen fit on a tab, and
the hats are full.

### Adding a boss

Subclass `BossType` in `core/.../sim/Bosses.kt`, add it to `Enemies.bosses`, and give it a shape in
`Creatures.kt`.

## Android

The `android` module is only included in the build when an Android SDK is configured (a
`local.properties` with `sdk.dir=...`, or `ANDROID_HOME` set), so the desktop build needs no SDK.

```bash
./gradlew android:assembleDebug
```

```bash
./gradlew android:installDebug
```

The game is landscape, draws to a fixed 960x540 virtual canvas that scales to any screen, and
rasterises its font at the device's real resolution. It keeps the screen awake while it is open
(tilt steering means nobody touches it for minutes), holds the screen the way up it is for as long
as a level is being played (so leaning the phone to steer cannot flip the picture), and asks for
one permission, `VIBRATE`.

The icon is one drawing, `art/icon.svg`: the E after the o, the o after the star, in flat shapes that
still read at 48 pixels. Android's launcher icons (adaptive, plain and round) and the desktop window
icons are all rendered from it. After changing the drawing, render them again (needs Node and
Playwright):

```bash
node tools/make_icons.cjs
```

## Developer switches

A demo string drops the game straight into a state, optionally with the bot playing and
screenshots being saved. It uses a throwaway save, so it never touches real progress.

```bash
./gradlew lwjgl3:run -Pdemo="screen=play;level=9;move=SCROLL;mods=gravity,meteors;skills=all;bot=1"
```

| Key | Meaning |
|---|---|
| `screen` | `menu`, `more` (the title screen's second page), `unlock` (with `won=1`: as at the end of the demo), `intro`, `play`, `over`, `skills`, `skins`, `scores`, `seed`, `help`, `options`, `pack`, `pitstop` |
| `level` | Level number to scale difficulty for |
| `move` | `GRID`, `GLIDE`, `SCROLL` or `ORBIT` |
| `mods` | Comma-separated rule ids: `fog,walls,shy,decay,swarm,countdown,meteors,restless,tail,gravity,inversion,deep,lightsout` |
| `roster` | Comma-separated enemy ids: `eater,stalker,bouncer,zoomer,warper,hive` |
| `boss` | Jump into a boss level: `devourer`, `leviathan` or `warden` |
| `skills=all` | Start with the full skill tree |
| `mode` | `matrix`, `flow`, `endless` or `daily` (the campaign otherwise) |
| `powers` | Comma-separated power-ups to start an arcade run with: `speed,frenzy,luck,shield,magnet,overdrive,echo` |
| `items` | Up to three pocket items: `overdrive,stun,wipe,flare,shield,pull` |
| `won=1` | With `screen=over`: show the campaign-complete ending |
| `key` | Seed key to show in the HUD and briefing, e.g. `STAR22` (for screenshots) |
| `trial=1` | Pretend to have a store and a games service: the demo limits, a pretend purchase on the UNLOCK screen, and made-up world lists |
| `full=1` | With `screen=over`: fill the mode's board above the run, so it asks no initials |
| `world=1` | With `screen=over`: open on the world's list instead of your top five |
| `daily=done` | Pretend today's daily run has already been started |
| `tab` | `0`-`5`: the tab the high scores open on (4 is the daily); with `screen=skins`: `1` to `3` for trails, hats, symbols and `4` for celebrations |
| `date` | `2027-10-31`: pretend it is that day, for the seasonal hats |
| `wear` | `HALO,ROGUE`: owns and wears these skins (the constants in `Cosmetic`) |
| `dailyhist` | `8`: that many days of pretend daily scores, for trying the diary on the high-score screen |
| `align` | Where the picture sits during a level: `-1` left, `0` centre, `1` right |
| `checkpoint` | Pretend every boss up to this level is beaten, e.g. `20` (also fills two saved-seed slots) |
| `window` | Window size, e.g. `1600x720`, to try screens that are not 16:9 |
| `dust` | Starting stardust |
| `bot=1` | Let the autopilot play |
| `auto=1` | Skip level briefings automatically (handy with `bot=1`) |
| `paused=1` | With `screen=play`: open on the pause menu |
| `phone=1` | Pretend to be a phone: touch wording, and the tilt and vibration options |
| `shots`, `out` | Save screenshots at these times (seconds) into this directory, then exit |
| `film` | `4-9`: write every frame of those seconds, and a timed log of the sounds, into `out`, then exit (used by `tools/film.py`) |

## Ideas not built yet

- **Armed** - glide plus an actual gun: shots stun rather than kill, and stars are your ammo.
- **Per-seed online boards** - the world boards are per mode and for the daily; a board for any seed
  key would need a small server of our own.
- **More bosses**, and boss levels that roll a modifier of their own.

## Credits

Font: [JetBrains Mono](https://www.jetbrains.com/lp/mono/), SIL Open Font License 1.1
(see `assets/fonts/OFL.txt`).
