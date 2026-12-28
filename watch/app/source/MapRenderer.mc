import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Math;
import Toybox.StringUtil;
import Toybox.System;

// Draws the map north-up into an off-screen bitmap, a little at a time so that no single call
// runs long enough for the watch to stop the data field. The finished bitmap is then shown,
// turned to the running direction if wanted, until the runner nears its edge.
// The second bitmap also holds the map for the zoom that is about to be needed near a fork, so that the
// zoom changes at once. A third one would not be safe: the watch has 2 MB for the pictures of all apps.
class MapRenderer {
    // The watch calls compute() and onUpdate() once a second each; both draw one step.
    const STEP_MS = 350;        // time spent drawing per call
    const MAX_KEPT = 2200;      // points of roads, and one more number for each, kept until their edges are drawn
    const MAX_LABELS = 30;

    // The sizes depend on the watch. They were chosen on a screen 390 pixels wide.
    private var MARGIN as Number;       // extra pixels around the screen
    private var DRIFT as Number;        // pixels the runner may move from the middle before a redraw
    private var REACH as Number;        // pixels from the middle that can come into view before the next redraw
    private var STEP_POINTS as Number;  // the most points drawn per call
    private var _screen as Number;      // the width of the screen, or 0 when it is not round

    private var _store as MapStore;
    private var _w as Number = 0;
    private var _h as Number = 0;
    private var _bitmaps as Array<BufferedBitmapReference?> = [null, null] as Array<BufferedBitmapReference?>;
    // what each finished bitmap shows, in map units: [zoom, left, top, theme, route serial, map revision, 1 if nothing is on it]
    private var _maps as Array<Array<Number>?> = [null, null] as Array<Array<Number>?>;
    private var _texts as Array<Array<Array> > = [[], []] as Array<Array<Array> >;  // its labels
    private var _front as Number = 0;       // the bitmap that is shown; the other one is drawn on
    private var _drawing as Array<Number>?; // what that will show
    private var _zoom as Number = 0;        // the zoom wanted now
    private var _newLabels as Array<Array> = [] as Array<Array>;    // [kind, x, y, text], most important first
    // the cells still to draw: per map [map, level, sorted keys, places of the cells by key]
    private var _jobs as Array<Array> = [] as Array<Array>;
    private var _job as Number = 0;
    private var _next as Number = 0;
    private var _pass as Number = -1;       // 0 areas, thin lines and road edges, 1 roads, 2 labels
    private var _unpacker as Unpacker = new Unpacker(MAX_KEPT + 260);
    private var _end as Number = 0;         // where the cell ends in its block
    // Roads of the cell are kept in the array of the unpacker: kind << 8 | number of points, then the points.
    private var _kept as Number = 0;        // how much of it they take
    private var _unread as Boolean = false; // whether the cell goes on after these roads
    private var _at as Number = 0;          // next road to draw
    private var _routeAt as Number = 0;
    private var _routePass as Number = 0;   // 0 the edge of the route, 1 the route, 2 the arrows on it
    private var _runs as Array<Number> = [] as Array<Number>;   // parts of the route on the map: first and last point, ...
    private var _run as Number = 0;
    private var _budget as Number = 0;
    private var _until as Number = 0;
    private var _started as Number = 0;
    var empty as Boolean = false;           // the map being drawn, or drawn last, has nothing on it
    var lastMs as Number = 0;
    var maxStepMs as Number = 0;

    function initialize(store as MapStore) {
        _store = store;
        var s = System.getDeviceSettings();
        MARGIN = 72 * s.screenWidth / 390;
        DRIFT = 45 * s.screenWidth / 390;
        REACH = (s.screenHeight * 0.58).toNumber() + 39 * s.screenWidth / 390;
        STEP_POINTS = work(3600, 1500);
        _screen = s.screenShape == System.SCREEN_SHAPE_ROUND ? s.screenWidth : 0;
    }

    function resize(w as Number, h as Number) as Void {
        if (w != _w || h != _h) {
            _w = w;
            _h = h;
            forget();
        }
    }

    // Forgets the map, which frees most of the memory.
    function clear() as Void {
        if (_maps[_front] != null || _drawing != null) {
            forget();
            _jobs = [] as Array<Array>;
            _kept = 0;
        }
    }

    private function forget() as Void {
        _drawing = null;
        for (var i = 0; i < _bitmaps.size(); i++) {
            _bitmaps[i] = null;
            _maps[i] = null;
            _texts[i] = [] as Array<Array>;
        }
    }

    // True when a finished map covers the place.
    function holds(zoom as Number, x as Number, y as Number, theme as Number, route as Route?) as Boolean {
        var serial = route == null ? 0 : route.serial;
        return covers(_maps[0], x, y, zoom, theme, serial) || covers(_maps[1], x, y, zoom, theme, serial);
    }

    function busy() as Boolean {
        return _drawing != null;
    }

    // Draws one more step of a redraw under way.
    function carryOn(route as Route?) as Void {
        var v = _drawing;
        if (v != null && v[4] == (route == null ? 0 : route.serial)) {
            step(route);
        }
    }

    // Starts a redraw if one is needed. It is centred on ax, ay, a little ahead of the runner, so that it lasts longer. `then`
    // is the next zoom and the place where it will be needed, or null: that map is prepared before the runner gets there.
    // Not a part of draw(), because the call stack of a data field is too small for start() below that.
    function plan(x as Number, y as Number, zoom as Number, theme as Number, serial as Number, ax as Number, ay as Number, then as Array<Number>?) as Void {
        _zoom = zoom;
        if (!covers(_maps[_front], x, y, zoom, theme, serial) && covers(_maps[1 - _front], x, y, zoom, theme, serial)) {
            _front = 1 - _front;    // prepared before, or left from before the zoom changed
        }
        // a redraw under way is finished before newly arrived parts of the map are drawn
        if (!fresh(_maps[_front], x, y, zoom, theme, serial) && !covers(_drawing, x, y, zoom, theme, serial)) {
            start(ax, ay, zoom, theme, serial);
        } else if (then != null && _drawing == null) {
            var next = prepare(x, y, zoom, theme, serial, then);
            if (next != null) {
                start(next[1], next[2], next[0], theme, serial);
            }
        }
    }

    // Shows the map with x, y at sx, sy on the screen, turned by angle, and carries on with any redraw.
    function draw(dc as Dc, x as Number, y as Number, sx as Number, sy as Number, angle as Float, zoom as Number, route as Route?) as Void {
        if (_drawing != null) {
            step(route);
        }
        var v = _maps[_front];
        var i = _front;
        if (_drawing != null && (_drawing as Array<Number>)[0] == zoom && (v == null || v[6] == 1 || !near(v, x, y))) {
            v = _drawing;           // nothing useful finished yet: show the map while it is being drawn
            i = 1 - _front;
        }
        var ref = _bitmaps[i];
        if (v == null || ref == null) {
            return;
        }
        var from = MapStyle.ZOOMS[v[0]][1];
        var px = (x - v[1]) / from;
        var py = (y - v[2]) / from;
        if (angle == 0.0 && v[0] == zoom) {
            dc.drawBitmap(sx - px, sy - py, ref);
        } else {
            // after a zoom change the old map is shown larger or smaller until the new one is ready
            var size = from.toFloat() / MapStyle.ZOOMS[zoom][1];
            var t = new Graphics.AffineTransform();
            t.translate(sx.toFloat(), sy.toFloat());
            t.rotate(-angle);
            t.scale(size, size);
            t.translate(-px.toFloat(), -py.toFloat());
            dc.drawBitmap2(0, 0, ref, {:transform => t, :filterMode => Graphics.FILTER_MODE_BILINEAR});
        }
    }

    function labels() as Array<Array> {
        return _maps[_front] == null ? _newLabels : _texts[_front];
    }

    // True when a map covers the place and shows all that has arrived from the phone.
    private function fresh(v as Array<Number>?, x as Number, y as Number, zoom as Number, theme as Number, serial as Number) as Boolean {
        return covers(v, x, y, zoom, theme, serial) && (v as Array<Number>)[5] == Maps.revision;
    }

    // The map to draw now for the next zoom: [zoom, x, y], or null when it is there. It takes the place of the only spare bitmap, so the map
    // shown now must last until then: if it does not, it is first drawn again between here and there.
    private function prepare(x as Number, y as Number, zoom as Number, theme as Number, serial as Number, then as Array<Number>) as Array<Number>? {
        var tx = then[1];
        var ty = then[2];
        if (fresh(_maps[1 - _front], tx, ty, then[0], theme, serial)) {
            return null;
        }
        if (covers(_maps[_front], tx, ty, zoom, theme, serial)) {
            return then;
        }
        var most = 2 * (DRIFT - 5) * MapStyle.ZOOMS[zoom][1];
        if ((tx - x).abs() < most && (ty - y).abs() < most) {
            return [zoom, (x + tx) / 2, (y + ty) / 2] as Array<Number>;
        }
        return null;
    }

    // True when x, y is somewhere on this map.
    private function near(v as Array<Number>, x as Number, y as Number) as Boolean {
        var upp = MapStyle.ZOOMS[v[0]][1];
        var dx = (x - v[1]) / upp;
        var dy = (y - v[2]) / upp;
        return dx > 0 && dy > 0 && dx < _w + 2 * MARGIN && dy < _h + 2 * MARGIN;
    }

    private function covers(v as Array<Number>?, x as Number, y as Number, zoom as Number, theme as Number, serial as Number) as Boolean {
        if (v == null || v[0] != zoom || v[3] != theme || v[4] != serial) {
            return false;
        }
        var upp = MapStyle.ZOOMS[zoom][1];
        var dx = (x - v[1]) / upp - _w / 2 - MARGIN;
        var dy = (y - v[2]) / upp - _h / 2 - MARGIN;
        return dx.abs() < DRIFT && dy.abs() < DRIFT;
    }

    private function target() as Dc {
        var ref = _bitmaps[1 - _front];
        if (ref == null) {
            var options = {:width => _w + 2 * MARGIN, :height => _h + 2 * MARGIN};
            if (System.getDeviceSettings().requiresBurnInProtection) {
                // AMOLED watches with a graphics chip would take 32 bits. Then two bitmaps don't fit in the 2 MB of a Venu 2 or a
                // Forerunner 170, and the watch empties one of them without telling.
                options[:colorDepth] = 16;
            }
            ref = Graphics.createBufferedBitmap(options) as BufferedBitmapReference;
            _bitmaps[1 - _front] = ref;
        }
        var dc = (ref.get() as BufferedBitmap).getDc();
        dc.setAntiAlias(true);
        return dc;
    }

    private function start(x as Number, y as Number, zoom as Number, theme as Number, serial as Number) as Void {
        _maps[1 - _front] = null;
        _texts[1 - _front] = [] as Array<Array>;
        var level = MapStyle.ZOOMS[zoom][0];
        var upp = MapStyle.ZOOMS[zoom][1];
        var bw = (_w + 2 * MARGIN) * upp;
        var bh = (_h + 2 * MARGIN) * upp;
        var left = x - bw / 2;
        var top = y - bh / 2;
        _drawing = [zoom, left, top, theme, serial, Maps.revision, 0] as Array<Number>;
        Maps.drawing();
        _jobs = [] as Array<Array>;
        _job = 0;
        var reach = REACH * upp;
        if (_w < _screen || _screen == 0) {
            reach = bw > bh ? bw : bh;      // small layouts are not round
        }
        for (var i = 0; i < _store.sources.size(); i++) {
            var source = _store.sources[i];
            var l = source.levelFor(level, x, y);
            for (var m = level; m < source.levels.size(); m++) {
                Maps.lacks(source, source.blockAt(m, x, y));    // may allow a finer level, or a map at all
            }
            var bits = source.cellBits(l);
            var keys = [] as Array<Number>;
            var cells = {} as Dictionary<Number, Array<Number> >;
            for (var cx = left >> bits; cx <= (left + bw) >> bits; cx++) {
                for (var cy = top >> bits; cy <= (top + bh) >> bits; cy++) {
                    // skip the corners, which the round screen never shows
                    var dx = away(x, cx << bits, bits);
                    var dy = away(y, cy << bits, bits);
                    if (dx > reach || dy > reach || dx * dx + dy * dy > reach * reach) {
                        continue;
                    }
                    var k = source.key(l, cx, cy);
                    if (k >= 0) {
                        keys.add(k);
                        cells[k] = [cx, cy] as Array<Number>;
                    }
                }
            }
            if (keys.size() > 0) {
                keys.sort(null); // same order as the blocks, so each block is read once
                _jobs.add([source, l, keys, cells] as Array);
            }
        }
        _next = 0;
        _pass = -1;
        _routeAt = 0;
        _routePass = 0;
        _runs = [] as Array<Number>;
        _run = 0;
        _newLabels = [] as Array<Array>;
        empty = true;
        _started = System.getTimer();
        var d = target();
        d.setColor(MapStyle.PALETTES[theme][0], MapStyle.PALETTES[theme][0]);
        d.clear();
    }

    // How far a coordinate is from a cell; 0 inside it.
    private function away(x as Number, from as Number, bits as Number) as Number {
        var d = from - x;
        return d > 0 ? d : (d < -(1 << bits) ? -d - (1 << bits) : 0);
    }

    private function step(route as Route?) as Void {
        var v = _drawing as Array<Number>;
        var zoom = v[0];
        var upp = MapStyle.ZOOMS[zoom][1];
        var dc = target();
        var begin = System.getTimer();
        _until = begin + STEP_MS;
        _budget = STEP_POINTS;
        if (!_unpacker.ready()) {
            return;             // still preparing, right after the start
        }
        while (_job < _jobs.size() && more()) {
            if (!cells(dc, _jobs[_job], v, zoom, upp)) {
                break;
            }
            _job++;
            _next = 0;
        }
        if (_job >= _jobs.size() && more() && (route == null || drawRoute(dc, route, v, upp, zoom))) {
            v[6] = empty ? 1 : 0;
            _maps[1 - _front] = v;
            _texts[1 - _front] = _newLabels;
            if (zoom == _zoom) {
                _front = 1 - _front;
            }
            _drawing = null;
            _jobs = [] as Array<Array>;
            _job = 0;
            lastMs = System.getTimer() - _started;
        }
        var t = System.getTimer() - begin;
        if (t > maxStepMs) {
            maxStepMs = t;
        }
    }

    // Draws the cells of one map. Returns true when done.
    private function cells(dc as Dc, job as Array, v as Array<Number>, zoom as Number, upp as Number) as Boolean {
        var source = job[0] as MapSource;
        var level = job[1] as Number;
        var keys = job[2] as Array<Number>;
        var places = job[3] as Dictionary<Number, Array<Number> >;
        var bits = source.cellBits(level);
        var scale = (1 << bits) / 510.0 / upp;
        var palette = MapStyle.PALETTES[v[3]];
        while (_next < keys.size()) {
            if (!more()) {
                return false;
            }
            var k = keys[_next];
            _budget -= 40;
            if (_pass < 0) {
                _unpacker.pause();      // the block of this cell may have to be read
            }
            var at = _store.find(source, level, k);
            if (at >= 0) {
                empty = false;
                if (_pass < 0) {
                    _pass = 0;
                    _unpacker.start(at + 2);
                    _end = at + 2 + _store.u16(at);
                    _kept = 0;
                    _at = 0;
                }
                var c = places[k] as Array<Number>;
                var x = (c[0] << bits) - v[1];
                var y = (c[1] << bits) - v[2];
                while (_pass < 3 && more()) {
                    if (_pass == 0) {
                        base(dc, x.toFloat() / upp, y.toFloat() / upp, scale, palette, MapStyle.WIDTHS[zoom]);
                    } else if (_pass == 1) {
                        roads(dc, x.toFloat() / upp, y.toFloat() / upp, scale, palette, MapStyle.WIDTHS[zoom]);
                    } else {
                        cellLabels(c, bits);
                    }
                }
                if (_pass < 3) {
                    return false; // out of time inside this cell
                }
            } else if (source.have != null) {
                Maps.lacks(source, source.blockOf(level, k));
                _budget -= 40;
            }
            _pass = -1;
            _next++;
        }
        return true;
    }

    private function more() as Boolean {
        return _budget > 0 && before(_until);
    }

    // Areas, contour lines, water, railways and paths, then the edges of the roads.
    private function base(dc as Dc, ox as Float, oy as Float, scale as Float, palette as Array<Number>, widths as Array<Number>) as Void {
        var b = _store.block;
        var u = _unpacker;
        var last = -1;
        while (more()) {
            var at = _kept + 1;         // leaves room for the number before a road
            if (!u.next(b, at)) {
                _unread = false;
                _pass = 1;
                return;
            }
            var kind = u.kind;
            var p = u.points;
            var n = u.count;
            _budget -= 2 * n + 6;
            if (kind <= MapStyle.LAST_AREA) {
                if (kind != last) {
                    dc.setColor(palette[MapStyle.SLOT[kind]], Graphics.COLOR_TRANSPARENT);
                    last = kind;
                }
                var pts = new [n] as Array<Point2D>;
                for (var i = 0; i < n; i++) {
                    var q = p[at + i];
                    pts[i] = [ox + (q >> 9) * scale, oy + (q & 511) * scale];
                }
                dc.fillPolygon(pts);
                _budget -= n + 3;
                continue;
            }
            var width = widths[kind - MapStyle.LAST_AREA - 1];
            if (width == 0) {
                continue;
            }
            var road = kind >= MapStyle.FIRST_CASED;
            if (road) {
                p[_kept] = (kind << 8) | n;
                _kept += n + 1;
                width = width < 3 ? 0 : width + 2;
            }
            if (width > 0) {
                if (kind != last) {
                    dc.setColor(palette[road ? MapStyle.CASE : MapStyle.SLOT[kind]], Graphics.COLOR_TRANSPARENT);
                    last = kind;
                }
                line(dc, p, at, n, ox, oy, scale, width);
            }
            if (_kept > MAX_KEPT) {
                _unread = true;     // draw these before reading on, to save memory
                _pass = 1;
                return;
            }
        }
    }

    private function roads(dc as Dc, ox as Float, oy as Float, scale as Float, palette as Array<Number>, widths as Array<Number>) as Void {
        var p = _unpacker.points;
        while (_at < _kept) {
            if (!more()) {
                return;
            }
            var kind = p[_at] >> 8;
            var n = p[_at] & 255;
            dc.setColor(palette[MapStyle.SLOT[kind]], Graphics.COLOR_TRANSPARENT);
            line(dc, p, _at + 1, n, ox, oy, scale, widths[kind - MapStyle.LAST_AREA - 1]);
            _at += n + 1;
        }
        _kept = 0;
        _at = 0;
        _pass = _unread ? 0 : 2;
    }

    private function cellLabels(cell as Array<Number>, bits as Number) as Void {
        var b = _store.block;
        while (_unpacker.at < _end) {
            if (!more()) {
                return;
            }
            var at = _unpacker.at + 2;
            var n = b[at - 1];
            addLabel(b[at - 2], (cell[0] << bits) + b[at] * (1 << bits) / 255, (cell[1] << bits) + b[at + 1] * (1 << bits) / 255, b.slice(at + 2, at + n));
            _unpacker.at = at + n;
        }
        _pass = 3;
    }

    private function line(dc as Dc, p as Array<Number>, from as Number, n as Number, ox as Float, oy as Float, scale as Float, width as Number) as Void {
        dc.setPenWidth(width);
        var round = width >= 7;     // wide lines need filled corners
        var r = width / 2;
        var x = ox + (p[from] >> 9) * scale;
        var y = oy + (p[from] & 511) * scale;
        if (round) { dc.fillCircle(x, y, r); }
        for (var i = from + 1; i < from + n; i++) {
            var q = p[i];
            var x2 = ox + (q >> 9) * scale;
            var y2 = oy + (q & 511) * scale;
            dc.drawLine(x, y, x2, y2);
            if (round) { dc.fillCircle(x2, y2, r); }
            x = x2;
            y = y2;
        }
        _budget -= round ? 2 * n + 4 : n + 4;
    }

    private function addLabel(kind as Number, x as Number, y as Number, bytes as ByteArray) as Void {
        var text = StringUtil.convertEncodedString(bytes, {
            :fromRepresentation => StringUtil.REPRESENTATION_BYTE_ARRAY,
            :toRepresentation => StringUtil.REPRESENTATION_STRING_PLAIN_TEXT,
            :encoding => StringUtil.CHAR_ENCODING_UTF8
        }) as String;
        _budget -= 30;
        // keep the list sorted by importance
        var i = _newLabels.size();
        _newLabels.add([kind, x, y, text] as Array);
        while (i > 0 && (_newLabels[i - 1][0] as Number) > kind) {
            var other = _newLabels[i - 1];
            _newLabels[i - 1] = _newLabels[i];
            _newLabels[i] = other;
            i--;
        }
        if (_newLabels.size() > MAX_LABELS) {
            _newLabels = _newLabels.slice(0, MAX_LABELS);
        }
    }

    // Draws the part of the route that crosses the bitmap: with an edge, so that it stands out from the paths beside it, and
    // with arrows that show which way to go. Returns true when done.
    private function drawRoute(dc as Dc, route as Route, v as Array<Number>, upp as Number, zoom as Number) as Boolean {
        var bw = _w + 2 * MARGIN;
        var bh = _h + 2 * MARGIN;
        var width = zoom < 2 ? 9 : (zoom < 4 ? 7 : 5);
        // these loops run for many points, so they read the packed points directly
        var b = route.data;
        var k = route.scale;
        var w = route.step;
        var ox = route.left - v[1];
        var oy = route.top - v[2];
        var i = _routeAt;
        var o = i * w;
        var x = (ox + (b[o] | (b[o + 1] << 8)) * k) / upp;
        var y = (oy + (b[o + 2] | (b[o + 3] << 8)) * k) / upp;
        if (_routePass == 0) {
            dc.setColor(v[3] == 0 ? Graphics.COLOR_WHITE : Graphics.COLOR_BLACK, Graphics.COLOR_TRANSPARENT);
            dc.setPenWidth(width + 5);
            var n = _runs.size();
            while (i < route.count - 1) {
                if (!more()) {
                    _routeAt = i;
                    return false;
                }
                i++;
                o += w;
                var x2 = (ox + (b[o] | (b[o + 1] << 8)) * k) / upp;
                var y2 = (oy + (b[o + 2] | (b[o + 3] << 8)) * k) / upp;
                if (!((x < 0 && x2 < 0) || (y < 0 && y2 < 0) || (x > bw && x2 > bw) || (y > bh && y2 > bh))) {
                    dc.drawLine(x, y, x2, y2);
                    if (n > 0 && _runs[n - 1] == i - 1) {
                        _runs[n - 1] = i;
                    } else {
                        _runs.add(i - 1);
                        _runs.add(i);
                        n += 2;
                    }
                    _budget -= 2;
                }
                x = x2;
                y = y2;
                _budget -= 2;
            }
            _routePass = 1;
            _run = 0;
            _routeAt = -1;
        }
        var every = 70 * upp;               // about so many pixels between two arrows; a map unit is a little less than a metre
        while (_routePass < 3) {
            dc.setPenWidth(width);
            dc.setColor(_routePass == 1 ? MapStyle.PALETTES[v[3]][MapStyle.ROUTE] : Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            while (_run < _runs.size()) {
                i = _routeAt < 0 ? _runs[_run] : _routeAt;
                o = i * w;
                x = (ox + (b[o] | (b[o + 1] << 8)) * k) / upp;
                y = (oy + (b[o + 2] | (b[o + 3] << 8)) * k) / upp;
                var last = _runs[_run + 1];
                while (i < last) {
                    if (!more()) {
                        _routeAt = i;
                        return false;
                    }
                    i++;
                    o += w;
                    var x3 = (ox + (b[o] | (b[o + 1] << 8)) * k) / upp;
                    var y3 = (oy + (b[o + 2] | (b[o + 3] << 8)) * k) / upp;
                    if (_routePass == 1) {
                        dc.drawLine(x, y, x3, y3);
                        dc.fillCircle(x3, y3, width / 2);
                    } else if (zoom < 4 && route.at(i) / every != route.at(i - 1) / every) {
                        chevron(dc, x, y, x3, y3, width);
                    }
                    x = x3;
                    y = y3;
                    _budget -= 4;
                }
                _run += 2;
                _routeAt = -1;
            }
            _routePass++;
            _run = 0;
        }
        return true;
    }

    // An arrow in the middle of a part of the route.
    private function chevron(dc as Dc, x1 as Number, y1 as Number, x2 as Number, y2 as Number, width as Number) as Void {
        var dx = (x2 - x1).toFloat();
        var dy = (y2 - y1).toFloat();
        var n = Math.sqrt(dx * dx + dy * dy);
        if (n < 3) {
            return;
        }
        dx = dx / n * width;
        dy = dy / n * width;
        var x = (x1 + x2) / 2;
        var y = (y1 + y2) / 2;
        dc.fillPolygon([[x + dx, y + dy], [x - 0.6 * dx - 0.75 * dy, y - 0.6 * dy + 0.75 * dx], [x - 0.2 * dx, y - 0.2 * dy],
            [x - 0.6 * dx + 0.75 * dy, y - 0.6 * dy - 0.75 * dx]] as Array<Point2D>);
        _budget -= 12;
    }
}
