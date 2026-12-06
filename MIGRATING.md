# Migration guide

## Migrating from 2.0.2 to the next release (unreleased)

The Maven plugin no longer skips the `check` goal silently when the build's root folder is not a project in the
build (#137). Configuration names, defaults, thresholds, and report formats are unchanged, and no parameter was added.
Every build that binds the goal now either analyzes code or fails.

These build setups used to skip the check and pass, and now analyze code:

- `mvn -pl <module> verify` without `-am`, with or without a root `.mvn/` directory: the module folder is analyzed,
  and reports go to `<module>/target/cognitive-java/`.
- `mvn verify` started in a module folder, or `mvn -f <module>/pom.xml verify`, under a root `.mvn/` directory: the
  module folder is analyzed.
- Sibling modules selected without their root project, such as `mvn -pl core,cli verify`: each module folder is
  analyzed on its own, with one report per module.
- A root build in which the root project does not bind the goal but modules do, such as a plain aggregator whose
  `backend` module binds it: each binding module folder is analyzed.
- A Maven project in a subfolder of a repository whose `.mvn/` directory sits above it: the project folder is
  analyzed.

These setups keep their behavior: a root build whose root project binds the goal analyzes the root folder once, and
`mvn -pl <module> -am verify` still analyzes the root folder, because the root project joins the build.

Before upgrading, run each gate locally with the new version. Gates that were skipped may now report existing
violations; fix the reported methods rather than raising thresholds. Update CI steps that collect
`target/cognitive-java/` reports when the report moves to a module folder. The build log now names the analyzed
folder, and names the covering project for each skipped module.

## Migrating from 2.0.0 to 2.0.2 (2026-11-15)

Update CLI filenames, Maven coordinates, and the Gradle plugin version to
`2.0.2` together. No configuration or report-consumer changes are required.
The Java 21/25 runtime policy, Maven 3.9.16 minimum, and Gradle 8.14.6 lower
boundary remain unchanged. The wrapper uses Gradle 9.9.1; Gradle 9.8.2 remains
a tested supported sample. Compatible dependency updates include Jackson 3.2.4.

Version 2.0.2 completes the maintenance release after 2.0.1 registry verification
timed out during Central availability delays. The 2.0.1 registry artifacts and
signed tag remain as the historical partial-release record.

The dated sections below preserve the earlier release migration guidance.

## Migrating from 1.0.0 to 2.0.0 (2026-10-17)

Version 2.0.0 requires a full JDK 21 or 25 and emits Java 21 bytecode.
Java 17 is no longer supported. This is a project support decision, not a claim
that all Java 17 vendors have ended support. Parsing still requires `jdk.compiler`
and accepts the running JDK's supported non-preview syntax.

Use Maven 3.9.16 or 3.10.0, Gradle 8.14.6 on JDK 21, or Gradle 9.8.2/9.9.1 on JDK 21/25.
Maven 4 and non-LTS JDKs are outside the support commitment. Use current security
patches within supported JDK lines.

JToon advances to 3.0.0 and reporting uses Jackson 3.2.4 throughout. Review TOON
encoding changes and downstream snapshots before upgrading; the canonical empty
and populated examples below still pass. JSON and JUnit field meanings, ordering,
null omission, escaping, thresholds, exclusions, sidecars, and CLI exit codes
remain unchanged. The core artifact remains internal implementation.

Update CLI filenames, Maven coordinates, and the Gradle plugin version to
`2.0.0` together. Existing CLI options, plugin configuration names, threshold `8`,
and exit codes `0` through `3` retain their meanings. Verify empty and populated
reports in every format used by your automation, and review TOON snapshots.
The historical migration below preserves the published 1.0.0 support policy.

## Historical: migrating from 0.7.1 to 1.0.0 (2026-10-03)

Version 1.0.0 establishes the CLI and build-plugin compatibility contract.
Existing options, plugin configuration names, threshold `8`, and exit codes
`0` through `3` retain their meanings. The core Java artifact remains internal.

### Runtime and build tools

- Use a full JDK 17, 21, or 25. The parser needs `jdk.compiler` and accepts
  the running JDK's supported non-preview source syntax.
- Use Maven 3.9.0 or newer within the 3.9.x line.
- Use Gradle 8.14.x on JDK 17/21, or Gradle 9.8.x on JDK 17/21/25.
- Update CLI filenames, Maven coordinates, and the Gradle plugin version together.

Artifacts still contain Java 17-compatible bytecode.

### Metric correction

Mixed Boolean expressions now count operator transitions in infix order.
For example, `a || b && c || d && e` has four logical sequences; 0.7.1
under-counted it as three. Re-run existing scans before upgrading, since this
correction can increase scores while the default threshold remains `8`.

### TOON consumers

The dependency refresh moves from JToon 1.0.9 to 2.0.4. Empty method arrays
use the canonical representation:

```toon
status: passed
threshold: 8
methods: []
```

Do not infer a table header for an empty method list. Populated lists retain
the report's existing field names and meanings, for example:

```toon
status: passed
threshold: 8
methods[1]{status,cc,method,src,lineStart,lineEnd}:
  passed,1,example,src/main/java/demo/Sample.java,4,6
```

Update TOON parser fixtures and snapshots after reviewing these encoding changes.
JSON and JUnit field meanings stay unchanged. Primary-report filtering still
does not filter the complete JUnit sidecar.

### Verify the upgrade

Exercise an empty source selection and a populated project with every report
format consumed by automation. Check exit code `0` for success, `1` for invalid
input, and `2` for a threshold violation. Confirm Maven and Gradle integration
fixtures work with the selected toolchain. Use the release verification commands
in the README when downloading the final release.
