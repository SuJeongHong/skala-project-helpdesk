package com.skala.helpdesk.config;

import com.skala.helpdesk.rag.IngestService;
import com.skala.helpdesk.rag.KnowledgeChunkRepository;
import com.skala.helpdesk.tools.Order;
import com.skala.helpdesk.tools.OrderRepository;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final KnowledgeChunkRepository chunks;
    private final IngestService ingest;
    private final OrderRepository orders;

    public DemoDataInitializer(KnowledgeChunkRepository chunks, IngestService ingest, OrderRepository orders) {
        this.chunks = chunks;
        this.ingest = ingest;
        this.orders = orders;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!chunks.existsBySource("return-policy.md")) {
            ingest.ingestText("return-policy.md", "반품·환불·교환 규정", "2026.08", "POLICY", "CS", """
                    반품 및 환불 규정
                    고객은 상품을 배송받은 날부터 7일 이내에 반품 또는 환불을 신청할 수 있습니다.
                    상품을 사용했거나 고객 책임으로 포장·구성품이 훼손된 경우에는 반품할 수 없습니다.
                    단순 변심 반품의 왕복 배송비는 고객이 부담합니다. 상품 하자나 오배송이면 회사가 배송비를 부담합니다.
                    표시·광고 내용과 다르거나 계약 내용과 다르게 이행된 상품은 배송일로부터 3개월 이내,
                    또는 그 사실을 안 날부터 30일 이내에 환불을 신청할 수 있습니다.

                    교환 규정
                    교환은 배송 완료 후 7일 이내의 미사용 상품에 대해 신청할 수 있습니다.
                    재고가 없으면 교환 대신 환불로 처리할 수 있습니다. 교환과 환불 요청은 담당자 승인 후 실제 티켓으로 전환됩니다.
                    """);
        }
        if (!chunks.existsBySource("privacy-guide.md")) {
            ingest.ingestText("privacy-guide.md", "상담 개인정보 보호 지침", "2026.05", "SECURITY", "SECURITY", """
                    상담창에는 주민등록번호, 전체 카드번호, 비밀번호, API 키를 입력하거나 저장하면 안 됩니다.
                    주문 조회와 티켓 생성은 로그인 사용자 소유의 주문에 대해서만 허용합니다.
                    모든 도구 호출은 사용자, 대화 ID, 성공 여부, 지연 시간을 감사 로그에 기록합니다.
                    """);
        }
        seedOrder(new Order("12345", "demo-user", "SKALA 무선 키보드", "SHIPPED",
                LocalDate.now().plusDays(1), null));
        seedOrder(new Order("67890", "demo-user", "AI 실습 노트북 파우치", "DELIVERED",
                LocalDate.now().minusDays(2), LocalDate.now().minusDays(2)));
        seedOrder(new Order("99999", "other-user", "타인 주문 상품", "DELIVERED",
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1)));
        try {
            ingest.synchronizeVectorIndex();
        } catch (RuntimeException failure) {
            // 외부 임베딩 장애가 애플리케이션 전체 기동을 막아서는 안 된다.
            log.warn("AI 벡터 인덱스 동기화에 실패했습니다. 로컬 RAG 폴백으로 시작합니다: {}",
                    failure.getMessage());
        }
    }

    private void seedOrder(Order order) {
        if (!orders.existsById(order.getId())) orders.save(order);
    }
}
