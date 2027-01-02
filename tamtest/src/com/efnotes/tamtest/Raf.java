package com.efnotes.tamtest;

import java.util.List;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Yenilenen kitaplık: basılı tutma menüsü, Paylaş, Görünüm, arama, taşı, adlandır, önizleme, çoklu seçim, klasör rengi ve
 * kapağı düzenle. Bölümler: menu, gorunum, klasor, secim, kapak, ajanda, iz.
 */
final class Raf extends Ortak {
    private static final String B = "raf";
    private final Ek ek;
    private final Kitaplik kit;

    Raf(Surucu s) { super(s); ek = new Ek(s); kit = new Kitaplik(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    void kos(String bolum) {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3");
        if (bolum.contains("copgeri")) { bolum("copgeri", this::copTekrar); bolum("copsoz", this::copSoz); }
        if (bolum.contains("menu")) bolum("menu", this::menu);
        if (bolum.contains("gorunum")) bolum("gorunum", this::gorunum);
        if (bolum.contains("klasor")) bolum("klasor", this::klasor);
        // Klasör bölümü defterlerden ikisini klasöre taşır; sonrakiler dördünü de rafta ister.
        if (bolum.contains("klasor")) hazirla("Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3");
        if (bolum.contains("secim")) bolum("secim", this::secim);
        if (bolum.contains("kapak")) bolum("kapak", this::kapakDuzenle);
        if (bolum.contains("renk")) bolum("renk", this::renk);
        if (bolum.contains("nokta")) bolum("nokta", this::nokta);
        if (bolum.contains("ajanda")) bolum("ajanda", this::ajanda);
        if (bolum.contains("iz")) bolum("iz", this::iz);
        s.not("bellek", s.bellek());
    }

    private void bolum(String ad, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "hata", String.valueOf(e), "yer", e.getStackTrace().length > 0 ? String.valueOf(e.getStackTrace()[0]) : ""); }
        de(ad + "-ayakta", s.ayakta(ad));
    }

    private boolean bek(java.util.function.BooleanSupplier b, long ms) { long son = simdi() + ms; do { if (b.getAsBoolean()) return true; bekle(80); } while (simdi() < son); return false; }

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    private void olc(String ad, Runnable ac) {
        s.kareSifirla();
        long t = simdi();
        ac.run(); bekle(900);
        Surucu.Kare k = s.kareOku();
        s.yaz(Surucu.j("tur", "kare", "ne", ad, "uiEn", k.uiEn, "ui33", k.yavas33, "kare", k.kare, "uzunlar", k.uzunlar(t)));
        s.dok(ad);
    }

    private boolean dokun(String ad) { boolean v = s.dokunAd(ad, 2500); bekle(600); return v; }

    /** Adı taşıyan düğümlerin en son çizileni, yeri durulunca: açık pencerenin düğmesi. */
    private boolean pencerede(String ad) {
        Surucu.Dugum e = s.bekle(l -> { Surucu.Dugum x = null; for (Surucu.Dugum d : l) if (Surucu.uyar(d, ad)) x = d; return x != null ? x : Surucu.YENI.containsKey(ad) ? Surucu.bul(l, ad) : null; }, 6000);
        for (int i = 0; i < 12 && e != null; i++) { bekle(300); Surucu.Dugum y = s.sonuncu(ad); if (y == null || y.r.equals(e.r)) break; e = y; }
        if (e == null) { s.not("bulunamadi", ad); return false; }
        s.dokun(e.x(), e.y()); bekle(700);
        return true;
    }

    private String olmayan(String... adlar) { StringBuilder b = new StringBuilder(); for (String a : adlar) if (!s.var(a)) b.append(a).append("; "); return b.toString(); }

    private void taban() { for (int i = 0; i < 5 && !(kitaplikta() && !s.var("Birden çok seç") && !s.var("Vazgeç") && !s.var("Grupla") && !s.var("PDF Gönder")); i++) { s.geri(); bekle(700); if (!bizde()) { s.baslat(false); bekle(900); } } if (!kitaplikta()) kitapligaDon(); }

    private void tut(String ad) { taban(); Surucu.Dugum d = kapak(ad); if (d != null) s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); s.bekle("Birden çok seç", 3000); bekle(300); }

    // ---- basılı tutma menüsü, paylaş, adlandır, önizleme ----

    private static final String[] YOL = {"Efnotes Dosyası Gönder", "PDF Gönder", "Efnotes Dosyasını Kaydet", "PDF Olarak Kaydet"};

    private void menu() {
        olc("menu-defter", () -> tut("Kucuk1"));
        String yok = olmayan("Favori", "Adlandır", "Taşı", "Paylaş", "Önizleme", "Kapağı düzenle", "PDF'ye dönüştür", "Kopyala", "Kes", "Birden çok seç", "Çöp kutusuna taşı");
        de("defter-menusu", yok.isEmpty() && !s.var("Renk ver") && !s.var("Renk"), "olmayan", yok);
        // Paylaş menünün içinde açılır; ilk Geri menüye döner, ikincisi kapatır.
        olc("menu-paylas", () -> s.dokunAd("Paylaş", 1500));
        yok = olmayan(YOL);
        de("paylas-sayfasi", yok.isEmpty(), "olmayan", yok);
        s.geri();
        boolean don = bek(() -> s.var("Birden çok seç"), 3000); bekle(300);
        s.geri(); bekle(900);
        de("paylas-geri-menuye", don && !s.var("Birden çok seç") && kitaplikta());
        for (int i = 0; i < 4; i++) {
            tut("Kucuk1"); s.dokunAd("Paylaş", 1500); bekle(700);
            Surucu.Dugum sec = s.bul(YOL[i]);
            if (sec == null) { de("paylas-" + i, false); continue; }
            s.dokun(sec.x(), sec.y());
            boolean cikti = bek(() -> !bizde(), 15000);
            bekle(900); s.resim("paylas-disari-" + i);
            for (int g = 0; g < 6 && !bizde(); g++) { s.geri(); bekle(900); }
            de("paylas-disari-" + i, cikti && s.ayakta("paylas"));
        }
        // Favori: yıldız menüden konur ve kalkar, uygulama yeniden açılınca durur.
        tut("Kucuk1"); dokun("Favori");
        s.baslat(true); kitaplikBekle(15000); s.durul(3000);
        s.dokunAd("Sol menüyü aç", 2500); bekle(700); s.dokunAd("Favoriler", 2000); bekle(1500);
        de("favori-konur", s.var("Kucuk1") && !s.var("Kucuk2"));
        // Yıldızlı kitabın rozeti de "Favori" der: menününki en son çizilendir.
        tut("Kucuk1"); pencerede("Favori"); bekle(500);
        de("favori-kalkar", bek(() -> !s.var("Kucuk1"), 3000));
        s.baslat(true); kitaplikBekle(15000); s.durul(3000);
        // Adlandır: alan adla dolu gelir, Kaydet yazar.
        long iz = Defter.oku(s, "Kucuk1").parmakIzi();
        tut("Kucuk1"); s.dokunAd("Adlandır", 1500); bekle(1200);
        s.dok("adlandir");
        Surucu.Dugum y = s.bul(d -> d.yazilir);
        boolean dolu = y != null && y.yazi.equals("Kucuk1");
        kit.adYaz("Yeni ad ğüş");
        pencerede("Kaydet"); bekle(1500);
        Defter n = Defter.oku(s, "Yeni ad ğüş");
        de("adlandirilir", dolu && n.hata == null && n.parmakIzi() == iz && s.bekle("Yeni ad ğüş", 3000) != null && !s.var("Kucuk1"), "hata", n.hata);
        // Sonraki bölümler defteri eski adıyla arar: ad geri konur.
        tut("Yeni ad ğüş"); s.dokunAd("Adlandır", 1500); bekle(1200); kit.adYaz("Kucuk1"); pencerede("Kaydet"); bekle(1500);
        de("ad-geri-konur", Defter.oku(s, "Kucuk1").hata == null && Defter.oku(s, "Kucuk1").parmakIzi() == iz);
        // Önizleme: bilgiler, sayfa şeridi, dört düğme, Aç.
        olc("onizleme", () -> { tut("Kucuk2"); s.dokunAd("Önizleme", 1500); bekle(2500); });
        yok = olmayan("Değiştirilme", "Oluşturulma", "Boyut", "Favori", "Paylaş", "Yan Yana Aç", "Taşı", "Aç");
        de("onizleme", yok.isEmpty(), "olmayan", yok);
        s.geri(); bekle(900);
        de("onizleme-geri-kapanir", kitaplikta() && !s.var("Yan Yana Aç"));
        tut("Kucuk2"); s.dokunAd("Önizleme", 1500); bekle(1800);
        pencerede("Aç");
        de("onizlemeden-acilir", defterBekle(20000));
        bekle(1500); kapat(); bekle(900);
        // Çöp ve geri al.
        tut("Kucuk3"); dokun("Çöp kutusuna taşı"); bekle(900);
        boolean gitti = Defter.oku(s, "Kucuk3").hata != null;
        // Alttaki "Geri al" yazısı sıradaki defterin menüsünü örtmez, menü kapanınca geri gelir.
        tut("Kucuk2"); s.dok("cop-sonrasi-menu");
        boolean acikta = s.var("Çöp kutusuna taşı") && !s.var("Geri al");
        s.geri(); bekle(700);
        de("cop-sonrasi-menu-ortulmez", acikta && s.bekle("Geri al", 2500) != null && kitaplikta(), "acikta", acikta);
        s.dokunAd("Geri al", 2500); bekle(1200);
        de("cop-ve-geri-al", gitti && Defter.oku(s, "Kucuk3").hata == null);
    }

    // ---- Görünüm ve arama ----

    private void gorunumAc() { taban(); s.dokunAd("Görünüm seçenekleri", 2000); s.bekle("Grupla", 2500); bekle(500); }

    /** Sıra, menünün içinden seçilir; seçili olana bir daha basınca yönü döner. [yon] yazana kadar basılır. */
    private void siraSec(String ad, String yon) { for (int i = 0; i < 3; i++) { gorunumAcikKalsin(); if (i > 0 && s.var(yon)) break; pencerede(ad); bekle(500); } s.dok("sira-" + ad); taban(); bekle(500); }

    private void gorunum() {
        olc("gorunum", this::gorunumAc);
        String yok = olmayan("Galeri", "Liste", "Sütunlar", "Zaman Çizelgesi", "Değiştirme Tarihi", "Oluşturma Tarihi", "Ad", "Boyut", "Seç", "Grupla", "Kapak Boyutu", "Her Klasörde Bu Görünüm", "Ana Klasör");
        de("gorunum-menusu", yok.isEmpty() && !s.var("Izgara"), "olmayan", yok);
        // Menü açıkken arkadaki kitaplık seçilen düzene geçer.
        for (String a : new String[]{"Liste", "Sütunlar", "Zaman Çizelgesi", "Galeri"}) {
            gorunumAcikKalsin();
            boolean v = dokun(a); bekle(900);
            s.dok("duzen-" + a);
            taban(); bekle(600);
            s.resim("duzen-" + a + "-raf");
            de("duzen-" + a, v && s.ayakta("duzen-" + a) && (a.startsWith("Zaman") || s.var("Kucuk0")));
        }
        siraSec("Ad", "Z'den A'ya");
        de("siralama-z-a", String.join(" ", kit.sira()).equals("Kucuk3 Kucuk2 Kucuk1 Kucuk0"), "sira", String.join(" ", kit.sira()));
        s.baslat(true); kitaplikBekle(15000); s.durul(3000);
        de("siralama-kalir", String.join(" ", kit.sira()).equals("Kucuk3 Kucuk2 Kucuk1 Kucuk0"), "sira", String.join(" ", kit.sira()));
        gorunumAc(); dokun("Ana klasör"); s.dok("ana-klasor");
        de("ana-klasor-sayfasi", s.var("Başka klasör seç") && s.var("Bağlantıyı kaldır"));
        s.geri(); boolean ust = bek(() -> s.var("Grupla"), 2500); bekle(300); s.geri(); bekle(700);
        de("ana-klasor-geri", ust && kitaplikta());
        siraSec("Değiştirme Tarihi", "Önce Yeni");
        // Arama.
        olc("arama", () -> s.dokunAd("Defter veya klasör ara", 2000));
        yok = olmayan("Tümü", "Defter", "PDF", "Tuval", "Favori");
        Surucu.Dugum y = s.bul(d -> d.yazilir);
        if (y != null) s.yaziGir(y, "kucuk2");
        bekle(1500); s.dok("arama-sonuc");
        de("arama", yok.isEmpty() && y != null && s.var("Kucuk2") && !s.var("Kucuk0"), "olmayan", yok);
        dokun("Tuval"); s.dok("arama-tuval");
        de("arama-suzgec", s.bul(d -> !d.yazilir && d.yazi.equals("Kucuk2")) == null);
        dokun("Tümü"); boolean geldi = s.bekle("Kucuk2", 2500) != null;
        dokun("Aramayı Bitir"); bekle(700);
        de("arama-kapanir", geldi && s.var("Kucuk0") && s.var("Kucuk2") && kitaplikta());
    }

    private void gorunumAcikKalsin() { if (!s.var("Grupla")) gorunumAc(); }

    // ---- klasör, renk, taşı ----

    private void klasor() {
        taban(); dokun("Yeni"); dokun("Yeni klasör"); bekle(700);
        s.dok("yeni-klasor");
        boolean ad = kit.adYaz("Dersler");
        dokun("Mavi"); pencerede("Oluştur"); bekle(1200);
        s.dok("klasor-olustu");
        de("klasor-olusur", ad && s.sh("ls " + Defter.KLASOR).contains("Dersler") && s.var("Dersler"));
        int[] once = sayfaResmi();
        tut("Dersler"); s.dok("menu-klasor");
        String yok = olmayan("Adlandır", "Taşı", "Turuncu", "Başka Renk", "PDF Kaydet", "Kopyala", "Kes", "Çöp kutusuna taşı");
        de("klasor-menusu", yok.isEmpty() && !s.var("Kapağı düzenle"), "olmayan", yok);
        boolean r = s.dokunAd("Turuncu", 1500); bekle(900); s.dok("klasor-rengi-secildi");
        de("klasor-rengi-menu-kalir", r && s.var("Başka renk"));
        s.geri(); bekle(1200);
        int[] sonra = sayfaResmi();
        s.resim("klasor-turuncu");
        s.baslat(true); kitaplikBekle(15000); s.durul(3000); bekle(1500);
        int[] yeniden = sayfaResmi();
        s.resim("klasor-turuncu-yeniden");
        de("klasor-rengi", Surucu.fark(once, sonra) > .4 && Surucu.fark(sonra, yeniden) < Surucu.fark(once, sonra), "degisen", Surucu.fark(once, sonra), "yeniden", Surucu.fark(sonra, yeniden));
        // Taşı: klasöre gir, içinde yeni klasör aç, buraya taşı.
        olc("tasi", () -> { tut("Kucuk1"); s.dokunAd("Taşı", 1500); bekle(900); });
        boolean kok = s.var("Buraya taşı") && s.var("Yeni klasör");
        pencerede("Dersler"); bekle(700); s.dok("tasi-icinde");
        pencerede("Yeni klasör"); bekle(700); s.dok("tasi-yeni-klasor");
        kit.adYaz("Matematik"); pencerede("Oluştur"); bekle(1200); s.dok("tasi-yeni-klasor-sonra");
        if (s.var("Matematik") && !s.sh("ls " + Defter.KLASOR + "Dersler/Matematik").contains("Kucuk1")) { Surucu.Dugum m = s.sonuncu("Matematik"); if (m != null && m.tik) { s.dokun(m.x(), m.y()); bekle(900); } }
        pencerede("Buraya taşı"); bekle(1500);
        s.dok("tasindi");
        String l = s.sh("find " + Defter.KLASOR + " -name Kucuk1.efnotes").trim();
        de("tasinir", kok && l.contains("Dersler/"), "yer", l);
        // Kes, klasöre gir, yapıştır.
        tut("Kucuk2"); dokun("Kes"); bekle(500); s.dok("yapistir-cubugu");
        boolean cubuk = s.var("1 öğeyi buraya yapıştır");
        Surucu.Dugum k = kapak("Dersler"); if (k != null) { s.dokun(k.x(), k.y() - (k.r.height() < 120 ? 150 : 0)); bekle(1200); }
        s.dokunAd("1 öğeyi buraya yapıştır", 2500); bekle(1500);
        de("kes-yapistir", cubuk && s.sh("ls " + Defter.KLASOR + "Dersler").contains("Kucuk2") && !s.sh("ls " + Defter.KLASOR).contains("Kucuk2"));
        s.geri(); bekle(900);
        if (!kitaplikta()) kitapligaDon();
    }

    // ---- hepsini çöpe atıp geri alma, on beş kez ----

    private int defterSayisi() { int n = 0; for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.contains(".efnotes")) n++; return n; }

    /** Bütün defterler çöpe gider ve "Geri al" ile döner: hepsi dönmeli, içleri değişmemeli. Kaç ms sürdüğü de yazılır. */
    private void copTekrar() {
        String[] ad = {"Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3"};
        long[] iz = new long[ad.length];
        for (int i = 0; i < ad.length; i++) iz[i] = Defter.oku(s, ad[i]).parmakIzi();
        int hep = defterSayisi(), eksikTur = 0, farkliTur = 0, n = 0;
        List<Double> sure = new java.util.ArrayList<>();
        for (int t = 0; t < 15; t++) {
            tut("Kucuk3"); dokun("Birden çok seç"); dokun("Tümünü seç"); dokun("Sil"); bekle(600);
            if (s.var("Vazgeç")) kit.onay("Çöp kutusuna taşı", "Taşı", "Sil");
            for (long son = simdi() + 15000; defterSayisi() > 0 && simdi() < son; ) bekle(150);
            int kalan = defterSayisi();
            long t0 = simdi();
            if (kalan > 0 || !s.dokunAd("Geri al", 4000)) { s.yaz(Surucu.j("tur", "cop-atlandi", "t", t, "kalan", kalan)); s.resim("cop-atlandi-" + t); break; }
            int donen = 0;
            for (long son = simdi() + 20000; simdi() < son; bekle(120)) if ((donen = defterSayisi()) == hep) break;
            sure.add((double) (simdi() - t0));
            n++;
            boolean ayni = true;
            for (int i = 0; i < ad.length; i++) { Defter d = Defter.oku(s, ad[i]); if (d.hata != null || d.parmakIzi() != iz[i]) ayni = false; }
            if (donen != hep) eksikTur++;
            if (!ayni) farkliTur++;
            s.yaz(Surucu.j("tur", "cop-geri", "t", t, "donen", donen, "beklenen", hep, "ms", simdi() - t0, "ayni", ayni));
            bekle(1500);
        }
        de("cope-atip-geri-alinca-hepsi-doner", n == 15 && eksikTur == 0, "tur", n, "eksikTur", eksikTur, "sure", seri(sure));
        de("geri-gelenlerin-ici-ayni", n == 15 && farkliTur == 0, "farkliTur", farkliTur);
    }

    /** Çöpteki defterlerden ikisi geri gelemez (klasörleri altlarından alınır): kalanlar döner, dönmeyen söylenir. */
    private void copSoz() {
        tut("Kucuk3"); dokun("Birden çok seç"); dokun("Tümünü seç"); dokun("Sil"); bekle(600);
        if (s.var("Vazgeç")) kit.onay("Çöp kutusuna taşı", "Taşı", "Sil");
        for (long son = simdi() + 15000; defterSayisi() > 0 && simdi() < son; ) bekle(150);
        int n = 0;
        for (String y : s.sh("su 0 find " + Defter.KLASOR + " -mindepth 3 -name Kucuk*.efnotes").split("\n")) if (n < 2 && !y.trim().isEmpty()) { s.sh("su 0 rm -f " + y.trim()); n++; }
        s.dokunAd("Geri al", 4000);
        Surucu.Dugum d = s.bekle(l -> { for (Surucu.Dugum x : l) if ((x.yazi + x.ad).contains("geri yüklenemedi")) return x; return null; }, 9000);
        s.resim("cop-geri-gelemeyen");
        de("geri-gelemeyen-soylenir", n == 2 && d != null, "alinan", n, "yazi", d == null ? "" : d.isim());
        for (long son = simdi() + 8000; defterSayisi() < 2 && simdi() < son; ) bekle(150);
        de("otekiler-geri-gelir", defterSayisi() == 2, "sayi", defterSayisi());
    }

    // ---- birden çok seçme ----

    private void secim() {
        tut("Kucuk0"); dokun("Birden çok seç"); bekle(500);
        boolean bir = s.var("1 Öğe Seçildi");
        for (String a : new String[]{"Kucuk1", "Kucuk2"}) { Surucu.Dugum d = s.bul(a); if (d != null) { s.dokun(d.x(), d.y() - 150); bekle(500); } }
        s.dok("secim-cubugu");
        String yok = olmayan("3 Öğe Seçildi", "Tümünü seç", "Taşı", "Paylaş", "PDF Kaydet", "Sil", "Diğer");
        de("secim-cubugu", bir && yok.isEmpty(), "olmayan", yok);
        olc("secim-diger", () -> s.dokunAd("Diğer", 1500));
        yok = olmayan("Birleştir", "Kopyala", "Kes");
        de("secim-diger", yok.isEmpty(), "olmayan", yok);
        dokun("Kopyala"); bekle(700); s.dok("secim-kopyalandi");
        boolean v = s.dokunAd("3 öğeyi buraya yapıştır", 2500); bekle(2500);
        int dosya = 0; for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.contains(".efnotes")) dosya++;
        de("secilenler-kopyalanir", v && dosya == 7, "dosya", dosya);
        taban();
        // Tümünü seç, çöp, geri al.
        tut("Kucuk3"); dokun("Birden çok seç"); dokun("Tümünü seç"); boolean hep = s.var("7 Öğe Seçildi");
        dokun("Sil"); bekle(600);
        s.dok("secim-cop");
        if (s.var("Vazgeç")) kit.onay("Çöp kutusuna taşı", "Taşı", "Sil");
        bekle(2000);
        int kalan = 0; for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.contains(".efnotes")) kalan++;
        s.dokunAd("Geri al", 2500); bekle(2500);
        int donen = 0; for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.contains(".efnotes")) donen++;
        de("hepsi-cope-ve-geri", hep && kalan == 0 && donen == 7, "kalan", kalan, "donen", donen);
    }

    // ---- kapağı düzenle ----

    /** Defterin ilk sayfası: "kapaksız", "tasarım:…" ya da "kendi". */
    private String kapakNe(String ad) {
        JSONArray p = ek.sayfalar(ad);
        JSONObject o = p.optJSONObject(0);
        if (o == null) return "okunamadı";
        if (!o.optBoolean("cover", false)) return "kapaksız";
        if (!o.isNull("pdf_page") && o.has("pdf_page")) return "kendi:" + o.optInt("pdf_page");
        JSONObject st = o.optJSONObject("style");
        return "tasarım:" + (st == null ? o.toString().replaceAll("\"items\":\\[.*?\\]", "").hashCode() : st.toString());
    }

    private void pencereyiAc(String ad) {
        tut(ad); s.dokunAd("Kapağı düzenle", 1500);
        s.bekle("Bitti", 5000);
        // Defter okununca düğmeler açılır, kapaklar gelir.
        bek(() -> s.var("Kapaklar") && s.var("Kanagawa"), 20000); bekle(700);
    }

    /** Kapak değişince hemen basılan renk: her basış tutmalı. */
    private void renk() {
        pencereyiAc("Kucuk1");
        String[] renk = {"Yeşil", "Turuncu", "Pembe"};
        int kacan = 0, n = 40; StringBuilder iz = new StringBuilder();
        for (int i = 0; i < n; i++) {
            String r = renk[i % 3];
            pencerede("Badem çiçeği"); pencerede("Bez cilt");
            boolean bas = s.dokunAd(r, 2500);
            boolean oldu = bek(() -> s.bul(d -> d.sinif.endsWith("RadioButton") && d.ad.equals(r) && d.isaretli) != null, 5000);
            if (!oldu) { kacan++; iz.append(i).append(' ').append(r).append(bas ? "" : " (düğme yok)").append("; "); if (kacan < 4) s.dok("renk-kacti-" + i); }
        }
        s.dok("renk-son");
        de("kapak-rengi-her-basista", kacan == 0, "deneme", n, "kacan", kacan, "hangileri", iz.toString());
        s.geri(); bekle(1200);
    }

    private boolean secili(String r) { return bek(() -> s.bul(d -> d.sinif.endsWith("RadioButton") && d.ad.equals(r) && d.isaretli) != null, 4000); }

    /** Renk noktası neden tutmuyor: dokunuş mu ulaşmıyor, düğmenin işi mi eski kalıyor? Pencerenin her açılışında ayrı ayrı denenir. */
    private void nokta() {
        for (int k = 0; k < 4; k++) {
            StringBuilder iz = new StringBuilder();
            pencereyiAc("Kucuk1"); bekle(2500);
            s.dokunAd("Yeşil", 2500); iz.append("dokun:").append(secili("Yeşil"));
            s.dok("nokta-" + k + "-dokun");
            Surucu.Dugum t = s.sonuncu("Turuncu");
            if (t != null) { iz.append(" tikla:").append(t.n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)); iz.append("/").append(secili("Turuncu")); }
            t = s.sonuncu("Pembe");
            if (t != null) { s.basKaldir(t.x(), t.y(), 220, Surucu.PARMAK); iz.append(" yavas:").append(secili("Pembe")); }
            s.dokunAd("Başka renk", 1500); bekle(1200); s.dok("nokta-" + k + "-baska");
            iz.append(" baska:").append(s.var("Tayf"));
            s.geri(); bekle(1200);
            if (!s.var("Kapaklar")) pencereyiAc("Kucuk1");
            pencerede("Badem çiçeği"); s.dokunAd("Yeşil", 2500); iz.append(" bademden:").append(secili("Yeşil"));
            pencerede("Bez cilt"); s.dokunAd("Turuncu", 2500); iz.append(" bezden:").append(secili("Turuncu"));
            // Pencere elden geçince (Etiket açılıp kapanınca) düğmeler yeniden kurulur.
            s.dokunAd("Etiket", 1500); bekle(1200); s.geri(); bekle(1000);
            s.dokunAd("Pembe", 2500); iz.append(" etiketten-sonra:").append(secili("Pembe"));
            s.dok("nokta-" + k + "-son");
            de("nokta-" + k, !iz.toString().contains("false"), "iz", iz.toString());
            taban();
        }
    }

    private boolean bitti() { pencerede("Bitti"); boolean k = bek(() -> kitaplikta() && !s.var("Kapaklar"), 20000); bekle(900); return k; }

    private void kapakDuzenle() {
        // Üretilen defterlerin kapağı yok: önce kapak konur. Defter beşinci sayfada bırakılmıştır.
        ac("Kucuk1"); bekle(1500);
        for (int i = 0; i < 3; i++) { ileri(); bekle(1100); }
        int[] kalinan = sayfaResmi(); s.resim("kalinan-sayfa");
        // Kapatmadan hemen önce yazılan çizgi kaybolmamalı.
        kalemle();
        Defter once = Defter.oku(s, "Kucuk1");
        yaz(2, w * .6f, h * .7f);
        kapat();
        olc("kapak-penceresi", () -> pencereyiAc("Kucuk1"));
        String yok = olmayan("Hazır", "Desenli", "Fotoğraflı", "Etiket", "Kapağı Kaldır", "Kapaklar", "Bez cilt", "Badem çiçeği", "Kanagawa", "Bitti");
        de("kapak-penceresi", yok.isEmpty(), "olmayan", yok);
        pencerede("Kanagawa"); s.dok("kapak-kanagawa");
        int[] raf0 = sayfaResmi();
        de("kapak-konur-pencere-kapanir", bitti());
        s.resim("kapak-kanagawa-raf");
        Defter d = Defter.oku(s, "Kucuk1");
        String ne = kapakNe("Kucuk1");
        de("kapak-konur", d.hata == null && d.sayfalar.size() == once.sayfalar.size() + 1 && ne.startsWith("tasarım"), "kapak", ne, "sayfa", d.sayfalar.size());
        de("son-yazilan-durur", d.oge() == once.oge() + 2, "once", once.oge(), "sonra", d.oge());
        // Defter kaldığı sayfaya açılır: kapaktan çevirince orası gelir.
        ac("Kucuk1"); bekle(2200); s.resim("kapakli-acildi");
        ileri(); bekle(1800); s.resim("kapaktan-cevrildi");
        int[] sonra = sayfaResmi();
        de("kaldigi-sayfa", Surucu.fark(kalinan, sonra) < 3.5, "fark", Surucu.fark(kalinan, sonra));
        kapat(); bekle(900);
        // Bez cilt ve renk.
        pencereyiAc("Kucuk1"); pencerede("Bez cilt"); s.dokunAd("Yeşil", 1500);
        de("kapak-rengi", secili("Yeşil")); s.dok("kapak-bez-yesil");
        s.dokunAd("Etiket", 1500); bekle(1200); s.dok("kapak-etiket");
        boolean etiket = s.var("Etiket boyu");
        s.geri(); bekle(900);
        de("etiket-ayari", etiket && s.var("Bitti"));
        bitti();
        String bez = kapakNe("Kucuk1"); s.resim("kapak-bez-raf");
        de("kapak-degisir", bez.startsWith("tasarım") && !bez.equals(ne) && Defter.oku(s, "Kucuk1").oge() == d.oge(), "kapak", bez);
        s.baslat(true); kitaplikBekle(15000); s.durul(3000); bekle(1500); s.resim("kapak-yeniden-acilis");
        // Vazgeçince hiçbir şey değişmez.
        long iz = Defter.oku(s, "Kucuk1").parmakIzi();
        pencereyiAc("Kucuk1"); pencerede("Badem çiçeği"); s.geri(); bekle(1500);
        boolean rafta = bek(this::kitaplikta, 8000);
        String kap = kapakNe("Kucuk1"); boolean ayni = Defter.oku(s, "Kucuk1").parmakIzi() == iz;
        de("kapak-vazgecince-ayni", rafta && kap.equals(bez) && ayni, "rafta", rafta, "kapak", kap, "ayni", ayni);
        // Fotoğraf seçici açılır ve dönülür.
        pencereyiAc("Kucuk1"); pencerede("Fotoğraflı");
        boolean cikti = bek(() -> !bizde(), 4000);
        if (!cikti) { pencerede(s.var("Değiştir") ? "Değiştir" : "Fotoğraf"); cikti = bek(() -> !bizde(), 8000); }
        bekle(900);
        for (int g = 0; g < 5 && !bizde(); g++) { s.geri(); bekle(900); }
        de("kapak-fotograf-secici", cikti && s.bekle("Bitti", 4000) != null);
        pencerede("Hazır");
        // Kaldır.
        pencerede("Kapağı Kaldır"); s.dok("kapak-kaldirildi");
        bitti(); bekle(700);
        if (s.var("Kapağı kaldır")) pencerede("Kapağı kaldır");
        Defter e = Defter.oku(s, "Kucuk1");
        de("kapak-kalkar", kapakNe("Kucuk1").equals("kapaksız") && e.sayfalar.size() == once.sayfalar.size() && e.oge() == d.oge(), "kapak", kapakNe("Kucuk1"));
        // Üstünde yazı olan kapak sorar.
        pencereyiAc("Kucuk2"); pencerede("Bez cilt"); bitti();
        ac("Kucuk2"); bekle(2200); kalemle(); yaz(3, w * .45f, h * .5f); bekle(2500); s.resim("kapak-ustunde-yazi"); kapat(); bekle(900);
        int yazili = Defter.oku(s, "Kucuk2").sayfalar.get(0).iz.size();
        pencereyiAc("Kucuk2"); pencerede("Kapağı Kaldır"); pencerede("Bitti"); s.dok("kapak-sorar");
        boolean sordu = s.var("Vazgeç") && s.var("Kapağı kaldır");
        s.dokunAd("Vazgeç", 1500); bekle(700);
        boolean durur = kapakNe("Kucuk2").startsWith("tasarım");
        s.geri(); bekle(1200);
        de("yazili-kapak-sorar", yazili > 0 && sordu && durur, "yazili", yazili, "sordu", sordu);
        // Açık defterde, Sayfalar panelinden: geri alınır.
        kitapligaDon(); ac("Kucuk2"); bekle(1800); panel(true); s.dok("panel-kapak");
        Surucu.Dugum m = s.bul("Kapak seçenekleri");
        if (m == null) m = s.bul("Sayfa seçenekleri");
        if (m != null) { s.dokun(m.x(), m.y()); bekle(900); }
        s.dok("panel-kapak-menusu");
        boolean pm = s.dokunAd("Kapağı düzenle", 1500);
        s.bekle("Bitti", 5000); bek(() -> s.var("Kanagawa"), 9000); bekle(700);
        pencerede("Kanagawa"); s.dok("defterde-kapak"); pencerede("Bitti");
        bek(() -> !s.var("Kapaklar"), 9000); bekle(2800);
        String yeni = kapakNe("Kucuk2");
        s.resim("defterde-kapak-degisti");
        s.cubukta("Geri al"); s.dokunAd("Geri al", 1500); bekle(3000);
        String geri = kapakNe("Kucuk2");
        de("defterde-kapak", pm && yeni.startsWith("tasarım") && !yeni.equals(geri) && geri.startsWith("tasarım"), "yeni", yeni, "geri", geri);
        panel(false); kapat();
    }

    private void kalemle() { new Araclar(s).sec("Kalem"); }

    // ---- ilk açılışların kareleri ve yöntem izi ----

    private void iz() {
        String[] ne = {"menu", "kapak", "menu", "kapak"};
        for (int i = 0; i < ne.length; i++) {
            boolean kapak = ne[i].equals("kapak");
            olc(ne[i] + "-" + (i / 2 + 1), () -> { tut("Kucuk1"); if (kapak) { s.dokunAd("Kapağı düzenle", 1500); s.bekle("Bitti", 9000); bekle(2500); } });
            taban();
        }
        for (int i = 0; i < 2; i++) { olc("yeni-defter-" + (i + 1), () -> { yeni("Yeni defter"); s.bekle("Oluştur", 9000); bekle(2500); }); s.geri(); bekle(900); taban(); }
        // İzler ayrı: örnekleme kareleri ağırlaştırır.
        s.baslat(true); kitaplikBekle(15000); s.durul(3000);
        tut("Kucuk1"); s.durul(2000);
        izle("kapak-penceresi", () -> { s.dokunAd("Kapağı düzenle", 1500); bekle(7000); });
        s.baslat(true); kitaplikBekle(15000); s.durul(3000);
        izle("basili-tutma", () -> { Surucu.Dugum d = kapak("Kucuk1"); if (d != null) s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(3000); });
        taban();
        izle("yeni-defter", () -> { yeni("Yeni defter"); bekle(6000); });
    }

    private int izNo;

    private void izle(String ad, Runnable is) {
        String f = "/data/local/tmp/" + ad + ".trace";
        s.sh("su 0 am profile start --sampling 500 " + Surucu.PKT + " " + f); bekle(500);
        is.run();
        s.sh("su 0 am profile stop " + Surucu.PKT); bekle(3000);
        s.sh("su 0 cp " + f + " /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/" + String.format("%02d", izNo++) + "-" + ad + ".trace");
    }

    // ---- hazır ajanda ----

    private void ajanda() {
        for (String tur : new String[]{"Ajanda", "Günlük"}) {
            taban();
            TreeSet<String> once = kit.dosyalar();
            yeni(tur);
            s.bekle("Oluştur", 6000); bekle(900); pencerede("Oluştur");
            if (s.bekle("Kütüphane", 90000) == null) { de(tur + "-olusur", false); continue; }
            bekle(4000); kapat(); bekle(1500);
            String ad = null; for (String x : Kitaplik.fazla(once, kit.dosyalar())) ad = x.substring(0, x.lastIndexOf('.'));
            s.not("dosya", ad);
            if (ad == null) { de(tur + "-olusur", false); continue; }
            int sayfa = ek.sayfalar(ad).length();
            final String a = ad;
            de(tur + "-kendi-kapagi", kapakNe(ad).equals("kendi:0"), "kapak", kapakNe(ad));
            long t = simdi();
            olc(tur + "-kapak-penceresi", () -> pencereyiAc(a));
            s.yaz(Surucu.j("tur", "kapak-okuma", "ne", tur, "ms", simdi() - t));
            de(tur + "-kendi-kapagi-listede", s.var("Kendi kapağı"));
            pencerede("Kanagawa"); s.dok(tur + "-kanagawa"); t = simdi(); boolean k = bitti();
            s.yaz(Surucu.j("tur", "kapak-yazma", "ne", tur, "ms", simdi() - t));
            s.resim(tur + "-kanagawa-raf");
            de(tur + "-baska-kapak", k && kapakNe(ad).startsWith("tasarım") && ek.sayfalar(ad).length() == sayfa, "kapak", kapakNe(ad), "sayfa", ek.sayfalar(ad).length() + "/" + sayfa);
            pencereyiAc(ad);
            boolean var = s.var("Kendi kapağı"); pencerede("Kendi kapağı"); s.dok(tur + "-kendine-doner"); bitti(); s.resim(tur + "-kendi-raf");
            de(tur + "-kendi-kapagina-doner", var && kapakNe(ad).equals("kendi:0") && ek.sayfalar(ad).length() == sayfa, "kapak", kapakNe(ad));
            // Kapağı kaldırılan ajanda da kendi kapağını geri alır; ay adları yerinde kalır.
            pencereyiAc(ad); pencerede("Kapağı Kaldır"); pencerede("Bitti"); bek(() -> !s.var("Kapaklar"), 20000); bekle(1200);
            boolean kalkti = kapakNe(ad).equals("kapaksız") && ek.sayfalar(ad).length() == sayfa - 1;
            pencereyiAc(ad); var = s.var("Kendi kapağı"); pencerede("Kendi kapağı"); bitti();
            de(tur + "-kapaksizdan-doner", kalkti && var && kapakNe(ad).equals("kendi:0") && ek.sayfalar(ad).length() == sayfa, "kalkti", kalkti, "kapak", kapakNe(ad));
            ac(ad); bekle(3000); panel(true); s.dokunAd("İçindekiler", 1500); bekle(900);
            Surucu.Dugum ic = s.bul(d -> d.r.top > 125 && Surucu.uyar(d, "İçindekiler")); if (ic != null) { s.dokun(ic.x(), ic.y()); bekle(1500); }
            s.dok(tur + "-icindekiler-sonra");
            de(tur + "-aylar-durur", s.var("Ocak") || s.var("Aralık") || s.var("Şubat"));
            panel(false); kapat(); bekle(900);
        }
    }
}
