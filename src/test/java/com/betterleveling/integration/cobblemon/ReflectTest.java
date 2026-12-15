package com.betterleveling.integration.cobblemon;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReflectTest {

    public interface Named {
        String getName();
    }

    private static final class Hidden implements Named {
        @Override
        public String getName() {
            return "hidden";
        }
    }

    public static final class Boom {
        public Object getBoom() {
            throw new UnsupportedOperationException();
        }
    }

    @Test
    void getterOnNonPublicClassResolvesThroughPublicInterface() {
        assertEquals("hidden", Reflect.get(new Hidden(), "getName"));
    }

    @Test
    void enumNameAndNull() {
        assertEquals("SECONDS", Reflect.enumName(TimeUnit.SECONDS));
        assertNull(Reflect.enumName(null));
    }

    @Test
    void missingGetterAndFailingGetterThrow() {
        assertThrows(IllegalStateException.class, () -> Reflect.get(new Hidden(), "getMissing"));
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> Reflect.get(new Boom(), "getBoom"));
        assertEquals(UnsupportedOperationException.class, failure.getCause().getClass());
    }

    @Test
    void requireGettersRejectsMissingMembers() throws ReflectiveOperationException {
        ClassLoader loader = ReflectTest.class.getClassLoader();
        Reflect.requireGetters(loader, Named.class.getName(), List.of("getName"));
        assertThrows(NoSuchMethodException.class,
                () -> Reflect.requireGetters(loader, Named.class.getName(), List.of("getMissing")));
        assertThrows(ClassNotFoundException.class,
                () -> Reflect.requireGetters(loader, "com.cobblemon.mod.common.Missing", List.of("getName")));
    }
}
