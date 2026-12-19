package net.wdc.core.api.navigation;

public final class PathClass {

    public static final int UNKNOWN = 0;
    public static final int BLOCKED = 1;
    public static final int OPEN = 2;
    public static final int WALKABLE = 3;
    public static final int WALKABLE_DOOR = 4;
    public static final int TRAPDOOR = 5;
    public static final int POWDER_SNOW = 6;
    public static final int DANGER_POWDER_SNOW = 7;
    public static final int FENCE = 8;
    public static final int LAVA = 9;
    public static final int WATER = 10;
    public static final int WATER_BORDER = 11;
    public static final int RAIL = 12;
    public static final int UNPASSABLE_RAIL = 13;
    public static final int DANGER_FIRE = 14;
    public static final int DAMAGE_FIRE = 15;
    public static final int DANGER_OTHER = 16;
    public static final int DAMAGE_OTHER = 17;
    public static final int DOOR_OPEN = 18;
    public static final int DOOR_WOOD_CLOSED = 19;
    public static final int DOOR_IRON_CLOSED = 20;
    public static final int BREACH = 21;
    public static final int LEAVES = 22;
    public static final int STICKY_HONEY = 23;
    public static final int COCOA = 24;
    public static final int DAMAGE_CAUTIOUS = 25;
    public static final int DANGER_TRAPDOOR = 26;
    public static final int CUSTOM = 27;
    public static final int COUNT = 28;
    public static final int UNLOADED = 63;

    public static final String[] NAMES = {"UNKNOWN", "BLOCKED", "OPEN", "WALKABLE", "WALKABLE_DOOR", "TRAPDOOR", "POWDER_SNOW", "DANGER_POWDER_SNOW",
            "FENCE", "LAVA", "WATER", "WATER_BORDER", "RAIL", "UNPASSABLE_RAIL", "DANGER_FIRE", "DAMAGE_FIRE", "DANGER_OTHER", "DAMAGE_OTHER",
            "DOOR_OPEN", "DOOR_WOOD_CLOSED", "DOOR_IRON_CLOSED", "BREACH", "LEAVES", "STICKY_HONEY", "COCOA", "DAMAGE_CAUTIOUS", "DANGER_TRAPDOOR", "CUSTOM"};

    private static final float[] DEFAULT_MALUS = {0.0F, -1.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, 0.0F, -1.0F, -1.0F, 8.0F, 8.0F, 0.0F, -1.0F, 8.0F, 16.0F,
            8.0F, -1.0F, 0.0F, -1.0F, -1.0F, 4.0F, -1.0F, 8.0F, 0.0F, 0.0F, 0.0F, 0.0F};

    private static volatile float[] malus = DEFAULT_MALUS.clone();

    private PathClass() {}

    public static int fromName(String name) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(name)) return i;
        return CUSTOM;
    }

    public static String nameOf(int pathClass) {
        if (pathClass == UNLOADED) return "UNLOADED";
        return pathClass >= 0 && pathClass < NAMES.length ? NAMES[pathClass] : "UNKNOWN";
    }

    public static float malus(int pathClass) {
        float[] local = malus;
        return pathClass >= 0 && pathClass < local.length ? local[pathClass] : 0.0F;
    }

    public static void installMalus(float[] values) {
        if (values == null || values.length != COUNT) throw new IllegalArgumentException("malus table must have " + COUNT + " entries");
        malus = values.clone();
    }

    public static void resetMalus() {
        malus = DEFAULT_MALUS.clone();
    }

    public static boolean blocksBody(int pathClass) {
        return switch (pathClass) {
            case BLOCKED, FENCE, UNPASSABLE_RAIL, DOOR_IRON_CLOSED, DOOR_WOOD_CLOSED, LEAVES, POWDER_SNOW, UNLOADED -> true;
            default -> false;
        };
    }

    public static boolean isHazard(int pathClass) {
        return switch (pathClass) {
            case LAVA, DAMAGE_FIRE, DAMAGE_OTHER, DANGER_FIRE, DANGER_OTHER, DAMAGE_CAUTIOUS, DANGER_POWDER_SNOW -> true;
            default -> false;
        };
    }

    public static long bit(int pathClass) {
        return 1L << pathClass;
    }
}
