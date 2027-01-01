package com.efnotes.tamtest;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.MotionEvent;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/** README'nin resimleri: örnek defterlerle (tamtest/vitrin) ekranlar tam boyda çekilir. Ölçmez, denetlemez. */
final class Vitrin extends Ortak {
    private final Kitaplik kit;
    private final Araclar arac;

    Vitrin(Surucu s) { super(s); kit = new Kitaplik(s); arac = new Araclar(s); }

    private void bolum(String hangi, String ad, Runnable r) {
        if (!hangi.equals("hepsi") && !(" " + hangi.replace(',', ' ') + " ").contains(" " + ad + " ")) return;
        try { r.run(); } catch (RuntimeException e) { s.not("vitrin-hata-" + ad, android.util.Log.getStackTraceString(e)); }
        s.dok("son-" + ad);
        s.not("ayakta-" + ad, s.ayakta(ad));
    }

    /** Ekranın kendi boyunda, az sıkıştırılmış resmi. */
    void cek(String ad) {
        Bitmap b = s.tamResim();
        for (int i = 0; i < 5 && b == null; i++) { bekle(900); b = s.tamResim(); }
        if (b == null) { s.not("resim-yok", ad); return; }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 94, o);
        b.recycle();
        s.dosya("tam-" + ad + ".jpg", o.toByteArray());
    }

    private boolean dokun(String ad) { boolean v = s.dokunAd(ad, 2500); bekle(700); return v; }

    boolean pencerede(String ad) {
        if (s.bekle(ad, 6000) == null) { s.not("bulunamadi", ad); return false; }
        bekle(600);
        Surucu.Dugum e = s.sonuncu(ad);
        s.dokun(e.x(), e.y()); bekle(800);
        return true;
    }

    void menuKapat() { for (int i = 0; i < 5 && s.menuAcik() && defterde(); i++) { s.geri(); bekle(500); } }

    void ayar(Object... kv) { ayarYaz(kv); s.baslat(true); kitaplikBekle(15000); bekle(900); s.durul(3000); }

    /** Resimler Gül renginde ve camsız çekilir. */
    void gul() { ayar("material_mode", "dual", "material_seed", "#e0457b", "material_dual_seed", "#e0457b", "liquid_glass", false); }

    void kur() {
        hazirla("Orman", "Kitaplar", "Fizik", "Tarifler", "Astronomi", "Müzik", "Gezi", "Botanik");
        s.sh("am force-stop " + Surucu.PKT);
        String st = "/data/user/0/" + Surucu.PKT + "/files/stamps";
        s.sh("su 0 mkdir -p " + st);
        s.sh("su 0 cp -r /data/local/tmp/veri/sticker/. " + st + "/");
        String kim = s.sh("su 0 stat -c %u /data/user/0/" + Surucu.PKT + "/files").trim();
        s.sh("su 0 chown -R " + kim + ":" + kim + " " + st);
        s.sh("su 0 restorecon -R " + st);
        s.baslat(true); kitaplikBekle(15000); s.durul(4000);
    }

    private void galeriye(String ad) {
        try {
            byte[] f = s.shHam("cat /data/local/tmp/veri/" + ad);
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, ad);
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            Uri u = s.kendisi.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream o = s.kendisi.getContentResolver().openOutputStream(u)) { o.write(f); }
            bekle(2500);
        } catch (Exception e) { s.not("resim-konamadi", e.toString()); }
    }

    void kos(String b) {
        kur();
        bolum(b, "klasor", this::klasorler);
        bolum(b, "ajanda", this::ajanda);
        bolum(b, "defter", this::defter);
        bolum(b, "sticker", this::sticker);
        bolum(b, "not", this::not);
        bolum(b, "panel", this::panelci);
        bolum(b, "pencere", this::pencereler);
        bolum(b, "gorunum", this::gorunum);
        bolum(b, "koyu", this::koyu);
        bolum(b, "raf", this::raf);
        bolum(b, "yatay", this::yatay);
        bolum(b, "kalemler", this::kalemler);
        bolum(b, "pano", this::pano);
        bolum(b, "pdf", this::pdf);
        bolum(b, "cubuk", this::cubuk);
        bolum(b, "cubukek", this::cubukEk);
        bolum(b, "pencere2", this::defterici2);
    }

    // ---- araç çubuğu: dört kenarda, kalem ve araç seçiliyken, menüsü açıkken, katlanmışken ----

    /** Çubukta [ad]'a basar; yan çubukta kaydırma aranmaz. */
    private boolean bas(String ad, boolean yatik) {
        Surucu.Dugum d = yatik ? s.cubukta(ad) : s.bekle(ad, 1500);
        if (d == null) { s.not("arac-yok", ad); return false; }
        s.dokun(d.x(), d.y()); bekle(1100);
        return true;
    }

    private void cubukla(String on, Object... a) {
        ayar(a);
        ac("Fizik"); bekle(1500); panel(false); ileri(); bekle(3000);
        boolean ust = on.startsWith("top");
        bas("Tükenmez kalem", ust); menuKapat(); bekle(900); cek(on + "-kalem"); s.dok(on);
        if (bas("Silgi", ust)) { menuKapat(); bekle(700); cek(on + "-silgi"); }
        if (bas("Kement", ust)) { bekle(500); cek(on + "-kement"); }
        bas("Tükenmez kalem", ust); menuKapat();
        if (bas("Tükenmez kalem", ust)) { cek(on + "-kalem-menu"); menuKapat(); }
        if (bas("Sticker", ust)) { cek(on + "-sticker-menu"); menuKapat(); }
    }

    private void katli(String on, boolean yatik) {
        for (String t : new String[]{"Tükenmez kalem", "Kement"}) {
            bas(t, yatik); menuKapat();
            if (!bas("Gizle", yatik)) return;
            bekle(900); cek(on + "-katli-" + (t.equals("Kement") ? "kement" : "kalem")); s.dok(on + "-katli");
            Surucu.Dugum k = s.bekle("Araç çubuğunu göster", 2000);
            if (k != null) s.dokun(k.x(), k.y()); else s.not("kapsul-yok", on);
            bekle(1200);
        }
    }

    private void cubuk() {
        for (String k : new String[]{"top", "bottom", "left", "right"}) {
            cubukla(k, "toolbar_position", k, "toolbar_floating", true, "toolbar_size", "regular", "liquid_glass", false);
            if (k.equals("top")) {
                for (String t : new String[]{"Sayfalar", "Şekil", "Bant", "Cetvel", "Seç", "Sticker", "Defter ayarları"}) {
                    // Açık cetvelin kendi çubuğu menü sanılıp geri tuşuyla defterden çıkılmasın.
                    bas(t, true); cek("secili-" + t); if (t.equals("Cetvel")) bas(t, true); else menuKapat(); if (t.equals("Sayfalar")) panel(false);
                    if (!defterde()) { s.not("defterden-cikildi", t); kitapligaDon(); ac("Fizik"); bekle(1500); panel(false); ileri(); bekle(2500); }
                }
                s.cubukta("Ara"); bekle(600); cek("top-son");
            }
            if (!defterde()) { s.not("defterden-cikildi", k); kitapligaDon(); ac("Fizik"); bekle(1500); panel(false); ileri(); bekle(2500); }
            katli(k, k.equals("top"));
            kapat();
        }
    }

    private void cubukEk() {
        for (String b : new String[]{"compact", "comfortable"}) { cubukla("top-" + b, "toolbar_position", "top", "toolbar_floating", true, "toolbar_size", b, "liquid_glass", false); kapat(); }
        cubukla("top-sabit", "toolbar_position", "top", "toolbar_floating", false, "toolbar_size", "regular"); kapat();
        cubukla("top-koyu", "toolbar_floating", true, "ui_appearance", "dark"); katli("top-koyu", true); kapat();
        cubukla("top-cam", "ui_appearance", "light", "liquid_glass", true); katli("top-cam", true); kapat();
        cubukla("top-keskin", "liquid_glass", false, "corner_style", "sharp"); kapat();
        cubukla("top-yuvarlak", "corner_style", "soft"); kapat();
        ayar("corner_style", "rounded");
        new Tasarim(s).tuvalAc(); bekle(2500); cek("tuval"); s.dok("tuval");
        bas("Kement", true); cek("tuval-kement"); katli("tuval", true); kitapligaDon();
    }

    /** Defterin içinden açılan bütün pencereler: araçlar, ayar sayfaları, yan panelin sekmeleri, arama. */
    private void defterici2() {
        ayar("desk_style", "plain"); gul();
        botanik(); ileri(); bekle(3000);
        for (String t : new String[]{"Tükenmez kalem", "Silgi", "Fosforlu kalem", "Bant", "Şekil", "Metin", "Not", "Sticker", "Ekle", "İşaret"}) {
            for (int i = 0; i < 2 && !s.menuAcik(); i++) if (!bas(t, true)) break;
            bekle(900); cek("arac-" + t); s.dok("arac-" + t); menuKapat();
        }
        new Araclar(s).sec("Kalem");
        for (String t : new String[]{"", "Kâğıt", "Kenar boşluğu", "Sayfa görünümü", "Sayfa ekle"}) {
            if (!bas("Defter ayarları", true)) break;
            if (!t.isEmpty()) { dokun(t); bekle(900); }
            cek("ayarlar-" + t); s.dok("ayarlar-" + t); menuKapat();
        }
        panel(true); bekle(1500);
        for (String t : new String[]{"Yer imleri", "İçindekiler"}) { sekme(t); bekle(700); cek("panel-" + t); s.dok("panel-" + t); }
        s.dokunAd("Bu sayfaya başlık ekle", 1500); bekle(1200); cek("baslik-penceresi"); s.geri(); bekle(900);
        if (s.menuAcik()) menuKapat();
        if (bas("Ara", true)) {
            bekle(900); Surucu.Dugum y = s.bekle(l -> { for (Surucu.Dugum x : l) if (x.yazilir) return x; return null; }, 3000);
            if (y != null) { s.yaziGir(y, "a"); bekle(2500); }
            cek("arama"); s.dok("arama"); s.dokunAd("Aramayı kapat", 1500); bekle(700);
        }
        panel(false); kapat();
    }

    // ---- kütüphane ----

    private void klasorler() {
        String[][] k = {{"Dersler", "Mavi"}, {"Projeler", "Turuncu"}, {"Arşiv", "Yeşil"}};
        for (String[] x : k) {
            for (int i = 0; i < 3 && !s.sh("ls " + Defter.KLASOR).contains(x[0]); i++) {
                kitapligaDon(); yeni("Yeni klasör"); bekle(1200);
                kit.adYaz(x[0]); dokun(x[1]); if (i == 0) cek("klasor-" + x[0]); pencerede("Oluştur"); bekle(3500);
            }
        }
        for (String[] x : new String[][]{{"Kimya", "Dersler"}, {"Tarih", "Dersler"}, {"Fikirler", "Projeler"}}) s.sh("cp /data/local/tmp/veri/" + x[0] + ".efnotes " + Defter.KLASOR + x[1] + "/" + x[0] + ".efnotes");
        s.baslat(true); kitaplikBekle(15000); s.durul(5000); bekle(2500);
        cek("kutuphane");
        for (int i = 0; i < 3 && !s.var("Yeni klasör"); i++) { s.dokunAd("Yeni", 3000); s.bekle("Yeni klasör", 3000); }
        bekle(900); cek("yeni-menusu"); s.geri(); bekle(1200);
        Surucu.Dugum d = kapak("Botanik");
        if (d != null) { s.uzunBas(d.x(), d.y() - (d.r.height() < 120 ? 150 : 0)); bekle(1500); cek("basili-tutma"); pencerede("Kapağı düzenle"); s.bekle("Bitti", 9000); bekle(3500); cek("kapagi-duzenle"); s.geri(); bekle(1200); }
        kitapligaDon();
    }

    private void pencereler() {
        kitapligaDon();
        for (String[] x : new String[][]{{"Yeni defter", "yeni-defter"}, {"Ajanda", "yeni-ajanda"}, {"Günlük", "yeni-gunluk"}}) {
            yeni(x[0]); s.bekle("Oluştur", 9000); bekle(3500); cek(x[1]); s.dok(x[1]);
            if (x[1].equals("yeni-defter")) { for (int i = 0; i < 3; i++) { s.kaydir(w / 2, h * .8f, w / 2, h * .45f, 500); bekle(1500); cek("yeni-defter-" + i); } }
            s.geri(); bekle(1200); kitapligaDon();
        }
    }

    private void raf() {
        kitapligaDon();
        for (String t : new String[]{"Liste", "Sütun", "Zaman", "Galeri"}) {
            s.dokunAd("Görünüm seçenekleri", 2500); s.bekle("Grupla", 2500); bekle(600); dokun(t); s.geri(); bekle(2500); cek("raf-" + t);
        }
    }

    // ---- hazır ajanda ve günlük ----

    /** Uygulamanın ürettiği hazır defterin sayfalarına ek-[tur].json'daki yazı, çizim ve stickerları koyar. */
    private void doldur(String tur) throws Exception {
        String dosya = null;
        for (String x : s.sh("ls " + Defter.KLASOR).split("\n")) if (x.trim().startsWith(tur) && x.trim().endsWith(".efnotes")) dosya = x.trim();
        if (dosya == null) { s.not("doldurulamadi", tur); return; }
        String nerede = dosya.replace(' ', '?');
        byte[] b = s.shHam("find " + Defter.KLASOR + " -maxdepth 1 -name " + nerede + " -exec cat {} +");
        LinkedHashMap<String, byte[]> ic = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(b))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] t = new byte[65536]; for (int n; (n = z.read(t)) > 0; ) o.write(t, 0, n); ic.put(e.getName(), o.toByteArray()); }
        }
        JSONObject m = new JSONObject(new String(ic.remove("manifest.json"), "UTF-8")), ek = new JSONObject(s.sh("cat /data/local/tmp/veri/ek-" + tur + ".json"));
        LinkedHashMap<String, String> adlar = new LinkedHashMap<>();
        for (Iterator<String> it = ek.keys(); it.hasNext(); ) {
            String no = it.next();
            JSONArray yeni = ek.getJSONArray(no), eski = m.getJSONArray("pages").getJSONObject(Integer.parseInt(no)).getJSONArray("items");
            for (int i = 0; i < yeni.length(); i++) {
                JSONObject o = yeni.getJSONObject(i);
                if (o.has("asset")) {
                    String a = o.getString("asset"), y = adlar.get(a);
                    if (y == null) { y = "assets/image-" + (900 + adlar.size()) + ".png"; adlar.put(a, y); ic.put(y, s.shHam("cat /data/local/tmp/veri/" + a)); }
                    o.put("asset", y);
                }
                eski.put(o);
            }
        }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(o)) {
            for (Map.Entry<String, byte[]> x : ic.entrySet()) {
                ZipEntry e = new ZipEntry(x.getKey());
                if (x.getKey().startsWith("assets/")) { CRC32 c = new CRC32(); c.update(x.getValue()); e.setMethod(ZipEntry.STORED); e.setSize(x.getValue().length); e.setCrc(c.getValue()); }
                z.putNextEntry(e); z.write(x.getValue()); z.closeEntry();
            }
            z.putNextEntry(new ZipEntry("manifest.json")); z.write(m.toString().getBytes("UTF-8")); z.closeEntry();
        }
        s.sh("am force-stop " + Surucu.PKT); bekle(800);
        java.io.File f = new java.io.File(s.kendisi.getExternalFilesDir(null), "dolu.bin");
        try (java.io.FileOutputStream y = new java.io.FileOutputStream(f)) { y.write(o.toByteArray()); }
        s.not("dolduruldu-" + tur, dosya + " " + b.length + " > " + o.size() + s.sh("find " + Defter.KLASOR + " -maxdepth 1 -name " + nerede + " -exec cp " + f + " {} ;"));
        s.baslat(true); kitaplikBekle(15000); s.durul(4000); bekle(1500);
        acik = null;
        String ad = dosya.substring(0, dosya.length() - 8);
        ac(ad); bekle(3000); s.not("acilan", ad);
    }

    private void sekme(String ad) {
        Surucu.Dugum x = s.bul(d -> d.r.top > 125 && d.r.left < 560 && Surucu.uyar(d, ad));
        if (x != null) { s.dokun(x.x(), x.y()); bekle(2500); }
    }

    private void ajanda() {
        for (String tur : new String[]{"Ajanda", "Günlük"}) {
            kitapligaDon(); yeni(tur); s.bekle("Oluştur", 9000); bekle(1500); pencerede("Oluştur");
            if (s.bekle("Kütüphane", 90000) == null) { s.not("olusmadi", tur); continue; }
            bekle(6000); cek(tur + "-0"); s.dok(tur + "-0");
            kapat(); bekle(1500);
            try { doldur(tur); } catch (Exception e) { s.not("doldurma-hata", android.util.Log.getStackTraceString(e)); }
            panel(true); sekme("İçindekiler");
            Surucu.Dugum m = s.bul(d -> d.r.top > 125 && Surucu.uyar(d, "Mart"));
            if (m != null) { s.dokun(260, m.y()); bekle(3000); if (!s.var("15")) { s.dokun(385, m.y()); bekle(2000); } }
            cek(tur + "-icindekiler"); s.dok(tur + "-icindekiler");
            panel(false); bekle(2000); cek(tur + "-mart");
            for (int i = 0; i < (tur.equals("Ajanda") ? 5 : 10); i++) { ileri(); bekle(2500); }
            bekle(1500); cek(tur + "-gun");
            if (tur.equals("Ajanda")) for (String r : new String[]{"Sıcak", "Gece", "Loş"}) {
                Surucu.Dugum a = s.cubukta("Defter ayarları"); if (a == null) break;
                s.dokun(a.x(), a.y()); bekle(1500); dokun("Sayfa görünümü"); dokun("PDF renkleri"); dokun(r); bekle(800); s.dok("renk-" + r); menuKapat(); bekle(2500);
                s.cubukta("Kalem"); bekle(700); cek("pdf-" + r);
            }
            kapat(); bekle(1500);
        }
        s.not("dosyalar", s.sh("ls -la " + Defter.KLASOR));
        cek("kutuphane-ajandali");
    }

    // ---- yazım ekranı ----

    private void botanik() { if (defterde() && "Botanik".equals(acik)) { panel(false); menuKapat(); return; } kitapligaDon(); ac("Botanik"); bekle(2500); panel(false); menuKapat(); }

    /** Parmağı kaldırmadan yolun her durağında bir kare: README'deki hareketli resim için. */
    private void duraklar(String ad, float[][] n) {
        long t = simdi();
        s.ver(t, MotionEvent.ACTION_DOWN, new float[][]{n[0]}, Surucu.PARMAK, .4f, true);
        for (int i = 1; i < n.length; i++) {
            for (int k = 1; k <= 12; k++) { s.ver(t, MotionEvent.ACTION_MOVE, new float[][]{{n[i - 1][0] + (n[i][0] - n[i - 1][0]) * k / 12, n[i - 1][1] + (n[i][1] - n[i - 1][1]) * k / 12}}, Surucu.PARMAK, .4f, false); bekle(12); }
            bekle(700); cek(ad + "-" + (i < 10 ? "0" : "") + i);
        }
        s.ver(t, MotionEvent.ACTION_UP, new float[][]{n[n.length - 1]}, Surucu.PARMAK, 0f, true);
    }

    private void defter() {
        ayar("desk_style", "linen");
        botanik(); cek("kapak");
        float[][] k = new float[13][]; for (int i = 0; i < k.length; i++) k[i] = new float[]{w * (.72f - .055f * i), h * (.62f - .02f * (float) Math.sin(Math.PI * i / 12))};
        duraklar("kapak", k); bekle(3500); cek("yazim-keten");
        float[][] y = new float[21][]; for (int i = 0; i < y.length; i++) y[i] = new float[]{w * (.965f - .0465f * i), h * (.728f - .05f * (float) Math.sin(Math.PI * i / 20))};
        duraklar("yaprak", y); bekle(3500); cek("yaprak-son");
        geriSayfa(); bekle(2500);
        for (int i = 0; i < 2; i++) { yakin(); bekle(1200); cek("yakin-" + i); }
        sigdir();
        for (String x : new String[]{"Kurşun kalem", "Kaligrafi"}) { arac.sec(x); arac(x, "kalem-" + x); }
        for (String[] x : new String[][]{{"Metin", "metin"}, {"Şekil", "sekil"}, {"Bant", "bant"}, {"Cetvel", "cetvel"}, {"Ekle", "ekle"}, {"Defter ayarları", "defter-ayarlari"}}) arac(x[0], x[1]);
        kapat();
    }

    private void arac(String ad, String dosya) {
        Surucu.Dugum d = s.cubukta(ad);
        if (d == null) { s.not("arac-yok", ad); return; }
        s.dokun(d.x(), d.y()); bekle(1500); cek(dosya); s.dok(dosya); menuKapat(); bekle(500);
    }

    // ---- sticker ----

    private boolean bizde() { String o = ""; for (String l : s.sh("dumpsys window").split("\n")) if (l.contains("mFocusedApp=")) o = l; return o.contains(Surucu.PKT); }

    private boolean fotograftan(String hangi, String gelen) {
        for (int k = 0; k < 3; k++) {
            s.dokunAd("Stickerlar", 2500); bekle(900); s.dokunAd(hangi, 2500);
            long son = simdi() + 8000;
            while (simdi() < son && bizde()) bekle(200);
            bekle(3500);
            Surucu.Dugum ilk = null;
            for (Surucu.Dugum x : s.ekran()) if ((x.ad.startsWith("Photo taken") || x.ad.toLowerCase(java.util.Locale.ROOT).contains("fotoğraf çekil")) && x.r.width() > 120) { ilk = x; break; }
            if (ilk == null) for (Surucu.Dugum x : s.ekran()) if (x.tik && x.r.width() > 200 && x.r.width() < 600 && Math.abs(x.r.width() - x.r.height()) < 20) { ilk = x; break; }
            for (int g = 0; g < 3 && ilk != null; g++) { if (!bizde()) s.dokun(ilk.x(), ilk.y()); bekle(1500); if (bizde() && s.bekle(gelen, 7000) != null) return true; }
            s.dok("secilemedi"); for (int g = 0; g < 4 && !bizde(); g++) { s.geri(); bekle(900); }
        }
        return false;
    }

    private void sticker() {
        ayar("desk_style", "linen");
        kitapligaDon(); ac("Gezi"); bekle(2500); panel(false); ileri(); bekle(3000); cek("gezi-1"); ileri(); bekle(3000); cek("gezi-2");
        arac.sec("Kaydır");
        s.dokunAd("Stickerlar", 2500); bekle(2000); cek("sticker-menusu");
        dokun("Benimkiler"); bekle(1500); cek("sticker-benimkiler"); s.dok("sticker-benimkiler");
        for (String p : new String[]{"Doğa", "Gezi", "Kafe"}) if (pencerede(p)) { bekle(1500); cek("sticker-" + p); s.dok("sticker-" + p); break; }
        menuKapat();
        galeriye("kahve.jpg");
        if (fotograftan("Fotoğraftan sticker", "Bitti")) {
            s.bekle("Önizle", 20000); bekle(4000); cek("fotograftan-0"); s.dok("fotograftan-0");
            dokun("Baştan"); bekle(1500); pencerede("Kement");
            try {
                JSONArray c = new JSONArray(s.sh("cat /data/local/tmp/veri/kahve-cevre.json"));
                Surucu.Dugum g = s.bul("Baştan");
                float en = 944, boy = en * 788 / 860, x0 = 128, y0 = (g == null ? 1176 : g.r.top - 40) - 444 - boy / 2;
                float[][] n = new float[c.length() + 1][];
                for (int i = 0; i <= c.length(); i++) { JSONArray q = c.getJSONArray(i % c.length()); n[i] = new float[]{x0 + (float) q.getDouble(0) * en, y0 + (float) q.getDouble(1) * boy}; }
                s.not("fincan", x0 + " " + y0 + " " + en + "x" + boy);
                s.kalkmadan = () -> cek("fotograftan-kement");
                s.yol(n, 16000, Surucu.PARMAK, 0); bekle(2500);
            } catch (Exception e) { s.not("cevre-hata", e.toString()); }
            cek("fotograftan-1"); pencerede("Önizle"); bekle(9000); cek("fotograftan-onizle");
            pencerede("Bitti"); for (int i = 0; i < 30 && s.var("Hassasiyet"); i++) bekle(1000); bekle(3500); cek("sticker-kondu");
            // Ortaya, cildin yanına konur: sağ sayfanın ortasına taşınır, iki parmakla büyütülüp hafifçe döndürülür.
            s.yol(new float[][]{{w * .455f, h * .5f}, {w * .6f, h * .52f}, {w * .745f, h * .53f}}, 900, Surucu.PARMAK, 200); bekle(1500); cek("sticker-tasindi");
            s.kistir(w * .745f, h * .53f, 70, 165, 0, -.22, 0, 0, 900); bekle(2000); cek("sticker-dondu"); s.dok("sticker-dondu");
            s.dokun(w * .5f, h * .9f); bekle(1500); cek("sticker-son");
        } else s.not("fotograftan-olmadi", 1);
        menuKapat();
        galeriye("tabaka.jpg");
        if (fotograftan("Sticker sayfası", "Kapat")) { bekle(9000); cek("tabaka"); s.dok("tabaka"); s.geri(); bekle(1000); } else s.not("tabaka-olmadi", 1);
        kapat();
    }

    // ---- yapışkan not ----

    private void not() {
        ayar("desk_style", "daylight");
        botanik(); ileri(); bekle(3000);
        Surucu.Dugum d = s.cubukta("Yapışkan not"); if (d == null) d = s.cubukta("Not");
        if (d == null) { s.not("not-yok", 1); return; }
        s.dokun(d.x(), d.y()); bekle(1800); cek("not-menusu"); s.dok("not-menusu");
        dokun("Bantlı"); bekle(500); cek("not-menusu-bantli"); menuKapat();
        kapat();
    }

    // ---- yan panel, arama, sayfa görünümü ----

    private void panelci() {
        ayar("desk_style", "plain");
        botanik(); ileri(); bekle(3000);
        panel(true); bekle(2500);
        cek("panel-Sayfalar"); s.dok("panel-Sayfalar");
        Surucu.Dugum u = null; for (Surucu.Dugum x : s.ekran()) if (x.r.top > 700 && Surucu.uyar(x, "Sayfa seçenekleri")) { u = x; break; }
        if (u != null) {
            s.dokun(u.x(), u.y()); bekle(1500); cek("sayfa-menusu"); s.dok("sayfa-menusu");
            if (pencerede("Ekle")) { bekle(2000); cek("sayfa-ekle"); s.dok("sayfa-ekle"); }
            s.geri(); bekle(900); if (!panelAcik()) panel(true);
        } else s.not("sayfa-secenekleri-yok", 1);
        sekme("İçindekiler"); cek("panel-İçindekiler");
        panel(false);
        Surucu.Dugum a = s.cubukta("Defter ayarları"); if (a != null) { s.dokun(a.x(), a.y()); bekle(1200); }
        for (String t : new String[]{"Kâğıt", "Sayfa görünümü"}) { if (dokun(t)) { bekle(1500); cek("ayar-" + t); s.dok("ayar-" + t); s.geri(); bekle(900); } }
        menuKapat(); kapat();
    }

    // ---- görünüm ----

    private void gorunum() {
        for (String m : new String[]{"oak", "walnut", "felt", "leather", "daylight"}) {
            ayar("desk_style", m, "ui_appearance", "light");
            botanik(); ileri(); bekle(3500); cek("masa-" + m); kapat();
        }
        Ayarlar a = new Ayarlar(s);
        a.ayarlaraGit(); bekle(900); cek("ayarlar"); dokun("Görünüm"); bekle(2500); cek("gorunum"); s.geri(); bekle(700); kitapligaDon();
        for (String y : new String[]{"left", "bottom"}) { ayar("desk_style", "plain", "toolbar_position", y); Surucu.Dugum k = kapak("Botanik"); if (k != null) s.dokun(k.x(), k.y() - (k.r.height() < 120 ? 150 : 0)); bekle(9000);
            s.kaydir(w * .75f, h * .6f, w * .25f, h * .6f, 220); bekle(3500); cek("cubuk-" + y); s.baslat(true); kitaplikBekle(15000); }
        ayar("toolbar_position", "top");
    }

    private void koyu() {
        ayar("desk_style", "walnut", "ui_appearance", "dark");
        bekle(1500); cek("koyu-kutuphane");
        botanik(); ileri(); bekle(3500); cek("koyu-defter"); kapat();
        ayar("desk_style", "night"); botanik(); ileri(); bekle(3500); cek("koyu-gece"); kapat();
        ayar("desk_style", "plain", "ui_appearance", "light");
    }

    // ---- yapışkan notların sekiz biçimi, PDF renkleri ----

    private void pano() {
        ayar("desk_style", "oak");
        s.sh("cp /data/local/tmp/veri/Notlar.efnotes " + Defter.KLASOR + "Notlar.efnotes"); s.baslat(true); kitaplikBekle(15000); s.durul(4000);
        ac("Notlar"); bekle(2500); panel(false); ileri(); bekle(3500); cek("pano"); kapat();
    }

    /** Yazısız sayfada: el yazısı PDF renklerinden etkilenmez, resim yalnız sayfanın rengini göstersin. */
    private void pdf() {
        ayar("desk_style", "plain");
        kitapligaDon(); yeni("Ajanda"); s.bekle("Oluştur", 9000); bekle(1500); pencerede("Oluştur");
        if (s.bekle("Kütüphane", 90000) == null) { s.not("olusmadi", 1); return; }
        bekle(6000); panel(false); ileri(); bekle(3500);
        for (String r : new String[]{"Normal", "Sıcak", "Gece", "Loş"}) {
            Surucu.Dugum a = s.cubukta("Defter ayarları"); if (a == null) break;
            s.dokun(a.x(), a.y()); bekle(1500); dokun("Sayfa görünümü"); dokun("PDF renkleri"); dokun(r); bekle(800); menuKapat(); bekle(2500);
            s.cubukta("Kalem"); bekle(700); cek("yil-" + r);
        }
        kapat();
    }

    // ---- kalemler ----

    /** Her satıra o kalemle gerçek bir çizgi: iki dalga, sonunda halka. */
    private void kalemler() {
        ayar("desk_style", "linen");
        s.sh("cp /data/local/tmp/veri/Kalemler.efnotes " + Defter.KLASOR + "Kalemler.efnotes"); s.baslat(true); kitaplikBekle(15000); s.durul(4000);
        ac("Kalemler"); bekle(2500); panel(false); ileri(); bekle(3500); cek("kalemler-bos");
        String[] k = {"Kalem", "Kurşun kalem", "Kesik çizgi", "Kaligrafi", "Hız", "Sivrilen", "Fosforlu kalem"};
        float x0 = 13, y0 = 604, o = 588f / 1240;
        for (int i = 0; i < k.length; i++) {
            arac.sec(k[i]); bekle(700); menuKapat(); if (!defterde()) break;
            float[][] n = new float[170][];
            for (int j = 0; j < n.length; j++) {
                double u = j / 169.0, a = u * Math.PI * 2 * 6;
                // El yazısındaki "eeee": düz giren, altı halka çizip düz çıkan bir iz.
                double halka = Math.min(1, Math.min(u, 1 - u) * 7), yer = 470 + 620 * u;
                n[j] = new float[]{x0 + (float) (yer - 40 * halka * Math.sin(a)) * o, y0 + (float) (330 + i * 196 - 52 * halka * Math.cos(a)) * o};
            }
            s.kalem(n, 5000); bekle(900);
        }
        arac.sec("Kaydır"); menuKapat(); bekle(1500); cek("kalemler");
        s.ciftDokun(w * .25f, h * .55f); bekle(2500); s.kaydir(w * .3f, h * .8f, w * .62f, h * .8f, 900); bekle(1500); cek("kalemler-yakin"); s.kaydir(w * .3f, h * .8f, w * .55f, h * .8f, 900); bekle(1500); cek("kalemler-yakin2");
        kapat();
    }

    // ---- yan duran tablet ----

    private void yatay() {
        ayar("desk_style", "linen", "ui_appearance", "light", "toolbar_position", "top");
        s.sh("settings put system accelerometer_rotation 0"); s.sh("settings put system user_rotation 1"); bekle(5000);
        cek("yatay-kutuphane");
        ac("Botanik"); bekle(3500); cek("yatay-kapak");
        s.kaydir(h * .72f, w * .55f, h * .3f, w * .55f, 220); bekle(3500);
        s.baslat(true); kitaplikBekle(15000);
        for (String m : new String[]{"linen", "oak", "walnut", "felt", "daylight", "leather"}) {
            ayar("desk_style", m); ac("Botanik"); bekle(3000); s.kaydir(h * .72f, w * .55f, h * .3f, w * .55f, 220); bekle(3500);
            Surucu.Dugum a = s.cubukta("Defter ayarları"); if (a != null) { s.dokun(a.x(), a.y()); bekle(1500); dokun(s.var("Boy") ? "Boy" : "Yükseklik"); menuKapat(); bekle(1500); }
            s.cubukta("Kalem"); bekle(900); cek("yatay-" + m); if (m.equals("linen")) s.dok("yatay-linen"); s.baslat(true); kitaplikBekle(15000);
        }
        s.sh("settings put system user_rotation 0"); bekle(3000);
    }
}
