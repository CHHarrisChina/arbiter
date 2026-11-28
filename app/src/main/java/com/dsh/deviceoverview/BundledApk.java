package com.dsh.deviceoverview;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/* JADX INFO: loaded from: classes.dex */
public final class BundledApk {
    private BundledApk() {
    }

    public static String assetFor(String str) {
        if (str == null) {
            return null;
        }
        if (str.equals("com.pyb110.onekey")) {
            return "bundle/shark.bin";
        }
        if (str.equals("com.GhostKey.app")) {
            return "bundle/ghostkey.bin";
        }
        if (str.equals("roro.stellar.manager")) {
            return "bundle/stellar.bin";
        }
        if (str.equals("moe.shizuku.privileged.api")) {
            return "bundle/shizuku.bin";
        }
        str.hashCode();
        switch (str) {
            case "com.ghostlock.app":
                return "bundle/ghostlock.bin";
            case "hr.h":
                return "bundle/openwindow.bin";
            case "com.timer.cve98260":
                return "bundle/timer.bin";
            default:
                return null;
        }
    }

    public static boolean hasBundle(String str) {
        return assetFor(str) != null;
    }

    public static boolean install(Activity activity, String str) {
        String strAssetFor = assetFor(str);
        if (strAssetFor == null) {
            return false;
        }
        String str2 = str.replace('.', '_') + ".apk";
        File file = new File(activity.getCacheDir(), str2);
        try {
            if (!file.exists() || file.length() < 1024) {
                copy(activity, strAssetFor, file);
            }
            Uri uriUriFor = ApkProvider.uriFor(str2);
            Intent intent = new Intent("android.intent.action.VIEW");
            intent.setDataAndType(uriUriFor, "application/vnd.android.package-archive");
            intent.addFlags(1);
            intent.addFlags(268435456);
            activity.startActivity(intent);
            return true;
        } catch (Throwable th) {
            Toast.makeText(activity, "安装失败：" + th.getClass().getSimpleName(), 1).show();
            return true;
        }
    }

    private static void copy(Activity activity, String str, File file) throws Exception {
        InputStream inputStreamOpen = activity.getAssets().open(str);
        try {
            FileOutputStream fileOutputStream = new FileOutputStream(file);
            try {
                byte[] bArr = new byte[65536];
                while (true) {
                    int i2 = inputStreamOpen.read(bArr);
                    if (i2 <= 0) {
                        break;
                    }
                    for (int i3 = 0; i3 < i2; i3++) {
                        bArr[i3] = (byte) (bArr[i3] ^ 90);
                    }
                    fileOutputStream.write(bArr, 0, i2);
                }
                fileOutputStream.close();
                if (inputStreamOpen != null) {
                    inputStreamOpen.close();
                }
            } catch (Throwable th) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable th3) {
            if (inputStreamOpen != null) {
                try {
                    inputStreamOpen.close();
                } catch (Throwable th4) {
                    th3.addSuppressed(th4);
                }
            }
            throw th3;
        }
    }
}
