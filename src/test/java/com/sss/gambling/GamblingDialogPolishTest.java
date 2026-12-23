package com.sss.gambling;

/** Offline regression for renderer geometry, result hitboxes, and presentation of protocol replies. */
public final class GamblingDialogPolishTest {
    private static void require(boolean valid, String why) { if (!valid) throw new AssertionError(why); }
    private static boolean near(double a, double b) { return Math.abs(a-b) < .001; }

    public static void main(String[] args) {
        for (int w : new int[]{20, 45, 93, 197, 242, 480}) {
            for (int h : new int[]{20, 47, 85, 168}) {
                int rows = 8;
                var field = new GamblingCards.Box(13, 27, w, h);
                var board = PlinkoView.previewLayout(field, rows);
                require(near(Math.hypot(board.dx()/2, board.dy()), board.dx()), "Equal distance between pegs in all directions");
                for (int row = 0; row < rows; row++)
                    require(near(board.pegX(row,0)+board.pegX(row,row), 2*field.x()+field.w()), "Centered peg row");
                for (int path = 0; path < (1 << rows); path++) {
                    var end = PlinkoView.ball(board,path,rows,PlinkoRules.duration(rows),17);
                    require(near(end[0], board.cellX(PlinkoRules.slot(path))), "Path still lands in the authoritative slot");
                    for (int k = 0; k <= 32; k++) {
                        var ball = PlinkoView.ball(board,path,rows,PlinkoRules.duration(rows)*k/32.0,17);
                        require(field.contains(ball[0]-1.65,ball[1]-1.65) && field.contains(ball[0]+1.65,ball[1]+1.65),
                                "Ball and pegs remain inside the original frame");
                    }
                }
            }
        }
        for (int width = 60; width <= 777; width++) for (int columns : new int[]{2,3,4,9}) {
            int edge = 13, min = width, max = 0;
            for (int col = 0; col < columns; col++) {
                var cell = GamblingCards.rowCell(13,11,width,20,columns,3,col);
                require(cell.x()==edge && cell.h()==20 && cell.y()==11, "Fixed gap and baseline");
                min = Math.min(min,cell.w()); max = Math.max(max,cell.w()); edge=cell.x()+cell.w()+3;
            }
            require(edge-3==13+width && max-min<=1, "No leftover right gutter");
        }
        var panels = new LotteryPanels();
        for (var dialog : new LotteryView.Dialog[]{LotteryView.Dialog.RESULT,LotteryView.Dialog.HISTORY}) {
            var b=panels.dialogBox(dialog,427,297); var close=GamblingCards.modalClose(b);
            require(close.w()==19 && close.h()==18, "Standard close control");
            require(panels.choose(dialog,427,297,close.center(),close.y()+8)==-2, "X closes result/history");
            require(panels.choose(dialog,427,297,b.center(),b.y()+b.h()-17)==-2, "Footer still closes");
            if(dialog==LotteryView.Dialog.RESULT)
                require(panels.choose(dialog,427,297,b.center(),b.y()+b.h()-39)==LotteryPanels.REPEAT, "Rebuy remains distinct from close");
        }
        for (String ack:new String[]{"slots_quote","slots_bought","slots_ack","slots_rolled","result","ready"})
            require(GamblingFeedback.forPlayer(ack).isEmpty(), "Protocol ack must not enter the message channel");
        for (String error:new String[]{"slots_quote_needed","funds","wager","stale","slots_reset_needed","slots_continue","lottery_active"})
            require(GamblingFeedback.forPlayer(error).equals(error), "Keep actionable server errors");
        System.out.println("PASS: Plinko preview geometry/all 256 endpoints, grid widths 60..777, result actions and quote/error routing.");
    }
}
