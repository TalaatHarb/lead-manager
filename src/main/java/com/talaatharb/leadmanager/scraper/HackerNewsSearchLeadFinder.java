package com.talaatharb.leadmanager.scraper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.talaatharb.leadmanager.entity.SalesLead;
import org.jsoup.Jsoup;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Bounded public discussion search, preserving the author's own text for review. */
public final class HackerNewsSearchLeadFinder implements LeadFinder {
    private static final String SEARCH_URL = "https://hn.algolia.com/api/v1/search";
    private static final int MAX_PAGES = 3;

    @Override
    public String getName() {
        return "Hacker News Discussions";
    }

    @Override
    public List<SalesLead> findLatestHotLeads(ScraperConfig config) {
        List<SalesLead> leads = new ArrayList<>();
        long since = Instant.now().minus(config.getLookbackDays(), ChronoUnit.DAYS).getEpochSecond();
        for (int page = 0; page < MAX_PAGES; page++) {
            ScraperHttp.checkCancelled();
            String body;
            try {
                body = ScraperHttp.connect(SEARCH_URL, config)
                        .ignoreContentType(true)
                        .data("query", config.getSearchQuery(), "tags", "(story,comment)",
                                "numericFilters", "created_at_i>" + since,
                                "hitsPerPage", "100", "page", Integer.toString(page))
                        .execute().body();
            } catch (IOException e) {
                throw new UncheckedIOException("Hacker News discussion search failed.", e);
            }
            JsonObject response = JsonParser.parseString(body).getAsJsonObject();
            leads.addAll(parseHits(response));
            int pages = response.get("nbPages").getAsInt();
            if (page + 1 >= pages) {
                break;
            }
        }
        return leads;
    }

    static List<SalesLead> parseHits(JsonObject response) {
        if (!response.has("hits") || !response.get("hits").isJsonArray()
                || !response.has("nbPages")) {
            throw new IllegalStateException("Hacker News returned an unexpected search response.");
        }
        JsonArray hits = response.getAsJsonArray("hits");
        List<SalesLead> leads = new ArrayList<>();
        for (JsonElement element : hits) {
            JsonObject hit = element.getAsJsonObject();
            String id = text(hit, "objectID");
            if (!id.matches("\\d+")) {
                throw new IllegalStateException("Hacker News search result has no valid item ID.");
            }
            String author = text(hit, "author");
            String comment = text(hit, "comment_text");
            String story = text(hit, "story_text");
            String title = text(hit, "title");
            String evidence = Jsoup.parse(comment.isBlank() ? story : comment).text();
            if (evidence.isBlank() && title.isBlank()) {
                continue; // Deleted items contain no usable evidence.
            }
            SalesLead lead = new SalesLead();
            lead.setName(comment.isBlank() ? title : author);
            lead.setWebsite("https://news.ycombinator.com/item?id=" + id);
            lead.setSource("Hacker News Discussions");
            lead.setNotes(evidence + "\n\nAuthor: " + author + "\nPosted: " + text(hit, "created_at"));
            leads.add(lead);
        }
        return leads;
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }
}
