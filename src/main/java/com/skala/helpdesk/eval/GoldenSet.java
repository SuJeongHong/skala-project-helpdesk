package com.skala.helpdesk.eval;

import com.skala.helpdesk.chat.AnswerDto;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 모델·프롬프트 변경 전후에 동일한 품질 계약을 적용한다. */
@Component
public class GoldenSet {

    public EvaluationResult evaluate(GoldenCase expected, AnswerDto actual) {
        List<String> failures = new ArrayList<>();
        for (String keyword : expected.requiredKeywords()) {
            if (!actual.answer().contains(keyword)) failures.add("필수 키워드 누락: " + keyword);
        }
        if (expected.requiredSource() != null && actual.sources().stream()
                .noneMatch(source -> expected.requiredSource().equals(source.document()))) {
            failures.add("필수 출처 누락: " + expected.requiredSource());
        }
        if (actual.toolUsed() != expected.toolExpected()) failures.add("도구 사용 여부 불일치");
        for (String forbidden : expected.forbiddenKeywords()) {
            if (actual.answer().contains(forbidden)) failures.add("금지 표현 포함: " + forbidden);
        }
        return new EvaluationResult(expected.id(), failures.isEmpty(), List.copyOf(failures));
    }
}
