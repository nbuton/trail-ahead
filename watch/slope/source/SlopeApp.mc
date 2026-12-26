import Toybox.Application;
import Toybox.Lang;
import Toybox.WatchUi;

// The slope on a route from the phone app: the whole route, and the climb that is near or under way.
class SlopeApp extends Application.AppBase {
    function initialize() {
        AppBase.initialize();
        Settings.load();
    }

    function getInitialView() as [Views] or [Views, InputDelegates] {
        var field = new SlopeField();
        return [field, new SlopeTouch(field)];
    }

    function getSettingsView() as [Views] or [Views, InputDelegates] or Null {
        var m = new WatchUi.Menu2({:title => Rez.Strings.AppName});
        m.addItem(new WatchUi.MenuItem(Rez.Strings.View, Settings.VIEWS[Settings.view], "view", null));
        m.addItem(new WatchUi.ToggleMenuItem(Rez.Strings.Alerts, null, "alerts", Settings.alerts, null));
        return [m, new SlopeMenu()];
    }
}

// A tap shows the other view for a moment. Nothing depends on it, and a tap by accident undoes itself.
class SlopeTouch extends WatchUi.InputDelegate {
    private var _field as SlopeField;

    function initialize(field as SlopeField) {
        InputDelegate.initialize();
        _field = field;
    }

    function onTap(event as ClickEvent) as Boolean {
        _field.tapped();
        return true;
    }
}

class SlopeMenu extends WatchUi.Menu2InputDelegate {
    function initialize() {
        Menu2InputDelegate.initialize();
    }

    function onSelect(item as MenuItem) as Void {
        if (item instanceof ToggleMenuItem) {
            Settings.alerts = item.isEnabled();
            Application.Storage.setValue("alerts", Settings.alerts);
        } else {
            Settings.choose((Settings.view + 1) % 3);
            item.setSubLabel(Settings.VIEWS[Settings.view]);
        }
    }
}

// The name is the one that the shared navigator looks for.
module Settings {
    enum { AUTO, WHOLE, CLIMB }     // the view: chosen by the field itself, always the route, or always the climb
    const VIEWS = [Rez.Strings.Auto, Rez.Strings.Whole, Rez.Strings.Climb] as Array<ResourceId>;
    var view as Number = AUTO;
    var alerts as Boolean = true;

    function load() as Void {
        var v = Application.Storage.getValue("alerts");
        alerts = !(v instanceof Boolean) || v;
        v = Application.Storage.getValue("view");
        view = v instanceof Number ? v : AUTO;
    }

    function choose(v as Number) as Void {
        view = v;
        Application.Storage.setValue("view", v);
    }
}
