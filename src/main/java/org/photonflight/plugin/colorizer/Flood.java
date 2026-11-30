package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.List;

@AutoService(PointProcessor.class)
public final class Flood extends ColorProcessor {

    private static final double SHALLOW = 0.45; // how much of the water's color is seen at its edge

    @Inject
    public Flood(History history) {
        super(history, "flood", "Flood", "Colors everything below a water level, more so where it's deeper.");
    }

    @Override
    public List<ProcessorParameter> getParameters() {
        return List.of(
                percent("level", "Water level (%)", 20).describedAs("Between the lowest and the highest points."),
                ProcessorParameter.color("color", "Water color", 0x1565c0),
                share("strength", "Strength", 0.9),
                ProcessorParameter.bool("shore", "Draw the shoreline", true));
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        Cloud.Range heights = cloud.range(cloud::z);
        double level = heights.at(context.doubleParameter("level") / 100);
        double strength = context.doubleParameter("strength");
        boolean shore = context.booleanParameter("shore");
        int water = context.colorParameter("color"), deep = Rgb.scale(water, 0.35), foam = Rgb.mix(water, 0xffffff, 0.8);
        double shoreHeight = heights.size() / 250;

        cloud.forEach(i -> {
            double depth = level - cloud.z(i);
            if (depth < 0) return;
            double share = Math.clamp(depth / Math.max(level - heights.low(), Double.MIN_NORMAL), 0, 1);
            int color = shore && depth < shoreHeight ? foam : Rgb.mix(water, deep, share);
            colors[i] = Rgb.mix(colors[i], color, strength * (SHALLOW + (1 - SHALLOW) * Math.sqrt(share)));
        });
    }
}
