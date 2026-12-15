import sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"server"))
from leaderboard import Store,RETENTION,ACTIVE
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
        s.register("Evil","Pull",now=104+RETENTION)
        s.submit(a["token"],{"rooms":20},now=106)
        assert s.ranking(106+ACTIVE)["active_players"]==0
        s.retire(a["token"],now=107)
        try:s.submit(a["token"],{"rooms":99},now=108)
        except PermissionError:pass
        else:raise AssertionError("retired credential")

if __name__=="__main__":
    test_names_and_retirement()
    print("Leaderboard identity, expiry, uniqueness and retirement PASS")
