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
        // Emülatörde kalem donanımı olmadığı için uygulama parmakla çizmeyi kendisi açar; kalemli tablette kapalıdır.
        ayarYaz("finger_draws", false);
        s.baslat(true);
        kitaplikBekle(15000);
        s.durul(4000);
    }

    /** Uygulama kapalıyken ayar dosyasındaki tercihleri değiştirir. */
    boolean ayarYaz(Object... kv) {
        s.sh("am force-stop " + Surucu.PKT);
        bekle(350);
        try {
            JSONObject o = new JSONObject(s.sh("su 0 cat " + Ayarlar.DOSYA));
            JSONObject p = o.getJSONObject("prefs");
            for (int i = 0; i + 1 < kv.length; i += 2) p.put((String) kv[i], kv[i + 1]);
            s.dosya("ayar.json", o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            s.sh("su 0 cp /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/ayar.json " + Ayarlar.DOSYA);
            JSONObject y = new JSONObject(s.sh("su 0 cat " + Ayarlar.DOSYA)).getJSONObject("prefs");
            for (int i = 0; i + 1 < kv.length; i += 2) if (!String.valueOf(y.opt((String) kv[i])).equals(String.valueOf(kv[i + 1]))) { s.not("ayar-tutmadi", kv[i]); return false; }
            return true;
        } catch (Exception e) { s.not("ayar-yazilamadi", e.toString()); return false; }
    }

    void kopyala(String kaynak, String hedef) { s.sh("cp /data/local/tmp/veri/" + kaynak + ".efnotes " + Defter.KLASOR + hedef + ".efnotes"); }

    // ---- nerede ----

    static boolean kitaplikMi(List<Surucu.Dugum> l) { return Surucu.bul(l, "Yeni") != null && !cubukVar(l); }

    static boolean defterMi(List<Surucu.Dugum> l) { return cubukVar(l) && Surucu.bul(l, "Yeni") == null && Surucu.bul(l, "Oluştur") == null; }

    private static boolean cubukVar(List<Surucu.Dugum> l) { return Surucu.bul(l, "Sayfalar") != null || Surucu.bul(l, "Geri al") != null && Surucu.bul(l, "Yinele") != null || Surucu.bul(l, "Kement") != null; }

    boolean kitaplikta() { return kitaplikMi(s.ekran()); }

    boolean defterde() { return defterMi(s.ekran()); }

    boolean kitaplikBekle(long ms) { return s.bekle(l -> kitaplikMi(l) ? Surucu.bul(l, "Yeni") : null, ms) != null; }

    boolean defterBekle(long ms) { return s.bekle(l -> defterMi(l) ? l.get(0) : null, ms) != null; }

    /** "Yeni" menüsünden [tur]: menü yavaş makinede geç gelir; boş kitaplığın kartında da aynı ad vardır, menününki en son çizilendir. */
    boolean yeni(String tur) {
        for (int i = 0; i < 2; i++) {
            s.dokunAd("Yeni", 3000);
            if (s.bekle("Yeni klasör", 7000) == null) continue;
            bekle(500);
            Surucu.Dugum d = s.sonuncu(tur);
            if (d != null) { s.dokun(d.x(), d.y()); return true; }
        }
        s.not("bulunamadi", tur + " (Yeni menüsünde)");
        return false;
    }

    /** Nerede olursa olsun kitaplığa döner: önce Kütüphane düğmesi, sonra geri tuşu, olmazsa yeniden başlatır. */
    boolean kitapligaDon() {
        for (int i = 0; i < 8; i++) {
            List<Surucu.Dugum> l = s.ekran();
            if (kitaplikMi(l) && Surucu.bul(l, "Vazgeç") == null) { acik = null; return true; }
            if (defterMi(l)) { Surucu.Dugum d = s.cubukta("Kütüphane"); if (d != null) { s.dokun(d.x(), d.y()); if (kitaplikBekle(8000)) { acik = null; return true; } continue; } }
            s.geri();
            bekle(500);
            if (s.surec().isEmpty() || s.ekran().stream().noneMatch(d -> Surucu.PKT.contentEquals(d.n.getPackageName() == null ? "" : d.n.getPackageName()))) { s.baslat(false); if (kitaplikBekle(8000)) { acik = null; return true; } }
        }
        s.not("zorla-yeniden", "kitaplik bulunamadi");
        s.resim("zorla-yeniden");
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
        // Çok defterli rafta yalnız adı başlığın altından görünen kapak: basılacak yeri ekrana gelsin.
        for (int i = 0; i < 4 && d.y() - (d.r.height() < 120 ? 150 : 0) < h * .1f; i++) { s.kaydir(w / 2, h * .4f, w / 2, h * .62f, 400); bekle(700); Surucu.Dugum y = kapak(ad); if (y == null) break; d = y; }
        // Kitaplık kapanan defteri sonradan başa alır: kapak yerine oturmadan basılırsa oraya kayan başka kitap açılır.
        for (int i = 0; i < 12; i++) { bekle(300); Surucu.Dugum y = kapak(ad); if (y == null) break; boolean ayni = y.r.equals(d.r); d = y; if (ayni) break; }
        long t = simdi();
        s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0));
        if (!defterBekle(20000)) {
            // Basış boşa gitti: ne göründüğü yazılır, kitaplık hâlâ duruyorsa bir kez daha basılır.
            s.not("acilmadi", ad); s.resim("acilmadi-" + ad);
            // Emülatör basış sürerken bir saniye kare atlarsa basış uzun sayılır ve defterin menüsü açılır.
            if (s.var("Birden çok seç")) { s.not("basis-uzun-sayildi", ad); s.geri(); bekle(900); }
            if (!kitaplikMi(s.ekran()) || (d = kapak(ad)) == null) return -1;
            t = simdi();
            s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0));
            if (!defterBekle(20000)) return -1;
        }
        acik = ad;
        return simdi() - t;
    }

    long kapat() {
        Surucu.Dugum d = s.cubukta("Kütüphane");
        if (d == null) d = s.bekle("Kütüphane", 2000);
        if (d == null) return -1;
        long t = simdi();
        s.dokun(d.x(), d.y());
        if (!kitaplikBekle(15000)) return -1;
        acik = null;
        return simdi() - t;
    }

    void ileri() { s.kaydir(w * .82f, h * .55f, w * .25f, h * .55f, 160); }

    void geriSayfa() { s.kaydir(w * .2f, h * .55f, w * .8f, h * .55f, 160); }

    void yakin() { s.kistir(w / 2, h * .5f, 110, 320, .3, .3, 0, 0, 320); }

    void uzak() { s.kistir(w / 2, h * .5f, 320, 110, .3, .3, 0, 0, 320); }

    /** Sayfanın genişliğe oturduğu yakınlığa tam olarak döner: önce belirgin yaklaşır, sonra çift dokunuşla çıkar. */
    void sigdir() {
        StringBuilder iz = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            int[] ilk = sayfaResmi();
            yakin(); bekle(900);
            int[] once = sayfaResmi();
            boolean yakinlasti = Surucu.fark(ilk, once) > 2;
            long bas = simdi();
            s.ciftDokun(w / 2, h * .5f);
            long dokunus = simdi() - bas;
            // Gösterge "… sığdır" diyorsa sayfa tam oturmuştur; sayı kalmışsa ya da gösterge kaçırıldıysa yeniden denenir.
            long son = simdi() + 1500;
            while (simdi() < son) {
                bekle(100);
                if (s.bul(x -> x.r.top > h * .8f && (x.yazi.contains("sığdır") || x.yazi.matches("Genişlik|Yükseklik|En|Boy"))) != null) { bekle(500); return; }
            }
            // Yavaş emülatörde gösterge aranırken sönebiliyor. Az önce yakınlaştığı görülen sayfa çift dokunuşla değiştiyse
            // dönebileceği tek yer sığmış halidir; yakınlaşma görülmediyse emin olunamaz, yeniden denenir.
            if (yakinlasti && Surucu.fark(once, sayfaResmi()) > 2) { bekle(500); return; }
            // Gösterge hiç görülmediyse nedeni ayrılabilsin: dokunuş kaç ms sürdü, sayfa değişti mi, altta ne yazıyordu.
            StringBuilder alt = new StringBuilder();
            for (Surucu.Dugum x : s.ekran()) if (x.r.top > h * .8f && !x.isim().isEmpty()) alt.append(x.isim()).append(',');
            iz.append(String.format(java.util.Locale.US, "[%d ms, fark %.2f, %s]", dokunus, Surucu.fark(once, sayfaResmi()), alt));
            if (i == 0 || i == 4) s.resim("sigdir-" + i);
        }
        s.not("sigdir-olmadi", acik + " " + iz);
    }

    /** Yan panel: sekmeleri çubuğun altındadır. Çubuktaki "Sayfalar" ile panelin aynı adlı sekmesi karıştırılmaz. */
    boolean panelAcik() { return s.bul(d -> d.r.top > 125 && d.r.left >= 0 && Surucu.uyar(d, "İçindekiler")) != null; }

    /** Çubuktaki Sayfalar düğmesiyle paneli istenen duruma getirir. */
    boolean panel(boolean acik) {
        for (int i = 0; i < 4; i++) {
            if (s.var("Aramayı kapat")) { s.dokunAd("Aramayı kapat", 800); bekle(900); }
            if (panelAcik() == acik) return true;
            s.cubukta("Kalem");
            Surucu.Dugum d = s.bul(x -> x.r.top < 125 && Surucu.uyar(x, "Sayfalar"));
            if (d == null) return false;
            s.dokun(d.x(), d.y());
            long son = simdi() + 3000;
            while (simdi() < son && panelAcik() != acik) bekle(120);
            bekle(500);
        }
        return panelAcik() == acik;
    }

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
        int y0 = (int) (b.getHeight() * .16f), y1 = (int) (b.getHeight() * .84f), gen = 300, yuk = 340;
        Bitmap k = Bitmap.createBitmap(b, 0, y0, b.getWidth(), y1 - y0);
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
