#!/usr/bin/env python3
"""atrace yazısından uygulamanın ana iş parçacığında en uzun süren işleri iç içe çıkarır. iz_oku.py İZ ÖZET"""
import re, sys

SATIR = re.compile(r'^\s*(.+?)-(\d+)\s+(?:\(\s*(-+|\d+)\)\s+)?\[(\d+)\].*?\s(\d+\.\d+): (\w+): (.*)$')
yigin, kok = [], []
calisma, basladi = [], None
with open(sys.argv[1], errors='replace') as f: satirlar = f.readlines()
pid = sys.argv[3].strip() if len(sys.argv) > 3 else None
cik = open(sys.argv[2], 'w')
if not pid:
    cik.write(f'kare bulunamadı, satır {len(satirlar)}\n' + ''.join(satirlar[:30])); sys.exit()
# Asıl satırlar da saklanır: yalnız uygulamanın kendi işleri ve ana iş parçacığının sırası.
with open(sys.argv[2] + '.iz', 'w') as iz:
    for s in satirlar:
        m = SATIR.match(s)
        if m and (m[6] == 'tracing_mark_write' and (re.match(r'[BESFC]\|' + pid + r'\b', m[7]) or m[2] == pid) or m[6] == 'sched_switch' and re.search(r'(next|prev)_pid=' + pid + r' ', m[7] + ' ')): iz.write(f'{m[2]} {m[5]} {m[6][:5]} {m[7]}\n')
for s in satirlar:
    m = SATIR.match(s)
    if not m: continue
    t = float(m[5]) * 1000
    if m[6] == 'sched_switch':
        if f'next_pid={pid} ' in m[7] + ' ': basladi = t
        elif f'prev_pid={pid} ' in m[7] and basladi is not None: calisma.append((basladi, t)); basladi = None
        continue
    if m[6] != 'tracing_mark_write' or m[2] != pid: continue
    v = m[7].strip()
    if v.startswith('B|'):
        d = [t, None, v.split('|', 2)[2], []]
        (yigin[-1][3] if yigin else kok).append(d); yigin.append(d)
    elif v.startswith('E') and yigin: yigin.pop()[1] = t
ilk = kok[0][0] if kok else 0
sure = lambda d: (d[1] or d[0]) - d[0]
islemci = lambda a, b: sum(max(0, min(b, y) - max(a, x)) for x, y in calisma)


def dok(d, g):
    if sure(d) < (2 if g else 8) or g > 9: return
    cik.write(f"{'  ' * g}{sure(d):7.1f} ms  (işlemcide {islemci(d[0], d[1] or d[0]):.1f})  @{d[0] - ilk:.0f}  {d[2][:110]}\n")
    ayni = {}
    for c in d[3]:
        if sure(c) >= 2: dok(c, g + 1)
        else: a = ayni.setdefault(re.sub(r'[\d#:@].*', '', c[2])[:50], [0, 0]); a[0] += 1; a[1] += sure(c)
    for k, (n, t) in sorted(ayni.items(), key=lambda x: -x[1][1])[:5]:
        if t >= 1: cik.write(f"{'  ' * (g + 1)}{t:7.1f} ms  {n} kısa: {k}\n")


for d in kok: dok(d, 0)
# Yakın adlı işler toplam olarak.
top = {}


def topla(d):
    ic = sum(sure(c) for c in d[3])
    a = top.setdefault(re.sub(r'\d+', 'N', d[2])[:90], [0, 0, 0]); a[0] += 1; a[1] += sure(d); a[2] += sure(d) - ic
    for c in d[3]: topla(c)


for d in kok: topla(d)
cik.write('\nkendi süresi en çok olanlar\n')
for k, (n, t, o) in sorted(top.items(), key=lambda x: -x[1][2])[:30]: cik.write(f'{o:8.1f} ms  {n:5d} kez  (toplam {t:.1f})  {k}\n')
