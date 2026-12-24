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
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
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

        // Verify the exact entry point and the unchanged server-owned final transaction route.
        Path source=Path.of("src/main/java/com/sss/cryptoeconomy");
        String screen=Files.readString(source.resolve("LaptopShopScreen.java"));
        String menu=Files.readString(source.resolve("LaptopMenu.java"));
        ok(screen.contains("protected void slotClicked(Slot slot,int slotId,int button,ClickType type)")
                &&screen.contains("if(!quickInventoryClick(slot,slotId,type))super.slotClicked"),"native slot hook");
        ok(menu.contains("ShopDeposit.hasPending(viewer)||lastAcceptedTick==viewer.tickCount")
                &&menu.contains("deposit.sellInventory(chosen.copy()"),"serialized native receipt route");
        ok(menu.contains("!getCarried().isEmpty()")&&menu.contains("quickInventorySales.clear();"),"empty cursor and cancellation");
        ok(menu.contains("quickInventorySales.publish(getStateId(),this::inventoryAt)")
                &&menu.contains("!quickUpdatesSuppressed"),"published states, never unsynchronized capture");
        ok(menu.contains("boolean noOpQuick=")&&menu.contains("if(observe&&!noOpQuick)"),"non-selling vanilla no-op doesn't silently cancel queued sales");
        System.out.println("Shop native quick moves: "+cases+" checks passed.");
    }
}
