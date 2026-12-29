---
schemaVersion: 0.1.0
id: "0007"
title: Separate settings for this TV from household rules
status: draft
date: 2026-12-28
provenance:
  authoredBy: agent-drafted
relatesTo: ["0002", "0003"]
affects:
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/preferences/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/ui/preferences/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/setup/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/ui/rules/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/ui/AddTimeStepper.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/timer/KidsTimerBar.kt"
---

# ADR-0007: Separate settings for this TV from household rules

## Context

An adult may want a different timer display on each TV but expects a child's daily limit
to follow them. Both changes can start on the same remote.

## Decision

Keep device choices such as timer bar presentation and the last bonus step local.
Show household rules as server settings. Changing daily time from the TV is a guarded
server operation, not a local override. See [spec 006](../../specs/006-grown-ups-screens/spec.md),
[spec 021](../../specs/021-grown-up-screens/spec.md) and the [rules model](../../app/src/main/java/dev/aldoborrero/peke/kids/ui/rules/KidRulesViewModel.kt).

## Alternatives

Synchronising every preference would couple unrelated TVs. Treating every edit as local
would make the same child's rules appear to differ by device.

## Consequences

Separate [TV preferences](../../app/src/main/java/dev/aldoborrero/peke/ui/preferences/PreferencesContent.kt) from rule updates in
storage and UI. Remembering the last step does not grant a bonus; a failed write cannot
be presented as a household change. [ADR-0002](0002-server-authority.md) defines enforcement.
