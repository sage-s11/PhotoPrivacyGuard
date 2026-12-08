#!/usr/bin/env python3
"""Compare a sanitized image with the corresponding synthetic fixture; no competitor results implied."""
import argparse, json, subprocess, shutil
from pathlib import Path
from PIL import Image, ImageOps
p=argparse.ArgumentParser();p.add_argument('original',type=Path);p.add_argument('cleaned',type=Path);a=p.parse_args()
source=Image.open(a.original);output=Image.open(a.cleaned);source.load();output.load();raw=a.cleaned.read_bytes()
report={'source':a.original.name,'output':a.cleaned.name,'bytes':len(raw),'synthetic_private_marker_found':b'SYNTHETIC_PRIVATE' in raw or 'SYNTHETIC_PRIVATE' in str(output.info),'decoded_pixels_equal':source.convert('RGBA').size==output.convert('RGBA').size and source.convert('RGBA').tobytes()==output.convert('RGBA').tobytes(),'orientation_corrected_pixels_equal':ImageOps.exif_transpose(source).convert('RGBA').size==ImageOps.exif_transpose(output).convert('RGBA').size and ImageOps.exif_transpose(source).convert('RGBA').tobytes()==ImageOps.exif_transpose(output).convert('RGBA').tobytes(),'remaining_exif_tag_ids':list(output.getexif().keys())}
if shutil.which('exiftool'):
    data=json.loads(subprocess.check_output(['exiftool','-j','-a','-G1','-u',str(a.cleaned)],text=True))[0]
    report['exiftool_synthetic_marker_found']='SYNTHETIC_PRIVATE' in json.dumps(data)
    report['exiftool_available']=True
else:report['exiftool_available']=False
print(json.dumps(report,indent=2))
