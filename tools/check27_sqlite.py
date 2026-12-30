"""Host-side verification of SQLite snapshot rank/keyset, not Android runtime."""
from pathlib import Path
import sqlite3, re, random
src=Path(__file__).resolve().parents[1]/'app/src/main/java/com/example/data/DirectoryPageEngine.kt'
s=src.read_text()
schema=re.search(r'db.execSQL\("(CREATE TABLE staging.*?)"\)',s).group(1)
pages=re.search(r'db.execSQL\("(CREATE TABLE pages.*?)"\)',s).group(1)
query=re.search(r'sql.rawQuery\("(SELECT name FROM pages.*?)"',s).group(1)
sql=re.search(r'db.execSQL\("(INSERT INTO pages\(name\).*?)"\)',s).group(1)
r=random.Random(27)
rows=[(f'f{i:05d}.{"txt" if i%2 else "jpg"}', int(i%13==0),r.randrange(1000000)) for i in range(50000)]
rows += [("😀.txt",0,9),("\ue000.txt",0,9),("A.txt",0,5),("a.txt",0,5),("Tài liệu.pdf",0,2)]
def key(s): return s.encode('utf-16-be')
db=sqlite3.connect(':memory:')
db.execute(schema);db.execute(pages)
db.executemany('INSERT INTO staging VALUES(?,?,?,?,?,?)',[(n,d,key(n.lower()),key('' if d else n.rsplit('.',1)[-1]),num,key(n)) for n,d,num in rows])
for field,sort in [('name','name_key {o}'),('type','type_key {o}, name_key {o}'),('number','num {o}')]:
 for direction in ('ASC','DESC'):
  db.execute('DELETE FROM pages')
  db.execute(sql.replace('$sort',sort.format(o=direction)))
  count=db.execute('SELECT count(*) FROM pages').fetchone()[0]
  actual=[]
  for off in range(0,count,300):
   actual.extend(x[0] for x in db.execute(query,(off,300)))
  f=lambda row: key(row[0].lower()) if field=='name' else (key('' if row[1] else row[0].rsplit('.',1)[-1]),key(row[0].lower())) if field=='type' else row[2]
  # Python stable sorts simulate comparator folder first; final tie name ascending
  expected=sorted(rows,key=lambda x:key(x[0]))
  expected.sort(key=f,reverse=direction=='DESC')
  expected.sort(key=lambda x:-x[1])
  assert actual==[x[0] for x in expected] and len(set(actual))==count
  assert 'INTEGER PRIMARY KEY' in ' '.join(str(x) for x in db.execute('EXPLAIN QUERY PLAN '+query,(0,300)))
  print(f'PASS {field} {direction}: {count} names, no gaps/duplicates; keyset indexed')
