package com.efnotes.tamtest;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Diskteki defter dosyasının içi: sayfa sayısı, sayfalardaki ögeler ve her ögenin parmak izi. */
final class Defter {
    static final String KLASOR = "/sdcard/Android/data/" + Surucu.PKT + "/files/Notes/";

    static final class Sayfa {
        final List<Long> iz = new ArrayList<>();
        final TreeMap<String, Integer> tur = new TreeMap<>();
        /** Her öge için "tür:araç|kalınlık|renk", çizildikleri sırayla. */
        final List<String> ozet = new ArrayList<>();
    }

    final List<Sayfa> sayfalar = new ArrayList<>();
    long bayt;
    String hata;

    static Defter oku(Surucu s, String ad) {
        Defter d = new Defter();
        String dosya = ad + (ad.contains(".") ? "" : ".efnotes");
        // Komut boşluklardan bölünür, tırnak tanınmaz: boşluklu adı find kendi örüntüsüyle bulur.
        byte[] b = s.shHam(ad.contains(" ") ? "find " + KLASOR + " -maxdepth 1 -name " + dosya.replace(' ', '?') + " -exec cat {} +" : "cat " + KLASOR + dosya);
        d.bayt = b.length;
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(b))) {
            ZipEntry e;
            boolean buldu = false;
            while ((e = z.getNextEntry()) != null) if (e.getName().equals("manifest.json")) { d.ayikla(z); buldu = true; break; }
            if (!buldu) d.hata = "manifest yok (" + b.length + " bayt)";
        } catch (Exception e) { d.hata = e.toString(); }
        return d;
    }

    private void ayikla(InputStream in) throws Exception {
        JsonReader j = new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        j.beginObject();
        while (j.hasNext()) {
            if (!j.nextName().equals("pages")) { j.skipValue(); continue; }
            j.beginArray();
            while (j.hasNext()) {
                Sayfa p = new Sayfa();
                j.beginObject();
                while (j.hasNext()) {
                    if (!j.nextName().equals("items")) { j.skipValue(); continue; }
                    j.beginArray();
                    while (j.hasNext()) {
                        String[] tur = {"", "", ""};
                        p.iz.add(iz(j, 17, 0, tur));
                        p.tur.merge(tur[0], 1, Integer::sum);
                        p.ozet.add(tur[0] + "|" + tur[1] + "|" + tur[2]);
                    }
                    j.endArray();
                }
                j.endObject();
                sayfalar.add(p);
            }
            j.endArray();
        }
        j.endObject();
    }

    /**
     * Bir ögenin parmak izi. Alan sırası ve uygulamanın kaydederken eklediği varsayılan alanlar sonucu değiştirmez:
     * çizgide yalnız araç, kalınlık, renk ve noktalar sayılır; başka ögelerde bütün alanlar.
     */
    private static long iz(JsonReader j, long h, int derin, String[] tur) throws Exception {
        switch (j.peek()) {
            case BEGIN_OBJECT: {
                long t = 0;
                j.beginObject();
                while (j.hasNext()) {
                    String n = j.nextName();
                    long v;
                    if (derin == 0 && (n.equals("kind") || n.equals("tool")) && j.peek() == JsonToken.STRING) {
                        String x = j.nextString();
                        if (n.equals("kind")) tur[0] = tur[0].isEmpty() ? x : x + ":" + tur[0]; else tur[0] = tur[0].isEmpty() ? x : tur[0] + ":" + x;
                        v = x.hashCode();
                    } else if (derin == 1 && n.equals("base_width")) {
                        double x = j.nextDouble();
                        tur[1] = String.valueOf(Math.round(x * 100) / 100.0);
                        v = Math.round(x * 100);
                    } else if (derin == 1 && n.equals("rgba")) {
                        StringBuilder b = new StringBuilder();
                        v = 0;
                        j.beginArray();
                        while (j.hasNext()) { int x = (int) j.nextDouble(); b.append(x).append(' '); v = v * 1000003 + x; }
                        j.endArray();
                        tur[2] = b.toString().trim();
                    } else if (derin == 1 && tur[0].startsWith("stroke")) { j.skipValue(); continue; }
                    else if (derin == 0 && tur[0].startsWith("stroke") && !java.util.Arrays.asList("config", "samples", "cuts", "straight", "locked").contains(n)) { j.skipValue(); continue; }
                    else v = iz(j, 17, derin + 1, tur);
                    t += (v * 31 + n.hashCode()) * 0x9E3779B97F4A7C15L >> 7;
                }
                j.endObject();
                return h * 1000003 + t;
            }
            case BEGIN_ARRAY:
                j.beginArray();
                while (j.hasNext()) h = iz(j, h * 31, derin + 1, tur);
                j.endArray();
                return h * 31 + 11;
            case NUMBER: return h * 1000003 + Math.round(j.nextDouble() * 100);
            case BOOLEAN: return h * 1000003 + (j.nextBoolean() ? 1 : 2);
            case NULL: j.nextNull(); return h * 1000003 + 3;
            default: return h * 1000003 + j.nextString().hashCode();
        }
    }

    int oge() { int t = 0; for (Sayfa p : sayfalar) t += p.iz.size(); return t; }

    TreeMap<String, Integer> turler() {
        TreeMap<String, Integer> t = new TreeMap<>();
        for (Sayfa p : sayfalar) p.tur.forEach((k, v) -> t.merge(k, v, Integer::sum));
        return t;
    }

    /** İçinde bulunan sayfalardan kaçı [o] ile birebir aynı değil. */
    int farkliSayfa(Defter o) {
        int f = Math.abs(sayfalar.size() - o.sayfalar.size());
        for (int i = 0; i < Math.min(sayfalar.size(), o.sayfalar.size()); i++) if (!sayfalar.get(i).iz.equals(o.sayfalar.get(i).iz)) f++;
        return f;
    }

    /** Sırası değişmiş olsa da her sayfada aynı ögeler mi var. */
    boolean ayniOgeler(Defter o) {
        if (sayfalar.size() != o.sayfalar.size()) return false;
        for (int i = 0; i < sayfalar.size(); i++) {
            List<Long> a = new ArrayList<>(sayfalar.get(i).iz), b = new ArrayList<>(o.sayfalar.get(i).iz);
            java.util.Collections.sort(a);
            java.util.Collections.sort(b);
            if (!a.equals(b)) return false;
        }
        return true;
    }

    /** [once]'de olmayan ögelerin özetleri: arada eklenenler. */
    List<String> yeniler(Defter once) {
        List<Long> eski = new ArrayList<>();
        for (Sayfa p : once.sayfalar) eski.addAll(p.iz);
        java.util.Collections.sort(eski);
        List<String> y = new ArrayList<>();
        for (Sayfa p : sayfalar) for (int i = 0; i < p.iz.size(); i++) if (java.util.Collections.binarySearch(eski, p.iz.get(i)) < 0) y.add(p.ozet.get(i));
        return y;
    }

    long parmakIzi() { long h = sayfalar.size(); for (Sayfa p : sayfalar) h = h * 1000003 + p.iz.hashCode(); return h; }

    @Override public String toString() { return hata != null ? "HATA " + hata : sayfalar.size() + " sayfa, " + oge() + " öge " + turler(); }
}
