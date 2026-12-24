package com.sss.mining;

import java.nio.file.Files;
import java.nio.file.Path;

/** Source-wiring guard; native container-screen extraction and gradient remain owned by Minecraft. */
public final class RigBackdropPortTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path base=Path.of("src/main/java/com/sss/mining");
        String screen=Files.readString(base.resolve("RigScreen.java"));
        String client=Files.readString(base.resolve("Client.java"));
        String rig=Files.readString(base.resolve("Rig.java"));
        String panel=Files.readString(base.resolve("Panel.java"));
        check(screen.contains("extends AbstractContainerScreen<Panel>"),"native container screen");
        int begin=screen.indexOf("public void extractBackground(");
        int end=screen.indexOf("private void renderBg(",begin);
        check(begin>=0&&end>begin,"native background extraction hook");
        String background=screen.substring(begin,end);
        int dim=background.indexOf("super.extractBackground(graphics,mouseX,mouseY,partial)");
        int gui=background.indexOf("renderBg(graphics,partial,mouseX,mouseY)");
        check(dim>=0&&gui>dim,"native dim occurs before the custom panel");
        check(!screen.contains("extractBlurredBackground(")&&!screen.contains("extractTransparentBackground("),"no duplicate or forced background extraction");
        check(client.contains("event.register(Mining.MENU.get(),RigScreen::new)"),"all rig variants use one registered screen");
        check(rig.contains("new Panel(id,inv,this)")&&panel.contains("super(Mining.MENU.get(),id)"),"all three machines share the rig menu");
        System.out.println("RigBackdropPortTest PASS: native backdrop ordering and shared rig screen wiring.");
    }
}
