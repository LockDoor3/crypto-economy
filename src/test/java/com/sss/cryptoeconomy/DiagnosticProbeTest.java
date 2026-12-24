package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;

public final class DiagnosticProbeTest {
    private static void ok(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void main(String[] args)throws Exception{
        var context=(LoggerContext)LogManager.getContext(false);
        var config=context.getConfiguration();
        var previous=config.getLoggers().get(DiagnosticProbe.NAME);
        var root=config.getRootLogger();var previousLevel=root.getLevel();
        var lines=new ArrayList<String>();
        var formats=new ArrayList<String>();
        var parameters=new ArrayList<List<Object>>();
        var decoded=new ArrayList<String>();
        java.lang.reflect.Method parser=null;
        if(args.length>0){
            parser=Class.forName("com.sss.ecodiagnostics.core.ExpectedEvents").getDeclaredMethod("message",String.class,Object[].class);
            parser.setAccessible(true);
        }
        final var companionParser=parser;
        var appender=new AbstractAppender(DiagnosticProbe.APPENDER,null,null,true,Property.EMPTY_ARRAY){
            @Override public void append(LogEvent event){
                var message=event.getMessage();
                lines.add(message.getFormattedMessage());formats.add(message.getFormat());
                parameters.add(List.of(message.getParameters()));
                if(companionParser!=null)try{
                    decoded.add((String)companionParser.invoke(null,message.getFormat(),message.getParameters()));
                }catch(ReflectiveOperationException invalid){throw new AssertionError(invalid);}
            }
        };
        try{
            if(previous!=null)config.removeLogger(DiagnosticProbe.NAME);
            root.setLevel(Level.DEBUG);context.updateLoggers();
            ok(!DiagnosticProbe.active(),"inherited DEBUG does not enable companion probes");
            var explicit=new LoggerConfig(DiagnosticProbe.NAME,Level.DEBUG,false);
            config.addLogger(DiagnosticProbe.NAME,explicit);context.updateLoggers();
            ok(!DiagnosticProbe.active(),"explicit level without companion appender not enough");
            DiagnosticProbe.reject("shop","quick_sale","stale_state");
            ok(lines.isEmpty(),"no emissions while disabled");
            appender.start();explicit.addAppender(appender,Level.DEBUG,null);context.updateLoggers();
            ok(DiagnosticProbe.active(),"exact opt-in appender");
            DiagnosticProbe.reject("shop","quick_sale","stale_state");
            ok(lines.equals(List.of("shop quick_sale rejected: reason=stale_state")),"exact static event");
            ok(formats.equals(List.of("shop quick_sale rejected: reason={}"))&&parameters.equals(List.of(List.of("stale_state"))),
                    "companion template plus exactly one bounded parameter");
            DiagnosticProbe.reject("wallet","receipt","operation_id_conflict");
            ok(lines.size()==2&&lines.get(1).equals("exchange wallet_receipt rejected: reason=operation_id_conflict"),"wallet classified as exchange");
            DiagnosticProbe.reject("shop","private user path","stale_state");
            DiagnosticProbe.reject("user","receipt","stale_state");
            DiagnosticProbe.reject("shop","receipt","C:\\private.txt");
            ok(lines.size()==2,"unrecognized domain/action/reason blocked");
            if(companionParser!=null)ok(decoded.equals(lines),"real companion parser accepted both actual Log4j messages");
            explicit.setLevel(Level.INFO);context.updateLoggers();
            DiagnosticProbe.reject("shop","quick_sale","receipt_conflict");
            ok(lines.size()==2&&!DiagnosticProbe.active(),"logger disabled");
            config.removeLogger(DiagnosticProbe.NAME);context.updateLoggers();
            DiagnosticProbe.reject("exchange","transfer","stale_confirmation");
            ok(lines.size()==2&&!DiagnosticProbe.active(),"capture removed");
        }finally{
            config.removeLogger(DiagnosticProbe.NAME);if(previous!=null)config.addLogger(DiagnosticProbe.NAME,previous);
            root.setLevel(previousLevel);context.updateLoggers();appender.stop();
        }
        System.out.println("Diagnostic opt-in: ten exact disabled/enabled/template/parameter/privacy checks passed"
                +(companionParser==null?".":", including real companion parsing."));
    }
}
