package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.List;

@AutoService(PointProcessor.class)
public final class Highlight extends ColorProcessor {

    private static final String KEEP = "Keep", GRAY = "Turn gray", DARKEN = "Darken";

    @Inject
    public Highlight(History history) {
        super(history, "highlight", "Highlight", "Colors the points in a range of heights, intensities or classes, and can fade the others.");
    }

    @Override
    public List<ProcessorParameter> getParameters() {
        return List.of(
                percent("from", "From height (%)", 0).describedAs("Between the lowest and the highest points."),
                percent("to", "To height (%)", 100),
                ProcessorParameter.integer("minIntensity", "Minimum intensity", 0).range(0, 65_535),
                ProcessorParameter.integer("maxIntensity", "Maximum intensity", 65_535).range(0, 65_535),
                ProcessorParameter.integer("class", "Class", -1).range(-1, 255).describedAs("-1 is every class."),
                ProcessorParameter.color("color", "Color", 0xff9500),
                share("strength", "Strength", 0.8),
                ProcessorParameter.choice("others", "Other points", KEEP, List.of(KEEP, GRAY, DARKEN)));
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        Cloud.Range heights = cloud.range(cloud::z);
        double from = context.doubleParameter("from"), to = context.doubleParameter("to");
        if (from > to) throw new IllegalArgumentException("From height must not be above To height");
        // The stray points beyond the range belong to its ends
        double lowest = from <= 0 ? Double.NEGATIVE_INFINITY : heights.at(from / 100);
        double highest = to >= 100 ? Double.POSITIVE_INFINITY : heights.at(to / 100);
        int minIntensity = context.intParameter("minIntensity"), maxIntensity = context.intParameter("maxIntensity");
        if (minIntensity > maxIntensity) throw new IllegalArgumentException("Minimum intensity must not be above Maximum intensity");
        int wanted = context.intParameter("class"), color = context.colorParameter("color");
        double strength = context.doubleParameter("strength");
        String others = context.parameter("others");

        cloud.forEach(i -> {
            double z = cloud.z(i);
            int intensity = cloud.intensity(i);
            if (z >= lowest && z <= highest && intensity >= minIntensity && intensity <= maxIntensity
                    && (wanted < 0 || cloud.classification(i) == wanted)) {
                colors[i] = Rgb.mix(colors[i], color, strength);
            } else if (others.equals(GRAY)) {
                double gray = Rgb.brightness(colors[i]);
                colors[i] = Rgb.of(gray, gray, gray);
            } else if (others.equals(DARKEN)) {
                colors[i] = Rgb.scale(colors[i], 0.35);
            }
        });
    }
}
