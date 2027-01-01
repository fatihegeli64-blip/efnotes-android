package com.efnotes.tamtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Bölüm 12 F ve G: her araç ve her sayfa işlemi; sonucu diskteki dosyadan okunur, geri al ve yinele ile sınanır. */
final class Araclar extends Ortak {
    Araclar(Surucu s) { super(s); }

    static final String K = "Kucuk0";
    static final String[][] KALEMLER = {{"Kalem", "stroke:pen"}, {"Kurşun kalem", "stroke:pencil"}, {"Kesik çizgi", "stroke:dashed"}, {"Kaligrafi", "stroke:calligraphy"}, {"Hız", "stroke:speed"}, {"Sivrilen", "stroke:taper"}, {"Fosforlu kalem", "stroke:highlighter"}};

    boolean menuAcik() { return s.menuAcik(); }

    /** Aracı eline alır; menüsü açıldıysa kapatır. Çubukta görünmüyorsa çubuğu kaydırır. */
    Surucu.Dugum sec(String ad) {
        Surucu.Dugum d = arac(ad);
        if (d == null) return null;
        s.dokun(d.x(), d.y());
        bekle(400);
        // Klavyesi de açık olan menüde ilk Geri yalnız klavyeyi indirir.
        for (int i = 0; i < 3 && menuAcik(); i++) { s.geri(); bekle(450); }
        // Elde olan araca basmak menüsünü açar; meşgul emülatörde menü geç gelir ve ilk çizginin dokunuşu onu kapatmakla geçer.
        bekle(700);
        for (int i = 0; i < 3 && menuAcik(); i++) { s.geri(); bekle(450); }
        return d;
    }

    Surucu.Dugum arac(String ad) { return s.cubukta(ad); }

    /** Kırk hücre dolunca baştan başlar, ama biraz kayarak: aynı yerdeki eş çizgi dosyada yeni sayılmaz. */
    float cx(int i) { return w * .1f + (i % 5) * 80 + i / 40 * 7; }

    float cy(int i) { return h * .43f + (i / 5 % 8) * 62; }

    int ciz;

    void cizgi() { float x = cx(ciz), y = cy(ciz); ciz++; s.kalem(new float[][]{{x, y}, {x + 18, y - 22}, {x + 36, y + 20}, {x + 54, y - 6}}, 170); bekle(160); }

    void geriAl(String ne, Defter once, Defter sonra) {
        s.dokunAd("Geri al", 1500);
        Defter d = dosya(K, 2600);
        s.denetle("araclar", ne + "-geri-al", d.ayniOgeler(once), "farkliSayfa", d.farkliSayfa(once), "dosya", d.toString());
        s.denetle("araclar", ne + "-geri-al-katman-sirasi", d.farkliSayfa(once) == 0, "farkliSayfa", d.farkliSayfa(once));
        s.dokunAd("Yinele", 1500);
        d = dosya(K, 2600);
        s.denetle("araclar", ne + "-yinele", d.farkliSayfa(sonra) == 0, "farkliSayfa", d.farkliSayfa(sonra), "dosya", d.toString());
    }

    void kos() {
        hazirla(K, "Kucuk1");
        ac(K); bekle(1800);
        Map<String, String> ayar = new TreeMap<>();
        // Çizen araçlar: çiz, dosyada doğru türde mi, kalınlık değişince yalnız o araç mı değişiyor.
        for (String[] a : KALEMLER) {
            if (sec(a[0]) == null) { s.denetle("araclar", a[0] + "-cubukta-yok", false); continue; }
            Defter o = dosya(K, 1800);
            s.kareSifirla();
            cizgi();
            Surucu.Kare k = s.kareOku();
            Defter d = dosya(K, 2600);
            List<String> y = d.yeniler(o);
            s.denetle("araclar", a[0] + "-cizer", y.size() == 1 && y.get(0).startsWith(a[1]), "yeni", String.join(";", y), "uiEn", k.uiEn);
            geriAl(a[0], o, d);
            // Menü: aynı araca ikinci dokunuş.
            Surucu.Dugum t = arac(a[0]);
            long bas = simdi();
            s.dokun(t.x(), t.y());
            boolean renkler = false;
            for (int i = 0; i < 40 && !(renkler = menuAcik()); i++) bekle(60);
            s.denetle("araclar", a[0] + "-renk-menusu", renkler, "ms", simdi() - bas);
            // Kalınlık ve öteki ayarlar "Ayarlar" düğmesinin arkasında.
            s.dokunAd("Ayarlar", 1500);
            Surucu.Dugum kay = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.sinif.endsWith("SeekBar")) return x; return null; }, 2500);
            s.denetle("araclar", a[0] + "-menusu", kay != null, "ms", simdi() - bas);
            if (kay != null) {
                bekle(350);
                s.resim("menu-" + a[0]);
                kay = s.bul(x -> x.sinif.endsWith("SeekBar"));
                s.dokun(kay.r.left + kay.r.width() * .8f, kay.y());
                bekle(400);
                for (int i = 0; i < 3 && menuAcik(); i++) { s.geri(); bekle(450); }
                o = dosya(K, 1500);
                cizgi();
                d = dosya(K, 2600);
                List<String> y2 = d.yeniler(o);
                String eski = y.isEmpty() ? "" : y.get(0), yeni = y2.isEmpty() ? "" : y2.get(0);
                s.denetle("araclar", a[0] + "-kalinlik-degisti", !yeni.isEmpty() && !yeni.equals(eski), "once", eski, "sonra", yeni);
                ayar.put(a[0], yeni);
            }
            for (int i = 0; i < 3 && menuAcik(); i++) { s.geri(); bekle(450); }
        }
        // Araçlar arası: her aracın kendi değeri duruyor mu?
        aracDurumu("araclar-arasi", ayar);
        kapat(); bekle(900); ac(K); bekle(1500);
        aracDurumu("defter-yeniden-acilinca", ayar);
        s.baslat(true); kitaplikBekle(15000); bekle(1000); ac(K); bekle(1500);
        aracDurumu("uygulama-yeniden-acilinca", ayar);
        // Son araç hatırlanıyor mu: doğrudan çiz.
        Defter o = dosya(K, 1800);
        cizgi();
        List<String> y = dosya(K, 2600).yeniler(o);
        s.denetle("araclar", "son-arac-eldeki", y.size() == 1 && y.get(0).startsWith("stroke:highlighter"), "yeni", String.join(";", y));

        renkSonraYaz();
        silgi();
        digerleri();
        s.not("bellek", s.bellek());
        kapat();
    }

    private void aracDurumu(String ne, Map<String, String> ayar) {
        for (String[] a : KALEMLER) {
            if (!ayar.containsKey(a[0]) || sec(a[0]) == null) continue;
            Defter o = dosya(K, 1500);
            cizgi();
            List<String> y = dosya(K, 2600).yeniler(o);
            s.denetle("araclar", a[0] + "-" + ne, y.size() == 1 && y.get(0).equals(ayar.get(a[0])), "beklenen", ayar.get(a[0]), "bulunan", String.join(";", y));
        }
    }

    /** Kalem menüsünden renk seçip menüyü kapatmadan yazmaya başlayan kullanıcı: ilk çizgi kaybolmamalı. */
    private void renkSonraYaz() {
        for (int i = 0; i < 3; i++) {
            sec("Kalem");
            Defter o = dosya(K, 1500);
            Surucu.Dugum t = arac("Kalem");
            s.dokun(t.x(), t.y());
            for (int j = 0; j < 40 && !menuAcik(); j++) bekle(60);
            Surucu.Dugum renk = s.bul(s.ekran(), new String[]{"Mavi", "Kırmızı", "Yeşil"}[i]);
            if (renk != null) s.dokun(renk.x(), renk.y()); else s.dokun(t.x() + 60 + i * 58, 215);
            bekle(600);
            if (i == 0) s.dok("renk-secildi");
            boolean acik = menuAcik();
            cizgi(); cizgi(); cizgi();
            Defter d = dosya(K, 2600);
            List<String> y = d.yeniler(o);
            s.denetle("araclar", "renk-secip-hemen-yazma-" + i, y.size() == 3, "cizilen", 3, "dosyada", y.size(), "menuAcikti", acik, "yeni", String.join(";", y));
        }
    }

    private void silgi() {
        sec("Kalem");
        Defter bos = dosya(K, 1800);
        float y = h * .62f;
        for (int i = 0; i < 4; i++) { s.kalem(new float[][]{{w * .58f, y + i * 26}, {w * .7f, y + 8 + i * 26}, {w * .82f, y + i * 26}}, 160); bekle(120); }
        Defter o = dosya(K, 2600);
        s.denetle("araclar", "silgi-oncesi-dort-cizgi", o.oge() - bos.oge() == 4, "eklenen", o.oge() - bos.oge());
        for (int hiz : new int[]{2500, 1000, 500, 250, 120}) {
            sec("Silgi");
            s.kareSifirla();
            s.kalem(new float[][]{{w * .7f, y - 30}, {w * .7f, y + 120}}, hiz);
            Surucu.Kare k = s.kareOku();
            Defter d = dosya(K, 2600);
            s.denetle("araclar", "silgi-siler-" + hiz + "ms", o.oge() - d.oge() == 4, "silinen", o.oge() - d.oge(), "kare", k.kare, "uiEn", k.uiEn);
            if (hiz == 2500) { geriAl("silgi", o, d); s.dokunAd("Geri al", 1000); }
            else if (d.oge() < o.oge()) s.dokunAd("Geri al", 1000);
            bekle(300);
            o = dosya(K, 2200);
        }
        Defter d;
        // Kalemin arka ucu (silgi ucu) hangi araç seçili olursa olsun siler.
        sec("Kalem");
        o = dosya(K, 2200);
        s.yol(new float[][]{{w * .7f, y - 30}, {w * .7f, y + 120}}, 2500, Surucu.SILGI, 0);
        d = dosya(K, 2600);
        s.denetle("araclar", "kalem-arkasi-siler", d.farkliSayfa(o) == 1, "once", o.oge(), "sonra", d.oge());
        s.dokunAd("Geri al", 1000);
        bekle(400);
    }

    private void digerleri() {
        float y = h * .62f;
        // Kement: çiz, menü çıksın, kopyala, sil, geri al.
        for (String a : new String[]{"Kement", "Seç"}) {
            Defter o = dosya(K, 1800);
            if (sec(a) == null) { s.denetle("araclar", a + "-cubukta-yok", false); continue; }
            if (a.equals("Seç")) s.kalem(new float[][]{{w * .54f, y - 40}, {w * .9f, y + 130}}, 500);
            else s.kalem(new float[][]{{w * .54f, y - 40}, {w * .9f, y - 40}, {w * .9f, y + 130}, {w * .54f, y + 130}, {w * .54f, y - 40}}, 600);
            bekle(700);
            s.dok("secim-" + a);
            Surucu.Dugum sil = s.bekle("Sil", 1500);
            s.denetle("araclar", a + "-secim-menusu", sil != null);
            if (sil != null) {
                s.dokun(sil.x(), sil.y());
                Defter d = dosya(K, 2600);
                s.denetle("araclar", a + "-secileni-siler", d.oge() < o.oge(), "once", o.oge(), "sonra", d.oge());
                geriAl(a + "-silme", o, d);
                s.dokunAd("Geri al", 1000);
                bekle(300);
            }
            s.dokun(w * .3f, h * .5f);
            bekle(300);
        }
        // Şekil, bant.
        for (String[] a : new String[][]{{"Şekil", "shape"}, {"Bant", "tape"}}) {
            Defter o = dosya(K, 1800);
            if (sec(a[0]) == null) { s.denetle("araclar", a[0] + "-cubukta-yok", false); continue; }
            s.kalem(new float[][]{{w * .58f, h * .5f}, {w * .7f, h * .56f}, {w * .82f, h * .6f}}, 350);
            Defter d = dosya(K, 2600);
            List<String> n = d.yeniler(o);
            s.denetle("araclar", a[0] + "-ekler", n.size() == 1 && n.get(0).startsWith(a[1]), "yeni", String.join(";", n));
            s.dokun(w * .3f, h * .8f); bekle(300);
            geriAl(a[0], o, dosya(K, 1800));
            s.dokunAd("Geri al", 1000);
        }
        // Metin kutusu: dokun, yaz, dışarı dokun. Metin: penceresinden, "Ekle" ile.
        for (String a : new String[]{"Metin kutusu", "Metin"}) {
            Defter o = dosya(K, 1800);
            if (a.equals("Metin")) {
                boolean v = new Yazi(s).koy("Deneme123"); bekle(900);
                Defter d = dosya(K, 2600);
                s.denetle("araclar", "Metin-yazar", v && d.oge() == o.oge() + 1 && defterde(), "once", o.toString(), "sonra", d.toString());
                continue;
            }
            if (sec(a) == null) { s.denetle("araclar", a + "-cubukta-yok", false); continue; }
            s.basKaldir(w * .62f, h * .45f, 50, Surucu.KALEM);
            bekle(900);
            s.sh("input text Deneme123");
            bekle(700);
            s.dok("metin-" + a);
            s.geri(); bekle(500);
            if (!defterde()) { s.geri(); bekle(400); }
            Defter d = dosya(K, 2600);
            s.denetle("araclar", a + "-yazar", d.oge() > o.oge() || d.bayt != o.bayt, "once", o.toString(), "sonra", d.toString());
            if (!defterde()) { kitapligaDon(); ac(K); bekle(1200); }
        }
        // Geçici kalem: iz bırakmamalı.
        Defter o = dosya(K, 1800);
        if (s.dokunAd("Geçici kalem", 1500)) { bekle(200); cizgi(); bekle(2500); Defter d = dosya(K, 1500); s.denetle("araclar", "gecici-kalem-iz-birakmaz", d.oge() == o.oge(), "once", o.oge(), "sonra", d.oge()); s.dokunAd("Geçici kalem", 1000); }
        else s.denetle("araclar", "gecici-kalem-cubukta-yok", false);
        // Cetvel, sticker, ekle, kilit, ara: açılır kapanır.
        for (String a : new String[]{"Cetvel", "Boşluk ekle", "Alıntı al", "Kaydır"}) { boolean v = arac(a) != null && s.dokunAd(a, 800); bekle(350); s.resim("arac-" + a); s.denetle("araclar", a + "-secilir", v && defterde()); if (a.equals("Cetvel")) { s.dokunAd(a, 800); bekle(200); } }
        // Hızlı araç değiştirme: 60 kez.
        s.kareSifirla();
        for (int i = 0; i < 60; i++) { Surucu.Dugum d = s.bul(KALEMLER[i % KALEMLER.length][0]); if (d != null) s.dokun(d.x(), d.y()); bekle(60); }
        bekle(400);
        if (menuAcik()) s.geri();
        s.denetle("araclar", "hizli-arac-degistirme", s.ayakta("hizli-arac") && defterde(), "uiEn", s.kareOku().uiEn);
    }

    // ---- sayfa işlemleri ----

    /** Yan panelde [no] numaralı sayfanın üç nokta menüsünden [is]'i seçer. */
    boolean sayfaIsi(int no, String... is) {
        if (s.var("Buraya yapıştır")) { s.dokunAd("Vazgeç", 1500); bekle(700); }
        if (!s.var("Sayfa seçenekleri")) { s.dokunAd("Sayfalar", 1500); s.bekle("Sayfa seçenekleri", 2500); bekle(400); }
        List<Surucu.Dugum> l = panelde(no);
        Surucu.Dugum etiket = null, enYakin = null;
        for (Surucu.Dugum d : l) if (Surucu.uyar(d, "Sayfa " + no) && d.sinif.endsWith("View") && d.r.height() > 120) { etiket = d; break; }
        // Listenin üstünde kalan satırın düğmesi sekmelerin altındadır: ona basmak sekme değiştirir.
        for (Surucu.Dugum d : l) if (Surucu.uyar(d, "Sayfa seçenekleri") && d.r.top > 360) { if (etiket == null) { enYakin = d; break; } if (enYakin == null || Math.abs(d.y() - etiket.r.bottom) + Math.abs(d.x() - etiket.x()) < Math.abs(enYakin.y() - etiket.r.bottom) + Math.abs(enYakin.x() - etiket.x())) enYakin = d; }
        if (enYakin == null) { s.dok("sayfa-secenek-yok"); return false; }
        s.dokun(enYakin.x(), enYakin.y());
        bekle(450);
        for (String i : is) {
            // Menüdeki "Ekle" çubuktaki "Ekle" ile aynı adı taşır: üstte çizilen menününkidir.
            Surucu.Dugum d = s.bekle(i, 1500) == null ? null : s.sonuncu(i);
            if (d == null) { Surucu.Dugum k = s.bul(x -> x.kayar && x.r.height() > 300 && x.pencere == 0); if (k != null) { s.kaydir(k.x(), k.r.bottom - 60, k.x(), k.r.top + 60, 250); bekle(400); } d = s.bul(i); }
            if (d == null) { s.dok("menu-ogesi-yok-" + i); s.geri(); bekle(300); return false; }
            s.dokun(d.x(), d.y());
            bekle(450);
        }
        return true;
    }

    /** Sayfalar panelinde [no] bütünüyle görünene dek yavaşça kaydırır, ekranı verir. */
    List<Surucu.Dugum> panelde(int no) {
        for (int i = 0; ; i++) {
            List<Surucu.Dugum> l = s.ekran();
            Surucu.Dugum k = null, ilk = null, bu = null;
            for (Surucu.Dugum d : l) {
                if (d.kayar && d.r.right < w * .5f && d.r.height() > 300 && d.r.top > 125) k = d;
                if (d.ad.matches("Sayfa \\d+") && d.r.right < w * .5f) { if (ilk == null) ilk = d; if (d.ad.equals("Sayfa " + no)) bu = d; }
            }
            if (k == null || ilk == null || i == 9 || bu != null && bu.r.top > k.r.top + 10 && bu.r.bottom < k.r.bottom - 220) return l;
            boolean yukari = bu != null ? bu.r.top <= k.r.top + 10 : Integer.parseInt(ilk.ad.substring(6)) > no;
            float o = k.r.centerY(), a = k.r.height() * .22f;
            s.kaydir(k.r.left + 90, yukari ? o - a : o + a, k.r.left + 90, yukari ? o + a : o - a, 260);
            bekle(900);
        }
    }

    /** Kopyalanan ya da kesilen sayfayı [no] numaralı sayfanın altındaki şeride koyar. */
    boolean altinaYapistir(int no) {
        Surucu.Dugum sy = null, en = null;
        List<Surucu.Dugum> l = panelde(no);
        for (Surucu.Dugum d : l) if (d.ad.equals("Sayfa " + no)) sy = d;
        if (sy == null) return false;
        for (Surucu.Dugum d : l) if (d.yazi.equals("Buraya yapıştır") && d.r.top > sy.r.bottom && (en == null || d.r.top < en.r.top)) en = d;
        if (en == null) return false;
        s.dokun(en.x(), en.y()); bekle(600);
        return true;
    }

    void sayfalar() {
        hazirla(K, "Kucuk1");
        ac(K); bekle(1800);
        for (int i = 0; i < 1; i++) { ileri(); bekle(900); }
        Object[][] isler = {{"Ekle", 1}, {"Çoğalt", 1}, {"Kes", -1}, {"Sayfayı temizle", 0}, {"Sayfayı sil", -1}};
        for (Object[] x : isler) for (int no : new int[]{2, 3}) {
            String ad = (String) x[0];
            Defter o = dosya(K, 2000);
            s.kareSifirla();
            if (!s.denetle("sayfa", ad + "-menuden-" + no, ad.equals("Ekle") ? sayfaIsi(no, ad, "Düz") : sayfaIsi(no, ad))) continue;
            Surucu.Kare k = s.kareOku();
            Defter d = dosya(K, 3200);
            int fark = d.sayfalar.size() - o.sayfalar.size();
            boolean dogru = fark == (Integer) x[1];
            int degisen = d.farkliSayfa(o);
            if (ad.equals("Sayfayı temizle")) dogru &= degisen == 1 && d.oge() < o.oge();
            if (ad.equals("Çoğalt")) dogru &= d.oge() > o.oge();
            if (ad.equals("Ekle")) dogru &= d.oge() == o.oge();
            s.denetle("sayfa", ad + "-" + no, dogru, "sayfaFarki", fark, "ogeOnce", o.oge(), "ogeSonra", d.oge(), "uiEn", k.uiEn);
            s.dokunAd("Geri al", 1500);
            Defter g = dosya(K, 3200);
            s.denetle("sayfa", ad + "-geri-al-" + no, g.farkliSayfa(o) == 0, "farkli", g.farkliSayfa(o));
            // Kesme geri alınınca sayfa yerindedir: araya yapıştırma önerisi de kalkar.
            if (ad.equals("Kes")) s.denetle("sayfa", "kes-geri-alinca-oneri-kalkar-" + no, !s.var("Buraya yapıştır"));
            s.dokunAd("Yinele", 1500);
            Defter t = dosya(K, 3200);
            s.denetle("sayfa", ad + "-yinele-" + no, t.farkliSayfa(d) == 0, "farkli", t.farkliSayfa(d));
            s.dokunAd("Geri al", 1500);
            bekle(500);
        }
        // Kopyala, yapıştır.
        Defter o = dosya(K, 2500);
        if (sayfaIsi(2, "Kopyala") && altinaYapistir(4)) {
            Defter d = dosya(K, 3200);
            boolean ayni = d.sayfalar.size() == o.sayfalar.size() + 1 && d.sayfalar.get(4).ozet.equals(o.sayfalar.get(1).ozet);
            s.denetle("sayfa", "kopyala-yapistir", ayni, "sayfa", d.sayfalar.size());
            s.dokunAd("Geri al", 1500);
            s.denetle("sayfa", "yapistir-geri-al", dosya(K, 3200).farkliSayfa(o) == 0);
        } else s.denetle("sayfa", "kopyala-yapistir", false);
        // Döndür.
        if (sayfaIsi(2, "Döndür", "Sağa")) { Defter d = dosya(K, 3200); s.denetle("sayfa", "dondur", d.farkliSayfa(o) >= 1 && d.oge() == o.oge(), "farkli", d.farkliSayfa(o)); s.resim("dondu"); s.dokunAd("Geri al", 1500); s.denetle("sayfa", "dondur-geri-al", dosya(K, 3200).farkliSayfa(o) == 0); }
        else s.denetle("sayfa", "dondur", false);
        // Sayfaya basılı tut: çoklu seçim, sil, geri al.
        Surucu.Dugum p = s.bul("Sayfa 2");
        if (p != null) { s.uzunBas(p.x(), p.y()); bekle(500); s.dok("sayfa-secimi"); boolean v = s.dokunAd("Sil", 1200); Defter d = dosya(K, 3200); s.denetle("sayfa", "secip-sil", v && d.sayfalar.size() < o.sayfalar.size(), "once", o.sayfalar.size(), "sonra", d.sayfalar.size()); s.dokunAd("Geri al", 1500); s.denetle("sayfa", "secip-sil-geri-al", dosya(K, 3200).farkliSayfa(o) == 0); }
        // Küçük resimden sayfaya gitme, hızlı.
        s.dokunAd("Sayfalar", 1000); bekle(700);
        s.dokunAd("Sayfalar", 1000); bekle(700);
        for (int i = 0; i < 10; i++) { Surucu.Dugum q = s.bul("Sayfa " + (1 + i % 5)); if (q != null) s.dokun(q.x(), q.y()); bekle(250); }
        bekle(1000);
        s.dokunAd("Sayfalar", 1000); bekle(600);
        s.denetle("sayfa", "kucuk-resimden-gezinme", s.ayakta("kucuk-resim") && defterde());
        // Kes ve aralara yapıştır ile taşıma; sürükleyerek taşıma "tasarim" bölümündedir.
        o = dosya(K, 2000);
        if (sayfaIsi(2, "Kes") && altinaYapistir(4)) { Defter d = dosya(K, 3200); s.denetle("sayfa", "kes-yapistir-tasir", d.sayfalar.size() == o.sayfalar.size() && d.oge() == o.oge() && d.farkliSayfa(o) > 0, "farkli", d.farkliSayfa(o)); }
        else s.denetle("sayfa", "kes-yapistir-tasir", false);
        Defter son = dosya(K, 1500);
        s.dokunAd("Sayfalar", 1000); bekle(500);
        kapat(); bekle(1500);
        ac(K); bekle(1500); kapat(); bekle(1200);
        s.denetle("sayfa", "kapatip-acinca-ayni", Defter.oku(s, K).farkliSayfa(son) == 0);
    }
}
