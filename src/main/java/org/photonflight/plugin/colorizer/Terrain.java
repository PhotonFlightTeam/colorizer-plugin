package org.photonflight.plugin.colorizer;

import java.util.Arrays;
import java.util.function.IntToDoubleFunction;

/** A height map of the cloud, seen from above. Cells without points continue the ones next to them. */
final class Terrain {

    private static final int MAX_CELLS = 2_000_000;
    private static final int GROUND_CELLS = 512; // along the longer side
    private static final double OBJECT_HEIGHT = 0.5, OBJECT_SLOPE = 0.5; // what stands out, in cells
    private static final int RELAX_PASSES = 100;

    private final double left, bottom, cell;
    private final int columns, rows;
    private final int[] counts;
    private double[] heights;

    private Terrain(Cloud cloud, double cell, Cloud.Range across, Cloud.Range up) {
        this.cell = cell;
        this.left = across.low();
        this.bottom = up.low();
        this.columns = (int) (across.size() / cell) + 1;
        this.rows = (int) (up.size() / cell) + 1;
        this.counts = new int[columns * rows];
        cloud.forEach(i -> counts[index(cloud, i)]++);
    }

    /** The surface, at a resolution of about this many points per cell. */
    static Terrain surface(Cloud cloud, double pointsPerCell) {
        Cloud.Range across = cloud.range(cloud::x), up = cloud.range(cloud::y);
        double extent = extent(across, up);
        double area = Math.max(across.size(), extent / 1000) * Math.max(up.size(), extent / 1000);
        double cells = Math.clamp(cloud.size() / pointsPerCell, 1, MAX_CELLS);
        var terrain = new Terrain(cloud, Math.max(Math.sqrt(area / cells), extent / 10_000), across, up);
        terrain.heights = terrain.mean(cloud, cloud::z);
        terrain.fillGaps();
        terrain.smooth();
        return terrain;
    }

    /**
     * The ground, without objects up to {@code objectSize} in diameter. Starting with the lowest points of
     * every cell, whatever stands out from ever wider surroundings is taken away; a hill doesn't stand out
     * as suddenly as a tree or a building (a progressive morphological filter).
     */
    static Terrain ground(Cloud cloud, double objectSize) {
        Cloud.Range across = cloud.range(cloud::x), up = cloud.range(cloud::y);
        double extent = extent(across, up);
        double cell = extent / Math.clamp(Math.sqrt(cloud.size() / 2.0), 1, GROUND_CELLS);
        var terrain = new Terrain(cloud, cell, across, up);
        double lowest = cloud.range(cloud::z).low(); // below that, it's noise

        terrain.heights = new double[terrain.counts.length];
        Arrays.fill(terrain.heights, Double.POSITIVE_INFINITY);
        cloud.forEach(i -> {
            int index = terrain.index(cloud, i);
            terrain.heights[index] = Math.min(terrain.heights[index], Math.max(lowest, cloud.z(i)));
        });
        terrain.fillGaps();

        double[] opened = terrain.heights;
        boolean[] object = new boolean[opened.length];
        int largest = (int) Math.ceil(objectSize / 2 / cell);
        for (int radius = 1, previous = 0; previous < largest; previous = radius, radius = Math.min(radius * 2, largest)) {
            double[] next = terrain.extreme(terrain.extreme(opened, radius, true), radius, false);
            double step = cell * (OBJECT_HEIGHT + OBJECT_SLOPE * 2 * (radius - previous));
            for (int i = 0; i < next.length; i++) object[i] |= opened[i] - next[i] > step;
            opened = next;
        }
        for (int i = 0; i < object.length; i++) if (object[i]) terrain.heights[i] = Double.POSITIVE_INFINITY;
        terrain.fillGaps();
        terrain.relax(object);
        terrain.smooth();
        return terrain;
    }

    private static double extent(Cloud.Range across, Cloud.Range up) {
        double extent = Math.max(across.size(), up.size());
        return extent > 0 ? extent : 1; // a single vertical line
    }

    double cell() {
        return cell;
    }

    double height(double x, double y) {
        double column = Math.clamp((x - left) / cell - 0.5, 0, columns - 1);
        double row = Math.clamp((y - bottom) / cell - 0.5, 0, rows - 1);
        int column0 = (int) column, row0 = (int) row;
        int column1 = Math.min(column0 + 1, columns - 1), row1 = Math.min(row0 + 1, rows - 1);
        double across = column - column0, up = row - row0;
        double lower = heights[row0 * columns + column0] * (1 - across) + heights[row0 * columns + column1] * across;
        double upper = heights[row1 * columns + column0] * (1 - across) + heights[row1 * columns + column1] * across;
        return lower * (1 - up) + upper * up;
    }

    /** How far the surface rises to the east, per unit of distance. */
    double slopeX(double x, double y) {
        return (height(x + cell, y) - height(x - cell, y)) / (2 * cell);
    }

    /** How far the surface rises to the north, per unit of distance. */
    double slopeY(double x, double y) {
        return (height(x, y + cell) - height(x, y - cell)) / (2 * cell);
    }

    /** How far the surface rises in its steepest direction, per unit of distance. */
    double slope(double x, double y) {
        return Math.hypot(slopeX(x, y), slopeY(x, y));
    }

    /** Points per unit of area. */
    double density(Cloud cloud, int point) {
        return counts[index(cloud, point)] / (cell * cell);
    }

    /** How far points typically are from the surface, per cell; see {@link #at}. */
    double[] roughness(Cloud cloud) {
        double[] values = mean(cloud, i -> {
            double off = cloud.z(i) - height(cloud.x(i), cloud.y(i));
            return off * off;
        });
        for (int i = 0; i < values.length; i++) values[i] = Math.sqrt(values[i]);
        return values;
    }

    double at(double[] values, Cloud cloud, int point) {
        return values[index(cloud, point)];
    }

    private int index(Cloud cloud, int point) {
        int column = (int) Math.clamp((cloud.x(point) - left) / cell, 0, columns - 1);
        int row = (int) Math.clamp((cloud.y(point) - bottom) / cell, 0, rows - 1);
        return row * columns + column;
    }

    /// Infinite for cells without points
    private double[] mean(Cloud cloud, IntToDoubleFunction value) {
        double[] sums = new double[counts.length];
        cloud.forEach(i -> sums[index(cloud, i)] += value.applyAsDouble(i));
        for (int i = 0; i < sums.length; i++) sums[i] = counts[i] > 0 ? sums[i] / counts[i] : Double.POSITIVE_INFINITY;
        return sums;
    }

    /// Spreads out from the cells that have points
    private void fillGaps() {
        int[] queue = new int[heights.length];
        int end = 0;
        for (int i = 0; i < heights.length; i++) if (Double.isFinite(heights[i])) queue[end++] = i;
        for (int next = 0; next < end; next++) {
            int index = queue[next], column = index % columns;
            int[] neighbors = {column > 0 ? index - 1 : -1, column < columns - 1 ? index + 1 : -1,
                    index - columns, index + columns};
            for (int neighbor : neighbors) {
                if (neighbor < 0 || neighbor >= heights.length || Double.isFinite(heights[neighbor])) continue;
                heights[neighbor] = heights[index];
                queue[end++] = neighbor;
            }
        }
    }

    /// Lets the height of these cells follow from the ones around them
    private void relax(boolean[] cells) {
        for (int pass = 0; pass < RELAX_PASSES; pass++) {
            for (int i = 0; i < cells.length; i++) {
                int column = i % columns, row = i / columns;
                if (!cells[i]) continue;
                heights[i] = (heights[column > 0 ? i - 1 : i] + heights[column < columns - 1 ? i + 1 : i]
                        + heights[row > 0 ? i - columns : i] + heights[row < rows - 1 ? i + columns : i]) / 4;
            }
        }
    }

    private void smooth() {
        double[] smooth = new double[heights.length];
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                double sum = 0;
                int count = 0;
                for (int r = Math.max(0, row - 1); r <= Math.min(rows - 1, row + 1); r++) {
                    for (int c = Math.max(0, column - 1); c <= Math.min(columns - 1, column + 1); c++, count++) {
                        sum += heights[r * columns + c];
                    }
                }
                smooth[row * columns + column] = sum / count;
            }
        }
        heights = smooth;
    }

    /// The lowest or highest value within a square around every cell
    private double[] extreme(double[] values, int radius, boolean lowest) {
        return extremeAlong(extremeAlong(values, radius, lowest, 1, columns), radius, lowest, columns, rows);
    }

    private static double[] extremeAlong(double[] values, int radius, boolean lowest, int stride, int length) {
        double[] result = new double[values.length];
        for (int index = 0; index < values.length; index++) {
            int position = index / stride % length;
            double best = values[index];
            for (int at = Math.max(0, position - radius); at <= Math.min(length - 1, position + radius); at++) {
                double value = values[index + (at - position) * stride];
                best = lowest ? Math.min(best, value) : Math.max(best, value);
            }
            result[index] = best;
        }
        return result;
    }
}
