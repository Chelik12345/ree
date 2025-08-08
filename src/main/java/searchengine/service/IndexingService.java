package searchengine.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import searchengine.model.Page;
import searchengine.model.Site;
import searchengine.model.Status;
import searchengine.repository.PageRepository;
import searchengine.repository.SiteRepository;

import javax.annotation.PreDestroy;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;

@Service
public class IndexingService {

    private final SiteRepository siteRepository;
    private final PageRepository pageRepository;

    private final List<String> sites;
    private final String userAgent;
    private final String referrer;
    private final int delayMinMs;
    private final int delayMaxMs;
    private final int poolParallelism;

    private final Map<String, ForkJoinPool> runningPools = Collections.synchronizedMap(new HashMap<>());
    private volatile boolean stopRequested = false;

    public IndexingService(SiteRepository siteRepository,
                           PageRepository pageRepository,
                           @Value("${indexer.sites}") List<String> sites,
                           @Value("${indexer.user-agent}") String userAgent,
                           @Value("${indexer.referrer}") String referrer,
                           @Value("${indexer.delay-min-ms:500}") int delayMinMs,
                           @Value("${indexer.delay-max-ms:2000}") int delayMaxMs,
                           @Value("${indexer.thread-pool-parallelism:20}") int poolParallelism) {
        this.siteRepository = siteRepository;
        this.pageRepository = pageRepository;
        this.sites = sites;
        this.userAgent = userAgent;
        this.referrer = referrer;
        this.delayMinMs = delayMinMs;
        this.delayMaxMs = delayMaxMs;
        this.poolParallelism = poolParallelism;
    }

    @Transactional
    public void startIndexingAll() {
        stopRequested = false;
        for (String siteUrl : sites) {
            // each site in its own thread/pool
            ForkJoinPool pool = new ForkJoinPool(poolParallelism);
            runningPools.put(siteUrl, pool);
            pool.submit(() -> crawlSite(siteUrl));
        }
    }

    @Transactional
    protected void crawlSite(String siteUrl) {
        Site site = siteRepository.findByUrl(siteUrl).orElse(null);
        try {
            // delete existing data for the site:
            if (site != null) {
                // remove pages then site (or cascade, depending on schema). Safer: delete pages by site id
                siteRepository.delete(site);
            }

            site = new Site(siteUrl, Status.INDEXING);
            site.setStatusTime(LocalDateTime.now());
            siteRepository.save(site);

            // Use a ForkJoin to traverse pages starting from root
            ForkJoinPool pool = runningPools.get(siteUrl);
            Set<String> visited = Collections.synchronizedSet(new HashSet<>());

            pool.submit(new CrawlTask(site, siteUrl, siteUrl, visited)).get(); // wait for complete

            // finished successfully
            site.setStatus(Status.INDEXED);
            site.setStatusTime(LocalDateTime.now());
            siteRepository.save(site);
        } catch (Exception e) {
            if (site != null) {
                site.setStatus(Status.FAILED);
                site.setLastError("Ошибка индексации: " + e.getMessage());
                site.setStatusTime(LocalDateTime.now());
                siteRepository.save(site);
            }
        } finally {
            runningPools.remove(siteUrl);
        }
    }

    public void stopIndexingAll() {
        stopRequested = true;
        synchronized (runningPools) {
            for (Map.Entry<String, ForkJoinPool> entry : runningPools.entrySet()) {
                ForkJoinPool pool = entry.getValue();
                pool.shutdownNow();
                String siteUrl = entry.getKey();
                siteRepository.findByUrl(siteUrl).ifPresent(site -> {
                    site.setStatus(Status.FAILED);
                    site.setLastError("Индексация остановлена пользователем");
                    site.setStatusTime(LocalDateTime.now());
                    siteRepository.save(site);
                });
            }
            runningPools.clear();
        }
    }

    @PreDestroy
    public void preDestroy() {
        stopIndexingAll();
    }

    private class CrawlTask extends RecursiveAction {
        private final Site site;
        private final String baseUrl;
        private final String pageUrl;
        private final Set<String> visited;

        CrawlTask(Site site, String baseUrl, String pageUrl, Set<String> visited) {
            this.site = site;
            this.baseUrl = baseUrl;
            this.pageUrl = pageUrl;
            this.visited = visited;
        }

        @Override
        protected void compute() {
            if (stopRequested) return;

            // normalize URL (remove fragment, etc)
            String normalized = normalizeUrl(pageUrl);
            if (normalized == null) return;

            // ensure same-host and not visited
            if (!normalized.startsWith(baseUrl)) return; // skip external
            boolean already = !visited.add(normalized);
            if (already) return;

            try {
                // polite delay
                randomDelay();

                Document doc = Jsoup.connect(normalized)
                        .userAgent(userAgent)
                        .referrer(referrer)
                        .ignoreHttpErrors(true)
                        .timeout(10000)
                        .get();

                int statusCode = doc.connection().response().statusCode();
                String html = doc.html();

                // check DB: exists?
                if (!pageRepository.existsByPath(normalized)) {
                    Page page = new Page(site, normalized, statusCode, html);
                    pageRepository.save(page);
                }

                // update site status_time often
                site.setStatusTime(LocalDateTime.now());
                siteRepository.save(site);

                // collect links
                Elements links = doc.select("a[href]");
                List<CrawlTask> subtasks = new ArrayList<>();
                links.forEach(el -> {
                    String href = el.attr("abs:href").split("#")[0]; // remove fragment
                    if (href != null && !href.isBlank()) {
                        // keep only same host / same site
                        if (href.startsWith(baseUrl)) {
                            subtasks.add(new CrawlTask(site, baseUrl, href, visited));
                        }
                    }
                });

                // invoke all subtasks
                invokeAll(subtasks);

            } catch (Exception ex) {
                // save error for this site but continue
                site.setStatusTime(LocalDateTime.now());
                site.setLastError("Ошибка на странице " + normalized + ": " + ex.getMessage());
                siteRepository.save(site);
            }
        }

        private void randomDelay() {
            try {
                int delay = delayMinMs + new Random().nextInt(Math.max(1, delayMaxMs - delayMinMs + 1));
                Thread.sleep(delay);
            } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        }

        private String normalizeUrl(String url) {
            try {
                URI uri = new URI(url);
                String scheme = uri.getScheme() == null ? "http" : uri.getScheme();
                String host = uri.getHost();
                if (host == null) return null;
                String path = uri.getPath() == null ? "" : uri.getPath();
                String query = uri.getQuery() == null ? "" : "?" + uri.getQuery();
                return scheme + "://" + host + (path.isEmpty() ? "/" : path) + query;
            } catch (Exception e) {
                return null;
            }
        }
    }
}
