package app.mrcool.extension.smartlauncher;

import android.app.Activity;
import android.content.Context;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;

import static app.mrcool.extension.smartlauncher.Launcher034.*;

/** Calls the same repository and placement routines as build 034's drawer and drop targets. */
final class DrawerRepository {
    private final Object drawer;
    private final Object home;
    private final Class<?> continuation = type("zi2");
    final List<App> apps = new ArrayList<>();
    final List<App> folders = new ArrayList<>();

    static final class App {
        final Object row;
        final int id;
        final String label, category;
        final Integer parent;
        final String pkg;
        final int profile;

        App(Object item, boolean folder) throws ReflectiveOperationException {
            row = item;
            id = (int) get(item, "j");
            category = (String) get(item, "c");
            parent = (Integer) get(item, "p");
            Object model = folder ? null : field(item, "d");
            pkg = folder ? null : (String) field(model, "a");
            profile = folder ? -1 : (int) field(model, "c");
            String name = (String) get(item, "n");
            label = !name.isEmpty() ? name : folder ? "Folder" : pkg;
        }
    }

    DrawerRepository(Object home) throws ReflectiveOperationException {
        this.home = home;
        drawer = field(type("nr3"), "a");
        // w() filters inactive and hidden rows. Unlike a grid position, j() is
        // stable across sort changes and distinguishes multiple activities.
        List<?> items = (List<?>) await(drawer, "w", new Class<?>[]{continuation}, (Object) null);
        for (Object row : items) {
            if (type("y90").isInstance(row)) apps.add(new App(row, false));
            if (type("zu4").isInstance(row)) folders.add(new App(row, true));
        }
        apps.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        folders.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
    }

    List<String[]> categories() throws ReflectiveOperationException {
        List<String[]> result = new ArrayList<>();
        Object dao = field(type("nr3"), "c");
        List<?> categories = (List<?>) await(dao, "d", new Class<?>[]{continuation}, (Object) null);
        for (Object category : categories) {
            if (!(boolean) field(category, "c")) continue;
            Object display = await(drawer, "V", new Class<?>[]{type("fn1"), continuation}, category, null);
            result.add(new String[]{(String) field(display, "a"), (String) field(display, "b")});
        }
        return result;
    }

    static void checkUnlocked(Context context) {
        Object locked = context.getSharedPreferences(context.getPackageName(), Context.MODE_PRIVATE)
                .getAll().get("PreventChanges");
        if (Boolean.parseBoolean(String.valueOf(locked))) {
            throw new IllegalStateException("Unlock Home screen editing first.");
        }
    }

    private static ArrayList<Object> rows(List<App> apps) {
        ArrayList<Object> rows = new ArrayList<>();
        for (App app : apps) rows.add(app.row);
        return rows;
    }

    void hide(List<App> apps) throws ReflectiveOperationException {
        // The visibility coroutine accepts "visible" and writes its inverse to hidden.
        run(create("rw0", new Class<?>[]{List.class, boolean.class, type("yi2")}, rows(apps), false, null));
    }

    void move(List<App> apps, Integer folder) throws ReflectiveOperationException {
        await(type("nr3"), "J", new Class<?>[]{AbstractList.class, Integer.class, Integer.class, continuation},
                rows(apps), folder, null, null);
    }

    void newFolder(List<App> apps, String name) throws ReflectiveOperationException {
        int id = (int) await(drawer, "G", new Class<?>[]{int.class, continuation, String.class, String.class},
                -1, null, apps.get(0).category, name);
        if (id <= 0) throw new IllegalStateException("Could not create the folder.");
        move(apps, id);
    }

    void categorize(Context context, List<App> apps, String id) throws ReflectiveOperationException {
        for (App app : apps) {
            checkUnlocked(context);
            boolean moved = (boolean) await(drawer, "k",
                    new Class<?>[]{int.class, continuation, String.class}, app.id, null, id);
            if (!moved) throw new IllegalStateException("Category change stopped at " + app.label + ".");
            if (app.parent != null) move(java.util.Collections.singletonList(app), null);
        }
    }

    // Snapshot the current page on the UI thread. Reserve every vacancy in a
    // separate native occupancy grid before adding the first icon.
    static List<Object> placements(Activity activity, int count) throws ReflectiveOperationException {
        // Panel 10 owns both the regular pager (J) and the dock (K).
        Object panel = call(get(activity, "B"), "l", new Class<?>[]{int.class}, 10);
        Object page = panel == null ? null : get(field(field(panel, "b"), "J"), "u");
        if (page == null) throw new IllegalStateException("Open the desired Home page first.");
        Object metrics = type("ginlemon.flower.cellLayout.CellLayout").getField("a").get(page);
        return reserve(get(page, "m"), metrics, count);
    }

    static List<Object> reserve(Object state, Object metrics, int count) throws ReflectiveOperationException {
        int screen = (int) field(state, "a");
        int config = (int) field(state, "b");
        Object grid = create("yb5", new Class<?>[]{int.class, int.class}, field(metrics, "a"), field(metrics, "b"));
        Class<?> span = type("zn1");
        Class<?>[] mark = {span, boolean.class};
        for (Object occupied : (List<?>) field(state, "d")) {
            if ((int) field(occupied, "a") == screen) call(grid, "e", mark, field(occupied, "c"), true);
        }
        // hc5.d only holds the drag hints. hc5.e is the active page adapter's
        // list of icons and widgets, including items outside an edit session.
        for (Object item : (List<?>) field(state, "e")) {
            call(grid, "e", mark, get(item, "b"), true);
        }
        List<Object> slots = new ArrayList<>();
        float[] xy = new float[2];
        for (int i = 0; i < count; i++) {
            if (!(boolean) call(grid, "a", new Class<?>[]{int.class, int.class, float[].class}, 1, 1, xy)) {
                throw new IllegalStateException("Not enough space on this Home page. Select fewer apps.");
            }
            Object cell = create("zn1", new Class<?>[]{float.class, float.class, int.class, int.class},
                    xy[0], xy[1], 1, 1);
            call(grid, "e", mark, cell, true);
            slots.add(create("z39", new Class<?>[]{int.class, int.class, span, int.class}, screen, config, cell, 1));
        }
        return slots;
    }

    void addToHome(Context context, List<App> apps, List<Object> slots) throws ReflectiveOperationException {
        Class<?>[] insert = {type("ginlemon.library.models.AppModel"), String.class,
                int.class, type("e49"), continuation};
        for (int i = 0; i < apps.size(); i++) {
            checkUnlocked(context);
            App app = apps.get(i);
            Object result = await(home, "t", insert, field(app.row, "d"), app.label, 7, slots.get(i), null);
            if (((Number) result).intValue() <= 0) throw new IllegalStateException("Could not add " + app.label + ".");
        }
    }
}
