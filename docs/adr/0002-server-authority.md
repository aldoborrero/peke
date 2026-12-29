---
schemaVersion: 0.1.0
id: "0002"
title: Let Jellyfin and its Kids plugin enforce household policy
status: draft
date: 2026-12-28
provenance:
  authoredBy: agent-drafted
relatesTo: ["0003", "0007"]
affects:
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/server/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/timer/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/KidsProfilePolicy.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/ui/rules/**"
---

# ADR-0002: Let Jellyfin and its Kids plugin enforce household policy

## Context

A child can move between TVs. Separate counters would grant a fresh allowance on each
one, and hiding a title on one screen would not prevent another client requesting it.

## Decision

Jellyfin enforces content access through user policy. The Kids plugin owns kid profiles,
the household lock, picks, channels and time accounting across devices. Peke displays
allowance, sitting and break state and honours denials; it never grants time on its own.
See [principle III](../../.specify/memory/constitution.md) and the
[allowance service](../../app/src/main/java/dev/aldoborrero/peke/kids/timer/KidsAllowanceService.kt).

## Alternatives

Client-only filtering cannot protect other clients. Synchronising independent timers
would require reconciling simultaneous sessions and stale clocks.

## Consequences

The [plugin is required](../../README.md). A cached denial can survive a restart;
missing policy is not permission. [ADR-0007](0007-tv-settings.md) covers where adults
edit or view settings, not who enforces them.
