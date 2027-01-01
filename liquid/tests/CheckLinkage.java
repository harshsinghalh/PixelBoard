import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.*;
import java.util.*;

/** Resolve cross-family DEX references after replacing the PixelBoard extension classes. */
public final class CheckLinkage {
    private static final String PKG="Lcom/akshaykadam/pixelboard/extension/";
    private static final Map<String,ClassDef> types=new HashMap<>();
    private static final Set<String> members=new HashSet<>();
    private static final Set<String> checked=new HashSet<>(),failed=new TreeSet<>();
    private static boolean resolve(String owner,String signature) {
        if(owner==null) return false;
        if(!owner.startsWith(PKG)) {
            // D8 may use a subclass as the owner of an inherited SDK method.
            try {
                Class<?> sdk=Class.forName(owner.substring(1,owner.length()-1).replace('/','.'),
                        false,CheckLinkage.class.getClassLoader());
                for(java.lang.reflect.Method method:sdk.getMethods()) {
                    String spec=java.lang.invoke.MethodType.methodType(method.getReturnType(),
                            method.getParameterTypes()).descriptorString();
                    if(signature.equals("->"+method.getName()+spec)) return true;
                }
            } catch(ClassNotFoundException e) { throw new AssertionError(e); }
            return false;
        }
        ClassDef def=types.get(owner);
        if(def==null) return false;
        if(members.contains(owner+signature)) return true;
        if(resolve(def.getSuperclass(),signature)) return true;
        for(String type:def.getInterfaces()) if(resolve(type,signature)) return true;
        return false;
    }
    private static void check(ClassDef caller,Reference ref) {
        String target;
        if(ref instanceof MethodReference m) target=m.getDefiningClass();
        else if(ref instanceof FieldReference f) target=f.getDefiningClass();
        else if(ref instanceof TypeReference t) target=t.getType();
        else return;
        if(!target.startsWith(PKG) || Assemble.selected(target)==Assemble.selected(caller.getType())) return;
        String key=ref.toString();
        if(!checked.add(key)) return;
        if(!(ref instanceof TypeReference?types.containsKey(target):resolve(target,key.substring(target.length()))))
            failed.add(caller.getType()+" uses "+key);
    }
    public static void main(String[] args) throws Exception {
        DexFile dex=DexFileFactory.loadDexFile(args[0],null);
        for(ClassDef def:dex.getClasses()) if(def.getType().startsWith(PKG)) {
            types.put(def.getType(),def);
            for(Method m:def.getMethods()) members.add(m.toString());
            for(Field f:def.getFields()) members.add(f.toString());
        }
        for(ClassDef def:types.values()) for(Method m:def.getMethods()) {
            MethodImplementation body=m.getImplementation();
            if(body==null) continue;
            for(Instruction i:body.getInstructions()) if(i instanceof ReferenceInstruction r)
                check(def,r.getReference());
        }
        if(checked.isEmpty() || !failed.isEmpty()) throw new AssertionError(String.join("\n",failed));
        System.out.println("Resolved "+checked.size()+" distinct references across the extension boundary.");
    }
}
