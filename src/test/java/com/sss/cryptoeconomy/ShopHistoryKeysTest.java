package com.sss.cryptoeconomy;

import com.mojang.blaze3d.platform.InputConstants;
import static com.sss.cryptoeconomy.ShopHistoryKeys.Action.*;

public final class ShopHistoryKeysTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        var keys=new ShopHistoryKeys();
        check(InputConstants.KEY_ESCAPE==256&&InputConstants.KEY_E==69,"Native GLFW constants for older versions");
        check(keys.press(true,InputConstants.KEY_ESCAPE,false)==CLOSE,"Escape returns from History");
        check(keys.closeHeld()&&keys.press(false,InputConstants.KEY_ESCAPE,false)==CONSUME,"Held Escape cannot also close catalogue");
        check(!keys.release(InputConstants.KEY_E)&&keys.closeHeld(),"Unrelated release does not unlock held Escape");
        check(keys.release(InputConstants.KEY_ESCAPE)&&!keys.closeHeld(),"Escape release clears latch");
        check(keys.press(false,InputConstants.KEY_ESCAPE,false)==PASS,"Fresh Escape uses normal catalogue behavior");
        check(keys.press(true,InputConstants.KEY_E,true)==CLOSE,"Configured default inventory binding closes History");
        check(keys.press(false,InputConstants.KEY_E,true)==CONSUME,"Held inventory key cannot close returned catalogue");
        check(keys.release(InputConstants.KEY_E),"Inventory release clears latch");
        check(keys.press(false,InputConstants.KEY_E,true)==PASS,"Normal inventory key and focused search retain existing route");
        check(keys.press(true,InputConstants.KEY_E,false)==CONSUME,"E does not close when remapped");
        check(keys.press(true,InputConstants.KEY_F,true)==CLOSE,"Remapped inventory key closes History");
        check(keys.release(InputConstants.KEY_F),"Remapped release");
        check(keys.press(true,InputConstants.KEY_UP,false)==UP&&keys.press(true,InputConstants.KEY_DOWN,false)==DOWN,"Native arrow scroll");
        check(keys.press(true,InputConstants.KEY_PAGEUP,false)==PAGE_UP&&keys.press(true,InputConstants.KEY_PAGEDOWN,false)==PAGE_DOWN,"Native page keys");
        check(keys.press(true,InputConstants.KEY_LEFT,false)==LEFT&&keys.press(true,InputConstants.KEY_RIGHT,false)==RIGHT,"Native tab movement");
        var source=java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/sss/cryptoeconomy/LaptopShopScreen.java"));
        check(source.contains("MenuCloseKeys.inventory(minecraft,key,scan)"),"Actual native configured-binding route");
        check(source.contains("if(historyKeys.release(key)||historyOpen)return true;")&&source.contains("if(historyOpen||historyKeys.closeHeld())return true;"),"Actual release and character guards");
        check(source.contains("requestClose(\"back\"")&&source.contains("closeNow(\"back\"")&&source.contains("wasHistory?this::closeHistory:this::back"),"History and catalogue share release/keyboard close with captured destination");
        check(source.contains("releaseClose(closeBox().has(x,y))")&&!source.contains("menuNavigation.rendered()"),"Neither History nor catalogue close waits on a frame");
        check(source.contains("inventoryClose&&(search==null||!search.isFocused())")&&source.contains("MenuCloseKeys.accept(key)"),"Catalogue inventory binding respects search and repeat latch");
        var wallet=java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/sss/cryptoexchange/client/ExchangeScreen.java"));
        check(wallet.contains("requestClose(\"header_close\"")&&wallet.contains("closeNow(\"header_close\"")&&wallet.contains("queueHeaderClose(true,false)")&&wallet.contains("onClick(double x,double y){queueHeaderClose(false,true);}")&&wallet.contains("onPress(){queueHeaderClose(false,false);}"),"Wallet keyboard and native X share immediate lifecycle");
        check(wallet.contains("releaseClose(headerCloseArea!=null&&headerCloseArea.contains(x,y))")&&wallet.contains("inventoryClose&&!fieldFocused")&&wallet.contains("inventoryClose&&fieldFocused"),"Wallet release inside and focused text can type configured inventory shortcut");
        System.out.println("Shop History native keyboard, remapping, repeat guard and normal focus routing passed.");
    }
}
