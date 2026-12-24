#!/usr/bin/env python3
"""ART yöntem izini (am profile, örnekleme) okur: ana iş parçacığının en uzun süren işleri ve içlerinde nerede vakit geçtiği. metot_oku.py İZ [EŞLEME]"""
import re, struct, sys
from collections import defaultdict

ham = open(sys.argv[1], 'rb').read()
son = ham.index(b'*end\n') + 5
bas, tid, metot, bolum = ham[:son].decode('utf-8', 'replace').split('\n'), {}, {}, ''
esle, satirlar = {}, {}
if len(sys.argv) > 2:  # R8 eşlemesi: kısa ad → asıl ad
    sinif = None
    for s in open(sys.argv[2], encoding='utf-8', errors='replace'):
        if s.startswith('#') or s.lstrip().startswith('#'): continue
        if not s.startswith(' '):
            m = re.match(r'(\S+) -> (\S+):', s)
            if m: sinif = m.group(2); esle[sinif] = m.group(1)
        else:
            m = re.match(r'\s+(?:\d+:\d+:)?\S+ ([\w.$<>-]+)\(.*?\)(?::\d+)*(?::\d+)? -> (\S+)', s)
            if m and sinif: satirlar.setdefault((sinif, m.group(2)), m.group(1))  # ilk satır en içteki asıl gövde
for s in bas:
    if s.startswith('*'): bolum = s; continue
    p = s.split('\t')
    if bolum == '*threads' and len(p) == 2: tid[int(p[0])] = p[1]
    if bolum == '*methods' and len(p) >= 3:
        c, m = p[1], p[2]
        ad = satirlar.get((c, m), m)
        metot[int(p[0], 16)] = f"{esle.get(c, c)}.{ad}"
v = ham[son:]
sihir, surum, kay = struct.unpack_from('<4sHH', v)
boy = struct.unpack_from('<H', v, 16)[0] if surum >= 3 else {1: 9, 2: 10}[surum]
ana = next((t for t, a in tid.items() if a == 'main'), None)

class D:
    __slots__ = ('ad', 'bas', 'sure', 'alt')
    def __init__(s, ad, bas): s.ad, s.bas, s.sure, s.alt = ad, bas, 0, []

kok = D('', 0); yigin = [kok]; z = 0
for i in range(kay, len(v) - boy + 1, boy):
    t, mv, _, z2 = struct.unpack_from('<HIII', v, i)
    if t != ana: continue
    z = z2; m, e = mv & ~3, mv & 3
    if e == 0: d = D(metot.get(m, hex(m)), z); yigin[-1].alt.append(d); yigin.append(d)
    elif len(yigin) > 1: d = yigin.pop(); d.sure = z - d.bas
while len(yigin) > 1: d = yigin.pop(); d.sure = z - d.bas

# Kare ya da ileti başına iş: Handler.dispatchMessage çağrıları.
isler = []
def ara(d):
    for c in d.alt:
        if c.ad.endswith(('Handler.dispatchMessage', 'InputEventReceiver.dispatchInputEvent')): isler.append(c)
        else: ara(c)
sys.setrecursionlimit(100000)
ara(kok)
isler.sort(key=lambda d: -d.sure)

# Döngünün ileti dışında yaptırdığı işler (boşta çalışanlar, yerel geri çağrılar): beklemenin kendisi sayılmaz.
bosta = defaultdict(lambda: [0, 0, 0])
def arada(d, yol):
    for c in d.alt:
        if c.ad.endswith(('Handler.dispatchMessage', 'InputEventReceiver.dispatchInputEvent')): continue
        ic = sum(x.sure for x in c.alt)
        if not c.ad.endswith('nativePollOnce'):
            a = bosta[' > '.join((yol + [c.ad])[-4:])]; k = c.sure - ic; a[0] += k; a[1] = max(a[1], k); a[2] += 1
        arada(c, yol + [c.ad])
arada(kok, [])

def birlestir(dugumler):
    o = defaultdict(lambda: [0, []])
    for d in dugumler: o[d.ad][0] += d.sure; o[d.ad][1].extend(d.alt)
    return sorted(((a, s, k) for a, (s, k) in o.items()), key=lambda x: -x[1])

def yaz(dugumler, der, esik, zincir):
    for ad, sure, alt in birlestir(dugumler):
        if sure < esik: continue
        cocuk = [x for x in birlestir(alt) if x[1] >= esik]
        if len(cocuk) == 1 and cocuk[0][1] > sure * .93: yaz(alt, der, esik, zincir + [ad]); continue
        kisa = zincir[-1:] + [ad]
        print(f"{'  ' * der}{sure / 1000:7.1f}  {' > '.join(kisa)}" + (f"   ({len(zincir)} kat)" if len(zincir) > 1 else ''))
        yaz(alt, der + 1, esik, [])

print(f"iz {sys.argv[1].split('/')[-1]}  sürüm {surum}  ana iş parçacığı {ana}  ileti {len(isler)}")
print('  ileti dışı, kendi süresi (toplam / en uzun ms, kez):')
for y, (t, e, n) in sorted(bosta.items(), key=lambda x: -x[1][1])[:6]:
    if e >= 1500: print(f'    {t / 1000:7.1f} / {e / 1000:.1f}  {n} kez  {y}')
def karede(d): return d.ad.endswith('Choreographer.doFrame') or any(karede(c) for c in d.alt)
# Kare çizmeyen iletiler ayrıca: ekran kartını beklemeyen, doğrudan uygulamanın yaptırdığı iş bunlarda.
disi = [d for d in isler[3:] if 'Input' not in d.ad and d.sure > 2000 and not karede(d)][:5]
for d in isler[:3] + [d for d in isler[3:] if 'Input' in d.ad][:2] + disi:
    print(f"\n==== {d.sure / 1000:.1f} ms  (+{(d.bas) / 1000:.0f} ms)  {'KARE DIŞI ' if d in disi else ''}{d.ad}")
    yaz([d], 0, max(1500, d.sure * .025), [])
    # Toplam: kendi içinde geçen süreye göre en pahalı yöntemler.
    kendi, icte = defaultdict(int), defaultdict(int)
    def topla(n, ust):
        kendi[n.ad] += n.sure - sum(c.sure for c in n.alt)
        if n.ad not in ust: icte[n.ad] += n.sure
        for c in n.alt: topla(c, ust | {n.ad})
    topla(d, frozenset())
    print('  -- kendi süresi:'); [print(f'    {t / 1000:7.1f}  {a}') for a, t in sorted(kendi.items(), key=lambda x: -x[1])[:22]]
    print('  -- içindekilerle (Android ve Java):'); [print(f'    {t / 1000:7.1f}  {a}') for a, t in sorted(((a, t) for a, t in icte.items() if re.match(r'(android|java|dalvik|libcore|kotlin)\.', a) and 'Looper' not in a and 'Handler' not in a and 'Choreographer' not in a), key=lambda x: -x[1])[:26]]
