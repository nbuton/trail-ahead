import Toybox.Application;
import Toybox.Lang;
import Toybox.WatchUi;

class MapFieldApp extends Application.AppBase {
    function initialize() {
        AppBase.initialize();
        Settings.load();
    }

    function getInitialView() as [Views] or [Views, InputDelegates] {
        var f = new MapField();
        return [f, new MapDelegate(f)];
    }

    function getSettingsView() as [Views] or [Views, InputDelegates] or Null {
        return [Settings.menu(), new SettingsDelegate()];
    }
}

// Taps on the map reach the field through this delegate.
class MapDelegate extends WatchUi.InputDelegate {
    private var _field as MapField;

    function initialize(field as MapField) {
        InputDelegate.initialize();
        _field = field;
    }

    function onTap(event as ClickEvent) as Boolean {
        return _field.tapped(event.getCoordinates()[0]);
    }
}
