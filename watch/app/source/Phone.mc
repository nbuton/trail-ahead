import Toybox.Application;
import Toybox.Attention;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.System;
import Toybox.WatchUi;

// Fetches routes from the phone app. The app answers on the phone itself, so nothing goes over the internet:
// /route describes the next new route, /part gives its points in pieces and /done says that it arrived. When there is
// no new route, /route lists the maps that belong on the watch; /map describes one and /block gives a piece of it.
// Once each time that the activity is opened, /fixed tells the phone which maps are built into the app.
// Several map apps can be on the watch (tools/sets.py). Each names itself, because each needs the routes; the phone
// sends maps only to the one called "carte".
module Phone {
    const URLS = ["http://127.0.0.1:22223", "http://localhost:22223"] as Array<String>;    // tried in turn until one answers
    const SHOWN = 0;                        // failed checks to show on the map; more than 0 helps to find a fault
    const NO_ANSWER = 45;                   // seconds after which a request counts as lost
    const REQUESTS = 3;                     // blocks asked for at a time; the watch takes no more
    const KEEP = 1;                         // routes kept on the watch: a new one takes the place of the old one
    const NAMES = 6;                        // names of built-in maps in one request
    const PAUSE = 15;                       // seconds between checks
    const CHECKS = 40;                      // and how many to make before the start

    var routes as Array<Array> = [] as Array<Array>;    // id, name; the newest first
    var _link as PhoneLink?;
    var running as Boolean = false;
    var _seconds as Number = PAUSE - 3;
    var _checks as Number = 0;
    var _minutes as Number = 0;             // of running
    var pausedUntil as Number?;              // no new blocks before this time, so that a zoom is drawn first
    var told as Number = 0;                 // built-in maps that the phone knows about; -1 when that is done
    var _failed as Number = 0;              // checks in a row without an answer from the phone app
    var url as Number = 0;                  // index in URLS
    var menuItems as Array<WatchUi.MenuItem> = [] as Array<WatchUi.MenuItem>;   // route and phone, while the settings are open
    var _news as String?;
    var _newsUntil as Number?;

    function load() as Void {
        var v = Application.Storage.getValue("phone");
        if (v instanceof Array) {
            routes = v as Array<Array>;
        }
    }

    // Called once a second. Looks for new routes, less often during a run and even less when the phone app doesn't
    // answer then, to spare the battery. During a run only map pieces that are needed right there are fetched.
    function tick(isRunning as Boolean) as Void {
        running = isRunning;
        Maps.tidy();
        if (!running || Maps.full) {
            Maps.look(_seconds == 7);
        }
        if (_link != null) {
            (_link as PhoneLink).watch();
        }
        _seconds++;
        if (_seconds < (running ? 60 : PAUSE)) {
            return;
        }
        _seconds = 0;
        if (running) {
            _minutes++;
            if (_failed >= 3 && _minutes % 5 != 0) {
                return;
            }
        } else if (_checks >= CHECKS && Maps.next(false) == null) {
            return;
        }
        if (System.getDeviceSettings().phoneConnected) {
            _checks++;
            check();
        } else if (!running && _failed < SHOWN) {
            _failed++;
            tell(WatchUi.loadResource(Rez.Strings.PhoneAway) as String, 8000);
        }
    }

    // Says on the map why the phone app could not be reached, only during the first checks before a run.
    function failed(code as String) as Void {
        url = (url + 1) % URLS.size();
        _failed++;
        if (!running && _failed <= SHOWN) {
            tell(Lang.format(WatchUi.loadResource(Rez.Strings.PhoneError) as String, [code]), 12000);
        }
    }

    function pause() as Void {
        pausedUntil = System.getTimer() + 6000;
    }

    // Checks again in a moment instead of after the usual pause.
    function soon() as Void {
        _seconds = PAUSE - 2;
    }

    function reached() as Void {
        _failed = 0;
    }

    function check() as Void {
        if (_link == null) {
            _link = new PhoneLink();
        }
        (_link as PhoneLink).start();
    }

    function status() as String {
        var map = Maps.status();
        if (map != null && _link != null && (_link as PhoneLink).working()) {
            return map;
        }
        return _link == null ? WatchUi.loadResource(Rez.Strings.PhoneIdle) as String : (_link as PhoneLink).status();
    }

    // Shows the outcome in the settings menu.
    function refreshMenu() as Void {
        if (menuItems.size() == 2) {
            menuItems[0].setSubLabel(Settings.routeName());
            menuItems[1].setSubLabel(status());
            WatchUi.requestUpdate();
        }
    }

    // A message to show on the map for a moment.
    function news() as String? {
        return before(_newsUntil) ? _news : null;
    }

    function tell(text as String, ms as Number) as Void {
        _news = text;
        _newsUntil = System.getTimer() + ms;
    }

    function route(i as Number) as Route? {
        var id = routes[i][0] as Number;
        var d = Application.Storage.getValue("route" + id);
        if (!(d instanceof Dictionary)) {
            return null;
        }
        var bytes = []b;
        for (var k = 0; k < (d["parts"] as Number); k++) {
            var part = Application.Storage.getValue("route" + id + "-" + k);
            if (!(part instanceof ByteArray)) {
                return null;
            }
            bytes.addAll(part);
        }
        return new Route(d as Dictionary, bytes);
    }

    // Adds a complete route, or puts a newer copy in place of an old one, and selects it.
    function add(id as Number, name as String) as Void {
        var all = [[id, name]] as Array<Array>;
        for (var i = 0; i < routes.size(); i++) {
            if (routes[i][0] != id) {
                if (all.size() < KEEP) {
                    all.add(routes[i]);
                } else {
                    forget(routes[i][0] as Number);
                }
            }
        }
        routes = all;
        Application.Storage.setValue("phone", all as Array<Application.Storage.ValueType>);
        Settings.selectRoute(0);
        tell(WatchUi.loadResource(Rez.Strings.Received) as String, 6000);
        if (Attention has :vibrate) {
            Attention.vibrate([new Attention.VibeProfile(75, 300)]);
        }
    }

    // Deletes the routes that are no longer meant for this app; the phone sends the list of those that are.
    function keep(ids as Array) as Void {
        var kept = [] as Array<Array>;
        var selected = -1;
        for (var i = 0; i < routes.size(); i++) {
            if (ids.indexOf(routes[i][0]) >= 0) {
                if (i == Settings.route) { selected = kept.size(); }
                kept.add(routes[i]);
            }
        }
        var gone = routes.size() - kept.size();
        if (gone == 0) {
            return;
        }
        var all = routes;
        routes = kept;
        Application.Storage.setValue("phone", kept as Array<Application.Storage.ValueType>);
        for (var i = 0; i < all.size(); i++) {
            if (kept.indexOf(all[i]) < 0) {
                forget(all[i][0] as Number);
            }
        }
        if (Settings.route >= all.size()) {
            selected = Settings.route - gone;       // one that is built into the app
        }
        Settings.selectRoute(selected);
    }

    function forget(id as Number) as Void {
        var d = Application.Storage.getValue("route" + id);
        if (d instanceof Dictionary) {
            for (var k = 0; k < (d["parts"] as Number); k++) {
                Application.Storage.deleteValue("route" + id + "-" + k);
            }
            Application.Storage.deleteValue("route" + id);
        }
    }
}

// One conversation with the phone app.
class PhoneLink {
    const TRIES = 4;

    private var _busy as Boolean = false;
    private var _code as Number = 0;
    private var _tries as Number = 0;
    private var _about as Dictionary?;      // the route being received
    private var _part as Number = 0;
    private var _blocks as Array<BlockRequest> = [] as Array<BlockRequest>;   // on their way
    private var _most as Number = Phone.REQUESTS;   // how many of them the watch can take
    private var _halves as Boolean = false; // blocks come in two pieces, because whole ones are too large
    private var _then as Number = 0;        // once these have arrived: 0 more blocks, 1 ask for news, 2 stop
    private var _received as Number = 0;
    private var _full as Boolean = false;   // what the phone knows about the room on the watch
    private var _askedAt as Number = 0;
    private var _waiting as Boolean = false;    // for the end of a pause

    function start() as Void {
        if (_busy) {
            return;
        }
        _tries = 0;
        _about = null;
        _busy = true;
        if (_code == 200 && Phone.told >= 0 && !Phone.running) {
            tellFixed();                // the phone app is there
            return;
        }
        ask("/route", {"maps" => Maps.summary(), "app" => WatchUi.loadResource(Rez.Strings.AppKey), "f" => 1}, :onRoute);
    }

    // The names go in a request of their own, so that nothing else depends on it: older phone apps don't know it.
    private function tellFixed() as Void {
        var all = Maps.fixed();
        var names = "";
        for (var i = Phone.told; i < all.size() && i < Phone.told + Phone.NAMES; i++) {
            names += (i > Phone.told ? "~" : "") + all[i];
        }
        ask("/fixed", {"i" => Phone.told, "n" => all.size(), "names" => names}, :onFixed);
    }

    function onFixed(code as Number, data as Dictionary or String or Null) as Void {
        if (!_busy) {
            return;                     // the answer to a request that was given up
        }
        Phone.told += Phone.NAMES;
        if (code != 200 || Phone.told >= Maps.fixed().size()) {
            Phone.told = -1;
        }
        _busy = false;
        start();
    }

    private function stop() as Void {
        _busy = false;
        if (_code == 200 && Phone.told >= 0 && !Phone.running) {
            Phone.soon();
        }
        Phone.refreshMenu();
    }

    // Gives up on a request that never came back, so that the next check can try again.
    function watch() as Void {
        if (_busy && !_waiting && System.getTimer() - _askedAt > Phone.NO_ANSWER * 1000) {
            Communications.cancelAllRequests();
            _code = 0;
            Phone.failed("0");
            dropBlocks();
            stop();
        } else if (_waiting && !before(Phone.pausedUntil)) {
            _waiting = false;           // go on after a pause; choosing blocks here would take this call too long
            _busy = false;
            start();
        }
    }

    private function dropBlocks() as Void {
        for (var i = 0; i < _blocks.size(); i++) {
            Maps.lost(_blocks[i].map, _blocks[i].number);
        }
        _blocks = [] as Array<BlockRequest>;
        _waiting = false;
    }

    function status() as String {
        if (_busy) {
            return WatchUi.loadResource(Rez.Strings.PhoneBusy) as String;
        }
        return _code == 200 ? WatchUi.loadResource(Rez.Strings.PhoneNone) as String
            : Lang.format(WatchUi.loadResource(Rez.Strings.PhoneError) as String, [_code]);
    }

    private function ask(path as String, params as Dictionary, answer as Symbol) as Void {
        _askedAt = System.getTimer();
        Communications.makeWebRequest(Phone.URLS[Phone.url] + path, params as Dictionary<Object, Object>, {
            :method => Communications.HTTP_REQUEST_METHOD_GET,
            :responseType => Communications.HTTP_RESPONSE_CONTENT_TYPE_JSON
        }, method(answer) as Method(code as Number, data as Dictionary or String or Null) as Void);
    }

    function onRoute(code as Number, data as Dictionary or String or Null) as Void {
        if (!_busy) {
            return;                     // the answer to a request that was given up
        }
        _code = code;
        if (code != 200 || !(data instanceof Dictionary)) {
            Phone.failed(code + (code == 200 ? "?" : ""));
            stop();                     // no phone app
            return;
        }
        Phone.reached();
        if (!(data["parts"] instanceof Number)) {
            if (data["routes"] instanceof Array && !Phone.running) {
                Phone.keep(data["routes"] as Array);
            }
            if (data["maps"] instanceof Array) {
                var id = Maps.wanted(data["maps"] as Array);
                if (id != null && !Maps.full) {
                    ask("/map", {"id" => id}, :onMap);
                    return;
                }
                firstBlocks();
            } else {
                stop();
            }
            return;
        }
        _about = data;
        _part = 0;
        try {
            Phone.forget(data["id"] as Number);
            Application.Storage.setValue("route" + data["id"], data as Dictionary<Application.Storage.KeyType, Application.Storage.ValueType>);
        } catch (e) {
            stop();                     // the watch's memory is full
            return;
        }
        next();
    }

    private function next() as Void {
        var d = _about as Dictionary;
        Phone.tell(Lang.format(WatchUi.loadResource(Rez.Strings.Receiving) as String, [100 * _part / (d["parts"] as Number)]), 20000);
        ask("/part", {"id" => d["id"], "i" => _part, "app" => WatchUi.loadResource(Rez.Strings.AppKey), "f" => 1}, :onPart);
    }

    function onPart(code as Number, data as Dictionary or String or Null) as Void {
        if (!_busy) {
            return;                     // the answer to a request that was given up
        }
        _code = code;
        var d = _about as Dictionary;
        if (code != 200 || !(data instanceof Dictionary) || !(data["points"] instanceof String)) {
            _tries++;
            if (_tries >= TRIES) {
                fail(d);
            } else {
                next();
            }
            return;
        }
        try {
            Application.Storage.setValue("route" + d["id"] + "-" + _part, decodeBase64(data["points"] as String));
        } catch (e) {
            fail(d);
            return;
        }
        _part++;
        if (_part < (d["parts"] as Number)) {
            next();
            return;
        }
        Phone.add(d["id"] as Number, d["name"] as String);
        ask("/done", {"id" => d["id"], "app" => WatchUi.loadResource(Rez.Strings.AppKey)}, :onDone);
    }

    function onMap(code as Number, data as Dictionary or String or Null) as Void {
        if (!_busy) {
            return;                     // the answer to a request that was given up
        }
        _code = code;
        if (code == 200 && data instanceof Dictionary && data["levels"] instanceof Array) {
            try {
                Maps.add(data);
                firstBlocks();
                return;
            } catch (e) {
                Maps.full = true;
            }
        }
        stop();
    }

    private function firstBlocks() as Void {
        _then = 0;
        moreBlocks();
    }

    // Asks for the next blocks, several at a time: the watch would otherwise wait for the phone after each one.
    private function moreBlocks() as Void {
        _waiting = false;
        if (_then == 0 && before(Phone.pausedUntil)) {
            _waiting = _blocks.size() == 0;
            return;
        }
        while (_then == 0 && _blocks.size() < _most) {
            // an answer takes about 40 KB while it is unpacked, and drawing the map up to 70 KB
            if (_blocks.size() > 0 && System.getSystemStats().freeMemory < 80000 + 20000 * _blocks.size()) {
                break;
            }
            var b = Phone.running && !Settings.showMap ? null : Maps.next(Phone.running);
            if (b == null) {
                if (_blocks.size() == 0) {
                    _then = 2;
                }
                break;
            }
            Maps.asked(b[0], b[1]);
            var r = new BlockRequest(b[0], b[1]);
            _blocks.add(r);
            askBlock(r);
        }
        if (_blocks.size() == 0 && _then > 0) {
            stop();
            if (_then == 1) {
                start();
            }
        }
    }

    private function askBlock(r as BlockRequest) as Void {
        _askedAt = System.getTimer();
        if (_halves && r.half < 0) {
            r.half = 0;
        }
        Communications.makeWebRequest(Phone.URLS[Phone.url] + "/block",
            (r.half < 0 ? {"id" => r.map, "i" => r.number} : {"id" => r.map, "i" => r.number, "half" => r.half}) as Dictionary<Object, Object>, {
            :method => Communications.HTTP_REQUEST_METHOD_GET,
            :responseType => Communications.HTTP_RESPONSE_CONTENT_TYPE_JSON,
            :context => r
        }, method(:onBlock) as Method(code as Number, data as Dictionary or String or Null, context as Object) as Void);
    }

    function onBlock(code as Number, data as Dictionary or String or Null, context as Object) as Void {
        var r = context as BlockRequest;
        if (_blocks.indexOf(r) < 0) {
            return;                     // the answer to a request that was given up
        }
        _askedAt = System.getTimer();
        _code = code;
        if (code != 200 || !(data instanceof Dictionary) || !(data["points"] instanceof String)) {
            var large = code == Communications.NETWORK_RESPONSE_TOO_LARGE || code == Communications.NETWORK_RESPONSE_OUT_OF_MEMORY;
            if (_blocks.size() > 1 && (large || code == Communications.BLE_QUEUE_FULL)) {
                _most = _blocks.size() - 1;     // fewer at a time; this one comes later
                _blocks.remove(r);
                Maps.lost(r.map, r.number);
                return;
            }
            if (large && r.half < 0) {
                _halves = true;
                askBlock(r);
                return;
            }
            r.tries++;
            if (code != 404 && r.tries < TRIES) {
                askBlock(r);
                return;
            }
            _blocks.remove(r);
            Maps.lost(r.map, r.number);
            _then = 2;                  // the next check asks for the list again
            moreBlocks();
            return;
        }
        Maps.release();
        var bytes = decodeBase64(data["points"] as String);
        data.remove("points");          // free the text before storing
        if (r.half == 0) {
            r.bytes = bytes;
            r.half = 1;
            askBlock(r);
            return;
        }
        if (r.half == 1) {
            r.bytes.addAll(bytes);
            bytes = r.bytes;
        }
        _blocks.remove(r);
        Maps.store(r.map, r.number, bytes);
        _received++;
        if (_received % 5 == 0) {
            Phone.refreshMenu();
        }
        if (_then == 0 && (data["news"] == true || _received % 60 == 0 || Maps.full != _full)) {
            _full = Maps.full;
            _then = 1;                  // a new route, a change of maps, or time to report
        }
        moreBlocks();
    }

    function working() as Boolean {
        return _busy;
    }

    private function fail(d as Dictionary) as Void {
        Phone.forget(d["id"] as Number);
        Phone.tell(status(), 0);
        stop();
    }

    function onDone(code as Number, data as Dictionary or String or Null) as Void {
        stop();
        if (code == 200 && data instanceof Dictionary && data["more"] == true) {
            start();
        }
    }
}

// A block of a map on its way to the watch.
class BlockRequest {
    var map as Number;
    var number as Number;
    var half as Number = -1;            // 0 and 1 for the pieces of a block in two pieces
    var bytes as ByteArray = []b;       // the first piece
    var tries as Number = 0;

    function initialize(id as Number, n as Number) {
        map = id;
        number = n;
    }
}
