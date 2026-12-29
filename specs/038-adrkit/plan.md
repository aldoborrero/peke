# 038 — Optional architecture decision lookup for Spec Kit

Keep Spec Kit 1.2.0 and its Claude skills unchanged. The adrkit 0.1.5 manifest excludes
1.2.0, so use the reviewed shell adapter directly with three manual skills, no installer,
registry or hooks. Keep the Apache-2.0 notices. Record the seven existing decisions in
`docs/adr/` and link to their evidence, not to proposed work.

## Dependencies and verification

The adapter delegates path matching, schema validation and draft allocation to `adr`;
the current shell has no equivalent. Package only `@adrkit/cli` 0.20.1 and its runtime
closure (core, evaluator, their JS libraries and nixpkgs Node) in the devshell. Pin archive
hashes and unpack without package managers or lifecycle scripts. Test lookup, plan resolution,
validation and isolated drafting with the real CLI. Check links and Nix formatting.

## Constitution Check

III and IV: document server authority and the gate without changing enforcement. VII: keep
the development tools separate from GPLv2-only app sources and distribution. No Android,
network policy or runtime changes; expected APK delta zero bytes on every ABI.
