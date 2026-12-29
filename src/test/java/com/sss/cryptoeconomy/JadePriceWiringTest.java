package com.sss.cryptoeconomy;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Checks the compiled optional Jade client path without loading any Jade class or opening Minecraft. */
public final class JadePriceWiringTest {
    private static final String ECO="com/sss/cryptoeconomy/";
    private static final String PICKER="com/sss/gambling/GamblingConfigPicker$ClientOptions";
    private static int checks;
    private static void must(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
        checks++;
    }
    private static MethodNode method(String type,String name) throws Exception {
        try(InputStream in=JadePriceWiringTest.class.getResourceAsStream("/"+type+".class")){
            ClassNode node=new ClassNode();
            new ClassReader(Objects.requireNonNull(in,type)).accept(node,ClassReader.SKIP_DEBUG);
            return node.methods.stream().filter(m->m.name.equals(name)&&(m.access&Opcodes.ACC_BRIDGE)==0).findFirst().orElseThrow();
        }
    }
    private static List<String> calls(MethodNode method){
        var result=new ArrayList<String>();
        for(var i:method.instructions)if(i instanceof MethodInsnNode call)result.add(call.owner+"."+call.name);
        return result;
    }
    private static boolean field(MethodNode method,String owner,String name){
        for(var i:method.instructions)if(i instanceof FieldInsnNode f&&f.owner.equals(owner)&&f.name.equals(name))return true;
        return false;
    }
    private static boolean constant(MethodNode method,Object wanted){
        for(var i:method.instructions)if(i instanceof LdcInsnNode ldc&&Objects.equals(ldc.cst,wanted))return true;
        return false;
    }
    public static void main(String[] args)throws Exception{
        var register=method(ECO+"JadeOwnerPlugin","registerClient");
        must(field(register,ECO+"JadeOwnerPlugin$PriceProvider","INSTANCE"),"price provider is registered on client");
        must(calls(register).stream().anyMatch(c->c.endsWith(".registerBlockComponent")),"native Jade component registration");
        var common=method(ECO+"JadeOwnerPlugin","register");
        must(!field(common,ECO+"JadeOwnerPlugin$PriceProvider","INSTANCE"),"price provider is not a Jade server dependency");
        var provider=method(ECO+"JadeOwnerPlugin$PriceProvider","appendTooltip");
        var calls=calls(provider);
        must(calls.indexOf(ECO+"LaptopClientSettings.jadePricesEnabled")>=0,"Jade toggle is checked");
        must(calls.indexOf(ECO+"LaptopClientSettings.jadePricesEnabled")<calls.indexOf(ECO+"LaptopPriceTooltips.jadeBlockPrice"),
                "toggle precedes price work");
        must(calls.stream().anyMatch(c->c.endsWith(".getPickedResult")),"hover reflects the picked block item");
        must(calls.stream().anyMatch(c->c.endsWith(".getPlayer")),"hover price is local viewer-scoped");
        must(calls.stream().anyMatch(c->c.endsWith(".size"))&&calls.contains("java/lang/Math.min")
                &&calls.stream().anyMatch(c->c.endsWith(".add")),"bounded insertion under title");
        must(calls.stream().noneMatch(c->c.startsWith(ECO+"ShopWire.")),"no per-hover network request");
        var lookup=method(ECO+"LaptopPriceTooltips","jadeBlockPrice");
        var lookupCalls=calls(lookup);
        must(field(lookup,ECO+"LaptopPriceTooltips","connection")&&lookupCalls.stream().anyMatch(c->c.endsWith(".getConnection")),
                "old connection price data cannot display");
        must(field(lookup,"net/minecraft/client/Minecraft","player"),"current viewer required");
        must(field(lookup,ECO+"LaptopPriceTooltips","outside")&&lookupCalls.contains("java/util/Map.get"),
                "constant-time lookup in the existing player snapshot");
        must(lookupCalls.contains(ECO+"LaptopPriceTooltips.price"),"reuse the exact inventory tooltip formatter");
        must(lookupCalls.contains(ECO+"ShopSaleEligibility.damaged")&&lookupCalls.contains(ECO+"MiningEquipmentTrade.blocked"),
                "damaged and disabled items get no positive price");
        must(lookupCalls.stream().noneMatch(c->c.startsWith(ECO+"ShopWire.")||c.startsWith(ECO+"LaptopCatalog.")),
                "no requests, catalog scans or economic mutations from Jade");
        var tick=method(ECO+"LaptopPriceTooltips","onClientTick");
        must(field(tick,ECO+"CryptoEconomy","OUTSIDE_PRICES")
                &&calls(tick).contains(ECO+"LaptopClientSettings.jadePricesEnabled"),"either independent toggle requests the shared snapshot");
        must(calls(tick).stream().filter(c->c.equals(ECO+"ShopWire.requestPrices")).count()==1,"only the existing bounded snapshot request");
        var invalidate=method(ECO+"LaptopPriceTooltips","invalidatePriceSnapshot");
        must(calls(invalidate).contains("java/util/Map.clear")&&field(invalidate,ECO+"LaptopPriceTooltips","requested"),
                "existing price/research invalidation remains effective");
        var availability=method(ECO+"LaptopClientSettings","jadeAvailable");
        must(constant(availability,"jade")&&calls(availability).stream().anyMatch(c->c.endsWith(".isLoaded")),
                "check local loader rather than referencing a Jade class in common settings");
        var enabled=method(ECO+"LaptopClientSettings","jadePricesEnabled");
        must(calls(enabled).contains(ECO+"LaptopClientSettings.jadeAvailable")
                &&field(enabled,ECO+"CryptoEconomy","JADE_PRICES"),"presence and personal preference both required");
        var init=method(ECO+"CryptoEconomy","<clinit>");
        must(constant(init,"showPricesInJade")&&field(init,ECO+"CryptoEconomy","JADE_PRICES"),"separate persistent client configuration");
        var count=method(PICKER,"preferenceCount");
        must(calls(count).contains(ECO+"LaptopClientSettings.jadeAvailable"),"no blank row when absent");
        var scroll=method(PICKER,"maxScroll");
        must(calls(scroll).contains(PICKER+".contentHeight"),"scroll extent tracks optional row");
        var build=method(PICKER,"rebuild");
        boolean guarded=false;
        for(var instruction:build.instructions)if(instruction instanceof MethodInsnNode call
                &&call.owner.equals(ECO+"LaptopClientSettings")&&call.name.equals("jadeAvailable")){
            var next=instruction.getNext();
            while(next!=null&&next.getOpcode()<0)next=next.getNext();
            guarded=next instanceof JumpInsnNode&&next.getOpcode()==Opcodes.IFEQ;
        }
        must(guarded,"the optional preference is behind the same local-Jade guard");
        must(constant(method(PICKER,"name"),"gambling.config.client_jade_prices"),"localized left-side label");
        System.out.println("Jade optional price HUD: "+checks+" compiled wiring checks (no game/client launch).");
    }
}
