package com.sss.cryptoeconomy.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.sdl.SDLMouse;

/** Keeps established zero-based button policies separate from SDL's native event numbering. */
public final class GuiInput {
    private GuiInput(){}
    /** Old Font accepted plain RGB; native 26.3 extraction requires explicit ARGB. */
    public static int legacyTextColor(int color){return (color&0xfc000000)==0?color|0xff000000:color;}
    public static int legacyButton(int nativeButton){
        if(nativeButton==InputConstants.MOUSE_BUTTON_LEFT)return 0;
        if(nativeButton==InputConstants.MOUSE_BUTTON_RIGHT)return 1;
        if(nativeButton==InputConstants.MOUSE_BUTTON_MIDDLE)return 2;
        return nativeButton>=4?nativeButton-1:-1;
    }
    public static boolean held(int button){
        int mask=switch(button){case 0->SDLMouse.SDL_BUTTON_LMASK;case 1->SDLMouse.SDL_BUTTON_RMASK;case 2->SDLMouse.SDL_BUTTON_MMASK;default->button>=3&&button<=7?1<<button:0;};
        return (SDLMouse.SDL_GetMouseState(null,null)&mask)!=0;
    }
    public static MouseButtonEvent leftClick(double x,double y){return new MouseButtonEvent(x,y,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));}
}
