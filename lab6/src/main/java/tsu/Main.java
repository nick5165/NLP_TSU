package tsu;

import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.service.AiServices;
import java.time.Duration;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        String vllmHost = System.getenv().getOrDefault("VLLM_HOST", "192.168.0.189");
        String baseUrl = "http://" + vllmHost + ":8000/v1";

        System.out.println("Подключение к vLLM по адресу: " + baseUrl);

        OpenAiChatModel model = OpenAiChatModel.builder()
                .baseUrl(baseUrl)
                .apiKey("secret123")
                .modelName("Qwen/Qwen2.5-1.5B-Instruct")
                .temperature(0.0)
                .timeout(Duration.ofMinutes(3))
                .logRequests(true)
                .logResponses(true)
                .build();

        Assistant assistant = AiServices.builder(Assistant.class)
                .chatLanguageModel(model)
                .tools(new FetchTool())
                .build();

        System.out.println("\n=============================================");
        System.out.println("=== LangChain4j + vLLM Agent готов к работе! ===");
        System.out.println("=============================================");
        System.out.println("Введите запрос для модели (или 'exit' для выхода):");

        Scanner scanner = new Scanner(System.in);
        while (true) {
            System.out.print("\nВы > ");
            String prompt = scanner.nextLine();
            if ("exit".equalsIgnoreCase(prompt.trim())) {
                break;
            }
            if (prompt.isBlank()) continue;

            try {
                System.out.println("Ассистент думает...");
                String response = assistant.chat(prompt);
                System.out.println("\nОтвет ассистента:\n" + response);
            } catch (Exception e) {
                System.err.println("Ошибка выполнения: " + e.getMessage());
            }
        }
        scanner.close();
    }
}
