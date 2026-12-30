import com.example.installer.ApkManifestReader;
import com.example.installer.SplitSelection;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipFile;
import java.io.*;

public class VerifyPackageEngine {
    static void check(boolean yes) { if (!yes) throw new AssertionError(); }
    static void fail(Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection"); }
        catch (IllegalArgumentException expected) {}
    }
    static ApkManifestReader.Info part(String split) {
        ApkManifestReader.Info x = new ApkManifestReader.Info();
        x.packageName="com.example.test";x.versionCode=7;x.split=split;
        return x;
    }
    // Construct a small valid binary XML fixture and exercise both string-pool encodings.
    static byte[] manifest(boolean utf8, String split) throws IOException {
        String[] words={"manifest","package","com.example.test","split",split,
            "http://schemas.android.com/apk/res/android","versionCode","versionName","7.1"};
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        int[] offsets=new int[words.length];
        for(int i=0;i<words.length;i++){
            String w=words[i];offsets[i]=data.size();
            byte[] bytes=w.getBytes(utf8? StandardCharsets.UTF_8:StandardCharsets.UTF_16LE);
            if(utf8){data.write(w.length());data.write(bytes.length);}
            else {data.write(w.length());data.write(0);}
            data.write(bytes);data.write(0);if(!utf8)data.write(0);
        }
        while(data.size()%4!=0)data.write(0);
        int poolSize=28+4*words.length+data.size(), elementSize=36+4*20;
        ByteBuffer b=ByteBuffer.allocate(8+poolSize+elementSize).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort((short)3).putShort((short)8).putInt(b.capacity());
        b.putShort((short)1).putShort((short)28).putInt(poolSize).putInt(words.length).putInt(0)
            .putInt(utf8?0x100:0).putInt(28+4*words.length).putInt(0);
        for(int o:offsets)b.putInt(o);b.put(data.toByteArray());
        b.putShort((short)0x102).putShort((short)16).putInt(elementSize).putInt(1).putInt(-1);
        b.putInt(-1).putInt(0).putShort((short)20).putShort((short)20).putShort((short)4)
            .putShort((short)0).putShort((short)0).putShort((short)0);
        attr(b,-1,1,2,3,2); attr(b,-1,3,4,3,4);attr(b,5,6,-1,0x10,7);attr(b,5,7,8,3,8);
        return b.array();
    }
    static void attr(ByteBuffer b,int ns,int name,int raw,int type,int value){
        b.putInt(ns).putInt(name).putInt(raw).putShort((short)8).put((byte)0).put((byte)type).putInt(value);
    }
    public static void main(String[] args) throws Exception {
        for(boolean utf8:new boolean[]{true,false}){
            byte[] manifest=manifest(utf8,"config.arm64_v8a");
            ApkManifestReader.Info info=ApkManifestReader.parse(manifest);
            check(info.packageName.equals("com.example.test") && info.split.equals("config.arm64_v8a"));
            check(info.versionCode==7 && info.versionName.equals("7.1"));
            fail(()->ApkManifestReader.parse(Arrays.copyOf(manifest,manifest.length-1)));
        }
        List<ApkManifestReader.Info> list=Arrays.asList(part(""),part("config.arm64_v8a"),part("config.armeabi_v7a"),
            part("config.xhdpi"),part("config.xxhdpi"),part("config.vi"),part("config.en"));
        check(SplitSelection.select(list,new String[]{"arm64-v8a","armeabi-v7a"},430).equals(Arrays.asList(0,1,4,5,6)));
        check(SplitSelection.select(list,new String[]{"armeabi-v7a"},320).equals(Arrays.asList(0,2,3,5,6)));
        fail(()->SplitSelection.select(list,new String[]{"x86"},320));
        fail(()->SplitSelection.select(Arrays.asList(part(""),part("")),new String[]{"x86"},320));
        fail(()->SplitSelection.select(Arrays.asList(part("config.vi")),new String[]{"x86"},320));
        ApkManifestReader.Info mismatch=part("config.vi");mismatch.versionCode=8;
        fail(()->SplitSelection.select(Arrays.asList(part(""),mismatch),new String[]{"x86"},320));
        ApkManifestReader.Info feature=part("feature"); feature.feature=true;feature.dependencies.add("missing");
        fail(()->SplitSelection.select(Arrays.asList(part(""),feature),new String[]{"x86"},320));
        ApkManifestReader.Info f1=part("feature.config.arm64_v8a");
        fail(()->SplitSelection.select(Arrays.asList(part(""),f1),new String[]{"arm64-v8a"},320));
        if(args.length>0)try(ZipFile zip=new ZipFile(args[0])){
            byte[] bytes=zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readAllBytes();
            check(!ApkManifestReader.parse(bytes).packageName.isEmpty());
            System.out.println("PASS real APK binary manifest");
        }
        System.out.println("PASS UTF-8/UTF-16 manifest, malformed input, ABI/DPI, missing base, duplicates, version and dependencies");
    }
}
