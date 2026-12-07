package media.barney.cognitive.core;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;

public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        try {
            System.exit(run(args, Path.of(".").toAbsolutePath().normalize(), System.out, System.err));
        } catch (Exception ex) {
            ex.printStackTrace(System.err);
            System.exit(3);
        }
    }

    public static int run(String[] args, Path projectRoot, PrintStream out, PrintStream err) throws Exception {
        return new CliApplication(projectRoot, out, err).execute(args);
    }

    /**
     * Returns whether an analysis of {@code analysisRoot} without configured source roots scans {@code directory}, a
     * folder strictly inside it. It does not when {@code directory} is {@code analysisRoot} itself or lies outside it,
     * or when the default scan skips a folder on the way, such as {@code build} or {@code target}.
     * Folders are compared by their real paths, so different spellings of one folder match, and a folder reached
     * through a symbolic link counts by where it really is.
     */
    public static boolean scansNestedFolderByDefault(Path analysisRoot, Path directory) {
        return AnalysisSourceRoots.isNestedFolderScannedByDefault(analysisRoot, directory);
    }

    static String usage() {
        return """
                Usage:
                  cognitive-java            Analyze all Java files under any nested src/main/java tree
                  cognitive-java --changed  Analyze changed Java files under any nested src/main/java tree
                  cognitive-java <path...>  Analyze files, or for directory args analyze nested src/main/java trees under each path
                  cognitive-java --help     Print this help message

                Options:
                  --format <toon|json|text|junit|none>
                  --agent
                  --failures-only[=true|false]
                  --omit-redundancy[=true|false]
                  --source-root <path>
                  --exclude <glob>
                  --exclude-class <regex>
                  --exclude-annotation <name>
                  --use-default-exclusions[=true|false]
                  --output <path>
                  --junit-report <path>
                  --threshold <integer>

                Exit codes:
                  0  Analysis completed and threshold respected
                  1  Parse or configuration error
                  2  Cognitive Complexity threshold exceeded
                  3  Unexpected internal error
                """;
    }

    static int maxCognitiveComplexity(List<MethodMetrics> metrics) {
        int max = 0;
        for (MethodMetrics metric : metrics) {
            max = Math.max(max, metric.cognitiveComplexity());
        }
        return max;
    }
}
