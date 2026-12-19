package net.wdc.core.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class OpsReport {
    private OpsReport() {}

    public static List<String> lines() {
        return lines(WDCOps.sample(), true, true);
    }

    public static List<String> panelLines() {
        return lines(WDCOps.sample(), OpsPanel.isExternalVisible(), OpsPanel.isInternalVisible());
    }

    public static List<String> lines(WDCOps.Snapshot s, boolean showExternal, boolean showInternal) {
        List<String> lines = new ArrayList<>();
        if (!showExternal && !showInternal) return lines;
        lines.add("§b[WorldData Ops]");
        if (showExternal) {
            lines.add("§7Mods → Core (asked by other mods): §a" + rate(s.external().perSecond()) + "/s §7peak §e"
                    + rate(s.peakExternalPerSecond()) + " §7total §f" + count(s.external().total()));
        }
        if (showInternal) {
            lines.add("§7Core internal (lazy section counts): §a" + rate(s.internal().perSecond()) + "/s §7peak §e"
                    + rate(s.peakInternalPerSecond()) + " §7total §f" + count(s.internal().total()));
            lines.add("§7  Section count builds §a" + rate(s.build().perSecond()) + "/s §7(§f" + count(s.build().total()) + "§7)");
        }
        return lines;
    }

    static String rate(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    static String count(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
