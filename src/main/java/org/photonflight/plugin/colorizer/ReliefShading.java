package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.List;

@AutoService(PointProcessor.class)
public final class ReliefShading extends ColorProcessor {

    private static final double BRIGHTEST = 1.5;

    @Inject
    public ReliefShading(History history) {
        super(history, "relief-shading", "Relief shading", "Lights the surface from one side, keeping its colors. Every run adds to the one before.");
    }

    @Override
    public List<ProcessorParameter> getParameters() {
        return List.of(
                ProcessorParameter.integer("direction", "Sun direction (degrees)", 315).range(0, 360)
                        .describedAs("0 is north, 90 is east."),
                ProcessorParameter.integer("height", "Sun height (degrees)", 45).range(5, 90),
                share("strength", "Strength", 0.8),
                ProcessorParameter.decimal("exaggeration", "Steepness", 2).range(0.5, 10)
                        .describedAs("Makes slopes look this many times as steep."),
                ProcessorParameter.choice("detail", "Detail", "Medium", List.of("Fine", "Medium", "Coarse")));
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        double direction = Math.toRadians(context.intParameter("direction")), height = Math.toRadians(context.intParameter("height"));
        double sunX = Math.sin(direction) * Math.cos(height), sunY = Math.cos(direction) * Math.cos(height), sunZ = Math.sin(height);
        double strength = context.doubleParameter("strength"), exaggeration = context.doubleParameter("exaggeration");
        var surface = Terrain.surface(cloud, switch (context.parameter("detail")) {
            case "Fine" -> 4;
            case "Coarse" -> 60;
            default -> 15;
        });
        context.progress(0.5, "Shading");

        cloud.forEach(i -> {
            double x = cloud.x(i), y = cloud.y(i);
            double slopeX = surface.slopeX(x, y) * exaggeration, slopeY = surface.slopeY(x, y) * exaggeration;
            double light = (sunZ - slopeX * sunX - slopeY * sunY) / Math.sqrt(slopeX * slopeX + slopeY * slopeY + 1);
            // Level ground keeps its brightness
            double brightness = Math.clamp(light / sunZ, 0.1, BRIGHTEST);
            colors[i] = Rgb.scale(colors[i], 1 + (brightness - 1) * strength);
        });
    }
}
