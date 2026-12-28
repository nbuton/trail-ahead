import Toybox.Attention;
import Toybox.Lang;

// The vibrations for a turn: long for left, three short ones for right. Forerunner watches always vibrate with the same
// strength, so only the length and the number can tell them apart. The warnings (Navigator.buzz) are four of medium length.
module Vibes {
    const LEFT = [900] as Array<Number>;                        // milliseconds on, off, on, ...
    const RIGHT = [150, 130, 150, 130, 150] as Array<Number>;
    const AHEAD = [200] as Array<Number>;

    // For a change of direction in degrees, right is positive.
    function turn(degrees as Number) as Void {
        play(degrees <= -15 ? LEFT : (degrees >= 15 ? RIGHT : AHEAD));
    }

    // Left and then right, to learn them and to check that the watch vibrates.
    function show() as Void {
        play([900, 900, 150, 130, 150, 130, 150] as Array<Number>);
    }

    function play(times as Array<Number>) as Void {
        if (!(Attention has :vibrate)) {
            return;
        }
        var v = [] as Array<Attention.VibeProfile>;
        for (var i = 0; i < times.size(); i++) {
            v.add(new Attention.VibeProfile(i % 2 == 0 ? 100 : 0, times[i]));
        }
        Attention.vibrate(v);
    }
}
