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
        if (bolum.equals("klavye")) { hazirla(K, "Kucuk1"); bolum("klavye", this::klavye); return; }
        if (bolum.equals("metin")) { hazirla(K, "Kucuk1"); bolum("metin", this::metin); return; }
        if (bolum.equals("hareket")) { hazirla(K, "Kucuk1"); bolum("hareket", this::hareket); return; }
        ResimSayfa galeri = new ResimSayfa(s);
        hazirla(K, "Kucuk1");
        galeri.galeriyiDoldur();
        bolum("yeni-defter", this::yeniDefter);
        bolum("ayarlar", this::ayarlar);
        bolum("metin", this::metin);
        bolum("fotograf", () -> fotograf(galeri));
        bolum("sayfa-ekle", () -> sayfaEkle(galeri));
        bolum("klavye", this::klavye);
        bolum("son-sayfa", this::sonSayfa);
        bolum("hareket", this::hareket);
        s.not("bellek", s.bellek());
    }

    // 3: seçim yalnız tepedeki iki resimden

    private void yeniDefter() {
        kitapligaDon(); yeni("Yeni defter"); s.bekle("Oluştur", 8000); bekle(1500);
        s.dok("yeni-defter");
        // Seçim, üstteki iki resmin altındaki adlardır. "Sayfa" bir de bölüm başlığıdır; ikinci bir "Kapak" ya da "Sayfalar" olmamalı.
        Surucu.Dugum kp = s.bul(d -> d.yazi.equals("Kapak"));
        int kapak = s.hepsi(d -> d.yazi.equals("Kapak")).size(), sayfa = s.hepsi(d -> d.yazi.equals("Sayfa") && kp != null && Math.abs(d.y() - kp.y()) < 12).size();
        de("secim-yalniz-ustte", kapak == 1 && sayfa == 1 && !s.var("Sayfalar"), "kapak", kapak, "sayfa", sayfa);
        for (String[] a : new String[][]{{"Kapak", "Kapak şablonları"}, {"Sayfa", "Sayfa şablonları"}}) {
            Surucu.Dugum d = null; for (Surucu.Dugum x : s.ekran()) if (x.yazi.equals(a[0]) && kp != null && Math.abs(x.y() - kp.y()) < 12) d = x;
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
        for (String p : new String[]{"Bulut", "Çöp kutusu"}) {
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

    // 1: Metin'e basınca alttaki yazı çubuğu çıkmaz; sayfaya dokununca da

    private void metin() {
        defterAc();
        new Araclar(s).sec("Kalem");
        s.cubukta("Metin"); s.dokunAd("Metin", 2500); bekle(1500);
        s.dok("metin-basildi");
        de("metinde-cubuk-cikmaz", !s.var("Üstü çizili") && !s.var("Numaralı liste"));
        if (!defterde() || s.menuAcik()) { s.geri(); bekle(700); }
        if (!defterde()) defterAc();
        s.basKaldir(w * .3f, h * .3f, 50, Surucu.KALEM); bekle(1500);
        s.dok("metin-bos-sayfada");
        de("sayfaya-dokununca-da-cikmaz", !s.var("Üstü çizili") && !s.var("Numaralı liste") && !s.var("El yazısı") && defterde());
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

    // 7, 9: sayfa ekle: şablonu seçilir

    /** [i] sırasındaki sayfanın kendi şablonu; defterinkini izliyorsa boş. */
    private String sablon(int i) {
        org.json.JSONObject p = ek.sayfalar(K).optJSONObject(i), st = p == null ? null : p.optJSONObject("style");
        return st == null ? "" : st.optString("template", st.optString("pattern", ""));
    }

    private boolean geriAl(int beklenen) { s.dokunAd("Geri al", 2000); return sayfaSayisi(beklenen) == beklenen; }

    private void sayfaEkle(ResimSayfa galeri) {
        Araclar arac = new Araclar(s);
        defterAc();
        int n = ek.sayfalar(K).length();
        // Defter ayarları > Sayfa ekle > şablon
        defterAyarlari();
        boolean v = ustteki("Sayfa ekle"); s.bekle("Tüm şablonlar", 3000); bekle(500); s.dok("ayar-sayfa-ekle");
        de("ayarda-sablon-secilir", v && s.var("Tüm şablonlar") && s.var("Fotoğraftan sayfa") && s.var("PDF ekle") && s.var("Kareli"));
        v = ustteki("Kareli"); bekle(1500); s.resim("ayardan-eklendi");
        int n1 = sayfaSayisi(n + 1);
        de("ayardan-sayfa-ekler", v && n1 == n + 1 && !s.menuAcik(), "once", n, "sonra", n1);
        int yer = -1; for (int i = 0; i < n1; i++) if (sablon(i).contains("grid")) { yer = i; break; }
        de("secilen-sablon-konur", yer >= 0, "yer", yer, "sablon", yer < 0 ? "-" : sablon(yer));
        de("ayardan-ekleme-geri-alinir", geriAl(n));
        // Geri, bir sayfa üste çıkar.
        defterAyarlari(); ustteki("Sayfa ekle"); s.bekle("Tüm şablonlar", 3000); ustteki("Tüm şablonlar"); s.bekle("Cornell", 4000); bekle(600); s.dok("ayar-tum-sablonlar");
        boolean hep = s.var("Cornell") && s.var("Düz");
        s.geri(); bekle(600); boolean bir = s.var("PDF ekle") && !s.var("Cornell");
        s.geri(); bekle(600); boolean iki = s.var("Kâğıt") && !s.var("PDF ekle");
        de("geri-bir-ust-sayfaya", hep && bir && iki, "tum", hep, "bir", bir, "iki", iki);
        menuKapat();
        // Sayfalar: büyük düğme yok, üç noktadaki "Ekle" aynı seçimi açar
        panel(true); ustteki("Sayfalar"); bekle(900); s.dok("sayfalar-paneli");
        de("buyuk-dugme-yok", s.var("Sayfa seçenekleri") && !s.var("Sayfa ekle"));
        v = arac.sayfaIsi(1, "Ekle"); s.bekle("Tüm şablonlar", 3000); bekle(500); s.dok("panel-sayfa-ekle");
        de("menude-sablon-secilir", v && s.var("Tüm şablonlar") && s.var("Fotoğraftan sayfa") && s.var("PDF ekle"));
        v = ustteki("Noktalı"); bekle(1500); s.dok("panelden-eklendi");
        n1 = sayfaSayisi(n + 1);
        String kondu = sablon(1);
        de("panelden-sayfa-ekler", v && n1 == n + 1 && kondu.contains("dot") && panelAcik() && !s.menuAcik(), "once", n, "sonra", n1, "sablon", kondu);
        v = arac.sayfaIsi(1, "Ekle", "Tüm şablonlar"); s.bekle("Cornell", 4000); bekle(700); s.dok("panel-tum-sablonlar");
        v &= ustteki("Cornell"); bekle(1500); n1 = sayfaSayisi(n + 2); kondu = sablon(1);
        // Hazır örnek, deftere içeriğinin özetiyle adlanıp gömülür.
        boolean gomulu = ek.dosyadaGecer(K, "xtemplate.examples.cornell");
        de("tum-sablonlardan-ekler", v && n1 == n + 2 && kondu.matches("[0-9a-f]{16}") && gomulu, "sonra", n1, "sablon", kondu, "gomulu", gomulu);
        // Tüm şablonların sonu kaydırılarak görünür.
        v = arac.sayfaIsi(1, "Ekle", "Tüm şablonlar"); s.bekle("Cornell", 4000); bekle(500);
        Surucu.Dugum kor = s.sonuncu("Cornell");
        for (int i = 0; kor != null && i < 6 && !s.var("Storyboard"); i++) { s.kaydir(kor.x(), h * .62f, kor.x(), h * .44f, 300); bekle(500); }
        s.dok("panel-tum-sablonlar-sonu");
        de("tum-sablonlar-kayar", v && s.var("Storyboard"));
        menuKapat();
        de("panelden-ekleme-geri-alinir", geriAl(n + 1) & geriAl(n));
        // Fotoğraftan sayfa, bastığın sayfanın arkasına
        long resim = resimSayisi();
        v = arac.sayfaIsi(1, "Ekle", "Fotoğraftan sayfa") && galeri.secilir(1);
        n1 = sayfaSayisi(n + 1); bekle(800); s.resim("fotograftan-sayfa");
        org.json.JSONObject p = ek.sayfalar(K).optJSONObject(1); org.json.JSONArray oge = p == null ? null : p.optJSONArray("items");
        de("fotograftan-sayfa", v && n1 == n + 1 && resimSayisi() == resim + 1 && oge != null && oge.length() == 1, "sonra", n1, "resim", resimSayisi() - resim);
        de("fotograftan-sayfa-geri-alinir", geriAl(n));
        panel(false);
    }

    // Klavye inerken altta kalan yer temanın renginde olmalı, siyah değil

    /** Ekranın alt yarısında baştan sona simsiyah satırların payı. */
    private static float siyah(Bitmap b) {
        int en = b.getWidth(), boy = b.getHeight(), say = 0, hepsi = 0;
        for (int y = boy / 2; y < boy - 50; y += 6) {
            int k = 0, t = 0;
            for (int x = 20; x < en - 20; x += 24) { int c = b.getPixel(x, y); t++; if (Color.red(c) < 26 && Color.green(c) < 26 && Color.blue(c) < 26) k++; }
            hepsi++; if (k > t * .92f) say++;
        }
        return say / (float) hepsi;
    }

    private boolean klavyeVar() { for (Surucu.Dugum d : s.ekran()) if (d.klavye) return true; return false; }

    /** Klavye açıkken Geri'ye basılır, inene dek ekrana bakılır: en siyah karenin payı. */
    private float klavyeyiIndir(String ad) {
        float en = 0; Bitmap kotu = null; int kare = 0;
        s.geri();
        for (long son = simdi() + 2600; simdi() < son; kare++) {
            Bitmap b = s.tamResim(); if (b == null) continue;
            float p = siyah(b);
            if (p > en) { if (kotu != null) kotu.recycle(); en = p; kotu = b; } else b.recycle();
        }
        s.not("klavye-" + ad, "kare " + kare + ", en siyah " + Math.round(en * 100) + "%");
        if (kotu != null) { if (en > .03f) s.resimYaz("klavye-siyah-" + ad, kotu); kotu.recycle(); }
        return en;
    }

    private void klavye() {
        float en = 0; int kez = 0;
        for (int i = 0; i < 5; i++) {
            kitapligaDon(); yeni("Yeni klasör");
            if (!bek(this::klavyeVar, 7000)) { s.dok("klavye-cikmadi-" + i); s.geri(); bekle(600); continue; }
            s.klavyeOtursun(); kez++;
            en = Math.max(en, klavyeyiIndir("klasor-" + i));
            for (int g = 0; g < 2 && !s.var("Yeni"); g++) { s.geri(); bekle(700); }
        }
        de("klavye-inerken-siyah-yok", kez >= 3 && en < .03f, "kez", kez, "siyah", en);
    }

    // 2: son sayfada cilt

    /** Kitabın sayfa ortası yüksekliğindeki sol ve sağ dış kenarı, ekranda; durana dek beklenir. Yazısız sayfada cilt tek koyu yerdir. */
    private int[] kenarlar() {
        int[] once = null;
        for (int i = 0; i < 12; i++) {
            Bitmap b = s.tamResim(); if (b == null) return null;
            int y = Math.round(b.getHeight() * .56f), sol = -1, sag = -1;
            for (int x = 0; x < b.getWidth(); x++) if (Color.green(b.getPixel(x, y)) < 90) { if (sol < 0) sol = x; sag = x; }
            b.recycle();
            int[] k = {sol, sag};
            if (java.util.Arrays.equals(k, once)) return k;
            once = k; bekle(900);
        }
        return once;
    }

    /** Açık defterin alt yarısı, küçültülmeden. */
    private void yakindan(String ad) {
        Bitmap b = s.tamResim(); if (b == null) return;
        Bitmap k = Bitmap.createBitmap(b, 0, b.getHeight() / 2, b.getWidth(), b.getHeight() * 2 / 5);
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        k.compress(Bitmap.CompressFormat.PNG, 100, o);
        s.dosya("yakin-" + Surucu.temiz(ad) + ".png", o.toByteArray());
    }

    private void sayfayaGit(int no) {
        Araclar a = new Araclar(s);
        panel(true); ustteki("Sayfalar"); a.panelde(no);
        Surucu.Dugum d = s.bul(x -> x.r.top > 125 && x.r.right < w * .5f && x.ad.equals("Sayfa " + no));
        if (d != null) s.dokun(d.x(), d.y()); else s.not("panelde-yok", "Sayfa " + no);
        bekle(900); panel(false); bekle(900);
    }

    private void sonSayfa() {
        defterAc();
        for (String m : new String[]{"Kapak", "Çift"}) {
            defterAyarlari(); ustteki("Sayfa görünümü"); s.bekle("Geri", 3000); ustteki(m); bekle(600); menuKapat(); bekle(600);
            int n = ek.sayfalar(K).length();
            // 20 sayfa: Kapak düzeninde sonuncu tek kalır, Çift'te eşlidir.
            sayfayaGit(n);
            int[] a = kenarlar(); s.resim("son-sayfa-" + m); yakindan("son-" + m);
            geriSayfa(); bekle(1500); int[] b = kenarlar(); yakindan("sondan-onceki-" + m);
            ileri(); bekle(1500); int[] c = kenarlar();
            de("son-sayfa-yerinde-" + m, a != null && java.util.Arrays.equals(a, c), "panelden", java.util.Arrays.toString(a), "onceki", java.util.Arrays.toString(b), "cevirerek", java.util.Arrays.toString(c));
            // Sondan öteye çekince sayfa eklenir; kitap yerinden oynamaz.
            ileri(); int n1 = sayfaSayisi(n + 1); bekle(1500);
            int[] d = kenarlar(); s.resim("sona-eklendi-" + m); yakindan("eklenen-" + m);
            geriSayfa(); bekle(1500); ileri(); bekle(1500); int[] e = kenarlar();
            de("sona-eklenince-yerinde-" + m, d != null && e != null && Math.abs(d[0] - e[0]) <= 2 && Math.abs(d[1] - e[1]) <= 2, "sayfa", n1, "eklenince", java.util.Arrays.toString(d), "donunce", java.util.Arrays.toString(e));
            for (int i = 0; i < 4 && ek.sayfalar(K).length() > n; i++) { s.dokunAd("Geri al", 2000); bekle(1500); }
        }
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
