from pathlib import Path
import sys,subprocess,collections,csv
from PIL import Image,ImageDraw,ImageFont
p=Path(sys.argv[1]); p.mkdir(parents=True,exist_ok=True); model=Path(sys.argv[2]); font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',60)
img=Image.new('RGB',(1200,900),'white'); d=ImageDraw.Draw(img)
for s,y in [('PAN ABCDE1234F',55),('Aadhaar 2345 6789 0123',175),('Project Nebula',295),('Safe heading',760)]:d.text((50,y),s,fill='black',font=font)
try:
    import qrcode
    qr=qrcode.make('SYNTHETIC_QR_VALUE').convert('RGB').resize((240,240),Image.Resampling.NEAREST);img.paste(qr,(750,480))
except ImportError:pass
img.save(p/'screenshot.png')
raw=subprocess.check_output(['tesseract',str(p/'screenshot.png'),'stdout','--tessdata-dir',str(model),'--psm','3','-c','tessedit_create_tsv=1'],text=True,stderr=subprocess.DEVNULL);groups=collections.OrderedDict()
for r in csv.DictReader(raw.splitlines(),delimiter='\t'):
    if r.get('level')!='5' or not r.get('text','').strip():continue
    key=tuple(r[k] for k in ('block_num','par_num','line_num'));x,y,w,h=[int(r[k]) for k in ('left','top','width','height')];groups.setdefault(key,[]).append((x,y,x+w,y+h,r['text']))
with (p/'ocr-lines.tsv').open('w') as f:
    for g in groups.values():f.write(f'{min(x[0] for x in g)}\t{min(x[1] for x in g)}\t{max(x[2] for x in g)}\t{max(x[3] for x in g)}\t'+ ' '.join(x[4] for x in g)+'\n')
