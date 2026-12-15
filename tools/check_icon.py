"""Check source icon contract and compiled APK resource references."""
import os,re,sys,subprocess,struct,zipfile
from pathlib import Path
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]/"app/src/main"
ns="{http://schemas.android.com/apk/res/android}"
app=ET.parse(root/"AndroidManifest.xml").getroot().find("application")
for attr,name in (("icon","ic_launcher"),("roundIcon","ic_launcher_round")):
    assert app.get(ns+attr)=="@mipmap/"+name,"Wrong manifest icon"
    adaptive=ET.parse(root/"res/mipmap-anydpi-v26"/(name+".xml")).getroot()
    assert adaptive.tag=="adaptive-icon"
    assert adaptive.find("foreground").get(ns+"drawable")=="@drawable/ic_adventure_foreground"
    assert adaptive.find("background").get(ns+"drawable")=="@color/adventure_icon_background"
    for density,n in {"mdpi":48,"hdpi":72,"xhdpi":96,"xxhdpi":144,"xxxhdpi":192}.items():
        b=(root/"res"/("mipmap-"+density)/(name+".png")).read_bytes()
        assert b[:8]==b"\x89PNG\r\n\x1a\n" and struct.unpack(">II",b[16:24])==(n,n),"Wrong icon dimensions"
if len(sys.argv)>1:
    apk=sys.argv[1]
    aapt2=os.environ.get("AAPT2","aapt2")
    resources=subprocess.check_output([aapt2,"dump","resources",apk],text=True)
    manifest=subprocess.check_output([aapt2,"dump","xmltree",apk,"--file","AndroidManifest.xml"],text=True)
    with zipfile.ZipFile(apk) as z:
        for name in ("ic_launcher","ic_launcher_round","ic_adventure_foreground"):
            m=re.search(r"resource (0x[0-9a-f]+) (?:mipmap|drawable)/"+name+r"\s*\n(.*?)(?=\n\s*resource |\Z)",resources,re.S)
            assert m,"Missing compiled icon "+name
            files=re.findall(r"\(file\) (\S+)",m[2])
            assert len(files)>=(6 if name.startswith("ic_launcher") else 1),"Missing icon variants"
            for f in files: assert z.getinfo(f).file_size>0
            if name.startswith("ic_launcher"):
                attr="roundIcon" if name.endswith("_round") else "icon"
                assert re.search(r"android:"+attr+r"[^\n]*"+m[1],manifest),"Wrong compiled manifest icon"
print("Icon contract PASS")
