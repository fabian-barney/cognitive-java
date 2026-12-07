package media.barney.cognitive.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalysisSourceRootsTest {

    @TempDir
    Path tempDir;

    @Test
    void defaultScanReachesNestedFolders() {
        Path root = tempDir.resolve("root");

        assertTrue(scansNested(root, root.resolve("module-a/nested")));
    }

    @Test
    void analysisRootIsNotANestedFolderOfItself() throws Exception {
        Path root = Files.createDirectories(tempDir.resolve("root"));

        assertFalse(scansNested(root, root));
        assertFalse(scansNested(root, root.resolve("module-a/..")));
    }

    @Test
    void defaultScanDoesNotReachFoldersOutsideTheRoot() {
        Path root = tempDir.resolve("root");

        assertFalse(scansNested(root, tempDir.resolve("other/module-a")));
    }

    @Test
    void defaultScanDoesNotReachFoldersBelowSkippedFolders() {
        Path buildFolder = tempDir.resolve("build");

        assertFalse(scansNested(tempDir, buildFolder.resolve("tool")));
        assertFalse(scansNested(tempDir, tempDir.resolve("module/target/generated")));
        assertTrue(scansNested(buildFolder, buildFolder.resolve("tool")));
    }

    @Test
    void realFolderKeepsMissingFoldersBelowTheirRealExistingPrefix() throws Exception {
        Path root = Files.createDirectories(tempDir.resolve("root"));

        assertEquals(root.toRealPath().resolve("missing/module"),
                AnalysisSourceRoots.realFolder(root.resolve("missing/./module")));
    }

    @Test
    void defaultScanComparesFoldersByRealPath() throws Exception {
        Path root = Files.createDirectories(tempDir.resolve("root"));
        Path inside = Files.createDirectories(root.resolve("real-module"));
        Path generated = Files.createDirectories(root.resolve("target/generated"));
        Path outside = Files.createDirectories(tempDir.resolve("outside/real-module"));
        Path rootAlias = tempDir.resolve("root-alias");
        Path linkedInside = root.resolve("linked-inside");
        Path linkedGenerated = root.resolve("linked-generated");
        Path linkedOutside = root.resolve("linked-outside");
        try {
            Files.createSymbolicLink(rootAlias, root);
            Files.createSymbolicLink(linkedInside, inside);
            Files.createSymbolicLink(linkedGenerated, generated);
            Files.createSymbolicLink(linkedOutside, outside);
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException exception) {
            Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
        }

        assertEquals(AnalysisSourceRoots.realFolder(root), AnalysisSourceRoots.realFolder(rootAlias));
        assertFalse(scansNested(root, rootAlias));
        assertFalse(scansNested(rootAlias, root));
        assertTrue(scansNested(rootAlias, inside));
        assertTrue(scansNested(root, linkedInside));
        assertFalse(scansNested(root, linkedGenerated));
        assertFalse(scansNested(root, linkedOutside));
        assertFalse(scansNested(root, linkedOutside.resolve("missing")));
    }

    private static boolean scansNested(Path analysisRoot, Path folder) {
        return AnalysisSourceRoots.isNestedFolderScannedByDefault(
                AnalysisSourceRoots.realFolder(analysisRoot), AnalysisSourceRoots.realFolder(folder));
    }

    @Test
    void rejectsConfiguredSourceRootsThatAreSymbolicLinks() throws Exception {
        Path sourceRoot = tempDir.resolve("src/custom/java");
        Files.createDirectories(sourceRoot);
        Path link = tempDir.resolve("linked-source-root");
        try {
            Files.createSymbolicLink(link, sourceRoot);
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException exception) {
            Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
        }

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> AnalysisSourceRoots.resolveConfiguredSourceRoots(tempDir, List.of("linked-source-root")));

        assertTrue(Objects.requireNonNull(error.getMessage()).contains("must not point to or traverse a symlink"));
    }

    @Test
    void rejectsConfiguredSourceRootsThatTraverseSymlinkSegments() throws Exception {
        Path realParent = tempDir.resolve("real-parent/src/custom/java");
        Files.createDirectories(realParent);
        Path linkParent = tempDir.resolve("linked-parent");
        try {
            Files.createSymbolicLink(linkParent, tempDir.resolve("real-parent"));
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException exception) {
            Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
        }

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> AnalysisSourceRoots.resolveConfiguredSourceRoots(tempDir, List.of("linked-parent/src/custom/java")));

        assertTrue(Objects.requireNonNull(error.getMessage()).contains("must not point to or traverse a symlink"));
    }

    @Test
    void rejectsBlankExplicitPathsWithExplicitPathMessage() throws Exception {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> AnalysisSourceRoots.resolveExplicitPath(tempDir, "   "));

        assertEquals("Path must not be blank", error.getMessage());
    }
}
