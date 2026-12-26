package com.sss.cryptoeconomy.realty;

import java.util.EnumSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Owner-facing causes, independent of placement authorization or accounting. */
final class RealtyConstructionNotice {
    private static final String PREFIX="crypto_economy.realty.notice.";

    enum Wait {
        TERRAIN("terrain","Construction paused: waiting for terrain. Approach the site.",true),
        SPACE("space","Construction paused: make room for the block.",true),
        RECOVERY("recovery","Construction paused: the previous transaction or placement is being verified. Do not remove any blocks.",false),
        WALLET("wallet","Construction paused: awaiting the wallet transaction.",false),
        SPEED("speed","Construction paused: confirming the speed change.",false),
        CHECKPOINT("checkpoint","Construction paused: progress could not be saved safely. Retrying.",false),
        RESERVATION("reservation","Construction paused: material inventory could not be verified.",false),
        PLAYER("player","Construction paused: return to the correct dimension and make sure building is allowed.",false),
        MANUAL("manual","Construction is paused manually. Resume it in Realty.",false),
        MATERIALS("materials","Construction paused: refill the missing materials.",false),
        STUDY("study","Construction paused: study the required materials in the shop.",false),
        UNVERIFIED("unverified","Construction paused: placement result could not be verified. Do not remove any blocks.",true),
        RAIL_HOLD("rail_hold","Construction paused: an unverified rail placement needs review. Funds remain reserved. Do not break the rail until verification.",true);

        final String key, fallback;
        final boolean position;
        Wait(String key,String fallback,boolean position){
            this.key=key;this.fallback=fallback;this.position=position;
        }
    }

    enum Abort {
        TECHNICAL("technical","Construction stopped: the saved plan contains an unsupported technical block.",true),
        PERMISSION("permission","Construction stopped: the site is outside the permitted area or building is not allowed.",false),
        BREAK_DENIED("break_denied","Construction stopped: a protection rule refused block removal.",false),
        PLACE_DENIED("place_denied","Construction stopped: a protection rule refused block placement.",false),
        MUTATION_REFUSED("mutation_refused","Construction stopped: the world refused the placement.",true),
        STATE_MISMATCH("state_mismatch","Construction stopped: the placed block did not match the confirmed plan.",true),
        INVENTORY_CHANGED("inventory_changed","Construction stopped: the material reservation changed during placement.",false),
        CALLBACK("callback","Construction stopped: a block or server integration returned an error.",true);
        final String key,fallback;
        final boolean target;
        Abort(String key,String fallback,boolean target){
            this.key=key;this.fallback=fallback;this.target=target;
        }
    }

    /** Bounded transient gate: one notice per distinct reason at the current queue cursor. */
    static final class Gate {
        private int cursor=-1,spaceEntityId=Integer.MIN_VALUE;
        private long spaceNoticeTick;
        private final EnumSet<Wait> seen=EnumSet.noneOf(Wait.class);
        boolean first(int at,Wait reason){
            if(cursor!=at){cursor=at;seen.clear();spaceEntityId=Integer.MIN_VALUE;spaceNoticeTick=0;}
            return seen.add(reason);
        }
        /** One initial notice, then a different living blocker may be reported at most once per 2 seconds.
         * Coordinates changing as the same entity moves do not spam chat. Memory remains bounded. */
        boolean space(int at,int entityId,long tick){
            if(first(at,Wait.SPACE)||entityId!=spaceEntityId&&tick-spaceNoticeTick>=40){
                spaceEntityId=entityId;spaceNoticeTick=tick;return true;
            }
            return false;
        }
    }

    private static MutableComponent text(String suffix,String fallback,Object... args){
        return Component.translatableWithFallback(PREFIX+suffix,fallback,args).withStyle(ChatFormatting.WHITE);
    }

    private static Component name(BlockState state){
        return state.getBlock().getName().copy().withStyle(ChatFormatting.YELLOW);
    }
    private static Component coords(BlockPos pos){
        return Component.literal(pos.toShortString()).withStyle(ChatFormatting.WHITE);
    }

    /**
     * A current protected device, a source, an already missing block, and a changed frozen
     * state never receive an unconditional instruction to break a block.
     */
    static Component obstruction(BlockPos pos,BlockState before,BlockState actual,boolean protectedSite){
        if(actual.isAir())return text("air","Construction paused: restore the confirmed site at %s. There is no block to remove.",coords(pos));
        boolean source=RealtyBuild.looseFluid(actual)&&actual.getFluidState().isSource();
        if(protectedSite||actual.hasBlockEntity()||RealtyContainerRemoval.bed(actual)||RealtyTechnicalBlocks.excluded(actual))
            return text("protected","Construction paused: %s at %s is a protected block or device. Check its owner or contents and restore the site safely.",name(actual),coords(pos));
        if(source)return text("source","Construction paused: the source %s at %s occupies the site. Restore the site or confirm permitted source removal.",name(actual),coords(pos));
        if(RealtyBuild.looseFluid(actual))
            return text("flow_state","Construction paused: the frozen site changed at %s (%s). Restore the confirmed site; flowing liquid does not need to be removed.",coords(pos),name(actual));
        if(!before.isAir()&&before!=actual)
            return text("changed","Construction paused: %s at %s differs from the confirmed block %s. Restore the confirmed site.",name(actual),coords(pos),name(before));
        if(!before.isAir())
            return text("check_site","Construction paused: check %s at %s and restore the confirmed site.",name(actual),coords(pos));
        return text("obstruction","Construction paused: remove the obstructing block %s at %s if you may do so, then construction will resume.",name(actual),coords(pos));
    }

    /** supportPos is the ACTUAL required support, not the attachment's own coordinates. */
    static Component dependency(String cause,BlockPos pos){
        return switch(cause){
            case "cycle" -> text("dependency_cycle","Construction paused: cyclic blueprint supports at %s. No further blocks have been charged.",coords(pos));
            case "unresearched" -> text("dependency_unresearched","Construction paused: study the planned support material at %s before the attachment.",coords(pos));
            case "limit" -> text("dependency_limit","Construction paused: attachment dependency limit at %s. The order and funds are preserved.",coords(pos));
            default -> text("dependency_invalid","Construction paused: the planned block at %s cannot support the attachment. No new placement was charged.",coords(pos));
        };
    }

    static Component fireSupport(BlockPos target){
        return text("fire_support","Construction paused: Fire at %s needs a sturdy floor or a flammable neighbour.",coords(target));
    }

    static Component missingSupport(BlockPos supportPos,BlockState attachment){
        return text("support","Construction paused: %s needs a support at %s. Restore a suitable support block.",name(attachment),coords(supportPos));
    }

    /** The entity's feet and the intended placement may be different cells (e.g. a tall mob). */
    static Component livingBlocker(Component displayName,BlockPos entityPos,BlockPos targetPos,int others){
        var message=text("wait.living_blocker",
                "Construction paused: %s at %s blocks placement at %s. Move the entity aside.",
                displayName.copy().withStyle(ChatFormatting.YELLOW),coords(entityPos),coords(targetPos));
        if(others>0)message.append(text("wait.living_others"," Other living entities in the way: %s.",Component.literal(Integer.toString(others))));
        return message;
    }

    static Component waiting(Wait reason,BlockPos pos){
        var message=text("wait."+reason.key,reason.fallback);
        if(reason.position&&pos!=null)message.append(text("coordinates"," Coordinates: %s.",coords(pos)));
        return message;
    }

    /** No claim of refund here: only the verified settlement may announce a refund. */
    static Component aborted(Abort reason,BlockPos pos,BlockState target){
        var message=text("abort."+reason.key,reason.fallback);
        if(reason.target&&target!=null&&!target.isAir())message.append(text("target"," Intended block: %s.",name(target)));
        if(pos!=null)message.append(text("coordinates"," Coordinates: %s.",coords(pos)));
        return message;
    }
    private RealtyConstructionNotice(){}
}
