from pathlib import Path
import sys, struct, zlib
from PIL import Image, PngImagePlugin, ExifTags
p=Path(sys.argv[1]); p.mkdir(parents=True,exist_ok=True)
im=Image.new('RGB',(48,32)); im.putdata([((x*5)%256,(y*7)%256,((x+y)*11)%256) for y in range(32) for x in range(48)])
exif=Image.Exif(); exif[271]='SYNTHETIC_PRIVATE make'; exif[272]='SYNTHETIC_PRIVATE model'; exif[315]='SYNTHETIC_PRIVATE author'; exif[306]='2020:01:01 10:00:00'; exif[42033]='SYNTHETIC_PRIVATE serial'; exif[274]=1; exif[34853]={1:'N',2:(1,2,3),3:'E',4:(4,5,6)}
for name,progressive,orientation in [('baseline.jpg',False,1),('progressive.jpg',True,1),('rotated.jpg',False,6)]:
    exif[274]=orientation; f=p/name; im.save(f,quality=91,progressive=progressive,exif=exif)
    raw=f.read_bytes(); marker=b'SYNTHETIC_PRIVATE hidden comment'; f.write_bytes(raw[:2]+b'\xff\xfe'+struct.pack('>H',len(marker)+2)+marker+raw[2:]+b'SYNTHETIC_PRIVATE trailer')
info=PngImagePlugin.PngInfo(); info.add_text('Author','SYNTHETIC_PRIVATE author');info.add_itxt('XML:com.adobe.xmp','SYNTHETIC_PRIVATE XMP');info.add_text('Comment','SYNTHETIC_PRIVATE compressed',zip=True)
for n,img in [('metadata.png',im),('palette.png',im.convert('P'))]:
    f=p/n;img.save(f,pnginfo=info);f.write_bytes(f.read_bytes()+b'SYNTHETIC_PRIVATE trailer')
im.save(p/'animated.png',save_all=True,append_images=[Image.new('RGB',im.size,'red')],duration=100,loop=0)
im.convert('CMYK').save(p/'cmyk.jpg')
raw=(p/'metadata.png').read_bytes(); q=8; chunks=[raw[:8]]
while q+12<=len(raw):
    n=struct.unpack('>I',raw[q:q+4])[0]; kind=raw[q+4:q+8]; value=raw[q+8:q+8+n]
    if kind==b'IDAT':value+=b'SYNTHETIC_PRIVATE extra bytes inside IDAT'
    chunks.append(struct.pack('>I',len(value))+kind+value+struct.pack('>I',zlib.crc32(kind+value)&0xffffffff));q+=12+n
    if kind==b'IEND':break
(p/'hidden-idat.png').write_bytes(b''.join(chunks))
import json, zipfile, io
har={'log':{'entries':[{'request':{'url':'https://example.org/?token=synthetic-url-token','headers':[{'name':'Authorization','value':'SYNTHETIC_PRIVATE_HEADER'}],'cookies':[{'name':'session','value':'SYNTHETIC_PRIVATE_COOKIE'}],'postData':{'text':'SYNTHETIC_PRIVATE_BODY'}},'response':{'content':{'text':'SYNTHETIC_PRIVATE_RESPONSE'}}}]}}
(p/'support.har').write_text(json.dumps(har))
(p/'support.json').write_text(json.dumps({'password':'SYNTHETIC_PRIVATE_PASSWORD','nested':{'api_key':'SYNTHETIC_PRIVATE_KEY','email':'synthetic@example.org','project':'Project Nebula'},'status':200,'id':234567890123}))
mem=io.BytesIO()
with zipfile.ZipFile(mem,'w',zipfile.ZIP_DEFLATED) as z:z.writestr('SYNTHETIC_PRIVATE/nested.log','api_key=SYNTHETIC_PRIVATE_NESTED\nstatus=ok')
with zipfile.ZipFile(p/'diagnostic.zip','w',zipfile.ZIP_DEFLATED) as z:
    z.comment=b'SYNTHETIC_PRIVATE archive comment';z.writestr('SYNTHETIC_PRIVATE/log.txt','password=SYNTHETIC_PRIVATE_LOG\nstatus=ok');z.writestr('SYNTHETIC_PRIVATE/photo.jpg',(p/'baseline.jpg').read_bytes());z.writestr('SYNTHETIC_PRIVATE/deep.zip',mem.getvalue())
with zipfile.ZipFile(p/'unsupported.zip','w') as z:z.writestr('file.pdf',b'%PDF-1.7')

# Static WebP: lossy, lossless, alpha and rejected variants.
webexif=Image.Exif();webexif[271]='SYNTHETIC_PRIVATE maker';webexif[274]=1
rgba=im.convert('RGBA');rgba.putalpha(Image.linear_gradient('L').resize(im.size))
for name,source,lossless in [('metadata.webp',im,False),('alpha.webp',rgba,False),('lossless.webp',rgba,True)]:
    f=p/name;source.save(f,format='WEBP',lossless=lossless,quality=91,exif=webexif,xmp=b'<xmp>SYNTHETIC_PRIVATE</xmp>');f.write_bytes(f.read_bytes()+b'SYNTHETIC_PRIVATE trailer')
webexif[274]=6;im.save(p/'rotated.webp',exif=webexif)
im.save(p/'animated.webp',save_all=True,append_images=[Image.new('RGB',im.size,'red')],duration=100,loop=0)
