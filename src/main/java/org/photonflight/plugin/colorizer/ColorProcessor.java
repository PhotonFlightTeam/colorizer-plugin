package org.photonflight.plugin.colorizer;

import org.photonflight.core.dataset.DatasetEditor;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;
import org.photonflight.core.processing.ProcessorParameter;

import java.util.Arrays;
import java.util.List;

/** Changes the colors of a point cloud, and remembers what they were. */
abstract class ColorProcessor implements PointProcessor {

    protected final History history;
    private final String id, name, description;

    ColorProcessor(History history, String id, String name, String description) {
        this.history = history;
        this.id = "colorizer." + id;
        this.name = name;
        this.description = description;
    }

    @Override
    public final String getId() {
        return id;
    }

    @Override
    public final String getName() {
        return name;
    }

    @Override
    public final String getDescription() {
        return description;
    }

    @Override
    public final void process(DatasetEditor editor, ProcessorContext context) throws Exception {
        if (editor.size() == 0) return;
        var cloud = new Cloud(editor);
        int[] before = cloud.colors();

        // Many scans have a color channel with nothing in it, and black can't be shaded or adjusted
        int[] start = before.clone();
        if (Arrays.stream(before).allMatch(color -> color == 0)) Arrays.fill(start, Rgb.NEUTRAL);

        int[] colors = start.clone();
        context.progress(0.1, name);
        recolor(cloud, colors, context);
        if (Arrays.equals(start, colors)) return;
        context.progress(0.9, name);
        if (cloud.store(before, colors)) changed(editor.metadata().getId(), before);
    }

    /** Changes {@code colors}, which has one color per point. */
    protected abstract void recolor(Cloud cloud, int[] colors, ProcessorContext context) throws Exception;

    protected void changed(String datasetId, int[] before) {
        history.add(datasetId, before);
    }

    // kinds of inputs that several processors have

    static ProcessorParameter share(String key, String label, double defaultValue) {
        return ProcessorParameter.decimal(key, label, defaultValue).range(0, 1);
    }

    static ProcessorParameter percent(String key, String label, double defaultValue) {
        return ProcessorParameter.decimal(key, label, defaultValue).range(0, 100);
    }

    /** A length in the dataset's units, without an upper limit; 0 by default, for choosing it automatically. */
    static ProcessorParameter length(String key, String label, String description) {
        return new ProcessorParameter(key, label, description + " 0 chooses it automatically.",
                ProcessorParameter.Type.DOUBLE, "0", 0.0, null, List.of());
    }
}
