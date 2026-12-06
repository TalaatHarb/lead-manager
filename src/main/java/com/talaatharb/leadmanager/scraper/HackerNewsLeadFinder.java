package com.talaatharb.leadmanager.scraper;

import com.talaatharb.leadmanager.entity.SalesLead;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Scrapes the Hacker News jobs listing for potential company leads.
 */
public class HackerNewsLeadFinder implements LeadFinder {

    private static final Logger log = LoggerFactory.getLogger(HackerNewsLeadFinder.class);
    private static final String HN_JOBS_URL = "https://news.ycombinator.com/jobs";

    @Override
    public String getName() {
        return "Hacker News Jobs";
    }

    @Override
    public List<SalesLead> findLatestHotLeads(ScraperConfig config) {
        List<SalesLead> leads = new ArrayList<>();
        try {
            Document doc = ScraperHttp.connect(HN_JOBS_URL, config).get();

            Elements jobItems = doc.select("tr.athing");
            for (Element item : jobItems) {
                Element titleEl = item.selectFirst(".titleline > a");
                if (titleEl == null) {
                    continue;
                }

                String title = titleEl.text();
                String url = titleEl.absUrl("href");

                SalesLead lead = new SalesLead();
                lead.setName(title);
                lead.setWebsite(url);
                lead.setSource(getName());
                leads.add(lead);
            }
            ScraperHttp.requireResults(leads.isEmpty(), getName());
            log.info("HackerNewsLeadFinder found {} leads", leads.size());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to scrape Hacker News jobs.", e);
        }
        return leads;
    }
}
