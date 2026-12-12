package ir.forwardix.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DispatchJob extends JobService {
    private static final int SEND = 781;
    private static final int PERIODIC = 782;
    private static final long PERIOD = 15 * 60 * 1000L;
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private final ConcurrentHashMap<JobParameters, AtomicBoolean> stopped = new ConcurrentHashMap<>();

    static void schedule(Context context) {
        SharedPreferences prefs = Settings.prefs(context);
        if (prefs.getBoolean("paused", true) || !Settings.validToken(prefs.getString("token", ""))) return;
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) return;
        ComponentName service = new ComponentName(context, DispatchJob.class);
        if (scheduler.getPendingJob(PERIODIC) == null) {
            scheduler.schedule(new JobInfo.Builder(PERIODIC, service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(PERIOD).setPersisted(true).build());
        }
        if (scheduler.getPendingJob(SEND) == null) {
            scheduler.schedule(new JobInfo.Builder(SEND, service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setBackoffCriteria(30000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL).setPersisted(true).build());
        }
    }

    @Override public boolean onStartJob(JobParameters params) {
        AtomicBoolean cancelled = new AtomicBoolean();
        stopped.put(params, cancelled);
        IO.execute(() -> {
            boolean retry = false;
            try {
                if (!cancelled.get()) retry = sendPending(cancelled);
            } finally {
                if (stopped.remove(params, cancelled) && !cancelled.get()) {
                    jobFinished(params, retry && params.getJobId() == SEND);
                }
            }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        AtomicBoolean cancelled = stopped.remove(params);
        if (cancelled != null) cancelled.set(true);
        return params.getJobId() == SEND;
    }

    private boolean sendPending(AtomicBoolean cancelled) {
        SharedPreferences prefs = Settings.prefs(this);
        try (DepositStore store = new DepositStore(this)) {
            store.recover();
            try (Cursor rows = store.pending()) {
                int attempted = 0;
                while (!cancelled.get() && rows.moveToNext()) {
                    if (prefs.getBoolean("paused", true)) return false;
                    String token = prefs.getString("token", "");
                    String chat = rows.getString(4);
                    if (chat.isEmpty()) chat = prefs.getString("chat", "");
                    if (!Settings.validToken(token) || !Settings.validChat(chat)) return false;
                    long id = rows.getLong(0);
                    boolean late = System.currentTimeMillis() - rows.getLong(1) >= 120000L;
                    store.state(id, "sending");
                    Bale.Result result = Bale.send(token, chat, rows.getString(late ? 3 : 2));
                    switch (result) {
                        case SENT: store.state(id, "sent"); break;
                        case REJECTED: store.state(id, "rejected"); break;
                        case UNKNOWN: store.state(id, "unknown"); break;
                        case RETRY: store.state(id, "pending"); return true;
                    }
                    attempted++;
                }
                return attempted >= 30;
            }
        }
    }
}
