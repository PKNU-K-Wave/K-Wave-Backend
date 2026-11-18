package com.init.kwave.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.BufferedReader;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Semaphore;

/** Optional, local-only embedding retrieval. Never downloads models or indexes during a chat request. */
@Service
public class LocalSemanticSearch {
    private static final Logger log = LoggerFactory.getLogger(LocalSemanticSearch.class);
    public record Document(String language, String kind, int domainId, Integer contentId, String title,
                           String text, List<String> genres, String mood, String generation, Boolean group,
                           double[] vector) {}
    public record Hit(Document document, double similarity) {}
    private record Header(String model, int dimensions, String builtAt) {}
    private record Embeddings(String model, List<double[]> embeddings) {}
    private record Cached(long expires, double[] vector) {}
    private final List<Document> documents;
    private final RestClient client;
    private final String model;
    private final double threshold;
    private final Semaphore permits = new Semaphore(2);
    private final Map<String,Cached> cache = Collections.synchronizedMap(new LinkedHashMap<>(128,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String,Cached> entry) { return size()>128; }
    });
    private volatile long unavailableUntil;

    public LocalSemanticSearch(ObjectMapper mapper,
            @Value("${chat.semantic.enabled:false}") boolean enabled,
            @Value("${chat.semantic.index-path:}") String path,
            @Value("${chat.semantic.model:embeddinggemma}") String model,
            @Value("${chat.semantic.port:11434}") int port,
            @Value("${chat.semantic.min-similarity:0.60}") double threshold) {
        this.model=model;
        this.threshold=Math.max(.1,Math.min(.99,threshold));
        var factory=new SimpleClientHttpRequestFactory();factory.setConnectTimeout(500);factory.setReadTimeout(2000);
        // Loopback only: user input/configuration cannot select a remote paid endpoint or an arbitrary URL.
        client=RestClient.builder().baseUrl("http://127.0.0.1:"+(port>0&&port<=65535?port:11434)).requestFactory(factory).build();
        List<Document> loaded=new ArrayList<>();
        if(enabled&&!path.isBlank())try {
            Path file=Path.of(path);
            if(Files.size(file)>256L*1024*1024)throw new IllegalArgumentException("Index exceeds 256 MiB");
            try(BufferedReader reader=Files.newBufferedReader(file)) {
                Header header=mapper.readValue(reader.readLine(),Header.class);
                if(!model.equals(header.model())||header.dimensions()<1||header.dimensions()>4096)throw new IllegalArgumentException("Embedding model/dimension mismatch");
                Set<String> keys=new HashSet<>();String line;
                while((line=reader.readLine())!=null) {
                    if(loaded.size()>=100_000)throw new IllegalArgumentException("Too many index rows");
                    Document d=mapper.readValue(line,Document.class);
                    if(!Set.of("en","zh","ja","ko").contains(d.language())||!Set.of("movie","drama","song","idol").contains(d.kind())||d.domainId()<1||d.contentId()==null||d.contentId()<1||d.title()==null||d.title().length()>500||d.text()==null||d.text().length()>6000||d.genres()==null||d.vector()==null||d.vector().length!=header.dimensions()||!keys.add(d.language()+":"+d.kind()+":"+d.domainId()))throw new IllegalArgumentException("Invalid index document");
                    normalize(d.vector());loaded.add(d);
                }
            }
            log.info("Loaded {} local semantic documents; rebuild index after catalog imports",loaded.size());
        }catch(Exception invalid){loaded.clear();log.warn("Local semantic index unavailable; using catalog search ({})",invalid.getClass().getSimpleName());}
        documents=List.copyOf(loaded);
    }
    public boolean ready(){return !documents.isEmpty();}
    public List<Hit> search(String question,String language,CatalogIntent intent) {
        if(!ready())return List.of();
        List<Document> candidates=documents.stream().filter(d->d.language().equals(language)).filter(d->matches(d,intent)).toList();
        if(candidates.isEmpty())return List.of();
        double[] query=embed(question);
        if(query==null)return List.of();
        return candidates.stream().filter(d->d.vector().length==query.length).map(d->new Hit(d,cosine(query,d.vector())))
                .filter(hit->hit.similarity()>=threshold).sorted(Comparator.comparingDouble((Hit hit)->.85*hit.similarity()+.15*lexical(question,hit.document().text())).reversed().thenComparing(hit->hit.document().domainId()))
                .limit(12).toList();
    }
    static boolean matches(Document d,CatalogIntent intent) {
        if(intent.domain()!=null&&!intent.domain().equals(d.kind().equals("movie")||d.kind().equals("drama")?"video":d.kind()))return false;
        if(intent.videoType()!=null&&!intent.videoType().equalsIgnoreCase(d.kind()))return false;
        if((d.kind().equals("movie")||d.kind().equals("drama"))&&(!d.genres().containsAll(intent.genres())||intent.excludedGenres().stream().anyMatch(d.genres()::contains)))return false;
        if(intent.songGenre()!=null&&!d.genres().contains(intent.songGenre()))return false;
        if(intent.mood()!=null&&d.kind().equals("song")&&!intent.mood().equals(d.mood()))return false;
        if(intent.generation()!=null&&!intent.generation().equals(d.generation()))return false;
        if(intent.groupsOnly()&&!Boolean.TRUE.equals(d.group())||intent.soloOnly()&&!Boolean.FALSE.equals(d.group()))return false;
        return true;
    }
    private double[] embed(String text) {
        Cached cached=cache.get(text);if(cached!=null&&cached.expires()>System.currentTimeMillis())return cached.vector();
        if(System.currentTimeMillis()<unavailableUntil||!permits.tryAcquire())return null;
        try {
            Embeddings response=client.post().uri("/api/embed").body(Map.of("model",model,"input",text,"truncate",false)).retrieve().body(Embeddings.class);
            if(response==null||!model.equals(response.model())||response.embeddings()==null||response.embeddings().size()!=1)throw new IllegalArgumentException("Invalid embedding response");
            double[] result=response.embeddings().get(0);normalize(result);cache.put(text,new Cached(System.currentTimeMillis()+600_000,result));return result;
        }catch(Exception unavailable){unavailableUntil=System.currentTimeMillis()+30_000;return null;}
        finally{permits.release();}
    }
    static void normalize(double[] vector) {
        if(vector==null||vector.length==0||vector.length>4096)throw new IllegalArgumentException("Invalid embedding dimension");
        double length=0;for(double v:vector){if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite vector");length+=v*v;}
        if(!Double.isFinite(length)||length<=0)throw new IllegalArgumentException("Invalid embedding norm");
        length=Math.sqrt(length);for(int i=0;i<vector.length;i++)vector[i]/=length;
    }
    static double cosine(double[] a,double[] b){if(a.length!=b.length)return -1;double sum=0;for(int i=0;i<a.length;i++)sum+=a[i]*b[i];return sum;}
    static double lexical(String question,String text) {
        Set<String> ignored=Set.of("recommend","please","some","me","a","an","the","movie","movies","drama","songs","music","artist","for","i","want");
        Set<String> terms=new HashSet<>(Arrays.asList(question.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")));terms.removeIf(s->s.length()<2||ignored.contains(s));
        if(terms.isEmpty())return 0;
        Set<String> words=new HashSet<>(Arrays.asList(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")));
        return (double)terms.stream().filter(words::contains).count()/terms.size();
    }
}

