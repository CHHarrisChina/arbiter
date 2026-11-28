package com.dsh.deviceoverview;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import androidx.core.os.EnvironmentCompat;

/* JADX INFO: loaded from: classes.dex */
public final class DeviceReport {
    public int sdkInt;
    public String deviceName = "";
    public String brand = "";
    public String model = "";
    public String deviceCode = "";
    public String product = "";
    public String androidId = "";
    public String androidVersion = "";
    public String securityPatch = "";
    public String buildId = "";
    public String fingerprint = "";
    public String buildTime = "";
    public String kernelRelease = "";
    public String kernelArch = "";
    public String kernelBuild = "";
    public String radio = "";
    public String bootloader = "";
    public String blStatus = "";
    public String displayVersion = "";
    public String generatedAt = "";
    public final List<InfoSection> sections = new ArrayList();

    public String title() {
        if (!isReal(this.deviceName) || this.deviceName.equalsIgnoreCase(EnvironmentCompat.MEDIA_UNKNOWN)) {
            return isReal(this.model) ? this.model : "Android 设备";
        }
        return this.deviceName;
    }

    public String subtitle() {
        StringBuilder sb = new StringBuilder();
        appendPart(sb, this.brand);
        if (isReal(this.model) && !this.model.equalsIgnoreCase(title())) {
            appendPart(sb, this.model);
        }
        appendPart(sb, this.deviceCode);
        return sb.toString();
    }

    public String androidLine() {
        return "Android " + (isReal(this.androidVersion) ? this.androidVersion : "—") + "  ·  API " + this.sdkInt;
    }

    public String toPlainText() {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("设备信息报告\n生成时间：");
        sb.append(this.generatedAt);
        sb.append("\n设备：");
        sb.append(title());
        sb.append("\n\n");
        for (InfoSection infoSection : this.sections) {
            sb.append("===== ");
            sb.append(infoSection.title);
            sb.append(" =====\n");
            for (InfoSection.Row row : infoSection.rows) {
                sb.append(row.key);
                sb.append("：");
                sb.append(row.value);
                sb.append('\n');
            }
            sb.append('\n');
        }
        sb.append("---\n数据读取自本机系统接口，应用未申请任何权限，也不会联网。\n设备信息 v1.1.0");
        return sb.toString();
    }

    public static String nowText() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
    }

    private static void appendPart(StringBuilder sb, String str) {
        if (isReal(str)) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append(str);
        }
    }

    private static boolean isReal(String str) {
        return (str == null || str.trim().isEmpty() || "—".equals(str.trim())) ? false : true;
    }
}
