# Generates simple illustrated sample avatars (fictional, no real faces).
import random, os, sys
out = sys.argv[1]
skins = ["#f1c7a5", "#e0ac83", "#c98e62", "#a86f47", "#8a5636", "#f6d5b8"]
hairs = ["#2b1d16", "#3a2a20", "#1c1c1c", "#5a3b26", "#4a3328"]
bgs = ["#eaf0fb", "#f1ebf8", "#fff0f5", "#eaf8fd", "#fff8df", "#f5eaf0"]
shirts = {"students": ["#2856a3", "#762d45", "#7953a6"], "staff": ["#263449", "#27845b", "#762d45", "#2856a3"]}
def svg(kind, female, i):
    r = random.Random(f"{kind}{female}{i}")
    skin, hair, bg = r.choice(skins), r.choice(hairs), r.choice(bgs)
    shirt = r.choice(shirts[kind])
    long_hair = female and r.random() < 0.85
    parts = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120" role="img" aria-label="Sample illustration">',
             f'<rect width="120" height="120" fill="{bg}"/>']
    if long_hair:
        parts.append(f'<path d="M30 58 Q28 22 60 20 Q92 22 90 58 L92 96 L28 96 Z" fill="{hair}"/>')
    parts.append(f'<path d="M22 120 Q24 88 60 86 Q96 88 98 120 Z" fill="{shirt}"/>')
    parts.append(f'<rect x="51" y="72" width="18" height="18" rx="6" fill="{skin}"/>')
    parts.append(f'<ellipse cx="60" cy="55" rx="23" ry="26" fill="{skin}"/>')
    if not long_hair:
        style = r.randint(0, 2)
        if style == 0: parts.append(f'<path d="M36 52 Q34 26 60 26 Q86 26 84 52 Q78 36 60 36 Q42 36 36 52 Z" fill="{hair}"/>')
        elif style == 1: parts.append(f'<path d="M36 50 Q36 24 62 25 Q86 27 84 48 L80 40 Q64 30 44 40 Z" fill="{hair}"/>')
        else: parts.append(f'<path d="M37 47 Q40 27 60 27 Q80 27 83 47 Q60 33 37 47 Z" fill="{hair}"/>')
    else:
        parts.append(f'<path d="M36 52 Q38 28 60 28 Q82 28 84 52 Q72 38 60 38 Q46 40 36 52 Z" fill="{hair}"/>')
    parts.append('<circle cx="51" cy="57" r="2.6" fill="#263449"/><circle cx="69" cy="57" r="2.6" fill="#263449"/>')
    parts.append('<path d="M52 68 Q60 74 68 68" stroke="#263449" stroke-width="2.2" fill="none" stroke-linecap="round"/>')
    if r.random() < 0.25 and kind == "staff": parts.append('<rect x="44" y="52" width="14" height="10" rx="3" fill="none" stroke="#263449" stroke-width="1.6"/><rect x="62" y="52" width="14" height="10" rx="3" fill="none" stroke="#263449" stroke-width="1.6"/><path d="M58 56 L62 56" stroke="#263449" stroke-width="1.6"/>')
    parts.append('<rect x="0" y="104" width="120" height="16" fill="#263449" fill-opacity=".72"/><text x="60" y="115.5" font-family="Arial" font-size="9" font-weight="700" fill="#fff" text-anchor="middle" letter-spacing="1.5">SAMPLE</text>')
    parts.append('</svg>')
    return "".join(parts)
for kind, sets in (("students", (("g", True, 12), ("b", False, 12))), ("staff", (("f", True, 8), ("m", False, 8)))):
    os.makedirs(f"{out}/{kind}", exist_ok=True)
    for prefix, female, n in sets:
        for i in range(1, n + 1):
            open(f"{out}/{kind}/{prefix}{i:02d}.svg", "w").write(svg(kind, female, i))
