package com.betterleveling.integration.perks;

import com.betterleveling.core.perk.ChunkExtras;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FtbChunksPerkPortTest {

    private static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private FakeFtbChunks.World world;
    private FtbChunksPerkPort port;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        world = new FakeFtbChunks.World();
        FakeFtbChunks.instance = world;
        FakeFtbChunks.SENT.clear();
        port = new FtbChunksPerkPort(FakeFtbChunks.access(), () -> true);
    }

    @Test
    void readReturnsAbsolutePersonalExtras() {
        world.addPlayer(P, 10, 2);
        assertEquals(Optional.of(new ChunkExtras(10, 2)), port.read(P));
    }

    @Test
    void readIsEmptyWithoutPersonalDataOrLoadedManager() {
        assertEquals(Optional.empty(), port.read(P));
        world.addPlayer(P, 1, 1);
        world.loaded = false;
        assertEquals(Optional.empty(), port.read(P));
    }

    @Test
    void readRejectsNegativeExtras() {
        world.addPlayer(P, -3, 0);
        assertEquals(Optional.empty(), port.read(P));
    }

    @Test
    void writeSetsAbsoluteValuesMarksDirtyUpdatesLimitsAndSendsToTeam() {
        FakeFtbChunks.TeamDataImpl data = world.addPlayer(P, 10, 2);
        data.team.online.add("player");
        assertTrue(port.write(P, new ChunkExtras(14, 3)));
        assertEquals(14, data.claims);
        assertEquals(3, data.forceLoads);
        assertEquals(1, data.dirtyCount);
        assertEquals(1, data.limitUpdates);
        assertEquals(List.of("personal-" + P + "->1"), FakeFtbChunks.SENT);
    }

    @Test
    void writeInPartyKeepsExtrasPersonalAndRefreshesPartyLimits() {
        FakeFtbChunks.TeamDataImpl personal = world.addPlayer(P, 0, 0);
        FakeFtbChunks.TeamDataImpl party = world.joinParty(P, "party");
        party.team.online.add("a");
        party.team.online.add("b");
        assertTrue(port.write(P, new ChunkExtras(5, 1)));
        assertEquals(5, personal.claims);
        assertEquals(0, party.claims);
        assertEquals(1, personal.limitUpdates);
        assertEquals(1, party.limitUpdates);
        assertEquals(List.of("party->2"), FakeFtbChunks.SENT);
    }

    @Test
    void writeSkipsPacketWhenNobodyIsOnline() {
        world.addPlayer(P, 0, 0);
        assertTrue(port.write(P, new ChunkExtras(1, 0)));
        assertEquals(List.of(), FakeFtbChunks.SENT);
    }

    @Test
    void writeFailsWithoutDataOrManager() {
        assertFalse(port.write(P, new ChunkExtras(1, 1)));
        world.addPlayer(P, 0, 0);
        world.loaded = false;
        assertFalse(port.write(P, new ChunkExtras(1, 1)));
        assertEquals(0, world.personal.get(P).claims);
    }

    @Test
    void failedWriteRestoresPreviousExtras() {
        FakeFtbChunks.TeamDataImpl data = world.addPlayer(P, 7, 1);
        data.failOnUpdateLimits = new IllegalStateException("boom");
        assertFalse(port.write(P, new ChunkExtras(20, 5)));
        assertEquals(7, data.claims);
        assertEquals(1, data.forceLoads);
        assertEquals(List.of(), FakeFtbChunks.SENT);
    }

    @Test
    void offMainThreadIsAProgrammingError() throws ReflectiveOperationException {
        FtbChunksPerkPort offThread = new FtbChunksPerkPort(FakeFtbChunks.access(), () -> false);
        assertThrows(IllegalStateException.class, () -> offThread.read(P));
        assertThrows(IllegalStateException.class, () -> offThread.write(P, ChunkExtras.ZERO));
    }

    @Test
    void resolveFailsWhenAClassIsMissing() {
        Map<String, Class<?>> classes = new HashMap<>(FakeFtbChunks.classes());
        classes.remove(FtbChunksAccess.TEAM_DATA_IMPL);
        assertThrows(ClassNotFoundException.class, () -> FtbChunksAccess.resolve(name -> {
            Class<?> type = classes.get(name);
            if (type == null) {
                throw new ClassNotFoundException(name);
            }
            return type;
        }));
    }

    @Test
    void resolveFailsOnIncompatibleSignature() {
        Map<String, Class<?>> classes = new HashMap<>(FakeFtbChunks.classes());
        classes.put(FtbChunksAccess.TEAM_DATA_IMPL, Object.class);
        assertThrows(NoSuchMethodException.class, () -> FtbChunksAccess.resolve(classes::get));
    }
}
