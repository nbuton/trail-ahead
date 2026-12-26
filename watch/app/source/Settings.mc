import Toybox.Application;
import Toybox.Lang;
import Toybox.WatchUi;

// Choices made in the settings menu on the watch.
module Settings {
    enum { THEME_AUTO, THEME_DAY, THEME_NIGHT }

    var theme as Number = THEME_AUTO;
    var headingUp as Boolean = true;
    var length as Number = 1;           // index in LENGTHS
    var showMap as Boolean = true;      // off saves battery; the route is still followed
    var alerts as Boolean = true;
    var autoZoom as Boolean = true;     // a larger map where several paths lie close together
    var places as Boolean = false;      // whether this watch tells where it was tapped
    var zoom as Number = 2;
    var route as Number = 0;            // index in the routes from the phone and then routeIds(), or -1 for none
    var changes as Number = 0;          // goes up when another route must be shown

    const LENGTHS = [50, 100, 150] as Array<Number>;    // the map is turned to the direction over these last metres

    const THEME_NAMES = [Rez.Strings.Auto, Rez.Strings.Day, Rez.Strings.Night] as Array<ResourceId>;

    function load() as Void {
        theme = number("theme", THEME_AUTO);
        headingUp = number("headingUp", 1) == 1;
        length = number("length", 1);
        if (length < 0 || length >= LENGTHS.size()) { length = 1; }
        showMap = number("showMap", 1) == 1;
        alerts = number("alerts", 1) == 1;
        places = number("places", 0) == 1;
        autoZoom = number("autoZoom", 1) == 1;
        zoom = number("zoom", 2);
        if (zoom < 0 || zoom >= MapStyle.ZOOMS.size()) { zoom = 2; }
        Phone.load();
        if (number("routes", 0) == ROUTES_VERSION) {
            route = number("route", FIRST_ROUTE);
        } else {
            route = FIRST_ROUTE;        // other routes were installed
            if (route >= 0) { route += Phone.routes.size(); }
            save("routes", ROUTES_VERSION);
            save("route", route);
        }
        if (route >= routeCount()) { route = routeCount() - 1; }
    }

    function routeCount() as Number {
        return Phone.routes.size() + routeIds().size();
    }

    function selectRoute(i as Number) as Void {
        route = i;
        changes++;
        save("route", i);
    }

    // The selected route, or null for none.
    function loadRoute() as Route? {
        var n = Phone.routes.size();
        if (route < 0 || route >= routeCount()) {
            return null;
        }
        return route < n ? Phone.route(route) : Route.builtIn(routeIds()[route - n]);
    }

    function number(key as String, other as Number) as Number {
        var v = Application.Storage.getValue(key);
        return v instanceof Number ? v : other;
    }

    function save(key as String, value as Number) as Void {
        try {
            Application.Storage.setValue(key, value);
        } catch (e) {
            // the watch's memory is full: the choice holds until the activity is closed
        }
    }

    function routeName() as String {
        if (route < 0) {
            return WatchUi.loadResource(Rez.Strings.None) as String;
        }
        var n = Phone.routes.size();
        return route < n ? Phone.routes[route][1] as String : routeNames()[route - n];
    }

    var _zooms as Array<WatchUi.MenuItem> = [] as Array<WatchUi.MenuItem>;     // the two zoom items of the open menu

    // The zoom comes first: with the touchscreen off, this menu is the only way to change it.
    function menu() as Menu2 {
        var m = new WatchUi.Menu2({:title => Rez.Strings.AppName});
        Phone.menuItems = [
            new WatchUi.MenuItem(Rez.Strings.Route, routeName(), "route", null),
            new WatchUi.MenuItem(Rez.Strings.Phone, Phone.status(), "phone", null)
        ] as Array<WatchUi.MenuItem>;
        _zooms = [
            new WatchUi.MenuItem(Rez.Strings.ZoomIn, zoomName(), "zoomIn", null),
            new WatchUi.MenuItem(Rez.Strings.ZoomOut, zoomName(), "zoomOut", null)
        ] as Array<WatchUi.MenuItem>;
        m.addItem(_zooms[0]);
        m.addItem(_zooms[1]);
        m.addItem(Phone.menuItems[0]);
        m.addItem(Phone.menuItems[1]);
        m.addItem(new WatchUi.ToggleMenuItem(Rez.Strings.ShowMap, null, "showMap", showMap, null));
        m.addItem(new WatchUi.ToggleMenuItem(Rez.Strings.HeadingUp, null, "headingUp", headingUp, null));
        m.addItem(new WatchUi.MenuItem(Rez.Strings.Direction, lengthName(), "length", null));
        m.addItem(new WatchUi.ToggleMenuItem(Rez.Strings.AutoZoom, null, "autoZoom", autoZoom, null));
        m.addItem(new WatchUi.MenuItem(Rez.Strings.Colors, THEME_NAMES[theme], "theme", null));
        m.addItem(new WatchUi.ToggleMenuItem(Rez.Strings.Alerts, null, "alerts", alerts, null));
        return m;
    }

    function lengthName() as String {
        return Lang.format(WatchUi.loadResource(Rez.Strings.LastMetres) as String, [LENGTHS[length]]);
    }

    function zoomBy(steps as Number) as Void {
        var z = zoom + steps;
        if (z < 0 || z >= MapStyle.ZOOMS.size()) {
            return;
        }
        zoom = z;
        save("zoom", z);
        for (var i = 0; i < _zooms.size(); i++) {
            _zooms[i].setSubLabel(zoomName());
        }
    }

    // Width of the map on the screen, roughly, at 49 degrees north.
    function zoomName() as String {
        return ["300 m", "600 m", "1.2 km", "2.4 km", "5 km", "10 km"][zoom];
    }
}

class SettingsDelegate extends WatchUi.Menu2InputDelegate {
    function initialize() {
        Menu2InputDelegate.initialize();
    }

    function onSelect(item as MenuItem) as Void {
        var id = item.getId() as String;
        if (id.equals("route")) {
            Settings.selectRoute(Settings.route + 1 >= Settings.routeCount() ? -1 : Settings.route + 1);
            item.setSubLabel(Settings.routeName());
        } else if (id.equals("phone")) {
            Phone.check();
            Phone.refreshMenu();
        } else if (id.equals("theme")) {
            Settings.theme = (Settings.theme + 1) % 3;
            Settings.save(id, Settings.theme);
            item.setSubLabel(Settings.THEME_NAMES[Settings.theme]);
        } else if (id.equals("length")) {
            Settings.length = (Settings.length + 1) % Settings.LENGTHS.size();
            Settings.save(id, Settings.length);
            item.setSubLabel(Settings.lengthName());
        } else if (id.equals("zoomIn")) {
            Settings.zoomBy(-1);
        } else if (id.equals("zoomOut")) {
            Settings.zoomBy(1);
        } else if (item instanceof WatchUi.ToggleMenuItem) {
            var on = item.isEnabled();
            if (id.equals("alerts")) {
                Settings.alerts = on;
            } else if (id.equals("autoZoom")) {
                Settings.autoZoom = on;
            } else if (id.equals("showMap")) {
                Settings.showMap = on;
            } else {
                Settings.headingUp = on;
            }
            Settings.save(id, on ? 1 : 0);
        }
    }
}
