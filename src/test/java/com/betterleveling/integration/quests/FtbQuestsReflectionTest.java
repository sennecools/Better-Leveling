package com.betterleveling.integration.quests;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FtbQuestsReflectionTest {

    public static final class Sample {
        public static final String CONSTANT = "x";
        public final String instance = "y";

        public List<String> names() {
            return List.of();
        }

        public static boolean exists() {
            return false;
        }
    }

    @Test
    void resolveFailsCleanlyWithoutFtbQuests() {
        ClassLoader empty = new ClassLoader(null) {
        };
        ClassNotFoundException error = assertThrows(ClassNotFoundException.class,
                () -> FtbQuestsReflection.resolve(empty));
        assertEquals(FtbQuestsReflection.SERVER_QUEST_FILE, error.getMessage());
    }

    @Test
    void methodChecksReturnType() throws Exception {
        assertEquals("names", FtbQuestsReflection.method(Sample.class, "names", List.class).getName());
        assertThrows(NoSuchMethodException.class, () -> FtbQuestsReflection.method(Sample.class, "names", String.class));
        assertThrows(NoSuchMethodException.class, () -> FtbQuestsReflection.method(Sample.class, "missing", List.class));
    }

    @Test
    void staticMethodRequiresStaticOfReturnType() throws Exception {
        assertEquals("exists", FtbQuestsReflection.staticMethod(Sample.class, "exists", boolean.class).getName());
        assertThrows(NoSuchMethodException.class, () -> FtbQuestsReflection.staticMethod(Sample.class, "names", List.class));
        assertThrows(NoSuchMethodException.class, () -> FtbQuestsReflection.staticMethod(Sample.class, "exists", String.class));
    }

    @Test
    void staticFieldRequiresStaticOfType() throws Exception {
        assertEquals("CONSTANT", FtbQuestsReflection.staticField(Sample.class, "CONSTANT", String.class).getName());
        assertThrows(NoSuchFieldException.class, () -> FtbQuestsReflection.staticField(Sample.class, "instance", String.class));
        assertThrows(NoSuchFieldException.class, () -> FtbQuestsReflection.staticField(Sample.class, "CONSTANT", List.class));
    }
}
