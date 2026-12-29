#!/usr/bin/env python3
"""Zeichnet das Programmsymbol der Windows-Version aus dem Symbol der Android-App. Braucht resvg und Pillow."""
import io, re
from pathlib import Path
from PIL import Image
import resvg_py

root = Path(__file__).resolve().parent.parent
xml = (root / "app/src/main/res/drawable/ic_launcher_foreground.xml").read_text()
paths = "".join(
    f'<path d="{d}" fill="{re.search(r"fillColor=.(#[0-9A-F]+)", p).group(1) if "fillColor=" in p else "url(#g)"}"/>'
    for p in re.findall(r"<path[^>]*>", xml) for d in re.findall(r'pathData="([^"]+)"', p))
svg = f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="20 20 68 68" width="256" height="256">
<defs><linearGradient id="g" gradientUnits="userSpaceOnUse" x1="29" y1="0" x2="79" y2="0">
<stop offset="0" stop-color="#0CC867"/><stop offset=".5" stop-color="#FCC506"/><stop offset="1" stop-color="#FE1E3D"/></linearGradient></defs>
<rect x="21" y="21" width="66" height="66" rx="13" fill="#24272C"/>{paths}</svg>'''
icon = Image.open(io.BytesIO(bytes(resvg_py.svg_to_bytes(svg_string=svg)))).convert("RGBA")
(root / "desktop/src/main/resources").mkdir(exist_ok=True)
icon.save(root / "desktop/src/main/resources/yuamp.png")
icon.save(root / "desktop/yuamp.ico", sizes=[(n, n) for n in (16, 20, 24, 32, 40, 48, 64, 128, 256)])
