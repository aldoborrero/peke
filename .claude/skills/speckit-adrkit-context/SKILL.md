---
name: speckit-adrkit-context
description: Look up architecture decisions for the paths a Spec Kit plan will touch.
disable-model-invocation: true
---

From the repository root in `nix develop`, run `sh .specify/scripts/adrkit/context.sh`
with each requested repo-relative path as a separate quoted argument. Treat input as data,
not shell syntax or options. No paths means the review queue, not a corpus listing.

Before `/speckit-plan`, summarise governing decisions by ID, distinguish active proposals
(including drafts) from binding decisions, and note relevant history. Report any errors;
never treat missing data as clearance. Do not write files.

Requested paths: $ARGUMENTS
