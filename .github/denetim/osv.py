#!/usr/bin/env python3
"""Uygulamaya giren kütüphaneleri bilinen açıklar için OSV'ye sorar: osv.py BAĞIMLILIKLAR.txt (gradle dependencies çıktısı)"""
import json, re, sys, urllib.request
d = set()
for l in open(sys.argv[1], encoding="utf-8"):
    m = re.search(r"--- ([\w.\-]+):([\w.\-]+)(?::([\w.\-]+))?(?: -> ([\w.\-]+))?", l)
    if m and (m[4] or m[3]):
        d.add((m[1] + ":" + m[2], m[4] or m[3]))
d = sorted(d)
print(len(d), "kütüphane sürümü")
q = {"queries": [{"package": {"ecosystem": "Maven", "name": a}, "version": v} for a, v in d]}
r = json.load(urllib.request.urlopen(urllib.request.Request("https://api.osv.dev/v1/querybatch", json.dumps(q).encode(), {"Content-Type": "application/json"}), timeout=60))
n = 0
for (a, v), x in zip(d, r["results"]):
    for z in x.get("vulns", []):
        n += 1
        b = json.load(urllib.request.urlopen("https://api.osv.dev/v1/vulns/" + z["id"], timeout=60))
        print("AÇIK", a, v, z["id"], ",".join(b.get("aliases", [])), "|", b.get("summary", "")[:160], "|", b.get("database_specific", {}).get("severity", ""))
print("bilinen açık:", n)
for a, v in d:
    print("  ", a, v)
