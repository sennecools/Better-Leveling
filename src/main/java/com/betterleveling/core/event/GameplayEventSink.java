package com.betterleveling.core.event;

/** Main thread only; never blocks. Implemented by service.GameplayService. */
@FunctionalInterface
public interface GameplayEventSink {

    void accept(GameplayEvent event);
}
