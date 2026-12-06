"""Build the public-only Cloudflare Pages payload. No signing configuration is read."""
from pathlib import Path
from html import escape
from urllib.parse import urlsplit
import argparse,hashlib,json,re,shutil,zipfile
from fontTools import subset
from fontTools.ttLib import TTFont
from PIL import Image

ROOT=Path(__file__).resolve().parent
APP=ROOT.parent
BASE='https://life-os-daily.pages.dev'

def write_app_icon(target):
    """Derive the web mark from the Android source; never maintain a second logo."""
    import xml.etree.ElementTree as ET
    ns='{http://schemas.android.com/apk/res/android}'
    vector=ET.parse(APP/'app/src/main/res/drawable/ic_life.xml').getroot()
    assert vector.tag=='vector'
    mapping={'pathData':'d','fillColor':'fill','fillAlpha':'fill-opacity',
        'strokeColor':'stroke','strokeWidth':'stroke-width','strokeAlpha':'stroke-opacity',
        'strokeLineCap':'stroke-linecap','strokeLineJoin':'stroke-linejoin'}
    paths=[]
    for path in vector:
        assert path.tag=='path','Extend the icon exporter before adding vector groups.'
        attrs=[]
        for name,value in path.attrib.items():
            assert name.startswith(ns) and name[len(ns):] in mapping,name
            if value=='@android:color/transparent':value='none'
            assert not value.startswith('@'),'Resolve color resources in the icon exporter.'
            attrs.append(f'{mapping[name[len(ns):]]}="{escape(value,quote=True)}"')
        paths.append('<path '+' '.join(attrs)+'/>')
    viewport='0 0 '+vector.attrib[ns+'viewportWidth']+' '+vector.attrib[ns+'viewportHeight']
    target.write_text('<svg xmlns="http://www.w3.org/2000/svg" viewBox="'+viewport+'">'+''.join(paths)+'</svg>',encoding='utf8')

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--apk',type=Path,default=APP/'app/build/outputs/apk/release/app-release.apk')
    p.add_argument('--metadata',type=Path,default=APP/'app/build/outputs/apk/release/output-metadata.json')
    p.add_argument('--date',default='2026-12-06')
    args=p.parse_args()
    meta=json.loads(args.metadata.read_text(encoding='utf8'))
    assert meta['applicationId']=='cn.lifeos.app' and len(meta['elements'])==1
    version=meta['elements'][0];name=version['versionName'];code=version['versionCode']
    assert re.fullmatch(r'\d+\.\d+\.\d+',name),name
    data=args.apk.read_bytes();assert 0<len(data)<=25*1024*1024,'Pages single asset limit exceeded'
    digest=hashlib.sha256(data).hexdigest()
    notes=(APP/f'release-notes/{name}.txt').read_text(encoding='utf8').strip()
    apk_path=f'/releases/{name}/LIFE-OS-{name}.apk'
    manifest=dict(format='life-os-update',schemaVersion=1,packageName='cn.lifeos.app',versionCode=code,versionName=name,minSdk=26,
        apkUrl=BASE+apk_path,sizeBytes=len(data),sha256=digest,releaseNotes=notes)
    dist=ROOT/'dist';(dist/'assets').mkdir(parents=True,exist_ok=True);(dist/'updates').mkdir(exist_ok=True);(dist/'licenses').mkdir(exist_ok=True)
    target=dist/apk_path.lstrip('/');target.parent.mkdir(parents=True,exist_ok=True)
    if target.exists() and hashlib.sha256(target.read_bytes()).hexdigest()!=digest:
        raise SystemExit('This release path already has a different APK. Increment versionName and versionCode before publishing.')
    target.write_bytes(data)
    (dist/'updates/stable.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
    replacements={'VERSION':name,'SIZE':f'{len(data)/1024/1024:.1f}','APK_PATH':apk_path,'SHA256':digest,'DATE':args.date,'UPDATE_URL':BASE+'/updates/stable.json'}
    notes_html=''.join('<li>'+escape(line)+'</li>' for line in notes.splitlines() if line.strip())
    corpus=''
    for file in ['index','privacy']:
        text=(ROOT/f'site/{file}.template.html').read_text(encoding='utf8')
        for key,value in replacements.items():text=text.replace('{{'+key+'}}',escape(value,quote=True))
        text=text.replace('{{NOTES_HTML}}',notes_html)
        assert '{{' not in text
        (dist/f'{file}.html').write_text(text,encoding='utf8');corpus+=text
    for name_ in ['styles.css','app.js','_headers']:shutil.copy2(ROOT/'site'/name_,dist/name_)
    write_app_icon(dist/'assets/icon.svg')
    def noise(x,y):
        value=(x*374761393+y*668265263+0x632be59b)&0xffffffff
        value=((value^(value>>13))*1274126177)&0xffffffff
        return (value^(value>>16))&255
    grain=Image.new('RGBA',(128,128))
    pixels=[]
    for y in range(128):
        for x in range(128):
            v=(noise(x,y)*.85+noise(x//2+31,y//2+67)*.15-127.5)/127.5
            alpha=round(abs(v)*(24 if v>0 else 7)*.65)
            pixels.append((255,255,255,alpha) if v>0 else (0,0,0,alpha))
    grain.putdata(pixels);grain.save(dist/'assets/button-grain.png',optimize=True)
    shutil.copy2(APP/'FONT-LICENSE.txt',dist/'licenses/font-OFL.txt')
    font=TTFont(APP/'app/src/main/res/font/songti.ttf')
    options=subset.Options();options.name_IDs=['*'];options.name_languages=['*'];options.name_legacy=True
    sub=subset.Subsetter(options=options);sub.populate(text=corpus+''.join(chr(n) for n in range(32,127)));sub.subset(font)
    for rec in list(font['name'].names):
        if rec.nameID in [1,4,6,16]:
            font['name'].setName('LifeOSSerifWeb' if rec.nameID==6 else 'Life OS Serif Web',rec.nameID,rec.platformID,rec.platEncID,rec.langID)
    font.save(dist/'assets/life-serif.ttf')
    (dist/'SHA256SUMS.txt').write_text(f'{digest}  LIFE-OS-{name}.apk\n',encoding='ascii')
    (dist/'404.html').write_text('<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>地址不可用 · LIFE OS</title><link rel="stylesheet" href="/styles.css"><main class="shell privacy"><h1>这个地址暂不可用。</h1><p>回到下载页，获取最新版本和安装说明。</p><a class="button secondary" href="/">返回下载页</a></main></html>',encoding='utf8')
    (dist/'robots.txt').write_text('User-agent: *\nAllow: /\n',encoding='ascii')
    allowed={'index.html','privacy.html','styles.css','app.js','_headers','404.html','robots.txt','SHA256SUMS.txt','assets/icon.svg','assets/button-grain.png','assets/life-serif.ttf','licenses/font-OFL.txt','updates/stable.json',apk_path.lstrip('/')}
    files={str(f.relative_to(dist)).replace('\\','/') for f in dist.rglob('*') if f.is_file()}
    # Retain earlier published APK URLs while excluding every unrelated file.
    for f in files:
        if re.fullmatch(r'releases/(\d+\.\d+\.\d+)/LIFE-OS-\1\.apk',f):allowed.add(f)
    assert files==allowed,(files-allowed,allowed-files)
    assert all((dist/f).stat().st_size<=25*1024*1024 for f in allowed)
    archive=ROOT.parent/'artifacts'/f'LIFE-OS-cloudflare-{name}.zip'
    archive.parent.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for f in sorted(allowed):z.write(dist/f,f)
    with zipfile.ZipFile(archive) as z:assert z.testzip() is None
    (ROOT/'deployment.json').write_text(json.dumps(dict(provider='cloudflare-pages',project='life-os-daily',production_url=BASE,update_url=BASE+'/updates/stable.json',version=name,version_code=code,sha256=digest,public_archive=str(archive.resolve())),indent=2)+'\n',encoding='utf8')
    print(json.dumps(dict(version=name,code=code,files=len(files),apk_bytes=len(data),font_bytes=(dist/'assets/life-serif.ttf').stat().st_size,archive=str(archive.resolve())),indent=2))

if __name__=='__main__':main()
