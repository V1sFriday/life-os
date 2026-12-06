"""Inspect Git's indexed blobs without printing matching secret values."""
import argparse,json,re,subprocess,sys
from pathlib import Path,PurePosixPath

ROOT=Path(__file__).resolve().parents[1]
def git(*args,input=None):
    return subprocess.check_output(['git',*args],cwd=ROOT,input=input)
def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--staged',action='store_true',help='Only inspect changed staged files')
    args=parser.parse_args()
    changed=None
    if args.staged:
        changed={p.decode('utf8') for p in git('diff','--cached','--name-only','--diff-filter=ACMR','-z').split(b'\0') if p}
    entries=[];issues=[]
    for record in git('ls-files','--stage','-z').split(b'\0'):
        if not record:continue
        metadata,path=record.split(b'\t',1);mode,sha,stage=metadata.split();name=path.decode('utf8')
        if changed is not None and name not in changed:continue
        entries.append((name,mode.decode(),sha.decode()))
    forbidden_suffixes={'.jks','.keystore','.p12','.pfx','.pem','.key','.apk','.aab','.apks','.zip','.tar','.db','.db-wal','.db-shm','.log'}
    secret_patterns=[re.compile(rb'-----BEGIN (?:[A-Z ]+ )?PRIVATE KEY-----'),re.compile(rb'gh[pousr]_[A-Za-z0-9_]{20,}'),re.compile(rb'github_pat_[A-Za-z0-9_]{20,}'),re.compile(rb'AKIA[0-9A-Z]{16}')]
    requests=('\n'.join(sha for _,_,sha in entries)+'\n').encode('ascii')
    blobs=git('cat-file','--batch',input=requests) if entries else b'';offset=0
    for name,mode,sha in entries:
        end=blobs.index(b'\n',offset);header=blobs[offset:end].split();size=int(header[2]);offset=end+1
        content=blobs[offset:offset+size];offset+=size+1
        path=PurePosixPath(name)
        if mode not in {'100644','100755'}:issues.append((name,'unexpected Git entry mode'))
        if path.name in {'local.properties','signing.properties','.env'} or path.name.startswith('.env.') or path.suffix.lower() in forbidden_suffixes:
            issues.append((name,'private or generated file type'))
        if any(part in {'signing','.gradle','.kotlin','build','__pycache__'} for part in path.parts) or path.parts[0] in {'work','backups','verification','artifacts','release-output'}:
            issues.append((name,'private or generated directory'))
        if name.startswith('website/dist/') or name=='website/deployment.json':issues.append((name,'generated website output'))
        if size>100*1024*1024:issues.append((name,'exceeds GitHub single-file limit'))
        if b'\0' not in content:
            if any(pattern.search(content) for pattern in secret_patterns):issues.append((name,'credential or private-key marker'))
            if re.search(rb'[A-Za-z]:[\\/]Users[\\/][^\s/\\]+',content):issues.append((name,'machine-specific user path'))
            if path.suffix=='.json' and re.search(rb'"format"\s*:\s*"life-os"',content):issues.append((name,'life-data backup'))
            if path.name=='signing.properties.example':
                for line in content.decode('utf8').splitlines():
                    if '=' not in line:continue
                    key,value=(part.strip() for part in line.split('=',1))
                    if key in {'storePassword','keyPassword'} and value not in {'CHANGE_ME','REPLACE_ME','YOUR_PASSWORD',''}:
                        issues.append((name,'signing example contains a non-placeholder password'))
    if not entries and not args.staged:issues.append(('<index>','no indexed source files'))
    required={'README.md','CHANGELOG.md','gradlew','gradlew.bat','gradle/wrapper/gradle-wrapper.jar','app/src/main/AndroidManifest.xml','app/build.gradle.kts'}
    if not args.staged:
        names={name for name,_,_ in entries}
        for missing in sorted(required-names):issues.append((missing,'required project file missing'))
    if issues:
        for name,reason in issues:print(f'{name}: {reason}',file=sys.stderr)
        return 1
    print(json.dumps({'result':'PASS','indexed_files_checked':len(entries),'secret_values_printed':False}))
    return 0
if __name__=='__main__':raise SystemExit(main())
