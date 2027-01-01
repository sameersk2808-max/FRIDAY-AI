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

    static String fetch() {
        ArrayList<String> telangana = readFeed(TELANGANA, 5);
        ArrayList<String> india = readFeed(INDIA, 5);
        if (telangana.isEmpty() && india.isEmpty()) return "";
        StringBuilder out = new StringBuilder("Latest news headlines (Google News RSS)\n");
        out.append("Telangana\n");
        appendItems(out, telangana, "No Telangana headlines could be fetched.");
        out.append("\nIndia\n");
        appendItems(out, india, "No India headlines could be fetched.");
        out.append("\n\nThese are live RSS headlines, not AI-written summaries. Open the article link to verify details.");
        return out.toString();
    }

    private static void appendItems(StringBuilder out, ArrayList<String> items, String empty) {
        if (items.isEmpty()) { out.append(empty).append('\n'); return; }
        for (int i = 0; i < items.size(); i++) out.append(i + 1).append(". ").append(items.get(i)).append('\n');
    }

    private static ArrayList<String> readFeed(String address, int limit) {
        ArrayList<String> items = new ArrayList<>();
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
            int event;
            while ((event = parser.next()) != XmlPullParser.END_DOCUMENT && items.size() < limit) {
                if (event == XmlPullParser.START_TAG) {
                    currentTag = parser.getName();
                    if ("item".equals(currentTag)) {
                        inItem = true; title = ""; source = "";
                    } else if (inItem && "source".equals(currentTag)) {
                        source = parser.nextText().trim();
                    } else if (inItem && "title".equals(currentTag)) {
                        title = parser.nextText().trim();
                    }
                } else if (event == XmlPullParser.END_TAG && "item".equals(parser.getName())) {
                    inItem = false;
                    if (!title.isEmpty()) {
                        String clean = title.replaceAll("\\s+-\\s+[^-]+$", "").trim();
                        String key = clean.toLowerCase(Locale.ROOT);
                        if (seen.add(key)) {
                            items.add(clean + (source.isEmpty() ? "" : " — " + source));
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
