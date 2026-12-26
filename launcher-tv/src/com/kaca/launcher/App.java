package com.kaca.launcher;

import android.content.ComponentName;
import android.graphics.Bitmap;

/** Satu aplikasi yang bisa dibuka dari launcher. */
final class App {
    static final int TONTONAN = 1, GAME = 2, MUSIK = 3, ALAT = 4;

    ComponentName name;
    boolean leanback;
    String label;
    int category;
    /** Dua kartu siap tempel. */
    Bitmap wideCard, iconCard;
    long lastOpened;
    /** Belum terpasang; membukanya menawarkan unduhan. */
    boolean missing;

    String pkg() { return name.getPackageName(); }

    String categoryName() {
        switch (category) {
            case TONTONAN: return "Tontonan";
            case GAME: return "Game";
            case MUSIK: return "Musik";
            default: return "Alat";
        }
    }
}
