import Toybox.Lang;
import Toybox.Math;

// Tells which direction is up on the map, and where the arrow points.
//
// On a route, the map shows the way of the route ahead upwards: that has no errors of the GPS, turns before the runner does, and
// is right even before the first step. The arrow shows where the runner really goes, so an arrow that does not point up means:
// this is not the way. Somebody who keeps going elsewhere, or has no route, gets the direction of movement upwards.
//
// The direction of movement is an average over the way of the last metres, in which the newest metres count most. The direction
// that the watch gives (Activity.Info.currentHeading) is no help: on a real Forerunner 165 it keeps its last value when standing
// still, and does not follow the compass. The functions of Toybox.Sensor stop a data field.
class Track {
    const FIRST = 5;                    // metres of movement before the direction is known
    const STEP = 2;                     // shorter movements wait for the next second
    const MAP = 8.0;                    // metres after which a movement counts about a third, for the map
    const ARROW = 6.0;                  // and for the arrow
    const STILL = 5;                    // seconds of standing still after which the way before says nothing any more
    const JUMP = 200;                   // a longer step means that the position was lost for a while
    const SWING = 0.26;                 // the map stays as it is until the direction differs by 15 degrees
    const ELSEWHERE = 1.4;              // moving 80 degrees or more away from the route
    const AGAINST = 2.1;                // or 120 degrees: the wrong way round
    const LEAVE = 10.0;                 // metres of that after which the map no longer follows the route

    var turn as Float = 0.0;            // direction that is up on the map, in radians
    var facing as Float = 0.0;          // direction of the arrow
    var aimed as Boolean = false;       // whether facing is known
    var following as Boolean = true;    // the map shows the direction of the route
    var way as Float?;                  // direction of the route here, or null when not on a route
    private var _x as Number = 0;       // the last place that counted
    private var _y as Number = 0;
    private var _placed as Boolean = false;
    private var _fromX as Number = 0;   // the first one since the start or the last stop
    private var _fromY as Number = 0;
    private var _gone as Boolean = false;   // FIRST metres away from there
    private var _mapX as Float = 0.0;   // the averages
    private var _mapY as Float = 0.0;
    private var _arrowX as Float = 0.0;
    private var _arrowY as Float = 0.0;
    private var _moving as Float = 0.0; // direction of movement for the map
    private var _off as Float = 0.0;    // metres moved elsewhere than along the route, less those along it
    private var _against as Float = 0.0;    // metres moved against the route without a break
    private var _quiet as Number = 0;   // seconds of standing still
    private var _known as Boolean = false;
    private var _swinging as Boolean = false;

    // Called once a second. mpu is metres per map unit, route the direction of the route here, or null when there is none to follow.
    function update(x as Number, y as Number, mpu as Float, moves as Boolean, route as Float?) as Void {
        way = route;
        if (route == null) {
            _off = LEAVE;
            _against = 0.0;
            following = false;
        }
        if (moves) {
            _quiet = 0;
            move(x, y, mpu);
        } else {
            _quiet++;
            if (_quiet == STILL) {
                _placed = false;
            }
            if (route != null && (_quiet >= STILL || !_known)) {
                following = true;       // somebody who looks for the way sees where the route goes
                _off = 0.0;
                _against = 0.0;
            }
        }
        if (following) {
            swing(route as Float);
        } else if (moves && aimed) {
            swing(_moving);
        }
    }

    // True while the runner goes along the route in the wrong direction. Not at once, because the route may turn back here or lead over
    // the same path twice; and not for ever, because it may be on purpose.
    function backwards() as Boolean {
        return _against >= 40 && _against <= 90;
    }

    private function move(x as Number, y as Number, mpu as Float) as Void {
        var dx = (x - _x) * mpu;
        var dy = (y - _y) * mpu;
        var l = Math.sqrt(dx * dx + dy * dy).toFloat();
        if (!_placed || l > JUMP) {
            _placed = true;
            _gone = false;
            _x = x;
            _y = y;
            _fromX = x;
            _fromY = y;
            _mapX = 0.0;
            _mapY = 0.0;
            _arrowX = 0.0;
            _arrowY = 0.0;
            return;
        }
        if (l < STEP) {
            return;
        }
        _x = x;
        _y = y;
        var f = Math.pow(Math.E, -l / MAP).toFloat();
        _mapX = _mapX * f + dx;
        _mapY = _mapY * f + dy;
        f = Math.pow(Math.E, -l / ARROW).toFloat();
        _arrowX = _arrowX * f + dx;
        _arrowY = _arrowY * f + dy;
        if (!_gone) {
            dx = (x - _fromX) * mpu;
            dy = (y - _fromY) * mpu;
            _gone = dx * dx + dy * dy >= FIRST * FIRST;
        }
        if (_gone) {
            _moving = Math.atan2(_mapX, -_mapY).toFloat();
            facing = Math.atan2(_arrowX, -_arrowY).toFloat();
            aimed = true;
        }
        if (way != null) {
            compare(l, _gone ? between(way as Float, facing).abs() : 0.0);
        }
    }

    // Does the runner go along the route? differs is the angle between the two directions, over the last l metres.
    private function compare(l as Float, differs as Float) as Void {
        _against = differs > AGAINST ? _against + l : 0.0;
        _off += differs > ELSEWHERE ? l : -l;
        if (_off >= LEAVE) {
            _off = LEAVE;
            following = false;
        } else if (_off <= 0) {
            _off = 0.0;
            following = true;
        }
    }

    // Turns the map in a few smooth steps, and only for a real change of direction.
    private function swing(to as Float) as Void {
        if (!_known) {
            _known = true;
            turn = to;
        }
        var d = between(turn, to);
        if (d.abs() > SWING) {
            _swinging = true;
        }
        if (_swinging) {
            turn = turn + d * 0.6;
            _swinging = d.abs() > 0.05;
        }
    }

    // The shortest way from one direction to another.
    private function between(from as Float, to as Float) as Float {
        var d = to - from;
        while (d > Math.PI) { d -= 2 * Math.PI; }
        while (d < -Math.PI) { d += 2 * Math.PI; }
        return d.toFloat();
    }
}
