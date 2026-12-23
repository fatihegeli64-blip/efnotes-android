#!/usr/bin/env python3
"""Büyük ve yoğun defter dosyaları üretir: uret.py KLASÖR"""
import json, math, os, random, sys, zipfile

W, H, DPI = 1240, 1754, 150

def cizgi(r, x, y, alet="pen", genis=3.0, renk=(30, 34, 46, 255), n=24, adim=2.4):
    f = r.random() * 6
    c = {"base_width": genis, "pressure_enabled": alet == "pen", "pressure_min_factor": 0.35, "direction_strength": 0.0, "rgba": list(renk)}
    if alet == "highlighter":
        c["highlighter_alpha"] = 90
    return {"kind": "stroke", "tool": alet, "config": c,
            "samples": [[round(x + i * adim, 2), round(y + 9 * math.sin(i * 0.7 + f), 2), 0.5] for i in range(n)]}

def yazi(r, adet):
    out = []
    for k in range(adet):
        satir, sutun = divmod(k, 18)
        out.append(cizgi(r, 70 + sutun * 62 + r.random() * 6, 150 + (satir * 44) % (H - 260) + r.random() * 5))
    return out

def defter(yol, sayfalar):
    m = {"format": "xnote", "version": 1, "dpi": DPI, "has_pdf": False, "bookmarks": [],
         "pages": [{"width": W, "height": H, "pdf_page": None, "items": it} for it in sayfalar]}
    with zipfile.ZipFile(yol, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("manifest.json", json.dumps(m, separators=(",", ":")))
    print(yol, len(sayfalar), "sayfa", sum(map(len, sayfalar)), "çizgi", os.path.getsize(yol), "bayt")

def main(d):
    os.makedirs(d, exist_ok=True)
    r = random.Random(7)
    defter(f"{d}/Buyuk500.efnotes", [yazi(r, 60) for _ in range(500)])
    defter(f"{d}/Yogun.efnotes", [yazi(r, 1500) for _ in range(12)])
    defter(f"{d}/Fosfor.efnotes", [yazi(r, 150) + [cizgi(r, 80 + (k % 7) * 160, 160 + k // 7 * 150, "highlighter", 24.0, (255, 214, 64, 255), 36, 3.6) for k in range(70)] for _ in range(12)])
    for i in range(6):
        defter(f"{d}/Kucuk{i}.efnotes", [yazi(r, 30 + 20 * i) for _ in range(20 + 30 * i)])

main(sys.argv[1])
