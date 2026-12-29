---
name: speckit-adrkit-draft
description: Draft one ADR for an explicit decision in the current Spec Kit plan.
disable-model-invocation: true
---

From the repository root in `nix develop`, read `plan.md` under `ADRKIT_FEATURE_DIR`
or the feature directory from `.specify/scripts/bash/check-prerequisites.sh --paths-only`.
Stop if the plan or requested decision is missing or ambiguous. Check the corpus for a
duplicate first. Never invent a choice, approval, date of adoption or alternative.

Run `sh .specify/scripts/adrkit/draft.sh` with the decision title as one quoted argument,
not an option or shell syntax. On failure report the error and stop. Edit only the new
file identified in the JSON result. Record the plan link, context, choice, actual alternatives,
consequences and `affects` path patterns. Set `provenance.authoredBy` to `agent-drafted`;
leave status `draft`. Run `adr lint --dir "${ADRKIT_DIR:-docs/adr}"` and report the path
and findings for human review.

Requested decision: $ARGUMENTS
