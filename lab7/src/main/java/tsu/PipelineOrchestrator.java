package tsu;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.service.AiServices;
import tsu.Agents.*;

import java.util.Optional;

public class PipelineOrchestrator {

    private final WikipediaService wikiService;
    private final FactCheckerAgent factChecker;
    private final WindowsQueryAgent windowsQueryAgent;
    private final WindowsEquivalenceAgent equivalenceAgent;
    private final DebaterAgent debater;

    public PipelineOrchestrator(ChatLanguageModel model) {
        this.wikiService = new WikipediaService();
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
            wikiArticle = wikiService.search(userInput);
        }

        if (wikiArticle.isEmpty()) {
            return debater.debate("Пользователь дерзнул прийти с голословным славословием Linux: '" + userInput 
                    + "', но даже в Википедии о таком вздоре не слыхивали!\n"
                    + "Наведи царский гнев и хейт: обвини смерда в том, что он просто в жизни своей не видывал благословенной Microsoft Windows, где Нашим попечением всё давным-давно устроено совершенно и без изъянов!");
        }

        WikipediaService.WikiResult article = wikiArticle.get();
        String checkPrompt = "Слова пользователя: " + userInput + "\n\nТекст статьи из Википедии (" 
                + article.title() + "):\n" + article.content();
        String factVerdict = factChecker.checkFact(checkPrompt);

        boolean isConfirmed = factVerdict.contains("VERDICT: CONFIRMED");

        // ВЕТКА: ФАКТЫ НЕ ПОДТВЕРДИЛИСЬ (ВРАНЬЁ / ИСКАЖЕНИЕ)
        if (!isConfirmed) {
            if (wikiUrlOpt.isPresent()) {
                return debater.debate("Смерд подал Нам грамоту со ссылкой на Википедию (" + wikiUrlOpt.get() 
                        + "), дерзко заявляя: '" + userInput + "'. Однако в представленном тексте ('" + article.title() 
                        + "') подтверждения его словам нет!\n"
                        + "Обвини его в полнейшей безграмотности и неумении читать собственные пруфлинки. Изреки царское порицание!");
            } else {
                return debater.debate("Пользователь голословно расхваливал Linux: '" + userInput 
                        + "', но Мы уличили его в искажении фактов.\n"
                        + "Обрушь на него высочайший хейт: уличи в наглой лжи и объяви, что он просто ни разу не пользовался Microsoft Windows, где давно воцарился абсолютный порядок, стабильность и благодать!");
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
            return debater.debate("Слова о Linux справедливы, НО в Нашей Империи Microsoft Windows всё устроено ничуть не хуже, а то и благолепнее! "
                    + "Материал: статья '" + winArticle.get().title() + "' (" + winArticle.get().url() + ").\n"
                    + "ОБЯЗАТЕЛЬНО включи в ответ ссылку " + winArticle.get().url() + " и брось её в лицо смерду. "
                    + "Повели ему учить матчасть, читать сию грамоту и впредь не являться пред Нашим Августейшим оком, пока он, наконец, сам не научится нормально читать Википедию!");
        } else {
            return debater.debate("Слова о возможности Linux справедливы: '" + userInput + "'. В летописях Windows прямого аналога не найдено.\n"
                    + "Яви царскую милость и изреки пространные философские рассуждения о том, что Microsoft Windows и Linux созданы для совершенно разных мирских задач, "
                    + "и наличие у басурманских ремесленников неких специфических инструментов отнюдь не свидетельствует о превосходстве их системы над Нашим Великим Престолом!");
        }
    }
}
