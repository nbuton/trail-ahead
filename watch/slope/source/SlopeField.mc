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
    private var _whole as Array<Float> = [] as Array<Float>;     // heights along the whole route, for its view
    private var _low as Float = 0.0;
    private var _part as Array<Float> = new [CLIMB_COLUMNS + 1] as Array<Float>;     // the same along one climb
    private var _partLow as Float = 0.0;
    private var _partHigh as Float = 0.0;
    private var _info as Activity.Info?;
    private var _speed as Float = 0.0;      // metres per second, smoothed over a few seconds
    private var _high as Float = 0.0;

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
        _whole = new [COLUMNS + 1] as Array<Float>;
        _low = 100000.0;
        _high = -100000.0;
        var i = 0;
        for (var k = 0; k <= COLUMNS; k++) {
            var d = (r.length.toFloat() * k / COLUMNS).toNumber();
            while (i < r.count - 2 && r.at(i + 1) < d) { i++; }
            var h = height(r, i, d);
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
        var nav = _nav;
        var large = h * 390 > 250 * System.getDeviceSettings().screenHeight;    // 250 pixels on a screen of 390
        if (_link.progress >= 0 || nav == null || !_fix || !nav.found || nav.arrived()) {
            drawMessage(dc, nav, large);
            return;
        }
        var r = nav.route;
        var i = nav.index;
        var here = height(r, i, nav.along);
        var end = nav.along + 100 < r.length ? nav.along + 100 : r.length;
        var grade = end - nav.along < 20 ? 0 : Math.round(100 * (height(r, i, end) - here) / (end - nav.along)).toNumber();
        if (!large) {
            dc.setColor(color(grade), Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h / 2, h > 110 ? Graphics.FONT_NUMBER_MEDIUM : Graphics.FONT_MEDIUM, grade + "%", Paint.CENTER);
            return;
        }
        drawTop(dc, nav);
        if (climbView() && _climb < r.climbs.size()) {
            drawClimb(dc, nav, here, grade);
        } else {
            drawWhole(dc, nav, here, r.climbed(i) + ((r.climbed(i + 1) - r.climbed(i)) * nav.part).toNumber());
        }
    }

    // Along the upper edge: off the route, or which climb of how many.
    private function drawTop(dc as Dc, nav as Navigator) as Void {
        var n = nav.route.climbs.size();
        if (nav.offRoute) {
            var away = [distance(nav.away)];
            Paint.edge(dc, [text(Rez.Strings.Off, away), text(Rez.Strings.OffShort, away)] as Array<String>, true, 0xFF4040);
        } else {
            Paint.edge(dc, [_climb < n ? text(Rez.Strings.Which, [_climb / 5 + 1, n / 5])
                : WatchUi.loadResource(n == 0 ? Rez.Strings.Flat : Rez.Strings.NoClimb) as String] as Array<String>, true, Paint.LABEL);
        }
    }

    private function drawMessage(dc as Dc, nav as Navigator?, large as Boolean) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var say = _link.progress >= 0 ? text(Rez.Strings.Receiving, [_link.progress]) : WatchUi.loadResource(nav == null ? Rez.Strings.NoRoute
            : (!_fix ? Rez.Strings.Waiting : (!nav.found ? Rez.Strings.Searching : Rez.Strings.Arrived))) as String;
        dc.drawText(w / 2, h / 2 - (large ? h / 20 : 0), large ? Graphics.FONT_SMALL : Graphics.FONT_TINY, say, Paint.CENTER);
        if (large && nav == null && _link.progress < 0) {
            dc.setColor(Paint.LABEL, Graphics.COLOR_TRANSPARENT);
            dc.drawText(w / 2, h * 0.56, Graphics.FONT_XTINY, WatchUi.loadResource(Rez.Strings.HowTo) as String, Paint.CENTER);
        }
        if (large) {
            drawValues(dc, h * 0.7);
        }
    }

    // The whole route: what is left of it, its profile with the runner on it, and how much of the climb is done.
    private function drawWhole(dc as Dc, nav as Navigator, here as Float, climbed as Number) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var r = nav.route;
        var c = r.climbs;
        var all = r.climbed(r.count - 1);
        if (climbed > all) { climbed = all; }
        var part = r.length > 0 ? nav.along.toFloat() / r.length : 0.0;
        if (c.size() == 0 || climbed == all) {
            figure(dc, w * 0.5, h * 0.2, Rez.Strings.Arrived, distance(nav.left()), w * 0.5);     // nothing left to climb
        } else {
            figure(dc, w * 0.29, h * 0.2, Rez.Strings.ToClimb, "+" + (all - climbed) + " m", w * 0.36);
            figure(dc, w * 0.71, h * 0.2, Rez.Strings.Arrived, distance(nav.left()), w * 0.36);
        }
        if (c.size() == 0) {
            Paint.gauge(dc, part, distance(nav.along) + " / " + distance(r.length));
        } else {
            Paint.gauge(dc, all > 0 ? climbed.toFloat() / all : 1.0, text(Rez.Strings.Climbed, [climbed, all]));
        }
        var next = _climb < c.size();
        var values = drawValues(dc, h * (next ? ROW : ROW + 0.035));
        profile(dc, _whole, _low, _high, r.length, part, here, next, values);
        if (next) {
            Paint.line(dc, h * LINE, [c[_climb] <= nav.along ? text(Rez.Strings.TopIn, [distance(c[_climb + 1] - nav.along)])
                : text(Rez.Strings.ClimbIn, [distance(c[_climb] - nav.along)])] as Array<String>, color(c[_climb + 3]));
        }
    }

    // The climb under way or the next one, alone. This is in several parts because the watch has little room for the variables of
    // functions that call each other.
    private function drawClimb(dc as Dc, nav as Navigator, here as Float, grade as Number) as Void {
        var c = nav.route.climbs;
        var length = c[_climb + 1] - c[_climb];
        var done = nav.along - c[_climb];
        surveyClimb(nav.route, nav.index, c[_climb], length);
        climbFigures(dc, nav, here, grade);
        var values = drawValues(dc, dc.getHeight() * ROW);
        profile(dc, _part, _partLow, _partHigh, length, done >= 0 && length > 0 ? done.toFloat() / length : -1.0, here, true, values);
        Paint.line(dc, dc.getHeight() * LINE, [text(Rez.Strings.ClimbSize, [c[_climb + 3], distance(length), c[_climb + 4]]),
            text(Rez.Strings.ClimbShort, [c[_climb + 3], distance(length)])] as Array<String>, color(c[_climb + 3]));
    }

    // Heights at even distances along the climb, looked up from point i of the route.
    private function surveyClimb(r as Route, i as Number, start as Number, length as Number) as Void {
        while (i > 0 && r.at(i) > start) { i--; }
        _partLow = 100000.0;
        _partHigh = -100000.0;
        for (var k = 0; k <= CLIMB_COLUMNS; k++) {
            var d = start + length * k / CLIMB_COLUMNS;
            while (i < r.count - 2 && r.at(i + 1) < d) { i++; }
            var h = height(r, i, d);
            _part[k] = h;
            if (h < _partLow) { _partLow = h; }
            if (h > _partHigh) { _partHigh = h; }
        }
    }

    // What is left of the climb. In the middle: before it how far it is, on it the slope of the next 100 m.
    private function climbFigures(dc as Dc, nav as Navigator, here as Float, grade as Number) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var c = nav.route.climbs;
        var gain = c[_climb + 2];
        var up = gain;
        var left = c[_climb + 1] - c[_climb];
        if (nav.along >= c[_climb]) {
            left = c[_climb + 1] - nav.along;
            up = Math.round(_part[CLIMB_COLUMNS] - here).toNumber();
            up = up < 0 ? 0 : (up > gain ? gain : up);
            percent(dc, h * 0.24, grade);
        } else {
            figure(dc, w * 0.5, h * 0.2, Rez.Strings.Before, distance(c[_climb] - nav.along), w * 0.29);
        }
        var x = Paint.round() ? 0.21 : 0.16;     // a square screen has more room at the sides
        figure(dc, w * x, h * 0.235, Rez.Strings.Up, "+" + up + " m", w * 0.27);
        figure(dc, w * (1 - x), h * 0.235, Rez.Strings.Top, distance(left), w * 0.27);
        Paint.gauge(dc, gain > 0 ? (gain - up).toFloat() / gain : 0.0, text(Rez.Strings.Climbed, [gain - up, gain]));
    }

    private function percent(dc as Dc, y as Numeric, grade as Number) as Void {
        var font = Graphics.FONT_NUMBER_MILD;
        var number = dc.getTextWidthInPixels(grade.toString(), font);
        var x = (dc.getWidth() - number - dc.getTextWidthInPixels("%", Graphics.FONT_TINY)) / 2;
        dc.setColor(color(grade), Graphics.COLOR_TRANSPARENT);
        dc.drawText(x, y, font, grade.toString(), Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
        dc.drawText(x + number, y - dc.getFontHeight(font) / 2 + Graphics.getFontAscent(font) - Graphics.getFontAscent(Graphics.FONT_TINY),
            Graphics.FONT_TINY, "%", Graphics.TEXT_JUSTIFY_LEFT);
    }

    private const CLIMB_COLUMNS = 32;
    private const ROW = 0.665;          // where the values are, as a part of the height
    private const LINE = 0.765;         // and the line about the climb

    // A large value under its name.
    private function figure(dc as Dc, x as Numeric, y as Numeric, name as ResourceId, value as String, room as Numeric) as Void {
        var h = dc.getHeight();
        dc.setColor(Paint.LABEL, Graphics.COLOR_TRANSPARENT);
        dc.drawText(x, y, Graphics.FONT_XTINY, WatchUi.loadResource(name) as String, Paint.CENTER);
        var cut = value.find(" ") as Number;
        var texts = [value.substring(0, cut) as String, value.substring(cut + 1, value.length()) as String] as Array<String>;
        var fonts = [Graphics.FONT_MEDIUM, Graphics.FONT_SMALL, Graphics.FONT_TINY, Graphics.FONT_XTINY] as Array<FontDefinition>;
        var f = room < dc.getWidth() * 0.28 ? 2 : 0;       // the small ones all in the same size
        while (f < fonts.size() - 1 && Paint.width(dc, fonts[f], texts[0], texts[1]) > room) { f++; }
        Paint.value(dc, x - Paint.width(dc, fonts[f], texts[0], texts[1]) / 2, y + h * (f < 2 ? 0.085 : 0.075), fonts[f], texts[0], texts[1], Graphics.COLOR_WHITE);
    }

    // Draws heights at even distances over a length in metres, with the runner at a part of it (below zero: not there yet).
    // What is done is grey, the rest coloured by slope. The profile is taller without the line or the values under it.
    private function profile(dc as Dc, hs as Array<Float>, low as Float, high as Float, length as Number, part as Float, here as Float,
            line as Boolean, values as Boolean) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        var one = hs.size() - 1 == CLIMB_COLUMNS;
        var foot = h * 0.03;            // what the lowest point has under it
        var bottom = h * ((values ? 0.585 : 0.69) + (line ? 0.0 : 0.02));
        var least = one ? 20 : 60;      // metres of height that fill it at least
        var scale = (bottom - foot - h * (one ? 0.385 : 0.365)) / (high - low < least ? least : high - low);
        var base = bottom - foot + low * scale;
        slices(dc, hs, w * 0.045, w * 0.91, base, scale, bottom, length, part);
        if (part >= 0) {
            var y = base - here * scale;
            runner(dc, w * (0.045 + 0.91 * (part > 1 ? 1.0 : part)), y > bottom - 5 ? bottom - 5 : y, bottom);
        }
    }

    private function slices(dc as Dc, hs as Array<Float>, x0 as Float, width as Float, base as Float, scale as Float, bottom as Float,
            length as Number, part as Float) as Void {
        var n = hs.size() - 1;
        // The heights are whole metres, so the slope of a short piece says little: it is taken over 100 m or more.
        var side = length > 0 ? 50 * n / length : 0;
        var xa = x0;
        var ya = base - hs[0] * scale;
        dc.setPenWidth(dc.getWidth() < 300 ? 3 : 4);
        for (var k = 0; k < n; k++) {
            var from = k - side < 0 ? 0 : k - side;
            var to = k + 1 + side > n ? n : k + 1 + side;
            var c = (k + 1.0) / n <= part ? 0x888888 : color(100.0 * (hs[to] - hs[from]) * n / (to - from) / (length + 1));
            var xb = x0 + width * (k + 1) / n;
            var yb = base - hs[k + 1] * scale;
            dc.setColor(Paint.dark(c), Graphics.COLOR_TRANSPARENT);
            dc.fillPolygon([[xa, bottom], [xa, ya], [xb, yb], [xb, bottom]] as Array<Point2D>);
            dc.setColor(c, Graphics.COLOR_TRANSPARENT);
            dc.drawLine(xa, ya, xb, yb);
            xa = xb;
            ya = yb;
        }
    }

    // The values chosen in the menu, side by side. False when there are none.
    private function drawValues(dc as Dc, y as Numeric) as Boolean {
        var w = dc.getWidth();
        var shown = [] as Array<Number>;
        for (var i = 0; i < Settings.values.size(); i++) {
            if (Settings.values[i] != Settings.NOTHING) {
                shown.add(Settings.values[i]);
            }
        }
        var n = shown.size();
        if (n == 0 || _info == null) {
            return false;
        }
        var texts = [] as Array<Array<String> >;
        for (var i = 0; i < n; i++) {
            texts.add(value(shown[i], _info as Activity.Info));
        }
        // the largest font that leaves some space between them
        var room = w * 0.9;
        var icon = w * 0.06;            // for the heart
        var fonts = [Graphics.FONT_SMALL, Graphics.FONT_TINY, Graphics.FONT_XTINY] as Array<FontDefinition>;
        var widths = [] as Array<Numeric>;
        var free = 0.0;
        var f = -1;
        do {
            f++;
            widths = [] as Array<Numeric>;
            free = room;
            for (var i = 0; i < n; i++) {
                widths.add(Paint.width(dc, fonts[f], texts[i][0], texts[i][1]) + (shown[i] == Settings.HEART ? icon : 0));
                free -= widths[i];
            }
        } while (f < fonts.size() - 1 && free < (n - 1) * w * 0.05);
        var gap = n > 1 ? free / (n - 1) : 0;
        gap = gap > w * 0.09 ? w * 0.09 : gap;
        var x = w / 2 - (room - free + (n - 1) * gap) / 2;
        for (var i = 0; i < n; i++) {
            if (shown[i] == Settings.HEART) {
                heart(dc, x + w * 0.024, y);
            }
            Paint.value(dc, x + (shown[i] == Settings.HEART ? icon : 0), y, fonts[f], texts[i][0], texts[i][1], Graphics.COLOR_WHITE);
            x += widths[i] + gap;
        }
        return true;
    }

    // A value and its unit.
    private function value(kind as Number, info as Activity.Info) as Array<String> {
        if (kind == Settings.PACE) {
            return [pace(_speed), ""] as Array<String>;
        } else if (kind == Settings.AVERAGE) {
            return ["ø " + pace(info.averageSpeed), ""] as Array<String>;
        } else if (kind == Settings.SPEED) {
            return [(_speed * 3.6).format("%.1f"), "km/h"] as Array<String>;
        } else if (kind == Settings.DISTANCE) {
            var d = info.elapsedDistance;
            d = d == null ? 0.0 : d / 1000;
            return [d.format(d < 100 ? "%.2f" : "%.1f"), "km"] as Array<String>;
        } else if (kind == Settings.HEART) {
            var b = info.currentHeartRate;
            return [b == null ? "--" : b.toString(), ""] as Array<String>;
        } else if (kind == Settings.HEIGHT) {
            var a = info.altitude;
            return [a == null ? "--" : Math.round(a).toNumber().toString(), "m"] as Array<String>;
        }
        var t = info.timerTime;
        var s = t == null ? 0 : t / 1000;
        return [s < 3600 ? s / 60 + ":" + (s % 60).format("%02d") : s / 3600 + "h" + (s / 60 % 60).format("%02d"), ""] as Array<String>;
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
