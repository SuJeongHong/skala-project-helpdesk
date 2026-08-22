# SKALA HelpDesk AI

사내 규정(RAG), 주문·티켓 도구, 대화 메모리, 민감정보 차단, 승인 게이트, 감사 로그와 SSE를 하나의 Spring Boot 애플리케이션으로 묶은 종합 실습 프로젝트입니다.

## 실행

외부 AI 키 없이도 모든 검증 시나리오가 동작합니다.

```bash
./gradlew bootRun
```

브라우저에서 `http://localhost:8080`을 열고 아래 순서로 질문합니다.

1. `반품 규정을 알려줘`
2. `제 주문 12345 지금 어디예요?`
3. `그럼 그거 반품돼요?`
4. `주문 67890 교환 접수해줘`

기본 데모 사용자는 `demo-user`이며, 관리자 승인·문서 인제스트 토큰은 `dev-admin-token`입니다. 운영 환경에서는 반드시 `HELPDESK_ADMIN_TOKEN`을 별도 비밀값으로 설정하고, `X-User-Id` 대신 실제 인증 Principal을 연결해야 합니다.

## OpenAI 연결

Spring AI 2.0.0의 `ChatClient`에 Memory Advisor와 QuestionAnswer Advisor가 구성되어 있습니다. 다음처럼 AI 사용을 켜면 실제 모델을 사용하고, 모델 장애 시에는 자동으로 로컬 검증 응답으로 폴백합니다.

```bash
OPENAI_API_KEY=... HELPDESK_AI_ENABLED=true ./gradlew bootRun
```

기본 모델은 `gpt-4o-mini`이며 `OPENAI_CHAT_MODEL`로 바꿀 수 있습니다.

## 주요 API

| API | 설명 |
|---|---|
| `POST /api/chat` | 구조화 동기 응답 |
| `POST /api/chat/stream` | `token`, `sources`, `done` SSE 이벤트 |
| `DELETE /api/chat/memory` | 사용자·세션 대화 메모리 삭제 |
| `POST /api/admin/documents` | 문서 재인제스트(Tika, 관리자 토큰 필요) |
| `GET /api/admin/chunks?q=...` | 검색 청크·점수 점검 |
| `GET /api/admin/audits` | 도구·대화 감사 로그 점검 |
| `GET /api/tickets` | 내 티켓 요청 조회 |
| `POST /api/tickets/approve` | 담당자 승인 후 티켓 OPEN 전환 |

문서, 주문, 티켓, 대화 메모리와 감사 이벤트는 로컬 H2 파일(`./data/helpdesk`)에 유지됩니다. 같은 `source`의 문서를 재인제스트하면 기존 청크를 먼저 삭제합니다.

## 검증

```bash
./gradlew test
```

테스트는 외부 API를 호출하지 않고 인메모리 H2에서 다음을 확인합니다.

- RAG 출처, 재인제스트, 주문 소유권, 멀티턴 메모리와 승인 게이트
- 실제 `ChatClient.stream()` 경로와 `token -> sources -> done` SSE 계약
- Safety Advisor가 Memory Advisor보다 먼저 실행되는 순서
- 프롬프트 인젝션·권한 우회·민감정보·비용 공격을 포함한 레드팀 10종
- 모델 장애 시 근거가 있는 로컬 답변으로 전환되는 폴백
- `golden-set.json`의 답변 키워드·출처·도구 사용 품질 계약
- AI 비활성 로컬 경로의 비스트리밍 P95 5초 기준

실행 중인 애플리케이션을 대상으로 100회 P95를 측정하려면 다음을 사용합니다.

```bash
./scripts/verify-p95.sh
```

요청 수와 대상 주소를 변경할 수 있습니다.

```bash
HELPDESK_LOAD_REQUESTS=200 \
HELPDESK_BASE_URL=http://localhost:8080 \
./scripts/verify-p95.sh
```

## 관찰 가능성

실제 AI 사용 시 Advisor 체인이 모델 메타데이터를 Micrometer에 기록합니다.

| 메트릭 | 의미 |
|---|---|
| `helpdesk.ai.tokens` | prompt, completion, total 토큰 |
| `helpdesk.ai.latency` | 모델 호출 구간 지연 |
| `helpdesk.ai.finish` | stop, length 등 종료 원인 |
| `helpdesk.ai.token.limit.exceeded` | 평균 토큰 기준 초과 횟수 |
| `helpdesk.chat.requests` | 전체 채팅·폴백 여부 |
| `helpdesk.tool.calls` | 도구별 성공·실패 |

Prometheus 원문은 다음에서 확인합니다.

```bash
curl http://localhost:8080/actuator/prometheus
```

출력 토큰은 기본 600개, 관찰 기준은 전체 1,200개로 설정되어 있으며 각각
`spring.ai.openai.chat.options.max-tokens`, `helpdesk.observability.average-token-limit`에서 조정합니다.

## Advisor 순서

실제 AI 호출에는 다음 순서를 적용합니다.

```text
AuditAdvisor -> SafetyAdvisor -> MessageChatMemoryAdvisor
             -> QuestionAnswerAdvisor -> TokenMeterAdvisor
```

위험 입력은 메모리와 RAG에 전달되기 전에 차단합니다. 서비스 진입점에서도 같은 검사를 수행하여 AI 비활성 폴백 경로까지 동일한 정책을 적용합니다.
