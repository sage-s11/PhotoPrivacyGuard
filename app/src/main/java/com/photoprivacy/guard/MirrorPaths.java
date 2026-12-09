package com.photoprivacy.guard;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Pure path helpers. Document IDs never contain original filenames. */
final class MirrorPaths {
    static String id(String prefix,String source){return prefix+Sanitizer.hash(source.getBytes(StandardCharsets.UTF_8));}
    static String fileName(String id,String mime){return "Private_"+id.substring(id.indexOf('-')+1,Math.min(id.length(),id.indexOf('-')+13))+("image/png".equals(mime)?".png":"image/webp".equals(mime)?".webp":".jpg");}
    static List<String> segments(String path){List<String> out=new ArrayList<>();if(path!=null)for(String p:path.split("/"))if(!p.isEmpty()&&!p.equals(".")&&!p.equals(".."))out.add(p);return out;}
    static boolean supported(String mime){return "image/jpeg".equals(mime)||"image/png".equals(mime)||"image/webp".equals(mime);}
}
