# Repository Guidelines

## Project Structure

This is a Maven multi-module Java 24 project. Each module keeps Java sources under `src/main/java/com/ras/` and tests under `src/test/java/`.

- `common/` defines wire frames, serialization, and shared data transfer objects.
- `server/` manages connections and sessions, dispatches requests, and records audit events.
- `agent/` handles requests on managed machines.
- `console/` contains the JavaFX admin UI. Its assets live in `console/src/main/resources/`.
- `benchmark/` contains `BenchmarkRunner`. See `docs/` for architecture, protocol, and benchmark notes.

## Build, Test, and Run

Use JDK 24 and Maven 3.8+ from the repository root.

- `mvn clean install` builds all modules, runs tests, and installs artifacts in the local Maven repository.
- `mvn -pl common test` runs the shared protocol tests. `mvn -pl console -am test` runs console tests and builds their upstream modules.
- After building, start `java -jar server/target/server-1.0-SNAPSHOT.jar`, then `java -jar agent/target/agent-1.0-SNAPSHOT.jar` and `mvn -pl console javafx:run` in separate terminals. The default server port is `8090`.

## Coding Style

Use four-space indentation, braces on the same line, and the existing `com.ras.<module>` package layout. Use `PascalCase` for types, `camelCase` for methods and variables, and `UPPER_SNAKE_CASE` for constants. Follow the surrounding code’s formatting. Maven configures no formatter or linter.

## Testing

Use JUnit 5. Mirror the package under test and name test classes `*Test`, such as `FrameCodecTest`. Give methods descriptive names and add regression coverage for changed behavior. Protocol changes should cover both normal and invalid input. JavaFX tests need a graphical session or a virtual display such as Xvfb on Linux. Maven enforces no numeric coverage threshold.

## Commits and Pull Requests

Git history uses short action summaries and occasional `feat:` prefixes. Use a concise imperative subject that names the change, such as `fix: preserve agent list on refresh failure`. In pull requests, describe the behavior change, link related issues where available, and list the checks you ran and their results. Include screenshots for visible console changes. For wire-protocol changes, explain compatibility across the server, agent, and console and update `docs/protocol.md`.
