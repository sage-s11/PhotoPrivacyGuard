package com.photoprivacy.guard;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Only verified cache files, read-only, inaccessible without URI permission. */
public final class ExportProvider extends ContentProvider {
    public boolean onCreate(){return true;}
    @Override public String getType(Uri u){try{return SafeFiles.mime(SafeFiles.resolve(getContext(),u).getName());}catch(IOException e){return null;}}
    @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor out=new MatrixCursor(cols);try{File f=SafeFiles.resolve(getContext(),u);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++)if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]=f.getName();else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();out.addRow(row);}catch(IOException ignored){}return out;}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException("Read only");try{return ParcelFileDescriptor.open(SafeFiles.resolve(getContext(),u),ParcelFileDescriptor.MODE_READ_ONLY);}catch(IOException e){throw new FileNotFoundException("Export unavailable");}}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();} public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
