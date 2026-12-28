import Toybox.Attention;
import Toybox.Lang;
import Toybox.Math;

// Follows the runner along the route.
class Navigator {
    const OFF_ROUTE = 40;           // metres
    const BACK_ON_ROUTE = 25;

    var route as Route;
    var index as Number = 0;        // the runner is between points index and index + 1
    var along as Number = 0;        // metres from the start
    var away as Number = 0;         // metres from the route
    var found as Boolean = false;
    var offRoute as Boolean = false;
    var backX as Number = 0;        // nearest place on the route, in map units
    var backY as Number = 0;
    var turn as Number = 0;         // next entry in route.turns
    var part as Float = 0.0;        // how much of the way from point index to the next one is done

    private var _most as Number;    // route points checked per second when searching the whole route
    private var _offFor as Number = 0;
    private var _scanAt as Number = 0;
    private var _scanBest as Float = 1.0e12;
    private var _scanIndex as Number = 0;
    private var _backwards as Number = 0;   // metres run against the route
    private var _hx as Float = 0.0;         // running direction, or 0, 0 when unknown
    private var _hy as Float = 0.0;
    private var _c as Float = 0.0;  // results of nearest(): cost, square of the distance, point and part
    private var _d as Float = 0.0;
    private var _i as Number = 0;
    private var _t as Float = 0.0;

    function initialize(r as Route) {
        route = r;
        _most = work(500, 150);
    }

    function left() as Number {
        return route.length > along ? route.length - along : 0;
    }

    function arrived() as Boolean {
        return found && !offRoute && left() < 25;
    }

    // True while the whole route is being searched, which takes most of a compute() call.
    function searching() as Boolean {
        return !found || away > OFF_ROUTE || _backwards > 30;
    }

    // Metres to the next turn; far below zero when there is none.
    function toTurn() as Number {
        return turn < route.turns.size() ? route.turns[turn] - along : -1000;
    }

    // Called once a second. mpu is metres per map unit; heading is null when standing still;
    // alert allows vibration.
    function update(x as Number, y as Number, mpu as Float, heading as Float?, alert as Boolean) as Void {
        _hx = heading == null ? 0.0 : Math.sin(heading).toFloat();
        _hy = heading == null ? 0.0 : -Math.cos(heading).toFloat();
        if (!found && _scanAt == 0) {
            nearest(x, y, 0, 60);   // most runs begin at the start of the route
            if (Math.sqrt(_c) * mpu < OFF_ROUTE) {
                take(x, y, mpu);
                found = true;
            }
        }
        if (found) {
            var before = along;
            nearest(x, y, index > 3 ? index - 3 : 0, index + 40);
            take(x, y, mpu);
            _backwards = along < before ? _backwards + before - along : (along > before ? 0 : _backwards);
        }
        // search again when lost, or on the wrong pass of a route that uses a path twice
        if (searching()) {
            scan(x, y, mpu);
        }
        if (!found) {
            return;
        }
        if (away > OFF_ROUTE) {
            _offFor++;
            if (_offFor == 5 && !offRoute) {
                offRoute = true;
                buzz(alert, 4);
            }
        } else if (away < BACK_ON_ROUTE) {
            _offFor = 0;
            if (offRoute) {
                offRoute = false;
                buzz(alert, 1);
            }
        }
        turn = 0;
        while (turn < route.turns.size() && route.turns[turn] < along - 5) {
            turn += 2;
        }
    }

    // Searches the whole route over several calls, for the start and after a detour or a shortcut.
    private function scan(x as Number, y as Number, mpu as Float) as Void {
        var to = _scanAt + _most;
        nearest(x, y, _scanAt, to);
        // prefer the earlier place where the route passes twice
        if (Math.sqrt(_c) * mpu + 10 < Math.sqrt(_scanBest) * mpu) {
            _scanBest = _c;
            _scanIndex = _i;
        }
        _scanAt = to;
        if (to < route.count - 1) {
            return;
        }
        var best = Math.sqrt(_scanBest) * mpu;
        if (!found || best < BACK_ON_ROUTE) {
            _backwards = 0;
            nearest(x, y, _scanIndex, _scanIndex + 1);
            take(x, y, mpu);
            if (!found) {
                found = true;
                offRoute = away > OFF_ROUTE; // not at the start yet: show the way without an alert
                _offFor = offRoute ? 5 : 0;
            }
        }
        _scanAt = 0;
        _scanBest = 1.0e12;
    }

    // Finds the closest place on the route between two points.
    private function nearest(x as Number, y as Number, from as Number, to as Number) as Void {
        if (to > route.count - 1) {
            to = route.count - 1;
        }
        _c = 1.0e12;
        _d = 1.0e12;
        _i = from;
        _t = 0.0;
        if (from >= to) {
            return;
        }
        // this loop runs for many points, so it reads the packed points directly
        var b = route.data;
        var k = route.scale;
        var ox = (route.left - x).toFloat();
        var oy = (route.top - y).toFloat();
        var hx = _hx;
        var hy = _hy;
        var w = route.step;
        var o = from * w;
        var ax = ox + (b[o] | (b[o + 1] << 8)) * k;
        var ay = oy + (b[o + 2] | (b[o + 3] << 8)) * k;
        for (var i = from; i < to; i++) {
            o += w;
            var bx = ox + (b[o] | (b[o + 1] << 8)) * k;
            var by = oy + (b[o + 2] | (b[o + 3] << 8)) * k;
            var vx = bx - ax;
            var vy = by - ay;
            var n = vx * vx + vy * vy;
            var t = n > 0 ? -(ax * vx + ay * vy) / n : 0.0;
            if (t < 0) { t = 0.0; } else if (t > 1) { t = 1.0; }
            var px = ax + t * vx;
            var py = ay + t * vy;
            var d = px * px + py * py;
            // a part that leads the other way counts as about 40 m further
            var c = vx * hx + vy * hy < 0 ? d + 2600.0 : d;
            if (c < _c) {
                _c = c;
                _d = d;
                _i = i;
                _t = t;
            }
            ax = bx;
            ay = by;
        }
    }

    private function take(x as Number, y as Number, mpu as Float) as Void {
        index = _i;
        away = (Math.sqrt(_d) * mpu).toNumber();
        var a = route.at(_i);
        along = a + ((route.at(_i + 1) - a) * _t).toNumber();
        part = _t;
        a = route.x(_i);
        backX = a + ((route.x(_i + 1) - a) * _t).toNumber();
        a = route.y(_i);
        backY = a + ((route.y(_i + 1) - a) * _t).toNumber();
    }

    function buzz(alert as Boolean, times as Number) as Void {
        if (!alert || !Settings.alerts || !(Attention has :vibrate)) {
            return;
        }
        var v = [] as Array<Attention.VibeProfile>;
        for (var i = 0; i < times; i++) {
            v.add(new Attention.VibeProfile(100, 350));
            v.add(new Attention.VibeProfile(0, 200));
        }
        Attention.vibrate(v);
    }
}
