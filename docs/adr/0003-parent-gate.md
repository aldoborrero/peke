---
schemaVersion: 0.1.0
id: "0003"
title: Fail closed and gate access to grown-up controls
status: draft
date: 2026-12-28
provenance:
  authoredBy: agent-drafted
relatesTo: ["0002", "0004"]
affects:
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/gate/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/ui/*Parent*"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/ui/GrownUp*"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/ui/nav/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/LocalKidsMode.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/MainActivity.kt"
---

# ADR-0003: Fail closed and gate access to grown-up controls

## Context

A broken policy response or a restart must not become a shortcut from a child profile
to another user or to unrestricted settings.

## Decision

Choose the restrictive state on uncertainty. Require the [parent gate](../../app/src/main/java/dev/aldoborrero/peke/kids/ui/KidsParentGate.kt)
before switching users or reaching grown-up controls, including time extensions. Never
open another app for a kid. Relaunch while locked returns to the child. See
[principle IV](../../.specify/memory/constitution.md) and [spec 019](../../specs/019-parent-gate/spec.md).

## Alternatives

Failing open sacrifices the boundary during outages. Asking for a code to quit would
not stop the remote's Home button and would confuse leaving with gaining permission.

## Consequences

Recovery can require a grown-up. Back on the kids home opens the sidebar, then quits
without a prompt ([spec 035](../../specs/035-back-like-wholphin/spec.md), superseding 024).
The device, not Peke, controls what happens outside the app.
