package com.kaca.launcher;

/** Kota beserta letaknya. zone: 7 = WIB, 8 = WITA, 9 = WIT. */
final class City {
    final String name;
    final double lat, lng;
    final int zone;

    City(String name, double lat, double lng, int zone) { this.name = name; this.lat = lat; this.lng = lng; this.zone = zone; }

    static City find(String name) {
        for (City c : ALL) if (c.name.equals(name)) return c;
        return null;
    }

    /** Kota di daftar yang paling dekat dengan suatu titik. */
    static City nearest(double lat, double lng) {
        City best = ALL[0];
        for (City c : ALL) if (c.km(lat, lng) < best.km(lat, lng)) best = c;
        return best;
    }

    double km(double la, double ln) {
        double x = (ln - lng) * Math.cos(Math.toRadians(lat)), y = la - lat;
        return Math.sqrt(x * x + y * y) * 111.2;
    }

    private static City c(String n, double a, double b, int z) { return new City(n, a, b, z); }

    static final City[] ALL = {
        c("Ambon", -3.70, 128.18, 9), c("Balikpapan", -1.27, 116.83, 8), c("Banda Aceh", 5.55, 95.32, 7),
        c("Bandar Lampung", -5.43, 105.26, 7), c("Bandung", -6.92, 107.61, 7), c("Banjarmasin", -3.32, 114.59, 8),
        c("Banyuwangi", -8.22, 114.37, 7), c("Batam", 1.13, 104.05, 7), c("Bekasi", -6.24, 106.99, 7),
        c("Bengkulu", -3.80, 102.27, 7), c("Biak", -1.18, 136.08, 9), c("Bima", -8.46, 118.73, 8),
        c("Binjai", 3.60, 98.49, 7), c("Bogor", -6.60, 106.80, 7), c("Bukittinggi", -0.31, 100.37, 7),
        c("Cilacap", -7.73, 109.01, 7), c("Cilegon", -6.02, 106.05, 7), c("Cirebon", -6.73, 108.55, 7),
        c("Denpasar", -8.66, 115.22, 8), c("Depok", -6.40, 106.82, 7), c("Dumai", 1.67, 101.45, 7),
        c("Garut", -7.21, 107.90, 7), c("Gorontalo", 0.54, 123.06, 8), c("Jakarta", -6.18, 106.83, 7),
        c("Jambi", -1.61, 103.61, 7), c("Jayapura", -2.54, 140.70, 9), c("Jember", -8.17, 113.70, 7),
        c("Karang Baru, Aceh Tamiang", 4.30, 98.05, 7), c("Karawang", -6.31, 107.30, 7), c("Kediri", -7.82, 112.01, 7),
        c("Kendari", -3.99, 122.52, 8), c("Kuala Simpang", 4.28, 98.06, 7), c("Kupang", -10.18, 123.60, 8),
        c("Langsa", 4.47, 97.97, 7), c("Lhokseumawe", 5.18, 97.14, 7), c("Lubuklinggau", -3.30, 102.86, 7),
        c("Madiun", -7.63, 111.52, 7), c("Magelang", -7.48, 110.22, 7), c("Makassar", -5.14, 119.42, 8),
        c("Malang", -7.98, 112.63, 7), c("Mamuju", -2.68, 118.89, 8), c("Manado", 1.48, 124.85, 8),
        c("Manokwari", -0.86, 134.06, 9), c("Mataram", -8.58, 116.12, 8), c("Medan", 3.59, 98.67, 7),
        c("Merauke", -8.49, 140.40, 9), c("Meulaboh", 4.14, 96.13, 7), c("Nabire", -3.37, 135.50, 9),
        c("Padang", -0.95, 100.35, 7), c("Padangsidimpuan", 1.38, 99.27, 7), c("Palangka Raya", -2.21, 113.92, 7),
        c("Palembang", -2.99, 104.76, 7), c("Palopo", -2.99, 120.20, 8), c("Palu", -0.90, 119.87, 8),
        c("Pangkalpinang", -2.13, 106.11, 7), c("Parepare", -4.01, 119.63, 8), c("Pekalongan", -6.89, 109.67, 7),
        c("Pekanbaru", 0.51, 101.45, 7), c("Pematangsiantar", 2.96, 99.06, 7), c("Pontianak", -0.03, 109.33, 7),
        c("Purwokerto", -7.42, 109.23, 7), c("Samarinda", -0.50, 117.15, 8), c("Semarang", -6.99, 110.42, 7),
        c("Serang", -6.12, 106.15, 7), c("Sibolga", 1.74, 98.78, 7), c("Sigli", 5.38, 95.96, 7),
        c("Singkawang", 0.91, 108.98, 7), c("Solo", -7.57, 110.82, 7), c("Sorong", -0.88, 131.26, 9),
        c("Subulussalam", 2.64, 98.00, 7), c("Sukabumi", -6.92, 106.93, 7), c("Surabaya", -7.26, 112.74, 7),
        c("Takengon", 4.63, 96.84, 7), c("Tangerang", -6.18, 106.63, 7), c("Tanjungpinang", 0.92, 104.45, 7),
        c("Tanjung Selor", 2.84, 117.37, 8), c("Tarakan", 3.33, 117.59, 8), c("Tasikmalaya", -7.33, 108.22, 7),
        c("Tegal", -6.87, 109.14, 7), c("Ternate", 0.79, 127.38, 9), c("Timika", -4.55, 136.89, 9),
        c("Yogyakarta", -7.80, 110.37, 7)
    };
}
