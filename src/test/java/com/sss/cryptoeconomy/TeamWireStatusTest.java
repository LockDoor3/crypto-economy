package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoeconomy.teams.TeamData.InviteStatus;
import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** The online status is authoritative and survives the versioned snapshot codec. */
public final class TeamWireStatusTest {
    private static int checks;
    private static void must(boolean condition){checks++;if(!condition)throw new AssertionError("team status "+checks);}
    public static void main(String[] args){
        for(boolean targetInTeam:new boolean[]{false,true})for(boolean founder:new boolean[]{false,true})for(boolean full:new boolean[]{false,true}){
            var expected=targetInTeam?InviteStatus.IN_TEAM:!founder?InviteStatus.FOUNDER_ONLY:full?InviteStatus.TEAM_FULL:InviteStatus.AVAILABLE;
            must(TeamData.invitationStatus(targetInTeam,founder,full)==expected);
        }
        var players=new ArrayList<TeamWire.PlayerRow>();
        for(var status:InviteStatus.values())for(boolean visibility:new boolean[]{false,true})
            players.add(new TeamWire.PlayerRow(UUID.randomUUID(),"Player"+players.size(),true,status==InviteStatus.AVAILABLE,visibility,status));
        var s=new TeamWire.Snapshot(UUID.randomUUID(),42,UUID.randomUUID(),7,null,List.of(),players,List.of(),List.of(),"ok",BigInteger.TEN,null,0,0,true);
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try{
            TeamWire.Snapshot.CODEC.encode(b,s);
            var result=TeamWire.Snapshot.CODEC.decode(b);
            must(s.equals(result));must(b.readableBytes()==0);
            for(int i=0;i<players.size();i++){must(players.get(i).inviteStatus()==result.players().get(i).inviteStatus());must(players.get(i).balanceVisible()==result.players().get(i).balanceVisible());}
        }finally{b.release();}
        System.out.println("Team wire invitation status checks: "+checks);
    }
}
