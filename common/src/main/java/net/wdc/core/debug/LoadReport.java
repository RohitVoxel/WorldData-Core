package net.wdc.core.debug;

import net.wdc.core.world.live.LiveStats;
import net.wdc.core.world.storage.GlobalBlockStateRegistryProvider;

import java.util.ArrayList;
import java.util.List;

public final class LoadReport {

    public record Snapshot(long chunks, long sections, long countArrays, long countRebuilds, long estimatedBytes, int registeredStates) {}

    private LoadReport() {}

    public static Snapshot capture() {
        LiveStats.Snapshot live = LiveStats.snapshot();
        return new Snapshot(live.chunks(), live.sections(), live.countArrays(), live.countRebuilds(), live.estimatedBytes(),
                GlobalBlockStateRegistryProvider.getOrCreate().size());
    }

    public static List<String> f3Lines(Snapshot s) {
        List<String> lines = new ArrayList<>(2);
        lines.add("§7Live chunks: §a" + s.chunks() + " §7sections: §f" + s.sections() + " §7counts: §f" + s.countArrays());
        lines.add(memoryLine(s));
        return lines;
    }

    public static List<String> statusLines(Snapshot s) {
        List<String> lines = new ArrayList<>();
        lines.add("§7Live chunks bound: §a" + s.chunks() + " §7sections: §f" + s.sections());
        lines.add("§7Section counts allocated: §f" + s.countArrays() + " §7rebuilds: §e" + s.countRebuilds());
        lines.add(memoryLine(s));
        lines.add("§7Block states seen: §f" + s.registeredStates());
        return lines;
    }

    public static String memoryLine(Snapshot s) {
        return "§7WDC Mem: §f" + DiagnosticsReport.bytes(s.estimatedBytes()) + " §7(live attachments, Core only)";
    }
}
