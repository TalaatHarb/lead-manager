package com.talaatharb.leadmanager.scraper;

import com.google.gson.JsonParser;
import com.talaatharb.leadmanager.service.LeadSearch;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HackerNewsSearchLeadFinderTest {
    @Test
    void keepsOwnEvidenceAndPermalinkWithoutBorrowingParentStoryClaims() {
        var response = JsonParser.parseString("""
                {"nbPages":1,"hits":[
                  {"objectID":"123","author":"maker","title":null,"story_title":"Built with AI, earning MRR",
                   "comment_text":"<p>My app is stuck with <b>scaling</b> bugs.</p>",
                   "created_at":"2026-12-01T12:00:00Z"},
                  {"objectID":"124","author":"founder","title":"Ask HN: I built with AI",
                   "story_text":"<p>At $500 MRR, struggling with scaling.</p>"},
                  {"objectID":"125","author":null,"title":null,"comment_text":null}
                ]}
                """).getAsJsonObject();
        var leads = HackerNewsSearchLeadFinder.parseHits(response);
        assertEquals(2, leads.size());
        var comment = leads.getFirst();
        assertEquals("maker", comment.getName());
        assertEquals("https://news.ycombinator.com/item?id=123", comment.getWebsite());
        assertTrue(comment.getNotes().contains("My app is stuck with scaling bugs."));
        assertFalse(comment.getNotes().contains("<"));
        var criteria = LeadSearch.keywordGroups(LeadSearch.AI_TERMS, LeadSearch.REVENUE_TERMS, LeadSearch.PAIN_TERMS);
        assertFalse(criteria.test(comment));
        assertTrue(criteria.test(leads.getLast()));
    }

    @Test
    void emptyResultsAndInvalidResponsesAreDistinguished() {
        assertTrue(HackerNewsSearchLeadFinder.parseHits(
                JsonParser.parseString("{\"hits\":[],\"nbPages\":0}").getAsJsonObject()).isEmpty());
        assertThrows(IllegalStateException.class, () -> HackerNewsSearchLeadFinder.parseHits(
                JsonParser.parseString("{\"error\":\"blocked\"}").getAsJsonObject()));
        assertThrows(IllegalStateException.class, () -> HackerNewsSearchLeadFinder.parseHits(
                JsonParser.parseString("{\"hits\":[{\"title\":\"Bad item\"}],\"nbPages\":1}").getAsJsonObject()));
    }

    @Test
    void paginatesButNeverExceedsThreeRequests() throws Exception {
        Connection connection = mock(Connection.class, RETURNS_SELF);
        Connection.Response response = mock(Connection.Response.class);
        when(connection.execute()).thenReturn(response);
        when(response.body()).thenReturn("{\"hits\":[],\"nbPages\":100}");
        try (var jsoup = mockStatic(Jsoup.class)) {
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            assertTrue(new HackerNewsSearchLeadFinder().findLatestHotLeads().isEmpty());
            verify(connection, times(3)).execute();
            var parameters = org.mockito.ArgumentCaptor.forClass(String[].class);
            verify(connection, times(3)).data(parameters.capture());
            assertEquals("0", parameters.getAllValues().get(0)[9]);
            assertEquals("2", parameters.getAllValues().get(2)[9]);
            assertEquals(ScraperConfig.defaultConfig().getSearchQuery(), parameters.getValue()[1]);
            assertTrue(parameters.getValue()[5].startsWith("created_at_i>"));
        }
    }
}
