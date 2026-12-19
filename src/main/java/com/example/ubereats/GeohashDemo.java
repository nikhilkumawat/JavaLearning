package com.example.ubereats;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reference Base32 Geohash encoder, decoder, and 9-cell neighborhood calculator
 * used in the Uber Eats Homepage HLD for nearby restaurant discovery.
 */
public final class GeohashDemo {

    private static final String BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz";

    public record BoundingBox(double minLat, double maxLat, double minLon, double maxLon) {
        public double centerLat() {
            return (minLat + maxLat) / 2.0;
        }

        public double centerLon() {
            return (minLon + maxLon) / 2.0;
        }
    }

    private GeohashDemo() {
    }

    public static String encode(double lat, double lon, int precision) {
        if (lat < -90.0 || lat > 90.0) {
            throw new IllegalArgumentException("lat out of range [-90, 90]: " + lat);
        }
        if (lon < -180.0 || lon > 180.0) {
            throw new IllegalArgumentException("lon out of range [-180, 180]: " + lon);
        }
        if (precision <= 0 || precision > 12) {
            throw new IllegalArgumentException("precision must be in [1, 12], got: " + precision);
        }

        double minLat = -90.0, maxLat = 90.0;
        double minLon = -180.0, maxLon = 180.0;
        boolean evenBit = true;
        int bit = 0;
        int ch = 0;
        StringBuilder hash = new StringBuilder(precision);

        while (hash.length() < precision) {
            if (evenBit) {
                double mid = (minLon + maxLon) / 2.0;
                if (lon >= mid) {
                    ch = (ch << 1) | 1;
                    minLon = mid;
                } else {
                    ch = ch << 1;
                    maxLon = mid;
                }
            } else {
                double mid = (minLat + maxLat) / 2.0;
                if (lat >= mid) {
                    ch = (ch << 1) | 1;
                    minLat = mid;
                } else {
                    ch = ch << 1;
                    maxLat = mid;
                }
            }
            evenBit = !evenBit;
            bit++;
            if (bit == 5) {
                hash.append(BASE32.charAt(ch));
                bit = 0;
                ch = 0;
            }
        }
        return hash.toString();
    }

    public static BoundingBox decodeBounds(String geohash) {
        if (geohash == null || geohash.isEmpty()) {
            throw new IllegalArgumentException("geohash must not be null or empty");
        }
        double minLat = -90.0, maxLat = 90.0;
        double minLon = -180.0, maxLon = 180.0;
        boolean evenBit = true;

        for (int i = 0; i < geohash.length(); i++) {
            int val = BASE32.indexOf(geohash.charAt(i));
            if (val < 0) {
                throw new IllegalArgumentException("Invalid base32 char in geohash: " + geohash.charAt(i));
            }
            for (int mask = 16; mask >= 1; mask >>= 1) {
                if (evenBit) {
                    double mid = (minLon + maxLon) / 2.0;
                    if ((val & mask) != 0) {
                        minLon = mid;
                    } else {
                        maxLon = mid;
                    }
                } else {
                    double mid = (minLat + maxLat) / 2.0;
                    if ((val & mask) != 0) {
                        minLat = mid;
                    } else {
                        maxLat = mid;
                    }
                }
                evenBit = !evenBit;
            }
        }
        return new BoundingBox(minLat, maxLat, minLon, maxLon);
    }

    /**
     * Returns the center geohash plus its 8 surrounding neighbor cells (up to 9 unique cells)
     * to avoid missing nearby restaurants across a geohash cell boundary.
     */
    public static List<String> centerAndNeighbors(String geohash) {
        BoundingBox box = decodeBounds(geohash);
        double latStep = box.maxLat - box.minLat;
        double lonStep = box.maxLon - box.minLon;
        double cLat = box.centerLat();
        double cLon = box.centerLon();
        int precision = geohash.length();

        Set<String> cells = new LinkedHashSet<>();
        for (int dLat = -1; dLat <= 1; dLat++) {
            for (int dLon = -1; dLon <= 1; dLon++) {
                double nLat = Math.max(-90.0, Math.min(90.0, cLat + dLat * latStep));
                double nLon = wrapLon(cLon + dLon * lonStep);
                cells.add(encode(nLat, nLon, precision));
            }
        }
        return List.copyOf(cells);
    }

    private static double wrapLon(double lon) {
        if (lon > 180.0) {
            return lon - 360.0;
        }
        if (lon < -180.0) {
            return lon + 360.0;
        }
        return lon;
    }
}
