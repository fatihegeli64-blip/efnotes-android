package com.efnotes.tamtest;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

/** adb shell am instrument -w -e is SENARYO com.efnotes.tamtest/.Kosucu */
public class Kosucu extends Instrumentation {
    private Bundle args;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        args = b == null ? new Bundle() : b;
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle out = new Bundle();
        Surucu s = null;
        try {
            s = new Surucu(this, args);
            Senaryolar.kos(s, args.getString("is", "kesif"), args);
            out.putString("sonuc", s.ozet());
        } catch (Throwable t) {
            java.io.StringWriter w = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(w));
            out.putString("hata", w.toString());
            if (s != null) s.not("SURUCU_HATASI", w.toString());
        }
        if (s != null) s.kapat();
        finish(Activity.RESULT_OK, out);
    }
}
