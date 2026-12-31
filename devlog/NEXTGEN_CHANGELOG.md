# NextGen Engine 2.0 — Stage 1 preview

Implemented: adaptive directory cache initialized from Android memory class; directory read errors no longer cached as empty listings; Room keyset query for indexed directory pages (not wired into UI); atomic local transfer checkpoint journal (not wired into transfer execution).

Not implemented: separate image Activity, persistent scheduler/service/recovery execution, password ZIP/RAR, directory paging UI, full incremental index and thumbnail changes. No new network protocols. Existing application ID and database schema unchanged.

Validation: source review only; Android SDK/Gradle build and device tests not performed. Transfer checkpoint validation checks size and timestamp, not content integrity; do not use it to authorize source deletion.

## Stage 2 preview
- Image viewer: bounded GIF decode to 2048 pixels (previously original size); thumbnail and image cache keys include file modification time and size. Existing Dialog and actions retained.
- ZIP: 128 KiB stream buffer, entry count limit 100,000, extraction limit 20 GiB, preview limit 128 MiB, strict path validation, isolated preview directories and cleanup on failure.
- These limits are conservative defaults, not benchmark results. No password ZIP/RAR backend, Activity migration, or persistent transfer scheduler yet. No new dependencies or network protocols.
- Android build and device tests not run.

## Stage 3–6 partial integration preview
- Added optional non-exported independent single-image Activity, accessible from the existing gallery toolbar. Original gallery remains default; standalone viewer supports zoom/pan and original-file share. Not a full gallery migration.
- Added local-copy recovery API and journal enumeration/removal. API is not connected to existing copy/paste UI or background scheduler. Checkpoints every 8 MiB, source size/mtime validation, no overwrite or source deletion. Publication uses hard links and may fail on shared storage; no fallback yet. Process death after publication requires manual reconciliation. No full queue UI.
- Added repository API for indexed keyset pages; no directory UI paging yet.
- Archive password/RAR backend, full incremental indexing and performance monitor remain unimplemented. No new protocols or dependencies.
- No Android build or device tests performed. This is not a release.

## 2026-12-30 — NextGen 2.5 integration preview
- See NEXTGEN25_README_VI.md and AI_STUDIO_TEST_PROMPT_VI.md.
- Build and device validation pending; no signing or package identity changes.

## NextGen 2.8.2 — View on PC layout fix
- Responsive wrapping for FTP/Web addresses, QR options, settings button and shared directory paths.
- Android narrow-screen regression test added; Gradle/device verification pending.

## NextGen 2.8.3 — Responsive UI audit
- Minimum button heights and wrapping labels, compact one-row short actions, responsive action groups and scrollable dialog contents.
- Compact checksum label and complete hash values; adaptive document filters, navigation and cloud/cleaner labels.
- Source audit and ZIP validation; device and Gradle verification pending.

## NextGen 2.8.4 — Checksum button polish
- Restored the fingerprint icon, shortened the button label to Tính mã MD5/SHA, and kept compact horizontal spacing and adaptive height.
- Both actual checksum algorithms remain MD5 and SHA-256. Updated UI test expectations; device execution pending.

## NextGen 2.8.5 — Compact icon labels
- Checksum: fingerprint + Tính MD5/SHA-256.
- Compact labels/padding on PC settings, cleaner, wallpaper, Drive, extraction, duplicate cleanup and cancel actions; preserve icons and actual behavior.
- Updated UI test expectations, device/Gradle verification pending.
