import Toybox.Lang;
import Toybox.WatchUi;

// Reads the compressed features of one map cell, one at a time. The format is described in tools/codec.py.
class Unpacker {
    const BITS = 11;
    const END = 31;
    const ZERO = 262144;        // added to steps so that they are never negative

    var kind as Number = -1;
    // The points of the feature are points[from] up to points[from + count - 1]: x << 9 | y; 0..510 spans the cell. One
    // array holds all features that are still needed, because an array for each of them would take far more memory.
    var points as Array<Number>;
    var count as Number = 0;
    var at as Number = 0;                                   // next byte; after the last feature, the first label

    // Per group of kinds an entry for every possible next 11 bits: (512 * x + y + ZERO) << 4 | code length for a step
    // with its own code, or -(bits of x << 8 | bits of y << 4 | code length).
    private var _tables as Array<Array<Number> > = [] as Array<Array<Number> >;
    private var _bits as Number = 0;    // bits read from the block and not used yet, in the lowest _n bits
    private var _n as Number = 0;

    private var _room as Number;

    function initialize(room as Number) {
        _room = room;
        points = [] as Array<Number>;
    }

    // Gives the memory of the points back until start() is called: 12 KB, which reading a block of the map may need.
    function pause() as Void {
        points = [] as Array<Number>;
    }

    // Prepares one table per call, because that is all a call has time for. Returns true when nothing was left to do.
    function ready() as Boolean {
        if (_tables.size() == 3) {
            return true;
        }
        var b = decodeBase64((WatchUi.loadResource(Rez.JsonData.Steps) as Array<String>)[_tables.size()]);
        var t = new [1 << BITS] as Array<Number>;
        var to = 0;
        var s = 2 * BITS;
        for (var length = 1; length <= BITS; length++) {
            var n = b[2 * length - 2] | (b[2 * length - 1] << 8);
            var span = 1 << (BITS - length);
            for (var i = 0; i < n; i++) {
                var x = b[s];
                var v = x >= 240 ? -(((x - 240) << 8) | (b[s + 1] << 4) | length)
                    : (((x - 128) * 512 + b[s + 1] - 128 + ZERO) << 4) | length;
                s += 2;
                for (var end = to + span; to < end; to++) {
                    t[to] = v;
                }
            }
        }
        _tables.add(t);
        return false;
    }

    function start(offset as Number) as Void {
        if (points.size() == 0) {
            points = new [_room] as Array<Number>;
        }
        at = offset;
        kind = -1;
        _bits = 0;
        _n = 0;
    }

    // Reads the next feature into kind and points, starting at `from`; there must be room for 255 points. Returns false
    // after the last one.
    function next(b as ByteArray, from as Number) as Boolean {
        var bits = _bits;
        var n = _n;
        var p = at;
        while (n < 25) { bits = (bits << 8) | b[p]; p++; n += 8; }
        n--;
        if (((bits >> n) & 1) == 0) {
            n -= 5;
            kind = (bits >> n) & 31;
            if (kind == END) {
                at = p - n / 8;         // whole bytes that were read too early
                return false;
            }
        }
        n -= 3;
        var c = (bits >> n) & 7;
        n -= c;
        var end = from + (1 << c) + ((bits >> n) & ((1 << c) - 1));
        while (n < 25) { bits = (bits << 8) | b[p]; p++; n += 8; }
        n -= 18;
        var last = (bits >> n) & 0x3FFFF;
        var pts = points;
        pts[from] = last;
        var table = _tables[kind < 8 ? 0 : (kind < 10 ? 1 : 2)];
        for (var i = from + 1; i < end; i++) {
            while (n < 25) { bits = (bits << 8) | b[p]; p++; n += 8; }
            var s = table[(bits >> (n - 11)) & 2047];
            if (s >= 0) {
                n -= s & 15;
                last += (s >> 4) - ZERO;
                pts[i] = last;
                continue;
            }
            s = -s;
            n -= s & 15;
            while (n < 18) { bits = (bits << 8) | b[p]; p++; n += 8; }
            var u = s >> 8;
            if (u > 0) {
                n -= u;
                u--;
                u = (1 << u) | ((bits >> (n + 1)) & ((1 << u) - 1));
                last += ((bits >> n) & 1) == 0 ? u * 512 : -u * 512;
            }
            u = (s >> 4) & 15;
            if (u > 0) {
                n -= u;
                u--;
                u = (1 << u) | ((bits >> (n + 1)) & ((1 << u) - 1));
                last += ((bits >> n) & 1) == 0 ? u : -u;
            }
            pts[i] = last;
        }
        count = end - from;
        _bits = bits;
        _n = n;
        at = p;
        return true;
    }
}
