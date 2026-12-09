package com.photoprivacy.guard;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import java.io.*;
import java.util.*;

/** Read-only virtual mirror. Full documents always pass the sanitizer; thumbnails are fresh small pixel exports. */
public final class PrivacyDocuments extends DocumentsProvider {
    static final String ROOT="safe", ROOT_DOC="safe-root";
    static final String[] ROOT_COLS={Root.COLUMN_ROOT_ID,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_TITLE,Root.COLUMN_SUMMARY,Root.COLUMN_FLAGS,Root.COLUMN_MIME_TYPES,Root.COLUMN_ICON};
    static final String[] DOC_COLS={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS,Document.COLUMN_SIZE,Document.COLUMN_ICON};
    StorageMirror.Index index;
    final Set<String> observedFolders=Collections.synchronizedSet(new LinkedHashSet<>());
    @Override public boolean onCreate(){index=StorageMirror.Index.getInstance(getContext());try{getContext().getContentResolver().registerContentObserver(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,true,new ContentObserver(new Handler(Looper.getMainLooper())){@Override public void onChange(boolean self){notifyMirror();}});}catch(RuntimeException ignored){}return true;}
    void notifyMirror(){ContentResolver resolver=getContext().getContentResolver();resolver.notifyChange(DocumentsContract.buildChildDocumentsUri(SafeFiles.DOC_AUTH,ROOT_DOC),null);synchronized(observedFolders){for(String id:observedFolders)resolver.notifyChange(DocumentsContract.buildChildDocumentsUri(SafeFiles.DOC_AUTH,id),null);}}
    void observe(String id){synchronized(observedFolders){if(observedFolders.size()>=32)observedFolders.remove(observedFolders.iterator().next());observedFolders.add(id);}}
    private StorageMirror mirror(){return new StorageMirror(getContext(),index);}
    private static void row(MatrixCursor out,Map<String,Object> values){Object[] a=new Object[out.getColumnCount()];String[] cols=out.getColumnNames();for(int i=0;i<cols.length;i++)a[i]=values.get(cols[i]);out.addRow(a);}
    boolean thumbnails(){Prefs p=new Prefs(getContext());return !p.india()&&!p.p.contains("dict");}
    private void addDoc(MatrixCursor out,StorageMirror.Entry e){Map<String,Object> v=new HashMap<>();v.put(Document.COLUMN_DOCUMENT_ID,e.id);v.put(Document.COLUMN_DISPLAY_NAME,e.name);v.put(Document.COLUMN_MIME_TYPE,e.mime);v.put(Document.COLUMN_FLAGS,!e.dir()&&thumbnails()?Document.FLAG_SUPPORTS_THUMBNAIL:0);row(out,v);}
    @Override public Cursor queryRoots(String[] projection){long token=Binder.clearCallingIdentity();try{MatrixCursor out=new MatrixCursor(projection==null?ROOT_COLS:projection);Map<String,Object> v=new HashMap<>();v.put(Root.COLUMN_ROOT_ID,ROOT);v.put(Root.COLUMN_DOCUMENT_ID,ROOT_DOC);v.put(Root.COLUMN_TITLE,"PhotoPrivacyGuard");v.put(Root.COLUMN_SUMMARY,"Authorized photos · cleaned when opened");v.put(Root.COLUMN_FLAGS,Root.FLAG_SUPPORTS_IS_CHILD);v.put(Root.COLUMN_MIME_TYPES,"image/jpeg\nimage/png\nimage/webp");v.put(Root.COLUMN_ICON,R.drawable.ic_guard);row(out,v);return out;}finally{Binder.restoreCallingIdentity(token);}}
    @Override public Cursor queryDocument(String id,String[] projection)throws FileNotFoundException{long token=Binder.clearCallingIdentity();try{MatrixCursor out=new MatrixCursor(projection==null?DOC_COLS:projection);addDoc(out,mirror().find(id));return out;}finally{Binder.restoreCallingIdentity(token);}}
    @Override public Cursor queryChildDocuments(String id,String[] projection,String sort)throws FileNotFoundException{long token=Binder.clearCallingIdentity();try{MatrixCursor out=new MatrixCursor(projection==null?DOC_COLS:projection);List<StorageMirror.Entry> es=mirror().children(id);es.sort(Comparator.comparing((StorageMirror.Entry e)->!e.dir()).thenComparing(e->e.name,String.CASE_INSENSITIVE_ORDER));for(StorageMirror.Entry e:es)addDoc(out,e);observe(id);out.setNotificationUri(getContext().getContentResolver(),DocumentsContract.buildChildDocumentsUri(SafeFiles.DOC_AUTH,id));return out;}finally{Binder.restoreCallingIdentity(token);}}
    @Override public boolean isChildDocument(String parent,String child){long token=Binder.clearCallingIdentity();try{return mirror().child(parent,child);}finally{Binder.restoreCallingIdentity(token);}}
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Read only");long token=Binder.clearCallingIdentity();File f=null;
        try{if(signal!=null)signal.throwIfCanceled();StorageMirror.Entry e=mirror().find(id);if(e.dir())throw new IOException("Not a file");Prefs p=new Prefs(getContext());SafeFiles.Export result=SafeFiles.process(getContext(),e.uri,new Sanitizer.Rules(false,p.india(),p.dictionary()),true);f=result.file;if(!e.mime.equals(result.summary.mime))throw new IOException("Type mismatch");if(signal!=null)signal.throwIfCanceled();mirror().find(id);return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
        }catch(Exception|OutOfMemoryError ex){throw new FileNotFoundException("Privacy verification failed or source inaccessible");}finally{if(f!=null)f.delete();Binder.restoreCallingIdentity(token);}
    }
    @Override public AssetFileDescriptor openDocumentThumbnail(String id,Point size,CancellationSignal signal)throws FileNotFoundException{
        long token=Binder.clearCallingIdentity();File f=null;Bitmap b=null;try{if(!thumbnails())throw new IOException("Visual privacy active; thumbnail disabled");if(signal!=null)signal.throwIfCanceled();StorageMirror.Entry e=mirror().find(id);if(e.dir())throw new IOException();int edge=Math.max(64,Math.min(512,(size==null?256:Math.max(size.x,size.y))));ContentResolver r=getContext().getContentResolver();
            if(Build.VERSION.SDK_INT>=28){b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(r,e.uri),(decoder,info,source)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();if(w<=0||h<=0||(long)w*h>64_000_000L)throw new IllegalArgumentException("Oversized preview");float scale=Math.min(1f,edge/(float)Math.max(w,h));decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);});}
            else {BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=r.openInputStream(e.uri)){BitmapFactory.decodeStream(in,null,o);}if(o.outWidth<=0||o.outHeight<=0||(long)o.outWidth*o.outHeight>64_000_000L)throw new IOException();int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>edge)sample*=2;o.inJustDecodeBounds=false;o.inSampleSize=sample;try(InputStream in=r.openInputStream(e.uri)){b=BitmapFactory.decodeStream(in,null,o);}}
            if(b==null)throw new IOException();ByteArrayOutputStream raw=new ByteArrayOutputStream();if(!b.compress(Bitmap.CompressFormat.PNG,100,raw))throw new IOException();Sanitizer.Result cleaned=Sanitizer.clean(raw.toByteArray(),"thumbnail.png","image/png",new Sanitizer.Rules(false,false,new String[0]));if(signal!=null)signal.throwIfCanceled();if(!thumbnails())throw new IOException();mirror().find(id);f=File.createTempFile("thumb-",".png",getContext().getCacheDir());try(FileOutputStream os=new FileOutputStream(f)){os.write(cleaned.bytes);}return new AssetFileDescriptor(ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY),0,cleaned.bytes.length);
        }catch(Exception|OutOfMemoryError ex){throw new FileNotFoundException("Thumbnail unavailable");}finally{if(b!=null)b.recycle();if(f!=null)f.delete();Binder.restoreCallingIdentity(token);}
    }
}
