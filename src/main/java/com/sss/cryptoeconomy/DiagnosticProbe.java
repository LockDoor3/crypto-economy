package com.sss.cryptoeconomy;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LoggerContext;

/** Optional, technical rejection events. No dependence on the companion and no root DEBUG inheritance. */
public final class DiagnosticProbe {
    static final String NAME="com.sss.cryptoeconomy.diagnostics", APPENDER="CryptoEconomyDiagnostics";
    private static final Logger LOG=LogManager.getLogger(NAME);
    private static final java.util.Set<String> DOMAINS=java.util.Set.of("realty","shop","exchange","transfer","gambling","mining");
    private static final java.util.regex.Pattern ACTION=java.util.regex.Pattern.compile("[a-z][a-z0-9_.-]{0,31}");
    private static final java.util.regex.Pattern CODE=java.util.regex.Pattern.compile("[a-z][a-z0-9_-]{0,47}");
    private DiagnosticProbe(){}
    static boolean active(){
        try{
            if(!LOG.isDebugEnabled()||!(LogManager.getContext(false) instanceof LoggerContext ctx))return false;
            var exact=ctx.getConfiguration().getLoggers().get(NAME);
            return exact!=null&&exact.getAppenders().containsKey(APPENDER);
        }catch(RuntimeException|LinkageError unavailable){return false;}
    }
    /** Call only with fixed technical codes, never terms, amounts, identities or exception messages. */
    public static void reject(String domain,String action,String reason){
        if(!active())return;
        if("wallet".equals(domain)){domain="exchange";action="wallet_"+action;}
        if(domain==null||!DOMAINS.contains(domain)||action==null||reason==null||
                !ACTION.matcher(action).matches()||!CODE.matcher(reason).matches())return;
        // The companion validates the message template and its ONE bounded parameter, not arbitrary formatted text.
        LOG.debug(domain+" "+action+" rejected: reason={}",reason);
    }
}
