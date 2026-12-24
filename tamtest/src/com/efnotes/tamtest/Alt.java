package com.efnotes.tamtest;

import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;

/** Bölüm 12 D: alt pencereler, listeler, yan panel, ayar sayfaları ve Android'in kendi pencerelerine geçişler. */
final class Alt extends Ortak {
    Alt(Surucu s) { super(s); }

    private Set<String> taban;

    private Set<String> isimler() { Set<String> k = new HashSet<>(); for (Surucu.Dugum d : s.ekran()) if (!d.isim().isEmpty()) k.add(d.isim()); return k; }

    private int yeni() { int n = 0; for (String a : isimler()) if (!taban.contains(a)) n++; return n; }

    /** Taban ekrandaki adların en az onda sekizi yerinde ve fazlalık yok. */
    private boolean tabanda() { Set<String> k = isimler(); int var = 0, fazla = 0; for (String a : taban) if (k.contains(a)) var++; for (String a : k) if (!taban.contains(a)) fazla++; return fazla == 0 && var >= taban.size() * .8; }

    /**
     * Taban ekran yerinde duruyor: sayfa değiştiren menünün iki sayfası arasında kaldığı an, menü ekranda yokmuş gibi görünür;
     * çeyrek saniye sonra bir daha bakılır.
     */
    private boolean tabandaKaldi(long ms) { long son = simdi() + ms; do { if (tabanda()) { bekle(250); if (tabanda()) return true; } bekle(15); } while (simdi() < son); return false; }

    private boolean bek(java.util.function.BooleanSupplier b, long ms) { long son = simdi() + ms; do { if (b.getAsBoolean()) return true; bekle(15); } while (simdi() < son); return false; }

    private boolean klavye() { return s.sh("dumpsys input_method").contains("mInputShown=true"); }

    /** [ust] taban ekranı kurar; [ac] pencereyi açar; [kapat] verilmezse geri tuşu kapatır. */
    void alt(String ad, Runnable ust, Runnable ac, Runnable kapat) {
        int hata0 = s.basarisiz, tekrar = 0;
        List<Double> a = new ArrayList<>(), k = new ArrayList<>(), ui = new ArrayList<>(), fps = new ArrayList<>();
        JSONObject once = null;
        try {
            ust.run(); s.durul(2500); taban = isimler();
            once = s.bellek();
            for (int i = 0; i < 5; i++) {
                s.kareSifirla();
                long t = simdi();
                ac.run(); tekrar++;
                if (!bek(() -> yeni() >= 1, 4000)) { s.denetle("alt", ad + "-acilir", false, "deneme", i); break; }
                a.add((double) (simdi() - Math.max(t, s.sonDokunus)));
                bekle(450);
                Surucu.Kare kr = s.kareOku();
                ui.add(kr.uiEn);
                if (kr.fps > 0) fps.add(kr.fps);
                if (i == 0) incele(ad);
                boolean kl = kapat == null && klavye();
                t = simdi();
                if (kapat == null) s.geri(); else kapat.run();
                if (kl && !bek(this::tabanda, 900)) s.geri();
                if (!tabandaKaldi(4000)) { s.denetle("alt", ad + "-kapaninca-ust-ekran", false, "fazla", yeni()); ust.run(); s.durul(2500); taban = isimler(); continue; }
                k.add((double) (simdi() - Math.max(t, kapat == null ? t : s.sonDokunus)));
                bekle(250);
            }
            s.denetle("alt", ad, a.size() == 5 && k.size() == 5, "acilma", seri(a), "kapanma", seri(k));
            // Hızlı aç kapa: sonunda ekran tabanda ve uygulama ayakta.
            for (int i = 0; i < 6; i++) { ac.run(); tekrar++; bekle(60 + r.nextInt(200)); if (kapat == null) s.geri(); else kapat.run(); bekle(60 + r.nextInt(150)); if (!bek(this::tabanda, 1200)) { ust.run(); s.durul(1500); taban = isimler(); } }
            s.denetle("alt", ad + "-hizli-ac-kapa", s.ayakta(ad) && bek(this::tabanda, 4000), "fazla", yeni());
        } catch (RuntimeException e) { s.denetle("alt", ad + "-surucu-hatasi", false, "hata", String.valueOf(e)); }
        s.yaz(Surucu.j("tur", "matris", "bilesen", ad, "olcum", Surucu.j("acilma", seri(a), "kapanma", seri(k), "uiEn", seri(ui), "fpsYazilimGpu", seri(fps), "fpsEnAz", fps.isEmpty() ? null : java.util.Collections.min(fps)),
            "bellekOnce", once, "bellekSonra", s.bellek(), "hata", s.basarisiz - hata0, "tekrar", tekrar));
    }

    private void incele(String ad) {
        s.dok("alt-" + ad);
        int tasan = 0, kucuk = 0, dok = 0;
        StringBuilder kim = new StringBuilder(), tasanlar = new StringBuilder();
        for (Surucu.Dugum d : s.ekran()) {
            if (taban.contains(d.isim()) && !d.isim().isEmpty()) continue;
            if (d.klavye) continue; // klavyenin kendi düğmeleri
            // Adsız ve dokunulmayan düğümler çizim tuvalleridir; pencerenin parçası değildir.
            if (d.isim().isEmpty() && !d.tik) continue;
            if (d.r.left < -1 || d.r.right > w + 1 || d.r.top < -1 || d.r.bottom > h + 1) { tasan++; tasanlar.append(d.isim()).append(' ').append(d.r.toShortString()).append("; "); }
            if (d.tik && d.acik) {
                dok++;
                float en = d.r.width() / s.yog, boy = d.r.height() / s.yog;
                if (Math.min(en, boy) < 32) { kucuk++; if (kim.length() < 300) kim.append(d.isim()).append(' ').append(Math.round(en)).append('x').append(Math.round(boy)).append("; "); }
            }
        }
        s.denetle("alt", ad + "-tasmiyor", tasan == 0, "tasan", tasan, "kim", tasanlar.toString());
        s.yaz(Surucu.j("tur", "dokunma-alani", "menu", ad, "dokunulur", dok, "32dpAlti", kucuk, "kim", kim.toString()));
    }

    /** Öndeki uygulama biz miyiz (açılır pencerelerin adı uygulamayı taşımadığı için odaktaki uygulamaya bakılır). */
    private boolean bizde() {
        String o = "";
        for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l;
        return o.contains(Surucu.PKT);
    }

    /** Android'in kendi penceresini (fotoğraf seçici, paylaşma, dosya) açan satır: açılmalı, geri dönünce aynı yer. */
    void dis(String ad, Runnable ust, Runnable ac) {
        for (int i = 0; i < 2; i++) {
            ust.run(); s.durul(2500);
            boolean defter = defterde();
            ac.run();
            boolean cikti = bek(() -> !bizde(), 8000);
            bekle(1500);
            if (i == 0) s.dok("dis-" + ad);
            for (int g = 0; g < 5 && !bizde(); g++) { s.geri(); bekle(900); }
            bekle(700);
            boolean yer = bek(() -> defter ? defterde() || s.var("Geri al") || s.var("Kement") : kitaplikta() || s.var("Yeni"), 5000);
            s.denetle("alt", "dis-" + ad + "-" + i, cikti && yer && s.ayakta(ad), "acildi", cikti, "dondu", yer);
        }
    }

    private void defterTaban() {
        // Önce panel: açık panel menü sanılıp geri tuşuna basılırsa defter kapanır.
        paneliKapat();
        for (int i = 0; i < 4 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(500); }
        if (!defterde()) { kitapligaDon(); ac("Kucuk1"); bekle(1500); paneliKapat(); ileri(); bekle(900); }
        new Araclar(s).sec("Kalem");
        bekle(300);
    }

    /** Yan bölme (Sayfalar, Arama) menü değildir: geri tuşu ile değil kendi düğmesiyle kapanır, defter kapansa da açık kalır. */
    private void paneliKapat() { if (!panel(false)) s.not("panel-kapanmadi", "alt"); }

    /** Paneli açar ve küçük resimlerin sekmesine geçer. */
    private void paneliAc() {
        defterTaban();
        panel(true);
        for (int i = 0; i < 3 && !bek(() -> s.var("Sayfa seçenekleri"), 2500); i++) { Surucu.Dugum d = s.bul(x -> x.r.top > 125 && Surucu.uyar(x, "Sayfalar")); if (d != null) s.dokun(d.x(), d.y()); }
    }

    private void geriDugmesi() { Surucu.Dugum d = s.bekle("Geri", 1500); if (d != null) s.dokun(d.x(), d.y()); }

    /** Alt sayfada geri tuşu: bir üst sayfaya mı döner, bütün menüyü mü kapatır? Yargı değil, kayıt. */
    private void geriTusuNereye(String menu, String alt, String ustteki) {
        menuUstu(menu); s.dokunAd(alt, 1500); bekle(900);
        boolean acikti = s.var("Geri");
        s.geri(); bekle(1000);
        s.yaz(Surucu.j("tur", "geri-tusu", "menu", menu + " › " + alt, "alttaydi", acikti, "sonra", s.var(ustteki) ? "ust-sayfa" : defterde() ? "menu-kapandi" : "defter-kapandi"));
    }

    private void menuUstu(String m) { defterTaban(); s.dokunAd(m, 1500); bekle(700); }

    void defterici() {
        hazirla("Kucuk0", "Kucuk1");
        Runnable panel = this::paneliAc;
        Runnable dugme = () -> { Surucu.Dugum d = s.bul(x -> x.r.top < 125 && Surucu.uyar(x, "Sayfalar")); if (d != null) s.dokun(d.x(), d.y()); };
        alt("Sayfalar paneli", this::defterTaban, dugme, dugme);
        alt("Sayfa seçenekleri", panel, () -> { Surucu.Dugum d = s.bul(x -> x.r.top > 250 && Surucu.uyar(x, "Sayfa seçenekleri")); if (d != null) s.dokun(d.x(), d.y()); }, null);
        // Panel açıkken: sekmeler, sayfa çevirme, yakınlaştırma, arka plan, kaydırma.
        panel.run();
        for (String t : new String[]{"İçindekiler", "Yer imleri"}) { s.kareSifirla(); boolean v = s.dokunAd(t, 1500); bekle(700); s.dok("panel-" + t); s.denetle("alt", "panel-sekme-" + t, v && s.ayakta(t), "uiEn", s.kareOku().uiEn); }
        panel.run();
        // Panel açıkken sayfaya ilk dokunuş yalnız paneli kapatır: çizgi, çevirme, yakınlık değişmez; sonraki dokunuş işini yapar.
        Defter bos = dosya("Kucuk1", 2500);
        yaz(1, w * .6f, h * .5f); bekle(900);
        boolean kapandi = !panelAcik();
        Defter ilk = dosya("Kucuk1", 3000);
        s.denetle("alt", "panel-acikken-ilk-dokunus-yalniz-kapatir", kapandi && ilk.oge() == bos.oge(), "panelKapandi", kapandi, "eklenen", ilk.oge() - bos.oge());
        yaz(1, w * .6f, h * .5f);
        Defter iki = dosya("Kucuk1", 3000);
        s.denetle("alt", "panel-kapaninca-yazar", iki.oge() == bos.oge() + 1, "eklenen", iki.oge() - bos.oge());
        panel.run();
        ileri(); bekle(1200);
        s.denetle("alt", "panel-acikken-cevirme-yalniz-kapatir", !panelAcik() && s.ayakta("panel"));
        panel.run();
        yakin(); bekle(900); s.resim("panel-yakin"); boolean yk = !panelAcik(); sigdir();
        s.denetle("alt", "panel-acikken-yakinlastirma-yalniz-kapatir", yk && s.ayakta("panel"));
        panel.run();
        s.tus(KeyEvent.KEYCODE_HOME); bekle(900); s.baslat(false); bekle(1200);
        s.denetle("alt", "panel-acikken-arka-plan", panelAcik() && defterde());
        s.kaydir(w * .12f, h * .8f, w * .12f, h * .3f, 260); bekle(700); s.resim("panel-kaydi");
        s.denetle("alt", "panel-kaydirma", s.ayakta("panel") && defterde());
        // Panel kapalıyken arama açılıp kapatılınca ekran eski hâline dönmeli.
        defterTaban();
        s.cubukta("Ara"); s.dokunAd("Ara", 1500); bekle(1200); s.dokunAd("Aramayı kapat", 1500); bekle(1200);
        s.denetle("alt", "arama-kapaninca-panel-kapali", !panelAcik());
        // Panel açıkken açılan arama kapanınca panele döner: kapanma ölçüsü böyle alınır.
        alt("Defterde ara", () -> { paneliAc(); s.cubukta("Ara"); bekle(500); }, () -> s.dokunAd("Ara", 1500), () -> s.dokunAd("Aramayı kapat", 1500));
        for (String a : new String[]{"Kâğıt", "Kenar boşluğu", "Sayfa görünümü"}) { alt("Defter ayarları › " + a, () -> menuUstu("Defter ayarları"), () -> s.dokunAd(a, 1500), this::geriDugmesi); geriTusuNereye("Defter ayarları", a, "Salt okunur"); }
        for (String a : new String[]{"Favoriler", "Benimkiler"}) { alt("Stickerlar › " + a, () -> menuUstu("Stickerlar"), () -> s.dokunAd(a, 1500), this::geriDugmesi); geriTusuNereye("Stickerlar", a, "Fotoğraftan sticker"); }
        // Boş kâğıtta uzun basma menüsü yalnız panoda bir şey varken çıkar: önce bir çizgi seçilip kopyalanır.
        defterTaban();
        yaz(2, w * .56f, h * .5f);
        new Araclar(s).sec("Kement");
        s.kalem(new float[][]{{w * .53f, h * .46f}, {w * .9f, h * .46f}, {w * .9f, h * .56f}, {w * .53f, h * .56f}, {w * .53f, h * .46f}}, 600);
        bekle(800);
        s.denetle("alt", "secim-kopyala", s.dokunAd("Kopyala", 1500));
        bekle(600);
        alt("Sayfada uzun basma", () -> { defterTaban(); new Araclar(s).sec("Kaydır"); }, () -> s.uzunBas(w * .72f, h * .6f), null);
        for (String a : new String[]{"Resim", "Fotoğraf çek", "Dosyadan ses"}) dis(a, () -> menuUstu("Ekle"), () -> s.dokunAd(a, 1500));
        for (String a : new String[]{"Fotoğraftan sticker", "Sticker sayfası"}) dis(a, () -> menuUstu("Stickerlar"), () -> s.dokunAd(a, 1500));
        ses();
    }

    private void ses() {
        s.sh("pm grant " + Surucu.PKT + " android.permission.RECORD_AUDIO");
        s.sh("pm grant " + Surucu.PKT + " android.permission.POST_NOTIFICATIONS");
        defterTaban();
        Defter o = dosya("Kucuk1", 1700);
        s.dokunAd("Ekle", 1500); bekle(700);
        boolean v = s.dokunAd("Ses kaydet", 1500);
        bekle(1500);
        s.dok("ses-kaydediliyor");
        yaz(3, w * .56f, h * .5f);
        bekle(1500);
        Surucu.Dugum c = s.bekle("Kaydediliyor", 1500);
        if (c != null) { s.dokun(c.x(), c.y()); bekle(700); }
        s.dok("ses-menusu");
        boolean d = s.dokunAd("Durdur ve yerleştir", 1500);
        bekle(2500);
        s.dok("ses-bitti");
        Defter y = dosya("Kucuk1", 3000);
        s.denetle("alt", "ses-kaydi", v && d && y.hata == null && y.oge() - o.oge() == 4 && s.ayakta("ses"), "eklenen", y.oge() - o.oge(), "ne", String.join(";", y.yeniler(o)));
    }

    private void kitaplikTaban() {
        for (int i = 0; i < 5 && !(kitaplikta() && !s.var("Birden çok seç") && !s.var("Vazgeç") && !s.var("Sırala") && !s.var("Ayarlar")); i++) { s.geri(); bekle(600); if (s.surec().isEmpty() || !bizde()) { s.baslat(false); bekle(900); } }
        if (!kitaplikta()) kitapligaDon();
    }

    private void uzun(String ad) { Surucu.Dugum d = kapak(ad); if (d != null) s.uzunBas(d.x(), d.y() - 150); bekle(700); }

    /** Menü kapandıktan ne kadar sonra basılırsa basılsın uzun basma tutmalı: kaç kez tutmadığı sayılır. */
    private void uzunBasmaSayimi() {
        int[] ara = {0, 150, 400, 900};
        int[] kacan = new int[ara.length];
        for (int i = 0; i < 40; i++) {
            kitaplikTaban();
            Surucu.Dugum d = kapak("Kucuk1");
            if (d == null) continue;
            s.uzunBas(d.x(), d.y() - 150);
            boolean ilk = bek(() -> s.var("Paylaş"), 2500);
            s.geri();
            bek(this::kitaplikta, 1500);
            bekle(ara[i % 4]);
            s.uzunBas(d.x(), d.y() - 150);
            boolean son = ilk && bek(() -> s.var("Paylaş"), 2500);
            if (!son) { kacan[i % 4]++; if (kacan[i % 4] == 1) s.resim("uzun-basma-kacan-" + ara[i % 4] + (ilk ? "-ikinci" : "-ilk")); }
            s.geri(); bekle(700);
        }
        int top = 0; for (int k : kacan) top += k;
        s.denetle("alt", "uzun-basma-40-kez", top == 0, "kacan", top, "beklemeMs", java.util.Arrays.toString(ara), "dagilim", java.util.Arrays.toString(kacan));
    }

    void kitaplikici() {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2");
        // Arama.
        kitaplikTaban();
        boolean v = s.dokunAd("Defter adı ara", 1500);
        bekle(900);
        s.dok("arama-acik");
        Surucu.Dugum yz = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 2500);
        if (yz != null) s.yaziGir(yz, "Kucuk1");
        bekle(1200);
        s.dok("arama-sonuc");
        s.denetle("alt", "kitaplikta-arama", v && yz != null && s.var("Kucuk1") && !s.var("Kucuk0") && !s.var("Kucuk2"));
        for (int i = 0; i < 3 && !(s.var("Kucuk0") && s.var("Kucuk2")); i++) { s.geri(); bekle(700); }
        s.denetle("alt", "arama-kapaninca-hepsi", s.var("Kucuk0") && s.var("Kucuk1") && s.var("Kucuk2") && kitaplikta());
        Runnable bas = () -> { kitaplikTaban(); uzun("Kucuk1"); };
        for (String a : new String[]{"Diğer", "Yeniden adlandır", "Klasöre taşı", "Renk ver"}) {
            // Bu satırlar basılı tutma menüsünü kapatıp yerine kendi penceresini açar; taban kitaplığın kendisidir.
            boolean sayfa = a.equals("Diğer") || a.equals("Renk ver");
            int[] ust = {0, 0};
            alt("Kitap › " + a, this::kitaplikTaban, () -> { uzun("Kucuk1"); s.dokunAd(a, 1500); }, () -> {
                // Alt sayfada ilk Geri menünün kendisine döner, ikincisi menüyü kapatır; adlandırmada ilki klavyeyi indirir.
                boolean kl = klavye();
                s.geri();
                if (sayfa) { ust[0]++; if (bek(() -> s.var("Birden çok seç"), 3000)) ust[1]++; bekle(250); s.geri(); }
                else if (kl) { bek(() -> !klavye(), 2500); if (!tabandaKaldi(700)) s.geri(); }
            });
            if (sayfa) s.denetle("alt", "Kitap › " + a + "-geri-bir-ust-sayfa", ust[0] > 0 && ust[1] >= 5, "geri", ust[0], "ustSayfa", ust[1]);
        }
        // Paylaş önce biçimi sorar: ".efnotes dosyası" ya da "PDF".
        alt("Kitap › Paylaş biçimi", this::kitaplikTaban, () -> { uzun("Kucuk1"); s.dokunAd("Paylaş", 1500); }, () -> s.dokunAd("Vazgeç", 1500));
        uzunBasmaSayimi();
        for (String b : new String[]{".efnotes dosyası", "PDF"}) dis("Paylaş " + b, () -> { bas.run(); s.dokunAd("Paylaş", 1500); bekle(800); }, () -> s.dokunAd(b, 1500));
        dis("PDF olarak kaydet", bas, () -> s.dokunAd("PDF olarak kaydet", 1500));
        // Birden çok seçme.
        bas.run();
        v = s.dokunAd("Birden çok seç", 1500);
        bekle(900);
        s.dok("cok-secim");
        Surucu.Dugum d = s.bul("Kucuk2");
        if (d != null) { s.dokun(d.x(), d.y() - 150); bekle(700); }
        s.dok("cok-secim-iki");
        boolean defterAcilmadi = !defterde();
        s.geri(); bekle(900);
        s.denetle("alt", "birden-cok-secme", v && defterAcilmadi && kitaplikta() && s.var("Kucuk2") && s.ayakta("secim"));
        alt("Sıralama listesi", () -> { kitaplikTaban(); s.dokunAd("Görünüm seçenekleri", 1500); bekle(800); }, () -> s.dokunAd("Değiştirilme", 1500), null);
        Runnable yd = () -> { kitaplikTaban(); s.dokunAd("Yeni", 1500); bekle(500); s.dokunAd("Yeni defter", 1500); bekle(1500); };
        alt("Yeni defter › Özelleştir", yd, () -> s.dokunAd("Özelleştir", 1500), null);
        alt("Yeni defter › Sayfa boyutu", yd, () -> { Surucu.Dugum b = s.bul("Sayfa boyutu"); if (b != null) s.dokun(w * .82f, b.y()); }, null);
        alt("Yeni defter › Şablon süzgeci", yd, () -> s.dokunAd("Tümü", 1500), null);
        kitaplikTaban();
    }

    /** On ayar sayfasının her biri: açılma, kapanma, hızlı aç kapa. */
    void ayarSayfalari() {
        hazirla("Kucuk0");
        Ayarlar ay = new Ayarlar(s);
        for (String p : Ayarlar.SAYFA) alt("Ayarlar › " + p, () -> { if (!s.var("Görünüm ve araçlar")) { kitaplikTaban(); ay.ayarlaraGit(); } }, () -> ay.sayfayaDokun(p), null);
    }
}
