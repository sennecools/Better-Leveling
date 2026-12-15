package com.betterleveling.integration.perks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Fakes with the same member names as the FTB Chunks / FTB Teams API used by FtbChunksAccess. */
final class FakeFtbChunks {

    static Api instance;

    static final List<String> SENT = new ArrayList<>();

    private FakeFtbChunks() {
    }

    static Map<String, Class<?>> classes() {
        return Map.of(
                FtbChunksAccess.API, ChunksApi.class,
                FtbChunksAccess.API_INSTANCE, Api.class,
                FtbChunksAccess.MANAGER, Manager.class,
                FtbChunksAccess.TEAM_DATA, TeamData.class,
                FtbChunksAccess.TEAM_DATA_IMPL, TeamDataImpl.class,
                FtbChunksAccess.GENERAL_DATA_PACKET, Packet.class,
                FtbChunksAccess.TEAM, Team.class,
                FtbChunksAccess.TEAM_MANAGER, TeamManager.class);
    }

    static FtbChunksAccess access() throws ReflectiveOperationException {
        Map<String, Class<?>> classes = classes();
        return FtbChunksAccess.resolve(name -> {
            Class<?> type = classes.get(name);
            if (type == null) {
                throw new ClassNotFoundException(name);
            }
            return type;
        });
    }

    public static final class ChunksApi {
        public static Api api() {
            return instance;
        }
    }

    public interface Api {
        boolean isManagerLoaded();

        Manager getManager();
    }

    public interface Manager {
        TeamData getPersonalData(UUID player);

        TeamData getOrCreateData(Team team);

        TeamData getOrCreateData(String player);
    }

    public interface TeamData {
        int getExtraClaimChunks();

        void setExtraClaimChunks(int value);

        int getExtraForceLoadChunks();

        void setExtraForceLoadChunks(int value);

        Team getTeam();

        TeamManager getTeamManager();
    }

    public interface TeamManager {
        Optional<Team> getTeamForPlayerID(UUID player);
    }

    public static final class Team {
        final String name;
        final List<Object> online = new ArrayList<>();

        Team(String name) {
            this.name = name;
        }

        public Collection<Object> getOnlineMembers() {
            return online;
        }
    }

    public static final class Packet {
        public static void send(TeamData data, Collection<?> players) {
            SENT.add(((TeamDataImpl) data).team.name + "->" + players.size());
        }
    }

    public static final class TeamDataImpl implements TeamData {
        final Team team;
        final World world;
        int claims;
        int forceLoads;
        int dirtyCount;
        int limitUpdates;
        RuntimeException failOnUpdateLimits;

        TeamDataImpl(World world, Team team) {
            this.world = world;
            this.team = team;
        }

        @Override
        public int getExtraClaimChunks() {
            return claims;
        }

        @Override
        public void setExtraClaimChunks(int value) {
            claims = value;
        }

        @Override
        public int getExtraForceLoadChunks() {
            return forceLoads;
        }

        @Override
        public void setExtraForceLoadChunks(int value) {
            forceLoads = value;
        }

        @Override
        public Team getTeam() {
            return team;
        }

        @Override
        public TeamManager getTeamManager() {
            return world;
        }

        public void markDirty() {
            dirtyCount++;
        }

        public void updateLimits() {
            if (failOnUpdateLimits != null) {
                RuntimeException failure = failOnUpdateLimits;
                failOnUpdateLimits = null;
                throw failure;
            }
            limitUpdates++;
        }
    }

    /** One in-memory FTB world: personal teams, optional party membership. */
    static final class World implements Api, Manager, TeamManager {
        boolean loaded = true;
        final Map<UUID, TeamDataImpl> personal = new HashMap<>();
        final Map<UUID, Team> party = new HashMap<>();
        final Map<Team, TeamDataImpl> partyData = new HashMap<>();

        TeamDataImpl addPlayer(UUID player, int claims, int forceLoads) {
            TeamDataImpl data = new TeamDataImpl(this, new Team("personal-" + player));
            data.claims = claims;
            data.forceLoads = forceLoads;
            personal.put(player, data);
            return data;
        }

        TeamDataImpl joinParty(UUID player, String name) {
            Team team = new Team(name);
            party.put(player, team);
            return partyData.computeIfAbsent(team, t -> new TeamDataImpl(this, t));
        }

        @Override
        public boolean isManagerLoaded() {
            return loaded;
        }

        @Override
        public Manager getManager() {
            return this;
        }

        @Override
        public TeamData getPersonalData(UUID player) {
            return personal.get(player);
        }

        @Override
        public TeamData getOrCreateData(Team team) {
            for (TeamDataImpl data : personal.values()) {
                if (data.team == team) {
                    return data;
                }
            }
            return partyData.computeIfAbsent(team, t -> new TeamDataImpl(this, t));
        }

        @Override
        public TeamData getOrCreateData(String player) {
            throw new AssertionError("wrong overload");
        }

        @Override
        public Optional<Team> getTeamForPlayerID(UUID player) {
            if (party.containsKey(player)) {
                return Optional.of(party.get(player));
            }
            return Optional.ofNullable(personal.get(player)).map(data -> data.team);
        }
    }
}
