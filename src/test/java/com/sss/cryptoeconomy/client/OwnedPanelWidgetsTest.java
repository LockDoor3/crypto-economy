package com.sss.cryptoeconomy.client;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** No client launch: verifies the real ownership policy and compiled native init hooks. */
public final class OwnedPanelWidgetsTest {
    private static int checks;
    private static void must(boolean pass,String message){if(!pass)throw new AssertionError(message);checks++;}
    // Equal-valued instances intentionally distinguish ownership by reference, not equals.
    private record Entry(String id,OwnedPanelWidgets.Bounds box) {}
    private static OwnedPanelWidgets.Bounds box(int x,int y,int w,int h){return new OwnedPanelWidgets.Bounds(x,y,w,h);}
    private static ClassNode read(String type) throws Exception {
        try(InputStream in=OwnedPanelWidgetsTest.class.getResourceAsStream("/"+type+".class")){
            ClassNode node=new ClassNode();
            new ClassReader(Objects.requireNonNull(in,type)).accept(node,ClassReader.SKIP_DEBUG);
            return node;
        }
    }
    private static MethodNode method(ClassNode node,String name){
        return node.methods.stream().filter(m->m.name.equals(name)).findFirst().orElseThrow();
    }
    private static List<String> calls(MethodNode method){
        var result=new ArrayList<String>();for(var i:method.instructions)
            if(i instanceof MethodInsnNode c)result.add(c.owner+"."+c.name);
        return result;
    }
    public static void main(String[] args)throws Exception{
        var scope=new OwnedPanelWidgets.Tracker<Entry>();
        var panel=box(20,30,300,200);
        var preInside=new Entry("pre",box(20,30,1,1));
        var preOutside=new Entry("pre-outside",box(0,0,20,30));
        var own=new Entry("native",box(35,52,16,16));
        var identical=new Entry("native",box(35,52,16,16));
        var slotListener=new Entry("slot or key/mouse listener",null);
        var hidden=new Entry("hidden widget",null);
        var partly=new Entry("post partial",box(319,229,4,4));
        var outside=new Entry("outside JEI-like widget",box(320,30,20,20));
        var invalid=new Entry("zero-size",box(20,30,0,20));
        scope.begin(List.of(preInside,preOutside));
        scope.finish(List.of(preInside,preOutside,own,slotListener),panel);
        var post=List.of(preInside,preOutside,own,identical,slotListener,hidden,partly,outside,invalid);
        var remove=scope.takeOverlappingForeign(post,Entry::box);
        must(remove.size()==3,"only overlapping visible foreign controls");
        must(remove.get(0)==preInside&&remove.get(1)==identical&&remove.get(2)==partly,"pre/post injection and identity ownership");
        must(own.equals(identical)&&own!=identical,"fixture distinguishes identity and equals");
        must(post.size()==9,"policy does not mutate live listeners");
        must(scope.takeOverlappingForeign(post,Entry::box).isEmpty(),"only one matching init post");
        // Reinitialization may preserve our existing edit box or create new native controls.
        var next=box(400,200,125,75);
        var newOwn=new Entry("native new",box(405,205,20,20));
        var newForeign=new Entry("foreign resized",box(410,210,10,10));
        scope.begin(List.of(own,preInside));
        scope.finish(List.of(own,preInside,newOwn),next);
        remove=scope.takeOverlappingForeign(List.of(own,preInside,newOwn,newForeign),Entry::box);
        must(remove.size()==1&&remove.get(0)==newForeign,"resize refreshes geometry, reused/new native widgets kept");
        scope.begin(List.of());scope.finish(List.of(),box(0,0,0,0));
        must(scope.takeOverlappingForeign(List.of(newForeign),Entry::box).isEmpty(),"no actual panel means fail open");
        scope.begin(List.of());scope.finish(List.of(),next);
        scope.begin(List.of());
        must(scope.takeOverlappingForeign(List.of(newForeign),Entry::box).isEmpty(),"cancelled/stale init cannot prune later");
        must(!panel.overlaps(box(0,0,20,200))&&!panel.overlaps(box(20,230,20,20)),"touching edges not overlap");
        must(panel.overlaps(box(19,31,2,2)),"one pixel overlap detected");
        must(box(Integer.MAX_VALUE-4,10,10,10).overlaps(box(Integer.MAX_VALUE-1,12,1,1)),"extents use overflow-safe comparison");
        String base="com/sss/cryptoeconomy/client/OwnedPanelWidgets";
        var event=method(read(base),"onInitPost");
        boolean ownerGuard=false;
        for(var i:event.instructions)if(i instanceof TypeInsnNode type&&type.desc.equals(base+"$Owner"))ownerGuard=true;
        must(ownerGuard,"compiled handler is opt-in only");
        var eventCalls=calls(event);
        must(eventCalls.contains(base+"$Tracker.takeOverlappingForeign")
                &&eventCalls.stream().anyMatch(x->x.endsWith(".removeListener")),"remove through native screen init API");
        must(eventCalls.stream().noneMatch(x->x.endsWith(".clearWidgets")||x.contains("Mouse")||x.contains("Inventory")),"no broad input or inventory changes");
        must(event.visibleAnnotations!=null&&event.visibleAnnotations.stream().anyMatch(a->a.desc.endsWith("/SubscribeEvent;")
                &&a.values!=null&&a.values.stream().anyMatch(v->v instanceof String[] e&&e.length==2&&e[1].equals("LOWEST"))),
                "post hook runs after ordinary injectors");
        for(String screen:List.of(
                "com/sss/cryptoeconomy/LaptopScreen","com/sss/cryptoeconomy/LaptopShopScreen",
                "com/sss/cryptoeconomy/MarketInterfaceScreen","com/sss/cryptoeconomy/MiningPayoutScreen",
                "com/sss/mining/RigScreen","com/sss/cryptoeconomy/AchievementScreen",
                "com/sss/cryptoexchange/client/ExchangeScreen","com/sss/gambling/GamblingScreen",
                "com/sss/cryptoeconomy/realty/RealtyCatalogScreen","com/sss/cryptoeconomy/realty/RealtyPlacementScreen",
                "com/sss/cryptoeconomy/realty/RealtyOrdersScreen","com/sss/cryptoeconomy/realty/RealtyAccessScreen",
                "com/sss/cryptoeconomy/realty/RealtyMaterialsScreen","com/sss/cryptoeconomy/realty/RealtyMissingMaterialsScreen")){
            ClassNode cls=read(screen);
            must(cls.interfaces.contains(base+"$Owner"),"explicit owned panel: "+screen);
            var init=method(cls,"init");
            var initCalls=calls(init);
            must(initCalls.contains(base+".begin")&&initCalls.contains(base+".finish")
                    &&!init.tryCatchBlocks.isEmpty(),"capture refreshed on native init and early-exit paths: "+screen);
        }
        System.out.println("Owned panel/widget isolation: "+checks+" identity, bounds, lifecycle and compiled-screen checks.");
    }
}
