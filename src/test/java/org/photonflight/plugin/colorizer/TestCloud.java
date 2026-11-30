package org.photonflight.plugin.colorizer;

import org.photonflight.core.PhotonCore;
import org.photonflight.core.dataset.DatasetEditor;
import org.photonflight.core.dataset.LasDatasetDecoder;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.DoubleBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** A square of points, 1 apart, in a LAS file that Core has loaded. Intensities and classes count up by column. */
final class TestCloud {

    static final double X = 500_000, Y = 4_000_000;

    final PhotonCore core = new PhotonCore();
    final Path file;
    final int side;

    /** @param color of every point, or null for a file without color */
    TestCloud(Path folder, int side, DoubleBinaryOperator height, Integer color) throws IOException {
        this.side = side;
        this.file = folder.resolve("cloud.las");
        int record = color == null ? 20 : 26, points = side * side;
        ByteBuffer las = ByteBuffer.allocate(227 + points * record).order(ByteOrder.LITTLE_ENDIAN);
        las.put(0, "LASF".getBytes(StandardCharsets.US_ASCII)).put(24, (byte) 1).put(25, (byte) 2);
        las.putShort(94, (short) 227).putInt(96, 227);
        las.put(104, (byte) (color == null ? 0 : 2)).putShort(105, (short) record).putInt(107, points).putInt(111, points);
        double[] offset = {X, Y, 0};
        for (int axis = 0; axis < 3; axis++) {
            las.putDouble(131 + axis * 8, 0.001).putDouble(155 + axis * 8, offset[axis]);
        }
        for (int i = 0; i < points; i++) {
            int at = 227 + i * record, x = i % side, y = i / side;
            las.putInt(at, x * 1000).putInt(at + 4, y * 1000).putInt(at + 8, (int) Math.round(height.applyAsDouble(x, y) * 1000));
            las.putShort(at + 12, (short) (x * 10)).put(at + 14, (byte) 0b00001001).put(at + 15, (byte) (x % 5));
            if (color == null) continue;
            for (int channel = 0; channel < 3; channel++) {
                las.putShort(at + 20 + channel * 2, (short) ((color >> (16 - 8 * channel) & 0xff) * 257));
            }
        }
        Files.write(file, las.array());
        core.replaceDataset(new LasDatasetDecoder().decode(file, progress -> {}));
    }

    void pin(double x, double y, double z, String text) {
        var edit = edit();
        edit.addAnnotation(X + x, Y + y, z, text);
        core.commitEdit(edit);
    }

    DatasetEditor edit() {
        return new DatasetEditor(core.getActiveDataset(), core.getAnnotations());
    }

    /** Runs a processor as Core does; returns whether it changed anything. Values alternate with their keys. */
    boolean run(PointProcessor processor, String... parameters) throws Exception {
        var values = new java.util.HashMap<String, String>();
        for (int i = 0; i < parameters.length; i += 2) {
            assertTrue(processor.getParameters().stream().map(ProcessorParameter::key).toList().contains(parameters[i]), parameters[i]);
            values.put(parameters[i], parameters[i + 1]);
        }
        DatasetEditor edit = edit();
        processor.process(edit, new Context(ProcessorParameter.resolve(processor.getParameters(), values)));
        if (edit.hasChanges()) core.commitEdit(edit);
        return edit.hasChanges();
    }

    int color(int x, int y) {
        DatasetEditor edit = edit();
        long i = (long) y * side + x;
        return edit.red(i) << 16 | edit.green(i) << 8 | edit.blue(i);
    }

    private record Context(Map<String, String> parameters) implements ProcessorContext {
        @Override
        public String operationId() {
            return "test";
        }

        @Override
        public void progress(double fraction, String message) {
            assertTrue(fraction >= 0 && fraction <= 1, "progress " + fraction);
        }
    }
}
