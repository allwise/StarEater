# Play Store listing assets

| File | Play Console slot | Size |
|---|---|---|
| `icon-512.png` | App icon | 512x512, rendered from `art/icon.svg` |
| `feature-graphic.png` | Feature graphic | 1024x500 |
| `feature-graphic-alt.png` | Alternative feature graphic: the o is the hero (a real orbit-level backdrop with the o, star and chasing E drawn large on top) | 1024x500 |
| `feature-graphic-alt2.png` | Third version: no icon, the E, o and star spread out as a food chain with the Leviathan looming in from the left, and "EAT OR BE EATEN" instead of the tag line | 1024x500 |
| `screenshot-*.jpg` | Phone screenshots (upload in this order) | 1920x1080 |

The screenshots are real frames from the game (0.6.4, the bot playing), taken with the demo switches (see the
README's "Developer switches"). Dev runs are repeatable, so the same line gives the same moment until the game
changes. To retake one:
`xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew lwjgl3:run -Pdemo="...;window=1920x1080;phone=1;key=STAR22;shots=SECOND;out=DIR"`

| Screenshot | Second | Demo string (before the common part) |
|---|---|---|
| 01 leviathan | 9.3 | `screen=play;level=20;boss=leviathan;move=glide;skills=all;bot=1;seed=2` |
| 02 orbit | 5.85 | `screen=play;level=12;mode=flow;move=orbit;mods=meteors;items=stun,pull,wipe;powers=magnet,speed,shield;bot=1;seed=1` |
| 03 endless | 10.05 | `screen=play;level=10;mode=endless;move=glide;mods=swarm,gravity;powers=shield,shield,magnet,magnet,overdrive,overdrive,speed,speed;wear=RAINBOW,SUPERNOVA;bot=1;seed=3` |
| 04 grid | 17 | `screen=play;level=8;move=grid;mods=walls;roster=eater,stalker,warper,zoomer;skills=all;bot=1;seed=2` |
| 05 devourer | 6.7 | `screen=play;level=10;boss=devourer;move=glide;skills=all;wear=VIKING;bot=1;seed=2` |
| 06 tail | 9.6 | `screen=play;level=14;move=glide;mods=tail,swarm;skills=all;bot=1;seed=3` |
| 07 dark | 7.4 | `screen=play;level=16;move=glide;mods=fog,gravity;skills=all;wear=AURORA,COMET;bot=1;seed=3` |
| 08 skins | 2 | `screen=skins;tab=2;wear=CROWN,RAINBOW,AURORA,VIKING,TOP_HAT,ANTENNAE;dust=2400;date=2026-12-27` |

`site/stareater/shots/` has the same eight at 960x540.

## The trailer

57 seconds, 1080p60: `trailer.json` is the shot list and `tools/film.py` films, cuts and mixes it (how to run it is
at the top of the script). Every cut lands on a bar of the game's own tunes, and the effects are the ones the game
would have played, put back at the exact frame. About ten minutes on a small machine; only changed clips are
filmed again. The full-size file (42 MB) is not in git. The site's copy, `site/stareater/trailer.mp4`, is made with
`ffmpeg -i trailer.mp4 -vf scale=1280:-2:flags=lanczos -c:v libx264 -preset slow -crf 25 -maxrate 3000k -bufsize 6000k -pix_fmt yuv420p -c:a aac -b:a 128k -movflags +faststart site/stareater/trailer.mp4`

Play takes a YouTube link for its video, not a file: upload the full-size one there (public or unlisted, ads off,
not age-restricted) and paste the link into the store listing.

## The feature graphic

The feature graphic is a Leviathan shot from the first set (before 0.6), cropped to the field and mirrored so the serpent is on
the right, with the icon, the name and the tag line over it (made with a small Playwright page).
