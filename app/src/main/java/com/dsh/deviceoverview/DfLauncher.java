package com.dsh.deviceoverview;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import androidx.core.view.ViewCompat;

/* JADX INFO: loaded from: classes.dex */
public class DfLauncher extends Activity {
    static final String ACT = "df.root.MainActivity";
    static final String ASSET = "dirtyfrag.apk";
    static final String PKG = "df.root";
    private boolean jumped = false;
    private TextView status;

    public void installViaViewer(File file) {
        try {
            Uri uriUriFor = ApkProvider.uriFor(file.getName());
            Intent intent = new Intent("android.intent.action.VIEW");
            intent.setDataAndType(uriUriFor, "application/vnd.android.package-archive");
            intent.addFlags(1);
            startActivity(intent);
        } catch (Throwable th) {
            setStatus("打开安装器失败：" + th);
        }
    }

    private int dp(int i2) {
        return Math.round(i2 * getResources().getDisplayMetrics().density);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean installed() {
        try {
            getPackageManager().getPackageInfo("df.root", 0);
            return true;
        } catch (Throwable th) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setStatus(final String str) {
        runOnUiThread(new Runnable() { // from class: com.dsh.deviceoverview.DfLauncher.1
            @Override // java.lang.Runnable
            public void run() {
                if (DfLauncher.this.status != null) {
                    DfLauncher.this.status.setText(str);
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void launchTool() {
        if (this.jumped) {
            return;
        }
        this.jumped = true;
        try {
            Intent intent = new Intent("android.intent.action.MAIN");
            intent.setClassName("df.root", ACT);
            intent.addFlags(268435456);
            startActivity(intent);
            finish();
        } catch (Throwable th) {
            setStatus("启动失败：" + th.getMessage());
            this.jumped = false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public File copyAsset() throws Exception {
        File file = new File(getCacheDir(), ASSET);
        InputStream inputStreamOpen = getAssets().open(ASSET);
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        byte[] bArr = new byte[65536];
        while (true) {
            int i2 = inputStreamOpen.read(bArr);
            if (i2 > 0) {
                fileOutputStream.write(bArr, 0, i2);
            } else {
                fileOutputStream.close();
                inputStreamOpen.close();
                return file;
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean suInstall(File file) {
        try {
            Process processExec = Runtime.getRuntime().exec(new String[]{"su", "-c", "pm install -r -d \"" + file.getAbsolutePath() + "\""});
            StringBuilder sb = new StringBuilder();
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(processExec.getInputStream()));
            while (true) {
                String line = bufferedReader.readLine();
                if (line == null) {
                    break;
                }
                sb.append(line);
            }
            bufferedReader.close();
            return processExec.waitFor() == 0 && sb.indexOf("Success") >= 0;
        } catch (Throwable th) {
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void packageInstallerInstall(File file) {
        try {
            PackageInstaller packageInstaller = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams sessionParams = new PackageInstaller.SessionParams(1);
            sessionParams.setAppPackageName("df.root");
            int iCreateSession = packageInstaller.createSession(sessionParams);
            PackageInstaller.Session sessionOpenSession = packageInstaller.openSession(iCreateSession);
            OutputStream outputStreamOpenWrite = sessionOpenSession.openWrite("base.apk", 0L, file.length());
            FileInputStream fileInputStream = new FileInputStream(file);
            byte[] bArr = new byte[65536];
            while (true) {
                int i2 = fileInputStream.read(bArr);
                if (i2 > 0) {
                    outputStreamOpenWrite.write(bArr, 0, i2);
                } else {
                    fileInputStream.close();
                    sessionOpenSession.fsync(outputStreamOpenWrite);
                    outputStreamOpenWrite.close();
                    sessionOpenSession.commit(PendingIntent.getBroadcast(this, iCreateSession, new Intent(), 201326592).getIntentSender());
                    setStatus("正在安装，系统确认后自动打开…");
                    return;
                }
            }
        } catch (Throwable th) {
            setStatus("安装失败：" + th);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void pollInstall() {
        final Handler handler = new Handler(Looper.getMainLooper());
        final int[] iArr = {0};
        handler.postDelayed(new Runnable() { // from class: com.dsh.deviceoverview.DfLauncher.2
            @Override // java.lang.Runnable
            public void run() {
                int[] iArr2 = iArr;
                iArr2[0] = iArr2[0] + 1;
                if (DfLauncher.this.installed()) {
                    DfLauncher.this.launchTool();
                } else if (iArr[0] > 120) {
                    DfLauncher.this.setStatus("还没装好；再点一次 43284 即可继续。");
                } else {
                    handler.postDelayed(this, 600L);
                }
            }
        }, 500L);
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (installed()) {
            launchTool();
            return;
        }
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setGravity(17);
        linearLayout.setBackgroundColor(ViewCompat.MEASURED_STATE_MASK);
        TextView textView = new TextView(this);
        this.status = textView;
        textView.setText("正在准备 DirtyFrag…");
        this.status.setTextSize(13.0f);
        this.status.setTextColor(-1);
        this.status.setTypeface(Typeface.DEFAULT_BOLD);
        this.status.setGravity(17);
        linearLayout.addView(this.status, new LinearLayout.LayoutParams(-2, -2));
        setContentView(linearLayout);
        new Thread(new Runnable() { // from class: com.dsh.deviceoverview.DfLauncher.3
            @Override // java.lang.Runnable
            public void run() {
                try {
                    File fileCopyAsset = DfLauncher.this.copyAsset();
                    DfLauncher.this.setStatus("正在静默安装 DirtyFrag…");
                    if (DfLauncher.this.suInstall(fileCopyAsset)) {
                        DfLauncher.this.setStatus("装好了，正在打开…");
                        DfLauncher.this.launchTool();
                    } else {
                        DfLauncher.this.setStatus("需要系统确认安装…");
                        DfLauncher.this.installViaViewer(fileCopyAsset);
                        DfLauncher.this.pollInstall();
                    }
                } catch (Throwable th) {
                    DfLauncher.this.setStatus("释放安装包失败：" + th);
                }
            }
        }).start();
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        if (!this.jumped && installed()) {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { // from class: com.dsh.deviceoverview.DfLauncher.4
                @Override // java.lang.Runnable
                public void run() {
                    DfLauncher.this.launchTool();
                }
            }, 300L);
        }
    }
}
