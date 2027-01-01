package com.efnotes.tamtest;

import android.graphics.Rect;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bölüm 12 D: her menü, pencere ve panel; açılma, kapanma, taşma, dokunma alanı ve karışan istekler. */
final class Menuler extends Ortak {
    Menuler(Surucu s) { super(s); }

    interface Acan { void ac(); }

    private Set<String> isimler(List<Surucu.Dugum> l) { Set<String> k = new HashSet<>(); for (Surucu.Dugum d : l) if (!d.isim().isEmpty()) k.add(d.isim()); return k; }

    private Set<String> taban;
    private int[] tabanResim;
    private boolean defterYeri, zumlu;

    private void tabanAl() { s.durul(2500); taban = isimler(s.ekran()); tabanResim = s.kucuk(48, 80); }

    private List<Surucu.Dugum> yeniler() { List<Surucu.Dugum> y = new ArrayList<>(); for (Surucu.Dugum d : s.ekran()) if (!d.isim().isEmpty() && !taban.contains(d.isim()) && !(defterYeri && d.r.bottom < 125)) y.add(d); return y; }

    private boolean acildiMi(long ms) { long son = simdi() + ms; do { List<Surucu.Dugum> y = yeniler(); if (y.size() >= 2) return true; for (Surucu.Dugum d : y) if (d.isaretlenir || d.isim().equals("Önceki araca dön") || defterYeri && d.isim().equals("Ayarlar")) return true; bekle(15); } while (simdi() < son); return false; }

    /** Pencerede klavye açıksa geri tuşu yalnız onu indirir; klavye menünün parçası sayılmasın. */
    private void klavyeyiKapat() { if (klavye()) { s.geri(); bekle(700); } }

    private boolean kapandiMi(long ms) { long son = simdi() + ms; do { if (yeniler().isEmpty()) return true; bekle(15); } while (simdi() < son); return false; }

    private boolean yerimde() { return defterYeri ? defterde() || s.var("Geri al") : s.var("Yeni") && !s.var("Sayfalar"); }

    private void toparla() {
        for (int i = 0; i < 4 && !(yeniler().isEmpty() && yerimde()); i++) { s.geri(); bekle(500); }
        if (defterYeri && !defterde()) { kitapligaDon(); ac("Kucuk1"); bekle(1500); }
        if (defterYeri && zumlu) { sigdir(); zumlu = false; }
        if (!defterYeri && !kitaplikta()) kitapligaDon();
        s.durul(2000);
    }

    /** [kapatirMi]: dışına dokununca kapanması beklenir mi (yan panel açık kalır). */
    void menu(String ad, boolean disariKapatir, Acan a, Acan baska) {
        int onceHata = s.basarisiz;
        olcumler = null;
        tekrar = 0;
        org.json.JSONObject once = s.bellek();
        Acan sayan = () -> { tekrar++; a.ac(); };
        try { dene(ad, disariKapatir, sayan, baska); } catch (RuntimeException e) { s.denetle("menu", ad + "-surucu-hatasi", false, "hata", String.valueOf(e)); kitapligaDon(); }
        toparla();
        s.yaz(Surucu.j("tur", "matris", "bilesen", ad, "olcum", olcumler, "bellekOnce", once, "bellekSonra", s.bellek(), "hata", s.basarisiz - onceHata, "tekrar", tekrar));
    }

    private org.json.JSONObject olcumler;
    private int tekrar;

    private void dene(String ad, boolean disariKapatir, Acan a, Acan baska) {
        toparla();
        List<Double> ac = new ArrayList<>(), kap = new ArrayList<>(), kapGeri = new ArrayList<>(), ui = new ArrayList<>(), fps = new ArrayList<>();
        // Açılma + geri tuşuyla kapanma, 5 kez.
        for (int i = 0; i < 5; i++) {
            s.kareSifirla();
            long t = simdi();
            a.ac();
            if (!acildiMi(10000)) { s.denetle("menu", ad + "-acilir", false, "deneme", i); toparla(); return; }
            ac.add((double) (simdi() - Math.max(t, s.sonDokunus)));
            bekle(420);
            Surucu.Kare kr = s.kareOku();
            ui.add(kr.uiEn);
            if (kr.fps > 0) fps.add(kr.fps);
            if (i == 0) incele(ad);
            boolean kl = klavye();
            t = simdi();
            s.geri();
            // Klavye açıksa Android'de ilk geri yalnız klavyeyi indirir.
            if (kl && !kapandiMi(900)) { s.geri(); if (i == 0) s.not("klavye-once-kapandi", ad); }
            if (!kapandiMi(2500)) { s.denetle("menu", ad + "-geri-kapatir", false, "kalan", kalan()); toparla(); break; }
            kapGeri.add((double) (simdi() - t));
            bekle(250);
        }
        olcumler = Surucu.j("acilma", seri(ac), "kapanma", seri(kapGeri), "uiEn", seri(ui), "fpsYazilimGpu", seri(fps), "fpsEnAz", fps.isEmpty() ? null : java.util.Collections.min(fps));
        s.denetle("menu", ad + "-geri-kapatir", yerimde() && kapGeri.size() == 5, "acilma", seri(ac), "kapanma", seri(kapGeri), "ui", seri(ui));
        toparla();
        // Dışarı dokunma: menünün dışında kalan ayrı noktalara, her biri yeniden açılarak.
        Rect alan = null;
        int denenen = 0, kapanan = 0;
        StringBuilder kalan = new StringBuilder();
        for (float[] p : new float[][]{{w * .975f, h * .5f}, {w * .025f, h * .5f}, {w * .5f, h * .973f}, {w * .025f, h * .8f}, {w * .975f, h * .3f}}) {
            if (denenen == 3) break;
            a.ac(); acildiMi(3000); bekle(700);
            klavyeyiKapat();
            alan = alan();
            if (alan != null && alan.contains((int) p[0], (int) p[1])) { toparla(); continue; }
            denenen++;
            long t = simdi();
            s.dokun(p[0], p[1]);
            if (kapandiMi(2200)) { kapanan++; kap.add((double) (simdi() - t)); } else kalan.append(Math.round(p[0])).append(',').append(Math.round(p[1])).append(' ');
            toparla();
        }
        s.denetle("menu", ad + "-disari-dokunma", denenen > 0 && (disariKapatir ? kapanan == denenen : kapanan == 0), "denenen", denenen, "kapanan", kapanan, "kapatmayanNokta", kalan.toString(), "ms", seri(kap));
        // İçeride kaydırma.
        a.ac(); acildiMi(3000); bekle(350);
        Rect ic = alan();
        Surucu.Dugum kay = s.bul(d -> d.kayar && d.r.height() > 200 && (ic == null || ic.contains(d.x(), d.y())));
        if (kay != null) { s.kaydir(kay.x(), kay.r.bottom - 50, kay.x(), kay.r.top + 50, 260); bekle(400); s.kaydir(kay.x(), kay.r.top + 50, kay.x(), kay.r.bottom - 50, 260); bekle(400); s.denetle("menu", ad + "-iceride-kaydirma", !yeniler().isEmpty() || !disariKapatir); }
        toparla();
        // Hızlı aç kapa.
        for (int i = 0; i < 8; i++) { a.ac(); bekle(40 + r.nextInt(120)); s.geri(); bekle(30 + r.nextInt(90)); if (i % 3 == 2 && !yerimde()) { toparla(); } }
        toparla();
        s.denetle("menu", ad + "-hizli-ac-kapa", s.ayakta(ad) && temiz(), "kalan", kalan(), "resimFarki", fark());
        // Açıkken başka menü.
        a.ac(); acildiMi(2500); bekle(120);
        baska.ac(); bekle(700);
        s.resim("ustuste-" + ad);
        toparla();
        s.denetle("menu", ad + "-acikken-baska-menu", s.ayakta(ad) && temiz(), "kalan", kalan(), "resimFarki", fark());
        if (defterYeri) {
            a.ac(); acildiMi(2500); bekle(200); ileri(); bekle(700); geriSayfa(); bekle(900);
            toparla();
            s.denetle("menu", ad + "-acikken-sayfa-cevirme", s.ayakta(ad) && yerimde(), "kalan", kalan());
            a.ac(); acildiMi(2500); bekle(200); yakin(); bekle(500); uzak(); bekle(500); zumlu = true;
            toparla();
            s.denetle("menu", ad + "-acikken-yakinlastirma", s.ayakta(ad) && yerimde(), "kalan", kalan());
        }
        a.ac(); acildiMi(2500); bekle(200);
        s.tus(KeyEvent.KEYCODE_HOME); bekle(800); s.baslat(false); bekle(900);
        boolean durdu = !yeniler().isEmpty();
        toparla();
        boolean temizdi = s.ayakta(ad) && temiz();
        String kalanlar = kalan();
        // Tutmadıysa kendiliğinden mi geç kapandı, yoksa açık mı kaldı: sonuç değişmez, yalnız yazılır.
        long gec = -1;
        if (!temizdi) { long t = simdi(); while (simdi() - t < 5000) { if (temiz()) { gec = simdi() - t; break; } bekle(50); } }
        s.denetle("menu", ad + "-acikken-arka-plan", temizdi, "donunceAcik", durdu, "kalan", kalanlar, "kendiligindenKapanmaMs", gec);
    }

    private boolean klavye() { return s.sh("dumpsys input_method").contains("mInputShown=true"); }

    private String kalan() { StringBuilder b = new StringBuilder(); for (Surucu.Dugum d : yeniler()) if (b.length() < 200) b.append(d.isim()).append(" / "); return b.toString(); }

    private double fark() { return Surucu.fark(tabanResim, s.kucuk(48, 80)); }

    private boolean temiz() { return yeniler().isEmpty() && yerimde(); }

    private Rect alan() { Rect a = null; for (Surucu.Dugum d : yeniler()) { if (a == null) a = new Rect(d.r); else a.union(d.r); } if (a != null) a.inset(-30, -30); return a; }

    /** Taşma ve dokunma alanı. */
    private void incele(String ad) {
        s.dok("menu-" + ad);
        int tasan = 0, kucuk = 0, dokunulur = 0;
        StringBuilder kim = new StringBuilder(), tasanlar = new StringBuilder();
        for (Surucu.Dugum d : s.ekran()) {
            if (taban.contains(d.isim()) && !d.isim().isEmpty()) continue;
            if (defterYeri && d.r.bottom < 125) continue; // çubuğun kaydırılınca kesilen son düğmesi
            if (d.klavye) continue; // klavyenin kendi düğmeleri
            if (d.r.left < -1 || d.r.right > w + 1 || d.r.top < -1 || d.r.bottom > h + 1) { tasan++; tasanlar.append(d.isim()).append(' ').append(d.r.toShortString()).append("; "); }
            if (d.tik && d.acik) {
                dokunulur++;
                float en = d.r.width() / s.yog, boy = d.r.height() / s.yog;
                if (Math.min(en, boy) < 32) { kucuk++; if (kim.length() < 300) kim.append(d.isim()).append(' ').append(Math.round(en)).append('x').append(Math.round(boy)).append("; "); }
            }
        }
        s.denetle("menu", ad + "-tasmiyor", tasan == 0, "tasan", tasan, "kim", tasanlar.toString());
        s.yaz(Surucu.j("tur", "dokunma-alani", "menu", ad, "dokunulur", dokunulur, "32dpAlti", kucuk, "kim", kim.toString()));
    }

    void defter() {
        hazirla("Kucuk0", "Kucuk1");
        ac("Kucuk1"); bekle(1800); ileri(); bekle(1000);
        defterYeri = true;
        Araclar ar = new Araclar(s);
        ar.sec("Kalem");
        tabanAl();
        Acan ayar = () -> s.dokunAd("Defter ayarları", 1000), stick = () -> s.dokunAd("Stickerlar", 1000);
        for (String t : new String[]{"Kalem", "Fosforlu kalem", "Silgi", "Bant", "Şekil", "Metin kutusu", "Seç"}) {
            toparla();
            Surucu.Dugum d = ar.arac(t);
            if (d == null) { s.denetle("menu", t + "-cubukta-yok", false); continue; }
            s.dokun(d.x(), d.y()); bekle(1100);
            for (int i = 0; i < 3 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(900); }
            tabanAl();
            menu("arac-" + t, true, () -> { Surucu.Dugum x = Surucu.KALEM_ORTA.containsKey(t) ? s.cubukta(t) : s.bul(t); if (x != null) s.dokun(x.x(), x.y()); }, stick);
        }
        ar.sec("Kalem");
        tabanAl();
        menu("Stickerlar", true, stick, ayar);
        menu("Ekle", true, () -> s.dokunAd("Ekle", 1000), stick);
        menu("Defter ayarları", true, ayar, stick);
        s.not("bellek", s.bellek());
    }

    void kitaplik() {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2");
        defterYeri = false;
        tabanAl();
        Acan yeni = () -> s.dokunAd("Yeni", 6000), gor = () -> s.dokunAd("Görünüm seçenekleri", 6000);
        menu("Yeni", true, yeni, gor);
        menu("Görünüm seçenekleri", true, gor, yeni);
        menu("Sol menü", true, () -> s.dokunAd("Sol menüyü aç", 6000), yeni);
        menu("Kitap uzun basma", true, () -> { Surucu.Dugum d = s.bul("Kucuk1"); if (d != null) s.uzunBas(d.x(), d.y() - 150); }, yeni);
        menu("Yeni defter", true, () -> { s.dokunAd("Yeni", 6000); s.dokunAd("Yeni defter", 6000); }, yeni);
        menu("Ajanda", true, () -> { s.dokunAd("Yeni", 6000); s.dokunAd("Ajanda", 6000); }, yeni);
        menu("Günlük", true, () -> { s.dokunAd("Yeni", 6000); s.dokunAd("Günlük", 6000); }, yeni);
        menu("Yeni klasör", true, () -> { s.dokunAd("Yeni", 6000); s.dokunAd("Yeni klasör", 6000); }, yeni);
        for (String p : new String[]{"Ayarlar", "Bulut", "Çöp kutusu"}) menu(p, true, () -> { s.dokunAd("Sol menüyü aç", 6000); bekle(300); s.dokunAd(p, 6000); }, yeni);
        s.not("bellek", s.bellek());
    }

    /**
     * Sol menüden Bulut, [kez] defa. Tek sıralarda menü daha kayarken dokunulur, çiftlerde oturması beklenir;
     * açılmazsa dokunuşun yeri yazılır. Sonunda menünün kendi boş yerlerine dokununca açık kaldığına bakılır.
     */
    void solMenu(int kez) {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2");
        defterYeri = false;
        tabanAl();
        int[] acilmayan = new int[2], sayi = new int[2];
        for (int i = 0; i < kez; i++) {
            boolean oturmus = i % 2 == 0;
            if (!s.dokunAd("Sol menüyü aç", 3000)) { toparla(); continue; }
            if (oturmus) bekle(1500); else bekle(300);
            Surucu.Dugum b = s.bekle("Bulut", 1500);
            if (b == null) { s.not("solmenu-bulunamadi", i); toparla(); continue; }
            String yer = b.r.toShortString();
            s.dokun(b.x(), b.y());
            sayi[oturmus ? 0 : 1]++;
            bekle(200);
            boolean acildi = s.bekle(l -> { for (Surucu.Dugum d : l) if (d.isim().equals("Kapat")) return d; return null; }, 4000) != null;
            if (!acildi) { acilmayan[oturmus ? 0 : 1]++; s.resim("solmenu-" + i); }
            s.yaz(Surucu.j("tur", "solmenu", "i", i, "oturmus", oturmus, "yer", yer, "x", b.x(), "y", b.y(), "acildi", acildi));
            toparla();
            bekle(i % 3 * 120);
        }
        s.denetle("menu", "solmenu-oturunca-acilir", acilmayan[0] == 0, "deneme", sayi[0], "acilmayan", acilmayan[0]);
        s.not("solmenu-kayarken", "deneme " + sayi[1] + " acilmayan " + acilmayan[1]);
        for (float[] n : new float[][]{{.006f, .3f}, {.006f, .6f}, {.006f, .92f}, {.12f, .035f}, {.12f, .997f}}) {
            s.dokunAd("Sol menüyü aç", 3000); bekle(1500);
            boolean once = s.var("Son Açılanlar");
            s.dokun(w * n[0], h * n[1]); bekle(1500);
            s.denetle("menu", "solmenu-bos-yer-kapatmiyor", once && s.var("Son Açılanlar"), "yer", n[0] + "," + n[1], "acikti", once);
            toparla();
        }
        s.dokunAd("Sol menüyü aç", 3000); bekle(1500);
        s.dokun(w * .8f, h * .5f); bekle(1500);
        s.denetle("menu", "solmenu-yanina-dokununca-kapanir", !s.var("Son Açılanlar") && yerimde());
    }
}
