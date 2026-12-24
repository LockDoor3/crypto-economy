package com.sss.cryptoeconomy;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Separate bounded, durable evidence for the actual carried stack. Evidence is not a second item. */
final class CursorEscrowJournal {
    private static final int VERSION=1,MAX_BYTES=256*1024,MAX_ARCHIVE=64;
    enum Phase { HELD_INTENT, HELD_NATIVE, RELEASE_INTENT, RELEASE_OBSERVED, RESERVE_INTENT, RESERVED,
        DELIVERY_INTENT, DISPUTED, RELEASED }
    record Entry(UUID owner,UUID token,Phase phase,CompoundTag stack,int destination){
        Entry { stack=stack.copy(); }
        @Override public CompoundTag stack(){return stack.copy();}
        Entry next(Phase next,int slot){return new Entry(owner,token,next,stack,slot);}
    }
    private final Path parent;
    private final UUID owner;
    CursorEscrowJournal(Path parent,UUID owner){this.parent=parent;this.owner=Objects.requireNonNull(owner);}
    private Path dir(){return parent.resolve("shop-cursor-escrow");}
    private Path playerDir(){return dir().resolve(owner.toString());}
    private Path file(){return playerDir().resolve("active.nbt");}
    private Path temp(){return playerDir().resolve("active.new");}
    private Path archiveFile(UUID token){return playerDir().resolve("observed-"+token+".nbt");}
    private Path archiveTemp(UUID token){return playerDir().resolve("observed-"+token+".new");}
    private static boolean present(Path p)throws IOException{
        if(Files.exists(p,NOFOLLOW_LINKS))return true;
        if(Files.notExists(p,NOFOLLOW_LINKS))return false;
        throw new IOException("Cannot inspect cursor checkpoint");
    }
    private void directory(boolean create)throws IOException{
        if(!Files.isDirectory(parent,NOFOLLOW_LINKS))throw new IOException("Invalid economy data directory");
        if(!present(dir())&&create)Files.createDirectory(dir());
        if(present(dir())&&!Files.isDirectory(dir(),NOFOLLOW_LINKS))throw new IOException("Invalid cursor escrow directory");
        if(!present(playerDir())&&create)Files.createDirectory(playerDir());
        if(present(playerDir())&&!Files.isDirectory(playerDir(),NOFOLLOW_LINKS))throw new IOException("Invalid cursor owner directory");
    }
    static boolean allowed(Phase from,Phase to){
        if(to==Phase.DISPUTED)return from!=Phase.RELEASED&&from!=Phase.DISPUTED;
        return switch(from){
            case HELD_INTENT -> to==Phase.HELD_NATIVE||to==Phase.RELEASE_INTENT||to==Phase.RELEASED;
            case HELD_NATIVE -> to==Phase.RELEASE_INTENT||to==Phase.RESERVE_INTENT;
            case RELEASE_INTENT -> to==Phase.RELEASE_OBSERVED||to==Phase.RELEASED||to==Phase.HELD_NATIVE||to==Phase.HELD_INTENT;
            case RESERVE_INTENT -> to==Phase.RESERVED;
            case RESERVED -> to==Phase.DELIVERY_INTENT;
            case DELIVERY_INTENT -> to==Phase.RELEASED;
            default -> false;
        };
    }
    private static void validate(Entry e)throws IOException{
        if(e.owner()==null||e.token()==null||e.token().equals(ShopRecoveryJournal.INVALID)||e.phase()==null
                ||e.stack().isEmpty()||e.destination()<-1||e.destination()>=36
                ||(e.phase()==Phase.DELIVERY_INTENT&&e.destination()<0)
                ||e.phase()!=Phase.DELIVERY_INTENT&&e.phase()!=Phase.DISPUTED&&e.phase()!=Phase.RELEASED&&e.destination()!=-1)
            throw new IOException("Invalid cursor escrow evidence");
    }
    private static CompoundTag encode(Entry e){
        CompoundTag tag=new CompoundTag();tag.putInt("Version",VERSION);com.sss.cryptoeconomy.PortNbt.putUuid(tag,"Owner",e.owner);
        com.sss.cryptoeconomy.PortNbt.putUuid(tag,"Token",e.token);tag.putString("Phase",e.phase.name());tag.put("Stack",e.stack.copy());
        tag.putInt("Destination",e.destination);return tag;
    }
    private Entry decode(CompoundTag tag)throws IOException{
        if(tag==null||tag.getIntOr("Version", 0)!=VERSION||!com.sss.cryptoeconomy.PortNbt.hasUuid(tag,"Owner")||!com.sss.cryptoeconomy.PortNbt.hasUuid(tag,"Token")
                ||!com.sss.cryptoeconomy.PortNbt.uuid(tag,"Owner").equals(owner)||!com.sss.cryptoeconomy.PortNbt.contains(tag,"Phase",Tag.TAG_STRING)
                ||!com.sss.cryptoeconomy.PortNbt.contains(tag,"Stack",Tag.TAG_COMPOUND)||!com.sss.cryptoeconomy.PortNbt.contains(tag,"Destination",Tag.TAG_INT))
            throw new IOException("Invalid cursor escrow owner or format");
        try{
            var e=new Entry(owner,com.sss.cryptoeconomy.PortNbt.uuid(tag,"Token"),Phase.valueOf(tag.getStringOr("Phase", "")),tag.getCompoundOrEmpty("Stack"),tag.getIntOr("Destination", 0));
            validate(e);return e;
        }catch(IllegalArgumentException ex){throw new IOException("Invalid cursor escrow phase",ex);}
    }
    Entry read()throws IOException {
        directory(false);if(!present(playerDir()))return null;
        if(present(temp()))throw new IOException("Unfinished cursor evidence write; retain both copies");
        return present(file())?readEntry(file()):null;
    }
    private Entry readEntry(Path path)throws IOException{
        if(!Files.isRegularFile(path,NOFOLLOW_LINKS)||Files.size(path)>MAX_BYTES)throw new IOException("Invalid cursor evidence file");
        try(var raw=Files.newInputStream(path,StandardOpenOption.READ,NOFOLLOW_LINKS);
            var zipped=new java.util.zip.GZIPInputStream(raw);var input=new DataInputStream(new BufferedInputStream(zipped))){
            CompoundTag tag=NbtIo.read(input,net.minecraft.nbt.NbtAccounter.create(MAX_BYTES));
            // Consume EOF so the compressed stream verifies its checksum and rejects a truncated trailer.
            if(input.read()!=-1)throw new IOException("Trailing cursor evidence bytes");
            return decode(tag);
        }
    }
    private static final class Limited extends OutputStream{
        private final ByteArrayOutputStream data=new ByteArrayOutputStream();
        @Override public void write(int v)throws IOException{
            if(data.size()>=MAX_BYTES)throw new IOException("Cursor evidence too large");data.write(v);
        }
        @Override public void write(byte[] b,int off,int len)throws IOException{
            if(len<0||len>MAX_BYTES-data.size())throw new IOException("Cursor evidence too large");data.write(b,off,len);
        }
        byte[] bytes(){return data.toByteArray();}
    }
    private void writeFile(Path dest,Path tmp,Entry e,boolean replace)throws IOException {
        validate(e);directory(true);var tag=encode(e);
        // Bound both the inflated record and disk bytes; no uncontrolled NBT copy into a save.
        var raw=new Limited();try(var out=new DataOutputStream(raw)){NbtIo.write(tag,out);}
        var zipped=new Limited();NbtIo.writeCompressed(tag,zipped);
        if(present(dest)&&!Files.isRegularFile(dest,NOFOLLOW_LINKS))throw new IOException("Invalid cursor file");
        try(var channel=FileChannel.open(tmp,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE,NOFOLLOW_LINKS)){
            var b=ByteBuffer.wrap(zipped.bytes());while(b.hasRemaining())channel.write(b);channel.force(true);
        }
        if(replace)Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        else Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE);
        forceDirectory();
    }
    private void forceDirectory()throws IOException{
        if(File.separatorChar!=92)try(var channel=FileChannel.open(playerDir(),StandardOpenOption.READ)){channel.force(true);}
    }
    Entry readArchive(UUID token)throws IOException{
        if(token==null||token.equals(ShopRecoveryJournal.INVALID))return null;
        directory(false);
        Path old=archiveFile(token);
        if(present(archiveTemp(token)))throw new IOException("Unfinished cursor archive write; retain both copies");
        if(!present(old))return null;
        Entry archived=readEntry(old);
        if(!token.equals(archived.token())||archived.phase()!=Phase.RELEASE_OBSERVED)
            throw new IOException("Conflicting cursor archive identity or phase");
        return archived;
    }
    java.util.List<UUID> archiveTokens()throws IOException{
        directory(false);if(!present(playerDir()))return java.util.List.of();
        try(var paths=Files.list(playerDir())){
            var rows=paths.filter(path->path.getFileName().toString().startsWith("observed-")).limit(MAX_ARCHIVE+1L).toList();
            if(rows.size()>MAX_ARCHIVE)throw new IOException("Cursor archive limit exceeded");
            var ids=new java.util.ArrayList<UUID>();
            for(Path path:rows){
                String name=path.getFileName().toString();
                if(!name.endsWith(".nbt"))throw new IOException("Unfinished cursor archive write");
                UUID token;
                try{token=UUID.fromString(name.substring("observed-".length(),name.length()-4));}
                catch(IllegalArgumentException ex){throw new IOException("Invalid cursor archive filename",ex);}
                if(!archiveFile(token).equals(path)||readArchive(token)==null)throw new IOException("Invalid cursor archive identity");
                ids.add(token);
            }
            ids.sort(UUID::compareTo);return java.util.List.copyOf(ids);
        }
    }
    private void archive(Entry e)throws IOException{
        Entry old=readArchive(e.token());
        if(old!=null){
            if(!e.equals(old))throw new IOException("Conflicting cursor archive");
            return;
        }
        if(archiveCount()>=MAX_ARCHIVE)throw new IOException("Cursor archive requires reconciliation");
        writeFile(archiveFile(e.token()),archiveTemp(e.token()),e,false);
    }
    // A crash between archive copy and replacing active may leave both exact copies.
    // Before allowing any dispute/issuance, active must be the sole redeemable evidence.
    private void removeDuplicateArchive(Entry active,boolean terminal)throws IOException{
        Entry duplicate=readArchive(active.token());
        if(duplicate==null)return;
        if(!(terminal?active.stack.equals(duplicate.stack):active.equals(duplicate)))
            throw new IOException("Conflicting duplicate cursor archive");
        Files.delete(archiveFile(active.token()));forceDirectory();
    }
    // Operator-confirmed reconciliation only. Atomic same-directory rename consumes an archived
    // observed receipt before it can become spendable through the one-time disputed delivery.
    // A crash before the subsequent transition leaves just the nonspendable observed receipt.
    Entry promoteObserved(UUID token)throws IOException{
        if(token==null||token.equals(ShopRecoveryJournal.INVALID))return null;
        Entry active=read();
        if(active!=null&&token.equals(active.token()))
            return active.phase()==Phase.RELEASE_OBSERVED?transition(active,Phase.DISPUTED,-1):null;
        if(active!=null&&active.phase()!=Phase.RELEASED)return null;
        Entry archived=readArchive(token);
        if(archived==null)return null;
        if(active!=null)removeDuplicateArchive(active,true);
        Files.move(archiveFile(token),file(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        forceDirectory();
        if(!archived.equals(read())||present(archiveFile(token)))throw new IOException("Cursor archive promotion unconfirmed");
        return transition(archived,Phase.DISPUTED,-1);
    }
    long archiveCount()throws IOException{
        directory(false);if(!present(playerDir()))return 0;
        try(var paths=Files.list(playerDir())){
            return paths.filter(path->path.getFileName().toString().startsWith("observed-")).limit(MAX_ARCHIVE+1L).count();
        }
    }
    Entry begin(UUID token,CompoundTag stack)throws IOException{
        Entry old=read();
        if(old!=null){
            if(old.phase()==Phase.RELEASE_OBSERVED)archive(old);
            else if(old.phase()!=Phase.RELEASED)return null;
            else removeDuplicateArchive(old,true);
        }
        Entry e=new Entry(owner,token,Phase.HELD_INTENT,stack,-1);writeFile(file(),temp(),e,true);return e;
    }
    Entry transition(Entry expected,Phase next,int slot)throws IOException{
        Entry live=read();
        if(expected==null||!expected.equals(live)||!allowed(live.phase(),next))return null;
        if(live.phase()==Phase.RELEASE_OBSERVED&&next==Phase.DISPUTED)removeDuplicateArchive(live,false);
        Entry e=live.next(next,slot);writeFile(file(),temp(),e,true);return e;
    }
    /** Operator-only callers first verify the owner/token and explicitly confirm reconciliation. */
    Entry acknowledgePresent(UUID token)throws IOException{
        Entry old=read();
        if(old==null||old.phase()!=Phase.DISPUTED||!old.token().equals(token))return null;
        Entry done=old.next(Phase.RELEASED,old.destination());writeFile(file(),temp(),done,true);return done;
    }
    Entry beginDisputedDelivery(UUID token,int destination)throws IOException{
        Entry old=read();
        // A prior attempted delivery cannot be retried from disputed evidence even by this command.
        if(old==null||old.phase()!=Phase.DISPUTED||old.destination()!=-1||!old.token().equals(token)
                ||destination<0||destination>=36)return null;
        Entry delivery=old.next(Phase.DELIVERY_INTENT,destination);writeFile(file(),temp(),delivery,true);return delivery;
    }
    static CompoundTag marker(Entry e,Phase phase){
        CompoundTag tag=new CompoundTag();com.sss.cryptoeconomy.PortNbt.putUuid(tag,"Token",e.token);tag.putString("Phase",phase.name());
        tag.put("Stack",e.stack.copy());tag.putInt("Destination",e.destination);return tag;
    }
    static boolean nativeMatches(Entry e,Phase phase,CompoundTag marker){
        return e!=null&&marker!=null&&marker(e,phase).equals(marker);
    }
    static boolean deliverable(Entry e,CompoundTag marker){
        // No automatic issuance for HELD, PREPARED, external release, uncertain delivery, or disputed evidence.
        return e!=null&&e.phase()==Phase.RESERVED&&nativeMatches(e,Phase.RESERVED,marker);
    }
}
