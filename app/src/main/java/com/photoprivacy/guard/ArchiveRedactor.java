package com.photoprivacy.guard;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Bounded diagnostic ZIP rebuild. No extraction to the filesystem or source path reuse. */
final class ArchiveRedactor {
    private static final int MAX_ENTRIES=20, MAX_DEPTH=2;
    static final class Budget {int entries=0,bytes=0;}
    static boolean isZip(byte[] b){return b.length>=4&&b[0]=='P'&&b[1]=='K'&&b[2]==3&&b[3]==4;}
    static int le16(byte[] b,int p){return Sanitizer.u(b,p)|(Sanitizer.u(b,p+1)<<8);}
    static long le32(byte[] b,int p){return le16(b,p)|((long)le16(b,p+2)<<16);}
    static int expectedEntries(byte[] b)throws IOException{
        for(int i=b.length-22;i>=Math.max(0,b.length-65557);i--){if(le32(b,i)!=0x06054b50L)continue;if(i+22+le16(b,i+20)!=b.length)continue;
            int count=le16(b,i+10);long size=le32(b,i+12),off=le32(b,i+16);
            if(le16(b,i+4)!=0||le16(b,i+6)!=0||count!=le16(b,i+8)||count<1||count>MAX_ENTRIES||off+size!=i)throw new IOException("Unsupported ZIP central directory");
            return count;
        }throw new IOException("ZIP missing a valid central directory");
    }
    static Sanitizer.Result clean(byte[] b,Sanitizer.Rules rules,int depth,Budget budget)throws IOException{
        if(!rules.diagnostics||depth>MAX_DEPTH)throw new IOException("ZIP requires technical support mode; nesting limit is two");
        int expected=expectedEntries(b),seen=0,index=0,removed=0;Set<String> names=new HashSet<>(),correlations=new HashSet<>();ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(b));ZipOutputStream zip=new ZipOutputStream(out)){
            ZipEntry entry;while((entry=in.getNextEntry())!=null){seen++;if(seen>expected||++budget.entries>MAX_ENTRIES)throw new IOException("ZIP entry limit exceeded");if(!names.add(entry.getName()))throw new IOException("Duplicate ZIP entry");if(entry.isDirectory()){if(in.read()!=-1)throw new IOException("Nonempty ZIP directory entry");removed++;in.closeEntry();continue;}ByteArrayOutputStream child=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){if(n==0)continue;if(budget.bytes>Sanitizer.LIMIT-n)throw new IOException("ZIP expanded size limit exceeded");budget.bytes+=n;child.write(buffer,0,n);}
                in.closeEntry();byte[] raw=child.toByteArray();String name=entry.getName();if(name.length()>1024)throw new IOException("ZIP name limit exceeded");Sanitizer.Result cleaned;
                if(isZip(raw))cleaned=clean(raw,rules,depth+1,budget);else cleaned=Sanitizer.clean(raw,name,"application/octet-stream",rules);
                ZipEntry safe=new ZipEntry(String.format(Locale.ROOT,"file_%03d.%s",++index,cleaned.extension));safe.setTime(0L);zip.putNextEntry(safe);zip.write(cleaned.bytes);zip.closeEntry();removed+=cleaned.removed+1;correlations.addAll(cleaned.correlations);if(out.size()>Sanitizer.LIMIT)throw new IOException("ZIP output exceeds size limit");
            }if(seen!=expected||index==0)throw new IOException("ZIP entries missing or empty archive");
        }catch(IllegalArgumentException e){throw new IOException("Malformed ZIP entry",e);}
        byte[] output=out.toByteArray();if(output.length>Sanitizer.LIMIT)throw new IOException("ZIP output exceeds size limit");verify(output,index);
        return new Sanitizer.Result(output,"application/zip","zip",removed,correlations,"Diagnostic ZIP rebuilt from supported entries; original paths, filenames, comments, timestamps and extra attributes discarded. Directories flattened. Nested outputs must be reviewed. Unknown formats and encrypted/oversized archives are blocked.");
    }
    private static void verify(byte[] b,int expected)throws IOException{if(expectedEntries(b)!=expected)throw new IOException("ZIP verification failed");int count=0;try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(b))){ZipEntry e;while((e=in.getNextEntry())!=null){if(!e.getName().matches("file_[0-9]{3}\\.(jpg|png|webp|txt|json|har|zip)")||e.isDirectory()||e.getTime()!=0L)throw new IOException("ZIP verification failed");byte[] data=Sanitizer.read(in);String name=e.getName();if(name.endsWith(".jpg"))Verifier.verify(data,"image/jpeg");else if(name.endsWith(".png"))Verifier.verify(data,"image/png");else if(name.endsWith(".webp"))Verifier.verify(data,"image/webp");else if(name.endsWith(".zip"))verify(data,expectedEntries(data));count++;in.closeEntry();}}if(count!=expected)throw new IOException("ZIP verification failed");}
    static boolean hasImages(byte[] b,int depth)throws IOException{if(depth>MAX_DEPTH)throw new IOException("ZIP nesting limit");try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(b))){ZipEntry e;while((e=in.getNextEntry())!=null){if(e.getName().endsWith(".jpg")||e.getName().endsWith(".png")||e.getName().endsWith(".webp"))return true;byte[] data=Sanitizer.read(in);if(e.getName().endsWith(".zip")&&hasImages(data,depth+1))return true;in.closeEntry();}}return false;}
    static void preview(byte[] b,StringBuilder out,int depth)throws IOException{if(depth>MAX_DEPTH)throw new IOException("ZIP nesting limit");try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(b))){ZipEntry e;while((e=in.getNextEntry())!=null){byte[] data=Sanitizer.read(in);out.append("\n--- ").append(e.getName()).append(" ---\n");if(e.getName().endsWith(".zip"))preview(data,out,depth+1);else if(e.getName().endsWith(".jpg")||e.getName().endsWith(".png")||e.getName().endsWith(".webp"))out.append("Image: structural metadata verification only. Visible content not scanned.\n");else out.append(Sanitizer.decodeText(data)).append('\n');if(out.length()>100000)throw new IOException("Archive too large for in-app text review");in.closeEntry();}}}
}
