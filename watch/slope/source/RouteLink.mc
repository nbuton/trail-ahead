import Toybox.Application;
import Toybox.Communications;
import Toybox.Lang;
import Toybox.StringUtil;
import Toybox.System;
import Toybox.WatchUi;

function decodeBase64(text as String) as ByteArray {
    return StringUtil.convertEncodedString(text, {
        :fromRepresentation => StringUtil.REPRESENTATION_STRING_BASE64,
        :toRepresentation => StringUtil.REPRESENTATION_BYTE_ARRAY
    }) as ByteArray;
}

// Keeps the one route that the phone app has chosen for this field. The phone answers on the phone itself, at a local address.
// Storage: "about" describes the route, "part0", "part1", ... are its points. "about" is written last, so a route that broke off
// on its way is never shown.
class RouteLink {
    const URLS = ["http://127.0.0.1:22223", "http://localhost:22223"] as Array<String>;    // tried in turn until one answers
    const PAUSE = 15;                   // seconds between checks
    const RUNNING = 60;                 // and during an activity
    const CHECKS = 40;                  // and how many before the start
    const NO_ANSWER = 45;               // seconds after which a request counts as lost
    const TRIES = 4;

    var changes as Number = 1;          // goes up when another route must be shown
    var progress as Number = -1;        // percent while a route arrives
    private var _seconds as Number = PAUSE - 5;
    private var _checks as Number = 0;
    private var _failed as Number = 0;
    private var _url as Number = 0;
    private var _busy as Boolean = false;
    private var _askedAt as Number = 0;
    private var _about as Dictionary?;
    private var _part as Number = 0;
    private var _tries as Number = 0;
    private var _running as Boolean = false;

    function load() as Route? {
        var d = Application.Storage.getValue("about");
        if (!(d instanceof Dictionary)) {
            return null;
        }
        var bytes = []b;
        for (var i = 0; i < (d["parts"] as Number); i++) {
            var p = Application.Storage.getValue("part" + i);
            if (!(p instanceof ByteArray)) {
                return null;
            }
            bytes.addAll(p);
        }
        return new Route(d as Dictionary, bytes);
    }

    // Called once a second.
    function tick(running as Boolean) as Void {
        _running = running;
        if (_busy) {
            if (System.getTimer() - _askedAt > NO_ANSWER * 1000) {
                Communications.cancelAllRequests();
                stop(false);
            }
            return;
        }
        _seconds++;
        if (_seconds < (running ? (_failed >= 3 ? 5 * RUNNING : RUNNING) : PAUSE) || (!running && _checks >= CHECKS)) {
            return;
        }
        _seconds = 0;
        if (System.getDeviceSettings().phoneConnected) {
            _checks++;
            _busy = true;
            _tries = 0;
            ask("/route", {}, :onRoute);
        }
    }

    private function stop(answered as Boolean) as Void {
        _busy = false;
        progress = -1;
        _failed = answered ? 0 : _failed + 1;
        if (!answered) {
            _url = (_url + 1) % URLS.size();
        }
    }

    private function ask(path as String, params as Dictionary, answer as Symbol) as Void {
        params["app"] = WatchUi.loadResource(Rez.Strings.AppKey);
        params["f"] = 1;
        _askedAt = System.getTimer();
        Communications.makeWebRequest(URLS[_url] + path, params as Dictionary<Object, Object>, {
            :method => Communications.HTTP_REQUEST_METHOD_GET,
            :responseType => Communications.HTTP_RESPONSE_CONTENT_TYPE_JSON
        }, method(answer) as Method(code as Number, data as Dictionary or String or Null) as Void);
    }

    function onRoute(code as Number, data as Dictionary or String or Null) as Void {
        if (!_busy) {
            return;                     // the answer to a request that was given up
        }
        if (code != 200 || !(data instanceof Dictionary)) {
            stop(false);
            return;
        }
        if (data["parts"] instanceof Number) {
            _about = data;
            _part = 0;
            next();
            return;
        }
        var ids = data["routes"];
        var d = Application.Storage.getValue("about");
        if (ids instanceof Array && !_running && d instanceof Dictionary && ids.indexOf(d["id"]) < 0) {
            Application.Storage.deleteValue("about");       // no longer meant for this field
            changes++;
        }
        stop(true);
    }

    private function next() as Void {
        var d = _about as Dictionary;
        progress = 100 * _part / (d["parts"] as Number);
        ask("/part", {"id" => d["id"], "i" => _part}, :onPart);
    }

    function onPart(code as Number, data as Dictionary or String or Null) as Void {
        if (!_busy) {
            return;
        }
        var d = _about as Dictionary;
        if (code != 200 || !(data instanceof Dictionary) || !(data["points"] instanceof String)) {
            _tries++;
            if (_tries >= TRIES) {
                stop(false);
            } else {
                next();
            }
            return;
        }
        try {
            if (_part == 0) {
                Application.Storage.deleteValue("about");
            }
            Application.Storage.setValue("part" + _part, decodeBase64(data["points"] as String));
            _part++;
            if (_part < (d["parts"] as Number)) {
                next();
                return;
            }
            Application.Storage.setValue("about", d as Dictionary<Application.Storage.KeyType, Application.Storage.ValueType>);
        } catch (e) {
            stop(false);                // the watch's memory is full
            return;
        }
        changes++;
        ask("/done", {"id" => d["id"]}, :onDone);
    }

    function onDone(code as Number, data as Dictionary or String or Null) as Void {
        stop(code == 200);
    }
}
