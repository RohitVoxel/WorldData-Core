package net.wdc.core.debug;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.wdc.core.api.WDCApiVersion;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.diagnostics.CoreDiagnostics;
import net.wdc.core.debug.diagnostics.WDCChunkDump;
import net.wdc.core.debug.diagnostics.WDCSectionDump;
import net.wdc.core.debug.monitor.MonitorCommands;
import net.wdc.core.debug.session.SessionCommands;
import net.wdc.core.world.ingestion.BlockStateInterner;
import net.wdc.core.world.live.PalettedAccess;
import net.wdc.core.world.live.WDCThreadException;
import net.wdc.core.world.storage.GlobalBlockStateRegistryProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.Optional;
import java.util.function.Predicate;

public final class WDCDebugCommands {

    public static LiteralArgumentBuilder<CommandSourceStack> buildRoot() {
        return Commands.literal("worlddata")
                .requires(info())
                .then(Commands.literal("help").executes(WDCDebugCommands::printHelp))
                .then(Commands.literal("stats").executes(WDCDebugCommands::printStats))
                .then(Commands.literal("gc").requires(admin()).executes(WDCDebugCommands::forceGC))
                .then(paletteSubtree())
                .then(MonitorCommands.subtree(admin()))
                .then(SessionCommands.subtree(admin()))
                .then(dumpSubtree().requires(admin()));
    }

    private static Predicate<CommandSourceStack> info() {
        return source -> source.hasPermission(WDCConfig.get().commands.infoPermissionLevel);
    }

    private static Predicate<CommandSourceStack> admin() {
        return source -> source.hasPermission(WDCConfig.get().commands.permissionLevel);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> paletteSubtree() {
        return Commands.literal("palette")
                .then(Commands.literal("status").executes(context -> paletteStatus(context.getSource())))
                .then(Commands.literal("on").requires(admin()).executes(context -> paletteSet(context.getSource(), true)))
                .then(Commands.literal("off").requires(admin()).executes(context -> paletteSet(context.getSource(), false)));
    }

    private static int paletteStatus(CommandSourceStack source) {
        send(source, "§7Raw palette access: " + (PalettedAccess.isAvailable() ? "§aon" : "§eoff (compatible per-block reads)"));
        return 1;
    }

    private static int paletteSet(CommandSourceStack source, boolean enabled) {
        PalettedAccess.setEnabled(enabled);
        return paletteStatus(source);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> dumpSubtree() {
        return Commands.literal("dump")
                .then(Commands.literal("here").executes(WDCDebugCommands::dumpHere))
                .then(Commands.literal("chunk")
                        .then(Commands.argument("chunkX", IntegerArgumentType.integer())
                                .then(Commands.argument("chunkZ", IntegerArgumentType.integer())
                                        .executes(context -> dumpChunk(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "chunkX"),
                                                IntegerArgumentType.getInteger(context, "chunkZ"))))))
                .then(Commands.literal("section")
                        .then(Commands.argument("chunkX", IntegerArgumentType.integer())
                                .then(Commands.argument("sectionY", IntegerArgumentType.integer())
                                        .then(Commands.argument("chunkZ", IntegerArgumentType.integer())
                                                .executes(context -> dumpSection(context.getSource(),
                                                        IntegerArgumentType.getInteger(context, "chunkX"),
                                                        IntegerArgumentType.getInteger(context, "sectionY"),
                                                        IntegerArgumentType.getInteger(context, "chunkZ")))))));
    }

    private static CoreDiagnostics diagnostics() {
        return new CoreDiagnostics(GlobalBlockStateRegistryProvider.getOrCreate());
    }

    private static int dumpHere(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        var position = source.getPosition();
        return dumpChunk(source, ((int) Math.floor(position.x)) >> 4, ((int) Math.floor(position.z)) >> 4);
    }

    private static int dumpChunk(CommandSourceStack source, int chunkX, int chunkZ) {
        String dim = source.getLevel().dimension().location().toString();
        Optional<WDCChunkDump> dump;
        try {
            dump = diagnostics().dumpChunk(dim, chunkX, chunkZ);
        } catch (WDCThreadException wrongThread) {
            send(source, "§c[WorldData] " + wrongThread.getMessage());
            return 0;
        }
        if (dump.isEmpty()) {
            send(source, "§e[WorldData] Chunk " + chunkX + ", " + chunkZ + " is not loaded in " + dim + ".");
            return 0;
        }
        for (String line : DumpReport.chunkLines(dump.get())) send(source, line);
        return 1;
    }

    private static int dumpSection(CommandSourceStack source, int chunkX, int sectionY, int chunkZ) {
        String dim = source.getLevel().dimension().location().toString();
        Optional<WDCSectionDump> dump;
        try {
            dump = diagnostics().dumpSection(dim, chunkX, sectionY, chunkZ);
        } catch (WDCThreadException wrongThread) {
            send(source, "§c[WorldData] " + wrongThread.getMessage());
            return 0;
        }
        if (dump.isEmpty()) {
            send(source, "§e[WorldData] Section " + chunkX + ", " + sectionY + ", " + chunkZ + " is not loaded in " + dim + ".");
            return 0;
        }
        for (String line : DumpReport.sectionLines(chunkX, chunkZ, dump.get())) send(source, line);
        return 1;
    }

    private static int printHelp(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        send(source, "§bWorldData Core §7API " + WDCApiVersion.asString());
        send(source, "§7Info commands (level " + WDCConfig.get().commands.infoPermissionLevel
                + "): §f/worlddata stats, palette status, monitor report, help");
        send(source, "§7Admin commands (level " + WDCConfig.get().commands.permissionLevel
                + "): §f/worlddata palette on|off, monitor on|off|reset|sample|save, session start [seconds]|stop|status, gc, dump here|chunk|section");
        return 1;
    }

    private static int printStats(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String dim = source.getLevel().dimension().location().toString();

        send(source, "§b=== WorldData Core Diagnostics ===");
        send(source, "§7Dimension: §f" + dim);
        for (String line : LoadReport.statusLines(LoadReport.capture())) send(source, line);
        send(source, "§7Light reads: live §a" + WDCMetrics.get(WDCMetrics.Counter.LIGHT_READ_LIVE)
                + " §7unloaded §e" + WDCMetrics.get(WDCMetrics.Counter.LIGHT_READ_UNLOADED)
                + " §7off-thread §e" + WDCMetrics.get(WDCMetrics.Counter.LIGHT_READ_OFF_THREAD));
        send(source, "§7Snapshots: hit §a" + WDCMetrics.get(WDCMetrics.Counter.SNAPSHOT_CACHE_HIT)
                + " §7rebuild §e" + WDCMetrics.get(WDCMetrics.Counter.SNAPSHOT_REBUILD)
                + " §7region rejected §c" + WDCMetrics.get(WDCMetrics.Counter.SNAPSHOT_REGION_REJECTED));
        send(source, "§7Live scans: raycasts §f" + WDCMetrics.get(WDCMetrics.Counter.RAYCAST_CALLS)
                + " §7(hit §a" + WDCMetrics.get(WDCMetrics.Counter.RAYCAST_HITS) + "§7) maps §f" + WDCMetrics.get(WDCMetrics.Counter.MAP_CALLS)
                + " §7acoustics §f" + WDCMetrics.get(WDCMetrics.Counter.ACOUSTIC_CALLS)
                + " §7environment §f" + WDCMetrics.get(WDCMetrics.Counter.ENVIRONMENT_CALLS)
                + " §7scans §f" + WDCMetrics.get(WDCMetrics.Counter.SCAN_CALLS)
                + " §7cap hits §e" + WDCMetrics.get(WDCMetrics.Counter.SCAN_CAP_HITS)
                + " §7off-thread §e" + WDCMetrics.get(WDCMetrics.Counter.SCAN_OFF_THREAD_REJECTED));
        send(source, "§7Heights: built §f" + WDCMetrics.get(WDCMetrics.Counter.HEIGHTS_BUILT)
                + " §7incremental §a" + WDCMetrics.get(WDCMetrics.Counter.HEIGHTS_INCREMENTAL));
        send(source, "§7Sections: tiers §f" + WDCMetrics.get(WDCMetrics.Counter.SECTION_TIER_BUILT)
                + " §7warm §f" + WDCMetrics.get(WDCMetrics.Counter.SECTION_TIER_WARMED)
                + " §7summaries §f" + WDCMetrics.get(WDCMetrics.Counter.CHUNK_SUMMARY_BUILT)
                + " §7discarded §e" + WDCMetrics.get(WDCMetrics.Counter.SECTION_BUILD_DISCARDED)
                + " §7tamper §c" + (WDCMetrics.get(WDCMetrics.Counter.TAMPER_STRUCTURAL) + WDCMetrics.get(WDCMetrics.Counter.TAMPER_SIGNATURE) + WDCMetrics.get(WDCMetrics.Counter.TAMPER_WRITES)));
        send(source, "§7Palette path: raw §f" + (PalettedAccess.isAvailable() ? "§aavailable" : "§eunavailable")
                + " §7tokens via §f" + (BlockStateInterner.holderPathSeen() ? "§amixin field" : "§emap"));
        for (String line : DiagnosticsReport.lines(diagnostics().snapshot())) send(source, line);
        for (String line : OpsReport.lines()) send(source, line);
        return 1;
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private static int forceGC(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        send(source, "§a[WorldData] Forcing Garbage Collection...");
        System.gc();
        System.gc();
        send(source, "§a[WorldData] GC Complete. Check F3 memory.");
        return 1;
    }
}
