import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Math;
import Toybox.System;

// Drawing that depends on the shape of the watch. Texts follow the round edge where the watch can bend them; elsewhere they are
// straight, and as close to the edge as they fit.
module Paint {
    const CENTER = Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER;
    const LABEL = 0xAAAAAA;
    var _bent as FontType?;             // the font for bent texts
    var _asked as Boolean = false;

    function round() as Boolean {
        return System.getDeviceSettings().screenShape == System.SCREEN_SHAPE_ROUND;
    }

    function bent(dc as Dc) as FontType? {
        if (!_asked) {
            _asked = true;
            if (round() && dc has :drawRadialText && Graphics has :getVectorFont) {
                _bent = Graphics.getVectorFont({:face => ["RobotoCondensedBold", "RobotoCondensedRegular", "RobotoRegular"], :size => dc.getWidth() * 0.077});
            }
        }
        return _bent;
    }

    // A text at the upper edge, or at the lower one above the gauge. A shorter one may follow it, for watches that can't bend it.
    function edge(dc as Dc, texts as Array<String>, upper as Boolean, color as Number) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        var font = bent(dc);
        if (font != null) {
            var radius = w * (upper ? 0.44 : 0.425);
            dc.drawRadialText(w / 2, h / 2, font as VectorFont, texts[0], CENTER, upper ? 90 : 270, radius,
                upper ? Graphics.RADIAL_TEXT_DIRECTION_CLOCKWISE : Graphics.RADIAL_TEXT_DIRECTION_COUNTER_CLOCKWISE);
            return;
        }
        var tall = dc.getFontHeight(Graphics.FONT_XTINY) * 0.8;     // of the letters
        var y = straight(dc, texts[0], upper);
        var i = 0;
        while (upper && i < texts.size() - 1 && y + tall > h * 0.165) {
            i++;                        // too low: it would touch what is below
            y = straight(dc, texts[i], upper);
        }
        y += tall / 2;
        dc.drawText(w / 2, upper ? y : h - y, Graphics.FONT_XTINY, texts[i], CENTER);
    }

    // How far from the edge of the screen a straight text must be to fit, and to stay clear of the gauge.
    function straight(dc as Dc, text as String, upper as Boolean) as Float {
        var h = dc.getHeight();
        var least = h * (upper ? 0.05 : 0.07);
        if (!round()) {
            return least;
        }
        var gap = upper ? 0 : h / 20;
        var half = dc.getTextWidthInPixels(text, Graphics.FONT_XTINY) / 2.0 + 4;
        var r = h / 2.0 - gap;
        var from = gap + (half < r ? r - Math.sqrt(r * r - half * half) : r);
        return (from < least ? least : from).toFloat();
    }

    // A bar along the lower edge that fills up from left to right, with a text.
    function gauge(dc as Dc, part as Float, text as String) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        part = part < 0 ? 0.0 : (part > 1 ? 1.0 : part);
        var pen = w / 40;
        dc.setPenWidth(pen);
        dc.setColor(0x555555, Graphics.COLOR_TRANSPARENT);
        if (round()) {
            var radius = w / 2 - pen;
            dc.drawArc(w / 2, h / 2, radius, Graphics.ARC_COUNTER_CLOCKWISE, 220, 320);
            if (part >= 0.01) {
                dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
                dc.drawArc(w / 2, h / 2, radius, Graphics.ARC_COUNTER_CLOCKWISE, 220, 220 + 100 * part);
            }
        } else {
            dc.fillRectangle(w * 0.1, h * 0.95, w * 0.8, pen);
            dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
            dc.fillRectangle(w * 0.1, h * 0.95, w * 0.8 * part, pen);
        }
        edge(dc, [text] as Array<String>, false, Graphics.COLOR_WHITE);
    }

    // One line in the middle: the first of the texts, from long to short, that fits, in the larger font if possible.
    function line(dc as Dc, y as Numeric, texts as Array<String>, color as Number) as Void {
        var room = dc.getWidth() * (round() ? 0.79 : 0.95);
        var i = 0;
        while (i < texts.size() - 1 && dc.getTextWidthInPixels(texts[i], Graphics.FONT_XTINY) > room) { i++; }
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        dc.drawText(dc.getWidth() / 2, y, dc.getTextWidthInPixels(texts[i], Graphics.FONT_TINY) > room ? Graphics.FONT_XTINY : Graphics.FONT_TINY,
            texts[i], CENTER);
    }

    // A number with a small grey unit on the same baseline, and how wide that is.
    function value(dc as Dc, x as Numeric, y as Numeric, font as FontDefinition, number as String, unit as String, color as Number) as Void {
        dc.setColor(color, Graphics.COLOR_TRANSPARENT);
        dc.drawText(x, y, font, number, Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
        if (unit.length() > 0) {
            var base = y - dc.getFontHeight(font) / 2 + Graphics.getFontAscent(font);
            dc.setColor(LABEL, Graphics.COLOR_TRANSPARENT);
            dc.drawText(x + dc.getTextWidthInPixels(number, font) + dc.getWidth() / 80, base - Graphics.getFontAscent(Graphics.FONT_XTINY),
                Graphics.FONT_XTINY, unit, Graphics.TEXT_JUSTIFY_LEFT);
        }
    }

    function width(dc as Dc, font as FontDefinition, number as String, unit as String) as Numeric {
        return dc.getTextWidthInPixels(number, font) + (unit.length() > 0 ? dc.getWidth() / 80 + dc.getTextWidthInPixels(unit, Graphics.FONT_XTINY) : 0);
    }

    // Half as bright, for the area under a line.
    function dark(color as Number) as Number {
        return ((color >> 16 & 0xFF) / 2) << 16 | ((color >> 8 & 0xFF) / 2) << 8 | (color & 0xFF) / 2;
    }
}
