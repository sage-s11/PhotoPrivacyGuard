package com.photoprivacy.guard;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.*;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.MediaStore;
import java.io.FileNotFoundException;
import java.util.*;

/** MediaStore mirror plus lazily browsed SAF trees. Index stores handles, never file bytes. */
final class StorageMirror {
    static final String MEDIA="media-root";
    static final class Entry {
        final String id,parent,name,mime,scope; final Uri uri;
        Entry(String id,String parent,String name,String mime,String scope,Uri uri){this.id=id;this.parent=parent;this.name=name;this.mime=mime;this.scope=scope;this.uri=uri;}
        boolean dir(){return Document.MIME_TYPE_DIR.equals(mime);}
    }
    final Context c; final Prefs prefs; final Index index;
    StorageMirror(Context c,Index index){this.c=c;this.prefs=new Prefs(c);this.index=index;}
    static boolean hasMedia(Context c){return c.checkSelfPermission(Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED || (Build.VERSION.SDK_INT>=34&&c.checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==PackageManager.PERMISSION_GRANTED);}
    static String mediaPermissionLabel(Context c){if(c.checkSelfPermission(Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED)return "All permitted photos";if(hasMedia(c))return "Selected photos only";return "Photo access not granted";}
    static String[] mediaPermissions(){if(Build.VERSION.SDK_INT>=34)return new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED};if(Build.VERSION.SDK_INT>=33)return new String[]{Manifest.permission.READ_MEDIA_IMAGES};return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};}
    boolean media(){return prefs.autoMedia()&&hasMedia(c);}
    private Entry dir(String id,String parent,String name,String scope,Uri uri){return new Entry(id,parent,name,Document.MIME_TYPE_DIR,scope,uri);}
    private Entry image(Uri u,String parent,String mime,String scope){String id=MirrorPaths.id("d-",u.toString());return new Entry(id,parent,MirrorPaths.fileName(id,mime),mime,scope,u);}
    Entry root(){return dir(PrivacyDocuments.ROOT_DOC,null,"Private files","",null);}
    Entry mediaRoot(){return dir(MEDIA,PrivacyDocuments.ROOT_DOC,"Photo library","media",null);}
    List<Entry> roots(){List<Entry> r=new ArrayList<>();if(media())r.add(mediaRoot());for(String s:prefs.trees())try{Uri t=Uri.parse(s);if(!SafeFiles.allowedUri(t)||!DocumentsContract.isTreeUri(t)||!treeAuthorized(s))continue;Uri u=DocumentsContract.buildDocumentUriUsingTree(t,DocumentsContract.getTreeDocumentId(t));String name="Authorized folder";try(Cursor q=c.getContentResolver().query(u,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){if(q!=null&&q.moveToFirst()&&q.getString(0)!=null)name=q.getString(0);}catch(RuntimeException ignored){}r.add(dir(MirrorPaths.id("t-",s),PrivacyDocuments.ROOT_DOC,name,s,u));}catch(RuntimeException ignored){}index.save(r);return r;}
    boolean treeAuthorized(String s){if(!prefs.trees().contains(s))return false;for(UriPermission p:c.getContentResolver().getPersistedUriPermissions())if(p.isReadPermission()&&p.getUri().toString().equals(s))return true;
        // Synthetic provider is private to debug builds. Production never bypasses URI grants.
        return (c.getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0&&Uri.parse(s).getAuthority()!=null&&Uri.parse(s).getAuthority().equals(c.getPackageName()+".testfixtures");}
    private Map<String,Entry> mediaEntries()throws FileNotFoundException{
        Map<String,Entry> all=new LinkedHashMap<>();if(!media())return all;all.put(MEDIA,mediaRoot());
        Uri base=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;boolean modern=Build.VERSION.SDK_INT>=29;
        String path=modern?MediaStore.MediaColumns.RELATIVE_PATH:MediaStore.MediaColumns.DATA;
        String[] cols=modern?new String[]{"_id","mime_type",path,MediaStore.MediaColumns.VOLUME_NAME}:new String[]{"_id","mime_type",path};
        try(Cursor q=c.getContentResolver().query(base,cols,"mime_type IN (?,?,?)",new String[]{"image/jpeg","image/png","image/webp"},"_id DESC")){
            if(q==null)throw new FileNotFoundException("Media library unavailable");while(q.moveToNext()){
                String mime=q.getString(1);if(!MirrorPaths.supported(mime))continue;String relative=q.getString(2);String volume=modern?q.getString(3):"external";if(volume==null)continue;
                Uri u=ContentUris.withAppendedId(modern?MediaStore.Images.Media.getContentUri(volume):base,q.getLong(0));
                if(!modern&&relative!=null){int slash=relative.lastIndexOf('/');relative=slash<0?"":relative.substring(0,slash);relative=relative.replaceFirst("^/storage/emulated/[0-9]+/","").replaceFirst("^/storage/[^/]+/","").replaceFirst("^/sdcard/","");}
                String parent=MEDIA,full=volume;for(String segment:MirrorPaths.segments(relative)){full+="/"+segment;String id=MirrorPaths.id("p-",full);if(!all.containsKey(id))all.put(id,dir(id,parent,segment,"media",null));parent=id;}
                Entry e=image(u,parent,mime,"media");all.put(e.id,e);
            }
        }catch(RuntimeException e){throw new FileNotFoundException("Photo permission unavailable");}return all;
    }
    List<Entry> children(String id)throws FileNotFoundException{
        if(PrivacyDocuments.ROOT_DOC.equals(id))return roots();
        if(MEDIA.equals(id)||id.startsWith("p-")){Map<String,Entry> all=mediaEntries();if(!all.containsKey(id))throw new FileNotFoundException("Folder unavailable");List<Entry> out=new ArrayList<>();for(Entry e:all.values())if(id.equals(e.parent))out.add(e);index.save(out);return out;}
        Entry parent=find(id);if(!parent.dir()||!treeAuthorized(parent.scope))throw new FileNotFoundException("Folder unavailable");
        Uri t=Uri.parse(parent.scope);Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(t,DocumentsContract.getDocumentId(parent.uri));List<Entry> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        try(Cursor q=c.getContentResolver().query(children,new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_MIME_TYPE,Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(q==null)throw new FileNotFoundException("Folder unavailable");while(q.moveToNext()){String doc=q.getString(0),mime=q.getString(1),name=q.getString(2);if(doc==null||!seen.add(doc)||doc.equals(DocumentsContract.getDocumentId(parent.uri)))continue;Uri u=DocumentsContract.buildDocumentUriUsingTree(t,doc);
                if(Document.MIME_TYPE_DIR.equals(mime)){String key=MirrorPaths.id("t-",u.toString());if(key.equals(id)||isAncestor(parent,key))continue;out.add(dir(key,id,name==null?"Folder":name,parent.scope,u));}else if(MirrorPaths.supported(mime))out.add(image(u,id,mime,parent.scope));}
        }catch(RuntimeException e){throw new FileNotFoundException("Folder permission unavailable");}index.save(out);return out;
    }
    private boolean isAncestor(Entry e,String id){Set<String> seen=new HashSet<>();while(e!=null&&e.parent!=null&&seen.add(e.id)){if(id.equals(e.parent))return true;e=index.get(e.parent);}return false;}
    Entry find(String id)throws FileNotFoundException{
        if(id==null)throw new FileNotFoundException("Unknown document");if(PrivacyDocuments.ROOT_DOC.equals(id))return root();if(MEDIA.equals(id)&&media())return mediaRoot();
        Entry e=index.get(id);if(e==null){for(Entry r:roots())if(r.id.equals(id))return r;throw new FileNotFoundException("Browse folder again");}
        if("media".equals(e.scope)){if(!media())throw new FileNotFoundException("Photo permission revoked");if(e.dir()){Entry fresh=mediaEntries().get(id);if(fresh!=null)return fresh;}else try(Cursor q=c.getContentResolver().query(e.uri,new String[]{"mime_type"},null,null,null)){if(q!=null&&q.moveToFirst()&&e.mime.equals(q.getString(0)))return e;}catch(RuntimeException ignored){} }
        else if(treeAuthorized(e.scope))try(Cursor q=c.getContentResolver().query(e.uri,new String[]{Document.COLUMN_MIME_TYPE},null,null,null)){if(q!=null&&q.moveToFirst()&&e.mime.equals(q.getString(0)))return e;}catch(RuntimeException ignored){}
        throw new FileNotFoundException("Document unavailable or permission revoked");
    }
    boolean child(String parent,String child){try{Entry e=find(child);if(parent.equals(child))return false;if(PrivacyDocuments.ROOT_DOC.equals(parent))return true;Set<String> seen=new HashSet<>();while(e.parent!=null&&seen.add(e.id)){if(parent.equals(e.parent)){find(parent);return true;}if(PrivacyDocuments.ROOT_DOC.equals(e.parent))break;e=find(e.parent);}return false;}catch(Exception e){return false;}}
    static final class Index extends SQLiteOpenHelper {
        private static Index instance;
        static synchronized Index getInstance(Context c){if(instance==null)instance=new Index(c.getApplicationContext());return instance;}
        private Index(Context c){super(c,"mirror-index-v3.db",null,1);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE entry (id TEXT PRIMARY KEY, parent TEXT, name TEXT NOT NULL, mime TEXT NOT NULL, scope TEXT NOT NULL, uri TEXT)");}
        public void onUpgrade(SQLiteDatabase d,int old,int version){d.execSQL("DROP TABLE entry");onCreate(d);}
        synchronized void save(List<Entry> list){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{for(Entry e:list){ContentValues v=new ContentValues();v.put("id",e.id);v.put("parent",e.parent);v.put("name",e.name);v.put("mime",e.mime);v.put("scope",e.scope);v.put("uri",e.uri==null?null:e.uri.toString());d.insertWithOnConflict("entry",null,v,SQLiteDatabase.CONFLICT_REPLACE);}d.setTransactionSuccessful();}finally{d.endTransaction();}}
        synchronized Entry get(String id){try(Cursor q=getReadableDatabase().query("entry",new String[]{"id","parent","name","mime","scope","uri"},"id=?",new String[]{id},null,null,null)){if(!q.moveToFirst())return null;return new Entry(q.getString(0),q.getString(1),q.getString(2),q.getString(3),q.getString(4),q.isNull(5)?null:Uri.parse(q.getString(5)));}}
        synchronized void clear(){getWritableDatabase().delete("entry",null,null);}
    }
}
