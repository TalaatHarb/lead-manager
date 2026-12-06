package com.talaatharb.leadmanager.service;

import com.talaatharb.leadmanager.entity.SalesLead;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LeadSearchTest {
    @Test
    void targetProfileRequiresAllThreeSignalsWithoutQualifyingTheLead() {
        var criteria = LeadSearch.keywordGroups(LeadSearch.AI_TERMS, LeadSearch.REVENUE_TERMS, LeadSearch.PAIN_TERMS);
        SalesLead lead = new SalesLead("Maker", null, null);
        lead.setNotes("I built using AI. Now at $500 MRR, but struggling with scaling and bugs.");
        assertTrue(criteria.test(lead));
        assertEquals(SalesLead.LeadStatus.NEW, lead.getStatus());

        lead.setNotes("I built using AI, but I'm stuck and have no customers.");
        assertFalse(criteria.test(lead));
        lead.setNotes("My SaaS earns revenue but has scaling bugs.");
        assertFalse(criteria.test(lead));
        lead.setNotes("Built with AI and $500 MRR.");
        assertFalse(criteria.test(lead));
    }

    @Test
    void phrasesAreLiteralCaseInsensitiveAndRequireWordBoundaries() {
        var criteria = LeadSearch.keywordGroups("built with AI, bolt.new", "ARR", "stuck");
        SalesLead lead = new SalesLead();
        lead.setNotes("BOLT.NEW project with ARR; stuck.");
        assertTrue(criteria.test(lead));
        lead.setNotes("boltXnew uses an array and is stuck.");
        assertFalse(criteria.test(lead));
        lead.setNotes("built with AI uses arrays and is stuck.");
        assertFalse(criteria.test(lead));
    }

    @Test
    void localSearchCombinesFieldsAndHandlesMissingData() {
        SalesLead lead = new SalesLead("ALEX", "Acme", null);
        lead.setNotes("Needs help with technical debt");
        assertTrue(LeadSearch.matchesText(lead, "alex debt"));
        assertTrue(LeadSearch.matchesText(lead, " "));
        assertFalse(LeadSearch.matchesText(lead, "alex revenue"));
        assertThrows(IllegalArgumentException.class, () -> LeadSearch.keywordGroups("AI", " , ", "bugs"));
    }
}
