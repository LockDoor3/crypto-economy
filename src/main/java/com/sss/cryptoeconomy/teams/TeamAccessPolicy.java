package com.sss.cryptoeconomy.teams;

/** Multiplayer availability is distinct from durable storage health. */
final class TeamAccessPolicy {
    private TeamAccessPolicy(){}
    static boolean multiplayer(boolean singleplayer,boolean published){return !singleplayer||published;}
    static boolean effectiveAvailable(boolean multiplayer,boolean storageAvailable){return effectiveAvailable(multiplayer,storageAvailable,false);}
    static boolean effectiveAvailable(boolean multiplayer,boolean storageAvailable,boolean merging){return !merging&&(!multiplayer||storageAvailable);}
    // Research cache equality must change on mode switches or a failed shared store.
    static long researchRevision(long revision,boolean sharing){return sharing?revision:revision^Long.MIN_VALUE;}
}
