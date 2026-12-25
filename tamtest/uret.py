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

# ---- yayın denetimi: çizgi kademeleri, on defter, PDF'ler ve bozuk dosyalar ----

def pdf_yaz(yol, sayfalar, resimler=None, sifre=None):
    """Kütüphanesiz PDF: her sayfa bir içerik akışı, istenirse bir JPEG zemin."""
    n = len(sayfalar)
    nes = [b"", b""]
    kids = []
    for i, icerik in enumerate(sayfalar):
        ic = icerik.encode("latin-1")
        res = b"/Font << /F1 3 0 R >>"
        if resimler:
            j, w, h = resimler[i]
            res += b" /XObject << /R %d 0 R >>" % (4 + len(nes) - 2)
            nes.append(b"<< /Type /XObject /Subtype /Image /Width %d /Height %d /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length %d >>\nstream\n" % (w, h, len(j)) + j + b"\nendstream")
            ic = b"q 595 0 0 842 0 0 cm /R Do Q\n" + ic
        nes.append(b"<< /Length %d >>\nstream\n" % len(ic) + ic + b"\nendstream")
        kids.append(4 + len(nes) - 2)
        nes.append(b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << " + res + b" >> /Contents %d 0 R >>" % (4 + len(nes) - 3))
    hep = [b"<< /Type /Catalog /Pages 2 0 R >>", b"<< /Type /Pages /Count %d /Kids [" % n + b" ".join(b"%d 0 R" % k for k in kids) + b"] >>", b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"] + nes[2:]
    with open(yol, "wb") as f:
        f.write(b"%PDF-1.5\n%\xe2\xe3\xcf\xd3\n")
        yer = []
        for i, x in enumerate(hep, 1):
            yer.append(f.tell())
            f.write(b"%d 0 obj\n" % i + x + b"\nendobj\n")
        s = f.tell()
        f.write(b"xref\n0 %d\n0000000000 65535 f \n" % (len(hep) + 1) + b"".join(b"%010d 00000 n \n" % y for y in yer))
        f.write(b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(hep) + 1, s))
    print(yol, n, "sayfa", os.path.getsize(yol), "bayt")

def metin(i, satir=34):
    return "BT /F1 15 Tf 50 780 Td 21 TL " + " ".join("(Sayfa %d satir %d: deneme metni, uzunca bir cumle burada durur.) Tj T*" % (i, k) for k in range(satir)) + " ET"

def denetim(d):
    import io
    import numpy as np
    from PIL import Image
    r = random.Random(11)
    for n in (500, 2000, 6000, 10000, 20000):
        defter(f"{d}/Cizgi{n}.efnotes", [yazi(r, 40), yazi(r, 40), yazi(r, n), yazi(r, 40), yazi(r, 40), yazi(r, 40)])
    for i in range(10):
        defter(f"{d}/On{i}.efnotes", [yazi(r, 120) for _ in range(30)])
    pdf_yaz(f"{d}/CokSayfa.pdf", [metin(i) for i in range(1, 1001)])
    g = np.random.default_rng(3)
    res = []
    for i in range(300):
        kum = g.normal(0, 16, (438, 310, 3)).repeat(4, 0).repeat(4, 1)
        a = np.clip(kum + np.array([205 + i % 40, 215, 225 - i % 50]), 0, 255).astype(np.uint8)
        b = io.BytesIO()
        Image.fromarray(a).save(b, "JPEG", quality=80)
        res.append((b.getvalue(), a.shape[1], a.shape[0]))
    pdf_yaz(f"{d}/BuyukBelge.pdf", [metin(i) for i in range(1, 301)], res)
    b = f"{d}/bozuk"
    os.makedirs(b, exist_ok=True)
    pdf_yaz(f"{b}/Kesik.pdf", [metin(i) for i in range(1, 9)])
    ham = open(f"{b}/Kesik.pdf", "rb").read()
    open(f"{b}/Kesik.pdf", "wb").write(ham[: len(ham) // 3])
    open(f"{b}/Bos.pdf", "wb").close()
    open(f"{b}/Yalanci.pdf", "w").write("Bu bir PDF degil.\n" * 50)
    from pypdf import PdfReader, PdfWriter
    w = PdfWriter()
    for p in PdfReader(io.BytesIO(ham)).pages:
        w.add_page(p)
    w.encrypt("parola", algorithm="RC4-128")
    w.write(f"{b}/Parolali.pdf")
    open(f"{b}/BosDefter.efnotes", "wb").close()
    k = open(f"{d}/Kucuk0.efnotes", "rb").read()
    open(f"{b}/KesikDefter.efnotes", "wb").write(k[: len(k) // 2])
    open(f"{b}/YalanciDefter.efnotes", "w").write("Bu bir defter degil.\n" * 50)
    m = json.loads(zipfile.ZipFile(f"{d}/Kucuk0.efnotes").read("manifest.json"))
    def paket(ad, metin_):
        with zipfile.ZipFile(f"{b}/{ad}.efnotes", "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("manifest.json", metin_)
    paket("BozukIcerik", json.dumps(m)[: 20000])
    paket("YeniSurum", json.dumps({**m, "version": 99, "gelecek": {"bilinmeyen": [1, 2, 3]}}))
    m["pages"][0]["items"].append({"kind": "image", "asset": "assets/image-000.png", "rect": [100, 500, 400, 300], "src_w": 400, "src_h": 300})
    paket("EksikResim", json.dumps(m))

if len(sys.argv) > 2 and sys.argv[2] in ("denetim", "yeniden"):
    denetim(sys.argv[1])
