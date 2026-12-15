package com.betterleveling.core.testkit;

import com.betterleveling.core.feedback.Feedback;
import com.betterleveling.core.feedback.FeedbackSink;

import java.util.ArrayList;
import java.util.List;

public final class RecordingFeedbackSink implements FeedbackSink {

    private final List<Feedback> published = new ArrayList<>();

    @Override
    public void publish(Feedback feedback) {
        published.add(feedback);
    }

    public List<Feedback> all() {
        return List.copyOf(published);
    }

    public <T extends Feedback> List<T> of(Class<T> type) {
        return published.stream().filter(type::isInstance).map(type::cast).toList();
    }

    public void clear() {
        published.clear();
    }
}
