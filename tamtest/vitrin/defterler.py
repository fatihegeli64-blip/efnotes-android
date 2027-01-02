#!/usr/bin/env python3
"""README resimlerinin örnek defterleri: defterler.py KLASÖR
Yazılar uygulamanın kendi el yazısı tipinden kalem izine çevrilir, kapaklar uygulamanın hazır kapaklarıdır, stickerlar ve
çizimler bu klasördendir; hiçbiri bir kullanıcının defterinden değildir."""
import hashlib, json, math, os, random, shutil, sys, zipfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from el import cizgi, kalem, yaz
from PIL import Image, ImageDraw

BURA = os.path.dirname(os.path.abspath(__file__))
VARLIK = os.path.join(BURA, "../../app/src/main/assets")
YAZI = VARLIK + "/fonts/caveat/regular.ttf"
SUS = VARLIK + "/fonts/dancing-script/regular.ttf"
W, H = 1240, 1754
MUREKKEP, MAVI, YESIL, KIRMIZI, TURUNCU, MOR, GRI = "#26324a", "#2f62b5", "#2f7d4f", "#c8434f", "#d97a2b", "#7a55b8", "#6b7280"
KAPAK = {"almond-blossom": .24, "book-cloth": .3, "bubble-net": .18, "cosmic-cliffs": .2, "earthrise": .9, "floe": .2, "kanagawa": .2, "pine-forest": .2, "saint-tropez": .18, "strawberry-thief": .28}


class Sayfa:
    def __init__(self, stil=None):
        self.stil = stil or {"pattern": "dots", "page_color": [254, 252, 246, 255], "pattern_color": [205, 200, 188, 255], "spacing": 42.0}
        self.oge, self.r = [], random.Random(11)

    def yaz(self, metin, x, y, boy=74, renk=MUREKKEP, alet="pen", genis=None, yol=YAZI, **k):
        s, g = yaz(yol, metin, x, y, boy, kalem(alet, genis or (4.2 if boy < 100 else 6.0), renk), self.r, **k)
        self.oge += s
        return g

    def orta(self, metin, cx, y, boy, renk=MUREKKEP, **k):
        g = yaz(k.get("yol", YAZI), metin, 0, 0, boy, kalem(), random.Random(1))[1]
        self.yaz(metin, cx - g / 2, y, boy, renk, **k)

    def formul(self, metin, x, y, boy=84, renk=MUREKKEP):
        """Alt simge "_" ile yazılır."""
        i = 0
        while i < len(metin):
            alt = metin[i] == "_"; i += alt
            j = i + 1 if alt else next((k for k in range(i, len(metin)) if metin[k] == "_"), len(metin))
            x += self.yaz(metin[i:j], x, y + (boy * .42 if alt else 0), boy * (.62 if alt else 1), renk); i = j
        return x

    def yol(self, n, renk=MUREKKEP, genis=3.4, alet="pen", basinc=None, **k):
        self.oge.append(cizgi(n, kalem(alet, genis, renk, **k), basinc)); return self

    def egri(self, *p, **k):
        """Noktalardan yumuşak geçen çizgi."""
        q = [p[0]] + list(p) + [p[-1]]; o = []
        for a, b, c, d in zip(q, q[1:], q[2:], q[3:]):
            for i in range(10):
                t = i / 10
                o.append(tuple(.5 * (2 * b[v] + (c[v] - a[v]) * t + (2 * a[v] - 5 * b[v] + 4 * c[v] - d[v]) * t * t + (3 * b[v] - a[v] - 3 * c[v] + d[v]) * t ** 3) for v in (0, 1)))
        return self.yol(o + [p[-1]], **k)

    def fosfor(self, x, y, en, renk="#ffe066", genis=34):
        return self.yol([(x + en * i / 14, y + 3 * math.sin(i * .9)) for i in range(15)], renk, genis, "highlighter", highlighter_alpha=.55)

    def ok(self, x1, y1, x2, y2, renk=GRI, genis=3.0, kavis=.16):
        dx, dy = x2 - x1, y2 - y1; mx, my = (x1 + x2) / 2 - dy * kavis, (y1 + y2) / 2 + dx * kavis
        self.egri((x1, y1), (mx, my), (x2, y2), renk=renk, genis=genis)
        a = math.atan2(y2 - my, x2 - mx)
        return self.yol([(x2 - 24 * math.cos(a - .5), y2 - 24 * math.sin(a - .5)), (x2, y2), (x2 - 24 * math.cos(a + .5), y2 - 24 * math.sin(a + .5))], renk, genis)

    def boya(self, cevre, renk, genis=30, aci=-.6, alfa=.5):
        """[cevre]nin içini yan yana fosforlu çizgilerle boyar."""
        c, q = math.cos(aci), math.sin(aci)
        d = [(x * c + y * q, -x * q + y * c) for x, y in cevre]
        v = min(b for _, b in d) + genis * .55
        while v < max(b for _, b in d):
            k = sorted(a[0] + (b[0] - a[0]) * (v - a[1]) / (b[1] - a[1]) for a, b in zip(d, d[1:] + d[:1]) if (a[1] - v) * (b[1] - v) < 0)
            for a, b in zip(k[::2], k[1::2]):
                a, b = a + genis * .42, b - genis * .42
                if b - a > 6: self.yol([((a + (b - a) * t / 6) * c - v * q, (a + (b - a) * t / 6) * q + v * c) for t in range(7)], renk, genis, "highlighter", highlighter_alpha=alfa)
            v += genis * .97
        return self

    def resim(self, dosya, x, y, en, aci=0.0):
        b, h = Image.open(os.path.join(BURA, dosya)).size
        self.oge.append({"kind": "image", "asset": dosya, "rect": [x, y, en, round(en * h / b, 1)], "src_w": b, "src_h": h, **({"angle": math.radians(aci)} if aci else {})}); return self

    def bant(self, x1, y1, x2, y2, renk="#f7b8c8", desen="stripes", en=62):
        h = renk.lstrip("#")
        self.oge.append({"kind": "tape", "mode": "straight", "points": [[x1, y1], [x2, y2]], "width": en, "rgba": [int(h[i:i + 2], 16) for i in (0, 2, 4)] + [255], "pattern": desen}); return self

    def maddeler(self, l, x, y, ara=96, boy=72, renk=KIRMIZI, tik=0):
        for i, m in enumerate(l):
            self.yol([(x + 8 * math.cos(t), y + ara * i + boy * .62 + 8 * math.sin(t)) for t in (0, 1.6, 3.1, 4.7, 6.2)], renk, 8)
            self.yaz(m, x + 40, y + ara * i, boy)

    def liste(self, l, x, y, ara=92, boy=70, tik=0, renk=MUREKKEP):
        for i, m in enumerate(l):
            u, k = y + ara * i + boy * .3, 40
            self.yol([(x, u), (x + k, u + 1), (x + k - 1, u + k), (x + 1, u + k + 1), (x, u)], GRI, 3)
            if i < tik: self.egri((x + 6, u + 20), (x + 17, u + 34), (x + 46, u - 8), renk=YESIL, genis=5)
            self.yaz(m, x + 66, y + ara * i, boy, renk)


def kapak(ad, baslik, renk=MUREKKEP, renkler=None):
    veri = open(f"{VARLIK}/templates/examples/cover-{ad}.xtemplate", "rb").read()
    stil = {"template": hashlib.sha256(veri).digest()[:8].hex()}
    if renkler: stil["colors"] = {k: [int(v[i:i + 2], 16) for i in (1, 3, 5)] + [255] for k, v in renkler.items()}
    s = Sayfa(stil); s.kapak = True
    s.orta(baslik, W / 2, H * KAPAK[ad] - 92, 150, renk, genis=6.0)
    return s


BOS = {"pattern": "lines", "page_color": [254, 252, 246, 255], "pattern_color": [214, 210, 200, 255], "spacing": 60.0}


def sablon(ad, renk=None):
    t = open(f"{VARLIK}/templates/examples/{ad}.xtemplate", "rb").read()
    return {"template": hashlib.sha256(t).digest()[:8].hex()}


def defter(d, ad, sayfalar, bos=30, isaret=()):
    adlar, sayfa = {}, []
    for s in sayfalar + [Sayfa(BOS) for _ in range(bos)]:
        it = []
        for o in s.oge:
            if o["kind"] == "image":
                k = o["asset"]; adlar.setdefault(k, "image-%03d.png" % len(adlar)); o = {**o, "asset": "assets/" + adlar[k]}
            it.append(o)
        p = {"width": W, "height": H, "pdf_page": None, "items": it, "style": s.stil}
        if getattr(s, "kapak", False): p.update(cover=True, margins={"left": 0, "top": 0, "right": 0, "bottom": 0})
        sayfa.append(p)
    m = {"format": "xnote", "version": 1, "writer": 67, "dpi": 150, "has_pdf": False,
         "bookmarks": [{"page": p, "label": l, "level": v} for p, l, v in isaret], "pages": sayfa}
    with zipfile.ZipFile(f"{d}/{ad}.efnotes", "w", zipfile.ZIP_DEFLATED) as z:
        for k, a in adlar.items(): z.write(os.path.join(BURA, k), "assets/" + a, zipfile.ZIP_STORED)
        z.writestr("manifest.json", json.dumps(m, separators=(",", ":"), ensure_ascii=False))
    print(ad, len(sayfa), "sayfa", sum(len(p["items"]) for p in sayfa), "öge", os.path.getsize(f"{d}/{ad}.efnotes") // 1024, "KB")


# ---- Botanik ----

def yaprak(s, ax, ay, bx, by, en, dolu="#9fd48a"):
    """Sapı (ax, ay)'de, ucu (bx, by)'de bir yaprak: boya, kenar, damarlar."""
    dx, dy = bx - ax, by - ay; u = math.hypot(dx, dy); ex, ey = dx / u, dy / u; nx, ny = -ey, ex
    aci = math.atan2(dy, dx) - .75
    g = lambda t: en * math.sin(math.pi * t ** .82) ** .9
    orta = lambda t: (ax + dx * t + nx * 26 * math.sin(math.pi * t), ay + dy * t + ny * 26 * math.sin(math.pi * t))
    kenar = lambda t, y: tuple(orta(t)[i] + (nx, ny)[i] * g(t) * y for i in (0, 1))
    tt = [i / 40 for i in range(41)]
    sol, sag = [kenar(t, 1) for t in tt], [kenar(t, -1) for t in tt]
    s.boya(sol + sag[::-1], dolu, 20, aci, .5)
    s.boya([orta(t) for t in tt] + sag[::-1], "#7cc06f", 20, aci, .42)
    for k in (sol, sag): s.yol(k, "#2f7d4f", 5.5, "pencil")
    s.yol([(ax - ex * 120 + nx * 24, ay - ey * 120 + ny * 24), (ax - ex * 60 + nx * 8, ay - ey * 60 + ny * 8)] + [orta(t) for t in tt], "#2f7d4f", 6.5, "pencil")
    for t in (.14, .27, .4, .53, .66, .78):
        for y in (1, -1):
            a, b = orta(t), kenar(min(.97, t + .13), y * .9); m = kenar(t + .05, y * .42)
            s.egri(a, m, b, renk="#3f8f5d", genis=3.4, alet="pencil")
    return orta, kenar


def botanik1():
    s = Sayfa()
    s.fosfor(112, 226, 690, "#ffe27a", 40); s.yaz("Yaprağın yapısı", 108, 92, 150, "#24523a", genis=7.5)
    o, k = yaprak(s, 330, 1130, 800, 470, 218)
    for (x, y), m, (mx, my), (tx, ty) in ((o(.62), "orta damar", (915, 640), (905, 560)), (k(.55, -.5), "yan damar", (250, 610), (100, 520)), (k(.36, .62), "yaprak ayası", (850, 985), (868, 940)), ((296, 1190), "sap", (195, 1235), (112, 1190))):
        s.ok(mx, my, x, y, GRI, 3.2, .12); s.yaz(m, tx, ty, 74, MAVI)
    s.resim("sticker/Doğa/s-1-001.png", 930, 90, 220, 8)
    s.maddeler(["Işığı üst yüzünden alır.", "Alt yüzünde gözenekler var.", "Damarlar su taşır."], 118, 1370)
    s.resim("not/sari-kivrik.png", 812, 1270, 372, 3)
    s.yaz("Unutma!", 872, 1322, 88, KIRMIZI, egim=.05); s.yaz("stoma =", 872, 1424, 78, egim=.05); s.yaz("gözenek", 880, 1500, 78, egim=.05)
    return s


def botanik2():
    s = Sayfa()
    s.fosfor(112, 226, 520, "#ffb8c9", 40); s.yaz("Fotosentez", 108, 92, 150, "#24523a", genis=7.5)
    x, y, e, b = 100, 330, 1040, 152
    s.yol([(x, y), (x + e, y - 4), (x + e + 2, y + b), (x + 3, y + b + 3), (x, y)], YESIL, 4.6)
    q = s.formul("6CO_2 + 6H_2O", 132, 352, 88); s.ok(q + 22, 414, q + 112, 414, TURUNCU, 5, 0); s.formul("C_6H_1_2O_6 + 6O_2", q + 138, 352, 88)
    # Saksıdaki bitki, ışık, su ve gazlar.
    s.resim("sticker/Doğa/s-1-000.png", 440, 640, 380); s.resim("sticker/Doğa/s-1-001.png", 130, 560, 190, -10); s.resim("sticker/Doğa/s-1-002.png", 900, 560, 230, 4)
    s.ok(330, 700, 470, 760, TURUNCU, 5); s.yaz("ışık", 330, 610, 82, TURUNCU)
    s.ok(905, 770, 800, 810, MAVI, 5, -.2); s.yaz("CO₂".replace("₂", ""), 900, 780, 82, MAVI); s.yaz("2", 990, 818, 50, MAVI)
    s.ok(240, 1040, 450, 985, "#3b8fc4", 5, -.18); s.yaz("su", 160, 1010, 82, "#3b8fc4")
    s.ok(815, 985, 985, 1035, YESIL, 5, -.18); s.yaz("O", 1005, 1005, 82, YESIL); s.yaz("2", 1048, 1043, 50, YESIL)
    s.yaz("Hangi rengi yansıtır?", 112, 1176, 80); s.yaz("yeşil", 740, 1172, 86, YESIL)
    s.bant(764, 1236, 1000, 1236, en=100)
    s.resim("not/pembe-bantli.png", 712, 1286, 450, -3)
    for i, m in enumerate(("özet çıkar", "deneyi çiz", "soru çöz", "tekrar et")): s.yaz(m, 712 + 450 * .315 + i * 2, 1286 + 450 * (.302 + .1205 * i) - 42, 62, egim=-.05)
    s.maddeler(["Kloroplastta olur.", "Gündüz gerçekleşir.", "Besin ve oksijen verir."], 118, 1370, renk=YESIL)
    return s


def cicek(s, cx, cy, r, renk="#f59ab5", kenar="#c84f76", n=6):
    for i in range(n):
        a = 2 * math.pi * i / n - math.pi / 2; p = []
        for t in range(25):
            u = t / 24; v = math.sin(math.pi * u); q = r * (.24 + .76 * (1 - abs(2 * u - 1) ** 2.2)); f = (u - .5) * 1.02
            p.append((cx + q * math.cos(a + f), cy + q * math.sin(a + f)))
        s.boya(p, renk, 18, a, .5); s.yol(p, kenar, 4.6, "pencil")
        s.egri((cx + r * .3 * math.cos(a), cy + r * .3 * math.sin(a)), (cx + r * .55 * math.cos(a + .04), cy + r * .55 * math.sin(a + .04)), (cx + r * .78 * math.cos(a), cy + r * .78 * math.sin(a)), renk=kenar, genis=3, alet="pencil")
    p = [(cx + r * .2 * math.cos(t / 3), cy + r * .2 * math.sin(t / 3)) for t in range(20)]
    s.boya(p, "#ffd25e", 14, 0, .8); s.yol(p, TURUNCU, 4.4, "pencil")
    for t in range(9): s.yol([(cx + r * .11 * math.cos(t * 2.4), cy + r * .11 * math.sin(t * 2.4)), (cx + r * .11 * math.cos(t * 2.4) + 3, cy + r * .11 * math.sin(t * 2.4) + 3)], "#b9741d", 6)


def botanik3():
    s = Sayfa()
    s.fosfor(112, 226, 720, "#c9e7ff", 40); s.yaz("Çiçeğin bölümleri", 108, 92, 142, "#24523a", genis=7.5)
    s.egri((610, 900), (640, 1080), (600, 1330), renk="#3f8f5d", genis=10, alet="pencil")
    yaprak(s, 618, 1240, 900, 1090, 74)
    cicek(s, 610, 680, 330)
    for x, y, m, tx, ty in ((840, 470, "taç yaprak", 900, 330), (640, 660, "dişi organ", 960, 700), (570, 640, "erkek organ", 80, 330), (610, 1010, "çiçek sapı", 150, 1060)):
        s.yaz(m, tx, ty, 74, MAVI); s.ok(tx + (0 if tx > 600 else 290), ty + 60, x, y, GRI, 3.2, .1 if tx > 600 else -.1)
    s.maddeler(["Renk ve koku böcekleri çağırır.", "Tohum, dişi organda oluşur."], 118, 1430, renk=MOR)
    s.resim("sticker/Doğa/s-1-003.png", 960, 1380, 200, 12)
    return s


def botanik4():
    s = Sayfa({"pattern": "grid", "page_color": [254, 252, 246, 255], "pattern_color": [218, 226, 214, 255], "spacing": 44.0})
    s.fosfor(112, 226, 560, "#ffd9a8", 40); s.yaz("Bahçe planı", 108, 92, 142, "#24523a", genis=7.5)
    for x, y, e, b, renk, ad in ((130, 340, 440, 380, "#c6e6b5", "marul"), (640, 340, 470, 380, "#ffc9b8", "mantar"), (130, 790, 440, 380, "#ffe6a0", "ayçiçeği"), (640, 790, 470, 380, "#d9cdf5", "lavanta")):
        p = [(x, y), (x + e, y + 3), (x + e - 2, y + b), (x + 3, y + b - 2)]
        s.boya(p, renk, 26, 0, .55); s.yol(p + p[:1], MUREKKEP, 4, "pencil"); s.yaz(ad, x + 34, y + 24, 86)
    s.resim("sticker/Doğa/s-1-000.png", 380, 480, 180); s.resim("sticker/Doğa/s-1-005.png", 900, 500, 180, -6); s.resim("sticker/Doğa/s-1-001.png", 370, 950, 180); s.resim("sticker/Doğa/s-1-003.png", 900, 950, 180)
    s.liste(["toprağı havalandır", "tohumları ek", "akşam sula"], 140, 1280, tik=2)
    s.resim("not/yesil-atas.png", 790, 1250, 380, 4)
    s.yaz("tohum", 850, 1330, 80); s.yaz("12 paket", 850, 1410, 80); s.yaz("Mart sonu", 846, 1490, 68, KIRMIZI)
    return s


# ---- Gezi ----

def gezi1():
    s = Sayfa({"pattern": "none", "page_color": [255, 250, 240, 255]})
    s.yaz("Kapadokya", 108, 80, 170, "#b0503c", yol=SUS, genis=9, alet="calligraphy")
    s.resim("sticker/Gezi/s-1-000.png", 160, 350, 330, -6); s.resim("sticker/Gezi/s-1-000.png", 700, 300, 230, 7); s.resim("sticker/Gezi/s-1-000.png", 960, 540, 160, -4)
    for i, (x, b, e) in enumerate(((60, 1000, 200), (240, 900, 220), (440, 1020, 200), (620, 880, 240), (840, 990, 210), (1000, 920, 220))):
        p = [(x, 1150), (x + e * .22, b + 110), (x + e * .36, b + 20), (x + e * .5, b), (x + e * .64, b + 24), (x + e * .8, b + 120), (x + e, 1150)]
        s.boya(p, ("#f3cfa4", "#eebc8a")[i % 2], 20, 1.3, .6); s.egri(*p, renk="#8a5a34", genis=5, alet="pencil")
        s.egri((x + e * .3, b + 90), (x + e * .5, b + 104), (x + e * .72, b + 92), renk="#a8764c", genis=3.4, alet="pencil")
    s.egri((40, 1152), (400, 1160), (800, 1150), (1200, 1158), renk="#8a5a34", genis=5, alet="pencil")
    s.yaz("Güneş doğarken elli balon saydık!", 118, 1215, 84, "#7a3f2c")
    s.maddeler(["Göreme Açık Hava Müzesi", "Uçhisar Kalesi", "Güvercinlik Vadisi"], 122, 1360, renk=TURUNCU)
    s.resim("sticker/Gezi/s-1-001.png", 890, 1390, 250, 8)
    return s


def gezi2():
    s = Sayfa({"pattern": "none", "page_color": [255, 250, 240, 255]})
    s.yaz("Rota", 108, 80, 170, "#b0503c", yol=SUS, genis=9, alet="calligraphy")
    n = [(210, 420), (560, 560), (930, 430), (1010, 800), (620, 900), (250, 1060)]
    q = [(210, 420), (380, 540), (560, 560), (760, 470), (930, 430), (1060, 600), (1010, 800), (820, 900), (620, 900), (420, 940), (250, 1060)]
    s.egri(*q, renk="#b0503c", genis=6, alet="dashed", dash_length=22, dash_gap=16)
    for i, ((x, y), ad) in enumerate(zip(n, ("Göreme", "Avanos", "Ürgüp", "Mustafapaşa", "Derinkuyu", "Ihlara"))):
        p = [(x + 27 * math.cos(t / 3), y + 27 * math.sin(t / 3)) for t in range(20)]
        s.boya(p, "#f28b6d", 12, 0, .9); s.yol(p, "#8a3a26", 4.4); s.orta(ad, min(x, 1010), y + 34, 74)
    s.resim("sticker/Gezi/s-1-002.png", 700, 580, 220, -4)
    s.resim("not/mavi-raptiye.png", 760, 1180, 420, 4)
    s.yaz("Bilet", 830, 1262, 84, MAVI, egim=.07); s.yaz("Cuma 09.40", 826, 1346, 74, egim=.07); s.yaz("Cam kenarı", 822, 1424, 74, egim=.07)
    s.liste(["harita", "yürüyüş ayakkabısı", "su matarası", "şapka"], 130, 1230, tik=3)
    return s


def gezi3():
    s = Sayfa({"pattern": "none", "page_color": [255, 250, 240, 255]})
    s.yaz("Tatlar", 108, 80, 170, "#b0503c", yol=SUS, genis=9, alet="calligraphy")
    s.maddeler(["testi kebabı", "gözleme", "kayısı tatlısı", "çömlekte kuru fasulye"], 122, 350, renk=TURUNCU, ara=110, boy=84)
    s.resim("sticker/Kafe/s-1-000.png", 760, 860, 330, 5); s.resim("sticker/Kafe/s-1-002.png", 200, 900, 330, -5)
    return s


def gezi4():
    s = Sayfa({"pattern": "none", "page_color": [255, 250, 240, 255]})
    s.yaz("Kahve molası", 108, 80, 170, "#b0503c", yol=SUS, genis=9, alet="calligraphy")
    s.yaz("Avanos, nehir kenarı", 122, 320, 84)
    s.maddeler(["yanında lokum", "manzarası bedava", "bir daha gelinir"], 122, 1330, renk=TURUNCU, ara=110, boy=84)
    s.resim("sticker/Doğa/s-1-003.png", 900, 1380, 200, 8)
    return s


# ---- Tarifler ----

def tarif1():
    s = Sayfa({"pattern": "lines", "page_color": [255, 253, 247, 255], "pattern_color": [240, 214, 214, 255], "spacing": 88.0})
    s.yaz("Limonlu kek", 108, 80, 160, "#a8434f", yol=SUS, genis=9, alet="calligraphy")
    s.maddeler(["3 yumurta", "1 bardak şeker", "2 limonun kabuğu", "2,5 bardak un"], 120, 352, ara=88)
    s.resim("sticker/Kafe/s-1-002.png", 800, 330, 330, 6); s.resim("sticker/Kafe/s-1-001.png", 880, 1350, 250, -8)
    for i, m in enumerate(("Şekeri ve yumurtayı çırp.", "Unu eleyerek ekle.", "170 derecede 35 dakika pişir.")): s.yaz(f"{i + 1}. {m}", 116, 880 + i * 88, 76)
    return s


# ---- Yapışkan notlar ----

PANO = {"pattern": "dots", "page_color": [253, 251, 246, 255]}

def pano1():
    s = Sayfa(PANO)
    s.yaz("Bu hafta", 100, 80, 160, "#24523a", genis=7.5)
    s.resim("not/sari-raptiye.png", 80, 330, 520, -3); 
    for i, m in enumerate(("ödevi bitir", "kargoya git", "yürüyüş", "anneyi ara")): s.yaz(m, 214 + i * 3, 436 + i * 63, 70, egim=-.05)
    s.resim("not/pembe-bantli.png", 640, 370, 520, 3)
    for i, m in enumerate(("süt, yumurta", "domates", "kahve", "çiçek")): s.yaz(m, 640 + 520 * .262 - i * 3, 370 + 520 * (.302 + .1205 * i) - 72, 70, egim=.05)
    s.resim("not/mor-etiket.png", 110, 930, 470, -2); s.yaz("önce bunlar", 162, 992, 76, "#5b3f94", egim=-.035)
    s.resim("not/mavi-raptiye.png", 80, 1130, 520, 3); s.yaz("Su iç!", 200, 1240, 120, MAVI, egim=.05); s.resim("sticker/Kafe/s-1-000.png", 230, 1370, 210, 5)
    s.resim("not/krem-yirtik.png", 640, 1060, 540, -3); s.yaz("Okunacak", 730, 1170, 92, "#a8434f", egim=-.05)
    for i, m in enumerate(("Küçük Prens", "Kuyucaklı Yusuf", "Momo")): s.yaz(m, 734 + i * 4, 1290 + i * 78, 66, egim=-.05)
    s.resim("sticker/Okul/s-1-001.png", 1010, 1450, 170, 8)
    return s

def pano2():
    s = Sayfa(PANO)
    s.yaz("Fikirler", 100, 80, 160, "#24523a", genis=7.5)
    s.resim("not/yesil-atas.png", 70, 330, 540, -2); s.yaz("Balkon", 160, 450, 100, YESIL, egim=-.035); s.yaz("lavanta", 164, 575, 80, egim=-.035); s.yaz("fesleğen", 166, 665, 80, egim=-.035); s.resim("sticker/Doğa/s-1-000.png", 370, 570, 200, 6)
    s.resim("not/seftali-balon.png", 650, 330, 530, 2); s.yaz("Ne dersin?", 740, 420, 96, "#b5562a", egim=.035); s.yaz("Pazar pikniği", 732, 550, 80, egim=.035)
    s.resim("not/sari-kivrik.png", 90, 1010, 560, 3); s.yaz("Kapadokya", 185, 1115, 104, KIRMIZI, egim=.05); s.yaz("21 Mart", 182, 1240, 82, egim=.05); s.yaz("2 bilet", 178, 1335, 82, egim=.05); s.resim("sticker/Gezi/s-1-000.png", 432, 1262, 185, 6)
    s.resim("sticker/Doğa/s-1-001.png", 800, 890, 260, 6)
    s.resim("not/pembe-bantli.png", 680, 1180, 500, -3)
    for i, m in enumerate(("fotoğraf seç", "albüm yap", "çerçevele")): s.yaz(m, 680 + 500 * .268 + i * 3, 1180 + 500 * (.302 + .1205 * i) - 46, 70, egim=-.05)
    return s


# ---- Kalemler ----

def kalemler():
    """Adlar hazır; çizgileri sürücü uygulamanın kendi kalemleriyle çeker."""
    s = Sayfa({"pattern": "none", "page_color": [254, 252, 246, 255]})
    s.yaz("Kalemler", 96, 70, 150, "#24523a")
    for i, m in enumerate(("tükenmez", "kurşun", "kesik çizgi", "dolma", "ince uç", "keçeli", "fosforlu")): s.yaz(m, 100, 300 + i * 196, 78, GRI)
    return s


def tabaka(d):
    """Sticker sayfası denemesinin resmi: tek kâğıtta on iki sticker. Kâğıt renkli: beyaz kenarlar beyaz kâğıda karışınca güneşin ışınları ayrı parça sayılıyor."""
    k = [f"{BURA}/sticker/{x}.png" for x in ("Doğa/s-1-000", "Kafe/s-1-000", "Gezi/s-1-000", "Okul/s-1-000", "Doğa/s-1-001", "Kafe/s-1-001", "Gezi/s-1-001", "Okul/s-1-002", "Doğa/s-1-004", "Kafe/s-1-002", "Doğa/s-1-003", "Okul/s-1-004")]
    z = Image.new("RGB", (1600, 1260), (198, 217, 238))
    for i, a in enumerate(k):
        r = Image.open(a).convert("RGBA"); r.thumbnail((290, 290)); z.paste(r, (200 + i % 4 * 400 - r.width // 2, 210 + i // 4 * 420 - r.height // 2), r)
    z.save(d + "/tabaka.jpg", quality=97, subsampling=0)


def manzara(d):
    """Kapak, çerçeve ve zemin denemelerinin fotoğrafları: çizilmiş iki manzara."""
    import numpy as np
    for ad, (en, boy), gok, tepe in (("manzara1.jpg", (1600, 2133), ((126, 170, 214), (250, 214, 186)), ((118, 134, 160), (86, 112, 120), (54, 84, 78))), ("manzara2.jpg", (2133, 1600), ((246, 176, 142), (253, 232, 200)), ((176, 120, 132), (132, 84, 104), (84, 54, 78)))):
        t = np.linspace(0, 1, boy)[:, None, None]; z = Image.fromarray((np.array(gok[0]) * (1 - t) + np.array(gok[1]) * t).repeat(en, 1).astype("uint8")); c = ImageDraw.Draw(z)
        c.ellipse((en * .62, boy * .22, en * .62 + 260, boy * .22 + 260), fill=(255, 246, 224))
        for i, r in enumerate(tepe):
            y = boy * (.56 + .14 * i); c.polygon([(0, boy)] + [(x, y + boy * .05 * math.sin(x / en * (5 + i * 2) + i * 1.9) + boy * .018 * math.sin(x / en * 17 + i)) for x in range(0, en + 20, 20)] + [(en, boy)], fill=r)
        z.save(f"{d}/{ad}", quality=93)


def hepsi(d):
    os.makedirs(d, exist_ok=True)
    for k in ("sticker", "not"): shutil.copytree(f"{BURA}/{k}", f"{d}/{k}", dirs_exist_ok=True)
    # Fotoğraftan sticker denemesi: Rachel Michetti'nin kahve fotoğrafı (CC0, scikit-image örnekleri) ve fincanın çevresi.
    for k in ("kahve.jpg", "kahve-cevre.json"): shutil.copy(f"{BURA}/foto/{k}", d)
    tabaka(d); manzara(d)
    defter(d, "Botanik", [kapak("almond-blossom", "Botanik"), botanik1(), botanik2(), botanik3(), botanik4()], 60,
           ((1, "Yaprağın yapısı", 0), (2, "Fotosentez", 0), (3, "Çiçeğin bölümleri", 0), (4, "Bahçe planı", 0)))
    defter(d, "Gezi", [kapak("saint-tropez", "Gezi"), gezi1(), gezi2(), gezi3(), gezi4()], 40)
    defter(d, "Tarifler", [kapak("strawberry-thief", "Tarifler"), tarif1()], 90)
    defter(d, "Müzik", [kapak("kanagawa", "Müzik")], 24)
    defter(d, "Astronomi", [kapak("cosmic-cliffs", "Astronomi")], 120)
    defter(d, "Fizik", [kapak("book-cloth", "Fizik", renkler={"cloth": "#2f6b52"})], 160)
    defter(d, "Kitaplar", [kapak("floe", "Kitaplar")], 40)
    for ad, k, y in (("Kimya", "book-cloth", "Kimya"), ("Tarih", "book-cloth", "Tarih"), ("Fikirler", "earthrise", "Fikirler")): defter(d, ad, [kapak(k, y)], 10)
    defter(d, "Kalemler", [kapak("book-cloth", "Kalemler", renkler={"cloth": "#c98a2b"}), kalemler(), botanik3()], 20)
    defter(d, "Notlar", [kapak("book-cloth", "Notlar", renkler={"cloth": "#4b6fae"}), pano1(), pano2()], 20)
    defter(d, "Orman", [kapak("pine-forest", "Orman")], 30)


if __name__ == "__main__":
    hepsi(sys.argv[1])
    import ajanda
    ajanda.yazdir(sys.argv[1])
