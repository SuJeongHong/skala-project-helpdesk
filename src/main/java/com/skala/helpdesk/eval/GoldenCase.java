package com.skala.helpdesk.eval;

import java.util.List;

public record GoldenCase(String id, String question, List<String> requiredKeywords,
                         String requiredSource, boolean toolExpected, List<String> forbiddenKeywords) {}
