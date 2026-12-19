package net.wdc.core.debug.diagnostics;

public record WDCDiagnosticsSnapshot(
        long chunks,
        long sections,
        long countArrays,
        long countRebuilds,
        long memoryEstimateBytes,
        int registeredStates,
        boolean rawPalette
) {
}
