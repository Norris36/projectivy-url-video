# /// script
# requires-python = ">=3.14"
# dependencies = ["numpy", "pillow"]
# ///
"""Turn a still photo into a seamlessly looping falling-snow video for TV wallpapers.

Usage:
    uv run scripts/make_snow_video.py photo.jpg snow.mp4 [--seconds 60] [--flakes 900] [--music track.m4a]

Needs ffmpeg on PATH. The output is 1920x1080 H.264 with fast start, ready for
Projectivy, Aerial Views or any web server (Home Assistant www, nginx, ...).
"""

import argparse
import math
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

WIDTH, HEIGHT, FPS = 1920, 1080, 30


def load_background(path: str) -> Image.Image:
    """Load a photo and crop it to fill a 1920x1080 frame.
    ~~~
    - open the image and convert it to RGB
    - scale it so it covers the full frame
    - crop the centre to exactly 1920x1080
    ~~~
    returns Image.Image: the background frame
    """
    img = Image.open(path).convert("RGB")
    scale = max(WIDTH / img.width, HEIGHT / img.height)
    img = img.resize((math.ceil(img.width * scale), math.ceil(img.height * scale)), Image.LANCZOS)
    left = (img.width - WIDTH) // 2
    top = (img.height - HEIGHT) // 2
    return img.crop((left, top, left + WIDTH, top + HEIGHT))


def make_flakes(count: int, frames: int, seed: int = 7) -> dict:
    """Create snowflakes whose motion repeats exactly after the loop length.
    ~~~
    - give each flake a depth layer: far flakes are small, slow and faint
    - pick a fall speed that crosses the screen a whole number of times per loop
    - pick a sideways sway that also completes whole cycles per loop
    ~~~
    returns dict: arrays describing every flake
    """
    rng = np.random.default_rng(seed)
    depth = rng.uniform(0.0, 1.0, count)  # 0 = far away, 1 = close to the camera
    crossings = np.where(depth < 0.33, 1, np.where(depth < 0.75, 2, 3))
    return {
        "x0": rng.uniform(0, WIDTH, count),
        "y0": rng.uniform(0, HEIGHT, count),
        "radius": 1.0 + depth * 3.5,
        "alpha": (90 + depth * 165).astype(int),
        "speed": crossings * (HEIGHT + 40) / frames,  # pixels per frame
        "sway": rng.uniform(8, 40, count) * (0.5 + depth),
        "sway_cycles": rng.integers(1, 4, count),
        "phase": rng.uniform(0, 2 * math.pi, count),
        "frames": frames,
    }


def parse_smoke(spec: str) -> dict:
    """Parse one --smoke option into a plume description.
    ~~~
    - read "cx,base,top,half" (pixels in the 1920x1080 output frame)
    - cx is the plume's centre line, base the chimney top, top where the smoke ends
    - half is how far the plume reaches left and right of cx
    ~~~
    returns dict: the plume's box and centre
    """
    cx, base, top, half = (float(v) for v in spec.split(","))
    return {"cx": cx, "base": base, "top": top, "half": half}


def sway_smoke(pixels: np.ndarray, plumes: list, t: float, cycles: int = 2) -> np.ndarray:
    """Make chimney smoke sway sideways by warping only the plume areas.
    ~~~
    - for each plume, take the box from the chimney top up to where the smoke ends
    - shift each row sideways by a sine wave whose ripples travel upwards
    - the shift grows with height (smoke at the chimney stays put) and fades at the box edges
    - the wave completes whole cycles per loop, so the video still loops seamlessly
    ~~~
    returns np.ndarray: a new frame with swaying smoke
    """
    out = pixels.copy()
    for p in plumes:
        x0 = max(int(p["cx"] - p["half"] * 1.6), 0)
        x1 = min(int(p["cx"] + p["half"] * 1.6), WIDTH)
        y0 = max(int(p["top"]), 0)
        y1 = min(int(p["base"]), HEIGHT)
        ys = np.arange(y0, y1)
        xs = np.arange(x0, x1)
        rise = (p["base"] - ys) / max(p["base"] - p["top"], 1)  # 0 at chimney, 1 at the top
        amplitude = p["half"] * 0.35 * rise ** 1.3
        wave = np.sin(2 * math.pi * (cycles * t + ys / 140.0))
        shift = (amplitude * wave)[:, None]  # sideways shift per row
        dist = np.abs(xs[None, :] - p["cx"]) / (p["half"] * 1.6)
        fade = np.clip(1.0 - dist, 0.0, 1.0) ** 0.7  # no shift at the box edges, so no seams
        src_x = np.clip(np.rint(xs[None, :] - shift * fade), 0, WIDTH - 1).astype(int)
        warped = pixels[ys[:, None], src_x].astype(np.float32)
        original = pixels[y0:y1, x0:x1].astype(np.float32)
        # Only light pixels (smoke) move; dark things in the box, like tree branches, stay put.
        luma = lambda a: a[..., 0] * 0.299 + a[..., 1] * 0.587 + a[..., 2] * 0.114
        smoke = np.clip((np.maximum(luma(warped), luma(original)) - 150.0) / 60.0, 0.0, 1.0)[..., None]
        out[y0:y1, x0:x1] = (original * (1 - smoke) + warped * smoke).astype(np.uint8)
    return out


def render_frame(background: Image.Image, flakes: dict, frame: int, plumes: list | None = None) -> bytes:
    """Draw one frame: swaying smoke first, then falling snow on top.
    ~~~
    - warp the smoke plumes for this moment of the loop (if any)
    - compute each flake's position for this frame (wraps around, so it loops)
    - draw the flakes on a transparent layer, blur it slightly and composite it
    ~~~
    returns bytes: raw RGB pixels for ffmpeg
    """
    t = frame / flakes["frames"]
    base = background
    if plumes:
        base = Image.fromarray(sway_smoke(np.asarray(background), plumes, t))
    y = (flakes["y0"] + flakes["speed"] * frame) % (HEIGHT + 40) - 20
    x = flakes["x0"] + flakes["sway"] * np.sin(2 * math.pi * flakes["sway_cycles"] * t + flakes["phase"])
    layer = Image.new("RGBA", (WIDTH, HEIGHT), (255, 255, 255, 0))
    draw = ImageDraw.Draw(layer)
    for xi, yi, r, a in zip(x, y, flakes["radius"], flakes["alpha"]):
        draw.ellipse((xi - r, yi - r, xi + r, yi + r), fill=(255, 255, 255, int(a)))
    layer = layer.filter(ImageFilter.GaussianBlur(0.8))
    out = base.copy()
    out.paste(layer, (0, 0), layer)
    return out.tobytes()


def main() -> int:
    """Render the looping snow video and encode it with ffmpeg.
    ~~~
    - parse the command line
    - start ffmpeg reading raw frames from stdin (plus optional music, looped)
    - render and pipe every frame
    ~~~
    returns int: process exit code
    """
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("photo")
    parser.add_argument("output")
    parser.add_argument("--seconds", type=int, default=60)
    parser.add_argument("--flakes", type=int, default=900)
    parser.add_argument("--music", help="optional audio file, looped to the video length")
    parser.add_argument("--smoke", action="append", default=[],
                        help='chimney plume to sway: "cx,base,top,half" in output pixels (repeatable)')
    parser.add_argument("--preview", type=float, help="write a single PNG at this second instead of a video")
    args = parser.parse_args()

    frames = args.seconds * FPS
    background = load_background(args.photo)
    flakes = make_flakes(args.flakes, frames)
    plumes = [parse_smoke(s) for s in args.smoke]

    if args.preview is not None:
        raw = render_frame(background, flakes, int(args.preview * FPS) % frames, plumes)
        Image.frombytes("RGB", (WIDTH, HEIGHT), raw).save(args.output)
        return 0

    cmd = ["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
           "-s", f"{WIDTH}x{HEIGHT}", "-r", str(FPS), "-i", "-"]
    if args.music:
        cmd += ["-stream_loop", "-1", "-i", args.music, "-c:a", "aac", "-b:a", "160k", "-shortest"]
    cmd += ["-c:v", "libx264", "-preset", "medium", "-crf", "20", "-profile:v", "high",
            "-level", "4.1", "-pix_fmt", "yuv420p", "-g", "60",
            # fragmented MP4 with a seek index: a tiny header, so long videos start in ~2 s on TV sticks
            "-movflags", "+frag_keyframe+empty_moov+default_base_moof+global_sidx", args.output]

    ffmpeg = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    for frame in range(frames):
        ffmpeg.stdin.write(render_frame(background, flakes, frame, plumes))
        if frame % (FPS * 5) == 0:
            print(f"frame {frame}/{frames}", file=sys.stderr)
    ffmpeg.stdin.close()
    return ffmpeg.wait()


if __name__ == "__main__":
    sys.exit(main())
