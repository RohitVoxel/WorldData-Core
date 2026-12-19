package net.wdc.core.config;

import net.wdc.core.world.section.IntegrityPolicy;

public final class IntegrityConfig {

    public boolean detectSilentRawWordEdits = false;
    public boolean autoDetectGetRawAccess = true;

    public void apply() {
        IntegrityPolicy.apply(detectSilentRawWordEdits, autoDetectGetRawAccess);
    }
}
