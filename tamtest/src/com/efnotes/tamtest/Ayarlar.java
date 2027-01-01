package com.efnotes.tamtest;

import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONObject;

/** Bölüm 12 C: her ayar değiştirilir; anında, sayfadan çıkınca ve uygulama yeniden açılınca korunduğu dosyadan ve ekrandan denetlenir. */
final class Ayarlar extends Ortak {
    Ayarlar(Surucu s) { super(s); }

    static final String DOSYA = "/data/data/" + Surucu.PKT + "/files/config/settings.json";
    static final String[] SAYFA = {"Görünüm", "Araç çubuğu", "Kalem", "Dokunma ve tuşlar", "Defterler", "Yeni defterler", "Metin ve kod", "Kütüphane ve dosyalar", "Google Drive", "Cihaz"};
    /** Kendi başına değişen alanlar: ayar değil, uygulamanın hatırladıkları. */
    static final String[] HATIRA = {"recent_docs", "last_folder", "opened", "browse_root", "last_tool"};
    /** Dosya seçici, tarayıcı ya da toplu sıfırlama açanlar ayrı denenir. */
    static final String[] ATLA = {"Geri", "Ayarları dışa aktar", "Ayarları içe aktar", "Google Drive'ı bağla", "Yazı tipi içe aktar", "Tema içe aktar", "Her şeyi sıfırla", "Kapat", "Aramayı temizle"};

    TreeMap<String, String> oku() {
        TreeMap<String, String> m = new TreeMap<>();
        for (int i = 0; i < 5; i++) {
            try { duz("", new JSONObject(s.sh("su 0 cat " + DOSYA)), m); return m; } catch (Exception e) { m.clear(); bekle(120); }
        }
        return m;
    }

    private static void duz(String on, Object v, TreeMap<String, String> m) throws Exception {
        if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v;
            for (Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); duz(on.isEmpty() ? k : on + "." + k, o.get(k), m); }
        } else if (v instanceof JSONArray && ((JSONArray) v).length() > 0 && ((JSONArray) v).length() < 40) {
            m.put(on, v.toString());
        } else m.put(on, String.valueOf(v));
    }

    static List<String> farklar(TreeMap<String, String> a, TreeMap<String, String> b) {
        List<String> f = new ArrayList<>();
        Set<String> k = new HashSet<>(a.keySet());
        k.addAll(b.keySet());
        for (String x : k) {
            if (Arrays.stream(HATIRA).anyMatch(x::contains)) continue;
            if (!String.valueOf(a.get(x)).equals(String.valueOf(b.get(x)))) f.add(x + ": " + a.get(x) + " -> " + b.get(x));
        }
        java.util.Collections.sort(f);
        return f;
    }

    boolean ayarlaraGit() {
        for (int i = 0; i < 3; i++) {
            if (s.var("Görünüm ve araçlar")) return true;
            kitapligaDon();
            // Sistemin seçicisinden dönünce emülatör kendi çubuklarını bazen ekranda bırakır; üst çubuğa dokunuşu onlar alır. Uygulamadan çıkıp dönünce gizlenirler.
            if (i == 1) { s.resim("ayarlar-acilmadi"); s.tus(android.view.KeyEvent.KEYCODE_HOME); bekle(1500); s.baslat(false); bekle(2500); }
            if (s.dokunAd("Sol menüyü aç", 2500)) { bekle(450); s.dokunAd("Ayarlar", 2500); }
            if (s.bekle("Görünüm ve araçlar", 3000) != null) { bekle(300); return true; }
        }
        return false;
    }

    boolean sayfaAc(String ad) {
        if (!ayarlaraGit() || !sayfayaDokun(ad)) return false;
        s.durul(2000);
        return true;
    }

    /** Ayarlar listesindeki [ad] satırına dokunur. */
    boolean sayfayaDokun(String ad) {
        Surucu.Dugum d = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.tik && (Surucu.uyar(x, ad) || Surucu.uyarGevsek(x, ad))) return x; return Surucu.bul(l, ad); }, 2500);
        // Telefonda liste ekrana sığmaz: satır görünmüyorsa liste aşağı çekilerek aranır.
        for (int i = 0; d == null && i < 4; i++) {
            Surucu.Dugum k = kayan();
            if (k == null) break;
            s.kaydir(k.x(), k.r.top + k.r.height() * .8f, k.x(), k.r.top + k.r.height() * .35f, 400); bekle(900);
            d = s.bul(ad);
        }
        if (d == null) return false;
        s.dokun(d.x(), d.y());
        return true;
    }

    /** İki bölmeli pencerede soldaki sayfa listesinin sağ kenarı; tek bölmede 0. */
    int bolme() {
        Surucu.Dugum a = null, b = null;
        for (Surucu.Dugum d : s.ekran()) if (d.tik && d.r.right < w * .6f) { if (Surucu.uyar(d, "Dokunma ve Tuşlar")) a = d; if (Surucu.uyar(d, "Yeni Defterler")) b = d; }
        // Satır adsızdır, adı içindeki yazıdadır: o da sayılır.
        if (a == null || b == null) for (Surucu.Dugum d : s.ekran()) if (d.r.right < w * .6f) { if (d.yazi.equals("Dokunma ve Tuşlar")) a = d; if (d.yazi.equals("Yeni Defterler")) b = d; }
        return a == null || b == null || Math.abs(a.r.left - b.r.left) > 4 ? 0 : a.r.right;
    }

    Surucu.Dugum kayan() {
        Surucu.Dugum en = null;
        int sol = bolme();
        for (Surucu.Dugum d : s.hepsi(x -> x.kayar)) if (d.r.left >= sol && (en == null || (long) d.r.width() * d.r.height() > (long) en.r.width() * en.r.height())) en = d;
        return en;
    }

    private boolean aday(Surucu.Dugum d, Surucu.Dugum alan, int sol) {
        if (d.r.left < sol) return false;
        if (!d.tik && !d.sinif.endsWith("SeekBar")) return false;
        if (!d.acik) return false;
        if (alan != null && (d.r.top < alan.r.top || d.r.bottom > alan.r.bottom || d.r.left < alan.r.left || d.r.right > alan.r.right)) return false;
        for (String a : ATLA) if (Surucu.uyar(d, a) || d.yazi.startsWith(a)) return false;
        return true;
    }

    /** Dokunuştan sonra ayar dosyasında ne değişti; kayıt birkaç yüz ms sonra yazıldığı için en çok 2 sn beklenir. */
    private List<String> degisen(TreeMap<String, String> once, long ms) {
        long son = simdi() + ms;
        while (true) { List<String> f = farklar(once, oku()); if (!f.isEmpty() || simdi() > son) return f; bekle(120); }
    }

    /** Klavyenin tuşları da ekrandadır; yalnız uygulamanın kendi ögeleri. */
    private static boolean bizim(Surucu.Dugum d) { return Surucu.PKT.contentEquals(d.n.getPackageName() == null ? "" : d.n.getPackageName()); }

    /** Adı olmayan denetimin ekrandaki karşılığı: içindeki yazı, yoksa aynı satırda solundaki yazı. */
    private static String etiket(Surucu.Dugum d, List<Surucu.Dugum> l) {
        if (!d.isim().isEmpty()) return d.isim();
        String ic = "", sol = "";
        int enSol = Integer.MIN_VALUE;
        for (Surucu.Dugum x : l) {
            if (x.yazi.isEmpty()) continue;
            if (d.r.contains(x.x(), x.y())) { if (ic.isEmpty()) ic = x.yazi; }
            else if (Math.abs(x.y() - d.y()) < 45 && x.x() < d.x() && x.r.left > enSol && x.r.right <= d.r.left + 10) { sol = x.yazi; enSol = x.r.left; }
        }
        return !ic.isEmpty() ? ic : sol;
    }

    /** Bir sayfadaki her denetime dokunur; hangi ayarın neye döndüğünü yazar. */
    void sayfaGez(String ad) {
        if (!s.denetle("ayarlar", ad + "-acildi", sayfaAc(ad))) return;
        Set<String> yapilan = new HashSet<>();
        int kayma = 0, etkili = 0, etkisiz = 0;
        TreeMap<String, String> sayfaBasi = oku();
        for (int ekran = 0; ekran < 9; ekran++) {
            boolean yeni = true;
            while (yeni) {
                yeni = false;
                Surucu.Dugum alan = kayan();
                int sol = bolme();
                List<Surucu.Dugum> l = s.ekran();
                for (Surucu.Dugum d : l) {
                    if (!bizim(d) || !aday(d, alan, sol)) continue;
                    boolean yaziAlani = d.yazilir || d.sinif.endsWith("EditText");
                    String et = yaziAlani ? "yazı alanı" : etiket(d, l);
                    boolean atla = false;
                    for (String x : ATLA) if (et.equals(x) || et.startsWith(x)) atla = true;
                    if (atla) continue;
                    String kim = et + "|" + d.sinif.replaceAll(".*\\.", "") + "@" + Math.round((d.r.centerY() + kayma) / 40f) + "," + d.r.left / 20;
                    String kim2 = et + "|" + d.sinif.replaceAll(".*\\.", "") + "@" + (Math.round((d.r.centerY() + kayma) / 40f) - 1) + "," + d.r.left / 20;
                    if (yapilan.contains(kim2) || !yapilan.add(kim)) continue;
                    yeni = true;
                    TreeMap<String, String> once = oku();
                    int[] res = s.kucuk(48, 80);
                    String yazilan = d.yazi.matches("\\d+([.,]\\d+)?") ? "200" : "Deneme #";
                    if (yaziAlani) { s.yaziGir(d, yazilan); bekle(900); if (s.sh("dumpsys input_method").contains("mInputShown=true")) { s.geri(); bekle(600); } }
                    else if (d.sinif.endsWith("SeekBar")) s.dokun(d.r.left + d.r.width() * .72f, d.y()); else s.dokun(d.x(), d.y());
                    bekle(500);
                    double gor = Surucu.fark(res, s.kucuk(48, 80));
                    List<String> f = degisen(once, 1300);
                    String secenek = yaziAlani ? yazilan : "";
                    if (f.isEmpty() && !yaziAlani) {
                        List<Surucu.Dugum> yl = s.ekran();
                        List<Surucu.Dugum> sec = new ArrayList<>();
                        for (Surucu.Dugum y : yl) if (bizim(y) && !y.yazi.isEmpty() && l.stream().noneMatch(e -> e.yazi.equals(y.yazi) && Math.abs(e.r.left - y.r.left) < 8 && Math.abs(e.r.top - y.r.top) < 8)) sec.add(y);
                        if (et.endsWith("hakkında")) {
                            // Bilgi balonu: açılmalı, geri tuşuyla kapanmalı; açık kalırsa sonraki dokunuşu yer.
                            secenek = sec.isEmpty() ? "balon acilmadi" : "bilgi: " + sec.get(0).yazi;
                            if (!sec.isEmpty()) { s.geri(); bekle(500); }
                        } else if (Surucu.bul(yl, "Vazgeç") != null && Surucu.bul(l, "Vazgeç") == null) { s.dokunAd("Vazgeç", 500); bekle(500); secenek = "onay sordu, vazgecildi"; }
                        else if (sec.size() > 1 && yerinde(ad, l)) {
                            // Açılan liste: şu an yazandan başka bir seçenek seçilir.
                            for (int k = sec.size() / 2, n = 0; n < sec.size() && f.isEmpty() && n < 2; n++, k = (k + 1) % sec.size()) {
                                Surucu.Dugum y = sec.get(k);
                                if (y.yazi.equals(et)) continue;
                                if (n > 0) { s.dokun(d.x(), d.y()); bekle(700); Surucu.Dugum yy = s.sonuncu(y.yazi); if (yy == null) break; y = yy; }
                                secenek = y.yazi;
                                s.dokun(y.x(), y.y());
                                bekle(300);
                                f = degisen(once, 1500);
                            }
                        }
                    }
                    boolean etki = !f.isEmpty();
                    if (etki) etkili++; else etkisiz++;
                    s.yaz(Surucu.j("tur", "ayar", "sayfa", ad, "denetim", et, "sinif", d.sinif.replaceAll(".*\\.", ""), "secenek", secenek, "degisen", String.join(" | ", f), "ekranFarki", gor));
                    s.ayakta("ayar-" + ad);
                    // Başka bir sayfaya ya da pencereye geçildiyse geri dönülür.
                    if (!yerinde(ad, l)) { s.not("ayar-alt-pencere", ad + " / " + et); s.resim("alt-" + ad + "-" + et); s.geri(); bekle(600); if (!yerinde(ad, l)) { if (!sayfaAc(ad)) return; kaydirToplam(kayma); } }
                    break;
                }
            }
            Surucu.Dugum alan = kayan();
            if (alan == null) break;
            List<Surucu.Dugum> once = s.ekran();
            s.yol(new float[][]{{alan.r.left + 6, alan.r.top + alan.r.height() * .8f}, {alan.r.left + 6, alan.r.top + alan.r.height() * .35f}}, 500, Surucu.PARMAK, 250);
            bekle(500);
            int dy = kaydiMi(once, s.ekran());
            if (dy == 0) break;
            kayma += dy;
        }
        s.resim("sayfa-" + ad);
        bekle(1500);
        TreeMap<String, String> son = oku();
        s.denetle("ayarlar", ad + "-denetimler", etkili > 0 || ad.equals("Cihaz") || ad.equals("Bulut") || ad.equals("Google Drive"), "etkili", etkili, "etkisiz", etkisiz, "degisenAyar", farklar(sayfaBasi, son).size());
        // Çık, gir: ayarlar duruyor mu? Ekran her seferinde sayfanın en başından karşılaştırılır.
        s.geri(); bekle(600);
        sayfaAc(ad); bekle(500); s.durul(2000);
        int[] g1 = pencere();
        s.denetle("ayarlar", ad + "-cikip-girince-korunuyor", farklar(son, oku()).isEmpty());
        // Kapat, yeniden aç: hem dosya hem ekran aynı mı?
        s.baslat(true);
        kitaplikBekle(15000);
        bekle(1200);
        List<String> kalan = farklar(son, oku());
        sayfaAc(ad); bekle(500); s.durul(2000);
        double f2 = Surucu.fark(g1, pencere());
        // Denetim ilk bakışa göre karar verir; tutmadıysa ekranın sonradan aynı olup olmadığı (geç okunan resim) ve kaç ms sürdüğü ayrıca yazılır.
        if (f2 >= 1.5) {
            long bas = android.os.SystemClock.uptimeMillis(), gec = 0;
            double f3 = f2;
            while (f3 >= 1.5 && gec < 20000) { bekle(300); f3 = Surucu.fark(g1, pencere()); gec = android.os.SystemClock.uptimeMillis() - bas; }
            s.not(ad + "-ekran-sonradan-ayni", (f3 < 1.5 ? "evet, " : "hayır, ") + gec + " ms");
        }
        s.denetle("ayarlar", ad + "-yeniden-acinca-ayni", kalan.isEmpty() && f2 < 1.5, "ekranFarki", f2, "farklar", String.join(" | ", kalan));
        // Sıfırla: onaylayınca bu sayfanın ayarları ilk hâline döner.
        // Cihaz sayfasında başta değil, sayfanın altında bir satırdır.
        if (ad.equals("Cihaz")) for (int i = 0; i < 4 && !s.var("Bu Sayfayı Sıfırla"); i++) { Surucu.Dugum k = kayan(); if (k == null) break; s.kaydir(k.x(), k.r.top + k.r.height() * .8f, k.x(), k.r.top + k.r.height() * .35f, 400); bekle(900); }
        if (s.var("Sıfırla") && !farklar(sayfaBasi, son).isEmpty()) {
            TreeMap<String, String> once = oku();
            s.dokunAd(s.var("Bu Sayfayı Sıfırla") ? "Bu Sayfayı Sıfırla" : "Sıfırla", 1000); bekle(800);
            // Onay penceresi büyüyerek gelir: durunca "Vazgeç"in yanındaki "Sıfırla"ya basılır.
            bekle(700); s.durul(2000);
            // Yavaş işçide pencerenin çizilmesi 5 sn'yi bulabiliyor: gelene dek beklenir, basılamadıysa "basilamadi" diye yazılır.
            long gelme = android.os.SystemClock.uptimeMillis();
            Surucu.Dugum on = null, vaz = s.bekle("Vazgeç", 15000);
            gelme = android.os.SystemClock.uptimeMillis() - gelme;
            if (vaz != null) for (Surucu.Dugum x : s.ekran()) if (x.isim().equals("Sıfırla") && Math.abs(x.y() - vaz.y()) < 40) on = x;
            if (on != null) s.dokun(on.x(), on.y());
            bekle(2000);
            TreeMap<String, String> sifir = oku();
            s.denetle("ayarlar", ad + "-sifirla", on != null && !farklar(once, sifir).isEmpty(), "dugme", on == null ? "basilamadi" : "basildi", "pencereMs", gelme, "sifirlanan", farklar(once, sifir).size(), "ilkHaldenFarkli", String.join(" | ", farklar(sayfaBasi, sifir)));
        }
    }

    /** Ayar penceresinin içi: arkadaki kitaplık karşılaştırmaya girmesin. */
    private int[] pencere() {
        android.graphics.Bitmap b = s.tamResim();
        if (b == null) return new int[0];
        int x0 = (int) (b.getWidth() * .16f), x1 = (int) (b.getWidth() * .84f), y0 = (int) (b.getHeight() * .13f), y1 = (int) (b.getHeight() * .85f);
        android.graphics.Bitmap k = android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createBitmap(b, x0, y0, x1 - x0, y1 - y0), 120, 200, true);
        int[] p = new int[120 * 200];
        k.getPixels(p, 0, 120, 0, 0, 120, 200);
        return p;
    }

    private boolean yerinde(String ad, List<Surucu.Dugum> once) {
        List<Surucu.Dugum> l = s.ekran();
        int ortak = 0, say = 0;
        for (Surucu.Dugum d : once) if (!d.isim().isEmpty()) { say++; for (Surucu.Dugum e : l) if (e.isim().equals(d.isim()) && Math.abs(e.r.left - d.r.left) < 60) { ortak++; break; } }
        return say == 0 || ortak > say * .6;
    }

    private int kaydiMi(List<Surucu.Dugum> a, List<Surucu.Dugum> b) {
        TreeMap<Integer, Integer> oy = new TreeMap<>();
        for (Surucu.Dugum x : a) if (!x.isim().isEmpty()) for (Surucu.Dugum y : b) if (x.isim().equals(y.isim()) && x.r.left == y.r.left && x.r.height() == y.r.height() && x.r.top != y.r.top) oy.merge(x.r.top - y.r.top, 1, Integer::sum);
        int en = 0, kac = 0;
        for (java.util.Map.Entry<Integer, Integer> e : oy.entrySet()) if (e.getValue() > kac) { kac = e.getValue(); en = e.getKey(); }
        return kac >= 2 ? en : 0;
    }

    private void kaydirToplam(int px) {
        int yapilan = 0;
        for (int i = 0; i < 9 && yapilan < px - 30; i++) {
            Surucu.Dugum k = kayan();
            if (k == null) return;
            List<Surucu.Dugum> once = s.ekran();
            s.yol(new float[][]{{k.r.left + 6, k.r.top + k.r.height() * .8f}, {k.r.left + 6, k.r.top + k.r.height() * .35f}}, 500, Surucu.PARMAK, 250);
            bekle(500);
            int d = kaydiMi(once, s.ekran());
            if (d == 0) return;
            yapilan += d;
        }
    }

    void kos(String hangi) {
        hazirla("Kucuk0", "Kucuk1");
        s.not("ayarlar-ilk", new JSONObject(oku()));
        for (String p : hangi.equals("hepsi") ? SAYFA : hangi.split(",")) sayfaGez(p.replace('_', ' '));
        s.not("ayarlar-son", new JSONObject(oku()));
    }

    /** 100 kez gir çık, hızlı sayfa değiştirme, değişirken ekran kapatma ve arka plan. */
    void dayanik() {
        hazirla("Kucuk0");
        List<Double> ac = new ArrayList<>(), kap = new ArrayList<>(), ui = new ArrayList<>();
        s.not("bellek-bas", s.bellek());
        int yutulan = 0;
        for (int i = 0; i < 100; i++) {
            if (!s.dokunAd("Sol menüyü aç", 3000)) { kitapligaDon(); continue; }
            Surucu.Dugum d = s.bekle("Ayarlar", 2500);
            if (d == null) {
                // Az önce kapanan pencere daha solarken gelen dokunuş ona gider: sayılır, bir kez yinelenir.
                yutulan++;
                s.dokunAd("Sol menüyü aç", 2000);
                d = s.bekle("Ayarlar", 2500);
            }
            // Menü kayarken satırın yeri değişir: durduğu yerden dokunulur.
            bekle(450);
            d = s.bul("Ayarlar");
            if (i % 4 == 0) s.kareSifirla();
            long t = simdi();
            if (d != null) s.dokun(d.x(), d.y());
            if (s.bekle("Görünüm ve araçlar", 4000) == null) { s.denetle("ayar-dayanik", "acilmadi-" + i, false); kitapligaDon(); continue; }
            ac.add((double) (simdi() - t));
            if (i % 4 == 0) { bekle(350); ui.add(s.kareOku().uiEn); }
            t = simdi();
            s.geri();
            if (!s.yokOlana("Görünüm ve araçlar", 4000)) { s.denetle("ayar-dayanik", "kapanmadi-" + i, false); kitapligaDon(); continue; }
            kap.add((double) (simdi() - t));
            // Çift turlarda hemen, tek turlarda pencere tam kapandıktan sonra devam edilir.
            bekle(i % 2 == 0 ? 100 : 700);
            if (!kitaplikta()) kitapligaDon();
        }
        s.yaz(Surucu.j("tur", "ayar100", "kapanirkenYutulanDokunus", yutulan, "acma", seri(ac), "kapama", seri(kap), "uiAcma", seri(ui), "bellek", s.bellek()));
        s.denetle("ayar-dayanik", "100-gir-cik", ac.size() >= 98 && s.ayakta("ayar100"), "tamamlanan", ac.size());
        s.denetle("ayar-dayanik", "yavaslamiyor", sonCeyrek(ac, true) < sonCeyrek(ac, false) * 1.3 + 50, "ilk", sonCeyrek(ac, false), "son", sonCeyrek(ac, true));
        // Sayfalar arasında hızlı geçiş.
        ayarlaraGit();
        for (int tur = 0; tur < 5; tur++) for (String p : SAYFA) { s.dokunAd(p, 1200); bekle(r.nextInt(160)); s.geri(); bekle(r.nextInt(120)); if (!s.var("Görünüm ve araçlar")) ayarlaraGit(); }
        s.denetle("ayar-dayanik", "hizli-sayfa-gecisi", s.ayakta("hizli") && ayarlaraGit());
        // Değiştir ve hemen: ekranı kapat, arka plana al, uygulamayı öldür.
        String[] nasil = {"ekran-kapat", "arka-plan", "oldur-hemen", "oldur-600ms"};
        for (String n : nasil) for (int k = 0; k < 3; k++) {
            sayfaAc("Dokunma ve tuşlar");
            TreeMap<String, String> once = oku();
            Surucu.Dugum d = s.bekle("Ses tuşları sayfa çevirsin", 2000);
            for (int i = 0; d == null && i < 4; i++) { Surucu.Dugum a = kayan(); if (a == null) { bekle(500); continue; } s.kaydir(a.x(), a.r.bottom - 200, a.x(), a.r.top + 200, 300); bekle(600); d = s.bul("Ses tuşları sayfa çevirsin"); }
            if (d == null) { s.not("ses-tusu-satiri-yok", n); break; }
            s.dokun(d.r.left + 120, d.y());
            if (n.equals("ekran-kapat")) { s.tus(KeyEvent.KEYCODE_SLEEP); bekle(1200); s.tus(KeyEvent.KEYCODE_WAKEUP); s.sh("wm dismiss-keyguard"); bekle(900); }
            else if (n.equals("arka-plan")) { s.tus(KeyEvent.KEYCODE_HOME); bekle(1000); s.baslat(false); bekle(700); }
            else { bekle(n.endsWith("ms") ? 600 : 30); s.baslat(true); kitaplikBekle(15000); bekle(900); }
            List<String> f = farklar(once, oku());
            s.denetle("ayar-dayanik", n + "-ayar-korundu-" + k, f.stream().anyMatch(x -> x.contains("volume_keys")), "degisen", String.join(" | ", f));
        }
    }
}
