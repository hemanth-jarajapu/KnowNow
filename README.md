# KnowNow

Offline reader for the public [ServiceNow documentation](https://github.com/ServiceNow/ServiceNowDocs) repository.

## What it does

- Browse release branches and documentation topics from GitHub.
- Preview a topic's table of contents before downloading it.
- Download a topic as markdown with a resumable, foreground WorkManager queue.
- Read offline with adaptive tables, code blocks, outlines, cross-document links, bookmarks, highlights and notes.
- Search the full text of every downloaded page with FTS4 snippets.
- Manage storage by deleting downloaded topics and clearing caches.

## Build

Requirements: JDK 17 and Android SDK 37.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease   # uses signing/keystore.properties when present
```

KnowNow reads only the public ServiceNowDocs repository and does not ask for a GitHub token. All study data stays on the device.

## Project layout

```text
app/src/main/java/com/passion/knownow/
  core/        parsing, rendering, security, common error/logging
  data/        Room, network, repositories, WorkManager, settings
  ui/          Compose screens, ViewModels, components, theme
```

The documentation source is configured in `data/DocsSourceConfig.kt`. Parsers and renderers live in `core/` and are covered by JVM unit tests; Room schemas are exported under `app/schemas/`.
