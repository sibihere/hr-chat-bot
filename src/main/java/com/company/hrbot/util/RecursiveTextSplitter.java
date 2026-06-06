package com.company.hrbot.util;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingRegistry;
import com.knuddels.jtokkit.api.EncodingType;

import org.springframework.ai.transformer.splitter.TextSplitter;

import java.util.ArrayList;
import java.util.List;

public class RecursiveTextSplitter extends TextSplitter {

    private static final int DEFAULT_CHUNK_SIZE = 600;

    private static final int MIN_CHUNK_TOKENS = 20;

    private static final List<String> DEFAULT_SEPARATORS = List.of(
            "\n\n", "\n", ". ", "! ", "? ", "; ", ", ", " "
    );

    private final EncodingRegistry registry = Encodings.newLazyEncodingRegistry();
    private final Encoding encoding = this.registry.getEncoding(EncodingType.CL100K_BASE);
    private final int chunkSize;
    private final int minChunkTokens;
    private final List<String> separators;

    public RecursiveTextSplitter() {
        this(DEFAULT_CHUNK_SIZE, MIN_CHUNK_TOKENS, DEFAULT_SEPARATORS);
    }

    public RecursiveTextSplitter(int chunkSize, int minChunkTokens, List<String> separators) {
        this.chunkSize = chunkSize;
        this.minChunkTokens = minChunkTokens;
        this.separators = separators;
    }

    @Override
    protected List<String> splitText(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> pieces = recursiveSplit(text, 0);
        return mergePieces(pieces);
    }

    private List<String> recursiveSplit(String text, int level) {
        int tokens = countTokens(text);
        if (tokens <= chunkSize || level >= separators.size()) {
            return List.of(text.trim());
        }

        String separator = separators.get(level);
        List<String> parts = splitPreservingSeparator(text, separator);
        List<String> result = new ArrayList<>();

        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            if (countTokens(trimmed) > chunkSize) {
                result.addAll(recursiveSplit(trimmed, level + 1));
            } else {
                result.add(trimmed);
            }
        }
        return result;
    }

    private List<String> splitPreservingSeparator(String text, String separator) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        while (true) {
            int idx = text.indexOf(separator, start);
            if (idx < 0) {
                String remaining = text.substring(start).trim();
                if (!remaining.isEmpty()) {
                    parts.add(remaining);
                }
                break;
            }
            String segment = text.substring(start, idx + separator.length()).trim();
            if (!segment.isEmpty()) {
                parts.add(segment);
            }
            start = idx + separator.length();
        }
        return parts;
    }

    private List<String> mergePieces(List<String> pieces) {
        List<String> merged = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int currentTokens = 0;

        for (String piece : pieces) {
            int pieceTokens = countTokens(piece);
            String separator = current.isEmpty() ? "" : "\n";
            int separatorTokens = separator.isEmpty() ? 0 : countTokens(separator);

            if (currentTokens + separatorTokens + pieceTokens <= chunkSize) {
                if (!current.isEmpty()) {
                    current.append(separator);
                }
                current.append(piece);
                currentTokens += separatorTokens + pieceTokens;
            } else {
                if (currentTokens >= minChunkTokens) {
                    merged.add(current.toString().trim());
                }
                current = new StringBuilder(piece);
                currentTokens = pieceTokens;
            }
        }
        if (currentTokens >= minChunkTokens) {
            merged.add(current.toString().trim());
        }
        return merged;
    }

    private int countTokens(String text) {
        return this.encoding.encode(text).size();
    }
}
