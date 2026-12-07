package media.barney.cognitive.maven;

import media.barney.cognitive.core.Main;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

@Mojo(name = "check", defaultPhase = LifecyclePhase.VERIFY, aggregator = true, threadSafe = true)
public final class CognitiveJavaCheckMojo extends AbstractMojo {

    private static final Set<String> VALID_FORMATS = Set.of("toon", "json", "text", "junit", "none");
    /** Real project folders per build, so that each folder touches the file system once rather than once per pair. */
    private static final Map<MavenSession, Map<Path, Path>> REAL_FOLDERS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private final CognitiveJavaRunner runner;

    @Parameter(defaultValue = "${session}", readonly = true, required = true)
    private @Nullable MavenSession session;

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private @Nullable MavenProject project;

    @Parameter(defaultValue = "${mojoExecution}", readonly = true, required = true)
    private @Nullable MojoExecution mojoExecution;

    @Parameter(property = "cognitiveJava.format", defaultValue = "none")
    private String format = "none";

    @Parameter(property = "cognitiveJava.agent", defaultValue = "false")
    private boolean agent;

    @Parameter(property = "cognitiveJava.failuresOnly")
    private @Nullable String failuresOnly;

    @Parameter(property = "cognitiveJava.omitRedundancy")
    private @Nullable String omitRedundancy;

    @Parameter(property = "cognitiveJava.output")
    private @Nullable File output;

    @Parameter(property = "cognitiveJava.junit", defaultValue = "true")
    private String junit = "true";

    @Parameter(property = "cognitiveJava.junitReport")
    private @Nullable File junitReport;

    @Parameter(property = "cognitiveJava.threshold", defaultValue = "8")
    private String threshold = "8";

    @Parameter
    private List<String> sourceRoots = new ArrayList<>();

    @Parameter(property = "cognitiveJava.sourceRoots")
    private @Nullable String sourceRootsProperty;

    @Parameter
    private List<String> excludes = new ArrayList<>();

    @Parameter(property = "cognitiveJava.excludes")
    private @Nullable String excludesProperty;

    @Parameter
    private List<String> excludeClasses = new ArrayList<>();

    @Parameter(property = "cognitiveJava.excludeClasses")
    private @Nullable String excludeClassesProperty;

    @Parameter
    private List<String> excludeAnnotations = new ArrayList<>();

    @Parameter(property = "cognitiveJava.excludeAnnotations")
    private @Nullable String excludeAnnotationsProperty;

    @Parameter(property = "cognitiveJava.useDefaultExclusions", defaultValue = "true")
    private boolean useDefaultExclusions = true;

    public CognitiveJavaCheckMojo() {
        this(Main::run);
    }

    CognitiveJavaCheckMojo(CognitiveJavaRunner runner) {
        this.runner = Objects.requireNonNull(runner, "runner");
    }

    /**
     * Analyzes the folder of the current project unless an enclosing project of the same build runs this goal in the
     * same phase and its analysis scans this folder. A root build therefore analyzes the root folder once, while a
     * build that selects modules, for example with {@code -pl}, analyzes each selected top-most module folder on its
     * own.
     */
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        MavenProject project = project();
        Optional<MavenProject> coveringProject = coveringProject(project);
        if (coveringProject.isPresent()) {
            MavenProject covering = coveringProject.get();
            getLog().info("Skipping cognitive-java check for " + project.getArtifactId() + ": "
                    + covering.getArtifactId() + " analyzes " + basedir(covering) + " in this build");
            return;
        }
        runCheck(basedir(project));
    }

    private Optional<MavenProject> coveringProject(MavenProject project) {
        MojoExecution execution = mojoExecution();
        if (execution.getSource() == MojoExecution.Source.CLI) {
            return Optional.empty();
        }
        String defaultPhase = execution.getMojoDescriptor().getPhase();
        String phase = phaseOrDefault(execution.getLifecyclePhase(), defaultPhase);
        Path folder = realFolder(project);
        return reactorProjects().stream()
                .filter(candidate -> runsGoalInPhase(candidate, execution, phase, defaultPhase))
                .filter(candidate -> Main.scansNestedFolderByDefault(realFolder(candidate), folder))
                .min(Comparator.comparingInt(candidate -> realFolder(candidate).getNameCount()));
    }

    private Path realFolder(MavenProject project) {
        return REAL_FOLDERS.computeIfAbsent(session(), key -> new ConcurrentHashMap<>())
                .computeIfAbsent(basedir(project), Main::realFolder);
    }

    private static boolean runsGoalInPhase(
            MavenProject candidate,
            MojoExecution execution,
            String phase,
            String defaultPhase
    ) {
        return candidate.getBuildPlugins().stream()
                .filter(plugin -> isSamePlugin(plugin, execution))
                .flatMap(plugin -> plugin.getExecutions().stream())
                .anyMatch(pluginExecution -> pluginExecution.getGoals().contains(execution.getGoal())
                        && phase.equals(phaseOrDefault(pluginExecution.getPhase(), defaultPhase)));
    }

    private static boolean isSamePlugin(Plugin plugin, MojoExecution execution) {
        return Objects.equals(plugin.getGroupId(), execution.getGroupId())
                && Objects.equals(plugin.getArtifactId(), execution.getArtifactId());
    }

    private static String phaseOrDefault(@Nullable String phase, String defaultPhase) {
        return phase == null ? defaultPhase : phase;
    }

    private List<MavenProject> reactorProjects() {
        return Objects.requireNonNullElse(session().getProjects(), List.of());
    }

    private static Path basedir(MavenProject project) {
        return project.getBasedir().toPath().toAbsolutePath().normalize();
    }

    private void runCheck(Path executionRoot) throws MojoExecutionException, MojoFailureException {
        try {
            String[] args = reportArgs(executionRoot);
            getLog().info("Analyzing " + executionRoot + " with cognitive-java");
            try (var out = MavenLoggingPrintStreams.standardOut(getLog());
                 var err = MavenLoggingPrintStreams.standardErr(getLog())) {
                int exit = runner.run(args, executionRoot, out, err);
                handleExitCode(exit);
            }
        } catch (MojoFailureException | MojoExecutionException ex) {
            throw ex;
        } catch (IllegalArgumentException ex) {
            throw new MojoExecutionException(ex.getMessage(), ex);
        } catch (Exception ex) {
            throw new MojoExecutionException("Failed to execute cognitive-java", ex);
        }
    }

    private String[] reportArgs(Path executionRoot) {
        List<String> args = new ArrayList<>();
        args.add("--format");
        args.add(validatedFormat());
        if (agent) {
            args.add("--agent");
        }
        addOptionalBooleanArgument(args, "--failures-only", failuresOnly);
        addOptionalBooleanArgument(args, "--omit-redundancy", omitRedundancy);
        addRepeated(args, "--source-root", sourceRootsProperty, sourceRoots);
        addRepeated(args, "--exclude", excludesProperty, excludes);
        addRepeated(args, "--exclude-class", excludeClassesProperty, excludeClasses);
        addRepeated(args, "--exclude-annotation", excludeAnnotationsProperty, excludeAnnotations);
        if (!useDefaultExclusions) {
            args.add("--use-default-exclusions=false");
        }
        if (output != null) {
            args.add("--output");
            args.add(configuredPath(executionRoot, output).toString());
        }
        args.add("--threshold");
        args.add(threshold);
        if (junitEnabled()) {
            args.add("--junit-report");
            args.add(junitReportPath(executionRoot).toString());
        }
        return args.toArray(String[]::new);
    }

    private boolean junitEnabled() {
        return switch (junit) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException("cognitiveJava.junit must be true or false");
        };
    }

    private String validatedFormat() {
        String trimmed = format.trim();
        if (!format.equals(trimmed) || !VALID_FORMATS.contains(trimmed)) {
            throw new IllegalArgumentException("cognitiveJava.format must be one of: toon, json, text, junit, none");
        }
        return trimmed;
    }

    private static void addOptionalBooleanArgument(List<String> args, String option, @Nullable String value) {
        if (value == null) {
            return;
        }
        args.add(option + "=" + value);
    }

    private static void addRepeated(List<String> args, String option, @Nullable String propertyValue, List<String> values) {
        for (String value : configuredValues(propertyValue, values)) {
            args.add(option);
            args.add(value);
        }
    }

    private static List<String> configuredValues(@Nullable String propertyValue, List<String> values) {
        List<String> configured = new ArrayList<>();
        configured.addAll(commaSeparatedPropertyValues(propertyValue));
        configured.addAll(configuredListValues(values));
        return configured;
    }

    private static List<String> commaSeparatedPropertyValues(@Nullable String propertyValue) {
        if (propertyValue == null) {
            return List.of();
        }
        return splitEscapedCommaValues(propertyValue).stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private static List<String> splitEscapedCommaValues(String propertyValue) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < propertyValue.length(); index++) {
            char character = propertyValue.charAt(index);
            if (isEscapedComma(propertyValue, index)) {
                current.append(',');
                index++;
                continue;
            }
            if (character == ',') {
                values.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(character);
        }
        values.add(current.toString());
        return values;
    }

    private static boolean isEscapedComma(String propertyValue, int index) {
        return propertyValue.charAt(index) == '\\'
                && index + 1 < propertyValue.length()
                && propertyValue.charAt(index + 1) == ',';
    }

    private static List<String> configuredListValues(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private Path junitReportPath(Path executionRoot) {
        File configured = junitReport;
        if (configured != null) {
            return configuredPath(executionRoot, configured);
        }
        return executionRoot.resolve("target/cognitive-java/TEST-cognitive-java.xml").normalize();
    }

    private static Path configuredPath(Path executionRoot, File configured) {
        Path path = configured.toPath().normalize();
        return path.isAbsolute() ? path : executionRoot.resolve(path).normalize();
    }

    private static void handleExitCode(int exit) throws MojoExecutionException, MojoFailureException {
        if (exit == 2) {
            throw new MojoFailureException("cognitive-java threshold exceeded");
        }
        if (exit != 0) {
            throw new MojoExecutionException("cognitive-java check failed with exit " + exit);
        }
    }

    private MavenSession session() {
        return Objects.requireNonNull(session, "Maven session must be injected");
    }

    private MavenProject project() {
        return Objects.requireNonNull(project, "Maven project must be injected");
    }

    private MojoExecution mojoExecution() {
        return Objects.requireNonNull(mojoExecution, "Maven mojo execution must be injected");
    }

    @FunctionalInterface
    interface CognitiveJavaRunner {
        int run(String[] args, Path projectRoot, PrintStream out, PrintStream err) throws Exception;
    }
}
