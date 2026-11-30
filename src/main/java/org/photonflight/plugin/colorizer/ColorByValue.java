package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.List;
import java.util.function.IntToDoubleFunction;

@AutoService(PointProcessor.class)
public final class ColorByValue extends ColorProcessor {

    private static final String HEIGHT = "Height", ABOVE_GROUND = "Height above ground", SLOPE = "Slope",
            ROUGHNESS = "Roughness", INTENSITY = "Intensity", DENSITY = "Density", PIN_DISTANCE = "Distance from pins",
            CENTER_DISTANCE = "Distance from center", EAST = "West to east", NORTH = "South to north";
    private static final double POINTS_PER_CELL = 10;

    @Inject
    public ColorByValue(History history) {
        super(history, "color-by-value", "Color by value", "Colors every point by something measured from it.");
    }

    @Override
    public List<ProcessorParameter> getParameters() {
        return List.of(
                ProcessorParameter.choice("value", "Value", HEIGHT, List.of(HEIGHT, ABOVE_GROUND, SLOPE, ROUGHNESS,
                        INTENSITY, DENSITY, PIN_DISTANCE, CENTER_DISTANCE, EAST, NORTH)),
                ProcessorParameter.choice("palette", "Palette", "Terrain", Palette.names()),
                ProcessorParameter.color("low", "Lowest color", 0x1d3557).describedAs("For the Custom palette."),
                ProcessorParameter.color("high", "Highest color", 0xffd166).describedAs("For the Custom palette."),
                ProcessorParameter.bool("reverse", "Reverse the palette", false),
                ProcessorParameter.integer("bands", "Bands", 0).range(0, 30)
                        .describedAs("Splits the palette into this many flat colors. 0 or 1 keeps it smooth."),
                ProcessorParameter.decimal("extremes", "Ignored extremes (%)", 1).range(0, 20)
                        .describedAs("The share of points on each side that doesn't stretch the palette."),
                percent("objects", "Largest object (%)", 8)
                        .describedAs("For height above ground: how wide objects can be, compared to the point cloud."),
                share("strength", "Strength", 1).describedAs("Below 1, the colors so far show through."));
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        Palette palette = Palette.named(context.parameter("palette"));
        if (palette == null) palette = new Palette(context.colorParameter("low"), context.colorParameter("high"));
        colorBy(value(cloud, context), palette, cloud, colors, context);
    }

    private static void colorBy(IntToDoubleFunction value, Palette palette, Cloud cloud, int[] colors, ProcessorContext context) {
        boolean reverse = context.booleanParameter("reverse");
        int bands = context.intParameter("bands");
        double strength = context.doubleParameter("strength");
        Cloud.Range range = cloud.range(value, context.doubleParameter("extremes") / 100);
        context.progress(0.5, "Coloring");

        cloud.forEach(i -> {
            double position = range.position(value.applyAsDouble(i));
            if (bands > 1) position = Math.min(Math.floor(position * bands), bands - 1) / (bands - 1);
            colors[i] = Rgb.mix(colors[i], palette.at(reverse ? 1 - position : position), strength);
        });
    }

    private static IntToDoubleFunction value(Cloud cloud, ProcessorContext context) {
        switch (context.parameter("value")) {
            case ABOVE_GROUND -> {
                context.progress(0.2, "Finding the ground");
                var ground = Terrain.ground(cloud, cloud.extent() * context.doubleParameter("objects") / 100);
                return i -> Math.max(0, cloud.z(i) - ground.height(cloud.x(i), cloud.y(i)));
            }
            case SLOPE -> {
                var surface = Terrain.surface(cloud, POINTS_PER_CELL);
                return i -> Math.atan(surface.slope(cloud.x(i), cloud.y(i)));
            }
            case ROUGHNESS -> {
                var surface = Terrain.surface(cloud, POINTS_PER_CELL);
                double[] roughness = surface.roughness(cloud);
                return i -> surface.at(roughness, cloud, i);
            }
            case DENSITY -> {
                var surface = Terrain.surface(cloud, POINTS_PER_CELL);
                return i -> surface.density(cloud, i);
            }
            case INTENSITY -> {
                return cloud::intensity;
            }
            case PIN_DISTANCE -> {
                var pins = Pins.matching(cloud, "");
                return i -> Math.sqrt(pins.squaredDistance(cloud.x(i), cloud.y(i), cloud.z(i)));
            }
            case CENTER_DISTANCE -> {
                double x = cloud.range(cloud::x).at(0.5), y = cloud.range(cloud::y).at(0.5);
                return i -> Math.hypot(cloud.x(i) - x, cloud.y(i) - y);
            }
            case EAST -> {
                return cloud::x;
            }
            case NORTH -> {
                return cloud::y;
            }
            default -> {
                return cloud::z;
            }
        }
    }
}
