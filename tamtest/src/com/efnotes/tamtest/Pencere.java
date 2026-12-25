package com.efnotes.tamtest;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.TreeSet;

/** Pencereler ve defterin açılışı: kaydırınca değişmeyen gölge, kapağında bekleyen defter, sade çöp kutusu, pencere olarak açılan sticker sayfaları. */
final class Pencere extends Ortak {
    Pencere(Surucu s) { super(s); }

    void kos() {
        hazirla("Kucuk0", "Kucuk1", "Yogun");
        uzunAcilis();
        resimKoy();
        golge();
        cop();
        kapakli();
        stickerlar();
    }

    // ---- açılış ----

    /** Okuması uzun süren defter: pencere çıkar, defter ekrana gelince de durmaz. */
    private void uzunAcilis() {
        for (int tur = 0; tur < 3; tur++) {
            Surucu.Dugum d = kapak("Yogun");
            if (d == null) { s.denetle("pencere", "uzun-acilis-" + tur, false, "neden", "kitap rafta yok"); return; }
            long t = simdi(), gorundu = -1, gitti = -1;
            s.dokun(d.x(), d.y() - 150);
            for (int i = 0; i < 60 && gitti < 0; i++) {
                Bitmap b = s.tamResim();
                boolean var = hazirlaniyor(b);
                if (i < 12) saklaKare("uzun-" + tur + "-" + i, b);
                if (var && gorundu < 0) gorundu = simdi() - t;
                if (!var && b != null && gorundu >= 0) { gitti = simdi() - t; saklaKare("uzun-" + tur + "-gidince", b); }
                bekle(60);
            }
            boolean acildi = defterBekle(20000);
            acik = "Yogun";
            long okuma = okumaSuresi();
            s.not("uzun-acilis-" + tur, "okumaMs " + okuma + ", pencere " + gorundu + "-" + gitti + " ms");
            s.denetle("pencere", "uzun-acilis-" + tur, acildi && (okuma < 600 || gorundu >= 0 && gitti > gorundu), "okumaMs", okuma, "gorunduMs", gorundu, "gittiMs", gitti);
            bekle(1500);
            kapat(); bekle(1500);
        }
    }

    // ---- gölge ----

    private void golge() {
        Ayarlar ay = new Ayarlar(s);
        for (String p : new String[]{"Araç çubuğu", "Görünüm", "Yeni defterler"}) {
            boolean v = ay.sayfaAc(p);
            bekle(900);
            if (v) olc("Ayarlar-" + p, false); else s.denetle("pencere", p + "-acilir", false);
        }
        for (String t : new String[]{"Yeni defter", "Ajanda", "Günlük"}) {
            kitapligaDon(); bekle(700);
            s.dokunAd("Yeni", 4000); bekle(700); s.dokunAd(t, 6000);
            boolean v = s.bekle("Oluştur", 6000) != null;
            bekle(3500);
            if (v) olc(t, t.equals("Yeni defter")); else s.denetle("pencere", t + "-acilir", false);
            s.geri(); bekle(700);
        }
        kitapligaDon();
    }

    /**
     * Sayfa parmak altında biraz yukarı kaydırılıp tutulur; resmi, kayma payı düşülünce dururken alınanla aynı olmalı.
     * Gölge yerine göre değişiyorsa üst ve alt kenarlarda fark kalır. Ayar sayfaları, Ajanda ve Günlük pencereye sığar, kaymaz. Uçtan çekilince esneyen hâl göz için saklanır.
     */
    private void olc(String ad, boolean kayar) {
        s.durul(2500);
        Bitmap a = s.tamResim();
        for (int i = 0; a == null && i < 5; i++) { bekle(500); a = s.tamResim(); }
        final Bitmap[] b = {null, null};
        // Yavaş çizen cihazda parmak dururken sayfa daha yeni yetişiyor, bazen de resim alınamıyor.
        for (int i = 0; b[0] == null && i < 3; i++) {
            if (i > 0) { s.kaydir(w * .5f, h * .35f, w * .5f, h * .7f, 250); s.durul(2500); }
            s.kalkmadan = () -> b[0] = s.tamResim();
            s.yol(new float[][]{{w * .5f, h * .62f}, {w * .5f, h * .62f - 130}}, 600, Surucu.PARMAK, 1800);
            bekle(900);
        }
        for (int i = 0; i < 2; i++) { s.kaydir(w * .5f, h * .35f, w * .5f, h * .7f, 250); bekle(700); }
        s.kalkmadan = () -> b[1] = s.tamResim();
        s.yol(new float[][]{{w * .5f, h * .35f}, {w * .5f, h * .35f + 420}}, 600, Surucu.PARMAK, 700);
        bekle(900);
        sakla(ad + "-duran", a); sakla(ad + "-kayan", b[0]); sakla(ad + "-cekilen", b[1]);
        if (a == null || b[0] == null) { s.denetle("pencere", "golge-" + ad, false, "neden", "resim yok"); return; }
        int en = a.getWidth(), boy = a.getHeight(), x0 = en / 8, gen = en * 3 / 4, y0 = (int) (boy * .16f), y1 = (int) (boy * .50f);
        int[] p = new int[en * boy], q = new int[en * boy];
        a.getPixels(p, 0, en, 0, 0, en, boy);
        b[0].getPixels(q, 0, en, 0, 0, en, boy);
        int iyi = -1;
        double enAz = 1e9;
        for (int k = 0; k <= Math.round(200 * s.kat); k++) {
            long t = 0; int n = 0;
            for (int y = y0 + k; y < y1; y += 3) for (int x = x0; x < x0 + gen; x += 5) { t += ayrim(p[y * en + x], q[(y - k) * en + x]); n++; }
            if (n > 0 && t / (double) n < enAz) { enAz = t / (double) n; iyi = k; }
        }
        int cok = 0, enCok = 0;
        for (int y = y0 + iyi; y < y1; y++) for (int x = x0; x < x0 + gen; x++) { int f = ayrim(p[y * en + x], q[(y - iyi) * en + x]); if (f > 9) cok++; enCok = Math.max(enCok, f); }
        double pay = 100.0 * cok / (gen * (double) (y1 - y0 - iyi));
        // Kayma yarım kalıp lastik gibi uzayan sayfa birebir üst üste gelmez: orada gölge resimden bakılır.
        boolean uzadi = !kayar && enAz > 1.5;
        if (uzadi) s.not("golge-uzadi-" + ad, "kayma " + iyi + " ortFark " + enAz);
        else {
            double koyulma = koyulma(p, q, en, x0, gen, y0 + iyi, y1, iyi);
            s.denetle("pencere", "golge-" + ad, (!kayar || iyi > 8) && koyulma <= 1, "kayma", iyi, "koyulma", koyulma, "ortFark", enAz, "farkliYuzde", pay, "enCokFark", enCok);
        }
    }

    /**
     * Düz yüzeylerin kayınca en çok değişen 24x24 parçası, renk başına 0-255 basamak. Gölge düz yüzeyi toptan koyultur;
     * yarım piksel kayan harf kenarı ve renk geçişinin noktalanması ise ortalamada kaybolur, onlar gölge değildir.
     */
    static double koyulma(int[] p, int[] q, int en, int x0, int gen, int y0, int y1, int kayma) {
        final int c = 24;
        double enCok = 0;
        for (int by = y0; by + c <= y1; by += c) for (int bx = x0; bx + c <= x0 + gen; bx += c) {
            long t = 0, mavi = 0; int n = 0;
            for (int y = by; y < by + c; y++) for (int x = bx; x < bx + c; x++) {
                if (!duz(p, en, x, y) || !duz(q, en, x, y - kayma)) continue;
                int a = p[y * en + x], b = q[(y - kayma) * en + x];
                t += (a >> 16 & 255) + (a >> 8 & 255) + (a & 255) - (b >> 16 & 255) - (b >> 8 & 255) - (b & 255); n++;
                a = p[y * en + x];
                mavi += (a & 255) - (a >> 16 & 255);
            }
            if (n <= c * c / 4) continue;
            // Kartların arasında pencerenin mavimsi zemini görünür. O kaymaz ve yukarıdan aşağıya renk değiştirir: kayınca 2 basamağa kadar farkı gölge değil.
            double fark = Math.abs(t / 3.0 / n);
            enCok = Math.max(enCok, mavi / (double) n > 2.5 ? Math.max(0, fark - 1) : fark);
        }
        return enCok;
    }

    private static boolean duz(int[] p, int en, int x, int y) {
        int m = p[y * en + x];
        for (int i = 1; i <= 4; i++) if (ayrim(m, p[y * en + x + i]) > 6 || ayrim(m, p[y * en + x - i]) > 6 || ayrim(m, p[(y + i) * en + x]) > 6 || ayrim(m, p[Math.max(0, y - i) * en + x]) > 6) return false;
        return true;
    }

    /** Üç rengin toplam farkı. */
    private static int ayrim(int a, int b) { return Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255)); }

    /** Pencerenin üst yarısı, küçültülmeden. */
    private void sakla(String ad, Bitmap b) {
        if (b == null) return;
        Bitmap k = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight() * 55 / 100);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        k.compress(Bitmap.CompressFormat.PNG, 100, o);
        s.dosya("golge-" + Surucu.temiz(ad) + ".png", o.toByteArray());
    }

    // ---- çöp kutusu ----

    private void cop() {
        kitapligaDon(); bekle(600);
        s.dokunAd("Sol menüyü aç", 2500); bekle(500); s.dokunAd("Çöp kutusu", 2500);
        boolean v = s.bekle(l -> { for (Surucu.Dugum d : l) if (d.yazi.contains("kalıcı olarak silinir")) return d; return null; }, 5000) != null;
        bekle(700);
        s.dok("cop-kutusu");
        s.denetle("pencere", "cop-kutusunda-degistir-yok", v && !s.var("Değiştir"));
        kitapligaDon();
    }

    // ---- defterin açılışı ----

    private void kapakli() {
        Kitaplik k = new Kitaplik(s);
        TreeSet<String> once = k.dosyalar();
        kitapligaDon(); bekle(600);
        // Uygulamadan Geri ile çıkılıp dönülür: kapaklar yine orada olmalı.
        for (int i = 0; i < 4 && s.ekran().stream().anyMatch(d -> Surucu.PKT.contentEquals(d.n.getPackageName() == null ? "" : d.n.getPackageName())); i++) { s.geri(); bekle(1200); }
        String surec = s.surec().toString();
        s.baslat(false);
        s.denetle("pencere", "geri-ile-cikip-donulur", kitaplikBekle(20000), "surec", surec, "sonra", s.surec().toString());
        bekle(2500);
        s.dokunAd("Yeni", 4000); bekle(700); s.dokunAd("Yeni defter", 6000);
        s.bekle("Oluştur", 6000); bekle(3500);
        s.dok("yeni-defter-penceresi");
        s.denetle("pencere", "yeni-defter-kapakli-baslar", s.var("Kapak") && !s.var("Kapak ekle"));
        k.onay("Oluştur");
        if (!defterBekle(60000)) { s.denetle("pencere", "kapakli-defter-olusur", false); return; }
        bekle(2500);
        List<String> yeni = Kitaplik.fazla(once, k.dosyalar());
        if (yeni.size() != 1) { s.denetle("pencere", "kapakli-defter-olusur", false, "yeni", yeni.toString()); return; }
        String ad = yeni.get(0).replace(".efnotes", "");
        acik = ad;
        s.resim("yeni-defter");
        for (int i = 0; i < 4; i++) { ileri(); bekle(1500); }
        // Boş sayfalar birbirinin aynıdır: kalınan sayfa ancak üstündeki yazıdan tanınır.
        int[] bos = sayfaResmi();
        new Araclar(s).sec("Kalem");
        yaz(18, w * .56f, h * .42f);
        bekle(2200);
        new Araclar(s).sec("Kaydır");
        bekle(700);
        int[] kalinan = sayfaResmi();
        s.resim("kalinan-sayfa");
        double yazili = Surucu.fark(bos, kalinan);
        s.denetle("pencere", "kalinan-sayfada-yazi-var", yazili > .1, "fark", yazili);
        for (int tur = 0; tur < 3; tur++) {
            s.kareSifirla();
            long kapanis = kapat();
            for (int i = 0; i < 4; i++) { s.resim("kapanis-" + tur + "-" + i); bekle(120); }
            Surucu.Kare kk = s.kareOku();
            bekle(1500);
            Surucu.Dugum d = kapak(ad);
            if (d == null) { s.denetle("pencere", "kapakta-bekler-" + tur, false, "neden", "kitap rafta yok"); return; }
            s.kareSifirla();
            long t = simdi();
            s.dokun(d.x(), d.y() - 150);
            double ciplak = 0; int cok = 0;
            // Çabuk okunan defter penceresiz açılır; pencere çıktıysa o gidince kapağıyla kitap vardır: arada boş masa ya da kapaksız kitap yok.
            Bitmap[] kare = new Bitmap[14];
            boolean[] penceresiz = new boolean[kare.length];
            long[] an = new long[kare.length];
            long gorundu = -1, gitti = -1;
            for (int i = 0; i < kare.length; i++) {
                // Pencere bir iki saniye durur; yazı ağacı yavaş cihazda o kadar sürede gelmiyor, resimden tanınır.
                kare[i] = s.tamResim();
                an[i] = simdi() - t;
                boolean var = hazirlaniyor(kare[i]);
                if (var && gorundu < 0) gorundu = simdi() - t;
                if (!var && kare[i] != null && gorundu >= 0 && gitti < 0) gitti = simdi() - t;
                penceresiz[i] = gitti >= 0;
                bekle(60);
            }
            int ilkKapak = -1;
            for (int i = 0; i < kare.length && ilkKapak < 0; i++) if (penceresiz[i]) ilkKapak = i;
            long okuma = okumaSuresi();
            // 160 ms: pencerenin çıkma sınırı. Ona yakın okunanda ikisi de olur.
            if (okuma >= 0 && okuma < 120) s.denetle("pencere", "cabuk-acilan-penceresiz-" + tur, gorundu < 0, "okumaMs", okuma, "gorunduMs", gorundu);
            if (okuma > 600) s.denetle("pencere", "hazirlaniyor-yazar-" + tur, gorundu >= 0 && gitti > gorundu, "okumaMs", okuma, "gorunduMs", gorundu, "gittiMs", gitti);
            int kapakKaresi = -1;
            for (int i = 0; i < kare.length && kapakKaresi < 0; i++) if (kare[i] != null && bordo(kare[i]) > 60) kapakKaresi = i;
            s.not("kapak-geldi-" + tur, "okumaMs " + okuma + ", pencere " + gorundu + "-" + gitti + " ms, kapak " + (kapakKaresi < 0 ? "-" : an[kapakKaresi] + " ms"));
            double bordo = ilkKapak < 0 ? 0 : bordo(kare[ilkKapak]);
            if (gorundu >= 0) s.denetle("pencere", "pencere-gidince-kapak-orada-" + tur, bordo > 60, "kapakYuzde", bordo, "kare", ilkKapak);
            boolean acildi = defterBekle(20000);
            long acilis = simdi() - t;
            acik = ad;
            bekle(1200);
            Surucu.Kare ak = s.kareOku();
            int[] ilk = sayfaResmi();
            bekle(3500);
            int[] sonra = sayfaResmi();
            s.resim("kapakta-" + tur);
            for (int i = 0; i < kare.length; i++) {
                // Pencerenin kendisi beyazdır: kitap ancak o gidince görünür.
                double c = penceresiz[i] ? ciplak(kare[i]) : 0;
                saklaKare("acilis-" + tur + "-" + i, kare[i]);
                if (c > ciplak) { ciplak = c; cok = i; }
            }
            s.denetle("pencere", "kapak-ciplak-gorunmez-" + tur, ciplak < 0.5, "beyazYuzde", ciplak, "kare", cok);
            double kimildama = Surucu.fark(ilk, sonra), sayfadan = Surucu.fark(sonra, kalinan);
            s.denetle("pencere", "kapakta-bekler-" + tur, acildi && kimildama < .5 && sayfadan > 5, "kimildama", kimildama, "sayfadanFark", sayfadan, "acilisMs", acilis, "kapanisMs", kapanis, "acilisUiEn", ak.uiEn, "acilisUzunlar", ak.uzunlar(t), "gorunduMs", gorundu, "gittiMs", gitti, "kapanisUiEn", kk.uiEn);
            ileri(); bekle(2600);
            double donus = Surucu.fark(sayfaResmi(), kalinan);
            s.resim("cevrilince-" + tur);
            s.denetle("pencere", "kapak-cevrilince-kalinan-sayfa-" + tur, donus < yazili / 3, "fark", donus, "bosSayfadanFark", yazili);
        }
        // Açılırken Geri: rafta kalır, uygulamadan çıkmaz.
        kapat(); bekle(1200);
        kitapligaDon();
    }

    /** Son açılan defterin dosyadan okunma süresi, uygulamanın kendi günlüğünden; yoksa -1. */
    private long okumaSuresi() {
        String son = null;
        for (String l : s.sh("logcat -d -s xnotes.save:I").split("\n")) if (l.contains("open read ")) son = l;
        if (son == null) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("open read (\\d+)ms").matcher(son);
        return m.find() ? Long.parseLong(m.group(1)) : -1;
    }

    /** "Hazırlanıyor" penceresi: ortada beyaz kart, çevresi kararmış. */
    private static boolean hazirlaniyor(Bitmap b) {
        return b != null && acik(b, .02f, .80f, .12f, .94f) < 150 && acik(b, .275f, .38f, .30f, .50f) > 215;
    }

    /** Resmin verilen parçasının ortalama aydınlığı, 0-255. */
    private static double acik(Bitmap b, float x0, float y0, float x1, float y1) {
        int x = (int) (b.getWidth() * x0), y = (int) (b.getHeight() * y0), g = (int) (b.getWidth() * (x1 - x0)), v = (int) (b.getHeight() * (y1 - y0));
        int[] p = new int[g * v];
        b.getPixels(p, 0, g, x, y, g, v);
        long t = 0;
        for (int c : p) t += (c >> 16 & 255) + (c >> 8 & 255) + (c & 255);
        return t / 3.0 / p.length;
    }

    /** Kapağın durduğu yerde boş kâğıt beyazı, yüzde: bordo kapakta, masada ve rafın boş yerinde hiç yok. */
    private double ciplak(Bitmap b) {
        if (b == null) return 0;
        int x0 = b.getWidth() / 5, x1 = b.getWidth() * 4 / 5, y0 = b.getHeight() * 46 / 100, y1 = b.getHeight() * 72 / 100;
        int gen = x1 - x0, yuk = y1 - y0, n = 0;
        int[] p = new int[gen * yuk];
        b.getPixels(p, 0, gen, x0, y0, gen, yuk);
        for (int c : p) if ((c >> 16 & 255) > 251 && (c >> 8 & 255) > 251 && (c & 255) > 251) n++;
        return 100.0 * n / p.length;
    }

    /** Kapağın durduğu yerde bordo bez, yüzde. */
    private double bordo(Bitmap b) {
        if (b == null) return 0;
        int x0 = b.getWidth() * 3 / 10, x1 = b.getWidth() * 7 / 10, y0 = b.getHeight() * 52 / 100, y1 = b.getHeight() * 70 / 100;
        int gen = x1 - x0, n = 0;
        int[] p = new int[gen * (y1 - y0)];
        b.getPixels(p, 0, gen, x0, y0, gen, y1 - y0);
        for (int c : p) if ((c >> 16 & 255) > (c >> 8 & 255) + 25 && (c >> 16 & 255) > (c & 255) + 25) n++;
        return 100.0 * n / p.length;
    }

    private void saklaKare(String ad, Bitmap b) {
        if (b == null) return;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 80, o);
        s.dosya(ad + ".jpg", o.toByteArray());
    }

    // ---- sticker sayfaları ----

    /** Beyaz zeminde altı şekil; fotoğraf seçicide çıkması için tabletin resimlerine konur. */
    private void resimKoy() {
        Bitmap b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Color.WHITE);
        int[] renk = {0xFFE0457B, 0xFF3D6FB6, 0xFF3E8E5A, 0xFFD9893A, 0xFF6A4FD8, 0xFF2F8F9D};
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 6; i++) { p.setColor(renk[i]); float x = 200 + i % 3 * 400, y = 230 + i / 3 * 430; if (i % 2 == 0) c.drawCircle(x, y, 140, p); else c.drawRoundRect(x - 130, y - 130, x + 130, y + 130, 40, 40, p); }
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "tamtest-sekiller.png");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            Uri u = s.kendisi.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream o = s.kendisi.getContentResolver().openOutputStream(u)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        } catch (Exception e) { s.not("resim-konamadi", e.toString()); }
    }

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    /** İçinde [iz] olan pencere gidiyor, altından defter çıkıyor. */
    private boolean kapandi(String iz) { return s.bekle(l -> Surucu.bul(l, iz) == null && defterMi(l) ? l.get(0) : null, 6000) != null; }

    /** Sticker menüsünden [ad] satırı, sonra fotoğraf seçicideki ilk resim; penceresi gelirse true. */
    private boolean secerekAc(String ad, String iz) {
        for (int d = 0; d < 3; d++) {
            s.dokunAd("Stickerlar", 2000); bekle(800); s.dokunAd(ad, 2000);
            long son = simdi() + 8000;
            while (simdi() < son && bizde()) bekle(200);
            bekle(2500);
            if (d == 0) s.dok("secici-" + ad);
            Surucu.Dugum ilk = null;
            for (Surucu.Dugum x : s.ekran()) if ((x.ad.startsWith("Photo taken") || x.ad.contains("Fotoğraf çekil") || x.ad.toLowerCase(java.util.Locale.ROOT).contains("fotoğraf")) && x.r.width() > 120 && x.r.height() > 120) { ilk = x; break; }
            if (ilk == null) for (Surucu.Dugum x : s.ekran()) if (x.tik && x.r.width() > 200 && x.r.width() < 600 && Math.abs(x.r.width() - x.r.height()) < 20) { ilk = x; break; }
            // Seçicinin kendisi donabiliyor ve dokunuşu yutuyor: hâlâ duruyorsa yeniden basılır.
            for (int g = 0; g < 3; g++) {
                if (ilk != null && !bizde()) s.dokun(ilk.x(), ilk.y());
                if (s.bekle(iz, 7000) != null) return true;
            }
            s.dok("secilemedi-" + ad + "-" + d);
            for (int g = 0; g < 4 && !bizde(); g++) { s.geri(); bekle(900); }
        }
        return false;
    }

    private void stickerlar() {
        kitapligaDon(); bekle(700);
        if (ac("Kucuk0") < 0) { s.denetle("pencere", "defter-acilir", false); return; }
        bekle(1500);
        // Fotoğraftan sticker
        boolean v = secerekAc("Fotoğraftan sticker", "Bitti");
        s.bekle("Önizle", 20000); bekle(1500);
        s.dok("fotograftan-sticker");
        s.denetle("pencere", "fotograftan-sticker-pencere", v && pencereMi());
        if (v) {
            s.dokun(16, h * .5f); bekle(1300);
            s.denetle("pencere", "fotograftan-sticker-yanina-dokununca-kapanir", kapandi("Bitti"));
            v = secerekAc("Fotoğraftan sticker", "Bitti");
            s.bekle("Önizle", 20000); bekle(1500);
            // Elle iş yapıldıktan sonra yanına dokunuş işi yok etmez.
            s.dokunAd("Baştan", 1500); bekle(900);
            s.dokun(16, h * .5f); bekle(1300);
            s.denetle("pencere", "fotograftan-sticker-is-yapilinca-yanina-dokununca-kalir", v && s.var("Bitti"));
            s.dokunAd("Otomatik", 1500); bekle(1200);
            int on = dosya("Kucuk0", 1700).oge();
            s.dokunAd("Bitti", 1500);
            bekle(3500);
            s.resim("sticker-sayfada");
            int so = dosya("Kucuk0", 2500).oge();
            s.denetle("pencere", "fotograftan-sticker-sayfaya-konur", !s.var("Bitti") && defterde() && so == on + 1, "once", on, "sonra", so);
        }
        // Sticker sayfası
        v = secerekAc("Sticker sayfası", "Paket adı");
        bekle(3500);
        s.dok("sticker-sayfasi");
        s.denetle("pencere", "sticker-sayfasi-pencere", v && pencereMi());
        if (v) {
            s.dokun(16, h * .5f); bekle(1300);
            s.denetle("pencere", "sticker-sayfasi-yanina-dokununca-kapanir", kapandi("Paket adı"));
            v = secerekAc("Sticker sayfası", "Paket adı");
            bekle(3500);
            Surucu.Dugum d = s.bul(x -> x.yazi.startsWith("Kaydet ("));
            String kac = d == null ? "" : d.yazi;
            if (d != null) s.dokun(d.x(), d.y());
            bekle(2500);
            s.resim("sticker-paketi-kaydedildi");
            s.denetle("pencere", "sticker-sayfasi-kaydedilir", v && kac.equals("Kaydet (6)") && !s.var("Paket adı") && s.ayakta("paket"), "dugme", kac);
        }
        kitapligaDon();
    }

    /** ✕ düğmesi ekranın köşesinde değil, kenarlardan içeride duran pencerenin köşesindedir. */
    private boolean pencereMi() {
        Surucu.Dugum d = s.bekle("Kapat", 2500);
        if (d != null) s.not("kapat-dugmesi", d.r.toShortString());
        return d != null && d.r.left > 75 && d.r.top > 60;
    }
}
