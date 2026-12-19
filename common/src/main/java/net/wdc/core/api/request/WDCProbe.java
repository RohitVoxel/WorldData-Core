package net.wdc.core.api.request;

public final class WDCProbe {

    public boolean loaded;
    public int stateId = -1;
    public String blockId = "";
    public int fluidAmount;
    public boolean fluidSource;
    public boolean fluidFalling;
    public int skyLight;
    public int blockLight;
    public String biomeId = "";
    public boolean opaque;
    public boolean emissive;
    public boolean motionBlocking;
    public boolean redstoneSource;
    public boolean hasBlockEntity;

    public void reset() {
        loaded = false;
        stateId = -1;
        blockId = "";
        fluidAmount = 0;
        fluidSource = false;
        fluidFalling = false;
        skyLight = 0;
        blockLight = 0;
        biomeId = "";
        opaque = false;
        emissive = false;
        motionBlocking = false;
        redstoneSource = false;
        hasBlockEntity = false;
    }
}
