#!/usr/bin/env python3
"""Add or remove diagnostic-only stage markers in NextGen 2.9 FileRepository."""
import argparse
from pathlib import Path
import re
import tempfile
import os

REL = Path("app/src/main/java/com/example/data/FileRepository.kt")
START = "    // BEGIN MEDIA_DELETE_TRACE_3_0\n"
END = "    // END MEDIA_DELETE_TRACE_3_0\n"
HELPER = START + '''    // Diagnostics only. No paths, file names, URI, content or permission changes.
    private fun traceMediaDelete(mediaCount: Int, stage: String) {
        if (android.os.Build.VERSION.SDK_INT != 30 || mediaCount == 0) return
        runCatching {
            android.util.Log.i("PROFilesDeleteTrace", "stage=$stage captured=$mediaCount")
        }
    }
''' + END + "\n"
MARK = " // MEDIA_DELETE_TRACE_3_0"

def insertion(s, anchor, stage, after=False):
    if s.count(anchor) != 1:
        raise ValueError("Anchor missing or ambiguous: " + anchor.strip())
    indent = anchor[:len(anchor)-len(anchor.lstrip(" "))]
    line = indent + 'traceMediaDelete(oldMedia.size, "' + stage + '")' + MARK + "\n"
    return s.replace(anchor, anchor + line if after else line + anchor, 1)

def notify(s, prefix, stage):
    match = re.findall(r"(?m)^" + prefix + r"MediaMutationSync\.notify(?:Removal)?\(context, oldMedia\)\n", s)
    if len(match) != 1:
        raise ValueError("Unknown media notification call")
    s = insertion(s, match[0], stage + "_BEGIN")
    return insertion(s, match[0], stage + "_RETURNED", after=True)

def add(s):
    if "MEDIA_DELETE_TRACE_3_0" in s:
        raise ValueError("Trace already present; use --remove first")
    start = s.index("    suspend fun moveToTrash(")
    middle = s.index("    /** Restore only a recorded TOP-LEVEL", start)
    pstart = s.index("    suspend fun deleteFilesPermanently(", middle)
    pend = s.index("    suspend fun emptyTrash(", pstart)
    t, p = s[start:middle], s[pstart:pend]
    for anchor, stage, after in [
        ("                        if (!target.exists() && original.renameTo(target)) {\n", "TRASH_RENAME_BEGIN", False),
        ("                            // Same-volume atomic rename.\n", "TRASH_RENAME_OK", True),
        ("                            SafeFileEngine.copyVerified(original, stage)\n", "TRASH_COPY_BEGIN", False),
        ("                            SafeFileEngine.verifySameTree(original, target)\n", "TRASH_COPY_VERIFIED", True),
        ('                            check(original.deleteRecursively()) { "Đã lưu bản sao trong Thùng rác nhưng chưa xóa hết nguồn." }\n', "TRASH_RAW_DELETE_BEGIN", False),
        ('                            check(original.deleteRecursively()) { "Đã lưu bản sao trong Thùng rác nhưng chưa xóa hết nguồn." }\n', "TRASH_RAW_DELETE_OK", True),
        ("                        movedCount++\n", "TRASH_REPORTED_OK", True),
    ]:
        t = insertion(t, anchor, stage, after)
    t = notify(t, "                        ", "TRASH_MEDIA_NOTIFY")
    anchors = ["                val deleted = target.exists() && target.deleteRecursively()" + suffix + "\n"
               for suffix in ("", " && !target.exists()")]
    valid = [a for a in anchors if p.count(a) == 1]
    if len(valid) != 1:
        raise ValueError("Unknown permanent delete call")
    anchor = valid[0]
    p = insertion(p, anchor, "PERMANENT_RAW_DELETE_BEGIN")
    p = insertion(p, anchor, "PERMANENT_RAW_DELETE_RETURNED", True)
    p = insertion(p, "                if (deleted) {\n", "PERMANENT_REPORTED_OK", True)
    p = notify(p, "                    ", "PERMANENT_MEDIA_NOTIFY")
    result = s[:start] + HELPER + t + s[middle:pstart] + p + s[pend:]
    if remove(result) != s:
        raise ValueError("Round-trip verification failed")
    return result

def remove(s):
    if s.count(HELPER) != 1:
        raise ValueError("Unknown/missing trace helper; refusing removal")
    s = s.replace(HELPER, "", 1)
    pattern = r'(?m)^ +traceMediaDelete\(oldMedia\.size, "[A-Z_]+"\)' + re.escape(MARK) + r'\n'
    s, count = re.subn(pattern, "", s)
    if count != 14 or "MEDIA_DELETE_TRACE_3_0" in s:
        raise ValueError(f"Unexpected marker count {count}; refusing removal")
    return s

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--root", type=Path, default=Path.cwd())
    ap.add_argument("--remove", action="store_true")
    ap.add_argument("--check", action="store_true", help="Verify only, do not write")
    a = ap.parse_args()
    path = a.root / REL
    raw = path.read_bytes()
    if b"\r\n" in raw:
        raise SystemExit("Unexpected CRLF baseline: no change written.")
    original = raw.decode("utf-8")
    try:
        modified = remove(original) if a.remove else add(original)
    except (ValueError, IndexError) as e:
        raise SystemExit(f"No change written: {e}")
    if not a.check:
        fd, tmp = tempfile.mkstemp(dir=path.parent)
        try:
            with os.fdopen(fd, "wb") as f:
                f.write(modified.encode("utf-8"))
            os.chmod(tmp, path.stat().st_mode & 0o777)
            os.replace(tmp, path)
        finally:
            if os.path.exists(tmp): os.unlink(tmp)
    print("PASS: " + ("check only" if a.check else "trace removed" if a.remove else "trace applied") + "; no other files touched")

if __name__ == "__main__":
    main()
