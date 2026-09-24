"""Generate static Nunito weights for Android 7 and newer using fontTools."""

from pathlib import Path
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

fonts = Path(__file__).resolve().parents[1] / "app/src/main/res/font"
for name, weight in (("regular", 400), ("semibold", 600), ("bold", 700), ("extrabold", 800)):
    font = TTFont(fonts / "nunito.ttf")
    instance = instantiateVariableFont(font, {"wght": weight}, inplace=True)
    instance.save(fonts / f"nunito_{name}.ttf")
