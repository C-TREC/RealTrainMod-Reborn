package tw.com.c_trec.rtmr.train.controller;

import java.util.Set;

/** One reading of a connected train controller: its name, the lever and the buttons held down */
record ControllerState(String name, LeverPosition lever, Set<ControllerButton> pressed) {
}
