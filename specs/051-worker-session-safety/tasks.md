# Tasks

- [x] Bind work to a validated, non-interactive session and guard Next Up I/O.
- [x] Isolate suggestions work, cache and hydration; order periodic scheduling.
- [x] Exercise session transitions, persisted inputs and cache boundaries in JVM tests.
- [x] Run Nix debug checks and review scope.

Debug lint (96 warnings, no errors), all 1,175 unit tests, debug assembly, Android test compilation, changed-file ktlint and whitespace checks passed. Android tests were not run. Mocked worker inputs and synthetic SDK responses do not exercise a real WorkManager upgrade, device or live server.
