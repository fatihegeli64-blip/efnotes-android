package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Metin penceresi ve sayfaya konan yazı: yaz, tip, renk, boyut, Ekle; sonra sticker gibi taşı, büyüt, döndür, düzenle, geri al. */
final class Yazi extends Ortak {
    private static final String K = "Kucuk0", B = "yazi", SOZ = "Güzel bir gün";
    private final Ek ek;
    private final Temel t;

    Yazi(Surucu s) { super(s); ek = new Ek(s); t = new Temel(s); t.defter = K; }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    /** Dosyadaki yazı sayısı [n] olana dek bekler, en çok altı saniye; son okuduğunu verir. */
    private int sayiOlana(int n) {
        int k = -1;
        for (int i = 0; i < 12 && k != n; i++) { bekle(500); k = kutular().size(); }
        return k;
    }

    /** Defterdeki yazı kutuları. */
    private List<JSONObject> kutular() {
        bekle(2600);
        List<JSONObject> l = new ArrayList<>();
        JSONArray p = ek.sayfalar(K);
        for (int i = 0; i < p.length(); i++) {
            JSONArray it = p.optJSONObject(i).optJSONArray("items");
            for (int j = 0; it != null && j < it.length(); j++) if ("text".equals(it.optJSONObject(j).optString("kind"))) l.add(it.optJSONObject(j));
        }
        return l;
    }

    private JSONObject son() { List<JSONObject> l = kutular(); return l.isEmpty() ? null : l.get(l.size() - 1); }

    private static double x(JSONObject o) { return o == null ? Double.NaN : o.optJSONArray("pos").optDouble(0); }
    private static double y(JSONObject o) { return o == null ? Double.NaN : o.optJSONArray("pos").optDouble(1); }
    private static double boy(JSONObject o) { return o == null ? Double.NaN : o.optDouble("point_size"); }
    private static double aci(JSONObject o) { return o == null ? Double.NaN : o.optDouble("angle", 0); }
    private static String yaz(JSONObject o) { return o == null ? "-" : String.format(java.util.Locale.US, "x%.1f y%.1f b%.1f a%.3f g%.1f %s \"%s\"", x(o), y(o), boy(o), aci(o), o.optDouble("width"), o.optString("font_face"), o.optString("text")); }
    private static boolean ayni(JSONObject a, JSONObject b) { return a != null && b != null && yaz(a).equals(yaz(b)); }
    private static double fark(double a, double b) { double d = (a - b) % (2 * Math.PI); return d > Math.PI ? d - 2 * Math.PI : d < -Math.PI ? d + 2 * Math.PI : d; }

    /** Yeşil yazının ekrandaki çerçevesi; yoksa null. */
    private Rect yesil() {
        Bitmap b = s.tamResim();
        if (b == null) return null;
        int en = b.getWidth(), boy = b.getHeight(), x0 = en, x1 = -1, y0 = boy, y1 = -1;
        int[] p = new int[en];
        for (int y = Math.round(boy * .08f); y < boy; y++) {
            b.getPixels(p, 0, en, 0, y, en, 1);
            for (int x = 0; x < en; x++) if (Math.abs(Color.red(p[x]) - 46) < 34 && Math.abs(Color.green(p[x]) - 158) < 26 && Math.abs(Color.blue(p[x]) - 91) < 30) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
        }
        b.recycle();
        float k = w / en;
        return x1 < 0 ? null : new Rect(Math.round(x0 * k), Math.round(y0 * k), Math.round(x1 * k), Math.round(y1 * k));
    }

    private Rect durgun() {
        Rect a = yesil();
        for (int i = 0; i < 12; i++) { bekle(350); Rect b = yesil(); if (b == null ? a == null : b.equals(a)) return b; a = b; }
        return a;
    }

    private Surucu.Dugum alan() { return s.bekle(l -> { for (Surucu.Dugum d : l) if (d.yazilir) return d; return null; }, 2500); }

    /** Penceredeki Ekle; çubukta da aynı adlı bir düğme var. */
    private Surucu.Dugum ekleDugmesi() { return s.bul(d -> d.r.top > 125 && Surucu.uyar(d, "Ekle")); }

    private boolean pencere() { return s.var("El yazısı") && alan() != null; }

    private boolean pencereAc() {
        for (int i = 0; i < 3; i++) {
            Surucu.Dugum d = s.cubukta("Metin");
            if (d == null) return false;
            s.dokun(d.x(), d.y()); bekle(900);
            if (pencere()) return true;
        }
        return false;
    }

    private void defterAc() { if (defterde() && K.equals(acik)) return; kitapligaDon(); ac(K); bekle(1500); panel(false); }

    /** Pencereden bir yazı koyar: el yazısı, yeşil. */
    boolean koy(String soz) {
        if (!pencereAc()) return false;
        s.dokunAd("El yazısı", 1500); bekle(250);
        s.dokunAd("Yeşil", 1500); bekle(250);
        Surucu.Dugum d = alan();
        if (d == null || !s.yaziGir(d, soz)) return false;
        bekle(500);
        Surucu.Dugum e = ekleDugmesi();
        if (e == null || !e.acik) return false;
        s.dokun(e.x(), e.y());
        return true;
    }

    /** "Ekle"ye basıldıktan kaç ms sonra dosyaya yazıldığı, on iki kez: kayıt satırının kendi saatinden, dosya okunmadan. */
    void kayitHizi() {
        hazirla(K);
        defterAc();
        new Araclar(s).sec("Kalem");
        List<Double> hepsi = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            if (!koy("Deneme" + i)) { s.not("konamadi", i); s.geri(); bekle(900); if (!defterde()) defterAc(); continue; }
            double bas = System.currentTimeMillis();
            bekle(6500);
            double son = -1; String satir = "";
            for (String l : s.sh("logcat -d -v epoch -t 400 -s xnotes.save:I").split("\n")) {
                if (!l.contains(" save ") && !l.contains(": save")) continue;
                double z;
                try { z = Double.parseDouble(l.trim().split("\\s+")[0]) * 1000; } catch (NumberFormatException e) { continue; }
                if (z > bas && son < 0) { son = z - bas; satir = l.trim(); }
            }
            s.yaz(Surucu.j("tur", "metinkayit", "i", i, "ms", Math.round(son), "satir", satir));
            if (son >= 0) hepsi.add(son);
            new Araclar(s).sec("Kalem"); bekle(500);
        }
        java.util.Collections.sort(hepsi);
        s.not("ortanca", hepsi.isEmpty() ? -1 : Math.round(hepsi.get(hepsi.size() / 2)));
        int n = kutular().size();
        de("hepsi-dosyada", n == hepsi.size() && n > 0, "dosyada", n, "konan", hepsi.size());
        de("ayakta", s.ayakta("metinkayit"));
    }

    private Surucu.Dugum dugme(String ad) { return s.bul(d -> d.r.top > 60 && Surucu.uyar(d, ad)); }

    /** Geri'nin ilki klavyeyi, ikincisi pencereyi kapatır. */
    private void pencereKapat() { for (int i = 0; i < 3 && pencere(); i++) { s.geri(); bekle(700); } }

    /** Eski yazma düzeninin alttaki çubuğu ekranda değil. */
    private boolean cubukYok() { return !s.var("Üstü çizili") && !s.var("Numaralı liste"); }

    private static String ne(JSONObject o) { return o == null ? "-" : o.optString("text"); }

    /** Metin elde, penceresi kapalı: boş sayfada hiçbir şey açılmaz; yazıya ilk dokunuş seçer, ikincisi pencereyi açar. */
    private void metinElde() {
        new Araclar(s).sec("Kalem");
        // Önceki büyük yazı ortada durur ve üstüne gelirdi: ekranda tek yeşil yazı kalsın.
        Rect eski = durgun();
        if (eski != null) { s.uzunBas(eski.centerX(), eski.centerY()); bekle(900); s.dokunAd("Sil", 1500); bekle(900); }
        if (!koy("Deneme yaz")) { de("deneme-yazisi-konur", false); return; }
        bekle(1800);
        s.dokun(w * .85f, h * .9f); bekle(900);
        Rect r = durgun(); JSONObject k = son();
        de("deneme-yazisi-konur", r != null && ne(k).equals("Deneme yaz"), "ekranda", String.valueOf(r), "dosyada", yaz(k));
        if (r == null || !pencereAc()) { de("metin-alinir", false); return; }
        s.geri(); bekle(800);
        if (!defterde()) { defterAc(); de("geri-defterden-cikarmaz", false); return; }
        Defter o = dosya(K, 2600);
        float bx = w * .8f, by = h * .62f;
        for (int arac : new int[]{Surucu.PARMAK, Surucu.KALEM}) {
            s.basKaldir(bx, by, 50, arac); bekle(1300);
            s.dok("bos-sayfa-" + (arac == Surucu.KALEM ? "kalem" : "parmak"));
            de("bos-sayfada-bir-sey-acilmaz-" + (arac == Surucu.KALEM ? "kalem" : "parmak"), !pencere() && cubukYok() && defterde());
        }
        Defter d = dosya(K, 2600);
        de("bos-sayfada-dosya-degismez", d.bayt == o.bayt, "once", o.toString(), "sonra", d.toString());
        s.basKaldir(r.centerX(), r.centerY(), 50, Surucu.PARMAK); bekle(1300);
        s.dok("yaziya-ilk-dokunus");
        de("ilk-dokunus-secer", s.var("Metni düzenle") && !pencere() && cubukYok());
        s.basKaldir(r.centerX(), r.centerY(), 50, Surucu.PARMAK); bekle(1500);
        s.dok("yaziya-ikinci-dokunus");
        Surucu.Dugum a = alan();
        de("ikinci-dokunus-pencereyi-acar", pencere() && cubukYok() && a != null && a.yazi.equals("Deneme yaz"), "alan", String.valueOf(a));
        if (a == null) return;
        s.sh("input text Abc"); bekle(900);
        // Çubukta da bu adda bir kalem var.
        Surucu.Dugum tip = s.bul(n -> n.r.top > 125 && Surucu.uyar(n, "Kaligrafi")); if (tip != null) s.dokun(tip.x(), tip.y()); bekle(500);
        s.resim("ikinci-dokunus-duzeltildi");
        // Dışarı dokunup kapatmak da düzeltmeyi tutar.
        pencereKapat();
        if (!defterde()) defterAc();
        JSONObject k1 = son();
        de("kapaninca-duzeltme-kalir", ne(k1).equals("Deneme yazAbc") && !k1.optString("font_face").equals(k.optString("font_face")) && Math.abs(boy(k1) - boy(k)) < 1e-6, "once", yaz(k), "sonra", yaz(k1));
        s.resim("duzeltme-sayfada");
        s.dokunAd("Geri al", 1500); JSONObject g = son();
        de("duzeltme-tek-adimda-geri", ayni(g, k), "beklenen", yaz(k), "bulunan", yaz(g));
        s.dokunAd("Yinele", 1500); JSONObject y = son();
        de("duzeltme-yinelenir", ayni(y, k1), "beklenen", yaz(k1), "bulunan", yaz(y));
        new Araclar(s).sec("Kalem");
    }

    /** Çubuk katlıyken, yani Metin düğmesi yokken, düzeltme penceresi sayfanın üstünde açılır. */
    private void katliyken() {
        s.dokun(w * .85f, h * .9f); bekle(700);
        Rect r = durgun();
        if (r == null) { s.not("katliyken", "yazi bulunamadi"); return; }
        Surucu.Dugum g = s.cubukta("Araç çubuğunu katla");
        if (g == null) { s.not("katliyken", "katlama dugmesi yok"); return; }
        s.dokun(g.x(), g.y());
        bekle(900);
        r = durgun();
        s.uzunBas(r.centerX(), r.centerY()); bekle(900);
        boolean var = s.dokunAd("Metni düzenle", 1500); bekle(1500);
        s.dok("katliyken-duzelt");
        Surucu.Dugum a = alan();
        de("katliyken-de-pencere", var && pencere() && cubukYok() && a != null, "alan", String.valueOf(a));
        pencereKapat();
        s.dokunAd("Araç çubuğunu göster", 2000); bekle(900);
    }

    private static final String[] SIRA = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};

    /** Ekran klavyesinin tuşlarına parmakla basar: 1200 × 1920, 270 dpi tabletteki Gboard'un yerleri. */
    private void tuslar(String soz, long ara) {
        for (char c : soz.toCharArray()) {
            for (int r = 0; r < 3; r++) {
                int i = SIRA[r].indexOf(c);
                if (i < 0) continue;
                float x = r == 0 ? 64 + 105.2f * i : r == 1 ? 116 + 102.7f * i : 170 + 109.2f * i, y = r == 0 ? 1429 : r == 1 ? 1545 : 1658;
                s.basKaldir(x, y, 30, Surucu.PARMAK);
            }
            bekle(ara);
        }
    }

    private String alanda() { Surucu.Dugum d = alan(); return d == null ? "-" : d.yazi; }

    /** Yazılan her harf geliyor mu: kablolu klavye gibi verilen tuşlarla ve ekran klavyesine basarak; bir de çubuktaki Ara'da. */
    void tusDenemesi() {
        hazirla(K, "Kucuk1");
        defterAc();
        String uzun = "merhabagunaydin";
        for (int i = 0; i < 3; i++) {
            new Araclar(s).sec("Kalem");
            if (!pencereAc()) { de("pencere-acilir-" + i, false); return; }
            s.yaziGir(alan(), i == 0 ? "x" : "deneme"); bekle(900);
            kablolu("metin-" + i);
            String o, a;
            Surucu.Dugum d = alan(); if (d != null) { s.dokun(d.r.right - 30, d.r.bottom - 20); bekle(1200); }
            o = alanda();
            long ara = new long[]{160, 90, 40}[i];
            tuslar(uzun, ara); bekle(1500);
            a = alanda();
            if (i == 0) s.resim("ekran-klavyesi");
            s.yaz(Surucu.j("tur", "tus", "yer", "metin", "yol", "ekran-" + ara, "once", o, "sonra", a, "tam", a.equals(o + uzun)));
            pencereKapat(); if (!defterde()) defterAc();
        }
        // Sayfadaki yazıyı düzeltirken.
        if (koy("gun")) {
            bekle(1500);
            for (int i = 0; i < 3; i++) {
                if (!s.dokunAd("Metni düzenle", 2000)) { s.not("duzelt-dugmesi-yok", i); break; }
                bekle(1800);
                if (!pencere()) { s.not("duzelt-penceresiz", i); break; }
                String o = alanda(), a;
                if (i == 0) { kablolu("duzelt"); o = alanda(); }
                long ara = new long[]{160, 90, 40}[i];
                tuslar(uzun, ara); bekle(1500);
                a = alanda();
                s.yaz(Surucu.j("tur", "tus", "yer", "duzelt", "yol", "ekran-" + ara, "once", o, "sonra", a, "tam", a.equals(o + uzun)));
                de("duzeltirken-her-harf-gelir-" + ara, a.equals(o + uzun), "once", o, "sonra", a);
                Surucu.Dugum b = dugme("Bitti"); if (b != null) s.dokun(b.x(), b.y()); bekle(1500);
                String k = ne(son());
                de("duzeltilen-sayfada-" + ara, k.equals(a), "pencerede", a, "sayfada", k);
            }
        }
        s.dokun(w * .85f, h * .9f); bekle(700);
        new Araclar(s).sec("Kalem");
        s.cubukta("Ara");
        if (s.dokunAd("Ara", 2000)) {
            bekle(1800);
            Surucu.Dugum d = alan(); if (d != null) { s.dokun(d.x(), d.y()); bekle(1500); }
            String o = alanda();
            kablolu("ara");
            o = alanda(); tuslar(uzun, 90); bekle(1500);
            s.yaz(Surucu.j("tur", "tus", "yer", "ara", "yol", "ekran-90", "once", o, "sonra", alanda()));
            s.resim("ara");
        }
        renkKodu();
        de("ayakta", s.ayakta("yazitus"));
    }

    /** Harfleri tek tek verir: tek komutla verilenler aynı basılma anını taşır, yavaş cihazda on saniyeyi geçen kalanını sistem bayat sayıp atar. */
    private void kabloluYaz(String harfler) {
        for (char c : harfler.toCharArray()) s.sh("input text " + c);
        bekle(1500);
    }

    /** Kablolu klavyenin harfleri alanındır: hepsi bir aracın da kısayolu, boşluk sayfa çevirir, silme tuşu seçileni siler. */
    private void kablolu(String yer) {
        String harfler = "Abcdefpehvlst", o = alanda();
        int once = kutular().size();
        kabloluYaz(harfler);
        String a = alanda();
        de("kablolu-her-harf-" + yer, a.equals(o + harfler), "once", o, "sonra", a);
        s.sh("input keyevent 67"); bekle(900);
        String b = alanda();
        de("kablolu-silme-" + yer, b.equals(a.substring(0, a.length() - 1)), "once", a, "sonra", b);
        s.sh("input keyevent 62"); bekle(900);
        String c = alanda();
        de("kablolu-bosluk-" + yer, c.equals(b + " "), "once", b, "sonra", c);
        s.sh("input keyevent 67"); bekle(900);
        bekle(1500);
        de("kablolu-sayfaya-dokunmaz-" + yer, kutular().size() == once, "once", once, "sonra", kutular().size());
    }

    /** Klavye uygulaması yeni başlamışken ilk yazılan: aynı şey Ara'da da oluyorsa pencereden değil klavyedendir. Her koşu taze cihazda tek deneme. */
    void ilkTus(String yer) {
        hazirla(K, "Kucuk1");
        defterAc();
        new Araclar(s).sec("Kalem");
        if (yer.equals("renk")) { renkKodu(); return; }
        if (yer.equals("ara")) {
            s.cubukta("Ara");
            if (!s.dokunAd("Ara", 2000)) { de("ara-acilir", false); return; }
            bekle(900);
        } else if (!pencereAc()) { de("pencere-acilir", false); return; }
        s.yaziGir(alan(), "x"); bekle(900);
        for (int i = 0; i < 4; i++) {
            String o = alanda();
            kabloluYaz("Abcdefpehvlst");
            String a = alanda();
            de("ilk-tuslar-" + yer + "-" + i, a.equals(o + "Abcdefpehvlst"), "once", o, "sonra", a);
        }
    }

    /** Renk kodunun harfleri de (c ve e kalemlerin kısayolu). */
    private void renkKodu() {
        if (!defterde()) defterAc();
        new Araclar(s).sec("Kalem");
        if (!pencereAc() || !s.dokunAd("Özel renk seç", 2000)) { de("renk-kodu-acilir", false); return; }
        bekle(1200);
        Surucu.Dugum d = s.bul(x -> x.yazi.matches("[0-9A-F]{6}"));
        if (d == null) { de("renk-kodu-alani", false); s.dok("renk-kodu"); return; }
        s.dokun(d.x(), d.y()); bekle(1500);
        s.sh("input keyevent 123"); for (int i = 0; i < 6; i++) s.sh("input keyevent 67");
        bekle(900);
        kabloluYaz("c0e4b3");
        Surucu.Dugum e = s.bul(x -> x.yazi.matches("[0-9A-F]{1,6}") && x.sinif.contains("EditText") && x.r.left <= d.r.left + 40);
        s.resim("renk-kodu");
        int klavye = Integer.MAX_VALUE; for (Surucu.Dugum x : s.ekran()) if (x.klavye && x.r.height() > 0) klavye = Math.min(klavye, x.r.top);
        de("renk-kodu-klavyenin-ustunde", e != null && e.r.bottom <= klavye, "alan", e == null ? "-" : String.valueOf(e.r), "klavye", klavye);
        de("kablolu-renk-kodu", e != null && e.yazi.equals("C0E4B3"), "once", d.yazi, "sonra", e == null ? "-" : e.yazi);
    }

    void kos() {
        hazirla(K, "Kucuk1");
        defterAc();
        new Araclar(s).sec("Kalem");
        // Yazı tipleri arka planda okunana kadar beklenmeden, ilk açılışın kendisi de ölçülür.
        for (int i = 0; i < 6; i++) {
            Surucu.Dugum d = s.cubukta("Metin");
            if (d == null) { de("cubukta", false); return; }
            t.olc("metin-penceresi", i, () -> { s.dokun(d.x(), d.y()); bekle(1500); });
            if (i == 0) { s.dok("metin-penceresi"); de("dokununca-pencere-acilir", pencere()); }
            s.geri(); bekle(700);
            if (!defterde()) { defterAc(); }
            new Araclar(s).sec("Kalem");
        }
        int once = kutular().size();
        if (!pencereAc()) { de("pencere-acilir", false); return; }
        // Düğmenin kendisi: üstündeki yazı ayrı bir düğümdür ve kapalı olduğunu söylemez. Boşken basmak da bir şey yapmamalı.
        Surucu.Dugum ekle = ekleDugmesi();
        if (ekle != null) { s.dokun(ekle.x(), ekle.y()); bekle(700); }
        de("bosken-ekle-kapali", ekle != null && pencere(), "dugum", String.valueOf(ekle));
        de("dokuz-tip", s.var("Düz") && s.var("El yazısı") && s.var("Kaligrafi") && s.var("Defter") && s.var("İnce başlık") && s.var("Retro") && s.var("Zarif") && s.var("Yuvarlak") && s.var("Daktilo") && s.var("Tüm yazı tipleri"));
        s.dokunAd("El yazısı", 1500); bekle(300);
        s.dokunAd("Yeşil", 1500); bekle(300);
        s.yaziGir(alan(), SOZ); bekle(500);
        s.dok("yazildi");
        s.geri(); bekle(700);
        if (!defterde()) defterAc();
        pencereAc();
        Surucu.Dugum a = alan();
        de("kapatinca-yazi-durur", a != null && a.yazi.equals(SOZ), "alan", String.valueOf(a));
        Surucu.Dugum e = ekleDugmesi();
        if (e == null) { de("ekle-dugmesi", false); return; }
        t.olc("metin-ekle", 0, () -> { s.dokun(e.x(), e.y()); bekle(1800); });
        Rect m = durgun();
        s.dok("eklendi");
        List<JSONObject> l = kutular();
        JSONObject k = l.isEmpty() ? null : l.get(l.size() - 1);
        de("sayfaya-eklenir", l.size() == once + 1 && m != null && k.optString("text").equals(SOZ) && k.optString("font_face").equals("Caveat"), "dosyada", yaz(k), "ekranda", String.valueOf(m));
        // Yazı ekranda da penceredeki boyda, 28 dp gelir: harflerin boyu, sayfa ne kadar uzaktan görünürse görünsün.
        de("gorunen-boyda", m != null && m.height() > 33 && m.height() < 66, "ekranda", String.valueOf(m), "nokta", boy(k));
        de("ortaya-gelir", m != null && Math.abs(m.centerX() - w / 2) < w * .3 && Math.abs(m.centerY() - h / 2) < h * .15, "ekranda", String.valueOf(m));
        de("sticker-menusu-cikar", s.var("Sil") && s.var("Kopyala") && s.var("Kilitle") && s.var("Metni düzenle"));
        if (k == null || m == null) return;

        // Tek parmakla taşıma: sayfa durur, yazı gider.
        s.kaydir(m.centerX(), m.centerY(), m.centerX() - 60, m.centerY() + 170, 500); bekle(700);
        JSONObject k1 = son(); Rect m1 = durgun();
        de("tek-parmakla-tasinir", k1 != null && m1 != null && Math.abs(m1.centerX() - m.centerX() + 60) < 30 && Math.abs(m1.centerY() - m.centerY() - 170) < 30 && boy(k1) == boy(k) && y(k1) > y(k) + 40, "once", yaz(k), "sonra", yaz(k1), "ekran", m + " → " + m1);
        if (m1 == null) return;
        de("tasiyinca-menu-durur", s.var("Kilitle"));

        // İki parmakla büyütme.
        s.kistir(m1.centerX(), m1.centerY(), 60, 120, 0, 0, 0, 0, 500); bekle(700);
        JSONObject k2 = son(); Rect m2 = durgun();
        de("iki-parmakla-buyur", k2 != null && m2 != null && boy(k2) > boy(k) * 1.6 && boy(k2) < boy(k) * 2.4 && m2.width() > m1.width() * 1.5, "once", yaz(k1), "sonra", yaz(k2), "ekran", m1 + " → " + m2);
        s.resim("yazi-buyudu");
        if (k2 == null || m2 == null) return;

        // Döndürme: çeyrek tur, sonra tam tur (sticker'daki pay ile).
        double pay = 24.0 / (220 * s.kat) + Math.toRadians(8);
        s.kistir(m2.centerX(), m2.centerY(), 110, 110, 0, Math.PI / 2, 0, 0, 700); bekle(700);
        JSONObject k3 = son(); Rect m3 = durgun();
        de("ceyrek-tur-doner", k3 != null && m3 != null && Math.abs(fark(aci(k3) - aci(k2), Math.PI / 2 - pay)) < .12 && Math.abs(boy(k3) - boy(k2)) < boy(k2) * .1 && m3.height() > m3.width(), "once", yaz(k2), "sonra", yaz(k3), "ekran", m2 + " → " + m3);
        s.dok("yazi-dondu");
        if (k3 == null || m3 == null) return;
        s.kistir(m3.centerX(), m3.centerY(), 110, 110, 0, Math.PI * 2, 0, 0, 1600); bekle(700);
        JSONObject k4 = son(); Rect m4 = durgun();
        de("tam-tur-doner", k4 != null && m4 != null && Math.abs(fark(aci(k4) - aci(k3), -pay)) < .12, "once", yaz(k3), "sonra", yaz(k4));
        if (k4 == null || m4 == null) return;

        // Eğikken tek parmakla taşıma ve geri al / yinele.
        s.kaydir(m4.centerX(), m4.centerY(), m4.centerX() + 40, m4.centerY() - 120, 500); bekle(700);
        JSONObject k5 = son(); Rect m5 = durgun();
        de("egikken-tasinir", k5 != null && m5 != null && Math.abs(m5.centerY() - m4.centerY() + 120) < 30 && Math.abs(aci(k5) - aci(k4)) < 1e-6 && boy(k5) == boy(k4), "once", yaz(k4), "sonra", yaz(k5), "ekran", m4 + " → " + m5);
        s.dokunAd("Geri al", 1500); JSONObject g = son();
        de("geri-al", ayni(g, k4), "beklenen", yaz(k4), "bulunan", yaz(g));
        s.dokunAd("Yinele", 1500); JSONObject g2 = son();
        de("yinele", ayni(g2, k5), "beklenen", yaz(k5), "bulunan", yaz(g2));

        // Seçimi bırak, basılı tutarak yeniden seç, metni düzenle: yazarken dik, bırakınca eski açısında.
        s.dokun(w * .85f, h * .9f); bekle(700);
        m5 = durgun();
        de("birakinca-gorunur", m5 != null && !s.var("Metni düzenle"), "ekranda", String.valueOf(m5));
        if (m5 == null) return;
        s.uzunBas(m5.centerX(), m5.centerY()); bekle(900);
        de("basili-tutunca-secilir", s.var("Metni düzenle"));
        s.dokunAd("Metni düzenle", 1500); bekle(1500);
        s.dok("duzenlerken");
        Surucu.Dugum da = alan();
        de("metni-duzenle-pencereyi-acar", pencere() && da != null && da.yazi.equals(SOZ) && dugme("Bitti") != null && cubukYok(), "alan", String.valueOf(da));
        s.sh("input text Abc"); bekle(900);
        s.resim("duzenlerken-yazildi");
        Surucu.Dugum bt = dugme("Bitti"); if (bt != null) s.dokun(bt.x(), bt.y()); bekle(1200);
        de("bitti-kapatir", !pencere() && defterde());
        if (!defterde()) defterAc();
        s.dokun(w * .85f, h * .9f); bekle(900);
        JSONObject k6 = son();
        s.dok("duzenlendi");
        de("duzenleyince-acisi-kalir", k6 != null && k6.optString("text").contains("Abc") && Math.abs(aci(k6) - aci(k5)) < 1e-6, "once", yaz(k5), "sonra", yaz(k6));

        // Kapatıp açınca, sonra uygulama baştan başlayınca aynı.
        kapat(); bekle(1500); ac(K); bekle(1500);
        JSONObject k7 = son(); Rect m7 = durgun();
        de("kapatip-acinca-ayni", ayni(k6, k7) && m7 != null, "once", yaz(k6), "sonra", yaz(k7));
        s.baslat(true); acik = null; kitaplikBekle(15000); bekle(1200); ac(K); bekle(1500);
        de("yeniden-baslatinca-ayni", ayni(k6, son()) && durgun() != null);
        s.resim("yeniden-acildi");

        // İkinci yazı: pencere son tipi ve rengi hatırlar, alan boştur; menüdeki Sil siler.
        new Araclar(s).sec("Kalem");
        pencereAc();
        Surucu.Dugum b = alan();
        // Başlığın sağında seçili tipin adı yazar; kutucukların adı ise yazı değil, açıklamadır.
        Surucu.Dugum tip = s.bul(d -> d.yazi.equalsIgnoreCase("El yazısı"));
        de("pencere-son-tipi-hatirlar", tip != null && b != null && !b.yazi.contains(SOZ), "tip", String.valueOf(tip), "alan", String.valueOf(b));
        s.geri(); bekle(600);
        if (!defterde()) defterAc();
        for (int i = 0; i < 3; i++) {
            int n = kutular().size();
            boolean kondu = koy("Not " + i);
            // Yavaş emülatörde kayıt bir saniyeyi aşar: dosyaya geçmesi beklenir, geçmezse sayı olduğu gibi yazılır.
            int n1 = sayiOlana(n + 1);
            boolean sil = s.dokunAd("Sil", 1500);
            int n2 = sayiOlana(n);
            de("ekle-sil-" + i, kondu && sil && n1 == n + 1 && n2 == n, "once", n, "eklenince", n1, "silince", n2);
        }

        metinElde();
        katliyken();
        de("ayakta", s.ayakta("yazi"));
    }
}
