"""Durak durak çekilmiş kapak ve yaprak ekranlarından README'nin hareketli resmini kurar: canli.py EKRANLAR ÇIKTI.webp"""
import glob, os, sys
from PIL import Image
GIR, CIK = sys.argv[1:3]; EN = 820; KESIT = (0, 575, 1200, 1465)
def al(ad):
    i = Image.open(ad).convert("RGB").crop(KESIT); return i.resize((EN, round(EN * i.height / i.width)), Image.LANCZOS)
def dizi(on): return sorted(f for f in glob.glob(f"{GIR}/tam-{on}-[0-9][0-9].jpg"))
def tek(ad): return [f"{GIR}/tam-{ad}.jpg"] if os.path.exists(f"{GIR}/tam-{ad}.jpg") else []
k = [(f, 900) for f in tek("kapak")] + [(f, 85) for f in dizi("kapak")] + [(f, 1100) for f in tek("yazim-keten")] + [(f, 70) for f in dizi("yaprak")] + [(f, 1500) for f in tek("yaprak-son")]
kare = [al(f) for f, _ in k]
kare[0].save(CIK, save_all=True, append_images=kare[1:], duration=[s for _, s in k], loop=0, quality=72, method=6, minimize_size=True)
print(len(kare), "kare", os.path.getsize(CIK) // 1024, "KB")
