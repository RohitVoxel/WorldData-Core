package net.wdc.core.debug;

import net.wdc.core.debug.diagnostics.WDCDiagnosticsSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DiagnosticsReport {

    private DiagnosticsReport() {}

    public static List<String> lines(WDCDiagnosticsSnapshot s) {
        List<String> lines = new ArrayList<>();
        lines.add("§b--- Live Diagnostics ---");
        lines.add("§7Chunks bound: §f" + s.chunks() + " §7sections §f" + s.sections());
        lines.add("§7Section counts: §f" + s.countArrays() + " §7rebuilds §f" + s.countRebuilds());
        lines.add("§7Memory estimate: §f" + bytes(s.memoryEstimateBytes()) + " §7block states §f" + s.registeredStates());
        lines.add("§7Raw palette access: " + (s.rawPalette() ? "§aon" : "§cfallback"));
        return lines;
    }

    static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.1f%%", fraction * 100.0);
    }

    static String ms(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    static String bytes(long value) {
        if (value < 1024L) return value + " B";
        if (value < 1024L * 1024L) return String.format(Locale.ROOT, "%.1f KiB", value / 1024.0);
        return String.format(Locale.ROOT, "%.2f MiB", value / (1024.0 * 1024.0));
    }
}
