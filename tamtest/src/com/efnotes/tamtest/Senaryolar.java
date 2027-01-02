package com.efnotes.tamtest;

import android.os.Bundle;

final class Senaryolar {
    private Senaryolar() { }

    static void kos(Surucu s, String is, Bundle a) throws Exception {
        // Kalemin canlı katmanı emülatörde yalnız prova hâlinde açılır (bkz. GlWetPad): istenirse her senaryo onunla koşar.
        if ("var".equals(a.getString("canli", ""))) s.sh("su 0 setprop log.tag.xnotes.pad VERBOSE");
        switch (is) {
            case "kesif": Kesif.kos(s); break;
            case "ackapa": new AcKapa(s).kos(Integer.parseInt(a.getString("tur", "1000"))); break;
            case "kesinti": new AcKapa(s).kesinti(); break;
            case "ayarlar": new Ayarlar(s).kos(a.getString("sayfa", "hepsi")); break;
            case "ayardayanik": new Ayarlar(s).dayanik(); break;
            case "senaryo": { Karisik k = new Karisik(s); k.r = new java.util.Random(Long.parseLong(a.getString("tohum", "7"))); k.senaryo(Integer.parseInt(a.getString("tur", "100"))); break; }
            case "ek": new Ek(s).kos(); break;
            case "ek-kenar": new Ek(s).kenar(); break;
            case "pencere": new Pencere(s).kos(); break;
            case "duzeltme": new Duzeltme(s).kos(); break;
            case "ekkanit": new Ek(s).kanit(); break;
            case "ilksurukleme": new Ek(s).ilkSurukleme(); break;
            case "rafsoguk": new Kanit(s).rafSoguk(); break;
            case "baskakitap": new Kanit(s).baskaKitap(); break;
            case "oturum": new Kanit(s).oturum(); break;
            case "raf": new Kanit(s).raf(); break;
            case "gecis": new Gecis(s).kos(a.getString("bolum", "hepsi")); break;
            case "yeniraf": new Raf(s).kos(a.getString("bolum", "menu gorunum klasor secim kapak ajanda")); break;
            case "kanit": new Kanit(s).kos(); break;
            case "gerial": new Karisik(s).geriAl(); break;
            case "sikirastgele": { Karisik k = new Karisik(s); k.siki = true; k.rastgele(Long.parseLong(a.getString("tohum", "5")), Integer.parseInt(a.getString("adim", "120"))); break; }
            case "rastgele": new Karisik(s).rastgele(Long.parseLong(a.getString("tohum", "1")), Integer.parseInt(a.getString("adim", "1500"))); break;
            case "kayip": new Veri(s).kayip(); break;
            case "yarimkayit": new Veri(s).yarimKayit(); break;
            case "arkaplan": new Veri(s).arkaPlan(); break;
            case "acilis": new Veri(s).acilis(); break;
            case "buyuk": new Veri(s).buyuk(); break;
            case "temel": { Temel t = new Temel(s); t.suslu = "var".equals(a.getString("sus", "yok")); t.kisa = "var".equals(a.getString("kisa", "yok")); t.yalnizSticker = "sticker".equals(a.getString("yalniz", "")); t.yalnizAcma = "acma".equals(a.getString("yalniz", "")); t.yalnizIz = "iz".equals(a.getString("yalniz", "")); t.kos("var".equals(a.getString("hepsi", "yok"))); break; }
            case "foto": new Foto(s).kos(); break;
            case "yazi": new Yazi(s).kos(); break;
            case "yazitus": new Yazi(s).tusDenemesi(); break;
            case "ilktus": new Yazi(s).ilkTus(a.getString("bolum", "metin")); break;
            case "metinkayit": new Yazi(s).kayitHizi(); break;
            case "resimsayfa": new ResimSayfa(s).kos(); break;
            case "onmadde": new OnMadde(s).kos(a.getString("bolum", "hepsi")); break;
            case "cekme": if (a.getString("bolum", "").equals("hizli")) new Cekme(s).hizli(Integer.parseInt(a.getString("adim", "16"))); else new Cekme(s).kos(); break;
            case "notlar": new Notlar(s).kos(a.getString("bolum", "hepsi")); break;
            case "kalemler": new Kalemler(s).kos(a.getString("bolum", "hepsi")); break;
            case "tasarim": new Tasarim(s).kos(a.getString("bolum", "hepsi")); break;
            case "fotoagir": new Foto(s).agir(); break;
            case "film": new Veri(s).film(); break;
            case "araclar": new Araclar(s).kos(); break;
            case "sayfalar": new Araclar(s).sayfalar(); break;
            case "menudefter": new Menuler(s).defter(); break;
            case "solmenu": new Menuler(s).solMenu(Integer.parseInt(a.getString("tur", "100"))); break;
            case "menukitaplik": new Menuler(s).kitaplik(); break;
            case "etki": new Etki(s).kos(); break;
            case "masa": new Masa(s).kos(); break;
            case "secim": new Secim(s).kos(!"yok".equals(a.getString("iz", "var"))); break;
            case "kitaplik": new Kitaplik(s).kos(); break;
            case "navigasyon": new Navigasyon(s).kos(); break;
            case "profil": new Profil(s).kos(Integer.parseInt(a.getString("dakika", "25"))); break;
            case "canli": new Canli(s).kos(); break;
            case "altdefter": new Alt(s).defterici(); break;
            case "altkitaplik": new Alt(s).kitaplikici(); break;
            case "pencereyeri": pencereYeri(s); break;
            case "altayar": new Alt(s).ayarSayfalari(); break;
            case "deneme": deneme(s); break;
            case "denetim": new Denetim(s).kos(a.getString("bolum", ""), a); break;
            case "vitrin": new Vitrin(s).kos(a.getString("bolum", "hepsi")); break;
            case "kisisel": new Kisisel(s).kos(a.getString("bolum", "hepsi")); break;
            case "tur": new Tur(s).kos(a.getString("bolum", "hepsi")); break;
            case "dev": new Denetim(s).kos("dev", a); break;
            default: throw new IllegalArgumentException("Bilinmeyen senaryo: " + is);
        }
    }

    /** Pencereleri açan düğmelerin yerleri: olc_pencere.py sürücüsüz, yalnız bu noktalara dokunarak ölçer. */
    private static void pencereYeri(Surucu s) {
        Ortak o = new Ortak(s);
        o.hazirla("Kucuk0", "Kucuk1", "Kucuk2");
        Surucu.Dugum y = s.bekle("Yeni", 4000);
        if (y == null) return;
        s.yaz(Surucu.j("tur", "yer", "ad", "Yeni", "x", y.x(), "y", y.y()));
        s.dokun(y.x(), y.y());
        Ortak.bekle(1500);
        for (String ad : new String[]{"Yeni defter", "Ajanda", "Günlük"}) {
            Surucu.Dugum d = s.bekle(ad, 3000);
            if (d != null) s.yaz(Surucu.j("tur", "yer", "ad", ad, "x", d.x(), "y", d.y()));
        }
        s.geri();
        Ortak.bekle(900);
    }

    /** Emülatör ayarının kararlı olup olmadığını gösteren kısa tur: açılış, resim, çevirme, yazma, menü. */
    private static void deneme(Surucu s) {
        s.not("adim", "ilk-acilis");
        s.baslat(true);
        for (int i = 0; i < 20; i++) { s.resim("ilk-" + i); Ortak.bekle(100); }
        s.not("adim", "resimler-tamam");
        Ortak o = new Ortak(s);
        o.hazirla("Kucuk0", "Kucuk1");
        s.dok("kitaplik");
        s.not("adim", "hazir");
        for (int t = 0; t < 12; t++) {
            String k = t % 2 == 0 ? "Kucuk0" : "Kucuk1";
            s.not("adim", "tur-" + t + " acma " + o.ac(k));
            Ortak.bekle(1200);
            if (t < 2) s.dok("defter-" + t);
            for (int i = 0; i < 4; i++) { s.kareSifirla(); o.ileri(); Ortak.bekle(900); s.not("cevirme", s.kareOku().json()); }
            o.yakin(); Ortak.bekle(500); if (t < 2) s.dok("yakin-" + t); o.uzak(); Ortak.bekle(600);
            s.dokunAd("Kalem", 1000); Ortak.bekle(400);
            if (t < 2) s.dok("kalem-" + t);
            o.yaz(3, o.w * .1f, o.h * .4f);
            Ortak.bekle(500);
            if (t < 2) s.dok("yazildi-" + t);
            s.not("adim", "kapama " + o.kapat());
            Ortak.bekle(800);
            if (!o.kitaplikta()) { s.dok("kitaplik-degil-" + t); o.kitapligaDon(); }
        }
        s.not("bellek", s.bellek());
    }
}
