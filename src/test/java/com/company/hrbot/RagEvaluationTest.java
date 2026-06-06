package com.company.hrbot;

import com.company.hrbot.service.RetrievalService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RagEvaluationTest {

    @Autowired
    private RetrievalService retrievalService;

    @Autowired
    private ChatModel chatModel;

    private List<QueryEvalCase> testCases;

    @BeforeAll
    void loadDataset() throws Exception {
        var resource = new ClassPathResource("rag-test-dataset.json");
        var mapper = new ObjectMapper();
        testCases = mapper.readValue(resource.getInputStream(), new TypeReference<>() {
        });
    }

    static class QueryEvalCase {
        public String id;
        public String query;
        public List<String> expectedDocuments;
        public List<String> expectedFacts;
        public String groundTruth;
        public String category;
        public String difficulty;
    }

    static class EvalResult {
        String id;
        String query;
        String category;
        String difficulty;
        List<Document> retrieved;
        boolean expectedDocsFound;
        int expectedDocumentMatchCount;
        int factsCovered;
        int totalFacts;
        double llmRelevanceScore;
        double llmFaithfulnessScore;
        boolean groundTruthCovered;
        String llmRelevanceRationale;
        boolean passed;
        List<String> failures;

        EvalResult(String id, String query, String category, String difficulty) {
            this.id = id;
            this.query = query;
            this.category = category;
            this.difficulty = difficulty;
            this.failures = new ArrayList<>();
        }
    }

    @Test
    @DisplayName("RAG Evaluation - Full Report")
    void evaluateFullReport() {
        var results = new ArrayList<EvalResult>();
        int passed = 0;
        int total = testCases.size();

        System.out.println("=" .repeat(120));
        System.out.println("RAG EVALUATION REPORT");
        System.out.println("=" .repeat(120));
        System.out.printf("%-8s %-50s %-12s %-10s %-10s %-10s %-10s %-8s%n",
                "Test ID", "Query", "Category", "Difficulty", "Score", "Coverage", "Precision", "Status");
        System.out.println("-".repeat(120));

        for (var testCase : testCases) {
            var result = evaluateQuery(testCase);
            results.add(result);
            if (result.passed) passed++;

            String status = result.passed ? "PASS" : "FAIL";
            String coverage = result.totalFacts > 0
                    ? (result.factsCovered * 100 / result.totalFacts) + "%"
                    : "N/A";
            String precision = testCase.expectedDocuments.isEmpty()
                    ? (result.retrieved.isEmpty() ? "CORRECT" : "FALSE+")
                    : result.expectedDocumentMatchCount + "/" + result.retrieved.size();

            System.out.printf("%-8s %-50s %-12s %-10s %-10.2f %-10s %-10s %-8s%n",
                    result.id,
                    truncate(result.query),
                    result.category,
                    result.difficulty,
                    result.llmRelevanceScore,
                    coverage,
                    precision,
                    status);
            if (!result.passed) {
                result.failures.forEach(f -> System.out.printf("  %-8s %s%n", "", "  \u2716 " + f));
            }
        }

        System.out.println("=" .repeat(120));
        System.out.printf("Overall: %d/%d passed (%.1f%%)\n", passed, total, (passed * 100.0 / total));
        System.out.printf("Average Relevance Score: %.2f\n",
                results.stream().mapToDouble(r -> r.llmRelevanceScore).average().orElse(0));
        System.out.printf("Average Faithfulness Score: %.2f\n",
                results.stream().filter(r -> r.llmFaithfulnessScore >= 0)
                        .mapToDouble(r -> r.llmFaithfulnessScore).average().orElse(0));
        System.out.printf("Average Fact Coverage: %.1f%%\n",
                results.stream().filter(r -> r.totalFacts > 0)
                        .mapToDouble(r -> r.factsCovered * 100.0 / r.totalFacts).average().orElse(0));
        System.out.println();

        System.out.println("--- Breakdown by Category ---");
        for (var cat : List.of("direct", "cross-reference", "comparative", "reasoning", "edge-case", "negative")) {
            var catResults = results.stream().filter(r -> r.category.equals(cat)).toList();
            if (catResults.isEmpty()) continue;
            long catPassed = catResults.stream().filter(r -> r.passed).count();
            System.out.printf("  %-20s %d/%d passed (%.1f%%) | Avg Relevance: %.2f%n",
                    cat, catPassed, catResults.size(),
                    (catPassed * 100.0 / catResults.size()),
                    catResults.stream().mapToDouble(r -> r.llmRelevanceScore).average().orElse(0));
        }

        System.out.println();
        System.out.println("--- Breakdown by Difficulty ---");
        for (var diff : List.of("easy", "medium", "hard")) {
            var diffResults = results.stream().filter(r -> r.difficulty.equals(diff)).toList();
            if (diffResults.isEmpty()) continue;
            long diffPassed = diffResults.stream().filter(r -> r.passed).count();
            System.out.printf("  %-10s %d/%d passed (%.1f%%) | Avg Relevance: %.2f%n",
                    diff, diffPassed, diffResults.size(),
                    (diffPassed * 100.0 / diffResults.size()),
                    diffResults.stream().mapToDouble(r -> r.llmRelevanceScore).average().orElse(0));
        }
        System.out.println("=" .repeat(120));

        assertThat(passed)
                .as("Overall pass rate: %d/%d (%.1f%%) - below threshold", passed, total, (passed * 100.0 / total))
                .isGreaterThanOrEqualTo((int) Math.ceil(total * 0.7));
    }

    private EvalResult evaluateQuery(QueryEvalCase testCase) {
        var result = new EvalResult(testCase.id, testCase.query, testCase.category, testCase.difficulty);

        try {
            result.retrieved = retrievalService.retrieve(testCase.query);

            if (testCase.category.equals("negative")) {
                if (result.retrieved.isEmpty()) {
                    result.llmRelevanceScore = 0.0;
                    result.passed = true;
                    return result;
                }
                result.llmRelevanceScore = evaluateNegativeRelevance(testCase, result);
                result.passed = result.failures.isEmpty();
                return result;
            }

            evaluateDocumentRetrieval(testCase, result);
            evaluateFactCoverage(testCase, result);
            evaluateLLMRelevance(testCase, result);
            evaluateFaithfulness(testCase, result);
            evaluateGroundTruthCoverage(testCase, result);

            result.passed = result.failures.isEmpty()
                    && result.llmRelevanceScore >= thresholdForDifficulty(testCase.difficulty);

        } catch (Exception e) {
            result.failures.add("Exception: " + e.getMessage());
            result.passed = false;
        }

        return result;
    }

    private double thresholdForDifficulty(String difficulty) {
        return switch (difficulty) {
            case "easy" -> 0.85;
            case "medium" -> 0.75;
            case "hard" -> 0.65;
            default -> 0.70;
        };
    }

    private void evaluateDocumentRetrieval(QueryEvalCase testCase, EvalResult result) {
        if (testCase.expectedDocuments.isEmpty()) return;

        var retrievedDocNames = result.retrieved.stream()
                .map(d -> (String) d.getMetadata().getOrDefault("documentName", ""))
                .filter(n -> !n.isEmpty())
                .distinct()
                .toList();

        var matchedDocs = testCase.expectedDocuments.stream()
                .filter(ed -> retrievedDocNames.stream().anyMatch(rn -> rn.contains(ed) || ed.contains(rn)))
                .count();

        result.expectedDocsFound = matchedDocs > 0;
        result.expectedDocumentMatchCount = (int) matchedDocs;

        if (matchedDocs == 0) {
            result.failures.add("No expected documents retrieved. Expected: " + testCase.expectedDocuments
                    + ", Got: " + retrievedDocNames);
        }
    }

    private void evaluateFactCoverage(QueryEvalCase testCase, EvalResult result) {
        if (testCase.expectedFacts.isEmpty()) return;

        result.totalFacts = testCase.expectedFacts.size();
        var retrievedText = result.retrieved.stream()
                .map(Document::getText)
                .collect(Collectors.joining(" "));

        for (var fact : testCase.expectedFacts) {
            var keywords = fact.toLowerCase().split("[^a-z0-9]+");
            var meaningfulKeywords = java.util.Arrays.stream(keywords)
                    .filter(kw -> kw.length() > 3)
                    .toArray(String[]::new);
            if (meaningfulKeywords.length == 0) {
                result.factsCovered++;
                continue;
            }
            int matchCount = 0;
            for (var kw : meaningfulKeywords) {
                if (retrievedText.toLowerCase().contains(kw)) {
                    matchCount++;
                }
            }
            double keywordScore = matchCount / (double) meaningfulKeywords.length;
            if (keywordScore > 0.3) {
                result.factsCovered++;
            } else {
                result.failures.add("Fact not covered: \"" + fact + "\"");
            }
        }
    }

    private void evaluateLLMRelevance(QueryEvalCase testCase, EvalResult result) {
        var context = result.retrieved.stream()
                .map(Document::getText)
                .collect(Collectors.joining("\n---\n"));

        if (context.isBlank()) {
            result.llmRelevanceScore = 0.0;
            result.failures.add("No context retrieved to evaluate relevance");
            return;
        }

        var prompt = """
                Evaluate the relevance of the provided context to the given query.
                
                Query: %s
                
                Context:
                %s
                
                First, briefly explain your reasoning (one sentence).
                Then, on the last line, output ONLY a single number between 0.0 and 1.0 representing how well
                the context answers the query. Consider: does the context contain the information needed?
                Is it directly about the topic? Are there multiple relevant passages?
                """.formatted(testCase.query, context);

        try {
            var response = chatModel.call(prompt).trim();
            var lines = response.split("\n");
            double score = 0.0;
            for (var line : lines) {
                line = line.trim();
                try {
                    score = Double.parseDouble(line);
                    break;
                } catch (NumberFormatException ignored) {}
            }
            result.llmRelevanceScore = Math.clamp(score, 0, 1);
            if (true) {
                result.llmRelevanceRationale = lines.length > 0 ? lines[0] : "";
            }
        } catch (Exception e) {
            result.llmRelevanceScore = 0.0;
            result.failures.add("LLM relevance evaluation failed: " + e.getMessage());
        }
    }

    private void evaluateFaithfulness(QueryEvalCase testCase, EvalResult result) {
        if (testCase.groundTruth == null || testCase.groundTruth.isBlank() || result.retrieved.isEmpty()) {
            result.llmFaithfulnessScore = -1;
            return;
        }

        var context = result.retrieved.stream()
                .map(Document::getText)
                .collect(Collectors.joining("\n---\n"));

        var prompt = """
                Given the following context and a ground truth answer, evaluate whether the context
                faithfully supports the answer (i.e., the answer does not contradict or invent facts
                beyond what the context provides).
                
                Context:
                %s
                
                Ground Truth Answer:
                %s
                
                On the last line, output ONLY a single number between 0.0 and 1.0:
                - 1.0 if the context fully and accurately supports the ground truth
                - 0.5 if partially supported
                - 0.0 if the context contradicts or does not support the ground truth
                """.formatted(context, testCase.groundTruth);

        try {
            var response = chatModel.call(prompt).trim();
            for (var line : response.split("\n")) {
                try {
                    result.llmFaithfulnessScore = Double.parseDouble(line.trim());
                    break;
                } catch (NumberFormatException ignored) {}
            }
            if (result.llmFaithfulnessScore < 0) result.llmFaithfulnessScore = 0;
        } catch (Exception e) {
            result.llmFaithfulnessScore = 0;
        }
    }

    private void evaluateGroundTruthCoverage(QueryEvalCase testCase, EvalResult result) {
        if (testCase.groundTruth == null || testCase.groundTruth.isBlank()) return;

        var retrievedText = result.retrieved.stream()
                .map(Document::getText)
                .collect(Collectors.joining(" "));

        if (retrievedText.isBlank()) {
            result.groundTruthCovered = false;
            result.failures.add("No context retrieved to compare ground truth");
            return;
        }

        var prompt = """
                On a scale of 0.0 to 1.0, how much of the expected answer is covered or supported by the context?
                Consider: the context may contain partial but useful information.
                Output ONLY a single number on the last line.
                
                Context: %s
                
                Expected answer: %s
                """.formatted(
                        retrievedText.length() > 4000 ? retrievedText.substring(0, 4000) : retrievedText,
                        testCase.groundTruth);

        try {
            var response = chatModel.call(prompt).trim();
            double score = 0.0;
            for (var line : response.split("\n")) {
                try {
                    score = Double.parseDouble(line.trim());
                    break;
                } catch (NumberFormatException ignored) {}
            }
            score = Math.clamp(score, 0, 1);
            result.groundTruthCovered = score >= 0.3;
            if (!result.groundTruthCovered) {
                result.failures.add("Ground truth coverage score %.2f < 0.3".formatted(score));
            }
        } catch (Exception e) {
            result.groundTruthCovered = false;
            result.failures.add("Ground truth evaluation failed: " + e.getMessage());
        }
    }

    private double evaluateNegativeRelevance(QueryEvalCase testCase, EvalResult result) {
        var context = result.retrieved.stream()
                .map(Document::getText)
                .collect(Collectors.joining("\n---\n"));

        var prompt = """
                The following query should NOT be answerable from the provided vector store context.
                Query: %s
                
                Retrieved Context:
                %s
                
                Does the retrieved context actually answer the query or is it irrelevant?
                On the last line, output ONLY a single number 0.0 if the context is irrelevant (correct behavior
                since no matching policy exists) or 1.0 if the context IS relevant (incorrect retrieval).
                """.formatted(testCase.query, context);

        try {
            var response = chatModel.call(prompt).trim();
            for (var line : response.split("\n")) {
                try {
                    double score = Double.parseDouble(line.trim());
                    if (score > 0.5) {
                        result.failures.add("Negative test: retrieved relevant context when none expected");
                    }
                    return score;
                } catch (NumberFormatException ignored) {}
            }
        } catch (Exception e) {
            result.failures.add("Negative evaluation failed: " + e.getMessage());
        }
        return 0.0;
    }

    List<QueryEvalCase> testCaseProvider() {
        return testCases;
    }

    private static String truncate(String s) {
        return s.length() <= 48 ? s : s.substring(0, 48 - 3) + "...";
    }
}
