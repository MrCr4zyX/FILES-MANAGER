PRO FILES NEXTGEN 2.9 - DELETE MANAGER 4.0 (source patch)

1. Back up your project or commit to Git before installing.
2. Extract this ZIP into the Android project root (the folder containing app/ and gradlew.bat).
3. Run CHECK_DELETE_MANAGER_4_0.cmd. PASS means the source anchors are recognized, not that APK compiled.
4. Run APPLY_DELETE_MANAGER_4_0.cmd. Keep .delete-manager40-backup locally; do not commit it.
5. Build the APK with your usual GitHub Actions workflow. Update the app without uninstalling.
6. Use disposable files for testing. See DEVLOG/NEXTGEN29_DELETE_MANAGER_4_0_VI.md.
7. Roll back with ROLLBACK_DELETE_MANAGER_4_0.cmd if needed. It refuses rollback if the patched source changed.

Requires Windows PowerShell (built into Windows 10/11). No Python needed for applying.
Supports recognized NextGen 2.9 default or compatibility baseline, Diagnostic 3.1
and 3.2 Preview (the preview files remain untouched). STOP means do not force-overwrite.
The Python SQLite verification tool is OPTIONAL for developers only; not part of installation.
No APK included; Android compilation/test execution and MIUI hardware validation still required.
