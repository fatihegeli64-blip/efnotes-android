package com.efnotes.tamtest;

import android.graphics.Bitmap;
import android.graphics.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Kalemin altındaki çizginin canlı katmanı. Emülatörde ön tampon yoktur; katman log.tag.xnotes.pad ile prova hâlinde açılır.
 * Kalem basılıyken ve kalktıktan sonra çizginin ne kadarının göründüğü, katmanın işlik parçacığı tıkanınca ne olduğu ve
 * katmanın geri gelip gelmediği ölçülür.
 */
final class Canli extends Ortak {
    private static final String K = "Kucuk0", B = "canli";
    private int no, uzunKatman;
    private String dongu;

    Canli(Surucu s) { super(s); }

    private boolean de(String ad, boolean tamam, Object... k) { return s.denetle(B, ad, tamam, k); }

    /** Katmanın iş parçacığı; uygulama onu "xnotes-wet-pad" diye adlandırır (çekirdek adı 15 harfe keser). */
    private String parcacik() {
        String p = s.surec();
        for (String l : s.sh("ps -T -p " + p + " -o TID,CMD").split("\n")) if (l.contains("xnotes-wet")) return l.trim().split("\\s+")[0];
        return "";
    }

    /** Son bileşimde katman ekranda mı: yalnız görünen katmanlar listelenir. */
    private boolean katmanGorunur() {
        String d = s.sh("dumpsys SurfaceFlinger");
        int a = d.indexOf("HWC layers");
        if (no == 0) s.dosya("surfaceflinger.txt", d.getBytes());
        int z = a < 0 ? -1 : d.indexOf("composer state", a);
        return z > 0 && d.substring(a, z).contains("xnotes-wet-pad");
    }

    /** Yolun yüzde kaçında koyu iz var; [kac] son noktalardan kaçına bakılmaz. */
    private double iz(float[][] n, Bitmap b) {
        if (b == null) return -1;
        int var = 0, top = 0;
        float k = b.getWidth() / w;
        for (int i = 0; i + 1 < n.length; i++) for (int j = 0; j < 10; j++) {
            float f = j / 10f;
            int x = Math.round((n[i][0] + (n[i + 1][0] - n[i][0]) * f) * k), y = Math.round((n[i][1] + (n[i + 1][1] - n[i][1]) * f) * k);
            boolean koyu = false;
            for (int dy = -3; dy <= 3 && !koyu; dy++) for (int dx = -3; dx <= 3 && !koyu; dx++) {
                int px = x + dx, py = y + dy;
                if (px < 0 || py < 0 || px >= b.getWidth() || py >= b.getHeight()) continue;
                int c = b.getPixel(px, py);
                koyu = Math.min(Color.green(c), Color.blue(c)) < 205;
            }
            top++;
            if (koyu) var++;
        }
        return top == 0 ? -1 : var * 100.0 / top;
    }

    private static class Sonuc { double basili = -1, kalkinca = -1; boolean katman; }

    /** Bir çizgi: sonunda kalem basılı durur, resim alınır, kalkar, bir daha bakılır. */
    private Sonuc ciz(float[][] n, long ms, long tut, boolean katmanaBak) {
        Sonuc r = new Sonuc();
        Bitmap[] b = new Bitmap[1];
        s.kalkmadan = () -> { b[0] = s.tamResim(); if (katmanaBak) r.katman = katmanGorunur(); };
        s.yol(n, ms, Surucu.KALEM, tut);
        r.basili = iz(n, b[0]);
        if (r.basili < 97 && r.basili >= 0 && no < 400) s.resimYaz(String.format("basili-%03d-%.0f", no, r.basili), b[0]);
        if (b[0] != null) b[0].recycle();
        bekle(700);
        Bitmap son = s.tamResim();
        r.kalkinca = iz(n, son);
        if (r.kalkinca < 97 && r.kalkinca >= 0) s.resimYaz(String.format("kalkinca-%03d-%.0f", no, r.kalkinca), son);
        if (son != null) son.recycle();
        no++;
        return r;
    }

    private float[][] dalga(int i) {
        float x = 60 + (i % 5) * (w - 130) / 5f, y = h * .41f + (i / 5) * 44;
        float[][] p = new float[13][];
        for (int k = 0; k < p.length; k++) p[k] = new float[]{x + k * 7, y + (float) Math.sin(k * 1.3 + i) * 13};
        return p;
    }

    private void temizSayfa() { ileri(); bekle(1500); }

    private static double ort(List<Double> l) { double t = 0; for (double d : l) t += d; return l.isEmpty() ? -1 : t / l.size(); }
    private static double az(List<Double> l) { double t = 999; for (double d : l) t = Math.min(t, d); return l.isEmpty() ? -1 : t; }

    private int tur(String ad, int n, long tikac) {
        List<Double> basili = new ArrayList<>(), kalkinca = new ArrayList<>();
        int katman = 0;
        for (int i = 0; i < n; i++) {
            // Tek çekirdeğe bağlanan parçacığın önüne aynı çekirdekte gerçek zamanlı bir döngü: parçacık o süre yanıt veremez.
            if (tikac > 0) s.arka("su 0 timeout " + tikac / 1000f + " chrt -f 60 taskset 1 sh " + dongu);
            Sonuc r = ciz(dalga(i), 180, tikac > 0 ? tikac + 300 : 450, true);
            basili.add(r.basili); kalkinca.add(r.kalkinca);
            if (r.katman) katman++;
        }
        s.not(ad, Surucu.j("n", n, "basiliOrt", ort(basili), "basiliEnAz", az(basili), "kalkincaEnAz", az(kalkinca), "katmanda", katman, "basili", basili.toString()));
        de(ad + "-basiliyken-gorunur", az(basili) >= 97, "enAz", az(basili), "ort", ort(basili));
        de(ad + "-kalkinca-gorunur", az(kalkinca) >= 97, "enAz", az(kalkinca));
        return katman;
    }

    void kos() {
        s.sh("su 0 setprop log.tag.xnotes.pad VERBOSE");
        hazirla(K, "Kucuk1");
        ac(K); bekle(1500); panel(false);
        new Araclar(s).sec("Kalem");
        temizSayfa();
        String tid = parcacik();
        s.not("parcacik", tid + " oncelik " + s.sh("ps -T -p " + s.surec() + " -o TID,NI,CMD").replaceAll("(?s).*?(\\n\\s*" + tid + "\\s+\\S+).*", "$1").trim());
        de("katman-acildi", !tid.isEmpty());

        // 1: olağan yazı.
        int a = tur("olagan", 20, 0);
        de("olagan-canli-katmanda", a >= 18, "katmanda", a);

        // 2: art arda hızlı el yazısı, araya hiç beklemeden; kalemin kalkışından 400 ms sonra hepsi sayfada.
        temizSayfa();
        List<float[][]> hizli = new ArrayList<>();
        for (int i = 0; i < 40; i++) { float[][] n = dalga(i); hizli.add(n); s.yol(n, 130, Surucu.KALEM, 0); bekle(35 + (i % 4) * 30); }
        bekle(900);
        Bitmap hb = s.tamResim();
        List<Double> hl = new ArrayList<>();
        for (float[][] n : hizli) hl.add(iz(n, hb));
        if (hb != null) { s.resimYaz("hizli", hb); hb.recycle(); }
        de("hizli-yazi-eksiksiz", az(hl) >= 97, "enAz", az(hl), "hepsi", hl.toString());

        // 3: uzun hızlı çizgi, yakınlaşmış sayfada ekranın bir ucundan ötekine: 1024 pikseli aşınca da kesilmesin.
        temizSayfa();
        yakin(); bekle(900);
        s.kaydir(w * .8f, h * .6f, w * .3f, h * .6f, 400); bekle(900);
        s.resim("yakinda");
        List<Double> ul = new ArrayList<>(), uk = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            float y = h * .5f + i * 60;
            Sonuc r = ciz(new float[][]{{45, y}, {w * .35f, y + 6}, {w * .7f, y - 4}, {w - 45, y + 3}}, 110, 450, true);
            ul.add(r.basili); uk.add(r.kalkinca); if (r.katman) uzunKatman++;
        }
        de("uzun-cizgi-basiliyken-tam", az(ul) >= 97, "genislik", s.sh("wm size").trim(), "katmanda", uzunKatman, "hepsi", ul.toString());
        de("uzun-cizgi-kalkinca-tam", az(uk) >= 97, "hepsi", uk.toString());
        sigdir();

        // 4: katmanın parçacığı yazarken tıkanır: kısa aralıkla sekiz kez, her biri 300 ms.
        temizSayfa();
        s.dosya("dongu.sh", "while :; do :; done\n".getBytes());
        dongu = "/data/media/0/Android/data/com.efnotes.tamtest/files/" + s.cikti.getName() + "/dongu.sh";
        s.not("baglandi", s.sh("su 0 taskset -p 1 " + tid).trim() + " | " + s.sh("su 0 timeout 0.2 chrt -f 60 taskset 1 sh " + dongu).trim());
        tur("tikanirken", 8, 300);
        s.sh("su 0 taskset -p f " + tid);

        // 5: tıkanma bitti. Katman ne zaman geri geliyor: iki dakika boyunca beş saniyede bir çizgi.
        temizSayfa();
        long t0 = simdi();
        long ilk = -1;
        StringBuilder seyir = new StringBuilder();
        List<Double> gb = new ArrayList<>();
        int sonra = 0;
        for (int i = 0; i < 20; i++) {
            Sonuc r = ciz(dalga(i), 180, 450, true);
            gb.add(r.basili);
            seyir.append(r.katman ? '1' : '0');
            if (r.katman) { if (ilk < 0) ilk = simdi() - t0; sonra++; }
            bekle(Math.max(0, t0 + (i + 1) * 6000L - simdi()));
        }
        de("katman-geri-gelir", sonra >= 5, "ilkSaniye", ilk / 1000.0, "seyir", seyir.toString());
        de("dinlenirken-de-gorunur", az(gb) >= 97, "enAz", az(gb));

        // 6: kalem yarım dakikadan uzun dinlenir, katman tazelenir; dönüşte ilk çizgiler.
        temizSayfa();
        ciz(dalga(0), 180, 60, false);
        bekle(34000);
        int d = tur("dinlenince", 6, 0);
        de("dinlenince-canli-katmanda", d >= 5, "katmanda", d);

        // 7: çıkıp girince her çizgi yerinde.
        kapat(); bekle(1200); ac(K); bekle(1800);
        s.resim("yeniden-acildi");
        de("ayakta", s.ayakta("canli"));
        s.sh("su 0 setprop log.tag.xnotes.pad INFO");
    }
}
