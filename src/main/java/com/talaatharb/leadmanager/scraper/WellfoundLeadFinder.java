package com.talaatharb.leadmanager.scraper;

import com.talaatharb.leadmanager.entity.SalesLead;

import java.util.List;

/** Placeholder adapter; static HTML discovery is not supported by this source. */
public class WellfoundLeadFinder implements LeadFinder {
    @Override
    public String getName() {
        return "Wellfound (AngelList)";
    }

    @Override
    public List<SalesLead> findLatestHotLeads(ScraperConfig config) {
        throw new UnsupportedOperationException(
                "Wellfound discovery is not implemented. Choose a supported source; "
                        + "session cookies alone do not enable client-rendered listings.");
    }
}
