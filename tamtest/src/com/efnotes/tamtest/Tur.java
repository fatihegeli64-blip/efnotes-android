package com.efnotes.tamtest;

import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** Yenilenen ekranların turu: her pencere açılır, resmi çekilir, olması gereken satırlar sayılır. Defter şifresi baştan sona denenir. */
final class Tur extends Ortak {
    private final Vitrin v;
    private final Kitaplik kit;
    private final Ayarlar ay;

    Tur(Surucu s) { super(s); v = new Vitrin(s); kit = new Kitaplik(s); ay = new Ayarlar(s); }

    private void bolum(String hangi, String ad, Runnable r) {
        if (!hangi.equals("hepsi") && !(" " + hangi.replace(',', ' ') + " ").contains(" " + ad + " ")) return;
        try { r.run(); } catch (RuntimeException e) { s.denetle("tur", "hata-" + ad, false, "iz", android.util.Log.getStackTraceString(e)); }
        s.dok("son-" + ad);
        s.ayakta(ad);
    }

    void kos(String b) {
        v.kur(); v.gul();
        bolum(b, "kutuphane", this::kutuphane);
        bolum(b, "pencereler", this::pencereler);
        bolum(b, "cop", this::cop);
        bolum(b, "ayarlar", this::ayarlar);
        bolum(b, "sifre", this::sifre);
        bolum(b, "unuttum", this::unuttum);
    }

    /** Resim ve döküm; [adlar] ekranda yoksa eksikler yazılır. */
    private boolean bak(String ad, String... adlar) {
        bekle(1700); v.cek(ad); s.dok(ad);
        List<Surucu.Dugum> l = s.ekran();
        List<String> yok = new ArrayList<>();
        for (String x : adlar) if (Surucu.bul(l, x) == null) yok.add(x);
        return s.denetle("tur", ad, yok.isEmpty(), "eksik", String.join(", ", yok));
    }

    private boolean bas(String ad, long ms) { Surucu.Dugum d = s.bekle(ad, ms); if (d == null) { s.not("bulunamadi", ad); return false; } bekle(350); d = s.sonuncu(ad); if (d == null) return false; s.dokun(d.x(), d.y()); bekle(900); return true; }

    private boolean tut(String ad) { Surucu.Dugum d = kapak(ad); if (d == null) { s.not("kapak-yok", ad); return false; } s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(1100); return true; }

    // ---- kütüphane ----

    private void kutuphane() {
        // İlk açılışta kapaklar hazırlanır; resim onlar gelince alınır.
        s.durul(6000); bekle(5000); s.durul(4000);
        bak("kutuphane", "Kütüphane", "Favoriler", "Klasörler", "Yeni", "Görünüm Seçenekleri", "Sol Menüyü Aç");
        bas("Yeni", 3000); bak("yeni-menusu", "Hızlı Not", "Defter…", "Ajanda…", "Günlük…", "Tuval", "Klasör…", "PDF İçe Aktar…"); s.geri(); bekle(900);
        for (String[] k : new String[][]{{"Dersler", "Mavi"}, {"Projeler", "Turuncu"}}) {
            yeni("Yeni klasör"); bekle(1200); s.bekle("Oluştur", 9000); bekle(900); s.denetle("tur", "klasor-adi-yazilir-" + k[0], kit.adYaz(k[0])); bas(k[1], 1500); if (k[0].equals("Dersler")) bak("yeni-klasor", "Oluştur", "Vazgeç"); bas("Oluştur", 2000); bekle(2500);
        }
        for (String x : new String[]{"Kimya", "Tarih"}) s.sh("cp /data/local/tmp/veri/" + x + ".efnotes " + Defter.KLASOR + "Dersler/" + x + ".efnotes");
        s.baslat(true); kitaplikBekle(15000); s.durul(5000); bekle(2500);
        bak("klasorlu", "Dersler", "Projeler");
        bas("Sol Menüyü Aç", 2500); bak("sol-menu", "Tüm Defterler", "Son Açılanlar", "Çöp Kutusu", "Bulut", "Ayarlar"); s.geri(); bekle(900); kitapligaDon();
        if (tut("Botanik")) { bak("basili-tut", "Favori", "Taşı", "Paylaş", "Önizleme", "Yeniden Adlandır…", "Kapağı Düzenle…", "Şifre Koy…", "PDF'ye Dönüştür", "Kopyala", "Kes", "Seç", "Çöp Kutusuna Taşı"); bas("Favori", 1500); kitapligaDon(); }
        if (tut("Dersler")) { bak("basili-tut-klasor", "Çöp Kutusuna Taşı"); s.geri(); bekle(700); kitapligaDon(); }
        bas("Favoriler", 1500); bekle(900); bak("favoriler", "Botanik"); bas("Klasörler", 1500); bekle(900); bak("klasorler", "Dersler"); bas("Kütüphane", 1500); bekle(900);
        bas("Görünüm Seçenekleri", 2000); bak("gorunum-menusu", "Galeri", "Liste", "Sütunlar", "Zaman Çizelgesi", "Ad", "Boyut", "Grupla"); s.geri(); bekle(800);
        for (String t : new String[]{"Liste", "Sütunlar", "Zaman Çizelgesi", "Galeri"}) { bas("Görünüm Seçenekleri", 2000); bas(t, 2000); for (int i = 0; i < 2 && s.var("Oluşturma Tarihi"); i++) { s.geri(); bekle(900); } bekle(1500); bak("gorunus-" + t, "Botanik"); }
        bas("Defter veya klasör ara", 2000); bekle(800);
        Surucu.Dugum y = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 3000);
        if (y != null) { s.yaziGir(y, "ki"); bekle(2500); bak("arama", "Kitaplar"); s.yaziGir(y, "zzzz"); bekle(2500); bak("arama-bos"); } else s.denetle("tur", "arama-alani", false);
        bas("Aramayı Bitir", 1500); kitapligaDon();
        if (tut("Fizik")) { bas("Seç", 1500); bekle(700); Surucu.Dugum d = kapak("Gezi"); if (d != null) s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(900); bak("secim", "2 Öğe Seçildi", "Taşı", "Paylaş", "Sil"); bas("Taşı", 1500); bekle(900); bak("klasore-tasi", "Dersler"); s.geri(); bekle(900); }
        kitapligaDon();
    }

    // ---- pencereler ----

    private void pencereler() {
        kitapligaDon();
        yeni("Yeni defter"); s.bekle("Oluştur", 9000); bekle(3000); bak("yeni-defter", "Oluştur", "Süslü Kâğıtlar"); s.kaydir(w / 2, h * .75f, w / 2, h * .4f, 500); bekle(1200); bak("yeni-defter-alt", "Sayfa Sayısı", "Tüm Şablonlar");
        if (bas("Tüm Şablonlar", 2000)) { bekle(1500); bak("tum-sablonlar"); s.geri(); bekle(900); }
        for (int i = 0; i < 2; i++) { s.kaydir(w / 2, h * .75f, w / 2, h * .4f, 500); bekle(1200); v.cek("yeni-defter-" + i); }
        kitapligaDon();
        for (String t : new String[]{"Ajanda", "Günlük"}) { yeni(t); s.bekle("Oluştur", 9000); bekle(3000); bak("yeni-" + t, "Oluştur", "Kapak Rengi"); s.kaydir(w / 2, h * .75f, w / 2, h * .4f, 500); bekle(1200); v.cek("yeni-" + t + "-alt"); kitapligaDon(); }
        if (tut("Botanik")) { bas("Kapağı Düzenle…", 1500); s.bekle("Bitti", 9000); bekle(3000); bak("kapagi-duzenle", "Bitti", "Kapaklar"); kitapligaDon(); }
        if (tut("Botanik")) { bas("Önizleme", 1500); bekle(2500); bak("onizleme", "Aç", "Paylaş"); s.geri(); bekle(800); kitapligaDon(); }
        if (tut("Botanik")) { bas("Yeniden Adlandır…", 1500); bekle(1200); bak("adlandir", "Kaydet", "Vazgeç"); kitapligaDon(); }
    }

    private void cop() {
        for (String x : new String[]{"Tarifler", "Orman"}) { kitapligaDon(); if (tut(x)) { s.bekle("Çöp Kutusuna Taşı", 5000); s.dok("cop-menusu-" + x); bas("Çöp Kutusuna Taşı", 1500); for (long son = simdi() + 6000; s.sh("ls " + Defter.KLASOR).contains(x + ".efnotes") && simdi() < son; ) bekle(300); bekle(900); } }
        bas("Sol Menüyü Aç", 2500); bas("Çöp Kutusu", 2000); bekle(2000);
        bak("cop", "Tarifler", "Orman", "Boşalt");
        if (bas("Boşalt", 1500)) { bekle(700); bak("cop-bosalt", "Vazgeç"); bas("Vazgeç", 1500); }
        Surucu.Dugum d = s.bul("Orman"); if (d != null) { s.dokun(d.x(), d.y()); bekle(1100); bak("cop-satir", "Geri Yükle"); bas("Geri Yükle", 1500); bekle(2000); }
        s.denetle("tur", "cop-geri-yukle", s.sh("ls " + Defter.KLASOR).contains("Orman.efnotes"));
        kitapligaDon();
    }

    // ---- ayarlar ----

    private void ayarlar() {
        kitapligaDon(); bas("Sol Menüyü Aç", 2500); bas("Ayarlar", 2000); bekle(1500);
        bak("ayarlar", "Görünüm", "Araç Çubuğu", "Kalem", "Dokunma ve Tuşlar", "Defterler", "Yeni Defterler", "Metin ve Kod", "Defter Şifresi", "Kütüphane ve Dosyalar", "Cihaz", "Hakkında");
        for (String p : new String[]{"Görünüm", "Araç Çubuğu", "Kalem", "Dokunma ve Tuşlar", "Defterler", "Yeni Defterler", "Metin ve Kod", "Defter Şifresi", "Kütüphane ve Dosyalar", "Google Drive", "Cihaz", "Hakkında"}) {
            Surucu.Dugum d = s.bul(x -> x.r.centerX() < w * .42f && (Surucu.uyar(x, p) || Surucu.uyarGevsek(x, p)));
            if (d == null) { s.denetle("tur", "ayar-satiri-" + p, false); continue; }
            s.dokun(d.x(), d.y()); bekle(1600); bak("ayar-" + p);
            Surucu.Dugum k = null; for (Surucu.Dugum x : s.hepsi(x -> x.kayar && x.r.centerX() > w * .5f)) if (k == null || x.r.height() > k.r.height()) k = x;
            if (k != null) { s.kaydir(k.x(), k.r.bottom - 160, k.x(), k.r.top + 160, 500); bekle(1300); v.cek("ayar-" + p + "-alt"); }
        }
        altSayfa("Hakkında", "Gizlilik", "Defter Şifresi", "Mikrofon");
        altSayfa("Hakkında", "Lisanslar");
        altSayfa("Araç Çubuğu", "Defter Araç Çubuğu", "Grup Ekle");
        altSayfa("Araç Çubuğu", "Tuval Araç Çubuğu", "Grup Ekle");
        s.denetle("tur", "ayarlar-hala-acik", s.var("Dokunma ve Tuşlar"));
        kitapligaDon();
    }

    private void altSayfa(String p, String alt, String... adlar) {
        Surucu.Dugum d = s.bul(x -> x.r.centerX() < w * .42f && Surucu.uyar(x, p)); if (d != null) { s.dokun(d.x(), d.y()); bekle(1200); }
        d = s.bul(x -> x.r.centerX() > w * .42f && Surucu.uyar(x, alt));
        if (d == null) { s.denetle("tur", "alt-sayfa-" + alt, false); return; }
        s.dokun(d.x(), d.y()); bekle(1800); v.cek("alt-" + alt + "-bas");
        // Aranan ad sayfanın sonundaysa oraya inilir.
        for (int i = 0; i < 10 && adlar.length > 0 && !s.var(adlar[adlar.length - 1]); i++) { s.kaydir(w * .7f, h * .75f, w * .7f, h * .35f, 350); bekle(700); }
        bak("alt-" + alt, adlar);
        Surucu.Dugum g = s.bul(x -> x.r.centerX() > w * .3f && Surucu.uyar(x, "Geri")); if (g != null) s.dokun(g.x(), g.y()); else s.geri(); bekle(1000);
    }

    // ---- defter şifresi ----

    private boolean rakam(char c) {
        Surucu.Dugum e = null;
        // Tuşun kendisi adsızdır; okunan, ortasındaki rakamdır. Kilit penceresi ekranın ortasında, kapaklardaki sayılar onun altındadır: en son çizilen alınır.
        for (Surucu.Dugum d : s.ekran()) if (d.yazi.equals(String.valueOf(c))) e = d;
        if (e == null) { s.not("tus-yok", String.valueOf(c)); return false; }
        s.dokun(e.x(), e.y()); bekle(160);
        return true;
    }

    private void tusla(String kod) { for (char c : kod.toCharArray()) rakam(c); bekle(1100); }

    private boolean soruyor() { return s.var("Son Rakamı Sil"); }

    /** Yavaş ekranda pencerenin gelmesi beklenir. */
    private boolean sorana() { return s.bekle("Son Rakamı Sil", 5000) != null; }

    private boolean kilitli(String ad) {
        Surucu.Dugum k = kapak(ad); if (k == null) return false;
        // Rozet kapağın sağ alt köşesinde, adın hemen üstündedir; komşu kitabınki sayılmaz.
        boolean yazi = k.r.height() < 120;
        for (Surucu.Dugum d : s.ekran()) if (d.ad.contains("Şifreli") || d.yazi.contains("Şifreli")) {
            if (!yazi && k.r.contains(d.x(), d.y())) return true;
            if (yazi && k.y() - d.y() > 0 && k.y() - d.y() < 260 && d.x() - k.x() > -60 && d.x() - k.x() < 230) return true;
        }
        return false;
    }

    private void kapaga(String ad) { Surucu.Dugum d = kapak(ad); if (d != null) s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(1500); }

    private boolean de(String ad, boolean tamam, Object... ek) { return s.denetle("sifre", ad, tamam, ek); }

    private void sifre() {
        kitapligaDon();
        String once = s.sh("md5sum " + Defter.KLASOR + "Botanik.efnotes");
        if (!tut("Botanik") || !bas("Şifre Koy…", 2000)) { de("menude-sifre-koy", false); return; }
        de("menude-sifre-koy", true); v.cek("sifre-1-belirle"); s.dok("sifre-belirle");
        de("belirle-penceresi", s.var("Şifre Belirle") && s.var("4 rakam gir") && soruyor());
        tusla("1234"); de("ikinci-kez-sorar", s.var("Bir kez daha gir")); v.cek("sifre-2-yine");
        tusla("1235"); de("farkliysa-soyler", s.var("Şifreler aynı değil, baştan gir")); v.cek("sifre-3-farkli");
        tusla("1234"); tusla("1234"); bekle(900);
        de("kilit-kondu", !soruyor() && kilitli("Botanik")); v.cek("sifre-4-kilitli"); s.dok("sifre-kilitli");
        de("dosya-degismedi", once.equals(s.sh("md5sum " + Defter.KLASOR + "Botanik.efnotes")));
        String f = s.sh("su 0 cat /data/user/0/" + Surucu.PKT + "/files/config/locks.json");
        de("sifre-acik-yazilmadi", f.contains("{") && !f.contains("1234"), "boy", f.length());

        kapaga("Botanik"); de("acarken-sorar", soruyor() && !defterde()); v.cek("sifre-5-ac"); s.dok("sifre-ac");
        tusla("9999"); v.cek("sifre-6-yanlis"); de("yanlis-acmaz", soruyor() && !defterde());
        bekle(700); tusla("1234"); de("dogru-acar", defterBekle(20000)); bekle(2500); v.cek("sifre-7-acildi");
        kapat(); bekle(1500);
        kapaga("Botanik"); de("cikinca-yeniden-kilitli", soruyor());
        Surucu.Dugum x = s.sonuncu("Kapat"); if (x != null) s.dokun(x.x(), x.y()); else s.geri(); bekle(1200);
        de("vazgecince-kutuphane", kitaplikta() && !soruyor());

        for (String[] q : new String[][]{{"Önizleme", "Önizleme"}, {"Paylaş", "Paylaş"}, {"PDF'ye Dönüştür", "pdf"}, {"Çöp Kutusuna Taşı", "sil"}, {"Şifreyi Kaldır…", "kaldir"}}) {
            kitapligaDon(); if (!tut("Botanik")) break; bas(q[0], 1500); bekle(700); boolean so = q[0].equals("Paylaş") ? soruyor() : sorana();
            if (q[0].equals("Paylaş") && !so) { v.cek("sifre-paylas"); so = bas("Efnotes Dosyası Gönder", 1500) && sorana(); }
            de("once-sorar-" + q[1], so); if (so) { s.geri(); bekle(900); }
        }
        de("silinmedi", s.sh("ls " + Defter.KLASOR).contains("Botanik.efnotes"));
        kitapligaDon();
        if (tut("Botanik")) { bas("Yeniden Adlandır…", 1500); bekle(900); kit.adYaz("Bitkiler"); kit.onay("Kaydet"); bekle(3000); de("adi-degisince-kilitli", kilitli("Bitkiler")); }
        kitapligaDon();
        if (tut("Bitkiler")) { bas("Yeniden Adlandır…", 1500); bekle(900); kit.adYaz("Botanik"); kit.onay("Kaydet"); bekle(3000); }

        // Uygulamadan kısa çıkınca sormaz, bir dakikayı geçince örter ve sorar.
        kitapligaDon(); kapaga("Botanik"); tusla("1234"); defterBekle(20000); bekle(2500);
        s.tus(KeyEvent.KEYCODE_HOME); bekle(8000); s.baslat(false); bekle(2500); de("kisa-cikista-sormaz", !soruyor() && defterde());
        s.tus(KeyEvent.KEYCODE_HOME); bekle(66000); s.baslat(false); bekle(2500);
        de("uzun-cikista-orter", soruyor()); v.cek("sifre-8-ortulu"); s.dok("sifre-ortulu");
        tusla("1234"); bekle(1500); de("ortu-kalkar", !soruyor() && defterde()); v.cek("sifre-9-ortu-kalkti");
        // Uygulama kapanıp açılınca açık kalmış sekme şifresiz görünmez; vazgeçince sekme kaybolmaz.
        s.baslat(true); bekle(7000); v.cek("sifre-10-yeniden"); s.dok("sifre-yeniden");
        de("yeniden-acilista-acik-degil", soruyor() || kitaplikta());
        if (soruyor()) { s.geri(); bekle(1500); }
        kitapligaDon();

        // Kopyası da kilitlidir.
        if (tut("Botanik")) { bas("Kopyala", 1500); bekle(900); if (!bas("1 öğeyi buraya yapıştır", 2000)) s.dok("yapistir-yok"); bekle(4000); String l = s.sh("ls " + Defter.KLASOR); String kop = null; for (String z : l.split("\n")) if (z.startsWith("Botanik") && !z.trim().equals("Botanik.efnotes")) kop = z.trim().replace(".efnotes", ""); de("kopya-kilitli", kop != null && kilitli(kop), "kopya", kop); v.cek("sifre-11-kopya"); }

        // İkinci defter: şifre bir kez konmuşsa yeniden sorulmaz.
        kitapligaDon(); if (tut("Fizik")) { bas("Şifre Koy", 1500); bekle(900); de("ikinci-defter-hemen", !soruyor() && kilitli("Fizik")); }

        // Ayarlar: değiştir, listeden kaldır.
        bas("Sol Menüyü Aç", 2500); bas("Ayarlar", 2000); bekle(1200);
        Surucu.Dugum d = s.bul(z -> z.r.centerX() < w * .42f && Surucu.uyar(z, "Defter Şifresi")); if (d != null) s.dokun(d.x(), d.y()); bekle(1500);
        bak("sifre-12-ayar", "Şifreyi Değiştir", "Şifreli Defterler", "Fizik", "Kaldır");
        bas("Şifreyi Değiştir", 1500); de("degistirirken-eskiyi-sorar", s.bekle("Şimdiki şifreni gir", 5000) != null); tusla("1234"); de("yenisini-ister", s.var("Yeni şifreni gir")); v.cek("sifre-13-degistir"); tusla("5678"); tusla("5678"); bekle(900); de("degisti", !soruyor());
        Surucu.Dugum fz = s.bul(z -> z.r.centerX() > w * .42f && Surucu.uyar(z, "Fizik")), ka = null;
        if (fz != null) for (Surucu.Dugum z : s.ekran()) if (Surucu.uyar(z, "Kaldır") && Math.abs(z.y() - fz.y()) < 50) ka = z;
        if (ka != null) { s.dokun(ka.x(), ka.y()); bekle(700); de("kaldirirken-sorar", sorana()); tusla("5678"); bekle(900); de("listeden-kalkti", s.bul(z -> z.r.centerX() > w * .42f && Surucu.uyar(z, "Fizik")) == null); v.cek("sifre-14-kaldirildi"); } else de("kaldir-dugmesi", false);
        kitapligaDon(); de("rozet-gitti", !kilitli("Fizik")); kapaga("Fizik"); de("kilitsiz-hemen-acilir", defterBekle(20000)); bekle(1500); kapat(); bekle(1200);
        kapaga("Botanik"); tusla("1234"); bekle(700); de("eski-sifre-acmaz", soruyor() && !defterde()); tusla("5678"); de("yeni-sifre-acar", defterBekle(20000)); bekle(1500); kapat(); bekle(1200);

        // Beş yanlışta bekletir.
        kapaga("Botanik"); for (int i = 0; i < 5; i++) { tusla("0000"); bekle(600); }
        de("bes-yanlista-bekletir", s.bul(z -> z.yazi.contains("saniye sonra")) != null); v.cek("sifre-15-bekle"); s.dok("sifre-bekle");
        bekle(31000); tusla("5678"); de("bekleyince-acilir", defterBekle(20000)); kapat(); bekle(1200);
    }

    /** Ekran kilidi yokken ve varken "Şifremi Unuttum". */
    private void unuttum() {
        kitapligaDon();
        if (!kilitli("Müzik")) { tut("Müzik"); if (s.var("Şifre Koy…")) { bas("Şifre Koy…", 1500); tusla("1234"); tusla("1234"); } else bas("Şifre Koy", 1500); bekle(1200); }
        kapaga("Müzik"); bas("Şifremi Unuttum", 1500); de("ekran-kilidi-ister", s.var("Önce cihaza ekran kilidi koy")); v.cek("unuttum-kilitsiz"); s.geri(); bekle(900);
        s.not("pin", s.sh("locksettings set-pin 1111")); bekle(1500);
        kapaga("Müzik"); bas("Şifremi Unuttum", 1500); bekle(3000); s.dok("unuttum-sistem");
        s.sh("input text 1111"); bekle(700); s.tus(KeyEvent.KEYCODE_ENTER); bekle(3500);
        de("ekran-kilidiyle-yenisi", s.var("Şifre Belirle") && soruyor()); v.cek("unuttum-yeni");
        tusla("2468"); tusla("2468"); bekle(1500);
        // Yeni şifre, istenen defteri de açar.
        de("yeniyle-acildi", defterBekle(20000)); if (defterde()) kapat(); bekle(1200); kitapligaDon();
        kapaga("Müzik"); tusla("2468"); de("yeni-sifre-gecerli", defterBekle(20000)); if (defterde()) kapat();
        s.not("pin", s.sh("locksettings clear --old 1111"));
    }
}
