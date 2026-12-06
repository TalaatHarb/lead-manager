package com.talaatharb.leadmanager.scraper;

import com.talaatharb.leadmanager.entity.SalesLead;
import com.talaatharb.leadmanager.service.LeadDiscoveryService;
import com.talaatharb.leadmanager.service.LeadSearch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Opt-in public network probe; no leads are persisted and no outreach is performed. */
@EnabledIfSystemProperty(named = "leadmanager.liveDiscovery", matches = "true")
class LiveLeadDiscoveryTest {
    @Test
    void searchAiBuiltRevenueProductsWithDevelopmentPain() {
        var service = new LeadDiscoveryService();
        var criteria = LeadSearch.keywordGroups(LeadSearch.AI_TERMS, LeadSearch.REVENUE_TERMS, LeadSearch.PAIN_TERMS);
        for (String query : List.of("\"lovable\" \"paying customers\"", "\"vibe coding\" \"revenue\"",
                "\"lovable\" \"mrr\"", "\"cursor\" \"mrr\"")) {
            var result = service.discover(new HackerNewsSearchLeadFinder(),
                    ScraperConfig.builder().searchQuery(query).timeoutMs(15000).build(), criteria);
            System.out.println("LIVE query=" + query + " fetched=" + result.fetched()
                    + " candidates=" + result.candidates().size());
            assertTrue(result.fetched() <= 300);
            for (SalesLead lead : result.candidates()) {
                assertTrue(criteria.test(lead));
                assertEquals(SalesLead.LeadStatus.NEW, lead.getStatus());
                assertTrue(lead.getWebsite().startsWith("https://news.ycombinator.com/item?id="));
            }
            result.candidates().stream().limit(3).forEach(lead ->
                    System.out.println("CANDIDATE " + lead.getName() + " " + lead.getWebsite() + "\n"
                            + lead.getNotes().substring(0, Math.min(3000, lead.getNotes().length()))));
        }
    }
}
