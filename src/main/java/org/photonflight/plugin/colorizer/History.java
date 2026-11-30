package org.photonflight.plugin.colorizer;

import com.google.inject.Singleton;

import java.util.ArrayDeque;
import java.util.Deque;

/** The colors before each run of this plugin on the current dataset, for undoing them. */
@Singleton
public class History {

    private static final long MAX_POINTS = 64_000_000; // at 4 bytes each

    private final Deque<int[]> steps = new ArrayDeque<>();
    private String datasetId;

    synchronized void add(String datasetId, int[] colors) {
        use(datasetId);
        steps.push(colors);
        while (steps.size() > 1 && (long) steps.size() * colors.length > MAX_POINTS) steps.removeLast();
    }

    /** The colors before the last run that wasn't undone, or null. */
    synchronized int[] last(String datasetId) {
        use(datasetId);
        return steps.peek();
    }

    synchronized void removeLast() {
        steps.pop();
    }

    private void use(String datasetId) {
        if (!datasetId.equals(this.datasetId)) steps.clear();
        this.datasetId = datasetId;
    }
}
