package com.sss.cryptoeconomy.realty;

import java.io.IOException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;

public final class RealtyDiagnosticReasonTest {
    private static void eq(String actual,String expected){if(!expected.equals(actual))throw new AssertionError(actual);}
    public static void main(String[] args){
        eq(SchemeImports.diagnosticReason(new SchemeImports.ImportIssue("newer_data_version","private path or block id"),"fallback"),"newer_data_version");
        for(var limit:LitematicReader.Limit.values()){
            String expected=switch(limit){
                case COMPRESSED -> "compressed_limit";case NBT -> "nbt_limit";case CELLS -> "cell_limit";
                case REGIONS -> "region_limit";case PALETTE -> "palette_limit";case AXIS -> "axis_limit";
            };
            eq(SchemeImports.diagnosticReason(new CompletionException(new LitematicReader.TooLarge(limit,123,"private filename")), "fallback"),expected);
        }
        eq(SchemeImports.diagnosticReason(new CompletionException(new RejectedExecutionException("private")), "fallback"),"import_busy");
        eq(SchemeImports.diagnosticReason(new IOException("secret path"),"invalid_or_unreadable_schematic"),"invalid_or_unreadable_schematic");
        eq(RealtyPlacementFeedback.diagnosticCode("quote_changed"),"quote_changed");
        eq(RealtyPlacementFeedback.diagnosticCode("ordinary_player_name"),"unavailable");
        eq(RealtyPlacementFeedback.diagnosticCode(null),"unavailable");
        System.out.println("Realty diagnostic reason: 12 typed import/limit/whitelist checks passed.");
    }
}
