package com.betterleveling.core.feedback;

/** Main thread only, never blocks, never throws. Implemented by presentation.Presentation. */
@FunctionalInterface
public interface FeedbackSink {

    void publish(Feedback feedback);

    static FeedbackSink noop() {
        return feedback -> {
        };
    }
}
