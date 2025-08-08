package searchengine.repository;


import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import searchengine.model.Index;
import searchengine.model.Lemma;
import searchengine.model.Page;

import java.util.List;

public interface IndexRepository extends JpaRepository<Index, Integer> {

    // Получить записи по странице и лемме
    List<Index> findByPageAndLemma(Page page, Lemma lemma);

    // Получить rank по странице и лемме
    @Query("SELECT i.rank FROM Index i WHERE i.page = :page AND i.lemma = :lemma")
    Float getRank(Page page, Lemma lemma);

    // Получить все записи для страницы
    List<Index> findByPage(Page page);

    List<Index> findByLemma(Lemma lemma);
}
