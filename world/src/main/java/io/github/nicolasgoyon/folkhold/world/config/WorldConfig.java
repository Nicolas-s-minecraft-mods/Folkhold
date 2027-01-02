package io.github.nicolasgoyon.folkhold.world.config;

import io.github.nicolasgoyon.folkhold.core.sim.construction.Reach;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobTradeRules;
import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSite;
import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server configuration of the world mod: file {@code folkhold_world-server.toml} in the {@code serverconfig}
 * folder of each world.
 *
 * <p>The values of the units (attributes, attack interval and range, charge speed) apply to units that spawn after
 * the change. Existing units keep their values. The other values, for example the values of the section {@code raid},
 * apply at once.
 */
public final class WorldConfig {
    static final String KEY_PREFIX = "folkhold_world.configuration.";

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue HEALTH_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue DAMAGE_MULTIPLIER;

    public static final ModConfigSpec.IntValue PATROL_RADIUS;
    public static final ModConfigSpec.BooleanValue GUARD_STATIONS;
    public static final ModConfigSpec.DoubleValue ROUND_GUARD_SHARE;
    public static final ModConfigSpec.IntValue CHASE_RADIUS;
    public static final ModConfigSpec.IntValue ALERT_RADIUS;
    public static final ModConfigSpec.IntValue MONSTER_ALERT_DISTANCE;
    public static final ModConfigSpec.BooleanValue MONSTERS_ATTACK_GUARDS;

    public static final ModConfigSpec.IntValue VILLAGE_RADIUS;
    public static final ModConfigSpec.IntValue VILLAGE_MESSAGE_RADIUS;
    public static final ModConfigSpec.IntValue VILLAGE_MESSAGE_MARGIN;
    public static final ModConfigSpec.IntValue SPAWN_PROTECTION_RADIUS;
    public static final ModConfigSpec.IntValue CALM_DELAY_SECONDS;
    public static final ModConfigSpec.IntValue BUILDERS;
    public static final ModConfigSpec.IntValue HANDYMEN;
    public static final ModConfigSpec.IntValue HEART_SHIFT;
    public static final ModConfigSpec.IntValue HEART_WATER_PERCENT;
    public static final ModConfigSpec.IntValue HEART_WATER_WIDE_PERCENT;
    public static final ModConfigSpec.IntValue STREET_CUT_FILL;


    public static final ModConfigSpec.IntValue CAPTAIN_AURA_RADIUS;
    public static final ModConfigSpec.DoubleValue CAPTAIN_ROUT_SHARE;
    public static final ModConfigSpec.IntValue CAPTAIN_ROUT_SECONDS;
    public static final ModConfigSpec.DoubleValue CAPTAIN_ROUT_SPEED;
    public static final ModConfigSpec.IntValue CAPTAIN_ROUT_WEAKNESS_LEVEL;
    public static final ModConfigSpec.IntValue CAPTAIN_AURA_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue CAPTAIN_AURA_DURATION_TICKS;
    public static final ModConfigSpec.IntValue CAPTAIN_AURA_LEVEL;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WAR_HORN_CULTURES;
    public static final ModConfigSpec.IntValue WAR_HORN_SECONDS;
    public static final ModConfigSpec.IntValue WAR_HORN_INTERVAL_SECONDS;
    public static final ModConfigSpec.IntValue WAR_HORN_LEVEL;
    public static final ModConfigSpec.IntValue ARCHER_ATTACK_INTERVAL_TICKS;
    public static final ModConfigSpec.DoubleValue ARCHER_ATTACK_RADIUS;
    public static final ModConfigSpec.DoubleValue ARCHER_BOLT_SPEED;
    public static final ModConfigSpec.DoubleValue HEALER_HEAL_AMOUNT;
    public static final ModConfigSpec.IntValue HEALER_HEAL_COOLDOWN_SECONDS;
    public static final ModConfigSpec.DoubleValue HEALER_WOUNDED_SHARE;
    public static final ModConfigSpec.DoubleValue HEALER_SEARCH_RADIUS;
    public static final ModConfigSpec.IntValue HEALER_BUFF_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue HEALER_BUFF_SECONDS;
    public static final ModConfigSpec.IntValue HEALER_SUPPLY;
    public static final ModConfigSpec.IntValue HEALER_SUPPLY_REFILL_SECONDS;
    public static final ModConfigSpec.DoubleValue HEALER_BUFF_RADIUS;
    public static final ModConfigSpec.IntValue HEALER_REGENERATION_LEVEL;
    public static final ModConfigSpec.IntValue HEALER_RESISTANCE_LEVEL;
    public static final ModConfigSpec.IntValue GOLEM_CHASE_RADIUS;
    public static final ModConfigSpec.DoubleValue GOLEM_KNOCKBACK_RESISTANCE;
    public static final ModConfigSpec.DoubleValue GOLEM_THROW_UP_SPEED;
    public static final ModConfigSpec.IntValue RIDER_PATROL_RADIUS;
    public static final ModConfigSpec.DoubleValue RIDER_HORSE_HEALTH;
    public static final ModConfigSpec.DoubleValue RIDER_HORSE_SPEED;
    public static final ModConfigSpec.DoubleValue RIDER_CHARGE_SPEED;
    public static final ModConfigSpec.IntValue RAID_HEART_RADIUS;
    public static final ModConfigSpec.IntValue RAID_SPAWN_MIN_DISTANCE;
    public static final ModConfigSpec.IntValue RAID_SPAWN_MAX_DISTANCE;
    public static final ModConfigSpec.IntValue RAID_CAMP_SIDE_DISTANCE;
    public static final ModConfigSpec.IntValue RAID_CAMP_SIDE_SPREAD;
    public static final ModConfigSpec.IntValue RAID_EXTRA_RAVAGERS_LEVEL_4;
    public static final ModConfigSpec.IntValue RAID_EXTRA_RAVAGERS_LEVEL_5;
    public static final ModConfigSpec.IntValue RAID_GATE_FORCE_SECONDS;
    public static final ModConfigSpec.IntValue RAID_GATE_FORCE_MEMORY_SECONDS;
    public static final ModConfigSpec.IntValue RAID_GATE_BREAK_AFTER_SECONDS;
    public static final ModConfigSpec.IntValue RAID_GATE_BREAK_SECONDS;
    public static final ModConfigSpec.IntValue GARRISON_REFILL_DELAY_SECONDS;
    public static final ModConfigSpec.IntValue DETACHMENT_GUARDS;
    public static final ModConfigSpec.IntValue GARRISON_ACTIVATION_RADIUS;
    public static final ModConfigSpec.IntValue VILLAGE_TICKING_CHUNKS;
    public static final ModConfigSpec.IntValue PEN_ANIMALS;
    public static final ModConfigSpec.IntValue PEN_REPLACE_SECONDS;
    public static final ModConfigSpec.IntValue INHABITANT_LIMIT;
    public static final ModConfigSpec.IntValue ARCHER_ROTATION_SECONDS;

    public static final ModConfigSpec.DoubleValue REPUTATION_VILLAGE_WEIGHT;
    public static final ModConfigSpec.DoubleValue REPUTATION_ALLY_SPREAD;
    public static final ModConfigSpec.DoubleValue REPUTATION_ENEMY_SPREAD;
    public static final ModConfigSpec.IntValue REPUTATION_KILL_UNIT;
    public static final ModConfigSpec.IntValue REPUTATION_HIT_UNIT;
    public static final ModConfigSpec.IntValue REPUTATION_KILL_MONSTER;
    public static final ModConfigSpec.IntValue REPUTATION_OFFENSE;
    public static final ModConfigSpec.IntValue REPUTATION_OFFENSE_WINDOW_SECONDS;
    public static final ModConfigSpec.IntValue REPUTATION_DESTROY_VILLAGE;
    public static final ModConfigSpec.IntValue REPUTATION_HIT_CAT;
    public static final ModConfigSpec.IntValue REPUTATION_KILL_CAT;
    public static final ModConfigSpec.IntValue REPUTATION_RAID_CARAVAN;
    public static final ModConfigSpec.IntValue REPUTATION_TAKE_SHIP;

    public static final ModConfigSpec.IntValue RAID_REWARD_MIN_KILLS;
    public static final ModConfigSpec.DoubleValue RAID_REWARD_MIN_DAMAGE;
    public static final ModConfigSpec.IntValue RAID_FALL_EXPERIENCE_PERCENT;
    public static final ModConfigSpec.IntValue RAID_FALL_STOCK_PERCENT;
    public static final ModConfigSpec.IntValue RAID_HOLD_REPUTATION;
    public static final ModConfigSpec.IntValue RAID_FALL_REPUTATION;
    public static final ModConfigSpec.IntValue RAID_FALL_COOLDOWN_TICKS;

    public static final ModConfigSpec.IntValue DISCOVERY_RADIUS;
    public static final ModConfigSpec.IntValue ADMIN_DISCOVERY_RADIUS;
    public static final ModConfigSpec.IntValue DISCOVERY_CHECKS_PER_TICK;
    public static final ModConfigSpec.IntValue SIMULATION_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue SIMULATION_CYCLE_LENGTH;
    public static final ModConfigSpec.DoubleValue SIMULATION_BUDGET_MS;
    public static final ModConfigSpec.DoubleValue LEVEL_BASE_PROSPERITY;
    public static final ModConfigSpec.IntValue LEVEL_MAX_GAIN_PER_CYCLE;
    public static final ModConfigSpec.IntValue LEVEL_CAPTAIN_DEATH_LOSS;
    public static final ModConfigSpec.IntValue ECONOMY_WORKERS_PER_JOB;
    public static final ModConfigSpec.DoubleValue ECONOMY_DECAY_RATE;
    public static final ModConfigSpec.DoubleValue ECONOMY_ELASTICITY;
    public static final ModConfigSpec.IntValue ECONOMY_START_TREASURY;
    public static final ModConfigSpec.IntValue ECONOMY_TREASURY_MINIMUM;
    public static final ModConfigSpec.IntValue ECONOMY_SKILL_CYCLE_EXPERIENCE;
    public static final ModConfigSpec.IntValue ECONOMY_SKILL_NEED_TRADE_EXPERIENCE;
    public static final ModConfigSpec.IntValue ECONOMY_SKILL_JOB_TRADE_EXPERIENCE;
    public static final ModConfigSpec.BooleanValue ECONOMY_JOB_TRADES_ENABLED;
    public static final ModConfigSpec.DoubleValue ECONOMY_JOB_TRADE_SELL_MARKUP;
    public static final ModConfigSpec.DoubleValue ECONOMY_SKILL_FRIEND_STEP;
    public static final ModConfigSpec.DoubleValue ECONOMY_SKILL_ALLY_STEP;
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> ECONOMY_JOB_TRADE_ENCHANT_NEUTRAL;
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> ECONOMY_JOB_TRADE_ENCHANT_FRIEND;
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> ECONOMY_JOB_TRADE_ENCHANT_ALLY;
    public static final ModConfigSpec.DoubleValue ECONOMY_JOB_TRADE_BUY_MARKDOWN;
    public static final ModConfigSpec.DoubleValue ECONOMY_JOB_TRADE_WORK_FACTOR;

    public static final ModConfigSpec.IntValue GROUP_BLOCKS_PER_TICK;
    public static final ModConfigSpec.IntValue GROUP_MAX_GROUPS;
    public static final ModConfigSpec.IntValue GROUP_MATERIALIZE_DISTANCE;
    public static final ModConfigSpec.IntValue GROUP_DEMATERIALIZE_MARGIN;
    public static final ModConfigSpec.IntValue ROUTE_STEP;
    public static final ModConfigSpec.IntValue ROUTE_MAX_LENGTH;
    public static final ModConfigSpec.IntValue ROUTE_MAX_NODES;
    public static final ModConfigSpec.BooleanValue ROUTE_BOATS;
    public static final ModConfigSpec.IntValue ROUTE_DETAIL_STEP;
    public static final ModConfigSpec.IntValue ROUTE_MAX_RISE;
    public static final ModConfigSpec.IntValue ROUTE_CORRIDOR;
    public static final ModConfigSpec.IntValue ROUTE_DETAIL_MAX_NODES;
    public static final ModConfigSpec.IntValue TRADE_CARAVANS_PER_TICK;
    public static final ModConfigSpec.IntValue TRADE_CARAVAN_CAPACITY;
    public static final ModConfigSpec.IntValue TRADE_ROUTES_PER_TICK;
    public static final ModConfigSpec.IntValue TRADE_RELATION_GAIN;
    public static final ModConfigSpec.IntValue TRAVELING_MERCHANTS;
    public static final ModConfigSpec.IntValue TRAVELING_STAY_TICKS;

    public static final ModConfigSpec.IntValue QUEST_OFFER_MINUTES;
    public static final ModConfigSpec.IntValue QUEST_DELIVERY_MINUTES;
    public static final ModConfigSpec.DoubleValue QUEST_DELIVERY_BONUS;
    public static final ModConfigSpec.IntValue QUEST_DELIVERY_REPUTATION;
    public static final ModConfigSpec.IntValue QUEST_DELIVERY_MAX_COUNT;
    public static final ModConfigSpec.IntValue QUEST_FRIEND_REWARD;
    public static final ModConfigSpec.IntValue QUEST_MAX_ACTIVE;
    public static final ModConfigSpec.IntValue QUEST_FAILURE_REPUTATION;
    public static final ModConfigSpec.DoubleValue QUEST_START_ITEMS_PENALTY;
    public static final ModConfigSpec.IntValue QUEST_MAX_START_ITEM_QUESTS;
    public static final ModConfigSpec.DoubleValue QUEST_MAX_NEED_SHARE;
    public static final ModConfigSpec.IntValue QUEST_HUNT_RADIUS;
    public static final ModConfigSpec.BooleanValue QUEST_ESCORT_OFFERS;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_WAIT_TICKS;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_DISTANCE;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_AWAY_SECONDS;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_AMBUSH_DISTANCE;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_AMBUSH_SECONDS;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_MINUTES;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_BLOCKS_PER_MINUTE;
    public static final ModConfigSpec.DoubleValue QUEST_ESCORT_REWARD_SHARE;
    public static final ModConfigSpec.IntValue QUEST_ESCORT_REPUTATION;

    public static final ModConfigSpec.DoubleValue MERCHANT_FRIEND_FACTOR;
    public static final ModConfigSpec.DoubleValue MERCHANT_ALLY_FACTOR;
    public static final ModConfigSpec.IntValue FERRY_PRICE;
    public static final ModConfigSpec.IntValue SCHEDULE_WORK_START;
    public static final ModConfigSpec.IntValue SCHEDULE_MARKET_START;
    public static final ModConfigSpec.IntValue SCHEDULE_MARKET_END;
    public static final ModConfigSpec.IntValue SCHEDULE_HOME_START;
    public static final ModConfigSpec.IntValue SCHEDULE_SLEEP_START;
    public static final ModConfigSpec.IntValue SCHEDULE_MARKET_DAY_PERIOD;
    public static final ModConfigSpec.IntValue SCHEDULE_MARKET_DAY_OFFERS;
    public static final ModConfigSpec.BooleanValue SCHEDULE_VILLAGE_MARKET_DAYS;
    public static final ModConfigSpec.IntValue SCHEDULE_WORKER_SPREAD_TICKS;
    public static final ModConfigSpec.BooleanValue SCHEDULE_NEAR_HOME;
    public static final ModConfigSpec.IntValue BANK_PILLAGE_VALUE;
    public static final ModConfigSpec.IntValue BANK_PILLAGE_LOSS;
    public static final ModConfigSpec.DoubleValue BANK_TREASURY_SHARE;

    public static final ModConfigSpec.IntValue CONSTRUCTION_REACH_HORIZONTAL;
    public static final ModConfigSpec.IntValue CONSTRUCTION_REACH_BELOW;
    public static final ModConfigSpec.IntValue CONSTRUCTION_REACH_ABOVE;
    public static final ModConfigSpec.IntValue CONSTRUCTION_BUILDER_TICKS;
    public static final ModConfigSpec.BooleanValue CONSTRUCTION_FREE_MATERIALS;
    public static final ModConfigSpec.DoubleValue CONSTRUCTION_VALUABLE_PRICE;
    public static final ModConfigSpec.DoubleValue CONSTRUCTION_RARE_PRICE;
    public static final ModConfigSpec.IntValue CONSTRUCTION_MATERIAL_QUEST_MINUTES;
    public static final ModConfigSpec.BooleanValue CONSTRUCTION_REPAIRS;
    public static final ModConfigSpec.BooleanValue CONSTRUCTION_FREE_REPAIRS;
    public static final ModConfigSpec.BooleanValue CONSTRUCTION_FREE_REPLANT;
    public static final ModConfigSpec.IntValue CONSTRUCTION_REPAIR_CHECK_SECONDS;
    public static final ModConfigSpec.IntValue CONSTRUCTION_CATCH_UP_STEPS;
    public static final ModConfigSpec.BooleanValue CONSTRUCTION_GROWTH;
    public static final ModConfigSpec.IntValue CONSTRUCTION_GROWTH_SURPLUS_DAYS;
    public static final ModConfigSpec.BooleanValue CONSTRUCTION_REBUILD;
    public static final ModConfigSpec.IntValue CONSTRUCTION_REBUILD_DELAY_DAYS;
    public static final ModConfigSpec.IntValue CONSTRUCTION_GROWTH_HOME_DELAY_DAYS;
    public static final ModConfigSpec.BooleanValue CONSTRUCTION_LAND;

    public static final UnitStats GUARD;
    public static final UnitStats ARCHER;
    public static final UnitStats CAPTAIN;
    public static final UnitStats HEALER;
    public static final UnitStats GOLEM;
    public static final UnitStats RIDER;
    public static final ModConfigSpec.IntValue PILLAGER_TERRITORY_RADIUS;
    public static final ModConfigSpec.IntValue PILLAGER_PATROL_DELAY_SECONDS;
    public static final ModConfigSpec.IntValue PILLAGER_PATROL_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue PILLAGER_PATROL_SIZE;
    public static final ModConfigSpec.IntValue PILLAGER_PATROLS_PER_CAMP;
    public static final ModConfigSpec.IntValue PILLAGER_PATROL_RESPAWN_MINUTES;
    public static final ModConfigSpec.IntValue PILLAGER_SWORN_ENEMY_EXTRA;
    public static final ModConfigSpec.IntValue PILLAGER_SPAWN_DISTANCE;
    public static final ModConfigSpec.IntValue PILLAGER_KILL_REPUTATION;
    public static final ModConfigSpec.BooleanValue PILLAGER_CARAVAN_ENCOUNTERS;
    public static final ModConfigSpec.DoubleValue PILLAGER_ENCOUNTER_DAMAGE;
    public static final ModConfigSpec.DoubleValue PILLAGER_ENCOUNTER_CARGO_LOSS;
    public static final ModConfigSpec.IntValue PILLAGER_ENCOUNTER_COOLDOWN_MINUTES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Global difficulty of the faction units.")
                .translation(KEY_PREFIX + "difficulty")
                .push("difficulty");
        HEALTH_MULTIPLIER = builder
                .comment("Multiplier for the health of all faction units.")
                .translation(KEY_PREFIX + "healthMultiplier")
                .defineInRange("healthMultiplier", 1.0, 0.1, 10.0);
        DAMAGE_MULTIPLIER = builder
                .comment("Multiplier for the attack damage of all faction units.")
                .translation(KEY_PREFIX + "damageMultiplier")
                .defineInRange("damageMultiplier", 1.0, 0.1, 10.0);
        builder.pop();

        builder.comment("Behavior of the village defenders.")
                .translation(KEY_PREFIX + "ai")
                .push("ai");
        PATROL_RADIUS = builder
                .comment("Radius in blocks of the patrol area around the home position.")
                .translation(KEY_PREFIX + "patrolRadius")
                .defineInRange("patrolRadius", 16, 2, 128);
        GUARD_STATIONS = builder
                .comment("By day, each guard with no post keeps a station inside a gate or at the foot of a tower. The",
                        "guards share the stations in turn, the gates first. False: the guards stay near their home,",
                        "near the heart.")
                .translation(KEY_PREFIX + "guardStations")
                .define("guardStations", true);
        ROUND_GUARD_SHARE = builder
                .comment("By day, the share of the guards of a town, a city or a capital that walk rounds from station",
                        "to station, around the heart (0 to 1). A village with rings sends 1 guard at least. At least",
                        "one guard keeps a station. A hamlet and a village have no rings, thus no rounds. 0 turns the",
                        "rounds off. The rounds need the guard stations (guardStations).")
                .translation(KEY_PREFIX + "roundGuardShare")
                .defineInRange("roundGuardShare", 0.2, 0.0, 1.0);
        CHASE_RADIUS = builder
                .comment("Radius in blocks of the chase area around the village heart (around the home position for a",
                        "unit without a village). The area also covers the wall of a large village and 24 blocks",
                        "around it. A unit chases a target only in this area, and not in the territory of another",
                        "faction. When the unit or its target leaves the area, the unit stops the chase and goes back.")
                .translation(KEY_PREFIX + "chaseRadius")
                .defineInRange("chaseRadius", 64, 4, 200);
        ALERT_RADIUS = builder
                .comment("Radius in blocks in which an attack on one unit alerts the other units.")
                .translation(KEY_PREFIX + "alertRadius")
                .defineInRange("alertRadius", 24, 4, 128);
        MONSTER_ALERT_DISTANCE = builder
                .comment("Distance in blocks from a villager. A monster that a unit fights starts the alert of the",
                        "village (bells, villagers that hide) only when a villager is at this distance or nearer. A",
                        "raider (pillager, vindicator, witch...), a player and a unit always start the alert. With 0,",
                        "each monster that a unit fights starts the alert.")
                .translation(KEY_PREFIX + "monsterAlertDistance")
                .defineInRange("monsterAlertDistance", 16, 0, 128);
        MONSTERS_ATTACK_GUARDS = builder
                .comment("Hostile monsters attack guards first, as they attack iron golems.",
                        "The entity types in the tag folkhold_world:ignores_guards never do.",
                        "Applies to monsters that spawn or load after the change.")
                .translation(KEY_PREFIX + "monstersAttackGuards")
                .define("monstersAttackGuards", true);
        builder.pop();

        builder.comment("Faction villages.")
                .translation(KEY_PREFIX + "village")
                .push("village");
        VILLAGE_RADIUS = builder
                .comment("Minimum radius in blocks of a village around its heart. The area of a village is this",
                        "radius and the area of its village structure (the box of its wall). Units in this area join",
                        "the village when they spawn. An alert reaches all units of the village in this area. The",
                        "territory of a village has a radius of at least 1.5 times this radius.")
                .translation(KEY_PREFIX + "villageRadius")
                .defineInRange("radius", 48, 8, 256);
        VILLAGE_MESSAGE_RADIUS = builder
                .comment("Smallest distance in blocks from a village heart where a player gets the village message",
                        "(village name, faction, reputation). A large village also gives the message at",
                        "messageMargin blocks from its structure area (the box of its wall).")
                .translation(KEY_PREFIX + "villageMessageRadius")
                .defineInRange("messageRadius", 50, 8, 256);
        VILLAGE_MESSAGE_MARGIN = builder
                .comment("Distance in blocks out of the structure area of a village (the box of its wall) where a",
                        "player gets the village message. Thus the message of a large village shows at its limit.")
                .translation(KEY_PREFIX + "villageMessageMargin")
                .defineInRange("messageMargin", 16, 0, 128);
        SPAWN_PROTECTION_RADIUS = builder
                .comment("Radius in blocks around a village heart where hostile monsters do not spawn naturally.",
                        "The protection also covers the area of the village structure of the heart.",
                        "0 turns off the protection.")
                .translation(KEY_PREFIX + "spawnProtectionRadius")
                .defineInRange("spawnProtectionRadius", 48, 0, 256);
        CALM_DELAY_SECONDS = builder
                .comment("Time in seconds without a threat before an alerted village becomes calm again.")
                .translation(KEY_PREFIX + "calmDelaySeconds")
                .defineInRange("calmDelaySeconds", 60, 5, 3600);
        BUILDERS = builder
                .comment("Number of builders in each village. The builders are inhabitants with no economic job.")
                .translation(KEY_PREFIX + "builders")
                .defineInRange("builders", 2, 0, 32);
        HANDYMEN = builder
                .comment("Number of handymen in each village. The handymen are inhabitants with no economic job.",
                        "They light the braziers of the village in the evening and put them out in the morning.")
                .translation(KEY_PREFIX + "handymen")
                .defineInRange("handymen", 1, 0, 16);
        HEART_SHIFT = builder
                .comment("Largest distance in blocks of the heart of a new village from its structure start. On a",
                        "steep start, the plaza moves to flatter ground at this distance or nearer. The range of the",
                        "structure can give a smaller limit. 0 turns off the search. Only a world that a version with",
                        "the search creates moves its villages. The value applies to the villages that the game did",
                        "not generate.")
                .translation(KEY_PREFIX + "heartShift")
                .defineInRange("heartShift", 48, 0, 48);
        HEART_WATER_PERCENT = builder
                .comment("Largest part in percent of wet points (water or lava) around the heart of a new village.",
                        "The site check reads 25 points, 4 blocks apart, in a square of 17 x 17 blocks around the",
                        "middle of the plaza. A site with more wet points is refused, and no village starts there.",
                        "100 turns off the rule. Only a world that a version with the rule creates has the rule. The",
                        "value applies to the villages that the game did not generate.")
                .translation(KEY_PREFIX + "heartWaterPercent")
                .defineInRange("heartWaterPercent", VillageSite.MAX_WET_PERCENT, 0, VillageSite.NO_WET_LIMIT);
        HEART_WATER_WIDE_PERCENT = builder
                .comment("Largest part in percent of wet points (water or lava) in the wide square around the heart of",
                        "a new village on land. The site check reads 25 points, 16 blocks apart, in a square of 65 x",
                        "65 blocks around the middle of the plaza. A site with more wet points is refused. A maritime",
                        "village has no such limit. 100 turns off the rule. The value applies to the villages that the",
                        "game did not generate.")
                .translation(KEY_PREFIX + "heartWaterWidePercent")
                .defineInRange("heartWaterWidePercent", VillageSite.MAX_WIDE_WET_PERCENT, 0,
                        VillageSite.NO_WET_LIMIT);
        STREET_CUT_FILL = builder
                .comment("Blocks of cut and fill on each side of the streets of a new village. The terrain beside",
                        "the street goes to the level of the street over this width. 0 changes only the street. The",
                        "value applies to the villages that the game did not generate.")
                .translation(KEY_PREFIX + "streetCutFill")
                .defineInRange("streetCutFill", 1, 0, 3);
        builder.pop();

        builder.comment("Garrison of each village. The level table sets the number of units and their equipment",
                        "(data/folkhold_world/folkhold/levels.json and garrison_equipment.json).")
                .translation(KEY_PREFIX + "garrison")
                .push("garrison");
        GARRISON_REFILL_DELAY_SECONDS = builder
                .comment("Time in seconds before the village spawns a new unit for a dead one. The village must be",
                        "calm.")
                .translation(KEY_PREFIX + "garrisonRefillDelaySeconds")
                .defineInRange("refillDelaySeconds", 300, 10, 86400);
        GARRISON_ACTIVATION_RADIUS = builder
                .comment("A heart creates its missing units only when a player is in this radius, in blocks.")
                .translation(KEY_PREFIX + "garrisonActivationRadius")
                .defineInRange("activationRadius", 64, 16, 256);
        VILLAGE_TICKING_CHUNKS = builder
                .comment("While a player is in the activation radius, the chunks of the village tick, also out of the",
                        "simulation distance of the player. This is the largest number of these chunks for each",
                        "village. The chunks nearest to the heart come first. The other chunks of the village stay",
                        "loaded, but their entities do not tick. 0: only the simulation distance of the players.")
                .translation(KEY_PREFIX + "villageTickingChunks")
                .defineInRange("villageTickingChunks", 600, 0, 4096);
        PEN_ANIMALS = builder
                .comment("Number of animals in the pen of a job building (cows for the rancher, sheep for the",
                        "shepherd). The heart of the village puts them into a complete pen one time. 0: no animals.")
                .translation(KEY_PREFIX + "penAnimals")
                .defineInRange("penAnimals", 3, 0, 8);
        PEN_REPLACE_SECONDS = builder
                .comment("When a pen has fewer animals than its number for this time, in seconds, the missing",
                        "animals come back.")
                .translation(KEY_PREFIX + "penReplaceSeconds")
                .defineInRange("penReplaceSeconds", 1200, 10, 86400);
        INHABITANT_LIMIT = builder
                .comment("Maximum number of inhabitants (villagers with no trades) in the world for each village.",
                        "0: no maximum. The number comes from the population of the settlement.",
                        "The places of the village (the beds of its homes, and a place in the hall for each builder",
                        "and handyman) are also a maximum. The server and the other mods can limit the number of",
                        "entities.")
                .translation(KEY_PREFIX + "inhabitantLimit")
                .defineInRange("inhabitantLimit", 0, 0, 10000);
        ARCHER_ROTATION_SECONDS = builder
                .comment("Mean time in seconds that a calm archer stays on one tower before it moves to another tower.",
                        "0 turns off the rotation.")
                .translation(KEY_PREFIX + "archerRotationSeconds")
                .defineInRange("archerRotationSeconds", 120, 0, 3600);
        builder.pop();

        builder.comment("Detachments: the guards of a faction in a vanilla village inside its territory.")
                .translation(KEY_PREFIX + "detachment")
                .push("detachment");
        DETACHMENT_GUARDS = builder
                .comment("Number of guards in a vanilla village inside the territory of a faction. 0 turns off the",
                        "detachments.")
                .translation(KEY_PREFIX + "detachmentGuards")
                .defineInRange("guards", 2, 0, 4);
        builder.pop();

        builder.comment("Captain: morale aura and effect of its death.")
                .translation(KEY_PREFIX + "captain")
                .push("captain");
        CAPTAIN_AURA_RADIUS = builder
                .comment("Radius in blocks of the morale aura (Strength for the units of the village).")
                .translation(KEY_PREFIX + "captainAuraRadius")
                .defineInRange("auraRadius", 16, 0, 64);
        CAPTAIN_ROUT_SHARE = builder
                .comment("Share of the units of the village that run away when the captain dies (0 to 1).")
                .translation(KEY_PREFIX + "captainRoutShare")
                .defineInRange("routShare", 0.3, 0.0, 1.0);
        CAPTAIN_ROUT_SECONDS = builder
                .comment("Duration in seconds of the rout and of the Weakness effect after the death of the captain.")
                .translation(KEY_PREFIX + "captainRoutSeconds")
                .defineInRange("routSeconds", 20, 1, 600);
        CAPTAIN_ROUT_SPEED = builder
                .comment("Speed modifier of a unit that runs back home in a rout (1 is the walk speed).")
                .translation(KEY_PREFIX + "captainRoutSpeed")
                .defineInRange("routSpeed", 1.3, 0.1, 4.0);
        CAPTAIN_ROUT_WEAKNESS_LEVEL = builder
                .comment("Level of the Weakness effect on the units of the village after the death of the captain.",
                        "0: no Weakness effect.")
                .translation(KEY_PREFIX + "captainRoutWeaknessLevel")
                .defineInRange("routWeaknessLevel", 1, 0, 5);
        CAPTAIN_AURA_INTERVAL_TICKS = builder
                .comment("Time in ticks between two updates of the morale aura. 20 ticks are 1 second.")
                .translation(KEY_PREFIX + "captainAuraIntervalTicks")
                .defineInRange("auraIntervalTicks", 40, 1, 1200);
        CAPTAIN_AURA_DURATION_TICKS = builder
                .comment("Duration in ticks of the Strength effect of each update of the aura. Make it longer than",
                        "auraIntervalTicks: else the effect stops between two updates.")
                .translation(KEY_PREFIX + "captainAuraDurationTicks")
                .defineInRange("auraDurationTicks", 60, 1, 2400);
        CAPTAIN_AURA_LEVEL = builder
                .comment("Level of the Strength effect of the aura. 0: no aura.")
                .translation(KEY_PREFIX + "captainAuraLevel")
                .defineInRange("auraLevel", 1, 0, 5);
        builder.pop();

        builder.comment("War horn: when a village of these cultures goes into alert, a horn gives Resistance to the",
                        "units of the village.")
                .translation(KEY_PREFIX + "warHorn")
                .push("warHorn");
        WAR_HORN_CULTURES = builder
                .comment("The ids of the cultures with a war horn.")
                .translation(KEY_PREFIX + "warHornCultures")
                .defineListAllowEmpty("cultures", List.of("valeholm"), () -> "", value -> value instanceof String);
        WAR_HORN_SECONDS = builder
                .comment("Duration in seconds of the Resistance effect of one sound of the horn.")
                .translation(KEY_PREFIX + "warHornSeconds")
                .defineInRange("seconds", 30, 1, 600);
        WAR_HORN_INTERVAL_SECONDS = builder
                .comment("While the alert continues, the horn sounds again after this time, in seconds. 0: the horn",
                        "sounds only when the village goes into alert.")
                .translation(KEY_PREFIX + "warHornIntervalSeconds")
                .defineInRange("intervalSeconds", 30, 0, 3600);
        WAR_HORN_LEVEL = builder
                .comment("Level of the Resistance effect of the horn. 0: no war horn.")
                .translation(KEY_PREFIX + "warHornLevel")
                .defineInRange("level", 1, 0, 4);
        builder.pop();

        builder.comment("Archer: the ranged unit of the garrison.")
                .translation(KEY_PREFIX + "archer")
                .push("archer");
        ARCHER_ATTACK_INTERVAL_TICKS = builder
                .comment("Time in ticks between two shots of the bow. 20 ticks are 1 second.")
                .translation(KEY_PREFIX + "archerAttackIntervalTicks")
                .defineInRange("attackIntervalTicks", 30, 5, 200);
        ARCHER_ATTACK_RADIUS = builder
                .comment("Maximum distance in blocks of a shot of the bow or the crossbow.")
                .translation(KEY_PREFIX + "archerAttackRadius")
                .defineInRange("attackRadius", 16.0, 4.0, 64.0);
        ARCHER_BOLT_SPEED = builder
                .comment("Speed of a bolt of the crossbow. An arrow of the bow has the speed 1.6.")
                .translation(KEY_PREFIX + "archerBoltSpeed")
                .defineInRange("boltSpeed", 2.0, 0.5, 5.0);
        builder.pop();

        builder.comment("Healer: heals with bandages and gives buffs, with cooldowns and a limited supply.")
                .translation(KEY_PREFIX + "healer")
                .push("healer");
        HEALER_HEAL_AMOUNT = builder
                .comment("Health that a bandage gives back (half hearts).")
                .translation(KEY_PREFIX + "healerHealAmount")
                .defineInRange("healAmount", 8.0, 0.0, 1024.0);
        HEALER_HEAL_COOLDOWN_SECONDS = builder
                .comment("Time in seconds between two bandages.")
                .translation(KEY_PREFIX + "healerHealCooldownSeconds")
                .defineInRange("healCooldownSeconds", 25, 1, 3600);
        HEALER_WOUNDED_SHARE = builder
                .comment("A unit below this share of its maximum health is wounded (0 to 1).")
                .translation(KEY_PREFIX + "healerWoundedShare")
                .defineInRange("woundedShare", 0.75, 0.0, 1.0);
        HEALER_SEARCH_RADIUS = builder
                .comment("Distance in blocks at which the healer looks for a wounded unit.")
                .translation(KEY_PREFIX + "healerSearchRadius")
                .defineInRange("searchRadius", 12.0, 1.0, 64.0);
        HEALER_BUFF_COOLDOWN_SECONDS = builder
                .comment("Time in seconds between two buffs. The healer gives a buff only during an alert.")
                .translation(KEY_PREFIX + "healerBuffCooldownSeconds")
                .defineInRange("buffCooldownSeconds", 60, 1, 3600);
        HEALER_BUFF_SECONDS = builder
                .comment("Duration in seconds of the buff (Regeneration and Resistance).")
                .translation(KEY_PREFIX + "healerBuffSeconds")
                .defineInRange("buffSeconds", 10, 1, 600);
        HEALER_SUPPLY = builder
                .comment("Number of bandages of a healer. Each bandage and each buff uses one bandage.")
                .translation(KEY_PREFIX + "healerSupply")
                .defineInRange("supply", 6, 0, 64);
        HEALER_SUPPLY_REFILL_SECONDS = builder
                .comment("Time in seconds to get back one bandage while the village is calm.")
                .translation(KEY_PREFIX + "healerSupplyRefillSeconds")
                .defineInRange("supplyRefillSeconds", 30, 1, 3600);
        HEALER_BUFF_RADIUS = builder
                .comment("The buff reaches the units of the village at this distance from the healer, in blocks.")
                .translation(KEY_PREFIX + "healerBuffRadius")
                .defineInRange("buffRadius", 6.0, 1.0, 32.0);
        HEALER_REGENERATION_LEVEL = builder
                .comment("Level of the Regeneration effect of the buff. 0: no Regeneration effect.")
                .translation(KEY_PREFIX + "healerRegenerationLevel")
                .defineInRange("regenerationLevel", 1, 0, 5);
        HEALER_RESISTANCE_LEVEL = builder
                .comment("Level of the Resistance effect of the buff. 0: no Resistance effect. At level 5, the units",
                        "get no damage.")
                .translation(KEY_PREFIX + "healerResistanceLevel")
                .defineInRange("resistanceLevel", 1, 0, 5);
        builder.pop();

        builder.comment("Faction golem: the heavy unit of the large villages. It guards a gate or the village heart.")
                .translation(KEY_PREFIX + "golem")
                .push("golem");
        GOLEM_CHASE_RADIUS = builder
                .comment("Radius in blocks of the chase area around the post of the golem (a gate) or its home. The",
                        "golem chases a target only in this area.")
                .translation(KEY_PREFIX + "golemChaseRadius")
                .defineInRange("chaseRadius", 12, 2, 64);
        GOLEM_KNOCKBACK_RESISTANCE = builder
                .comment("Knockback resistance of the golem (0 to 1). At 1, the attacks do not push the golem.")
                .translation(KEY_PREFIX + "golemKnockbackResistance")
                .defineInRange("knockbackResistance", 1.0, 0.0, 1.0);
        GOLEM_THROW_UP_SPEED = builder
                .comment("Upward speed of a target that the golem hits. The knockback resistance of the target makes",
                        "it smaller.")
                .translation(KEY_PREFIX + "golemThrowUpSpeed")
                .defineInRange("throwUpSpeed", 0.4, 0.0, 2.0);
        builder.pop();

        builder.comment("Rider: a mounted unit that patrols outside the walls and charges the threats.")
                .translation(KEY_PREFIX + "rider")
                .push("rider");
        RIDER_PATROL_RADIUS = builder
                .comment("Radius in blocks of the patrol ring of the riders around the village heart. The walls of a",
                        "village are at about 20 blocks from the heart.")
                .translation(KEY_PREFIX + "riderPatrolRadius")
                .defineInRange("patrolRadius", 30, 8, 96);
        RIDER_HORSE_HEALTH = builder
                .comment("Maximum health of the horse of a rider (half hearts).")
                .translation(KEY_PREFIX + "riderHorseHealth")
                .defineInRange("horseHealth", 30.0, 1.0, 1024.0);
        RIDER_HORSE_SPEED = builder
                .comment("Movement speed attribute of the horse of a rider (vanilla horses: 0.11 to 0.34).")
                .translation(KEY_PREFIX + "riderHorseSpeed")
                .defineInRange("horseSpeed", 0.3, 0.05, 1.0);
        RIDER_CHARGE_SPEED = builder
                .comment("Speed modifier of the horse when the rider charges a target (1 is the patrol speed).")
                .translation(KEY_PREFIX + "riderChargeSpeed")
                .defineInRange("chargeSpeed", 1.5, 0.5, 4.0);
        builder.pop();

        builder.comment("Vanilla raids against the faction villages. The vanilla raids at the other villages do not",
                        "change. The garrison of each level is in the level table (data/folkhold_world/folkhold/",
                        "levels.json).")
                .translation(KEY_PREFIX + "raid")
                .push("raid");
        RAID_HEART_RADIUS = builder
                .comment("A raid is at a faction village when a loaded village heart is this distance or less from",
                        "the center of the raid, in blocks, or when the center of the raid is in the area of the",
                        "village structure of the heart.")
                .translation(KEY_PREFIX + "raidHeartRadius")
                .defineInRange("heartRadius", 64, 16, 256);
        RAID_SPAWN_MIN_DISTANCE = builder
                .comment("Minimum distance in blocks from the heart to the spawn position of a wave.")
                .translation(KEY_PREFIX + "raidSpawnMinDistance")
                .defineInRange("spawnMinDistance", 40, 16, 80);
        RAID_SPAWN_MAX_DISTANCE = builder
                .comment("Maximum distance in blocks from the heart to the spawn position of a wave. When this value",
                        "is less than spawnMinDistance, the waves spawn at spawnMinDistance. The maximum is 80: the",
                        "search for a spawn position reads the terrain at this distance, and at a larger distance it",
                        "loads more chunks and finds fewer paths to the village.")
                .translation(KEY_PREFIX + "raidSpawnMaxDistance")
                .defineInRange("spawnMaxDistance", 56, 16, 80);
        RAID_CAMP_SIDE_DISTANCE = builder
                .comment("A raid at a faction village comes from the side of the nearest pillager camp when the center",
                        "of the camp is this distance or less from the heart, in blocks. 0 turns it off: the waves",
                        "come from a random direction.")
                .translation(KEY_PREFIX + "raidCampSideDistance")
                .defineInRange("campSideDistance", 512, 0, 4096);
        RAID_CAMP_SIDE_SPREAD = builder
                .comment("Largest angle in degrees between the direction of the camp and the direction of the spawn",
                        "position of a wave, seen from the heart. When no position on this side is good, the wave",
                        "spawns in another direction.")
                .translation(KEY_PREFIX + "raidCampSideSpread")
                .defineInRange("campSideSpread", 45, 0, 180);
        RAID_EXTRA_RAVAGERS_LEVEL_4 = builder
                .comment("Ravagers that each wave of a raid of level 4 gets more than the vanilla wave.")
                .translation(KEY_PREFIX + "raidExtraRavagersLevel4")
                .defineInRange("extraRavagersLevel4", 1, 0, 16);
        RAID_EXTRA_RAVAGERS_LEVEL_5 = builder
                .comment("Ravagers that each wave of a raid of level 5 gets more than the vanilla wave.")
                .translation(KEY_PREFIX + "raidExtraRavagersLevel5")
                .defineInRange("extraRavagersLevel5", 2, 0, 16);
        RAID_GATE_FORCE_SECONDS = builder
                .comment("Time in seconds that a raider stays in front of a closed gate before the gate opens.")
                .translation(KEY_PREFIX + "raidGateForceSeconds")
                .defineInRange("gateForceSeconds", 10, 1, 600);
        RAID_GATE_FORCE_MEMORY_SECONDS = builder
                .comment("A raider that moves away from the gate that it forces keeps its time when it comes back to",
                        "the same gate in this time, in seconds. Else it starts again from zero.")
                .translation(KEY_PREFIX + "raidGateForceMemorySeconds")
                .defineInRange("gateForceMemorySeconds", 5, 0, 600);
        RAID_GATE_BREAK_AFTER_SECONDS = builder
                .comment("A raider that forced a gate open and is still in front of the same closed gate this time",
                        "after its first hit breaks the gate, in seconds. The time starts again when the raider is",
                        "away from the gate for this time. The break follows the game rule mob_griefing: when it is",
                        "false, the raider only forces the gate.")
                .translation(KEY_PREFIX + "raidGateBreakAfterSeconds")
                .defineInRange("gateBreakAfterSeconds", 20, 1, 600);
        RAID_GATE_BREAK_SECONDS = builder
                .comment("Time in seconds that a raider needs to break the middle column of fence gates of a gate.")
                .translation(KEY_PREFIX + "raidGateBreakSeconds")
                .defineInRange("gateBreakSeconds", 10, 1, 600);
        builder.pop();

        builder.comment("Reputation of the players with the factions and the villages (-1000 to +1000).")
                .translation(KEY_PREFIX + "reputation")
                .push("reputation");
        REPUTATION_VILLAGE_WEIGHT = builder
                .comment("Share of the village reputation in the effective reputation. The faction has the rest.")
                .translation(KEY_PREFIX + "reputationVillageWeight")
                .defineInRange("villageWeight", 0.7, 0.0, 1.0);
        REPUTATION_ALLY_SPREAD = builder
                .comment("Share of a change that also applies to the allies of the faction.")
                .translation(KEY_PREFIX + "reputationAllySpread")
                .defineInRange("allySpread", 0.5, 0.0, 1.0);
        REPUTATION_ENEMY_SPREAD = builder
                .comment("Share of a change that applies, with the opposite sign, to the enemies of the faction.")
                .translation(KEY_PREFIX + "reputationEnemySpread")
                .defineInRange("enemySpread", 0.3, 0.0, 1.0);
        REPUTATION_KILL_UNIT = builder
                .comment("Change when the player kills a unit of the faction.")
                .translation(KEY_PREFIX + "reputationKillUnit")
                .defineInRange("killUnit", -150, -1000, 0);
        REPUTATION_HIT_UNIT = builder
                .comment("Change when the player hits a unit of the faction.")
                .translation(KEY_PREFIX + "reputationHitUnit")
                .defineInRange("hitUnit", -20, -1000, 0);
        REPUTATION_KILL_MONSTER = builder
                .comment("Change when the player kills a hostile monster in the radius of a village.")
                .translation(KEY_PREFIX + "reputationKillMonster")
                .defineInRange("killMonsterNearVillage", 5, 0, 1000);
        REPUTATION_OFFENSE = builder
                .comment("Change when a neutral player breaks a block or opens a container in a village.")
                .translation(KEY_PREFIX + "reputationOffense")
                .defineInRange("offense", -10, -1000, 0);
        REPUTATION_OFFENSE_WINDOW_SECONDS = builder
                .comment("Time in seconds in which a second offense makes the units attack.",
                        "After this time without an offense, the next offense gives a warning again.")
                .translation(KEY_PREFIX + "reputationOffenseWindowSeconds")
                .defineInRange("offenseWindowSeconds", 60, 5, 3600);
        REPUTATION_DESTROY_VILLAGE = builder
                .comment("Change for the player who destroys a village of the faction (the last action: the death of",
                        "the captain or the destruction of the village heart).")
                .translation(KEY_PREFIX + "reputationDestroyVillage")
                .defineInRange("destroyVillage", -400, -2000, 0);
        REPUTATION_HIT_CAT = builder
                .comment("Change when the player hits a cat of a village of the faction.")
                .translation(KEY_PREFIX + "reputationHitCat")
                .defineInRange("hitCat", -10, -1000, 0);
        REPUTATION_KILL_CAT = builder
                .comment("Change when the player kills a cat of a village of the faction.")
                .translation(KEY_PREFIX + "reputationKillCat")
                .defineInRange("killCat", -50, -1000, 0);
        REPUTATION_RAID_CARAVAN = builder
                .comment("Reputation change with the faction of a caravan when a player raids it (hurts a member or",
                        "opens a mule chest). Once in each offense window.")
                .translation(KEY_PREFIX + "reputationRaidCaravan")
                .defineInRange("raidCaravan", -150, -1000, 0);
        REPUTATION_TAKE_SHIP = builder
                .comment("Change when the player takes or breaks the moored ship of a port. The ship needs the mod",
                        "Small Ships.")
                .translation(KEY_PREFIX + "reputationTakeShip")
                .defineInRange("takeShip", -60, -1000, 0);
        builder.pop();

        builder.comment("Rewards of the players who help a faction village during a raid. A player helps when the",
                        "player kills raiders or hurts them in the raid area (96 blocks or less from the center).",
                        "After a victory of the village, each helper gets the effect Hero of the Village, with the",
                        "level of the raid. The other players get no reward.")
                .translation(KEY_PREFIX + "raidRewards")
                .push("raidRewards");
        RAID_REWARD_MIN_KILLS = builder
                .comment("Raiders that a player must kill in the raid area to help the village.")
                .translation(KEY_PREFIX + "raidRewardMinKills")
                .defineInRange("minKills", 1, 1, 1000);
        RAID_REWARD_MIN_DAMAGE = builder
                .comment("Damage (half hearts) that a player must give to the raiders in the raid area to help the",
                        "village, also with no kill. 0: the damage alone does not make a helper.")
                .translation(KEY_PREFIX + "raidRewardMinDamage")
                .defineInRange("minDamage", 40.0, 0.0, 100000.0);
        builder.pop();

        builder.comment("Effects of the end of a raid at a faction village on its settlement and on the reputation.",
                        "The village holds when the raid ends in a victory and the garrison did not die. Else the",
                        "village falls. A fall with a victory and a heart that is not broken (the players saved the",
                        "village) does not remove experience or stocks. The players who do not help get no change.")
                .translation(KEY_PREFIX + "raidEffects")
                .push("raidEffects");
        RAID_FALL_EXPERIENCE_PERCENT = builder
                .comment("Experience that a settlement loses when its village falls, in percent of the experience of",
                        "its current level. When the settlement has less experience, it goes down one level.")
                .translation(KEY_PREFIX + "raidFallExperiencePercent")
                .defineInRange("fallExperiencePercent", 50, 0, 100);
        RAID_FALL_STOCK_PERCENT = builder
                .comment("Part of each item of the stocks that a settlement loses when its village falls, in percent",
                        "(rounded down).")
                .translation(KEY_PREFIX + "raidFallStockPercent")
                .defineInRange("fallStockPercent", 25, 0, 100);
        RAID_HOLD_REPUTATION = builder
                .comment("Reputation change of each helper with the faction and the village when the village holds.")
                .translation(KEY_PREFIX + "raidHoldReputation")
                .defineInRange("holdReputation", 50, 0, 1000);
        RAID_FALL_REPUTATION = builder
                .comment("Reputation change of each helper with the faction and the village when the village falls.")
                .translation(KEY_PREFIX + "raidFallReputation")
                .defineInRange("fallReputation", 15, 0, 1000);
        RAID_FALL_COOLDOWN_TICKS = builder
                .comment("Time after a fall penalty (the loss of experience and stocks) when the same settlement does",
                        "not pay a new fall penalty, in ticks of game time (24000 = one game day, 0: no cooldown).",
                        "A sleep or /time set does not end it. The helpers still get the reputation.")
                .translation(KEY_PREFIX + "raidFallCooldownTicks")
                .defineInRange("fallCooldownTicks", 24000, 0, 2400000);
        builder.pop();

        builder.comment("Abstract simulation of the settlements.")
                .translation(KEY_PREFIX + "simulation")
                .push("simulation");
        DISCOVERY_RADIUS = builder
                .comment("Radius in blocks around each player and around the world spawn where the mod finds the",
                        "villages before the game generates their chunks.")
                .translation(KEY_PREFIX + "discoveryRadius")
                .defineInRange("discoveryRadius", 1024, 128, 8192);
        ADMIN_DISCOVERY_RADIUS = builder
                .comment("Distance in blocks in each direction around the operator for the discover action of the",
                        "admin screen. The action checks all the regions in this distance at once.")
                .translation(KEY_PREFIX + "adminDiscoveryRadius")
                .defineInRange("adminDiscoveryRadius", 3000, 128, 16384);
        DISCOVERY_CHECKS_PER_TICK = builder
                .comment("Maximum number of placement regions that the discovery checks in each server tick.")
                .translation(KEY_PREFIX + "discoveryChecksPerTick")
                .defineInRange("discoveryChecksPerTick", 2, 1, 64);
        SIMULATION_INTERVAL_TICKS = builder
                .comment("Game ticks between two abstract ticks of the simulation (2400 = 2 minutes).")
                .translation(KEY_PREFIX + "simulationIntervalTicks")
                .defineInRange("intervalTicks", 2400, 20, 72000);
        SIMULATION_CYCLE_LENGTH = builder
                .comment("Abstract ticks in one cycle. The production of the jobs runs once each cycle.",
                        "With the default interval, 10 abstract ticks are one game day.")
                .translation(KEY_PREFIX + "simulationCycleLength")
                .defineInRange("cycleLength", 10, 1, 1000);
        SIMULATION_BUDGET_MS = builder
                .comment("Maximum time in milliseconds of the simulation in one server tick. When the time is spent,",
                        "the simulation continues with the remaining settlements at the next server tick.")
                .translation(KEY_PREFIX + "simulationBudgetMs")
                .defineInRange("budgetMs", 5.0, 0.1, 50.0);
        LEVEL_BASE_PROSPERITY = builder
                .comment("Prosperity of a settlement (0 to 1) when no system of the simulation gives a prosperity.")
                .translation(KEY_PREFIX + "levelBaseProsperity")
                .defineInRange("baseProsperity", 0.5, 0.0, 1.0);
        LEVEL_MAX_GAIN_PER_CYCLE = builder
                .comment("Experience that a settlement gets in one cycle with a full prosperity.",
                        "The levels and the experience for each level are in the data file folkhold/levels.json.")
                .translation(KEY_PREFIX + "levelMaxGainPerCycle")
                .defineInRange("maxExperiencePerCycle", 10, 0, 1000);
        LEVEL_CAPTAIN_DEATH_LOSS = builder
                .comment("Experience that a settlement loses when its captain dies.")
                .translation(KEY_PREFIX + "levelCaptainDeathLoss")
                .defineInRange("captainDeathLoss", 30, 0, 10000);
        builder.pop();

        builder.comment("Economy of the settlements. The jobs are in the data files folkhold/jobs/*.json and the item",
                        "values in folkhold/items.json.")
                .translation(KEY_PREFIX + "economy")
                .push("economy");
        ECONOMY_WORKERS_PER_JOB = builder
                .comment("Inhabitants for one active job in the economy: each cycle runs at most population /",
                        "workersPerJob job slots. In a village with job posts, the household of a post shows the job,",
                        "and this value does not change the households.")
                .translation(KEY_PREFIX + "economyWorkersPerJob")
                .defineInRange("workersPerJob", 2, 1, 20);
        ECONOMY_DECAY_RATE = builder
                .comment("Share of each stock that rots or wears in one cycle.")
                .translation(KEY_PREFIX + "economyDecayRate")
                .defineInRange("decayRate", 0.02, 0.0, 1.0);
        ECONOMY_ELASTICITY = builder
                .comment("Elasticity of the prices. 0: the price does not change with the stock.")
                .translation(KEY_PREFIX + "economyElasticity")
                .defineInRange("elasticity", 0.5, 0.0, 3.0);
        ECONOMY_START_TREASURY = builder
                .comment("Emeralds in the treasury of a faction at the start.")
                .translation(KEY_PREFIX + "economyStartTreasury")
                .defineInRange("startTreasury", 1000, 0, 1_000_000);
        ECONOMY_TREASURY_MINIMUM = builder
                .comment("A faction with fewer emeralds in its treasury gives less prosperity to its settlements.")
                .translation(KEY_PREFIX + "economyTreasuryMinimum")
                .defineInRange("treasuryMinimum", 100, 0, 1_000_000);
        ECONOMY_SKILL_CYCLE_EXPERIENCE = builder
                .comment("Experience that each active job post gets in its job at each cycle. 0: a post gets",
                        "experience only from the trades.",
                        "The skill levels: Novice 0, Apprentice 10, Journeyman 70, Expert 150, Master 250.")
                .translation(KEY_PREFIX + "economySkillCycleExperience")
                .defineInRange("skillCycleExperience", 0, 0, 1000);
        ECONOMY_SKILL_NEED_TRADE_EXPERIENCE = builder
                .comment("Experience that a job post gets for each trade of a player with a worker of the post.")
                .translation(KEY_PREFIX + "economySkillNeedTradeExperience")
                .defineInRange("skillNeedTradeExperience", 1, 0, 1000);
        ECONOMY_SKILL_JOB_TRADE_EXPERIENCE = builder
                .comment("Experience that a job post gets for each use of a job trade of the trade list of its job.")
                .translation(KEY_PREFIX + "economySkillJobTradeExperience")
                .defineInRange("skillJobTradeExperience", 2, 0, 1000);
        ECONOMY_SKILL_FRIEND_STEP = builder
                .comment("For a post Novice or Apprentice: the factor of the experience of a trade of a Friend is",
                        "1 + this value x (wealth tier - 1). The wealth tier is 1 for a hamlet to 5 for a capital.")
                .translation(KEY_PREFIX + "economySkillFriendStep")
                .defineInRange("skillFriendStep", 0.25, 0.0, 10.0);
        ECONOMY_SKILL_ALLY_STEP = builder
                .comment("For a post Novice or Apprentice: the factor of the experience of a trade of an Ally is",
                        "1 + this value x (wealth tier - 1). The wealth tier is 1 for a hamlet to 5 for a capital.")
                .translation(KEY_PREFIX + "economySkillAllyStep")
                .defineInRange("skillAllyStep", 0.5, 0.0, 10.0);
        ECONOMY_JOB_TRADES_ENABLED = builder
                .comment("Turns on the job trades: each worker also shows the trades of the trade list of its job.",
                        "With false, the workers show only the trades of the stock and of the needs of the village.")
                .translation(KEY_PREFIX + "economyJobTradesEnabled")
                .define("jobTradesEnabled", true);
        ECONOMY_JOB_TRADE_ENCHANT_NEUTRAL = enchantChances(builder, "Neutral", 0);
        ECONOMY_JOB_TRADE_ENCHANT_FRIEND = enchantChances(builder, "Friend", 1);
        ECONOMY_JOB_TRADE_ENCHANT_ALLY = enchantChances(builder, "Ally", 2);
        ECONOMY_JOB_TRADE_SELL_MARKUP = builder
                .comment("Factor of the local price when a worker sells with a job trade of the trade list of its job.")
                .translation(KEY_PREFIX + "economyJobTradeSellMarkup")
                .defineInRange("jobTradeSellMarkup", 1.30, 0.1, 10.0);
        ECONOMY_JOB_TRADE_BUY_MARKDOWN = builder
                .comment("Factor of the local price when a worker buys with a job trade of the trade list of its job.")
                .translation(KEY_PREFIX + "economyJobTradeBuyMarkdown")
                .defineInRange("jobTradeBuyMarkdown", 0.70, 0.01, 10.0);
        ECONOMY_JOB_TRADE_WORK_FACTOR = builder
                .comment("Factor of the sum of the local prices of the materials of a job trade that a worker makes",
                        "to order.")
                .translation(KEY_PREFIX + "economyJobTradeWorkFactor")
                .defineInRange("jobTradeWorkFactor", 1.25, 0.1, 10.0);
        builder.pop();

        builder.comment("Mobile groups: caravans and traveling merchants.")
                .translation(KEY_PREFIX + "groups")
                .push("groups");
        GROUP_BLOCKS_PER_TICK = builder
                .comment("Distance in blocks that a mobile group with no entities moves on each abstract tick.")
                .translation(KEY_PREFIX + "groupBlocksPerTick")
                .defineInRange("blocksPerTick", 200, 1, 10000);
        GROUP_MAX_GROUPS = builder
                .comment("Maximum number of mobile groups in the world. When the world has this number of groups,",
                        "the simulation makes no new group.")
                .translation(KEY_PREFIX + "groupMaxGroups")
                .defineInRange("maxGroups", 32, 0, 1024);
        GROUP_MATERIALIZE_DISTANCE = builder
                .comment("Horizontal distance in blocks from a player where a mobile group gets its entities.")
                .translation(KEY_PREFIX + "groupMaterializeDistance")
                .defineInRange("materializeDistance", 112, 32, 512);
        GROUP_DEMATERIALIZE_MARGIN = builder
                .comment("A mobile group loses its entities when no player is nearer than the materialization",
                        "distance plus this margin, in blocks.")
                .translation(KEY_PREFIX + "groupDematerializeMargin")
                .defineInRange("dematerializeMargin", 32, 8, 256);
        ROUTE_STEP = builder
                .comment("Size in blocks of a grid cell for the calculation of the routes between the villages.")
                .translation(KEY_PREFIX + "routeStep")
                .defineInRange("routeStep", 32, 4, 64);
        ROUTE_MAX_LENGTH = builder
                .comment("Maximum length of a route in blocks. Two villages with no shorter route do not trade.")
                .translation(KEY_PREFIX + "routeMaxLength")
                .defineInRange("routeMaxLength", 3000, 100, 20000);
        ROUTE_MAX_NODES = builder
                .comment("Maximum number of grid cells that the calculation of one route examines. Each cell reads a",
                        "column of the terrain noise on the route worker thread.")
                .translation(KEY_PREFIX + "routeMaxNodes")
                .defineInRange("routeMaxNodes", 1500, 100, 100000);
        ROUTE_BOATS = builder
                .comment("True if the caravans cross deep water in boats. Else a route does not go into deep water.")
                .translation(KEY_PREFIX + "routeBoats")
                .define("routeBoats", true);
        ROUTE_DETAIL_STEP = builder
                .comment("Size in blocks of a grid cell for the detailed route of a group. The group calculates its",
                        "detailed route near the coarse route while it waits at its village.")
                .translation(KEY_PREFIX + "routeDetailStep")
                .defineInRange("routeDetailStep", 4, 2, 16);
        ROUTE_MAX_RISE = builder
                .comment("Maximum height change between two cells of a detailed route, in blocks. A higher step is a",
                        "cliff, and the route goes around it.")
                .translation(KEY_PREFIX + "routeMaxRise")
                .defineInRange("routeMaxRise", 3, 1, 32);
        ROUTE_CORRIDOR = builder
                .comment("Maximum distance in blocks from a detailed route to the coarse route. If no detailed route",
                        "is in this corridor, the calculation tries again with a corridor two times wider.")
                .translation(KEY_PREFIX + "routeCorridor")
                .defineInRange("routeCorridor", 48, 8, 512);
        ROUTE_DETAIL_MAX_NODES = builder
                .comment("Maximum number of grid cells that the calculation of one detailed route examines, for each",
                        "corridor.")
                .translation(KEY_PREFIX + "routeDetailMaxNodes")
                .defineInRange("routeDetailMaxNodes", 60000, 1000, 2000000);
        TRADE_CARAVANS_PER_TICK = builder
                .comment("Maximum number of new caravans of the trade between villages on each abstract tick.")
                .translation(KEY_PREFIX + "tradeCaravansPerTick")
                .defineInRange("tradeCaravansPerTick", 2, 0, 64);
        TRADE_CARAVAN_CAPACITY = builder
                .comment("Maximum number of items in one caravan.")
                .translation(KEY_PREFIX + "tradeCaravanCapacity")
                .defineInRange("tradeCaravanCapacity", 256, 1, 2880);
        TRADE_ROUTES_PER_TICK = builder
                .comment("Maximum number of routes that the trade has on the way to the route worker thread.")
                .translation(KEY_PREFIX + "tradeRoutesPerTick")
                .defineInRange("tradeRoutesPerTick", 2, 0, 64);
        TRADE_RELATION_GAIN = builder
                .comment("Relation gain between two factions when a caravan of one arrives at a village of the other.")
                .translation(KEY_PREFIX + "tradeRelationGain")
                .defineInRange("tradeRelationGain", 1, 0, 100);
        TRAVELING_MERCHANTS = builder
                .comment("Number of traveling merchants of the neutral faction in the world.")
                .translation(KEY_PREFIX + "travelingMerchants")
                .defineInRange("travelingMerchants", 2, 0, 16);
        TRAVELING_STAY_TICKS = builder
                .comment("Abstract ticks that a traveling merchant stays near a village (5 = 10 minutes).")
                .translation(KEY_PREFIX + "travelingStayTicks")
                .defineInRange("travelingStayTicks", 5, 1, 1000);
        builder.pop();

        builder.comment("Quests of the faction villages.")
                .translation(KEY_PREFIX + "quests")
                .push("quests");
        QUEST_OFFER_MINUTES = builder
                .comment("Minutes from the offer of a quest to the end of the offer (20 minutes = 1 game day).")
                .translation(KEY_PREFIX + "questOfferMinutes")
                .defineInRange("offerMinutes", 40, 1, 10000);
        QUEST_DELIVERY_MINUTES = builder
                .comment("Minutes from the acceptance of a delivery quest to its deadline.")
                .translation(KEY_PREFIX + "questDeliveryMinutes")
                .defineInRange("deliveryMinutes", 60, 1, 10000);
        QUEST_DELIVERY_BONUS = builder
                .comment("Factor of the local price of the items for the emerald reward of a delivery quest.")
                .translation(KEY_PREFIX + "questDeliveryBonus")
                .defineInRange("deliveryBonus", 1.5, 0.1, 10.0);
        QUEST_DELIVERY_REPUTATION = builder
                .comment("Reputation reward of a delivery quest.")
                .translation(KEY_PREFIX + "questDeliveryReputation")
                .defineInRange("deliveryReputation", 20, 0, 1000);
        QUEST_DELIVERY_MAX_COUNT = builder
                .comment("Maximum quantity of items of a delivery quest.")
                .translation(KEY_PREFIX + "questDeliveryMaxCount")
                .defineInRange("deliveryMaxCount", 32, 1, 640);
        QUEST_FRIEND_REWARD = builder
                .comment("A quest with this reward in emeralds or more is only for the tiers friend and ally.")
                .translation(KEY_PREFIX + "questFriendReward")
                .defineInRange("friendReward", 20, 1, 100000);
        QUEST_MAX_ACTIVE = builder
                .comment("Maximum number of active quests of a player.")
                .translation(KEY_PREFIX + "questMaxActive")
                .defineInRange("maxActive", 3, 1, 20);
        QUEST_FAILURE_REPUTATION = builder
                .comment("Reputation that a player loses with the faction of the village when an accepted quest fails:",
                        "abandoned, expired, or failed. A quest definition can give an other value.")
                .translation(KEY_PREFIX + "questFailureReputation")
                .defineInRange("failureReputation", 10, 0, 1000);
        QUEST_START_ITEMS_PENALTY = builder
                .comment("Extra reputation that a player loses at the failure of a quest with start items, for each",
                        "emerald of the base value of the start items. A quest definition can give an other value.")
                .translation(KEY_PREFIX + "questStartItemsPenalty")
                .defineInRange("startItemsPenalty", 2.0, 0.0, 100.0);
        QUEST_MAX_START_ITEM_QUESTS = builder
                .comment("Maximum number of active quests with start items of a player.")
                .translation(KEY_PREFIX + "questMaxStartItemQuests")
                .defineInRange("maxStartItemQuests", 1, 0, 20);
        QUEST_MAX_NEED_SHARE = builder
                .comment("Maximum share of the offers of a village for one type of quest (rounded, 1 offer at least).",
                        "Thus a village with several offers has several types of quests.")
                .translation(KEY_PREFIX + "questMaxNeedShare")
                .defineInRange("maxNeedShare", 0.6, 0.0, 1.0);
        QUEST_HUNT_RADIUS = builder
                .comment("Distance in blocks from the middle of the village where the monsters of a hunt count.")
                .translation(KEY_PREFIX + "questHuntRadius")
                .defineInRange("huntRadius", 96, 16, 512);
        QUEST_ESCORT_OFFERS = builder
                .comment("Each new trade caravan offers an escort quest and waits at its village.")
                .translation(KEY_PREFIX + "questEscortOffers")
                .define("escortOffers", true);
        QUEST_ESCORT_WAIT_TICKS = builder
                .comment("Abstract ticks that a caravan waits for an escort before it leaves (3 = 6 minutes).")
                .translation(KEY_PREFIX + "questEscortWaitTicks")
                .defineInRange("escortWaitTicks", 3, 1, 100);
        QUEST_ESCORT_DISTANCE = builder
                .comment("Horizontal distance in blocks from the player to the escorted caravan. Farther, the",
                        "caravan stops.")
                .translation(KEY_PREFIX + "questEscortDistance")
                .defineInRange("escortDistance", 48, 8, 256);
        QUEST_ESCORT_AWAY_SECONDS = builder
                .comment("Seconds that the player can stay farther than the escort distance. After that, the quest",
                        "fails and the caravan continues with no escort.")
                .translation(KEY_PREFIX + "questEscortAwaySeconds")
                .defineInRange("escortAwaySeconds", 120, 10, 3600);
        QUEST_ESCORT_AMBUSH_DISTANCE = builder
                .comment("The merchant of an escort waits while the raiders of an ambush or of a patrol live. It",
                        "continues when no raider is at this distance in blocks or less for escortAmbushSeconds.")
                .translation(KEY_PREFIX + "questEscortAmbushDistance")
                .defineInRange("escortAmbushDistance", 48, 8, 256);
        QUEST_ESCORT_AMBUSH_SECONDS = builder
                .comment("Seconds with no raider near the merchant (see escortAmbushDistance) before the merchant",
                        "continues its travel.")
                .translation(KEY_PREFIX + "questEscortAmbushSeconds")
                .defineInRange("escortAmbushSeconds", 30, 1, 600);
        QUEST_ESCORT_MINUTES = builder
                .comment("Minimum minutes from the acceptance of an escort quest to its deadline.")
                .translation(KEY_PREFIX + "questEscortMinutes")
                .defineInRange("escortMinutes", 40, 1, 10000);
        QUEST_ESCORT_BLOCKS_PER_MINUTE = builder
                .comment("Speed of a caravan for the time of an escort, in blocks per minute. The time of an escort is",
                        "the length of the route at this speed, plus 10 minutes, and at least escortMinutes. A",
                        "caravan with entities walks faster: the difference is the margin of the player.")
                .translation(KEY_PREFIX + "questEscortBlocksPerMinute")
                .defineInRange("escortBlocksPerMinute", 60, 5, 10000);
        QUEST_ESCORT_REWARD_SHARE = builder
                .comment("Share of the value of the cargo that the player gets for an escort, in emeralds.")
                .translation(KEY_PREFIX + "questEscortRewardShare")
                .defineInRange("escortRewardShare", 0.5, 0.0, 10.0);
        QUEST_ESCORT_REPUTATION = builder
                .comment("Reputation reward of an escort quest.")
                .translation(KEY_PREFIX + "questEscortReputation")
                .defineInRange("escortReputation", 30, 0, 1000);
        builder.pop();

        builder.comment("Trades of the workers of the faction villages.")
                .translation(KEY_PREFIX + "merchant")
                .push("merchant");
        MERCHANT_FRIEND_FACTOR = builder
                .comment("Factor of the sell prices for a player in the tier friend.")
                .translation(KEY_PREFIX + "merchantFriendFactor")
                .defineInRange("friendFactor", 0.9, 0.1, 1.0);
        MERCHANT_ALLY_FACTOR = builder
                .comment("Factor of the sell prices for a player in the tier ally.")
                .translation(KEY_PREFIX + "merchantAllyFactor")
                .defineInRange("allyFactor", 0.8, 0.1, 1.0);
        FERRY_PRICE = builder
                .comment("Price of a crossing with the ferry of a village, in emeralds. A friend pays 3/4 of it and an",
                        "ally pays 1/2 of it. 0: the ferry is free.")
                .translation(KEY_PREFIX + "ferryPrice")
                .defineInRange("ferryPrice", 4, 0, 64);
        builder.pop();

        builder.comment("Daily schedule of the workers of the faction villages, and the market day. The times are",
                        "times of the day in ticks: 0 is the sunrise, 6000 is noon, 18000 is midnight. The bounds",
                        "must be in this order: workStart <= marketStart < marketEnd <= homeStart <= sleepStart. If",
                        "they are not, the villages use the default values.")
                .translation(KEY_PREFIX + "schedule")
                .push("schedule");
        SCHEDULE_WORK_START = builder
                .comment("The workers go to the building of their job at this time.")
                .translation(KEY_PREFIX + "scheduleWorkStart")
                .defineInRange("workStart", DaySchedule.DEFAULT.workStart(), 0, DaySchedule.DAY_TICKS - 1);
        SCHEDULE_MARKET_START = builder
                .comment("The workers go to the market at this time. The players can trade with them until",
                        "marketEnd.")
                .translation(KEY_PREFIX + "scheduleMarketStart")
                .defineInRange("marketStart", DaySchedule.DEFAULT.marketStart(), 0, DaySchedule.DAY_TICKS - 1);
        SCHEDULE_MARKET_END = builder
                .comment("The market closes at this time, and the workers go back to the building of their job.")
                .translation(KEY_PREFIX + "scheduleMarketEnd")
                .defineInRange("marketEnd", DaySchedule.DEFAULT.marketEnd(), 0, DaySchedule.DAY_TICKS - 1);
        SCHEDULE_HOME_START = builder
                .comment("The workers stop the work and go home at this time.")
                .translation(KEY_PREFIX + "scheduleHomeStart")
                .defineInRange("homeStart", DaySchedule.DEFAULT.homeStart(), 0, DaySchedule.DAY_TICKS - 1);
        SCHEDULE_SLEEP_START = builder
                .comment("The workers go to bed at this time. They sleep until the sunrise.")
                .translation(KEY_PREFIX + "scheduleSleepStart")
                .defineInRange("sleepStart", DaySchedule.DEFAULT.sleepStart(), 0, DaySchedule.DAY_TICKS - 1);
        SCHEDULE_MARKET_DAY_PERIOD = builder
                .comment("Number of days from one market day to the next. 1: each day is a market day.")
                .translation(KEY_PREFIX + "scheduleMarketDayPeriod")
                .defineInRange("marketDayPeriod", DaySchedule.DEFAULT.marketDayPeriod(), 1, 365);
        SCHEDULE_MARKET_DAY_OFFERS = builder
                .comment("Number of offers that each worker adds on a market day.")
                .translation(KEY_PREFIX + "scheduleMarketDayOffers")
                .defineInRange("marketDayOffers", DaySchedule.DEFAULT.marketDayOffers(), 0, 64);
        SCHEDULE_VILLAGE_MARKET_DAYS = builder
                .comment("True: each village has its market day on a different day of the period, from the position",
                        "of the village. False: all the villages have the market day on the same day.")
                .translation(KEY_PREFIX + "scheduleVillageMarketDays")
                .define("marketDayForEachVillage", true);
        SCHEDULE_WORKER_SPREAD_TICKS = builder
                .comment("Each worker changes its phase from 0 to this number of ticks after the time of the phase,",
                        "so that the workers of a village do not all start to walk in the same tick.")
                .translation(KEY_PREFIX + "scheduleWorkerSpreadTicks")
                .defineInRange("workerSpreadTicks", DaySchedule.DEFAULT.workerSpreadTicks(), 0, 2000);
        SCHEDULE_NEAR_HOME = builder
                .comment("An idle villager of a faction village stays near its home. An inhabitant with no job has no",
                        "meeting at the bell: it stays near its home by day and sleeps at night. The workers keep",
                        "their market. False: the vanilla meeting at the bell and the vanilla walks.")
                .translation(KEY_PREFIX + "scheduleNearHome")
                .define("villagersNearHome", true);
        builder.pop();

        builder.comment("Bank of the faction villages.")
                .translation(KEY_PREFIX + "bank")
                .push("bank");
        BANK_PILLAGE_VALUE = builder
                .comment("After a pillage of a bank, the village value and the faction value of the player go to this",
                        "value. A lower value does not change. -800 is the tier sworn enemy.")
                .translation(KEY_PREFIX + "bankPillageValue")
                .defineInRange("pillageValue", -800, -1000, 1000);
        BANK_PILLAGE_LOSS = builder
                .comment("Experience that a settlement loses at the first pillage of its bank by a player.")
                .translation(KEY_PREFIX + "bankPillageLoss")
                .defineInRange("pillageLoss", 50, 0, 10000);
        BANK_TREASURY_SHARE = builder
                .comment("Share of the faction treasury in the banks. Each active village of the faction has an",
                        "equal part of this share.")
                .translation(KEY_PREFIX + "bankTreasuryShare")
                .defineInRange("treasuryShare", 0.4, 0.0, 1.0);
        builder.pop();

        builder.comment("Construction plans of the buildings.")
                .translation(KEY_PREFIX + "construction")
                .push("construction");
        CONSTRUCTION_REACH_HORIZONTAL = builder
                .comment("Distance in blocks from the feet of a builder to a block that it places or removes, on the",
                        "X axis and on the Z axis.")
                .translation(KEY_PREFIX + "constructionReachHorizontal")
                .defineInRange("reachHorizontal", Reach.DEFAULT.horizontal(), 1, 4);
        CONSTRUCTION_REACH_BELOW = builder
                .comment("Number of layers below the feet of a builder where it places or removes blocks. 1 is the",
                        "layer of its floor.")
                .translation(KEY_PREFIX + "constructionReachBelow")
                .defineInRange("reachBelow", Reach.DEFAULT.below(), 0, 2);
        CONSTRUCTION_REACH_ABOVE = builder
                .comment("Number of layers above the feet of a builder where it places or removes blocks. 1 is the",
                        "layer of its head, 2 is one block above its head. With no position to stand near a block, the",
                        "plan adds scaffolding.")
                .translation(KEY_PREFIX + "constructionReachAbove")
                .defineInRange("reachAbove", Reach.DEFAULT.above(), 1, 3);
        CONSTRUCTION_BUILDER_TICKS = builder
                .comment("Time in ticks that a builder of a village works on one step of a construction site: one",
                        "block. 20 ticks are 1 second. The steps of the scaffolding take half this time.")
                .translation(KEY_PREFIX + "constructionBuilderTicks")
                .defineInRange("builderTicksPerStep", 20, 1, 1200);
        CONSTRUCTION_FREE_MATERIALS = builder
                .comment("True: the builders of the villages use no materials. False: the builders take the",
                        "materials of each block from the stock of the village.")
                .translation(KEY_PREFIX + "constructionFreeMaterials")
                .define("freeMaterials", false);
        CONSTRUCTION_VALUABLE_PRICE = builder
                .comment("A block with a material price at this value or more, in emeralds, is valuable. The",
                        "builders do not make it from the stock: the village asks the players for it with a quest.")
                .translation(KEY_PREFIX + "constructionValuablePrice")
                .defineInRange("valuableBlockPrice", 1.0, 0.01, 10000.0);
        CONSTRUCTION_RARE_PRICE = builder
                .comment("Price in emeralds of a rare block, for the reward of its quest. No recipe makes a rare",
                        "block from the items of the economy, for example calcite.")
                .translation(KEY_PREFIX + "constructionRarePrice")
                .defineInRange("rareBlockPrice", 0.1, 0.0, 1000.0);
        CONSTRUCTION_MATERIAL_QUEST_MINUTES = builder
                .comment("A site of the builders that waits for a common material for this time, in minutes, asks",
                        "the players for it with a quest. 0: no quest for the common materials.")
                .translation(KEY_PREFIX + "constructionMaterialQuestMinutes")
                .defineInRange("materialQuestMinutes", 5, 0, 1440);
        CONSTRUCTION_REPAIRS = builder
                .comment("True: the builders of a village repair the damaged blocks of the village: the walls, the",
                        "gates, the buildings and the paths of its structure pieces.")
                .translation(KEY_PREFIX + "constructionRepairs")
                .define("repairs", true);
        CONSTRUCTION_FREE_REPAIRS = builder
                .comment("True: the repairs of the builders use no materials. False: the repairs take the materials",
                        "from the stock of the village, as the construction sites.")
                .translation(KEY_PREFIX + "constructionFreeRepairs")
                .define("freeRepairs", false);
        CONSTRUCTION_FREE_REPLANT = builder
                .comment("True: a repair that replants a crop takes the seeds from the stock of the village, and with",
                        "no seeds in the stock, it replants the crop for free. False: the repair waits for the seeds.")
                .translation(KEY_PREFIX + "constructionFreeReplant")
                .define("freeReplant", true);
        CONSTRUCTION_REPAIR_CHECK_SECONDS = builder
                .comment("A loaded village with builders looks for its damaged blocks every this number of seconds.")
                .translation(KEY_PREFIX + "constructionRepairCheckSeconds")
                .defineInRange("repairCheckSeconds", 60, 5, 3600);
        CONSTRUCTION_CATCH_UP_STEPS = builder
                .comment("When the chunks of a site load, the site applies the work of the builders while its chunks",
                        "were not loaded: this number of steps at most for each tick.")
                .translation(KEY_PREFIX + "constructionCatchUpSteps")
                .defineInRange("catchUpStepsPerTick", 32, 1, 4096);
        CONSTRUCTION_GROWTH = builder
                .comment("True: the builders of a village build a new home on a free plot of its streets when the",
                        "village needs a home: a job slot of its level has no job post, or a resource of the village",
                        "has a surplus. The population of the level is a maximum, not a target.",
                        "They also build the buildings of the level and the first market on the free plots.",
                        "The village looks for a free plot after the check of the repairs.",
                        "False (default): the villages take no new plot for a new home, a building of the level or a",
                        "first market. The first post of a village with no post that trades, and a broken market on",
                        "its plot, still come back.")
                .translation(KEY_PREFIX + "constructionGrowth")
                .define("growth", false);
        CONSTRUCTION_GROWTH_SURPLUS_DAYS = builder
                .comment("A village with a surplus of a resource for this number of days needs a new home.")
                .translation(KEY_PREFIX + "constructionGrowthSurplusDays")
                .defineInRange("growthSurplusDays", 3, 1, 365);
        CONSTRUCTION_GROWTH_HOME_DELAY_DAYS = builder
                .comment("After the start of a new home, a village waits this number of days before a new home for",
                        "a surplus. A job slot with no job post does not wait.")
                .translation(KEY_PREFIX + "constructionGrowthHomeDelayDays")
                .defineInRange("growthHomeDelayDays", 2, 0, 365);
        CONSTRUCTION_REBUILD = builder
                .comment("True: in a world of an earlier plan version, the builders of a village replace the homes",
                        "and the house-workshops of the first set with buildings of the catalogue, one at a time,",
                        "on the same plot. A building with a block, an item or an animal of a player stays.",
                        "Make a copy of the world first: a replaced building does not come back.",
                        "False (default): the buildings stay.")
                .translation(KEY_PREFIX + "constructionRebuild")
                .define("rebuild", false);
        CONSTRUCTION_REBUILD_DELAY_DAYS = builder
                .comment("After the start of a rebuild, a village waits this number of days before the next one.")
                .translation(KEY_PREFIX + "constructionRebuildDelayDays")
                .defineInRange("rebuildDelayDays", 3, 0, 365);
        CONSTRUCTION_LAND = builder
                .comment("True: the builders of a village build the fields and the mills of its level outside its",
                        "palisade, in the territory of the village. The village looks for a site after the check of",
                        "the repairs and the growth on the plots.")
                .translation(KEY_PREFIX + "constructionLand")
                .define("land", true);
        builder.pop();

        builder.comment("Base values of each unit type.")
                .translation(KEY_PREFIX + "unit")
                .push("unit");
        GUARD = new UnitStats(builder, "guard", new UnitStats.Defaults(30.0, 3.0, 4.0, 0.3, 24.0));
        // For the archer, attackDamage is the base damage of its arrows.
        ARCHER = new UnitStats(builder, "archer", new UnitStats.Defaults(20.0, 2.0, 2.0, 0.3, 32.0));
        CAPTAIN = new UnitStats(builder, "captain", new UnitStats.Defaults(40.0, 4.0, 6.0, 0.3, 28.0));
        HEALER = new UnitStats(builder, "healer", new UnitStats.Defaults(20.0, 1.0, 0.0, 0.32, 24.0));
        // For the golem, an attack does between half and one and a half of attackDamage.
        GOLEM = new UnitStats(builder, "golem", new UnitStats.Defaults(120.0, 14.0, 6.0, 0.22, 24.0));
        // For the rider, movementSpeed is the speed on foot. The horse has its own speed.
        RIDER = new UnitStats(builder, "rider", new UnitStats.Defaults(30.0, 3.0, 2.0, 0.3, 32.0));
        builder.pop();

        builder.comment("The pillager faction: the territories around the pillager camps (the structures of the tag",
                        "#folkhold_world:pillager_sites), the patrols and the reputation.")
                .translation(KEY_PREFIX + "pillagers")
                .push("pillagers");
        PILLAGER_TERRITORY_RADIUS = builder
                .comment("Radius of the territory of a pillager camp, in chunks. The claims of the settlements",
                        "always win. A new value applies to the camps that the mod finds after the change.")
                .translation(KEY_PREFIX + "pillagerTerritoryRadius")
                .defineInRange("territoryRadius", 6, 1, 32);
        PILLAGER_PATROL_DELAY_SECONDS = builder
                .comment("Time in seconds that a player stays in a pillager territory before a patrol leaves the",
                        "camp for this player.")
                .translation(KEY_PREFIX + "pillagerPatrolDelaySeconds")
                .defineInRange("patrolDelaySeconds", 30, 1, 3600);
        PILLAGER_PATROL_COOLDOWN_SECONDS = builder
                .comment("Time in seconds between two patrols for the same player.")
                .translation(KEY_PREFIX + "pillagerPatrolCooldownSeconds")
                .defineInRange("patrolCooldownSeconds", 300, 0, 86400);
        PILLAGER_PATROL_SIZE = builder
                .comment("Pillagers in a patrol for a hostile player. 0 turns off the patrols.")
                .translation(KEY_PREFIX + "pillagerPatrolSize")
                .defineInRange("patrolSize", 3, 0, 16);
        PILLAGER_PATROLS_PER_CAMP = builder
                .comment("Abstract patrols of each pillager camp. A patrol walks a loop around its camp, in the",
                        "territory, also with no player near. 0 removes the patrols of the camps.")
                .translation(KEY_PREFIX + "pillagerPatrolsPerCamp")
                .defineInRange("patrolsPerCamp", 2, 0, 4);
        PILLAGER_PATROL_RESPAWN_MINUTES = builder
                .comment("Minutes of game time before a camp sends again a patrol with no living member, with new",
                        "members.")
                .translation(KEY_PREFIX + "pillagerPatrolRespawnMinutes")
                .defineInRange("patrolRespawnMinutes", 20, 0, 1440);
        PILLAGER_SWORN_ENEMY_EXTRA = builder
                .comment("Pillagers that a patrol gets more for a sworn enemy of the pillagers.")
                .translation(KEY_PREFIX + "pillagerSwornEnemyExtra")
                .defineInRange("swornEnemyExtra", 2, 0, 16);
        PILLAGER_SPAWN_DISTANCE = builder
                .comment("Distance in blocks from the player to the spawn position of a patrol, in the direction of",
                        "the camp. A player nearer to the camp gets the patrol at the camp.")
                .translation(KEY_PREFIX + "pillagerSpawnDistance")
                .defineInRange("spawnDistance", 32, 8, 64);
        PILLAGER_KILL_REPUTATION = builder
                .comment("Change of the reputation with the pillagers when a player kills an illager in a pillager",
                        "territory. The reputation with the pillagers never goes up.")
                .translation(KEY_PREFIX + "pillagerKillReputation")
                .defineInRange("killReputation", -10, -1000, 0);
        PILLAGER_CARAVAN_ENCOUNTERS = builder
                .comment("The patrols of a camp attack the caravans that cross its territory. A caravan with no",
                        "entities has an abstract fight. A caravan with entities gets a real attack.")
                .translation(KEY_PREFIX + "pillagerCaravanEncounters")
                .define("caravanEncounters", true);
        PILLAGER_ENCOUNTER_DAMAGE = builder
                .comment("Attack damage of one pillager in an abstract fight with a caravan. The strength of a",
                        "fighter is its health multiplied by its damage. The guards use unit.guard.attackDamage.")
                .translation(KEY_PREFIX + "pillagerEncounterDamage")
                .defineInRange("encounterDamage", 2.5, 0.0, 100.0);
        PILLAGER_ENCOUNTER_CARGO_LOSS = builder
                .comment("Share of the cargo and of the payment that a caravan loses when a patrol beats its guards",
                        "in an abstract fight.")
                .translation(KEY_PREFIX + "pillagerEncounterCargoLoss")
                .defineInRange("encounterCargoLoss", 0.5, 0.0, 1.0);
        PILLAGER_ENCOUNTER_COOLDOWN_MINUTES = builder
                .comment("Minutes of game time before a caravan can meet a patrol of the same camp again.")
                .translation(KEY_PREFIX + "pillagerEncounterCooldownMinutes")
                .defineInRange("encounterCooldownMinutes", 10, 0, 1440);
        builder.pop();

        SPEC = builder.build();
    }

    /** The reach zone of a builder, from the values of the section {@code construction}. */
    public static Reach constructionReach() {
        return new Reach(CONSTRUCTION_REACH_HORIZONTAL.get(), CONSTRUCTION_REACH_BELOW.get(),
                CONSTRUCTION_REACH_ABOVE.get());
    }

    private WorldConfig() {
    }

    /**
     * The chances of an enchanted item of a job trade for a reputation tier: 5 values from 0 to 1, from Novice to
     * Master (see {@link JobTradeRules#ENCHANT_CHANCES}).
     */
    private static ModConfigSpec.ConfigValue<List<? extends Double>> enchantChances(ModConfigSpec.Builder builder,
            String tier, int row) {
        return builder
                .comment("Chances (0 to 1) of an enchanted item in a job trade with \"enchant\" for a player " + tier
                        + ",", "for a worker Novice, Apprentice, Journeyman, Expert and Master. Use 5 decimal values.")
                .translation(KEY_PREFIX + "economyJobTradeEnchant" + tier)
                .defineList("jobTradeEnchant" + tier, JobTradeRules.ENCHANT_CHANCES.get(row), () -> 0.0,
                        value -> value instanceof Double chance && chance >= 0.0 && chance <= 1.0);
    }
}
