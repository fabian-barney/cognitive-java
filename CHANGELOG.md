# Changelog

## Unreleased

## 3.0.2 - 2026-12-23

### Changed

- Carry forward the 3.0.1 maintenance updates, including Jackson 3.3.1, JToon 3.0.2, Error Prone 2.54.0,
  NullAway 0.14.4, the crap-java 2.0.2 gate and Gradle 9.9.4. The Java 21 baseline is unchanged.

### Publishing

- Allow up to 60 minutes for Maven Central to confirm publication after the 3.0.1 timeout (#152).
  Use 3.0.2 for all integrations, including the Gradle plugin.

## 3.0.1 - 2026-12-22

### Changed

- Refresh compatible dependencies (#134, #144), including Jackson 3.3.1, JToon 3.0.2, Error Prone 2.54.0, NullAway
  0.14.4, and the crap-java 2.0.2 gate. The Gradle wrapper moves to 9.9.4 and CI's newest tested Maven to 3.10.3.
- Reduce repeated downloads from Maven Central in CI. Only one job writes to each Maven cache key (#146).
  CI also caches Gradle plugin dependencies for reuse in offline builds (#148).

### Publishing

- Maven Central received the core, CLI and Maven plugin artifacts, but the workflow timed out waiting for
  confirmation. It stopped before publishing the Gradle plugin, GitHub downloads or attestations.
  The signed `v3.0.1` tag and GitHub draft remain as a record of the partial release (#150).

## 3.0.0 - 2026-12-12

### Breaking changes

- The Maven plugin no longer skips the check silently in builds whose root folder is not a project in the build
  (#137). Before, only the project whose folder matched Maven's build root (`multiModuleProjectDirectory`) ran
  the check. A build that selected a module with `-pl`, or that started in a module folder under a root `.mvn/`,
  analyzed nothing and passed with no message. Now the check analyzes the folder of each top-most project in the
  build that binds the goal, and logs at INFO which project covers a skipped module.
  - A root build still analyzes the root folder once. `-pl <module> -am` still analyzes the root folder when the
    root POM is a parent or ancestor of the module, because `-am` then adds the root project to the build. When the
    root POM only lists the modules, `-am` leaves it out, and the folder of each top-most project in the build that
    binds the goal is analyzed.
  - `-pl <module>`, and a build started in the module folder, analyze that module and write reports under its
    `target/cognitive-java/`, with or without a root `.mvn/`.
  - Sibling modules selected without their root project, such as `-pl core,cli`, are analyzed one by one, with one
    report per module.
  - A root build in which only a module binds the goal now analyzes that module.
  - A module whose real folder lies outside the enclosing project's folder, or below a folder that its analysis
    skips, such as `build/` or `target/`, runs its own analysis.

### Upgrade notes

- Quality gates that were skipped before now run. They may report existing violations and fail the build, and
  their JUnit reports may appear in a module's `target/cognitive-java/` rather than the root's. Run the gate
  locally before upgrading, and fix the reported methods rather than raising thresholds.
- Plugin configuration names and defaults are unchanged, but relative `output`, `junitReport`, `sourceRoots`, and
  `excludes` values resolve against the analyzed folder. A module that is now analyzed on its own resolves
  root-relative values it inherits against its own folder: such source roots fail as missing directories, and such
  excludes stop matching. Configure them relative to the module.
- Path exclusions, including the built-in rule for directory segments containing `generated`, match paths relative
  to the analyzed folder. A module that a root build excludes by its folder name, such as `api-generated/`, is
  analyzed when it runs on its own, for example with `-pl api-generated`, and may report violations there. Add an
  `exclude` relative to the module, such as `src/main/java/**`, in that module's plugin configuration to keep it out.

### Changed

- CI caches the checksum-verified Maven distribution, falls back to the Apache mirrors, and retries Maven Central
  dependency resolution on HTTP 429 (#136).
- Removed `MIGRATING.md` (#140).

## 2.0.2 - 2026-11-15

### Fixed

- Allow about 20 minutes for public registry artifact availability during release
  verification, retaining signature, byte-identity, consumer, and attestation checks.

### Publishing

- Complete the maintenance changes prepared for 2.0.1 after its registry verification
  timed out during Central availability delays. Preserve the signed `v2.0.1` tag,
  public registry artifacts, and remaining GitHub draft as a partial-release record.

## 2.0.1 - 2026-11-15

### Changed

- Refresh compatible dependencies, including Jackson 3.2.4, Error Prone 2.52.0,
  NullAway 0.14.3, JaCoCo 0.8.16, Enforcer 3.7.0, and Surefire 3.6.1.
- Advance the Gradle wrapper to 9.9.1 and verify Gradle 8.14.6, 9.8.2, and 9.9.1
  within the existing JDK 21/25 and Maven 3.9.16/3.10.0 support policy.
- Refresh pinned setup-java and Gradle Actions, preserve compiler problem matchers,
  and retain the selected Maven installation after Gradle setup in CI.

Public CLI options, plugin configuration, report contracts, and runtime minimums
remain unchanged.

### Publishing

- Registry artifacts became public, but verification timed out waiting for the
  Gradle implementation POM on Central. GitHub assets and attestations were not
  published; retain `v2.0.1` and the GitHub draft as a partial-release record.

## 2.0.0 - 2026-10-17

### Breaking changes

- Require a full JDK 21 or 25 and emit Java 21 bytecode; retire Java 17 support.
- Require Maven 3.9.16 or newer; verify Maven 3.9.16/3.10.0 and Gradle 8.14.6/9.8.1.
- Adopt JToon 3.0.0 semantics and consolidate reporting on Jackson 3.2.3 while preserving
  JSON/JUnit field meanings, formatting, CLI exit codes, and plugin configuration.

### Changed

- Upgrade crap-java to 2.0.0, SpotBugs to 4.10.5, and selected build/publication plugins.
- Align fixture versions, published JVM metadata, archive contracts, and legal/SBOM verification.
- Pin checksum-verified Maven installations and migrate setup-java 6 credential origins and signing.
- Verify NullAway on both supported JDK lines and document the fresh dependency advisory audit.

## 1.0.0 - 2026-10-03

### Added

- Added protected automatic version-bump releases, immutable signed tags, exact-commit CI checks, and artifact attestations.

- Added four CycloneDX 1.6 component SBOMs, signed checksum manifests, and a 14-asset GitHub bundle.
- Added deterministic artifact identities, clean-build reproducibility checks, and archive license audits.

### Changed

- Established the v1 CLI, plugin, and machine-report compatibility contract and explicit JDK/build-tool support matrix.
- Refreshed compatible dependencies, including JToon 2.0.4, Jackson 2.22.3, and the crap-java 1.0.1 gate.
- Adopted canonical TOON empty-array encoding and added migration guidance and report contract fixtures.
- Enforced Java 17/Maven 3.9.0 minimums and added Linux/Windows compatibility coverage for supported toolchain boundaries.

### Fixed

- Avoided a reactor cycle through the project's own Maven plugin by making self-hosted quality profiles explicit; CI continues to require every module gate.
- Corrected Cognitive Complexity counting for repeated Boolean operator transitions in infix order.
- Restored Gradle 8.14 configuration-cache serialization and made nullable task-path checks explicit.
- Made nullable report-path guards explicit and prevented Maven mojo subclass finalization after constructor failure.
- Retained project and third-party license/notice contents in binary, source, and Javadoc archives.
- Fixed Windows Gradle wrapper propagation of Java process failures and added an automated regression check.

## 0.7.1 - 2026-08-30

### Changed

- Refreshed compatible quality-gate and build dependencies while retaining the existing public threshold behavior and interfaces.

### Fixed

- Hardened changed-file detection against invalid paths and expanded its regression coverage.
- Remediated strict CRAP and Cognitive Complexity quality-gate findings and clarified report-rendering failures.

## 0.7.0 - 2026-08-09

### Added

- Added GitLab-visible Cognitive Complexity metrics to JUnit testcase names and testcase-level `system-out` output.

### Changed

- Reduced the default Cognitive Complexity threshold from `15` to `8`.
- Refreshed compatible dependency, build-tool, and release-publication versions.

### Fixed

- Fixed Windows Gradle wrapper failure-path handling and stabilized locale-sensitive JUnit testcase names.

## 0.6.0 - 2026-06-01

### Changed

- Expanded Java parser coverage so constructors, compact record constructors, and methods in local or anonymous classes are included in reports and threshold checks.
- Hardened parser diagnostics for positionless javac errors and preserved AST-based package parsing when package-like text appears in comments or strings.
- Added granular CI quality gates for NullAway and SpotBugs across repository modules.

## 0.5.1 - 2026-05-24

### Added

- Added aligned primary-report controls, JUnit sidecars, report output paths, threshold overrides, and source-exclusion configuration across the CLI, Maven plugin, and Gradle plugin.
- Added consumer-facing documentation for CLI report controls, threshold overrides, report outputs, source roots, and exclusion configuration across the CLI, Maven plugin, and Gradle plugin.
- Added split self-hosted `cognitive-java Gate` JUnit sidecars for Maven-source and Gradle-plugin scans in CI.

### Changed

- Expanded repository CI validation to cover JDK `17`, `21`, and `25`, plus Windows path-sensitive verification.
- Updated release automation to run the repository `crap-java` and `cognitive-java` gates, signed Maven publication preflight, and Gradle publication metadata validation before publication.
- Refreshed source discovery, report publishing, and contributor documentation to match the static-analysis-only workflow and current published plugin behavior.

### Fixed

- Release validation now fails on Maven Javadoc errors and runs a signed Maven publication preflight before release publication.

### Publishing

- Reissued the interrupted `0.5.0` release as `0.5.1` while preserving `v0.5.0` as the half-published Maven-only source pointer.

## 0.4.0 - 2026-04-10

### Changed

- Reduced the fixed Cognitive Complexity threshold from `25` to `15` for the published CLI and plugins.
- Updated the threshold failure messaging, tests, and consumer-facing documentation to match the stricter default gate.

## 0.3.0 - 2026-04-08

### Added

- Published release metadata and workflows for Maven Central and the Gradle Plugin Portal.
- Added CI publishing preflight coverage for signed Maven deploys and Gradle publication validation.
- Added a Gradle functional test that verifies `cognitive-java-check` reuses the configuration cache across consecutive runs.

### Changed

- Retired GitHub Packages from consumer documentation and release automation.
- Updated the shared `crap-java` gate to the published `0.4.1` CLI from Maven Central.
- Updated the contribution guide to recommend repository-neutral branch names.
- Reworked GitHub release automation to generate release notes from this changelog.

### Publishing

- Maven artifacts now publish through Sonatype Central Portal with sources, javadocs, and GPG signing.
- The Gradle plugin now publishes both Maven Central publications and the `media.barney.cognitive-java` Plugin Portal release.
