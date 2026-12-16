"""Standalone opt-in leaderboard, no account/password or personal data required."""
from urllib.parse import urlsplit
import calendar
from datetime import datetime, timezone
import hashlib
import html
import json
import re
import secrets
import sqlite3
import time
import unicodedata
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import os

def reserve_until(now):
    # Three calendar months in UTC, never shorter than the previous 90-day policy.
    start = datetime.fromtimestamp(now, timezone.utc)
    year, month = divmod(start.year * 12 + start.month - 1 + 3, 12)
    month += 1
    end = start.replace(year=year, month=month,
                        day=min(start.day, calendar.monthrange(year, month)[1]))
    return max(now + 90 * 86400, int(end.timestamp()))

ACTIVE = 30 * 86400
METRICS = {"rooms": 1000000, "monsters": 10000000, "chapter": 100001,
           "party": 5, "power": 1000000}

def name_part(s):
    if not isinstance(s, str):
        raise ValueError("Invalid name")
    s = unicodedata.normalize("NFKC", s).strip()
    if not 2 <= len(s) <= 24 or not s[0].isalpha() or not s[-1].isalpha() or any(
            not (c.isalpha() or c in "-'") for c in s):
        raise ValueError("Choose a fictional first and last name, 2–24 letters each")
    return s

def token_hash(token):
    if not isinstance(token,str) or not re.fullmatch(r"[a-f0-9]{64}",token):
        raise PermissionError("Invalid device credential")
    return hashlib.sha256(token.encode()).hexdigest()

class Store:
    def __init__(self,path):
        self.path=path
        with self.db() as c:
            c.executescript("""
            CREATE TABLE IF NOT EXISTS players(id TEXT PRIMARY KEY, name TEXT NOT NULL,
                name_key TEXT NOT NULL UNIQUE, seen INTEGER NOT NULL, stats TEXT NOT NULL DEFAULT '{}');
            CREATE TABLE IF NOT EXISTS reserved(name_key TEXT PRIMARY KEY, expires INTEGER NOT NULL);
            """)
    def db(self):
        c=sqlite3.connect(self.path,timeout=10)
        c.row_factory=sqlite3.Row
        return c
    def register(self,first,last,token=None,now=None):
        now=int(time.time() if now is None else now)
        name=name_part(first)+" "+name_part(last)
        key=name.casefold()
        credential=token or secrets.token_hex(32)
        identity=token_hash(credential)
        with self.db() as c:
            c.execute("BEGIN IMMEDIATE")
            c.execute("DELETE FROM reserved WHERE expires<=?",(now,))
            old=c.execute("SELECT * FROM players WHERE id=?",(identity,)).fetchone()
            if token and not old: raise PermissionError("Unknown device credential")
            if old and old["name_key"]==key: return {"name":old["name"],"token":credential}
            if c.execute("SELECT 1 FROM players WHERE name_key=?",(key,)).fetchone() or c.execute(
                    "SELECT 1 FROM reserved WHERE name_key=?",(key,)).fetchone():
                raise ValueError("Name unavailable")
            if old:
                c.execute("INSERT OR REPLACE INTO reserved VALUES (?,?)",(old["name_key"],reserve_until(now)))
                c.execute("UPDATE players SET name=?,name_key=?,seen=?,stats='{}' WHERE id=?",(name,key,now,identity))
            else:
                c.execute("INSERT INTO players VALUES (?,?,?,?,?)",(identity,name,key,now,"{}"))
        return {"name":name,"token":credential}
    def submit(self,token,stats,now=None):
        now=int(time.time() if now is None else now)
        identity=token_hash(token)
        if not isinstance(stats,dict): raise ValueError("Invalid statistics")
        clean={}
        for key,limit in METRICS.items():
            n=stats.get(key,0)
            if type(n) is not int or not 0<=n<=limit: raise ValueError("Invalid "+key)
            clean[key]=n
        with self.db() as c:
            c.execute("BEGIN IMMEDIATE")
            old=c.execute("SELECT * FROM players WHERE id=?",(identity,)).fetchone()
            if not old: raise PermissionError("Unknown device credential")
            previous=json.loads(old["stats"])
            for key in METRICS: clean[key]=max(clean[key],previous.get(key,0))
            c.execute("UPDATE players SET stats=?,seen=? WHERE id=?",(json.dumps(clean),now,identity))
        return {"ok":True}
    def retire(self,token,now=None):
        now=int(time.time() if now is None else now)
        identity=token_hash(token)
        with self.db() as c:
            c.execute("BEGIN IMMEDIATE")
            old=c.execute("SELECT name_key FROM players WHERE id=?",(identity,)).fetchone()
            if not old: raise PermissionError("Unknown device credential")
            c.execute("INSERT OR REPLACE INTO reserved VALUES (?,?)",(old[0],reserve_until(now)))
            c.execute("DELETE FROM players WHERE id=?",(identity,))
        return {"ok":True}
    def ranking(self,now=None):
        now=int(time.time() if now is None else now)
        with self.db() as c:
            rows=c.execute("SELECT name,stats FROM players WHERE seen>? AND stats!='{}'",(now-ACTIVE,)).fetchall()
        entries=[{"name":r["name"],**json.loads(r["stats"])} for r in rows]
        return {"verification":"client-reported","active_days":30,"active_players":len(entries),
                "rankings":{k:sorted(entries,key=lambda r:(-r.get(k,0),r["name"]))[:100] for k in METRICS}}

def handler(store):
    class Handler(BaseHTTPRequestHandler):
        def reply(self,status,data,mime="application/json"):
            body=(json.dumps(data,ensure_ascii=False) if mime=="application/json" else data).encode()
            self.send_response(status);self.send_header("Content-Type",mime+"; charset=utf-8")
            self.send_header("Content-Length",str(len(body)));self.send_header("Cache-Control","no-store")
            self.send_header("X-Content-Type-Options","nosniff");self.end_headers();self.wfile.write(body)
        def do_GET(self):
            path = urlsplit(self.path).path
            if path=="/api/leaderboard": return self.reply(200,store.ranking())
            if path=="/health": return self.reply(200,{"ok":True})
            if path not in ("/", "/index.html"): return self.reply(404,{"error":"Not found"})
            data=store.ranking()
            page='<meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>AI Adventure Rankings</title><style>body{background:#15131f;color:#eee;font:16px system-ui;max-width:900px;margin:2em auto;padding:1em}table{width:100%;border-collapse:collapse}td,th{padding:.5em;border-bottom:1px solid #444;text-align:left}h2{color:#ffca80}</style><h1>AI Adventure</h1><p><a style="color:#ffca80" href="https://github.com/derleiti/ai-adventure/releases/latest/download/ai-adventure.apk">Download the latest stable Android APK</a></p><p>Active players · client-reported, unverified statistics</p>'
            for metric,rows in data["rankings"].items():
                page+=f"<h2>{html.escape(metric.title())}</h2><table><tr><th>Rank</th><th>Adventurer</th><th>Best</th></tr>"
                for i,row in enumerate(rows,1):
                    page+=f"<tr><td>{i}</td><td>{html.escape(row['name'])}</td><td>{row.get(metric,0)}</td></tr>"
                page+="</table>"
            self.reply(200,page,"text/html")
        def do_POST(self):
            try:
                length=int(self.headers.get("Content-Length","0"))
                if not 0<length<=8192: return self.reply(413,{"error":"Invalid body size"})
                data=json.loads(self.rfile.read(length))
                token=self.headers.get("Authorization","").removeprefix("Bearer ")
                if self.path=="/api/register": result=store.register(data.get("first"),data.get("last"),token or None)
                elif self.path=="/api/stats": result=store.submit(token,data)
                elif self.path=="/api/retire": result=store.retire(token)
                else: return self.reply(404,{"error":"Not found"})
                self.reply(200,result)
            except PermissionError: self.reply(401,{"error":"Invalid device credential"})
            except (ValueError,TypeError,AttributeError): self.reply(400,{"error":"Invalid request or unavailable name"})
        def log_message(self,*args): pass
    return Handler

if __name__=="__main__":
    os.umask(0o077)
    path=Path(os.environ.get("ADVENTURE_DB","leaderboard.sqlite3"))
    ThreadingHTTPServer((os.environ.get("ADVENTURE_BIND","127.0.0.1"),int(os.environ.get("ADVENTURE_PORT","18765"))),handler(Store(path))).serve_forever()
