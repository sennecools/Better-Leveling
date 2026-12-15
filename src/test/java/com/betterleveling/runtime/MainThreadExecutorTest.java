package com.betterleveling.runtime;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainThreadExecutorTest {

    @Test
    void queuesOnServerUntilSwitchedToInline() {
        List<Runnable> queued = new ArrayList<>();
        List<String> ran = new ArrayList<>();
        MainThreadExecutor executor = new MainThreadExecutor(queued::add);
        executor.execute(() -> ran.add("queued"));
        assertEquals(1, queued.size());
        assertTrue(ran.isEmpty());
        executor.switchToInline();
        executor.execute(() -> ran.add("inline"));
        assertEquals(List.of("inline"), ran);
        assertEquals(1, queued.size());
        assertTrue(executor.isInline());
    }
}
