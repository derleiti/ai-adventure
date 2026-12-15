import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"server"))
from leaderboard import Store,reserve_until,ACTIVE
import tempfile

def test_names_and_retirement():
    with tempfile.TemporaryDirectory() as d:
        s=Store(d+"/rank.db")
        a=s.register("Evil","Pull",now=100)
        s.submit(a["token"],{"rooms":9,"party":5},now=101)
        assert s.ranking(102)["active_players"]==1
        for first,last in [("evil","PULL"),("Ｅvil","Pull")]:
            try:s.register(first,last,now=103)
            except ValueError:pass
            else:raise AssertionError("duplicate")
        s.register("Brave","Bear",a["token"],now=104)
        assert s.ranking(105)["active_players"]==0
        try:s.register("Evil","Pull",now=105)
        except ValueError:pass
        else:raise AssertionError("reserved name")
        s.register("Evil","Pull",now=reserve_until(104))
        s.submit(a["token"],{"rooms":20},now=106)
        assert s.ranking(106+ACTIVE)["active_players"]==0
        s.retire(a["token"],now=107)
        try:s.submit(a["token"],{"rooms":99},now=108)
        except PermissionError:pass
        else:raise AssertionError("retired credential")

if __name__=="__main__":
    test_names_and_retirement()
    print("Leaderboard identity, expiry, uniqueness and retirement PASS")

def test_http_query_routes():
    import threading
    import urllib.request
    import urllib.error
    from leaderboard import handler, ThreadingHTTPServer
    with tempfile.TemporaryDirectory() as d:
        server = ThreadingHTTPServer(("127.0.0.1",0),handler(Store(d+"/http.db")))
        t = threading.Thread(target=server.serve_forever,daemon=True)
        t.start()
        base = "http://127.0.0.1:"+str(server.server_port)
        try:
            for path in ("/","/?utm_source=chatgpt.com","/index.html?x=1"):
                with urllib.request.urlopen(base+path,timeout=3) as response:
                    assert response.status == 200
                    assert response.headers.get_content_type() == "text/html"
                    assert b"AI Adventure" in response.read()
            for path in ("/health?x=1","/api/leaderboard?x=1"):
                with urllib.request.urlopen(base+path,timeout=3) as response:
                    assert response.status == 200
            try:
                urllib.request.urlopen(base+"/nonexistent?x=1",timeout=3)
                raise AssertionError("Unknown route accepted")
            except urllib.error.HTTPError as e:
                assert e.code == 404
        finally:
            server.shutdown()
            server.server_close()
            t.join()

if __name__=="__main__":
    test_http_query_routes()
    print("HTTP query routing PASS")


def test_calendar_revocation():
    from datetime import datetime, timezone
    def ts(y,m,d):
        return int(datetime(y,m,d,tzinfo=timezone.utc).timestamp())
    now=ts(2026,3,1)
    assert reserve_until(now)==ts(2026,6,1)
    assert reserve_until(ts(2026,11,30))>=ts(2027,2,28)
    with tempfile.TemporaryDirectory() as d:
        s=Store(d+"/rank.db")
        assert s.ranking(now)["active_players"]==0
        a=s.register("Guest","Knight",now=now)
        s.submit(a["token"],{"rooms":10},now=now)
        s.retire(a["token"],now=now)
        assert s.ranking(now)["active_players"]==0
        with s.db() as c:
            assert c.execute("SELECT COUNT(*) FROM players").fetchone()[0]==0
        try:s.register("Guest","Knight",now=reserve_until(now)-1)
        except ValueError:pass
        else:raise AssertionError("premature reuse")
        s.register("Guest","Knight",now=reserve_until(now))
if __name__=="__main__":
    test_calendar_revocation()
    print("Calendar retention, immediate deletion and guest access PASS")
