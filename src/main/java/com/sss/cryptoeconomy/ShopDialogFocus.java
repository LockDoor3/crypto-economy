package com.sss.cryptoeconomy;

/** Keyboard focus inside the modal. Never activate a payment before the user selects it. */
enum ShopDialogFocus {
    NONE, CANCEL, PRIMARY, STACK;

    ShopDialogFocus next(boolean reverse,boolean hasStackAction){
        return switch(this){
            case NONE->reverse?(hasStackAction?STACK:PRIMARY):CANCEL;
            case CANCEL->reverse&&hasStackAction?STACK:PRIMARY;
            case PRIMARY->reverse||!hasStackAction?CANCEL:STACK;
            case STACK->reverse?PRIMARY:CANCEL;
        };
    }
}
