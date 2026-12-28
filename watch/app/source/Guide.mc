import Toybox.Lang;
import Toybox.Math;

// Tells the runner which way to take. The phone app looks for all places where a wrong path could be taken and describes them
// (Forks.java there explains the format); this class finds the one that comes next, and notices when a wrong path was taken.
// The map does not know every path. So it also warns, without needing the map, when the runner moves away from the route.
class Guide {
    const HEAD = 6;                 // bytes of a fork before its ways
    const WAY = 9;                  // and of each way
    const NOTICE = 60;              // metres before a fork at which it is announced
    const CARD = 100;               // and drawn
    const LAST = 15;                // and told again, where several ways could be taken
    const BEND = 40;                // the same for a bend of the route where the map has no junction
    const PASSED = 8;               // metres after which a fork lies behind
    const CLOSE = 45;               // the map stays large until this far behind a fork
    const EARLY = 100;              // metres before the zoom changes at which the map for it is prepared

    var nav as Navigator;
    var fork as Number = -1;        // offset in route.data of the next fork, or -1 when there is none
    var wrong as Boolean = false;   // on a wrong path
    var leaving as Boolean = false; // moving away from the route, on a path that the map may not know
    var lean as Number = 0;         // the real change of direction at the next fork, in degrees; the drawing spreads the angles
    private var _b as ByteArray;
    private var _first as Number;
    private var _last as Number = -1;       // the fork behind the runner
    private var _x as Number = 0;           // where that is, in map units
    private var _y as Number = 0;
    private var _bad as Number = 0;         // seconds nearer to a wrong path than to the right one
    private var _told as Number = -1;
    private var _toldNear as Number = -1;
    private var _leanOf as Number = -1;
    private var _usual as Float = 0.0;      // how far beside the route the runner is all the time: errors of the GPS and the GPX
    private var _sides as Array<Number> = [] as Array<Number>;  // metres beside the route in the last seconds, right is positive
    private var _growing as Number = 0;     // seconds of moving away
    private var _alongBefore as Number = 0;
    private var _hard as Number = -1;       // the next fork where several ways could be taken for each other
    private var _large as Boolean = false;  // the map is large because of a fork
    private var _until as Number = 0;       // and will be up to here, in metres from the start

    function initialize(n as Navigator) {
        nav = n;
        _b = n.route.data;
        _first = n.route.count * n.route.step;
        fork = _first < _b.size() ? _first : -1;
    }

    function hasForks() as Boolean {
        return _first < _b.size();
    }

    // Metres from the start of the route to a fork.
    function at(o as Number) as Number {
        return (_b[o] | (_b[o + 1] << 8)) * nav.route.unit;
    }

    function ahead() as Number {
        return fork < 0 ? 100000 : at(fork) - nav.along;
    }

    // True when the next fork is near enough to be drawn.
    function near() as Boolean {
        return ahead() <= (bend() ? BEND : CARD);
    }

    // True when the next fork is only a bend of the route, without another path on the map.
    function bend() as Boolean {
        return fork >= 0 && options() == 0 && wrongWays() == 0;
    }

    // How many ways could be taken by mistake for each other; 0 for a plain turn.
    function options() as Number {
        return _b[fork + 4] >> 4;
    }

    // Which of them is right, counted from the left.
    function choice() as Number {
        return _b[fork + 4] & 15;
    }

    function wrongWays() as Number {
        return _b[fork + 5];
    }

    // The angle of a way in the drawing, in degrees; way 0 is the right one.
    function angle(way as Number) as Number {
        return 2 * signed(fork + HEAD + WAY * way);
    }

    private function signed(o as Number) as Number {
        var v = _b[o];
        return v > 127 ? v - 256 : v;
    }

    // True where ways lie close together, so that the map should be large.
    function close() as Boolean {
        return nav.found && (wrong || leaving || _large);
    }

    // The place where the zoom changes next, in map units, or null when that is not soon. It lies a little behind the
    // change, because the map for it should last for a while.
    function change() as Array<Number>? {
        if (!nav.found || nav.offRoute || wrong || leaving) {
            return null;
        }
        if (_large) {
            return position(_until + 10);
        }
        var d = _hard < 0 ? -1 : at(_hard) - CARD;
        return d > nav.along && d - nav.along <= EARLY ? position(d + 20) : null;
    }

    // Decides on the large map. It stays between two forks that are near each other, instead of changing twice.
    private function look() as Void {
        var along = nav.along;
        var o = _last >= 0 ? _last : fork;
        _hard = -1;
        _large = false;
        while (o >= 0 && o < _b.size()) {
            var d = at(o);
            if (d - along > CARD + EARLY && !(_large && d - _until <= CARD)) {
                return;
            }
            if ((_b[o + 4] >> 4) > 1 && d + CLOSE > along) {
                if (d - along <= CARD || (_large && d - _until <= CARD)) {
                    _large = true;
                    _until = d + CLOSE;
                } else {
                    _hard = o;
                    return;
                }
            }
            o += HEAD + WAY * (1 + _b[o + 5]);
        }
    }

    // Called once a second after the navigator.
    function update(x as Number, y as Number, mpu as Float, moving as Boolean, exact as Boolean, alert as Boolean) as Void {
        if (!nav.found) {
            return;
        }
        drift(x, y, moving, exact, alert);
        if (!hasForks()) {
            var to = nav.toTurn();      // a route without forks still knows its turns
            if (!nav.offRoute && to >= 0 && to <= NOTICE && _told != nav.turn) {
                _told = nav.turn;
                tell(alert, nav.route.turns[nav.turn + 1], false);
            }
            return;
        }
        var along = nav.along;
        if (_last >= 0 && along < at(_last) - 30) {
            fork = _first;          // back at an earlier part of the route
            _last = -1;
            wrong = false;
        }
        var before = _last;
        while (fork >= 0 && at(fork) + PASSED < along) {
            _last = fork;
            fork += HEAD + WAY * (1 + _b[fork + 5]);
            if (fork >= _b.size()) {
                fork = -1;
            }
        }
        look();
        if (_last != before && _last >= 0) {
            _bad = 0;
            wrong = false;
            place(mpu);
        }
        if (nav.offRoute) {
            wrong = false;          // far away by now: the navigator shows the way back
            return;
        }
        check(x, y, mpu, alert);
        if (fork < 0 || wrong) {
            return;
        }
        if (_leanOf != fork) {
            _leanOf = fork;
            lean = turnAt(fork, mpu);
        }
        var d = at(fork) - along;
        if (d <= (bend() ? BEND : NOTICE) && _told != fork) {
            _told = fork;
            tell(alert, lean, bend());
        } else if (d <= LAST && options() > 1 && _toldNear != fork) {
            _toldNear = fork;
            tell(alert, lean, false);
        }
    }

    // Vibrates for a turn, with one pattern for left and another for right.
    private function tell(alert as Boolean, degrees as Number, plain as Boolean) as Void {
        if (alert && Settings.alerts && (Settings.turns == Settings.TURNS_ALL || (Settings.turns == Settings.TURNS_FORKS && !plain))) {
            Vibes.turn(degrees);
        }
    }

    // Is the runner moving away from the route? The distance alone would not do: under trees the GPS is often 10 m off, and so is the
    // GPX. So the usual distance is followed slowly, and what counts is a distance that becomes clearly larger than that.
    private function drift(x as Number, y as Number, moving as Boolean, exact as Boolean, alert as Boolean) as Void {
        var r = nav.route;
        var i = nav.index;
        var side = (r.x(i + 1) - r.x(i)).toFloat() * (y - nav.backY) - (r.y(i + 1) - r.y(i)).toFloat() * (x - nav.backX) < 0 ? -nav.away : nav.away;
        var jump = nav.along - _alongBefore;
        _alongBefore = nav.along;
        if (nav.offRoute || _sides.size() == 0 || jump > 60 || jump < -60) {
            _usual = side.toFloat();
            _sides = [side] as Array<Number>;
            _growing = 0;
            leaving = false;
            return;
        }
        if (nav.away < (exact ? 11 : 15)) {
            leaving = false;
        }
        if (!moving) {
            return;
        }
        var more = side - _usual;
        var far = side > 0 ? more : -more;
        if (nav.away >= (exact ? 18 : 25) && far >= (exact ? 14 : 18)) {
            var since = side - _sides[0];
            _growing = _growing > 0 || (side > 0 ? since : -since) >= 2 ? _growing + 1 : 0;
            _usual += more / 360;
        } else {
            _growing = 0;
            _usual += more / 60;
        }
        if (_growing == 4 && !leaving) {
            leaving = true;
            if (!wrong) {
                nav.buzz(alert, 4);
            }
        }
        _sides.add(side);
        if (_sides.size() > 6) {
            _sides = _sides.slice(1, null) as Array<Number>;
        }
    }

    // The change of direction at a fork, from the route before it and the right way after it.
    private function turnAt(o as Number, mpu as Float) as Number {
        var d = at(o);
        var from = position(d > 25 ? d - 25 : 0);
        var to = position(d);
        var ax = (to[0] - from[0]) * mpu + signed(o + 2);
        var ay = (to[1] - from[1]) * mpu + signed(o + 3);
        var bx = signed(o + HEAD + 3);
        var by = signed(o + HEAD + 4);
        return Math.toDegrees(Math.atan2(ax * by - ay * bx, ax * bx + ay * by)).toNumber();
    }

    // The direction of the route from just behind the runner to some metres ahead, or null when the runner is not on it.
    // Coming back to the route takes a smaller distance than leaving it, so that the map does not turn to and fro.
    function way(following as Boolean) as Float? {
        if (!nav.found || nav.offRoute || wrong || leaving || nav.away > (following ? 25 : 18)) {
            return null;
        }
        var from = position(nav.along - 4);
        var to = position(nav.along + 10);
        var dx = to[0] - from[0];
        var dy = to[1] - from[1];
        return dx * dx + dy * dy < 9 ? null : Math.atan2(dx.toFloat(), -dy.toFloat()).toFloat();
    }

    // Works out where the fork behind the runner is on the map.
    private function place(mpu as Float) as Void {
        var p = position(at(_last));
        _x = p[0] + (signed(_last + 2) / mpu).toNumber();
        _y = p[1] + (signed(_last + 3) / mpu).toNumber();
    }

    // The place on the route at a distance from its start, not far from the runner, in map units.
    private function position(d as Number) as Array<Number> {
        var r = nav.route;
        var i = nav.index;
        while (i > 0 && r.at(i) > d) { i--; }
        while (i < r.count - 2 && r.at(i + 1) < d) { i++; }
        var a = r.at(i);
        var n = r.at(i + 1) - a;
        var t = n > 0 ? (d - a).toFloat() / n : 0.0;
        return [r.x(i) + ((r.x(i + 1) - r.x(i)) * t).toNumber(), r.y(i) + ((r.y(i + 1) - r.y(i)) * t).toNumber()] as Array<Number>;
    }

    // After a fork: is the runner nearer to one of the wrong ways than to the right one?
    private function check(x as Number, y as Number, mpu as Float, alert as Boolean) as Void {
        if (_last < 0) {
            return;
        }
        var px = (x - _x) * mpu;
        var py = (y - _y) * mpu;
        var gone = Math.sqrt(px * px + py * py);
        if (gone > 110) {
            wrong = false;
            return;
        }
        var right = Math.sqrt(distance(_last + HEAD, px, py));
        var other = 1.0e6;
        for (var i = 1; i <= _b[_last + 5]; i++) {
            var d = distance(_last + HEAD + WAY * i, px, py);
            if (d < other) { other = d; }
        }
        other = Math.sqrt(other);
        if (right <= other || nav.away < 6) {
            _bad = 0;
            wrong = false;
        } else if (gone > 15 && other + 5 < right && other < 12) {
            _bad++;
            if (_bad == 4) {
                wrong = true;
                nav.buzz(alert, 4);
            }
        }
    }

    // Square of the distance to a way, in metres; the way is described from offset o on.
    private function distance(o as Number, px as Float, py as Float) as Float {
        var best = 1.0e9;
        var ax = 0;
        var ay = 0;
        for (var i = o + 1; i < o + WAY; i += 2) {
            var vx = signed(i) - ax;
            var vy = signed(i + 1) - ay;
            var n = vx * vx + vy * vy;
            var t = n > 0 ? ((px - ax) * vx + (py - ay) * vy) / n : 0.0;
            if (t < 0) { t = 0.0; } else if (t > 1) { t = 1.0; }
            var dx = ax + t * vx - px;
            var dy = ay + t * vy - py;
            var d = dx * dx + dy * dy;
            if (d < best) { best = d; }
            ax += vx;
            ay += vy;
        }
        return best;
    }
}
