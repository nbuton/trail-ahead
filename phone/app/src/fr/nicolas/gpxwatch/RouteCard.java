package fr.nicolas.gpxwatch;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One route in the list: a short line, and its details while it is open. */
final class RouteCard extends LinearLayout {
    interface Actions {
        void toggle(RouteCard card);
        void use(Library.Entry e);
        void again(Library.Entry e);
        void changed();
        void zone(Library.Entry e);
        void rename(Library.Entry e);
        void remove(Library.Entry e);
    }

    final Library.Entry route;
    private final Library library;
    private final Actions actions;
    private final Track track;
    private final TextView state;
    private final ImageView arrow;
    private final LinearLayout head;
    private LinearLayout detail;                    // made when it is opened for the first time
    private TextView mapState, slopeState;
    private View again;

    RouteCard(Context c, Library.Entry e, Library library, Actions actions) {
        super(c);
        route = e;
        this.library = library;
        this.actions = actions;
        track = new Track(e);
        setOrientation(VERTICAL);
        setBackground(Ui.shape(c, R.color.card, 20));
        head = Ui.row(c);
        head.setPadding(dp(12), dp(12), dp(10), dp(12));
        head.setBackground(Ui.touchable(c, 0, 20));
        head.addView(new ShapeView(c, track), new LayoutParams(dp(56), dp(56)));
        LinearLayout words = Ui.column(c);
        words.setPadding(dp(14), 0, dp(6), 0);
        TextView name = Ui.text(c, e.name, 17, R.color.ink, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(name);
        words.addView(Ui.text(c, c.getString(R.string.summary, MapActivity.km(e.length), e.up), 14, R.color.quiet, false));
        state = Ui.text(c, "", 13, R.color.accent, true);
        words.addView(state);
        head.addView(words, Ui.share());
        arrow = Ui.icon(c, R.drawable.ic_expand, R.color.quiet);
        head.addView(arrow, new LayoutParams(dp(32), dp(48)));
        head.setOnClickListener(v -> actions.toggle(this));
        Ui.role(head);
        addView(head);
        update();
    }

    boolean isOpen() {
        return detail != null && detail.getVisibility() == VISIBLE;
    }

    void setOpen(boolean open, boolean moving) {
        if (open && detail == null) {
            detail = detail();
            addView(detail);
        } else if (detail != null) {
            detail.setVisibility(open ? VISIBLE : GONE);
        }
        head.setContentDescription(getContext().getString(open ? R.string.opened : R.string.closed, route.name));
        arrow.animate().rotation(open ? 180 : 0).setDuration(moving ? 180 : 0);
        update();
    }

    private boolean active() {
        return library.active() == route.id;
    }

    /** Shows how far the watch has got; nothing else changes, so that no switch disappears under a finger. */
    void update() {
        Context c = getContext();
        boolean active = active(), slopeKnown = library.knows(false);
        state.setVisibility(active ? VISIBLE : GONE);
        if (active) {
            boolean done = !route.sentTo.isEmpty() && (!route.map || library.there(route, true)) && (!route.slope || !slopeKnown || library.there(route, false));
            boolean none = !route.map && !route.slope, going = library.removing(route, true) || library.removing(route, false);
            state.setText(none ? c.getString(going ? R.string.removing : R.string.notthere) : done ? c.getString(R.string.sent) : waiting());
            state.setTextColor(c.getColor(none ? R.color.quiet : done ? R.color.accent : R.color.wait));
        }
        if (mapState != null) {
            describe(mapState, true);
            describe(slopeState, false);
            again.setVisibility(route.sentTo.isEmpty() ? GONE : VISIBLE);
        }
    }

    private String waiting() {
        return route.progress > 0 && route.progress < 100 ? getContext().getString(R.string.sending, route.progress) : getContext().getString(R.string.waiting);
    }

    private void describe(TextView t, boolean map) {
        Context c = getContext();
        boolean wanted = map ? route.map : route.slope, there = library.there(route, map);
        t.setText(!wanted ? c.getString(library.removing(route, map) ? R.string.removing : R.string.notthere) : there ? c.getString(R.string.sent)
                : !map && !library.knows(false) ? c.getString(R.string.nofield) : waiting());
        t.setTextColor(c.getColor(wanted && there ? R.color.accent : R.color.quiet));
    }

    private LinearLayout detail() {
        Context c = getContext();
        LinearLayout l = Ui.column(c);
        l.setPadding(dp(12), 0, dp(12), dp(8));
        View.OnClickListener large = v -> MapActivity.open(c, route.id);
        MapView map = new MapView(c, route, track, false);
        Ui.roundCorners(map, 16);
        map.setOnClickListener(large);
        l.addView(map, new LayoutParams(-1, dp(230)));
        ProfileView profile = new ProfileView(c, track);
        profile.setOnClickListener(large);
        LayoutParams p = new LayoutParams(-1, dp(96));
        p.topMargin = dp(8);
        l.addView(profile, p);

        LinearLayout facts = Ui.row(c);
        facts.addView(fact("" + route.climbs, R.string.climbs), Ui.share());
        facts.addView(fact("" + route.turns, R.string.turns), Ui.share());
        facts.addView(fact(Math.round(track.low) + " m", R.string.lowest), Ui.share());
        facts.addView(fact(Math.round(track.high) + " m", R.string.highest), Ui.share());
        l.addView(facts, Ui.below(c, 8));

        if (active()) {
            LinearLayout title = Ui.row(c);
            title.addView(Ui.text(c, c.getString(R.string.screens), 14, R.color.quiet, true), Ui.share());
            again = Ui.text(c, c.getString(R.string.again), 14, R.color.accent, true);
            again.setPadding(dp(12), dp(10), dp(8), dp(10));
            again.setBackground(Ui.touchable(c, 0, 14));
            again.setOnClickListener(v -> actions.again(route));
            Ui.role(again);
            title.addView(again);
            title.setMinimumHeight(dp(40));
            l.addView(title, Ui.below(c, 8));
            LinearLayout both = Ui.row(c);
            both.setBaselineAligned(false);
            mapState = Ui.text(c, "", 13, R.color.quiet, false);
            slopeState = Ui.text(c, "", 13, R.color.quiet, false);
            both.addView(screen(true, mapState), new LayoutParams(0, -1, 1));
            LayoutParams second = new LayoutParams(0, -1, 1);
            second.leftMargin = dp(8);
            both.addView(screen(false, slopeState), second);
            l.addView(both);
        } else {
            l.addView(Ui.button(c, R.drawable.ic_watch, R.string.use, true, v -> actions.use(route)), Ui.below(c, 14));
        }

        LinearLayout row = Ui.row(c);
        row.addView(Ui.action(c, R.drawable.ic_enlarge, R.string.enlarge, large), Ui.share());
        row.addView(Ui.action(c, R.drawable.ic_zone, R.string.zonehere, v -> actions.zone(route)), Ui.share());
        row.addView(Ui.action(c, R.drawable.ic_edit, R.string.rename, v -> actions.rename(route)), Ui.share());
        row.addView(Ui.action(c, R.drawable.ic_delete, R.string.remove, v -> actions.remove(route)), Ui.share());
        l.addView(row, Ui.below(c, 8));
        return l;
    }

    private View fact(String value, int label) {
        LinearLayout l = Ui.column(getContext());
        l.setGravity(android.view.Gravity.CENTER);
        l.addView(Ui.text(getContext(), value, 17, R.color.ink, true), new LayoutParams(-2, -2));
        l.addView(Ui.text(getContext(), getContext().getString(label), 12.5f, R.color.quiet, false), new LayoutParams(-2, -2));
        return l;
    }

    /** The switch for one of the two screens on the watch, and whether the route is there. */
    private View screen(boolean map, TextView words) {
        Context c = getContext();
        LinearLayout box = Ui.column(c);
        box.setBackground(Ui.shape(c, R.color.soft, 14));
        box.setPadding(dp(8), dp(2), dp(8), dp(10));
        CheckBox on = new CheckBox(c);
        on.setText(map ? R.string.onmap : R.string.onslope);
        on.setTextColor(c.getColor(R.color.ink));
        on.setTextSize(16);
        on.setMinHeight(dp(44));
        on.setChecked(map ? route.map : route.slope);
        on.setOnCheckedChangeListener((CompoundButton v, boolean checked) -> {
            library.setFor(route.id, map ? checked : route.map, map ? route.slope : checked);
            actions.changed();
        });
        box.addView(on, new LayoutParams(-1, -2));
        words.setPadding(dp(8), 0, dp(4), 0);
        box.addView(words);
        return box;
    }

    private int dp(int v) {
        return Ui.dp(getContext(), v);
    }
}
