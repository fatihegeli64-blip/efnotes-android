package com.efnotes.tamtest;

/** Karışık testte görülen iki davranışın tek tek ölçülmesi: son yaprakta eklenen sayfa ve geri alınan silmenin katman sırası. */
final class Kanit extends Ortak {
    Kanit(Surucu s) { super(s); }

    void kos() {
        hazirla("Kucuk0", "Kucuk1");
        katman();
        sayfa();
    }

    /** Üç çizgi, en alttaki silinip geri alınır: ögeler aynı kalmalı, sıraları da. */
    private void katman() {
        Araclar a = new Araclar(s);
        ac("Kucuk1"); bekle(1500);
        for (int t = 0; t < 3; t++) {
            a.sec("Kalem");
            float y = h * (.5f + t * .05f);
            for (int i = 0; i < 3; i++) { s.kalem(new float[][]{{w * .58f, y + i * 30}, {w * .7f, y + 6 + i * 30}, {w * .82f, y + i * 30}}, 200); bekle(150); }
            Defter o = dosya("Kucuk1", 3000);
            a.sec("Silgi");
            s.kalem(new float[][]{{w * .64f, y - 14}, {w * .64f, y + 8}}, 900);
            Defter d = dosya("Kucuk1", 3000);
            s.dokunAd("Geri al", 1200);
            Defter g = dosya("Kucuk1", 3000);
            s.denetle("kanit", "silgi-geri-al-ogeler-" + t, o.oge() > d.oge() && g.ayniOgeler(o), "silinen", o.oge() - d.oge());
            s.denetle("kanit", "silgi-geri-al-katman-sirasi-" + t, g.farkliSayfa(o) == 0);
        }
        kapat(); bekle(900);
    }

    /** Son yaprakta ne kadar çekiş sayfa ekler, art arda hızlı çekişte kaç sayfa birikir. */
    private void sayfa() {
        ac("Kucuk0"); bekle(1500);
        int ilk = dosya("Kucuk0", 1500).sayfalar.size(), n = ilk;
        for (int i = 0; i < 24 && n == ilk; i++) { ileri(); bekle(900); if (i > 6) n = dosya("Kucuk0", 2600).sayfalar.size(); }
        s.resim("sayfa-eklendi");
        s.denetle("kanit", "son-yaprakta-cekis-sayfa-ekler", n == ilk + 1, "once", ilk, "sonra", n);
        s.dokunAd("Geri al", 1200);
        n = dosya("Kucuk0", 3200).sayfalar.size();
        s.denetle("kanit", "eklenen-sayfa-geri-alinir", n == ilk, "sayfa", n);
        for (int ms : new int[]{160, 600}) for (float pay : new float[]{.1f, .2f, .3f, .4f, .5f, .6f}) {
            int once = dosya("Kucuk0", 1500).sayfalar.size();
            s.kaydir(w * .85f, h * .55f, w * (.85f - pay), h * .55f, ms);
            int son = dosya("Kucuk0", 3200).sayfalar.size();
            s.yaz(Surucu.j("tur", "cekis", "pay", Math.round(pay * 100), "ms", ms, "eklenen", son - once));
            if (son > once) { s.dokunAd("Geri al", 1200); bekle(600); }
        }
        int once = dosya("Kucuk0", 2500).sayfalar.size();
        for (int i = 0; i < 6; i++) { ileri(); bekle(110); }
        int son = dosya("Kucuk0", 3600).sayfalar.size();
        s.yaz(Surucu.j("tur", "cekis-art-arda", "kez", 6, "eklenen", son - once));
        s.resim("art-arda");
        kapat();
    }
}
