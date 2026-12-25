package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * Yayın öncesi denetimin öteki senaryolarda olmayan ölçümleri: 500-20.000 çizgilik sayfa, 100 sayfa çevirme, bir saatlik kullanım,
 * çizerken kesinti, dolu depolama, cihazın yeniden başlaması, çevrimdışı, dışa ve içe aktarma, üstüne güncelleme, PDF.
 */
final class Denetim extends Ortak {
    private final Araclar arac;
    private final Temel t;
    private String B = "denetim";

    Denetim(Surucu s) { super(s); arac = new Araclar(s); t = new Temel(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    void kos(String bolum, android.os.Bundle a) {
        B = bolum;
        switch (bolum) {
            case "kademe": kademe(a.getString("defter", "Cizgi500,Cizgi2000,Cizgi6000").split(",")); break;
            case "silgiiz": silgiIz(a.getString("defter", "Cizgi500,Cizgi2000,Cizgi20000").split(",")); break;
            case "cevir100": cevir100(); break;
            case "cizim": cizim(); break;
            case "isabet": isabet(); break;
            case "geriagir": geriAgir(); break;
            case "yazarken": yazarken(); break;
            case "boyut": boyut(); break;
            case "dolu": dolu(); break;
            case "yeniden-yaz": yenidenYaz(Integer.parseInt(a.getString("tur", "0"))); break;
            case "yeniden-bak": yenidenBak(Integer.parseInt(a.getString("tur", "0"))); break;
            case "cevrimdisi": cevrimdisi(); break;
            case "disaaktar": disaAktar(); break;
            case "guncelleme": guncelleme(); break;
            case "pdf": pdf(); break;
            case "pdfkal": pdfKal(); break;
            case "dev": for (String k : a.getString("defterler", "Dev30,Dev300").split(",")) { if ("yaz".equals(a.getString("yalniz", ""))) devYaz(k); else dev(k); } break;
            case "onaysifir": onaySifir(); break;
            case "onaydegisen": onayDegisen(); break;
            case "dolu2": doluKapat(); break;
            case "yeniayar": yeniAyar(); break;
            case "yedek": androidYedek(); break;
            case "bozuk": bozuk(); break;
            case "saat": saat(Integer.parseInt(a.getString("dakika", "60"))); break;
            case "ondefter": onDefter(Integer.parseInt(a.getString("adim", "400"))); break;
            case "maymun": maymun(Integer.parseInt(a.getString("tohum", "1"))); break;
            case "onay": onay(Integer.parseInt(a.getString("kez", "60"))); break;
            default: throw new IllegalArgumentException(bolum);
        }
        s.not("bellek-son", s.bellek());
        de("ayakta", s.ayakta(bolum));
    }

    // ---- birinci dalgada bir kez görülen kırmızıların tekrarı ----

    /** Ekran [enCok] ms içinde [ilk]e benzer hâle geliyor mu, kaç ms'de? Gelmezse -1. */
    private long benzer(int[] ilk, long enCok) {
        long t0 = simdi();
        do {
            if (Surucu.fark(ilk, s.kucuk(24, 40)) < 1.5) return simdi() - t0;
            bekle(80);
        } while (simdi() - t0 < enCok);
        return -1;
    }

    /**
     * Ayar sayfasında bir ayar değiştirilir, "Sıfırla" ve onay düğmesine basılır: pencere kapanmalı, ayar dönmeli. Dokunuş onay
     * penceresi durunca, tek yarıda ise gelir gelmez yapılır. Ardından Görünüm sayfası sıfırdan açılışta tam geliyor mu diye bakılır.
     */
    private void onay(int kez) {
        hazirla("Kucuk0", "Kucuk1");
        Ayarlar ay = new Ayarlar(s);
        int yutulan = 0, gelmeyen = 0, donmeyen = 0, n = 0;
        List<Double> kapanma = new ArrayList<>();
        for (int i = 0; i < kez; i++) {
            if (!s.var("Ses tuşları sayfa çevirsin")) { kitapligaDon(); if (!ay.sayfaAc("Dokunma ve tuşlar")) { gelmeyen++; continue; } bekle(600); }
            s.dokunAd("Ses tuşları sayfa çevirsin", 2000); bekle(500);
            s.dokunAd("Sıfırla", 2000);
            Surucu.Dugum vaz = s.bekle("Vazgeç", 3000), on = null;
            if (vaz == null) { gelmeyen++; continue; }
            if (i % 2 == 0) { bekle(700); s.durul(2000); }
            vaz = s.bekle("Vazgeç", 1000);
            if (vaz != null) for (Surucu.Dugum x : s.ekran()) if (x.isim().equals("Sıfırla") && Math.abs(x.y() - vaz.y()) < 40) on = x;
            if (on == null) { gelmeyen++; continue; }
            n++;
            long t0 = simdi();
            s.dokun(on.x(), on.y());
            boolean kapandi = false;
            while (simdi() - t0 < 4000 && !(kapandi = !s.var("Vazgeç"))) bekle(60);
            if (kapandi) kapanma.add((double) (simdi() - t0));
            else { yutulan++; s.resim("onay-kapanmadi-" + i); s.yaz(Surucu.j("tur", "onay-kapanmadi", "i", i, "x", on.x(), "y", on.y(), "beklemeli", i % 2 == 0)); s.dokunAd("Vazgeç", 1000); bekle(500); }
        }
        s.yaz(Surucu.j("tur", "onay", "deneme", n, "yutulan", yutulan, "gelmeyen", gelmeyen, "kapanmaOrtanca", yuzde(kapanma, .5), "kapanmaEnCok", yuzde(kapanma, 1)));
        de("sifirla-onayi-her-dokunusta-kapanir", n >= kez * 9 / 10 && yutulan == 0, "deneme", n, "yutulan", yutulan, "gelmeyen", gelmeyen);
        // Görünüm sayfası: sıfırdan açılışta içi dolana kadar geçen süre.
        kitapligaDon();
        ay.sayfaAc("Görünüm"); bekle(4000);
        int[] tam = s.kucuk(24, 40);
        List<Double> dolma = new ArrayList<>();
        int bos = 0;
        for (int i = 0; i < 12; i++) {
            s.baslat(true); kitaplikBekle(15000); bekle(1200);
            long t0 = simdi();
            if (!ay.sayfaAc("Görünüm")) { bos++; continue; }
            long d = benzer(tam, 15000);
            if (d < 0) { bos++; s.resim("gorunum-dolmadi-" + i); } else dolma.add((double) (simdi() - t0));
        }
        s.yaz(Surucu.j("tur", "gorunum-dolma", "ortanca", yuzde(dolma, .5), "enCok", yuzde(dolma, 1), "dolmayan", bos));
        de("gorunum-her-acilista-dolar", bos == 0, "dolmayan", bos, "ortanca", yuzde(dolma, .5), "enCok", yuzde(dolma, 1));
        // Köşe seçimi: dosyaya ne kadar sonra yazılıyor?
        String[][] kose = {{"Keskin", "sharp"}, {"Yumuşak", "soft"}, {"Yuvarlak", "rounded"}};
        List<Double> yazma = new ArrayList<>();
        int yazilmayan = 0;
        for (int i = 0; i < 30; i++) {
            String[] m = kose[i % 3];
            s.dokunAd(m[0], 2000);
            long t0 = simdi();
            boolean oldu = false;
            while (simdi() - t0 < 6000 && !oldu) {
                String v = ay.oku().getOrDefault("prefs.corner_style", "");
                oldu = v.equals(m[1]) || v.isEmpty() && m[1].equals("rounded");
                if (!oldu) bekle(50);
            }
            if (oldu) yazma.add((double) (simdi() - t0)); else yazilmayan++;
            bekle(300);
        }
        de("kose-secimi-hep-yazilir", yazilmayan == 0, "yazilmayan", yazilmayan, "ortanca", yuzde(yazma, .5), "enCok", yuzde(yazma, 1));
        kitapligaDon();
    }

    // ---- ortak parçalar ----

    private void kalem() { arac.sec("Kalem"); bekle(400); }

    /** Ekranda görünen yazılardan [desen]e uyan ilki. */
    private String mesaj(String desen, long ms) {
        long son = simdi() + ms;
        do {
            for (Surucu.Dugum d : s.ekran()) { String x = d.yazi.isEmpty() ? d.ad : d.yazi; if (x.matches("(?s)" + desen)) return x; }
            bekle(120);
        } while (simdi() < son);
        return null;
    }

    private static final String KAYIT_HATASI = ".*(kaydedilemedi|kaydedilmedi|Depolama|depolama|yer kalmadı|dolu).*";

    /** Yolun noktalarından kaçta kaçının altında (3 piksel yakınında) koyu iz var. */
    private double iz(float[][] p) {
        Bitmap b = s.tamResim();
        if (b == null) return -1;
        int var = 0, n = 0;
        for (float[] q : p) {
            int x = Math.round(q[0] * s.kat), y = Math.round(q[1] * s.kat);
            boolean bul = false;
            for (int dx = -3; dx <= 3 && !bul; dx++) for (int dy = -3; dy <= 3 && !bul; dy++) {
                int X = x + dx, Y = y + dy;
                if (X < 0 || Y < 0 || X >= b.getWidth() || Y >= b.getHeight()) continue;
                int c = b.getPixel(X, Y);
                if ((Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10 < 205) bul = true;
            }
            n++;
            if (bul) var++;
        }
        b.recycle();
        return n == 0 ? 0 : var / (double) n;
    }

    /** Sayfa alanının sol ve sağ yarısında koyu piksel payı (binde): boş sayfa 1'in altında kalır. */
    private double[] murekkep() {
        Bitmap b = s.tamResim();
        if (b == null) return new double[]{-1, -1};
        double[] o = new double[2];
        int[] n = new int[2];
        int y0 = Math.round(b.getHeight() * .335f), y1 = Math.round(b.getHeight() * .7f);
        for (int y = y0; y < y1; y += 1) for (int x = Math.round(b.getWidth() * .06f); x < b.getWidth() * .94f; x += 1) {
            int yan = x < b.getWidth() / 2 ? 0 : 1;
            if (Math.abs(x - b.getWidth() / 2) < b.getWidth() * .04f) continue;
            int c = b.getPixel(x, y);
            n[yan]++;
            if ((Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10 < 190) o[yan]++;
        }
        b.recycle();
        for (int i = 0; i < 2; i++) o[i] = Math.round(o[i] * 10000.0 / Math.max(1, n[i])) / 10.0;
        return o;
    }

    private static float[][] egri(float x, float y, int n, float adim, float boy, double hiz) {
        float[][] p = new float[n][];
        for (int i = 0; i < n; i++) p[i] = new float[]{x + i * adim, y + (float) Math.sin(i * hiz) * boy};
        return p;
    }

    private static double yuzde(List<Double> l, double p) {
        if (l.isEmpty()) return 0;
        List<Double> a = new ArrayList<>(l);
        Collections.sort(a);
        return Math.round(a.get(Math.min(a.size() - 1, (int) Math.floor(a.size() * p))) * 10) / 10.0;
    }

    /**
     * Bir işi ölçer. Kare işi: ana iş parçacığının karede işlemcide geçirdiği süre (emülatörün yavaş ekran kartı girmez); 16,67 ms sınırı.
     * Kare aralığı: kareler arasındaki saat süresi, yazılım ekran kartıyla; yalnız kademeler birbiriyle karşılaştırılsın diye.
     */
    private void olc(String defter, String ne, int kez, Runnable is) {
        List<Double> kare = new ArrayList<>(), disi = new ArrayList<>(), gfx = new ArrayList<>();
        java.util.TreeMap<String, Double> izlek = new java.util.TreeMap<>();
        double sure = 0;
        for (int i = 0; i < kez; i++) {
            s.kareSifirla();
            Cekirdek.basla(s); bekle(120);
            long t0 = simdi();
            is.run();
            sure += simdi() - t0;
            Cekirdek c = Cekirdek.bitir(s, t0);
            for (Cekirdek.Dilim d : c.kareler) kare.add(d.is);
            for (Cekirdek.Mesgul m : c.mesgul) { double x = Cekirdek.kareDisi(m); if (x > 1) disi.add(x); }
            c.izlekler.forEach((k, v) -> { double x = 0; for (double q : v) x += q; izlek.merge(k, x, Double::sum); });
            for (double[] u : s.kareOku().hepsi) gfx.add(u[2] - u[0]);
        }
        int y16 = 0, y33 = 0;
        for (double k : kare) { if (k > 16.67) y16++; if (k > 33.4) y33++; }
        List<String> en = new ArrayList<>(izlek.keySet());
        en.sort((x, y) -> Double.compare(izlek.get(y), izlek.get(x)));
        StringBuilder iz = new StringBuilder();
        for (int i = 0; i < Math.min(6, en.size()); i++) iz.append(String.format(Locale.ROOT, "%s %.0f, ", en.get(i), izlek.get(en.get(i))));
        s.yaz(Surucu.j("tur", "kare", "defter", defter, "islem", ne, "kez", kez, "kare", kare.size(), "p50", yuzde(kare, .5), "p95", yuzde(kare, .95), "p99", yuzde(kare, .99), "enCok", yuzde(kare, 1), "y16", y16, "y33", y33,
            "kareDisiP95", yuzde(disi, .95), "kareDisiEnCok", yuzde(disi, 1), "ekranP50", yuzde(gfx, .5), "ekranP95", yuzde(gfx, .95), "ekranP99", yuzde(gfx, .99), "sure", Math.round(sure), "izlekMs", iz.toString()));
    }

    /** Kalem kalktıktan sonra sayfanın son hâline varması: ardışık resimler son resimle aynı olana dek (ms). */
    private long netlesme(float[][] p, long ms) {
        s.kalem(p, ms);
        long t0 = simdi();
        List<Long> an = new ArrayList<>();
        List<int[]> r = new ArrayList<>();
        while (simdi() - t0 < 2600) { long a = simdi() - t0; Bitmap b = s.tamResim(); if (b == null) continue; an.add(a); r.add(kes(b, p)); b.recycle(); }
        int[] son = r.get(r.size() - 1);
        long netti = 0;
        for (int i = 0; i < r.size(); i++) if (enFark(r.get(i), son) > 24) netti = i + 1 < an.size() ? an.get(i + 1) : an.get(i);
        return netti;
    }

    private int[] kes(Bitmap b, float[][] p) {
        float x0 = 1e9f, y0 = 1e9f, x1 = 0, y1 = 0;
        for (float[] q : p) { x0 = Math.min(x0, q[0]); x1 = Math.max(x1, q[0]); y0 = Math.min(y0, q[1]); y1 = Math.max(y1, q[1]); }
        int X = Math.max(0, Math.round((x0 - 14) * s.kat)), Y = Math.max(0, Math.round((y0 - 14) * s.kat));
        int W = Math.min(b.getWidth() - X, Math.round((x1 - x0 + 28) * s.kat)), H = Math.min(b.getHeight() - Y, Math.round((y1 - y0 + 28) * s.kat));
        int[] o = new int[W * H];
        b.getPixels(o, 0, W, X, Y, W, H);
        return o;
    }

    private static int enFark(int[] a, int[] b) {
        if (a.length != b.length) return 255;
        int e = 0;
        for (int i = 0; i < a.length; i++) e = Math.max(e, Math.max(Math.abs((a[i] >> 16 & 255) - (b[i] >> 16 & 255)), Math.max(Math.abs((a[i] >> 8 & 255) - (b[i] >> 8 & 255)), Math.abs((a[i] & 255) - (b[i] & 255)))));
        return e;
    }

    // ---- 3: çizgi kademeleri ----

    /** Tek sayfada 500 ile 20.000 çizgi: aynı hareketler, aynı makinede, art arda. */
    private void kademe(String[] defterler) {
        String[] hep = new String[defterler.length + 1];
        hep[0] = "Kucuk0"; System.arraycopy(defterler, 0, hep, 1, defterler.length);
        hazirla(hep);
        // Isınma: ilk ölçülen kademe derlenmemiş kodun bedelini tek başına ödemesin.
        ac("Kucuk0"); bekle(1500); kalem(); for (int i = 0; i < 4; i++) { yaz(4, w * .56f, h * (.39f + .05f * i)); ileri(); bekle(900); } yakin(); bekle(500); sigdir(); kapat(); bekle(1200);
        for (String k : defterler) {
            Defter once = Defter.oku(s, k);
            s.not("bellek-once-" + k, s.bellek());
            List<Double> acma = new ArrayList<>(), kap = new ArrayList<>();
            for (int i = 0; i < 4; i++) { acma.add((double) ac(k)); bekle(1600); kap.add((double) kapat()); bekle(900); }
            s.yaz(Surucu.j("tur", "kademe-ac", "defter", k, "ne", once.toString(), "bayt", once.bayt, "acma", seri(acma), "kapama", seri(kap)));
            if (ac(k) < 0) { de(k + "-acilir", false); continue; }
            bekle(2000);
            panel(false);
            // İlk görünme: hafif sayfadan yoğun sayfaya ilk geçişte sayfa ne kadar boş kalıyor.
            long t0 = simdi();
            ileri();
            long goruldu = -1; int bos = 0;
            bekle(350);
            while (simdi() - t0 < 9000) { double[] m = murekkep(); if (m[0] > 25) { goruldu = simdi() - t0; break; } bos++; }
            s.yaz(Surucu.j("tur", "ilk-gorunme", "defter", k, "ms", goruldu, "bosResim", bos));
            bekle(2500);
            s.resim(k);
            de(k + "-gorunur", goruldu >= 0, "ms", goruldu);
            olc(k, "cevirme", 8, new Runnable() { int i; public void run() { if (i++ % 2 == 0) geriSayfa(); else ileri(); bekle(1300); } });
            olc(k, "yakinlastirma", 5, () -> { s.kistir(w / 2, h * .5f, 100, 320, .3, .3, 20, 30, 800); s.kistir(w / 2, h * .5f, 320, 100, .3, .3, -20, -30, 800); bekle(700); });
            sigdir(); yakin(); bekle(1200);
            olc(k, "yakinken-kaydirma", 6, () -> { s.kaydir(w * .7f, h * .65f, w * .35f, h * .4f, 700); bekle(300); s.kaydir(w * .35f, h * .4f, w * .7f, h * .65f, 700); bekle(500); });
            sigdir(); kalem();
            olc(k, "yazma-yogun-sayfada", 6, new Runnable() { int i; public void run() { yaz(6, w * .08f, h * (.36f + .05f * (i % 5))); i++; bekle(200); } });
            olc(k, "yazma-uzun-cizgi", 3, new Runnable() { int i; public void run() { s.kalem(egri(w * .06f, h * (.4f + .06f * i++), 60, 8, 26, .5), 1800); bekle(300); } });
            List<Double> net = new ArrayList<>();
            for (int i = 0; i < 6; i++) { net.add((double) netlesme(egri(w * .08f, h * (.37f + .045f * i), 40, 6, 16, .7), 420)); bekle(500); }
            s.yaz(Surucu.j("tur", "netlesme", "defter", k, "ms", seri(net)));
            olc(k, "aralik-siz-yazma-ve-kayit", 1, () -> { for (int i = 0; i < 6; i++) { yaz(4, w * .56f, h * (.39f + .05f * i)); bekle(1500); } });
            Surucu.Dugum g = s.bul("Geri al"), y = s.bul("Yinele");
            if (g != null) olc(k, "geri-al", 5, () -> { s.dokun(g.x(), g.y()); bekle(600); });
            if (y != null) olc(k, "yinele", 5, () -> { s.dokun(y.x(), y.y()); bekle(600); });
            arac.sec("Silgi"); bekle(500);
            olc(k, "silme", 3, new Runnable() { int i; public void run() { float q = h * (.4f + .05f * i++); s.kalem(new float[][]{{w * .08f, q}, {w * .45f, q + 12}}, 700); bekle(500); } });
            kalem();
            Defter son = dosya(k, 6000);
            s.not("bellek-sonra-" + k, s.bellek());
            // 36 + 3 + 6 + 24 çizgi yazıldı; silgi ise en az birini aldı.
            de(k + "-dosya-saglam", son.hata == null && son.sayfalar.size() == once.sayfalar.size() && son.oge() > once.oge() * .5, "once", once.oge(), "sonra", son.oge(), "hata", son.hata);
            long izi = son.parmakIzi();
            kapat(); bekle(3000);
            de(k + "-kapaninca-ayni", Defter.oku(s, k).parmakIzi() == izi);
            // Kalınan yer artık yoğun sayfa: defter doğrudan onunla açılır.
            acma.clear();
            for (int i = 0; i < 4; i++) { acma.add((double) ac(k)); bekle(1800); kapat(); bekle(1200); }
            s.yaz(Surucu.j("tur", "kademe-yogunda-ac", "defter", k, "acma", seri(acma)));
            bekle(1500);
            de(k + "-acip-kapayinca-ayni", Defter.oku(s, k).parmakIzi() == izi);
            de(k + "-ayakta", s.ayakta(k));
        }
        for (int i = 0; i < 3; i++) bekle(2000);
        s.not("bellek-bosta", s.bellek());
    }

    private int izNo;

    /** Silginin karesinde vakit nereye gidiyor: yöntem izi, sayfaya sığmış ve yakınken; yanında izsiz ölçüm. */
    private void silgiIz(String[] defterler) {
        String[] hep = new String[defterler.length + 1];
        hep[0] = "Kucuk0"; System.arraycopy(defterler, 0, hep, 1, defterler.length);
        hazirla(hep);
        ac("Kucuk0"); bekle(1500); arac.sec("Silgi"); for (int i = 0; i < 6; i++) { sil(.4f + .04f * i); ileri(); bekle(900); } kalem(); kapat(); bekle(1200);
        for (String k : defterler) {
            Defter once = Defter.oku(s, k);
            if (ac(k) < 0) { de(k + "-acilir", false); continue; }
            bekle(2000); panel(false); ileri(); bekle(6000);
            arac.sec("Silgi"); bekle(500);
            olc(k, "silme", 3, new Runnable() { int i; public void run() { sil(.34f + .04f * i++); } });
            iz(k + "-sigdir", () -> { for (int i = 0; i < 3; i++) sil(.48f + .04f * i); });
            yakin(); bekle(2500);
            olc(k, "silme-yakin", 3, new Runnable() { int i; public void run() { sil(.4f + .07f * i++); } });
            iz(k + "-yakin", () -> { for (int i = 0; i < 3; i++) sil(.62f + .07f * i); });
            sigdir(); kalem(); bekle(2500);
            Defter son = dosya(k, 6000);
            de(k + "-dosya-saglam", son.hata == null && son.sayfalar.size() == once.sayfalar.size() && son.oge() < once.oge(), "once", once.oge(), "sonra", son.oge(), "hata", son.hata);
            kapat(); bekle(1500);
        }
    }

    private void sil(float y) { s.kalem(new float[][]{{w * .08f, h * y}, {w * .45f, h * y + 12}}, 700); bekle(500); }

    private void iz(String ad, Runnable is) {
        String f = "/data/local/tmp/" + ad + ".trace";
        s.sh("su 0 am profile start --sampling 500 " + Surucu.PKT + " " + f); bekle(500);
        is.run();
        s.sh("su 0 am profile stop " + Surucu.PKT); bekle(3000);
        s.sh("su 0 cp " + f + " /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/" + String.format("%02d", izNo++) + "-" + ad + ".trace");
    }

    // ---- 4: sayfa çevirme ----

    private void cevir100() {
        hazirla("Buyuk500", "Kucuk0");
        ac("Buyuk500"); bekle(2500); panel(false);
        for (int i = 0; i < 3; i++) { ileri(); bekle(1200); }
        int bosDurdu = 0, bosAn = 0, bakis = 0;
        for (int[] x : new int[][]{{20, 900}, {50, 420}, {100, 170}, {100, 60}}) {
            s.not("bellek-once-" + x[0] + "x" + x[1], s.bellek());
            for (int i = 0; i < x[0]; i++) {
                if (x[1] >= 100 || i % 2 == 0) { if (i / 40 % 2 == 0) ileri(); else geriSayfa(); } else s.kaydir(w * .8f, h * .5f, w * .3f, h * .5f, 60);
                bekle(x[1]);
                if (i % 5 == 4) { double[] m = murekkep(); bakis++; if (m[0] < 1 && m[1] < 1) bosAn++; }
            }
            // Durunca: iki sayfa da dolu olmalı.
            long t0 = simdi(), dolu = -1;
            while (simdi() - t0 < 5000) { double[] m = murekkep(); if (m[0] > 1 && m[1] > 1) { dolu = simdi() - t0; break; } bekle(60); }
            if (dolu < 0) { bosDurdu++; s.resim("bos-" + x[0] + "-" + x[1]); }
            s.yaz(Surucu.j("tur", "cevirme-turu", "adet", x[0], "ara", x[1], "durunca-dolu-ms", dolu, "bellek", s.bellek()));
            de(x[0] + "-cevirme-" + x[1] + "ms-ayakta", s.ayakta("cevir") && defterde());
        }
        s.not("cevirirken-bos-gorulen", bosAn + " / " + bakis);
        de("durunca-bos-sayfa-yok", bosDurdu == 0, "bos", bosDurdu);
        // Yakınlaştırırken çevirme, çevirme sürerken yakınlaştırma, hareket sürerken araç değiştirme.
        for (int i = 0; i < 12; i++) {
            ileri(); s.kistir(w / 2, h * .5f, 110, 300, .2, .2, 0, 0, 260); ileri(); bekle(200);
            s.kistir(w / 2, h * .5f, 300, 110, .2, .2, 0, 0, 260); geriSayfa(); s.dokunAd(i % 2 == 0 ? "Silgi" : "Kalem", 600); if (s.menuAcik()) s.geri();
            bekle(250);
        }
        bekle(1500);
        for (int i = 0; i < 3 && s.menuAcik(); i++) { s.geri(); bekle(500); }
        sigdir(); bekle(1500);
        double[] m = murekkep();
        s.resim("karisik-hareket-sonrasi");
        de("karisik-hareket-sonrasi-dolu", m[0] > 1 && m[1] > 1 && s.ayakta("karisik"), "sol", m[0], "sag", m[1]);
        // Çevirir çevirmez yazılan çizgi görünen sayfaya, basıldığı yere düşer.
        kalem();
        Defter once = dosya("Buyuk500", 3000);
        double enAz = 1;
        for (int i = 0; i < 8; i++) {
            ileri(); bekle(650);
            float[][] p = egri(w * .58f, h * (.39f + .03f * i), 36, 9, 14, .6);
            s.kalem(p, 500); bekle(700);
            double z = iz(p); enAz = Math.min(enAz, z);
            if (z < .9) s.resim("cevirince-iz-" + i);
        }
        Defter son = dosya("Buyuk500", 4500);
        de("cevirir-cevirmez-yazilan-kalir", son.oge() - once.oge() == 8 && enAz > .9, "yeni", son.oge() - once.oge(), "enAzIz", enAz);
        s.not("bellek-cevirme-sonu", s.bellek());
        kapat(); bekle(4000);
        s.not("bellek-kapaninca", s.bellek());
    }

    // ---- 2: çizim biçimleri ----

    private void cizim() {
        hazirla("Kucuk0");
        ac("Kucuk0"); bekle(1800); panel(false); ileri(); bekle(1500); ileri(); bekle(1500);
        kalem();
        float x = w * .54f, y = h * .39f;
        List<Object[]> l = new ArrayList<>();
        l.add(new Object[]{"yavas", egri(x, y, 60, 7, 18, .6), 6000L});
        l.add(new Object[]{"hizli", egri(x, y + 50, 60, 7, 18, .6), 90L});
        float[][] daire = new float[64][];
        for (int i = 0; i < 64; i++) daire[i] = new float[]{x + 130 + (float) Math.cos(i * .1) * 70, y + 180 + (float) Math.sin(i * .1) * 70};
        l.add(new Object[]{"daire", daire, 1200L});
        l.add(new Object[]{"cok-kucuk", new float[][]{{x + 300, y + 120}, {x + 303, y + 122}}, 60L});
        l.add(new Object[]{"kisa", new float[][]{{x + 330, y + 160}, {x + 345, y + 166}}, 90L});
        l.add(new Object[]{"uzun-30-sn", null, 30000L});
        l.add(new Object[]{"cok-buyuk", new float[][]{{w * .53f, h * .38f}, {w * .97f, h * .5f}, {w * .53f, h * .66f}, {w * .97f, h * .72f}}, 1800L});
        for (Object[] o : l) {
            String ad = (String) o[0];
            float[][] p = (float[][]) o[1];
            if (p == null) { p = new float[800][]; for (int i = 0; i < 800; i++) p[i] = new float[]{x + (i % 100) * 4.5f * ((i / 100) % 2 == 0 ? 1 : -1) + ((i / 100) % 2 == 0 ? 0 : 450), y + 280 + i / 100 * 24 + (float) Math.sin(i * .5) * 7}; }
            Defter once = dosya("Kucuk0", 1800);
            s.kareSifirla();
            s.kalem(p, (Long) o[2]);
            bekle(500);
            double hemen = iz(p);
            Surucu.Kare k = s.kareOku();
            Defter son = dosya("Kucuk0", 3500);
            double sonra = iz(p);
            // Çizgi yazılınca şekle çevrilmiş olabilir (kalem sonunda beklemez, beklenmeyen dönüşümü iz oranı yakalar).
            if (!de(ad, son.oge() - once.oge() == 1 && hemen > .85 && sonra > .85, "yeni", son.oge() - once.oge(), "izHemen", hemen, "izSonra", sonra, "uiP95", k.uiP95, "uiEn", k.uiEn)) s.resim("cizim-" + ad);
        }
        s.resim("cizimler");
        // Kapatıp açınca hepsi aynı yerde.
        int[] a = sayfaResmi();
        kapat(); bekle(1500); ac("Kucuk0"); bekle(2500); s.durul(2500);
        double f = Surucu.fark(a, sayfaResmi());
        de("kapatip-acinca-ayni", f < 1.5, "fark", f);
        // Parmakla çizim (ayardan açılır).
        kitapligaDon(); bekle(1500);
        ayarYaz("finger_draws", true);
        s.baslat(true); kitaplikBekle(15000); bekle(1200); ac("Kucuk0"); bekle(2500); kalem();
        Defter once = dosya("Kucuk0", 1500);
        float[][] p = egri(w * .08f, h * .4f, 50, 8, 20, .6);
        s.yol(p, 700, Surucu.PARMAK, 0); bekle(700);
        double z = iz(p);
        Defter son = dosya("Kucuk0", 3500);
        de("parmakla", son.oge() - once.oge() == 1 && z > .85, "yeni", son.oge() - once.oge(), "iz", z);
        ayarYaz("finger_draws", false);
        s.baslat(true); kitaplikBekle(15000); bekle(1200); ac("Kucuk0"); bekle(2500); ileri(); bekle(1500); ileri(); bekle(1500); kalem();
        // Üst üste bin çizgi: gecikme artıyor mu.
        once = dosya("Kucuk0", 1500);
        List<Double> p95 = new ArrayList<>(), en = new ArrayList<>();
        int n = 0;
        for (int tur = 0; tur < 20; tur++) {
            s.kareSifirla();
            for (int i = 0; i < 50; i++) { float X = w * .1f + (i % 10) * 40, Y = h * .4f + (i / 10) * 22; s.kalem(new float[][]{{X, Y}, {X + 16, Y - 10}, {X + 34, Y + 12}}, 60); n++; }
            Surucu.Kare k = s.kareOku();
            p95.add(k.uiP95); en.add(k.uiEn);
        }
        son = dosya("Kucuk0", 5000);
        s.yaz(Surucu.j("tur", "bin-cizgi", "p95", seri(p95), "enCok", seri(en)));
        de("ust-uste-bin-cizgi", son.oge() - once.oge() == n, "yazilan", n, "dosyada", son.oge() - once.oge(), "ilkP95", sonCeyrek(p95, false), "sonP95", sonCeyrek(p95, true));
        s.resim("bin-cizgi");
        // Çiz ve sil art arda.
        once = son;
        for (int i = 0; i < 40; i++) {
            kalem0("Kalem"); float Y = h * (.42f + .02f * (i % 6)); s.kalem(new float[][]{{w * .6f, Y}, {w * .8f, Y + 4}}, 120); bekle(90);
            kalem0("Silgi"); s.kalem(new float[][]{{w * .58f, Y - 14}, {w * .7f, Y + 14}, {w * .83f, Y - 10}}, 220); bekle(90);
        }
        bekle(600);
        son = dosya("Kucuk0", 4000);
        s.yaz(Surucu.j("tur", "ciz-sil", "once", once.oge(), "sonra", son.oge()));
        de("ciz-sil-40-ayakta", s.ayakta("ciz-sil") && son.hata == null && son.oge() >= once.oge() - 1, "once", once.oge(), "sonra", son.oge());
        s.resim("ciz-sil");
    }

    private void kalem0(String ad) { Surucu.Dugum d = s.cubukta(ad); if (d != null) { s.dokun(d.x(), d.y()); bekle(260); if (s.menuAcik()) { s.geri(); bekle(350); } } }

    /** Her yakınlıkta kalemin bastığı yerle çizginin çıktığı yer aynı mı. */
    private void isabet() {
        hazirla("Kucuk0");
        ac("Kucuk0"); bekle(1800); panel(false); ileri(); bekle(1500); ileri(); bekle(1500); kalem();
        Defter once = dosya("Kucuk0", 1500);
        int n = 0; double enAz = 1;
        for (int tur = 0; tur < 24; tur++) {
            sigdir();
            int kac = tur % 6;
            if (kac == 5) s.kistir(w / 2, h * .5f, 300, 150, .2, .2, 0, 0, 400);
            else for (int i = 0; i < kac; i++) { s.kistir(w * .5f, h * .5f, 120, 210, .1 * tur, .1 * tur, 0, 0, 350); bekle(250); }
            if (kac > 1 && kac < 5) { s.kaydir(w * .6f, h * .55f, w * .5f, h * .5f, 260); }
            bekle(1300);
            // Kâğıdın üstünde olduğu bilinen orta bölgeye, ince ve düz olmayan bir iz.
            float[][] p = egri(w * (kac == 0 || kac == 5 ? .56f : .08f), h * (kac == 5 ? .46f + .004f * tur : .39f + .012f * tur), 40, kac == 5 ? 4 : 8, kac == 5 ? 8 : 15, .7);
            s.kalem(p, 480); bekle(900);
            double z = iz(p);
            n++;
            enAz = Math.min(enAz, z);
            s.yaz(Surucu.j("tur", "isabet", "yakinlik", kac, "iz", z));
            if (z < .9) s.resim("isabet-" + tur);
        }
        sigdir();
        Defter son = dosya("Kucuk0", 4000);
        de("yakinlikta-isabet", enAz >= .9, "enAz", enAz, "deneme", n);
        de("hepsi-dosyada", son.oge() - once.oge() == n, "yeni", son.oge() - once.oge(), "deneme", n);
        // Uzun yakınlaştırma: 60 kez girip çıkınca sayfa aynı yerde ve net.
        s.durul(2500);
        int[] a = sayfaResmi();
        s.not("bellek-zum-once", s.bellek());
        for (int i = 0; i < 60; i++) { s.kistir(w * .5f, h * .5f, 90, 340, .2, .2, 0, 0, 260); s.kistir(w * .5f, h * .5f, 340, 90, .2, .2, 0, 0, 260); if (i % 10 == 9) bekle(500); }
        sigdir(); bekle(2500); s.durul(2500);
        s.not("bellek-zum-sonra", s.bellek());
        double f = Surucu.fark(a, sayfaResmi());
        de("60-yakinlastirma-sonrasi-ayni", f < 1.5 && s.ayakta("zum"), "fark", f);
    }

    /** 120 çizgi, hepsini geri al, hepsini yinele; sonra araya yeni çizgi. */
    private void geriAgir() {
        hazirla("Kucuk1");
        ac("Kucuk1"); bekle(1800); panel(false); kalem();
        Defter bas = dosya("Kucuk1", 1500);
        for (int i = 0; i < 120; i++) { float x = w * .56f + (i % 12) * 34, y = h * .385f + (i / 12) * 30; s.kalem(new float[][]{{x, y}, {x + 12, y - 8}, {x + 24, y + 8}}, 70); }
        Defter dolu = dosya("Kucuk1", 4000);
        de("120-cizgi", dolu.oge() - bas.oge() == 120, "yeni", dolu.oge() - bas.oge());
        Surucu.Dugum g = s.cubukta("Geri al"), y = s.cubukta("Yinele");
        if (g == null || y == null) { de("dugmeler", false); return; }
        for (int kez = 0; kez < 2; kez++) {
            List<Double> en = new ArrayList<>();
            for (int i = 0; i < 12; i++) { s.kareSifirla(); for (int k = 0; k < 10; k++) { s.dokun(g.x(), g.y()); bekle(60); } en.add(s.kareOku().uiEn); }
            Defter d = dosya("Kucuk1", 4000);
            de("hepsi-geri-" + kez, d.farkliSayfa(bas) == 0, "kalan", d.oge() - bas.oge(), "uiEn", seri(en));
            en.clear();
            for (int i = 0; i < 12; i++) { s.kareSifirla(); for (int k = 0; k < 10; k++) { s.dokun(y.x(), y.y()); bekle(60); } en.add(s.kareOku().uiEn); }
            d = dosya("Kucuk1", 4000);
            de("hepsi-yinele-" + kez, d.farkliSayfa(dolu) == 0, "eksik", dolu.oge() - d.oge(), "uiEn", seri(en));
        }
        for (int i = 0; i < 30; i++) { s.dokun(g.x(), g.y()); bekle(60); }
        bekle(400);
        yaz(1, w * .1f, h * .5f);
        for (int i = 0; i < 5; i++) { s.dokun(y.x(), y.y()); bekle(80); }
        Defter d = dosya("Kucuk1", 4000);
        de("geri-alip-yazinca-yinele-durur", d.oge() - bas.oge() == 91, "yeni", d.oge() - bas.oge());
        s.resim("geri-agir");
    }

    // ---- 2 ve 5: çizerken kesinti ----

    /** Kalem kâğıttayken [ne] olur; ekranda görünen, dosyadaki ve açılınca çıkan aynı olmalı, sonraki çizgi de çalışmalı. */
    private void yazarken() {
        hazirla("Kucuk0", "Kucuk1");
        String[] neler = {"ana-ekran", "ekran-kapat", "dondur", "geri-tusu", "bildirim-paneli", "ikinci-parmak", "son-uygulamalar", "gece-modu"};
        for (int tur = 0; tur < 2; tur++) for (String ne : neler) {
            kitapligaDon(); bekle(900);
            if (ac("Kucuk0") < 0) { de(ne + "-acilmadi", false); continue; }
            bekle(1500); panel(false); kalem();
            Defter once = dosya("Kucuk0", 1500);
            float[][] p = egri(w * .56f, h * (.39f + .035f * java.util.Arrays.asList(neler).indexOf(ne) + .015f * tur), 60, 7, 14, .6);
            Thread k = new Thread(() -> {
                bekle(700);
                switch (ne) {
                    case "ana-ekran": s.sh("input keyevent 3"); break;
                    case "ekran-kapat": s.sh("input keyevent 223"); break;
                    case "dondur": s.sh("settings put system accelerometer_rotation 0"); s.sh("settings put system user_rotation 1"); break;
                    case "geri-tusu": s.sh("input keyevent 4"); break;
                    case "bildirim-paneli": s.sh("cmd statusbar expand-notifications"); break;
                    case "ikinci-parmak": s.sh("input tap " + Math.round(w * .2f * s.kat) + " " + Math.round(h * .6f * s.kat)); break;
                    case "son-uygulamalar": s.sh("input keyevent 187"); break;
                    default: s.sh("cmd uimode night yes");
                }
            });
            k.start();
            s.kalem(p, 1700);
            try { k.join(8000); } catch (InterruptedException ignored) { }
            bekle(1500);
            switch (ne) {
                case "ekran-kapat": s.sh("input keyevent 224"); s.sh("wm dismiss-keyguard"); break;
                case "dondur": s.sh("settings put system user_rotation 0"); break;
                case "bildirim-paneli": s.sh("cmd statusbar collapse"); break;
                case "gece-modu": s.sh("cmd uimode night no"); break;
                default:
            }
            bekle(1200);
            if (ne.equals("ana-ekran") || ne.equals("son-uygulamalar") || ne.equals("ekran-kapat")) { s.baslat(false); bekle(1800); }
            boolean ayakta = s.ayakta(ne);
            if (kitaplikta()) { acik = null; ac("Kucuk0"); bekle(1500); }
            Defter ara = dosya("Kucuk0", 3500);
            double z = iz(p);
            // Kesintiden sonra kalem tutukluk yapmadan yazar.
            kalem();
            float[][] q = egri(w * .1f, h * (.39f + .035f * java.util.Arrays.asList(neler).indexOf(ne) + .015f * tur), 40, 8, 10, .6);
            s.kalem(q, 420); bekle(700);
            double z2 = iz(q);
            Defter son = dosya("Kucuk0", 3500);
            int kalan = ara.oge() - once.oge();
            s.yaz(Surucu.j("tur", "yazarken", "ne", ne, "kesilenCizgi", kalan, "gorunenPay", z, "sonraki", son.oge() - ara.oge(), "sonrakiIz", z2));
            de(ne + "-ayakta", ayakta && ara.hata == null, "hata", ara.hata);
            // Çizgi ya vardır ve görünür ya da yoktur ve görünmez.
            de(ne + "-ekran-dosya-ayni", kalan == 0 ? z < .25 : kalan >= 1 && z > .2, "dosyada", kalan, "gorunen", z);
            if (!de(ne + "-sonraki-cizgi", son.oge() - ara.oge() == 1 && z2 > .85, "yeni", son.oge() - ara.oge(), "iz", z2)) s.resim(ne + "-sonra");
            if (tur == 0) s.resim(ne);
        }
        s.sh("settings put system user_rotation 0");
    }

    /** Pencere boyu değişince (bölünmüş ekran, katlanır cihaz, başka ekran): çizgiler ve sayfa yerinde. */
    private void boyut() {
        hazirla("Kucuk1");
        ac("Kucuk1"); bekle(1800); panel(false); ileri(); bekle(1300); kalem(); yaz(4, w * .56f, h * .4f);
        Defter once = dosya("Kucuk1", 3500);
        s.durul(2500);
        int[] g = sayfaResmi();
        String[] wm = s.sh("wm size").trim().split("\\s+");
        String asil = wm[wm.length - 1];
        for (String b : new String[]{"540x960", "960x600", "400x860", "1000x700", "600x600", "800x1280"}) {
            s.sh("wm size " + b); bekle(2600);
            s.resim("boyut-" + b);
            de(b + "-ayakta", s.ayakta("boyut-" + b) && defterde());
            s.kaydir(w * .8f, h * .5f, w * .3f, h * .5f, 200); bekle(1200);
        }
        s.sh("wm size " + asil); bekle(3000);
        for (int i = 0; i < 12; i++) { geriSayfa(); bekle(350); }
        bekle(1200); ileri(); bekle(900); ileri(); bekle(1500); s.durul(2500);
        Defter son = dosya("Kucuk1", 2500);
        // Başka boyutlardaki kaydırmalar sayfa çevirir ya da kalemsiz dokunur; çizgi eklememeli, eksiltmemeli.
        de("cizgiler-ayni", son.oge() == once.oge(), "once", once.oge(), "sonra", son.oge());
        s.yaz(Surucu.j("tur", "boyut-donus", "fark", Surucu.fark(g, sayfaResmi())));
        s.resim("boyut-donus");
        // Yazı boyu ve ekran yoğunluğu.
        for (String x : new String[]{"1.3", "0.85", "1.0"}) { s.sh("settings put system font_scale " + x); bekle(2500); de("yazi-boyu-" + x, s.ayakta("yazi" + x)); s.resim("yazi-" + x); }
        kitapligaDon(); bekle(1500);
        de("kitaplik", kitaplikta());
    }

    // ---- 5: depolama dolu ----

    private long bos() { String[] a = s.sh("df -k /data").trim().split("\n"); String[] x = a[a.length - 1].trim().split("\\s+"); return Long.parseLong(x[3]); }

    private void doldur(long kalanKb) {
        for (int i = 0; i < 12; i++) {
            long b = bos() - kalanKb;
            if (b <= 64) break;
            s.sh("su 0 fallocate -l " + b * 1024 + " /data/media/0/Download/dolgu" + i);
            if (bos() - kalanKb > 256) s.sh("su 0 dd if=/dev/zero of=/data/media/0/Download/dolgu" + i + "b bs=1048576 count=" + Math.max(1, (bos() - kalanKb) / 1024));
        }
    }

    private void bosalt() { s.sh("su 0 sh -c rm${IFS}-f${IFS}/data/media/0/Download/dolgu*"); s.sh("su 0 find /data/media/0/Download -name dolgu* -delete"); bekle(1500); }

    /** Yalnız emülatörün kendi diski doldurulur. Dolu diskte rapor da yazılamaz: sonuçlar yer açılınca yazılır. */
    private void dolu() {
        hazirla("Kucuk1", "Yogun");
        for (String k : new String[]{"Kucuk1", "Yogun"}) {
            Defter bas = Defter.oku(s, k);
            ac(k); bekle(2000); panel(false); ileri(); bekle(1500); kalem();
            yaz(3, w * .56f, h * .4f);
            Defter saglam = dosya(k, 4000);
            de(k + "-dolmadan-kayit", saglam.oge() - bas.oge() == 3, "yeni", saglam.oge() - bas.oge());
            doldur(0);
            long bos0 = bos();
            yaz(4, w * .56f, h * .48f);
            Bitmap r1 = s.tamResim();
            String m = mesaj(KAYIT_HATASI, 9000);
            Bitmap r2 = s.tamResim();
            long bos1 = bos();
            Defter d = Defter.oku(s, k), e;
            boolean kaydoldu = d.hata == null && d.oge() - saglam.oge() == 4;
            String m2 = null;
            Bitmap r3 = null;
            if (k.equals("Kucuk1")) {
                bosalt(); bekle(6000);
                e = Defter.oku(s, k);
                s.yaz(Surucu.j("tur", "yer-acilinca", "defter", k, "kendiliginden", e.oge() - saglam.oge()));
                yaz(1, w * .1f, h * .5f);
                e = dosya(k, 4500);
                de(k + "-yer-acilinca-hepsi-kaydolur", e.hata == null && e.oge() - saglam.oge() == 5, "yeni", e.oge() - saglam.oge(), "beklenen", 5);
                kapat(); bekle(1500);
            } else {
                // Disk doluyken defteri kapat, uygulamayı öldür, yer aç, yeniden aç: ne kaldı?
                long kp = kapat();
                m2 = mesaj(KAYIT_HATASI, 4000);
                r3 = s.tamResim();
                s.sh("am force-stop " + Surucu.PKT); bekle(500);
                bosalt();
                s.baslat(true); kitaplikBekle(15000); bekle(2000);
                ac(k); bekle(3000); kapat(); bekle(3000);
                e = Defter.oku(s, k);
                s.yaz(Surucu.j("tur", "dolu-kapat-oldur-ac", "defter", k, "kapanmaMs", kp, "kapatincaMesaj", String.valueOf(m2), "yeni", e.oge() - saglam.oge(), "beklenen", 4, "dosya", e.toString()));
                de(k + "-dolu-kapatinca-soyler-ya-da-saklar", e.oge() - saglam.oge() == 4 || m != null || m2 != null, "kalan", e.oge() - saglam.oge(), "mesaj", String.valueOf(m2));
                de(k + "-dolu-sonrasi-dosya-saglam", e.hata == null && e.oge() >= saglam.oge(), "dosya", e.toString());
            }
            if (r1 != null) s.resimYaz("dolu-yazinca-" + k, r1);
            if (r2 != null) s.resimYaz("dolu-sonra-" + k, r2);
            if (r3 != null) s.resimYaz("dolu-kapatinca-" + k, r3);
            s.yaz(Surucu.j("tur", "dolu", "defter", k, "bosKb", bos0, "bosKbSonra", bos1, "mesaj", String.valueOf(m), "dosya", d.toString(), "yeni", d.oge() - saglam.oge()));
            de(k + "-dolu-diskte-dosya-bozulmaz", d.hata == null && d.oge() >= saglam.oge(), "dosya", d.toString());
            de(k + "-kaydedemezse-soyler", kaydoldu || m != null, "kaydoldu", kaydoldu, "mesaj", String.valueOf(m));
        }
        // Dolu diskte uygulamanın açılışı ve yeni defter.
        doldur(0);
        s.baslat(true);
        boolean k = kitaplikBekle(20000);
        Bitmap a = s.tamResim(), b = null;
        String m = null;
        if (k) { yeni("Hızlı not"); m = mesaj(".*(oluşturulamadı|kaydedilemedi).*", 7000); b = s.tamResim(); }
        String p = s.surec();
        bosalt();
        if (a != null) s.resimYaz("dolu-acilis", a);
        if (b != null) s.resimYaz("dolu-hizli-not", b);
        s.not("dolu-hizli-not", String.valueOf(m));
        de("dolu-diskte-acilir", k); de("dolu-diskte-yeni-not-olmadigini-soyler", m != null, "mesaj", String.valueOf(m));
        de("dolu-yeni-defter-ayakta", !p.isEmpty() && p.equals(s.pid), "surec", p, "beklenen", s.pid);
        kitapligaDon();
    }

    // ---- 5: cihazın yeniden başlaması (kos.sh emülatörü açar) ----

    private static final int[] BEKLE = {0, 1500, 4000, 15000, 0, 1500, 4000, 15000};

    /** Yazar, [BEKLE] kadar bekler ve cihazı kapatır: ilk dördü düzgün yeniden başlatma, sonrakiler elektrik kesilmesi gibi. */
    private void yenidenYaz(int tur) {
        if (tur == 0) hazirla("Kucuk0", "Kucuk1");
        else { s.baslat(true); kitaplikBekle(20000); bekle(1500); }
        Defter once = Defter.oku(s, "Kucuk0");
        ac("Kucuk0"); bekle(1800); panel(false); kalem();
        yaz(4, w * .56f, h * (.39f + .04f * tur));
        bekle(5000);
        Defter ara = Defter.oku(s, "Kucuk0");
        yaz(3, w * .08f, h * (.39f + .04f * tur));
        s.yaz(Surucu.j("tur", "yeniden-once", "i", tur, "oge", once.oge(), "ilk", ara.oge() - once.oge(), "sert", tur >= 4, "bekle", BEKLE[tur]));
        bekle(BEKLE[tur]);
        if (tur < 4) s.sh("svc power reboot"); else s.sh("su 0 sh -c echo${IFS}b>/proc/sysrq-trigger");
        bekle(60000);
    }

    private void yenidenBak(int tur) {
        long once = -1, ilk = 0;
        try (java.io.BufferedReader b = new java.io.BufferedReader(new java.io.FileReader(new java.io.File(s.cikti, "rapor.jsonl")))) {
            for (String x; (x = b.readLine()) != null; ) if (x.contains("\"yeniden-once\"")) { org.json.JSONObject o = new org.json.JSONObject(x); if (o.getInt("i") == tur) { once = o.getLong("oge"); ilk = o.getLong("ilk"); } }
        } catch (Exception e) { s.not("okunamadi", e.toString()); }
        Defter ham = Defter.oku(s, "Kucuk0");
        s.baslat(true); boolean k = kitaplikBekle(30000); bekle(2500);
        Defter acilista = Defter.oku(s, "Kucuk0");
        ac("Kucuk0"); bekle(3000); s.resim("yeniden-" + tur); kapat(); bekle(3000);
        Defter son = Defter.oku(s, "Kucuk0"), oteki = Defter.oku(s, "Kucuk1");
        String ne = tur < 4 ? "duzgun" : "elektrik";
        s.yaz(Surucu.j("tur", "yeniden", "i", tur, "nasil", ne, "bekle", BEKLE[tur], "ilkDortKaydi", ilk, "dosyada", ham.oge() - once, "dosyaHata", String.valueOf(ham.hata), "acilista", acilista.oge() - once, "defterAcilinca", son.oge() - once, "hata", String.valueOf(son.hata)));
        de(ne + "-" + BEKLE[tur] + "-dosya-saglam", once > 0 && son.hata == null && son.oge() >= once, "oge", son.oge() - once, "acinca", String.valueOf(ham.hata), "son", String.valueOf(son.hata));
        de(ne + "-" + BEKLE[tur] + "-kaydolmus-yazi-kalir", son.oge() - once >= ilk && ilk == 4, "kalan", son.oge() - once, "ilk", ilk);
        if (BEKLE[tur] >= 4000) de(ne + "-" + BEKLE[tur] + "-hepsi-kalir", son.oge() - once == 7, "kalan", son.oge() - once);
        de(ne + "-" + BEKLE[tur] + "-acilir", k && oteki.hata == null, "oteki", oteki.toString());
    }

    // ---- 5 ve 7: çevrimdışı ----

    private void cevrimdisi() {
        s.sh("cmd connectivity airplane-mode enable"); s.sh("svc wifi disable"); s.sh("svc data disable");
        bekle(2000);
        s.not("ag", s.sh("ping -c 1 -W 2 8.8.8.8").replace('\n', ' '));
        hazirla("Kucuk0", "Kucuk1");
        de("cevrimdisi-ilk-acilis", kitaplikta());
        Defter once = Defter.oku(s, "Kucuk0");
        ac("Kucuk0"); bekle(1500); kalem(); yaz(5, w * .56f, h * .45f);
        de("cevrimdisi-kayit", dosya("Kucuk0", 3500).oge() - once.oge() == 5);
        kapat(); bekle(1200);
        de("cevrimdisi-yeni-defter", yeni("Hızlı not") && defterBekle(9000));
        bekle(1000); kitapligaDon();
        s.dokunAd("Sol menüyü aç", 2000); bekle(800); s.dokunAd("Bulut", 2000); bekle(1500); s.resim("cevrimdisi-bulut"); s.dok("cevrimdisi-bulut");
        Surucu.Dugum d = s.bul(x -> x.yazi.contains("bağla") || x.yazi.contains("Bağla") || x.yazi.contains("Oturum aç"));
        if (d != null) { s.dokun(d.x(), d.y()); bekle(6000); s.resim("cevrimdisi-baglan"); s.dok("cevrimdisi-baglan"); }
        de("cevrimdisi-bulut-ayakta", s.ayakta("bulut"));
        s.baslat(false); bekle(1000); kitapligaDon();
        // Yazarken ağ gidip gelir.
        ac("Kucuk1"); bekle(1500); kalem(); once = dosya("Kucuk1", 1000);
        for (int i = 0; i < 6; i++) { s.sh("cmd connectivity airplane-mode " + (i % 2 == 0 ? "disable" : "enable")); yaz(2, w * .56f, h * (.39f + .05f * i)); }
        de("ag-gidip-gelirken-kayit", dosya("Kucuk1", 3500).oge() - once.oge() == 12);
        s.sh("cmd connectivity airplane-mode disable"); s.sh("svc wifi enable"); s.sh("svc data enable");
    }

    // ---- 5: dışa ve içe aktarma ----

    /** Kitaplıkta [ad]'a basılı tut → Paylaş → Aygıta kaydet → [tur]; kaydedilen dosyanın yolu. */
    private String aygitaKaydet(String ad, String tur, String uzanti, long ms) {
        kitapligaDon();
        Surucu.Dugum d = kapak(ad);
        if (d == null) return "";
        bekle(500);
        s.uzunBas(d.x(), d.y() - 150); bekle(1000);
        s.dokunAd("Paylaş", 2500); bekle(900);
        Surucu.Dugum alt = null;
        for (Surucu.Dugum x : s.ekran()) if (x.yazi.equals(tur) && (alt == null || x.y() > alt.y())) alt = x;
        if (alt == null) { s.dok("aygita-kaydet-yok"); return ""; }
        s.dokun(alt.x(), alt.y()); bekle(3500);
        Surucu.Dugum k = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazi.equalsIgnoreCase("save") || x.yazi.equalsIgnoreCase("kaydet")) return x; return null; }, 6000);
        s.dok("kaydet-secici-" + ad);
        if (k != null) s.dokun(k.x(), k.y());
        String son = "";
        long bas = simdi();
        while (simdi() - bas < ms) { bekle(1500); String l = s.sh("find /sdcard/Download /sdcard/Documents -name " + ad + "*" + uzanti + " -size +1k -exec ls -l {} +").trim(); if (!l.isEmpty() && l.equals(son)) break; son = l; }
        for (int i = 0; i < 4 && !kitaplikta(); i++) { s.geri(); bekle(900); }
        String[] x = son.split("\n")[0].trim().split("\\s+");
        return son.isEmpty() ? "" : x[x.length - 1];
    }

    private void disaAktar() {
        hazirla("Kucuk1", "Yogun", "Buyuk500", "Kucuk0");
        // Kucuk0: sticker'lı ve yazılı olsun ki dosyada yalnız çizgi olmasın.
        Ek ek = new Ek(s);
        ek.stickerKur();
        ac("Kucuk0"); bekle(1800); panel(false); kalem(); yaz(5, w * .56f, h * .4f);
        boolean sticker = ek.stickerKoy(); bekle(1500); s.dokun(w * .5f, h * .9f); bekle(3500); kapat(); bekle(1500);
        for (String k : new String[]{"Kucuk0", "Kucuk1", "Yogun", "Buyuk500"}) {
            Defter once = Defter.oku(s, k);
            String yol = aygitaKaydet(k, "Efnotes dosyası", ".efnotes", 90000);
            s.not("disari-" + k, yol);
            if (!de(k + "-disa-aktarilir", !yol.isEmpty(), "yol", yol)) continue;
            // İçe alma: dosya kütüphane klasörüne başka adla konur (kullanıcının dosya yöneticisiyle yaptığı gibi).
            s.sh("cp " + yol + " " + Defter.KLASOR + "Geri" + k + ".efnotes");
            Defter d = Defter.oku(s, "Geri" + k);
            de(k + "-disaridaki-ayni", d.hata == null && d.farkliSayfa(once) == 0, "farkli", d.farkliSayfa(once), "once", once.toString(), "sonra", d.toString());
        }
        s.baslat(true); kitaplikBekle(15000); bekle(2500);
        for (String k : new String[]{"Kucuk0", "Kucuk1", "Yogun", "Buyuk500"}) {
            Defter once = Defter.oku(s, k);
            boolean a = ac("Geri" + k) >= 0; bekle(2500); ileri(); bekle(1500); s.resim("geri-" + k); kapat(); bekle(2500);
            Defter d = Defter.oku(s, "Geri" + k);
            de(k + "-ice-alinip-acilir", a && d.hata == null && d.farkliSayfa(once) == 0, "acildi", a, "farkli", d.farkliSayfa(once));
        }
        s.not("sticker-kondu", sticker);
        // Yedek: klasörün tamamı kopyalanır, uygulama silinip yeniden kurulur, klasör geri konur.
        String yedek = "/data/local/tmp/yedek";
        s.sh("su 0 rm -rf " + yedek); s.sh("su 0 cp -r " + Defter.KLASOR.replace("/sdcard/", "/data/media/0/") + " " + yedek); s.sh("su 0 chmod -R 777 " + yedek);
        TreeSet<String> l = new TreeSet<>();
        for (String x : s.sh("ls " + yedek).split("\n")) if (x.trim().endsWith(".efnotes")) l.add(x.trim());
        List<Defter> eski = new ArrayList<>();
        for (String x : l) eski.add(Defter.oku(s, x));
        hazirla();
        for (String x : l) s.sh("cp " + yedek + "/" + x + " " + Defter.KLASOR + x);
        s.baslat(true); kitaplikBekle(15000); bekle(2500);
        int i = 0, bozuk = 0;
        for (String x : l) { Defter d = Defter.oku(s, x); if (d.hata != null || d.farkliSayfa(eski.get(i)) != 0) bozuk++; i++; }
        de("temiz-kurulumda-yedekten-donus", l.size() >= 4 && bozuk == 0 && ac("Yogun") >= 0, "defter", l.size(), "bozuk", bozuk);
        bekle(2000); s.resim("yedekten-donus"); kapat(); bekle(1500);
        // PDF olarak dışarı: yoğun ve çok sayfalı.
        for (String k : new String[]{"Yogun", "Buyuk500"}) {
            long bas = simdi();
            String yol = aygitaKaydet(k, "PDF", ".pdf", 420000);
            int n = pdfSayfa(yol);
            de(k + "-pdf-olarak", n == Defter.oku(s, k).sayfalar.size(), "sayfa", n, "sn", (simdi() - bas) / 1000, "yol", yol, "bayt", yol.isEmpty() ? 0 : Surucu.sayi(s.sh("stat -c %s " + yol), "(\\d+)"));
        }
    }

    private int pdfSayfa(String yol) {
        if (yol == null || yol.isEmpty()) return -1;
        java.io.File f = new java.io.File(s.cikti, "gecici.pdf");
        s.sh("su 0 cp " + yol.replace("/sdcard/", "/data/media/0/") + " /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/gecici.pdf");
        s.sh("su 0 chmod 666 /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/gecici.pdf");
        try (android.graphics.pdf.PdfRenderer r = new android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY))) { return r.getPageCount(); }
        catch (Exception e) { s.not("pdf-okunamadi", e.toString()); return -1; }
        finally { f.delete(); s.sh("su 0 rm -f /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/gecici.pdf"); }
    }

    // ---- 7: üstüne güncelleme ----

    /** Kurulu olan eski sürümdür; kos.sh yenisini /data/local/tmp/apk2.apk'ye koyar. Defterler, ayarlar ve son sayfa kalmalı. */
    private void guncelleme() {
        hazirla("Kucuk0", "Kucuk1", "Yogun", "Fosfor");
        Ek ek = new Ek(s);
        ek.stickerKur();
        ac("Kucuk1"); bekle(1800); panel(false); ileri(); bekle(1200); ileri(); bekle(1500); kalem(); yaz(6, w * .56f, h * .4f); ek.stickerKoy(); bekle(1200); s.dokun(w * .5f, h * .9f); bekle(3500);
        s.durul(2500);
        int[] g = sayfaResmi(); s.resim("eski-surum");
        kapat(); bekle(1500); s.resim("eski-kitaplik");
        String[] hep = {"Kucuk0", "Kucuk1", "Yogun", "Fosfor"};
        List<Defter> once = new ArrayList<>();
        for (String k : hep) once.add(Defter.oku(s, k));
        String ayar = s.sh("su 0 cat " + Ayarlar.DOSYA);
        String v = s.sh("dumpsys package " + Surucu.PKT + " | grep lastUpdateTime");
        // Uygulama açık dururken güncellenir: mağazanın yaptığı da budur.
        ac("Kucuk0"); bekle(1500); kalem(); yaz(3, w * .56f, h * .5f); bekle(200);
        String sonuc = s.sh("pm install -r -g /data/local/tmp/apk2.apk").trim();
        s.not("kurulum", sonuc);
        if (!de("ustune-kurulur", sonuc.contains("Success"), "sonuc", sonuc)) return;
        bekle(2500);
        s.baslat(true); de("guncellenince-acilir", kitaplikBekle(25000)); bekle(2500);
        s.resim("yeni-kitaplik");
        ac("Kucuk0"); bekle(2500); kapat(); bekle(2500);
        Defter k0 = Defter.oku(s, "Kucuk0");
        s.yaz(Surucu.j("tur", "guncellenirken-yazilan", "kalan", k0.oge() - once.get(0).oge(), "yazilan", 3));
        de("guncellerken-dosya-saglam", k0.hata == null && k0.oge() >= once.get(0).oge(), "hata", k0.hata);
        for (int i = 1; i < hep.length; i++) { Defter d = Defter.oku(s, hep[i]); de(hep[i] + "-ayni", d.hata == null && d.farkliSayfa(once.get(i)) == 0, "farkli", d.farkliSayfa(once.get(i))); }
        ac("Kucuk1"); bekle(2500); s.durul(2500); s.resim("yeni-surum-sayfa");
        s.yaz(Surucu.j("tur", "guncelleme-gorunum", "fark", Surucu.fark(g, sayfaResmi())));
        kalem(); Defter o = Defter.oku(s, "Kucuk1"); yaz(4, w * .56f, h * .55f); Defter d = dosya("Kucuk1", 3500);
        de("yeni-surumde-yazilir", d.oge() - o.oge() == 4, "yeni", d.oge() - o.oge());
        for (int i = 1; i < hep.length; i++) { kitapligaDon(); bekle(800); boolean a = ac(hep[i]) >= 0; bekle(2000); ileri(); bekle(1200); s.resim("yeni-" + hep[i]); kapat(); bekle(2500); de(hep[i] + "-yeni-surumde-acilir", a && Defter.oku(s, hep[i]).hata == null); }
        String sonra = s.sh("su 0 cat " + Ayarlar.DOSYA);
        try {
            org.json.JSONObject a = new org.json.JSONObject(ayar).getJSONObject("prefs"), b = new org.json.JSONObject(sonra).getJSONObject("prefs");
            List<String> degisen = new ArrayList<>();
            for (java.util.Iterator<String> i = a.keys(); i.hasNext(); ) { String q = i.next(); if (!String.valueOf(a.opt(q)).equals(String.valueOf(b.opt(q)))) degisen.add(q); }
            s.not("ayar-degisen", degisen.toString());
            de("ayarlar-kalir", b.length() >= a.length(), "degisen", degisen.toString());
        } catch (org.json.JSONException e) { de("ayarlar-kalir", false, "hata", e.toString()); }
        s.not("surum", v + " → " + s.sh("dumpsys package " + Surucu.PKT + " | grep lastUpdateTime"));
    }

    // ---- 6: PDF ----

    private long pdfAc(String ad) { long t0 = simdi(); long a = ac(ad); return a < 0 ? -1 : simdi() - t0; }

    private void pdf() {
        hazirla("Kucuk0");
        for (String p : new String[]{"BuyukBelge", "CokSayfa"}) s.sh("cp /data/local/tmp/veri/" + p + ".pdf " + Defter.KLASOR + p + ".pdf");
        s.baslat(true); kitaplikBekle(15000); bekle(4000);
        s.resim("pdf-kitaplik");
        for (String p : new String[]{"BuyukBelge", "CokSayfa"}) {
            long bayt = Surucu.sayi(s.sh("stat -c %s " + Defter.KLASOR + p + ".pdf"), "(\\d+)");
            s.not("bellek-once-" + p, s.bellek());
            long a = pdfAc(p);
            if (!de(p + "-acilir", a >= 0, "ms", a, "bayt", bayt)) { s.dok(p + "-acilmadi"); continue; }
            bekle(3000); panel(false); ileri(); bekle(2500);
            s.resim(p);
            de(p + "-gorunur", Math.max(murekkep()[0], murekkep()[1]) > 1, "sol", murekkep()[0], "sag", murekkep()[1]);
            t.defter = p;
            olc(p, "cevirme", 10, () -> { ileri(); bekle(1400); });
            for (int i = 0; i < 60; i++) { ileri(); bekle(160); }
            long t0 = simdi(), dolu = -1;
            while (simdi() - t0 < 8000) { double[] m = murekkep(); if (m[0] > 1 && m[1] > 1) { dolu = simdi() - t0; break; } bekle(80); }
            s.yaz(Surucu.j("tur", "pdf-hizli-cevirme", "defter", p, "durunca-dolu-ms", dolu, "bellek", s.bellek()));
            de(p + "-hizli-cevirince-dolu", dolu >= 0, "ms", dolu);
            olc(p, "yakinlastirma", 5, () -> { s.kistir(w / 2, h * .5f, 100, 330, .3, .3, 0, 0, 700); bekle(700); s.kistir(w / 2, h * .5f, 330, 100, .3, .3, 0, 0, 700); bekle(700); });
            sigdir(); kalem();
            float[][] q = egri(w * .58f, h * .45f, 44, 8, 18, .6);
            olc(p, "yazma", 4, new Runnable() { int i; public void run() { yaz(5, w * .08f, h * (.39f + .05f * i++)); } });
            s.kalem(q, 520); bekle(800);
            double z = iz(q);
            bekle(5000);
            s.resim(p + "-yazili");
            s.durul(3000);
            int[] g = sayfaResmi();
            de(p + "-ustune-yazilir", z > .85, "iz", z);
            // Zorla kapat, yeniden aç: aynı sayfada aynı yazı.
            s.sh("am force-stop " + Surucu.PKT); bekle(600);
            s.baslat(true); kitaplikBekle(15000); bekle(2500);
            a = pdfAc(p); bekle(5000); panel(false); s.durul(3000);
            double f = Surucu.fark(g, sayfaResmi());
            s.resim(p + "-yeniden");
            s.yaz(Surucu.j("tur", "pdf-yeniden", "defter", p, "fark", f, "iz", iz(q), "ms", a));
            de(p + "-kapat-ac-yazi-kalir", a >= 0 && f < 2.5, "fark", f, "iz", iz(q));
            kapat(); bekle(4000);
            // Dosya hâlâ geçerli bir PDF ve sayfa sayısı aynı.
            int n = pdfSayfa(Defter.KLASOR + p + ".pdf");
            de(p + "-dosyasi-gecerli-pdf", n > 0, "sayfa", n, "bayt", Surucu.sayi(s.sh("stat -c %s " + Defter.KLASOR + p + ".pdf"), "(\\d+)"));
            s.not("bellek-sonra-" + p, s.bellek());
            de(p + "-ayakta", s.ayakta(p));
        }
    }

    /** Defterdeki öge türlerinin sayısı; dosya belleğe alınmadan, akarken sayılır (yüzlerce megabaytlık defter için). */
    private java.util.TreeMap<String, Integer> say(String ad) {
        java.util.TreeMap<String, Integer> t = new java.util.TreeMap<>();
        java.io.File f = new java.io.File(s.cikti, "gecici.efnotes");
        String yol = "/data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/gecici.efnotes";
        s.sh("su 0 cp " + Defter.KLASOR.replace("/sdcard/", "/data/media/0/") + ad + ".efnotes " + yol);
        s.sh("su 0 chmod 666 " + yol);
        t.put("bayt", (int) f.length());
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f); android.util.JsonReader j = new android.util.JsonReader(new java.io.InputStreamReader(new java.io.BufferedInputStream(z.getInputStream(z.getEntry("manifest.json")), 1 << 16), java.nio.charset.StandardCharsets.UTF_8))) {
            j.beginObject();
            while (j.hasNext()) {
                if (!j.nextName().equals("pages")) { j.skipValue(); continue; }
                j.beginArray();
                while (j.hasNext()) {
                    t.merge("sayfa", 1, Integer::sum);
                    j.beginObject();
                    while (j.hasNext()) {
                        if (!j.nextName().equals("items")) { j.skipValue(); continue; }
                        j.beginArray();
                        while (j.hasNext()) {
                            j.beginObject();
                            while (j.hasNext()) if (j.nextName().equals("kind")) t.merge(j.nextString(), 1, Integer::sum); else j.skipValue();
                            j.endObject();
                        }
                        j.endArray();
                    }
                    j.endObject();
                }
                j.endArray();
            }
            j.endObject();
        } catch (Exception e) { t.put("HATA " + e, 1); }
        f.delete();
        return t;
    }

    /** Büyük defteri açar: dokunuştan araç çubuğuna kadar geçen süre; açılmazsa -1. */
    private long acUzun(String k, long enCok) {
        Surucu.Dugum d = kapak(k);
        if (d == null) { s.not("kapak-yok", k); return -1; }
        for (int i = 0; i < 12; i++) { bekle(300); Surucu.Dugum y = kapak(k); if (y == null) break; boolean ayni = y.r.equals(d.r); d = y; if (ayni) break; }
        long t0 = simdi();
        s.dokun(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0));
        if (!defterBekle(enCok)) { s.resim("acilmadi-" + k); return -1; }
        acik = k;
        return simdi() - t0;
    }

    /** İki sayfanın da dolu göründüğü an (ms); [enCok] içinde dolmazsa -1. */
    private long dolana(double esik, long enCok) {
        long t0 = simdi();
        while (simdi() - t0 < enCok) { double[] m = murekkep(); if (m[0] > esik && m[1] > esik) return simdi() - t0; bekle(30); }
        return -1;
    }

    /**
     * Dev defterde çok yakınken yazılan her çizgi yerinde mi? Bir denemede 115 çizginin 3'ü eksik çıktı: dokunuş mu varmadı, uygulama mı
     * çizmedi, dosyaya mı geçmedi? Her turda 18 çizgi yazılır, sürücünün gönderemediği olaylar sayılır, dosya okunur; eksikse yazılan
     * yer, sonra sayfanın tamamı resimlenir. Turların yarısında uygulama yeni açılmıştır: ilk kayıt defterin tamamını yazar.
     */
    private void devYaz(String k) {
        hazirla("Kucuk0");
        ac("Kucuk0"); bekle(1500); kalem(); for (int i = 0; i < 4; i++) { yaz(4, w * .56f, h * (.39f + .05f * i)); ileri(); bekle(900); } yakin(); bekle(500); sigdir(); kapat(); bekle(1200);
        kopyala(k, k);
        int eksikTur = 0, eksik = 0, redToplam = 0, turlar = 0;
        for (int t = 0; t < 8; t++) {
            if (t % 2 == 0) {
                if (t > 0) { kapat(); bekle(6000); }
                s.baslat(true); kitaplikBekle(15000); bekle(6000);
                if (acUzun(k, 240000) < 0) { de(k + "-acilir", false, "tur", t); return; }
                bekle(3000); panel(false);
                for (int i = 0; i < 2 + t; i++) { ileri(); bekle(1500); }
            } else { sigdir(); ileri(); bekle(1500); }
            java.util.TreeMap<String, Integer> once = say(k);
            sigdir(); yakin(); bekle(1200); yakin(); bekle(1500);
            for (int i = 0; i < 3; i++) { s.kaydir(w * .7f, h * .65f, w * .35f, h * .4f, 600); bekle(300); s.kaydir(w * .35f, h * .4f, w * .7f, h * .65f, 600); bekle(500); }
            kalem();
            int red = 0; long enIndi = 0, enGitti = 0; StringBuilder yollar = new StringBuilder();
            for (int r = 0; r < 3; r++) {
                for (int i = 0; i < 6; i++) {
                    float x = w * .2f + i * 62, y = h * (.36f + .06f * r);
                    float[][] p = new float[9][];
                    for (int q = 0; q < p.length; q++) p[q] = new float[]{x + q * 6, y + (float) Math.sin(q * 1.4 + i) * 16};
                    s.kalem(p, 110);
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("indi (\\d+) gitti (\\d+) kalkti (\\d+) red (\\d+)").matcher(s.sonYol);
                    if (m.find()) { red += Integer.parseInt(m.group(4)); enIndi = Math.max(enIndi, Long.parseLong(m.group(1))); enGitti = Math.max(enGitti, Long.parseLong(m.group(3))); }
                    yollar.append(s.sonYol).append(" | ");
                    bekle(70);
                }
                bekle(300);
            }
            s.durul(3000);
            Bitmap yakinResim = s.tamResim();
            // İlk kayıt defterin tamamını yazar; sayım iki kez üst üste aynı çıkana dek beklenir.
            int son = -1, var = -2;
            for (int i = 0; i < 12 && son != var; i++) { bekle(5000); son = var; var = sayi(say(k), "stroke") - sayi(once, "stroke"); }
            turlar++;
            if (var != 18) { eksikTur++; eksik += 18 - var; s.resimYaz(k + "-yazinca-" + t, yakinResim); s.resim(k + "-sayinca-" + t); }
            redToplam += red;
            s.yaz(Surucu.j("tur", "dev-yaz", "defter", k, "sira", t, "yeniAcilmis", t % 2 == 0, "yazilan", 18, "dosyada", var, "red", red, "enIndi", enIndi, "enKalkti", enGitti, "yollar", var == 18 && red == 0 ? "" : yollar.toString()));
        }
        de(k + "-cok-yakin-yazilan-dosyada", eksik == 0, "tur", turlar, "eksikTur", eksikTur, "eksik", eksik, "gonderilemeyen", redToplam);
    }

    /** Her sayfasında bin çizgi, sticker, resim, metin ve yapışkan not olan defter: açma, çevirme, yakınlaştırma, kaydırma, yazma, silgi, kayıt. */
    private void dev(String k) {
        hazirla("Kucuk0");
        s.not("yigin-siniri", (s.sh("getprop dalvik.vm.heapgrowthlimit").trim() + " " + s.sh("getprop dalvik.vm.heapsize").trim()));
        ac("Kucuk0"); bekle(1500); kalem(); for (int i = 0; i < 4; i++) { yaz(4, w * .56f, h * (.39f + .05f * i)); ileri(); bekle(900); } yakin(); bekle(500); sigdir(); kapat(); bekle(1200);
        kopyala(k, k);
        s.baslat(true); kitaplikBekle(15000); bekle(6000);
        s.resim(k + "-kitaplik");
        java.util.TreeMap<String, Integer> once = say(k);
        s.not("defter-" + k, once.toString());
        s.not("bellek-once-" + k, s.bellek());
        List<Double> acma = new ArrayList<>(), kap = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            long a = acUzun(k, 240000);
            if (a < 0) { de(k + "-acilir", false, "deneme", i, "ayakta", s.ayakta(k)); return; }
            acma.add((double) a); bekle(3000);
            if (i == 0) s.not("bellek-acilinca-" + k, s.bellek());
            if (i < 2) { kap.add((double) kapat()); bekle(2000); }
        }
        s.yaz(Surucu.j("tur", "dev-ac", "defter", k, "acma", seri(acma), "kapama", seri(kap)));
        de(k + "-acilir", true);
        panel(false);
        // Her çevirmede yeni sayfanın görünmesi: iki sayfa da dolana kadar.
        List<Double> dolma = new ArrayList<>(); int bos = 0;
        for (int i = 0; i < 14; i++) { ileri(); long d = dolana(6, 12000); if (d < 0) { bos++; s.resim(k + "-dolmadi-" + i); } else if (i > 1) dolma.add((double) d); bekle(1200); }
        s.yaz(Surucu.j("tur", "dev-gorunme", "defter", k, "ms", seri(dolma), "dolmayan", bos));
        s.durul(3000); s.resim(k + "-sayfa");
        de(k + "-her-sayfa-gorunur", bos == 0, "dolmayan", bos);
        olc(k, "cevirme", 12, new Runnable() { int i; public void run() { if (i++ % 4 == 3) geriSayfa(); else ileri(); bekle(1500); } });
        olc(k, "hizli-cevirme", 4, () -> { for (int i = 0; i < 10; i++) { ileri(); bekle(170); } bekle(1500); });
        long d = dolana(6, 12000);
        s.not("hizli-cevirince-dolu-" + k, d); s.not("bellek-cevirince-" + k, s.bellek());
        de(k + "-hizli-cevirince-dolu", d >= 0, "ms", d);
        olc(k, "yakinlastirma", 8, () -> { s.kistir(w / 2, h * .5f, 100, 320, .3, .3, 20, 30, 800); s.kistir(w / 2, h * .5f, 320, 100, .3, .3, -20, -30, 800); bekle(800); });
        sigdir(); yakin(); bekle(1500);
        olc(k, "yakinken-tek-parmak-kaydirma", 6, () -> { s.kaydir(w * .7f, h * .65f, w * .35f, h * .4f, 700); bekle(300); s.kaydir(w * .35f, h * .4f, w * .7f, h * .65f, 700); bekle(500); });
        olc(k, "yakinken-iki-parmak-kaydirma", 6, () -> { s.kistir(w * .6f, h * .6f, 120, 120, .3, .3, -w * .25f, -h * .2f, 800); bekle(300); s.kistir(w * .35f, h * .4f, 120, 120, .3, .3, w * .25f, h * .2f, 800); bekle(500); });
        long n0 = simdi(); s.durul(6000); s.not("kaydirinca-netlesme-" + k, simdi() - n0); s.resim(k + "-yakin");
        yakin(); bekle(1200); yakin(); bekle(1500);
        olc(k, "cok-yakinken-kaydirma", 5, () -> { s.kaydir(w * .7f, h * .65f, w * .35f, h * .4f, 600); bekle(300); s.kaydir(w * .35f, h * .4f, w * .7f, h * .65f, 600); bekle(500); });
        kalem();
        olc(k, "cok-yakinken-yazma", 3, new Runnable() { int i; public void run() { yaz(6, w * .2f, h * (.36f + .06f * i++)); bekle(300); } });
        sigdir(); kalem();
        int yazilan = 18;
        olc(k, "yazma", 8, new Runnable() { int i; public void run() { yaz(6, w * .08f, h * (.36f + .045f * (i % 6))); i++; bekle(250); } }); yazilan += 48;
        olc(k, "yazma-uzun-cizgi", 3, new Runnable() { int i; public void run() { s.kalem(egri(w * .06f, h * (.4f + .06f * i++), 50, 7, 26, .5), 1800); bekle(300); } }); yazilan += 3;
        List<Double> net = new ArrayList<>();
        for (int i = 0; i < 6; i++) { net.add((double) netlesme(egri(w * .56f, h * (.37f + .045f * i), 34, 6, 16, .7), 420)); bekle(500); } yazilan += 6;
        s.yaz(Surucu.j("tur", "netlesme", "defter", k, "ms", seri(net)));
        // Yazı sürerken kayıt: aradaki 1,5 saniyede kayıt başlar, sonraki çizgi onun üstüne gelir.
        olc(k, "yazarken-kayit", 1, () -> { for (int i = 0; i < 10; i++) { yaz(4, w * .56f, h * (.38f + .03f * i)); bekle(1700); } }); yazilan += 40;
        Surucu.Dugum g = s.bul("Geri al"), y = s.bul("Yinele");
        if (g != null) olc(k, "geri-al", 5, () -> { s.dokun(g.x(), g.y()); bekle(700); });
        if (y != null) olc(k, "yinele", 5, () -> { s.dokun(y.x(), y.y()); bekle(700); });
        bekle(9000);
        java.util.TreeMap<String, Integer> yazili = say(k);
        de(k + "-yazilanlar-dosyada", sayi(yazili, "stroke") - sayi(once, "stroke") >= yazilan, "yazilan", yazilan, "dosyada", sayi(yazili, "stroke") - sayi(once, "stroke"));
        arac.sec("Silgi"); bekle(500);
        olc(k, "silme", 6, new Runnable() { int i; public void run() { float q = h * (.38f + .04f * i++); s.kalem(new float[][]{{w * .08f, q}, {w * .45f, q + 12}}, 700); bekle(600); } });
        olc(k, "silgiyle-karalama", 2, new Runnable() { int i; public void run() { s.kalem(egri(w * .56f, h * (.42f + .1f * i++), 40, 6, 40, .9), 1500); bekle(800); } });
        s.resim(k + "-silince");
        kalem(); bekle(9000);
        java.util.TreeMap<String, Integer> son = say(k);
        s.not("defter-son-" + k, son.toString());
        de(k + "-silgi-yalniz-cizgi-siler", sayi(son, "stroke") < sayi(yazili, "stroke") && sayi(son, "image") == sayi(once, "image") && sayi(son, "text") == sayi(once, "text") && sayi(son, "sayfa") == sayi(once, "sayfa"), "once", yazili.toString(), "sonra", son.toString());
        s.not("bellek-is-bitince-" + k, s.bellek());
        int[] gor = sayfaResmi();
        long kp = kapat(); bekle(4000); s.not("bellek-kapaninca-" + k, s.bellek());
        s.baslat(true); kitaplikBekle(20000); bekle(4000);
        long a = acUzun(k, 240000); bekle(5000); panel(false); s.durul(5000);
        double f = a < 0 ? 99 : Surucu.fark(gor, sayfaResmi());
        s.yaz(Surucu.j("tur", "dev-son", "defter", k, "kapama", kp, "sifirdanAcma", a, "fark", f));
        s.resim(k + "-yeniden");
        de(k + "-yeniden-acinca-ayni", a >= 0 && f < 2.5, "fark", f, "acma", a);
        de(k + "-ayakta", s.ayakta(k));
        if (a >= 0) { kapat(); bekle(3000); }
    }

    private static int sayi(java.util.TreeMap<String, Integer> t, String k) { Integer x = t.get(k); return x == null ? 0 : x; }

    /** Uygulama yeni açılmışken sorulan ilk "Sıfırla" onayı: dokunuş işliyor mu, işlemediyse ikincisi işliyor mu? */
    private void onaySifir() {
        hazirla("Kucuk0");
        Ayarlar ay = new Ayarlar(s);
        for (String ad : new String[]{"Yeni defterler", "Metin ve kod", "Dokunma ve tuşlar"}) {
            int n = 0, yutulan = 0, dugmesiz = 0, acilmayan = 0, ikinci = 0;
            List<Double> kapanma = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                s.baslat(true); kitaplikBekle(15000); bekle(1200);
                if (!ay.sayfaAc(ad)) { acilmayan++; continue; }
                bekle(500); s.durul(2000);
                s.dokunAd("Sıfırla", 1000);
                if (i % 3 != 2) { bekle(1500); s.durul(2000); }
                Surucu.Dugum on = null, vaz = s.bekle("Vazgeç", 4000);
                if (vaz == null) { acilmayan++; s.resim("onay-gelmedi-" + ad + i); continue; }
                for (Surucu.Dugum x : s.ekran()) if (x.isim().equals("Sıfırla") && Math.abs(x.y() - vaz.y()) < 40) on = x;
                if (on == null) { dugmesiz++; s.resim("onay-dugmesiz-" + ad + i); continue; }
                n++;
                long t0 = simdi();
                s.dokun(on.x(), on.y());
                boolean kapandi = false;
                while (simdi() - t0 < 5000 && !(kapandi = !s.var("Vazgeç"))) bekle(60);
                if (kapandi) { kapanma.add((double) (simdi() - t0)); continue; }
                yutulan++;
                s.resim("onay-yutuldu-" + ad + i);
                s.yaz(Surucu.j("tur", "onay-yutuldu", "sayfa", ad, "i", i, "dugme", on.r.toShortString(), "vazgec", vaz.r.toShortString()));
                s.dokunAd("Vazgeç", 1000); bekle(1500);
                if (!s.var("Vazgeç")) ikinci++;
            }
            s.yaz(Surucu.j("tur", "onay-sifir", "sayfa", ad, "deneme", n, "yutulan", yutulan, "ikincideKapanan", ikinci, "dugmesiz", dugmesiz, "acilmayan", acilmayan, "ortanca", yuzde(kapanma, .5), "enCok", yuzde(kapanma, 1)));
            de("ilk-onay-kapanir-" + ad, yutulan == 0 && n >= 10, "deneme", n, "yutulan", yutulan, "dugmesiz", dugmesiz, "acilmayan", acilmayan, "enCok", yuzde(kapanma, 1));
        }
    }

    /** Aynı onay, sayfadaki ayarlar gerçekten değiştirilmişken: pencere kapanmalı ve ayarlar dosyada ilk hâline dönmeli. */
    private void onayDegisen() {
        hazirla("Kucuk0");
        Ayarlar ay = new Ayarlar(s);
        Object[][] degisen = {
            {"new_note_name_template", "Defter YYYY-MM-DD HH-mm", "default_page_size", "Custom", "custom_page_width_mm", 200, "custom_page_height_mm", 200},
            {"markdown_input", false, "slash_commands", false, "default_code_language", "javascript"}};
        String[] sayfa = {"Yeni defterler", "Metin ve kod"};
        for (int k = 0; k < sayfa.length; k++) {
            int n = 0, acik = 0, donmeyen = 0, dugmesiz = 0, ikinci = 0, acilmayan = 0;
            for (int i = 0; i < 12; i++) {
                if (!ayarYaz(degisen[k])) { acilmayan++; continue; }
                s.baslat(true); kitaplikBekle(15000); bekle(1200);
                if (!ay.sayfaAc(sayfa[k])) { acilmayan++; continue; }
                bekle(500); s.durul(2000);
                java.util.TreeMap<String, String> once = ay.oku();
                s.dokunAd("Sıfırla", 1000); bekle(1500); s.durul(2000);
                Surucu.Dugum on = null, vaz = s.bekle("Vazgeç", 4000);
                if (vaz != null) for (Surucu.Dugum x : s.ekran()) if (x.isim().equals("Sıfırla") && Math.abs(x.y() - vaz.y()) < 40) on = x;
                if (on == null) { dugmesiz++; s.resim("dugmesiz-" + k + i); s.dok("dugmesiz-" + k + i); continue; }
                n++;
                if (i == 0) s.resim("onay-" + k);
                long t0 = simdi();
                s.dokun(on.x(), on.y());
                boolean kapandi = false;
                while (simdi() - t0 < 6000 && !(kapandi = !s.var("Vazgeç"))) bekle(60);
                long ms = simdi() - t0;
                bekle(1500);
                boolean dondu = !Ayarlar.farklar(once, ay.oku()).isEmpty();
                if (!kapandi) {
                    acik++; s.resim("acik-kaldi-" + k + i); s.dok("acik-kaldi-" + k + i);
                    s.dokun(on.x(), on.y()); bekle(2500);
                    if (!s.var("Vazgeç")) ikinci++;
                } else if (!dondu) { donmeyen++; s.resim("donmedi-" + k + i); }
                s.yaz(Surucu.j("tur", "onay-degisen", "sayfa", sayfa[k], "i", i, "kapandi", kapandi, "dondu", dondu, "ms", ms, "dugme", on.r.toShortString()));
            }
            de("degisen-ayar-sifirlanir-" + sayfa[k], acik == 0 && donmeyen == 0 && n >= 10, "deneme", n, "acikKalan", acik, "ikincideKapanan", ikinci, "donmeyen", donmeyen, "dugmesiz", dugmesiz, "acilmayan", acilmayan);
        }
    }

    /** PDF'in üstüne yazılan ve kalınan sayfa: defteri kapatıp açınca, arka planda öldürülünce, açıkken zorla durdurulunca. */
    private void pdfKal() {
        hazirla("Kucuk0");
        for (String p : new String[]{"BuyukBelge", "CokSayfa"}) s.sh("cp /data/local/tmp/veri/" + p + ".pdf " + Defter.KLASOR + p + ".pdf");
        s.baslat(true); kitaplikBekle(15000); bekle(4000);
        for (String p : new String[]{"BuyukBelge", "CokSayfa"}) {
            if (pdfAc(p) < 0) { de(p + "-acilir", false); continue; }
            bekle(3000); panel(false);
            for (int i = 0; i < 8; i++) { ileri(); bekle(1200); }
            kalem();
            String[] yol = {"kapat-ac", "arkada-oldur", "zorla-durdur"};
            for (int i = 0; i < yol.length; i++) {
                yaz(4, w * .08f, h * (.4f + .055f * i));
                bekle(5000); s.durul(3000);
                int[] g = sayfaResmi();
                s.resim(p + "-" + yol[i] + "-once");
                if (i == 0) { kapat(); bekle(5000); }
                else {
                    if (i == 1) { s.sh("input keyevent 3"); bekle(2500); s.sh("am kill " + Surucu.PKT); bekle(500); }
                    s.sh("am force-stop " + Surucu.PKT); bekle(600);
                    acik = null; s.baslat(true); kitaplikBekle(15000); bekle(2500);
                }
                long a = pdfAc(p); bekle(4000); panel(false); s.durul(3000);
                double f = Surucu.fark(g, sayfaResmi());
                s.resim(p + "-" + yol[i] + "-sonra");
                de(p + "-" + yol[i] + "-ayni-sayfa-ayni-yazi", a >= 0 && f < 2.5, "fark", f, "acilmaMs", a);
                kalem();
            }
            kapat(); bekle(5000);
        }
    }

    private boolean yaziyor(String parca) { return s.bul(d -> d.yazi.contains(parca) || d.ad.contains(parca)) != null; }

    /** Ayar sayfasında aşağı çekerek [ad]ı arar. */
    private boolean kaydirBul(String ad) {
        for (int i = 0; i < 8 && !s.var(ad); i++) { s.kaydirTut(w * .5f, h * .7f, w * .5f, h * .4f, 350); s.durul(1500); }
        return s.var(ad);
    }

    /** Defterlerin yeri ve silinme uyarısı, Gizlilik, Lisanslar. */
    private void yeniAyar() {
        s.sh("pm clear " + Surucu.PKT);
        s.sh("cmd locale set-app-locales " + Surucu.PKT + " --user 0 --locales tr-TR");
        s.baslat(true);
        s.bekle("Uygulama depolamasını kullan", 15000); s.durul(2000);
        s.resim("ilk-ekran");
        de("ilk-ekran-silinme-uyarisi", yaziyor("kaldırılınca silinir"));
        hazirla("Kucuk0");
        Ayarlar ay = new Ayarlar(s);
        de("kutuphane-ve-dosyalar-acilir", ay.sayfaAc("Kütüphane ve dosyalar"));
        s.resim("defterlerin-yeri");
        de("defterlerin-yeri", s.var("Defterlerin yeri") && yaziyor("Uygulama depolaması") && yaziyor("önce Google Drive'ı bağla"));
        kitapligaDon();
        de("cihaz-acilir", ay.sayfaAc("Cihaz"));
        de("hakkinda-satirlari", kaydirBul("Lisanslar") && s.var("Gizlilik"));
        s.resim("cihaz-hakkinda");
        s.dokunAd("Gizlilik", 3000); bekle(700); s.durul(2000);
        s.resim("gizlilik");
        de("gizlilik-acilir", yaziyor("hesap, reklam ve izleme yok") && yaziyor("Efnotes Notları"));
        s.geri(); bekle(700); s.durul(2000);
        de("gizlilikten-cihaza-doner", kaydirBul("Lisanslar"));
        s.dokunAd("Lisanslar", 3000); bekle(700); s.durul(2000);
        s.resim("lisanslar");
        de("lisanslar-acilir", s.var("Bouncy Castle") && s.var("AndroidSVG"));
        de("pdfium-bulunur", kaydirBul("PDFium"));
        s.kareSifirla();
        s.dokunAd("PDFium", 3000); bekle(1200); s.durul(2000);
        s.resim("lisans-pdfium");
        de("lisans-metni-okunur", yaziyor("Redistribution and use") || yaziyor("Copyright"));
        for (int i = 0; i < 12; i++) s.kaydir(w * .5f, h * .8f, w * .5f, h * .25f, 160);
        s.durul(2500);
        s.yaz(Surucu.j("tur", "lisans-kaydirma", "deger", s.kareOku().json()));
        s.resim("lisans-pdfium-asagi");
        s.geri(); bekle(700); s.durul(2000);
        de("lisanstan-listeye-doner", kaydirBul("PDFium"));
        s.geri(); bekle(700); s.durul(2000);
        de("listeden-cihaza-doner", kaydirBul("Gizlilik"));
        kitapligaDon();
    }

    /** Android'in kendi yedeği: neler giriyor, silinip geri yüklenince defter ve ayarlar geliyor mu? Yalnız emülatörün yerel yedeği. */
    private void androidYedek() {
        hazirla("Kucuk0", "Kucuk1");
        ac("Kucuk1"); bekle(2000); panel(false); ileri(); bekle(1500); kalem();
        yaz(3, w * .56f, h * .4f);
        kapat(); bekle(4000);
        Defter once = Defter.oku(s, "Kucuk1");
        String eski = s.sh("su 0 cat " + Ayarlar.DOSYA);
        s.not("yedek-ac", s.sh("bmgr enable true") + s.sh("bmgr transport com.android.localtransport/.LocalTransport"));
        String r = s.sh("bmgr backupnow " + Surucu.PKT);
        s.not("yedek", r);
        String yol = s.sh("su 0 find /data/data/com.android.localtransport /data/user_de/0/com.android.localtransport -name " + Surucu.PKT).trim().split("\n")[0];
        String icerik = yol.isEmpty() ? "" : s.sh("su 0 tar -tf " + yol);
        s.dosya("yedek-icerik.txt", (yol + "\n" + icerik).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        de("yedek-alinir", r.contains("Success") && !icerik.isEmpty(), "sonuc", r);
        de("yedekte-defter-ve-ayar-var", icerik.contains("Kucuk1.efnotes") && icerik.contains("/config/"));
        List<String> fazla = new ArrayList<>();
        for (String x : new String[]{"note_thumbs", "note_covers", "savejournal", "savetmp", "f/session", "tab-sessions", "tabs.json", "pdfsrc", "noteimg"}) if (icerik.contains(x)) fazla.add(x);
        de("yedekte-gecici-dosya-yok", !icerik.isEmpty() && fazla.isEmpty(), "fazla", fazla.toString());
        s.sh("am force-stop " + Surucu.PKT); s.sh("pm clear " + Surucu.PKT); bekle(1500);
        String g = s.sh("bmgr restore 1 " + Surucu.PKT); s.not("geri-yukle", g); bekle(4000);
        Defter sonra = Defter.oku(s, "Kucuk1");
        String yeni = s.sh("su 0 cat " + Ayarlar.DOSYA);
        de("geri-yuklenen-defter-ayni", sonra.hata == null && sonra.oge() == once.oge() && once.oge() > 0, "once", once.oge(), "sonra", sonra.toString());
        de("geri-yuklenen-ayar-ayni", !eski.isEmpty() && eski.equals(yeni));
        s.sh("cmd locale set-app-locales " + Surucu.PKT + " --user 0 --locales tr-TR");
        s.baslat(true);
        de("geri-yukleme-sonrasi-acilir", kitaplikBekle(20000)); bekle(2000);
        s.resim("geri-yukleme-sonrasi");
        de("defter-kutuphanede", s.var("Kucuk1"));
        ac("Kucuk1"); bekle(3000); s.resim("geri-yukleme-defter");
        kapat();
    }

    /** Dolu diskte kapatılan defter, uygulama yaşarken yeniden açılınca yazılanı gösteriyor mu; yer açılınca kurtuluyor mu? */
    private void doluKapat() {
        hazirla("Kucuk0", "Kucuk1");
        ac("Kucuk1"); bekle(2000); panel(false); ileri(); bekle(1500); kalem();
        yaz(3, w * .56f, h * .4f);
        Defter saglam = dosya("Kucuk1", 4000);
        doldur(0);
        s.durul(2000); int[] once = sayfaResmi();
        yaz(4, w * .56f, h * .5f); bekle(4000); s.durul(2000);
        int[] g = sayfaResmi(); Bitmap r1 = s.tamResim();
        // Sınır, bu dört çizginin kendi izidir: çizgiler yoksa fark onların izi kadar olur.
        double iz = Surucu.fark(once, g);
        kapat(); String m = mesaj(KAYIT_HATASI, 3000);
        long a = ac("Kucuk1"); bekle(3000); panel(false); s.durul(2500);
        double f = Surucu.fark(g, sayfaResmi()); Bitmap r2 = s.tamResim();
        kapat(); bekle(1500);
        ac("Kucuk0"); bekle(2500); kapat(); bekle(1500);
        ac("Kucuk1"); bekle(3000); s.durul(2500);
        double f2 = Surucu.fark(g, sayfaResmi()); Bitmap r3 = s.tamResim();
        bosalt(); bekle(3000);
        Defter bekleyince = Defter.oku(s, "Kucuk1");
        kapat(); bekle(4000);
        Defter kapaninca = Defter.oku(s, "Kucuk1");
        if (r1 != null) s.resimYaz("dolu2-yazinca", r1);
        if (r2 != null) s.resimYaz("dolu2-yeniden", r2);
        if (r3 != null) s.resimYaz("dolu2-baska-defterden-sonra", r3);
        s.yaz(Surucu.j("tur", "dolu2", "mesaj", String.valueOf(m), "iz", iz, "yenidenFark", f, "baskaDefterdenSonraFark", f2, "yerAcilinca", bekleyince.oge() - saglam.oge(), "kapaninca", kapaninca.oge() - saglam.oge()));
        de("dolu-kapat-yeniden-ac-yazi-duruyor", a >= 0 && f < 1.5 && f < iz * .4, "fark", f, "iz", iz);
        de("dolu-baska-defter-acilsa-da-duruyor", f2 < 1.5 && f2 < iz * .4, "fark", f2, "iz", iz);
        de("yer-acilip-kapaninca-kaydolur", kapaninca.hata == null && kapaninca.oge() - saglam.oge() == 4, "yeni", kapaninca.oge() - saglam.oge(), "mesaj", String.valueOf(m));
    }

    /** Bozuk, boş, parolalı PDF ve bozuk defter dosyaları: uygulama çökmez, dosyaya dokunmaz, nedenini söyler. */
    private void bozuk() {
        hazirla("Kucuk0");
        String[] dosya = {"Kesik.pdf", "Bos.pdf", "Yalanci.pdf", "Parolali.pdf", "BosDefter.efnotes", "KesikDefter.efnotes", "YalanciDefter.efnotes", "BozukIcerik.efnotes", "YeniSurum.efnotes", "EksikResim.efnotes"};
        for (String d : dosya) s.sh("cp /data/local/tmp/veri/bozuk/" + d + " " + Defter.KLASOR + d);
        s.baslat(true); de("bozuklarla-acilir", kitaplikBekle(20000)); bekle(5000);
        s.resim("bozuk-kitaplik"); s.dok("bozuk-kitaplik");
        for (String d : dosya) {
            String ad = d.replaceAll("\\.\\w+$", ""), iz0 = s.sh("md5sum " + Defter.KLASOR + d).split("\\s+")[0];
            Surucu.Dugum k = kapak(ad);
            if (k == null) { s.not("rafta-yok", d); s.resim("yok-" + ad); continue; }
            bekle(500);
            s.dokun(k.x(), k.y() - (k.r.height() < 120 ? 150 : 0));
            String m = mesaj(".*(açılamadı|belgesi değil|parola|okunamadı|açamıyor|açılamıyor|eklenemedi).*", 7000);
            bekle(1500);
            boolean ic = defterde();
            s.resim("bozuk-" + ad); 
            de(d + "-ayakta", s.ayakta(d));
            if (d.equals("EksikResim.efnotes")) de(d + "-kalani-acilir", ic, "mesaj", String.valueOf(m));
            else de(d + "-acar-ya-da-nedenini-soyler", m != null || ic, "mesaj", String.valueOf(m), "defterAcildi", ic);
            kitapligaDon(); bekle(2500);
            String iz1 = s.sh("md5sum " + Defter.KLASOR + d).split("\\s+")[0];
            if (!d.equals("EksikResim.efnotes")) de(d + "-dosyaya-dokunulmaz", iz0.equals(iz1));
        }
        // Dışarıdan gelen bozuk ve parolalı PDF ("birlikte aç").
        for (String d : new String[]{"Kesik.pdf", "Parolali.pdf"}) {
            s.sh("su 0 mkdir -p /data/media/0/Download"); s.sh("su 0 cp /data/local/tmp/veri/bozuk/" + d + " /data/media/0/Download/Dis" + d); s.sh("su 0 chown media_rw:media_rw /data/media/0/Download/Dis" + d);
            s.sh("content call --uri content://media --method scan_volume --arg external_primary"); bekle(2500);
            String no = s.sh("content query --uri content://media/external/file --projection _id --where _display_name='Dis" + d + "'");
            long id = Surucu.sayi(no, "_id=(\\d+)");
            s.sh("am start -a android.intent.action.VIEW -t application/pdf -d content://media/external/file/" + id + " --grant-read-uri-permission -n " + Surucu.PKT + "/com.xnotes.EditorActivity");
            String m = mesaj(".*(açılamadı|parola|okunamadı|açamıyor|eklenemedi|kaydedilemedi).*", 9000);
            s.resim("disaridan-" + d); s.dok("disaridan-" + d);
            de("disaridan-" + d + "-ayakta", s.ayakta("disaridan"), "mesaj", String.valueOf(m), "id", id);
            kitapligaDon(); bekle(1000);
        }
        de("sonunda-saglam-defter-acilir", ac("Kucuk0") >= 0);
        kapat();
    }

    // ---- 3 ve 10: uzun kullanım ----

    /** Aynı süreçte aralıksız kullanım: beş dakikada bir aynı ölçü; kare işi ve bellek zamanla büyüyor mu. */
    private void saat(int dakika) {
        hazirla("Kucuk2", "Yogun", "Fosfor");
        String ilk = null;
        long bas = simdi(), sonOlcu = -1000000;
        int n = 0, tur = 0, cizgi = 0;
        String[] hep = {"Kucuk2", "Yogun", "Fosfor"};
        while (simdi() - bas < dakika * 60000L) {
            String k = hep[tur++ % 3];
            if (ac(k) < 0) { kitapligaDon(); continue; }
            if (ilk == null) ilk = s.surec();
            bekle(1200); panel(false); kalem();
            Defter once = Defter.oku(s, k);
            int yeni = 0;
            // Dört yaprak ileri, sonraki gelişte dört yaprak geri: defter uzamasın, sayfalar giderek dolsun.
            for (int i = 0; i < 4; i++) {
                if ((tur - 1) / 3 % 2 == 0) ileri(); else geriSayfa();
                bekle(900);
                yaz(6, w * .56f, h * (.39f + .05f * i)); yeni += 6;
                if (i % 2 == 0) { yakin(); bekle(500); yaz(2, w * .6f, h * .5f); yeni += 2; sigdir(); }
                if (i == 2) { s.dokunAd("Geri al", 800); bekle(200); s.dokunAd("Yinele", 800); bekle(200); }
            }
            cizgi += yeni;
            if (simdi() - sonOlcu > 300000) {
                sonOlcu = simdi();
                String no = String.format(Locale.ROOT, "%02d", n++);
                olc(k + "@" + no, "cevirme", 4, new Runnable() { int i; public void run() { if (i++ % 2 == 0) geriSayfa(); else ileri(); bekle(1100); } });
                olc(k + "@" + no, "yazma", 3, () -> yaz(5, w * .08f, h * .5f));
                yeni += 15;
                s.yaz(Surucu.j("tur", "saat", "dakika", (simdi() - bas) / 60000, "defter", k, "cizgi", cizgi, "bellek", s.bellek()));
            }
            Defter son = dosya(k, 3500);
            de("tur-" + tur + "-" + k, son.hata == null && son.oge() - once.oge() == yeni, "beklenen", yeni, "dosyada", son.oge() - once.oge(), "hata", son.hata);
            kapat(); bekle(900);
        }
        de("ayni-surec", s.surec().equals(ilk), "ilk", ilk, "son", s.surec());
        s.yaz(Surucu.j("tur", "saat-son", "dakika", (simdi() - bas) / 60000, "tur-sayisi", tur, "cizgi", cizgi, "bellek", s.bellek()));
    }

    /** On defter, otuzar sayfa: karışık kullanım (diskle doğrulanır), sonra üç defter dışa aktarılıp geri alınır, uygulama yeniden başlatılır. */
    private void onDefter(int adim) {
        String[] ad = new String[10];
        for (int i = 0; i < 10; i++) ad[i] = "On" + i;
        hazirla(ad);
        s.sh("cp /data/local/tmp/veri/CokSayfa.pdf " + Defter.KLASOR + "CokSayfa.pdf");
        s.baslat(true); kitaplikBekle(15000); bekle(2500);
        long bas = simdi();
        Karisik k = new Karisik(s);
        k.KITAP = ad;
        k.rastgeleHazir(77, adim);
        kitapligaDon(); bekle(2500);
        s.not("karisik-sure-sn", (simdi() - bas) / 1000);
        List<Defter> once = new ArrayList<>();
        for (String x : ad) once.add(Defter.oku(s, x));
        for (int i = 0; i < 3; i++) {
            String yol = aygitaKaydet(ad[i], "Efnotes dosyası", ".efnotes", 60000);
            if (!yol.isEmpty()) s.sh("cp " + yol + " " + Defter.KLASOR + "Geri" + i + ".efnotes");
            Defter d = Defter.oku(s, "Geri" + i);
            de("disa-aktar-geri-al-" + i, d.hata == null && d.farkliSayfa(once.get(i)) == 0, "yol", yol, "farkli", d.farkliSayfa(once.get(i)));
        }
        s.baslat(true); kitaplikBekle(15000); bekle(2000);
        int bozuk = 0;
        for (int i = 0; i < 10; i++) { boolean a = ac(ad[i]) >= 0; bekle(1200); ileri(); bekle(800); kapat(); bekle(1500); Defter d = Defter.oku(s, ad[i]); if (!a || d.hata != null || d.farkliSayfa(once.get(i)) != 0) { bozuk++; s.not("degisen-" + ad[i], once.get(i) + " → " + d); } }
        de("yeniden-baslatinca-on-defter-ayni", bozuk == 0, "bozuk", bozuk);
        de("uyusmazlik-yok", k.uyusmaz == 0, "uyusmaz", k.uyusmaz);
        boolean a = pdfAc("CokSayfa") >= 0; bekle(2500); ileri(); bekle(1500); de("pdf-acilir", a); kapat();
    }

    /** Android'in kendi rastgele dokunma aracı: anlam aramaz, yalnız çökme ve donma. */
    private void maymun(int tohum) {
        hazirla("Kucuk0", "Kucuk1", "Yogun");
        for (int i = 0; i < 6; i++) {
            if (i % 2 == 0) { kitapligaDon(); ac("Kucuk" + i / 2 % 2); bekle(1200); }
            String c = s.sh("monkey -p " + Surucu.PKT + " -s " + (tohum * 100 + i) + " --throttle 90 --pct-syskeys 0 --pct-appswitch 2 --pct-anyevent 0 --pct-majornav 4 --pct-nav 0 --pct-trackball 0 --pct-motion 28 --pct-pinchzoom 10 --pct-touch 56 -v 4000");
            boolean iyi = !c.contains("CRASH") && !c.contains("NOT RESPONDING");
            if (!iyi) s.dosya("maymun-" + i + ".txt", c.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            de("4000-olay-" + i, iyi, "son", c.length() > 300 ? c.substring(c.length() - 300).replace('\n', ' ') : c);
            s.resim("maymun-" + i);
            s.sh("cmd statusbar collapse"); s.sh("settings put system user_rotation 0"); s.sh("input keyevent 224"); s.sh("wm dismiss-keyguard");
            s.baslat(true); de("maymun-sonrasi-acilir-" + i, kitaplikBekle(20000) || !s.surec().isEmpty()); bekle(1000);
        }
        for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.trim().endsWith(".efnotes") && !x.contains(" ")) { Defter d = Defter.oku(s, x.trim()); de("dosya-saglam-" + x.trim(), d.hata == null, "dosya", d.toString()); }
    }
}
