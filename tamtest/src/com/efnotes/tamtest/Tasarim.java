package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Yenilenen ekranlar: her biri açılır, resmi alınır, işi yaptırılır ve sonucu ekrandan ya da diskteki dosyadan okunur.
 * Bölümler: bos, ayar, panel, icindekiler, ara, cetvel, araclar, secim, kement, tuval.
 */
final class Tasarim extends Ortak {
    private static final String K = "Kucuk0", B = "tasarim";
    private final Ek ek;
    private final Araclar arac;

    Tasarim(Surucu s) { super(s); ek = new Ek(s); arac = new Araclar(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    void kos(String bolum) {
        if (bolum.equals("hepsi") || bolum.contains("bos")) bolum("bos", this::bos);
        if (!bolum.equals("bos")) {
            hazirla(K, "Kucuk1", "Kucuk2");
            if (bolum.equals("hepsi") || bolum.contains("ayar")) bolum("ayar", this::ayar);
            if (bolum.equals("hepsi") || bolum.contains("panel")) bolum("panel", this::panel);
            if (bolum.equals("hepsi") || bolum.contains("icindekiler")) bolum("icindekiler", this::icindekiler);
            if (bolum.equals("hepsi") || bolum.contains("ajanda")) bolum("ajanda", this::ajanda);
            if (bolum.equals("hepsi") || bolum.contains("cetvel")) bolum("cetvel", this::cetvel);
            if (bolum.equals("hepsi") || bolum.contains("araclar")) bolum("araclar", this::araclar);
            if (bolum.equals("hepsi") || bolum.contains("renk")) bolum("renk", this::renk);
            if (bolum.equals("hepsi") || bolum.contains("secim")) bolum("secim", this::secim);
            if (bolum.equals("hepsi") || bolum.contains("kement")) bolum("kement", this::kement);
            if (bolum.equals("hepsi") || bolum.contains("tuval")) bolum("tuval", this::tuval);
        }
        s.not("bellek", s.bellek());
    }

    private void bolum(String ad, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "hata", String.valueOf(e), "yer", e.getStackTrace().length > 0 ? String.valueOf(e.getStackTrace()[0]) : ""); }
        de(ad + "-ayakta", s.ayakta(ad));
    }

    // ---- ortak ----

    private boolean bek(java.util.function.BooleanSupplier b, long ms) { long son = simdi() + ms; do { if (b.getAsBoolean()) return true; bekle(60); } while (simdi() < son); return false; }

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    /** [ac] çalışırken ana iş parçacığının en uzun karesi yazılır, ekranın resmi ve düğümleri saklanır. */
    private void olc(String ad, Runnable ac) {
        s.kareSifirla();
        ac.run(); bekle(900);
        Surucu.Kare k = s.kareOku();
        s.yaz(Surucu.j("tur", "kare", "ne", ad, "uiEn", k.uiEn, "ui33", k.yavas33, "kare", k.kare));
        s.dok(ad);
        StringBuilder t = new StringBuilder();
        for (Surucu.Dugum d : s.ekran()) if (!d.klavye && !d.isim().isEmpty() && (d.r.left < -1 || d.r.right > w + 1)) t.append(d.isim()).append(' ').append(d.r.toShortString()).append("; ");
        if (t.length() > 0) s.not("tasan-" + ad, t.toString());
    }

    private boolean dokun(String ad) { boolean v = s.dokunAd(ad, 2500); bekle(600); return v; }

    /** Adı taşıyan düğümlerin en üstte çizileni; panelin içindeki, çubuktaki değil. */
    private boolean ustteki(String ad) {
        for (int i = 0; i < 6; i++) { Surucu.Dugum d = null; for (Surucu.Dugum x : s.ekran()) if (Surucu.uyar(x, ad) && x.r.top > 125) d = x; if (d != null) { s.dokun(d.x(), d.y()); bekle(600); return true; } bekle(400); }
        s.not("bulunamadi", ad + " (panelde)");
        return false;
    }

    /** [ad] görünene dek en üstteki kaydırılan listeyi aşağı çeker. */
    private boolean kaydirBul(String ad) {
        for (int i = 0; i < 5; i++) {
            if (s.var(ad)) return true;
            Surucu.Dugum k = null; for (Surucu.Dugum x : s.ekran()) if (x.kayar && x.r.height() > 250 && x.r.top > 60) k = x;
            if (k == null) return false;
            s.kaydir(k.x(), k.r.bottom - 60, k.x(), k.r.top + 90, 350); bekle(700);
        }
        return s.var(ad);
    }

    private void menuKapat() { for (int i = 0; i < 5 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(500); } }

    private void defterAc(String ad) {
        if (defterde() && ad.equals(acik)) { panel(false); menuKapat(); return; }
        kitapligaDon(); ac(ad); bekle(1800); panel(false); menuKapat();
    }

    private JSONArray sayfalar(String ad) { return ek.sayfalar(ad); }

    /** Sayfaların ögeleri dışındaki her şeyi: kâğıt, boşluk, boy. */
    private String kagit(String ad) { StringBuilder b = new StringBuilder(); JSONArray p = sayfalar(ad); for (int i = 0; i < p.length(); i++) b.append(tek(p.optJSONObject(i))).append('\n'); return b.toString(); }

    private static String tek(JSONObject o) { if (o == null) return "-"; StringBuilder b = new StringBuilder(); TreeSet<String> k = new TreeSet<>(); for (java.util.Iterator<String> i = o.keys(); i.hasNext(); ) k.add(i.next()); for (String x : k) if (!x.equals("items") && !x.equals("uid") && !x.equals("id")) b.append(x).append('=').append(o.opt(x)).append(' '); return b.toString(); }

    /** Defter dosyasında sayfaların dışında kalan bilgi de dahil bütün manifest değişene dek bekler. */
    private String bekleKagit(String ad, String once, long ms) { long son = simdi() + ms; String y; do { bekle(700); y = kagit(ad); } while (y.equals(once) && simdi() < son); return y; }

    /** Sayfa alanının ortalama parlaklığı, 0-255. */
    private double isik() {
        Bitmap b = s.tamResim(); if (b == null) return -1;
        long t = 0; int n = 0;
        for (int y = Math.round(b.getHeight() * .2f); y < b.getHeight() * .8f; y += 9) for (int x = Math.round(b.getWidth() * .1f); x < b.getWidth() * .9f; x += 9) { int c = b.getPixel(x, y); t += Color.red(c) + Color.green(c) + Color.blue(c); n += 3; }
        b.recycle();
        return t / (double) n;
    }

    // ---- 24, 25: boş kitaplık, boş klasör, Favoriler, Klasörler ----

    private void solMenu(String ad) {
        if (!kitaplikta()) kitapligaDon();
        for (int i = 0; i < 3; i++) {
            s.dokunAd("Sol menüyü aç", 2500);
            if (s.bekle("Çöp kutusu", 3000) != null) break;
            s.not("sol-menu-acilmadi", ad);
        }
        bekle(500);
        // Üstteki başlık da aynı adı taşıyabilir: menünün satırı en son çizilendir.
        Surucu.Dugum d = s.sonuncu(ad); if (d == null) s.not("bulunamadi", ad + " (sol menüde)"); else s.dokun(d.x(), d.y());
        bek(() -> !s.var("Çöp kutusu"), 4000); bekle(1500);
    }

    private void bos() {
        hazirla();
        s.dok("bos-kitaplik");
        StringBuilder yok = new StringBuilder();
        for (String a : new String[]{"Hoş geldin!", "Hızlı not", "Ajanda", "Günlük", "Yeni defter", "PDF içe aktar", "Yeni tuval"}) if (!s.var(a)) yok.append(a).append("; ");
        de("hos-geldin", yok.length() == 0, "olmayan", yok.toString());
        for (String a : new String[]{"Ajanda", "Günlük", "Yeni defter"}) {
            boolean v = dokun(a);
            boolean pencere = s.bekle("Oluştur", 12000) != null;
            if (!pencere) s.not("ilk-dokunus-acmadi", a);
            s.resim("bos-" + a);
            for (int i = 0; i < 4 && s.var("Oluştur"); i++) { s.geri(); bekle(900); }
            de("bos-" + a + "-penceresi", v && pencere && s.bekle("Hoş geldin!", 6000) != null);
        }
        boolean v = dokun("PDF içe aktar");
        boolean cikti = bek(() -> !bizde(), 8000);
        for (int g = 0; g < 5 && !bizde(); g++) { s.geri(); bekle(900); }
        de("bos-pdf-secici", v && cikti && bek(() -> s.var("Hoş geldin!"), 5000));
        bekle(1500);
        solMenu("Favoriler"); s.dok("bos-favoriler");
        de("favoriler-bos", s.var("Henüz favorin yok"));
        solMenu("Klasörler"); s.dok("bos-klasorler");
        de("klasorler-bos", s.var("Henüz klasörün yok"));
        // Haptan klasör kurulur, içi boş klasör ekranını gösterir, oradan başlanan not klasörün içine gider.
        v = ustteki("Yeni klasör");
        Surucu.Dugum yz = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 4000);
        if (yz != null) { s.yaziGir(yz, "Dersler"); bekle(600); }
        // Klavye pencereyi yukarı iterken eski yere dokunulursa pencerenin dışına dokunulmuş olur: düğme iki bakışta aynı yerde olana dek beklenir, kaydıysa yazılır.
        Surucu.Dugum od = s.bekle("Oluştur", 1500);
        String ilkYer = od == null ? "yok" : od.r.toShortString(), sonYer = ilkYer;
        for (int i = 0; i < 12; i++) { bekle(500); od = s.bul("Oluştur"); String y = od == null ? "yok" : od.r.toShortString(); if (y.equals(sonYer) && i > 0) break; sonYer = y; }
        s.not("olustur-dugmesi", ilkYer + (ilkYer.equals(sonYer) ? " durdu" : " -> " + sonYer));
        if (!s.dokunAd("Oluştur", 1500)) s.dokunAd("Tamam", 1500);
        for (int i = 0; i < 8 && !s.var("Dersler"); i++) bekle(500);
        s.dok("klasor-kuruldu");
        de("klasor-kurulur", v && yz != null && s.var("Dersler"));
        solMenu("Tüm defterler"); bekle(500);
        Surucu.Dugum d = s.bul("Dersler");
        if (d != null) { s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 90 : 0)); bekle(1600); }
        s.dok("bos-klasor");
        de("bos-klasor", s.var("Bu klasör boş") && s.var("Hızlı not") && s.var("Yeni tuval"));
        v = ustteki("Hızlı not");
        for (int i = 0; i < 20 && !defterde(); i++) { bekle(700); if (i == 4 && s.var("Oluştur")) s.dokunAd("Oluştur", 600); }
        boolean acildi = defterde();
        s.resim("klasorden-not");
        bekle(2000);
        String l = s.sh("ls " + Defter.KLASOR + "Dersler").trim();
        de("klasorden-hizli-not", v && acildi && l.contains(".efnotes"), "klasorde", l);
        kitapligaDon();
    }

    // ---- 1, 2, 3, 9, 10: Defter ayarları ----

    private boolean ayarSayfasi(String kapi) {
        menuKapat();
        s.cubukta("Defter ayarları"); s.dokunAd("Defter ayarları", 2000); bekle(900);
        return kapi == null || (dokun(kapi) && s.bekle("Geri", 2500) != null);
    }

    private void ayar() {
        defterAc(K);
        olc("defter-ayarlari", () -> ayarSayfasi(null));
        StringBuilder yok = new StringBuilder();
        for (String a : new String[]{"Kâğıt", "Kenar boşluğu", "Sayfa görünümü", "Salt okunur", "Genişlik"}) if (!s.var(a) && !(a.equals("Genişlik") && s.var("En"))) yok.append(a).append("; ");
        de("defter-ayarlari", yok.length() == 0, "olmayan", yok.toString());
        // Kâğıt: bütün sayfalar, sonra yalnız bu sayfa.
        olc("kagit", () -> dokun("Kâğıt"));
        String once = kagit(K);
        de("kagit-kareli-secilir", dokun("Kareli"));
        String kareli = bekleKagit(K, once, 9000);
        s.resim("kagit-kareli");
        dokun("Bu sayfa");
        s.dok("kagit-bu-sayfa");
        boolean n = dokun("Noktalı");
        String nokta = bekleKagit(K, kareli, 9000);
        int degisen = 0; String[] a1 = kareli.split("\n"), a2 = nokta.split("\n");
        for (int i = 0; i < Math.min(a1.length, a2.length); i++) if (!a1[i].equals(a2[i])) degisen++;
        de("yalniz-bu-sayfa-noktali", n && degisen == 1, "degisenSayfa", degisen);
        menuKapat(); bekle(900);
        s.resim("kagit-sonuc");
        ayarSayfasi("Kâğıt");
        if (kaydirBul("Aralık ve çizgi rengi")) { dokun("Aralık ve çizgi rengi"); s.dok("kagit-ozellestir"); de("ozellestir-acilir", s.ayakta("ozellestir")); } else de("ozellestir-var", false);
        // Kenar boşluğu.
        olc("kenar-boslugu", () -> ayarSayfasi("Kenar boşluğu"));
        once = kagit(K);
        Surucu.Dugum kay = s.bul(x -> x.sinif.endsWith("SeekBar"));
        if (kay != null) {
            s.kaydir(kay.r.left + kay.r.width() * .1f, kay.y(), kay.r.left + kay.r.width() * .5f, kay.y(), 700); bekle(600);
            String b = bekleKagit(K, once, 9000);
            s.dok("kenar-boslugu-verildi");
            de("kenar-boslugu-degisir", true, "dosyadaSayfalarDegisti", !b.equals(once));
        } else de("kenar-surgusu", false);
        menuKapat(); bekle(900); s.resim("kenar-sonuc");
        for (int i = 0; i < 6; i++) { Surucu.Dugum g = s.cubukta("Geri al"); if (g == null || !g.acik) break; s.dokun(g.x(), g.y()); bekle(500); }
        // Sayfa görünümü: üç düzen, iki geçiş; kapatıp açınca durur.
        olc("sayfa-gorunumu", () -> ayarSayfasi("Sayfa görünümü"));
        for (String m : new String[]{"Tek", "Çift", "Kapak"}) { boolean v = ustteki(m); bekle(900); s.resim("duzen-" + m); de("duzen-" + m, v && s.ayakta("duzen")); }
        ustteki("Tek");
        boolean v = ustteki("Kaydırarak"); bekle(700);
        s.dok("gorunum-kaydirarak");
        de("kaydirarak-ayarlari", v && kaydirBul("Kaydırma çubuğu") && s.var("Kendi kendine kaysın"));
        menuKapat(); bekle(700);
        int[] r0 = sayfaResmi();
        s.kaydir(w * .5f, h * .7f, w * .5f, h * .35f, 400); bekle(1200);
        int[] r1 = sayfaResmi();
        s.resim("dikey-kaydi");
        de("kaydirarak-dikey-kayar", Surucu.fark(r0, r1) > .3, "fark", Surucu.fark(r0, r1));
        kitapligaDon(); bekle(1200); defterAc(K);
        ayarSayfasi("Sayfa görünümü"); bekle(500); s.resim("gorunum-yeniden");
        r0 = null;
        ustteki("Çevirerek"); bekle(500); ustteki("Çift"); bekle(500);
        menuKapat(); bekle(800);
        r0 = sayfaResmi(); ileri(); bekle(1500); r1 = sayfaResmi();
        s.resim("yeniden-cevirerek");
        de("cevirerek-calisir", Surucu.fark(r0, r1) > .1 || s.ayakta("cevir"), "fark", Surucu.fark(r0, r1));
    }

    // ---- 6: Sayfalar paneli ----

    private List<String> izler() { List<String> o = new ArrayList<>(); for (Defter.Sayfa p : Defter.oku(s, K).sayfalar) o.add(p.iz.toString()); return o; }

    /** Panelde görünen ilk sayfanın numarası. */
    private int ilkSayfa() { for (Surucu.Dugum d : s.ekran()) if (d.r.top > 125 && d.r.right < w * .5f && d.ad.matches("Sayfa \\d+")) return Integer.parseInt(d.ad.substring(6)); return -1; }

    private Surucu.Dugum sayfa(int no) { return s.bul(d -> d.r.top > 125 && d.r.right < w * .5f && d.ad.equals("Sayfa " + no)); }

    private void panel() {
        defterAc(K);
        new Araclar(s).sec("Kalem");
        // Her sayfa ayırt edilsin: ilk beş sayfanın içeriği zaten farklıdır, değilse sıra dosyadan anlaşılmaz.
        olc("sayfalar-paneli", () -> { panel(true); ustteki("Sayfalar"); });
        // Baştaki liste aşağı çekilince başta kalmalı: her çekişten sonra ilk görünen sayfa yazılır.
        int[] hiz = {200, 200, 200, 200, 120, 400, 800, 200};
        StringBuilder iz = new StringBuilder("ilk " + ilkSayfa());
        boolean basta = ilkSayfa() == 1;
        for (int i = 0; i < hiz.length; i++) {
            Surucu.Dugum k = s.bul(d -> d.kayar && d.r.right < w * .5f && d.r.height() > 400);
            if (k == null) break;
            float x = i == 7 ? k.r.left + 90 : k.x();
            s.kaydir(x, k.r.top + 120, x, k.r.bottom - 120, hiz[i]);
            String yol = s.sonYol; bekle(300); int a = ilkSayfa(); bekle(900); int b = ilkSayfa();
            iz.append(" | ").append(hiz[i]).append(" ms: ").append(a).append(' ').append(b).append(" (").append(yol).append(')');
            if (b != 1) { basta = false; s.resim("panel-kaydi-" + i); arac.panelde(1); }
        }
        s.not("panel-asagi-cekis", iz.toString());
        de("panel-basta-kalir", basta, "iz", iz.toString());
        arac.panelde(1); bekle(900);
        s.dok("panel-basta");
        List<String> once = izler();
        TreeSet<String> ayri = new TreeSet<>(once);
        s.not("sayfa", once.size() + " sayfa, " + ayri.size() + " ayrı");
        // Uzun basıp taşıma: 2. sayfa 4 ile 5'in arasına.
        Surucu.Dugum iki = sayfa(2), dort = sayfa(4), bes = sayfa(5);
        if (iki != null && dort != null) {
            s.kalkmadan = () -> s.resim("basili-kalkti");
            s.kaydirTut(iki.x(), iki.y(), dort.r.right - 4, dort.y(), 900);
            bekle(1200);
            s.resim("tasindi");
            List<String> son = izler();
            for (int i = 0; i < 8 && son.equals(once); i++) { bekle(800); son = izler(); }
            List<String> bek = new ArrayList<>(once);
            String alinan = bek.remove(1);
            boolean ucte = false, dortte = false;
            List<String> x = new ArrayList<>(bek); x.add(2, alinan); ucte = son.equals(x);
            x = new ArrayList<>(bek); x.add(3, alinan); dortte = son.equals(x);
            de("uzun-basip-tasir", son.size() == once.size() && !son.equals(once) && (ucte || dortte), "yerinde", ucte ? "3" : dortte ? "4" : "-", "iki", iki.r.toShortString(), "dort", dort.r.toShortString(), "bes", bes == null ? "-" : bes.r.toShortString());
            s.dokunAd("Geri al", 1500);
            de("tasima-geri-al", bek(() -> izler().equals(once), 9000));
        } else de("panelde-sayfalar", false);
        // Kısa basılı tutup bırakma seçer; Vazgeç/temizle bırakır.
        iki = sayfa(2);
        if (iki != null) { s.uzunBas(iki.x(), iki.y()); bekle(800); s.dok("sayfa-secili"); de("basili-tutunca-secilir", s.var("Seçimi temizle") || s.var("Seçili")); s.dokunAd("Seçimi temizle", 1500); bekle(600); }
        // Kes, iki sayfanın arasındaki artıya basıp koy.
        if (arac.sayfaIsi(2, "Kes")) {
            bek(() -> izler().size() == once.size() - 1, 9000); bekle(900);
            s.dok("kesildi");
            List<Surucu.Dugum> yer = s.hepsi(d -> Surucu.uyar(d, "Buraya yapıştır") && d.r.top > 125);
            de("aralarda-yapistir", yer.size() >= 2 && s.var("Vazgeç"), "yer", yer.size());
            if (!yer.isEmpty()) {
                Surucu.Dugum y = yer.get(yer.size() / 2);
                s.dokun(y.x(), y.y()); bekle(1500);
                s.resim("yapistirildi");
                de("kesilen-konur", bek(() -> izler().size() == once.size() && new TreeSet<>(izler()).equals(ayri), 9000), "sayfa", izler().size());
            }
            for (int i = 0; i < 2; i++) { s.dokunAd("Geri al", 1500); bekle(700); }
            de("kes-yapistir-geri-al", bek(() -> izler().equals(once), 9000));
        } else de("sayfa-menusu-kes", false);
        // Kopyala, sonra vazgeç.
        if (arac.sayfaIsi(1, "Kopyala")) {
            bekle(700); boolean kart = s.var("Vazgeç"); ustteki("Vazgeç");
            de("kopyala-vazgec", kart && !s.var("Buraya yapıştır") && izler().equals(once));
        }
        // Menü sayfaları.
        Surucu.Dugum m = s.bul("Sayfa seçenekleri");
        if (m != null) { olc("sayfa-menusu", () -> s.dokun(m.x(), m.y())); boolean v = dokun("Paylaş"); s.dok("sayfa-menusu-paylas"); de("sayfa-menusu-paylas", v && s.var("Resim (PNG)")); s.geri(); bekle(600); s.geri(); bekle(600); }
        // Tek görünümde sayfalar ayrı durur.
        panel(false); ayarSayfasi("Sayfa görünümü"); ustteki("Tek"); menuKapat(); panel(true); ustteki("Sayfalar"); bekle(1500);
        s.dok("panel-tek");
        Surucu.Dugum p1 = null, p2 = null;
        for (int i = 1; i < 9 && p2 == null; i++) { p1 = sayfa(i); Surucu.Dugum q = sayfa(i + 1); if (p1 != null && q != null && Math.abs(p1.y() - q.y()) < 20) p2 = q; }
        de("tek-gorunumde-ayri", p1 != null && p2 != null && p2.r.left - p1.r.right >= 12, "aralik", p1 == null || p2 == null ? -1 : p2.r.left - p1.r.right);
        panel(false); ayarSayfasi("Sayfa görünümü"); ustteki("Çift"); menuKapat(); panel(true); bekle(1500);
        s.dok("panel-cift");
        p1 = p2 = null;
        for (int i = 1; i < 9 && p2 == null; i++) { p1 = sayfa(i); Surucu.Dugum q = sayfa(i + 1); if (p1 != null && q != null && Math.abs(p1.y() - q.y()) < 20) p2 = q; }
        de("cift-gorunumde-bitisik", p1 != null && p2 != null && p2.r.left - p1.r.right <= 2, "aralik", p1 == null || p2 == null ? -1 : p2.r.left - p1.r.right);
        // Panelden gidilen sayfa şu anki sayfadır: yer imi ona konur.
        panel(false);
    }

    // ---- 13: İçindekiler ----

    private Surucu.Dugum yazilan() { return s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 4000); }

    private void icindekiler() {
        defterAc("Kucuk1");
        panel(true);
        olc("icindekiler-bos", () -> ustteki("İçindekiler"));
        de("baslik-yok", s.var("Henüz başlık yok"));
        boolean v = s.dokunAd("Başlık ekle", 1200) || s.dokunAd("Bu sayfaya başlık ekle", 1200);
        Surucu.Dugum y = yazilan();
        s.dok("baslik-penceresi");
        if (y != null) { s.yaziGir(y, "Birinci konu"); bekle(500); }
        ekle();
        de("baslik-eklenir", v && y != null && s.bekle("Birinci konu", 4000) != null);
        v = s.dokunAd("Bu sayfaya başlık ekle", 2000); y = yazilan();
        if (y != null) { s.yaziGir(y, "Alt konu"); bekle(500); }
        s.dokunAd("Alt başlık", 1500); bekle(400); ekle();
        s.dok("basliklar");
        de("alt-baslik-eklenir", v && s.bekle("Alt konu", 4000) != null);
        // Menüsü: başlık yap, yeniden adlandır, sil.
        List<Surucu.Dugum> m = s.hepsi(d -> Surucu.uyar(d, "Başlık seçenekleri"));
        if (m.size() >= 2) {
            s.dokun(m.get(1).x(), m.get(1).y()); bekle(700); s.dok("baslik-menusu");
            boolean yap = s.var("Başlık yap");
            dokun("Yeniden adlandır"); y = yazilan(); if (y != null) { s.yaziGir(y, "İkinci konu"); bekle(500); }
            duruncaBas("Yeniden adlandır");
            de("baslik-adi-degisir", yap && s.var("İkinci konu") && !s.var("Alt konu"));
            m = s.hepsi(d -> Surucu.uyar(d, "Başlık seçenekleri"));
            if (m.size() >= 2) { s.dokun(m.get(1).x(), m.get(1).y()); bekle(700); dokun("Başlığı sil"); bekle(600); }
            de("baslik-silinir", !s.var("İkinci konu") && s.var("Birinci konu"));
        } else de("baslik-menusu", false, "bulunan", m.size());
        kitapligaDon(); bekle(1200); defterAc("Kucuk1"); panel(true); ustteki("İçindekiler");
        de("baslik-durur", s.bekle("Birinci konu", 4000) != null);
        panel(false);
    }

    /** Penceredeki onay düğmesi: "Ekle" adı çubukta da var, en son çizilen penceredekidir. */
    private void ekle() { duruncaBas("Ekle"); }

    private void duruncaBas(String ad) {
        // Klavye açılırken pencere yukarı kayar: yeri durulmadan basılmaz.
        s.bekle(ad, 6000);
        Surucu.Dugum e = s.sonuncu(ad);
        for (int i = 0; i < 12 && e != null; i++) { bekle(350); Surucu.Dugum y = s.sonuncu(ad); if (y != null && y.y() == e.y()) break; e = y; }
        if (e != null) s.dokun(e.x(), e.y());
        bekle(1200);
    }

    // ---- hazır ajanda: 13 (ay ve gün), 7 (arama), 11 (PDF renkleri) ----

    private TreeSet<String> dosyalar() { TreeSet<String> t = new TreeSet<>(); for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.contains(".")) t.add(x.trim()); return t; }

    private void ajanda() {
        kitapligaDon();
        yeni("Ajanda"); bekle(2500);
        duruncaBas("Oluştur");
        if (s.bekle("Kütüphane", 90000) == null) { de("ajanda-olusur", false); return; }
        bekle(6000);
        panel(true);
        olc("ajanda-icindekiler", () -> ustteki("İçindekiler"));
        de("ajanda-aylar", kaydirBul("Mart") && s.var("Ocak"));
        int[] r0 = sayfaResmi();
        dokun("Mart"); bekle(2500);
        s.dok("ajanda-mart");
        int[] r1 = sayfaResmi();
        de("aya-gider", Surucu.fark(r0, r1) > .5, "fark", Surucu.fark(r0, r1));
        Surucu.Dugum g = null; Surucu.Dugum mart = s.bul("Mart");
        for (Surucu.Dugum d : s.ekran()) if (Surucu.uyar(d, "Genişlet") && mart != null && Math.abs(d.y() - mart.y()) < 30) g = d;
        if (g != null) { s.dokun(g.x(), g.y()); bekle(1200); }
        s.dok("ajanda-gunler");
        Surucu.Dugum on = s.bul(d -> d.r.right < w * .5f && d.r.top > 200 && d.yazi.equals("10"));
        if (on != null) { s.dokun(on.x(), on.y()); bekle(2500); int[] r2 = sayfaResmi(); s.resim("ajanda-gun"); de("gune-gider", Surucu.fark(r1, r2) > .3, "fark", Surucu.fark(r1, r2)); } else de("ajanda-gunleri", false);
        ustteki("Sayfalar"); bekle(2500); s.dok("ajanda-sayfalar");
        panel(false);
        // Arama.
        s.cubukta("Ara");
        olc("ara-bos", () -> s.dokunAd("Ara", 1500));
        de("ara-acilir", s.var("Defterde ara") && s.var("Tam kelime"));
        Surucu.Dugum y = yazilan();
        if (y != null) s.yaziGir(y, "Mart");
        boolean bulundu = s.bekle(l -> { for (Surucu.Dugum d : l) if (d.yazi.equals("sonuç")) return d; return null; }, 30000) != null;
        bekle(2500);
        s.dok("ara-sonuc");
        de("ara-bulur", bulundu);
        r0 = sayfaResmi();
        for (int i = 0; i < 6; i++) { s.dokunAd("Sonraki eşleşme", 1500); bekle(500); }
        bekle(1800); r1 = sayfaResmi(); s.resim("ara-ilerledi");
        de("ara-ilerler", Surucu.fark(r0, r1) > .1, "fark", Surucu.fark(r0, r1));
        s.dokunAd("Aramayı temizle", 1500); bekle(900);
        y = yazilan(); if (y != null) s.yaziGir(y, "zzqx");
        de("ara-yok", s.bekle("Eşleşme yok", 30000) != null);
        s.resim("ara-yok");
        s.dokunAd("Aramayı kapat", 1500); bekle(1200);
        de("ara-kapanir", !s.var("Defterde ara") && defterde());
        // PDF renkleri.
        double acik0 = isik();
        ayarSayfasi("Sayfa görünümü");
        if (!kaydirBul("PDF renkleri")) { de("pdf-renkleri-kapisi", false); menuKapat(); return; }
        olc("pdf-renkleri", () -> dokun("PDF renkleri"));
        double[] v = new double[4]; String[] ad = {"Sıcak", "Gece", "Loş", "Normal"};
        for (int i = 0; i < 4; i++) { ustteki(ad[i]); bekle(2500); v[i] = isikDisarida(); s.resim("pdf-" + ad[i]); }
        menuKapat();
        s.not("pdf-isik", String.format(java.util.Locale.US, "önce %.0f, sıcak %.0f, gece %.0f, loş %.0f, normal %.0f", acik0, v[0], v[1], v[2], v[3]));
        de("gece-karartir", v[1] < v[3] - 60, "gece", v[1], "normal", v[3]);
        de("normal-geri-gelir", Math.abs(isik() - acik0) < 4, "once", acik0, "sonra", isik());
    }

    /** Ayar penceresi sağ üstte durur: yalnız sol alttaki sayfanın parlaklığı. */
    private double isikDisarida() {
        Bitmap b = s.tamResim(); if (b == null) return -1;
        long t = 0; int n = 0;
        for (int y = Math.round(b.getHeight() * .35f); y < b.getHeight() * .62f; y += 6) for (int x = Math.round(b.getWidth() * .05f); x < b.getWidth() * .3f; x += 6) { int c = b.getPixel(x, y); t += Color.red(c) + Color.green(c) + Color.blue(c); n += 3; }
        b.recycle();
        return t / (double) n;
    }

    // ---- 8: Cetvel ----

    private String aci() { Surucu.Dugum d = s.bul(x -> x.r.top > 125 && x.isim().matches("-?\\d+([.,]\\d+)?°")); if (d == null) d = s.bul(x -> x.r.top > 125 && x.yazi.contains("°")); return d == null ? "-" : d.isim(); }

    private void cetvel() {
        defterAc("Kucuk2");
        arac.sec("Kalem");
        s.cubukta("Cetvel");
        int[] r0 = sayfaResmi();
        olc("cetvel", () -> s.dokunAd("Cetvel", 1500));
        Surucu.Dugum sag = s.bul("Cetveli sağa döndür"), sol = s.bul("Cetveli sola döndür");
        String a0 = aci();
        de("cetvel-cubugu", sag != null && sol != null && s.var("Yer") && s.var("Açı"), "aci", a0);
        if (sag == null || sol == null) return;
        for (int i = 0; i < 5; i++) { Surucu.Dugum d = s.bul("Cetveli sağa döndür"); if (d != null) s.dokun(d.x(), d.y()); bekle(250); }
        bekle(400); String a5 = aci(); s.dok("cetvel-5");
        de("bes-dokunus-bes-derece", a5.replaceAll("[^0-9]", "").equals("5"), "once", a0, "sonra", a5);
        Surucu.Dugum d = s.bul("Cetveli sağa döndür");
        if (d != null) { s.basKaldir(d.x(), d.y(), 1500, Surucu.PARMAK); bekle(500); }
        String au = aci();
        s.resim("cetvel-basili");
        de("basili-tutunca-surer", say(au) > 8, "aci", au);
        d = s.bul(x -> x.r.top > 125 && x.yazi.contains("°"));
        if (d != null) { s.dokun(d.x(), d.y()); bekle(900); }
        de("acidan-yatay", say(aci()) == 0, "aci", aci());
        // Kilitler.
        dokun("Açı");
        d = s.bul("Cetveli sağa döndür"); if (d != null) { s.dokun(d.x(), d.y()); bekle(500); }
        de("aci-kilidi", say(aci()) == 0, "aci", aci());
        dokun("Açı");
        int[] r1 = sayfaResmi();
        dokun("Yer");
        d = s.bul("Yer");
        float cy = d == null ? h * .5f : d.y();
        s.kaydir(w * .12f, cy - 40, w * .12f, cy + 160, 500); bekle(900);
        s.dok("cetvel-kilitli");
        Surucu.Dugum e = s.bul("Yer");
        de("yer-kilidi", e != null && Math.abs(e.y() - cy) < 6, "once", cy, "sonra", e == null ? -1 : e.y());
        dokun("Yer");
        s.kaydir(w * .12f, cy - 40, w * .12f, cy + 160, 500); bekle(900);
        e = s.bul("Yer");
        de("cetvel-tasinir", e != null && e.y() - cy > 100, "once", cy, "sonra", e == null ? -1 : e.y());
        // Kenarından çizilen çizgi düzdür: noktaların y'si aynı kalır. Orta çizgiyi geçince iki sayfaya birer parça düşer.
        if (e != null) {
            Defter o = dosya("Kucuk2", 1500);
            float ust = kenar(e.y());
            float[][] n = new float[24][]; for (int i = 0; i < n.length; i++) n[i] = new float[]{w * .1f + i * w * .03f, ust - 6 + (float) Math.sin(i) * 9};
            s.kalem(n, 900);
            Defter y = dosya("Kucuk2", 3500);
            s.resim("cetvelle-cizgi");
            double yay = -1;
            JSONArray p = sayfalar("Kucuk2");
            for (int i = 0; i < p.length(); i++) if (y.sayfalar.get(i).iz.size() > (i < o.sayfalar.size() ? o.sayfalar.get(i).iz.size() : 0)) { JSONArray it = p.optJSONObject(i).optJSONArray("items"); JSONArray sm = it.optJSONObject(it.length() - 1).optJSONArray("samples"); if (sm != null) { double en = 1e9, cok = -1e9; for (int k = 0; k < sm.length(); k++) { double v = sm.optJSONArray(k).optDouble(1); en = Math.min(en, v); cok = Math.max(cok, v); } yay = cok - en; } }
            de("cetvelle-duz-cizilir", (y.oge() == o.oge() + 1 || y.oge() == o.oge() + 2) && yay >= 0 && yay < 1.5, "eklenen", y.oge() - o.oge(), "yOynama", yay);
        }
        s.cubukta("Cetvel"); s.dokunAd("Cetvel", 1500); bekle(900);
        de("cetvel-kapanir", !s.var("Cetveli sağa döndür"));
    }

    private static int say(String a) { String r = a.replaceAll("[^0-9]", ""); return r.isEmpty() ? -1 : Integer.parseInt(r); }

    /** Cetvelin üst kenarı: gövde 104 dp kalındır, çubuk alt kenara yakındır. */
    private float kenar(int cubuk) {
        Bitmap b = s.tamResim(); if (b == null) return cubuk - 110;
        float o = b.getWidth() / w; int x = Math.round(w * .8f * o); int bulunan = -1;
        for (int y = Math.round((cubuk - 175) * o); y < cubuk * o - 20; y++) { int c = b.getPixel(x, y), c2 = b.getPixel(x, y + 1); if (Math.abs(Color.red(c) - Color.red(c2)) + Math.abs(Color.green(c) - Color.green(c2)) + Math.abs(Color.blue(c) - Color.blue(c2)) > 12) { bulunan = y; break; } }
        b.recycle();
        return bulunan < 0 ? cubuk - 110 : bulunan / o;
    }

    // ---- 15, 16, 17, 18, 21: araç menüleri ----

    private void aracMenusu(String ad) { menuKapat(); arac.sec(ad); Surucu.Dugum d = s.cubukta(ad); if (d != null) s.dokun(d.x(), d.y()); bekle(900); }

    private void araclar() {
        defterAc("Kucuk2");
        Defter bos = dosya("Kucuk2", 1500);
        // Silgi: "Dokunduğum yer" çizgiyi böler, "Bütün çizgi" siler.
        arac.sec("Kalem");
        float y0 = h * .62f;
        s.kalem(new float[][]{{w * .56f, y0}, {w * .7f, y0}, {w * .86f, y0}}, 300);
        int bir = dosya("Kucuk2", 2800).oge();
        olc("silgi", () -> aracMenusu("Silgi"));
        boolean v = dokun("Dokunduğum yer"); s.resim("silgi-alan"); menuKapat();
        s.kalem(new float[][]{{w * .7f, y0 - 50}, {w * .7f, y0 + 50}}, 500);
        int iki = dosya("Kucuk2", 2800).oge();
        de("silgi-dokundugum-yer", v && bir == bos.oge() + 1 && iki == bir + 1, "bos", bos.oge(), "cizilince", bir, "silince", iki);
        s.resim("silgi-boldu");
        aracMenusu("Silgi"); v = dokun("Bütün çizgi"); menuKapat();
        s.kalem(new float[][]{{w * .6f, y0 - 50}, {w * .6f, y0 + 50}}, 500);
        int uc = dosya("Kucuk2", 2800).oge();
        de("silgi-butun-cizgi", v && uc == iki - 1, "once", iki, "sonra", uc);
        // Şekil: menüden seçilen şekil çizilir, seçenekler açılır.
        olc("sekil", () -> aracMenusu("Şekil"));
        for (String k : new String[]{"Dikdörtgen", "Elips", "Yıldız"}) {
            if (!s.menuAcik()) aracMenusu("Şekil");
            v = kaydirBul(k) && ustteki(k);
            menuKapat(); arac.sec("Şekil");
            int n = dosya("Kucuk2", 1200).oge();
            s.kalem(new float[][]{{w * .56f, h * .48f}, {w * .7f, h * .54f}}, 400);
            Defter d = dosya("Kucuk2", 2800);
            s.resim("sekil-" + k);
            de("sekil-" + k, v && d.oge() == n + 1, "eklenen", d.oge() - n);
            s.dokun(w * .2f, h * .8f); bekle(400);
            s.dokunAd("Geri al", 1500); bekle(500);
        }
        // Bant: üç biçim, desen, hepsini aç/kapat.
        olc("bant", () -> aracMenusu("Bant"));
        s.not("bant-menusu", adlar());
        String[] bicim = {"Düz", "Dikdörtgen", "Serbest"};
        for (int i = 0; i < 3; i++) {
            if (!s.menuAcik()) aracMenusu("Bant");
            v = ustteki(bicim[i]); if (i == 1) ustteki("Çizgili");
            menuKapat();
            int n = dosya("Kucuk2", 1200).oge();
            float yy = h * (.46f + .06f * i);
            s.kalem(new float[][]{{w * .56f, yy}, {w * .7f, yy + 30}, {w * .86f, yy + 40}}, 400);
            int m = dosya("Kucuk2", 2800).oge();
            de("bant-" + bicim[i], v && m == n + 1, "eklenen", m - n);
        }
        s.resim("bantlar");
        aracMenusu("Bant"); v = kaydirBul("Hepsini aç") && dokun("Hepsini aç"); s.resim("bantlar-acik"); boolean v2 = dokun("Hepsini kapat"); menuKapat();
        de("bant-ac-kapat", v && v2);
        // Renk seçici: iki sekme, ayrıntısı "renk" bölümünde.
        aracMenusu("Kalem"); s.dok("kalem-menusu");
        Surucu.Dugum sec = s.bul("Seç") != null ? null : s.bul(d -> d.r.top > 125 && (d.isim().contains("Renk") || d.isim().contains("renk")));
        if (sec != null) { olc("renk-secici", () -> s.dokun(sec.x(), sec.y())); de("renk-secici", s.ayakta("renk-secici") && s.var("Renk örnekleri") && s.var("Tayf")); }
        menuKapat();
        // Ekle.
        menuKapat(); s.cubukta("Ekle");
        olc("ekle", () -> s.dokunAd("Ekle", 1500));
        StringBuilder yok = new StringBuilder();
        for (String k : new String[]{"Resim", "Fotoğraf çek", "Fotoğraftan sayfa", "Ses kaydet", "Dosyadan ses"}) if (!s.var(k)) yok.append(k).append("; ");
        de("ekle-menusu", yok.length() == 0, "olmayan", yok.toString());
        menuKapat();
    }

    private String adlar() { StringBuilder b = new StringBuilder(); for (Surucu.Dugum d : s.ekran()) if (d.r.top > 125 && !d.isim().isEmpty()) b.append(d.isim()).append("; "); return b.toString(); }

    // ---- renk seçici ----

    /** Seçicinin altındaki Hex kutusunda yazan. */
    private String hex() { Surucu.Dugum d = s.bul(x -> x.yazi.matches("[0-9A-F]{6}")); return d == null ? "" : d.yazi; }

    private static int kanal(String hex, int k) { return hex.length() < 6 ? -999 : Integer.parseInt(hex.substring(k * 2, k * 2 + 2), 16); }

    private static boolean yakin(String hex, int r, int g, int b, int pay) { return Math.abs(kanal(hex, 0) - r) <= pay && Math.abs(kanal(hex, 1) - g) <= pay && Math.abs(kanal(hex, 2) - b) <= pay; }

    private String kutular() {
        StringBuilder b = new StringBuilder();
        for (Surucu.Dugum d : s.ekran()) if (d.yazi.matches("[0-9]{1,3}") && d.sinif.contains("EditText")) b.append(d.yazi).append(' ');
        return b.toString().trim();
    }

    /** İki sekme aynı boyda durur; kareden ve tayftan seçilen renk kutulara ve kaleme geçer. */
    private void renk() {
        defterAc("Kucuk2");
        aracMenusu("Kalem");
        Surucu.Dugum d = s.bul(x -> x.r.top > 125 && x.isim().equals("Özel renk seç"));
        if (d == null) { de("renk-acilir", false, "menude", adlar()); return; }
        olc("renk-acilis", () -> s.dokun(d.x(), d.y()));
        s.dok("renk-ornekleri");
        Surucu.Dugum t = s.bekle("Tayf", 3000), h1 = s.bul("Hex"), g = s.bul("Kırmızı, yeşil, mavi");
        StringBuilder yok = new StringBuilder();
        for (String k : new String[]{"Renk örnekleri", "Tayf", "Hex", "R", "G", "B", "Ekrandan renk seç"}) if (!s.var(k)) yok.append(k).append("; ");
        de("renk-iki-sekme", t != null && h1 != null && g == null && yok.length() == 0, "olmayan", yok.toString());
        if (t == null || h1 == null) { menuKapat(); return; }
        // Menüler ekranın beşte dördü boyda çizilir. Karenin solu Hex yazısının 59 dp solunda, altı 28 dp üstünde; eni 260 dp.
        float dp = 270 / 160f * .8f, en = 260 * dp, alt = h1.r.top - 28 * dp, ust = alt - en;
        int sol = Math.round(h1.r.left - 59 * dp);
        s.not("renk-kare", sol + "," + Math.round(ust) + " " + Math.round(sol + en) + "," + Math.round(alt));
        int[][] beklenen = {{0, 5, 255, 0, 0}, {8, 5, 0, 79, 255}, {4, 5, 39, 255, 0}, {12, 12, 0, 0, 0}, {0, 12, 255, 255, 255}};
        StringBuilder iz = new StringBuilder(); boolean hepsi = true;
        for (int[] b : beklenen) {
            s.dokun(sol + (b[0] + .5f) * en / 13, ust + (b[1] + .5f) * en / 13); bekle(500);
            String v = hex(); boolean o = yakin(v, b[2], b[3], b[4], 2); hepsi &= o;
            iz.append(b[0]).append(',').append(b[1]).append(':').append(v).append(o ? " " : "! ");
        }
        de("renk-kareden-secilir", hepsi, "iz", iz.toString());
        // Basılı kaydırınca parmağın altındaki renk büyür, bırakılan yerdeki seçilir.
        s.kalkmadan = () -> s.resim("renk-buyutec");
        s.yol(new float[][]{{sol + .5f * en / 13, ust + 5.5f * en / 13}, {sol + 10.5f * en / 13, ust + 5.5f * en / 13}}, 500, Surucu.PARMAK, 500);
        bekle(600);
        String v = hex(); de("renk-kaydirarak-secilir", yakin(v, 157, 0, 255, 3), "hex", v);
        s.dok("renk-kaydirildi");
        dokun("Tayf"); s.dok("renk-tayf");
        Surucu.Dugum h2 = s.bul("Hex");
        de("renk-sekmede-boy-degismez", h2 != null && Math.abs(h2.r.top - h1.r.top) <= 1 && hex().equals(v), "once", String.valueOf(h1.r), "sonra", h2 == null ? "-" : String.valueOf(h2.r), "hex", hex());
        s.yol(new float[][]{{sol + en * .5f, ust + en * .5f}, {sol + en * .75f, ust + en * .25f}}, 400, Surucu.PARMAK, 0); bekle(600);
        String a = hex();
        float cubuk = alt - 12 * dp;
        s.yol(new float[][]{{sol + en * .5f, cubuk}, {sol + en * .34f, cubuk}}, 400, Surucu.PARMAK, 0); bekle(600);
        String c = hex();
        s.dok("renk-tayf-secildi");
        de("renk-tayftan-secilir", !a.isEmpty() && !a.equals(v) && !c.equals(a) && kanal(c, 1) > kanal(c, 0) && kanal(c, 1) > kanal(c, 2), "alan", a, "cubuk", c, "kutular", kutular());
        dokun("Renk örnekleri");
        s.dokun(sol + 8.5f * en / 13, ust + 5.5f * en / 13); bekle(500);
        String son = hex();
        menuKapat();
        Defter o = dosya("Kucuk2", 1500);
        s.kalem(new float[][]{{w * .56f, h * .5f}, {w * .7f, h * .52f}, {w * .86f, h * .5f}}, 300);
        Defter y = dosya("Kucuk2", 2800);
        List<String> yeni = y.yeniler(o);
        s.resim("renk-yazildi");
        de("renk-kaleme-gecer", yeni.size() == 1 && yeni.get(0).contains("|" + kanal(son, 0) + " " + kanal(son, 1) + " " + kanal(son, 2) + " "), "hex", son, "yeni", String.join(";", yeni));
        // Seçilen renk son kullanılanların başına geçer; oradan bir dokunuşla geri gelir.
        aracMenusu("Kalem");
        Surucu.Dugum d2 = s.bul(x -> x.r.top > 125 && x.isim().equals("Özel renk seç"));
        if (d2 != null) { s.dokun(d2.x(), d2.y()); bekle(900); }
        s.dok("renk-son-kullanilanlar");
        s.dokun(sol + en - 8, ust + en - 8); bekle(500);
        s.dokun(sol + 13 * dp, ust - 23 * dp); bekle(500);
        de("renk-son-kullanilan", hex().equals(son), "hex", hex(), "beklenen", son);
        menuKapat();
    }

    // ---- 19: seçim çubuğu ----

    private void secim() {
        defterAc("Kucuk1");
        if (panelAcik()) panel(false);
        ileri(); bekle(1200);
        arac.sec("Kalem");
        Defter o = dosya("Kucuk1", 1500);
        yaz(3, w * .58f, h * .5f);
        Defter c = dosya("Kucuk1", 2800);
        arac.sec("Kement");
        s.kalem(new float[][]{{w * .54f, h * .45f}, {w * .84f, h * .45f}, {w * .84f, h * .55f}, {w * .54f, h * .55f}, {w * .54f, h * .45f}}, 600);
        bekle(900);
        s.dok("secim-cubugu");
        StringBuilder yok = new StringBuilder();
        for (String k : new String[]{"Renk ve kalınlık", "Kopyala", "Kes", "Çoğalt", "Katman sırası", "Kilitle", "Diğer", "Sil"}) if (!s.var(k)) yok.append(k).append("; ");
        de("secim-cubugu", yok.length() == 0, "olmayan", yok.toString());
        olc("secim-renk", () -> s.dokunAd("Renk ve kalınlık", 1500));
        s.dokunAd("Yeşil", 1500); bekle(900);
        s.resim("secim-renk-secildi");
        s.geri(); bekle(500);
        Defter d = dosya("Kucuk1", 2800);
        int say = 0; List<String> e1 = c.yeniler(o), e2 = d.yeniler(o); for (String x : e2) if (!e1.contains(x)) say++;
        de("secilenin-rengi-degisir", e2.size() == 3 && say >= 1, "degisen", say, "once", String.join(";", e1), "sonra", String.join(";", e2));
        if (!s.var("Diğer")) { arac.sec("Kement"); s.kalem(new float[][]{{w * .54f, h * .45f}, {w * .84f, h * .45f}, {w * .84f, h * .55f}, {w * .54f, h * .55f}, {w * .54f, h * .45f}}, 600); bekle(900); }
        dokun("Diğer"); s.dok("secim-diger");
        de("secim-diger", s.var("Yatay çevir") && s.var("Dikey çevir") && s.var("Resim olarak kopyala"));
        s.geri(); bekle(500);
        dokun("Katman sırası"); s.dok("secim-katman");
        de("secim-katman", s.var("En öne") && s.var("En arkaya"));
        s.geri(); bekle(500);
        s.dokunAd("Sil", 1500);
        de("secilen-silinir", dosya("Kucuk1", 2800).oge() == o.oge());
        // Sticker ve resimde renk yuvarlağı çıkmaz.
        kitapligaDon();
        ek.stickerKur();
        defterAc(K);
        Surucu.Dugum st = ek.stickerAra();
        if (st == null) { de("sticker-bulunur", false); return; }
        s.dokun(st.x(), st.y());
        android.graphics.Rect m = ek.durgunMagenta(9000);
        if (!s.var("Kilitle") && m != null) { s.basKaldir(m.centerX(), m.centerY(), 45, Surucu.PARMAK); bekle(1500); }
        s.dok("sticker-secili");
        de("stickerda-renk-yok", s.var("Kilitle") && s.var("Sil") && !s.var("Renk ve kalınlık"));
    }

    /**
     * Kement art arda: üç çizginin çevresine her seferinde başka hızla ve araç seçildikten başka süre sonra çizilir.
     * Çizgiler kısa ve uzun beklemelerle yazılır: kayıt sürerken de, bittikten sonra da seçmelidir.
     */
    private void kement() {
        defterAc("Kucuk1");
        if (panelAcik()) panel(false);
        ileri(); bekle(1200);
        int kacan = 0, deneme = 0;
        for (int i = 0; i < 48; i++) {
            int yazdiktan = new int[]{0, 700, 1400, 2800}[i % 4], sectikten = new int[]{0, 250, 900}[i % 3], sure = new int[]{300, 600, 1100}[(i / 3) % 3];
            boolean parmak = i % 8 == 7;
            if (i % 6 == 0) { arac.sec("Kalem"); yaz(3, w * .58f, h * .5f); bekle(yazdiktan); }
            arac.sec("Kement");
            bekle(sectikten);
            float[][] yol = {{w * .54f, h * .45f}, {w * .84f, h * .45f}, {w * .84f, h * .55f}, {w * .54f, h * .55f}, {w * .54f, h * .45f}};
            if (parmak) { arac.sec("Kalem"); bekle(200); arac.sec("Kement"); bekle(sectikten); }
            s.kalem(yol, sure);
            deneme++;
            boolean v = bek(() -> s.var("Kilitle"), 3000);
            if (!v) {
                kacan++;
                s.yaz(Surucu.j("tur", "kement-kacan", "deneme", i, "yazdiktan", yazdiktan, "sectikten", sectikten, "sure", sure, "yeniYazi", i % 6 == 0));
                if (kacan <= 6) s.dok("kement-kacan-" + i);
            }
            if (i % 6 == 5) { if (v) s.dokunAd("Sil", 1500); bekle(600); }
            else { s.basKaldir(w * .7f, h * .66f, 45, Surucu.KALEM); bekle(450); }
            if (!defterde()) { s.not("defterden-cikti", i); defterAc("Kucuk1"); }
        }
        de("kement-her-seferinde-secer", kacan == 0, "kacan", kacan, "deneme", deneme);
    }

    // ---- 22: tuval ----

    /** Yeni bir tuval oluşturup açar; adını, açılmazsa null verir. */
    String tuvalAc() {
        kitapligaDon();
        yeni("Yeni tuval"); bekle(1500);
        TreeSet<String> once = dosyalar();
        duruncaBas("Oluştur");
        // Tuval kitaplığa konur, dokununca açılır.
        bek(() -> dosyalar().size() > once.size(), 9000);
        String ad = null; for (String x : dosyalar()) if (!once.contains(x)) ad = x.substring(0, x.lastIndexOf('.'));
        s.not("yeni-tuval", ad);
        // "Tuval ayarları" çubuğun sonundadır, dar ekranda kaydırınca görünür.
        for (int i = 0; i < 4 && ad != null && !defterde(); i++) { s.dokunAd(ad, 3000); s.bekle("Kement", 9000); }
        return defterde() ? ad : null;
    }

    private void tuval() {
        boolean acildi = tuvalAc() != null;
        de("tuval-acilir", acildi);
        if (!acildi) return;
        bekle(1500);
        Surucu.Dugum ta = s.cubukta("Tuval ayarları"); if (ta == null) { de("tuval-ayarlari", false); return; }
        olc("tuval-ayarlari", () -> s.dokun(ta.x(), ta.y()));
        de("tuval-ayarlari", s.var("Zemin") && s.var("Kayıtlı görünümler") && s.var("Hepsini sığdır"));
        olc("tuval-zemin", () -> dokun("Zemin"));
        int[] r = null;
        for (String z : new String[]{"Boş", "Çizgili", "Noktalı", "Kareli"}) {
            boolean v = ustteki(z); bekle(900);
            int[] y = sayfaResmi(); s.resim("zemin-" + z);
            de("zemin-" + z, v && (r == null || Surucu.fark(r, y) > .05), "fark", r == null ? -1 : Surucu.fark(r, y)); r = y;
        }
        List<Surucu.Dugum> sb = s.hepsi(x -> x.sinif.endsWith("SeekBar"));
        for (Surucu.Dugum b : sb) { s.dokun(b.r.left + b.r.width() * .75f, b.y()); bekle(600); }
        s.dok("zemin-surguler");
        de("zemin-surguleri", sb.size() >= 2 && s.ayakta("zemin"), "surgu", sb.size());
        s.geri(); bekle(500); dokun("Kayıtlı görünümler"); s.dok("tuval-gorunumler");
        for (int i = 0; i < 4 && s.var("Kayıtlı görünümler"); i++) { s.geri(); bekle(500); }
        yaz(4, w * .4f, h * .4f); bekle(1500); s.resim("tuval-yazi");
    }
}
