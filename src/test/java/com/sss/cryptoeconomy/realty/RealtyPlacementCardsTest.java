package com.sss.cryptoeconomy.realty;

import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;

public final class RealtyPlacementCardsTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        for(int w=136;w<=194;w++)for(int h=190;h<=640;h++){
            var layout=RealtyPanelLayout.forHeight(h);
            int top=layout.panelTop(h);
            var name=layout.infoCard(20,top,w,0);
            check(name.x()-20==20+w-name.x()-name.width(),"symmetric outer padding");
            check(top+RealtyPanelLayout.TITLE_Y+9<name.y(),"unframed title is separate");
            var previous=name;
            for(int i=1;i<=3;i++){
                var cell=layout.infoCard(20,top,w,i);
                check(cell.x()==name.x()&&cell.width()==name.width()&&cell.height()==name.height(),"full width and uniform height");
                check(cell.y()==previous.y()+previous.height()+RealtyPanelLayout.CARD_GAP,"even vertical gap");
                previous=cell;
            }
            var a=layout.infoCard(20,top,w,4);var b=layout.infoCard(20,top,w,5);
            check(a.x()==name.x()&&b.x()+b.width()==name.x()+name.width(),"aligned split edges");
            check(a.y()==b.y()&&a.height()==name.height()&&b.height()==name.height()
                    &&Math.abs(a.width()-b.width())<=1,"equal separate removal and replacement cards");
            check(a.y()-previous.y()-previous.height()==b.x()-a.x()-a.width(),"matching gaps");
            check(a.y()+a.height()<top+layout.moveTop(),"no overlap with camera controls");
            for(int i=0;i<9;i++){
                var move=layout.moveCell(20,top,w,i);
                check(move.x()>=20&&move.x()+move.width()<=20+w&&move.height()>=9,"movement cells stay in bounds");
                check(move.y()+move.height()<top+layout.actionsTop(),"movement and footer do not overlap");
            }
            check(top+layout.height()<h,"panel fits viewport");
            check((layout.row(1)==layout.row(2))==layout.compact(),"compact replacement toggles share a row");
            check(layout.row(3)>=layout.row(2)+layout.buttonHeight()+layout.gap(),"free space before build");
            check(Math.max(layout.row(3),layout.row(4))+layout.buttonHeight()==layout.height()-7,"equal footer inset");
        }
        SharedConstants.tryDetectVersion();
        var bootstrapped=Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var air=Blocks.AIR.defaultBlockState();
        var stone=Blocks.STONE.defaultBlockState();
        var dirt=Blocks.DIRT.defaultBlockState();
        var loose=List.of(new RealtyQuote.SiteCell(BlockPos.ZERO,air,stone),
                new RealtyQuote.SiteCell(BlockPos.ZERO.east(),dirt,stone),
                new RealtyQuote.SiteCell(BlockPos.ZERO.north(),dirt,air));
        var packed=new RealtyLargePreflight.Cells(BlockPos.ZERO);
        for(var s:loose)packed.append(RealtyLargePreflight.relativeKey(s.pos(),BlockPos.ZERO),s.before(),s.after());
        for(var source:List.of(loose,packed)){
            var quote=new RealtyQuote.Quote(7,15,3,List.of(),20,1,source,0,Set.of());
            check(quote.placementCount()==2&&quote.cleared()==1&&quote.replacedSolids()==1,"same counts in small and packed plans");
            check(RealtyBuildPace.previewSeconds(quote.blocks(),RealtySpeed.SLOW)==1,"clearing already included in operations");
        }
        check(RealtyBuildPace.previewSeconds(201,RealtySpeed.VERY_FAST)==2,"second burst");
        check(RealtyBuildPace.previewSeconds(200,RealtySpeed.VERY_FAST)==1,"exact burst");
        check(RealtyBuildPace.previewSeconds(21,RealtySpeed.NORMAL)==3,"ordinary speed");
        check(RealtyBuildPace.previewSeconds(51,RealtySpeed.FAST)==2,"fast speed");
        check(RealtyBuildPace.previewSeconds(1,RealtySpeed.INSTANT)==1,"instant first batch");
        check(RealtyBuildPace.previewSeconds(0,RealtySpeed.SLOW)==0,"no work");
        System.out.println("Six cards, symmetric gaps, small/packed counters and estimates passed.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
