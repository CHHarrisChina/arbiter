package com.dsh.deviceoverview;

import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.system.Os;
import android.system.StructUtsname;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import androidx.core.os.EnvironmentCompat;

/* JADX INFO: loaded from: classes.dex */
public final class InfoCollector {
    private InfoCollector() {
    }

    public static DeviceReport collect(Context context) {
        Context applicationContext = context.getApplicationContext();
        DeviceReport deviceReport = new DeviceReport();
        deviceReport.generatedAt = DeviceReport.nowText();
        deviceReport.model = clean(Build.MODEL);
        deviceReport.brand = clean(Build.BRAND);
        deviceReport.deviceCode = clean(Build.DEVICE);
        deviceReport.product = clean(Build.PRODUCT);
        deviceReport.deviceName = readDeviceName(applicationContext, deviceReport.model);
        deviceReport.androidId = safeAndroidId(applicationContext);
        String strClean = clean(Build.VERSION.RELEASE);
        if (isReal(strClean) && !"REL".equals(Build.VERSION.CODENAME)) {
            strClean = strClean + "（" + clean(Build.VERSION.CODENAME) + "）";
        }
        deviceReport.androidVersion = strClean;
        deviceReport.sdkInt = Build.VERSION.SDK_INT;
        deviceReport.securityPatch = clean(Build.VERSION.SECURITY_PATCH);
        deviceReport.buildId = clean(Build.ID);
        deviceReport.fingerprint = clean(Build.FINGERPRINT);
        deviceReport.buildTime = formatDate(Build.TIME);
        deviceReport.radio = safeRadio();
        deviceReport.bootloader = clean(Build.BOOTLOADER);
        deviceReport.displayVersion = clean(Build.DISPLAY);
        deviceReport.blStatus = readBootloaderStatus();
        readKernel(deviceReport);
        InfoSection infoSection = new InfoSection("本机");
        infoSection.add("设备名称", deviceReport.deviceName);
        infoSection.add("型号", deviceReport.model);
        infoSection.add("设备代号", deviceReport.deviceCode);
        infoSection.add("系统版本", deviceReport.displayVersion);
        infoSection.add("安卓版本", "Android " + deviceReport.androidVersion + "（API " + deviceReport.sdkInt + "）");
        infoSection.add("安全补丁", deviceReport.securityPatch);
        infoSection.addMono("内核版本", deviceReport.kernelRelease);
        infoSection.add("BL 状态", deviceReport.blStatus);
        InfoSection infoSection2 = new InfoSection("内核与固件");
        infoSection2.addMono("内核版本", deviceReport.kernelRelease);
        infoSection2.addMono("内核架构", deviceReport.kernelArch);
        infoSection2.addMono("内核构建信息", deviceReport.kernelBuild);
        infoSection2.add("基带", deviceReport.radio);
        infoSection2.add("Bootloader", deviceReport.bootloader);
        deviceReport.sections.add(infoSection);
        return deviceReport;
    }

    private static String readBootloaderStatus() {
        String str;
        String strProp = prop("ro.boot.flash.locked");
        String strProp2 = prop("ro.boot.verifiedbootstate");
        String strProp3 = prop("ro.boot.veritymode");
        String str2 = "已解锁";
        if ("1".equals(strProp)) {
            str = "已上锁";
        } else {
            str = "0".equals(strProp) ? "已解锁" : null;
        }
        if ("green".equalsIgnoreCase(strProp2)) {
            str2 = "已上锁";
        } else if (!"orange".equalsIgnoreCase(strProp2)) {
            str2 = "yellow".equalsIgnoreCase(strProp2) ? "已上锁（自签）" : str;
        }
        if (str2 == null) {
            if (strProp3.isEmpty()) {
                return "—";
            }
            return "未知（verity " + strProp3 + "）";
        }
        if (strProp2.isEmpty()) {
            return str2;
        }
        return str2 + " · " + strProp2;
    }

    private static String prop(String str) {
        String strTrim;
        try {
            Process processExec = Runtime.getRuntime().exec(new String[]{"getprop", str});
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(processExec.getInputStream()));
            String line = bufferedReader.readLine();
            bufferedReader.close();
            processExec.waitFor();
            if (line == null) {
                strTrim = "";
            } else {
                strTrim = line.trim();
            }
            return EnvironmentCompat.MEDIA_UNKNOWN.equalsIgnoreCase(strTrim) ? "" : strTrim;
        } catch (Throwable unused) {
            return "";
        }
    }

    private static void readKernel(DeviceReport deviceReport) {
        String file = readFile("/proc/version");
        try {
            StructUtsname structUtsnameUname = Os.uname();
            deviceReport.kernelRelease = clean(structUtsnameUname.release);
            deviceReport.kernelArch = clean(structUtsnameUname.machine);
            deviceReport.kernelBuild = clean(structUtsnameUname.version);
        } catch (Throwable unused) {
        }
        if (!isReal(deviceReport.kernelRelease)) {
            deviceReport.kernelRelease = clean(System.getProperty("os.version"));
        }
        if (!isReal(deviceReport.kernelArch)) {
            deviceReport.kernelArch = clean(System.getProperty("os.arch"));
        }
        if (!isReal(deviceReport.kernelBuild) && !file.isEmpty()) {
            deviceReport.kernelBuild = clean(file);
        }
        if (isReal(deviceReport.kernelRelease) || file.isEmpty()) {
            return;
        }
        String[] strArrSplit = file.split("\\s+");
        if (strArrSplit.length > 2) {
            deviceReport.kernelRelease = clean(strArrSplit[2]);
        }
    }

    private static String safeAndroidId(Context context) {
        try {
            return clean(Settings.Secure.getString(context.getContentResolver(), "android_id"));
        } catch (Throwable unused) {
            return "—";
        }
    }

    private static String safeRadio() {
        try {
            return clean(Build.getRadioVersion());
        } catch (Throwable unused) {
            return "—";
        }
    }

    private static String readDeviceName(Context context, String str) {
        try {
            String string = Settings.Global.getString(context.getContentResolver(), "device_name");
            if (string != null && !string.trim().isEmpty() && !EnvironmentCompat.MEDIA_UNKNOWN.equalsIgnoreCase(string.trim())) {
                return string.trim();
            }
        } catch (Throwable unused) {
        }
        return isReal(str) ? str : "—";
    }

    private static String formatDate(long j) {
        if (j <= 0) {
            return "—";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(j));
    }

    private static String readFile(String str) {
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader bufferedReader = new BufferedReader(new FileReader(str));
            try {
                char[] cArr = new char[2048];
                while (true) {
                    int i2 = bufferedReader.read(cArr);
                    if (i2 < 0 || sb.length() >= 8192) {
                        break;
                    }
                    sb.append(cArr, 0, i2);
                    return sb.toString().trim();
                }
                bufferedReader.close();
            } catch (Throwable th) {
                try {
                    bufferedReader.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        } catch (Throwable unused) {
        }
        return sb.toString().trim();
    }

    private static String clean(String str) {
        if (str == null) {
            return "—";
        }
        String strTrim = str.trim();
        return (strTrim.isEmpty() || EnvironmentCompat.MEDIA_UNKNOWN.equalsIgnoreCase(strTrim) || "null".equalsIgnoreCase(strTrim) || "N/A".equalsIgnoreCase(strTrim)) ? "—" : strTrim;
    }

    private static boolean isReal(String str) {
        return (str == null || str.trim().isEmpty() || "—".equals(str.trim())) ? false : true;
    }
}
