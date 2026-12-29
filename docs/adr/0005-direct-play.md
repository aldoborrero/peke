---
schemaVersion: 0.1.0
id: "0005"
title: Prefer direct play with Media3 and MPV
status: draft
date: 2026-12-28
provenance:
  authoredBy: agent-drafted
relatesTo: ["0001", "0006"]
affects:
  - type: path
    pattern: "app/build.gradle.kts"
  - type: path
    pattern: "app/proguard-rules.pro"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/services/PlayerFactory.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/services/DeviceProfileService.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/ui/playback/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/playback/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/util/mpv/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/util/profile/**"
  - type: path
    pattern: "wholphin-mpv-stub/**"
---

# ADR-0005: Prefer direct play with Media3 and MPV

## Context

TV hardware varies in codec support. A smaller package that cannot decode a file may
shift the work to a household server that cannot transcode it in real time.

## Decision

Prefer direct play where the device can decode the media. Keep both backends in the
[player factory](../../app/src/main/java/dev/aldoborrero/peke/services/PlayerFactory.kt), MPV and the Media3 FFmpeg and AV1 decoders
in releases, and the necessary [R8 rules](../../app/proguard-rules.pro).

## Alternatives

Relying only on platform codecs reduces coverage. Always transcoding makes playback
depend on server capacity even for locally playable files.

## Consequences

Accept larger per-ABI packages. The [release checks](../../app/build.gradle.kts) reject
missing extensions; a development build with the MPV stub does not demonstrate release
playback support. See [playback extensions](../../DEVELOPMENT.md).
