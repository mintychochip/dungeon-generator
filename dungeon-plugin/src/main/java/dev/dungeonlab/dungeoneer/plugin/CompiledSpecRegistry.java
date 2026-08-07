package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.compiled.SpecLoader;
import dev.dungeonlab.dungeoneer.core.compiled.Vocabulary;

import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/** Discovers and loads canonical `.dspec` resources bundled in the plugin jar. */
public final class CompiledSpecRegistry {
    private final ClassLoader loader;
    private final Vocabulary vocabulary;

    public CompiledSpecRegistry(ClassLoader loader, Vocabulary vocabulary) {
        this.loader = loader;
        this.vocabulary = vocabulary;
    }

    public LoadedSpec load(String name) {
        if (!name.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("invalid dungeon spec name: " + name);
        }
        return SpecLoader.load(loader, name, vocabulary);
    }

    public List<String> names() {
        Set<String> names = new LinkedHashSet<>();
        try {
            var resources = loader.getResources("dungeons");
            while (resources.hasMoreElements()) {
                URL url = resources.nextElement();
                if ("jar".equals(url.getProtocol())) {
                    JarURLConnection connection = (JarURLConnection) url.openConnection();
                    connection.setUseCaches(false);
                    try (JarFile jar = connection.getJarFile()) {
                        jar.stream().map(JarEntry::getName)
                                .filter(entry -> entry.startsWith("dungeons/") && entry.endsWith(".dspec"))
                                .map(this::nameOf)
                                .forEach(names::add);
                    }
                } else if ("file".equals(url.getProtocol())) {
                    try (Stream<Path> files = Files.list(Path.of(URI.create(url.toString())))) {
                        files.filter(path -> path.getFileName().toString().endsWith(".dspec"))
                                .map(path -> nameOf("dungeons/" + path.getFileName()))
                                .forEach(names::add);
                    }
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("failed to enumerate compiled dungeon specs", exception);
        }
        return names.stream().sorted(Comparator.naturalOrder()).toList();
    }

    private String nameOf(String entry) {
        String file = entry.substring(entry.lastIndexOf('/') + 1);
        return file.substring(0, file.length() - ".dspec".length());
    }
}
