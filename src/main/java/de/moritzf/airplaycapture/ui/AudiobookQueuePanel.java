package de.moritzf.airplaycapture.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.moritzf.airplaycapture.recording.AudiobookJobs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Persistent list of audiobook conversions: what is queued, what is running and how far it is,
 * and where the finished file can be downloaded. Finished entries stay until they are dismissed,
 * so the answer to "where did my audiobook go?" is always on screen.
 */
final class AudiobookQueuePanel extends Div {

    /** Called when the user asks to show a finished book in the library. */
    interface Reveal {
        void showInLibrary(AudiobookJobs.Job job);

        void changed();

        /** Opens the conversion dialog again for the recordings of a failed or cancelled job. */
        void retry(AudiobookJobs.Job job);
    }

    enum Result {
        CURRENT,
        REPLACED,
        UNAVAILABLE,
        REMOVED,
    }

    private Map<String, Result> results = Map.of();
    private Consumer<AudiobookJobs.Job> updateProgress;
    private final AudiobookJobs jobs;
    private final Reveal reveal;
    private final Div list = new Div();
    private final Span summary = new Span();
    private final Button clear = new Button("Clear finished");
    private final Button toggle = new Button();
    private String signature = "";
    /** The user's choice for this visit; {@code null} follows {@link #expandedByDefault}. */
    private Boolean userExpanded;

    AudiobookQueuePanel(AudiobookJobs jobs, Reveal reveal) {
        this.jobs = jobs;
        this.reveal = reveal;

        addClassName("queue-card");
        setVisible(false);

        Div head = new Div();
        head.addClassName("queue-head");
        Span icon = new Span();
        icon.addClassName("queue-icon");
        icon.getElement().appendChild(VaadinIcon.CLOUD_DOWNLOAD.create().getElement());
        Span title = new Span("Audiobook conversions");
        title.addClassName("queue-title");
        summary.addClassName("queue-summary");
        summary.getElement().setAttribute("aria-live", "polite");
        clear.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY_INLINE);
        clear.addClassName("queue-clear");
        clear
            .getElement()
            .setAttribute(
                "title",
                "Remove finished conversions from this list. Files in the library are kept."
            );
        clear.addClickListener(event -> {
            jobs.clearFinished();
            reveal.changed();
        });
        toggle.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        toggle.addClassName("queue-toggle");
        toggle.addClickListener(event -> {
            userExpanded = !expanded(jobs.jobs());
            signature = "";
            refresh();
        });
        head.add(icon, title, summary, clear, toggle);

        list.addClassName("queue-list");
        list.getElement().setAttribute("role", "list");
        add(head, list);
    }

    void refresh(Map<String, Result> results) {
        this.results = results;
        refresh();
    }

    private Result result(AudiobookJobs.Job job) {
        return job.resultTrackId == null
            ? Result.REMOVED
            : results.getOrDefault(job.resultTrackId, Result.REMOVED);
    }

    private void refresh() {
        List<AudiobookJobs.Job> all = inQueueOrder(jobs.jobs());
        String next = signature(all);
        setVisible(!all.isEmpty());
        if (next.equals(signature)) {
            // The serial queue has at most one running job, always the first row.
            if (updateProgress != null) {
                updateProgress.accept(all.getFirst());
            }
            return;
        }
        signature = next;
        boolean expanded = expanded(all);
        summary.setText(summary(all));
        clear.setVisible(expanded && all.stream().anyMatch(job -> !job.active()));
        toggle.setIcon(
            expanded ? VaadinIcon.CHEVRON_UP.create() : VaadinIcon.CHEVRON_DOWN.create()
        );
        String toggleLabel = expanded ? "Hide conversions" : "Show conversions";
        toggle.getElement().setAttribute("aria-label", toggleLabel);
        toggle.getElement().setAttribute("title", toggleLabel);
        toggle.getElement().setAttribute("aria-expanded", String.valueOf(expanded));
        list.setVisible(expanded);
        getElement().getClassList().set("collapsed", !expanded);
        list.removeAll();
        updateProgress = null;
        if (!expanded) {
            return;
        }
        long finished = all
            .stream()
            .filter(job -> !job.active())
            .count();
        int shown = 0;
        for (AudiobookJobs.Job job : all) {
            if (!job.active() && shown >= VISIBLE_FINISHED) {
                continue;
            }
            if (!job.active()) {
                shown++;
            }
            list.add(row(job));
        }
        if (finished > VISIBLE_FINISHED) {
            long hidden = finished - VISIBLE_FINISHED;
            Span more = new Span(
                hidden +
                    " older " +
                    (hidden == 1 ? "conversion" : "conversions") +
                    " hidden. Clearing this list never deletes files."
            );
            more.addClassName("queue-more");
            list.add(more);
        }
    }

    /**
     * The order things happen in: the running conversion, then the waiting ones as they will
     * start, then finished ones with the newest first.
     */
    private static List<AudiobookJobs.Job> inQueueOrder(List<AudiobookJobs.Job> jobs) {
        List<AudiobookJobs.Job> ordered = new ArrayList<>(jobs);
        ordered.sort(
            Comparator.comparingInt(AudiobookQueuePanel::rank).thenComparing((a, b) ->
                a.active()
                    ? Long.compare(a.createdAtEpochMs, b.createdAtEpochMs)
                    : Long.compare(b.finishedAtEpochMs, a.finishedAtEpochMs)
            )
        );
        return ordered;
    }

    private static int rank(AudiobookJobs.Job job) {
        return switch (job.status()) {
            case RUNNING -> 0;
            case QUEUED -> 1;
            default -> 2;
        };
    }

    /**
     * Running conversions and fresh results stay open; a history that is more than a day old
     * folds into its summary line so it does not push the library down on every visit.
     */
    private boolean expanded(List<AudiobookJobs.Job> all) {
        return userExpanded != null ? userExpanded : expandedByDefault(all);
    }

    private static boolean expandedByDefault(List<AudiobookJobs.Job> all) {
        long recent = System.currentTimeMillis() - FRESH_RESULT_MS;
        return all.stream().anyMatch(job -> job.active() || job.finishedAtEpochMs >= recent);
    }

    private String signature(List<AudiobookJobs.Job> all) {
        StringBuilder builder = new StringBuilder();
        builder.append(expanded(all)).append(';');
        for (AudiobookJobs.Job job : all) {
            builder
                .append(job.id)
                .append('|')
                .append(job.state)
                .append('|')
                .append(job.status() == AudiobookJobs.State.RUNNING ? "" : job.step)
                .append('|')
                .append(job.resultTrackId)
                .append('|')
                .append(result(job))
                .append('|')
                .append(job.error)
                .append(';');
        }
        return builder.toString();
    }

    private String summary(List<AudiobookJobs.Job> all) {
        List<Result> finished = all
            .stream()
            .filter(job -> job.status() == AudiobookJobs.State.DONE)
            .map(this::result)
            .toList();
        long ready = finished
            .stream()
            .filter(r -> r == Result.CURRENT)
            .count();
        long replaced = finished
            .stream()
            .filter(r -> r == Result.REPLACED)
            .count();
        long unavailable = finished.size() - ready - replaced;
        return join(
            count(all, AudiobookJobs.State.RUNNING, "converting"),
            count(all, AudiobookJobs.State.QUEUED, "waiting"),
            ready == 0 ? "" : ready + " ready",
            replaced == 0 ? "" : replaced + " replaced",
            unavailable == 0 ? "" : unavailable + " unavailable",
            count(all, AudiobookJobs.State.FAILED, "failed"),
            count(all, AudiobookJobs.State.CANCELLED, "cancelled")
        );
    }

    private static String count(
        List<AudiobookJobs.Job> all,
        AudiobookJobs.State state,
        String label
    ) {
        long count = all
            .stream()
            .filter(job -> job.status() == state)
            .count();
        return count == 0 ? "" : count + " " + label;
    }

    private Div row(AudiobookJobs.Job job) {
        Div row = new Div();
        row.setId(jobAnchor(job.id));
        row.addClassName("queue-row");
        if (System.currentTimeMillis() - job.createdAtEpochMs < FRESH_MS) {
            row.addClassName("queue-fresh");
        }
        row.addClassName("queue-" + job.status().name().toLowerCase(Locale.ROOT));
        row.getElement().setAttribute("role", "listitem");

        Div body = new Div();
        body.addClassName("queue-body");

        Div titleLine = new Div();
        titleLine.addClassName("queue-title-line");
        Span title = new Span(job.title);
        title.addClassName("queue-book");
        titleLine.add(title);
        Result result = result(job);
        boolean replaced = result == Result.REPLACED;
        boolean missing =
            job.status() == AudiobookJobs.State.DONE &&
            (result == Result.REMOVED || result == Result.UNAVAILABLE);
        Span state = new Span(stateLabel(job));
        state.addClassName("queue-state");
        state.addClassName(
            replaced || missing
                ? "state-cancelled"
                : "state-" + job.status().name().toLowerCase(Locale.ROOT)
        );
        if (replaced) {
            state
                .getElement()
                .setAttribute("title", "A newer build of this audiobook is the current download");
        }
        titleLine.add(state);
        body.add(titleLine);

        Span meta = new Span(metaLine(job));
        meta.addClassName("queue-meta");
        meta.getElement().setAttribute("title", missing || job.step == null ? "" : job.step);
        body.add(meta);

        if (
            job.status() == AudiobookJobs.State.FAILED && job.error != null && !job.error.isBlank()
        ) {
            Span error = new Span(job.error);
            error.addClassName("queue-error");
            body.add(error);
        }

        Div actions = new Div();
        actions.addClassName("queue-actions");
        switch (job.status()) {
            case RUNNING -> {
                Button cancel = new Button("Cancel", event -> confirmCancel(job));
                cancel.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
                cancel.addClassName("queue-cancel");
                cancel.getElement().setAttribute("aria-label", "Cancel conversion of " + job.title);
                actions.add(cancel);
                Div track = new Div();
                track.addClassName("queue-progress");
                track.getElement().setAttribute("role", "progressbar");
                track.getElement().setAttribute("aria-label", "Converting " + job.title);
                Div bar = new Div();
                bar.addClassName("queue-progress-bar");
                track.add(bar);
                row.add(body, actions, track);
                updateProgress = current -> {
                    state.setText(stateLabel(current));
                    meta.setText(metaLine(current));
                    meta.getElement().setAttribute(
                        "title",
                        current.step == null ? "" : current.step
                    );
                    cancel.setEnabled(!"Cancelling…".equals(current.step));
                    track
                        .getElement()
                        .setAttribute(
                            "aria-valuenow",
                            String.valueOf(Math.round(current.progress * 100))
                        );
                    bar.getStyle().set("width", percent(current.progress));
                };
                updateProgress.accept(job);
                return row;
            }
            case QUEUED -> {
                Button cancel = new Button("Cancel", event -> {
                    jobs.cancel(job.id);
                    reveal.changed();
                });
                cancel.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
                cancel.addClassName("queue-cancel");
                cancel.getElement().setAttribute("aria-label", "Cancel conversion of " + job.title);
                actions.add(cancel);
            }
            case DONE -> {
                if (missing) {
                    actions.add(dismiss(job));
                    break;
                }
                if (replaced) {
                    row.addClassName("queue-replaced");
                }
                Anchor download = new Anchor(
                    AppUrls.relative("api/tracks/" + job.resultTrackId + "/file/m4b?download=1"),
                    replaced ? "Download" : "Download M4B"
                );
                download.addClassName(replaced ? "queue-download-secondary" : "queue-download");
                download.getElement().setAttribute("download", job.resultFileName);
                download
                    .getElement()
                    .setAttribute(
                        "title",
                        "Download " +
                            job.resultFileName +
                            (job.resultSizeBytes > 0 ? " · " + Fmt.bytes(job.resultSizeBytes) : "")
                    );
                Button show = new Button("Show in library", event -> reveal.showInLibrary(job));
                show.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
                show.addClassName("queue-show");
                show.getElement().setAttribute("title", "Scroll to this audiobook in the library");
                actions.add(download, show);
                actions.add(dismiss(job));
            }
            case FAILED, CANCELLED -> {
                Button retry = new Button("Try again…", event -> reveal.retry(job));
                retry.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
                retry.addClassName("queue-retry");
                retry
                    .getElement()
                    .setAttribute("title", "Open the audiobook dialog for these recordings again");
                actions.add(retry, dismiss(job));
            }
        }

        row.add(body, actions);
        return row;
    }

    private void confirmCancel(AudiobookJobs.Job job) {
        ConfirmDialog dialog = new ConfirmDialog();
        dialog.setHeader("Cancel this conversion?");
        dialog.setText(
            "\u201c" +
                job.title +
                "\u201d stops now and its progress is lost. " +
                "The source recordings stay in the library."
        );
        dialog.setCancelable(true);
        dialog.setCancelText("Keep converting");
        dialog.setConfirmText("Cancel conversion");
        dialog.setConfirmButtonTheme("error primary");
        dialog.addConfirmListener(event -> {
            jobs.cancel(job.id);
            reveal.changed();
        });
        Dialogs.openDestructive(dialog);
    }

    private Button dismiss(AudiobookJobs.Job job) {
        Button dismiss = new Button(VaadinIcon.CLOSE_SMALL.create(), event -> {
            jobs.remove(job.id);
            reveal.changed();
        });
        dismiss.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        dismiss.addClassName("queue-dismiss");
        dismiss.getElement().setAttribute("aria-label", "Remove " + job.title + " from the list");
        dismiss.getElement().setAttribute("title", "Remove from this list");
        return dismiss;
    }

    /** How long a finished conversion keeps the panel open by default. */
    private static final long FRESH_RESULT_MS = 24 * 60 * 60 * 1000L;
    /** How long a newly queued row stays highlighted. */
    private static final long FRESH_MS = 4000;
    /** Finished rows shown before the rest are summarised, so the card stays compact. */
    private static final int VISIBLE_FINISHED = 3;

    /** DOM id of one queue row, so a start action can highlight it. */
    static String jobAnchor(String jobId) {
        return "app-job-" + jobId;
    }

    private String stateLabel(AudiobookJobs.Job job) {
        return switch (job.status()) {
            case QUEUED -> "Queued";
            case RUNNING -> Math.round(job.progress * 100) + "%";
            case DONE -> switch (result(job)) {
                case CURRENT -> "Done";
                case REPLACED -> "Replaced";
                case REMOVED -> "File removed";
                case UNAVAILABLE -> "File unavailable";
            };
            case FAILED -> "Failed";
            case CANCELLED -> "Cancelled";
        };
    }

    private static String metaLine(AudiobookJobs.Job job) {
        String author = job.author == null || job.author.isBlank() ? "" : job.author;
        return switch (job.status()) {
            case QUEUED -> join(author, "Waiting for the current conversion");
            case RUNNING -> join(author, job.step == null ? "Converting" : job.step);
            case DONE -> join(
                finishedAt(job),
                job.chapterCount > 0 ? chapters(job.chapterCount) : "",
                job.durationMs > 0 ? Fmt.duration(job.durationMs) : "",
                job.resultFileName == null ? "" : job.resultFileName
            );
            case FAILED -> join(
                finishedAt(job),
                author,
                job.step == null ? "Conversion failed" : job.step
            );
            case CANCELLED -> join(finishedAt(job), author, "source recordings are unchanged");
        };
    }

    private static String finishedAt(AudiobookJobs.Job job) {
        return job.finishedAtEpochMs <= 0 ? "" : Fmt.dateTime(job.finishedAtEpochMs);
    }

    private static String chapters(int count) {
        return count + (count == 1 ? " chapter" : " chapters");
    }

    private static String join(String... parts) {
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isBlank()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(" · ");
            }
            builder.append(part);
        }
        return builder.toString();
    }

    private static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.1f%%", Math.max(0, Math.min(1, fraction)) * 100);
    }

    /** Scrolls the panel into view, used right after a conversion was started. */
    void scrollIntoView() {
        userExpanded = null;
        signature = "";
        refresh();
        getElement().executeJs("this.scrollIntoView({block:'nearest', behavior:'smooth'})");
    }
}
