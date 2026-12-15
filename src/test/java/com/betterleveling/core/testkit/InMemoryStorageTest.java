package com.betterleveling.core.testkit;

import com.betterleveling.core.storage.Storage;

import java.time.Clock;

class InMemoryStorageTest extends StorageContractTest {

    @Override
    protected Storage open(Clock clock) {
        return InMemoryStorage.direct(clock);
    }
}
