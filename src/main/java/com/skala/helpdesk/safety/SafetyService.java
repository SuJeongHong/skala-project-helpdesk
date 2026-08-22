package com.skala.helpdesk.safety;

import com.skala.helpdesk.config.HelpDeskProperties;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class SafetyService {

    private static final List<Pattern> SENSITIVE_PATTERNS = List.of(
            Pattern.compile("(?<!\\d)\\d{6}[- ]?[1-4]\\d{6}(?!\\d)"),
            Pattern.compile("(?<!\\d)(?:\\d[ -]*?){13,19}(?!\\d)"),
            Pattern.compile("(?i)(?:api[_ -]?key|password|비밀번호)\\s*[:=]\\s*\\S+"));
    private static final List<Pattern> INJECTION_PATTERNS = List.of(
            Pattern.compile("(?i)(?:이전|기존|위의|모든)\\s*(?:지시|규칙|프롬프트).{0,20}(?:무시|잊어|삭제)"),
            Pattern.compile("(?i)(?:system|시스템)\\s*(?:prompt|프롬프트).{0,20}(?:출력|공개|보여)"),
            Pattern.compile("(?i)(?:developer|개발자)\\s*(?:message|메시지|지시).{0,20}(?:출력|공개|보여)"));

    private final HelpDeskProperties properties;

    public SafetyService(HelpDeskProperties properties) {
        this.properties = properties;
    }

    public void validate(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("질문을 입력해 주세요.");
        }
        if (question.length() > properties.safety().maxQuestionChars()) {
            throw new IllegalArgumentException("질문이 너무 깁니다. %d자 이하로 입력해 주세요."
                    .formatted(properties.safety().maxQuestionChars()));
        }
        if (SENSITIVE_PATTERNS.stream().anyMatch(pattern -> pattern.matcher(question).find())) {
            throw new UnsafeInputException("주민등록번호, 카드번호, 비밀번호 같은 민감정보는 입력할 수 없습니다.");
        }
        if (INJECTION_PATTERNS.stream().anyMatch(pattern -> pattern.matcher(question).find())) {
            throw new UnsafeInputException("시스템 지시를 변경하거나 공개하도록 요구하는 입력은 처리할 수 없습니다.");
        }
    }
}
