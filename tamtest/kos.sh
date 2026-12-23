#!/bin/bash
# Emülatörü tablet olarak açar, APK'yı kurar, senaryoyu sürer, sonuçları toplar.
# kos.sh SENARYO UYGULAMA.apk SURUCU.apk ÇIKTI_KLASÖRÜ SÜRE_SN
set -uo pipefail
IS=$1; APK=$2; SURUCU=$3; C=$4; SURE=$5
HERE=$(cd "$(dirname "$0")" && pwd)
PKT=com.efnotes.defter
mkdir -p "$C"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
IMG="system-images;android-34;google_apis;x86_64"
echo no | avdmanager create avd -n tam -k "$IMG" -d pixel_tablet --force > /dev/null
A=$HOME/.android/avd/tam.avd/config.ini; [ -f "$A" ] || A=$HOME/.config/.android/avd/tam.avd/config.ini
sed -i '/^hw.lcd\|^hw.ramSize\|^skin\|^showDeviceFrame\|^hw.initialOrientation\|^disk.dataPartition\|^hw.keyboard/d' "$A"
# Kullanılan tabletin ekranı: 1200x1920, 711 dp genişlik, dik.
cat >> "$A" <<X
hw.lcd.width=1200
hw.lcd.height=1920
hw.lcd.density=270
hw.initialOrientation=portrait
hw.ramSize=6144
hw.keyboard=yes
disk.dataPartition.size=6G
X
emulator -avd tam -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -cores 4 -camera-back none -camera-front none > "$C/emulator.log" 2>&1 &
EMU=$!
timeout 60 adb wait-for-device
for i in $(seq 1 180); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
adb root > /dev/null; sleep 3; adb wait-for-device
adb shell "settings put secure immersive_mode_confirmations confirmed; settings put system screen_off_timeout 1800000; svc power stayon true; settings put global window_animation_scale 1; settings put global transition_animation_scale 1; settings put global animator_duration_scale 1; settings put global hidden_api_policy 1; settings put secure stylus_handwriting_enabled 0; input keyevent 82; wm dismiss-keyguard"
adb shell "device_config put activity_manager max_phantom_processes 2147483647" || true
adb install -r -g "$APK" && adb install -r -g "$SURUCU" || exit 3
adb shell cmd locale set-app-locales $PKT --user 0 --locales tr-TR
adb shell "wm size; wm density; getprop ro.build.version.release; dumpsys package $PKT | grep -E 'versionName|versionCode'" | tee "$C/cihaz.txt"
[ -d "$HERE/veri" ] && adb push "$HERE/veri" /data/local/tmp/ > /dev/null
sleep 8
adb logcat -c; adb logcat -G 16M
adb logcat -v time > "$C/logcat.txt" 2>&1 &
LOG=$!
adb shell cmd package compile -m speed-profile -f $PKT > /dev/null 2>&1
B=$(date +%s)
timeout "$SURE" adb shell am instrument -w -e is "$IS" ${EK:-} com.efnotes.tamtest/.Kosucu > "$C/sonuc.txt" 2>&1
echo "çıkış $? süre $(( $(date +%s) - B )) sn" | tee -a "$C/sonuc.txt"
adb pull "/sdcard/Android/data/com.efnotes.tamtest/files" "$C/cihaz" > /dev/null
adb shell "logcat -b crash -d" > "$C/cokme.txt"
adb shell "ls -la /data/anr 2>/dev/null" > "$C/anr.txt"
adb shell "dumpsys gfxinfo $PKT" | head -40 > "$C/gfx-son.txt"
kill $LOG 2>/dev/null
grep -E "FATAL EXCEPTION|ANR in|am_anr|Skipped [0-9]+ frames|Process: $PKT" "$C/logcat.txt" | tail -60 > "$C/olaylar.txt"
gzip -9 "$C/logcat.txt"
adb emu kill > /dev/null 2>&1; sleep 3; kill $EMU 2>/dev/null
tail -5 "$C/sonuc.txt"
exit 0
