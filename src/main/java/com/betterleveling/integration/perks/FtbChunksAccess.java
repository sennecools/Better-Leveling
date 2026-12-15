package com.betterleveling.integration.perks;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/** Reflective view of the FTB Chunks / FTB Teams members used by {@link FtbChunksPerkPort}; signatures match the 2100.1.1, 2101.1.25 and 2111.1.1 Fabric and NeoForge jars. */
final class FtbChunksAccess {

    static final String API = "dev.ftb.mods.ftbchunks.api.FTBChunksAPI";
    static final String API_INSTANCE = "dev.ftb.mods.ftbchunks.api.FTBChunksAPI$API";
    static final String MANAGER = "dev.ftb.mods.ftbchunks.api.ClaimedChunkManager";
    static final String TEAM_DATA = "dev.ftb.mods.ftbchunks.api.ChunkTeamData";
    static final String TEAM_DATA_IMPL = "dev.ftb.mods.ftbchunks.data.ChunkTeamDataImpl";
    static final String GENERAL_DATA_PACKET = "dev.ftb.mods.ftbchunks.net.SendGeneralDataPacket";
    static final String TEAM = "dev.ftb.mods.ftbteams.api.Team";
    static final String TEAM_MANAGER = "dev.ftb.mods.ftbteams.api.TeamManager";

    @FunctionalInterface
    interface ClassLookup {
        Class<?> find(String name) throws ClassNotFoundException;
    }

    private final Method api;
    private final Method isManagerLoaded;
    private final Method getManager;
    private final Method getPersonalData;
    private final Method getOrCreateData;
    private final Method getExtraClaimChunks;
    private final Method setExtraClaimChunks;
    private final Method getExtraForceLoadChunks;
    private final Method setExtraForceLoadChunks;
    private final Method getTeam;
    private final Method getTeamManager;
    private final Method markDirty;
    private final Method updateLimits;
    private final Method getTeamForPlayerId;
    private final Method getOnlineMembers;
    private final Method sendGeneralData;

    private FtbChunksAccess(ClassLookup lookup) throws ReflectiveOperationException {
        Class<?> apiClass = lookup.find(API);
        Class<?> apiInstance = lookup.find(API_INSTANCE);
        Class<?> manager = lookup.find(MANAGER);
        Class<?> teamData = lookup.find(TEAM_DATA);
        Class<?> teamDataImpl = lookup.find(TEAM_DATA_IMPL);
        Class<?> packet = lookup.find(GENERAL_DATA_PACKET);
        Class<?> team = lookup.find(TEAM);
        Class<?> teamManager = lookup.find(TEAM_MANAGER);

        api = method(apiClass, true, apiInstance, "api");
        isManagerLoaded = method(apiInstance, false, boolean.class, "isManagerLoaded");
        getManager = method(apiInstance, false, manager, "getManager");
        getPersonalData = method(manager, false, teamData, "getPersonalData", UUID.class);
        getOrCreateData = method(manager, false, teamData, "getOrCreateData", team);
        getExtraClaimChunks = method(teamData, false, int.class, "getExtraClaimChunks");
        setExtraClaimChunks = method(teamData, false, void.class, "setExtraClaimChunks", int.class);
        getExtraForceLoadChunks = method(teamData, false, int.class, "getExtraForceLoadChunks");
        setExtraForceLoadChunks = method(teamData, false, void.class, "setExtraForceLoadChunks", int.class);
        getTeam = method(teamData, false, team, "getTeam");
        getTeamManager = method(teamData, false, teamManager, "getTeamManager");
        if (!teamData.isAssignableFrom(teamDataImpl)) {
            throw new NoSuchMethodException(TEAM_DATA_IMPL + " does not implement " + TEAM_DATA);
        }
        markDirty = method(teamDataImpl, false, void.class, "markDirty");
        updateLimits = method(teamDataImpl, false, void.class, "updateLimits");
        getTeamForPlayerId = method(teamManager, false, Optional.class, "getTeamForPlayerID", UUID.class);
        getOnlineMembers = method(team, false, Collection.class, "getOnlineMembers");
        sendGeneralData = method(packet, true, void.class, "send", teamData, Collection.class);
    }

    static FtbChunksAccess resolve(ClassLookup lookup) throws ReflectiveOperationException {
        return new FtbChunksAccess(lookup);
    }

    /** The claim manager, or empty while FTB Chunks has not loaded it (before server start, after stop). */
    Optional<Object> loadedManager() throws ReflectiveOperationException {
        Object instance = invoke(api, null);
        if (instance == null || !(Boolean) invoke(isManagerLoaded, instance)) {
            return Optional.empty();
        }
        return Optional.ofNullable(invoke(getManager, instance));
    }

    /** Personal (player) team chunk data, or empty when FTB Teams has no personal team for the player. */
    Optional<Object> personalData(Object manager, UUID player) throws ReflectiveOperationException {
        return Optional.ofNullable(invoke(getPersonalData, manager, player));
    }

    /** Chunk data of the team the player currently plays in (party or personal). */
    Object effectiveData(Object manager, Object personal, UUID player) throws ReflectiveOperationException {
        Object teams = invoke(getTeamManager, personal);
        Optional<?> current = (Optional<?>) invoke(getTeamForPlayerId, teams, player);
        if (current == null || current.isEmpty()) {
            return personal;
        }
        Object data = invoke(getOrCreateData, manager, current.get());
        return data == null ? personal : data;
    }

    int extraClaimChunks(Object data) throws ReflectiveOperationException {
        return (Integer) invoke(getExtraClaimChunks, data);
    }

    int extraForceLoadChunks(Object data) throws ReflectiveOperationException {
        return (Integer) invoke(getExtraForceLoadChunks, data);
    }

    void setExtras(Object data, int claimChunks, int forceLoadChunks) throws ReflectiveOperationException {
        invoke(setExtraClaimChunks, data, claimChunks);
        invoke(setExtraForceLoadChunks, data, forceLoadChunks);
    }

    void markDirty(Object data) throws ReflectiveOperationException {
        invoke(markDirty, data);
    }

    void updateLimits(Object data) throws ReflectiveOperationException {
        invoke(updateLimits, data);
    }

    /** Sends SendGeneralDataPacket for {@code data} to the online members of its team. */
    void sendGeneralData(Object data) throws ReflectiveOperationException {
        Collection<?> online = (Collection<?>) invoke(getOnlineMembers, invoke(getTeam, data));
        if (online != null && !online.isEmpty()) {
            invoke(sendGeneralData, null, data, online);
        }
    }

    private static Method method(Class<?> owner, boolean isStatic, Class<?> returns, String name,
                                 Class<?>... parameters) throws NoSuchMethodException {
        Method method = owner.getMethod(name, parameters);
        if (Modifier.isStatic(method.getModifiers()) != isStatic || !returns.isAssignableFrom(method.getReturnType())) {
            throw new NoSuchMethodException(owner.getName() + "." + name + " has an incompatible signature");
        }
        return method;
    }

    private static Object invoke(Method method, Object target, Object... args) throws ReflectiveOperationException {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw e;
        }
    }
}
