package com.efnotes.tamtest;

import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** Kayıt, arka plan, ani kapanma, yeniden açılma ve büyük defter. */
final class Veri extends Ortak {
    Veri(Surucu s) { super(s); }

    private void kalem() { Surucu.Dugum d = s.cubukta("Kalem"); if (d != null) { s.dokun(d.x(), d.y()); bekle(250); if (s.menuAcik()) { s.geri(); bekle(450); } } }

    /** Yazdıktan [ms] sonra uygulama öldürülürse ne kadarı kalıyor? */
    void kayip() {
        hazirla("Kucuk0", "Kucuk1");
        for (String nasil : new String[]{"am force-stop", "arka plan + öldürme"}) for (int ms : new int[]{0, 300, 600, 1000, 1300, 1600, 2000, 3000}) for (int t = 0; t < 2; t++) {
            Defter once = Defter.oku(s, "Kucuk0");
            if (ac("Kucuk0") < 0) { kitapligaDon(); continue; }
            bekle(900);
            kalem();
            yaz(6, w * .56f, h * .5f);
            boolean arka = nasil.startsWith("arka");
            if (arka) { s.tus(KeyEvent.KEYCODE_HOME); }
            bekle(ms);
            s.sh("am force-stop " + Surucu.PKT);
            bekle(500);
            Defter ham = Defter.oku(s, "Kucuk0");
            s.baslat(true);
            kitaplikBekle(15000);
            bekle(1500);
            Defter sonra = Defter.oku(s, "Kucuk0");
            // Dosyaya yetişmemiş yazı oturumda beklemiş olabilir: defter açılınca geri gelmeli.
            ac("Kucuk0"); bekle(2500); kapat(); bekle(1800);
            Defter acinca = Defter.oku(s, "Kucuk0");
            s.yaz(Surucu.j("tur", "kayip", "nasil", nasil, "ms", ms, "yazilan", 6, "oldurunceDosyada", ham.oge() - once.oge(), "acilistaDosyada", sonra.oge() - once.oge(), "defterAcilinca", acinca.oge() - once.oge(), "bozuk", String.valueOf(ham.hata)));
            // Kayıt yarıdayken ölen uygulamanın dosyası o an yarımdır; söz verilen, yeniden açılınca bütün olmasıdır. Yarım kalan ayrıca yazılır.
            if (ham.hata != null) s.yaz(Surucu.j("tur", "yarim-kalan-kayit", "nasil", nasil, "ms", ms, "oldurunce", ham.hata, "acilista", String.valueOf(sonra.hata)));
            s.denetle("veri", "dosya-bozulmadi-" + nasil + "-" + ms, sonra.hata == null, "oldurunce", String.valueOf(ham.hata), "acilista", String.valueOf(sonra.hata));
            if (arka || ms >= 2000) s.denetle("veri", "yazi-kaldi-" + nasil + "-" + ms, acinca.oge() - once.oge() == 6, "kalan", acinca.oge() - once.oge());
        }
        // Hiç durmadan yazarken: kayıt arada diske iniyor mu?
        Defter once = Defter.oku(s, "Kucuk1");
        ac("Kucuk1"); bekle(900); kalem();
        long bas = simdi();
        int n = 0;
        while (simdi() - bas < 40000) { float x = w * .56f + (n % 6) * 60, y = h * .43f + (n / 6 % 11) * 48; s.kalem(new float[][]{{x, y}, {x + 20, y - 14}, {x + 40, y + 12}}, 120); n++; bekle(260); }
        s.sh("am force-stop " + Surucu.PKT);
        bekle(400);
        Defter ham = Defter.oku(s, "Kucuk1");
        s.baslat(true); kitaplikBekle(15000); bekle(1500);
        ac("Kucuk1"); bekle(2500); kapat(); bekle(1800);
        Defter son = Defter.oku(s, "Kucuk1");
        s.yaz(Surucu.j("tur", "kesintisiz-yazma", "yazilan", n, "oldurunceDosyada", ham.oge() - once.oge(), "defterAcilinca", son.oge() - once.oge()));
        s.denetle("veri", "durmadan-yazarken-ara-kayit", ham.oge() - once.oge() > n / 2, "yazilan", n, "dosyada", ham.oge() - once.oge());
    }

    /**
     * Kaydın tam ortasında ölen uygulama: yazılır, ana ekrana çıkılır ve 0-450 ms içinde uygulama durdurulur. Dosya o an yarım
     * kalmış olabilir; yeniden açılınca bütün olmalı ve son yazılan altı çizgi dahil hiçbir şey eksilmemeli.
     */
    void yarimKayit() {
        hazirla("Kucuk0", "Kucuk1");
        int yarim = 0, eksik = 0, bozuk = 0, n = 0;
        for (int t = 0; t < 30; t++) {
            Defter once = Defter.oku(s, "Kucuk0");
            if (ac("Kucuk0") < 0) { kitapligaDon(); continue; }
            bekle(900);
            kalem();
            yaz(6, w * .56f, h * .5f);
            s.tus(KeyEvent.KEYCODE_HOME);
            bekle(t % 10 * 50);
            s.sh("am force-stop " + Surucu.PKT);
            bekle(400);
            Defter ham = Defter.oku(s, "Kucuk0");
            s.baslat(true); kitaplikBekle(15000); bekle(1500);
            Defter sonra = Defter.oku(s, "Kucuk0");
            ac("Kucuk0"); bekle(2500); kapat(); bekle(1800);
            Defter acinca = Defter.oku(s, "Kucuk0");
            n++;
            if (ham.hata != null) yarim++;
            if (sonra.hata != null || acinca.hata != null) bozuk++;
            if (acinca.oge() - once.oge() != 6) { eksik++; s.resim("eksik-" + t); }
            s.yaz(Surucu.j("tur", "yarim-kayit", "ms", t % 10 * 50, "oldurunce", ham.hata == null ? ham.oge() - once.oge() : ham.hata, "acilista", sonra.hata == null ? sonra.oge() - once.oge() : sonra.hata, "defterAcilinca", acinca.oge() - once.oge()));
        }
        s.not("yarimken-olen", yarim + " / " + n);
        s.denetle("veri", "yarim-kayit-acilista-butun", n >= 25 && bozuk == 0, "deneme", n, "yarimken", yarim, "bozuk", bozuk);
        s.denetle("veri", "yarim-kayitta-yazi-eksilmez", n >= 25 && eksik == 0, "deneme", n, "yarimken", yarim, "eksik", eksik);
    }

    /** Arka plan ve yeniden açılma: yer, sayfa, içerik. */
    void arkaPlan() {
        hazirla("Kucuk0", "Kucuk1");
        ac("Kucuk1"); bekle(1500);
        for (int i = 0; i < 4; i++) { ileri(); bekle(900); }
        kalem();
        yaz(4, w * .56f, h * .4f);
        bekle(2500);
        s.durul(2500);
        int[] g = sayfaResmi();
        List<Double> don = new ArrayList<>();
        s.not("bellek-bas", s.bellek());
        for (int i = 0; i < 100; i++) {
            s.tus(KeyEvent.KEYCODE_HOME);
            bekle(250 + r.nextInt(500));
            long t = simdi();
            s.baslat(false);
            if (!defterBekle(5000)) { s.denetle("arkaplan", "donus-" + i, false); break; }
            don.add((double) (simdi() - t));
        }
        s.durul(2500);
        double f = Surucu.fark(g, sayfaResmi());
        s.denetle("arkaplan", "100-donus-ayni-sayfa", don.size() == 100 && f < 1.5 && s.ayakta("arkaplan"), "fark", f, "sure", seri(don));
        for (int i = 0; i < 20; i++) { s.tus(KeyEvent.KEYCODE_SLEEP); bekle(700); s.tus(KeyEvent.KEYCODE_WAKEUP); s.sh("wm dismiss-keyguard"); bekle(700); }
        s.durul(2500);
        f = Surucu.fark(g, sayfaResmi());
        s.denetle("arkaplan", "20-ekran-kapat-ac", f < 1.5 && s.ayakta("uyku"), "fark", f);
        // Android belleği alırsa (süreç arka planda öldürülür, görev kalır).
        for (int i = 0; i < 5; i++) {
            s.tus(KeyEvent.KEYCODE_HOME); bekle(2500);
            s.sh("am kill " + Surucu.PKT); bekle(600);
            boolean oldu = s.surec().isEmpty();
            s.baslat(false); bekle(3500);
            List<Surucu.Dugum> l = s.ekran();
            s.yaz(Surucu.j("tur", "surec-olumu", "i", i, "oldu", oldu, "yer", defterMi(l) ? "defter" : kitaplikMi(l) ? "kitaplik" : "belirsiz"));
            if (kitaplikMi(l)) ac("Kucuk1");
            bekle(1800); s.durul(2500);
            f = Surucu.fark(g, sayfaResmi());
            s.denetle("arkaplan", "surec-olunce-ayni-sayfa-" + i, f < 1.5, "fark", f);
            if (f >= 1.5) s.resim("surec-" + i);
        }
        // Bellek sıkışması bildirimi.
        for (String sv : new String[]{"RUNNING_MODERATE", "RUNNING_LOW", "RUNNING_CRITICAL"}) { s.sh("am send-trim-memory " + Surucu.PKT + " " + sv); bekle(600); ileri(); bekle(900); geriSayfa(); bekle(1100); s.durul(2000); f = Surucu.fark(g, sayfaResmi()); s.denetle("arkaplan", "bellek-" + sv, f < 1.5 && s.ayakta(sv), "fark", f); }
        // Ekran döndürme.
        for (int i = 0; i < 6; i++) { s.sh("settings put system accelerometer_rotation 0"); s.sh("settings put system user_rotation " + (i % 2 == 0 ? 1 : 0)); bekle(1800); s.denetle("arkaplan", "dondurme-" + i, s.ayakta("dondurme") && defterde()); if (i < 2) s.resim("dondurme-" + i); }
        s.durul(2500);
        f = Surucu.fark(g, sayfaResmi());
        s.denetle("arkaplan", "dondurup-geri-gelince-ayni", f < 1.5, "fark", f);
        kapat();
        // Kitaplığın kendisi arka plana.
        for (int i = 0; i < 20; i++) { s.tus(KeyEvent.KEYCODE_HOME); bekle(400); s.baslat(false); bekle(400); }
        s.denetle("arkaplan", "kitaplik-20-donus", kitaplikta() && s.ayakta("kitaplik-donus"));
        s.not("bellek-son", s.bellek());
    }

    /** Uygulamanın açılışı: soğuk ve ılık, ilk kare ve kitaplığın görünmesi. */
    void acilis() {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2");
        List<Double> am = new ArrayList<>(), kit = new ArrayList<>(), ilik = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            s.sh("am force-stop " + Surucu.PKT); bekle(700);
            long t = simdi();
            am.add((double) s.baslat(false));
            if (!kitaplikBekle(15000)) { s.denetle("acilis", "kitaplik-gelmedi-" + i, false); continue; }
            kit.add((double) (simdi() - t));
            bekle(500);
            if (i % 3 == 0) { s.tus(KeyEvent.KEYCODE_HOME); bekle(500); ilik.add((double) s.baslat(false)); }
        }
        s.yaz(Surucu.j("tur", "acilis", "sogukIlkKare", seri(am), "sogukKitaplik", seri(kit), "ilik", seri(ilik)));
        s.denetle("acilis", "30-soguk-acilis", kit.size() == 30);
    }

    /** Büyük ve yoğun defterler: açma, çevirme, yakınlaştırma, yazma, kaydetme. */
    void buyuk() {
        hazirla("Kucuk0", "Buyuk500", "Yogun", "Fosfor");
        for (String k : new String[]{"Kucuk0", "Buyuk500", "Yogun", "Fosfor"}) {
            Defter once = Defter.oku(s, k);
            List<Double> acma = new ArrayList<>(), kapama = new ArrayList<>();
            for (int i = 0; i < 12; i++) { acma.add((double) ac(k)); bekle(900); if (i < 11) { kapama.add((double) kapat()); bekle(500); } }
            s.yaz(Surucu.j("tur", "buyuk-ac", "defter", k, "ne", once.toString(), "bayt", once.bayt, "acma", seri(acma), "kapama", seri(kapama)));
            bekle(1500);
            olc(k, "cevirme", 30, () -> { ileri(); bekle(850); });
            olc(k, "geri-cevirme", 20, () -> { geriSayfa(); bekle(850); });
            olc(k, "hizli-cevirme", 20, () -> { ileri(); bekle(160); });
            bekle(1200);
            olc(k, "yakinlastirma", 12, () -> { yakin(); bekle(500); s.ciftDokun(w / 2, h * .5f); bekle(800); });
            sigdir(); yakin(); bekle(900);
            olc(k, "yakinken-kaydirma", 15, () -> { s.kaydir(w * .6f, h * .6f, w * .45f, h * .45f, 220); bekle(300); s.kaydir(w * .45f, h * .45f, w * .6f, h * .6f, 220); bekle(300); });
            // Kaydırma sayfayı kenara götürmüş olabilir: ortalayıp sağ sayfaya yazılır.
            sigdir(); yakin(); bekle(900);
            kalem();
            olc(k, "yakinken-yazma", 12, () -> yaz(2, w * .6f, h * .5f));
            sigdir();
            olc(k, "yazma", 12, () -> yaz(2, w * .56f, h * .42f));
            Defter son = dosya(k, 4500);
            s.denetle("buyuk", k + "-yazilanlar-dosyada", son.oge() - once.oge() == 48, "beklenen", 48, "dosyada", son.oge() - once.oge(), "hata", son.hata);
            s.not("bellek-" + k, s.bellek());
            kapat(); bekle(1500);
            s.denetle("buyuk", k + "-kapaninca-ayni", Defter.oku(s, k).parmakIzi() == son.parmakIzi());
        }
    }

    void olc(String k, String ne, int kez, Runnable is) {
        List<Double> en = new ArrayList<>(), p95 = new ArrayList<>(), fps = new ArrayList<>();
        int kare = 0, y16 = 0, y33 = 0;
        for (int i = 0; i < kez; i++) {
            s.kareSifirla();
            is.run();
            Surucu.Kare a = s.kareOku();
            if (a.kare == 0) continue;
            en.add(a.uiEn); p95.add(a.uiP95); fps.add(a.fps); kare += a.kare; y16 += a.yavas16; y33 += a.yavas33;
        }
        s.yaz(Surucu.j("tur", "olcum", "defter", k, "islem", ne, "kez", kez, "kare", kare, "ui16ustu", y16, "ui33ustu", y33, "uiEn", seri(en), "uiP95", seri(p95), "fpsYazilimGpu", seri(fps)));
    }

    /** Hareketlerin ekran kaydı: titreme, beyaz ya da siyah kare aramak için. */
    void film() {
        hazirla("Kucuk0", "Kucuk1", "Fosfor");
        ac("Kucuk0"); bekle(1500); kapat(); bekle(800);
        cek("ac-kapa", () -> { for (int i = 0; i < 4; i++) { ac(i % 2 == 0 ? "Kucuk0" : "Kucuk1"); bekle(900); kapat(); bekle(700); } });
        ac("Kucuk1"); bekle(1500);
        cek("cevir", () -> { for (int i = 0; i < 6; i++) { ileri(); bekle(900); } for (int i = 0; i < 3; i++) { geriSayfa(); bekle(900); } });
        cek("hizli-cevir", () -> { for (int i = 0; i < 8; i++) { ileri(); bekle(150); } bekle(1200); });
        cek("yakin", () -> { for (int i = 0; i < 4; i++) { yakin(); bekle(700); s.ciftDokun(w / 2, h * .5f); bekle(900); } });
        kalem();
        cek("yaz", () -> { yaz(12, w * .56f, h * .45f); bekle(600); });
        cek("menuler", () -> { for (String m : new String[]{"Kalem", "Silgi", "Stickerlar", "Defter ayarları", "Sayfalar"}) { s.dokunAd(m, 1500); bekle(500); if (m.equals("Silgi")) { s.dokunAd(m, 500); bekle(400); } if (m.equals("Sayfalar")) s.dokunAd(m, 500); else s.geri(); bekle(500); } });
        kitapligaDon();
        cek("kitaplik", () -> { s.dokunAd("Sol menüyü aç", 1500); bekle(700); s.dokunAd("Ayarlar", 1500); bekle(900); s.geri(); bekle(800); s.dokunAd("Yeni", 1500); bekle(700); s.geri(); bekle(700); });
    }

    private void cek(String ad, Runnable is) {
        String f = "/data/local/tmp/film-" + ad + ".mp4";
        Thread t = new Thread(() -> s.sh("screenrecord --bit-rate 16000000 --time-limit 40 " + f));
        t.start();
        bekle(900);
        try { is.run(); } catch (Throwable e) { s.not("film-hata-" + ad, e.toString()); }
        s.sh("pkill -INT screenrecord");
        try { t.join(6000); } catch (InterruptedException ignored) { }
        bekle(500);
        s.dosya("film-" + ad + ".mp4", s.shHam("cat " + f));
        s.sh("rm " + f);
    }
}
