package com.photoprivacy.guard;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import java.io.*;
/** Debug-only synthetic fixture source, no externally accessible provider. */
public final class FixtureDocuments extends ContentProvider {
    public boolean onCreate(){return true;}
    @Override public String getType(Uri u){return u.getLastPathSegment().equals("root")||u.getLastPathSegment().equals("nested")?Document.MIME_TYPE_DIR:u.getLastPathSegment().equals("bad")?"application/pdf":"image/jpeg";}
    @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){String[] cols=projection==null?new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_MIME_TYPE}:projection;MatrixCursor c=new MatrixCursor(cols);if("children".equals(u.getLastPathSegment())){if("nested".equals(u.getPathSegments().get(u.getPathSegments().size()-2)))add(c,cols,"nestedphoto","image/jpeg");else {add(c,cols,"photo","image/jpeg");add(c,cols,"bad","image/jpeg");add(c,cols,"nested",Document.MIME_TYPE_DIR);}}else add(c,cols,u.getLastPathSegment(),getType(u));return c;}
    void add(MatrixCursor c,String[] cols,String id,String mime){Object[] v=new Object[cols.length];for(int i=0;i<cols.length;i++)if(cols[i].equals(Document.COLUMN_DOCUMENT_ID))v[i]=id;else if(cols[i].equals(Document.COLUMN_MIME_TYPE))v[i]=mime;else if(cols[i].equals(Document.COLUMN_DISPLAY_NAME))v[i]=Document.MIME_TYPE_DIR.equals(mime)?id:"SYNTHETIC_PRIVATE_original.jpg";c.addRow(v);}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!mode.equals("r"))throw new FileNotFoundException();String id=u.getLastPathSegment();if(!id.equals("photo")&&!id.equals("nestedphoto")&&!id.equals("bad"))throw new FileNotFoundException();return ParcelFileDescriptor.open(new File(getContext().getCacheDir(),"fixture-"+(id.equals("nestedphoto")?"photo":id)),ParcelFileDescriptor.MODE_READ_ONLY);}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
