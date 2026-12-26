import Toybox.Lang;
import Toybox.Math;

// The last stretch of the way, to tell the direction of movement. The direction that the watch gives changes with every
// step and every inaccuracy of the GPS; the direction from a place some way back to here is steady.
class Track {
    const STEP = 8;                     // metres between two remembered places
    const NEAR = 20;                    // the arrow shows the direction over these last metres
    const JUMP = 200;                   // a longer step means that the position was lost for a while
    const SWING = 0.26;                 // the map stays as it is until the direction differs by 15 degrees

    var turn as Float = 0.0;            // direction that is up on the map, in radians
    var facing as Float = 0.0;          // direction of the arrow
    private var _xs as Array<Number> = [] as Array<Number>;     // the oldest first
    private var _ys as Array<Number> = [] as Array<Number>;
    private var _target as Float = 0.0;                         // where turn is going
    private var _known as Boolean = false;
    private var _swinging as Boolean = false;

    // Called once a second. mpu is metres per map unit, length how many metres back to look for the map.
    function update(x as Number, y as Number, mpu as Float, length as Number) as Void {
        var n = _xs.size();
        var step = n == 0 ? STEP.toFloat() : metres(x - _xs[n - 1], y - _ys[n - 1], mpu);
        if (step > JUMP) {
            _xs = [] as Array<Number>;
            _ys = [] as Array<Number>;
            n = 0;
        }
        if (n == 0 || step >= STEP) {
            _xs.add(x);
            _ys.add(y);
            n++;
            if (n > length / STEP + 2) {
                _xs = _xs.slice(1, null);
                _ys = _ys.slice(1, null);
                n--;
            }
            var near = direction(x, y, mpu, NEAR);
            if (near != null) {
                facing = near;
            }
            var far = direction(x, y, mpu, length);
            if (far != null) {
                if (!_known) {
                    _known = true;
                    turn = far;
                }
                _target = far;
            }
        }
        if (!_known) {
            return;
        }
        // turns in a few smooth steps, and only for a real change of direction
        var d = between(turn, _target);
        if (d.abs() > SWING) {
            _swinging = true;
        }
        if (_swinging) {
            turn = turn + d * 0.4;
            _swinging = d.abs() > 0.05;
        }
    }

    // Direction from the place that lies this far back along the way, or from the oldest one; null when that is too near
    // to tell, such as at the start or after turning round.
    private function direction(x as Number, y as Number, mpu as Float, length as Number) as Float? {
        var way = 0.0;
        var i = _xs.size() - 1;
        while (i > 0 && way < length) {
            way += metres(_xs[i] - _xs[i - 1], _ys[i] - _ys[i - 1], mpu);
            i--;
        }
        var dx = x - _xs[i];
        var dy = y - _ys[i];
        if (metres(dx, dy, mpu) < 15 || metres(dx, dy, mpu) < way * 0.3) {
            return null;
        }
        return Math.atan2(dx.toFloat(), -dy.toFloat()).toFloat();
    }

    private function metres(dx as Number, dy as Number, mpu as Float) as Float {
        var a = dx * mpu;
        var b = dy * mpu;
        return Math.sqrt(a * a + b * b).toFloat();
    }

    // The shortest way from one direction to another.
    private function between(from as Float, to as Float) as Float {
        var d = to - from;
        while (d > Math.PI) { d -= 2 * Math.PI; }
        while (d < -Math.PI) { d += 2 * Math.PI; }
        return d.toFloat();
    }
}
