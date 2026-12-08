package app.gigastt.demo;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

// The fixture runs in the test APK's own process, without the target's Kotlin runtime.
public class FixtureDocumentsProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        if (!"calls".equals(DocumentsContract.getTreeDocumentId(uri))) {
            throw new IllegalArgumentException("Папка не найдена");
        }
        if ("children".equals(uri.getLastPathSegment())) {
            MatrixCursor cursor = new MatrixCursor(new String[] {
                Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE
            });
            cursor.addRow(new Object[] { "old", "old.wav", "audio/wav", 100L, 200L });
            cursor.addRow(new Object[] { "folder", "nested.mp3", Document.MIME_TYPE_DIR, 500L, 0L });
            cursor.addRow(new Object[] { "text", "notes.txt", "text/plain", 900L, 100L });
            cursor.addRow(new Object[] { "new", "new.m4a", "application/octet-stream", 200L, 500L });
            return cursor;
        }
        String[] columns = projection != null ? projection : new String[] { Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE };
        Object[] row = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            switch (columns[i]) {
                case Document.COLUMN_DOCUMENT_ID: row[i] = "calls"; break;
                case Document.COLUMN_DISPLAY_NAME: row[i] = "Test calls"; break;
                case Document.COLUMN_MIME_TYPE: row[i] = Document.MIME_TYPE_DIR; break;
                default: row[i] = 0L;
            }
        }
        MatrixCursor cursor = new MatrixCursor(columns);
        cursor.addRow(row);
        return cursor;
    }

    @Override public String getType(Uri uri) { return Document.MIME_TYPE_DIR; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
}
