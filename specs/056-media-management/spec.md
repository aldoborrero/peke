# 056 — Remove server media deletion

As a household owner, I want Peke to have no way to delete Jellyfin catalogue items or files, even when the account has permission and a previous installation enabled media management.

## Clarification and acceptance

- Remove the operation, not just its visibility. No menu, details button, confirmation, setting or server delete request remains in either language.
- Existing preferences must still parse and retain unrelated settings. The old switch cannot grant any action.
- Removing a video from a playlist is not deleting media. Preserve playlist editing, favourites, watched status, progress, filters, playback, parental controls and local TV, account and cache management.

## Plan and Constitution Check

Trace the deletion-only service and its event consumers. Remove the action from shared menus and details, then remove the service, observers and permission fields. Reserve the protobuf tag and name and exercise legacy bytes in JUnit4. No dependencies or database changes.

I–II: remove adult library management without replacing the data layer. III–IV: plugin authority and parent gates stay unchanged; no account can enable deletion. V–VI: keep existing D-pad actions and request less metadata. VII: branding and licensing unchanged. VIII: retire service tests, cover upgrade compatibility and run Nix checks.

## Tasks

- Trace deletion paths and distinguish playlist membership from catalogue deletion.
- Remove deletion UI, wiring, preference and English/Spanish resources.
- Test legacy preferences, check remaining actions and run lint, unit tests, debug assembly, Android test compilation and ktlint.
