import Toybox.Lang;

// Notices early that the runner drifts away from the route, on a path that leaves it at a small angle or runs beside it. The arrow
// hardly shows that. Guide.drift() finds the same with more certainty, but later, and vibrates; this one is only shown on the map, so it
// may be wrong now and then when the GPS is poor.
class Beside {
    var on as Boolean = false;
    private var _usual as Float = 0.0;      // how far beside the route the runner is all the time, right is positive: errors of the GPS and the GPX
    private var _sides as Array<Number> = [] as Array<Number>;  // the same in each of the last seconds
    private var _growing as Number = 0;     // seconds of being too far
    private var _along as Number = 0;

    // Called once a second after the navigator.
    function update(nav as Navigator, x as Number, y as Number, moving as Boolean, exact as Boolean) as Void {
        if (!nav.found) {
            return;
        }
        var r = nav.route;
        var i = nav.index;
        var side = (r.x(i + 1) - r.x(i)).toFloat() * (y - nav.backY) - (r.y(i + 1) - r.y(i)).toFloat() * (x - nav.backX) < 0 ? -nav.away : nav.away;
        var jump = nav.along - _along;
        _along = nav.along;
        if (nav.offRoute || _sides.size() == 0 || jump > 60 || jump < -60) {
            _usual = side.toFloat();
            _sides = [side] as Array<Number>;
            _growing = 0;
            on = false;
            return;
        }
        if (nav.away < (exact ? 8 : 12)) {
            on = false;
        }
        if (!moving) {
            return;
        }
        var more = side - _usual;
        if (nav.away >= (exact ? 12 : 18) && (side > 0 ? more : -more) >= (exact ? 9 : 13)) {
            var since = side - _sides[0];
            _growing = _growing > 0 || (side > 0 ? since : -since) >= 2 ? _growing + 1 : 0;
            _usual += more / 360;
        } else {
            _growing = 0;
            _usual += more / 150;
        }
        if (_growing == 4) {
            on = true;
        }
        _sides.add(side);
        if (_sides.size() > 6) {
            _sides = _sides.slice(1, null) as Array<Number>;
        }
    }
}
