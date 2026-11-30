package org.photonflight.plugin.colorizer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A gradient through evenly spaced colors. */
record Palette(int... stops) {

    static final String CUSTOM = "Custom";

    private static final Map<String, Palette> NAMED = new LinkedHashMap<>();

    static {
        NAMED.put("Terrain", new Palette(0x1f6f4a, 0x5fa55a, 0xb8c779, 0xe6d8a1, 0xc09a6b, 0x8a6548, 0xf5f5f5));
        NAMED.put("Viridis", new Palette(0x440154, 0x482878, 0x3e4a89, 0x31688e, 0x26828e,
                0x1f9e89, 0x35b779, 0x6ece58, 0xb5de2b, 0xfde725));
        NAMED.put("Turbo", new Palette(0x30123b, 0x4145ab, 0x4675ed, 0x39a2fc, 0x1bcfd4, 0x24eca6, 0x61fc6c, 0xa4fc3b,
                0xd1e834, 0xf3c63a, 0xfe9b2d, 0xf36315, 0xd93806, 0xb11901, 0x7a0402));
        NAMED.put("Heat", new Palette(0x000004, 0x1b0c41, 0x4a0c6b, 0x781c6d, 0xa52c60,
                0xcf4446, 0xed6925, 0xfb9b06, 0xf7d13d, 0xfcffa4));
        NAMED.put("Ocean", new Palette(0x08306b, 0x2171b5, 0x6baed6, 0xdeebf7));
        NAMED.put("Gray", new Palette(0x1a1a1a, 0xffffff));
    }

    /** The choices for a user, {@link #CUSTOM} last. */
    static List<String> names() {
        var names = new ArrayList<>(NAMED.keySet());
        names.add(CUSTOM);
        return names;
    }

    static Palette named(String name) {
        return NAMED.get(name);
    }

    /** The color at {@code position}, from 0 to 1. */
    int at(double position) {
        double scaled = Math.clamp(position, 0, 1) * (stops.length - 1);
        int index = Math.min((int) scaled, stops.length - 2);
        return Rgb.mix(stops[index], stops[index + 1], scaled - index);
    }
}
