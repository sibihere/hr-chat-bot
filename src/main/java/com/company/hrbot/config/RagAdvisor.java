package com.company.hrbot.config;

import com.company.hrbot.service.RetrievalService;

import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class RagAdvisor implements BaseAdvisor {

    private static final int ORDER = 0;

    private final RetrievalService retrievalService;

    public RagAdvisor(RetrievalService retrievalService) {
        this.retrievalService = retrievalService;
    }

    @Override
    public @NonNull String getName() {
        return "EnhancedRagAdvisor";
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public @NonNull ChatClientRequest before(ChatClientRequest request, @NonNull AdvisorChain chain) {
        String originalQuery = request.prompt().getUserMessage().getText();
        List<Document> documents = retrievalService.retrieve(originalQuery);

        Map<String, Object> context = new HashMap<>(request.context());
        context.put(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS, documents);
        context.put("original_query", originalQuery);

        String docContext = documents.stream()
                .map(Document::getText)
                .collect(Collectors.joining(System.lineSeparator()));

        String augmentedText = """
                %s

                Context information is below, surrounded by ---------------------

                ---------------------
                %s
                ---------------------

                Given the context and provided history information and not prior knowledge,
                reply to the user comment. If the answer is not in the context, inform
                the user that you can't answer the question.
                """.formatted(originalQuery, docContext);

        return request.mutate()
                .prompt(request.prompt().augmentUserMessage(augmentedText))
                .context(context)
                .build();
    }

    @Override
    public @NonNull ChatClientResponse after(@NonNull ChatClientResponse response, @NonNull AdvisorChain chain) {
        return response;
    }
}
