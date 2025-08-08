package searchengine.model;

import searchengine.repository.PageRepository;

import javax.persistence.*;

@Entity
@Table(name = "`index`") // потому что index — ключевое слово в SQL
public class Index {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne
    @JoinColumn(name = "page_id", nullable = false)
    private Page page;

    @ManyToOne
    @JoinColumn(name = "lemma_id", nullable = false)
    private Lemma lemma;

    @Column(nullable = false)
    private float rank;

    public double getRank() {
        return 0;
    }

    private PageRepository pageRepository;

    public Page getPage(int pageId) {
        return pageRepository.findById((long) pageId)
                .orElseThrow(() -> new RuntimeException("Page not found with ID: " + pageId));
    }

}
