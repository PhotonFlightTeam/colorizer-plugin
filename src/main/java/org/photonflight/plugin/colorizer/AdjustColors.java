package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.List;

@AutoService(PointProcessor.class)
public final class AdjustColors extends ColorProcessor {

    @Inject
    public AdjustColors(History history) {
        super(history, "adjust-colors", "Adjust colors", "Changes the colors that the point cloud has.");
    }

    @Override
    public List<ProcessorParameter> getParameters() {
        return List.of(
                ProcessorParameter.integer("brightness", "Brightness", 0).range(-100, 100),
                ProcessorParameter.integer("contrast", "Contrast", 0).range(-100, 100),
                ProcessorParameter.integer("saturation", "Saturation", 0).range(-100, 100),
                ProcessorParameter.integer("hue", "Hue (degrees)", 0).range(-180, 180),
                ProcessorParameter.decimal("gamma", "Gamma", 1).range(0.2, 4)
                        .describedAs("Above 1, dark colors get brighter."),
                ProcessorParameter.bool("invert", "Invert", false));
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        double brightness = context.intParameter("brightness") * 2.55;
        double contrast = 1 + context.intParameter("contrast") / 100.0;
        if (contrast > 1) contrast = 1 + (contrast - 1) * 2;
        double factor = contrast;
        double saturation = 1 + context.intParameter("saturation") / 100.0;
        double power = 1 / context.doubleParameter("gamma");
        boolean invert = context.booleanParameter("invert");
        double[] hue = hueRotation(Math.toRadians(context.intParameter("hue")));

        cloud.forEach(i -> {
            int color = invert ? ~colors[i] & 0xffffff : colors[i];
            double red = Rgb.red(color), green = Rgb.green(color), blue = Rgb.blue(color);
            double[] rotated = {hue[0] * red + hue[1] * green + hue[2] * blue,
                    hue[2] * red + hue[0] * green + hue[1] * blue, hue[1] * red + hue[2] * green + hue[0] * blue};
            double gray = 0.299 * rotated[0] + 0.587 * rotated[1] + 0.114 * rotated[2];
            for (int channel = 0; channel < 3; channel++) {
                double value = gray + (rotated[channel] - gray) * saturation;
                value = 255 * Math.pow(Math.clamp(value / 255, 0, 1), power);
                rotated[channel] = (value - 127.5) * factor + 127.5 + brightness;
            }
            colors[i] = Rgb.of(rotated[0], rotated[1], rotated[2]);
        });
    }

    /// Turns colors around the gray axis: the first row of a matrix whose other rows are the same, shifted
    private static double[] hueRotation(double angle) {
        double cos = Math.cos(angle), third = (1 - cos) / 3, root = Math.sin(angle) / Math.sqrt(3);
        return new double[]{cos + third, third - root, third + root};
    }
}
