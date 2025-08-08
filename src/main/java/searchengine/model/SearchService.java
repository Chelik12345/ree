package searchengine.model;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import searchengine.repository.IndexRepository;
import searchengine.repository.LemmaRepository;
import searchengine.repository.PageRepository;

import javax.naming.directory.SearchResult;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SearchService {

    private final LemmaRepository lemmaRepository;
    private final IndexRepository indexRepository;
    private final PageRepository pageRepository;
    private final LemmaFinder lemmaFinder;

    public List<SearchResult> search(String query, String siteUrl) {
        // 1. Лемматизация
        Map<String, Integer> lemmasFromQuery = lemmaFinder.collectLemmas(query);

        if (lemmasFromQuery.isEmpty()) {
            return Collections.emptyList();
        }

        // 2. Загружаем из БД только существующие леммы
        List<Lemma> foundLemmas = lemmaRepository.findByLemmaIn((List<String>) lemmasFromQuery.keySet());

        if (foundLemmas.isEmpty()) {
            return Collections.emptyList();
        }

        // 5. Пересечение страниц
        Set<Page> resultPages = null;
        for (Lemma lemma : foundLemmas) {
            List<Index> lemmaIndexes = indexRepository.findByLemma(lemma);
            Set<Page> pages = lemmaIndexes.stream().map(Index::getPage).collect(Collectors.toSet());

            if (resultPages == null) {
                resultPages = pages;
            } else {
                resultPages.retainAll(pages);
            }

            if (resultPages.isEmpty()) break;
        }

        if (resultPages == null || resultPages.isEmpty()) {
            return Collections.emptyList();
        }

        // 6. Расчёт релевантности
        Map<Page, Double> absRel = new HashMap<>();
        double maxAbsRel = 0;
        for (Page page : resultPages) {
            double abs = 0;
            for (Lemma lemma : foundLemmas) {
                Index index = (Index) indexRepository.findByPageAndLemma(page, lemma);
                if (index != null) {
                    abs += index.getRank();
                }
            }
            absRel.put(page, abs);
            if (abs > maxAbsRel) {
                maxAbsRel = abs;
            }
        }

        // 7. Формируем ответ
        List<SearchResult> results = new ArrayList<>();
        for (Page page : resultPages) {
            double relative = absRel.get(page) / maxAbsRel;
            String snippet = makeSnippet(page.getContent(), lemmasFromQuery.keySet());

         ;
        }
        return results;
    }

    private String extractTitle(String html) {
        String title = html.replaceAll("(?s).*<title>(.*?)</title>.*", "$1");
        return title.isBlank() ? "Без названия" : title;
    }

    private String makeSnippet(String content, Set<String> lemmas) {
        String text = content.replaceAll("<[^>]+>", " ");
        for (String lemma : lemmas) {
            text = text.replaceAll("(?i)\\b" + lemma + "\\b", "<b>" + lemma + "</b>");
        }
        return text.length() > 200 ? text.substring(0, 200) + "..." : text;
    }
}
