# Installer R2 — 01/01/2027

Fixes STOP: Invalid patch rule count, caused most likely by the root JSON array being emitted as a single object in Windows PowerShell 5.1. The same array parsing pattern in rollback has also been corrected. JSON is parsed under a named property; each element is explicitly emitted. If an unexpected count occurs, the installer prints expected and actual counts.

This is an installer-only fix. Extract the ZIP into the existing Android project root containing CHECK_DELETE_MANAGER_4_0.cmd. Replace tools/delete40/apply.ps1. Keep the original rules.json and the rest of the original patch. Run CHECK_DELETE_MANAGER_4_0.cmd again. If PASS, run APPLY_DELETE_MANAGER_4_0.cmd. No Python required.

Validation: Original rules.json has 5 rules. Wrapped JSON parse and source transformation tested locally against the saved Diagnostic 3.1 baseline; results exactly match the previous 4.0 source patch. Legacy backup manifest format with 6 entries tested structurally. Direct PowerShell runtime execution was not possible in this Linux environment. Android APK compilation remains unverified. No change to source optimizations, diagnostic or application behavior.
