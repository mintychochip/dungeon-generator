package dev.dungeonlab.dungeoneer.core.compiled;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecLoaderTest {
    private static final String PARAM = """
            {"spec":1,"mode":"parameter","tileset":"debug","config":{"seed":42,"width":64,"length":64,"floors":1,"floorHeight":16,
            "style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},"tuning":{"nodeBudget":12,"maxLoops":2,"maxShortcuts":1}}
            """;


    private static final String EXPLICIT = """
            {"spec":1,"mode":"explicit","tileset":"debug","config":{"seed":0,"width":192,"length":192,"floors":1,"floorHeight":48,
            "style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},
            "nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"hub","floor":0},
            {"id":2,"role":"miniboss","floor":0,"keyId":"key_miniboss"},{"id":3,"role":"boss","floor":0}],
            "edges":[{"from":0,"to":1,"type":"path"},{"from":1,"to":2,"type":"path"},
            {"from":2,"to":3,"type":"locked","requiredKey":"key_miniboss"}],
            "content":{"rooms":{"2":{"spawners":[{"entity":"wither_skeleton","count":2}],
            "chests":[{"lootTable":"dungeoneer/boss"}]}}}}
            """;

    private static Vocabulary vocabulary() {
        return Vocabulary.from(SpecLoaderTest.class.getResourceAsStream("/vocab.json"));
    }

    @Test
    void loadsParameterSpec() {
        LoadedSpec spec = SpecLoader.parse(PARAM, "parameter", vocabulary());
        assertEquals("parameter", spec.name());
        assertEquals("debug", spec.tileset());
        assertEquals(LoadedSpec.Mode.PARAMETER, spec.mode());
        assertEquals(42L, spec.config().seed());
        assertEquals(12, spec.parameter().nodeBudget());
    }

    @Test
    void loadsExplicitSpecAndContent() {
        LoadedSpec spec = SpecLoader.parse(EXPLICIT, "explicit", vocabulary());
        assertEquals(LoadedSpec.Mode.EXPLICIT, spec.mode());
        assertEquals("debug", spec.tileset());
        assertEquals(4, spec.explicit().nodes().size());
        assertEquals(3, spec.explicit().edges().size());
        assertEquals(1, spec.explicit().content().size());
        assertEquals(2, spec.explicit().content().get(2).spawners().get(0).count());
    }

    @Test
    void layoutIsAuthoringOnlyAndRejectedFromCanonicalSpecs() {
        String json = """
                {"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},
                "nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],
                "edges":[{"from":0,"to":1,"type":"path"}]}
                """;
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(json, "layout", vocabulary()));
        assertTrue(failure.getMessage().contains("layout"),
                "must reject authoring-only layout, got: " + failure.getMessage());
    }

    @Test
    void loadsExplicitConfigWithSignedLongBounds() {
        String json = """
                {"spec":1,"mode":"explicit","config":{"seed":-9223372036854775808,"width":192,"length":192,
                "floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},
                "nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],
                "edges":[{"from":0,"to":1,"type":"path"}]}
                """;
        LoadedSpec spec = SpecLoader.parse(json, "signed", vocabulary());
        assertEquals(-9223372036854775808L, spec.config().seed());
    }

    @Test
    void rejectsUnknownVersionAndField() {
        String unknownVersion = PARAM.replace("\"spec\":1", "\"spec\":2");
        assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(unknownVersion, "bad-version", vocabulary()));
        String unknownField = PARAM.replace("\"mode\":\"parameter\"", "\"mode\":\"parameter\",\"bogus\":true");
        assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(unknownField, "bad-field", vocabulary()));
    }

    @Test
    void rejectsUnknownArchetypeEntityAndDanglingEdge() {
        String archetype = EXPLICIT.replace("\"role\":\"boss\"", "\"role\":\"boss\",\"archetype\":\"bogus\"");
        assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(archetype, "bad-archetype", vocabulary()));
        String entity = EXPLICIT.replace("wither_skeleton", "dragon");
        assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(entity, "bad-entity", vocabulary()));
        String edge = EXPLICIT.replace("\"to\":3,\"type\":\"locked\"", "\"to\":99,\"type\":\"locked\"");
        assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(edge, "bad-edge", vocabulary()));
    }

    @Test
    void rejectsInvalidLockedEdge() {
        String missingKey = EXPLICIT.replace(",\"requiredKey\":\"key_miniboss\"", "");
        assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(missingKey, "bad-lock", vocabulary()));
    }
    @Test
    void rejectsBlankTilesetSelector() {
        String json = PARAM.replace("\"debug\"", "\"  \"");
        assertThrows(IllegalArgumentException.class,
                () -> SpecLoader.parse(json, "blank-tileset", vocabulary()));
    }
}

