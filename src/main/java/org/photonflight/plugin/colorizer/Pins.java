package org.photonflight.plugin.colorizer;

import java.util.Locale;

/** The positions of some of the dataset's pins. */
record Pins(double[] x, double[] y, double[] z) {

    private static final int MAX = 500; // every point is compared with every pin

    /** Pins whose text contains {@code text}, in any case; all of them if it's empty. */
    static Pins matching(Cloud cloud, String text) {
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        var pins = cloud.pins().stream().filter(pin -> pin.text().toLowerCase(Locale.ROOT).contains(wanted)).toList();
        if (pins.isEmpty()) {
            throw new IllegalArgumentException(wanted.isEmpty() ? "Add a pin first" : "No pin contains \"" + text.trim() + "\"");
        }
        if (pins.size() > MAX) throw new IllegalArgumentException("At most " + MAX + " pins can be used at once");
        return new Pins(pins.stream().mapToDouble(pin -> pin.x()).toArray(),
                pins.stream().mapToDouble(pin -> pin.y()).toArray(), pins.stream().mapToDouble(pin -> pin.z()).toArray());
    }

    /** From the closest pin. */
    double squaredDistance(double atX, double atY, double atZ) {
        double closest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < x.length; i++) {
            double dx = atX - x[i], dy = atY - y[i], dz = atZ - z[i];
            closest = Math.min(closest, dx * dx + dy * dy + dz * dz);
        }
        return closest;
    }

    /** From the closest pin, seen from above. */
    double squaredDistance(double atX, double atY) {
        double closest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < x.length; i++) {
            double dx = atX - x[i], dy = atY - y[i];
            closest = Math.min(closest, dx * dx + dy * dy);
        }
        return closest;
    }
}
