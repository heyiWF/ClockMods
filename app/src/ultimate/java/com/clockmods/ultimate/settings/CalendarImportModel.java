package com.clockmods.ultimate.settings;
import android.app.Application;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import com.clockmods.R;
import com.clockmods.calendar.imports.UserCalendarStore;
import com.clockmods.calendar.imports.CalendarImportException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Retains calendar-file operations and feedback across configuration changes. */
public final class CalendarImportModel extends AndroidViewModel {
    public static final class Result {
        public final int message; public final String name;
        Result(int message, String name) { this.message = message; this.name = name; }
    }

    public final MutableLiveData<Integer> state = new MutableLiveData<>(0);
    public volatile boolean busy;
    public volatile List<Result> results = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    public CalendarImportModel(Application application) { super(application); }
    public void importFiles(List<Uri> uris) {
        if (busy) return; busy = true; results = new ArrayList<>(); state.setValue(1);
        worker.execute(() -> {
            List<Result> next = new ArrayList<>();
            for (Uri uri : uris) {
                try {
                    UserCalendarStore.Source file = UserCalendarStore.get(getApplication()).importUri(uri);
                    next.add(new Result(R.string.calendar_import_success, file.name));
                } catch (Exception e) {
                    String reason = e instanceof CalendarImportException ? ((CalendarImportException)e).reason : "invalid";
                    int message = reason.equals("duplicate") ? R.string.calendar_import_duplicate
                            : reason.equals("empty") ? R.string.calendar_import_no_events
                            : reason.equals("unsupported") ? R.string.calendar_import_unsupported
                            : reason.equals("timezone") ? R.string.calendar_import_timezone
                            : reason.equals("limit") ? R.string.calendar_import_limit : R.string.calendar_import_invalid;
                    next.add(new Result(message, ""));
                }
            }
            results = next; busy = false; state.postValue(2);
        });
    }
    public void importLink(String link) { importLink(link, false); }
    public void importLink(String link, boolean sync) {
        if (busy) return; busy = true; results = new ArrayList<>(); state.setValue(1);
        worker.execute(() -> {
            List<Result> next = new ArrayList<>();
            try {
                UserCalendarStore.Source file = com.clockmods.calendar.imports.CalendarLink.importFrom(
                        UserCalendarStore.get(getApplication()), link, sync);
                next.add(new Result(R.string.calendar_import_success, file.name));
            } catch (Exception failure) {
                String reason = failure instanceof CalendarImportException ? ((CalendarImportException) failure).reason : "network";
                int message;
                switch (reason) {
                    case "url": message = R.string.calendar_import_url_invalid; break;
                    case "network": message = R.string.calendar_import_network; break;
                    case "duplicate": message = R.string.calendar_import_duplicate; break;
                    case "empty": message = R.string.calendar_import_no_events; break;
                    case "limit": message = R.string.calendar_import_limit; break;
                    case "timezone": message = R.string.calendar_import_timezone; break;
                    case "unsupported": message = R.string.calendar_import_unsupported; break;
                    default: message = R.string.calendar_import_invalid;
                }
                next.add(new Result(message, ""));
            }
            results = next; busy = false; state.postValue(2);
        });
    }
    public void setSyncEnabled(String id, boolean enabled) {
        updateSource(id, enabled, true);
    }

    public void setEnabled(String id, boolean enabled) {
        updateSource(id, enabled, false);
    }

    private final java.util.Map<String, Boolean> pendingEnabled = new java.util.HashMap<>();
    private final java.util.Map<String, Boolean> pendingSync = new java.util.HashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int pendingWrites;

    boolean enabled(UserCalendarStore.Source source) {
        return pendingEnabled.getOrDefault(source.id, source.enabled);
    }

    boolean syncEnabled(UserCalendarStore.Source source) {
        return pendingSync.getOrDefault(source.id, source.syncEnabled);
    }

    private void updateSource(String id, boolean enabled, boolean sync) {
        if (busy) return;
        (sync ? pendingSync : pendingEnabled).put(id, enabled);
        pendingWrites++;
        state.setValue(1);
        worker.execute(() -> {
            boolean saved;
            try {
                UserCalendarStore store = UserCalendarStore.get(getApplication());
                if (sync) store.setSyncEnabled(id, enabled);
                else store.setEnabled(id, enabled);
                saved = true;
            } catch (Exception failure) { saved = false; }
            final boolean success = saved;
            mainHandler.post(() -> {
                if (!success) results = java.util.Collections.singletonList(new Result(R.string.calendar_sync_failed, ""));
                if (--pendingWrites == 0) {
                    pendingSync.clear();
                    pendingEnabled.clear();
                }
                state.setValue(2);
            });
        });
    }
    public void syncNow(String id) {
        if (busy) return; busy=true; state.setValue(1);
        worker.execute(() -> {
            List<Result> next=new ArrayList<>();
            UserCalendarStore store=UserCalendarStore.get(getApplication());
            UserCalendarStore.Source source = store.files().stream().filter(file -> file.id.equals(id))
                    .findFirst().orElse(null);
            if (source != null && source.enabled && source.syncEnabled) {
                try {
                    store.synchronize(source);
                    next.add(new Result(R.string.calendar_sync_success, ""));
                } catch (Exception failure) {
                    try { store.syncFailed(source); } catch (Exception ignored) { }
                    next.add(new Result(R.string.calendar_sync_failed, ""));
                }
            }
            results=next;busy=false;state.postValue(2);
        });
    }
    public void delete(String id) {
        if (busy) return; busy = true; state.setValue(1);
        worker.execute(() -> {
            boolean deleted;
            try { deleted = UserCalendarStore.get(getApplication()).delete(id); }
            catch (Exception failure) { deleted = false; }
            List<Result> next = new ArrayList<>();
            next.add(new Result(deleted ? R.string.calendar_import_deleted : R.string.calendar_import_delete_failed, ""));
            results = next; busy = false; state.postValue(2);
        });
    }
    @Override protected void onCleared() { worker.shutdown(); }
}
