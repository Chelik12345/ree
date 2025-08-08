package searchengine.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import searchengine.model.Lemma;
import searchengine.model.Site;

import java.util.List;

public interface LemmaRepository extends JpaRepository<Lemma, Integer> {

    // Найти леммы по списку строк
    List<Lemma> findByLemmaIn(List<String> lemmas);

    // Получить частоту леммы
    @Query("SELECT l.frequency FROM Lemma l WHERE l.lemma = :lemma")
    Integer getFrequency(String lemma);

    // Получить леммы по сайту и слову
    List<Lemma> findBySiteAndLemma(Site site, String lemma);
}
