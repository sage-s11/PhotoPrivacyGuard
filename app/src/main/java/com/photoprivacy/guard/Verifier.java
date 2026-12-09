package com.photoprivacy.guard;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Inflater;
import java.util.zip.DataFormatException;
/** Separate output parser: reject unexpected segments/chunks and trailing bytes. */
public final class Verifier {
    static void require(boolean ok)throws IOException{if(!ok)throw new IOException("Output structural verification failed");}
    public static void verify(byte[] b,String mime)throws IOException{
        if(mime.equals("image/jpeg")){require(b.length>=4&&(b[0]&255)==255&&(b[1]&255)==216);int i=2;boolean scan=false,frame=false,orientation=false;while(i<b.length){require((b[i++]&255)==255&&i<b.length);int m=b[i++]&255;while(m==255){require(i<b.length);m=b[i++]&255;}if(m==217){require(i==b.length&&scan&&frame);return;}require(m==225||m==192||m==193||m==194||m==196||m==219||m==221||m==218);require(i+2<=b.length);int len=((b[i]&255)<<8)|(b[i+1]&255);require(len>=2&&len<=b.length-i);if(m==225){require(!orientation&&len==34);boolean valid=false;for(int o=2;o<=8;o++)if(Sanitizer.starts(b,i-2,Sanitizer.orientationBlock(o)))valid=true;require(valid);orientation=true;}i+=len;if(m>=192&&m<=194)frame=true;if(m==218){scan=true;while(i<b.length){if((b[i++]&255)!=255)continue;int marker=i-1;while(i<b.length&&(b[i]&255)==255)i++;require(i<b.length);int code=b[i]&255;if(code==0||code>=208&&code<=215){i++;continue;}i=marker;break;}}}require(false);
        }else if(mime.equals("image/png")){require(Sanitizer.starts(b,0,Sanitizer.PNG));int i=8;boolean first=true,data=false;while(i<=b.length-12){long n=Sanitizer.be32(b,i);require(n<=b.length-i-12);int len=(int)n;String type=new String(b,i+4,4,StandardCharsets.US_ASCII);require(Sanitizer.PNG_KEEP.contains(type));require(!first||type.equals("IHDR")&&len==13);first=false;CRC32 c=new CRC32();c.update(b,i+4,len+4);require(c.getValue()==Sanitizer.be32(b,i+8+len));i+=12+len;if(type.equals("IDAT"))data=true;if(type.equals("IEND")){require(len==0&&data&&i==b.length);verifyPngPayload(b);return;}}require(false);
        }else if(mime.equals("image/webp")){verifyWebp(b);}
        else throw new IOException("No image verifier for format");
    }
    private static void verifyWebp(byte[] b)throws IOException{
        require(b.length>=20&&Sanitizer.ascii(b,0,"RIFF")&&Sanitizer.ascii(b,8,"WEBP"));java.nio.ByteBuffer q=java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN);require((q.getInt(4)&0xffffffffL)+8==b.length);int p=12;boolean ext=false,alpha=false,frame=false;int w=0,h=0,flags=0;
        while(p<b.length){require(p<=b.length-8);String type=new String(b,p,4,StandardCharsets.US_ASCII);long count=q.getInt(p+4)&0xffffffffL;require(count+(count&1)<=b.length-p-8);int data=p+8,n=(int)count,next=data+n+(n&1);if((n&1)!=0)require(b[next-1]==0);
            if(type.equals("VP8X")){require(p==12&&n==10&&!ext);flags=b[data]&255;require(flags==0||flags==16);require(b[data+1]==0&&b[data+2]==0&&b[data+3]==0);w=(b[data+4]&255)+((b[data+5]&255)<<8)+((b[data+6]&255)<<16)+1;h=(b[data+7]&255)+((b[data+8]&255)<<8)+((b[data+9]&255)<<16)+1;ext=true;}
            else if(type.equals("ALPH")){require(ext&&!alpha&&!frame&&n>=2);alpha=true;}
            else if(type.equals("VP8 ")||type.equals("VP8L")){require(!frame);int fw,fh;if(type.equals("VP8L")){require(!alpha&&n>=5&&(b[data]&255)==47);long v=q.getInt(data+1)&0xffffffffL;require(v>>>29==0);fw=(int)(v&16383)+1;fh=(int)((v>>>14)&16383)+1;alpha=(v&(1L<<28))!=0;}else{require(n>=10&&(b[data]&1)==0&&(b[data+3]&255)==157&&b[data+4]==1&&b[data+5]==42);fw=q.getShort(data+6)&16383;fh=q.getShort(data+8)&16383;}require(fw>0&&fh>0&&(long)fw*fh<=64_000_000L&&(!ext||w==fw&&h==fh));frame=true;}
            else require(false);p=next;
        }require(frame&&(!ext||alpha==((flags&16)!=0)));
    }
    /** Validate compressed pixel stream length and filters; reject bytes after zlib end. */
    private static void verifyPngPayload(byte[] b)throws IOException{
        int width=(int)Sanitizer.be32(b,16),height=(int)Sanitizer.be32(b,20),depth=Sanitizer.u(b,24),type=Sanitizer.u(b,25),interlace=Sanitizer.u(b,28);
        int channels=type==0||type==3?1:type==2?3:type==4?2:type==6?4:0;
        require(width>0&&height>0&&(long)width*height<=64_000_000L&&channels>0);
        require(type==0?(depth==1||depth==2||depth==4||depth==8||depth==16):type==3?(depth==1||depth==2||depth==4||depth==8):(depth==8||depth==16));
        require(Sanitizer.u(b,26)==0&&Sanitizer.u(b,27)==0&&(interlace==0||interlace==1));
        int[] xs=interlace==0?new int[]{0}:new int[]{0,4,0,2,0,1,0},ys=interlace==0?new int[]{0}:new int[]{0,0,4,0,2,0,1},dx=interlace==0?new int[]{1}:new int[]{8,8,4,4,2,2,1},dy=interlace==0?new int[]{1}:new int[]{8,8,8,4,4,2,2};
        int[] rows=new int[xs.length],stride=new int[xs.length];long total=0;for(int k=0;k<xs.length;k++){long w=width<=xs[k]?0:(width-xs[k]+(long)dx[k]-1)/dx[k],h=height<=ys[k]?0:(height-ys[k]+(long)dy[k]-1)/dy[k];if(w>0&&h>0){rows[k]=(int)h;stride[k]=(int)((w*channels*depth+7)/8+1);total+=(long)rows[k]*stride[k];}}
        require(total>0&&total<=128L*1024*1024);
        Inflater z=new Inflater();byte[] out=new byte[8192];int pass=0,row=0,offset=0;long decoded=0;boolean data=false,afterData=false,palette=false;java.util.Set<String> seen=new java.util.HashSet<>();int paletteEntries=0;
        try{for(int p=8;p<b.length;){int n=(int)Sanitizer.be32(b,p);String name=new String(b,p+4,4,StandardCharsets.US_ASCII);if(!name.equals("IDAT"))require(seen.add(name));
            if(name.equals("PLTE")){require(!data&&type!=0&&type!=4&&n>0&&n<=768&&n%3==0);palette=true;paletteEntries=n/3;if(type==3)require(paletteEntries<=(1<<depth));}
            if(name.equals("tRNS")){require(!data&&(type==0&&n==2||type==2&&n==6||type==3&&palette&&n>0&&n<=paletteEntries));}
            if(name.equals("sRGB"))require(!data&&!palette&&n==1&&Sanitizer.u(b,p+8)<=3);
            if(name.equals("gAMA"))require(!data&&!palette&&n==4&&Sanitizer.be32(b,p+8)>0);
            if(name.equals("cHRM"))require(!data&&!palette&&n==32);
            if(name.equals("sBIT")){int expected=type==3?3:channels;require(!data&&!palette&&n==expected);for(int j=0;j<n;j++)require(Sanitizer.u(b,p+8+j)>0&&Sanitizer.u(b,p+8+j)<=(type==3?8:depth));}
            if(name.equals("IDAT")){require(!afterData&&(type!=3||palette));data=true;require(!z.finished()||n==0);if(n>0){require(z.needsInput());z.setInput(b,p+8,n);while(!z.needsInput()&&!z.finished()){int count=z.inflate(out);require(count>0||z.needsInput()||z.finished());decoded+=count;require(decoded<=total);for(int j=0;j<count;j++){while(pass<rows.length&&(rows[pass]==0||row==rows[pass])){pass++;row=0;offset=0;}require(pass<rows.length);if(offset==0)require((out[j]&255)<=4);if(++offset==stride[pass]){offset=0;row++;}}}require(z.getRemaining()==0);}}
            else if(data)afterData=true;
            p+=n+12;
        }require(z.finished()&&decoded==total);}catch(DataFormatException e){throw new IOException("Invalid PNG compressed pixel stream",e);}finally{z.end();}
    }

}
