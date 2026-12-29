package net.sevenstars.middleearth.config;

import com.mojang.datafixers.util.Pair;
import net.sevenstars.api.config.ConfigProvider;
import net.sevenstars.api.config.SimpleConfig;
import net.sevenstars.middleearth.MiddleEarth;

/**
 * Gameplay numbers a server can tune: brewing, cooking, smithing, coins and deep creature spawns. Values are read
 * when used, so /middle_earth config reload applies them, except the keg sizes, which are set when blocks register.
 * Players get the server's values when they join and after a reload (see {@link GameplayConfigSync}).
 */
public class GameplayConfigME {
    public static SimpleConfig CONFIG;
    private static final String PATH = MiddleEarth.MOD_ID + "/config-gameplay";
    private static ConfigProvider configs;

    // Brewing
    /** Days a brew ages in a keg before it is fine. */
    public static int BREW_FINE_DAYS = 36;
    /** Days a brew ages in a keg before it is fully aged. */
    public static int BREW_AGED_DAYS = 72;
    /** Days a Dorwinion white ages before it sparkles. */
    public static int SPARKLING_DAYS = 12;
    /** Servings a keg holds. Needs a restart. */
    public static int KEG_SERVINGS = 12;
    /** Servings a big keg holds. Needs a restart. */
    public static int BIG_KEG_SERVINGS = 48;
    /** Highest Merry level drinking can reach (4 is Merry V). */
    public static int MERRY_MAX_LEVEL = 4;
    /** Seconds Merry lasts at its lowest level. */
    public static int MERRY_SECONDS = 45;
    /** Extra seconds of Merry per level. */
    public static int MERRY_SECONDS_PER_LEVEL = 15;
    /** Seconds after a Dorwinion wine in which another makes you drowsy. */
    public static int DORWINION_HEADY_SECONDS = 120;
    /** Seconds Drowsy lasts. */
    public static int DROWSY_SECONDS = 60;
    /** Seconds you nod off for when drinking Dorwinion wine while drowsy. */
    public static int NOD_OFF_SECONDS = 4;

    // Cooking
    /** Seconds a crockpot takes to cook once warm. */
    public static int POT_COOK_SECONDS = 20;
    /** Seconds a bunch takes to dry on a rack in open air; a fire below makes it four times faster. */
    public static int DRYING_SECONDS = 1200;
    /** How many times longer salted meat and fish take to cure than a bunch takes to dry. */
    public static int CURING_TIME_FACTOR = 2;
    /** Drying speed in percent in hot, dry lands (deserts and ash lands), and in damp ones (marshes and swamps). */
    public static int DRY_CLIMATE_PERCENT = 150;
    public static int DAMP_CLIMATE_PERCENT = 75;

    // Smithing
    /** Seconds a Foundry or Large Forge takes to melt one round, before bellows and racial speed. */
    public static int CRUCIBLE_MELT_SECONDS = 60;
    /** Ingots of molten metal a crucible holds. */
    public static int CRUCIBLE_INGOTS = 64;

    // Coins
    /** Copper coins in a silver coin. */
    public static int COPPER_PER_SILVER = 12;
    /** Silver coins in a gold coin. */
    public static int SILVER_PER_GOLD = 20;

    // Deep creatures
    /** Should deep creatures and cave fish spawn below the Misty Mountains? */
    public static boolean DEEP_CREATURES = true;
    /** Most deep creatures around one player. */
    public static int DEEP_CREATURE_CAP = 6;
    /** Most cave fish around one player. */
    public static int DEEP_FISH_CAP = 8;
    /** Blocks from a player that deep creatures and fish spawn within. */
    public static int DEEP_SPAWN_RADIUS = 40;
    /** Blocks between Lung Krakens. */
    public static int KRAKEN_SPACING = 70;
    /** In-game days before a lake's slain kraken comes back; 0 means never. */
    public static int KRAKEN_RESPAWN_DAYS = 7;

    /** Loads the file once; later calls do nothing. */
    public static void load() {
        if (CONFIG == null) registerConfigs();
    }

    public static void registerConfigs() {
        configs = new ConfigProvider();
        createConfigs();
        CONFIG = SimpleConfig.of(PATH).provider(configs).request();
        assignConfigs();
    }

    public static void registerOrRefreshLocalization() {
        if (CONFIG == null) {
            registerConfigs();
        }
        configs = new ConfigProvider();
        createConfigs();
        CONFIG.refreshComments(configs);
        assignConfigs();
    }

    private static void add(String description, String key, Object value) {
        configs.addDescription(description);
        configs.addKeyValuePair(new Pair<>(key, value), value instanceof Boolean ? "boolean" : "int");
    }

    private static void createConfigs() {
        configs.addSection("Middle-earth gameplay");
        configs.addComment("Times are in seconds unless the name says days. Aging days are Middle-earth days.");
        configs.addLineJump();

        configs.addComment("Brewing");
        add("Days a brew ages in a keg before it is fine.", "brewFineDays", 36);
        add("Days a brew ages in a keg before it is fully aged.", "brewAgedDays", 72);
        add("Days a Dorwinion white ages before it sparkles.", "sparklingDays", 12);
        add("Servings a keg holds. Needs a restart.", "kegServings", 12);
        add("Servings a big keg holds. Needs a restart.", "bigKegServings", 48);
        add("Highest Merry level drinking can reach (4 is Merry V).", "merryMaxLevel", 4);
        add("Seconds Merry lasts at its lowest level.", "merrySeconds", 45);
        add("Extra seconds of Merry per level.", "merrySecondsPerLevel", 15);
        add("Seconds after a Dorwinion wine in which another makes you drowsy.", "dorwinionHeadySeconds", 120);
        add("Seconds Drowsy lasts.", "drowsySeconds", 60);
        add("Seconds you nod off for when drinking Dorwinion wine while drowsy.", "nodOffSeconds", 4);
        configs.addLineJump();

        configs.addComment("Cooking");
        add("Seconds a crockpot takes to cook once warm.", "potCookSeconds", 20);
        add("Seconds a bunch takes to dry on a rack in open air. A fire below makes it four times faster.", "dryingSeconds", 1200);
        add("How many times longer salted meat and fish take to cure on a rack than a bunch takes to dry.", "curingTimeFactor", 2);
        add("Rack drying speed in percent in hot, dry lands (deserts and ash lands).", "dryClimatePercent", 150);
        add("Rack drying speed in percent in damp lands (marshes and swamps).", "dampClimatePercent", 75);
        configs.addLineJump();

        configs.addComment("Smithing");
        add("Seconds a Foundry or Large Forge takes to melt one round, before bellows and racial speed.", "crucibleMeltSeconds", 60);
        add("Ingots of molten metal a crucible holds.", "crucibleIngots", 64);
        configs.addLineJump();

        configs.addComment("Coins");
        add("Copper coins in a silver coin.", "copperPerSilver", 12);
        add("Silver coins in a gold coin.", "silverPerGold", 20);
        configs.addLineJump();

        configs.addComment("Deep creatures");
        add("Should deep creatures and cave fish spawn below the Misty Mountains?", "deepCreatures", true);
        add("Most deep creatures around one player.", "deepCreatureCap", 6);
        add("Most cave fish around one player.", "deepFishCap", 8);
        add("Blocks from a player that deep creatures and fish spawn within (17 or more).", "deepSpawnRadius", 40);
        add("Blocks between Lung Krakens.", "krakenSpacing", 70);
        add("In-game days before a lake's slain kraken comes back (0 for never).", "krakenRespawnDays", 7);
    }

    private static int atLeast(String key, int def, int min) {
        return Math.max(min, CONFIG.getOrDefault(key, def));
    }

    private static void assignConfigs() {
        BREW_FINE_DAYS = atLeast("brewFineDays", 36, 0);
        BREW_AGED_DAYS = atLeast("brewAgedDays", 72, BREW_FINE_DAYS);
        SPARKLING_DAYS = atLeast("sparklingDays", 12, 0);
        KEG_SERVINGS = atLeast("kegServings", 12, 1);
        BIG_KEG_SERVINGS = atLeast("bigKegServings", 48, 1);
        MERRY_MAX_LEVEL = atLeast("merryMaxLevel", 4, 0);
        MERRY_SECONDS = atLeast("merrySeconds", 45, 1);
        MERRY_SECONDS_PER_LEVEL = atLeast("merrySecondsPerLevel", 15, 0);
        DORWINION_HEADY_SECONDS = atLeast("dorwinionHeadySeconds", 120, 1);
        DROWSY_SECONDS = atLeast("drowsySeconds", 60, 1);
        NOD_OFF_SECONDS = atLeast("nodOffSeconds", 4, 0);

        POT_COOK_SECONDS = atLeast("potCookSeconds", 20, 1);
        DRYING_SECONDS = atLeast("dryingSeconds", 1200, 1);
        CURING_TIME_FACTOR = atLeast("curingTimeFactor", 2, 1);
        DRY_CLIMATE_PERCENT = atLeast("dryClimatePercent", 150, 1);
        DAMP_CLIMATE_PERCENT = atLeast("dampClimatePercent", 75, 1);

        CRUCIBLE_MELT_SECONDS = atLeast("crucibleMeltSeconds", 60, 1);
        CRUCIBLE_INGOTS = atLeast("crucibleIngots", 64, 1);

        COPPER_PER_SILVER = atLeast("copperPerSilver", 12, 1);
        SILVER_PER_GOLD = atLeast("silverPerGold", 20, 1);

        DEEP_CREATURES = CONFIG.getOrDefault("deepCreatures", true);
        DEEP_CREATURE_CAP = atLeast("deepCreatureCap", 6, 0);
        DEEP_FISH_CAP = atLeast("deepFishCap", 8, 0);
        DEEP_SPAWN_RADIUS = atLeast("deepSpawnRadius", 40, 17);
        KRAKEN_SPACING = atLeast("krakenSpacing", 70, 1);
        KRAKEN_RESPAWN_DAYS = atLeast("krakenRespawnDays", 7, 0);

        MiddleEarth.LOGGER.logDebugMsg("All gameplay configs (" + configs.getConfigsList().size() + ") have been set properly");
    }

    /** Re-reads this machine's own file without telling anyone. */
    public static void reloadLocal() {
        if (CONFIG == null) {
            registerConfigs();
            return;
        }
        CONFIG.reload();
        assignConfigs();
    }

    /** /middle_earth config reload */
    public static void reload() {
        reloadLocal();
        GameplayConfigSync.syncAll();
    }

    /** /middle_earth config reset */
    public static void reset() {
        if (CONFIG != null) {
            CONFIG.delete();
        }
        registerConfigs();
        GameplayConfigSync.syncAll();
    }

    /** The values players receive, under the same keys as the config file. */
    public static final SyncedInts SYNCED = new SyncedInts()
            .add("brewFineDays", () -> BREW_FINE_DAYS, v -> BREW_FINE_DAYS = v)
            .add("brewAgedDays", () -> BREW_AGED_DAYS, v -> BREW_AGED_DAYS = v)
            .add("sparklingDays", () -> SPARKLING_DAYS, v -> SPARKLING_DAYS = v)
            .add("kegServings", () -> KEG_SERVINGS, v -> KEG_SERVINGS = v)
            .add("bigKegServings", () -> BIG_KEG_SERVINGS, v -> BIG_KEG_SERVINGS = v)
            .add("merryMaxLevel", () -> MERRY_MAX_LEVEL, v -> MERRY_MAX_LEVEL = v)
            .add("merrySeconds", () -> MERRY_SECONDS, v -> MERRY_SECONDS = v)
            .add("merrySecondsPerLevel", () -> MERRY_SECONDS_PER_LEVEL, v -> MERRY_SECONDS_PER_LEVEL = v)
            .add("dorwinionHeadySeconds", () -> DORWINION_HEADY_SECONDS, v -> DORWINION_HEADY_SECONDS = v)
            .add("drowsySeconds", () -> DROWSY_SECONDS, v -> DROWSY_SECONDS = v)
            .add("nodOffSeconds", () -> NOD_OFF_SECONDS, v -> NOD_OFF_SECONDS = v)
            .add("potCookSeconds", () -> POT_COOK_SECONDS, v -> POT_COOK_SECONDS = v)
            .add("dryingSeconds", () -> DRYING_SECONDS, v -> DRYING_SECONDS = v)
            .add("curingTimeFactor", () -> CURING_TIME_FACTOR, v -> CURING_TIME_FACTOR = v)
            .add("crucibleMeltSeconds", () -> CRUCIBLE_MELT_SECONDS, v -> CRUCIBLE_MELT_SECONDS = v)
            .add("crucibleIngots", () -> CRUCIBLE_INGOTS, v -> CRUCIBLE_INGOTS = v)
            .add("copperPerSilver", () -> COPPER_PER_SILVER, v -> COPPER_PER_SILVER = v)
            .add("silverPerGold", () -> SILVER_PER_GOLD, v -> SILVER_PER_GOLD = v)
            .addFlag("deepCreatures", () -> DEEP_CREATURES, v -> DEEP_CREATURES = v)
            .add("deepCreatureCap", () -> DEEP_CREATURE_CAP, v -> DEEP_CREATURE_CAP = v)
            .add("deepFishCap", () -> DEEP_FISH_CAP, v -> DEEP_FISH_CAP = v)
            .add("deepSpawnRadius", () -> DEEP_SPAWN_RADIUS, v -> DEEP_SPAWN_RADIUS = v)
            .add("krakenSpacing", () -> KRAKEN_SPACING, v -> KRAKEN_SPACING = v)
            .add("krakenRespawnDays", () -> KRAKEN_RESPAWN_DAYS, v -> KRAKEN_RESPAWN_DAYS = v);
}
