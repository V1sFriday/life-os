"""Create public APK + update manifest. Never reads or packages signing secrets."""
import argparse
import hashlib
import json
import shutil
import zipfile
from pathlib import Path
from urllib.parse import urlsplit

ROOT=Path(__file__).resolve().parents[1]

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--apk',type=Path,default=ROOT/'app/build/outputs/apk/release/app-release.apk')
    p.add_argument('--metadata',type=Path,default=ROOT/'app/build/outputs/apk/release/output-metadata.json')
    p.add_argument('--apk-url',required=True,help='Final HTTPS download URL of this exact APK')
    p.add_argument('--notes-file',type=Path,required=True)
    p.add_argument('--output',type=Path,default=ROOT/'release-output')
    args=p.parse_args()
    u=urlsplit(args.apk_url)
    if u.scheme!='https' or not u.hostname or u.username or u.password or u.fragment or any(c.isspace() for c in args.apk_url):
        p.error('--apk-url must be a public HTTPS URL without credentials or fragment')
    meta=json.loads(args.metadata.read_text(encoding='utf-8'))
    if meta.get('applicationId')!='cn.lifeos.app' or len(meta['elements'])!=1:
        p.error('Expected metadata for one universal LIFE OS APK')
    version=meta['elements'][0]
    if not args.apk.is_file() or not 0<args.apk.stat().st_size<=250*1024*1024:
        p.error('APK is missing, empty or larger than 250 MiB')
    with zipfile.ZipFile(args.apk) as z:
        if z.testzip() is not None or 'AndroidManifest.xml' not in z.namelist():
            p.error('APK ZIP structure is invalid')
    notes=args.notes_file.read_text(encoding='utf-8').strip()
    if len(notes)>8000: p.error('Release notes exceed 8000 characters')
    digest=hashlib.sha256(args.apk.read_bytes()).hexdigest()
    manifest=dict(format='life-os-update',schemaVersion=1,packageName='cn.lifeos.app',
        versionCode=version['versionCode'],versionName=version['versionName'],minSdk=26,
        apkUrl=args.apk_url,sizeBytes=args.apk.stat().st_size,sha256=digest,releaseNotes=notes)
    args.output.mkdir(parents=True,exist_ok=True)
    name=f'LIFE-OS-{version["versionName"]}.apk'
    shutil.copy2(args.apk,args.output/name)
    (args.output/'stable.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    (args.output/'SHA256SUMS.txt').write_text(f'{digest}  {name}\n',encoding='ascii')
    print(f'Prepared {name}, stable.json and SHA256SUMS.txt in {args.output}')
    print('Upload the APK first, verify its public URL, then publish stable.json.')

if __name__=='__main__': main()
