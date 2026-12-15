package me.ailinux.adventure;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** Only the verified update file is shareable, read-only, via a temporary URI grant. */
public final class UpdateApkProvider extends ContentProvider {
    static final String AUTHORITY = "me.ailinux.adventure.update";
    static final Uri URI = Uri.parse("content://"+AUTHORITY+"/update.apk");
    static final String MIME = "application/vnd.android.package-archive";
    static File file(android.content.Context c) { return new File(c.getCacheDir(),"verified-update.apk"); }
    @Override public boolean onCreate(){return true;}
    private void check(Uri uri){if(!URI.equals(uri))throw new SecurityException("Unknown update URI");}
    @Override public String getType(Uri uri){check(uri);return MIME;}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        check(uri);
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor c=new MatrixCursor(columns);
        Object[] values=new Object[columns.length];
        for(int i=0;i<columns.length;i++){
            if(OpenableColumns.DISPLAY_NAME.equals(columns[i])) values[i]="ai-adventure.apk";
            if(OpenableColumns.SIZE.equals(columns[i])) values[i]=file(getContext()).length();
        }
        c.addRow(values);return c;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        check(uri);if(!"r".equals(mode))throw new SecurityException("Read only");
        return ParcelFileDescriptor.open(file(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
