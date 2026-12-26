package com.efnotes.tamtest;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;

/** README'nin resimleri: örnek defterlerle (tamtest/vitrin) ekranlar tam boyda çekilir. Ölçmez, denetlemez. */
final class Vitrin extends Ortak {
    private final Kitaplik kit;
    private final Araclar arac;

    Vitrin(Surucu s) { super(s); kit = new Kitaplik(s); arac = new Araclar(s); }

    private void bolum(String hangi, String ad, Runnable r) {
        if (!hangi.equals("hepsi") && !(" " + hangi.replace(',', ' ') + " ").contains(" " + ad + " ")) return;
        try { r.run(); } catch (RuntimeException e) { s.not("vitrin-hata-" + ad, android.util.Log.getStackTraceString(e)); }
        s.dok("son-" + ad);
        s.not("ayakta-" + ad, s.ayakta(ad));
    }

    /** Ekranın kendi boyunda, az sıkıştırılmış resmi. */
    private void cek(String ad) {
        Bitmap b = s.tamResim();
        if (b == null) { s.not("resim-yok", ad); return; }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 94, o);
        b.recycle();
        s.dosya("tam-" + ad + ".jpg", o.toByteArray());
    }

    private boolean dokun(String ad) { boolean v = s.dokunAd(ad, 2500); bekle(700); return v; }

    private boolean pencerede(String ad) {
        if (s.bekle(ad, 6000) == null) { s.not("bulunamadi", ad); return false; }
        bekle(600);
        Surucu.Dugum e = s.sonuncu(ad);
        s.dokun(e.x(), e.y()); bekle(800);
        return true;
    }

    private void menuKapat() { for (int i = 0; i < 5 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(500); } }

    private void ayar(Object... kv) { ayarYaz(kv); s.baslat(true); kitaplikBekle(15000); bekle(900); s.durul(3000); }

    private void kur() {
        hazirla("Orman", "Kitaplar", "Fizik", "Tarifler", "Astronomi", "Müzik", "Gezi", "Botanik");
        s.sh("am force-stop " + Surucu.PKT);
        String st = "/data/user/0/" + Surucu.PKT + "/files/stamps";
        s.sh("su 0 mkdir -p " + st);
        s.sh("su 0 cp -r /data/local/tmp/veri/sticker/. " + st + "/");
        String kim = s.sh("su 0 stat -c %u /data/user/0/" + Surucu.PKT + "/files").trim();
        s.sh("su 0 chown -R " + kim + ":" + kim + " " + st);
        s.sh("su 0 restorecon -R " + st);
        try {
            byte[] f = s.shHam("cat /data/local/tmp/veri/dunya.jpg");
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "dunya.jpg");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            Uri u = s.kendisi.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream o = s.kendisi.getContentResolver().openOutputStream(u)) { o.write(f); }
        } catch (Exception e) { s.not("resim-konamadi", e.toString()); }
        s.baslat(true); kitaplikBekle(15000); s.durul(4000);
    }

    void kos(String b) {
        kur();
        bolum(b, "klasor", this::klasorler);
        bolum(b, "ajanda", this::ajanda);
        bolum(b, "defter", this::defter);
        bolum(b, "sticker", this::sticker);
        bolum(b, "not", this::not);
        bolum(b, "panel", this::panelci);
        bolum(b, "pencere", this::pencereler);
        bolum(b, "gorunum", this::gorunum);
        bolum(b, "koyu", this::koyu);
        bolum(b, "raf", this::raf);
        bolum(b, "yatay", this::yatay);
    }

    // ---- kütüphane ----

    private void klasorler() {
        String[][] k = {{"Dersler", "Mavi"}, {"Projeler", "Turuncu"}, {"Arşiv", "Yeşil"}};
        for (String[] x : k) {
            yeni("Yeni klasör"); bekle(900);
            kit.adYaz(x[0]); dokun(x[1]); pencerede("Oluştur"); bekle(1500);
        }
        for (String[] x : new String[][]{{"Kimya", "Dersler"}, {"Tarih", "Dersler"}, {"Fikirler", "Projeler"}}) s.sh("cp /data/local/tmp/veri/" + x[0] + ".efnotes " + Defter.KLASOR + x[1] + "/" + x[0] + ".efnotes");
        s.baslat(true); kitaplikBekle(15000); s.durul(5000); bekle(2500);
        cek("kutuphane");
        dokun("Yeni"); bekle(900); cek("yeni-menusu"); s.geri(); bekle(900);
        Surucu.Dugum d = kapak("Botanik");
        if (d != null) { s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(1500); cek("basili-tutma"); pencerede("Kapağı düzenle"); s.bekle("Bitti", 9000); bekle(3500); cek("kapagi-duzenle"); s.geri(); bekle(1200); }
        kitapligaDon();
    }

    private void pencereler() {
        kitapligaDon();
        for (String[] x : new String[][]{{"Yeni defter", "yeni-defter"}, {"Ajanda", "yeni-ajanda"}, {"Günlük", "yeni-gunluk"}}) {
            yeni(x[0]); s.bekle("Oluştur", 9000); bekle(3500); cek(x[1]); s.dok(x[1]);
            if (x[1].equals("yeni-defter")) { for (int i = 0; i < 3; i++) { s.kaydir(w / 2, h * .8f, w / 2, h * .45f, 500); bekle(1500); cek("yeni-defter-" + i); } }
            s.geri(); bekle(1200); kitapligaDon();
        }
    }

    private void raf() {
        kitapligaDon();
        for (String t : new String[]{"Liste", "Sütun", "Zaman", "Galeri"}) {
            s.dokunAd("Görünüm seçenekleri", 2500); s.bekle("Sırala", 2500); bekle(600); dokun(t); s.geri(); bekle(2500); cek("raf-" + t);
        }
    }

    // ---- hazır ajanda ve günlük ----

    private void ajanda() {
        for (String tur : new String[]{"Ajanda", "Günlük"}) {
            kitapligaDon(); yeni(tur); s.bekle("Oluştur", 9000); bekle(1500); pencerede("Oluştur");
            if (s.bekle("Kütüphane", 90000) == null) { s.not("olusmadi", tur); continue; }
            bekle(6000); cek(tur + "-0"); s.dok(tur + "-0");
            panel(true);
            s.dokunAd("İçindekiler", 1500); bekle(900);
            Surucu.Dugum ic = s.bul(d -> d.r.top > 125 && Surucu.uyar(d, "İçindekiler")); if (ic != null) { s.dokun(ic.x(), ic.y()); bekle(1500); }
            cek(tur + "-icindekiler"); s.dok(tur + "-icindekiler");
            dokun("Mart"); bekle(3500); cek(tur + "-mart-panel"); panel(false); bekle(1500); cek(tur + "-mart");
            for (int i = 1; i < 6; i++) { ileri(); bekle(2500); cek(tur + "-mart-" + i); }
            kapat(); bekle(1500);
        }
        s.not("dosyalar", s.sh("ls -la " + Defter.KLASOR));
        cek("kutuphane-ajandali");
    }

    // ---- yazım ekranı ----

    private void botanik() { if (defterde() && "Botanik".equals(acik)) { panel(false); menuKapat(); return; } kitapligaDon(); ac("Botanik"); bekle(2500); panel(false); menuKapat(); }

    /** Yaprak parmağın altındayken: her durak ayrı bir çekişle. */
    private void cevirme(String ad, float sag, float ust, float alt, float en) {
        float y0 = alt - (alt - ust) * .06f, x0 = sag - en * .03f;
        float[] yer = {.78f, .56f, .36f, .18f};
        for (int i = 0; i < yer.length; i++) {
            int n = i;
            float x1 = sag - en + en * yer[i], y1 = y0 - (alt - ust) * .05f;
            s.kalkmadan = () -> { bekle(500); cek(ad + "-" + n); };
            s.yol(new float[][]{{x0, y0}, {(x0 + x1) / 2, y0 - 14}, {x1, y1}}, 900, Surucu.PARMAK, 0);
            bekle(2500);
            geriSayfa(); bekle(2200);
        }
    }

    private void defter() {
        ayar("desk_style", "linen");
        botanik(); cek("kapak");
        s.kalkmadan = () -> { bekle(500); cek("kapak-acilirken"); };
        s.yol(new float[][]{{w * .7f, h * .62f}, {w * .5f, h * .6f}, {w * .3f, h * .6f}}, 700, Surucu.PARMAK, 0);
        bekle(3500); cek("yazim-keten");
        cevirme("cevirme", w * .985f, h * .3f, h * .74f, w * .97f);
        cek("cevirme-sonra");
        for (int i = 0; i < 2; i++) { yakin(); bekle(1200); cek("yakin-" + i); }
        sigdir();
        for (String k : new String[]{"Kalem", "Kurşun kalem", "Kesik çizgi", "Kaligrafi", "Sivrilen", "Fosforlu kalem"}) { arac.sec(k); arac(k, "kalem-" + k); }
        for (String[] x : new String[][]{{"Metin", "metin"}, {"Şekil", "sekil"}, {"Bant", "bant"}, {"Cetvel", "cetvel"}, {"Ekle", "ekle"}, {"Defter ayarları", "defter-ayarlari"}}) arac(x[0], x[1]);
        kapat();
    }

    private void arac(String ad, String dosya) {
        Surucu.Dugum d = s.cubukta(ad);
        if (d == null) { s.not("arac-yok", ad); return; }
        s.dokun(d.x(), d.y()); bekle(1500); cek(dosya); s.dok(dosya); menuKapat(); bekle(500);
    }

    // ---- sticker ----

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    private boolean fotograftan() {
        for (int k = 0; k < 3; k++) {
            s.dokunAd("Stickerlar", 2500); bekle(900); s.dokunAd("Fotoğraftan sticker", 2500);
            long son = simdi() + 8000;
            while (simdi() < son && bizde()) bekle(200);
            bekle(3500);
            Surucu.Dugum ilk = null;
            for (Surucu.Dugum x : s.ekran()) if ((x.ad.startsWith("Photo taken") || x.ad.toLowerCase(java.util.Locale.ROOT).contains("fotoğraf çekil")) && x.r.width() > 120) { ilk = x; break; }
            if (ilk == null) for (Surucu.Dugum x : s.ekran()) if (x.tik && x.r.width() > 200 && x.r.width() < 600 && Math.abs(x.r.width() - x.r.height()) < 20) { ilk = x; break; }
            for (int g = 0; g < 3 && ilk != null; g++) { if (!bizde()) s.dokun(ilk.x(), ilk.y()); if (s.bekle("Bitti", 7000) != null) return true; }
            s.dok("secilemedi"); for (int g = 0; g < 4 && !bizde(); g++) { s.geri(); bekle(900); }
        }
        return false;
    }

    private void sticker() {
        ayar("desk_style", "linen");
        kitapligaDon(); ac("Gezi"); bekle(2500); panel(false); ileri(); bekle(3000); ileri(); bekle(3000); cek("gezi-tatlar");
        arac.sec("Kaydır");
        s.dokunAd("Stickerlar", 2500); bekle(2000); cek("sticker-menusu"); s.dok("sticker-menusu");
        for (String p : new String[]{"Doga", "Okul"}) { if (dokun(p)) { bekle(1500); cek("sticker-" + p); s.dok("sticker-" + p); s.geri(); bekle(900); if (!s.var("Fotoğraftan sticker")) { s.dokunAd("Stickerlar", 2500); bekle(1500); } } }
        menuKapat();
        for (int i = 0; i < 3; i++) {
            if (!fotograftan()) { s.not("fotograftan-olmadi", i); break; }
            s.bekle("Önizle", 20000); bekle(4000); cek("fotograftan-" + i); s.dok("fotograftan-" + i);
            if (i == 0) { dokun("Önizle"); bekle(1500); cek("fotograftan-onizle"); }
            // Arka plan modeli ilk kullanımda iner: sonraki denemede hazır olabilir.
            if (i < 2) { s.geri(); bekle(1200); menuKapat(); bekle(60000); }
        }
        pencerede("Bitti"); bekle(4000); cek("sticker-kondu");
        s.kistir(w * .5f, h * .5f, 110, 170, 0, -.5, 0, 0, 800); bekle(1500); cek("sticker-dondu"); s.dok("sticker-dondu");
        kapat();
    }

    // ---- yapışkan not ----

    private void not() {
        ayar("desk_style", "daylight");
        botanik(); ileri(); bekle(3000);
        Surucu.Dugum d = s.cubukta("Yapışkan not"); if (d == null) d = s.cubukta("Not");
        if (d == null) { s.not("not-yok", 1); return; }
        s.dokun(d.x(), d.y()); bekle(1800); cek("not-menusu"); s.dok("not-menusu");
        dokun("Bantlı"); bekle(500); cek("not-menusu-bantli"); menuKapat();
        kapat();
    }

    // ---- yan panel, arama, sayfa görünümü ----

    private void panelci() {
        ayar("desk_style", "plain");
        botanik(); ileri(); bekle(3000);
        panel(true); s.dokunAd("Sayfalar", 1); bekle(500);
        for (String t : new String[]{"Sayfalar", "İçindekiler"}) {
            Surucu.Dugum x = s.bul(d -> d.r.top > 125 && Surucu.uyar(d, t)); if (x != null) s.dokun(x.x(), x.y()); bekle(2500); cek("panel-" + t); s.dok("panel-" + t);
        }
        panel(false);
        Surucu.Dugum a = s.cubukta("Defter ayarları"); if (a != null) { s.dokun(a.x(), a.y()); bekle(1200); }
        for (String t : new String[]{"Kâğıt", "Sayfa görünümü"}) { if (dokun(t)) { bekle(1500); cek("ayar-" + t); s.dok("ayar-" + t); s.geri(); bekle(900); } }
        menuKapat(); kapat();
    }

    // ---- görünüm ----

    private void gorunum() {
        for (String m : new String[]{"oak", "walnut", "felt"}) {
            ayar("desk_style", m, "ui_appearance", "light");
            botanik(); ileri(); bekle(3500); cek("masa-" + m); kapat();
        }
        Ayarlar a = new Ayarlar(s);
        a.ayarlaraGit(); bekle(900); cek("ayarlar"); dokun("Görünüm"); bekle(2500); cek("gorunum"); s.geri(); bekle(700); kitapligaDon();
        for (String y : new String[]{"left", "bottom"}) { ayar("desk_style", "plain", "toolbar_position", y); botanik(); ileri(); bekle(3500); cek("cubuk-" + y); s.baslat(true); }
        ayar("toolbar_position", "top");
    }

    private void koyu() {
        ayar("desk_style", "walnut", "ui_appearance", "dark");
        bekle(1500); cek("koyu-kutuphane");
        botanik(); ileri(); bekle(3500); cek("koyu-defter"); kapat();
        ayar("desk_style", "night"); botanik(); ileri(); bekle(3500); cek("koyu-gece"); kapat();
        ayar("desk_style", "plain", "ui_appearance", "light");
    }

    // ---- yan duran tablet ----

    private void yatay() {
        ayar("desk_style", "linen", "ui_appearance", "light", "toolbar_position", "top");
        s.sh("settings put system accelerometer_rotation 0"); s.sh("settings put system user_rotation 1"); bekle(5000);
        cek("yatay-kutuphane");
        ac("Botanik"); bekle(3500); cek("yatay-kapak");
        s.kaydir(h * .72f, w * .55f, h * .3f, w * .55f, 220); bekle(3500); cek("yatay-yazim"); s.dok("yatay-yazim");
        for (int i = 0; i < 4; i++) {
            int n = i; float x1 = h * new float[]{.68f, .54f, .42f, .3f}[i];
            s.kalkmadan = () -> { bekle(500); cek("yatay-cevirme-" + n); };
            s.yol(new float[][]{{h * .84f, w * .86f}, {(h * .84f + x1) / 2, w * .85f}, {x1, w * .82f}}, 900, Surucu.PARMAK, 0); bekle(2500);
            s.kaydir(h * .3f, w * .55f, h * .72f, w * .55f, 220); bekle(2500);
        }
        cek("yatay-son");
        for (String m : new String[]{"oak", "walnut", "felt"}) {
            ayar("desk_style", m); ac("Botanik"); bekle(3000); s.kaydir(h * .72f, w * .55f, h * .3f, w * .55f, 220); bekle(3500); cek("yatay-" + m); s.baslat(true); kitaplikBekle(15000);
        }
        s.sh("settings put system user_rotation 0"); bekle(3000);
    }
}
