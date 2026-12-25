package com.efnotes.tamtest;

import android.os.SystemClock;
import java.util.List;

/** Bütün ekranları sırayla açar, her birinin öge ağacını ve resmini saklar. */
final class Kesif {
    private final Surucu s;

    private Kesif(Surucu s) { this.s = s; }

    static void kos(Surucu s) { new Kesif(s).git(); }

    private void bir(String ad, Runnable r) {
        try { r.run(); } catch (Throwable t) { s.not("kesif-hata-" + ad, t.toString()); }
        s.durul(1500);
        s.dok(ad);
        s.ayakta(ad);
    }

    private void ac(String ad) { bir(ad, () -> { if (!s.dokunAd(ad, 2500)) s.not("yok", ad); }); }

    private void geri(String ad) { bir(ad, s::geri); }

    private void git() {
        s.not("ekran", s.en + "x" + s.boy + " yogunluk " + s.yog);
        s.not("acilis_ms", s.baslat(true));
        for (int i = 0; i < 14; i++) { s.resim("acilis-" + i); SystemClock.sleep(60); }
        s.durul(4000);
        s.dok("ilk-ekran");
        ac("Uygulama depolamasını kullan");
        SystemClock.sleep(1500);
        s.dok("bos-kitaplik");
        ac("Yeni");
        bir("Yeni defter", () -> { Surucu.Dugum d = s.sonuncu("Yeni defter"); if (d != null) s.dokun(d.x(), d.y()); else s.not("yok", "Yeni defter"); });
        ac("Oluştur");
        SystemClock.sleep(4000);
        s.dok("yeni-defter-acildi");
        float w = s.en, h = s.boy;
        for (int i = 0; i < 3; i++) { final int k = i; bir("cevir-ileri-" + k, () -> { s.kaydir(w * .8f, h * .5f, w * .25f, h * .5f, 180); SystemClock.sleep(900); }); }
        for (String t : new String[]{"Kalem", "Kurşun kalem", "Kesik çizgi", "Kaligrafi", "Hız", "Sivrilen", "Fosforlu kalem", "Silgi", "Stickerlar", "Kaydır", "Seç", "Kement", "Boşluk ekle", "Alıntı al", "Geçici kalem", "Bant", "Şekil", "Cetvel", "Metin", "Metin kutusu", "Resim", "Ekle", "Ara"}) {
            ac(t);
            bir(t + "-ikinci", () -> s.dokunAd(t, 500));
            for (int i = 0; i < 3 && s.menuAcik(); i++) { s.geri(); SystemClock.sleep(500); }
            if (!Ortak.defterMi(s.ekran())) { s.dok("cikti-" + t); defteriAc(); }
        }
        ac("Kalem");
        bir("yazi", () -> { for (int i = 0; i < 5; i++) { float y = h * (.35f + i * .03f); s.kalem(new float[][]{{w * .55f, y}, {w * .62f, y - 20}, {w * .7f, y + 20}, {w * .8f, y}}, 200); SystemClock.sleep(120); } });
        ac("Geri al");
        ac("Yinele");
        bir("yakin", () -> { s.kistir(w / 2, h / 2, 120, 330, 0, 0, 0, 0, 350); SystemClock.sleep(700); });
        bir("uzak", () -> { s.kistir(w / 2, h / 2, 330, 90, 0, 0, 0, 0, 350); SystemClock.sleep(700); });
        ac("Sayfalar");
        ac("Sayfa seçenekleri");
        s.geri();
        for (String t : new String[]{"İçindekiler", "Yer imleri"}) ac(t);
        s.geri();
        SystemClock.sleep(600);
        s.dok("panel-kapandi");
        ac("Ayarlar");
        ac("Defter ayarları");
        s.geri();
        SystemClock.sleep(500);
        s.dok("ayar-sonrasi");
        ac("Kütüphane");
        SystemClock.sleep(1800);
        s.dok("kitaplik-dolu");
        s.not("dosyalar", s.sh("su 0 find /data/media/0/Android/data/" + Surucu.PKT + " /data/data/" + Surucu.PKT + "/files"));
        for (String f : new String[]{"Buyuk500", "Yogun", "Fosfor", "Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3", "Kucuk4", "Kucuk5"})
            s.not("kopya-" + f, s.sh("cp /data/local/tmp/veri/" + f + ".efnotes /sdcard/Android/data/" + Surucu.PKT + "/files/Notes/" + f + ".efnotes"));
        s.not("notlar", s.sh("ls -la /sdcard/Android/data/" + Surucu.PKT + "/files/Notes"));
        s.baslat(true);
        SystemClock.sleep(4000);
        s.durul(4000);
        s.dok("kitaplik-kopyali");
        for (String f : new String[]{"Yogun", "Buyuk500"}) {
            s.kareSifirla();
            ac(f);
            SystemClock.sleep(3500);
            s.not("kare-ac-" + f, s.kareOku().json());
            s.dok(f + "-acik");
            s.kareSifirla();
            for (int i = 0; i < 4; i++) { s.kaydir(w * .8f, h * .5f, w * .25f, h * .5f, 180); SystemClock.sleep(900); }
            s.not("kare-cevir-" + f, s.kareOku().json());
            s.dok(f + "-cevrildi");
            ac("Kütüphane");
            SystemClock.sleep(1800);
        }
        Surucu.Dugum kitap = s.bul(d -> d.tik && d.r.width() > 150 && d.r.height() > 200 && d.r.top > 200);
        if (kitap != null) bir("kitap-uzun-bas", () -> s.uzunBas(kitap.x(), kitap.y()));
        ac("Paylaş");
        s.geri();
        s.geri();
        SystemClock.sleep(500);
        ac("Görünüm seçenekleri");
        geri("gorunum-kapandi");
        ac("Sol menüyü aç");
        for (String t : new String[]{"Favoriler", "Klasörler", "Son açılanlar", "Çöp kutusu", "Bulut", "Ayarlar"}) {
            ac(t);
            if (t.equals("Ayarlar")) break;
            if (t.equals("Çöp kutusu") || t.equals("Bulut")) geri(t + "-geri");
            if (!s.var(sonraki(t))) ac("Sol menüyü aç");
        }
        for (String t : new String[]{"Görünüm", "Araç çubuğu", "Kalem", "Dokunma ve tuşlar", "Defterler", "Yeni defterler", "Metin ve kod", "Kütüphane ve dosyalar", "Bulut", "Cihaz"}) {
            ac(t);
            for (int i = 0; i < 4; i++) {
                Surucu.Dugum k = enBuyukKayan();
                if (k == null) break;
                int[] once = s.kucuk(24, 40);
                final int no = i;
                s.kaydir(k.x(), k.r.top + k.r.height() * .8f, k.x(), k.r.top + k.r.height() * .25f, 350);
                SystemClock.sleep(700);
                if (Surucu.fark(once, s.kucuk(24, 40)) < 0.5) break;
                s.dok(t + "-kay" + no);
            }
            geri(t + "-geri");
        }
        s.dok("ayar-listesi");
        s.not("ayar-dosyasi", s.sh("su 0 cat /data/data/" + Surucu.PKT + "/files/config/settings.json"));
        s.geri();
        SystemClock.sleep(600);
        for (String t : new String[]{"Ajanda", "Günlük", "Yeni klasör", "Yeni tuval", "Hızlı not"}) {
            ac("Yeni");
            ac(t);
            SystemClock.sleep(600);
            s.dok(t + "-pencere");
            if (t.equals("Hızlı not") || t.equals("Yeni tuval")) { s.dokunAd("Oluştur", 600); SystemClock.sleep(3500); s.dok(t + "-acik"); s.dokunAd("Kütüphane", 1500); SystemClock.sleep(1800); s.dok(t + "-sonra"); }
            else { s.geri(); SystemClock.sleep(500); s.geri(); SystemClock.sleep(500); if (s.surec().isEmpty() || !s.sh("dumpsys window").contains("mCurrentFocus=Window") ) s.baslat(false); }
        }
        s.not("bellek", s.bellek());
    }

    private static String sonraki(String t) { return t.equals("Favoriler") ? "Klasörler" : t.equals("Klasörler") ? "Son açılanlar" : t.equals("Son açılanlar") ? "Çöp kutusu" : t.equals("Çöp kutusu") ? "Bulut" : "Ayarlar"; }

    private Surucu.Dugum enBuyukKayan() {
        List<Surucu.Dugum> l = s.hepsi(d -> d.kayar);
        Surucu.Dugum en = null;
        for (Surucu.Dugum d : l) if (en == null || (long) d.r.width() * d.r.height() > (long) en.r.width() * en.r.height()) en = d;
        return en;
    }

    private void defteriAc() {
        if (Surucu.bul(s.ekran(), "Yeni") == null) { s.baslat(false); SystemClock.sleep(2500); if (Ortak.defterMi(s.ekran())) return; }
        Surucu.Dugum k = s.bul(d -> d.tik && d.r.width() > 150 && d.r.height() > 200 && d.r.top > 200);
        if (k != null) { s.dokun(k.x(), k.y()); SystemClock.sleep(3500); }
    }
}
