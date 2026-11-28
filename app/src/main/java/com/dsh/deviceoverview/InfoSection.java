package com.dsh.deviceoverview;

import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes.dex */
public final class InfoSection {
    public final List<Row> rows = new ArrayList();
    public final String title;

    public InfoSection(String str) {
        this.title = str;
    }

    public InfoSection add(String str, String str2) {
        this.rows.add(new Row(str, str2, false));
        return this;
    }

    public InfoSection addMono(String str, String str2) {
        this.rows.add(new Row(str, str2, true));
        return this;
    }

    public static final class Row {
        public final String key;
        public final boolean mono;
        public final String value;

        public Row(String str, String str2, boolean z) {
            this.key = str;
            this.value = str2;
            this.mono = z;
        }
    }
}
