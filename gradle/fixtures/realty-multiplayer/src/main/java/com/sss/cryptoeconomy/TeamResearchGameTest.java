package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.ShopWallet;
import java.math.BigInteger;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;

/** Real disposable server players, native player-file proof, current team access and offline mirror. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class TeamResearchGameTest {
    private static final UUID NONE=new UUID(0,0);
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static String apply(ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean enabled){
        var server=actor.server;
        if(command==TeamData.Command.INVITE&&TeamData.team(server,actor.getUUID())==null)
            return TeamData.apply(server,actor,TeamData.Command.CREATE_INVITE,subject,invitation,TeamData.revision(server),true,false);
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),enabled);
    }
    private static boolean personally(ServerPlayer p,String id){
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(CryptoEconomy.ID+"_studied_items").getBoolean(id);
    }

    @GameTest(template="empty",batch="teams_nativesharedresearch",timeoutTicks=400)
    public static void nativeSharedResearch(GameTestHelper h)throws Exception{
        var alice=TeamFixturePeer.peer(h,"TeamResearchA");
        var bob=TeamFixturePeer.peer(h,"TeamResearchB");
        var server=h.getLevel().getServer();
        var stone=new ItemStack(Items.STONE);
        var dirt=new ItemStack(Items.DIRT);
        must(!ShopResearch.knows(alice,dirt)&&!ShopResearch.knows(bob,stone),"Fresh independent player research");

        // Real item loss and verified native save, prior to membership.
        bob.getInventory().setItem(0,new ItemStack(Items.DIRT,64));
        must(ShopResearch.consume(bob.getInventory(),dirt,64),"Stack study consumes personal items");
        ShopResearch.markPending(bob,dirt);
        ShopResearch.publishStackStudy(bob,dirt,null);
        var persisted=ShopRecovery.readNative(server.getWorldPath(LevelResource.PLAYER_DATA_DIR)
                .resolve(bob.getUUID()+".dat"),32L*1024*1024);
        must(new ShopPurchaseEvidence(bob.registryAccess()).study("minecraft:dirt").slot(0,ItemStack.EMPTY).test(persisted),
                "Verified native stack study and exact consumed slot");
        must(personally(bob,"minecraft:dirt")&&!personally(alice,"minecraft:dirt"),"Existing study remains personal");
        must(ShopResearch.achievementStats(bob).studied()==1,"Personal achievement count before team");

        must("ok".equals(apply(alice,TeamData.Command.INVITE,bob.getUUID(),NONE,false)),"Founder invites online peer");
        var pending=TeamData.invites(server,bob.getUUID(),true);
        must(pending.size()==1&&pending.get(0).sharedResearch()&&!pending.get(0).sharedBalance(),"Research defaults ON, balance defaults OFF");
        must("ok".equals(apply(bob,TeamData.Command.ACCEPT,NONE,pending.get(0).id(),false)),"Peer accepts exact invitation");
        must(ShopResearch.knows(alice,dirt)&&ShopResearch.knowsMaterial(alice,Items.DIRT),"Existing proved research becomes accessible");
        must(!personally(alice,"minecraft:dirt")&&ShopResearch.achievementStats(alice).studied()==0,"No borrowed research recorded as personal achievement");
        must(ShopResearch.missingMaterials(alice,Set.of(Items.DIRT,Items.STONE)).count()==1,"Construction uses shared eligibility");

        // Paid study is deliberately provisional until the exact player-file proof is sealed and committed.
        var fee=BigInteger.valueOf(100);
        must(GameWallet.change(server,alice.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(1000)),"Fund personal study balance");
        var session=UUID.randomUUID();
        var receipt=ShopWallet.studyReceipt(alice.getUUID(),session,1);
        alice.getInventory().setItem(0,stone.copy());
        must(ShopRecovery.begin(alice,receipt,ShopRecovery.Kind.STUDY,fee,"minecraft:stone",1),"Begin paid research checkpoint");
        must(ShopWallet.studyDebitOnceAsync(server,alice.getUUID(),session,1,fee).join()==ShopWallet.MarketDebit.NEW,"Protected debit succeeds");
        must(ShopResearch.consume(alice.getInventory(),stone,1),"Paid study consumes exact source");
        ShopResearch.markPending(alice,stone);
        must(!ShopResearch.knows(bob,stone),"Unsealed study not borrowed");
        must(!ShopResearch.knows(alice,stone)&&!ShopResearch.knowsMarket(h.getLevel(),alice.getUUID(),stone)&&ShopResearch.missingMaterials(alice,Set.of(Items.STONE)).count()==1,"Unsealed raw flag is not an entitlement even for its owner");
        must(ShopResearch.pending(alice,stone),"Second study cannot charge while proof is pending");
        ShopResearch.publishCommitted(alice);
        must(!ShopResearch.knows(bob,stone),"Pending checkpoint cannot force publication");
        var proof=new ShopPurchaseEvidence(alice.registryAccess()).study("minecraft:stone").slot(0,ItemStack.EMPTY);
        must(ShopRecovery.seal(alice,receipt,proof),"Native saved inventory and persisted study match");
        must(!ShopResearch.knows(bob,stone),"Sealed but not finished study is still not borrowed");
        must(ShopRecovery.finish(alice,receipt)&&ShopRecovery.ready(alice),"Finish verified native paid study");
        ShopResearch.publishCommitted(alice);
        must(ShopResearch.knows(bob,stone)&&ShopResearch.knowsMarket(h.getLevel(),bob.getUUID(),stone),"New research available in shop and market");
        must(GameWallet.balance(server,alice.getUUID()).equals(BigInteger.valueOf(900)),"Debit once, shared research does not charge borrower");
        must(!personally(bob,"minecraft:stone")&&ShopResearch.achievementStats(bob).studied()==1,"Borrower still has own progress only");

        must(!"ok".equals(apply(bob,TeamData.Command.SHARE_RESEARCH,NONE,NONE,false)),"Nonowner cannot toggle");
        must("ok".equals(apply(alice,TeamData.Command.SHARE_RESEARCH,NONE,NONE,false)),"Founder disables shared study");
        must(!ShopResearch.knows(bob,stone)&&!ShopResearch.knows(alice,dirt),"Toggle removes borrowed unlocks immediately");
        must(ShopResearch.knows(bob,dirt)&&ShopResearch.knows(alice,stone),"Both personal unlocks survive disabling");
        must("cooldown".equals(apply(alice,TeamData.Command.SHARE_RESEARCH,NONE,NONE,true)),"Minute blocks early reenable");
        TeamFixturePeer.expireSettingCooldown(server,alice.getUUID(),true);
        must("ok".equals(apply(alice,TeamData.Command.SHARE_RESEARCH,NONE,NONE,true)),"Founder reenables sharing after minute");
        must(ShopResearch.knows(bob,stone)&&ShopResearch.knows(alice,dirt),"Reenable restores dynamic shared access");

        // The departed online owner still owns his account and market interface; entitlement must follow
        // live membership, not a copied set saved on the secondary player's machine.
        // Simulate a crash window: native unlearn has been verified, while an older
        // SavedData mirror still contains the revoked item. First-use offline validation wins.
        var cobble=new ItemStack(Items.COBBLESTONE);
        must(ShopResearch.grant(alice,java.util.List.of(cobble))==1&&ShopResearch.knows(bob,cobble),"Admin grant is shared after verified native save");
        must(ShopResearch.revoke(alice,"minecraft:cobblestone")==1&&!ShopResearch.knows(bob,cobble),"Admin revoke invalidates shared cache");
        server.getPlayerList().remove(alice);
        var mirrorType=Class.forName("com.sss.cryptoeconomy.ShopResearch$MarketUnlocks");
        var getMirror=mirrorType.getDeclaredMethod("get",net.minecraft.server.level.ServerLevel.class);getMirror.setAccessible(true);
        var mirror=getMirror.invoke(null,h.getLevel());
        var verifiedField=mirrorType.getDeclaredField("verifiedPlayers");verifiedField.setAccessible(true);
        var verified=(net.minecraft.nbt.CompoundTag)verifiedField.get(mirror);
        var stale=verified.getCompound(alice.getUUID().toString()).copy();
        stale.putBoolean("minecraft:cobblestone",true);verified.put(alice.getUUID().toString(),stale);
        var validatedField=mirrorType.getDeclaredField("validated");validatedField.setAccessible(true);
        ((Set<?>)validatedField.get(mirror)).remove(alice.getUUID());
        ShopResearch.teamResearchChanged(server);
        must(!ShopResearch.knowsMarket(h.getLevel(),alice.getUUID(),cobble)&&!ShopResearch.knows(bob,cobble),"Stale offline mirror cannot resurrect revoked entitlement");
        must(server.getPlayerList().getPlayer(alice.getUUID())==null,"Owner offline in real player list");
        must(ShopResearch.knowsMarket(h.getLevel(),alice.getUUID(),dirt),"Offline market receives current borrowed research");
        must(ShopResearch.knows(bob,stone),"Online peer borrows the offline owner's verified personal research");
        must("ok".equals(apply(bob,TeamData.Command.LEAVE,NONE,NONE,false)),"Member may leave without founder online");
        must(!ShopResearch.knows(bob,stone)&&!ShopResearch.knowsMarket(h.getLevel(),alice.getUUID(),dirt),"Leave removes both borrowed entitlements, including offline machine");
        must(ShopResearch.knows(bob,dirt)&&ShopResearch.knowsMarket(h.getLevel(),alice.getUUID(),stone),"Both personal entitlements preserved");
        must(!personally(bob,"minecraft:stone"),"Borrower never received a permanent copy");
        var untouched=TeamFixturePeer.peer(h,"TeamResearchC");
        var absentId=UUID.randomUUID();
        must(ShopRecovery.begin(untouched,absentId,ShopRecovery.Kind.STUDY,BigInteger.ONE,"minecraft:dirt",1),"Start an untouched study without debit");
        must(ShopRecovery.abortUntouched(untouched,absentId)&&ShopRecovery.ready(untouched),"Ordinary absent debit and untouched player can abort");
        var disputedId=UUID.randomUUID();
        must(ShopRecovery.begin(untouched,disputedId,ShopRecovery.Kind.STUDY,BigInteger.ONE,"minecraft:stone",1),"Start another study intent without debit");
        ShopResearch.markPending(untouched,stone);
        must(ShopResearch.rawStudy(untouched,"minecraft:stone")&&!ShopResearch.knows(untouched,stone),"Raw provisional bit exists, but not entitlement");
        must(!ShopRecovery.abortUntouched(untouched,disputedId)&&!ShopRecovery.ready(untouched),"Raw study + previous marker + absent debit must remain unresolved");
        h.succeed();
    }
}
