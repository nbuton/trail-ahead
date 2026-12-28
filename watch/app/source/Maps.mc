import Toybox.Application;
import Toybox.Lang;
import Toybox.System;

// Departments received from the phone app. The phone decides which ones belong on the watch; this module keeps
// track of what is still missing and chooses what to fetch next, so that the useful parts arrive first.
//
// Storage: "maps" [[id, version, name], ...]; "mapI<id>" the index; "mapH<id>" one bit per block that arrived;
// "map<id>-<n>" the blocks; "mapsOld" [[id, blocks], ...] what is still to be deleted.
module Maps {
    const RING = 6;                     // cells of 800 m around the runner that are fetched first
    const DELETE = 25;                  // blocks deleted per second
    const LOOK = 200;                   // blocks looked at per second when choosing the nearest or the farthest ones
    const PICKS = 40;                   // and how many of them are chosen at a time
    const SWAP = 12;                    // far blocks that make room for near ones at a time

    var list as Array<Array> = [] as Array<Array>;          // id, version, name
    var sources as Array<MapSource> = [] as Array<MapSource>;
    var revision as Number = 0;         // goes up when the map must be drawn again
    var full as Boolean = false;        // no room for more: near blocks take the place of far ones
    var _picks as Array<Array<Number> > = [] as Array<Array<Number> >; // nearest missing or farthest present blocks: map, block, distance
    var _looking as Array<Array<Number> >?;    // the same while they are being chosen
    var _lookAt as Array<Number> = [0, 0] as Array<Number>;            // next map and block to look at
    var _room as Number = 0;            // blocks that can still be stored after making room
    var _old as Array<Array> = [] as Array<Array>;
    var _store as MapStore?;
    var _route as Route?;
    var _routeAt as Number = 0;
    var _onRoute as Dictionary<String, Boolean> = {} as Dictionary<String, Boolean>;   // blocks under the route, which stay
    var _x as Number = 0;
    var _y as Number = 0;
    var _doneX as Number = -1;          // where the ring is known to be complete
    var _doneY as Number = -1;
    var _fresh as Number = 0;           // blocks that arrived
    var _asked as Dictionary<String, Boolean> = {} as Dictionary<String, Boolean>;     // blocks on their way
    var _lacking as Dictionary<String, Boolean> = {} as Dictionary<String, Boolean>;   // blocks that the screen still misses
    var _arrived as Boolean = false;    // some of those are here and not drawn yet
    var _drawnAt as Number = 0;

    function load(store as MapStore) as Void {
        _store = store;
        var v = Application.Storage.getValue("mapsOld");
        if (v instanceof Array) {
            _old = v as Array<Array>;
        }
        v = Application.Storage.getValue("maps");
        if (!(v instanceof Array)) {
            return;
        }
        for (var i = 0; i < v.size(); i++) {
            var m = v[i] as Array;
            var index = Application.Storage.getValue("mapI" + m[0]);
            if (index instanceof Dictionary) {
                list.add(m);
                open(m[0] as Number, index as Dictionary, Application.Storage.getValue("mapH" + m[0]));
            }
        }
    }

    function open(id as Number, index as Dictionary, bits as Object?) as Void {
        var s = new MapSource(id, index);
        if (bits instanceof ByteArray) {
            s.have = bits;
        } else {
            s.have = new [(s.count + 7) / 8]b;
        }
        if (missing(s) == 0) {
            s.have = null;
        }
        sources.add(s);
        (_store as MapStore).sources.add(s);
    }

    function blockKey(id as Number, n as Number) as String {
        return "map" + id + "-" + n;
    }

    function missing(s as MapSource) as Number {
        var h = s.have;
        if (h == null) {
            return 0;
        }
        var n = s.count;
        for (var i = 0; i < h.size(); i++) {
            for (var b = h[i]; b != 0; b &= b - 1) {
                n--;
            }
        }
        return n;
    }

    // The map is being drawn afresh: from now on lacks() collects what is missing on the screen.
    function drawing() as Void {
        _lacking = {} as Dictionary<String, Boolean>;
        _arrived = false;
        _drawnAt = System.getTimer();
    }

    function lacks(s as MapSource, n as Number) as Void {
        if (n >= 0 && !s.holds(n)) {
            _lacking[blockKey(s.id, n)] = true;
        }
    }

    // Has the map drawn again when something for the screen arrived: once it is all there, or every 20 seconds.
    // Other blocks don't matter here; drawing for each of them would leave the watch no time for anything else.
    function show() as Void {
        if (_arrived && (_lacking.size() == 0 || System.getTimer() - _drawnAt > 20000)) {
            _arrived = false;
            revision++;
        }
    }

    function asked(id as Number, n as Number) as Void {
        _asked[blockKey(id, n)] = true;
    }

    // A block that was asked for didn't come.
    function lost(id as Number, n as Number) as Void {
        _asked.remove(blockKey(id, n));
        _doneX = -1;
        _routeAt = 0;
    }

    // The names of the maps that are built into the app.
    function fixed() as Array<String> {
        return _store == null ? [] as Array<String> : (_store as MapStore).fixed;
    }

    // Frees the block of the map that is being drawn; it is read again when the drawing goes on.
    function release() as Void {
        (_store as MapStore).release();
    }

    function due(s as MapSource, n as Number) as Boolean {
        return !s.holds(n) && !_asked.hasKey(blockKey(s.id, n));
    }

    // Where the runner is, or where the map starts.
    function moveTo(x as Number, y as Number, route as Route?) as Void {
        _x = x;
        _y = y;
        if (route != _route) {
            _route = route;
            _routeAt = 0;
            _onRoute = {} as Dictionary<String, Boolean>;
        }
    }

    // What the phone needs to know: id.version.percent of each map.
    function summary() as String {
        var s = full ? "full" : "";
        for (var i = 0; i < list.size(); i++) {
            var n = sources[i].count;
            s += (s.length() > 0 ? "," : "") + list[i][0] + "." + list[i][1] + "." + 100 * (n - missing(sources[i])) / n;
        }
        return s;
    }

    function status() as String? {
        for (var i = 0; i < sources.size(); i++) {
            if (sources[i].have != null) {
                var n = sources[i].count;
                return list[i][2] + " " + 100 * (n - missing(sources[i])) / n + " %";
            }
        }
        return null;
    }

    // Compares with the phone's list of [id, version]. Drops the maps that are no longer wanted
    // and returns the id of one that is new, or null.
    function wanted(want as Array) as Number? {
        for (var i = list.size() - 1; i >= 0; i--) {
            var keep = false;
            for (var k = 0; k < want.size(); k++) {
                var w = want[k] as Array<Number>;
                keep = keep || (w[0] == list[i][0] && w[1] == list[i][1]);
            }
            if (!keep) {
                drop(i);
            }
        }
        if (_old.size() > 0) {
            return null;                // make room first
        }
        for (var k = 0; k < want.size(); k++) {
            var w = want[k] as Array<Number>;
            var known = false;
            for (var i = 0; i < list.size(); i++) {
                known = known || list[i][0] == w[0];
            }
            if (!known) {
                return w[0];
            }
        }
        return null;
    }

    function drop(i as Number) as Void {
        var id = list[i][0] as Number;
        _old.add([id, sources[i].count] as Array);
        Application.Storage.setValue("mapsOld", _old as Array<Application.Storage.ValueType>);
        (_store as MapStore).sources.remove(sources[i]);
        list.remove(list[i]);
        sources.remove(sources[i]);
        Application.Storage.setValue("maps", list as Array<Application.Storage.ValueType>);
        Application.Storage.deleteValue("mapI" + id);
        Application.Storage.deleteValue("mapH" + id);
        full = false;
        forgetPicks();
        revision++;
    }

    // Called once a second: deletes old blocks a few at a time.
    function tidy() as Void {
        if (_old.size() == 0) {
            return;
        }
        var o = _old[0] as Array<Number>;
        for (var i = 0; i < DELETE && o[1] > 0; i++) {
            o[1]--;
            Application.Storage.deleteValue(blockKey(o[0], o[1]));
        }
        if (o[1] == 0) {
            _old.remove(_old[0]);
            Application.Storage.setValue("mapsOld", _old as Array<Application.Storage.ValueType>);
        }
    }

    function add(d as Dictionary) as Void {
        var id = d["id"] as Number;
        Application.Storage.setValue("mapI" + id, {"levels" => d["levels"]} as Dictionary<Application.Storage.KeyType, Application.Storage.ValueType>);
        list.add([id, d["v"], d["name"]] as Array);
        Application.Storage.setValue("maps", list as Array<Application.Storage.ValueType>);
        open(id, d, null);
        revision++;                 // drawing notes which of its blocks the screen lacks
        _doneX = -1;
        _routeAt = 0;
        forgetPicks();
    }

    function forgetPicks() as Void {
        _picks = [] as Array<Array<Number> >;
        _looking = null;
        _room = 0;
    }

    // Called once a second. Chooses the nearest detailed blocks to fetch next or, when there is no room, the farthest
    // ones to give up. This looks at every block of the maps that are not complete, so it takes several calls.
    function look(check as Boolean) as Void {
        if (_looking == null) {
            if (full ? (!check || _room > 0 || (around() == null && alongRoute() == null)) : _picks.size() > 15) {
                return;
            }
            _looking = [] as Array<Array<Number> >;
            _lookAt = [0, 0] as Array<Number>;
        }
        var l = _looking as Array<Array<Number> >;
        var most = full ? SWAP : PICKS;
        var left = work(LOOK, LOOK * 2 / 5);
        while (_lookAt[0] < sources.size()) {
            var s = sources[_lookAt[0]];
            var end = s.start(1);
            var n = _lookAt[1];
            if (s.have == null) {
                n = end;                // complete, or built in
            }
            for (; n < end && left > 0; n++) {
                left--;
                if (full ? (!s.holds(n) || _onRoute.hasKey(blockKey(s.id, n))) : !due(s, n)) {
                    continue;
                }
                var d = s.distance(n, _x, _y);
                if (full) { d = -d; }   // the farthest first
                var i = l.size();
                if (i == most) {
                    if (d >= l[i - 1][2]) {
                        continue;
                    }
                    i--;
                } else {
                    l.add([0, 0, 0] as Array<Number>);
                }
                while (i > 0 && l[i - 1][2] > d) {
                    l[i] = l[i - 1];
                    i--;
                }
                l[i] = [s.id, n, d] as Array<Number>;
                left -= 2;
            }
            if (n < end) {
                _lookAt[1] = n;
                return;
            }
            _lookAt = [_lookAt[0] + 1, 0] as Array<Number>;
        }
        _picks = l;
        _looking = null;
        if (full) {
            makeRoom();
        }
    }

    // Gives up the chosen far blocks.
    function makeRoom() as Void {
        for (var i = 0; i < _picks.size(); i++) {
            var p = _picks[i];
            if (-p[2] < 2 * RING * 1024) {
                break;                  // no block is far away
            }
            for (var k = 0; k < sources.size(); k++) {
                var h = sources[k].have;
                if (sources[k].id == p[0] && h != null) {
                    h[p[1] >> 3] &= ~(1 << (p[1] & 7));
                    Application.Storage.setValue("mapH" + p[0], h);
                    Application.Storage.deleteValue(blockKey(p[0], p[1]));
                    _room++;
                }
            }
        }
        _picks = [] as Array<Array<Number> >;
    }

    // The next block to fetch as [map, block], or null when nothing is missing. While running only
    // the surroundings and the route are fetched, to spare the battery.
    function next(running as Boolean) as Array<Number>? {
        if (full && _room <= 0) {
            return null;
        }
        var found = null;
        for (var i = 0; i < sources.size() && found == null; i++) {
            var s = sources[i];
            if (s.have != null) {
                found = inOrder(s, s.start(s.levels.size() - 1), s.count);  // the overview, about 20 blocks
            }
        }
        if (found == null) {
            found = around();
        }
        if (found == null) {
            found = alongRoute();
        }
        if (running || full) {
            return found;
        }
        for (var i = 0; i < sources.size() && found == null; i++) {
            if (sources[i].have != null) {
                found = inOrder(sources[i], sources[i].start(1), sources[i].start(2));
            }
        }
        while (found == null && _picks.size() > 0) {
            var p = _picks[0];
            _picks = _picks.slice(1, null);
            for (var i = 0; i < sources.size(); i++) {
                if (sources[i].id == p[0] && due(sources[i], p[1])) {
                    found = [p[0], p[1]] as Array<Number>;
                }
            }
        }
        for (var i = 0; i < sources.size() && found == null; i++) {
            if (sources[i].have != null) {
                found = inOrder(sources[i], 0, sources[i].start(1));
            }
        }
        return found;
    }

    function inOrder(s as MapSource, from as Number, to as Number) as Array<Number>? {
        var h = s.have as ByteArray;
        while (from < to) {
            if ((from & 7) == 0 && h[from >> 3] == 255) {
                from += 8;
            } else if (due(s, from)) {
                return [s.id, from] as Array<Number>;
            } else {
                from++;
            }
        }
        return null;
    }

    function at(x as Number, y as Number) as Array<Number>? {
        for (var i = 0; i < sources.size(); i++) {
            var s = sources[i];
            if (s.have != null) {
                var n = s.blockAt(0, x, y);
                if (n >= 0 && due(s, n)) {
                    return [s.id, n] as Array<Number>;
                }
            }
        }
        return null;
    }

    // Rings around the runner, from the inside out.
    function around() as Array<Number>? {
        if ((_x - _doneX).abs() < 1024 && (_y - _doneY).abs() < 1024) {
            return null;
        }
        for (var r = 0; r <= RING; r++) {
            for (var i = -r; i <= r; i++) {
                var step = i == -r || i == r ? 1 : (r == 0 ? 1 : 2 * r);
                for (var k = -r; k <= r; k += step) {
                    var found = at(_x + i * 1024, _y + k * 1024);
                    if (found != null) {
                        return found;
                    }
                }
            }
        }
        _doneX = _x;
        _doneY = _y;
        return null;
    }

    function alongRoute() as Array<Number>? {
        var r = _route;
        if (r == null) {
            return null;
        }
        for (var i = 0; i < 100 && _routeAt < r.count; i++) {
            for (var k = 0; k < sources.size(); k++) {
                var s = sources[k];
                if (s.have != null) {
                    var n = s.blockAt(0, r.x(_routeAt), r.y(_routeAt));
                    if (n >= 0) {
                        _onRoute[blockKey(s.id, n)] = true;
                        if (due(s, n)) {
                            return [s.id, n] as Array<Number>;
                        }
                    }
                }
            }
            _routeAt += 8;              // points are at most 60 m apart
        }
        return null;
    }

    function store(id as Number, n as Number, bytes as ByteArray) as Void {
        var key = blockKey(id, n);
        _asked.remove(key);
        for (var i = 0; i < sources.size(); i++) {
            var s = sources[i];
            var h = s.have;
            if (s.id != id || h == null) {
                continue;
            }
            try {
                Application.Storage.setValue(key, bytes);
            } catch (e) {
                full = true;
                forgetPicks();
                _doneX = -1;
                _routeAt = 0;
                return;
            }
            if (full) {
                _room--;
            }
            h[n >> 3] |= 1 << (n & 7);
            _fresh++;
            var done = missing(s) == 0;
            if (done || _fresh % 5 == 0) {
                Application.Storage.setValue("mapH" + id, h);   // after a restart at most 4 are fetched again
            }
            if (done) {
                s.have = null;
            }
            if (_lacking.hasKey(key)) {
                _lacking.remove(key);
                _arrived = true;
            }
            return;
        }
    }
}
