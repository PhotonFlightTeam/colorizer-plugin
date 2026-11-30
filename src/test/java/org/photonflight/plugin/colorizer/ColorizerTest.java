package org.photonflight.plugin.colorizer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.photonflight.core.processing.PointProcessor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ColorizerTest {

    @TempDir
    Path folder;

    private final History history = new History();
    private final ColorByValue byValue = new ColorByValue(history);
    private final AdjustColors adjust = new AdjustColors(history);
    private final Highlight highlight = new Highlight(history);
    private final PaintAtPins paint = new PaintAtPins(history);
    private final Undo undo = new Undo(history);
    private final RestoreColors restore = new RestoreColors(history);

    private TestCloud ramp(Integer color) throws Exception {
        return new TestCloud(folder, 60, (x, y) -> x / 2, color);
    }

    private static void fails(String message, TestCloud cloud, PointProcessor processor, String... parameters) {
        var error = assertThrows(IllegalArgumentException.class, () -> cloud.run(processor, parameters));
        assertEquals(message, error.getMessage());
        assertEquals(1, cloud.core.getActiveDataset().metadata().getRevision());
    }

    @Test
    void everyProcessorHasAnIdNameAndDescription() {
        var all = List.of(byValue, adjust, highlight, paint, undo, restore, new Flood(history), new ContourLines(history), new ReliefShading(history));
        assertEquals(all.size(), all.stream().map(PointProcessor::getId).distinct().count());
        for (PointProcessor processor : all) {
            assertTrue(processor.getId().matches("colorizer\\.[a-z-]+"));
            assertFalse(processor.getName().isBlank() || processor.getDescription().isBlank());
            assertNotNull(processor.getParameters());
        }
    }

    @Test
    void colorsByHeight() throws Exception {
        TestCloud cloud = ramp(null);
        assertTrue(cloud.run(byValue, "palette", "Custom", "low", "#000000", "high", "#ffffff", "extremes", "0"));
        assertEquals(0, cloud.color(0, 5));
        assertEquals(0xffffff, cloud.color(59, 5));
        assertEquals(128, Rgb.red(cloud.color(30, 5)), 3);

        cloud.run(byValue, "palette", "Custom", "low", "#000000", "high", "#ffffff", "extremes", "0", "reverse", "true");
        assertEquals(0xffffff, cloud.color(0, 5));
        cloud.run(byValue, "palette", "Custom", "low", "#000000", "high", "#ffffff", "bands", "2");
        assertEquals(0, cloud.color(25, 5));
        assertEquals(0xffffff, cloud.color(35, 5));
    }

    @Test
    void mixesWithTheColorsSoFar() throws Exception {
        TestCloud cloud = ramp(0xff0000);
        cloud.run(byValue, "palette", "Custom", "low", "#0000ff", "high", "#0000ff", "strength", "0.5");
        assertEquals(0x800080, cloud.color(3, 3));
        assertFalse(cloud.run(byValue, "strength", "0"));
    }

    @Test
    void measuresEveryValue() throws Exception {
        // West half level, east half steep, with a tower on the level half and bumps in the steep half's north
        TestCloud cloud = new TestCloud(folder, 80, (x, y) -> {
            if (x >= 18 && x <= 21 && y >= 38 && y <= 41) return 30;
            return x < 40 ? 0 : (x - 40) + (y > 50 ? (x + y) % 2 * 4 : 0);
        }, null);
        cloud.pin(70, 20, 30, "");
        String[] white = {"palette", "Custom", "low", "#000000", "high", "#ffffff", "extremes", "0"};

        assertTrue(gray(cloud, "Height above ground", white, 19, 39) > 200, "tower");
        assertTrue(gray(cloud, "Height above ground", white, 5, 5) < 20, "level ground");
        assertTrue(gray(cloud, "Height above ground", white, 70, 10) < 100, "a slope is ground");
        assertTrue(gray(cloud, "Slope", white, 70, 10) > gray(cloud, "Slope", white, 5, 5) + 50);
        assertTrue(gray(cloud, "Roughness", white, 70, 70) > gray(cloud, "Roughness", white, 70, 10) + 10);
        assertTrue(gray(cloud, "Intensity", white, 79, 10) > gray(cloud, "Intensity", white, 5, 10) + 200);
        assertEquals(0, gray(cloud, "Distance from pins", white, 70, 20), 1);
        assertTrue(gray(cloud, "Distance from pins", white, 0, 79) > 240);
        assertTrue(gray(cloud, "Distance from center", white, 40, 40) < 5);
        assertTrue(gray(cloud, "West to east", white, 79, 40) > 250);
        assertTrue(gray(cloud, "South to north", white, 40, 0) < 5);
        assertTrue(cloud.run(byValue, "value", "Density"));
    }

    private int gray(TestCloud cloud, String value, String[] palette, int x, int y) throws Exception {
        var parameters = new java.util.ArrayList<>(List.of(palette));
        parameters.addAll(List.of("value", value));
        cloud.run(byValue, parameters.toArray(String[]::new));
        return Rgb.red(cloud.color(x, y));
    }

    @Test
    void shadesSlopesButNotLevelGround() throws Exception {
        TestCloud cloud = new TestCloud(folder, 60, (x, y) -> x < 20 ? 0 : x < 40 ? x - 20 : 60 - x, null);
        var shading = new ReliefShading(history);
        cloud.run(shading, "direction", "270", "exaggeration", "1"); // from the west, where the first slope faces
        assertEquals(Rgb.NEUTRAL, cloud.color(8, 30));
        assertTrue(Rgb.red(cloud.color(30, 30)) > 180 && Rgb.red(cloud.color(50, 30)) < 120);
    }

    @Test
    void drawsContourLines() throws Exception {
        TestCloud cloud = new TestCloud(folder, 60, (x, y) -> x / 2, 0xffffff);
        cloud.run(new ContourLines(history), "interval", "5", "width", "2", "color", "#000000", "strength", "1", "major", "false");
        assertEquals(0, cloud.color(20, 30));
        for (int x : new int[]{15, 16, 17, 23, 24, 25}) assertEquals(0xffffff, cloud.color(x, 30), "at " + x);
        assertEquals(List.of(1.0, 2.0, 5.0, 10.0, 0.2),
                List.of(ContourLines.niceStep(1.2), ContourLines.niceStep(2.4), ContourLines.niceStep(5.1), ContourLines.niceStep(8), ContourLines.niceStep(0.21)));
    }

    @Test
    void doesNotDrawAbsurdlyManyLines() throws Exception {
        fails("The interval is too small for this point cloud", ramp(null), new ContourLines(history), "interval", "0.0001");
    }

    @Test
    void floodsOnlyWhatIsBelowTheWater() throws Exception {
        TestCloud cloud = ramp(0xffffff);
        cloud.run(new Flood(history), "level", "50", "shore", "false", "color", "#0000ff");
        assertEquals(0xffffff, cloud.color(45, 3));
        assertTrue(Rgb.red(cloud.color(0, 3)) < Rgb.red(cloud.color(25, 3)) && Rgb.red(cloud.color(25, 3)) < 255);
    }

    @Test
    void highlightsRanges() throws Exception {
        TestCloud cloud = ramp(0x804020);
        cloud.run(highlight, "from", "50", "color", "#00ff00", "strength", "1", "class", "3", "others", "Turn gray");
        assertEquals(0x00ff00, cloud.color(48, 2));
        assertEquals(Rgb.red(cloud.color(47, 2)), Rgb.blue(cloud.color(47, 2)), "another class");
        assertEquals(Rgb.red(cloud.color(8, 2)), Rgb.blue(cloud.color(8, 2)), "too low");
        cloud.run(highlight, "maxIntensity", "100", "color", "#ff0000", "strength", "1");
        assertEquals(0xff0000, cloud.color(10, 2));
        assertEquals(0x00ff00, cloud.color(48, 2));
    }

    @Test
    void rejectsEmptyRanges() throws Exception {
        TestCloud cloud = ramp(null);
        fails("From height must not be above To height", cloud, highlight, "from", "60", "to", "40");
        fails("Minimum intensity must not be above Maximum intensity", cloud, highlight, "minIntensity", "9", "maxIntensity", "8");
    }

    @Test
    void paintsAroundPins() throws Exception {
        TestCloud cloud = new TestCloud(folder, 60, (x, y) -> x == 22 ? 50 : 0, 0xffffff);
        cloud.pin(20, 20, 0, "pothole (57%)");
        cloud.pin(50, 50, 0, "tree");
        cloud.run(paint, "radius", "5", "color", "#ff0000", "softness", "0", "strength", "1", "text", "POTHOLE");
        assertEquals(0xff0000, cloud.color(20, 20));
        assertEquals(0xff0000, cloud.color(24, 20));
        assertEquals(0xffffff, cloud.color(22, 20), "too high");
        assertEquals(0xffffff, cloud.color(26, 20));
        assertEquals(0xffffff, cloud.color(50, 50));

        cloud.run(paint, "radius", "5", "color", "#0000ff", "softness", "1", "strength", "1", "shape", "Column");
        assertEquals(0x0000ff, cloud.color(20, 20));
        assertNotEquals(0xffffff, cloud.color(22, 20));
        assertNotEquals(0x0000ff, cloud.color(53, 50));
        assertNotEquals(0xffffff, cloud.color(53, 50));
    }

    @Test
    void needsPins() throws Exception {
        TestCloud cloud = ramp(null);
        fails("Add a pin first", cloud, paint);
        fails("No pin contains \"tree\"", cloud, paint, "text", " tree ");
        fails("Add a pin first", cloud, byValue, "value", "Distance from pins");
    }

    @Test
    void adjustsColors() throws Exception {
        TestCloud cloud = ramp(0x804020);
        assertFalse(cloud.run(adjust), "the defaults change nothing");
        cloud.run(adjust, "invert", "true");
        assertEquals(0x7fbfdf, cloud.color(1, 1));
        cloud.run(adjust, "invert", "true");
        cloud.run(adjust, "hue", "120");
        assertEquals(0x208040, cloud.color(1, 1));
        cloud.run(adjust, "saturation", "-100");
        assertEquals(Rgb.red(cloud.color(1, 1)), Rgb.green(cloud.color(1, 1)));
        cloud.run(adjust, "brightness", "100");
        assertEquals(0xffffff, cloud.color(1, 1));
    }

    @Test
    void undoesRunsInOrder() throws Exception {
        TestCloud cloud = ramp(0x804020);
        cloud.run(adjust, "hue", "120");
        cloud.run(byValue);
        assertTrue(cloud.run(undo));
        assertEquals(0x208040, cloud.color(9, 9));
        assertTrue(cloud.run(undo));
        assertEquals(0x804020, cloud.color(9, 9));
        assertThrows(IllegalArgumentException.class, () -> cloud.run(undo));
    }

    @Test
    void undoIsForTheCurrentDatasetOnly() throws Exception {
        ramp(0x804020).run(byValue);
        TestCloud other = ramp(0x804020);
        fails("There is nothing to undo", other, undo);
    }

    @Test
    void restoresTheColorsOfTheFile() throws Exception {
        TestCloud cloud = ramp(0x804020);
        cloud.run(byValue);
        cloud.run(adjust, "invert", "true");
        assertTrue(cloud.run(restore));
        assertEquals(0x804020, cloud.color(9, 9));
        assertTrue(cloud.run(undo), "restoring can be undone");
        assertNotEquals(0x804020, cloud.color(9, 9));

        Files.write(cloud.file, new byte[]{1, 2, 3});
        assertThrows(IllegalArgumentException.class, () -> cloud.run(restore));
    }

    @Test
    void restoresCloudsWithoutColorToGray() throws Exception {
        TestCloud cloud = ramp(null);
        assertFalse(cloud.run(restore));
        cloud.run(byValue);
        cloud.run(restore);
        assertEquals(Rgb.NEUTRAL, cloud.color(9, 9));
    }

    @Test
    void treatsAnEmptyColorChannelAsNoColor() throws Exception {
        TestCloud cloud = ramp(0);
        assertFalse(cloud.run(highlight, "class", "99"));
        cloud.run(highlight, "class", "3", "color", "#ff0000", "strength", "1");
        assertEquals(0xff0000, cloud.color(3, 3));
        assertEquals(Rgb.NEUTRAL, cloud.color(4, 3));
        cloud.run(undo);
        assertEquals(0, cloud.color(4, 3));
    }

    @Test
    void handlesSinglePointsAndLevelClouds() throws Exception {
        for (int side : new int[]{1, 2, 30}) {
            TestCloud cloud = new TestCloud(folder, side, (x, y) -> 0, null);
            cloud.pin(0, 0, 0, "");
            for (String value : List.of("Height", "Height above ground", "Slope", "Roughness", "Intensity", "Density",
                    "Distance from pins", "Distance from center", "West to east", "South to north")) {
                cloud.run(byValue, "value", value);
            }
            for (PointProcessor processor : List.of(new Flood(history), new ContourLines(history), new ReliefShading(history), highlight, paint)) {
                cloud.run(processor);
            }
        }
    }
}
