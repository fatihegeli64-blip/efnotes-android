#!/usr/bin/env python3
"""Hazır Ajanda ve Günlük sayfalarının README için doldurulmuş hâli: ajanda.py KLASÖR
Uygulamanın ürettiği defterin üstüne eklenecek ögeler, sayfa numarasına göre. Yerler PlannerPdf'teki ölçülerdendir (nokta)."""
import json, math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from defterler import GRI, KIRMIZI, MAVI, MOR, MUREKKEP, TURUNCU, YESIL, Sayfa

K = 150 / 72
SOL, SAG, ALT = 26, 535, 842


class Pt(Sayfa):
    """Ölçüleri PDF noktasıyla alan sayfa; harf boyu ve kalınlık sayfa pikseliyle."""
    def y(self, m, x, y, boy=50, renk=MUREKKEP, **k): return self.yaz(m, x * K, y * K, boy, renk, genis=k.pop("genis", 3.4), **k) / K
    def s(self, d, x, y, en, aci=0): self.resim("sticker/" + d + ".png", x * K, y * K, en * K, aci)
    def c(self, *p, **k): self.egri(*[(x * K, y * K) for x, y in p], **k)
    def f(self, x1, x2, y, renk, genis=26): self.yol([((x1 + (x2 - x1) * i / 8) * K, y * K) for i in range(9)], renk, genis, "highlighter", highlighter_alpha=.55)
    def tik(self, x, y, renk=YESIL): self.c((x + 1, y), (x + 5, y + 5), (x + 13, y - 8), renk=renk, genis=5)


def ay():
    s = Pt(); cw, ch = (SAG - SOL - 16) / 7, 65
    h = lambda gun: (SOL + 8 + cw * ((gun - 1) % 7), 126 + ch * ((gun - 1) // 7))
    def yaz(gun, *m, renk=MUREKKEP, boy=46):
        x, y = h(gun)
        for i, t in enumerate(m): s.y(t, x + 6, y + 17 + i * 20, boy, renk)
    for a, b, renk in ((12, 12, "#ffd9a8"), (20, 21, "#c9e7ff"), (16, 18, "#d9f0c4")):
        x, y = h(a); s.f(x + 6, h(b)[0] + cw - 6, y + 30, renk, 44)
    yaz(2, "spor"); yaz(4, "sinema", "20.30", renk=MOR); yaz(8, "Kadınlar", "Günü", renk=KIRMIZI, boy=42); yaz(9, "spor"); yaz(12, "sunum!", renk=TURUNCU, boy=52)
    yaz(16, "proje haftası", renk=YESIL); yaz(20, "Kapadokya", renk=MAVI, boy=52); yaz(23, "spor"); yaz(25, "kitap", "kulübü", renk=MOR); yaz(30, "spor"); yaz(31, "bütçe")
    for gun, d, e, dx, dy, a in ((1, "Okul/s-1-002", 40, 22, 16, -8), (6, "Kafe/s-1-000", 44, 20, 14, 5), (14, "Gezi/s-1-002", 54, 10, 16, -4), (21, "Gezi/s-1-000", 36, 27, 14, 7), (26, "Okul/s-1-001", 34, 20, 18, 10), (27, "Doğa/s-1-001", 46, 18, 13, 0)):
        x, y = h(gun); s.s(d, x + dx, y + dy, e, a)
    y0 = 96 + 430 + 12
    for i, (m, t) in enumerate((("iki kitap bitir", 1), ("haftada üç yürüyüş", 1), ("lavanta ek", 0), ("yeni tarif dene", 0))):
        s.y(m, SOL + 34, y0 + 25 + i * 38, 62)
        k = [(SOL + 14, y0 + 40 + i * 38), (SOL + 26, y0 + 40 + i * 38), (SOL + 26, y0 + 52 + i * 38), (SOL + 14, y0 + 52 + i * 38), (SOL + 14, y0 + 40 + i * 38)]
        s.yol([(a * K, b * K) for a, b in k], GRI, 3)
        if t: s.tik(SOL + 14, y0 + 46 + i * 38)
    x = (SOL + SAG) / 2 + 20
    s.y("Bahar geldi!", x, y0 + 26, 76, "#a8434f"); s.y("Nisan için bilet bak", x, y0 + 66, 58); s.y("Fotoğrafları bastır", x, y0 + 104, 58)
    s.s("Doğa/s-1-003", x + 60, y0 + 146, 84, 8); s.s("Doğa/s-1-004", x + 138, y0 + 160, 96, -5)
    return s


def aliskanlik():
    s = Pt(); r = random.Random(4); cw = (SAG - SOL - 134) / 31; rh = (ALT - 34 - 96 - 40) / 18
    for i, (m, renk, oran) in enumerate((("su iç", "#8fc7f2", .92), ("yürüyüş", "#a5d98f", .72), ("kitap oku", "#f7b08a", .85), ("erken uyu", "#c3aef0", .6), ("günlük yaz", "#ff9fb8", .9), ("esneme", "#ffd257", .66), ("meyve ye", "#9fe0d0", .8), ("kod çalış", "#b4c4f5", .7))):
        t = 126 + i * rh
        s.y(m, SOL + 14, t + 5, 60)
        for d in range(23):
            if r.random() < oran:
                x = SOL + 122 + cw * d + cw / 2
                s.yol([(x * K, (t + 9) * K), (x * K, (t + rh / 2) * K), (x * K, (t + rh - 9) * K)], renk, 19, "highlighter", highlighter_alpha=.9)
    s.s("Okul/s-1-003", 440, 640, 78, 10); s.s("Doğa/s-1-000", 60, 560, 110, -5)
    s.y("23 günde ne çok yol aldık!", 190, 585, 72, "#a8434f")
    return s


def gun1():
    s = Pt(); mid = (SOL + SAG) / 2
    for i, (m, t) in enumerate((("sunumu bitir", 1), ("çiçekleri sula", 1), ("kargo", 1), ("ekmek al", 0))):
        s.y(m, SOL + 34, 90 + 14 + i * 26, 54)
        if t: s.tik(SOL + 11, 90 + 34 + i * 26)
    for i, m in enumerate(("09.00  toplantı", "12.30  öğle", "16.00  spor", "20.00  film")): s.y(m, mid + 20, 90 + 13 + i * 38, 54, (MUREKKEP, MAVI, YESIL, MOR)[i])
    s.y("Güzel bir gündü.", SOL + 22, 304, 86, "#a8434f")
    for i, m in enumerate(("Sabah yürüyüşünde mimozaların", "açtığını gördüm. Akşam için", "eski bir film seçtik.")): s.y(m, SOL + 22, 356 + i * 38, 66)
    s.s("Kafe/s-1-000", 390, 480, 120, 6); s.s("Okul/s-1-004", 60, 500, 130, -6); s.s("Kafe/s-1-001", 232, 540, 96, 4)
    return s


def gun2():
    s = Pt(); mid = (SOL + SAG) / 2
    for i, (m, t) in enumerate((("kitabı iade et", 1), ("tohum al", 1), ("anneyi ara", 0), ("çanta hazırla", 0))):
        s.y(m, SOL + 34, 90 + 14 + i * 26, 54)
        if t: s.tik(SOL + 11, 90 + 34 + i * 26)
    for i, m in enumerate(("10.00  fidanlık", "13.00  kahve", "18.30  kurs")): s.y(m, mid + 20, 90 + 13 + i * 38, 54, (YESIL, TURUNCU, MAVI)[i])
    s.y("Balkon bahçesi", SOL + 22, 304, 86, "#24523a")
    for i, m in enumerate(("domates, biber, fesleğen", "güneş alan köşeye saksı", "haftada iki gün su")): s.maddeler([m], (SOL + 24) * K, (356 + i * 40) * K, boy=66, renk=YESIL)
    s.s("Doğa/s-1-000", 70, 500, 150, -4); s.s("Doğa/s-1-001", 360, 490, 120, 8); s.s("Doğa/s-1-002", 250, 480, 96)
    s.resim("not/sari-kivrik.png", 250 * K, 600 * K, 330, 4); s.y("Fide", 282, 626, 76, KIRMIZI, egim=.07); s.y("12 adet", 280, 662, 66, egim=.07)
    return s


def anit(soru, seker, metin, cizim, ruh):
    s = Pt()
    s.y(soru, SOL + 206, 90 + 19, 52, MAVI)
    cx, cy = SOL + 24 + ruh * 24, 150 + 32
    s.c(*[(cx + 12 * math.cos(t / 2), cy + 12 * math.sin(t / 2)) for t in range(14)], renk=KIRMIZI, genis=4.5)
    for i, m in enumerate(seker): s.y(m, SOL + 30, 206 + 19 + i * 18, 44)
    cizim(s)
    for i, m in enumerate(metin): s.y(m, SOL + 20, 454 + 24 + i * 40, 68)
    return s


def tepe(s):
    y = 296 + 14
    for x, b, e, renk in ((60, 60, 170, "#c6e6b5"), (180, 36, 190, "#9fd48a"), (330, 56, 180, "#c6e6b5")):
        p = [(x, y + 116), (x + e * .25, y + b + 26), (x + e * .5, y + b), (x + e * .76, y + b + 28), (x + e, y + 116)]
        s.boya([(a * K, c * K) for a, c in p], renk, 22, -.4, .6); s.c(*p, renk="#2f7d4f", genis=5, alet="pencil")
    s.s("Doğa/s-1-001", 420, y + 4, 58); s.s("Doğa/s-1-002", 70, y + 6, 74); s.s("Gezi/s-1-000", 300, y + 2, 54, 6)


def balon(s):
    y = 296 + 14
    s.c((60, y + 104), (160, y + 92), (280, y + 108), (400, y + 94), (500, y + 104), renk="#8a5a34", genis=5, alet="pencil")
    for x, dy, e, a in ((80, 8, 70, -6), (200, 24, 52, 5), (300, 6, 84, 4), (430, 20, 56, -8)): s.s("Gezi/s-1-000", x, y + dy, e, a)


def gunluk1(): return anit("Beni erken uyandıran herkese!", ("gün doğumu", "yeni bir şehir", "yol arkadaşı"), ("Güneş doğarken vadinin üstü", "balonla doldu. Saymaya çalıştık,", "ellide bıraktık.", "Yarın uzun yürüyüş."), balon, 4)
def gunluk2(): return anit("Lavanta güneşi çok severmiş.", ("güneşli bir pazar", "taze ekmek kokusu", "uzun bir telefon"), ("Tepeye kadar yürüdük, yukarıda", "rüzgâr vardı. Dönüşte yol", "kenarından papatya topladım.", "Akşam çay ve kitap."), tepe, 3)


def yazdir(d):
    # Ajanda 2027: kapak, yıl, sonra her ay için ay + alışkanlık + günler. Günlük: kapak, yılın pikselleri, sonra her ay için ay başı + günler.
    gun = lambda ay_, g, bas, ek: bas + sum((31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)[:ay_ - 1]) + ek * (ay_ - 1) + g
    for ad, sayfalar in (("Ajanda", {gun(3, 0, 2, 2): ay(), gun(3, 1, 2, 2): aliskanlik(), gun(3, 10, 2, 2): gun1(), gun(3, 11, 2, 2): gun2()}), ("Günlük", {gun(3, 20, 2, 1): gunluk1(), gun(3, 21, 2, 1): gunluk2()})):
        json.dump({str(k): v.oge for k, v in sayfalar.items()}, open(f"{d}/ek-{ad}.json", "w"), separators=(",", ":"), ensure_ascii=False)
        print(ad, {k: len(v.oge) for k, v in sayfalar.items()})


if __name__ == "__main__":
    yazdir(sys.argv[1])
