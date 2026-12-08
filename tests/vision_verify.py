from pathlib import Path
import sys,subprocess
from PIL import Image,ImageDraw
p=Path(sys.argv[1]);model=Path(sys.argv[2]);img=Image.open(p/'screenshot.png').convert('RGB');d=ImageDraw.Draw(img)
for line in (p/'masks.tsv').read_text().splitlines():
    l,t,r,b=map(int,line.split('\t'));d.rectangle((l,t,r-1,b-1),fill='black')
img.save(p/'redacted.png');out=subprocess.check_output(['tesseract',str(p/'redacted.png'),'stdout','--tessdata-dir',str(model),'--psm','3'],text=True,stderr=subprocess.DEVNULL)
assert 'ABCDE1234F' not in out and '2345 6789 0123' not in out and 'Project Nebula' not in out,repr(out)
assert 'Safe heading' in out,repr(out)
assert img.getpixel((870,600))==(0,0,0) and img.getpixel((10,10))==(255,255,255)
print('PASS independent OCR rescans masked screenshot; safe heading retained')
try:
    import cv2
    old=cv2.imread(str(p/'screenshot.png'));new=cv2.imread(str(p/'redacted.png'));det=cv2.QRCodeDetector();decoded=det.detectAndDecode(old)[0]
    if decoded:assert decoded=='SYNTHETIC_QR_VALUE' and det.detectAndDecode(new)[0]=='';print('PASS independent OpenCV QR decoding before and after mask')
except ImportError:pass
