package com.skala.helpdesk.eval;

import java.util.List;

public record EvaluationResult(String id, boolean passed, List<String> failures) {}
