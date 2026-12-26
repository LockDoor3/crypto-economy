package com.sss.gambling;

import com.sss.cryptoexchange.economy.GamblingDiskWalletFixture;
import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;
import static com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus.*;
import static com.sss.gambling.GamblingNetwork.*;
import static com.sss.gambling.GamblingRoundJournal.*;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Inject process loss at actual durable write boundaries, without touching a game/world. */
public final class GamblingRoundJournalTest {
    private static int checks;
    private static final UUID OWNER = new UUID(7, 42), RUN = new UUID(42, 7);
    private static void check(boolean yes, String message) { checks++; if (!yes) throw new AssertionError(message); }
    private static final class ProcessLoss extends Error {}
    private static final class Book implements Wallet {
        final GamblingDiskWalletFixture disk;
        String faultPhase;
        boolean afterPayment, unavailable;
        Book(GamblingDiskWalletFixture disk){this.disk=disk;}
        public ReceiptStatus status(UUID id,String phase){return unavailable ? UNAVAILABLE : disk.status(id,phase);}
        public boolean change(UUID id,String phase,long debit,long credit){
            if (unavailable) return false;
            if (phase.equals(faultPhase) && !afterPayment) throw new ProcessLoss();
            boolean paid=disk.change(id,phase,debit,credit);
            if (phase.equals(faultPhase) && afterPayment) throw new ProcessLoss();
            return paid;
        }
    }
    private static CompoundTag initial(){
        var s=new CompoundTag();s.putBoolean(MARKER,true);return s;
    }
    private static CompoundTag pending(CompoundTag state,UUID id,int game,long wager){
        var s=state.copy();var p=new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(p,"id",id);com.sss.cryptoeconomy.PortNbt.putUuid(p,"run",RUN);
        p.putInt("game",game);p.putLong("wager",wager);s.put("pending",p);return s;
    }
    private static CompoundTag result(CompoundTag state,UUID id,int game,long wager,long payout){
        var next=state.copy();next.remove("pending");
        check(GamblingServer.recordSettledRound(next,id,new Result(id,game,wager,payout,0)), "new result");
        return next;
    }
    private static void crash(GamblingRoundJournal j, Book b, CompoundTag before, CompoundTag after, Op op, boolean paid){
        b.faultPhase=op.phase();b.afterPayment=paid;
        try {j.apply(before,after,op,b);throw new AssertionError("fault not reached");}
        catch(ProcessLoss expected){}
        catch(Exception unexpected){throw new AssertionError(unexpected);}
        finally{b.faultPhase=null;}
    }
    private static CompoundTag recover(GamblingRoundJournal j, Book b, Outcome expected)throws Exception{
        var recovered=j.resolve(j.read(true),b,false);
        check(recovered.outcome()==expected,"recovery decision "+expected+" != "+recovered.outcome());
        return recovered.state();
    }
    private static CompoundTag apply(GamblingRoundJournal j, Book b, CompoundTag before, CompoundTag after, Op op)throws Exception{
        var r=j.apply(before,after,op,b);check(r.outcome()==Outcome.COMMITTED,"committed");return r.state();
    }
    // Same Pending planner used by server: run the existing state machine on a copy
    // with an operation capture, then WAL the prepared entire subtree.
    private static CompoundTag abandoned(GamblingRoundJournal j,Book b,CompoundTag state,UUID run)throws Exception{
        var next=GamblingServer.closePending(state.copy(),run);
        long stake=next.getCompoundOrEmpty("pending").getLongOr("wager",0L);
        Op[] op={null};
        var planner=new GamblingPending.Receipts(){
            public ReceiptStatus status(UUID id,String phase){return b.status(id,phase);}
            public boolean credit(UUID id,long credit){op[0]=Op.terminal(id,credit,stake);return true;}
        };
        check(GamblingPending.recover(next,planner,r->GamblingServer.recordSettledRound(next,r.id(),r)),"abandoned recovery plan");
        return apply(j,b,state,next,op[0]);
    }

    private static void boundaries(Path dir)throws Exception{
        var j=new GamblingRoundJournal(dir,OWNER);
        try(var disk=new GamblingDiskWalletFixture(dir.resolve("wallet.journal"),OWNER)){
            disk.fund(100000);var b=new Book(disk);
            var state=initial();j.write(Entry.committed(state));
            UUID id=UUID.randomUUID();
            crash(j,b,state,pending(state,id,CRASH,1000),Op.stake(id,1000),false);
            disk.restart();state=recover(j,b,Outcome.ABORTED);
            check(!state.contains("pending") && disk.balance()==100000,"no new stake on restart");
            for(int game:new int[]{CRASH,MINES}){
                id=UUID.randomUUID();var candidate=pending(state,id,game,1000);
                crash(j,b,state,candidate,Op.stake(id,1000),true);
                disk.restart();state=recover(j,b,Outcome.COMMITTED);
                check(state.equals(candidate) && disk.balance()==99000,"restore exact paid state");
                state=abandoned(j,b,state,UUID.randomUUID());
                check(!state.contains("pending") && !state.contains("played") && disk.balance()==100000,"crash refund no stats");
                disk.restart();state=recover(j,b,Outcome.COMMITTED);
                check(disk.balance()==100000,"no second refund");
            }
            // Normal close while debit status was uncertain must leave a durable zero result.
            id=UUID.randomUUID();var candidate=pending(state,id,MINES,1000);
            crash(j,b,state,candidate,Op.stake(id,1000),true);
            b.unavailable=true;j.markClosed(true,s->GamblingServer.closePending(s,RUN));
            check(recover(j,b,Outcome.RETRY).equals(state),"uncertain debit held");
            b.unavailable=false;disk.restart();state=recover(j,b,Outcome.COMMITTED);
            check(state.getCompoundOrEmpty("pending").contains("resolved"),"close sealed while wallet unavailable");
            state=abandoned(j,b,state,UUID.randomUUID());
            check(state.getLongOr("played",0L)==1 && disk.balance()==99000,"normal close forfeits");
            for(boolean paid:new boolean[]{false,true}){
                id=UUID.randomUUID();state=apply(j,b,state,pending(state,id,CRASH,1000),Op.stake(id,1000));
                var completed=result(state,id,CRASH,1000,2500);
                long before=disk.balance();
                crash(j,b,state,completed,Op.terminal(id,2500,1000),paid);
                // Closing/shutdown after terminal was decided must NEVER overwrite the decided payout.
                j.markClosed(true,s->GamblingServer.closePending(s,RUN));
                disk.restart();state=recover(j,b,Outcome.COMMITTED);
                check(state.equals(completed) && disk.balance()==before+2500,"terminal intent exact, no reroll/refund");
                long stats=state.getLongOr("played",0L);
                disk.restart();state=recover(j,b,Outcome.COMMITTED);
                check(state.getLongOr("played",0L)==stats && disk.balance()==before+2500,"terminal exactly once");
            }
            // All instant games: atomic debit/credit already durable, recover history too.
            for(int game:new int[]{ROULETTE,UPGRADER,CASES}){
                id=UUID.randomUUID();
                var completion=result(state,id,game,100,200);
                long before=disk.balance();
                crash(j,b,state,completion,Op.instant(id,100,200),true);
                disk.restart();state=recover(j,b,Outcome.COMMITTED);
                check(state.equals(completion) && disk.balance()==before+100,"instant result exact");
            }
            // A missing prerequisite and a conflicting receipt both fail closed.
            id=UUID.randomUUID();var missing=result(state,id,CRASH,10,20);
            j.write(new Entry(state,missing,Op.terminal(id,20,10)));
            long balance=disk.balance();
            check(recover(j,b,Outcome.RETRY).equals(state) && balance==disk.balance(),"no terminal without stake");
            j.write(Entry.committed(state));id=UUID.randomUUID();
            check(b.change(id,"terminal",10,10),"conflicting fixture receipt");
            j.write(new Entry(state,result(state,id,ROULETTE,11,10),Op.instant(id,11,10)));
            check(recover(j,b,Outcome.RETRY).equals(state) && balance==disk.balance(),"conflicting receipt held");
            j.write(Entry.committed(state));

            Path file=dir.resolve("gambling-rounds").resolve(OWNER+".bin");
            var newerMirror=state.copy();newerMirror.putLong(SEQUENCE,Long.MAX_VALUE);
            try{GamblingRoundJournal.validateMirror(newerMirror,j.read(true));throw new AssertionError("independent sidecar rollback accepted");}
            catch(java.io.IOException expected){checks++;}
            byte[] pristine=Files.readAllBytes(file);
            Path interrupted=file.resolveSibling(OWNER+".new");
            Files.write(interrupted,new byte[]{1,2,3});
            check(recover(j,b,Outcome.COMMITTED).equals(state) && !Files.exists(interrupted),"partial temp preserves committed record");
            byte[] corrupt=pristine.clone();corrupt[corrupt.length-1]^=1;Files.write(file,corrupt);
            try{j.read(true);throw new AssertionError("corruption accepted");}catch(java.io.IOException expected){checks++;}
            check(disk.balance()==balance,"corruption did not pay");
            Files.write(file,pristine);
            UUID other=UUID.randomUUID();Path otherFile=file.resolveSibling(other+".bin");Files.copy(file,otherFile);
            try{new GamblingRoundJournal(dir,other).read(false);throw new AssertionError("owner mismatch accepted");}
            catch(java.io.IOException expected){checks++;}
            Files.delete(otherFile);
            Files.delete(file);
            try{j.read(true);throw new AssertionError("missing checkpoint accepted");}catch(java.io.IOException expected){checks++;}
            Files.write(file,pristine);
        }
    }
    private static void continuations(Path dir)throws Exception{
        var j=new GamblingRoundJournal(dir,OWNER);
        try(var disk=new GamblingDiskWalletFixture(dir.resolve("wallet.journal"),OWNER)){
            disk.fund(1000000000);var b=new Book(disk);var state=initial();j.write(Entry.committed(state));
            UUID id=UUID.randomUUID();
            long wager=10000;
            var round=new SlotsRules.Round(wager,SlotsRules.cost(wager,3),SlotsRules.initialBoard(),3);
            var purchase=SlotsState.save(id,round,new SlotsRules.Spin(List.of(),SlotsRules.BASE,round.mode,0));
            byte[] rngKey=new byte[32];new Random(91).nextBytes(rngKey);purchase.putByteArray("rngKey",rngKey);
            var bought=state.copy();check(SlotsState.record(bought,purchase),"slots purchase snapshot");
            crash(j,b,state,bought,Op.stake(id,round.spent),true);
            disk.restart();state=recover(j,b,Outcome.COMMITTED);
            check(state.equals(bought),"purchased exact RNG and state");
            var snapshot=state.getCompoundOrEmpty(SlotsState.STATE);
            check(Arrays.equals(com.sss.cryptoeconomy.PortNbt.byteArray(snapshot,"rngKey"),rngKey),"saved seed exact");
            // Compare uninterrupted seed stream to repeated disk reloads of paid bonus.
            int spins=0;var uninterrupted=SlotsState.load(snapshot);
            while(round.active()){
                var spin=SlotsRules.spin(round,new Random(5400+spins),true);
                SlotsRules.spin(uninterrupted,new Random(5400+spins),true);
                var after=state.copy();var saved=SlotsState.save(id,round,spin);
                if(round.active())saved.putByteArray("rngKey",rngKey);
                check(SlotsState.record(after,saved),"next slot snapshot");
                if(!round.active()){
                    SlotsState.tally(after,round);SlotsRankings.record(after,id,round,1234,false);
                    GamblingServer.recordSettledRound(after,id,new Result(id,SLOTS,round.spent,round.payout,0));
                    crash(j,b,state,after,Op.terminal(id,round.payout,round.spent),true);
                    disk.restart();state=recover(j,b,Outcome.COMMITTED);
                }else{
                    state=apply(j,b,state,after,null);
                    disk.restart();state=recover(j,b,Outcome.COMMITTED);
                    round=SlotsState.load(state.getCompoundOrEmpty(SlotsState.STATE));
                }
                check(round.payout==uninterrupted.payout && Arrays.equals(round.board,uninterrupted.board),"slot resume has exact outcome");
                spins++;
            }
            // Lottery purchased ticket and scratch progress are not regenerated.
            id=UUID.randomUUID();var copy=state.copy();var lottery=LotteryState.data(copy);
            var ticket=LotteryState.newTicket(OWNER,id,LotteryRules.Type.LUCKY,1000,new Random(10));
            LotteryState.prepare(lottery,ticket,BigInteger.valueOf(disk.balance()),false);
            check(LotteryState.recover(lottery,OWNER,new LotteryState.Account(){
                public BigInteger balance(){return BigInteger.valueOf(disk.balance()-1000);}
                public void setBalance(BigInteger ignored){}
                public void record(CompoundTag ignored){}
            }),"ticket purchase plan");
            crash(j,b,state,copy,Op.stake(id,1000),true);
            disk.restart();state=recover(j,b,Outcome.COMMITTED);
            check(state.equals(copy),"exact ticket after debit/crash");
            for(int i=0;i<6;i++){
                var after=state.copy();var active=LotteryState.active(LotteryState.data(after));
                check(LotteryState.scratch(active,i,LotteryScratch.full(true)),"scratch");
                if(i==5){
                    check(LotteryState.finish(active,12345),"ticket finished");
                    long payout=active.getLongOr("payout",0L);
                    var lo=LotteryState.data(after);long walletAfter=disk.balance()+payout;
                    LotteryState.prepare(lo,active,BigInteger.valueOf(disk.balance()),true);
                    check(LotteryState.recover(lo,OWNER,new LotteryState.Account(){
                        public BigInteger balance(){return BigInteger.valueOf(walletAfter);}
                        public void setBalance(BigInteger ignored){}
                        public void record(CompoundTag r){GamblingServer.recordSettledRound(after,com.sss.cryptoeconomy.PortNbt.uuid(r,"id"),new Result(com.sss.cryptoeconomy.PortNbt.uuid(r,"id"),LOTTERY,1000,payout,0));}
                    }),"ticket final plan");
                    crash(j,b,state,after,Op.terminal(id,payout,1000),true);
                }else apply(j,b,state,after,null);
                disk.restart();state=recover(j,b,Outcome.COMMITTED);
                check(state.equals(after),"exact scratch/settlement");
            }
            // 30 simultaneous singles and 100-ball Mass (99 paid stakes). Then
            // roll past bounded history; old receipt replay is not used as a stats marker.
            long start=System.nanoTime();long beforeMass=disk.balance();long expected=beforeMass;
            int singles=GamblingNetwork.HISTORY_PER_GAME+30;
            for(int batch=0;batch<singles;){
                int n=Math.min(30,singles-batch);
                for(int i=0;i<n;i++,batch++){
                    var after=state.copy();var ball=PlinkoState.create(1000000+batch*200L,100,8,1,false,new Random(batch));
                    PlinkoState.start(PlinkoState.data(after),ball);
                    UUID ballId=com.sss.cryptoeconomy.PortNbt.uuid(ball,"id");
                    if(i==0){crash(j,b,state,after,Op.stake(ballId,100),true);disk.restart();state=recover(j,b,Outcome.COMMITTED);}
                    else state=apply(j,b,state,after,Op.stake(ballId,100));
                    expected-=100;
                }
                for(int i=0;i<n;i++){
                    var after=state.copy();var st=PlinkoState.data(after);final CompoundTag[] completed={null};
                    check(PlinkoState.settleOne(st,Long.MAX_VALUE,r->completed[0]=r),"settled exactly one");
                    var r=completed[0];UUID ball=com.sss.cryptoeconomy.PortNbt.uuid(r,"id");long pay=r.getLongOr("payout",0L);
                    check(GamblingServer.recordSettledRound(after,ball,new Result(ball,PLINKO,100,pay,0)),"plinko tally");
                    if(i==0){crash(j,b,state,after,Op.terminal(ball,pay,100),true);disk.restart();state=recover(j,b,Outcome.COMMITTED);}
                    else state=apply(j,b,state,after,Op.terminal(ball,pay,100));
                    expected+=pay;
                }
            }
            var after=state.copy();var mass=PlinkoState.create(10000000,100,8,1,true,new Random(123));
            check(com.sss.cryptoeconomy.PortNbt.intArray(mass,"paths").length==PlinkoRules.MASS_BALLS && mass.getLongOr("cost",0L)==9900,"mass size/cost");
            PlinkoState.start(PlinkoState.data(after),mass);
            UUID massId=com.sss.cryptoeconomy.PortNbt.uuid(mass,"id");
            crash(j,b,state,after,Op.stake(massId,9900),true);disk.restart();state=recover(j,b,Outcome.COMMITTED);
            check(state.equals(after),"all mass paths retained");expected-=9900;
            after=state.copy();var massAfter=after;long pay=mass.getLongOr("payout",0L);
            check(PlinkoState.settleOne(PlinkoState.data(after),Long.MAX_VALUE,r->GamblingServer.recordSettledRound(massAfter,massId,new Result(massId,PLINKO,9900,pay,0))),"mass settles");
            crash(j,b,state,after,Op.terminal(massId,pay,9900),true);disk.restart();state=recover(j,b,Outcome.COMMITTED);expected+=pay;
            var plinko=PlinkoState.data(state);
            check(PlinkoState.active(plinko).isEmpty() && PlinkoState.history(plinko).size()==GamblingNetwork.HISTORY_PER_GAME,"bounded Plinko history");
            check(plinko.getCompoundOrEmpty("stats").getLongOr("single",0L)==singles && plinko.getCompoundOrEmpty("stats").getLongOr("mass",0L)==1,"lifetime counters not lost or repeated");
            check(disk.balance()==expected,"many exact debits/credits");
            disk.restart();state=recover(j,b,Outcome.COMMITTED);
            check(disk.balance()==expected,"repeated restart no replay");
            long bytes=Files.size(dir.resolve("gambling-rounds").resolve(OWNER+".bin"));
            System.out.printf(Locale.ROOT,"Plinko %d singles + %d balls (99 bets), checkpoint %d bytes, %.1f ms total incl real wallet fsync/reopens%n",singles,PlinkoRules.MASS_BALLS,bytes,(System.nanoTime()-start)/1e6);
        }
    }
    public static void verify() throws Exception {
        Path dir=Files.createTempDirectory("crypto-economy-gambling-journal-");
        try {boundaries(Files.createDirectory(dir.resolve("boundaries")));continuations(Files.createDirectory(dir.resolve("continuations")));}
        finally {try(var paths=Files.walk(dir)){for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(path);}}
        System.out.println("Gambling journal: "+checks+" crash-boundary, receipt, state and size checks PASS");
    }
    public static void main(String[] args)throws Exception{verify();}
}
