package com.akshaykadam.pixelboard.extension.glass;

import android.content.Context;
import java.io.*;
import java.security.MessageDigest;
import java.util.zip.GZIPInputStream;

/** Only shipped models are accepted. Extract privately, verify, then publish by atomic rename. */
final class ModelFiles {
    private static final String LATIN = "93d31b5893148bc52012611ad0075fd84d1b51eee5b32bac8fca39fa1c8afdf3";
    private static final String INDIC = "8b936c34c4aa1857425c016e5e304db87419129d3509835fd539ade5ddd4a133";
    private static final String VAD = "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31";

    static TinyEngine load(Context ctx, String language) throws Exception {
        boolean indic = language.equals("hi") || language.equals("mr") || language.equals("ur");
        String model = unpack(ctx,indic?"hi":"en",indic?INDIC:LATIN);
        return new TinyEngine(model,unpack(ctx,"vad",VAD),language);
    }

    private static String hex(MessageDigest d) {
        return String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,d.digest()));
    }

    static boolean valid(File file,String expected) throws Exception {
        if (!file.isFile() || file.length()==0) return false;
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try (InputStream in=new FileInputStream(file)) {
            byte[] buf=new byte[65536];
            for(int n;(n=in.read(buf))!=-1;) digest.update(buf,0,n);
        }
        return expected.equals(hex(digest));
    }

    private static synchronized String unpack(Context c, String key, String hash) throws Exception {
        File dir = new File(c.getNoBackupFilesDir(),"pixelboard-models");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("No local storage");
        File model = new File(dir,key+"-"+hash);
        if (valid(model,hash)) return model.getPath();
        File next = File.createTempFile("model-", ".part", dir);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream raw = c.getAssets().open("pixelboard/"+key+".gz");
                 InputStream in = new GZIPInputStream(raw,65536);
                 FileOutputStream out = new FileOutputStream(next)) {
                byte[] buf = new byte[65536];
                for (int n; (n=in.read(buf))!=-1;) {
                    out.write(buf,0,n);
                    digest.update(buf,0,n);
                }
                out.getFD().sync();
            }
            if (!hash.equals(hex(digest)) || !next.renameTo(model))
                throw new IOException("Cannot verify speech model");
            return model.getPath();
        } finally {
            if (next.exists()) next.delete();
        }
    }
}
