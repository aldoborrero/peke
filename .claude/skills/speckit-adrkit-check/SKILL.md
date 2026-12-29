---
name: speckit-adrkit-check
description: Compare a Spec Kit plan with the decisions covering its target paths.
disable-model-invocation: true
---

From the repository root in `nix develop`, read the current `plan.md` (use
`ADRKIT_FEATURE_DIR` or `.specify/scripts/bash/check-prerequisites.sh --paths-only`).
Stop if missing. Run `sh .specify/scripts/adrkit/check.sh` with each requested
repo-relative path as a separate quoted argument, never options or shell syntax.
Without paths only the plan file is checked; state that limitation.

Compare the plan with the `adrkit:check` results by ID. Report conflicts, draft status,
findings and failures. Report `adrkit:evaluate` separately if present; without a snapshot
there is no routing result. Neither result grants approval. Do not write or start a draft.

Requested paths: $ARGUMENTS
