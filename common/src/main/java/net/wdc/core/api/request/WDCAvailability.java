package net.wdc.core.api.request;

public enum WDCAvailability {
    LIVE,
    UNAVAILABLE;

    public boolean isUsable() { return this == LIVE; }
}
