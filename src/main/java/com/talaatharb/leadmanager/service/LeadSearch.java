package com.talaatharb.leadmanager.service;

import com.talaatharb.leadmanager.entity.SalesLead;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Local text search and transparent keyword signals, not inferred qualification. */
public final class LeadSearch {
    public static final String AI_TERMS =
            "vibe coding, vibe coder, vibecoded, vibe-coded, built with AI, built using AI, "
                    + "built with lovable, built using lovable, built with cursor, built using cursor";
    public static final String REVENUE_TERMS = "mrr, arr, paying customers";
    public static final String PAIN_TERMS =
            "scale, scaling, technical debt, bugs, stuck, struggling, maintainability";

    private LeadSearch() {
    }

    public static boolean matchesText(SalesLead lead, String query) {
        String text = searchableText(lead);
        return Arrays.stream(query.strip().toLowerCase(Locale.ROOT).split("\\s+"))
                .allMatch(text::contains);
    }

    /** Every group is required; comma-separated phrases within a group are alternatives. */
    public static Predicate<SalesLead> keywordGroups(String... groups) {
        List<List<Pattern>> patterns = Arrays.stream(groups)
                .map(group -> Arrays.stream(group.split(","))
                        .map(String::strip).filter(term -> !term.isEmpty())
                        .map(term -> Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(term)
                                + "(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE))
                        .toList())
                .toList();
        if (patterns.stream().anyMatch(List::isEmpty)) {
            throw new IllegalArgumentException("Each signal group must contain at least one keyword.");
        }
        return lead -> {
            String text = searchableText(lead);
            return patterns.stream().allMatch(group ->
                    group.stream().anyMatch(pattern -> pattern.matcher(text).find()));
        };
    }

    private static String searchableText(SalesLead lead) {
        return Stream.of(lead.getName(), lead.getCompany(), lead.getEmail(), lead.getPhone(),
                        lead.getNotes(), lead.getSource())
                .filter(value -> value != null)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.joining("\n"));
    }
}
