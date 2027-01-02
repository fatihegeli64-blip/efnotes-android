package com.efnotes.tamtest;

import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONObject;

/** Kişiselleştirme: her yeni ekran kullanıcı gibi açılır, seçim yapılır, resmi çekilir; seçimin dosyaya ve ekrana geçtiği denetlenir. */
final class Kisisel extends Ortak {
    private final Vitrin v;
    private final ResimSayfa rs;
    private final Kitaplik kit;
    private final Araclar arac;
    private final Ek ek;

    Kisisel(Surucu s) { super(s); v = new Vitrin(s); rs = new ResimSayfa(s); kit = new Kitaplik(s); arac = new Araclar(s); ek = new Ek(s); }

    private void bolum(String hangi, String ad, Runnable r) {
        if (!hangi.equals("hepsi") && !(" " + hangi.replace(',', ' ') + " ").contains(" " + ad + " ")) return;
        try { r.run(); } catch (RuntimeException e) { de("hata-" + ad, false, "iz", android.util.Log.getStackTraceString(e)); }
        s.dok("son-" + ad);
        s.ayakta(ad);
        s.sh("settings put system user_rotation 0");
        for (int i = 0; i < 4 && !rs.bizde(); i++) { s.geri(); bekle(800); }
    }

    void kos(String b) {
        v.kur(); v.gul();
        bolum(b, "gorunum", this::gorunum);
        bolum(b, "cubuk", this::cubuk);
        bolum(b, "yuz", this::yuz);
        bolum(b, "zemin", this::zemin);
        bolum(b, "kapak", this::kapaklar);
        bolum(b, "kagit", this::kagit);
        bolum(b, "ajanda", this::ajanda);
        bolum(b, "resim", this::resim);
        bolum(b, "masa", this::masa);
        bolum(b, "ayrinti", this::ayrinti);
        bolum(b, "yatay", this::yatay);
    }

    private boolean de(String ad, boolean tamam, Object... e) { return s.denetle("kisisel", ad, tamam, e); }

    private JSONObject tercih() {
        try { return new JSONObject(s.sh("su 0 cat " + Ayarlar.DOSYA)).getJSONObject("prefs"); } catch (Exception e) { return new JSONObject(); }
    }

    private boolean tercihOlur(String ad, String deger) {
        for (int i = 0; i < 12; i++) { if (tercih().optString(ad).equalsIgnoreCase(deger)) return true; bekle(400); }
        s.not("tercih", ad + "=" + tercih().optString(ad) + " beklenen " + deger);
        return false;
    }

    /** En son çizilen [ad]: pencerenin içindeki. */
    private boolean bas(String ad, long ms) {
        if (s.bekle(ad, ms) == null) { s.not("bulunamadi", ad); return false; }
        bekle(350);
        Surucu.Dugum d = s.sonuncu(ad);
        if (d == null) return false;
        s.dokun(d.x(), d.y()); bekle(900);
        return true;
    }

    /** Pencerenin sağ yarısında [ad]'ın en üstteki; görünmüyorsa aşağı inilerek aranır. */
    private Surucu.Dugum sagda(String ad, boolean enUst) {
        for (int i = 0; i < 9; i++) {
            Surucu.Dugum e = null;
            for (Surucu.Dugum d : s.ekran()) if (d.r.centerX() > w * .42f && Surucu.uyar(d, ad) && (e == null || (enUst ? d.y() < e.y() : d.y() > e.y()))) e = d;
            if (e != null) { if (i > 0) bekle(500); return e; }
            s.kaydir(w * .7f, h * .7f, w * .7f, h * .45f, 420); bekle(800);
        }
        return null;
    }

    private boolean sagdaBas(String ad, boolean enUst) {
        Surucu.Dugum d = sagda(ad, enUst);
        if (d == null) { s.not("bulunamadi", ad); return false; }
        s.dokun(d.x(), d.y()); bekle(1100);
        return true;
    }

    /** Kütüphaneden Ayarlar > [p] > [alt]. */
    private boolean ayarSayfasi(String p, String alt) {
        kitapligaDon(); bas("Sol Menüyü Aç", 4000); bas("Ayarlar", 3000); bekle(1300);
        Surucu.Dugum d = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.r.centerX() < w * .42f && Surucu.uyar(x, p)) return x; return null; }, 4000);
        if (d == null) return de("ayar-" + p, false);
        s.dokun(d.x(), d.y()); bekle(1500);
        if (alt == null) return true;
        if (!sagdaBas(alt, true)) return de("ayar-" + alt, false);
        bekle(900);
        return true;
    }

    private boolean tut(String ad) { Surucu.Dugum d = kapak(ad); if (d == null) { s.not("kapak-yok", ad); return false; } s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(1100); return true; }

    /** Defteri açar, kapağı çevirir, sayfa oturunca resmini çeker. */
    private boolean defterResmi(String ad, String resim) {
        kitapligaDon();
        if (ac(ad) < 0) return de("acilir-" + resim, false);
        bekle(2600); panel(false); ileri(); bekle(3200);
        v.cek(resim);
        return true;
    }

    private TreeSet<String> dosyalar() { TreeSet<String> t = new TreeSet<>(); for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.contains(".")) t.add(x.trim()); return t; }

    private String yeniDosya(TreeSet<String> once) {
        for (int i = 0; i < 60; i++) { TreeSet<String> y = dosyalar(); y.removeAll(once); if (!y.isEmpty()) return y.first().replaceAll("\\.\\w+$", ""); bekle(500); }
        return null;
    }

    // ---- 1 · hazır görünümler ----

    private void gorunum() {
        String[][] l = {{"Gül", "linen", "light"}, {"Lavanta", "daylight", "light"}, {"Deniz", "felt", "light"}, {"Orman", "oak", "light"}, {"Kahve", "walnut", "light"}, {"Gece", "night", "dark"}};
        if (!ayarSayfasi("Görünüm", null)) return;
        v.cek("gor-ilk"); s.dok("gor-ilk");
        s.kaydir(w * .7f, h * .7f, w * .7f, h * .35f, 500); bekle(1200); v.cek("gor-ilk-alt");
        // Önce elle bir görünüm kurulur: hazırlardan biri seçilince kaybolmamalı.
        sagdaBas("Deri", false); bekle(900);
        de("elle-masa", tercihOlur("desk_style", "leather"));
        for (int i = 0; i < 4; i++) { s.kaydir(w * .7f, h * .4f, w * .7f, h * .75f, 300); bekle(400); }
        bekle(900); v.cek("gor-kendi");
        for (String[] x : l) {
            if (!ayarSayfasi("Görünüm", null)) continue;
            if (!sagdaBas(x[0], true)) { de("gor-" + x[0], false); continue; }
            bekle(1200); v.cek("gor-" + x[0]);
            de("gor-" + x[0], tercihOlur("desk_style", x[1]) && tercih().optString("ui_appearance", "light").replace("system", "light").equals(x[2]), "masa", tercih().optString("desk_style"), "mod", tercih().optString("ui_appearance"));
            de("gor-kendi-durur-" + x[0], tercih().optJSONObject("own_look") != null && "leather".equals(tercih().optJSONObject("own_look").optString("desk")), "kendi", String.valueOf(tercih().opt("own_look")));
            kitapligaDon(); bekle(1500); v.cek("gor-" + x[0] + "-raf");
            defterResmi("Botanik", "gor-" + x[0] + "-defter");
            if (x[0].equals("Gece")) {
                Surucu.Dugum p = s.cubukta("Kalem"); if (p != null) { s.dokun(p.x(), p.y()); bekle(900); if (!s.menuAcik()) { s.dokun(p.x(), p.y()); bekle(900); } v.cek("gor-Gece-kalem"); v.menuKapat(); }
                arac.sec("Kalem"); yaz(6, w * .62f, h * .8f); bekle(700); v.cek("gor-Gece-yazi");
            }
            s.baslat(true); kitaplikBekle(15000); bekle(900);
        }
        ayarSayfasi("Görünüm", null); sagdaBas("Kendi Görünümüm", true); bekle(900); v.cek("gor-kendine-doner");
        de("gor-kendine-doner", tercihOlur("desk_style", "leather") && tercih().optString("ui_appearance", "light").equals("light"), "masa", tercih().optString("desk_style"));
        sagdaBas("Sade", true); bekle(900); de("gor-Sade", tercihOlur("desk_style", "plain") || tercih().optString("desk_style").isEmpty());
        kitapligaDon();
    }

    // ---- üst çubuk: adlar, görünüm, kalemler ----

    private void cubuk() {
        defterResmi("Botanik", "cubuk-adsiz"); s.dok("cubuk-adsiz");
        // Parmakla basılı tutunca düğmenin adı çıkar.
        Surucu.Dugum d = s.cubukta("Kement");
        if (d != null) {
            boolean[] gordu = {false};
            s.kalkmadan = () -> { v.cek("cubuk-ad-tutunca"); for (Surucu.Dugum x : s.ekran()) if (x.yazi.equals("Kement")) gordu[0] = true; };
            s.yol(new float[][]{{d.x(), d.y()}, {d.x(), d.y()}}, 900, Surucu.PARMAK, 300); bekle(600);
            de("tutunca-ad", gordu[0]);
        } else de("kement-yok", false);
        kapat();
        if (ayarSayfasi("Araç Çubuğu", null)) {
            v.cek("cubuk-ayar"); s.dok("cubuk-ayar"); sagdaBas("Adları Göster", true); bekle(700); v.cek("cubuk-ayar-adli");
            de("adlari-goster", tercihOlur("toolbar_names", "true"));
        }
        defterResmi("Botanik", "cubuk-adli");
        de("adlar-yazar", s.bul(x -> x.r.top < 125 && x.yazi.equals("Kement")) != null);
        kitapligaDon();
        String[] skin = {"rose", "linen", "wood", "leather", "night"}, kal = {"rose", "sea", "wood", "black", "pastel"}, boya = {"rose", "sea", "earth", "forest", "pastel"}, yer = {"top", "bottom", "left", "right", "top"};
        v.ayar("toolbar_names", false);
        if (ayarSayfasi("Araç Çubuğu", "Çubuk Görünümü")) { v.cek("cubuk-gorunumu"); sagdaBas("Ahşap", true); de("cubuk-ahsap", tercihOlur("toolbar_skin", "wood")); }
        if (ayarSayfasi("Kalem", "Kalem Görünümü")) { v.cek("kalem-gorunumu"); sagdaBas("Deniz", true); de("kalem-deniz", tercihOlur("pen_look", "sea")); }
        if (ayarSayfasi("Kalem", "Renk Takımı")) { v.cek("renk-takimi"); s.dok("renk-takimi"); sagdaBas("Pastel", true); de("renk-pastel", tercihOlur("ink_set", "pastel")); v.cek("renk-takimi-pastel"); }
        for (int i = 0; i < skin.length; i++) {
            v.ayar("toolbar_skin", skin[i], "pen_look", kal[i], "ink_set", boya[i], "toolbar_position", yer[i]);
            kitapligaDon(); Surucu.Dugum k = kapak("Botanik"); if (k == null) continue;
            s.dokun(k.x(), k.y() - (k.r.height() < 120 ? 150 : 0)); bekle(8000); ileri(); bekle(3200); v.cek("cubuk-" + skin[i] + "-" + yer[i]);
            if (yer[i].equals("top")) { Surucu.Dugum p = s.cubukta("Kalem"); if (p != null) { s.dokun(p.x(), p.y()); bekle(900); if (!s.menuAcik()) { s.dokun(p.x(), p.y()); bekle(900); } v.cek("kalem-penceresi-" + boya[i]); v.menuKapat(); } }
            s.baslat(true); kitaplikBekle(15000);
        }
        v.ayar("toolbar_skin", "plain", "pen_look", "classic", "ink_set", "classic", "toolbar_position", "top");
    }

    // ---- 8 · simge ve yazı tipi ----

    private String simge() { String[] o = s.sh("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " + Surucu.PKT).trim().split("\n"); return o[o.length - 1].trim(); }

    private void yuz() {
        if (ayarSayfasi("Görünüm", "Uygulama Simgesi")) {
            v.cek("simgeler"); s.dok("simgeler");
            String once = s.surec();
            TreeSet<String> gorulen = new TreeSet<>();
            for (String x : new String[]{"Krem", "Gül", "Lavanta", "Deniz", "Orman", "Siyah", "Gece"}) {
                sagdaBas(x, true); bekle(2500);
                String g = simge(); gorulen.add(g);
                s.not("simge-" + x, g);
                if (!s.var("Uygulama Simgesi")) { de("simge-uygulama-acik-" + x, false); break; }
            }
            v.cek("simge-gece");
            de("simgeler-degisir", gorulen.size() == 7, "gorulen", String.join(" ", gorulen));
            de("simge-degisince-kapanmaz", once.equals(s.surec()), "once", once, "sonra", s.surec());
            s.tus(KeyEvent.KEYCODE_HOME); bekle(2500); s.kaydir(w * .5f, h * .9f, w * .5f, h * .2f, 300); bekle(2500); v.cek("simge-cekmecede");
            s.tus(KeyEvent.KEYCODE_HOME); bekle(900);
            s.baslat(true); de("simge-gece-acilir", kitaplikBekle(15000));
            ayarSayfasi("Görünüm", "Uygulama Simgesi"); sagdaBas("Beyaz", true); bekle(2500);
            de("simge-beyaza-doner", !gorulen.contains(simge()), "simge", simge());
            s.baslat(true); kitaplikBekle(15000);
        }
        v.ayar("toolbar_names", true);
        for (String[] f : new String[][]{{"Yuvarlak", "round"}, {"Kitap", "book"}, {"El Yazısı", "hand"}, {"Düz", ""}}) {
            if (!ayarSayfasi("Görünüm", "Yazı Tipi")) continue;
            sagdaBas(f[0], true); bekle(900); v.cek("yazi-" + f[0]); de("yazi-" + f[0], tercihOlur("ui_font", f[1]));
            if (f[1].isEmpty()) break;
            kitapligaDon(); bekle(900); v.cek("yazi-" + f[0] + "-raf");
            yeni("Yeni defter"); s.bekle("Oluştur", 9000); bekle(2500); v.cek("yazi-" + f[0] + "-yeni"); kitapligaDon();
            defterResmi("Botanik", "yazi-" + f[0] + "-defter");
            Surucu.Dugum a = s.cubukta("Defter ayarları"); if (a != null) { s.dokun(a.x(), a.y()); bekle(1500); v.cek("yazi-" + f[0] + "-defter-ayarlari"); v.menuKapat(); }
            kitapligaDon();
        }
        v.ayar("toolbar_names", false);
    }

    // ---- 7 ve 13 · kütüphane zemini, klasör ----

    private void zemin() {
        kitapligaDon();
        for (String[] k : new String[][]{{"Dersler", "Mavi"}, {"Projeler", "Turuncu"}}) { yeni("Yeni klasör"); bekle(1200); s.bekle("Oluştur", 9000); bekle(900); kit.adYaz(k[0]); bas(k[1], 1500); bas("Oluştur", 2000); bekle(2500); }
        kitapligaDon();
        if (tut("Dersler") && bas("Klasörü Düzenle…", 2500)) {
            s.bekle("Bitti", 9000); bekle(2500); v.cek("klasor-duzenle"); s.dok("klasor-duzenle");
            bas("Puantiyeli", 2500); bas("Kurdele", 2500); bekle(900); v.cek("klasor-duzenle-secili"); bas("Bitti", 2000); bekle(2500);
        } else de("klasor-duzenle-acilir", false);
        kitapligaDon();
        if (tut("Projeler") && bas("Klasörü Düzenle…", 2500)) { s.bekle("Bitti", 9000); bekle(1500); bas("Çiçekli", 2500); bas("Etiket", 2500); bekle(600); bas("Bitti", 2000); bekle(2500); }
        kitapligaDon(); bekle(1500); v.cek("klasorler-suslu");
        s.baslat(true); kitaplikBekle(15000); s.durul(4000); bekle(1500); v.cek("klasorler-yeniden-acinca");
        for (String[] z : new String[][]{{"Kâğıt", "paper"}, {"Keten", "linen"}, {"Kareli", "grid"}, {"Suluboya", "water"}}) {
            if (!ayarSayfasi("Görünüm", "Kütüphane Zemini")) continue;
            if (z[1].equals("paper")) { v.cek("zemin-sayfasi"); s.dok("zemin-sayfasi"); }
            sagdaBas(z[0], true); de("zemin-" + z[0], tercihOlur("library_ground", z[1]));
            kitapligaDon(); bekle(1500); v.cek("zemin-" + z[0]);
        }
        v.galeriye("manzara1.jpg");
        if (ayarSayfasi("Görünüm", "Kütüphane Zemini") && sagdaBas("Fotoğrafın", true)) {
            boolean sec = rs.secilir(1); bekle(3500); v.cek("zemin-foto-sayfa");
            de("zemin-foto", sec && tercihOlur("library_ground", "photo"));
            kitapligaDon(); bekle(1500); v.cek("zemin-foto");
            s.baslat(true); kitaplikBekle(15000); s.durul(4000); bekle(1500); v.cek("zemin-foto-yeniden-acinca");
        }
        v.ayar("library_ground", "plain");
    }

    // ---- 2 ve 12 · kapak ----

    /** İlk sayfanın kapak şablonu; kapaksızsa "-". */
    private String kapakNe(String ad) {
        JSONObject o = ek.sayfalar(ad).optJSONObject(0);
        if (o == null || !o.optBoolean("cover", false)) return "-";
        JSONObject st = o.optJSONObject("style");
        return st == null ? "var" : Integer.toHexString(st.toString().hashCode());
    }

    private boolean kapakPenceresi(String ad) {
        kitapligaDon();
        if (!tut(ad) || !bas("Kapağı Düzenle…", 2500)) return de("kapak-penceresi-" + ad, false);
        s.bekle("Bitti", 9000);
        for (int i = 0; i < 40 && !s.var("Desenli"); i++) bekle(400);
        bekle(2500);
        return true;
    }

    private void kapakBitti() { bas("Bitti", 2500); for (int i = 0; i < 60 && !kitaplikta(); i++) bekle(400); bekle(2500); }

    private void kapaklar() {
        v.galeriye("manzara1.jpg"); v.galeriye("manzara2.jpg"); v.galeriye("kahve.jpg");
        int once = ek.sayfalar("Fizik").length();
        String k0 = kapakNe("Fizik");
        if (kapakPenceresi("Fizik")) {
            v.cek("kapak-hazir"); s.dok("kapak-hazir");
            bas("Desenli", 2500); bekle(2500); v.cek("kapak-desenli"); s.dok("kapak-desenli");
            bas("Çiçekli", 2500); bekle(900); bas("Oval", 1500); bas("Zarif", 1500); bekle(900); v.cek("kapak-desenli-secili");
            s.kaydir(w / 2, h * .75f, w / 2, h * .45f, 450); bekle(1200); v.cek("kapak-desenli-alt"); s.dok("kapak-desenli-alt");
            bas("Zarif", 1500); bekle(900); kapakBitti(); v.cek("kapak-desenli-raf");
            de("kapak-desenli", !kapakNe("Fizik").equals(k0) && ek.sayfalar("Fizik").length() == once, "once", k0, "sonra", kapakNe("Fizik"), "sayfa", ek.sayfalar("Fizik").length() + "/" + once);
        }
        String k1 = kapakNe("Müzik");
        if (kapakPenceresi("Müzik")) {
            bas("Fotoğraflı", 2500); bekle(2500);
            if (!rs.bizde()) { s.not("secici-kendi-acildi", 1); } else { v.cek("kapak-foto-bos"); s.dok("kapak-foto-bos"); bas("Fotoğraf", 2500); bekle(1500); }
            boolean sec = rs.bizde() || rs.secilir(1); bekle(4500); v.cek("kapak-foto"); s.dok("kapak-foto");
            de("kapak-foto-secilir", sec);
            for (String y : new String[]{"Pencere", "Oval", "Polaroid", "Yarım", "Çerçeve"}) { bas(y, 1500); bekle(1100); v.cek("kapak-foto-" + y); }
            bas("Polaroid", 1500); bekle(900); kapakBitti(); v.cek("kapak-foto-raf");
            de("kapak-foto", !kapakNe("Müzik").equals(k1), "sonra", kapakNe("Müzik"));
        }
        defterResmi("Fizik", "kapak-desenli-defter-ici"); kapat();
        kitapligaDon(); if (ac("Müzik") >= 0) { bekle(3000); v.cek("kapak-foto-acik"); kapat(); }
        // Yeniden düzenlenince aynı seçimler gelir.
        if (kapakPenceresi("Müzik")) { v.cek("kapak-foto-yeniden"); s.dok("kapak-foto-yeniden"); }
        s.baslat(true); kitaplikBekle(15000); s.durul(4000); bekle(1500); v.cek("kapaklar-yeniden-acinca");
    }

    // ---- 4 ve 15 · süslü kâğıt, ilk sayfa ----

    private void kagit() {
        kitapligaDon(); TreeSet<String> once = dosyalar();
        yeni("Yeni defter"); s.bekle("Oluştur", 9000); bekle(2500); v.cek("yeni-defter"); s.dok("yeni-defter");
        bas("Desenli", 2500); bekle(2000); v.cek("yeni-defter-desenli"); bas("Hazır", 2500); bekle(900);
        bas("Sayfa", 2500); bekle(1500); v.cek("yeni-defter-sayfa"); s.dok("yeni-defter-sayfa");
        if (s.var("Tüm Şablonlar")) { bas("Tüm Şablonlar", 2000); bekle(1500); }
        Surucu.Dugum c = null;
        for (int i = 0; i < 14 && c == null; i++) { c = s.bul("Papatya"); if (c == null) { s.kaydir(w / 2, h * .75f, w / 2, h * .45f, 450); bekle(900); } }
        v.cek("suslu-kagitlar"); s.dok("suslu-kagitlar");
        de("suslu-kagitlar", c != null);
        bas("Çiçekli", 2500); bekle(1200);
        for (int i = 0; i < 16 && !s.var("İlk Sayfa"); i++) { s.kaydir(w / 2, h * .4f, w / 2, h * .8f, 300); bekle(600); }
        bekle(700); v.cek("yeni-defter-cicekli");
        if (bas("İlk Sayfa", 2500)) {
            s.bekle("Bitti", 6000); bekle(2000); v.cek("ilk-sayfa"); s.dok("ilk-sayfa");
            bas("Çelenk", 2500); bekle(1200);
            Surucu.Dugum a = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 3000);
            if (a != null) { s.yaziGir(a, "Ada"); bekle(700); s.geri(); bekle(900); }
            if (!s.var("Çelenk")) { bas("İlk Sayfa", 2500); bekle(1500); bas("Çelenk", 2000); }
            bekle(900); v.cek("ilk-sayfa-celenk"); bas("Bitti", 2500); bekle(1500);
        } else de("ilk-sayfa-satiri", false);
        v.cek("yeni-defter-hazir"); bas("Oluştur", 3000);
        de("ilk-sayfali-olusur", defterBekle(30000));
        bekle(3500); String ad = yeniDosya(once);
        v.cek("ilk-sayfa-kapak");
        v.duraklar("ilk-sayfa-cevirme", new float[][]{{w * .72f, h * .6f}, {w * .5f, h * .58f}, {w * .3f, h * .58f}, {w * .1f, h * .6f}}); bekle(3000);
        v.cek("ilk-sayfa-acik"); ileri(); bekle(2800); v.cek("cicekli-sayfa"); bekle(2500);
        int n = ad == null ? -1 : ek.sayfalar(ad).length();
        s.not("ilk-sayfali-defter", ad + " " + n);
        // Açık defterde kaldırılır, geri alınınca döner.
        if (ad != null && ayarPenceresi("İlk Sayfa")) {
            s.bekle("Bitti", 6000); bekle(1500); v.cek("ilk-sayfa-defterde"); bas("Yok", 2500); bekle(700); bas("Bitti", 2500); bekle(1500);
            if (s.var("İlk Sayfayı Kaldır")) bas("İlk Sayfayı Kaldır", 2000);
            bekle(4500); int m = ek.sayfalar(ad).length();
            de("ilk-sayfa-kalkar", m < n, "once", n, "sonra", m); v.cek("ilk-sayfa-kalkti");
            s.cubukta("Geri al"); s.dokunAd("Geri al", 2000); bekle(4500); m = ek.sayfalar(ad).length();
            de("ilk-sayfa-geri-alinir", m == n, "once", n, "sonra", m);
        } else de("ilk-sayfa-defterde", false);
        kapat(); kitapligaDon();
    }

    /** Açık defterde Defter Ayarları > [satir]. */
    private boolean ayarPenceresi(String satir) {
        v.menuKapat(); Surucu.Dugum a = s.cubukta("Defter ayarları"); if (a == null) { s.not("defter-ayarlari-yok", 1); return false; }
        s.dokun(a.x(), a.y()); bekle(1500);
        return bas(satir, 3000);
    }

    // ---- 9 · ajanda tasarımları ----

    private void ajanda() {
        for (String t : new String[]{"Pastel", "Çiçekli", "Sade", "Kraft", "Gece", "Klasik"}) {
            kitapligaDon(); TreeSet<String> once = dosyalar();
            yeni("Ajanda"); s.bekle("Oluştur", 9000); bekle(3000);
            if (t.equals("Pastel")) { v.cek("yeni-ajanda"); s.dok("yeni-ajanda"); }
            for (int i = 0; i < 5 && !s.var(t); i++) { s.kaydir(w / 2, h * .7f, w / 2, h * .5f, 400); bekle(800); }
            de("ajanda-tasarim-" + t, bas(t, 3000)); bekle(2500); v.cek("yeni-ajanda-" + t);
            long b = simdi(); bas("Oluştur", 3000);
            boolean oldu = defterBekle(90000);
            s.yaz(Surucu.j("tur", "ajanda-olusma", "tasarim", t, "ms", simdi() - b));
            de("ajanda-olusur-" + t, oldu); if (!oldu) continue;
            bekle(5000); String ad = yeniDosya(once); panel(false); v.cek("ajanda-" + t + "-kapak");
            for (int i = 1; i <= 3; i++) { ileri(); bekle(3200); v.cek("ajanda-" + t + "-" + i); }
            arac.sec("Kalem"); yaz(6, w * .6f, h * .5f); bekle(3500); v.cek("ajanda-" + t + "-yazi");
            de("ajanda-yazilir-" + t, ad != null && Defter.oku(s, ad).oge() >= 6, "dosya", ad);
            kapat(); bekle(900);
        }
        bekle(2500); v.cek("ajandalar-raf");
        // Günlük de aynı tasarımlarla.
        kitapligaDon(); yeni("Günlük"); s.bekle("Oluştur", 9000); bekle(3000); bas("Çiçekli", 3000); bekle(2500); v.cek("yeni-gunluk-cicekli"); bas("Oluştur", 3000);
        if (defterBekle(90000)) { bekle(4500); panel(false); ileri(); bekle(3200); v.cek("gunluk-cicekli"); kapat(); }
    }

    // ---- 11 ve 16 · çerçeve, damga ----

    private void resim() {
        v.galeriye("manzara1.jpg");
        kitapligaDon(); ac("Astronomi"); bekle(2500); panel(false); ileri(); bekle(3000);
        int o0 = Defter.oku(s, "Astronomi").oge();
        arac.sec("Kaydır"); s.cubukta("Fotoğraf");
        de("foto-dugmesi", s.dokunAd("Fotoğraf", 2500));
        boolean sec = rs.secilir(1); bekle(4500); v.cek("foto-kondu"); s.dok("foto-kondu");
        de("foto-konur", sec);
        if (bas("Çerçeve", 3000)) {
            s.bekle("Bitti", 9000); bekle(2500); v.cek("cerceve"); s.dok("cerceve");
            for (String f : new String[]{"Beyaz Kenar", "Pul", "Yuvarlak", "Albüm Köşesi", "Film", "Eski Fotoğraf", "Polaroid"}) { bas(f, 2500); bekle(900); v.cek("cerceve-" + f); }
            bas("Bitti", 2500); bekle(4500); v.cek("cerceve-sayfada"); s.dok("cerceve-sayfada");
            int o1 = Defter.oku(s, "Astronomi").oge();
            de("cerceve-takilir", o1 == o0 + 1, "once", o0, "sonra", o1);
            // Çerçeveli resim yeniden çerçevelenir: seçim ve yazı durur.
            if (bas("Çerçeve", 3000)) { s.bekle("Bitti", 9000); bekle(2000); v.cek("cerceve-yeniden"); bas("Çerçevesiz", 2500); bas("Bitti", 2500); bekle(3500); v.cek("cerceve-kalkti"); }
            s.cubukta("Geri al"); s.dokunAd("Geri al", 2000); bekle(2500); v.cek("cerceve-geri-alindi");
        } else de("cerceve-dugmesi", false);
        s.dokun(w * .5f, h * .93f); bekle(900);
        ileri(); bekle(3000);
        int d0 = Defter.oku(s, "Astronomi").oge(), kondu = 0;
        for (String[] m : new String[][]{{"tarih", "0"}, {"ÖNEMLİ", "1"}, {"muhur", "2"}, {"Kalp", "3"}}) {
            arac.sec("Kaydır"); s.dokunAd("Stickerlar", 2500); bekle(1100);
            if (!bas("Damgalar", 3000)) { de("damgalar-satiri", false); break; }
            bekle(2500); if (m[1].equals("0")) { v.cek("damgalar"); s.dok("damgalar"); }
            List<Surucu.Dugum> l = new ArrayList<>();
            for (Surucu.Dugum x : s.ekran()) if (x.tik && x.r.top > 200 && x.r.width() > 60 && x.yazi.isEmpty() && !x.ad.isEmpty() && !Surucu.uyar(x, "Damgalar")) l.add(x);
            Surucu.Dugum z = m[1].equals("1") || m[1].equals("3") ? s.sonuncu(m[0]) : null;
            if (m[1].equals("3") && z == null) { s.kaydir(w * .5f, h * .6f, w * .5f, h * .3f, 400); bekle(900); v.cek("damgalar-alt"); z = s.sonuncu(m[0]); }
            if (z == null && !l.isEmpty()) z = l.get(m[1].equals("2") ? Math.min(8, l.size() - 1) : 0);
            if (z == null) { de("damga-" + m[0], false); v.menuKapat(); continue; }
            s.not("damga-" + m[0], z.isim() + " " + z.r.toShortString());
            s.dokun(z.x(), z.y()); bekle(2500); kondu++; v.cek("damga-" + m[0]);
            s.kaydir(w * .5f, h * .5f, w * (.3f + .13f * kondu), h * (.3f + .1f * kondu), 700); bekle(700); s.dokun(w * .5f, h * .93f); bekle(900);
        }
        bekle(3000); v.cek("damgalar-sayfada");
        int d1 = Defter.oku(s, "Astronomi").oge();
        de("damgalar-konur", d1 == d0 + 4, "once", d0, "sonra", d1, "kondu", kondu);
        kapat(); ac("Astronomi"); bekle(2500); ileri(); bekle(2500); v.cek("cerceve-damga-yeniden-acinca"); kapat();
    }

    // ---- 10 · masa süsleri ----

    private final String[][] SUS = {{"Yaprak Gölgesi", "leaves"}, {"Kahve Molası", "coffee"}, {"Lavanta", "lavender"}, {"Sonbahar", "autumn"}, {"Deniz Kıyısı", "sea"}, {"Kış", "winter"}};

    private void masa() {
        for (String[] x : SUS) {
            if (!ayarSayfasi("Görünüm", "Masa Süsleri")) continue;
            if (x[1].equals("leaves")) { v.cek("sus-sayfasi"); s.dok("sus-sayfasi"); }
            sagdaBas(x[0], true); de("sus-" + x[0], tercihOlur("desk_decor", x[1]));
            defterResmi("Botanik", "sus-" + x[0]);
            if (x[1].equals("coffee") || x[1].equals("leaves")) { yakin(); bekle(1200); v.cek("sus-" + x[0] + "-yakin"); sigdir(); bekle(900); v.cek("sus-" + x[0] + "-sigdi"); }
            s.baslat(true); kitaplikBekle(15000);
        }
        if (ayarSayfasi("Görünüm", "Masa Süsleri")) { sagdaBas("Süsleri Kaldır", true); de("sus-kalkar", tercihOlur("desk_decor", "") || tercihOlur("desk_decor", "none")); }
        v.ayar("desk_style", "plain");
    }

    private void yatay() {
        for (String[] x : new String[][]{{"leaves", "daylight"}, {"coffee", "oak"}, {"sea", "sand"}, {"winter", "leather"}}) {
            s.sh("settings put system user_rotation 0"); bekle(2500);
            v.ayar("desk_decor", x[0], "desk_style", x[1]);
            s.sh("settings put system accelerometer_rotation 0"); s.sh("settings put system user_rotation 1"); bekle(4500);
            ac("Botanik"); bekle(3500); s.kaydir(h * .72f, w * .55f, h * .3f, w * .55f, 220); bekle(3500); v.cek("yatay-" + x[0]);
            if (x[0].equals("leaves")) { s.dokunAd("Stickerlar", 2500); bekle(900); bas("Damgalar", 3000); bekle(2500); v.cek("yatay-damgalar"); v.menuKapat(); }
            s.baslat(true); kitaplikBekle(15000);
        }
        s.sh("settings put system user_rotation 0"); bekle(3000);
        v.ayar("desk_decor", "none", "desk_style", "plain");
    }

    // ---- 3 · defter ayrıntıları ----

    private void ayrinti() {
        defterResmi("Gezi", "ayrinti-once");
        if (!ayarPenceresi("Defter Ayrıntıları")) { de("ayrinti-satiri", false); return; }
        bekle(1800); v.cek("ayrinti-sayfasi"); s.dok("ayrinti-sayfasi");
        // Renk noktaları satır satır dizilidir: her satırda boş noktadan sonraki.
        for (String satir : new String[]{"Ayraç Kurdelesi", "Lastik Bant", "Sayfa Kenarı"}) {
            Surucu.Dugum b = s.sonuncu(satir); if (b == null) { de("ayrinti-" + satir, false); continue; }
            List<Surucu.Dugum> l = new ArrayList<>();
            for (Surucu.Dugum x : s.ekran()) if (x.tik && x.r.width() < 110 && x.r.centerY() > b.r.top - 10 && x.r.centerY() < b.r.bottom + 90) l.add(x);
            l.sort((p, q) -> Integer.compare(p.r.left, q.r.left));
            int i = satir.equals("Sayfa Kenarı") ? 2 : 1;
            s.not("ayrinti-" + satir, l.toString());
            if (l.size() > i) { s.dokun(l.get(i).x(), l.get(i).y()); bekle(900); } else de("ayrinti-noktalar-" + satir, false);
        }
        bekle(700); v.cek("ayrinti-secili"); v.menuKapat(); bekle(1500); v.cek("ayrinti-kurdele-altin");
        v.duraklar("ayrinti-cevirme", new float[][]{{w * .95f, h * .7f}, {w * .7f, h * .66f}, {w * .45f, h * .64f}, {w * .2f, h * .68f}}); bekle(3000); v.cek("ayrinti-cevrildi");
        yakin(); bekle(1200); v.cek("ayrinti-yakin"); sigdir();
        if (ayarPenceresi("Defter Ayrıntıları")) { bekle(1200); bas("Spiral", 2500); bekle(900); v.cek("ayrinti-spiral-secili"); v.menuKapat(); bekle(1500); v.cek("ayrinti-spiral");
            v.duraklar("spiral-cevirme", new float[][]{{w * .95f, h * .7f}, {w * .7f, h * .66f}, {w * .45f, h * .64f}, {w * .2f, h * .68f}}); bekle(3000); }
        bekle(2500); String make = ek.ust("Gezi", "book"); s.not("ayrinti-dosyada", make);
        de("ayrinti-saklanir", make.contains("spiral") && make.contains("ribbon") && make.contains("band") && make.contains("edge"), "make", make);
        kapat(); bekle(2500); v.cek("ayrinti-raf");
        if (ac("Gezi") >= 0) { bekle(3000); v.cek("ayrinti-kapak-acik"); ileri(); bekle(2800); v.cek("ayrinti-yeniden-acinca"); kapat(); }
    }
}
