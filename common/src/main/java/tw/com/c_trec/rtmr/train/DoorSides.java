package tw.com.c_trec.rtmr.train;

/**
 * The driver's door inputs (KaizPatchX jump + A / D keys and control panel buttons) as the
 * driven car's own door state (bit 0 = Door_OpenRight, bit 1 = Door_OpenLeft of that car).
 * <p>
 * KaizPatchX sent these in the frame of a car running direction 0 and its Formation gave every car the value turned
 * by that car's own direction. RTMR's Formation is AppleExtended's: the sending car gets the value as is and the
 * other cars get it turned when they run the other way. So the K inputs are turned here into the sending car's own
 * frame; every car then ends with the same doors as in KaizPatchX. Sending K's value unturned would open the other
 * side of a car running direction 1 and swap the panel's buttons.
 */
public final class DoorSides {
    private DoorSides() {
    }

    /** the two door bits swapped */
    public static int swap(int state) {
        return ((state & 1) << 1) | ((state >> 1) & 1);
    }

    /**
     * jump + D (right) / A (left): K toggled the left bit (from cab 0) or the right bit (from cab 1) for D, the other
     * one for A (K RTMKeyHandlerClient.java:246-278); returns the new own state
     */
    public static int keyToggle(int ownState, int cabDirection, boolean rightKey) {
        boolean cab0 = cabDirection == 0;
        int bit = (rightKey == cab0) ? 2 : 1;
        return (ownState & 3) ^ bit;
    }

    /**
     * control panel: K's state from the right (buttonDoor[0]) / left button (K GuiTrainControlPanel), in the frame of
     * direction 0, turned into the own frame of a car running {@code trainDirection}
     */
    public static int panelState(int right, int left, int trainDirection, int cabDirection) {
        boolean dir = ((trainDirection ^ cabDirection) & 1) == 0;
        int k = dir ? (right << 1 | left) : (left << 1 | right);
        return trainDirection == 0 ? k : swap(k);
    }
}
