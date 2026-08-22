package com.skala.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skala.helpdesk.chat.HelpDeskService;
import com.skala.helpdesk.eval.GoldenCase;
import com.skala.helpdesk.eval.GoldenSet;
import java.io.InputStream;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class GoldenSetTests {

    @Autowired HelpDeskService service;
    @Autowired GoldenSet goldenSet;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @TestFactory
    Stream<DynamicTest> offlineGoldenSetPassesQualityContract() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/golden-set.json")) {
            List<GoldenCase> cases = objectMapper.readValue(input, new TypeReference<>() {});
            return cases.stream().map(expected -> DynamicTest.dynamicTest(expected.id(), () -> {
                var result = goldenSet.evaluate(expected,
                        service.ask(expected.question(), "demo-user", "golden-" + expected.id()));
                assertThat(result.failures()).as("골든셋 실패: %s", result).isEmpty();
            }));
        }
    }
}
