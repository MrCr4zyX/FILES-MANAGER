"""Developer-only SQLite verification on the DAO SQL as packaged; not needed to install."""
import sqlite3, re, json, time, sys
from pathlib import Path
root=Path(sys.argv[1]) if len(sys.argv)>1 else Path('.')
src=(root/'app/src/main/java/com/example/data/index/FileIndexDatabase.kt').read_text()
old=re.search(r'@Query\("([^"]+)"\)\s+suspend fun deleteSubtree\(',src).group(1)
new=re.search(r'@Query\("([^"]+)"\)\s+suspend fun deleteMutationSubtree\(',src).group(1)
mark=re.search(r'@Query\("""\s*(UPDATE indexed_roots SET is_complete = 0.*?)"""\)\s+suspend fun markDeletedParentsIncomplete\(',src,re.S).group(1)
db=sqlite3.connect(':memory:')
db.executescript('CREATE TABLE indexed_files(path TEXT NOT NULL UNIQUE); CREATE TABLE indexed_roots(root_path TEXT PRIMARY KEY,is_complete INTEGER,completed_at_ms INTEGER,root_last_modified_ms INTEGER);')
names=['/storage/A','/storage/A/a','/storage/A/a/b','/storage/A-old','/storage/A0','/storage/Aé','/storage/A%','/storage/A%/x','/storage/A_','/storage/A_/x','/storage/Ảnh','/storage/Ảnh/a','/storage/Ảnh0','/storage/Ảnh2','/storage/A/😀']
for p in ['/storage/A','/storage/A%','/storage/A_','/storage/Ảnh','/storage/absent','/storage/A/a']:
    for q,params in [(old,dict(path=p,subtreePrefix=p+'/%')),(new,dict(path=p,lower=p+'/',upper=p+'0'))]:
        db.execute('DELETE FROM indexed_files')
        db.executemany('INSERT INTO indexed_files VALUES (?)',[(x,) for x in names])
        db.execute(q,params)
        kept={x[0] for x in db.execute('SELECT path FROM indexed_files')}
        assert kept=={x for x in names if x!=p and not x.startswith(p+'/')},(p,kept)
    print('PASS literal subtree:',p)
db.executemany('INSERT INTO indexed_roots VALUES (?,?,?,?)',[(x,1,100,100) for x in ['/storage','/storage/A','/storage/A/sub','/storage/A-old']])
assert db.execute(mark,dict(targetPath='/storage/A',sep='/')).rowcount==3
assert db.execute(mark,dict(targetPath='/storage/A',sep='/')).rowcount==0
assert db.execute("SELECT is_complete FROM indexed_roots WHERE root_path='/storage/A-old'").fetchone()==(1,)
# A root completed again by the indexer must be marked again.
db.execute("UPDATE indexed_roots SET is_complete=1,completed_at_ms=101,root_last_modified_ms=101 WHERE root_path='/storage/A'")
assert db.execute(mark,dict(targetPath='/storage/A',sep='/')).rowcount==1
print('PASS idempotent mark; concurrent re-completion is invalidated again')
rows=[('/storage/camera/image_%06d.jpg'%i,) for i in range(60000)]
print('EXPLAIN old:',list(db.execute('EXPLAIN QUERY PLAN '+old,dict(path=rows[0][0],subtreePrefix=rows[0][0]+'/%'))))
print('EXPLAIN new:',list(db.execute('EXPLAIN QUERY PLAN '+new,dict(path=rows[0][0],lower=rows[0][0]+'/',upper=rows[0][0]+'0'))))
timings={}
for label,q in [('old',old),('new',new)]:
    db.execute('DELETE FROM indexed_files'); db.executemany('INSERT INTO indexed_files VALUES (?)',rows)
    t=time.perf_counter()
    for (p,) in rows[:200]:
        db.execute(q,dict(path=p,subtreePrefix=p+'/%',lower=p+'/',upper=p+'0'))
    db.commit()
    timings[label]=time.perf_counter()-t
    assert db.execute('SELECT COUNT(*) FROM indexed_files').fetchone()==(len(rows)-200,)
print('PASS 200 deletes / 60000 rows; local in-memory seconds:',json.dumps(timings))
