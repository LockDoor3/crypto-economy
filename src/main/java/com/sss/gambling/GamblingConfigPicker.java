package com.sss.gambling;

import com.sss.cryptoeconomy.LaptopClientSettings;
import com.sss.cryptoeconomy.UnifiedConfig;
import com.mojang.logging.LogUtils;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Scope selection for Forge's mod Config button. World settings are opened only on demand. */
final class GamblingConfigPicker extends Screen {
    private static final int CLIENT = 0, SERVER = 1;
    private static final int SECTION = 0xff72ce96, EDGE = 0xff38414d, FILL = 0xe9181e27;
    private final Screen parent;
    private final Card[] cards = new Card[2];
    private Button serverButton, serverReset;
    private String previousServerScope;
    private Component problem;

    private record Card(int x, int y, int w, int h, int actionW, int resetW) {
        int right() { return x + w; }
        int resetX() { return right() - 6 - resetW; }
        int actionX() { return resetX() - 4 - actionW; }
        boolean contains(int mx, int my) { return mx >= x && mx < right() && my >= y && my < y + h; }
    }

    GamblingConfigPicker(Screen parent) {
        super(label("picker_title"));
        this.parent = parent;
    }

    static Component label(String key) { return Component.translatable("gambling.config." + key); }

    static void centerHeading(GuiGraphicsExtractor g, Font font, Component title, int left, int width, int y, int color) {
        if (width <= 0) return;
        var bold = title.copy().withStyle(ChatFormatting.BOLD);
        var visible = font.substrByWidth(bold, width);
        g.centeredText(font,Language.getInstance().getVisualOrder(visible),left + width / 2,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color));
    }

    private boolean remote() {
        return minecraft.getSingleplayerServer() == null && minecraft.getConnection() != null;
    }

    @Override protected void init() {
        int footer = height - 27;
        int room = Math.max(1, Math.min(418, width - 24));
        int left = (width - room) / 2;
        int stride = Math.max(1, Math.min(65, (footer - 34) / 2));
        int top = Math.max(27, (footer + 27 - 2 * stride) / 2);
        int cardHeight = Math.max(1, Math.min(42, stride - 14));
        int actionW = Math.min(88, Math.max(1, room / 3));
        int actionH = Math.max(1, Math.min(20, cardHeight - 4));
        int resetW = Math.max(1, Math.min(actionH, room / 6));
        for (int i = 0; i < cards.length; i++) {
            int kind = i, y = top + i * stride + 11;
            Card card = cards[i] = new Card(left, y, room, cardHeight, actionW, resetW);
            int actionY = y + (cardHeight - actionH) / 2;
            Component name = label(i == CLIENT ? "client_configuration" : "server_configuration");
            Button entry = addRenderableWidget(new ActionButton(card.actionX(), actionY, actionW, actionH, name,
                    false, () -> open(kind)));
            Button reset = addRenderableWidget(new ActionButton(card.resetX(), actionY, resetW, actionH, name,
                    true, () -> confirmReset(kind)));
            reset.setTooltip(Tooltip.create(label("reset_tooltip")));
            if (i == SERVER) {
                serverButton = entry;
                serverReset = reset;
            } else entry.setTooltip(Tooltip.create(label("client_hint")));
        }
        previousServerScope = null;
        updateServerButton();
        int backW = Math.min(114, Math.max(1, width - 16));
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds((width - backW) / 2, footer, backW, 20).build());
    }

    private void updateServerButton() {
        if (serverButton == null) return;
        String scope = remote() ? "remote" : minecraft.getSingleplayerServer() != null ? "world" : "defaults";
        if (!scope.equals(previousServerScope)) {
            previousServerScope = scope;
            serverButton.active = serverReset.active = !"remote".equals(scope);
            serverButton.setTooltip(Tooltip.create(label(scope)));
            serverReset.setTooltip(Tooltip.create(label(serverReset.active ? "reset_tooltip" : "remote")));
        }
    }

    private void open(int kind) {
        if (kind == CLIENT) minecraft.gui.setScreen(new ClientOptions(this));
        else if (!remote()) minecraft.gui.setScreen(new GamblingConfigScreen(minecraft, this));
    }

    private void confirmReset(int kind) {
        if (kind == SERVER && remote()) return;
        final var openedServer = minecraft.getSingleplayerServer();
        final var openedConnection = minecraft.getConnection();
        problem = null;
        minecraft.gui.setScreen(new ConfirmScreen(approved -> {
            if (!approved) {
                minecraft.gui.setScreen(this);
                return;
            }
            if (kind == SERVER) {
                if (!remote() && minecraft.getSingleplayerServer() == openedServer
                        && minecraft.getConnection() == openedConnection) {
                    minecraft.gui.setScreen(new GamblingConfigScreen(minecraft, this, true));
                } else minecraft.gui.setScreen(this);
            } else {
                try {
                    LaptopClientSettings.resetClientOptions();
                } catch (RuntimeException error) {
                    LogUtils.getLogger().warn("Could not save default Crypto Economy client settings", error);
                    problem = label("reset_failed");
                }
                minecraft.gui.setScreen(this);
            }
        }, label("reset_title"), label(kind == CLIENT ? "reset_client_confirmation" : "reset_server_confirmation"),
                label("reset"), Component.translatable("gui.cancel")));
    }

    @Override public void tick() { updateServerButton(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float partial) {
        centerHeading(g, font, title, 8, width - 16, 10, 0xffffff);
        for (int i = 0; i < cards.length; i++) {
            Card card = cards[i];
            boolean client = i == CLIENT;
            Component heading = label(client ? "client_configurations" : "server_configurations");
            Component name = label(client ? "client_configuration" : "server_configuration");
            String filename = java.nio.file.Path.of(client ? UnifiedConfig.CLIENT_FILE : UnifiedConfig.SERVER_FILE).getFileName().toString();
            centerHeading(g, font, heading, card.x(), card.w(), card.y() - 11, SECTION);
            g.fill(card.x(), card.y(), card.right(), card.y() + card.h(), EDGE);
            if (card.w() > 2 && card.h() > 2) g.fill(card.x() + 1, card.y() + 1, card.right() - 1,
                    card.y() + card.h() - 1, card.contains(x, y) ? 0xf2212935 : FILL);
            boolean icon = card.w() >= 126 && card.h() >= 19;
            int textX = card.x() + (icon ? 28 : 5);
            int textRoom = card.actionX() - 6 - textX;
            if (icon) drawDocument(g, card.x() + 8, card.y() + (card.h() - 14) / 2, client);
            boolean twoLines = card.h() >= 26;
            int textY = card.y() + (card.h() - (twoLines ? 21 : font.lineHeight)) / 2;
            if (textRoom > 0) {
                g.text(font,clipped(name, textRoom),textX,textY,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffedf2fa),false);
                if (twoLines) drawFilename(g, filename, textX, textY + 12, textRoom);
            }
        }
        if (problem != null) g.centeredText(font,clipped(problem, width - 16),width / 2,height - 38,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffffb1a9));
        // Screen.render would render/blur the background a second time in 1.21.1.
        for (var widget : renderables) widget.extractRenderState(g, x, y, partial);
    }

    private String clipped(Component text, int space) {
        String value = text.getString();
        if (space <= 0) return "";
        if (font.width(value) <= space) return value;
        String suffix = "\u2026";
        return space <= font.width(suffix) ? "" :
                font.plainSubstrByWidth(value, space - font.width(suffix)) + suffix;
    }

    private void drawFilename(GuiGraphicsExtractor g, String filename, int x, int y, int room) {
        float scale = Math.min(1, room / (float) Math.max(1, font.width(filename)));
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(x),(float)(y));
            g.pose().scale((float)(scale),(float)(scale));
            g.text(font,filename,0,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffa4afbe),false);
        } finally {
            g.pose().popMatrix();
        }
    }

    // Original, small pixel drawings: paper with a scope-colored rule, a pencil, and a reset arrow.
    private static final String[] DOCUMENT = {
            "111111111...", "1222222221..", "12222222551.", "122222225551",
            "133333333321", "122222222221", "122444444221", "122222222221",
            "122444442221", "122222222221", "122444442221", "122222222221",
            "155555555551", "111111111111"
    };
    private static final String[] PENCIL = {
            "......44.",".....4444","....34444","...23344.","..22334..",
            ".12223...","11222....","5111.....","55......."
    };
    private static final String[] RESET = {
            "..11111..",".1122211.","112...211","12.....21",
            "12..11221","12..12221","121..1121","112211.11",".11111..."
    };

    private static void drawDocument(GuiGraphicsExtractor g, int x, int y, boolean client) {
        pixels(g, x, y, DOCUMENT, 0xff4b4443, 0xffeee6d4, client ? 0xff67ba7d : 0xffa77bd5,
                0xffb5ada4, 0xff988b81);
    }

    @SuppressWarnings("deprecation") // Batch same-color runs; the vanilla button renders independently.
    private static void pixels(GuiGraphicsExtractor g, int x, int y, String[] rows, int... ink) {
        ((Runnable)(() -> {
            for (int row = 0; row < rows.length; row++) {
                String cells = rows[row];
                for (int at = 0; at < cells.length();) {
                    char cell = cells.charAt(at);
                    int end = at + 1;
                    while (end < cells.length() && cells.charAt(end) == cell) end++;
                    if (cell != '.') g.fill(x + at, y + row, x + end, y + row + 1, ink[cell - '1']);
                    at = end;
                }
            }
        })).run();
    }

    private static final class ActionButton extends Button {
        private final boolean reset;

        ActionButton(int x, int y, int w, int h, Component name, boolean reset, Runnable action) {
            super(x, y, w, h, label(reset ? "reset" : "modify"), ignored -> action.run(),
                    button -> name.copy().append(": ").append(button.get()));
            this.reset = reset;
        }

        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial) {
            extractDefaultSprite(g);Font font=net.minecraft.client.Minecraft.getInstance().font;int color=active?0xffffffff:0xffa0a0a0;
            int x = getX(), y = getY();
            if (reset) {
                if (width >= 11 && height >= 11) pixels(g, x + (width - 9) / 2, y + (height - 9) / 2, RESET,
                        active ? 0xff743040 : 0xff51454d,
                        !active ? 0xff88727d : isHoveredOrFocused() ? 0xffff9197 : 0xffec6a73);
                else extractDefaultLabel(g.textRendererForWidget(this,GuiGraphicsExtractor.HoveredTextEffects.NONE));
                return;
            }
            boolean icon = width >= 45 && height >= 12;
            if (icon) pixels(g, x + 5, y + (height - 9) / 2, PENCIL,
                    0xff98692f, 0xffedb94e, 0xffadb4bf, 0xffd98996, 0xff66717d);
            String name = getMessage().getString();
            int left = x + (icon ? 16 : 3), room = Math.max(1, x + width - 4 - left);
            float scale = Math.min(1, room / (float) Math.max(1, font.width(name)));
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(left + (room - font.width(name) * scale) / 2),(float)(y + (height - font.lineHeight * scale) / 2));
                g.pose().scale((float)(scale),(float)(scale));
                g.text(font,name,0,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),true);
            } finally {
                g.pose().popMatrix();
            }
        }
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput){
        boolean inventory=com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput);
        boolean textFocused=com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this);
        if(ceInput.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||inventory&&!textFocused){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(ceInput.key()))onClose();
            return true;
        }
        boolean handled=super.keyPressed(ceInput);
        return handled||inventory&&textFocused;
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    /** Local changes update the client spec immediately, independent of world/server access. */
    private static final class ClientOptions extends Screen {
        private static final int TOP=45, ROW=25;
        private final Screen parent;
        private int scroll,left,room,displayedScroll;
        private final com.sss.cryptoeconomy.SmoothScrollPosition scrollMotion=new com.sss.cryptoeconomy.SmoothScrollPosition();
        private final net.minecraft.client.gui.components.AbstractWidget[] preferenceWidgets=new net.minecraft.client.gui.components.AbstractWidget[6];

        ClientOptions(Screen parent){
            super(label("client_configuration"));
            this.parent=parent;
        }

        @Override protected void init(){rebuild();}
        private int bottom(){return height-36;}
        private int preferenceCount(){return LaptopClientSettings.jadeAvailable()?5:4;}
        private int contentHeight(){return (preferenceCount()+1)*ROW;}
        private int maxScroll(){return Math.max(0,contentHeight()-Math.max(0,bottom()-TOP));}
        private int rowY(int row){return TOP+row*ROW-displayedScroll;}
        private boolean rowVisible(int row){return rowY(row)>=TOP&&rowY(row)+20<=bottom();}
        private int actionWidth(){return Math.max(12,Math.min(92,(room-7)/3));}
        private int actionX(){return left+room-7-actionWidth();}

        private static Component name(int row){
            return switch(row){
                case 1->Component.translatableWithFallback("gambling.config.client_hud","HUD balance");
                case 2->LaptopClientSettings.placementCaption();
                case 3->Component.translatableWithFallback("gambling.config.client_style","Balance style");
                case 5->Component.translatableWithFallback("gambling.config.client_jade_prices","Block prices in Jade");
                default->Component.translatableWithFallback("gambling.config.client_prices","Prices outside Shop");
            };
        }
        private static Component state(boolean on){
            return Component.translatable(on?"options.on":"options.off")
                    .withStyle(on?ChatFormatting.GREEN:ChatFormatting.RED);
        }

        private void rebuild(){
            clearWidgets();
            setFocused(null);
            left=Math.max(8,(width-360)/2);
            room=width-2*left;
            scroll=Mth.clamp(scroll,0,maxScroll());
            displayedScroll=Mth.clamp(displayedScroll,0,maxScroll());scrollMotion.snap(displayedScroll);
            java.util.Arrays.fill(preferenceWidgets,null);
            preference(1,()->state(LaptopClientSettings.balanceEnabled()),LaptopClientSettings::toggleBalance);
            preference(2,()->Component.translatableWithFallback("selectWorld.edit","Edit"),
                    ()->LaptopClientSettings.openPlacement(minecraft,this));
            preference(3,LaptopClientSettings::styleValue,LaptopClientSettings::cycleStyle);
            preference(4,()->state(LaptopClientSettings.pricesEnabled()),LaptopClientSettings::togglePrices);
            if(LaptopClientSettings.jadeAvailable())
                preference(5,()->state(LaptopClientSettings.jadePricesEnabled()),LaptopClientSettings::toggleJadePrices);
            int backW=Math.min(114,Math.max(1,width-16));
            addRenderableWidget(Button.builder(Component.translatable("gui.back"),b->onClose())
                    .bounds((width-backW)/2,height-27,backW,20).build());
        }

        private void preference(int row,Supplier<Component> caption,Runnable action){
            var widget=addRenderableWidget(Button.builder(caption.get(),button->{
                action.run();
                button.setMessage(caption.get());
            }).createNarration(ignored->Component.translatable("options.generic_value",name(row),caption.get()))
                    .bounds(actionX(),rowY(row),actionWidth(),20).build());
            preferenceWidgets[row]=widget;widget.visible=rowVisible(row);widget.active=widget.visible;
        }

        private void updateScrollPosition(){
            scrollMotion.update(scroll,maxScroll(),System.nanoTime());
            int next=(int)Math.round(scrollMotion.position());if(next==displayedScroll)return;
            displayedScroll=next;
            for(int row=1;row<preferenceWidgets.length;row++){
                var widget=preferenceWidgets[row];if(widget==null)continue;
                widget.setY(rowY(row));widget.visible=rowVisible(row);widget.active=widget.visible;
                if(!widget.visible&&getFocused()==widget)setFocused(null);
            }
        }

        @Override public boolean mouseScrolled(double x, double y, double horizontalAmount, double amount){
            if(amount==0||y<TOP||y>=bottom()||maxScroll()==0)return super.mouseScrolled(x, y, horizontalAmount, amount);
            int step=Math.max(1,Math.min(ROW,bottom()-TOP-19));
            int next=Mth.clamp(scroll-(int)Math.signum(amount)*step,0,maxScroll());
            if(next!=scroll){scroll=next;setFocused(null);}
            return true;
        }

        @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float partial){
            updateScrollPosition();
                centerHeading(g,font,title,8,width-16,10,0xffffff);
            var subtitle=label("client_hint");
            g.centeredText(font,font.plainSubstrByWidth(subtitle.getString(),width-16),width/2,24,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xcacaca));
            if(rowVisible(0))g.fill(left,rowY(0)+17,left+Math.max(1,room-7),rowY(0)+18,0xff30363d);
            int available=Math.max(0,actionX()-left-6);
            for(int row=1;row<=preferenceCount();row++)if(rowVisible(row)&&available>0)
                g.text(font,font.plainSubstrByWidth(name(row).getString(),available),left,rowY(row)+6,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(0xffffff));
            int visible=bottom()-TOP;
            if(visible>0&&maxScroll()>0){
                int thumb=Math.min(visible,Math.max(8,visible*visible/contentHeight()));
                int offset=(visible-thumb)*displayedScroll/maxScroll();
                com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,GamblingTheme.economyPalette(null),left+room-7,TOP,7,visible,TOP+offset,thumb,false);
            }
            // Screen.render would render/blur the background a second time in 1.21.1.
        for (var widget : renderables) widget.extractRenderState(g, x, y, partial);
        }

        @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput){
            boolean inventory=com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput);
            boolean textFocused=com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this);
            if(ceInput.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||inventory&&!textFocused){
                if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(ceInput.key()))onClose();
                return true;
            }
            boolean handled=super.keyPressed(ceInput);
            return handled||inventory&&textFocused;
        }
        @Override public void onClose(){minecraft.gui.setScreen(parent);}
        @Override public boolean isPauseScreen(){return false;}
    }
}
