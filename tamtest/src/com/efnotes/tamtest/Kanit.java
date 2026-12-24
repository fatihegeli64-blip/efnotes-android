package com.efnotes.tamtest;

/** Karışık testte görülen iki davranışın tek tek ölçülmesi: son yaprakta eklenen sayfa ve geri alınan silmenin katman sırası. */
final class Kanit extends Ortak {
    Kanit(Surucu s) { super(s); }

    void kos() {
        hazirla("Kucuk0", "Kucuk1");
        katman();
        sayfa();
    }

    /**
     * Yazılıp kapatılan defter rafta başa geçer. Geçiş kaç ms sonra oluyor ve o arada gördüğü kapağa basan kullanıcı
     * istediği defteri mi açıyor: hangi defterin açıldığı, içine yazılan tek çizginin hangi dosyaya düştüğünden anlaşılır.
     */
    void raf() {
        String[] k = {"Kucuk0", "Kucuk1", "Kucuk2"};
        hazirla(k);
        for (int i = 0; i < 8; i++) {
            String son = sira(k)[2];
            ac(son); bekle(900);
            new Araclar(s).sec("Kalem");
            yaz(1, w * .3f, h * .5f); bekle(300);
            s.dokunAd("Kütüphane", 1500);
            long t0 = 0, degisti = 0;
            String once = "";
            long bitis = simdi() + 9000;
            while (simdi() < bitis) {
                String y = yerler(k);
                if (y.isEmpty()) { bekle(20); continue; }
                if (t0 == 0) t0 = simdi();
                if (!once.isEmpty() && !y.equals(once)) degisti = simdi() - t0;
                once = y;
                bekle(20);
            }
            s.yaz(Surucu.j("tur", "raf", "i", i, "kitap", son, "sonDegisimMs", degisti, "sira", String.join(",", sira(k))));
        }
        int yanlis = 0, deneme = 0;
        for (int ms : new int[]{0, 300, 600, 1000, 2000}) for (int i = 0; i < 4; i++) {
            String[] o = sira(k);
            ac(o[2]); bekle(900);
            new Araclar(s).sec("Kalem");
            yaz(1, w * .3f, h * .5f); bekle(300);
            s.dokunAd("Kütüphane", 1500);
            if (!kitaplikBekle(8000)) continue;
            bekle(ms);
            // Kullanıcının o an gördüğü en baştaki kitap; görüp basması arasında 250 ms.
            String[] g = sira(k);
            Surucu.Dugum d = s.bul(g[0]);
            if (d == null) continue;
            bekle(250);
            int[] on = {0, 0, 0};
            s.dokun(d.x(), d.y() - 150);
            if (!defterBekle(20000)) continue;
            bekle(1500);
            for (int q = 0; q < 3; q++) on[q] = dosya(k[q], 0).oge();
            new Araclar(s).sec("Kalem");
            yaz(1, w * .3f, h * .6f);
            bekle(3200);
            String acilan = "?";
            for (int q = 0; q < 3; q++) if (dosya(k[q], 0).oge() > on[q]) acilan = k[q];
            deneme++;
            if (!acilan.equals(g[0])) yanlis++;
            s.yaz(Surucu.j("tur", "raf-basis", "beklemeMs", ms, "istenen", g[0], "acilan", acilan));
            acik = acilan;
            kapat(); bekle(2500);
        }
        s.denetle("kanit", "kapatip-hemen-basinca-dogru-kitap", yanlis == 0, "deneme", deneme, "yanlis", yanlis);
    }

    /**
     * Uygulama baştan açılınca raf önce eski sırayla mı görünüyor, kaç ms sonra yeniden diziliyor; o arada basınca hangi kitap
     * açılıyor. Ayrıca kapatmadan önce kaydın inmesi beklenirse defterin başa geçip geçmediği.
     */
    void rafSoguk() {
        String[] k = {"Kucuk0", "Kucuk1", "Kucuk2"};
        hazirla(k);
        for (int ms : new int[]{300, 3500}) {
            int basta = 0;
            for (int i = 0; i < 6; i++) {
                String son = sira(k)[2];
                yazKapat(son, ms); bekle(3000);
                boolean b = sira(k)[0].equals(son);
                if (b) basta++;
                s.yaz(Surucu.j("tur", "raf-sira", "kapatmadanOnceMs", ms, "kitap", son, "basta", b));
            }
            s.denetle("kanit", "yazilan-defter-basa-gecer-" + ms, basta == 6, "basta", basta);
        }
        for (int i = 0; i < 8; i++) {
            String son = sira(k)[2];
            yazKapat(son, i % 2 == 0 ? 300 : 3500); bekle(2500);
            s.sh("am force-stop " + Surucu.PKT); bekle(700);
            s.baslat(false);
            long t0 = 0, degisti = 0; String once = "", ilk = "";
            long bitis = simdi() + 12000;
            while (simdi() < bitis) {
                String y = yerler(k);
                if (y.isEmpty() || y.contains("- ") || y.endsWith("-")) { bekle(15); continue; }
                if (t0 == 0) { t0 = simdi(); ilk = String.join(",", sira(k)); }
                if (!once.isEmpty() && !y.equals(once)) degisti = simdi() - t0;
                once = y;
                bekle(15);
            }
            s.yaz(Surucu.j("tur", "raf-soguk", "i", i, "kitap", son, "ilkSira", ilk, "sonSira", String.join(",", sira(k)), "sonDegisimMs", degisti));
        }
        int yanlis = 0, deneme = 0;
        for (int ms : new int[]{0, 500, 1000, 2000}) for (int i = 0; i < 4; i++) {
            yazKapat(sira(k)[2], 300); bekle(2500);
            s.sh("am force-stop " + Surucu.PKT); bekle(700);
            s.baslat(false);
            if (!kitaplikBekle(15000)) continue;
            long son = simdi() + 8000;
            while (simdi() < son && (yerler(k).contains("- ") || yerler(k).isEmpty())) bekle(20);
            bekle(ms);
            String[] g = sira(k);
            Surucu.Dugum d = s.bul(g[1]);
            if (d == null) continue;
            bekle(250);
            s.dokun(d.x(), d.y() - 150);
            if (!defterBekle(20000)) continue;
            bekle(1500);
            int[] on = new int[3];
            for (int q = 0; q < 3; q++) on[q] = dosya(k[q], 0).oge();
            new Araclar(s).sec("Kalem");
            yaz(1, w * .3f, h * .6f);
            bekle(3200);
            String acilan = "?";
            for (int q = 0; q < 3; q++) if (dosya(k[q], 0).oge() > on[q]) acilan = k[q];
            deneme++;
            if (!acilan.equals(g[1])) yanlis++;
            s.yaz(Surucu.j("tur", "raf-soguk-basis", "beklemeMs", ms, "istenen", g[1], "acilan", acilan));
            acik = acilan;
            kapat(); bekle(2500);
        }
        s.denetle("kanit", "yazilan-cizgi-dosyada", kaybolan == 0, "yazilan", yazilan, "kaybolan", kaybolan);
        s.denetle("kanit", "acilista-hemen-basinca-dogru-kitap", yanlis == 0, "deneme", deneme, "yanlis", yanlis);
    }

    /**
     * Yazıp hemen uygulamadan çıkan, dönüp yazmaya devam eden kullanıcının uygulaması aniden ölürse defter ne halde açılıyor.
     * f0: çıkıştan sonra, f1: dönüp yazdıktan sonra dosyadaki öge; f2: yeniden başlayınca, f3: açıp bir çizgi daha çekince.
     */
    void oturum() {
        String[] k = {"Kucuk0", "Kucuk1", "Kucuk2"};
        hazirla(k);
        for (String tip : new String[]{"hemen-cikis", "bekleyip-cikis", "hemen-ekran-kapatma", "hemen-cikis-sonra-kitaplik"}) for (int i = 0; i < 3; i++) {
            String ad = k[i];
            ac(ad); bekle(1200);
            new Araclar(s).sec("Kalem");
            yaz(2, w * .3f, h * .42f);
            bekle(tip.startsWith("bekleyip") ? 3500 : 100);
            if (tip.contains("ekran")) { s.tus(android.view.KeyEvent.KEYCODE_SLEEP); bekle(4500); s.tus(android.view.KeyEvent.KEYCODE_WAKEUP); s.sh("wm dismiss-keyguard"); }
            else { s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(4500); }
            int f0 = dosya(ad, 0).oge();
            if (!tip.contains("ekran")) s.baslat(false);
            bekle(1500);
            if (!defterde()) { s.not("donuste-defter-yok", tip + i); acik = null; continue; }
            new Araclar(s).sec("Kalem");
            yaz(3, w * .3f, h * .52f); yaz(2, w * .3f, h * .57f); bekle(4500);
            int f1 = dosya(ad, 0).oge();
            if (tip.endsWith("kitaplik")) { kapat(); bekle(3000); }
            String oturum = s.sh("su 0 find /data/user/0/" + Surucu.PKT + "/files -name session.json -exec cat {} +").replace('\n', ' ');
            s.sh("su 0 kill -9 " + s.surec().trim()); bekle(1800);
            acik = null;
            s.baslat(false);
            long t0 = 0, degisti = 0; String once = "", ilk = "";
            long bitis = simdi() + 11000;
            while (simdi() < bitis) {
                String y = yerler(k);
                if (y.isEmpty() || y.contains("- ") || y.endsWith("-")) { bekle(15); continue; }
                if (t0 == 0) { t0 = simdi(); ilk = String.join(",", sira(k)); }
                if (!once.isEmpty() && !y.equals(once)) degisti = simdi() - t0;
                once = y;
                bekle(15);
            }
            s.yaz(Surucu.j("tur", "oldurunce-raf", "tip", tip, "kitap", ad, "ilkSira", ilk, "sonSira", String.join(",", sira(k)), "sonDegisimMs", degisti));
            int f2 = dosya(ad, 0).oge();
            ac(ad); bekle(1800);
            s.resim("oturum-" + tip + "-" + i);
            new Araclar(s).sec("Kalem");
            yaz(1, w * .3f, h * .68f); bekle(4500);
            int f3 = dosya(ad, 0).oge();
            s.denetle("oturum", tip + "-" + i, f1 == f0 + 5 && f2 == f1 && f3 == f1 + 1, "kitap", ad, "cikistan-sonra", f0, "yazdiktan-sonra", f1, "yeniden-baslayinca", f2, "acip-bir-cizgi", f3, "kaybolan", f1 + 1 - f3, "oturum", oturum.length() > 300 ? oturum.substring(0, 300) : oturum);
            kapat(); bekle(2500);
        }
    }

    /**
     * Ani kapanıştan sonra rafta basılan kitap mı açılıyor. Hangi kitabın açıldığı, yazılan tek çizginin hangi dosyaya
     * düştüğünden ve sayfadaki satır sayısından (ekran resmi) anlaşılır; basmadan önce rafın resmi de alınır.
     */
    static final int DENEME = 14;

    void baskaKitap() {
        String[] k = {"Kucuk0", "Kucuk1", "Kucuk2"};
        hazirla(k);
        java.util.Random r = new java.util.Random(29);
        int yanlis = 0, deneme = 0, kayip = 0;
        int[] son = new int[3];
        for (int q = 0; q < 3; q++) son[q] = dosya(k[q], 0).oge();
        for (int i = 0; i < DENEME; i++) {
            String ad = k[r.nextInt(3)];
            boolean hemenCik = r.nextInt(10) < 7, oldur = r.nextInt(10) < 6;
            if (!kitaplikBekle(15000)) { s.not("raf-yok", i); s.baslat(true); acik = null; continue; }
            bekle(1500);
            s.resim("raf-" + i + "-" + ad);
            String sira = String.join(",", sira(k));
            if (ac(ad) < 0) { s.not("acilmadi", ad + i); s.baslat(true); acik = null; continue; }
            bekle(1500);
            s.resim("acilan-" + i + "-" + ad);
            new Araclar(s).sec("Kalem");
            yaz(1, w * .3f, h * .5f); bekle(3800);
            int[] y = new int[3]; String artan = "";
            for (int q = 0; q < 3; q++) { y[q] = dosya(k[q], 0).oge(); if (y[q] != son[q]) artan += k[q] + (y[q] > son[q] ? "+" : "") + (y[q] - son[q]) + " "; }
            boolean dogru = artan.trim().equals(ad + "+1");
            deneme++; if (!dogru) yanlis++;
            for (int q = 0; q < 3; q++) if (y[q] < son[q]) kayip += son[q] - y[q] + (k[q].equals(ad) ? 1 : 0);
            s.yaz(Surucu.j("tur", "baska-kitap", "i", i, "basilan", ad, "dogru", dogru, "dosyada", artan.trim(), "raf", sira, "sonra", (hemenCik ? "yaz-hemen-cik-don-yaz " : "") + (oldur ? "oldur" : "kapat")));
            son = y;
            if (hemenCik) {
                yaz(1, w * .3f, h * .56f); bekle(100);
                s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(3000);
                s.baslat(false); bekle(1200);
                new Araclar(s).sec("Kalem");
                yaz(2, w * .3f, h * .6f); bekle(3800);
                for (int q = 0; q < 3; q++) son[q] = dosya(k[q], 0).oge();
            }
            if (oldur) { s.sh("su 0 kill -9 " + s.surec()); bekle(1500); acik = null; s.baslat(false); }
            else if (kapat() < 0) {
                // Kitaplık gelmedi: ekranda ne var, olduğu gibi kaydedilir.
                s.resim("kitaplik-gelmedi-" + i);
                StringBuilder b = new StringBuilder();
                for (Surucu.Dugum d : s.ekran()) { CharSequence m = d.n.getText() != null ? d.n.getText() : d.n.getContentDescription(); if (m != null && m.length() > 0) b.append(m).append(" | "); }
                s.not("kitaplik-gelmedi", i + " " + b);
                Surucu.Dugum d = s.cubukta("Kütüphane");
                if (d != null) { s.dokun(d.x(), d.y()); bekle(4000); s.resim("ikinci-basis-" + i); s.not("ikinci-basis", i + " kitaplik " + kitaplikta()); }
            }
            bekle(1500);
        }
        s.denetle("baska-kitap", "basilan-acilir", yanlis == 0, "deneme", deneme, "yanlis", yanlis, "kaybolanCizgi", kayip);
    }

    private int yazilan, kaybolan;

    private void yazKapat(String ad, int beklemeMs) {
        int once = dosya(ad, 0).oge();
        ac(ad); bekle(900);
        new Araclar(s).sec("Kalem");
        yaz(1, w * .3f, h * .5f); bekle(beklemeMs);
        kapat();
        // Çizgi kaybolduysa rafın kitabı yerinde bırakması doğrudur; kaybolan çizgi ayrıca sayılır.
        long son = simdi() + 8000;
        int simdiki;
        while ((simdiki = dosya(ad, 0).oge()) <= once && simdi() < son) bekle(150);
        yazilan++;
        if (simdiki <= once) { kaybolan++; s.not("cizgi-dosyada-yok", ad + " " + beklemeMs); }
    }

    private String yerler(String[] k) {
        java.util.List<Surucu.Dugum> l = s.ekran();
        if (!kitaplikMi(l)) return "";
        StringBuilder b = new StringBuilder();
        for (String a : k) { Surucu.Dugum d = Surucu.bul(l, a); b.append(a).append(d == null ? "-" : d.r.left / 60 + "/" + d.r.top / 60).append(' '); }
        return b.toString();
    }

    /** Raftaki kitaplar, soldan sağa ve yukarıdan aşağı. */
    private String[] sira(String[] k) {
        java.util.List<Surucu.Dugum> l = s.ekran();
        String[] o = k.clone();
        java.util.Arrays.sort(o, java.util.Comparator.comparingInt(a -> { Surucu.Dugum d = Surucu.bul(l, a); return d == null ? 1 << 30 : d.r.top / 60 * 10000 + d.r.left; }));
        return o;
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
