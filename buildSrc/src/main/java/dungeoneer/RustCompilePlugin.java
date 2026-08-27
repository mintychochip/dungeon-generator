package dungeoneer;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.tasks.Exec;
import org.gradle.api.tasks.TaskProvider;

import java.io.File;

/**
 * Wires the dungeoneer Rust compiler into the build. Adds a
 * {@code compileDungeonSpecs} task and chains it before {@code processResources}
 * via {@code processResources.from(...)}, so compiled {@code .dspec} files land
 * in the jar under {@code dungeons/}.
 *
 * Requires {@code cargo} on PATH (build-time only; servers never run Rust).
 */
public class RustCompilePlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        File defsDir = project.getRootProject().file(
                "dungeon-plugin/src/main/resources/dungeons-src");
        File outDir = project.getLayout().getBuildDirectory()
                .dir("generated-resources/dungeons").get().getAsFile();
        String cargo = project.getProviders().environmentVariable("CARGO")
                .orElse("cargo").get();

        TaskProvider<Exec> compileTask = project.getTasks().register("compileDungeonSpecs", Exec.class, task -> {
            task.setGroup("build");
            task.setDescription("Runs the Rust dungeon compiler over resource definitions, emitting canonical .dspec files");
            task.workingDir(project.getRootProject().getProjectDir());
            task.commandLine(
                    cargo, "run", "--locked", "--release", "--manifest-path",
                    project.getRootProject().file("dungeon-compiler/Cargo.toml").getAbsolutePath(),
                    defsDir.getAbsolutePath(), "-o", outDir.getAbsolutePath());
            task.getInputs().files(project.fileTree(defsDir, tree -> tree.include("*.json")));
            task.getInputs().file(project.getRootProject().file("vocab.json"));
            task.getInputs().file(project.getRootProject().file("dungeon-compiler/Cargo.toml"));
            task.getInputs().file(project.getRootProject().file("dungeon-compiler/Cargo.lock"));
            task.getInputs().dir(project.getRootProject().file("dungeon-compiler/src"));
            task.getOutputs().dir(outDir);
            task.doFirst(ignored -> project.delete(outDir));
        });

        project.getTasks().named("processResources", org.gradle.language.jvm.tasks.ProcessResources.class, task -> {
            task.dependsOn(compileTask);
            task.exclude("dungeons-src/**");
            task.from(outDir, spec -> spec.into("dungeons"));
        });
    }
}
