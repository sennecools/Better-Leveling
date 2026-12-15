package com.betterleveling.ui;

import com.betterleveling.core.service.ActionResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class ResultMessagesTest {

    @Test
    void everyResultHasAMessage() {
        for (ActionResult result : ActionResult.values()) {
            assertFalse(ResultMessages.describe(result).isBlank(), result.name());
        }
    }
}
