package com.efnotes.tamtest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/** Bölüm 12 A: ilk açılış, oluşturma, adlandırma, kopyalama, silme, geri yükleme, sıralama ve çok kitaplı kitaplık. */
final class Kitaplik extends Ortak {
    Kitaplik(Surucu s) { super(s); }

    /** Defter klasöründeki bütün dosyalar; çöp ve geçici dosyalar dahil. */
    TreeSet<String> dosyalar() {
        TreeSet<String> t = new TreeSet<>();
        for (String x : s.sh("find " + Defter.KLASOR + " -type f").split("\n")) if (!x.trim().isEmpty()) t.add(x.trim().substring(Math.min(x.trim().length(), Defter.KLASOR.length())));
        return t;
    }

    static List<String> fazla(TreeSet<String> once, TreeSet<String> sonra) { List<String> l = new ArrayList<>(sonra); l.removeAll(once); return l; }

    /** Pencerenin onay düğmesi: aynı ad birden çok yerde geçiyorsa en alttaki, dokunulabilir olan. */
    boolean onay(String... adlar) {
        // Pencere büyürken düğmenin yeri değişir; durulunca dokunulur.
        s.durul(3000);
        for (String ad : adlar) {
            Surucu.Dugum en = null;
            for (Surucu.Dugum d : s.ekran()) if (Surucu.uyar(d, ad) && (en == null || d.y() >= en.y())) en = d;
            if (en != null) { s.dokun(en.x(), en.y()); return true; }
        }
        s.not("onay-yok", String.join(",", adlar));
        return false;
    }

    /** Görünen her kitabın rafta durduğu yer. */
    private java.util.Map<String, int[]> yerleri() {
        java.util.Map<String, int[]> m = new java.util.TreeMap<>();
        for (Surucu.Dugum d : s.ekran()) if (d.isim().matches("(K1\\d\\d\\d|Kucuk\\d)")) m.put(d.isim(), new int[]{d.r.left, d.r.top});
        return m;
    }

    /** En az altı ortak kitap ve hiçbiri 4 pikselden çok kaymamış. */
    private boolean ayniYer(java.util.Map<String, int[]> a, java.util.Map<String, int[]> b) {
        int ortak = 0;
        for (String k : a.keySet()) { int[] x = a.get(k), y = b.get(k); if (y == null) continue; ortak++; if (Math.abs(x[0] - y[0]) > 4 || Math.abs(x[1] - y[1]) > 4) return false; }
        return ortak >= 6;
    }

    boolean adYaz(String ad) {
        Surucu.Dugum d = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 2500);
        if (d == null) return false;
        for (int i = 0; i < 3; i++) {
            s.yaziGir(d, ad);
            bekle(350);
            Surucu.Dugum y = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir && x.yazi.equals(ad)) return x; return null; }, 1500);
            if (y != null) return true;
            s.not("ad-yazilmadi", ad);
            d = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 1500);
            if (d == null) return false;
        }
        return false;
    }

    boolean uzunMenu(String ad, String is) {
        Surucu.Dugum d = kapak(ad);
        if (d == null) return false;
        s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0));
        bekle(650);
        if (s.bekle(is, 1500) != null) { s.dokunAd(is, 1000); bekle(500); return true; }
        s.dok("uzun-menu-" + is + "-yok");
        s.geri();
        bekle(400);
        return false;
    }

    void kos() {
        // İlk açılış: hiçbir veri yokken.
        s.sh("pm clear " + Surucu.PKT);
        s.sh("cmd locale set-app-locales " + Surucu.PKT + " --user 0 --locales tr-TR");
        long t = simdi();
        long ilkKare = s.baslat(true);
        boolean ilk = s.dokunAd("Uygulama depolamasını kullan", 15000);
        long hazir = simdi() - t;
        s.denetle("kitaplik", "ilk-acilis", ilk && s.bekle("Yeni", 8000) != null, "ilkKare", ilkKare, "dugmeyeKadar", hazir);
        bekle(1200);
        s.resim("bos-kitaplik");

        // Oluşturma: her tür için dosya doğmalı; vazgeçince doğmamalı.
        for (String tur : new String[]{"Hızlı not", "Yeni defter", "Yeni tuval", "Günlük", "Ajanda"}) {
            TreeSet<String> o = dosyalar();
            if (!tur.equals("Hızlı not") && !tur.equals("Yeni tuval")) {
                s.dokunAd("Yeni", 2000); bekle(350); menude(tur); bekle(1200);
                s.dok("olustur-" + tur);
                s.geri(); bekle(800);
                if (!kitaplikta()) kitapligaDon();
                s.denetle("kitaplik", tur + "-vazgecince-dosya-yok", fazla(o, dosyalar()).isEmpty() && kitaplikta());
            }
            s.dokunAd("Yeni", 2000); bekle(350);
            s.kareSifirla();
            t = simdi();
            menude(tur);
            bekle(900);
            if (s.bekle("Oluştur", 15000) != null) {
                t = simdi();
                onay("Oluştur");
                bekle(1500);
                if (s.var("Oluşturmadan kapat") && s.var("Oluştur") && fazla(o, dosyalar()).isEmpty()) { s.not("olustur-ikinci-dokunus", tur); t = simdi(); onay("Oluştur"); }
            }
            // Tuval oluşturulunca açılmaz, kitaplığa eklenir; ötekiler açılır.
            boolean tuval = tur.equals("Yeni tuval");
            Surucu.Dugum ev = tuval ? s.bekle("Defter 1", 20000) : s.bekle("Kütüphane", 90000);
            long sure = simdi() - t;
            bekle(1800);
            Surucu.Kare k = s.kareOku();
            s.resim("dogdu-" + tur);
            if (!kitaplikta()) kitapligaDon();
            bekle(1500);
            List<String> y = fazla(o, dosyalar());
            s.denetle("kitaplik", tur + "-olusur", ev != null && y.size() == 1, "yeni", String.join(";", y), "sure", sure, "uiEn", k.uiEn);
        }
        // Klasör.
        s.dokunAd("Yeni", 2000); bekle(350); menude("Yeni klasör"); bekle(700);
        s.dok("yeni-klasor");
        boolean ad = adYaz("Klasor1");
        onay("Oluştur", "Tamam", "Kaydet");
        // Yavaş makinede klavye kapanırken klasörün yazılması bir saniyeyi geçer.
        long kb = simdi();
        while (simdi() - kb < 10000 && !(s.sh("ls " + Defter.KLASOR).contains("Klasor1") && kitaplikta())) bekle(300);
        bekle(900);
        s.denetle("kitaplik", "klasor-olusur", ad && s.sh("ls " + Defter.KLASOR).contains("Klasor1") && kitaplikta());

        // Adlandırma, kopya, favori, çöp, geri yükleme, kalıcı silme.
        for (String d : new String[]{"Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3"}) kopyala(d, d);
        s.baslat(true); kitaplikBekle(15000); s.durul(4000);
        long iz = Defter.oku(s, "Kucuk1").parmakIzi();
        TreeSet<String> o = dosyalar();
        if (uzunMenu("Kucuk1", "Adlandır")) {
            s.dok("yeniden-adlandir");
            adYaz("Yeni ad ğüş");
            onay("Kaydet");
            long bas = simdi();
            while (simdi() - bas < 6000 && !dosyalar().contains("Yeni ad ğüş.efnotes")) bekle(150);
            s.yaz(Surucu.j("tur", "adlandirma-suresi", "ms", simdi() - bas));
            bekle(700);
        }
        Defter yeni = Defter.oku(s, "Yeni ad ğüş");
        s.denetle("kitaplik", "yeniden-adlandirma", yeni.hata == null && yeni.parmakIzi() == iz && !dosyalar().contains("Kucuk1.efnotes") && s.var("Yeni ad ğüş"), "hata", yeni.hata);
        ac("Yeni ad ğüş"); bekle(1200);
        s.denetle("kitaplik", "adi-degisen-acilir", defterde());
        kitapligaDon();
        if (uzunMenu("Kucuk2", "Favori")) { bekle(500); uzunMenuVar("Kucuk2", "Favori"); } else s.denetle("kitaplik", "favori-menusu", false);

        o = dosyalar();
        boolean cop = uzunMenu("Kucuk3", "Çöp kutusuna taşı");
        bekle(1100);
        s.denetle("kitaplik", "cope-tasinir", cop && !dosyalar().contains("Kucuk3.efnotes") && s.bul("Kucuk3") == null);
        boolean geri = s.dokunAd("Geri al", 1500);
        bekle(1200);
        s.denetle("kitaplik", "copten-bildirimle-geri-al", geri && dosyalar().contains("Kucuk3.efnotes") && s.bekle("Kucuk3", 2000) != null);
        uzunMenu("Kucuk3", "Çöp kutusuna taşı");
        bekle(7000);
        s.dokunAd("Sol menüyü aç", 1500); bekle(500); s.dokunAd("Çöp kutusu", 1500); bekle(1000);
        s.dok("cop-kutusu");
        geri = s.dokunAd("Geri yükle", 1500);
        bekle(1200);
        kitapligaDon();
        s.denetle("kitaplik", "cop-kutusundan-geri-yukle", geri && dosyalar().contains("Kucuk3.efnotes") && Defter.oku(s, "Kucuk3").hata == null);
        // Klasöre taşı.
        if (uzunMenu("Kucuk3", "Taşı")) { bekle(500); s.dok("klasore-tasi"); s.dokunAd("Klasor1", 1500); bekle(700); onay("Buraya taşı"); bekle(1200); }
        s.denetle("kitaplik", "klasore-tasi", dosyalar().contains("Klasor1/Kucuk3.efnotes"));
        kitapligaDon();
        // Kopyala.
        s.not("dosyalar", String.join(" ; ", dosyalar()));

        // Klasöre gir çık, kaydırma yeri.
        if (s.dokunAd("Klasor1", 2000)) { bekle(900); boolean ic = s.bekle("Kucuk3", 2000) != null; s.resim("klasor-ici"); s.geri(); bekle(900); s.denetle("kitaplik", "klasore-gir-cik", ic && kitaplikta() && s.var("Klasor1")); }
        siralama();
        cok();
    }

    /** Açık menünün satırı: boş kitaplıktaki "Hoş geldin!" kartında aynı adlı satır vardır, menününki en son çizilendir. */
    void menude(String ad) {
        s.bekle(ad, 2000);
        Surucu.Dugum d = s.sonuncu(ad);
        if (d == null) s.not("bulunamadi", ad + " (menüde)"); else s.dokun(d.x(), d.y());
    }

    private void uzunMenuVar(String ad, String oge) {
        Surucu.Dugum d = kapak(ad);
        s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(650);
        boolean v = s.var(oge);
        s.denetle("kitaplik", oge, v);
        s.geri(); bekle(400);
        // Menü açık kaldıysa bir Geri daha: yıldızlı kitabın rozeti de "Favori" der, ona bakılırsa uygulamadan çıkılır.
        if (s.var("Birden çok seç")) { s.geri(); bekle(400); }
    }

    /** Ekranda görünen Kucuk/Kopya adları, soldan sağa ve yukarıdan aşağıya. */
    List<String> sira() {
        List<Surucu.Dugum> l = s.hepsi(d -> d.yazi.matches("(Kucuk|K)\\d+") || d.ad.matches("(Kucuk|K)\\d+"));
        Collections.sort(l, (a, b) -> Math.abs(a.r.bottom - b.r.bottom) > 60 ? a.r.bottom - b.r.bottom : a.r.left - b.r.left);
        List<String> o = new ArrayList<>();
        for (Surucu.Dugum d : l) if (!o.contains(d.isim())) o.add(d.isim());
        return o;
    }

    private void siralama() {
        hazirla();
        // Ad, boyut ve tarih sıraları birbirinden farklı olsun: boyut 0<1<…<5, tarih 3,0,4,1,5,2 (sonuncusu en yeni).
        int[] tarih = {3, 0, 4, 1, 5, 2};
        for (int i = 0; i < 6; i++) { kopyala("Kucuk" + tarih[i], "Kucuk" + tarih[i]); bekle(1300); }
        s.baslat(true); kitaplikBekle(15000); s.durul(4000);
        java.util.Map<String, String> dogru = new java.util.LinkedHashMap<>();
        dogru.put("Ad", "Kucuk0 Kucuk1 Kucuk2 Kucuk3 Kucuk4 Kucuk5");
        dogru.put("Boyut", "Kucuk5 Kucuk4 Kucuk3 Kucuk2 Kucuk1 Kucuk0");
        dogru.put("Değiştirme", "Kucuk2 Kucuk5 Kucuk1 Kucuk4 Kucuk0 Kucuk3");
        dogru.put("Oluşturma", null);
        for (String sir : dogru.keySet()) {
            s.dokunAd("Görünüm seçenekleri", 2000); bekle(700); s.durul(2000);
            s.dok("siralama-listesi");
            Surucu.Dugum sec = s.sonuncu(sir);
            boolean v = sec != null;
            if (v) { s.dokun(sec.x(), sec.y()); bekle(700); }
            for (int i = 0; i < 4 && (!kitaplikta() || s.var("Sırala")); i++) { s.geri(); bekle(600); }
            List<String> a = sira();
            String d = dogru.get(sir), g = String.join(" ", a);
            s.denetle("kitaplik", "sirala-" + sir, v && a.size() == 6 && kitaplikta() && (d == null || d.equals(g)), "sira", g, "olmasi-gereken", d);
            s.baslat(true); kitaplikBekle(15000); s.durul(3000);
            s.denetle("kitaplik", "siralama-kaliyor-" + sir, sira().equals(a), "sonra", String.join(" ", sira()));
        }
    }

    /** 20, 100, 300 kitapla açılış, kaydırma, açıp dönünce yerin korunması. */
    void cok() {
        for (int n : new int[]{20, 100, 300}) {
            hazirla();
            for (int i = 0; i < n; i++) kopyala("Kucuk" + i % 6, "K" + (1000 + i));
            s.baslat(true); kitaplikBekle(20000); bekle(5000);
            List<Double> acilis = new ArrayList<>(), ui = new ArrayList<>(), p95 = new ArrayList<>();
            for (int i = 0; i < 6; i++) { s.sh("am force-stop " + Surucu.PKT); bekle(500); long t = simdi(); s.baslat(false); s.bekle(l -> { for (Surucu.Dugum d : l) if (d.isim().matches("K1\\d\\d\\d")) return d; return null; }, 20000); acilis.add((double) (simdi() - t)); bekle(900); }
            bekle(1500);
            int y33 = 0, kare = 0;
            for (int i = 0; i < 24; i++) {
                s.kareSifirla();
                boolean asagi = i % 12 < 6;
                s.kaydir(w / 2, asagi ? h * .8f : h * .3f, w / 2, asagi ? h * .3f : h * .8f, 130);
                bekle(900);
                Surucu.Kare k = s.kareOku();
                if (k.kare > 0) { ui.add(k.uiEn); p95.add(k.uiP95); y33 += k.yavas33; kare += k.kare; }
            }
            s.yaz(Surucu.j("tur", "cok-kitap", "n", n, "acilis", seri(acilis), "kaydirmaUiEn", seri(ui), "kaydirmaUiP95", seri(p95), "kare", kare, "ui33ustu", y33, "bellek", s.bellek()));
            // Aşağıdan bir kitap aç, dönünce aynı yerde mi?
            if (n > 20) { for (int i = 0; i < 4; i++) { s.kaydir(w / 2, h * .8f, w / 2, h * .3f, 300); bekle(400); } bekle(900); }
            s.durul(5000);
            List<String> once = sira();
            if (!once.isEmpty()) {
                String ad = once.get(once.size() / 2);
                java.util.Map<String, int[]> yer0 = yerleri();
                List<Double> ac = new ArrayList<>(), kap = new ArrayList<>();
                for (int i = 0; i < 5; i++) { ac.add((double) ac(ad)); bekle(1100); kap.add((double) kapat()); bekle(900); }
                List<String> sonra = sira();
                // Üst kenarda yarım görünen sıranın adı bir okunup bir okunmaz; iki okumada da görünen kitapların yeri aynı olmalı.
                s.denetle("kitaplik", n + "-kitap-donunce-ayni-yer", ayniYer(yer0, yerleri()), "once", String.join(" ", once), "sonra", String.join(" ", sonra), "acma", seri(ac), "kapama", seri(kap));
            } else s.denetle("kitaplik", n + "-kitap-gorunmedi", false);
            s.resim("cok-" + n);
            s.ayakta("cok-" + n);
        }
    }
}
