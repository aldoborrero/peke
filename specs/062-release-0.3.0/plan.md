# 0.3.0-rc.1 · Private validation plan

**Superseded candidate:** `d1aa1c18951bc2f15f05009abc298eebae83de61`, compared with `v0.2.1` (`c6c1d052`). The APKs and results below predate update channels. Build and verify a new candidate before publication. [Release notes in English and Spanish](notes.md).

The previous round used the **release** APKs from [development build 52582415066](https://github.com/aldoborrero/peke/actions/runs/52582415066), not debug or benchmark. The `develop` release moves with `main`: verify the exact file and SHA-256 below before use. `0.3.0-rc.1` identifies this test round, not an Android version override. The manifest still identifies the development build as `0.2.1-39-gd1aa1c18`, code 3. Do not publish these APKs as stable.

| APK (prefix `Peke-release-0.2.1-39-gd1aa1c18-3`) | SHA-256 |
|---|---|
| `-armeabi-v7a.apk` | `1b197b27db493ae4d9743d44462848e86ca12aa5b6f551d844c57b4711475a84` |
| `-arm64-v8a.apk` | `06eda274f38ad7d617d57fe71d7202a2510a7704c7b6c225a56b912f38690b07` |
| `-x86_64.apk` | `b80357490952af8f2cd8d15b56dfafd5ab3a90f2fee7c2a161f17be95250d111` |
| `.apk` (universal) | `c5e26f849b74eb2b82022f2f1288573846fff1d6cef15b131c66f0fff52e9cc0` |

## Artifact checks

All eight APKs matched their GitHub SHA-256 digests and passed `apksigner verify` with the same signing certificate. `aapt2 dump badging` confirmed package `dev.aldoborrero.peke` and code 3 for both builds. The native library paths match `v0.2.1` for each APK. All three target ABIs include `libmpv.so`, `libffmpegJNI.so` and `libdav1dJNI.so`. As before, the universal APK also has partial 32-bit x86 libraries, not an x86 MPV build.

| GitHub release APK | v0.2.1 bytes | RC1 bytes | Difference |
|---|---:|---:|---:|
| armeabi-v7a | 41,074,731 | 40,903,748 | −170,983 |
| arm64-v8a | 45,344,290 | 45,173,321 | −170,969 |
| x86_64 | 52,487,558 | 52,316,573 | −170,985 |
| Universal | 124,288,354 | 124,117,393 | −170,961 |

The Room schemas are unchanged and retired protobuf numbers are reserved. Neither observation substitutes for an upgrade test.

## Automated validation

`nix develop -c ./gradlew --max-workers=4 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:compileDebugAndroidTestKotlin --continue --console=plain` passed on `d1aa1c18`. All 1,172 tests across 160 suites passed with none skipped. Android Lint reported 96 warnings and no errors. The debug APKs assembled and the instrumentation tests compiled but did not run on a device. These debug checks do not validate native playback in the signed APKs.

## Outstanding checks before promotion
- On a test TV with synthetic profiles, install `v0.2.1` from GitHub, set rules and preferences, update in place with the matching candidate, then relaunch. Check stored profiles, parent lock, time, search, favourites and progress. Repeat with a clean install. Do not uninstall between upgrade steps.
- Check the minimum plugin (0.0.7.0) and one advertising `stats`, `sessionLimit` and `unlimitedAutoplay`. Verify unavailable features stay hidden, failed saves never appear successful and changes apply to the selected child only. Check a profile switch with work already queued.
- Distinguish a network outage from confirmed plugin removal/incompatibility. Verify the latter blocks playback while keeping adult recovery available. Check a suspended parent prompt, search revocation on restoration and time denial at episode boundaries. Resolve the expected behaviour for unknown initial allowance before sign-off.
- With the D-pad, check episode limits 1 and 3, autoplay off and unlimited, pause/seek, Next, end of queue and time expiry. Check English and Spanish labels and return focus.
- On actual TVs, check stereo and multichannel audio, live channel changes and tuner release, AVC and HEVC Main10 at 1080p/4K with mixed hardware/software decoders. Compare direct play, transcodes, frame drops and sync with `v0.2.1`. Verify MPV and Media3 with the release APK.

## Release boundary

Record results locally without profile details. Any production change requires a new candidate and new hashes. Verify Stable by default, opt-in Beta and Development, manual checks with automatic checks off, and switching back without downgrade. Check same-code upgrades over v0.2.1 and between signed previews on TV. After owner approval only, numbered `-beta.N` and `-rc.N` tags create prerelease drafts, never latest. Create the signed stable tag `v0.3.0` separately. As the fourth stable tag it should produce code 4. Verify the four newly built signed APKs and their version codes before publishing the GitHub draft. Use F-Droid changelogs 41–43 and update the external recipe only after the stable tag exists, following [the F-Droid instructions](../../fdroid/README.md#releasing-a-new-version).
