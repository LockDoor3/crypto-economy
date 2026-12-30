package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigInteger;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** All mutating requests are owner/session/revision scoped. UUIDs are hints, not authority. */
public final class TeamWire {
    private TeamWire(){}
    private static final UUID NONE=new UUID(0,0);
    private static final int MAX_ROWS=1024,MAX_MEMBERS=32,MAX_INVITES=32,MAX_AMOUNT_DIGITS=128;
    public enum Action{INVITE,ACCEPT,DECLINE,CANCEL,LEAVE,KICK,SHARE_RESEARCH,SHARE_BALANCE,DISBAND,ANONYMOUS_BALANCE,CREATE_INVITE}
    public record PlayerRow(UUID id,String name,boolean online,boolean eligible,boolean balanceVisible,TeamData.InviteStatus inviteStatus){}
    public record InviteView(UUID id,UUID teamId,UUID inviter,UUID target,String inviterName,String targetName,boolean sharedResearch,boolean sharedBalance,long expiresAt){}
    public record Snapshot(UUID owner,int menu,UUID session,long revision,TeamData.TeamView team,List<PlayerRow> members,List<PlayerRow> players,List<InviteView> incoming,List<InviteView> outgoing,String result,BigInteger personalCents,BigInteger treasuryCents,long researchCooldownMillis,long balanceCooldownMillis,boolean anonymousBalance) implements CustomPacketPayload{
        public Snapshot{
            members=List.copyOf(members);players=List.copyOf(players);incoming=List.copyOf(incoming);outgoing=List.copyOf(outgoing);
            if(researchCooldownMillis<0||researchCooldownMillis>60_000||balanceCooldownMillis<0||balanceCooldownMillis>60_000)
                throw new IllegalArgumentException("Invalid team cooldown");
        }
        static final Type<Snapshot> TYPE=id("snapshot");
        static final StreamCodec<FriendlyByteBuf,Snapshot> CODEC=StreamCodec.ofMember(Snapshot::write,Snapshot::read);
        public Type<Snapshot> type(){return TYPE;}
        void write(FriendlyByteBuf b){
            b.writeUUID(owner);b.writeVarInt(menu);b.writeUUID(session);b.writeLong(revision);
            b.writeBoolean(team!=null);
            if(team!=null){
                b.writeUUID(team.id());b.writeUUID(team.owner());b.writeBoolean(team.sharedResearch());b.writeBoolean(team.sharedBalance());
                b.writeVarInt(team.members().size());for(UUID m:team.members())b.writeUUID(m);
            }
            rows(b,members,MAX_MEMBERS);rows(b,players,MAX_ROWS);
            invites(b,incoming);invites(b,outgoing);b.writeUtf(result,32);
            amount(b,personalCents);amount(b,treasuryCents);b.writeVarInt((int)researchCooldownMillis);b.writeVarInt((int)balanceCooldownMillis);b.writeBoolean(anonymousBalance);
        }
        static Snapshot read(FriendlyByteBuf b){
            UUID owner=b.readUUID();int menu=b.readVarInt();UUID session=b.readUUID();long revision=b.readLong();
            TeamData.TeamView team=null;
            if(b.readBoolean()){
                UUID id=b.readUUID(),founder=b.readUUID();boolean research=b.readBoolean(),balance=b.readBoolean();
                int n=count(b,MAX_MEMBERS);var group=new ArrayList<UUID>(n);for(int i=0;i<n;i++)group.add(b.readUUID());
                team=new TeamData.TeamView(id,founder,research,balance,group);
            }
            return new Snapshot(owner,menu,session,revision,team,rows(b,MAX_MEMBERS),rows(b,MAX_ROWS),invites(b),invites(b),b.readUtf(32),amount(b),amount(b),b.readVarInt(),b.readVarInt(),b.readBoolean());
        }
    }
    record Request(int menu,UUID session) implements CustomPacketPayload{
        static final Type<Request> TYPE=id("request");
        static final StreamCodec<FriendlyByteBuf,Request> CODEC=StreamCodec.ofMember((v,b)->{b.writeVarInt(v.menu);b.writeUUID(v.session);},b->new Request(b.readVarInt(),b.readUUID()));
        public Type<Request> type(){return TYPE;}
    }
    record Command(int menu,UUID session,Action action,UUID subject,UUID invitation,long revision,boolean value,boolean initialBalance) implements CustomPacketPayload{
        Command(int menu,UUID session,Action action,UUID subject,UUID invitation,long revision,boolean value){
            this(menu,session,action,subject,invitation,revision,value,false);
        }
        public Command {
            if(initialBalance&&action!=Action.CREATE_INVITE)throw new IllegalArgumentException("Invalid initial team balance flag");
        }
        static final Type<Command> TYPE=id("command");
        static final StreamCodec<FriendlyByteBuf,Command> CODEC=StreamCodec.ofMember((v,b)->{
            b.writeVarInt(v.menu);b.writeUUID(v.session);b.writeByte(v.action.ordinal());b.writeUUID(v.subject);b.writeUUID(v.invitation);b.writeLong(v.revision);b.writeBoolean(v.value);b.writeBoolean(v.initialBalance);
        },b->{
            int menu=b.readVarInt();UUID session=b.readUUID();int action=b.readUnsignedByte();
            if(action>=Action.values().length)throw new IllegalArgumentException("Invalid team action");
            return new Command(menu,session,Action.values()[action],b.readUUID(),b.readUUID(),b.readLong(),b.readBoolean(),b.readBoolean());
        });
        public Type<Command> type(){return TYPE;}
    }
    record Transfer(int menu,UUID session,UUID requestId,BigInteger cents,boolean withdraw,long revision) implements CustomPacketPayload{
        static final Type<Transfer> TYPE=id("transfer");
        static final StreamCodec<FriendlyByteBuf,Transfer> CODEC=StreamCodec.ofMember((v,b)->{
            b.writeVarInt(v.menu);b.writeUUID(v.session);b.writeUUID(v.requestId);amount(b,v.cents);b.writeBoolean(v.withdraw);b.writeLong(v.revision);
        },b->new Transfer(b.readVarInt(),b.readUUID(),b.readUUID(),amount(b),b.readBoolean(),b.readLong()));
        public Type<Transfer> type(){return TYPE;}
    }
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String key){return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams/"+key));}
    private static int count(FriendlyByteBuf b,int max){int n=b.readVarInt();if(n<0||n>max)throw new IllegalArgumentException("Invalid team rows");return n;}
    private static void rows(FriendlyByteBuf b,List<PlayerRow> rows,int max){
        if(rows.size()>max)throw new IllegalArgumentException("Too many team rows");
        b.writeVarInt(rows.size());for(var p:rows){b.writeUUID(p.id());b.writeUtf(p.name(),32);b.writeBoolean(p.online());b.writeBoolean(p.eligible());b.writeBoolean(p.balanceVisible());b.writeEnum(p.inviteStatus());}
    }
    private static List<PlayerRow> rows(FriendlyByteBuf b,int max){
        int n=count(b,max);var rows=new ArrayList<PlayerRow>(n);for(int i=0;i<n;i++)rows.add(new PlayerRow(b.readUUID(),b.readUtf(32),b.readBoolean(),b.readBoolean(),b.readBoolean(),b.readEnum(TeamData.InviteStatus.class)));return List.copyOf(rows);
    }
    private static void invites(FriendlyByteBuf b,List<InviteView> invites){
        if(invites.size()>MAX_INVITES)throw new IllegalArgumentException("Too many invites");
        b.writeVarInt(invites.size());
        for(var i:invites){b.writeUUID(i.id());b.writeUUID(i.teamId());b.writeUUID(i.inviter());b.writeUUID(i.target());b.writeUtf(i.inviterName(),32);b.writeUtf(i.targetName(),32);b.writeBoolean(i.sharedResearch());b.writeBoolean(i.sharedBalance());b.writeLong(i.expiresAt());}
    }
    private static List<InviteView> invites(FriendlyByteBuf b){
        int n=count(b,MAX_INVITES);var list=new ArrayList<InviteView>(n);
        for(int i=0;i<n;i++)list.add(new InviteView(b.readUUID(),b.readUUID(),b.readUUID(),b.readUUID(),b.readUtf(32),b.readUtf(32),b.readBoolean(),b.readBoolean(),b.readLong()));
        return List.copyOf(list);
    }
    private static void amount(FriendlyByteBuf b,BigInteger value){
        b.writeBoolean(value!=null);
        if(value!=null){String s=value.toString();if(value.signum()<0||s.length()>MAX_AMOUNT_DIGITS)throw new IllegalArgumentException("Invalid team amount");b.writeUtf(s,MAX_AMOUNT_DIGITS);}
    }
    private static BigInteger amount(FriendlyByteBuf b){
        if(!b.readBoolean())return null;
        String s=b.readUtf(MAX_AMOUNT_DIGITS);if(s.isEmpty()||!s.chars().allMatch(c->c>='0'&&c<='9')||(s.length()>1&&s.charAt(0)=='0'))throw new IllegalArgumentException("Invalid team amount");
        return new BigInteger(s);
    }
    private static final Map<ServerPlayer,Integer> LAST_REQUEST=new WeakHashMap<>(),LAST_ACTION=new WeakHashMap<>();
    // Only the server thread accesses this weak map; worker callbacks are scheduled back to it.
    private static final Map<ServerPlayer,TeamSnapshotFlight> SNAPSHOT_FLIGHTS=new WeakHashMap<>();
    private static LaptopMenu menu(ServerPlayer p,int id,UUID session){
        if(!TeamData.multiplayer(p.level().getServer())||!TeamData.eligiblePlayer(p)||p.level().getServer().getPlayerList().getPlayer(p.getUUID())!=p||!(p.containerMenu instanceof LaptopMenu m)||m.shop||m.containerId!=id||!m.achievementSession().equals(session)||!m.stillValid(p))return null;
        return m;
    }
    private static boolean limited(Map<ServerPlayer,Integer> limits,ServerPlayer p,int interval){
        int tick=p.level().getServer().getTickCount();var prior=limits.get(p);
        if(prior!=null&&tick-prior>=0&&tick-prior<interval)return true;
        limits.put(p,tick);return false;
    }
    public static void init(IEventBus bus){
        bus.addListener(TeamWire::register);
    }
    private static void register(RegisterPayloadHandlersEvent e){
        var r=e.registrar("4"); // explicit invitation status in player rows
        r.playToServer(Request.TYPE,Request.CODEC,(v,c)->{
            if(!(c.player() instanceof ServerPlayer p))return;
            var m=menu(p,v.menu(),v.session());
            if(m==null||limited(LAST_REQUEST,p,20))return;
            send(p,m,"");
        });
        r.playToServer(Command.TYPE,Command.CODEC,(v,c)->{
            if(!(c.player() instanceof ServerPlayer p))return;
            var m=menu(p,v.menu(),v.session());
            if(m==null||limited(LAST_ACTION,p,4))return;
            var server=p.level().getServer();
            String result=TeamData.apply(server,p,TeamData.Command.valueOf(v.action().name()),v.subject(),v.invitation(),v.revision(),v.value(),v.initialBalance());
            if("ok".equals(result)&&(v.action()==Action.INVITE||v.action()==Action.CREATE_INVITE)){
                var target=server.getPlayerList().getPlayer(v.subject());
                if(TeamData.eligiblePlayer(target))TeamData.invites(server,target.getUUID(),true).stream()
                    .filter(i->i.inviter().equals(p.getUUID())).findFirst().ifPresent(i->TeamChatCommands.sendInvitation(target,i));
            }
            send(p,m,result);
        });
        r.playToServer(Transfer.TYPE,Transfer.CODEC,(v,c)->{
            if(!(c.player() instanceof ServerPlayer p))return;
            var m=menu(p,v.menu(),v.session());
            if(m==null||limited(LAST_ACTION,p,4))return;
            var server=p.level().getServer();
            if(!TeamData.available(server)){send(p,m,"busy");return;}
            if(v.revision()!=TeamData.revision(server)){send(p,m,"stale");return;}
            if(v.requestId().equals(NONE)||v.cents()==null||v.cents().signum()<=0){send(p,m,"denied");return;}
            var result=TeamWallet.transfer(server,p.getUUID(),v.requestId(),v.cents(),v.withdraw());
            send(p,m,switch(result){case APPLIED->"ok";case REJECTED,CONFLICT->"denied";case UNAVAILABLE->"busy";});
        });
        r.playToClient(Snapshot.TYPE,Snapshot.CODEC,(v,c)->Client.accept(v));
        TeamBalanceWire.register(r);
    }
    private static TeamSnapshotFlight.Scope scope(ServerPlayer p,LaptopMenu m){
        var server=p.level().getServer();long revision=TeamData.revision(server);var team=TeamData.team(server,p.getUUID());
        return new TeamSnapshotFlight.Scope(m.containerId,m.achievementSession(),revision,team==null?null:team.id());
    }
    private static void send(ServerPlayer p,LaptopMenu m,String result){
        if(menu(p,m.containerId,m.achievementSession())!=m)return;
        var server=p.level().getServer();
        var scope=scope(p,m);
        var existing=SNAPSHOT_FLIGHTS.get(p);
        if(scope.team()==null){
            // Leaving/closing a team must not wait for an obsolete ledger read.
            if(existing!=null)existing.suppress();
            sendSnapshot(p,m,null,null,result);return;
        }
        if(existing!=null){existing.queue(scope,result);return;}
        var flight=new TeamSnapshotFlight(scope,result);
        SNAPSHOT_FLIGHTS.put(p,flight);
        try{
            TeamWallet.snapshotAsync(server,p.getUUID()).whenComplete((wallet,error)->
                server.execute(()->completeSnapshot(p,flight,error==null?wallet:null)));
        }catch(RuntimeException error){completeSnapshot(p,flight,null);}
    }
    private static void completeSnapshot(ServerPlayer p,TeamSnapshotFlight flight,TeamWallet.Snapshot wallet){
        if(SNAPSHOT_FLIGHTS.get(p)!=flight)return;
        SNAPSHOT_FLIGHTS.remove(p);
        var next=flight.pending();
        if(next!=null){
            var m=menu(p,next.scope().menu(),next.scope().session());
            if(m!=null)send(p,m,next.result());
            return;
        }
        if(flight.suppressed())return;
        var initial=flight.initial();
        var m=menu(p,initial.scope().menu(),initial.scope().session());
        if(m==null)return;
        if(!initial.scope().equals(scope(p,m))){
            // Do not pay for another ledger read here; the next bounded refresh will retry.
            // Still report an action's outcome with fresh metadata, but never obsolete balances.
            if(!initial.result().isEmpty())sendSnapshot(p,m,null,null,initial.result());
            return;
        }
        sendSnapshot(p,m,initial.scope(),wallet,initial.result());
    }
    private static void sendSnapshot(ServerPlayer p,LaptopMenu m,TeamSnapshotFlight.Scope expected,TeamWallet.Snapshot wallet,String result){
        if(menu(p,m.containerId,m.achievementSession())!=m)return;
        var server=p.level().getServer();UUID owner=p.getUUID();
        // An unpublished merge or unreadable team store is unavailable, not an empty team.
        if(!TeamData.available(server)&&result.isEmpty())result="busy";
        // A poll may itself prune an expired invite. Capture both lists at one
        // revision, with a bounded retry rather than pairing old consent data with a new revision.
        for(int attempt=0;attempt<2;attempt++){
            var before=scope(p,m);
            if(expected!=null&&!expected.equals(before)){
                if(result.isEmpty())return;
                wallet=null;
            }
            var incoming=TeamData.invites(server,owner,true).stream().map(TeamWire::invite).toList();
            var outgoing=TeamData.invites(server,owner,false).stream().map(TeamWire::invite).toList();
            var team=TeamData.team(server,owner);
            var members=TeamData.members(server,owner).stream().map(row->row(server,owner,row)).toList();
            var players=TeamData.players(server,owner).stream().map(row->row(server,owner,row)).toList();
            var current=scope(p,m);
            if(!before.equals(current))continue;
            var cooldown=TeamData.settingCooldowns(server,owner);
            PacketDistributor.sendToPlayer(p,new Snapshot(owner,m.containerId,m.achievementSession(),current.revision(),team,
                members,players,incoming,outgoing,result,wallet==null?null:wallet.personalCents(),wallet==null?null:wallet.treasuryCents(),
                cooldown.researchMs(),cooldown.balanceMs(),TeamData.balanceAnonymous(server,owner)));
            return;
        }
    }
    private static PlayerRow row(net.minecraft.server.MinecraftServer server,UUID viewer,TeamData.PlayerRow r){return new PlayerRow(r.id(),r.name(),r.online(),r.eligible(),r.online()&&TeamData.mayViewBalance(server,viewer,r.id()),r.inviteStatus());}
    private static InviteView invite(TeamData.InviteView i){return new InviteView(i.id(),i.teamId(),i.inviter(),i.target(),i.inviterName(),i.targetName(),i.sharedResearch(),i.sharedBalance(),i.expiresAt());}
    static void request(LaptopMenu m){Client.send(new Request(m.containerId,m.achievementSession()));}
    static void action(LaptopMenu m,Action action,UUID subject,UUID invitation,long revision,boolean value){
        action(m,action,subject,invitation,revision,value,false);
    }
    static void action(LaptopMenu m,Action action,UUID subject,UUID invitation,long revision,boolean value,boolean initialBalance){
        Client.send(new Command(m.containerId,m.achievementSession(),action,subject==null?NONE:subject,invitation==null?NONE:invitation,revision,value,initialBalance));
    }
    static void transfer(LaptopMenu m,UUID requestId,BigInteger cents,boolean withdraw,long revision){
        Client.send(new Transfer(m.containerId,m.achievementSession(),requestId,cents,withdraw,revision));
    }
    static Snapshot snapshot(LaptopMenu m){return Client.snapshot(m);}
    private static class Client{
        private static Snapshot latest;
        static void send(CustomPacketPayload v){net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(v);}
        static void accept(Snapshot v){
            var p=net.minecraft.client.Minecraft.getInstance().player;
            if(p==null||!p.getUUID().equals(v.owner())||!(p.containerMenu instanceof LaptopMenu m)||m.containerId!=v.menu()||!m.achievementSession().equals(v.session()))return;
            latest=v;
        }
        static Snapshot snapshot(LaptopMenu m){
            var p=net.minecraft.client.Minecraft.getInstance().player;
            return p!=null&&p.containerMenu==m&&latest!=null&&p.getUUID().equals(latest.owner())&&m.containerId==latest.menu()&&m.achievementSession().equals(latest.session())?latest:null;
        }
    }
}
