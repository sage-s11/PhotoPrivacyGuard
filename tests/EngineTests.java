package com.photoprivacy.guard;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public final class EngineTests {
    static int passed=0;
    static Sanitizer.Rules off=new Sanitizer.Rules(false,false,new String[0]);
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);passed++;System.out.println("PASS "+s);}
    static void blocked(byte[] b,String n,String mime,Sanitizer.Rules r,String msg)throws Exception{try{Sanitizer.clean(b,n,mime,r);throw new AssertionError("Unexpected success: "+msg);}catch(IOException expected){check(true,msg);}}
    static byte[] read(Path dir,String n)throws IOException{return Files.readAllBytes(dir.resolve(n));}
    static String text(Sanitizer.Result r){return new String(r.bytes,StandardCharsets.UTF_8);}
    static byte[] insert(byte[] jpeg,byte[] marker)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(jpeg,0,2);out.write(marker);out.write(jpeg,2,jpeg.length-2);return out.toByteArray();}
    public static void main(String[] args)throws Exception{
        Path d=Path.of(args[0]);
        for(String n:new String[]{"baseline.jpg","progressive.jpg","rotated.jpg","metadata.png","palette.png","metadata.webp","alpha.webp","lossless.webp"}){
            byte[] source=read(d,n);Sanitizer.Result r=Sanitizer.clean(source,n,"application/octet-stream",off);check(r.removed>0,n+" metadata removed");check(!Sanitizer.containsTerm(r.bytes,"SYNTHETIC_PRIVATE"),n+" private marker absent");Verifier.verify(r.bytes,r.mime);check(true,n+" output verified");Files.write(d.resolve("clean-"+n),r.bytes);Sanitizer.Result again=Sanitizer.clean(r.bytes,n,r.mime,off);check(Arrays.equals(r.bytes,again.bytes),n+" idempotent");blocked(Arrays.copyOf(source,source.length/2),n,r.mime,off,n+" truncation blocked");
        }
        Sanitizer.Result a=Sanitizer.clean(read(d,"baseline.jpg"),"a.jpg","image/jpeg",off),b=Sanitizer.clean(read(d,"progressive.jpg"),"b.jpg","image/jpeg",off);check(Sanitizer.batchFindings(Arrays.asList(a,b)).stream().anyMatch(x->x.contains("Repeated author")),"cross-file author correlation");check(Sanitizer.batchFindings(Arrays.asList(a,b)).stream().anyMatch(x->x.contains("Repeated device serial")),"cross-file device correlation");check(Sanitizer.batchFindings(Arrays.asList(a,b)).stream().anyMatch(x->x.contains("Repeated GPS")),"cross-file GPS correlation");check(Sanitizer.batchFindings(Collections.singletonList(a)).isEmpty(),"single image has no cross-file findings");
        byte[] base=read(d,"baseline.jpg");Sanitizer.Result plain=Sanitizer.clean(base,"baseline.jpg","image/jpeg",off);
        for(int value:new int[]{0,9,65535}){byte[] minimal=Sanitizer.orientationBlock(value);minimal[28]=(byte)(value>>8);minimal[29]=(byte)value;byte[] invalid=insert(plain.bytes,minimal);Sanitizer.Result fixed=Sanitizer.clean(invalid,"invalid.jpg","image/jpeg",off);check(Arrays.equals(fixed.bytes,plain.bytes),"invalid EXIF orientation "+value+" discarded, image unchanged");}
        byte[] weird=Sanitizer.orientationBlock(6);weird[23]=4;check(Arrays.equals(Sanitizer.clean(insert(plain.bytes,weird),"weird.jpg","image/jpeg",off).bytes,plain.bytes),"wrong orientation type discarded");
        byte[] badCount=Sanitizer.orientationBlock(6);badCount[27]=2;check(Arrays.equals(Sanitizer.clean(insert(plain.bytes,badCount),"weird.jpg","image/jpeg",off).bytes,plain.bytes),"wrong orientation count discarded");
        byte[] malformed=Sanitizer.orientationBlock(6);malformed[12]=0;malformed[13]=0;blocked(insert(plain.bytes,malformed),"badexif.jpg","image/jpeg",off,"structurally invalid EXIF still blocked");
        for(int value=2;value<=8;value++){byte[] valid=Sanitizer.orientationBlock(value);byte[] oriented=insert(plain.bytes,valid);check(Arrays.equals(Sanitizer.clean(oriented,"rotated.jpg","image/jpeg",off).bytes,oriented),"valid orientation "+value+" preserved");}
        check(MirrorPaths.segments("DCIM/Camera/Nested/").equals(Arrays.asList("DCIM","Camera","Nested")),"mirror nested path hierarchy");
        check(MirrorPaths.segments("//Pictures/./Screenshots/../").equals(Arrays.asList("Pictures","Screenshots")),"mirror rejects special path segments");
        String id=MirrorPaths.id("d-","content://source/private/original.jpg");check(id.matches("d-[0-9a-f]{64}")&&MirrorPaths.fileName(id,"image/jpeg").matches("Private_[0-9a-f]{12}\\.jpg"),"neutral mirror identifiers and filename");
        check(MirrorPaths.id("d-","content://source/private/original.jpg").equals(id)&&!MirrorPaths.id("d-","content://source/private/other.jpg").equals(id),"stable distinct document IDs");
        check(MirrorPaths.supported("image/jpeg")&&MirrorPaths.supported("image/png")&&!MirrorPaths.supported("application/pdf")&&!MirrorPaths.supported(null),"mirror format allowlist");
        blocked(read(d,"animated.webp"),"animated.webp","image/webp",off,"animated WebP blocked");
        blocked(read(d,"rotated.webp"),"rotated.webp","image/webp",off,"rotated WebP blocked");
        try{Verifier.verify(read(d,"metadata.webp"),"image/webp");throw new AssertionError("Verifier accepted original WebP metadata");}catch(IOException e){check(true,"independent verifier rejects unsanitized WebP");}
        byte[] png=read(d,"metadata.png");png[29]^=1;blocked(png,"bad.png","image/png",off,"PNG CRC mismatch blocked");blocked(read(d,"hidden-idat.png"),"a.png","image/png",off,"trailing compressed PNG payload blocked");blocked(read(d,"animated.png"),"a.png","image/png",off,"APNG blocked");blocked(read(d,"cmyk.jpg"),"c.jpg","image/jpeg",off,"CMYK blocked");blocked("%PDF-1.7".getBytes(),"a.pdf","application/pdf",off,"unsupported PDF blocked");blocked(new byte[0],"a.txt","text/plain",off,"empty blocked");blocked(new byte[Sanitizer.LIMIT+1],"a.jpg","image/jpeg",off,"size limit enforced");
        byte[] logs=("Authorization: Bearer synthetic-token\napi_key=synthetic-secret\nuser=synthetic@example.org\n/home/synthetic/work\nPAN ABCDE1234F\nAadhaar 2345 6789 0123\nIFSC ABCD0123456\nUPI synthetic@upi\nmobile 9876543210\nvehicle KA01AB1234\nGSTIN 27ABCDE1234F1Z5\nProject Nebula\n").getBytes(StandardCharsets.UTF_8);
        blocked(logs,"support.log","text/plain",off,"both optional tools OFF blocks plain text");
        Sanitizer.Result diag=Sanitizer.clean(logs,"support.log","text/plain",new Sanitizer.Rules(true,false,new String[0]));check(!text(diag).contains("synthetic-token")&&!text(diag).contains("synthetic-secret")&&!text(diag).contains("synthetic@example.org")&&!text(diag).contains("/home/synthetic"),"diagnostic pattern removal");check(text(diag).contains("ABCDE1234F")&&text(diag).contains("2345 6789 0123"),"India OFF leaves India-only patterns");
        Sanitizer.Result india=Sanitizer.clean(logs,"support.log","text/plain",new Sanitizer.Rules(false,true,new String[0]));for(String value:new String[]{"ABCDE1234F","2345 6789 0123","ABCD0123456","synthetic@upi","9876543210","KA01AB1234","27ABCDE1234F1Z5"})check(!text(india).contains(value),"India pattern removed: "+value);check(text(india).contains("synthetic-secret"),"diagnostics OFF leaves unrelated secret");
        Sanitizer.Result dict=Sanitizer.clean(logs,"support.log","text/plain",new Sanitizer.Rules(false,false,new String[]{"project nebula"}));check(!text(dict).contains("Project Nebula"),"dictionary case-insensitive redaction");check(text(dict).contains("synthetic-secret"),"dictionary alone does not enable diagnostics");
        check(Sanitizer.batchFindings(Arrays.asList(dict,dict)).stream().anyMatch(x->x.contains("Repeated sensitive text")),"cross-file sensitive text correlation");
        blocked("-----BEGIN PRIVATE KEY-----\nFAKE\n".getBytes(),"a.log","text/plain",new Sanitizer.Rules(true,false,new String[0]),"multiline private key blocked");blocked(new byte[]{(byte)0xc0,(byte)0xaf},"a.log","text/plain",new Sanitizer.Rules(true,false,new String[0]),"invalid UTF-8 blocked");blocked("a\0b".getBytes(),"a.log","text/plain",new Sanitizer.Rules(true,false,new String[0]),"binary masquerading as text blocked");
        try{Verifier.verify(read(d,"baseline.jpg"),"image/jpeg");throw new AssertionError("Verifier accepted original metadata");}catch(IOException e){check(true,"independent verifier rejects unsanitized JPEG");}
        try{Verifier.verify(read(d,"metadata.png"),"image/png");throw new AssertionError("Verifier accepted original metadata");}catch(IOException e){check(true,"independent verifier rejects unsanitized PNG");}
        Sanitizer.Rules diagRules=new Sanitizer.Rules(true,false,new String[0]);
        Sanitizer.Rules allRules=new Sanitizer.Rules(true,true,new String[]{"Project Nebula"});
        blocked(read(d,"support.har"),"support.har","application/json",off,"HAR OFF blocks structured input");
        Sanitizer.Result har=Sanitizer.clean(read(d,"support.har"),"support.har","application/json",diagRules);check(!text(har).contains("SYNTHETIC_PRIVATE")&&!text(har).contains("synthetic-url-token"),"HAR headers, cookies, URL tokens and bodies removed");Files.write(d.resolve("clean-support.har"),har.bytes);
        Sanitizer.Result json=Sanitizer.clean(read(d,"support.json"),"support.json","application/json",allRules);check(!text(json).contains("SYNTHETIC_PRIVATE")&&!text(json).contains("synthetic@example.org")&&!text(json).contains("Project Nebula")&&!text(json).contains("234567890123"),"nested JSON credentials, dictionary and Indian identifiers removed");Files.write(d.resolve("clean-support.json"),json.bytes);
        blocked("{\"a\":1,\"a\":2}".getBytes(),"duplicate.json","application/json",diagRules,"duplicate JSON keys rejected");
        blocked("{\"a\":01}".getBytes(),"malformed.json","application/json",diagRules,"malformed JSON rejected");
        blocked(read(d,"diagnostic.zip"),"diagnostic.zip","application/zip",off,"diagnostic ZIP OFF blocks archive");
        Sanitizer.Result zip=Sanitizer.clean(read(d,"diagnostic.zip"),"diagnostic.zip","application/zip",diagRules);check(zip.removed>0&&zip.extension.equals("zip"),"recursive ZIP rebuilt");StringBuilder preview=new StringBuilder();ArchiveRedactor.preview(zip.bytes,preview,0);check(!preview.toString().contains("SYNTHETIC_PRIVATE")&&preview.toString().contains("status=ok"),"recursive ZIP review contains sanitized text");Files.write(d.resolve("clean-diagnostic.zip"),zip.bytes);
        blocked(read(d,"unsupported.zip"),"unsupported.zip","application/zip",diagRules,"archive containing unsupported format blocked");
        blocked("%PDF-1.7\n".getBytes(),"disguised.txt","text/plain",diagRules,"PDF disguised as text blocked");
        blocked(read(d,"support.json"),"support.json","text/plain",new Sanitizer.Rules(false,true,new String[0]),"structured file cannot bypass diagnostics toggle using MIME");
        Sanitizer.Result named1=Sanitizer.clean(read(d,"baseline.jpg"),"IMG_0001.jpg","image/jpeg",off),named2=Sanitizer.clean(read(d,"progressive.jpg"),"IMG_0002.jpg","image/jpeg",off);check(Sanitizer.batchFindings(Arrays.asList(named1,named2)).stream().anyMatch(x->x.contains("Related numbered filenames")),"numbered filename correlation");check(Sanitizer.batchFindings(Arrays.asList(named1,named2)).stream().anyMatch(x->x.contains("timeline exposure")),"timeline exposure warning");
        Sanitizer.Result protectedImage=Sanitizer.clean(read(d,"baseline.jpg"),"a.jpg","image/jpeg",new Sanitizer.Rules(false,false,new String[]{"SYNTHETIC_PRIVATE"}));check(protectedImage.correlations.stream().anyMatch(x->x.startsWith("Protected source byte-pattern")),"dictionary matches removed image metadata byte pattern");
        System.out.println("TOTAL JAVA CHECKS PASSED: "+passed);
    }
}
