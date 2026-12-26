// Runs inside gpx.studio, opened by StudioActivity. The site hands over a file as a download; this keeps the file so that the app can take it.
(function () {
    if (window.gpxwatch) { return; }
    const blobs = new Map(), create = URL.createObjectURL.bind(URL);
    URL.createObjectURL = function (o) {
        const url = create(o);
        if (o instanceof Blob && /gpx|zip|octet|xml/.test(o.type || 'octet')) { blobs.clear(); blobs.set(url, o); }
        return url;
    };
    const wait = ms => new Promise(r => setTimeout(r, ms));
    const key = shift => document.body.dispatchEvent(new KeyboardEvent('keydown', { key: 's', ctrlKey: true, shiftKey: shift, bubbles: true, cancelable: true }));
    const dialog = () => document.querySelector('[role=dialog][data-state=open]') || document.querySelector('[role=dialog]');
    window.gpxwatch = {
        // The download with this address began: gives its content to the app.
        async take(url) {
            const b = blobs.get(url);
            if (!b) { gpxwatchApp.failed(); return; }
            const r = new FileReader();
            r.onload = () => gpxwatchApp.file(String(r.result).split(',')[1] || '');
            r.onerror = () => gpxwatchApp.failed();
            r.readAsDataURL(b);
        },
        // Opens the site's own export dialog, for the selected route or else for all, and presses its download button.
        async send() {
            if (document.activeElement && document.activeElement !== document.body) { document.activeElement.blur(); }
            if (!dialog()) { key(false); await wait(400); }
            if (!dialog()) { key(true); await wait(400); }
            const d = dialog();
            if (!d) { gpxwatchApp.nothing(); return; }
            const icon = d.querySelector('svg.lucide-download');
            const button = icon && icon.closest('button');
            if (button) { button.click(); }     // otherwise the dialog stays open for the runner's own tap
        }
    };
})();
