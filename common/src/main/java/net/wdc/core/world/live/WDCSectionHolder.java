package net.wdc.core.world.live;

public interface WDCSectionHolder {

    WDCSectionAttachment wdc$attachment();

    void wdc$attach(WDCSectionAttachment attachment);

    int wdc$nonEmptyBlockCount();
}
