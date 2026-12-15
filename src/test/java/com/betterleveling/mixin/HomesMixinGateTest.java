package com.betterleveling.mixin;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomesMixinGateTest {

    private static final Optional<Collection<HomesMixinGate.Method>> REAL_METHODS = Optional.of(List.of(
            new HomesMixinGate.Method("<init>", "(Ldev/ftb/mods/ftbessentials/util/FTBEPlayerData;)V"),
            new HomesMixinGate.Method("getMaxSize", "(Lnet/minecraft/server/level/ServerPlayer;)I"),
            new HomesMixinGate.Method("onChanged", "()V")));

    @Test
    void appliesToVerifiedVersions() {
        assertTrue(HomesMixinGate.decide(Optional.of("2101.1.9"), true, REAL_METHODS).apply());
        assertTrue(HomesMixinGate.decide(Optional.of("2101.1.10"), true, REAL_METHODS).apply());
        assertTrue(HomesMixinGate.decide(Optional.of("2101.1.12+build.4"), true, REAL_METHODS).apply());
    }

    @Test
    void rejectsMissingModAndOutOfRangeVersions() {
        assertFalse(HomesMixinGate.decide(Optional.empty(), true, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2101.1.8"), true, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2101.2.0"), true, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2100.1.10"), true, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("${file.jarVersion}"), true, REAL_METHODS).apply());
    }

    @Test
    void rejectsMissingOrChangedTarget() {
        assertFalse(HomesMixinGate.decide(Optional.of("2101.1.10"), false, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2101.1.10"), true, Optional.empty()).apply());
        Optional<Collection<HomesMixinGate.Method>> changed = Optional.of(List.of(
                new HomesMixinGate.Method("getMaxSize", "(Lnet/minecraft/world/entity/player/Player;)I")));
        HomesMixinGate.Decision decision = HomesMixinGate.decide(Optional.of("2101.1.10"), true, changed);
        assertFalse(decision.apply());
        assertTrue(decision.reason().contains("getMaxSize"));
    }

    @Test
    void appliesToVerifiedVersionsOfEachMinecraftLine() {
        assertTrue(HomesMixinGate.decide(Optional.of("2100.1.0"), true, REAL_METHODS).apply());
        assertTrue(HomesMixinGate.decide(Optional.of("2111.1.0"), true, REAL_METHODS).apply());
        assertTrue(HomesMixinGate.decide(Optional.of("2111.1.1"), true, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2100.1.1"), true, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2104.1.0"), true, REAL_METHODS).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2111.2.0"), true, REAL_METHODS).apply());
    }

    @Test
    void matchesIntermediaryDescriptorOnProductionFabric() {
        String intermediary = HomesMixinGate.targetDescriptor(HomesMixinGate.SERVER_PLAYER_INTERMEDIARY);
        assertEquals("(Lnet/minecraft/class_3222;)I", intermediary);
        assertEquals(HomesMixinGate.TARGET_DESCRIPTOR,
                HomesMixinGate.targetDescriptor("net.minecraft.server.level.ServerPlayer"));
        Optional<Collection<HomesMixinGate.Method>> fabricMethods = Optional.of(List.of(
                new HomesMixinGate.Method("getMaxSize", intermediary)));
        assertTrue(HomesMixinGate.decide(Optional.of("2111.1.1"), true, fabricMethods, intermediary).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2111.1.1"), true, fabricMethods).apply());
        assertFalse(HomesMixinGate.decide(Optional.of("2111.1.1"), true, REAL_METHODS, intermediary).apply());
    }

    @Test
    void rejectsOverloadedTargetBecauseTheSelectorIsNameOnly() {
        Optional<Collection<HomesMixinGate.Method>> overloaded = Optional.of(List.of(
                new HomesMixinGate.Method("getMaxSize", HomesMixinGate.TARGET_DESCRIPTOR),
                new HomesMixinGate.Method("getMaxSize", "()I")));
        assertFalse(HomesMixinGate.decide(Optional.of("2101.1.10"), true, overloaded).apply());
    }

    @Test
    void injectedOnlyWhenHookIsCalled() {
        assertTrue(HomesMixinGate.injected(List.of(
                new HomesMixinGate.Call("net/minecraft/world/entity/Entity", "getUUID"),
                new HomesMixinGate.Call(HomesMixinGate.HOOK_OWNER, HomesMixinGate.HOOK_METHOD))));
        assertFalse(HomesMixinGate.injected(List.of(
                new HomesMixinGate.Call("dev/ftb/mods/ftbessentials/config/PermissionBasedIntValue", "get"))));
    }

    @Test
    void parsesAndComparesVersions() {
        assertEquals(Optional.of(List.of(2101, 1, 10)), HomesMixinGate.parse("2101.1.10"));
        assertEquals(Optional.empty(), HomesMixinGate.parse("abc"));
        assertTrue(HomesMixinGate.compare(List.of(2101, 1, 10), List.of(2101, 1, 9)) > 0);
        assertEquals(0, HomesMixinGate.compare(List.of(2101, 2), List.of(2101, 2, 0)));
    }
}
