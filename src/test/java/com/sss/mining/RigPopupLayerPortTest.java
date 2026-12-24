package com.sss.mining;

import java.nio.file.Files;
import java.nio.file.Path;

/** Keeps the real 26.3 extraction order: lower inventory -> modal -> modal slots -> carried item. */
public final class RigPopupLayerPortTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        String s=Files.readString(Path.of("src/main/java/com/sss/mining/RigScreen.java"));
        String labels=s.substring(s.indexOf("protected void extractLabels("),s.indexOf("private static boolean stagingSlot("));
        check(!labels.contains("window(g,"),"modal must not precede base slot extraction");
        String slots=s.substring(s.indexOf("protected void extractSlots("),s.indexOf("private static final Identifier SLOT_HIGHLIGHT_BACK"));
        check(slots.contains("!stagingSlot(slot)")&&slots.contains("super.extractSlot("),"native base slots excluding popup staging");
        String overlay=s.substring(s.indexOf("@Override public void extractContents("),s.indexOf("private void extractCoinDropdown("));
        int base=overlay.indexOf("super.extractContents("),modal=overlay.indexOf("window(g,"),stratum=overlay.indexOf("g.nextStratum()"),realSlot=overlay.indexOf("super.extractSlot(");
        check(base>=0&&modal>base&&stratum>modal&&realSlot>stratum,"modal and its slots follow the lower inventory in separate strata");
        check(overlay.contains("hoveredSlot=popupSlotAt(mx,my)")&&overlay.contains("SLOT_HIGHLIGHT_BACK")&&overlay.contains("SLOT_HIGHLIGHT_FRONT"),"popup-only native hover highlights");
        check(overlay.contains("extractCoinDropdown(g,mx,my)"),"dropdown also precedes native carried-item extraction");
        String window=s.substring(s.indexOf("void window("),s.indexOf("RigScreen(Panel"));
        check(window.contains("g.nextStratum()")&&!window.contains("g.item(stack,135,y)"),"modal has its own stratum and staging items are not submitted twice");
        check(s.contains("super.extractRenderState(g,mx,my,pt)"),"native carried item and deferred tooltips remain intact");
        System.out.println("RigPopupLayerPortTest PASS: inventory/modals/native staging/cursor extraction order.");
    }
}
