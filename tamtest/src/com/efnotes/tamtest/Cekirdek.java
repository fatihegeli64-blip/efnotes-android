package com.efnotes.tamtest;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Çekirdek izi (atrace): uygulamanın ana iş parçacığı işlemcide ne kadar kaldı. Kare ölçümü yalnız karenin içini görür; kalem
 * dokunuşu, kayıt ya da ileti kareden önce çalışırsa orada görünmez. Beklemek (emülatörün yavaş ekran kartı) burada sayılmaz.
 */
final class Cekirdek {
    private static final String DOSYA = "/data/local/tmp/cekirdek.txt";
    private static final Pattern SATIR = Pattern.compile("^\\s*.+?-(\\d+)\\s+(?:\\(\\s*[\\d-]+\\)\\s+)?\\[\\d+\\]\\s+\\S+\\s+([\\d.]+):\\s+(\\w+):\\s?(.*)$");
    private static final Pattern GECIS = Pattern.compile("prev_pid=(\\d+) .*?prev_state=(\\S+) ==> .*?next_pid=(\\d+)");

    /** Ana iş parçacığında adı konmuş bir iş; [is] işlemcide geçen, [sure] saatle geçen ms. */
    static final class Dilim {
        final String ad; final double bas; double is, sure, isBas; final List<Dilim> alt = new ArrayList<>();
        Dilim(String ad, double bas, double isBas) { this.ad = ad; this.bas = bas; this.isBas = isBas; }
        /** İçindeki en ağır işler, iç içe: "a 12(b 9(c 8))". */
        String agir(double enAz, int kat) {
            StringBuilder o = new StringBuilder(kisa(ad) + " " + String.format(Locale.ROOT, "%.0f", is));
            if (kat == 0) return o.toString();
            List<Dilim> l = new ArrayList<>(alt);
            l.sort((a, b) -> Double.compare(b.is, a.is));
            StringBuilder i = new StringBuilder();
            for (int k = 0; k < l.size() && k < 4; k++) if (l.get(k).is >= enAz) i.append(i.length() > 0 ? ", " : "").append(l.get(k).agir(enAz, kat - 1));
            if (i.length() > 0) o.append("(").append(i).append(")");
            return o.toString();
        }
    }

    private static String kisa(String s) { s = s.replaceAll("Choreographer#doFrame.*", "KARE").replaceAll("deliverInputEvent.*", "dokunuş").replaceAll("[@{].*|0x\\S+|\\d{4,}", "").trim(); return s.length() > 60 ? s.substring(0, 60) : s; }

    /** Aralıksız çalışma: ana iş parçacığı uyumadan geçen süre. Bu sürdükçe dokunuş da kare de bekler. */
    static final class Mesgul { double bas, son, is; final List<Dilim> icinde = new ArrayList<>(); }

    final List<Dilim> kareler = new ArrayList<>(), ust = new ArrayList<>();
    final List<Mesgul> mesgul = new ArrayList<>();
    int satir;
    double toplam;

    static void basla(Surucu s) {
        s.sh("su 0 atrace --async_start -b 48000 -a " + Surucu.PKT + " sched view input am");
    }

    /** İş parçacığı → 250 ms'lik dilimlerde işlemcide geçen ms; yalnız [bitir]e izlekler istenince dolar. */
    final java.util.TreeMap<String, double[]> izlekler = new java.util.TreeMap<>();

    static Cekirdek bitir(Surucu s) { return bitir(s, 0); }

    /** [bastan] 0 değilse uygulamanın bütün iş parçacıkları da o andan (uptimeMillis) başlayarak dökülür. */
    static Cekirdek bitir(Surucu s, long bastan) {
        s.sh("su 0 atrace --async_stop -o " + DOSYA);
        String p = s.surec();
        java.util.Map<String, String> ad = new java.util.HashMap<>();
        String hepsi = "";
        if (bastan > 0) {
            for (String l : s.sh("su 0 ps -T -p " + p + " -o TID,CMD").split("\n")) {
                String[] x = l.trim().split("\\s+", 2);
                if (x.length == 2 && x[0].matches("\\d+")) ad.put(x[0], x[0].equals(p) ? "0-ana" : x[1].replaceAll("[-_ #]?\\d+$", ""));
            }
            hepsi = s.sh("su 0 grep -E -e _pid=(" + String.join("|", ad.keySet()) + ")[[:space:]] " + DOSYA);
        }
        String m = s.sh("su 0 grep -E -e -" + p + "[[:space:]]|_pid=" + p + "[[:space:]] " + DOSYA);
        s.sh("su 0 rm -f " + DOSYA);
        Cekirdek c = oku(m, p);
        if (bastan > 0) c.izlekOku(hepsi, ad, bastan);
        return c;
    }

    private void izlekOku(String m, java.util.Map<String, String> ad, long bastan) {
        java.util.Map<String, Double> girdi = new java.util.HashMap<>();
        for (String l : m.split("\n")) {
            Matcher x = SATIR.matcher(l);
            if (!x.matches() || !x.group(3).equals("sched_switch")) continue;
            Matcher y = GECIS.matcher(x.group(4));
            if (!y.find()) continue;
            double t = Double.parseDouble(x.group(2)) * 1000 - bastan;
            Double g = girdi.remove(y.group(1));
            String a = ad.get(y.group(1));
            if (g != null && a != null) {
                double[] k = izlekler.computeIfAbsent(a, z -> new double[32]);
                for (double b = Math.max(0, g); b < t; ) { int i = (int) (b / 250); if (i >= k.length) break; double e = Math.min(t, (i + 1) * 250); k[i] += e - b; b = e; }
            }
            if (ad.containsKey(y.group(3))) girdi.put(y.group(3), t);
        }
    }

    /** "ana 12,0,3 | RenderThread …": her 250 ms'de çalışılan ms; toplamı 15 ms'yi geçmeyenler yazılmaz. */
    String izlekYaz() {
        StringBuilder o = new StringBuilder();
        for (java.util.Map.Entry<String, double[]> e : izlekler.entrySet()) {
            double top = 0; int son = 0;
            for (int i = 0; i < 32; i++) { top += e.getValue()[i]; if (e.getValue()[i] >= 1) son = i; }
            if (top < 15) continue;
            o.append(o.length() > 0 ? " | " : "").append(e.getKey()).append(String.format(Locale.ROOT, " [%.0f] ", top));
            for (int i = 0; i <= son; i++) o.append(i > 0 ? "," : "").append(Math.round(e.getValue()[i]));
        }
        return o.toString();
    }

    static Cekirdek oku(String m, String ana) {
        Cekirdek c = new Cekirdek();
        boolean ustte = false, uyudu = true;
        double calisti = 0, girdi = 0, son = 0;
        ArrayDeque<Dilim> yigin = new ArrayDeque<>();
        Mesgul su = null;
        for (String l : m.split("\n")) {
            Matcher x = SATIR.matcher(l);
            if (!x.matches()) continue;
            c.satir++;
            double t = Double.parseDouble(x.group(2)) * 1000;
            String ne = x.group(3), g = x.group(4);
            son = t;
            if (ne.equals("sched_switch")) {
                Matcher y = GECIS.matcher(g);
                if (!y.find()) continue;
                if (y.group(1).equals(ana) && ustte) {
                    calisti += t - girdi; ustte = false;
                    if (su != null) { su.is += t - Math.max(girdi, su.bas); su.son = t; }
                    // R: işlemciyi başkası aldı, iş sürüyor. Ötekiler: uyudu.
                    uyudu = !y.group(2).startsWith("R");
                    if (uyudu) su = null;
                }
                if (y.group(3).equals(ana)) {
                    ustte = true; girdi = t;
                    if (uyudu || su == null) { su = new Mesgul(); su.bas = su.son = t; c.mesgul.add(su); uyudu = false; }
                }
            } else if (ne.equals("tracing_mark_write") || ne.equals("print")) {
                if (!x.group(1).equals(ana)) continue;
                double simdi = calisti + (ustte ? t - girdi : 0);
                if (g.startsWith("B|")) {
                    int k = g.indexOf('|', 2);
                    Dilim d = new Dilim(k < 0 ? "?" : g.substring(k + 1), t, simdi);
                    if (!yigin.isEmpty()) yigin.peek().alt.add(d);
                    yigin.push(d);
                    if (su != null) su.icinde.add(d);
                } else if (g.startsWith("E") && !yigin.isEmpty()) {
                    Dilim d = yigin.pop();
                    d.is = simdi - d.isBas; d.sure = t - d.bas;
                    if (yigin.isEmpty()) c.ust.add(d);
                    if (d.ad.startsWith("Choreographer#doFrame")) c.kareler.add(d);
                }
            }
        }
        if (ustte) { calisti += son - girdi; if (su != null) su.is += son - Math.max(girdi, su.bas); }
        c.toplam = calisti;
        return c;
    }

    /** Kare dışı işin en uzunu: aralıksız çalışmadan içindeki kareler düşülür. */
    static double kareDisi(Mesgul m) { double k = 0; for (Dilim d : m.icinde) if (d.ad.startsWith("Choreographer#doFrame")) k += d.is; return m.is - k; }

    static String anlat(Mesgul m, double enAz) {
        List<Dilim> l = new ArrayList<>();
        for (Dilim d : m.icinde) { boolean ic = false; for (Dilim e : m.icinde) if (e != d && e.alt.contains(d)) { ic = true; break; } if (!ic) l.add(d); }
        l.sort((a, b) -> Double.compare(b.is, a.is));
        StringBuilder o = new StringBuilder(String.format(Locale.ROOT, "%.0f: ", m.is));
        for (int i = 0; i < l.size() && i < 4; i++) if (l.get(i).is >= enAz) o.append(i > 0 ? " + " : "").append(l.get(i).agir(enAz, 6));
        return o.toString();
    }
}
