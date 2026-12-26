"""Kurulan PNG'leri README'nin kullandığı küçük WebP'lere çevirir: yerlestir.py PNG_KLASÖRÜ docs/resimler"""
import glob, os, sys
from PIL import Image
GIR, CIK = sys.argv[1:3]
for f in sorted(glob.glob(GIR + "/[!_]*.png")):
    i = Image.open(f); en = min(i.width, 2000)
    i = i.resize((en, round(en * i.height / i.width)), Image.LANCZOS)
    h = f"{CIK}/{os.path.basename(f)[:-4]}.webp"; i.save(h, quality=86, method=6, exact=False); print(os.path.basename(h), i.size, os.path.getsize(h) // 1024, "KB")
