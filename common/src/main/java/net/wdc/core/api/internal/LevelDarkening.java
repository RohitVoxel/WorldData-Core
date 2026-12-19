package net.wdc.core.api.internal;

import net.minecraft.world.level.Level;
import net.wdc.core.world.live.LiveVersions;

public final class LevelDarkening {

    private int levelId;
    private int epoch = -1;
    private boolean hasSky;
    private long dayTime = Long.MIN_VALUE;
    private long gameTime = Long.MIN_VALUE;
    private int value;

    public int of(Level current) {
        int id = System.identityHashCode(current);
        int currentEpoch = LiveVersions.levelUnloadEpoch();
        if (id != levelId || epoch != currentEpoch) {
            levelId = id;
            epoch = currentEpoch;
            hasSky = current.dimensionType().hasSkyLight();
            dayTime = Long.MIN_VALUE;
            gameTime = Long.MIN_VALUE;
        }
        if (!hasSky) return 0;
        long game = current.getGameTime();
        long time = current.getDayTime();
        if (game == gameTime && time == dayTime) return value;
        value = SkyDarkening.of(current.dimensionType().timeOfDay(time), current.getRainLevel(1.0F), current.getThunderLevel(1.0F));
        gameTime = game;
        dayTime = time;
        return value;
    }
}
