#!/usr/bin/env python3
"""Test sonuçlarının özeti: ozet.py SONUÇ_KLASÖRÜ... — her klasörde indirilen bir sonuc-* paketi."""
import collections, glob, json, os, sys

def satirlar(d):
    for f in glob.glob(f"{d}/**/rapor.jsonl", recursive=True):
        for l in open(f, encoding="utf-8"):
            try: yield json.loads(l)
            except ValueError: pass

for d in sys.argv[1:]:
    r = list(satirlar(d))
    den = [x for x in r if x.get("tur") == "denetim"]
    kotu = [x for x in den if not x["tamam"]]
    son = glob.glob(f"{d}/**/sonuc.txt", recursive=True)
    print(f"\n##### {os.path.basename(d.rstrip('/'))}: {len(den)} denetim, {len(kotu)} başarısız")
    if son: print("  ", " | ".join(open(son[0], encoding="utf-8").read().strip().splitlines()[-4:])[:600])
    for ad in ("cokme.txt", "olaylar.txt"):
        for f in glob.glob(f"{d}/**/{ad}", recursive=True):
            t = open(f, encoding="utf-8", errors="replace").read()
            fatal = t.count("FATAL EXCEPTION") + t.count("ANR in") + t.count("Fatal signal")
            if fatal: print(f"   !! {ad}: {fatal} çökme/donma kaydı")
    b = collections.Counter((x["bolum"], x["tamam"]) for x in den)
    print("  ", ", ".join(f"{k}: {b[(k, True)]}/{b[(k, True)] + b[(k, False)]}" for k in sorted({x["bolum"] for x in den})))
    for x in kotu:
        print("   ✗", x["bolum"], x["ad"], {k: v for k, v in x.items() if k not in ("tur", "bolum", "ad", "tamam", "t")})
    for x in r:
        if x.get("tur") == "not" and x["ad"] in ("SURUCU_HATASI", "zorla-yeniden", "ozet"): print("   •", x["ad"], str(x["deger"])[:900])
