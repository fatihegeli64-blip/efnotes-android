package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Rect;
import java.util.Arrays;
import java.util.List;

/**
 * Pencereler çekilince sabit durur: başındayken aşağı, sonundayken yukarı çekilen sayfa parmak basılıyken de kıpırdamaz.
 * Kısa sayfalar (Kalem gibi) pencereye tam sığar, hiç kaymaz; uzunlarda başlık yerinde kalır.
 */
final class Cekme extends Ortak {
    private static final String K = "Kucuk0", B = "cekme";
    private static final List<String> SIGAN = Arrays.asList("Görünüm", "Araç çubuğu", "Kalem", "Dokunma ve tuşlar", "Metin ve kod", "Cihaz", "Ajanda", "Günlük");
    /** Aynı iki resmin farkı 0'dır; bir nokta kayan yazı bile bunun üstüne çıkar. */
    private static final double AYNI = 0.08;

    Cekme(Surucu s) { super(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    /** Ekranın saat ve gezinme çubukları dışında kalanı. */
    private int[] bak() {
        Bitmap b = s.tamResim();
        if (b == null) return new int[0];
        int ust = (int) (b.getHeight() * .04), boy = (int) (b.getHeight() * .92), en = b.getWidth() / 2, yuk = boy / 2;
        Bitmap c = Bitmap.createBitmap(b, 0, ust, b.getWidth(), boy), k = Bitmap.createScaledBitmap(c, en, yuk, true);
        int[] p = new int[en * yuk];
        k.getPixels(p, 0, en, 0, 0, en, yuk);
        b.recycle(); if (c != k) c.recycle(); k.recycle();
        return p;
    }

    /** [yukari] ya da aşağı çeker; parmak basılıyken görünen, çekmeden öncekinden ne kadar ayrı. */
    private double cek(boolean yukari, float x, String resim) {
        int[] once = bak(), basili[] = {null};
        s.kalkmadan = () -> { basili[0] = bak(); if (resim != null) s.resim(resim); };
        s.yol(new float[][]{{x, h * (yukari ? .72f : .4f)}, {x, h * (yukari ? .4f : .72f)}}, 420, Surucu.PARMAK, 500);
        bekle(900);
        return Surucu.fark(once, basili[0]);
    }

    /** Sona dek kaydırır. */
    private void sona(float x) { for (int i = 0; i < 9; i++) { s.kaydir(x, h * .78f, x, h * .3f, 160); bekle(160); } bekle(900); s.durul(4000); }

    private static String iki(double d) { return String.format(java.util.Locale.US, "%.3f", d); }

    /** Açık duran [ad] penceresini iki ucundan çeker. */
    private void dene(String ad, String baslik, float x) {
        bekle(1200); s.durul(5000);
        int[] bas = bak();
        Rect b1 = yer(baslik);
        int[] y1 = serit(b1);
        double ustte = cek(false, x, ad + "-basta-cekili");
        sona(x);
        double kaydi = Surucu.fark(bas, bak());
        double altta = cek(true, x, ad + "-sonda-cekili");
        double oynadi = Surucu.fark(y1, serit(b1));
        de(ad + "-basta-sabit", ustte < AYNI, "fark", iki(ustte));
        de(ad + "-sonda-sabit", altta < AYNI, "fark", iki(altta));
        if (SIGAN.contains(ad)) de(ad + "-tam-sigar", kaydi < AYNI, "fark", iki(kaydi));
        else s.not(ad + "-kaydi", iki(kaydi));
        if (baslik != null) de(ad + "-baslik-yerinde", b1 != null && oynadi < AYNI, "yer", String.valueOf(b1), "fark", iki(oynadi));
    }

    /** Pencerenin başlığı: aynı adı taşıyanların en üstteki, ortada duranı. */
    private Rect yer(String ad) {
        if (ad == null) return null;
        Rect o = null;
        for (Surucu.Dugum d : s.ekran()) if (d.yazi.equals(ad) && Math.abs(d.x() - w / 2) < w * .2 && (o == null || d.r.top < o.top)) o = d.r;
        return o;
    }

    /** Başlığın durduğu şerit, olduğu gibi: başlık kaysaydı içindeki yazı ve düğmeler de kayardı. */
    private int[] serit(Rect r) {
        Bitmap b = r == null ? null : s.tamResim();
        if (b == null) return new int[0];
        int x = b.getWidth() / 5, en = b.getWidth() * 3 / 5, ust = Math.max(0, r.top - 6), boy = r.height() + 12;
        int[] p = new int[en * boy];
        b.getPixels(p, 0, en, x, ust, en, boy);
        b.recycle();
        return p;
    }

    private void bolum(String ad, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "hata", String.valueOf(e), "yer", e.getStackTrace().length > 0 ? String.valueOf(e.getStackTrace()[0]) : ""); }
        de(ad + "-ayakta", s.ayakta(ad));
    }

    private void cam(boolean acik) { ayarYaz("liquid_glass", acik); s.baslat(true); kitaplikBekle(15000); s.durul(4000); }

    void kos() {
        hazirla(K, "Kucuk1");
        // Kullanıcının tabletindeki gibi: cam kapalı. Açıkken Görünüm'e bir satır eklenir, sayfa o kadar uzar.
        cam(false);
        Ayarlar a = new Ayarlar(s);
        for (String p : Ayarlar.SAYFA) bolum(p, () -> {
            if (!a.sayfaAc(p) || s.bekle("Geri", 6000) == null) { de(p + "-acilir", false); return; }
            dene(p, p, w / 2);
            s.geri(); bekle(700);
        });
        bolum("Görünüm, cam açık", () -> { cam(true); if (a.sayfaAc("Görünüm") && s.bekle("Geri", 6000) != null) dene("Görünüm, cam açık", "Görünüm", w / 2); else de("cam-acik-acilir", false); cam(false); });
        bolum("Ayarlar", () -> { if (a.ayarlaraGit()) dene("Ayarlar", "Ayarlar", w / 2); });
        String[][] yeniler = {{"Yeni defter", "Yeni defter"}, {"Ajanda", "Yeni ajanda"}, {"Günlük", "Yeni günlük"}};
        for (String[] y : yeniler) bolum(y[0], () -> {
            kitapligaDon(); yeni(y[0]);
            if (s.bekle("Oluştur", 9000) == null) { de(y[0] + "-acilir", false); return; }
            dene(y[0], y[1], w / 2);
            s.geri(); bekle(900);
        });
        bolum("Defter ayarları", () -> {
            kitapligaDon(); ac(K); bekle(1800); panel(false);
            s.cubukta("Defter ayarları"); s.dokunAd("Defter ayarları", 2000);
            Surucu.Dugum d = s.bekle("Kâğıt", 5000);
            if (d == null) { de("defter-ayarlari-acilir", false); return; }
            dene("Defter ayarları", null, d.x());
            s.geri(); bekle(700);
        });
        s.not("bellek", s.bellek());
    }
}
