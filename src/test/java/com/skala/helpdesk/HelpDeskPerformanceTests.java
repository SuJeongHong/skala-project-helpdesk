package com.skala.helpdesk;

import static org.assertj.core.api.Assertions.assertThat;

import com.skala.helpdesk.chat.HelpDeskService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class HelpDeskPerformanceTests {

    @Autowired HelpDeskService service;

    @Test
    void localNonStreamingP95IsBelowFiveSeconds() {
        List<Long> elapsed = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            long started = System.nanoTime();
            service.ask("반품 규정을 알려줘", "perf-user", "perf-" + i);
            elapsed.add((System.nanoTime() - started) / 1_000_000);
        }
        Collections.sort(elapsed);
        long p95 = elapsed.get((int) Math.ceil(elapsed.size() * 0.95) - 1);
        assertThat(p95).as("local fallback P95(ms)").isLessThanOrEqualTo(5000);
    }
}
