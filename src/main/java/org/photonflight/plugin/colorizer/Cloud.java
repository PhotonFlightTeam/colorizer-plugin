package org.photonflight.plugin.colorizer;

import org.photonflight.core.dataset.DatasetEditor;
import org.photonflight.core.model.Annotation;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntToDoubleFunction;

/** The points of a dataset, and what processors commonly need to know about them. */
public final class Cloud {

    private static final int SAMPLES = 200_000;
    private static final double OUTLIERS = 0.001; // a few stray points shouldn't decide what's normal

    /** Limits of a value, leaving out its extremes. */
    record Range(double low, double high) {
        double size() {
            return high - low;
        }

        /** 0 at the low limit and 1 at the high one; everything else is inside. */
        double position(double value) {
            return size() > 0 ? Math.clamp((value - low) / size(), 0, 1) : 0.5;
        }

        double at(double position) {
            return low + size() * position;
        }
    }

    @FunctionalInterface
    interface PointAction {
        void accept(int point);
    }

    private final DatasetEditor editor;
    private final int size;

    Cloud(DatasetEditor editor) {
        // Colors are held in arrays
        if (editor.size() > Integer.MAX_VALUE - 8) throw new IllegalArgumentException("The point cloud is too large for this processor");
        this.editor = editor;
        this.size = (int) editor.size();
    }

    int size() {
        return size;
    }

    double x(int point) {
        return editor.x(point);
    }

    double y(int point) {
        return editor.y(point);
    }

    double z(int point) {
        return editor.z(point);
    }

    int intensity(int point) {
        return editor.intensity(point);
    }

    int classification(int point) {
        return editor.classification(point);
    }

    List<Annotation> pins() {
        return editor.annotations();
    }

    DatasetEditor editor() {
        return editor;
    }

    void forEach(PointAction action) {
        editor.forEach(index -> action.accept((int) index));
    }

    Range range(IntToDoubleFunction value) {
        return range(value, OUTLIERS);
    }

    /** Leaves out {@code extremes} (a share of the points) on each side. */
    Range range(IntToDoubleFunction value, double extremes) {
        int step = Math.max(1, size / SAMPLES);
        double[] samples = new double[(size - 1) / step + 1];
        for (int i = 0; i < samples.length; i++) samples[i] = value.applyAsDouble(i * step);
        Arrays.sort(samples);
        int first = Math.min((int) (samples.length * extremes), (samples.length - 1) / 2);
        return new Range(samples[first], samples[samples.length - 1 - first]);
    }

    /** How large the cloud is seen from above. */
    double extent() {
        return Math.max(range(this::x).size(), range(this::y).size());
    }

    /** The color of every point; {@link Rgb#NEUTRAL} if the cloud has none. */
    int[] colors() {
        int[] colors = new int[size];
        if (!editor.hasRgb()) Arrays.fill(colors, Rgb.NEUTRAL);
        else forEach(i -> colors[i] = editor.red(i) << 16 | editor.green(i) << 8 | editor.blue(i));
        return colors;
    }

    /** Stores the colors that differ from those before; returns whether any did. */
    boolean store(int[] before, int[] after) {
        if (Arrays.equals(before, after)) return false;
        editor.ensureRgb(Rgb.red(Rgb.NEUTRAL), Rgb.green(Rgb.NEUTRAL), Rgb.blue(Rgb.NEUTRAL));
        forEach(i -> {
            if (before[i] != after[i]) editor.setColor(i, Rgb.red(after[i]), Rgb.green(after[i]), Rgb.blue(after[i]));
        });
        return true;
    }
}
