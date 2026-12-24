#!/usr/bin/env python3
"""Yeni defter, Ajanda ve Günlük pencerelerinin açılışını ölçer: sürücüsüz, yalnız dokunuşla, tabletteki gibi.
olc_pencere.py ÇIKTI SURUCU.apk AD=APK…  Her APK şu hâllerde: kur (yeni kurulmuş), gece (kurulup bir kez açılmış, gece bakımı yapılmış), gun (kullanılıp gece derlenmiş), tam (hepsi derlenmiş)."""
import json, os, re, subprocess, sys, time

PKT = 'com.efnotes.defter'
CIKTI, SURUCU = sys.argv[1:3]
APK = dict(a.split('=', 1) for a in sys.argv[3:])
KEZ = int(os.environ.get('KEZ', '8'))
HAL = os.environ.get('HAL', 'kur,gun,tam').split(',')
PENCERE = ['Yeni defter', 'Ajanda', 'Günlük']
rapor = open(CIKTI + '/pencere-olcum.jsonl', 'a')


def sh(k, sn=120):
    try:
        return subprocess.run(['adb', 'shell', k], capture_output=True, text=True, errors='replace', timeout=sn).stdout
    except subprocess.TimeoutExpired:
        return ''


def yaz(**k):
    rapor.write(json.dumps(k, ensure_ascii=False) + '\n'); rapor.flush()


def kareler():
    """Son sıfırlamadan beri çizilen kareler: (başlangıç, ana iş parçacığının işi ms)."""
    ic, bas, cik, gor = False, None, [], set()
    for s in sh(f'dumpsys gfxinfo {PKT} framestats').splitlines():
        s = s.strip()
        if s.startswith('---PROFILEDATA---'): ic, bas = not ic, None; continue
        if not ic: continue
        c = s.split(',')
        if bas is None: bas = c; continue
        d = dict(zip(bas, c))
        try: g, y = int(d['HandleInputStart']), int(d['SyncQueued'])
        except (KeyError, ValueError): continue
        if g <= 0 or y <= g or (g, y) in gor: continue
        gor.add((g, y)); cik.append((g, (y - g) / 1e6))
    return sorted(cik)


def yerler():
    sh('am force-stop com.efnotes.tamtest; rm -rf /sdcard/Android/data/com.efnotes.tamtest/files')
    print(sh('am instrument -w -e is pencereyeri com.efnotes.tamtest/.Kosucu', 400)[-300:])
    t = sh('cat /sdcard/Android/data/com.efnotes.tamtest/files/pencereyeri/rapor.jsonl')
    y = {}
    for l in t.splitlines():
        try: d = json.loads(l)
        except ValueError: continue
        if d.get('tur') == 'yer': y[d['ad']] = (d['x'], d['y'])
    return y


# Sürücü her ekranı 1200 nokta genişliğinde sayar; dokunuşlar gerçek ekrana göre küçültülür.
OLCEK = int(re.search(r'(\d+)x\d+', sh('wm size')).group(1)) / 1200


def bas(p): sh(f'input tap {p[0] * OLCEK:.0f} {p[1] * OLCEK:.0f}')


def pencereler(): return len(set(re.findall(r'Window #\d+ Window\{(\w+) u0 com\.efnotes\.defter/', sh('dumpsys window windows'))))


def ac(y, ad, iz=None, resim=None):
    bas(y['Yeni']); time.sleep(1.1)
    if iz: sh(f'atrace --async_start -b 24576 -a {PKT} view gfx dalvik am wm input res sched')
    sh(f'dumpsys gfxinfo {PKT} reset')
    bas(y[ad]); time.sleep(2.2)
    k = kareler()
    if iz:
        with open(iz, 'w') as f: subprocess.run(['adb', 'shell', 'atrace --async_stop'], stdout=f, stderr=subprocess.DEVNULL, timeout=120)
    acik = pencereler()
    if resim: subprocess.run(['adb', 'exec-out', 'screencap', '-p'], stdout=open(resim, 'wb'), timeout=60)
    sh('input keyevent 4'); time.sleep(1.0)
    return k, acik


def baslat():
    sh(f'am force-stop {PKT}'); time.sleep(1)
    sh(f'monkey -p {PKT} -c android.intent.category.LAUNCHER 1'); time.sleep(9)


def tur(ad, hal, y, kez, etiket):
    for i in range(kez):
        for p in PENCERE:
            k, acik = ac(y, p, resim=f'{CIKTI}/{ad}-{hal}-{p.replace(" ", "")}.png' if i == 0 else None)
            if acik < 2 or not k: yaz(apk=ad, hal=hal, hata='pencere açılmadı', ad=p, pencere_sayisi=acik, kare=len(k)); baslat(); continue
            sure = [x[1] for x in k]
            yaz(apk=ad, hal=hal, tur=etiket, pencere=p, kez=i, kare=len(k), en=round(max(sure, default=0), 1),
                ilk=[round(x, 1) for x in sure[:14]], ust16=sum(x > 16.7 for x in sure), ust33=sum(x > 33.4 for x in sure), toplam=round(sum(sure), 1))


def izle(ad, hal, y):
    for p in PENCERE[:2]:
        for i in range(2):
            f = f'{CIKTI}/iz-{ad}-{hal}-{p.replace(" ", "")}-{i}.txt'
            ac(y, p, f)
            subprocess.run([sys.executable, os.path.dirname(os.path.abspath(__file__)) + '/iz_oku.py', f, f + '.ozet', sh(f'pidof {PKT}')])
            os.remove(f)


def resim(yol):
    b = subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout
    with open(yol, 'wb') as o: o.write(b)
    return b


def raf(ad, hal):
    """100 kitaplık rafta üç hızlı kaydırma, iz dökümüyle; kitap açılmasın diye iki sütunun arasından. Kaydığı resimden denetlenir."""
    yol = f'/sdcard/Android/data/{PKT}/files/Notes'
    sh(f'for i in $(seq 1 100); do cp /data/local/tmp/veri/Kucuk0.efnotes {yol}/Raf$i.efnotes; done; chown -R $(stat -c %u:%g {yol}) {yol}/', 300)
    baslat(); time.sleep(6)
    w, h = (int(x) for x in re.search(r'(\d+)x(\d+)', sh('wm size')).groups())
    x = int(w * .338)
    onceki = resim(f'{CIKTI}/{ad}-{hal}-raf-once.png')
    for tekrar in range(4):
        f = f'{CIKTI}/iz-{ad}-{hal}-Raf100-{tekrar}.txt'
        sh(f'atrace --async_start -b 24576 -a {PKT} view gfx dalvik input res sched')
        for a, b in ((.8, .25), (.8, .25), (.25, .8)): sh(f'input swipe {x} {int(h * a)} {x} {int(h * b)} 260'); time.sleep(.9)
        with open(f, 'w') as o: subprocess.run(['adb', 'shell', 'atrace --async_stop'], stdout=o, stderr=subprocess.DEVNULL, timeout=120)
        subprocess.run([sys.executable, os.path.dirname(os.path.abspath(__file__)) + '/iz_oku.py', f, f + '.ozet', sh(f'pidof {PKT}')])
        os.remove(f)
        simdiki = resim(f'{CIKTI}/{ad}-{hal}-raf-{tekrar}.png')
        yaz(apk=ad, hal=hal, tur='raf', tekrar=tekrar, kaydi=simdiki != onceki)
        onceki = simdiki
    sh(f'rm -f {yol}/Raf*.efnotes')


def kur(apk): print(subprocess.run(['adb', 'install', '-r', '-d', '-g', apk], capture_output=True, text=True, timeout=300).stdout.strip())


for ad, apk in APK.items():
    kur(apk)
    y = yerler()
    print(ad, y)
    if len(y) < 4: yaz(apk=ad, hata='yer bulunamadı', yer=y); continue
    for hal in HAL:
        # Yeni kurulum: üstüne kurulunca derlenmiş kod da tutulmuş kullanım kaydı da sıfırlanır.
        if hal == 'kur': kur(apk)
        if hal == 'gece':
            kur(apk); baslat(); time.sleep(8)
            print(sh(f'am force-stop {PKT}; cmd package bg-dexopt-job {PKT}', 600)[-200:])
        if hal == 'gun':
            # Kullanım kaydı bir önceki turdan; kayıt dosyaya yazdırılır, sonra gece bakımının yaptığı derleme.
            sh(f'kill -SIGUSR1 $(pidof {PKT})'); time.sleep(4)
            print(sh(f'am force-stop {PKT}; cmd package compile -m speed-profile -f {PKT}', 400)[-80:])
        if hal == 'tam': print(sh(f'am force-stop {PKT}; cmd package compile -m speed -f {PKT}', 600)[-80:])
        print(hal, sh(f'dumpsys package dexopt | grep -A6 "\\[{PKT}\\]"')[:400])
        if KEZ:
            baslat()
            tur(ad, hal, y, KEZ, 'olcum')
            izle(ad, hal, y)
        raf(ad, hal)
