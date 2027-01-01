// Build only the two source-changed PixelBoard class families and the new glass package.
// All remaining classes (including generated resources and translations) come from the pinned build.
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import java.io.File;
import java.util.*;

public final class Assemble {
    static final String P="Lcom/akshaykadam/pixelboard/extension/";
    static final String A=P+"settings/GboardPatchesSettingsActivity";
    static final String K=P+"keyboard/GboardKeyboardAppearanceRuntime";

    static boolean selected(String type) {
        return type.startsWith(P+"glass/") || type.startsWith(A+"$") || type.equals(A+";")
                || type.startsWith(K+"$") || type.equals(K+";");
    }

    public static void main(String[] args) throws Exception {
        DexFile original=DexFileFactory.loadDexFile(args[0],null);
        DexFile overlay=DexFileFactory.loadDexFile(args[1],null);
        DexPool pool=new DexPool(original.getOpcodes());
        Set<String> was=new HashSet<>(), now=new HashSet<>(), kept=new HashSet<>();
        for (ClassDef c : original.getClasses()) {
            if (selected(c.getType())) was.add(c.getType());
            else { kept.add(c.getType()); pool.internClass(c); }
        }
        for (ClassDef c : overlay.getClasses()) {
            if (!selected(c.getType())) throw new IllegalStateException("Unexpected class "+c.getType());
            now.add(c.getType());
            pool.internClass(c);
        }
        for (String root:List.of(K+";",A+";")) {
            if (!was.contains(root) || !now.contains(root)) throw new IllegalStateException(root);
        }
        if (!now.contains(P+"glass/TinyEngine;")) throw new IllegalStateException("Missing TinyASR");
        FileDataStore dst=new FileDataStore(new File(args[2]));
        try { pool.writeTo(dst); } finally { dst.close(); }
        Set<String> actual=new HashSet<>();
        for (ClassDef c:DexFileFactory.loadDexFile(args[2],null).getClasses()) actual.add(c.getType());
        kept.addAll(now);
        if (!actual.equals(kept)) throw new IllegalStateException("Class roster changed");
        System.out.println("Recompiled "+now.size()+" PixelBoard classes. Primary DEX has "+actual.size()+" classes.");
    }
}
