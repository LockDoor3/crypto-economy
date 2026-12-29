package com.sss.cryptoeconomy.teams;

import com.sss.cryptoeconomy.WorldDataPaths;
import com.sss.cryptoeconomy.CryptoEconomy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.world.level.storage.LevelResource;
import com.sss.cryptoeconomy.PortNbt;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

/** One atomic mod-owned world file; mutable registry confined to the server thread.
 * Publish immutable views only after a durable state replacement. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class TeamData {
    public record TeamView(UUID id,UUID owner,boolean sharedResearch,boolean sharedBalance,List<UUID> members) {
        public TeamView{members=List.copyOf(members);}
    }
    public record PlayerRow(UUID id,String name,boolean online,boolean eligible){}
    public record InviteView(UUID id,UUID teamId,UUID inviter,UUID target,String inviterName,String targetName,boolean sharedResearch,boolean sharedBalance,long expiresAt){}
    public enum Command{INVITE,ACCEPT,DECLINE,CANCEL,LEAVE,KICK,SHARE_RESEARCH,SHARE_BALANCE,DISBAND}
    private record Published(long revision,boolean multiplayer,boolean available,Map<UUID,TeamView> teams){}
    private static final Map<MinecraftServer,Published> PUBLISHED=Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<MinecraftServer,TeamData> DATA=new WeakHashMap<>();
    private static final long MAX_DATA_BYTES=64L*1024*1024;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static volatile Consumer<MinecraftServer> researchHook=server->{};
    private static volatile Consumer<MinecraftServer> balanceHook=server->{};
    // Refuse to destroy money or obligations even if the wallet integration fails to initialize.
    private static volatile BiPredicate<MinecraftServer,UUID> disbandGuard=(server,team)->false;
    private static final int SCHEMA=1;
    private final TeamRegistry registry;
    private final Path file;
    private boolean disabled;
    private TeamData(Path file){this.file=file;registry=new TeamRegistry();}
    private TeamData(Path file,CompoundTag nbt){
        this.file=file;
        if(nbt.getIntOr("Schema",0)!=SCHEMA||!PortNbt.contains(nbt,"Revision",Tag.TAG_LONG)||!PortNbt.contains(nbt,"Teams",Tag.TAG_LIST)||!PortNbt.contains(nbt,"Invites",Tag.TAG_LIST))throw new IllegalArgumentException("Invalid team data schema");
        var groups=new ArrayList<TeamRegistry.Group>();
        var invites=new ArrayList<TeamRegistry.Invite>();
        var groupTags=PortNbt.list(nbt,"Teams",Tag.TAG_COMPOUND);
        var inviteTags=PortNbt.list(nbt,"Invites",Tag.TAG_COMPOUND);
        if(groupTags.size()!=nbt.getListOrEmpty("Teams").size()||inviteTags.size()!=nbt.getListOrEmpty("Invites").size())throw new IllegalArgumentException("Malformed team list");
        for(Tag item:groupTags){
            var t=(CompoundTag)item;
            if(!PortNbt.contains(t,"Members",Tag.TAG_LIST)||!booleanField(t,"Research")||!booleanField(t,"Balance"))throw new IllegalArgumentException("Invalid team fields");
            var members=new LinkedHashMap<UUID,String>();
            var memberTags=PortNbt.list(t,"Members",Tag.TAG_COMPOUND);
            if(memberTags.size()!=t.getListOrEmpty("Members").size())throw new IllegalArgumentException("Malformed member list");
            for(Tag member:memberTags){
                var m=(CompoundTag)member;
                if(members.putIfAbsent(PortNbt.uuid(m,"Id"),m.getStringOr("Name",""))!=null)throw new IllegalArgumentException("Duplicate member");
            }
            groups.add(new TeamRegistry.Group(PortNbt.uuid(t,"Id"),PortNbt.uuid(t,"Owner"),t.getBooleanOr("Research",true),t.getBooleanOr("Balance",false),members));
        }
        for(Tag item:inviteTags){
            var t=(CompoundTag)item;
            invites.add(new TeamRegistry.Invite(PortNbt.uuid(t,"Id"),PortNbt.uuid(t,"Team"),PortNbt.uuid(t,"Inviter"),PortNbt.uuid(t,"Target"),t.getStringOr("InviterName",""),t.getStringOr("TargetName",""),t.getLongOr("Created",-1),t.getLongOr("Expires",-1)));
        }
        registry=new TeamRegistry(nbt.getLongOr("Revision",-1),groups,invites);
    }
    private static boolean booleanField(CompoundTag t,String key){
        return PortNbt.contains(t,key,Tag.TAG_BYTE)&&(t.getByteOr(key,(byte)-1)==0||t.getByteOr(key,(byte)-1)==1);
    }
    private CompoundTag save(){
        var nbt=new CompoundTag();nbt.putInt("Schema",SCHEMA);nbt.putLong("Revision",registry.revision());
        var groups=new ListTag();
        for(var g:registry.groups()){
            var t=new CompoundTag();PortNbt.putUuid(t,"Id",g.id());PortNbt.putUuid(t,"Owner",g.owner());t.putBoolean("Research",g.research());t.putBoolean("Balance",g.balance());
            var members=new ListTag();
            g.members().forEach((id,name)->{var m=new CompoundTag();PortNbt.putUuid(m,"Id",id);m.putString("Name",name);members.add(m);});
            t.put("Members",members);groups.add(t);
        }
        nbt.put("Teams",groups);
        var invites=new ListTag();
        for(var i:registry.invites()){
            var t=new CompoundTag();PortNbt.putUuid(t,"Id",i.id());PortNbt.putUuid(t,"Team",i.team());PortNbt.putUuid(t,"Inviter",i.inviter());PortNbt.putUuid(t,"Target",i.target());t.putString("InviterName",i.inviterName());t.putString("TargetName",i.targetName());t.putLong("Created",i.createdAt());t.putLong("Expires",i.expiresAt());invites.add(t);
        }
        nbt.put("Invites",invites);return nbt;
    }
    private static Path temp(Path file){return file.resolveSibling(file.getFileName()+".tmp");}
    private static boolean present(Path file)throws IOException{
        if(Files.exists(file,LinkOption.NOFOLLOW_LINKS))return true;
        if(Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return false;
        throw new IOException("Cannot determine team file status");
    }
    private static TeamData load(MinecraftServer server){
        Path directory=WorldDataPaths.directory(server.getWorldPath(LevelResource.ROOT));
        Path file=directory.resolve("teams.dat");
        try{
            if(!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS)||present(temp(file)))throw new IOException("Invalid or unfinished team data directory");
            if(!present(file))return new TeamData(file);
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>MAX_DATA_BYTES)throw new IOException("Invalid team file");
            try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
                return new TeamData(file,NbtIo.readCompressed(in,NbtAccounter.create(MAX_DATA_BYTES)));
            }
        }catch(IOException|RuntimeException ex){
            LOG.error("Crypto Economy team data unavailable; refusing team operations, original files retained",ex);
            var data=new TeamData(file);data.disabled=true;return data;
        }
    }
    private void persist()throws IOException{
        var dir=file.getParent();
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)||present(temp(file))||(present(file)&&!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)))throw new IOException("Invalid team data file state");
        var tmp=temp(file);
        try(var out=Files.newOutputStream(tmp,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){NbtIo.writeCompressed(save(),out);}
        if(Files.size(tmp)>MAX_DATA_BYTES)throw new IOException("Team data size limit");
        try(var channel=FileChannel.open(tmp,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){channel.force(true);}
        Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        if(File.separatorChar!=92)try(var channel=FileChannel.open(dir,StandardOpenOption.READ)){channel.force(true);}
    }
    public static TeamData get(MinecraftServer server){
        Objects.requireNonNull(server);
        if(!server.isSameThread())throw new IllegalStateException("TeamData is server-thread only");
        var data=DATA.computeIfAbsent(server,TeamData::load);
        var previous=PUBLISHED.get(server);
        boolean now=multiplayer(server);
        if(previous==null||previous.multiplayer()!=now){
            data.publish(server);
            if(previous!=null)data.refresh(server,true,true);
        }
        return data;
    }
    public static boolean multiplayer(MinecraftServer server){return server!=null&&TeamAccessPolicy.multiplayer(server.isSingleplayer(),server.isPublished());}
    public static boolean available(MinecraftServer server){return !get(server).disabled;}
    public static boolean effectiveAvailable(MinecraftServer server){var d=get(server);return TeamAccessPolicy.effectiveAvailable(multiplayer(server),!d.disabled);}
    public static boolean publishedAvailable(MinecraftServer server){var p=PUBLISHED.get(server);return p!=null&&p.available();}
    public static boolean publishedMultiplayer(MinecraftServer server){var p=PUBLISHED.get(server);return p!=null&&p.multiplayer();}
    public static boolean publishedEffectiveAvailable(MinecraftServer server){var p=PUBLISHED.get(server);return p!=null&&TeamAccessPolicy.effectiveAvailable(p.multiplayer(),p.available());}
    /** First tick initializes after world startup; LAN transitions are cheap in-memory checks.
     * Stored membership is retained even while its shared privileges are inactive. */
    @SubscribeEvent public static void detectMode(ServerTickEvent.Post event){
        var server=event.getServer();var p=PUBLISHED.get(server);
        if(p==null||p.multiplayer()!=multiplayer(server))get(server);
    }
    private void publish(MinecraftServer server){
        var index=new HashMap<UUID,TeamView>();
        if(!disabled&&multiplayer(server))for(var g:registry.groups()){
            var view=view(g);
            for(UUID member:view.members())index.put(member,view);
        }
        PUBLISHED.put(server,new Published(registry.revision(),multiplayer(server),!disabled,Map.copyOf(index)));
    }
    private boolean changed(MinecraftServer server,boolean research){return changed(server,research,false);}
    private boolean changed(MinecraftServer server,boolean research,boolean balance){
        if(disabled)return false;
        if(registry.revision()==Long.MAX_VALUE){disabled=true;publish(server);refresh(server,true,true);return false;}
        try{persist();}
        catch(IOException|RuntimeException ex){
            disabled=true;publish(server);refresh(server,true,true);
            LOG.error("Crypto Economy team mutation failed to persist; refusing further team operations",ex);
            return false;
        }
        publish(server);
        refresh(server,research,balance);return true;
    }
    private void refresh(MinecraftServer server,boolean research,boolean balance){
        if(research)try{researchHook.accept(server);}catch(RuntimeException ex){LOG.error("Team research refresh failed",ex);}
        if(balance)try{balanceHook.accept(server);}catch(RuntimeException ex){LOG.error("Team balance refresh failed",ex);}

    }
    private static TeamView view(TeamRegistry.Group group){
        return group==null?null:new TeamView(group.id(),group.owner(),group.research(),group.balance(),List.copyOf(group.members().keySet()));
    }
    public static TeamView team(MinecraftServer server,UUID player){var d=get(server);return d.disabled?null:view(d.registry.team(player));}
    public static TeamView effectiveTeam(MinecraftServer server,UUID player){var d=get(server);return multiplayer(server)&&!d.disabled?view(d.registry.team(player)):null;}
    public static TeamView publishedEffectiveTeam(MinecraftServer server,UUID player){
        var p=PUBLISHED.get(server);return p==null||!p.multiplayer()||!p.available()?null:p.teams().get(player);
    }
    public static TeamView publishedTeam(MinecraftServer server,UUID player){return publishedEffectiveTeam(server,player);}
    public static List<UUID> researchMembers(MinecraftServer server,UUID player){
        var g=effectiveTeam(server,player);return g!=null&&g.sharedResearch()?g.members():List.of(player);
    }
    public static long researchRevision(MinecraftServer server){var d=get(server);return TeamAccessPolicy.researchRevision(d.registry.revision(),multiplayer(server)&&!d.disabled);}
    public static void setResearchChangedHook(Consumer<MinecraftServer> hook){researchHook=Objects.requireNonNull(hook);}
    public static void setBalanceChangedHook(Consumer<MinecraftServer> hook){balanceHook=Objects.requireNonNull(hook);}
    public static void setDisbandGuard(BiPredicate<MinecraftServer,UUID> guard){disbandGuard=Objects.requireNonNull(guard);}
    public static boolean eligiblePlayer(ServerPlayer p){return p!=null&&!p.isSpectator()&&!(p instanceof FakePlayer)&&TeamRegistry.validName(p.getGameProfile().name());}
    public static long revision(MinecraftServer server){
        var d=get(server);if(!d.disabled&&d.registry.expire(System.currentTimeMillis()))d.changed(server,false);return d.registry.revision();
    }
    public static String apply(MinecraftServer server,ServerPlayer actor,Command action,UUID subject,UUID invitation,long expectedRevision,boolean enabled){
        if(!multiplayer(server)||!eligiblePlayer(actor)||actor.level().getServer()!=server||server.getPlayerList().getPlayer(actor.getUUID())!=actor)return "denied";
        var d=get(server);
        if(d.disabled)return "busy";
        long now=System.currentTimeMillis();
        if(d.registry.expire(now)&&!d.changed(server,false))return "busy";
        if(expectedRevision!=d.registry.revision())return "stale";
        UUID player=actor.getUUID();
        var before=d.registry.team(player);
        long rev=d.registry.revision();
        String result=switch(action){
            case INVITE->{
                var target=server.getPlayerList().getPlayer(subject);
                if(!eligiblePlayer(target))yield "offline";
                yield d.registry.invite(player,actor.getGameProfile().name(),subject,target.getGameProfile().name(),now);
            }
            case ACCEPT->d.registry.accept(player,actor.getGameProfile().name(),invitation,now);
            case DECLINE->d.registry.decline(player,invitation,false);
            case CANCEL->d.registry.decline(player,invitation,true);
            case LEAVE->d.registry.leave(player);
            case KICK->d.registry.kick(player,subject);
            case SHARE_RESEARCH->d.registry.settings(player,true,enabled);
            case SHARE_BALANCE->d.registry.settings(player,false,enabled);
            case DISBAND->{
                boolean safe=before!=null&&before.owner().equals(player)&&before.members().size()==1&&disbandGuard.test(server,before.id());
                yield d.registry.disband(player,safe);
            }
        };
        if(rev!=d.registry.revision()){
            boolean research=switch(action){case ACCEPT,LEAVE,KICK,SHARE_RESEARCH,DISBAND->true;case INVITE->before==null;default->false;};
            boolean balance=switch(action){case ACCEPT,LEAVE,KICK,SHARE_BALANCE,DISBAND->true;case INVITE->before==null;default->false;};
            if(!d.changed(server,research,balance))return "busy";
        }
        return result;
    }
    public static List<PlayerRow> members(MinecraftServer server,UUID actor){
        if(!multiplayer(server))return List.of();var d=get(server);var g=d.registry.team(actor);if(d.disabled||g==null)return List.of();
        var rows=new ArrayList<PlayerRow>();
        g.members().forEach((id,savedName)->{
            var online=server.getPlayerList().getPlayer(id);
            rows.add(new PlayerRow(id,eligiblePlayer(online)?online.getGameProfile().name():savedName,eligiblePlayer(online),false));
        });
        return List.copyOf(rows);
    }
    public static List<PlayerRow> players(MinecraftServer server,UUID actor){
        if(!multiplayer(server))return List.of();var d=get(server);if(d.disabled)return List.of();var g=d.registry.team(actor);
        boolean canInvite=g==null||g.owner().equals(actor)&&g.members().size()<TeamRegistry.MAX_MEMBERS;
        return server.getPlayerList().getPlayers().stream().filter(TeamData::eligiblePlayer).filter(p->!p.getUUID().equals(actor))
            .map(p->new PlayerRow(p.getUUID(),p.getGameProfile().name(),true,canInvite&&d.registry.team(p.getUUID())==null))
            .sorted(Comparator.comparing(PlayerRow::name,String.CASE_INSENSITIVE_ORDER).thenComparing(PlayerRow::id)).limit(1024).toList();
    }
    public static List<InviteView> invites(MinecraftServer server,UUID actor,boolean incoming){
        if(!multiplayer(server))return List.of();var d=get(server);if(d.disabled)return List.of();if(d.registry.expire(System.currentTimeMillis())&&!d.changed(server,false))return List.of();
        return d.registry.invites().stream().filter(i->(incoming?i.target():i.inviter()).equals(actor)).map(i->{
            var g=d.registry.group(i.team());
            return new InviteView(i.id(),i.team(),i.inviter(),i.target(),i.inviterName(),i.targetName(),g.research(),g.balance(),i.expiresAt());
        }).toList();
    }
}
