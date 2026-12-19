package net.wdc.core.api.structures;

import java.util.ArrayList;
import java.util.List;

public final class StructureHits {

    public final List<WDCStructureInfo> found = new ArrayList<>();
    public int chunksChecked;
    public int chunksLoaded;
    public boolean capped;

    public void reset() {
        found.clear();
        chunksChecked = 0;
        chunksLoaded = 0;
        capped = false;
    }

    public boolean complete() {
        return chunksChecked > 0 && chunksLoaded == chunksChecked;
    }
}
