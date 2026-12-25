package com.efnotes.tamtest;

/** Düzeltilen ve öteki işlerin ölçmediği davranışlar: basılan kitaptan Geri, boşalmadan kapanan menü, ekran okuyucu adları. */
final class Duzeltme extends Ortak {
    Duzeltme(Surucu s) { super(s); }

    void kos() {
        hazirla("Kucuk0", "Kucuk1", "Kucuk2");
        geriHemen();
        adlar();
        menuKapanis();
    }

    private boolean onde() { for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) return l.contains(Surucu.PKT); return false; }

    /** Kitaba basıp hemen Geri'ye basan kullanıcı uygulamadan çıkmamalı; rafta ya da defterde kalmalı. */
    private void geriHemen() {
        int cikti = 0, deneme = 0;
        for (int ms : new int[]{0, 40, 90, 150, 250, 400, 700}) for (int i = 0; i < 3; i++) {
            kitapligaDon(); bekle(900);
            Surucu.Dugum d = kapak("Kucuk" + i);
            if (d == null) continue;
            s.dokun(d.x(), d.y() - 150);
            bekle(ms);
            s.geri();
            bekle(1800);
            boolean on = onde();
            // Pencere yavaş makinede geç kapanır ya da defter geç gelir.
            for (long son = simdi() + 10000; on && !kitaplikta() && !defterde() && simdi() < son; ) { bekle(300); on = onde(); }
            String yer = !on ? "uygulama-disi" : kitaplikta() ? "raf" : defterde() ? "defter" : "belirsiz";
            deneme++;
            if (!on || yer.equals("belirsiz")) { cikti++; s.resim("geri-hemen-" + ms + "-" + i); }
            s.yaz(Surucu.j("tur", "geri-hemen", "ms", ms, "yer", yer));
            if (!on) { s.baslat(false); bekle(1500); }
            acik = null;
        }
        s.denetle("duzeltme", "basilan-kitaptan-geri", cikti == 0 && deneme > 15, "deneme", deneme, "cikti", cikti);
        // Sonra her kitap yine açılıyor mu?
        kitapligaDon(); bekle(900);
        for (int i = 0; i < 3; i++) { boolean v = ac("Kucuk" + i) >= 0; bekle(900); s.denetle("duzeltme", "geri-sonrasi-acilir-" + i, v && defterde()); kapat(); bekle(1200); }
    }

    private void adlar() {
        ac("Kucuk1"); bekle(1500);
        Araclar a = new Araclar(s);
        a.sec("Kalem");
        s.dok("adlar-defter");
        Surucu.Dugum d = s.cubukta("Kalem");
        s.dokun(d.x(), d.y()); bekle(900);
        s.dok("adlar-kalem-menusu");
        s.denetle("duzeltme", "kalem-renkleri-adli", s.var("Mavi") && s.var("Yeşil"));
        s.geri(); bekle(600);
        Surucu.Dugum da = s.cubukta("Defter ayarları"); if (da != null) s.dokun(da.x(), da.y()); bekle(900);
        s.dok("adlar-ayarlar");
        Surucu.Dugum yz = s.bul("Salt okunur");
        Surucu.Dugum o = yz == null ? null : s.bul(q -> q.isaretlenir && q.tik && q.r.contains(yz.r.centerX(), yz.r.centerY()));
        s.denetle("duzeltme", "anahtar-satirla-tek", o != null, "ne", String.valueOf(o));
        s.geri(); bekle(600);
        kapat(); bekle(900);
        yeni("Yeni defter"); bekle(1800);
        s.dok("adlar-yeni-defter");
        kitapligaDon();
    }

    /** Menüler sekiz kat yavaş kapanırken çekilen resimlerde içleri dolu mu. */
    private void menuKapanis() {
        ac("Kucuk1"); bekle(1500);
        s.sh("settings put global animator_duration_scale 8"); bekle(500);
        for (String m : new String[]{"Defter ayarları", "Stickerlar", "Ekle"}) {
            Surucu.Dugum q = s.cubukta(m); if (q == null) { s.not("bulunamadi", m); continue; } s.dokun(q.x(), q.y()); bekle(3500);
            s.resim("kapanis-" + m + "-acik");
            s.dokun(w * .2f, h * .9f);
            for (int i = 0; i < 6; i++) { s.resim("kapanis-" + m + "-" + i); bekle(60); }
            bekle(3000);
            for (int i = 0; i < 2 && s.menuAcik(); i++) { s.geri(); bekle(2500); }
        }
        s.sh("settings put global animator_duration_scale 1"); bekle(500);
        s.denetle("duzeltme", "menu-kapanis-ayakta", s.ayakta("menu-kapanis") && defterde());
        kapat();
    }
}
