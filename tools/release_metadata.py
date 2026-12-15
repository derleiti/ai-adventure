#!/usr/bin/env python3
import hashlib,json,re,subprocess,sys
from pathlib import Path
apk=Path(sys.argv[1]); output=Path(sys.argv[2])
badging=subprocess.check_output(['aapt','dump','badging',str(apk)],text=True)
m=re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",badging)
assert m and m[1]=='me.ailinux.adventure'
assert re.fullmatch(r'\d+\.\d+\.\d+',m[3])
assert apk.name=='ai-adventure.apk'
data=dict(packageName=m[1],versionCode=int(m[2]),versionName=m[3],asset=apk.name,size=apk.stat().st_size,sha256=hashlib.sha256(apk.read_bytes()).hexdigest())
output.write_text(json.dumps(data,indent=2)+'\n')
print(json.dumps(data))
