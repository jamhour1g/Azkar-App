import type St from 'gi://St';

// GNOME Shell 51 declarations omit the three panel boxes.
declare module '@girs/gnome-shell/ui/panel' {
    interface Panel {
        readonly _leftBox: St.BoxLayout;
        readonly _centerBox: St.BoxLayout;
        readonly _rightBox: St.BoxLayout;
    }
}
