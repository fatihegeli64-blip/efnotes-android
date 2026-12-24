package com.efnotes.tamtest;

import android.graphics.Bitmap;
import java.util.ArrayList;
import java.util.List;

/** Ayar sayfalarının ilk açılışı ve seçimlerin parmak kalktıktan kaç ms sonra ekrana yansıdığı; istenirse yöntem iziyle. */
final class Secim extends Ortak {
    Secim(Surucu s) { super(s); }

    private final Ayarlar a = new Ayarlar(s);
    private int izNo;

    private void izBasla(String ad) { s.sh("su 0 am profile start --sampling 1000 " + Surucu.PKT + " /data/local/tmp/" + ad + ".trace"); bekle(500); }

    private void izBitir(String ad) {
        s.sh("su 0 am profile stop " + Surucu.PKT); bekle(2500);
        s.sh("su 0 cp /data/local/tmp/" + ad + ".trace /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/" + String.format("%02d", izNo++) + "-" + ad + ".trace");
    }

    /** Uygulama yeni başlamış, Ayarlar listesi açık ve duruyor. */
    private void sifirdan(boolean defterden) {
        s.baslat(true); kitaplikBekle(15000); bekle(900);
        if (defterden) { ac("Kucuk0"); bekle(1500); kitapligaDon(); bekle(900); }
        a.ayarlaraGit(); bekle(700); s.durul(3000);
    }

    private double acilis(String sayfa, String hal) {
        s.kareSifirla();
        boolean oldu = a.sayfayaDokun(sayfa);
        long t = s.sonDokunus;
        bekle(1500);
        Surucu.Kare k = s.kareOku();
        s.not("sayfa-acilis", Surucu.j("sayfa", sayfa, "hal", hal, "acildi", oldu, "uiEn", k.uiEn, "uiOrt", k.uiOrt, "kare", k.kare, "tumOrt", k.tumOrt, "uzunlar", k.uzunlar(t)));
        return k.uiEn;
    }

    /** Parça [d]'nin üst kenarına yakın dolgusu: ortalama renk. */
    private static double[] renk(Bitmap b, Surucu.Dugum d) {
        int x = d.r.left + d.r.width() / 5, y = d.r.top + d.r.height() / 6, n = Math.max(2, d.r.height() / 8);
        double[] o = new double[3];
        for (int i = 0; i < n * n; i++) { int p = b.getPixel(x + i % n, y + i / n); o[0] += p >> 16 & 255; o[1] += p >> 8 & 255; o[2] += p & 255; }
        for (int i = 0; i < 3; i++) o[i] /= n * n;
        return o;
    }

    private static double uzak(double[] p, double[] q) { return Math.max(Math.abs(p[0] - q[0]), Math.max(Math.abs(p[1] - q[1]), Math.abs(p[2] - q[2]))); }

    /** [d]'ye dokunur; parmak kalkınca kaç ms sonra ekranda ilk değişiklik göründü ve kaç ms sonra yerine oturdu. */
    private void sec(String ne, Surucu.Dugum d, String hal, boolean iz) {
        s.durul(2500);
        if (iz) izBasla(ne);
        s.kareSifirla();
        Bitmap b = s.tamResim();
        if (b == null) return;
        double[] ilk = renk(b, d); b.recycle();
        s.dokun(d.x(), d.y());
        long t = s.sonDokunus;
        List<long[]> an = new ArrayList<>();
        List<double[]> r = new ArrayList<>();
        // Yavaş kalan makinede ekran görüntüsü bir süre alınamayabilir; en az bir tane beklenir.
        while (simdi() - t < (iz ? 3500 : 2600) || (r.isEmpty() && simdi() - t < 20000)) {
            long q = simdi();
            b = s.tamResim();
            if (b == null) continue;
            an.add(new long[]{q - t, simdi() - t}); r.add(renk(b, d)); b.recycle();
        }
        if (r.isEmpty()) { s.not("resim-alinamadi", ne); if (iz) izBitir(ne); return; }
        Surucu.Kare k = s.kareOku();
        double[] son = r.get(r.size() - 1);
        long gorundu = -1, oturdu = -1;
        for (int i = 0; i < r.size(); i++) {
            if (gorundu < 0 && uzak(r.get(i), ilk) > 2.5) gorundu = an.get(i)[0];
            if (uzak(r.get(i), son) > 2.5) oturdu = -1; else if (oturdu < 0) oturdu = an.get(i)[0];
        }
        s.not("secim", Surucu.j("ne", ne, "hal", hal, "gorunduMs", gorundu, "oturduMs", oturdu, "resimArasi", an.size() > 1 ? (an.get(an.size() - 1)[0] - an.get(0)[0]) / (an.size() - 1) : 0,
            "uiEn", k.uiEn, "kare", k.kare, "tumOrt", k.tumOrt, "uzunlar", k.uzunlar(t)));
        if (iz) izBitir(ne);
    }

    /** Resim almadan: yalnız uygulamanın kare başına işi ve karenin ekrana kaç ms'de vardığı. */
    private void secSade(String ne, Surucu.Dugum d, String hal, int tur) {
        s.durul(2500); bekle(300);
        s.kareSifirla();
        s.dokun(d.x(), d.y());
        long t = s.sonDokunus;
        bekle(1800);
        Surucu.Kare k = s.kareOku();
        s.not("secim-sade", Surucu.j("ne", ne, "hal", hal, "tur", tur, "uiEn", k.uiEn, "uiOrt", k.uiOrt, "kare", k.kare, "tumOrt", k.tumOrt, "ilkler", k.ilkler(t, 5), "uzunlar", k.uzunlar(t)));
    }

    private void sade(String hal, int tur) {
        acilis("Görünüm", hal);
        s.durul(2500);
        List<Surucu.Dugum> l = s.ekran();
        for (int i = 0; i < tur; i++) for (String x : new String[]{"Keskin", "Yumuşak", "Yuvarlak", "Koyu", "Tam siyah", "Açık", "Keten", "Gece", "Düz"}) {
            Surucu.Dugum d = Surucu.bul(l, x);
            if (d == null) s.not("bulunamadi", x); else secSade(x, d, hal, i);
        }
    }

    private void secimler(String hal, int tur, boolean iz) {
        acilis("Görünüm", hal);
        s.durul(2500);
        String[] ad = {"Keskin", "Yumuşak", "Yuvarlak", "Koyu", "Tam siyah", "Açık", "Keten", "Gece", "Düz"};
        List<Surucu.Dugum> l = s.ekran();
        for (int i = 0; i < tur; i++) for (String x : ad) {
            if (iz && !x.equals("Yumuşak") && !x.equals("Koyu") && !x.equals("Açık") && !x.equals("Keten")) continue;
            Surucu.Dugum d = Surucu.bul(l, x);
            if (d == null) { s.not("bulunamadi", x); continue; }
            sec(x, d, hal, iz);
        }
        s.resim("secim-" + hal);
    }

    void kos(boolean iz) {
        hazirla("Kucuk0", "Kucuk1");
        ayarYaz("desk_style", "plain", "ui_appearance", "light", "corner_style", "rounded", "liquid_glass", false);
        String[] sayfa = {"Araç çubuğu", "Görünüm", "Kalem", "Defterler", "Dokunma ve tuşlar"};
        // Her ölçüm yeni başlatılmış uygulamada: ilk açılış.
        for (int tur = 0; tur < 4; tur++) for (int i = 0; i < sayfa.length; i++) {
            String p = sayfa[(i + tur) % sayfa.length];
            sifirdan(tur == 3);
            acilis(p, tur == 3 ? "ilk-defterden" : "ilk");
            if (tur < 2) { s.geri(); bekle(800); s.durul(2000); acilis(p, "ikinci"); }
        }
        if (!iz) {
            for (int i = 0; i < 3; i++) { sifirdan(false); sade("kitaplik", 2); sifirdan(true); sade("defterden", 2); }
            return;
        }
        for (int i = 0; i < 2; i++) { sifirdan(false); izBasla("arac-cubugu"); acilis("Araç çubuğu", "iz"); izBitir("arac-cubugu"); }
        sifirdan(false); secimler("kitaplik", 2, false);
        sifirdan(true); secimler("defterden", 2, false);
        sifirdan(true); secimler("iz", 2, true);
    }
}
