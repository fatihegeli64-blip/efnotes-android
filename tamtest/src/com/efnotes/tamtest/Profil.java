package com.efnotes.tamtest;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** Bölüm 14: yedi günlük karma kullanım. Aynı kurulum hiç silinmeden yedi profil arka arkaya; cihazın tarihi her profilde bir gün ilerler. */
final class Profil extends Ortak {
    Profil(Surucu s) { super(s); }

    static final String[] KUCUK = {"Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3"}, BUYUK = {"Buyuk500", "Yogun", "Fosfor"};
    static final String[][] GUN = {
        {"ac", "ac", "ac", "kitaplik", "kitaplik", "kitaplik-kaydir", "kitaplik-kaydir", "ileri"},
        {"ayar", "menu", "menu", "panel", "ayar-ici", "arac", "kitaplik", "ac", "kitaplik-kaydir"},
        {"ileri", "ileri", "ileri", "geri", "geri", "hizli-cevir", "yakin", "yakin", "uzak", "uzak", "kaydir", "kaydir"},
        {"yaz", "yaz", "yaz", "fosfor", "geri-al", "yinele", "arac", "menu", "ileri", "yakin", "uzak"},
        {"ac", "ileri", "ileri", "geri", "hizli-cevir", "yakin", "uzak", "kaydir", "yaz", "fosfor", "kitaplik"},
        {"arka-plan", "arka-plan", "ekran-kapat", "yeniden", "yaz", "yaz", "kitaplik", "ac", "ileri"},
        Karisik.AGIRLIK,
    };

    private JSONObject olcum(String ne, int gun) {
        kitapligaDon();
        List<Double> acilis = new ArrayList<>(), ac = new ArrayList<>(), kap = new ArrayList<>(), cev = new ArrayList<>(), yak = new ArrayList<>(), yaz = new ArrayList<>();
        for (int i = 0; i < 5; i++) { s.sh("am force-stop " + Surucu.PKT); bekle(600); long t = simdi(); s.baslat(false); kitaplikBekle(15000); acilis.add((double) (simdi() - t)); bekle(900); }
        bekle(1500);
        for (int i = 0; i < 6; i++) { ac.add((double) ac("Kucuk5")); bekle(1000); if (i < 5) { kap.add((double) kapat()); bekle(600); } }
        for (int i = 0; i < 10; i++) { s.kareSifirla(); if (i % 2 == 0) ileri(); else geriSayfa(); bekle(900); cev.add(s.kareOku().uiEn); }
        for (int i = 0; i < 6; i++) { s.kareSifirla(); yakin(); bekle(500); s.ciftDokun(w / 2, h * .5f); bekle(800); yak.add(s.kareOku().uiEn); }
        new Araclar(s).sec("Kalem");
        for (int i = 0; i < 8; i++) { s.kareSifirla(); yaz(1, w * .56f + i * 40, h * .5f); bekle(250); yaz.add(s.kareOku().uiEn); s.dokunAd("Geri al", 1000); bekle(200); }
        JSONObject b = s.bellek();
        kapat();
        JSONObject o = Surucu.j("tur", "gun-olcumu", "ne", ne, "gun", gun, "acilis", seri(acilis), "acma", seri(ac), "kapama", seri(kap), "cevirmeUi", seri(cev), "yakinUi", seri(yak), "yazmaUi", seri(yaz), "bellek", b,
            "tarih", s.sh("date +%F").trim(), "ayarBoyu", s.sh("su 0 ls -la " + Ayarlar.DOSYA).trim(), "veri", s.sh("su 0 du -sk /data/data/" + Surucu.PKT).trim(), "defterler", s.sh("du -sk " + Defter.KLASOR).trim());
        s.yaz(o);
        return o;
    }

    void kos(int dakika) {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3", "Kucuk4", "Kucuk5", "Buyuk500", "Yogun", "Fosfor");
        s.sh("settings put global auto_time 0");
        Karisik k = new Karisik(s);
        k.baslat("Kucuk0", "Kucuk1", "Kucuk2", "Kucuk3", "Buyuk500", "Yogun", "Fosfor");
        for (int g = 1; g <= 7; g++) {
            olcum("bas", g);
            k.KITAP = g == 5 ? BUYUK : g == 7 ? new String[]{"Kucuk0", "Kucuk1", "Kucuk2", "Yogun", "Buyuk500"} : KUCUK;
            long son = simdi() + dakika * 60000L;
            int adim = 0, bakilan = 0, dogru = 0, onceUyusmaz = k.uyusmaz;
            List<Double> pss = new ArrayList<>(), ui = new ArrayList<>();
            while (simdi() < son) {
                adim++;
                String a = GUN[g - 1][r.nextInt(GUN[g - 1].length)];
                boolean olc = adim % 6 == 0;
                if (olc) s.kareSifirla();
                try { k.adim(a); } catch (RuntimeException e) { s.denetle("profil", "adim-hatasi-" + g + "-" + adim, false, "adim", a, "hata", String.valueOf(e)); k.acik = null; kitapligaDon(); }
                if (olc && !a.equals("yeniden")) ui.add(s.kareOku().uiEn);
                if (adim % 12 == 0 && k.acik != null) { bakilan++; if (k.dogrula("gun" + g + "-" + adim)) dogru++; }
                if (adim % 40 == 0) pss.add(s.bellek().optDouble("pss") / 1024);
            }
            k.normalZum();
            if (k.acik != null) k.dogrula("gun-sonu-" + g);
            kitapligaDon();
            k.acik = null;
            s.yaz(Surucu.j("tur", "gun", "gun", g, "adim", adim, "dogrulanan", bakilan, "dogru", dogru, "uyusmaz", k.uyusmaz - onceUyusmaz, "uiEnKotu", seri(ui), "pssMB", seri(pss)));
            s.denetle("profil", "gun-" + g, k.uyusmaz == onceUyusmaz && s.ayakta("gun-" + g), "adim", adim, "dogrulanan", bakilan);
            olcum("son", g);
            // Ertesi gün.
            s.sh("su 0 date -s @" + (System.currentTimeMillis() / 1000 + 86400));
            bekle(1500);
        }
        s.not("adimlar", new JSONObject(k.sayac));
    }
}
