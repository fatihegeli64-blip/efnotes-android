package com.efnotes.tamtest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bölüm 12 B: defteri yüzlerce kez aç kapa; süre, bellek, görüntü ve içerik her turda denetlenir. */
final class AcKapa extends Ortak {
    AcKapa(Surucu s) { super(s); }

    static final String[] KITAP = {"Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3"};

    void kos(int tur) {
        hazirla(KITAP);
        Map<String, int[]> ilk = new HashMap<>();
        Map<String, Long> iz = new HashMap<>();
        for (String k : KITAP) iz.put(k, Defter.oku(s, k).parmakIzi());
        // Isınma: her defterin ilk görünüşü kaydedilir.
        for (String k : KITAP) { ac(k); bekle(1500); s.durul(2500); ilk.put(k, sayfaResmi()); s.resim("ilk-" + k); kapat(); bekle(700); }
        List<Double> acma = new ArrayList<>(), kapama = new ArrayList<>(), uiAc = new ArrayList<>(), uiKap = new ArrayList<>(), pss = new ArrayList<>(), fark = new ArrayList<>();
        int bozuk = 0, acilmadi = 0;
        s.not("bellek-bas", s.bellek());
        for (int i = 1; i <= tur; i++) {
            String k = i <= 100 ? KITAP[0] : KITAP[r.nextInt(KITAP.length)];
            boolean olc = i % 5 == 0;
            if (olc) s.kareSifirla();
            long t0 = simdi(), t = ac(k);
            if (t < 0) { acilmadi++; s.denetle("ackapa", "acilmadi-" + i, false, "defter", k); kitapligaDon(); continue; }
            acma.add((double) t);
            if (olc) {
                bekle(650);
                Surucu.Kare a = s.kareOku();
                uiAc.add(a.uiEn);
                s.yaz(Surucu.j("tur", "acilis-kare", "i", i, "sureMs", t, "uiEn", a.uiEn, "uzunlar", a.uzunlar(t0)));
                s.durul(1500);
                double f = Surucu.fark(ilk.get(k), sayfaResmi());
                fark.add(f);
                if (f > 2.0) { bozuk++; s.denetle("ackapa", "goruntu-" + i, false, "defter", k, "fark", f); }
                s.kareSifirla();
            }
            t = kapat();
            if (t < 0) { s.denetle("ackapa", "kapanmadi-" + i, false, "defter", k); kitapligaDon(); continue; }
            kapama.add((double) t);
            if (olc) { bekle(500); uiKap.add(s.kareOku().uiEn); }
            if (i % 25 == 0) {
                org.json.JSONObject b = s.bellek();
                pss.add(b.optDouble("pss") / 1024);
                s.yaz(Surucu.j("tur", "bellek", "i", i, "deger", b));
                if (!s.ayakta("tur" + i)) kitaplikBekle(10000);
            }
            if (i == 100 || i == 500 || i == 1000 || i == tur) {
                s.yaz(Surucu.j("tur", "ackapa", "i", i, "acma", seri(acma), "kapama", seri(kapama), "uiAcma", seri(uiAc), "uiKapama", seri(uiKap), "pssMB", seri(pss), "goruntuFarki", seri(fark), "bozuk", bozuk, "acilmadi", acilmadi));
                s.resim("tur-" + i);
            }
        }
        for (String k : KITAP) s.denetle("ackapa", "icerik-degismedi-" + k, Defter.oku(s, k).parmakIzi() == iz.get(k));
        s.denetle("ackapa", "yavaslamiyor", sonCeyrek(acma, true) < sonCeyrek(acma, false) * 1.25 + 60, "ilk", sonCeyrek(acma, false), "son", sonCeyrek(acma, true));
        s.denetle("ackapa", "bellek-artmiyor", sonCeyrek(pss, true) < sonCeyrek(pss, false) * 1.15 + 25, "ilkMB", sonCeyrek(pss, false), "sonMB", sonCeyrek(pss, true));
    }

    /** Hareket sürerken gelen istekler: açılırken geri, kapanırken başka defter, arka arkaya dokunma, arka plan. */
    void kesinti() {
        hazirla(KITAP);
        for (String k : KITAP) { ac(k); bekle(1500); kapat(); bekle(500); }
        int[] an = {60, 150, 300, 500, 800, 1100, 1500};
        for (int tekrar = 0; tekrar < 3; tekrar++) for (int ms : an) {
            Surucu.Dugum d = kapak(KITAP[1]);
            s.dokun(d.x(), d.y()); bekle(ms); s.geri();
            sakin("acilirken-geri-" + ms);
            d = kapak(KITAP[0]);
            Surucu.Dugum e = s.bul(KITAP[2]);
            s.dokun(d.x(), d.y()); bekle(ms); if (e != null) s.dokun(e.x(), e.y());
            sakin("acilirken-baska-defter-" + ms);
            ac(KITAP[1]); bekle(400);
            Surucu.Dugum ev = s.bul("Kütüphane");
            if (ev != null) { s.dokun(ev.x(), ev.y()); bekle(ms); if (d != null) s.dokun(d.x(), d.y()); }
            sakin("kapanirken-baska-defter-" + ms);
            d = kapak(KITAP[3]);
            for (int i = 0; i < 5; i++) { s.dokun(d.x(), d.y()); bekle(ms / 6 + 20); }
            sakin("bes-dokunus-" + ms);
            // Yavaş okunan defterde dokunuşların biri bekleme penceresini kapatıp öteki kitabı yeniden açabilir: iş bitince bakılır.
            bekle(2500);
            if (!kitaplikta()) kitapligaDon();
            d = kapak(KITAP[2]);
            if (d == null) { s.not("kapak-yok", "acilirken-arka-plan-" + ms); s.resim("kapak-yok-" + ms); kitapligaDon(); continue; }
            s.dokun(d.x(), d.y()); bekle(ms); s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(900); s.baslat(false);
            sakin("acilirken-arka-plan-" + ms);
            ac(KITAP[2]); bekle(300); s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(700); s.baslat(false); bekle(700);
            long bas = simdi();
            while (!defterde() && simdi() - bas < 5000) bekle(100);
            s.denetle("kesinti", "arka-plandan-ayni-defter-" + ms, defterde(), "ek", simdi() - bas);
            kitapligaDon();
        }
        int[] once = null;
        ac(KITAP[1]); bekle(1500); s.durul(2000); once = sayfaResmi(); kapat(); bekle(600);
        ac(KITAP[1]); bekle(1500); s.durul(2000);
        double f = Surucu.fark(once, sayfaResmi());
        s.denetle("kesinti", "sonunda-goruntu-ayni", f < 1.5, "fark", f);
        s.not("bellek-son", s.bellek());
    }

    /** İstek karmaşasından sonra ekran tek bir yerde durmalı: ya kitaplık ya defter, üstünde kalıntı olmadan. */
    private void sakin(String ad) {
        long bas = simdi(), d = -1;
        boolean k = false, a = false, disarida = false;
        // Yavaş çizen cihazda geçiş sürerken iki kare aynı çıkabiliyor: yer belli olana kadar en çok 8 sn beklenir.
        while (simdi() - bas < 8000) {
            d = s.durul(6000);
            List<Surucu.Dugum> l = s.ekran();
            k = kitaplikMi(l) && Surucu.bul(l, "Vazgeç") == null;
            a = defterMi(l);
            disarida = !k && !a && Surucu.bul(l, "Efnotes") != null && Surucu.bul(l, "Yeni") == null && Surucu.bul(l, "Sol menüyü aç") == null;
            if (k != a || disarida) break;
            bekle(200);
        }
        if (disarida) {
            s.yaz(Surucu.j("tur", "uygulamadan-cikti", "ad", ad));
            s.baslat(false); bekle(1200);
            List<Surucu.Dugum> l = s.ekran();
            k = kitaplikMi(l); a = defterMi(l);
        }
        s.denetle("kesinti", ad, d >= 0 && k != a && s.ayakta(ad), "yer", k ? "kitaplik" : a ? "defter" : "belirsiz", "disariCikti", disarida, "durulma", simdi() - bas);
        if (a || !k) kitapligaDon();
        bekle(300);
        s.durul(2500);
    }
}
