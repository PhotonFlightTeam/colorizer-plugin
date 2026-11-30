package org.photonflight.plugin.colorizer;

/** Colors as 0xRRGGBB. */
final class Rgb {

    /** For points without a color of their own. */
    static final int NEUTRAL = 0xb0b0b0;

    static int of(double red, double green, double blue) {
        return channel(red) << 16 | channel(green) << 8 | channel(blue);
    }

    static int red(int rgb) {
        return rgb >> 16 & 0xff;
    }

    static int green(int rgb) {
        return rgb >> 8 & 0xff;
    }

    static int blue(int rgb) {
        return rgb & 0xff;
    }

    static double brightness(int rgb) {
        return 0.299 * red(rgb) + 0.587 * green(rgb) + 0.114 * blue(rgb);
    }

    /** {@code share} 0 is the first color, 1 the second. */
    static int mix(int first, int second, double share) {
        return of(red(first) + (red(second) - red(first)) * share,
                green(first) + (green(second) - green(first)) * share,
                blue(first) + (blue(second) - blue(first)) * share);
    }

    static int scale(int rgb, double factor) {
        return of(red(rgb) * factor, green(rgb) * factor, blue(rgb) * factor);
    }

    private static int channel(double value) {
        return (int) Math.round(Math.clamp(value, 0, 255));
    }

    private Rgb() {}
}
