package media.barney.cognitive.maven;

import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Build;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.MojoDescriptor;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugin.logging.Log;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CognitiveJavaCheckMojoTest {

    private static final String PLUGIN_GROUP_ID = "media.barney";
    private static final String PLUGIN_ARTIFACT_ID = "cognitive-java-maven-plugin";

    @TempDir
    Path tempDir;

    @Test
    void rootBuildAnalyzesRootFolderOnceAndModulesDefer() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        Path moduleB = root.resolve("module-b");
        MavenProject rootProject = project(root, "root", binding(null));
        MavenProject moduleAProject = project(moduleA, "module-a", binding(null));
        MavenProject moduleBProject = project(moduleB, "module-b", binding(null));
        List<MavenProject> reactor = List.of(rootProject, moduleAProject, moduleBProject);

        RecordingRunner rootRunner = execute(reactor, rootProject, lifecycleExecution("verify"));
        RecordingLog moduleALog = new RecordingLog();
        RecordingRunner moduleARunner = execute(reactor, moduleAProject, lifecycleExecution("verify"), moduleALog);
        RecordingRunner moduleBRunner = execute(reactor, moduleBProject, lifecycleExecution("verify"));

        assertTrue(rootRunner.invoked);
        assertEquals(root, rootRunner.projectRoot);
        assertFalse(moduleARunner.invoked);
        assertFalse(moduleBRunner.invoked);
        assertEquals(List.of("Skipping cognitive-java check for module-a: root analyzes " + root + " in this build"),
                moduleALog.infoMessages);
    }

    @Test
    void selectedModuleAnalyzesItsOwnFolderWhenRootIsNotInTheBuild() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        MavenProject moduleAProject = project(moduleA, "module-a", binding(null));

        RecordingRunner runner = execute(List.of(moduleAProject), moduleAProject, lifecycleExecution("verify"));

        assertTrue(runner.invoked);
        assertEquals(moduleA, runner.projectRoot);
        assertEquals(moduleA.resolve("target/cognitive-java/TEST-cognitive-java.xml").toString(),
                runner.args[runner.args.length - 1]);
    }

    @Test
    void analysisRootIgnoresMultiModuleProjectDirectory() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        MavenProject moduleAProject = project(moduleA, "module-a", binding(null));

        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bind(mojo, List.of(moduleAProject), moduleAProject, root, lifecycleExecution("verify"));
        mojo.execute();

        assertEquals(moduleA, runner.projectRoot);
    }

    @Test
    void selectedSiblingModulesAnalyzeTheirOwnFolders() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        Path moduleB = root.resolve("module-b");
        MavenProject moduleAProject = project(moduleA, "module-a", binding(null));
        MavenProject moduleBProject = project(moduleB, "module-b", binding(null));
        List<MavenProject> reactor = List.of(moduleAProject, moduleBProject);

        RecordingRunner moduleARunner = execute(reactor, moduleAProject, lifecycleExecution("verify"));
        RecordingRunner moduleBRunner = execute(reactor, moduleBProject, lifecycleExecution("verify"));

        assertEquals(moduleA, moduleARunner.projectRoot);
        assertEquals(moduleB, moduleBRunner.projectRoot);
    }

    @Test
    void enclosingProjectWithoutBindingDoesNotCoverModule() throws Exception {
        Path root = tempDir.resolve("root");
        Path backend = root.resolve("backend");
        MavenProject rootProject = project(root, "root");
        MavenProject backendProject = project(backend, "backend", binding(null));

        RecordingRunner runner = execute(List.of(rootProject, backendProject), backendProject, lifecycleExecution("verify"));

        assertEquals(backend, runner.projectRoot);
    }

    @Test
    void enclosingProjectDoesNotCoverModuleBelowAFolderItsAnalysisSkips() throws Exception {
        Path root = tempDir.resolve("root");
        Path tool = root.resolve("build/tool");
        MavenProject rootProject = project(root, "root", binding(null));
        MavenProject toolProject = project(tool, "tool", binding(null));

        RecordingRunner runner = execute(List.of(rootProject, toolProject), toolProject, lifecycleExecution("verify"));

        assertEquals(tool, runner.projectRoot);
    }

    @Test
    void projectsSharingAFolderDoNotCoverEachOther() throws Exception {
        Path root = Files.createDirectories(tempDir.resolve("root"));
        MavenProject first = project(root, "first", binding(null));
        MavenProject second = project(root.resolve("module-a/.."), "second", binding(null));
        List<MavenProject> reactor = List.of(first, second);

        RecordingRunner firstRunner = execute(reactor, first, lifecycleExecution("verify"));
        RecordingRunner secondRunner = execute(reactor, second, lifecycleExecution("verify"));

        assertEquals(root, firstRunner.projectRoot);
        assertEquals(root, secondRunner.projectRoot);
    }

    @Test
    void enclosingProjectBindingAnotherPhaseDoesNotCoverModule() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        MavenProject rootProject = project(root, "root", binding("validate"));
        MavenProject moduleAProject = project(moduleA, "module-a", binding(null));

        RecordingRunner runner = execute(List.of(rootProject, moduleAProject), moduleAProject, lifecycleExecution(null));

        assertEquals(moduleA, runner.projectRoot);
    }

    @Test
    void enclosingProjectBindingTheSameExplicitPhaseCoversModule() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        MavenProject rootProject = project(root, "root", binding("validate"));
        MavenProject moduleAProject = project(moduleA, "module-a", binding("validate"));

        RecordingRunner runner = execute(List.of(rootProject, moduleAProject), moduleAProject,
                lifecycleExecution("validate"));

        assertFalse(runner.invoked);
    }

    @Test
    void enclosingProjectBindingOtherGoalsOrPluginsDoesNotCoverModule() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        Plugin otherPlugin = plugin("media.barney", "crap-java-maven-plugin", execution(null, "check"));
        Plugin otherGoal = plugin(PLUGIN_GROUP_ID, PLUGIN_ARTIFACT_ID, execution(null, "help"));
        MavenProject rootProject = project(root, "root", otherPlugin, otherGoal);
        MavenProject moduleAProject = project(moduleA, "module-a", binding(null));

        RecordingRunner runner = execute(List.of(rootProject, moduleAProject), moduleAProject, lifecycleExecution("verify"));

        assertEquals(moduleA, runner.projectRoot);
    }

    @Test
    void nestedModuleNamesTopMostCoveringProject() throws Exception {
        Path root = tempDir.resolve("root");
        Path parent = root.resolve("parent");
        Path child = parent.resolve("child");
        MavenProject rootProject = project(root, "root", binding(null));
        MavenProject parentProject = project(parent, "parent", binding(null));
        MavenProject childProject = project(child, "child", binding(null));
        RecordingLog log = new RecordingLog();

        RecordingRunner runner = execute(List.of(childProject, parentProject, rootProject), childProject,
                lifecycleExecution("verify"), log);

        assertFalse(runner.invoked);
        assertEquals(List.of("Skipping cognitive-java check for child: root analyzes " + root + " in this build"),
                log.infoMessages);
    }

    @Test
    void commandLineInvocationAnalyzesTheProjectItRunsIn() throws Exception {
        Path root = tempDir.resolve("root");
        Path moduleA = root.resolve("module-a");
        MavenProject rootProject = project(root, "root", binding(null));
        MavenProject moduleAProject = project(moduleA, "module-a", binding(null));

        RecordingRunner runner = execute(List.of(rootProject, moduleAProject), moduleAProject, commandLineExecution());

        assertEquals(moduleA, runner.projectRoot);
    }

    @Test
    void usesDefaultReportConfiguration() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);

        mojo.execute();

        assertTrue(runner.invoked);
        assertEquals(root, runner.projectRoot);
        assertEquals(List.of(
                "--format",
                "none",
                "--threshold",
                "8",
                "--junit-report",
                root.resolve("target/cognitive-java/TEST-cognitive-java.xml").toString()
        ), List.of(runner.args));
    }

    @Test
    void usesConfiguredReportControls() throws Exception {
        Path root = tempDir.resolve("root");
        Path output = root.resolve("target/cognitive-java/report.json");

        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);
        setField(mojo, "format", "json");
        setField(mojo, "agent", true);
        setField(mojo, "failuresOnly", "false");
        setField(mojo, "omitRedundancy", "true");
        setField(mojo, "output", output.toFile());
        setField(mojo, "junitReport", root.resolve("target/cognitive-java/custom-junit.xml").toFile());
        setField(mojo, "threshold", "15");

        mojo.execute();

        assertEquals(List.of(
                "--format",
                "json",
                "--agent",
                "--failures-only=false",
                "--omit-redundancy=true",
                "--output",
                output.toString(),
                "--threshold",
                "15",
                "--junit-report",
                root.resolve("target/cognitive-java/custom-junit.xml").toString()
        ), List.of(runner.args));
    }

    @Test
    void usesConfiguredExclusionControls() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);
        setField(mojo, "excludesProperty", "module-a/**, module-b/**");
        setField(mojo, "excludes", List.of("**/custom/**"));
        setField(mojo, "excludeClassesProperty", ".*MapperImpl$, demo.Name{1\\,3}$, demo.\\d+$, trailing\\");
        setField(mojo, "excludeClasses", List.of("demo.Other{1,3}$"));
        setField(mojo, "excludeAnnotationsProperty", "Generated");
        setField(mojo, "excludeAnnotations", List.of("com.acme.Generated"));
        setField(mojo, "useDefaultExclusions", false);

        mojo.execute();

        assertEquals(List.of(
                "--format",
                "none",
                "--exclude",
                "module-a/**",
                "--exclude",
                "module-b/**",
                "--exclude",
                "**/custom/**",
                "--exclude-class",
                ".*MapperImpl$",
                "--exclude-class",
                "demo.Name{1,3}$",
                "--exclude-class",
                "demo.\\d+$",
                "--exclude-class",
                "trailing\\",
                "--exclude-class",
                "demo.Other{1,3}$",
                "--exclude-annotation",
                "Generated",
                "--exclude-annotation",
                "com.acme.Generated",
                "--use-default-exclusions=false",
                "--threshold",
                "8",
                "--junit-report",
                root.resolve("target/cognitive-java/TEST-cognitive-java.xml").toString()
        ), List.of(runner.args));
    }

    @Test
    void usesConfiguredSourceRoots() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root.resolve("src/custom/java"));
        Files.createDirectories(root.resolve("module-a/generated/java"));

        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);
        setField(mojo, "sourceRootsProperty", "src/custom/java");
        setField(mojo, "sourceRoots", List.of("module-a/generated/java"));

        mojo.execute();

        assertEquals(List.of(
                "--format",
                "none",
                "--source-root",
                "src/custom/java",
                "--source-root",
                "module-a/generated/java",
                "--threshold",
                "8",
                "--junit-report",
                root.resolve("target/cognitive-java/TEST-cognitive-java.xml").toString()
        ), List.of(runner.args));
    }

    @Test
    void disablesJunitReport() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);
        setField(mojo, "junit", "false");

        mojo.execute();

        assertEquals(List.of("--format", "none", "--threshold", "8"), List.of(runner.args));
    }

    @Test
    void resolvesConfiguredRelativeReportPathsAgainstExecutionRoot() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);
        setField(mojo, "output", Path.of("target/cognitive-java/report.json").toFile());
        setField(mojo, "junitReport", Path.of("target/cognitive-java/custom-junit.xml").toFile());

        mojo.execute();

        assertEquals(List.of(
                "--format",
                "none",
                "--output",
                root.resolve("target/cognitive-java/report.json").toString(),
                "--threshold",
                "8",
                "--junit-report",
                root.resolve("target/cognitive-java/custom-junit.xml").toString()
        ), List.of(runner.args));
    }

    @Test
    void loggerStreamsCarryUserVisibleOutputWithoutWritingDirectlyToSystemStreams() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        runner.stdoutLine = "primary report";
        runner.stderrLine = "diagnostic";
        RecordingLog log = new RecordingLog();
        CognitiveJavaCheckMojo mojo = mojo(runner, log);
        bindSingleProject(mojo, root);

        ByteArrayOutputStream systemOut = new ByteArrayOutputStream();
        ByteArrayOutputStream systemErr = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        try {
            System.setOut(new PrintStream(systemOut, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(systemErr, true, StandardCharsets.UTF_8));
            mojo.execute();
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }

        assertEquals(List.of("Analyzing " + root + " with cognitive-java", "primary report"), log.infoMessages);
        assertEquals(List.of("diagnostic"), log.warnMessages);
        assertEquals("", utf8(systemOut));
        assertEquals("", utf8(systemErr));
    }

    @Test
    void exitCodeTwoFailsTheBuild() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        runner.exitCode = 2;
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);

        MojoFailureException ex = assertThrows(MojoFailureException.class, mojo::execute);

        assertEquals("cognitive-java threshold exceeded", ex.getMessage());
    }

    @Test
    void nonZeroExitCodeRaisesExecutionError() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        runner.exitCode = 1;
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);

        MojoExecutionException ex = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals("cognitive-java check failed with exit 1", ex.getMessage());
    }

    @Test
    void invalidJunitPropertyFailsWithUsefulMessage() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        CognitiveJavaCheckMojo mojo = mojo(new RecordingRunner());
        bindSingleProject(mojo, root);
        setField(mojo, "junit", "sometimes");

        MojoExecutionException ex = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals("cognitiveJava.junit must be true or false", ex.getMessage());
    }

    @Test
    void invalidFormatIsLoggedAndFailsExecution() throws Exception {
        Path root = writeSimpleSource();

        RecordingLog log = new RecordingLog();
        CognitiveJavaCheckMojo mojo = realMojo(log);
        bindSingleProject(mojo, root);
        setField(mojo, "format", "yaml");

        MojoExecutionException ex = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals("cognitiveJava.format must be one of: toon, json, text, junit, none", ex.getMessage());
        assertTrue(log.warnMessages.isEmpty());
        assertTrue(log.infoMessages.isEmpty());
    }

    @Test
    void invalidThresholdIsLoggedAndFailsExecution() throws Exception {
        Path root = writeSimpleSource();

        RecordingLog log = new RecordingLog();
        CognitiveJavaCheckMojo mojo = realMojo(log);
        bindSingleProject(mojo, root);
        setField(mojo, "threshold", "zero");

        MojoExecutionException ex = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals("cognitive-java check failed with exit 1", ex.getMessage());
        assertTrue(log.warnMessages.stream().anyMatch(message -> message.contains("--threshold requires a positive integer")));
        assertTrue(log.infoMessages.stream().anyMatch(message -> message.contains("Usage:")));
    }

    @Test
    void invalidBooleanPropertyIsLoggedAndFailsExecution() throws Exception {
        Path root = writeSimpleSource();

        RecordingLog log = new RecordingLog();
        CognitiveJavaCheckMojo mojo = realMojo(log);
        bindSingleProject(mojo, root);
        setField(mojo, "failuresOnly", "sometimes");

        MojoExecutionException ex = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals("cognitive-java check failed with exit 1", ex.getMessage());
        assertTrue(log.warnMessages.stream().anyMatch(message -> message.contains("--failures-only requires true or false when assigned")));
        assertTrue(log.infoMessages.stream().anyMatch(message -> message.contains("Usage:")));
    }

    @Test
    void invalidReportPathIsLoggedAndFailsExecution() throws Exception {
        Path root = writeSimpleSource();

        RecordingLog log = new RecordingLog();
        CognitiveJavaCheckMojo mojo = realMojo(log);
        bindSingleProject(mojo, root);
        setField(mojo, "output", Path.of("..", "outside.txt").toFile());

        MojoExecutionException ex = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals("cognitive-java check failed with exit 1", ex.getMessage());
        assertTrue(log.warnMessages.stream().anyMatch(message -> message.contains("--output must stay inside the project root")));
    }

    @Test
    void unexpectedExceptionsAreWrapped() throws Exception {
        Path root = tempDir.resolve("root");
        Files.createDirectories(root);

        RecordingRunner runner = new RecordingRunner();
        runner.failure = new IllegalStateException("boom");
        CognitiveJavaCheckMojo mojo = mojo(runner);
        bindSingleProject(mojo, root);

        MojoExecutionException ex = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals("Failed to execute cognitive-java", ex.getMessage());
        assertInstanceOf(IllegalStateException.class, ex.getCause());
    }

    private Path writeSimpleSource() throws Exception {
        Path root = tempDir.resolve("root");
        Path sourceRoot = root.resolve("src/main/java/demo");
        Files.createDirectories(sourceRoot);
        Files.writeString(sourceRoot.resolve("Sample.java"), """
                package demo;

                class Sample {
                    int alpha(boolean value) {
                        if (value) {
                            return 1;
                        }
                        return 0;
                    }
                }
                """);
        return root;
    }

    private static MavenSession session(List<MavenProject> projects, @Nullable Path multiModuleRoot) {
        DefaultMavenExecutionRequest request = new DefaultMavenExecutionRequest();
        request.setMultiModuleProjectDirectory(multiModuleRoot == null ? null : multiModuleRoot.toFile());

        List<MavenProject> reactorProjects = new ArrayList<>(projects);
        MavenSession session = new MavenSession(null, request, new DefaultMavenExecutionResult(), reactorProjects);
        session.setProjects(reactorProjects);
        return session;
    }

    private static MavenProject project(Path basedir, String artifactId, Plugin... plugins) {
        MavenProject project = new MavenProject();
        project.setArtifactId(artifactId);
        project.setFile(basedir.resolve("pom.xml").toFile());
        Build build = new Build();
        for (Plugin plugin : plugins) {
            build.addPlugin(plugin);
        }
        project.getModel().setBuild(build);
        return project;
    }

    private static Plugin binding(@Nullable String phase) {
        return plugin(PLUGIN_GROUP_ID, PLUGIN_ARTIFACT_ID, execution(phase, "check"));
    }

    private static Plugin plugin(String groupId, String artifactId, PluginExecution execution) {
        Plugin plugin = new Plugin();
        plugin.setGroupId(groupId);
        plugin.setArtifactId(artifactId);
        plugin.addExecution(execution);
        return plugin;
    }

    private static PluginExecution execution(@Nullable String phase, String goal) {
        PluginExecution execution = new PluginExecution();
        execution.setId("default");
        execution.setPhase(phase);
        execution.setGoals(List.of(goal));
        return execution;
    }

    private static MojoExecution lifecycleExecution(@Nullable String phase) {
        MojoExecution execution = new MojoExecution(checkDescriptor(), "default", MojoExecution.Source.LIFECYCLE);
        execution.setLifecyclePhase(phase);
        return execution;
    }

    private static MojoExecution commandLineExecution() {
        return new MojoExecution(checkDescriptor(), "default-cli", MojoExecution.Source.CLI);
    }

    private static MojoDescriptor checkDescriptor() {
        PluginDescriptor pluginDescriptor = new PluginDescriptor();
        pluginDescriptor.setGroupId(PLUGIN_GROUP_ID);
        pluginDescriptor.setArtifactId(PLUGIN_ARTIFACT_ID);
        MojoDescriptor mojoDescriptor = new MojoDescriptor();
        mojoDescriptor.setGoal("check");
        mojoDescriptor.setPhase("verify");
        mojoDescriptor.setPluginDescriptor(pluginDescriptor);
        return mojoDescriptor;
    }

    private static void bindSingleProject(CognitiveJavaCheckMojo mojo, Path root) throws Exception {
        MavenProject project = project(root, "root", binding(null));
        bind(mojo, List.of(project), project, root, lifecycleExecution("verify"));
    }

    private static void bind(
            CognitiveJavaCheckMojo mojo,
            List<MavenProject> reactor,
            MavenProject project,
            @Nullable Path multiModuleRoot,
            MojoExecution execution
    ) throws Exception {
        setField(mojo, "session", session(reactor, multiModuleRoot));
        setField(mojo, "project", project);
        setField(mojo, "mojoExecution", execution);
    }

    private static RecordingRunner execute(List<MavenProject> reactor, MavenProject project, MojoExecution execution)
            throws Exception {
        return execute(reactor, project, execution, new RecordingLog());
    }

    private static RecordingRunner execute(
            List<MavenProject> reactor,
            MavenProject project,
            MojoExecution execution,
            RecordingLog log
    ) throws Exception {
        RecordingRunner runner = new RecordingRunner();
        CognitiveJavaCheckMojo mojo = mojo(runner, log);
        bind(mojo, reactor, project, null, execution);
        mojo.execute();
        return runner;
    }

    private static void setField(Object target, String name, @Nullable Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static CognitiveJavaCheckMojo mojo(CognitiveJavaCheckMojo.CognitiveJavaRunner runner) {
        return mojo(runner, new RecordingLog());
    }

    private static CognitiveJavaCheckMojo mojo(CognitiveJavaCheckMojo.CognitiveJavaRunner runner, RecordingLog log) {
        CognitiveJavaCheckMojo mojo = new CognitiveJavaCheckMojo(runner);
        mojo.setLog(log);
        return mojo;
    }

    private static CognitiveJavaCheckMojo realMojo(RecordingLog log) {
        CognitiveJavaCheckMojo mojo = new CognitiveJavaCheckMojo();
        mojo.setLog(log);
        return mojo;
    }

    private static String utf8(ByteArrayOutputStream output) {
        return output.toString(StandardCharsets.UTF_8);
    }

    private static final class RecordingRunner implements CognitiveJavaCheckMojo.CognitiveJavaRunner {
        private boolean invoked;
        private String[] args = new String[0];
        private @Nullable Path projectRoot;
        private int exitCode;
        private @Nullable Exception failure;
        private @Nullable String stdoutLine;
        private @Nullable String stderrLine;

        @Override
        public int run(String[] args, Path projectRoot, PrintStream out, PrintStream err) throws Exception {
            invoked = true;
            this.args = args.clone();
            this.projectRoot = projectRoot;
            if (stdoutLine != null) {
                out.println(stdoutLine);
            }
            if (stderrLine != null) {
                err.println(stderrLine);
            }
            if (failure != null) {
                throw failure;
            }
            return exitCode;
        }
    }

    private static final class RecordingLog implements Log {
        private final List<String> debugMessages = new ArrayList<>();
        private final List<String> infoMessages = new ArrayList<>();
        private final List<String> warnMessages = new ArrayList<>();
        private final List<String> errorMessages = new ArrayList<>();

        @Override
        public boolean isDebugEnabled() {
            return true;
        }

        @Override
        public void debug(CharSequence content) {
            debugMessages.add(content.toString());
        }

        @Override
        public void debug(CharSequence content, Throwable error) {
            debug(content);
        }

        @Override
        public void debug(Throwable error) {
            debug(error.toString());
        }

        @Override
        public boolean isInfoEnabled() {
            return true;
        }

        @Override
        public void info(CharSequence content) {
            infoMessages.add(content.toString());
        }

        @Override
        public void info(CharSequence content, Throwable error) {
            info(content);
        }

        @Override
        public void info(Throwable error) {
            info(error.toString());
        }

        @Override
        public boolean isWarnEnabled() {
            return true;
        }

        @Override
        public void warn(CharSequence content) {
            warnMessages.add(content.toString());
        }

        @Override
        public void warn(CharSequence content, Throwable error) {
            warn(content);
        }

        @Override
        public void warn(Throwable error) {
            warn(error.toString());
        }

        @Override
        public boolean isErrorEnabled() {
            return true;
        }

        @Override
        public void error(CharSequence content) {
            errorMessages.add(content.toString());
        }

        @Override
        public void error(CharSequence content, Throwable error) {
            error(content);
        }

        @Override
        public void error(Throwable error) {
            error(error.toString());
        }
    }
}
