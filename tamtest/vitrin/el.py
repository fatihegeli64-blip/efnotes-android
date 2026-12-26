"""El yazısı: yazı tipinin harflerini inceltip kalem izine çevirir."""
import math, random
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from skimage.morphology import skeletonize
from scipy.ndimage import distance_transform_edt, gaussian_filter1d

EM = 220
_tip, _harf = {}, {}

def tip(yol):
    if yol not in _tip: _tip[yol] = ImageFont.truetype(yol, EM)
    return _tip[yol]

def izler(maske):
    """İnceltilmiş harfin pikselleri → kalemin gittiği yollar; dört yol ağzında en düz devam seçilir."""
    sk = skeletonize(maske); uz = distance_transform_edt(maske)
    p = set(zip(*np.nonzero(sk)))
    kom = lambda q: [(q[0] + a, q[1] + b) for a in (-1, 0, 1) for b in (-1, 0, 1) if (a or b) and (q[0] + a, q[1] + b) in p]
    kalan = set(p); yollar = []
    while kalan:
        uc = [q for q in kalan if sum(k in kalan for k in kom(q)) <= 1]
        q = min(uc or kalan, key=lambda t: t[1] * 1.0 + t[0] * .35)
        yol = [q]; kalan.discard(q)
        while True:
            a = [k for k in kom(yol[-1]) if k in kalan]
            if not a:
                # Bir pikselin öbür yanında devam ediyorsa atla: kesişmeler tek yolda kalır.
                y, x = yol[-1]; g = yol[max(0, len(yol) - 7)]; d = (y - g[0], x - g[1]); n = math.hypot(*d) or 1
                ada = [(y + i, x + j) for i in range(-4, 5) for j in range(-4, 5) if (y + i, x + j) in kalan and (i * d[0] + j * d[1]) / n > .75 * math.hypot(i, j)]
                if len(yol) < 7 or not ada: break
                a = [min(ada, key=lambda t: math.hypot(t[0] - y, t[1] - x))]
            g = yol[max(0, len(yol) - 7)]; d = (yol[-1][0] - g[0], yol[-1][1] - g[1])
            s = max(a, key=lambda k: ((k[0] - yol[-1][0]) * d[0] + (k[1] - yol[-1][1]) * d[1]) / math.hypot(k[0] - yol[-1][0], k[1] - yol[-1][1]))
            yol.append(s); kalan.discard(s)
        yollar.append(yol)
    son = []
    for y in yollar:
        a = np.array(y, float)
        if len(a) < 9:
            if len(yollar) == 1 or len(a) >= 1 and uz[y[0]] > 5 and not any(math.hypot(y[0][0] - t[0], y[0][1] - t[1]) < 14 for o in yollar if o is not y for t in o[::3]):
                son.append(np.array([[a[:, 1].mean(), a[:, 0].mean()], [a[:, 1].mean() + 3, a[:, 0].mean() + 2]]))
            continue
        b = np.stack([gaussian_filter1d(a[:, 1], 3.2, mode="nearest"), gaussian_filter1d(a[:, 0], 3.2, mode="nearest")], 1)
        son.append(b[np.unique(np.r_[0:len(b):6, len(b) - 1])])
    return sorted(son, key=lambda b: b[:, 0].min())

def harf(yol, c):
    if (yol, c) not in _harf:
        f = tip(yol); g = Image.new("L", (EM * 2, EM * 2), 0)
        ImageDraw.Draw(g).text((EM // 2, EM // 4), c, font=f, fill=255)
        m = np.array(g) > 110
        _harf[yol, c] = [b - [EM // 2, EM // 4] for b in izler(m)] if m.any() else []
    return _harf[yol, c]

def kalem(alet="pen", genis=3.0, renk="#22314f", **k):
    h = renk.lstrip("#"); c = {"base_width": genis, "pressure_enabled": alet not in ("highlighter",), "pressure_min_factor": {"pencil": .5, "calligraphy": .4, "taper": .9, "highlighter": 1.0}.get(alet, .35),
         "direction_strength": .6 if alet == "calligraphy" else 0.0, "rgba": [int(h[i:i + 2], 16) for i in (0, 2, 4)] + [255]}
    c.update(k)
    return alet, c

def cizgi(noktalar, k, basinc=None):
    n = len(noktalar)
    f = basinc or (lambda t: .45 + .3 * math.sin(math.pi * min(1, .12 + t)))
    return {"kind": "stroke", "tool": k[0], "config": dict(k[1]), "samples": [[round(float(x), 2), round(float(y), 2), round(f(i / max(1, n - 1)), 3)] for i, (x, y) in enumerate(noktalar)]}

def yaz(yol, metin, x, y, boy, k, r=random.Random(5), ara=0.0, egim=0.0, oynak=1.0):
    """[metin]i sol üstü [x],[y] olacak biçimde, [boy] boyunda yazar; genişliğiyle birlikte döner."""
    f = tip(yol); o = boy / EM; out = []; px = 0.0
    for i, c in enumerate(metin):
        dy, dq, ds = r.gauss(0, .012) * EM * oynak, r.gauss(0, .018) * oynak, 1 + r.gauss(0, .018) * oynak
        for b in harf(yol, c):
            q = b * ds; q = np.stack([q[:, 0] + q[:, 1] * dq, q[:, 1] + dy], 1) + [px, 0]
            q = np.stack([x + q[:, 0] * o, y + q[:, 1] * o + q[:, 0] * o * egim], 1)
            out.append(cizgi(q, k))
        ikili = f.getlength(metin[i:i + 2]) - f.getlength(metin[i + 1:i + 2]) if i + 1 < len(metin) else f.getlength(c)
        px += ikili + ara * EM + r.gauss(0, .008) * EM * oynak
    return out, px * o
