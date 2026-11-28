package com.dsh.deviceoverview;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;

/* JADX INFO: loaded from: classes.dex */
public final class ApkProvider extends ContentProvider {
    public static final String AUTHORITY = "com.dsh.deviceoverview.apks";

    @Override // android.content.ContentProvider
    public int delete(Uri uri, String str, String[] strArr) {
        return 0;
    }

    @Override // android.content.ContentProvider
    public Uri insert(Uri uri, ContentValues contentValues) {
        return null;
    }

    @Override // android.content.ContentProvider
    public boolean onCreate() {
        return true;
    }

    @Override // android.content.ContentProvider
    public Cursor query(Uri uri, String[] strArr, String str, String[] strArr2, String str2) {
        return null;
    }

    @Override // android.content.ContentProvider
    public int update(Uri uri, ContentValues contentValues, String str, String[] strArr) {
        return 0;
    }

    public static Uri uriFor(String str) {
        return Uri.parse("content://com.dsh.deviceoverview.apks/" + str);
    }

    @Override // android.content.ContentProvider
    public ParcelFileDescriptor openFile(Uri uri, String str) {
        String lastPathSegment;
        Context context = getContext();
        if (context != null && (lastPathSegment = uri.getLastPathSegment()) != null && !lastPathSegment.contains("/") && !lastPathSegment.contains("..")) {
            File file = new File(context.getCacheDir(), lastPathSegment);
            if (!file.exists()) {
                return null;
            }
            try {
                return ParcelFileDescriptor.open(file, 268435456);
            } catch (Exception unused) {
            }
        }
        return null;
    }

    @Override // android.content.ContentProvider
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }
}
