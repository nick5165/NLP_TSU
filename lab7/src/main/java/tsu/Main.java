package tsu;

import dev.langchain4j.model.openai.OpenAiChatModel;
import java.time.Duration;
import java.util.Optional;
import java.util.Scanner;

public class Main {

    private static String getSetting(String key, String defaultValue) {
        return Optional.ofNullable(System.getProperty(key))
                .or(() -> Optional.ofNullable(System.getenv(key)))
                .orElse(defaultValue);
    }

    public static void main(String[] args) {
        String apiKey = getSetting("OPENAI_API_KEY", getSetting("DEEPSEEK_API_KEY", ""));
        String baseUrl = getSetting("OPENAI_BASE_URL", "https://api.deepseek.com");
        String modelName = getSetting("OPENAI_MODEL_NAME", "deepseek-chat");

        if (apiKey.isBlank()) {
            System.err.println("ОШИБКА: Не задан API ключ!");
            System.err.println("Пример: OPENAI_API_KEY=sk-xxxx ./mvnw exec:java");
            System.exit(1);
        }

        System.out.println("=================================================");
        System.out.println("  Державная Канцелярия Его Величества (Lab 7)");
        System.out.println("=================================================");

        OpenAiChatModel model = OpenAiChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .modelName(modelName)
                .temperature(0.5)
                .timeout(Duration.ofMinutes(2))
                .build();

        PipelineOrchestrator orchestrator = new PipelineOrchestrator(model);

        System.out.println("Внимаем речам твоим о пингвиньем культе (или 'exit' для выхода):");

        Scanner scanner = new Scanner(System.in);
        while (true) {
            System.out.print("\nВы > ");
            String input = scanner.nextLine();
            if ("exit".equalsIgnoreCase(input.trim())) {
                System.out.println("\nАудиенция окончена. Ступай с миром в чертоги Windows!");
                break;
            }
            if (input.isBlank()) continue;

            try {
                System.out.println("\n[Его Императорское Величество соизволит изучать грамоту...]");
                String reply = orchestrator.process(input);
                System.out.println("\n" + reply);
            } catch (Exception e) {
                System.err.println("Ошибка канцелярии: " + e.getMessage());
            }
        }
        scanner.close();
    }
}
