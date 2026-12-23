package com.sss.cryptoeconomy.realty;

import java.util.*;
import java.nio.file.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The real GUI's compact line and detail text, without creating an OS window or using a player save. */
public class RealtyPairedBedReasonTest {
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        net.minecraft.SharedConstants.tryDetectVersion();
        var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();
        var pos=new BlockPos(258,-41,-256);
        var offer=RealtyBuild.displayOffer(pos,Level.OVERWORLD,RealtyLimits.DEFAULT,Vec3.atCenterOf(pos));
        var screen=new RealtyPlacementScreen(null,null,offer,pos,Direction.NORTH);
        var issue=RealtyPlacementScreen.class.getDeclaredMethod("siteIssue",boolean.class);issue.setAccessible(true);
        var f=RealtyPlacementScreen.class.getDeclaredField("site");f.setAccessible(true);
        var ctor=f.getType().getDeclaredConstructors()[0];ctor.setAccessible(true);
        f.set(screen,ctor.newInstance(false,true,new RealtyBuild.Blocker("bed_pair_required",pos,null)));
        var prior=Language.getInstance();
        try{for(String locale:List.of("ru_ru","en_us")){
            Map<String,String> labels=new HashMap<>();
            try(var in=Files.newInputStream(Path.of("src/main/resources/assets/crypto_economy/lang/"+locale+".json"))){Language.loadFromJson(in,labels::put);}
            Language.inject(new Language(){
                public String getOrDefault(String k,String fallback){return labels.getOrDefault(k,fallback);}
                public boolean has(String k){return labels.containsKey(k);}
                public boolean isDefaultRightToLeft(){return false;}
                public FormattedCharSequence getVisualOrder(FormattedText text){return FormattedCharSequence.EMPTY;}
            });
            var compact=((Component)issue.invoke(screen,false)).getString();var detail=((Component)issue.invoke(screen,true)).getString();
            if(!compact.equals(labels.get("crypto_economy.realty.blocker_short_bed_pair_required")) ||
                !detail.startsWith(labels.get("crypto_economy.realty.blocker_bed_pair_required")+"\n") ||
                !detail.contains("-41") || detail.contains("crypto_economy."))throw new AssertionError(locale+": "+compact+" / "+detail);
            System.out.println(locale+": "+compact+" / "+detail.replace('\n',' '));
        }} finally{Language.inject(prior);}
    }
}
