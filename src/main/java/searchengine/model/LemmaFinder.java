package searchengine.model;

import java.util.*;
import java.util.regex.Pattern;

public class LemmaFinder {

    // Простейший набор стоп-слов
    private static final Set<String> STOP_WORDS = Set.of(
            "и", "в", "во", "не", "что", "он", "на", "я",
            "с", "со", "как", "а", "то", "все", "она",
            "так", "его", "но", "да", "ты", "к", "у",
            "же", "вы", "за", "бы", "по", "ее", "мне"
    );

    private static final Pattern WORD_PATTERN = Pattern.compile("[а-яА-ЯёЁ]+");

    public Map<String, Integer> collectLemmas(String text) {
        Map<String, Integer> lemmas = new HashMap<>();
        text = text.toLowerCase();

        var matcher = WORD_PATTERN.matcher(text);
        while (matcher.find()) {
            String word = matcher.group();
            if (!STOP_WORDS.contains(word)) {
                lemmas.put(word, lemmas.getOrDefault(word, 0) + 1);
            }
        }
        return lemmas;
    }
}
