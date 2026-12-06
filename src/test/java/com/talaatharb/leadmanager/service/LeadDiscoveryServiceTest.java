package com.talaatharb.leadmanager.service;

import com.talaatharb.leadmanager.entity.SalesLead;
import com.talaatharb.leadmanager.repository.LeadRepository;
import com.talaatharb.leadmanager.scraper.LeadFinder;
import com.talaatharb.leadmanager.scraper.ScraperConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LeadDiscoveryServiceTest {
    @TempDir Path directory;
    private final LeadDiscoveryService service = new LeadDiscoveryService();

    @Test
    void discoveryCountsRawResultsFiltersAndDeduplicatesWithoutSaving() {
        SalesLead first = new SalesLead("Maker", null, "maker@example.com");
        first.setNotes("Built with AI; $500 MRR, struggling with scaling.");
        SalesLead duplicate = new SalesLead("Maker copy", null, "MAKER@example.com");
        duplicate.setNotes(first.getNotes());
        SalesLead irrelevant = new SalesLead("Hiring", null, null);
        LeadFinder finder = mock(LeadFinder.class);
        when(finder.findLatestHotLeads(any())).thenReturn(List.of(first, duplicate, irrelevant));

        var result = service.discover(finder, ScraperConfig.defaultConfig(),
                LeadSearch.keywordGroups(LeadSearch.AI_TERMS, LeadSearch.REVENUE_TERMS, LeadSearch.PAIN_TERMS));

        assertEquals(3, result.fetched());
        assertEquals(List.of(first), result.candidates());
        assertThrows(UnsupportedOperationException.class, () -> result.candidates().clear());
    }

    @Test
    void repeatedImportsArePersistentAndPreserveExistingNotesAndStatus() {
        Path file = directory.resolve("leads.db");
        SalesLead existing = new SalesLead("Maker", null, "maker@example.com");
        existing.setNotes("Contacted yesterday.");
        existing.setStatus(SalesLead.LeadStatus.CONTACTED);
        SalesLead repeat = new SalesLead("Maker copy", null, "MAKER@example.com");
        repeat.setNotes("New scrape text.");
        SalesLead fresh = new SalesLead("New maker", null, null);
        fresh.setWebsite("https://news.ycombinator.com/item?id=123");

        try (LeadRepository repository = new LeadRepository(file)) {
            repository.save(existing);
            assertEquals(new LeadDiscoveryService.ImportResult(1, 2),
                    service.importCandidates(repository, List.of(repeat, fresh, fresh)));
            assertEquals(new LeadDiscoveryService.ImportResult(0, 2),
                    service.importCandidates(repository, List.of(repeat, fresh)));
        }
        try (LeadRepository repository = new LeadRepository(file)) {
            assertEquals(2, repository.count());
            SalesLead stored = repository.findById(existing.getId()).orElseThrow();
            assertEquals("Contacted yesterday.", stored.getNotes());
            assertEquals(SalesLead.LeadStatus.CONTACTED, stored.getStatus());
            assertEquals(SalesLead.LeadStatus.NEW, repository.findById(fresh.getId()).orElseThrow().getStatus());
        }
    }

    @Test
    void sourceAndStorageFailuresAreNotReportedAsSuccess() {
        LeadFinder finder = mock(LeadFinder.class);
        when(finder.findLatestHotLeads(any())).thenThrow(new IllegalStateException("Source blocked"));
        assertThrows(IllegalStateException.class,
                () -> service.discover(finder, ScraperConfig.defaultConfig(), lead -> true));
        SalesLead fresh = new SalesLead("Valid maker", null, null);
        SalesLead invalid = new SalesLead("Broken maker", null, null) {
            @Override
            public String getId() {
                throw new IllegalStateException("Invalid identity");
            }
        };
        try (LeadRepository repository = new LeadRepository(directory.resolve("rollback.db"))) {
            SalesLead existing = new SalesLead("Existing", null, null);
            repository.save(existing);
            assertThrows(IllegalStateException.class,
                    () -> service.importCandidates(repository, List.of(fresh, invalid)));
            assertEquals(1, repository.count());
            assertTrue(repository.findById(fresh.getId()).isEmpty());
            assertTrue(repository.findById(existing.getId()).isPresent());
        }
    }
}
