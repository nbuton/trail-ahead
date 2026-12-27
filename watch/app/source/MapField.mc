import Toybox.Activity;
import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Math;
import Toybox.Position;
import Toybox.System;
import Toybox.Time;
import Toybox.WatchUi;

class MapField extends WatchUi.DataField {
    private const WORLD = 33554432.0d;
    private const CARD = 0.42;          // height of the drawing of a fork, as a part of the screen height
    private const LARGE = 0;            // the zoom near a fork

    private var _store as MapStore;
    private var _map as MapRenderer;
    private var _nav as Navigator?;
    private var _guide as Guide?;
    private var _route as Number = -2;  // the setting that _nav was made for
    private var _x as Number;
    private var _y as Number;
    private var _mpu as Float = 0.78;
    private var _track as Track = new Track();
    private var _fix as Boolean = false;
    private var _dark as Boolean = false;
    private var _zoomedUntil as Number?;    // the new zoom is shown until then
    private var _sunAt as Number = 0;
    private var _w as Number = 390;
    private var _h as Number = 390;
    private var _u as Float;            // the size of the drawings: 1 on a screen 390 pixels wide
    private var _screen as Number;      // height of the whole screen
    private var _touch as Boolean;
    private var _plain as Boolean = false;  // the watch has no fonts of any size, only its own few
    private var _fonts as Array<FontType> = [] as Array<FontType>;

    function initialize() {
        DataField.initialize();
        var screen = System.getDeviceSettings();
        _u = screen.screenWidth / 390.0;
        _screen = screen.screenHeight;
        _touch = screen.isTouchScreen;
        if (!screen.requiresBurnInProtection) {
            MapStyle.PALETTES[0] = MapStyle.FEW_COLORS;     // not an AMOLED screen, so one with 64 colours
        }
        _store = new MapStore();
        _map = new MapRenderer(_store);
        Maps.load(_store);
        var c = _store.center;
        if (c == null) {                // no map built in: the first one from the phone, or else the middle of France
            c = Maps.sources.size() > 0 ? Maps.sources[0].middle() : [17000912, 11856437] as Array<Number>;
        }
        _x = c[0];
        _y = c[1];
    }

    function compute(info as Activity.Info) as Void {
        loadRoute();
        Maps.moveTo(_x, _y, _nav == null ? null : (_nav as Navigator).route);
        if (!_map.busy()) {
            Maps.show();
        }
        Phone.tick(info.timerState == Activity.TIMER_STATE_ON);
        var nav = _nav;
        if (!Settings.showMap) {
            _map.clear();
        } else if (nav == null) {
            _map.carryOn(null);
        } else if (!nav.searching()) {
            _map.carryOn(nav.route);
        }
        var at = info.currentLocation;
        if (at == null) {
            return;
        }
        var p = at.toRadians();
        var s = Math.sin(p[0]);
        _x = ((p[1] / (2 * Math.PI) + 0.5d) * WORLD).toNumber();
        _y = ((0.5d - Math.ln((1 + s) / (1 - s)) / (4 * Math.PI)) * WORLD).toNumber();
        _mpu = (40075017.0 / WORLD * Math.cos(p[0])).toFloat();
        _fix = true;
        // the direction is unreliable when standing still, so keep the last one
        var heading = info.currentHeading;
        var speed = info.currentSpeed;
        var moving = null as Float?;
        if (heading != null && speed != null && speed > 0.5) {
            moving = heading;
            _track.update(_x, _y, _mpu, Settings.LENGTHS[Settings.length]);
        }
        if (Time.now().value() - _sunAt > 300) {
            _sunAt = Time.now().value();
            _dark = isDark(p[0].toFloat(), p[1].toFloat());
        }
        if (nav != null) {
            var on = info.timerState == Activity.TIMER_STATE_ON;
            nav.update(_x, _y, _mpu, moving, on);
            (_guide as Guide).update(_x, _y, _mpu, moving != null,
                info.currentLocationAccuracy != null && info.currentLocationAccuracy as Number >= Position.QUALITY_GOOD, on);
        }
    }

    private function loadRoute() as Void {
        if (_route == Settings.changes) {
            return;
        }
        _route = Settings.changes;
        _nav = null;                    // free the memory before loading
        _guide = null;
        var r = Settings.loadRoute();
        if (r != null) {
            _nav = new Navigator(r);
            _guide = new Guide(_nav as Navigator);
            if (!_fix) {
                _x = r.x(0);
                _y = r.y(0);
            }
        }
    }

    // True when the sun is more than 3 degrees below the horizon.
    private function isDark(lat as Float, lon as Float) as Boolean {
        var days = Time.now().value() / 86400.0d - 10957.5d; // since 1 January 2000, noon
        var g = Math.toRadians(357.529d + 0.98560028d * days);
        var l = Math.toRadians(280.459d + 0.98564736d * days + 1.915d * Math.sin(g));
        var decl = Math.asin(0.39779d * Math.sin(l));
        var ra = Math.atan2(0.91746d * Math.sin(l), Math.cos(l));
        var hour = Math.toRadians(280.46062d + 360.98564737d * days) + lon - ra;
        return Math.sin(lat) * Math.sin(decl) + Math.cos(lat) * Math.cos(decl) * Math.cos(hour) < -0.052;
    }

    // Watches may tell a data field only that it was tapped, not where: every tap then seems to be in the middle. So a
    // tap steps through the zooms, from near to far, and round again. Once a tap near the edge has
    // been seen, the watch does know the place: then the left third zooms out, the right third zooms in, and the
    // middle does nothing. Only the settings switch the map off; any tap switches it on again.
    function tapped(x as Number) as Boolean {
        var middle = x >= _w * 0.36 && x <= _w * 0.64;
        if (!middle && x > 0 && x < _w && !Settings.places) {
            Settings.places = true;
            Settings.save("places", 1);
        }
        var last = MapStyle.ZOOMS.size() - 1;
        if (!Settings.showMap) {
            Settings.showMap = true;
            Settings.save("showMap", 1);
        } else if (!Settings.places) {
            zoomTo(Settings.zoom == last ? 0 : Settings.zoom + 1);
        } else if (!middle) {
            zoomTo(Settings.zoom + (x < _w / 2 ? 1 : -1));
        }
        return true;
    }

    private function zoomTo(z as Number) as Void {
        if (z >= 0 && z < MapStyle.ZOOMS.size()) {
            Settings.zoom = z;
            Settings.save("zoom", z);
            _zoomedUntil = System.getTimer() + 3000;
            Phone.pause();
        }
    }

    function onUpdate(dc as Dc) as Void {
        _w = dc.getWidth();
        _h = dc.getHeight();
        if (_fonts.size() == 0) {
            loadFonts();
        }
        if (dc has :setAntiAlias) {
            dc.setAntiAlias(true);
        }
        var on = Settings.showMap;
        var night = !on || Settings.theme == Settings.THEME_NIGHT || (Settings.theme == Settings.THEME_AUTO && _dark);
        var theme = night ? 1 : 0;
        var nav = _nav;
        var big = _h > _screen * 0.77;             // small layouts only get the map
        var guided = nav != null && nav.found && _fix && big;
        var card = guided && showsFork(nav as Navigator, _guide as Guide);
        var zoom = zoomNow();
        var sx = _w / 2;
        var turning = Settings.headingUp && _fix;
        var sy = (_h * (card ? 0.72 : (turning ? 0.58 : 0.5))).toNumber(); // more room ahead of the runner
        var angle = turning ? _track.turn : 0.0;
        var land = MapStyle.PALETTES[theme][0];
        dc.setColor(land, land);
        dc.clear();
        if (!on) {
            drawWithoutMap(dc, sx, sy, angle, guided);
            if (guided) {
                drawGuide(dc, nav as Navigator, _guide as Guide, angle, card);
            }
            return;
        }
        _map.resize(_w, _h);
        _map.draw(dc, _x, _y, sx, sy, angle, zoom, theme, nav == null ? null : nav.route);
        drawLabels(dc, sx, sy, angle, theme, zoom);
        drawPosition(dc, sx, sy, _track.facing - angle);
        drawScale(dc, theme, zoom);
        if (big) {
            if (Settings.places) {
                drawButton(dc, dp(27), _h / 2, false);
                drawButton(dc, _w - dp(27), _h / 2, true);
            }
            if (turning) {
                drawNorth(dc, angle);
            }
        }
        if (_w < 300 * _u) {
            return;             // no room for messages
        }
        if (guided) {
            drawLeft(dc, nav as Navigator, theme);
        }
        var news = Phone.news();
        if (before(_zoomedUntil)) {
            banner(dc, "Zoom " + Settings.zoomName(), null, 0x333333);
        } else if (news != null) {
            banner(dc, news, null, 0x0A7A3B);
        } else if (!_fix) {
            banner(dc, WatchUi.loadResource(Rez.Strings.WaitingGps) as String, null, 0x333333);
        } else if (guided) {
            drawGuide(dc, nav as Navigator, _guide as Guide, angle, card);
        } else if (nav != null) {
            banner(dc, WatchUi.loadResource(Rez.Strings.Searching) as String, null, 0x333333);
        } else if (_map.empty && !_map.busy()) {
            banner(dc, WatchUi.loadResource(Rez.Strings.NoMap) as String, null, 0x333333);
        }
    }

    // The zoom chosen by the runner, or a larger map where several ways lie close together.
    private function zoomNow() as Number {
        return Settings.autoZoom && Settings.zoom > LARGE && _guide != null && (_guide as Guide).close() ? LARGE : Settings.zoom;
    }

    private function showsFork(nav as Navigator, guide as Guide) as Boolean {
        return !nav.offRoute && !guide.wrong && !guide.leaving && guide.near();
    }

    // The screen while the map is switched off: black, with only the route and the directions.
    private function drawWithoutMap(dc as Dc, sx as Number, sy as Number, angle as Float, guided as Boolean) as Void {
        var nav = _nav;
        if (guided) {
            drawRouteLine(dc, nav as Navigator, sx, sy, angle);
            drawPosition(dc, sx, sy, _track.facing - angle);
            drawLeft(dc, nav as Navigator, 1);
            return;
        }
        var center = Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER;
        dc.setColor(0xAAAAAA, Graphics.COLOR_TRANSPARENT);
        dc.drawText(_w / 2, _h / 2 - (_h > dp(150) ? dp(18) : 0), Graphics.FONT_TINY, WatchUi.loadResource(Rez.Strings.MapOff) as String, center);
        if (_h > dp(150) && _touch) {
            dc.setColor(0x777777, Graphics.COLOR_TRANSPARENT);
            dc.drawText(_w / 2, _h / 2 + dp(20), Graphics.FONT_XTINY, WatchUi.loadResource(Rez.Strings.TapOn) as String, center);
        }
    }

    // The next part of the route, at the zoom of the map.
    private function drawRouteLine(dc as Dc, nav as Navigator, sx as Number, sy as Number, angle as Float) as Void {
        var r = nav.route;
        var upp = MapStyle.ZOOMS[zoomNow()][1].toFloat();
        var cos = Math.cos(angle) / upp;
        var sin = Math.sin(angle) / upp;
        dc.setColor(MapStyle.PALETTES[1][MapStyle.ROUTE], Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(dp(6));
        var i = nav.index > 10 ? nav.index - 10 : 0;
        var end = i + 150 < r.count ? i + 150 : r.count;
        var px = 0.0;
        var py = 0.0;
        for (var k = i; k < end; k++) {
            var dx = r.x(k) - _x;
            var dy = r.y(k) - _y;
            var x = sx + dx * cos + dy * sin;
            var y = sy - dx * sin + dy * cos;
            if (k > i) {
                dc.drawLine(px, py, x, y);
                dc.fillCircle(x, y, 3);
            }
            px = x;
            py = y;
        }
    }

    // A length in pixels that suits this watch.
    private function dp(n as Numeric) as Number {
        return (n * _u + 0.5).toNumber();
    }

    private function loadFonts() as Void {
        // place, place, hamlet, peak, water, wood, road, height
        var sizes = [26, 23, 21, 21, 21, 21, 19, 18];
        for (var i = 0; i < sizes.size(); i++) {
            var f = Graphics has :getVectorFont ? Graphics.getVectorFont({:face => ["RobotoCondensedBold", "RobotoCondensedRegular"], :size => dp(sizes[i])}) : null;
            _plain = f == null;
            _fonts.add(f != null ? f : Graphics.FONT_XTINY);
        }
    }

    private function drawLabels(dc as Dc, sx as Number, sy as Number, angle as Float, theme as Number, zoom as Number) as Void {
        var list = _map.labels();
        var upp = MapStyle.ZOOMS[zoom][1];
        var cos = Math.cos(angle);
        var sin = Math.sin(angle);
        var colors = MapStyle.TEXTS[theme];
        var used = [[sx - dp(14), sy - dp(18), sx + dp(14), sy + dp(14)], [0, _h / 2 - dp(20), dp(47), _h / 2 + dp(20)], [_w - dp(47), _h / 2 - dp(20), _w, _h / 2 + dp(20)]] as Array<Array<Numeric> >;
        for (var i = 0; i < list.size() && used.size() < 14; i++) {
            var l = list[i];
            var dx = ((l[1] as Number) - _x).toFloat() / upp;
            var dy = ((l[2] as Number) - _y).toFloat() / upp;
            var x = sx + dx * cos + dy * sin;
            var y = sy - dx * sin + dy * cos;
            var cx = x - _w / 2;
            var cy = y - _h / 2;
            if (cx * cx + cy * cy > _w * _w / 4) {
                continue;
            }
            var kind = (l[0] as Number) - 100;
            var font = _fonts[kind];
            var text = l[3] as String;
            var size = dc.getTextDimensions(text, font);
            var x1 = x - size[0] / 2;
            var x2 = x + size[0] / 2;
            var y1 = y - size[1] / 2 + 2;
            var y2 = y + size[1] / 2 - 2;
            var free = true;
            for (var j = 0; j < used.size() && free; j++) {
                var u = used[j];
                free = x2 < u[0] || x1 > u[2] || y2 < u[1] || y1 > u[3];
            }
            if (!free) {
                continue;
            }
            used.add([x1, y1, x2, y2] as Array<Numeric>);
            var center = Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER;
            dc.setColor(colors[5], Graphics.COLOR_TRANSPARENT);
            dc.drawText(x - 2, y, font, text, center);
            dc.drawText(x + 2, y, font, text, center);
            dc.drawText(x, y - 2, font, text, center);
            dc.drawText(x, y + 2, font, text, center);
            dc.setColor(colors[kind < 4 ? 0 : kind - 3], Graphics.COLOR_TRANSPARENT);
            dc.drawText(x, y, font, text, center);
        }
    }

    // An arrow with its tip at the front; a is the direction on the screen.
    private function arrow(dc as Dc, x as Numeric, y as Numeric, a as Float, size as Numeric) as Void {
        var turns = [0.0, 2.5, Math.PI, -2.5];
        var sizes = [1.0, 0.9, 0.35, 0.9];
        var pts = [] as Array<Point2D>;
        for (var i = 0; i < 4; i++) {
            pts.add([x + size * sizes[i] * Math.sin(a + turns[i]), y - size * sizes[i] * Math.cos(a + turns[i])]);
        }
        dc.fillPolygon(pts);
    }

    private function drawPosition(dc as Dc, x as Number, y as Number, a as Float) as Void {
        if (!_fix) {
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.fillCircle(x, y, dp(9));
            dc.setColor(0x777777, Graphics.COLOR_TRANSPARENT);
            dc.fillCircle(x, y, dp(6));
            return;
        }
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        arrow(dc, x, y, a, dp(23));
        dc.setColor(0xE01020, Graphics.COLOR_TRANSPARENT);
        arrow(dc, x, y, a, dp(17));
    }

    // A small N on the edge of the screen that points north.
    private function drawNorth(dc as Dc, angle as Float) as Void {
        var x = _w / 2 - (_w / 2 - dp(16)) * Math.sin(angle);
        var y = _h / 2 - (_h / 2 - dp(16)) * Math.cos(angle);
        dc.setColor(0xC01818, Graphics.COLOR_TRANSPARENT);
        dc.fillCircle(x, y, dp(13));
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(x, y, _fonts[2], "N", Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
    }

    private function drawButton(dc as Dc, x as Number, y as Number, plus as Boolean) as Void {
        var z = Settings.zoom;
        var on = plus ? z > 0 : z < MapStyle.ZOOMS.size() - 1;
        dc.setColor(0x333333, Graphics.COLOR_TRANSPARENT);
        dc.fillCircle(x, y, dp(20));
        dc.setColor(on ? Graphics.COLOR_WHITE : 0x777777, Graphics.COLOR_TRANSPARENT);
        dc.fillRectangle(x - dp(9), y - dp(2), dp(19), dp(4));
        if (plus) {
            dc.fillRectangle(x - dp(2), y - dp(9), dp(4), dp(19));
        }
    }

    private function drawScale(dc as Dc, theme as Number, zoom as Number) as Void {
        var upp = MapStyle.ZOOMS[zoom][1];
        var meters = [50, 100, 200, 500, 1000, 2000][zoom];
        var wide = (meters / (_mpu * upp)).toNumber();
        var y = (_h * 0.93).toNumber();
        var colors = MapStyle.TEXTS[theme];
        dc.setColor(colors[5], Graphics.COLOR_TRANSPARENT);
        dc.fillRectangle(_w / 2 - wide / 2 - 2, y - 2, wide + 4, 7);
        dc.setColor(colors[0], Graphics.COLOR_TRANSPARENT);
        dc.fillRectangle(_w / 2 - wide / 2, y, wide, 3);
        dc.drawText(_w / 2, y - (_plain ? dc.getFontHeight(_fonts[6]) / 2 : dp(13)), _fonts[6], distance(meters), Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
    }

    private function distance(m as Number) as String {
        if (m < 1000) {
            return (m > 30 ? (m + 5) / 10 * 10 : m) + " m";
        }
        return (m / 1000.0).format(m % 1000 == 0 || m >= 20000 ? "%d" : "%.1f") + " km";
    }

    private function banner(dc as Dc, text as String, angle as Float?, color as Number) as Void {
        var font = Graphics.FONT_TINY;
        var size = dc.getTextDimensions(text, font);
        var icon = angle == null ? 0 : dp(40);
        var w = size[0] + icon + dp(32);
        var h = size[1] + 8;
        var x = _w / 2 - w / 2;
        // low enough for the corners to stay on the round screen
        var room = (_w / 2 - 6) * (_w / 2 - 6) - w * w / 4;
        var y = _h / 2 - (room > 0 ? Math.sqrt(room).toNumber() : 0);
        if (y < _h * 0.06) { y = (_h * 0.06).toNumber(); }
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.fillRoundedRectangle(x - 2, y - 2, w + 4, h + 4, h / 2 + 2);
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        dc.fillRoundedRectangle(x, y, w, h, h / 2);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        if (angle != null) {
            arrow(dc, x + dp(32), y + h / 2, angle, dp(17));
        }
        dc.drawText(x + dp(16) + icon, y + h / 2, font, text, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
    }

    // What to do next: the way back, a drawing of the fork just ahead, or how far the next turn is.
    private function drawGuide(dc as Dc, nav as Navigator, guide as Guide, angle as Float, card as Boolean) as Void {
        if (nav.arrived()) {
            banner(dc, WatchUi.loadResource(Rez.Strings.Arrived) as String, null, 0x207A30);
            return;
        }
        if (nav.offRoute || guide.wrong || guide.leaving) {
            var a = (Math.atan2((nav.backX - _x).toFloat(), (_y - nav.backY).toFloat()) - angle).toFloat();
            var text = guide.wrong && !nav.offRoute ? WatchUi.loadResource(Rez.Strings.WrongPath) as String
                : Lang.format(WatchUi.loadResource(nav.offRoute ? Rez.Strings.OffRoute : Rez.Strings.Leaving) as String, [distance(nav.away)]);
            banner(dc, text, a, nav.offRoute || guide.wrong ? 0xC01818 : 0xB45A00);
            return;
        }
        if (card) {
            drawFork(dc, guide);
        } else if (guide.fork >= 0) {
            turnBanner(dc, guide.ahead(), guide.lean);
        } else if (nav.toTurn() >= -5) {
            var d = nav.toTurn();
            turnBanner(dc, d < 0 ? 0 : d, nav.route.turns[nav.turn + 1]);
        } else {
            turnBanner(dc, nav.left(), 0);
        }
    }

    // The fork just ahead: every path that leaves it, the right one as a thick arrow. The runner comes from below.
    private function drawFork(dc as Dc, guide as Guide) as Void {
        var h = (_h * CARD).toNumber();
        dc.setColor(0x101418, Graphics.COLOR_TRANSPARENT);
        dc.fillRectangle(0, 0, _w, h);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.fillRectangle(0, h, _w, 3);
        var x = (_w * 0.34).toNumber();
        var y = (h * 0.62).toNumber();
        var size = h * 0.4;
        dc.setColor(0x8C949C, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(dp(8));
        for (var i = 1; i <= guide.wrongWays(); i++) {
            var w = Math.toRadians(guide.angle(i));
            var wx = x + size * Math.sin(w);
            var wy = y - size * Math.cos(w);
            dc.drawLine(x, y, wx, wy);
            dc.fillCircle(wx, wy, dp(4));
        }
        dc.setColor(0xFF40FF, Graphics.COLOR_TRANSPARENT);
        dc.setPenWidth(dp(15));
        dc.drawLine(x, h - dp(8), x, y);
        dc.fillCircle(x, y, dp(7));
        var a = Math.toRadians(guide.angle(0));
        var sin = Math.sin(a);
        var cos = Math.cos(a);
        var tx = x + (size - dp(14)) * sin;
        var ty = y - (size - dp(14)) * cos;
        var long = dp(24);
        var side = dp(18);
        var back = dp(3);
        dc.drawLine(x, y, tx, ty);
        dc.fillPolygon([[tx + long * sin, ty - long * cos], [tx + side * cos - back * sin, ty + side * sin + back * cos],
            [tx - side * cos - back * sin, ty - side * sin + back * cos]] as Array<Point2D>);
        var left = Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER;
        var d = guide.ahead();
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        var n = guide.options();
        dc.drawText(_w * 0.53, h * (n > 1 ? 0.38 : 0.44), Graphics.FONT_MEDIUM, d < 8 ? WatchUi.loadResource(Rez.Strings.Now) as String : distance(d), left);
        dc.drawText(_w * 0.53, h * (n > 1 ? 0.65 : 0.76), _fonts[0], leanText(guide.lean), left);
        if (n > 1) {
            // only a help: there may be paths that the map does not know, so the direction comes first
            dc.setColor(0xB0B8C0, Graphics.COLOR_TRANSPARENT);
            var which = Lang.format(WatchUi.loadResource(Rez.Strings.NumberOne) as String, [guide.choice(), n]);
            if (dc.getTextWidthInPixels(which, _fonts[4]) > _w * 0.44) {
                which = guide.choice() + " / " + n;     // the font of this watch is too wide
            }
            dc.drawText(_w * 0.53, h * 0.85, _fonts[4], which, left);
        }
    }

    // A direction that is right whatever other paths there are.
    private function leanText(a as Number) as String {
        var much = a < 0 ? -a : a;
        if (much < 15) {
            return WatchUi.loadResource(Rez.Strings.Straight) as String;
        }
        if (much < 50) {
            return WatchUi.loadResource(a < 0 ? Rez.Strings.SlightLeft : Rez.Strings.SlightRight) as String;
        }
        if (much < 125) {
            return WatchUi.loadResource(a < 0 ? Rez.Strings.TurnLeft : Rez.Strings.TurnRight) as String;
        }
        return WatchUi.loadResource(a < 0 ? Rez.Strings.SharpLeft : Rez.Strings.SharpRight) as String;
    }

    // What is left of the route, above the scale.
    private function drawLeft(dc as Dc, nav as Navigator, theme as Number) as Void {
        var text = distance(nav.left());
        var y = (_h * 0.835).toNumber();
        if (_plain) {                   // the text of the scale is taller
            y = (_h * 0.93).toNumber() - dc.getFontHeight(_fonts[6]) - dp(15);
        }
        var center = Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER;
        var w = dc.getTextWidthInPixels(text, _fonts[0]) + dp(24);
        dc.setColor(MapStyle.PALETTES[theme][MapStyle.ROUTE], Graphics.COLOR_TRANSPARENT);
        dc.fillRoundedRectangle(_w / 2 - w / 2, y - dp(15), w, dp(30), dp(15));
        dc.setColor(theme == 0 ? Graphics.COLOR_WHITE : Graphics.COLOR_BLACK, Graphics.COLOR_TRANSPARENT);
        dc.drawText(_w / 2, y, _fonts[0], text, center);
    }

    private function turnBanner(dc as Dc, d as Number, degrees as Number) as Void {
        var text = distance(d);
        var font = Graphics.FONT_TINY;
        var size = dc.getTextDimensions(text, font);
        var w = size[0] + dp(84);
        var h = dp(50);
        var x = _w / 2 - w / 2;
        var y = (_h * 0.05).toNumber();
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.fillRoundedRectangle(x - 2, y - 2, w + 4, h + 4, h / 2 + 2);
        dc.setColor(0x1058B0, Graphics.COLOR_TRANSPARENT);
        dc.fillRoundedRectangle(x, y, w, h, h / 2);
        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        // a stem from below, then the new direction
        var a = Math.toRadians(degrees);
        var cx = x + dp(36);
        var cy = y + h / 2 + 2;
        var tx = cx + dp(14) * Math.sin(a);
        var ty = cy - dp(14) * Math.cos(a);
        var tip = dp(9);
        dc.setPenWidth(dp(6));
        dc.drawLine(cx, y + h - dp(6), cx, cy);
        dc.drawLine(cx, cy, tx, ty);
        dc.fillCircle(cx, cy, dp(3));
        dc.fillPolygon([[tx + tip * Math.sin(a), ty - tip * Math.cos(a)],
            [tx + tip * Math.cos(a), ty + tip * Math.sin(a)], [tx - tip * Math.cos(a), ty - tip * Math.sin(a)]] as Array<Point2D>);
        dc.drawText(x + dp(66), y + h / 2, font, text, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
    }
}
