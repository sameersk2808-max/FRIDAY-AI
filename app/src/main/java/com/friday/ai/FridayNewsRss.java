package com.friday.ai;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

public final class FridayNewsRss {
    private FridayNewsRss() {}

    private static final String TELANGANA =
        "https://news.google.com/rss/search?q=Telangana+when%3A1d&hl=en-IN&gl=IN&ceid=IN%3Aen";
    private static final String INDIA =
        "https://news.google.com/rss/search?q=India+when%3A1d&hl=en-IN&gl=IN&ceid=IN%3Aen";
    private static final String WORLD =
        "https://news.google.com/rss/search?q=world+news+when%3A1d&hl=en-IN&gl=IN&ceid=IN%3Aen";

    static String fetch() {
        ArrayList<NewsItem> telangana = readFeed(TELANGANA, 5);
        ArrayList<NewsItem> india = readFeed(INDIA, 5);
        ArrayList<NewsItem> world = readFeed(WORLD, 5);
        if (telangana.isEmpty() && india.isEmpty() && world.isEmpty()) return "";
        StringBuilder out = new StringBuilder("Latest news headlines (Google News RSS)\n");
        out.append("Telangana\n");
        HashSet<String> allSeen = new HashSet<>();
        appendItems(out, telangana, "No Telangana headlines could be fetched.", allSeen);
        out.append("\nIndia\n");
        appendItems(out, india, "No India headlines could be fetched.", allSeen);
        out.append("\nWorld\n");
        appendItems(out, world, "No World headlines could be fetched.", allSeen);
        out.append("\nThese are live RSS headlines, not AI-written summaries. Open the article link to verify details.");
        return out.toString();
    }

    private static final class NewsItem {
        final String title, url;
        NewsItem(String title, String url) { this.title = title; this.url = url; }
    }

    private static void appendItems(StringBuilder out, ArrayList<NewsItem> items, String empty, HashSet<String> allSeen) {
        if (items.isEmpty()) { out.append(empty).append('\n'); return; }
        for (int i = 0; i < items.size(); i++) {
            NewsItem item = items.get(i);
            String normalized = item.title.replaceAll("\\s+—\\s+.*$", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
            if (!allSeen.add(normalized)) continue;
            out.append(i + 1).append(". ").append(item.title).append('\n');
            if (item.url.startsWith("https://") || item.url.startsWith("http://"))
                out.append("Read Full Article: ").append(item.url).append('\n');
        }
    }

    private static ArrayList<NewsItem> readFeed(String address, int limit) {
        ArrayList<NewsItem> items = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        HttpURLConnection connection = null;
        InputStream stream = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", "FRIDAY Android News Reader/1.0");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(true);
            if (connection.getResponseCode() != 200) return items;
            stream = connection.getInputStream();
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(stream, "UTF-8");
            boolean inItem = false;
            String currentTag = "";
            String title = "";
            String source = "";
            String link = "";
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT && items.size() < limit) {
                if (event == XmlPullParser.START_TAG) {
                    currentTag = parser.getName();
                    if ("item".equals(currentTag)) {
                        inItem = true; title = ""; source = ""; link = "";
                    } else if (inItem && "source".equals(currentTag)) {
                        source = parser.nextText().trim();
                    } else if (inItem && "title".equals(currentTag)) {
                        title = parser.nextText().trim();
                    } else if (inItem && "link".equals(currentTag)) {
                        link = parser.nextText().trim();
                    }
                } else if (event == XmlPullParser.END_TAG && "item".equals(parser.getName())) {
                    inItem = false;
                    if (!title.isEmpty()) {
                        String clean = title.replaceAll("\\s+-\\s+[^-]+$", "").trim();
                        String key = clean.toLowerCase(Locale.ROOT);
                        if (seen.add(key)) {
                            items.add(new NewsItem(clean + (source.isEmpty() ? "" : " — " + source), link));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // A failed feed is reported by fetch() without inventing headlines.
        } finally {
            try { if (stream != null) stream.close(); } catch (Exception ignored) {}
            if (connection != null) connection.disconnect();
        }
        return items;
    }
}
