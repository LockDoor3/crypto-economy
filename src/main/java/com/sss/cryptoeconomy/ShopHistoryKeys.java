package com.sss.cryptoeconomy;

import com.mojang.blaze3d.platform.InputConstants;

/** History consumes only its own keys and the held close gesture, never the catalogue's next independent key. */
final class ShopHistoryKeys {
    enum Action { PASS, CONSUME, CLOSE, UP, DOWN, PAGE_UP, PAGE_DOWN, LEFT, RIGHT }
    private int closingKey=-1;

    Action press(boolean history,int key,boolean inventoryMatches){
        if(closingKey!=-1&&closingKey==key)return Action.CONSUME;
        if(!history)return Action.PASS;
        if(key==InputConstants.KEY_ESCAPE||inventoryMatches){
            closingKey=key;
            return Action.CLOSE;
        }
        return switch(key){
            case InputConstants.KEY_UP -> Action.UP;
            case InputConstants.KEY_DOWN -> Action.DOWN;
            case InputConstants.KEY_PAGEUP -> Action.PAGE_UP;
            case InputConstants.KEY_PAGEDOWN -> Action.PAGE_DOWN;
            case InputConstants.KEY_LEFT -> Action.LEFT;
            case InputConstants.KEY_RIGHT -> Action.RIGHT;
            default -> Action.CONSUME;
        };
    }

    boolean release(int key){
        if(closingKey==-1||closingKey!=key)return false;
        closingKey=-1;return true;
    }

    boolean closeHeld(){return closingKey!=-1;}
}
