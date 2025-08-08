package searchengine.model;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SearchResult {
    private String uri;
    private String title;
    private String snippet;
    private double relevance;
}
