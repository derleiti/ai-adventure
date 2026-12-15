"""Original geometric dungeon portal emblem; deterministic Android raster assets."""
from pathlib import Path
from PIL import Image, ImageDraw
root=Path(__file__).resolve().parents[1]/"app/src/main/res"
for density,n in {"mdpi":48,"hdpi":72,"xhdpi":96,"xxhdpi":144,"xxxhdpi":192}.items():
    im=Image.new("RGBA",(432,432),"#181323")
    d=ImageDraw.Draw(im)
    d.polygon([(216,36),(380,132),(380,300),(216,396),(52,300),(52,132)],fill="#30223d",outline="#dba85a",width=10)
    d.polygon([(216,90),(303,174),(303,324),(129,324),(129,174)],fill="#100e19",outline="#e6c27a",width=12)
    d.polygon([(216,126),(261,183),(216,244),(171,183)],fill="#f7cf80")
    d.polygon([(216,225),(241,283),(216,305),(191,283)],fill="#a95842")
    p=root/("mipmap-"+density);p.mkdir(parents=True,exist_ok=True)
    im.resize((n,n),Image.Resampling.LANCZOS).save(p/"ic_launcher.png")
    mask=Image.new("L",(432,432));ImageDraw.Draw(mask).ellipse((0,0,431,431),fill=255)
    im.putalpha(mask);im.resize((n,n),Image.Resampling.LANCZOS).save(p/"ic_launcher_round.png")
