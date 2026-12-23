package com.efnotes.tamtest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bölüm 12 E: her ekrandan her ekrana; geri tuşu, hızlı geçiş, üst üste aynı ekran. */
final class Navigasyon extends Ortak {
    Navigasyon(Surucu s) { super(s); }

    interface Git { void git(); }

    static final class Yer { final Git git; final String[] iz; Yer(Git g, String... iz) { git = g; this.iz = iz; } }

    final Map<String, Yer> yerler = new LinkedHashMap<>();

    private void menuden(String ad) { if (!kitaplikta()) kitapligaDon(); s.dokunAd("Sol menüyü aç", 2500); bekle(380); s.dokunAd(ad, 2500); }

    /** Kitaplık en son bakılan bölümü (Favoriler, Klasörler) hatırlar; defterler "Tüm defterler"dedir. */
    private void tumu() { if (!kitaplikta()) kitapligaDon(); if (s.bul("Kucuk1") == null) { menuden("Tüm defterler"); s.bekle("Kucuk1", 3000); } }

    private void yeniden(String ad) { if (!kitaplikta()) kitapligaDon(); s.dokunAd("Yeni", 2500); bekle(300); s.dokunAd(ad, 2500); }

    /** Sayfalar paneli defter kapanıp açılınca açık gelir; açık olana bir daha basmak onu kapatır. */
    private void defterden(String yer, String ad) {
        if (!defterde()) { tumu(); ac("Kucuk1"); bekle(900); }
        if (!var(yerler.get(yer), 600)) s.dokunAd(ad, 2500);
    }

    /** Panel sonraki denemeye açık kalmasın. */
    private void paneliKapat() { if (defterde() && var(yerler.get("Defter › Sayfalar"), 300)) { s.dokunAd("Sayfalar", 1500); bekle(700); } }

    void kur() {
        yerler.put("Kitaplık", new Yer(this::tumu, "Kucuk1"));
        yerler.put("Favoriler", new Yer(() -> menuden("Favoriler"), "Favoriler"));
        yerler.put("Klasörler", new Yer(() -> menuden("Klasörler"), "Klasörler"));
        yerler.put("Çöp kutusu", new Yer(() -> menuden("Çöp kutusu"), "Çöp kutusu boş.", "Çöp kutusunu boşalt"));
        yerler.put("Bulut", new Yer(() -> menuden("Bulut"), "Google Drive'ı bağla", "Google Drive"));
        yerler.put("Ayarlar", new Yer(() -> menuden("Ayarlar"), "Görünüm ve araçlar"));
        yerler.put("Yeni defter", new Yer(() -> yeniden("Yeni defter"), "Oluşturmadan kapat", "Oluştur"));
        yerler.put("Yeni ajanda", new Yer(() -> yeniden("Ajanda"), "Yan sekmeler", "Oluştur"));
        yerler.put("Yeni günlük", new Yer(() -> yeniden("Günlük"), "Sayfa tarzı", "Oluştur"));
        yerler.put("Defter", new Yer(() -> { if (!defterde()) { tumu(); ac("Kucuk1"); } }, "Sayfalar", "Geri al", "Defter ayarları"));
        yerler.put("Defter › Sayfalar", new Yer(() -> defterden("Defter › Sayfalar", "Sayfalar"), "Sayfa seçenekleri"));
        yerler.put("Defter › Ayarlar", new Yer(() -> defterden("Defter › Ayarlar", "Defter ayarları"), "Yakınlaştırma sınırı", "Salt okunur"));
        yerler.put("Defter › Stickerlar", new Yer(() -> defterden("Defter › Stickerlar", "Stickerlar"), "Benimkiler", "Son kullanılanlar"));
    }

    private boolean var(Yer y, long ms) { return s.bekle(l -> { for (String i : y.iz) { Surucu.Dugum d = Surucu.bul(l, i); if (d != null) return d; } return null; }, ms) != null; }

    void kos() {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2");
        kur();
        int gecis = 0, hata = 0;
        List<Double> sure = new ArrayList<>();
        for (String a : yerler.keySet()) for (String b : yerler.keySet()) {
            paneliKapat();
            kitapligaDon();
            yerler.get(a).git.git();
            if (!var(yerler.get(a), 5000)) { s.denetle("navigasyon", a + "-acilmadi", false); continue; }
            bekle(250);
            long t = simdi();
            // Pencere açıkken başka yere gitmenin kullanıcı yolu geri tuşudur; defterden defter içi yerlere doğrudan gidilir.
            boolean defterIci = b.startsWith("Defter") && defterde();
            if (!defterIci) { paneliKapat(); if (!kitaplikta()) kitapligaDon(); }
            yerler.get(b).git.git();
            boolean ok = var(yerler.get(b), 6000);
            sure.add((double) (simdi() - t));
            gecis++;
            if (!ok) hata++;
            s.denetle("navigasyon", a + " → " + b, ok && s.ayakta(a + "-" + b));
        }
        s.yaz(Surucu.j("tur", "navigasyon-matris", "gecis", gecis, "hata", hata, "sure", seri(sure), "bellek", s.bellek()));
        // Geri yığını: her yerden geri tuşu tek adımda bir üst yere.
        for (String a : yerler.keySet()) {
            if (a.equals("Kitaplık")) continue;
            kitapligaDon();
            yerler.get(a).git.git();
            var(yerler.get(a), 5000);
            bekle(900);
            s.geri();
            bekle(1100);
            // Yan panel menü değil bölmedir: geri tuşu defteri kapatır, panel bir sonraki açılışta yerindedir.
            boolean ust = a.equals("Defter › Sayfalar") ? kitaplikta() || defterde() : a.startsWith("Defter ›") ? defterde() : kitaplikta();
            s.denetle("navigasyon", "geri-tusu-" + a, ust && s.ayakta(a), "yer", kitaplikta() ? "kitaplik" : defterde() ? "defter" : "belirsiz");
        }
        // Geçiş bitmeden yeni geçiş ve üst üste geri.
        String[] ad = yerler.keySet().toArray(new String[0]);
        for (int i = 0; i < 60; i++) {
            String a = ad[1 + r.nextInt(5)];
            s.dokunAd("Sol menüyü aç", 1500); bekle(r.nextInt(250)); s.dokunAd(a, 900); bekle(r.nextInt(200));
            for (int k = 0; k < 1 + r.nextInt(3); k++) { if (kitaplikta() && k > 0) break; s.geri(); bekle(r.nextInt(150)); }
            if (i % 10 == 9) { bekle(900); boolean ok = kitapligaDon() && s.ayakta("hizli-" + i); s.durul(2500); s.denetle("navigasyon", "hizli-gecis-" + i, ok); }
            else if (s.surec().isEmpty() || !kitaplikta()) kitapligaDon();
        }
        for (int i = 0; i < 30; i++) { s.dokunAd("Sol menüyü aç", 1500); bekle(250); s.dokunAd("Favoriler", 900); bekle(200); }
        s.denetle("navigasyon", "ayni-ekran-30-kez", s.ayakta("ayni") && kitapligaDon());
        // Kitaplıkta geri tuşu uygulamadan çıkarır; dönünce kitaplık.
        kitapligaDon(); s.geri(); bekle(900); s.baslat(false); bekle(1200);
        s.denetle("navigasyon", "kitaplikta-geri-sonra-donus", kitaplikta());
        s.not("bellek-son", s.bellek());
    }
}
