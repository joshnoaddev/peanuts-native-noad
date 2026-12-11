package dev.nxnative.android;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A game's Export pack… and Import pack… (its Manage sheet), over PackZip. Export writes the game's pack as one stored zip (banana-pack-&lt;id&gt;-&lt;version&gt;.zip)
 * into a folder the user picks; Import takes such a zip, or a pack folder, checks it (its title is this game's, its code fits the game build in the game folder:
 * PackCheck.blocking, a shader library is in it) and puts it into the app's packs/&lt;id&gt; (AppStorage), keeping the pack that was there until the new one is in.
 * The game's card then uses it (a picked pack folder is let go). An older library goes through the usual restamp or shader update at Play. Both refuse while the
 * game runs; Play waits while one works (busy).
 */
final class PackUi {
    static final int PICK_EXPORT = 40, PICK_IMPORT_ZIP = 41, PICK_IMPORT_DIR = 42, PICK_MOVE = 43;
    private static final Set<String> busy = new HashSet<>();
    private static Game pending;

    private PackUi() {}

    /** Whether an export or import of this game's pack is working (MainActivity.launch waits) */
    static synchronized boolean busy(String titleId) { return busy.contains(titleId); }

    private static synchronized boolean take(String titleId) { return busy.add(titleId); }

    private static synchronized void give(String titleId) { busy.remove(titleId); }

    private static boolean ready(MainActivity a, Game g) {
        if (a.needAccess()) return false;
        if (busy(g.titleId)) { a.error("Another operation on " + g.name + "'s pack is still working."); return false; }
        if (SaveUi.gameRunning(a, g)) { a.error(g.name + " is running: stop it first (its in-game panel › Stop the game)."); return false; }
        return true;
    }

    static void exportPick(MainActivity a, Game g) {
        if (!ready(a, g)) return;
        try {
            Pack.read(new File(g.packDir));
        } catch (IOException e) {
            a.error("There is no pack to export: " + e.getMessage());
            return;
        }
        pending = g;
        a.pickFolder(PICK_EXPORT, "Pick the folder for the pack's .zip");
    }

    static boolean localPack(Context c, Game g) {
        File source = new File(g.packDir);
        File owned = new File(SaveStore.canon(AppStorage.packs(c)), g.titleId);
        return g.titleId.matches("[0-9A-F]{16}") && owned.getPath().equals(SaveStore.canon(source))
                && new File(source, "pack.tsv").isFile();
    }

    static void movePick(MainActivity a, Game g) {
        if (!ready(a, g) || !localPack(a, g)) return;
        pending = g;
        a.pickFolder(PICK_MOVE, "Pick a shared folder for this pack");
    }

    static void importPick(MainActivity a, Game g) {
        if (!ready(a, g)) return;
        new dev.peanuts.ui.Sheet(a).setTitle("Import " + g.name + "'s pack from…")
                .setItems(new String[] {"A .zip file (made by Export pack…)", "A pack folder (with pack.tsv and shaders/)"}, (d, w) -> {
                    pending = g;
                    if (w == 1) { a.pickFolder(PICK_IMPORT_DIR, "Pick the pack folder (the one with pack.tsv and shaders/)"); return; }
                    dev.peanuts.ui.Toasts.makeText(a, "Pick the pack's .zip file", Toast.LENGTH_LONG).show();
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));
                    a.startActivityForResult(i, PICK_IMPORT_ZIP);
                })
                .setNegativeButton("Cancel", null).show();
    }

    /**
     * adb, test app only (peanuts-docs/development/android/TESTING.md "Packs in app storage"): am start -n dev.nxnative.android/.MainActivity --es pack_title &lt;title ID&gt;
     * [--es pack_game &lt;game folder or .nup&gt;] (--es pack_export &lt;folder&gt; | --es pack_import &lt;.zip or pack folder&gt;) runs Export pack… / Import pack…
     * of the listed game of that title (the entry of that game path, else the first) without the pickers, with the same checks and dialogs
     */
    static void fromIntent(MainActivity a, Intent i) {
        String id = i.getStringExtra("pack_title"), gp = i.getStringExtra("pack_game"), ex = i.getStringExtra("pack_export"), im = i.getStringExtra("pack_import");
        if (id == null || ex == null && im == null) return;
        for (Game g : Game.load(a)) {
            if (!g.titleId.equals(id) || gp != null && !g.gameDir.equals(gp)) continue;
            if (ex != null) exportRun(a, g, new File(ex));
            else importRun(a, g, new File(im));
            return;
        }
        a.error("No game of " + id + " in the list.");
    }

    /** MainActivity.onActivityResult, before a folder's path is read: the .zip picked for Import pack… */
    static boolean documentResult(MainActivity a, int request, Uri doc) {
        if (request != PICK_IMPORT_ZIP) return false;
        Game g = pending;
        pending = null;
        if (g == null) return true;
        String p = PathUtil.documentToPath(doc);
        if (p == null) { a.error("That file is not on this phone's storage by a path the app can read (" + doc + "). Pick it from the phone's storage (☰ › the phone's name), not from Recent or Downloads."); return true; }
        importRun(a, g, new File(p));
        return true;
    }

    /** MainActivity.onActivityResult: the folder picked for Export pack… or Import pack… */
    static boolean activityResult(MainActivity a, int request, File dir) {
        if (request != PICK_EXPORT && request != PICK_IMPORT_DIR && request != PICK_MOVE) return false;
        Game g = pending;
        pending = null;
        if (g == null) return true;
        if (request == PICK_EXPORT) exportRun(a, g, dir);
        else if (request == PICK_MOVE) moveRun(a, g, dir);
        else importRun(a, g, dir);
        return true;
    }

    private static void moveRun(MainActivity a, Game g, File dir) {
        if (!ready(a, g)) return;
        Context app = a.getApplicationContext();
        run(a, g, "Moving " + g.name + "'s pack…", () -> {
            File source = new File(g.packDir).getCanonicalFile();
            File parent = dir.getCanonicalFile();
            File volume = PackFind.volumeRoot(parent);
            if (volume == null || SaveStore.inside(parent, new File(volume, "Android")))
                throw new IOException("pick a shared folder such as Documents or a folder on an SD card");
            checkMove(a, app, g, source);
            Pack pack = Pack.read(source);
            if (!g.titleId.equals(pack.titleId) || pack.simulated)
                throw new IOException("this folder does not contain a playable pack for this game");
            String problem = PackCheck.blocking(app, pack, new File(g.gameDir));
            if (problem != null) throw new IOException(problem);
            File shared = PackZip.copyForMove(source, parent, g.titleId);

            // The copy is usable independently if the app stops before either preference is saved.
            File retired = new File(source.getParentFile(), "." + g.titleId + "-moved-" + UUID.randomUUID());
            synchronized (Game.class) {
                List<Game> games = checkMove(a, app, g, source);
                for (int i = 0; i < games.size(); i++) {
                    Game item = games.get(i);
                    if (item.titleId.equals(g.titleId))
                        games.set(i, new Game(item.titleId, item.name, item.gameDir, shared.getPath(), item.used));
                }
                if (!Prefs.folderChecked(app, "pack_" + g.titleId, shared.getPath()) || !Game.saveChecked(app, games))
                    throw new IOException("the shared copy is in " + shared + ", but the app could not save its new location. The original is still in place");
                // Detach the old directory before deleting it. A new pack at the old path is never deleted.
                if (!source.renameTo(retired)) return new File[] {shared, source};
            }
            SaveStore.deleteTree(retired);
            return new File[] {shared, retired.exists() ? retired : null};
        }, (result, error) -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            if (error != null) {
                a.error("The pack move did not finish: " + error);
                return;
            }
            File[] paths = (File[]) result;
            a.refresh();
            String note = "In the other Peanuts app, use its pack folder picker and select this folder.\n\n" + paths[0];
            if (paths[1] != null) note += "\n\nThe old copy could not be removed from " + paths[1];
            new dev.peanuts.ui.Sheet(a).setTitle("Pack moved to shared storage").setMessage(note)
                    .setPositiveButton("OK", null).show();
        });
    }

    private static List<Game> checkMove(MainActivity a, Context app, Game g, File source) throws IOException {
        if (!localPack(app, g)) throw new IOException("the app's local pack is no longer available");
        if (SaveUi.gameRunning(app, g) || Ondevice.busy(a) || dev.peanuts.build.BuildPipeline.queueing()
                || dev.peanuts.build.ModBuildPipeline.running() != 0)
            throw new IOException("stop the game and finish or cancel active builds before moving the pack");
        File remembered = Job.remembered(app);
        if (remembered != null && remembered.isFile()) {
            Job job = Job.read(remembered);
            if (SaveStore.same(job.pack(), source) && !"done".equals(job.state()))
                throw new IOException("finish or forget the Prepare job that writes to this pack");
        }
        List<Game> games = Game.load(app);
        boolean found = false;
        for (Game item : games) {
            if (!item.titleId.equals(g.titleId)) continue;
            if (!SaveStore.same(new File(item.packDir), source)) throw new IOException("a library entry uses another pack for this title");
            found |= item.gameDir.equals(g.gameDir);
        }
        if (!found) throw new IOException("this game is no longer in the library");
        return games;
    }

    private static long size(File f) {
        if (!f.isDirectory()) return f.length();
        long n = 0;
        File[] l = f.listFiles();
        if (l != null) for (File x : l) n += size(x);
        return n;
    }

    private static void exportRun(MainActivity a, Game g, File dir) {
        if (!ready(a, g)) return;
        File pack = new File(g.packDir);
        run(a, g, "Exporting " + g.name + "'s pack…", () -> {
            long need = size(pack);
            if (dir.isDirectory() && dir.getUsableSpace() < need + (64L << 20))
                throw new IOException("the zip needs " + SaveStore.size(need) + ", and " + dir + " has " + SaveStore.size(dir.getUsableSpace()) + " free");
            return PackZip.export(pack, dir);
        }, (r, err) -> {
            if (err != null) { a.error("No pack was exported: " + err + "\n\nThe pack in " + pack + " was only read."); return; }
            File z = (File) r;
            new dev.peanuts.ui.Sheet(a).setTitle("Pack exported").setMessage(z + "\n\n" + SaveStore.size(z.length()) + ", checked against the pack file by file. Import pack… on another "
                    + "phone (or after a new install) puts it back.").setPositiveButton("OK", null).show();
        });
    }

    private static void importRun(MainActivity a, Game g, File source) {
        if (!ready(a, g)) return;
        File packs = AppStorage.packs(a), target = AppStorage.pack(a, g.titleId);
        run(a, g, "Importing " + g.name + "'s pack…", () -> {
            long need = size(source);
            if (packs.getParentFile() != null && packs.getParentFile().getUsableSpace() < need + (256L << 20))
                throw new IOException("the pack needs " + SaveStore.size(need) + ", and the app's storage has " + SaveStore.size(packs.getParentFile().getUsableSpace()) + " free");
            File remembered = Job.remembered(a);
            if (remembered != null && remembered.isFile()) {
                Job j = Job.read(remembered);
                if (SaveStore.same(j.pack(), target) && !"done".equals(j.state()))
                    throw new IOException("a Prepare job of this game writes to " + target + " (" + j.statusText(false) + "): let it finish, or forget it in its ⋯ Manage, first");
            }
            Pack p = PackZip.stage(source, packs, g.titleId);
            try {
                String bad = PackCheck.blocking(a, p, new File(g.gameDir));
                if (bad != null) throw new IOException(bad);
                if (SaveUi.gameRunning(a, g)) throw new IOException(g.name + " was started meanwhile");
                PackZip.swapIn(p.dir, target);
            } finally {
                if (p.dir.exists()) SaveStore.deleteTree(p.dir);
            }
            return target;
        }, (r, err) -> {
            if (err != null) {
                int cut = err.indexOf("\n\n");   // a build check's sentence, then the build IDs
                Ui.explain(a, "Pack not imported", PrepareText.capital(cut > 0 ? err.substring(0, cut) : err) + (err.endsWith(".") ? "" : ".") + " Nothing was changed.",
                        (cut > 0 ? err.substring(cut + 2) + "\n" : "") + "Pack folder: " + target).setPositiveButton("OK", null).show();
                return;
            }
            String old = Folders.pickedPack(a, g.titleId);
            Folders.pickedPack(a, g.titleId, null);   // the card plays the imported pack; a picked folder would win over it at the next Add game
            if (old != null && old.equals(Prefs.folder(a, "pack"))) Prefs.folder(a, "pack", null);
            Folders.setPack(a, g.titleId, target);
            String lp = Pack.libraryProblem(target, g.titleId);
            String shaders = lp == null ? "It has this app's shader library (" + BuildConfig.NX_DMSH_VK_CHAIN + "): ready to play."
                    : Pack.playableLibrary(target, g.titleId) != null || Pack.legacyLibrary(target, g.titleId) != null
                    ? "Its shaders are of an older version: the game plays with them while the app updates them, as after an app update." : lp + " The game's card offers what fixes it.";
            Ui.explain(a, "Pack imported", shaders, "Pack folder: " + target + (old != null ? "\nThe pack folder picked before (" + old + ") is kept as it was; the game now uses this one." : ""))
                    .setPositiveButton("OK", null).show();
        });
    }

    interface Work { Object run() throws IOException; }
    interface Done { void done(Object result, String error); }

    private static void run(MainActivity a, Game g, String wait, Work work, Done done) {
        if (!take(g.titleId)) return;
        AlertDialog w = new dev.peanuts.ui.Sheet(a).setMessage(wait).setCancelable(false).show();
        new Thread(() -> {
            String err = null;
            Object r = null;
            try { r = work.run(); } catch (IOException | RuntimeException e) { err = e.getMessage(); }
            String fe = err;
            Object fr = r;
            a.runOnUiThread(() -> {
                give(g.titleId);
                w.dismiss();
                done.done(fr, fe);
            });
        }, "nx-pack-zip").start();
    }
}
