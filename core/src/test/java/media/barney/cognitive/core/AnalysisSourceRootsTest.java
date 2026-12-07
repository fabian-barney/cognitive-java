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

        assertTrue(AnalysisSourceRoots.isNestedFolderScannedByDefault(root, root.resolve("module-a/nested")));
    }

    @Test
    void analysisRootIsNotANestedFolderOfItself() throws Exception {
        Path root = Files.createDirectories(tempDir.resolve("root"));

        assertFalse(AnalysisSourceRoots.isNestedFolderScannedByDefault(root, root));
        assertFalse(AnalysisSourceRoots.isNestedFolderScannedByDefault(root, root.resolve("module-a/..")));
    }

    @Test
    void defaultScanDoesNotReachFoldersOutsideTheRoot() {
        Path root = tempDir.resolve("root");

        assertFalse(AnalysisSourceRoots.isNestedFolderScannedByDefault(root, tempDir.resolve("other/module-a")));
    }

    @Test
    void defaultScanDoesNotReachFoldersBelowSkippedFolders() {
        Path buildFolder = tempDir.resolve("build");

        assertFalse(AnalysisSourceRoots.isNestedFolderScannedByDefault(tempDir, buildFolder.resolve("tool")));
        assertFalse(AnalysisSourceRoots.isNestedFolderScannedByDefault(tempDir, tempDir.resolve("module/target/generated")));
        assertTrue(AnalysisSourceRoots.isNestedFolderScannedByDefault(buildFolder, buildFolder.resolve("tool")));
    }

    @Test
    void defaultScanComparesExistingFoldersByRealPath() throws Exception {
        Path root = Files.createDirectories(tempDir.resolve("root"));
        Path inside = Files.createDirectories(root.resolve("real-module"));
        Path outside = Files.createDirectories(tempDir.resolve("outside/real-module"));
        Path rootAlias = tempDir.resolve("root-alias");
        Path linkedInside = root.resolve("linked-inside");
        Path linkedOutside = root.resolve("linked-outside");
        try {
            Files.createSymbolicLink(rootAlias, root);
            Files.createSymbolicLink(linkedInside, inside);
            Files.createSymbolicLink(linkedOutside, outside);
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException exception) {
            Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
        }

        assertTrue(AnalysisSourceRoots.isNestedFolderScannedByDefault(rootAlias, inside));
        assertTrue(AnalysisSourceRoots.isNestedFolderScannedByDefault(root, linkedInside));
        assertFalse(AnalysisSourceRoots.isNestedFolderScannedByDefault(root, linkedOutside));
        assertFalse(AnalysisSourceRoots.isNestedFolderScannedByDefault(root, linkedOutside.resolve("missing")));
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
