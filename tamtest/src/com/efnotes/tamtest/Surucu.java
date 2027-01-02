package com.efnotes.tamtest;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import org.json.JSONException;
import org.json.JSONObject;

/** Ekranı okur, parmak ve kalem hareketi üretir, kare ve bellek ölçer, sonuçları satır satır yazar. */
final class Surucu {
    static final String PKT = "com.efnotes.defter";
    static final String GIRIS = PKT + "/com.xnotes.MainActivity";
    static final String KOK = "/data/media/0/Android/data/" + PKT + "/files";

    final UiAutomation ui;
    /** Sürücünün kendisi; tabletin resimlerine resim koyar. */
    final android.content.Context kendisi;
    final File cikti;
    /** Senaryolar tabletin gerçek ekranını (1200 geniş) bilir; daha küçük çizilen ekranda her koordinat kat ile çevrilir. */
    final int en, boy;
    final float kat;
    final float yog;
    private final PrintWriter rapor;
    int basarili, basarisiz;
    private int resimNo;
    /** Son bilinen süreç; değiştiyse uygulama çökmüş ya da öldürülmüştür. */
    String pid = "";

    Surucu(Instrumentation in, Bundle args) throws Exception {
        ui = in.getUiAutomation();
        kendisi = in.getContext();
        AccessibilityServiceInfo i = ui.getServiceInfo();
        i.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        ui.setServiceInfo(i);
        cikti = new File(in.getContext().getExternalFilesDir(null), args.getString("is", "kesif"));
        cikti.mkdirs();
        rapor = new PrintWriter(new java.io.OutputStreamWriter(new FileOutputStream(new File(cikti, "rapor.jsonl"), true), StandardCharsets.UTF_8), true);
        String[] wm = sh("wm size").trim().split("\\s+");
        String[] wh = wm[wm.length - 1].split("x");
        kat = Integer.parseInt(wh[0]) / 1200f;
        en = 1200;
        boy = Math.round(Integer.parseInt(wh[1]) / kat);
        yog = in.getContext().getResources().getDisplayMetrics().density / kat;
    }

    // ---- kabuk ----

    byte[] shHam(String cmd) {
        try (ParcelFileDescriptor p = ui.executeShellCommand(cmd); InputStream is = new ParcelFileDescriptor.AutoCloseInputStream(p)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            int n;
            while ((n = is.read(b)) > 0) o.write(b, 0, n);
            return o.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }

    String sh(String cmd) { return new String(shHam(cmd), StandardCharsets.UTF_8); }

    /** Komutu başlatır, bitmesini beklemez. */
    void arka(String cmd) { new Thread(() -> shHam(cmd)).start(); }

    // ---- rapor ----

    void yaz(JSONObject o) {
        try { o.put("t", SystemClock.uptimeMillis()); } catch (JSONException ignored) { }
        rapor.println(o);
        Log.i("TAMTEST", o.toString());
    }

    static JSONObject j(Object... kv) {
        JSONObject o = new JSONObject();
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) {
                Object v = kv[i + 1];
                if (v instanceof Double && (((Double) v).isNaN() || ((Double) v).isInfinite())) v = null;
                if (v instanceof Double) v = Math.round((Double) v * 100) / 100.0;
                o.put((String) kv[i], v);
            }
        } catch (JSONException e) { throw new RuntimeException(e); }
        return o;
    }

    void not(String ad, Object deger) { yaz(j("tur", "not", "ad", ad, "deger", deger)); }

    /** Bir denetimin sonucu. Başarısızsa ekranın resmi de saklanır. */
    boolean denetle(String bolum, String ad, boolean tamam, Object... ek) {
        JSONObject o = j(ek);
        try {
            o.put("tur", "denetim").put("bolum", bolum).put("ad", ad).put("tamam", tamam);
            if (tamam) basarili++; else {
                basarisiz++;
                if (basarisiz < 60) o.put("resim", resim("HATA-" + ad));
            }
        } catch (JSONException ignored) { }
        yaz(o);
        return tamam;
    }

    String ozet() { return basarili + " basarili, " + basarisiz + " basarisiz"; }

    void kapat() { not("ozet", ozet()); rapor.close(); }

    // ---- ekranı okuma ----

    static final class Dugum {
        String yazi = "", ad = "", sinif = "";
        Rect r = new Rect();
        boolean tik, secili, isaretli, isaretlenir, acik, kayar, yazilir, basili;
        int derin, pencere;
        /** Klavyenin penceresinde: uygulamanın çizdiği bir şey değildir. */
        boolean klavye;
        AccessibilityNodeInfo n;

        /** Üst üste binen dokunma alanlarında yalnız açıkta kalan kısım okunur; kalemin gerçek ortası buradadır. */
        int orta = -1;

        int x() { return orta >= 0 ? orta : r.centerX(); }
        int y() { return r.centerY(); }
        String isim() { return !ad.isEmpty() ? ad : yazi; }
        @Override public String toString() {
            return String.format(Locale.ROOT, "%s w%d [%s] \"%s\" {%s}%s%s%s%s%s%s", r.toShortString(), pencere, sinif.replaceAll(".*\\.", ""), yazi.replace('\n', '/'), ad.replace('\n', '/'),
                tik ? " tik" : "", secili ? " SECILI" : "", isaretlenir ? (isaretli ? " ACIK" : " KAPALI") : "", acik ? "" : " devredisi", kayar ? " kayar" : "", yazilir ? " yazilir" : "");
        }
    }

    List<Dugum> ekran() {
        // Eski Android'de ekran ağacının saklanan kopyası yalnız hizmet bilgisi yeniden yazılınca boşalır; yoksa açılan menü görünmez.
        if (Build.VERSION.SDK_INT >= 34) ui.clearCache(); else ui.setServiceInfo(ui.getServiceInfo());
        List<Dugum> l = new ArrayList<>();
        List<AccessibilityWindowInfo> ws = ui.getWindows();
        for (int w = 0; w < ws.size(); w++) {
            AccessibilityWindowInfo wi = ws.get(w);
            if (wi.getType() == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue;
            AccessibilityNodeInfo k = wi.getRoot();
            int ilk = l.size();
            if (k != null) gez(k, l, 0, w, null);
            if (wi.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) for (int i = ilk; i < l.size(); i++) l.get(i).klavye = true;
        }
        return l;
    }

    private void gez(AccessibilityNodeInfo n, List<Dugum> l, int derin, int w, Rect dugme) {
        if (n == null || derin > 60) return;
        if (!n.isVisibleToUser()) return;
        Dugum d = new Dugum();
        d.n = n;
        d.yazi = n.getText() == null ? "" : n.getText().toString();
        d.ad = n.getContentDescription() == null ? "" : n.getContentDescription().toString();
        d.sinif = n.getClassName() == null ? "" : n.getClassName().toString();
        if (d.yazi.isEmpty() && n.getHintText() != null) d.yazi = n.getHintText().toString();
        n.getBoundsInScreen(d.r);
        if (kat != 1f) d.r.set(Math.round(d.r.left / kat), Math.round(d.r.top / kat), Math.round(d.r.right / kat), Math.round(d.r.bottom / kat));
        d.tik = n.isClickable();
        d.secili = n.isSelected();
        d.isaretlenir = n.isCheckable();
        d.isaretli = n.isChecked();
        d.acik = n.isEnabled();
        d.kayar = n.isScrollable();
        d.yazilir = n.isEditable();
        d.derin = derin;
        d.pencere = w;
        if (KALEMLER.contains(d.ad) && d.r.bottom < 125 && d.r.height() > 95 && d.r.width() < DOKUNMA) d.orta = d.r.left + DOKUNMA / 2;
        if (d.tik) dugme = d.r;
        else if (dugme != null && dugme.width() < 150 && dugme.height() < 150 && !d.ad.isEmpty()) d.r.set(dugme);
        l.add(d);
        for (int i = 0; i < n.getChildCount(); i++) gez(n.getChild(i), l, derin + 1, w, dugme);
    }

    /** 48 dp, tasarım ölçüsünde. */
    static final int DOKUNMA = 80;
    /**
     * Çubuk tam başta ve varsayılan düzendeyken kalemlerin gerçek ortası. Üst üste binen dokunma alanlarının açıkta
     * kalan yanı çubuk kayıp dönünce değişebildiği için orta, okunan sınırlardan çıkarılamaz.
     */
    static final java.util.Map<String, Integer> KALEM_ORTA = new java.util.HashMap<>();
    static { String[] a = {"Kalem", "Kurşun kalem", "Kesik çizgi", "Kaligrafi", "Hız", "Sivrilen", "Fosforlu kalem"}; int[] x = {270, 311, 352, 397, 443, 489, 539}; for (int i = 0; i < a.length; i++) { KALEM_ORTA.put(a[i], x[i]); KALEM_ORTA.put(kalemAdi(a[i]), x[i]); } }

    /** Yenilenen çubukta kalemlerin ortası, Sayfalar'ın ortasından. */
    static final java.util.Map<String, Integer> YENI_ORTA = new java.util.HashMap<>();
    static { String[] a = {"Kalem", "Kurşun kalem", "Kesik çizgi", "Kaligrafi", "Hız", "Sivrilen", "Fosforlu kalem"}; int[] x = {87, 136, 184, 239, 293, 348, 407}; for (int i = 0; i < a.length; i++) { YENI_ORTA.put(a[i], x[i]); YENI_ORTA.put(kalemAdi(a[i]), x[i]); } }

    private Dugum kalem(List<Dugum> l, Dugum d) {
        Integer x = d == null ? null : KALEM_ORTA.get(d.ad);
        // 1.0.1'in çubuğu biraz daha yüksektir; kalemlerin ortası Sayfalar'ın (tuvalde Kütüphane'nin) ortasından sayılır.
        if (x != null && d.r.top < 60 && d.r.bottom > 120) {
            for (Dugum q : l) if (q.r.top < 125 && q.yazi.equals("Sayfalar")) { d.orta = q.r.centerX() + YENI_ORTA.get(d.ad); return d; }
            for (Dugum q : l) if (q.r.top < 125 && q.yazi.equals("Kütüphane")) { d.orta = q.r.centerX() + YENI_ORTA.get(d.ad) + 10; return d; }
            // Adları yazmayan çubukta düğme 13 dp (11 piksel yarıçap) daha dardır; tuvalde Kütüphane de aynı endedir.
            for (Dugum q : l) if (q.r.top < 125 && q.ad.equals("Sayfalar")) { d.orta = q.r.centerX() + YENI_ORTA.get(d.ad) - 11; return d; }
            for (Dugum q : l) if (q.r.top < 125 && q.ad.equals("Kütüphane")) { d.orta = q.r.centerX() + YENI_ORTA.get(d.ad) - 11; return d; }
            return d;
        }
        Dugum sy = null, ku = null;
        for (Dugum q : l) if (q.r.top < 125) { if (q.yazi.equals("Sayfalar")) sy = q; if (q.yazi.equals("Kütüphane")) ku = q; }
        if (x == null || d.r.top > 60) return d;
        // Tuvalin çubuğunda Sayfalar yoktur: kalemler onun yeri kadar soldan başlar.
        if (sy == null && ku != null && ku.r.left < 60) x -= 106;
        else if (sy == null || Math.abs(sy.r.left - 153) > 3) return d;
        if (d.x() != x) not("kalem-siniri", d.ad + " " + d.r.toShortString() + " okunan orta " + d.x() + " gerçek " + x);
        d.orta = x;
        return d;
    }
    static final java.util.Set<String> KALEMLER = new HashSet<>(Arrays.asList("Kalem", "Kesik çizgi", "Kaligrafi", "Hız", "Sivrilen", "Fosforlu kalem", "Tükenmez kalem", "Kurşun kalem", "Dolma kalem", "İnce uç", "Keçeli kalem"));

    /** Kalemlerin çubukta yazan adı. Senaryolar onları eski adıyla çağırır; iki sürüm de sınanabilsin diye ikisi de tutar. */
    static String kalemAdi(String ad) {
        switch (ad) {
            case "Kalem": return "Tükenmez kalem"; case "Kaligrafi": return "Dolma kalem"; case "Hız": return "İnce uç"; case "Sivrilen": return "Keçeli kalem";
            default: return ad;
        }
    }

    /** Çubuktaki düğmelerin altında yazan kısa adlar; ekranı okuyan servis yalnız bunları görür. */
    static final java.util.Map<String, String> KISA = new java.util.HashMap<>();
    static { String[] k = {"Stickerlar", "Sticker", "Boşluk ekle", "Boşluk", "Alıntı al", "Alıntı", "Geçici kalem", "Geçici", "Metin kutusu", "Kutu", "Kilit açık", "Kilit", "Kilitli", "Kilit", "Yapışkan not", "Not"}; for (int i = 0; i < k.length; i += 2) KISA.put(k[i], k[i + 1]); }
    /** Adları yazmayan çubukta düğmeler tam adlarıyla okunur: kısa adla arayan da onları bulur. */
    static final java.util.Map<String, List<String>> TAM = new java.util.HashMap<>();
    static {
        TAM.put("Sticker", Arrays.asList("Stickerlar")); TAM.put("Not", Arrays.asList("Yapışkan Not")); TAM.put("Kutu", Arrays.asList("Metin Kutusu")); TAM.put("Kilit", Arrays.asList("Kilitli", "Kilit açık"));
        TAM.put("Fotoğraf", Arrays.asList("Resim Ekle")); TAM.put("Geçici", Arrays.asList("Geçici Kalem")); TAM.put("Boşluk", Arrays.asList("Boşluk Ekle")); TAM.put("Alıntı", Arrays.asList("Alıntı Al"));
        TAM.put("İşaret", Arrays.asList("PDF Metin İşaretleme")); TAM.put("Gizle", Arrays.asList("Araç Çubuğunu Katla")); TAM.put("Kapat", Arrays.asList("Bu Bölmeyi Kapat"));
    }
    private static boolean uyarTamAdla(Dugum d, String ad) {
        List<String> t = d.yazi.isEmpty() && !d.ad.isEmpty() && TAM.containsKey(ad) ? TAM.get(ad) : null;
        if (t != null && (d.r.top < 125 || d.r.width() < 130)) for (String x : t) if (esit(d.ad, x)) return true;
        return false;
    }
    static final java.util.Set<String> CUBUK = new HashSet<>(Arrays.asList("Kalem", "Kurşun kalem", "Kesik çizgi", "Kaligrafi", "Hız", "Sivrilen", "Fosforlu kalem", "Silgi", "Stickerlar", "Yapışkan not", "Kilit", "Kaydır", "Seç", "Kement", "Boşluk ekle", "Alıntı al", "Geçici kalem", "Bant", "Şekil", "Cetvel", "Metin", "Metin kutusu", "Ekle", "Resim", "Geri al", "Yinele", "Ara", "Defter ayarları", "Kütüphane", "Sayfalar"));

    /** Defterde çubuğun altında açık bir menü var mı: boş sayfada yazı taşıyan düğüm olmaz (yakınlık yüzdesi ve sayfa numarası dışında). */
    /** Menü sanılan şeyin ne olduğu: yanlış anlaşılırsa kayıttan görülsün. */
    String menuNe() {
        for (Dugum d : ekran()) if (d.r.top > 100 && d.r.top < boy * .93f && (d.sinif.endsWith("SeekBar") || !d.yazi.isEmpty() && !d.yazi.matches("[%0-9 /]+|Genişlik|Yükseklik"))) return d.toString();
        return "-";
    }

    boolean menuAcik() {
        List<Dugum> l = ekran();
        if (bul(l, "Sayfa seçenekleri") != null) return false;
        // Alt kenardaki yazı biçim çubuğu ile yakınlık göstergesi menü değildir.
        // Telefonda çubuğun yazıları da 100'ün altına iner: çubuğun içindekiler sayılmaz.
        Rect cb = null;
        for (Dugum d : l) if (d.kayar && d.r.top < 60 && d.r.width() > en / 2 && d.r.height() < 200 && d.r.height() > 40) cb = d.r;
        // Yan kenardaki çubuğun yazıları da menü değildir.
        Rect yan = null;
        for (Dugum d : l) if (d.kayar && d.r.width() < 260 && d.r.height() > boy / 2 && (d.r.left < 60 || d.r.right > en - 60)) yan = d.r;
        for (Dugum d : l) if (d.r.top > 100 && (cb == null || d.r.bottom > cb.bottom) && (yan == null || !yan.contains(d.r)) && d.r.top < boy * .93f && (d.sinif.endsWith("SeekBar") || !d.yazi.isEmpty() && !d.yazi.matches("[%0-9 /]+|Genişlik|Yükseklik"))) return true;
        return false;
    }

    /** Aynı adı taşıyanların en üstte çizileni: menü satırı, altında kalan düğmeden sonra gelir. */
    Dugum sonuncu(String ad) {
        Dugum b = null, y = null;
        for (Dugum d : ekran()) { if (uyar(d, ad)) b = d; if (YENI.containsKey(ad) && uyar(d, YENI.get(ad))) y = d; }
        return b != null ? b : y;
    }

    /** Çubuğun kendisi: üstte yatay kayan şerit. */
    Dugum cubuk() { return bul(d -> d.kayar && d.r.width() > en / 2 && d.r.height() < 200 && d.r.height() > 40); }

    /** Çubukta [ad]; ekran dışındaysa çubuk kaydırılarak bulunur. Defterde değilsek null. */
    /** Çubuk şeridinin küçük resmi: yavaş çizen cihazda kaymanın bittiğini yalnız ekran söyler. */
    private int[] serit() {
        Bitmap b = tamResim();
        if (b == null) return new int[0];
        Bitmap k = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, 0, 0, b.getWidth(), Math.round(b.getHeight() * .062f)), 300, 30, true);
        int[] p = new int[300 * 30];
        k.getPixels(p, 0, 300, 0, 0, 300, 30);
        return p;
    }

    private int[] cubukDurul() {
        int[] o = serit();
        long son = SystemClock.uptimeMillis() + 7000;
        for (int ayni = 0; ayni < 3 && SystemClock.uptimeMillis() < son; ) { SystemClock.sleep(300); int[] y = serit(); if (fark(o, y) < .15) ayni++; else ayni = 0; o = y; }
        return o;
    }

    private String yerler() { StringBuilder b = new StringBuilder(); for (Dugum d : ekran()) if (d.r.bottom < 125) b.append(d.isim()).append(d.r.left).append(' '); return b.toString(); }

    /** Sürücü çubuğu baştan oynattı mı. */
    private boolean kaydi;

    Dugum cubukta(String ad) {
        List<Dugum> l = ekran();
        Dugum d = tam(l, ad);
        if (d != null && !kaydi) return kalem(l, d);
        if (d != null && !KALEMLER.contains(ad)) { cubukDurul(); return tam(ekran(), ad); }
        if (bul(l, "Kütüphane") == null && bul(l, "Geri al") == null && bul(l, "Kement") == null) return null;
        int duran = 0;
        for (int yon = 0; yon < 2; yon++) for (int i = 0; i < 5; i++) {
            if (i == 0) duran = 0;
            Dugum c = cubuk();
            if (c == null) return null;
            int y = c.y(), a = c.r.left + 120, b = c.r.right - 120;
            List<String> once = adlar();
            // Kalemler hep en baştadır: çubuk kaydırmaya cevap vermeyene, yani tam başa dönene kadar çekilir.
            boolean kalem = KALEMLER.contains(ad);
            int yn = kalem ? 1 : yon;
            int[] r0 = kalem ? cubukDurul() : null;
            if (yn == 0) kaydir(b, y, a, y, 220); else kaydir(a, y, b, y, 220);
            kaydi = true;
            SystemClock.sleep(450);
            int[] r1 = cubukDurul();
            if (kalem) { if (fark(r0, r1) > .15) continue; kaydi = false; }
            String yer = "";
            for (int k = 0; k < 20; k++) { String y2 = yerler(); if (y2.equals(yer)) break; yer = y2; SystemClock.sleep(220); }
            l = ekran();
            d = tam(l, ad);
            if (d != null) return kalem(l, d);
            // Yerinden oynamayan çubuk ya sondadır ya da kaydırma yutulmuştur: ikincisi yazılır ve bir kez daha denenir.
            if (once.equals(adlar())) { if (!kalem && duran == 0) { duran++; not("cubuk-oynamadi", ad + " yon " + yn); continue; } break; }
        }
        return null;
    }

    private List<String> adlar() { List<String> o = new ArrayList<>(); for (Dugum d : ekran()) if (d.r.top < 200 && !d.isim().isEmpty()) o.add(d.isim() + d.r.left / 30); return o; }

    /** Adı tutan ve çubuğun kenarında kırpılmamış düğüm. */
    private Dugum tam(List<Dugum> l, String ad) {
        Dugum d = bul(l, ad), c = null;
        for (Dugum x : l) if (x.kayar && x.r.width() > en / 2 && x.r.height() < 200 && x.r.height() > 40) c = x;
        if (d == null || c == null || d.r.centerY() < c.r.top || d.r.centerY() > c.r.bottom) return d;
        return d.r.left < c.r.left + 4 && c.r.left > 0 && d.r.width() < 40 || d.r.right > c.r.right - 6 && d.r.width() < 50 ? null : d;
    }

    static boolean uyar(Dugum d, String ad) { return uyarTam(d, ad) || KISA.containsKey(ad) && uyarTam(d, KISA.get(ad)) || uyarTamAdla(d, ad) || KALEMLER.contains(ad) && d.r.top < 125 && uyarTam(d, kalemAdi(ad)); }

    private static boolean uyarTam(Dugum d, String ad) { return esit(d.yazi, ad) || esit(d.ad, ad); }

    /** Adlar yalnız harf büyüklüğüyle ayrılırsa aynıdır: "Sayfa ekle" ile "Sayfa Ekle". */
    private static boolean esit(String a, String b) { return a.equals(b) || Math.abs(a.length() - b.length()) < 2 && duz(a).equals(duz(b)); }

    /** Büyük harf, kıvrık kesme işareti ve sondaki üç nokta sayılmaz: "PDF içe aktar" ile "PDF İçe Aktar…" aynı satırdır. */
    private static String duz(String a) { return (a.endsWith("…") ? a.substring(0, a.length() - 1) : a).replace('’', '\'').toLowerCase(TR); }

    /** Yenilenen ekranlarda adı değişen satırlar: senaryolar eski adla çağırır, o adla bir şey yoksa yenisi aranır. */
    static final java.util.Map<String, String> YENI = new java.util.HashMap<>();
    static {
        String[] k = {"Yeni klasör", "Klasör", "Yeni defter", "Defter", "Yeni tuval", "Tuval", "Birden çok seç", "Seç", "Adlandır", "Yeniden Adlandır", "Buraya taşı", "Taşı", "Hoş geldin!", "Hoş Geldin", "Çöp kutusu boş.", "Çöp Kutusu Boş",
            "Çöp kutusunu boşalt", "Boşalt", "Görünüm ve araçlar", "Araç Çubuğu", "Kitaplık", "Kütüphane", "Henüz favorin yok", "Favori Yok", "Henüz klasörün yok", "Klasör Yok", "Sütun", "Sütunlar", "Zaman", "Zaman Çizelgesi", "Özelleştir", "Renk ve Çizgi", "Kaydet (6)", "Kaydet"};
        for (int i = 0; i < k.length; i += 2) YENI.put(k[i], k[i + 1]);
    }

    private static final java.util.Locale TR = new java.util.Locale("tr");

    static boolean uyarGevsek(Dugum d, String ad) {
        return d.yazi.startsWith(ad + ",") || d.yazi.startsWith(ad + "\n") || d.ad.startsWith(ad + ",") || (", " + d.yazi + ",").contains(", " + ad + ",") || (", " + d.ad + ",").contains(", " + ad + ",");
    }

    Dugum bul(String ad) { return bul(ekran(), ad); }

    static Dugum bul(List<Dugum> l, String ad) {
        for (Dugum d : l) if (uyar(d, ad) && d.r.width() > 0) return d;
        String yeni = YENI.get(ad);
        if (yeni != null) for (Dugum d : l) if (uyar(d, yeni) && d.r.width() > 0) return d;
        for (Dugum d : l) if (uyarGevsek(d, ad) && d.r.width() > 0) return d;
        return null;
    }

    Dugum bul(Predicate<Dugum> p) { for (Dugum d : ekran()) if (p.test(d)) return d; return null; }

    List<Dugum> hepsi(Predicate<Dugum> p) { List<Dugum> o = new ArrayList<>(); for (Dugum d : ekran()) if (p.test(d)) o.add(d); return o; }

    boolean var(String ad) { return bul(ad) != null; }

    Dugum bekle(String ad, long ms) { return bekle(l -> bul(l, ad), ms); }

    interface Ara { Dugum bul(List<Dugum> l); }

    Dugum bekle(Ara a, long ms) {
        long son = SystemClock.uptimeMillis() + ms;
        do {
            Dugum d = a.bul(ekran());
            if (d != null) return d;
            SystemClock.sleep(25);
        } while (SystemClock.uptimeMillis() < son);
        return null;
    }

    boolean yokOlana(String ad, long ms) {
        long son = SystemClock.uptimeMillis() + ms;
        do { if (bul(ad) == null) return true; SystemClock.sleep(25); } while (SystemClock.uptimeMillis() < son);
        return false;
    }

    /** Ekranda hareket bitene kadar bekler: iki resim aynı kalınca. */
    long durul(long enCok) {
        long bas = SystemClock.uptimeMillis();
        int[] once = null;
        while (SystemClock.uptimeMillis() - bas < enCok) {
            int[] simdi = kucuk(24, 40);
            if (once != null && fark(once, simdi) < 0.4) return SystemClock.uptimeMillis() - bas;
            once = simdi;
            SystemClock.sleep(60);
        }
        return -1;
    }

    void dok(String ad) {
        StringBuilder b = new StringBuilder();
        for (Dugum d : ekran()) {
            if (d.yazi.isEmpty() && d.ad.isEmpty() && !d.tik && !d.kayar && !d.yazilir && !d.isaretlenir) continue;
            for (int i = 0; i < Math.min(d.derin, 14); i++) b.append(' ');
            b.append(d).append('\n');
        }
        dosya(String.format(Locale.ROOT, "%03d-%s.txt", resimNo, temiz(ad)), b.toString().getBytes(StandardCharsets.UTF_8));
        resim(ad);
    }

    static String temiz(String s) { String t = s.replaceAll("[^A-Za-z0-9ğüşıöçĞÜŞİÖÇ._-]+", "_"); return t.length() > 60 ? t.substring(0, 60) : t; }

    void dosya(String ad, byte[] b) { try (FileOutputStream o = new FileOutputStream(new File(cikti, ad))) { o.write(b); } catch (Exception ignored) { } }

    String resim(String ad) {
        Bitmap b = ui.takeScreenshot();
        if (b == null) return "";
        String f = resimYaz(ad, b);
        b.recycle();
        return f;
    }

    /** [b]'yi küçültüp [ad]'la saklar. */
    String resimYaz(String ad, Bitmap b) {
        String f = String.format(Locale.ROOT, "%03d-%s.jpg", resimNo++, temiz(ad));
        try (FileOutputStream o = new FileOutputStream(new File(cikti, f))) {
            Bitmap y = b.copy(Bitmap.Config.ARGB_8888, false), k = Bitmap.createScaledBitmap(y, 600, 600 * y.getHeight() / y.getWidth(), true);
            k.compress(Bitmap.CompressFormat.JPEG, 66, o);
            if (k != y) k.recycle();
            y.recycle();
        } catch (Exception ignored) { }
        return f;
    }

    Bitmap tamResim() {
        Bitmap b = ui.takeScreenshot();
        if (b == null) return null;
        Bitmap y = b.copy(Bitmap.Config.ARGB_8888, false);
        b.recycle();
        return y;
    }

    int[] kucuk(int w, int h) {
        Bitmap b = ui.takeScreenshot();
        if (b == null) return new int[w * h];
        Bitmap y = b.copy(Bitmap.Config.ARGB_8888, false);
        Bitmap k = Bitmap.createScaledBitmap(y, w * 4, h * 4, true);
        int[] p = new int[w * h * 16];
        k.getPixels(p, 0, w * 4, 0, 0, w * 4, h * 4);
        b.recycle(); y.recycle(); k.recycle();
        return p;
    }

    static double fark(int[] a, int[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) return 99;
        long t = 0;
        for (int i = 0; i < a.length; i++) {
            t += Math.abs((a[i] >> 16 & 255) - (b[i] >> 16 & 255)) + Math.abs((a[i] >> 8 & 255) - (b[i] >> 8 & 255)) + Math.abs((a[i] & 255) - (b[i] & 255));
        }
        return t / 3.0 / a.length;
    }

    // ---- parmak ve kalem ----

    static final int PARMAK = MotionEvent.TOOL_TYPE_FINGER, KALEM = MotionEvent.TOOL_TYPE_STYLUS, SILGI = MotionEvent.TOOL_TYPE_ERASER;

    private MotionEvent olay(long bas, int eylem, float[][] p, int arac, float basinc) { return olay(bas, SystemClock.uptimeMillis(), eylem, p, arac, basinc); }

    private MotionEvent olay(long bas, long an, int eylem, float[][] p, int arac, float basinc) {
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[p.length];
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[p.length];
        for (int i = 0; i < p.length; i++) {
            pp[i] = new MotionEvent.PointerProperties();
            pp[i].id = i;
            pp[i].toolType = arac;
            pc[i] = new MotionEvent.PointerCoords();
            pc[i].x = p[i][0] * kat;
            pc[i].y = p[i][1] * kat;
            pc[i].pressure = basinc;
            pc[i].size = 0.05f;
        }
        int kaynak = arac == PARMAK ? InputDevice.SOURCE_TOUCHSCREEN : InputDevice.SOURCE_STYLUS | InputDevice.SOURCE_TOUCHSCREEN;
        return MotionEvent.obtain(bas, an, eylem, p.length, pp, pc, 0, 0, 1f, 1f, 0, 0, kaynak, 0);
    }

    boolean ver(long bas, int eylem, float[][] p, int arac, float basinc, boolean bekle) { return ver(bas, SystemClock.uptimeMillis(), eylem, p, arac, basinc, bekle); }

    private boolean ver(long bas, long an, int eylem, float[][] p, int arac, float basinc, boolean bekle) {
        MotionEvent e = olay(bas, an, eylem, p, arac, basinc);
        boolean oldu = ui.injectInputEvent(e, bekle);
        e.recycle();
        return oldu;
    }

    /** Son [yol]'un cihaza nasıl vardığı: indirme kaç ms sürdü, hepsi kaç ms, kaç olay kabul edilmedi. */
    String sonYol = "";
    /** Parmak kalkmadan önce bir kez çalışır (hareketin ortasındaki resim için). */
    Runnable kalkmadan;

    void dokun(float x, float y) { basKaldir(x, y, 45, PARMAK); }

    /** Parmak, uygulama meşgul olsa da [ms] sonra kalkar: basışın işlenmesi beklenseydi kısa dokunuş uzun basmaya dönerdi. */
    void basKaldir(float x, float y, long ms, int arac) {
        long t = SystemClock.uptimeMillis();
        float[][] p = {{x, y}};
        ver(t, MotionEvent.ACTION_DOWN, p, arac, 0.6f, false);
        SystemClock.sleep(ms);
        ver(t, MotionEvent.ACTION_UP, p, arac, 0f, true);
        sonDokunus = SystemClock.uptimeMillis();
    }

    /** Son dokunuşun parmağın kalktığı an: açılma süreleri sürücünün düğme arama süresini saymasın diye. */
    long sonDokunus;

    void uzunBas(float x, float y) { basKaldir(x, y, 1200, PARMAK); }

    /**
     * Gerçek parmak gibi: dokunuşlar ekrana değdikleri anın damgasını taşır (0, 30, 100, 130 ms). Android'in deneme kanalı
     * yavaş emülatörde her olayı yüzlerce ms geç verebiliyor; damga geç anı taşırsa parmak yavaş dokunmuş sayılıyordu.
     */
    void ciftDokun(float x, float y) {
        float[][] p = {{x, y}};
        long t = SystemClock.uptimeMillis();
        int[] an = {0, 30, 100, 130};
        for (int i = 0; i < 4; i++) {
            long kal = t + an[i] - SystemClock.uptimeMillis();
            if (kal > 0) SystemClock.sleep(kal);
            MotionEvent e = olay(t + (i < 2 ? 0 : 100), t + an[i], i % 2 == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP, p, PARMAK, i % 2 == 0 ? 0.6f : 0f);
            ui.injectInputEvent(e, false);
            e.recycle();
        }
        sonDokunus = SystemClock.uptimeMillis();
    }

    /** Noktalardan geçen tek hareket; ms toplam süre, sonunda tut kadar bekler. */
    void yol(float[][] n, long ms, int arac, long tut) {
        long t = SystemClock.uptimeMillis();
        int red = ver(t, MotionEvent.ACTION_DOWN, new float[][]{n[0]}, arac, 0.35f, true) ? 0 : 1;
        long indi = SystemClock.uptimeMillis() - t;
        int adim = (int) Math.max(2, ms / 8);
        for (int i = 1; i <= adim; i++) {
            float k = i / (float) adim * (n.length - 1);
            int a = Math.min((int) k, n.length - 2);
            float f = k - a;
            float[][] p = {{n[a][0] + (n[a + 1][0] - n[a][0]) * f, n[a][1] + (n[a + 1][1] - n[a][1]) * f}};
            long hedef = t + i * ms / adim;
            long kal = hedef - SystemClock.uptimeMillis();
            if (kal > 0) SystemClock.sleep(kal);
            // Geç kalınsa da olay, parmağın orada olduğu anı taşır; ekranın kendisi de böyle damgalar. "Şimdi" yazılsaydı tıkanan
            // cihazda bütün yol birkaç ms'ye sıkışır, bırakılan sayfa ters yöne bile fırlardı.
            if (!ver(t, hedef, MotionEvent.ACTION_MOVE, p, arac, 0.35f + 0.4f * (float) Math.sin(Math.PI * i / adim), false)) red++;
        }
        boolean durdu = tut > 0 || kalkmadan != null;
        long gitti = SystemClock.uptimeMillis() - t;
        if (tut > 0) SystemClock.sleep(tut);
        if (kalkmadan != null) { Runnable r = kalkmadan; kalkmadan = null; r.run(); }
        if (!ver(t, durdu ? SystemClock.uptimeMillis() : t + ms + 4, MotionEvent.ACTION_UP, new float[][]{n[n.length - 1]}, arac, 0f, true)) red++;
        sonYol = "indi " + indi + " gitti " + gitti + " kalkti " + (SystemClock.uptimeMillis() - t) + " red " + red;
    }

    void kaydir(float x1, float y1, float x2, float y2, long ms) { yol(new float[][]{{x1, y1}, {x2, y2}}, ms, PARMAK, 0); }

    /** Basılı tutup (uzun basma sayılana dek) sonra taşıma, varınca kısa bir duruş. */
    void kaydirTut(float x1, float y1, float x2, float y2, long ms) {
        long t = SystemClock.uptimeMillis();
        ver(t, MotionEvent.ACTION_DOWN, new float[][]{{x1, y1}}, PARMAK, 0.35f, true);
        SystemClock.sleep(1500);
        if (kalkmadan != null) { kalkmadan.run(); kalkmadan = null; }
        int adim = (int) Math.max(8, ms / 16);
        for (int i = 1; i <= adim; i++) { float k = i / (float) adim; ver(t, MotionEvent.ACTION_MOVE, new float[][]{{x1 + (x2 - x1) * k, y1 + (y2 - y1) * k}}, PARMAK, 0.35f, false); SystemClock.sleep(16); }
        SystemClock.sleep(500);
        ver(t, MotionEvent.ACTION_UP, new float[][]{{x2, y2}}, PARMAK, 0f, true);
    }

    void kalem(float[][] n, long ms) { yol(n, ms, KALEM, 0); }

    /** İki parmak: aralık r1'den r2'ye, aci1'den aci2'ye; orta nokta (dx,dy) kadar kayar. */
    void kistir(float cx, float cy, float r1, float r2, double aci1, double aci2, float dx, float dy, long ms) {
        long t = SystemClock.uptimeMillis();
        float[][] p = iki(cx, cy, r1, aci1);
        ver(t, MotionEvent.ACTION_DOWN, new float[][]{p[0]}, PARMAK, 0.6f, true);
        ver(t, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), p, PARMAK, 0.6f, true);
        int adim = (int) Math.max(2, ms / 8);
        for (int i = 1; i <= adim; i++) {
            float k = i / (float) adim;
            p = iki(cx + dx * k, cy + dy * k, r1 + (r2 - r1) * k, aci1 + (aci2 - aci1) * k);
            long kal = t + i * ms / adim - SystemClock.uptimeMillis();
            if (kal > 0) SystemClock.sleep(kal);
            ver(t, MotionEvent.ACTION_MOVE, p, PARMAK, 0.6f, false);
        }
        SystemClock.sleep(40);
        ver(t, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), p, PARMAK, 0.6f, true);
        ver(t, MotionEvent.ACTION_UP, new float[][]{p[0]}, PARMAK, 0f, true);
    }

    /** n parmakla aynı anda kısa dokunuş. */
    void cokluDokun(int n, float x, float y, long ms) {
        long t = SystemClock.uptimeMillis();
        float[][] hep = new float[n][];
        for (int i = 0; i < n; i++) hep[i] = new float[]{x + (i - (n - 1) / 2f) * 110, y + (i % 2) * 40};
        for (int i = 0; i < n; i++) ver(t, i == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN | (i << MotionEvent.ACTION_POINTER_INDEX_SHIFT), Arrays.copyOf(hep, i + 1), PARMAK, 0.6f, true);
        SystemClock.sleep(ms);
        for (int i = n - 1; i >= 0; i--) ver(t, i == 0 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP | (i << MotionEvent.ACTION_POINTER_INDEX_SHIFT), Arrays.copyOf(hep, i + 1), PARMAK, 0.6f, true);
    }

    private static float[][] iki(float cx, float cy, float r, double a) {
        float x = (float) (Math.cos(a) * r), y = (float) (Math.sin(a) * r);
        return new float[][]{{cx - x, cy - y}, {cx + x, cy + y}};
    }

    void tus(int kod) {
        long t = SystemClock.uptimeMillis();
        ui.injectInputEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, kod, 0), true);
        ui.injectInputEvent(new KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, kod, 0), true);
    }

    void geri() { tus(KeyEvent.KEYCODE_BACK); }

    boolean dokunAd(String ad, long bekleMs) {
        Dugum d = CUBUK.contains(ad) ? cubukta(ad) : null;
        if (d == null) d = bekle(ad, bekleMs);
        if (d == null) { not("bulunamadi", ad); return false; }
        dokun(d.x(), d.y());
        return true;
    }

    boolean yaziGir(Dugum d, String metin) {
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, metin);
        d.n.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        boolean oldu = d.n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
        klavyeOtursun();
        return oldu;
    }

    /** Klavye çıkarken pencere yukarı kayar: çıkana, sonra her şey yerinde durana dek beklenir, yoksa basılan yerde düğme kalmaz. */
    void klavyeOtursun() {
        long son = SystemClock.uptimeMillis() + 7000;
        String once = "";
        boolean cikti = false;
        while (SystemClock.uptimeMillis() < son) {
            StringBuilder y = new StringBuilder();
            for (Dugum x : ekran()) if (x.klavye) cikti = true; else y.append(x.r.toShortString());
            if (cikti && y.toString().equals(once)) return;
            once = y.toString();
            SystemClock.sleep(350);
        }
    }

    // ---- kare, bellek, süreç ----

    static final class Kare {
        int kare, yavas16, yavas33, yavas100;
        double uiOrt, uiEn, uiP95, tumOrt, fps, enUzunAra;
        /** 25 ms'yi geçen kareler: başladığı an (uptimeMillis), süresi ve payları (dokunma, hareket, yerleşim, çizim). */
        List<double[]> uzun = new ArrayList<>();

        /** Uzun kareler, [t] anına göre: "+120:85(d0 h60 y20 c5)". */
        String uzunlar(long t) {
            StringBuilder o = new StringBuilder();
            uzun.sort((a, b) -> Double.compare(a[0], b[0]));
            for (double[] u : uzun) o.append(String.format(Locale.ROOT, "%+.0f:%.0f(d%.0f h%.0f y%.0f c%.0f) ", u[0] - t, u[1], u[2], u[3], u[4], u[5]));
            return o.toString().trim();
        }
        /** Karelerin başladığı, ana iş parçacığının işini bitirdiği ve ekrana vardığı an (uptimeMillis). */
        List<double[]> hepsi = new ArrayList<>();

        /** [t] anından sonra başlayan ilk [n] kare: "başladı/iş bitti/ekranda", [t]'ye göre ms. */
        String ilkler(long t, int n) {
            StringBuilder o = new StringBuilder();
            hepsi.sort((a, b) -> Double.compare(a[0], b[0]));
            for (double[] u : hepsi) if (u[1] >= t && n-- > 0) o.append(String.format(Locale.ROOT, "%.0f/%.0f/%.0f ", u[0] - t, u[1] - t, u[2] - t));
            return o.toString().trim();
        }
        JSONObject json() { return j("kare", kare, "uiOrt", uiOrt, "uiP95", uiP95, "uiEn", uiEn, "ui16ustu", yavas16, "ui33ustu", yavas33, "ui100ustu", yavas100, "fpsYazilimGpu", fps, "enUzunAra", enUzunAra); }
    }

    void kareSifirla() { sh("dumpsys gfxinfo " + PKT + " reset"); }

    /** Son sıfırlamadan beri çizilen kareler (en çok son 120): ana iş parçacığının kare başına işi. */
    Kare kareOku() {
        List<Double> uis = new ArrayList<>(), tum = new ArrayList<>();
        List<Long> vs = new ArrayList<>();
        List<double[]> hepsi = new ArrayList<>();
        Set<Long> gorulen = new HashSet<>();
        String[] bas = null;
        boolean ic = false;
        List<double[]> uzun = new ArrayList<>();
        for (String s : sh("dumpsys gfxinfo " + PKT + " framestats").split("\n")) {
            s = s.trim();
            if (s.startsWith("---PROFILEDATA---")) { ic = !ic; bas = null; continue; }
            if (!ic) continue;
            String[] c = s.split(",");
            if (bas == null) { bas = c; continue; }
            long hedef = al(bas, c, "IntendedVsync"), giris = al(bas, c, "HandleInputStart"), sync = al(bas, c, "SyncQueued"), bitis = al(bas, c, "FrameCompleted"), bayrak = al(bas, c, "Flags");
            if (giris <= 0 || sync <= giris || (bayrak & 1) != 0 && bayrak != 1) continue;
            if (!gorulen.add(hedef * 31 + giris)) continue;
            uis.add((sync - giris) / 1e6);
            if ((sync - giris) / 1e6 > 25) {
                long hareket = al(bas, c, "AnimationStart"), yer = al(bas, c, "PerformTraversalsStart"), cizim = al(bas, c, "DrawStart");
                uzun.add(new double[]{giris / 1e6, (sync - giris) / 1e6, (hareket - giris) / 1e6, (yer - hareket) / 1e6, (cizim - yer) / 1e6, (sync - cizim) / 1e6});
            }
            if (bitis > giris) { tum.add((bitis - giris) / 1e6); hepsi.add(new double[]{giris / 1e6, sync / 1e6, bitis / 1e6}); }
            vs.add(bitis);
        }
        Kare k = new Kare();
        k.kare = uis.size();
        k.uzun = uzun;
        k.hepsi = hepsi;
        if (k.kare == 0) return k;
        for (double u : uis) { k.uiOrt += u / k.kare; k.uiEn = Math.max(k.uiEn, u); if (u > 16.7) k.yavas16++; if (u > 33.4) k.yavas33++; if (u > 100) k.yavas100++; }
        List<Double> sirali = new ArrayList<>(uis);
        java.util.Collections.sort(sirali);
        k.uiP95 = sirali.get(Math.min(k.kare - 1, (int) (k.kare * 0.95)));
        for (double u : tum) k.tumOrt += u / tum.size();
        java.util.Collections.sort(vs);
        double hareket = 0;
        int say = 0;
        for (int i = 1; i < vs.size(); i++) {
            double ara = (vs.get(i) - vs.get(i - 1)) / 1e6;
            if (ara > 0 && ara < 700) { hareket += ara; say++; k.enUzunAra = Math.max(k.enUzunAra, ara); }
        }
        if (hareket > 0) k.fps = say * 1000.0 / hareket;
        return k;
    }

    private static long al(String[] bas, String[] c, String ad) {
        for (int i = 0; i < bas.length && i < c.length; i++) if (bas[i].equals(ad)) try { return Long.parseLong(c[i].trim()); } catch (NumberFormatException e) { return 0; }
        return 0;
    }

    /** Uygulamanın o anki belleği (KB) ve elinde tuttuğu pencere, görünüm, dosya, iş parçacığı sayıları. */
    JSONObject bellek() {
        String m = sh("dumpsys meminfo " + PKT);
        JSONObject o = new JSONObject();
        try {
            o.put("pss", sayi(m, "TOTAL PSS:\\s+(\\d+)"));
            o.put("java", sayi(m, "Java Heap:\\s+(\\d+)"));
            o.put("yerel", sayi(m, "Native Heap:\\s+(\\d+)"));
            o.put("grafik", sayi(m, "Graphics:\\s+(\\d+)"));
            o.put("gorunum", sayi(m, "\\bViews:\\s+(\\d+)"));
            o.put("pencere", sayi(m, "ViewRootImpl:\\s+(\\d+)"));
            o.put("etkinlik", sayi(m, "Activities:\\s+(\\d+)"));
            String p = surec();
            if (!p.isEmpty()) {
                o.put("tanitici", sh("su 0 ls /proc/" + p + "/fd").split("\n").length);
                o.put("izlek", sayi(sh("cat /proc/" + p + "/status"), "Threads:\\s+(\\d+)"));
            }
        } catch (JSONException ignored) { }
        return o;
    }

    static long sayi(String m, String re) {
        java.util.regex.Matcher x = java.util.regex.Pattern.compile(re).matcher(m);
        return x.find() ? Long.parseLong(x.group(1)) : -1;
    }

    String surec() { return sh("pidof " + PKT).trim(); }

    /** Uygulama hâlâ aynı süreçte mi; değilse çökmüştür. */
    boolean ayakta(String nerede) {
        String p = surec();
        if (p.equals(pid) && !p.isEmpty()) return true;
        denetle("kararlilik", "surec-" + nerede, false, "onceki", pid, "simdiki", p);
        if (p.isEmpty()) baslat(false); else pid = p;
        return false;
    }

    /** Uygulamayı öne getirir; soguk ise önce kapatır. Süreyi ActivityManager'dan döndürür. */
    long baslat(boolean soguk) {
        if (soguk) { sh("am force-stop " + PKT); SystemClock.sleep(400); }
        String s = sh("am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n " + GIRIS);
        // Uygulama simgesi değişince giriş de öteki simgenin adını taşır.
        if (s.contains("Error")) {
            String[] g = sh("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " + PKT).trim().split("\n");
            s = sh("am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n " + g[g.length - 1].trim());
        }
        pid = surec();
        long t = sayi(s, "TotalTime:\\s+(\\d+)");
        // Uygulama zaten bellekteyse Android toplam süreyi vermez, bekleme süresini verir.
        return t > 0 ? t : sayi(s, "WaitTime:\\s+(\\d+)");
    }

    Point orta() { return new Point(en / 2, boy / 2); }

    static String dizi(Object[] o) { return Arrays.toString(o); }
}
