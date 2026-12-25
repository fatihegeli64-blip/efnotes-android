package com.efnotes.tamtest;

import android.view.KeyEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bölüm 13 ve 14: işlemler karışık sırayla art arda; her defterin beklenen içeriği tutulur ve diskteki dosyayla karşılaştırılır. */
final class Karisik extends Ortak {
    Karisik(Surucu s) { super(s); }

    String[] KITAP = {"Kucuk0", "Kucuk1", "Kucuk2"};

    /** Bir defterde olması gereken öge sayısı ve geri alınabilecek değişiklikler. */
    static final class Beklenen {
        int oge;
        final ArrayDeque<Integer> geri = new ArrayDeque<>(), ileri = new ArrayDeque<>();
        void ekle(int n) { oge += n; geri.push(n); ileri.clear(); }
        /**
         * Son yaprakta ileri çekmek deftere boş sayfa ekler ve bu geri alınabilir. Son görülen sayfa sayısı, o zamandan beri
         * yapılan ileri çekişler (eklenebilecek en çok sayfa) ve bu açılışta eklenip geri alınabilecek sayfalar.
         */
        int sayfa, cekis, sayfaGeri;
        void unut() { geri.clear(); ileri.clear(); sayfaGeri = 0; }
    }

    final Map<String, Beklenen> model = new HashMap<>();
    final Map<String, Integer> sayac = new java.util.TreeMap<>();
    boolean siki;
    static final java.util.Set<String> YAZANLAR = new java.util.HashSet<>(java.util.Arrays.asList("yaz", "fosfor", "geri-al", "yinele", "arac", "menu", "kaydir", "uzak", "yakin", "ileri", "geri", "panel", "ayar-ici"));
    int adimNo, uyusmaz, yakinlik;
    final List<Double> ui = new ArrayList<>();
    /** Uyuşmazlık çıkarsa neyin ardından çıktığı görülsün. */
    final ArrayDeque<String> izler = new ArrayDeque<>();

    void baslat(String... kitaplar) {
        for (String k : kitaplar) { Defter d = Defter.oku(s, k); Beklenen b = new Beklenen(); b.oge = d.oge(); b.sayfa = d.sayfalar.size(); model.put(k, b); }
    }

    Beklenen b() { return acik == null ? null : model.get(acik); }

    /** Defterin dosyası beklendiği gibi mi; değilse ne kadar saptığını yazar ve modeli dosyaya eşitler. */
    boolean dogrula(String ne) {
        String ad = acik;
        if (ad == null) return true;
        Defter d = null;
        for (int i = 0; i < 6; i++) { d = dosya(ad, i == 0 ? 1700 : 700); if (d.hata == null && d.oge() == b().oge && sayfaUygun(d)) return true; }
        uyusmaz++;
        s.denetle("karisik", "dosya-uyusmuyor-" + adimNo + "-" + ne, false, "sonAdimlar", String.join(" ", izler), "defter", ad, "beklenen", b().oge, "dosyada", d.oge(), "beklenenSayfa", b().sayfa, "cekis", b().cekis, "dosya", d.toString());
        if (d.hata == null) { b().oge = d.oge(); b().sayfa = d.sayfalar.size(); b().cekis = 0; b().unut(); }
        return false;
    }

    /** Sayfa yalnız ileri çekişle ve en çok çekiş kadar artabilir; kendiliğinden hiç azalamaz. */
    private boolean sayfaUygun(Defter d) {
        Beklenen b = b();
        int ek = d.sayfalar.size() - b.sayfa;
        if (ek < 0 || ek > b.cekis) return false;
        if (ek > 0) { b.ileri.clear(); b.sayfaGeri += ek; s.not("sayfa-eklendi", adimNo + ": " + b.sayfa + " → " + d.sayfalar.size() + ", çekiş " + b.cekis); }
        b.sayfa = d.sayfalar.size();
        b.cekis = 0;
        return true;
    }

    /** Geri al ya da Yinele tek bir şeyi değiştirmeli: ya son yazılan ögeyi ya da eklenen boş sayfayı. */
    private void tarihAdimi(boolean geriye) {
        Beklenen b = b();
        String ad = geriye ? "Geri al" : "Yinele";
        if (!dogrula("once-" + ad)) return;
        ArrayDeque<Integer> al = geriye ? b.geri : b.ileri, koy = geriye ? b.ileri : b.geri;
        if (al.isEmpty() || !basilir(ad)) return;
        int yon = geriye ? -1 : 1, n = al.peek();
        Defter d = null;
        for (int i = 0; i < 8; i++) {
            d = dosya(acik, i == 0 ? 1700 : 700);
            if (d.hata != null) continue;
            int oge = d.oge() - b.oge, sayfa = d.sayfalar.size() - b.sayfa;
            if (n != 0 && oge == yon * n && sayfa == 0) { al.pop(); koy.push(n); b.oge += yon * n; return; }
            if (oge == 0 && sayfa == yon && (geriye ? b.sayfaGeri > 0 : n == 0)) {
                if (!geriye) al.pop();
                if (geriye) koy.push(0);
                b.sayfaGeri += yon; b.sayfa += yon;
                return;
            }
        }
        dogrula(geriye ? "geri-al-etkisiz" : "yinele-etkisiz");
        b.unut();
    }

    /** Defter kapanınca geri alma geçmişi biter; model de unutur. */
    @Override long kapat() { Beklenen b = b(); long t = super.kapat(); if (b != null) b.unut(); yakinlik = 0; return t; }

    /** Uzaklaştırılmış sayfa önce bir kez yaklaştırılır: sığmış hale yakın duran sayfada çift dokunuş çıkmaz, 2,5 kat yaklaşır. */
    void normalZum() { if (yakinlik < 0) { yakin(); bekle(600); } if (yakinlik != 0) { sigdir(); yakinlik = 0; } }

    /** Tek işlem. Kitaplıktaysak bir defter açar. */
    void adim(String is) {
        adimNo++;
        sayac.merge(is, 1, Integer::sum);
        izler.add(is); if (izler.size() > 16) izler.pollFirst();
        if (!is.equals("ac") && !is.startsWith("kitaplik") && acik == null) { ac(KITAP[r.nextInt(KITAP.length)]); bekle(700); }
        if (!is.equals("ac") && !is.startsWith("kitaplik") && acik == null) { s.denetle("karisik", "defter-acilir-" + adimNo, false); return; }
        switch (is) {
            case "ac":
                if (acik != null) { dogrula("acmadan"); kapat(); }
                bekle(r.nextInt(500));
                ac(KITAP[r.nextInt(KITAP.length)]); bekle(500 + r.nextInt(600));
                yakinlik = 0;
                break;
            case "ileri": normalZum(); b().cekis++; ileri(); bekle(350 + r.nextInt(500)); break;
            case "geri": normalZum(); geriSayfa(); bekle(350 + r.nextInt(500)); break;
            case "hizli-cevir": normalZum(); b().cekis += 4; for (int i = 0; i < 4; i++) { ileri(); bekle(110); } bekle(800); break;
            case "yakin": if (yakinlik < 2) { yakin(); yakinlik = Math.max(1, yakinlik + 1); } bekle(500); break;
            case "uzak": if (yakinlik > 0) { uzak(); yakinlik--; if (yakinlik == 0) yakinlik = -1; bekle(500); } else if (yakinlik == 0) { uzak(); yakinlik = -1; bekle(500); } break;
            case "kaydir": s.kaydir(w * .5f, h * .6f, w * .5f + r.nextInt(120) - 60, h * .42f, 220); bekle(350); break;
            case "yaz": {
                normalZum();
                if (!kalemSec("Kalem")) break;
                int n = 1 + r.nextInt(6);
                kagidaYaz(n, h * (.42f + r.nextInt(20) / 100f));
                for (int i = 0; i < n; i++) b().ekle(1);
                break;
            }
            case "fosfor": {
                normalZum();
                if (!kalemSec("Fosforlu kalem")) break;
                float y = h * (.42f + r.nextInt(24) / 100f);
                s.kalem(new float[][]{{w * .27f, y}, {w * .36f, y + 3}, {w * .46f, y}}, 260);
                bekle(150);
                b().ekle(1);
                break;
            }
            case "geri-al": if (!b().geri.isEmpty()) tarihAdimi(true); bekle(200); break;
            case "yinele": if (!b().ileri.isEmpty()) tarihAdimi(false); bekle(200); break;
            case "arac": s.dokunAd(new String[]{"Kement", "Seç", "Silgi", "Bant", "Metin", "Kaydır", "Kalem"}[r.nextInt(7)], 1200); bekle(400); if (s.menuAcik()) { s.geri(); bekle(450); } kalemSec("Kalem"); break;
            case "menu": {
                String m = new String[]{"Kalem", "Fosforlu kalem", "Silgi", "Stickerlar", "Ekle"}[r.nextInt(5)];
                s.dokunAd(m, 1200); bekle(350);
                if (!s.menuAcik()) { s.dokunAd(m, 800); bekle(400); }
                if (s.menuAcik()) { s.geri(); bekle(450); } else s.not("menu-acilmadi", m);
                if (!defterde()) { s.not("menu-geri-defteri-kapatti", m); if (kitaplikta()) acik = null; }
                break;
            }
            case "panel": if (!panel(true)) s.not("panel-acilmadi", adimNo); bekle(r.nextInt(400)); if (!panel(false)) s.not("panel-kapanmadi", adimNo); break;
            case "ayar-ici": {
                boolean bas = s.dokunAd("Defter ayarları", 1500);
                long t0 = simdi();
                while (simdi() - t0 < 2500 && !s.menuAcik()) bekle(60);
                if (s.menuAcik()) { s.geri(); bekle(500); } else { s.not("ayar-ici-acilmadi", adimNo + " basildi " + bas); s.resim("ayar-ici-acilmadi"); }
                break;
            }
            case "arka-plan": s.tus(KeyEvent.KEYCODE_HOME); bekle(500 + r.nextInt(900)); s.baslat(false); bekle(700); break;
            case "ekran-kapat": s.tus(KeyEvent.KEYCODE_SLEEP); bekle(700); s.tus(KeyEvent.KEYCODE_WAKEUP); s.sh("wm dismiss-keyguard"); bekle(900); break;
            case "kitaplik": dogrula("kapatmadan"); kapat(); bekle(400); break;
            case "kitaplik-kaydir": if (acik == null) { s.kaydir(w / 2, h * .75f, w / 2, h * .45f, 200); bekle(350); s.kaydir(w / 2, h * .45f, w / 2, h * .8f, 200); bekle(400); } break;
            case "ayar": {
                if (acik != null) { dogrula("ayardan-once"); kapat(); bekle(400); }
                Ayarlar a = new Ayarlar(s);
                if (a.sayfaAc("Dokunma ve tuşlar")) {
                    Surucu.Dugum d = s.bekle("Fırlatınca kaymaya devam et", 1500);
                    // Pencere yeni boyuna yumuşak geçer: satır yerine oturmadan okunan yerde komşusu olur.
                    for (int i = 0; d != null && i < 12; i++) { bekle(250); Surucu.Dugum y = s.bul("Fırlatınca kaymaya devam et"); boolean ayni = y != null && y.r.equals(d.r); d = y; if (ayni) break; }
                    java.util.TreeMap<String, String> o = a.oku();
                    if (d != null) { s.dokun(d.r.left + 100, d.y()); bekle(800); java.util.TreeMap<String, String> y = a.oku(); s.denetle("karisik", "ayar-degisti-" + adimNo, !Ayarlar.farklar(o, y).isEmpty(), "degisen", String.valueOf(Ayarlar.farklar(o, y))); }
                }
                kitapligaDon();
                break;
            }
            case "yeniden": dogrula("yeniden-baslatmadan"); if (b() != null) b().unut(); s.baslat(true); acik = null; yakinlik = 0; kitaplikBekle(15000); bekle(900); break;
            default: throw new IllegalArgumentException(is);
        }
        // Sıkı kip: fark hangi adımda doğuyorsa orada görülsün.
        // Kayıt 1,2 sn duraklamadan sonra iner: erken okunan eski dosya yanıltmasın diye önce o süre geçer.
        if (siki && acik != null && YAZANLAR.contains(is)) { bekle(2200); dogrula("adim-" + is); }
        if (!s.ayakta(is)) { if (b() != null) b().unut(); acik = null; yakinlik = 0; kitaplikBekle(15000); }
        // Beklenen yerde miyiz?
        List<Surucu.Dugum> l = s.ekran();
        if (acik != null && !defterMi(l)) {
            bekle(900);
            l = s.ekran();
            if (!defterMi(l)) { s.denetle("karisik", "yer-" + adimNo + "-" + is, false, "beklenen", "defter " + acik, "sonAdimlar", String.join(" ", izler)); kitapligaDon(); if (b() != null) b().unut(); acik = null; yakinlik = 0; }
        }
    }

    /**
     * Çift sayfada sol yaprağa, son yaprak tek kaldığında ortadaki sayfaya denk gelen dar şeride yazar: kâğıdın dışına
     * düşen çizgi (haklı olarak) kaydedilmez, beklenti şaşmasın.
     */
    private void kagidaYaz(int n, float y0) {
        for (int i = 0; i < n; i++) {
            float x = w * .27f + (i % 3) * 64, y = y0 + (i / 3) * 58;
            float[][] p = new float[9][];
            for (int k = 0; k < p.length; k++) p[k] = new float[]{x + k * 6, y + (float) Math.sin(k * 1.4 + i) * 16};
            s.kalem(p, 110);
            bekle(70);
        }
    }

    /** Geri al ve Yinele: düğme kapalıysa geçmiş kaybolmuş demektir, ayrıca yazılır. */
    private boolean basilir(String ad) {
        Surucu.Dugum d = s.cubukta(ad);
        if (d == null) { s.not("dugme-yok", ad); return false; }
        izler.add(ad + (d.acik ? "" : "(kapali)"));
        s.dokun(d.x(), d.y());
        return true;
    }

    /** Kalemi eline alır: parmak kaydırır, yazı kalemle; kalem seçili değilse seçer (seçiliyken dokunmak menüsünü açar). */
    String elde = "";

    boolean kalemSec(String ad) {
        Surucu.Dugum d = s.cubukta(ad);
        if (d == null) return false;
        s.dokun(d.x(), d.y());
        bekle(350);
        // İkinci dokunuş menüyü açtıysa kapat.
        for (int i = 0; i < 2 && s.menuAcik() && defterde(); i++) { String ne = s.menuNe(); s.geri(); bekle(600); if (!defterde()) s.not("menu-sanildi", adimNo + ": " + ne); }
        elde = ad;
        return true;
    }

    /** Kullanıcının 23 adımlık senaryosu, sırası her turda biraz değişerek. */
    void senaryo(int tur) {
        hazirla(KITAP);
        baslat(KITAP);
        List<Double> sure = new ArrayList<>(), pss = new ArrayList<>();
        int temiz = 0;
        s.not("bellek-bas", s.bellek());
        for (int t = 1; t <= tur; t++) {
            int onceUyusmaz = uyusmaz;
            long bas = simdi();
            List<String> l = new ArrayList<>();
            l.add("ac");
            List<String> orta = new ArrayList<>(java.util.Arrays.asList("ileri", "ileri", "yakin", "yaz", "menu", "yaz", "geri-al", "fosfor", "arac", "uzak", "panel", "yinele", "ayar-ici"));
            if (t > 1) Collections.shuffle(orta, r);
            l.addAll(orta);
            l.add("ileri");
            l.add("kitaplik");
            if (t % 5 == 1) l.add("ayar");
            l.add("ac");
            l.add("yaz");
            l.add("kitaplik");
            l.add("kitaplik-kaydir");
            l.add("ac");
            l.add("arka-plan");
            if (t % 10 == 0) l.add("yeniden");
            boolean olc = t % 5 == 0;
            for (String a : l) {
                if (olc) s.kareSifirla();
                adim(a);
                if (olc && !a.equals("yeniden")) { Surucu.Kare k = s.kareOku(); s.yaz(Surucu.j("tur", "kare", "tur_no", t, "adim", a, "deger", k.json())); ui.add(k.uiEn); }
            }
            boolean ok = dogrula("tur-sonu") & uyusmaz == onceUyusmaz;
            if (ok) temiz++;
            sure.add((simdi() - bas) / 1000.0);
            if (t % 10 == 0 || t == tur) {
                org.json.JSONObject m = s.bellek();
                pss.add(m.optDouble("pss") / 1024);
                s.yaz(Surucu.j("tur", "senaryo", "tur_no", t, "temiz", temiz, "uyusmaz", uyusmaz, "sure", seri(sure), "uiEnKotu", seri(ui), "bellek", m));
            }
        }
        s.denetle("karisik", "senaryo-" + tur + "-tur", temiz == tur, "temiz", temiz, "adim", adimNo);
        s.not("adimlar", new org.json.JSONObject(sayac));
        s.denetle("karisik", "bellek", sonCeyrek(pss, true) < sonCeyrek(pss, false) * 1.2 + 40, "ilkMB", sonCeyrek(pss, false), "sonMB", sonCeyrek(pss, true));
    }

    static final String[] AGIRLIK = {"ileri", "ileri", "ileri", "geri", "geri", "hizli-cevir", "yakin", "yakin", "uzak", "uzak", "kaydir", "yaz", "yaz", "yaz", "yaz", "fosfor", "geri-al", "geri-al", "yinele", "arac", "menu", "menu", "panel", "ayar-ici", "arka-plan", "ekran-kapat", "kitaplik", "kitaplik-kaydir", "ac", "ayar", "yeniden"};

    /**
     * Geri al her zaman son yazılanı geri almalı. Yazıdan sonra yalnız bakma adımları (menü, çevirme, uzaklaştırma, kaydırma)
     * yapılır; her adımdan sonra dosya ve ekran kaydedilir ki geçmişe başka bir adım giriyorsa hangisi olduğu görülsün.
     */
    void geriAl() {
        hazirla(KITAP);
        String[] m = {"Silgi", "Silgi", "Kalem", "Stickerlar", "Ekle", ""};
        for (int t = 0; t < m.length; t++) {
            String on = "gerial-" + t + (m[t].isEmpty() ? "-menusuz" : "-" + m[t]);
            ac("Kucuk0"); bekle(1500);
            Defter bas = dosya("Kucuk0", 1500);
            kalemSec("Kalem");
            yaz(2, w * .09f, h * .58f); yaz(6, w * .09f, h * .51f);
            Defter yazili = dosya("Kucuk0", 4200);
            s.denetle("gerial", on + "-yazildi", yazili.oge() - bas.oge() == 8, "eklenen", yazili.oge() - bas.oge());
            s.resim(on + "-0-yazildi");
            if (!m[t].isEmpty()) {
                s.dokunAd(m[t], 1200); bekle(350);
                if (!s.menuAcik()) { s.dokunAd(m[t], 800); bekle(400); }
                s.resim(on + "-1-menu");
                if (s.menuAcik()) { s.geri(); bekle(450); }
                adimda(on + "-1-menu", yazili);
            }
            ileri(); bekle(700); adimda(on + "-2-ileri", yazili);
            uzak(); bekle(700); adimda(on + "-3-uzak", yazili);
            s.kaydir(w * .5f, h * .6f, w * .5f - 46, h * .42f, 220); bekle(350); adimda(on + "-4-kaydir", yazili);
            s.dokunAd("Geri al", 1500);
            Defter g = dosya("Kucuk0", 4200);
            s.resim(on + "-5-geri-al");
            s.denetle("gerial", on + "-geri-al-son-yaziyi-alir", yazili.oge() - g.oge() == 1, "alinan", yazili.oge() - g.oge(), "sayfa", g.sayfalar.size());
            sigdir(); kapat(); bekle(900);
        }
    }

    private void adimda(String ne, Defter yazili) {
        Defter d = dosya("Kucuk0", 3800);
        s.resim(ne);
        s.denetle("gerial", ne + "-dosya-degismez", d.farkliSayfa(yazili) == 0 && d.sayfalar.size() == yazili.sayfalar.size(), "fark", d.oge() - yazili.oge(), "sayfa", d.sayfalar.size());
    }

    /** Tohumu belli rastgele kullanıcı; her on adımda bir içerik dosyadan doğrulanır. */
    void rastgele(long tohum, int adimSayisi) {
        hazirla(KITAP);
        rastgeleHazir(tohum, adimSayisi);
    }

    /** [rastgele]'nin kendisi, kitaplık [KITAP] ile hazırken. */
    void rastgeleHazir(long tohum, int adimSayisi) {
        r = new java.util.Random(tohum);
        baslat(KITAP);
        s.not("bellek-bas", s.bellek());
        int dogru = 0, bakilan = 0;
        for (int i = 1; i <= adimSayisi; i++) {
            boolean olc = i % 7 == 0;
            String a = AGIRLIK[r.nextInt(AGIRLIK.length)];
            if (olc) s.kareSifirla();
            adim(a);
            if (olc && !a.equals("yeniden")) { Surucu.Kare k = s.kareOku(); ui.add(k.uiEn); if (k.uiEn > 33) s.yaz(Surucu.j("tur", "yavas-kare", "i", i, "adim", a, "deger", k.json())); }
            if (i % 10 == 0 && acik != null) { bakilan++; if (dogrula("ara-" + i)) dogru++; }
            if (i % 100 == 0) s.yaz(Surucu.j("tur", "rastgele", "i", i, "dogrulanan", bakilan, "dogru", dogru, "uyusmaz", uyusmaz, "uiEnKotu", seri(ui), "bellek", s.bellek()));
        }
        s.denetle("rastgele", "tohum-" + tohum, uyusmaz == 0, "adim", adimSayisi, "dogrulanan", bakilan, "dogru", dogru);
        s.not("adimlar", new org.json.JSONObject(sayac));
    }
}
