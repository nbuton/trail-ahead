import Toybox.Lang;
import Toybox.System;

// True until a moment of System.getTimer(), or false when there is none. The timer turns negative after the watch has been on
// for 25 days, and positive again 25 days later: so there is no safe number for "never", and only differences may be compared.
function before(moment as Number?) as Boolean {
    return moment != null && System.getTimer() - moment < 0;
}

// How much one call may do: the usual amount, or the amount for a slow watch. Most watches allow 240000 instructions per
// call, but the Forerunner 255 and 255S only 120000. The small screen is what tells them apart.
function work(usual as Number, slow as Number) as Number {
    return System.getDeviceSettings().screenWidth > 260 ? usual : slow;
}
