import Toybox.Lang;
import Toybox.WatchUi;

// One GPX route, prepared by tools/gpx.py or the phone app (tools/gpx.py describes the point format).
class Route {
    private static var _serials as Number = 0;
    var data as ByteArray;          // the packed points
    var left as Number;
    var top as Number;
    var scale as Number;
    var step as Number;             // bytes per point: 10, or 6 without heights
    var unit as Number;             // metres per unit of distance
    var serial as Number;
    var count as Number;
    var length as Number;
    var climbs as Array<Number>;    // start m, end m, gain m, average %, steepest %, ...
    var turns as Array<Number>;     // distance m, angle in degrees (right is positive), ...

    // d describes the route; bytes are its points, and then the forks for the map (see Guide.mc).
    function initialize(d as Dictionary, bytes as ByteArray) {
        data = bytes;
        left = d["x0"] as Number;
        top = d["y0"] as Number;
        scale = d["s"] as Number;
        unit = d["u"] as Number;
        step = d["w"] instanceof Number ? d["w"] as Number : 10;
        length = d["length"] as Number;
        climbs = d["climbs"] instanceof Array ? d["climbs"] as Array<Number> : [] as Array<Number>;
        turns = d["turns"] instanceof Array ? d["turns"] as Array<Number> : [] as Array<Number>;
        count = d["n"] instanceof Number ? d["n"] as Number : data.size() / step;
        _serials++;
        serial = _serials;
    }

    // A route that was built into the app.
    static function builtIn(id as ResourceId) as Route {
        var d = WatchUi.loadResource(id) as Dictionary;
        var text = d["points"] as String;
        d.remove("points");
        return new Route(d, decodeBase64(text));
    }

    function x(i as Number) as Number {
        i *= step;
        return left + (data[i] | (data[i + 1] << 8)) * scale;
    }

    function y(i as Number) as Number {
        i *= step;
        return top + (data[i + 2] | (data[i + 3] << 8)) * scale;
    }

    // Distance from the start in metres.
    function at(i as Number) as Number {
        i *= step;
        return (data[i + 4] | (data[i + 5] << 8)) * unit;
    }

    // Only for routes with heights, as is climbed().
    function height(i as Number) as Number {
        i *= step;
        var h = data[i + 6] | (data[i + 7] << 8);
        return h > 32767 ? h - 65536 : h;
    }

    // Climb from the start in metres.
    function climbed(i as Number) as Number {
        i *= step;
        return data[i + 8] | (data[i + 9] << 8);
    }
}
