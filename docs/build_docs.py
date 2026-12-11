"""Builds the documentation: Mermaid diagrams -> PNG, report.html / user-guide.html -> PDF.

Needs Google Chrome (headless) and Pillow. Run from anywhere:
    python3 docs/build_docs.py
"""
import html as html_lib
import json
import pathlib
import subprocess
import sys

from PIL import Image, ImageChops

DOCS = pathlib.Path(__file__).resolve().parent
DIAGRAMS = DOCS / "diagrams"
PNG = DIAGRAMS / "png"
BUILD = DOCS / "build"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
MERMAID = "https://cdn.jsdelivr.net/npm/mermaid@11.4.1/dist/mermaid.min.js"

PAGE = """<!doctype html><html><head><meta charset="utf-8">
<style>body{{margin:0;padding:24px;background:#fff;font-family:Helvetica,Arial,sans-serif}}</style>
<script src="{mermaid}"></script></head><body>
<pre class="mermaid">{code}</pre>
<script>mermaid.initialize({{startOnLoad:true, theme:'neutral', fontFamily:'Helvetica, Arial, sans-serif',
  flowchart:{{useMaxWidth:false}}, sequence:{{useMaxWidth:false}}, class:{{useMaxWidth:false}},
  er:{{useMaxWidth:false}}, state:{{useMaxWidth:false}}}});</script>
</body></html>"""


def chrome(*args):
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars",
                    "--virtual-time-budget=15000", *args], check=True, capture_output=True)


def trim(path):
    """Cuts the white margin around a screenshot, keeping a small border."""
    image = Image.open(path).convert("RGB")
    background = Image.new("RGB", image.size, (255, 255, 255))
    box = ImageChops.difference(image, background).getbbox()
    if box:
        pad = 20
        box = (max(box[0] - pad, 0), max(box[1] - pad, 0),
               min(box[2] + pad, image.width), min(box[3] + pad, image.height))
        image.crop(box).save(path)


def render_diagrams():
    PNG.mkdir(parents=True, exist_ok=True)
    BUILD.mkdir(exist_ok=True)
    for source in sorted(DIAGRAMS.glob("*.mmd")):
        html = BUILD / (source.stem + ".html")
        html.write_text(PAGE.format(mermaid=MERMAID, code=html_lib.escape(source.read_text())), encoding="utf-8")
        out = PNG / (source.stem + ".png")
        chrome("--window-size=2600,3000", "--force-device-scale-factor=2",
               f"--screenshot={out}", html.as_uri())
        trim(out)
        print("diagram", out.name, Image.open(out).size)


def filled(name):
    """The page with the names from team.json put in place of the [Member n] markers."""
    page = (DOCS / name).read_text(encoding="utf-8")
    for marker, value in json.loads((DOCS / "team.json").read_text(encoding="utf-8")).items():
        page = page.replace(marker, value)
    out = DOCS / f"_filled-{name}"
    out.write_text(page, encoding="utf-8")
    return out


def render_pdfs():
    for name, pdf in [("report.html", "Report.pdf"), ("user-guide.html", "UserGuide.pdf")]:
        page = filled(name)
        chrome("--no-pdf-header-footer", f"--print-to-pdf={DOCS / pdf}", page.as_uri())
        page.unlink()
        print("pdf", pdf)


if __name__ == "__main__":
    if "--pdf-only" not in sys.argv:
        render_diagrams()
    render_pdfs()
