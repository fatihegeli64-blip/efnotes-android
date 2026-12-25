package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Galeriden sayfa: seçilen resim, bulunulan sayfalardan sonra kendi sayfası olur; üstüne yazılır, dokununca seçilmez, düğmesiyle
 * bütünü gösterilir, geri alınır, defter kapanıp açılınca aynı kalır. Sonra sayfaya eklenen büyük bir resim, seçiliyken de
 * sayfanın kenarında biter.
 */
final class ResimSayfa extends Ortak {
    private static final String K = "Kucuk0", B = "resimsayfa";
    /** Galerideki üç fotoğrafın rengi (uret.py). */
    private static final int[][] RENK = {{120, 60, 30}, {90, 120, 150}, {150, 150, 90}};
    private final Ek ek;
    private final Temel t;

    ResimSayfa(Surucu s) { super(s); ek = new Ek(s); t = new Temel(s); t.defter = K; }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    private void defterAc() { if (defterde() && K.equals(acik)) return; kitapligaDon(); ac(K); bekle(1500); panel(false); }

    /** Dosyadaki sayfalar; sayıları [n] olana dek en çok sekiz saniye beklenir. */
    private JSONArray sayfalar(int n) {
        JSONArray p = new JSONArray();
        for (int i = 0; i < 8 && p.length() != n; i++) { bekle(1000); p = ek.sayfalar(K); }
        return p;
    }

    /** [p] içinde ilk ögesi kilitli bir resim olan sayfaların yerleri. */
    private static List<Integer> resimli(JSONArray p) {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < p.length(); i++) {
            JSONArray it = p.optJSONObject(i).optJSONArray("items");
            JSONObject o = it == null || it.length() == 0 ? null : it.optJSONObject(0);
            if (o != null && "image".equals(o.optString("kind")) && o.optBoolean("locked")) l.add(i);
        }
        return l;
    }

    private static JSONObject ilk(JSONArray p, int i) { JSONObject o = p.optJSONObject(i); JSONArray it = o == null ? null : o.optJSONArray("items"); return it == null ? null : it.optJSONObject(0); }

    /** Resim sayfanın bütününü mü kaplıyor (0), iki kenarına mı değiyor (1), ikisi de değil mi (2). */
    private static int yatis(JSONArray p, int i) {
        JSONObject o = p.optJSONObject(i), r = ilk(p, i);
        JSONArray k = r == null ? null : r.optJSONArray("rect");
        if (k == null) return 2;
        double w = o.optDouble("width"), h = o.optDouble("height");
        double sol = k.optDouble(0), ust = k.optDouble(1), sag = w - sol - k.optDouble(2), alt = h - ust - k.optDouble(3);
        boolean yan = Math.abs(sol) < .1 && Math.abs(sag) < .1, dik = Math.abs(ust) < .1 && Math.abs(alt) < .1;
        if (yan && dik) return 0;
        return (yan && Math.abs(ust - alt) < .1 && ust > 0) || (dik && Math.abs(sol - sag) < .1 && sol > 0) ? 1 : 2;
    }

    private static String yer(JSONArray p, int i) { JSONObject r = ilk(p, i); return r == null ? "-" : i + ": " + r.optJSONArray("rect") + " part " + r.optJSONArray("part") + " / " + p.optJSONObject(i).optDouble("width") + "x" + p.optJSONObject(i).optDouble("height"); }

    /**
     * Ekranda en çok görünen fotoğraf renginin çerçevesi; yoksa null. Kapağın kenarı ve yazıların kenar yumuşatması da tek tek
     * benzer renkte nokta verir: yalnız renge eninin ve boyunun en az yirmide biri kadar değen satır ve sütunlar sayılır.
     */
    private Rect renk() {
        Bitmap b = s.tamResim();
        if (b == null) return null;
        int en = b.getWidth(), boy = b.getHeight(), ust = Math.round(boy * .08f);
        int[][] satir = new int[3][boy], sutun = new int[3][en];
        int[] p = new int[en], say = new int[3];
        for (int y = ust; y < boy; y++) {
            b.getPixels(p, 0, en, 0, y, en, 1);
            for (int x = 0; x < en; x++) for (int k = 0; k < 3; k++) if (Math.abs(Color.red(p[x]) - RENK[k][0]) < 22 && Math.abs(Color.green(p[x]) - RENK[k][1]) < 22 && Math.abs(Color.blue(p[x]) - RENK[k][2]) < 22) { satir[k][y]++; sutun[k][x]++; say[k]++; }
        }
        b.recycle();
        int c = say[0] >= say[1] && say[0] >= say[2] ? 0 : say[1] >= say[2] ? 1 : 2;
        int[] yx = uclar(sutun[c], boy / 20), yy = uclar(satir[c], en / 20);
        float o = w / en;
        return yx == null || yy == null ? null : new Rect(Math.round(yx[0] * o), Math.round(yy[0] * o), Math.round(yx[1] * o), Math.round(yy[1] * o));
    }

    private static int[] uclar(int[] n, int az) {
        int a = -1, z = -1;
        for (int i = 0; i < n.length; i++) if (n[i] >= az) { if (a < 0) a = i; z = i; }
        return a < 0 ? null : new int[]{a, z};
    }

    private List<Surucu.Dugum> galeri() {
        List<Surucu.Dugum> l = new ArrayList<>();
        for (Surucu.Dugum x : s.ekran()) if ((x.ad.startsWith("Photo taken") || x.ad.toLowerCase(java.util.Locale.ROOT).contains("fotoğraf")) && x.r.width() > 120 && x.r.height() > 120) l.add(x);
        return l;
    }

    /** Ekle menüsünden [satir], sonra galeriden [n] resim. */
    private boolean galeriden(String satir, int n) {
        s.cubukta("Ekle"); s.dokunAd("Ekle", 1500); bekle(800);
        if (!s.dokunAd(satir, 2500)) { s.dok("satir-yok"); return false; }
        return secilir(n);
    }

    /** Açılan galeriden ilk [n] resim; uygulamaya dönülür. */
    boolean secilir(int n) {
        for (int i = 0; i < 40 && bizde(); i++) bekle(200);
        List<Surucu.Dugum> l = new ArrayList<>();
        for (int i = 0; i < 12 && l.size() < n; i++) { bekle(1000); l = galeri(); }
        if (l.size() < n) { s.dok("galeri-bos"); return false; }
        for (int i = 0; i < n; i++) { s.dokun(l.get(i).x(), l.get(i).y()); bekle(700); }
        for (int k = 0; k < 6 && !bizde(); k++) {
            for (String a : new String[]{"Add", "Done", "Ekle", "Bitti", "Tamam"}) { Surucu.Dugum d = s.bul(x -> x.yazi.startsWith(a) && x.r.top > h * .5f); if (d != null) { s.dokun(d.x(), d.y()); break; } }
            bekle(1200);
        }
        if (!bizde()) { s.dok("galeri-kaldi"); for (int g = 0; g < 4 && !bizde(); g++) { s.geri(); bekle(900); } return false; }
        return true;
    }

    void kos() {
        hazirla(K, "Kucuk1");
        galeriyiDoldur();
        defterAc();
        asil();
    }

    /** Aygıtın galerisine üç fotoğraf koyar. */
    void galeriyiDoldur() {
        String galeri = "/data/media/0/Pictures/";
        s.sh("mkdir -p /sdcard/Pictures");
        s.sh("su 0 cp /data/local/tmp/veri/galeri0.jpg /data/local/tmp/veri/galeri1.jpg /data/local/tmp/veri/galeri2.jpg " + galeri);
        s.sh("su 0 chown -R media_rw:media_rw " + galeri);
        s.sh("content call --uri content://media --method scan_volume --arg external_primary");
        bekle(2500);
    }

    private void asil() {
        new Araclar(s).sec("Kalem");
        int once = ek.sayfalar(K).length();
        if (once == 0) { de("defter-okunur", false); return; }

        // Bir resim: sayfası gelir, defter ona gider, 3'e 4 fotoğraf A4'ün bütününü kaplar.
        boolean kondu = galeriden("Fotoğraftan sayfa", 1);
        if (!kondu) { de("galeriden-secilir", false); return; }
        Surucu.Dugum dugme = s.bekle("Tamamını göster", 12000);
        s.dok("resim-sayfa-geldi");
        JSONArray p = sayfalar(once + 1);
        List<Integer> l = resimli(p);
        int i = l.isEmpty() ? -1 : l.get(0);
        de("resim-sayfa-olur", kondu && p.length() == once + 1 && l.size() == 1 && ilk(p, i) != null && p.optJSONObject(i).optJSONArray("items").length() == 1, "sayfa", p.length(), "once", once, "yer", yer(p, i));
        de("sayfayi-kaplar", i >= 0 && yatis(p, i) == 0 && ilk(p, i).has("part"), "yer", yer(p, i));
        Rect r = renk();
        de("ekrana-gelir", r != null && r.width() > w * .3f && r.height() > h * .2f, "ekranda", String.valueOf(r));

        // Düğme bütününü gösterir, yeniden basınca yine doldurur.
        if (dugme != null) {
            s.dokun(dugme.x(), dugme.y());
            Surucu.Dugum geri = s.bekle("Sayfayı doldur", 6000);
            bekle(1500);
            JSONArray q = sayfalar(once + 1);
            Rect r2 = renk();
            de("tamamini-gosterir", geri != null && i >= 0 && yatis(q, i) == 1 && !ilk(q, i).has("part") && r2 != null && r != null && r2.height() < r.height(), "yer", yer(q, i), "ekranda", String.valueOf(r2));
            s.resim("tamami");
            geri = s.bul("Sayfayı doldur");
            if (geri != null) { s.dokun(geri.x(), geri.y()); bekle(3000); }
            q = sayfalar(once + 1);
            de("yeniden-doldurur", geri == null || (i >= 0 && yatis(q, i) == 0), "dugme", geri != null, "yer", yer(q, i));
        } else de("tamamini-goster-dugmesi", false);

        // Üstüne yazılır; Seç ile dokununca zemindeki resim tutulmaz, Kilit de onu çözmez.
        r = renk();
        if (r != null) {
            float x = r.exactCenterX(), y = r.exactCenterY();
            new Araclar(s).sec("Kalem");
            t.olc("resim-sayfaya-yazma", 0, () -> { s.kalem(new float[][]{{x - 60, y}, {x - 20, y - 40}, {x + 20, y + 40}, {x + 60, y}}, 400); bekle(900); });
            JSONArray q = ek.sayfalar(K);
            for (int k = 0; k < 6 && i >= 0 && (q.length() <= i || q.optJSONObject(i).optJSONArray("items").length() < 2); k++) { bekle(1000); q = ek.sayfalar(K); }
            JSONArray it = q.optJSONObject(i) == null ? null : q.optJSONObject(i).optJSONArray("items");
            de("ustune-yazilir", it != null && it.length() == 2 && "image".equals(it.optJSONObject(0).optString("kind")) && "stroke".equals(it.optJSONObject(1).optString("kind")), "oge", it == null ? -1 : it.length());
            new Araclar(s).sec("Seç");
            s.basKaldir(x + 10, r.top + r.height() * .8f, 50, Surucu.KALEM); bekle(1200);
            de("dokununca-secilmez", !s.var("Kilitle"));
            s.resim("ustune-yazildi");
            new Araclar(s).sec("Kalem");
        } else de("resim-ekranda", false);

        // Geri al: önce çizgi, sonra sayfa gider; Yinele ikisini de getirir.
        s.dokunAd("Geri al", 1500); bekle(800); s.dokunAd("Geri al", 1500);
        p = sayfalar(once);
        de("geri-al", p.length() == once && resimli(p).isEmpty(), "sayfa", p.length());
        s.dokunAd("Yinele", 1500); bekle(800); s.dokunAd("Yinele", 1500);
        p = sayfalar(once + 1);
        de("yinele", p.length() == once + 1 && resimli(p).size() == 1 && resimli(p).get(0) == i, "sayfa", p.length(), "yer", yer(p, i));

        // Kapatıp açınca aynı.
        String son = yer(p, i);
        kitapligaDon(); bekle(1500); defterAc(); bekle(1500);
        p = ek.sayfalar(K);
        de("kapat-ac-ayni", p.length() == once + 1 && son.equals(yer(p, i)), "once", son, "sonra", yer(p, i));

        // Üç resim birden: üç sayfa, tek adımda geri alınır.
        new Araclar(s).sec("Kalem");
        if (galeriden("Fotoğraftan sayfa", 3)) {
            boolean soz = s.bekle("3 sayfa eklendi", 25000) != null;
            p = sayfalar(once + 4);
            l = resimli(p);
            de("uc-resim-uc-sayfa", soz && p.length() == once + 4 && l.size() == 4, "soz", soz, "sayfa", p.length(), "resimli", l.toString());
            s.resim("uc-sayfa");
            s.dokunAd("Geri al", 1500);
            p = sayfalar(once + 1);
            de("uc-sayfa-tek-adimda-geri", p.length() == once + 1, "sayfa", p.length());
        } else de("uc-resim-secilir", false);

        // Sayfaya eklenen resim, seçiliyken sayfadan büyütülünce de kâğıdın kenarında biter: bırakınca görünen yer değişmez.
        kitapligaDon(); bekle(1500); ac("Kucuk1"); bekle(1500); panel(false);
        t.defter = "Kucuk1";
        new Araclar(s).sec("Seç");
        if (galeriden("Resim", 1)) {
            bekle(6000);
            Rect a = renk();
            s.resim("resim-kondu");
            de("resim-konur", a != null, "ekranda", String.valueOf(a));
            if (a != null) {
                s.basKaldir(a.exactCenterX(), a.exactCenterY(), 45, Surucu.KALEM); bekle(2500);
                boolean secili = s.var("Kilitle");
                s.kistir(a.exactCenterX(), a.exactCenterY(), 60, 200, .4, .4, 0, 0, 900); bekle(2000);
                Rect elde = renk();
                s.resim("buyuk-resim-elde");
                s.basKaldir(w * .5f, h * .95f, 45, Surucu.KALEM); bekle(2500);
                Rect birakildi = renk();
                s.resim("buyuk-resim-birakildi");
                de("elde-de-sayfadan-tasmaz", secili && elde != null && birakildi != null && birakildi.height() > a.height() * 1.3 && elde.left >= birakildi.left - 5 && elde.right <= birakildi.right + 5 && elde.top >= birakildi.top - 5 && elde.bottom <= birakildi.bottom + 5, "secili", secili, "konunca", String.valueOf(a), "elde", String.valueOf(elde), "birakinca", String.valueOf(birakildi));
            }
            // Yakınken eklenen resim bütünüyle ekrana, bakılan yere düşer.
            for (int k = 0; k < 6; k++) { Surucu.Dugum g = s.cubukta("Geri al"); if (g == null || !g.acik) break; s.dokun(g.x(), g.y()); bekle(700); }
            s.kistir(w * .75f, h * .5f, 90, 330, .3, .3, 0, 0, 900); bekle(3000);
            if (galeriden("Resim", 1)) {
                bekle(6000);
                Rect b = renk();
                s.resim("yakinken-kondu");
                de("yakinken-gorunen-yere", b != null && b.left > 4 && b.right < w - 4 && b.bottom < h - 4 && b.width() > w * .2f, "ekranda", String.valueOf(b));
            } else de("yakinken-secilir", false);
        } else de("resim-secilir", false);
        de("ayakta", s.ayakta(B));
    }
}
