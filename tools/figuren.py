#!/usr/bin/env python3
"""Zeichnet die Figuren und Verzierungen der Designs und legt sie als WebP in die App.

Alle Figuren sind eigene Entwürfe für Yuamp. Aufruf: tools/figuren.py [Zielordner]
Braucht die Python-Pakete resvg-py, pillow und numpy.
"""
import io, math, random, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw
import resvg_py

INK = "#15130F"
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).parent.parent / "app/src/main/res/drawable-nodpi"
drawn = {}


def add(name, width, height, body, scale=2.0, defs=""):
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}"><defs>{defs}</defs>{body}</svg>'
    raw = resvg_py.svg_to_bytes(svg_string=svg, width=round(width * scale))
    drawn[name] = Image.open(io.BytesIO(bytes(raw))).convert("RGBA")


def g(body, move=(0, 0), scale=1.0, turn=0, around=(0, 0)):
    return f'<g transform="translate({move[0]} {move[1]}) scale({scale}) rotate({turn} {around[0]} {around[1]})">{body}</g>'


def flip(body, width):
    return f'<g transform="translate({width} 0) scale(-1 1)">{body}</g>'


def p(d, fill="none", line=INK, w=5.0, more=""):
    return f'<path d="{d}" fill="{fill}" stroke="{line}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round" {more}/>'


def e(x, y, rx, ry=None, fill="none", line=INK, w=5.0, turn=0):
    return f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry or rx}" fill="{fill}" stroke="{line}" stroke-width="{w}" transform="rotate({turn} {x} {y})"/>'


def dot(x, y, rx, ry=None, fill=INK, turn=0):
    return e(x, y, rx, ry, fill, "none", 0, turn)


def limb(d, fill, w=22, rim=5):
    """Ein Arm, Bein oder Schwanz: dicke Linie mit Umriss."""
    return p(d, line=INK, w=w + 2 * rim) + p(d, line=fill, w=w)


# ---------------------------------------------------------------- Katze: graublau, heller Latz, grüne Augen, rotes Halstuch
FUR, STRIPE, MILK = "#66718A", "#434C61", "#F6F0E4"


def cat_head(asleep):
    ear = p("M40 58L30 12Q30 4 38 8L78 32Z", FUR) + p("M46 46L41 24L62 37Z", "#F2A7A0", "none", 0)
    face = ear + flip(ear, 200) + p("M100 24C150 24 176 54 176 88C176 124 144 142 100 142C56 142 24 124 24 88C24 54 50 24 100 24Z", FUR)
    face += "".join(p(d, line=STRIPE, w=7) for d in ("M100 30V50", "M82 33L85 48", "M118 33L115 48", "M30 84H46", "M31 98L46 96", "M170 84H154", "M169 98L154 96"))
    face += p("M100 96C124 94 138 106 136 120C133 134 118 138 100 138C82 138 67 134 64 120C62 106 76 94 100 96Z", MILK, "none", 0)
    if asleep:
        face += p("M54 86Q66 97 78 86M122 86Q134 97 146 86")
    else:
        for x in (66, 134):
            face += e(x, 82, 18, 19, "#FFFFFF", w=4) + dot(x, 84, 12, 13, "#58B368") + dot(x, 84, 5, 11) + dot(x + 5, 77, 4, fill="#FFFFFF")
    face += p("M92 104H108Q106 113 100 114Q94 113 92 104Z", "#E9807C", w=3)
    face += p("M100 114Q99 125 88 125M100 114Q101 125 112 125", w=3.5)
    return face + p("M56 116L28 112M56 122L30 126M144 116L172 112M144 122L170 126", w=2.5)


def paw_front(x, y, fill, milk=None):
    return p(f"M{x} {y}h34q8 0 8 14v8q0 14 -14 14h-22q-14 0 -14 -14v-8q0 -14 8 -14Z", milk or fill) + p(f"M{x+10} {y+22}v13M{x+24} {y+22}v13", w=3.5)


def cat_lying():
    body = p("M96 170C70 112 128 66 206 68C286 70 326 118 314 170Z", FUR)
    body += "".join(p(d, line=STRIPE, w=9) for d in ("M190 72L184 98", "M218 71L216 98", "M246 78L240 102", "M272 92L262 112"))
    body += p("M244 170C232 142 258 122 284 134", w=4)
    body += limb("M312 158C296 182 232 176 200 172", FUR, 20)
    body += p("M214 164v17M236 167v17", line=STRIPE, w=8)
    body += g(paw_front(24, 0, FUR, MILK), (30, 142), .8) + g(paw_front(24, 0, FUR, MILK), (76, 144), .8)
    body += p("M42 144Q84 172 130 146L122 164Q84 180 50 160Z", "#D93A32", w=4.5)
    return body + g(cat_head(True), (6, 26), .84, -4, (100, 90))


def fish(x=0, y=0, s=1.0, fill="#F6B23C"):
    return g(p("M10 30C30 2 70 2 92 28L118 8Q112 30 118 54L92 34C70 60 30 60 10 30Z", fill) + p("M44 12Q56 30 44 50", w=3.5) + dot(28, 26, 4.5) + p("M62 24h8M62 36h8", w=3), (x, y), s)


add("cat_peek", 200, 176, cat_head(False) + g(paw_front(24, 0, FUR, MILK), (6, 132)) + g(paw_front(24, 0, FUR, MILK), (112, 132)))
add("cat_sleep", 330, 196, cat_lying())
cloud = "M52 70C20 72 14 36 42 32C44 6 84 4 94 20C112 4 148 14 144 40C166 50 154 82 128 76C116 94 68 92 52 70Z"
add("cat_dream", 330, 292, g(cat_lying(), (0, 96)) + g(p(cloud, "#FFFFFF", w=4.5) + fish(42, 26, .62, "#8CC4E8"), (140, 2), 1.1) + e(172, 114, 9, 7, "#FFFFFF", w=4) + e(150, 130, 6, 5, "#FFFFFF", w=4))
yarn = e(70, 66, 52, 50, "#D93A32") + "".join(p(d, line="#8E1F1B", w=4) for d in ("M26 46Q70 20 112 44", "M20 66Q66 38 120 66", "M24 88Q60 54 116 88", "M52 20Q36 66 64 112", "M82 18Q64 66 94 110"))
add("yarn", 170, 124, p("M112 100Q136 122 160 106", line=INK, w=11) + p("M112 100Q136 122 160 106", line="#D93A32", w=5) + yarn)
add("grip_fish", 128, 64, fish(2, 1, 1.0))

# ---------------------------------------------------------------- Hund Bello: karamellbraun, dunkle Ohren, türkises Halsband
COAT, EAR, CREAM, TEAL = "#D9954F", "#7A4524", "#FBEAD0", "#1FA3A0"


def dog_head(mood="wach", hat=False, phones=False):
    ear = p("M50 48C22 40 4 66 8 104C10 130 34 138 46 118C56 102 54 74 62 58Z", EAR)
    top = p("M100 20C142 20 162 48 160 82C158 116 138 146 100 146C62 146 42 116 40 82C38 48 58 20 100 20Z", COAT)
    blaze = p("M100 22C112 40 110 66 132 86C146 110 128 140 100 140C72 140 54 110 68 86C90 66 88 40 100 22Z", CREAM, "none", 0)
    face = top + blaze
    if mood == "wach":
        face += dot(74, 74, 8, 10) + dot(126, 74, 8, 10) + dot(77, 70, 3, fill="#fff") + dot(129, 70, 3, fill="#fff")
        face += p("M62 56Q72 48 82 54M138 56Q128 48 118 54", line=EAR, w=5)
    else:
        face += p("M62 76Q73 64 84 76M116 76Q127 64 138 76")
    face += p("M92 132Q100 152 108 132Z", "#EE7C7C", w=4) if mood != "still" else ""
    face += p("M78 118Q82 134 100 128Q118 134 122 118M100 108V127", w=4)
    face += p("M82 94Q100 86 118 94Q118 110 100 111Q82 110 82 94Z", EAR, w=4) + dot(92, 96, 5, 3, "#C79B7E")
    out = ear + flip(ear, 200) + face
    if phones:
        out += p("M34 84C30 -10 170 -10 166 84", w=17) + p("M34 84C30 -10 170 -10 166 84", line=TEAL, w=8)
        cup = p("M24 66h14q8 0 8 10v26q0 10 -8 10h-14q-10 0 -10 -23t10 -23Z", TEAL)
        out += cup + flip(cup, 200)
    if hat:
        out += p("M48 46C50 4 150 4 152 46Z", "#1E6E5C") + "".join(p(d, line="#154E41", w=4) for d in ("M76 17Q70 30 70 42", "M100 13V42", "M124 17Q130 30 130 42"))
        out += p("M44 40Q100 24 156 40Q162 56 154 62Q100 46 46 62Q38 56 44 40Z", "#F3D9A4") + e(100, 4, 15, 13, "#F3D9A4", w=4.5)
    return out


def collar(x, y, w=64):
    return p(f"M{x-w/2} {y}q{w/2} 16 {w} 0v13q{-w/2} 16 {-w} 0Z", TEAL, w=4) + e(x, y + 23, 8, 8, "#F6C13A", w=3.5)


def foot(x, y, fill=CREAM):
    return e(x, y, 23, 13, fill, w=4.5) + p(f"M{x-6} {y+2}v8M{x+6} {y+2}v8", w=3)


def quilt(d, seams):
    return p(d, "#D62F2B") + "".join(p(s, line="#8F1916", w=4) for s in seams)


dance = limb("M142 210C176 206 182 184 172 166", COAT, 13) + limb("M72 176C44 172 30 154 26 132", COAT, 17) + limb("M128 176C156 166 166 148 172 122", COAT, 17)
dance += limb("M84 236C82 256 76 266 66 272", COAT, 19) + limb("M118 236C126 250 140 254 154 246", COAT, 19) + foot(56, 276) + g(foot(0, 0), (164, 240), 1, -38)
dance += p("M100 144C140 144 146 190 136 224C130 246 72 246 66 224C56 190 62 144 100 144Z", COAT) + p("M100 166C122 166 124 200 118 218C114 230 88 230 84 218C78 200 80 166 100 166Z", CREAM, "none", 0)
dance += dot(26, 130, 11, 11, CREAM) + dot(172, 120, 11, 11, CREAM) + collar(100, 146)
add("dog_dance", 210, 296, dance + g(dog_head("froh"), (4, 0), .96, 5, (100, 90)) + p("M10 176Q2 190 8 206M196 268Q206 262 206 250", w=4))
sit = limb("M144 226C184 230 192 206 182 188", COAT, 13) + p("M100 138C146 138 154 200 150 246H50C46 200 54 138 100 138Z", COAT) + p("M100 160C126 160 128 206 122 240H78C72 206 74 160 100 160Z", CREAM, "none", 0)
sit += p("M80 200V244M120 200V244", w=4.5) + foot(54, 246) + foot(146, 246) + foot(84, 250) + foot(116, 250) + collar(100, 142)
add("dog_sit", 210, 268, sit + g(dog_head("still", phones=True), (2, 4), .98))
add("dog_peek", 200, 178, g(dog_head("wach"), (0, 0)) + paw_front(26, 138, COAT, CREAM) + paw_front(140, 138, COAT, CREAM))

wsit = quilt("M100 128C160 128 176 196 168 244H32C24 196 40 128 100 128Z", ("M100 146V240", "M38 178Q100 196 162 178", "M32 210Q100 228 168 210"))
wsit += limb("M44 170C24 190 30 214 56 218", "#D62F2B", 24) + limb("M156 170C176 190 170 214 144 218", "#D62F2B", 24) + dot(62, 220, 11, 10, CREAM) + dot(138, 220, 11, 10, CREAM)
wsit += foot(62, 250) + foot(138, 250) + p("M56 138Q100 166 144 138L148 156Q100 186 52 156Z", "#D62F2B")
add("dog_winter", 210, 270, wsit + g(dog_head("still", hat=True), (4, 10), .94))
walk = limb("M70 178C44 176 28 164 18 148", "#D62F2B", 24) + limb("M130 178C156 176 172 164 182 148", "#D62F2B", 24) + dot(14, 142, 13, 12, CREAM) + dot(186, 142, 13, 12, CREAM)
walk += limb("M82 236C82 252 74 262 64 268", COAT, 20) + limb("M120 236C128 252 142 256 156 250", COAT, 20) + foot(54, 274) + g(foot(0, 0), (166, 246), 1, -32)
walk += quilt("M100 134C152 134 160 196 152 232Q100 250 48 232C40 196 48 134 100 134Z", ("M100 150V240", "M46 180Q100 196 154 180", "M46 210Q100 226 154 210")) + p("M60 138Q100 164 140 138L146 154Q100 184 54 154Z", "#D62F2B")
add("dog_walk", 200, 292, walk + g(dog_head("froh", hat=True), (6, 12), .92, -4, (100, 90)))

# ---------------------------------------------------------------- Vogel: runder blauer Vogel mit orangem Bauch
def bird(winter=False, wing=False):
    b = p("M26 78L2 92L24 98Z", "#2F6FB3") + p("M70 20C104 20 116 50 110 78C104 106 78 114 56 108C28 102 16 76 28 50C36 32 50 20 70 20Z", "#4A97DB")
    b += p("M96 62C104 86 82 108 58 104C52 84 70 62 96 62Z", "#F59A45", "none", 0) + p("M106 46L128 54L106 62Z", "#F6C13A", w=4.5) + dot(88, 46, 6, 7) + dot(90, 43, 2.2, fill="#fff")
    b += p("M60 62C36 48 14 34 8 12C36 10 70 30 74 58Z" if wing else "M34 66C48 52 74 62 72 82C58 94 38 88 34 66Z", "#2F6FB3", w=4.5)
    b += p("M56 110v12M56 122l-8 5M56 122l8 5M78 110v12M78 122l-8 5M78 122l8 5", line="#C9772B", w=4.5)
    if winter:
        b += p("M42 32C48 2 98 4 100 32Z", "#D62F2B", w=4.5) + p("M38 30Q70 20 104 30V40Q70 30 38 40Z", "#FFFFFF", w=4) + e(72, 6, 8, 7, "#FFFFFF", w=4)
        b += p("M30 72Q70 92 112 68L112 80Q70 104 30 84Z", "#D62F2B", w=4) + p("M46 84L38 108L52 110L58 90Z", "#D62F2B", w=4)
    return b


add("bird", 132, 132, bird(), 1.6)
add("bird_winter", 132, 132, bird(True), 1.6)
add("bird_fly", 250, 132, p("M6 96C40 60 70 74 58 92C46 108 34 84 62 74C80 68 96 72 108 80", w=4) + g(bird(wing=True), (116, 0)), 1.6)
add("bird_dream", 200, 170, g(p(cloud, "#FFFFFF", w=4), (4, 0), 1.18) + g(bird(), (56, 12), .68) + e(34, 122, 9, 8, "#FFFFFF", w=4) + e(14, 142, 6, 5, "#FFFFFF", w=4), 1.6)

# ---------------------------------------------------------------- Anime-Figur: violetter Bob mit türkiser Strähne und Kopfhörern
HAIR, SKIN = "#5A438F", "#FFE3D3"


def chibi(wink):
    b = p("M44 96C36 30 74 6 116 6C162 6 196 34 188 100C190 132 186 150 174 164H56C46 148 42 128 44 96Z", "#432F70", "#1D1533", 4)
    b += p("M66 232C64 192 84 176 116 176C148 176 168 192 166 232Z", "#26304A", "#11162A", 4) + p("M88 180Q116 206 144 180", "#1A2136", "#11162A", 4) + p("M104 194V216M128 194V216", line="#3FE0F5", w=4)
    b += p("M60 104C60 66 84 52 116 52C148 52 172 66 172 104C172 146 146 170 116 170C86 170 60 146 60 104Z", SKIN, "#1D1533", 4)
    for x in (90, 142):
        if wink and x == 142:
            b += p("M126 116Q142 100 158 116", line="#2A1D4D", w=6)
        else:
            b += dot(x, 114, 14, 19, "#2A1D4D") + dot(x, 119, 11, 13, "#7B4FE0") + dot(x, 125, 8, 6, "#45E0F5") + dot(x - 4, 106, 5, 6, "#fff") + dot(x + 5, 122, 2.5, fill="#fff")
    b += p("M76 90Q90 82 102 88M130 88Q142 82 156 90", line="#432F70", w=4) + dot(76, 138, 9, 5, "#FFB5AE") + dot(156, 138, 9, 5, "#FFB5AE")
    b += p("M104 144Q116 158 128 144Z", "#C2506A", "#6B2440", 3)
    b += p("M50 108C46 54 78 26 116 26C158 26 188 54 182 108C174 98 168 86 166 74C160 84 152 88 146 90C146 80 142 72 138 66C130 82 112 92 92 94C96 86 98 80 98 74C88 88 72 96 66 98C62 102 56 106 50 108Z", HAIR, "#1D1533", 4)
    b += p("M138 66C142 72 146 80 146 90C152 88 160 84 166 74C160 52 148 40 134 34C136 44 138 56 138 66Z", "#3FE0F5", "#1D1533", 3.5)
    b += p("M50 92C44 -8 188 -8 182 92", line="#11162A", w=15) + p("M50 92C44 -8 188 -8 182 92", line="#D5DCEB", w=7)
    cup = p("M40 78h14q8 0 8 12v28q0 12 -8 12h-14q-12 0 -12 -26t12 -26Z", "#1CC7E0", "#11162A", 4) + dot(42, 104, 6, 12, "#B7F6FF")
    b += cup + flip(cup, 232)
    b += limb("M170 224C186 214 192 204 194 192", "#26304A", 20, 4) + p("M186 190C178 176 182 170 188 174L188 152Q192 146 197 152L199 168L206 150Q213 146 214 154L208 178C210 194 194 200 186 190Z", SKIN, "#1D1533", 4)
    return b


add("chibi", 232, 234, chibi(False))
add("chibi_wink", 232, 234, chibi(True), 1.5)
maze = "M4 4H92M4 4V92M14 14H70M14 14V70M26 26H48V38H38V48H26ZM58 26V48M26 58H48M58 58V70M70 58H58M82 14V34M14 82H34"
add("corner", 96, 96, f'<path d="{maze}" fill="none" stroke="#7C93B8" stroke-width="2.4"/>', 1.5)

# ---------------------------------------------------------------- Comic-Griffe und Kleinteile
def pad(fill, ink, rim=INK):
    b = p("M50 96C24 96 10 82 14 62C-2 46 8 26 24 28C24 6 46 2 50 16C54 2 76 6 76 28C92 26 102 46 86 62C90 82 76 96 50 96Z", fill, rim)
    return b + dot(50, 68, 21, 17, ink) + dot(22, 46, 8, 10, ink, -25) + dot(39, 28, 8, 11, ink, -8) + dot(61, 28, 8, 11, ink, 8) + dot(78, 46, 8, 10, ink, 25)


bone = p("M32 19H96C94 4 114 0 119 15C134 17 134 40 119 43C116 60 94 58 96 44H32C34 58 12 60 10 43C-4 40 -4 17 10 15C14 0 34 4 32 19Z", "#F3E4C6")
add("grip_paw", 100, 100, pad("#FFF6DF", "#2B2A2A"))
add("grip_bone", 130, 62, bone)
add("grip_bone_tilt", 130, 100, g(bone, (0, 18), 1, -20, (64, 32)))


def record(label, mark=""):
    b = e(60, 60, 55, 55, "#2B2B2E", w=5) + "".join(e(60, 60, r, r, line="#56565C", w=2) for r in (47, 41, 35, 29))
    return b + p("M24 42A41 41 0 0 1 42 24M96 78A41 41 0 0 1 78 96", line="#B9B9C0", w=5) + e(60, 60, 19, 19, label, w=3.5) + (mark or dot(60, 60, 4))


one, two = "M10 44V8Q18 22 26 24", "M12 46V12L46 4V38M12 22L46 14"
note1 = p(one, w=5) + dot(5, 45, 8, 6, turn=-20)
note2 = p(two, w=5) + dot(6, 47, 8, 6, turn=-20) + dot(40, 39, 8, 6, turn=-20)
add("note", 32, 54, g(note1, (3, 0)))
add("notes", 52, 56, g(note2, (2, 0)))
add("vinyl_notes", 170, 128, g(record("#F7EBD0"), (22, 4)) + g(note2, (0, 2), .62) + g(note1, (146, 2), .7) + g(note1, (6, 90), .6) + p("M150 78Q148 96 138 106M162 82Q160 102 148 114", w=3.5))
add("vinyl_paw", 170, 128, g(record("#F58A2C", g(pad("#8A3F10", "#F9D7A8", "none"), (47, 47), .26)), (22, 4)) + p("M20 26Q10 36 8 50M30 12Q18 20 12 30M150 80Q148 96 138 106M162 84Q160 102 148 114", w=3.5))
add("magnifier", 64, 64, p("M38 40L56 58", line=INK, w=15) + p("M38 40L56 58", line="#F6B62C", w=7) + e(26, 26, 19, 19, "#BFE4F7", w=11) + e(26, 26, 19, 19, line="#F6B62C", w=4) + p("M17 24Q19 17 25 16", line="#fff", w=3.5))
tape = p("M4 34L34 4L40 9L44 7L58 22L54 26L26 54L22 50L18 52Z", "#FFF6DC", w=2.5, more='fill-opacity="0.8"') + p("M16 34L34 16M26 42L44 24", line="#CDB98A", w=1.5)
add("tape", 62, 58, tape, 1.5)
random.seed(4)
claws = "".join(f'<path d="M{x} {y}q{38*s} {-6*s} {74*s} {-30*s}q{-22*s} {28*s} {-66*s} {44*s}q{14*s} {-6*s} {10*s} {-12*s}Z" fill="#15130F"/>' for x, y, s in ((-24, 34, 1.0), (52, 26, .8), (-20, 86, .92), (-22, 134, .74), (-22, 176, .56), (112, 20, .5)))
add("stripes", 170, 210, '<rect width="170" height="210" fill="url(#f)"/>' + claws, 1.5, '<radialGradient id="f" cx="0" cy="0" r="1" gradientTransform="scale(.95 1)"><stop offset="0" stop-color="#FF9526"/><stop offset=".45" stop-color="#FF9526" stop-opacity=".75"/><stop offset="1" stop-color="#FF9526" stop-opacity="0"/></radialGradient>')

# ---------------------------------------------------------------- Winter
flake = "".join(f'<g transform="rotate({a} 30 30)"><path d="M30 30V4M22 10L30 18L38 10M24 20L30 26L36 20" fill="none" stroke="#8FA9C4" stroke-width="3.4" stroke-linecap="round"/></g>' for a in range(0, 360, 60))
add("flake", 60, 60, flake)
cap = "M6 78C0 60 2 20 16 12C60 -2 120 14 170 8C230 2 290 18 340 12C364 10 366 28 344 30C300 36 268 24 226 30C180 38 150 26 110 32C70 38 40 28 30 42C22 54 26 82 16 84Q8 86 6 78Z"
add("snow", 366, 90, p(cap, "#FFFFFF", w=4) + p("M22 64C20 40 34 34 60 36M130 34Q180 38 222 24", line="#C9D8E4", w=5))
add("snow_small", 190, 90, g(p("M6 78C0 60 2 20 16 12C60 -2 110 14 164 8C186 8 186 26 166 28C120 34 70 30 40 34C24 40 26 82 16 84Q8 86 6 78Z", "#FFFFFF", w=4) + p("M22 62C22 44 34 38 60 38", line="#C9D8E4", w=5)))
add("snow_ground", 800, 90, p("M-6 34C80 8 190 14 300 36C400 52 520 40 620 24C690 14 760 16 806 30V96H-6Z", "#FFFFFF", w=3.4) + p("M20 56Q90 40 170 58M560 66Q650 50 740 62", line="#D6E2EC", w=7))

# ---------------------------------------------------------------- K-Pop: Glanz, Herzen, Sterne
def shiny(name, a, b, rim):
    return f'<linearGradient id="{name}" x1="0" y1="0" x2="0.6" y2="1"><stop offset="0" stop-color="{a}"/><stop offset="1" stop-color="{b}"/></linearGradient>'


HEART = "M50 90C20 68 8 50 8 32C8 14 22 6 34 8C42 10 48 16 50 22C52 16 58 10 66 8C78 6 92 14 92 32C92 50 80 68 50 90Z"
for name, a, b, rim in (("heart_pink", "#FFC9D9", "#F77FA3", "#D7688F"), ("heart_lilac", "#EFE4FF", "#C4A2EC", "#A583CC"), ("heart_lime", "#E9FBC5", "#9BE3C0", "#A9C99A")):
    add(name, 100, 98, p(HEART, "url(#a)", rim, 5) + p("M20 32Q22 20 34 19", line="#fff", w=6), 1.2, shiny("a", a, b, rim))
STAR = "M50 6Q55 6 58 13L67 33L89 36Q98 38 92 46L76 61L80 84Q81 94 71 89L50 78L29 89Q19 94 20 84L24 61L8 46Q2 38 11 36L33 33L42 13Q45 6 50 6Z"
add("grip_star", 100, 98, p(STAR, "url(#a)", "#D7688F", 5) + p("M30 42L42 40", line="#fff", w=6), 1.2, shiny("a", "#FFD5E0", "#F98DAE", ""))
add("sparkle", 60, 60, '<path d="M30 2Q33 27 58 30Q33 33 30 58Q27 33 2 30Q27 27 30 2Z" fill="#FFFBEF"/>', 1.5)
sectors = ""
tints = ["#F9C6DC", "#E3C6F2", "#C3D5F8", "#C4EEF0", "#E6F3DA", "#FBE3D3"] * 2
for n, tint in enumerate(tints):
    a, b = (math.radians(n * 30 + d) for d in (0, 31))
    sectors += f'<path d="M60 60L{60+54*math.cos(a):.2f} {60+54*math.sin(a):.2f}A54 54 0 0 1 {60+54*math.cos(b):.2f} {60+54*math.sin(b):.2f}Z" fill="{tint}"/>'
cd = sectors + "".join(e(60, 60, r, r, line="#FFFFFF", w=1.6) for r in (46, 39, 32)) + e(60, 60, 55, 55, line="#B79AD0", w=3.5) + e(60, 60, 18, 18, "#F3E6F8", "#B79AD0", 3) + e(60, 60, 7, 7, "#FFFFFF", "#B79AD0", 3)
star4 = '<path d="M15 0Q16.500 13.500 30 15Q16.500 16.500 15 30Q13.500 16.500 0 15Q13.500 13.500 15 0Z" fill="#F29BBE"/>'
add("cd", 150, 132, g(cd, (15, 6)) + g(star4, (0, 4), .8) + g(star4, (124, 0), .9) + g(star4, (2, 104), .7) + g(star4, (124, 102), .8))

# ---------------------------------------------------------------- ACDC: Metall, Blitze, Lautsprecher
steel = '<linearGradient id="s" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#E6E2D8"/><stop offset=".35" stop-color="#7D7A73"/><stop offset=".55" stop-color="#C9C5BA"/><stop offset="1" stop-color="#4A4843"/></linearGradient>'
rays = "".join(f'<path d="M40 40L{40+34*math.cos(math.radians(a)):.1f} {40+34*math.sin(math.radians(a)):.1f}" stroke="{c}" stroke-opacity=".28" stroke-width="5"/>' for a, c in zip(range(0, 360, 20), ["#FFFFFF", "#000000"] * 9))
add("knob_steel", 80, 80, e(40, 40, 36, 36, "url(#s)", "#1A1917", 5) + rays + e(40, 40, 33, 33, line="#FFFFFF", w=1.2), 1.5, steel)
BOLT = "M58 4L14 66H42L22 126L78 50H48Z"
add("grip_bolt", 92, 130, p(BOLT, "url(#s)", "#1F1A14", 5) + p("M55 14L25 60", line="#FFF6E4", w=2.5), 1.4, '<linearGradient id="s" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#F0DFC2"/><stop offset=".5" stop-color="#9C8163"/><stop offset="1" stop-color="#5D4934"/></linearGradient>')
add("bolt", 92, 130, p(BOLT, "#FF9D2E", "#FF5A1F", 14, 'stroke-opacity="0.35"') + p(BOLT, "#FFC75A", "none", 0), 1.0)
add("grip_pick", 90, 100, p("M45 95C22 72 4 40 8 20C14 2 76 2 82 20C86 40 68 72 45 95Z", "url(#s)", "#1A1917", 5) + p(BOLT, "#1C1B19", "none", 0, 'transform="translate(26 14) scale(.42 .48)"'), 1.5, steel)
cone = '<radialGradient id="c"><stop offset="0" stop-color="#4C4A46"/><stop offset=".25" stop-color="#1B1A19"/><stop offset=".7" stop-color="#2F2D2A"/><stop offset="1" stop-color="#0E0E0D"/></radialGradient>'
ray = p("M4 4L22 14L16 18L32 30L12 20L18 16Z", "#D9C7A6", "none", 0)
box = e(75, 66, 52, 52, "#24231F", "#59554D", 6) + e(75, 66, 43, 43, "url(#c)", "#0B0B0A", 4) + "".join(e(75, 66, r, r, line="#4A4741", w=1.6) for r in (36, 29)) + e(75, 66, 14, 14, "url(#c)", "#57534B", 2)
add("speaker", 150, 132, box + ray + flip(ray, 150) + f'<g transform="translate(0 132) scale(1 -1)">{ray}{flip(ray, 150)}</g>', 1.6, cone)
add("screw", 32, 32, e(16, 16, 12, 12, "url(#s)", "#0F0E0D", 3.5) + p("M9 19L23 13", line="#1A1816", w=3.5), 1.5, steel.replace("#E6E2D8", "#A79C88").replace("#C9C5BA", "#8D8371"))

rng = np.random.default_rng(7)


def noise(size, blur):
    """Rauschen, das sich nahtlos aneinanderlegen lässt, von 0 bis 1."""
    f = np.fft.fft2(rng.standard_normal((size, size)))
    fx, fy = np.meshgrid(np.fft.fftfreq(size), np.fft.fftfreq(size))
    n = np.real(np.fft.ifft2(f * np.exp(-((fx * blur[0]) ** 2 + (fy * blur[1]) ** 2) * 20)))
    return (n - n.min()) / (n.max() - n.min())


def texture(name, rgb, alpha):
    drawn[name] = Image.fromarray(np.dstack([np.clip(rgb, 0, 255), np.clip(alpha, 0, 1) * 255]).astype(np.uint8), "RGBA")


S = 384
base = 43 + 12 * (noise(S, (5, 5)) - .5) + 9 * (noise(S, (6, .25)) - .5) + 30 * (noise(S, (.25, .25)) - .5) + 14 * (noise(S, (1.5, 1.5)) - .5) + 9 * (noise(S, (30, 30)) - .5)
marks = Image.new("L", (S, S), 128)
pen = ImageDraw.Draw(marks)
for _ in range(34):
    x, y, a, n = random.uniform(20, S - 60), random.uniform(20, S - 60), random.uniform(-1.2, 1.2), random.uniform(8, 38)
    pen.line([x, y, x + n * math.cos(a), y + n * math.sin(a)], fill=random.choice([84, 100, 158, 172]), width=random.choice([1, 1, 2]))
base += (np.asarray(marks, float) - 128) * .42
rust = np.clip((noise(S, (7, 7)) - .72) * 3.2, 0, 1) * (.5 + noise(S, (2, 2)))
metal = np.dstack([base * (1 + .55 * rust), base * (1 + .1 * rust), base * (.95 - .25 * rust)])
texture("tile_metal", metal, np.ones((S, S)))
yy, xx = np.mgrid[0:32, 0:32]
wires = np.minimum(np.abs((xx + yy) % 16 - 8), np.abs((xx - yy) % 16 - 8))
texture("tile_mesh", np.dstack([np.where(wires > 5.6, 82, 13)] * 3) * np.array([1, .97, .9]), np.ones((32, 32)))
yy, xx = np.mgrid[0:12, 0:12]
texture("tile_cloth", np.dstack([24 + 16 * (((xx // 3 + yy // 3) % 2) == 0) + 5 * (yy % 3 == 0)] * 3) * np.array([1, .98, .93]), np.ones((12, 12)))

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name, image in drawn.items():
        image.save(OUT / f"{name}.webp", quality=88, method=6, lossless=name.startswith("tile_m") and name != "tile_metal" or name == "tile_cloth")
    print(len(drawn), "Bilder,", sum(f.stat().st_size for f in OUT.glob("*.webp")) // 1024, "KB")
