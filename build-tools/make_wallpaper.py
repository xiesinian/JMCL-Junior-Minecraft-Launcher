import math
import random
import sys

from PIL import Image, ImageDraw, ImageFilter

W, H = 1920, 1080
out = sys.argv[1]

random.seed(20261115)

# Base diagonal gradient from deep teal to light aqua
img = Image.new("RGB", (W, H))
draw = ImageDraw.Draw(img)
c1 = (6, 46, 58)      # deep teal
c2 = (14, 110, 122)   # teal
c3 = (66, 184, 182)   # aqua
for y in range(H):
    t = y / (H - 1)
    if t < 0.55:
        k = t / 0.55
        col = tuple(round(c1[i] + (c2[i] - c1[i]) * k) for i in range(3))
    else:
        k = (t - 0.55) / 0.45
        col = tuple(round(c2[i] + (c3[i] - c2[i]) * k) for i in range(3))
    draw.line([(0, y), (W, y)], fill=col)

# Soft aurora blobs
blobs = Image.new("RGB", (W, H), (0, 0, 0))
bd = ImageDraw.Draw(blobs)
palette = [(0, 255, 214), (120, 255, 220), (0, 190, 255), (150, 255, 240)]
for i in range(14):
    r = random.randint(220, 620)
    cx = random.randint(-200, W + 200)
    cy = random.randint(int(H * 0.15), int(H * 0.95))
    color = random.choice(palette)
    bd.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color)
blobs = blobs.filter(ImageFilter.GaussianBlur(260))
img = Image.blend(img, Image.blend(img, blobs, 0.55), 0.5)

# Subtle voxel grid in the lower half, fading out
grid = Image.new("RGBA", (W, H), (0, 0, 0, 0))
gd = ImageDraw.Draw(grid)
step = 90
for x in range(0, W, step):
    alpha = max(0, 34 - abs(x - W // 2) // 40)
    gd.line([(x, int(H * 0.58)), (x, H)], fill=(255, 255, 255, alpha), width=1)
for y in range(int(H * 0.58), H, step):
    alpha = max(0, 34 - (y - int(H * 0.58)) // 18)
    gd.line([(0, y), (W, y)], fill=(255, 255, 255, alpha), width=1)
img = Image.alpha_composite(img.convert("RGBA"), grid).convert("RGB")

# Vignette
vig = Image.new("L", (W, H), 0)
vd = ImageDraw.Draw(vig)
for i in range(60):
    vd.ellipse(
        [int(-W * 0.25 + i * 12), int(-H * 0.25 + i * 7),
         int(W * 1.25 - i * 12), int(H * 1.25 - i * 7)],
        fill=max(0, 70 - i)
    )
vig = vig.filter(ImageFilter.GaussianBlur(180))
dark = Image.new("RGB", (W, H), (3, 24, 30))
img = Image.composite(dark, img, vig.point(lambda v: int(v * 0.85)))

img.save(out, "JPEG", quality=90, optimize=True, progressive=True)
print("wrote", out, img.size)
