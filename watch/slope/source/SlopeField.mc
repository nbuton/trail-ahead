import Toybox.Activity;
import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Math;
import Toybox.System;
import Toybox.WatchUi;

// Two views: the whole route with what is done of its climb, and the climb that comes next or is under way. The field changes
// between them by itself, unless the menu fixes one. A tap shows the other one for a moment. Under both is a row of up to three
// values, such as pace and heart rate, chosen in the menu.
class SlopeField extends WatchUi.DataField {
    private const WORLD = 33554432.0d;
    private const NOTICE = 200;         // metres before a climb at which it is announced

    private var _link as RouteLink = new RouteLink();
    private var _nav as Navigator?;
    private var _shown as Number = 0;   // the number of _link.changes that _nav was made for
    private var _climb as Number = 0;   // current or next entry in route.climbs
    private var _told as Number = -1;
    private var _otherUntil as Number?;     // until when a tap shows the other view
    private var _fix as Boolean = false;
    private var _whole as Array<Number> = [] as Array<Number>;     // heights along the whole route, for its view
    private var _low as Number = 0;
    private var _info as Activity.Info?;
    private var _speed as Float = 0.0;      // metres per second, smoothed over a few seconds
    private var _high as Number = 0;

    function initialize() {
        DataField.initialize();
    }

    function compute(info as Activity.Info) as Void {
        _info = info;
        var now = info.currentSpeed == null ? 0.0 : info.currentSpeed as Float;
        _speed = now < 0.3 || _speed < 0.3 ? now : _speed + (now - _speed) * 0.3;
        if (_shown != _link.changes) {
            _shown = _link.changes;
            _nav = null;                // free the memory before loading
            _climb = 0;
            _told = -1;
            var r = _link.load();
            if (r != null) {
                _nav = new Navigator(r);
                survey(r);
            }
        }
        var on = info.timerState == Activity.TIMER_STATE_ON;
        _link.tick(on);
        var at = info.currentLocation;
        if (at == null) {
            return;
        }
        _fix = true;
        if (_nav == null) {
            return;
        }
        var nav = _nav as Navigator;
        var p = at.toRadians();
        var s = Math.sin(p[0]);
        var x = ((p[1] / (2 * Math.PI) + 0.5d) * WORLD).toNumber();
        var y = ((0.5d - Math.ln((1 + s) / (1 - s)) / (4 * Math.PI)) * WORLD).toNumber();
        var speed = info.currentSpeed;
        follow(nav, x, y, (40075017.0 / WORLD * Math.cos(p[0])).toFloat(), speed != null && speed > 0.5 ? info.currentHeading : null, on);
    }

    private function follow(nav as Navigator, x as Number, y as Number, mpu as Float, heading as Float?, on as Boolean) as Void {
        nav.update(x, y, mpu, heading, false);      // the map tells about the way itself
        if (!nav.found) {
            return;
        }
        var c = nav.route.climbs;
        _climb = 0;
        while (_climb < c.size() && c[_climb + 1] <= nav.along) {
            _climb += 5;
        }
        if (_climb < c.size() && _climb != _told && !nav.offRoute && c[_climb] - nav.along <= NOTICE) {
            _told = _climb;
            nav.buzz(on, 2);
        }
    }

    // Heights at even distances. The points of the route are too many to look at in every update.
    private const COLUMNS = 64;
    private function survey(r as Route) as Void {
        _whole = new [COLUMNS + 1] as Array<Number>;
        _low = 100000;
        _high = -100000;
        var i = 0;
        for (var k = 0; k <= COLUMNS; k++) {
            var d = (r.length.toFloat() * k / COLUMNS).toNumber();
            while (i < r.count - 2 && r.at(i + 1) < d) { i++; }
            var h = height(r, i, d).toNumber();
            _whole[k] = h;
            if (h < _low) { _low = h; }
            if (h > _high) { _high = h; }
        }
    }

    function tapped() as Void {
        _otherUntil = before(_otherUntil) ? null : System.getTimer() + 15000;
        WatchUi.requestUpdate();
    }

    private function climbView() as Boolean {
        return before(_otherUntil) ? !usualView() : usualView();
    }

    private function usualView() as Boolean {
        if (_nav == null || Settings.view == Settings.WHOLE) {
            return false;
        }
        var nav = _nav as Navigator;
        var c = nav.route.climbs;
        return Settings.view == Settings.CLIMB || (_climb < c.size() && c[_climb] - nav.along <= NOTICE);
    }

    private function text(id as ResourceId, values as Array) as String {
        return Lang.format(WatchUi.loadResource(id) as String, values);
    }

    private function distance(m as Number) as String {
        if (m < 1000) {
            return (m > 30 ? (m + 5) / 10 * 10 : (m < 0 ? 0 : m)) + " m";
        }
        return (m / 1000.0).format(m >= 20000 ? "%d" : "%.1f") + " km";
    }

    // Height and slope of the route at a distance from the start.
    private function height(r as Route, i as Number, d as Number) as Float {
        while (i < r.count - 2 && r.at(i + 1) < d) { i++; }
        var a = r.at(i);
        var n = r.at(i + 1) - a;
        var t = n > 0 ? (d - a).toFloat() / n : 0.0;
        if (t > 1) { t = 1.0; } else if (t < 0) { t = 0.0; }
        return r.height(i) + (r.height(i + 1) - r.height(i)) * t;
    }

    private function color(percent as Numeric) as Number {
        if (percent < -3) {
            return 0x4AA8FF;            // downhill
        }
        return percent < 3 ? 0x55BB55 : (percent < 6 ? 0xE8C820 : (percent < 10 ? 0xFF8C1A : (percent < 15 ? 0xF03030 : 0xC040FF)));
    }

    function onUpdate(dc as Dc) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
        dc.clear();
        if (dc has :setAntiAlias) {
            dc.setAntiAlias(true);
        }
        var center = Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER;
        var nav = _nav;
        var large = h * 390 > 250 * System.getDeviceSettings().screenHeight;    // 250 pixels on a screen of 390
        if (_link.progress >= 0 || nav == null || !_fix || !nav.found || nav.arrived()) {
            var say = _link.progress >= 0 ? text(Rez.Strings.Receiving, [_link.progress]) : WatchUi.loadResource(nav == null ? Rez.Strings.NoRoute
                : (!_fix ? Rez.Strings.Waiting : (!nav.found ? Rez.Strings.Searching : Rez.Strings.Arrived))) as String;
            dc.drawText(w / 2, h / 2 - (large ? 20 : 0), large ? Graphics.FONT_SMALL : Graphics.FONT_TINY, say, center);
            if (large && nav == null && _link.progress < 0) {
                dc.setColor(0xAAAAAA, Graphics.COLOR_TRANSPARENT);
                dc.drawText(w / 2, h / 2 + 25, Graphics.FONT_XTINY, WatchUi.loadResource(Rez.Strings.HowTo) as String, center);
            }
            if (large) {
                drawValues(dc, h * 0.7);
            }
            return;
        }
        var r = nav.route;
        var i = nav.index;
        var here = height(r, i, nav.along);
        var end = nav.along + 100 < r.length ? nav.along + 100 : r.length;
        var grade = end - nav.along < 20 ? 0 : Math.round(100 * (height(r, i, end) - here) / (end - nav.along)).toNumber();
        if (!large) {
            dc.setColor(color(grade), Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h / 2, h > 110 ? Graphics.FONT_NUMBER_MEDIUM : Graphics.FONT_MEDIUM, grade + "%", center);
            return;
        }
        if (nav.offRoute) {
            dc.setColor(0xF03030, Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h * 0.09, Graphics.FONT_XTINY, text(Rez.Strings.Off, [distance(nav.away)]), center);
        }
        var climbed = r.climbed(i) + ((r.climbed(i + 1) - r.climbed(i)) * nav.part).toNumber();
        if (climbView()) {
            drawClimb(dc, nav, here, grade);
        } else {
            drawWhole(dc, nav, here, climbed);
        }
    }

    // The whole route: its profile with the runner on it, and how much of the climb is done.
    private function drawWhole(dc as Dc, nav as Navigator, here as Float, climbed as Number) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var r = nav.route;
        var center = Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER;
        var all = r.climbed(r.count - 1);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * 0.2, Graphics.FONT_MEDIUM, climbed + " / " + all + " m", center);
        if (!nav.offRoute) {
            dc.setColor(0xAAAAAA, Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h * 0.09, Graphics.FONT_XTINY, WatchUi.loadResource(Rez.Strings.Climbed) as String, center);
        }
        // the profile: what is done is grey, the rest coloured by slope
        var x0 = w * 0.05;
        var width = w * 0.9;
        var values = drawValues(dc, h * ROW);
        var top = h * (values ? 0.28 : 0.33);
        var bottom = h * (values ? 0.52 : 0.62);
        var range = _high - _low < 60 ? 60 : _high - _low;
        var tall = bottom - top - 10;
        var part = r.length > 0 ? nav.along.toFloat() / r.length : 0.0;
        for (var k = 0; k < COLUMNS; k++) {
            var grade = 100.0 * (_whole[k + 1] - _whole[k]) * COLUMNS / (r.length + 1);
            var xa = x0 + width * k / COLUMNS;
            var xb = x0 + width * (k + 1) / COLUMNS;
            dc.setColor((k + 1.0) / COLUMNS <= part ? 0x666666 : color(grade), Graphics.COLOR_TRANSPARENT);
            dc.fillPolygon([[xa, bottom], [xa, bottom - 10 - tall * (_whole[k] - _low) / range], [xb, bottom - 10 - tall * (_whole[k + 1] - _low) / range], [xb, bottom]] as Array<Point2D>);
        }
        runner(dc, x0 + width * part, bottom - 10 - tall * (here - _low) / range, bottom);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * 0.7, Graphics.FONT_TINY, text(Rez.Strings.Left, [all > climbed ? all - climbed : 0, distance(nav.left())]), center);
        // which climb of how many
        var c = r.climbs;
        dc.setColor(0xAAAAAA, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * 0.79, Graphics.FONT_XTINY, _climb >= c.size() ? WatchUi.loadResource(Rez.Strings.NoClimb) as String
            : text(Rez.Strings.Which, [_climb / 5 + 1, c.size() / 5]), center);
        if (_climb < c.size()) {
            dc.setColor(color(c[_climb + 3]), Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h * 0.87, Graphics.FONT_XTINY, c[_climb] <= nav.along ? WatchUi.loadResource(Rez.Strings.ClimbOn) as String
                : text(Rez.Strings.ClimbIn, [distance(c[_climb] - nav.along)]), center);
        }
    }

    // The climb under way or the next one, alone.
    private function drawClimb(dc as Dc, nav as Navigator, here as Float, grade as Number) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var r = nav.route;
        var center = Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER;
        var c = r.climbs;
        if (_climb >= c.size()) {
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h / 2, Graphics.FONT_SMALL, WatchUi.loadResource(Rez.Strings.NoClimb) as String, center);
            return;
        }
        var start = c[_climb];
        var end = c[_climb + 1];
        var on = nav.along >= start;
        if (!nav.offRoute) {
            dc.setColor(0xAAAAAA, Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h * 0.09, Graphics.FONT_XTINY, text(Rez.Strings.Which, [_climb / 5 + 1, c.size() / 5]), center);
        }
        // before the climb how far it is, on it the slope of the next 100 m
        dc.setColor(on ? color(grade) : Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        if (on) {
            dc.drawText(w / 2, h * 0.21, Graphics.FONT_NUMBER_MILD, grade + "%", center);
        } else {
            dc.drawText(w / 2, h * 0.2, Graphics.FONT_SMALL, text(Rez.Strings.ClimbIn, [distance(start - nav.along)]), center);
        }
        // its profile
        var i = nav.index;
        while (i > 0 && r.at(i) > start) { i--; }
        while (i < r.count - 2 && r.at(i + 1) < start) { i++; }
        var columns = 32;
        var hs = new [columns + 1] as Array<Float>;
        var low = 100000.0;
        var high = -100000.0;
        for (var k = 0; k <= columns; k++) {
            var d = start + (end - start) * k / columns;
            while (i < r.count - 2 && r.at(i + 1) < d) { i++; }
            hs[k] = height(r, i, d);
            if (hs[k] < low) { low = hs[k]; }
            if (hs[k] > high) { high = hs[k]; }
        }
        var x0 = w * 0.07;
        var width = w * 0.86;
        var values = drawValues(dc, h * ROW);
        var top = h * (values ? 0.29 : 0.32);
        var bottom = h * (values ? 0.52 : 0.6);
        var range = high - low < 20 ? 20.0 : high - low;
        var tall = bottom - top - 10;
        var part = (nav.along - start).toFloat() / (end - start);
        for (var k = 0; k < columns; k++) {
            var xa = x0 + width * k / columns;
            var xb = x0 + width * (k + 1) / columns;
            dc.setColor((k + 1.0) / columns <= part ? 0x666666 : color(100.0 * (hs[k + 1] - hs[k]) * columns / (end - start)), Graphics.COLOR_TRANSPARENT);
            dc.fillPolygon([[xa, bottom], [xa, bottom - 10 - tall * (hs[k] - low) / range], [xb, bottom - 10 - tall * (hs[k + 1] - low) / range], [xb, bottom]] as Array<Point2D>);
        }
        if (on) {
            var y = bottom - 10 - tall * (here - low) / range;
            runner(dc, x0 + width * part, y > bottom - 5 ? bottom - 5 : y, bottom);
        }
        // the whole climb, and what is left of it
        dc.setColor(color(c[_climb + 3]), Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * 0.67, Graphics.FONT_SMALL, text(Rez.Strings.ClimbSize, [c[_climb + 3], distance(end - start)]), center);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * 0.76, Graphics.FONT_XTINY, text(Rez.Strings.ClimbMore, [c[_climb + 2], c[_climb + 4]]), center);
        if (on) {
            var up = hs[columns] - here;
            dc.drawText(w / 2, h * 0.85, Graphics.FONT_XTINY, text(Rez.Strings.ClimbLeft, [up > 0 ? up.toNumber() : 0, distance(end - nav.along)]), center);
        }
    }

    private const ROW = 0.578;          // where the values are, as a part of the height
    private const HEART_WIDTH = 24;     // of the drawing before the heart rate

    // The values that the runner chose, side by side. False when there are none.
    private function drawValues(dc as Dc, y as Numeric) as Boolean {
        var shown = [] as Array<Number>;
        for (var i = 0; i < Settings.values.size(); i++) {
            if (Settings.values[i] != Settings.NOTHING) {
                shown.add(Settings.values[i]);
            }
        }
        var n = shown.size();
        if (n == 0 || _info == null) {
            return n > 0;
        }
        var w = dc.getWidth();
        var texts = [] as Array<String>;
        var widths = [] as Array<Number>;
        var free = (w * 0.92).toNumber();
        var heartWidth = w < 300 ? 17 : HEART_WIDTH;
        for (var i = 0; i < n; i++) {
            texts.add(value(shown[i], _info as Activity.Info));
            widths.add(dc.getTextWidthInPixels(texts[i], Graphics.FONT_TINY) + (shown[i] == Settings.HEART ? heartWidth : 0));
            free -= widths[i];
        }
        var gap = n > 1 ? free / (n - 1) : 0;
        gap = gap > 28 ? 28 : gap;
        var x = (w * 0.92 - free + (n - 1) * gap) / -2 + w / 2;
        for (var i = 0; i < n; i++) {
            var left = x;
            if (shown[i] == Settings.HEART) {
                heart(dc, x + (w < 300 ? 6 : 9), y);
                left += heartWidth;
            }
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.drawText(left, y, Graphics.FONT_TINY, texts[i], Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
            x += widths[i] + gap;
        }
        return true;
    }

    private function value(kind as Number, info as Activity.Info) as String {
        if (kind == Settings.PACE) {
            return pace(_speed);
        } else if (kind == Settings.AVERAGE) {
            return "ø " + pace(info.averageSpeed);
        } else if (kind == Settings.SPEED) {
            return (_speed * 3.6).format("%.1f") + " km/h";
        } else if (kind == Settings.DISTANCE) {
            var d = info.elapsedDistance;
            d = d == null ? 0.0 : d / 1000;
            return d.format(d < 100 ? "%.2f" : "%.1f") + " km";
        } else if (kind == Settings.HEART) {
            var b = info.currentHeartRate;
            return b == null ? "--" : b.toString();
        } else if (kind == Settings.HEIGHT) {
            var a = info.altitude;
            return a == null ? "-- m" : Math.round(a).toNumber() + " m";
        }
        var t = info.timerTime;
        var s = t == null ? 0 : t / 1000;
        return s < 3600 ? s / 60 + ":" + (s % 60).format("%02d") : s / 3600 + "h" + (s / 60 % 60).format("%02d");
    }

    // Minutes per kilometre.
    private function pace(speed as Float?) as String {
        if (speed == null || speed < 0.5) {
            return "--:--";
        }
        var s = Math.round(1000 / speed).toNumber();
        return s / 60 + ":" + (s % 60).format("%02d");
    }

    private function heart(dc as Dc, x as Numeric, y as Numeric) as Void {
        dc.setColor(0xF03030, Graphics.COLOR_TRANSPARENT);
        var u = dc.getWidth() < 300 ? 0.7 : 1.0;    // smaller on a small screen
        dc.fillCircle(x - 4 * u, y - 3 * u, 5 * u);
        dc.fillCircle(x + 4 * u, y - 3 * u, 5 * u);
        dc.fillPolygon([[x - 9 * u, y - u], [x + 9 * u, y - u], [x, y + 9 * u]] as Array<Point2D>);
    }

    // The runner on a profile.
    private function runner(dc as Dc, x as Numeric, y as Numeric, bottom as Numeric) as Void {
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(2);
        dc.drawLine(x, y, x, bottom);
        var small = dc.getWidth() < 300;
        dc.fillCircle(x, y, small ? 6 : 9);
        dc.setColor(0xE01020, Graphics.COLOR_TRANSPARENT);
        dc.fillCircle(x, y, small ? 4 : 6);
    }
}
