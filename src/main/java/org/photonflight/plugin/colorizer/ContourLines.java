package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.List;

@AutoService(PointProcessor.class)
public final class ContourLines extends ColorProcessor {

    private static final int AUTOMATIC_LINES = 15;
    private static final int MAX_LINES = 10_000;
    private static final int MAJOR = 5;
    private static final double POINTS_PER_CELL = 15;
    private static final double LEVEL = 0.02; // otherwise, all of a level surface would be a line
    private static final double STEEP = 0.2; // and all of a cliff

    @Inject
    public ContourLines(History history) {
        super(history, "contour-lines", "Contour lines", "Draws lines along the surface at regular heights, like on a map.");
    }

    @Override
    public List<ProcessorParameter> getParameters() {
        return List.of(
                length("interval", "Interval", "The height between lines."),
                length("width", "Line width", "Both are in the point cloud's units."),
                ProcessorParameter.bool("major", "Emphasize every fifth line", true),
                ProcessorParameter.color("color", "Color", 0x2b2118),
                share("strength", "Strength", 0.9));
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        Cloud.Range heights = cloud.range(cloud::z);
        if (!(heights.size() > 0)) return;
        double interval = context.doubleParameter("interval"), width = context.doubleParameter("width");
        double step = interval > 0 ? interval : niceStep(heights.size() / AUTOMATIC_LINES);
        if (heights.size() / step > MAX_LINES) throw new IllegalArgumentException("The interval is too small for this point cloud");

        var surface = Terrain.surface(cloud, POINTS_PER_CELL);
        double halfWidth = (width > 0 ? width : Math.max(cloud.extent() / 700, surface.cell())) / 2;
        boolean major = context.booleanParameter("major");
        double strength = context.doubleParameter("strength");
        int color = context.colorParameter("color");
        context.progress(0.5, "Drawing lines");

        cloud.forEach(i -> {
            double x = cloud.x(i), y = cloud.y(i), height = surface.height(x, y);
            long line = Math.round(height / step);
            // How far away the line is along the surface, so that lines are equally wide on every slope
            double off = Math.abs(height - line * step), distance = off / Math.max(surface.slope(x, y), LEVEL);
            if (off <= step * STEEP && distance <= halfWidth * (major && line % MAJOR == 0 ? 2 : 1)) colors[i] = Rgb.mix(colors[i], color, strength);
        });
    }

    /** 1, 2 or 5 times a power of ten. */
    static double niceStep(double about) {
        double power = Math.pow(10, Math.floor(Math.log10(about)));
        double digit = about / power;
        return power * (digit < 1.5 ? 1 : digit < 3.5 ? 2 : digit < 7.5 ? 5 : 10);
    }
}
