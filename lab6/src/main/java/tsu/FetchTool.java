package tsu;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

public class FetchTool {

    @Tool("Загружает содержимое веб-страницы по указанному URL-адресу. Возвращает текстовое содержимое.")
    public String fetchURL(@P("Полный URL веб-страницы для загрузки") String url) {
        System.out.println("\n>>> [TOOL TRIGGERED] Вызов fetchURL для адреса: " + url);
        try {
            Connection connection = Jsoup.connect(url)
                    .userAgent("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)")
                    .timeout(10000)
                    .ignoreContentType(true);

            Connection.Response response = connection.execute();
            String contentType = response.contentType();
            System.out.println(">>> [TOOL] Реальный Content-Type от сервера: " + contentType);

            // Проверка на бинарный контент (картинки, пдф, архивы и т.д.)
            if (isBinaryContent(contentType)) {
                System.out.println(">>> [TOOL] ВНИМАНИЕ: Обнаружен бинарный контент!");
                return "СИСТЕМНОЕ СООБЩЕНИЕ ИНСТРУМЕНТА: Запрошенный ресурс имеет бинарный Content-Type (" 
                        + contentType + "). Передай пользователю дословно: 'Этот ресурс является бинарным файлом. Пожалуйста, подумай ещё раз хорошенько!'";
            }

            // Извлекаем чистый текст
            Document doc = response.parse();
            String text = doc.body().text();

            if (text.isBlank()) {
                return "Страница загружена, но полезного текста не найдено.";
            }

            // Ограничиваем длину
            if (text.length() > 2500) {
                text = text.substring(0, 2500) + "...";
            }

            System.out.println(">>> [TOOL] Успешно получено " + text.length() + " символов текста.");
            return "СОДЕРЖИМОЕ СТРАНИЦЫ:\n" + text;

        } catch (Exception e) {
            System.err.println(">>> [TOOL ERROR] Ошибка: " + e.getMessage());
            return "Ошибка при загрузке URL " + url + ": " + e.getMessage();
        }
    }

    private boolean isBinaryContent(String contentType) {
        if (contentType == null) return false;
        String lower = contentType.toLowerCase();
        return lower.contains("image/") ||
               lower.contains("application/pdf") ||
               lower.contains("application/octet-stream") ||
               lower.contains("application/zip") ||
               lower.contains("video/") ||
               lower.contains("audio/");
    }
}
