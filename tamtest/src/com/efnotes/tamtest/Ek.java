package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.os.SystemClock;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/** Envanterde olup öteki işlerin yalnız açıp geçtiği özellikler: sticker'ın kendisi, kilit, Boşluk, Alıntı, Cetvel, çubuğu katlama, resim ve PDF ekleme. */
final class Ek extends Ortak {
    Ek(Surucu s) { super(s); }

    static final String K = "Kucuk0", B = "ek";
    static final String STAMPS = "/data/user/0/" + Surucu.PKT + "/files/stamps";

    private boolean de(String ad, boolean tamam, Object... ek) { return s.denetle(B, ad, tamam, ek); }

    void kos() {
        hazirla(K, "Kucuk1");
        stickerKur();
        bolum("silgide-sticker", this::silgideSticker);
        bolum("sticker", this::sticker);
        bolum("yakinda-sticker", this::yakinda);
        bolum("bosluk", this::bosluk);
        bolum("alinti", this::alinti);
        bolum("cetvel", this::cetvel);
        bolum("katla", this::katla);
        bolum("resim", this::resimEkle);
        bolum("pdf", this::pdf);
        bolum("pdf-kaydet", this::pdfKaydet);
    }

    /** Yalnız iki soru: seçili sticker hangi araçta parmakla tutulur, Kilitle tek başına dosyaya iner mi. */
    void kanit() {
        hazirla(K, "Kucuk1");
        stickerKur();
        bolum("tutma", this::tutma);
        bolum("kilit", this::kilitKaydi);
    }

    /** Seçimin kenar işaretleri: kenarından kısalıp uzar (oranı değişir), köşesinden oranıyla büyür; tuvalde yazı seçiliyken de. */
    void kenar() {
        hazirla(K, "Kucuk1");
        stickerKur();
        bolum("kenar", this::kenarDefter);
        bolum("kenar-tuval", this::kenarTuval);
    }

    private void kenarDefter() {
        defterAc();
        new Araclar(s).sec("Kalem");
        boolean kondu = stickerKoy();
        Rect m = durgunMagenta(3000);
        de("kenar-sticker-kondu", kondu && m != null && s.var("Kilitle"), "ekranda", String.valueOf(m));
        if (m == null) return;
        // Sticker iki sayfanın arasına konur, öteki sayfaya taşan yanı görünmez: kenarı ekranda ölçülebilsin diye önce sayfanın ortasına.
        s.kaydir(m.centerX(), m.centerY(), w * .25f, m.centerY(), 500); bekle(900);
        s.resim("kenar-secili");
        String[] ad = {"sag", "sol", "ust", "alt"};
        for (int tip : new int[]{Surucu.PARMAK, Surucu.KALEM}) for (int y = 0; y < 4; y++) for (int kac : new int[]{70, -35}) {
            Rect q = magenta(); double[] k0 = son();
            if (q == null || k0 == null) break;
            float x1 = y == 0 ? q.right : y == 1 ? q.left : q.centerX(), y1 = y == 2 ? q.top : y == 3 ? q.bottom : q.centerY();
            float dx = y == 0 ? kac : y == 1 ? -kac : 0, dy = y == 2 ? -kac : y == 3 ? kac : 0;
            s.yol(new float[][]{{x1, y1}, {x1 + dx, y1 + dy}}, 500, tip, 0); bekle(900);
            double[] k1 = son(); Rect q1 = magenta();
            boolean yatay = y < 2;
            int e0 = yatay ? q.width() : q.height(), e1 = q1 == null ? 0 : yatay ? q1.width() : q1.height();
            int o0 = yatay ? q.height() : q.width(), o1 = q1 == null ? 0 : yatay ? q1.height() : q1.width();
            de("kenar-" + ad[y] + (kac > 0 ? "-uzar-" : "-kisalir-") + (tip == Surucu.KALEM ? "kalem" : "parmak"),
                k1 != null && Math.abs(e1 - e0 - kac) < 16 && Math.abs(o1 - o0) < 6 && Math.abs(k1[yatay ? 3 : 2] - k0[yatay ? 3 : 2]) < .6, "once", yaz(k0), "sonra", yaz(k1), "ekran", q + " → " + q1);
            if (y == 0 && kac > 0) s.resim("kenar-uzadi-" + (tip == Surucu.KALEM ? "kalem" : "parmak"));
        }
        Rect q = magenta(); double[] k0 = son();
        if (q == null || k0 == null) return;
        s.kaydir(q.right, q.bottom, q.right + 60, q.bottom + 60f * q.height() / q.width(), 500); bekle(900);
        double[] k1 = son();
        de("koseden-orani-kalir", k1 != null && k1[2] > k0[2] * 1.1 && Math.abs(k1[2] / k1[3] - k0[2] / k0[3]) < .01, "once", yaz(k0), "sonra", yaz(k1));
        Rect r = magenta(); k0 = son();
        if (r != null) { s.kaydir(r.centerX(), r.centerY(), r.centerX() - 60, r.centerY() + 80, 500); bekle(900); k1 = son();
            de("ortasindan-tasinir", k1 != null && k0 != null && Math.abs(k1[2] - k0[2]) < .6 && Math.abs(k1[3] - k0[3]) < .6 && k1[1] > k0[1] + 30, "once", yaz(k0), "sonra", yaz(k1)); }
        s.resim("kenar-son");
    }

    private void kenarTuval() {
        if (new Tasarim(s).tuvalAc() == null) { de("tuval-acilir", false); return; }
        bekle(1500);
        new Araclar(s).sec("Kalem"); bekle(500);
        float x0 = w * .25f, x1 = w * .55f, y0 = h * .36f, y1 = h * .48f;
        for (int i = 0; i < 5; i++) { float x = x0 + (x1 - x0) * i / 5f; s.kalem(new float[][]{{x, y1}, {x + (x1 - x0) / 10f, y0}, {x + (x1 - x0) / 5f, y1}}, 500); bekle(200); }
        new Araclar(s).sec("Kement"); bekle(500);
        float p = 50;
        s.kalem(new float[][]{{x0 - p, y0 - p}, {x1 + p, y0 - p}, {x1 + p, y1 + p}, {x0 - p, y1 + p}, {x0 - p, y0 - p}}, 1200); bekle(1200);
        boolean secili = s.var("Kilitle") || s.var("Sil") || s.var("Kopyala");
        s.resim("tuval-kenar-secili");
        int[] once = sayfaResmi();
        s.kalem(new float[][]{{x1, (y0 + y1) / 2}, {x1 + 140, (y0 + y1) / 2}}, 600); bekle(1200);
        s.resim("tuval-kenar-uzadi");
        de("tuvalde-kenardan-uzar", secili && Surucu.fark(once, sayfaResmi()) > .002, "secili", secili, "fark", Surucu.fark(once, sayfaResmi()));
    }

    /** Sıfırdan açılan uygulamada ilk sürükleme: sticker konur konmaz parmakla tutulur; hareketin ortası da görüntülenir. */
    void ilkSurukleme() {
        hazirla(K, "Kucuk1");
        stickerKur();
        for (int i = 0; i < 8; i++) {
            String arac = i % 2 == 0 ? "Kaydır" : "Kalem";
            s.sh("am force-stop " + Surucu.PKT); bekle(700);
            s.baslat(false); acik = null; kitaplikBekle(20000); bekle(1200);
            defterAc();
            new Araclar(s).sec(arac);
            Rect kalan = magenta();
            if (kalan != null) { sec(kalan, arac); s.dokunAd("Sil", 1500); bekle(1500); }
            if (!stickerKoy()) { de("ilk-kondu-" + i, false); continue; }
            Rect m = magenta();
            if (m == null) { de("ilk-kondu-" + i, false, "ekranda", "yok"); continue; }
            Rect[] orta = new Rect[1];
            int tur = i;
            // Önce sol sayfada kalır, sonra sağ sayfaya geçer: çevrilen yaprağın üstünde de denensin.
            int yana = i % 4 < 2 ? -60 : 220;
            s.kalkmadan = () -> { orta[0] = magenta(); s.resim("ilk-orta-" + tur); };
            s.kaydir(m.centerX(), m.centerY(), m.centerX() + yana, m.centerY() + 150, 500);
            String yol = s.sonYol;
            bekle(1500);
            Rect m2 = durgunMagenta(4000);
            de("ilk-surukleme-" + arac + "-" + i, m2 != null && Math.abs(m2.centerY() - m.centerY() - 150) < 40 && Math.abs(m2.centerX() - m.centerX() - yana) < 40, "yol", yol, "secili", s.var("Kilitle"),
                    "ekranda", String.valueOf(m), "ortada", String.valueOf(orta[0]), "sonunda", String.valueOf(m2));
            if (m2 == null) continue;
            if (i < 4) seciliyken(m2, arac + "-" + i);
            if (i < 2) kayanDokunus(m2, arac + "-" + i);
            Rect q = durgunMagenta(3000);
            if (q != null && !s.var("Kilitle")) sec(q, "Kalem");
            s.dokunAd("Sil", 1500); bekle(1500);
        }
    }

    /** Sticker seçiliyken sayfa boş yerinden çekilir, bırakılır, sonra çevrilip geri gelinir. */
    private void seciliyken(Rect m, String ad) {
        new Araclar(s).sec("Kaydır"); bekle(600);
        sec(m, "Kaydır");
        Rect once = durgunMagenta(3000);
        boolean menuOnce = s.var("Kilitle");
        Rect[] orta = new Rect[1];
        boolean[] menu = new boolean[1];
        float x = w * .92f, y = h * .70f;
        s.kalkmadan = () -> { bekle(600); orta[0] = magenta(); menu[0] = s.var("Kilitle"); s.resim("secili-cekme-" + ad); };
        // Yavaş ve kısa: bırakınca sayfa geri döner.
        s.kaydir(x, y, x - 70, y, 700);
        bekle(1500);
        Rect sonra = durgunMagenta(3000);
        boolean menuSonra = s.var("Kilitle");
        de("cekilirken-sticker-gorunur-" + ad, once != null && menuOnce && orta[0] != null && Math.abs(orta[0].width() - once.width()) < 12, "once", String.valueOf(once), "ortada", String.valueOf(orta[0]), "seciliydi", menuOnce);
        de("cekilirken-menu-havada-kalmaz-" + ad, menuOnce && !menu[0], "ortada", menu[0]);
        de("birakinca-yerinde-" + ad, sonra != null && once != null && Math.abs(sonra.centerX() - once.centerX()) < 6 && Math.abs(sonra.centerY() - once.centerY()) < 6 && menuSonra, "once", String.valueOf(once), "sonra", String.valueOf(sonra), "menu", menuSonra);
        s.kaydir(w * .92f, y, w * .2f, y, 350); bekle(3000);
        Rect oteki = durgunMagenta(3000);
        boolean menuOteki = s.var("Kilitle");
        s.resim("secili-cevrildi-" + ad);
        de("cevrilince-menu-kalmaz-" + ad, oteki == null && !menuOteki, "magenta", String.valueOf(oteki), "menu", menuOteki);
        s.kaydir(w * .1f, y, w * .85f, y, 350); bekle(3000);
        Rect geri = durgunMagenta(3000);
        de("geri-donunce-yerinde-" + ad, geri != null && once != null && Math.abs(geri.centerX() - once.centerX()) < 6 && Math.abs(geri.centerY() - once.centerY()) < 6 && !s.var("Kilitle"), "once", String.valueOf(once), "sonra", String.valueOf(geri), "secili", s.var("Kilitle"));
        s.resim("secili-geri-" + ad);
    }

    /** Gerçek parmak hiç kıpırdamadan dokunmaz: seçimi kaldıran dokunuş ve çift dokunuşun ikincisi birkaç piksel kayar. */
    private void kayanDokunus(Rect m, String ad) {
        sec(durgunMagenta(3000) == null ? m : durgunMagenta(3000), "Kaydır");
        boolean secili = s.var("Kilitle");
        float x = w * .92f, y = h * .70f;
        s.kaydir(x, y, x - 4, y, 60); bekle(1500);
        boolean kalkti = !s.var("Kilitle");
        // Çekili kalan sayfa beklemekle düzelmez, ancak yeni bir dokunuşla döner. Dönmekte olan ise yavaş emülatörde birkaç
        // saniye sürebilir: dokunmadan 5 saniye bakılır, sonuncusu dokunuştan sonraki görüntünün aynısı olmalıdır.
        List<int[]> bakis = new ArrayList<>();
        for (int i = 0; i < 4; i++) { bakis.add(sayfaResmi()); s.resim("kaymis-" + ad + "-" + i); if (i < 3) bekle(1200); }
        s.dokun(x, y); bekle(1500);
        int[] durgun = sayfaResmi();
        StringBuilder farklar = new StringBuilder();
        for (int[] b : bakis) farklar.append(String.format(java.util.Locale.US, "%.3f ", Surucu.fark(b, durgun)));
        double f = Surucu.fark(bakis.get(bakis.size() - 1), durgun);
        de("kayan-dokunusta-sayfa-cekili-kalmaz-" + ad, secili && kalkti && f < .005, "seciliydi", secili, "kalkti", kalkti, "fark", f, "bakislar", farklar.toString().trim());
        s.resim("kayan-dokunus-" + ad);
        int[] once = sayfaResmi();
        String yakin = cift(once, true, () -> { s.dokun(x - 60, y); SystemClock.sleep(60); s.kaydir(x - 60, y, x - 64, y, 40); });
        s.resim("kayan-cift-dokunus-" + ad);
        String uzak = cift(once, false, () -> s.ciftDokun(w / 2, h * .5f));
        de("kayan-cift-dokunus-yakinlastirir-" + ad, yakin.endsWith("oldu") && uzak.endsWith("oldu"), "yakinlasma", yakin, "donus", uzak);
    }

    /**
     * Çift dokunuş, süresiyle: yavaş emülatörde iki dokunuşun arası uygulamanın çift saydığı 300 ms'yi aşabilir, o zaman
     * yenilenir. Yeterince hızlı olan ilk dokunuş ise tutmalıdır.
     */
    private String cift(int[] once, boolean degismeli, Runnable dokunus) {
        StringBuilder iz = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            long t = SystemClock.uptimeMillis();
            dokunus.run();
            long ms = SystemClock.uptimeMillis() - t;
            // Yavaş emülatörde yakınlaşma ekrana saniyeler sonra düşebilir: beklenen görüntü gelene kadar bakılır.
            double f = -1;
            for (int k = 0; k < 10; k++) { bekle(600); f = Surucu.fark(once, sayfaResmi()); if (degismeli ? f > 2 : f < 1.5) break; }
            iz.append(ms).append(" ms fark ").append(String.format(java.util.Locale.US, "%.2f", f));
            if (degismeli ? f > 2 : f < 1.5) return iz.append(" oldu").toString();
            if (ms < 280) return iz.append(" olmadi").toString();
            iz.append(" yavas; ");
        }
        return iz.append("denenemedi").toString();
    }

    private void tutma() {
        for (String arac : new String[]{"Kaydır", "Kalem", "Kaydır", "Kalem"}) {
            defterAc();
            new Araclar(s).sec(arac);
            int n = resimler().size();
            if (!stickerKoy()) { de("kondu-" + arac, false); continue; }
            Rect m = magenta(); double[] a = son();
            if (m == null || a == null || resimler().size() != n + 1) { de("kondu-" + arac, false, "ekranda", String.valueOf(m)); continue; }
            s.resim("tutma-" + arac);
            s.kaydir(m.centerX(), m.centerY(), m.centerX() - 60, m.centerY() + 150, 500); bekle(900);
            double[] b = son(); Rect m2 = magenta();
            de("govdeden-tasinir-" + arac, b != null && Math.abs(b[1] - a[1]) > 80, "secili", s.var("Kilitle"), "once", yaz(a), "sonra", yaz(b));
            if (m2 == null) continue;
            s.kaydir(m2.right, m2.bottom, m2.right + 70, m2.bottom + 47, 500); bekle(900);
            double[] c = son(); Rect m3 = magenta();
            de("koseden-buyur-" + arac, c != null && c[2] > b[2] * 1.2, "secili", s.var("Kilitle"), "once", yaz(b), "sonra", yaz(c));
            if (m3 == null) continue;
            s.kaydir(m3.left + m3.width() * .25f, m3.bottom + 24, m3.left + m3.width() * .25f, m3.bottom - 126, 500); bekle(900);
            double[] d = son();
            de("yanindan-tasinir-" + arac, d != null && Math.abs(d[1] - c[1]) > 80 && Math.abs(d[2] - c[2]) < 2, "secili", s.var("Kilitle"), "once", yaz(c), "sonra", yaz(d));
            s.resim("tutma-son-" + arac);
            Rect m4 = magenta();
            if (!s.var("Kilitle") && m4 != null) sec(m4, "Kalem");
            s.dokunAd("Sil", 1500); bekle(700);
            if (resimler().size() != n) s.not("silinmedi", arac);
        }
    }

    private boolean kilitli(String ne) {
        Rect m = magenta();
        if (m == null) { s.not("sticker-ekranda-yok", ne); return false; }
        s.uzunBas(m.centerX(), m.centerY()); bekle(900);
        boolean k = s.var("Kilidi aç");
        s.dok("uzun-basma-" + ne);
        s.geri(); bekle(600);
        if (kitaplikta()) { acik = null; ac(K); bekle(1500); }
        else if (s.var("Kilitle")) { s.dokun(w * .8f, h * .7f); bekle(600); }
        return k;
    }

    private void kilitKaydi() {
        for (int i = 0; i < 3; i++) {
            defterAc();
            new Araclar(s).sec("Kalem");
            int n = resimler().size();
            if (!stickerKoy()) { de("kondu-kilit-" + i, false); continue; }
            bekle(3000);
            Rect m = magenta();
            if (!s.var("Kilitle")) sec(m, "Kalem");
            boolean bas = s.dokunAd("Kilitle", 1500);
            bekle(4000);
            double[] a = son();
            boolean ekran = kilitli("kilitledikten-sonra-" + i);
            de("kilitlenince-dosyaya-iner-" + i, a != null && a[5] == 1, "basildi", bas, "uygulamadaKilitli", ekran, "dosyada", yaz(a));
            if (i == 2) { // Ardından başka bir düzenleme olursa kilit de onunla iner mi?
                new Araclar(s).sec("Kalem");
                s.kalem(new float[][]{{w * .3f, h * .68f}, {w * .36f, h * .69f}, {w * .42f, h * .68f}}, 200); bekle(3000);
                s.yaz(Surucu.j("tur", "kilit-ardindan-yazi", "dosyada", yaz(son())));
            }
            kapat(); bekle(2500);
            double[] b = son();
            s.baslat(true); acik = null; kitaplikBekle(15000); bekle(1500);
            ac(K); bekle(1500);
            boolean sonra = kilitli("yeniden-acinca-" + i);
            de("yeniden-acinca-kilitli-" + i, sonra && b != null && b[5] == 1, "kapatincaDosyada", yaz(b), "acincaKilitli", sonra);
            if (sonra) { Rect q = magenta(); if (q != null) { s.uzunBas(q.centerX(), q.centerY()); bekle(900); s.dokunAd("Kilidi aç", 1500); bekle(700); } }
            Rect q = magenta();
            if (q != null) { sec(q, "Kalem"); s.dokunAd("Sil", 1500); bekle(700); }
            if (resimler().size() != n) s.not("silinmedi", "kilit-" + i);
        }
    }

    private void bolum(String ad, Runnable r) {
        try { r.run(); de(ad + "-ayakta", s.ayakta(ad)); }
        catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "hata", String.valueOf(e), "yer", e.getStackTrace().length > 0 ? e.getStackTrace()[0].toString() : ""); }
        for (int i = 0; i < 4 && !s.sh("dumpsys window").contains("mFocusedApp=ActivityRecord{") ; i++) bekle(300);
    }

    // ---- hazırlık ----

    /** Magenta bir sticker paketi: ekranda yeri rengiyle bulunur. */
    void stickerKur() { stickerKur(300, 200, false); }

    /** [foto]: rengi yine magenta, ama her noktası bir parça ayrı; düz renk, gerçek bir fotoğraftan kat kat çabuk açılır. */
    void stickerKur(int en, int boy, boolean foto) {
        s.sh("am force-stop " + Surucu.PKT);
        for (int i = 0; i < 2; i++) {
            Bitmap b = Bitmap.createBitmap(en, boy, Bitmap.Config.ARGB_8888);
            b.eraseColor(i == 0 ? Color.rgb(255, 0, 255) : Color.rgb(0, 200, 90));
            if (foto) {
                java.util.Random r = new java.util.Random(i);
                int[] p = new int[en];
                for (int y = 0; y < boy; y++) {
                    for (int x = 0; x < en; x++) { int n = r.nextInt(); p[x] = i == 0 ? Color.rgb(255 - (n & 15), n >> 4 & 15, 255 - (n >> 8 & 15)) : Color.rgb(n & 15, 200 + (n >> 4 & 15), 90 + (n >> 8 & 15)); }
                    b.setPixels(p, 0, en, 0, y, en, 1);
                }
            }
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
            s.dosya("s-1-00" + i + ".png", o.toByteArray());
        }
        String c = "/data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName();
        s.sh("su 0 mkdir -p " + STAMPS + "/Deneme");
        for (int i = 0; i < 2; i++) s.sh("su 0 cp " + c + "/s-1-00" + i + ".png " + STAMPS + "/Deneme/s-1-00" + i + ".png");
        String kim = s.sh("su 0 stat -c %u /data/user/0/" + Surucu.PKT + "/files").trim();
        s.sh("su 0 chown -R " + kim + ":" + kim + " " + STAMPS);
        s.sh("su 0 restorecon -R " + STAMPS);
        s.not("sticker-kuruldu", s.sh("su 0 ls -laR " + STAMPS));
        s.baslat(true);
        kitaplikBekle(15000);
        bekle(1000);
    }

    JSONArray sayfalar(String ad) {
        String dosya = ad + (ad.contains(".") ? "" : ".efnotes");
        byte[] b = s.shHam(ad.contains(" ") ? "find " + Defter.KLASOR + " -maxdepth 1 -name " + dosya.replace(' ', '?') + " -exec cat {} +" : "cat " + Defter.KLASOR + dosya);
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(b))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) if (e.getName().equals("manifest.json")) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] t = new byte[65536];
                for (int n; (n = z.read(t)) > 0; ) o.write(t, 0, n);
                return new JSONObject(o.toString("UTF-8")).getJSONArray("pages");
            }
        } catch (Exception e) { s.not("dosya-okunamadi", e.toString()); }
        return new JSONArray();
    }

    /** Defterin kendisine ait bir bilgi (sayfalara değil); yoksa boş. */
    String ust(String ad, String ne) {
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(s.shHam("cat " + Defter.KLASOR + ad + ".efnotes")))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) if (e.getName().equals("manifest.json")) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] t = new byte[65536];
                for (int n; (n = z.read(t)) > 0; ) o.write(t, 0, n);
                return new JSONObject(o.toString("UTF-8")).optString(ne);
            }
        } catch (Exception e) { s.not("dosya-okunamadi", e.toString()); }
        return "";
    }

    /** [ad] defterinin dosyasında [soz] geçiyor mu: deftere gömülen şablon kendi adını taşır. */
    boolean dosyadaGecer(String ad, String soz) {
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(s.shHam("cat " + Defter.KLASOR + ad + ".efnotes")))) {
            while (z.getNextEntry() != null) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] t = new byte[65536];
                for (int n; (n = z.read(t)) > 0; ) o.write(t, 0, n);
                if (o.toString("UTF-8").contains(soz)) return true;
            }
        } catch (Exception e) { s.not("dosya-okunamadi", e.toString()); }
        return false;
    }

    /** Defterdeki resimler: x, y, w, h, açı, kilit, sayfa. */
    List<double[]> resimler() {
        bekle(2600);
        List<double[]> l = new ArrayList<>();
        JSONArray p = sayfalar(K);
        for (int i = 0; i < p.length(); i++) {
            JSONArray it = p.optJSONObject(i).optJSONArray("items");
            for (int j = 0; it != null && j < it.length(); j++) {
                JSONObject o = it.optJSONObject(j);
                if (!"image".equals(o.optString("kind"))) continue;
                JSONArray r = o.optJSONArray("rect");
                l.add(new double[]{r.optDouble(0), r.optDouble(1), r.optDouble(2), r.optDouble(3), o.optDouble("angle", 0), o.optBoolean("locked") ? 1 : 0, i});
            }
        }
        return l;
    }

    static String yaz(double[] r) { return r == null ? "-" : String.format(java.util.Locale.US, "x%.0f y%.0f w%.0f h%.0f a%.2f k%.0f s%.0f", r[0], r[1], r[2], r[3], r[4], r[5], r[6]); }

    private double[] son() { List<double[]> l = resimler(); return l.isEmpty() ? null : l.get(l.size() - 1); }

    /** Ekrandaki magenta alanın çerçevesi (sürücü birimiyle); yoksa null. */
    Rect magenta() {
        Bitmap b = s.tamResim();
        if (b == null) return null;
        int en = b.getWidth(), boy = b.getHeight(), x0 = en, x1 = -1, y0 = boy, y1 = -1;
        int[] p = new int[en];
        for (int y = Math.round(boy * .08f); y < boy; y++) {
            b.getPixels(p, 0, en, 0, y, en, 1);
            for (int x = 0; x < en; x++) if (Color.red(p[x]) > 225 && Color.green(p[x]) < 60 && Color.blue(p[x]) > 225) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
        }
        b.recycle();
        float k = w / en;
        return x1 < 0 ? null : new Rect(Math.round(x0 * k), Math.round(y0 * k), Math.round(x1 * k), Math.round(y1 * k));
    }

    private void defterAc() {
        if (defterde() && K.equals(acik)) { if (s.menuAcik()) { s.geri(); bekle(500); } return; }
        kitapligaDon(); ac(K); bekle(1500); panel(false);
    }

    /** Stickerlar › Benimkiler › Deneme › ilk sticker. */
    boolean stickerKoy() {
        Surucu.Dugum d = stickerAra();
        if (d == null) return false;
        s.dokun(d.x(), d.y());
        // Paketteki küçük resim de magenta: menü kapanıp ekran durulmadan ölçülen yer sticker'ınki değildir.
        long son = simdi() + 12000;
        while (s.var("Eklemek için dokun") && simdi() < son) bekle(250);
        durgunMagenta(8000);
        return true;
    }

    /** Stickerlar menüsünde ilk sticker'ın yeri; dokunmaz. */
    Surucu.Dugum stickerAra() {
        s.cubukta("Kalem");
        s.dokunAd("Stickerlar", 1500); bekle(700);
        if (!s.dokunAd("Benimkiler", 1500)) return null;
        bekle(700);
        s.dok("benimkiler");
        if (!s.dokunAd("Deneme", 2000)) return null;
        bekle(900);
        s.dok("paket");
        return hucre(0);
    }

    /** Magenta alan art arda iki görüntüde aynı yerdeyse o yer; süre dolarsa sonuncusu. */
    Rect durgunMagenta(long ms) {
        long son = simdi() + ms;
        Rect a = magenta();
        while (simdi() < son) {
            bekle(400);
            Rect b = magenta();
            if (b == null ? a == null : b.equals(a)) return b;
            a = b;
        }
        return a;
    }

    private Surucu.Dugum hucre(int i) {
        List<Surucu.Dugum> l = s.hepsi(x -> x.tik && x.r.top > 125 && x.r.width() > 80 && x.r.width() < 200 && Math.abs(x.r.width() - x.r.height()) < 14);
        return i < l.size() ? l.get(i) : null;
    }

    // ---- sticker ----

    /** Silgi eldeyken basılı tutmak sticker seçmez (bilerek); yeni konan ise seçili gelir ve o an taşınabilmelidir. */
    private void silgideSticker() {
        defterAc();
        new Araclar(s).sec("Silgi");
        if (!stickerKoy()) { de("kondu-Silgi", false); return; }
        Rect m = magenta(); double[] a = son();
        boolean secili = s.var("Kilitle");
        if (m == null || a == null) { de("kondu-Silgi", false, "ekranda", String.valueOf(m)); return; }
        s.kaydir(m.centerX(), m.centerY(), m.centerX(), m.centerY() + 150, 500); bekle(900);
        Rect m2 = durgunMagenta(3000); double[] b = son();
        de("tek-parmakla-tasinir-Silgi", secili && m2 != null && b != null && Math.abs(b[1] - a[1]) > 60 && Math.abs(m2.width() - m.width()) < 6, "secili", secili, "once", yaz(a), "sonra", yaz(b), "ekran", m + " → " + m2);
        s.dokunAd("Sil", 1500); bekle(1200);
        if (magenta() != null) s.not("silinmedi", "Silgi");
    }

    private void sticker() {
        defterAc();
        new Araclar(s).sec("Kalem");
        int once = resimler().size();
        boolean kondu = stickerKoy();
        s.resim("sticker-kondu");
        double[] a = son();
        Rect m = magenta();
        de("sticker-eklenir", kondu && a != null && resimler().size() == once + 1 && m != null, "dosyada", yaz(a), "ekranda", String.valueOf(m));
        if (a == null || m == null) return;
        // Tek parmakla, üstünden tutup taşıma.
        s.kareSifirla();
        s.kaydir(m.centerX(), m.centerY(), m.centerX() - 150, m.centerY() + 200, 500); bekle(900);
        Surucu.Kare kr = s.kareOku();
        double[] b = son(); Rect m2 = magenta();
        de("tek-parmakla-tasinir", b != null && m2 != null && Math.abs(m2.centerX() - m.centerX() + 150) < 40 && Math.abs(m2.centerY() - m.centerY() - 200) < 40 && Math.abs(b[2] - a[2]) < 1, "once", yaz(a), "sonra", yaz(b), "ekranKaymasi", m2 == null ? "-" : (m2.centerX() - m.centerX()) + "," + (m2.centerY() - m.centerY()), "uiEn", kr.uiEn);
        if (b == null || m2 == null) return;
        // Uygulama Kaydır aracıyla açılır: aynı hareket o araç eldeyken de sticker'ı taşımalı, iki parmak da çalışmalı.
        for (String arac : new String[]{"Kaydır", "Fosforlu kalem", "Kalem"}) {
            Rect q0 = magenta();
            if (q0 == null) break;
            sec(q0, arac);
            double[] k0 = son(); q0 = magenta();
            boolean secili = s.var("Kilitle");
            int yon = q0.centerY() > h * .55f ? -110 : 110;
            s.kaydir(q0.centerX(), q0.centerY(), q0.centerX(), q0.centerY() + yon, 500); bekle(900);
            double[] k1 = son(); Rect q1 = magenta();
            de("tek-parmakla-tasinir-" + arac, secili && k0 != null && k1 != null && Math.abs(k1[1] - k0[1]) > 60, "secili", secili, "once", yaz(k0), "sonra", yaz(k1), "ekran", q0 + " → " + q1);
        }
        m2 = magenta(); b = son();
        sec(m2, "Kalem");
        // İki parmakla büyütme.
        s.kareSifirla();
        s.kistir(m2.centerX(), m2.centerY(), 60, 120, 0, 0, 0, 0, 500); bekle(900);
        kr = s.kareOku();
        double[] c = son(); Rect m3 = magenta();
        de("iki-parmakla-buyur", c != null && c[2] > b[2] * 1.6 && c[2] < b[2] * 2.4 && Math.abs(c[2] / c[3] - b[2] / b[3]) < .02, "once", yaz(b), "sonra", yaz(c), "uiEn", kr.uiEn);
        s.resim("sticker-buyudu");
        if (c == null || m3 == null) return;
        // Döndürme: çeyrek tur, sonra tam tur. Sticker, parmaklar 24 px kayıp (aralarındaki 220 pikselde) 8 derece daha
        // dönünce dönmeye başlar ve o payı geriden izler; sıçramasın diye bilerek böyledir (ItemPinch, PinchGate).
        double pay = 24.0 / (220 * s.kat) + Math.toRadians(8); // 24, cihazın kendi pikseli
        s.kistir(m3.centerX(), m3.centerY(), 110, 110, 0, Math.PI / 2, 0, 0, 700); bekle(900);
        double[] d = son();
        de("ceyrek-tur-doner", d != null && Math.abs(fark(d[4] - c[4], Math.PI / 2 - pay)) < .12 && Math.abs(d[2] - c[2]) < c[2] * .1, "once", yaz(c), "sonra", yaz(d));
        s.resim("sticker-dondu");
        Rect m4 = magenta();
        if (d == null || m4 == null) return;
        s.kistir(m4.centerX(), m4.centerY(), 110, 110, 0, Math.PI * 2, 0, 0, 1600); bekle(900);
        double[] e = son();
        de("tam-tur-doner", e != null && Math.abs(fark(e[4] - d[4], -pay)) < .12, "once", yaz(d), "sonra", yaz(e));
        // Seçiliyken yanından tek parmakla taşıma: sayfa kaymamalı, sticker gitmeli.
        // Dönmüş sticker'ın kendi kenarının hemen dışından: ekrandaki çerçevesinin köşesi gövdeden çok uzakta kalır.
        Rect m5 = magenta();
        // Kulplara değmesin diye alt kenarın çeyreğinden, sticker'ın kendi eksenlerinde ölçülerek.
        double kat = m3.width() / c[2], aci = e == null ? 0 : e[4], yx = e == null ? 0 : -e[2] * kat / 4, yy = e == null ? 0 : e[3] * kat / 2 + 24;
        float bx = (float) (m5.centerX() + yx * Math.cos(aci) - yy * Math.sin(aci)), by = (float) (m5.centerY() + yx * Math.sin(aci) + yy * Math.cos(aci));
        s.kaydir(bx, by, bx, by + 160, 500); bekle(900);
        double[] f = son(); Rect m6 = magenta();
        de("yanindan-tasinir", f != null && e != null && m6 != null && Math.abs(m6.centerY() - m5.centerY() - 160) < 45, "once", yaz(e), "sonra", yaz(f), "ekran", String.valueOf(m5) + " → " + m6);
        // Geri al: son adım tam olarak geri gelir; Yinele yeniden yapar.
        s.dokunAd("Geri al", 1500); double[] g = son();
        de("tasima-geri-al", ayni(g, e), "beklenen", yaz(e), "bulunan", yaz(g));
        s.dokunAd("Yinele", 1500); double[] g2 = son();
        de("tasima-yinele", ayni(g2, f), "beklenen", yaz(f), "bulunan", yaz(g2));
        parmaklaSecim();
        kilit();
        // Kapatıp açınca aynı.
        double[] h1 = son();
        kapat(); bekle(1500); ac(K); bekle(1500);
        double[] h2 = son();
        de("kapatip-acinca-ayni", ayni(h1, h2), "once", yaz(h1), "sonra", yaz(h2));
        // Favori: hücreye basılı tut.
        s.dokunAd("Stickerlar", 1500); bekle(700); s.dokunAd("Benimkiler", 1500); bekle(700); s.dokunAd("Deneme", 1500); bekle(900);
        Surucu.Dugum x = hucre(1);
        if (x != null) { s.uzunBas(x.x(), x.y()); bekle(800); s.dok("sticker-uzun-basma"); s.dokunAd("Favorilere ekle", 1500); bekle(600); }
        s.dokunAd("Geri", 1500); bekle(600); s.dokunAd("Geri", 1500); bekle(600); s.dokunAd("Favoriler", 1500); bekle(800);
        s.dok("sticker-favoriler");
        de("sticker-favori", hucre(0) != null);
        for (int i = 0; i < 3 && s.menuAcik(); i++) { s.geri(); bekle(500); }
    }

    /** Sticker'ı kalemle seçer, sonra [arac] eldeyken seçili bırakır; araç değişince seçim düşerse uzun basarak yeniden seçer. */
    void sec(Rect m, String arac) {
        if (new Araclar(s).sec(arac) == null) s.not("arac-yok", arac);
        bekle(400);
        if (s.var("Kilitle")) return;
        s.uzunBas(m.centerX(), m.centerY()); bekle(900);
        if (s.var("Kilitle")) return;
        s.not("uzun-basma-secmedi", arac);
        new Araclar(s).sec("Seç");
        s.basKaldir(m.centerX(), m.centerY(), 45, Surucu.KALEM); bekle(900);
        if (!arac.equals("Seç")) new Araclar(s).sec(arac);
    }

    private static double fark(double a, double b) { double f = (a - b) % (2 * Math.PI); if (f > Math.PI) f -= 2 * Math.PI; if (f < -Math.PI) f += 2 * Math.PI; return f; }

    private static boolean ayni(double[] a, double[] b) {
        if (a == null || b == null) return false;
        for (int i = 0; i < 4; i++) if (Math.abs(a[i] - b[i]) > .6) return false;
        return Math.abs(fark(a[4], b[4])) < .01 && a[5] == b[5] && a[6] == b[6];
    }

    /** Seçim çubuğundaki Kilitle, çubuktaki Kilit: kilitliyken yerinden oynamaz, kilit açılınca oynar, kapanınca yine oynamaz. */
    private void kilit() {
        s.dok("secim-cubugu");
        if (!s.var("Kilitle")) sec(magenta(), "Kalem");
        s.dokunAd("Kilitle", 1500);
        bekle(700);
        double[] a = son();
        de("kilitlenir", a != null && a[5] == 1, "dosyada", yaz(a));
        Rect m = magenta();
        if (a == null || m == null) return;
        s.kaydir(m.centerX(), m.centerY(), m.centerX(), m.centerY() - 160, 500); bekle(900);
        de("kilitliyken-oynamaz", ayni(son(), a), "once", yaz(a), "sonra", yaz(son()));
        sigdir();
        s.cubukta("Kalem");
        s.dokunAd("Kilit", 1500); bekle(800);
        s.resim("kilit-acik");
        m = magenta();
        if (m == null) { de("kilit-acikken-oynar", false, "ekranda", "yok"); return; }
        sec(m, "Kalem");
        s.kaydir(m.centerX(), m.centerY(), m.centerX(), m.centerY() - 160, 500); bekle(900);
        double[] b = son();
        de("kilit-acikken-oynar", b != null && Math.abs(b[1] - a[1]) > 100, "once", yaz(a), "sonra", yaz(b));
        s.resim("kilit-acikken-tasindi");
        s.cubukta("Kalem");
        s.dokunAd("Kilit", 1500); bekle(800);
        double[] c = son();
        de("kilit-kapaninca-yeniden-kilitli", c != null && c[5] == 1, "dosyada", yaz(c));
        // Kilit açıkken defter kapatılırsa dosyada kilitli kalmalı.
        s.dokunAd("Kilit", 1500); bekle(800);
        kapat(); bekle(2500);
        double[] d = son();
        de("kilit-acikken-kapatinca-kilitli-kalir", d != null && d[5] == 1, "dosyada", yaz(d));
        ac(K); bekle(1500);
    }

    /** Kısa ve uzun basma, araç araç: sticker'ı parmakla seçmenin hangi yolla olduğu. Yargı değil, kayıt. */
    private void parmaklaSecim() {
        for (String arac : new String[]{"Kalem", "Kaydır"}) {
            Rect m = magenta();
            if (m == null) return;
            new Araclar(s).sec(arac);
            s.dokun(w * .8f, h * .7f); bekle(700);
            boolean bos = !s.var("Kilitle");
            s.dokun(m.centerX(), m.centerY()); bekle(900);
            boolean kisa = s.var("Kilitle");
            s.dokun(w * .8f, h * .7f); bekle(700);
            s.uzunBas(m.centerX(), m.centerY()); bekle(900);
            boolean uzun = s.var("Kilitle") || s.var("Kilidi aç");
            s.yaz(Surucu.j("tur", "parmakla-secim", "arac", arac, "bosken", bos, "kisa", kisa, "uzun", uzun));
            s.dokun(w * .8f, h * .7f); bekle(700);
        }
    }

    private void yakinda() {
        kitapligaDon(); ac("Kucuk1"); bekle(1500); panel(false); kapat(); bekle(800);
        defterAc();
        ileri(); bekle(1500);
        s.kistir(w * .75f, h * .5f, 110, 320, .3, .3, 0, 0, 320); bekle(1200);
        boolean k = stickerKoy();
        s.resim("yakinken-kondu");
        Rect m = magenta();
        de("yakinken-goruneni-ortalar", k && m != null && Math.abs(m.centerX() - w / 2) < w * .2 && Math.abs(m.centerY() - h / 2) < h * .15, "ekranda", String.valueOf(m));
        boolean sil = s.dokunAd("Sil", 1500);
        bekle(900);
        boolean gitti = magenta() == null;
        long t0 = simdi();
        while (!gitti && magenta() != null && simdi() - t0 < 8000) bekle(50);
        s.not("silinince-kaybolma", sil + (gitti ? " bekleme-icinde" : " +" + (simdi() - t0) + " ms"));
        de("secimden-silinir", sil && gitti);
        for (int n = 0; sil && n < 6; n++) {
            if (!stickerKoy() || magenta() == null) { s.not("sil-tekrar-konmadi", n); continue; }
            Surucu.Dugum d = s.bekle("Sil", 1500);
            if (d == null) { s.not("sil-tekrar-dugme-yok", n); continue; }
            long t1 = simdi();
            s.dokun(d.x(), d.y());
            while (magenta() != null && simdi() - t1 < 8000) bekle(20);
            s.not("sil-suresi", simdi() - t1);
            bekle(900);
        }
        sigdir();
    }

    // ---- boşluk, alıntı, cetvel, katlama ----

    /** Kalem çizgilerinin orta y'leri, sayfa sayfa sıralı. */
    private List<Double> cizgiler(int sayfa) {
        List<Double> l = new ArrayList<>();
        JSONObject p = sayfalar(K).optJSONObject(sayfa);
        JSONArray it = p == null ? null : p.optJSONArray("items");
        for (int j = 0; it != null && j < it.length(); j++) {
            JSONArray n = it.optJSONObject(j).optJSONArray("samples");
            if (n == null) continue;
            double t = 0;
            for (int q = 0; q < n.length(); q++) t += n.optJSONArray(q).optDouble(1);
            l.add(t / n.length());
        }
        return l;
    }

    private void bosluk() {
        defterAc();
        for (int i = 0; i < 2; i++) { ileri(); bekle(1300); }
        sigdir();
        new Araclar(s).sec("Kalem");
        Defter o = dosya(K, 2600);
        yaz(1, w * .3f, h * .46f); yaz(1, w * .3f, h * .56f);
        Defter y = dosya(K, 2600);
        int sf = -1;
        for (int i = 0; i < Math.min(o.sayfalar.size(), y.sayfalar.size()); i++) if (o.sayfalar.get(i).iz.size() + 2 == y.sayfalar.get(i).iz.size()) sf = i;
        if (sf < 0) { de("bosluk-hazirlik", false, "once", o.toString(), "sonra", y.toString()); return; }
        List<Double> a = cizgiler(sf);
        new Araclar(s).sec("Boşluk ekle");
        s.kalem(new float[][]{{w * .3f, h * .51f}, {w * .3f, h * .58f}}, 700); bekle(1200);
        s.dok("bosluk");
        for (String n : new String[]{"Uygula", "Tamam", "Bitti"}) if (s.var(n)) { s.dokunAd(n, 800); bekle(600); }
        bekle(2600);
        List<Double> b = cizgiler(sf);
        int n = a.size();
        boolean esit = b.size() == n && n >= 2;
        double ust = esit ? b.get(n - 2) - a.get(n - 2) : 0, alt = esit ? b.get(n - 1) - a.get(n - 1) : 0, bas = esit ? b.get(0) - a.get(0) : 0;
        de("bosluk-altini-iter", esit && Math.abs(ust) < 1 && Math.abs(bas) < 1 && alt > 60, "ustteki", ust, "alttaki", alt, "ilk", bas, "sayi", n + "→" + b.size());
        s.dokunAd("Geri al", 1500); bekle(2600);
        List<Double> c = cizgiler(sf);
        de("bosluk-geri-al", c.size() == n && Math.abs(c.get(n - 1) - a.get(n - 1)) < 1);
        new Araclar(s).sec("Kalem");
    }

    private void alinti() {
        defterAc();
        new Araclar(s).sec("Alıntı al");
        int once = resimler().size();
        s.kalem(new float[][]{{w * .06f, h * .33f}, {w * .4f, h * .45f}}, 700); bekle(1200);
        s.dok("alinti");
        de("alinti-menusu", s.var("Çoğalt") || s.var("Resim olarak kopyala") || s.var("Paylaş"));
        boolean c = s.dokunAd("Çoğalt", 1500);
        double[] r = son();
        de("alinti-resim-olur", c && resimler().size() == once + 1, "dosyada", yaz(r));
        s.resim("alinti-cogaltildi");
        s.dokunAd("Geri al", 1500);
        de("alinti-geri-al", resimler().size() == once);
        new Araclar(s).sec("Kalem");
    }

    private void cetvel() {
        defterAc();
        s.cubukta("Cetvel");
        int[] a = sayfaResmi();
        s.dokunAd("Cetvel", 1500); bekle(1000);
        int[] b = sayfaResmi();
        s.resim("cetvel");
        de("cetvel-gorunur", Surucu.fark(a, b) > .5, "fark", Surucu.fark(a, b));
        // Üstünden tek parmakla taşınır.
        s.kaydir(w * .35f, h * .45f, w * .35f, h * .6f, 500); bekle(900);
        int[] c = sayfaResmi();
        de("cetvel-tasinir", Surucu.fark(b, c) > .3, "fark", Surucu.fark(b, c));
        s.resim("cetvel-tasindi");
        s.cubukta("Cetvel");
        s.dokunAd("Cetvel", 1500); bekle(1000);
        int[] d = sayfaResmi();
        de("cetvel-kapaninca-ayni", Surucu.fark(a, d) < .3, "fark", Surucu.fark(a, d));
        s.cubukta("Kalem");
    }

    private void katla() {
        defterAc();
        for (int i = 0; i < 5; i++) {
            s.cubukta("Gizle");
            boolean g = s.dokunAd("Gizle", 1500); bekle(1200);
            boolean gitti = !s.var("Kement") && !s.var("Geri al");
            if (i == 0) s.dok("katlandi");
            // Kapsül çubuğun kenarında, ortadadır.
            Surucu.Dugum k = s.bul(x -> x.tik && x.r.top < 160 && x.r.width() < 260);
            if (k != null) s.dokun(k.x(), k.y()); else s.dokun(w / 2, 45);
            bekle(1200);
            boolean geldi = s.var("Kement") || s.var("Geri al") || s.var("Kütüphane");
            de("cubuk-katlanir-acilir-" + i, g && gitti && geldi, "dugme", g, "gitti", gitti, "geldi", geldi);
            if (!geldi) { s.dok("katli-kaldi"); kitapligaDon(); defterAc(); }
        }
        s.cubukta("Kalem");
    }

    // ---- dışarıdan resim ve PDF ----

    private void resimEkle() {
        String c = "/data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName();
        s.sh("mkdir -p /sdcard/Pictures");
        s.sh("su 0 cp " + c + "/s-1-000.png /data/media/0/Pictures/deneme.png");
        s.sh("su 0 chown media_rw:media_rw /data/media/0/Pictures/deneme.png");
        s.sh("content call --uri content://media --method scan_volume --arg external_primary");
        bekle(2500);
        defterAc();
        int once = resimler().size();
        s.cubukta("Ekle"); s.dokunAd("Ekle", 1500); bekle(700); s.dokunAd("Resim", 1500); bekle(4000);
        s.dok("resim-secici");
        Surucu.Dugum f = s.bul(x -> x.ad.contains("Photo taken") || x.ad.contains("Fotoğraf") && x.ad.contains("20"));
        if (f == null) f = s.bul(x -> x.tik && x.r.top > h * .25f && x.r.width() > 150 && Math.abs(x.r.width() - x.r.height()) < 30);
        if (f != null) { s.dokun(f.x(), f.y()); bekle(1800); }
        for (String n : new String[]{"Add", "Done", "Ekle", "Bitti", "Select"}) { Surucu.Dugum d = s.bul(x -> x.yazi.startsWith(n) && x.r.top > h * .5f); if (d != null && !defterde()) { s.dokun(d.x(), d.y()); bekle(1500); } }
        for (int i = 0; i < 4 && !defterde(); i++) { s.dok("resim-secici-kaldi"); s.geri(); bekle(1000); }
        bekle(1500);
        s.resim("resim-eklendi");
        de("galeriden-resim", resimler().size() == once + 1, "once", once, "sonra", resimler().size());
    }

    /** Belge seçicide [ad] dosyasını bulup seçer. */
    private boolean belge(String ad) {
        for (int i = 0; i < 3; i++) {
            Surucu.Dugum d = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazi.startsWith(ad)) return x; return null; }, 4000);
            if (d != null) { s.dokun(d.x(), d.y()); bekle(2500); return true; }
            Surucu.Dugum m = s.bul(x -> x.ad.contains("roots"));
            if (m != null) { s.dokun(m.x(), m.y()); bekle(1200); }
            Surucu.Dugum in = s.sonuncu("Downloads");
            if (in != null) { s.dokun(in.x(), in.y()); bekle(1500); }
        }
        return false;
    }

    private void pdf() {
        PdfDocument p = new PdfDocument();
        Paint k = new Paint(Paint.ANTI_ALIAS_FLAG); k.setTextSize(28);
        for (int i = 1; i <= 8; i++) {
            PdfDocument.Page g = p.startPage(new PdfDocument.PageInfo.Builder(595, 842, i).create());
            Canvas c = g.getCanvas();
            for (int j = 0; j < 22; j++) c.drawText("Deneme sayfa " + i + " satır " + j, 50, 80 + j * 33, k);
            p.finishPage(g);
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { p.writeTo(o); } catch (java.io.IOException e) { throw new RuntimeException(e); }
        s.dosya("Rapor8.pdf", o.toByteArray());
        String c = "/data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName();
        s.sh("su 0 mkdir -p /data/media/0/Download");
        s.sh("su 0 cp " + c + "/Rapor8.pdf /data/media/0/Download/Rapor8.pdf");
        s.sh("su 0 chown media_rw:media_rw /data/media/0/Download/Rapor8.pdf");
        s.sh("content call --uri content://media --method scan_volume --arg external_primary");
        bekle(2500);
        kitapligaDon();
        s.dokunAd("Yeni", 1500); bekle(900);
        boolean m = s.dokunAd("PDF içe aktar", 1500); bekle(3000);
        s.dok("pdf-secici");
        boolean sec = belge("Rapor8");
        for (String n : new String[]{"SELECT", "Select", "OPEN", "Open"}) { Surucu.Dugum d = s.bul(x -> x.yazi.equals(n)); if (d != null && !defterde() && !kitaplikta()) { s.dokun(d.x(), d.y()); bekle(2000); } }
        bekle(2000);
        s.dok("pdf-sorusu");
        // "Rapor8": PDF olarak tutulur; adı sorulan pencere yanıtlanmadan bir şey olmaz.
        boolean tut = s.dokunAd("PDF olarak tut", 3000);
        s.not("pdf-olarak-tut", tut);
        bekle(4000);
        s.dok("pdf-sonra");
        if (!defterde()) { kitapligaDon(); bekle(1500); s.dok("pdf-kitaplikta"); }
        boolean acildi = defterde() || ac("Rapor8") >= 0;
        bekle(2500);
        s.resim("pdf-acildi");
        de("pdf-ice-aktarilir", m && sec && acildi, "menu", m, "secildi", sec, "acildi", acildi);
        if (!acildi) return;
        int[] a = sayfaResmi();
        s.kareSifirla();
        ileri(); bekle(2000);
        Surucu.Kare kr = s.kareOku();
        int[] b = sayfaResmi();
        s.resim("pdf-cevrildi");
        de("pdf-sayfasi-cevrilir", Surucu.fark(a, b) > .3, "fark", Surucu.fark(a, b), "uiEn", kr.uiEn);
        s.kareSifirla(); yakin(); bekle(1500); kr = s.kareOku(); s.resim("pdf-yakin"); sigdir();
        de("pdf-yakinlasir", s.ayakta("pdf"), "uiEn", kr.uiEn);
        new Araclar(s).sec("Kalem");
        yaz(3, w * .3f, h * .5f); bekle(2600);
        String l = s.sh("ls -la " + Defter.KLASOR);
        s.not("pdf-dosyalar", l);
        kapat(); bekle(1500);
        // Android 13 ve sonrası: ilk kez yazılan PDF kapanınca bildirim izni bir kez sorulur; cevaplanmadan sonraki deneme ona takılır.
        Surucu.Dugum izin = android.os.Build.VERSION.SDK_INT < 33 ? null : s.bekle(x -> { for (Surucu.Dugum y : x) if (y.tik && y.yazi.replace('’', '\'').equalsIgnoreCase("don't allow")) return y; return null; }, 8000);
        if (izin != null) { s.not("bildirim-izni", "soruldu, izin verilmedi"); s.dokun(izin.x(), izin.y()); bekle(1500); }
        acik = null;
    }

    /** Defteri PDF olarak kaydet: dosya gerçekten oluşur ve sayfa sayısı tutar. */
    private void pdfKaydet() {
        kitapligaDon();
        Surucu.Dugum d = kapak("Kucuk1");
        s.uzunBas(d.x(), d.y() - 150); bekle(900);
        s.dokunAd("Paylaş", 1500); bekle(800);
        s.dok("pdf-kaydet-menu");
        // "Aygıta kaydet" altındaki PDF, alttakidir.
        Surucu.Dugum alt = null;
        for (Surucu.Dugum x : s.ekran()) if ((x.yazi.equals("PDF") || x.yazi.equals("PDF Olarak Kaydet")) && (alt == null || x.y() > alt.y())) alt = x;
        boolean m = alt != null;
        if (m) s.dokun(alt.x(), alt.y());
        bekle(3500);
        s.dok("pdf-kaydet-secici");
        Surucu.Dugum k = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazi.equalsIgnoreCase("save") || x.yazi.equalsIgnoreCase("kaydet")) return x; return null; }, 4000);
        if (k != null) { s.dokun(k.x(), k.y()); }
        String son = "";
        for (int i = 0; i < 20; i++) { bekle(1500); String l = s.sh("find /sdcard/Download /sdcard/Documents -name Kucuk1*.pdf -size +20k"); if (!l.trim().isEmpty() && l.equals(son)) break; son = l; }
        String yol = son.trim().split("\n")[0];
        int sayfa = 0;
        if (!yol.isEmpty()) {
            byte[] b = s.shHam("cat " + yol);
            s.dosya("cikti.pdf", b);
            try (android.graphics.pdf.PdfRenderer r = new android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(new File(s.cikti, "cikti.pdf"), android.os.ParcelFileDescriptor.MODE_READ_ONLY))) { sayfa = r.getPageCount(); }
            catch (Exception e) { s.not("pdf-okunamadi", e.toString()); }
            new File(s.cikti, "cikti.pdf").delete();
        }
        int bek = sayfalar("Kucuk1").length();
        de("pdf-kaydedilir", m && sayfa == bek && bek > 0, "yol", yol, "sayfa", sayfa, "beklenen", bek);
        for (int i = 0; i < 4 && !kitaplikta(); i++) { s.geri(); bekle(900); }
    }
}
