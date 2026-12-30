package com.example.installer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Bounded reader of Android binary XML; reads only package identity and split declarations. */
public final class ApkManifestReader {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private static final int MAX = 4 * 1024 * 1024;

    public static final class Info {
        public String packageName = "", split = "", configForSplit = "", versionName = "";
        public long versionCode = -1, versionMajor = 0;
        public boolean feature;
        public final List<String> dependencies = new ArrayList<>();
    }

    private final ByteBuffer b;
    private String[] strings;
    private ApkManifestReader(byte[] bytes) {
        check(bytes.length >= 8 && bytes.length <= MAX, "Manifest size");
        b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }
    public static Info parse(byte[] bytes) { return new ApkManifestReader(bytes).parse(); }
    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException("AndroidManifest: " + message);
    }
    private int u16(int p) { return b.getShort(p) & 0xffff; }
    private int i32(int p) { return b.getInt(p); }
    private int u8(int p) { return b.get(p) & 255; }
    private String string(int index) {
        if (index == -1) return "";
        check(strings != null && index >= 0 && index < strings.length, "Bad string index");
        return strings[index];
    }
    private int[] length8(int p, int end) {
        check(p < end, "Truncated string");
        int n = u8(p++);
        if ((n & 128) != 0) { check(p < end, "Truncated string"); n = ((n & 127) << 8) | u8(p++); }
        return new int[]{n, p};
    }
    private int[] length16(int p, int end) {
        check(p <= end - 2, "Truncated string");
        int n = u16(p); p += 2;
        if ((n & 0x8000) != 0) { check(p <= end - 2, "Truncated string"); n = ((n & 0x7fff) << 16) | u16(p); p += 2; }
        return new int[]{n, p};
    }
    private void pool(int p, int header, int end) {
        check(header >= 28 && p <= end - 28, "String pool header");
        int count = i32(p + 8), flags = i32(p + 16), start = i32(p + 20);
        int styleStart = i32(p + 24);
        check(count >= 0 && count <= 100000 && (long) header + count * 4L <= start && start <= end - p, "String pool bounds");
        int dataEnd = styleStart == 0 ? end : p + styleStart;
        check(dataEnd >= p + start && dataEnd <= end, "String data bounds");
        check(strings == null, "Duplicate string pool");
        strings = new String[count];
        long decodedBudget = 0;
        for (int i = 0; i < count; i++) {
            int offset = i32(p + header + 4*i);
            check(offset >= 0 && offset < dataEnd - p - start, "String offset");
            int q = p + start + offset;
            if ((flags & 0x100) != 0) {
                int[] chars = length8(q, dataEnd), bytes = length8(chars[1], dataEnd);
                check(bytes[0] <= dataEnd - bytes[1] - 1 && u8(bytes[1] + bytes[0]) == 0, "String bounds");
                decodedBudget += bytes[0];
                check(decodedBudget <= 8L * 1024 * 1024, "String pool expansion");
                strings[i] = new String(b.array(), bytes[1], bytes[0], StandardCharsets.UTF_8);
            } else {
                int[] chars = length16(q, dataEnd);
                check(chars[0] <= (dataEnd - chars[1] - 2) / 2, "String bounds");
                check(u16(chars[1] + chars[0] * 2) == 0, "String terminator");
                decodedBudget += chars[0] * 2L;
                check(decodedBudget <= 8L * 1024 * 1024, "String pool expansion");
                strings[i] = new String(b.array(), chars[1], chars[0] * 2, StandardCharsets.UTF_16LE);
            }
        }
    }
    private String attrValue(int p) {
        int raw = i32(p+8), type = u8(p+15), data = i32(p+16);
        if (type == 0x10 || type == 0x11) return Long.toString(data & 0xffffffffL);
        if (type == 0x12) return data == 0 ? "false" : "true";
        if (raw != -1) return string(raw);
        if (type == 3) return string(data);
        return "";
    }
    private Info parse() {
        int rootHeader = u16(2), limit = i32(4);
        check(u16(0) == 3 && rootHeader >= 8 && limit == b.capacity() && rootHeader <= limit, "Not binary XML");
        Info result = new Info();
        boolean found = false;
        for (int p = rootHeader; p < limit; ) {
            check(p <= limit-8, "Truncated chunk");
            int type = u16(p), header = u16(p+2), size = i32(p+4);
            check(header >= 8 && size >= header && size <= limit-p, "Chunk bounds");
            int end = p+size;
            if (type == 1) pool(p, header, end);
            else if (type == 0x102) {
                check(header >= 16 && p <= end-36, "Element header");
                int ext = p+header;
                check(ext <= end-20, "Element bounds");
                String tag = string(i32(ext+4));
                int start = u16(ext+8), stride = u16(ext+10), count = u16(ext+12);
                check(start >= 20 && stride >= 20 && (long) ext+start+(long)stride*count <= end, "Attribute bounds");
                if ("manifest".equals(tag)) {
                    check(!found, "Duplicate root"); found = true;
                }
                for (int j = 0; j < count; j++) {
                    int a = ext+start+j*stride;
                    String ns = string(i32(a)), name = string(i32(a+4));
                    String value = attrValue(a);
                    if ("manifest".equals(tag)) {
                        if (ns.isEmpty() && "package".equals(name)) result.packageName = value;
                        if (ns.isEmpty() && "split".equals(name)) result.split = value;
                        if ((ns.isEmpty() || ANDROID.equals(ns)) && "configForSplit".equals(name)) result.configForSplit = value;
                        if ((ns.isEmpty() || ANDROID.equals(ns)) && "isFeatureSplit".equals(name)) result.feature = "true".equals(value) || "1".equals(value);
                        if (ANDROID.equals(ns) && "versionCode".equals(name)) result.versionCode = Long.parseLong(value);
                        if (ANDROID.equals(ns) && "versionCodeMajor".equals(name)) result.versionMajor = Long.parseLong(value);
                        if (ANDROID.equals(ns) && "versionName".equals(name)) result.versionName = value;
                    } else if ("uses-split".equals(tag) && ANDROID.equals(ns) && "name".equals(name) && !value.isEmpty()) {
                        result.dependencies.add(value);
                    }
                }
            }
            p = end;
        }
        check(found && result.packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"), "Invalid package");
        check(result.versionCode >= 0 && result.versionCode <= 0xffffffffL && result.versionMajor >= 0 && result.versionMajor <= 0x7fffffffL, "Invalid version");
        check(result.split.isEmpty() || result.split.matches("[A-Za-z0-9_.-]+"), "Invalid split");
        return result;
    }
}
