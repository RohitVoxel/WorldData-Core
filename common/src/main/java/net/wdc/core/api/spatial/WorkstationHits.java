package net.wdc.core.api.spatial;

import java.util.ArrayList;
import java.util.List;

public final class WorkstationHits {

    public record Hit(int x, int y, int z, int stateId, String professionId, String poiTypeId, long distanceSq) {}

    public int chunksChecked;
    public int chunksLoaded;
    public boolean capped;
    public final List<Hit> found = new ArrayList<>();

    public void reset() {
        chunksChecked = 0;
        chunksLoaded = 0;
        capped = false;
        found.clear();
    }
}
