package org.photonflight.plugin.colorizer;

import com.google.auto.service.AutoService;
import com.google.inject.Inject;
import org.photonflight.core.dataset.DatasetEditor;
import org.photonflight.core.dataset.LasDatasetDecoder;
import org.photonflight.core.dataset.PointCloudData;
import org.photonflight.core.dataset.SourceFile;
import org.photonflight.core.processing.PointProcessor;
import org.photonflight.core.processing.ProcessorContext;

import java.io.IOException;
import java.util.List;

@AutoService(PointProcessor.class)
public final class RestoreColors extends ColorProcessor {

    @Inject
    public RestoreColors(History history) {
        super(history, "restore", "Restore from file", "Brings back the colors that are in the file. A point cloud without colors turns gray.");
    }

    @Override
    protected void recolor(Cloud cloud, int[] colors, ProcessorContext context) throws IOException {
        SourceFile source = cloud.editor().base().source();
        if (source == null || !source.isUnchanged()) {
            throw new IllegalArgumentException("The file was changed or removed since it was opened");
        }
        PointCloudData file = new LasDatasetDecoder().decode(source.path(),
                fraction -> context.progress(0.1 + 0.7 * fraction, "Reading the file"));
        if (file.pointCount() != colors.length) throw new IllegalArgumentException("The file has other points than it had");
        int[] original = new Cloud(new DatasetEditor(file, List.of())).colors();
        System.arraycopy(original, 0, colors, 0, colors.length);
    }
}
