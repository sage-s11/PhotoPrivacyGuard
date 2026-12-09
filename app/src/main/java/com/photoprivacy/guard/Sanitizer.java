package com.photoprivacy.guard;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.security.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.CRC32;

/** Conservative, dependency-free sanitizer. Unknown formats fail closed. */
public final class Sanitizer {
    public static final int LIMIT=12*1024*1024;
    public static final class Rules {
        public final boolean diagnostics, india; public final String[] dictionary;
        public Rules(boolean diagnostics, boolean india, String[] dictionary) {
            this.diagnostics=diagnostics; this.india=india; this.dictionary=dictionary.clone();
        }
    }
    public static final class Result {
        public final byte[] bytes; public final String mime, extension; public final int removed;
        public final Set<String> correlations; public final String coverage;
        Result(byte[] b,String m,String e,int r,Set<String> c,String coverage){bytes=b;mime=m;extension=e;removed=r;correlations=c;this.coverage=coverage;}
    }
    private static IOException bad(String msg){return new IOException(msg);}
    public static byte[] read(InputStream in) throws IOException {
        if(in==null)throw bad("File not readable");
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(n==0)continue;if(out.size()>LIMIT-n)throw bad("File exceeds 12 MiB limit");out.write(buf,0,n);}return out.toByteArray();
    }
    static int u(byte[] b,int p){return b[p]&255;}
    static int be16(byte[] b,int p){return (u(b,p)<<8)|u(b,p+1);}
    static long be32(byte[] b,int p){return ((long)be16(b,p)<<16)|be16(b,p+2);}
    static boolean starts(byte[] b,int p,byte[] s){if(p<0||p>b.length-s.length)return false;for(int i=0;i<s.length;i++)if(b[p+i]!=s[i])return false;return true;}
    static boolean ascii(byte[] b,int p,String s){return starts(b,p,s.getBytes(StandardCharsets.US_ASCII));}
    static final byte[] PNG={(byte)137,80,78,71,13,10,26,10};
    static String hash(byte[] b){try{byte[] d=MessageDigest.getInstance("SHA-256").digest(b);StringBuilder s=new StringBuilder();for(byte x:d)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}}
    public static Result clean(byte[] input,String name,String mime,Rules rules)throws IOException{
        if(input.length==0||input.length>LIMIT)throw bad("Empty or oversized file");
        Result r;
        if(input.length>=2&&u(input,0)==255&&u(input,1)==216)r=jpeg(input);
        else if(starts(input,0,PNG))r=png(input);
        else if(Webp.signature(input))r=Webp.clean(input);
        else if(ArchiveRedactor.isZip(input)){if(!rules.diagnostics)throw bad("Enable technical support mode for diagnostic ZIP");r=ArchiveRedactor.clean(input,rules,0,new ArchiveRedactor.Budget());}
        else if(isJsonName(name,mime)){if(!rules.diagnostics)throw bad("Enable technical support mode for JSON/HAR");r=JsonRedactor.clean(input,name,rules);}
        else if((rules.diagnostics||rules.india||rules.dictionary.length>0)&&isTextName(name,mime)){if(ascii(input,0,"%PDF-")||ascii(input,0,"{\\rtf")||ascii(input,0,"<?xml")||ascii(input,0,"<svg"))throw bad("Unsupported document masquerading as text");r=text(input,rules);}
        else throw bad("Unsupported format. JPEG, static PNG and static WebP supported; enable the appropriate optional tool for logs, JSON/HAR and diagnostic ZIP. No original will be sent.");
        if(r.mime.startsWith("image/")){
            // Independent structural pass; no optional metadata segments may survive.
            Verifier.verify(r.bytes,r.mime);
            for(String term:rules.dictionary)if(term!=null&&!term.trim().isEmpty()){String t=term.trim();if(containsTerm(r.bytes,t))throw bad("Protected term detected in output; manual review required");if(containsTerm(input,t))correlate(r.correlations,"Protected source byte-pattern (not OCR)",t.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));}
        }
        if(name!=null){Matcher sequence=Pattern.compile("(?i)^(.{2,64}?)[_-]?\\d{2,12}(?:\\.[a-z0-9]{1,8})$").matcher(name);if(sequence.matches())correlate(r.correlations,"Related numbered filenames",sequence.group(1).toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));}
        return r;
    }
    static boolean isJsonName(String name,String mime){String n=name==null?"":name.toLowerCase(Locale.ROOT);return n.endsWith(".json")||n.endsWith(".har")||"application/json".equals(mime);}
    static boolean isTextName(String name,String mime){String n=name==null?"":name.toLowerCase(Locale.ROOT);return n.endsWith(".txt")||n.endsWith(".log")||n.endsWith(".csv")||"text/plain".equals(mime)||"text/csv".equals(mime);}
    static boolean containsTerm(byte[] b,String t){for(Charset cs:new Charset[]{StandardCharsets.UTF_8,StandardCharsets.UTF_16LE,StandardCharsets.UTF_16BE}){byte[] needle=t.getBytes(cs);for(int i=0;i<=b.length-needle.length;i++){int j=0;for(;j<needle.length;j++){int a=b[i+j]&255,c=needle[j]&255;if(a>=65&&a<=90)a+=32;if(c>=65&&c<=90)c+=32;if(a!=c)break;}if(j==needle.length)return true;}}return false;}
    static void correlate(Set<String> keys,String kind,byte[] data){keys.add(kind+":"+hash(data));}
    private static Result jpeg(byte[] b)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream(b.length);out.write(255);out.write(216);
        Set<String> keys=new HashSet<>();int p=2,removed=0,orientation=1;boolean sawExif=false;boolean frame=false,scan=false,entropy=false,done=false;
        while(p<b.length){
            if(entropy){int start=p;while(p<b.length){if(u(b,p++)!=255)continue;int m=p;while(p<b.length&&u(b,p)==255)p++;if(p==b.length)throw bad("Truncated JPEG scan");int code=u(b,p);if(code==0||(code>=208&&code<=215)){p++;continue;}p=m-1;break;}out.write(b,start,p-start);entropy=false;if(p==b.length)throw bad("Missing JPEG end");}
            if(u(b,p++)!=255)throw bad("Invalid JPEG marker");while(p<b.length&&u(b,p)==255)p++;if(p>=b.length)throw bad("Truncated marker");int m=u(b,p++);
            if(m==217){if(!frame||!scan)throw bad("Missing JPEG image");out.write(255);out.write(217);done=true;if(p<b.length)removed++;break;}
            if(p+2>b.length)throw bad("Truncated JPEG segment");int len=be16(b,p);if(len<2||p>b.length-len)throw bad("Invalid JPEG length");int data=p+2,end=p+len;
            if(m>=224&&m<=239||m==254){
                if(m==225&&ascii(b,data,"Exif\0\0")){if(sawExif)throw bad("Multiple EXIF blocks");sawExif=true;orientation=inspectExif(b,data+6,end,keys);if(orientation!=1){byte[] minimal=orientationBlock(orientation);out.write(minimal,0,minimal.length);}}
                if(m==225||m==237||m==254)correlate(keys,"Repeated metadata block",Arrays.copyOfRange(b,data,end));
                // Adobe transform can affect decoding; reject ambiguous CMYK via SOF below.
                removed++;
            }else{
                if(m!=192&&m!=193&&m!=194&&m!=196&&m!=219&&m!=221&&m!=218)throw bad("Unsupported JPEG marker: "+m);
                if(m==192||m==193||m==194){if(frame||len<11||be16(b,data+1)==0||be16(b,data+3)==0)throw bad("Invalid JPEG frame");int components=u(b,data+5);if(components!=1&&components!=3)throw bad("Unsupported JPEG colour components");if(len!=8+3*components)throw bad("Invalid JPEG components");frame=true;}
                if(m==218){if(!frame)throw bad("Scan before frame");scan=true;entropy=true;}
                out.write(255);out.write(m);out.write(b,p,len);
            }p=end;
        }
        if(!done)throw bad("Missing JPEG end");
        return new Result(out.toByteArray(),"image/jpeg","jpg",removed,keys,"JPEG APP/COM and trailing bytes removed (only minimal orientation retained if needed); compressed scan data retained. ICC profiles removed; colour may change. Visible content and steganography not checked.");
    }
    static byte[] orientationBlock(int value){return new byte[]{(byte)255,(byte)225,0,34,69,120,105,102,0,0,77,77,0,42,0,0,0,8,0,1,1,18,0,3,0,0,0,1,0,(byte)value,0,0,0,0,0,0};}
    static int inspectExif(byte[] b,int start,int end,Set<String> keys)throws IOException{
        if(end-start<8)throw bad("Malformed EXIF");boolean little=ascii(b,start,"II");if(!little&&!ascii(b,start,"MM"))throw bad("Invalid EXIF byte order");
        ByteBuffer q=ByteBuffer.wrap(b,start,end-start).slice().order(little?ByteOrder.LITTLE_ENDIAN:ByteOrder.BIG_ENDIAN);
        if((q.getShort(2)&65535)!=42)throw bad("Invalid EXIF header");long off=q.getInt(4)&0xffffffffL;
        int[] orientation={1};inspectIfd(q,off,keys,new HashSet<>(),0,orientation);return orientation[0];
    }
    private static void inspectIfd(ByteBuffer q,long off,Set<String> keys,Set<Long> seen,int depth,int[] orientation)throws IOException{
        if(off==0)return;if(depth>4||!seen.add(off)||off>q.limit()-2)throw bad("Invalid EXIF directory");int p=(int)off,n=q.getShort(p)&65535;if(n>512||p+2L+12L*n+4>q.limit())throw bad("Invalid EXIF entries");
        for(int i=0;i<n;i++){int e=p+2+i*12,tag=q.getShort(e)&65535,typ=q.getShort(e+2)&65535;long count=q.getInt(e+4)&0xffffffffL;
            if(tag==274&&depth==0){int v=q.getShort(e+8)&65535;if(typ==3&&count==1&&v>=1&&v<=8)orientation[0]=v;}
            if((tag==34665||tag==34853)&&typ==4&&count==1){long sub=q.getInt(e+8)&0xffffffffL;if(tag==34853&&sub>0&&sub<=q.limit()-2){int k=(int)sub,entries=q.getShort(k)&65535;if(k+2L+12L*entries<=q.limit()){for(int j=0;j<entries;j++){int x=k+2+12*j,t=q.getShort(x)&65535;if(t>=1&&t<=4){int type=q.getShort(x+2)&65535;long c=q.getInt(x+4)&0xffffffffL;addExifValue(q,x,type,c,keys,"Repeated GPS component "+t);}}}}inspectIfd(q,sub,keys,seen,depth+1,orientation);}
            String kind=tag==42033||tag==42037?"Repeated device serial":tag==315?"Repeated author":tag==306||tag==36867||tag==36868?"Repeated timestamp":tag==271||tag==272?"Repeated camera model/make":null;
            if(kind!=null)addExifValue(q,e,typ,count,keys,kind);
        }
    }
    private static void addExifValue(ByteBuffer q,int e,int type,long count,Set<String> keys,String kind){int unit=type==2||type==1||type==7?1:type==3?2:type==4||type==9?4:type==5||type==10?8:0;long size=count*unit;if(size<=0||size>4096)return;long loc=size<=4?e+8:q.getInt(e+8)&0xffffffffL;if(loc>q.limit()-size)return;byte[] data=new byte[(int)size];ByteBuffer dup=q.duplicate();dup.position((int)loc);dup.get(data);correlate(keys,kind,data);}
    static final Set<String> PNG_KEEP=Collections.unmodifiableSet(new HashSet<>(Arrays.asList("IHDR","PLTE","IDAT","IEND","tRNS","sRGB","gAMA","cHRM","sBIT")));
    private static Result png(byte[] b)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream(b.length);out.write(PNG,0,8);Set<String> keys=new HashSet<>();int p=8,removed=0;boolean first=true,idat=false,done=false;
        while(p<b.length){if(p>b.length-12)throw bad("Truncated PNG chunk");long l=be32(b,p);if(l>b.length-p-12)throw bad("Invalid PNG length");int n=(int)l;String type=new String(b,p+4,4,StandardCharsets.US_ASCII);if(!type.matches("[A-Za-z]{4}"))throw bad("Invalid PNG type");CRC32 crc=new CRC32();crc.update(b,p+4,n+4);if(crc.getValue()!=be32(b,p+8+n))throw bad("PNG CRC mismatch");
            if(first){if(!type.equals("IHDR")||n!=13||be32(b,p+8)==0||be32(b,p+12)==0)throw bad("Invalid PNG header");first=false;}else if(type.equals("IHDR"))throw bad("Duplicate PNG header");
            if(type.equals("acTL")||type.equals("fcTL")||type.equals("fdAT"))throw bad("Animated PNG not supported");
            if(type.equals("IDAT"))idat=true;
            if(type.equals("IEND")&&(n!=0||!idat))throw bad("Invalid PNG end");
            if(PNG_KEEP.contains(type)){out.write(b,p,n+12);}else{if(Character.isUpperCase(type.charAt(0)))throw bad("Unknown critical PNG chunk");if(type.equals("eXIf")&&inspectExif(b,p+8,p+8+n,keys)!=1)throw bad("PNG rotation metadata requires manual export");if(type.equals("tEXt")||type.equals("iTXt")||type.equals("zTXt"))correlate(keys,"Repeated PNG text block",Arrays.copyOfRange(b,p+8,p+8+n));removed++;}
            p+=n+12;if(type.equals("IEND")){done=true;if(p<b.length)removed++;break;}
        }if(!done)throw bad("Missing PNG end");return new Result(out.toByteArray(),"image/png","png",removed,keys,"PNG ancillary metadata and trailing bytes removed; pixel data and basic colour chunks retained. ICC profiles removed; visible content and steganography not checked.");
    }
    static final Pattern[] DIAG={Pattern.compile("(?im)(\\b(?:authorization|proxy-authorization|cookie|set-cookie|api[_-]?key|access[_-]?token|refresh[_-]?token|password|passwd|secret|client[_-]?secret)\\b[\\t ]*[:=][\\t ]*)[^\\r\\n,;]+"),Pattern.compile("(?i)(?:[?&](?:token|access_token|api_key|key|password|secret|session|auth|signature)=)[^&#\\s]+"),Pattern.compile("(?i)\\bBearer[ \\t]+[A-Za-z0-9._~+/=-]+"),Pattern.compile("\\b(?:gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[A-Z0-9]{16})\\b"),Pattern.compile("(?i)\\b[A-Z0-9._%+-]{1,128}@[A-Z0-9.-]{1,253}\\.[A-Z]{2,}\\b"),Pattern.compile("(?i)(?:/home/|/Users/|[A-Z]:\\\\Users\\\\)[^/\\\\\\s]+")};
    static final Pattern[] INDIA={Pattern.compile("(?<!\\d)[2-9]\\d{3}[ -]?\\d{4}[ -]?\\d{4}(?!\\d)"),Pattern.compile("(?i)\\b[A-Z]{5}\\d{4}[A-Z]\\b"),Pattern.compile("(?i)\\b[A-Z]{4}0[A-Z0-9]{6}\\b"),Pattern.compile("(?<!\\d)(?:\\+91[ -]?)?[6-9]\\d{9}(?!\\d)"),Pattern.compile("(?i)\\b\\d{2}[A-Z]{5}\\d{4}[A-Z][A-Z0-9]Z[A-Z0-9]\\b"),Pattern.compile("(?i)\\b[A-Z]{2}[ -]?\\d{1,2}[ -]?[A-Z]{1,3}[ -]?\\d{4}\\b"),Pattern.compile("(?i)\\b[A-Z0-9._-]{1,128}@[A-Z][A-Z0-9]{1,20}\\b")};
    static String decodeText(byte[] b)throws IOException{if(b.length>2*1024*1024)throw bad("Text limit is 2 MiB");try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();}catch(CharacterCodingException e){throw bad("Only UTF-8 text supported");}}
    static Result text(byte[] b,Rules rules)throws IOException{return redactText(decodeText(b),rules);}
    static Result redactText(String s,Rules rules)throws IOException{
        int line=0;for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='\n'||c=='\r')line=0;else if(++line>8192)throw bad("Text line exceeds 8192 characters");if(c<32&&c!='\n'&&c!='\r'&&c!='\t')throw bad("Binary/control data in text");}
        // Fail closed on multiline private keys rather than risk incomplete removal.
        if(rules.diagnostics&&s.contains("PRIVATE KEY-----"))throw bad("Private key material detected; export blocked");
        Set<String> keys=new HashSet<>();int removed=0;List<Pattern> patterns=new ArrayList<>();if(rules.diagnostics)patterns.addAll(Arrays.asList(DIAG));if(rules.india)patterns.addAll(Arrays.asList(INDIA));for(String t:rules.dictionary)if(t!=null&&!t.trim().isEmpty())patterns.add(Pattern.compile(Pattern.quote(t.trim()),Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE));
        for(Pattern pat:patterns){Matcher m=pat.matcher(s);StringBuffer out=new StringBuffer();while(m.find()){removed++;correlate(keys,"Repeated sensitive text",m.group().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));m.appendReplacement(out,"[REDACTED]");}m.appendTail(out);s=out.toString();}
        for(Pattern pat:patterns)if(pat.matcher(s).find())throw bad("Sensitive pattern remains after redaction");
        return new Result(s.getBytes(StandardCharsets.UTF_8),"text/plain","txt",removed,keys,"Heuristic UTF-8 text redaction only; not a guarantee against unknown secrets. Structured formats are not supported.");
    }
    public static List<String> batchFindings(List<Result> results){Map<String,Integer> counts=new TreeMap<>();for(Result r:results)for(String key:r.correlations)counts.merge(key,1,Integer::sum);Map<String,Integer> categories=new TreeMap<>();for(Map.Entry<String,Integer> e:counts.entrySet())if(e.getValue()>1){String k=e.getKey().substring(0,e.getKey().indexOf(':'));categories.merge(k,1,Integer::sum);}List<String> out=new ArrayList<>();int timestampFiles=0;for(Result r:results)if(r.correlations.stream().anyMatch(k->k.startsWith("Repeated timestamp:")))timestampFiles++;if(timestampFiles>1)out.add("Capture/edit timestamps present in "+timestampFiles+" source files; timeline exposure possible");for(Map.Entry<String,Integer> e:categories.entrySet())out.add(e.getKey()+" ("+e.getValue()+" shared value(s))");return out;}
}
