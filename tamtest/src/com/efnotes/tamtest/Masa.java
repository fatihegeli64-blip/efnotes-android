package com.efnotes.tamtest;

import android.graphics.Bitmap;
import java.util.List;

/** Görünüm sayfası ve masa yüzeyleri: her yüzey defterin altında gerçekten görünüyor mu, seçim yazılıyor mu, çizimi yavaşlatıyor mu. */
final class Masa extends Ortak {
    Masa(Surucu s) { super(s); }

    static final String K = "Kucuk0";
    /** Yüzeyin kimliği, sayfadaki adı, ortalama rengi (0: temadan gelir) ve dokusu olup olmadığı. */
    static final Object[][] YUZEY = {
        {"plain", "Düz", 0, false}, {"daylight", "Gün ışığı", 0xEFEBE8, false}, {"linen", "Keten", 0xE2DCD2, true}, {"felt", "Keçe", 0xAAACB3, true},
        {"oak", "Meşe", 0xDBC9AD, true}, {"walnut", "Ceviz", 0x6D4E3A, true}, {"leather", "Deri", 0x494342, true}, {"night", "Gece", 0, false},
    };

    /** Defterin altında kalan boş masadan bir parça: ortalama kırmızı, yeşil, mavi ve ince doku (komşu piksellerin farkı). */
    private double[] masa() {
        Bitmap b = s.tamResim();
        if (b == null) return new double[4];
        int x0 = (int) (w * .06f), gen = (int) (w * .28f), y0 = (int) (h * .83f), yuk = (int) (h * .055f); // kitabın altı ile "Sayfa eklendi" şeridinin arası
        int[] p = new int[gen * yuk];
        b.getPixels(p, 0, gen, x0, y0, gen, yuk);
        b.recycle();
        double[] o = new double[4];
        for (int i = 0; i < p.length; i++) {
            o[0] += p[i] >> 16 & 255; o[1] += p[i] >> 8 & 255; o[2] += p[i] & 255;
            if (i >= gen) o[3] += Math.abs((p[i] >> 8 & 255) - (p[i - gen] >> 8 & 255));
        }
        for (int i = 0; i < 4; i++) o[i] /= p.length;
        return o;
    }

    private static double uzak(double[] o, int renk) {
        return Math.max(Math.abs(o[0] - (renk >> 16 & 255)), Math.max(Math.abs(o[1] - (renk >> 8 & 255)), Math.abs(o[2] - (renk & 255))));
    }

    private static String yaz(double[] o) { return String.format(java.util.Locale.ROOT, "%.0f,%.0f,%.0f doku %.2f", o[0], o[1], o[2], o[3]); }

    private void ayar(Object... kv) { ayarYaz(kv); s.baslat(true); kitaplikBekle(15000); bekle(900); s.durul(2500); }

    private String kayitli(String ad) {
        for (int i = 0; ; i++) {
            java.util.Map<String, String> m = new Ayarlar(s).oku();
            for (java.util.Map.Entry<String, String> e : m.entrySet()) if (e.getKey().endsWith("prefs." + ad)) return e.getValue();
            if (i > 4) return "";
            bekle(200);
        }
    }

    /** [ad] ayarının [deger] olarak yazılmasını bekler. */
    private boolean yazildi(String ad, String deger) {
        for (long son = simdi() + 3500; ; bekle(150)) { if (deger.equals(kayitli(ad))) return true; if (simdi() > son) return false; }
    }

    private void isle(String ne, String masa, Runnable r) {
        s.durul(2000);
        s.kareSifirla();
        r.run();
        Surucu.Kare k = s.kareOku();
        s.not("masa-olcum", Surucu.j("masa", masa, "ne", ne, "kare", k.kare, "uiOrt", k.uiOrt, "uiP95", k.uiP95, "uiEn", k.uiEn, "tumOrt", k.tumOrt));
        s.denetle("masa", masa + "-" + ne + "-takilmaz", k.kare > 0 && k.uiEn < 100, "uiEn", k.uiEn, "tumOrt", k.tumOrt);
    }

    void kos() {
        hazirla(K, "Kucuk1");
        // Önce ve sonra: düz masa iki kez ölçülür, aradaki fark ölçümün kendi oynamasıdır.
        for (int tur = 0; tur < 2; tur++) for (Object[] y : YUZEY) {
            String id = (String) y[0];
            if (tur == 1 && !(id.equals("plain") || id.equals("linen") || id.equals("leather"))) continue;
            ayar("desk_style", id, "ui_appearance", "light");
            // Soğuk açılış: pencere kalktığı anda kitabın altında asıl yüzey olmalı, sonradan gelmemeli.
            Surucu.Dugum d = kapak(K);
            if (d == null) { s.denetle("masa", id + "-kapak-var", false); continue; }
            s.dokun(d.x(), d.y());
            boolean acildi = defterBekle(20000);
            double[] ilk = masa();
            bekle(1500);
            double[] o = masa();
            String ad = id + (tur == 0 ? "" : "-2");
            s.resim("masa-" + ad);
            s.denetle("masa", ad + "-acildi", acildi);
            int renk = (Integer) y[2];
            if (renk != 0) s.denetle("masa", ad + "-rengi", uzak(o, renk) < 24, "olculen", yaz(o));
            else s.denetle("masa", ad + "-rengi", id.equals("night") ? o[1] < 70 : o[1] > 200, "olculen", yaz(o));
            s.denetle("masa", ad + "-dokusu", (o[3] > .6) == (Boolean) y[3], "olculen", yaz(o));
            s.denetle("masa", ad + "-ilk-anda-orada", Math.abs(ilk[1] - o[1]) < 4 && Math.abs(ilk[3] - o[3]) < Math.max(.5, o[3] * .35), "ilk", yaz(ilk), "sonra", yaz(o));
            isle("cevirme", ad, () -> { for (int i = 0; i < 6; i++) { ileri(); bekle(850); } });
            double[] sonra = masa();
            s.denetle("masa", ad + "-cevirince-ayni", Math.abs(sonra[1] - o[1]) < 4, "once", yaz(o), "sonra", yaz(sonra));
            new Araclar(s).sec("Kalem");
            isle("yazma", ad, () -> this.yaz(14, w * .56f, h * .5f));
            isle("yakinlastirma", ad, () -> { for (int i = 0; i < 3; i++) { yakin(); bekle(450); uzak(); bekle(450); } });
            kitapligaDon();
        }
        // Koyu modda yüzeyler sönük.
        for (String mod : new String[]{"dark", "oled"}) for (String id : new String[]{"linen", "walnut"}) {
            ayar("desk_style", id, "ui_appearance", mod);
            ac(K); bekle(1500);
            double[] o = masa();
            s.resim("masa-" + id + "-" + mod);
            s.denetle("masa", id + "-" + mod + "-sonuk", o[1] < 80, "olculen", yaz(o));
            kitapligaDon();
        }
        // Eski sürümün değerleri: açılır ve Düz görünür.
        for (String eski : new String[]{"aurora", "glow"}) {
            ayar("desk_style", eski, "ui_appearance", "light");
            s.resim("kitaplik-" + eski);
            ac(K); bekle(1200);
            double[] o = masa();
            s.denetle("masa", "eski-" + eski + "-duz", o[1] > 200 && o[3] < .6, "olculen", yaz(o));
            kitapligaDon();
        }
        sayfa();
    }

    /** Ayarlar › Görünüm: her seçim dokununca yazılır, hiçbir denetim pencereden taşmaz. */
    private void sayfa() {
        Ayarlar a = new Ayarlar(s);
        ayar("desk_style", "plain", "ui_appearance", "light", "corner_style", "rounded", "liquid_glass", false);
        a.ayarlaraGit(); bekle(600);
        // Aynı makinede öteki sayfalarla yan yana: ilk tur soğuk, ikincisi sınıfları yüklenmiş.
        double[] enUzun = new double[2];
        for (int tur = 0; tur < 2; tur++) for (String ad : new String[]{"Kalem", "Görünüm", "Araç çubuğu", "Defterler"}) {
            s.durul(1500);
            s.kareSifirla();
            long t = simdi();
            boolean acildi = a.sayfayaDokun(ad);
            bekle(1100);
            Surucu.Kare k = s.kareOku();
            s.not("sayfa-acilis", Surucu.j("sayfa", ad, "tur", tur, "acildi", acildi, "uiEn", k.uiEn, "uiOrt", k.uiOrt, "uzunlar", k.uzunlar(t)));
            if (ad.equals("Görünüm")) { enUzun[tur] = k.uiEn; if (tur == 0) s.denetle("gorunum", "ilk-acilista-yerinde", s.var("Keten") && s.var("Otomatik")); }
            s.geri(); bekle(700);
        }
        s.denetle("gorunum", "takilmadan-acilir", enUzun[0] < 100 && enUzun[1] < 60, "ilk", enUzun[0], "ikinci", enUzun[1]);
        s.denetle("gorunum", "acildi", a.sayfayaDokun("Görünüm") && s.bekle("Keten", 4000) != null);
        bekle(900);
        s.resim("gorunum-duz");
        s.dok("gorunum");
        List<Surucu.Dugum> l = s.ekran();
        String deney = "";
        for (Surucu.Dugum x : l) if (x.isim().contains("Deneysel")) deney = x.isim();
        s.denetle("gorunum", "deneysel-yazmaz", deney.isEmpty(), "yazi", deney);
        s.denetle("gorunum", "kaydirmadan-sigar", Surucu.bul(l, "Yumuşak") != null && Surucu.bul(l, "Sıvı cam") != null);
        for (int i = YUZEY.length - 1; i >= 0; i--) {
            s.kareSifirla();
            s.dokunAd((String) YUZEY[i][1], 2000);
            boolean oldu = yazildi("desk_style", (String) YUZEY[i][0]);
            bekle(500);
            s.denetle("gorunum", "masa-" + YUZEY[i][0] + "-yazildi", oldu, "kayitli", kayitli("desk_style"), "uiEn", s.kareOku().uiEn);
            s.resim("gorunum-" + YUZEY[i][0]);
        }
        String[][] mod = {{"Koyu", "dark"}, {"Tam siyah", "oled"}, {"Otomatik", "system"}, {"Açık", "light"}};
        s.dokunAd("Ceviz", 2000); bekle(500);
        for (String[] m : mod) { s.dokunAd(m[0], 2000); s.denetle("gorunum", "mod-" + m[1], yazildi("ui_appearance", m[1]), "kayitli", kayitli("ui_appearance")); bekle(600); s.resim("gorunum-mod-" + m[1]); }
        String[][] kose = {{"Keskin", "sharp"}, {"Yumuşak", "soft"}, {"Yuvarlak", "rounded"}};
        for (String[] m : kose) {
            s.dokunAd(m[0], 2000); bekle(900);
            String v = kayitli("corner_style");
            s.denetle("gorunum", "kose-" + m[1], v.equals(m[1]) || v.isEmpty() && m[1].equals("rounded"), "kayitli", v);
            s.resim("gorunum-kose-" + m[1]);
        }
        s.dokunAd("Sıvı cam", 2000);
        s.denetle("gorunum", "cam-acilir", yazildi("liquid_glass", "true")); bekle(500);
        s.resim("gorunum-cam");
        // Seçilen masa defterde: ayardan çıkıp açınca Ceviz.
        s.geri(); bekle(400); s.geri(); bekle(600);
        kitapligaDon();
        ac(K); bekle(1500);
        double[] o = masa();
        s.resim("gorunum-sonra-defter");
        s.denetle("gorunum", "secilen-masa-defterde", uzak(o, 0x6D4E3A) < 24, "olculen", yaz(o));
        kitapligaDon();
    }
}
