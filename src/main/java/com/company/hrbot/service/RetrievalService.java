package com.company.hrbot.service;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RetrievalService {

    private final SearchRequest searchRequest;
    private final VectorStore vectorStore;

    public RetrievalService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
        this.searchRequest = SearchRequest.builder()
                .similarityThreshold(0.55)
                .topK(10)
                .build();
    }

    public List<Document> retrieve(String query) {
        var searchToUse = SearchRequest.from(this.searchRequest)
                .query(query)
                .build();
        return this.vectorStore.similaritySearch(searchToUse);
    }
}
