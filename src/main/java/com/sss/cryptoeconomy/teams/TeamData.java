package com.sss.cryptoeconomy.teams;

import com.sss.cryptoeconomy.WorldDataPaths;
import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoexchange.economy.TeamWallet;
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
    public record SettingCooldowns(long researchMs,long balanceMs){}
    public enum InviteStatus{AVAILABLE,IN_TEAM,FOUNDER_ONLY,TEAM_FULL,UNAVAILABLE}
    public record PlayerRow(UUID id,String name,boolean online,boolean eligible,InviteStatus inviteStatus){}
    public record InviteView(UUID id,UUID teamId,UUID inviter,UUID target,String inviterName,String targetName,boolean sharedResearch,boolean sharedBalance,long expiresAt){}
    public enum Command{INVITE,ACCEPT,DECLINE,CANCEL,LEAVE,KICK,SHARE_RESEARCH,SHARE_BALANCE,DISBAND,ANONYMOUS_BALANCE,CREATE_INVITE}
    private record Published(long revision,boolean multiplayer,boolean available,boolean merging,Map<UUID,TeamView> teams,Set<UUID> publicBalances){}
    private record MergeIntent(UUID id,UUID team,List<UUID> members){
        MergeIntent{
            members=List.copyOf(members);
            if(id==null||id.version()!=4||team==null||team.version()!=8||members.isEmpty()||members.size()>TeamRegistry.MAX_MEMBERS
                    ||new HashSet<>(members).size()!=members.size()||members.contains(TeamRegistry.NONE))throw new IllegalArgumentException("Invalid merge intent");
        }
    }
    private record DisbandIntent(UUID id,UUID team,UUID founder){}
    private static final Map<MinecraftServer,Published> PUBLISHED=Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<MinecraftServer,TeamData> DATA=new WeakHashMap<>();
    private static final long MAX_DATA_BYTES=64L*1024*1024;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static volatile Consumer<MinecraftServer> researchHook=server->{};
    private static volatile Consumer<MinecraftServer> balanceHook=server->{};
    // Refuse to destroy money or obligations even if the wallet integration fails to initialize.
    private static volatile BiPredicate<MinecraftServer,UUID> disbandGuard=(server,team)->false;
    private static final int SCHEMA=2;
    private TeamRegistry registry;
    private final Path file;
    private boolean disabled,mergeUncertain;
    private MergeIntent pending;
    private DisbandIntent pendingDisband;
    private int lastMergeAttempt=Integer.MIN_VALUE;
    private TeamWallet.Result lastMergeResult;
    private TeamData(Path file){this.file=file;registry=new TeamRegistry();}
    private TeamData(Path file,CompoundTag nbt){
        this.file=file;
        int schema=com.sss.cryptoeconomy.PortNbt.getIntOr(nbt,"Schema",0);
        if((schema!=SCHEMA&&schema!=1&&schema!=3)||(schema==1&&nbt.contains("Merge"))||!PortNbt.contains(nbt,"Revision",Tag.TAG_LONG)||!PortNbt.contains(nbt,"Teams",Tag.TAG_LIST)||!PortNbt.contains(nbt,"Invites",Tag.TAG_LIST))throw new IllegalArgumentException("Invalid team data schema");
        var groups=new ArrayList<TeamRegistry.Group>();
        var invites=new ArrayList<TeamRegistry.Invite>();
        var groupTags=PortNbt.list(nbt,"Teams",Tag.TAG_COMPOUND);
        var inviteTags=PortNbt.list(nbt,"Invites",Tag.TAG_COMPOUND);
        if(groupTags.size()!=com.sss.cryptoeconomy.PortNbt.anyList(nbt,"Teams").size()||inviteTags.size()!=com.sss.cryptoeconomy.PortNbt.anyList(nbt,"Invites").size())throw new IllegalArgumentException("Malformed team list");
        for(Tag item:groupTags){
            var t=(CompoundTag)item;
            if(!PortNbt.contains(t,"Members",Tag.TAG_LIST)||!booleanField(t,"Research")||!booleanField(t,"Balance"))throw new IllegalArgumentException("Invalid team fields");
            var members=new LinkedHashMap<UUID,String>();
            var memberTags=PortNbt.list(t,"Members",Tag.TAG_COMPOUND);
            if(memberTags.size()!=com.sss.cryptoeconomy.PortNbt.anyList(t,"Members").size())throw new IllegalArgumentException("Malformed member list");
            for(Tag member:memberTags){
                var m=(CompoundTag)member;
                if(members.putIfAbsent(PortNbt.uuid(m,"Id"),com.sss.cryptoeconomy.PortNbt.getStringOr(m,"Name",""))!=null)throw new IllegalArgumentException("Duplicate member");
            }
            groups.add(new TeamRegistry.Group(PortNbt.uuid(t,"Id"),PortNbt.uuid(t,"Owner"),com.sss.cryptoeconomy.PortNbt.getBooleanOr(t,"Research",true),com.sss.cryptoeconomy.PortNbt.getBooleanOr(t,"Balance",false),members,
                settingTimestamp(t,"ResearchChanged"),settingTimestamp(t,"BalanceChanged")));
        }
        for(Tag item:inviteTags){
            var t=(CompoundTag)item;
            invites.add(new TeamRegistry.Invite(PortNbt.uuid(t,"Id"),PortNbt.uuid(t,"Team"),PortNbt.uuid(t,"Inviter"),PortNbt.uuid(t,"Target"),com.sss.cryptoeconomy.PortNbt.getStringOr(t,"InviterName",""),com.sss.cryptoeconomy.PortNbt.getStringOr(t,"TargetName",""),com.sss.cryptoeconomy.PortNbt.getLongOr(t,"Created",-1),com.sss.cryptoeconomy.PortNbt.getLongOr(t,"Expires",-1)));
        }
        var publicBalances=new ArrayList<UUID>();
        if(nbt.contains("PublicBalances")){
            if(!PortNbt.contains(nbt,"PublicBalances",Tag.TAG_LIST))throw new IllegalArgumentException("Malformed public balance list");
            var list=PortNbt.list(nbt,"PublicBalances",Tag.TAG_COMPOUND);
            if(list.size()!=com.sss.cryptoeconomy.PortNbt.anyList(nbt,"PublicBalances").size()||list.size()>TeamRegistry.MAX_PUBLIC_BALANCES)throw new IllegalArgumentException("Invalid public balance list");
            for(Tag item:list)publicBalances.add(PortNbt.uuid((CompoundTag)item,"Id"));
        }
        registry=new TeamRegistry(com.sss.cryptoeconomy.PortNbt.getLongOr(nbt,"Revision",-1),groups,invites,publicBalances);
        if(nbt.contains("Merge")){
            if(!PortNbt.contains(nbt,"Merge",Tag.TAG_COMPOUND))throw new IllegalArgumentException("Malformed merge intent");
            var merge=nbt.getCompound("Merge");
            if(!PortNbt.contains(merge,"Members",Tag.TAG_LIST))throw new IllegalArgumentException("Malformed merge members");
            var list=PortNbt.list(merge,"Members",Tag.TAG_COMPOUND);
            if(list.size()!=com.sss.cryptoeconomy.PortNbt.anyList(merge,"Members").size())throw new IllegalArgumentException("Malformed merge member list");
            var members=new ArrayList<UUID>();
            for(Tag item:list)members.add(PortNbt.uuid((CompoundTag)item,"Id"));
            pending=new MergeIntent(PortNbt.uuid(merge,"Id"),PortNbt.uuid(merge,"Team"),members);
            var proposed=registry.group(pending.team());
            if(proposed==null||!proposed.balance()||!proposed.members().keySet().containsAll(pending.members()))throw new IllegalArgumentException("Merge intent does not match proposed team");
        }
        if(nbt.contains("Disband")||schema==3){
            if(schema!=3||pending!=null||!PortNbt.contains(nbt,"Disband",Tag.TAG_COMPOUND))throw new IllegalArgumentException("Malformed disband intent");
            var marker=nbt.getCompound("Disband");
            var id=PortNbt.uuid(marker,"Id");var team=PortNbt.uuid(marker,"Team");var founder=PortNbt.uuid(marker,"Founder");
            var group=registry.group(team);
            if(id==null||id.version()!=4||team==null||team.version()!=8||founder==null||group==null||!group.owner().equals(founder)||group.members().size()!=1||registry.revision()>=Long.MAX_VALUE-1)throw new IllegalArgumentException("Invalid disband intent");
            pendingDisband=new DisbandIntent(id,team,founder);
        }
    }
    private static long settingTimestamp(CompoundTag tag,String key){
        if(!tag.contains(key))return TeamRegistry.NEVER_CHANGED; // Earlier schema2 worlds remain intact.
        if(!PortNbt.contains(tag,key,Tag.TAG_LONG))throw new IllegalArgumentException("Invalid setting cooldown timestamp");
        long value=com.sss.cryptoeconomy.PortNbt.getLongOr(tag,key,TeamRegistry.NEVER_CHANGED);
        if(value<TeamRegistry.NEVER_CHANGED)throw new IllegalArgumentException("Invalid setting cooldown timestamp");
        return value;
    }
    private static boolean booleanField(CompoundTag t,String key){
        return PortNbt.contains(t,key,Tag.TAG_BYTE)&&(com.sss.cryptoeconomy.PortNbt.getByteOr(t,key,(byte)-1)==0||com.sss.cryptoeconomy.PortNbt.getByteOr(t,key,(byte)-1)==1);
    }
    private CompoundTag save(){
        var nbt=new CompoundTag();nbt.putInt("Schema",pendingDisband!=null?3:SCHEMA);nbt.putLong("Revision",registry.revision());
        var groups=new ListTag();
        for(var g:registry.groups()){
            var t=new CompoundTag();PortNbt.putUuid(t,"Id",g.id());PortNbt.putUuid(t,"Owner",g.owner());t.putBoolean("Research",g.research());t.putBoolean("Balance",g.balance());
            t.putLong("ResearchChanged",g.researchChangedAt());t.putLong("BalanceChanged",g.balanceChangedAt());
            var members=new ListTag();
            g.members().forEach((id,name)->{var m=new CompoundTag();PortNbt.putUuid(m,"Id",id);m.putString("Name",name);members.add(m);});
            t.put("Members",members);groups.add(t);
        }
        nbt.put("Teams",groups);
        var invites=new ListTag();
        for(var i:registry.invites()){
            var t=new CompoundTag();PortNbt.putUuid(t,"Id",i.id());PortNbt.putUuid(t,"Team",i.team());PortNbt.putUuid(t,"Inviter",i.inviter());PortNbt.putUuid(t,"Target",i.target());t.putString("InviterName",i.inviterName());t.putString("TargetName",i.targetName());t.putLong("Created",i.createdAt());t.putLong("Expires",i.expiresAt());invites.add(t);
        }
        nbt.put("Invites",invites);
        var publicBalances=new ListTag();
        for(UUID id:registry.publicBalances().stream().sorted().toList()){
            var player=new CompoundTag();PortNbt.putUuid(player,"Id",id);publicBalances.add(player);
        }
        nbt.put("PublicBalances",publicBalances);
        if(pending!=null){
            var merge=new CompoundTag();PortNbt.putUuid(merge,"Id",pending.id());PortNbt.putUuid(merge,"Team",pending.team());
            var members=new ListTag();
            for(var id:pending.members()){var member=new CompoundTag();PortNbt.putUuid(member,"Id",id);members.add(member);}
            merge.put("Members",members);nbt.put("Merge",merge);
        }
        if(pendingDisband!=null){var marker=new CompoundTag();PortNbt.putUuid(marker,"Id",pendingDisband.id());PortNbt.putUuid(marker,"Team",pendingDisband.team());PortNbt.putUuid(marker,"Founder",pendingDisband.founder());nbt.put("Disband",marker);}
        return nbt;
    }
    private static Path temp(Path file){return file.resolveSibling(file.getFileName()+".tmp");}
    private static boolean present(Path file)throws IOException{
        if(Files.exists(file,LinkOption.NOFOLLOW_LINKS))return true;
        if(Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return false;
        throw new IOException("Cannot determine team file status");
    }
    private static TeamData load(MinecraftServer server){
        return loadFile(WorldDataPaths.directory(server.getWorldPath(LevelResource.ROOT)).resolve("teams.dat"));
    }
    private static TeamData loadFile(Path file){
        try{
            if(!Files.isDirectory(file.getParent(),LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid team data directory");
            if(present(temp(file)))throw new IOException("Unfinished team data write");
            // Only a positively verified absence in a valid directory is a fresh world.
            // Unknown file status is not evidence that a merge/disband intent is absent.
            if(!present(file))return new TeamData(file);
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>MAX_DATA_BYTES)throw new IOException("Invalid team file");
            try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
                var nbt=NbtIo.readCompressed(in,NbtAccounter.create(MAX_DATA_BYTES));
                return new TeamData(file,nbt);
            }
        }catch(IOException|RuntimeException ex){
            LOG.error("Crypto Economy team data unavailable; refusing team operations, original files retained",ex);
            var data=new TeamData(file);data.disabled=true;data.mergeUncertain=true;return data;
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
    private boolean usable(){return !disabled&&pending==null&&pendingDisband==null&&!mergeUncertain;}
    private boolean merging(){return pending!=null||pendingDisband!=null||mergeUncertain;}
    public static boolean available(MinecraftServer server){return get(server).usable();}
    public static boolean mergePending(MinecraftServer server){return get(server).merging();}
    public static boolean effectiveAvailable(MinecraftServer server){var d=get(server);return TeamAccessPolicy.effectiveAvailable(multiplayer(server),!d.disabled,d.merging());}
    public static boolean publishedAvailable(MinecraftServer server){var p=PUBLISHED.get(server);return p!=null&&p.available();}
    public static boolean publishedMultiplayer(MinecraftServer server){var p=PUBLISHED.get(server);return p!=null&&p.multiplayer();}
    public static boolean publishedMergePending(MinecraftServer server){var p=PUBLISHED.get(server);return p!=null&&p.merging();}
    public static boolean publishedEffectiveAvailable(MinecraftServer server){var p=PUBLISHED.get(server);return p!=null&&TeamAccessPolicy.effectiveAvailable(p.multiplayer(),p.available(),p.merging());}
    /** First tick initializes after world startup; LAN transitions are cheap in-memory checks.
     * Stored membership is retained even while its shared privileges are inactive. */
    @SubscribeEvent public static void detectMode(ServerTickEvent.Post event){
        var server=event.getServer();var p=PUBLISHED.get(server);
        if(p==null||p.multiplayer()!=multiplayer(server))get(server);
        var d=DATA.get(server);
        if(d!=null&&(d.pending!=null||d.pendingDisband!=null)&&!d.disabled){
            int tick=server.getTickCount();
            if(d.lastMergeAttempt==Integer.MIN_VALUE||tick-d.lastMergeAttempt<0||tick-d.lastMergeAttempt>=100){if(d.pendingDisband!=null)d.retryDisband(server);else d.retryMerge(server);}
        }
    }
    private void publish(MinecraftServer server){
        var index=new HashMap<UUID,TeamView>();
        if(usable()&&multiplayer(server))for(var g:registry.groups()){
            var view=view(g);
            for(UUID member:view.members())index.put(member,view);
        }
        PUBLISHED.put(server,new Published(registry.revision(),multiplayer(server),usable(),merging(),Map.copyOf(index),usable()&&multiplayer(server)?registry.publicBalances():Set.of()));
    }
    private boolean changed(MinecraftServer server,boolean research){return changed(server,research,false);}
    private boolean changed(MinecraftServer server,boolean research,boolean balance){
        if(!usable())return false;
        if(registry.revision()==Long.MAX_VALUE){disabled=true;publish(server);refresh(server,true,true);return false;}
        try{persist();}
        catch(IOException|RuntimeException ex){
            disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);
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
    public static TeamView team(MinecraftServer server,UUID player){var d=get(server);return !d.usable()?null:view(d.registry.team(player));}
    /** Actor opts in explicitly; unknown, offline-mode, absent or unresolved state cannot leak a balance. */
    public static boolean balanceAnonymous(MinecraftServer server,UUID player){
        var d=get(server);return !multiplayer(server)||!d.usable()||d.registry.balanceAnonymous(player);
    }
    /** Hover visibility authority; re-evaluate on the server thread before releasing a balance. */
    public static boolean mayViewBalance(MinecraftServer server,UUID viewer,UUID target){
        if(!multiplayer(server))return false;
        var d=get(server);
        return d.usable()&&d.registry.mayViewBalance(viewer,target);
    }
    public static boolean publishedBalanceAnonymous(MinecraftServer server,UUID player){
        var p=PUBLISHED.get(server);return player==null||p==null||!p.multiplayer()||!p.available()||p.merging()||!p.publicBalances().contains(player);
    }
    public static SettingCooldowns settingCooldowns(MinecraftServer server,UUID player){
        var d=get(server);var g=d.registry.team(player);
        if(!multiplayer(server)||!d.usable()||g==null)return new SettingCooldowns(0L,0L);
        long now=System.currentTimeMillis();
        return new SettingCooldowns(g.remaining(true,now),g.remaining(false,now));
    }
    public static TeamView effectiveTeam(MinecraftServer server,UUID player){var d=get(server);return multiplayer(server)&&d.usable()?view(d.registry.team(player)):null;}
    public static TeamView publishedEffectiveTeam(MinecraftServer server,UUID player){
        var p=PUBLISHED.get(server);return p==null||!p.multiplayer()||!p.available()?null:p.teams().get(player);
    }
    public static TeamView publishedTeam(MinecraftServer server,UUID player){return publishedEffectiveTeam(server,player);}
    public static List<UUID> researchMembers(MinecraftServer server,UUID player){
        var g=effectiveTeam(server,player);return g!=null&&g.sharedResearch()?g.members():List.of(player);
    }
    public static long researchRevision(MinecraftServer server){var d=get(server);return TeamAccessPolicy.researchRevision(d.registry.revision(),multiplayer(server)&&d.usable());}
    public static void setResearchChangedHook(Consumer<MinecraftServer> hook){researchHook=Objects.requireNonNull(hook);}
    public static void setBalanceChangedHook(Consumer<MinecraftServer> hook){balanceHook=Objects.requireNonNull(hook);}
    public static void setDisbandGuard(BiPredicate<MinecraftServer,UUID> guard){disbandGuard=Objects.requireNonNull(guard);}
    public static boolean eligiblePlayer(ServerPlayer p){return p!=null&&!p.isSpectator()&&!(p instanceof FakePlayer)&&TeamRegistry.validName(p.getGameProfile().getName());}
    public static long revision(MinecraftServer server){
        var d=get(server);if(d.usable()&&d.registry.expire(System.currentTimeMillis()))d.changed(server,false);return d.registry.revision();
    }
    /** Publish no proposed membership or funding route until both durable stores agree.
     * The persisted after-state includes the exact merge receipt so recovery never sweeps twice. */
    private boolean beginMerge(MinecraftServer server,TeamRegistry proposed,UUID team,List<UUID> members){
        TeamWallet.Result checked;
        try{checked=TeamWallet.mergePreflight(server,team,members);}
        catch(RuntimeException failure){LOG.debug("Team merge preflight failed",failure);return false;}
        if(checked!=TeamWallet.Result.APPLIED)return false;
        if(proposed.revision()==Long.MAX_VALUE)return false;
        var intent=new MergeIntent(UUID.randomUUID(),team,members);
        registry=proposed;pending=intent;lastMergeAttempt=Integer.MIN_VALUE;lastMergeResult=null;
        try{persist();}
        catch(IOException|RuntimeException failure){
            disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);
            LOG.error("Unable to persist team merge intent; no wallet merge was submitted",failure);
            return false;
        }
        publish(server);refresh(server,true,true);
        return retryMerge(server);
    }
    private boolean retryMerge(MinecraftServer server){
        if(pending==null||disabled)return false;
        lastMergeAttempt=server.getTickCount();
        var intent=pending;
        // TeamWallet only consults the ledger here, not TeamData, so it remains callable for recovery.
        TeamWallet.Result result;
        try{result=TeamWallet.merge(server,intent.id(),intent.team(),intent.members());}
        catch(RuntimeException failure){result=TeamWallet.Result.UNAVAILABLE;LOG.debug("Team merge ledger unavailable",failure);}
        if(result!=TeamWallet.Result.APPLIED){
            if(result!=lastMergeResult)LOG.warn("Pending team merge {} remains blocked: {}",intent.id(),result);
            lastMergeResult=result;
            if(result==TeamWallet.Result.CONFLICT){disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);}
            return false;
        }
        pending=null;
        try{persist();}
        catch(IOException|RuntimeException failure){
            pending=intent;disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);
            LOG.error("Wallet merge committed but team publication failed; replay exact merge after recovery",failure);
            return false;
        }
        lastMergeResult=null;mergeUncertain=false;
        publish(server);refresh(server,true,true);
        return true;
    }
    private String beginDisband(MinecraftServer server,TeamRegistry.Group group){
        if(registry.revision()>=Long.MAX_VALUE-1)return "busy";
        var check=TeamWallet.disbandPreflight(server,group.id(),group.owner());
        if(check!=TeamWallet.Result.APPLIED)return check==TeamWallet.Result.REJECTED?"funded":"busy";
        pendingDisband=new DisbandIntent(UUID.randomUUID(),group.id(),group.owner());lastMergeAttempt=Integer.MIN_VALUE;lastMergeResult=null;
        try{persist();}catch(IOException|RuntimeException ex){disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);LOG.error("Unable to persist team disband intent",ex);return "busy";}
        publish(server);refresh(server,true,true);
        return retryDisband(server)?"ok":"busy";
    }
    private boolean retryDisband(MinecraftServer server){
        if(pendingDisband==null||disabled)return false;
        lastMergeAttempt=server.getTickCount();var intent=pendingDisband;
        var result=TeamWallet.disband(server,intent.id(),intent.team(),intent.founder());
        // The registry has not changed yet. A definitive ledger rejection (no receipt and
        // no closed treasury) can safely cancel this intent instead of freezing everyone.
        if(result==TeamWallet.Result.REJECTED){
            pendingDisband=null;
            try{persist();}catch(IOException|RuntimeException ex){pendingDisband=intent;disabled=true;mergeUncertain=true;LOG.error("Unable to cancel rejected disband intent",ex);}
            publish(server);refresh(server,true,true);return false;
        }
        if(result!=TeamWallet.Result.APPLIED){
            if(result!=lastMergeResult)LOG.warn("Pending team disband {} remains blocked: {}",intent.id(),result);
            lastMergeResult=result;if(result==TeamWallet.Result.CONFLICT){disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);}return false;
        }
        var before=registry;var candidate=registry.copy();
        if(!"ok".equals(candidate.disband(intent.founder(),true))){disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);return false;}
        registry=candidate;pendingDisband=null;
        try{persist();}catch(IOException|RuntimeException ex){registry=before;pendingDisband=intent;disabled=true;mergeUncertain=true;publish(server);refresh(server,true,true);LOG.error("Wallet disband committed but team publication failed",ex);return false;}
        lastMergeResult=null;mergeUncertain=false;publish(server);refresh(server,true,true);return true;
    }
    public static String apply(MinecraftServer server,ServerPlayer actor,Command action,UUID subject,UUID invitation,long expectedRevision,boolean enabled){
        return apply(server,actor,action,subject,invitation,expectedRevision,enabled,false);
    }
    /** CREATE_INVITE receives initial research and balance options without consuming either setting cooldown. */
    public static String apply(MinecraftServer server,ServerPlayer actor,Command action,UUID subject,UUID invitation,long expectedRevision,boolean enabled,boolean initialBalance){
        if(!multiplayer(server)||!eligiblePlayer(actor)||actor.level().getServer()!=server||server.getPlayerList().getPlayer(actor.getUUID())!=actor)return "denied";
        var d=get(server);
        if(!d.usable())return "busy";
        long now=System.currentTimeMillis();
        if(d.registry.expire(now)&&!d.changed(server,false))return "busy";
        if(expectedRevision!=d.registry.revision())return "stale";
        UUID player=actor.getUUID();
        var before=d.registry.team(player);
        long rev=d.registry.revision();
        boolean enableMerge=action==Command.SHARE_BALANCE&&enabled&&before!=null&&!before.balance()&&before.owner().equals(player);
        boolean joinMerge=action==Command.ACCEPT&&before==null&&d.registry.invites().stream()
            .filter(i->i.id().equals(invitation)&&i.target().equals(player)).map(i->d.registry.group(i.team())).anyMatch(g->g!=null&&g.balance());
        var candidate=enableMerge||joinMerge?d.registry.copy():d.registry;
        String result=switch(action){
            case INVITE,CREATE_INVITE->{
                if(action==Command.CREATE_INVITE&&before!=null)yield "already_member";
                if(action==Command.INVITE&&before==null)yield "denied";
                if(subject==null||subject.equals(player)||subject.equals(TeamRegistry.NONE))yield "denied";
                var target=server.getPlayerList().getPlayer(subject);
                if(!eligiblePlayer(target))yield "offline";
                yield action==Command.CREATE_INVITE
                    ?candidate.createInvite(player,actor.getGameProfile().getName(),subject,target.getGameProfile().getName(),now,enabled,initialBalance)
                    :candidate.inviteExisting(player,actor.getGameProfile().getName(),subject,target.getGameProfile().getName(),now);
            }
            case ACCEPT->candidate.accept(player,actor.getGameProfile().getName(),invitation,now);
            case DECLINE->candidate.decline(player,invitation,false);
            case CANCEL->candidate.decline(player,invitation,true);
            case LEAVE->candidate.leave(player);
            case KICK->candidate.kick(player,subject);
            case SHARE_RESEARCH->candidate.settings(player,true,enabled,now);
            case SHARE_BALANCE->candidate.settings(player,false,enabled,now);
            case ANONYMOUS_BALANCE->candidate.setAnonymousBalance(player,enabled);
            case DISBAND->{
                if(before==null||!before.owner().equals(player))yield "denied";
                if(before.members().size()!=1)yield "owner";
                yield d.beginDisband(server,before);
            }
        };
        if(action==Command.DISBAND)return result;
        if(rev!=candidate.revision()){
            if(enableMerge||joinMerge){
                var after=candidate.team(player);
                if(!"ok".equals(result)||after==null||!after.balance())return "busy";
                var members=enableMerge?List.copyOf(after.members().keySet()):List.of(player);
                return d.beginMerge(server,candidate,after.id(),members)?"ok":"busy";
            }
            boolean research=switch(action){case ACCEPT,LEAVE,KICK,SHARE_RESEARCH,DISBAND->true;case CREATE_INVITE->true;default->false;};
            boolean balance=switch(action){case ACCEPT,LEAVE,KICK,SHARE_BALANCE,DISBAND->true;case CREATE_INVITE->true;default->false;};
            if(!d.changed(server,research,balance))return "busy";
        }
        return result;
    }
    public static List<PlayerRow> members(MinecraftServer server,UUID actor){
        if(!multiplayer(server))return List.of();var d=get(server);var g=d.registry.team(actor);if(!d.usable()||g==null)return List.of();
        var rows=new ArrayList<PlayerRow>();
        g.members().forEach((id,savedName)->{
            var online=server.getPlayerList().getPlayer(id);
            rows.add(new PlayerRow(id,eligiblePlayer(online)?online.getGameProfile().getName():savedName,eligiblePlayer(online),false,InviteStatus.IN_TEAM));
        });
        return List.copyOf(rows);
    }
    public static InviteStatus invitationStatus(boolean targetInTeam,boolean canInviteAsFounder,boolean full){
        return targetInTeam?InviteStatus.IN_TEAM:!canInviteAsFounder?InviteStatus.FOUNDER_ONLY:full?InviteStatus.TEAM_FULL:InviteStatus.AVAILABLE;
    }
    public static List<PlayerRow> players(MinecraftServer server,UUID actor){
        if(!multiplayer(server))return List.of();var d=get(server);if(!d.usable())return List.of();var g=d.registry.team(actor);
        boolean founder=g==null||g.owner().equals(actor),full=g!=null&&g.members().size()>=TeamRegistry.MAX_MEMBERS;
        return server.getPlayerList().getPlayers().stream().filter(TeamData::eligiblePlayer).filter(p->!p.getUUID().equals(actor))
            .map(p->{InviteStatus status=invitationStatus(d.registry.team(p.getUUID())!=null,founder,full);
                return new PlayerRow(p.getUUID(),p.getGameProfile().getName(),true,status==InviteStatus.AVAILABLE,status);})
            .sorted(Comparator.comparing(PlayerRow::name,String.CASE_INSENSITIVE_ORDER).thenComparing(PlayerRow::id)).limit(1024).toList();
    }
    public static List<InviteView> invites(MinecraftServer server,UUID actor,boolean incoming){
        if(!multiplayer(server))return List.of();var d=get(server);if(!d.usable())return List.of();if(d.registry.expire(System.currentTimeMillis())&&!d.changed(server,false))return List.of();
        return d.registry.invites().stream().filter(i->(incoming?i.target():i.inviter()).equals(actor)).map(i->{
            var g=d.registry.group(i.team());
            return new InviteView(i.id(),i.team(),i.inviter(),i.target(),i.inviterName(),i.targetName(),g.research(),g.balance(),i.expiresAt());
        }).toList();
    }
}
