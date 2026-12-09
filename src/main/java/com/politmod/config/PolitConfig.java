package com.politmod.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Common configuration options for PolitMod.
 */
public final class PolitConfig {
    public static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.IntValue BASE_CLAIM_LIMIT;
    public static final ForgeConfigSpec.IntValue CLAIMS_PER_MEMBER;
    public static final ForgeConfigSpec.BooleanValue ALLOW_NON_ADJACENT_CLAIMS;
    public static final ForgeConfigSpec.BooleanValue PROTECT_EXPLOSIONS;
    public static final ForgeConfigSpec.IntValue INVITE_TIMEOUT_SECONDS;
    public static final ForgeConfigSpec.BooleanValue SHOW_TERRITORY_NOTIFICATIONS;

    public static final ForgeConfigSpec.LongValue STARTING_COINS;
    public static final ForgeConfigSpec.LongValue NATION_CREATE_COST;
    public static final ForgeConfigSpec.LongValue CHUNK_CLAIM_COST;

    public static final ForgeConfigSpec.LongValue AMMO_FACTORY_BUILD_COST;
    public static final ForgeConfigSpec.LongValue GROUND_FACTORY_BUILD_COST;
    public static final ForgeConfigSpec.LongValue HELI_FACTORY_BUILD_COST;
    public static final ForgeConfigSpec.DoubleValue FACTORY_PRICE_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue FACTORY_TIME_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue MAX_QUEUE_PER_FACTORY;

    public static final ForgeConfigSpec.LongValue CIV_TOWN_HALL_BASE_COST;
    public static final ForgeConfigSpec.LongValue CIV_HOUSING_BASE_COST;
    public static final ForgeConfigSpec.LongValue CIV_DEFENSE_HQ_BASE_COST;
    public static final ForgeConfigSpec.LongValue ECO_TAX_OFFICE_BASE_COST;
    public static final ForgeConfigSpec.LongValue ECO_TRADE_EXCHANGE_BASE_COST;
    public static final ForgeConfigSpec.LongValue ECO_STATE_BANK_BASE_COST;
    public static final ForgeConfigSpec.LongValue ECO_MINT_BASE_COST;
    public static final ForgeConfigSpec.LongValue ECO_EXPORT_HUB_BASE_COST;
    public static final ForgeConfigSpec.IntValue ECONOMY_INCOME_INTERVAL_SECONDS;

    public static final ForgeConfigSpec.IntValue RESOURCE_DAY_CYCLE_SECONDS;
    public static final ForgeConfigSpec.LongValue SMELTER_BASE_COST;
    public static final ForgeConfigSpec.IntValue MAX_SMELTERS;
    public static final ForgeConfigSpec.DoubleValue PRODUCER_COST_MULTIPLIER;

    public static final ForgeConfigSpec.BooleanValue PROJECTILE_CHUNK_LOADING;
    public static final ForgeConfigSpec.IntValue PROJECTILE_MAX_FORCED_CHUNKS;
    public static final ForgeConfigSpec.IntValue PROJECTILE_MAX_CHUNKS_PER_TICK;
    public static final ForgeConfigSpec.IntValue PROJECTILE_CHUNK_TTL_TICKS;
    public static final ForgeConfigSpec.BooleanValue PROJECTILE_SALVO_COALESCING;
    public static final ForgeConfigSpec.IntValue SALVO_WINDOW_TICKS;
    public static final ForgeConfigSpec.IntValue SALVO_MAX_STACK;

    public static final ForgeConfigSpec.ConfigValue<String> BOT_API_URL;
    public static final ForgeConfigSpec.IntValue WAR_BATTLE_DURATION_MINUTES;
    public static final ForgeConfigSpec.IntValue WAR_CHUNK_CAPTURE_SECONDS;
    public static final ForgeConfigSpec.IntValue WAR_CAPITAL_CAPTURE_SECONDS;
    public static final ForgeConfigSpec.IntValue WAR_CAPITAL_CAPTURE_RADIUS;

    static {
        BUILDER.push("nations");
        BASE_CLAIM_LIMIT = BUILDER
                .comment("Base number of chunks a nation can claim regardless of member count.")
                .defineInRange("baseClaimLimit", 100, 1, 5000);
        CLAIMS_PER_MEMBER = BUILDER
                .comment("Additional chunk claims granted per member in the nation.")
                .defineInRange("claimsPerMember", 250, 0, 5000);
        ALLOW_NON_ADJACENT_CLAIMS = BUILDER
                .comment("Allow claiming chunks that are not adjacent to existing nation territory.")
                .define("allowNonAdjacentClaims", true);
        INVITE_TIMEOUT_SECONDS = BUILDER
                .comment("How long a nation invitation stays valid, in seconds.")
                .defineInRange("inviteTimeoutSeconds", 300, 30, 86400);
        BUILDER.pop();

        BUILDER.push("economy");
        STARTING_COINS = BUILDER
                .comment("Starting PolitCoins balance granted to new players.")
                .defineInRange("startingCoins", 100L, 0L, 1_000_000_000L);
        NATION_CREATE_COST = BUILDER
                .comment("Cost in PolitCoins to found a new nation.")
                .defineInRange("nationCreateCost", 50L, 0L, 1_000_000_000L);
        CHUNK_CLAIM_COST = BUILDER
                .comment("Cost in PolitCoins to claim a chunk (uses nation treasury first, then player balance).")
                .defineInRange("chunkClaimCost", 10L, 0L, 1_000_000_000L);
        BUILDER.pop();

        BUILDER.push("factories");
        AMMO_FACTORY_BUILD_COST = BUILDER
                .comment("PolitCoins cost for a nation to construct the Ammo Factory.")
                .defineInRange("ammoFactoryBuildCost", 100L, 0L, 1_000_000_000L);
        GROUND_FACTORY_BUILD_COST = BUILDER
                .comment("PolitCoins cost for a nation to construct the Ground Vehicle Factory.")
                .defineInRange("groundFactoryBuildCost", 250L, 0L, 1_000_000_000L);
        HELI_FACTORY_BUILD_COST = BUILDER
                .comment("PolitCoins cost for a nation to construct the Helicopter Factory.")
                .defineInRange("heliFactoryBuildCost", 400L, 0L, 1_000_000_000L);
        FACTORY_PRICE_MULTIPLIER = BUILDER
                .comment("Global multiplier applied to PolitCoins production costs in military factories.")
                .defineInRange("factoryPriceMultiplier", 1.0D, 0.0D, 50.0D);
        FACTORY_TIME_MULTIPLIER = BUILDER
                .comment("Global multiplier applied to production duration in military factories (0 = near instant).")
                .defineInRange("factoryTimeMultiplier", 1.0D, 0.0D, 50.0D);
        MAX_QUEUE_PER_FACTORY = BUILDER
                .comment("Maximum number of queued orders allowed per military factory.")
                .defineInRange("maxQueuePerFactory", 6, 1, 32);
        BUILDER.pop();

        BUILDER.push("buildings");
        CIV_TOWN_HALL_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for Town Hall (increases max chunk claims and lowers claim cost).")
                .defineInRange("townHallBaseCost", 120L, 0L, 1_000_000_000L);
        CIV_HOUSING_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for Residential Quarter (bonus claims per member and home-territory regeneration).")
                .defineInRange("housingBaseCost", 100L, 0L, 1_000_000_000L);
        CIV_DEFENSE_HQ_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for Defense HQ (speeds up military factories and boosts home movement).")
                .defineInRange("defenseHqBaseCost", 160L, 0L, 1_000_000_000L);
        ECO_TAX_OFFICE_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for Tax Office (passive treasury income per cycle based on territory size).")
                .defineInRange("taxOfficeBaseCost", 120L, 0L, 1_000_000_000L);
        ECO_TRADE_EXCHANGE_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for Trade Exchange (factory order discount and online-member income).")
                .defineInRange("tradeExchangeBaseCost", 180L, 0L, 1_000_000_000L);
        ECO_STATE_BANK_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for State Bank (interest income on nation treasury per cycle).")
                .defineInRange("stateBankBaseCost", 220L, 0L, 1_000_000_000L);
        ECO_MINT_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for Royal Mint (steady flat PolitCoins output per cycle).")
                .defineInRange("mintBaseCost", 150L, 0L, 1_000_000_000L);
        ECO_EXPORT_HUB_BASE_COST = BUILDER
                .comment("Level 1 PolitCoins cost for Export Terminal (passive coins + warehouse sell price bonus).")
                .defineInRange("exportHubBaseCost", 190L, 0L, 1_000_000_000L);
        ECONOMY_INCOME_INTERVAL_SECONDS = BUILDER
                .comment("Interval in seconds between passive PolitCoins treasury payouts from Economy buildings.")
                .defineInRange("economyIncomeIntervalSeconds", 60, 10, 3600);
        BUILDER.pop();

        BUILDER.push("industry");
        RESOURCE_DAY_CYCLE_SECONDS = BUILDER
                .comment("Interval in seconds for passive mines & resource factories (default 1200 = 1 Minecraft day).")
                .defineInRange("resourceDayCycleSeconds", 1200, 15, 86400);
        SMELTER_BASE_COST = BUILDER
                .comment("Base PolitCoins cost to construct Smelter #1 (higher slots and upgrades scale from this).")
                .defineInRange("smelterBaseCost", 120L, 0L, 1_000_000_000L);
        MAX_SMELTERS = BUILDER
                .comment("Maximum number of Smelter factories a nation can build.")
                .defineInRange("maxSmelters", 3, 1, 6);
        PRODUCER_COST_MULTIPLIER = BUILDER
                .comment("Global PolitCoins cost multiplier for resource mines & factories.")
                .defineInRange("producerCostMultiplier", 1.0D, 0.0D, 50.0D);
        BUILDER.pop();

        BUILDER.push("protection");
        PROTECT_EXPLOSIONS = BUILDER
                .comment("Prevent explosions from breaking blocks inside claimed territory.")
                .define("protectExplosions", true);
        SHOW_TERRITORY_NOTIFICATIONS = BUILDER
                .comment("Show an action-bar banner when a player crosses into or out of claimed territory.")
                .define("showTerritoryNotifications", true);
        BUILDER.pop();

        BUILDER.push("projectiles");
        PROJECTILE_CHUNK_LOADING = BUILDER
                .comment("Force-load chunks ahead of flying Superb Warfare shells/rockets so they travel and detonate beyond view distance.")
                .define("projectileChunkLoading", true);
        PROJECTILE_MAX_FORCED_CHUNKS = BUILDER
                .comment("Maximum simultaneous chunks force-loaded by flying projectiles.")
                .defineInRange("maxForcedChunks", 128, 16, 512);
        PROJECTILE_MAX_CHUNKS_PER_TICK = BUILDER
                .comment("Maximum new chunks force-loaded per server tick for projectiles.")
                .defineInRange("maxChunksPerTick", 16, 1, 64);
        PROJECTILE_CHUNK_TTL_TICKS = BUILDER
                .comment("Ticks a projectile-loaded chunk stays active after the last projectile leaves it.")
                .defineInRange("chunkTtlTicks", 25, 5, 200);
        PROJECTILE_SALVO_COALESCING = BUILDER
                .comment("Merge rapid multi-rocket / multi-shell salvos into a single optimized carrier entity in flight.")
                .define("salvoCoalescing", true);
        SALVO_WINDOW_TICKS = BUILDER
                .comment("Burst window in ticks during which identical projectiles from the same shooter merge into one carrier.")
                .defineInRange("salvoWindowTicks", 8, 1, 40);
        SALVO_MAX_STACK = BUILDER
                .comment("Maximum number of salvo projectiles merged into one carrier entity.")
                .defineInRange("salvoMaxStack", 16, 2, 64);
        BUILDER.pop();

        BUILDER.push("war");
        BOT_API_URL = BUILDER
                .comment("Base URL of the VORDEX Discord bot HTTP API (e.g. https://vordex-khmn.onrender.com) for war sync & announcements.")
                .define("botApiUrl", "https://vordex-khmn.onrender.com");
        WAR_BATTLE_DURATION_MINUTES = BUILDER
                .comment("Default duration of a scheduled war battle window in minutes.")
                .defineInRange("warBattleDurationMinutes", 120, 15, 720);
        WAR_CHUNK_CAPTURE_SECONDS = BUILDER
                .comment("Seconds required to capture a regular enemy chunk with the Capture Flag.")
                .defineInRange("warChunkCaptureSeconds", 300, 10, 3600);
        WAR_CAPITAL_CAPTURE_SECONDS = BUILDER
                .comment("Seconds required to capture an enemy capital chunk (captures radius around it).")
                .defineInRange("warCapitalCaptureSeconds", 1800, 30, 7200);
        WAR_CAPITAL_CAPTURE_RADIUS = BUILDER
                .comment("Chunk radius around a captured capital that also transfers to the attacker.")
                .defineInRange("warCapitalCaptureRadius", 10, 1, 32);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private PolitConfig() {
    }
}
