package com.sss.cryptoeconomy.client;

import com.mojang.blaze3d.platform.InputConstants;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** No native window: tests SDL translation and actual deferred mesh/text wiring. */
public final class NativeGuiCompatibilityTest {
    private static void require(boolean value,String why){if(!value)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        require(GuiInput.legacyButton(InputConstants.MOUSE_BUTTON_LEFT)==0,"native SDL left -> legacy click policy");
        require(GuiInput.legacyButton(InputConstants.MOUSE_BUTTON_RIGHT)==1,"native SDL right -> legacy click policy");
        require(GuiInput.legacyButton(InputConstants.MOUSE_BUTTON_MIDDLE)==2,"native SDL middle -> camera hold policy");
        require(GuiInput.legacyButton(InputConstants.MOUSE_BUTTON_4)==3&&GuiInput.legacyButton(InputConstants.MOUSE_BUTTON_8)==7,"extra native mouse buttons preserve old binding indices");
        require(GuiInput.leftClick(12.5,17.0).button()==InputConstants.MOUSE_BUTTON_LEFT,"native synthetic click uses SDL code");
        int checks=0;
        for(int alpha=0;alpha<=255;alpha++)for(int rgb:new int[]{0,0x4090ff,0xffffff,0x123456}){
            int value=(alpha<<24)|rgb;int expected=alpha<4?0xff000000|rgb:value;
            require(GuiInput.legacyTextColor(value)==expected,"legacy Font ARGB compatibility");checks++;
        }
        var node=new ClassNode();try(var in=NativeGuiCompatibilityTest.class.getResourceAsStream("/com/sss/cryptoeconomy/client/GuiMesh.class")){new ClassReader(in).accept(node,0);}
        boolean submit=false,scissor=false;
        for(var method:node.methods)for(var ins:method.instructions)if(ins instanceof MethodInsnNode call){
            if(call.name.equals("submitGuiElementRenderState"))submit=true;
            if(call.name.equals("peekScissorStack"))scissor=true;
            require(!call.owner.startsWith("org/lwjgl/opengl/"),"deferred mesh cannot issue direct GL");
        }
        require(submit&&scissor,"actual native GUI mesh captures scissor and submits render state");
        System.out.println("Native GUI compatibility PASS: "+checks+" text colors and SDL/mesh wiring.");
    }
}
