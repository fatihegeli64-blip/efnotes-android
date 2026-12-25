#!/usr/bin/env python3
"""Writes the licences the app shows that are put together from the vendored sources: run again after those change."""
import glob, os, shutil

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CPP, OUT = os.path.join(ROOT, "app/src/main/cpp"), os.path.join(ROOT, "app/src/main/assets/licenses")
RULE = "-" * 40


def join(out, parts):
    with open(os.path.join(OUT, out), "w", encoding="utf-8") as f:
        f.write("\n\n".join("%s\n%s\n\n%s" % (name, RULE, open(p, encoding="utf-8", errors="replace").read().strip()) for name, p in parts) + "\n")


shutil.copy(os.path.join(ROOT, "LICENSE"), os.path.join(OUT, "xnotes.txt"))
shutil.copy(os.path.join(CPP, "pdfium/third_party/abseil-cpp/LICENSE"), os.path.join(OUT, "apache-2.0.txt"))
join("tree-sitter.txt", [("tree-sitter", os.path.join(CPP, "tree-sitter/LICENSE")), ("tree-sitter: Unicode", os.path.join(CPP, "tree-sitter/lib/src/unicode/LICENSE"))]
     + [("tree-sitter-" + os.path.basename(os.path.dirname(p)), p) for p in sorted(glob.glob(os.path.join(CPP, "grammars/*/LICENSE")))])
T = os.path.join(CPP, "pdfium/third_party")
join("pdfium.txt", [("PDFium", os.path.join(CPP, "pdfium/LICENSE"))] + [(n, os.path.join(T, p)) for n, p in (
    ("Abseil", "abseil-cpp/LICENSE"), ("Anti-Grain Geometry", "agg23/copying"), ("cpu_features", "cpu_features/src/LICENSE"),
    ("Dragonbox", "dragonbox/src/LICENSE-Boost"), ("fast_float", "fast_float/src/LICENSE-MIT"), ("FreeType", "freetype/src/docs/FTL.TXT"),
    ("HarfBuzz", "harfbuzz/src/COPYING"), ("ICU", "icu/LICENSE"), ("Little CMS", "lcms/LICENSE"), ("libjpeg-turbo", "libjpeg_turbo/LICENSE.md"),
    ("OpenJPEG", "libopenjpeg/LICENSE"), ("zlib", "zlib/LICENSE"))])
