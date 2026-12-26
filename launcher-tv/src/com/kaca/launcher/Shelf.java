package com.kaca.launcher;

import java.util.ArrayList;
import java.util.List;

/** Satu rak tontonan beserta judulnya. */
final class Shelf {
    final String title;
    final List<Film> films = new ArrayList<>();
    Shelf(String title) { this.title = title; }
}
