package com.efnotes.tamtest;

import android.os.Bundle;

final class Senaryolar {
    private Senaryolar() { }

    static void kos(Surucu s, String is, Bundle a) throws Exception {
        switch (is) {
            case "kesif": Kesif.kos(s); break;
            default: throw new IllegalArgumentException("Bilinmeyen senaryo: " + is);
        }
    }
}
