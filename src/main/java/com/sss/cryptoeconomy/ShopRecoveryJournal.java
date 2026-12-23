package com.sss.cryptoeconomy;

import java.io.*;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.CRC32;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** One bounded record per player, under the already locked world. A pending intent is never discarded
 * merely because a different request arrived or an item count now looks similar. Game-thread only. */
final class ShopRecoveryJournal {
    private static final int MAGIC=0x43535231, VERSION=1, MAX_BYTES=2048;
    static final UUID INVALID=new UUID(0L,0L);
    enum Phase { INTENT, SEALED, COMMITTED, ABORTED }
    enum Kind { BUY, STUDY, SALE }
    record Entry(UUID owner, UUID id, UUID previous, Phase phase, Kind kind, BigInteger cents, String item, int count) {
        Entry phase(Phase next){ return new Entry(owner,id,previous,next,kind,cents,item,count); }
        UUID settled(){ return phase==Phase.COMMITTED?id:previous; }
    }

    private final Path parent;
    private final UUID owner;
    ShopRecoveryJournal(Path parent,UUID owner) { this.parent=parent; this.owner=Objects.requireNonNull(owner); }
    private Path dir(){return parent.resolve("shop-recovery");}
    private Path file(){return dir().resolve(owner+".bin");}
    private Path temp(){return dir().resolve(owner+".new");}
    private static boolean present(Path p)throws IOException{
        if(Files.exists(p,NOFOLLOW_LINKS))return true;
        if(Files.notExists(p,NOFOLLOW_LINKS))return false;
        throw new IOException("Cannot inspect shop checkpoint");
    }
    private void directory(boolean create)throws IOException{
        if(!Files.isDirectory(parent,NOFOLLOW_LINKS))throw new IOException("Invalid economy data directory");
        if(!present(dir())&&create)Files.createDirectory(dir());
        if(present(dir())&&!Files.isDirectory(dir(),NOFOLLOW_LINKS))throw new IOException("Invalid shop recovery directory");
    }
    private static void validate(Entry e)throws IOException{
        if(e.id==null||e.owner==null||INVALID.equals(e.id)||INVALID.equals(e.previous)||e.id.equals(e.previous)||
            e.phase==null||e.kind==null||e.cents==null||e.cents.signum()<=0||e.cents.compareTo(BigInteger.TEN.pow(28))>0||
            e.item==null||e.item.length()>512||!e.item.matches("[a-z0-9_.-]+:[a-z0-9/._-]+")||e.count<1||e.count>65536)
            throw new IOException("Invalid shop recovery intent");
    }

    Entry read()throws IOException {
        directory(false);
        if(!present(dir()))return null;
        if(present(temp()))throw new IOException("Unfinished shop checkpoint write; keep both records for review");
        Path p=file(); if(!present(p))return null;
        if(!Files.isRegularFile(p,NOFOLLOW_LINKS))throw new IOException("Invalid shop checkpoint type");
        byte[] all;
        try(InputStream in=Files.newInputStream(p,StandardOpenOption.READ,NOFOLLOW_LINKS)){all=in.readNBytes(MAX_BYTES+1);}
        if(all.length<12||all.length>MAX_BYTES)throw new IOException("Invalid shop checkpoint length");
        CRC32 crc=new CRC32();crc.update(all,0,all.length-4);
        if((int)crc.getValue()!=ByteBuffer.wrap(all,all.length-4,4).getInt())throw new IOException("Damaged shop checkpoint");
        try(var in=new DataInputStream(new ByteArrayInputStream(all,0,all.length-4))){
            if(in.readInt()!=MAGIC||in.readUnsignedByte()!=VERSION)throw new IOException("Unknown shop checkpoint format");
            UUID actor=uuid(in),id=uuid(in),prev=in.readBoolean()?uuid(in):null;
            var phase=Phase.valueOf(in.readUTF());var kind=Kind.valueOf(in.readUTF());
            var entry=new Entry(actor,id,prev,phase,kind,new BigInteger(in.readUTF()),in.readUTF(),in.readInt());
            if(!owner.equals(actor)||in.read()!=-1)throw new IOException("Wrong shop checkpoint owner or trailing data");
            validate(entry);return entry;
        }catch(IllegalArgumentException ex){throw new IOException("Invalid shop checkpoint fields",ex);}
    }
    private static UUID uuid(DataInputStream in)throws IOException{return new UUID(in.readLong(),in.readLong());}
    private static void uuid(DataOutputStream out,UUID v)throws IOException{out.writeLong(v.getMostSignificantBits());out.writeLong(v.getLeastSignificantBits());}

    private void write(Entry e)throws IOException {
        validate(e); directory(true);
        var body=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(body)){
            out.writeInt(MAGIC);out.writeByte(VERSION);uuid(out,owner);uuid(out,e.id);out.writeBoolean(e.previous!=null);
            if(e.previous!=null)uuid(out,e.previous);
            out.writeUTF(e.phase.name());out.writeUTF(e.kind.name());out.writeUTF(e.cents.toString());out.writeUTF(e.item);out.writeInt(e.count);
            CRC32 crc=new CRC32();crc.update(body.toByteArray());out.writeInt((int)crc.getValue());
        }
        try(var f=FileChannel.open(temp(),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE,NOFOLLOW_LINKS)){
            var b=ByteBuffer.wrap(body.toByteArray());while(b.hasRemaining())f.write(b);f.force(true);
        }
        Files.move(temp(),file(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        // Windows does not expose a Java directory-fsync handle. Preserve fail-closed semantics for
        // JVM/process interruptions; arbitrary power-loss/cross-file rollback is not assumed atomic.
        if(!"\\".equals(File.separator)){
            try(var f=FileChannel.open(dir(),StandardOpenOption.READ)){ f.force(true); }
        }
    }
    static boolean ready(Entry e,UUID loaded){
        if(INVALID.equals(loaded))return false;
        return e==null?loaded==null:((e.phase==Phase.COMMITTED||e.phase==Phase.ABORTED)&&Objects.equals(e.settled(),loaded));
    }
    boolean begin(UUID loaded,UUID id,Kind kind,BigInteger cents,String item,int count)throws IOException{
        Entry old=read();
        if(!ready(old,loaded)||id==null||(old!=null&&old.id.equals(id)))return false;
        write(new Entry(owner,id,loaded,Phase.INTENT,kind,cents,item,count));return true;
    }
    boolean canSeal(UUID loaded,UUID id)throws IOException{
        Entry e=read();return e!=null&&e.phase==Phase.INTENT&&e.id.equals(id)&&Objects.equals(e.previous,loaded);
    }
    boolean markSealed(UUID applied)throws IOException{
        Entry e=read();if(e==null||e.phase!=Phase.INTENT||!e.id.equals(applied))return false;
        write(e.phase(Phase.SEALED));return true;
    }
    boolean matches(UUID loaded,UUID id,Phase phase)throws IOException{
        Entry e=read();return e!=null&&e.phase==phase&&e.id.equals(id)&&e.id.equals(loaded);
    }
    boolean finish(UUID loaded,UUID id)throws IOException{
        Entry e=read();if(e==null||e.phase!=Phase.SEALED||!e.id.equals(id)||!e.id.equals(loaded))return false;
        write(e.phase(Phase.COMMITTED));return true;
    }
    boolean abortUntouched(UUID loaded,UUID id)throws IOException{
        Entry e=read();if(e==null||e.phase!=Phase.INTENT||!e.id.equals(id)||!Objects.equals(e.previous,loaded))return false;
        write(e.phase(Phase.ABORTED));return true;
    }
}
