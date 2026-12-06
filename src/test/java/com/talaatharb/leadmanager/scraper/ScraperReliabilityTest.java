package com.talaatharb.leadmanager.scraper;

import org.jsoup.Connection;
import org.jsoup.HttpStatusException;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ScraperReliabilityTest {
    @Test
    void adaptersPropagateHttpFailuresInsteadOfReturningEmptyResults() throws Exception {
        Connection connection = mock(Connection.class, RETURNS_SELF);
        when(connection.get()).thenThrow(new HttpStatusException("Rate limited", 429, "https://source.example"));
        try (var jsoup = mockStatic(Jsoup.class)) {
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            for (LeadFinder finder : htmlFinders()) {
                UncheckedIOException failure = assertThrows(UncheckedIOException.class,
                        () -> finder.findLatestHotLeads(ScraperConfig.defaultConfig()), finder.getName());
                assertInstanceOf(HttpStatusException.class, failure.getCause());
            }
        }
    }

    @Test
    void unsupportedHtmlIsAnExplicitFailureNotSuccessfulZero() throws Exception {
        var shell = Jsoup.parse("<html><body>Enable JavaScript</body></html>");
        Connection connection = mock(Connection.class, RETURNS_SELF);
        when(connection.get()).thenReturn(shell);
        try (var jsoup = mockStatic(Jsoup.class)) {
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            for (LeadFinder finder : htmlFinders()) {
                assertThrows(IllegalStateException.class,
                        () -> finder.findLatestHotLeads(ScraperConfig.defaultConfig()), finder.getName());
            }
        }
        assertThrows(UnsupportedOperationException.class, () -> new WellfoundLeadFinder().findLatestHotLeads());
    }

    @Test
    void hackerNewsChoosesJobTitleInsteadOfRankOrIconLinks() throws Exception {
        var document = Jsoup.parse("""
                <table><tr class="athing"><td class="title"><span class="rank">1.</span></td>
                <td><a href="vote?id=123">vote</a></td><td class="title">
                <span class="titleline"><a href="https://company.example/jobs">AI startup hiring</a>
                <span><a href="from?site=company.example">company.example</a></span></span></td></tr></table>
                """, "https://news.ycombinator.com/jobs");
        Connection connection = mock(Connection.class, RETURNS_SELF);
        when(connection.get()).thenReturn(document);
        try (var jsoup = mockStatic(Jsoup.class)) {
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            var leads = new HackerNewsLeadFinder().findLatestHotLeads();
            assertEquals("AI startup hiring", leads.getFirst().getName());
            assertEquals("https://company.example/jobs", leads.getFirst().getWebsite());
        }
    }

    @Test
    void sharedTransportHonorsProxyAndCookiesAndChecksCancellation() {
        Connection connection = mock(Connection.class, RETURNS_SELF);
        try (var jsoup = mockStatic(Jsoup.class)) {
            jsoup.when(() -> Jsoup.connect(anyString())).thenReturn(connection);
            ScraperHttp.connect("https://example.com", ScraperConfig.builder()
                    .proxy("localhost", 8080).cookie("session", "test").timeoutMs(2000).build());
            verify(connection).proxy("localhost", 8080);
            verify(connection).cookie("session", "test");
            verify(connection).timeout(2000);
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class,
                        () -> ScraperHttp.connect("https://example.com", ScraperConfig.defaultConfig()));
            } finally {
                Thread.interrupted();
            }
        }
    }

    @Test
    void invalidConfigurationIsRejectedBeforeNetworkAccess() {
        assertThrows(IllegalArgumentException.class, () -> ScraperConfig.builder().timeoutMs(0).build());
        assertThrows(IllegalArgumentException.class, () -> ScraperConfig.builder().searchQuery(" ").build());
        assertThrows(IllegalArgumentException.class, () -> ScraperConfig.builder().lookbackDays(0).build());
        assertThrows(IllegalArgumentException.class, () -> ScraperConfig.builder().proxy("host", 0).build());
    }

    private List<LeadFinder> htmlFinders() {
        return List.of(new HackerNewsLeadFinder(), new GithubTrendingLeadFinder(),
                new LinkedInLeadFinder(), new YCombinatorLeadFinder(), new ProductHuntLeadFinder());
    }
}
