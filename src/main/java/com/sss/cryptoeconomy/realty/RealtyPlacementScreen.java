package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.OwnedPanelWidgets;

import com.sss.cryptoeconomy.DiagnosticProbe;

import com.sss.cryptoeconomy.client.EconomyStyle;
import static com.sss.cryptoeconomy.realty.RealtyPlacementData.*;
import com.sss.gambling.GamblingTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

@net.neoforged.fml.common.EventBusSubscriber(modid=com.sss.cryptoeconomy.CryptoEconomy.ID,
        value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class RealtyPlacementScreen extends Screen implements com.sss.cryptoeconomy.client.UiEditBridge.Page, OwnedPanelWidgets.Owner {
    private final OwnedPanelWidgets ownedPanelWidgets=new OwnedPanelWidgets();
    @Override public OwnedPanelWidgets ownedPanelWidgets(){return ownedPanelWidgets;}

    private final com.sss.cryptoeconomy.client.MenuNavigationPress menuNavigation = new com.sss.cryptoeconomy.client.MenuNavigationPress(
            () -> minecraft != null && minecraft.gui.screen() == this && !com.sss.cryptoeconomy.client.UiEditBridge.previewing(this),()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private static final String[] PREVIEW_KEYS={"free","match","occupied"};
    private static final int[] PREVIEW_INKS={0xff87d1ff,0xff8fcfab,0xffff6352};
    private final Screen catalog;
    RealtyHeader materialsHeader(){return catalog instanceof RealtyCatalogScreen c?c.header():new RealtyHeader();}
    private final LitematicReader.Blueprint blueprint;
    private final List<PlacementButton> positioning=new ArrayList<>();
    private record Translation(java.util.function.Supplier<Direction> direction, String hint) {}
    private boolean previousTranslationShift;
    private final java.util.Map<PlacementButton, Translation> translations = new java.util.IdentityHashMap<>();
    private final RealtyBuild.Offer offer;
    RealtyRemoteClient.Handle remoteHandle;
    private java.util.UUID remoteTicket;
    private int remoteRetry;
    private boolean remotePending;
    private RealtyMultiplayer.Placement remotePose(){return new RealtyMultiplayer.Placement(origin,turn,mirror,speed,replaceBlocks,fullReplace,java.util.Set.copyOf(hiddenMaterials));}
    private void remoteQuote(int expected,boolean periodic){
        var client=Minecraft.getInstance();var local=client.player;var world=client.level;
        remotePending=true;remoteRetry=0;
        RealtyRemoteClient.quote(remoteHandle.id(),remotePose()).whenComplete((v,e)->{
            if(left||expected!=revision||client.gui.screen()!=this||client.player!=local||client.level!=world)return;
            remotePending=false;sitePending=false;if(periodic&&(reviewing||processing))return;
            if(e!=null||v==null){remoteTicket=null;applyQuote(null);siteTicks=0;return;}
            remoteTicket=v.ticket();applyQuote(new Quoted(v.quote(),new Site(v.afford(),v.blocked(),v.blocker(),v.speedSnapshot())));
            quotedReplacements=v.replacementCount();
        });
    }
    private BlockPos origin;
    private Direction facing;
    private PlacementButton submit, mode, replace, full, back, materials, reviewBack, reviewBuild;
    private RealtyPanelLayout panelLayout;
    private final java.util.EnumMap<RealtySpeed,PlacementButton> speedButtons=new java.util.EnumMap<>(RealtySpeed.class);
    private PlacementButton speedBack;
    private boolean selectingSpeed;
    private long speedPreviewStart,speedPreviewElapsed;
    private record HoverHint(List<Component> lines,int x,int y){}
    private HoverHint hoverHint;
    private RealtyMaterialsScreen materialScreen;
    private final RealtyMaterialHiding<net.minecraft.resources.Identifier> visibility=new RealtyMaterialHiding<>();
    private final java.util.Set<net.minecraft.resources.Identifier> hiddenMaterials=visibility.hidden();
    private List<MaterialRow> materialRows=List.of();
    private int materialRevision;
    private static final int EAGER_MATERIAL_CELLS=25_000;
    private volatile int filterRevision;
    private int requestedFilter=-1;
    private LitematicReader.Blueprint readyFilter;
    private static final java.util.concurrent.ExecutorService FILTER_WORKER=java.util.concurrent.Executors.newSingleThreadExecutor(r->{
        var thread=new Thread(r,"Eco schematic material filter");thread.setDaemon(true);return thread;
    });
    private Long materialsLabor, materialsOrderFee;
    private boolean materialsLoading;
    private record MaterialsView(List<MaterialRow> rows,Long labor,Long orderFee,Long siteMaterials) {}
    private RealtyQuote.Quote quote;
    private record Site(boolean affordable,boolean blocked,RealtyBuild.Blocker blocker,RealtySpeedSnapshot speedSnapshot){
        Site(boolean affordable,boolean blocked,RealtyBuild.Blocker blocker){this(affordable,blocked,blocker,null);}
    }
    private long speedSnapshotReceived;
    private record Quoted(RealtyQuote.Quote quote,Site site){}
    private Site site;
    private List<LitematicReader.Cell> quotedCells=List.of();
    private List<BlockPos> quotedAir=List.of();
    private int siteTicks;
    private boolean sitePending;
    private java.util.UUID requestId;
    private Component status=Component.empty();
    private final RealtyPlacementFeedback feedback=new RealtyPlacementFeedback();
    private int x,y,w,h,turn,diagnosticY,quoteDelayTicks;
    private volatile int revision; // stale heavy previews can be discarded on the server before inspecting
    private boolean mirror,replaceBlocks,fullReplace,reviewing,processing;
    private RealtySpeed speed=RealtySpeed.NORMAL;
    private boolean previewSizeBlocked;
    private int selectedCells;
    private volatile boolean left;
    private long lookWindow;
    private net.minecraft.world.phys.Vec3 lookStart;
    private boolean movedDuringLook;
    private int quotedReplacements;

    RealtyPlacementScreen(Screen catalog,LitematicReader.Blueprint blueprint,RealtyBuild.Offer offer,BlockPos target,Direction facing){
        super(t("preview"));
        this.catalog=catalog;
        this.blueprint=blueprint;
        this.offer=offer;
        this.facing=facing;
        this.origin=offer.range.stayOrMove(offer.range.center(),target);
    }

    private static Component t(String key,Object... values){
        return Component.translatable("crypto_economy.realty."+key,values);
    }

    @Override public boolean isPauseScreen(){return false;}

    @Override protected void init(){
        ownedPanelWidgets.begin(children());
        try{
            menuNavigation.cancel();
            if(minecraft==null||minecraft.player==null)return;
            if(!insideWorld(origin))origin=offer.range.center();
            // Keep the preview visible: controls live in one compact panel, clear of the world center.
            reviewing=false; // resizing or returning from materials invalidates the displayed confirmation
            positioning.clear();
            translations.clear();
            if(!fits()) { submit=null; ++revision; RealtyPreview.clear(); return; }
            int panelBudget=RealtyPlacementFeedback.panelBudget(height,font.lineHeight+2);
            var layout=panelLayout=RealtyPanelLayout.forHeight(panelBudget);
            w=Math.min(194,Math.max(136,width/2-12)); h=layout.height();
            x=Math.max(4,width-w-8); y=layout.panelTop(panelBudget);
            diagnosticY=layout.diagnosticY(font.lineHeight);
            var moves=java.util.stream.IntStream.range(0,9).mapToObj(i->layout.moveCell(x,y,w,i)).toList();
            addMove(moves.get(0).x(),moves.get(0).y(),moves.get(0).width(),moves.get(0).height(),"↶","rotate_left",()->turn=(turn+3)&3);
            addTranslation(moves.get(1).x(),moves.get(1).y(),moves.get(1).width(),moves.get(1).height(),"↑","forward",()->facing);
            addMove(moves.get(2).x(),moves.get(2).y(),moves.get(2).width(),moves.get(2).height(),"↷","rotate_right",()->turn=(turn+1)&3);
            addTranslation(moves.get(3).x(),moves.get(3).y(),moves.get(3).width(),moves.get(3).height(),"←","left",()->facing.getCounterClockWise());
            addMove(moves.get(4).x(),moves.get(4).y(),moves.get(4).width(),moves.get(4).height(),"⇄","mirror",()->mirror=!mirror);
            addTranslation(moves.get(5).x(),moves.get(5).y(),moves.get(5).width(),moves.get(5).height(),"→","right",()->facing.getClockWise());
            addTranslation(moves.get(6).x(),moves.get(6).y(),moves.get(6).width(),moves.get(6).height(),"−","down",()->Direction.DOWN);
            addTranslation(moves.get(7).x(),moves.get(7).y(),moves.get(7).width(),moves.get(7).height(),"↓","backward",()->facing.getOpposite());
            addTranslation(moves.get(8).x(),moves.get(8).y(),moves.get(8).width(),moves.get(8).height(),"+","up",()->Direction.UP);
            int usable=w-16,bh=layout.buttonHeight();
            boolean compact=layout.compact();
            int split=(usable-4)/2, right=compact?x+12+split:x+8;
            int leftWidth=compact?split:usable, rightWidth=compact?usable-4-split:usable;
            mode=navigationControl(x+8,y+layout.row(0),leftWidth,bh,t("speed_setup"),null,"speed",this::openSpeed);
            replace=control(x+8,y+layout.row(1),leftWidth,bh,replaceLabel(),replaceHint(),()->{replaceBlocks=!replaceBlocks;changed();});
            full=control(right,y+layout.row(2),rightWidth,bh,fullLabel(),t("full_hint"),
                    ()->{fullReplace=!fullReplace;replace.setHint(replaceHint());changed();});
            back=navigationControl(x+8,y+layout.row(3),40,bh,t("back"),null,"back",this::backToCatalog);
            submit=control(x+52,y+layout.row(3),usable-44,bh,t("build"),null,this::requestBuild);
            materials=navigationControl(right,y+layout.row(4),rightWidth,bh,t("materials"),null,"materials",this::openMaterials);
            int rx=reviewX()+8, rw=reviewW()-16, half=(rw-4)/2, ry=reviewY()+reviewHeight()-25;
            reviewBack=navigationControl(rx,ry,half,17,t("back"),null,"review-back",this::leaveReview);
            reviewBuild=control(rx+half+4,ry,rw-half-4,17,t("full_confirm"),null,this::submitBuild);
            var speedBox = RealtySpeedLayout.of(width,height);
            speedButtons.clear();
            for(var choice:RealtySpeed.values()){
                var card=speedBox.option(choice.ordinal());
                var button=control(card.x(),card.y(),card.width(),card.height(),modeLabel(choice),null,()->chooseSpeed(choice));
                button.speedChoice=choice;
                if(choice==RealtySpeed.INSTANT)button.setHint(t("speed_instant_safety"));
                speedButtons.put(choice,button);
            }
            speedBack=navigationControl(speedBox.innerX(),speedBox.backY(),speedBox.innerWidth(),RealtySpeedLayout.BACK_HEIGHT,
                    t("back"),null,"speed-back",()->chooseSpeed(speed));
            showAndQuote();
            if(selectingSpeed)setFocused(speedButtons.get(speed));
        }finally{
            if(minecraft!=null&&minecraft.player!=null&&fits()&&selectingSpeed){
                var speedPanel=RealtySpeedLayout.of(width,height);
                ownedPanelWidgets.finish(children(),speedPanel.x(),speedPanel.y(),speedPanel.width(),speedPanel.height());
            }else ownedPanelWidgets.finish(children(),minecraft==null||minecraft.player==null||!fits()||panelLayout==null?null:new OwnedPanelWidgets.Bounds(x,y,w,h));
        }
    }

    private static final int REVIEW_HEIGHT=172;
    public String layoutPreviewPage(){return reviewing?"review":selectingSpeed?"speed":"placement";}
    public boolean canPreviewLayout(){return lookWindow==0&&!processing;}
    private boolean fits(){return width>=200&&height>=RealtyPanelLayout.MIN_GUI_HEIGHT;}
    private int reviewW(){return Math.min(300,width-16);}
    private int reviewX(){return (width-reviewW())/2;}
    private List<net.minecraft.util.FormattedCharSequence> reviewWarningLines(){
        return font.split(t("full_warning",quote==null?0:quote.cleared()),reviewW()-24);
    }
    private int reviewWarningExtra(){
        int freeRows=Math.max(0,(height-12-REVIEW_HEIGHT)/10);
        return 10*Math.min(freeRows,Math.max(0,reviewWarningLines().size()-3));
    }
    private int reviewHeight(){return REVIEW_HEIGHT+reviewWarningExtra();}
    private int reviewY(){return (height-reviewHeight())/2;}

    private void addMove(int x,int y,int side,int tall,String label,String hint,Runnable move){
        positioning.add(control(x,y,side,tall,Component.literal(label),t(hint),()->{move.run();changed();}));
    }

    private boolean insideWorld(BlockPos pos){
        return minecraft!=null && minecraft.level!=null && minecraft.level.dimension().equals(offer.dimension)
                && minecraft.level.isInWorldBounds(pos) && minecraft.level.getWorldBorder().isWithinBounds(pos);
    }

    private void addTranslation(int x,int y,int side,int tall,String label,String hint,
                                java.util.function.Supplier<Direction> direction){
        var button=control(x,y,side,tall,Component.literal(label),t(hint),()->{
            var candidate=RealtyPose.translationTarget(origin,direction.get(),net.minecraft.client.Minecraft.getInstance().hasShiftDown());
            if(!insideWorld(candidate))return;
            BlockPos accepted=offer.range.stayOrMove(origin,candidate);
            if(!origin.equals(accepted)){origin=accepted;changed();}
        });
        positioning.add(button);
        translations.put(button,new Translation(direction,hint));
    }

    private PlacementButton control(int bx,int by,int bw,int bh,Component text,Component tooltip,Runnable action){
        var button=new PlacementButton(bx,by,bw,bh,text,action);
        button.setHint(tooltip);
        return addRenderableWidget(button);
    }

    private PlacementButton navigationControl(int bx,int by,int bw,int bh,Component text,Component tooltip,String key,Runnable action){
        var button=control(bx,by,bw,bh,text,tooltip,()->{
            boolean priorSpeed=selectingSpeed,priorReview=reviewing;
            menuNavigation.request(key,()->!processing&&lookWindow==0&&selectingSpeed==priorSpeed&&reviewing==priorReview&&insidePreviewTravel(),action);
        });
        button.navigationKey=key;
        return button;
    }

    private final class PlacementButton extends Button {
        private String navigationKey;
        private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
        private List<Component> hint=List.of();
        private RealtySpeed speedChoice;

        PlacementButton(int x,int y,int w,int h,Component label,Runnable action){
            super(x,y,w,h,label,ignored->action.run(),narration->narration.get());
        }

        void setHint(Component component){hint=component==null?List.of():List.of(component);}
        void setHints(List<Component> components){hint=List.copyOf(components);}

        @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {motion.press();super.onPress(ceInput);}

        @Override public void updateWidgetNarration(NarrationElementOutput output){
            super.updateWidgetNarration(output);
            if(speedChoice!=null)output.add(NarratedElementType.HINT,speedPrice(speedChoice));
            if(!hint.isEmpty())output.add(NarratedElementType.HINT,hint.toArray(Component[]::new));
        }

        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
            if(navigationKey!=null&&menuNavigation.pressed(navigationKey))motion.press();
            motion.update(active&&isHoveredOrFocused());
            if(speedChoice!=null||this==speedBack){
                renderSpeedButton(g,font,this,speedChoice,speedChoice==speed,active,motion,
                        minecraft!=null&&minecraft.getLanguageManager().getSelected().startsWith("ru"),speedPreviewElapsed);
                if(speedChoice==null) return;
                if(lookWindow==0&&(isHovered()||hoverHint==null&&isFocused()&&minecraft.getLastInputType().isKeyboard())){
                    var lines=RealtySpeedHint.lines(speedChoice,site==null?null:site.speedSnapshot(),speedSnapshotReceived,false);
                    hoverHint=new HoverHint(lines,isHovered()?mx:getX()+getWidth()/2,isHovered()?my:getY());
                }
                return;
            }
            boolean selected=this==submit||this==reviewBuild||this==full&&fullReplace;
            // Neutral controls are painted over the panel, just like the blue category rail.
            boolean bluePanel=active&&!selected&&!reviewing&&EconomyStyle.currentTheme()==EconomyStyle.Theme.BLUE;
            int ink=bluePanel?GamblingTheme.economySidebarButton(g,getX(),getY(),getWidth(),getHeight(),false,
                    motion.hover(),motion.depression())
                    :EconomyStyle.button(g,getX(),getY(),getWidth(),getHeight(),selected,active,motion);
            Component label=getMessage();
            int depth=EconomyStyle.buttonDepth(getWidth(),getHeight());
            int baseline=getY()+(getHeight()-font.lineHeight-depth)/2;
            float offset=GamblingTheme.economyButtonOffset(getWidth(),getHeight(),active,motion.depression());
            if((this==replace||this==full||this==mode||this==materials)&&font.width(label)>getWidth()-6) {
                placementCardText(g,new RealtyPanelLayout.Card(getX(),getY(),getWidth(),getHeight()),label,
                        getY()+Math.round(offset),getHeight()-depth,ink,1f);
            }else{
                String text=font.plainSubstrByWidth(label.getString(),getWidth()-6);
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text,getX()+getWidth()/2-font.width(text)/2,baseline+Math.round(offset),ink,true);
            }
            if(lookWindow!=0||hint.isEmpty())return;
            if(isHovered())hoverHint=new HoverHint(hint,mx,my); // supports disabled Build and Replace
            else if(hoverHint==null&&isFocused()&&minecraft.getLastInputType().isKeyboard())
                hoverHint=new HoverHint(hint,getX()+getWidth()/2,getY());
        
        }}
    }

    static Component modeLabel(RealtySpeed choice){
        return switch(choice){
            case SLOW -> t("speed_slow",choice.blocksPerSecond());
            case NORMAL -> t("speed_normal",choice.blocksPerSecond());
            case FAST -> t("speed_fast",choice.blocksPerSecond());
            case VERY_FAST -> t("speed_very_fast",choice.blocksPerSecond());
            case INSTANT -> t("speed_instant");
        };
    }

    private Component speedPrice(RealtySpeed choice){
        return speedPrice(choice,minecraft!=null&&minecraft.getLanguageManager().getSelected().startsWith("ru"));
    }

    private static Component speedPrice(RealtySpeed choice,boolean russian){
        String value=java.math.BigDecimal.valueOf(choice.clientCents(),2).stripTrailingZeros().toPlainString();
        return t("speed_unit_price",value);
    }

    private void openSpeed(){
        if(processing||reviewing||selectingSpeed)return;
        selectingSpeed=true;
        speedPreviewStart=System.nanoTime();speedPreviewElapsed=0;
        refreshControls();
        setFocused(speedButtons.get(speed));
    }

    private void chooseSpeed(RealtySpeed choice){
        if(!selectingSpeed||processing)return;
        selectingSpeed=false;
        if(speed!=choice){speed=choice;changed();}
        else refreshControls();
        if(mode!=null)setFocused(mode);
    }
    private Component replaceLabel(){return t(replaceBlocks||fullReplace?"replace_on":"replace_off");}
    private Component replaceHint(){return t(fullReplace?"replace_hint_overridden":"replace_hint");}
    private Component fullLabel(){return t(fullReplace?"full_on":"full_off");}

    private void changed(){
        if(processing)return;
        feedback.reset();
        int candidates=blueprint.cells().size()+(fullReplace?blueprint.airPositions().size():0);
        if(candidates<=RealtyBuild.PREVIEW_BATCH_CELLS){showAndQuote();return;}
        // Coalesce a burst of movements on a large schematic; invalidate consent immediately.
        ++revision;
        quoteDelayTicks=4;
        reviewing=false;
        quote=null;
        site=null;
        quotedCells=List.of();
        quotedAir=List.of();
        status=t("calculating");
        RealtyPreview.clear();
        refreshControls();
    }

    private void showAndQuote(){
        quoteDelayTicks=0;
        reviewing=false;
        var selected=includedBlueprint();
        if(selected==null){
            ++revision;quote=null;site=null;quotedCells=List.of();quotedAir=List.of();
            sitePending=false;previewSizeBlocked=false;selectedCells=0;
            status=t("calculating");RealtyPreview.clear();refreshControls();return;
        }
        quote=null;
        site=null;
        siteTicks=0;
        sitePending=false;
        requestId=java.util.UUID.randomUUID();
        status=t("calculating");
        int request=++revision;
        RealtySpeed selectedSpeed=speed;
        var anchor=origin;
        selectedCells=selected.cells().size();
        String limit=RealtyBuild.siteSizeProblem(selectedCells,blueprint.airPositions().size(),replaceBlocks,fullReplace,offer.limits);
        previewSizeBlocked=limit!=null;
        if(previewSizeBlocked){
            quotedCells=List.of();
            quotedAir=List.of();
            RealtyPreview.clear();
            status=RealtySizeNotice.title();
            site=new Site(false,true,new RealtyBuild.Blocker(limit,null,null));
            refreshControls();
            return;
        }
        var cells=RealtyPose.transform(selected,anchor,turn,mirror);
        quotedCells=cells;
        if(cells.isEmpty())RealtyPreview.clear();
        else RealtyPreview.show(selected,anchor,turn,mirror,cells);
        boolean replaceMode=replaceBlocks, fullMode=fullReplace;
        // Never reconstruct air from the bounding box or from filtered (hidden) solids.
        var air=fullMode?RealtyPose.transformAir(blueprint,origin,turn,mirror):List.<BlockPos>of();
        quotedAir=air;
        refreshControls();
        if(remoteHandle!=null){remoteTicket=null;remoteQuote(request,false);return;}
        if(!callServerAsync(player->assessAsync(player,anchor,cells,selectedSpeed,replaceMode,fullMode,air,request),result->{
            if(request!=revision)return;
            processing=false;
            applyQuote(result);
        })){
            status=t("local_only");
            refreshControls();
        }
    }

    private Quoted assess(ServerPlayer player,BlockPos anchor,List<LitematicReader.Cell> cells,RealtySpeed selectedSpeed,
                                 boolean replace,boolean full,List<BlockPos> air){
        var assessment=RealtyBuild.preflight(player,offer,anchor,cells,selectedSpeed,replace,full,air);
        var q=assessment.quote();
        return new Quoted(q,snapshotSite(player,q,assessment.blocked(),assessment.blocker()));
    }

    private java.util.concurrent.CompletableFuture<Quoted> assessAsync(ServerPlayer player,BlockPos anchor,List<LitematicReader.Cell> cells,
            RealtySpeed selectedSpeed,boolean replace,boolean full,List<BlockPos> air,int request){
        if(left||request!=revision)return java.util.concurrent.CompletableFuture.completedFuture(null);
        if(!RealtyLargePreflight.large(cells.size(),air.size(),full))
            return java.util.concurrent.CompletableFuture.completedFuture(assess(player,anchor,cells,selectedSpeed,replace,full,air));
        return RealtyLargePreflight.quote(player,offer,anchor,cells,selectedSpeed,replace,full,air,()->!left&&request==revision)
                .thenApply(check->{var q=check.quote();return new Quoted(q,snapshotSite(player,q,check.blocked(),check.blocker()));});
    }

    private void applyQuote(Quoted result){
        quote=result==null?null:result.quote();
        quotedReplacements=quote==null?0:quote.replacedSolids();
        site=result==null?null:result.site();
        speedSnapshotReceived=System.nanoTime();
        status=quote==null?t("unavailable"):!quote.unavailable().isEmpty()?t("unpriced",quote.unavailable().size())
                :hasEstimate()?Component.empty():t("unavailable");
        refreshControls();
    }

    private boolean hasEstimate(){
        // A research requirement can block building without invalidating the price.
        return quote!=null&&quote.blocks()>0;
    }

    private static Site snapshotSite(ServerPlayer player,RealtyQuote.Quote quote,boolean blocked,RealtyBuild.Blocker blocker){
        var funds=quote==null?null:RealtySpeedSnapshot.balance(player);
        return new Site(quote!=null&&RealtySpeedSnapshot.affordability(funds,quote.total())==RealtySpeedSnapshot.ENOUGH,blocked,blocker,RealtySpeedSnapshot.placement(quote,funds,RealtySpeed.perk(player)));
    }

    private Component siteIssue(boolean detailed){
        if(site==null)return null;
        if(!site.blocked()){
            return hasEstimate()&&quote.unavailable().isEmpty()&&!site.affordable()?t("low_balance"):null;
        }
        var blocker=site.blocker();
        if(blocker==null)return t("site_blocked");
        if("materials_unstudied".equals(blocker.reason()))
            return t(detailed?"materials_unstudied_detail":"materials_unstudied_short",blocker.unstudiedCount());
        String key=(detailed?"blocker_":"blocker_short_")+blocker.reason();
        var message=RealtySizeNotice.forSite(blocker.reason(),!detailed,offer.limits);
        if(message==null)message="too_far".equals(blocker.reason())?t(key,offer.range.radius()):t(key);
        if(blocker.block()!=null)message=t("blocker_block",message,blocker.block().getName());
        if(!detailed)return message;
        var detail=message.copy();
        var pos=blocker.pos();
        if(pos!=null)detail.append("\n").append(t("blocker_coordinates",pos.getX(),pos.getY(),pos.getZ()));
        if(RealtyChunkReadiness.terrainIssue(blocker.reason()))detail.append("\n").append(t("blocker_terrain_wait"));
        return detail;
    }

    private Component rejectionNotice(){
        var reason=feedback.rejection();
        if(reason==null)return null;
        if("local_only".equals(reason))return t("local_only");
        var size=RealtySizeNotice.forSite(reason,true,offer.limits);
        if(size!=null)return size;
        String key="build_result_"+reason;
        return net.minecraft.locale.Language.getInstance().has("crypto_economy.realty."+key)
                ?t(key):t("build_result_unavailable");
    }

    private String disabledReason(){
        boolean pending=status.equals(t("calculating"))||remotePending||sitePending;
        return RealtyPlacementFeedback.disabledReason(processing,quote!=null,quote!=null&&!quote.unavailable().isEmpty(),
                hasEstimate(),site!=null,site!=null&&site.blocked(),site==null||site.blocker()==null?null:site.blocker().reason(),
                site!=null&&site.affordable(),pending);
    }

    private Component diagnosticMessage(boolean detailed){
        var rejection=rejectionNotice();
        var current=siteIssue(detailed);
        // A fresh site survey may add useful detail, but a valid estimate is not proof an order was accepted.
        if(rejection!=null&&(!RealtyPlacementFeedback.preferCurrentSite(feedback.rejection())||current==null))return rejection;
        if(current!=null)return current;
        if(quote!=null&&!quote.unavailable().isEmpty())return t("unpriced",quote.unavailable().size());
        if(submit!=null&&feedback.showDisabled(submit.active)){
            String reason=disabledReason();
            if("checking".equals(reason)||"quote_pending".equals(reason))return t("build_result_quote_pending");
            if("nothing_to_do".equals(reason))return t("blocker_short_nothing_to_do");
            if(reason!=null)return status.getString().isBlank()?t("build_result_unavailable"):status;
        }
        return null;
    }

    private void rejected(String reason){
        feedback.reject(reason);
        DiagnosticProbe.reject("realty","placement",RealtyPlacementFeedback.diagnosticCode(feedback.rejection()));
    }

    @Override public void tick(){
        menuNavigation.tick();
        if (minecraft == null || minecraft.gui.screen() != this) return;
        rememberLookMovement();
        if(!insidePreviewTravel()){
            exitPlacement(false);
            return;
        }
        if(lookWindow!=0&&!lookHeld())finishLook();
        if(quoteDelayTicks>0){
            if(--quoteDelayTicks==0)showAndQuote();
            return;
        }
        if(remoteHandle!=null&&!previewSizeBlocked&&!processing&&!reviewing&&quote==null&&site==null&&remoteTicket==null&&
                ++remoteRetry>=80){remoteRetry=0;if(!remotePending)showAndQuote();return;}
        if(previewSizeBlocked)return; // Only a filter/mode change can make the input count smaller.
        boolean waitingForTerrain=site!=null&&site.blocker()!=null
                &&RealtyChunkReadiness.terrainIssue(site.blocker().reason());
        int delay=RealtyBuild.previewRefreshTicks(quotedCells.size()+quotedAir.size(),fullReplace,waitingForTerrain);
        if(++siteTicks<delay||(quote==null&&site==null)||processing||reviewing||sitePending||minecraft==null||minecraft.gui.screen()!=this)return;
        siteTicks=0;
        sitePending=true;
        int request=revision;
        var anchor=origin;
        var cells=quotedCells;
        boolean replace=replaceBlocks,fullMode=fullReplace;
        RealtySpeed selectedSpeed=speed;
        var air=quotedAir;
        var previous=quote;
        boolean waitingForStudy=site!=null&&site.blocker()!=null
                &&"materials_unstudied".equals(site.blocker().reason());
        if(remoteHandle!=null){remoteQuote(request,true);return;}
        if(!callServerAsync(player->{
            if(request!=revision)return java.util.concurrent.CompletableFuture.<Quoted>completedFuture(null);
            if(RealtyLargePreflight.large(cells.size(),air.size(),fullMode)||replace||fullMode||previous==null||waitingForStudy)
                return assessAsync(player,anchor,cells,selectedSpeed,replace,fullMode,air,request);
            var blocker=RealtyBuild.siteBlocker(player,offer,anchor,cells,replace,false,air);
            return java.util.concurrent.CompletableFuture.completedFuture(
                    new Quoted(previous,snapshotSite(player,previous,blocker!=null,blocker)));
        },result->{
            if(request!=revision)return;
            sitePending=false;
            if(reviewing||processing)return; // keep the consented price stable; start() verifies it
            if(result!=null)applyQuote(result);
            else{site=null;refreshControls();}
        }))sitePending=false;
    }

    private void refreshControls(){
        if(submit==null)return;
        mode.setHints(List.of(modeLabel(speed),speedPrice(speed)));replace.setMessage(replaceLabel());full.setMessage(fullLabel());
        submit.setMessage(t("build"));
        submit.active=!processing&&quote!=null&&quote.unavailable().isEmpty()&&quote.blocks()>0
                &&site!=null&&site.affordable()&&!site.blocked();
        if(submit.active)feedback.clearDisabled();
        var issue=diagnosticMessage(true);
        var info=new ArrayList<Component>(6);
        if(issue!=null)info.add(issue.copy().withStyle(ChatFormatting.RED));
        var notice=rejectionNotice();
        if(notice!=null&&!notice.equals(issue))info.add(notice);
        var siteDetail=siteIssue(true);
        if(siteDetail!=null&&!siteDetail.equals(issue))info.add(siteDetail.copy().withStyle(ChatFormatting.RED));
        if(site!=null&&site.blocker()!=null&&"materials_unstudied".equals(site.blocker().reason())){
            var missing=site.blocker();
            info.add(t("materials_unstudied_detail",missing.unstudiedCount()).copy().withStyle(ChatFormatting.GOLD));
            for(var id:missing.unstudied()){
                var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                info.add(Component.literal("• ").append(item==null||item==net.minecraft.world.item.Items.AIR
                        ?Component.literal(id.toString()):item.getDefaultInstance().getHoverName()));
            }
            int more=missing.unstudiedCount()-missing.unstudied().size();
            if(more>0)info.add(t("materials_unstudied_more",more));
        }
        if(hasEstimate()&&quote.unavailable().isEmpty()){
            info.add(t("quote_total",money(quote.total()),quote.blocks()));
            if(!quote.stockBlocks().isEmpty())info.add(stockHint());
            info.add(t("quote_parts",money(quote.materials()),money(quote.labor())));
            info.add(t("fluid_warning").copy().withStyle(ChatFormatting.GOLD));
            if(fullReplace)info.add(t("replace_value",money(quote.replacement())));
            if(quote.orderFee()>0){
                info.add(t("order_fee_value",money(quote.orderFee())));
                info.add(t("order_fee_when"));
            }
        }else if(!status.getString().isBlank()&&(issue==null||hasEstimate()))info.add(status);
        submit.setHints(info);
        positioning.forEach(button->{button.visible=!reviewing&&!selectingSpeed;button.active=!processing;});
        refreshTranslations(net.minecraft.client.Minecraft.getInstance().hasShiftDown());
        mode.active=!processing;replace.active=!processing&&!fullReplace;full.active=!processing;
        back.active=!processing;
        boolean canBrowseMaterials=largeMaterials()||blueprint.cells().size()<=offer.limits.scanCells();
        materials.active=!processing&&canBrowseMaterials;
        materials.setHint(canBrowseMaterials?null:RealtySizeNotice.forSite("scan_too_large",false,offer.limits));
        mode.visible=replace.visible=full.visible=back.visible=materials.visible=submit.visible=!reviewing&&!selectingSpeed;
        speedButtons.values().forEach(button->{button.visible=selectingSpeed;button.active=selectingSpeed&&!processing;});
        speedBack.visible=selectingSpeed;
        speedBack.active=selectingSpeed&&!processing;
        reviewBack.visible=reviewBuild.visible=reviewing;
        reviewBack.active=reviewing&&!processing;reviewBuild.active=reviewing&&submit.active;
        reviewBuild.setMessage(t(processing?"checking":"full_confirm"));
        var reviewHints=new ArrayList<Component>(2);
        if(quote!=null&&quote.orderFee()>0)reviewHints.add(t("order_fee_when"));
        if(quote!=null&&!quote.stockBlocks().isEmpty())reviewHints.add(stockHint());
        reviewHints.add(t("fluid_warning").copy().withStyle(ChatFormatting.GOLD));
        reviewBuild.setHints(reviewHints);
    }

    private void refreshTranslations(boolean shift){
        previousTranslationShift=shift;
        translations.forEach((button,movement)->{
            var next=RealtyPose.translationTarget(origin,movement.direction().get(),shift);
            boolean within=offer.range.contains(next);
            boolean valid=within&&insideWorld(next);
            button.active=!processing&&valid;
            var step=t(shift?"move_step_shift":"move_step_normal");
            button.setHints(valid?List.of(t(movement.hint()),step,t("placement_range",offer.range.radius()))
                    :List.of(t(movement.hint()),step,t(within?"blocker_outside_world":"blocker_too_far",offer.range.radius())));
        });
    }

    private void checkTranslationShift(){
        boolean shift=net.minecraft.client.Minecraft.getInstance().hasShiftDown();
        if(shift!=previousTranslationShift&&!reviewing&&!selectingSpeed)refreshTranslations(shift);
    }

    private Component stockHint(){
        return t("stock_hint").copy().withStyle(ChatFormatting.GOLD);
    }

    private void requestBuild(){
        if(reviewing||selectingSpeed||!submit.active||quote==null)return;
        if(!fullReplace){submitBuild();return;}
        feedback.reset();
        reviewing=true;
        int buttonY=reviewY()+reviewHeight()-25;
        reviewBack.setY(buttonY);reviewBuild.setY(buttonY);
        refreshControls();
        setFocused(reviewBack); // Enter on the ordinary Build control must not also confirm clearing
    }

    private void leaveReview(){
        if(processing)return;
        reviewing=false;
        showAndQuote();
        setFocused(submit);
    }

    private void submitBuild(){
        if(!submit.active||quote==null||fullReplace&&!reviewing)return;
        processing=true;feedback.reset();status=t("checking");
        var expected=quote;
        var anchor=origin;
        var cells=quotedCells;
        var air=quotedAir;
        RealtySpeed selectedSpeed=speed;
        boolean replaceMode=replaceBlocks,fullMode=fullReplace;
        refreshControls();
        var confirmationId=requestId;
        int request=++revision; // cancel any outstanding periodic survey before revalidating consent
        if(remoteHandle!=null){
            if(remoteTicket==null){processing=false;rejected("quote_changed");showAndQuote();return;}
            var client=Minecraft.getInstance();var local=client.player;var world=client.level;
            RealtyRemoteClient.start(remoteHandle.id(),remoteTicket).whenComplete((v,e)->{
                if(left||request!=revision||client.gui.screen()!=this||client.player!=local||client.level!=world)return;
                applyBuild(e==null?v:null);
            });return;
        }
        if(!callServerAsync(player->RealtyLargePreflight.large(cells.size(),air.size(),fullMode)
                ?RealtyLargePreflight.start(player,offer,anchor,confirmationId,cells,selectedSpeed,replaceMode,fullMode,air,expected,blueprint.name(),()->!left&&request==revision)
                :java.util.concurrent.CompletableFuture.completedFuture(RealtyBuild.start(player,offer,anchor,confirmationId,cells,selectedSpeed,replaceMode,fullMode,air,expected,blueprint.name())),this::applyBuild)){
            processing=false;reviewing=false;rejected("local_only");status=t("local_only");refreshControls();
        }
    }

    private void applyBuild(RealtyBuild.Result result){

            processing=false;
            if(result==null){rejected("connection");showAndQuote();return;}
            status=RealtySizeNotice.forSite(result.code(),true,offer.limits);
            if(status==null)status=t("build_result_"+result.code());
            if(result.accepted()){
                left=true;++filterRevision;RealtyPreview.clear();
                if(minecraft.player!=null)minecraft.player.closeContainer();
                minecraft.gui.setScreen(null);
            }else{
                rejected(result.code());
                showAndQuote();
            }
    }

    private <T> boolean callServer(Function<ServerPlayer,T> call,Consumer<T> reply){
        return callServerAsync(player->java.util.concurrent.CompletableFuture.completedFuture(call.apply(player)),reply);
    }

    private <T> boolean callServerAsync(Function<ServerPlayer,java.util.concurrent.CompletableFuture<T>> call,Consumer<T> reply){
        var client=Minecraft.getInstance();
        var integrated=client.getSingleplayerServer();
        if(integrated==null||client.player==null||!client.hasSingleplayerServer())return false;
        var uuid=client.player.getUUID();
        var dimension=client.player.level().dimension();
        integrated.execute(()->{
            var serverPlayer=integrated.getPlayerList().getPlayer(uuid);
            java.util.concurrent.CompletableFuture<T> value=java.util.concurrent.CompletableFuture.completedFuture(null);
            if(serverPlayer!=null&&serverPlayer.level().dimension().equals(dimension)){
                try{value=call.apply(serverPlayer);}catch(RuntimeException e){
                    com.mojang.logging.LogUtils.getLogger().warn("Realty operation failed",e);
                }
            }
            value.whenComplete((result,error)->{
                if(error!=null)com.mojang.logging.LogUtils.getLogger().warn("Realty operation failed",error);
                client.execute(()->{if(!left&&(client.gui.screen()==this||client.gui.screen()==materialScreen))reply.accept(error==null?result:null);});
            });
        });
        return true;
    }

    List<MaterialRow> materialRows(){return materialRows;}

    long materialLaborRate(){return speed.clientCents();}
    boolean largeMaterials(){
        return blueprint.cells().size()+(fullReplace?(long)blueprint.airPositions().size():0L)>EAGER_MATERIAL_CELLS;
    }
    Long rowPlacementLabor(MaterialRow row){
        if(!row.includesLabor())return 0L;
        boolean replacing=replaceBlocks||fullReplace;
        if(!row.hidden()&&replacing&&row.missing()<0)return null;
        return row.hidden()?0L:materialLaborRate()*(replacing?row.missingPlacements():row.placementCount());
    }
    Long materialsLabor(){return materialsLabor;}
    Long materialsOrderFee(){return materialsOrderFee;}
    private Long siteMaterialsCost;
    Long siteMaterialsCost(){return siteMaterialsCost;}
    boolean materialsLoading(){return materialsLoading;}

    boolean bulkMaterialsHidden(){return visibility.bulk();}
    private int hiddenLimit(){return remoteHandle==null?Integer.MAX_VALUE:1024;} // RealtyMultiplayer.Placement wire limit

    boolean toggleMaterial(net.minecraft.resources.Identifier id){
        if(!visibility.toggle(id,hiddenLimit()))return false;
        materialVisibilityChanged();
        return true;
    }

    boolean toggleBulkMaterials(java.util.Set<net.minecraft.resources.Identifier> ids){
        if(!visibility.toggleBulk(ids,hiddenLimit()))return false;
        materialVisibilityChanged();
        return true;
    }

    private void materialVisibilityChanged(){
        feedback.reset();
        ++filterRevision;readyFilter=null;
        materialRows=materialRows.stream().map(row->row.withHidden(hiddenMaterials.contains(row.id()))).toList();
        quote=null;
        refreshMaterials(); // One revision and one quote, including for a grouped, multi-row change.
    }

    private java.util.concurrent.CompletableFuture<List<MaterialRow>> readRemoteMaterialPages(java.util.UUID handle,java.util.UUID page,List<MaterialRow> rows,int n,int revision){
        if(left||materialRevision!=revision)return java.util.concurrent.CompletableFuture.failedFuture(new java.util.concurrent.CancellationException());
        if(rows.size()==n)return java.util.concurrent.CompletableFuture.completedFuture(rows);
        return RealtyRemoteClient.request(RealtyMultiplayer.Op.MATPAGE,b->{b.writeUUID(handle);b.writeUUID(page);b.writeVarInt(rows.size());},b->{
            int got=RealtyMultiplayer.between(b.readVarInt(),1,Math.min(64,n-rows.size()));for(int i=0;i<got;i++)rows.add(RealtyPlacementData.read(b));return true;
        }).thenCompose(done->readRemoteMaterialPages(handle,page,rows,n,revision));
    }
    void refreshMaterials(){
        if(remoteHandle!=null){
            var client=Minecraft.getInstance();var local=client.player;var world=client.level;
            int request=++materialRevision;materialsLoading=true;materialsLabor=materialsOrderFee=siteMaterialsCost=null;
            RealtyRemoteClient.request(RealtyMultiplayer.Op.MATERIALS,b->{b.writeUUID(remoteHandle.id());remotePose().write(b);},b->{
                var labor=RealtyPlacementData.nullable(b);var fee=RealtyPlacementData.nullable(b);var price=RealtyPlacementData.nullable(b);
                var page=b.readUUID();int n=RealtyMultiplayer.between(b.readVarInt(),0,131072);var rows=new ArrayList<MaterialRow>(n);
                int got=RealtyMultiplayer.between(b.readVarInt(),0,Math.min(n,64));for(int i=0;i<got;i++)rows.add(RealtyPlacementData.read(b));
                return readRemoteMaterialPages(remoteHandle.id(),page,rows,n,request).thenApply(all->new MaterialsView(List.copyOf(all),labor,fee,price));
            }).thenCompose(pending->pending).whenComplete((v,e)->{if(left||materialRevision!=request||client.player!=local||client.level!=world)return;
                materialsLoading=false;if(e==null&&v!=null){materialRows=v.rows();materialsLabor=v.labor();materialsOrderFee=v.orderFee();siteMaterialsCost=v.siteMaterials();}});
            return;
        }
        if(largeMaterials()){refreshPaletteMaterials();return;}
        if(blueprint.cells().size()>offer.limits.scanCells())return;
        int request=++materialRevision;
        var anchor=origin;
        var all=RealtyPose.transform(blueprint,anchor,turn,mirror);
        var hidden=java.util.Set.copyOf(hiddenMaterials);
        RealtySpeed selectedSpeed=speed;
        boolean replaceMode=replaceBlocks,fullMode=fullReplace;
        var air=fullMode?RealtyPose.transformAir(blueprint,anchor,turn,mirror):List.<BlockPos>of();
        // Keep the displayed row snapshot and labor quote from the same world tick and filter revision.
        materialsLabor=null;
        materialsOrderFee=null;
        siteMaterialsCost=null;
        materialsLoading=true;
        boolean queued=callServer(player->{
            if(!RealtyBuild.currentOffer(player,offer)||!offer.range.contains(anchor))return null;
            var rows=withUnknownRows(calculateMaterials(player,offer,all,hidden),blueprint);
            var active=hidden.isEmpty()?all:all.stream().filter(cell->!hidden.contains(materialId(cell))).toList();
            if(active.isEmpty()&&!fullMode){Long value=blueprint.protectedCells().isEmpty()?0L:null;return new MaterialsView(rows,value,null,value);}
            var check=RealtyBuild.preflight(player,offer,anchor,active,selectedSpeed,replaceMode,fullMode,air);
            var estimate=check.quote();
            if(estimate.blocks()>0)rows=restrictStockRows(rows,estimate.stockBlocks());
            Long value=estimate.labor();
            if("unavailable".equals(check.error())||"too_large".equals(check.error())||"scan_too_large".equals(check.error())
                    ||estimate.unavailable().contains("crypto_economy:amount_overflow"))value=null;
            else if(fullMode&&check.blocked()&&estimate.blocks()==0){
                // A failed full preflight intentionally has no price: don't display that as a free build.
                value=active.stream().noneMatch(c->RealtyQuote.flowingLooseFluid(c.state()))
                            &&rows.stream().noneMatch(r->!r.hidden()&&r.missing()!=0)?0L:null;
            }
            Long fee=estimate.orderFee()>0?estimate.orderFee():null;
            Long siteMaterials=estimate.blocks()>0&&estimate.unavailable().isEmpty()
                    &&(!check.blocked()||"materials_unstudied".equals(check.error()))?estimate.materials():null;
            if(check.blocker()!=null&&"nothing_to_do".equals(check.blocker().reason()))siteMaterials=0L;
            return new MaterialsView(rows,value,fee,siteMaterials);
        },view->{
            if(request!=materialRevision)return;
            materialsLoading=false;
            if(view!=null){materialRows=view.rows();materialsLabor=view.labor();materialsOrderFee=view.orderFee();siteMaterialsCost=view.siteMaterials();}
        });
        if(!queued)materialsLoading=false;
    }

    /** Exact scheme counts from the decoded palette; no additional site walk or simulated missing count. */
    private void refreshPaletteMaterials(){
        int request=++materialRevision;
        var hidden=java.util.Set.copyOf(hiddenMaterials);
        var currentStockQuote=hasEstimate()?quote:null;
        var acceptedQuote=hasEstimate()&&site!=null&&quote.unavailable().isEmpty()
                &&(!site.blocked()||site.blocker()!=null&&"materials_unstudied".equals(site.blocker().reason()))?quote:null;
        materialsLabor=acceptedQuote==null?null:acceptedQuote.labor();
        siteMaterialsCost=acceptedQuote==null?null:acceptedQuote.materials();
        materialsOrderFee=acceptedQuote==null||acceptedQuote.orderFee()==0?null:acceptedQuote.orderFee();
        materialsLoading=true;
        boolean queued=callServer(player->{
            if(!RealtyBuild.currentOffer(player,offer))return null;
            var server=player.level().getServer();
            return palette(player,blueprint,hidden,currentStockQuote);
        },rows->{
            if(request!=materialRevision)return;
            materialsLoading=false;
            materialRows=rows==null?List.of():rows;
        });
        if(!queued){materialsLoading=false;materialRows=List.of();}
    }

    private LitematicReader.Blueprint includedBlueprint(){
        if(hiddenMaterials.isEmpty())return blueprint;
        var hidden=java.util.Set.copyOf(hiddenMaterials);
        if(blueprint.cells().size()<=EAGER_MATERIAL_CELLS)return blueprint.visibleSolids(hidden,()->true);
        if(readyFilter!=null)return readyFilter;
        int target=filterRevision;
        if(requestedFilter!=target){
            requestedFilter=target;
            var client=Minecraft.getInstance();
            java.util.concurrent.CompletableFuture.supplyAsync(()->blueprint.visibleSolids(hidden,()->target==filterRevision),FILTER_WORKER)
                .whenComplete((selected,error)->client.execute(()->{
                    if(left||target!=filterRevision)return;
                    if(error!=null){
                        com.mojang.logging.LogUtils.getLogger().warn("Unable to filter schematic material preview",error);
                        status=t("unavailable");refreshControls();return;
                    }
                    readyFilter=selected;
                    if(client.gui.screen()==this)showAndQuote();
                }));
        }
        return null;
    }

    private void openMaterials(){
        materialScreen=new RealtyMaterialsScreen(this);
        if(minecraft!=null)minecraft.gui.setScreen(materialScreen);
    }

    private static String money(long cents){
        return RealtyCardPrice.exact(cents);
    }

    private void drawPreviewKey(GuiGraphicsExtractor g){
        if(width<230||height<170)return;
        var p=EconomyStyle.theme();
        int left=8,wide=Math.min(x-left-6,176),top=height-56;
        if(wide<90)return;
        EconomyStyle.panel(g,left,top,wide,48,p.panel(),p.border());
        for(int i=0;i<PREVIEW_KEYS.length;i++){
            int y=top+7+i*12;
            g.outline(left+7,y,7,7,PREVIEW_INKS[i]);
            var label=font.plainSubstrByWidth(t("preview_"+PREVIEW_KEYS[i]).getString(),wide-24);
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,label,left+18,y,p.text(),false);
        }
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent ceInput, boolean ceDouble) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(lookWindow!=0)return true;
        if(button==2&&fits()&&!reviewing&&!selectingSpeed&&!processing
                &&minecraft!=null&&minecraft.player!=null&&minecraft.isWindowActive()){
            long window=minecraft.getWindow().handle();
            if(SDLMouse.SDL_GetWindowRelativeMouseMode(window))return false;
            if(lookStart==null)lookStart=minecraft.player.position();
            // Do not call Minecraft's grabMouse(): it closes the active screen.
            if(!SDLMouse.SDL_SetWindowRelativeMouseMode(window,true))return false;
            SDLMouse.SDL_GetRelativeMouseState(null,null);
            lookWindow=window;
            return true;
        }
        checkTranslationShift();
        if(button==0){
            var control=reviewing?reviewBuild:submit;
            if(control!=null&&control.visible&&!control.active&&x>=control.getX()&&x<control.getX()+control.getWidth()
                    &&y>=control.getY()&&y<control.getY()+control.getHeight()){
                String reason=disabledReason();
                if(reason!=null){
                    feedback.clickedDisabled();
                    DiagnosticProbe.reject("realty","placement_disabled_click",RealtyPlacementFeedback.diagnosticCode(reason));
                    refreshControls();
                }
            }
        }
        boolean choosingBefore = selectingSpeed;
        boolean handled = super.mouseClicked(ceInput,ceDouble);
        // Vanilla focuses the clicked widget after its callback, even when that widget just became hidden.
        if (handled && choosingBefore != selectingSpeed)
            setFocused(selectingSpeed ? speedButtons.get(speed) : mode);
        return handled;
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent ceInput) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        if(lookWindow!=0){
            if(button==2)finishLook();
            return true;
        }
        return super.mouseReleased(ceInput);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent ceInput, double dx, double dy) {double x=ceInput.x(),y=ceInput.y(); int button=com.sss.cryptoeconomy.client.GuiInput.legacyButton(ceInput.button());
        return lookWindow!=0||super.mouseDragged(ceInput,dx,dy);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal, double amount){
        return lookWindow!=0||super.mouseScrolled(x, y, horizontal, amount);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scanCode=ceInput.keycode(),modifiers=ceInput.modifiers();
        if(lookWindow!=0){
            if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))&&com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key))finishLook();
            return true;
        }
        if((key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,ceInput)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key)){onClose();}
            return true;
        }
        checkTranslationShift();
        return super.keyPressed(ceInput);
    }

    @Override public boolean keyReleased(net.minecraft.client.input.KeyEvent ceInput) {int key=ceInput.key(),scanCode=ceInput.keycode(),modifiers=ceInput.modifiers();
        return lookWindow!=0||super.keyReleased(ceInput);
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void onPlacementMovement(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event){
        var client=Minecraft.getInstance();
        if(client.gui.screen() instanceof RealtyPlacementScreen preview&&client.player!=null&&event.getEntity()==client.player
                &&preview.lookWindow!=0&&preview.lookHeld())preview.applyLookMovement(event.getInput());
    }

    private void applyLookMovement(net.minecraft.client.player.ClientInput input){
        var options=minecraft.options;
        boolean up=lookKey(options.keyUp),down=lookKey(options.keyDown),left=lookKey(options.keyLeft),right=lookKey(options.keyRight);
        boolean jump=lookKey(options.keyJump),shift=lookKey(options.keyShift);
        input.keyPresses=new net.minecraft.world.entity.player.Input(up,down,left,right,jump,shift,false);
        float forward=up==down?0f:up?1f:-1f;
        float sideways=left==right?0f:left?1f:-1f;
        float length=(float)Math.hypot(sideways,forward);
        if(length>1){sideways/=length;forward/=length;}
        if(minecraft.player.isMovingSlowly()){
            float scale=net.minecraft.util.Mth.clamp((float)minecraft.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SNEAKING_SPEED),0f,1f);
            forward*=scale;sideways*=scale;
        }
        ((com.sss.cryptoeconomy.mixin.ClientInputAccessor)(Object)input).cryptoEconomy$setMoveVector(new net.minecraft.world.phys.Vec2(sideways,forward));
    }

    private boolean lookKey(net.minecraft.client.KeyMapping mapping){
        var key=mapping.getKey();
        int code=key.getValue();
        if(code<0)return false;
        return switch(key.getType()){
            case KEYBOARD -> com.mojang.blaze3d.platform.InputConstants.isKeyDown(code);
            case MOUSE -> code!=com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE&&com.sss.cryptoeconomy.client.GuiInput.held(com.sss.cryptoeconomy.client.GuiInput.legacyButton(code));
        };
    }

    private void rememberLookMovement(){
        if(!movedDuringLook&&lookStart!=null&&minecraft!=null&&minecraft.player!=null
                &&minecraft.player.position().distanceToSqr(lookStart)>.0004)movedDuringLook=true;
    }

    private boolean insidePreviewTravel(){
        return minecraft!=null&&minecraft.player!=null&&minecraft.player.level().dimension().equals(offer.dimension)
                &&RealtyPlacementRange.withinPreviewTravel(offer.previewCenter,minecraft.player.position());
    }

    private boolean lookHeld(){
        return insidePreviewTravel()&&minecraft.gui.screen()==this&&minecraft.isWindowActive()
                &&com.sss.cryptoeconomy.client.GuiInput.held(2);
    }

    private void updateLook(){
        if(lookWindow==0)return;
        if(!lookHeld()){finishLook();return;}
        double dx,dy;
        try(var stack=MemoryStack.stackPush()){var x=stack.mallocFloat(1);var y=stack.mallocFloat(1); SDLMouse.SDL_GetRelativeMouseState(x,y);dx=x.get(0);dy=y.get(0);}
        double factor=minecraft.options.sensitivity().get()*0.6+0.2;
        double scale=factor*factor*factor
                *(minecraft.player.isScoping()&&minecraft.options.getCameraType().isFirstPerson()?1.0:8.0);
        if(minecraft.options.invertMouseX().get())dx=-dx;
        if(minecraft.options.invertMouseY().get())dy=-dy;
        if(dx!=0||dy!=0)minecraft.player.turn(dx*scale,dy*scale);
    }

    private void finishLook(){
        if(lookWindow==0)return;
        rememberLookMovement();
        long window=lookWindow;lookWindow=0;
        if(SDLMouse.SDL_GetWindowRelativeMouseMode(window))SDLMouse.SDL_SetWindowRelativeMouseMode(window,false);
        if(minecraft!=null)minecraft.mouseHandler.resyncMousePosition();
    }

    // Background is submitted explicitly before foreground. Never request a second blur.
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {}

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){
        hoverHint=null;
        updateLook();
        if(lookWindow!=0){mx=Integer.MIN_VALUE/2;my=Integer.MIN_VALUE/2;}
        if(!fits()){com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,t("reduce_scale"),width/2,height/2,0xffeeeeee);return;}
        if(selectingSpeed||reviewing)extractBlurredBackground(g);
        if(selectingSpeed){
            if(speedPreviewStart==0)speedPreviewStart=System.nanoTime();
            speedPreviewElapsed=Math.max(0,System.nanoTime()-speedPreviewStart);
            drawSpeed(g);
            super.extractRenderState(g,mx,my,partial);
            if(hoverHint!=null)RealtyTooltip.draw(g,font,hoverHint.lines(),hoverHint.x(),hoverHint.y(),width,height);
            menuNavigation.rendered();
            return;
        }
        if(reviewing){
            drawReview(g);
            super.extractRenderState(g,mx,my,partial);
            int feeY=reviewY()+96+reviewWarningExtra();
            if(quote!=null&&quote.orderFee()>0&&hoverHint==null&&mx>=reviewX()+8&&mx<reviewX()+reviewW()-8
                    &&my>=feeY-2&&my<feeY+11+font.lineHeight)
                hoverHint=new HoverHint(List.of(t("order_fee_value",money(quote.orderFee())),t("order_fee_when")),mx,my);
            if(hoverHint!=null)RealtyTooltip.draw(g,font,hoverHint.lines(),hoverHint.x(),hoverHint.y(),width,height);
            menuNavigation.rendered();
            return;
        }
        checkTranslationShift();
        drawCameraHint(g);
        drawPreviewKey(g);
        var p=EconomyStyle.theme();
        EconomyStyle.panel(g,x,y,w,h,p.panel(),p.border());
        com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,font.plainSubstrByWidth(title.getString(),w-36),x+w/2,y+RealtyPanelLayout.TITLE_Y,p.text());
        var issue=diagnosticMessage(false);
        var strip=issue==null?null:RealtyPlacementFeedback.below(x,y,w,h,height,font.lineHeight+2);
        drawPlacementCards(g,p,mx,my,strip==null&&diagnosticY<0?issue:null);
        if(issue!=null&&strip==null&&diagnosticY>=0)center(g,issue.getString(),y+diagnosticY,p.negative());
        super.extractRenderState(g,mx,my,partial);
        if(issue!=null&&strip!=null)drawDiagnostic(g,p,strip,issue,mx,my);
        else if(issue!=null&&diagnosticY>=0&&mx>=x+8&&mx<x+w-8
                &&my>=y+diagnosticY-2&&my<y+diagnosticY+font.lineHeight+2)
            hoverHint=new HoverHint(submit.hint,mx,my);
        if(hoverHint!=null)RealtyTooltip.draw(g,font,hoverHint.lines(),hoverHint.x(),hoverHint.y(),width,height);
        menuNavigation.rendered();
    }

    private void drawDiagnostic(GuiGraphicsExtractor g,EconomyStyle.Palette p,RealtyPlacementFeedback.Strip strip,
                                Component message,int mx,int my){
        var lines=font.split(message,strip.textWidth());
        int shown=Math.min(strip.lines(),lines.size());
        if(shown==0)return;
        EconomyStyle.panel(g,strip.x(),strip.y(),strip.width(),strip.height(shown),p.panel(),p.border());
        for(int i=0;i<shown;i++){
            var line=lines.get(i);
            if(i==shown-1&&shown<lines.size())line=RealtyTooltip.placementContinuation(font,line,strip.textWidth());
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,line,strip.x()+(strip.width()-font.width(line))/2,strip.textY()+i*strip.pitch(),p.negative(),false);
        }
        if(strip.contains(mx,my,shown))hoverHint=new HoverHint(submit.hint,mx,my);
    }

    private void drawPlacementCards(GuiGraphicsExtractor g,EconomyStyle.Palette p,int mx,int my,Component compactIssue){
        var nameBox=panelLayout.infoCard(x,y,w,0);
        var priceBox=panelLayout.infoCard(x,y,w,1);
        var timeBox=panelLayout.infoCard(x,y,w,2);
        var workBox=panelLayout.infoCard(x,y,w,3);
        var clearBox=panelLayout.infoCard(x,y,w,4);
        var replaceBox=panelLayout.infoCard(x,y,w,5);
        var name=Component.literal(blueprint.name());
        boolean estimated=hasEstimate();
        boolean priced=estimated&&quote.unavailable().isEmpty();
        var notice=rejectionNotice();
        var price=priced?Component.literal(money(quote.total())+" USDT")
                :notice!=null?notice:!status.getString().isBlank()?status:Component.literal("\u2014");
        var duration=estimated?RealtyOrdersScreen.timeValue(
                RealtyBuildPace.previewSeconds(quote.blocks(),speed)*1000L,true):Component.literal("\u2014");
        var time=estimated?t("preview_time_short",duration):t("preview_time_pending");
        boolean noWork=site!=null&&site.blocker()!=null&&"nothing_to_do".equals(site.blocker().reason());
        boolean knownCounts=noWork||estimated&&site!=null&&(!site.blocked()
                ||!quote.confirmedSite().isEmpty()||site.blocker()!=null&&"materials_unstudied".equals(site.blocker().reason()));
        String empty="\u2014";
        var work=t("preview_placed",knownCounts?Integer.toString(noWork?0:quote.placementCount()):empty);
        var cleared=t("preview_cleared",knownCounts?Integer.toString(noWork?0:quote.cleared()):empty);
        var replaced=t("preview_replaced",knownCounts?Integer.toString(noWork?0:quotedReplacements):empty);
        drawPlacementCard(g,p,nameBox,name,p.text(),true);
        drawPlacementCard(g,p,priceBox,compactIssue!=null?compactIssue:price,
                compactIssue!=null?p.negative():priced&&site!=null?(site.affordable()?p.positive():p.negative()):p.muted(),true);
        drawPlacementCard(g,p,timeBox,time,estimated?p.accent():p.muted(),false);
        drawPlacementCard(g,p,workBox,work,knownCounts?p.text():p.muted(),false);
        drawPlacementCard(g,p,clearBox,cleared,knownCounts?p.text():p.muted(),false);
        drawPlacementCard(g,p,replaceBox,replaced,knownCounts?p.text():p.muted(),false);
        if(nameBox.contains(mx,my))hoverHint=new HoverHint(List.of(name,
                t("source_cells",blueprint.cells().size()),
                t("source_air_cells",blueprint.airPositions().size())),mx,my);
        else if(priceBox.contains(mx,my)){
            var hint=new ArrayList<Component>();
            if(compactIssue!=null){
                var detail=diagnosticMessage(true);
                hint.add(detail==null?compactIssue:detail);
            }
            hint.add(price);
            if(estimated&&quote.orderFee()>0){hint.add(t("order_fee_value",money(quote.orderFee())));hint.add(t("order_fee_when"));}
            hoverHint=new HoverHint(hint,mx,my);
        }else if(timeBox.contains(mx,my)){
            hoverHint=new HoverHint(List.of(t("preview_time",duration),modeLabel(speed),t("preview_time_hint")),mx,my);
        }else if(workBox.contains(mx,my)){
            hoverHint=new HoverHint(List.of(work,t("preview_placed_hint")),mx,my);
        }else if(clearBox.contains(mx,my)){
            hoverHint=new HoverHint(List.of(cleared,t("preview_cleared_hint")),mx,my);
        }else if(replaceBox.contains(mx,my)){
            hoverHint=new HoverHint(List.of(replaced,t("preview_replaced_hint")),mx,my);
        }
    }

    private void drawPlacementCard(GuiGraphicsExtractor g,EconomyStyle.Palette p,RealtyPanelLayout.Card card,
                                   Component value,int ink,boolean clip){
        EconomyStyle.panel(g,card.x(),card.y(),card.width(),card.height(),p.inset(),p.border());
        int usable=card.width()-8;
        if(clip&&font.width(value)>(int)(usable/.78f)){
            int budget=(int)(usable/.78f)-font.width("\u2026");
            value=Component.literal(font.plainSubstrByWidth(value.getString(),Math.max(1,budget))+"\u2026");
        }
        placementCardText(g,card,value,card.y(),card.height(),ink,1f);
    }

    private void placementCardText(GuiGraphicsExtractor g,RealtyPanelLayout.Card card,Component value,int top,int height,int ink,float scaleLimit){
        String text=value.getString();
        int measure=font.width(text);
        float scale=Math.min(scaleLimit,(card.width()-8)/(float)Math.max(1,measure));
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(card.x()+(card.width()-measure*scale)/2f),(float)(top+(height-font.lineHeight*scale)/2f));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text,0,0,ink,false);
        }finally{g.pose().popMatrix();}
    }

    private void drawCameraHint(GuiGraphicsExtractor g){
        var hint=t("camera_hint");
        int available=width-12, textWidth=font.width(hint);
        if(textWidth<=available){
            com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,hint,width/2,RealtyPanelLayout.CAMERA_HINT_TOP,0xffaaaaaa);
            return;
        }
        float scale=available/(float)textWidth;
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(width/2f),(float)(RealtyPanelLayout.CAMERA_HINT_TOP));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,hint,0,0,0xffaaaaaa);
        }finally{
            g.pose().popMatrix();
        }
    }

    private void drawSpeed(GuiGraphicsExtractor g){
        EconomyStyle.worldBackdrop(g,width,height);
        renderSpeedWindow(g,font,RealtySpeedLayout.of(width,height));
    }

    static void renderSpeedWindow(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,RealtySpeedLayout box){
        EconomyStyle.window(g,box.x(),box.y(),box.width(),box.height());
        drawSpeedText(g,font,t("speed_picker_title"),box.x()+box.width()/2,box.y()+RealtySpeedLayout.PADDING,box.innerWidth(),
                EconomyStyle.theme().text(),false,1f);
    }

    private static final Component[] SPEED_CARD_TITLES=java.util.Arrays.stream(RealtySpeed.values())
            .map(choice->t("speed_card_"+choice.name().toLowerCase(java.util.Locale.ROOT))).toArray(Component[]::new);
    private static final Component[] SPEED_CARD_RATES=java.util.Arrays.stream(RealtySpeed.values())
            .map(choice->choice.blocksPerSecond()==0?t("speed_card_immediate"):t("speed_card_rate",choice.blocksPerSecond())).toArray(Component[]::new);
    private static final Component[] SPEED_CARD_PRICES=java.util.Arrays.stream(RealtySpeed.values())
            .map(choice->t("speed_card_price",java.math.BigDecimal.valueOf(choice.cents(),2).stripTrailingZeros().toPlainString())).toArray(Component[]::new);
    private static final Component[] SPEED_CARD_PERK_PRICES=java.util.Arrays.stream(RealtySpeed.values())
            .map(choice->t("speed_card_price",java.math.BigDecimal.valueOf(choice.cents(true),2).stripTrailingZeros().toPlainString())).toArray(Component[]::new);
    private static Component speedCardPrice(RealtySpeed choice){
        return (choice.clientCents()==choice.cents(true)?SPEED_CARD_PERK_PRICES:SPEED_CARD_PRICES)[choice.ordinal()];
    }

    static void renderSpeedButton(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,Button button,RealtySpeed choice,
                                  boolean selected,boolean enabled,EconomyStyle.Motion motion,boolean russian,long elapsed){
        int x=button.getX(), y=button.getY(), w=button.getWidth(), h=button.getHeight();
        var theme=EconomyStyle.currentTheme();
        var palette=EconomyStyle.theme();
        int ink=enabled&&!selected&&theme==EconomyStyle.Theme.BLUE
                ?GamblingTheme.economySidebarButton(g,x,y,w,h,false,motion.hover(),motion.depression())
                :EconomyStyle.button(g,x,y,w,h,selected,enabled,motion);
        int depth=EconomyStyle.buttonDepth(w,h),face=h-depth;
        int offset=Math.round(GamblingTheme.economyButtonOffset(w,h,enabled,motion.depression()));
        if(choice==null){
            float scale=Math.min(1f,(face-2)/(float)font.lineHeight);
            int first=y+RealtySpeedLayout.labelTop(h,1,font.lineHeight,Math.round((font.lineHeight-2)*scale))+offset;
            drawSpeedText(g,font,button.getMessage(),x+w/2,first,w-8,ink,true,scale);
            return;
        }
        var preview=RealtySpeedLayout.preview(new RealtySpeedLayout.Card(x,y+offset,w,h),depth);
        float hover=enabled?motion.hover():0;
        if(preview.width()>4&&preview.height()>4){
            int fill=EconomyStyle.mix(palette.inset(),palette.accent(),hover*.10f);
            int edge=EconomyStyle.mix(palette.border(),palette.accent(),selected?.36f:hover*.46f);
            EconomyStyle.panel(g,preview.x(),preview.y(),preview.width(),preview.height(),fill,edge);
            if(enabled)RealtySpeedGlow.draw(g,preview,selected,hover,palette.accent());
            RealtySpeedPreviewRenderer.draw(g,preview,choice.blocksPerSecond(),elapsed);
        }
        if(h<70){
            // Extremely small GUIs retain all five actions and a miniature preview, never overlap text.
            int left=preview.right()+4,room=Math.max(1,x+w-4-left);
            float scale=Math.min(1f,(face-2)/(2f*font.lineHeight));
            int stride=Math.max(1,Math.round(font.lineHeight*scale));
            int first=y+RealtySpeedLayout.labelTop(h,2,stride,Math.round((font.lineHeight-2)*scale))+offset;
            drawSpeedText(g,font,button.getMessage(),left+room/2,first,room,ink,true,scale);
            drawSpeedText(g,font,speedCardPrice(choice),left+room/2,first+stride,room,ink,true,scale);
            return;
        }
        int center=x+w/2,textWidth=w-10;
        drawSpeedText(g,font,SPEED_CARD_TITLES[choice.ordinal()],center,y+4+offset,textWidth,ink,true,1f);
        drawSpeedText(g,font,SPEED_CARD_RATES[choice.ordinal()],center,y+face-22+offset,textWidth,ink,true,.95f);
        drawSpeedText(g,font,speedCardPrice(choice),center,y+face-11+offset,textWidth,ink,true,.9f);
    }

    private static void drawSpeedText(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,Component label,
                                      int center,int y,int width,int ink,boolean shadow,float maxScale){
        String text=label.getString();
        int textWidth=font.width(text);
        float scale=Math.min(maxScale,Math.max(1,width-2)/(float)Math.max(1,textWidth+(shadow?1:0)));
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)(center-textWidth*scale/2f),(float)(y));
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,text,0,0,ink,shadow);
        }finally{g.pose().popMatrix();}
    }

    private void drawReview(GuiGraphicsExtractor g){
        var p=EconomyStyle.theme();
        int rx=reviewX(),ry=reviewY(),rw=reviewW();
        EconomyStyle.worldBackdrop(g,width,height);
        int extra=reviewWarningExtra();
        EconomyStyle.window(g,rx,ry,rw,REVIEW_HEIGHT+extra);
        var heading=t("full_review");
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,heading,rx+rw/2-font.width(heading)/2,ry+9,p.text(),
                true);
        var lines=reviewWarningLines();
        for(int i=0;i<Math.min(lines.size(),3+extra/10);i++)
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,lines.get(i),rx+12,ry+25+i*10,p.muted(),false);
        if(quote==null)return;
        reviewLine(g,rx,ry+57+extra,rw,t("material_value",money(quote.materials())),p.text());
        reviewLine(g,rx,ry+70+extra,rw,t("labor_value",money(quote.labor())),p.text());
        reviewLine(g,rx,ry+83+extra,rw,t("replace_value",money(quote.replacement())),p.accent());
        if(quote.orderFee()>0){
            reviewLine(g,rx,ry+96+extra,rw,t("order_fee_value",money(quote.orderFee())),p.text());
            reviewLine(g,rx,ry+107+extra,rw,t("order_fee_short_when"),p.muted());
        }
        g.fill(rx+10,ry+119+extra,rx+rw-10,ry+120+extra,p.border());
        reviewLine(g,rx,ry+126+extra,rw,t("total_value",money(quote.total())),p.text());
    }

    private void reviewLine(GuiGraphicsExtractor g,int rx,int yy,int rw,Component label,int color){
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,font.plainSubstrByWidth(label.getString(),rw-24),rx+12,yy,color,false);
    }

    private void center(GuiGraphicsExtractor g,String value,int y,int ink){
        int limit=w-16;
        if(font.width(value)>limit)value=font.plainSubstrByWidth(value,Math.max(1,limit-font.width("…")))+"…";
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font,value,x+(w-font.width(value))/2,y,ink,false);
    }

    @Override public void onClose(){
        menuNavigation.cancel();
        finishLook();
        if(processing)return;
        if(selectingSpeed){chooseSpeed(speed);return;}
        if(reviewing){leaveReview();return;}
        returnHome();
    }

    void returnHome(){
        if(processing)return;
        finishLook();
        rememberLookMovement();
        boolean canReturn=!movedDuringLook&&insidePreviewTravel();
        finishPlacement();
        if(canReturn&&catalog instanceof RealtyCatalogScreen browser)browser.returnHome();
        else if(minecraft!=null)minecraft.gui.setScreen(null);
    }

    private void backToCatalog(){
        if(processing)return;
        finishLook();
        rememberLookMovement();
        exitPlacement(!movedDuringLook&&insidePreviewTravel());
    }

    private void finishPlacement(){
        finishLook();
        if(remoteHandle!=null)RealtyRemoteClient.end(remoteHandle.id());
        else callServer(player->{RealtyBuild.endOffer(player,offer);return true;},unused->{});
        left=true;++revision;++filterRevision;RealtyPreview.clear();
    }

    private void exitPlacement(boolean backToCatalog){
        finishPlacement();
        if(minecraft!=null)minecraft.gui.setScreen(backToCatalog?catalog:null);
    }

    @Override public void removed(){
        menuNavigation.cancel();finishLook();RealtyPreview.close();super.removed();}
}
