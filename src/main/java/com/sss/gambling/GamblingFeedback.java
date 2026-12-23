package com.sss.gambling;

/** Only user-facing statuses belong in the HUD; successful protocol replies still reach their controllers. */
final class GamblingFeedback {
    private GamblingFeedback() {}

    static String forPlayer(String status) {
        return switch (status) {
            case "ready", "wait", "open_gui", "result", "running", "plinko_started", "plinko_result",
                    "slots_quote", "slots_rolled", "slots_bought", "slots_ack",
                    "lottery_bought", "lottery_scratch", "lottery_result" -> "";
            default -> status;
        };
    }
}
