"""Host-only installer regression checks. Run from this tools directory or repo root."""
import hashlib
import importlib.util
from pathlib import Path
import subprocess
import tempfile
import sys

SCRIPT=Path(__file__).with_name("apply_diagnostic31.py").resolve()
spec=importlib.util.spec_from_file_location("installer",SCRIPT)
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)

def fixture(root, repo, media, ui):
    originals={m.REPO:repo,m.MEDIA:media,m.UI:ui}
    for rel,raw in originals.items():
        p=root/rel;p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(raw)
    return originals

def run(root,*args,ok=True):
    r=subprocess.run([sys.executable,str(SCRIPT),"--root",str(root),*args],capture_output=True,text=True)
    assert (r.returncode==0)==ok,(r.stdout,r.stderr)
    return r

def test_variant(name,repo,media,ui):
    with tempfile.TemporaryDirectory() as d:
        root=Path(d); original=fixture(root,repo,media,ui)
        run(root,"--check")
        assert all((root/p).read_bytes()==b for p,b in original.items())
        run(root)
        repo1=(root/m.REPO).read_bytes().decode("utf-8-sig")
        media1=(root/m.MEDIA).read_bytes().decode("utf-8-sig")
        assert "DeleteDiag.Operation.TRASH" in repo1 and "DeleteDiag.Operation.PERMANENT" in repo1
        assert "MediaDeleteDiagnostics.Stage.SCAN_SUBMITTED" in media1
        assert "MEDIA_DELETE_TRACE_3_0" not in repo1
        assert (root/m.UI).read_text().count("MediaDeleteDiagnosticSettings()")==1
        assert all((root/p).exists() for p in m.NEW)
        run(root,ok=False)
        run(root,"--remove","--check")
        # A concurrent independent edit must not be overwritten by rollback.
        f=root/m.UI; before=f.read_bytes();f.write_bytes(before+b"\n// independent edit\n")
        run(root,"--remove",ok=False)
        assert f.read_bytes().endswith(b"// independent edit\n")
        f.write_bytes(before)
        run(root,"--remove")
        assert all((root/p).read_bytes()==b for p,b in original.items())
        assert not any((root/p).exists() for p in m.NEW)
        print("PASS",name,"preflight, apply, duplicate reject, edited-source rollback reject, byte-exact restore")

def main():
    if len(sys.argv)!=2:
        print("Usage: python tools/test_diagnostic31_patch.py <NextGen 2.9 source root>");return
    root=Path(sys.argv[1])
    r=(root/m.REPO).read_bytes();media=(root/m.MEDIA).read_bytes();ui=(root/m.UI).read_bytes()
    test_variant("provided source",r,media,ui)
    if b"\r\n" not in r+media+ui:
        test_variant("CRLF",*(x.replace(b"\n",b"\r\n") for x in [r,media,ui]))
    with tempfile.TemporaryDirectory() as d:
        tmp=Path(d);original=fixture(tmp,r,media,ui.replace(b"onClick = onOpenCopyQueue",b"onClick = changedAnchor"))
        run(tmp,ok=False)
        assert all((tmp/p).read_bytes()==b for p,b in original.items())
        assert not (tmp/m.BACKUP).exists()
        print("PASS fail-closed unknown settings anchor")

if __name__=="__main__":main()
