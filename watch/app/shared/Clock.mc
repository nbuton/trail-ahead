import Toybox.Lang;
import Toybox.System;

// True until a moment of System.getTimer(), or false when there is none. The timer turns negative after the watch has been on
// for 25 days, and positive again 25 days later: so there is no safe number for "never", and only differences may be compared.
function before(moment as Number?) as Boolean {
    return moment != null && System.getTimer() - moment < 0;
}
