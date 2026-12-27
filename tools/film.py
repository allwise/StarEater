#!/usr/bin/env python3
"""Films the trailer: the bot plays, the game writes its own frames, the game's own sounds are mixed back in.

    ./gradlew core:test lwjgl3:dist          # the sounds as WAVs, and the jar
    python3 tools/film.py store/trailer.json WORKDIR OUT.mp4

Needs ffmpeg, Xvfb, numpy and Pillow. Each clip in the shot list is a demo string (see "Developer switches" in
the README) and the second it starts at. Its length is counted in bars of the tune playing, so every cut lands
on the beat. Clips are kept in WORKDIR and only filmed again when their line changes.
"""
import hashlib, json, os, subprocess, sys, wave
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PREVIEW = os.path.join(ROOT, "core/build/synth-preview")
FONT = os.path.join(ROOT, "assets/fonts/JetBrainsMono-Bold.ttf")
W, H, FPS, RATE = 1920, 1080, 60, 44100
BARS = 8  # every tune is eight bars long


def jar():
    v = next(l.split('"')[1] for l in open(os.path.join(ROOT, "build.gradle.kts")) if "version = \"" in l)
    return os.path.join(ROOT, f"lwjgl3/build/libs/StarEater-{v}-desktop.jar")


def sound(name):
    """A preview WAV (22050 Hz, mono) as floats at 44100 Hz."""
    with wave.open(os.path.join(PREVIEW, name + ".wav")) as f:
        a = np.frombuffer(f.readframes(f.getnframes()), np.int16) / 32768.0
        n = int(len(a) * RATE / f.getframerate())
    return np.interp(np.arange(n) * len(a) / n, np.arange(len(a)), a)


def shoot(clip, frames, work):
    """Films [frames] frames of a clip and a few to spare (the edit trims them), unless it is already there."""
    key = hashlib.sha1(json.dumps([clip["demo"], clip["at"], frames]).encode()).hexdigest()[:12]
    d = os.path.join(work, key)
    done = os.path.join(d, "clip.mp4")
    if os.path.exists(done):
        return d
    os.makedirs(d, exist_ok=True)
    pipe = os.path.join(d, "film.rgb")
    if not os.path.exists(pipe):
        os.mkfifo(pipe)
    tmp = os.path.join(d, "part.mp4")
    enc = subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS),
                            "-i", pipe, "-vf", "vflip", "-c:v", "libx264", "-preset", "veryfast", "-crf", "10",
                            "-pix_fmt", "yuv420p", tmp])
    demo = f"{clip['demo']};window={W}x{H};phone=1;key=STAR22;film={clip['at']}-{clip['at'] + frames / FPS + 0.1:.3f};out={d}"
    with open(os.path.join(d, "out.txt"), "w") as out:
        subprocess.run(["xvfb-run", "-a", "-s", f"-screen 0 {W}x{H}x24", "java", f"-Dstareater.demo={demo}", "-jar", jar()], stdout=out, stderr=out, check=True)
    if enc.wait() != 0:
        raise SystemExit("ffmpeg failed on " + clip["demo"])
    os.rename(tmp, done)
    return d


def caption(text, big, path, top):
    """A line in the game's own font over a soft dark band, or the end card."""
    im = Image.new("RGBA", (W, H))
    if big:
        im.paste((5, 6, 16, 150), (0, 0, W, H))
    d = ImageDraw.Draw(im)
    lines = text.split("\n")
    y = H // 2 - 150 if big else top
    for i, line in enumerate(lines):
        font = ImageFont.truetype(FONT, (190 if i == 0 else 52) if big else 84)
        w = d.textlength(line, font=font)
        x = (W - w) / 2
        glow = Image.new("RGBA", (W, H))
        ImageDraw.Draw(glow).text((x, y), line, font=font, fill=(0, 0, 0, 255), stroke_width=10, stroke_fill=(0, 0, 0, 255))
        im = Image.alpha_composite(im, glow.filter(ImageFilter.GaussianBlur(9)))
        d = ImageDraw.Draw(im)
        at = x
        for part in line.split(" "):
            # The game's own colours: the o is starlight, the star gold.
            c = (255, 214, 92) if "*" in part or (big and i == 0) else (120, 235, 255) if part == "o" else (240, 246, 255)
            d.text((at, y), part, font=font, fill=c + (255,))
            at += d.textlength(part + " ", font=font)
        y += 240 if big and i == 0 else 80
    im.save(path)


def main():
    shots, work, out = sys.argv[1:4]
    os.makedirs(work, exist_ok=True)
    plan = json.load(open(shots))
    cache, clips, start = {}, [], 0
    for part in plan["parts"]:
        tune = cache.setdefault(part["tune"], sound("tune_" + part["tune"]))
        bar = len(tune) / RATE / BARS
        at = 0.0
        for c in part["clips"]:
            # Rounded from the running total, so the cuts never drift off the beat.
            a, b = round(at * bar * FPS), round((at + c["bars"]) * bar * FPS)
            clips.append((c, start + a, b - a))
            at += c["bars"]
        part["start"], part["frames"] = start, round(at * bar * FPS)
        start += part["frames"]
    total = start
    with ThreadPoolExecutor(3) as pool:
        dirs = list(pool.map(lambda c: shoot(c[0], c[2], work), clips))

    mix = np.zeros(int((total / FPS + 1) * RATE))
    for part in plan["parts"]:
        tune = cache[part["tune"]]
        n = int(part["frames"] / FPS * RATE)
        at = int(part["start"] / FPS * RATE)
        mix[at:at + n] += np.resize(tune, n) * plan.get("music", 0.5)
    for (c, begin, frames), d in zip(clips, dirs):
        for line in open(os.path.join(d, "film.log")):
            t, kind, name, *rest = line.split()
            t = float(t) - c["at"]
            if kind != "sfx" or not 0 <= t < frames / FPS:
                continue
            pitch, level = map(float, rest)
            s = cache.setdefault("sfx_" + name, sound("sfx_" + name))
            s = np.interp(np.arange(0, len(s) - 1, pitch), np.arange(len(s)), s) * level * plan.get("effects", 0.8)
            i = int((begin / FPS + t) * RATE)
            s = s[:len(mix) - i]
            mix[i:i + len(s)] += s
    mix = mix[:int(total / FPS * RATE)]
    fade = int(1.2 * RATE)
    mix[-fade:] *= np.linspace(1, 0, fade)
    # Only the odd peak goes over: round it off instead of turning everything down.
    mix = np.tanh(mix * 1.1) * 0.95
    wav = os.path.join(work, "sound.wav")
    with wave.open(wav, "wb") as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(RATE)
        f.writeframes((mix * 32767).astype(np.int16).tobytes())

    args, graph = ["ffmpeg", "-v", "error", "-y"], []
    for i, ((_, _, frames), d) in enumerate(zip(clips, dirs)):
        args += ["-i", os.path.join(d, "clip.mp4")]
        graph.append(f"[{i}:v]trim=end_frame={frames},setpts=PTS-STARTPTS[s{i}]")
    args += ["-i", wav]
    graph.append("".join(f"[s{i}]" for i in range(len(clips))) + f"concat=n={len(clips)}[cut]")
    last, n = "cut", len(clips) + 1
    for i, (c, begin, frames) in enumerate(clips):
        if "text" not in c:
            continue
        png = os.path.join(work, f"caption{i}.png")
        caption(c["text"], c.get("big", False), png, c.get("y", H - 210))
        length = frames / FPS
        args += ["-loop", "1", "-framerate", str(FPS), "-t", f"{length:.4f}", "-i", png]
        tail = "" if c.get("big") else f",fade=out:st={length - 0.25:.3f}:d=0.25:alpha=1"
        graph.append(f"[{n}:v]format=rgba,fade=in:st=0.1:d=0.2:alpha=1{tail},setpts=PTS+{begin / FPS:.5f}/TB[c{i}]")
        graph.append(f"[{last}][c{i}]overlay=eof_action=pass[v{i}]")
        last, n = f"v{i}", n + 1
    graph.append(f"[{last}]fade=in:st=0:d=0.3,fade=out:st={total / FPS - 0.8:.3f}:d=0.8,format=yuv420p[out]")
    args += ["-filter_complex", ";".join(graph), "-map", "[out]", "-map", f"{len(clips)}:a", "-frames:v", str(total), "-c:v", "libx264", "-preset", "medium",
             "-crf", "17", "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", out]
    subprocess.run(args, check=True)
    print(f"{out}: {total / FPS:.1f} s, {len(clips)} clips")


main()
