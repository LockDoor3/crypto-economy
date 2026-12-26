package com.sss.cryptoeconomy.realty;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.*;
import java.util.*;

/** A bounded, content-checked cache of immutable imports, never a site or money authorization. */
final class RealtyImportCache {
    static final int ENTRY_CELLS = 500_000;
    private static final long FILE_BYTES = 4L << 20;
    private static final int CELLS = 1_000_000, ENTRIES = 4;
    private record Stamp(FileTime modified,FileTime created,long bytes,Object key) {
        static Stamp read(Path path)throws IOException {
            var a=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            if(!a.isRegularFile())throw new IOException("Not a schematic file");
            return new Stamp(a.lastModifiedTime(),a.creationTime(),a.size(),a.fileKey());
        }
    }
    private record Signature(Stamp stamp,String digest) {}
    private record Value(Signature signature,RealtyLimits limits,LitematicReader.Blueprint blueprint,RealtyQuote.MaterialBill materials) {
        int cells(){return blueprint.cells().size()+blueprint.airPositions().size()+blueprint.protectedCells().size();}
    }
    record Parsed(LitematicReader.Blueprint blueprint,RealtyQuote.MaterialBill materials,boolean complete) {}
    private static final LinkedHashMap<Path,Value> CACHE=new LinkedHashMap<>(8,0.75f,true);
    private static int used;
    private RealtyImportCache(){}
    private static Signature signature(Path path,Stamp stamp)throws IOException {
        // Hash even when timestamps match. Read a bounded number of bytes; never follow a replaced link.
        if(stamp.bytes()>FILE_BYTES)return new Signature(stamp,null);
        MessageDigest d;
        try{d=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
        try(var in=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)){
            byte[] buf=new byte[8192];long read=0;int n;
            while((n=in.read(buf))!=-1){read+=n;if(read>FILE_BYTES)throw new IOException("Schematic changed during import");d.update(buf,0,n);}
            if(read!=stamp.bytes())throw new IOException("Schematic changed during import");
        }
        if(!stamp.equals(Stamp.read(path)))throw new IOException("Schematic changed during import");
        return new Signature(stamp,HexFormat.of().formatHex(d.digest()));
    }
    private static synchronized Value lookup(Path p,Signature sig,RealtyLimits limits){
        var v=CACHE.get(p);
        if(v!=null&&v.signature.equals(sig)&&limits.sameImportAs(v.limits))return v;
        if(v!=null){CACHE.remove(p);used-=v.cells();}
        return null;
    }
    private static synchronized void remember(Path p,Value v){
        int n=v.cells();if(n>ENTRY_CELLS)return;
        var old=CACHE.put(p,v);if(old!=null)used-=old.cells();used+=n;
        while(used>CELLS||CACHE.size()>ENTRIES){
            var it=CACHE.entrySet().iterator();used-=it.next().getValue().cells();it.remove();
        }
    }
    static Parsed read(Path file,RealtyLimits limits,boolean selection)throws IOException {
        Path p=file.toAbsolutePath().normalize();
        var stamp=Stamp.read(p);
        var sig=signature(p,stamp);
        // Current launch has the same block registry; import policy changes always invalidate the entry.
        if(sig.digest()!=null){
            var hit=lookup(p,sig,limits);
            if(hit!=null)return new Parsed(hit.blueprint,hit.materials,true);
        }
        Parsed parsed;
        if(selection||sig.digest()==null){
            var bp=SchemeImports.readAnchored(p,limits,selection);
            parsed=new Parsed(bp,RealtyQuote.catalogMaterials(bp),selection);
        }else parsed=SchemeImports.readCacheableSummary(p,limits);
        var after=signature(p,Stamp.read(p));
        if(!sig.equals(after))throw new IOException("Schematic changed during import");
        if(sig.digest()!=null&&parsed.complete())remember(p,new Value(sig,limits,parsed.blueprint(),parsed.materials()));
        return parsed;
    }
}
