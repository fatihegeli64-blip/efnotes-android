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
    static final String[] SAYFA = {"Görünüm", "Araç çubuğu", "Kalem", "Dokunma ve tuşlar", "Defterler", "Yeni defterler", "Metin ve kod", "Kütüphane ve dosyalar", "Bulut", "Cihaz"};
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
        if (d == null) return false;
        s.dokun(d.x(), d.y());
        return true;
    }

    Surucu.Dugum kayan() {
        Surucu.Dugum en = null;
        for (Surucu.Dugum d : s.hepsi(x -> x.kayar)) if (en == null || (long) d.r.width() * d.r.height() > (long) en.r.width() * en.r.height()) en = d;
        return en;
    }

    private boolean aday(Surucu.Dugum d, Surucu.Dugum alan) {
        if (!d.tik && !d.sinif.endsWith("SeekBar")) return false;
        if (!d.acik) return false;
        if (alan != null && (d.r.top < alan.r.top || d.r.bottom > alan.r.bottom || d.r.left < alan.r.left || d.r.right > alan.r.right)) return false;
        for (String a : ATLA) if (Surucu.uyar(d, a) || d.yazi.startsWith(a)) return false;
        return true;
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
                List<Surucu.Dugum> l = s.ekran();
                for (Surucu.Dugum d : l) {
                    if (!aday(d, alan)) continue;
                    String kim = (d.isim().isEmpty() ? d.sinif.replaceAll(".*\\.", "") : d.isim()) + "@" + Math.round((d.r.centerY() + kayma) / 14f) + "," + d.r.left / 20;
                    if (!yapilan.add(kim)) continue;
                    yeni = true;
                    TreeMap<String, String> once = oku();
                    int[] res = s.kucuk(48, 80);
                    if (d.sinif.endsWith("SeekBar")) s.dokun(d.r.left + d.r.width() * .72f, d.y()); else s.dokun(d.x(), d.y());
                    bekle(750);
                    TreeMap<String, String> sonra = oku();
                    List<String> f = farklar(once, sonra);
                    double gor = Surucu.fark(res, s.kucuk(48, 80));
                    String secenek = "";
                    if (f.isEmpty()) {
                        // Bir liste ya da pencere açıldıysa ondan başka bir seçenek seçilir.
                        List<Surucu.Dugum> yl = s.ekran();
                        List<Surucu.Dugum> sec = new ArrayList<>();
                        for (Surucu.Dugum y : yl) if (y.tik && y.acik && y.r.height() > 40 && l.stream().noneMatch(e -> e.isim().equals(y.isim()) && e.r.equals(y.r))) sec.add(y);
                        if (sec.size() > 0 && Surucu.bul(yl, "Sıfırla") != null && Surucu.bul(yl, "Vazgeç") != null) { s.dokunAd("Vazgeç", 500); bekle(400); secenek = "onay sordu, vazgecildi"; }
                        else if (sec.size() > 1) {
                            Surucu.Dugum y = sec.get(Math.min(sec.size() - 1, 1));
                            secenek = y.isim();
                            s.dokun(y.x(), y.y());
                            bekle(750);
                            f = farklar(once, oku());
                            if (f.isEmpty() && kayan() != null && s.ekran().size() < yl.size() - 1) { }
                        }
                    }
                    boolean etki = !f.isEmpty();
                    if (etki) etkili++; else etkisiz++;
                    s.yaz(Surucu.j("tur", "ayar", "sayfa", ad, "denetim", d.isim(), "sinif", d.sinif.replaceAll(".*\\.", ""), "secenek", secenek, "degisen", String.join(" | ", f), "ekranFarki", gor));
                    s.ayakta("ayar-" + ad);
                    // Başka bir sayfaya ya da pencereye geçildiyse geri dönülür.
                    if (!yerinde(ad, l)) { s.not("ayar-alt-pencere", ad + " / " + d.isim()); s.resim("alt-" + ad + "-" + d.isim()); s.geri(); bekle(600); if (!yerinde(ad, l)) { if (!sayfaAc(ad)) return; kaydirToplam(kayma); } }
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
        TreeMap<String, String> son = oku();
        s.denetle("ayarlar", ad + "-denetimler", etkili > 0 || ad.equals("Cihaz") || ad.equals("Bulut"), "etkili", etkili, "etkisiz", etkisiz, "degisenAyar", farklar(sayfaBasi, son).size());
        // Çık, gir: ekran aynı mı?
        while (kaydirBasa()) { }
        int[] g1 = s.kucuk(48, 80);
        s.geri();
        bekle(500);
        sayfaAc(ad);
        bekle(400);
        double f1 = Surucu.fark(g1, s.kucuk(48, 80));
        s.denetle("ayarlar", ad + "-cikip-girince-ayni", farklar(son, oku()).isEmpty() && f1 < 1.2, "ekranFarki", f1);
        // Kapat, yeniden aç: hem dosya hem ekran aynı mı?
        s.baslat(true);
        kitaplikBekle(15000);
        bekle(1200);
        List<String> kalan = farklar(son, oku());
        sayfaAc(ad);
        bekle(400);
        double f2 = Surucu.fark(g1, s.kucuk(48, 80));
        s.denetle("ayarlar", ad + "-yeniden-acinca-ayni", kalan.isEmpty() && f2 < 1.2, "ekranFarki", f2, "farklar", String.join(" | ", kalan));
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

    private boolean kaydirBasa() {
        Surucu.Dugum k = kayan();
        if (k == null) return false;
        List<Surucu.Dugum> once = s.ekran();
        s.yol(new float[][]{{k.r.left + 6, k.r.top + k.r.height() * .25f}, {k.r.left + 6, k.r.top + k.r.height() * .85f}}, 260, Surucu.PARMAK, 60);
        bekle(500);
        return kaydiMi(once, s.ekran()) != 0;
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
        for (int i = 0; i < 100; i++) {
            if (!s.dokunAd("Sol menüyü aç", 3000)) { kitapligaDon(); continue; }
            Surucu.Dugum d = s.bekle("Ayarlar", 2500);
            bekle(350);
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
            bekle(150);
            if (!kitaplikta()) kitapligaDon();
        }
        s.yaz(Surucu.j("tur", "ayar100", "acma", seri(ac), "kapama", seri(kap), "uiAcma", seri(ui), "bellek", s.bellek()));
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
