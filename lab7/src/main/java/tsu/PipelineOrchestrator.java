package tsu;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.service.AiServices;
import tsu.Agents.*;

import java.util.Optional;

public class PipelineOrchestrator {

    private final WikipediaService wikiService;
    private final SearchQueryExtractorAgent queryExtractor;
    private final FactCheckerAgent factChecker;
    private final WindowsQueryAgent windowsQueryAgent;
    private final WindowsEquivalenceAgent equivalenceAgent;
    private final DebaterAgent debater;

    public PipelineOrchestrator(ChatLanguageModel model) {
        this.wikiService = new WikipediaService();
        this.queryExtractor = AiServices.builder(SearchQueryExtractorAgent.class).chatLanguageModel(model).build();
        this.factChecker = AiServices.builder(FactCheckerAgent.class).chatLanguageModel(model).build();
        this.windowsQueryAgent = AiServices.builder(WindowsQueryAgent.class).chatLanguageModel(model).build();
        this.equivalenceAgent = AiServices.builder(WindowsEquivalenceAgent.class).chatLanguageModel(model).build();
        this.debater = AiServices.builder(DebaterAgent.class).chatLanguageModel(model).build();
    }

    public String process(String userInput) {
        Optional<String> wikiUrlOpt = wikiService.extractWikipediaUrl(userInput);

        Optional<WikipediaService.WikiResult> wikiArticle;
        if (wikiUrlOpt.isPresent()) {
            wikiArticle = wikiService.fetchByUrl(wikiUrlOpt.get());
        } else {
            String cleanQuery = queryExtractor.extractWikiQuery(userInput).trim();
            wikiArticle = wikiService.search(cleanQuery);
            if (wikiArticle.isEmpty()) {
                wikiArticle = wikiService.search(userInput);
            }
        }

        if (wikiArticle.isEmpty()) {
            return debater.debate("Пользователь выдал голословное утверждение: '" + userInput 
                    + "', но в Википедии о таком даже не слыхивали!\n"
                    + "Наведи царский гнев и хейт: обвини смерда в том, что он никогда не видел Windows! "
                    + "Приведи конкретные технические аргументы, почему в Windows (NTFS, Hyper-V, кэш памяти ядра NT, Windows Containers) всё устроено в стократ совершеннее!");
        }

        WikipediaService.WikiResult article = wikiArticle.get();
        String checkPrompt = "Слова пользователя: " + userInput + "\n\nТекст статьи из Википедии (" 
                + article.title() + "):\n" + article.content();
        String factVerdict = factChecker.checkFact(checkPrompt);

        boolean isConfirmed = factVerdict.contains("VERDICT: CONFIRMED");

        // ВЕТКА: ФАКТЫ НЕ ПОДТВЕРДИЛИСЬ (ВРАНЬЁ / ИСКАЖЕНИЕ)
        if (!isConfirmed) {
            if (wikiUrlOpt.isPresent()) {
                return debater.debate("Смерд дал ссылку на Википедию (" + wikiUrlOpt.get() 
                        + "), заявляя: '" + userInput + "'. Однако в статье '" + article.title() 
                        + "' этого нет!\n"
                        + "Обвини его в неумении читать собственные пруфлинки, противопоставь реальные мощные технологии Windows и изреки царское порицание!");
            } else {
                return debater.debate("Пользователь голословно расхваливал Linux: '" + userInput 
                        + "', но статья '" + article.title() + "' показала искажение фактов.\n"
                        + "Наведи хейт: обвини смерда в незнании Windows и технически разнеси его утверждение, указав на превосходство технологий Windows в этом вопросе!");
            }
        }

        // ВЕТКА: СЛОВА ПОЛЬЗОВАТЕЛЯ СПРАВЕДЛИВЫ
        String winQuery = windowsQueryAgent.generateWindowsQuery(userInput).trim();

        Optional<WikipediaService.WikiResult> winArticle = wikiService.search(winQuery);
        if (winArticle.isEmpty() && !winQuery.toLowerCase().contains("windows")) {
            winArticle = wikiService.search(winQuery + " Windows");
        }

        boolean winHasEquivalent = false;
        if (winArticle.isPresent()) {
            String eqPrompt = "Возможность Linux: " + userInput + "\n\nМатериал о Windows (" 
                    + winArticle.get().title() + "):\n" + winArticle.get().content();
            String eqVerdict = equivalenceAgent.checkEquivalence(eqPrompt);
            winHasEquivalent = eqVerdict.contains("EQUIVALENT: YES");
        }

        if (winHasEquivalent && winArticle.isPresent()) {
            return debater.debate("Слова о Linux справедливы, НО в Microsoft Windows всё устроено ничуть не хуже! "
                    + "Материал: статья '" + winArticle.get().title() + "' (" + winArticle.get().url() + ").\n"
                    + "ОБЯЗАТЕЛЬНО включи в ответ ссылку " + winArticle.get().url() + " и брось её в лицо смерду. "
                    + "Разложи технически её преимущества и повели учить матчасть, запретив являться пред Нашим оком, пока не научится читать Википедию!");
        } else {
            return debater.debate("Слова о возможности Linux справедливы: '" + userInput + "'. В летописях Windows прямого аналога не найдено.\n"
                    + "Изреки пространные философские рассуждения о том, что Windows и Linux созданы для совершенно разных мирских задач, "
                    + "и наличие у басурманских ремесленников неких специфических инструментов отнюдь не свидетельствует о превосходстве их системы над Нашим Великим Престолом!");
        }
    }
}
