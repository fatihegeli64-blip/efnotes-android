#!/bin/bash
# Sonuçları işin günlüğüne yazar (base64): önce yazılar, sonra resim ve film. gunluk.sh KLASÖR
cd "$1" 2>/dev/null || { echo "sonuç klasörü yok"; exit 0; }
yaz() { local ad=$1; shift; [ $# -eq 0 ] && return; echo "@@BAS $ad"; tar cJf - "$@" | base64 -w 4000; echo "@@SON $ad"; }
mapfile -d '' -t YAZI < <(find . -type f ! -name '*.jpg' ! -name '*.mp4' ! -name 'logcat.txt.gz' ! -name '*.apk' -print0)
mapfile -d '' -t RESIM < <(find . -type f \( -name '*.jpg' -o -name '*.mp4' \) -print0)
yaz yazi "${YAZI[@]}"
yaz resim "${RESIM[@]}"
[ -f logcat.txt.gz ] && zcat logcat.txt.gz | grep -aE "TAMTEST|com.efnotes|xnotes|AndroidRuntime|DEBUG|lowmemorykiller|ANR|Choreographer" | tail -4000 > logcat-kisa.txt && yaz logcat logcat-kisa.txt
exit 0
