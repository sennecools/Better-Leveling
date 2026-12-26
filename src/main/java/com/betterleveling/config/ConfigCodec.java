package com.betterleveling.config;

import com.betterleveling.core.config.BetterLevelingConfig;
import com.betterleveling.progression.ConfiguredProgressionRules;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** JSON form of the {@link BetterLevelingConfig} record tree; CONTRACTS.md section 4. */
public final class ConfigCodec {

    private static final Logger LOG = LoggerFactory.getLogger(ConfigCodec.class);

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .registerTypeAdapterFactory(new StrictEnums())
            .registerTypeAdapterFactory(new SortedMaps())
            .registerTypeAdapterFactory(new PathTrackingRecords())
            .create();

    private static final String TIER_REWARDS = "tierRewards";
    private static final List<String> REWARD_FIELDS = List.of("xp", "coins");

    /** Reward defaults of releases before tierRewards; they fill the gaps of files that do not declare it. */
    private static final String PRE_TIER_DEFAULTS = """
            {"xp": {"globalDailyCap": 400, "dailyChallengeXp": 35, "dailyBonusXp": 60,
                    "sourceDailyCaps": {"DAILY_CHALLENGE": 105, "DAILY_BONUS": 60}},
             "daily": {"challengeCoins": 0, "bonusCoins": 0}}
            """;

    private ConfigCodec() {
    }

    public static String toJson(BetterLevelingConfig config) {
        return GSON.toJson(config, BetterLevelingConfig.class);
    }

    public static BetterLevelingConfig fromJson(String json) throws ConfigException {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (JsonParseException e) {
            throw new ConfigException("invalid JSON: " + e.getMessage(), e);
        }
        if (!(parsed instanceof JsonObject user)) {
            throw new ConfigException("$: expected a JSON object");
        }
        for (String key : unknownKeys(user)) {
            LOG.warn("Ignoring unknown config key {}", key);
        }
        requireCompleteRewards(member(user, "daily", TIER_REWARDS));
        JsonElement merged = merge(mergeBase(user), user);
        BetterLevelingConfig config;
        try {
            config = GSON.fromJson(merged, BetterLevelingConfig.class);
        } catch (JsonParseException | IllegalArgumentException | NullPointerException e) {
            throw new ConfigException(e.getMessage(), e);
        }
        try {
            new ConfiguredProgressionRules(config);
        } catch (ArithmeticException e) {
            throw new ConfigException("$.progression: XP curve overflows before maxLevel", e);
        }
        return config;
    }

    /** The defaults for what the file leaves out; a tier it does not list falls back to the flat reward. */
    private static JsonElement mergeBase(JsonObject user) {
        JsonObject base = GSON.toJsonTree(BetterLevelingConfig.defaults()).getAsJsonObject();
        base.getAsJsonObject("daily").add(TIER_REWARDS, new JsonObject());
        if (member(user, "progression", "milestones") == null
                && member(user, "cosmetics", "catalog") instanceof JsonArray catalog) {
            keepCatalogCosmetics(base.getAsJsonObject("progression").getAsJsonArray("milestones"), catalog);
        }
        boolean tiered = member(user, "daily", TIER_REWARDS) != null;
        return tiered ? base : merge(base, JsonParser.parseString(PRE_TIER_DEFAULTS));
    }

    /** Default milestones keep their level, coins and perks but only grant cosmetics the file's catalog has. */
    private static void keepCatalogCosmetics(JsonArray milestones, JsonArray catalog) {
        Set<JsonElement> ids = new HashSet<>();
        for (JsonElement cosmetic : catalog) {
            if (cosmetic instanceof JsonObject definition) {
                ids.add(definition.get("id"));
            }
        }
        for (JsonElement milestone : milestones) {
            milestone.getAsJsonObject().getAsJsonArray("cosmeticIds").asList().removeIf(id -> !ids.contains(id));
        }
    }

    private static JsonElement member(JsonObject user, String section, String key) {
        return user.get(section) instanceof JsonObject object ? object.get(key) : null;
    }

    /** Gson reads an absent long as 0, which would silently pay nothing. */
    private static void requireCompleteRewards(JsonElement tierRewards) throws ConfigException {
        if (tierRewards == null) {
            return;
        }
        if (!(tierRewards instanceof JsonObject tiers)) {
            throw new ConfigException("$.daily." + TIER_REWARDS + ": expected an object");
        }
        for (Map.Entry<String, JsonElement> tier : tiers.entrySet()) {
            String path = "$.daily." + TIER_REWARDS + "." + tier.getKey();
            if (!(tier.getValue() instanceof JsonObject reward)) {
                throw new ConfigException(path + ": expected an object with " + REWARD_FIELDS);
            }
            for (String field : REWARD_FIELDS) {
                JsonElement value = reward.get(field);
                if (value == null || value.isJsonNull()) {
                    throw new ConfigException(path + ": missing or null value: " + field);
                }
            }
        }
    }

    private static JsonElement merge(JsonElement base, JsonElement override) {
        if (base == null || !base.isJsonObject() || !override.isJsonObject()) {
            return override.deepCopy();
        }
        JsonObject result = base.getAsJsonObject().deepCopy();
        for (Map.Entry<String, JsonElement> e : override.getAsJsonObject().entrySet()) {
            result.add(e.getKey(), merge(result.get(e.getKey()), e.getValue()));
        }
        return result;
    }

    static List<String> unknownKeys(JsonElement root) {
        List<String> unknown = new ArrayList<>();
        collectUnknownKeys(root, BetterLevelingConfig.class, "$", unknown);
        return unknown;
    }

    private static void collectUnknownKeys(JsonElement element, Type type, String path, List<String> unknown) {
        Class<?> raw = TypeToken.get(type).getRawType();
        if (raw.isRecord() && element.isJsonObject()) {
            Map<String, Type> components = new TreeMap<>();
            for (RecordComponent rc : raw.getRecordComponents()) {
                components.put(rc.getName(), rc.getGenericType());
            }
            for (Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet()) {
                Type componentType = components.get(e.getKey());
                if (componentType == null) {
                    unknown.add(path + "." + e.getKey());
                } else {
                    collectUnknownKeys(e.getValue(), componentType, path + "." + e.getKey(), unknown);
                }
            }
        } else if (Map.class.isAssignableFrom(raw) && element.isJsonObject()) {
            Type valueType = typeArgument(type, 1);
            for (Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet()) {
                collectUnknownKeys(e.getValue(), valueType, path + "." + e.getKey(), unknown);
            }
        } else if (List.class.isAssignableFrom(raw) && element.isJsonArray()) {
            Type elementType = typeArgument(type, 0);
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                collectUnknownKeys(array.get(i), elementType, path + "[" + i + "]", unknown);
            }
        }
    }

    private static Type typeArgument(Type type, int index) {
        return type instanceof ParameterizedType p ? p.getActualTypeArguments()[index] : Object.class;
    }

    private static final class ConfigPathException extends JsonParseException {
        ConfigPathException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Wraps validation failures thrown by a record constructor with the JSON path of that record. */
    private static final class PathTrackingRecords implements TypeAdapterFactory {
        @Override
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            if (!type.getRawType().isRecord()) {
                return null;
            }
            TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
            return new TypeAdapter<>() {
                @Override
                public void write(JsonWriter out, T value) throws IOException {
                    delegate.write(out, value);
                }

                @Override
                public T read(JsonReader in) throws IOException {
                    String path = in.getPath();
                    try {
                        return delegate.read(in);
                    } catch (ConfigPathException e) {
                        throw e;
                    } catch (JsonParseException e) {
                        String problem = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
                        throw new ConfigPathException(in.getPath() + ": invalid value (" + problem + ")", e);
                    } catch (RuntimeException e) {
                        Throwable problem = validationProblem(e);
                        if (problem == null) {
                            throw e;
                        }
                        throw new ConfigPathException(path + ": " + describe(problem), problem);
                    }
                }
            };
        }

        private static Throwable validationProblem(Throwable e) {
            for (Throwable t = e; t != null; t = t.getCause()) {
                if (t instanceof IllegalArgumentException || t instanceof NullPointerException) {
                    return t;
                }
            }
            return null;
        }

        private static String describe(Throwable problem) {
            if (problem instanceof NullPointerException) {
                String name = problem.getMessage();
                return name != null && name.matches("\\w+") ? "missing or null value: " + name : "missing or null value";
            }
            return problem.getMessage();
        }
    }

    /** Writes maps with sorted keys so the file layout is stable across JVM runs. */
    private static final class SortedMaps implements TypeAdapterFactory {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            if (!Map.class.isAssignableFrom(type.getRawType())) {
                return null;
            }
            TypeAdapter<T> delegate = gson.getDelegateAdapter(this, type);
            return new TypeAdapter<>() {
                @Override
                public void write(JsonWriter out, T value) throws IOException {
                    delegate.write(out, value == null ? null : (T) new TreeMap<>((Map) value));
                }

                @Override
                public T read(JsonReader in) throws IOException {
                    return delegate.read(in);
                }
            };
        }
    }

    /** Rejects unknown enum names instead of Gson's default of silently reading null. */
    private static final class StrictEnums implements TypeAdapterFactory {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            Class<?> raw = type.getRawType();
            if (!Enum.class.isAssignableFrom(raw) || raw == Enum.class) {
                return null;
            }
            Class<? extends Enum> enumType = raw.isEnum() ? (Class<? extends Enum>) raw
                    : (Class<? extends Enum>) raw.getSuperclass();
            return (TypeAdapter<T>) new TypeAdapter<Enum>() {
                @Override
                public void write(JsonWriter out, Enum value) throws IOException {
                    if (value == null) {
                        out.nullValue();
                    } else {
                        out.value(value.name());
                    }
                }

                @Override
                public Enum read(JsonReader in) throws IOException {
                    if (in.peek() == JsonToken.NULL) {
                        in.nextNull();
                        return null;
                    }
                    String path = in.getPath().replaceAll("\\.$", "");
                    String name = in.nextString();
                    for (Enum constant : enumType.getEnumConstants()) {
                        if (constant.name().equals(name)) {
                            return constant;
                        }
                    }
                    throw new ConfigPathException(path + ": unknown " + enumType.getSimpleName() + " '" + name
                            + "', expected one of " + Arrays.toString(enumType.getEnumConstants()), null);
                }
            };
        }
    }
}
