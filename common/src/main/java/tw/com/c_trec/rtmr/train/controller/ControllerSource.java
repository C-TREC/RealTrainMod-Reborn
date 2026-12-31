package tw.com.c_trec.rtmr.train.controller;

import org.jetbrains.annotations.Nullable;

/** Where the readings of the train controller come from */
interface ControllerSource {
    /** null: no controller connected */
    @Nullable
    ControllerState read();
}
