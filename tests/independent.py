from pathlib import Path
from PIL import Image, ImageChops, ImageOps
import sys, struct
p=Path(sys.argv[1]); count=0
for name in ['baseline.jpg','progressive.jpg','rotated.jpg','metadata.png','palette.png','metadata.webp','alpha.webp','lossless.webp']:
    a=Image.open(p/name);b=Image.open(p/('clean-'+name));a.load();b.load()
    assert ImageChops.difference(a.convert('RGBA'),b.convert('RGBA')).getbbox() is None, name # also compare raw bytes below
    assert a.convert('RGBA').tobytes()==b.convert('RGBA').tobytes(),name
    assert ImageOps.exif_transpose(a).convert('RGBA').tobytes()==ImageOps.exif_transpose(b).convert('RGBA').tobytes(),name
    assert set(b.getexif().keys())<=({274} if name=='rotated.jpg' else set()),name
    assert 'SYNTHETIC_PRIVATE' not in str(b.info),name
    assert b'SYNTHETIC_PRIVATE' not in (p/('clean-'+name)).read_bytes(),name
    count+=1;print('PASS Pillow independent decode, exact pixels, orientation and metadata: '+name)
print('TOTAL INDEPENDENT IMAGE CHECKS PASSED:',count)
import json,zipfile,io
har=json.loads((p/'clean-support.har').read_text());assert har['log']['entries'][0]['request']['headers'][0]['value']=='[REDACTED]';assert har['log']['entries'][0]['request']['postData']=='[REDACTED]';assert har['log']['entries'][0]['response']['content']['text']=='[REDACTED]';assert 'SYNTHETIC_PRIVATE' not in json.dumps(har);print('PASS Python independent HAR parse and redaction checks')
js=json.loads((p/'clean-support.json').read_text());assert js['status']==200;assert js['password']=='[REDACTED]' and js['nested']['api_key']=='[REDACTED]' and js['id']=='[REDACTED]';print('PASS Python independent JSON parse and field checks')
with zipfile.ZipFile(p/'clean-diagnostic.zip') as z:
    assert not z.comment and len(z.infolist())==3 and all(x.filename.startswith('file_') and not x.comment for x in z.infolist())
    for x in z.infolist():
        raw=z.read(x);assert b'SYNTHETIC_PRIVATE' not in raw
        if x.filename.endswith('.zip'):
            with zipfile.ZipFile(io.BytesIO(raw)) as nested:
                assert not nested.comment and len(nested.namelist())==1 and b'SYNTHETIC_PRIVATE' not in nested.read(nested.namelist()[0])
        elif x.filename.endswith('.jpg'):assert Image.open(io.BytesIO(raw)).convert('RGB').tobytes()==Image.open(p/'baseline.jpg').convert('RGB').tobytes()
print('PASS Python independent ZIP names, comments, nested redaction and pixels')
