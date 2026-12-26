package com.sss.gambling;

import com.sss.cryptoeconomy.PortNbt;
import com.sss.cryptoeconomy.achievement.AchievementRules;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import static com.sss.gambling.GamblingNetwork.*;

public final class AchievementGamblingSettlementTest {
    private static long serial;
    private static int checks;
    private static final BigInteger ZERO = BigInteger.ZERO;
    private static final long TARGET = 250_000_000_000L; // 2.5bn virtual USDT in cents
    private static UUID id() { return new UUID(0, ++serial); }
    private static void check(boolean yes, String message) {
        ++checks;
        if (!yes) throw new AssertionError(message);
    }
    private static Result add(CompoundTag data, int game, long cost, long payout) {
        UUID id = id();
        var result = new Result(id, game, cost, payout, 0);
        check(GamblingServer.recordSettledRound(data, id, result), "new paid round " + game);
        return result;
    }
    private static int tiers(CompoundTag data) {
        var g = GamblingServer.achievementStatsFromData(data);
        var s = new AchievementRules.Stats(ZERO,0,ZERO,0,0,0,0,ZERO,0,ZERO,ZERO,false,
                g.bestNetWin(),g.minGameRounds(),g.minGameBestNetWin(),g.bestWinMultiplierHundredths(),g.turnover());
        return (AchievementRules.advance(0, AchievementRules.evaluate(s)) >>> (AchievementRules.Category.GAMBLING.ordinal()*5)) & 31;
    }
    private static CompoundTag reload(CompoundTag tag) throws Exception {
        var out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        return NbtIo.readCompressed(new ByteArrayInputStream(out.toByteArray()), NbtAccounter.create(2_000_000L));
    }
    private static CompoundTag child(CompoundTag data, String key) {
        var tag = new CompoundTag();
        data.put(key,tag);
        return tag;
    }
    private static void fullChain() throws Exception {
        var d = new CompoundTag();
        check(tiers(d)==0, "empty profile");
        add(d,CRASH,1_000_000,1_009_999);
        check(tiers(d)==0, "threshold is net not gross");
        add(d,CRASH,1_000_000,1_010_000);
        check(tiers(d)==1, "exact 100 net");
        add(d,CRASH,1_000_000,3_000_000);
        for(int game=ROULETTE;game<PLINKO;game++) add(d,game,100,0);
        check(tiers(d)==1,"one missing mode blocks iron despite the win");
        add(d,PLINKO,100,100); // played and broke even; not a net win
        check(tiers(d)==3,"eight distinct modes and exact 20k net");
        add(d,CRASH,1_000_000,11_000_000);
        for(int game=CRASH;game<PLINKO;game++)
            for(int i=0;i<9;i++) add(d,game,100,0);
        for(int i=0;i<8;i++) add(d,PLINKO,100,0);
        check(tiers(d)==3,"nine in one mode is not ten in all");
        add(d,PLINKO,100,0);
        check(tiers(d)==7,"ten settled rounds in every mode plus exact 100k net");
        for(int game=CRASH;game<PLINKO;game++) add(d,game,2_000_000,102_000_000);
        add(d,CRASH,1_000_000,99_999_999);
        add(d,PLINKO,2_000_000,101_999_999);
        check(tiers(d)==7,"one net win one cent short in last mode");
        add(d,PLINKO,2_000_000,102_000_000);
        check(tiers(d)==7,"99.999999x must not display as completed 100x");
        add(d,CRASH,1_000_000,100_000_000);
        check(tiers(d)==15,"all modes hit 1m net and one exact gross 100x");
        add(d,CASES,100,30_000);
        long current = GamblingServer.achievementStatsFromData(d).turnover().longValueExact();
        add(d,UPGRADER,TARGET-current-1,0);
        check(tiers(d)==15,"turnover one cent short still locked");
        var last=add(d,ROULETTE,1,0);
        check(tiers(d)==31,"2.5bn total wager across modes plus gross multiplier");
        var rr=reload(d);
        check(!GamblingServer.recordSettledRound(rr,last.id(),last),"same terminal UUID rejected after native reload");
        check(GamblingServer.achievementStatsFromData(rr).turnover().equals(BigInteger.valueOf(TARGET)),"replay did not duplicate turnover");
        for(int i=0;i<=HISTORY_PER_GAME;i++) add(rr,CASES,1,0);
        var g=GamblingServer.achievementStatsFromData(reload(rr));
        check(tiers(rr)==31 && g.bestWinMultiplierHundredths().equals(BigInteger.valueOf(30_000)),"best persists past rolling history");
        var isolated = new CompoundTag();
        add(isolated,CRASH,TARGET,TARGET*250);
        check(tiers(isolated)==1,"cannot skip previous tiers despite gross 250x and turnover");
        var adjacent = new CompoundTag();
        add(adjacent,CRASH,1_000_000,249_999_999);
        check(GamblingServer.achievementStatsFromData(adjacent).bestWinMultiplierHundredths().intValueExact()==24_999,"no rounding up to 250x");
        add(adjacent,CRASH,1_000_000,250_000_000);
        check(GamblingServer.achievementStatsFromData(adjacent).bestWinMultiplierHundredths().intValueExact()==25_000,"exact 250x");
    }
    private static void persistedProof() throws Exception {
        var d = new CompoundTag();
        var games = child(d, "gameTotals");
        games.putBoolean("achievementBestVersion1",true); // upgrade even if old migration had run
        for(int g=CRASH;g<=PLINKO;g++){
            var row=child(games,Integer.toString(g));
            row.putLong("rounds",g<SLOTS?10:0);
            row.putString("turnover","1000");
        }
        var ranking=child(d,SlotsRankings.KEY);
        var rank=new CompoundTag();
        PortNbt.putUuid(rank,"id",id()); rank.putLong("wager",100); // base wager, NOT money spent
        rank.putLong("spent",10_000); rank.putLong("payout",1_000_000);
        var rows=new ListTag(); rows.add(rank); ranking.put("payout",rows);
        ranking.put("multiplier", rows.copy());
        child(d,SlotsState.STATS).putLong("rounds",10);
        var plinko=child(child(d,PlinkoState.KEY),"stats");
        plinko.putLong("single",9); plinko.putLong("mass",1);
        plinko.putLong("bestCost",1_000); plinko.putLong("bestPaid",99_999);
        plinko.putInt("bestBall",100_000); // one ball is not an entire round
        var lottery=child(child(d,LotteryState.KEY),"stats");
        var a=child(lottery,"0"); a.putString("complete","6"); a.putString("spent","5000"); a.putString("bought","99999999");
        var b=child(lottery,"1"); b.putString("complete","4"); b.putString("spent","4000"); b.putString("turnover","99999999");
        var snap=GamblingServer.achievementStatsFromData(d);
        check(snap.bestNetWin().longValueExact()==990_000,"ranked slot net uses feature buy cost");
        check(snap.bestWinMultiplierHundredths().intValueExact()==10_000,"gross is payout / actual stake, not 10,000x of base or best ball");
        check(snap.minGameRounds()==10,"confirmed rounds from eight modes, not individual spins/balls/tickets bought");
        check(snap.minGameBestNetWin().signum()==0,"no deducing missing round from aggregate paid");
        check(snap.turnover().longValueExact()==16_000,"max of overlapping lifetime amounts, no unplayed lottery ticket included");
        check(snap.equals(GamblingServer.achievementStatsFromData(reload(d))),"migration idempotent including duplicate ranking");
        var d2 = new CompoundTag();
        var t=child(child(child(d2,LotteryState.KEY),"stats"),"1"); t.putString("complete","1");
        t.putInt("bestUnits",250*LotteryRules.UNITS+1); t.putLong("bestPayout",Long.MAX_VALUE);
        var s2=GamblingServer.achievementStatsFromData(d2);
        check(s2.bestWinMultiplierHundredths().intValueExact()==25_000,"recover provable whole multiplier only");
        check(s2.bestNetWin().signum()==0,"unknown cost cannot become invented net");
    }
    public static void main(String[] args) throws Exception {
        fullChain(); persistedProof();
        System.out.println("AchievementGamblingSettlementTest: "+checks+" checks passed; 8 modes, 5 tiers, NBT reload and legacy proof.");
    }
}
