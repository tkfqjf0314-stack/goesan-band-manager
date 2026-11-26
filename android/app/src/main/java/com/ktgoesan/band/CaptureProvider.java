package com.ktgoesan.band;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * 카메라로 찍은 사진을 카메라 앱에 안전하게 넘겨 주기 위한 최소 파일 제공자(FileProvider 역할).
 *
 * <p>content://com.ktgoesan.band.files/capture/&lt;파일명&gt; → 앱 캐시 폴더의 captures/&lt;파일명&gt;</p>
 */
public class CaptureProvider extends ContentProvider {

    static final String AUTHORITY = "com.ktgoesan.band.files";
    private static final int CAPTURE = 1;
    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        MATCHER.addURI(AUTHORITY, "capture/*", CAPTURE);
    }

    static Uri uriFor(String name) {
        return Uri.parse("content://" + AUTHORITY + "/capture/" + Uri.encode(name));
    }

    private File dir() {
        File d = new File(getContext().getCacheDir(), "captures");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private File fileFor(Uri uri) throws FileNotFoundException {
        if (uri == null || MATCHER.match(uri) != CAPTURE) throw new FileNotFoundException("허용되지 않은 주소");
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")) throw new FileNotFoundException("잘못된 이름");
        File f = new File(dir(), name);
        try {
            if (!f.getCanonicalPath().startsWith(dir().getCanonicalPath())) {
                throw new FileNotFoundException("폴더 밖");
            }
        } catch (IOException e) {
            throw new FileNotFoundException("경로 확인 실패");
        }
        return f;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileFor(uri);
        int m = "w".equals(mode) ? ParcelFileDescriptor.MODE_READ_WRITE : ParcelFileDescriptor.MODE_READ_ONLY;
        return ParcelFileDescriptor.open(f, m);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f;
        try {
            f = fileFor(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
            else row[i] = null;
        }
        c.addRow(row);
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return "image/jpeg";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("읽기 전용");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("읽기 전용");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("읽기 전용");
    }
}
