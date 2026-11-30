package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.List;

@AutoService(PointProcessor.class)
public final class PaintAtPins extends ColorProcessor {

    private static final String SPHERE = "Ball", COLUMN = "Column";

    @Inject
    public PaintAtPins(History history) {
        super(history, "paint-at-pins", "Paint at pins", "Colors the points around pins. Place some with the pin tool first.");
    }

    @Override
    public List<ProcessorParameter> getParameters() {
        return List.of(
                length("radius", "Radius", "In the point cloud's units."),
                ProcessorParameter.color("color", "Color", 0xff2d92),
                share("softness", "Softness", 0.5).describedAs("How much of the radius fades out."),
                share("strength", "Strength", 0.9),
                ProcessorParameter.choice("shape", "Shape", SPHERE, List.of(SPHERE, COLUMN))
                        .describedAs("A column reaches all the way up and down."),
                ProcessorParameter.string("text", "Only pins containing", "").describedAs("Leave empty for all pins."));
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        var pins = Pins.matching(cloud, context.parameter("text"));
        double chosen = context.doubleParameter("radius");
        double radius = chosen > 0 ? chosen : cloud.extent() / 30;
        double softness = context.doubleParameter("softness"), strength = context.doubleParameter("strength");
        boolean column = context.parameter("shape").equals(COLUMN);
        int color = context.colorParameter("color");

        cloud.forEach(i -> {
            double squared = column ? pins.squaredDistance(cloud.x(i), cloud.y(i))
                    : pins.squaredDistance(cloud.x(i), cloud.y(i), cloud.z(i));
            if (squared > radius * radius) return;
            double inside = 1 - Math.sqrt(squared) / radius; // 0 at the edge, 1 at the pin
            double fade = softness > 0 ? Math.min(1, inside / softness) : 1;
            colors[i] = Rgb.mix(colors[i], color, strength * fade);
        });
    }
}
