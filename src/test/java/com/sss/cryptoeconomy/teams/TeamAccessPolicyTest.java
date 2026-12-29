package com.sss.cryptoeconomy.teams;

public final class TeamAccessPolicyTest {
    private static int n;
    private static void must(boolean test){n++;if(!test)throw new AssertionError("access policy "+n);}
    public static void main(String[] args){
        must(!TeamAccessPolicy.multiplayer(true,false)); // private local world
        must(TeamAccessPolicy.multiplayer(true,true)); // LAN
        must(TeamAccessPolicy.multiplayer(false,false)); // non-integrated/native servers
        must(TeamAccessPolicy.multiplayer(false,true)); // public dedicated server
        must(TeamAccessPolicy.effectiveAvailable(false,false)); // corrupt saved teams never blocks solo personal play
        must(TeamAccessPolicy.effectiveAvailable(false,true));
        must(!TeamAccessPolicy.effectiveAvailable(true,false));
        must(!TeamAccessPolicy.effectiveAvailable(false,true,true)); // unresolved merge freezes even private personal funds
        must(!TeamAccessPolicy.effectiveAvailable(false,false,true));
        must(!TeamAccessPolicy.effectiveAvailable(true,true,true));
        must(TeamAccessPolicy.effectiveAvailable(true,true));
        must(TeamAccessPolicy.researchRevision(47,false)!=TeamAccessPolicy.researchRevision(47,true));
        must(TeamAccessPolicy.researchRevision(47,false)!=TeamAccessPolicy.researchRevision(48,false));
        System.out.println("Team access policy checks: "+n);
    }
}
