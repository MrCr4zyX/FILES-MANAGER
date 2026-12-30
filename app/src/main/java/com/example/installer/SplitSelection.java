package com.example.installer;

import java.util.*;

/** Conservative targeting using manifest split IDs, never archive filenames. */
public final class SplitSelection {
    private static final Set<String> ABI = new HashSet<>(Arrays.asList(
        "arm64_v8a","armeabi_v7a","armeabi","x86","x86_64","mips","mips64","riscv64"));
    private static final Map<String,Integer> DPI = new HashMap<>();
    static {
        DPI.put("ldpi",120); DPI.put("mdpi",160); DPI.put("tvdpi",213); DPI.put("hdpi",240);
        DPI.put("xhdpi",320); DPI.put("xxhdpi",480); DPI.put("xxxhdpi",640);
    }
    private static String qualifier(String split) {
        if (split.startsWith("config.")) return split.substring(7);
        int p = split.lastIndexOf(".config.");
        return p < 0 ? "" : split.substring(p+8);
    }
    private static String group(ApkManifestReader.Info info) {
        if (!info.configForSplit.isEmpty()) return "base".equals(info.configForSplit) ? "" : info.configForSplit;
        int p = info.split.lastIndexOf(".config.");
        return p < 0 ? "" : info.split.substring(0,p);
    }
    public static List<Integer> select(List<ApkManifestReader.Info> infos, String[] supportedAbis, int density) {
        if (infos.isEmpty()) throw new IllegalArgumentException("Không có APK.");
        ApkManifestReader.Info base = null;
        Set<String> ids = new HashSet<>();
        Map<String,Set<String>> abis = new HashMap<>();
        Map<String,Integer> bestDpi = new HashMap<>();
        for (int i=0;i<infos.size();i++) {
            ApkManifestReader.Info x=infos.get(i);
            if (!ids.add(x.split)) throw new IllegalArgumentException("Trùng split hoặc nhiều biến thể APK. Hãy dùng bộ APKS của một thiết bị.");
            if (x.split.isEmpty()) base=x;
            String q=qualifier(x.split), g=group(x);
            if (!x.feature && ABI.contains(q)) abis.computeIfAbsent(g,k->new HashSet<>()).add(q);
            if (!x.feature && DPI.containsKey(q)) {
                int prev=bestDpi.getOrDefault(g,-1);
                if (prev<0 || distance(DPI.get(q),density)<distance(DPI.get(qualifier(infos.get(prev).split)),density))
                    bestDpi.put(g,i);
            }
        }
        if (base==null) throw new IllegalArgumentException("Thiếu APK gốc (base).");
        for (ApkManifestReader.Info x:infos) {
            if (!base.packageName.equals(x.packageName) || base.versionCode!=x.versionCode || base.versionMajor!=x.versionMajor)
                throw new IllegalArgumentException("APK khác package hoặc phiên bản.");
            for (String dep:x.dependencies) if (!ids.contains(dep)) throw new IllegalArgumentException("Thiếu split phụ thuộc: "+dep);
            String g=group(x);
            if (!x.feature && !g.isEmpty() && !ids.contains(g)) throw new IllegalArgumentException("Thiếu feature split: "+g);
        }
        String abi=null;
        if (!abis.isEmpty()) {
            for (String supported:supportedAbis) {
                String candidate=supported.replace('-','_');
                boolean all=true;
                for (Set<String> set:abis.values()) if (!set.contains(candidate)) { all=false; break; }
                if (all) { abi=candidate; break; }
            }
            if (abi==null) throw new IllegalArgumentException("Không có bộ ABI phù hợp thiết bị.");
        }
        List<Integer> picked=new ArrayList<>();
        for (int i=0;i<infos.size();i++) {
            ApkManifestReader.Info x=infos.get(i);
            String q=qualifier(x.split), g=group(x);
            if (!x.feature && ABI.contains(q) && !q.equals(abi)) continue;
            if (!x.feature && DPI.containsKey(q) && !Objects.equals(bestDpi.get(g),i)) continue;
            picked.add(i);
        }
        return picked;
    }
    private static double distance(int dpi,int target) { return Math.abs(Math.log((double)dpi/Math.max(1,target))); }
}
