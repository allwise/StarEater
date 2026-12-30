# Star Eater

A roguelite take on an old terminal game: you are the `o`, you eat `*`, the letters eat you, and
the edges of the screen wrap for you but not (mostly) for them. Kotlin + libGDX; one `core` module
shared by a desktop launcher (`lwjgl3`) and an Android one (`android`).

`README.md` is the full description of the game and its rules. This file is the working notes:
how to build and check things, the traps, what is agreed, and where the work stands.

## Commands

```bash
./gradlew core:test                 # all the tests; also drops every sound as a WAV in core/build/synth-preview
./gradlew lwjgl3:run                # play it
./gradlew lwjgl3:dist               # one runnable jar in lwjgl3/build/libs
./gradlew android:assembleDebug     # needs an Android SDK; the module is skipped without one
node tools/make_icons.cjs           # re-render every icon from art/icon.svg (needs Playwright)
```

A demo string drops the game straight into a state and can save screenshots, which is how screens
get checked without playing to them (keys are listed in the README under "Developer switches"):

```bash
./gradlew lwjgl3:run -Pdemo="screen=play;mode=flow;level=6;mods=lightsout;items=stun,wipe,flare;bot=1;shots=2.5;out=/tmp/shots"
```

With no display, wrap it in `xvfb-run -a -s "-screen 0 1280x720x24"`. The game runs fine without a
sound card. To check audio for real rather than by reading code, OpenAL Soft can write what the
game plays to a file: set `ALSOFT_DRIVERS=wave` and point `ALSOFT_CONF` at a config with
`[wave] file = out.wav`.

Android cannot be built here without an SDK. `.github/workflows/build.yml` builds the tests, the
desktop jar and the debug APK on every push: after pushing, check that run.

## Releasing to Google Play

- Build the bundle Play wants with `./gradlew android:bundleRelease`; it lands in
  `android/build/outputs/bundle/release/`. It is signed with the *upload key* if
  `keystore.properties` (storeFile, storePassword, keyAlias, keyPassword) exists at the project root
  or the `STAREATER_KEYSTORE`, `_KEYSTORE_PASSWORD`, `STAREATER_KEY_ALIAS`, `_KEY_PASSWORD`
  variables are set; otherwise it comes out unsigned (that is what CI builds). None of it is in git.
- Google holds the app signing key (Play App Signing); we only own the upload key. Make it once:
  `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000`
  and keep a copy in a password manager.
- Raise `appVersionCode` in `gradle.properties` for every upload; Play refuses a repeat.
- The package name `io.github.allwise.stareater` is permanent once the app exists in the Console.
- Free vs paid cannot be changed later (free stays free), hence: a free app with one non-consumable
  in-app product, `full_game` (create it in the Console with exactly that id once a build with billing
  is uploaded). `Store` (core) is the interface, `PlayStore` (android) is Play Billing 8, desktop has
  none. Billing cannot be compiled or tried here: CI compiles it, a phone on a test track tries it.
- Play's pre-launch notes (2026-12-01): `androidx.fragment` is pinned newer than libGDX's 1.1.0; the
  manifest has no `screenOrientation` any more (phones are held to landscape in `AndroidLauncher`,
  screens of 600dp and up are left free); the edge-to-edge and "deprecated API" notes came from
  libGDX's own immersive mode: 2026-12-10 turned it off (`useImmersiveMode = false`, libGDX 1.14.2 is the newest)
  and `AndroidLauncher.hideSystemBars` hides the bars with `WindowInsetsControllerCompat` instead. None of it tried on a device.
- Orientation (2026-12-10): a tester's relaunch showed the game as a thin strip, which is what a 16:9
  canvas looks like in a portrait window; the launcher used to leave screens of 600dp and up free to
  turn. Now landscape is locked on every size, in the manifest (`sensorLandscape`) and in
  `AndroidLauncher`. Play's pre-launch report may grumble about it on large screens; the game is a
  fixed landscape canvas, so that is accepted. Not tried on the tester's device (model unknown).
- The strip came back for a tester on returning from other apps (2026-12-28): a level held the screen with
  `SCREEN_ORIENTATION_LOCKED`, which is "as it is now", and "now" was the other app's portrait. Never use it.
  A level now asks for the landscape it has by name (`AndroidLauncher.requestLandscape`), the pause menu
  lets go and RESUME holds afresh, and the launcher looks 0.6 s after each return and asks again if upright.
  Compiled by CI only; needs a phone: leave mid-level to a portrait app and come back, both ways round.
- targetSdk 36 turns on predictive back; the manifest opts out so the back button still reaches the
  game. Check pause-on-back on a phone after any targetSdk change.

## Play Games Services (world leaderboards)

Built 2026-12-07, in the same shape as the store: `Games` (core, `Games.kt`) is the interface,
`PlayGamesBoards` (android) is Play Games Services v2 (`play-services-games-v2`), desktop has none
(`Games.None`; `trial=1` gives a `PretendGames`). Like billing it cannot be compiled here (no Android
SDK): CI compiles it, a phone on a test track tries it.

- Boards: one per mode plus Daily (`Board`). `Board.forRun` decides where a run goes; it is pure and
  tested. `GameOverScreen.show` sends every finished run, `StarEaterGame.submitRun`. On each sign-in the
  game sends every mode's local best again, so earlier and offline runs catch up.
- The ids are in `android/src/main/res/values/games_ids.xml` (filled in 2026-12-09; the project id is
  the number inside every leaderboard id, so it can be decoded back out) and **the whole thing is inert
  if they are ever blank** (no SDK call, no button). They are public ids and go in git. Checklist, all in
  the Play Console, all the owner's:
  1. Play Games Services -> Setup and management -> Configuration: create the game's project, give
     it the package name; copy the **project id** into `games_app_id`.
  2. Add credentials for Android: SHA-1 of the *app signing key* (Protected with Play -> Play app signing (it moved from Release -> Setup)),
     the *upload key* (`keytool -list -v -keystore upload.jks`), and the debug key for testing from
     Android Studio / CI APKs (`keytool -list -v -keystore ~/.android/debug.keystore -storepass android`).
     A missing SHA-1 shows up as a phone that never signs in.
  3. Leaderboards -> create five: Campaign, Matrix, Flow, Endless, Daily. Order: larger is better.
     Score format numeric, no limits needed. Copy each id (`CgkI...`) into `lb_*`.
  4. Play Console -> App content -> Data safety: declare what Play Games Services handles (player
     ID / game progress, shared with Google) before the first release that has the ids filled in.
     The privacy page and store listing were already reworded for it (2026-12-07); the owner
     uploads `site/` again.
  5. Add testers (Testers tab) and publish the Play Games Services configuration - an unpublished
     one only works for listed testers.
- Scores carry a tag (`tagFor`: `L12.M.P.iKIM.cNO.SEEDKY` = level, mastered, pure, initials, country,
  seed; `ScoreTag.parse` reads it back, and 0.4's tags without initials or country). The seed stays
  last: 0.4 builds filter with `endsWith(seed)`. Country is the phone's region setting
  (`StarEaterGame.country`), for the flag (`gfx/Flags`, drawn in code, about 45 countries; any other
  shows its two letters in a frame). Initials and country went into the privacy page 2026-12-18;
  **the owner updates Play's Data safety form for it** (initials and country shown with the score).
- World lists are the game's own (2026-12-18, the owner's ask: Play's lists looked foreign). `Games.loadTop`
  reads a page of 25 (`forceReload`; all-time, today's for the daily) plus the player's own row;
  `worldTop` (pure, tested) filters by seed, numbers afresh and keeps your row. `ui/BoardPanel` draws
  every score list (place, flag, `TLA (Play name)`, note, score); `WorldFeed` loads one board for a
  screen and asks again when `gamesSignedIn` turns true. GOOGLE PLAY buttons still open Play's own.
  Seed-filtered world lists only see that page of 25: a real per-seed board still needs a server.
- A daily run whose day turned while it was played is not sent (`Board.forRun(run, today)`): Play
  had put a v7 run that crossed 09:00 on the new day under yesterday's seed, the filter hid it, and
  the place showed as Play's "2th" (the owner's 2026-12-18 report). One best per player per span, so
  that day's list could not be fixed after the fact.
- The diary keeps the world place last seen for each day (`Profile.noteDailyRank`, key `dailyRanks`),
  noted whenever today's daily board is read.
- The daily board gets only runs of `GameMode.DAILY` (2026-12-10; it used to also take campaign runs on
  today's key). Play has no per-timezone boards; its daily ("Today") boards reset at midnight
  Pacific (as we understand it; check against Play's Today view), so since 2026-12-17 the daily's day
  turns over then too (`SeedKey.today`, America/Los_Angeles): course, board and countdown together.
  It used to be Oslo midnight, which left the board on yesterday's best until Play's reset.
- Not done: achievements (the planned trophies are the natural fit: `AchievementsClient.unlock`),
  cloud save (Auto Backup, `allowBackup="true"`, should carry the preferences file over to a new phone
  or a reinstall; the owner checks that first, 2026-12-18, and wants Play Games Saved Games later "to
  make it more pro"), per-seed boards (would need our own server). Not tried: the sign-in flow, the
  WORLD button on a phone, what a score looks like in Play's UI.

## Licence testing (Play Console, owner)

Manage account -> Play apps settings -> Monetisation settings -> Licence testing: one list type at a
time (email list OR Google group). Those accounts get free test purchases of `full_game` from a
Play-installed build. The closed-track and Play Games testers are separate lists.

## How the code is laid out

- `sim/` is the game itself and must stay pure Kotlin: no libGDX, no files, no clock. It takes an
  `InputState` each frame and gives back entities plus a list of `Fx` events. That is what lets the
  tests and the bot drive it. `meta/` (profile, skills, seed keys) is pure too, behind `KeyValueStore`.
- `gfx/WorldRenderer` turns a `World` and its `Fx` into pictures; `ui/PlayScreen.sounds()` turns the
  same `Fx` into sound. A new event needs a line in both.
- `input/Controls` is pure as well (tilt maths included): `PlayScreen` feeds it sensor readings.
- Everything is drawn in code on a fixed 960x540 canvas, y up. The field is the bottom 960x480; the
  HUD is the 60 px strip above it. There are no image or audio assets apart from the font and the icon.
- Sound is code too: `audio/Synth` is the instrument, `audio/Sounds` the recipes and the tunes,
  `audio/Audio` plays them. Tunes are streamed from memory by `LoopPlayer`, not played as files.

## Traps

- **Levels are a pure function of seed, mode and level number** (`LevelGen.forSeed`). Checkpoints,
  seed boards and "same key, same run" all rest on that. Adding or reordering a random draw in level
  generation, or in a rule's `setup`, silently changes every existing seed. Sometimes that is fine,
  but do it on purpose. (Last done 2026-11-17: glide levels with Deep Space take one extra draw for
  the Gravity Wells pairing, so their rosters changed; no other level did.)
- **Things saved by name**: `Cosmetic` constants (`STARDUST` is titled Glitter), `Skill` constants (`DASH` and `PHASE_DASH` are now Overdrive and
  Afterburner but keep their old names for that reason), `GameMode.id`, the profile's keys. Old saves
  must keep loading: `Profile` has small migrations for earlier formats, each with a test.
- **Text is fixed-pitch and does not wrap itself.** The tiny font is about 7.2 px a character. Rule
  blurbs must fit 52 characters, pocket-item blurbs 40. The help screen's left column is full: a line
  added means a line taken out, and the touch wording of CONTROLS is a line longer than the desktop
  one. Screenshot it after touching it.
- **The font only has ASCII.** So `format` always gets `Locale.ROOT`: some phones write their own digits.
- **Tunes** are eight bars of sixteen steps; the tests check every bar sounds, the loop joins up, and
  no effect ends on a click. A tune that dies away before its last bar ends is a seam you can hear.
- **`LevelGen.scale` is called again on a live level** (Endless does it every wave), so rule `tune`
  functions must give the same result however many times they run.
- **The picture is only slid sideways on `PlayScreen`** (`StarEaterGame.go` sets `gfx.align`). Every
  other screen is centred and the window is cleared to `Pal.BG`, so a screen whose backdrop is not
  plain `Pal.BG` right to the canvas edge shows a seam on a wide phone. Check with `window=1600x720`.
- **The options live in `OptionsPanel`**, shown by both `OptionsScreen` and the pause menu in
  `PlayScreen`. A new setting goes there once; check it fits both (`screen=play;paused=1;phone=1`).
- **Darkness is drawn, not simulated**: `WorldRenderer.vis` decides what shows. The sim only carries
  the numbers (`fogRadius`, flares, `Well.light`, `Sun.light`).
- Buttons hide rather than disappear: screens index into `buttons` by position in places
  (`GameOverScreen.refresh`), so add new ones at the end.

## How the work goes

The owner plays on an Android phone and sends feedback as numbered lists; reply to the numbers. Three
things cannot be verified from a desk and should always be called out as untested when they change:
tilt steering, vibration, and how anything actually sounds. Prefer a screenshot over a description.
Keep `README.md` in step with the game in the same commit, and this file's status section too.

## Agreed design (so it is not argued again)

- Skill first. Stardust buys choices and bragging rights after the campaign, never permanent power.
  No paid continues.
- The campaign is the way in: 30 levels, 3 bosses, the skill tree. Boss 1 opens Arcade Matrix (grid
  only), boss 2 Arcade Flow (never the grid), boss 3 Endless.
- Arcade and Endless have no skill tree: field pick-ups plus three pockets of one-use items. The
  pit stop (every 5th level) spends only what the run has earned, and each purchase raises prices 25%.
- The title screen's front page is only what can be played now, plus the skill tree (in the demo
  there is also a gold, pulsing UNLOCK FULL GAME tag in the corner, and locked skills have an
  UNLOCK button to the same page: testers could not tell how the rest opens, 2026-12-10).
  A fresh install puts the picture on the left (`Profile.DEFAULT_ALIGN`; saves keep what they have). The campaign
  button just says START (the other modes come later, once you are familiar). Locked modes
  are not listed, one line names the next unlock, and everything else lives behind MORE.
- The quota drops by 7 after each boss (not in Endless, and not the bosses' own); rules, enemies and
  speed keep climbing regardless. Level length should stay roughly flat across the campaign.
- Serpent: the tail stuns an enemy that touches it and is bitten off there (stun, not kill; a short
  grace afterwards so nothing can be stun-locked).
- Shy Stars against a star magnet: push in the far half of the magnet's reach, pull inside half.
- Gravity wells can fling you past top speed (up to +60%, fading; `Player.fling`). Dwarf suns pull
  1.6x what they did, suns 1.35x, giants 1.2x; black holes and the orbit sun are unchanged.
- Orbit levels: more stars (they only ride the inner part of a big field), 3/4 the enemies.
- A glide level with Deep Space gets Gravity Wells 60% of the time, and a deep field gets 2 more suns.
- The daily run (2026-12-10) is `GameMode.DAILY`: one never-ending level dealt like Endless
  (`GameMode.waves`), the same arcade kit for everyone (`pockets` false: no pocket items, no
  supply drops), star count capped by `LevelGen.scale` but points per star uncapped, power-up drops
  capped at `World.DAILY_DROPS_PER_WAVE`, no stardust, score only. The seed day turns over at
  midnight Pacific, with Play's daily boards (`SeedKey.today`; Oslo midnight until 2026-12-17). Unlimited tries in the full game, five a day in the demo
  (`Profile.DEMO_DAILY_TRIES`, our reading of "capped at 5 maybe": flip it if the owner meant
  otherwise). The local daily list is a diary (`Profile.recordDaily`: one row per seed day, best try,
  `DAILY_KEEP` = 60 days, older saves folded down on load); the game-over screen's right half is the
  world top read with `Games.loadTop` (Play `loadTopScores` + `loadPlayerCenteredScores`, filtered by
  the score's tag ending in today's seed; written without being able to compile or try it here).
  A daily streak was discussed and not built. Its star radiates until today's has been
  started (`Profile.dailyDay`).
- Endless and the daily (2026-12-17, the owner's design): shield, magnet and overdrive come in two
  levels (`Arcade.tiered`, `GameMode.waves`). First pickup is level 1 for good (shield until hit,
  magnet 3.4, +10%); another on top is level 2 for `PowerUp.burst` seconds (7 s invincibility,
  magnet 5.2, full overdrive), then back to 1. Matrix and Flow keep the clocks. The daily's combo
  cap is 5 at level 1 and +1 per level, uncapped (`World.maxCombo`). In the daily a combo that runs
  out slides down one step instead of to x1, and each step holds for less the higher it is
  (`World.slides`, `DAILY_COMBO_SHRINK`): the owner's "harder and harder to hold the top value".
  Invincible flashes the o through bright colours, blinking hard in its last 1.5 s.
- Points feel (2026-12-17, the owner asked for all five, one commit each so any can be taken out):
  A the HUD score rolls up and swells in the combo colour (`shownScore`); B each star's points fly
  to the score as a mote and only count on landing (`Flyer`, `inFlight`), pops from x5 in a bigger
  font; C the daily's cap in the HUD (`COMBO x6/7`, gold for `CAP_UP_TIME` when it grows; today's
  best moved beside it, it used to sit on top of the combo); D a breathing ring at the cap and
  `Sfx.COMBO_TOP` on reaching it (`Fx.StarEaten.topped`); E a sparkle every `MILESTONE` (10,000).
  All in `WorldRenderer` apart from D's sound. Untried on a phone; the chime never heard.
- Gravity Maw (2026-12-17): II was too cheap for the full pull, so it is three steps: I 35 (1.8,
  x0.75), II 185 (2.8, x0.85), III 370 (3.8, full). Stardust Sieve now hangs off III and Nova sits
  under Lucky Stars. A save that bought the old II keeps II (now the middle step); nothing refunded.
- Side Jets (2026-12-25, the owner's ask to try "a little tighter handling"): 750 and at the bottom, after
  Wrap Echo, since 2026-12-26 (it was 180 and above Echo; testers found it really good). Saves that own either keep it. `Loadout.handling` 1.6 multiplies only the push
  that is sideways or against the way the ship is going (`ContinuousMovement.updatePlayer`): about a third
  less slide in a turn, same getaway, same top speed. Nothing on the grid, nor in the arcade modes or the
  daily (no tree there). The strength is a guess. A full tree now needs this one too.
- Prices (2026-12-26, on testers' advice): the skin shop went up 50%, and 75% for what cost 300 or less (now 350
  to 3750). Skill tree: up to 90 unchanged, 110 to 180 about +15%, 240 and up about +30%. Pocket items untouched.
  Hot Streak wants x9 *held* for 15 s in one level (`RunState.topComboTime`, `Profile.FEAT_HOLD`), not just
  reached. In 40 bot runs a mode, 47-100% reached x9 (7% in the daily) and 0-17% held it 15 s. Saves that have it keep it.
- Countdown (2026-12-17): a big clock, gold -> orange -> red over the last 10 s; under 5 s each tick
  flashes the field red with the seconds left huge and faint in the middle (`clockWarning`).
- The pause menu is centred like every other menu: the picture goes to the middle while paused and
  back to its side on RESUME; the window is cleared to `Pal.BG` while paused, not black.
- Wording (2026-12-17): notes and hints were cut to the bone on the owner's ask (options, game
  over, scores, seeds, pocket shop). Keep new ones short; the help and unlock pages may explain.
- The W and the Warden are acid lime (`Pal.VENOM`; the teal looked like the cyan comets); meteors
  are red-hot (red glow and trail, orange core) so they never read as stars. Shy stars softened a
  notch (range 4.2 -> 3.7, top flee speed 4.2 -> 3.4).
- Suns light dark levels (well: half its pull reach; orbit sun: a quarter of the field's height).
  Black holes never do: dark plus a black hole is meant to stay as hard as it is.
- The W's swim stroke changes its pace within a stroke, never its average speed.
- Game-over screens are split (2026-12-18): the run on the left (2x2 buttons, narrow seed slots),
  a board on the right: your top 10 for the mode with this run lit (or a `-` row under it), WORLD
  toggles to the world's, GOOGLE PLAY opens Play's. The daily's right half is always today's world.
  The SEED tab is campaign runs only, with `<` `>` over `Profile.campaignSeeds()`; only campaign runs
  set `lastSeed` now (the daily used to, which emptied the tab).
- Initials (2026-12-18): one set, `Profile.initials`, the last turned in on the wheels; they go with
  every score sent to the world. The wheels come up for every recorded score: a local top 10 or seed
  board, and the daily's best of the day (which only changes the initials; the diary row is already in).
- Seeded runs in any open mode (2026-12-18): `SeedScreen` has a MODE button; arcade modes go through
  `PocketShop`. Tapping a run on the high-score screen opens `SeedScreen` on its seed and mode (daily
  days as Endless; Endless deals from the key the same way the daily does) with BACK to the tab.
  Not done: tapping rows on the game-over panel (it has SAME SEED).
- No more boards than modes. Marks instead: gold star = mastered campaign run, diamond = pure run
  (nothing used from the pockets).
- Overdrive replaced the dash everywhere. Suns only pull; black holes kill outright (a Second Wind
  is the one exception).
- Saved slots keep a seed key and nothing else.
- Skins (2026-12-25, the owner's ask): `meta/Cosmetic` is the catalogue (five `Slot`s: colour, trail,
  hat, symbol, celebration), `gfx/PlayerArt` and `gfx/TrailArt` draw it, `ui/SkinScreen` sells it. Looks only, never
  power; each slot's first entry is the plain look, so all of it can be switched off. A skin has a price
  or a goal, never both; goals are handed over by `Profile.claimSkins` (after a run, a boss, a skill, on
  load) and then kept. `Profile.bestIn(mode)` holds how far each mode has got. Symbols fill the same space
  as the o. No trail on Serpent levels. No red skins or star shapes: those are the enemies and the food.
  Round two the same day, the owner's answers: nothing under 200, top prices fine (raised 2026-12-26, see Prices); the demo can look at
  everything but has one hat to buy and Ice to earn (`Profile.DEMO_SKINS`); a fifth slot, celebrations
  (`gfx/PartyArt`: on a clear and on being eaten), "costly"; seasonal hats (`meta/Season`, bought in
  season, kept for good); skins for feats of skill (`Feat`, noted by `Profile.noteFeats` and, for the
  untouched boss, `PlayScreen`). Dates use `Calendar`: `java.time` is missing on Android 7 (minSdk 24).
  Our own picks, still open: the exact goals, the season dates, open before the tree is full.
  Once the tree is full the game-over screen's SKILL TREE button is the SKIN SHOP.
- The demo (agreed 2026-11-25): campaign 1-10, Arcade Matrix, the skill tree, seeded and daily runs
  capped at 10. The demo's skill tree is only Aegis I, Gravity Maw I and Thrusters I and II, and the
  demo banks 60% of its stardust (2026-12-01; `Profile.DEMO_SKILLS`, `DEMO_DUST_SHARE`). Skills owned
  beyond that are kept and only wait. Gravity Maw I was softened the same day (reach 1.8, pull x0.75).
  The full game (one purchase, no ads, nothing else for sale) adds 11-30, Flow, Endless.
  Offered at the end of a demo run (buy and carry on) and on the MORE page. `Profile.demo` holds the rule.
- Screen shake is a setting, off by default (the owner does not like it; some players do).
  Vibration is on by default; every feel is a named `Buzz` in `input/Haptics.kt`.
- With tilt steering on, touch only presses buttons: no floating stick, no tap-to-step, no pad.

## Status

**Publishing:** the owner is setting up a Norwegian sole proprietorship (ENK) first; the Play account
is personal for now. The 12-testers-for-14-days closed test is done (2026-12-25) and Google has cleared
the game for publication (2026-12-28); 1.0.0 goes to a last test first, 1.0.1 if anything needs adjusting. Release
signing, the AAB build and a 16 KB alignment check are in place and unverified on a real upload.
Store listing assets are in `store/` (screenshots, feature graphic, 512 icon, the trailer's shot list; how they were
made is in `store/README.md`; new screenshots and a first trailer 2026-12-27, `tools/film.py`). The trailer is on YouTube (https://youtu.be/yTOq2ouVhbU), embedded click-to-play on the site; the
Allwise owl logo is `site/logo.jpg`, its face `site/icon.png` (the owner's own artwork, 2026-12-28). The site links to the Play listing
(https://play.google.com/store/apps/details?id=io.github.allwise.stareater) since 2026-12-30; that day the
page still answered 404 from here (five countries tried), so check it opens before uploading the site.
`site/googlead3125e7051255ae.html` proves the site is ours to Google Search Console: keep it, unchanged, at the root. `site/` is the whole of allwise.dev as a static site: the Allwise front page
(a one-person studio making the apps and games the owner wants to see), `stareater/` (the game's page,
with screenshots) and `stareater/privacy.html` (the link for the Play Console). Contact address
allwise.dev@outlook.com. The Cloudflare tools here can read the account but not deploy, so the owner
uploads the folder. The unlock purchase and the demo cap are built (2026-11-25), untried on a phone. Still to build: Play
Games achievements (the leaderboards are built, see the Play Games Services section, and untried).

*As of 2026-12-28: version 1.0.0, versionCode 15: the launch build. The landscape fix (see Orientation above) and a
bug sweep: cancelled touches lift every finger and press nothing (`Screen.touchCancelled`; libGDX names only one
finger, which could leave the stick stuck), the store is asked again on every return to the game and that look only
ever unlocks (`PlayStore.recheck`), a high score is on the board before its initials are asked for
(`Profile.signScore`), BACK from the briefing of a run that has not begun goes back instead of ending it (pocket items
stay refundable), a star let go inside a Debris Field wall slides out (`World.freeFromWall`), the title screen lays
itself out again when the store says the full game is owned, and the daily no longer sets `lastSeed`. The Android half
is compiled by CI only; none of it tried on a phone.*

*As of 2026-12-27: version 0.6.5, versionCode 14: two banners at once no longer print on top of each other (a new combo
banner replaces the last, others push the older ones up a line; `WorldRenderer.pops`). The new screenshots and the
trailer came just before it and still show 0.6.4's banners. Untried on a phone.*

*As of 2026-12-27: version 0.6.4, versionCode 13: the price round, Side Jets at the bottom of the tree, the harder Hot Streak.
Untried on a phone.*

*As of 2026-12-26: version 0.6.3, versionCode 12: a meteor no longer shows a second time at the opposite edge as it comes in
and goes out (`WorldRenderer.at` draws wrapped copies, and rocks do not wrap; on fields bigger than the screen it
fades in and out at the seam). Drawing only: its hits were never wrapped.*

*As of 2026-12-25: version 0.6.2, versionCode 11: Side Jets. The owner, after trying the build on a phone:
"everything I tested seem to work well" (what was tried was not listed), and is sending this one out.*

*As of 2026-12-25: version 0.6.1, versionCode 10: seven fixes from a code review. Only campaign bosses move
the checkpoint (arcade ones used to; saves that gained from it keep it), tapping a high score works, a
daily belongs to the day it was started on (`RunState.startedMs`) and its row takes the initials given
after it (`Profile.signDaily`), WIPE SAVE clears the day's best and world places but not the demo's tries,
a failed refresh keeps the world list that is up (`WorldTop.orBetter`). Untried on a phone.*

*As of 2026-12-25: version 0.6.0, versionCode 9: the skin shop (colours, trails, hats, symbols,
celebrations, seasonal hats, skins for feats). Seen on desktop screenshots only; untried on a phone, and
the prices are guesses.*

*As of 2026-12-18: version 0.5.0, versionCode 8: world lists in the game, split game-over screens
with your top 10, the seed tab's picker, flags and initials on world rows, the stale daily fix, the
daily asking for initials, seeded runs in any mode and tapping a run to play its seed. All Play-side
code (loading, sign-in re-ask, flags from a real phone) and the row taps are untried on a phone.
The owner updates Play's Data safety form (initials and country) and uploads `site/` again.*

*As of 2026-12-17: version 0.4.0, versionCode 7: the daily tweaks (two-level power-ups, venom W, red
meteors, softer shy stars, the daily's combo cap and slide, the five points-feel pieces), Gravity
Maw III, the countdown warning, the centred pause menu and the shorter wording. Untried on a phone.*

*As of 2026-12-10: the daily mode is built and tested in the sim and meta layers and on screenshots; its Play board, clipboard copy and the whole tester-feedback batch (landscape lock, unlock tag, joined tail) are untried on a phone.*

**Playtested (2026-11-15): "a lot of good feel". Tilt and sound: "works well as is" (2026-11-18).** Two rounds of small things came back and are
built and pushed, waiting on the next playtest:

- Menus centred on the whole screen instead of following the left/right setting; the two-page
  title screen with locked modes hidden; START instead of CAMPAIGN; the campaign's Overdrive and
  Nova buttons drawn as pictures like the pockets.
- The quota dropping by 7 after each boss because levels past 10 to 15 ran long (level 11 is now
  19 stars, 19 is 27, 21 is 22, 29 is 30).
- Balance: enemies crash into the Serpent tail; shy stars push at a distance and give in up close
  against a magnet; suns light dark levels.
- A pause button in the status strip, and the pause menu being the options (tilt re-centres on
  RESUME - untested on a device, as is everything about tilt).
- The W swims in strokes (pace only; drawn from stills, never watched moving on a phone).
- New icon (2026-11-21), picked from several drafts: the same E, o and star as a triangle chase with
  speed streaks (E bottom left after the o at the top, the o after the star at the right), plus a few
  more background stars. Rendered into every launcher and window icon by tools/make_icons.cjs.
- Round four (2026-11-18): vibration on game events (stars, crashes and more - none of it felt
  yet), screen shake made switchable and off by default, touch steering off while tilting.
- Round three (2026-11-17): the scroller's sideways speed with a part-pushed stick; the daily run
  on the front page, always from level 1; stronger wells that can fling you; orbit levels with more
  stars and fewer enemies; Deep Space and Gravity Wells paired up.

**Still not commented on, so still open for tuning:** item prices, enemy numbers and speed on
levels 12 to 20, the dark levels, and the Matrix, Flow and Endless tunes (never heard by ear).

**Next, in the agreed order** (do not start until the playtest feedback is in):

1. Scoring depth: a counted-up tally on the clear screen (stars, flawless x1.5, under-par time
   bonus, dare multiplier); pace against your best in the HUD; dares - optional handicaps that
   multiply score, entered by staking stardust, paying back with interest for beating your own
   best. Dares also apply to the campaign, with an award for completing it with one on.
2. Hooks: the daily seed with a streak (first run of the day counts; 14-day history); about 30
   trophies for skill feats, three of them rotating daily, which could earn more skins (the shop
   itself is built); a copyable share line.
3. Endless, finished: every 40 s or so a slot-machine reel spins live in a corner and adds or swaps
   a twist without pausing play, bumping the multiplier; the tune speeds up per reel rather than per
   wave; a pit stop of some kind. Rules have no teardown yet, so swapping one out needs that first.

**Parked:** per-seed online boards, which would need a small server of our own (the per-mode and
daily boards are built on Play Games Services).

**Loose ends:** `core/src/main/resources/images/StarEaterIcon1.png` (the earlier icon artwork) is no
longer used by anything but still ships inside the jar and the APK.
