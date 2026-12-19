package net.wdc.core.debug.mixin;

import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.DebugLines;
import net.wdc.core.debug.LoadReport;
import net.wdc.core.debug.OpsReport;
import net.wdc.core.debug.ServerTickInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

@Mixin(DebugScreenOverlay.class)
public abstract class DebugHudMixin {

    @Inject(method = "getSystemInformation", at = @At("RETURN"), cancellable = true)
    private void wdc$appendF3Stats(CallbackInfoReturnable<List<String>> cir) {
        List<String> lines = cir.getReturnValue();

        if (!WDCConfig.get().debug.showF3Overlay) return;
        if (Minecraft.getInstance().level == null) return;

        lines.add("");
        lines.add("§b[WorldData Core]");
        lines.addAll(LoadReport.f3Lines(LoadReport.capture()));
        lines.addAll(OpsReport.panelLines());

        Optional<ServerTickInfo.Snapshot> tick = ServerTickInfo.capture();
        if (tick.isPresent()) {
            ServerTickInfo.Snapshot t = tick.get();
            lines.add("§7TPS: §a" + String.format("%.1f", t.tps()) + " §7MSPT: §e" + String.format("%.2f", t.mspt()));
        }

        lines.addAll(DebugLines.collect());

        cir.setReturnValue(lines);
    }
}
