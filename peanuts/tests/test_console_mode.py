"""Console mode (dev.peanuts.ui.ConsoleMode): one-tap toggle that transforms Home, System Settings,
Game Page, Theme Page, dialogs, global focus ring, in-game menus and UI sounds into a 1:1 Switch look,
and restores prior Peanuts settings cleanly when toggled off."""
import re
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
APP = REPO / 'android/app/src'
UI = APP / 'main/java/dev/peanuts/ui'
INGAME = APP / 'main/java/dev/peanuts/ingame'
NX = APP / 'main/java/dev/nxnative/android'
PREFS = APP / 'main/java/dev/peanuts/PeanutsPrefs.java'


class ConsoleModeWiring(unittest.TestCase):
    def test_console_mode_helper_api(self):
        cm = (UI / 'ConsoleMode.java').read_text(encoding='utf-8')
        for sym in (
            'public static boolean on(Context c)',
            'public static void toggle(Activity a)',
            'public static void set(Activity a, boolean enable)',
            'public static Drawable focusFrame(Context c)',
            'public static Drawable leftBar(Context c, boolean selected)',
            'public static View hairline(Context c)',
            'public static View verticalHairline(Context c)',
            'public static Drawable hairlineDrawable(Context c)',
            'public static void styleCard(LinearLayout l)',
            'public static void styleListCard(LinearLayout l)',
            'public static void styleRow(LinearLayout row, View tile)',
            'public static void styleButton(View b, PUi.Kind k)',
            'public static void styleChip(TextView t)',
            'public static void styleHeader(LinearLayout h)',
            'public static void restyleTree(View root)',
            'public static View modeButton(Activity a)',
            'public static LinearLayout topStatusBar(Activity a, Runnable onExit)',
            'public static LinearLayout footerBar(Activity a, String[][] hints)',
            'public static void attachFooter(Activity a, FrameLayout frame, View anchor, String[][] hints)',
        ):
            self.assertIn(sym, cm)
        self.assertIn('BottomScreen.restyle()', cm)
        self.assertIn('a.recreate()', cm)
        self.assertIn('Context.RECEIVER_NOT_EXPORTED', cm)

    def test_no_forbidden_punctuation_in_console_mode_strings(self):
        cm = (UI / 'ConsoleMode.java').read_text(encoding='utf-8')
        for s in re.findall(r'"((?:[^"\\]|\\.)*)"', cm):
            for bad in ('—', '–', '·', '•', '...', '…'):
                self.assertNotIn(bad, s, f'forbidden punctuation {bad} in "{s}"')

    def test_prefs_and_cross_process_sync(self):
        prefs = PREFS.read_text(encoding='utf-8')
        self.assertIn('public static boolean consoleUi(Context c)', prefs)
        self.assertIn('public static void syncConsolePanel(Context c)', prefs)
        self.assertIn('.putBoolean("console_ui", consoleUi(c))', prefs)
        self.assertIn('.putBoolean("console_light", "consolelight".equals(theme(c)))', prefs)
        themes = (UI / 'Themes.java').read_text(encoding='utf-8')
        self.assertIn('PeanutsPrefs.syncConsolePanel(c);', themes)
        sounds = (UI / 'Sounds.java').read_text(encoding='utf-8')
        self.assertIn('PeanutsPrefs.consoleUi(c)', sounds)

    def test_home_theme_and_focus_integration(self):
        lib = (UI / 'Library.java').read_text(encoding='utf-8')
        self.assertIn('ConsoleMode.topStatusBar(', lib)
        self.assertIn('ConsoleMode.modeButton(', lib)
        self.assertIn('boolean cm = ConsoleMode.on(a);', lib)
        theme_page = (UI / 'ThemePage.java').read_text(encoding='utf-8')
        self.assertIn('consoleModeRow()', theme_page)
        self.assertIn('"Console mode"', theme_page)
        self.assertIn('ConsoleMode.attachFooter(', theme_page)
        pad = (NX / 'PadFocus.java').read_text(encoding='utf-8')
        self.assertIn('dev.peanuts.ui.ConsoleMode.focusFrame(c)', pad)

    def test_menus_dialogs_and_ingame_integration(self):
        pui = (UI / 'PUi.java').read_text(encoding='utf-8')
        for call in ('ConsoleMode.styleCard', 'ConsoleMode.styleListCard', 'ConsoleMode.styleRow',
                     'ConsoleMode.styleButton', 'ConsoleMode.styleChip', 'ConsoleMode.styleHeader'):
            self.assertIn(call, pui)
        sp = (UI / 'SettingsPage.java').read_text(encoding='utf-8')
        self.assertIn('"System Settings"', sp)
        self.assertIn('ConsoleMode.leftBar(a, on)', sp)
        self.assertIn('ConsoleMode.restyleTree(', sp)
        self.assertIn('ConsoleMode.attachFooter(', sp)
        gp = (UI / 'GamePage.java').read_text(encoding='utf-8')
        self.assertIn('ConsoleMode.restyleTree(', gp)
        self.assertIn('ConsoleMode.attachFooter(', gp)
        sheet = (UI / 'Sheet.java').read_text(encoding='utf-8')
        self.assertIn('ConsoleMode.bottomHairline(', sheet)
        self.assertIn('ConsoleMode.topHairline(', sheet)
        look = (INGAME / 'Look.java').read_text(encoding='utf-8')
        for m in ('console(Context c)', 'consoleLight(Context c)', 'railBlock(Context c)', 'sheet(Context c)', 'accent(Context c)'):
            self.assertIn(m, look)
        for name in ('GameMenu.java', 'Rail.java', 'GameRows.java'):
            self.assertIn('Look.console(', (INGAME / name).read_text(encoding='utf-8'))
        pp = (UI / 'PanelPolish.java').read_text(encoding='utf-8')
        self.assertIn('private static boolean console(', pp)
        self.assertIn('private static boolean consoleLight(', pp)


if __name__ == '__main__':
    unittest.main()
