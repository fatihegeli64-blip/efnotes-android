package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.PointF;
import java.util.ArrayList;
import java.util.List;

/**
 * Fotoğraf sayfası: üst üste yedi gerçek boyda fotoğraf (biri 50 MP) seçilir, taşınır, büyütülür, uygulamadan çıkılıp dönülür,
 * galeriden yenileri eklenir. Her fotoğraf ayrı renktedir; ekranda kenarından rengiyle bulunur.
 */
final class Foto extends Ortak {
    private static final int[][] RENK = {{225, 45, 45}, {45, 180, 60}, {50, 70, 225}, {235, 200, 40}, {205, 45, 205}, {35, 195, 205}, {240, 130, 35}};
    private final Temel t;
    private int izle = 3500;

    Foto(Surucu s) { super(s); t = new Temel(s); t.defter = "Foto"; }

    private int anr() { int n = 0; for (String l : s.sh("logcat -d -b events").split("\n")) if (l.contains("am_anr") && l.contains(Surucu.PKT)) n++; return n; }

    /** [i]. fotoğrafın görünen bir yeri; yoksa null. */
    private PointF yer(int i) {
        Bitmap b = s.tamResim();
        if (b == null) return null;
        int bw = b.getWidth(), y0 = (int) (b.getHeight() * .13f), y1 = (int) (b.getHeight() * .88f), n = bw * (y1 - y0);
        int[] p = new int[n];
        b.getPixels(p, 0, bw, 0, y0, bw, y1 - y0);
        b.recycle();
        List<PointF> l = new ArrayList<>();
        for (int y = 8; y < y1 - y0 - 8; y += 4) for (int x = 8; x < bw - 8; x += 4) {
            boolean hep = true;
            for (int dy = -6; hep && dy <= 6; dy += 3) for (int dx = -6; hep && dx <= 6; dx += 3) {
                int c = p[(y + dy) * bw + x + dx];
                hep = Math.abs((c >> 16 & 255) - RENK[i][0]) < 42 && Math.abs((c >> 8 & 255) - RENK[i][1]) < 42 && Math.abs((c & 255) - RENK[i][2]) < 42;
            }
            if (hep) l.add(new PointF(x, y + y0));
        }
        return l.isEmpty() ? null : l.get(l.size() / 2);
    }

    private void bas(PointF p) { s.basKaldir(p.x, p.y, 45, Surucu.KALEM); }

    private void birak() { bas(new PointF(w * .5f, h * .93f)); }

    /** Her fotoğraf sırayla kalemle seçilir: alttakiler, üstündekilerin altından yeniden çizilir. */
    private void sec(String ne, int[] hangi, Runnable once) {
        int n = 0;
        for (int i : hangi) {
            if (once != null) { birak(); bekle(1200); once.run(); }
            PointF p = yer(i);
            if (p == null) { s.not("foto-gorunmuyor", ne + "-" + i); s.resim("foto-yok-" + ne + "-" + i); continue; }
            t.olc(ne, n++, () -> { bas(p); bekle(izle); });
            s.not("secildi-" + ne + "-" + i, s.var("Kilitle"));
        }
    }

    void kos() {
        hazirla("Foto");
        String galeri = "/data/media/0/Pictures/";
        s.sh("mkdir -p /sdcard/Pictures");
        s.sh("su 0 cp /data/local/tmp/veri/galeri0.jpg /data/local/tmp/veri/galeri1.jpg /data/local/tmp/veri/galeri2.jpg " + galeri);
        s.sh("su 0 chown -R media_rw:media_rw " + galeri);
        s.sh("content call --uri content://media --method scan_volume --arg external_primary");
        int anr0 = anr();
        s.not("bellek-siniri", s.sh("getprop dalvik.vm.heapsize").trim() + " " + s.sh("getprop dalvik.vm.heapgrowthlimit").trim());
        if (ac("Foto") < 0) { s.denetle("foto", "defter-acilir", false); return; }
        bekle(9000);
        s.kistir(w / 2, h * .5f, 200, 290, .3, .3, 0, 0, 500); bekle(5000);
        if (new Araclar(s).sec("Seç") == null) s.not("arac-yok", "Seç");
        birak(); bekle(2500);
        s.resim("foto-acik");
        int[] ilk = s.kucuk(60, 96);
        sec("foto-secme", new int[]{0, 3, 1, 6, 2, 5, 4}, null);
        t.olc("foto-birakma", 0, () -> { birak(); bekle(3000); });
        int[] son = s.kucuk(60, 96);
        s.resim("foto-secildi-birakildi");
        s.denetle("foto", "secip-birakinca-sayfa-ayni", Surucu.fark(ilk, son) < 1.2, "fark", Surucu.fark(ilk, son));

        // Fotoğraf seçici açılınca da olan: uygulama arkada kalır, açtığı resimleri bırakır.
        sec("donunce-foto-secme", new int[]{0, 5, 3, 6}, () -> { s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(2500); s.baslat(false); defterBekle(8000); bekle(1500); });
        birak(); bekle(3000);
        int[] donus = s.kucuk(60, 96);
        s.resim("foto-donuste");
        s.denetle("foto", "arka-plandan-sonra-sayfa-ayni", Surucu.fark(ilk, donus) < 1.2, "fark", Surucu.fark(ilk, donus));

        PointF u = yer(6);
        if (u != null) {
            bas(u); bekle(2500);
            for (int k = 0; k < 4; k++) { int j = k % 2 == 0 ? 1 : -1; t.olc("foto-tasima", k, () -> { s.kaydir(u.x + (j < 0 ? -60 : 0), u.y + (j < 0 ? 80 : 0), u.x + (j < 0 ? 0 : -60), u.y + (j < 0 ? 0 : 80), 900); bekle(1500); }); }
            for (int k = 0; k < 4; k++) { boolean b = k % 2 == 0; t.olc("foto-buyutme", k, () -> { s.kistir(u.x, u.y, b ? 120 : 190, b ? 190 : 120, .3, .3, 0, 0, 1000); bekle(1500); }); }
            Surucu.Dugum d = s.bekle("Diğer", 2000);
            if (d != null) {
                s.dokun(d.x(), d.y());
                long an = android.os.SystemClock.uptimeMillis();
                Surucu.Dugum kop = s.bekle("Resim olarak kopyala", 10000);
                s.not("diger-menusu-ms", android.os.SystemClock.uptimeMillis() - an);
                if (kop != null) t.olc("resim-olarak-kopyala", 0, () -> { s.dokun(kop.x(), kop.y()); bekle(7000); });
                s.denetle("foto", "resim-olarak-kopyalandi", kop != null && s.sh("su 0 ls /data/user/0/" + Surucu.PKT + "/cache/clipboard").contains("capture.png"));
            } else s.dok("diger-yok");
            t.olc("foto-birakma", 1, () -> { birak(); bekle(3000); });
        }
        for (int k = 0; k < 4; k++) { boolean b = k % 2 == 0; t.olc("foto-yakinlastirma", k, () -> { s.kistir(w / 2, h * .5f, b ? 120 : 330, b ? 330 : 120, .3, .3, 0, 0, 900); bekle(2500); }); }
        s.resim("foto-yakinlastirildi");
        // Fotoğraf ekranda 1530 noktadan geniş olunca küçültülmeden açılır (biri 50 MB): hepsi birden bellekte duramaz.
        s.kistir(w * .3f, h * .4f, 100, 340, .3, .3, 0, 0, 900); bekle(7000);
        s.resim("foto-yakinken");
        izle = 9000;
        sec("yakinken-foto-secme", new int[]{3, 6, 2, 5}, null);
        s.resim("foto-yakinken-secildi");
        sec("yakinken-donunce-foto-secme", new int[]{3, 6}, () -> { s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(2500); s.baslat(false); defterBekle(8000); bekle(1500); });
        izle = 3500;
        s.resim("foto-yakinken-son");
        s.kistir(w * .3f, h * .4f, 340, 100, .3, .3, 0, 0, 900); bekle(4000);
        birak(); bekle(3000);
        for (int i = 0; i < 3; i++) galeriden(i);
        s.resim("foto-galeriden-sonra");
        sec("ekleyince-foto-secme", new int[]{0, 3}, null);
        birak(); bekle(4000);
        s.resim("foto-son");
        s.not("bellek-Foto", s.bellek());
        int donma = anr() - anr0;
        s.denetle("foto", "yanit-vermiyor-cikmaz", donma == 0, "kac", donma);
        s.denetle("foto", "ayakta", s.ayakta("foto"));
        kitapligaDon(); bekle(4000);
        if (ac("Foto") >= 0) { bekle(8000); s.resim("foto-yeniden-acildi"); kitapligaDon(); }
    }

    /**
     * Sayfayı kaplayan yedi fotoğraf, ekranda tam boylarının istendiği yakınlıkta: hazır tutulan yere birlikte sığmazlar.
     * Uygulama donmadan seçilebilmeli, sonunda net durmalı.
     */
    void agir() {
        t.defter = "FotoAgir";
        hazirla("FotoAgir");
        int anr0 = anr();
        if (ac("FotoAgir") < 0) { s.denetle("foto", "defter-acilir", false); return; }
        bekle(9000);
        s.kistir(w * .2f, h * .365f, 100, 340, Math.PI / 2, Math.PI / 2, w * .49f, 0, 1000); bekle(12000);
        if (new Araclar(s).sec("Seç") == null) s.not("arac-yok", "Seç");
        bekle(2500);
        s.resim("agir-acik");
        izle = 15000;
        sec("agir-foto-secme", new int[]{0, 3, 6, 1}, null);
        s.resim("agir-secildi");
        s.not("donma-secince", anr() - anr0);
        sec("agir-donunce-foto-secme", new int[]{2, 6}, () -> { s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(2500); s.baslat(false); defterBekle(8000); bekle(1500); });
        s.resim("agir-son");
        s.not("bellek-FotoAgir", s.bellek());
        int donma = anr() - anr0;
        s.denetle("foto", "yanit-vermiyor-cikmaz", donma == 0, "kac", donma);
        s.denetle("foto", "ayakta", s.ayakta("fotoagir"));
    }

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    private void galeriden(int i) {
        s.cubukta("Ekle"); s.dokunAd("Ekle", 1500); bekle(800); s.dokunAd("Resim ekle…", 1500);
        long son = simdi() + 8000;
        while (simdi() < son && bizde()) bekle(200);
        bekle(3000);
        List<Surucu.Dugum> l = new ArrayList<>();
        for (Surucu.Dugum x : s.ekran()) if ((x.ad.startsWith("Photo taken") || x.ad.contains("Fotoğraf çekil") || x.ad.toLowerCase(java.util.Locale.ROOT).contains("fotoğraf")) && x.r.width() > 120 && x.r.height() > 120) l.add(x);
        if (l.isEmpty()) { s.dok("galeri-bos-" + i); for (int g = 0; g < 4 && !bizde(); g++) { s.geri(); bekle(900); } return; }
        Surucu.Dugum d = l.get(Math.min(i, l.size() - 1));
        t.olc("galeriden-ekleme", i, () -> { s.dokun(d.x(), d.y()); bekle(9000); });
        for (int g = 0; g < 4 && !bizde(); g++) { s.geri(); bekle(900); }
        s.not("galeriden-eklendi", i + " " + bizde());
    }
}
