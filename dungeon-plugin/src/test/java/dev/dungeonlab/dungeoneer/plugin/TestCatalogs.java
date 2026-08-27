package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.TileCatalogLoader;
import dev.dungeonlab.dungeoneer.core.tile.TileCatalog;

import java.io.InputStream;
import java.util.Objects;

final class TestCatalogs {
    private TestCatalogs() {
    }

    static TileCatalog debug() {
        try (InputStream input = Objects.requireNonNull(
                TestCatalogs.class.getResourceAsStream("/tilesets/debug.json"))) {
            return TileCatalogLoader.load(input, "debug");
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
