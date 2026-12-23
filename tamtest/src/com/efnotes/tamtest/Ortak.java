package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.json.JSONObject;

/** Uygulamaya özgü adımlar: kitaplık, defter açma kapama, sayfa çevirme, yazma. */
class Ortak {
    final Surucu s;
    final float w, h;
    Random r = new Random(20261223);
    String acik;

    Ortak(Surucu s) { this.s = s; w = s.en; h = s.boy; }

    static void bekle(long ms) { SystemClock.sleep(ms); }

    static long simdi() { return SystemClock.uptimeMillis(); }

    // ---- hazırlık ----

    /** Temiz kurulum: uygulama depolaması seçilir, [defterler] kopyalanır, kitaplık açılır. */
    void hazirla(String... defterler) {
        s.sh("pm clear " + Surucu.PKT);
        s.sh("cmd locale set-app-locales " + Surucu.PKT + " --user 0 --locales tr-TR");
        s.baslat(true);
        s.dokunAd("Uygulama depolamasını kullan", 15000);
        s.bekle("Yeni", 8000);
        bekle(800);
        for (String d : defterler) kopyala(d, d);
        s.baslat(true);
        kitaplikBekle(15000);
        s.durul(4000);
    }

    void kopyala(String kaynak, String hedef) { s.sh("cp /data/local/tmp/veri/" + kaynak + ".efnotes " + Defter.KLASOR + hedef + ".efnotes"); }

    // ---- nerede ----

    static boolean kitaplikMi(List<Surucu.Dugum> l) { return Surucu.bul(l, "Yeni") != null && Surucu.bul(l, "Sayfalar") == null; }

    static boolean defterMi(List<Surucu.Dugum> l) { return Surucu.bul(l, "Sayfalar") != null && Surucu.bul(l, "Yeni") == null; }

    boolean kitaplikta() { return kitaplikMi(s.ekran()); }

    boolean defterde() { return defterMi(s.ekran()); }

    boolean kitaplikBekle(long ms) { return s.bekle(l -> kitaplikMi(l) ? Surucu.bul(l, "Yeni") : null, ms) != null; }

    boolean defterBekle(long ms) { return s.bekle(l -> defterMi(l) ? Surucu.bul(l, "Sayfalar") : null, ms) != null; }

    /** Nerede olursa olsun kitaplığa döner: önce Kütüphane düğmesi, sonra geri tuşu, olmazsa yeniden başlatır. */
    boolean kitapligaDon() {
        for (int i = 0; i < 8; i++) {
            List<Surucu.Dugum> l = s.ekran();
            if (kitaplikMi(l) && Surucu.bul(l, "Vazgeç") == null) { acik = null; return true; }
            if (defterMi(l)) { Surucu.Dugum d = Surucu.bul(l, "Kütüphane"); if (d != null) { s.dokun(d.x(), d.y()); if (kitaplikBekle(4000)) { acik = null; return true; } continue; } }
            s.geri();
            bekle(500);
            if (s.surec().isEmpty() || s.ekran().stream().noneMatch(d -> Surucu.PKT.contentEquals(d.n.getPackageName() == null ? "" : d.n.getPackageName()))) s.baslat(false);
        }
        s.not("zorla-yeniden", "kitaplik bulunamadi");
        s.baslat(true);
        acik = null;
        return kitaplikBekle(15000);
    }

    // ---- defter ----

    Surucu.Dugum kapak(String ad) {
        Surucu.Dugum d = s.bul(ad);
        for (int i = 0; d == null && i < 12; i++) { s.kaydir(w / 2, h * .8f, w / 2, h * .4f, 260); bekle(500); d = s.bul(ad); }
        if (d == null) { for (int i = 0; i < 14; i++) { s.kaydir(w / 2, h * .3f, w / 2, h * .85f, 200); bekle(120); } bekle(600); d = s.bul(ad); }
        return d;
    }

    /** Defteri açar; dokunuştan çubuk görünene kadar geçen süre (ms), açılmazsa -1. */
    long ac(String ad) {
        Surucu.Dugum d = kapak(ad);
        if (d == null) { s.not("kapak-yok", ad); return -1; }
        long t = simdi();
        s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0));
        if (!defterBekle(12000)) return -1;
        acik = ad;
        return simdi() - t;
    }

    long kapat() {
        Surucu.Dugum d = s.bekle("Kütüphane", 3000);
        if (d == null) return -1;
        long t = simdi();
        s.dokun(d.x(), d.y());
        if (!kitaplikBekle(8000)) return -1;
        acik = null;
        return simdi() - t;
    }

    void ileri() { s.kaydir(w * .82f, h * .55f, w * .25f, h * .55f, 160); }

    void geriSayfa() { s.kaydir(w * .2f, h * .55f, w * .8f, h * .55f, 160); }

    void yakin() { s.kistir(w / 2, h * .5f, 110, 320, .3, .3, 0, 0, 320); }

    void uzak() { s.kistir(w / 2, h * .5f, 330, 80, .3, .3, 0, 0, 320); }

    /** Sayfaya n kısa el yazısı çizgisi. */
    void yaz(int n, float x0, float y0) {
        for (int i = 0; i < n; i++) {
            float x = x0 + (i % 6) * 62, y = y0 + (i / 6) * 58;
            float[][] p = new float[9][];
            for (int k = 0; k < p.length; k++) p[k] = new float[]{x + k * 6, y + (float) Math.sin(k * 1.4 + i) * 16};
            s.kalem(p, 110);
            bekle(70);
        }
    }

    /** Kaydın diske inmesini bekler (1,2 sn duraklama + yazma) ve dosyayı okur. */
    Defter dosya(String ad, long bekleMs) { bekle(bekleMs); return Defter.oku(s, ad); }

    // ---- görüntü ----

    /** Araç çubuğu dışındaki sayfa alanı. */
    int[] sayfaResmi() {
        Bitmap b = s.tamResim();
        if (b == null) return new int[0];
        int y0 = (int) (h * .16f), y1 = (int) (h * .84f), gen = 300, yuk = 340;
        Bitmap k = Bitmap.createBitmap(b, 0, y0, (int) w, y1 - y0);
        Bitmap kk = Bitmap.createScaledBitmap(k, gen, yuk, true);
        int[] p = new int[gen * yuk];
        kk.getPixels(p, 0, gen, 0, 0, gen, yuk);
        b.recycle(); k.recycle(); if (kk != k) kk.recycle();
        return p;
    }

    static double sonCeyrek(List<Double> l, boolean son) {
        if (l.isEmpty()) return 0;
        int n = Math.max(1, l.size() / 5);
        List<Double> p = new ArrayList<>(son ? l.subList(l.size() - n, l.size()) : l.subList(0, n));
        java.util.Collections.sort(p);
        return p.get(p.size() / 2);
    }

    static JSONObject seri(List<Double> l) {
        if (l.isEmpty()) return Surucu.j("n", 0);
        List<Double> p = new ArrayList<>(l);
        java.util.Collections.sort(p);
        return Surucu.j("n", p.size(), "ortanca", p.get(p.size() / 2), "p95", p.get((int) (p.size() * .95) >= p.size() ? p.size() - 1 : (int) (p.size() * .95)), "enCok", p.get(p.size() - 1), "ilkBeste", sonCeyrek(l, false), "sonBeste", sonCeyrek(l, true));
    }
}
