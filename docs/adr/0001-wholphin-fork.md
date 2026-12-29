---
schemaVersion: 0.1.0
id: "0001"
title: Maintain Peke as a full fork of Wholphin
status: draft
date: 2026-12-28
provenance:
  authoredBy: agent-drafted
relatesTo: ["0004", "0006"]
affects:
  - type: path
    pattern: "app/build.gradle.kts"
  - type: path
    pattern: "app/src/main/AndroidManifest.xml"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/PekeApplication.kt"
  - type: path
    pattern: "app/src/main/java/dev/aldoborrero/peke/kids/**"
  - type: path
    pattern: "README.md"
  - type: path
    pattern: "LICENSE"
---

# ADR-0001: Maintain Peke as a full fork of Wholphin

## Context

A profile switch in a general-purpose player would leave administration, browsing and
external links in the same product a child uses. [Spec 003](../../specs/003-peke-foundation/spec.md)
replaced that premise with a dedicated client.

## Decision

Ship Peke for Jellyfin independently. Children watch; adults set up the TV and manage
access. Use Peke's own application identity and Kotlin namespace, keeping Wholphin's
history, credits and GPLv2-only licence. Keep the player and data layers recognisable.

## Alternatives

A Wholphin mode would require guarding each adult feature. Starting over would discard
a working player and Jellyfin integration.

## Consequences

We can remove unrelated screens, but own releases and [upstream ports](0006-manual-ports.md).
The [build](../../app/build.gradle.kts) keeps the external MPV API separate: native bindings
still require its original package name.
