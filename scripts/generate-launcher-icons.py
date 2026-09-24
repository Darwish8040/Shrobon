"""Generate Android launcher assets from the approved shrobon-icon.png artwork."""

from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
source = Image.open(ROOT / "shrobon-icon.png").convert("RGBA")
background = source.getpixel((source.width // 2, 0))

# Keep the complete mark inside the adaptive icon's circular safe zone.
foreground = source.copy()
pixels = foreground.load()
for y in range(foreground.height):
    for x in range(foreground.width):
        r, g, b, a = pixels[x, y]
        if r > 230 and g > 205 and b > 180:
            pixels[x, y] = (r, g, b, 0)

for density, size in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
    folder = RES / f"mipmap-{density}"
    folder.mkdir(exist_ok=True)
    source.resize((size, size), Image.Resampling.LANCZOS).save(folder / "ic_launcher.png")
    source.resize((size, size), Image.Resampling.LANCZOS).save(folder / "ic_launcher_round.png")

folder = RES / "drawable-nodpi"
folder.mkdir(exist_ok=True)
canvas = Image.new("RGBA", (432, 432))
mark = foreground.resize((264, 264), Image.Resampling.LANCZOS)
canvas.alpha_composite(mark, (84, 84))
canvas.save(folder / "shrobon_icon_foreground.png")
mono = Image.new("RGBA", canvas.size, "white")
mono.putalpha(canvas.getchannel("A"))
mono.save(folder / "shrobon_icon_monochrome.png")
print("Generated launcher assets from shrobon-icon.png; background:", background)
