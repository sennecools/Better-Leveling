package com.betterleveling.mixin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure apply decisions for the FTB Essentials home-limit mixin. */
final class HomesMixinGate {

    static final String MOD_ID = "ftbessentials";
    static final String TARGET_CLASS = "dev.ftb.mods.ftbessentials.util.SavedTeleportManager$HomeManager";
    static final String TARGET_RESOURCE = "dev/ftb/mods/ftbessentials/util/SavedTeleportManager$HomeManager.class";
    static final String MIXIN_CLASS = "com.betterleveling.mixin.ftbessentials.HomeManagerMixin";
    static final String TARGET_METHOD = "getMaxSize";
    static final String TARGET_DESCRIPTOR = "(Lnet/minecraft/server/level/ServerPlayer;)I";
    static final String SERVER_PLAYER_INTERMEDIARY = "net.minecraft.class_3222";
    static final String HOOK_OWNER = "com/betterleveling/integration/perks/HomeLimitHook";
    static final String HOOK_METHOD = "bonus";

    /** Bytecode-verified on both loaders: 2100.1.0 (last 1.21 build), 2101.1.9-10, 2111.1.0-1. */
    static final List<Range> VERIFIED_RANGES = List.of(
            new Range(List.of(2100, 1, 0), List.of(2100, 1, 1)),
            new Range(List.of(2101, 1, 9), List.of(2101, 2)),
            new Range(List.of(2111, 1, 0), List.of(2111, 2)));

    private static final Pattern NUMERIC_PREFIX = Pattern.compile("^(\\d+(?:\\.\\d+)*)(?:[-+].*)?$");

    record Method(String name, String descriptor) {
    }

    record Call(String owner, String name) {
    }

    record Decision(boolean apply, String reason) {
    }

    record Range(List<Integer> min, List<Integer> maxExclusive) {

        boolean contains(List<Integer> version) {
            return compare(version, min) >= 0 && compare(version, maxExclusive) < 0;
        }

        @Override
        public String toString() {
            return "[" + join(min) + ", " + join(maxExclusive) + ")";
        }
    }

    private HomesMixinGate() {
    }

    static Decision decide(Optional<String> version, boolean targetPresent, Optional<Collection<Method>> targetMethods) {
        return decide(version, targetPresent, targetMethods, TARGET_DESCRIPTOR);
    }

    /** targetDescriptor is getMaxSize's descriptor in the runtime namespace (intermediary on production Fabric). */
    static Decision decide(Optional<String> version, boolean targetPresent, Optional<Collection<Method>> targetMethods,
                           String targetDescriptor) {
        if (version.isEmpty()) {
            return new Decision(false, "FTB Essentials is not installed");
        }
        Optional<List<Integer>> parsed = parse(version.get());
        if (parsed.isEmpty()) {
            return new Decision(false, "FTB Essentials version " + version.get() + " is not a numeric version");
        }
        if (VERIFIED_RANGES.stream().noneMatch(range -> range.contains(parsed.get()))) {
            return new Decision(false, "FTB Essentials " + version.get() + " is outside the verified ranges "
                    + VERIFIED_RANGES);
        }
        if (!targetPresent) {
            return new Decision(false, TARGET_RESOURCE + " is missing");
        }
        if (targetMethods.isEmpty()) {
            return new Decision(false, TARGET_CLASS + " could not be read");
        }
        List<Method> named = targetMethods.get().stream().filter(method -> method.name().equals(TARGET_METHOD)).toList();
        if (!named.equals(List.of(new Method(TARGET_METHOD, targetDescriptor)))) {
            return new Decision(false, TARGET_CLASS + " has no single " + TARGET_METHOD + targetDescriptor
                    + " (found " + named + ")");
        }
        return new Decision(true, "FTB Essentials " + version.get() + " home limit hook enabled");
    }

    /** getMaxSize's descriptor for the given runtime binary name of ServerPlayer. */
    static String targetDescriptor(String serverPlayerClassName) {
        return "(L" + serverPlayerClassName.replace('.', '/') + ";)I";
    }

    /** True when the transformed getMaxSize really calls HomeLimitHook.bonus. */
    static boolean injected(Collection<Call> callsInTargetMethod) {
        return callsInTargetMethod.stream()
                .anyMatch(call -> call.owner().equals(HOOK_OWNER) && call.name().equals(HOOK_METHOD));
    }

    static Optional<List<Integer>> parse(String version) {
        Matcher matcher = NUMERIC_PREFIX.matcher(version.trim());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        List<Integer> parts = new ArrayList<>();
        for (String part : matcher.group(1).split("\\.")) {
            try {
                parts.add(Integer.parseInt(part));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        return Optional.of(List.copyOf(parts));
    }

    static int compare(List<Integer> a, List<Integer> b) {
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            int x = i < a.size() ? a.get(i) : 0;
            int y = i < b.size() ? b.get(i) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    private static String join(List<Integer> version) {
        return String.join(".", version.stream().map(String::valueOf).toList());
    }
}
