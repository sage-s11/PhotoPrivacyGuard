package com.photoprivacy.guard;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
/** Conservative static WebP RIFF scrubber. Preserves the compressed image chunks exactly. */
final class Webp {
    static long le(byte[] b,int p){return (b[p]&255L)|((b[p+1]&255L)<<8)|((b[p+2]&255L)<<16)|((b[p+3]&255L)<<24);}
    static int le24(byte[] b,int p){return (b[p]&255)|((b[p+1]&255)<<8)|((b[p+2]&255)<<16);}
    static boolean signature(byte[] b){return b.length>=12&&Sanitizer.ascii(b,0,"RIFF")&&Sanitizer.ascii(b,8,"WEBP");}
    static IOException bad(){return new IOException("Unsupported or malformed static WebP");}
    static void leWrite(ByteArrayOutputStream o,long n){for(int i=0;i<4;i++)o.write((int)(n>>(8*i))&255);}
    static int[] dimensions(byte[] b,int p,int n,String type)throws IOException{int w,h,alpha=0;if(type.equals("VP8L")){if(n<5||(b[p]&255)!=47)throw bad();long x=le(b,p+1);if((x>>>29)!=0)throw bad();w=(int)(x&16383)+1;h=(int)((x>>>14)&16383)+1;alpha=(int)((x>>>28)&1);}else{if(n<10||(b[p]&1)!=0||!Sanitizer.starts(b,p+3,new byte[]{(byte)157,1,42}))throw bad();w=((b[p+6]&255)|((b[p+7]&255)<<8))&16383;h=((b[p+8]&255)|((b[p+9]&255)<<8))&16383;}if(w<=0||h<=0||(long)w*h>64_000_000L)throw bad();return new int[]{w,h,alpha};}
    static Sanitizer.Result clean(byte[] b)throws IOException{
        long end=le(b,4)+8;if(end<12||end>b.length||(end&1)!=0)throw bad();ByteArrayOutputStream body=new ByteArrayOutputStream();Set<String> keys=new HashSet<>(),seen=new HashSet<>();int removed=end<b.length?1:0,w=0,h=0;boolean alpha=false,frame=false,extended=false;int flags=0;byte[] ext=null;
        for(int p=12;p<end;){if(end-p<8)throw bad();String kind=new String(b,p,4,StandardCharsets.US_ASCII);long l=le(b,p+4);if(l>end-p-8||l+(l&1)>end-p-8||!seen.add(kind))throw bad();int n=(int)l,q=p+8,next=q+n+(n&1);switch(kind){
            case "VP8X":if(p!=12||n!=10)throw bad();flags=b[q]&255;if((flags&0xc3)!=0||b[q+1]!=0||b[q+2]!=0||b[q+3]!=0)throw bad();extended=true;w=le24(b,q+4)+1;h=le24(b,q+7)+1;if((long)w*h>64_000_000L)throw bad();ext=Arrays.copyOfRange(b,q,q+n);break;
            case "ALPH":if(!extended||frame||alpha||n<2)throw bad();alpha=true;writeChunk(body,kind,b,q,n);break;
            case "VP8 ":case "VP8L":if(frame||alpha&&kind.equals("VP8L"))throw bad();int[] d=dimensions(b,q,n,kind);if(extended&&(w!=d[0]||h!=d[1]))throw bad();frame=true;alpha|=d[2]!=0;writeChunk(body,kind,b,q,n);break;
            case "EXIF":if(!extended||n<8)throw bad();int start=Sanitizer.ascii(b,q,"Exif\0\0")?q+6:q;int orientation=Sanitizer.inspectExif(b,start,q+n,keys);if(orientation!=1)throw new IOException("Rotated WebP requires conversion before safe sharing");removed++;break;
            case "XMP ":case "ICCP":if(!extended)throw bad();removed++;break;
            default:throw bad();
        }p=next;}
        if(!frame||extended&&((flags&0x10)!=0)!=alpha)throw bad();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] payload=body.toByteArray();if(extended){ByteArrayOutputStream normalized=new ByteArrayOutputStream();ext[0]=(byte)(alpha?0x10:0);writeChunk(normalized,"VP8X",ext,0,ext.length);normalized.write(payload);payload=normalized.toByteArray();}out.write("RIFF".getBytes(StandardCharsets.US_ASCII));leWrite(out,4L+payload.length);out.write("WEBP".getBytes(StandardCharsets.US_ASCII));out.write(payload);return new Sanitizer.Result(out.toByteArray(),"image/webp","webp",removed,keys,"Static WebP EXIF/XMP/ICC and trailing bytes removed; compressed image retained. Animated and rotated WebP are blocked; ICC removal may alter colour. Visible content and hidden compressed pixel data are not verified.");
    }
    static void writeChunk(ByteArrayOutputStream out,String type,byte[] b,int off,int n)throws IOException{out.write(type.getBytes(StandardCharsets.US_ASCII));leWrite(out,n);out.write(b,off,n);if((n&1)!=0)out.write(0);}
}
