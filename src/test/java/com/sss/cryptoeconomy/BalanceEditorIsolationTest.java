package com.sss.cryptoeconomy;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Test the mapped, compiled client entry points without a window or a running server. */
public final class BalanceEditorIsolationTest {
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
    private static ClassNode read(Class<?> clazz) throws Exception {
        var node = new ClassNode();
        try (InputStream in = clazz.getResourceAsStream("/" + clazz.getName().replace('.', '/') + ".class")) {
            new ClassReader(Objects.requireNonNull(in)).accept(node, ClassReader.SKIP_DEBUG);
        }
        return node;
    }
    private static List<String> calls(Class<?> clazz, String method) throws Exception {
        MethodNode m = read(clazz).methods.stream().filter(it -> it.name.equals(method)).findFirst().orElseThrow();
        var result = new ArrayList<String>();
        for (var instruction : m.instructions) {
            if (instruction instanceof MethodInsnNode call) result.add(call.owner + "." + call.name);
        }
        return result;
    }
    public static void main(String[] args) throws Exception {
        Class<?> editor = Class.forName(LaptopClientSettings.class.getName() + "$BalancePositionScreen", false,
                BalanceEditorIsolationTest.class.getClassLoader());
        check(editor.getSuperclass() == Screen.class, "editor must not inherit a container or render its overlays");
        check(!AbstractContainerScreen.class.isAssignableFrom(editor), "JEI container handler would match editor");
        check(calls(LaptopScreen.class, "openBalancePosition").contains("com/sss/cryptoeconomy/LaptopClientSettings.openPlacement"),
                "laptop must use the same standalone host as mod settings");
        var paint = calls(editor, "extractRenderState");
        int dim = paint.indexOf("net/minecraft/client/gui/GuiGraphicsExtractor.fill");
        int preview = paint.indexOf("com/sss/cryptoeconomy/LaptopBalancePosition.render");
        int widgets = paint.indexOf("net/minecraft/client/gui/screens/Screen.extractRenderState");
        check(dim >= 0 && dim < preview && preview < widgets, "order: dim, preview, editor controls");
        check(paint.stream().noneMatch(n -> n.endsWith(".extractBackground") || n.endsWith(".extractBlurredBackground")),
                "editor must not invoke vanilla background/blur");
        for (var method : read(editor).methods) if (method.name.equals("extractBackground"))
            check(calls(editor,"extractBackground").isEmpty(), "inherited background pass must not repaint the editor");
        check(calls(editor, "onClose").stream().anyMatch(n -> n.endsWith(".parentAvailable")), "cannot restore stale server menu");
        check(calls(editor, "save").stream().anyMatch(n -> n.endsWith(".apply")), "Apply still commits the position");
        check(calls(editor, "onClose").stream().noneMatch(n -> n.endsWith(".apply")), "Cancel and Esc must not save");
        var hud = calls(HudBalanceOverlay.class, "hideHudForPositionEditor");
        check(hud.stream().anyMatch(n -> n.endsWith(".isBalancePlacementScreen")), "HUD suppression needs the local screen guard");
        check(!LaptopClientSettings.isBalancePlacementScreen(null), "gameplay HUD remains untouched");
        System.out.println("PASS: standalone editor, no JEI container target, single dim/preview pass, isolated HUD and exit routes");
    }
}
