#!/bin/bash
# Emülatörü tablet olarak açar, APK'yı kurar, senaryoyu sürer, sonuçları toplar.
# kos.sh SENARYO UYGULAMA.apk SURUCU.apk ÇIKTI_KLASÖRÜ SÜRE_SN
set -uo pipefail
IS=$1; APK=$2; SURUCU=$3; C=$4; SURE=$5
HERE=$(cd "$(dirname "$0")" && pwd)
PKT=com.efnotes.defter
mkdir -p "$C"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
# Emülatör donarsa hiçbir adb komutu işi sonsuza dek bekletmesin; ne zaman ne yapıldığı da görünsün.
adb() { timeout "${SN:-90}" "$(type -P adb)" "$@"; }
de() { echo "[$(date -u +%T)] $*"; }
API=${API:-34}; IMG="system-images;android-$API;google_apis;x86_64"
BELLEK=${BELLEK:-6144}; EMU_EK=${EMU_EK:--gpu guest -cores 4}
read -r EN BOY YOG <<< "${EKRAN:-600 960 135}"
# avdmanager ile emulator aynı klasöre baksın: biri XDG_CONFIG_HOME'a, öteki HOME'a bakıyor.
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n tam -k "$IMG" -d pixel_tablet --force > /dev/null
A=$ANDROID_AVD_HOME/tam.avd/config.ini
[ -f "$A" ] || { echo "AVD oluşmadı"; avdmanager list avd; exit 4; }
sed -i '/^hw.lcd\|^hw.ramSize\|^skin\|^showDeviceFrame\|^hw.initialOrientation\|^disk.dataPartition\|^hw.keyboard/d' "$A"
# Kullanılan tablet 1200x1920, 270 dpi (711 dp geniş, dik). Yazılım grafiği hızlansın diye çoğu iş aynı dp ile yarı çözünürlükte koşar.
cat >> "$A" <<X
hw.lcd.width=$EN
hw.lcd.height=$BOY
hw.lcd.density=$YOG
hw.initialOrientation=portrait
hw.ramSize=$BELLEK
hw.keyboard=yes
disk.dataPartition.size=4G
X
case "$EMU_EK" in *-camera-back*) KAMERA="";; *) KAMERA="-camera-back none -camera-front none";; esac
emulator -avd tam -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics $EMU_EK $KAMERA > "$C/emulator.log" 2>&1 &
EMU=$!
olmadi() { de "emülatör açılmadı: $1"; tail -40 "$C/emulator.log"; cat "$A"; df -h / /dev/shm; free -m; ls -la /dev/kvm; exit 4; }
de "emülatör başladı"
sleep 5; kill -0 $EMU 2>/dev/null || olmadi "süreç kapandı"
SN=120 adb wait-for-device
for i in $(seq 1 180); do kill -0 $EMU 2>/dev/null || olmadi "süreç kapandı"; [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] || olmadi "açılış bitmedi"
de "açıldı"
adb root > /dev/null; sleep 3; adb wait-for-device
# Android 12 ve öncesinde uygulamanın dili ayrı seçilemez: cihazın dili Türkçe yapılır, sistem yeniden başlar.
if [ "$API" -lt 33 ]; then
  adb shell "setprop persist.sys.locale tr-TR; setprop ctl.restart zygote"; sleep 20
  for i in $(seq 1 90); do [ "$(SN=10 adb shell getprop init.svc.bootanim 2>/dev/null | tr -d '\r')" = stopped ] && SN=10 adb shell pm path android > /dev/null 2>&1 && break; sleep 2; done
  sleep 10; de "dil: $(adb shell getprop persist.sys.locale)"
fi
adb shell "settings put secure immersive_mode_confirmations confirmed; settings put system screen_off_timeout 1800000; svc power stayon true; settings put global window_animation_scale 1; settings put global transition_animation_scale 1; settings put global animator_duration_scale 1; settings put global hidden_api_policy 1; settings put secure stylus_handwriting_enabled 0; input keyevent 82; wm dismiss-keyguard"
adb shell "device_config put activity_manager max_phantom_processes 2147483647" || true
for a in "$APK" "$SURUCU"; do SN=240 adb install -r -g "$a" || { sleep 10; SN=240 adb install -r -g "$a"; } || exit 3; done
de "kuruldu"
# Telefon boyunda sürücünün kenara yakın çekişi sistemin Geri hareketi sayılıyordu: üç düğmeli gezinme açılır.
case "$(adb shell wm size)" in *1080x2340*) adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton || true; sleep 4;; esac
[ "$API" -lt 33 ] || adb shell cmd locale set-app-locales $PKT --user 0 --locales tr-TR
adb shell "wm size; wm density; getprop ro.build.version.release; dumpsys package $PKT | grep -E 'versionName|versionCode'" | tee "$C/cihaz.txt"
lscpu | grep -m1 "Model name" | tee -a "$C/cihaz.txt"
[ -d "$HERE/veri" ] && SN=300 adb push "$HERE/veri" /data/local/tmp/ > /dev/null
# Üstüne güncelleme denemesi: yeni sürüm cihazda hazır bekler, sürücü kurar.
A2=$(ls "$HERE"/../apk2/*.apk 2>/dev/null | head -1)
[ -n "$A2" ] && SN=240 adb push "$A2" /data/local/tmp/apk2.apk > /dev/null
sleep 8
adb logcat -c; adb logcat -G 16M
SN=21000 adb logcat -v time > "$C/logcat.txt" 2>&1 &
LOG=$!
# Nöbetçi: cihaz üç kez üst üste cevap vermezse emülatörün o anki hâli yazılır ve senaryo beklenmeden kesilir.
nobet() {
  local k=0
  while sleep 10; do
    if SN=25 adb shell true > /dev/null 2>&1; then k=0; continue; fi
    k=$((k + 1)); [ $k -lt 3 ] && continue
    { de "CİHAZ CEVAP VERMİYOR"; adb devices; Q=$(pgrep -f qemu-system | head -1); echo "qemu $Q"
      ps -o pid,stat,pcpu,rss,etime -p "$Q"; top -H -b -n1 -p "$Q" | head -25; free -m; df -h /; sudo dmesg | tail -15
      command -v gdb > /dev/null && sudo timeout 60 gdb -p "$Q" -batch -ex "thread apply all bt 5" 2>/dev/null | grep -E "^Thread|^#" | head -150
      ls -la /tmp/android-*/ ; tail -20 "$C/emulator.log"; } > "$C/donma.txt" 2>&1
    pkill -f "shell am instrument"; return
  done
}
nobet & NOB=$!
# Derleme hâli: varsayılan yeni kurulmuş gibi (listesi daha işlenmemiş); speed hepsi derli; gece ise kurulup bir kez
# açılmış ve tabletin gece bakımından geçmiş: APK'nın taşıdığı liste işte o zaman derlenir.
if [ "${DERLE:-}" = gece ]; then
  SN=60 adb shell monkey -p $PKT -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; sleep 25
  adb shell am force-stop $PKT
  SN=600 adb shell cmd package bg-dexopt-job $PKT 2>&1 | tail -3
else
  SN=240 adb shell cmd package compile -m ${DERLE:-speed-profile} -f $PKT > /dev/null 2>&1
fi
SN=60 adb shell "dumpsys package dexopt | grep -A6 '\[$PKT\]'" | tee "$C/derleme.txt" | head -8
de "senaryo başlıyor: $IS ${EK:-}"
B=$(date +%s)
if [ "$IS" = pencereolc ]; then
  A2=$(ls "$HERE"/../apk2/*.apk 2>/dev/null | head -1)
  KEZ=${KEZ:-4} HAL=${EK:-kur,gun,tam} timeout "$SURE" python3 "$HERE/olc_pencere.py" "$C" "$SURUCU" ${A2:+eski="$A2"} yeni="$APK" 2>&1 | tee "$C/sonuc.txt"
elif [ "$IS" = yeniden ]; then
  # Cihazın kendisi yeniden başlar: sürücü yazar ve kapatır, açılınca ikinci sürücü kalanı denetler. Nöbetçi araya girmesin.
  kill $NOB 2>/dev/null
  for t in 0 1 2 3 4 5 6 7; do
    ON=$(adb shell cat /proc/sys/kernel/random/boot_id | tr -d '\r')
    SN=420 adb shell am instrument -w -e is denetim -e bolum yeniden-yaz -e tur $t com.efnotes.tamtest/.Kosucu >> "$C/sonuc.txt" 2>&1
    de "tur $t: kapandı"
    for i in $(seq 1 150); do
      sleep 2
      if ! kill -0 $EMU 2>/dev/null; then
        de "emülatör süreci bitti, aynı diskle yeniden açılıyor"
        emulator -avd tam -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics $EMU_EK $KAMERA >> "$C/emulator.log" 2>&1 &
        EMU=$!; sleep 8
      fi
      SIM=$(SN=10 adb shell cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r')
      [ -n "$SIM" ] && [ "$SIM" != "$ON" ] && [ "$(SN=10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
    done
    de "tur $t: açıldı ($i)"
    adb root > /dev/null; sleep 4; adb wait-for-device; sleep 10
    adb shell "input keyevent 82; wm dismiss-keyguard; settings put system screen_off_timeout 1800000; svc power stayon true"
    # Dil seçimi yeniden başlatınca gidiyor; "önce kaç çizgi vardı" satırı da kesintide sürücünün kendi dosyasından silinebiliyor:
    # o sayı, cihazın diskine hiç dokunmadan, buradaki günlükten geri verilir.
    [ "$API" -lt 33 ] || adb shell cmd locale set-app-locales $PKT --user 0 --locales tr-TR
    ONCE=$(grep -a "\"yeniden-once\",\"i\":$t," "$C/logcat.txt" | tail -1 | sed -E 's/.*"oge":([0-9]+),"ilk":(-?[0-9]+).*/-e once \1 -e ilk \2/')
    SN=21000 adb logcat -v time >> "$C/logcat.txt" 2>&1 &
    SN=420 adb shell am instrument -w -e is denetim -e bolum yeniden-bak -e tur $t $ONCE com.efnotes.tamtest/.Kosucu >> "$C/sonuc.txt" 2>&1
  done
elif [ -n "${IKILI:-}" ]; then
  # Eski (apk2) ve yeni sürüm aynı makinede, aynı emülatörde sırayla ölçülür: makineden makineye değişen hız araya girmez.
  mkdir -p "$C/cihaz"; n=0
  for v in $IKILI; do
    n=$((n + 1)); a=$APK; [ "$v" = eski ] && a=$A2
    # "yeni+sus": aynı sürüm, kişiselleştirmeler açık.
    SUS=; case "$v" in *+sus) SUS="-e sus var";; esac
    SN=240 adb install -r -g "$a" >> "$C/sonuc.txt" 2>&1 || { sleep 10; SN=240 adb install -r -g "$a" >> "$C/sonuc.txt" 2>&1; }
    [ "$API" -lt 33 ] || adb shell cmd locale set-app-locales $PKT --user 0 --locales tr-TR
    SN=240 adb shell cmd package compile -m ${DERLE:-speed-profile} -f $PKT > /dev/null 2>&1; sleep 8
    de "tur $n: $v $(sha256sum "$a" | cut -c1-12)"
    SN="$SURE" adb shell am instrument -w -e is "$IS" ${EK:-} $SUS com.efnotes.tamtest/.Kosucu >> "$C/sonuc.txt" 2>&1
    SN=600 adb pull "/sdcard/Android/data/com.efnotes.tamtest/files/$IS" "$C/cihaz/$n-$v" > /dev/null
    adb shell "rm -rf /sdcard/Android/data/com.efnotes.tamtest/files/$IS"
  done
else
SN="$SURE" adb shell am instrument -w -e is "$IS" ${EK:-} com.efnotes.tamtest/.Kosucu > "$C/sonuc.txt" 2>&1
fi
echo "çıkış $? süre $(( $(date +%s) - B )) sn" | tee -a "$C/sonuc.txt"
kill $NOB 2>/dev/null
[ -f "$C/donma.txt" ] && { de "EMÜLATÖR DONDU"; head -60 "$C/donma.txt"; }
de "toplanıyor"
SN=600 adb pull "/sdcard/Android/data/com.efnotes.tamtest/files" "$C/cihaz" > /dev/null
# Yöntem izleri büyük: yerlerine okunur özetleri kalır.
find "$C/cihaz" -name '*.trace' 2>/dev/null | while read -r f; do ls -la "$f"; timeout 120 python3 "$HERE/metot_oku.py" "$f" $(ls "$HERE"/../esleme/mapping.txt 2>/dev/null) > "${f%.trace}.txt" 2>&1; rm -f "$f"; done
adb shell "logcat -b crash -d" > "$C/cokme.txt"
adb shell "ls -la /data/anr 2>/dev/null" > "$C/anr.txt"
adb shell "dumpsys gfxinfo $PKT" | head -40 > "$C/gfx-son.txt"
kill $LOG 2>/dev/null
grep -E "FATAL EXCEPTION|ANR in|am_anr|Skipped [0-9]+ frames|Process: $PKT" "$C/logcat.txt" | tail -60 > "$C/olaylar.txt"
gzip -9 "$C/logcat.txt"
adb emu kill > /dev/null 2>&1; sleep 3; kill $EMU 2>/dev/null; sleep 2; kill -9 $EMU 2>/dev/null
de "bitti"
tail -5 "$C/sonuc.txt"
exit 0
