package com.init.kwave.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

class LocalSemanticSearchTest {
    @TempDir Path temp;
    ObjectMapper mapper=new ObjectMapper();
    Path index(String model,List<LocalSemanticSearch.Document> docs)throws Exception {
        Path file=temp.resolve("index.jsonl");StringBuilder text=new StringBuilder(mapper.writeValueAsString(Map.of("model",model,"dimensions",2,"builtAt","2026-11-18"))+"\n");
        for(var doc:docs)text.append(mapper.writeValueAsString(doc)).append('\n');Files.writeString(file,text);return file;
    }
    LocalSemanticSearch.Document doc(String lang,String type,int id,List<String> genres,double[] vector){return new LocalSemanticSearch.Document(lang,type,id,id,"Title "+id,"Recorded description",genres,null,null,null,vector);}
    @Test void disabledDoesNotLoadIndexOrContactModel()throws Exception {
        var s=new LocalSemanticSearch(mapper,false,index("test",List.of(doc("en","movie",1,List.of("ROMANCE"),new double[]{1,0}))).toString(),"test",1,.6);
        assertThat(s.ready()).isFalse();assertThat(s.search("romance","en",CatalogIntent.parse("recommend romance movie"))).isEmpty();
    }
    @Test void invalidModelDimensionsAndNonFiniteOrZeroVectorsAreRejected()throws Exception {
        var file=index("other",List.of(doc("en","movie",1,List.of(),new double[]{1,0})));
        assertThat(new LocalSemanticSearch(mapper,true,file.toString(),"test",1,.6).ready()).isFalse();
        file=index("test",List.of(doc("en","movie",1,List.of(),new double[]{0,0})));
        assertThat(new LocalSemanticSearch(mapper,true,file.toString(),"test",1,.6).ready()).isFalse();
        assertThatThrownBy(()->LocalSemanticSearch.normalize(new double[]{Double.NaN,1})).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->LocalSemanticSearch.normalize(new double[]{Double.POSITIVE_INFINITY})).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void actualLoopbackEmbeddingContractFiltersDomainGenreLanguageAndCachesQuery()throws Exception {
        AtomicInteger calls=new AtomicInteger();var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/embed",exchange->{calls.incrementAndGet();var body=mapper.readTree(exchange.getRequestBody());assertThat(body.get("model").asText()).isEqualTo("test");byte[] response="{\"model\":\"test\",\"embeddings\":[[1,0]]}".getBytes();exchange.getResponseHeaders().add("Content-Type","application/json");exchange.sendResponseHeaders(200,response.length);exchange.getResponseBody().write(response);exchange.close();});server.start();
        try {
            Path path=index("test",List.of(doc("en","movie",1,List.of("ROMANCE"),new double[]{1,0}),doc("en","song",2,List.of("ROMANCE"),new double[]{1,0}),doc("ja","movie",3,List.of("ROMANCE"),new double[]{1,0}),doc("en","movie",4,List.of("HORROR"),new double[]{1,0}),doc("en","movie",5,List.of("ROMANCE"),new double[]{0,1})));
            var service=new LocalSemanticSearch(mapper,true,path.toString(),"test",server.getAddress().getPort(),.6);
            var intent=CatalogIntent.parse("recommend romance movie without horror");
            assertThat(service.search("a gentle romance","en",intent)).extracting(h->h.document().domainId()).containsExactly(1);
            service.search("a gentle romance","en",intent);assertThat(calls).hasValue(1);
        }finally{server.stop(0);}
    }
    @Test void unavailableLocalModelFallsBackWithoutThrowing()throws Exception {
        var service=new LocalSemanticSearch(mapper,true,index("test",List.of(doc("en","movie",1,List.of("ROMANCE"),new double[]{1,0}))).toString(),"test",1,.6);
        assertThat(service.search("romance","en",CatalogIntent.parse("recommend romance movie"))).isEmpty();
    }
    @Test void supportsGenerationAndGroupHardFilters() {
        var solo=new LocalSemanticSearch.Document("en","idol",1,1,"Solo","text",List.of(),null,"4세대",false,new double[]{1,0});
        assertThat(LocalSemanticSearch.matches(solo,CatalogIntent.parse("recommend 4th gen groups"))).isFalse();
        assertThat(LocalSemanticSearch.matches(solo,CatalogIntent.parse("recommend 3rd gen solo artists"))).isFalse();
    }
}

