package com.sss.cryptoexchange.economy;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.sss.cryptoeconomy.MiningPayoutSettings;
import com.sss.cryptoeconomy.UnifiedConfig;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;

/** A previously queued real ledger operation has to cross the policy gate on the posting thread. */
public final class MiningPayoutToggleReceiptTest {
    public static void main(String[] args)throws Exception{
        MiningPayoutSettings.enabled();var spec=UnifiedConfig.serverBuilder().build();
        var field=UnifiedConfig.class.getDeclaredField("serverSpec");field.setAccessible(true);field.set(null,spec);
        var config=CommentedConfig.inMemory();spec.correct(config);com.sss.cryptoeconomy.PortConfigFixture.bind(spec, config);
        var p=UUID.randomUUID();var file=Files.createTempDirectory("eco-mining-toggle").resolve("ledger.journal");
        var zero=BigDecimal.ZERO;var one=BigDecimal.ONE;
        try(var ledger=new UsdtLedger(file)){
            MiningWallet.Posting queued=()->ledger.miningCredit(p,MarketAsset.BTC,zero,one,BigDecimal.TEN);
            MiningPayoutSettings.save(null,false,()->{});
            if(MiningWallet.postIfEnabled(queued).signum()!=0||ledger.spotBalance(p,MarketAsset.BTC).signum()!=0)throw new AssertionError("disabled queued credit");
            MiningPayoutSettings.save(new BigDecimal("100"),true,()->{});
            for(int i=0;i<2;i++)if(MiningWallet.postIfEnabled(queued).compareTo(one)!=0)throw new AssertionError("lost old receipt");
            if(ledger.spotBalance(p,MarketAsset.BTC).compareTo(one)!=0||ledger.history(p,0,10).size()!=1)throw new AssertionError("retroactive multiplier or duplicate");
        }
        System.out.println("PASS: OFF blocks queued ledger credit; ON pays the original amount exactly once at 100x.");
    }
}
