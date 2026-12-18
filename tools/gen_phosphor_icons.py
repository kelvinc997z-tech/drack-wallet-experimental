#!/usr/bin/env python3
"""Regenerate PhosphorIcons.kt paths for one Phosphor weight.

Keeps the icon list and names already in PhosphorIcons.kt and swaps the path data
for the chosen weight, so a theme can change icon style with one command.

Usage:
  npm install @phosphor-icons/core@2          (in any scratch folder)
  python3 tools/gen_phosphor_icons.py --weight bold \
      --assets <scratch>/node_modules/@phosphor-icons/core/assets

Weights: thin, light, regular, bold, fill, duotone.
"""
import argparse
import pathlib
import re

KT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/java/com/example/moneymanager/PhosphorIcons.kt"
BLOCK = re.compile(r'(    val (\w+): ImageVector by lazy \{\n        ph\("([\w-]+)",\n)(.*?)(\)\n    \})', re.S)
PATH = re.compile(r'<path([^>]*)/>')
ATTR = re.compile(r'(\w[\w-]*)="([^"]*)"')
STYLE = {
    "thin": "thin: garis sangat tipis",
    "light": "light: garis tipis",
    "regular": "regular: garis tipis tunggal",
    "bold": "bold: garis tebal membulat, ramah dan jelas di ukuran kecil",
    "fill": "fill: bentuk padat",
    "duotone": "duotone: garis dengan isian tembus pandang",
}


def layers(svg: str):
    out = []
    for m in PATH.finditer(svg):
        attrs = dict(ATTR.findall(m.group(1)))
        alpha = float(attrs.get("opacity", "1"))
        out.append((attrs["d"], alpha))
    if not out:
        raise SystemExit("no <path> in svg")
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--weight", required=True, choices=sorted(STYLE))
    ap.add_argument("--assets", required=True)
    a = ap.parse_args()
    root = pathlib.Path(a.assets) / a.weight
    src = KT.read_text()
    missing = []

    def repl(m):
        name = m.group(3)
        f = root / (f"{name}.svg" if a.weight == "regular" else f"{name}-{a.weight}.svg")
        if not f.exists():
            missing.append(name)
            return m.group(0)
        body = ",\n".join(f'        "{d}" to {alpha}f' for d, alpha in layers(f.read_text()))
        return m.group(1) + body + m.group(5)

    out, n = BLOCK.subn(repl, src)
    out = re.sub(r' \* Gaya "[^"]*":.*\n', f' * Gaya "{a.weight}" ({STYLE[a.weight]}).\n', out, count=1)
    KT.write_text(out)
    print(f"{n} icons, weight={a.weight}, missing={missing}")


if __name__ == "__main__":
    main()
