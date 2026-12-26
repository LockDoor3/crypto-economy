package com.sss.cryptoeconomy.realty;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;

public final class RealtyConstructionNoticeTest {
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static TranslatableContents contents(Component message){
        must(message.getContents() instanceof TranslatableContents,"localized message");
        return (TranslatableContents)message.getContents();
    }
    private static void key(Component c,String suffix){
        must(contents(c).getKey().equals("crypto_economy.realty.notice."+suffix),"Expected "+suffix+" got "+contents(c).getKey());
    }
    private static Component arg(Component c,int index,ChatFormatting color){
        var a=contents(c).getArgs()[index];must(a instanceof Component,"component argument required");
        var nested=(Component)a;
        must(nested.getStyle().getColor()!=null&&nested.getStyle().getColor().getValue()==(color==ChatFormatting.YELLOW?0xffff55:0xffffff),
                "Color "+color+" required for "+nested);
        return nested;
    }
    private static void checkPos(Component c,int index,BlockPos pos){
        must(arg(c,index,ChatFormatting.WHITE).getString().equals(pos.toShortString()),"actual coordinates");
    }
    private static void blockName(Component c,int index,net.minecraft.world.level.block.state.BlockState state){
        must(arg(c,index,ChatFormatting.YELLOW).getString().equals(state.getBlock().getName().getString()),"actual block display name");
    }

    private static void locales(List<Component> messages)throws Exception{
        for(String locale:List.of("en_us","ru_ru")){
            try(var in=RealtyConstructionNoticeTest.class.getResourceAsStream("/assets/crypto_economy/lang/"+locale+".json")){
                must(in!=null,"locale "+locale);
                var json=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
                for(var message:messages){
                    var k=contents(message).getKey();
                    must(json.has(k),"missing "+locale+" key "+k);
                    var translated=json.get(k).getAsString();
                    int placeholders=translated.split("%s",-1).length-1;
                    must(placeholders==contents(message).getArgs().length,"placeholder count: "+k);
                    for(var child:message.getSiblings()){
                        var sub=contents(child);must(json.has(sub.getKey()),"missing suffix "+sub.getKey());
                        must(json.get(sub.getKey()).getAsString().split("%s",-1).length-1==sub.getArgs().length,"suffix arguments");
                    }
                }
            }
        }
    }

    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        for(var block:List.of(Blocks.WATER,Blocks.LAVA,Blocks.BUBBLE_COLUMN,Blocks.AIR,Blocks.CHEST,Blocks.BEDROCK,Blocks.STONE,Blocks.DIRT))
            for(var st:block.getStateDefinition().getPossibleStates())st.initCache();
        var pos=new BlockPos(-91,64,123);var below=pos.below();var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var dirt=Blocks.DIRT.defaultBlockState();var chest=Blocks.CHEST.defaultBlockState();var water=Blocks.WATER.defaultBlockState();
        var lava=Blocks.LAVA.defaultBlockState();var messages=new ArrayList<Component>();
        var obstacle=RealtyConstructionNotice.obstruction(pos,air,stone,false);
        key(obstacle,"obstruction");blockName(obstacle,0,stone);checkPos(obstacle,1,pos);messages.add(obstacle);
        for(var s:List.of(chest,Blocks.BEDROCK.defaultBlockState())){
            var protectedBlock=RealtyConstructionNotice.obstruction(pos,air,s,false);
            key(protectedBlock,"protected");blockName(protectedBlock,0,s);checkPos(protectedBlock,1,pos);messages.add(protectedBlock);
        }
        var explicitlyProtected=RealtyConstructionNotice.obstruction(pos,air,stone,true);
        key(explicitlyProtected,"protected");messages.add(explicitlyProtected);
        for(var s:List.of(water,lava)){
            var source=RealtyConstructionNotice.obstruction(pos,air,s,false);
            key(source,"source");blockName(source,0,s);checkPos(source,1,pos);messages.add(source);
            var flow=s.setValue(LiquidBlock.LEVEL,3);
            var flowing=RealtyConstructionNotice.obstruction(pos,air,flow,false);
            key(flowing,"flow_state");checkPos(flowing,0,pos);blockName(flowing,1,flow);messages.add(flowing);
        }
        var absent=RealtyConstructionNotice.obstruction(pos,stone,air,false);
        key(absent,"air");checkPos(absent,0,pos);must(contents(absent).getArgs().length==1,"Air must not be a block to remove");messages.add(absent);
        var changed=RealtyConstructionNotice.obstruction(pos,stone,dirt,false);
        key(changed,"changed");blockName(changed,0,dirt);checkPos(changed,1,pos);blockName(changed,2,stone);messages.add(changed);
        var checkSite=RealtyConstructionNotice.obstruction(pos,stone,stone,false);
        key(checkSite,"check_site");blockName(checkSite,0,stone);checkPos(checkSite,1,pos);messages.add(checkSite);
        var wire=Blocks.REDSTONE_WIRE.defaultBlockState();
        var support=RealtyConstructionNotice.missingSupport(below,wire);
        key(support,"support");blockName(support,0,wire);checkPos(support,1,below);messages.add(support);
        var mobName=net.minecraft.world.entity.EntityType.ZOMBIE.getDescription();
        var living=RealtyConstructionNotice.livingBlocker(mobName,below,pos,0);
        key(living,"wait.living_blocker");
        must(arg(living,0,ChatFormatting.YELLOW).getString().equals(mobName.getString()),"actual localized mob name");
        checkPos(living,1,below);checkPos(living,2,pos);
        must(living.getSiblings().isEmpty(),"single blocker has no count suffix");messages.add(living);
        var several=RealtyConstructionNotice.livingBlocker(Component.literal("TestPlayer"),below,pos,2);
        key(several,"wait.living_blocker");must(arg(several,0,ChatFormatting.YELLOW).getString().equals("TestPlayer"),"actual player nickname");
        checkPos(several,1,below);checkPos(several,2,pos);
        key(several.getSiblings().get(0),"wait.living_others");must(contents(several.getSiblings().get(0)).getArgs().length==1,"additional occupant count");messages.add(several);
        for(var reason:RealtyConstructionNotice.Wait.values()){
            var wait=RealtyConstructionNotice.waiting(reason,pos);
            key(wait,"wait."+reason.key);must(contents(wait).getArgs().length==0,"No invented block in a generic wait");
            must(wait.getSiblings().size()==(reason.position?1:0),"Appropriate coordinates only");
            if(reason.position)checkPos(wait.getSiblings().get(0),0,pos);
            messages.add(wait);
        }
        for(var reason:RealtyConstructionNotice.Abort.values()){
            var abort=RealtyConstructionNotice.aborted(reason,pos,stone);
            key(abort,"abort."+reason.key);must(!abort.getString().toLowerCase(java.util.Locale.ROOT).contains("refund"),"No refund promise before settle");
            checkPos(abort.getSiblings().get(abort.getSiblings().size()-1),0,pos);
            if(reason.target)blockName(abort.getSiblings().get(0),0,stone);
            messages.add(abort);
        }
        var gate=new RealtyConstructionNotice.Gate();
        for(var reason:RealtyConstructionNotice.Wait.values()){
            must(gate.first(4,reason),"first reason shown");
            for(int i=0;i<100;i++)must(!gate.first(4,reason),"same cursor and reason never spams");
        }
        must(gate.first(5,RealtyConstructionNotice.Wait.TERRAIN),"new cursor may notify");
        var livingGate=new RealtyConstructionNotice.Gate();
        must(livingGate.space(4,17,100),"first living blocker");
        for(int i=101;i<160;i++)must(!livingGate.space(4,17,i),"same blocker never spams");
        must(livingGate.space(4,20,160),"different blocker after cooldown");
        must(!livingGate.space(4,21,161),"rapid blocker change suppressed");
        must(livingGate.space(4,21,200),"different blocker after cooldown");
        must(livingGate.space(5,21,201),"new cursor emits fresh blocker location");
        locales(messages);
        System.out.println("PASS: localized notice routes, yellow real block names, white actual/support coordinates, protected/source/air safeguards, bounded per-cursor wait gate and no premature refund claim.");
    }
}
