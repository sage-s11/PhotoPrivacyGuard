package com.photoprivacy.guard;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.graphics.BitmapFactory;
import java.io.*;
import java.util.*;

final class SafeFiles {
    static final Object LOCK=new Object();
    static final String AUTH="com.photoprivacy.guard.fileprovider", DOC_AUTH="com.photoprivacy.guard.documents";
    static final long TTL=24*60*60*1000L;
    static File dir(Context c)throws IOException{File d=new File(c.getCacheDir(),"verified-v2");if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Cache unavailable");return d;}
    static void purge(Context c,boolean all)throws IOException{File[] fs=dir(c).listFiles();if(fs!=null)for(File f:fs)if(all||System.currentTimeMillis()-f.lastModified()>TTL)f.delete();}
    static boolean neutral(String n){return n!=null&&n.matches("private_[a-f0-9]{32}\\.(jpg|png|webp|txt|json|har|zip)");}
    static String mime(String name){return name.endsWith(".jpg")?"image/jpeg":name.endsWith(".png")?"image/png":name.endsWith(".webp")?"image/webp":name.endsWith(".zip")?"application/zip":name.endsWith(".json")||name.endsWith(".har")?"application/json":"text/plain";}
    static File resolve(Context c,Uri uri)throws IOException{if(!AUTH.equals(uri.getAuthority())||uri.getPathSegments().size()!=1||!neutral(uri.getLastPathSegment()))throw new FileNotFoundException("Unknown export");File f=new File(dir(c),uri.getLastPathSegment());if(!f.isFile())throw new FileNotFoundException("Export expired");return f;}
    static Uri uri(File f){return new Uri.Builder().scheme("content").authority(AUTH).appendPath(f.getName()).build();}
    static String originalName(Context c,Uri uri){try(Cursor q=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(q!=null&&q.moveToFirst())return q.getString(0);}catch(Exception ignored){}return "";}
    static boolean allowedUri(Uri u){return u!=null&&"content".equals(u.getScheme())&&!AUTH.equals(u.getAuthority())&&!DOC_AUTH.equals(u.getAuthority());}
    static final class Export {final File file;final Sanitizer.Result summary;final String digest;Export(File f,Sanitizer.Result r){file=f;digest=Sanitizer.hash(r.bytes);summary=new Sanitizer.Result(new byte[0],r.mime,r.extension,r.removed,r.correlations,r.coverage);}}
    static Export process(Context c,Uri uri,Sanitizer.Rules rules,boolean imagesOnly)throws Exception{
        synchronized(LOCK){if(!allowedUri(uri))throw new IOException("Only external content URIs are accepted");byte[] data;try(InputStream in=c.getContentResolver().openInputStream(uri)){data=Sanitizer.read(in);}Sanitizer.Result r=Sanitizer.clean(data,originalName(c,uri),c.getContentResolver().getType(uri),rules);if(imagesOnly&&!r.mime.startsWith("image/"))throw new IOException("This route accepts verified images only");r=VisionScan.apply(c,r,rules);
            if(r.mime.startsWith("image/")){BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(r.bytes,0,r.bytes.length,o);if(o.outWidth<=0||o.outHeight<=0||((long)o.outWidth*o.outHeight)>64_000_000L)throw new IOException("Invalid or oversized image dimensions");}
            purge(c,false);File f=new File(dir(c),"private_"+UUID.randomUUID().toString().replace("-","")+"."+r.extension);try(FileOutputStream os=new FileOutputStream(f)){os.write(r.bytes);os.getFD().sync();}catch(Exception e){f.delete();throw e;}return new Export(f,r);}
    }
}
