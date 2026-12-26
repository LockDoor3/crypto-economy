package com.sss.gambling;
import java.math.BigInteger;
import java.util.UUID;
import java.util.Random;
import net.minecraft.nbt.CompoundTag;
import static com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus.*;
import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;

/** Malformed optional statistics must never prevent an already-paid round from finalizing. */
final class GamblingStatisticRepairTest {
    private static void check(boolean yes) { if (!yes) throw new AssertionError("statistic recovery"); }
    static void verify() {
        var stats = new CompoundTag();
        var difficulty = new CompoundTag(); stats.put("EASY", difficulty);
        difficulty.putString("paid", "broken");
        difficulty.putString("wagered", "1010");
        var before = CasesStatistics.snapshot(stats);
        check(before.partial() && before.difficulties().get(0).paid().signum() == 0);
        CasesStatistics.add(stats, 100, 100, 100);
        var after = CasesStatistics.snapshot(stats.copy());
        check(after.rounds()==1 && after.partial() && after.difficulties().get(0).paid().intValueExact()==100);
        check(after.difficulties().get(0).wagered().intValueExact()==1110);

        UUID owner = new UUID(0,77), id = new UUID(0,78);
        var data=new CompoundTag(); var types=new CompoundTag(); var detail=new CompoundTag();
        data.put("stats", types); types.put("0",detail); detail.putString("turnover","oops");
        detail.putString("paid","-100"); detail.putString("spent","100");
        var ticket=LotteryState.newTicket(owner,id,LotteryRules.Type.LUCKY,1000,new Random(42));
        var receipts=new LotteryWalletRecovery.Ledger(){
            boolean stake,paid; int fresh;
            public ReceiptStatus status(UUID r,String phase){return (phase.equals("stake")?stake:paid)?APPLIED:ABSENT;}
            public boolean change(UUID r,String phase,long debit,long credit){
                if(phase.equals("stake")){check(debit==1000 && credit==0);if(!stake)fresh++;stake=true;}
                else {check(debit==0);if(!paid)fresh++;paid=true;}
                return true;
            }
        };
        var results=new java.util.concurrent.atomic.AtomicInteger();
        LotteryState.prepare(data,ticket,BigInteger.valueOf(5000),false);
        check(LotteryWalletRecovery.recover(data,owner,receipts,false,r->results.incrementAndGet())==LotteryWalletRecovery.Status.COMPLETE);
        var active=LotteryState.active(data);
        for(int i=0;i<6;i++)check(LotteryState.scratch(active,i,LotteryScratch.full(true)));
        check(LotteryState.finish(active,123));
        LotteryState.prepare(data,active,BigInteger.valueOf(4000),true);
        check(LotteryWalletRecovery.recover(data,owner,receipts,false,r->results.incrementAndGet())==LotteryWalletRecovery.Status.COMPLETE);
        check(LotteryWalletRecovery.recover(data,owner,receipts,true,r->results.incrementAndGet())==LotteryWalletRecovery.Status.COMPLETE);
        check(receipts.fresh==2 && results.get()==1 && !data.contains("operation"));
        check(LotteryState.amount(detail,"complete").intValueExact()==1 && LotteryState.amount(detail,"spent").intValueExact()==1100);
        check(LotteryState.amount(detail,"turnover").intValueExact()==1000 && LotteryState.amount(detail,"paid").signum()>=0);
        check(detail.contains("invalidCounters") && !LotteryState.snapshot(data).toString().contains("oops"));
        check(detail.toString().contains("oops") && difficulty.toString().contains("broken"));
    }
    public static void main(String[] args) {verify(); System.out.println("Malformed Cases/Lottery counters: partial history, source preservation, purchase/settlement/retry verified.");}
}
