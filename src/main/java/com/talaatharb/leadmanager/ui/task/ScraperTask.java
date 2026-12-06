package com.talaatharb.leadmanager.ui.task;

import com.talaatharb.leadmanager.entity.SalesLead;
import com.talaatharb.leadmanager.scraper.LeadFinder;
import com.talaatharb.leadmanager.scraper.ScraperConfig;
import com.talaatharb.leadmanager.service.LeadDiscoveryService;
import javafx.concurrent.Task;

import java.util.function.Predicate;

/**
 * A JavaFX {@link Task} that runs a {@link LeadFinder} on a background thread.
 * <p>
 * Progress, cancellation, and error reporting are surfaced through the standard
 * {@link Task} API so the UI can bind to {@link #progressProperty()},
 * {@link #messageProperty()}, and {@link #exceptionProperty()} without
 * any manual {@code Platform.runLater} calls in the controller.
 * <p>
 * <b>Cancellation note:</b> cancellation is checked after
 * {@link LeadFinder#findLatestHotLeads(ScraperConfig)} returns. Because most
 * scrapers make blocking HTTP calls, cancellation will not interrupt the
 * in-flight network request; the task will stop producing results only after
 * the current request completes.
 */
public class ScraperTask extends Task<LeadDiscoveryService.DiscoveryResult> {

    private final LeadFinder finder;
    private final ScraperConfig config;
    private final Predicate<SalesLead> criteria;

    public ScraperTask(LeadFinder finder, ScraperConfig config) {
        this(finder, config, lead -> true);
    }

    public ScraperTask(LeadFinder finder, ScraperConfig config, Predicate<SalesLead> criteria) {
        this.finder = finder;
        this.config = config;
        this.criteria = criteria;
        updateTitle(finder.getName());
        updateMessage("Waiting to start\u2026");
    }

    @Override
    protected LeadDiscoveryService.DiscoveryResult call() {
        updateMessage("Running: " + finder.getName() + " \u2026");
        updateProgress(-1, 1); // indeterminate while running
        LeadDiscoveryService.DiscoveryResult results =
                new LeadDiscoveryService().discover(finder, config, criteria);
        if (isCancelled()) {
            updateMessage("Cancelled.");
            return null;
        }
        updateProgress(1, 1);
        updateMessage("Fetched " + results.fetched() + "; " + results.candidates().size() + " candidates.");
        return results;
    }
}
