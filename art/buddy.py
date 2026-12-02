"""Draws Fold-Up's mascot, the folder buddy, as SVG.

    python3 art/buddy.py OUT_DIR   # writes the variants below as .svg

Variants: awake (big shiny eyes, waving) or asleep (eyes closed); night
("neo") or paper palette; with or without the app-icon background. The
icon foreground is scaled into Android's adaptive-icon safe zone.
"""
import os, sys

PAL = {
    "neo": dict(g=("#ff3d9a", "#a855f7", "#22d3ee"), back=("#8b5cf6", "#4c1d95"), ink="#1a1033", ear="#ffd2e6"),
    "paper": dict(g=("#e39a62", "#d0708a", "#c65b7c"), back=("#b8735a", "#8a4a5c"), ink="#3c2a33", ear="#ffe2ee"),
}

def svg(awake=True, palette="neo", background=False, scale=1.0):
    p = PAL[palette]
    g1, g2, g3 = p["g"]; b1, b2 = p["back"]; ink = p["ink"]
    body = "M220 382 C220 354 242 332 270 332 H754 C782 332 804 354 804 382 V738 C804 776 776 804 738 804 H286 C248 804 220 776 220 738 Z"
    eyes = (
        f'''<ellipse cx="420" cy="548" rx="42" ry="50" fill="{ink}"/><ellipse cx="604" cy="548" rx="42" ry="50" fill="{ink}"/>
<circle cx="435" cy="529" r="16" fill="#fff"/><circle cx="619" cy="529" r="16" fill="#fff"/>
<circle cx="407" cy="569" r="7" fill="#fff" opacity=".85"/><circle cx="591" cy="569" r="7" fill="#fff" opacity=".85"/>
<path d="M486 620 C494 656 530 656 538 620 Z" fill="#ff7fb2" stroke="{ink}" stroke-width="13" stroke-linejoin="round"/>'''
        if awake else
        f'''<g stroke="{ink}" stroke-width="22" stroke-linecap="round" fill="none"><path d="M380 548 Q420 586 460 548"/><path d="M564 548 Q604 586 644 548"/>
<path d="M512 626 C506 648 484 654 468 642 M512 626 C518 648 540 654 556 642"/></g>
<path d="M494 602 C494 590 530 590 530 602 C530 612 516 622 512 624 C508 622 494 612 494 602 Z" fill="{ink}"/>'''
    )
    wave = (
        f'''<path d="M792 640 C826 600 846 556 852 512" stroke="url(#gb)" stroke-width="64" stroke-linecap="round" fill="none"/>
<g transform="rotate(18 862 452)">
  <ellipse cx="862" cy="452" rx="62" ry="70" fill="#fffaf3" stroke="{ink}" stroke-width="13"/>
  <ellipse cx="862" cy="474" rx="24" ry="19" fill="#ff9cc8"/>
  <circle cx="830" cy="430" r="11" fill="#ff9cc8"/><circle cx="862" cy="418" r="11" fill="#ff9cc8"/><circle cx="894" cy="430" r="11" fill="#ff9cc8"/>
</g>'''
        if awake else ""
    )
    feet = f'''<g fill="#fffaf3" stroke="{ink}" stroke-width="13"><ellipse cx="398" cy="808" rx="60" ry="34"/><ellipse cx="626" cy="808" rx="60" ry="34"/></g>'''
    art = f'''<g filter="url(#sh)">
  <path d="M232 420 V286 C232 264 248 248 270 248 H340 C354 248 362 254 368 264 L380 288 H758 C778 288 792 302 792 322 V420 Z" fill="url(#back)"/>
  <g transform="rotate(-6 510 380)">
    <rect x="392" y="222" width="250" height="290" rx="22" fill="#fffaf3"/>
    <path d="M430 276 H604 M430 318 H574 M430 360 H590" stroke="#e8dcc8" stroke-width="13" stroke-linecap="round"/>
  </g>
  <path d="M300 372 C292 300 300 240 330 216 C366 212 412 262 442 318 Z" fill="url(#gb)"/>
  <path d="M724 372 C732 300 724 240 694 216 C658 212 612 262 582 318 Z" fill="url(#gb)"/>
  <path d="{body}" fill="url(#gb)"/>
  {wave}
</g>
<path d="M318 330 C312 290 318 258 336 244 C358 244 388 278 406 308 Z" fill="url(#earIn)"/>
<path d="M706 330 C712 290 706 258 688 244 C666 244 636 278 618 308 Z" fill="url(#earIn)"/>
<path d="{body}" fill="url(#hl)"/>
{eyes}
<ellipse cx="342" cy="630" rx="52" ry="29" fill="url(#blush)"/><ellipse cx="682" cy="630" rx="52" ry="29" fill="url(#blush)"/>
{feet}'''
    defs = f'''<defs>
  <linearGradient id="gb" gradientUnits="userSpaceOnUse" x1="220" y1="230" x2="880" y2="810"><stop offset="0" stop-color="{g1}"/><stop offset=".5" stop-color="{g2}"/><stop offset="1" stop-color="{g3}"/></linearGradient>
  <linearGradient id="back" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{b1}"/><stop offset="1" stop-color="{b2}"/></linearGradient>
  <linearGradient id="earIn" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{p['ear']}"/><stop offset="1" stop-color="{p['ear']}" stop-opacity=".2"/></linearGradient>
  <radialGradient id="blush"><stop offset="0" stop-color="#ffb0d6" stop-opacity=".95"/><stop offset="1" stop-color="#ffb0d6" stop-opacity="0"/></radialGradient>
  <radialGradient id="hl" cx="30%" cy="18%" r="70%"><stop offset="0" stop-color="#fff" stop-opacity=".38"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>
  <radialGradient id="bg" cx="30%" cy="18%" r="95%"><stop offset="0" stop-color="#2a1a55"/><stop offset=".55" stop-color="#140f2c"/><stop offset="1" stop-color="#0d0b1a"/></radialGradient>
  <filter id="sh" x="-30%" y="-30%" width="160%" height="160%"><feDropShadow dx="0" dy="20" stdDeviation="24" flood-color="{g1}" flood-opacity=".35"/></filter>
</defs>'''
    bg = '<rect width="1024" height="1024" fill="url(#bg)"/>' if background else ""
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024">{defs}{bg}
<g transform="translate(512 520) scale({scale}) translate(-540 -520)">{art}</g></svg>'''

def mono():
    """White silhouette for Android's themed icons (black = cut out)."""
    body = "M220 382 C220 354 242 332 270 332 H754 C782 332 804 354 804 382 V738 C804 776 776 804 738 804 H286 C248 804 220 776 220 738 Z"
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024"><g transform="translate(512 520) scale(0.74) translate(-540 -520)">
<g fill="#fff"><path d="M232 420 V286 C232 264 248 248 270 248 H340 C354 248 362 254 368 264 L380 288 H400 V420 Z"/><path d="M300 372 C292 300 300 240 330 216 C366 212 412 262 442 318 Z"/><path d="M724 372 C732 300 724 240 694 216 C658 212 612 262 582 318 Z"/><path d="{body}"/>
<path d="M792 640 C826 600 846 556 852 512" stroke="#fff" stroke-width="64" stroke-linecap="round" fill="none"/><ellipse cx="862" cy="452" rx="62" ry="70" transform="rotate(18 862 452)"/></g>
<ellipse cx="420" cy="548" rx="42" ry="50" fill="#000"/><ellipse cx="604" cy="548" rx="42" ry="50" fill="#000"/>
<path d="M486 620 C494 656 530 656 538 620 Z" fill="#000"/></g></svg>'''

if __name__ == "__main__":
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    w = lambda name, s: open(os.path.join(out, name + ".svg"), "w").write(s)
    for pal in PAL:
        w(f"buddy_wave_{pal}", svg(True, pal))
        w(f"buddy_sleep_{pal}", svg(False, pal))
    w("icon-foreground", svg(True, "neo", scale=0.74))
    w("icon-preview", svg(True, "neo", background=True, scale=0.74))
    w("icon-monochrome", mono())
    print("written to", out)
