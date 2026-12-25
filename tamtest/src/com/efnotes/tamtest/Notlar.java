package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Yapışkan not: çubuktan eklenir, üstüne yazılır; taşınınca, büyüyüp dönünce, kilitlenip silinince yazısı da onunla gider;
 * çok notlu sayfada kareler ne tutar. Yanında yeni şablonlar ve silgi eldeyken Geçici kalem.
 */
final class Notlar extends Ortak {
    private static final String K = "Kucuk0", B = "notlar", NOT = "Yapışkan not";
    /** Notun resmindeki pay: kâğıt 200 birim, iki yanında gölge için 16'şar. */
    private static final double PAY = 16.0 / 232, KAGIT = 200.0 / 232;
    private static final String[] BICIM = {"Klasik", "Kıvrık köşe", "Bantlı", "Raptiyeli", "Ataşlı", "Yırtık kenar", "Konuşma balonu", "Etiket"};
    private final Ek ek;
    private final Araclar arac;
    private final Temel t;

    Notlar(Surucu s) { super(s); ek = new Ek(s); arac = new Araclar(s); t = new Temel(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    private void bolum(String ad, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "hata", android.util.Log.getStackTraceString(e)); s.resim("hata-" + ad); }
        de(ad + "-ayakta", s.ayakta(ad));
    }

    void kos(String bolum) {
        hazirla(K, "Kucuk1");
        boolean hepsi = bolum.equals("hepsi");
        if (hepsi || bolum.contains("not")) bolum("not", this::not);
        if (hepsi || bolum.contains("ustune")) bolum("ustune", this::ustune);
        if (hepsi || bolum.contains("gecici")) bolum("gecici", this::gecici);
        if (hepsi || bolum.contains("sablon")) bolum("sablon", this::sablonlar);
        if (hepsi || bolum.contains("soguk")) bolum("soguk", this::soguk);
        if (hepsi || bolum.contains("hiz")) bolum("hiz", this::hiz);
        s.not("bellek", s.bellek());
    }

    private void menuKapat() { for (int i = 0; i < 5 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(500); } }

    private void defterAc() { if (defterde() && K.equals(acik)) { panel(false); menuKapat(); return; } kitapligaDon(); ac(K); bekle(1800); panel(false); menuKapat(); }

    private boolean ustteki(String ad) {
        for (int i = 0; i < 8; i++) { Surucu.Dugum d = null; for (Surucu.Dugum x : s.ekran()) if (Surucu.uyar(x, ad) && x.r.top > 125) d = x; if (d != null) { s.dokun(d.x(), d.y()); bekle(400); return true; } bekle(400); }
        s.not("bulunamadi", ad + " (menüde)");
        return false;
    }

    // ---- dosyadaki durum ----

    /** Defterdeki son not ve ondan sonra çizilenler: her çizginin ilk ve son noktası, notun kendi eksenlerinde, not genişliğine göre. */
    private static final class Durum {
        double[] r = {0, 0, 0, 0};
        double aci;
        boolean kilit;
        int sayfa = -1, resim, cizgi, dosya, kilitliCizgi;
        final List<double[]> yer = new ArrayList<>();

        @Override public String toString() {
            StringBuilder b = new StringBuilder(String.format(Locale.US, "sayfa %d x%.0f y%.0f w%.0f h%.0f a%.2f kilit %b resim %d dosya %d çizgi %d", sayfa, r[0], r[1], r[2], r[3], aci, kilit, resim, dosya, cizgi));
            for (double[] y : yer) b.append(String.format(Locale.US, " (%.3f %.3f)", y[0], y[1]));
            return b.toString();
        }
    }

    private Durum durum() {
        bekle(2600);
        Durum d = new Durum();
        JSONArray p = ek.sayfalar(K);
        java.util.Set<String> dosya = new java.util.TreeSet<>();
        for (int i = 0; i < p.length(); i++) {
            JSONArray it = p.optJSONObject(i).optJSONArray("items");
            for (int j = 0; it != null && j < it.length(); j++) {
                JSONObject o = it.optJSONObject(j);
                String tur = o.optString("kind", "stroke");
                if ("image".equals(tur)) {
                    JSONArray r = o.optJSONArray("rect");
                    d.resim++; d.sayfa = i; d.aci = o.optDouble("angle", 0); d.kilit = o.optBoolean("locked");
                    for (int k = 0; k < 4; k++) d.r[k] = r.optDouble(k);
                    for (java.util.Iterator<String> a = o.keys(); a.hasNext(); ) { String ad = a.next(), v = o.optString(ad); if (v.contains(".png") || v.contains(".jpg") || v.contains(".webp")) dosya.add(v); }
                    d.yer.clear(); d.kilitliCizgi = 0;
                } else if ("stroke".equals(tur)) {
                    d.cizgi++;
                    if (d.sayfa != i) continue;
                    JSONArray n = o.optJSONArray("samples");
                    if (o.optBoolean("locked")) d.kilitliCizgi++;
                    for (int u : new int[]{0, n.length() - 1}) {
                        double x = n.optJSONArray(u).optDouble(0) - d.r[0] - d.r[2] / 2, y = n.optJSONArray(u).optDouble(1) - d.r[1] - d.r[3] / 2, c = Math.cos(d.aci), q = Math.sin(d.aci);
                        d.yer.add(new double[]{(x * c + y * q) / d.r[2], (-x * q + y * c) / d.r[2]});
                    }
                }
            }
        }
        d.dosya = dosya.size();
        return d;
    }

    /** Yazı notun üstünde aynı yerinde mi: not genişliğinin en çok %1'i kadar ayrılır. */
    private static boolean yerinde(Durum a, Durum b) {
        if (a.yer.isEmpty() || a.yer.size() != b.yer.size()) return false;
        for (int i = 0; i < a.yer.size(); i++) for (int k = 0; k < 2; k++) if (Math.abs(a.yer.get(i)[k] - b.yer.get(i)[k]) > .01) return false;
        return true;
    }

    private static boolean ayni(Durum a, Durum b) {
        for (int k = 0; k < 4; k++) if (Math.abs(a.r[k] - b.r[k]) > .6) return false;
        return Math.abs(a.aci - b.aci) < .005 && a.cizgi == b.cizgi && a.resim == b.resim && a.yer.size() == b.yer.size() && (a.yer.isEmpty() || yerinde(a, b));
    }

    // ---- ekrandaki not ----

    private Bitmap taban;

    private static boolean sari(int c) { return Color.red(c) > 220 && Color.green(c) > 200 && Color.green(c) < 245 && Color.blue(c) > 105 && Color.blue(c) < 185 && Color.red(c) - Color.blue(c) > 60; }

    /** Notsuz ekranda olmayan sarı alanın çerçevesi (sürücü birimiyle); yoksa null. */
    private Rect sariYer() {
        Bitmap b = s.tamResim();
        if (b == null) return null;
        int en = b.getWidth(), boy = b.getHeight(), x0 = en, x1 = -1, y0 = boy, y1 = -1;
        int[] p = new int[en], q = new int[en], sut = new int[en];
        for (int y = Math.round(boy * .09f); y < boy; y++) {
            b.getPixels(p, 0, en, 0, y, en, 1); taban.getPixels(q, 0, en, 0, y, en, 1);
            int n = 0;
            for (int x = 0; x < en; x++) if (sari(p[x]) && !sari(q[x])) { n++; sut[x]++; }
            if (n > 40) { y0 = Math.min(y0, y); y1 = y; }
        }
        for (int x = 0; x < en; x++) if (sut[x] > 40) { x0 = Math.min(x0, x); x1 = x; }
        b.recycle();
        float k = w / en;
        return x1 < 0 || y1 < 0 ? null : new Rect(Math.round(x0 * k), Math.round(y0 * k), Math.round(x1 * k), Math.round(y1 * k));
    }

    private void tabanAl() { if (taban != null) taban.recycle(); taban = s.tamResim(); }

    private boolean notMenusu() { s.cubukta("Kalem"); return s.dokunAd(NOT, 1500) && s.bekle("Bantlı", 4000) != null; }

    /** Menüden istenen notu ekler; ekrana gelene dek bekler. */
    private boolean notEkle(String... secim) {
        if (!notMenusu()) return false;
        for (String x : secim) if (!ustteki(x)) return false;
        return ustteki("Ekle");
    }

    private void bosaDokun() { s.dokun(w * .5f, h * .93f); bekle(500); }

    private static float[][] dalga(float x, float y, int n, float adim, float boy) {
        float[][] p = new float[n][];
        for (int i = 0; i < n; i++) p[i] = new float[]{x + i * adim, y + (float) Math.sin(i * .7) * boy};
        return p;
    }

    /** Notun üstündeki yazıya, Seç eldeyken kalemle dokunur: seçilen not olmalıdır. */
    private boolean yazisindanSec(float x, float y) {
        if (s.var("Kilitle")) return true;
        arac.sec("Seç"); bekle(400);
        s.basKaldir(x, y, 45, Surucu.KALEM); bekle(900);
        return s.var("Kilitle");
    }

    private void not() {
        defterAc(); ileri(); bekle(1800);
        arac.sec("Kalem"); bekle(500);
        tabanAl();
        Durum ilk = durum();
        t.defter = "not";
        t.olc("not-menusu", 0, () -> { s.dokunAd(NOT, 1500); s.bekle("Bantlı", 4000); bekle(700); });
        boolean hep = true; for (String x : BICIM) hep &= s.var(x);
        boolean kagit = true; for (String x : new String[]{"Düz", "Çizgili", "Kareli", "Noktalı", "Yapılacaklar"}) kagit &= s.var(x);
        s.dok("not-menusu");
        de("menude-hepsi", hep && kagit, "bicim", hep, "kagit", kagit);
        ustteki("Kıvrık köşe"); bekle(500); ustteki("Çizgili"); bekle(700); s.resim("not-menusu-secili");
        t.olc("not-ekleme", 0, () -> { ustteki("Ekle"); bekle(1500); });
        Rect yer = null; for (int i = 0; i < 12 && yer == null; i++) { bekle(400); yer = sariYer(); }
        s.resim("not-eklendi");
        Durum d0 = durum();
        if (!de("not-eklenir", yer != null && d0.resim == ilk.resim + 1 && s.var("Kilitle") && Math.abs(yer.width() - yer.height()) < 14, "ekranda", String.valueOf(yer), "secili", s.var("Kilitle"), "dosyada", d0.toString())) return;
        // Üstüne yazı: başka yere dokununca seçim kalkar, kalem notun üstüne yazar.
        bosaDokun();
        de("bosa-dokununca-birakir", !s.var("Kilitle"));
        arac.sec("Kalem"); bekle(400);
        float x0 = yer.left + yer.width() * .14f, ym = yer.top + yer.height() * .3f, adim = yer.width() * .6f / 22;
        for (int i = 0; i < 3; i++) { s.kalem(dalga(x0, ym + i * yer.height() * .17f, 22, adim, 6), 420); bekle(250); }
        Durum d1 = durum();
        s.resim("nota-yazildi");
        de("ustune-yazilir", d1.cizgi == ilk.cizgi + 3 && d1.yer.size() == 6 && d1.resim == d0.resim, "dosyada", d1.toString());
        // Yazıya dokununca not seçilir; taşıyınca yazı da gider.
        boolean sec = yazisindanSec(x0 + adim * 10, ym + (float) Math.sin(7) * 6);
        s.resim("yazidan-secildi");
        s.dok("yazidan-secildi");
        de("not-menusu-sticker-gibi", s.var("Kilitle") && s.var("Sil") && !s.var("Renk ve kalınlık") && !s.var("Kırp"));
        float mx = yer.exactCenterX(), my = yer.exactCenterY();
        double kat = yer.width() / (d0.r[2] * KAGIT);
        float al = my + yer.height() * .3f;
        t.olc("not-tasima", 0, () -> { s.kaydir(mx, al, mx - 40, al + 120, 700); bekle(700); });
        Durum d2 = durum();
        s.resim("tasindi");
        de("tasiyinca-yazi-gelir", sec && yerinde(d1, d2) && Math.abs((d2.r[1] - d1.r[1]) * kat - 120) < 25, "secildi", sec, "once", d1.toString(), "sonra", d2.toString());
        // İki parmakla büyür ve döner.
        t.olc("not-iki-parmak", 0, () -> { s.kistir(mx - 40, my + 120, 70, 120, .3, 1.1, 0, 0, 900); bekle(900); });
        Durum d3 = durum();
        s.resim("buyudu-dondu");
        de("buyur-doner-yazi-gelir", yerinde(d1, d3) && d3.r[2] > d2.r[2] * 1.3 && d3.aci > .35 && Math.abs(d3.r[2] / d3.r[3] - d2.r[2] / d2.r[3]) < .01, "once", d2.toString(), "sonra", d3.toString());
        s.dokunAd("Geri al", 1500); bekle(300); Durum g1 = durum();
        s.dokunAd("Geri al", 1500); bekle(300); Durum g2 = durum();
        de("geri-al", ayni(g1, d2) && ayni(g2, d1), "bir", g1.toString(), "iki", g2.toString());
        s.dokunAd("Yinele", 1500); bekle(300); s.dokunAd("Yinele", 1500); bekle(300); Durum g3 = durum();
        de("yinele", ayni(g3, d3), "beklenen", d3.toString(), "bulunan", g3.toString());
        s.dokunAd("Geri al", 1500); bekle(300);
        // Kilitlenince yazısıyla kilitlenir, açılınca yazısıyla açılır.
        float yx = x0 + adim * 10 - 40, yy = ym + (float) Math.sin(7) * 6 + 120;
        sec = yazisindanSec(yx, yy);
        s.dokunAd("Kilitle", 1500); bekle(700);
        Durum k1 = durum();
        s.uzunBas(mx - 40, my + 120 + yer.height() * .3f); bekle(900);
        s.dok("kilitli-uzun-basma");
        boolean ac = s.dokunAd("Kilidi aç", 1500); bekle(700);
        Durum k2 = durum();
        de("yazisiyla-kilitlenir-acilir", sec && k1.kilit && k1.kilitliCizgi == 3 && ac && !k2.kilit && k2.kilitliCizgi == 0, "secildi", sec, "kilit", k1.kilit + " " + k1.kilitliCizgi, "acilinca", k2.kilit + " " + k2.kilitliCizgi);
        // Kapatıp açınca hâlâ nottur: yazısı onunla gider.
        kapat(); bekle(1500); ac(K); bekle(2000);
        Durum a1 = durum();
        de("kapatip-acinca-ayni", ayni(a1, d2), "once", d2.toString(), "sonra", a1.toString());
        sec = yazisindanSec(yx, yy);
        s.kaydir(mx - 40, my + 120 + yer.height() * .3f, mx + 60, my + 60 + yer.height() * .3f, 600); bekle(900);
        Durum a2 = durum();
        s.resim("acinca-tasindi");
        de("acinca-yine-not", sec && yerinde(d1, a2) && Math.abs(a2.r[0] - a1.r[0]) * kat > 50, "secildi", sec, "sonra", a2.toString());
        // Silince yazısı da gider, geri gelince ikisi de gelir.
        s.dokunAd("Sil", 1500); bekle(700);
        Durum b1 = durum();
        s.dokunAd("Geri al", 1500); bekle(500);
        Durum b2 = durum();
        de("silinince-yazisi-gider", b1.resim == ilk.resim && b1.cizgi == ilk.cizgi && ayni(b2, a2), "silince", b1.toString(), "geri", b2.toString());
        // Aynı not bir daha: üstünde yazı olmadan gelir ve aynı resim defter dosyasında bir kez durur, ikinci notun resmi ayrıca yazılmaz.
        notEkle(); bekle(2500);
        Durum c = durum();
        s.resim("ikinci-ayni-not");
        de("ikinci-ayni-not", c.resim == b2.resim + 1 && c.dosya == b2.dosya && c.cizgi == b2.cizgi && c.yer.isEmpty(), "once", b2.toString(), "sonra", c.toString());
        s.dokunAd("Geri al", 1500); bekle(600);
    }

    /** Sayfada nottan önce duran sticker notun üstüne bırakılır: üstte kalır, notla gider; Geri al eski yerine ve sırasına döndürür. */
    private void ustune() {
        ek.stickerKur();
        acik = null;
        defterAc(); ileri(); bekle(1800);
        arac.sec("Kalem"); bekle(500);
        tabanAl();
        int n = ek.resimler().size();
        if (!de("sticker-kondu", ek.stickerKoy())) return;
        // Notun yarısından küçük kalsın, notun geleceği orta boşalsın.
        Rect m = ek.durgunMagenta(4000);
        if (m == null) { de("sticker-ekranda", false); return; }
        if (m.width() > 80) { float o = 80f / m.width(); s.kaydir(m.right, m.bottom, m.left + m.width() * o, m.top + m.height() * o, 600); bekle(900); m = ek.durgunMagenta(4000); }
        if (m == null) { de("sticker-ekranda", false); return; }
        s.kaydir(m.centerX(), m.centerY(), w * .3f, 1290, 700); bekle(900);
        m = ek.durgunMagenta(4000);
        bosaDokun();
        boolean not = notEkle("Klasik", "Düz"); bekle(1500);
        Rect y = null; for (int i = 0; i < 12 && y == null; i++) { bekle(400); y = sariYer(); }
        bosaDokun();
        List<double[]> a = ek.resimler();
        s.resim("sticker-once-not-sonra");
        if (!de("not-sonradan-geldi", not && y != null && m != null && a.size() == n + 2 && a.get(n + 1)[2] == a.get(n + 1)[3] && a.get(n)[2] > a.get(n)[3] * 1.2, "not", String.valueOf(y), "sticker", String.valueOf(m), "dosyada", yaz(a))) return;
        ek.sec(m, "Seç");
        boolean secili = s.var("Kilitle");
        Rect m0 = m, y0 = y;
        t.defter = "ustune";
        t.olc("sticker-nota-birakma", 0, () -> { s.kaydir(m0.centerX(), m0.centerY(), y0.exactCenterX() - 20, y0.exactCenterY() - 20, 700); bekle(900); });
        bosaDokun();
        Rect m1 = ek.durgunMagenta(4000);
        List<double[]> b = ek.resimler();
        s.resim("sticker-notun-ustunde");
        boolean ustte = b.size() == n + 2 && b.get(n + 1)[2] > b.get(n + 1)[3] * 1.2 && b.get(n)[2] == b.get(n)[3];
        de("birakilan-sticker-ustte", secili && ustte && m1 != null && y0.contains(m1) && Math.abs(m1.width() - m0.width()) < 6 && Math.abs(m1.height() - m0.height()) < 6, "secildi", secili, "ekranda", m0 + " → " + m1, "dosyada", yaz(b));
        if (!ustte || m1 == null) return;
        // Nota boş yerinden dokunup taşı: sticker da gelir.
        float nx = y0.left + y0.width() * .85f, ny = y0.top + y0.height() * .85f;
        arac.sec("Seç"); bekle(400);
        s.basKaldir(nx, ny, 45, Surucu.KALEM); bekle(900);
        boolean sec = s.var("Kilitle");
        s.kaydir(nx, ny, nx - 60, ny + 110, 700); bekle(900);
        bosaDokun();
        Rect m2 = ek.durgunMagenta(4000);
        List<double[]> c = ek.resimler();
        s.resim("not-stickeriyla-tasindi");
        double nd = c.size() > n + 1 ? c.get(n)[1] - b.get(n)[1] : 0, sd = c.size() > n + 1 ? c.get(n + 1)[1] - b.get(n + 1)[1] : 0;
        de("not-stickeriyla-gider", sec && nd > 100 && Math.abs(nd - sd) < 1 && m2 != null && Math.abs(m2.centerY() - m1.centerY() - 110) < 25, "secildi", sec, "not", nd, "sticker", sd, "ekranda", m1 + " → " + m2);
        s.dokunAd("Geri al", 1500); bekle(500); s.dokunAd("Geri al", 1500); bekle(700);
        List<double[]> g = ek.resimler();
        s.resim("geri-alindi");
        de("geri-al-eski-sirasi", yaz(g).equals(yaz(a)), "once", yaz(a), "sonra", yaz(g));
    }

    private static String yaz(List<double[]> l) { StringBuilder b = new StringBuilder(); for (double[] r : l) b.append(Ek.yaz(r)).append(" | "); return b.toString(); }

    /** Silgi eldeyken Geçici kalem: silmez, kaybolan çizgi çizer. Defterde ve tuvalde. */
    private void gecici() {
        defterAc();
        arac.sec("Kalem"); bekle(400);
        float x = w * .56f, y = h * .5f;
        for (int i = 0; i < 3; i++) { s.kalem(dalga(x, y + i * 26, 30, 4, 7), 400); bekle(200); }
        Durum o = durum();
        arac.sec("Silgi"); bekle(400);
        s.dokunAd("Geçici kalem", 1500); bekle(600);
        s.kalem(new float[][]{{x + 30, y - 20}, {x + 40, y + 20}, {x + 50, y + 60}}, 400); bekle(300);
        s.resim("gecici-cizerken");
        Durum e = durum();
        de("silgi-eldeyken-gecici-silmez", e.cizgi == o.cizgi, "once", o.cizgi, "sonra", e.cizgi);
        s.dokunAd("Geçici kalem", 1500); bekle(500);
        s.kalem(dalga(x, y + 90, 30, 4, 7), 400);
        Durum k = durum();
        de("gecici-kapaninca-kalem-yazar", k.cizgi == o.cizgi + 1, "once", o.cizgi, "sonra", k.cizgi);
        if (new Tasarim(s).tuvalAc() == null) { de("tuval-acilir", false); return; }
        acik = null; bekle(2000);
        arac.sec("Kalem"); bekle(1200); menuKapat();
        for (int i = 0; i < 3; i++) { s.kalem(dalga(x, y + i * 26, 30, 4, 7), 400); bekle(300); }
        bekle(1200);
        int[] a = sayfaResmi();
        arac.sec("Silgi"); bekle(500);
        s.dokunAd("Geçici kalem", 1500); bekle(600);
        s.kalem(new float[][]{{x + 30, y - 20}, {x + 40, y + 20}, {x + 50, y + 60}}, 400);
        bekle(5000);
        double f = Surucu.fark(a, sayfaResmi());
        s.resim("tuval-gecici");
        de("tuvalde-gecici-silmez", f < .05, "fark", f);
        s.dokunAd("Geçici kalem", 1500);
    }

    /** Uygulama baştan açılıp kapağı görünür görünmez basılınca defter açılıyor mu; yarısında kitaplık oturana dek beklenir. */
    private void soguk() {
        for (int i = 0; i < 12; i++) {
            boolean bekler = i % 2 == 1;
            s.baslat(true);
            Surucu.Dugum d = null;
            for (int j = 0; j < 80 && d == null; j++) { d = s.bul(K); if (d == null) bekle(150); }
            if (d == null) { de("soguk-kapak-gelir", false, "i", i); continue; }
            if (bekler) { s.durul(6000); bekle(1500); d = s.bul(K); }
            s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0));
            bekle(1200);
            List<Surucu.Dugum> l = s.ekran();
            boolean hemen = defterMi(l);
            boolean acildi = hemen || defterBekle(12000);
            if (!acildi) { s.resim("soguk-acilmadi-" + i); s.dok("soguk-acilmadi-" + i); }
            de("soguk-basinca-acilir", acildi, "i", i, "beklendi", bekler, "hemen", hemen, "kapak", d.r.toShortString(), "simdi", acildi || s.bul(K) == null ? "" : s.bul(K).r.toShortString());
        }
        acik = null;
    }

    private void sablonlar() {
        defterAc(); ileri(); bekle(1500);
        int n = ek.sayfalar(K).length();
        s.cubukta("Defter ayarları"); s.dokunAd("Defter ayarları", 2000); s.bekle("Kâğıt", 4000); bekle(400);
        ustteki("Sayfa ekle"); s.bekle("Tüm şablonlar", 3000); ustteki("Tüm şablonlar"); s.bekle("Cornell", 5000); bekle(1500);
        String[] yeni = {"Yıl planı", "Alışkanlık", "Öğün planı", "Bütçe", "Okuma günlüğü", "Ruh hâli"};
        java.util.Set<String> gorulen = new java.util.TreeSet<>();
        Surucu.Dugum kor = s.sonuncu("Cornell");
        for (int i = 0; i < 6; i++) {
            for (String x : yeni) if (s.var(x)) gorulen.add(x);
            s.resim("sablon-listesi-" + i);
            if (gorulen.size() == yeni.length || kor == null) break;
            s.kaydir(kor.x(), h * .62f, kor.x(), h * .44f, 300); bekle(900);
        }
        de("listede-alti-sablon", gorulen.size() == yeni.length, "gorulen", gorulen.toString());
        boolean v = ustteki("Alışkanlık"); bekle(2500); menuKapat(); s.resim("aliskanlik-sayfasi");
        int m = 0; for (int i = 0; i < 12 && m != n + 1; i++) { bekle(700); m = ek.sayfalar(K).length(); }
        de("sablonla-sayfa-eklenir", v && m == n + 1 && ek.dosyadaGecer(K, "com.efnotes.habit-tracker"), "once", n, "sonra", m);
        // Bu sayfa çizgice yoğundur: yazma, yakınlaştırma ve çevirme düz sayfadakine göre ne tutuyor.
        t.defter = "sablon";
        olcumler("sablon");
        for (int i = 0; i < 3 && ek.sayfalar(K).length() > n; i++) { s.dokunAd("Geri al", 1500); bekle(2500); }
    }

    // ---- çok notlu sayfa ----

    private void olcumler(String ad) {
        arac.sec("Kalem"); bekle(600);
        for (int i = 0; i < 3; i++) { int j = i; t.olc(ad + "-yazma", i, () -> { yaz(6, w * .56f, h * (.42f + .05f * j)); bekle(300); }); }
        for (int i = 0; i < 4; i++) t.olc(ad + "-yakinlastirma", i, () -> { s.kistir(w / 2, h * .5f, 90, 330, .3, .3, 20, 30, 1000); s.kistir(w / 2, h * .5f, 330, 90, .3, .3, -20, -30, 1000); bekle(900); });
        sigdir(); yakin(); bekle(900);
        for (int i = 0; i < 4; i++) { int j = i % 2 == 0 ? 1 : -1; t.olc(ad + "-kaydirma", i, () -> { s.kaydir(w * (.5f + .3f * j), h * (.5f + .25f * j), w * (.5f - .3f * j), h * (.5f - .25f * j), 900); bekle(900); }); }
        sigdir(); bekle(900);
        for (int i = 0; i < 4; i++) { int j = i; t.olc(ad + "-cevirme", i, () -> { if (j % 2 == 0) ileri(); else geriSayfa(); bekle(1500); }); }
        bekle(600);
    }

    /** İki sayfa genişliğe sığmışken kitabın üstünde masa görünür: dikey ekranda beşte birlik hiza kâğıt beyazı değildir. */
    private boolean sigdiMi() {
        Bitmap b = s.tamResim();
        if (b == null) return false;
        int y = Math.round(b.getHeight() * .22f), beyaz = 0;
        for (int i = 1; i < 10; i++) { int c = b.getPixel(b.getWidth() * i / 10, y); if (((c >> 16) & 255) > 250 && ((c >> 8) & 255) > 250 && (c & 255) > 250) beyaz++; }
        b.recycle();
        return beyaz == 0;
    }

    /** Ekran yerleri iki sayfa sığmış hale göre hesaplanır: yakında kalan sayfada basılan yer notun yeri olmaz. */
    private void kesinSigdir(String nerede) {
        for (int i = 0; i < 4 && !sigdiMi(); i++) { s.not("yakin-kalmis", nerede); sigdir(); bekle(900); }
        s.not("sigdi", nerede + " " + sigdiMi());
    }

    private void hiz() {
        defterAc(); ileri(); bekle(1500); sigdir(); bekle(900);
        t.defter = "hiz";
        olcumler("notsuz");
        kesinSigdir("not-eklemeden");
        tabanAl();
        Durum ilk = durum();
        String[] kagit = {"Düz", "Çizgili", "Kareli", "Noktalı", "Yapılacaklar"};
        if (!notEkle("Klasik", "Düz")) { de("hiz-not-eklenir", false); return; }
        // Menüdeki örnekler de sarıdır: menü kapanıp art arda iki ölçüm aynı çıkmadan notun yeri okunmuş sayılmaz.
        for (int i = 0; i < 20 && s.var("Bantlı"); i++) bekle(300);
        Rect o = null; for (int i = 0; i < 16; i++) { bekle(400); Rect q = sariYer(); if (q != null && q.equals(o)) break; o = q; }
        if (!de("hiz-not-eklenir", o != null && Math.abs(o.width() - o.height()) < 14 && s.var("Kilitle"), "ekranda", String.valueOf(o), "secili", s.var("Kilitle"), "menu", s.var("Bantlı"))) return;
        float ox = o.exactCenterX(), oy = o.exactCenterY();
        int secili = 0;
        int kac = 20;
        for (int i = 0; i < kac; i++) {
            if (i > 0) { if (!notEkle(BICIM[i % 7], kagit[i % 5])) { s.not("not-eklenemedi", i); continue; } bekle(1400); }
            // Kulba değmesin diye ortanın biraz altından tutulur.
            float gx = w * (.12f + .19f * (i % 5)), gy = h * (.36f + .115f * (i / 5));
            if (s.var("Kilitle")) secili++; else s.not("eklenen-not-secili-degil", i);
            s.kaydir(ox, oy + 14, gx, gy + 14, 420); bekle(500);
            bosaDokun();
        }
        s.resim("yirmi-not");
        arac.sec("Kalem"); bekle(500);
        for (int i = 0; i < kac; i++) {
            float gx = w * (.12f + .19f * (i % 5)), gy = h * (.36f + .115f * (i / 5));
            for (int j = 0; j < 4; j++) { s.kalem(dalga(gx - 30, gy - 20 + j * 13, 14, 4.2f, 4), 130); bekle(60); }
        }
        Durum d = durum();
        s.resim("yirmi-not-yazili");
        // Eklenen her not parmakla bırakıldığı yere gitmiştir: yirmi ayrı yer, hepsi aynı açıklıkta.
        java.util.Set<String> yerler = new java.util.TreeSet<>();
        java.util.Set<Integer> sayfalar = new java.util.TreeSet<>();
        for (double[] q : ek.resimler()) { yerler.add(Math.round(q[0] / 8) + "," + Math.round(q[1] / 8) + "," + (int) q[6]); sayfalar.add((int) q[6]); }
        de("eklenen-not-parmakla-tasinir", secili == kac && yerler.size() == kac && sayfalar.size() <= 2, "secili", secili, "ayri-yer", yerler.size(), "sayfa", sayfalar.toString());
        de("yirmi-not", d.resim == ilk.resim + kac && d.cizgi >= ilk.cizgi + kac * 4, "resim", d.resim - ilk.resim, "cizgi", d.cizgi - ilk.cizgi, "dosya", d.dosya - ilk.dosya);
        olcumler("notlu");
        kesinSigdir("not-tasimadan");
        for (int i = 0; i < 4; i++) {
            float gx = w * (.12f + .19f * (i % 5)), gy = h * .36f; int j = i;
            yazisindanSec(gx - 30 + 4.2f * 7, gy - 20 + 13 + (float) Math.sin(4.9) * 4);
            t.olc("notlu-tasima", i, () -> { s.kaydir(gx + 14, gy + 30, gx + 30, gy + 30 + h * .25f, 700); bekle(700); });
            if (j == 0) s.resim("notlu-tasindi");
            bosaDokun();
        }
        // Son taşınan başka bir notun üstüne kondu: sayfada en üsttedir, dört çizgisi de üstündedir.
        Durum u = durum();
        boolean ustte = u.yer.size() == 8;
        for (double[] y : u.yer) ustte &= Math.abs(y[0]) < .5 && Math.abs(y[1]) < .5;
        s.resim("notlu-ust-uste");
        de("ust-uste-birakilan-ustte", ustte && u.resim == d.resim, "once", d.toString(), "sonra", u.toString());
        // Kapatıp açma: yirmi resimli sayfa ne kadar bekletir.
        kapat(); bekle(1500);
        t.olc("notlu-acma", 0, () -> { ac(K); bekle(1500); });
        s.resim("notlu-acildi");
        s.not("ozet", "yirmi not, bellek " + s.bellek());
    }
}
