---
schemaVersion: 0.1.0
id: "0006"
title: Port selected Wholphin fixes by hand without merges
status: draft
date: 2026-12-28
provenance:
  authoredBy: agent-drafted
relatesTo: ["0001", "0005"]
affects:
  - type: path
    pattern: "AGENTS.md"
  - type: path
    pattern: "DEVELOPMENT.md"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/data/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/services/PlayerFactory.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/services/DeviceProfileService.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/ui/playback/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/util/mpv/**"
---

# ADR-0006: Port selected Wholphin fixes by hand without merges

## Context

Wholphin still fixes playback and Jellyfin integration issues, but Peke renamed the Kotlin
packages and removed features that do not belong in a kids-only client.

## Decision

Select individual fixes, apply their relevant changes by hand to Peke paths and reference
the upstream commit in the port message. Do not merge upstream branches. This implements
the selective cherry-pick policy in the [constitution](../../.specify/memory/constitution.md)
under the [repository rules](../../AGENTS.md).

## Alternatives

Regular merges could restore removed screens. Ignoring upstream would leave the fork to
rediscover player and API fixes independently.

## Consequences

Keep structures such as [ServerRepository](../../app/src/main/java/dev/aldoborrero/peke/data/ServerRepository.kt) recognisable and
review each port against the child boundary. The owner signs the resulting commits;
tracking applicable fixes and testing them is now the fork's responsibility.
