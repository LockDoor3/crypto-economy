package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

public final class ShopQuickMovesTest {
    private static int cases;
    private static void ok(boolean result,String name){if(!result)throw new AssertionError(name);cases++;}
    public static void main(String[] args)throws Exception{
        // Reuse the repository's isolated 26.3 registry fixture; this is not a game client launch.
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,Items.STONE,Items.DIRT,Items.DIAMOND_SWORD,Items.BEDROCK);
        PortVanillaFixtures.useRegistryLookup(lookup);
        var queue=new ShopQuickMoves();
        ItemStack[] slots=new ItemStack[36];Arrays.fill(slots,ItemStack.EMPTY);
        slots[0]=new ItemStack(Items.STONE,64);
        slots[1]=new ItemStack(Items.DIRT,11);
        slots[2]=new ItemStack(Items.DIAMOND_SWORD);slots[2].enchant(PortVanillaFixtures.enchant(Enchantments.SHARPNESS),3);
        slots[3]=new ItemStack(Items.DIAMOND_SWORD);slots[3].setDamageValue(1);
        slots[4]=new ItemStack(Items.BEDROCK);
        slots[5]=new ItemStack(Items.STONE,32);
        slots[6]=new ItemStack(Items.STONE,16);
        IntFunction<ItemStack> at=i->slots[i];
        Predicate<ItemStack> eligible=s->(s.is(Items.STONE)||s.is(Items.DIRT)||s.is(Items.DIAMOND_SWORD))
                &&ShopSaleEligibility.matches(s,new ItemStack(s.getItem()));
        BigInteger unit=BigInteger.TEN;
        long now=1;
        ok(!queue.observe(4,5,now,at,eligible),"arbitrary stale state");
        ok(!queue.observe(5,5,now,at,eligible),"not yet published");
        queue.publish(5,at);
        slots[2].enchant(PortVanillaFixtures.enchant(Enchantments.MENDING),1); // same offer and count, value metadata changed before first click
        ok(!queue.publishedMatches(5,2,slots[2]),"unsynchronized same-offer changed enchantment is rejected");
        ok(queue.observe(5,5,now,at,eligible),"actual observed inventory");
        ok(!queue.enqueue(2,1,2,1,unit,slots[2],now),"changed enchantment cannot enter old observation");
        queue.clear();
        queue.publish(5,at);
        ok(queue.observe(5,5,now,at,eligible),"resynchronized exact inventory");
        ok(queue.enqueue(0,1,0,64,unit,slots[0],now),"ordinary stack");
        ok(!queue.enqueue(0,2,0,64,unit,slots[0],now),"repeated quick move");
        ok(!queue.enqueue(1,2,1,12,unit,slots[1],now),"forged count");
        ok(!queue.enqueue(3,2,2,1,unit,slots[3],now),"damaged item");
        ok(!queue.enqueue(4,2,3,1,unit,slots[4],now),"unpriced item");
        ok(!queue.enqueue(1,2,1,11,BigInteger.ZERO,slots[1],now),"nonpositive price");
        ok(!queue.enqueue(36,2,1,11,unit,slots[1],now),"outside inventory");
        var first=queue.take(now,at);
        ok(first.index()==0&&first.expected().getCount()==64&&first.unit().equals(unit),"first exact request");
        ok(slots[0].getCount()==64,"intent doesn't alter server item");
        slots[0]=ItemStack.EMPTY; // stand-in for the real durable reservation which owns all mutations
        ok(!queue.observe(5,6,now+1,at,eligible),"unrelated state change not authorized");
        queue.publish(6,at);
        queue.ownReservationBroadcast(6);
        ok(queue.observe(5,6,now+1,at,eligible),"known state still allows OTHER exact stacks after own sale");
        ok(queue.enqueue(1,2,1,11,unit,slots[1],now),"mixed item visited during pending sale");
        ok(queue.enqueue(2,3,2,1,unit,slots[2],now),"intact enchanted item");
        ok(!queue.enqueue(0,4,0,64,unit,slots[0],now),"sale replay");
        ok(queue.enqueue(5,4,0,32,unit,slots[5],now),"queued item");
        slots[5]=slots[5].copy();
        slots[6].setCount(15);
        queue.prune(now+2,at);
        slots[6].setCount(16);
        ok(!queue.enqueue(6,5,0,16,unit,slots[6],now),"changed slot never returns to same old observation");
        ok(queue.take(now+3,at).index()==1,"FIFO separate settlement");
        var enchanted=queue.take(now+4,at);
        ok(enchanted.index()==2&&ItemStack.matches(enchanted.expected(),slots[2]),"exact enchantment retained");
        ok(queue.take(now+5,at)==null,"identical-looking replacement removed");
        ok(queue.takeDiscarded()&&!queue.takeDiscarded(),"discarded request feedback is one-shot");
        ok(!queue.observe(5,6,now+ShopQuickMoves.TTL_NS+1,at,eligible),"expired old state");
        queue.publish(6,at);
        ok(queue.observe(6,6,now+ShopQuickMoves.TTL_NS+2,at,eligible),"fresh observed state");
        ok(queue.enqueue(6,6,0,16,unit,slots[6],now+ShopQuickMoves.TTL_NS+2),"explicit fresh intent");
        queue.clear();
        ok(queue.take(now+ShopQuickMoves.TTL_NS+3,at)==null,"menu or cursor cancellation leaves no deferred sale");
        ok(!queue.observe(6,7,now+ShopQuickMoves.TTL_NS+4,at,eligible),"cancelled state cannot authorize stale request");

        batchCases();
        ownStateCases();

        // Verify the exact entry point and the unchanged server-owned final transaction route.
        Path source=Path.of("src/main/java/com/sss/cryptoeconomy");
        String screen=Files.readString(source.resolve("LaptopShopScreen.java"));
        String menu=Files.readString(source.resolve("LaptopMenu.java"));
        ok(screen.contains("protected void slotClicked(Slot slot,int slotId,int button,ContainerInput type)")
                &&screen.contains("if(!quickInventoryClick(slot,slotId,type))super.slotClicked"),"native slot hook");
        ok(menu.contains("ShopDeposit.hasPending(viewer)||lastAcceptedTick==viewer.tickCount")
                &&menu.contains("deposit.sellInventory(chosen.copyWithCount(total)"),"serialized native receipt route");
        ok(menu.contains("!getCarried().isEmpty()")&&menu.contains("quickInventorySales.clear();"),"empty cursor and cancellation");
        ok(menu.contains("quickInventorySales.publish(getStateId(),this::inventoryAt)")
                &&menu.contains("!quickUpdatesSuppressed"),"published states, never unsynchronized capture");
        ok(menu.contains("boolean noOpQuick=")&&menu.contains("if(observe&&!noOpQuick)"),"non-selling vanilla no-op doesn't silently cancel queued sales");
        ok(menu.contains("quickInventorySales.takeCompatible(request,now,this::inventoryAt,maxCount-total")
                &&menu.contains("selected.put(slots.get(next.index()),next.expected())")
                &&menu.contains("unit.multiply(BigInteger.valueOf(total)),anchor.origin,")
                &&menu.contains("if(selected.containsKey(other))continue;"),"batch routes only admitted slots to the existing escrow and excludes them from sweep");
        System.out.println("Shop native quick moves: "+cases+" checks passed.");
    }

    private static void batchCases(){
        var queue=new ShopQuickMoves();
        ItemStack[] slots=new ItemStack[36];
        for(int i=0;i<36;i++)slots[i]=new ItemStack(Items.STONE,64);
        IntFunction<ItemStack> at=i->slots[i];
        Predicate<ItemStack> eligible=s->!s.isEmpty();
        BigInteger unit=BigInteger.TEN;
        long now=10;
        queue.publish(10,at);
        ok(queue.observe(10,10,now,at,eligible),"publish batch inventory");
        ok(queue.enqueue(0,1,0,64,unit,slots[0],now),"admit first drag slot");
        var first=queue.take(now,at);
        ok(queue.takeCompatible(first,now,at,36*127-64,r->true)==null,"first click does not wait or infer 35 unclicked stacks");
        slots[0]=ItemStack.EMPTY;
        queue.publish(11,at);queue.ownReservationBroadcast(11);
        ok(queue.observe(10,11,now+1,at,eligible),"settling first sale retains valid old observation");
        for(int i=1;i<36;i++)
            ok(queue.enqueue(i,i+1,0,64,unit,slots[i],now+1),"explicit drag intent "+i);
        var head=queue.take(now+2,at);
        int total=head.expected().getCount(),groups=1;
        ShopQuickMoves.Request next;
        while((next=queue.takeCompatible(head,now+2,at,36*127-total,r->true))!=null){
            ok(next.index()==groups+1&&next.unchanged(slots[next.index()]),"exact FIFO batch slot "+next.index());
            total+=next.expected().getCount();groups++;
        }
        ok(groups==35&&total==35*64&&!queue.hasRequests(),"35 admitted stacks form one batch, exact quantity and no extras");
        ok(unit.multiply(BigInteger.valueOf(total)).add(unit.multiply(BigInteger.valueOf(first.expected().getCount())))
                .equals(unit.multiply(BigInteger.valueOf(36*64))),"first + batch credits exact per-item total");
        for(int i=1;i<36;i++)ok(slots[i].getCount()==64,"queue never removes inventory "+i);

        queue.clear();
        Arrays.fill(slots,ItemStack.EMPTY);
        slots[0]=new ItemStack(Items.STONE,10);
        slots[1]=new ItemStack(Items.STONE,20);
        slots[2]=new ItemStack(Items.DIRT,30);
        slots[3]=new ItemStack(Items.STONE,40);
        slots[4]=new ItemStack(Items.STONE,50);
        slots[4].set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("variant"));
        slots[5]=new ItemStack(Items.STONE,60);
        slots[6]=new ItemStack(Items.STONE,64);
        queue.publish(12,at);ok(queue.observe(12,12,now,at,eligible),"publish mixed inventory");
        for(int i=0;i<7;i++)
            ok(queue.enqueue(i,i+1,i==2?1:0,slots[i].getCount(),i==6?unit.add(BigInteger.ONE):unit,slots[i],now),"admit mixed explicit request "+i);
        head=queue.take(now,at);
        ok(queue.takeCompatible(head,now,at,19,r->true)==null,"count cap does not consume request");
        ok(queue.takeCompatible(head,now,at,20,r->false)==null,"live eligibility refusal does not consume request");
        ok(queue.takeCompatible(head,now,at,20,r->true).index()==1,"same raw identity and terms merge");
        ok(queue.takeCompatible(head,now,at,999,r->true)==null,"mixed item stops FIFO batch");
        ok(queue.take(now,at).index()==2,"different item stays next");
        head=queue.take(now,at);
        ok(head.index()==3&&queue.takeCompatible(head,now,at,999,r->true)==null,"same item but distinct exact component variant rejected for batching");
        ok(queue.take(now,at).index()==4,"variant remains distinct");
        head=queue.take(now,at);
        ok(head.index()==5&&queue.takeCompatible(head,now,at,999,r->true)==null,"different unit price never merged");
        ok(queue.take(now,at).index()==6,"different price remains distinct");
    }

    private static void ownStateCases(){
        var queue=new ShopQuickMoves();
        ItemStack[] slots=new ItemStack[36];Arrays.fill(slots,ItemStack.EMPTY);
        for(int i=0;i<5;i++)slots[i]=new ItemStack(Items.STONE,64);
        IntFunction<ItemStack> at=i->slots[i];
        Predicate<ItemStack> eligible=s->!s.isEmpty();
        BigInteger unit=BigInteger.ONE;
        long now=10;
        queue.publish(20,at);ok(queue.observe(20,20,now,at,eligible),"base state");
        ok(queue.enqueue(0,1,0,64,unit,slots[0],now),"admit first state request");
        queue.take(now,at);slots[0]=ItemStack.EMPTY;
        queue.publish(21,at);queue.ownReservationBroadcast(21);
        ok(queue.enqueue(1,2,0,64,unit,slots[1],now),"admit next state request");
        queue.take(now,at);slots[1]=ItemStack.EMPTY;
        queue.publish(22,at);queue.ownReservationBroadcast(22);
        ok(queue.observe(21,22,now+1,at,eligible),"intermediate actual own-published state remains valid");
        ok(!queue.observe(19,22,now+1,at,eligible),"arbitrary stale state still denied");
        slots[2]=slots[2].copy();queue.prune(now+2,at);
        ok(!queue.enqueue(2,3,0,64,unit,slots[2],now+2),"equal-looking replacement still denied for old state");
        ok(queue.enqueue(3,3,0,64,unit,slots[3],now+2),"unchanged original admitted via own state");
        ok(!queue.enqueue(3,4,0,64,unit,slots[3],now+2),"old-state replay not admitted");
        ok(!queue.observe(21,23,now+3,at,eligible),"unrelated state advance still denied");
        queue.prune(now+ShopQuickMoves.TTL_NS+3,at);
        ok(queue.takeDiscarded()&&!queue.hasRequests(),"expired admitted requests still dropped");
        ok(!queue.observe(21,22,now+ShopQuickMoves.TTL_NS+4,at,eligible),"expired intermediate state denied");
        queue.clear();
        ok(!queue.observe(21,22,now+ShopQuickMoves.TTL_NS+5,at,eligible),"cleared gesture cannot authorize old state");
    }
}
