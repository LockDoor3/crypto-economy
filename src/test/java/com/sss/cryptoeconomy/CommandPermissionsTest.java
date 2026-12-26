package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.commands.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.notifications.NotificationService;
import net.minecraft.server.players.ServerOpList;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Real registered Brigadier tree and vanilla permission/list filtering without a game or server launch.
 * Only permission-related fields of otherwise unstarted native server/player shells are populated.
 * No economy mutation is ever executed with an authorized source. */
public final class CommandPermissionsTest {
    private static int checks;
    private static final String ROOT="crypto_economy ";
    private static final List<String> SHOP=List.of("shop setprice","shop recovery","shop cursor_recovery");
    private static final List<String> RESEARCH=List.of("shop learn","shop unlearn");
    private static final List<String> SETTINGS=List.of("dumpmissingusdt","settings live_crypto","settings mining","settings realty","settings achievements","achievement","gambling set");
    private static final List<String> EXCHANGE=List.of("crypto set","crypto give","crypto take","crypto limit","crypto inspect");
    private static final List<String> PUBLIC=List.of("shop","settings","crypto market","crypto spot buy","crypto spot sell","crypto spot balance","crypto order","crypto transfer","crypto transfer_asset","crypto transfer_confirm","crypto futures");
    private static final List<String> ACTIONS=List.of("shop learn *","shop unlearn *","shop setprice minecraft:stone 1","shop recovery TestPlayer","shop cursor_recovery TestPlayer archives","dumpmissingusdt","settings live_crypto on","settings mining off","settings mining payout_multiplier reset","settings realty off","settings achievements off","achievement exchange netherite TestPlayer","achievement shop copper","achievement all","achievement all iron","achievement all iron TestPlayer","achievement all TestPlayer","gambling set minlimit 1","crypto set TestPlayer 1","crypto give TestPlayer USDT 1","crypto take TestPlayer USDT 1","crypto limit BTC 1","crypto inspect TestPlayer");
    private static void check(boolean yes,String reason){checks++;if(!yes)throw new AssertionError(reason);}

    private static <T> T shell(Class<T> type)throws Exception{
        // Bypass constructors solely in this offline test: they would start I/O, world, and network machinery.
        Class<?> unsafe=Class.forName("sun.misc.Unsafe");var field=unsafe.getDeclaredField("theUnsafe");field.setAccessible(true);
        return type.cast(unsafe.getMethod("allocateInstance",Class.class).invoke(field.get(null),type));
    }
    private static void field(Class<?> owner,Object instance,String name,Object value)throws Exception{
        var f=owner.getDeclaredField(name);f.setAccessible(true);f.set(instance,value);
    }
    private static MinecraftServer server(boolean integrated,boolean cheats,GameProfile owner,Path opFile)throws Exception{
        // Load client-only types only in the distinct integrated test entry point, never on a dedicated distribution.
        MinecraftServer server=integrated?shell(Class.forName("net.minecraft.client.server.IntegratedServer").asSubclass(MinecraftServer.class)):shell(DedicatedServer.class);
        PlayerList list=integrated?shell(Class.forName("net.minecraft.client.server.IntegratedPlayerList").asSubclass(PlayerList.class)):shell(DedicatedPlayerList.class);
        field(PlayerList.class,list,"server",server);
        field(PlayerList.class,list,"ops",new ServerOpList(opFile.toFile(),(NotificationService)Proxy.newProxyInstance(NotificationService.class.getClassLoader(),new Class<?>[]{NotificationService.class},(p,m,a)->null)));
        server.setPlayerList(list);
        if(integrated)server.setSingleplayerProfile(owner);
        var world=(WorldData)Proxy.newProxyInstance(WorldData.class.getClassLoader(),new Class<?>[]{WorldData.class},(p,m,a)->{
            if(m.getName().equals("getAllowCommands")||m.getName().equals("isAllowCommands"))return cheats;
            throw new AssertionError("Unexpected world access in permission test: "+m.getName());
        });
        field(MinecraftServer.class,server,"worldData",world);
        return server;
    }
    private static ServerPlayer player(MinecraftServer server,GameProfile profile)throws Exception{
        ServerPlayer player=shell(ServerPlayer.class);
        field(Player.class,player,"gameProfile",profile);
        field(ServerPlayer.class,player,"server",server);
        field(ServerPlayer.class,player,"commandSource",new HelpSink());
        return player;
    }
    private static CommandSourceStack source(CommandSource sender,Entity entity,MinecraftServer server,int level){
        var permissions=LevelBasedPermissionSet.forLevel(PermissionLevel.byId(level));
        return entity==null?new CommandSourceStack(sender,Vec3.ZERO,Vec2.ZERO,null,permissions,Component.literal("PermissionTest"),server):
                new CommandSourceStack(sender,Vec3.ZERO,Vec2.ZERO,null,permissions,server,entity);
    }
    private static CommandSourceStack nativeSource(MinecraftServer server,ServerPlayer player,int expected){
        var permissions=server.getProfilePermissions(new NameAndId(player.getGameProfile()));
        int level=permissions.level().id();
        check(level==expected,"native Minecraft permission level expected "+expected+", got "+level);
        check(player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)==(expected>=2),"native player permission agrees");
        return source(player.commandSource(),player,server,level);
    }
    private static CommandNode<?> node(CommandNode<?> root,String path){
        CommandNode<?> result=root;
        for(String word:(ROOT+path).split(" ")){if(result==null)return null;result=result.getChild(word);}
        return result;
    }
    private static boolean admitted(CommandDispatcher<CommandSourceStack> d,CommandSourceStack source,String path){
        var n=d.getRoot();CommandNode<CommandSourceStack> child=n;
        for(String word:(ROOT+path).split(" ")){
            child=child.getChild(word);
            if(child==null||!child.canUse(source))return false;
        }
        return true;
    }
    private static RootCommandNode<SharedSuggestionProvider> clientTree(CommandDispatcher<CommandSourceStack> dispatcher,CommandSourceStack source)throws Exception{
        // This is the actual NeoForge command node merger called by native Commands.sendCommands.
        var root=new RootCommandNode<SharedSuggestionProvider>();
        var map=new HashMap<CommandNode<CommandSourceStack>,CommandNode<SharedSuggestionProvider>>();
        net.neoforged.neoforge.server.command.CommandHelper.mergeCommandNode(dispatcher.getRoot(),root,map,source,ctx->0,
                suggest->net.minecraft.commands.synchronization.SuggestionProviders.cast((com.mojang.brigadier.suggestion.SuggestionProvider<SharedSuggestionProvider>)(com.mojang.brigadier.suggestion.SuggestionProvider<?>)suggest));
        return root;
    }
    private static void group(CommandDispatcher<CommandSourceStack> d,CommandSourceStack source,CommandNode<?> client,List<String> paths,boolean allowed,String role){
        for(String path:paths){
            check(node(d.getRoot(),path)!=null,"registered node: "+path);
            check(admitted(d,source,path)==allowed,role+" server admission: "+path);
            check((node(client,path)!=null)==allowed,role+" client command visibility: "+path);
        }
    }
    private static Set<String> suggestions(RootCommandNode<SharedSuggestionProvider> root,String path)throws Exception{
        var client=new CommandDispatcher<>(root);
        return client.getCompletionSuggestions(client.parse(ROOT+path,null)).get().getList().stream()
                .map(com.mojang.brigadier.suggestion.Suggestion::getText).collect(Collectors.toSet());
    }
    private static void matrix(CommandDispatcher<CommandSourceStack> d,CommandSourceStack source,boolean admin,boolean self,boolean exchange,String role)throws Exception{
        var tree=clientTree(d,source);
        group(d,source,tree,SHOP,admin,role);group(d,source,tree,SETTINGS,admin,role);
        group(d,source,tree,RESEARCH,self,role);group(d,source,tree,EXCHANGE,exchange,role);
        group(d,source,tree,PUBLIC,true,role);
        var shop=suggestions(tree,"shop ");
        check(shop.contains("learn")==self&&shop.contains("unlearn")==self&&shop.contains("setprice")==admin
                &&shop.contains("recovery")==admin&&shop.contains("cursor_recovery")==admin,role+" real Tab suggestions");
        if(admin){
            var categories=suggestions(tree,"achievement ");
            check(categories.containsAll(List.of("all","general","realty","shop","mining","exchange","gambling")),role+" achievement category Tab");
            var tiers=suggestions(tree,"achievement all ");
            check(tiers.containsAll(List.of("copper","iron","gold","diamond","netherite")),role+" all tier Tab");
        }
        var crypto=suggestions(tree,"crypto ");
        check(crypto.contains("give")==exchange&&crypto.contains("inspect")==exchange&&crypto.contains("transfer"),role+" crypto Tab suggestions");
    }
    private static void rejected(CommandDispatcher<CommandSourceStack> d,CommandSourceStack source,String command)throws Exception{
        try{d.execute(ROOT+command,source.withSuppressedOutput());throw new AssertionError("Unauthorized command executed: "+command);}
        catch(CommandSyntaxException expected){checks++;}
    }
    private static boolean executable(CommandDispatcher<CommandSourceStack> d,CommandSourceStack source,String command){
        var parsed=d.parse(ROOT+command,source);
        return !parsed.getReader().canRead()&&parsed.getContext().getCommand()!=null;
    }
    private static void noRedirects(CommandNode<?> node){
        check(node.getRedirect()==null,"unexpected command alias/redirect: "+node.getName());
        for(var child:node.getChildren())noRedirects(child);
    }
    private static final class HelpSink implements CommandSource{
        String key;
        public void sendSystemMessage(Component msg){key=msg.getContents() instanceof TranslatableContents t?t.getKey():null;}
        public boolean acceptsSuccess(){return true;} public boolean acceptsFailure(){return true;} public boolean shouldInformAdmins(){return false;}
    }

    private static void identityChecks(CommandDispatcher<CommandSourceStack> dispatcher,MinecraftServer server,ServerPlayer authorized,ServerPlayer other)throws Exception{
        var impersonated=source(authorized.commandSource(),other,server,4);
        check(!admitted(dispatcher,impersonated,"shop learn")&&!admitted(dispatcher,impersonated,"shop unlearn"),"execute as other profile cannot learn/unlearn");
        check(!admitted(dispatcher,impersonated,"crypto give"),"execute as other profile cannot administer exchange");
        var syntheticNonOp=source(other.commandSource(),other,server,4);
        check(!admitted(dispatcher,syntheticNonOp,"crypto give"),"permission-shaped non-op cannot administer exchange");
        var external=source(CommandSource.NULL,null,server,4);
        check(!admitted(dispatcher,external,"crypto give")&&!admitted(dispatcher,external,"shop learn"),"foreign source cannot administer exchange or research");
    }
    private static void callbackDenials(CommandDispatcher<CommandSourceStack> dispatcher,CommandSourceStack cheats,CommandSourceStack survival)throws Exception{
        // Execution checks survive invocation of an already parsed callback under a changed source.
        for(String command:List.of("shop learn *","shop unlearn *","shop setprice minecraft:stone 1","dumpmissingusdt","settings live_crypto off","settings mining off","settings mining payout_multiplier reset","settings realty off","settings achievements off","achievement exchange netherite TestPlayer","achievement shop copper","achievement all","achievement all iron","achievement all iron TestPlayer","achievement all TestPlayer","gambling set minlimit 1","crypto inspect TestPlayer","crypto give TestPlayer USDT 1","crypto limit BTC 1")){
            var parsed=dispatcher.parse(ROOT+command,cheats);var context=parsed.getContext().build(ROOT+command).copyFor(survival.withSuppressedOutput());
            try{check(context.getCommand().run(context)==0,"callback denies changed permission: "+command);}
            catch(CommandSyntaxException expected){checks++;}
        }
        check(AchievementProgress.grant(survival.withSuppressedOutput(),null,null,null)==0,"single grant rejects before resolving target");
        check(AchievementProgress.grantAll(survival.withSuppressedOutput(),null,null)==0,"all grant rejects before resolving target");
        check(ShopRecovery.inspect(survival.withSuppressedOutput(),null)==0,"shop recovery itself checks permission before accessing any player data");
    }
    public static void main(String[] args)throws Exception{run(false);}
    static void run(boolean integratedChecks)throws Exception{
        checks=0;
        PortVanillaFixtures.ensureBootstrapped();
        // Use the real server config with an in-memory backing so GUI permission remains exactly configured.
        Class.forName("com.sss.gambling.GamblingConfig");
        if(UnifiedConfig.serverSpec()==null||!UnifiedConfig.serverSpec().isLoaded())throw new AssertionError("Real loaded mod config required");
        var publicField=Class.forName("com.sss.gambling.GamblingConfig").getDeclaredField("PUBLIC_GUI");publicField.setAccessible(true);
        var publicGui=(net.neoforged.neoforge.common.ModConfigSpec.BooleanValue)publicField.get(null);boolean originalPublicGui=publicGui.get();publicGui.set(false);
        var build=CommandBuildContext.simple(PortVanillaFixtures.lookup(),FeatureFlags.DEFAULT_FLAGS);
        var dispatcher=new CommandDispatcher<CommandSourceStack>();
        CryptoEconomyCommands.register(new RegisterCommandsEvent(dispatcher,Commands.CommandSelection.ALL,build));
        check(dispatcher.getRoot().getChildren().size()==1&&dispatcher.getRoot().getChild("crypto_economy")!=null,"single public root; no hidden administrative alias");
        noRedirects(dispatcher.getRoot());
        var temp=Files.createTempDirectory("eco-command-permissions-");
        var ownerProfile=new GameProfile(UUID.randomUUID(),"TestOwner");
        try{
            if(integratedChecks){
            var offline=server(true,false,ownerProfile,temp.resolve("owner-off.json"));
            var owner=player(offline,ownerProfile);var survival=nativeSource(offline,owner,0);
            check(offline.isSingleplayerOwner(new NameAndId(ownerProfile))&&!offline.getPlayerList().isOp(new NameAndId(ownerProfile)),"real integrated owner without cheats");
            matrix(dispatcher,survival,false,false,false,"integrated owner cheats off");
            for(String command:ACTIONS)rejected(dispatcher,survival,command);
            check(node(clientTree(dispatcher,survival),"gui")==null,"default GUI command still private");
            publicGui.set(true);
            check(node(clientTree(dispatcher,survival),"gui")!=null,"public GUI config still works");
            check(node(clientTree(dispatcher,survival),"shop learn")==null,"public GUI never grants research privilege");
            publicGui.set(false);
            var online=server(true,true,ownerProfile,temp.resolve("owner-on.json"));
            var ownerOn=player(online,ownerProfile);var cheats=nativeSource(online,ownerOn,4);
            matrix(dispatcher,cheats,true,true,true,"integrated owner cheats on");
            for(String command:ACTIONS)check(executable(dispatcher,cheats,command),"authorized command parses: "+command);
                var other=player(online,new GameProfile(UUID.randomUUID(),"OtherPlayer"));
                identityChecks(dispatcher,online,ownerOn,other);
                callbackDenials(dispatcher,cheats,survival);
            }else{
            var dedicated=server(false,false,null,temp.resolve("dedicated.json"));
            ServerPlayer ordinary=null,op=null;
            CommandSourceStack survival=null,cheats=null;
            for(int level:new int[]{0,1,2,3,4}){
                var profile=new GameProfile(UUID.randomUUID(),"TestOp"+level);
                if(level>0)dedicated.getPlayerList().getOps().add(new ServerOpListEntry(new NameAndId(profile),LevelBasedPermissionSet.forLevel(PermissionLevel.byId(level)),false));
                var p=player(dedicated,profile);var src=nativeSource(dedicated,p,level);
                matrix(dispatcher,src,level>=2,level>=2,level>=2,"dedicated player level "+level);
                if(level<2)for(String command:ACTIONS)rejected(dispatcher,src,command);
                else for(String command:ACTIONS)check(executable(dispatcher,src,command),"authorized command parses at level "+level+": "+command);
                if(level==0){ordinary=p;survival=src;}
                if(level==4){op=p;cheats=src;}
            }
            for(int level:new int[]{0,1,2,3,4}){
                var console=source(dedicated,null,dedicated,level);
                matrix(dispatcher,console,level>=2,false,level>=4,"server console level "+level);
                var rcon=source(new RconConsoleSource(dedicated),null,dedicated,level);
                matrix(dispatcher,rcon,level>=2,false,level>=4,"RCON level "+level);
            }
            identityChecks(dispatcher,dedicated,op,ordinary);
            callbackDenials(dispatcher,cheats,survival);
            check(node(clientTree(dispatcher,survival),"gui")==null,"default GUI command still private");
            publicGui.set(true);
            check(node(clientTree(dispatcher,survival),"gui")!=null,"public GUI config still works");
            check(node(clientTree(dispatcher,survival),"shop learn")==null,"public GUI never grants research privilege");
            publicGui.set(false);
            var help=new HelpSink();dispatcher.execute(ROOT+"settings",source(help,null,dedicated,0));
            check("crypto_economy.command.settings_public".equals(help.key),"ordinary help does not advertise an admin command");
            dispatcher.execute(ROOT+"settings",source(help,null,dedicated,2));
            check("crypto_economy.command.settings".equals(help.key),"operator help preserved");
            }
        }finally{
            publicGui.set(originalPublicGui);
            for(String filename:List.of("owner-off.json","owner-on.json","dedicated.json"))Files.deleteIfExists(temp.resolve(filename));
            Files.deleteIfExists(temp);
        }
        System.out.println("CommandPermissionsTest PASS: "+checks+" checks; "+(integratedChecks?"native integrated owner cheats on/off":"dedicated OP levels 0..4, console/RCON")+", actual filtered tree/Tab, denied execution.");
    }
}
