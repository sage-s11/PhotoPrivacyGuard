package com.photoprivacy.guard;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.*;
import android.graphics.Point;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A read-only SAF root; no original bytes or source filenames exposed. */
public final class PrivacyDocuments extends DocumentsProvider {
    static final String ROOT="safe", ROOT_DOC="safe-root";
    static final String[] ROOT_COLS={Root.COLUMN_ROOT_ID,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_TITLE,Root.COLUMN_SUMMARY,Root.COLUMN_FLAGS,Root.COLUMN_MIME_TYPES,Root.COLUMN_ICON};
    static final String[] DOC_COLS={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS,Document.COLUMN_SIZE,Document.COLUMN_ICON};
    @Override public boolean onCreate(){return true;}
    private static void row(MatrixCursor out,Map<String,Object> values){Object[] a=new Object[out.getColumnCount()];String[] cols=out.getColumnNames();for(int i=0;i<cols.length;i++)a[i]=values.get(cols[i]);out.addRow(a);}
    private Uri tree(){String s=new Prefs(getContext()).p.getString("tree","");if(s.isEmpty())return null;Uri u=Uri.parse(s);return SafeFiles.allowedUri(u)&&DocumentsContract.isTreeUri(u)?u:null;}
    private static final class Entry{final Uri uri;final String id,mime,name;Entry(Uri u,String m){uri=u;mime=m;id="d-"+Sanitizer.hash(u.toString().getBytes(StandardCharsets.UTF_8));name="Private_"+id.substring(2,14)+(m.equals("image/png")?".png":".jpg");}}
    private List<Entry> entries()throws FileNotFoundException{
        Uri t=tree();List<Entry> result=new ArrayList<>();if(t==null)return result;
        String id=DocumentsContract.getTreeDocumentId(t);Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(t,id);
        try(Cursor c=getContext().getContentResolver().query(children,new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_MIME_TYPE},null,null,null)){
            if(c==null)throw new FileNotFoundException("Folder unavailable");int scanned=0;while(c.moveToNext()&&scanned++<500){String child=c.getString(0),m=c.getString(1);if(child==null||(!"image/jpeg".equals(m)&&!"image/png".equals(m)))continue;result.add(new Entry(DocumentsContract.buildDocumentUriUsingTree(t,child),m));}
        }catch(RuntimeException e){throw new FileNotFoundException("Folder permission unavailable; reconnect in PhotoPrivacyGuard");}return result;
    }
    private Entry find(String id)throws FileNotFoundException{if(id==null||!id.matches("d-[0-9a-f]{64}"))throw new FileNotFoundException("Unknown document");for(Entry e:entries())if(e.id.equals(id))return e;throw new FileNotFoundException("Document unavailable");}
    private void addDoc(MatrixCursor out,Entry e){Map<String,Object> v=new HashMap<>();v.put(Document.COLUMN_DOCUMENT_ID,e==null?ROOT_DOC:e.id);v.put(Document.COLUMN_DISPLAY_NAME,e==null?"Private files":e.name);v.put(Document.COLUMN_MIME_TYPE,e==null?Document.MIME_TYPE_DIR:e.mime);v.put(Document.COLUMN_FLAGS,e==null?0:Document.FLAG_SUPPORTS_THUMBNAIL);row(out,v);}
    @Override public Cursor queryRoots(String[] projection){long token=Binder.clearCallingIdentity();try{MatrixCursor out=new MatrixCursor(projection==null?ROOT_COLS:projection);Map<String,Object> v=new HashMap<>();v.put(Root.COLUMN_ROOT_ID,ROOT);v.put(Root.COLUMN_DOCUMENT_ID,ROOT_DOC);v.put(Root.COLUMN_TITLE,"PhotoPrivacyGuard");v.put(Root.COLUMN_SUMMARY,tree()==null?"Choose a folder in the app first":"Verified JPEG and PNG copies");v.put(Root.COLUMN_FLAGS,0);v.put(Root.COLUMN_MIME_TYPES,"image/jpeg\nimage/png");v.put(Root.COLUMN_ICON,R.drawable.ic_guard);row(out,v);return out;}finally{Binder.restoreCallingIdentity(token);}}
    @Override public Cursor queryDocument(String id,String[] projection)throws FileNotFoundException{long token=Binder.clearCallingIdentity();try{MatrixCursor out=new MatrixCursor(projection==null?DOC_COLS:projection);addDoc(out,ROOT_DOC.equals(id)?null:find(id));return out;}finally{Binder.restoreCallingIdentity(token);}}
    @Override public Cursor queryChildDocuments(String id,String[] projection,String sort)throws FileNotFoundException{long token=Binder.clearCallingIdentity();try{if(!ROOT_DOC.equals(id))throw new FileNotFoundException("Not a folder");MatrixCursor out=new MatrixCursor(projection==null?DOC_COLS:projection);for(Entry e:entries())addDoc(out,e);return out;}finally{Binder.restoreCallingIdentity(token);}}
    @Override public boolean isChildDocument(String parent,String child){long token=Binder.clearCallingIdentity();try{if(!ROOT_DOC.equals(parent))return false;find(child);return true;}catch(FileNotFoundException e){return false;}finally{Binder.restoreCallingIdentity(token);}}
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Read only");long token=Binder.clearCallingIdentity();File f=null;
        try{if(signal!=null)signal.throwIfCanceled();Entry e=find(id);Prefs p=new Prefs(getContext());SafeFiles.Export result=SafeFiles.process(getContext(),e.uri,new Sanitizer.Rules(false,p.india(),p.dictionary()),true);f=result.file;if(!e.mime.equals(result.summary.mime))throw new IOException("Type mismatch");if(signal!=null)signal.throwIfCanceled();return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
        }catch(Exception ex){throw new FileNotFoundException("Privacy verification failed or source inaccessible");}finally{if(f!=null)f.delete();Binder.restoreCallingIdentity(token);}
    }
    @Override public AssetFileDescriptor openDocumentThumbnail(String id,Point size,CancellationSignal signal)throws FileNotFoundException{return new AssetFileDescriptor(openDocument(id,"r",signal),0,AssetFileDescriptor.UNKNOWN_LENGTH);}
}
