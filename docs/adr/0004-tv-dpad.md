---
schemaVersion: 0.1.0
id: "0004"
title: Design only for Android TV and the D-pad
status: draft
date: 2026-12-28
provenance:
  authoredBy: agent-drafted
relatesTo: ["0001", "0003"]
affects:
  - type: path
    pattern: "app/src/main/AndroidManifest.xml"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/MainActivity.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/home/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/ui/**"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/ui/nav/**"
---

# ADR-0004: Design only for Android TV and the D-pad

## Context

A child using a remote cannot tap a hidden target and may not read a text-only label.
The focused item must show what pressing Select will do.

## Decision

Target Android TV only. Make every action reachable by directional keys and Select,
follow TV focus conventions, pair labels with visual cues and keep default focus away
from parent controls. Preserve the activity's [configuration handling](../../app/src/main/AndroidManifest.xml).
See [principle V](../../.specify/memory/constitution.md).

## Alternatives

A shared touch-first layout would add phone and foldable states without guaranteeing
that the remote can reach every control.

## Consequences

Check focus entry, movement and return with a remote, including [home](../../app/src/main/java/dev/aldoborrero/peke/kids/home/KidsHomeUi.kt)
and [sidebar navigation](../../specs/035-back-like-wholphin/spec.md). A successful tap is
not evidence of D-pad accessibility.
