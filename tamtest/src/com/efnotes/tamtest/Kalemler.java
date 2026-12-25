package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Tükenmez, kurşun ve keçelinin izi: kalem ekrandayken görünen ile kalkınca sayfada kalan aynı mı, yazarken kareler ne tutuyor;
 * kurşunun silgisi, kementi, yakınlaştırması, kaydedilip açılması ve tuvali; yanındaki kesik çizginin boşlukları ve kendi ayarı.
 */
final class Kalemler extends Ortak {
    private static final String K = "Kucuk0", B = "kalemler", KURSUN = "Kurşun kalem", KESIK = "Kesik çizgi";
    /** Sürücünün adı, raporda adı, dosyada adı. Çubukta "Tükenmez kalem" ve "Keçeli kalem" yazar. */
    private static final String[][] KALEM = {{"Kalem", "tukenmez", "pen"}, {KURSUN, "kursun", "pencil"}, {KESIK, "kesik", "dashed"}, {"Sivrilen", "keceli", "taper"}};
    private final Ek ek;
    private final Araclar arac;
    private final Temel t;

    Kalemler(Surucu s) { super(s); ek = new Ek(s); arac = new Araclar(s); t = new Temel(s); t.defter = K; }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    private void bolum(String ad, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "hata", android.util.Log.getStackTraceString(e)); s.resim("hata-" + ad); }
        de(ad + "-ayakta", s.ayakta(ad));
    }

    void kos(String bolum) {
        hazirla(K, "Kucuk1");
        if (bolum.equals("hepsi") || bolum.contains("iz")) bolum("iz", this::iz);
        if (bolum.equals("hepsi") || bolum.contains("kursun")) bolum("kursun", this::kursun);
        if (bolum.equals("hepsi") || bolum.contains("tuval")) bolum("tuval", this::tuval);
        if (bolum.equals("hepsi") || bolum.contains("yukselt")) bolum("yukselt", this::yukselt);
        if (bolum.contains("sure")) bolum("sure", this::sure);
        s.not("bellek", s.bellek());
    }

    private void defterAc() { if (defterde() && K.equals(acik)) return; kitapligaDon(); ac(K); bekle(1800); panel(false); }

    // ---- ekrandaki mürekkep ----

    /**
     * El yazısına benzeyen dalga: 6 pikselde bir nokta, basınç yolun ortasında en çok. Kalem sonunda basılı bekletilecekse 44 nokta ve
     * 14 ile 22 arası boy: uygulamanın şekil tanıyıcısı bunu çizgi bırakır; kısası köşeli çizgiye, alçağı düz ya da kıvrık çizgiye döner.
     */
    private static float[][] dalga(float x, float y, int n, float adim, float boy) {
        float[][] p = new float[n][];
        for (int i = 0; i < n; i++) p[i] = new float[]{x + i * adim, y + (float) Math.sin(i * .7) * boy};
        return p;
    }

    private static final class Alan { int x, y, en, boy; }

    /** Yolun geçtiği yerin ekran pikseli olarak kutusu. */
    private Alan alan(float[][] n, float pay) {
        float x0 = 1e9f, y0 = 1e9f, x1 = 0, y1 = 0;
        for (float[] p : n) { x0 = Math.min(x0, p[0]); x1 = Math.max(x1, p[0]); y0 = Math.min(y0, p[1]); y1 = Math.max(y1, p[1]); }
        Alan a = new Alan();
        a.x = Math.max(0, Math.round((x0 - pay) * s.kat)); a.y = Math.max(0, Math.round((y0 - pay) * s.kat));
        a.en = Math.round((x1 - x0 + 2 * pay) * s.kat); a.boy = Math.round((y1 - y0 + 2 * pay) * s.kat);
        return a;
    }

    private static int[] oku(Bitmap b, Alan a) { int[] p = new int[a.en * a.boy]; b.getPixels(p, 0, a.en, a.x, a.y, a.en, a.boy); return p; }

    private static int isik(int c) { return (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10; }

    private void sakla(String ad, int[] p, Alan a, int kat) {
        Bitmap b = Bitmap.createBitmap(p, a.en, a.boy, Bitmap.Config.ARGB_8888), c = Bitmap.createScaledBitmap(b, a.en * kat, a.boy * kat, false);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        c.compress(Bitmap.CompressFormat.PNG, 100, o);
        s.dosya(ad + ".png", o.toByteArray());
    }

    /** Boş kâğıda göre koyulaşma: toplam, mürekkepli piksel, en koyusu. */
    private static long[] murekkep(int[] bos, int[] dolu) {
        long t = 0, n = 0, en = 0;
        for (int i = 0; i < bos.length; i++) { int d = isik(bos[i]) - isik(dolu[i]); if (d < 6) continue; t += d; n++; en = Math.max(en, d); }
        return new long[]{t, n, en};
    }

    /** Aynı yerde 40'tan çok ayrılan piksellerin mürekkepli piksele oranı, yüzde. */
    private static double ayrilan(int[] a, int[] b, long n) { int k = 0; for (int i = 0; i < a.length; i++) if (Math.abs(isik(a[i]) - isik(b[i])) > 40) k++; return n == 0 ? 100 : Math.round(k * 1000.0 / n) / 10.0; }

    /**
     * Yolları art arda çizer; sonuncusunda kalem kalkmadan ekranı alır, kalkınca sayfada kalanla karşılaştırır.
     * Son noktalarda ucun toparlanması olağandır, toplam mürekkep aynı kalmalıdır.
     */
    private long[] canliSon(String ad, float[][][] yollar, long ms) {
        float[][] hep = java.util.Arrays.stream(yollar).flatMap(java.util.Arrays::stream).toArray(float[][]::new);
        Alan a = alan(hep, 14);
        Bitmap b0 = s.tamResim(); int[] bos = oku(b0, a); b0.recycle();
        int[][] c = new int[2][];
        int[] kez = {0};
        for (int i = 0; i < yollar.length; i++) {
            if (i == yollar.length - 1) s.kalkmadan = () -> {
                // Yavaş çizen emülatörde ekran geriden gelir: iki resim aynı olana kadar beklenir, kaçıncıda olduğu yazılır.
                bekle(450);
                for (; kez[0] < 8; kez[0]++) { Bitmap b = s.tamResim(); int[] p = oku(b, a); b.recycle(); boolean ayni = c[0] != null && java.util.Arrays.equals(p, c[0]); if (c[1] == null) c[1] = p; c[0] = p; if (ayni) break; bekle(300); }
            };
            s.kalem(yollar[i], ms);
        }
        bekle(1600);
        Bitmap b1 = s.tamResim(); int[] son = oku(b1, a), canli = c[0]; b1.recycle();
        long[] mc = murekkep(bos, canli), ms1 = murekkep(bos, son);
        double oran = ms1[0] == 0 ? 0 : Math.round(mc[0] * 1000.0 / ms1[0]) / 1000.0;
        sakla(ad + "-yazarken", canli, a, 3); sakla(ad + "-sayfada", son, a, 3);
        de(ad + "-yazarken-gorunur", mc[1] > 0 && oran > .9 && oran < 1.1, "oran", oran, "ayrilan", ayrilan(canli, son, ms1[1]), "ilkResimde", ms1[0] == 0 ? 0 : Math.round(murekkep(bos, c[1])[0] * 1000.0 / ms1[0]) / 1000.0, "bekleme", kez[0], "yazarken", java.util.Arrays.toString(mc), "sayfada", java.util.Arrays.toString(ms1), "yol", s.sonYol);
        return ms1;
    }

    // ---- üç kalemin izi ----

    private void iz() {
        defterAc(); ileri(); bekle(1800);
        for (boolean yakin : new boolean[]{false, true}) {
            sigdir(); if (yakin) yakin(); bekle(1200);
            String ek = yakin ? "-yakin" : "";
            for (int i = 0; i < KALEM.length; i++) {
                if (arac.sec(KALEM[i][0]) == null) { de("cubukta-" + KALEM[i][1], false); continue; }
                bekle(500);
                float y = h * (.39f + .085f * i), x = yakin ? w * .28f : w * .55f;
                canliSon(KALEM[i][1] + ek, new float[][][]{dalga(x, y, 44, 6, 22)}, 900);
                // Birbirini kesen, ara verilmeden çizilen üç çizgi: hazırdaki çizgi, sonraki başlarken kaybolmaz ve kararmaz.
                canliSon(KALEM[i][1] + ek + "-ust-uste", new float[][][]{{{x + 10, y + 50}, {x + 110, y + 90}}, {{x + 110, y + 50}, {x + 10, y + 90}}, dalga(x, y + 70, 44, 6, 18)}, 420);
            }
            s.resim("izler" + ek);
        }
        sigdir(); bekle(1000);
        // Dosyada hangi kalem olarak durduğu.
        bekle(2600);
        List<JSONObject> l = cizgiler();
        for (String[] k : KALEM) { int n = 0; for (JSONObject o : l) if (k[2].equals(o.optString("tool"))) n++; de("dosyada-" + k[1], n >= 8, "cizgi", n); }
        sure();
    }

    private void sure() {
        defterAc(); ileri(); bekle(1500);
        for (String[] k : KALEM) {
            sigdir(); bekle(900); arac.sec(k[0]); bekle(700);
            for (int i = 0; i < 5; i++) { int j = i; t.olc("yazma-" + k[1], i, () -> { yaz(6, w * .56f, h * (.39f + .03f * j)); bekle(300); }); }
            for (int i = 0; i < 3; i++) { int j = i; t.olc("uzun-" + k[1], i, () -> { s.kalem(sarmal(w * .74f, h * (.57f + .06f * j), 60, 8), 2600); bekle(500); }); }
            t.olc("araliksiz-" + k[1], 0, () -> { for (int q = 0; q < 6; q++) yaz(6, w * .1f, h * (.39f + .05f * q)); bekle(1500); });
            for (int i = 0; i < 3; i++) t.olc("yakinlastirma-" + k[1], i, () -> { s.kistir(w / 2, h * .5f, 90, 330, .3, .3, 20, 30, 1000); s.kistir(w / 2, h * .5f, 330, 90, .3, .3, -20, -30, 1000); bekle(900); });
            sigdir(); yakin(); bekle(900);
            for (int i = 0; i < 4; i++) { int j = i; t.olc("yakinken-" + k[1], i, () -> { yaz(6, w * .3f, h * (.3f + .07f * j)); bekle(300); }); }
            for (int i = 0; i < 4; i++) { int j = i % 2 == 0 ? 1 : -1; t.olc("kaydirma-" + k[1], i, () -> { s.kaydir(w * (.5f + .3f * j), h * (.5f + .25f * j), w * (.5f - .3f * j), h * (.5f - .25f * j), 900); bekle(900); }); }
            sigdir(); bekle(900); s.resim("sure-" + k[1]);
            for (int i = 0; i < 4; i++) { int j = i; t.olc("cevirme-" + k[1], i, () -> { if (j % 2 == 0) ileri(); else geriSayfa(); bekle(1500); }); }
            ileri(); bekle(1500);
        }
    }

    private static float[][] sarmal(float x, float y, float r, int tur) {
        float[][] p = new float[tur * 16][];
        for (int i = 0; i < p.length; i++) { double a = i * Math.PI / 8; float k = r * (.25f + .75f * i / p.length); p[i] = new float[]{x + (float) Math.cos(a) * k, y + (float) Math.sin(a) * k * .7f}; }
        return p;
    }

    /** Defterdeki bütün çizgiler, çizildikleri sırayla. */
    private List<JSONObject> cizgiler() {
        List<JSONObject> l = new ArrayList<>();
        JSONArray p = ek.sayfalar(K);
        for (int i = 0; i < p.length(); i++) {
            JSONArray it = p.optJSONObject(i).optJSONArray("items");
            for (int j = 0; it != null && j < it.length(); j++) if ("stroke".equals(it.optJSONObject(j).optString("kind", "stroke"))) l.add(it.optJSONObject(j));
        }
        return l;
    }

    /** Dosyada olup [once]de olmayan çizgiler, çizildikleri sırayla: sonraki sayfalarda duran eski yazılar karışmaz. */
    private List<JSONObject> yeniler(List<JSONObject> once) {
        java.util.Map<String, Integer> eski = new java.util.HashMap<>();
        for (JSONObject o : once) eski.merge(o.toString(), 1, Integer::sum);
        List<JSONObject> l = new ArrayList<>();
        for (JSONObject o : cizgiler()) if (eski.merge(o.toString(), -1, Integer::sum) < 0) l.add(o);
        return l;
    }

    private int kac(String kalem) { int n = 0; for (JSONObject o : cizgiler()) if (kalem.equals(o.optString("tool"))) n++; return n; }

    // ---- kurşunun kendi işleri ----

    private void menuKapat() { for (int i = 0; i < 5 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(500); } }

    /** Kalemin menüsü, ayarları açık: menü renklerle gelir, gerisi "Ayarlar" düğmesinin arkasındadır. */
    private void menu(String ad) {
        menuKapat(); arac.sec(ad); Surucu.Dugum d = s.cubukta(ad); if (d != null) s.dokun(d.x(), d.y()); bekle(900);
        if (satir("Kalınlık") == null) { Surucu.Dugum a = satir("Ayarlar"); if (a != null) { s.dokun(a.x(), a.y()); bekle(700); } }
    }

    /** Açık menüdeki satır; çubuktaki aynı adlı düğme değil. */
    private Surucu.Dugum satir(String ad) { return s.bul(d -> d.r.top > 125 && (d.yazi.equals(ad) || d.ad.equals(ad))); }

    /** Yolun geçtiği şeritte mürekkepliden boşa, boştan mürekkepliye kaç geçiş var. */
    private int gecis(int[] bos, int[] dolu, Alan a) {
        int n = 0; boolean once = false;
        for (int i = 0; i < a.en; i++) { boolean m = false; for (int j = 0; j < a.boy; j++) if (isik(bos[j * a.en + i]) - isik(dolu[j * a.en + i]) > 60) m = true; if (m != once) n++; once = m; }
        return n;
    }

    /** Boşlukları sayılsın diye neredeyse düz; basılı beklenirse uygulama bunu düz çizgi şekline çevirir, onun için beklenmeden çizilir. */
    private static float[][] hafif(float x, float y) { return dalga(x, y, 48, 6, 5); }

    private void kursun() {
        defterAc(); sigdir(); ileri(); bekle(1800);
        menu(KURSUN); s.dok("kursun-menusu");
        de("kursun-menusu", satir("Basınç") != null && satir("Kesik çizgi") == null && satir("Boşluk") == null);
        menuKapat(); arac.sec(KURSUN); bekle(500);
        float x = w * .56f, y = h * .41f;
        bekle(2600);
        int kursunOnce = kac("pencil"), kesikOnce = kac("dashed");
        List<JSONObject> once = cizgiler();
        canliSon("kursun-tek", new float[][][]{dalga(x, y, 44, 6, 22)}, 700);

        // Kesik çizgi kendi kalemi: boşluklu, menüsünde çizgi ve boşluk, dosyada eskisi gibi.
        menu(KESIK); s.dok("kesik-menusu");
        de("kesik-menusu", satir("Boşluk") != null && satir("Çizgi") != null && satir("Basınç") == null);
        // Rengi yalnız kendisinin: kurşun etkilenmez.
        s.dokunAd("Mor", 1500); bekle(500); s.resim("kesik-mor"); menuKapat(); arac.sec(KESIK); bekle(500);
        float[][] kes = hafif(x, y + 60);
        Alan ka = alan(kes, 10);
        Bitmap b0 = s.tamResim(); int[] bos = oku(b0, ka); b0.recycle();
        s.kalem(kes, 700); bekle(1600);
        Bitmap b1 = s.tamResim(); int[] dolu = oku(b1, ka); b1.recycle();
        int gecis = gecis(bos, dolu, ka);
        bekle(2600);
        List<JSONObject> l = yeniler(once);
        JSONObject son = l.isEmpty() ? new JSONObject() : l.get(l.size() - 1), onceki = l.size() < 2 ? new JSONObject() : l.get(l.size() - 2);
        de("kesik-cizgi-bosluklu", gecis >= 12, "gecis", gecis);
        de("dosyada-ayrilir", l.size() == 2 && "dashed".equals(son.optString("tool")) && ayar(son).has("dash_length") && "pencil".equals(onceki.optString("tool")) && !ayar(onceki).has("dash_length"), "yeni", l.size(), "son", kisa(son), "onceki", kisa(onceki));
        canliSon("kesik-tek", new float[][][]{dalga(x, y + 220, 44, 6, 22)}, 700);
        // Renk: kurşun boya gibi.
        menu(KURSUN); s.dokunAd("Mavi", 1500); bekle(500); menuKapat(); arac.sec(KURSUN); bekle(400);
        canliSon("mavi-kursun", new float[][][]{dalga(x, y + 130, 44, 6, 22)}, 900);
        s.resim("kursun-kesik-mavi");

        // Yakınlaşınca ve kapatıp açınca.
        s.kistir(w * .7f, y + 60, 90, 330, .3, .3, 0, 0, 700); bekle(1500); s.resim("kursun-cok-yakin");
        Bitmap by = s.tamResim(); Alan ya = new Alan(); ya.x = by.getWidth() / 3; ya.y = by.getHeight() / 4; ya.en = Math.min(500, by.getWidth() - ya.x); ya.boy = 400; sakla("kursun-cok-yakin", oku(by, ya), ya, 2); by.recycle();
        sigdir(); bekle(1200);
        Alan hep = alan(new float[][]{{x - 10, y - 30}, {x + 290, y + 170}}, 0);
        Bitmap b2 = s.tamResim(); int[] on = oku(b2, hep); b2.recycle();
        int sayi = cizgiler().size();

        // Silgi: dokunduğu yeri keser, kalan yine kurşun; geri alınca aynen gelir.
        menu("Silgi"); s.dokunAd("Dokunduğum yer", 1500); bekle(500); menuKapat(); arac.sec("Silgi"); bekle(400);
        s.kalem(new float[][]{{x + 140, y - 40}, {x + 140, y + 40}}, 500); bekle(2800);
        List<JSONObject> si = cizgiler();
        s.resim("kursun-silindi");
        Bitmap b3 = s.tamResim(); sakla("kursun-silindi", oku(b3, hep), hep, 3); b3.recycle();
        s.dokunAd("Geri al", 1500); bekle(1200);
        Bitmap b4 = s.tamResim(); int[] geri = oku(b4, hep); b4.recycle();
        de("silgi-keser-geri-al-getirir", cizgiler().size() == sayi && !si.isEmpty() && ayrilan(on, geri, hep.en * 4L) < 1, "once", sayi, "silince", si.size(), "ayrilan", ayrilan(on, geri, hep.en * 4L));

        // Kement: seçilir, taşınır.
        arac.sec("Kement"); bekle(500);
        s.kalem(new float[][]{{x - 20, y - 30}, {x + 300, y - 30}, {x + 300, y + 30}, {x - 20, y + 30}, {x - 20, y - 26}}, 1100); bekle(1200);
        s.resim("kursun-secili");
        s.kaydir(x + 140, y, x + 140, y + 220, 800); bekle(900); s.resim("kursun-tasindi");
        s.dokun(w * .2f, h * .85f); bekle(900);
        s.dokunAd("Geri al", 1500); bekle(2600);
        Bitmap b5 = s.tamResim(); int[] g2 = oku(b5, hep); b5.recycle();
        de("kement-tasi-geri-al", ayrilan(on, g2, hep.en * 4L) < 1, "ayrilan", ayrilan(on, g2, hep.en * 4L));

        kapat(); bekle(1500); ac(K); bekle(1800); panel(false); bekle(800);
        s.resim("yeniden-acildi");
        List<JSONObject> l2 = cizgiler();
        int k1 = 0, k2 = 0; for (JSONObject o : l2) { if ("pencil".equals(o.optString("tool"))) k1++; if ("dashed".equals(o.optString("tool"))) k2++; }
        de("kapatip-acinca", l2.size() == sayi && k1 == kursunOnce + 2 && k2 == kesikOnce + 2, "cizgi", l2.size(), "once", sayi, "kursun", kursunOnce + " → " + k1, "kesik", kesikOnce + " → " + k2);
        // Uygulama baştan başlayınca ayar durur.
        s.baslat(true); acik = null; kitaplikBekle(15000); bekle(1200); defterAc();
        menu(KURSUN); de("ayar-durur-kursun", satir("Boşluk") == null && satir("Basınç") != null); s.dok("kursun-ayar-durur");
        menu(KESIK); de("ayar-durur-kesik", satir("Boşluk") != null && satir("Basınç") == null); s.dok("kesik-ayar-durur"); menuKapat();
        // Keçelinin menüsü: sona doğru incelme kapalı gelir, açılınca ucu ayarlanır.
        menu("Sivrilen"); s.dok("keceli-menusu");
        Surucu.Dugum in = satir("Sona doğru incelsin");
        boolean kapali = satir("Uç genişliği yüzdesi") == null;
        if (in != null) { s.dokun(in.x(), in.y()); bekle(700); }
        s.dok("keceli-incelir");
        menuKapat(); arac.sec("Sivrilen"); bekle(400); ileri(); bekle(1600);
        canliSon("keceli-incelen", new float[][][]{dalga(x, y, 44, 6, 22)}, 900);
        menu("Sivrilen"); in = satir("Sona doğru incelsin"); if (in != null) { s.dokun(in.x(), in.y()); bekle(600); } menuKapat();
        de("keceli-menusu", in != null && kapali);
    }

    private static String kisa(JSONObject o) { StringBuilder b = new StringBuilder(); for (java.util.Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); String v = String.valueOf(o.opt(k)); b.append(k).append('=').append(v.length() > 24 ? "…" : v).append(' '); } return b.toString(); }

    private static JSONObject ayar(JSONObject cizgi) { JSONObject o = cizgi.optJSONObject("config"); return o == null ? new JSONObject() : o; }

    // ---- önceki sürümden gelen ayar ----

    /** Önceki sürümün ayar dosyası: kurşun yok, yerini tutan kesik çizgi kırmızı ve kalın, keçeli sona doğru ince, elde kesik çizgi. */
    private boolean eskiAyar() {
        s.sh("am force-stop " + Surucu.PKT); acik = null; bekle(400);
        try {
            JSONObject o = new JSONObject(s.sh("su 0 cat " + Ayarlar.DOSYA)), t = o.getJSONObject("tools");
            t.remove("pencil");
            for (java.util.Iterator<String> i = t.keys(); i.hasNext(); ) t.getJSONObject(i.next()).remove("pen_set");
            t.getJSONObject("dashed").put("base_width", 6.0).put("color_override", new JSONArray("[200,30,40,255]"));
            t.getJSONObject("taper").put("base_width", 4.0).put("pressure_min_factor", .45).put("taper_enabled", true);
            for (String k : new String[]{"toolbar_layout", "canvas_toolbar_layout"}) {
                JSONArray b = o.getJSONObject(k).getJSONArray("sections");
                for (int i = 0; i < b.length(); i++) for (int j = b.getJSONArray(i).length() - 1; j >= 0; j--) if ("pencil".equals(b.getJSONArray(i).getJSONObject(j).optString("id"))) b.getJSONArray(i).remove(j);
            }
            o.put("efnotes_layout", 2).put("last_tool", "dashed");
            s.dosya("ayar-eski.json", o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            s.sh("su 0 cp /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/ayar-eski.json " + Ayarlar.DOSYA);
            return new JSONObject(s.sh("su 0 cat " + Ayarlar.DOSYA)).getInt("efnotes_layout") == 2;
        } catch (Exception e) { s.not("eski-ayar-yazilamadi", e.toString()); return false; }
    }

    private void yukselt() {
        de("eski-ayar-yazildi", eskiAyar());
        s.baslat(true); kitaplikBekle(15000); bekle(1200); defterAc(); sigdir(); ileri(); bekle(1800);
        s.dok("yukseltilmis-cubuk");
        List<String> sira = new ArrayList<>();
        for (Surucu.Dugum d : s.ekran()) if (d.r.top < 125 && Surucu.KALEMLER.contains(d.ad)) sira.add(d.ad);
        int k = sira.indexOf(KURSUN), c = sira.indexOf(KESIK);
        de("cubukta-yan-yana", k == 1 && c == 2, "sira", sira.toString());
        float x = w * .56f, y = h * .42f;
        List<JSONObject> once = cizgiler();
        // Elde kalan kalem kurşundur, eski rengi ve kalınlığıyla; kesik çizgi de aynı ayarla yanında durur.
        s.kalem(hafif(x, y), 700); bekle(600);
        arac.sec(KESIK); bekle(400); s.kalem(hafif(x, y + 70), 700); bekle(600);
        arac.sec("Sivrilen"); bekle(400); s.kalem(hafif(x, y + 140), 700); bekle(2800);
        s.resim("yukseltilmis-izler");
        List<JSONObject> l = yeniler(once); int n = l.size();
        JSONObject a = n < 3 ? new JSONObject() : l.get(n - 3), b = n < 3 ? new JSONObject() : l.get(n - 2), e = n < 3 ? new JSONObject() : l.get(n - 1);
        de("elde-kursun", "pencil".equals(a.optString("tool")) && ayar(a).optDouble("base_width") == 6.0 && String.valueOf(ayar(a).opt("rgba")).startsWith("[200,30,40") && ayar(a).optBoolean("pressure_enabled"), "cizgi", ayar(a).toString());
        de("kesik-eskisi-gibi", "dashed".equals(b.optString("tool")) && ayar(b).optDouble("base_width") == 6.0 && !ayar(b).optBoolean("pressure_enabled") && ayar(b).has("dash_gap"), "cizgi", ayar(b).toString());
        de("keceli-duz", "taper".equals(e.optString("tool")) && ayar(e).optDouble("base_width") == 5.0 && !ayar(e).optBoolean("taper_enabled"), "cizgi", ayar(e).toString());
    }

    // ---- tuval ----

    private void tuval() {
        if (new Tasarim(s).tuvalAc() == null) { de("tuval-acilir", false); return; }
        bekle(1500);
        for (int i = 0; i < KALEM.length; i++) {
            if (arac.sec(KALEM[i][0]) == null) { de("tuvalde-" + KALEM[i][1], false); continue; }
            bekle(500);
            float y = h * (.2f + .1f * i), x = w * .3f;
            canliSon("tuval-" + KALEM[i][1], new float[][][]{dalga(x, y, 44, 6, 22)}, 900);
            canliSon("tuval-" + KALEM[i][1] + "-ust-uste", new float[][][]{{{x + 10, y + 50}, {x + 110, y + 90}}, {{x + 110, y + 50}, {x + 10, y + 90}}, dalga(x, y + 70, 44, 6, 18)}, 420);
        }
        s.resim("tuval-izler");
        t.defter = "tuval";
        for (int i = 0; i < KALEM.length; i++) {
            String[] k = KALEM[i]; float yy = h * (.61f + .045f * i);
            arac.sec(k[0]); bekle(600);
            for (int j = 0; j < 4; j++) { int q = j; t.olc("tuval-yazma-" + k[1], j, () -> { yaz(6, w * .1f + q * 60, yy); bekle(300); }); }
            t.olc("tuval-uzun-" + k[1], 0, () -> { s.kalem(sarmal(w * (.14f + .22f * i(k)), h * .86f, 60, 8), 2600); bekle(500); });
        }
        for (int i = 0; i < 4; i++) t.olc("tuval-yakinlastirma", i, () -> { s.kistir(w / 2, h * .4f, 90, 330, .3, .3, 20, 30, 1000); s.kistir(w / 2, h * .4f, 330, 90, .3, .3, -20, -30, 1000); bekle(900); });
        s.kistir(w * .4f, h * .4f, 90, 330, .3, .3, 0, 0, 700); bekle(1500); s.resim("tuval-yakin");
        s.kistir(w * .5f, h * .5f, 330, 60, .3, .3, 0, 0, 700); s.kistir(w * .5f, h * .5f, 330, 60, .3, .3, 0, 0, 700); bekle(1500); s.resim("tuval-uzak");
        t.defter = K;
    }

    private static int i(String[] k) { for (int i = 0; i < KALEM.length; i++) if (KALEM[i] == k) return i; return 0; }
}
