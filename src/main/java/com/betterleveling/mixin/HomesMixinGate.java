package com.betterleveling.mixin;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Pure apply decisions for the FTB Essentials home-limit mixin: by target shape, never by version number. */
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

    record Method(String name, String descriptor) {
    }

    record Call(String owner, String name) {
    }

    record Decision(boolean apply, String reason) {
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
}
