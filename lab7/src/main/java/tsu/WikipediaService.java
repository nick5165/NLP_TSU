package tsu;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WikipediaService {

    private static final String USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) TSU-NLP-Course-Student/1.0 (contact: student@tsu.ru)";
    private static final Pattern URL_PATTERN = Pattern.compile("https?://[^\\s]+");
    private final ObjectMapper mapper = new ObjectMapper();

    public record WikiResult(String url, String title, String content) {}

    public Optional<String> extractWikipediaUrl(String text) {
        Matcher matcher = URL_PATTERN.matcher(text);
        while (matcher.find()) {
            String rawUrl = matcher.group();
            String cleanUrl = rawUrl.replaceAll("[.,;:!?)\"'>»]+$", "");
            if (cleanUrl.toLowerCase().contains("wikipedia.org")) {
                return Optional.of(cleanUrl);
            }
        }
        return Optional.empty();
    }

    public boolean containsAnyUrl(String text) {
        return URL_PATTERN.matcher(text).find();
    }

    public Optional<WikiResult> fetchByUrl(String wikiUrl) {
        try {
            Document doc = Jsoup.connect(wikiUrl)
                    .userAgent(USER_AGENT)
                    .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
                    .timeout(10000)
                    .get();

            String title = doc.title().replace(" — Википедия", "").replace(" - Wikipedia", "");
            Elements paragraphs = doc.select("#mw-content-text p");
            String text = paragraphs.text();

            if (text.length() > 3500) {
                text = text.substring(0, 3500) + "...";
            }
            return Optional.of(new WikiResult(wikiUrl, title, text));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public Optional<WikiResult> search(String query) {
        try {
            String sanitized = query.replaceAll("[«»\"'()]", " ").trim();
            String encodedQuery = URLEncoder.encode(sanitized, StandardCharsets.UTF_8);
            String apiUrl = "https://ru.wikipedia.org/w/api.php?action=opensearch&search=" 
                    + encodedQuery + "&limit=1&namespace=0&format=json";

            String jsonResponse = Jsoup.connect(apiUrl)
                    .userAgent(USER_AGENT)
                    .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
                    .ignoreContentType(true)
                    .timeout(10000)
                    .execute()
                    .body();

            JsonNode root = mapper.readTree(jsonResponse);
            JsonNode titles = root.get(1);
            JsonNode urls = root.get(3);

            if (titles != null && titles.size() > 0 && urls != null && urls.size() > 0) {
                String pageUrl = urls.get(0).asText();
                return fetchByUrl(pageUrl);
            }
        } catch (Exception e) {
            // ignore
        }
        return Optional.empty();
    }
}
