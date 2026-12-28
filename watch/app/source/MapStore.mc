import Toybox.Application;
import Toybox.Lang;
import Toybox.StringUtil;
import Toybox.WatchUi;

function decodeBase64(text as String) as ByteArray {
    return StringUtil.convertEncodedString(text, {
        :fromRepresentation => StringUtil.REPRESENTATION_STRING_BASE64,
        :toRepresentation => StringUtil.REPRESENTATION_BYTE_ARRAY
    }) as ByteArray;
}

// One map: either built into the app, or received from the phone and kept in the watch's storage.
// The format is described in tools/pack.py.
class MapSource {
    var id as Number;                       // 0 or less for the maps that are built into the app
    var levels as Array<Dictionary>;
    var count as Number = 0;                // number of blocks
    var start0 as Number = 0;               // for a built-in map: number of its first block in the app
    var have as ByteArray?;                 // one bit per block that has arrived; null when complete
    private var _base as Array<Number> = [] as Array<Number>;
    // Maps built into the app keep the first keys of their blocks in pages, because all of them would take too much memory.
    private var _page as Number = -1;       // the page in memory
    private var _keys as Array<Number> = [] as Array<Number>;

    function initialize(number as Number, index as Dictionary) {
        id = number;
        levels = index["levels"] as Array<Dictionary>;
        for (var i = 0; i < levels.size(); i++) {
            _base.add(count);
            count += id > 0 ? (levels[i]["first"] as Array).size() : levels[i]["count"] as Number;
        }
    }

    function cellBits(level as Number) as Number {
        return levels[level]["cell"] as Number;
    }

    // First block of a level; the level after the last gives the number of blocks.
    function start(level as Number) as Number {
        return level < _base.size() ? _base[level] : count;
    }

    function holds(n as Number) as Boolean {
        var h = have;
        return h == null || (h[n >> 3] & (1 << (n & 7))) != 0;
    }

    // Morton key of a cell, or -1 when it lies before the origin of the map.
    function key(level as Number, cx as Number, cy as Number) as Number {
        var x = cx - (levels[level]["ox"] as Number);
        var y = cy - (levels[level]["oy"] as Number);
        if (x < 0 || y < 0 || x > 32767 || y > 32767) {
            return -1;
        }
        if (id <= 0 && (x >= (levels[level]["nx"] as Number) || y >= (levels[level]["ny"] as Number))) {
            return -1;                      // beyond the map
        }
        return spread(x) | (spread(y) << 1);
    }

    private function spread(v as Number) as Number {
        v = (v | (v << 8)) & 0x00FF00FF;
        v = (v | (v << 4)) & 0x0F0F0F0F;
        v = (v | (v << 2)) & 0x33333333;
        return (v | (v << 1)) & 0x55555555;
    }

    // How far the first cell of a detailed block is from a place, in map units.
    function distance(n as Number, x as Number, y as Number) as Number {
        var l = levels[0];
        var k = (l["first"] as Array<Number>)[n];
        var bits = l["cell"] as Number;
        var dx = ((gather(k) + (l["ox"] as Number)) << bits) - x;
        var dy = ((gather(k >> 1) + (l["oy"] as Number)) << bits) - y;
        if (dx < 0) { dx = -dx; }
        if (dy < 0) { dy = -dy; }
        return dx > dy ? dx : dy;
    }

    // A place on the map, for before the GPS fix: its middle block.
    function middle() as Array<Number> {
        var l = levels[0];
        var first = l["first"] as Array<Number>;
        var k = first[first.size() / 2];
        var bits = l["cell"] as Number;
        return [(gather(k) + (l["ox"] as Number)) << bits, (gather(k >> 1) + (l["oy"] as Number)) << bits] as Array<Number>;
    }

    // Every second bit of a number: the opposite of spread().
    private function gather(v as Number) as Number {
        v = v & 0x55555555;
        v = (v | (v >> 1)) & 0x33333333;
        v = (v | (v >> 2)) & 0x0F0F0F0F;
        v = (v | (v >> 4)) & 0x00FF00FF;
        return (v | (v >> 8)) & 0x0000FFFF;
    }

    // The block that would hold a cell, or -1.
    function blockOf(level as Number, key as Number) as Number {
        if (key < 0) {
            return -1;
        }
        if (id > 0) {
            var n = last(levels[level]["first"] as Array<Number>, key);
            return n < 0 ? -1 : _base[level] + n;
        }
        var p = last(levels[level]["tops"] as Array<Number>, key);
        if (p < 0) {
            return -1;
        }
        var page = p + (levels[level]["page"] as Number);
        if (page != _page) {
            _keys = WatchUi.loadResource(mapPage(page)) as Array<Number>;
            _page = page;
        }
        return _base[level] + 64 * p + last(_keys, key);
    }

    // Position of the last key that is not above the given one, or -1.
    private function last(keys as Array<Number>, key as Number) as Number {
        if (key < keys[0]) {
            return -1;
        }
        var lo = 0;
        var hi = keys.size() - 1;
        while (lo < hi) {
            var mid = (lo + hi + 1) / 2;
            if (keys[mid] <= key) { lo = mid; } else { hi = mid - 1; }
        }
        return lo;
    }

    // The block with a place on the map, or -1.
    function blockAt(level as Number, x as Number, y as Number) as Number {
        var bits = cellBits(level);
        return blockOf(level, key(level, x >> bits, y >> bits));
    }

    // The level to draw at a place: the wanted one, or a coarser one while its details are still missing.
    function levelFor(level as Number, x as Number, y as Number) as Number {
        for (var l = level; l < levels.size(); l++) {
            var n = blockAt(l, x, y);
            if (n < 0 || holds(n)) {
                return l;
            }
        }
        return level;
    }
}

// All maps on the watch. Only one block is in memory at a time.
class MapStore {
    var sources as Array<MapSource> = [] as Array<MapSource>;
    var center as Array<Number>?;           // null when no map is built into the app
    var fixed as Array<String> = [] as Array<String>;   // "code|name" of the maps that are built in, for the phone app
    var block as ByteArray = []b;
    private var _loaded as Number = -1;
    private var _source as Number = 1;

    function initialize() {
        var maps = WatchUi.loadResource(Rez.JsonData.MapIndex) as Array<Dictionary>;
        if (maps.size() > 0) {
            center = maps[0]["center"] as Array<Number>;
        }
        for (var i = 0; i < maps.size(); i++) {
            var s = new MapSource(-i, maps[i]);
            s.start0 = maps[i]["start"] as Number;
            sources.add(s);
            if (maps[i]["name"] instanceof String) {
                fixed.add(maps[i]["name"] as String);
            }
        }
    }

    // Offset of a cell in `block`, or -1 when the map has nothing there.
    function find(source as MapSource, level as Number, key as Number) as Number {
        var n = source.blockOf(level, key);
        if (n < 0 || !load(source, n)) {
            return -1;
        }
        var lo = 0;
        var hi = u16(0) - 1;
        while (lo <= hi) {
            var mid = (lo + hi) / 2;
            var at = 2 + mid * 6;
            var k = u16(at) | (u16(at + 2) << 16);
            if (k == key) { return u16(at + 4); }
            if (k < key) { lo = mid + 1; } else { hi = mid - 1; }
        }
        return -1;
    }

    function u16(at as Number) as Number {
        return block[at] | (block[at + 1] << 8);
    }

    function release() as Void {
        block = []b;
        _loaded = -1;
    }

    private function load(source as MapSource, n as Number) as Boolean {
        if (n == _loaded && source.id == _source) {
            return true;
        }
        if (!source.holds(n)) {
            return false;
        }
        _loaded = -1;
        block = []b; // free the old block before the new one is read
        if (source.id <= 0) {
            var i = source.start0 + n;
            var texts = WatchUi.loadResource(mapBlocks(i / 2)) as Array<String>;
            var text = texts[i % 2];
            texts = null;           // frees the other block of the resource before decoding
            block = decodeBase64(text);
        } else {
            var b = Application.Storage.getValue(Maps.blockKey(source.id, n));
            if (!(b instanceof ByteArray)) {
                return false;
            }
            block = b;
        }
        _source = source.id;
        _loaded = n;
        return true;
    }
}
