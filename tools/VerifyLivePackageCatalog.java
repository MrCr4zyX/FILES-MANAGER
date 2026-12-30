import com.example.data.LivePackageCatalog;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

public class VerifyLivePackageCatalog {
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        File root = Files.createTempDirectory("apk-catalog").toFile();
        try {
            File stale = new File(root,"deleted.apk");
            File keep = new File(root,"keep.APK");
            File split = new File(root,"backup.apks");
            File hidden = new File(root,".hidden.xapk");
            File folder = new File(root,"directory.apk");
            Files.write(keep.toPath(),new byte[]{1,2,3});
            Files.write(split.toPath(),new byte[]{4,5});
            Files.write(hidden.toPath(),new byte[]{6});
            check(folder.mkdir());
            Set<String> seen = new HashSet<>();
            check(LivePackageCatalog.accept(stale.getPath(),false,seen)==null);
            check(LivePackageCatalog.accept(folder.getPath(),false,seen)==null);
            check(LivePackageCatalog.accept(hidden.getPath(),false,seen)==null);
            check(LivePackageCatalog.accept(keep.getPath(),false,seen).length()==3);
            check(LivePackageCatalog.accept(keep.getPath(),false,seen)==null);
            check(LivePackageCatalog.accept(split.getPath(),false,seen).length()==2);
            check(LivePackageCatalog.accept(hidden.getPath(),true,seen)!=null);
            check(keep.delete());
            seen.clear();
            check(LivePackageCatalog.accept(keep.getPath(),false,seen)==null);
            Files.write(keep.toPath(),new byte[]{9});
            check(LivePackageCatalog.accept(keep.getPath(),false,seen).length()==1);
            for (String ext:Arrays.asList("apk","apks","xapk","apkm","aab")) check(LivePackageCatalog.isPackagePath("a."+ext));
            check(!LivePackageCatalog.isPackagePath("a.apk.zip"));
            System.out.println("PASS stale index, deletion, recreation, hidden, duplicate, directory and all package formats");
        } finally {
            for(File f:Objects.requireNonNull(root.listFiles())) f.delete();
            root.delete();
        }
    }
}
