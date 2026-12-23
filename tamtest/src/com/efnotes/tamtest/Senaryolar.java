package com.efnotes.tamtest;

import android.os.Bundle;

final class Senaryolar {
    private Senaryolar() { }

    static void kos(Surucu s, String is, Bundle a) throws Exception {
        switch (is) {
            case "kesif": Kesif.kos(s); break;
            case "ackapa": new AcKapa(s).kos(Integer.parseInt(a.getString("tur", "1000"))); break;
            case "kesinti": new AcKapa(s).kesinti(); break;
            case "ayarlar": new Ayarlar(s).kos(a.getString("sayfa", "hepsi")); break;
            case "ayardayanik": new Ayarlar(s).dayanik(); break;
            case "senaryo": new Karisik(s).senaryo(Integer.parseInt(a.getString("tur", "100"))); break;
            case "rastgele": new Karisik(s).rastgele(Long.parseLong(a.getString("tohum", "1")), Integer.parseInt(a.getString("adim", "1500"))); break;
            case "kayip": new Veri(s).kayip(); break;
            case "arkaplan": new Veri(s).arkaPlan(); break;
            case "acilis": new Veri(s).acilis(); break;
            case "buyuk": new Veri(s).buyuk(); break;
            case "film": new Veri(s).film(); break;
            case "araclar": new Araclar(s).kos(); break;
            case "sayfalar": new Araclar(s).sayfalar(); break;
            case "menudefter": new Menuler(s).defter(); break;
            case "menukitaplik": new Menuler(s).kitaplik(); break;
            case "etki": new Etki(s).kos(); break;
            case "kitaplik": new Kitaplik(s).kos(); break;
            case "navigasyon": new Navigasyon(s).kos(); break;
            case "profil": new Profil(s).kos(Integer.parseInt(a.getString("dakika", "25"))); break;
            default: throw new IllegalArgumentException("Bilinmeyen senaryo: " + is);
        }
    }
}
