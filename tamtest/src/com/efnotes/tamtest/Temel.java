package com.efnotes.tamtest;

import android.graphics.Rect;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Uygulamanın asıl kullanımı, hareket hareket: açma, kapağı ve sayfayı çevirme, yakınlaştırma, kaydırma, yazma, silme, sticker, kapama.
 * Hareket sürerken ekrana hiç bakılmaz: erişilebilirlik sorgusu uygulamanın ana iş parçacığında çalışır ve ölçümü kirletir.
 */
final class Temel extends Ortak {
    private final Ek ek;
    String defter;

    /** Yalnız düzeneği denemek için: her hareketten bir tane. */
    boolean kisa;

    /** Yalnız sticker: fotoğraf dokulu, 1400 piksellik; koyma, taşıma, büyütme, bırakma, daha çok tekrarla. */
    boolean yalnizSticker;

    /** Yalnız yöntem izleri: ölçüm yapmaz, birkaç dakikada biter. */
    boolean yalnizIz;

    /** Yalnız defter açma: uygulama her seferinde kapatılıp yeniden başlatılır, ardından bir de sıcakken açılır. */
    boolean yalnizAcma;

    /** Masa süsü, keten çubuk ve deniz kalemleri açık; defterlerde kurdele, bant, altın kenar ve spiral. Süssüz hâliyle yan yana ölçülür. */
    boolean suslu;

    Temel(Surucu s) { super(s); ek = new Ek(s); }

    void kos(boolean hepsi) {
        hazirla("Kucuk0", "Yogun");
        if (suslu) { ayarYaz("desk_decor", "coffee", "desk_style", "oak", "toolbar_skin", "linen", "pen_look", "sea"); kopyala("YogunSus", "Yogun"); s.baslat(true); kitaplikBekle(15000); s.durul(4000); }
        boolean foto = yalnizSticker || yalnizIz;
        ek.stickerKur(foto ? 1400 : 1200, foto ? 1000 : 800, foto);
        String a = ajanda();
        List<String> l = new ArrayList<>();
        if (a != null) l.add(a);
        l.add("Yogun");
        if (hepsi) l.add("Kucuk0");
        for (String d : l) {
            defter = d;
            try { tur(); } catch (RuntimeException e) { s.not("tur-yarim-" + d, android.util.Log.getStackTraceString(e)); s.resim("yarim-" + d); s.baslat(true); kitaplikBekle(20000); acik = null; }
            s.denetle("temel", "ayakta-" + d, s.ayakta("temel-" + d));
        }
    }

    /** Hazır ajandayı kullanıcının yaptığı gibi oluşturur; dosyanın adını döndürür. */
    private String ajanda() {
        TreeSet<String> once = dosyalar();
        s.dokunAd("Yeni", 2000); bekle(600); s.dokunAd("Ajanda", 2000); bekle(2500);
        s.dokunAd("Oluştur", 6000);
        s.bekle("Kütüphane", 90000); bekle(5000);
        kitapligaDon(); bekle(2500);
        TreeSet<String> y = dosyalar(); y.removeAll(once);
        s.not("ajanda", String.join(";", y));
        return y.isEmpty() ? null : y.first().replaceAll("\\.\\w+$", "");
    }

    private TreeSet<String> dosyalar() { TreeSet<String> t = new TreeSet<>(); for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.contains(".")) t.add(x.trim()); return t; }

    /** Emülatöre verilmeyen işlemci süresi (ms): açılış sırasında artıyorsa duran uygulama değil makinedir. */
    private long calinan() { String[] a = s.sh("su 0 head -1 /proc/stat").trim().split("\\s+"); return a.length > 8 ? Long.parseLong(a[8]) * 10 : -1; }

    private void acmalar() {
        for (int i = 0; i < 10; i++) for (int sicak = 0; sicak < 2; sicak++) {
            if (sicak == 0) { s.baslat(true); kitaplikBekle(20000); bekle(4000); }
            Surucu.Dugum k = kapak(defter);
            if (k == null) { s.not("kapak-yok", defter); continue; }
            bekle(1500);
            long c = calinan();
            olc(sicak == 0 ? "ilk-acma" : "sicak-acma", i, () -> { s.dokun(k.x(), k.y() - (k.r.height() < 120 ? 150 : 0)); bekle(6500); });
            s.not("calinan-" + (sicak == 0 ? "ilk" : "sicak") + "-" + i, calinan() - c);
            kitapligaDon(); bekle(1500);
        }
    }

    private void tur() {
        if (yalnizAcma) { acmalar(); return; }
        if (yalnizIz) { ac(defter); bekle(2000); panel(false); izler(); kitapligaDon(); bekle(2500); return; }
        if (yalnizSticker) {
            if (ac(defter) < 0) return;
            bekle(2500);
            for (int i = 0; i < 4; i++) { ileri(); bekle(1500); }
            panel(false); bekle(1500);
            stickerlar(6);
            kitapligaDon(); bekle(2500);
            return;
        }
        // Süreyle: dokunuştan araç çubuğu görünene kadar. Burada ekran sorgulanır, o yüzden iş ölçülmez.
        List<Double> ac = new ArrayList<>(), kap = new ArrayList<>();
        for (int i = 0; i < (kisa ? 2 : 12); i++) { double t = ac(defter); if (t < 0) break; ac.add(t); bekle(1500); kap.add((double) kapat()); bekle(900); }
        s.yaz(Surucu.j("tur", "temel-sure", "defter", defter, "acma", seri(ac), "kapama", seri(kap)));

        for (int i = 0; i < (kisa ? 1 : 6); i++) {
            Surucu.Dugum k = kapak(defter);
            if (k == null) break;
            bekle(1500);
            olc("acma", i, () -> { s.dokun(k.x(), k.y() - (k.r.height() < 120 ? 150 : 0)); bekle(6500); });
            if (i % 2 == 0) olc("acilinca-ilk-cevirme", i, () -> { ileri(); bekle(1800); });
            Surucu.Dugum d = s.bekle("Kütüphane", 4000);
            if (d == null) { s.not("acilmadi", defter); kitapligaDon(); continue; }
            bekle(700);
            olc("kapama", i, () -> { s.dokun(d.x(), d.y()); bekle(2500); });
            kitapligaDon(); bekle(900);
        }

        if (ac(defter) < 0) return;
        bekle(2500);
        for (int i = 0; i < 4; i++) { ileri(); bekle(1500); }
        panel(false); bekle(1500);
        for (int i = 0; i < 10; i++) { int j = i; olc("cevirme", i, () -> { if (j < 6) ileri(); else geriSayfa(); bekle(1500); }); }
        for (int i = 0; i < 6; i++) { int j = i; olc("yavas-cevirme", i, () -> { if (j % 2 == 0) s.kaydir(w * .85f, h * .6f, w * .15f, h * .5f, 1300); else s.kaydir(w * .15f, h * .6f, w * .85f, h * .5f, 1300); bekle(1300); }); }
        for (int i = 0; i < 3; i++) olc("hizli-cevirme", i, () -> { for (int k = 0; k < 6; k++) { ileri(); bekle(170); } bekle(1700); });
        for (int i = 0; i < 2; i++) olc("hizli-geri-cevirme", i, () -> { for (int k = 0; k < 6; k++) { geriSayfa(); bekle(170); } bekle(1700); });
        bekle(1500);

        for (int i = 0; i < 6; i++) olc("yakinlastirma", i, () -> { s.kistir(w / 2, h * .5f, 90, 330, .3, .3, 20, 30, 1000); s.kistir(w / 2, h * .5f, 330, 90, .3, .3, -20, -30, 1000); bekle(900); });
        for (int i = 0; i < 6; i++) olc("cift-dokunus", i, () -> { s.ciftDokun(w * .62f, h * .45f); bekle(1500); });
        sigdir(); yakin(); bekle(1500);
        for (int i = 0; i < 8; i++) { int j = i % 2 == 0 ? 1 : -1; olc("kaydirma", i, () -> { s.kaydir(w * (.5f + .3f * j), h * (.5f + .25f * j), w * (.5f - .3f * j), h * (.5f - .25f * j), 900); bekle(900); }); }
        for (int i = 0; i < 6; i++) { int j = i % 2 == 0 ? 1 : -1; olc("firlatma", i, () -> { s.kaydir(w * .5f, h * (.5f + .2f * j), w * .5f, h * (.5f - .2f * j), 110); bekle(1600); }); }

        Araclar arac = new Araclar(s);
        sigdir(); yakin(); bekle(900); arac.sec("Kalem"); bekle(700);
        for (int i = 0; i < 6; i++) { int j = i; olc("yakinken-yazma", i, () -> { yaz(6, w * .3f, h * (.3f + .07f * j)); bekle(300); }); }
        sigdir(); bekle(900);
        for (int i = 0; i < 8; i++) { int j = i; olc("yazma", i, () -> { yaz(6, w * .56f, h * (.25f + .06f * j)); bekle(300); }); }
        for (int i = 0; i < 4; i++) { int j = i; olc("uzun-cizgi", i, () -> { s.kalem(sarmal(w * .74f, h * (.35f + .1f * j), 90, 8), 2600); bekle(500); }); }
        // Yazı durduktan 1,2 sn sonra defter diske iner; o sırada sayfa kaydırılır.
        for (int i = 0; i < 4; i++) { int j = i; olc("kaydederken", i, () -> { yaz(2, w * .1f, h * (.3f + .08f * j)); for (int k = 0; k < 4; k++) { s.kistir(w / 2, h * .5f, 100, 240, .3, .3, 0, 0, 400); s.kistir(w / 2, h * .5f, 240, 100, .3, .3, 0, 0, 400); } bekle(900); }); }
        olc("araliksiz-yazma", 0, () -> { for (int k = 0; k < 8; k++) yaz(6, w * .1f, h * (.25f + .06f * k)); bekle(1500); });
        bekle(2500); sigdir(); bekle(900);

        arac.sec("Silgi"); bekle(700);
        for (int i = 0; i < 6; i++) {
            int j = i;
            olc("silme", i, () -> { float y = h * (.27f + .08f * j); s.kalem(new float[][]{{w * .55f, y}, {w * .95f, y + 20}, {w * .55f, y + 40}, {w * .95f, y + 60}}, 1100); bekle(500); });
        }
        Surucu.Dugum g = s.bul("Geri al");
        if (g != null) for (int i = 0; i < 4; i++) olc("geri-al", i, () -> { s.dokun(g.x(), g.y()); bekle(700); });
        arac.sec("Kalem"); bekle(500);

        stickerlar(kisa ? 1 : 3);
        s.resim("son-" + defter);
        if (!kisa) izler();
        s.not("bellek-" + defter, s.bellek());
        kitapligaDon(); bekle(2500);
    }

    private void stickerlar(int tekrar) {
        int kondu = 0;
        for (int i = 0; i < tekrar; i++) {
            Surucu.Dugum c = ek.stickerAra();
            if (c == null) { s.not("sticker-bulunamadi", defter); break; }
            bekle(900);
            olc("sticker-koyma", i, () -> { s.dokun(c.x(), c.y()); bekle(2600); });
            Rect m = ek.durgunMagenta(8000);
            if (m == null) { s.not("sticker-konmadi", i); s.resim("sticker-konmadi-" + i); break; }
            kondu++;
            if (i == 0) s.resim("sticker-" + defter);
            for (int k = 0; k < 4; k++) {
                Rect q = ek.durgunMagenta(3000);
                if (q == null) break;
                float y = q.centerY() > h * .5f ? -170 : 170, x = q.centerX() > w * .5f ? -90 : 90;
                olc("sticker-tasima", i * 4 + k, () -> { s.kaydir(q.centerX(), q.centerY(), q.centerX() + x, q.centerY() + y, 1000); bekle(700); });
            }
            for (int k = 0; k < 4; k++) {
                Rect q = ek.durgunMagenta(3000);
                if (q == null) break;
                boolean buyut = k % 2 == 0;
                olc("sticker-buyutme-dondurme", i * 4 + k, () -> { s.kistir(q.centerX(), q.centerY(), buyut ? 70 : 125, buyut ? 125 : 70, 0, buyut ? 1.2 : -1.2, 0, 0, 1100); bekle(700); });
            }
            Rect q = ek.durgunMagenta(3000);
            // Kalan sticker sonrakiyle karışmasın diye her biri başka yaprağa.
            olc("sticker-birakma", i, () -> { s.dokun(w * .5f, h * .9f); bekle(900); });
            if (q != null && i < tekrar - 1) { ileri(); bekle(1800); }
        }
        s.not("sticker-sayisi", kondu);
        sigdir(); bekle(900);
        for (int i = 0; i < 6; i++) { int j = i; olc("stickerli-cevirme", i, () -> { if (j % 2 == 0) geriSayfa(); else ileri(); bekle(1500); }); }
    }

    private int izNo;

    /** En ağır hareketlerin yöntem izi: süreleri şişirir, o yüzden ölçümden ayrı ve en sonda; işin hangi yöntemde geçtiğini söyler. */
    private void izler() {
        kitapligaDon(); bekle(2500);
        Surucu.Dugum k = kapak(defter);
        if (k == null) return;
        bekle(1500);
        iz("acma", () -> { s.dokun(k.x(), k.y() - (k.r.height() < 120 ? 150 : 0)); bekle(7000); });
        ileri(); bekle(2500);
        iz("hizli-geri-cevirme", () -> { for (int i = 0; i < 4; i++) { ileri(); bekle(170); } for (int i = 0; i < 4; i++) { geriSayfa(); bekle(170); } bekle(1500); });
        iz("cevirme", () -> { for (int i = 0; i < 4; i++) { ileri(); bekle(1800); } });
        iz("cift-dokunus", () -> { for (int i = 0; i < 4; i++) { s.ciftDokun(w * .62f, h * .45f); bekle(2000); } });
        sigdir(); yakin(); bekle(1500);
        iz("kaydirma", () -> { for (int i = 0; i < 4; i++) { int j = i % 2 == 0 ? 1 : -1; s.kaydir(w * (.5f + .3f * j), h * (.5f + .25f * j), w * (.5f - .3f * j), h * (.5f - .25f * j), 900); bekle(1500); } });
        sigdir(); bekle(1500);
        new Araclar(s).sec("Kalem"); bekle(700);
        iz("kaydederken", () -> { for (int i = 0; i < 2; i++) { yaz(2, w * .1f, h * (.5f + .08f * i)); bekle(4000); } });
        iz("araliksiz-yazma", () -> { for (int i = 0; i < 6; i++) yaz(6, w * .56f, h * (.25f + .06f * i)); bekle(1500); });
        Surucu.Dugum c = ek.stickerAra();
        if (c == null) return;
        bekle(900); iz("sticker-koyma", () -> { s.dokun(c.x(), c.y()); bekle(3000); });
        Rect q = ek.durgunMagenta(5000);
        if (q == null) return;
        iz("sticker-buyutme", () -> { for (int n = 0; n < 4; n++) { boolean b = n % 2 == 0; s.kistir(q.centerX(), q.centerY(), b ? 70 : 125, b ? 125 : 70, 0, 0, 0, 0, 1100); bekle(900); } });
        iz("sticker-birakma", () -> { s.dokun(w * .5f, h * .9f); bekle(1500); });
    }

    private void iz(String ad, Runnable is) {
        String f = "/data/local/tmp/" + ad + ".trace";
        s.sh("su 0 am profile start --sampling 500 " + Surucu.PKT + " " + f);
        bekle(500);
        is.run();
        s.sh("su 0 am profile stop " + Surucu.PKT); bekle(3000);
        s.sh("su 0 cp " + f + " /data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/" + String.format("%02d", izNo++) + "-" + ad + ".trace");
    }

    private static float[][] sarmal(float x, float y, float r, int tur) {
        float[][] p = new float[tur * 16][];
        for (int i = 0; i < p.length; i++) { double a = i * Math.PI / 8; float k = r * (.25f + .75f * i / p.length); p[i] = new float[]{x + (float) Math.cos(a) * k, y + (float) Math.sin(a) * k * .7f}; }
        return p;
    }

    /** Tek hareketi çekirdek iziyle ölçer; kare ve kare dışı işler ayrı yazılır. */
    void olc(String ne, int i, Runnable is) {
        if (kisa && i > 0) return;
        boolean izlek = ne.endsWith("acma") || ne.equals("kaydederken");
        Cekirdek.basla(s);
        bekle(150);
        String an = String.format(java.util.Locale.ROOT, "%.3f", System.currentTimeMillis() / 1000.0);
        long t0 = simdi();
        is.run();
        long sure = simdi() - t0;
        Cekirdek c = Cekirdek.bitir(s, izlek ? t0 : 0);
        List<Double> k = new ArrayList<>();
        int y8 = 0, y16 = 0, y33 = 0;
        Cekirdek.Dilim en = null;
        for (Cekirdek.Dilim d : c.kareler) { k.add(d.is); if (d.is > 8) y8++; if (d.is > 16.7) y16++; if (d.is > 33.4) y33++; if (en == null || d.is > en.is) en = d; }
        Cekirdek.Mesgul mu = null; double disi = 0; int d16 = 0;
        for (Cekirdek.Mesgul m : c.mesgul) { double x = Cekirdek.kareDisi(m); if (x > 16.7) d16++; if (x > disi) { disi = x; mu = m; } }
        s.yaz(Surucu.j("tur", "temel", "defter", defter, "islem", ne, "i", i, "sure", sure, "satir", c.satir, "toplam", yuv(c.toplam), "kare", seri(k), "y8", y8, "y16", y16, "y33", y33, "disi", yuv(disi), "disi16", d16,
            "enKare", en == null ? "" : en.agir(1.5, 7), "enKareAn", en == null ? -1 : Math.round(en.bas - t0), "enDisi", mu == null || disi < 5 ? "" : Cekirdek.anlat(mu, 1.5), "disiAn", mu == null ? -1 : Math.round(mu.bas - t0),
            "izlek", c.izlekYaz(), "gunluk", izlek || ne.contains("yazma") ? s.sh("logcat -d -v time -T " + an + " -s xnotes.save:I").replaceAll("(?m)^-----.*\n", "").trim() : ""));
    }

    private static double yuv(double d) { return Math.round(d * 10) / 10.0; }
}
