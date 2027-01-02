package com.efnotes.tamtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Geçişler: kareleri ölçülür, kapanırken dokunuş ve kalem yutuyor mu bakılır, on kat yavaşlatılıp ortası resimlenir, kapatılınca uygulamanın aynı çalıştığı görülür. */
final class Gecis extends Ortak {
    private final Kitaplik kit;
    private final Araclar arac;
    private final Vitrin v;

    Gecis(Surucu s) { super(s); kit = new Kitaplik(s); arac = new Araclar(s); v = new Vitrin(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle("gecis", ad, tamam, k); }

    private void bolum(String hangi, String ad, Runnable r) {
        if (!hangi.equals("hepsi") && !(" " + hangi.replace(',', ' ') + " ").contains(" " + ad + " ")) return;
        try { r.run(); } catch (RuntimeException e) { de(ad + "-surucu-hatasi", false, "iz", android.util.Log.getStackTraceString(e)); }
        hiz("1");
        de(ad + "-ayakta", s.ayakta(ad));
    }

    void kos(String b) {
        v.kur();
        bolum(b, "olcum", this::olcum);
        if (!b.equals("hepsi")) bolum(b, "raf", this::raf);
        bolum(b, "yutma", this::yutma);
        bolum(b, "yavas", this::yavas);
        bolum(b, "kapali", this::kapali);
    }

    private void hiz(String x) { s.sh("settings put global animator_duration_scale " + x); bekle(400); }

    /** [ad]ın ekrandaki yeri; yer sonra dökümsüz, peş peşe basılabilsin diye bir kez okunur. */
    private float[] yer(String ad) { Surucu.Dugum d = s.bekle(ad, 4000); if (d == null) { s.not("bulunamadi", ad); return new float[]{-1, -1}; } return new float[]{d.x(), d.y()}; }

    private float[] son(String ad) { s.bekle(ad, 4000); Surucu.Dugum d = s.sonuncu(ad); if (d == null) { s.not("bulunamadi", ad); return new float[]{-1, -1}; } return new float[]{d.x(), d.y()}; }

    private void bas(float[] p) { if (p[0] >= 0) s.dokun(p[0], p[1]); }

    private interface Is { void yap(); }

    /** [ac] ile [kapa] [n] kez; ikisinin de kareleri ayrı yazılır. */
    private void say(String ad, int n, Is ac, Is kapa) {
        // İlk açılış derleme ve ilk kurulumdur: ayrıca yazılır, ötekilere karışmaz.
        for (int ilk = 1; ilk >= 0; ilk--) {
            int k = ilk == 1 ? 1 : n;
            Surucu.Kare a = null, b = null;
            List<Double> ae = new ArrayList<>(), be = new ArrayList<>(); int ak = 0, bk = 0, a33 = 0, b33 = 0; StringBuilder uz = new StringBuilder();
            for (int i = 0; i < k; i++) {
                s.kareSifirla(); long t = simdi(); ac.yap(); bekle(1000); a = s.kareOku();
                ae.add(a.uiEn); ak += a.kare; a33 += a.yavas33; uz.append('a').append(a.uzunlar(t)).append(' ');
                s.kareSifirla(); t = simdi(); kapa.yap(); bekle(800); b = s.kareOku();
                be.add(b.uiEn); bk += b.kare; b33 += b.yavas33; uz.append('k').append(b.uzunlar(t)).append(' ');
            }
            s.yaz(Surucu.j("tur", "gecis", "ne", ad + (ilk == 1 ? "-ilk" : ""), "n", k, "acKare", ak / (double) k, "acEn", seri(ae), "ac33", a33, "kapaKare", bk / (double) k, "kapaEn", seri(be), "kapa33", b33, "uiP95", a.uiP95, "uzunlar", uz.toString()));
        }
    }

    private void olcum() {
        kitapligaDon(); s.durul(3000);
        float[] arti = yer("Yeni"), uc = yer("Görünüm Seçenekleri"), sol = yer("Sol Menüyü Aç"), fav = yer("Favoriler"), kla = yer("Klasörler"), kut = yer("Kütüphane"), bos = {w * .5f, h * .97f};
        say("yeni-menusu", 6, () -> bas(arti), () -> s.dokun(w * .2f, h * .9f));
        say("gorunum-menusu", 6, () -> bas(uc), () -> s.dokun(w * .2f, h * .9f));
        say("sol-menu", 6, () -> bas(sol), () -> s.dokun(w * .9f, h * .9f));
        say("sekme", 6, () -> bas(fav), () -> bas(kut));
        say("sekme-uzak", 4, () -> bas(kla), () -> bas(kut));
        Surucu.Dugum d = kapak("Botanik");
        if (d != null) { float x = d.x(), y = d.y() - (d.r.height() < 120 ? 150 : 0); say("basili-tut", 5, () -> s.uzunBas(x, y), () -> s.dokun(w * .95f, h * .97f)); }
        kitapligaDon();
        bas(sol); bekle(900); float[] ay = son("Ayarlar"); kitapligaDon();
        say("ayarlar", 5, () -> { bas(sol); bekle(700); s.kareSifirla(); bas(ay); }, () -> s.geri());
        bas(sol); bekle(900); bas(ay); bekle(1500);
        float[] gor = yer("Görünüm"), kal = yer("Kalem"), cub = yer("Araç Çubuğu"), def = yer("Defterler");
        say("ayar-sayfasi", 6, () -> bas(kal), () -> bas(def));
        bas(cub); bekle(1200);
        Surucu.Dugum alt = s.bul(x -> x.r.centerX() > w * .42f && Surucu.uyar(x, "Defter Araç Çubuğu"));
        if (alt != null) { float[] a = {alt.x(), alt.y()}; say("alt-sayfa", 5, () -> bas(a), () -> s.geri()); }
        kitapligaDon();
        say("yeni-defter", 4, () -> { bas(arti); bekle(700); Surucu.Dugum m = s.sonuncu("Defter…"); s.kareSifirla(); if (m != null) s.dokun(m.x(), m.y()); bekle(1200); }, () -> { s.geri(); bekle(300); });
        kitapligaDon();
        if (ac("Botanik") < 0) { de("defter-acilir", false); return; }
        bekle(1500); ileri(); bekle(1800);
        arac.sec("Kalem"); bekle(700);
        Surucu.Dugum k = s.cubukta("Kalem");
        if (k != null) { float[] q = {k.x(), k.y()}; say("kalem-rengi", 6, () -> bas(q), () -> s.geri()); }
        float[] syf = yer("Sayfalar");
        say("sayfalar-paneli", 5, () -> bas(syf), () -> bas(syf));
        say("not-penceresi-ayar", 4, () -> { Surucu.Dugum m = s.cubukta("Defter ayarları"); s.kareSifirla(); if (m != null) s.dokun(m.x(), m.y()); }, () -> s.geri());
        kitapligaDon();
    }

    /** Kütüphane parmakla kayarken kare başına iş: kapaklar ve gölgeleri hep yeniden çizilir. */
    private void raf() {
        kitapligaDon(); s.durul(3000); v.cek("raf-duz");
        List<Double> ui = new ArrayList<>(), p95 = new ArrayList<>(), tum = new ArrayList<>(), en = new ArrayList<>();
        int kare = 0, a33 = 0;
        for (int i = -2; i < 16; i++) {
            s.kareSifirla();
            s.kaydir(w / 2f, h * .8f, w / 2f, h * .35f, 260); bekle(450);
            if (i == 0) v.cek("raf-duz-alt");
            s.kaydir(w / 2f, h * .35f, w / 2f, h * .8f, 260); bekle(450);
            Surucu.Kare k = s.kareOku();
            if (i < 0 || i == 0) continue;
            kare += k.kare; a33 += k.yavas33; ui.add(k.uiOrt); p95.add(k.uiP95); tum.add(k.tumOrt); en.add(k.uiEn);
        }
        s.yaz(Surucu.j("tur", "raf-hizi", "kare", kare, "ui33", a33, "uiOrt", seri(ui), "uiP95", seri(p95), "uiEn", seri(en), "tumOrt", seri(tum)));
        de("raf-kayar", kare > 60, "kare", kare);
    }

    private int oge(String ad) { bekle(2600); Defter d = Defter.oku(s, ad); return d.hata == null ? d.oge() : -1; }

    /** Kütüphanenin üstünde açık kalan menüyü, sol menüyü ya da pencereyi kapatır: kütüphane arkalarında göründüğünden [kitapligaDon] onları açık bırakır. */
    private void ustunuKapat() {
        for (int i = 0; i < 5; i++) {
            kitapligaDon();
            if (!s.var("PDF İçe Aktar…") && !s.var("Son Açılanlar") && !s.var("Kapat")) return;
            s.geri(); bekle(900); s.durul(2500);
        }
    }

    private void yutma() {
        kitapligaDon(); s.durul(3000);
        float[] arti = yer("Yeni"), sol = yer("Sol Menüyü Aç"), fav = yer("Favoriler"), kla = yer("Klasörler"), kut = yer("Kütüphane");
        // Boşluğa basınca menü kapanır; hemen ardından, menü daha giderken basılan sekme açılmalı.
        for (int ara : new int[]{30, 90, 160}) {
            int tuttu = 0, n = 8;
            for (int i = 0; i < n; i++) {
                bas(arti); bekle(900);
                s.dokun(w * .2f, h * .92f); bekle(ara);
                bas(fav); bekle(700);
                if (s.bul(x -> x.secili && Surucu.uyar(x, "Favoriler")) != null || !s.var("Efnotes")) tuttu++;
                bas(kut); bekle(700);
            }
            de("menu-kapanirken-sekme-" + ara, tuttu == n, "tutan", tuttu, "n", n);
            tuttu = 0;
            for (int i = 0; i < n; i++) {
                bas(sol); bekle(900);
                s.dokun(w * .9f, h * .92f); bekle(ara);
                bas(arti); bekle(900);
                if (s.var("PDF İçe Aktar…")) { tuttu++; s.geri(); }
                bekle(600);
            }
            de("sol-menu-kapanirken-arti-" + ara, tuttu == n, "tutan", tuttu, "n", n);
        }
        kitapligaDon();
        // ✕ ile "+" arası büyüdükçe: yavaş ekranda pencerenin gidişi geç işlenir, kaç ms sonra tuttuğu görülsün.
        // Her adım ekranda görülerek geçilir; yalnız bu ara süreyledir.
        for (int ara : new int[]{60, 150, 300, 450}) {
            int tuttu = 0, gec = 0, n = 6, acildi = 0;
            for (int i = 0; i < n; i++) {
                ustunuKapat();
                bas(sol); if (s.bekle("Son Açılanlar", 6000) == null) { s.not("sol-menu-gelmedi", ara); continue; }
                s.durul(2500);
                Surucu.Dugum ay = s.sonuncu("Ayarlar"); if (ay == null) { s.not("ayarlar-satiri-yok", ara); continue; }
                s.dokun(ay.x(), ay.y());
                if (s.bekle("Kapat", 6000) == null) { s.not("ayarlar-gelmedi", ara); continue; }
                s.durul(2500);
                Surucu.Dugum x = s.sonuncu("Kapat"); if (x == null) { s.not("kapat-yok", ara); continue; }
                acildi++;
                s.dokun(x.x(), x.y()); bekle(ara); bas(arti);
                // Çok yavaş bir makinede menü 2,5 sn'den sonra gelir: o dokunuş yutulmamış, geç işlenmiştir; ayrı sayılır.
                if (s.bekle("PDF İçe Aktar…", 2500) != null) tuttu++; else if (s.bekle("PDF İçe Aktar…", 7000) != null) gec++;
            }
            if (ara < 300) s.not("ayarlar-kapanirken-arti-" + ara, tuttu + "/" + n + " geç " + gec + " pencere " + acildi);
            else de("ayarlar-kapanirken-arti-" + ara, tuttu + gec == n, "tutan", tuttu, "gec", gec, "n", n, "pencere", acildi);
        }
        ustunuKapat();
        // Açılırken vazgeçme: geri dönen menü ekranda kalmamalı.
        for (int i = 0; i < 20; i++) { bas(arti); bekle(40 + i * 17); s.geri(); bekle(25); }
        bekle(1200);
        de("yarida-vazgecilen-menu-kalmaz", !s.var("PDF İçe Aktar…") && kitaplikta());
        for (int i = 0; i < 12; i++) { bas(sol); bekle(40 + i * 30); s.dokun(w * .9f, h * .92f); bekle(25); }
        bekle(1200);
        de("yarida-vazgecilen-sol-menu-kalmaz", !s.var("Son Açılanlar") && kitaplikta());
        for (int i = 0; i < 24; i++) { bas(i % 3 == 0 ? fav : i % 3 == 1 ? kla : kut); bekle(20 + i * 12); }
        bas(kut); bekle(1200);
        de("hizli-sekme-sonunda-kutuphane", s.var("Efnotes") && kitaplikta()); s.dok("hizli-sekme");
        // Defter: renk penceresi açıkken ve kapanırken kalem sayfaya değer değmez yazmalı.
        kitapligaDon();
        if (ac("Kitaplar") < 0) { de("defter-acilir", false); return; }
        bekle(1500); ileri(); bekle(1800); arac.sec("Kalem"); bekle(700);
        Surucu.Dugum k = s.cubukta("Kalem"); float[] q = {k.x(), k.y()};
        int once = oge("Kitaplar"), cizgi = 0;
        for (int i = 0; i < 6; i++) { bas(q); bekle(700); yaz(2, w * .15f, h * (.4f + i * .04f)); cizgi += 2; bekle(500); }
        int s1 = oge("Kitaplar");
        de("renk-penceresi-acikken-yazar", s1 == once + cizgi, "once", once, "sonra", s1, "beklenen", once + cizgi); s.resim("renk-acikken-yazi");
        once = s1; cizgi = 0;
        for (int i = 0; i < 6; i++) { bas(q); bekle(60 + i * 40); yaz(2, w * .55f, h * (.4f + i * .04f)); cizgi += 2; bekle(700); }
        s1 = oge("Kitaplar");
        de("renk-penceresi-gelirken-yazar", s1 == once + cizgi, "once", once, "sonra", s1, "beklenen", once + cizgi); s.resim("renk-gelirken-yazi");
        // Panel dokunuşla kapanır, o dokunuş iz bırakmaz; panel giderken başlayan çizgi tam yazılır.
        once = s1; cizgi = 0; float[] syf = yer("Sayfalar");
        for (int i = 0; i < 5; i++) { bas(syf); bekle(1100); s.dokun(w * .8f, h * .72f); bekle(50); yaz(2, w * .2f, h * (.4f + i * .04f) + 20); cizgi += 2; bekle(600); }
        s1 = oge("Kitaplar");
        de("panel-giderken-yazar", s1 == once + cizgi && !panelAcik(), "once", once, "sonra", s1, "beklenen", once + cizgi); s.resim("panel-giderken-yazi");
        kitapligaDon();
    }

    /** Hareketin ortası: on kat yavaşken birkaç an. Gölge, saydamlık, sıra burada görünür. */
    private void orta(String ad, Is ac, int ms) {
        ac.yap();
        for (int i = 0; i < 3; i++) { bekle(ms); v.cek(ad + "-" + i); }
    }

    private void yavas() {
        kitapligaDon(); s.durul(3000);
        float[] arti = yer("Yeni"), sol = yer("Sol Menüyü Aç"), fav = yer("Favoriler"), kut = yer("Kütüphane");
        bas(sol); bekle(900); float[] ay = son("Ayarlar"); kitapligaDon();
        hiz("10");
        orta("yavas-menu-ac", () -> bas(arti), 250); bekle(3500);
        orta("yavas-menu-kapa", () -> s.dokun(w * .2f, h * .92f), 120); bekle(2500);
        orta("yavas-sekme", () -> bas(fav), 250); bekle(4000);
        bas(kut); bekle(4500);
        orta("yavas-sol-ac", () -> bas(sol), 200); bekle(4500);
        orta("yavas-sol-kapa", () -> s.dokun(w * .9f, h * .92f), 120); bekle(3000);
        bas(sol); bekle(4500); orta("yavas-ayar-ac", () -> bas(ay), 300); bekle(5000);
        float[] kal = yer("Kalem"), cub = yer("Araç Çubuğu");
        orta("yavas-ayar-sayfa", () -> bas(kal), 250); bekle(3500);
        bas(cub); bekle(4000);
        Surucu.Dugum alt = s.bul(x -> x.r.centerX() > w * .42f && Surucu.uyar(x, "Defter Araç Çubuğu"));
        if (alt != null) { orta("yavas-alt-sayfa", () -> s.dokun(alt.x(), alt.y()), 300); bekle(4500); orta("yavas-alt-geri", () -> s.geri(), 250); bekle(4000); }
        orta("yavas-ayar-kapa", () -> s.geri(), 150); bekle(3000);
        kitapligaDon();
        Surucu.Dugum d = kapak("Botanik");
        if (d != null) { float x = d.x(), y = d.y() - (d.r.height() < 120 ? 150 : 0); orta("yavas-tut", () -> s.uzunBas(x, y), 200); bekle(4000); orta("yavas-tut-kapa", () -> s.dokun(w * .95f, h * .97f), 120); bekle(3000); }
        hiz("1"); kitapligaDon();
        if (ac("Botanik") < 0) return;
        bekle(1500); ileri(); bekle(1800); arac.sec("Kalem"); bekle(700);
        Surucu.Dugum k = s.cubukta("Kalem"); float[] q = {k.x(), k.y()}, syf = yer("Sayfalar");
        hiz("10");
        orta("yavas-renk-ac", () -> bas(q), 200); bekle(3000); orta("yavas-renk-kapa", () -> s.geri(), 100); bekle(2500);
        orta("yavas-panel-ac", () -> bas(syf), 250); bekle(4500); orta("yavas-panel-kapa", () -> bas(syf), 150); bekle(3000);
        hiz("1"); kitapligaDon();
    }

    /** Tabletin hareketleri kapalıyken her şey yine açılıp kapanmalı. */
    private void kapali() {
        hiz("0"); s.baslat(true); kitaplikBekle(15000); s.durul(3000);
        Set<String> yok = new TreeSet<>();
        float[] arti = yer("Yeni"), sol = yer("Sol Menüyü Aç"), fav = yer("Favoriler"), kut = yer("Kütüphane");
        for (int i = 0; i < 4; i++) {
            bas(arti); bekle(900); if (!s.var("PDF İçe Aktar…")) yok.add("menü açılmadı"); s.dokun(w * .2f, h * .92f); bekle(700); if (s.var("PDF İçe Aktar…")) yok.add("menü kapanmadı");
            bas(sol); bekle(900); if (!s.var("Son Açılanlar")) yok.add("sol menü açılmadı"); bas(son("Ayarlar")); bekle(1500); if (!s.var("Dokunma ve Tuşlar")) yok.add("ayarlar açılmadı"); s.geri(); bekle(900); if (s.var("Dokunma ve Tuşlar")) yok.add("ayarlar kapanmadı");
            bas(fav); bekle(700); if (s.var("Efnotes")) yok.add("sekme geçmedi"); bas(kut); bekle(700); if (!s.var("Efnotes")) yok.add("sekme dönmedi");
        }
        s.resim("hareketsiz");
        de("hareketler-kapaliyken-calisir", yok.isEmpty(), "olmayan", String.join(", ", yok));
        hiz("1");
    }
}
