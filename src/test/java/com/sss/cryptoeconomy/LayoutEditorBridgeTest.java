package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.UiEditBridge;
import java.io.InputStream;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** No window or server: test the neutral bridge and mapped client render entry point wiring. */
public final class LayoutEditorBridgeTest {
    private static void check(boolean result,String reason){if(!result)throw new AssertionError(reason);}
    private static ClassNode read(String owner) throws Exception {
        var node=new ClassNode();
        try(InputStream in=LayoutEditorBridgeTest.class.getResourceAsStream("/"+owner+".class")){
            new ClassReader(Objects.requireNonNull(in)).accept(node,0);
        }
        return node;
    }
    private static boolean invokes(String owner,String method,String name) throws Exception{
        for(var m:read(owner).methods)if(m.name.equals(method))
            for(var i:m.instructions)if(i instanceof MethodInsnNode c&&c.owner.equals("com/sss/cryptoeconomy/client/UiEditBridge")&&c.name.equals(name))return true;
        return false;
    }
    public static void main(String[] args) throws Exception {
        check(UiEditBridge.listener==null&&UiEditBridge.previewScreen==null,"production bridge default inactive");
        check(UiEditBridge.box(null,"panel",0,0,10,10)==null,"no graphics access when inactive");
        check(UiEditBridge.namedBox(null,"widget","test",0,0,10,10)==null,"no named capture when inactive");
        check(UiEditBridge.text(null,0,0,10,10,1)==null,"no text measurement/pose when inactive");
        Object owner=new Object();
        UiEditBridge.previewScreen=owner;
        check(UiEditBridge.previewing(owner)&&!UiEditBridge.previewing(new Object()),"preview is screen identity only");
        UiEditBridge.previewScreen=null;
        check(invokes("com/sss/gambling/GamblingScreen","tick","previewing"),"ongoing app-generated tick actions disabled while previewing");
        check(read("com/sss/gambling/GamblingScreen").interfaces.contains("com/sss/cryptoeconomy/client/UiEditBridge$Page"),"gambling preview safety contract");
        check(read("com/sss/cryptoeconomy/realty/RealtyPlacementScreen").interfaces.contains("com/sss/cryptoeconomy/client/UiEditBridge$Page"),"placement camera safety contract");
        check(invokes("com/sss/gambling/GamblingTheme","economyPanel","paintBox"),"real repeatable common panel painter");
        check(invokes("com/sss/cryptoeconomy/LaptopShopScreen","button","namedWidget"),"real named shop control group");
        check(invokes("com/sss/cryptoeconomy/LaptopShopScreen","fitHeight","drawAlignedString"),"real slot-aware text align");
        check(invokes("com/sss/cryptoexchange/client/ExchangeScreen","text","drawString"),"real exchange text");
        check(invokes("com/sss/cryptoeconomy/MiningPayoutScreen","render","drawString")||
              invokes("com/sss/cryptoeconomy/MiningPayoutScreen","renderLabels","drawString"),"real mining-payment text");
        check(UiEditBridge.widget(null,0,0,18,18,true)==null,"icon scope inert outside editor");
        check(UiEditBridge.namedWidget(null,"gear",0,0,18,18,true)==null,"named gear scope inert");
        int[] paints={0};UiEditBridge.paintBox(null,"panel",0,0,30,20,()->paints[0]++);
        check(paints[0]==1,"inactive pure painter runs exactly once");
        // The Back button inserted between theme and gear widgets in 1.2.0 moved the gear's anonymous class to $3.
        check(invokes("com/sss/cryptoeconomy/LaptopThemePicker$3","renderWidget","namedWidget"),"actual icon-only gear rendering");
        check(invokes("com/sss/cryptoeconomy/LaptopThemePicker$1","renderWidget","drawAlignedString"),"actual label slot inside theme widget");
        check(invokes("com/sss/cryptoeconomy/LaptopThemePicker","render","drawAlignedString"),"independent settings heading/theme label");
        check(invokes("com/sss/cryptoeconomy/client/EconomyStyle","headerClose","widget"),"shared close symbol group");
        check(invokes("com/sss/gambling/GamblingTheme","economyWindow","paintBox"),"actual repeatable window painter");
        check(invokes("com/sss/cryptoexchange/client/ExchangeTheme","rounded","paintBox"),"actual repeatable rounded panel");
        System.out.println("LayoutEditorBridgeTest PASS: inactive bridge, identity guard, actual render wiring and preview scope.");
    }
}
