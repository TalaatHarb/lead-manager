package com.talaatharb.leadmanager.scraper;

import org.jsoup.Connection;
import org.jsoup.Jsoup;

import java.util.concurrent.CancellationException;

/** Shared transport settings and failure handling for public source adapters. */
final class ScraperHttp {
    private ScraperHttp() {
    }

    static Connection connect(String url, ScraperConfig config) {
        checkCancelled();
        Connection connection = Jsoup.connect(url)
                .userAgent(config.getUserAgent())
                .timeout(config.getTimeoutMs())
                .followRedirects(true);
        config.getCookies().forEach(connection::cookie);
        if (config.getProxyHost() != null) {
            connection.proxy(config.getProxyHost(), config.getProxyPort());
        }
        return connection;
    }

    static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Discovery cancelled.");
        }
    }

    static void requireResults(boolean empty, String source) {
        if (empty) {
            throw new IllegalStateException(source + ": no supported listings found. "
                    + "The page may be blocked, client-rendered, or its markup may have changed.");
        }
    }
}
