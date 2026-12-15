package com.betterleveling.storage;

import com.betterleveling.core.config.StorageSettings;
import com.betterleveling.core.storage.Storage;
import com.betterleveling.core.testkit.StorageContractTest;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;

class SqliteStorageContractTest extends StorageContractTest {

    @TempDir
    Path dir;

    @Override
    protected Storage open(Clock clock) {
        return SqliteStorage.open(dir.resolve("data/betterleveling/leveling.sqlite"), StorageSettings.defaults(),
                Runnable::run, clock);
    }
}
