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

FOTO = [((225, 45, 45), 3060, 4080, "jpg"), ((45, 180, 60), 1200, 1920, "png"), ((50, 70, 225), 3060, 4080, "jpg"), ((235, 200, 40), 6120, 8160, "jpg"),
        ((205, 45, 205), 1080, 2400, "png"), ((35, 195, 205), 1200, 1920, "png"), ((240, 130, 35), 3060, 4080, "jpg")]

def foto(yol, renk, w, h):
    """Tek renk üstüne kumlu bir fotoğraf: düz renk, gerçek bir fotoğraftan kat kat çabuk açılır."""
    import numpy as np
    from PIL import Image
    r = np.random.default_rng(sum(renk))
    kum = r.normal(0, 11, (1024, 1024, 3)).astype(np.int16)
    a = np.tile(kum, (h // 1024 + 1, w // 1024 + 1, 1))[:h, :w]
    a += np.array(renk, np.int16)
    Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).save(yol, quality=92)

def galeri(d):
    """Galeriye konacak üç fotoğraf."""
    for i, renk in enumerate([(120, 60, 30), (90, 120, 150), (150, 150, 90)]):
        foto(f"{d}/galeri{i}.jpg", renk, 3060, 4080)

def fotolar(d, defter="Foto", liste=FOTO, yer=lambda i, w, h: [40 + i * 75, 100 + i * 100, 933 * w / h, 933]):
    """Bir sayfada üst üste yedi fotoğraf: her biri öncekinin sağ altına kayar, sol ve üst kenarı açıkta kalır."""
    sayfa, dosyalar = [], []
    for i, (renk, w, h, tur) in enumerate(liste):
        ad = "image-%03d.%s" % (i, tur)
        foto(f"{d}/{ad}", renk, w, h)
        dosyalar.append(ad)
        sayfa.append({"kind": "image", "asset": "assets/" + ad, "rect": yer(i, w, h), "src_w": w, "src_h": h})
    bos = lambda it: {"width": W, "height": H, "pdf_page": None, "items": it}
    m = {"format": "xnote", "version": 1, "dpi": DPI, "has_pdf": False, "bookmarks": [], "pages": [bos(sayfa)] + [bos([]) for _ in range(9)]}
    with zipfile.ZipFile(f"{d}/{defter}.efnotes", "w", zipfile.ZIP_STORED) as z:
        z.writestr("manifest.json", json.dumps(m, separators=(",", ":")))
        for ad in dosyalar:
            z.write(f"{d}/{ad}", "assets/" + ad)
            os.remove(f"{d}/{ad}")
    galeri(d)
    print(defter, os.path.getsize(f"{d}/{defter}.efnotes"), "bayt")

def main(d):
    os.makedirs(d, exist_ok=True)
    r = random.Random(7)
    defter(f"{d}/Buyuk500.efnotes", [yazi(r, 60) for _ in range(500)])
    defter(f"{d}/Yogun.efnotes", [yazi(r, 1500) for _ in range(12)])
    defter(f"{d}/Fosfor.efnotes", [yazi(r, 150) + [cizgi(r, 80 + (k % 7) * 160, 160 + k // 7 * 150, "highlighter", 24.0, (255, 214, 64, 255), 36, 3.6) for k in range(70)] for _ in range(12)])
    for i in range(6):
        defter(f"{d}/Kucuk{i}.efnotes", [yazi(r, 30 + 20 * i) for _ in range(20 + 30 * i)])

main(sys.argv[1])
if len(sys.argv) > 2 and sys.argv[2] == "foto":
    fotolar(sys.argv[1])
if len(sys.argv) > 2 and sys.argv[2] == "fotoagir":
    # Sayfayı kaplayan, neredeyse tam üst üste yedi fotoğraf: yakından bakınca hepsi birden tam boyda istenir.
    fotolar(sys.argv[1], "FotoAgir", [(renk, 6120 if i == 3 else 3060, 8160 if i == 3 else 4080, "jpg") for i, (renk, *_) in enumerate(FOTO)],
            lambda i, w, h: [30 + i * 30, 60 + i * 35, 1000, 1000 * h / w])
if len(sys.argv) > 2 and sys.argv[2] in ("resimsayfa", "onmadde"):
    galeri(sys.argv[1])
