package com.efnotes.tamtest;

import android.view.KeyEvent;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.json.JSONObject;

/** Ayarların gerçekten bir işe yarayıp yaramadığı: değer yazılır, uygulama açılır, davranış ölçülür. */
final class Etki extends Ortak {
    Etki(Surucu s) { super(s); }

    static final String K = "Kucuk0";

    /** Ayar dosyasına değerleri yazar ve uygulamayı yeniden açar; ayarın dosyadan okunduğu da böylece sınanır. */
    void ayar(Object... kv) {
        s.sh("am force-stop " + Surucu.PKT);
        bekle(350);
        try {
            JSONObject o = new JSONObject(s.sh("su 0 cat " + Ayarlar.DOSYA));
            JSONObject p = o.getJSONObject("prefs");
            for (int i = 0; i + 1 < kv.length; i += 2) p.put((String) kv[i], kv[i + 1]);
            s.dosya("ayar.json", o.toString().getBytes(StandardCharsets.UTF_8));
            String yol = "/data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/ayar.json";
            s.sh("su 0 cp " + yol + " " + Ayarlar.DOSYA);
        } catch (Exception e) { s.not("ayar-yazilamadi", e.toString()); }
        s.baslat(true);
        kitaplikBekle(15000);
        bekle(900);
        s.durul(2500);
    }

    private double isik() { int[] p = s.kucuk(24, 40); long t = 0; for (int c : p) t += (c >> 16 & 255) + (c >> 8 & 255) + (c & 255); return t / 3.0 / p.length; }

    void parmakla(int n, float x, float y) {
        s.cokluDokun(n, x, y, 60);
    }

    void kos() {
        hazirla(K, "Kucuk1");
        // Parmakla çiz.
        for (boolean a : new boolean[]{false, true}) {
            ayar("finger_draws", a);
            Defter o = Defter.oku(s, K);
            ac(K); bekle(1500);
            new Araclar(s).sec("Kalem");
            s.kaydir(w * .6f, h * .5f, w * .7f, h * .52f, 220);
            Defter d = dosya(K, 2600);
            s.denetle("etki", "parmakla-ciz-" + a, (d.oge() - o.oge() == 1) == a, "eklenen", d.oge() - o.oge());
            kitapligaDon();
        }
        ayar("finger_draws", false);
        // Ses tuşları.
        for (boolean a : new boolean[]{false, true}) {
            ayar("volume_keys_turn_pages", a);
            ac(K); bekle(1800); s.durul(2000);
            int[] g = sayfaResmi();
            s.tus(KeyEvent.KEYCODE_VOLUME_DOWN); bekle(1500); s.durul(2000);
            double f = Surucu.fark(g, sayfaResmi());
            s.denetle("etki", "ses-tusu-" + a, f > 1.0 == a, "fark", f);
            kitapligaDon();
        }
        // Çok parmaklı dokunma: geri al, yinele, hata ayıklama.
        ayar("two_finger_tap", "undo", "three_finger_tap", "redo", "four_finger_tap", "debug", "volume_keys_turn_pages", false);
        ac(K); bekle(1500);
        new Araclar(s).sec("Kalem");
        Defter o = dosya(K, 1500);
        yaz(1, w * .6f, h * .4f);
        Defter d = dosya(K, 2600);
        parmakla(2, w * .5f, h * .6f);
        s.denetle("etki", "iki-parmak-geri-al", dosya(K, 2600).oge() == o.oge());
        parmakla(3, w * .5f, h * .6f);
        s.denetle("etki", "uc-parmak-yinele", dosya(K, 2600).oge() == d.oge());
        int[] g = s.kucuk(48, 80);
        parmakla(4, w * .5f, h * .6f); bekle(900);
        s.resim("dort-parmak");
        s.denetle("etki", "dort-parmak-gosterge", Surucu.fark(g, s.kucuk(48, 80)) > .3);
        parmakla(4, w * .5f, h * .6f); bekle(500);
        kitapligaDon();
        // Sekmeler.
        ayar("open_in_tabs", true);
        ac(K); bekle(1200); s.dok("sekmeli"); kitapligaDon(); ac("Kucuk1"); bekle(1200);
        s.denetle("etki", "sekmeler-gorunur", s.var(K) || s.bul(x -> x.isim().contains(K)) != null);
        s.dok("iki-sekme");
        for (int i = 0; i < 20; i++) { Surucu.Dugum t = s.bul(x -> x.isim().contains(K) && x.r.top < 200); if (t != null) s.dokun(t.x(), t.y()); bekle(350); t = s.bul(x -> x.isim().contains("Kucuk1") && x.r.top < 200); if (t != null) s.dokun(t.x(), t.y()); bekle(350); }
        s.denetle("etki", "sekme-gecisi-40", s.ayakta("sekme"));
        kitapligaDon();
        ayar("open_in_tabs", false);
        // Ekranı açık tut.
        for (boolean a : new boolean[]{true, false}) {
            ayar("keep_screen_on", a);
            ac(K); bekle(1200);
            boolean acik = s.sh("dumpsys window windows").matches("(?s).*" + Surucu.PKT + "[^}]*\\}[\\s\\S]{0,1500}?KEEP_SCREEN_ON.*");
            s.denetle("etki", "ekrani-acik-tut-" + a, acik == a, "bayrak", acik);
            kitapligaDon();
        }
        // Tam ekran.
        for (boolean a : new boolean[]{true, false}) {
            ayar("start_fullscreen", a);
            String v = s.sh("dumpsys window");
            boolean gizli = v.matches("(?s).*type=statusBars[^\\n]*visible=false.*");
            s.not("durum-cubugu-" + a, gizli);
            s.resim("tam-ekran-" + a);
        }
        ayar("start_fullscreen", true);
        // Görünüm modu.
        double acikIsik = isik();
        for (String m : new String[]{"dark", "oled", "light"}) {
            ayar("ui_appearance", m);
            double i = isik();
            s.denetle("etki", "mod-" + m, m.equals("light") ? i > 150 : i < 110, "isik", i, "acik", acikIsik);
            s.resim("mod-kitaplik-" + m);
            ac(K); bekle(1500); s.resim("mod-defter-" + m); kitapligaDon();
        }
        // Kütüphane ayarları.
        ayar("show_extensions", true);
        s.denetle("etki", "uzanti-gorunur", s.bul(x -> x.isim().contains(".efnotes")) != null);
        ayar("show_extensions", false, "tap_previews", true);
        s.denetle("etki", "uzanti-gizli", s.bul(x -> x.isim().contains(".efnotes")) == null);
        Surucu.Dugum q = kapak(K);
        s.dokun(q.x(), q.y() - 100); bekle(1800); s.dok("onizleme");
        s.denetle("etki", "dokununca-onizleme", !defterde());
        kitapligaDon();
        ayar("tap_previews", false);
        // Yakınlaştırma sınırı.
        ayar("max_zoom_enabled", true, "max_zoom_percent", 150);
        ac(K); bekle(1500);
        for (int i = 0; i < 4; i++) { yakin(); bekle(250); }
        s.dok("en-cok-150");
        Surucu.Dugum z = s.bul(x -> x.yazi.matches("%?\\s?\\d+\\s?%?") && x.r.top > h * .7f);
        s.not("en-cok-150-gosterge", z == null ? "yok" : z.yazi);
        kitapligaDon();
        ayar("max_zoom_enabled", false);
        // Kenarlık ve boşluk.
        ac(K); bekle(1500); s.durul(2000); int[] a0 = sayfaResmi(); kitapligaDon();
        ayar("side_margin", 60.0); ac(K); bekle(1500); s.durul(2000);
        s.denetle("etki", "sayfa-cevresi-boslugu", Surucu.fark(a0, sayfaResmi()) > 1); s.resim("bosluk-60"); kitapligaDon();
        ayar("side_margin", 16.0);
        // Çizgi sonunda bekleyince şekle dönsün.
        for (boolean a : new boolean[]{true, false}) {
            ayar("detect_shapes", a);
            ac(K); bekle(1500); new Araclar(s).sec("Kalem");
            Defter b = dosya(K, 1500);
            float cx = w * .7f, cy = h * .5f;
            float[][] daire = new float[33][];
            for (int i = 0; i < 33; i++) daire[i] = new float[]{cx + (float) Math.cos(i * Math.PI / 16) * 90, cy + (float) Math.sin(i * Math.PI / 16) * 88};
            s.yol(daire, 700, Surucu.KALEM, 900);
            List<String> y = dosya(K, 2800).yeniler(b);
            s.denetle("etki", "sekle-cevir-" + a, y.size() == 1 && y.get(0).startsWith("shape") == a, "yeni", String.join(";", y));
            s.dokunAd("Geri al", 1000); kitapligaDon();
        }
        // Çubuk: bütün konum, stil ve boy bileşimleri.
        for (String konum : new String[]{"top", "bottom", "left", "right"}) for (boolean yuzen : new boolean[]{true, false}) for (String boy : new String[]{"compact", "regular", "comfortable"}) {
            ayar("toolbar_position", konum, "toolbar_floating", yuzen, "toolbar_size", boy);
            ac(K); bekle(1300);
            List<Surucu.Dugum> l = s.ekran();
            Surucu.Dugum kalem = Surucu.bul(l, "Kalem"), ev = Surucu.bul(l, "Kütüphane");
            boolean icinde = true;
            for (Surucu.Dugum x : l) if (x.tik && (x.r.left < 0 || x.r.top < 0 || x.r.right > w || x.r.bottom > h)) icinde = false;
            s.kareSifirla();
            ileri(); bekle(900); geriSayfa(); bekle(900);
            s.denetle("etki", "cubuk-" + konum + (yuzen ? "-yuzen-" : "-sabit-") + boy, kalem != null && ev != null && icinde && defterde(), "uiEn", s.kareOku().uiEn);
            s.resim("cubuk-" + konum + (yuzen ? "-yuzen-" : "-sabit-") + boy);
            Surucu.Dugum t = Surucu.bul(l, "Silgi");
            if (t != null) { s.dokun(t.x(), t.y()); bekle(300); s.dokun(t.x(), t.y()); bekle(500); boolean tas = false; for (Surucu.Dugum x : s.ekran()) if (x.r.left < -1 || x.r.top < -1 || x.r.right > w + 1 || x.r.bottom > h + 1) tas = true; s.denetle("etki", "cubuk-menu-tasmiyor-" + konum + "-" + boy + "-" + yuzen, !tas); s.geri(); bekle(300); }
            kitapligaDon();
        }
        ayar("toolbar_position", "top", "toolbar_floating", true, "toolbar_size", "regular");
        // Görünüm bileşimleri: köşe × cam × masa.
        for (String kose : new String[]{"sharp", "soft"}) for (boolean cam : new boolean[]{true, false}) for (String masa : new String[]{"plain", "glow", "aurora", "night"}) {
            ayar("corner_style", kose, "liquid_glass", cam, "desk_style", masa);
            ac(K); bekle(1200); s.resim("bilesim-" + kose + "-" + cam + "-" + masa);
            s.denetle("etki", "bilesim-" + kose + "-" + cam + "-" + masa, defterde() && s.ayakta("bilesim"));
            kitapligaDon();
        }
    }
}
