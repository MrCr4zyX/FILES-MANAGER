#!/usr/bin/env python3
"""Install Diagnostic Engine 3.1 without overwriting unrelated NextGen code."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import tempfile

BASE = Path("app/src/main/java/com/example")
REPO = BASE / "data/FileRepository.kt"
MEDIA = BASE / "util/MediaMutationSync.kt"
UI = BASE / "ui/components/DialogsAndSheets.kt"
PAYLOAD = Path(__file__).resolve().parent / "diagnostic31_payload"
NEW = {
    BASE / "util/MediaDeleteDiagnostics.kt": "MediaDeleteDiagnostics.kt",
    BASE / "ui/components/MediaDeleteDiagnosticSettings.kt": "MediaDeleteDiagnosticSettings.kt",
    Path("app/src/test/java/com/example/MediaDeleteDiagnosticsTest.kt"): "MediaDeleteDiagnosticsTest.kt",
}
BACKUP = Path(".diagnostic31-backup")

def replace(s, anchor, value):
    if s.count(anchor) != 1:
        raise ValueError("Missing or ambiguous anchor: " + anchor.strip()[:130])
    return s.replace(anchor, value, 1)

def insert(s, anchor, line, after=False):
    # Kotlin block indent follows the matched anchor.
    indent = anchor[:len(anchor)-len(anchor.lstrip(" "))]
    value = indent + line + "\n"
    return replace(s, anchor, anchor + value if after else value + anchor)

def mark(s, anchor, stage, after=False, extras=""):
    return insert(s, anchor, f"DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.{stage}{extras})", after)

def upgrade_old_trace(s):
    if "MEDIA_DELETE_TRACE_3_0" not in s:
        return s
    helper = '''    // BEGIN MEDIA_DELETE_TRACE_3_0
    // Diagnostics only. No paths, file names, URI, content or permission changes.
    private fun traceMediaDelete(mediaCount: Int, stage: String) {
        if (android.os.Build.VERSION.SDK_INT != 30 || mediaCount == 0) return
        runCatching {
            android.util.Log.i("PROFilesDeleteTrace", "stage=$stage captured=$mediaCount")
        }
    }
    // END MEDIA_DELETE_TRACE_3_0

'''
    s = replace(s, helper, "")
    s, n = re.subn(r'(?m)^ +traceMediaDelete\(oldMedia\.size, "[A-Z_]+"\) // MEDIA_DELETE_TRACE_3_0\n', "", s)
    if n != 14 or "MEDIA_DELETE_TRACE_3_0" in s:
        raise ValueError("Unknown 3.0 trace; remove it with original --remove first.")
    return s

def notify_repo(s, spaces):
    m = re.findall(r"(?m)^" + spaces + r"MediaMutationSync\.notify(?:Removal)?\(context, oldMedia\)\n", s)
    if len(m) != 1:
        raise ValueError("Unknown repository media notification")
    anchor = m[0]
    s = mark(s, anchor, "MEDIA_NOTIFY_BEGIN")
    s = mark(s, anchor, "MEDIA_NOTIFY_RETURNED", True)
    return replace(s, anchor, anchor.replace("oldMedia)", "oldMedia, diagnosticTrace)"))

def patch_repo(s):
    s = upgrade_old_trace(s)
    s = replace(s, "import com.example.util.MediaMutationSync\n",
        "import com.example.util.MediaMutationSync\nimport com.example.util.MediaDeleteDiagnostics as DeleteDiag\n")
    start = s.index("    suspend fun moveToTrash(")
    middle = s.index("    /** Restore only a recorded TOP-LEVEL", start)
    pstart = s.index("    suspend fun deleteFilesPermanently(", middle)
    pend = s.index("    suspend fun emptyTrash(", pstart)
    t, p = s[start:middle], s[pstart:pend]
    anchor = "                    val oldMedia = MediaMutationSync.capture(context, original)\n"
    t = insert(t, anchor, "val diagnosticTrace = DeleteDiag.begin(context, original.absolutePath, DeleteDiag.Operation.TRASH)")
    t = mark(t, anchor, "CAPTURED", True, ", oldMedia.size")
    for anchor, stage, after in [
        ("                        if (!target.exists() && original.renameTo(target)) {\n", "RENAME_BEGIN", False),
        ("                            // Same-volume atomic rename.\n", "RENAME_OK", True),
        ("                            SafeFileEngine.copyVerified(original, stage)\n", "COPY_BEGIN", False),
        ("                            SafeFileEngine.verifySameTree(original, target)\n", "COPY_VERIFIED", True),
        ('                            check(original.deleteRecursively()) { "Đã lưu bản sao trong Thùng rác nhưng chưa xóa hết nguồn." }\n', "RAW_DELETE_BEGIN", False),
        ('                            check(original.deleteRecursively()) { "Đã lưu bản sao trong Thùng rác nhưng chưa xóa hết nguồn." }\n', "RAW_DELETE_OK", True),
        ("                        movedCount++\n", "REPORTED_OK", True),
    ]:
        t = mark(t, anchor, stage, after)
    t = notify_repo(t, "                        ")
    anchor = "                val oldMedia = MediaMutationSync.capture(context, target)\n"
    p = insert(p, anchor, "val diagnosticTrace = DeleteDiag.begin(context, target.absolutePath, DeleteDiag.Operation.PERMANENT)")
    p = mark(p, anchor, "CAPTURED", True, ", oldMedia.size")
    anchors = ["                val deleted = target.exists() && target.deleteRecursively()" + suffix + "\n"
               for suffix in ("", " && !target.exists()")]
    valid = [a for a in anchors if p.count(a) == 1]
    if len(valid) != 1: raise ValueError("Unknown permanent delete call")
    anchor = valid[0]
    p = mark(p, anchor, "RAW_DELETE_BEGIN")
    p = insert(p, anchor, "DeleteDiag.mark(context, diagnosticTrace, if (deleted) DeleteDiag.Stage.RAW_DELETE_OK else DeleteDiag.Stage.RAW_DELETE_FAILED)", True)
    p = mark(p, "                    deletedCount++\n", "REPORTED_OK", True)
    p = notify_repo(p, "                    ")
    return s[:start] + t + s[middle:pstart] + p + s[pend:]

def patch_media(s):
    # Keep public two-argument APIs unchanged; add internal diagnostic overloads.
    sig = "    fun notify(context: Context, paths: Collection<String>) {\n"
    s = replace(s, sig, """    fun notify(context: Context, paths: Collection<String>) = notify(context, paths, null)

    internal fun notify(context: Context, paths: Collection<String>, trace: MediaDeleteDiagnostics.Trace?) {
""")
    anchor = "        eligible.chunked(128).forEach { batch ->\n"
    s = insert(s, anchor, "if (eligible.isEmpty()) MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.MEDIA_NO_ELIGIBLE)")
    scan = "            runCatching { MediaScannerConnection.scanFile(context.applicationContext, batch.toTypedArray(), null, null) }\n"
    s = replace(s, scan, """            MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.SCAN_BEGIN, batch.size)
            runCatching { MediaScannerConnection.scanFile(context.applicationContext, batch.toTypedArray(), null, null) }
                .onSuccess { MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.SCAN_SUBMITTED, batch.size) }
                .onFailure { MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.SCAN_FAILED, batch.size) }
""")
    sig = "    fun notifyRemoval(context: Context, paths: Collection<String>) {\n"
    if sig in s:
        s = replace(s, sig, """    fun notifyRemoval(context: Context, paths: Collection<String>) = notifyRemoval(context, paths, null)

    internal fun notifyRemoval(context: Context, paths: Collection<String>, trace: MediaDeleteDiagnostics.Trace?) {
""")
        s = replace(s, "        if (eligible.isEmpty()) return\n", """        if (eligible.isEmpty()) {
            MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.MEDIA_NO_ELIGIBLE)
            return
        }
""")
        s = replace(s, "            notify(context, eligible)\n", "            notify(context, eligible, trace)\n")
        s = replace(s, "        notify(context, needsScan)\n", """        MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.MEDIA_RECONCILE_COUNTS, eligible.size, needsScan.size)
        notify(context, needsScan, trace)
""")
    return s

def patch_ui(s):
    anchor = '                    OutlinedButton(onClick = onOpenCopyQueue) { Text("Hàng đợi sao chép / Khôi phục") }\n'
    return replace(s, anchor, anchor + "                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)\n                    MediaDeleteDiagnosticSettings()\n")

def digest(b): return hashlib.sha256(b).hexdigest()

def atomic(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temp = tempfile.mkstemp(dir=path.parent)
    try:
        with os.fdopen(fd, "wb") as f: f.write(data)
        if path.exists(): os.chmod(temp, path.stat().st_mode & 0o777)
        os.replace(temp, path)
    finally:
        if os.path.exists(temp): os.unlink(temp)

def transform(raw, fn):
    # Preserve BOM and CRLF on Windows, if the source uses them consistently.
    bom = raw.startswith(b"\xef\xbb\xbf")
    s = raw.decode("utf-8-sig")
    crlf = "\r\n" in s
    if crlf and "\n" in s.replace("\r\n", ""): raise ValueError("Mixed newline styles")
    s = s.replace("\r\n", "\n")
    if "MediaDeleteDiagnostics" in s or "MediaDeleteDiagnosticSettings()" in s: raise ValueError("3.1 already present or conflicting")
    out = fn(s)
    if crlf: out = out.replace("\n", "\r\n")
    return (b"\xef\xbb\xbf" if bom else b"") + out.encode("utf-8")

def plan(root):
    if (root/BACKUP).exists(): raise ValueError("Backup exists; remove previous patch first.")
    changes = {}
    for rel, fn in [(REPO,patch_repo),(MEDIA,patch_media),(UI,patch_ui)]:
        raw=(root/rel).read_bytes()
        changes[rel]=(raw,transform(raw,fn))
    for rel,name in NEW.items():
        if (root/rel).exists(): raise ValueError("Refusing to overwrite " + str(rel))
        changes[rel]=(None,(PAYLOAD/name).read_bytes())
    # Both routes must match the helper actually present.
    media = changes[MEDIA][1]
    repo = changes[REPO][1]
    if b"notifyRemoval(context, oldMedia, diagnosticTrace)" in repo and b"internal fun notifyRemoval(" not in media:
        raise ValueError("Repository and MediaMutationSync baselines do not match")
    return changes

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--root",type=Path,default=Path.cwd())
    ap.add_argument("--check",action="store_true")
    ap.add_argument("--remove",action="store_true")
    args=ap.parse_args()
    root=args.root.resolve()
    backup=root/BACKUP
    if args.remove:
        data=json.loads((backup/"manifest.json").read_text())
        allowed={str(x) for x in [REPO,MEDIA,UI,*NEW]}
        if set(data)!=allowed: raise ValueError("Unexpected backup manifest")
        for name,meta in data.items():
            if digest((root/name).read_bytes())!=meta["after"]: raise ValueError("Edited since patch: "+name)
            if meta["before"] is not None and digest((backup/name).read_bytes())!=meta["before"]: raise ValueError("Damaged backup: "+name)
        if not args.check:
            for name,meta in data.items():
                if meta["before"] is None: (root/name).unlink()
                else: atomic(root/name,(backup/name).read_bytes())
            shutil.rmtree(backup)
        print("PASS: removal checked" if args.check else "PASS: original source restored")
        return
    changes=plan(root)
    if args.check:
        print("PASS: compatible source; no files written");return
    backup.mkdir()
    manifest={}
    for rel,(before,after) in changes.items():
        if before is not None: atomic(backup/rel,before)
        manifest[str(rel)]={"before":None if before is None else digest(before),"after":digest(after)}
    atomic(backup/"manifest.json",json.dumps(manifest,indent=2).encode())
    installed=[]
    try:
        for rel,(before,after) in changes.items():
            atomic(root/rel,after); installed.append(rel)
    except Exception:
        for rel in reversed(installed):
            before=changes[rel][0]
            if before is None: (root/rel).unlink()
            else: atomic(root/rel,before)
        shutil.rmtree(backup)
        raise
    print("PASS: Diagnostic Engine 3.1 applied (6 source/test files). Backup: .diagnostic31-backup")

if __name__=="__main__":
    try: main()
    except (ValueError, OSError, KeyError) as exc: raise SystemExit("STOP: " + str(exc))
