package com.talaatharb.leadmanager.service;

import com.talaatharb.leadmanager.entity.SalesLead;
import com.talaatharb.leadmanager.repository.LeadRepository;
import com.talaatharb.leadmanager.scraper.LeadFinder;
import com.talaatharb.leadmanager.scraper.ScraperConfig;
import com.talaatharb.leadmanager.scripting.LeadUtils;

import java.util.List;
import java.util.function.Predicate;

/** Discovery is side-effect free until the user explicitly imports reviewed candidates. */
public final class LeadDiscoveryService {
    public record DiscoveryResult(int fetched, List<SalesLead> candidates) {
        public DiscoveryResult {
            candidates = List.copyOf(candidates);
        }
    }

    public record ImportResult(int added, int duplicates) {
    }

    public DiscoveryResult discover(LeadFinder finder, ScraperConfig config, Predicate<SalesLead> criteria) {
        List<SalesLead> fetched = List.copyOf(finder.findLatestHotLeads(config));
        List<SalesLead> matched = fetched.stream().filter(criteria).toList();
        return new DiscoveryResult(fetched.size(), LeadUtils.deduplicate(matched));
    }

    public ImportResult importCandidates(LeadRepository repository, List<SalesLead> candidates) {
        synchronized (repository) {
            List<SalesLead> added = LeadUtils.newCandidates(repository.findAll(), candidates);
            if (!added.isEmpty()) {
                repository.saveAll(added);
            }
            return new ImportResult(added.size(), candidates.size() - added.size());
        }
    }
}
