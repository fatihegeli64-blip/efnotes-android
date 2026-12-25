package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import java.util.List;

/**
 * Kullanıcının son istediği on madde: Metin'e basınca yazı çubuğu çıkmaz, son sayfada cilt bozulmaz, Yeni defter'de seçim yalnız
 * üstten yapılır, Ayarlar tek dokunuşla ve hep aynı boyda açılır, sayfa Defter ayarları'ndan ve Sayfalar'dan eklenir, fotoğraf
 * çubuktan doğrudan seçilir, menüler ve pencereler kendi kendine hareket etmez.
 */
final class OnMadde extends Ortak {
    private static final String K = "Kucuk0", B = "onmadde";
    private final Ek ek;

    OnMadde(Surucu s) { super(s); ek = new Ek(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    private boolean bek(java.util.function.BooleanSupplier b, long ms) { long son = simdi() + ms; do { if (b.getAsBoolean()) return true; bekle(60); } while (simdi() < son); return false; }

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    private void menuKapat() { for (int i = 0; i < 5 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(500); } }

    private void defterAc() { if (defterde() && K.equals(acik)) { panel(false); menuKapat(); return; } kitapligaDon(); ac(K); bekle(1800); panel(false); menuKapat(); }

    private int sayfaSayisi(int beklenen) { int n = 0; for (int i = 0; i < 12; i++) { n = ek.sayfalar(K).length(); if (n == beklenen) return n; bekle(700); } return n; }

    /** Adı taşıyan düğümlerin çubuğun altındaki sonuncusuna dokunur. */
    private boolean ustteki(String ad) {
        for (int i = 0; i < 8; i++) { Surucu.Dugum d = null; for (Surucu.Dugum x : s.ekran()) if (Surucu.uyar(x, ad) && x.r.top > 125) d = x; if (d != null) { s.dokun(d.x(), d.y()); bekle(500); return true; } bekle(400); }
        s.not("bulunamadi", ad + " (panelde)");
        return false;
    }

    private void defterAyarlari() { menuKapat(); s.cubukta("Defter ayarları"); s.dokunAd("Defter ayarları", 2000); s.bekle("Kâğıt", 4000); bekle(400); }

    private void bolum(String ad, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "hata", String.valueOf(e), "yer", e.getStackTrace().length > 0 ? String.valueOf(e.getStackTrace()[0]) : ""); }
        de(ad + "-ayakta", s.ayakta(ad));
    }

    void kos(String bolum) {
        if (bolum.equals("hareket")) { hazirla(K, "Kucuk1"); bolum("hareket", this::hareket); return; }
        ResimSayfa galeri = new ResimSayfa(s);
        hazirla(K, "Kucuk1");
        galeri.galeriyiDoldur();
        bolum("yeni-defter", this::yeniDefter);
        bolum("ayarlar", this::ayarlar);
        bolum("metin", this::metin);
        bolum("fotograf", () -> fotograf(galeri));
        bolum("sayfa-ekle", this::sayfaEkle);
        bolum("son-sayfa", this::sonSayfa);
        bolum("hareket", this::hareket);
        s.not("bellek", s.bellek());
    }

    // 3: seçim yalnız tepedeki iki resimden

    private void yeniDefter() {
        kitapligaDon(); yeni("Yeni defter"); s.bekle("Oluştur", 8000); bekle(1500);
        s.dok("yeni-defter");
        int kapak = s.hepsi(d -> d.yazi.equals("Kapak")).size(), sayfa = s.hepsi(d -> d.yazi.equals("Sayfa") && d.r.top < h * .35f).size();
        de("secim-yalniz-ustte", kapak == 1 && sayfa == 1, "kapak", kapak, "sayfa", sayfa);
        for (String[] a : new String[][]{{"Kapak", "Kapak şablonları"}, {"Sayfa", "Sayfa şablonları"}}) {
            Surucu.Dugum d = null; for (Surucu.Dugum x : s.ekran()) if (x.yazi.equals(a[0]) && x.r.top < h * .35f) d = x;
            if (d != null) s.dokun(d.x(), d.y());
            boolean v = s.bekle(a[1], 5000) != null; bekle(500);
            s.dok("yeni-defter-" + a[0]);
            de("ustten-" + a[0], d != null && v);
        }
        s.geri(); bekle(1200);
    }

    // 5, 6: tek dokunuş ve değişmeyen boy

    /** Pencerenin ekrandaki yeri: karartılmış kitaplığın üstündeki açık renkli dikdörtgen. */
    private Rect pencere() {
        Bitmap b = s.tamResim(); if (b == null) return null;
        int en = b.getWidth(), boy = b.getHeight();
        // Sol iç kenara yakın bir sütunda yazı ve simge yoktur; satır da başlığın üst boşluğundan geçer.
        int ust = -1, alt = -1;
        for (int x : new int[]{en / 2 - en / 4, en / 2 + en / 5}) {
            int u = -1, a = -1;
            for (int y = 60; y < boy - 60; y++) if (acik(b, x, y) && acik(b, x, y + 6) && acik(b, x, y + 14)) { u = y; break; }
            for (int y = boy - 60; y > 60; y--) if (acik(b, x, y) && acik(b, x, y - 6) && acik(b, x, y - 14)) { a = y; break; }
            if (u >= 0 && (ust < 0 || u < ust)) ust = u;
            if (a > alt) alt = a;
        }
        if (ust < 0 || alt < 0) { b.recycle(); return null; }
        int y = ust + 12, sol = -1, sag = -1;
        for (int x = 0; x < en / 2; x++) if (acik(b, x, y) && acik(b, x + 6, y)) { sol = x; break; }
        for (int x = en - 1; x > en / 2; x--) if (acik(b, x, y) && acik(b, x - 6, y)) { sag = x; break; }
        b.recycle();
        return new Rect(sol, ust, sag, alt);
    }

    private static boolean acik(Bitmap b, int x, int y) { int c = b.getPixel(x, y); return Color.red(c) > 226 && Color.green(c) > 226 && Color.blue(c) > 226; }

    private static boolean ayni(Rect a, Rect b) { return a != null && b != null && Math.abs(a.left - b.left) <= 3 && Math.abs(a.right - b.right) <= 3 && Math.abs(a.top - b.top) <= 3 && Math.abs(a.bottom - b.bottom) <= 3; }

    private void ayarlar() {
        Ayarlar a = new Ayarlar(s);
        if (!a.ayarlaraGit()) { de("ayarlar-acilir", false); return; }
        bekle(900); s.dok("ayarlar");
        Rect ilk = pencere();
        s.not("pencere", String.valueOf(ilk));
        StringBuilder ayri = new StringBuilder(), acilmayan = new StringBuilder();
        for (String p : Ayarlar.SAYFA) {
            // Bir kez basılır; ikinci basış yok.
            if (!a.sayfayaDokun(p)) { acilmayan.append(p).append(" (satır yok); "); continue; }
            if (!bek(() -> s.var("Geri") && !s.var("Görünüm ve araçlar"), 6000)) { acilmayan.append(p).append("; "); continue; }
            bekle(900); s.resim("ayar-" + p);
            Rect r = pencere();
            if (!ayni(ilk, r)) ayri.append(p).append(' ').append(r).append("; ");
            s.geri(); if (!bek(() -> s.var("Görünüm ve araçlar"), 5000)) { acilmayan.append(p).append("'dan geri; "); a.ayarlaraGit(); }
            bekle(300);
        }
        for (String p : new String[]{"Bulut", "Çöp kutusu", "Hakkında"}) {
            kitapligaDon();
            s.dokunAd("Sol menüyü aç", 2500); s.bekle("Çöp kutusu", 4000); bekle(400);
            Surucu.Dugum d = s.sonuncu(p); if (d != null) s.dokun(d.x(), d.y());
            if (!bek(() -> !s.var("Ayarlar") && s.var(p), 5000)) acilmayan.append(p).append(" (sol menü); ");
            bekle(1200); s.resim("sol-" + p);
            Rect r = pencere();
            if (!ayni(ilk, r)) ayri.append("sol ").append(p).append(' ').append(r).append("; ");
        }
        de("tek-dokunusta-acilir", acilmayan.length() == 0, "acilmayan", acilmayan.toString());
        de("pencere-hep-ayni-boyda", ilk != null && ayri.length() == 0, "ilk", String.valueOf(ilk), "ayri", ayri.toString());
        s.geri(); bekle(800);
    }

    // 1: Metin'e basınca alttaki yazı çubuğu çıkmaz, yazmaya başlayınca çıkar

    private void metin() {
        defterAc();
        new Araclar(s).sec("Kalem");
        s.cubukta("Metin"); s.dokunAd("Metin", 2500); bekle(1500);
        s.dok("metin-basildi");
        de("metinde-cubuk-cikmaz", !s.var("Üstü çizili") && !s.var("Numaralı liste"));
        if (!defterde() || s.menuAcik()) { s.geri(); bekle(700); }
        if (!defterde()) defterAc();
        s.basKaldir(w * .3f, h * .3f, 50, Surucu.KALEM); bekle(1500);
        s.dok("metin-yazarken");
        de("yazarken-cubuk-cikar", s.var("Üstü çizili") || s.var("Numaralı liste"));
        s.geri(); bekle(700); if (!defterde()) defterAc();
        new Araclar(s).sec("Kalem");
    }

    // 8: çubuktan fotoğraf

    private void fotograf(ResimSayfa galeri) {
        defterAc();
        new Araclar(s).sec("Kalem"); bekle(500);
        s.resim("cubuk");
        Surucu.Dugum d = s.bul(x -> x.r.top < 125 && Surucu.uyar(x, "Resim ekle"));
        if (d == null) d = s.bul(x -> x.r.top < 125 && Surucu.uyar(x, "Fotoğraf"));
        de("fotograf-dugmesi-gorunur", d != null && d.r.right <= w && d.r.width() > 40, "yer", d == null ? "-" : d.r.toShortString());
        if (d == null) return;
        long once = resimSayisi();
        s.dokun(d.x(), d.y());
        boolean cikti = bek(() -> !bizde(), 9000);
        s.resim("galeri");
        boolean secildi = cikti && galeri.secilir(1);
        boolean kondu = bek(() -> resimSayisi() == once + 1, 14000);
        bekle(800); s.resim("fotograf-kondu");
        de("tek-dokunusta-galeri", cikti);
        de("fotograf-konur", secildi && kondu, "once", once, "sonra", resimSayisi());
        s.dokunAd("Geri al", 1500);
        de("fotograf-geri-alinir", bek(() -> resimSayisi() == once, 9000));
    }

    private long resimSayisi() {
        long n = 0; org.json.JSONArray p = ek.sayfalar(K);
        for (int i = 0; i < p.length(); i++) { org.json.JSONArray it = p.optJSONObject(i).optJSONArray("items"); for (int j = 0; it != null && j < it.length(); j++) if ("image".equals(it.optJSONObject(j).optString("kind"))) n++; }
        return n;
    }

    // 7, 9: sayfa ekle

    private void sayfaEkle() {
        defterAc();
        int n = ek.sayfalar(K).length();
        List<Defter.Sayfa> eski = Defter.oku(s, K).sayfalar;
        defterAyarlari(); s.dok("defter-ayarlari");
        boolean v = ustteki("Sayfa ekle"); bekle(1500); s.resim("ayardan-eklendi");
        int n1 = sayfaSayisi(n + 1);
        List<Defter.Sayfa> yeni = Defter.oku(s, K).sayfalar;
        int yer = -1; for (int i = 0; i < yeni.size() && yer < 0; i++) if (yeni.get(i).iz.isEmpty() && (i >= eski.size() || !eski.get(i).iz.isEmpty())) yer = i;
        de("ayardan-sayfa-ekler", v && n1 == n + 1 && !s.menuAcik(), "once", n, "sonra", n1, "yer", yer);
        s.dokunAd("Geri al", 2000);
        int n2 = sayfaSayisi(n);
        de("ayardan-ekleme-geri-alinir", n2 == n, "sayfa", n2);
        panel(true); ustteki("Sayfalar"); bekle(900); s.dok("sayfalar-paneli");
        v = ustteki("Sayfa ekle"); bekle(1500); s.dok("panelden-eklendi");
        n1 = sayfaSayisi(n + 1);
        de("panelden-sayfa-ekler", v && n1 == n + 1 && panelAcik(), "once", n, "sonra", n1);
        v = ustteki("Sayfa ekle"); n1 = sayfaSayisi(n + 2);
        de("ust-uste-ekler", v && n1 == n + 2, "sonra", n1);
        for (int i = 0; i < 2; i++) { s.dokunAd("Geri al", 2000); bekle(600); }
        de("panelden-ekleme-geri-alinir", sayfaSayisi(n) == n);
        panel(false);
    }

    // 2: son sayfada cilt

    private void sonSayfa() {
        defterAc();
        for (String m : new String[]{"Kapak", "Çift", "Tek"}) {
            defterAyarlari(); ustteki("Sayfa görünümü"); s.bekle("Geri", 3000); ustteki(m); bekle(600); menuKapat(); bekle(600);
            int n = ek.sayfalar(K).length();
            for (int i = 0; i < n + 1; i++) { int[] a = sayfaResmi(); ileri(); bekle(900); if (Surucu.fark(a, sayfaResmi()) < .05) break; }
            bekle(900); s.resim("son-sayfa-" + m);
            geriSayfa(); bekle(1200); s.resim("sondan-onceki-" + m);
            de("son-sayfa-" + m, s.ayakta("son-sayfa") && defterde());
        }
        defterAyarlari(); ustteki("Sayfa görünümü"); s.bekle("Geri", 3000); ustteki("Çift"); menuKapat();
    }

    // 10: açılan şey yerinde durur, art arda kare çizilmez

    private void kare(String ad, Runnable ac, Runnable kapa) {
        int en = 0; double toplam = 0;
        for (int i = 0; i < 5; i++) {
            s.kareSifirla(); ac.run(); bekle(1400);
            Surucu.Kare k = s.kareOku(); en = Math.max(en, k.kare); toplam += k.kare;
            if (i == 0) s.resim("acik-" + ad);
            kapa.run(); bekle(900);
        }
        s.yaz(Surucu.j("tur", "acilis-karesi", "ne", ad, "ortalama", toplam / 5, "enCok", en));
    }

    private void hareket() {
        defterAc();
        kare("defter-ayarlari", () -> { Surucu.Dugum d = s.cubukta("Defter ayarları"); if (d != null) s.dokun(d.x(), d.y()); }, this::menuKapat);
        kare("sayfalar-paneli", () -> { Surucu.Dugum d = s.bul(x -> x.r.top < 125 && Surucu.uyar(x, "Sayfalar")); if (d != null) s.dokun(d.x(), d.y()); }, () -> panel(false));
        kitapligaDon(); bekle(900);
        kare("sol-menu", () -> s.dokunAd("Sol menüyü aç", 2000), () -> { s.geri(); bekle(300); });
        kare("arti-menusu", () -> s.dokunAd("Yeni", 2000), () -> { s.geri(); bekle(300); });
        kare("gorunum-menusu", () -> s.dokunAd("Görünüm seçenekleri", 2000), () -> { s.geri(); bekle(300); });
    }
}
