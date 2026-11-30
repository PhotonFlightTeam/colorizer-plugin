package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;

import java.util.Arrays;

@AutoService(PointProcessor.class)
public final class Undo extends ColorProcessor {

    @Inject
    public Undo(History history) {
        super(history, "undo", "Undo", "Brings back the colors from before the last run of this plugin.");
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) {
        String datasetId = cloud.editor().metadata().getId();
        int[] last = history.last(datasetId);
        while (last != null && Arrays.equals(last, colors)) { // already undone some other way
            history.removeLast();
            last = history.last(datasetId);
        }
        if (last == null || last.length != colors.length) throw new IllegalArgumentException("There is nothing to undo");
        System.arraycopy(last, 0, colors, 0, colors.length);
    }

    @Override
    protected void changed(String datasetId, int[] before) {
        history.removeLast();
    }
}
