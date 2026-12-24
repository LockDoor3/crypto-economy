package com.sss.cryptoeconomy;

import com.sss.mining.MiningIds;
import com.sss.mining.MiningSaveIds;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public final class GpuResearchProgressionTest {
    public static void main(String[] args){
        String[] tier={"rtx_2060_super","rtx_3060_ti","rtx_3090_ti","rtx_4090","rtx_5090","cmp_170hx"};
        String[] old={"rtx_2060_ti","rtx_4090_ti","rtx_5090_ti"};
        String[] renamed={tier[0],tier[3],tier[4]};
        for(int i=0;i<tier.length;i++){
            String predecessor=MiningIds.gpuPrerequisitePath(tier[i]);
            check(i==0?predecessor==null:tier[i-1].equals(predecessor),"each new tier uses exactly the prior card");
            check(GpuShopPolicy.researchUnits(tier[i])==4,"original study pricing multiplier preserved");
        }
        var price=java.math.BigInteger.valueOf(75_000);
        var fixedFee=java.math.BigInteger.valueOf(100_000);
        check(GpuShopPolicy.researchFee(tier[0],price,1).equals(fixedFee)
                &&GpuShopPolicy.researchFee(old[0],java.math.BigInteger.valueOf(150_000),1).equals(fixedFee),
                "RTX 2060 Super research fixed at 1000 USDT independently of sale price");
        for(int i=1;i<tier.length;i++)check(GpuShopPolicy.researchFee(tier[i],price,1).equals(price.multiply(java.math.BigInteger.valueOf(4))),
                "later GPU research remains proportional");
        check(GpuShopPolicy.researchFee("gpu_module_170hx",price,1).equals(price.multiply(java.math.BigInteger.valueOf(5)))
                &&GpuShopPolicy.researchFee("ordinary_item",price,1)==null
                &&GpuShopPolicy.researchFee(tier[0],java.math.BigInteger.ZERO,1).signum()==0,"cassette and non-GPU rules; no invalid price study");
        check(GpuShopPolicy.researchUnits("gpu_module_170hx")==5&&"cmp_170hx".equals(MiningIds.gpuPrerequisitePath("gpu_module_170hx"))&&!MiningIds.gpuPath("gpu_module_170hx"),
                "cassette requires the final CMP GPU tier, without changing its own price or item type");
        for(int i=0;i<old.length;i++){
            String current=CryptoEconomy.ID+":"+renamed[i];
            var aliases=List.of(CryptoEconomy.ID+":"+old[i],"project_mining:"+old[i]);
            CompoundTag forge=new CompoundTag(),persistent=new CompoundTag(),learned=new CompoundTag();
            for(String alias:aliases){
                check(MiningIds.canonicalSavedItemId(alias).equals(current),"both old namespaces map to current ID");
                CompoundTag stack=new CompoundTag();stack.putString("id",alias);stack.putByte("Count",(byte)1);
                var state=new CompoundTag();state.putLong("Work",123L);stack.put("tag",state);
                var fixed=MiningSaveIds.item(stack);
                check(fixed.getStringOr("id", "").equals(current)&&fixed.getByteOr("Count", (byte)0)==1
                        &&fixed.getCompoundOrEmpty("tag").getLongOr("Work", 0L)==123&&stack.getStringOr("id", "").equals(alias),
                        "migration preserves item count and wear without changing the source tag");
                learned.putBoolean(alias,true);
            }
            persistent.put(CryptoEconomy.ID+"_studied_items",learned);
            forge.put(Player.PERSISTED_NBT_TAG,persistent);
            check(ShopResearch.missingMaterialIds(forge,List.of(Identifier.parse(current))).count()==0,
                    "an already studied old GPU counts as the new ID");
            check(ShopResearch.revokeIds(forge,current)==1&&ShopResearch.revokeIds(forge,current)==0,
                    "unlearn removes both historical aliases once");
        }
        check(MiningIds.canonicalSavedItemId("other:rtx_4090_ti").equals("other:rtx_4090_ti"),
                "no rewrites in unrelated namespaces");
        System.out.println("Six GPU prerequisites, three historical IDs, wear and saved knowledge checked.");
    }
    private static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
}
